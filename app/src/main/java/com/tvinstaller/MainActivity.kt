package com.tvinstaller

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.tvinstaller.adb.AdbState
import com.tvinstaller.ui.components.BottomNavBar
import com.tvinstaller.ui.components.BottomNavBarHeight
import com.tvinstaller.ui.components.NavItem
import com.tvinstaller.ui.input.InputSheet
import com.tvinstaller.ui.install.InstallSheet
import com.tvinstaller.ui.remote.RemoteScreen
import com.tvinstaller.ui.screens.AppsScreen
import com.tvinstaller.ui.settings.SettingsScreen
import com.tvinstaller.ui.theme.ThemeMode
import com.tvinstaller.ui.theme.TVInstallerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private enum class ScreenName { HOME, APPS, SETTINGS }

private enum class SheetName { NONE, INSTALL, INPUT }

/** 遥控主页底部为悬浮导航条（高 68dp）+ 上下 12dp 外边距预留的空间，避免按键被压住 */
private val NavBarReservedSpace: Dp = BottomNavBarHeight + 24.dp

/** 当前系统栏应使用深色图标（浅背景）：light 主题→false，dark→true，system→跟随系统夜间模式 */
private fun MainActivity.detectDarkMode(): Boolean = when (ThemeMode.from(AppGraph.prefs.themeMode)) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM ->
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
}

class MainActivity : ComponentActivity() {

    /** 前台心跳：验证连接真实可用（无线 ADB 空闲会静默掉线，仅靠 connect 成功不可信） */
    private val heartbeatScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var heartbeatJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沉浸式：内容延伸至状态栏/导航栏，由各页面自行 padding（时间不再被顶栏遮挡）
        // detectDarkMode 每次被系统评估时动态读取当前主题设置，设置页切换主题后系统栏图标明暗即时跟随
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { detectDarkMode() },
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { detectDarkMode() },
        )
        // 前台心跳：App 可见时每 15s 探测一次，掉线立即置未连接并自动重连一次
        lifecycle.addObserver(object : LifecycleEventObserver {
            override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                when (event) {
                    Lifecycle.Event.ON_START -> startHeartbeat()
                    Lifecycle.Event.ON_STOP -> stopHeartbeat()
                    else -> {}
                }
            }
        })
        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.from(AppGraph.prefs.themeMode)) }
            TVInstallerTheme(themeMode) {
                // 遥控 = 常驻主页；应用/设置是全屏页；安装/输入是底部弹层
                var screen by rememberSaveable { mutableStateOf(ScreenName.HOME) }
                var sheet by rememberSaveable { mutableStateOf(SheetName.NONE) }
                // 手势/按键返回：非主页一律先回主页，主页才退出（弹层由 ModalBottomSheet 自行接管返回）
                BackHandler(enabled = screen != ScreenName.HOME) {
                    screen = ScreenName.HOME
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    when (screen) {
                        ScreenName.HOME -> RemoteScreen(bottomContentPadding = NavBarReservedSpace)
                        ScreenName.APPS -> AppsScreen(onBack = { screen = ScreenName.HOME })
                        ScreenName.SETTINGS -> SettingsScreen(
                            onBack = { screen = ScreenName.HOME },
                            themeMode = themeMode,
                            onThemeChange = {
                                themeMode = it
                                AppGraph.prefs.themeMode = it.storageValue
                            },
                        )
                    }
                    // 悬浮导航条只在遥控主页出现；全屏页会自然盖住它
                    if (screen == ScreenName.HOME) {
                        BottomNavBar(
                            onSelect = { item ->
                                when (item) {
                                    NavItem.INSTALL -> sheet = SheetName.INSTALL
                                    NavItem.INPUT -> sheet = SheetName.INPUT
                                    NavItem.APPS -> screen = ScreenName.APPS
                                    NavItem.SETTINGS -> screen = ScreenName.SETTINGS
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
                when (sheet) {
                    SheetName.INSTALL -> InstallSheet(onDismiss = { sheet = SheetName.NONE })
                    SheetName.INPUT -> InputSheet(onDismiss = { sheet = SheetName.NONE })
                    SheetName.NONE -> Unit
                }
            }
        }
    }

    /** 前台心跳循环：仅当状态为 Connected 时探测；失败即转未连接并自动重连一次 */
    private fun startHeartbeat() {
        stopHeartbeat()
        heartbeatJob = heartbeatScope.launch {
            while (isActive) {
                delay(15_000)
                if (AppGraph.adb.state.value != AdbState.Connected) continue
                if (!AppGraph.adb.ping()) {
                    // 掉线：自动重连一次（RSA 已授权过，局域网内通常秒回）
                    val ip = AppGraph.adb.currentIp.value ?: continue
                    val port = AppGraph.prefs.getIps().firstOrNull { it.ip == ip }?.port ?: 5555
                    AppGraph.adb.connect(ip, port)
                }
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }
}
