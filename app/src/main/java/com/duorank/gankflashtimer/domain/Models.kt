package com.duorank.gankflashtimer.domain

import com.google.gson.annotations.SerializedName

enum class TeamSide(val labelKo: String) {
    BLUE("블루팀"),
    RED("레드팀")
}

enum class EnemyRole(val label: String, val spokenKo: String) {
    TOP("TOP", "탑"),
    JG("JG", "정글"),
    MID("MID", "미드"),
    BOT("BOT", "원딜"),
    SUP("SUP", "서폿")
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

enum class VoiceTone(
    val labelKo: String,
    val geminiVoiceName: String,
    val cacheDirName: String
) {
    FEMALE("여성 비서", "Kore", "female"),
    MALE("남성 관제관", "Orus", "male")
}

enum class VoiceLine(val key: String, val textKo: String, val isCampLine: Boolean = true) {
    TOP_QUADRANT_DONE("top", "윗캠프 정리 끝났습니다. 아래쪽 동선 주의하세요."),
    BOT_QUADRANT_DONE("bot", "아랫캠프 정리 끝났습니다. 위쪽 동선 이동 중입니다."),
    FIVE_CAMP("five", "5캠 끝났습니다. 시야 작업 준비하세요."),
    SIX_CAMP_BOT("six_bot", "풀캠 끝날 시간입니다. 정글 대비하십시오."),
    SIX_CAMP_TOP("six_top", "풀캠 끝날 시간입니다. 탑 쪽 동선입니다."),
    DRAGON_90("dragon_90", "용 1분 30초 전입니다. 시야 작업 준비하세요.", isCampLine = false),
    DRAGON_30("dragon_30", "용 30초 전입니다.", isCampLine = false),
    ELDER_90("elder_90", "장로 1분 30초 전입니다. 시야 작업 준비하세요.", isCampLine = false),
    ELDER_30("elder_30", "장로 30초 전입니다.", isCampLine = false),
    BARON_90("baron_90", "바론 1분 30초 전입니다. 시야 작업 준비하세요.", isCampLine = false),
    BARON_30("baron_30", "바론 30초 전입니다.", isCampLine = false)
}

data class Champion(
    @SerializedName("id") val id: String,
    @SerializedName("key") val key: Int,
    @SerializedName("nameKo") val nameKo: String,
    @SerializedName("tags") val tags: List<String> = emptyList(),
    @SerializedName("ultNameKo") val ultNameKo: String = "궁극기",
    @SerializedName("ultImage") val ultImage: String = "",
    @SerializedName("ultCd") val ultCd: List<Int> = listOf(120, 100, 80)
) {
    val iconUrl: String
        get() = "https://ddragon.leagueoflegends.com/cdn/16.23.1/img/champion/$id.png"
    val ultIconUrl: String?
        get() = ultImage.takeIf { it.isNotBlank() }?.let {
            "https://ddragon.leagueoflegends.com/cdn/16.23.1/img/spell/$it"
        }
    val isFormOrShortUlt: Boolean
        get() = (ultCd.firstOrNull() ?: 120) <= 6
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
    val flashCastGameSec: Int? = null,
    val flashEventId: Long = 0L,
    val hasUltimateHunter: Boolean = false,
    val ultRankOverride: Int? = null,
    val ultCastElapsedMs: Long? = null,
    val ultCastGameSec: Int? = null,
    val ultEventId: Long = 0L
) {
    val isFlashOnCooldown: Boolean
        get() = hasFlashSpell && flashCastElapsedMs != null
    val isUltOnCooldown: Boolean
        get() = ultCastElapsedMs != null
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
