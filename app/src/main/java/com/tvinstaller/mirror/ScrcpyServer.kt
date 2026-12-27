package com.tvinstaller.mirror

import android.content.Context
import com.tvinstaller.util.Diag
import dadb.Dadb
import dadb.SyncResult
import java.io.File
import java.security.MessageDigest

/**
 * 电视端 scrcpy-server 的落地与启动。
 *
 * 只有两件事：把 assets 里的 jar 按需推到 `/data/local/tmp`，拼出启动命令。
 * 推包判断用 md5 而不是文件大小：scrcpy 客户端退出时会顺手删掉 jar（`cleanup`），
 * 残留/版本不符都靠 md5 一次比对区分，省掉一次 69KB 的无谓传输。
 */
object ScrcpyServer {

    /** 与 assets 里 jar 同源的版本号，必须一致（server 会把第一个参数当版本） */
    const val VERSION = "2.4"

    const val REMOTE_PATH = "/data/local/tmp/scrcpy-server.jar"

    /** server 在设备侧监听的抽象 socket，等价于 adb forward 的目标 */
    const val LOCAL_SOCKET = "localabstract:scrcpy"

    private const val ASSET_NAME = "scrcpy-server.jar"

    /** 进程名里带这个标记，收尾时按名字精确清理，避免误杀 */
    private const val PROCESS_TAG = "com.genymobile.scrcpy.Server"

    /**
     * 确保电视端有正确的 jar。
     *
     * @return true = 已在位（本来就对 / 刚推成功）；false = 推送失败（值得把原因写日志）
     */
    suspend fun ensureOnDevice(context: Context, dadb: Dadb): Boolean {
        val local = localJar(context) ?: return false
        val localMd5 = md5(local)
        val remoteMd5 = runCatching {
            dadb.shell("md5sum $REMOTE_PATH").output
        }.getOrNull()?.trim()?.substringBefore(' ')
        if (!remoteMd5.isNullOrEmpty() && remoteMd5.equals(localMd5, ignoreCase = true)) {
            return true
        }
        return try {
            when (val r = dadb.push(local, REMOTE_PATH, 420, local.lastModified())) {
                is SyncResult.Success -> true
                is SyncResult.Failure -> {
                    Diag.w("mirror.push", "push failed: ${r.reason}")
                    false
                }
            }
        } catch (t: Throwable) {
            Diag.w("mirror.push", t)
            false
        }
    }

    /** 起点命令：只要有画面，没有音频、没有控制 socket（首版不做画面触控） */
    fun command(): String = buildString {
        append("CLASSPATH=").append(REMOTE_PATH).append(' ')
        append("app_process / ").append(PROCESS_TAG).append(' ').append(VERSION).append(' ')
        append("video=true audio=false control=false ")
        append("max_size=1280 max_fps=30 video_bit_rate=3000000 ")
        // tunnel_forward：server 监听 localabstract:scrcpy，我们直接开流，不用开本地端口
        // send_dummy_byte=false：直连模式没有那 1 个字节的信号位
        // cleanup=false：别在断开后删 jar，下次直接复用
        append("tunnel_forward=true send_dummy_byte=false cleanup=false ")
        // 关键帧 1 秒一帧：丢帧后能快速恢复，不会卡到下一个 10 秒 IDR
        append("video_codec_options=i-frame-interval:int=1 ")
        append("log_level=info")
    }

    /** 收尾兜底：按进程名清理残留 server（先关流再调这里，正常时已经没有进程了） */
    suspend fun killServer(dadb: Dadb) {
        runCatching { dadb.shell("pkill -f $PROCESS_TAG") }
    }

    private fun localJar(context: Context): File? {
        val f = File(context.cacheDir, ASSET_NAME)
        if (f.exists() && f.length() > 0L) return f
        return try {
            context.assets.open(ASSET_NAME).use { input ->
                f.outputStream().use { output -> input.copyTo(output) }
            }
            f
        } catch (t: Throwable) {
            Diag.w("mirror.asset", t)
            null
        }
    }

    private fun md5(file: File): String {
        val digest = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
