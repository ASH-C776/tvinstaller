package com.tvinstaller.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.tvinstaller.R

/** 底部悬浮导航的两项：一项弹窗（安装）、一项全屏页（设置） */
enum class NavItem {
    INSTALL,
    SETTINGS,
}

/** 悬浮导航条高度（遥控页据此留出底部安全距离） */
val BottomNavBarHeight = 64.dp

/** 底栏图标尺寸：无文字标签，图标是该栏唯一的视觉载体，故放大到 28dp */
private val NavIconSize = 28.dp

/** 居中功能按钮：52dp 圆钮，上移 8dp 让顶边略微凸出胶囊 —— 不新增第三个 Tab */
private val RunningFabSize = 52.dp
private val RunningFabLift = 8.dp

/** 圆钮里的图标：与左右两枚图标同尺寸（[NavIconSize]），保证整条底栏图标视觉一致 */
private val RunningFabIconSize = NavIconSize

/**
 * 底部悬浮导航条：白色胶囊 + 投影，两枚图标等分整条、各自横纵居中，
 * 正中间再叠一枚略微凸起的圆形功能钮（运行中的应用）。
 * 只出现在遥控主页上；设置全屏页会盖住它。
 *
 * 圆钮放在胶囊之外单独一层：胶囊 Surface 会裁剪子元素，放里面凸不出去。
 */
@Composable
fun BottomNavBar(
    onSelect: (NavItem) -> Unit,
    onOpenRunningApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(BottomNavBarHeight),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize(),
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
        // 居中功能钮：主色圆钮 + 投影，波纹由圆角裁形（Surface 自带）
        Surface(
            onClick = onOpenRunningApps,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = -RunningFabLift)
                .size(RunningFabSize),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 8.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_running),
                    contentDescription = "运行中的应用",
                    modifier = Modifier.size(RunningFabIconSize),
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
            NavItem.SETTINGS -> SettingsNavIcon(tint = tint, modifier = Modifier.size(NavIconSize))
        }
    }
}
