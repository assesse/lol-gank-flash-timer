package com.duorank.gankflashtimer.domain

import kotlin.math.abs
import kotlin.random.Random

data class FlashMergeDecision(
    val shouldApply: Boolean,
    val castElapsedMs: Long? = null,
    val castGameSec: Int? = null,
    val eventId: Long = 0L,
    val bannerMessage: String? = null,
    val suppressBanner: Boolean = false,
    val shouldPlayConfirmTone: Boolean = false
)

data class UltMergeDecision(
    val shouldApply: Boolean,
    val castElapsedMs: Long? = null,
    val castGameSec: Int? = null,
    val eventId: Long = 0L,
    val bannerMessage: String? = null,
    val suppressBanner: Boolean = false,
    val shouldPlayConfirmTone: Boolean = false
)

data class ClockMergeDecision(
    val shouldApply: Boolean,
    val running: Boolean = false,
    val baseSec: Int = 0,
    val anchorElapsedMs: Long = 0L,
    val currentGameSec: Int = 0,
    val bannerMessage: String? = null
)

object DuoSyncPolicy {
    const val ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val ROOM_CODE_LENGTH = 6
    const val DUPLICATE_COOLDOWN_WINDOW_MS = 15_000L
    const val MAX_FUTURE_SKEW_MS = 2_000L

    private val ROOM_CODE_REGEX = Regex("^[A-Z2-9]{6}$")

    fun generateRoomCode(random: Random = Random.Default): String {
        return buildString(ROOM_CODE_LENGTH) {
            repeat(ROOM_CODE_LENGTH) {
                append(ROOM_CODE_ALPHABET[random.nextInt(ROOM_CODE_ALPHABET.length)])
            }
        }
    }

    fun normalizeRoomCode(raw: String): String {
        return raw.uppercase()
            .filter { it.isLetterOrDigit() }
            .take(ROOM_CODE_LENGTH)
    }

    fun isValidRoomCode(code: String): Boolean {
        return ROOM_CODE_REGEX.matches(code)
    }

    fun elapsedToServerMs(
        targetElapsedMs: Long,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        serverTimeOffsetMs: Long
    ): Long {
        val estimatedServerNowMs = nowEpochMs + serverTimeOffsetMs
        return estimatedServerNowMs - (nowElapsedMs - targetElapsedMs)
    }

    fun serverToElapsedMs(
        targetServerMs: Long,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        serverTimeOffsetMs: Long
    ): Long {
        val estimatedServerNowMs = nowEpochMs + serverTimeOffsetMs
        val deltaFromNowMs = targetServerMs - estimatedServerNowMs
        val clampedDeltaMs = if (deltaFromNowMs > MAX_FUTURE_SKEW_MS) 0L else deltaFromNowMs
        return nowElapsedMs + clampedDeltaMs
    }

