package com.tvinstaller.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvinstaller.ui.components.AppSheet

/**
 * 配对弹层：只要 6 位码。
 *
 * 地址不需要用户填——用的就是当前连着的那台电视（ADB 同一 IP），
 * 所以这里只把电视面板上显示的 6 位码敲进来，一次配对以后自动记令牌。
 * 高度刻意压住：标题一行 + 一排格子，键盘弹起时也不会被挡。
 *
 * 电视上没装喵喵输入法时，这个弹层换成安装引导：先装（内置 apk，一键装并设为默认），
 * 装完才有配对码可看，所以顺序上必须挡在输码之前。
 */
@Composable
fun ImePairSheet(
    ip: String,
    error: String?,
    busy: Boolean,
    onPair: (String) -> Unit,
    onDismiss: () -> Unit,
    imeMissing: Boolean = false,
    installing: Boolean = false,
    stageText: String = "",
    installError: String? = null,
    onInstallIme: () -> Unit = {},
) {
    AppSheet(onDismiss = { if (!installing) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 2.dp, bottom = 14.dp),
        ) {
            if (imeMissing) {
                ImeInstallPrompt(
                    ip = ip,
                    installing = installing,
                    stageText = stageText,
                    installError = installError,
                    onInstall = onInstallIme,
                    onDismiss = onDismiss,
                )
                return@Column
            }

            Text(
                text = "输入配对码",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "电视面板上显示的 6 位数字（$ip，只需配一次）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            CodeBoxes(busy = busy, onComplete = onPair)

            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Text(
                    text = "取消",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(vertical = 4.dp, horizontal = 20.dp),
                )
            }
        }
    }
}

@Composable
private fun ImeInstallPrompt(
    ip: String,
    installing: Boolean,
    stageText: String,
    installError: String?,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    Text(
        text = "电视上还没装喵喵输入法",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = "手机打字要上屏，得靠电视里的「喵喵输入法」。装好并设为默认后，电视面板上才会显示配对码。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    Button(
        onClick = onInstall,
        enabled = !installing,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(
            text = if (installing) "正在安装…" else "安装到电视（$ip）",
            style = MaterialTheme.typography.titleSmall,
        )
    }
    if (installing) {
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Text(
            text = stageText.ifBlank { "安装中…" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (installError != null) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = installError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Spacer(Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text(
            text = "取消",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clickable(enabled = !installing) { onDismiss() }
                .padding(vertical = 4.dp, horizontal = 20.dp),
        )
    }
}

@Composable
private fun CodeBoxes(busy: Boolean, onComplete: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }

    Box {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(6) { i ->
                val ch = code.getOrNull(i)
                val active = i == code.length
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant
                                .copy(alpha = if (ch != null) 1f else 0.45f),
                            shape = RoundedCornerShape(10.dp),
                        )
                        .border(
                            width = if (active) 1.5.dp else 0.dp,
                            color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable(enabled = !busy) { focus.requestFocus() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = ch?.toString() ?: "",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        // 透明的真输入框铺在格子上面，负责接系统键盘
        BasicTextField(
            value = code,
            onValueChange = { raw ->
                if (busy) return@BasicTextField
                val digits = raw.filter { it.isDigit() }.take(6)
                code = digits
                if (digits.length == 6) onComplete(digits)
            },
            singleLine = true,
            textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .focusRequester(focus),
        )
    }
}
