package com.tvinstaller.adb

import android.util.Log
import com.tvinstaller.data.AppInfo
import dadb.AdbException
import dadb.Dadb

/** 通过 ADB 查询电视上的应用列表 */
object AppRepository {

    private const val TAG = "TVI_APPS"

    /**
     * 拉取全部应用：第三方 + 系统，附带应用名与版本号。
     * 使用两条轻量命令区分系统/第三方，再用一次 dumpsys package 解析名称与版本。
     */
    suspend fun fetchAll(dadb: Dadb): List<AppInfo> {
        val thirdOut = dadb.shell("pm list packages -3").allOutput
        val sysOut = dadb.shell("pm list packages -s").allOutput
        val thirdParty = parsePackages(thirdOut)
        val system = parsePackages(sysOut)
        Log.d(TAG, "third.size=${thirdParty.size} system.size=${system.size} thirdRaw=${thirdOut.take(200)}")

        val meta = parseDumpsysMeta(dadb.shell("dumpsys package").allOutput)
        Log.d(TAG, "meta.size=${meta.size}")

        return (thirdParty + system).distinct().map { pkg ->
            val m = meta[pkg]
            AppInfo(
                packageName = pkg,
                label = m?.label.orEmpty(),
                versionName = m?.version,
                isSystemApp = pkg !in thirdParty,
            )
        // 按徽章首字符排序（与列表头像字母一致，大小写不敏感）
        }.sortedBy { it.badgeSortKey }
    }

    private fun parsePackages(output: String): Set<String> {
        val set = LinkedHashSet<String>()
        // 兼容两种输出：package:com.xxx 与 package:/path/to.apk=com.xxx
        Regex("package:([^\\s]+)").findAll(output).forEach {
            val pkg = it.groupValues[1].trim().substringAfterLast('=')
            if (pkg.isNotEmpty()) set.add(pkg)
        }
        return set
    }

    /** 解析 dumpsys package 输出：包名 -> (label, versionName) */
    private fun parseDumpsysMeta(output: String): Map<String, PackageMeta> {
        val map = HashMap<String, PackageMeta>()
        // 包块头：Package [com.xxx] (xxxx):
        val blockRegex = Regex("Package \\[([^\\]]+)\\] \\([^)]*\\):")
        val versionRegex = Regex("versionName=([^\\s]+)")
        val labelRegex = Regex("applicationInfo=ApplicationInfo\\{[^}]*?label=([^,}\\s]+)")
        var labelMatch: MatchResult? = null

        for (block in blockRegex.findAll(output)) {
            val start = block.range.last + 1
            val next = blockRegex.find(output, start)?.range?.first ?: output.length
            val body = output.substring(start, next)
            val version = versionRegex.find(body)?.groupValues?.get(1)
            labelMatch = labelRegex.find(body)
            var label = labelMatch?.groupValues?.get(1).orEmpty()
            // label 可能是资源引用（Res{...} / @0x...），此时退回包名
            if (label.startsWith("Res{") || label.startsWith("@") || label.startsWith("0x")) {
                label = ""
            }
            map[block.groupValues[1]] = PackageMeta(label, version)
        }
        return map
    }

    private data class PackageMeta(val label: String, val version: String?)
}
