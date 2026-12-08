package com.duorank.gankflashtimer.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.duorank.gankflashtimer.domain.AlertMode

class AlertController(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private var toneGenerator: ToneGenerator? = runCatching {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 88)
    }.getOrNull()

    fun triggerGankDangerAlert(mode: AlertMode) {
        if (mode == AlertMode.VISUAL_ONLY) return
        vibratePattern(longArrayOf(0, 170, 80, 210))
        if (mode == AlertMode.SOUND_VIBRATE) {
            runCatching {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 260)
            }
        }
    }

    fun triggerFlashUpAlert(mode: AlertMode) {
        if (mode == AlertMode.VISUAL_ONLY) return
        vibratePattern(longArrayOf(0, 70))
        if (mode == AlertMode.SOUND_VIBRATE) {
            runCatching {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 120)
            }
        }
    }

    private fun vibratePattern(pattern: LongArray) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            vib.vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
    }

    fun release() {
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}
