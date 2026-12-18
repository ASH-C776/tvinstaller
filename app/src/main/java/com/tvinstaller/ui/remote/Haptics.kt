package com.tvinstaller.ui.remote

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * 遥控手势的触觉反馈。
 *
 * Compose 的 HapticFeedbackType 只有两档强度，无法区分「单击确认」和「吸附锁定」，
 * 所以直接走 Vibrator，用 amplitude 分级。
 *
 * 强度分级（与设计稿一致）：
 *  - [tick]    12ms / 60   单击确认、单格方向、回死区
 *  - [step]    9ms / 55    音量拖动期间每格一次
 *  - [bump]    15ms / 110  方向吸附锁定、换方向
 *  - [unlock]  28ms / 170  进入方向模式
 *  - [arm]     20ms / 130  主页键拖到返回/菜单阈值
 *  - [done]    35ms / 150  截屏完成
 *  - [power]   45ms+30ms   关机键长按满、真正发出关机
 *  - [fail]    双短震       发送失败、未连接
 *
 * 连发期间不震动：每 120ms 震一次会让手麻木，反馈全部交给视觉。
 */
object Haptics {

    private var vibrator: Vibrator? = null

    /**
     * 力度档位：0 = 小（历史手感，默认）、1 = 中、2 = 大。
     * 只放大振幅、不改时长——时长变了节奏感就散了，用户感知的「重」主要来自振幅。
     */
    @Volatile
    var level: Int = 0
        set(value) {
            field = value.coerceIn(0, 2)
        }

    /** 振幅增益：小 1.0、中 1.22、大 1.45（中/大只是「比小大一点」，不做夸张档） */
    private val gain: Float
        get() = when (level) {
            1 -> 1.22f
            2 -> 1.45f
            else -> 1f
        }

    fun init(context: Context) {
        if (vibrator != null) return
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun one(ms: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val amp = (amplitude * gain).toInt()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, amp.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        }
    }

    private fun pattern(timings: LongArray, amplitudes: IntArray) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val scaled = IntArray(amplitudes.size) { i -> (amplitudes[i] * gain).toInt().coerceIn(0, 255) }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createWaveform(timings, scaled, -1))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(timings, -1)
            }
        }
    }

    fun tick() = one(12, 60)

    /** 音量拖动：极轻一记，跟 150ms 的调音节奏走，长时间拖也不麻手 */
    fun step() = one(9, 55)

    fun bump() = one(15, 110)

    fun unlock() = one(28, 170)

    fun arm() = one(20, 130)

    fun done() = one(35, 150)

    /** 关机键长按满：重震一下再补一记短震，明确「已经发出去了」 */
    fun power() = pattern(longArrayOf(0, 45, 55, 30), intArrayOf(0, 255, 0, 190))

    /** 双短震：失败专用，静默失败是最糟糕的体验 */
    fun fail() = pattern(longArrayOf(0, 20, 60, 20), intArrayOf(0, 200, 0, 200))
}
