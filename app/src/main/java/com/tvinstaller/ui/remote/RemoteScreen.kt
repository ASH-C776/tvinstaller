package com.tvinstaller.ui.remote

import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.tvinstaller.ime.ImeBarState
import com.tvinstaller.ime.ImeInstaller
import com.tvinstaller.ime.ImePack
import com.tvinstaller.ime.ImeLinkState
import com.tvinstaller.ime.ImePresence
import com.tvinstaller.ime.ImeStage
import com.tvinstaller.ime.imeBarState
import com.tvinstaller.ui.components.AppSheet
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
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/* ---------------- 布局尺码：全部走布局约束，不写屏幕百分比坐标 ---------------- */
private val OkKeySize = 76.dp
private val HomeKeySize = 68.dp
/** 统一线距：任一按键的**边缘**到最近那条分割线的距离（各键等距，不按键大小摊） */
private val EdgeGap = 48.dp
/** 屏太矮时的最小边缘距（窄屏横放时靠它继续压缩，保证不与顶部输入条重叠） */
private val EdgeGapMin = 8.dp
private val LineStroke = 1.dp
private val GroupBottomPad = 56.dp  // 整组底边距
private val PillGap = 8.dp          // 主页键与两侧胶囊的间距
private val ToolKeySize = 68.dp     // 上区工具键：与主页键同尺寸同圆角
private val ToolKeyGap = 28.dp      // 上区按键之间的间距
/** 音量键：独占一区，尺寸与主页键一致 */
private val VolKeySize = 68.dp
/** 音量区的横向触控热区高度：键在其中居中，手指落在行的任意位置都能滑 */
private val VolHotHeight = 96.dp
/** 四区按键高度合计：上区 68 + 音量热区 96 + OK 76 + 主页 68（音量按热区算，键在其中居中） */
private val KeyStackBase = 308.dp
/** 音量键上下各留出的热区余量：(96 − 68) / 2 */
private val VolHotPad = (VolHotHeight - VolKeySize) / 2
/** 顶部为标题、连接状态条、电视输入条预留的高度，四区线距据此自适应 */
private val TopReserve = 202.dp
/**
 * 单击确认窗口：手指按下后必须在这段时间内抬起才算「一次点击」。
 * 超过就当作「按住了在犹豫」，抬手不再触发 OK/主页，只给一记轻震提示作废。
 * 取 400ms：正常人点击是 60–150ms，刻意按也就 200–300ms；400ms 之后基本是在犹豫或准备滑动。
 */
private const val TapHoldMs = 400L

/**
 * 连发节拍：**每格**多少毫秒。240ms ≈ 4 格/秒 —— 慢到能一格一格停住想要的位置。
 * 再密就是「一松手飞过去好几格」，所以宁可慢。
 */
private const val RepeatPerKeyMs = 240L

/** 起手第一格之后再多等一会：轻按一下只走一格，不会连走两格 */
private const val RepeatFirstKeyMs = 320L

/**
 * 连发的批量步长。**默认都是 1（一格一格走）**：一次落地多格会直接跳过中间位置，停不准。
 * 想改成"长按飞速"再把这两个调大（实测成本：单发 211ms，塞 3 个 225ms）。
 */
