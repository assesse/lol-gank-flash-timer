package com.duorank.gankflashtimer.domain

enum class DuoMemberRole(val labelKo: String) {
    HOST("방장"),
    GUEST("참여자")
}

enum class DuoConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

data class DuoUiState(
    val connectionState: DuoConnectionState = DuoConnectionState.DISCONNECTED,
    val roomCode: String = "",
    val myUid: String = "",
    val myRole: DuoMemberRole = DuoMemberRole.GUEST,
    val hostUid: String = "",
    val isPartnerOnline: Boolean = false,
    val onlineMemberCount: Int = 0,
    val serverTimeOffsetMs: Long = 0L,
    val errorMessage: String? = null
) {
    val isConnected: Boolean
        get() = (connectionState == DuoConnectionState.CONNECTED ||
            connectionState == DuoConnectionState.RECONNECTING) &&
            roomCode.isNotBlank()

    val isGuestWithOnlineHost: Boolean
        get() = isConnected && myRole == DuoMemberRole.GUEST && isPartnerOnline
}

data class DuoRoomMeta(
    val hostUid: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val updatedBy: String = "",
    val screen: String = "SETUP",
    val activeGameId: Long = 0L,
    val ourTeamSide: String = TeamSide.BLUE.name,
    val matchResetNonce: Long = 0L
)

data class DuoMemberPresence(
    val uid: String = "",
    val role: DuoMemberRole = DuoMemberRole.GUEST,
    val online: Boolean = false,
    val lastSeen: Long = 0L
)

data class DuoClockPayload(
    val running: Boolean = false,
    val baseSec: Int = 0,
    val anchorServerMs: Long = 0L,
    val updatedBy: String = "",
    val updatedAt: Long = 0L
)

data class DuoEnemySlotPayload(
    val role: EnemyRole,
    val championId: String = "",
    val riotId: String = "",
    val hasFlashSpell: Boolean = true,
    val hasCosmicInsight: Boolean = false,
    val cosmicSource: String = CosmicSource.MANUAL_OFF.name,
    val hasUltimateHunter: Boolean = false,
    val hasLucidityBoots: Boolean = false,
    val ultRankOverride: Int? = null,
    val configUpdatedAt: Long = 0L,
    val configUpdatedBy: String = "",
    val flashCastServerMs: Long? = null,
    val flashCastGameSec: Int? = null,
    val flashEventId: Long = 0L,
    val flashUpdatedAt: Long = 0L,
    val flashUpdatedBy: String = "",
    val ultCastServerMs: Long? = null,
    val ultCastGameSec: Int? = null,
    val ultEventId: Long = 0L,
    val ultUpdatedAt: Long = 0L,
    val ultUpdatedBy: String = ""
)

data class DuoJunglePayload(
    val enemyStartSide: String = EnemyStartSide.UNKNOWN.name,
    val sightedZone: String = SightedZone.NONE.name,
    val sightedAtGameSec: Int = 0,
    val updatedBy: String = "",
    val updatedAt: Long = 0L
)

data class DuoObjectivesPayload(
    val allyDragonCount: Int = 0,
    val enemyDragonCount: Int = 0,
    val isElderPhase: Boolean = false,
    val dragonDownServerMs: Long? = null,
    val dragonDownGameSec: Int? = null,
    val dragonEventId: Long = 0L,
    val dragonUpdatedBy: String = "",
    val dragonUpdatedAt: Long = 0L,
    val baronDownServerMs: Long? = null,
    val baronDownGameSec: Int? = null,
    val baronEventId: Long = 0L,
    val baronUpdatedBy: String = "",
    val baronUpdatedAt: Long = 0L,
    val countUpdatedBy: String = "",
    val countUpdatedAt: Long = 0L
)

data class DuoRoomSnapshot(
    val roomCode: String,
    val meta: DuoRoomMeta? = null,
    val members: Map<String, DuoMemberPresence> = emptyMap(),
    val clock: DuoClockPayload? = null,
    val enemies: Map<EnemyRole, DuoEnemySlotPayload> = emptyMap(),
    val jungle: DuoJunglePayload? = null,
    val objectives: DuoObjectivesPayload? = null
)
