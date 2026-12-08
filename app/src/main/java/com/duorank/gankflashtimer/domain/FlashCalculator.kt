package com.duorank.gankflashtimer.domain

import kotlin.math.roundToInt

object FlashCalculator {
    const val BASE_FLASH_CD_SEC = 300
    const val COSMIC_INSIGHT_HASTE = 18
    const val LUCIDITY_BOOTS_HASTE = 10
    const val LUCIDITY_BOOTS_ABILITY_HASTE = 10

    fun totalSpellHaste(hasCosmicInsight: Boolean, hasLucidityBoots: Boolean): Int {
        var haste = 0
        if (hasCosmicInsight) haste += COSMIC_INSIGHT_HASTE
        if (hasLucidityBoots) haste += LUCIDITY_BOOTS_HASTE
        return haste
    }

    fun effectiveFlashCooldownSec(hasCosmicInsight: Boolean, hasLucidityBoots: Boolean): Int {
        val haste = totalSpellHaste(hasCosmicInsight, hasLucidityBoots)
        if (haste == 0) return BASE_FLASH_CD_SEC
        return (BASE_FLASH_CD_SEC.toDouble() / (1.0 + haste / 100.0)).roundToInt()
    }

    fun remainingFlashSec(
        castElapsedMs: Long?,
        nowElapsedMs: Long,
        hasCosmicInsight: Boolean,
        hasLucidityBoots: Boolean
    ): Int {
        if (castElapsedMs == null) return 0
        val totalSec = effectiveFlashCooldownSec(hasCosmicInsight, hasLucidityBoots)
        val elapsedSec = ((nowElapsedMs - castElapsedMs) / 1000L).toInt().coerceAtLeast(0)
        return (totalSec - elapsedSec).coerceAtLeast(0)
    }

    fun returnGameTimeSec(
        castGameSec: Int?,
        hasCosmicInsight: Boolean,
        hasLucidityBoots: Boolean
    ): Int? {
        if (castGameSec == null) return null
        val totalSec = effectiveFlashCooldownSec(hasCosmicInsight, hasLucidityBoots)
        return (castGameSec + totalSec).coerceAtLeast(0)
    }

    fun effectiveUltRank(role: EnemyRole, gameTimeSec: Int, rankOverride: Int? = null): Int {
        if (rankOverride != null && rankOverride in 1..3) return rankOverride
        return when (role) {
            EnemyRole.TOP, EnemyRole.MID -> when {
                gameTimeSec < 1050 -> 1
                gameTimeSec < 1650 -> 2
                else -> 3
            }
            EnemyRole.JG, EnemyRole.BOT -> when {
                gameTimeSec < 1170 -> 1
                gameTimeSec < 1770 -> 2
                else -> 3
            }
            EnemyRole.SUP -> when {
                gameTimeSec < 1350 -> 1
                gameTimeSec < 1980 -> 2
                else -> 3
            }
        }
    }

    fun totalUltHaste(hasLucidityBoots: Boolean, hasUltimateHunter: Boolean, gameTimeSec: Int): Int {
        var haste = if (hasLucidityBoots) LUCIDITY_BOOTS_ABILITY_HASTE else 0
        if (hasUltimateHunter) {
            haste += when {
                gameTimeSec < 480 -> 6
                gameTimeSec < 840 -> 16
                gameTimeSec < 1320 -> 26
                else -> 31
            }
        }
        return haste
    }

    fun effectiveUltCooldownSec(
        champion: Champion?,
        role: EnemyRole,
        gameTimeSec: Int,
        hasLucidityBoots: Boolean,
        hasUltimateHunter: Boolean = false,
        rankOverride: Int? = null
    ): Int {
        val rank = effectiveUltRank(role, gameTimeSec, rankOverride)
        val cds = champion?.ultCd?.takeIf { it.isNotEmpty() } ?: listOf(120, 100, 80)
        val base = cds.getOrElse(rank - 1) { cds.last() }.coerceAtLeast(1)
        val haste = totalUltHaste(hasLucidityBoots, hasUltimateHunter, gameTimeSec)
        return if (haste == 0) base else (base.toDouble() / (1.0 + haste / 100.0)).roundToInt().coerceAtLeast(1)
    }

    fun remainingUltSec(
        slot: EnemySlot,
        nowElapsedMs: Long,
        currentGameTimeSec: Int
    ): Int {
        if (slot.ultCastElapsedMs == null) return 0
        val refGameSec = slot.ultCastGameSec?.takeIf { it > 0 } ?: currentGameTimeSec
        val totalSec = effectiveUltCooldownSec(
            champion = slot.champion,
            role = slot.role,
            gameTimeSec = refGameSec,
            hasLucidityBoots = slot.hasLucidityBoots,
            hasUltimateHunter = slot.hasUltimateHunter,
            rankOverride = slot.ultRankOverride
        )
        val elapsedSec = ((nowElapsedMs - slot.ultCastElapsedMs) / 1000L).toInt().coerceAtLeast(0)
        return (totalSec - elapsedSec).coerceAtLeast(0)
    }

    fun returnUltGameTimeSec(
        slot: EnemySlot,
        currentGameTimeSec: Int
    ): Int? {
        val castSec = slot.ultCastGameSec ?: return null
        val refGameSec = castSec.takeIf { it > 0 } ?: currentGameTimeSec
        val totalSec = effectiveUltCooldownSec(
            champion = slot.champion,
            role = slot.role,
            gameTimeSec = refGameSec,
            hasLucidityBoots = slot.hasLucidityBoots,
            hasUltimateHunter = slot.hasUltimateHunter,
            rankOverride = slot.ultRankOverride
        )
        return (castSec + totalSec).coerceAtLeast(0)
    }

    fun formatMinSec(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val min = safe / 60
        val sec = safe % 60
        return "%d:%02d".format(min, sec)
    }

    fun formatClockMinSec(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val min = safe / 60
        val sec = safe % 60
        return "%02d:%02d".format(min, sec)
    }
}
