package com.tvinstaller.ui.remote

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * 遥控手势的触觉反馈（整模块唯一入口）。
 *
 * ── 三类语汇（按「用户理解发生了什么」分，不按控件分）──
 *  A 掠过 step   点/滑过程中的最小一步：音量每格、方向解绑、连发每一发
 *  B 确认 tick   点了一下、生效了：方向单击、OK、主页轻点、列表项
 *  C 锁定 bump   到位/换向：方向吸附、音量起手与换向、静音、主页拖到阈值
 *  D 模式 unlock 进入另一状态：长按进方向模式
 *  E 结果        完成 / 关机 / 失败
 *
 * ── 两条物理事实（之前「有时有、有时没有」的真因）──
 *  1. 马达起振要时间。低于 [MinPulseMs]≈16ms 的请求，线性马达根本转不起来，
 *     系统照样记一条 played，但手上是空的 —— 之前把脉冲压到 8ms「更清脆」，
 *     结果就是彻底没手感。这里所有脉冲都抬到 16ms 以上。
 *  2. 同一次再调 vibrate 会取消上一记。间隔太短的请求会把前一记掐断，
 *     所以用 [busyUntil] 做播放窗口：窗口内的弱请求直接丢，更强的可抢占。
 *
 * ── 触发原则 ──
 *  震动在手势判定成立的那一刻立刻发出，不等网络。ADB 一次 keyEvent 要几十毫秒，
 *  等「发送成功」再震等于把反馈交给网络，失败了就一点声音都没有。
 *
 * ── 力度 ──
 *  5 档（0~4）只乘振幅倍率，不改时长与间隔，保证同一档内所有类别手感统一。
 */
object Haptics {

    /** 马达起振下限：短于这个时长的请求会被硬件吞掉，等于没震 */
    private const val MinPulseMs = 16L

    private var vibrator: Vibrator? = null

    /** 应用级 Context：任何一个入口忘了 init，第一次调用时也能自愈 */
    private var appContext: Context? = null

    /** 上一记预计结束的时刻；期间到达的请求会被丢弃，避免二次 vibrate 掐断前一记 */
    @Volatile
    private var busyUntil: Long = 0L

    /** 上一记的振幅：更强的请求允许抢占（弱的那记本来就快结束了），更弱的直接丢 */
    @Volatile
    private var busyAmp: Int = 0

    /** 力度档位：0~4 共 5 档，0 最轻、4 最强，默认 2 */
    @Volatile
    var level: Int = 2
        set(value) {
            field = value.coerceIn(0, 4)
        }

    /**
     * 振幅倍率：0 档 0.70 → 4 档 1.00，每档 +7.5%。
     *
     * 关键点：4 档必须等于「满量程 1.0」，不能往上冲。之前用 1.0→1.45 递增，
     * 而基础振幅本来就在 210~255，乘完全被截到 255，五档实际一模一样 —— 这就是
     * 「拖动条调了没反应」的原因。现在以最强为基准往回让，档位才有分辨力。
     */
    private val gain: Float
        get() = 0.70f + level * 0.075f

    fun init(context: Context) {
        appContext = context.applicationContext
        if (vibrator != null) return
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    /** 取振动器；没 init 过就用缓存的 Context 自愈一次，避免「静默的 null」 */
    private fun device(): Vibrator? {
        vibrator?.let { return it }
        appContext?.let { init(it) }
        return vibrator
    }

    /** 抢占播放窗口：拿到返回 true，被上一记占着返回 false；更强的一记可以打断正在播的弱记 */
    private fun occupy(totalMs: Long, amp: Int): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now < busyUntil && amp <= busyAmp) return false
        busyUntil = now + totalMs
        busyAmp = amp
        return true
    }

    private fun one(ms: Long, amplitude: Int) {
        val v = device() ?: return
        if (!v.hasVibrator()) return
        val dur = ms.coerceAtLeast(MinPulseMs)
        val amp = (amplitude * gain).toInt().coerceIn(1, 255)
        if (!occupy(dur, amp)) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(dur, amp))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(dur)
            }
        }
    }

    /** timings/amplitudes 成对给出；每段脉冲都抬到 [MinPulseMs]，静默段保持原样 */
    private fun pattern(timings: LongArray, amplitudes: IntArray) {
        val v = device() ?: return
        if (!v.hasVibrator()) return
        val t = LongArray(timings.size) { i ->
            if (amplitudes[i] <= 0) timings[i] else timings[i].coerceAtLeast(MinPulseMs)
        }
        val scaled = IntArray(amplitudes.size) { i ->
            if (amplitudes[i] <= 0) 0 else (amplitudes[i] * gain).toInt().coerceIn(1, 255)
        }
        if (!occupy(t.sum(), scaled.maxOrNull() ?: 0)) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createWaveform(t, scaled, -1))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(t, -1)
            }
        }
    }

        /** 上一次「重记」（bump/tick/unlock/done/power）落下的时刻：轻记要让路，避免两记互相掐断 */
    @Volatile
    private var lastStrongAt: Long = 0L

    /** 一次重记之后，[StrongHoldMs] 之内的轻记直接丢弃：同一次动作里只留一记清晰的，不叠成糊音 */
    private const val StrongHoldMs = 130L

    private fun markStrong() {
        lastStrongAt = SystemClock.elapsedRealtime()
    }

    /* ---------------- A 掠过 ---------------- */

    /** 最小一步：音量每格、方向解绑、连发每一发 */
    fun step() {
        if (SystemClock.elapsedRealtime() - lastStrongAt < StrongHoldMs) return
        one(20, 150)
    }

    /** 「松开了 / 取消了」：两记很轻的点 */
    fun cancel() = pattern(longArrayOf(0, 18, 50, 18), intArrayOf(0, 130, 0, 95))

    /* ---------------- B 确认 ---------------- */

    /** 点了一下、生效了：方向单击、OK、按钮、主页轻点 */
    fun tick() { markStrong(); one(26, 210) }

    /* ---------------- C 锁定 ---------------- */

    /** 吸附/切换到位：方向锁定、音量起手与换向、静音、主页拖到阈值 */
    fun bump() { markStrong(); one(32, 255) }

    /** 主页键拖到返回/菜单阈值，与方向锁定同一语汇 */
    fun arm() = bump()

    /* ---------------- D 模式 ---------------- */

    /** 进入另一状态：长按进方向模式。「踏·踏」，间隔 45ms */
    fun unlock() {
        markStrong()
        pattern(longArrayOf(0, 26, 45, 20), intArrayOf(0, 235, 0, 165))
    }

    /* ---------------- E 结果 ---------------- */

    /** 完成：中一记 + 轻一记收尾（隔 45ms） */
    fun done() {
        markStrong()
        pattern(longArrayOf(0, 24, 45, 20), intArrayOf(0, 200, 0, 130))
    }

    /** 关机键走满：全文最重的一记 */
    fun power() { markStrong(); one(45, 255) }

    /** 失败：两记等重硬击（隔 70ms） */
    fun fail() {
        markStrong()
        pattern(longArrayOf(0, 24, 70, 24), intArrayOf(0, 255, 0, 255))
    }
}
