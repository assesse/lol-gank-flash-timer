package com.duorank.gankflashtimer.domain

import com.google.gson.annotations.SerializedName

enum class TeamSide(val labelKo: String) {
    BLUE("블루팀"),
    RED("레드팀")
}

enum class EnemyRole(val label: String) {
    TOP("TOP"),
    JG("JG"),
    MID("MID"),
    BOT("BOT"),
    SUP("SUP")
}

enum class CosmicSource {
    MANUAL_OFF,
    NO_INSPIRATION,
    INSPIRATION_CANDIDATE,
    MANUAL_ON,
    RIOT_CONFIRMED
}

enum class AlertMode(val labelKo: String) {
    SOUND_VIBRATE("소리+진동"),
    VIBRATE_ONLY("진동"),
    VISUAL_ONLY("무음")
}

data class Champion(
    @SerializedName("id") val id: String,
    @SerializedName("key") val key: Int,
    @SerializedName("nameKo") val nameKo: String,
    @SerializedName("tags") val tags: List<String> = emptyList()
) {
    val iconUrl: String
        get() = "https://ddragon.leagueoflegends.com/cdn/16.23.1/img/champion/$id.png"
}

data class EnemySlot(
    val role: EnemyRole,
    val champion: Champion? = null,
    val riotId: String? = null,
    val hasFlashSpell: Boolean = true,
    val hasCosmicInsight: Boolean = false,
    val cosmicSource: CosmicSource = CosmicSource.MANUAL_OFF,
    val hasLucidityBoots: Boolean = false,
    val flashCastElapsedMs: Long? = null,
    val flashCastGameSec: Int? = null
) {
    val isFlashOnCooldown: Boolean
        get() = hasFlashSpell && flashCastElapsedMs != null
}

enum class EnemyStartSide(val labelKo: String) {
    UNKNOWN("자동"),
    TOP_SIDE("탑시작↓"),
    BOT_SIDE("바텀시작↑")
}

enum class GankAlertLevel {
    SAFE,
    APPROACHING,
    DANGER
}

enum class SightedZone {
    NONE,
    TOP_SIGHTED,
    BOT_SIGHTED
}
