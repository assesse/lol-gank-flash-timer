package com.duorank.gankflashtimer.data

import android.util.Base64
import android.util.Log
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

import kotlin.math.abs
import kotlin.math.roundToInt

data class AudioCommandResult(
    val heardText: String,
    val commands: List<ParsedVoiceCommand>,
    val modelUsed: String = ""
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
    @SerializedName("text") val text: String? = null,
    @SerializedName("thought") val thought: Boolean? = null
)

private data class AudioCommandJson(
    @SerializedName("heard") val heard: String? = null,
    @SerializedName("commands") val commands: List<AudioCommandItemJson>? = null
)

private data class AudioCommandItemJson(
    @SerializedName("role") val role: String? = null,
    @SerializedName("action") val action: String? = null,
    @SerializedName("count") val count: Int? = null
)

class GeminiQuotaOrBillingException(val httpCode: Int, message: String) : IllegalStateException(message)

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

    fun setVerifiedWorkingModel(model: String?) {
        cachedFlashModel = model?.trim()?.takeIf { it.isNotEmpty() }
    }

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
        val normalizedPcm = normalizePcm16(pcmSamples)
        val wavBytes = encodePcm16ToWav(normalizedPcm, AdaptiveSpeechDetector.SAMPLE_RATE)
        val base64Wav = Base64.encodeToString(wavBytes, Base64.NO_WRAP)

        val resolvedAuto = if (cachedFlashModel == null && preferredModel.isNullOrBlank()) {
            visionClient.resolveBestFlashModel(cleanKey).getOrNull()?.also { cachedFlashModel = it }
        } else null

        val candidates = buildList {
            preferredModel?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            cachedFlashModel?.let(::add)
            resolvedAuto?.let(::add)
            add("gemini-2.5-flash")
            add("gemini-2.5-flash-lite")
            add("gemini-2.0-flash")
        }.distinct().take(4)

        var lastFailure: Result<AudioCommandResult>? = null
        for (candidate in candidates) {
            val attempt = executeWithThinkingFallback(cleanKey, candidate, base64Wav, enemies)
            if (attempt.isSuccess) {
                cachedFlashModel = candidate
                return@withContext attempt
            }
            lastFailure = attempt
            val err = attempt.exceptionOrNull()
            if (err !is HttpNotFoundException && err !is GeminiQuotaOrBillingException) {
                return@withContext attempt
            }
        }
        lastFailure ?: Result.failure(IllegalStateException("사용 가능한 Gemini 모델이 없습니다."))
    }

    private fun executeWithThinkingFallback(
        apiKey: String,
        model: String,
        base64Wav: String,
        enemies: List<EnemySlot>
    ): Result<AudioCommandResult> {
        val attempt = executeRecognize(apiKey, model, base64Wav, enemies, includeThinkingConfig = true)
        if (attempt.isSuccess) return attempt
        if (attempt.exceptionOrNull() is HttpBadRequestException) {
            return executeRecognize(apiKey, model, base64Wav, enemies, includeThinkingConfig = false)
        }
        return attempt
    }

    private fun executeRecognize(
        apiKey: String,
        model: String,
        base64Wav: String,
        enemies: List<EnemySlot>,
        includeThinkingConfig: Boolean = true
    ): Result<AudioCommandResult> {
        val enemyLineupDesc = enemies.joinToString(", ") { slot ->
            val champName = slot.champion?.nameKo ?: "미지정"
            "${slot.role.label}(${slot.role.spokenKo}): $champName"
        }

        val prompt = """
            You are listening to a League of Legends player speaking in a noisy Korean PC bang.
            Ignore background music, keyboard clicks, and ambient chatter.
            Current enemy lineup -> $enemyLineupDesc

            Listen for Korean summoner spell / ultimate / boots / neutral objective callouts:
            - FLASH_DOWN: "노플", "노풀", "플 빠짐", "점멸 빠짐", "플 씀", e.g. "정글 노플", "상대 미드 정글 노플", "이즈 노플", "원딜 서폿 노플"
            - FLASH_UP: "온플", "플 있음", "플 취소"
            - ULT_DOWN: "노궁", "궁 없어", "궁 빠짐", "궁 씀", e.g. "정글 노궁", "말파 궁 없어", "원딜 노플 노궁", "정글 노플 미드 노궁"
            - ULT_UP: "온궁", "궁 있음", "궁 취소"
            - LUCIDITY_ON: "쿨감신"
            - OBJ_DRAGON_ALLY: Ally confirmed Dragon/Elder kill or confirmed ally Dragon stack count, e.g. "우리 용 먹었네", "우리 1용이네", "우리 2용", "우리 장로 잡았어" (optional "count": 1..4)
            - OBJ_DRAGON_ENEMY: Enemy confirmed Dragon/Elder kill or stolen Dragon or confirmed enemy stack count, e.g. "상대 용 먹었네", "상대 2용 먹었어", "용 뺏겼네", "상대 영혼 먹었네" (optional "count": 1..4)
            - OBJ_DRAGON_CANCEL: "용 취소", "드래곤 취소", "장로 취소"
            - OBJ_BARON_ALLY: Ally confirmed Baron kill, e.g. "우리 바론 먹었네", "바론 잡았어"
            - OBJ_BARON_ENEMY: Enemy confirmed Baron kill, e.g. "상대 바론 먹었네", "바론 뺏겼네"
            - OBJ_BARON_CANCEL: "바론 취소"

            CRITICAL ANTI-SPECULATION RULE FOR OBJECTIVES:
            Return "commands": [] (EMPTY!) if the Dragon/Baron speech is uncertain, speculative, a question, or future/ongoing intent rather than a CONFIRMED kill:
            - Speculative (MUST return []): "상대 용 먹은거 같은데", "용 먹은 것 같아", "바론 먹었을 수도", "아마 용 먹었을듯", "먹은듯"
            - Questions (MUST return []): "용 먹었나?", "상대 몇용이지?", "용 언제 나와?"
            - Planning / conditional / in-progress (MUST return []): "상대 3용이라 막아야 돼", "용 치자", "바론 먹는 중", "용 준비하자"

            STRICT PRECISION RULE (NEVER GUESS OR HALLUCINATE):
            Transcribe literally what the user actually spoke into "heard".
            NEVER invent "노플" or emit FLASH_DOWN / ULT_DOWN unless the speaker explicitly pronounced an explicit Flash/Ult-down callout ("노플", "노풀", "플 빠짐/없음/씀", "점멸 빠짐/없음/씀", "노궁", "궁 없어/빠짐/씀").
            You MUST return "commands": [] for ordinary game chatter, conditional statements, questions, speculation, or unclear noise, such as:
            "정글 온다", "원딜 잡아", "미드 오픈", "탑 딜 높음", "원딜 점멸 조심", "정글 플 있나?", "원딜 플 빠진거 같은데", "아 까비", or background chatter -> {"heard":"","commands":[]}.

            Note Korean short/slang names: 탑=TOP, 정글=JG, 미드=MID, 원딜/바텀/봇=BOT, 서폿=SUP, 이즈=이즈리얼, 모데=모데카이저, 말파=말파이트, 자헨=Zaahen, 리신=리 신, 쓰레시=쓰레쉬, 케틀=케이틀린, 미포=미스 포츈, 블츠=블리츠크랭크.
            If there is NO explicit confirmed command (just normal game talk, speculation, or noise), return "commands": [].

            Return strictly valid JSON:
            {"heard":"transcribed Korean phrase","commands":[{"role":"TOP|JG|MID|BOT|SUP|OBJECTIVE","action":"FLASH_DOWN|FLASH_UP|ULT_DOWN|ULT_UP|LUCIDITY_ON|OBJ_DRAGON_ALLY|OBJ_DRAGON_ENEMY|OBJ_DRAGON_CANCEL|OBJ_BARON_ALLY|OBJ_BARON_ENEMY|OBJ_BARON_CANCEL","count":null}]}
        """.trimIndent()

        val generationConfig = mutableMapOf<String, Any>(
            "temperature" to 0.0,
            "responseMimeType" to "application/json"
        )
        if (includeThinkingConfig) {
            val lower = model.lowercase()
            if ("gemini-2.5" in lower) {
                generationConfig["thinkingConfig"] = mapOf("thinkingBudget" to 0)
            } else if ("gemini-3" in lower || "gemini-4" in lower) {
                generationConfig["thinkingConfig"] = mapOf("thinkingLevel" to "MINIMAL")
            }
        }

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
            "generationConfig" to generationConfig
        )

        val body = gson.toJson(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
            .post(body)
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = visionClient.extractGoogleErrorMessage(raw)
                    runCatching {
                        Log.w("GankTimer", "Audio generateContent model=$model HTTP=${resp.code} err=$errMsg")
                    }
                    when (resp.code) {
                        400 -> throw HttpBadRequestException("모델 $model 요청 오류 (HTTP 400): $errMsg")
                        404 -> throw HttpNotFoundException("모델 $model 없음")
                        402, 403, 429 -> throw GeminiQuotaOrBillingException(resp.code, "HTTP ${resp.code} ($model): $errMsg")
                        else -> throw IllegalStateException("Gemini 음성 인식 실패 (HTTP ${resp.code}): $errMsg")
                    }
                }
                val text = extractResponseText(raw).ifBlank { "{}" }
                runCatching {
                    Log.i("GankTimer", "Audio generateContent model=$model HTTP=200 text=${text.take(120)}")
                }
                parseAudioCommandJson(text, enemies, modelUsed = model)
            }
        }
    }

    internal fun normalizePcm16(pcmSamples: ShortArray): ShortArray {
        var maxAbs = 0
        for (s in pcmSamples) {
            val a = abs(s.toInt())
            if (a > maxAbs) maxAbs = a
        }
        if (maxAbs !in 450..20000) return pcmSamples
        val gain = (22000.0 / maxAbs.toDouble()).coerceAtMost(6.0)
        return ShortArray(pcmSamples.size) { i ->
            (pcmSamples[i].toDouble() * gain).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    internal fun extractResponseText(rawApiJson: String): String {
        val parsed = runCatching { gson.fromJson(rawApiJson, AudioGenResponse::class.java) }.getOrNull()
            ?: return ""
        val parts = parsed.candidates?.firstOrNull()?.content?.parts.orEmpty()
        val nonThought = parts.filter { it.thought != true && !it.text.isNullOrBlank() }
        if (nonThought.isNotEmpty()) {
            return nonThought.joinToString("\n") { it.text.orEmpty() }
        }
        return parts.lastOrNull { !it.text.isNullOrBlank() }?.text.orEmpty()
    }

    internal fun parseAudioCommandJson(
        rawJson: String,
        enemies: List<EnemySlot>,
        modelUsed: String = ""
    ): AudioCommandResult {
        var cleanJson = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = cleanJson.indexOf('{')
        val lastBrace = cleanJson.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            cleanJson = cleanJson.substring(firstBrace, lastBrace + 1)
        }

        val parsed = runCatching { gson.fromJson(cleanJson, AudioCommandJson::class.java) }.getOrNull()
            ?: run {
                val fallback = VoiceCommandParser.parse(listOf(cleanJson), enemies)
                return AudioCommandResult(
                    heardText = cleanJson.take(60),
                    commands = fallback,
                    modelUsed = modelUsed
                )
            }

        val heard = parsed.heard.orEmpty().trim()
        val directCommands = parsed.commands.orEmpty().mapNotNull { item ->
            val action = when (item.action?.uppercase()?.trim()) {
                "FLASH_DOWN", "NO_FLASH", "FLASH_USED", "FLASH" -> VoiceAction.FLASH_DOWN
                "FLASH_UP", "FLASH_CANCEL", "CANCEL" -> VoiceAction.FLASH_UP
                "ULT_DOWN", "NO_ULT", "ULT_USED", "ULT", "R_DOWN", "NO_R" -> VoiceAction.ULT_DOWN
                "ULT_UP", "ULT_CANCEL", "R_UP" -> VoiceAction.ULT_UP
                "LUCIDITY_ON", "LUCIDITY", "IONIAN_BOOTS" -> VoiceAction.LUCIDITY_ON
                "OBJ_DRAGON_ALLY", "DRAGON_ALLY" -> VoiceAction.OBJ_DRAGON_ALLY
                "OBJ_DRAGON_ENEMY", "DRAGON_ENEMY" -> VoiceAction.OBJ_DRAGON_ENEMY
                "OBJ_DRAGON_CANCEL", "DRAGON_CANCEL" -> VoiceAction.OBJ_DRAGON_CANCEL
                "OBJ_BARON_ALLY", "BARON_ALLY" -> VoiceAction.OBJ_BARON_ALLY
                "OBJ_BARON_ENEMY", "BARON_ENEMY" -> VoiceAction.OBJ_BARON_ENEMY
                "OBJ_BARON_CANCEL", "BARON_CANCEL" -> VoiceAction.OBJ_BARON_CANCEL
                else -> null
            } ?: return@mapNotNull null

            if (!VoiceCommandParser.hasConfirmedActionCue(heard, action)) {
                return@mapNotNull null
            }

            if (action.isObjective) {
                val validCount = item.count?.takeIf { it in 1..4 }
                return@mapNotNull ParsedVoiceCommand(
                    role = EnemyRole.JG,
                    action = action,
                    matchedLabel = heard.ifEmpty { action.labelKo },
                    objectiveCount = validCount
                )
            }

            val role = when (item.role?.uppercase()?.trim()) {
                "TOP", "탑" -> EnemyRole.TOP
                "JG", "JUNGLE", "정글" -> EnemyRole.JG
                "MID", "MIDDLE", "미드" -> EnemyRole.MID
                "BOT", "ADC", "BOTTOM", "원딜", "바텀", "봇" -> EnemyRole.BOT
                "SUP", "SUPPORT", "UTILITY", "서폿", "서포터" -> EnemyRole.SUP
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
            commands = finalCommands,
            modelUsed = modelUsed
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

    private class HttpBadRequestException(msg: String) : IllegalStateException(msg)
    private class HttpNotFoundException(msg: String) : IllegalStateException(msg)
}
