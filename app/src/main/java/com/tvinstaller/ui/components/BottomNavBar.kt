package com.tvinstaller.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 底部悬浮导航的四项：两项弹窗（安装/输入）、两项全屏页（应用/设置） */
enum class NavItem(val label: String) {
    INSTALL("安装"),
    INPUT("输入"),
    APPS("应用"),
    SETTINGS("设置"),
}

/** 悬浮导航条高度（遥控页据此留出底部安全距离） */
val BottomNavBarHeight = 68.dp

/**
 * 底部悬浮导航条：白色胶囊 + 投影，四枚图标等分。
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
            horizontalArrangement = Arrangement.spacedBy(0.dp),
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
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                when (item) {
                    NavItem.INSTALL -> InstallNavIcon(tint = tint, modifier = Modifier.size(24.dp))
                    NavItem.INPUT -> KeyboardNavIcon(tint = tint, modifier = Modifier.size(24.dp))
                    NavItem.APPS -> AppsNavIcon(tint = tint, modifier = Modifier.size(24.dp))
                    NavItem.SETTINGS -> SettingsNavIcon(tint = tint, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = item.label,
                fontSize = 10.sp,
                color = tint,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
