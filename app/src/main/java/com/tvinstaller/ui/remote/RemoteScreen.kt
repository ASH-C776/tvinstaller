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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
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

/* ---------------- 布局尺码：全部走布局约束，不写屏幕百分比坐标 ---------------- */
private val OkKeySize = 76.dp
private val HomeKeySize = 68.dp
private val KeyGap = 76.dp
private val GroupBottomPad = 56.dp  // 整组底边距
private val PillGap = 8.dp          // 主页键与两侧胶囊的间距
private val ToolKeySize = 68.dp     // 上排工具键：与主页键同尺寸同圆角
private val ToolKeyGap = 16.dp
private val ToolToOkGap = 44.dp     // 工具条与 OK 键之间的空档，分割线落在中间

/**
 * 遥控主页（手势版）。
 *
 *  - 上排工具条：音量 −/+、关机、截屏，底边就是 OK 区的上边界
 *  - OK 键：单击 = 确认；按住滑动 = 方向（越阈值吸附锁定，保持不动则连发）
 *  - 主页键：单击 = 主页；向左拖 = 返回；向右拖 = 菜单
 *
 * 布局原则：三段由同一个 Column 排布，位置只由 padding 与尺寸决定；
 * 命中区反向读取键的实测位置，所以改布局时命中区自动跟着走，不会错位。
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
    var connectedNow by remember { mutableStateOf(connected) }
    LaunchedEffect(connected) { connectedNow = connected }

    LaunchedEffect(Unit) { Haptics.init(context) }

    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    var okPressed by remember { mutableStateOf(false) }
    var dirMode by remember { mutableStateOf(false) }
    var lockedDir by remember { mutableStateOf(0) }
    var homePressed by remember { mutableStateOf(false) }
    var homeArm by remember { mutableStateOf(0) }   // -1 左（返回），1 右（菜单）

    // 跟手位移：幅度压小，避免键"飞"
    var dragXs by remember { mutableFloatStateOf(0f) }
    var dragYs by remember { mutableFloatStateOf(0f) }

    // 键的实测位置（换算到页面坐标），命中区据此划分
    var boxTopWin by remember { mutableFloatStateOf(0f) }
    var okTopY by remember { mutableFloatStateOf(0f) }
    var okBottomY by remember { mutableFloatStateOf(0f) }
    var homeTopY by remember { mutableFloatStateOf(0f) }
    var homeBottomY by remember { mutableFloatStateOf(0f) }
    // 上排工具条（音量/关机/截屏）的实测位置：它的底边就是 OK 区的上边界
    var toolTopY by remember { mutableFloatStateOf(0f) }
    var toolBottomY by remember { mutableFloatStateOf(0f) }
    val midY = if (okBottomY > 0f && homeTopY > 0f) (okBottomY + homeTopY) / 2f else 0f
    val halfToolGapPx = with(LocalDensity.current) { (ToolToOkGap / 2).toPx() }
    val toolLineY = if (toolBottomY > 0f) toolBottomY + halfToolGapPx else 0f

    var repeatJob by remember { mutableStateOf<Job?>(null) }

    fun stopRepeat() {
        repeatJob?.cancel()
        repeatJob = null
    }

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
    val thresholdPx = with(density) { 26.dp.toPx() }
    val previewPx = with(density) { 14.dp.toPx() }
    val deadPx = with(density) { 18.dp.toPx() }
    val maxDragPx = with(density) { 16.dp.toPx() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = bottomContentPadding)
                .onGloballyPositioned { boxTopWin = it.positionInWindow().y }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (okBottomY <= 0f || homeTopY <= 0f) {
                            waitForUpOrCancellation()
                            return@awaitEachGesture
                        }
                        val y = down.position.y
                        val mid = (okBottomY + homeTopY) / 2f
                        // 上边界 = 上排工具条底边：工具条自己处理点击，父层别抢成 OK 区
                        val topGuard = if (toolBottomY > 0f) toolBottomY else okTopY - 90.dp.toPx()

                        if (y < topGuard) {
                            waitForUpOrCancellation()
                            return@awaitEachGesture
                        }

                        if (y < mid) {
                            /* ---------------- OK 区 ---------------- */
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

                                    dragXs = (dx * 0.5f).coerceIn(-maxDragPx, maxDragPx)
                                    dragYs = (dy * 0.5f).coerceIn(-maxDragPx, maxDragPx)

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
                                if (!wasDir) {
                                    Haptics.tick()
                                    fire(RemoteOps.KEY_DPAD_CENTER)
                                }
                            }
                        } else {
                            /* ---------------- 主页区 ---------------- */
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
            /* ---------- 顶栏：标题 + 截屏同一行，状态条独占下一行 ---------- */
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                ConnectionStatusBar(
                    state = adbState,
                    ip = adbIp,
                    retryCount = retryCount,
                    onRetry = { AppGraph.adb.retryNow() },
                )
            }

            /* ---------- 分界线：极淡渐变，平时几乎不可见 ---------- */
            val lineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
            // 上排工具条与 OK 区之间，同一条线
            if (toolLineY > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .height(1.dp)
                        .offset(y = with(density) { toolLineY.toDp() })
                        .background(
                            Brush.horizontalGradient(
                                0.00f to Color.Transparent,
                                0.24f to lineColor,
                                0.50f to lineColor,
                                0.76f to lineColor,
                                1.00f to Color.Transparent,
                            ),
                        ),
                )
            }
            if (midY > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .height(1.dp)
                        .offset(y = with(density) { midY.toDp() })
                        .background(
                            Brush.horizontalGradient(
                                0.00f to Color.Transparent,
                                0.24f to lineColor,
                                0.50f to lineColor,
                                0.76f to lineColor,
                                1.00f to Color.Transparent,
                            ),
                        ),
                )
            }

            /* ---------- 按下时中线两侧各淡亮一层，强化分界 ---------- */
            val okGlow by animateFloatAsState(
                targetValue = if (okPressed) 1f else 0f,
                animationSpec = tween(160),
                label = "okGlow",
            )
            val homeGlow by animateFloatAsState(
                targetValue = if (homePressed) 1f else 0f,
                animationSpec = tween(160),
                label = "homeGlow",
            )
            if (midY > 0f) {
                val tint = MaterialTheme.colorScheme.primary
                val bandPx = with(density) { 80.dp.toPx() }
                if (okGlow > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .height(80.dp)
                            .offset(y = with(density) { (midY - bandPx).toDp() })
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    1f to tint.copy(alpha = 0.06f * okGlow),
                                ),
                            ),
                    )
                }
                if (homeGlow > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .height(80.dp)
                            .offset(y = with(density) { midY.toDp() })
                            .background(
                                Brush.verticalGradient(
                                    0f to tint.copy(alpha = 0.06f * homeGlow),
                                    1f to Color.Transparent,
                                ),
                            ),
                    )
                }
            }

            /* ---------- 方向轨道：中心对准 OK 键 ---------- */
            val trackAlpha by animateFloatAsState(
                targetValue = if (dirMode) 1f else 0f,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "trackAlpha",
            )
            if (trackAlpha > 0.01f && okBottomY > 0f) {
                // 圆心跟着 OK 键的实测中心走：上面多了工具条，OK 键会整体上移，不能再写死距底距离
                val okCenterPx = (okTopY + okBottomY) / 2f
                DirectionTrack(
                    alpha = trackAlpha,
                    lockedDir = lockedDir,
                    primary = MaterialTheme.colorScheme.primary,
                    base = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = with(density) { (okCenterPx - 119.dp.toPx()).toDp() })
                        .size(238.dp),
                )
            }

            /* ---------- 两键整组 ---------- */
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = GroupBottomPad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                /* ---------- 上排工具条：音量 / 关机 / 截屏 ---------- */
                RemoteToolBar(
                    enabled = connected,
                    dark = dark,
                    capturing = isCapturing,
                    onVolumeDown = { Haptics.tick(); fire(RemoteOps.KEY_VOLUME_DOWN) },
                    onVolumeUp = { Haptics.tick(); fire(RemoteOps.KEY_VOLUME_UP) },
                    onPower = { Haptics.arm(); fire(RemoteOps.KEY_POWER) },
                    onShot = onScreenshotClick,
                    modifier = Modifier.onGloballyPositioned { c ->
                        val p = c.positionInWindow()
                        toolTopY = p.y - boxTopWin
                        toolBottomY = toolTopY + c.size.height
                    },
                )

                Spacer(Modifier.height(ToolToOkGap))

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
                        .size(OkKeySize)
                        .onGloballyPositioned { c ->
                            val p = c.positionInWindow()
                            okTopY = p.y - boxTopWin
                            okBottomY = okTopY + c.size.height
                        }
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
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        )
                    }
                }

                Spacer(Modifier.height(KeyGap))

                val homeScale by animateFloatAsState(
                    targetValue = if (homePressed) 0.95f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "homeScale",
                )
                val homeTilt by animateFloatAsState(
                    targetValue = when (homeArm) {
                        -1 -> -5f
                        1 -> 5f
                        else -> 0f
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "homeTilt",
                )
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

                // 主页键居中：两侧各留一个等宽胶囊位（透明时也占位），
                // 这样键心始终落在屏幕中线上，胶囊出现也不会把键挤偏。
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ActionPill(
                        text = "← 返回",
                        active = homeArm == -1,
                        activeColor = if (dark) DarkKeyPurple else LightKeyPurple,
                        modifier = Modifier.graphicsLayer { alpha = leftAlpha },
                    )
                    Spacer(Modifier.width(PillGap))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (dark) DarkKeyTeal else LightKeyTeal,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .size(HomeKeySize)
                            .onGloballyPositioned { c ->
                                val p = c.positionInWindow()
                                homeTopY = p.y - boxTopWin
                                homeBottomY = homeTopY + c.size.height
                            }
                            .graphicsLayer {
                                scaleX = homeScale
                                scaleY = homeScale
                                rotationZ = homeTilt
                                alpha = if (connected) 1f else 0.4f
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            HomeGlyph(modifier = Modifier.size(30.dp))
                        }
                    }
                    Spacer(Modifier.width(PillGap))
                    ActionPill(
                        text = "菜单 →",
                        active = homeArm == 1,
                        activeColor = if (dark) DarkKeyBrick else LightKeyBrick,
                        modifier = Modifier.graphicsLayer { alpha = rightAlpha },
                    )
                }
            }

            /* ---------- 底部提示 ---------- */
            val tip = when {
                !connected -> "未连接电视，遥控不可用"
                message != null -> message
                else -> null
            }
            tip?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp),
                )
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

