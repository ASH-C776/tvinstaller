package com.tvinstaller.ime

/**
 * 电视端输入法「装没装 / 是不是默认」的查询结果。
 * 单独抽出来，是为了把「状态判断」和「界面」解耦：遥控页只拿它算「跨屏输入」
 * 绿/淡红与三步弹层里的前两步，不再和 socket 原始状态混在一起。
 */
sealed interface ImePresence {
    /** 没装（或者装了但被禁用，视为没装） */
    data object Missing : ImePresence

    /**
     * 装了。
     * @param isDefault 它是不是电视当前的默认输入法
     * @param currentLabel 电视当前默认输入法的友好名（只在 isDefault=false 时用得上）
     */
    data class Installed(val isDefault: Boolean, val currentLabel: String = "") : ImePresence
}
