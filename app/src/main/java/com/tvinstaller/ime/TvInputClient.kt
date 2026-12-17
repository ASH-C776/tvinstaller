package com.tvinstaller.ime

import com.tvinstaller.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

/** 与电视端「喵喵输入法 TV」的连接状态 */
sealed class ImeLinkState {
    /** 还没尝试连接 */
    data object Idle : ImeLinkState()

    /** 正在连 */
    data object Connecting : ImeLinkState()

    /** 端口通了，但这台手机还没配过对（电视面板上有 6 位码） */
    data object NeedPair : ImeLinkState()

    /** 已连上，可以打字 */
    data class Connected(val ip: String) : ImeLinkState()

    /** 连不上 / 掉了 / 配对码错 */
    data class Failed(val reason: String) : ImeLinkState()
}

/**
 * 电视输入法通道（TCP 47231，行分隔 JSON）。
 *
 * 走的是和 ADB 同一台电视的 IP，只是另一个端口，因此不需要再让用户填地址：
 * 直接用当前连着的电视 IP。
 *
 * 协议：
 *   C→S {"t":"hello","code":"123456","token":"…","dev":"手机型号"}
 *   S→C {"t":"ok","token":"…","bound":true|false} / {"t":"err","r":"bad-code"}
 *   C→S {"t":"text","s":"当前草稿"}  → 电视用 setComposingText 覆盖显示
 *   C→S {"t":"commit","s":"当前草稿"} → 电视落定
 *   C→S {"t":"ping"} → {"t":"pong"}
 */
