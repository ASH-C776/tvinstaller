package com.tvinstaller

import android.app.Application

class TvInstallerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        // App 启动即自动连接默认 IP（全页面生效）
        AppGraph.autoConnectDefault()
    }
}
