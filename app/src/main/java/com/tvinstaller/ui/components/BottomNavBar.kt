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
import com.tvinstaller.ui.theme.Alpha

/** 底部悬浮导航的两项：一项弹窗（安装）、一项全屏页（设置） */
enum class NavItem {
    INSTALL,
    SETTINGS,
}

/** 悬浮导航条高度（遥控页据此留出底部安全距离） */
val BottomNavBarHeight = 64.dp

/** 底栏图标尺寸：无文字标签，图标是该栏唯一的视觉载体，故放大到 28dp */
private val NavIconSize = 28.dp

/**
 * 底部悬浮导航条：白色胶囊 + 投影，四个图标等分整条、各自横纵居中。
 *
 * 四枚图标同一套规格：同样的 [NavIconSize]、同样的 [MaterialTheme.colorScheme.onSurfaceVariant]、
 * 同样形状的热区。中间的「运行中的应用」只是功能项之一 —— 不凸出胶囊、不带主色实心底、
 * 不加阴影，视觉权重与其它几项完全一致。
 */
@Composable
fun BottomNavBar(
    onSelect: (NavItem) -> Unit,
    onOpenRunningApps: () -> Unit,
    onOpenMirror: () -> Unit,
    modifier: Modifier = Modifier,
    mirrorEnabled: Boolean = true,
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
            NavBarItem(
                item = NavItem.INSTALL,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(NavItem.INSTALL) },
            )
            // 中间的运行中应用：与左右同一个容器、同一套 tint / 尺寸，只是换个矢量
            NavItemBox(modifier = Modifier.weight(1f), onClick = onOpenRunningApps) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_running),
                    contentDescription = "运行中的应用",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(NavIconSize),
                )
            }
            // 看画面：同样的壳，同样的 tint，只换矢量；
            // 设备不支持时（MirrorGate 判 false）按禁用态降透明度，点击只轻提示、不拉流
            NavItemBox(modifier = Modifier.weight(1f), onClick = onOpenMirror) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_mirror),
                    contentDescription = "电视画面",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                        .copy(alpha = if (mirrorEnabled) 1f else Alpha.Disabled),
                    modifier = Modifier.size(NavIconSize),
                )
            }
            NavBarItem(
                item = NavItem.SETTINGS,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(NavItem.SETTINGS) },
            )
        }
    }
}

@Composable
private fun NavBarItem(
    item: NavItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    NavItemBox(modifier = modifier, onClick = onClick) {
        val tint = MaterialTheme.colorScheme.onSurfaceVariant
        when (item) {
            NavItem.INSTALL -> InstallNavIcon(tint = tint, modifier = Modifier.size(NavIconSize))
            NavItem.SETTINGS -> SettingsNavIcon(tint = tint, modifier = Modifier.size(NavIconSize))
        }
    }
}

/** 底栏每一项共用的热区：整块等分区域可点、圆角裁形，图标横纵居中 —— 三项必须走同一个壳 */
@Composable
private fun NavItemBox(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(BottomNavBarHeight / 2))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
