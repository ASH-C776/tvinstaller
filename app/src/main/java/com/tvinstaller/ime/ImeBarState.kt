package com.tvinstaller.ime

/**
 * 输入条要显示的「阶段」。
 *
 * 这里刻意不是 1:1 映射 socket 状态 —— 用户想知道的是「现在卡在哪一步、我该做什么」，
 * 而不是 `Socket closed` 这种实现细节。
 *
 * 判断顺序（先卡在前面的先显示）：有没有配电视 → ADB 通不通 → 装没装 → 是不是默认 → 要不要配对 → 链路。
 */
enum class ImeStage {
    /** 设置里还没有电视 IP */
    NoIp,

    /** ADB 连不上（没开机 / 不在同一 Wi-Fi / 刚断线） */
    AdbDown,

    /** 电视上没装卡喵输入法 */
    NotInstalled,

    /** 装了，但电视当前默认输入法不是它 */
    NotDefault,

    /** 装了也是默认，但手机还没配对（电视面板上有 6 位码） */
    Unpaired,

    /** 配对过，链路断了正在重连，或者状态暂时查不到 */
    Reconnecting,

    /** 链路通，但电视上没有聚焦的输入框，写了没人接 */
    NoField,

    /** 一切就绪 */
    Ready,

    /** 正在执行某个动作（装包 / 切默认），文案由动作方给 */
    Busy,
    ;

    /** 能在手机上打字。NoField 也允许：字可能写不进去，但电视上点一下输入框就恢复 */
    val canType: Boolean get() = this == Ready || this == NoField

    /** 点一下就能自己解决，不用用户跑别处 */
    val actionable: Boolean
        get() = this == NotDefault || this == Unpaired || this == Reconnecting ||
            this == AdbDown || this == NotInstalled || this == NoIp
}

data class ImeBarState(val stage: ImeStage, val text: String)

/**
 * 把所有输入信号揉成一个「该显示什么」的结果。
 * 文案都放在这里，改字只改这一处。
 */
fun imeBarState(
    hasIp: Boolean,
    adbConnected: Boolean,
    adbConnecting: Boolean,
    presence: ImePresence?,
    probing: Boolean,
    installing: Boolean,
    installStage: String,
    link: ImeLinkState,
    fieldMissing: Boolean,
): ImeBarState {
    // 动作优先：正在装/正在查的时候，别让用户看到「连不到」这种结论
    if (installing) return ImeBarState(ImeStage.Busy, installStage.ifBlank { "正在安装卡喵输入法…" })
    if (probing) return ImeBarState(ImeStage.Busy, "正在检查电视输入法…")

    if (!hasIp) return ImeBarState(ImeStage.NoIp, "先在设置里添加电视 IP")
    if (adbConnecting) return ImeBarState(ImeStage.AdbDown, "正在连接电视…")
    if (!adbConnected) {
        return ImeBarState(ImeStage.AdbDown, "连不到电视 · 检查同一 Wi-Fi、电视是否开机")
    }

    when (presence) {
        ImePresence.Missing -> return ImeBarState(ImeStage.NotInstalled, "电视上还没装卡喵输入法")
        is ImePresence.Installed -> if (!presence.isDefault) {
            val who = presence.currentLabel.ifBlank { "其他输入法" }
            return ImeBarState(ImeStage.NotDefault, "电视现在用的是「$who」· 点一下切回卡喵")
        }
        // 查不到就别下结论：宁可说不知道，也别误报成「不是默认」
        null -> return ImeBarState(ImeStage.Reconnecting, "暂时读不到电视输入法状态 · 点一下重试")
    }

    return when (link) {
        is ImeLinkState.NeedPair ->
            if (link.boundElsewhere) {
                // 电视已经绑着某台手机：不是"第一次配"，是这台手机的令牌丢了/被顶了。
                // 电视端在收到这次失败后会临时把配对码亮出来，所以提示要指向"看面板"
                ImeBarState(ImeStage.Unpaired, "电视没认出这台手机 · 面板上已显示配对码")
            } else {
                ImeBarState(ImeStage.Unpaired, "需要配对 · 电视面板上有 6 位码")
            }
        ImeLinkState.Connecting -> ImeBarState(ImeStage.Reconnecting, "正在连接电视输入…")
        is ImeLinkState.Failed -> ImeBarState(ImeStage.Reconnecting, "电视输入断开 · 正在重连…")
        is ImeLinkState.Connected ->
            if (fieldMissing) ImeBarState(ImeStage.NoField, "在电视上点一下输入框再回来")
            else ImeBarState(ImeStage.Ready, "在电视上打字")
        ImeLinkState.Idle -> ImeBarState(ImeStage.Reconnecting, "点击启用电视文字输入")
    }
}
