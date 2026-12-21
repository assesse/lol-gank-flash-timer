package com.duorank.gankflashtimer.domain

import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class RiotPortalSnapshot(
    val isLoggedIn: Boolean = false,
    val hasLoginLink: Boolean = false,
    val apiKey: String? = null,
    val expiryText: String? = null,
    val hasRegenerateForm: Boolean = false,
    val regenRequestedRecently: Boolean = false
)

enum class KeyCaptureDecision {
    IGNORE,
    SAME_AS_SAVED,
    CANDIDATE_READY,
    AUTO_APPLY
}

object RiotKeyExtractor {
    const val RIOT_PROPAGATION_WINDOW_MS = 180_000L
    private const val ONE_HOUR_MS = 3_600_000L
    private const val ONE_MINUTE_MS = 60_000L
    private const val ONE_DAY_MS = 86_400_000L

    val RIOT_KEY_REGEX: Regex = Regex(
        """RGAPI-[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}""",
        RegexOption.IGNORE_CASE
    )

    fun extractFirstKey(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val match = RIOT_KEY_REGEX.find(raw) ?: return null
        return "RGAPI-" + match.value.substring(6)
    }

    fun maskKey(key: String): String {
        val clean = key.trim()
        if (clean.length < 16) return clean
        return "${clean.take(10)}…${clean.takeLast(4)}"
    }

    fun decideDomCapture(
        detectedKey: String?,
        savedKey: String,
        initialPortalKey: String?,
        regenRequestedRecently: Boolean = false,
        sawPortalWithoutKey: Boolean = false
    ): KeyCaptureDecision {
        val cleanDetected = extractFirstKey(detectedKey) ?: return KeyCaptureDecision.IGNORE
        if (cleanDetected.equals(savedKey.trim(), ignoreCase = true)) {
            return KeyCaptureDecision.SAME_AS_SAVED
        }
        if (regenRequestedRecently ||
            sawPortalWithoutKey ||
            (initialPortalKey != null && !cleanDetected.equals(initialPortalKey.trim(), ignoreCase = true))
        ) {
            return KeyCaptureDecision.AUTO_APPLY
        }
        return KeyCaptureDecision.CANDIDATE_READY
    }

    fun decideClipboardCapture(
        clipboardKey: String?,
        savedKey: String
    ): KeyCaptureDecision {
        val cleanClip = extractFirstKey(clipboardKey) ?: return KeyCaptureDecision.IGNORE
        if (cleanClip.equals(savedKey.trim(), ignoreCase = true)) {
            return KeyCaptureDecision.SAME_AS_SAVED
        }
        return KeyCaptureDecision.AUTO_APPLY
    }

    fun isWithinPropagationWindow(
        updatedAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        windowMs: Long = RIOT_PROPAGATION_WINDOW_MS
    ): Boolean {
        return updatedAtMs > 0L && (nowMs - updatedAtMs) in 0L..windowMs
    }

    fun formatKeyAgeHint(
        updatedAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        if (updatedAtMs <= 0L || nowMs < updatedAtMs) return null
        val elapsedMs = nowMs - updatedAtMs
        return when {
            elapsedMs < RIOT_PROPAGATION_WINDOW_MS -> {
                "마지막 갱신: 방금 전 (서버 반영에 1~2분 소요)"
            }
            elapsedMs < ONE_HOUR_MS -> {
                val mins = (elapsedMs / ONE_MINUTE_MS).toInt().coerceAtLeast(1)
                "마지막 갱신: ${mins}분 전"
            }
            elapsedMs < ONE_DAY_MS -> {
                val hours = (elapsedMs / ONE_HOUR_MS).toInt().coerceAtLeast(1)
                "마지막 갱신: ${hours}시간 전 (약 ${24 - hours}시간 남음)"
            }
            else -> {
                val hours = (elapsedMs / ONE_HOUR_MS).toInt().coerceAtLeast(24)
                "마지막 갱신: ${hours}시간 전 (만료 예상 · 갱신 필요)"
            }
        }
    }

    fun parsePortalSnapshot(rawJsResult: String?): RiotPortalSnapshot? {
        if (rawJsResult.isNullOrBlank() || rawJsResult.trim() == "null") return null
        return runCatching {
            val outer = JsonParser.parseString(rawJsResult)
            val obj: JsonObject = when {
                outer.isJsonObject -> outer.asJsonObject
                outer.isJsonPrimitive && outer.asJsonPrimitive.isString -> {
                    val inner = JsonParser.parseString(outer.asString)
                    if (inner.isJsonObject) inner.asJsonObject else return null
                }
                else -> return null
            }

            val loggedIn = obj.get("loggedIn")?.takeIf { !it.isJsonNull }?.asBoolean ?: false
            val hasLoginLink = obj.get("hasLoginLink")?.takeIf { !it.isJsonNull }?.asBoolean ?: false
            val rawKey = obj.get("apiKey")?.takeIf { !it.isJsonNull }?.asString
            val rawExpiry = obj.get("expiryText")?.takeIf { !it.isJsonNull }?.asString
            val hasRegenerateForm = obj.get("hasRegenerateForm")?.takeIf { !it.isJsonNull }?.asBoolean ?: false
            val regenRequestedRecently = obj.get("regenRequestedRecently")?.takeIf { !it.isJsonNull }?.asBoolean ?: false

            RiotPortalSnapshot(
                isLoggedIn = loggedIn,
                hasLoginLink = hasLoginLink,
                apiKey = extractFirstKey(rawKey),
                expiryText = rawExpiry?.trim()?.takeIf { it.isNotEmpty() },
                hasRegenerateForm = hasRegenerateForm,
                regenRequestedRecently = regenRequestedRecently
            )
        }.getOrNull()
    }

    fun shouldAutoRedirectToLogin(
        snapshot: RiotPortalSnapshot,
        alreadyRedirected: Boolean
    ): Boolean {
        return !alreadyRedirected &&
            snapshot.hasLoginLink &&
            !snapshot.isLoggedIn &&
            !snapshot.hasRegenerateForm &&
            snapshot.apiKey == null
    }

    fun formatPortalExpiryLabel(expiryText: String?): String? {
        val cleaned = expiryText
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val lower = cleaned.lowercase()
        return if ("expired" in lower && "not expired" !in lower) {
            "포털 키 만료됨 (아래에서 재발급 필요)"
        } else {
            "포털 만료: ${cleaned.take(64)}"
        }
    }
}
