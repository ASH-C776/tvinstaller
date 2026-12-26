package com.tvinstaller.adb

import com.tvinstaller.util.Diag
import dadb.Dadb

/**
 * 电视资源占用的一次快照。
 *
 * 拿不到的项一律为 null —— 界面按「有就显示、没有就隐藏」处理，
 * 不拿未知值去占位，也不因为它失败就报错打扰用户（这是纯只读的辅助信息）。
 */
data class TvStats(
    /** /proc/meminfo 的 MemTotal（kB） */
    val memTotalKb: Long? = null,
    /** MemTotal - MemAvailable（kB） */
    val memUsedKb: Long? = null,
    /** 整机 CPU 使用率（0-100） */
    val cpuPercent: Int? = null,
    /** GPU 忙碌百分比（0-100），大部分国产电视读不到 */
    val gpuPercent: Int? = null,
) {
    /** 内存占用百分比 */
    val memPercent: Int?
        get() {
            val total = memTotalKb ?: return null
            val used = memUsedKb ?: return null
            if (total <= 0L) return null
            return ((used * 100.0) / total).toInt().coerceIn(0, 100)
        }

    /** 一个指标都没拿到：界面上整条不显示 */
    val isEmpty: Boolean
        get() = memPercent == null && cpuPercent == null && gpuPercent == null

    /** 一行紧凑文案：内存 62% · CPU 18% · GPU 27%（缺的项直接不出现） */
    fun summary(): String {
        val parts = ArrayList<String>(3)
        memPercent?.let { parts += "内存 $it%" }
        cpuPercent?.let { parts += "CPU $it%" }
        gpuPercent?.let { parts += "GPU $it%" }
        return parts.joinToString(" · ")
    }
}

/**
 * 电视资源占用的读取（只读、一次往返）。
 *
 * 三条命令合成一次 shell：真机上 `dumpsys` 一个来回就要几百毫秒，
 * 分三次发会明显拖慢。过滤尽量放在设备侧执行，回来的文本只有几行。
 *
 * - 内存：`/proc/meminfo` 的 MemTotal / MemAvailable，比 `dumpsys meminfo` 更短更稳
 * - CPU：`dumpsys cpuinfo` 的 `TOTAL:` 行；老 ROM 没有这行时退到 `User x%, System y%`
 * - GPU：先试高通节点 `/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage`，
 *   没有就翻 `dumpsys gpu` 里带 % 的 gpu/busy 行；都没有就留空（大多电视读不到）
 */
object TvStatsReader {

    private const val MARK = "==TVI-STATS=="

    private const val CMD =
        "cat /proc/meminfo | grep -E 'MemTotal|MemAvailable|MemFree|^Buffers|^Cached' | head -n 10; " +
            "echo $MARK; " +
            "dumpsys cpuinfo 2>/dev/null | grep -E 'CPU usage|TOTAL|User ' | head -n 6; echo $MARK; " +
            // 高通节点最常见，其次是部分 Mali/DRM 驱动暴露的 gpu_busy_percent；两个都试，读到哪个算哪个
            "cat /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage 2>/dev/null; echo; " +
            "cat /sys/class/drm/card0/device/gpu_busy_percent 2>/dev/null; echo $MARK; " +
            "dumpsys gpu 2>/dev/null | grep -iE 'gpu|busy' | head -n 20"

    private val memTotalRe = Regex("MemTotal:\\s*(\\d+)\\s*kB", RegexOption.IGNORE_CASE)
    private val memAvailRe = Regex("MemAvailable:\\s*(\\d+)\\s*kB", RegexOption.IGNORE_CASE)
    private val memFreeRe = Regex("MemFree:\\s*(\\d+)\\s*kB", RegexOption.IGNORE_CASE)
    private val buffersRe = Regex("^Buffers:\\s*(\\d+)\\s*kB", RegexOption.IGNORE_CASE)
    private val cachedRe = Regex("^Cached:\\s*(\\d+)\\s*kB", RegexOption.IGNORE_CASE)

    /** `62% TOTAL: 30% user + 20% kernel + …` */
    private val cpuTotalRe = Regex("(\\d{1,3})%\\s*TOTAL", RegexOption.IGNORE_CASE)

    /** toybox top / 部分 ROM：`User 12%, System 8%, IOW 0%, IRQ 0%` */
    private val cpuUserRe = Regex("User\\s*(\\d{1,3})%", RegexOption.IGNORE_CASE)
    private val cpuSystemRe = Regex("System\\s*(\\d{1,3})%", RegexOption.IGNORE_CASE)
    private val cpuIowRe = Regex("IOW\\s*(\\d{1,3})%", RegexOption.IGNORE_CASE)

    /** kgsl 节点一般就是 `27 %` 或 `27` */
    private val barePercentRe = Regex("^\\s*(\\d{1,3})\\s*%?\\s*$")

    /** dumpsys gpu 里带百分比的 gpu/busy 行 */
    private val gpuDumpRe = Regex(
        "(?i)(gpu[^0-9%]{0,24}|busy[^0-9%]{0,24})(\\d{1,3})\\s*%",
    )

    /** 读一次；连接异常返回 null（界面保留上一次的值） */
    suspend fun read(dadb: Dadb): TvStats? {
        val out = runCatching { dadb.shell(CMD).output }
            .onFailure { Diag.w("stats.read", it) }
            .getOrNull()
            ?: return null
        val blocks = out.split(MARK)
        if (blocks.size < 2) return null

        val mem = parseMem(blocks[0])
        val cpu = parseCpu(blocks.getOrElse(1) { "" })
        val gpu = parseGpu(blocks.getOrElse(2) { "" }, blocks.getOrElse(3) { "" })
        return mem.first?.let { TvStats(memTotalKb = it, memUsedKb = mem.second, cpuPercent = cpu, gpuPercent = gpu) }
            ?: TvStats(cpuPercent = cpu, gpuPercent = gpu)
    }

    /** 返回 (总内存, 已用内存)，都拿不到就是 (null, null) */
    private fun parseMem(text: String): Pair<Long?, Long?> {
        val total = memTotalRe.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: return null to null
        // 优先 MemAvailable（Android 4.4+ 都有）；老内核退到 MemFree + Buffers + Cached
        val avail = memAvailRe.find(text)?.groupValues?.get(1)?.toLongOrNull()
            ?: run {
                val free = memFreeRe.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: return@run null
                val buffers = buffersRe.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val cached = cachedRe.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                free + buffers + cached
            }
            ?: return total to null
        return total to (total - avail).coerceAtLeast(0L)
    }

    private fun parseCpu(text: String): Int? {
        if (text.isBlank()) return null
        cpuTotalRe.find(text)?.groupValues?.get(1)?.toIntOrNull()?.let { return it.coerceIn(0, 100) }
        // 没有 TOTAL 行：User + System + IOW 相加（近似整体占用）
        val user = cpuUserRe.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val system = cpuSystemRe.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val iow = cpuIowRe.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return (user + system + iow).coerceIn(0, 100)
    }

    private fun parseGpu(nodes: String, dump: String): Int? {
        // 先看两个 sysfs 节点：各自只有一个数字，最准
        nodes.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { barePercentRe.find(it)?.groupValues?.get(1)?.toIntOrNull() }
            .firstOrNull { it in 0..100 }
            ?.let { return it }
        // 其余芯片：翻 dumpsys gpu 里第一条带 % 的 gpu/busy 行（大多数电视这里也没有，就留空）
        gpuDumpRe.find(dump)?.groupValues?.get(2)?.toIntOrNull()
            ?.let { if (it in 0..100) return it }
        return null
    }
}
