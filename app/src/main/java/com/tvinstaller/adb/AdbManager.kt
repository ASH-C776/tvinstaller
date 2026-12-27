package com.tvinstaller.adb

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.tvinstaller.util.Diag
import dadb.AdbAuthException
import dadb.AdbConnectException
import dadb.AdbException
import dadb.AdbKeyPair
import dadb.Dadb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/** ADB 连接状态机 */
enum class AdbState {
    NotConfigured, Disconnected, Connecting, AwaitingAuth, Connected, Failed,
}

/**
 * 连接会话管理：状态机 StateFlow + dadb 连接生命周期 + 前台保活/自动重连。
 *
 * 稳定性设计要点：
 * 1. **会话代次（liveSession）**：每次新建 socket / 主动关闭都递增，用于丢弃旧会话迟到的异常，
 *    避免「刚连上又被旧 socket 的异常标成断开」的假掉线。
 * 2. **keeper 保活循环**：App 在前台时运行。已连接→每 5s 探活；未连接→按指数退避自动重连。
 * 3. **网络事件联动**：网络恢复立即唤醒重连；网络丢失立即置灰（不等心跳）。
 * 4. 所有对外状态变更都走 StateFlow，UI 侧零轮询。
 */
class AdbManager(private val appContext: Context) {

    private val _state = MutableStateFlow(AdbState.Disconnected)
    val state: StateFlow<AdbState> = _state.asStateFlow()

    private val _currentIp = MutableStateFlow<String?>(null)
    val currentIp: StateFlow<String?> = _currentIp.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** 自动重连次数（0 = 未在自动重连中），UI 用来展示「第 n 次重连」 */
    private val _retryCount = MutableStateFlow(0)
    val retryCount: StateFlow<Int> = _retryCount.asStateFlow()

    /** 最近一次成功通信时间（ms） */
    private val _lastAliveAt = MutableStateFlow(0L)
    val lastAliveAt: StateFlow<Long> = _lastAliveAt.asStateFlow()

    private data class Target(val ip: String, val port: Int)

    /** 当前要维持连接的目标；null = 用户未配置/主动断开，不做自动重连 */
    @Volatile private var target: Target? = null

    @Volatile private var dadb: Dadb? = null

    /** 会话代次：写操作只在 connectMutex 内，读操作靠 volatile 可见性 */
    private val sessionSeq = AtomicInteger(0)

    @Volatile private var liveSession = 0

    /** 连续失败次数，用于退避 */
    private var retryIndex = 0

    /** 在途的业务操作数：>0 时心跳让路，避免与长命令（安装/截屏）抢同一 socket */
    private val activeOps = AtomicInteger(0)

    /** 连接互斥：避免快速切换 IP / 自动重连与手动连接并发覆盖 dadb */
    private val connectMutex = Mutex()

    private val keeperScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var keeperJob: Job? = null

    /** 唤醒信号：网络恢复、IO 断线、用户点「重试」时打断 keeper 的等待 */
    private val wake = Channel<Unit>(Channel.CONFLATED)

    /** 应用私有目录持久化 RSA 密钥对（避免每次连接重复授权） */
    private val keyPair: AdbKeyPair by lazy {
        val dir = File(appContext.filesDir, "adb_keys")
        val priv = File(dir, "adbkey")
        val pub = File(dir, "adbkey.pub")
        if (!priv.exists()) {
            AdbKeyPair.generate(priv, pub)
        }
        AdbKeyPair.read(priv, pub)
    }

    init {
        registerNetworkCallback()
    }

    // ---------------- 对外 API ----------------

    /** 主动断开并停止自动重连（用户语义上的「断开」） */
    fun disconnect() {
        target = null
        retryIndex = 0
        _retryCount.value = 0
        closeLive(AdbState.Disconnected, null)
        _error.value = null
    }

    /** 连接指定电视：记录为保活目标，失败后由 keeper 自动重连。 */
    suspend fun connect(ip: String, port: Int = 5555) {
        target = Target(ip, port)
        retryIndex = 0
        _retryCount.value = 0
        _currentIp.value = ip
        attemptConnect(ip, port, auto = false)
    }

    /** 立即重试一次（UI 上「重试」按钮 / 回到前台用），清空退避计数 */
    fun retryNow() {
        retryIndex = 0
        _retryCount.value = 0
        wake.trySend(Unit)
        // keeper 没跑（后台）时也要能手动触发一次
        if (keeperJob?.isActive != true) {
            val t = target ?: return
            keeperScope.launch { attemptConnect(t.ip, t.port, auto = true) }
        }
    }

    /** 前台开始保活：立即探活一次，之后按状态自动心跳 / 重连 */
    fun startKeeper() {
        if (keeperJob?.isActive != true) {
            keeperJob = keeperScope.launch { keeperLoop() }
        }
        wake.trySend(Unit)
    }

    /** 退到后台停止保活（避免后台耗电与无意义重连），回到前台再 startKeeper */
    fun stopKeeper() {
        keeperJob?.cancel()
        keeperJob = null
    }

