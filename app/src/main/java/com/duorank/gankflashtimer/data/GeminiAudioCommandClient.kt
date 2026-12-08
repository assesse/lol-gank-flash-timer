package com.duorank.gankflashtimer.data

import android.util.Base64
import com.duorank.gankflashtimer.domain.AdaptiveSpeechDetector
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.EnemySlot
import com.duorank.gankflashtimer.domain.ParsedVoiceCommand
import com.duorank.gankflashtimer.domain.VoiceAction
import com.duorank.gankflashtimer.domain.VoiceCommandParser
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

data class AudioCommandResult(
    val heardText: String,
    val commands: List<ParsedVoiceCommand>
)

private data class AudioGenResponse(
    @SerializedName("candidates") val candidates: List<AudioGenCandidate>? = null
)

private data class AudioGenCandidate(
    @SerializedName("content") val content: AudioGenContent? = null
)

private data class AudioGenContent(
    @SerializedName("parts") val parts: List<AudioGenPart>? = null
)

private data class AudioGenPart(
    @SerializedName("text") val text: String? = null
)

private data class AudioCommandJson(
    @SerializedName("heard") val heard: String? = null,
    @SerializedName("commands") val commands: List<AudioCommandItemJson>? = null
)

private data class AudioCommandItemJson(
    @SerializedName("role") val role: String? = null,
    @SerializedName("action") val action: String? = null
)

class GeminiAudioCommandClient {
    private val gson = Gson()
    private val visionClient = GeminiVisionClient()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedFlashModel: String? = null

