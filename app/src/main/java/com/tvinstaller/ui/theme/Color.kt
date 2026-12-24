package com.tvinstaller.ui.theme

import androidx.compose.ui.graphics.Color

// ============ 浅色 · 莫兰迪柔彩（A） ============
val LightBackground = Color(0xFFF6F4F0)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfacePanel = Color(0xFFFDFCFA)
val LightPrimary = Color(0xFF5A7699)   // 原 #7B96B8 配白字只有 3.0:1，压深到 4.6:1
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFEDF1F6)
val LightSecondary = Color(0xFFC08A6E)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightTertiary = Color(0xFF9C8FBE)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTextPrimary = Color(0xFF3F3A36)
val LightTextSecondary = Color(0xFF6E6859)   // 原 #8A8378 在 #F6F4F0 上只有 3.4:1
val LightSurfaceVariant = Color(0xFFEDE8E0)
val LightOnSurfaceVariant = Color(0xFF6B6559)
val LightError = Color(0xFFC47B76)
val LightKeyPurple = Color(0xFF9C8FBE)
val LightKeyTeal = Color(0xFF7FA89D)
val LightKeyBrick = Color(0xFFC0847E)
val LightKeyBlue = Color(0xFF5E7FA8)
val LightStatusGreen = Color(0xFF86B39A)
val LightStatusOrange = Color(0xFFD3A05F)
val LightStatusRed = Color(0xFFC47B76)
val LightStatusGray = Color(0xFFA8A29B)
val LightChipBg = Color(0xFFEDE8E0)
val LightChipText = Color(0xFF6B6559)

// ============ 深色 · 墨玉深彩（C） ============
val DarkBackground = Color(0xFF20242B)
val DarkSurface = Color(0xFF2A2F38)
val DarkSurfacePanel = Color(0xFF2E333C)
val DarkPrimary = Color(0xFF7E9CC4)
val DarkOnPrimary = Color(0xFFFFFFFF)
val DarkPrimaryContainer = Color(0xFF2A3444)
val DarkSecondary = Color(0xFFC7A37C)
val DarkOnSecondary = Color(0xFF20242B)
val DarkTertiary = Color(0xFF9C8FBE)
val DarkOnTertiary = Color(0xFFFFFFFF)
val DarkTextPrimary = Color(0xFFE9E7E2)
val DarkTextSecondary = Color(0xFF9AA0A8)
val DarkSurfaceVariant = Color(0xFF363B44)
val DarkOnSurfaceVariant = Color(0xFFC3C8CF)
val DarkError = Color(0xFFB87B7B)
val DarkKeyPurple = Color(0xFF9C8FBE)
val DarkKeyTeal = Color(0xFF6FA8A0)
val DarkKeyBrick = Color(0xFFAE7D7B)
val DarkKeyBlue = Color(0xFF7293BD)
val DarkStatusGreen = Color(0xFF7FAE93)
val DarkStatusOrange = Color(0xFFC99A63)
val DarkStatusRed = Color(0xFFB87B7B)
val DarkStatusGray = Color(0xFF7A7F87)
val DarkChipBg = Color(0xFF363B44)
val DarkChipText = Color(0xFFC3C8CF)

// ============ 状态色上的文字 ============
// 状态条底色是莫兰迪浅绿/橙/红/灰，白字对比度只有 2.3–3.2:1。
// 这些底色本身就是浅色调，压深字才是正确用法（白字只在深色按键上继续用）。
val StatusInk = Color(0xFF23272C)

// ============ 遥控键上的文字 / 描边 ============
// 键面（紫/青/砖/蓝）两套主题都偏深，白字在两种主题下都过 4.5:1，所以两套取同一个值；
// 单独命名是为了以后键面色调整时只改这里，不必再回头搜 29 处 Color.White。
val LightOnKey = Color(0xFFFFFFFF)
val DarkOnKey = Color(0xFFFFFFFF)
val LightKeyBorder = Color(0xFFFFFFFF)
val DarkKeyBorder = Color(0xFFFFFFFF)

