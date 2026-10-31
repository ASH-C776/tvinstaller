package com.tvinstaller.ui.remote

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

/** 遥控页：方向键 + 功能键 + 文本输入 + 截屏（单页一屏不滚动） */
@Composable
fun RemoteScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val adbState by AppGraph.adb.state.collectAsState()
    val adbIp by AppGraph.adb.currentIp.collectAsState()
    val dark = LocalIsDarkTheme.current

    var textInput by rememberSaveable { mutableStateOf("") }
    var sending by rememberSaveable { mutableStateOf(false) }
    var screenBusy by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    val connected = adbState == AdbState.Connected
    fun sendKey(code: Int) {
        if (!connected || screenBusy) return
        screenBusy = true
        scope.launch {
            val ok = AppGraph.adb.withConnection { RemoteOps.keyEvent(it, code) } == true
            screenBusy = false
            message = if (ok) null else "按键发送失败，请检查连接"
        }
    }

    fun sendText() {
        val t = textInput.trim()
        if (t.isEmpty() || !connected || sending) return
        sending = true
        scope.launch {
            val ok = AppGraph.adb.withConnection { RemoteOps.inputText(it, t) } == true
            sending = false
            message = if (ok) "已发送：$t" else "文本发送失败，请检查连接"
        }
    }

    fun takeShot() {
        if (!connected || screenBusy) return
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
        // 外层 Box：imePadding 使键盘弹出时悬浮输入行跟随上移，不再被输入法遮挡
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // ---- 遥控内容区（方向键/功能键/截屏） ----
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                    Text(
                        text = "遥控",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Spacer(Modifier.height(4.dp))
                ConnectionStatusBar(state = adbState, ip = adbIp)
                Spacer(Modifier.height(12.dp))

                // ---- 上方：方向键十字 + 功能键（遥控按钮集中在上部） ----
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    RemoteKeyButton(label = "▲", onClick = { sendKey(RemoteOps.KEY_DPAD_UP) })
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RemoteKeyButton(label = "◀", onClick = { sendKey(RemoteOps.KEY_DPAD_LEFT) })
                        Spacer(Modifier.width(5.dp))
                        RemoteKeyButton(
                            label = "OK",
                            onClick = { sendKey(RemoteOps.KEY_DPAD_CENTER) },
                            isPrimary = true,
                        )
                        Spacer(Modifier.width(5.dp))
                        RemoteKeyButton(label = "▶", onClick = { sendKey(RemoteOps.KEY_DPAD_RIGHT) })
                    }
                    Spacer(Modifier.height(5.dp))
                    RemoteKeyButton(label = "▼", onClick = { sendKey(RemoteOps.KEY_DPAD_DOWN) })
                }

                Spacer(Modifier.height(14.dp))
                // 功能键行：返回 / 主页 / 菜单 / 截屏（截屏不再独占一行）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RemoteKeyButton(
                        label = "返回",
                        onClick = { sendKey(RemoteOps.KEY_BACK) },
                        color = if (dark) DarkKeyPurple else LightKeyPurple,
                        modifier = Modifier.weight(1f),
                    )
                    RemoteKeyButton(
                        label = "主页",
                        onClick = { sendKey(RemoteOps.KEY_HOME) },
                        color = if (dark) DarkKeyTeal else LightKeyTeal,
                        modifier = Modifier.weight(1f),
                    )
                    RemoteKeyButton(
                        label = "菜单",
                        onClick = { sendKey(RemoteOps.KEY_MENU) },
                        color = if (dark) DarkKeyBrick else LightKeyBrick,
                        modifier = Modifier.weight(1f),
                    )
                    RemoteKeyButton(
                        label = "截屏",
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
                        color = if (dark) DarkKeyBlue else LightKeyBlue,
                        enabled = connected && !screenBusy,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (!connected) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "未连接电视，遥控功能不可用",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // ---- 悬浮输入行：浮在遥控内容上层，宽度随输入文字自适应 ----
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            ) {
                message?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        textAlign = TextAlign.Center,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    // 输入框宽度随文本增长：每字约 15dp，下限 200dp，上限 230dp（手机屏宽约 360-410dp，需给发送按钮留位）
                    val inputWidth = ((textInput.length + 3) * 15).dp.coerceIn(200.dp, 230.dp)
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        modifier = Modifier
                            .width(inputWidth)
                            .height(56.dp),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { sendText() },
                        enabled = connected && !sending && textInput.isNotBlank(),
                        modifier = Modifier.height(56.dp),
                    ) { Text(if (sending) "发送中…" else "发送") }
                }
            }
        }
    }
}

/** 遥控圆形按键：按下缩放动效 + 触觉震动反馈 */
@Composable
private fun RemoteKeyButton(
    label: String,
    onClick: () -> Unit,
    isPrimary: Boolean = false,
    color: Color? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val bg = color ?: if (isPrimary) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "keyScale",
    )
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = CircleShape,
        color = bg,
        modifier = modifier
            .height(if (isPrimary) 64.dp else 56.dp)
            .width(if (isPrimary) 64.dp else 56.dp)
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
            Text(
                text = label,
                color = if (isPrimary) MaterialTheme.colorScheme.onSecondary else Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
