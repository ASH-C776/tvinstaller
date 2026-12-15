package com.tvinstaller.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/**
 * 底部悬浮导航三枚线性图标（无文字标签）。
 * 统一规矩：28dp 画布、线宽 = 画布宽 8%（约 2.2dp）、端点圆头、三枚图标视觉重量一致，
 * 与遥控页 Material 图标同观感。
 */
private fun DrawScope.iconStroke(color: Color, ratio: Float = 0.08f): Stroke =
    Stroke(width = size.width * ratio, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** 安装：托盘 + 向下箭头（「装进电视」的隐喻） */
@Composable
fun InstallNavIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val s = iconStroke(tint)
        val tray = Path().apply {
            moveTo(w * 0.15f, h * 0.60f)
            lineTo(w * 0.15f, h * 0.86f)
            lineTo(w * 0.85f, h * 0.86f)
            lineTo(w * 0.85f, h * 0.60f)
        }
        drawPath(tray, tint, style = s)
        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.12f),
            end = Offset(w * 0.5f, h * 0.48f),
            strokeWidth = s.width,
            cap = StrokeCap.Round,
        )
        val head = Path().apply {
            moveTo(w * 0.30f, h * 0.32f)
            lineTo(w * 0.5f, h * 0.52f)
            lineTo(w * 0.70f, h * 0.32f)
        }
        drawPath(head, tint, style = s)
    }
}

/** 应用：2×2 方格（应用抽屉） */
@Composable
fun AppsNavIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val s = iconStroke(tint)
        val cw = w * 0.34f
        val ch = h * 0.34f
        val radius = CornerRadius(w * 0.07f, w * 0.07f)
        listOf(
            0.11f to 0.11f,
            0.55f to 0.11f,
            0.11f to 0.55f,
            0.55f to 0.55f,
        ).forEach { (fx, fy) ->
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * fx, h * fy),
                size = Size(cw, ch),
                cornerRadius = radius,
                style = s,
            )
        }
    }
}

/** 设置：齿轮（环 + 8 齿 + 中心孔） */
@Composable
fun SettingsNavIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val s = iconStroke(tint)
        val cx = w / 2f
        val cy = h / 2f
        val rRing = w * 0.29f
        val rOuter = w * 0.40f
        for (i in 0 until 8) {
            val a = Math.toRadians((i * 45).toDouble())
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            drawLine(
                color = tint,
                start = Offset(cx + dx * rRing * 0.8f, cy + dy * rRing * 0.8f),
                end = Offset(cx + dx * rOuter, cy + dy * rOuter),
                strokeWidth = s.width * 1.6f,
                cap = StrokeCap.Round,
            )
        }
        drawCircle(color = tint, radius = rRing, center = Offset(cx, cy), style = s)
        drawCircle(color = tint, radius = w * 0.09f, center = Offset(cx, cy), style = s)
    }
}