    suspend fun recognizeCommands(
        apiKey: String,
        preferredModel: String?,
        pcmSamples: ShortArray,
        enemies: List<EnemySlot>
    ): Result<AudioCommandResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API 키가 없습니다."))
        }
        val wavBytes = encodePcm16ToWav(pcmSamples, AdaptiveSpeechDetector.SAMPLE_RATE)
        val base64Wav = Base64.encodeToString(wavBytes, Base64.NO_WRAP)

        var model = preferredModel?.trim()?.takeIf { it.isNotEmpty() } ?: cachedFlashModel
        if (model.isNullOrBlank()) {
            model = visionClient.resolveBestFlashModel(cleanKey)
                .getOrDefault(GeminiVisionClient.FALLBACK_FLASH_MODEL)
            cachedFlashModel = model
        }

        val firstAttempt = executeRecognize(cleanKey, model, base64Wav, enemies)
        if (firstAttempt.isSuccess) return@withContext firstAttempt

        if (firstAttempt.exceptionOrNull() is HttpNotFoundException && model != GeminiVisionClient.FALLBACK_FLASH_MODEL) {
            cachedFlashModel = null
            val resolved = visionClient.resolveBestFlashModel(cleanKey)
                .getOrDefault(GeminiVisionClient.FALLBACK_FLASH_MODEL)
            cachedFlashModel = resolved
            return@withContext executeRecognize(cleanKey, resolved, base64Wav, enemies)
        }
        firstAttempt
    }

    private fun executeRecognize(
        apiKey: String,
        model: String,
        base64Wav: String,
        enemies: List<EnemySlot>
    ): Result<AudioCommandResult> {
        val enemyLineupDesc = enemies.joinToString(", ") { slot ->
            val champName = slot.champion?.nameKo ?: "미지정"
            "${slot.role.label}(${slot.role.spokenKo}): $champName"
        }

        val prompt = """
            You are listening to a League of Legends player speaking in a noisy Korean PC bang.
            Ignore background music, keyboard clicks, and ambient chatter.
            Current enemy lineup -> $enemyLineupDesc

            Listen for Korean summoner spell / boots callouts targeting one or more enemies:
            - FLASH_DOWN: "노플", "노풀", "플 빠짐", "점멸 빠짐", "플 씀", e.g. "정글 노플", "상대 미드 정글 노플", "이즈 노플", "원딜 서폿 노플"
            - FLASH_UP: "온플", "플 있음", "플 취소"
            - LUCIDITY_ON: "쿨감신"

            Note Korean short/slang names: 탑=TOP, 정글=JG, 미드=MID, 원딜/바텀/봇=BOT, 서폿=SUP, 이즈=이즈리얼, 모데=모데카이저, 자헨=Zaahen, 리신=리 신, 쓰레시=쓰레쉬, 케틀=케이틀린, 미포=미스 포츈, 블츠=블리츠크랭크.
            If there is NO explicit Flash/Lucidity command (just normal game talk or noise), return "commands": [].

            Return strictly valid JSON:
            {"heard":"transcribed Korean phrase","commands":[{"role":"TOP|JG|MID|BOT|SUP","action":"FLASH_DOWN|FLASH_UP|LUCIDITY_ON"}]}
        """.trimIndent()

        val payload = mapOf(
            "contents" to listOf(
                mapOf(
                    "parts" to listOf(
                        mapOf(
                            "inline_data" to mapOf(
                                "mime_type" to "audio/wav",
                                "data" to base64Wav
                            )
                        ),
                        mapOf("text" to prompt)
                    )
                )
            ),
            "generationConfig" to mapOf(
                "temperature" to 0.0,
                "responseMimeType" to "application/json"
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
                    throw HttpNotFoundException("모델 $model 없음")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gemini 음성 인식 실패 (HTTP ${resp.code}): ${raw.take(100)}")
                }
                val parsed = gson.fromJson(raw, AudioGenResponse::class.java)
                val text = parsed?.candidates
                    ?.firstOrNull()
                    ?.content
                    ?.parts
                    ?.firstOrNull()
                    ?.text
                    ?: "{}"
                parseAudioCommandJson(text, enemies)
            }
        }
    }

    internal fun parseAudioCommandJson(
        rawJson: String,
        enemies: List<EnemySlot>
    ): AudioCommandResult {
        val cleanJson = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val parsed = runCatching { gson.fromJson(cleanJson, AudioCommandJson::class.java) }.getOrNull()
            ?: return AudioCommandResult("", emptyList())

        val heard = parsed.heard.orEmpty().trim()
        val directCommands = parsed.commands.orEmpty().mapNotNull { item ->
            val role = when (item.role?.uppercase()?.trim()) {
                "TOP" -> EnemyRole.TOP
                "JG", "JUNGLE" -> EnemyRole.JG
                "MID", "MIDDLE" -> EnemyRole.MID
                "BOT", "ADC", "BOTTOM" -> EnemyRole.BOT
                "SUP", "SUPPORT", "UTILITY" -> EnemyRole.SUP
                else -> null
            } ?: return@mapNotNull null

            val action = when (item.action?.uppercase()?.trim()) {
                "FLASH_DOWN" -> VoiceAction.FLASH_DOWN
                "FLASH_UP" -> VoiceAction.FLASH_UP
                "LUCIDITY_ON" -> VoiceAction.LUCIDITY_ON
                else -> null
            } ?: return@mapNotNull null

            ParsedVoiceCommand(
                role = role,
                action = action,
                matchedLabel = heard.ifEmpty { "${role.spokenKo} ${action.labelKo}" }
            )
        }.distinctBy { it.role to it.action }

        val finalCommands = if (directCommands.isNotEmpty()) {
            directCommands
        } else if (heard.isNotBlank()) {
            VoiceCommandParser.parse(listOf(heard), enemies)
        } else {
            emptyList()
        }

        return AudioCommandResult(
            heardText = heard,
            commands = finalCommands
        )
    }

    internal fun encodePcm16ToWav(pcmSamples: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = pcmSamples.size * 2
        val byteBuf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        byteBuf.put("RIFF".toByteArray(Charsets.US_ASCII))
        byteBuf.putInt(36 + dataSize)
        byteBuf.put("WAVE".toByteArray(Charsets.US_ASCII))
        byteBuf.put("fmt ".toByteArray(Charsets.US_ASCII))
        byteBuf.putInt(16)
        byteBuf.putShort(1)
        byteBuf.putShort(1)
        byteBuf.putInt(sampleRate)
        byteBuf.putInt(sampleRate * 2)
        byteBuf.putShort(2)
        byteBuf.putShort(16)
        byteBuf.put("data".toByteArray(Charsets.US_ASCII))
        byteBuf.putInt(dataSize)
        for (s in pcmSamples) {
            byteBuf.putShort(s)
        }
        return byteBuf.array()
    }

    private class HttpNotFoundException(msg: String) : IllegalStateException(msg)
}