    fun resolveFlashMerge(
        localSlot: EnemySlot,
        remote: DuoEnemySlotPayload,
        myUid: String,
        lastAppliedFlashAt: Long,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        serverTimeOffsetMs: Long
    ): FlashMergeDecision {
        if (remote.flashUpdatedAt <= 0L) return FlashMergeDecision(shouldApply = false)
        if (remote.flashUpdatedBy.isNotEmpty() && remote.flashUpdatedBy == myUid) {
            return FlashMergeDecision(shouldApply = false)
        }
        if (remote.flashUpdatedAt <= lastAppliedFlashAt) {
            return FlashMergeDecision(shouldApply = false)
        }

        val remoteCastServerMs = remote.flashCastServerMs
        // Cancel / Flash UP via LWW
        if (remoteCastServerMs == null) {
            if (!localSlot.isFlashOnCooldown && localSlot.flashEventId == 0L) {
                return FlashMergeDecision(shouldApply = false)
            }
            return FlashMergeDecision(
                shouldApply = true,
                castElapsedMs = null,
                castGameSec = null,
                eventId = 0L,
                bannerMessage = "듀오 → ${localSlot.role.spokenKo} 점멸 취소"
            )
        }

        val remoteElapsedMs = serverToElapsedMs(
            targetServerMs = remoteCastServerMs,
            nowElapsedMs = nowElapsedMs,
            nowEpochMs = nowEpochMs,
            serverTimeOffsetMs = serverTimeOffsetMs
        )
        val remainingSec = FlashCalculator.remainingFlashSec(
            castElapsedMs = remoteElapsedMs,
            nowElapsedMs = nowElapsedMs,
            hasCosmicInsight = remote.hasCosmicInsight,
            hasLucidityBoots = remote.hasLucidityBoots
        )
        if (remainingSec <= 0) {
            return FlashMergeDecision(shouldApply = false)
        }

        // Same event adjusted (e.g. -10s late adjust): LWW apply silently
        if (localSlot.isFlashOnCooldown &&
            remote.flashEventId != 0L &&
            remote.flashEventId == localSlot.flashEventId
        ) {
            val localElapsed = localSlot.flashCastElapsedMs ?: remoteElapsedMs
            if (abs(localElapsed - remoteElapsedMs) < 500L) {
                return FlashMergeDecision(shouldApply = false)
            }
            return FlashMergeDecision(
                shouldApply = true,
                castElapsedMs = remoteElapsedMs,
                castGameSec = remote.flashCastGameSec,
                eventId = remote.flashEventId,
                bannerMessage = "듀오 → ${localSlot.role.spokenKo} 점멸 시간 보정",
                suppressBanner = false
            )
        }

        // Duplicate Flash suppression within 15s: preserve earlier cast, suppress duplicate banner
        val localElapsed = localSlot.flashCastElapsedMs
        if (localSlot.isFlashOnCooldown && localElapsed != null) {
            if (abs(localElapsed - remoteElapsedMs) <= DUPLICATE_COOLDOWN_WINDOW_MS) {
                val keepEarlier = minOf(localElapsed, remoteElapsedMs)
                val keepGameSec = if (keepEarlier == remoteElapsedMs) {
                    remote.flashCastGameSec
                } else {
                    localSlot.flashCastGameSec
                }
                val shouldMoveEarlier = remoteElapsedMs < localElapsed - 500L
                return FlashMergeDecision(
                    shouldApply = shouldMoveEarlier,
                    castElapsedMs = keepEarlier,
                    castGameSec = keepGameSec,
                    eventId = if (shouldMoveEarlier) remote.flashEventId else localSlot.flashEventId,
                    suppressBanner = true,
                    shouldPlayConfirmTone = false
                )
            }
        }

        return FlashMergeDecision(
            shouldApply = true,
            castElapsedMs = remoteElapsedMs,
            castGameSec = remote.flashCastGameSec,
            eventId = remote.flashEventId.takeIf { it > 0L } ?: remote.flashUpdatedAt,
            bannerMessage = "듀오 → ${localSlot.role.spokenKo} 노플",
            suppressBanner = false,
            shouldPlayConfirmTone = true
        )
    }

