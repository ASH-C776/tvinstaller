package com.tvinstaller.ime

import android.content.Context
import com.tvinstaller.adb.InstallOutcome
import com.tvinstaller.adb.Installer
import dadb.Dadb
import kotlinx.coroutines.delay
import java.io.File

/** 电视上喵喵输入法的安装情况 */
sealed interface ImePresence {
    /** 没装（或者装了但被禁用，视为没装） */
    data object Missing : ImePresence

    /** 装了；isDefault 表示它是不是当前默认输入法 */
    data class Installed(val isDefault: Boolean) : ImePresence
}

/**
 * 内置的「喵喵输入法」安装包：APK 直接打在助手 assets 里，
 * 用户点一下就能装到电视并设为默认，不用自己去电视里翻文件。
 *
 * 注意：assets 里的 apk 是构建时拷进来的快照，输入法改版后要重新拷贝一次。
 */
object ImePack {
    const val PKG = "com.maomao.ime.tv"
    const val COMPONENT = "com.maomao.ime.tv/.MaomaoImeService"
    const val ASSET = "maomao-ime.apk"

    /** 查电视上有没有装、是不是默认。连接异常时返回 null（当作没查成功） */
    suspend fun probe(dadb: Dadb): ImePresence? {
        val listed = runCatching { dadb.shell("pm list packages $PKG").output }.getOrNull()
            ?: return null
        if (!listed.contains("package:$PKG")) return ImePresence.Missing
        val current = runCatching { dadb.shell("settings get secure default_input_method").output }
            .getOrNull().orEmpty().trim()
        return ImePresence.Installed(isDefault = current.startsWith(PKG))
    }

    /**
     * 安装内置输入法并设为默认。返回 null 表示成功，否则是给用户看的错误文案。
     */
    suspend fun install(context: Context, dadb: Dadb, onStage: (String) -> Unit): String? {
        val apk = File(context.cacheDir, "maomao-ime.apk")
        onStage("正在准备安装包…")
        val copied = runCatching {
            context.assets.open(ASSET).use { input ->
                apk.outputStream().use { output -> input.copyTo(output) }
            }
        }.isSuccess
        if (!copied || apk.length() < 1024) {
            return "内置安装包读取失败，请重新安装 TV 助手"
        }

        onStage("正在安装喵喵输入法…")
        when (val outcome = Installer.install(dadb, apk, PKG, onStage)) {
            is InstallOutcome.Success -> Unit
            is InstallOutcome.SignatureConflict -> {
                return "电视上已有不同签名的喵喵输入法，请先在电视上卸载它"
            }
            is InstallOutcome.Failure -> return outcome.message
        }

        onStage("正在启用并设为默认输入法…")
        // 刚装完系统的输入法列表刷新有延迟，ime set 会报 Unknown input method，重试几次
        repeat(3) {
            runCatching { dadb.shell("ime enable $COMPONENT") }
            val r = runCatching { dadb.shell("ime set $COMPONENT") }.getOrNull()
            val text = (r?.allOutput ?: "").lowercase()
            if (r != null && r.exitCode == 0 &&
                !text.contains("unknown input method") &&
                !text.contains("cannot be selected") &&
                !text.contains("error")
            ) {
                runCatching { apk.delete() }
                return null
            }
            delay(700)
        }
        runCatching { apk.delete() }
        return "装好了，但没能自动设为默认：到电视「设置 → 输入法」里选一次喵喵输入法"
    }
}
