package com.tvinstaller.ui.remote

import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvinstaller.AppGraph
import com.tvinstaller.R
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.RemoteOps
import com.tvinstaller.ui.components.ConnectionStatusBar
import com.tvinstaller.ui.theme.DarkKeyBrick
import com.tvinstaller.ui.theme.DarkKeyPurple
import com.tvinstaller.ui.theme.DarkKeyTeal
import com.tvinstaller.ui.theme.LightKeyBrick
import com.tvinstaller.ui.theme.LightKeyPurple
import com.tvinstaller.ui.theme.LightKeyTeal
import com.tvinstaller.ui.theme.LocalIsDarkTheme
import com.tvinstaller.util.MediaSaver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 遥控主页（手势版）。
 *
 * 只有两个键，用方向滑动替代原来的十字键：
 *  - OK 键：单击 = 确认；按住滑动 = 方向（越过 28dp 吸附锁定，保持不动则连发）
 *  - 主页键：单击 = 主页；向左拖 = 返回；向右拖 = 菜单
 *
 * 盲操作前提：眼睛看电视、手不看屏幕。所以
 *  - 命中区是整块切屏（上 45%~73% 归 OK，76%~92% 归主页），不用瞄准
 *  - 每类反馈只管一件事：震动管「生效了」，视觉管「现在什么状态」
 */
