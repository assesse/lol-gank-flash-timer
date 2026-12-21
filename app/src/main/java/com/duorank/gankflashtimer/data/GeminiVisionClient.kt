package com.duorank.gankflashtimer.data

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.KoreanSearch
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

data class ScannedPlayer(
    val role: EnemyRole,
    val champion: Champion?,
    val rawChampionName: String,
    val riotId: String,
    val hasFlash: Boolean,
    val hasSmite: Boolean,
    val hasInspirationTree: Boolean
)

data class LoadingScanResult(
    val modelUsed: String,
    val blueTeam: List<ScannedPlayer>,
    val redTeam: List<ScannedPlayer>
)

data class GeminiModelPreset(
    val modelId: String,
    val labelKo: String,
    val badgeKo: String,
    val descKo: String
)

private data class ModelsListResponse(
    @SerializedName("models") val models: List<ModelItem>? = null
)

private data class ModelItem(
    @SerializedName("name") val name: String? = null,
    @SerializedName("supportedGenerationMethods") val supportedGenerationMethods: List<String>? = null
)

private data class GeminiGenerateResponse(
    @SerializedName("candidates") val candidates: List<GeminiCandidate>? = null
)

private data class GeminiCandidate(
    @SerializedName("content") val content: GeminiContent? = null
)

private data class GeminiContent(
    @SerializedName("parts") val parts: List<GeminiPart>? = null
)

private data class GeminiPart(
    @SerializedName("text") val text: String? = null
)

private data class GeminiLoadingJson(
    @SerializedName("blueTeam") val blueTeam: List<GeminiPlayerJson>? = null,
    @SerializedName("redTeam") val redTeam: List<GeminiPlayerJson>? = null
)

private data class GeminiPlayerJson(
    @SerializedName("role") val role: String? = null,
    @SerializedName("championName") val championName: String? = null,
    @SerializedName("riotId") val riotId: String? = null,
    @SerializedName("hasFlash") val hasFlash: Boolean? = null,
    @SerializedName("hasSmite") val hasSmite: Boolean? = null,
    @SerializedName("hasInspirationTree") val hasInspirationTree: Boolean? = null
)

class GeminiVisionClient {
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun resolveBestFlashModel(apiKey: String): Result<String> =
        listCandidateFlashModels(apiKey).map { it.firstOrNull() ?: FALLBACK_FLASH_MODEL }

