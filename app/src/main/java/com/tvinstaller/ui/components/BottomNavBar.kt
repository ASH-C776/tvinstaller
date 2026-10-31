package com.tvinstaller.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** 底部悬浮导航的三项：一项弹窗（安装）、两项全屏页（应用/设置） */
enum class NavItem {
    INSTALL,
    APPS,
    SETTINGS,
}

/** 悬浮导航条高度（遥控页据此留出底部安全距离） */
val BottomNavBarHeight = 64.dp

/** 底栏图标尺寸：无文字标签，图标是该栏唯一的视觉载体，故放大到 28dp */
private val NavIconSize = 28.dp

/**
 * 底部悬浮导航条：白色胶囊 + 投影，三枚图标等分、各自横纵居中。
 * 只出现在遥控主页上；应用/设置全屏页会盖住它。
 */
@Composable
fun BottomNavBar(
    onSelect: (NavItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(BottomNavBarHeight),
        shape = RoundedCornerShape(BottomNavBarHeight / 2),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem.entries.forEach { item ->
                NavBarItem(
                    item = item,
                    modifier = Modifier.weight(1f),
                    onClick = { onSelect(item) },
                )
            }
        }
    }
}

@Composable
private fun NavBarItem(
    item: NavItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    // 无文字：图标在整块可点区域内横纵双向居中
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(BottomNavBarHeight / 2))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when (item) {
            NavItem.INSTALL -> InstallNavIcon(tint = tint, modifier = Modifier.size(NavIconSize))
            NavItem.APPS -> AppsNavIcon(tint = tint, modifier = Modifier.size(NavIconSize))
            NavItem.SETTINGS -> SettingsNavIcon(tint = tint, modifier = Modifier.size(NavIconSize))
        }
    }
}
