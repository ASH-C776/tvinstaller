package com.tvinstaller.adb

import com.tvinstaller.util.Diag
import dadb.Dadb

/** 电视上正在运行的一个第三方应用 */
data class RunningApp(
    val packageName: String,
    /** 当前前台应用（`mResumedActivity`，缺失时用 `mFocusedWindow` 兜底） */
    val foreground: Boolean,
)

/**
 * 运行中应用查询与关闭。
 *
 * 只关心第三方应用（`pm list packages -3`）。「是否在跑」用 `ps -A` 的进程名判定，
 * 前台用 `dumpsys activity activities | grep mResumedActivity`，ROM 不给这行时
 * 退化到 `dumpsys window windows | grep mFocusedWindow`。
 *
 * 四条命令合成一次 shell 往返：`dumpsys` 的过滤在电视端执行（管道在设备侧），
 * 回来的文本只有几行，避免把整份 dumpsys 经 PTY 拖回手机。
 */
object RunningApps {

    /** 输出分段标记（三段：包列表 / 进程表 / 前台信息） */
    private const val MARK = "==TVI-RUNNING=="

    private const val CMD =
        "pm list packages -3; echo $MARK; ps -A; echo $MARK; " +
            "dumpsys activity activities | grep -E 'ResumedActivity'; " +
            "dumpsys window windows | grep mFocusedWindow; " +
            "dumpsys window | grep mCurrentFocus"

    /** 包名形如 `com.foo.bar`：用来从 dumpsys 行里抠出斜杠前的包名 */
    private val pkgLike = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+")

    /** force-stop 前校验，避免把奇怪字符拼进 shell */
    private val safePkg = Regex("[A-Za-z0-9_.]+")

    /** 查询运行中的第三方应用；连接异常返回 null（UI 侧当「查不到」处理） */
    suspend fun list(dadb: Dadb): List<RunningApp>? {
        val out = runCatching { dadb.shell(CMD).output }
            .onFailure { Diag.w("running.list", it) }
            .getOrNull()
            ?: return null
        val blocks = out.split(MARK)
        if (blocks.size < 2) return null

        val thirdParty = blocks[0].lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:") }
            .filter { it.isNotBlank() }
            .toSet()

        // ps -A：最后一列是进程名；`com.foo:remote` 这种先取冒号前的包名
        val running = HashSet<String>()
        blocks[1].lineSequence().forEach { line ->
            val name = line.trim().split(WHITESPACE).lastOrNull()?.substringBefore(':') ?: return@forEach
            if (name in thirdParty) running += name
        }

        val foreground = foregroundPackage(blocks.getOrElse(2) { "" })
        if (foreground != null && foreground in thirdParty) running += foreground

        return running
            .map { RunningApp(packageName = it, foreground = it == foreground) }
            .sortedWith(compareByDescending<RunningApp> { it.foreground }.thenBy { it.packageName })
    }

    /** 直接强制停止（产品定稿：不做二次确认） */
    suspend fun forceStop(dadb: Dadb, packageName: String): Boolean {
        if (!safePkg.matches(packageName)) return false
        val r = runCatching { dadb.shell("am force-stop $packageName") }
            .onFailure { Diag.w("running.stop pkg=$packageName", it) }
            .getOrNull()
            ?: return false
        val ok = r.exitCode == 0
        if (!ok) Diag.w("running.stop pkg=$packageName", "exit=${r.exitCode} ${r.allOutput.take(200)}")
        return ok
    }

    private fun foregroundPackage(dump: String): String? {
        val lines = dump.lineSequence().toList()
        // `mResumedActivity` / `topResumedActivity` / `ResumedActivity` 三种写法都含 "ResumedActivity"；
        // 去掉它以后退化到 mFocusedWindow，再退化到 mCurrentFocus（新系统 dumpsys window windows 可能是空的）
        for (key in listOf("ResumedActivity", "mFocusedWindow", "mCurrentFocus")) {
            val line = lines.firstOrNull { it.contains(key) } ?: continue
            pkgLike.find(line)?.value?.let { return it }
        }
        return null
    }

    private val WHITESPACE = Regex("\\s+")
}
