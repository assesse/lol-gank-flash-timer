package com.duorank.gankflashtimer.domain

import kotlin.math.sqrt

data class CompletedUtterance(
    val pcmSamples: ShortArray,
    val durationMs: Long
)

/**
 * Adaptive PC방 noise-floor Voice Activity Detector operating on 16 kHz mono 20 ms frames (320 samples).
 * - Continuously tracks ambient PC방 background noise floor when not speaking.
 * - Requires sustained speech onset (5 consecutive 20 ms frames = 100 ms) so short mechanical keyboard/mouse
 *   clicks (< 60 ms) never trigger capture.
 * - Maintains a 500 ms circular pre-roll buffer so the first syllable ("이즈...", "정글...") is never clipped.
 */
class AdaptiveSpeechDetector(
    private val sampleRate: Int = SAMPLE_RATE,
    private val frameSize: Int = FRAME_SIZE
) {
    private val preRollFrames = ArrayDeque<ShortArray>(PRE_ROLL_FRAME_COUNT + 1)
    private val capturedSamples = ArrayList<Short>(sampleRate * 4)

    var noiseFloorRms: Double = 320.0
        private set

    var isSpeaking: Boolean = false
        private set

    var lastDropWasTooShort: Boolean = false
        private set

    private var onsetStreak = 0
    private var quietStreak = 0
    private var activeSpeechFrames = 0
    private var totalSpeechFrames = 0

    fun reset() {
        preRollFrames.clear()
        capturedSamples.clear()
        isSpeaking = false
        onsetStreak = 0
        quietStreak = 0
        activeSpeechFrames = 0
        totalSpeechFrames = 0
    }

    fun processFrame(frame: ShortArray): CompletedUtterance? {
        if (frame.isEmpty()) return null
        val rms = computeRms(frame)
        val onsetThreshold = maxOf(MIN_ONSET_RMS, noiseFloorRms * ONSET_MULTIPLIER)
        val sustainThreshold = maxOf(MIN_SUSTAIN_RMS, noiseFloorRms * SUSTAIN_MULTIPLIER)

        if (!isSpeaking) {
            pushPreRoll(frame)

            if (rms >= onsetThreshold) {
                onsetStreak++
                if (onsetStreak >= ONSET_CONSECUTIVE_FRAMES) {
                    isSpeaking = true
                    lastDropWasTooShort = false
                    quietStreak = 0
                    activeSpeechFrames = onsetStreak
                    totalSpeechFrames = preRollFrames.size
                    capturedSamples.clear()
                    for (preFrame in preRollFrames) {
                        for (s in preFrame) capturedSamples.add(s)
                    }
                }
            } else {
                onsetStreak = 0
                // Adapt noise floor slowly only during quiet/ambient background frames
                noiseFloorRms = (noiseFloorRms * 0.94 + rms * 0.06).coerceIn(150.0, 4500.0)
            }
            return null
        }

        // Currently inside speech segment
        for (s in frame) capturedSamples.add(s)
        totalSpeechFrames++

        if (rms >= sustainThreshold) {
            activeSpeechFrames++
            quietStreak = 0
        } else {
            quietStreak++
        }

        val reachedEnd = quietStreak >= END_SILENCE_FRAMES || totalSpeechFrames >= MAX_CAPTURE_FRAMES
        if (!reachedEnd) return null

        val valid = activeSpeechFrames >= MIN_ACTIVE_SPEECH_FRAMES
        lastDropWasTooShort = !valid
        val out = if (valid) {
            val arr = ShortArray(capturedSamples.size) { capturedSamples[it] }
            val durationMs = (arr.size * 1000L) / sampleRate
            CompletedUtterance(pcmSamples = arr, durationMs = durationMs)
        } else {
            null
        }

        reset()
        return out
    }

    private fun pushPreRoll(frame: ShortArray) {
        if (preRollFrames.size >= PRE_ROLL_FRAME_COUNT) {
            preRollFrames.removeFirst()
        }
        preRollFrames.addLast(frame.copyOf())
    }

    private fun computeRms(samples: ShortArray): Double {
        var sumSq = 0.0
        for (s in samples) {
            val d = s.toDouble()
            sumSq += d * d
        }
        return sqrt(sumSq / samples.size.coerceAtLeast(1))
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME_SIZE = 320 // 20 ms at 16 kHz

        private const val PRE_ROLL_FRAME_COUNT = 25 // 500 ms
        private const val ONSET_CONSECUTIVE_FRAMES = 4 // 80 ms sustained onset (ignores <60ms keyboard clicks)
        private const val END_SILENCE_FRAMES = 18 // 360 ms silence tail
        private const val MAX_CAPTURE_FRAMES = 200 // 4.0 s max single command clip
        private const val MIN_ACTIVE_SPEECH_FRAMES = 11 // 220 ms active speech minimum (captures quick "정글 노플", filters brief noise)

        private const val MIN_ONSET_RMS = 850.0
        private const val MIN_SUSTAIN_RMS = 340.0
        private const val ONSET_MULTIPLIER = 2.45
        private const val SUSTAIN_MULTIPLIER = 1.35
    }
}
