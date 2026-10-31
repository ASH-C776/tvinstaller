package com.tvinstaller.ui.remote

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tvinstaller.AppGraph
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.RemoteOps
import com.tvinstaller.ui.components.ConnectionStatusBar
import com.tvinstaller.ui.theme.DarkKeyBlue
import com.tvinstaller.ui.theme.DarkKeyBrick
import com.tvinstaller.ui.theme.DarkKeyPurple
import com.tvinstaller.ui.theme.DarkKeyTeal
import com.tvinstaller.ui.theme.LightKeyBlue
import com.tvinstaller.ui.theme.LightKeyBrick
import com.tvinstaller.ui.theme.LightKeyPurple
import com.tvinstaller.ui.theme.LightKeyTeal
import com.tvinstaller.ui.theme.LocalIsDarkTheme
import com.tvinstaller.util.MediaSaver
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 遥控主页：方向键 + 功能键 + 截屏（单页一屏不滚动）。
 * 这是 App 的常驻主页，底部由悬浮导航条覆盖在上面，因此不需要返回键。
 *
 * @param bottomContentPadding 底部避让高度（给悬浮导航条留位）
 */
@Composable
fun RemoteScreen(bottomContentPadding: Dp = 0.dp) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val adbState by AppGraph.adb.state.collectAsState()
    val adbIp by AppGraph.adb.currentIp.collectAsState()
    val retryCount by AppGraph.adb.retryCount.collectAsState()
    val dark = LocalIsDarkTheme.current

    var screenBusy by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    val connected = adbState == AdbState.Connected
    fun sendKey(code: Int) {
        if (!connected) {
            // 未连接时也给明确反馈，而不是静默无响应
            message = "未连接电视，点顶部状态条可立即重试"
            return
        }
        if (screenBusy) return
        screenBusy = true
        scope.launch {
            val ok = AppGraph.adb.withConnection { RemoteOps.keyEvent(it, code) } == true
            screenBusy = false
            message = if (ok) null else "按键发送失败，连接可能已断开"
        }
    }

    fun takeShot() {
        if (!connected) {
            message = "未连接电视，点顶部状态条可立即重试"
            return
        }
        if (screenBusy) return
        screenBusy = true
        message = null
        scope.launch {
            val bytes = AppGraph.adb.withConnection { RemoteOps.screencap(it) }
            screenBusy = false
            if (bytes == null) {
                message = "截屏失败，请检查连接"
            } else {
                val name = "电视截图_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
                message = if (MediaSaver.savePng(context, bytes, name)) {
                    "已保存到 相册/电视截屏"
                } else {
                    "截屏已生成但保存失败（无权限？）"
                }
            }
        }
    }

    // 低版本（API 26-28）截屏保存需存储权限
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) takeShot() else message = "需要存储权限才能保存截图"
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = bottomContentPadding)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            // 顶栏：标题 + 截屏（主页常驻，无返回键）
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "遥控",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                // 截屏：图标与遥控页全部图标统一尺寸（32dp，不分档位）
                IconButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT < 29 &&
                            context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            permissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            takeShot()
                        }
                    },
                    enabled = connected && !screenBusy,
                ) {
                    CameraIcon(modifier = Modifier.size(32.dp))
                }
            }
            Spacer(Modifier.height(2.dp))
            ConnectionStatusBar(
                state = adbState,
                ip = adbIp,
                retryCount = retryCount,
                onRetry = { AppGraph.adb.retryNow() },
            )
            Spacer(Modifier.height(4.dp))

            // ---- 上下弹性留白：按键组整体垂直居中，避免过于靠上不便操作 ----
            Spacer(Modifier.weight(1f))

            // ---- 方向键十字（间距拉开发散，键位放大） ----
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RemoteKeyButton(
                    label = "上",
                    icon = Icons.Filled.KeyboardArrowUp,
                    onClick = { sendKey(RemoteOps.KEY_DPAD_UP) },
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RemoteKeyButton(
                        label = "左",
                        icon = Icons.Filled.KeyboardArrowLeft,
                        onClick = { sendKey(RemoteOps.KEY_DPAD_LEFT) },
                    )
                    Spacer(Modifier.width(16.dp))
                    RemoteKeyButton(
                        label = "OK",
                        onClick = { sendKey(RemoteOps.KEY_DPAD_CENTER) },
                        color = MaterialTheme.colorScheme.secondary,
                        size = 72.dp,
                    )
                    Spacer(Modifier.width(16.dp))
                    RemoteKeyButton(
                        label = "右",
                        icon = Icons.Filled.KeyboardArrowRight,
                        onClick = { sendKey(RemoteOps.KEY_DPAD_RIGHT) },
                    )
                }
                Spacer(Modifier.height(16.dp))
                RemoteKeyButton(
                    label = "下",
                    icon = Icons.Filled.KeyboardArrowDown,
                    onClick = { sendKey(RemoteOps.KEY_DPAD_DOWN) },
                )
            }

            Spacer(Modifier.height(30.dp))
            // ---- 功能键行：返回/主页/菜单三键同尺寸同高（往下一点），图标统一 32dp ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RemoteKeyButton(
                    label = "返回",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = { sendKey(RemoteOps.KEY_BACK) },
                    color = if (dark) DarkKeyPurple else LightKeyPurple,
                    size = 70.dp,
                    modifier = Modifier.weight(1f),
                )
                RemoteKeyButton(
                    label = "主页",
                    icon = Icons.Filled.Home,
                    onClick = { sendKey(RemoteOps.KEY_HOME) },
                    color = if (dark) DarkKeyTeal else LightKeyTeal,
                    size = 70.dp,
                    modifier = Modifier.weight(1f),
                )
                RemoteKeyButton(
                    label = "菜单",
                    icon = Icons.Filled.Menu,
                    onClick = { sendKey(RemoteOps.KEY_MENU) },
                    color = if (dark) DarkKeyBrick else LightKeyBrick,
                    size = 70.dp,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.weight(1f))

            if (!connected) {
                Text(
                    text = "未连接电视，遥控功能不可用",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
            message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** 遥控圆形按键：支持文字或图标内容；按下放大动效 + 触觉震动反馈 */
@Composable
private fun RemoteKeyButton(
    label: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    color: Color? = null,
    size: Dp = 64.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val bg = color ?: MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.12f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "keyScale",
    )
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = CircleShape,
        color = bg,
        modifier = modifier
            .height(size)
            .width(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    // 图标统一 32dp：与截屏/顶栏返回同尺寸，不分档位
                    modifier = Modifier.size(32.dp),
                )
            } else {
                Text(
                    text = label.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** 简约相机图标（截屏入口，线条风格与整体统一） */
@Composable
private fun CameraIcon(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // 线宽与 Material 图标（24dp 内 2dp ≈ 0.083w）一致，保证与功能键图标观感统一
        val sw = w * 0.075f
        // 机身
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.18f, h * 0.3f),
            size = Size(w * 0.64f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
            style = Stroke(width = sw),
        )
        // 顶部取景器小凸起
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.38f, h * 0.2f),
            size = Size(w * 0.24f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = Stroke(width = sw),
        )
        // 镜头
        drawCircle(
            color = color,
            radius = w * 0.10f,
            center = Offset(w * 0.5f, h * 0.55f),
            style = Stroke(width = sw),
        )
    }
}
