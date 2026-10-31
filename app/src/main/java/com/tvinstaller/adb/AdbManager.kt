package com.tvinstaller.adb

import android.content.Context
import dadb.AdbAuthException
import dadb.AdbConnectException
import dadb.AdbException
import dadb.AdbKeyPair
import dadb.Dadb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** ADB 连接状态机 */
enum class AdbState {
    NotConfigured, Disconnected, Connecting, AwaitingAuth, Connected, Failed,
}

/** 连接会话管理：状态机 StateFlow + dadb 连接生命周期 */
class AdbManager(private val appContext: Context) {

    private val _state = MutableStateFlow(AdbState.Disconnected)
    val state: StateFlow<AdbState> = _state.asStateFlow()

    private val _currentIp = MutableStateFlow<String?>(null)
    val currentIp: StateFlow<String?> = _currentIp.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var dadb: Dadb? = null

    /** 连接互斥：避免快速切换 IP 时两个 connect 并发覆盖 dadb */
    private val connectMutex = Mutex()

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

    fun disconnect() {
        runCatching { dadb?.close() }
        dadb = null
        _state.value = AdbState.Disconnected
        _error.value = null
    }

    /** 连接指定电视；TCP 失败自动重试 1 次。并发连接串行化。 */
    suspend fun connect(ip: String, port: Int = 5555) {
        connectMutex.withLock {
            disconnect()
            _currentIp.value = ip
            _state.value = AdbState.Connecting
            _error.value = null
            when (val result = withContext(Dispatchers.IO) { tryConnect(ip, port) }) {
                is ConnectResult.Ok -> {
                    dadb = result.dadb
                    _state.value = AdbState.Connected
                }
                is ConnectResult.Auth -> {
                    _state.value = AdbState.AwaitingAuth
                    _error.value = "电视端未确认授权，请在电视上点击「允许」后重试"
                }
                is ConnectResult.Fail -> {
                    _state.value = AdbState.Failed
                    _error.value = result.reason
                }
            }
        }
    }

    /** 在已连接状态下执行 ADB 操作；未连接或操作异常时返回 null，断线时同步更新连接状态。 */
    suspend fun <T> withConnection(block: suspend (Dadb) -> T): T? {
        val d = dadb ?: return null
        return withContext(Dispatchers.IO) {
            try {
                block(d)
            } catch (e: AdbException) {
                // 连接中途断开：关闭会话并同步状态，让 UI 即时显示「未连接」
                runCatching { d.close() }
                dadb = null
                _state.value = AdbState.Disconnected
                _error.value = "连接已断开（${e.message ?: "网络异常"}）"
                null
            }
        }
    }

    /**
     * 心跳探测：发一条极轻量命令验证连接是否真实可用（无线 ADB 空闲会静默掉线）。
     * 成功返回 true；失败则关闭会话并同步状态为未连接（颜色立即变灰，不再保留假绿色）。
     */
    suspend fun ping(): Boolean {
        val d = dadb ?: return false
        return withContext(Dispatchers.IO) {
            try {
                d.shell("echo ok")
                true
            } catch (e: AdbException) {
                runCatching { d.close() }
                dadb = null
                _state.value = AdbState.Disconnected
                _error.value = "连接已断开（${e.message ?: "网络异常"}）"
                false
            }
        }
    }

    private sealed interface ConnectResult {
        data class Ok(val dadb: Dadb) : ConnectResult
        data object Auth : ConnectResult
        data class Fail(val reason: String) : ConnectResult
    }

    private fun tryConnect(ip: String, port: Int): ConnectResult {
        repeat(2) { attempt ->
            val d = Dadb.create(ip, port, keyPair, connectTimeout = 10_000, socketTimeout = 10_000)
            try {
                // 触发惰性连接与 RSA 认证
                d.shell("echo ok")
                return ConnectResult.Ok(d)
            } catch (e: AdbAuthException) {
                runCatching { d.close() }
                return ConnectResult.Auth
            } catch (e: AdbConnectException) {
                runCatching { d.close() }
                if (attempt == 1) {
                    return ConnectResult.Fail("无法连接 $ip:$port（请确认电视已开启 ADB 调试、IP 正确且在同一局域网）")
                }
            } catch (e: AdbException) {
                runCatching { d.close() }
                return ConnectResult.Fail(e.message ?: "连接失败")
            }
        }
        return ConnectResult.Fail("连接失败")
    }
}
