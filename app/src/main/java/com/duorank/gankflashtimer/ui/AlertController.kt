package com.duorank.gankflashtimer.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.duorank.gankflashtimer.domain.AlertMode
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class NoteSpec(
    val freqHz: Double,
    val durationMs: Int,
    val gapAfterMs: Int = 0
)

class AlertController(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AlertAudioThread").apply { isDaemon = true }
    }

    fun isMediaVolumeAudible(): Boolean {
        val am = audioManager ?: return true
        return am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
    }

    fun triggerGankDangerAlert(mode: AlertMode) {
        if (mode == AlertMode.VISUAL_ONLY) return
        vibratePattern(longArrayOf(0, 180, 80, 220))
        if (mode == AlertMode.SOUND_VIBRATE) {
            playNotesAsync(
                listOf(
                    NoteSpec(880.0, 110, 45),
                    NoteSpec(1174.66, 110, 45),
                    NoteSpec(1396.91, 180, 0)
                )
            )
        }
    }

    fun triggerGankApproachingAlert(mode: AlertMode) {
        if (mode == AlertMode.VISUAL_ONLY) return
        vibratePattern(longArrayOf(0, 90))
        if (mode == AlertMode.SOUND_VIBRATE) {
            playNotesAsync(
                listOf(
                    NoteSpec(659.25, 90, 55),
                    NoteSpec(880.0, 120, 0)
                )
            )
        }
    }

    fun triggerFlashUpAlert(mode: AlertMode) {
        if (mode == AlertMode.VISUAL_ONLY) return
        vibratePattern(longArrayOf(0, 75))
        if (mode == AlertMode.SOUND_VIBRATE) {
            playNotesAsync(
                listOf(
                    NoteSpec(1046.50, 85, 45),
                    NoteSpec(1318.51, 140, 0)
                )
            )
        }
    }

    fun triggerUiConfirm(mode: AlertMode) {
        if (mode == AlertMode.VISUAL_ONLY) return
        vibratePattern(longArrayOf(0, 45))
        if (mode == AlertMode.SOUND_VIBRATE) {
            playNotesAsync(listOf(NoteSpec(987.77, 90, 0)))
        }
    }

    fun triggerTestAlert(mode: AlertMode): Boolean {
        val targetMode = if (mode == AlertMode.VISUAL_ONLY) AlertMode.SOUND_VIBRATE else mode
        triggerGankDangerAlert(targetMode)
        return isMediaVolumeAudible()
    }

    private fun playNotesAsync(notes: List<NoteSpec>) {
        if (executor.isShutdown) return
        executor.execute {
            runCatching {
                val samples = generatePcmSamples(notes, SAMPLE_RATE)
                if (samples.isEmpty()) return@execute

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val byteCount = samples.size * 2
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(byteCount)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                try {
                    track.write(samples, 0, samples.size)
                    track.play()
                    val totalMs = (samples.size * 1000L) / SAMPLE_RATE + 40L
                    Thread.sleep(totalMs)
                } finally {
                    runCatching { track.stop() }
                    track.release()
                }
            }
        }
    }

    private fun vibratePattern(pattern: LongArray) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            val effect = VibrationEffect.createWaveform(pattern, -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vib.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(effect)
            }
        }
    }

    fun release() {
        runCatching { executor.shutdownNow() }
    }

    companion object {
        const val SAMPLE_RATE = 44100

        /**
         * Pure PCM 16-bit mono waveform generator with raised-cosine fade-in/out envelope.
         */
        internal fun generatePcmSamples(
            notes: List<NoteSpec>,
            sampleRate: Int = SAMPLE_RATE
        ): ShortArray {
            if (notes.isEmpty()) return ShortArray(0)
            val totalSamples = notes.sumOf {
                ((it.durationMs * sampleRate) / 1000) + ((it.gapAfterMs * sampleRate) / 1000)
            }
            val out = ShortArray(totalSamples)
            var cursor = 0
            val fadeSamples = (sampleRate * 12) / 1000 // 12ms smooth envelope

            for (note in notes) {
                val noteSamples = (note.durationMs * sampleRate) / 1000
                val gapSamples = (note.gapAfterMs * sampleRate) / 1000
                val twoPiF = 2.0 * PI * note.freqHz

                for (i in 0 until noteSamples) {
                    val env = when {
                        i < fadeSamples -> 0.5 * (1.0 - cos(PI * i / fadeSamples))
                        i > noteSamples - fadeSamples -> {
                            val rem = noteSamples - 1 - i
                            0.5 * (1.0 - cos(PI * rem / fadeSamples))
                        }
                        else -> 1.0
                    }
                    // Fundamental + light 2nd harmonic for crisp phone speaker audibility
                    val t = i.toDouble() / sampleRate
                    val wave = 0.82 * sin(twoPiF * t) + 0.18 * sin(2.0 * twoPiF * t)
                    out[cursor + i] = (wave * env * 22000.0).roundToInt().toShort()
                }
                cursor += noteSamples + gapSamples
            }
            return out
        }
    }
}
