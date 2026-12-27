package com.tvinstaller.mirror

import android.util.Log
import dadb.Dadb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一台设备能不能看画面的结论。只有 [Yes] 才允许推 jar / 起 server */
sealed interface MirrorSupport {
    /** 判过了，可以用 */
    data object Yes : MirrorSupport

    /** 判过了，不能用；reason 是给用户看的一句口语 */
    data class No(val reason: String) : MirrorSupport

    /** 还没判出来（没连接、正在判、读不到信息）—— 一律当不能用 */
    data object Unknown : MirrorSupport
}

/**
 * 拉流前的安全闸门。
 *
 * 起因：在创维 8R710_A7EP（Realtek / Android 13 / 只有 32 位用户态）上点「画面」，
 * 电视黑屏重启。只读拉 crash buffer，链路是：
 *
 *   app_process 起 scrcpy-server → 请求虚拟显示
 *   → SurfaceFlinger 的 VdpVirtualDisplaySurface 线程走进
 *     厂商的 libCaptureScreenClient / skw_screenrecord::ScreenCapture
 *   → 厂商 screenrecord HIDL 服务 SIGSEGV（22:38:17.349）
 *   → 1.3 秒后 surfaceflinger 在同一 HIDL 调用上 abort（DEAD_OBJECT，22:38:17.649）
 *   → framework 起不来，system_server 重启（dropbox: SYSTEM_RESTART）
 *
 * 崩的不是我们的 App，是电视自己的截屏服务，一请求就带崩整个显示栈。
 *
 * **这里的原则是「读不到就不许用」**（fail-closed）。0.6.36 就栽在反过来的写法上：
 * 属性读不到时返回 null 当作「放行」，结果电视上照样起了 server，又崩了一次。
 * 现在改成：任何一步没拿到确定结论 → [MirrorSupport.No]，入口一律挡住。
 */
object MirrorGate {

    private const val TAG = "MaomaoMirror"

    /** 属性读取的超时：电视这类设备 adb shell 偶尔不回，不能因此挂在判定上 */
    private const val PROP_TIMEOUT_MS = 3_000L

    /** 已知会让厂商截屏服务崩溃的机型（含前缀匹配，覆盖改后缀的固件） */
    private val KNOWN_BAD_MODEL_PARTS = listOf("8R710")

    /** 已知会让厂商截屏服务崩溃的品牌 */
    private val KNOWN_BAD_BRANDS = listOf("skyworth", "创维")

    /** 本进程内已经起流失败过的目标（ip），重启 App 后清空 */
    private val failedTargets = mutableSetOf<String>()

    private val _supported = MutableStateFlow<MirrorSupport>(MirrorSupport.Unknown)
    val supported: StateFlow<MirrorSupport> = _supported.asStateFlow()

    fun markFailed(target: String) {
        synchronized(failedTargets) { failedTargets.add(target) }
        _supported.value = MirrorSupport.No("这台设备起画面没成功，先不试")
    }

    private fun alreadyFailed(target: String): Boolean =
        synchronized(failedTargets) { target in failedTargets }

    /** 离开「已连接」时清空：换设备、断连都不该沿用上一台的结论 */
    fun resetSupport() {
        _supported.value = MirrorSupport.Unknown
    }

    /**
     * 判一次并把结论写进 [supported]。
     *
     * @return 本次结论；[MirrorSupport.Yes] 才可以打开画面
     */
    suspend fun refresh(dadb: Dadb?, target: String): MirrorSupport {
        val verdict = check(dadb, target)
        _supported.value = verdict
        return verdict
    }

    /** 纯判定，不写状态 */
    suspend fun check(dadb: Dadb?, target: String): MirrorSupport {
        if (dadb == null) return MirrorSupport.No("还没连上设备")
        if (alreadyFailed(target)) return MirrorSupport.No("这台设备起画面没成功，先不试")

        val abi = prop(dadb, "ro.product.cpu.abilist")
        val model = prop(dadb, "ro.product.model") ?: ""
        val brand = (prop(dadb, "ro.product.brand") ?: "").lowercase()
        val fingerprint = prop(dadb, "ro.build.fingerprint") ?: ""

        Log.i(TAG, "gate: abi=$abi model=$model brand=$brand")

        // 1) 能力信息读不到 → 不许用。这一条就是 0.6.36 漏掉的那次
        if (abi.isNullOrBlank()) {
            Log.i(TAG, "gate: blocked, abi unreadable")
            return MirrorSupport.No("读不到设备信息，先不试画面")
        }

        // 2) 只有 32 位用户态 → 不许用（这台创维就是 armeabi-v7a）
        val has64 = abi.contains("arm64-v8a") || abi.contains("x86_64")
        if (!has64) {
            Log.i(TAG, "gate: blocked, 32-bit only abi=$abi")
            return MirrorSupport.No("这台设备只有 32 位系统，不支持画面预览")
        }

        // 3) 已知会崩的机型 / 品牌 / 指纹 → 不许用
        val badModel = KNOWN_BAD_MODEL_PARTS.any { model.contains(it, ignoreCase = true) }
        val badBrand = KNOWN_BAD_BRANDS.any { brand.contains(it) }
        if (badModel || badBrand || fingerprint.startsWith("Skyworth/")) {
            Log.i(TAG, "gate: blocked, known-bad model=$model brand=$brand")
            return MirrorSupport.No("这台电视的截屏服务不支持，开画面会让电视重启")
        }

        return MirrorSupport.Yes
    }

    /**
     * 读一个属性。
     *
     * 刻意一条命令只读一个属性：0.6.36 用 `getprop a; getprop b; ...` 拼成一条，
     * 结果整条读不到还被当成「放行」。拆开读，任何一步失败都留痕。
     *
     * 注意 `dadb.shell` 是阻塞调用，必须离开主线程（否则 StrictMode/ANR 都可能把结果吃掉）。
     */
    private suspend fun prop(dadb: Dadb, name: String): String? = withContext(Dispatchers.IO) {
        val resp = try {
            dadb.shell("getprop $name")
        } catch (t: Throwable) {
            Log.w(TAG, "gate: getprop $name threw", t)
            return@withContext null
        }
        val out = resp.output.trim()
        if (out.isEmpty()) {
            val all = resp.allOutput.trim()
            Log.i(TAG, "gate: getprop $name empty, exit=${resp.exitCode} all=${all.take(120)}")
            return@withContext all.ifEmpty { null }
        }
        out
    }
}
