package com.duorank.gankflashtimer.domain

enum class FlashVoiceType {
    SOON_30S,
    UP,
    ULT_UP
}

data class FlashVoiceEvent(
    val roles: List<EnemyRole>,
    val type: FlashVoiceType,
    val textKo: String,
    val cacheKey: String
)

/**
 * Evaluates all active Flash timers and coalesces multiple lanes returning within a few seconds
 * into a single polite Korean announcement (e.g. "원딜, 서폿 플 돌았습니다.").
 */
object FlashVoiceBatcher {
    const val COALESCE_30S_WINDOW_SEC = 8
    const val COALESCE_UP_WINDOW_SEC = 6

    fun buildFlashText(roles: List<EnemyRole>, type: FlashVoiceType): String {
        val ordered = EnemyRole.entries.filter { it in roles }
        val joined = ordered.joinToString(", ") { it.spokenKo }
        return when (type) {
            FlashVoiceType.SOON_30S -> "$joined 플 30초 남았습니다."
            FlashVoiceType.UP -> "$joined 플 돌았습니다."
            FlashVoiceType.ULT_UP -> "$joined 궁 돌았습니다."
        }
    }

    fun buildCacheKey(roles: List<EnemyRole>, type: FlashVoiceType): String {
        val ordered = EnemyRole.entries.filter { it in roles }
        val suffix = ordered.joinToString("_") { it.label.lowercase() }
        val prefix = when (type) {
            FlashVoiceType.SOON_30S -> "flash_30s"
            FlashVoiceType.UP -> "flash_up"
            FlashVoiceType.ULT_UP -> "ult_up"
        }
        return "${prefix}_$suffix"
    }

    fun evaluate(
        enemies: List<EnemySlot>,
        remainingByRole: Map<EnemyRole, Int>,
        announced30sEventIds: MutableMap<EnemyRole, Long>,
        announcedUpEventIds: MutableMap<EnemyRole, Long>
    ): List<FlashVoiceEvent> {
        val events = mutableListOf<FlashVoiceEvent>()

        // Pass 1: Flash UP (highest priority). Gather any role <= 0 AND nearby roles within COALESCE_UP_WINDOW_SEC.
        val activeSlots = enemies.filter { it.isFlashOnCooldown && it.flashEventId > 0L }
        val dueUp = activeSlots.filter { slot ->
            val rem = remainingByRole[slot.role] ?: Int.MAX_VALUE
            rem <= 0 && announcedUpEventIds[slot.role] != slot.flashEventId
        }
        if (dueUp.isNotEmpty()) {
            val coalescedUp = activeSlots.filter { slot ->
                val rem = remainingByRole[slot.role] ?: Int.MAX_VALUE
                rem in 0..COALESCE_UP_WINDOW_SEC && announcedUpEventIds[slot.role] != slot.flashEventId
            }
            val roles = EnemyRole.entries.filter { r -> coalescedUp.any { it.role == r } }
            for (slot in coalescedUp) {
                announcedUpEventIds[slot.role] = slot.flashEventId
                announced30sEventIds[slot.role] = slot.flashEventId
            }
            events.add(
                FlashVoiceEvent(
                    roles = roles,
                    type = FlashVoiceType.UP,
                    textKo = buildFlashText(roles, FlashVoiceType.UP),
                    cacheKey = buildCacheKey(roles, FlashVoiceType.UP)
                )
            )
        }

        // Pass 2: 30s warning. Gather any role in 1..30 AND nearby roles within 30 + COALESCE_30S_WINDOW_SEC.
        val due30s = activeSlots.filter { slot ->
            val rem = remainingByRole[slot.role] ?: Int.MAX_VALUE
            rem in 1..30 &&
                announced30sEventIds[slot.role] != slot.flashEventId &&
                announcedUpEventIds[slot.role] != slot.flashEventId
        }
        if (due30s.isNotEmpty()) {
            val coalesced30s = activeSlots.filter { slot ->
                val rem = remainingByRole[slot.role] ?: Int.MAX_VALUE
                rem in 1..(30 + COALESCE_30S_WINDOW_SEC) &&
                    announced30sEventIds[slot.role] != slot.flashEventId &&
                    announcedUpEventIds[slot.role] != slot.flashEventId
            }
            val roles = EnemyRole.entries.filter { r -> coalesced30s.any { it.role == r } }
            for (slot in coalesced30s) {
                announced30sEventIds[slot.role] = slot.flashEventId
            }
            events.add(
                FlashVoiceEvent(
                    roles = roles,
                    type = FlashVoiceType.SOON_30S,
                    textKo = buildFlashText(roles, FlashVoiceType.SOON_30S),
                    cacheKey = buildCacheKey(roles, FlashVoiceType.SOON_30S)
                )
            )
        }

        return events
    }

