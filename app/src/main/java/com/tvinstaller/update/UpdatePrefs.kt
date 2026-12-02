package com.tvinstaller.update

import android.content.Context

/**
 * 更新功能专用 prefs，与业务配置（tvinstaller_prefs）隔离：
 * 发版备份业务配置时不会混入“上次检查时间”这类无关数据。
 */
class UpdatePrefs(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences("update_prefs", Context.MODE_PRIVATE)

    /** 上次自动检测时刻（毫秒），0 = 从没查过 */
    var lastCheckMs: Long
        get() = sp.getLong(KEY_LAST_CHECK, 0L)
        set(value) = sp.edit().putLong(KEY_LAST_CHECK, value).apply()

    /** 用户点“取消”时记住的版本号；同一版本不再反复弹，更高版本仍会弹 */
    var dismissedCode: Int
        get() = sp.getInt(KEY_DISMISSED, 0)
        set(value) = sp.edit().putInt(KEY_DISMISSED, value).apply()

    companion object {
        private const val KEY_LAST_CHECK = "last_check_ms"
        private const val KEY_DISMISSED = "dismissed_code"
    }
}
