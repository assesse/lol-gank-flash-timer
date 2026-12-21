package com.duorank.gankflashtimer.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.duorank.gankflashtimer.domain.AdaptiveSpeechDetector
import com.duorank.gankflashtimer.domain.VoiceSensitivity
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Continuous 16 kHz mono AudioRecord listener backed by hardware NoiseSuppressor + AcousticEchoCanceler
 * and AdaptiveSpeechDetector. Designed specifically for noisy PC방 environments.
 */
class GeminiAudioRecorder(
    context: Context,
    private val isTtsSpeaking: () -> Boolean,
    private val sensitivityProvider: () -> VoiceSensitivity = { VoiceSensitivity.BALANCED },
    private val onStateChanged: (Boolean) -> Unit,
    private val onSpeechActiveChanged: (Boolean) -> Unit,
    private val onUtteranceCaptured: (ShortArray, Long) -> Unit,
    private val onSpeechTooShort: (() -> Unit)? = null,
    private val onError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private val pausedForTts = AtomicBoolean(false)

    private var workerThread: Thread? = null

    fun start() {
        if (running.get()) return
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            mainHandler.post {
                onStateChanged(false)
                onError("마이크 권한이 필요합니다.")
            }
            return
        }

        running.set(true)
        mainHandler.post { onStateChanged(true) }

        val thread = Thread({
            captureLoop()
        }, "GeminiAudioCaptureThread").apply {
            isDaemon = true
        }
        workerThread = thread
        thread.start()
    }

    fun setPausedForTts(paused: Boolean) {
        pausedForTts.set(paused)
        if (paused) {
            mainHandler.post { onSpeechActiveChanged(false) }
        }
    }

    fun stop() {
        running.set(false)
        workerThread?.interrupt()
        workerThread = null
        mainHandler.post {
            onSpeechActiveChanged(false)
            onStateChanged(false)
        }
    }

    fun destroy() {
        stop()
    }

    private fun captureLoop() {
        val sampleRate = AdaptiveSpeechDetector.SAMPLE_RATE
        val frameSize = AdaptiveSpeechDetector.FRAME_SIZE
        val minBufBytes = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(frameSize * 2 * 8)

        var recorder: AudioRecord? = null
        var noiseSuppressor: NoiseSuppressor? = null
        var echoCanceler: AcousticEchoCanceler? = null

        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBufBytes
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                throw IllegalStateException("마이크 초기화를 시작할 수 없습니다.")
            }

            var lastNsEnabled = (sensitivityProvider() != VoiceSensitivity.HIGH)
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = runCatching { NoiseSuppressor.create(recorder.audioSessionId) }
                    .getOrNull()
                    ?.apply { enabled = lastNsEnabled }
            }
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = runCatching { AcousticEchoCanceler.create(recorder.audioSessionId) }
                    .getOrNull()
                    ?.apply { enabled = true }
            }

            recorder.startRecording()

            val detector = AdaptiveSpeechDetector()
            val frame = ShortArray(frameSize)
            var lastSpeakingUi = false
            var speechStartElapsedMs = 0L

            while (running.get() && !Thread.currentThread().isInterrupted) {
                val read = recorder.read(frame, 0, frameSize)
                if (read <= 0) continue

                if (pausedForTts.get() || isTtsSpeaking()) {
                    detector.reset()
                    if (lastSpeakingUi) {
                        lastSpeakingUi = false
                        mainHandler.post { onSpeechActiveChanged(false) }
                    }
                    continue
                }

                val currentSens = sensitivityProvider()
                val shouldEnableNs = (currentSens != VoiceSensitivity.HIGH)
                if (shouldEnableNs != lastNsEnabled) {
                    lastNsEnabled = shouldEnableNs
                    runCatching { noiseSuppressor?.enabled = shouldEnableNs }
                }

                val slice = if (read == frameSize) frame else frame.copyOf(read)
                val wasSpeaking = detector.isSpeaking
                val completed = detector.processFrame(slice, currentSens)
                val nowSpeaking = detector.isSpeaking

                if (!wasSpeaking && nowSpeaking) {
                    // Compensate for 500ms pre-roll + 100ms onset frames
                    speechStartElapsedMs = SystemClock.elapsedRealtime() - 600L
                }

                if (nowSpeaking != lastSpeakingUi) {
                    lastSpeakingUi = nowSpeaking
                    mainHandler.post { onSpeechActiveChanged(nowSpeaking) }
                }

                if (completed != null) {
                    val startMs = speechStartElapsedMs.takeIf { it > 0L }
                        ?: (SystemClock.elapsedRealtime() - completed.durationMs)
                    val pcm = completed.pcmSamples
                    mainHandler.post { onUtteranceCaptured(pcm, startMs) }
                } else if (wasSpeaking && !nowSpeaking && detector.lastDropWasTooShort) {
                    mainHandler.post { onSpeechTooShort?.invoke() }
                }
            }
        } catch (t: Throwable) {
            if (running.get()) {
                mainHandler.post {
                    onError(t.message ?: "마이크 입력 오류가 발생했습니다.")
                }
            }
        } finally {
            running.set(false)
            runCatching { noiseSuppressor?.release() }
            runCatching { echoCanceler?.release() }
            runCatching {
                recorder?.stop()
                recorder?.release()
            }
            mainHandler.post {
                onSpeechActiveChanged(false)
                onStateChanged(false)
            }
        }
    }
}
