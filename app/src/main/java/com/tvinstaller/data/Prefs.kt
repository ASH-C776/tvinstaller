package com.tvinstaller.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 一条电视连接配置；name 是用户起的备注名，空着就显示 IP */
data class IpEntry(
    val ip: String,
    val port: Int = 5555,
    val isDefault: Boolean = false,
    val name: String = "",
) {
    /** 列表、状态条上用的显示名 */
    val label: String get() = name.ifBlank { ip }
}

/** SharedPreferences 持久化：IP 列表（含默认标记）与主题设置 */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("tvinstaller_prefs", Context.MODE_PRIVATE)

    init {
        // 旧版本曾持久化电视应用列表缓存，该功能已整体移除；清掉历史遗留的键（每个设备只会执行一次）
        if (sp.contains(LEGACY_CACHED_APPS) || sp.contains(LEGACY_CACHED_APPS_IP)) {
            sp.edit()
                .remove(LEGACY_CACHED_APPS)
                .remove(LEGACY_CACHED_APPS_IP)
                .apply()
        }
    }

    /** 主题模式：light / dark / system */
    var themeMode: String
        get() = sp.getString(KEY_THEME, "system") ?: "system"
        set(value) {
            sp.edit().putString(KEY_THEME, value).apply()
        }

    /**
     * 震动反馈力度：0~4 共 5 档，0 最轻、4 最强，默认 2（相当于原来的「中」）。
     * 只放大振动幅值，不改节奏，见 [com.tvinstaller.ui.remote.Haptics]。
     *
     * 旧版本是 0/1/2 三档，同一个 key 里可能残留 0~2 的旧值：读到时左移到新刻度
     * （0→0、1→2、2→4），保证升级后手感不发生跳变。
     */
    var hapticLevel: Int
        get() {
            if (!sp.getBoolean(KEY_HAPTIC_V2, false)) {
                // 尚未迁移：旧值 0~2 → 新刻度 0/2/4
                val old = sp.getInt(KEY_HAPTIC, 1).coerceIn(0, 2)
                val migrated = old * 2
                sp.edit()
                    .putInt(KEY_HAPTIC, migrated)
                    .putBoolean(KEY_HAPTIC_V2, true)
                    .apply()
                return migrated
            }
            return sp.getInt(KEY_HAPTIC, 2).coerceIn(0, 4)
        }
        set(value) {
            sp.edit()
                .putInt(KEY_HAPTIC, value.coerceIn(0, 4))
                .putBoolean(KEY_HAPTIC_V2, true)
                .apply()
        }

    fun getIps(): List<IpEntry> {
        val raw = sp.getString(KEY_IPS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                IpEntry(
                    ip = o.getString("ip"),
                    port = o.optInt("port", 5555),
                    isDefault = o.optBoolean("default", false),
                    name = o.optString("name", ""),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getDefaultIp(): IpEntry? {
        // 只解析一次列表（原来 getIps() 被调了两遍）
        val list = getIps()
        return list.firstOrNull { it.isDefault } ?: list.firstOrNull()
    }

    /** 新增一台电视；首个自动成为默认。返回是否成功（IP 非法或重复返回 false）。 */
    fun addIp(ip: String, port: Int = 5555, name: String = ""): Boolean {
        val clean = ip.trim()
        if (!isValidIp(clean)) return false
        val list = getIps().toMutableList()
        if (list.any { it.ip == clean && it.port == port }) return false
        list.add(IpEntry(clean, port, isDefault = list.isEmpty(), name = name.trim()))
        save(list)
        return true
    }

    /**
     * 编辑一条电视配置（备注名 / IP / 端口都能改）。
     * 返回 false 表示改后的 IP+端口和另一条撞了。
     */
    fun updateIp(oldIp: String, oldPort: Int, newIp: String, newPort: Int, newName: String): Boolean {
        val clean = newIp.trim()
        if (!isValidIp(clean)) return false
        val list = getIps().toMutableList()
        if (list.any { it.ip == clean && it.port == newPort && !(it.ip == oldIp && it.port == oldPort) }) {
            return false
        }
        val idx = list.indexOfFirst { it.ip == oldIp && it.port == oldPort }
        if (idx < 0) return false
        list[idx] = list[idx].copy(ip = clean, port = newPort, name = newName.trim())
        save(list)
        return true
    }

    /** 按 IP 找备注名，找不到回落到 IP 本身 */
    fun labelOf(ip: String?): String? {
        if (ip == null) return null
        return getIps().firstOrNull { it.ip == ip }?.label ?: ip
    }

    fun removeIp(ip: String, port: Int) {
        val list = getIps().toMutableList()
        val removedDefault = list.firstOrNull { it.ip == ip && it.port == port }?.isDefault == true
        val newList = list.filterNot { it.ip == ip && it.port == port }.toMutableList()
        if (removedDefault && newList.isNotEmpty()) {
            newList[0] = newList[0].copy(isDefault = true)
        }
        save(newList)
    }

    fun setDefaultIp(ip: String, port: Int) {
        save(getIps().map { it.copy(isDefault = it.ip == ip && it.port == port) })
    }

    /* ---------------- 电视输入法（喵喵输入法 TV）配对令牌 ---------------- */

    /** 取某台电视的输入法令牌；没配对过返回 null */
    fun getImeToken(ip: String): String? = getImeTokens()[ip]

    fun setImeToken(ip: String, token: String) {
        val m = getImeTokens().toMutableMap()
        m[ip] = token
        saveImeTokens(m)
    }

    fun clearImeToken(ip: String) {
        val m = getImeTokens().toMutableMap()
        if (m.remove(ip) != null) saveImeTokens(m)
    }

    private fun getImeTokens(): Map<String, String> {
        val raw = sp.getString(KEY_IME_TOKENS, null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.getString(it) }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun saveImeTokens(m: Map<String, String>) {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        sp.edit().putString(KEY_IME_TOKENS, o.toString()).apply()
    }

    /** 最近安装记录（最多 2 条，新记录在前） */
    fun getRecentInstalls(): List<RecentInstall> {
        val raw = sp.getString(KEY_RECENT, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RecentInstall(
                    apkName = o.optString("apkName"),
                    packageName = o.optString("packageName"),
                    result = o.optString("result"),
                    timestamp = o.optLong("timestamp"),
                    uri = if (o.has("uri") && !o.isNull("uri")) o.getString("uri") else null,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addRecentInstall(install: RecentInstall) {
        val list = getRecentInstalls().toMutableList()
        list.removeAll { it.packageName == install.packageName }
        list.add(0, install)
        saveRecent(list.take(2))
    }

    private fun saveRecent(list: List<RecentInstall>) {
        val arr = JSONArray()
        list.forEach { r ->
            val o = JSONObject()
                .put("apkName", r.apkName)
                .put("packageName", r.packageName)
                .put("result", r.result)
                .put("timestamp", r.timestamp)
            if (r.uri != null) o.put("uri", r.uri)
            arr.put(o)
        }
        sp.edit().putString(KEY_RECENT, arr.toString()).apply()
    }

    private fun save(list: List<IpEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject()
                    .put("ip", e.ip)
                    .put("port", e.port)
                    .put("default", e.isDefault)
                    .put("name", e.name),
            )
        }
        sp.edit().putString(KEY_IPS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_IPS = "ip_list"
        private const val KEY_THEME = "theme_mode"
private const val KEY_HAPTIC = "haptic_level"
private const val KEY_HAPTIC_V2 = "haptic_level_v2"
        private const val KEY_RECENT = "recent_installs"
        private const val KEY_IME_TOKENS = "ime_tokens"

        // 已废弃的旧键位（仅用于一次性清理）
        private const val LEGACY_CACHED_APPS = "cached_apps"
        private const val LEGACY_CACHED_APPS_IP = "cached_apps_ip"
        private val IP_REGEX =
            Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")

        fun isValidIp(ip: String): Boolean = IP_REGEX.matches(ip.trim())
    }
}
