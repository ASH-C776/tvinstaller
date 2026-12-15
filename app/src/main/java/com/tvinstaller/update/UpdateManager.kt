package com.tvinstaller.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.tvinstaller.update.model.UpdateInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** 更新弹窗的 UI 状态：空闲 / 发现新版 / 下载中 / 下载失败 */
sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data class Available(val info: UpdateInfo) : UpdateUiState()
    data class Downloading(val info: UpdateInfo, val progress: Int) : UpdateUiState()
    data class Failed(val info: UpdateInfo, val message: String) : UpdateUiState()
}

/** 设置页手动检查的一次性结果 */
sealed class ManualCheck {
    data object Checking : ManualCheck()
    data object UpToDate : ManualCheck()
    data class Error(val message: String) : ManualCheck()
    data class Found(val info: UpdateInfo) : ManualCheck()
}

/**
 * 在线更新总控：自动检测时机（5s 延迟 / 24h 节流 / 等回主页 / 记住取消版本）、
 * 手动检查、下载进度、失败重试，以及下载完成后经 FileProvider 拉起系统安装器。
 * 界面层只观察 [uiState] 与 [manual]，不直接接触 Gitee/GitHub。
 */
class UpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val source = DefaultUpdateSource(appContext)
    private val prefs = UpdatePrefs(appContext)

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _manual = MutableStateFlow<ManualCheck?>(null)
    val manual: StateFlow<ManualCheck?> = _manual.asStateFlow()

    /** 当前主页面名（HOME/APPS/SETTINGS），由 MainActivity 上报；自动检测等回到 HOME 再弹窗 */
    private val _currentScreen = MutableStateFlow("HOME")
    fun setCurrentScreen(name: String) {
        _currentScreen.value = name
    }

    @Volatile
    private var autoStarted = false

    /** 进程内只启动一次自动检测；内部再做 24h 节流，失败全部静默。 */
    fun startAutoCheck() {
        if (autoStarted) return
        autoStarted = true
        scope.launch {
            delay(UpdateConfig.START_DELAY_MS)
            val now = System.currentTimeMillis()
            val last = prefs.lastCheckMs
            if (last > 0 && now - last < UpdateConfig.CHECK_INTERVAL_MS) return@launch

            val info = runCatching { source.fetchLatest(currentVersionCode()) }.getOrNull()
            prefs.lastCheckMs = now
            if (info == null) return@launch
            if (info.versionCode == prefs.dismissedCode) return@launch

            // 等用户回到遥控主页再弹，避免在设置/应用页操作时被打断
            while (_currentScreen.value != "HOME") {
                delay(UpdateConfig.HOME_POLL_MS)
            }
            _uiState.value = UpdateUiState.Available(info)
        }
    }

    /** 设置页手动检查：绕过 24h 节流与“等主页”，有新版直接弹全局弹窗。 */
    fun checkManually() {
        if (_uiState.value is UpdateUiState.Downloading) return
        _manual.value = ManualCheck.Checking
        scope.launch {
            val outcome = runCatching { source.fetchLatestOutcome(currentVersionCode()) }
                .getOrElse {
                    _manual.value = ManualCheck.Error("网络异常，请稍后重试")
                    return@launch
                }
            _manual.value = when {
                outcome.info != null -> {
                    _uiState.value = UpdateUiState.Available(outcome.info)
                    ManualCheck.Found(outcome.info)
                }
                !outcome.anySuccess -> ManualCheck.Error("无法连接更新服务器，请检查网络")
                else -> ManualCheck.UpToDate
            }
        }
    }

    fun clearManual() {
        _manual.value = null
    }

    /** 确认更新：开始下载并实时更新进度。 */
    fun download(info: UpdateInfo) {
        if (_uiState.value is UpdateUiState.Downloading) return
        _uiState.value = UpdateUiState.Downloading(info, 0)
        scope.launch {
            try {
                val file = source.download(info) { percent ->
                    val current = _uiState.value
                    if (current is UpdateUiState.Downloading) {
                        _uiState.value = current.copy(progress = percent)
                    }
                }
                installApk(file)
                // 拉起系统安装器后复位，避免重组重复拉起
                _uiState.value = UpdateUiState.Idle
            } catch (e: Exception) {
                _uiState.value = UpdateUiState.Failed(info, e.message ?: "下载失败")
            }
        }
    }

    /** 确认态点取消：记住该版本，本次不再打扰。 */
    fun dismiss(info: UpdateInfo) {
        prefs.dismissedCode = info.versionCode
        _uiState.value = UpdateUiState.Idle
    }

    /** 失败态点取消：不记住版本，下次启动仍可提示。 */
    fun cancelFailed() {
        _uiState.value = UpdateUiState.Idle
    }

    /** 失败态点重试。 */
    fun retry(info: UpdateInfo) = download(info)

    /** 经 FileProvider 生成 content:// URI，拉系统安装器覆盖安装。 */
    private fun installApk(file: File) {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }

    /** 读取实际安装包的 versionCode（debug/release 都准确，无需开启 BuildConfig）。 */
    fun currentVersionCode(): Int = try {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            info.versionCode
        }
    } catch (_: Exception) {
        0
    }

    fun currentVersionName(): String = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }
}
