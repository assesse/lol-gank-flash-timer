package com.duorank.gankflashtimer.data

import android.util.Log
import com.duorank.gankflashtimer.domain.CosmicSource
import com.duorank.gankflashtimer.domain.DuoClockPayload
import com.duorank.gankflashtimer.domain.DuoConnectionState
import com.duorank.gankflashtimer.domain.DuoEnemySlotPayload
import com.duorank.gankflashtimer.domain.DuoJunglePayload
import com.duorank.gankflashtimer.domain.DuoMemberPresence
import com.duorank.gankflashtimer.domain.DuoMemberRole
import com.duorank.gankflashtimer.domain.DuoObjectivesPayload
import com.duorank.gankflashtimer.domain.DuoRoomMeta
import com.duorank.gankflashtimer.domain.DuoRoomSnapshot
import com.duorank.gankflashtimer.domain.DuoSyncPolicy
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.EnemySlot
import com.duorank.gankflashtimer.domain.EnemyStartSide
import com.duorank.gankflashtimer.domain.ObjectiveState
import com.duorank.gankflashtimer.domain.SightedZone
import com.duorank.gankflashtimer.domain.TeamSide
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

class DuoSyncClient {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val database: FirebaseDatabase by lazy {
        val defaultInstance = FirebaseDatabase.getInstance()
        val url = runCatching { defaultInstance.reference.toString() }.getOrDefault("")
        val db = if (url.contains("firebasedatabase.app") || url.contains("firebaseio.com")) {
            defaultInstance
        } else {
            FirebaseDatabase.getInstance(DEFAULT_RTDB_URL)
        }
        runCatching { db.setPersistenceEnabled(false) }
        db
    }

    private val serverTimeOffsetMs = AtomicLong(0L)
    private var activeRoomCode: String? = null
    private var activeUid: String? = null
    private var activeRole: DuoMemberRole = DuoMemberRole.GUEST

    private var offsetListener: ValueEventListener? = null
    private var connectedListener: ValueEventListener? = null
    private var roomListener: ValueEventListener? = null
    private var onConnectionChangedCallback: ((DuoConnectionState, Long) -> Unit)? = null

    fun currentServerTimeOffsetMs(): Long = serverTimeOffsetMs.get()

    fun currentUid(): String? = activeUid ?: auth.currentUser?.uid

    fun currentRoomCode(): String? = activeRoomCode

    private fun roomRef(roomCode: String): DatabaseReference {
        return database.getReference("rooms").child(roomCode)
    }

