package com.tvinstaller.ui.remote

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.tvinstaller.ime.ImeBarState

/**
 * 电视输入条：浮在「连接状态条」与「关机/截屏」之间的空隙里垂直居中。
 *
 * 从 `RemoteScreen` 里整块搬出来的（体检报告 P9）。这里只有一件事要算：
 * 两块之间的空隙在哪、输入条放进去够不够高，其余都不归它管。
 *
 * 三个入参都是**窗口坐标 px**（`: Float` 后缀就是要提醒这一点）：
 * - [gapTopPx]：连接状态条底边
 * - [gapBottomPx]：关机/截屏键顶边（还没测量到时是 0，此时退回贴在状态条下面）
 * - [contentTopPx]：内容区顶边，用来把绝对坐标换成 Box 内的相对偏移
 */
@Composable
internal fun RemoteImeBar(
    state: ImeBarState,
    text: String,
    onTextChange: (String) -> Unit,
    onTap: () -> Unit,
    focusSignal: Int,
    onSend: () -> Unit,
    gapTopPx: Float,
    gapBottomPx: Float,
    contentTopPx: Float,
    modifier: Modifier = Modifier,
    /** 配对层等浮层开着时置 true：输入条不再主动收起键盘 */
    imeHold: Boolean = false,
) {
    val density = LocalDensity.current
    val barHeightPx = with(density) { TvInputBarHeight.toPx() }
    val padPx = with(density) { 4.dp.toPx() }
    val gapCenter = if (gapTopPx > 0f && gapBottomPx > gapTopPx) {
        (gapTopPx + gapBottomPx) / 2f
    } else {
        0f
    }
    // 先按「空隙正中」放，再夹进空隙里；空隙不够高时至少保证不压住状态条
    val barTopPx = when {
        gapCenter > 0f ->
            (gapCenter - barHeightPx / 2f)
                .coerceAtLeast(gapTopPx + padPx)
                .coerceAtMost(
                    (gapBottomPx - barHeightPx - padPx).coerceAtLeast(gapTopPx + padPx)
                )
        else -> gapTopPx
    }
    if (barTopPx <= 0f) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp)
            .offset(y = with(density) { (barTopPx - contentTopPx).toDp() }),
    ) {
        TvInputBar(
            state = state,
            text = text,
            onTextChange = onTextChange,
            // 点一下的分派在页面的 onImeBarTap 里：不是默认就切回、没装就引导装、没框就提示
            onTap = onTap,
            focusSignal = focusSignal,
            onSend = onSend,
            imeHold = imeHold,
        )
    }
}
