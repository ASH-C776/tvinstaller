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

/** 与电视端「卡喵输入法 TV」的连接状态 */
sealed class ImeLinkState {
    /** 还没尝试连接 */
    data object Idle : ImeLinkState()

    /** 正在连 */
    data object Connecting : ImeLinkState()

    /**
     * 端口通了，但这台手机还没配过对（电视面板上有 6 位码）。
     * @param boundElsewhere 电视那边其实已经绑过某台手机（令牌对不上，不是"没配对"）。
     *   这两种情况对用户是两件事：前者就是第一次配，后者是「令牌丢了/被别的手机顶了」，
     *   电视面板会把配对码**临时亮出来**，让这台手机重新认一次。
     */
    data class NeedPair(
        val boundElsewhere: Boolean = false,
        /** 这一次是「刚提交的码不对」被拒，不是一开始就没配对 —— 提示语要说得不一样 */
        val codeRejected: Boolean = false,
    ) : ImeLinkState()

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

    /**
     * 电视上有没有正在编辑的输入框。
     * 电视端在写不进去的时候会回 {"t":"err","r":"no-field"}，以前只在 toast 里闪一下就没了，
     * 现在留成状态给输入条用：链路通但没框，和「链路断了」是两回事。
     */
    private val _fieldMissing = MutableStateFlow(false)
    val fieldMissing: StateFlow<Boolean> = _fieldMissing.asStateFlow()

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

    /**
     * 会话代号：每次 startSession 自增。
     * 旧会话被 cancel/关 socket 时，它的 catch/finally 还会跑一遍；没有代号的话
     * 它会把 "Socket closed" 写到刚起来的**新**会话头上，并把新 socket 关掉——
     * 表现出来就是「明明重新连了，屏幕上永远是 Socket closed」。
     */
    private var generation = 0

