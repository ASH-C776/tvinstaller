package com.tvinstaller

import android.content.Context
import com.tvinstaller.adb.AdbManager
import com.tvinstaller.data.Prefs

/** 手写极简依赖容器 */
object AppGraph {
    lateinit var prefs: Prefs
        private set
    lateinit var adb: AdbManager
        private set

    fun init(context: Context) {
        prefs = Prefs(context.applicationContext)
        adb = AdbManager(context.applicationContext)
    }
}
