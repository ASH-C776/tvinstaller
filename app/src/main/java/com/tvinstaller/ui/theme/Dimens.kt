package com.tvinstaller.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 尺寸与形状令牌（S1：只定义，不替换调用点）。
 *
 * 现在全项目有 47 种 dp 字面量、9 种圆角，同一屏里常出现 8/10/12/14 混用。
 * 这里先把「对外承诺的那几档」定下来，后续按屏把它们替换掉，替换时不再改数值语义。
 *
 * 命名用 Xs/Sm/Md/Lg/Xl 而不是 small/medium，是为了跟 Material 的 Shapes 命名不打架
 * （Shapes 里 small/medium/large 是组件形状角色，这里是间距刻度）。
 */
object Spacing {
    /** 4dp：图标与文字、符号与符号之间的最小贴靠 */
    val Xs = 4.dp

    /** 8dp：同一组元素内部 */
    val Sm = 8.dp

    /** 12dp：控件内部左右留白、并列控件之间 */
    val Md = 12.dp

    /** 16dp：卡片/行内容边距 */
    val Lg = 16.dp

    /** 24dp：区块之间 */
    val Xl = 24.dp

    /** 32dp：大分区之间 */
    val Xxl = 32.dp
}

/**
 * 圆角刻度。遥控键的 22dp 单独给名，因为它就是这个 App 的视觉签名，
 * 不该被归进通用档位里随手改成 16 或 24。
 */
object Corner {
    /** 2dp：细进度条 / 极细条 */
    val Hairline = 2.dp

    /** 8dp：状态条、小胶囊 */
    val Sm = 8.dp

    /** 12dp：输入条、按钮、菜单项 */
    val Md = 12.dp

    /** 16dp：卡片、列表行 */
    val Lg = 16.dp

    /** 22dp：遥控键（工具键 / 音量键 / OK 键同族） */
    val Key = 22.dp

    /** 28dp：底部弹层上沿 */
    val Sheet = 28.dp
}

/** 开关、标签这类「全圆」形状 */
object Radius {
    /** 胶囊：高度的一半，用于底栏、分段选择、小标签 */
    val Pill = 50
}

/**
 * M3 Shapes 角色映射。
 *
 * 注意：**暂未接进 `MaterialTheme(shapes = …)`**。一旦接进去，Button/Card/TextField
 * 的默认形状会立刻从胶囊变成 12dp，属于可见变化，不该混在「只建令牌」这一步里。
 * 接入时机放在 S6（组件收口），届时逐个组件确认。
 */
val AppShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Hairline),
    small = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Sm),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Md),
    large = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Lg),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Sheet),
)

/** 遥控键统一形状（键面、按下高亮层、方向位格子都用它） */
val KeyShape = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Key)

/** 键面描边宽度：现在五处各写 1.5dp，收口后取这里 */
val KeyBorderWidth: Dp = 1.5.dp

/**
 * 透明度令牌。
 *
 * - [Scrim]：全屏遮罩。现在 AppSheet 0.32 / DevicePicker 0.30 / 设置页菜单 0.28 三个值，
 *   统一取 0.30（M3 的 scrim 量级，且是三者中间值，视觉迁移最小）。
 * - [Disabled]：禁用态。M3 建议 38%，而现在遥控键用的 0.4、输入条回车键用的 0.35。
 * - [KeyBorder]：键面描边在白色上的不透明度。
 * - [SecondaryText]：次要文字/说明文字压在底色上的不透明度。
 */
object Alpha {
    const val Scrim = 0.30f
    const val Disabled = 0.38f
    const val KeyBorder = 0.45f
    const val SecondaryText = 0.75f
}

/** 统一遮罩色：`Color.Black.copy(alpha = Alpha.Scrim)` 的语义封装 */
fun scrimColor(): Color = Color.Black.copy(alpha = Alpha.Scrim)