    fun resolveUltMerge(
        localSlot: EnemySlot,
        remote: DuoEnemySlotPayload,
        myUid: String,
        lastAppliedUltAt: Long,
        currentGameTimeSec: Int,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        serverTimeOffsetMs: Long
    ): UltMergeDecision {
        if (remote.ultUpdatedAt <= 0L) return UltMergeDecision(shouldApply = false)
        if (remote.ultUpdatedBy.isNotEmpty() && remote.ultUpdatedBy == myUid) {
            return UltMergeDecision(shouldApply = false)
        }
        if (remote.ultUpdatedAt <= lastAppliedUltAt) {
            return UltMergeDecision(shouldApply = false)
        }

        val remoteCastServerMs = remote.ultCastServerMs
        // Cancel / Ult UP via LWW
        if (remoteCastServerMs == null) {
            if (!localSlot.isUltOnCooldown && localSlot.ultEventId == 0L) {
                return UltMergeDecision(shouldApply = false)
            }
            return UltMergeDecision(
                shouldApply = true,
                castElapsedMs = null,
                castGameSec = null,
                eventId = 0L,
                bannerMessage = "듀오 → ${localSlot.role.spokenKo} 궁 취소"
            )
        }

        val remoteElapsedMs = serverToElapsedMs(
            targetServerMs = remoteCastServerMs,
            nowElapsedMs = nowElapsedMs,
            nowEpochMs = nowEpochMs,
            serverTimeOffsetMs = serverTimeOffsetMs
        )
        val previewSlot = localSlot.copy(
            hasUltimateHunter = remote.hasUltimateHunter,
            ultRankOverride = remote.ultRankOverride,
            ultCastElapsedMs = remoteElapsedMs,
            ultCastGameSec = remote.ultCastGameSec
        )
        val remainingSec = FlashCalculator.remainingUltSec(
            slot = previewSlot,
            nowElapsedMs = nowElapsedMs,
            currentGameTimeSec = currentGameTimeSec
        )
        if (remainingSec <= 0) {
            return UltMergeDecision(shouldApply = false)
        }

        // Same event adjusted (-10s)
        if (localSlot.isUltOnCooldown &&
            remote.ultEventId != 0L &&
            remote.ultEventId == localSlot.ultEventId
        ) {
            val localElapsed = localSlot.ultCastElapsedMs ?: remoteElapsedMs
            if (abs(localElapsed - remoteElapsedMs) < 500L) {
                return UltMergeDecision(shouldApply = false)
            }
            return UltMergeDecision(
                shouldApply = true,
                castElapsedMs = remoteElapsedMs,
                castGameSec = remote.ultCastGameSec,
                eventId = remote.ultEventId,
                bannerMessage = "듀오 → ${localSlot.role.spokenKo} 궁 시간 보정"
            )
        }

        // Duplicate Ult suppression within 15s: preserve earlier cast, suppress duplicate banner
        val localElapsed = localSlot.ultCastElapsedMs
        if (localSlot.isUltOnCooldown && localElapsed != null) {
            if (abs(localElapsed - remoteElapsedMs) <= DUPLICATE_COOLDOWN_WINDOW_MS) {
                val keepEarlier = minOf(localElapsed, remoteElapsedMs)
                val keepGameSec = if (keepEarlier == remoteElapsedMs) {
                    remote.ultCastGameSec
                } else {
                    localSlot.ultCastGameSec
                }
                val shouldMoveEarlier = remoteElapsedMs < localElapsed - 500L
                return UltMergeDecision(
                    shouldApply = shouldMoveEarlier,
                    castElapsedMs = keepEarlier,
                    castGameSec = keepGameSec,
                    eventId = if (shouldMoveEarlier) remote.ultEventId else localSlot.ultEventId,
                    suppressBanner = true,
                    shouldPlayConfirmTone = false
                )
            }
        }

        return UltMergeDecision(
            shouldApply = true,
            castElapsedMs = remoteElapsedMs,
            castGameSec = remote.ultCastGameSec,
            eventId = remote.ultEventId.takeIf { it > 0L } ?: remote.ultUpdatedAt,
            bannerMessage = "듀오 → ${localSlot.role.spokenKo} 노궁",
            suppressBanner = false,
            shouldPlayConfirmTone = true
        )
    }

    fun resolveClockMerge(
        remote: DuoClockPayload,
        myUid: String,
        lastAppliedClockAt: Long,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        serverTimeOffsetMs: Long
    ): ClockMergeDecision {
        if (remote.updatedAt <= 0L) return ClockMergeDecision(shouldApply = false)
        if (remote.updatedBy.isNotEmpty() && remote.updatedBy == myUid) {
            return ClockMergeDecision(shouldApply = false)
        }
        if (remote.updatedAt <= lastAppliedClockAt) {
            return ClockMergeDecision(shouldApply = false)
        }

        val cleanBaseSec = remote.baseSec.coerceAtLeast(0)
        if (!remote.running || remote.anchorServerMs <= 0L) {
            return ClockMergeDecision(
                shouldApply = true,
                running = false,
                baseSec = cleanBaseSec,
                anchorElapsedMs = nowElapsedMs,
                currentGameSec = cleanBaseSec,
                bannerMessage = "듀오 → 시계 동기화 (${FlashCalculator.formatClockMinSec(cleanBaseSec)})"
            )
        }

        val anchorElapsedMs = serverToElapsedMs(
            targetServerMs = remote.anchorServerMs,
            nowElapsedMs = nowElapsedMs,
            nowEpochMs = nowEpochMs,
            serverTimeOffsetMs = serverTimeOffsetMs
        )
        val deltaSec = ((nowElapsedMs - anchorElapsedMs) / 1000L).toInt().coerceAtLeast(0)
        val currentGameSec = (cleanBaseSec + deltaSec).coerceAtLeast(0)
        return ClockMergeDecision(
            shouldApply = true,
            running = true,
            baseSec = cleanBaseSec,
            anchorElapsedMs = anchorElapsedMs,
            currentGameSec = currentGameSec,
            bannerMessage = "듀오 → 시계 동기화 (${FlashCalculator.formatClockMinSec(currentGameSec)})"
        )
    }

    fun shouldPauseLocalRiotPolling(duo: DuoUiState): Boolean {
        return duo.isConnected && duo.myRole == DuoMemberRole.GUEST && duo.isPartnerOnline
    }
}
