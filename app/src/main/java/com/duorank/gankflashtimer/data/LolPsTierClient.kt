package com.duorank.gankflashtimer.data

import com.duorank.gankflashtimer.domain.ChampionTierEntry
import com.duorank.gankflashtimer.domain.ChampionTierSnapshot
import com.duorank.gankflashtimer.domain.ChampionTierSorter
import com.duorank.gankflashtimer.domain.LolPsPatchOption
import com.duorank.gankflashtimer.domain.LolPsRankedTier
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class LolPsTierClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    internal fun buildStatsDataUrl(tierId: Int, versionId: Int): String {
        return buildString {
            append(LOLPS_STATS_DATA_URL)
            append("?tier=")
            append(tierId)
            if (versionId > 0) {
                append("&version=")
                append(versionId)
            }
        }
    }

    suspend fun fetchTierSnapshot(
        tierId: Int = LolPsRankedTier.EMERALD_PLUS.tierId,
        versionId: Int = 0,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ChampionTierSnapshot> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(buildStatsDataUrl(tierId, versionId))
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("LOL.PS 조회 실패 (HTTP ${resp.code})")
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    throw IllegalStateException("LOL.PS 응답이 비어 있습니다.")
                }
                parseSvelteKitDataJson(
                    rawJson = body,
                    fetchedAtMs = nowMs,
                    requestedTierId = tierId,
                    requestedVersionId = versionId
                )
            }
        }
    }

    internal fun parseSvelteKitDataJson(
        rawJson: String,
        fetchedAtMs: Long,
        requestedTierId: Int = LolPsRankedTier.EMERALD_PLUS.tierId,
        requestedVersionId: Int = 0
    ): ChampionTierSnapshot {
        val rootObj = JsonParser.parseString(rawJson).asJsonObject
        val nodes = rootObj.getAsJsonArray("nodes")
            ?: throw IllegalStateException("LOL.PS nodes 필드가 없습니다.")

        val dataArr = findDataArrayWithKey(nodes, "tierlist")
            ?: throw IllegalStateException("LOL.PS tierlist 노드를 찾지 못했습니다.")

        val pageRoot = dataArr.get(0).asJsonObject
        val availablePatches = extractAvailablePatches(nodes, dataArr, pageRoot)

        val initialQueryObj = resolve(dataArr, pageRoot.get("initialQuery"))
            ?.takeIf { it.isJsonObject }?.asJsonObject
        val appliedTierId = initialQueryObj?.let { resolveInt(dataArr, it.get("tierId")) } ?: requestedTierId
        val appliedVersionId = initialQueryObj?.let { resolveInt(dataArr, it.get("versionId")) } ?: requestedVersionId

        val patchVersion = availablePatches
            .firstOrNull { it.versionId == appliedVersionId }
            ?.description
            ?.takeIf { it.isNotBlank() }
            ?: extractLatestPatchDescription(dataArr, pageRoot)

        val tierlistObj = resolve(dataArr, pageRoot.get("tierlist"))?.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw IllegalStateException("LOL.PS tierlist 데이터가 없습니다.")
        val rowsArr = resolve(dataArr, tierlistObj.get("rows"))?.takeIf { it.isJsonArray }?.asJsonArray
            ?: throw IllegalStateException("LOL.PS tierlist.rows 데이터가 없습니다.")

        val jungleByKey = mutableMapOf<Int, ChampionTierEntry>()
        val overallByKey = mutableMapOf<Int, ChampionTierEntry>()

        for (rowRef in rowsArr) {
            val rowObj = resolve(dataArr, rowRef)?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val championId = resolveInt(dataArr, rowObj.get("championId")) ?: continue
            val laneId = resolveInt(dataArr, rowObj.get("laneId")) ?: continue
            val tier = (resolveInt(dataArr, rowObj.get("opTier")) ?: 5).coerceIn(1, 5)
            val isOp = resolveBoolean(dataArr, rowObj.get("isOp")) ?: false
            val score = resolveDouble(dataArr, rowObj.get("opScore")) ?: 0.0
            val laneRank = resolveInt(dataArr, rowObj.get("ranking")) ?: Int.MAX_VALUE
            val overallRank = resolveInt(dataArr, rowObj.get("overallRanking")) ?: laneRank

            if (laneId == JUNGLE_LANE_ID) {
                val candidate = ChampionTierEntry(
                    championKey = championId,
                    tier = tier,
                    isOp = isOp,
                    score = score,
                    rank = laneRank
                )
                val existing = jungleByKey[championId]
                if (existing == null || ChampionTierSorter.isBetterEntry(candidate, existing)) {
                    jungleByKey[championId] = candidate
                }
            }

            val overallCandidate = ChampionTierEntry(
                championKey = championId,
                tier = tier,
                isOp = isOp,
                score = score,
                rank = overallRank
            )
            val existingOverall = overallByKey[championId]
            if (existingOverall == null || ChampionTierSorter.isBetterEntry(overallCandidate, existingOverall)) {
                overallByKey[championId] = overallCandidate
            }
        }

        if (jungleByKey.isEmpty() && overallByKey.isEmpty()) {
            throw IllegalStateException("LOL.PS 티어 데이터를 파싱하지 못했습니다.")
        }

        return ChampionTierSnapshot(
            source = "LOL.PS",
            patchVersion = patchVersion,
            fetchedAtMs = fetchedAtMs,
            jungleByKey = jungleByKey,
            overallByKey = overallByKey,
            appliedTierId = appliedTierId,
            appliedVersionId = appliedVersionId,
            availablePatches = availablePatches
        )
    }

    private fun findDataArrayWithKey(nodes: JsonArray, rootKey: String): JsonArray? {
        for (nodeEl in nodes) {
            if (!nodeEl.isJsonObject) continue
            val dataEl = nodeEl.asJsonObject.get("data") ?: continue
            if (!dataEl.isJsonArray) continue
            val dataArr = dataEl.asJsonArray
            if (dataArr.size() == 0) continue
            val first = dataArr.get(0)
            if (first.isJsonObject && first.asJsonObject.has(rootKey)) {
                return dataArr
            }
        }
        return null
    }

    private fun extractAvailablePatches(
        nodes: JsonArray,
        tierDataArr: JsonArray,
        tierPageRoot: JsonObject
    ): List<LolPsPatchOption> {
        val patches = mutableListOf<LolPsPatchOption>()

        val statusArr = resolve(tierDataArr, tierPageRoot.get("regionStatsStatus"))
            ?.takeIf { it.isJsonArray }?.asJsonArray
        if (statusArr != null && statusArr.size() > 0) {
            val firstObj = resolve(tierDataArr, statusArr.get(0))
                ?.takeIf { it.isJsonObject }?.asJsonObject
            val activeVersions = firstObj?.let { resolve(tierDataArr, it.get("activeVersions")) }
                ?.takeIf { it.isJsonArray }?.asJsonArray
            if (activeVersions != null) {
                for (verRef in activeVersions) {
                    val verObj = resolve(tierDataArr, verRef)?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val vid = resolveInt(tierDataArr, verObj.get("versionId")) ?: continue
                    val desc = resolveString(tierDataArr, verObj.get("description")).orEmpty().trim()
                    if (vid > 0 && desc.isNotEmpty()) {
                        patches.add(LolPsPatchOption(versionId = vid, description = desc))
                    }
                }
            }
        }

        if (patches.isEmpty()) {
            val versionDataArr = findDataArrayWithKey(nodes, "versionInfo")
            if (versionDataArr != null) {
                val verRoot = versionDataArr.get(0).asJsonObject
                val versionInfoArr = resolve(versionDataArr, verRoot.get("versionInfo"))
                    ?.takeIf { it.isJsonArray }?.asJsonArray
                if (versionInfoArr != null) {
                    for (verRef in versionInfoArr) {
                        val verObj = resolve(versionDataArr, verRef)?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                        val vid = resolveInt(versionDataArr, verObj.get("versionId")) ?: continue
                        val desc = resolveString(versionDataArr, verObj.get("description")).orEmpty().trim()
                        if (vid > 0 && desc.isNotEmpty()) {
                            patches.add(LolPsPatchOption(versionId = vid, description = desc))
                        }
                    }
                }
            }
        }

        return patches
            .distinctBy { it.versionId }
            .sortedByDescending { it.versionId }
    }

    private fun extractLatestPatchDescription(dataArr: JsonArray, pageRoot: JsonObject): String {
        val statusArr = resolve(dataArr, pageRoot.get("regionStatsStatus"))
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return ""
        if (statusArr.size() == 0) return ""
        val firstObj = resolve(dataArr, statusArr.get(0))
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return ""
        return resolveString(dataArr, firstObj.get("latestDescription")).orEmpty().trim()
    }

    private fun resolve(arr: JsonArray, elem: JsonElement?): JsonElement? {
        if (elem == null || elem.isJsonNull) return null
        if (elem.isJsonPrimitive && elem.asJsonPrimitive.isNumber) {
            val idx = runCatching { elem.asInt }.getOrNull() ?: return elem
            return if (idx in 0 until arr.size()) {
                val target = arr.get(idx)
                if (target.isJsonNull) null else target
            } else {
                // SvelteKit devalue negative sentinel values (-1 undefined, -2 NaN, etc.)
                null
            }
        }
        return elem
    }

    private fun resolveInt(arr: JsonArray, elem: JsonElement?): Int? {
        val resolved = resolve(arr, elem) ?: return null
        if (!resolved.isJsonPrimitive) return null
        val prim = resolved.asJsonPrimitive
        return when {
            prim.isNumber -> runCatching { prim.asInt }.getOrNull()
            prim.isString -> prim.asString.toIntOrNull()
            else -> null
        }
    }

    private fun resolveDouble(arr: JsonArray, elem: JsonElement?): Double? {
        val resolved = resolve(arr, elem) ?: return null
        if (!resolved.isJsonPrimitive) return null
        val prim = resolved.asJsonPrimitive
        return when {
            prim.isNumber -> runCatching { prim.asDouble }.getOrNull()
            prim.isString -> prim.asString.toDoubleOrNull()
            else -> null
        }
    }

    private fun resolveBoolean(arr: JsonArray, elem: JsonElement?): Boolean? {
        val resolved = resolve(arr, elem) ?: return null
        if (!resolved.isJsonPrimitive) return null
        val prim = resolved.asJsonPrimitive
        return when {
            prim.isBoolean -> prim.asBoolean
            prim.isString -> prim.asString.toBooleanStrictOrNull()
            else -> null
        }
    }

    private fun resolveString(arr: JsonArray, elem: JsonElement?): String? {
        val resolved = resolve(arr, elem) ?: return null
        if (!resolved.isJsonPrimitive) return null
        return runCatching { resolved.asString }.getOrNull()
    }

    companion object {
        const val LOLPS_STATS_DATA_URL = "https://lol.ps/statistics/__data.json"
        const val JUNGLE_LANE_ID = 1
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36"
    }
}
