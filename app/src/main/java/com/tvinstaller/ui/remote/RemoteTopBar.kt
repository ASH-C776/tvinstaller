package com.tvinstaller.ui.remote

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tvinstaller.R
import com.tvinstaller.adb.AdbState
import com.tvinstaller.ui.components.ConnectionStatusBar

/**
 * 遥控页顶栏：标题 + 帮助按钮一行，连接状态条独占下一行。
 *
 * 从 `RemoteScreen` 里整块搬出来的（体检报告 P9）。这里只画、只回调，
 * 不持有任何状态：两处坐标（顶栏顶部、状态条底部）通过回调交回给页面，
 * 因为输入条的定位要拿这两个值算，属于页面布局的事。
 */
@Composable
internal fun RemoteTopBar(
    adbState: AdbState,
    adbIp: String?,
    retryCount: Int,
    currentLabel: String?,
    onRetry: () -> Unit,
    onPickClick: () -> Unit,
    onHelp: () -> Unit,
    onTopMeasured: (Float) -> Unit,
    onStatusBottomMeasured: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { onTopMeasured(it.positionInWindow().y) }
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
            HelpIcon(onClick = onHelp)
        }
        // 标题行 → 状态条：8dp 太贴顶，放到 14dp。
        // 状态条同时从 40dp 收薄到 34dp（ConnectionStatusBar 竖向内边距 7dp），
        // 一加一减正好抵平：顶栏总高仍是 2 + 34 + 14 + 34 = 84dp，
        // 于是下方的四区线距（edgeGap）和输入条的居中位置都不用重新算，遥控区一行不动。
        Spacer(Modifier.height(14.dp))
        ConnectionStatusBar(
            state = adbState,
            ip = adbIp,
            retryCount = retryCount,
            onRetry = onRetry,
            label = currentLabel,
            onPick = onPickClick,
            modifier = Modifier.onGloballyPositioned {
                onStatusBottomMeasured(it.positionInWindow().y + it.size.height)
            },
        )
    }
}

/** 顶栏右上角的圆形问号入口（Material outlined `action/help_outline`，24dp 栅格） */
@Composable
private fun HelpIcon(onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .size(34.dp)               // 触控热区，视觉主体仍是 20dp 圆环
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 24dp 栅格里圆环外径占 20/24，显示 24dp 时视觉外径正好 20dp，与改前手绘同尺寸；
        // 线宽 2/24 ≈ 8.3%，也接上原来 8% 的线条语言。
        Icon(
            painter = painterResource(R.drawable.ic_help_question),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}
