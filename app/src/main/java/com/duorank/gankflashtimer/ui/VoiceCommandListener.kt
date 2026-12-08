package com.duorank.gankflashtimer.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceCommandListener(
    context: Context,
    private val isTtsSpeaking: () -> Boolean,
    private val onHypotheses: (List<String>, Boolean) -> Unit,
    private val onStateChanged: (Boolean) -> Unit,
    private val onSpeechActiveChanged: ((Boolean) -> Unit)? = null,
    private val onError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var shouldListen = false
    private var pausedForTts = false

    private val restartRunnable = Runnable {
        if (shouldListen && !pausedForTts) {
            beginSession()
        }
    }

    private val watchdogRunnable = Runnable {
        if (shouldListen && !pausedForTts) {
            // Reset stuck SpeechRecognizer session caused by continuous PC방 background noise
            runCatching {
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
            beginSession()
        }
    }

    fun start() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                onError("이 기기에서 한국어 음성 인식을 사용할 수 없습니다.")
                onStateChanged(false)
                return@post
            }
            shouldListen = true
            onStateChanged(true)
            ensureRecognizer()
            beginSession()
        }
    }

    fun stop() {
        mainHandler.post {
            shouldListen = false
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            runCatching { recognizer?.cancel() }
            onSpeechActiveChanged?.invoke(false)
            onStateChanged(false)
        }
    }

    fun setPausedForTts(paused: Boolean) {
        mainHandler.post {
            pausedForTts = paused
            if (paused) {
                onSpeechActiveChanged?.invoke(false)
            }
            if (!shouldListen) return@post
            if (paused) {
                mainHandler.removeCallbacks(restartRunnable)
                mainHandler.removeCallbacks(watchdogRunnable)
                runCatching { recognizer?.cancel() }
            } else {
                scheduleRestart(250L)
            }
        }
    }

    fun destroy() {
        mainHandler.post {
            shouldListen = false
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            runCatching {
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
        }
    }

    private fun ensureRecognizer() {
        if (recognizer != null) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {
                    if (shouldListen && !pausedForTts && !isTtsSpeaking()) {
                        onSpeechActiveChanged?.invoke(true)
                    }
                }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    onSpeechActiveChanged?.invoke(false)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!shouldListen || pausedForTts || isTtsSpeaking()) return
                    val list = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                    if (list.isNotEmpty()) {
                        onHypotheses(list, false)
                    }
                }

                override fun onResults(results: Bundle?) {
                    mainHandler.removeCallbacks(watchdogRunnable)
                    onSpeechActiveChanged?.invoke(false)
                    if (!shouldListen) return
                    if (!pausedForTts && !isTtsSpeaking()) {
                        val list = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.filter { it.isNotBlank() }
                            .orEmpty()
                        if (list.isNotEmpty()) {
                            onHypotheses(list, true)
                        }
                    }
                    scheduleRestart(300L)
                }

                override fun onError(error: Int) {
                    mainHandler.removeCallbacks(watchdogRunnable)
                    onSpeechActiveChanged?.invoke(false)
                    if (!shouldListen) return
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            shouldListen = false
                            onStateChanged(false)
                            onError("마이크 권한이 필요합니다.")
                        }
                        SpeechRecognizer.ERROR_AUDIO -> {
                            shouldListen = false
                            onStateChanged(false)
                            onError("마이크 오디오 입력을 시작할 수 없습니다.")
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT,
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            scheduleRestart(450L)
                        }
                        else -> scheduleRestart(600L)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun beginSession() {
        if (!shouldListen || pausedForTts) return
        ensureRecognizer()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }
        mainHandler.removeCallbacks(watchdogRunnable)
        mainHandler.postDelayed(watchdogRunnable, 9000L)
        runCatching { recognizer?.startListening(intent) }
            .onFailure { scheduleRestart(600L) }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (shouldListen && !pausedForTts) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }
}
