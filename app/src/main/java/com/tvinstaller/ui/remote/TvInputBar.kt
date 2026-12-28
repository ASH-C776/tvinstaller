package com.tvinstaller.ui.remote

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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvinstaller.R
import com.tvinstaller.ui.theme.Alpha
import com.tvinstaller.ui.theme.Corner
import com.tvinstaller.ui.theme.panelSurface
import com.tvinstaller.ui.theme.statusPalette

/** 输入条高度：贴着状态条下面的一条，不抢遥控按键的位置 */
val TvInputBarHeight = 46.dp

/** 输入条只有这一个字面：跨屏输入 */
private const val ImeBarLabel = "跨屏输入"

/**
 * 电视文字输入条（极简两态）。
 *
 * 文案永远是「跨屏输入」，不再显示阶段提示、输入法名字或任何引导话术：
 * - [ready] = true（已装 + 已默认 + 已配对）：绿点，点一下就能打字；
 * - [ready] = false：淡红点，点一下由上层拉起三步初始化弹层。
 *
 * 键盘要焦点只认 [focusSignal]；未就绪时自动收起键盘。
 */
@Composable
fun TvInputBar(
    ready: Boolean,
    text: String,
    onTextChange: (String) -> Unit,
    onTap: () -> Unit,
    focusSignal: Int,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    /** 配对层等浮层开着时由上层置 true：本条不再主动收起键盘，键盘交给浮层 */
    imeHold: Boolean = false,
) {
    val palette = statusPalette()
    val dotColor: Color = if (ready) palette.green else palette.red

    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }

    // 用 TextFieldValue 而不是 String：外部同步进来的内容（电视那边已有的字）要把光标摆到末尾
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    LaunchedEffect(text) {
        if (field.text != text) field = TextFieldValue(text, TextRange(text.length))
    }

    // 未就绪时清掉焦点，避免键盘还挂着
    // [imeHold] = 外面有浮层正在用键盘（配对输码）：此时键盘不归本条管，
    // 一次都不许收 —— 否则电视那边状态一变，这里就把配对码输到一半的键盘顶掉
    LaunchedEffect(ready, imeHold) {
        if (imeHold) return@LaunchedEffect
        if (!ready && focused) {
            focused = false
            keyboard?.hide()
        }
    }

    // 上层确认完「三项都满足、链路能用」之后才让它要焦点
    LaunchedEffect(focusSignal) {
        if (focusSignal > 0 && ready) {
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
                if (ready) {
                    if (text.isEmpty() && !focused) {
                        Text(
                            text = ImeBarLabel,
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
                        text = ImeBarLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.width(6.dp))
            EnterButton(
                enabled = ready && text.isNotEmpty(),
                onClick = {
                    onSend()
                    keyboard?.hide()
                },
            )
        }
    }
}

/** 右侧回车键：圆角方框（跟主页键同一套圆角语言），里面是 Material outlined 的「↵」 */
@Composable
private fun EnterButton(enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = Alpha.Disabled)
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
        // 24dp 栅格里箭头墨迹占 19×12，显示 18dp 时约 14.3×9dp：
        // 高度接近改前手绘的 9.9dp，宽度按库图真实比例展开，不挤压 36dp 按钮。
        Icon(
            painter = painterResource(R.drawable.ic_enter_return),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 占位：某些布局里需要一条空的输入条高度 */
@Composable
fun TvInputBarSpacer(modifier: Modifier = Modifier) {
    Spacer(modifier.heightIn(min = TvInputBarHeight))
}