private const val DpadRepeatBurst = 1
private const val VolRepeatBurst = 1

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
fun RemoteScreen(
    bottomContentPadding: Dp = 0.dp,
    /** 页面内有浮层（使用说明）展开时通知外层，让悬浮底栏先避让，别挡住弹层内容 */
    onOverlayChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val adbState by AppGraph.adb.state.collectAsState()
    val adbIp by AppGraph.adb.currentIp.collectAsState()
    val retryCount by AppGraph.adb.retryCount.collectAsState()
    val dark = LocalIsDarkTheme.current

    val connected = adbState == AdbState.Connected
    var connectedNow by remember { mutableStateOf(connected) }
    LaunchedEffect(connected) { connectedNow = connected }

    LaunchedEffect(Unit) {
        Haptics.init(context)
        // 震动档位存在 Prefs 里，进页面时同步给 Haptics（设置页改完也会即时同步）
        Haptics.level = AppGraph.prefs.hapticLevel
    }

    var message by rememberSaveable { mutableStateOf<String?>(null) }
    // 这条提示是不是错误：错误用红字，普通提示用中性字（原来两种都一个灰调，看不出严重性）
    var messageIsError by remember { mutableStateOf(false) }
    // 提示层的自动消失任务：连续点几次时只保留最后一条的倒计时
    var messageJob by remember { mutableStateOf<Job?>(null) }
    fun toast(text: String, isError: Boolean = false) {
        message = text
        messageIsError = isError
        messageJob?.cancel()
        messageJob = scope.launch {
            delay(3000)
            message = null
        }
    }
    // 使用说明弹层
    var showHelp by rememberSaveable { mutableStateOf(false) }
    // 顶部「选择电视」浮层
    var showPicker by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf(AppGraph.prefs.getIps()) }
    val currentLabel = devices.firstOrNull { it.ip == adbIp }?.label
    // 电视输入：本地草稿、配对弹层、配对错误
    val imeLink by AppGraph.ime.state.collectAsState()
    var imeText by rememberSaveable { mutableStateOf("") }
    var showPair by rememberSaveable { mutableStateOf(false) }
    var pairError by remember { mutableStateOf<String?>(null) }
    // 电视上没装卡喵输入法时，配对层先变成"安装引导"
    var imeMissing by remember { mutableStateOf(false) }
    var imeInstalling by remember { mutableStateOf(false) }
    var imeStage by remember { mutableStateOf("") }
    var imeInstallError by remember { mutableStateOf<String?>(null) }
    // 正在查电视有没有装输入法（点下去到出结果之间防空转）
    var imeChecking by remember { mutableStateOf(false) }
    val imeIp = adbIp ?: AppGraph.prefs.getDefaultIp()?.ip
    // 最近一次在本机打字的时间：电视回传内容时，正在打字就先不覆盖手机输入框
    var lastLocalEditMs by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        AppGraph.ime.onEcho = { s ->
            if (System.currentTimeMillis() - lastLocalEditMs > 600 && s != imeText) imeText = s
        }
        AppGraph.ime.onNotice = { tip ->
            // 电视没写进去（没开输入框 / 输入框拒收）：给个提示，别让人以为已经上屏
            toast(tip)
        }
    }
    // 离开遥控页时把回调摘掉：原来这两个 lambda 一直挂着，回传还会往已销毁的页面写 state
    DisposableEffect(Unit) {
        onDispose {
            AppGraph.ime.onEcho = null
            AppGraph.ime.onNotice = null
        }
    }
    LaunchedEffect(showHelp, showPair) { onOverlayChange(showHelp || showPair) }

    // 输入法链路状态变化：需要配对就弹层，连上就收起，失败落到弹层里的错误行
    LaunchedEffect(imeLink) {
        when (val s = imeLink) {
            is ImeLinkState.NeedPair -> {
                pairError = null
                showPair = true
            }
            is ImeLinkState.Connected -> {
                showPair = false
                pairError = null
            }
            is ImeLinkState.Failed -> {
                if (showPair) pairError = s.reason else toast(s.reason, isError = true)
            }
            else -> {}
        }
    }

    // 输入条每次确认完都自增一下，让 TvInputBar 去要焦点（检查完再弹手机键盘）
    var imeFocusTick by remember { mutableStateOf(0) }
    // 电视上「装没装 / 是不是默认」的最近一次查询结果；按 ADB 会话缓存，别每次重绘都去 shell 里问
    var imePresence by remember { mutableStateOf<ImePresence?>(null) }
    var imeProbing by remember { mutableStateOf(false) }
    val imeFieldMissing by AppGraph.ime.fieldMissing.collectAsState()

    // ADB 会话变了就作废缓存（换了电视、断了又连上，结论都得重查）
    LaunchedEffect(adbState, imeIp) {
        imePresence = null
        if (adbState == AdbState.Connected && imeIp != null && !imeProbing) {
            imeProbing = true
            imePresence = AppGraph.adb.withConnection { ImePack.probe(it) }
            imeProbing = false
        }
    }

    // 电视回了「没有聚焦的输入框」，说明状态变了：顺手再查一次默认输入法
    LaunchedEffect(imeFieldMissing) {
        if (imeFieldMissing && adbState == AdbState.Connected && !imeProbing) {
            imeProbing = true
            runCatching { AppGraph.adb.withConnection { ImePack.probe(it) } }
                .getOrNull()?.let { imePresence = it }
            imeProbing = false
        }
    }

    // 打开电视输入：**不管连着没连着**都先确认电视的默认输入法还是不是卡喵。
    // 以前只在“未连接”时才查，于是配对好之后用遥控器把输入法切走，点输入框只是弹手机键盘，
    // 根本没人去把电视切回来——这就是「遥控器切走之后手机切不回来」的原因。
    fun prepareIme(focusAfter: Boolean) {
        val ip = imeIp
        if (ip == null) {
            toast("先在设置里添加电视 IP", isError = true)
            Haptics.fail()
            return
        }
        if (imeChecking || imeInstalling) return
        pairError = null
        imeInstallError = null
        if (adbState != AdbState.Connected) {
            // 连不上 ADB 就查不到安装情况：能弹键盘就先弹，链路交给它自己重连
            imeMissing = false
            if (focusAfter) imeFocusTick++ else AppGraph.ime.connect(ip)
            return
        }
        imeChecking = true
        scope.launch {
            try {
                val presence = AppGraph.adb.withConnection { ImePack.probe(it) }
                imePresence = presence
                if (presence is ImePresence.Missing) {
                    imeMissing = true
                    showPair = true
                    return@launch
                }
                imeMissing = false
                // 探不到（probe 返回 null，ADB 抽风）时也按「不是默认」处理，setDefault 是幂等的
                val isDefault = (presence as? ImePresence.Installed)?.isDefault == true
                var switchedNow = false
                if (!isDefault) {
                    toast("正在把电视切回卡喵输入法…")
                    val switched = AppGraph.adb.withConnection { ImePack.setDefault(it) }
                    if (switched != true) {
                        toast("电视不让手机改默认输入法，请在电视设置里选卡喵输入法", isError = true)
                        Haptics.fail()
                        return@launch
                    }
                    switchedNow = true
                    // 刚切过去，电视那边输入法进程和 47231 端口要过一会儿才起来
                    delay(400)
                }
                // 换过输入法就重建一条会话：旧的是绑在上一个输入法实例上的，写进去不会有人接
                if (switchedNow) {
                    AppGraph.ime.disconnect()
                    delay(200)
                }
                val link = AppGraph.ime.ensureConnected(ip)
                if (link is ImeLinkState.Failed) {
                    toast("电视上点一下输入框，再点这里", isError = true)
                    return@launch
                }
                if (focusAfter) imeFocusTick++
            } finally {
                imeChecking = false
            }
        }
    }

    // 输入条显什么，完全由这五个信号推导（文案规则集中在 ime/ImeBarState.kt 里）
    val imeBar = imeBarState(
        hasIp = imeIp != null,
        adbConnected = adbState == AdbState.Connected,
        adbConnecting = adbState == AdbState.Connecting || adbState == AdbState.AwaitingAuth,
        presence = imePresence,
        probing = imeChecking || imeProbing,
        installing = imeInstalling,
        installStage = imeStage,
        link = imeLink,
        fieldMissing = imeFieldMissing,
    )

    // 点输入条：按阶段分派。能自己解决的自己解决，必须用户动手的说清楚去哪。
    fun onImeBarTap() {
        when (imeBar.stage) {
            ImeStage.NoIp -> {
                toast("先在设置里添加电视 IP", isError = true)
                Haptics.fail()
            }
            ImeStage.NotInstalled -> {
                imeMissing = true
                showPair = true
            }
            ImeStage.Unpaired -> {
                pairError = null
                showPair = true
            }
            // 链路通但电视上没有输入框：别弹键盘（弹了也写不进去），直接告诉他先点电视那边
            ImeStage.NoField -> toast("在电视上点一下输入框，再回来点这里")
            ImeStage.Busy -> Unit
            // 其余（不是默认 / ADB 掉线 / 重连中 / 就绪）都走同一条「查→切→连→要焦点」
            else -> prepareIme(focusAfter = true)
        }
    }

    /** 把内置的卡喵输入法装到电视并设为默认，装完直接进配对 */
    fun installIme() {
        val ip = imeIp ?: return
        if (imeInstalling) return
        imeInstalling = true
        imeInstallError = null
        imeStage = "正在连接电视…"
        scope.launch {
            val res = AppGraph.adb.withConnection { dadb ->
                ImeInstaller.ensure(context, dadb, imePresence) { s -> imeStage = s }
            }
            imeInstalling = false
            imeStage = ""
            when (res) {
                null -> imeInstallError = "连接已断开，请重连后重试"
                ImeInstaller.Result.Ready -> {
                    imeMissing = false
                    Haptics.tick()
                    toast("卡喵输入法已装好")
                    // 装完状态变了：把「已安装且是默认」写进缓存，不然输入条还停在「还没装」
                    imePresence = AppGraph.adb.withConnection { ImePack.probe(it) }
                    // 输入法刚起来，等它把 47231 端口开出来再连
                    delay(800)
                    AppGraph.ime.ensureConnected(ip)
                }
                // 装上了但电视不让 shell 改默认：留在安装层里给一句手动提示，别把人推去配对（那个码这时候看不到）
                ImeInstaller.Result.NeedManualSwitch -> {
                    imePresence = ImePresence.Installed(isDefault = false, currentLabel = "")
                    imeInstallError = "${ImePack.MANUAL_TIP}，之后再点一次这里"
                }
                is ImeInstaller.Result.Failed -> imeInstallError = res.message
            }
        }
    }

    fun pairIme(code: String) {
        val ip = imeIp ?: return
        pairError = null
        AppGraph.ime.connect(ip, code)
    }

    // ADB 一连上、且这台电视以前配对过，就静默把输入通道也接上（不弹配对层）
    LaunchedEffect(adbState, imeIp) {
        val ip = imeIp ?: return@LaunchedEffect
        if (adbState == AdbState.Connected &&
            AppGraph.prefs.getImeToken(ip) != null &&
            imeLink is ImeLinkState.Idle
        ) {
            AppGraph.ime.connect(ip)
        }
    }
    var isCapturing by remember { mutableStateOf(false) }
    // 截图成功后的缩略图（2 秒自动消失）
    var shotPreview by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var shotPreviewJob by remember { mutableStateOf<Job?>(null) }
    var shotCenterPage by remember { mutableStateOf(Offset.Zero) }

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
    var boxLeftWin by remember { mutableFloatStateOf(0f) }
    /** 连接状态条的下边缘、上区（关机/截屏）的上边缘：输入条在两者之间居中 */
    var statusBottomWin by remember { mutableFloatStateOf(0f) }
    var topKeyTopWin by remember { mutableFloatStateOf(0f) }
    /** 顶栏内容的窗口坐标原点：子元素 offset 是相对内容区（已让开状态栏）的，换算时要减掉 */
    var contentTopWin by remember { mutableFloatStateOf(0f) }
    var okTopY by remember { mutableFloatStateOf(0f) }
    var okBottomY by remember { mutableFloatStateOf(0f) }
    var homeTopY by remember { mutableFloatStateOf(0f) }
    var homeBottomY by remember { mutableFloatStateOf(0f) }
    // 统一边缘距，布局时按屏幕高度自适应
    var edgeGapDp by remember { mutableStateOf(EdgeGap) }
    // 关机键长按：0→1 进度 + 键心（聚拢动效以它为中心）
    var powerHold by remember { mutableFloatStateOf(0f) }
    var powerCenterPage by remember { mutableStateOf(Offset.Zero) }
    val midY = if (okBottomY > 0f && homeTopY > 0f) (okBottomY + homeTopY) / 2f else 0f

    var repeatJob by remember { mutableStateOf<Job?>(null) }

    fun stopRepeat() {
        repeatJob?.cancel()
        repeatJob = null
    }

    fun fire(code: Int) {
        scope.launch {
            if (!connectedNow) {
                toast("未连接电视，点顶部状态条可立即重试", isError = true)
                Haptics.fail()
                return@launch
            }
            val ok = AppGraph.adb.withConnection { RemoteOps.keyEvent(it, code) } == true
            if (ok) {
                message = null
            } else {
                toast("按键发送失败，连接可能已断开", isError = true)
                Haptics.fail()
            }
        }
    }

    /**
     * 连发。理论上一次 shell 里可以塞多个 keycode 摊薄 `input` 的冷启动开销
     * （电视上实测单发 211ms，同条命令塞 3 个 225ms），但那是拿「一次落地好几格」换速度 ——
     * 焦点会一下子跳过好几格、音量一次跳 3 格，根本停不到想要的位置。
     * 所以默认 [DpadRepeatBurst] / [VolRepeatBurst] 都是 1：一格一格走，只把节拍做成恒定均匀。
     * 批量能力保留着，真要"长按飞速"时把这两个常量调大即可。
     */
    fun startRepeat(code: Int, burst: Int = 1) {
        stopRepeat()
        repeatJob = scope.launch {
            var sent = 0
            while (isActive) {
                val t0 = SystemClock.elapsedRealtime()
                if (!connectedNow) {
                    toast("连接已断开，连发中止", isError = true)
                    Haptics.fail()
                    break
                }
                val count = if (sent == 0) 1 else burst.coerceAtLeast(1)
                // 起手那一格给长一点：轻轻一碰不该直接走两格
                val perKey = if (sent == 0) RepeatFirstKeyMs else RepeatPerKeyMs
                val ok = AppGraph.adb.withConnection { dadb ->
                    if (count == 1) RemoteOps.keyEvent(dadb, code)
                    else RemoteOps.keyEventBurst(dadb, code, count)
                } == true
                if (!ok) {
                    toast("按键发送失败，连发中止", isError = true)
                    Haptics.fail()
                    break
                }
                sent += count
                // 批量落地是一次性的，一顿一顿地连震没有意义：每批一记
                Haptics.step()
                val interval = perKey * count
                val cost = SystemClock.elapsedRealtime() - t0
                delay((interval - cost).coerceAtLeast(0L))
            }
        }
    }

    fun takeShot() {
        if (!connected) {
            toast("未连接电视，点顶部状态条可立即重试", isError = true)
            Haptics.fail()
            return
        }
        if (isCapturing) return
        isCapturing = true
        message = null
        scope.launch {
            // 兜底超时：无线 ADB 半死时 pull 可能永不返回，不能让按钮一直转圈
            val bytes = withTimeoutOrNull(15_000L) {
                AppGraph.adb.withConnection { RemoteOps.screencap(it, context.cacheDir) }
            }
            isCapturing = false
            if (bytes == null) {
                toast("截屏失败或超时，请检查连接后重试", isError = true)
                Haptics.fail()
                return@launch
            }
            val name = "电视截图_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
            val saved = MediaSaver.savePng(context, bytes, name)
            toast(if (saved) "已保存到 相册/电视截屏" else "截屏已生成但保存失败（无权限？）", isError = !saved)
            // 成功后在截屏键上方弹一张缩略图，2 秒后自动收起
            // 缩略图最大也就 160dp，没必要按 1080×1920 全尺寸解码（原图解码 8MB 起）
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.let {
                    shotPreview = it.asImageBitmap()
                    shotPreviewJob?.cancel()
                    shotPreviewJob = scope.launch {
                        delay(2000)
                        shotPreview = null
                    }
                }
            }
            if (saved) Haptics.done() else Haptics.fail()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) takeShot() else toast("需要存储权限才能保存截图", isError = true)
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
                .onGloballyPositioned {
                    boxTopWin = it.positionInWindow().y
                    boxLeftWin = it.positionInWindow().x
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (okBottomY <= 0f || homeTopY <= 0f) {
                            waitForUpOrCancellation()
                            return@awaitEachGesture
                        }
                        val y = down.position.y
                        val mid = (okBottomY + homeTopY) / 2f
                        // 上边界 = 音量区与 OK 区之间那条分割线，线以上交给音量区/上区自己处理
                        val topGuard = okTopY - with(density) { (edgeGapDp + LineStroke / 2).toPx() }

                        if (y < topGuard) {
                            waitForUpOrCancellation()
                            return@awaitEachGesture
                        }

                        if (y < mid) {
                            /* ---------------- OK 区 ---------------- */
                            okPressed = true
                            message = null
                            var abandoned = false
                            val start = down.position
                            var locked = 0
                            var sawDir = false
                            var previewed = false

                            val unlockJob = scope.launch {
                                delay(350)
                                if (locked == 0 && !sawDir) {
                                    dirMode = true
                                    Haptics.unlock()
                                }
                            }
                            // 按住超过确认窗口还没抬手：判定为犹豫，单点确认作废（350ms 时已震过一次，这里不再震）
                            val abandonJob = scope.launch {
                                delay(TapHoldMs)
                                if (!sawDir && locked == 0) {
                                    abandoned = true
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

                                    // 越过「预判线」就先给一记极轻的反馈：方向环已经亮起、
                                    // 用户认为「已经在按方向了」，不能等锁定到 26dp 才有声音
                                    if (!previewed && dist > previewPx) {
                                        previewed = true
                                        Haptics.step()
                                    }

                                    if (locked == 0) {
                                        if (dist > thresholdPx) {
                                            locked = dirOf(dx, dy)
                                            sawDir = true
                                            dirMode = true
                                            lockedDir = locked
                                            Haptics.bump()
                                            startRepeat(locked, DpadRepeatBurst)
                                        }
                                    } else {
                                        if (dist < deadPx) {
                                            stopRepeat()
                                            locked = 0
                                            lockedDir = 0
                                            Haptics.step()
                                        } else if (dist > thresholdPx * 1.15f) {
                                            val nd = dirOf(dx, dy)
                                            if (nd != locked) {
                                                stopRepeat()
                                                locked = nd
                                                lockedDir = nd
                                                Haptics.bump()
                                                startRepeat(nd, DpadRepeatBurst)
                                            }
                                        }
                                    }
                                }
                            } finally {
                                unlockJob.cancel()
                                abandonJob.cancel()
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
                                if (!wasDir && !abandoned) {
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
                            var abandoned = false
                            // 同上：按住超过确认窗口还没滑也没抬手，判定为犹豫，主页单击作废
                            val abandonJob = scope.launch {
                                delay(TapHoldMs)
                                if (!fired) {
                                    abandoned = true
                                    Haptics.cancel()
                                }
                            }
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val dx = ch.position.x - start.x
                                    val dy = ch.position.y - start.y

                                    if (!fired) {
                                        // 横向分量只要明显大于纵向就算横滑（原来要 1.5 倍，
                                        // 稍带斜的拖动会整个落空——既不返回也不震，实测很常见的「没反应」）
                                        if (abs(dx) > thresholdPx && abs(dx) > abs(dy) * 1.2f) {
                                            preview = if (dx > 0) 1 else -1
                                            homeArm = preview
                                            fired = true
                                            Haptics.arm()
                                            fire(if (preview > 0) RemoteOps.KEY_MENU else RemoteOps.KEY_BACK)
                                        } else if (abs(dx) > previewPx && abs(dx) > abs(dy)) {
                                            val p = if (dx > 0) 1 else -1
                                            if (p != preview) {
                                                // 首次滑进「返回 / 菜单」待触发区：先给一记极轻的，别等 26dp
                                                if (preview == 0) Haptics.step()
                                                preview = p
                                                homeArm = p
                                            }
                                        }
                                    }
                                }
                            } finally {
                                abandonJob.cancel()
                                homePressed = false
                                homeArm = 0
                                if (!fired && !abandoned) {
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
                    .onGloballyPositioned { contentTopWin = it.positionInWindow().y }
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
                    HelpIcon(onClick = { showHelp = true })
                }
                Spacer(Modifier.height(8.dp))
                ConnectionStatusBar(
                    state = adbState,
                    ip = adbIp,
                    retryCount = retryCount,
                    onRetry = { AppGraph.adb.retryNow() },
                    label = currentLabel,
                    onPick = {
                        // 每次点开都重新读一遍，设置页刚改过名字也能立刻看到
                        devices = AppGraph.prefs.getIps()
                        showPicker = true
                    },
                    modifier = Modifier.onGloballyPositioned {
                        statusBottomWin = it.positionInWindow().y + it.size.height
                    },
                )
            }

            /* ---------- 电视输入条：浮在「连接状态条」与「关机/截屏」之间居中 ---------- */
            val barHeightPx = with(density) { TvInputBarHeight.toPx() }
            val gapTop = statusBottomWin
            val gapBottom = topKeyTopWin
            val gapCenter = if (gapTop > 0f && gapBottom > gapTop) (gapTop + gapBottom) / 2f else 0f
            val barTopPx = when {
                gapCenter > 0f ->
                    (gapCenter - barHeightPx / 2f)
                        .coerceAtLeast(gapTop + with(density) { 4.dp.toPx() })
                        .coerceAtMost(
                            (gapBottom - barHeightPx - with(density) { 4.dp.toPx() })
                                .coerceAtLeast(gapTop + with(density) { 4.dp.toPx() })
                        )
                else -> gapTop
            }
            if (barTopPx > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 16.dp)
                        .offset(y = with(density) { (barTopPx - contentTopWin).toDp() }),
                ) {
                    TvInputBar(
                        state = imeBar,
                        text = imeText,
                        onTextChange = {
                            imeText = it
                            lastLocalEditMs = System.currentTimeMillis()
                            AppGraph.ime.sendText(it)
                        },
                        // 点一下的分派全在 onImeBarTap 里：不是默认就切回、没装就引导装、没框就提示
                        onTap = { onImeBarTap() },
                        focusSignal = imeFocusTick,
                        onSend = {
                            // 回车 = 把这一格落定，再请求电视走到下一格。
                            // 不清空手机输入框：切框成功时电视会把新框内容 echo 回来，
                            // 切不动时手机内容和电视保持一致，不会出现「手机空了、电视还有字」。
                            AppGraph.ime.commit(imeText)
                            AppGraph.ime.nextField()
                        },
                    )
                }
            }

            /* ---------- 两条分界线现在作为布局元素放在三段 Column 里，保证线距严格相等 ---------- */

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

            /* ---------- 关机长按：大圈从四周向键心聚拢，收进键内才真的关机 ---------- */
            if (powerHold > 0.01f && powerCenterPage != Offset.Zero) {
                val prim = MaterialTheme.colorScheme.primary
                val centerPage = Offset(powerCenterPage.x - boxLeftWin, powerCenterPage.y - boxTopWin)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val p = powerHold
                    val keyR = ToolKeySize.toPx() / 2f
                    val r = keyR + (keyR * 2.4f - keyR) * (1f - p)
                    val alpha = 0.32f + 0.63f * p
                    drawCircle(
                        color = prim.copy(alpha = alpha),
                        radius = r,
                        center = centerPage,
                        style = Stroke(
                            width = (3.dp.toPx() * (1f - 0.5f * p)).coerceAtLeast(1.dp.toPx()),
                        ),
                    )
                    drawCircle(
                        color = prim.copy(alpha = alpha * 0.45f),
                        radius = r + 7.dp.toPx(),
                        center = centerPage,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    // 8 条径向短线，跟着圆一起往键心收
                    repeat(8) { i ->
                        val ang = (i * Math.PI / 4.0).toFloat()
                        val inset = r + 8.dp.toPx()
                        val len = (ToolKeySize.toPx() * 0.42f) * (1f - p) + 2.dp.toPx()
                        drawLine(
                            color = prim.copy(alpha = alpha * 0.85f),
                            start = Offset(centerPage.x + cos(ang) * inset, centerPage.y + sin(ang) * inset),
                            end = Offset(centerPage.x + cos(ang) * (inset + len), centerPage.y + sin(ang) * (inset + len)),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            /* ---------- 截图缩略图：贴在截屏键上方，2 秒自动收起 ---------- */
            shotPreview?.let { img ->
                if (shotCenterPage != Offset.Zero) {
                    val wDp = 120.dp
                    val ratio = if (img.width > 0) img.height.toFloat() / img.width.toFloat() else 0.5625f
                    val hDp = wDp * ratio.coerceIn(0.42f, 0.8f)
                    val cx = with(density) { (shotCenterPage.x - boxLeftWin).toDp() }
                    val cy = with(density) { (shotCenterPage.y - boxTopWin).toDp() }
                    Image(
                        bitmap = img,
                        contentDescription = "截图预览",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(
                                x = cx - wDp / 2,
                                y = cy - ToolKeySize / 2 - 14.dp - hDp,
                            )
                            .width(wDp)
                            .height(hDp)
                            .shadow(12.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White),
                    )
                }
            }

            /* ---------- 四区整组：上区(关机/截屏) / 音量区 / 中区 OK / 下区主页 ---------- */
            // 统一边缘距：每个键的边缘到最近分割线的距离都相等，屏太矮时等比压缩
            val edgeGap = ((maxHeight - TopReserve - GroupBottomPad - KeyStackBase - LineStroke * 3) / 6)
                .coerceIn(EdgeGapMin, EdgeGap)
            LaunchedEffect(edgeGap) { edgeGapDp = edgeGap }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = GroupBottomPad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                /* ---------- 上区：关机 / 截屏 ---------- */
                // 左右宽度被这两枚键平均分成 3 份：左留白 = 键间距 = 右留白
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { topKeyTopWin = it.positionInWindow().y },
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolKey(
                        label = "关机",
                        enabled = connected,
                        color = if (dark) DarkKeyBrick else LightKeyBrick,
                        onDown = { fire(RemoteOps.KEY_POWER) },
                        icon = { m, c -> PowerIcon(modifier = m, color = c) },
                        holdMillis = 1500,
                        onHoldProgress = { powerHold = it },
                        onCenter = { powerCenterPage = it },
                    )
                    ScreenshotButton(
                        onClick = onScreenshotClick,
                        enabled = connected && !isCapturing,
                        capturing = isCapturing,
                        color = if (dark) DarkKeyTeal else LightKeyTeal,
                        onCenter = { shotCenterPage = it },
                    )
                }

                Spacer(Modifier.height(edgeGap + LineStroke / 2))
                FadeLine()
                Spacer(Modifier.height((edgeGap - VolHotPad) + LineStroke / 2))

                /* ---------- 音量区：独占一区，左滑减 / 右滑加 / 上滑静音 ---------- */
                VolumeKey(
                    enabled = connected,
                    dark = dark,
                    onRepeatStart = { step ->
                        startRepeat(
                            if (step < 0) RemoteOps.KEY_VOLUME_DOWN else RemoteOps.KEY_VOLUME_UP,
                            VolRepeatBurst,
                        )
                    },
                    onRepeatStop = { stopRepeat() },
                    onMute = { fire(RemoteOps.KEY_VOLUME_MUTE) },
                )

                Spacer(Modifier.height((edgeGap - VolHotPad) + LineStroke / 2))
                FadeLine()
                Spacer(Modifier.height(edgeGap + LineStroke / 2))

                val okScale by animateFloatAsState(
                    targetValue = when {
                        dirMode -> 0.9f
                        okPressed -> 0.95f
                        else -> 1f
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "okScale",
                )
                // 锁定方向后，OK 键朝那个方向「推」一小段，给摇杆式的按压反馈
                val snapPx = with(density) { 9.dp.toPx() }
                val snapX = when {
                    !dirMode -> 0f
                    lockedDir == RemoteOps.KEY_DPAD_LEFT -> -snapPx
                    lockedDir == RemoteOps.KEY_DPAD_RIGHT -> snapPx
                    else -> 0f
                }
                val snapY = when {
                    !dirMode -> 0f
                    lockedDir == RemoteOps.KEY_DPAD_UP -> -snapPx
                    lockedDir == RemoteOps.KEY_DPAD_DOWN -> snapPx
                    else -> 0f
                }
                val okGlyph = when {
                    dirMode && lockedDir == RemoteOps.KEY_DPAD_UP -> "▲"
                    dirMode && lockedDir == RemoteOps.KEY_DPAD_DOWN -> "▼"
                    dirMode && lockedDir == RemoteOps.KEY_DPAD_LEFT -> "◀"
                    dirMode && lockedDir == RemoteOps.KEY_DPAD_RIGHT -> "▶"
                    else -> "OK"
                }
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
                            translationX = dragXs + snapX
                            translationY = dragYs + snapY
                            alpha = if (connected) 1f else 0.4f
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = okGlyph,
                            color = Color.White,
                            fontSize = if (dirMode) 22.sp else 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        )
                    }
                }

                Spacer(Modifier.height(edgeGap + LineStroke / 2))
                FadeLine()
                Spacer(Modifier.height(edgeGap + LineStroke / 2))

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
            // 只留「一次性动作反馈」（截屏已保存、按键发送失败…，3 秒自动消失）。
            // 连接状态不再在这里常驻一条红字——输入条已经把它说清楚了，两处重复只会更吵。
            val tip = message
            tip?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    // 错误用红字，普通提示沿用中性色，两者终于能分开看
                    color = if (messageIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp),
                )
            }
        }
    }

    if (showHelp) {
        RemoteHelpSheet(onDismiss = { showHelp = false })
    }
    // 顶部「选择电视」：点条目就切过去并记为默认
    // 返回键先收浮层，不然会直接退出遥控页（和配对层的行为保持一致）
    BackHandler(enabled = showPicker) { showPicker = false }
    if (showPicker) Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.30f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { showPicker = false },
                ),
        )
        if (devices.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 104.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(20.dp),
            ) {
                Text(
                    text = "还没有电视",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "先到设置里点右上角 ＋ 添加一台",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 104.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(vertical = 10.dp),
            ) {
                Text(
                    text = "选择电视",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                devices.forEach { entry ->
                    val isCurrent = entry.ip == adbIp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                } else {
                                    Color.Transparent
                                },
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                showPicker = false
                                AppGraph.prefs.setDefaultIp(entry.ip, entry.port)
                                devices = AppGraph.prefs.getIps()
                                scope.launch { AppGraph.adb.connect(entry.ip, entry.port) }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = "${entry.ip} : ${entry.port}",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (isCurrent) {
                            Text(
                                text = if (connected) "已连接" else "当前",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Text(
                    text = "点一下就切到这台电视，并记为默认",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp),
                )
            }
        }
    }    // 电视输入配对弹层：只需要 6 位码，地址沿用当前电视
    if (showPair) {
        ImePairSheet(
            ip = imeIp ?: "当前电视",
            error = pairError,
            busy = imeLink is ImeLinkState.Connecting,
            onPair = { pairIme(it) },
            imeMissing = imeMissing,
            installing = imeInstalling,
            stageText = imeStage,
            installError = imeInstallError,
            onInstallIme = { installIme() },
            onDismiss = {
                showPair = false
                pairError = null
                imeMissing = false
                imeInstallError = null
            },
        )
    }
}