@Composable
fun RemoteScreen(bottomContentPadding: Dp = 0.dp) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val adbState by AppGraph.adb.state.collectAsState()
    val adbIp by AppGraph.adb.currentIp.collectAsState()
    val retryCount by AppGraph.adb.retryCount.collectAsState()
    val dark = LocalIsDarkTheme.current

    val connected = adbState == AdbState.Connected
    // 手势闭包生命周期长于单次重组，用 state 保证读到最新的连接状态
    var connectedNow by remember { mutableStateOf(connected) }
    LaunchedEffect(connected) { connectedNow = connected }

    LaunchedEffect(Unit) { Haptics.init(context) }

    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    // ---- 手势状态（驱动视觉） ----
    var okPressed by remember { mutableStateOf(false) }
    var dirMode by remember { mutableStateOf(false) }
    var lockedDir by remember { mutableStateOf(0) }
    var homePressed by remember { mutableStateOf(false) }
    var homeArm by remember { mutableStateOf(0) }   // -1 左（返回），1 右（菜单）

    // 跟手位移：手势里直接写 state（手势作用域是受限挂起，不能调 Animatable.snapTo），
    // 松手后由 animate() 在外部协程里回弹
    var dragXs by remember { mutableFloatStateOf(0f) }
    var dragYs by remember { mutableFloatStateOf(0f) }

    var repeatJob by remember { mutableStateOf<Job?>(null) }

    fun stopRepeat() {
        repeatJob?.cancel()
        repeatJob = null
    }

    /** 单次发送；失败时双震 + 文字提示，绝不静默失败 */
    fun fire(code: Int) {
        scope.launch {
            if (!connectedNow) {
                message = "未连接电视，点顶部状态条可立即重试"
                Haptics.fail()
                return@launch
            }
            val ok = AppGraph.adb.withConnection { RemoteOps.keyEvent(it, code) } == true
            if (ok) {
                message = null
            } else {
                message = "按键发送失败，连接可能已断开"
                Haptics.fail()
            }
        }
    }

    /** 方向锁定后的连发：前两发稍慢，之后收紧到 120ms，模拟按住节奏 */
    fun startRepeat(code: Int) {
        stopRepeat()
        repeatJob = scope.launch {
            var sent = 0
            while (isActive) {
                val t0 = SystemClock.elapsedRealtime()
                if (!connectedNow) {
                    message = "连接已断开，连发中止"
                    Haptics.fail()
                    break
                }
                val ok = AppGraph.adb.withConnection { RemoteOps.keyEvent(it, code) } == true
                if (!ok) {
                    message = "按键发送失败，连发中止"
                    Haptics.fail()
                    break
                }
                sent++
                val interval = if (sent <= 2) 170L else 120L
                val cost = SystemClock.elapsedRealtime() - t0
                delay((interval - cost).coerceAtLeast(0L))
            }
        }
    }

    fun takeShot() {
        if (!connected) {
            message = "未连接电视，点顶部状态条可立即重试"
            Haptics.fail()
            return
        }
        if (isCapturing) return
        isCapturing = true
        message = null
        scope.launch {
            val bytes = AppGraph.adb.withConnection { RemoteOps.screencap(it) }
            isCapturing = false
            if (bytes == null) {
                message = "截屏失败，请检查连接"
                Haptics.fail()
            } else {
                val name = "电视截图_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
                val saved = MediaSaver.savePng(context, bytes, name)
                message = if (saved) "已保存到 相册/电视截屏" else "截屏已生成但保存失败（无权限？）"
                if (saved) Haptics.done() else Haptics.fail()
            }
        }
    }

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

    val density = LocalDensity.current
    val thresholdPx = with(density) { 28.dp.toPx() }
    val previewPx = with(density) { 14.dp.toPx() }
    val deadPx = with(density) { 20.dp.toPx() }
    val maxDragPx = with(density) { 26.dp.toPx() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = bottomContentPadding)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val h = size.height.toFloat()
                        val y = down.position.y
                        val okTop = h * 0.45f
                        val okBottom = h * 0.73f
                        val homeTop = h * 0.76f
                        val homeBottom = h * 0.92f

                        val inOk = y >= okTop && y <= okBottom
                        val inHome = y >= homeTop && y <= homeBottom
                        if (!inOk && !inHome) {
                            // 顶部留白 / 中立带 / 底部导航区：不接管
                            waitForUpOrCancellation()
                            return@awaitEachGesture
                        }

                        if (inOk) {
                            /* ---------------- OK 键 ---------------- */
                            okPressed = true
                            message = null
                            val start = down.position
                            var locked = 0
                            var sawDir = false

                            val unlockJob = scope.launch {
                                delay(350)
                                if (locked == 0 && !sawDir) {
                                    dirMode = true
                                    Haptics.unlock()
                                }
                            }

                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val dx = ch.position.x - start.x
                                    val dy = ch.position.y - start.y
                                    val dist = hypot(dx, dy)

                                    dragXs = (dx * 0.75f).coerceIn(-maxDragPx, maxDragPx)
                                    dragYs = (dy * 0.75f).coerceIn(-maxDragPx, maxDragPx)

                                    if (locked == 0) {
                                        if (dist > thresholdPx) {
                                            locked = dirOf(dx, dy)
                                            sawDir = true
                                            dirMode = true
                                            lockedDir = locked
                                            Haptics.bump()
                                            startRepeat(locked)
                                        }
                                    } else {
                                        if (dist < deadPx) {
                                            stopRepeat()
                                            locked = 0
                                            lockedDir = 0
                                            Haptics.tick()
                                        } else if (dist > thresholdPx * 1.15f) {
                                            val nd = dirOf(dx, dy)
                                            if (nd != locked) {
                                                stopRepeat()
                                                locked = nd
                                                lockedDir = nd
                                                Haptics.tick()
                                                startRepeat(nd)
                                            }
                                        }
                                    }
                                }
                            } finally {
                                unlockJob.cancel()
                                stopRepeat()
                                val wasDir = sawDir || locked != 0
                                okPressed = false
                                dirMode = false
                                lockedDir = 0
                                scope.launch {
                                    androidx.compose.animation.core.animate(
                                        initialValue = dragXs,
                                        targetValue = 0f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    ) { v, _ -> dragXs = v }
                                }
                                scope.launch {
                                    androidx.compose.animation.core.animate(
                                        initialValue = dragYs,
                                        targetValue = 0f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                                    ) { v, _ -> dragYs = v }
                                }
                                // 从未进入方向模式 = 单击确认
                                if (!wasDir) {
                                    Haptics.tick()
                                    fire(RemoteOps.KEY_DPAD_CENTER)
                                }
                            }
                        } else {
                            /* ---------------- 主页键 ---------------- */
                            homePressed = true
                            message = null
                            val start = down.position
                            var preview = 0
                            var fired = false
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val dx = ch.position.x - start.x
                                    val dy = ch.position.y - start.y

                                    if (!fired) {
                                        if (abs(dx) > thresholdPx && abs(dx) > abs(dy) * 1.5f) {
                                            preview = if (dx > 0) 1 else -1
                                            homeArm = preview
                                            fired = true
                                            Haptics.arm()
                                            fire(if (preview > 0) RemoteOps.KEY_MENU else RemoteOps.KEY_BACK)
                                        } else if (abs(dx) > previewPx && abs(dx) > abs(dy)) {
                                            val p = if (dx > 0) 1 else -1
                                            if (p != preview) {
                                                preview = p
                                                homeArm = p
                                            }
                                        }
                                    }
                                }
                            } finally {
                                homePressed = false
                                homeArm = 0
                                if (!fired) {
                                    Haptics.tick()
                                    fire(RemoteOps.KEY_HOME)
                                }
                            }
                        }
                    }
                },
        ) {
            val okX = maxWidth * 0.60f
            val okY = maxHeight * 0.67f
            val homeX = maxWidth * 0.60f
            val homeY = maxHeight * 0.80f

            /* ---------- 顶栏 ---------- */
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 20.dp, top = 4.dp),
            )

            ConnectionStatusBar(
                state = adbState,
                ip = adbIp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 20.dp, top = 36.dp),
                retryCount = retryCount,
                onRetry = { AppGraph.adb.retryNow() },
            )

            ScreenshotButton(
                onClick = onScreenshotClick,
                enabled = !isCapturing,
                capturing = isCapturing,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 16.dp, top = 0.dp),
            )

            /* ---------- 方向轨道 ---------- */
            val trackAlpha by animateFloatAsState(
                targetValue = if (dirMode) 1f else 0f,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "trackAlpha",
            )
            DirectionTrack(
                alpha = trackAlpha,
                lockedDir = lockedDir,
                primary = MaterialTheme.colorScheme.primary,
                base = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .size(310.dp)
                    .offset(x = okX - 155.dp, y = okY - 155.dp),
            )

            /* ---------- 方向模式提示 ---------- */
            val hintAlpha by animateFloatAsState(
                targetValue = if (dirMode) 1f else 0f,
                animationSpec = tween(160),
                label = "hintAlpha",
            )
            if (hintAlpha > 0.02f) {
                Text(
                    text = if (lockedDir == 0) "滑动选择方向 · 松手退出" else "已锁定 · 松手停止",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = hintAlpha),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = maxHeight * 0.40f),
                )
            }

            /* ---------- OK 键 ---------- */
            val okScale by animateFloatAsState(
                targetValue = if (okPressed) 0.95f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "okScale",
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                modifier = Modifier
                    .size(96.dp)
                    .offset(x = okX - 48.dp, y = okY - 48.dp)
                    .graphicsLayer {
                        scaleX = okScale
                        scaleY = okScale
                        translationX = dragXs
                        translationY = dragYs
                        alpha = if (connected) 1f else 0.4f
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "OK",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    )
                }
            }

            /* ---------- 主页键 ---------- */
            val homeScale by animateFloatAsState(
                targetValue = if (homePressed) 0.95f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "homeScale",
            )
            val homeTilt by animateFloatAsState(
                targetValue = when (homeArm) {
                    -1 -> -6f
                    1 -> 6f
                    else -> 0f
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "homeTilt",
            )
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (dark) DarkKeyTeal else LightKeyTeal,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                modifier = Modifier
                    .size(88.dp)
                    .offset(x = homeX - 44.dp, y = homeY - 44.dp)
                    .graphicsLayer {
                        scaleX = homeScale
                        scaleY = homeScale
                        rotationZ = homeTilt
                        alpha = if (connected) 1f else 0.4f
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    HomeGlyph(modifier = Modifier.size(36.dp))
                }
            }

            /* ---------- 主页键两侧胶囊 ---------- */
            val leftAlpha by animateFloatAsState(
                targetValue = when {
                    homeArm == -1 -> 1f
                    homePressed -> 0.42f
                    else -> 0f
                },
                animationSpec = tween(140),
                label = "leftPill",
            )
            val rightAlpha by animateFloatAsState(
                targetValue = when {
                    homeArm == 1 -> 1f
                    homePressed -> 0.42f
                    else -> 0f
                },
                animationSpec = tween(140),
                label = "rightPill",
            )
            if (leftAlpha > 0.02f) {
                ActionPill(
                    text = "← 返回",
                    active = homeArm == -1,
                    activeColor = if (dark) DarkKeyPurple else LightKeyPurple,
                    modifier = Modifier
                        .offset(x = homeX - 126.dp, y = homeY - 15.dp)
                        .graphicsLayer { alpha = leftAlpha },
                )
            }
            if (rightAlpha > 0.02f) {
                ActionPill(
                    text = "菜单 →",
                    active = homeArm == 1,
                    activeColor = if (dark) DarkKeyBrick else LightKeyBrick,
                    modifier = Modifier
                        .offset(x = homeX + 54.dp, y = homeY - 15.dp)
                        .graphicsLayer { alpha = rightAlpha },
                )
            }

            /* ---------- 底部提示 ---------- */
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!connected) {
                    Text(
                        text = "未连接电视，遥控功能不可用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                message?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** 位移 → 方向键 keycode（取主轴，避免斜向抖动） */
private fun dirOf(dx: Float, dy: Float): Int = if (abs(dx) > abs(dy)) {
    if (dx > 0) RemoteOps.KEY_DPAD_RIGHT else RemoteOps.KEY_DPAD_LEFT
} else {
    if (dy > 0) RemoteOps.KEY_DPAD_DOWN else RemoteOps.KEY_DPAD_UP
}

/**
 * 方向轨道：四条圆角短条 + 外端三角 + 中心死区环。
 * 跟随 [alpha] 淡入淡出；[lockedDir] 对应的一条高亮并加光晕。
 */
@Composable
private fun DirectionTrack(
    alpha: Float,
    lockedDir: Int,
    primary: Color,
    base: Color,
    modifier: Modifier = Modifier,
) {
    if (alpha <= 0.01f) return
    Canvas(modifier = modifier) {
        val c = center
        val rIn = 62.dp.toPx()
        val rOut = 138.dp.toPx()
        val thick = 14.dp.toPx()
        val radius = CornerRadius(thick / 2, thick / 2)
        val dim = base.copy(alpha = 0.13f * alpha)
        val hot = primary.copy(alpha = alpha)
        val glow = primary.copy(alpha = 0.22f * alpha)
        val pad = 5.dp.toPx()

        fun lit(dir: Int) = lockedDir == dir

        // 中心死区环
        drawCircle(
            color = base.copy(alpha = 0.18f * alpha),
            radius = 32.dp.toPx(),
            center = c,
            style = Stroke(width = 1.5.dp.toPx()),
        )

        // 上
        if (lit(RemoteOps.KEY_DPAD_UP)) {
            drawRoundRect(
                glow,
                Offset(c.x - thick / 2 - pad, c.y - rOut - pad),
                Size(thick + pad * 2, rOut - rIn + pad * 2),
                radius,
            )
        }
        drawRoundRect(
            color = if (lit(RemoteOps.KEY_DPAD_UP)) hot else dim,
            topLeft = Offset(c.x - thick / 2, c.y - rOut),
            size = Size(thick, rOut - rIn),
            cornerRadius = radius,
        )
        // 下
        if (lit(RemoteOps.KEY_DPAD_DOWN)) {
            drawRoundRect(
                glow,
                Offset(c.x - thick / 2 - pad, c.y + rIn - pad),
                Size(thick + pad * 2, rOut - rIn + pad * 2),
                radius,
            )
        }
        drawRoundRect(
            color = if (lit(RemoteOps.KEY_DPAD_DOWN)) hot else dim,
            topLeft = Offset(c.x - thick / 2, c.y + rIn),
            size = Size(thick, rOut - rIn),
            cornerRadius = radius,
        )
        // 左
        if (lit(RemoteOps.KEY_DPAD_LEFT)) {
            drawRoundRect(
                glow,
                Offset(c.x - rOut - pad, c.y - thick / 2 - pad),
                Size(rOut - rIn + pad * 2, thick + pad * 2),
                radius,
            )
        }
        drawRoundRect(
            color = if (lit(RemoteOps.KEY_DPAD_LEFT)) hot else dim,
            topLeft = Offset(c.x - rOut, c.y - thick / 2),
            size = Size(rOut - rIn, thick),
            cornerRadius = radius,
        )
        // 右
        if (lit(RemoteOps.KEY_DPAD_RIGHT)) {
            drawRoundRect(
                glow,
                Offset(c.x + rIn - pad, c.y - thick / 2 - pad),
                Size(rOut - rIn + pad * 2, thick + pad * 2),
                radius,
            )
        }
        drawRoundRect(
            color = if (lit(RemoteOps.KEY_DPAD_RIGHT)) hot else dim,
            topLeft = Offset(c.x + rIn, c.y - thick / 2),
            size = Size(rOut - rIn, thick),
            cornerRadius = radius,
        )

        // 外端三角
        val a = 5.dp.toPx()
        val gap = 8.dp.toPx()
        fun tri(dir: Int) {
            val tint = if (lit(dir)) primary.copy(alpha = alpha) else base.copy(alpha = 0.2f * alpha)
            val p = Path()
            when (dir) {
                RemoteOps.KEY_DPAD_UP -> {
                    p.moveTo(c.x, c.y - rOut - gap - a)
                    p.lineTo(c.x - a, c.y - rOut - gap)
                    p.lineTo(c.x + a, c.y - rOut - gap)
                }
                RemoteOps.KEY_DPAD_DOWN -> {
                    p.moveTo(c.x, c.y + rOut + gap + a)
                    p.lineTo(c.x - a, c.y + rOut + gap)
                    p.lineTo(c.x + a, c.y + rOut + gap)
                }
                RemoteOps.KEY_DPAD_LEFT -> {
                    p.moveTo(c.x - rOut - gap - a, c.y)
                    p.lineTo(c.x - rOut - gap, c.y - a)
                    p.lineTo(c.x - rOut - gap, c.y + a)
                }
                else -> {
                    p.moveTo(c.x + rOut + gap + a, c.y)
                    p.lineTo(c.x + rOut + gap, c.y - a)
                    p.lineTo(c.x + rOut + gap, c.y + a)
                }
            }
            p.close()
            drawPath(p, tint)
        }
        tri(RemoteOps.KEY_DPAD_UP)
        tri(RemoteOps.KEY_DPAD_DOWN)
        tri(RemoteOps.KEY_DPAD_LEFT)
        tri(RemoteOps.KEY_DPAD_RIGHT)
    }
}

/** 主页键两侧的动作胶囊（返回 / 菜单） */
@Composable
private fun ActionPill(
    text: String,
    active: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = if (active) activeColor else MaterialTheme.colorScheme.surfaceVariant,
        border = if (active) null else BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f),
        ),
        modifier = modifier
            .height(30.dp)
            .width(72.dp)
            .graphicsLayer {
                if (active) {
                    scaleX = 1.08f
                    scaleY = 1.08f
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 主页图标：线条风格，与截屏按钮的相机图标统一 */
@Composable
private fun HomeGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.085f
        val roof = Path().apply {
            moveTo(w * 0.14f, h * 0.46f)
            lineTo(w * 0.5f, h * 0.16f)
            lineTo(w * 0.86f, h * 0.46f)
        }
        drawPath(
            roof,
            Color.White,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val body = Path().apply {
            moveTo(w * 0.24f, h * 0.42f)
            lineTo(w * 0.24f, h * 0.84f)
            lineTo(w * 0.76f, h * 0.84f)
            lineTo(w * 0.76f, h * 0.42f)
        }
        drawPath(
            body,
            Color.White,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** 截屏按钮：圆角方块 + 相机图标 + 文字；截图中转圈 */
@Composable
private fun ScreenshotButton(
    onClick: () -> Unit,
    enabled: Boolean,
    capturing: Boolean,
    modifier: Modifier = Modifier,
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
        modifier = modifier
            .height(64.dp)
            .width(64.dp)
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
                        .size(22.dp)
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
                CameraIcon(modifier = Modifier.size(22.dp), color = Color.White)
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (capturing) "截屏中" else "截屏",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** 简约相机图标 */
@Composable
private fun CameraIcon(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.075f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.18f, h * 0.3f),
            size = Size(w * 0.64f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
            style = Stroke(width = sw),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.38f, h * 0.2f),
            size = Size(w * 0.24f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = Stroke(width = sw),
        )
        drawCircle(
            color = color,
            radius = w * 0.10f,
            center = Offset(w * 0.5f, h * 0.55f),
            style = Stroke(width = sw),
        )
    }
}
