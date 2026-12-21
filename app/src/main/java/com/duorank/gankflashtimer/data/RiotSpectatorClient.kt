package com.duorank.gankflashtimer.data

import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.CosmicSource
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.EnemySlot
import com.duorank.gankflashtimer.domain.RoleCandidate
import com.duorank.gankflashtimer.domain.RoleClassifier
import com.duorank.gankflashtimer.domain.TeamSide
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class RiotApiAuthException(
    val statusCode: Int,
    message: String
) : IllegalStateException(message)

class RiotRateLimitException(
    val retryAfterSec: Int?,
    message: String
) : IllegalStateException(message)

sealed class LiveMatchProbeResult {
    data class Active(val match: LiveMatchResult) : LiveMatchProbeResult()
    data object NotInGame : LiveMatchProbeResult()
}

data class LiveMatchResult(
    val ourTeamSide: TeamSide,
    val enemies: List<EnemySlot>,
    val gameLengthSec: Int,
    val enemyJungler: Champion?,
    val gameId: Long = 0L,
    val gameStartTimeMs: Long = 0L
)

private data class RiotAccountDto(
    @SerializedName("puuid") val puuid: String? = null,
    @SerializedName("gameName") val gameName: String? = null,
    @SerializedName("tagLine") val tagLine: String? = null
)

private data class SpectatorGameDto(
    @SerializedName("gameId") val gameId: Long? = null,
    @SerializedName("gameStartTime") val gameStartTime: Long? = null,
    @SerializedName("gameLength") val gameLength: Int? = null,
    @SerializedName("participants") val participants: List<SpectatorParticipantDto>? = null
)

private data class SpectatorParticipantDto(
    @SerializedName("puuid") val puuid: String? = null,
    @SerializedName("riotId") val riotId: String? = null,
    @SerializedName("teamId") val teamId: Long? = null,
    @SerializedName("spell1Id") val spell1Id: Long? = null,
    @SerializedName("spell2Id") val spell2Id: Long? = null,
    @SerializedName("championId") val championId: Long? = null,
    @SerializedName("perks") val perks: SpectatorPerksDto? = null
)

private data class SpectatorPerksDto(
    @SerializedName("perkIds") val perkIds: List<Long>? = null,
    @SerializedName("perkStyle") val perkStyle: Long? = null,
    @SerializedName("perkSubStyle") val perkSubStyle: Long? = null
)

class RiotSpectatorClient {
    private val gson = Gson()
    private val puuidCache = ConcurrentHashMap<String, String>()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun clearPuuidCache() {
        puuidCache.clear()
    }

