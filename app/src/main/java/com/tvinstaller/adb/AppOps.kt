package com.tvinstaller.adb

import dadb.Dadb

/** 应用管理操作结果 */
sealed interface AppOpResult {
    data class Success(val message: String) : AppOpResult
    data class Failure(val message: String) : AppOpResult
}

/**
 * 通过 ADB 对应用执行管理操作：打开 / 卸载 / 禁用 / 清缓存。
 * 说明：禁用系统应用采用官方命令 `pm disable-user --user 0`（输出 `new state: disabled-user`），
 * 与原计划中的 `pm uninstall --user 0` 对系统应用效果等效但语义更清晰。
 */
object AppOps {

    /** 打开应用：先解析启动 Activity 再 am start；解析失败回退 monkey 启动。 */
    suspend fun open(dadb: Dadb, packageName: String): AppOpResult {
        val component = resolveLauncherActivity(dadb, packageName)
        val command = if (component != null) {
            "am start -n $component"
        } else {
            "monkey -p $packageName -c android.intent.category.LAUNCHER 1"
        }
        val out = exec(dadb, command)
        val text = out.output
        return when {
            out.exitCode != 0 || text.contains("Error:") || text.contains("exception") -> {
                AppOpResult.Failure(extractReason(text) ?: "打开失败：$packageName")
            }
            else -> AppOpResult.Success("已打开 $packageName")
        }
    }

    /** 卸载应用（仅第三方） */
    suspend fun uninstall(dadb: Dadb, packageName: String): AppOpResult {
        val out = exec(dadb, "pm uninstall $packageName")
        return if (out.output.contains("Success")) {
            AppOpResult.Success("已卸载 $packageName")
        } else {
            AppOpResult.Failure(extractReason(out.output) ?: "卸载失败：$packageName")
        }
    }

    /** 禁用应用（系统应用）：pm disable-user --user 0 */
    suspend fun disable(dadb: Dadb, packageName: String): AppOpResult {
        val out = exec(dadb, "pm disable-user --user 0 $packageName")
        val text = out.output
        return when {
            text.contains("new state: disabled") || text.contains("Success") -> {
                AppOpResult.Success("已禁用 $packageName")
            }
            text.contains("Cannot disable") -> {
                AppOpResult.Failure("该系统应用不允许禁用（系统限制）")
            }
            else -> AppOpResult.Failure(extractReason(text) ?: "禁用失败：$packageName")
        }
    }

    /** 清空应用缓存 */
    suspend fun clearCache(dadb: Dadb, packageName: String): AppOpResult {
        val out = exec(dadb, "pm clear $packageName")
        return if (out.output.contains("Success")) {
            AppOpResult.Success("已清除缓存")
        } else {
            AppOpResult.Failure(
                when {
                    out.output.contains("SecurityException") ||
                        out.output.contains("permission") -> "无权限清除缓存（系统限制）"
                    else -> extractReason(out.output) ?: "清缓存失败：$packageName"
                },
            )
        }
    }

    /** 解析包的主启动 Activity，返回形如 com.pkg/.MainActivity；失败返回 null。 */
    private suspend fun resolveLauncherActivity(dadb: Dadb, packageName: String): String? {
        val output = runCatching {
            dadb.shell("cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $packageName").allOutput
        }.getOrNull() ?: return null
        return Regex("([\\w.]+/[.\\w$]+)").find(output)?.groupValues?.get(1)
    }

    private data class ShellOut(val output: String, val exitCode: Int)

    private suspend fun exec(dadb: Dadb, command: String): ShellOut {
        return runCatching {
            val r = dadb.shell(command)
            ShellOut(r.allOutput.trim(), r.exitCode)
        }.getOrElse { ShellOut(it.message ?: "执行失败", -1) }
    }

    /** 从 pm/am 输出中提取失败原因：优先 [REASON]，其次 Error: xxx。 */
    private fun extractReason(output: String): String? {
        return Regex("\\[(.*?)\\]").find(output)?.groupValues?.get(1)
            ?: Regex("Error:?\\s*(.+)").find(output)?.groupValues?.get(1)?.trim()
            ?: output.take(120).ifBlank { null }
    }
}
