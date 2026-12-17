package com.tvinstaller.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * 顶部连接状态条：绿=已连接 / 橙=连接中·等待授权·自动重连 / 红=连接失败 / 灰=未连接。
 *
 * 反馈规则（及时性）：
 * - 连接中/等待授权：左侧圆点做呼吸动画，明确「正在动」而不是卡住；
 * - 断线自动重连：文案带「第 n 次」，让用户看到确实在重试；
 * - 传了 onPick：整条可点，点开「选择电视」列表（主页切设备就靠它）；
 * - 没传 onPick 且未连接：整条可点，一键立即重连（清空退避）。
 */
@Composable
fun ConnectionStatusBar(
    state: AdbState,
    ip: String?,
    modifier: Modifier = Modifier,
    retryCount: Int = 0,
    onRetry: (() -> Unit)? = null,
    /** 当前电视的备注名；空则显示 IP */
    label: String? = null,
    /** 点整条切设备；为 null 时退回「整条点一下重连」 */
    onPick: (() -> Unit)? = null,
) {
    val dark = LocalIsDarkTheme.current
    val green = if (dark) DarkStatusGreen else LightStatusGreen
    val orange = if (dark) DarkStatusOrange else LightStatusOrange
    val red = if (dark) DarkStatusRed else LightStatusRed
    val gray = if (dark) DarkStatusGray else LightStatusGray

    val target = label?.takeIf { it.isNotBlank() } ?: ip ?: "电视"
    val retrying = retryCount > 0

    val bg: Color
    val text: String
    val animated: Boolean
    when (state) {
        AdbState.Connected -> {
            bg = green
            text = "已连接 $target"
            animated = false
        }
        AdbState.Connecting -> {
            bg = orange
            text = if (retrying) "正在重连 $target…" else "连接中 $target…"
            animated = true
        }
        AdbState.AwaitingAuth -> {
            bg = orange
            text = "等待授权：请在电视上点「允许」"
            animated = true
        }
        AdbState.Failed -> {
            bg = red
            text = if (retrying) "未连接 · 自动重连中" else "连接失败 $target"
            animated = retrying
        }
        AdbState.NotConfigured, AdbState.Disconnected -> {
            bg = gray
            text = if (retrying) "未连接 · 自动重连中" else "未连接"
            animated = retrying
        }
    }

    // 右侧槽位：重连中显示次数（信息），其余未连接态显示「重试」（动作）
    val trailing: String? = when {
        state == AdbState.Connected -> null
        retrying -> "第${retryCount}次"
        else -> "重试"
    }

    // 正在连接时圆点呼吸，明示「在动」而非卡死
    val dotAlpha = if (animated) {
        val transition = rememberInfiniteTransition(label = "dot")
        val a by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dotAlpha",
        )
        a
    } else {
        1f
    }

    val canRetry = onRetry != null && state != AdbState.Connected
    // 整条点击的语义：能切设备就切设备，不能切才退回重试
    val rowClick: (() -> Unit)? = when {
        onPick != null -> onPick
        canRetry -> ({ onRetry?.invoke() })
        else -> null
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(color = bg, shape = RoundedCornerShape(8.dp))
            .then(if (rowClick != null) Modifier.clickable { rowClick.invoke() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .alpha(dotAlpha)
                .background(MaterialTheme.colorScheme.onPrimary, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onPick != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = "切换",
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        if (trailing != null && (canRetry || onPick != null)) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailing,
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                // 「重试」这段自己可点：整条已经被切设备占用了，重连不能没有入口
                modifier = if (canRetry) {
                    Modifier.clickable { onRetry?.invoke() }
                } else {
                    Modifier
                },
            )
        }
    }
}