    /** 在已连接状态下执行 ADB 操作；未连接/断线返回 null，断线时同步更新状态并触发重连。 */
    suspend fun <T> withConnection(block: suspend (Dadb) -> T): T? {
        val d = dadb ?: return null
        val mySession = liveSession
        activeOps.incrementAndGet()
        try {
            return withContext(Dispatchers.IO) {
                try {
                    val r = block(d)
                    markAlive(mySession)
                    r
                } catch (e: CancellationException) {
                    throw e
                } catch (e: AdbException) {
                    onIoBroken(d, mySession, e)
                    null
                } catch (e: IOException) {
                    onIoBroken(d, mySession, e)
                    null
                }
            }
        } finally {
            activeOps.decrementAndGet()
        }
    }

    /**
     * 镜像会话专用：直接借当前连接引用，**不计入 activeOps**。
     *
     * 画面流是长连接：如果塞进 [withConnection] 里，activeOps 会一直 >0，5s 心跳就永久停摆，
     * 静止画面（没有视频帧）时只能等 10s socket 超时把整条连接判死。这里只借引用，
     * 心跳照常跑，视频流自己的读取不占着任何计数。
     */
    fun peekConnection(): Dadb? = dadb

    /**
     * 心跳探测：发一条极轻量命令验证连接是否真实可用（无线 ADB 空闲会静默掉线）。
     * 成功返回 true；失败立即关闭会话、置未连接并唤醒 keeper 重连。
     */
    suspend fun ping(): Boolean {
        val d = dadb ?: return false
        val mySession = liveSession
        return withContext(Dispatchers.IO) {
            try {
                d.shell("echo ok").allOutput
                markAlive(mySession)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: AdbException) {
                onIoBroken(d, mySession, e)
                false
            } catch (e: IOException) {
                onIoBroken(d, mySession, e)
                false
            }
        }
    }

    // ---------------- 内部实现 ----------------

    private suspend fun CoroutineScope.keeperLoop() {
        while (isActive) {
            val wait = nextWaitMillis()
            // 有等待时长就等（可被 wake 打断）；空闲时长时间挂起，靠 wake 唤醒
            withTimeoutOrNull(wait) { wake.receive() }
            if (!isActive) break
            tick()
        }
    }

    private fun nextWaitMillis(): Long {
        if (target == null) return IDLE_WAIT_MS
        return when (_state.value) {
            AdbState.Connected -> HEARTBEAT_MS
            AdbState.Connecting -> CONNECTING_RECHECK_MS
            AdbState.AwaitingAuth -> AUTH_RECHECK_MS
            AdbState.Failed, AdbState.Disconnected -> retryDelay()
            AdbState.NotConfigured -> IDLE_WAIT_MS
        }
    }

    private suspend fun tick() {
        val t = target ?: return
        when (_state.value) {
            // 已连接：探活。有长操作（安装/截屏）在跑时跳过，避免和业务命令抢 socket 造成误判
            AdbState.Connected -> if (activeOps.get() == 0) ping()
            // 正在连：等待本次结果，不叠加并发连接
            AdbState.Connecting -> Unit
            // 其余未连接态：按退避自动重连
            else -> {
                retryIndex = (retryIndex + 1).coerceAtMost(99)
                _retryCount.value = retryIndex
                attemptConnect(t.ip, t.port, auto = true)
            }
        }
    }

    private fun retryDelay(): Long {
        val table = RETRY_BACKOFF_MS
        return table[retryIndex.coerceIn(0, table.lastIndex)]
    }

    private suspend fun attemptConnect(ip: String, port: Int, auto: Boolean) {
        connectMutex.withLock {
            // 自动重连时若已连上就不打扰（手动连接总是重新握手）
            if (auto && _state.value == AdbState.Connected) return@withLock
            // 自动重连保持原「未连接」语义状态（失败/未连接/等待授权），避免状态条在
            // 「连接中(橙) ↔ 失败(红)」之间反复闪烁；只有连上才变绿。
            val placeholder = if (auto) {
                _state.value.takeIf { it != AdbState.Connected && it != AdbState.Connecting }
                    ?: AdbState.Connecting
            } else {
                AdbState.Connecting
            }
            closeLive(placeholder, null)
            _currentIp.value = ip
            when (val result = withContext(Dispatchers.IO) { tryConnect(ip, port) }) {
                is ConnectResult.Ok -> {
                    dadb = result.dadb
                    liveSession = sessionSeq.incrementAndGet()
                    retryIndex = 0
                    _retryCount.value = 0
                    _lastAliveAt.value = System.currentTimeMillis()
                    _error.value = null
                    _state.value = AdbState.Connected
                }
                is ConnectResult.Auth -> {
                    _error.value = "电视端未确认授权，请在电视上点击「允许」"
                    _state.value = AdbState.AwaitingAuth
                }
                is ConnectResult.Fail -> {
                    _error.value = result.reason
                    _state.value = AdbState.Failed
                }
            }
        }
    }

