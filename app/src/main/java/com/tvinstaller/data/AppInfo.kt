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
}
