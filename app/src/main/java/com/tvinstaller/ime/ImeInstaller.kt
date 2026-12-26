package com.tvinstaller.ime

import android.content.Context
import dadb.Dadb

/**
 * 「让电视用上卡喵输入法」这件事只有一份实现。
 *
 * 遥控页那一栏（点它 = 装/切）和安装页里「安装卡喵输入法」那一行原来是各写一遍：
 * 分支顺序不同、文案已经分叉（一边说「已装好」，一边说「已装好并设为默认」；
 * 「装上了但电视不让改默认」的提示也是两句话）。收成一处之后，
 * UI 只负责把结果翻译成自己那套状态，不再各自决定要不要推包。
 */
object ImeInstaller {

    sealed interface Result {
        /** 卡喵现在就是电视的默认输入法（刚装好，或本来就在、只是切了一下） */
        data object Ready : Result

        /** 装好了，但电视 ROM 不让 shell 改默认，得用户自己去电视设置里选 */
        data object NeedManualSwitch : Result

        data class Failed(val message: String) : Result
    }

    /**
     * 按当前 [presence] 决定这次要干什么：
     * - 已经装了、只是不是默认 → **只切默认**，不推包（省一次几十 MB 的传输）
     * - 没装 / 状态不明 → 推内置包，再设默认
     *
     * [onStage] 只会在真的要动手时被调用（切默认也会调，进度条不会干等着）。
     */
    suspend fun ensure(
        context: Context,
        dadb: Dadb,
        presence: ImePresence?,
        onStage: (String) -> Unit,
    ): Result {
        if (presence is ImePresence.Installed && !presence.isDefault) {
            onStage("正在设成默认输入法…")
            return if (ImePack.setDefault(dadb)) Result.Ready else Result.NeedManualSwitch
        }
        return when (val r = ImePack.install(context, dadb, onStage)) {
            is ImeInstallResult.Ok -> Result.Ready
            is ImeInstallResult.InstalledNotDefault -> Result.NeedManualSwitch
            is ImeInstallResult.Failed -> Result.Failed(r.message)
        }
    }
}
