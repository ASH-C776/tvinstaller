package com.tvinstaller.util

import android.util.Log

/**
 * 排障日志（P12）。
 *
 * 这套代码里大量 `runCatching { … }.getOrNull()`，把「为什么失败」丢掉了：UI 上只剩
 * 「没切成」「连不上」，同一个症状背后可能是权限被拒、组件不认识、socket 断了三种完全不同的原因，
 * 排查时只能靠猜。这里的原则是——**原因写进日志，UI 只做分类展示**，
 * 不为了「让日志更详细」去改签名、加回调、把 UI 文案拆成一堆分支。
 *
 * 只加 logcat（tag `MaomaoDiag`），不进任何 UI、不落盘，release 也跟着打（量很小，只在失败路径）。
 */
object Diag {
    const val TAG = "MaomaoDiag"

    /** 一条失败原因；`where` 用点分层，例如 `ime.probe/list` */
    fun w(where: String, reason: String) {
        Log.w(TAG, "$where: $reason")
    }

    /** 直接吞异常的地方用它，保留异常类型 + message，比 `getOrNull()` 多一句话 */
    fun w(where: String, t: Throwable?) {
        w(where, describe(t))
    }

    fun describe(t: Throwable?): String {
        if (t == null) return "unknown"
        val msg = t.message?.take(160)?.replace('\n', ' ')
        return if (msg.isNullOrBlank()) t.javaClass.simpleName else "${t.javaClass.simpleName}: $msg"
    }

    /** shell 命令的失败现场：退出码 + 输出开头，够判断「权限被拒」还是「组件不认识」 */
    fun shellFail(where: String, exitCode: Int, output: String?) {
        val head = output?.trim()?.replace('\n', ' ')?.take(120).orEmpty()
        w(where, "exit=$exitCode out=$head")
    }
}
