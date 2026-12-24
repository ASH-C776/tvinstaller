package com.tvinstaller.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 面板底色令牌（S1：只定义，不替换调用点）。
 *
 * 现在 `TvInputBar` 直接写 `Color(0xFF2E333C)` / `Color(0xFFFFFFFF)`，
 * 值和 `DarkSurfacePanel` / `LightSurfacePanel` 一样，但绕过了主题：
 * 改主题时那块不会跟着变，也不在 ColorScheme 里（M3 的 surfaceContainer 在本项目没启用）。
 *
 * 接入点（S2 才做）：`ui/remote/TvInputBar.kt` 的 `Surface(color = …)`。
 */
@Composable
fun panelSurface(): Color =
    if (LocalIsDarkTheme.current) DarkSurfacePanel else LightSurfacePanel
