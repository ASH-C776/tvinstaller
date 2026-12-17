package com.tvinstaller

import android.content.Context
import com.tvinstaller.adb.AdbManager
import com.tvinstaller.data.Prefs
import com.tvinstaller.ime.TvInputClient
import com.tvinstaller.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 手写极简依赖容器 */
object AppGraph {
    lateinit var prefs: Prefs
        private set
    lateinit var adb: AdbManager
        private set
    lateinit var update: UpdateManager
        private set
    /** 电视输入法（喵喵输入法 TV）通道 */
    lateinit var ime: TvInputClient
        private set

    /** 应用级协程作用域（自动连接等全局任务） */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun init(context: Context) {
        prefs = Prefs(context.applicationContext)
        adb = AdbManager(context.applicationContext)
        update = UpdateManager(context.applicationContext)
        ime = TvInputClient(prefs)
    }

    /** App 启动即自动连接默认 IP（无默认 IP 时静默跳过） */
    fun autoConnectDefault() {
        val ip = prefs.getDefaultIp() ?: return
        appScope.launch { adb.connect(ip.ip, ip.port) }
    }
}
