package com.tvinstaller.ime

/**
 * 电视端输入法「装没装 / 是不是默认」的查询结果。
 * 单独抽出来，是为了把「状态判断」和「界面文案」解耦：
 * 界面上见到的是 [ImeStage]，不是 socket 的原始状态。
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