@Composable
private fun DirectionTrack(
    alpha: Float,
    lockedDir: Int,
    primary: Color,
    base: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val c = center
        val rIn = 44.dp.toPx()
        val rOut = 108.dp.toPx()
        val thick = 12.dp.toPx()
        val radius = CornerRadius(thick / 2, thick / 2)
        val dim = base.copy(alpha = 0.13f * alpha)
        val hot = primary.copy(alpha = alpha)
        val glow = primary.copy(alpha = 0.22f * alpha)
        val pad = 5.dp.toPx()

        fun lit(dir: Int) = lockedDir == dir

        drawCircle(
            color = base.copy(alpha = 0.16f * alpha),
            radius = 24.dp.toPx(),
            center = c,
            style = Stroke(width = 1.5.dp.toPx()),
        )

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

        val a = 4.5.dp.toPx()
        val gap = 7.dp.toPx()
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

@Composable
private fun ActionPill(
    text: String,
    active: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) activeColor else MaterialTheme.colorScheme.surfaceVariant,
        border = if (active) null else BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f),
        ),
        modifier = modifier
            .height(28.dp)
            .width(66.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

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
        drawPath(roof, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val body = Path().apply {
            moveTo(w * 0.24f, h * 0.42f)
            lineTo(w * 0.24f, h * 0.84f)
            lineTo(w * 0.76f, h * 0.84f)
            lineTo(w * 0.76f, h * 0.42f)
        }
        drawPath(body, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/* ---------------- 上排工具条：音量 / 关机 / 截屏 ---------------- */

@Composable
private fun RemoteToolBar(
    enabled: Boolean,
    dark: Boolean,
    capturing: Boolean,
    onVolumeDown: () -> Unit,
    onVolumeUp: () -> Unit,
    onPower: () -> Unit,
    onShot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ToolKeyGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VolumeKey(
            enabled = enabled,
            dark = dark,
            onVolumeDown = onVolumeDown,
            onVolumeUp = onVolumeUp,
        )
        ToolKey(
            label = "关机",
            enabled = enabled,
            color = if (dark) DarkKeyBrick else LightKeyBrick,
            onDown = onPower,
            icon = { m, c -> PowerIcon(modifier = m, color = c) },
        )
        ScreenshotButton(
            onClick = onShot,
            enabled = enabled && !capturing,
            capturing = capturing,
            color = if (dark) DarkKeyTeal else LightKeyTeal,
        )
    }
}

/** 音量键：与主页键同规格的 68dp 方块，喇叭图标 + 左右两半点，点左减、点右加 */
@Composable
private fun VolumeKey(
    enabled: Boolean,
    dark: Boolean,
    onVolumeDown: () -> Unit,
    onVolumeUp: () -> Unit,
) {
    var pressedLeft by remember { mutableStateOf(false) }
    var pressedRight by remember { mutableStateOf(false) }

    @Composable
    fun Half(
        pressed: Boolean,
        onDown: () -> Unit,
        setPressed: (Boolean) -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Box(
            modifier = modifier
                .background(if (pressed) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        setPressed(true)
                        onDown()
                        waitForUpOrCancellation()
                        setPressed(false)
                    }
                },
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (dark) DarkKeyPurple else LightKeyPurple,
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
        modifier = Modifier
            .size(ToolKeySize)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SpeakerIcon(modifier = Modifier.size(24.dp), color = Color.White)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("−", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(26.dp))
                    Text("+", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(modifier = Modifier.fillMaxSize()) {
                Half(
                    pressed = pressedLeft,
                    onDown = onVolumeDown,
                    setPressed = { pressedLeft = it },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                Half(
                    pressed = pressedRight,
                    onDown = onVolumeUp,
                    setPressed = { pressedRight = it },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun SpeakerIcon(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        // 喇叭主体
        val body = Path().apply {
            moveTo(w * 0.10f, h * 0.38f)
            lineTo(w * 0.28f, h * 0.38f)
            lineTo(w * 0.46f, h * 0.20f)
            lineTo(w * 0.46f, h * 0.80f)
            lineTo(w * 0.28f, h * 0.62f)
            lineTo(w * 0.10f, h * 0.62f)
            close()
        }
        drawPath(body, color)
        // 两道声波
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(w * 0.40f, h * 0.28f),
            size = Size(w * 0.30f, h * 0.44f),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(w * 0.38f, h * 0.14f),
            size = Size(w * 0.52f, h * 0.72f),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
    }
}

/** 单个工具键：68dp 方块、22dp 圆角、1.5dp 白描边，与主页键同规格 */
@Composable
private fun ToolKey(
    label: String,
    enabled: Boolean,
    color: Color,
    onDown: () -> Unit,
    icon: @Composable (Modifier, Color) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "toolScale",
    )
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = color,
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
        modifier = modifier
            .size(ToolKeySize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.4f
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onDown()
                    waitForUpOrCancellation()
                    pressed = false
                }
            },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            icon(Modifier.size(24.dp), Color.White)
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun PowerIcon(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.12f
        drawArc(
            color = color,
            startAngle = -58f,
            sweepAngle = 296f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.18f),
            size = Size(w * 0.72f, h * 0.72f),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.06f),
            end = Offset(w * 0.5f, h * 0.46f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ScreenshotButton(
    onClick: () -> Unit,
    enabled: Boolean,
    capturing: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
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
        shape = RoundedCornerShape(22.dp),
        color = if (capturing) {
            MaterialTheme.colorScheme.primary
        } else {
            color
        },
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
        modifier = modifier
            .size(ToolKeySize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.4f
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
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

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