    /** 掉线后那次延迟 2 秒的重连任务：手动 connect 时必须先掐掉，
     *  否则它会在 2 秒后 startSession，把用户刚连好的会话顶掉 */
    private var reconnectJob: Job? = null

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
        val gen = ++generation
        job?.cancel()
        job = null
        reconnectJob?.cancel()
        reconnectJob = null
        closeSocket()
        _fieldMissing.value = false
        job = scope.launch { runSession(ip, code, gen) }
    }

    /**
     * 连上，等它落定（最多 attempts 轮）。给「点输入框」这种一次性动作使用：
     * 刚从系统输入法切回卡喵时，电视那边输入法进程/端口要过一会儿才起来，
     * 一刀切的单次 connect 会立刻失败。
     */
    suspend fun ensureConnected(ip: String, attempts: Int = 3): ImeLinkState {
        var last: ImeLinkState = _state.value
        repeat(attempts) { round ->
            val cur = _state.value
            if (cur is ImeLinkState.Connected && currentIp == ip) return cur
            if (cur is ImeLinkState.NeedPair) return cur
            if (cur is ImeLinkState.Connecting) awaitSettled(4_000)
            if (_state.value !is ImeLinkState.Connected) connect(ip)
            last = awaitSettled(4_000)
            if (last is ImeLinkState.Connected || last is ImeLinkState.NeedPair) return last
            if (round < attempts - 1) delay(700)
        }
        return last
    }

    /** 等到状态不再是「正在连」（成功/需要配对/失败都算落定） */
    private suspend fun awaitSettled(timeoutMs: Long): ImeLinkState {
        val end = System.currentTimeMillis() + timeoutMs
        var sawConnecting = false
        while (System.currentTimeMillis() < end) {
            when (val s = _state.value) {
                is ImeLinkState.Connecting -> sawConnecting = true
                is ImeLinkState.Connected, is ImeLinkState.NeedPair -> if (sawConnecting) return s
                is ImeLinkState.Failed -> if (sawConnecting) return s
                ImeLinkState.Idle -> {}
            }
            delay(80)
        }
        return _state.value
    }

    /** 断线后手动重试（沿用当前 IP） */
    fun retry() {
        val ip = currentIp ?: return
        connect(ip)
    }

    /**
     * 让电视把配对码重新亮出来。
     *
     * 电视端只在「这次 hello 被拒」之后 2 分钟把码画在输入法面板上。手机一旦停在 NeedPair，
     * 就不会再发 hello（ensureConnected 见到 NeedPair 直接返回），码一灭就永远不亮——
     * 于是电视一直「已绑定手机」、手机一直要码，谁也配不上。
     *
     * 这里单开一条一次性的连接，发个不带令牌的 hello 让电视重新亮码，然后立刻断开：
     * 不走会话状态机，所以不会把输入条刷成「正在连」、也不会打断用户正在敲的 6 位码。
     */
    fun showPairCodeOnTv(ip: String) {
        if (_state.value is ImeLinkState.Connected) return
        scope.launch {
            runCatching {
                Socket().use { s ->
                    s.tcpNoDelay = true
                    s.connect(InetSocketAddress(ip, PORT), CONNECT_TIMEOUT_MS)
                    val bw = BufferedWriter(OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))
                    bw.write(
                        JSONObject().apply {
                            put("t", "hello")
                            put("code", "")
                            put("token", "")
                            put("dev", android.os.Build.MODEL ?: "phone")
                        }.toString()
                    )
                    bw.write("\n")
                    bw.flush()
                    s.soTimeout = HELLO_TIMEOUT_MS.toInt()
                    // 回包内容不用管（必然是 err/bad-code）：电视收到这次尝试就已经把码亮上了
                    BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8)).readLine()
                }
            }
        }
    }

    /**
     * 断开并**等旧会话真的收尾**，用于「刚换完输入法，要马上建新会话」的场景。
     * 以前调用方是 disconnect() 后 delay(200)，靠猜时间；这里改成等 job 结束（关 socket 会让阻塞的读立刻抛错退出），
     * 只留一个上限兜底，正常情况不等满。
     */
    suspend fun disconnectAndAwait(timeoutMs: Long = 1_500) {
        val old = job
        disconnect()
        if (old != null) withTimeoutOrNull(timeoutMs) { old.join() }
    }

    fun disconnect() {
        generation++          // 让正在跑的会话彻底退出
        job?.cancel()
        job = null
        reconnectJob?.cancel()
        reconnectJob = null
        heartbeatJob?.cancel()
        textJob?.cancel()
        closeSocket()
        _fieldMissing.value = false
        _state.value = ImeLinkState.Idle
    }

    private suspend fun runSession(ip: String, code: String?, gen: Int) {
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
            if (gen != generation) return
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
                    // 码不对，或本地令牌已失效：清掉残牌，等用户重新输码。
                    // 电视那边 bound=true 表示它已经绑过手机（是"令牌对不上"，不是"第一次配"），
                    // 它会因为这次失败把配对码临时亮在面板上，这里只负责把提示语说准。
                    val boundElsewhere = o.optBoolean("bound", false)
                    if (o.optString("r") == "too-many") {
                        // 电视在一次一分钟的猜码限流窗口里，跟我们这台手机的令牌无关：
                        // 这时候清掉本机令牌，等于把本来配好对的手机顺手踢成未配对
                        closeSocket()
                        _state.value = ImeLinkState.Failed("电视暂时不受理配对 · 稍后重试")
                        return
                    }
                    prefs.clearImeToken(ip)
                    // 带码来的这次被拒 = 用户刚输了一个错码；只带令牌来的被拒 = 本地令牌已经不作数了
                    _state.value = ImeLinkState.NeedPair(boundElsewhere, codeRejected = !code.isNullOrEmpty())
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
                        _fieldMissing.value = false
                        mainHandler.post { onEcho?.invoke(s) }
                    }
                    "err" -> {
                        val r = o.optString("r")
                        if (r == "no-field") _fieldMissing.value = true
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
            // 旧会话收尾：别把它被关掉时抛的 "Socket closed" 记到新会话头上
            if (gen != generation) return
            if (_state.value == ImeLinkState.Connecting) {
                _state.value = ImeLinkState.Failed(describe(e))
            } else {
                _state.value = ImeLinkState.Failed("电视输入已断开")
            }
        } finally {
            // 不是当前这一代：把收尾全交给新会话，这里碰 socket 会把新 socket 关掉
            if (gen != generation) return
            heartbeatJob?.cancel()
            closeSocket()
            // 从 Connected 掉下来的（不是配对失败/主动断开）：静默重连 3 次
            val dropped = _state.value is ImeLinkState.Failed
            val ipNow = currentIp
            if (dropped && ipNow != null && reconnectAttempts < MAX_RECONNECT) {
                reconnectAttempts++
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    delay(2000)
                    // 这期间用户可能已经手动切了电视或断开
                    if (gen == generation && currentIp == ipNow && _state.value is ImeLinkState.Failed) {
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