/** 三段之间的分界线：中间实、两头淡，1dp，作为布局元素参与排布 */
@Composable
private fun FadeLine(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(LineStroke)
            .background(
                Brush.horizontalGradient(
                    0.00f to Color.Transparent,
                    0.24f to color,
                    0.50f to color,
                    0.76f to color,
                    1.00f to Color.Transparent,
                ),
            ),
    )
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

/* ---------------- 音量区：独占一区，左滑减 / 右滑加 / 上滑静音 ---------------- */

/**
 * 音量键：独占一区、与主页键同尺寸，整行高度都是触控热区。
 *  - 左滑减、右滑加，越过 12dp 阈值锁定方向并连发，滑回原处即停
 *  - 上滑越过 22dp 切一次静音
 * 按下立刻提亮、按住时键面分裂出 ◀ ▶ 两个方向位，被按住那侧点亮并走扫动条。
 */
@Composable
private fun VolumeKey(
    enabled: Boolean,
    dark: Boolean,
    onRepeatStart: (Int) -> Unit,
    onRepeatStop: () -> Unit,
    onMute: () -> Unit,
) {
    val density = LocalDensity.current
    val dragPx = with(density) { 12.dp.toPx() }
    val mutePx = with(density) { 22.dp.toPx() }

    var engaged by remember { mutableStateOf(false) }   // 手指是否落在音量区
    var dir by remember { mutableIntStateOf(0) }        // -1 减 / 1 加 / 0 未定
    var muted by remember { mutableStateOf(false) }     // 本次手势是否已切过静音

    val scale by animateFloatAsState(
        targetValue = if (engaged) 1.06f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "volScale",
    )
    val glow by animateFloatAsState(
        targetValue = if (engaged) 1f else 0f,
        animationSpec = tween(120),
        label = "volGlow",
    )
    // 按住（未静音）时常态图标淡出、左右方向位淡入
    val split by animateFloatAsState(
        targetValue = if (engaged && !muted) 1f else 0f,
        animationSpec = tween(130),
        label = "volSplit",
    )
    // 上滑静音后键面切到「静音」提示
    val muteGlow by animateFloatAsState(
        targetValue = if (muted) 1f else 0f,
        animationSpec = tween(130),
        label = "volMute",
    )
    // 拖动时底部白条从中心朝拖动方向扫动，表示「正在连续调音量」
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(dir) {
        if (dir == 0) {
            sweep.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            sweep.snapTo(0f)
            sweep.animateTo(1f, animationSpec = tween(680, easing = LinearEasing))
        }
    }
    // 拖动期间不再另起一条 150ms 的震动计时：音量每格都走 startRepeat，震动已经在
    // 每一发按键上发出（和按键节奏严格对齐），这里再震一次会和它叠成两声

    // 整行热区：手指落在音量区的任何位置都能滑，不必精确点中方块
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(VolHotHeight)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    engaged = true
                    val start = down.position
                    var d = 0
                    var muteArmed = false
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            val dx = ch.position.x - start.x
                            val dy = ch.position.y - start.y
                            // 上滑优先判定静音，一次手势只切一次
                            if (!muteArmed && dy < -mutePx && abs(dy) > abs(dx) * 1.4f) {
                                muteArmed = true
                                muted = true
                                d = 0
                                dir = 0
                                onRepeatStop()
                                onMute()
                                Haptics.bump()
                                continue
                            }
                            if (muteArmed) continue
                            if (d == 0) {
                                if (abs(dx) > dragPx && abs(dx) > abs(dy)) {
                                    d = if (dx > 0) 1 else -1
                                    dir = d
                                    onRepeatStart(d)
                                    Haptics.bump()
                                }
                            } else {
                                val nd = if (dx > 0) 1 else -1
                                if (abs(dx) > dragPx * 0.6f && nd != d) {
                                    d = nd
                                    dir = nd
                                    onRepeatStart(nd)
                                    Haptics.bump()
                                }
                            }
                        }
                    } finally {
                        onRepeatStop()
                        dir = 0
                        muted = false
                        engaged = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = if (dark) DarkKeyPurple else LightKeyPurple,
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
            modifier = Modifier
                .size(VolKeySize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (enabled) 1f else 0.4f
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                // 按下：整键提亮，像被「抓住」
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.13f * glow)),
                )
                // 常态：喇叭 + −／＋，按住时整体淡出
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.alpha((1f - split) * (1f - muteGlow)),
                ) {
                    SpeakerIcon(modifier = Modifier.size(24.dp), color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "−",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(26.dp))
                        Text(
                            text = "+",
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                // 按住：键面分裂成左右两个方向位，跟 OK 区方向锁定同一套语言
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(split)
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VolDirCell(
                        arrow = "◀",
                        sign = "−",
                        active = dir < 0,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .width(1.dp)
                            .fillMaxHeight(0.56f)
                            .background(Color.White.copy(alpha = 0.25f)),
                    )
                    VolDirCell(
                        arrow = "▶",
                        sign = "＋",
                        active = dir > 0,
                        modifier = Modifier.weight(1f),
                    )
                }
                // 上滑静音：键面整块切成「静音」提示
                Text(
                    text = "静音",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.alpha(muteGlow),
                )
                // 底部扫动条：只在拖动调音量时出现
                if (dir != 0) {
                    val p = sweep.value.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 7.dp)
                            .fillMaxWidth(0.56f)
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(2.dp)),
                        contentAlignment = if (dir > 0) Alignment.CenterEnd else Alignment.CenterStart,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(p.coerceAtLeast(0.06f))
                                .fillMaxHeight()
                                .background(Color.White, RoundedCornerShape(2.dp)),
                        )
                    }
                }
            }
        }
    }
}