    suspend fun listCandidateFlashModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API 키를 입력하세요."))
        }

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?key=$cleanKey")
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gemini 모델 조회 실패 (HTTP ${resp.code}): ${extractErrorSummary(body)}")
                }
                val parsed = gson.fromJson(body, ModelsListResponse::class.java)
                orderCandidateFlashModels(parsed?.models.orEmpty())
            }
        }
    }

    suspend fun probeWorkingFlashModel(
        apiKey: String,
        preferredModel: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API 키를 입력하세요."))
        }

        val discovered = listCandidateFlashModels(cleanKey)
            .getOrDefault(listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash"))
        val candidates = buildList {
            preferredModel?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            addAll(discovered)
            add("gemini-2.5-flash")
            add("gemini-2.5-flash-lite")
            add("gemini-2.0-flash")
        }.distinct().take(5)

        val probeBody = gson.toJson(
            mapOf(
                "contents" to listOf(mapOf("parts" to listOf(mapOf("text" to "ok")))),
                "generationConfig" to mapOf("maxOutputTokens" to 4)
            )
        ).toRequestBody("application/json; charset=utf-8".toMediaType())

        var lastCode = 0
        var lastModel = candidates.firstOrNull().orEmpty()
        var lastErrMsg = "응답 없음"

        for (candidate in candidates) {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$candidate:generateContent?key=$cleanKey")
                .post(probeBody)
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val msg = if (resp.isSuccessful) "OK" else extractGoogleErrorMessage(raw)
                    runCatching {
                        Log.i("GankTimer", "Probe model=$candidate -> HTTP ${resp.code}: $msg")
                    }
                    if (resp.isSuccessful) {
                        return@withContext Result.success(candidate)
                    }
                    lastCode = resp.code
                    lastModel = candidate
                    lastErrMsg = msg
                }
            } catch (t: Throwable) {
                lastModel = candidate
                lastErrMsg = t.message ?: "네트워크 오류"
                runCatching {
                    Log.w("GankTimer", "Probe model=$candidate -> EXCEPTION: $lastErrMsg")
                }
            }
        }

        Result.failure(IllegalStateException("HTTP $lastCode ($lastModel): $lastErrMsg"))
    }

    private fun orderCandidateFlashModels(models: List<ModelItem>): List<String> {
        val candidates = models.mapNotNull { item ->
            val rawName = item.name?.removePrefix("models/") ?: return@mapNotNull null
            val methods = item.supportedGenerationMethods.orEmpty()
            val lower = rawName.lowercase()
            val valid = "generateContent" in methods &&
                "flash" in lower &&
                "tts" !in lower &&
                "image" !in lower &&
                "audio" !in lower &&
                "embedding" !in lower &&
                "live" !in lower
            if (valid) rawName else null
        }

        val preferred = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
            "gemini-2.0-flash-lite",
            "gemini-3.8-flash",
            "gemini-3.6-flash",
            "gemini-3-flash",
            "gemini-flash-latest"
        )
        val ordered = linkedSetOf<String>()
        for (pref in preferred) {
            candidates.filter { it.equals(pref, ignoreCase = true) }.forEach { ordered.add(it) }
            candidates.filter { it.startsWith(pref, ignoreCase = true) }.forEach { ordered.add(it) }
        }
        candidates.sortedDescending().forEach { ordered.add(it) }
        if (ordered.isEmpty()) ordered.add(FALLBACK_FLASH_MODEL)
        return ordered.toList()
    }

    private fun pickBestFlashModel(models: List<ModelItem>): String {
        return orderCandidateFlashModels(models).firstOrNull() ?: FALLBACK_FLASH_MODEL
    }

    suspend fun analyzeLoadingScreen(
        apiKey: String,
        preferredModel: String?,
        bitmap: Bitmap,
        champions: List<Champion>
    ): Result<LoadingScanResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("설정에서 Gemini API 키를 먼저 입력하세요."))
        }

        val base64Jpeg = encodeBitmapToJpegBase64(bitmap)
        var model = preferredModel?.trim().orEmpty()
        if (model.isEmpty()) {
            model = resolveBestFlashModel(cleanKey).getOrDefault(FALLBACK_FLASH_MODEL)
        }

        val firstAttempt = callGenerateContent(cleanKey, model, base64Jpeg, champions)
        if (firstAttempt.isSuccess) return@withContext firstAttempt

        val err = firstAttempt.exceptionOrNull()
        if (err is HttpNotFoundException && model != FALLBACK_FLASH_MODEL) {
            val resolved = resolveBestFlashModel(cleanKey).getOrDefault(FALLBACK_FLASH_MODEL)
            return@withContext callGenerateContent(cleanKey, resolved, base64Jpeg, champions)
        }
        firstAttempt
    }

    private fun callGenerateContent(
        apiKey: String,
        model: String,
        base64Jpeg: String,
        champions: List<Champion>
    ): Result<LoadingScanResult> {
        val payload = mapOf(
            "contents" to listOf(
                mapOf(
                    "parts" to listOf(
                        mapOf("text" to LOADING_SCREEN_PROMPT),
                        mapOf(
                            "inline_data" to mapOf(
                                "mime_type" to "image/jpeg",
                                "data" to base64Jpeg
                            )
                        )
                    )
                )
            ),
            "generationConfig" to mapOf(
                "temperature" to 0.1,
                "responseMimeType" to "application/json"
            )
        )
        val reqBody = gson.toJson(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
            .post(reqBody)
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 404) {
                    throw HttpNotFoundException("모델 $model 없음 (HTTP 404)")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gemini 인식 실패 (HTTP ${resp.code}): ${extractErrorSummary(raw)}")
                }
                val responseObj = gson.fromJson(raw, GeminiGenerateResponse::class.java)
                val text = responseObj?.candidates
                    ?.firstOrNull()
                    ?.content
                    ?.parts
                    ?.firstOrNull()
                    ?.text
                    ?: throw IllegalStateException("Gemini 응답이 비어 있습니다.")

                parseLoadingJson(text, model, champions)
            }
        }
    }

    internal fun parseLoadingJson(
        rawJsonText: String,
        modelUsed: String,
        champions: List<Champion>
    ): LoadingScanResult {
        val cleanJson = rawJsonText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val parsed = gson.fromJson(cleanJson, GeminiLoadingJson::class.java)
            ?: throw IllegalStateException("로딩화면 JSON 파싱에 실패했습니다.")

        val blue = mapTeam(parsed.blueTeam.orEmpty(), champions)
        val red = mapTeam(parsed.redTeam.orEmpty(), champions)

        return LoadingScanResult(
            modelUsed = modelUsed,
            blueTeam = blue,
            redTeam = red
        )
    }

    private fun mapTeam(rawPlayers: List<GeminiPlayerJson>, champions: List<Champion>): List<ScannedPlayer> {
        val roles = EnemyRole.entries
        return roles.mapIndexed { index, defaultRole ->
            val src = rawPlayers.getOrNull(index)
            val role = when (src?.role?.uppercase()?.trim()) {
                "TOP" -> EnemyRole.TOP
                "JG", "JUNGLE" -> EnemyRole.JG
                "MID", "MIDDLE" -> EnemyRole.MID
                "BOT", "ADC", "BOTTOM" -> EnemyRole.BOT
                "SUP", "SUPPORT", "UTILITY" -> EnemyRole.SUP
                else -> defaultRole
            }
            val rawName = src?.championName.orEmpty().trim()
            val matched = if (rawName.isNotEmpty()) KoreanSearch.findBestMatch(champions, rawName) else null
            ScannedPlayer(
                role = role,
                champion = matched,
                rawChampionName = rawName,
                riotId = src?.riotId.orEmpty().trim(),
                hasFlash = src?.hasFlash ?: true,
                hasSmite = src?.hasSmite ?: (role == EnemyRole.JG),
                hasInspirationTree = src?.hasInspirationTree ?: false
            )
        }
    }

    private fun encodeBitmapToJpegBase64(bitmap: Bitmap): String {
        val maxDim = 1600
        val w = bitmap.width
        val h = bitmap.height
        val scaled = if (max(w, h) > maxDim) {
            val scale = maxDim.toFloat() / max(w, h).toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (w * scale).roundToInt().coerceAtLeast(1),
                (h * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        if (scaled !== bitmap) scaled.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    internal fun extractGoogleErrorMessage(raw: String): String {
        val parsedMsg = runCatching {
            val root = JsonParser.parseString(raw).asJsonObject
            val errObj = root.getAsJsonObject("error") ?: return@runCatching null
            val msg = errObj.get("message")?.asString?.trim().orEmpty()
            val status = errObj.get("status")?.asString?.trim().orEmpty()
            if (msg.isNotEmpty() && status.isNotEmpty()) {
                "$msg [$status]"
            } else {
                msg.ifEmpty { status }
            }
        }.getOrNull()
        return parsedMsg?.takeIf { it.isNotBlank() }
            ?: raw.replace("\n", " ").trim().take(160)
    }

    private fun extractErrorSummary(raw: String): String {
        return extractGoogleErrorMessage(raw)
    }

    private class HttpNotFoundException(msg: String) : IllegalStateException(msg)

    companion object {
        const val FALLBACK_FLASH_MODEL = "gemini-2.5-flash"

        val RECOMMENDED_MODEL_PRESETS: List<GeminiModelPreset> = listOf(
            GeminiModelPreset(
                modelId = "",
                labelKo = "자동 선택 (권장)",
                badgeKo = "균형",
                descKo = "사용 가능한 최신 Flash 모델 자동 탐색"
            ),
            GeminiModelPreset(
                modelId = "gemini-2.5-flash-lite",
                labelKo = "Gemini 2.5 Flash-Lite",
                badgeKo = "초저비용 · 최고속",
                descKo = "가장 저렴하고 빠름 · 음성/로딩 일상용"
            ),
            GeminiModelPreset(
                modelId = "gemini-2.5-flash",
                labelKo = "Gemini 2.5 Flash",
                badgeKo = "고정확 · 균형",
                descKo = "음성/소음 판별 · 로딩 인식 정확도 최우선"
            ),
            GeminiModelPreset(
                modelId = "gemini-2.0-flash",
                labelKo = "Gemini 2.0 Flash",
                badgeKo = "저비용 · 안정",
                descKo = "빠른 응답과 안정적인 멀티모달 인식"
            ),
            GeminiModelPreset(
                modelId = "gemini-2.0-flash-lite",
                labelKo = "Gemini 2.0 Flash-Lite",
                badgeKo = "최저가 · 초경량",
                descKo = "최소 비용으로 빠르게 동작"
            )
        )

        private val LOADING_SCREEN_PROMPT = """
            Analyze this League of Legends 5v5 game loading screen photo.
            Top row (5 cards left-to-right) = blueTeam (TOP, JG, MID, BOT, SUP).
            Bottom row (5 cards left-to-right) = redTeam (TOP, JG, MID, BOT, SUP).
            For each player card, inspect:
            1. championName: Official Korean or English champion name (e.g. 자헨, 리 신, 카서스, 징크스, 쓰레쉬).
            2. riotId: Summoner name and tag if visible (e.g. "Hide on bush#KR1", else "").
            3. hasFlash: true if one of the two summoner spells is Flash (점멸, yellow teleporting person icon).
            4. hasSmite: true if one of the two summoner spells is Smite (강타, orange/yellow lightning bolt).
            5. hasInspirationTree: true ONLY if either the primary keystone rune OR the small secondary rune tree icon is Inspiration (영감, light-blue hextech star/hourglass shape like 빙결 강화, 봉인 풀린 주문서, 선제공격, or the sky-blue star secondary icon).

            Return strictly valid JSON with keys "blueTeam" (array of 5) and "redTeam" (array of 5):
            {
              "blueTeam": [
                {"role":"TOP","championName":"","riotId":"","hasFlash":true,"hasSmite":false,"hasInspirationTree":false}
              ],
              "redTeam": [
                {"role":"TOP","championName":"","riotId":"","hasFlash":true,"hasSmite":false,"hasInspirationTree":false}
              ]
            }
        """.trimIndent()
    }
}
