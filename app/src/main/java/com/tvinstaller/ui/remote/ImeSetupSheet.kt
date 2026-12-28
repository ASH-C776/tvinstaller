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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import com.tvinstaller.ui.theme.statusPalette
import kotlinx.coroutines.delay

/**
 * 跨屏输入的三步初始化弹层。
 *
 * 只有三行步骤 + 一个「一键配置」按钮，别的一句说明都不写：
 * 1. 安装卡喵输入法；2. 设为默认输入法；3. 输入法配对。
 * 已达成的步骤用主题绿色，未达成的用淡红（都是现有状态色，没有新色值）。
 * 三项全满足时按钮置灰，不会再让人点。
 *
 * 配对这一步只能由人看码：未达成且前两步都好了，才在下面露出 6 格输码框，
 * 输满 6 位自动提交。
 */
@Composable
fun ImeSetupSheet(
    installed: Boolean,
    isDefault: Boolean,
    paired: Boolean,
    /** 一键配置正在跑（装/切/连），按钮转圈并禁用 */
    busy: Boolean,
    /** 6 位码已提交，等电视回话 */
    pairBusy: Boolean,
    pairError: String?,
    codeRejected: Boolean,
    /** 第几次提交码：每次自增会清空格子 */
    attempt: Int,
    onConfigure: () -> Unit,
    onPair: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val allDone = installed && isDefault && paired
    // 前两步好了才值得让用户看码：没装/没设默认时电视面板根本不亮码
    val canPair = installed && isDefault

    AppSheet(onDismiss = { if (!busy) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 2.dp, bottom = 14.dp),
        ) {
            StepRow(text = "安装卡喵输入法", done = installed)
            Spacer(Modifier.height(12.dp))
            StepRow(text = "设为默认输入法", done = isDefault)
            Spacer(Modifier.height(12.dp))
            StepRow(text = "输入法配对", done = paired)

            if (!paired && canPair) {
                Spacer(Modifier.height(14.dp))
                CodeBoxes(busy = pairBusy, attempt = attempt, onComplete = onPair)
            }

            if (codeRejected || pairError != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (codeRejected) "配对码不对" else pairError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onConfigure,
                enabled = !allDone && !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (busy) "正在配置…" else "一键配置",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

/** 一行步骤：左边状态圆点（达成=绿+勾，未达成=淡红），右边步骤名 */
@Composable
private fun StepRow(text: String, done: Boolean) {
    val palette = statusPalette()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .background(if (done) palette.green else palette.red, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = palette.ink,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * 6 位配对码格子（从原配对弹层搬过来的，逻辑未改）：
 * 透明输入框盖住 6 格，输满自动提交；ROM 吞掉键盘时退到可见输入框。
 */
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

    // 只 show、不在输入过程中 hide：收起键盘只发生在用户关闭整层时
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
                label = { Text("6 位数字") },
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
