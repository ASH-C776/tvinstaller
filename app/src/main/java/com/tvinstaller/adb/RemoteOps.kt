package com.tvinstaller.adb

import android.util.Base64
import dadb.Dadb

/**
 * 遥控操作封装：keyevent / 截屏。
 * 截屏采用「设备端 screencap 到文件 → base64 回传 → 删除」，
 * 避免 shell 文本通道传输二进制导致损坏。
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
    const val KEY_POWER = 26

    /** 发送按键事件；失败返回 false */
    suspend fun keyEvent(dadb: Dadb, keyCode: Int): Boolean =
        runCatching { dadb.shell("input keyevent $keyCode") }.map { it.exitCode == 0 }.getOrDefault(false)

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
        return runCatching { dadb.shell("input keyevent $codes") }
            .map { it.exitCode == 0 }
            .getOrDefault(false)
    }

    /** 截屏：返回 PNG 字节；失败返回 null。临时文件写入 shell 可写的 /data/local/tmp。 */
    suspend fun screencap(dadb: Dadb): ByteArray? {
        return runCatching {
            val out = dadb.shell(
                "screencap -p /data/local/tmp/tvi_shot.png && base64 /data/local/tmp/tvi_shot.png; rm -f /data/local/tmp/tvi_shot.png",
            ).allOutput.trim()
            if (out.isEmpty()) return null
            Base64.decode(out, Base64.DEFAULT).takeIf { it.isNotEmpty() }
        }.getOrNull()
    }
}
