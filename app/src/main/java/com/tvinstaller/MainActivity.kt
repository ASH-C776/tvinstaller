package com.tvinstaller

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.tvinstaller.ui.install.InstallScreen
import com.tvinstaller.ui.remote.RemoteScreen
import com.tvinstaller.ui.screens.HomeScreen
import com.tvinstaller.ui.settings.SettingsScreen
import com.tvinstaller.ui.theme.ThemeMode
import com.tvinstaller.ui.theme.TVInstallerTheme

private enum class ScreenName { HOME, INSTALL, REMOTE, SETTINGS }

/** 当前系统栏应使用深色图标（浅背景）：light 主题→false，dark→true，system→跟随系统夜间模式 */
private fun MainActivity.detectDarkMode(): Boolean = when (ThemeMode.from(AppGraph.prefs.themeMode)) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM ->
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沉浸式：内容延伸至状态栏/导航栏，由各页面自行 padding（时间不再被顶栏遮挡）
        // detectDarkMode 每次被系统评估时动态读取当前主题设置，设置页切换主题后系统栏图标明暗即时跟随
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { detectDarkMode() },
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { detectDarkMode() },
        )
        // 调试钩子：am start --es start REMOTE/SETTINGS 直达页面（发布前移除）
        val startScreen = intent.getStringExtra("start")?.let {
            runCatching { ScreenName.valueOf(it) }.getOrNull()
        } ?: ScreenName.HOME
        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.from(AppGraph.prefs.themeMode)) }
            TVInstallerTheme(themeMode) {
                var screen by rememberSaveable { mutableStateOf(startScreen) }
                // 手势/按键返回：非主页一律先回主页，主页才退出
                BackHandler(enabled = screen != ScreenName.HOME) {
                    screen = ScreenName.HOME
                }
                when (screen) {
                    ScreenName.HOME -> HomeScreen(
                        onOpenInstall = { screen = ScreenName.INSTALL },
                        onOpenRemote = { screen = ScreenName.REMOTE },
                        onOpenSettings = { screen = ScreenName.SETTINGS },
                    )
                    ScreenName.INSTALL -> InstallScreen(
                        onBack = { screen = ScreenName.HOME },
                    )
                    ScreenName.REMOTE -> RemoteScreen(
                        onBack = { screen = ScreenName.HOME },
                    )
                    ScreenName.SETTINGS -> SettingsScreen(
                        onBack = { screen = ScreenName.HOME },
                        themeMode = themeMode,
                        onThemeChange = {
                            themeMode = it
                            AppGraph.prefs.themeMode = it.storageValue
                        },
                    )
                }
            }
        }
    }
}
