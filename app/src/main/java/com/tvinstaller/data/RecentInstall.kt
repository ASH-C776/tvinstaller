package com.tvinstaller.data

/** 最近一次安装记录（最多保留 2 条，安装页展示） */
data class RecentInstall(
    val apkName: String,
    val packageName: String,
    val result: String,
    val timestamp: Long,
    val uri: String?,
)
