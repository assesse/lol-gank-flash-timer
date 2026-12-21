package com.duorank.gankflashtimer

import com.duorank.gankflashtimer.data.RiotSpectatorClient
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.InGamePollReason
import com.duorank.gankflashtimer.domain.MatchAutoSyncPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchAutoSyncPolicyTest {

    @Test
    fun estimateGameTimeSec_loadingScreenReturnsNull() {
        val now = 1_760_000_000_000L
        assertNull(
            MatchAutoSyncPolicy.estimateGameTimeSec(
                gameStartTimeMs = 0L,
                gameLengthSec = 0,
                nowEpochMs = now
            )
        )
    }

    @Test
    fun estimateGameTimeSec_prefersServerGameLengthOverLocalClock() {
        val now = 1_760_000_060_000L
        val estimated = MatchAutoSyncPolicy.estimateGameTimeSec(
            gameStartTimeMs = now - 12_000L,
            gameLengthSec = 42,
            nowEpochMs = now
        )
        assertEquals(42, estimated)
    }

    @Test
    fun estimateGameTimeSec_usesGameStartTimeWhenGameLengthZero() {
        val now = 1_760_000_000_000L
        assertEquals(
            4,
            MatchAutoSyncPolicy.estimateGameTimeSec(
                gameStartTimeMs = now - 4_200L,
                gameLengthSec = 0,
                nowEpochMs = now
            )
        )
        assertEquals(
            0,
            MatchAutoSyncPolicy.estimateGameTimeSec(
                gameStartTimeMs = now,
                gameLengthSec = 0,
                nowEpochMs = now
            )
        )
        // Slight negative clock skew within tolerance clamps to 0
        assertEquals(
            0,
            MatchAutoSyncPolicy.estimateGameTimeSec(
                gameStartTimeMs = now + 2_000L,
                gameLengthSec = 0,
                nowEpochMs = now
            )
        )
    }

    @Test
    fun nextInGamePoll_handlesLoadingClockSyncAndCap() {
        val sync = MatchAutoSyncPolicy.nextInGamePoll(
            effectiveElapsedSec = 0,
            hasClockSynced = false,
            isClockManuallyAdjusted = false,
            loadingSyncAttempts = 0,
            consecutiveNotFoundCount = 0
        )
        assertEquals(10, sync.delaySec)
        assertEquals(InGamePollReason.LOADING_CLOCK_SYNC, sync.reason)

        // After 18 loading sync attempts (~3 min), transition to remake check window
        val capped = MatchAutoSyncPolicy.nextInGamePoll(
            effectiveElapsedSec = 0,
            hasClockSynced = false,
            isClockManuallyAdjusted = false,
            loadingSyncAttempts = MatchAutoSyncPolicy.MAX_LOADING_CLOCK_ATTEMPTS,
            consecutiveNotFoundCount = 0
        )
        assertEquals(225, capped.delaySec)
        assertEquals(InGamePollReason.REMAKE_WINDOW_CHECK, capped.reason)

        // Manual clock adjustment skips loading sync immediately
        val manual = MatchAutoSyncPolicy.nextInGamePoll(
            effectiveElapsedSec = 30,
            hasClockSynced = false,
            isClockManuallyAdjusted = true,
            loadingSyncAttempts = 0,
            consecutiveNotFoundCount = 0
        )
        assertEquals(195, manual.delaySec)
        assertEquals(InGamePollReason.REMAKE_WINDOW_CHECK, manual.reason)
    }

    @Test
    fun nextInGamePoll_followsSurrenderAndRemakeWindows() {
        val beforeRemake = MatchAutoSyncPolicy.nextInGamePoll(30, true, false, 0, 0)
        assertEquals(195, beforeRemake.delaySec)
        assertEquals(InGamePollReason.REMAKE_WINDOW_CHECK, beforeRemake.reason)

        val secondRemake = MatchAutoSyncPolicy.nextInGamePoll(225, true, false, 0, 0)
        assertEquals(40, secondRemake.delaySec)
        assertEquals(InGamePollReason.REMAKE_WINDOW_CHECK, secondRemake.reason)

        // Silent window from 4:25 until 15:20 (655s sleep, 0 API calls)
        val silentToEarlyFf = MatchAutoSyncPolicy.nextInGamePoll(265, true, false, 0, 0)
        assertEquals(655, silentToEarlyFf.delaySec)
        assertEquals(InGamePollReason.EARLY_FF_CHECK, silentToEarlyFf.reason)

        val earlyFf = MatchAutoSyncPolicy.nextInGamePoll(920, true, false, 0, 0)
        assertEquals(90, earlyFf.delaySec)
        assertEquals(InGamePollReason.EARLY_FF_CHECK, earlyFf.reason)

        val midGame = MatchAutoSyncPolicy.nextInGamePoll(1200, true, false, 0, 0)
        assertEquals(60, midGame.delaySec)
        assertEquals(InGamePollReason.MID_GAME_END_CHECK, midGame.reason)

        val lateGame = MatchAutoSyncPolicy.nextInGamePoll(1800, true, false, 0, 0)
        assertEquals(45, lateGame.delaySec)
        assertEquals(InGamePollReason.LATE_GAME_END_CHECK, lateGame.reason)
    }

    @Test
    fun nextInGamePoll_overridesWindowForEndConfirmRetry() {
        val retry = MatchAutoSyncPolicy.nextInGamePoll(
            effectiveElapsedSec = 265,
            hasClockSynced = true,
            isClockManuallyAdjusted = false,
            loadingSyncAttempts = 0,
            consecutiveNotFoundCount = 1
        )
        assertEquals(8, retry.delaySec)
        assertEquals(InGamePollReason.END_CONFIRM_RETRY, retry.reason)
    }

    @Test
    fun autoEnterAndEndConfirmationRules() {
        assertFalse(MatchAutoSyncPolicy.shouldAutoEnterMatch(detectedGameId = 999L, dismissedGameId = 999L))
        assertTrue(MatchAutoSyncPolicy.shouldAutoEnterMatch(detectedGameId = 1000L, dismissedGameId = 999L))
        assertTrue(MatchAutoSyncPolicy.shouldAutoEnterMatch(detectedGameId = 999L, dismissedGameId = null))

        assertFalse(MatchAutoSyncPolicy.shouldConfirmGameEnded(0))
        assertFalse(MatchAutoSyncPolicy.shouldConfirmGameEnded(1))
        assertTrue(MatchAutoSyncPolicy.shouldConfirmGameEnded(2))
        assertTrue(MatchAutoSyncPolicy.shouldConfirmGameEnded(3))
    }

    @Test
    fun parseSpectatorJson_extractsGameIdAndGameStartTime() {
        val json = """
            {
              "gameId": 7123456789,
              "gameStartTime": 1760000123456,
              "gameLength": 95,
              "participants": [
                {
                  "puuid": "me-puuid",
                  "riotId": "MyName#KR1",
                  "teamId": 100,
                  "spell1Id": 4,
                  "spell2Id": 11,
                  "championId": 64
                },
                {
                  "puuid": "enemy-1",
                  "riotId": "EnemyTop#KR1",
                  "teamId": 200,
                  "spell1Id": 4,
                  "spell2Id": 12,
                  "championId": 122,
                  "perks": { "perkIds": [8347], "perkStyle": 8300, "perkSubStyle": 8400 }
                }
              ]
            }
        """.trimIndent()

        val champions = listOf(
            Champion(id = "LeeSin", key = 64, nameKo = "리 신", tags = listOf("Fighter", "Assassin")),
            Champion(id = "Darius", key = 122, nameKo = "다리우스", tags = listOf("Fighter", "Tank"))
        )

        val client = RiotSpectatorClient()
        val parsed = client.parseSpectatorJson(json, "me-puuid", champions)
        assertEquals(7123456789L, parsed.gameId)
        assertEquals(1760000123456L, parsed.gameStartTimeMs)
        assertEquals(95, parsed.gameLengthSec)
        assertEquals(1, parsed.enemies.size)
        assertTrue(parsed.enemies.first().hasCosmicInsight)
    }
}
