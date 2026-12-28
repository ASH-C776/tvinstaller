package com.tvinstaller.adb

import com.tvinstaller.data.TvAppNames
import com.tvinstaller.util.Diag
import dadb.Dadb
import java.util.Locale
import kotlin.math.roundToInt

/** 信息页的一行：左标签 + 右值；[note] 是值下面那行小字（UI 渲染分辨率、占比这类补充） */
data class InfoRow(val label: String, val value: String, val note: String? = null)

/** 信息页的一个分组：标题 + 若干行；一行都没有的分组不会被构造出来 */
data class InfoSection(val title: String, val rows: List<InfoRow>)

/**
 * 设备信息的一次只读快照。
 *
 * 设计原则（与 [TvStatsReader] 一致）：
 * 1. **一次 shell 往返**：六七条命令拼成一段脚本，段落之间用标记分隔，过滤尽量在电视端执行，
 *    避免把整份 dumpsys 经 PTY 拖回手机；
 * 2. **拿不到就不构造那一行**：所有解析都返回 null 而不是「未知」占位，
 *    界面按「有就显示、没有就整行不出现」渲染；
 * 3. 纯只读：只跑 getprop / wm size / dumpsys / df / cat / pm list，不写任何设置。
 *
 * 分辨率三层的取法与实测结论一致（创维 A7E 系列实测）：
 * - `sys.display-size`（厂商属性）= 面板物理分辨率，4K；
 * - `wm size` 的 `Override size` / `wm density` 的 `Override density` = 系统和 App 实际渲染的分辨率与密度；
 * - `dumpsys display` 的 `mActiveSfDisplayMode` = 当前输出模式（含刷新率）。
 * `settings global display_size_forced` 在这个 ROM 上与实际生效值不一致，**不采信**。
 */
object DeviceInfoReader {

    /** 分组分隔标记 */
    private const val SEC = "==TVI-INFO-SEC=="

    /** 分组内部各段分隔标记 */
    private const val PART = "==TVI-INFO-PART=="

    private val CMD =
        // ---- 基础 ----
        "getprop ro.product.brand; getprop ro.product.model; getprop ro.product.device; " +
            "getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.build.display.id; " +
            "echo $SEC; " +
            // ---- 屏幕 ----
            "wm size; echo $PART; wm density; echo $PART; getprop sys.display-size; echo $PART; " +
            "getprop persist.sys.panel_size; echo $PART; " +
            "dumpsys display 2>/dev/null | grep -m1 mActiveSfDisplayMode; " +
            "echo $SEC; " +
            // ---- 网络 ----
            "cmd wifi status 2>/dev/null | grep -m1 'WifiInfo:'; " +
            "echo $SEC; " +
            // ---- 存储与内存 ----
            "df /data 2>/dev/null | tail -n 1; echo $PART; grep -E 'MemTotal|MemAvailable' /proc/meminfo; " +
            "echo $SEC; " +
            // ---- 应用状态 ----
            "pm list packages -3 2>/dev/null | wc -l; echo $PART; pm list packages 2>/dev/null | wc -l; echo $PART; " +
            "dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity; " +
            "echo $SEC; " +
            // ---- 硬件 ----
            "grep -c processor /proc/cpuinfo; echo $PART; getprop ro.hardware; echo $PART; " +
            "getprop ro.product.cpu.abi"

