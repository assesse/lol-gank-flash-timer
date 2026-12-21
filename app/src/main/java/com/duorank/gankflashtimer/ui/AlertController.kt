package com.duorank.gankflashtimer.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.duorank.gankflashtimer.R
import com.duorank.gankflashtimer.domain.AlertMode
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.FlashVoiceEvent
import com.duorank.gankflashtimer.domain.FlashVoiceType
import com.duorank.gankflashtimer.domain.VoiceLine
import com.duorank.gankflashtimer.domain.VoiceTone
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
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
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AlertAudioThread").apply { isDaemon = true }
    }

    private var activeMediaPlayer: MediaPlayer? = null
    private var activePlayerReleased: AtomicBoolean? = null
    private val playerLock = Any()

    private val outputLock = Any()
    private var activeOutputCount = 0
    private val ttsMuted = AtomicBoolean(false)

    @Volatile
    private var ttsReady = false

    @Volatile
    var isTtsSpeaking: Boolean = false
        private set

    var onSpeakingStateChanged: ((Boolean) -> Unit)? = null

    private var tts: TextToSpeech? = null

    init {
        initTts()
        executor.execute {
            runCatching { File(appContext.filesDir, "voice_cache").deleteRecursively() }
        }
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val res = engine.setLanguage(Locale.KOREAN)
                    engine.setSpeechRate(FALLBACK_TTS_SPEECH_RATE)
                    engine.setPitch(1.0f)
                    engine.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            if (ttsMuted.compareAndSet(false, true)) {
                                beginOutputMute()
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            if (ttsMuted.compareAndSet(true, false)) {
                                endOutputMuteDelayed(350L)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (ttsMuted.compareAndSet(true, false)) {
                                endOutputMuteDelayed(0L)
                            }
                        }
                    })
                    ttsReady = (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED)
                }
            }
        }
    }

    private fun notifySpeaking(speaking: Boolean) {
        isTtsSpeaking = speaking
        mainHandler.post { onSpeakingStateChanged?.invoke(speaking) }
    }

    private fun beginOutputMute() {
        val becameActive = synchronized(outputLock) {
            activeOutputCount++
            activeOutputCount == 1
        }
        if (becameActive) {
            notifySpeaking(true)
        }
    }

    private fun endOutputMuteDelayed(tailMs: Long = 450L) {
        val release = {
            val becameIdle = synchronized(outputLock) {
                activeOutputCount = (activeOutputCount - 1).coerceAtLeast(0)
                activeOutputCount == 0
            }
            if (becameIdle) {
                notifySpeaking(false)
            }
        }
        if (tailMs <= 0L) {
            release()
        } else {
            mainHandler.postDelayed(release, tailMs)
        }
    }

    fun isMediaVolumeAudible(): Boolean {
        val am = audioManager ?: return true
        return am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
    }

    fun cachedFileForKey(tone: VoiceTone, cacheKey: String): File {
        return File(appContext.filesDir, "voice_cache_v2/${tone.cacheDirName}/$cacheKey.wav")
    }

    fun cachedCampFile(tone: VoiceTone, line: VoiceLine): File {
        return cachedFileForKey(tone, "camp_${line.key}")
    }

    fun playCachedOrBundledCamp(
        line: VoiceLine,
        tone: VoiceTone,
        mode: AlertMode,
        vibrate: Boolean = true
    ) {
        if (mode == AlertMode.VISUAL_ONLY) return
        if (vibrate) vibratePattern(longArrayOf(0, 75))
        if (mode != AlertMode.SOUND_VIBRATE) return

        val cached = cachedCampFile(tone, line)
        if (cached.exists() && cached.length() > 1000L && playAudioFile(cached)) {
            return
        }
        val rawId = rawResForCamp(tone, line)
        if (playRawRes(rawId)) {
            return
        }
        speakFallbackTts(line.textKo)
    }

    fun playCachedOrBundledFlash(
        event: FlashVoiceEvent,
        tone: VoiceTone,
        mode: AlertMode
    ) {
        if (mode == AlertMode.VISUAL_ONLY) return
        vibratePattern(
            if (event.type == FlashVoiceType.UP || event.type == FlashVoiceType.ULT_UP) longArrayOf(0, 85, 60, 85)
            else longArrayOf(0, 65)
        )
        if (mode != AlertMode.SOUND_VIBRATE) return

        val cached = cachedFileForKey(tone, event.cacheKey)
        if (cached.exists() && cached.length() > 1000L && playAudioFile(cached)) {
            return
        }
        val rawId = rawResForFlash(tone, event.roles, event.type)
        if (rawId != null && playRawRes(rawId)) {
            return
        }
        speakFallbackTts(event.textKo)
    }

    fun triggerTestVoice(tone: VoiceTone, mode: AlertMode): Boolean {
        val targetMode = if (mode == AlertMode.VISUAL_ONLY) AlertMode.SOUND_VIBRATE else mode
        triggerGankDangerAlert(targetMode)
        mainHandler.postDelayed({
            playCachedOrBundledCamp(VoiceLine.SIX_CAMP_BOT, tone, targetMode, vibrate = false)
        }, 520L)
        return isMediaVolumeAudible()
    }

    fun playRecordedClip(file: File): Boolean {
        return file.exists() && file.length() > 44L && playAudioFile(file, playbackSpeed = 1.0f)
    }

    private fun playAudioFile(file: File, playbackSpeed: Float = ASSISTANT_PLAYBACK_SPEED): Boolean {
        return runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
            }
            startManagedPlayer(mp, playbackSpeed)
            true
        }.getOrDefault(false)
    }

    private fun playRawRes(resId: Int, playbackSpeed: Float = ASSISTANT_PLAYBACK_SPEED): Boolean {
        return runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                val afd = appContext.resources.openRawResourceFd(resId)
                    ?: throw IllegalStateException("Missing raw res")
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                prepare()
            }
            startManagedPlayer(mp, playbackSpeed)
            true
        }.getOrDefault(false)
    }

    private fun startManagedPlayer(mp: MediaPlayer, playbackSpeed: Float = ASSISTANT_PLAYBACK_SPEED) {
        val released = AtomicBoolean(false)
        var staleReleased: AtomicBoolean? = null
        synchronized(playerLock) {
            runCatching {
                activeMediaPlayer?.stop()
                activeMediaPlayer?.release()
            }
            staleReleased = activePlayerReleased
            activeMediaPlayer = mp
            activePlayerReleased = released
        }
        if (staleReleased?.compareAndSet(false, true) == true) {
            endOutputMuteDelayed(0L)
        }
        mp.setOnCompletionListener { player ->
            synchronized(playerLock) {
                if (activeMediaPlayer === player) {
                    activeMediaPlayer = null
                    activePlayerReleased = null
                }
            }
            runCatching { player.release() }
            if (released.compareAndSet(false, true)) {
                endOutputMuteDelayed(300L)
            }
        }
        mp.setOnErrorListener { player, _, _ ->
            synchronized(playerLock) {
                if (activeMediaPlayer === player) {
                    activeMediaPlayer = null
                    activePlayerReleased = null
                }
            }
            runCatching { player.release() }
            if (released.compareAndSet(false, true)) {
                endOutputMuteDelayed(0L)
            }
            true
        }
        beginOutputMute()
        try {
            if (playbackSpeed != 1.0f) {
                runCatching {
                    mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed)
                }
            }
            mp.start()
        } catch (t: Throwable) {
            if (released.compareAndSet(false, true)) {
                endOutputMuteDelayed(0L)
            }
            throw t
        }
    }

    private fun speakFallbackTts(text: String) {
        if (ttsReady) {
            val engine = tts
            if (engine != null) {
                val params = Bundle().apply {
                    putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
                }
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "fb_${System.currentTimeMillis()}")
                return
            }
        }
        playNotesAsync(listOf(NoteSpec(880.0, 95, 40), NoteSpec(1174.66, 130, 0)))
    }

    private fun rawResForCamp(tone: VoiceTone, line: VoiceLine): Int {
        return when (tone) {
            VoiceTone.FEMALE -> when (line) {
                VoiceLine.TOP_QUADRANT_DONE -> R.raw.voice_f_top
                VoiceLine.BOT_QUADRANT_DONE -> R.raw.voice_f_bot
                VoiceLine.FIVE_CAMP -> R.raw.voice_f_five
                VoiceLine.SIX_CAMP_BOT -> R.raw.voice_f_six_bot
                VoiceLine.SIX_CAMP_TOP -> R.raw.voice_f_six_top
                VoiceLine.DRAGON_90 -> R.raw.obj_f_dragon_90
                VoiceLine.DRAGON_30 -> R.raw.obj_f_dragon_30
                VoiceLine.ELDER_90 -> R.raw.obj_f_elder_90
                VoiceLine.ELDER_30 -> R.raw.obj_f_elder_30
                VoiceLine.BARON_90 -> R.raw.obj_f_baron_90
                VoiceLine.BARON_30 -> R.raw.obj_f_baron_30
            }
            VoiceTone.MALE -> when (line) {
                VoiceLine.TOP_QUADRANT_DONE -> R.raw.voice_m_top
                VoiceLine.BOT_QUADRANT_DONE -> R.raw.voice_m_bot
                VoiceLine.FIVE_CAMP -> R.raw.voice_m_five
                VoiceLine.SIX_CAMP_BOT -> R.raw.voice_m_six_bot
                VoiceLine.SIX_CAMP_TOP -> R.raw.voice_m_six_top
                VoiceLine.DRAGON_90 -> R.raw.obj_m_dragon_90
                VoiceLine.DRAGON_30 -> R.raw.obj_m_dragon_30
                VoiceLine.ELDER_90 -> R.raw.obj_m_elder_90
                VoiceLine.ELDER_30 -> R.raw.obj_m_elder_30
                VoiceLine.BARON_90 -> R.raw.obj_m_baron_90
                VoiceLine.BARON_30 -> R.raw.obj_m_baron_30
            }
        }
    }

    fun hasBundledFlash(tone: VoiceTone, roles: List<EnemyRole>, type: FlashVoiceType): Boolean {
        return rawResForFlash(tone, roles, type) != null
    }

    private fun rawResForFlash(
        tone: VoiceTone,
        roles: List<EnemyRole>,
        type: FlashVoiceType
    ): Int? {
        val key = when {
            roles == listOf(EnemyRole.BOT, EnemyRole.SUP) -> "bot_sup"
            roles.size == 1 -> roles.first().label.lowercase()
            else -> return null
        }
        return when (tone) {
            VoiceTone.FEMALE -> when (type) {
                FlashVoiceType.UP -> when (key) {
                    "top" -> R.raw.flash_f_up_top
                    "jg" -> R.raw.flash_f_up_jg
                    "mid" -> R.raw.flash_f_up_mid
                    "bot" -> R.raw.flash_f_up_bot
                    "sup" -> R.raw.flash_f_up_sup
                    "bot_sup" -> R.raw.flash_f_up_bot_sup
                    else -> null
                }
                FlashVoiceType.SOON_30S -> when (key) {
                    "top" -> R.raw.flash_f_30s_top
                    "jg" -> R.raw.flash_f_30s_jg
                    "mid" -> R.raw.flash_f_30s_mid
                    "bot" -> R.raw.flash_f_30s_bot
                    "sup" -> R.raw.flash_f_30s_sup
                    "bot_sup" -> R.raw.flash_f_30s_bot_sup
                    else -> null
                }
                FlashVoiceType.ULT_UP -> when (key) {
                    "top" -> R.raw.ult_f_up_top
                    "jg" -> R.raw.ult_f_up_jg
                    "mid" -> R.raw.ult_f_up_mid
                    "bot" -> R.raw.ult_f_up_bot
                    "sup" -> R.raw.ult_f_up_sup
                    "bot_sup" -> R.raw.ult_f_up_bot_sup
                    else -> null
                }
            }
            VoiceTone.MALE -> when (type) {
                FlashVoiceType.UP -> when (key) {
                    "top" -> R.raw.flash_m_up_top
                    "jg" -> R.raw.flash_m_up_jg
                    "mid" -> R.raw.flash_m_up_mid
                    "bot" -> R.raw.flash_m_up_bot
                    "sup" -> R.raw.flash_m_up_sup
                    "bot_sup" -> R.raw.flash_m_up_bot_sup
                    else -> null
                }
                FlashVoiceType.SOON_30S -> when (key) {
                    "top" -> R.raw.flash_m_30s_top
                    "jg" -> R.raw.flash_m_30s_jg
                    "mid" -> R.raw.flash_m_30s_mid
                    "bot" -> R.raw.flash_m_30s_bot
                    "sup" -> R.raw.flash_m_30s_sup
                    "bot_sup" -> R.raw.flash_m_30s_bot_sup
                    else -> null
                }
                FlashVoiceType.ULT_UP -> when (key) {
                    "top" -> R.raw.ult_m_up_top
                    "jg" -> R.raw.ult_m_up_jg
                    "mid" -> R.raw.ult_m_up_mid
                    "bot" -> R.raw.ult_m_up_bot
                    "sup" -> R.raw.ult_m_up_sup
                    "bot_sup" -> R.raw.ult_m_up_bot_sup
                    else -> null
                }
            }
        }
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

    fun triggerUiConfirm(mode: AlertMode) {
        if (mode == AlertMode.VISUAL_ONLY) return
        vibratePattern(longArrayOf(0, 45))
        if (mode == AlertMode.SOUND_VIBRATE) {
            playNotesAsync(listOf(NoteSpec(987.77, 90, 0)))
        }
    }

    private fun playNotesAsync(notes: List<NoteSpec>) {
        if (executor.isShutdown) return
        beginOutputMute()
        executor.execute {
            try {
                runCatching {
                    val samples = generatePcmSamples(notes, SAMPLE_RATE)
                    if (samples.isEmpty()) return@runCatching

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
            } finally {
                endOutputMuteDelayed(450L)
            }
        }
    }

    private fun vibratePattern(pattern: LongArray) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val totalMs = pattern.sum().coerceAtLeast(50L)
        beginOutputMute()
        try {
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
        } finally {
            endOutputMuteDelayed(totalMs + 450L)
        }
    }

    fun release() {
        runCatching { executor.shutdownNow() }
        synchronized(playerLock) {
            runCatching {
                activeMediaPlayer?.stop()
                activeMediaPlayer?.release()
            }
            activeMediaPlayer = null
        }
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    companion object {
        const val SAMPLE_RATE = 44100
        const val ASSISTANT_PLAYBACK_SPEED = 1.24f
        const val FALLBACK_TTS_SPEECH_RATE = 1.32f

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
            val fadeSamples = (sampleRate * 12) / 1000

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
