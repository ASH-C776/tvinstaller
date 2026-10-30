package com.tvinstaller.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tvinstaller.adb.AdbState
import com.tvinstaller.ui.theme.DarkStatusGray
import com.tvinstaller.ui.theme.DarkStatusGreen
import com.tvinstaller.ui.theme.DarkStatusOrange
import com.tvinstaller.ui.theme.DarkStatusRed
import com.tvinstaller.ui.theme.LightStatusGray
import com.tvinstaller.ui.theme.LightStatusGreen
import com.tvinstaller.ui.theme.LightStatusOrange
import com.tvinstaller.ui.theme.LightStatusRed
import com.tvinstaller.ui.theme.LocalIsDarkTheme

/** 顶部连接状态条：绿=已连接 / 橙=连接中或等待授权 / 红=失败 / 灰=未连接 */
@Composable
fun ConnectionStatusBar(
    state: AdbState,
    ip: String?,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDarkTheme.current
    val (bg: Color, text: String) = when (state) {
        AdbState.Connected -> (if (dark) DarkStatusGreen else LightStatusGreen) to "已连接 $ip"
        AdbState.Connecting -> (if (dark) DarkStatusOrange else LightStatusOrange) to "连接中 $ip…"
        AdbState.AwaitingAuth ->
            (if (dark) DarkStatusOrange else LightStatusOrange) to "等待授权（请在电视上确认）"
        AdbState.Failed -> (if (dark) DarkStatusRed else LightStatusRed) to "连接失败 $ip"
        AdbState.NotConfigured, AdbState.Disconnected ->
            (if (dark) DarkStatusGray else LightStatusGray) to "未连接"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(color = bg, shape = RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "● $text",
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
