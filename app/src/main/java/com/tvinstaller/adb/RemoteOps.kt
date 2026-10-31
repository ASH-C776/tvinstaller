package com.tvinstaller.adb

import android.util.Base64
import dadb.Dadb

/**
 * 遥控操作封装：keyevent / input text（shell 安全转义）/ 截屏。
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

    /** 发送按键事件；失败返回 false */
    suspend fun keyEvent(dadb: Dadb, keyCode: Int): Boolean =
        runCatching { dadb.shell("input keyevent $keyCode") }.map { it.exitCode == 0 }.getOrDefault(false)

    /**
     * 输入文本：单引号包裹 + 内部单引号转义，保证空格/特殊字符安全传递。
     */
    suspend fun inputText(dadb: Dadb, text: String): Boolean {
        val escaped = "'" + text.replace("'", "'\\''") + "'"
        return runCatching { dadb.shell("input text $escaped") }.map { it.exitCode == 0 }.getOrDefault(false)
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
