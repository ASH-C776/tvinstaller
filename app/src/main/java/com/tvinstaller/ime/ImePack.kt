package com.tvinstaller.ime

import android.content.Context
import com.tvinstaller.adb.InstallOutcome
import com.tvinstaller.adb.Installer
import com.tvinstaller.util.Diag
import dadb.Dadb
import kotlinx.coroutines.delay
import java.io.File

/** 电视上卡喵输入法的安装情况，见 ImePresence.kt */

/**
 * 内置的「卡喵输入法」安装包：APK 直接打在助手 assets 里，
 * 用户点一下就能装到电视并设为默认，不用自己去电视里翻文件。
 *
 * 注意：assets 里的 apk 是构建时拷进来的快照，输入法改版后要重新拷贝一次。
 */
object ImePack {
    const val PKG = "com.maomao.ime.tv"
    const val COMPONENT = "com.maomao.ime.tv/.MaomaoImeService"
    const val ASSET = "maomao-ime.apk"

    /** 装了但没启用/不是默认时，用户点一下要给出的提示（电视 ROM 限制 shell 改默认时才用得上） */
    const val MANUAL_TIP = "请到电视设置选卡喵输入法"

    /** 查电视上有没有装、是不是默认。连接异常时返回 null（当作没查成功） */
    suspend fun probe(dadb: Dadb): ImePresence? {
        val listed = runCatching { dadb.shell("pm list packages $PKG").output }
            .onFailure { Diag.w("ime.probe/list", it) }
            .getOrNull()
            ?: return null
        if (!listed.contains("package:$PKG")) return ImePresence.Missing
        val current = currentImeId(dadb) ?: return null
        val isDefault = current.startsWith(PKG)
        return ImePresence.Installed(isDefault = isDefault, currentLabel = labelOf(current))
    }

    /** 电视此刻的默认输入法 id，例如 `com.sogou.inputmethod.iot/com.sogou.iot.SogouInputMethodService` */
    private suspend fun currentImeId(dadb: Dadb): String? =
        runCatching { dadb.shell("settings get secure default_input_method").output }
            .onFailure { Diag.w("ime.probe/default", it) }
            .getOrNull()?.trim()

    /**
     * 把输入法 id 翻成提示文案里能看的名字。
     *
     * 这里是「id 前缀 → 友好名」的本地映射表，名字本身是写死的，但**用哪个名字取决于
     * 电视实时报上来的 id**，不存在固定显示某一家的可能。
     * 表里没有的输入法一律降级成组件里的包名（`com.foo.ime`），不编造名字。
     */
    fun labelOf(id: String): String {
        val clean = id.trim()
        if (clean.isBlank()) return "其他输入法"
        val table = listOf(
            PKG to "卡喵输入法",
            "com.sogou" to "搜狗输入法",
            "com.sohu" to "搜狗输入法",
            "com.baidu" to "百度输入法",
            "com.iflytek" to "讯飞输入法",
            "com.google" to "Google 输入法",
        )
        table.firstOrNull { (prefix, _) -> clean.startsWith(prefix) }?.let { return it.second }
        // 认不出友好名：给真实包名（id 形如 包名/服务类名），比「其他输入法」有用且不虚构
        return clean.substringBefore('/').ifBlank { clean }
    }

    /** 只把默认输入法切成卡喵（已安装时用），不重装、不推包。
     * 成功返回 true。
     */
    suspend fun setDefault(dadb: Dadb): Boolean {
        repeat(3) { attempt ->
            runCatching { dadb.shell("ime enable $COMPONENT") }
                .onFailure { Diag.w("ime.setDefault/enable#${attempt + 1}", it) }
            val r = runCatching { dadb.shell("ime set $COMPONENT") }
                .onFailure { Diag.w("ime.setDefault/set#${attempt + 1}", it) }
                .getOrNull()
            val text = (r?.allOutput ?: "").lowercase()
            val accepted = r != null && r.exitCode == 0 &&
                !text.contains("unknown input method") &&
                !text.contains("cannot be selected") &&
                !text.contains("error")
            // 以系统里真正生效的值为准，别只看命令回声
            val current = runCatching { dadb.shell("settings get secure default_input_method").output }
                .getOrNull().orEmpty().trim()
            if (current.startsWith(PKG)) {
                if (attempt > 0) Diag.w("ime.setDefault", "生效于第 ${attempt + 1} 轮")
                return true
            }
            // 没生效：把命令回声与当前值一起留下，才能分清「shell 没权限改默认」与「组件不认识」
            Diag.shellFail(
                "ime.setDefault#${attempt + 1}",
                r?.exitCode ?: -1,
                r?.allOutput,
            )
            Diag.w("ime.setDefault#${attempt + 1}", "current=${current.ifBlank { "(空)" }} accepted=$accepted")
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
            return ImeInstallResult.Failed("内置安装包读取失败，请重新安装卡喵TV助手")
        }

        onStage("正在安装卡喵输入法…")
        when (val outcome = Installer.install(dadb, apk, PKG, onStage)) {
            is InstallOutcome.Success -> Unit
            is InstallOutcome.SignatureConflict -> {
                return ImeInstallResult.Failed("电视上已有不同签名的卡喵输入法，请先在电视上卸载它")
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
