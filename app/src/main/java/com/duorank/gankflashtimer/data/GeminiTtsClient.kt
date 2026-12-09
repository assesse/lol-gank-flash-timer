package com.duorank.gankflashtimer.data

import android.util.Base64
import com.duorank.gankflashtimer.domain.VoiceTone
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

private data class TtsModelsResponse(
    @SerializedName("models") val models: List<TtsModelEntry>? = null
)

private data class TtsModelEntry(
    @SerializedName("name") val name: String? = null,
    @SerializedName("supportedGenerationMethods") val supportedGenerationMethods: List<String>? = null
)

private data class TtsGenerateResponse(
    @SerializedName("candidates") val candidates: List<TtsCandidate>? = null
)

private data class TtsCandidate(
    @SerializedName("content") val content: TtsContent? = null
)

private data class TtsContent(
    @SerializedName("parts") val parts: List<TtsPart>? = null
)

private data class TtsPart(
    @SerializedName("inlineData") val inlineData: TtsInlineData? = null
)

private data class TtsInlineData(
    @SerializedName("mimeType") val mimeType: String? = null,
    @SerializedName("data") val data: String? = null
)

class GeminiTtsClient {
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedBestModel: String? = null

    suspend fun resolveBestTtsModel(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API 키가 없습니다."))
        }
        cachedBestModel?.let { return@withContext Result.success(it) }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?key=$cleanKey")
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("TTS 모델 조회 실패 (HTTP ${resp.code})")
                }
                val parsed = gson.fromJson(body, TtsModelsResponse::class.java)
                val names = parsed?.models.orEmpty().mapNotNull { entry ->
                    val name = entry.name?.removePrefix("models/") ?: return@mapNotNull null
                    val methods = entry.supportedGenerationMethods.orEmpty()
                    if ("generateContent" in methods) name else null
                }
                val best = pickBestTtsModel(names)
                cachedBestModel = best
                best
            }
        }
    }

    internal fun pickBestTtsModel(modelNames: List<String>): String {
        val ttsModels = modelNames.filter { "tts" in it.lowercase() }
        val preferred = listOf(
            "gemini-3.8-flash-lite-tts",
            "gemini-3.8-flash-tts",
            "gemini-2.5-flash-preview-tts",
            "gemini-2.5-pro-preview-tts"
        )
        for (pref in preferred) {
            ttsModels.firstOrNull { it.equals(pref, ignoreCase = true) }?.let { return it }
            ttsModels.firstOrNull { it.startsWith(pref, ignoreCase = true) }?.let { return it }
        }
        return ttsModels.maxOrNull() ?: DEFAULT_TTS_MODEL
    }

    /**
     * Synthesizes [textKo] via Gemini TTS API and atomically saves as a playable WAV file.
     * Returns elapsed generation latency in milliseconds.
     */
    suspend fun synthesizeTextToFile(
        apiKey: String,
        preferredModel: String? = null,
        textKo: String,
        tone: VoiceTone,
        outFile: File
    ): Result<Long> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API 키가 없습니다."))
        }

        val model = preferredModel?.takeIf { it.isNotBlank() }
            ?: resolveBestTtsModel(cleanKey).getOrDefault(DEFAULT_TTS_MODEL)

        val startMs = System.currentTimeMillis()
        val firstAttempt = executeSynthesis(cleanKey, model, textKo, tone, outFile, startMs)
        if (firstAttempt.isSuccess) return@withContext firstAttempt

        val err = firstAttempt.exceptionOrNull()
        if (err is HttpNotFoundException && model != FALLBACK_TTS_MODEL) {
            cachedBestModel = null
            val retry = executeSynthesis(cleanKey, FALLBACK_TTS_MODEL, textKo, tone, outFile, startMs)
            if (retry.isSuccess) {
                cachedBestModel = FALLBACK_TTS_MODEL
            }
            return@withContext retry
        }
        firstAttempt
    }

    internal fun buildTtsTranscript(textKo: String): String {
        return textKo.trim()
    }

    private fun executeSynthesis(
        apiKey: String,
        model: String,
        textKo: String,
        tone: VoiceTone,
        outFile: File,
        startMs: Long
    ): Result<Long> {
        val transcript = buildTtsTranscript(textKo)
        val payload = mapOf(
            "contents" to listOf(
                mapOf("parts" to listOf(mapOf("text" to transcript)))
            ),
            "generationConfig" to mapOf(
                "responseModalities" to listOf("AUDIO"),
                "speechConfig" to mapOf(
                    "voiceConfig" to mapOf(
                        "prebuiltVoiceConfig" to mapOf(
                            "voiceName" to tone.geminiVoiceName
                        )
                    )
                )
            )
        )

        val body = gson.toJson(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
            .post(body)
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 404) {
                    throw HttpNotFoundException("TTS 모델 $model 없음")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gemini TTS 실패 (HTTP ${resp.code}): ${raw.take(120)}")
                }
                val parsed = gson.fromJson(raw, TtsGenerateResponse::class.java)
                val inline = parsed?.candidates
                    ?.firstOrNull()
                    ?.content
                    ?.parts
                    ?.firstOrNull { !it.inlineData?.data.isNullOrBlank() }
                    ?.inlineData
                    ?: throw IllegalStateException("Gemini TTS 오디오 응답이 비어 있습니다.")

                val decoded = Base64.decode(inline.data!!, Base64.DEFAULT)
                val mime = inline.mimeType?.lowercase().orEmpty()
                val finalBytes = if ("pcm" in mime || "l16" in mime || mime.isEmpty()) {
                    wrapPcmAsWav(decoded, sampleRate = parseSampleRateFromMime(mime))
                } else {
                    decoded
                }

                outFile.parentFile?.mkdirs()
                val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
                tmp.writeBytes(finalBytes)
                if (!tmp.renameTo(outFile)) {
                    outFile.writeBytes(finalBytes)
                    tmp.delete()
                }
                (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            }
        }
    }

    internal fun parseSampleRateFromMime(mimeType: String?): Int {
        if (mimeType.isNullOrBlank()) return 24000
        val match = Regex("rate=(\\d+)").find(mimeType.lowercase())
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
    }

    internal fun wrapPcmAsWav(
        pcmBytes: ByteArray,
        sampleRate: Int = 24000,
        channels: Int = 1,
        bitsPerSample: Int = 16
    ): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = (channels * (bitsPerSample / 8)).toShort()
        val dataSize = pcmBytes.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(chunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk1 size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val out = ByteArrayOutputStream(44 + dataSize)
        out.write(header)
        out.write(pcmBytes)
        return out.toByteArray()
    }

    private class HttpNotFoundException(msg: String) : IllegalStateException(msg)

    companion object {
        const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-tts"
        const val FALLBACK_TTS_MODEL = "gemini-2.5-flash-preview-tts"
    }
}