class TvInputClient(private val prefs: Prefs) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<ImeLinkState>(ImeLinkState.Idle)
    val state: StateFlow<ImeLinkState> = _state.asStateFlow()

    private var job: Job? = null
    private var socket: Socket? = null
    private var writer: BufferedWriter? = null
    private val writeLock = Any()

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * 发送队列：UI 线程只入队，实际写盘走 IO 协程。
     * 直接在主线程写 socket 会抛 NetworkOnMainThreadException，而且顺序由队列保证。
     * 容量 8：真掉线时不让队列无限囤消息（原来 UNLIMITED，会一直涨到重连后一次性灌过去）。
     */
    private val outbox = Channel<JSONObject>(capacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** 打字 debounce 的任务：50ms 内的连续输入只发最后一版 */
    private var textJob: Job? = null

    /** debounce 里还没发出去的那版文字 */
    private var pendingText: String? = null

    /** ping 心跳：电视端在不回 echo 时也能确认链路还活着 */
    private var heartbeatJob: Job? = null

    /** 断线后自动重连的次数，连上就清零，最多 3 次 */
    private var reconnectAttempts = 0

    /** 当前连着的电视 IP，用于重连 */
    var currentIp: String? = null
        private set

    /** 电视端回传输入框当前内容（切框 / 遥控器打字）：用来做两边同步，回调在主线程 */
    @Volatile
    var onEcho: ((String) -> Unit)? = null

    /** 电视端回报「这一条没写进去」之类的问题，回调在主线程 */
    @Volatile
    var onNotice: ((String) -> Unit)? = null

    init {
        // 单线程消费发送队列：顺序有保证，且不会在主线程碰 socket
        scope.launch {
            for (o in outbox) {
                // 刚断线自动重连的那几百毫秒里，消息先等一下再发，别直接丢掉
                var bw = writer
                var waited = 0
                while (bw == null && waited < 20) {
                    kotlinx.coroutines.delay(50)
                    bw = writer
                    waited++
                }
                if (bw == null) continue
                write(bw, o)
            }
        }
    }

    /**
     * 连上（或重连）。没传 code 时用本地已存的令牌；
     * 令牌无效/不存在则进入 NeedPair，由 UI 让用户输 6 位码。
     */
    fun connect(ip: String, code: String? = null) {
        if (_state.value is ImeLinkState.Connected && currentIp == ip && code == null) return
        currentIp = ip
        reconnectAttempts = 0
        startSession(ip, code)
    }

    /** 真正起一条会话；重置重连计数只发生在用户可见的 connect() 里 */
    private fun startSession(ip: String, code: String?) {
        job?.cancel()
        closeSocket()
        job = scope.launch { runSession(ip, code) }
    }

    /** 断线后手动重试（沿用当前 IP） */
    fun retry() {
        val ip = currentIp ?: return
        connect(ip)
    }

    fun disconnect() {
        job?.cancel()
        job = null
        heartbeatJob?.cancel()
        textJob?.cancel()
        closeSocket()
        _state.value = ImeLinkState.Idle
    }

    private suspend fun runSession(ip: String, code: String?) {
        _state.value = ImeLinkState.Connecting
        try {
            val s = Socket()
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(ip, PORT), CONNECT_TIMEOUT_MS)
            socket = s
            val br = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
            val bw = BufferedWriter(OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))
            writer = bw

            val stored = prefs.getImeToken(ip)
            write(bw, JSONObject().apply {
                put("t", "hello")
                put("code", code ?: "")
                put("token", stored ?: "")
                put("dev", android.os.Build.MODEL ?: "phone")
            })

            val line = withTimeoutOrNull(HELLO_TIMEOUT_MS) { br.readLine() }
                ?: throw IllegalStateException("电视没有回应")
            val o = JSONObject(line)
            when (o.optString("t")) {
                "ok" -> {
                    val token = o.optString("token")
                    if (token.isNotEmpty()) prefs.setImeToken(ip, token)
                    _state.value = ImeLinkState.Connected(ip)
                    reconnectAttempts = 0
                    // 心跳：15 秒一个 ping，写失败就主动关 socket，让读循环立刻结束
                    heartbeatJob?.cancel()
                    heartbeatJob = scope.launch {
                        while (isActive) {
                            delay(HEARTBEAT_MS)
                            val bw2 = writer ?: break
                            if (!write(bw2, JSONObject().put("t", "ping"))) break
                        }
                    }
                }
                else -> {
                    // 码不对，或本地令牌已失效：清掉残牌，等用户重新输码
                    prefs.clearImeToken(ip)
                    _state.value = ImeLinkState.NeedPair
                    closeSocket()
                    return
                }
            }

            // 长读循环：发现掉线、处理电视回传的输入框内容
            while (true) {
                val l = br.readLine() ?: break
                val o = JSONObject(l)
                when (o.optString("t")) {
                    "echo" -> {
                        val s = o.optString("s")
                        mainHandler.post { onEcho?.invoke(s) }
                    }
                    "err" -> {
                        val r = o.optString("r")
                        val tip = when (r) {
                            "no-field" -> "电视上没有正在编辑的输入框"
                            "field-reject" -> "这个输入框不接受外部写入"
                            else -> null
                        }
                        if (tip != null) mainHandler.post { onNotice?.invoke(tip) }
                        // 认证类错误才断链，其它只是这一条没写进去
                        if (r == "no-auth" || r == "bad-code") break
                    }
                    else -> {}
                }
            }
            _state.value = ImeLinkState.Failed("电视输入已断开")
        } catch (e: Throwable) {
            if (_state.value == ImeLinkState.Connecting) {
                _state.value = ImeLinkState.Failed(describe(e))
            } else {
                _state.value = ImeLinkState.Failed("电视输入已断开")
            }
        } finally {
            heartbeatJob?.cancel()
            closeSocket()
            // 从 Connected 掉下来的（不是配对失败/主动断开）：静默重连 3 次
            val dropped = _state.value is ImeLinkState.Failed
            val ipNow = currentIp
            if (dropped && ipNow != null && reconnectAttempts < MAX_RECONNECT) {
                reconnectAttempts++
                scope.launch {
                    delay(2000)
                    // 这期间用户可能已经手动切了电视或断开
                    if (currentIp == ipNow && _state.value is ImeLinkState.Failed) {
                        startSession(ipNow, null)
                    }
                }
            }
        }
    }

    /** 让电视切到下一个输入框（电视端替用户按一下遥控器「下」），切完后新框内容会自动回传 */
    fun nextField() {
        ensureLink()
        if (writer == null) return
        // 先落定还在 debounce 里的文字，否则「下」会跑在文字前面
        flushPendingText()
        outbox.trySend(JSONObject().put("t", "next"))
    }

    /**
     * 边打边发：电视上会实时显示这段草稿（覆盖式，不追加）。
     * 每敲一个键发一包在局域网里是纯浪费，50ms 内只发最后一版。
     */
    fun sendText(text: String) {
        ensureLink()
        if (writer == null) return
        pendingText = text
        textJob?.cancel()
        textJob = scope.launch {
            delay(TEXT_DEBOUNCE_MS)
            val s = pendingText
            pendingText = null
            if (s != null) outbox.trySend(JSONObject().put("t", "text").put("s", s))
        }
    }

    /** 把还在 debounce 里的草稿立刻发出去（切框前调用，别让「下」跑在文字前面） */
    private fun flushPendingText() {
        val s = pendingText ?: return
        pendingText = null
        textJob?.cancel()
        outbox.trySend(JSONObject().put("t", "text").put("s", s))
    }

    /** 落定：电视把这段文字真正写进输入框 */
    fun commit(text: String) {
        ensureLink()
        if (writer == null) return
        // 先取消排队中的 text，不然 commit 之后还会被一包旧草稿盖掉
        textJob?.cancel()
        pendingText = null
        outbox.trySend(JSONObject().put("t", "commit").put("s", text))
    }

    /** 断线了但用户还在打字：静默重连一次，别让键盘变成哑巴 */
    private fun ensureLink() {
        if (writer != null) return
        val ip = currentIp ?: return
        val st = _state.value
        if (st is ImeLinkState.Connected || st is ImeLinkState.Connecting) return
        connect(ip, null)
    }

    /** 写一包；失败就顺手把 socket 关掉，让读循环立刻结束（原来只是吞掉异常） */
    private fun write(bw: BufferedWriter, o: JSONObject): Boolean {
        synchronized(writeLock) {
            return try {
                bw.write(o.toString())
                bw.write("\n")
                bw.flush()
                true
            } catch (e: Throwable) {
                closeSocket()
                false
            }
        }
    }

    private fun closeSocket() {
        writer = null
        try { socket?.close() } catch (_: Throwable) {}
        socket = null
    }

    private fun describe(e: Throwable): String = when (e) {
        is java.net.SocketTimeoutException -> "连接超时，电视没响应"
        is java.net.ConnectException -> "电视没开输入法或不在同一网络"
        is IllegalStateException -> e.message ?: "连接失败"
        else -> e.message ?: "连接失败"
    }

    companion object {
        const val PORT = 47231
        private const val CONNECT_TIMEOUT_MS = 1800
        private const val HELLO_TIMEOUT_MS = 2500L
        /** 打字 debounce：连续输入只发最后一版 */
        private const val TEXT_DEBOUNCE_MS = 50L
        /** 心跳间隔 */
        private const val HEARTBEAT_MS = 15_000L
        /** 掉线自动重连上限，避免电视关机时无限重试 */
        private const val MAX_RECONNECT = 3
    }
}
