package com.tvinstaller

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.tvinstaller.adb.AdbState
import com.tvinstaller.mirror.MirrorGate
import com.tvinstaller.mirror.MirrorSupport
import com.tvinstaller.ui.apps.RunningAppsSheet
import kotlinx.coroutines.launch
import com.tvinstaller.ui.components.BottomNavBar
import com.tvinstaller.ui.components.BottomNavBarHeight
import com.tvinstaller.ui.components.NavItem
import com.tvinstaller.ui.install.InstallSheet
import com.tvinstaller.ui.mirror.MirrorOverlay
import com.tvinstaller.ui.remote.Haptics
import com.tvinstaller.ui.remote.RemoteScreen
import com.tvinstaller.ui.settings.SettingsScreen
import com.tvinstaller.ui.theme.ThemeMode
import com.tvinstaller.ui.theme.TVInstallerTheme
import com.tvinstaller.ui.update.UpdateDialog

private enum class ScreenName { HOME, SETTINGS }

private enum class SheetName { NONE, INSTALL, RUNNING }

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 沉浸式：内容延伸至状态栏/导航栏，由各页面自行 padding（时间不再被顶栏遮挡）
        // detectDarkMode 每次被系统评估时动态读取当前主题设置，设置页切换主题后系统栏图标明暗即时跟随
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { detectDarkMode() },
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { detectDarkMode() },
        )
        // 导航栏本身透明后，部分 ROM 还会再压一层浅色「对比度遮罩」，在页面底色与手势条之间
        // 留出一条更白的横带。关掉遮罩，页面底色就能一直铺到屏幕最下沿（手势条仍由系统绘制）
        window.isNavigationBarContrastEnforced = false
        // 震动器全局初始化：放在 Activity 起点，设置页试手感、任何入口的第一记才发得出去
        Haptics.init(applicationContext)
        // 前台保活：回到前台立即探活一次（不等心跳周期），之后 5s 一次；掉线自动退避重连。
        // 退到后台即停，避免后台耗电与无意义重连。
        lifecycle.addObserver(object : LifecycleEventObserver {
            override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        AppGraph.adb.startKeeper()
                        // 应用内在线更新：进程内只启动一次，内部有 5s 延迟与 24h 节流
                        AppGraph.update.startAutoCheck()
                    }
                    Lifecycle.Event.ON_STOP -> AppGraph.adb.stopKeeper()
                    else -> {}
                }
            }
        })
        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.from(AppGraph.prefs.themeMode)) }
            var hapticLevel by remember { mutableIntStateOf(AppGraph.prefs.hapticLevel) }
            // 应用一启动就把震动档位交给 Haptics：不用等进遥控页才生效
            LaunchedEffect(hapticLevel) { Haptics.level = hapticLevel }
            TVInstallerTheme(themeMode) {
                // 遥控 = 常驻主页；设置是全屏页；安装是底部弹层
                var screen by rememberSaveable { mutableStateOf(ScreenName.HOME) }
                var sheet by rememberSaveable { mutableStateOf(SheetName.NONE) }
                // 遥控页内的浮层（使用说明）是否展开：展开时悬浮底栏先让开
                var overlayOpen by remember { mutableStateOf(false) }
                // 画面浮层：用普通 remember，重建后不恢复「弹窗开着但会话没了」的状态
                var mirrorOpen by remember { mutableStateOf(false) }
                val updateState by AppGraph.update.uiState.collectAsState()
                // 画面能力判定：连上设备后判一次，不支持就把「画面」入口置灰（不拉流、不起 server）
                val adbState by AppGraph.adb.state.collectAsState()
                val adbIp by AppGraph.adb.currentIp.collectAsState()
                val mirrorSupported by MirrorGate.supported.collectAsState()
                val mirrorScope = rememberCoroutineScope()
                LaunchedEffect(adbState, adbIp) {
                    if (adbState == AdbState.Connected) {
                        MirrorGate.refresh(AppGraph.adb.peekConnection(), adbIp.orEmpty())
                    } else {
                        MirrorGate.resetSupport()
                    }
                }

                // 上报当前页面，供自动更新判断“回到主页面再弹窗”
                LaunchedEffect(screen) { AppGraph.update.setCurrentScreen(screen.name) }

                // 手势/按键返回：非主页一律先回主页，主页才退出（弹层由 ModalBottomSheet 自行接管返回）
                BackHandler(enabled = screen != ScreenName.HOME) {
                    screen = ScreenName.HOME
                }
                // 根容器铺主题底色：即使某个页面自己的背景没铺满，导航栏/状态栏区域也不会露出窗口白底
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    when (screen) {
                        ScreenName.HOME -> RemoteScreen(
                            bottomContentPadding = NavBarReservedSpace,
                            onOverlayChange = { overlayOpen = it },
                            mirrorActive = mirrorOpen,
                        )
                        ScreenName.SETTINGS -> SettingsScreen(
                            onBack = { screen = ScreenName.HOME },
                            themeMode = themeMode,
                            onThemeChange = {
                                themeMode = it
                                AppGraph.prefs.themeMode = it.storageValue
                            },
                            hapticLevel = hapticLevel,
                            onHapticChange = {
                                hapticLevel = it
                                AppGraph.prefs.hapticLevel = it
                            },
                        )
                    }
                    // 悬浮导航条只在遥控主页出现；全屏页、说明弹层、画面浮层展开时都要让位
                    if (screen == ScreenName.HOME && !overlayOpen && !mirrorOpen) {
                        BottomNavBar(
                            onSelect = { item ->
                                when (item) {
                                    NavItem.INSTALL -> sheet = SheetName.INSTALL
                                    NavItem.SETTINGS -> screen = ScreenName.SETTINGS
                                }
                            },
                            onOpenRunningApps = { sheet = SheetName.RUNNING },
                            onOpenMirror = {
                                // 只有「明确判过、可以用」才开弹窗。
                                // null / Unknown / No 一律不开：不推 jar、不起 server、不请求虚拟显示。
                                when (val s = mirrorSupported) {
                                    is MirrorSupport.Yes -> mirrorOpen = true
                                    else -> mirrorScope.launch {
                                        // 还没判出来就现场判一次，判完再决定，绝不默认放行
                                        val fresh = MirrorGate.refresh(
                                            AppGraph.adb.peekConnection(),
                                            adbIp.orEmpty(),
                                        )
                                        if (fresh is MirrorSupport.Yes) {
                                            mirrorOpen = true
                                        } else {
                                            val tip = when {
                                                s is MirrorSupport.No -> s.reason
                                                fresh is MirrorSupport.No -> fresh.reason
                                                else -> "这台设备不支持画面预览"
                                            }
                                            Toast.makeText(
                                                this@MainActivity,
                                                tip,
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                }
                            },
                            mirrorEnabled = mirrorSupported is MirrorSupport.Yes,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
                when (sheet) {
                    SheetName.INSTALL -> InstallSheet(onDismiss = { sheet = SheetName.NONE })
                    SheetName.RUNNING -> RunningAppsSheet(onDismiss = { sheet = SheetName.NONE })
                    SheetName.NONE -> Unit
                }
                // 画面浮层：覆盖层，不进主布局流（避免遥控页 edgeGap 重算导致底下抖动）
                if (mirrorOpen) {
                    MirrorOverlay(onClose = { mirrorOpen = false })
                }
                // 在线更新弹窗挂在最外层，设置页手动检查时也能覆盖显示
                UpdateDialog(
                    state = updateState,
                    onDownload = { AppGraph.update.download(it) },
                    onDismiss = { AppGraph.update.dismiss(it) },
                    onRetry = { AppGraph.update.retry(it) },
                    onCancelFailed = { AppGraph.update.cancelFailed() },
                )
            }
        }
    }
}
