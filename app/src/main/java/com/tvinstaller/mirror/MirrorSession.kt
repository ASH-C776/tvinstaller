package com.tvinstaller.mirror

import android.media.MediaCodec
import android.media.MediaFormat
import android.util.Log
import android.view.Surface
import dadb.AdbShellPacket
import dadb.AdbShellStream
import dadb.AdbStream
import dadb.Dadb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/** 画面会话对外状态：UI 只按这四种画加载态/画面/失败文案 */
sealed interface MirrorState {
    data object Connecting : MirrorState
    data class Running(val width: Int, val height: Int) : MirrorState
    data class Failed(val message: String) : MirrorState
    data object Closed : MirrorState
}

/**
 * 一次「看画面」的完整会话：起电视端 server → 连视频 socket → 硬解 → 渲到 Surface。
 *
 * 协议（scrcpy-server 2.4，实测确认）：
 *   64 字节设备名（补零） → 12 字节编解码信息（codec id + 宽 + 高，大端）
 *   → 循环：12 字节帧头（最高位 config、次高位关键帧、低 62 位 pts、末尾 4 字节长度）+ 负载
 *
 * 生命周期收口到 [close]：幂等、先关流让 server 读到 EOF 自己退，再释放解码器，最后兜底 pkill。
 * 视频 socket 不占 `AdbManager.activeOps`，5s 心跳照常跑 —— 静止画面没有帧时，
 * 靠心跳维持 socket，不会被 10s socket 超时误判成掉线。
 */
