package com.duorank.gankflashtimer.domain

import kotlin.math.roundToInt

object FlashCalculator {
    const val BASE_FLASH_CD_SEC = 300
    const val COSMIC_INSIGHT_HASTE = 18
    const val LUCIDITY_BOOTS_HASTE = 10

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
