package com.tvinstaller.ui.mirror

import android.graphics.Outline
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tvinstaller.AppGraph
import com.tvinstaller.adb.AdbState
import com.tvinstaller.mirror.MirrorGate
import com.tvinstaller.mirror.MirrorSession
import com.tvinstaller.mirror.MirrorState
import com.tvinstaller.mirror.MirrorSupport
import com.tvinstaller.mirror.ScrcpyServer
import com.tvinstaller.ui.theme.Alpha
import com.tvinstaller.ui.theme.Corner
import com.tvinstaller.ui.theme.Spacing
import com.tvinstaller.ui.theme.scrimColor

/**
 * 画面浮层：整块盖在页面之上，不参与主布局流（避免遥控页 edgeGap 重算抖动）。
 *
 * 形态：贴顶的 16:9 卡片，卡片就是画面本身 —— 没有标题栏、没有说明行，
 * 关闭 × 压在画面右上角。卡片与画面用同一个圆角令牌 [Corner.Sheet]，
 * TextureView 靠 outline 裁形（独立 surface 父级 clip 裁不到，这里不存在这个问题）。
 *
 * 打开即开始「过闸门 → 推 server → 起流」；关闭（右上 ×、返回键）走同一个 [MirrorSession.close]。
 * 打开状态由调用方用普通 remember 管理，不进 rememberSaveable —— 旋转重建后不该出现
 * 「弹窗还在、会话早没了」。
 */
@Composable
fun MirrorOverlay(onClose: () -> Unit) {

    val context = LocalContext.current
    var state by remember { mutableStateOf<MirrorState>(MirrorState.Connecting) }
    var prepared by remember { mutableStateOf(false) }
    var surfaceEpoch by remember { mutableIntStateOf(0) }
    val surfaceHolder = remember { mutableStateOf<android.view.Surface?>(null) }
    val sessionHolder = remember { mutableStateOf<MirrorSession?>(null) }
    val adbState by AppGraph.adb.state.collectAsState()

    // 目标身份：闸门的软记忆按 ip 记，换台机器互不影响
    val target = remember { AppGraph.adb.currentIp.value.orEmpty() }

    BackHandler { onClose() }

    // 1) 先过安全闸门，再把 jar 推到位（短操作，照常计入 activeOps）
    //
    //    闸门拦住的是「一请求虚拟显示就把电视显示栈带崩」的机型（创维 8R710 系，
    //    实测厂商 screenrecord 服务 SIGSEGV → surfaceflinger abort → 框架重启）。
    //    见 MirrorGate 里的 crash buffer 摘要。底栏入口正常情况下已经置灰，
    //    这里再判一次是兜住断连重连、换设备那几秒的空档。
    LaunchedEffect(Unit) {
        if (adbState != AdbState.Connected) {
            state = MirrorState.Failed("还没连上电视，先连上再看画面")
            return@LaunchedEffect
        }
        val dadb0 = AppGraph.adb.peekConnection() ?: run {
            state = MirrorState.Failed("连接已断开")
            return@LaunchedEffect
        }
        val blocked = MirrorGate.check(dadb0, target)
        if (blocked !is MirrorSupport.Yes) {
            // 判不出来也当不支持：宁可少看一次，也别把电视再搞崩
            state = MirrorState.Failed(
                (blocked as? MirrorSupport.No)?.reason ?: "这台设备不支持画面预览",
            )
            return@LaunchedEffect
        }
        val ok = AppGraph.adb.withConnection { dadb -> ScrcpyServer.ensureOnDevice(context, dadb) }
        when (ok) {
            true -> prepared = true
            null -> state = MirrorState.Failed("连接已断开")
            else -> state = MirrorState.Failed("画面服务推送失败，检查连接后重试")
        }
    }

    // 起流失败就把这台设备记下来：本进程内不再重试，宁可少一次功能也不反复折腾电视
    LaunchedEffect(state) {
        val s = state
        if (s is MirrorState.Failed && target.isNotEmpty() &&
            (s.message.startsWith("电视端启动失败") || s.message.startsWith("没有连上画面通道"))
        ) {
            MirrorGate.markFailed(target)
        }
    }

    // 2) 起流：jar 到位且 Surface 可用
    LaunchedEffect(prepared, surfaceEpoch) {
        if (!prepared) return@LaunchedEffect
        val surface = surfaceHolder.value ?: return@LaunchedEffect
        sessionHolder.value?.close()
        val dadb = AppGraph.adb.peekConnection() ?: run {
            state = MirrorState.Failed("连接已断开")
            return@LaunchedEffect
        }
        val session = MirrorSession(dadb, surface) { s -> state = s }
        sessionHolder.value = session
        session.start()
    }

    // 3) 断连自动收口：卡喵的 ADB 会因心跳/推送短暂跳到 Connecting，不能一抖就收，
    //    必须确认「持续不在 Connected」才真收口，避免刚开画面就被关掉
    LaunchedEffect(Unit) {
        snapshotFlow { AppGraph.adb.state.value }
            .distinctUntilChanged()
            .collectLatest { s ->
                if (s == AdbState.Connected) return@collectLatest
                delay(1_200)
                if (AppGraph.adb.state.value != AdbState.Connected) {
                    val running = sessionHolder.value ?: return@collectLatest
                    running.close()
                    sessionHolder.value = null
                    state = MirrorState.Failed("连接已断开")
                }
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            sessionHolder.value?.close()
            sessionHolder.value = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrimColor()),
        contentAlignment = Alignment.TopCenter,
    ) {
        // 卡片 = 画面：不留标题行，整块宽度给画面，贴顶只留一点呼吸
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = Spacing.Md)
                .padding(top = Spacing.Xl),
            shape = RoundedCornerShape(Corner.Sheet),
            color = MaterialTheme.colorScheme.background,
            shadowElevation = 12.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(Corner.Sheet))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = Alpha.KeyBorder)),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            // 圆角靠 outline 裁：TextureView 走普通视图树，裁得干净
                            clipToOutline = true
                            outlineProvider = object : ViewOutlineProvider() {
                                override fun getOutline(view: View, outline: Outline) {
                                    // 与卡片同一个圆角令牌，四角严丝合缝
                                    val r = Corner.Sheet.value * view.resources.displayMetrics.density
                                    outline.setRoundRect(0, 0, view.width, view.height, r)
                                }
                            }
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(
                                    st: SurfaceTexture,
                                    width: Int,
                                    height: Int,
                                ) {
                                    st.setDefaultBufferSize(1280, 720)
                                    surfaceHolder.value?.release()
                                    surfaceHolder.value = android.view.Surface(st)
                                    surfaceEpoch += 1
                                }

                                override fun onSurfaceTextureSizeChanged(
                                    st: SurfaceTexture,
                                    width: Int,
                                    height: Int,
                                ) = Unit

                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    sessionHolder.value?.close()
                                    sessionHolder.value = null
                                    surfaceHolder.value?.release()
                                    surfaceHolder.value = null
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                            }
                        }
                    },
                )

                // 首帧之前不给黑框：底色 + 加载态 / 失败文案（都压在画面区里，不额外占行）
                when (val s = state) {
                    is MirrorState.Running -> Unit
                    is MirrorState.Failed -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = s.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = Spacing.Xl),
                        )
                    }
                    else -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                // 关闭 ×：压在画面右上角，原生 Close 图标 + 轻底色圆钮，热区 36dp
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(Spacing.Sm)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭画面",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
