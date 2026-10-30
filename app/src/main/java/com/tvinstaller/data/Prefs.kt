package com.tvinstaller.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 一条电视连接配置 */
data class IpEntry(
    val ip: String,
    val port: Int = 5555,
    val isDefault: Boolean = false,
)

/** SharedPreferences 持久化：IP 列表（含默认标记）与主题设置 */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("tvinstaller_prefs", Context.MODE_PRIVATE)

    /** 主题模式：light / dark / system */
    var themeMode: String
        get() = sp.getString(KEY_THEME, "system") ?: "system"
        set(value) {
            sp.edit().putString(KEY_THEME, value).apply()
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
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getDefaultIp(): IpEntry? =
        getIps().firstOrNull { it.isDefault } ?: getIps().firstOrNull()

    /** 新增 IP；首个自动成为默认。返回是否成功。 */
    fun addIp(ip: String, port: Int = 5555): Boolean {
        val clean = ip.trim()
        if (!isValidIp(clean)) return false
        val list = getIps().toMutableList()
        if (list.any { it.ip == clean && it.port == port }) return false
        list.add(IpEntry(clean, port, isDefault = list.isEmpty()))
        save(list)
        return true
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

    private fun save(list: List<IpEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().put("ip", e.ip).put("port", e.port).put("default", e.isDefault))
        }
        sp.edit().putString(KEY_IPS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_IPS = "ip_list"
        private const val KEY_THEME = "theme_mode"
        private val IP_REGEX =
            Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")

        fun isValidIp(ip: String): Boolean = IP_REGEX.matches(ip.trim())
    }
}
