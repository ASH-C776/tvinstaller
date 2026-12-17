package com.tvinstaller.ui.remote

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvinstaller.ime.ImeLinkState
import com.tvinstaller.ui.theme.DarkStatusGray
import com.tvinstaller.ui.theme.DarkStatusGreen
import com.tvinstaller.ui.theme.DarkStatusOrange
import com.tvinstaller.ui.theme.DarkStatusRed
import com.tvinstaller.ui.theme.LightStatusGray
import com.tvinstaller.ui.theme.LightStatusGreen
import com.tvinstaller.ui.theme.LightStatusOrange
import com.tvinstaller.ui.theme.LightStatusRed
import com.tvinstaller.ui.theme.LocalIsDarkTheme

/** 输入条高度：贴着状态条下面的一条，不抢遥控按键的位置 */
val TvInputBarHeight = 46.dp

/**
 * 电视文字输入条。
 *
 * - 未连接：整条可点，点了就去连（同一台电视的 47231 端口）
 * - 需要配对：整条可点，打开 6 位码弹层
 * - 已连接：点一下就展开手机键盘，边打边发到电视（覆盖式草稿），右侧按钮落定
 */
@Composable
fun TvInputBar(
    link: ImeLinkState,
    text: String,
    onTextChange: (String) -> Unit,
    onTapWhenOffline: () -> Unit,
    onNextField: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDarkTheme.current
    val green = if (dark) DarkStatusGreen else LightStatusGreen
    val orange = if (dark) DarkStatusOrange else LightStatusOrange
    val red = if (dark) DarkStatusRed else LightStatusRed
    val gray = if (dark) DarkStatusGray else LightStatusGray

    val connected = link is ImeLinkState.Connected
    val dotColor: Color = when (link) {
        is ImeLinkState.Connected -> green
        ImeLinkState.Connecting -> orange
        ImeLinkState.NeedPair -> orange
        is ImeLinkState.Failed -> red
        ImeLinkState.Idle -> gray
    }
    val hint = when (link) {
        is ImeLinkState.Connected -> "在电视上打字"
        ImeLinkState.Connecting -> "正在连接电视输入…"
        ImeLinkState.NeedPair -> "点击输入 6 位配对码"
        is ImeLinkState.Failed -> link.reason
        ImeLinkState.Idle -> "点击启用电视文字输入"
    }

    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }

    // 用 TextFieldValue 而不是 String：外部同步进来的内容（电视那边已有的字）要把光标摆到末尾
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    LaunchedEffect(text) {
        if (field.text != text) field = TextFieldValue(text, TextRange(text.length))
    }

    // 断线时清掉焦点，避免键盘还挂着
    LaunchedEffect(connected) {
        if (!connected) {
            focused = false
            keyboard?.hide()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(TvInputBarHeight),
        shape = RoundedCornerShape(12.dp),
        color = if (dark) Color(0xFF2E333C) else Color(0xFFFFFFFF),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape),
            )
            Spacer(Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (connected) Modifier
                            .clickable { focus.requestFocus() }
                        else Modifier.clickable { onTapWhenOffline() },
                    ),
            ) {
                if (connected) {
                    if (text.isEmpty() && !focused) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = field,
                        onValueChange = {
                            field = it
                            if (it.text != text) onTextChange(it.text)
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { onSend() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focus)
                            .onFocusChanged { focused = it.isFocused },
                    )
                } else {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.width(6.dp))
            EnterButton(
                enabled = connected && text.isNotEmpty(),
                onClick = {
                    onSend()
                    keyboard?.hide()
                },
            )
        }
    }
}

/** 右侧回车键：圆角方框（跟主页键同一套圆角语言），里面是「↵」回车箭头 */
@Composable
private fun EnterButton(enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    }
    val bg = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(bg, RoundedCornerShape(12.dp))
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(17.dp)) {
            val w = size.width
            val sw = w * 0.105f
            // ↵：从右上折下来，再向左走，末端是一个朝左的箭头
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.80f, w * 0.24f)
                lineTo(w * 0.80f, w * 0.62f)
                lineTo(w * 0.24f, w * 0.62f)
            }
            drawPath(
                path = path,
                color = tint,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = sw,
                    cap = StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ),
            )
            // 箭头两撇
            drawLine(
                color = tint,
                start = Offset(w * 0.24f, w * 0.62f),
                end = Offset(w * 0.44f, w * 0.42f),
                strokeWidth = sw, cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.24f, w * 0.62f),
                end = Offset(w * 0.44f, w * 0.82f),
                strokeWidth = sw, cap = StrokeCap.Round,
            )
        }
    }
}
