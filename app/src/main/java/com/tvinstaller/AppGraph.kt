package com.tvinstaller

import android.content.Context
import com.tvinstaller.adb.AdbManager
import com.tvinstaller.adb.AdbState
import com.tvinstaller.adb.RunningAppsCache
import com.tvinstaller.data.Prefs
import com.tvinstaller.ime.TvInputClient
import com.tvinstaller.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** 手写极简依赖容器 */
object AppGraph {
    lateinit var prefs: Prefs
        private set
    lateinit var adb: AdbManager
        private set
    lateinit var update: UpdateManager
        private set
    /** 电视输入法（卡喵输入法 TV）通道 */
    lateinit var ime: TvInputClient
        private set
    /** 运行中应用的内存缓存：连上就预抓，弹窗直接用，不平白轮询电视 */
    lateinit var running: RunningAppsCache
        private set

    /** 应用级协程作用域（自动连接等全局任务） */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun init(context: Context) {
        prefs = Prefs(context.applicationContext)
        adb = AdbManager(context.applicationContext)
        update = UpdateManager(context.applicationContext)
        ime = TvInputClient(prefs)
        running = RunningAppsCache(adb)

        // 连接状态联动：连上预抓一次运行列表；一旦离开「已连接」就作废缓存
        // （换了电视、重连过之后，旧列表可能根本不是眼前这台机器的）
        appScope.launch {
            adb.state.collect { s ->
                if (s == AdbState.Connected) running.prefetch() else running.invalidate()
            }
        }
    }

    /** App 启动即自动连接默认 IP（无默认 IP 时静默跳过） */
    fun autoConnectDefault() {
        val ip = prefs.getDefaultIp() ?: return
        appScope.launch { adb.connect(ip.ip, ip.port) }
    }
}
