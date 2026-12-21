package com.duorank.gankflashtimer.domain

enum class InGamePollReason {
    LOADING_CLOCK_SYNC,
    END_CONFIRM_RETRY,
    REMAKE_WINDOW_CHECK,
    EARLY_FF_CHECK,
    MID_GAME_END_CHECK,
    LATE_GAME_END_CHECK
}

data class NextPollDecision(
    val delaySec: Int,
    val reason: InGamePollReason
)

object MatchAutoSyncPolicy {
    const val SETUP_POLL_INTERVAL_SEC = 15
    const val MID_GAME_FALLBACK_MIN_SEC = 180  // 3:00+ genuine mid-game join fallback (avoids loading-time skew)
    const val LOADING_CLOCK_POLL_INTERVAL_SEC = 10
    const val MAX_LOADING_CLOCK_ATTEMPTS = 18

    const val REMAKE_FIRST_CHECK_SEC = 225     // 3:45 (after 3:00 remake resolves)
    const val REMAKE_SECOND_CHECK_SEC = 265    // 4:25 (secondary remake buffer)
    const val EARLY_FF_FIRST_CHECK_SEC = 920   // 15:20 (20s after 15:00 early FF unlocks)
    const val EARLY_FF_INTERVAL_SEC = 90       // 15:20 ~ 19:59
    const val NORMAL_FF_START_SEC = 1200       // 20:00
    const val NORMAL_FF_INTERVAL_SEC = 60      // 20:00 ~ 29:59
    const val LATE_GAME_START_SEC = 1800       // 30:00+
    const val LATE_GAME_INTERVAL_SEC = 45      // 30:00+

    const val END_CONFIRM_RETRY_SEC = 8        // 2-strike verification retry after first 404
    const val RATE_LIMIT_BACKOFF_SEC = 60
    const val TRANSIENT_ERROR_BACKOFF_SEC = 30

    private const val MIN_WINDOW_DELAY_SEC = 15
    private const val MAX_REASONABLE_GAME_MS = 7_200_000L // 2h sanity ceiling
    private const val CLOCK_SKEW_TOLERANCE_MS = -5_000L

    fun estimateGameTimeSec(
        gameStartTimeMs: Long,
        gameLengthSec: Int,
        nowEpochMs: Long
    ): Int? {
        if (gameLengthSec > 0) {
            return gameLengthSec
        }
        if (gameStartTimeMs > 0L) {
            val diffMs = nowEpochMs - gameStartTimeMs
            if (diffMs in CLOCK_SKEW_TOLERANCE_MS..MAX_REASONABLE_GAME_MS) {
                return (diffMs / 1000L).toInt().coerceAtLeast(0)
            }
        }
        return null
    }

    /**
     * Returns an estimated game clock ONLY for genuine mid-game joins (>= 3:00),
     * because Riot Spectator-v5 includes loading-screen duration in gameLength/gameStartTime.
     * Fresh matches (< 3:00) return null so the app waits at 00:00 for exact announcer voice sync.
     */
    fun estimateMidGameClockSec(
        gameStartTimeMs: Long,
        gameLengthSec: Int,
        nowEpochMs: Long
    ): Int? {
        val est = estimateGameTimeSec(gameStartTimeMs, gameLengthSec, nowEpochMs) ?: return null
        return est.takeIf { it >= MID_GAME_FALLBACK_MIN_SEC }
    }

    fun nextInGamePoll(
        effectiveElapsedSec: Int,
        hasClockSynced: Boolean = true,
        isClockManuallyAdjusted: Boolean = false,
        loadingSyncAttempts: Int = 0,
        consecutiveNotFoundCount: Int = 0
    ): NextPollDecision {
        if (consecutiveNotFoundCount >= 1) {
            return NextPollDecision(
                delaySec = END_CONFIRM_RETRY_SEC,
                reason = InGamePollReason.END_CONFIRM_RETRY
            )
        }
        return when {
            effectiveElapsedSec < REMAKE_FIRST_CHECK_SEC -> NextPollDecision(
                delaySec = (REMAKE_FIRST_CHECK_SEC - effectiveElapsedSec).coerceAtLeast(MIN_WINDOW_DELAY_SEC),
                reason = InGamePollReason.REMAKE_WINDOW_CHECK
            )
            effectiveElapsedSec < REMAKE_SECOND_CHECK_SEC -> NextPollDecision(
                delaySec = (REMAKE_SECOND_CHECK_SEC - effectiveElapsedSec).coerceAtLeast(MIN_WINDOW_DELAY_SEC),
                reason = InGamePollReason.REMAKE_WINDOW_CHECK
            )
            effectiveElapsedSec < EARLY_FF_FIRST_CHECK_SEC -> NextPollDecision(
                delaySec = (EARLY_FF_FIRST_CHECK_SEC - effectiveElapsedSec).coerceAtLeast(MIN_WINDOW_DELAY_SEC),
                reason = InGamePollReason.EARLY_FF_CHECK
            )
            effectiveElapsedSec < NORMAL_FF_START_SEC -> NextPollDecision(
                delaySec = EARLY_FF_INTERVAL_SEC,
                reason = InGamePollReason.EARLY_FF_CHECK
            )
            effectiveElapsedSec < LATE_GAME_START_SEC -> NextPollDecision(
                delaySec = NORMAL_FF_INTERVAL_SEC,
                reason = InGamePollReason.MID_GAME_END_CHECK
            )
            else -> NextPollDecision(
                delaySec = LATE_GAME_INTERVAL_SEC,
                reason = InGamePollReason.LATE_GAME_END_CHECK
            )
        }
    }

    fun shouldAutoEnterMatch(
        detectedGameId: Long,
        dismissedGameId: Long?
    ): Boolean {
        if (detectedGameId > 0L && dismissedGameId != null && detectedGameId == dismissedGameId) {
            return false
        }
        return true
    }

    fun shouldConfirmGameEnded(consecutiveNotFoundCount: Int): Boolean {
        return consecutiveNotFoundCount >= 2
    }
}
