package com.tvinstaller.adb

import dadb.Dadb
import dadb.InstallResult
import dadb.UninstallResult
import java.io.File

/** 安装结果 */
sealed interface InstallOutcome {
    data class Success(val packageName: String) : InstallOutcome
    /** 签名不一致：需确认卸载后重装 */
    data class SignatureConflict(val message: String) : InstallOutcome
    data class Failure(val message: String) : InstallOutcome
}

/** APK 安装流程：install -r -d，失败分类，签名冲突卸载重装 */
object Installer {

    /** 执行安装（-r 覆盖 -d 允许降级） */
    suspend fun install(
        dadb: Dadb,
        apkFile: File,
        packageName: String,
        onStage: (String) -> Unit,
    ): InstallOutcome {
        onStage("正在推送并安装…")
        val result = try {
            dadb.install(apkFile, "-r", "-d")
        } catch (e: Exception) {
            return InstallOutcome.Failure(e.message ?: "安装过程连接中断")
        }
        return when (result) {
            is InstallResult.Success -> InstallOutcome.Success(packageName)
            is InstallResult.Failure -> classify(result.reason)
        }
    }

    /** 签名冲突路径：卸载旧版后重新安装 */
    suspend fun reinstallAfterUninstall(
        dadb: Dadb,
        apkFile: File,
        packageName: String,
        onStage: (String) -> Unit,
    ): InstallOutcome {
        onStage("正在卸载旧版本…")
        val uninstall = try {
            dadb.uninstall(packageName)
        } catch (e: Exception) {
            return InstallOutcome.Failure("卸载失败：${e.message}")
        }
        if (uninstall !is UninstallResult.Success) {
            val reason = (uninstall as? UninstallResult.Failure)?.reason ?: "未知原因"
            return InstallOutcome.Failure("卸载失败：$reason")
        }
        return install(dadb, apkFile, packageName, onStage)
    }

    private fun classify(message: String): InstallOutcome {
        val msg = message.lowercase()
        return when {
            msg.contains("update_incompatible") ||
                msg.contains("signatures do not match") ||
                msg.contains("signature") && msg.contains("inconsistent") -> {
                InstallOutcome.SignatureConflict(message)
            }
            else -> InstallOutcome.Failure(message)
        }
    }

    /** 从 APK 文件解析包名（尽力而为，失败返回空） */
    private fun extractPackageName(apkFile: File): String = ""
}