    private val physicalSizeRe = Regex("Physical size:\\s*(\\d+)\\s*x\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val overrideSizeRe = Regex("Override size:\\s*(\\d+)\\s*x\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val physicalDensityRe = Regex("Physical density:\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val overrideDensityRe = Regex("Override density:\\s*(\\d+)", RegexOption.IGNORE_CASE)

    private val panelSizeRe = Regex("^\\s*(\\d{2,4})\\s*x\\s*(\\d{2,4})\\s*$")
    private val inchRe = Regex("^\\s*(\\d{2})\\s*$")
    private val refreshRe = Regex("refreshRate\\s*=\\s*([\\d.]+)", RegexOption.IGNORE_CASE)

    private val ssidRe = Regex("SSID:\\s*\"([^\"]*)\"")
    private val ipRe = Regex("IP:\\s*/([0-9.]+)")
    private val rssiRe = Regex("RSSI:\\s*(-?\\d+)")
    private val linkSpeedRe = Regex("Link speed:\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val freqRe = Regex("Frequency:\\s*(\\d+)", RegexOption.IGNORE_CASE)

    private val memTotalRe = Regex("MemTotal:\\s*(\\d+)\\s*kB", RegexOption.IGNORE_CASE)
    private val memAvailRe = Regex("MemAvailable:\\s*(\\d+)\\s*kB", RegexOption.IGNORE_CASE)

    /** `topResumedActivity=ActivityRecord{… u0 com.foo.bar/.MainActivity} t9015}` 里的包名 */
    private val resumedPkgRe = Regex("([A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+)/")

    private val whitespaceRe = Regex("\\s+")

    /**
     * 读一次设备信息。
     *
     * @param label 这台电视在设置页里的备注名（本机数据，读不到就传 null）
     * @param address 当前 ADB 地址，形如 `192.168.31.84:5555`
     * @return 分组列表；连接异常、或一组数据都解析不出来时返回 null（界面提示读取失败）
     */
    suspend fun read(dadb: Dadb, label: String?, address: String): List<InfoSection>? {
        val out = runCatching { dadb.shell(CMD).output }
            .onFailure { Diag.w("info.read", it) }
            .getOrNull()
            ?: return null
        val blocks = out.split(SEC)
        if (blocks.size < 6) return null

        val sections = ArrayList<InfoSection>(7)
        basic(label, blocks[0])?.let(sections::add)
        screen(blocks[1])?.let(sections::add)
        network(blocks[2])?.let(sections::add)
        storage(blocks[3])?.let(sections::add)
        apps(blocks[4])?.let(sections::add)
        hardware(blocks[5])?.let(sections::add)
        adb(address)?.let(sections::add)
        return sections.ifEmpty { null }
    }

    // ---------------- 各分组 ----------------

    private fun basic(label: String?, text: String): InfoSection? {
        val lines = text.lineSequence().map { it.trim() }.toList()
        fun at(i: Int): String? = lines.getOrNull(i)?.takeIf { it.isNotBlank() }

        val rows = ArrayList<InfoRow>(6)
        label?.takeIf { it.isNotBlank() }?.let { rows += InfoRow("名称", it) }
        at(0)?.let { rows += InfoRow("品牌", it) }
        at(1)?.let { rows += InfoRow("型号", it) }
        at(2)?.let { rows += InfoRow("设备代号", it) }
        at(3)?.let { version ->
            rows += InfoRow("Android 版本", version, at(4)?.let { "SDK $it" })
        }
        at(5)?.let { rows += InfoRow("系统版本", it) }
        return section("基础", rows)
    }

    private fun screen(text: String): InfoSection? {
        val p = parts(text)
        val sizeLines = p.getOrNull(0).orEmpty()
        val densityLines = p.getOrNull(1).orEmpty()
        val panelProp = p.getOrNull(2).orEmpty()
        val inchProp = p.getOrNull(3).orEmpty()
        val modeLine = p.getOrNull(4).orEmpty()

        val physical = physicalSizeRe.find(sizeLines)?.let { it.groupValues[1] to it.groupValues[2] }
        val override = overrideSizeRe.find(sizeLines)?.let { it.groupValues[1] to it.groupValues[2] }
        val panel = panelSizeRe.find(panelProp)?.let { it.groupValues[1] to it.groupValues[2] } ?: physical
        val ui = override ?: physical
        val density = overrideDensityRe.find(densityLines)?.groupValues?.get(1)
            ?: physicalDensityRe.find(densityLines)?.groupValues?.get(1)

        val rows = ArrayList<InfoRow>(3)
        if (panel != null) {
            val note = ui?.let { (w, h) ->
                buildString {
                    append("UI 渲染 $w × $h")
                    density?.let { append(" · $it dpi") }
                }
            }
            rows += InfoRow("面板分辨率", "${panel.first} × ${panel.second}", note)
        } else if (ui != null && density != null) {
            // 厂商属性拿不到时的退路：只报系统和 App 实际用的那层，别硬说是面板
            rows += InfoRow("渲染分辨率", "${ui.first} × ${ui.second}", "$density dpi")
        }

        inchRe.find(inchProp.trim())?.groupValues?.get(1)?.let { rows += InfoRow("屏幕尺寸", "$it 英寸") }

        refreshRe.find(modeLine)?.groupValues?.get(1)?.toDoubleOrNull()?.let {
            rows += InfoRow("刷新率", "${it.roundToInt()} Hz")
        }
        return section("屏幕", rows)
    }

    private fun network(text: String): InfoSection? {
        val line = text.lineSequence().firstOrNull { it.contains("WifiInfo:") } ?: return null
        val ssid = ssidRe.find(line)?.groupValues?.get(1)
        val ip = ipRe.find(line)?.groupValues?.get(1)
        val rssi = rssiRe.find(line)?.groupValues?.get(1)
        val speed = linkSpeedRe.find(line)?.groupValues?.get(1)
        val freq = freqRe.find(line)?.groupValues?.get(1)

        val rows = ArrayList<InfoRow>(4)
        ssid?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }?.let {
            rows += InfoRow("Wi-Fi", it, freq?.let { f -> "$f MHz" })
        }
        ip?.takeIf { it.isNotBlank() }?.let { rows += InfoRow("IP 地址", it) }
        rssi?.let { rows += InfoRow("信号强度", "$it dBm") }
        speed?.let { rows += InfoRow("连接速率", "$it Mbps") }
        return section("网络", rows)
    }

    private fun storage(text: String): InfoSection? {
        val p = parts(text)
        val rows = ArrayList<InfoRow>(2)

        // df /data 的第二行：Filesystem 1K-blocks Used Available Use% Mounted-on
        val cols = p.getOrNull(0).orEmpty().trim().split(whitespaceRe)
        val totalBytes = cols.getOrNull(1)?.toLongOrNull()?.let { it * 1024 }
        val usedBytes = cols.getOrNull(2)?.toLongOrNull()?.let { it * 1024 }
        val availBytes = cols.getOrNull(3)?.toLongOrNull()?.let { it * 1024 }
        val usePercent = cols.getOrNull(4)?.removeSuffix("%")?.toIntOrNull()
        if (totalBytes != null && availBytes != null) {
            val note = buildString {
                append("共 ${sizeText(totalBytes)}")
                when {
                    usePercent != null -> append(" · 已用 $usePercent%")
                    usedBytes != null -> append(" · 已用 ${sizeText(usedBytes)}")
                }
            }
            rows += InfoRow(label = "存储空间", value = "${sizeText(availBytes)} 可用", note = note)
        }

        val mem = p.getOrNull(1).orEmpty()
        val memTotal = memTotalRe.find(mem)?.groupValues?.get(1)?.toLongOrNull()?.let { it * 1024 }
        val memAvail = memAvailRe.find(mem)?.groupValues?.get(1)?.toLongOrNull()?.let { it * 1024 }
        if (memTotal != null && memAvail != null && memTotal > 0) {
            val usedPercent = (((memTotal - memAvail) * 100.0) / memTotal).roundToInt().coerceIn(0, 100)
            rows += InfoRow(
                label = "运行内存",
                value = "${sizeText(memAvail)} 可用",
                note = "共 ${sizeText(memTotal)} · 已用 $usedPercent%",
            )
        }
        return section("存储与内存", rows)
    }

    private fun apps(text: String): InfoSection? {
        val p = parts(text)
        val third = p.getOrNull(0).orEmpty().trim().toIntOrNull()
        val all = p.getOrNull(1).orEmpty().trim().toIntOrNull()
        val resumed = p.getOrNull(2).orEmpty()
        val pkg = resumedPkgRe.find(resumed)?.groupValues?.get(1)

        val rows = ArrayList<InfoRow>(3)
        pkg?.let {
            val name = TvAppNames.of(it)
            rows += if (name != null && name != it) {
                InfoRow("前台应用", name, it)
            } else {
                InfoRow("前台应用", it)
            }
        }
        third?.takeIf { it > 0 }?.let { rows += InfoRow("第三方应用", "$it 个") }
        all?.takeIf { it > 0 }?.let { rows += InfoRow("全部应用", "$it 个", "含系统应用") }
        return section("应用状态", rows)
    }

    private fun hardware(text: String): InfoSection? {
        val p = parts(text)
        val rows = ArrayList<InfoRow>(3)
        p.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { rows += InfoRow("芯片", it) }
        p.getOrNull(0)?.trim()?.toIntOrNull()?.takeIf { it > 0 }?.let { rows += InfoRow("CPU 核心", "$it 核") }
        p.getOrNull(2)?.trim()?.takeIf { it.isNotBlank() }?.let { rows += InfoRow("架构", it) }
        return section("硬件", rows)
    }

    private fun adb(address: String): InfoSection? {
        if (address.isBlank()) return null
        return section(
            "ADB 连接",
            listOf(
                InfoRow("地址", address),
                InfoRow("连接方式", "无线 ADB · 已连接"),
            ),
        )
    }

    // ---------------- 工具 ----------------

    private fun parts(text: String): List<String> = text.split(PART).map { it.trim() }

    private fun section(title: String, rows: List<InfoRow>): InfoSection? =
        if (rows.isEmpty()) null else InfoSection(title, rows)

    /** 1.5 GB / 780 MB：只给一位小数，不出现 0.0 GB 这种读数 */
    private fun sizeText(bytes: Long): String {
        val gb = bytes / 1024.0 / 1024.0 / 1024.0
        return if (gb >= 1.0) {
            String.format(Locale.US, "%.1f GB", gb)
        } else {
            String.format(Locale.US, "%.0f MB", bytes / 1024.0 / 1024.0)
        }
    }
}
