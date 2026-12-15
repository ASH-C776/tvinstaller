package com.tvinstaller.update.model

/**
 * 一次可下载的新版本信息。
 *
 * @param versionName 去掉 tag 前缀 v 后的版本名，如 "0.1.5"
 * @param versionCode 与 app/build.gradle.kts 同一公式算出的整数版本号
 * @param downloadUrl APK 直链（Gitee/GitHub 的 browser_download_url）
 * @param source 来源 "gitee" / "github"，仅用于日志与同版本优先级
 * @param releaseNotes Release 正文（更新说明），弹窗里简短展示
 */
data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val downloadUrl: String,
    val source: String,
    val releaseNotes: String = "",
)

/**
 * 解析 Release tag 为 versionCode，算法必须与 build.gradle.kts 的
 * `major*10000 + minor*100 + patch` 一字不差，否则会出现“提示降级/永远提示新版”。
 * 支持 "v0.1.4"、"0.1.4-beta"、"0.1.4+build.7"；非法或段数不对返回 null。
 */
fun parseVersionCode(raw: String): Int? {
    val trimmed = raw.trim().removePrefix("v").removePrefix("V")
    val core = trimmed.substringBefore('-').substringBefore('+')
    val parts = core.split('.')
    if (parts.isEmpty() || parts.size > 3) return null
    val nums = parts.map { it.toIntOrNull() ?: return null }
    if (nums.any { it < 0 || it > 9999 }) return null
    val major = nums[0]
    val minor = nums.getOrElse(1) { 0 }
    val patch = nums.getOrElse(2) { 0 }
    return major * 10000 + minor * 100 + patch
}

/**
 * 从多端候选里挑出“版本号最高且高于当前版本”的一个；版本号相同时优先 Gitee（国内下载快）。
 * 没有比当前更新的版本时返回 null。
 */
fun pickLatestUpdate(candidates: List<UpdateInfo>, currentCode: Int): UpdateInfo? {
    val fresh = candidates.filter { it.versionCode > currentCode }
    if (fresh.isEmpty()) return null
    return fresh.maxWith(
        compareBy<UpdateInfo> { it.versionCode }
            .thenBy { it.source == "gitee" }
    )
}