    /** 关闭当前会话并进入指定状态；递增代次让在途操作的结果作废 */
    private fun closeLive(newState: AdbState, reason: String?) {
        liveSession = sessionSeq.incrementAndGet()
        val d = dadb
        dadb = null
        if (d != null) runCatching { d.close() }
        _state.value = newState
        if (reason != null) _error.value = reason
    }

    private fun markAlive(session: Int) {
        if (session != liveSession) return
        _lastAliveAt.value = System.currentTimeMillis()
    }

    /** IO 断线统一处理：只有当前会话才有权置灰，避免旧 socket 的迟到异常覆盖新连接状态 */
    private fun onIoBroken(d: Dadb, session: Int, e: Throwable) {
        if (session != liveSession) return
        liveSession = sessionSeq.incrementAndGet()
        if (dadb === d) dadb = null
        runCatching { d.close() }
        _error.value = "连接已断开（${e.message ?: "网络异常"}）"
        _state.value = AdbState.Disconnected
        // 立刻唤醒 keeper 进入重连，不再等下一个心跳周期
        wake.trySend(Unit)
    }

    private fun registerNetworkCallback() {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    // 网络（重新）可用：清退避并立刻唤醒，通常 1 次尝试即恢复
                    retryIndex = 0
                    _retryCount.value = 0
                    wake.trySend(Unit)
                }

                override fun onLost(network: Network) {
                    // 默认网络丢失：链路必然中断，立即置灰，不等心跳
                    val d = dadb ?: return
                    onIoBroken(d, liveSession, IOException("网络已断开"))
                }
            })
        }
    }

    private sealed interface ConnectResult {
        data class Ok(val dadb: Dadb) : ConnectResult
        data object Auth : ConnectResult
        data class Fail(val reason: String) : ConnectResult
    }

    /**
     * 单次连接尝试。局域网内握手通常 <300ms，所以超时收紧到 4s：
     * 「连不上」能在 4s 内给到明确反馈，重试交给 keeper 的退避循环（不再内部重试叠加等待）。
     */
    private fun tryConnect(ip: String, port: Int): ConnectResult {
        val d = try {
            Dadb.create(ip, port, keyPair, connectTimeout = CONNECT_TIMEOUT_MS, socketTimeout = SOCKET_TIMEOUT_MS)
        } catch (e: AdbConnectException) {
            Diag.w("adb.create/connect ip=$ip:$port", e)
            return ConnectResult.Fail("无法连接 $ip:$port（请确认电视已开启 ADB 调试、IP 正确且在同一局域网）")
        } catch (e: AdbException) {
            Diag.w("adb.create/adb ip=$ip:$port", e)
            return ConnectResult.Fail(e.message ?: "连接失败")
        } catch (e: IOException) {
            Diag.w("adb.create/io ip=$ip:$port", e)
            return ConnectResult.Fail(e.message ?: "连接失败")
        }
        return try {
            // 触发惰性连接与 RSA 认证
            d.shell("echo ok").allOutput
            ConnectResult.Ok(d)
        } catch (e: AdbAuthException) {
            Diag.w("adb.tryConnect/auth ip=$ip", e)
            runCatching { d.close() }
            ConnectResult.Auth
        } catch (e: AdbConnectException) {
            Diag.w("adb.tryConnect/connect ip=$ip", e)
            runCatching { d.close() }
            ConnectResult.Fail("无法连接 $ip:$port（请确认电视已开启 ADB 调试、IP 正确且在同一局域网）")
        } catch (e: AdbException) {
            Diag.w("adb.tryConnect/adb ip=$ip", e)
            runCatching { d.close() }
            ConnectResult.Fail(e.message ?: "连接失败")
        } catch (e: IOException) {
            Diag.w("adb.tryConnect/io ip=$ip", e)
            runCatching { d.close() }
            ConnectResult.Fail(e.message ?: "连接失败")
        }
    }

    private companion object {
        /** 心跳周期：平衡「掉线发现速度」与「电视端命令压力」 */
        const val HEARTBEAT_MS = 5_000L

        /** 连接中状态的重检间隔（连接本身是阻塞调用，这里只兜底） */
        const val CONNECTING_RECHECK_MS = 1_500L

        /** 等待电视授权时的重试间隔（用户点了「允许」后能尽快接上） */
        const val AUTH_RECHECK_MS = 5_000L

        /** 无可维持目标时的空闲等待（靠 wake 唤醒） */
        const val IDLE_WAIT_MS = 3_600_000L

        /** 自动重连退避：2s → 3s → 5s → 8s → 12s → 15s（封顶） */
        val RETRY_BACKOFF_MS = longArrayOf(2_000L, 3_000L, 5_000L, 8_000L, 12_000L, 15_000L)

        const val CONNECT_TIMEOUT_MS = 4_000
        const val SOCKET_TIMEOUT_MS = 10_000
    }
}
