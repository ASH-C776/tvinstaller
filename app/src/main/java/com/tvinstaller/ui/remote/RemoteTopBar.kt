package com.tvinstaller.ui.remote

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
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
        Spacer(Modifier.height(8.dp))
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

/** 顶栏右上角的圆形感叹号入口 */
@Composable
private fun HelpIcon(onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .size(34.dp)               // 触控热区，视觉主体只有 20dp
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            // 与底栏图标同一套线条语言：8% 圆头描边、无填充
            val sw = size.width * 0.08f
            val ring = size.minDimension / 2f - sw / 2f
            drawCircle(
                color = tint,
                radius = ring,
                center = center,
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
            val cx = center.x
            drawLine(
                color = tint,
                start = Offset(cx, size.height * 0.30f),
                end = Offset(cx, size.height * 0.54f),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = tint,
                radius = sw * 0.62f,
                center = Offset(cx, size.height * 0.70f),
            )
        }
    }
}
