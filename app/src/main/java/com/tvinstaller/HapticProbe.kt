package com.tvinstaller

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import com.tvinstaller.ui.remote.Haptics

/**
 * 调试用触感探针。仅 debug 包响应。
 *
 * 用法：adb shell am broadcast -a com.tvinstaller.HAPTIC_PROBE --es kind bump --ei level 2
 * kind: step / tick / bump / unlock / done / power / fail / cancel
 * 用来在「没有输入注入权限、无法用 input tap 模拟手势」的机器上，单独验证
 * 「我们的代码 → 系统振动器」这一段到底通不通。
 */
class HapticProbe : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
        Haptics.init(context)
        val lv = intent.getIntExtra("level", Haptics.level)
        Haptics.level = lv
        val kind = intent.getStringExtra("kind") ?: "tick"
        when (kind) {
            "step" -> Haptics.step()
            "tick" -> Haptics.tick()
            "bump" -> Haptics.bump()
            "unlock" -> Haptics.unlock()
            "done" -> Haptics.done()
            "power" -> Haptics.power()
            "fail" -> Haptics.fail()
            "cancel" -> Haptics.cancel()
            else -> Haptics.tick()
        }
        Log.i("HapticProbe", "played kind=$kind level=$lv")
    }
}
