package com.tvinstaller.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 状态四色 + 压在上面的文字色。
 *
 * 之前 ConnectionStatusBar / TvInputBar / SettingsScreen 各写了一遍
 * `val green = if (dark) DarkStatusGreen else LightStatusGreen`，
 * 三份取值一改就得改三处，这里收成一处。
 */
data class StatusPalette(
    val green: Color,
    val orange: Color,
    val red: Color,
    val gray: Color,
    /** 状态色上的文字：白字在浅色状态底上只有 2.3:1，统一改深字 */
    val ink: Color,
)

@Composable
fun statusPalette(): StatusPalette {
    val dark = LocalIsDarkTheme.current
    return StatusPalette(
        green = if (dark) DarkStatusGreen else LightStatusGreen,
        orange = if (dark) DarkStatusOrange else LightStatusOrange,
        red = if (dark) DarkStatusRed else LightStatusRed,
        gray = if (dark) DarkStatusGray else LightStatusGray,
        ink = StatusInk,
    )
}
