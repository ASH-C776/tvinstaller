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

    /* ---------------- 电视输入法（卡喵输入法 TV）配对令牌 ---------------- */

    /**
     * 取某台电视的输入法令牌；没配对过返回 null。
     *
     * 令牌以前**只按 IP 字符串**存，IP 一变（路由重启 DHCP 换址、电视换网、用户用另一条 IP
     * 重新添加过这台电视）就等于「另一台电视」，于是 hello 带空 token 出去，电视回 bad-code，
     * 手机显示「未配对」，而电视因为已经绑过手机只显示「已绑定手机」——两边对不上，谁也配不上。
     * 现在按 IP 存一份，同时留一份「最后一次配对成功的令牌」兜底：本机只有一台电视，
     * 换 IP 也还是那台，先把 last 令牌拿出来试，对上了就顺手迁到新 IP 名下。
     */
    fun getImeToken(ip: String): String? =
        getImeTokens()[ip] ?: sp.getString(KEY_IME_TOKEN_LAST, null)

    fun setImeToken(ip: String, token: String) {
        val m = getImeTokens().toMutableMap()
        m[ip] = token
        saveImeTokens(m)
        sp.edit().putString(KEY_IME_TOKEN_LAST, token).putString(KEY_IME_TOKEN_LAST_IP, ip).apply()
    }

    fun clearImeToken(ip: String) {
        val m = getImeTokens().toMutableMap()
        val removed = m.remove(ip)
        if (removed != null) saveImeTokens(m)
        // 兜底那份只在「它本来就属于这个 IP」时才一起失效。
        // 以前无条件清：家里有两台电视时，连 B 失败一次（B 的条目本来就不存在）就会把
        // A 的可用令牌抹掉，于是 A 下次也变成未配对 —— 两台互相踢。
        if (sp.getString(KEY_IME_TOKEN_LAST_IP, null) == ip) {
            sp.edit().remove(KEY_IME_TOKEN_LAST).remove(KEY_IME_TOKEN_LAST_IP).apply()
        }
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

    /* ---------------- 运行中应用的自定义备注 ---------------- */

    /**
     * 包名 → 备注名。空备注不落库，读的时候也顺手滤掉空串，
     * 这样调用方拿到的一定是「有内容」的映射。
     */
    fun getAppNotes(): Map<String, String> {
        val raw = sp.getString(KEY_APP_NOTES, null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            o.keys().asSequence()
                .mapNotNull { k -> o.optString(k).trim().takeIf { it.isNotEmpty() }?.let { k to it } }
                .toMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /** 写/改/清空某包的备注：传空或纯空白等于删除这条备注 */
    fun setAppNote(packageName: String, note: String) {
        val clean = note.trim()
        val m = getAppNotes().toMutableMap()
        if (clean.isEmpty()) m.remove(packageName) else m[packageName] = clean
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        sp.edit().putString(KEY_APP_NOTES, o.toString()).apply()
    }

    /* ---------------- 运行中应用的忽略名单 ---------------- */

    /**
     * 被忽略的包名集合。只影响「运行中应用」列表的显示，
     * 不卸载、不停进程，也不参与前台判定，取消忽略后立刻能再看到。
     */
    fun getIgnoredApps(): Set<String> =
        // getStringSet 返回的实例不许改，复制一份出去
        sp.getStringSet(KEY_APP_IGNORED, null)?.toSet() ?: emptySet()

    fun setIgnoredApps(packages: Set<String>) {
        sp.edit().putStringSet(KEY_APP_IGNORED, packages.toSet()).apply()
    }

    fun ignoreApp(packageName: String) {
        if (packageName.isBlank()) return
        setIgnoredApps(getIgnoredApps() + packageName)
    }

    fun unignoreApp(packageName: String) {
        val cur = getIgnoredApps()
        if (packageName in cur) setIgnoredApps(cur - packageName)
    }

    /* ---------------- 收藏的应用 ---------------- */

    /**
     * 收藏的包名集合，只存包名（不存名字/图标）。
     * 名字一律现查（备注 > 内置对照表 > 包名），这样改了对照表或备注，收藏列表跟着变。
     */
    fun getFavoriteApps(): Set<String> =
        sp.getStringSet(KEY_APP_FAV, null)?.toSet() ?: emptySet()

    fun setFavoriteApps(packages: Set<String>) {
        sp.edit().putStringSet(KEY_APP_FAV, packages.toSet()).apply()
    }

    fun isFavoriteApp(packageName: String): Boolean = packageName in getFavoriteApps()

    /** 加/取消收藏；返回操作后「是否已收藏」 */
    fun toggleFavoriteApp(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val cur = getFavoriteApps()
        val now = packageName !in cur
        setFavoriteApps(if (now) cur + packageName else cur - packageName)
        return now
    }

    fun unfavoriteApp(packageName: String) {
        val cur = getFavoriteApps()
        if (packageName in cur) setFavoriteApps(cur - packageName)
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
    private const val KEY_IME_TOKEN_LAST = "ime_token_last"
    private const val KEY_IME_TOKEN_LAST_IP = "ime_token_last_ip"
        private const val KEY_APP_NOTES = "app_notes"
        private const val KEY_APP_IGNORED = "app_ignored"
        private const val KEY_APP_FAV = "app_favorites"

        // 已废弃的旧键位（仅用于一次性清理）
        private const val LEGACY_CACHED_APPS = "cached_apps"
        private const val LEGACY_CACHED_APPS_IP = "cached_apps_ip"
        private val IP_REGEX =
            Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")

        fun isValidIp(ip: String): Boolean = IP_REGEX.matches(ip.trim())
    }
}
