package com.tvinstaller.ui.remote

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvinstaller.AppGraph
import com.tvinstaller.R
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
    var isCapturing by remember { mutableStateOf(false) }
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
        isCapturing = true
        message = null
        scope.launch {
            val bytes = AppGraph.adb.withConnection { RemoteOps.screencap(it) }
            screenBusy = false
            isCapturing = false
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

    val onScreenshotClick: () -> Unit = {
        if (Build.VERSION.SDK_INT < 29 &&
            context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            takeShot()
        }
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
            Spacer(Modifier.height(8.dp))
            // 顶栏：只显示应用名，不放 logo（主页常驻，无返回键）
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            ConnectionStatusBar(
                state = adbState,
                ip = adbIp,
                retryCount = retryCount,
                onRetry = { AppGraph.adb.retryNow() },
            )
            Spacer(Modifier.height(12.dp))
            // 截屏：独立一行、右上角，不与「已连接」同行；圆角胶囊 + 相机图标 + 文字，
            // 点击后转圈代表截图中，截图成功自动停止。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                ScreenshotButton(
                    onClick = onScreenshotClick,
                    enabled = !screenBusy,
                    capturing = isCapturing,
                )
            }
            Spacer(Modifier.height(6.dp))

            // ---- 上下弹性留白：按键组整体垂直居中，避免过于靠上不便操作 ----
            Spacer(Modifier.weight(1f))

            // ---- 方向键十字：全部按键统一 72dp，间距 26dp ----
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RemoteKeyButton(
                    label = "上",
                    icon = Icons.Filled.KeyboardArrowUp,
                    onClick = { sendKey(RemoteOps.KEY_DPAD_UP) },
                )
                Spacer(Modifier.height(26.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RemoteKeyButton(
                        label = "左",
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        onClick = { sendKey(RemoteOps.KEY_DPAD_LEFT) },
                    )
                    Spacer(Modifier.width(26.dp))
                    RemoteKeyButton(
                        label = "OK",
                        onClick = { sendKey(RemoteOps.KEY_DPAD_CENTER) },
                        color = MaterialTheme.colorScheme.secondary,
                        fontSize = 20.sp,
                    )
                    Spacer(Modifier.width(26.dp))
                    RemoteKeyButton(
                        label = "右",
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        onClick = { sendKey(RemoteOps.KEY_DPAD_RIGHT) },
                    )
                }
                Spacer(Modifier.height(26.dp))
                RemoteKeyButton(
                    label = "下",
                    icon = Icons.Filled.KeyboardArrowDown,
                    onClick = { sendKey(RemoteOps.KEY_DPAD_DOWN) },
                )
            }

            Spacer(Modifier.height(24.dp))
            // ---- 功能键行：与方向键完全同尺寸，SpaceEvenly 均分整行 ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RemoteKeyButton(
                    label = "返回",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = { sendKey(RemoteOps.KEY_BACK) },
                    color = if (dark) DarkKeyPurple else LightKeyPurple,
                )
                RemoteKeyButton(
                    label = "主页",
                    icon = Icons.Filled.Home,
                    onClick = { sendKey(RemoteOps.KEY_HOME) },
                    color = if (dark) DarkKeyTeal else LightKeyTeal,
                )
                RemoteKeyButton(
                    label = "菜单",
                    icon = Icons.Filled.Menu,
                    onClick = { sendKey(RemoteOps.KEY_MENU) },
                    color = if (dark) DarkKeyBrick else LightKeyBrick,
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
    size: Dp = 72.dp,
    iconSize: Dp = 32.dp,
    fontSize: TextUnit = 16.sp,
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
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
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
                    modifier = Modifier.size(iconSize),
                )
            } else {
                Text(
                    text = label.orEmpty(),
                    color = Color.White,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * 截屏按钮：圆角胶囊（非圆形），内含相机图标 + 「截屏」文字，明确标识功能。
 * 截图中把图标换成旋转圆环并显示「截屏中…」，截图成功/失败自动停止。
 */
@Composable
private fun ScreenshotButton(
    onClick: () -> Unit,
    enabled: Boolean,
    capturing: Boolean,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 1.06f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shotScale",
    )
    val haptic = LocalHapticFeedback.current
    val transition = rememberInfiniteTransition(label = "shotSpin")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = Color.White,
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
        modifier = Modifier
            .height(72.dp)
            .width(72.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.55f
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
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (capturing) {
                Canvas(
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = spin },
                ) {
                    drawArc(
                        color = Color.White,
                        startAngle = 0f,
                        sweepAngle = 290f,
                        useCenter = false,
                        style = Stroke(width = size.width * 0.13f, cap = StrokeCap.Round),
                    )
                }
            } else {
                CameraIcon(modifier = Modifier.size(24.dp), color = Color.White)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (capturing) "截屏中" else "截屏",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** 简约相机图标（截屏入口，线条风格与整体统一） */
@Composable
private fun CameraIcon(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) {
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
