package com.tvinstaller.adb

import com.tvinstaller.util.Diag
import dadb.Dadb
import java.io.File

/**
 * 遥控操作封装：keyevent / 截屏。
 *
 * 截屏走「设备端 screencap 到文件 → sync 协议拉回二进制 → 删临时文件」。
 * 早期版本用 base64 走 shell 文本通道回传，几十 MB 级的 PNG 转成 base64 后
 * 在 PTY 上读极慢，遇到大屏 4K 图时 shell 流迟迟不 EOF，界面就会一直转圈，
 * 因此改成 pull 直传二进制。
 */
object RemoteOps {

    /** 方向键/功能键 keycode */
    const val KEY_DPAD_UP = 19
    const val KEY_DPAD_DOWN = 20
    const val KEY_DPAD_LEFT = 21
    const val KEY_DPAD_RIGHT = 22
    const val KEY_DPAD_CENTER = 23
    const val KEY_BACK = 4
    const val KEY_HOME = 3
    const val KEY_MENU = 82
    const val KEY_VOLUME_UP = 24
    const val KEY_VOLUME_DOWN = 25
    const val KEY_VOLUME_MUTE = 164
    const val KEY_POWER = 26

    private const val SHOT_PATH = "/data/local/tmp/tvi_shot.png"

    /** 超过这个耗时的按键单独留痕（正常单发 ~200ms，长按连发时排队会更久） */
    private const val SLOW_KEY_MS = 400L

    /** 每打这么多发按键汇总一次 avg/max，够看基线又不刷屏 */
    private const val KEY_STATS_EVERY = 20

    // 按键耗时统计：只累计、只在汇总行和超慢按键时出日志。
    // P1 之后「连发档位/节拍」靠它定，回归时也靠它对比（`adb logcat -s MaomaoDiag`）
    private val keyStatLock = Any()
    private var keyCount = 0
    private var keyTotalMs = 0L
    private var keyMaxMs = 0L

    private fun recordKey(code: Int, count: Int, costMs: Long, ok: Boolean) {
        val n: Int
        val avg: Long
        val max: Long
        synchronized(keyStatLock) {
            keyCount++
            keyTotalMs += costMs
            if (costMs > keyMaxMs) keyMaxMs = costMs
            n = keyCount
            avg = keyTotalMs / n
            max = keyMaxMs
            if (n >= KEY_STATS_EVERY) {
                keyCount = 0
                keyTotalMs = 0
                keyMaxMs = 0
            }
        }
        if (!ok) {
            Diag.w("key", "code=$code n=$count cost=${costMs}ms 失败")
        } else if (costMs >= SLOW_KEY_MS) {
            Diag.w("key", "code=$code n=$count cost=${costMs}ms 偏慢")
        }
        if (n >= KEY_STATS_EVERY) Diag.w("key.stats", "近 $n 发 avg=${avg}ms max=${max}ms")
    }

    /** 发送按键事件；失败返回 false */
    suspend fun keyEvent(dadb: Dadb, keyCode: Int): Boolean {
        val t0 = System.nanoTime()
        val ok = runCatching { dadb.shell("input keyevent $keyCode") }
            .map { it.exitCode == 0 }
            .getOrDefault(false)
        recordKey(keyCode, 1, (System.nanoTime() - t0) / 1_000_000, ok)
        return ok
    }

    /**
     * 一次 shell 连续发送 [count] 个相同按键。
     *
     * Android 的 `input` 命令每次执行都要冷启动一次 ART 虚拟机（100~300ms），
     * 一条命令塞多个 keycode 可以把这段开销摊薄，等效间隔降到几十毫秒，
     * 这是滑动连发不卡顿的关键。
     */
    suspend fun keyEventBurst(dadb: Dadb, keyCode: Int, count: Int): Boolean {
        if (count <= 0) return true
        val codes = List(count) { keyCode.toString() }.joinToString(" ")
        val t0 = System.nanoTime()
        val ok = runCatching { dadb.shell("input keyevent $codes") }
            .map { it.exitCode == 0 }
            .getOrDefault(false)
        recordKey(keyCode, count, (System.nanoTime() - t0) / 1_000_000, ok)
        return ok
    }

    /**
     * 截屏：返回 PNG 字节；失败返回 null。
     *
     * [cacheDir] 用于落一份本地临时文件，pull 完成即删。
     */
    suspend fun screencap(dadb: Dadb, cacheDir: File): ByteArray? {
        val local = File(cacheDir, "tvi_screencap.png")
        return runCatching {
            // 1) 设备端截图
            val shot = dadb.shell("screencap -p $SHOT_PATH")
            if (shot.exitCode != 0) {
                return@runCatching null
            }
            // 2) sync 协议直拉二进制，避免 base64 文本通道
            if (local.exists()) local.delete()
            dadb.pull(local, SHOT_PATH)
            // 3) 清理设备端临时文件，失败无所谓
            runCatching { dadb.shell("rm -f $SHOT_PATH") }
            val bytes = if (local.exists()) local.readBytes() else null
            local.delete()
            bytes?.takeIf { it.size > 512 }
        }.getOrNull()
    }
}
