package com.tvinstaller.mirror

import android.util.Log
import dadb.Dadb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 拉流前的安全闸门。
 *
 * 起因：在创维 8R710_A7EP（Realtek / Android 13 / 只有 32 位用户态）上点「画面」，
 * 电视直接黑屏重启。事后只读拉 crash buffer，链路是：
 *
 *   我们的 app_process 起 scrcpy-server → 请求虚拟显示
 *   → SurfaceFlinger 的 VdpVirtualDisplaySurface 线程走进
 *     厂商的 libCaptureScreenClient / skw_screenrecord::ScreenCapture
 *   → 厂商 screenrecord HIDL 服务（vendor.skyworth.hardware.screenrecord@1.0-service）
 *     SIGSEGV 挂掉（pid 462，22:38:17.349）
 *   → 1.3 秒后 surfaceflinger 在同一个 HIDL 调用上 abort：
 *      'Attempted to retrieve value from failed HIDL call: DEAD_OBJECT'（22:38:17.649）
 *   → framework 起不来，system_server 重启（dropbox 记 SYSTEM_RESTART）
 *
 * 也就是说：崩的不是我们的 App，是电视自己的截屏服务，一请求就带崩整个显示栈。
 * 内核其实没重启（uptime 连续），但用户看到的是开机动画 —— 等同于重启。
 *
 * 闸门分两层：
 *  1. 硬判定（每次点都判）：32 位系统、已知会崩的机型/品牌 —— 直接不放行；
 *  2. 软记忆（本进程内）：起流失败过的目标不再重试，避免反复把电视搞崩。
 */
object MirrorGate {

    private const val TAG = "MaomaoMirror"

    /** 已知会让厂商截屏服务崩溃的机型 */
    private val KNOWN_BAD_MODELS = setOf("8R710_A7EP")

    /** 已知会让厂商截屏服务崩溃的品牌 */
    private val KNOWN_BAD_BRANDS = setOf("skyworth")

    /** 本进程内已经失败过的目标（ip:port），重启 App 后清空 */
    private val failedTargets = mutableSetOf<String>()

    /**
     * 当前设备能不能看画面：null = 还没测（连接中/刚换设备），true = 支持，false = 不支持。
     *
     * 底栏「画面」入口按它置灰 —— 判定在连上设备后由 [refresh] 写一次，不轮询。
     */
    private val _supported = MutableStateFlow<Boolean?>(null)
    val supported: StateFlow<Boolean?> = _supported.asStateFlow()

    /** 连上设备后判一次；dadb 拿不到就保持原状态，不把入口错误地变灰 */
    suspend fun refresh(dadb: Dadb?, target: String) {
        if (dadb == null) return
        val reason = verdict(dadb, target)
        _supported.value = reason == null
    }

    /** 离开「已连接」时清空：换设备、断连都不该沿用上一台的结论 */
    fun resetSupport() {
        _supported.value = null
    }

    fun markFailed(target: String) {
        synchronized(failedTargets) { failedTargets.add(target) }
    }

    private fun alreadyFailed(target: String): Boolean =
        synchronized(failedTargets) { target in failedTargets }

    /**
     * 拉流前的判定。
     *
     * @return null = 放行；非空 = 拒绝原因（直接显示给用户，别带技术名词）
     */
    suspend fun verdict(dadb: Dadb, target: String): String? {
        if (alreadyFailed(target)) return "这台设备刚才起画面失败了，先不重试，重启 App 后再试"

        val raw = runCatching {
            dadb.shell(
                "getprop ro.product.cpu.abilist; " +
                    "getprop ro.product.model; " +
                    "getprop ro.product.brand; " +
                    "getprop ro.build.fingerprint",
            ).output
        }.getOrNull()

        // 读不到属性就不拦：不能因为一次 shell 抖动把功能整体挡住
        if (raw.isNullOrBlank()) return null

        val lines = raw.lines().map { it.trim() }
        val abi = lines.getOrNull(0).orEmpty()
        val model = lines.getOrNull(1).orEmpty()
        val brand = lines.getOrNull(2).orEmpty().lowercase()
        val fingerprint = lines.getOrNull(3).orEmpty()

        val has64 = abi.contains("arm64-v8a") || abi.contains("x86_64")
        if (!has64) {
            Log.i(TAG, "gate: blocked, 32-bit only abi=$abi model=$model")
            return "这台设备只有 32 位系统，不支持画面预览"
        }
        if (model in KNOWN_BAD_MODELS || brand in KNOWN_BAD_BRANDS || fingerprint.startsWith("Skyworth/")) {
            Log.i(TAG, "gate: blocked, known-bad model=$model brand=$brand")
            return "这台电视的截屏服务不支持，开画面会让电视重启"
        }
        return null
    }
}
