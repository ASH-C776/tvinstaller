package com.tvinstaller.ui.components

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.tvinstaller.R

/**
 * 底部悬浮导航两枚图标：改用 Material icons **outlined** 的矢量（24dp 栅格、2dp 描边基准）。
 *
 * 为什么换：原手绘版（托盘 + 环形 8 齿齿轮）线宽是「画布宽 × 8%」，缩到 28dp 后约 2.2dp，
 * 而同屏 Material 图标是固定 2dp；两套描边比例放一起，粗细和端点收口都不一样。
 * 现在直接用官方矢量，与 `Icons.*` 同族。
 *
 * 尺寸不由本文件决定：调用点传 `Modifier.size(NavIconSize)`（28dp），
 * `Icon` 只在没有指定尺寸时才回落到 24dp，所以底栏占位与点击区域保持原样。
 * `contentDescription = null`：原手绘版本没有语义，这里不新增（底栏是无文字图标按钮，
 * 语义化属于无障碍改造，不在本轮范围）。
 */
@Composable
fun InstallNavIcon(tint: Color, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_nav_install),
        contentDescription = null,
        tint = tint,
        modifier = modifier,
    )
}

/** 设置：Material outlined 齿轮（`action/settings`） */
@Composable
fun SettingsNavIcon(tint: Color, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_nav_settings),
        contentDescription = null,
        tint = tint,
        modifier = modifier,
    )
}
