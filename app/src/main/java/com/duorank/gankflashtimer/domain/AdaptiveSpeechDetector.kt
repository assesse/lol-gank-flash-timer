package com.duorank.gankflashtimer.domain

import kotlin.math.sqrt

enum class VoiceSensitivity(
    val labelKo: String,
    val minOnsetRms: Double,
    val minSustainRms: Double,
    val onsetMultiplier: Double,
    val sustainMultiplier: Double,
    val minActiveSpeechFrames: Int,
    val minClipRms: Double,
    val minLoudFrameRms: Double,
    val minLoudFrames: Int,
    val minPeakToFloorRatio: Double
) {
    HIGH(
        labelKo = "민감",
        minOnsetRms = 260.0,
        minSustainRms = 140.0,
        onsetMultiplier = 1.65,
        sustainMultiplier = 1.18,
        minActiveSpeechFrames = 6,
        minClipRms = 170.0,
        minLoudFrameRms = 260.0,
        minLoudFrames = 4,
        minPeakToFloorRatio = 1.35
    ),
    BALANCED(
        labelKo = "표준",
        minOnsetRms = 900.0,
        minSustainRms = 420.0,
        onsetMultiplier = 2.25,
        sustainMultiplier = 1.40,
        minActiveSpeechFrames = 9,
        minClipRms = 580.0,
        minLoudFrameRms = 900.0,
        minLoudFrames = 6,
        minPeakToFloorRatio = 1.85
    ),
    STRICT(
        labelKo = "엄격(PC방)",
        minOnsetRms = 1200.0,
        minSustainRms = 600.0,
        onsetMultiplier = 2.50,
        sustainMultiplier = 1.55,
        minActiveSpeechFrames = 11,
        minClipRms = 850.0,
        minLoudFrameRms = 1150.0,
        minLoudFrames = 8,
        minPeakToFloorRatio = 2.10
    )
}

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

    fun processFrame(
        frame: ShortArray,
        sensitivity: VoiceSensitivity = VoiceSensitivity.BALANCED
    ): CompletedUtterance? {
        if (frame.isEmpty()) return null
        val rms = computeRms(frame)
        val onsetThreshold = maxOf(sensitivity.minOnsetRms, noiseFloorRms * sensitivity.onsetMultiplier)
        val sustainThreshold = maxOf(sensitivity.minSustainRms, noiseFloorRms * sensitivity.sustainMultiplier)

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
                val minFloor = if (sensitivity == VoiceSensitivity.HIGH) 80.0 else 150.0
                noiseFloorRms = (noiseFloorRms * 0.94 + rms * 0.06).coerceIn(minFloor, 4500.0)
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

        val valid = activeSpeechFrames >= sensitivity.minActiveSpeechFrames
        val arr = if (valid) ShortArray(capturedSamples.size) { capturedSamples[it] } else null
        val qualityPassed = arr != null && passesPostCaptureQualityGate(arr, noiseFloorRms, sensitivity)
        lastDropWasTooShort = !(valid && qualityPassed)
        val out = if (arr != null && qualityPassed) {
            val durationMs = (arr.size * 1000L) / sampleRate
            CompletedUtterance(pcmSamples = arr, durationMs = durationMs)
        } else {
            null
        }

        reset()
        return out
    }

    private fun passesPostCaptureQualityGate(
        samples: ShortArray,
        noiseFloorRms: Double,
        sensitivity: VoiceSensitivity
    ): Boolean {
        if (samples.size < frameSize * sensitivity.minLoudFrames) return false
        val clipRms = computeRms(samples)
        if (clipRms < sensitivity.minClipRms) return false

        val loudMult = if (sensitivity == VoiceSensitivity.HIGH) 1.40 else LOUD_FRAME_NOISE_MULT
        val minFloor = if (sensitivity == VoiceSensitivity.HIGH) 80.0 else 150.0
        val loudFrameThreshold = maxOf(sensitivity.minLoudFrameRms, noiseFloorRms * loudMult)
        var maxFrameRms = 0.0
        var loudFrames = 0
        var loudZcrSum = 0.0
        var pos = 0
        while (pos + frameSize <= samples.size) {
            var sumSq = 0.0
            var zc = 0
            var prev = samples[pos]
            for (k in 0 until frameSize) {
                val s = samples[pos + k]
                val d = s.toDouble()
                sumSq += d * d
                if (k > 0 && ((s >= 0) != (prev >= 0))) {
                    zc++
                }
                prev = s
            }
            val fRms = sqrt(sumSq / frameSize)
            if (fRms > maxFrameRms) maxFrameRms = fRms
            if (fRms >= loudFrameThreshold) {
                loudFrames++
                loudZcrSum += zc.toDouble() / frameSize.toDouble()
            }
            pos += frameSize
        }
        if (loudFrames < sensitivity.minLoudFrames) return false
        val peakToFloor = maxFrameRms / noiseFloorRms.coerceAtLeast(minFloor)
        if (peakToFloor < sensitivity.minPeakToFloorRatio) return false
        val avgLoudZcr = loudZcrSum / loudFrames.toDouble()
        return avgLoudZcr >= MIN_LOUD_ZCR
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

        private const val LOUD_FRAME_NOISE_MULT = 1.75
        private const val MIN_LOUD_ZCR = 0.045
    }
}