/** 音量键按住时的单个方向位：箭头 + 符号，选中的一侧提亮并轻微放大 */
@Composable
private fun VolDirCell(
    arrow: String,
    sign: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg by animateFloatAsState(
        targetValue = if (active) 0.34f else 0.06f,
        animationSpec = tween(110),
        label = "volCellBg",
    )
    val cellScale by animateFloatAsState(
        targetValue = if (active) 1f else 0.92f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "volCellScale",
    )
    Column(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = cellScale
                scaleY = cellScale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = bg)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = arrow,
            color = Color.White.copy(alpha = if (active) 1f else 0.55f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = sign,
            color = Color.White.copy(alpha = if (active) 1f else 0.6f),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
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
    holdMillis: Int = 0,
    onHoldProgress: (Float) -> Unit = {},
    onCenter: (Offset) -> Unit = {},
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "toolScale",
    )

    // 需要长按的键：按下后每 16ms 推进一次进度，走满 holdMillis 才真正触发，中途松手归零取消
    if (holdMillis > 0) {
        LaunchedEffect(pressed) {
            if (!pressed) {
                onHoldProgress(0f)
                return@LaunchedEffect
            }
            val t0 = SystemClock.elapsedRealtime()
            while (true) {
                val p = ((SystemClock.elapsedRealtime() - t0).toFloat() / holdMillis).coerceIn(0f, 1f)
                onHoldProgress(p)
                if (p >= 1f) {
                    Haptics.power()
                    onDown()
                    break
                }
                delay(16)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = color,
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
        modifier = modifier
            .size(ToolKeySize)
            .onGloballyPositioned { c ->
                val p = c.positionInWindow()
                onCenter(Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f))
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.4f
            }
            .pointerInput(enabled, holdMillis) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (holdMillis <= 0) {
                        Haptics.tick()
                        onDown()
                    }
                    waitForUpOrCancellation()
                    pressed = false
                    if (holdMillis > 0) onHoldProgress(0f)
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
    onCenter: (Offset) -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shotScale",
    )
    val haptic = LocalHapticFeedback.current
    // 旋转只在「截屏中」那一两秒里需要。原来用 rememberInfiniteTransition，页面一进来就逐帧跑，
    // 一直空转到永远 —— 遥控页是常驻页面，这等于白烧 CPU/电量。改成按 capturing 起停。
    val spin = remember { Animatable(0f) }
    LaunchedEffect(capturing) {
        if (!capturing) {
            spin.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            spin.snapTo(0f)
            spin.animateTo(360f, tween(900, easing = LinearEasing))
        }
    }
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
            .onGloballyPositioned { c ->
                val p = c.positionInWindow()
                onCenter(Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f))
            }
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
                        .graphicsLayer { rotationZ = spin.value },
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

/* ---------------- 使用说明：右上角叹号 + 弹层 ---------------- */

/** 顶栏右上角的圆形感叹号入口 */
@Composable
private fun HelpIcon(onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .size(34.dp)               // 触控热区，视觉主体只有 20dp
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            // 与底栏图标同一套线条语言：8% 圆头描边、无填充
            val sw = size.width * 0.08f
            val ring = size.minDimension / 2f - sw / 2f
            drawCircle(
                color = tint,
                radius = ring,
                center = center,
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
            val cx = center.x
            drawLine(
                color = tint,
                start = Offset(cx, size.height * 0.30f),
                end = Offset(cx, size.height * 0.54f),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = tint,
                radius = sw * 0.62f,
                center = Offset(cx, size.height * 0.70f),
            )
        }
    }
}

@Composable
private fun RemoteHelpSheet(onDismiss: () -> Unit) {
    AppSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "怎么用",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(18.dp))
            HelpItem("关机", "按住 1.5 秒才发出指令，中途松手立即取消。")
            HelpItem("音量区", "左右滑动调节音量，右滑加、左滑减，按住不放会连续调；向上滑切换静音。")
            HelpItem("方向区（OK 四周）", "在 OK 周围按住或滑动即发对应方向键，按住不动会连续走，松手停。")
            HelpItem("OK 键", "0.4 秒内抬手 = 确认；按住超过 0.4 秒算犹豫，抬手不发。")
            HelpItem("主页键", "点一下回主页（同样 0.4 秒内抬手才生效）；向左滑 = 返回，向右滑 = 菜单。")
            HelpItem("文字输入", "顶部跨屏输入功能，需要电视端安装卡喵输入法并跟手机配对；安装方法：点右下角安装入口。")
        }
    }
}

@Composable
private fun HelpItem(title: String, body: String) {
    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 20.sp,
        )
    }
}
