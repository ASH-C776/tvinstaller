package com.tvinstaller.ui.remote

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tvinstaller.ui.components.AppSheet
import kotlinx.coroutines.delay

/**
 * 配对弹层：只要 6 位码。
 *
 * 地址不需要用户填——用的就是当前连着的那台电视（ADB 同一 IP），
 * 所以这里只把电视面板上显示的 6 位码敲进来，一次配对以后自动记令牌。
 * 高度刻意压住：标题一行 + 一排格子，键盘弹起时也不会被挡。
 *
 * 电视上没装卡喵输入法时，这个弹层换成安装引导：先装（内置 apk，一键装并设为默认），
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
    /** 第几次提交码：每提交一次自增，用来把输入格子清空，让用户能重新输 */
    attempt: Int = 0,
    /** 上一次输的码被电视拒了 */
    codeRejected: Boolean = false,
    /** 让电视把配对码重新亮出来（电视面板上的码 2 分钟就收回去） */
    onShowCode: () -> Unit = {},
    /** 丢掉本机配对记录，从头配一次 */
    onRepair: () -> Unit = {},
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

            CodeBoxes(busy = busy, attempt = attempt, onComplete = onPair)

            if (codeRejected) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "配对码不对 · 看电视上最新的 6 位码",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (error != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(6.dp))
            // 电视面板上的码只亮 2 分钟，灭了以后手机这边不会再触发它——
            // 这两个入口就是给「看不到码」「状态对不上」的那两分钟用的
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
            ) {
                Text(
                    text = "让电视再亮一次",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(enabled = !busy) { onShowCode() }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                )
                Text(
                    text = "重新配对",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable(enabled = !busy) { onRepair() }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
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
        text = "电视上还没装卡喵输入法",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = "手机打字要上屏，得靠电视里的「卡喵输入法」。装好并设为默认后，电视面板上才会显示配对码。",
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
private fun CodeBoxes(busy: Boolean, attempt: Int = 0, onComplete: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val density = LocalDensity.current

    // 软键盘到底有没有真的被顶起来：个别 ROM/第三方输入法会静默吞掉 show()，
    // 那就退到备用的可见输入框，保证用户一定能把 6 位输完
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    var imeSeen by remember { mutableStateOf(false) }
    var fallback by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) { if (imeVisible) imeSeen = true }

    // 只 show、不在输入过程中 hide：收起键盘只发生在用户「取消」或整层关闭时
    fun showIme() {
        keyboard?.show()
        val window = view.context.findActivity()?.window ?: return
        WindowInsetsControllerCompat(window, view).show(WindowInsetsCompat.Type.ime())
    }

    LaunchedEffect(Unit) {
        focus.requestFocus()
        showIme()
        delay(1200)
        if (!imeSeen) fallback = true
    }

    // 每提交一次码就把格子清空、重新要回焦点；一次配对等回来（busy 结束）也把键盘顶回来，
    // 全程不重建输入层，避免焦点被系统重置后输入法自己收起来
    LaunchedEffect(attempt, busy) {
        if (attempt > 0) code = ""
        if (!busy) {
            focus.requestFocus()
            showIme()
        }
    }

    LaunchedEffect(fallback) {
        if (fallback) {
            focus.requestFocus()
            showIme()
        }
    }

    // 唯一的输入入口：不论上面挂的是透明框还是备用可见框，都走这一个校验
    val accept: (String) -> Unit = { raw ->
        if (!busy) {
            val digits = raw.filter { it.isDigit() }.take(6)
            if (digits != code) {
                code = digits
                if (digits.length == 6) onComplete(digits)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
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
                            .clickable(enabled = !busy) {
                                focus.requestFocus()
                                showIme()
                            },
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
            // 常规路径：一个真输入框整条盖住 6 格，点哪里都是同一个焦点，换位不再抢焦点
            if (!fallback) {
                BasicTextField(
                    value = code,
                    onValueChange = accept,
                    singleLine = true,
                    textStyle = TextStyle(color = Color.Transparent, fontSize = 16.sp),
                    cursorBrush = SolidColor(Color.Transparent),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .focusRequester(focus),
                )
            }
        }
        // 备用路径：键盘被 ROM 吞掉时，给一个看得见、点得到的原生数字输入框
        if (fallback) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = code,
                onValueChange = accept,
                singleLine = true,
                label = { Text("在这里输 6 位数字") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
        }
    }
}

/** 从 Compose 的 Context 里捞出 Activity：拿 window 才能直接操作输入法窗口 */
private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