class MirrorSession(
    private val dadb: Dadb,
    private val surface: Surface,
    private val onState: (MirrorState) -> Unit,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)

    @Volatile private var shell: AdbShellStream? = null
    @Volatile private var stream: AdbStream? = null
    @Volatile private var codec: MediaCodec? = null
    @Volatile private var codecWidth = 0
    @Volatile private var codecHeight = 0

    /** 已排队但还没渲染出去的帧数：>2~3 就丢非关键帧，避免延迟越积越大 */
    private var pending = 0

    private var rendered = 0
    private var dropped = 0

    fun start() {
        onState(MirrorState.Connecting)
        scope.launch { runSession() }
    }

    /** 幂等关闭：关弹窗、切后台、断连、解码异常都走这里 */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { stream?.close() }
        stream = null
        runCatching { shell?.close() }
        shell = null
        releaseCodec()
        scope.cancel()
        // 兜底清理电视端残留：另起一个不随 scope 取消的 IO 任务
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { ScrcpyServer.killServer(dadb) }
        }
        onState(MirrorState.Closed)
    }

    // ---------------- 会话主体 ----------------

    private suspend fun runSession() {
        val sh = try {
            dadb.openShell(ScrcpyServer.command())
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "openShell failed", t)
            fail("电视端启动失败：${t.message ?: "未知原因"}")
            return
        }
        if (closed.get()) {
            runCatching { sh.close() }
            return
        }
        shell = sh
        // server 的 stdout 必须持续读：管道满会把它卡在写日志上，画面表现为冻住
        val logJob: Job = scope.launch { drainLogs(sh) }

        val s = openVideoStream()
        if (s == null) {
            fail("没有连上画面通道")
            return
        }
        if (closed.get()) {
            runCatching { s.close() }
            return
        }
        stream = s

        try {
            readStream(s)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (!closed.get()) {
                Log.w(TAG, "stream ended", t)
                fail(describe(t))
            }
        } finally {
            logJob.cancel()
        }
    }

    /** server 起来到监听 socket 之间有个空档，重试几百毫秒再判定失败 */
    private suspend fun openVideoStream(): AdbStream? {
        repeat(40) { i ->
            if (closed.get()) return null
            try {
                return dadb.open(ScrcpyServer.LOCAL_SOCKET)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (i % 10 == 0) Log.i(TAG, "waiting server socket #$i: ${t.message}")
                delay(100)
            }
        }
        return null
    }

    private fun readStream(s: AdbStream) {
        val source = s.source
        val name = String(source.readByteArray(64L), Charsets.UTF_8).trim('\u0000', ' ')
        Log.i(TAG, "device name=$name")

        val meta = source.readByteArray(12L)
        val codecId = String(meta, 0, 4, Charsets.US_ASCII)
        val width = readInt(meta, 4)
        val height = readInt(meta, 8)
        Log.i(TAG, "codec=$codecId size=${width}x$height")
        if (!codecId.startsWith("h264")) {
            fail("电视端编码不是 H.264（$codecId）")
            return
        }

        while (scope.isActive && !closed.get()) {
            val head = source.readByteArray(12L)
            val flags = readLong(head, 0)
            val isConfig = (flags and FLAG_CONFIG) != 0L
            val isKey = (flags and FLAG_KEY_FRAME) != 0L
            val pts = flags and PTS_MASK
            val size = readInt(head, 8)
            if (size <= 0 || size > MAX_PACKET) throw IOException("包长度异常：$size")
            val payload = source.readByteArray(size.toLong())

            if (isConfig) {
                configureCodec(payload, width, height)
            } else {
                feed(payload, pts, isKey)
            }
        }
    }

    // ---------------- 解码 ----------------

    private fun configureCodec(csd: ByteArray, width: Int, height: Int) {
        if (codec != null && codecWidth == width && codecHeight == height) return
        releaseCodec()
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
            // 实测：csd-0 直接放 SPS+PPS（Annex-B）最稳，拆成 csd-0/csd-1 反而一直不出帧
            format.setByteBuffer("csd-0", ByteBuffer.wrap(csd))
            val c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            c.configure(format, surface, null, 0)
            c.start()
            codec = c
            codecWidth = width
            codecHeight = height
            pending = 0
            rendered = 0
            dropped = 0
            Log.i(TAG, "decoder started ${width}x$height csd=${csd.size}B")
        } catch (t: Throwable) {
            Log.w(TAG, "configure decoder failed", t)
            fail("手机端解码器启动失败")
        }
    }

    private fun feed(payload: ByteArray, ptsUs: Long, keyFrame: Boolean) {
        val c = codec ?: return
        // 先收一次输出：背压丢帧时也要收，否则解码器攒满输入又没人取输出，活锁
        drainOutput()
        // 背压：落后太多时只接关键帧，其余丢掉，宁可跳画面也不让延迟滚雪球
        if (!keyFrame && pending >= MAX_PENDING) {
            dropped++
            return
        }
        try {
            val index = c.dequeueInputBuffer(INPUT_TIMEOUT_US)
            if (index < 0) {
                if (!keyFrame) dropped++
                drainOutput()
                return
            }
            val buffer = c.getInputBuffer(index) ?: return
            buffer.clear()
            buffer.put(payload)
            c.queueInputBuffer(index, 0, payload.size, ptsUs, 0)
            pending++
            drainOutput()
        } catch (e: IllegalStateException) {
            // 收尾阶段 codec 已经 stop/release，这里静默退出，不当错误
            if (!closed.get()) Log.w(TAG, "feed failed: ${e.message}")
        }
    }

    private fun drainOutput() {
        val c = codec ?: return
        val info = MediaCodec.BufferInfo()
        while (true) {
            val index = try {
                c.dequeueOutputBuffer(info, 0)
            } catch (e: IllegalStateException) {
                return
            }
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) continue
            if (index < 0) return
            // 渲染到 Surface 的帧有时 info.size=0，不能用 size 判断有没有出图
            pending = (pending - 1).coerceAtLeast(0)
            runCatching { c.releaseOutputBuffer(index, true) }
            rendered++
            if (rendered == 1) {
                Log.i(TAG, "first frame rendered (${codecWidth}x$codecHeight)")
                onState(MirrorState.Running(codecWidth, codecHeight))
            }
        }
    }

    private fun releaseCodec() {
        val c = codec ?: return
        codec = null
        runCatching { c.stop() }
        runCatching { c.release() }
    }

    // ---------------- 日志 / 失败 ----------------

    private fun drainLogs(sh: AdbShellStream) {
        while (scope.isActive && !closed.get()) {
            val packet = try {
                sh.read()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.i(TAG, "shell closed: ${t.message}")
                return
            }
            when (packet) {
                is AdbShellPacket.StdOut -> Log.i(TAG, "server: ${String(packet.payload, Charsets.UTF_8).trim()}")
                is AdbShellPacket.StdError -> Log.w(TAG, "server.err: ${String(packet.payload, Charsets.UTF_8).trim()}")
                is AdbShellPacket.Exit -> {
                    Log.i(TAG, "server exited")
                    return
                }
            }
        }
    }

    private fun fail(message: String) {
        if (closed.get()) return
        onState(MirrorState.Failed(message))
    }

    private fun describe(t: Throwable): String = when (t) {
        is IOException -> "画面通道中断（${t.message ?: "网络异常"}）"
        else -> "画面异常：${t.message ?: t.javaClass.simpleName}"
    }

    private companion object {
        const val TAG = "MaomaoMirror"

        /** scrcpy 2.x 帧头标志位 */
        const val FLAG_CONFIG = 1L shl 63
        const val FLAG_KEY_FRAME = 1L shl 62
        const val PTS_MASK = (1L shl 62) - 1

        const val MAX_PACKET = 8 * 1024 * 1024
        const val MAX_PENDING = 3
        const val INPUT_TIMEOUT_US = 10_000L

        fun readInt(b: ByteArray, offset: Int): Int =
            ((b[offset].toInt() and 0xFF) shl 24) or
                ((b[offset + 1].toInt() and 0xFF) shl 16) or
                ((b[offset + 2].toInt() and 0xFF) shl 8) or
                (b[offset + 3].toInt() and 0xFF)

        fun readLong(b: ByteArray, offset: Int): Long {
            var v = 0L
            for (i in 0 until 8) {
                v = (v shl 8) or (b[offset + i].toLong() and 0xFF)
            }
            return v
        }
    }
}
