package com.tvinstaller.ui.remote

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvinstaller.ime.ImeBarState
import com.tvinstaller.ime.ImeStage
import com.tvinstaller.ui.theme.Corner
import com.tvinstaller.ui.theme.panelSurface
import com.tvinstaller.ui.theme.statusPalette

/** 输入条高度：贴着状态条下面的一条，不抢遥控按键的位置 */
val TvInputBarHeight = 46.dp

/**
 * 电视文字输入条。
 *
 * 显示什么完全由 [state] 决定（见 `ime/ImeBarState.kt`）：灰=没开始/无关，橙=点一下能解决，
 * 红=得去别处动手，绿=能用。点一下统一回调 [onTap]，由上层按阶段决定是连、是切默认、
 * 是弹配对还是弹键盘；要焦点只认 [focusSignal]。
 */
@Composable
fun TvInputBar(
    state: ImeBarState,
    text: String,
    onTextChange: (String) -> Unit,
    onTap: () -> Unit,
    focusSignal: Int,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = statusPalette()

    val dotColor: Color = when (state.stage) {
        ImeStage.Ready -> palette.green
        ImeStage.NoField -> palette.gray
        ImeStage.NoIp -> palette.gray
        ImeStage.AdbDown, ImeStage.NotInstalled -> palette.red
        ImeStage.NotDefault, ImeStage.Unpaired, ImeStage.Reconnecting, ImeStage.Busy -> palette.orange
    }
    val showPlaceholder = text.isEmpty() && !state.stage.canType

    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }

    // 用 TextFieldValue 而不是 String：外部同步进来的内容（电视那边已有的字）要把光标摆到末尾
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    LaunchedEffect(text) {
        if (field.text != text) field = TextFieldValue(text, TextRange(text.length))
    }

    // 断线时清掉焦点，避免键盘还挂着
    LaunchedEffect(state.stage) {
        if (!state.stage.canType) {
            focused = false
            keyboard?.hide()
        }
    }

    // 上层确认完「电视那边确实是卡喵输入法、链路能用」之后才让它要焦点
    LaunchedEffect(focusSignal) {
        if (focusSignal > 0 && state.stage.canType) {
            focus.requestFocus()
            keyboard?.show()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TvInputBarHeight),
        shape = RoundedCornerShape(Corner.Md),
        // 与连接状态条同一档圆角；底色走面板令牌，不再就地写 0xFF2E333C/0xFFFFFFFF
        color = panelSurface(),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = TvInputBarHeight)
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
                    .clickable { onTap() },
            ) {
                if (state.stage.canType) {
                    if (text.isEmpty() && !focused) {
                        Text(
                            text = state.text,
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
                        text = state.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.width(6.dp))
            EnterButton(
                enabled = state.stage.canType && text.isNotEmpty(),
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
    val enterShape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(enterShape)
            .background(bg, enterShape)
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

/** 占位：某些布局里需要一条空的输入条高度 */
@Composable
fun TvInputBarSpacer(modifier: Modifier = Modifier) {
    Spacer(modifier.heightIn(min = TvInputBarHeight))
}