    suspend fun verifyApiKey(riotApiKey: String, platform: String = "kr"): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = riotApiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Riot API 키를 입력하세요."))
        }
        val cleanPlatform = platform.trim().lowercase().ifEmpty { "kr" }
        val req = Request.Builder()
            .url("https://$cleanPlatform.api.riotgames.com/lol/status/v4/platform-data")
            .header("X-Riot-Token", cleanKey)
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> "연결 성공 ($cleanPlatform 서버 정상)"
                    401, 403 -> throw RiotApiAuthException(
                        resp.code,
                        "Riot API 키가 만료되었거나 유효하지 않습니다 (HTTP ${resp.code})."
                    )
                    429 -> throw IllegalStateException("Riot API 호출 한도 초과 (잠시 후 재시도).")
                    else -> throw IllegalStateException("Riot 서버 응답 오류 (HTTP ${resp.code}).")
                }
            }
        }
    }

    suspend fun probeLiveMatch(
        riotApiKey: String,
        riotId: String,
        platform: String = "kr",
        champions: List<Champion>
    ): Result<LiveMatchProbeResult> = withContext(Dispatchers.IO) {
        val cleanKey = riotApiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Riot API 키가 없습니다."))
        }
        val (gameName, tagLine) = parseRiotId(riotId)
            ?: return@withContext Result.failure(IllegalArgumentException("소환사명#태그 형식을 입력하세요 (예: 닉네임#KR1)."))

        val cleanPlatform = platform.trim().lowercase().ifEmpty { "kr" }
        val cluster = regionalClusterFor(cleanPlatform)
        val cacheKey = "$cleanPlatform|${gameName.lowercase()}#${tagLine.lowercase()}"

        runCatching {
            val puuid = puuidCache[cacheKey] ?: run {
                val encodedName = encodePathSegment(gameName)
                val encodedTag = encodePathSegment(tagLine)
                val acctUrl = "https://$cluster.api.riotgames.com/riot/account/v1/accounts/by-riot-id/$encodedName/$encodedTag"
                val acctReq = Request.Builder()
                    .url(acctUrl)
                    .header("X-Riot-Token", cleanKey)
                    .get()
                    .build()

                client.newCall(acctReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    when (resp.code) {
                        200 -> gson.fromJson(body, RiotAccountDto::class.java)?.puuid
                            ?.also { resolved -> puuidCache[cacheKey] = resolved }
                            ?: throw IllegalStateException("PUUID를 찾을 수 없습니다.")
                        401, 403 -> throw RiotApiAuthException(
                            resp.code,
                            "Riot API 키 만료/오류 (HTTP ${resp.code})"
                        )
                        404 -> throw IllegalStateException("소환사 '$gameName#$tagLine'을(를) 찾을 수 없습니다.")
                        429 -> throw RiotRateLimitException(
                            resp.header("Retry-After")?.toIntOrNull(),
                            "Riot API 요청 한도 초과 (429)"
                        )
                        else -> throw IllegalStateException("계정 조회 실패 (HTTP ${resp.code})")
                    }
                }
            }

            val specUrl = "https://$cleanPlatform.api.riotgames.com/lol/spectator/v5/active-games/by-summoner/$puuid"
            val specReq = Request.Builder()
                .url(specUrl)
                .header("X-Riot-Token", cleanKey)
                .get()
                .build()

            client.newCall(specReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when (resp.code) {
                    200 -> LiveMatchProbeResult.Active(parseSpectatorJson(body, puuid, champions))
                    401, 403 -> throw RiotApiAuthException(
                        resp.code,
                        "Riot API 키 만료/오류 (HTTP ${resp.code})"
                    )
                    404 -> LiveMatchProbeResult.NotInGame
                    429 -> throw RiotRateLimitException(
                        resp.header("Retry-After")?.toIntOrNull(),
                        "Riot API 요청 한도 초과 (429)"
                    )
                    else -> throw IllegalStateException("실시간 게임 조회 실패 (HTTP ${resp.code})")
                }
            }
        }
    }

    suspend fun fetchLiveMatch(
        riotApiKey: String,
        riotId: String,
        platform: String = "kr",
        champions: List<Champion>
    ): Result<LiveMatchResult> {
        return probeLiveMatch(riotApiKey, riotId, platform, champions).mapCatching { probe ->
            when (probe) {
                is LiveMatchProbeResult.Active -> probe.match
                LiveMatchProbeResult.NotInGame -> throw IllegalStateException(
                    "현재 진행 중인 게임이 없습니다 (로딩 진입 후 재시도)."
                )
            }
        }
    }

    internal fun parseSpectatorJson(
        rawJson: String,
        targetPuuid: String,
        champions: List<Champion>
    ): LiveMatchResult {
        val dto = gson.fromJson(rawJson, SpectatorGameDto::class.java)
            ?: throw IllegalStateException("실시간 게임 데이터 파싱 실패")
        val participants = dto.participants.orEmpty()
        if (participants.isEmpty()) {
            throw IllegalStateException("참가자 목록이 비어 있습니다.")
        }

        val myParticipant = participants.firstOrNull { it.puuid == targetPuuid } ?: participants.first()
        val myTeamId = myParticipant.teamId ?: 100L
        val ourTeamSide = if (myTeamId == 200L) TeamSide.RED else TeamSide.BLUE

        val champByKey = champions.associateBy { it.key }
        val enemyParticipants = participants.filter { (it.teamId ?: 100L) != myTeamId }.take(5)
        val roles = EnemyRole.entries

        val candidates = enemyParticipants.map { p ->
            val champ = p.championId?.toInt()?.let { champByKey[it] }
            RoleCandidate(
                champion = champ,
                spell1Id = p.spell1Id ?: 0L,
                spell2Id = p.spell2Id ?: 0L,
                perkIds = p.perks?.perkIds.orEmpty(),
                perkStyle = p.perks?.perkStyle ?: 0L,
                perkSubStyle = p.perks?.perkSubStyle ?: 0L
            )
        }

        // Exact 5! optimal lane assignment into [TOP, JG, MID, BOT, SUP]
        val assignedIndices = RoleClassifier.assignRoles(candidates)
        val orderedEnemies = assignedIndices.mapIndexed { roleIdx, participantIdx ->
            val p = enemyParticipants[participantIdx]
            val champ = candidates[participantIdx].champion
            val hasFlash = p.spell1Id == FLASH_SPELL_ID || p.spell2Id == FLASH_SPELL_ID
            val hasCosmic = p.perks?.perkIds?.contains(COSMIC_INSIGHT_PERK_ID) == true
            val hasUltHunter = p.perks?.perkIds?.contains(ULTIMATE_HUNTER_PERK_ID) == true
            val role = roles.getOrElse(roleIdx) { EnemyRole.SUP }
            EnemySlot(
                role = role,
                champion = champ,
                riotId = p.riotId?.takeIf { it.isNotBlank() },
                hasFlashSpell = hasFlash,
                hasCosmicInsight = hasCosmic,
                cosmicSource = CosmicSource.RIOT_CONFIRMED,
                hasUltimateHunter = hasUltHunter
            )
        }

        val smiteParticipantIdx = enemyParticipants.indexOfFirst {
            it.spell1Id == SMITE_SPELL_ID || it.spell2Id == SMITE_SPELL_ID
        }
        val enemyJungler = orderedEnemies.getOrNull(1)?.champion
            ?: smiteParticipantIdx.takeIf { it in candidates.indices }?.let { candidates[it].champion }

        return LiveMatchResult(
            ourTeamSide = ourTeamSide,
            enemies = orderedEnemies,
            gameLengthSec = (dto.gameLength ?: 0).coerceAtLeast(0),
            enemyJungler = enemyJungler,
            gameId = dto.gameId ?: 0L,
            gameStartTimeMs = dto.gameStartTime ?: 0L
        )
    }

    internal fun parseRiotId(input: String): Pair<String, String>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        return if ('#' in trimmed) {
            val parts = trimmed.split('#', limit = 2)
            val name = parts[0].trim()
            val tag = parts[1].trim().ifEmpty { "KR1" }
            if (name.isEmpty()) null else name to tag
        } else {
            trimmed to "KR1"
        }
    }

    private fun encodePathSegment(segment: String): String {
        return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }

    private fun regionalClusterFor(platform: String): String = when (platform) {
        "kr", "jp1" -> "asia"
        "na1", "br1", "la1", "la2" -> "americas"
        "euw1", "eun1", "tr1", "ru" -> "europe"
        "oc1", "sg2", "tw2", "vn2" -> "sea"
        else -> "asia"
    }

    companion object {
        const val FLASH_SPELL_ID = 4L
        const val SMITE_SPELL_ID = 11L
        const val COSMIC_INSIGHT_PERK_ID = 8347L
        const val ULTIMATE_HUNTER_PERK_ID = 8106L
    }
}