    /**
     * Predicts upcoming dynamic multi-role or single-role announcements ~40..48s / 8..15s ahead
     * so Gemini TTS clips can be pre-cached in the background before they trigger.
     */
    fun upcomingToPrefetch(
        enemies: List<EnemySlot>,
        remainingByRole: Map<EnemyRole, Int>,
        announced30sEventIds: Map<EnemyRole, Long>,
        announcedUpEventIds: Map<EnemyRole, Long>
    ): List<FlashVoiceEvent> {
        val activeSlots = enemies.filter { it.isFlashOnCooldown && it.flashEventId > 0L }
        val out = mutableListOf<FlashVoiceEvent>()

        val near30s = activeSlots.filter { slot ->
            val rem = remainingByRole[slot.role] ?: Int.MAX_VALUE
            rem in 32..48 && announced30sEventIds[slot.role] != slot.flashEventId
        }
        if (near30s.isNotEmpty()) {
            val minRem = near30s.minOf { remainingByRole[it.role] ?: 999 }
            val batch = near30s.filter { (remainingByRole[it.role] ?: 999) <= minRem + COALESCE_30S_WINDOW_SEC }
            val roles = EnemyRole.entries.filter { r -> batch.any { it.role == r } }
            out.add(
                FlashVoiceEvent(
                    roles = roles,
                    type = FlashVoiceType.SOON_30S,
                    textKo = buildFlashText(roles, FlashVoiceType.SOON_30S),
                    cacheKey = buildCacheKey(roles, FlashVoiceType.SOON_30S)
                )
            )
        }

        val nearUp = activeSlots.filter { slot ->
            val rem = remainingByRole[slot.role] ?: Int.MAX_VALUE
            rem in 5..16 && announcedUpEventIds[slot.role] != slot.flashEventId
        }
        if (nearUp.isNotEmpty()) {
            val minRem = nearUp.minOf { remainingByRole[it.role] ?: 999 }
            val batch = nearUp.filter { (remainingByRole[it.role] ?: 999) <= minRem + COALESCE_UP_WINDOW_SEC }
            val roles = EnemyRole.entries.filter { r -> batch.any { it.role == r } }
            out.add(
                FlashVoiceEvent(
                    roles = roles,
                    type = FlashVoiceType.UP,
                    textKo = buildFlashText(roles, FlashVoiceType.UP),
                    cacheKey = buildCacheKey(roles, FlashVoiceType.UP)
                )
            )
        }
        return out
    }

    fun evaluateUltUp(
        enemies: List<EnemySlot>,
        remainingUltByRole: Map<EnemyRole, Int>,
        announcedUltUpEventIds: MutableMap<EnemyRole, Long>
    ): FlashVoiceEvent? {
        val activeSlots = enemies.filter { it.isUltOnCooldown && it.ultEventId > 0L }
        val dueUp = activeSlots.filter { slot ->
            val rem = remainingUltByRole[slot.role] ?: Int.MAX_VALUE
            rem <= 0 && announcedUltUpEventIds[slot.role] != slot.ultEventId
        }
        if (dueUp.isEmpty()) return null
        val coalescedUp = activeSlots.filter { slot ->
            val rem = remainingUltByRole[slot.role] ?: Int.MAX_VALUE
            rem in 0..COALESCE_UP_WINDOW_SEC && announcedUltUpEventIds[slot.role] != slot.ultEventId
        }
        val roles = EnemyRole.entries.filter { r -> coalescedUp.any { it.role == r } }
        for (slot in coalescedUp) {
            announcedUltUpEventIds[slot.role] = slot.ultEventId
        }
        return FlashVoiceEvent(
            roles = roles,
            type = FlashVoiceType.ULT_UP,
            textKo = buildFlashText(roles, FlashVoiceType.ULT_UP),
            cacheKey = buildCacheKey(roles, FlashVoiceType.ULT_UP)
        )
    }

    fun upcomingUltToPrefetch(
        enemies: List<EnemySlot>,
        remainingUltByRole: Map<EnemyRole, Int>,
        announcedUltUpEventIds: Map<EnemyRole, Long>
    ): FlashVoiceEvent? {
        val activeSlots = enemies.filter { it.isUltOnCooldown && it.ultEventId > 0L }
        val nearUp = activeSlots.filter { slot ->
            val rem = remainingUltByRole[slot.role] ?: Int.MAX_VALUE
            rem in 5..16 && announcedUltUpEventIds[slot.role] != slot.ultEventId
        }
        if (nearUp.isEmpty()) return null
        val minRem = nearUp.minOf { remainingUltByRole[it.role] ?: 999 }
        val batch = nearUp.filter { (remainingUltByRole[it.role] ?: 999) <= minRem + COALESCE_UP_WINDOW_SEC }
        val roles = EnemyRole.entries.filter { r -> batch.any { it.role == r } }
        return FlashVoiceEvent(
            roles = roles,
            type = FlashVoiceType.ULT_UP,
            textKo = buildFlashText(roles, FlashVoiceType.ULT_UP),
            cacheKey = buildCacheKey(roles, FlashVoiceType.ULT_UP)
        )
    }
}
