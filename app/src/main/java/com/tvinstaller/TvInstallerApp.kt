package com.tvinstaller

import android.app.Application

class TvInstallerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
    }
}
