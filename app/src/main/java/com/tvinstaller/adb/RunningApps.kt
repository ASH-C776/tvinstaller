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

    /**
     * 取桌面（HOME）应用包名。
     *
     * `cmd package` 是 Android 8+ 的写法，老 ROM 只有 `pm`；两条都试一次再合并，
     * 不靠 `||` 判失败 —— 有的 ROM 第一条返回空但退出码为 0。
     */
    private const val CMD_HOME =
        "cmd package resolve-activity --brief -a android.intent.action.MAIN " +
            "-c android.intent.category.HOME 2>/dev/null; " +
            "pm resolve-activity --brief -a android.intent.action.MAIN " +
            "-c android.intent.category.HOME 2>/dev/null"

    /** 全量包列表（含系统包），只用于判定收藏项是否还在电视上 */
    private const val CMD_INSTALLED = "pm list packages"

    /** 包名形如 `com.foo.bar`：用来从 dumpsys 行里抠出斜杠前的包名 */    private val pkgLike = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+")

    /** force-stop 前校验，避免把奇怪字符拼进 shell */
    private val safePkg = Regex("[A-Za-z0-9_.]+")

    /**
     * 桌面（HOME）应用包名集合，连接建立后抓一次即可缓存复用。
     *
     * 桌面包要排除在列表之外，`am force-stop` 也必须绕开它 —— 把桌面停了，
     * 电视会黑屏且回不到主页，用户只能重启。取不到返回 null，调用方按「未知」处理。
     */
    suspend fun homePackages(dadb: Dadb): Set<String>? {
        val out = runCatching { dadb.shell(CMD_HOME).output }
            .onFailure { Diag.w("running.home", it) }
            .getOrNull()
            ?: return null
        val pkgs = out.lineSequence()
            .map { it.trim() }
            // `--brief` 的成效行形如 `com.foo.bar/.MainActivity`；不是这形状的行直接丢掉
            .filter { it.contains('/') }
            .mapNotNull { line -> pkgLike.find(line)?.value }
            .filter { it.isNotBlank() }
            .toSet()
        return pkgs.ifEmpty { null }
    }

    /**
     * 查询运行中的第三方应用。
     *
     * [excluded] 里的包名不出现在结果中（桌面、以及调用方想额外滤掉的包）。
     * 连接异常返回 null（UI 侧当「查不到」处理，保留上一次的缓存）。
     */
    suspend fun list(dadb: Dadb, excluded: Set<String> = emptySet()): List<RunningApp>? {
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
            .asSequence()
            .filterNot { it in excluded }
            .map { RunningApp(packageName = it, foreground = it == foreground) }
            .sortedWith(compareByDescending<RunningApp> { it.foreground }.thenBy { it.packageName })
            .toList()
    }

    /**
     * 直接强制停止（产品定稿：不做二次确认）。
     *
     * [guard] 里的是绝对不许停的包（桌面），命中直接拒绝 —— 这是最后一道校验，
     * 即便 UI 层因为缓存没拿到桌面包名而漏了过滤，这里也不会把电视桌面停掉。
     */
    suspend fun forceStop(dadb: Dadb, packageName: String, guard: Set<String> = emptySet()): Boolean {
        if (packageName.isBlank()) return false
        if (packageName in guard) {
            Diag.w("running.stop", "refused to stop guarded package: $packageName")
            return false
        }
        if (!safePkg.matches(packageName)) return false
        val r = runCatching { dadb.shell("am force-stop $packageName") }
            .onFailure { Diag.w("running.stop pkg=$packageName", it) }
            .getOrNull()
            ?: return false
        val ok = r.exitCode == 0
        if (!ok) Diag.w("running.stop pkg=$packageName", "exit=${r.exitCode} ${r.allOutput.take(200)}")
        return ok
    }

    /**
     * 电视上装了哪些包（含系统包，`pm list packages` 不带 `-3`）。
     *
     * 只给收藏列表判定「还装不装」用：收藏项不在这个集合里，就是被卸载了，
     * 界面上给灰点 + 提示，而不是假装它在跑。取不到返回 null（当「不知道」处理）。
     */
    suspend fun installed(dadb: Dadb): Set<String>? {
        val out = runCatching { dadb.shell(CMD_INSTALLED).output }
            .onFailure { Diag.w("running.installed", it) }
            .getOrNull()
            ?: return null
        val pkgs = out.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:") }
            .filter { it.isNotBlank() }
            .toSet()
        return pkgs.ifEmpty { null }
    }

    /**
     * 启动一个应用（收藏项点击用）。
     *
     * 首选 `monkey -p <包> 1`：不需要知道入口组件名，跨 ROM 最稳（目标电视已实测可用）。
     * monkey 报「No activities found」或非 0 退出时，再解析入口组件走 `am start -n` 兜底。
     */
    suspend fun launch(dadb: Dadb, packageName: String): Boolean {
        if (packageName.isBlank() || !safePkg.matches(packageName)) return false

        val monkey = runCatching { dadb.shell("monkey -p $packageName -c android.intent.category.LAUNCHER 1") }
            .onFailure { Diag.w("running.launch pkg=$packageName", it) }
            .getOrNull()
        if (monkey != null) {
            val text = monkey.allOutput
            val ok = monkey.exitCode == 0 &&
                !text.contains("No activities found") &&
                !text.contains("aborted")
            if (ok) return true
            Diag.w("running.launch pkg=$packageName", "monkey 失败，改试 am start：${text.take(200)}")
        }

        // 兜底：先解析出 `包/入口` 再 am start
        val component = runCatching {
            dadb.shell("cmd package resolve-activity --brief -a android.intent.action.MAIN " +
                "-c android.intent.category.LAUNCHER $packageName").output
        }.getOrNull()
            ?.lineSequence()
            ?.map { it.trim() }
            ?.lastOrNull { it.contains('/') }
            ?: return false
        return runCatching { dadb.shell("am start -n $component").exitCode == 0 }
            .onFailure { Diag.w("running.launch pkg=$packageName", it) }
            .getOrDefault(false)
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
