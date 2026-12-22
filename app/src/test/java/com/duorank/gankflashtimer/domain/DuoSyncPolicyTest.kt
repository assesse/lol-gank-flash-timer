package com.duorank.gankflashtimer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DuoSyncPolicyTest {

    @Test
    fun generateRoomCode_matchesUnambiguousSixCharFormat() {
        val rng = Random(42)
        repeat(50) {
            val code = DuoSyncPolicy.generateRoomCode(rng)
            assertEquals(6, code.length)
            assertTrue("Invalid code: $code", DuoSyncPolicy.isValidRoomCode(code))
            assertFalse(code.contains('0'))
            assertFalse(code.contains('O'))
            assertFalse(code.contains('1'))
            assertFalse(code.contains('I'))
        }
    }

    @Test
    fun normalizeAndValidateRoomCode_handlesLowercaseAndPunctuation() {
        assertEquals("AB34CD", DuoSyncPolicy.normalizeRoomCode("ab3-4 cd"))
        assertTrue(DuoSyncPolicy.isValidRoomCode("AB34CD"))
        assertFalse(DuoSyncPolicy.isValidRoomCode("AB34C"))
        assertFalse(DuoSyncPolicy.isValidRoomCode("AB01IO"))
    }

    @Test
    fun serverTimeOffsetConversion_roundTripsAccurately() {
        val nowElapsed = 500_000L
        val nowEpoch = 1_700_000_000_000L
        val serverOffset = 3_500L // server is 3.5s ahead of local clock
        val targetElapsed = 492_000L // 8 seconds ago

        val serverMs = DuoSyncPolicy.elapsedToServerMs(
            targetElapsedMs = targetElapsed,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = serverOffset
        )
        assertEquals(nowEpoch + serverOffset - 8_000L, serverMs)

        val backToElapsed = DuoSyncPolicy.serverToElapsedMs(
            targetServerMs = serverMs,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = serverOffset
        )
        assertEquals(targetElapsed, backToElapsed)
    }

    @Test
    fun serverToElapsedMs_clampsLargeFutureSkewToNow() {
        val nowElapsed = 100_000L
        val nowEpoch = 1_700_000_000_000L
        val futureServerMs = nowEpoch + 10_000L

        val mapped = DuoSyncPolicy.serverToElapsedMs(
            targetServerMs = futureServerMs,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = 0L
        )
        assertEquals(nowElapsed, mapped)
    }

    @Test
    fun resolveFlashMerge_ignoresSelfEchoAndStaleUpdate() {
        val local = EnemySlot(role = EnemyRole.BOT)
        val selfEcho = DuoEnemySlotPayload(
            role = EnemyRole.BOT,
            flashCastServerMs = 1_000_000L,
            flashEventId = 1L,
            flashUpdatedAt = 2_000L,
            flashUpdatedBy = "me"
        )
        assertFalse(
            DuoSyncPolicy.resolveFlashMerge(
                localSlot = local,
                remote = selfEcho,
                myUid = "me",
                lastAppliedFlashAt = 1_000L,
                nowElapsedMs = 50_000L,
                nowEpochMs = 1_005_000L,
                serverTimeOffsetMs = 0L
            ).shouldApply
        )

        val stale = selfEcho.copy(flashUpdatedBy = "duo", flashUpdatedAt = 1_000L)
        assertFalse(
            DuoSyncPolicy.resolveFlashMerge(
                localSlot = local,
                remote = stale,
                myUid = "me",
                lastAppliedFlashAt = 1_000L,
                nowElapsedMs = 50_000L,
                nowEpochMs = 1_005_000L,
                serverTimeOffsetMs = 0L
            ).shouldApply
        )
    }

    @Test
    fun resolveFlashMerge_suppressesDuplicateWithin15sAndKeepsEarlierCast() {
        val nowElapsed = 200_000L
        val nowEpoch = 1_000_000L
        val local = EnemySlot(
            role = EnemyRole.BOT,
            flashCastElapsedMs = nowElapsed - 5_000L,
            flashCastGameSec = 100,
            flashEventId = 10L
        )

        // Remote is earlier (10s ago) within 15s window -> move earlier silently
        val remoteEarlier = DuoEnemySlotPayload(
            role = EnemyRole.BOT,
            flashCastServerMs = nowEpoch - 10_000L,
            flashCastGameSec = 95,
            flashEventId = 20L,
            flashUpdatedAt = 5_000L,
            flashUpdatedBy = "duo"
        )
        val decisionEarlier = DuoSyncPolicy.resolveFlashMerge(
            localSlot = local,
            remote = remoteEarlier,
            myUid = "me",
            lastAppliedFlashAt = 1_000L,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = 0L
        )
        assertTrue(decisionEarlier.shouldApply)
        assertTrue(decisionEarlier.suppressBanner)
        assertFalse(decisionEarlier.shouldPlayConfirmTone)
        assertEquals(nowElapsed - 10_000L, decisionEarlier.castElapsedMs)
        assertEquals(95, decisionEarlier.castGameSec)

        // Remote is later (2s ago) within 15s window -> ignore completely
        val remoteLater = remoteEarlier.copy(
            flashCastServerMs = nowEpoch - 2_000L,
            flashCastGameSec = 103,
            flashEventId = 21L,
            flashUpdatedAt = 6_000L
        )
        val decisionLater = DuoSyncPolicy.resolveFlashMerge(
            localSlot = local,
            remote = remoteLater,
            myUid = "me",
            lastAppliedFlashAt = 5_000L,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = 0L
        )
        assertFalse(decisionLater.shouldApply)
        assertTrue(decisionLater.suppressBanner)
    }

    @Test
    fun resolveFlashMerge_appliesCancelAndLateAdjustViaLww() {
        val nowElapsed = 300_000L
        val nowEpoch = 2_000_000L
        val local = EnemySlot(
            role = EnemyRole.MID,
            flashCastElapsedMs = nowElapsed - 20_000L,
            flashCastGameSec = 120,
            flashEventId = 7L
        )

        val remoteAdjust = DuoEnemySlotPayload(
            role = EnemyRole.MID,
            flashCastServerMs = nowEpoch - 30_000L,
            flashCastGameSec = 110,
            flashEventId = 7L,
            flashUpdatedAt = 2_000L,
            flashUpdatedBy = "duo"
        )
        val adjustDecision = DuoSyncPolicy.resolveFlashMerge(
            localSlot = local,
            remote = remoteAdjust,
            myUid = "me",
            lastAppliedFlashAt = 1_000L,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = 0L
        )
        assertTrue(adjustDecision.shouldApply)
        assertEquals(nowElapsed - 30_000L, adjustDecision.castElapsedMs)
        assertEquals(110, adjustDecision.castGameSec)

        val remoteCancel = remoteAdjust.copy(
            flashCastServerMs = null,
            flashCastGameSec = null,
            flashEventId = 0L,
            flashUpdatedAt = 3_000L
        )
        val cancelDecision = DuoSyncPolicy.resolveFlashMerge(
            localSlot = local,
            remote = remoteCancel,
            myUid = "me",
            lastAppliedFlashAt = 2_000L,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = 0L
        )
        assertTrue(cancelDecision.shouldApply)
        assertNull(cancelDecision.castElapsedMs)
    }

    @Test
    fun resolveUltMerge_appliesNewUltAndSuppressesDuplicateWithin15s() {
        val nowElapsed = 400_000L
        val nowEpoch = 3_000_000L
        val champ = Champion(id = "Ahri", key = 103, nameKo = "아리", ultCd = listOf(130, 105, 80))
        val idleLocal = EnemySlot(role = EnemyRole.MID, champion = champ)

        val remoteUlt = DuoEnemySlotPayload(
            role = EnemyRole.MID,
            championId = "Ahri",
            ultCastServerMs = nowEpoch - 3_000L,
            ultCastGameSec = 360,
            ultEventId = 50L,
            ultUpdatedAt = 1_500L,
            ultUpdatedBy = "duo"
        )
        val fresh = DuoSyncPolicy.resolveUltMerge(
            localSlot = idleLocal,
            remote = remoteUlt,
            myUid = "me",
            lastAppliedUltAt = 0L,
            currentGameTimeSec = 363,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = 0L
        )
        assertTrue(fresh.shouldApply)
        assertFalse(fresh.suppressBanner)
        assertTrue(fresh.shouldPlayConfirmTone)
        assertEquals("듀오 → 미드 노궁", fresh.bannerMessage)

        val coolingLocal = idleLocal.copy(
            ultCastElapsedMs = nowElapsed - 5_000L,
            ultCastGameSec = 358,
            ultEventId = 49L
        )
        val dup = DuoSyncPolicy.resolveUltMerge(
            localSlot = coolingLocal,
            remote = remoteUlt,
            myUid = "me",
            lastAppliedUltAt = 0L,
            currentGameTimeSec = 363,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = 0L
        )
        assertFalse(dup.shouldApply)
        assertTrue(dup.suppressBanner)
    }

    @Test
    fun resolveClockMerge_advancesRunningClockFromServerAnchor() {
        val nowElapsed = 250_000L
        val nowEpoch = 5_000_000L
        val decision = DuoSyncPolicy.resolveClockMerge(
            remote = DuoClockPayload(
                running = true,
                baseSec = 30,
                anchorServerMs = nowEpoch - 12_000L,
                updatedBy = "duo",
                updatedAt = 9_999L
            ),
            myUid = "me",
            lastAppliedClockAt = 1_000L,
            nowElapsedMs = nowElapsed,
            nowEpochMs = nowEpoch,
            serverTimeOffsetMs = 0L
        )
        assertTrue(decision.shouldApply)
        assertTrue(decision.running)
        assertEquals(30, decision.baseSec)
        assertEquals(42, decision.currentGameSec)
        assertEquals(nowElapsed - 12_000L, decision.anchorElapsedMs)
    }

    @Test
    fun shouldPauseLocalRiotPolling_onlyTrueForGuestWithOnlineHost() {
        assertFalse(DuoSyncPolicy.shouldPauseLocalRiotPolling(DuoUiState()))
        assertFalse(
            DuoSyncPolicy.shouldPauseLocalRiotPolling(
                DuoUiState(
                    connectionState = DuoConnectionState.CONNECTED,
                    roomCode = "AB23CD",
                    myRole = DuoMemberRole.HOST,
                    isPartnerOnline = true
                )
            )
        )
        assertFalse(
            DuoSyncPolicy.shouldPauseLocalRiotPolling(
                DuoUiState(
                    connectionState = DuoConnectionState.CONNECTED,
                    roomCode = "AB23CD",
                    myRole = DuoMemberRole.GUEST,
                    isPartnerOnline = false
                )
            )
        )
        assertTrue(
            DuoSyncPolicy.shouldPauseLocalRiotPolling(
                DuoUiState(
                    connectionState = DuoConnectionState.CONNECTED,
                    roomCode = "AB23CD",
                    myRole = DuoMemberRole.GUEST,
                    isPartnerOnline = true
                )
            )
        )
    }
}
