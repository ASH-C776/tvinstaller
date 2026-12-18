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

    /** 装了但没启用/不是默认时，用户点一下要给出的提示（电视 ROM 限制 shell 改默认时才用得上） */
    const val MANUAL_TIP = "请到电视设置选喵喵输入法"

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
     * 电视上除喵喵以外还启用着的输入法（`ime list -s` 出去掉自己那一行）。
     * 用来做「切回系统输入法」——不需要提前记住原值，电视上现在装着谁就问谁。
     */
    suspend fun otherImes(dadb: Dadb): List<String> {
        val out = runCatching { dadb.shell("ime list -s").output }.getOrNull() ?: return emptyList()
        return out.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.contains("/") && !it.startsWith(PKG) }
            .distinct()
            .toList()
    }

    /** 切回电视自带的输入法；没有别的输入法时返回 false（让界面去提示用户） */
    suspend fun restoreDefault(dadb: Dadb): Boolean {
        val target = otherImes(dadb).firstOrNull() ?: return false
        repeat(3) {
            runCatching { dadb.shell("ime enable $target") }
            runCatching { dadb.shell("ime set $target") }
            // 以系统里真正生效的值为准，别只看命令回声
            if (currentIme(dadb) == target) return true
            delay(600)
        }
        return currentIme(dadb) == target
    }

    private suspend fun currentIme(dadb: Dadb): String? =
        runCatching { dadb.shell("settings get secure default_input_method").output }
            .getOrNull()?.trim()

    /** 只把默认输入法切成喵喵（已安装时用），不重装、不推包。
     * 成功返回 true。
     */
    suspend fun setDefault(dadb: Dadb): Boolean {
        repeat(3) { attempt ->
            runCatching { dadb.shell("ime enable $COMPONENT") }
            val r = runCatching { dadb.shell("ime set $COMPONENT") }.getOrNull()
            val text = (r?.allOutput ?: "").lowercase()
            val accepted = r != null && r.exitCode == 0 &&
                !text.contains("unknown input method") &&
                !text.contains("cannot be selected") &&
                !text.contains("error")
            // 以系统里真正生效的值为准，别只看命令回声
            val current = runCatching { dadb.shell("settings get secure default_input_method").output }
                .getOrNull().orEmpty().trim()
            if (current.startsWith(PKG)) return true
            if (!accepted && attempt == 2) return false
            delay(600)
        }
        return false
    }

    /**
     * 安装内置输入法并设为默认。
     */
    suspend fun install(context: Context, dadb: Dadb, onStage: (String) -> Unit): ImeInstallResult {
        val apk = File(context.cacheDir, "maomao-ime.apk")
        onStage("正在准备安装包…")
        val copied = runCatching {
            context.assets.open(ASSET).use { input ->
                apk.outputStream().use { output -> input.copyTo(output) }
            }
        }.isSuccess
        if (!copied || apk.length() < 1024) {
            return ImeInstallResult.Failed("内置安装包读取失败，请重新安装 TV 助手")
        }

        onStage("正在安装喵喵输入法…")
        when (val outcome = Installer.install(dadb, apk, PKG, onStage)) {
            is InstallOutcome.Success -> Unit
            is InstallOutcome.SignatureConflict -> {
                return ImeInstallResult.Failed("电视上已有不同签名的喵喵输入法，请先在电视上卸载它")
            }
            is InstallOutcome.Failure -> return ImeInstallResult.Failed(outcome.message)
        }

        onStage("正在启用并设为默认输入法…")
        val resolved = setDefault(dadb)
        runCatching { apk.delete() }
        return if (resolved) ImeInstallResult.Ok else ImeInstallResult.InstalledNotDefault
    }
}

/** 装内置输入法的结果：装上了但没切成默认要单独区分，提示文案不一样 */
sealed interface ImeInstallResult {
    data object Ok : ImeInstallResult

    /** 装好了，但电视不让 shell 改默认，需要用户自己去设置里选 */
    data object InstalledNotDefault : ImeInstallResult

    data class Failed(val message: String) : ImeInstallResult
}
