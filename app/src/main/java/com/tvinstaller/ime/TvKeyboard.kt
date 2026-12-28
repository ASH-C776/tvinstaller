package com.tvinstaller.ime

import com.tvinstaller.util.Diag
import dadb.Dadb

/**
 * 电视端软键盘此刻「弹没弹」。
 *
 * 这个信号**只用于发送前的一次临时校验**：告诉用户「电视那边可能没有输入框焦点」，
 * 绝不参与输入条常驻配色（绿/红只看装没装、是不是默认、配没配对三项能力），
 * 也不常驻轮询 —— 每次准备发送时问一遍就丢。
 */
enum class TvKeyboardState {
    /** 电视软键盘正显示 */
    Shown,

    /** 电视软键盘没显示，且那边确实没有可写的输入连接（多半没框焦点） */
    Hidden,

    /** 读不到 / 拿不准，不下结论 */
    Unknown,
}

/**
 * 读电视输入法服务的运行态。
 *
 * 走 `dumpsys input_method`（一次 shell 往返，调用方负责放到 IO 线程）：
 * 优先信 `mInputShown`，`mIsInputViewShown` / `mShowRequested` 只是不同 ROM 的变体，仅作兜底。
 *
 * `mInputShown=false` 不直接等于「没框」：有的场景框还在、只是输入法窗口没画出来，手机照样能写进去。
 * 所以再看一眼 `mServedInputConnection`——有活的输入连接就说明框在（报 [TvKeyboardState.Unknown]，
 * 不乱提示）；连接是 null 才敢说「没焦点」。两个字段都读不到同样报 Unknown，宁可不说也不猜。
 */
object TvKeyboard {

    suspend fun probe(dadb: Dadb): TvKeyboardState {
        val out = runCatching { dadb.shell("dumpsys input_method").output }
            .onFailure { Diag.w("ime.kb/probe", it) }
            .getOrNull()
            ?: return TvKeyboardState.Unknown
        if (out.isBlank()) return TvKeyboardState.Unknown

        // 主字段优先，变体只在前者不存在时兜底
        val shown = PATTERNS.firstNotNullOfOrNull { re ->
            re.find(out)?.groupValues?.getOrNull(1)
        } ?: return TvKeyboardState.Unknown
        if (shown == "true") return TvKeyboardState.Shown

        // mInputShown=false：还要确认那边真的没有活的输入连接
        return when (servedConnection(out)) {
            false -> TvKeyboardState.Hidden
            true, null -> TvKeyboardState.Unknown
        }
    }

    /**
     * 有没有活的输入连接：true=有、false=明确是 null、null=这个字段没出现在 dump 里。
     */
    private fun servedConnection(out: String): Boolean? {
        val m = SERVED_CONNECTION.find(out) ?: return null
        val v = m.groupValues[1].trim()
        return !(v.isEmpty() || v.equals("null", ignoreCase = true))
    }

    /** 主字段在第一位：`mInputShown=true`；其余是同义字段的不同 ROM 写法 */
    private val PATTERNS = listOf(
        Regex("""mInputShown\s*=\s*(true|false)"""),
        Regex("""mIsInputViewShown\s*=\s*(true|false)"""),
        Regex("""mShowRequested\s*=\s*(true|false)"""),
        Regex("""mIsInputMethodShown\s*=\s*(true|false)"""),
    )

    /** `mServedInputConnection=null` 或 `mServedInputConnection=android.view.inputmethod.InputConnectionImpl@1a2b` */
    private val SERVED_CONNECTION = Regex("""mServedInputConnection\s*=\s*(\S*)""")
}
