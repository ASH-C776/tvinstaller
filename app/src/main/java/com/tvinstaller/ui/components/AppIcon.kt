package com.tvinstaller.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tvinstaller.data.AppInfo
import com.tvinstaller.ui.theme.LocalIsDarkTheme
import kotlin.math.abs

/** 按包名稳定取色的柔和色板（浅色主题） */
private val LIGHT_PALETTE = listOf(
    Color(0xFF4A90D9), // 青蓝
    Color(0xFF8A6FB8), // 紫
    Color(0xFF4CAF8F), // 绿
    Color(0xFFE09654), // 橙
    Color(0xFFC97B6E), // 砖红
    Color(0xFF5E7FA8), // 蓝灰
)

/** 深色主题对应色板（略提亮，保证对比度） */
private val DARK_PALETTE = listOf(
    Color(0xFF5FA4E8),
    Color(0xFF9C82C9),
    Color(0xFF5FBF9E),
    Color(0xFFEDA670),
    Color(0xFFD99284),
    Color(0xFF7293BD),
)

/**
 * 取徽章首字符：有 label 取 label 首字符；否则取包名最后一个点之后的片段首字符
 * （如 com.github.tvbox.osc.tk → T），比取包名首字符更有代表性。
 */
private fun initialOf(app: AppInfo): String {
    val name = app.displayName
    val segment = name.substringAfterLast('.', name)
    return segment.take(1).uppercase()
}

/**
 * 应用图标徽章：按包名稳定取色的圆角块 + 代表性首字符（系统/第三方统一彩色）。
 * 电视系统不通过 ADB 暴露应用真实图标，用首字符徽章作为统一占位。
 */
@Composable
fun AppIcon(app: AppInfo, size: Dp = 44.dp) {
    val dark = LocalIsDarkTheme.current
    val palette = if (dark) DARK_PALETTE else LIGHT_PALETTE
    val color = palette[abs(app.packageName.hashCode()) % palette.size]
    Box(
        modifier = Modifier
            .size(size)
            .background(color = color, shape = RoundedCornerShape(size * 0.24f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialOf(app),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
    }
}
