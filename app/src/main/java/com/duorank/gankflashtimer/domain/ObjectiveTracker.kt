package com.duorank.gankflashtimer.domain

enum class ObjectiveKind {
    DRAGON,
    BARON
}

enum class ObjectiveTeam(val labelKo: String) {
    ALLY("우리"),
    ENEMY("상대")
}

data class ObjectiveState(
    val allyDragonCount: Int = 0,
    val enemyDragonCount: Int = 0,
    val isElderPhase: Boolean = false,
    val dragonDownElapsedMs: Long? = null,
    val dragonDownGameSec: Int? = null,
    val dragonEventId: Long = 0L,
    val baronDownElapsedMs: Long? = null,
    val baronDownGameSec: Int? = null,
    val baronEventId: Long = 0L
) {
    val isDragonOnRespawn: Boolean
        get() = dragonDownElapsedMs != null
    val isBaronOnRespawn: Boolean
        get() = baronDownElapsedMs != null
}

data class ObjectiveBriefingMatch(
    val key: String,
    val voiceLine: VoiceLine,
    val bannerTitle: String,
    val bannerDetail: String
)

object ObjectiveTracker {
    const val DRAGON_FIRST_SPAWN_SEC = 300   // 5:00
    const val DRAGON_RESPAWN_SEC = 300       // 5:00
    const val ELDER_RESPAWN_SEC = 360        // 6:00
    const val BARON_FIRST_SPAWN_SEC = 1200   // 20:00
    const val BARON_RESPAWN_SEC = 360        // 6:00

    const val BRIEFING_WARD_SEC = 90         // 1분 30초 전 와드 작업 브리핑
    const val BRIEFING_SOON_SEC = 30         // 30초 전 생성 임박 알림
    private const val WINDOW_HALF_SEC = 4    // [86..90], [26..30]

    fun dragonRespawnDurationSec(isElderPhase: Boolean): Int {
        return if (isElderPhase) ELDER_RESPAWN_SEC else DRAGON_RESPAWN_SEC
    }

    fun remainingDragonSec(state: ObjectiveState, nowElapsedMs: Long): Int? {
        val downMs = state.dragonDownElapsedMs ?: return null
        val durationSec = dragonRespawnDurationSec(state.isElderPhase)
        val elapsedSec = ((nowElapsedMs - downMs).coerceAtLeast(0L) / 1000L).toInt()
        return (durationSec - elapsedSec).coerceAtLeast(0)
    }

    fun returnDragonGameSec(state: ObjectiveState): Int? {
        val downGame = state.dragonDownGameSec ?: return null
        return downGame + dragonRespawnDurationSec(state.isElderPhase)
    }

    fun remainingBaronSec(state: ObjectiveState, nowElapsedMs: Long): Int? {
        val downMs = state.baronDownElapsedMs ?: return null
        val elapsedSec = ((nowElapsedMs - downMs).coerceAtLeast(0L) / 1000L).toInt()
        return (BARON_RESPAWN_SEC - elapsedSec).coerceAtLeast(0)
    }

    fun returnBaronGameSec(state: ObjectiveState): Int? {
        val downGame = state.baronDownGameSec ?: return null
        return downGame + BARON_RESPAWN_SEC
    }

    fun evaluateBriefingsToSpeak(
        state: ObjectiveState,
        gameTimeSec: Int,
        isGameClockRunning: Boolean,
        nowElapsedMs: Long,
        alreadyFiredKeys: Set<String>
    ): List<ObjectiveBriefingMatch> {
        val out = mutableListOf<ObjectiveBriefingMatch>()

        // 1. Dragon / Elder
        val dragonEvent = state.dragonEventId
        val dragonRem = remainingDragonSec(state, nowElapsedMs)
        val dragonEffectiveRem = when {
            dragonRem != null -> dragonRem
            dragonEvent == 0L && (isGameClockRunning || gameTimeSec > 0) && gameTimeSec <= DRAGON_FIRST_SPAWN_SEC ->
                DRAGON_FIRST_SPAWN_SEC - gameTimeSec
            else -> null
        }
        val dragonLabel = if (state.isElderPhase) "장로 드래곤" else "드래곤"
        if (dragonEffectiveRem != null && dragonEffectiveRem > 0) {
            if (dragonEffectiveRem in (BRIEFING_WARD_SEC - WINDOW_HALF_SEC)..BRIEFING_WARD_SEC) {
                val key = "dragon:$dragonEvent:${if (state.isElderPhase) "elder" else "drake"}:90"
                if (key !in alreadyFiredKeys) {
                    out += ObjectiveBriefingMatch(
                        key = key,
                        voiceLine = if (state.isElderPhase) VoiceLine.ELDER_90 else VoiceLine.DRAGON_90,
                        bannerTitle = "$dragonLabel 1분 30초 전 · 시야 작업",
                        bannerDetail = "서폿·정글 합류로 선시야 장악 및 제어와드 체크"
                    )
                }
            }
            if (dragonEffectiveRem in (BRIEFING_SOON_SEC - WINDOW_HALF_SEC)..BRIEFING_SOON_SEC) {
                val key = "dragon:$dragonEvent:${if (state.isElderPhase) "elder" else "drake"}:30"
                if (key !in alreadyFiredKeys) {
                    out += ObjectiveBriefingMatch(
                        key = key,
                        voiceLine = if (state.isElderPhase) VoiceLine.ELDER_30 else VoiceLine.DRAGON_30,
                        bannerTitle = "$dragonLabel 30초 전 · 곧 생성",
                        bannerDetail = "오브젝트 교전 포지션 및 강타·궁극기 체크"
                    )
                }
            }
        }

        // 2. Baron Nashor
        val baronEvent = state.baronEventId
        val baronRem = remainingBaronSec(state, nowElapsedMs)
        val baronEffectiveRem = when {
            baronRem != null -> baronRem
            baronEvent == 0L && (isGameClockRunning || gameTimeSec > 0) && gameTimeSec <= BARON_FIRST_SPAWN_SEC ->
                BARON_FIRST_SPAWN_SEC - gameTimeSec
            else -> null
        }
        if (baronEffectiveRem != null && baronEffectiveRem > 0) {
            if (baronEffectiveRem in (BRIEFING_WARD_SEC - WINDOW_HALF_SEC)..BRIEFING_WARD_SEC) {
                val key = "baron:$baronEvent:90"
                if (key !in alreadyFiredKeys) {
                    out += ObjectiveBriefingMatch(
                        key = key,
                        voiceLine = VoiceLine.BARON_90,
                        bannerTitle = "바론 1분 30초 전 · 시야 작업",
                        bannerDetail = "바론 둥지 주변 선시야 장악 및 렌즈·제어와드 체크"
                    )
                }
            }
            if (baronEffectiveRem in (BRIEFING_SOON_SEC - WINDOW_HALF_SEC)..BRIEFING_SOON_SEC) {
                val key = "baron:$baronEvent:30"
                if (key !in alreadyFiredKeys) {
                    out += ObjectiveBriefingMatch(
                        key = key,
                        voiceLine = VoiceLine.BARON_30,
                        bannerTitle = "바론 30초 전 · 곧 생성",
                        bannerDetail = "바론 앞 합류 및 텔포·강타 체크"
                    )
                }
            }
        }

        return out
    }
}
