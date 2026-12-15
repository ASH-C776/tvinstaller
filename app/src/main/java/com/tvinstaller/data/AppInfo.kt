package com.tvinstaller.data

/** 电视上的一个已安装应用 */
data class AppInfo(
    val packageName: String,
    val label: String,
    val versionName: String? = null,
    val isSystemApp: Boolean = false,
) {
    /** 显示名称：有 label 用 label，否则包名 */
    val displayName: String
        get() = label.ifBlank { packageName }

    /** 徽章显示字符：跳过第一个点之前的前缀（com. 等），取其后首字符大写（com.github.tvbox.osc.tk → G）；无点取自身首字符 */
    val badgeChar: String
        get() = displayName.substringAfter('.').take(1).uppercase()

    /** 徽章排序键：与徽章同规则取首字符小写（无点/空时兜底 z，排末尾） */
    val badgeSortKey: Char
        get() = displayName.substringAfter('.').firstOrNull()?.lowercaseChar() ?: 'z'
}
