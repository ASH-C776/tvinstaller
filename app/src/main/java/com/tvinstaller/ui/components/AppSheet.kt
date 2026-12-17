package com.tvinstaller.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * 应用内底部弹层（不用 ModalBottomSheet）。
 *
 * 为什么自己写：`ModalBottomSheet` 跑在独立的 Dialog 窗口里，那层窗口的导航栏区域颜色不受本 App 控制，
 * 弹层颜色和手势条（小黑条）背后永远差一层色阶，看起来「断层」。这里改成同一窗口里的浮层：
 * 底色直接铺到屏幕最下沿，手势条浮在同一块底色上，视觉上是连着的。
 *
 * - 遮罩点击 / 返回键 / 顶部横条下拉超过 96dp 都可关闭；
 * - 内容自己加底部留白（本组件已让开系统导航条）；
 * - 关闭时先播完退出动画再回调 `onDismiss`，调用方按需移除即可。
 */
@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 1f = 完全收起（屏幕外），0f = 完全展开
    val progress = remember { Animatable(1f) }
    // 拖动位移用普通状态累积：原来在 onDrag 里 scope.launch{snapTo()} 是每帧起一个协程抢同一 Animatable
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(1f) }
    var closing by remember { mutableStateOf(false) }
    val closeThreshold = with(density) { 96.dp.toPx() }

    LaunchedEffect(Unit) {
        progress.animateTo(0f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
    }

    val dismiss: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                progress.animateTo(1f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }

    BackHandler { dismiss() }

    Box(modifier = Modifier.fillMaxSize()) {
        // 遮罩
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - progress.value }
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismiss,
                ),
        )
        // 弹层本体：贴底、铺满宽度、一路画到屏幕最下沿；系统键盘弹起时整体上移，别把内容挡住
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                .graphicsLayer { translationY = progress.value * sheetHeightPx + dragOffset },
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 顶部横条：既是视觉抓手，也是下拉关闭的手势区
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffset > closeThreshold) {
                                        dismiss()
                                    } else {
                                        // 抬手后再用协程弹回去，拖动过程中完全不碰协程
                                        scope.launch {
                                            val start = dragOffset
                                            androidx.compose.animation.core.animate(
                                                initialValue = start,
                                                targetValue = 0f,
                                                animationSpec = spring(stiffness = 900f),
                                            ) { v, _ -> dragOffset = v }
                                        }
                                    }
                                },
                            ) { change, dragAmount ->
                                change.consume()
                                dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
                    )
                }
                // 内容区让开系统手势条，但底色仍铺到底
                Column(modifier = Modifier.navigationBarsPadding()) {
                    content()
                }
                Box(modifier = Modifier.size(1.dp))
            }
        }
    }
}