    suspend fun ensureSignedIn(): Result<String> {
        auth.currentUser?.uid?.let { uid ->
            activeUid = uid
            return Result.success(uid)
        }
        return suspendCancellableCoroutine { cont ->
            auth.signInAnonymously()
                .addOnSuccessListener { result ->
                    val uid = result.user?.uid
                    if (uid.isNullOrBlank()) {
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException("익명 인증 UID가 비어 있습니다.")))
                    } else {
                        activeUid = uid
                        if (cont.isActive) cont.resume(Result.success(uid))
                    }
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) {
                        cont.resume(
                            Result.failure(
                                IllegalStateException("Firebase 인증 실패: ${err.message ?: "네트워크 오류"}", err)
                            )
                        )
                    }
                }
        }
    }

    suspend fun createRoom(
        screen: String,
        ourTeamSide: TeamSide,
        activeGameId: Long,
        matchResetNonce: Long,
        clockRunning: Boolean,
        clockBaseSec: Int,
        clockAnchorServerMs: Long,
        enemies: List<EnemySlot>,
        enemyFlashServerMs: Map<EnemyRole, Long?>,
        enemyUltServerMs: Map<EnemyRole, Long?>,
        startSide: EnemyStartSide,
        sightedZone: SightedZone,
        sightedAtGameSec: Int,
        objectives: ObjectiveState,
        dragonDownServerMs: Long?,
        baronDownServerMs: Long?,
        onSnapshot: (DuoRoomSnapshot) -> Unit,
        onConnectionChanged: (DuoConnectionState, Long) -> Unit
    ): Result<Pair<String, String>> {
        val uid = ensureSignedIn().getOrElse { return Result.failure(it) }
        detachRoomListeners(markOffline = true)

        repeat(MAX_CREATE_RETRIES) {
            val code = DuoSyncPolicy.generateRoomCode()
            val exists = checkRoomExists(code).getOrElse { return Result.failure(it) }
            if (!exists) {
                val payload = buildMap<String, Any?> {
                    put(
                        "meta",
                        mapOf(
                            "hostUid" to uid,
                            "createdAt" to ServerValue.TIMESTAMP,
                            "updatedAt" to ServerValue.TIMESTAMP,
                            "updatedBy" to uid,
                            "screen" to screen,
                            "activeGameId" to activeGameId,
                            "ourTeamSide" to ourTeamSide.name,
                            "matchResetNonce" to matchResetNonce
                        )
                    )
                    put(
                        "members/$uid",
                        mapOf(
                            "role" to DuoMemberRole.HOST.name,
                            "online" to true,
                            "lastSeen" to ServerValue.TIMESTAMP
                        )
                    )
                    put(
                        "clock",
                        mapOf(
                            "running" to clockRunning,
                            "baseSec" to clockBaseSec.coerceAtLeast(0),
                            "anchorServerMs" to clockAnchorServerMs,
                            "updatedBy" to uid,
                            "updatedAt" to ServerValue.TIMESTAMP
                        )
                    )
                    put(
                        "jungle",
                        mapOf(
                            "enemyStartSide" to startSide.name,
                            "sightedZone" to sightedZone.name,
                            "sightedAtGameSec" to sightedAtGameSec.coerceAtLeast(0),
                            "updatedBy" to uid,
                            "updatedAt" to ServerValue.TIMESTAMP
                        )
                    )
                    put(
                        "objectives",
                        buildObjectivesMap(
                            objectives = objectives,
                            dragonDownServerMs = dragonDownServerMs,
                            baronDownServerMs = baronDownServerMs,
                            updatedBy = uid
                        )
                    )
                    put(
                        "enemies",
                        enemies.associate { slot ->
                            slot.role.name to buildFullEnemyMap(
                                slot = slot,
                                flashServerMs = enemyFlashServerMs[slot.role],
                                ultServerMs = enemyUltServerMs[slot.role],
                                updatedBy = uid
                            )
                        }
                    )
                }

                val writeRes = awaitUpdateChildren(roomRef(code), payload)
                if (writeRes.isFailure) {
                    return Result.failure(writeRes.exceptionOrNull() ?: IllegalStateException("방 생성에 실패했습니다."))
                }

                activeRoomCode = code
                activeUid = uid
                activeRole = DuoMemberRole.HOST
                attachRoomObservers(code, uid, DuoMemberRole.HOST, onSnapshot, onConnectionChanged)
                return Result.success(code to uid)
            }
        }
        return Result.failure(IllegalStateException("방 코드를 생성하지 못했습니다. 다시 시도해 주세요."))
    }

    suspend fun joinRoom(
        rawCode: String,
        onSnapshot: (DuoRoomSnapshot) -> Unit,
        onConnectionChanged: (DuoConnectionState, Long) -> Unit
    ): Result<Triple<String, String, DuoMemberRole>> {
        val code = DuoSyncPolicy.normalizeRoomCode(rawCode)
        if (!DuoSyncPolicy.isValidRoomCode(code)) {
            return Result.failure(IllegalArgumentException("6자리 방 코드를 정확히 입력해 주세요."))
        }
        val uid = ensureSignedIn().getOrElse { return Result.failure(it) }
        detachRoomListeners(markOffline = true)

        val hostUid = fetchHostUid(code).getOrElse { return Result.failure(it) }
        if (hostUid.isNullOrBlank()) {
            return Result.failure(IllegalStateException("존재하지 않는 방 코드입니다. 코드를 다시 확인해 주세요."))
        }

        val role = if (hostUid == uid) DuoMemberRole.HOST else DuoMemberRole.GUEST
        val memberRef = roomRef(code).child("members").child(uid)
        val joinWrite = awaitUpdateChildren(
            memberRef,
            mapOf(
                "role" to role.name,
                "online" to true,
                "lastSeen" to ServerValue.TIMESTAMP
            )
        )
        if (joinWrite.isFailure) {
            return Result.failure(joinWrite.exceptionOrNull() ?: IllegalStateException("방 참여에 실패했습니다."))
        }

        activeRoomCode = code
        activeUid = uid
        activeRole = role
        attachRoomObservers(code, uid, role, onSnapshot, onConnectionChanged)
        return Result.success(Triple(code, uid, role))
    }

    fun leaveRoom() {
        detachRoomListeners(markOffline = true)
        activeRoomCode = null
        activeRole = DuoMemberRole.GUEST
    }

    fun disconnect() {
        detachRoomListeners(markOffline = true)
        activeRoomCode = null
        detachInfoListeners()
    }

    private fun attachRoomObservers(
        roomCode: String,
        uid: String,
        role: DuoMemberRole,
        onSnapshot: (DuoRoomSnapshot) -> Unit,
        onConnectionChanged: (DuoConnectionState, Long) -> Unit
    ) {
        onConnectionChangedCallback = onConnectionChanged
        ensureInfoListeners()
        armPresence(roomCode, uid, role)

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (activeRoomCode != roomCode) return
                onSnapshot(parseRoomSnapshot(roomCode, snapshot))
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Room listener cancelled: ${error.message}")
                onConnectionChanged(DuoConnectionState.ERROR, serverTimeOffsetMs.get())
            }
        }
        roomListener = listener
        roomRef(roomCode).addValueEventListener(listener)
        onConnectionChanged(DuoConnectionState.CONNECTED, serverTimeOffsetMs.get())
    }

    private fun ensureInfoListeners() {
        if (offsetListener == null) {
            val l = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val offset = (snapshot.value as? Number)?.toLong() ?: 0L
                    serverTimeOffsetMs.set(offset)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Offset listener cancelled: ${error.message}")
                }
            }
            offsetListener = l
            database.getReference(".info/serverTimeOffset").addValueEventListener(l)
        }

        if (connectedListener == null) {
            val l = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val connected = snapshot.getValue(Boolean::class.java) == true
                    val code = activeRoomCode
                    val uid = activeUid
                    if (code != null && uid != null) {
                        if (connected) {
                            armPresence(code, uid, activeRole)
                            onConnectionChangedCallback?.invoke(
                                DuoConnectionState.CONNECTED,
                                serverTimeOffsetMs.get()
                            )
                        } else {
                            onConnectionChangedCallback?.invoke(
                                DuoConnectionState.RECONNECTING,
                                serverTimeOffsetMs.get()
                            )
                        }
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Connected listener cancelled: ${error.message}")
                }
            }
            connectedListener = l
            database.getReference(".info/connected").addValueEventListener(l)
        }
    }

    private fun armPresence(roomCode: String, uid: String, role: DuoMemberRole) {
        val memberRef = roomRef(roomCode).child("members").child(uid)
        runCatching {
            memberRef.onDisconnect().updateChildren(
                mapOf(
                    "online" to false,
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            )
            memberRef.updateChildren(
                mapOf(
                    "role" to role.name,
                    "online" to true,
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    private fun detachRoomListeners(markOffline: Boolean) {
        val code = activeRoomCode
        val uid = activeUid
        val existingRoomListener = roomListener
        roomListener = null
        if (code != null && existingRoomListener != null) {
            runCatching { roomRef(code).removeEventListener(existingRoomListener) }
        }
        if (code != null && uid != null && markOffline) {
            val memberRef = roomRef(code).child("members").child(uid)
            runCatching {
                memberRef.onDisconnect().cancel()
                memberRef.updateChildren(
                    mapOf(
                        "online" to false,
                        "lastSeen" to ServerValue.TIMESTAMP
                    )
                )
            }
        }
        onConnectionChangedCallback = null
    }

    private fun detachInfoListeners() {
        offsetListener?.let { l ->
            runCatching { database.getReference(".info/serverTimeOffset").removeEventListener(l) }
        }
        offsetListener = null
        connectedListener?.let { l ->
            runCatching { database.getReference(".info/connected").removeEventListener(l) }
        }
        connectedListener = null
    }

    fun pushMeta(
        screen: String,
        ourTeamSide: TeamSide,
        activeGameId: Long,
        matchResetNonce: Long,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        runCatching {
            roomRef(code).child("meta").updateChildren(
                mapOf(
                    "screen" to screen,
                    "ourTeamSide" to ourTeamSide.name,
                    "activeGameId" to activeGameId,
                    "matchResetNonce" to matchResetNonce,
                    "updatedBy" to updatedBy,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    fun pushClock(
        running: Boolean,
        baseSec: Int,
        anchorServerMs: Long,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        runCatching {
            roomRef(code).child("clock").updateChildren(
                mapOf(
                    "running" to running,
                    "baseSec" to baseSec.coerceAtLeast(0),
                    "anchorServerMs" to anchorServerMs,
                    "updatedBy" to updatedBy,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    fun pushEnemyFlash(
        role: EnemyRole,
        castServerMs: Long?,
        castGameSec: Int?,
        eventId: Long,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        runCatching {
            roomRef(code).child("enemies").child(role.name).updateChildren(
                mapOf(
                    "flashCastServerMs" to castServerMs,
                    "flashCastGameSec" to castGameSec,
                    "flashEventId" to eventId,
                    "flashUpdatedBy" to updatedBy,
                    "flashUpdatedAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    fun pushEnemyUlt(
        role: EnemyRole,
        castServerMs: Long?,
        castGameSec: Int?,
        eventId: Long,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        runCatching {
            roomRef(code).child("enemies").child(role.name).updateChildren(
                mapOf(
                    "ultCastServerMs" to castServerMs,
                    "ultCastGameSec" to castGameSec,
                    "ultEventId" to eventId,
                    "ultUpdatedBy" to updatedBy,
                    "ultUpdatedAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    fun pushEnemyConfig(
        role: EnemyRole,
        slot: EnemySlot,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        runCatching {
            roomRef(code).child("enemies").child(role.name).updateChildren(
                mapOf(
                    "championId" to (slot.champion?.id ?: ""),
                    "riotId" to (slot.riotId ?: ""),
                    "hasFlashSpell" to slot.hasFlashSpell,
                    "hasCosmicInsight" to slot.hasCosmicInsight,
                    "cosmicSource" to slot.cosmicSource.name,
                    "hasUltimateHunter" to slot.hasUltimateHunter,
                    "hasLucidityBoots" to slot.hasLucidityBoots,
                    "ultRankOverride" to slot.ultRankOverride,
                    "configUpdatedBy" to updatedBy,
                    "configUpdatedAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    fun pushAllEnemies(
        enemies: List<EnemySlot>,
        enemyFlashServerMs: Map<EnemyRole, Long?>,
        enemyUltServerMs: Map<EnemyRole, Long?>,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        runCatching {
            val map = enemies.associate { slot ->
                slot.role.name to buildFullEnemyMap(
                    slot = slot,
                    flashServerMs = enemyFlashServerMs[slot.role],
                    ultServerMs = enemyUltServerMs[slot.role],
                    updatedBy = updatedBy
                )
            }
            roomRef(code).child("enemies").setValue(map)
        }
    }

    fun pushJungle(
        startSide: EnemyStartSide,
        sightedZone: SightedZone,
        sightedAtGameSec: Int,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        runCatching {
            roomRef(code).child("jungle").updateChildren(
                mapOf(
                    "enemyStartSide" to startSide.name,
                    "sightedZone" to sightedZone.name,
                    "sightedAtGameSec" to sightedAtGameSec.coerceAtLeast(0),
                    "updatedBy" to updatedBy,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    fun pushObjectives(
        objectives: ObjectiveState,
        dragonDownServerMs: Long?,
        baronDownServerMs: Long?,
        updateDragon: Boolean,
        updateBaron: Boolean,
        updateCounts: Boolean,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        val updates = mutableMapOf<String, Any?>()
        if (updateCounts) {
            updates["allyDragonCount"] = objectives.allyDragonCount
            updates["enemyDragonCount"] = objectives.enemyDragonCount
            updates["isElderPhase"] = objectives.isElderPhase
            updates["countUpdatedBy"] = updatedBy
            updates["countUpdatedAt"] = ServerValue.TIMESTAMP
        }
        if (updateDragon) {
            updates["allyDragonCount"] = objectives.allyDragonCount
            updates["enemyDragonCount"] = objectives.enemyDragonCount
            updates["isElderPhase"] = objectives.isElderPhase
            updates["dragonDownServerMs"] = dragonDownServerMs
            updates["dragonDownGameSec"] = objectives.dragonDownGameSec
            updates["dragonEventId"] = objectives.dragonEventId
            updates["dragonUpdatedBy"] = updatedBy
            updates["dragonUpdatedAt"] = ServerValue.TIMESTAMP
        }
        if (updateBaron) {
            updates["baronDownServerMs"] = baronDownServerMs
            updates["baronDownGameSec"] = objectives.baronDownGameSec
            updates["baronEventId"] = objectives.baronEventId
            updates["baronUpdatedBy"] = updatedBy
            updates["baronUpdatedAt"] = ServerValue.TIMESTAMP
        }
        if (updates.isEmpty()) return
        runCatching {
            roomRef(code).child("objectives").updateChildren(updates)
        }
    }

    fun pushFullMatchState(
        screen: String,
        ourTeamSide: TeamSide,
        activeGameId: Long,
        matchResetNonce: Long,
        clockRunning: Boolean,
        clockBaseSec: Int,
        clockAnchorServerMs: Long,
        enemies: List<EnemySlot>,
        enemyFlashServerMs: Map<EnemyRole, Long?>,
        enemyUltServerMs: Map<EnemyRole, Long?>,
        startSide: EnemyStartSide,
        sightedZone: SightedZone,
        sightedAtGameSec: Int,
        objectives: ObjectiveState,
        dragonDownServerMs: Long?,
        baronDownServerMs: Long?,
        updatedBy: String
    ) {
        val code = activeRoomCode ?: return
        val updates = mapOf<String, Any?>(
            "meta/screen" to screen,
            "meta/ourTeamSide" to ourTeamSide.name,
            "meta/activeGameId" to activeGameId,
            "meta/matchResetNonce" to matchResetNonce,
            "meta/updatedBy" to updatedBy,
            "meta/updatedAt" to ServerValue.TIMESTAMP,
            "clock" to mapOf(
                "running" to clockRunning,
                "baseSec" to clockBaseSec.coerceAtLeast(0),
                "anchorServerMs" to clockAnchorServerMs,
                "updatedBy" to updatedBy,
                "updatedAt" to ServerValue.TIMESTAMP
            ),
            "jungle" to mapOf(
                "enemyStartSide" to startSide.name,
                "sightedZone" to sightedZone.name,
                "sightedAtGameSec" to sightedAtGameSec.coerceAtLeast(0),
                "updatedBy" to updatedBy,
                "updatedAt" to ServerValue.TIMESTAMP
            ),
            "objectives" to buildObjectivesMap(
                objectives = objectives,
                dragonDownServerMs = dragonDownServerMs,
                baronDownServerMs = baronDownServerMs,
                updatedBy = updatedBy
            ),
            "enemies" to enemies.associate { slot ->
                slot.role.name to buildFullEnemyMap(
                    slot = slot,
                    flashServerMs = enemyFlashServerMs[slot.role],
                    ultServerMs = enemyUltServerMs[slot.role],
                    updatedBy = updatedBy
                )
            }
        )
        runCatching { roomRef(code).updateChildren(updates) }
    }

    private fun buildFullEnemyMap(
        slot: EnemySlot,
        flashServerMs: Long?,
        ultServerMs: Long?,
        updatedBy: String
    ): Map<String, Any?> {
        return mapOf(
            "championId" to (slot.champion?.id ?: ""),
            "riotId" to (slot.riotId ?: ""),
            "hasFlashSpell" to slot.hasFlashSpell,
            "hasCosmicInsight" to slot.hasCosmicInsight,
            "cosmicSource" to slot.cosmicSource.name,
            "hasUltimateHunter" to slot.hasUltimateHunter,
            "hasLucidityBoots" to slot.hasLucidityBoots,
            "ultRankOverride" to slot.ultRankOverride,
            "configUpdatedBy" to updatedBy,
            "configUpdatedAt" to ServerValue.TIMESTAMP,
            "flashCastServerMs" to flashServerMs,
            "flashCastGameSec" to slot.flashCastGameSec,
            "flashEventId" to slot.flashEventId,
            "flashUpdatedBy" to updatedBy,
            "flashUpdatedAt" to ServerValue.TIMESTAMP,
            "ultCastServerMs" to ultServerMs,
            "ultCastGameSec" to slot.ultCastGameSec,
            "ultEventId" to slot.ultEventId,
            "ultUpdatedBy" to updatedBy,
            "ultUpdatedAt" to ServerValue.TIMESTAMP
        )
    }

    private fun buildObjectivesMap(
        objectives: ObjectiveState,
        dragonDownServerMs: Long?,
        baronDownServerMs: Long?,
        updatedBy: String
    ): Map<String, Any?> {
        return mapOf(
            "allyDragonCount" to objectives.allyDragonCount,
            "enemyDragonCount" to objectives.enemyDragonCount,
            "isElderPhase" to objectives.isElderPhase,
            "dragonDownServerMs" to dragonDownServerMs,
            "dragonDownGameSec" to objectives.dragonDownGameSec,
            "dragonEventId" to objectives.dragonEventId,
            "dragonUpdatedBy" to updatedBy,
            "dragonUpdatedAt" to ServerValue.TIMESTAMP,
            "baronDownServerMs" to baronDownServerMs,
            "baronDownGameSec" to objectives.baronDownGameSec,
            "baronEventId" to objectives.baronEventId,
            "baronUpdatedBy" to updatedBy,
            "baronUpdatedAt" to ServerValue.TIMESTAMP,
            "countUpdatedBy" to updatedBy,
            "countUpdatedAt" to ServerValue.TIMESTAMP
        )
    }

    private suspend fun checkRoomExists(roomCode: String): Result<Boolean> {
        return suspendCancellableCoroutine { cont ->
            roomRef(roomCode).child("meta").child("hostUid").get()
                .addOnSuccessListener { snap ->
                    val exists = !snap.getValue(String::class.java).isNullOrBlank()
                    if (cont.isActive) cont.resume(Result.success(exists))
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) {
                        cont.resume(
                            Result.failure(
                                IllegalStateException("서버 연결 실패: ${err.message ?: "네트워크 오류"}", err)
                            )
                        )
                    }
                }
        }
    }

    private suspend fun fetchHostUid(roomCode: String): Result<String?> {
        return suspendCancellableCoroutine { cont ->
            roomRef(roomCode).child("meta").child("hostUid").get()
                .addOnSuccessListener { snap ->
                    if (cont.isActive) cont.resume(Result.success(snap.getValue(String::class.java)))
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) {
                        cont.resume(
                            Result.failure(
                                IllegalStateException("방 조회 실패: ${err.message ?: "네트워크 오류"}", err)
                            )
                        )
                    }
                }
        }
    }

    private suspend fun awaitUpdateChildren(
        ref: DatabaseReference,
        updates: Map<String, Any?>
    ): Result<Unit> {
        return suspendCancellableCoroutine { cont ->
            ref.updateChildren(updates)
                .addOnSuccessListener {
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) {
                        cont.resume(
                            Result.failure(
                                IllegalStateException("동기화 쓰기 실패: ${err.message ?: "권한 또는 네트워크 오류"}", err)
                            )
                        )
                    }
                }
        }
    }

    private fun parseRoomSnapshot(roomCode: String, snap: DataSnapshot): DuoRoomSnapshot {
        val metaSnap = snap.child("meta")
        val meta = if (metaSnap.exists()) {
            DuoRoomMeta(
                hostUid = metaSnap.child("hostUid").str(),
                createdAt = metaSnap.child("createdAt").lng(),
                updatedAt = metaSnap.child("updatedAt").lng(),
                updatedBy = metaSnap.child("updatedBy").str(),
                screen = metaSnap.child("screen").str("SETUP"),
                activeGameId = metaSnap.child("activeGameId").lng(),
                ourTeamSide = metaSnap.child("ourTeamSide").str(TeamSide.BLUE.name),
                matchResetNonce = metaSnap.child("matchResetNonce").lng()
            )
        } else null

        val members = buildMap<String, DuoMemberPresence> {
            snap.child("members").children.forEach { child ->
                val uid = child.key ?: return@forEach
                val roleName = child.child("role").str(DuoMemberRole.GUEST.name)
                val role = runCatching { DuoMemberRole.valueOf(roleName) }.getOrDefault(DuoMemberRole.GUEST)
                put(
                    uid,
                    DuoMemberPresence(
                        uid = uid,
                        role = role,
                        online = child.child("online").bool(false),
                        lastSeen = child.child("lastSeen").lng()
                    )
                )
            }
        }

        val clockSnap = snap.child("clock")
        val clock = if (clockSnap.exists()) {
            DuoClockPayload(
                running = clockSnap.child("running").bool(false),
                baseSec = clockSnap.child("baseSec").int(),
                anchorServerMs = clockSnap.child("anchorServerMs").lng(),
                updatedBy = clockSnap.child("updatedBy").str(),
                updatedAt = clockSnap.child("updatedAt").lng()
            )
        } else null

        val enemies = buildMap<EnemyRole, DuoEnemySlotPayload> {
            val enemiesSnap = snap.child("enemies")
            EnemyRole.entries.forEach { role ->
                val s = enemiesSnap.child(role.name)
                if (s.exists()) {
                    put(
                        role,
                        DuoEnemySlotPayload(
                            role = role,
                            championId = s.child("championId").str(),
                            riotId = s.child("riotId").str(),
                            hasFlashSpell = s.child("hasFlashSpell").bool(true),
                            hasCosmicInsight = s.child("hasCosmicInsight").bool(false),
                            cosmicSource = s.child("cosmicSource").str(CosmicSource.MANUAL_OFF.name),
                            hasUltimateHunter = s.child("hasUltimateHunter").bool(false),
                            hasLucidityBoots = s.child("hasLucidityBoots").bool(false),
                            ultRankOverride = s.child("ultRankOverride").intOrNull(),
                            configUpdatedAt = s.child("configUpdatedAt").lng(),
                            configUpdatedBy = s.child("configUpdatedBy").str(),
                            flashCastServerMs = s.child("flashCastServerMs").lngOrNull(),
                            flashCastGameSec = s.child("flashCastGameSec").intOrNull(),
                            flashEventId = s.child("flashEventId").lng(),
                            flashUpdatedAt = s.child("flashUpdatedAt").lng(),
                            flashUpdatedBy = s.child("flashUpdatedBy").str(),
                            ultCastServerMs = s.child("ultCastServerMs").lngOrNull(),
                            ultCastGameSec = s.child("ultCastGameSec").intOrNull(),
                            ultEventId = s.child("ultEventId").lng(),
                            ultUpdatedAt = s.child("ultUpdatedAt").lng(),
                            ultUpdatedBy = s.child("ultUpdatedBy").str()
                        )
                    )
                }
            }
        }

        val jungleSnap = snap.child("jungle")
        val jungle = if (jungleSnap.exists()) {
            DuoJunglePayload(
                enemyStartSide = jungleSnap.child("enemyStartSide").str(EnemyStartSide.UNKNOWN.name),
                sightedZone = jungleSnap.child("sightedZone").str(SightedZone.NONE.name),
                sightedAtGameSec = jungleSnap.child("sightedAtGameSec").int(),
                updatedBy = jungleSnap.child("updatedBy").str(),
                updatedAt = jungleSnap.child("updatedAt").lng()
            )
        } else null

        val objSnap = snap.child("objectives")
        val objectives = if (objSnap.exists()) {
            DuoObjectivesPayload(
                allyDragonCount = objSnap.child("allyDragonCount").int(),
                enemyDragonCount = objSnap.child("enemyDragonCount").int(),
                isElderPhase = objSnap.child("isElderPhase").bool(false),
                dragonDownServerMs = objSnap.child("dragonDownServerMs").lngOrNull(),
                dragonDownGameSec = objSnap.child("dragonDownGameSec").intOrNull(),
                dragonEventId = objSnap.child("dragonEventId").lng(),
                dragonUpdatedBy = objSnap.child("dragonUpdatedBy").str(),
                dragonUpdatedAt = objSnap.child("dragonUpdatedAt").lng(),
                baronDownServerMs = objSnap.child("baronDownServerMs").lngOrNull(),
                baronDownGameSec = objSnap.child("baronDownGameSec").intOrNull(),
                baronEventId = objSnap.child("baronEventId").lng(),
                baronUpdatedBy = objSnap.child("baronUpdatedBy").str(),
                baronUpdatedAt = objSnap.child("baronUpdatedAt").lng(),
                countUpdatedBy = objSnap.child("countUpdatedBy").str(),
                countUpdatedAt = objSnap.child("countUpdatedAt").lng()
            )
        } else null

        return DuoRoomSnapshot(
            roomCode = roomCode,
            meta = meta,
            members = members,
            clock = clock,
            enemies = enemies,
            jungle = jungle,
            objectives = objectives
        )
    }

    private fun DataSnapshot.str(default: String = ""): String = getValue(String::class.java) ?: default
    private fun DataSnapshot.bool(default: Boolean = false): Boolean = getValue(Boolean::class.java) ?: default
    private fun DataSnapshot.lng(default: Long = 0L): Long = (value as? Number)?.toLong() ?: default
    private fun DataSnapshot.lngOrNull(): Long? = (value as? Number)?.toLong()
    private fun DataSnapshot.int(default: Int = 0): Int = (value as? Number)?.toInt() ?: default
    private fun DataSnapshot.intOrNull(): Int? = (value as? Number)?.toInt()

    companion object {
        private const val TAG = "DuoSyncClient"
        private const val MAX_CREATE_RETRIES = 3
        const val DEFAULT_RTDB_URL =
            "https://lol-gank-flash-timer-default-rtdb.asia-southeast1.firebasedatabase.app"
    }
}
