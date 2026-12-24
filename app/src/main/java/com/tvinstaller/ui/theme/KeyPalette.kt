package com.tvinstaller.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 遥控键色板（S1：只定义，不替换调用点）。
 *
 * 为什么单独一个色板而不塞进 `ColorScheme`：M3 的 ColorScheme 是「语义角色」
 * （primary / secondary / surface…），遥控键的紫/青/砖/蓝是**同一角色的四个实例**，
 * 塞进去会占用 secondary/tertiary 这些还有别的用途的槽位。
 * 沿用 `statusPalette()` 已经验证过的做法：按主题返回一份数据类。
 *
 * 消费方式（S4/S5 才接入，现在先不动）：
 * ```
 * val keys = keyPalette()
 * Surface(color = if (dark) keys.brick else keys.brick, …)
 * ```
 */
data class KeyPalette(
    /** 音量键 */
    val purple: Color,
    /** 截屏键 */
    val teal: Color,
    /** 关机键 */
    val brick: Color,
    /** 备用（当前无键使用，保留同族第四个实例） */
    val blue: Color,
    /** 键面文字/图标：两种主题都是白，单独留角色名，避免再写 Color.White */
    val onKey: Color,
    /** 键面 1.5dp 描边 */
    val border: Color,
)

@Composable
fun keyPalette(): KeyPalette {
    val dark = LocalIsDarkTheme.current
    return KeyPalette(
        purple = if (dark) DarkKeyPurple else LightKeyPurple,
        teal = if (dark) DarkKeyTeal else LightKeyTeal,
        brick = if (dark) DarkKeyBrick else LightKeyBrick,
        blue = if (dark) DarkKeyBlue else LightKeyBlue,
        onKey = if (dark) DarkOnKey else LightOnKey,
        border = (if (dark) DarkKeyBorder else LightKeyBorder).copy(alpha = Alpha.KeyBorder),
    )
}
