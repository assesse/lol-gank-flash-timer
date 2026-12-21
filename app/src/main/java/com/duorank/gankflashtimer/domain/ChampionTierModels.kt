package com.duorank.gankflashtimer.domain

enum class LolPsRankedTier(
    val tierId: Int,
    val labelKo: String,
    val shortLabelKo: String
) {
    IRON_TO_PLAT(1, "브실골플", "브실골플"),
    EMERALD_PLUS(2, "에메랄드+", "에메+"),
    DIAMOND_PLUS(13, "다이아+", "다이아+"),
    MASTER_PLUS(3, "마스터+", "마스터+"),
    GRANDMASTER_PLUS(15, "그랜드마스터+", "그마+"),
    CHALLENGER(16, "챌린저", "챌린저");

    companion object {
        fun fromTierId(id: Int): LolPsRankedTier {
            return entries.firstOrNull { it.tierId == id } ?: EMERALD_PLUS
        }
    }
}

data class LolPsPatchOption(
    val versionId: Int = 0,
    val description: String = ""
)

enum class TierGroupKey(
    val titleKo: String,
    val defaultExpandedJungle: Boolean,
    val defaultExpandedAll: Boolean
) {
    OP("OP", true, true),
    TIER_1("1티어", true, true),
    TIER_2("2티어", true, true),
    TIER_3("3티어", true, false),
    TIER_4("4티어", false, false),
    TIER_5("5티어", false, false),
    UNRANKED("미집계 · 기타", false, false)
}

data class RankedChampionItem(
    val champion: Champion,
    val tierEntry: ChampionTierEntry?,
    val displayRank: Int?
)

data class ChampionTierGroup(
    val key: TierGroupKey,
    val items: List<RankedChampionItem>
)

data class ChampionTierEntry(
    val championKey: Int = 0,
    val tier: Int = 5,
    val isOp: Boolean = false,
    val score: Double = 0.0,
    val rank: Int = Int.MAX_VALUE
) {
    val badgeLabel: String
        get() = if (isOp) "OP" else "${tier}T"
}

data class ChampionTierSnapshot(
    val source: String = "LOL.PS",
    val patchVersion: String = "",
    val fetchedAtMs: Long = 0L,
    val jungleByKey: Map<Int, ChampionTierEntry> = emptyMap(),
    val overallByKey: Map<Int, ChampionTierEntry> = emptyMap(),
    val appliedTierId: Int = LolPsRankedTier.EMERALD_PLUS.tierId,
    val appliedVersionId: Int = 0,
    val availablePatches: List<LolPsPatchOption> = emptyList()
) {
    val isEmpty: Boolean
        get() = jungleByKey.isEmpty() && overallByKey.isEmpty()

    fun isStale(nowMs: Long, ttlMs: Long = DEFAULT_CACHE_TTL_MS): Boolean {
        return isEmpty || (nowMs - fetchedAtMs) >= ttlMs
    }

    fun isStaleFor(
        nowMs: Long,
        requestedTierId: Int,
        requestedVersionId: Int,
        ttlMs: Long = DEFAULT_CACHE_TTL_MS
    ): Boolean {
        if (isStale(nowMs, ttlMs)) return true
        if (appliedTierId != requestedTierId) return true
        if (requestedVersionId > 0 && appliedVersionId != requestedVersionId) return true
        return false
    }

    companion object {
        const val DEFAULT_CACHE_TTL_MS = 6L * 60L * 60L * 1000L
    }
}

object ChampionTierSorter {

    private val entryComparator = compareBy<ChampionTierEntry>(
        { if (it.isOp) 0 else 1 },
        { it.tier },
        { it.rank },
        { -it.score }
    )

    fun isBetterEntry(candidate: ChampionTierEntry, existing: ChampionTierEntry): Boolean {
        return entryComparator.compare(candidate, existing) < 0
    }

    fun groupKeyFor(entry: ChampionTierEntry?): TierGroupKey {
        if (entry == null) return TierGroupKey.UNRANKED
        if (entry.isOp) return TierGroupKey.OP
        return when (entry.tier) {
            1 -> TierGroupKey.TIER_1
            2 -> TierGroupKey.TIER_2
            3 -> TierGroupKey.TIER_3
            4 -> TierGroupKey.TIER_4
            else -> TierGroupKey.TIER_5
        }
    }

    fun displayEntryFor(
        championKey: Int,
        jungleOnly: Boolean,
        searchQuery: String,
        snapshot: ChampionTierSnapshot
    ): ChampionTierEntry? {
        if (snapshot.isEmpty) return null
        return if (searchQuery.isNotBlank()) {
            if (jungleOnly) {
                snapshot.jungleByKey[championKey] ?: snapshot.overallByKey[championKey]
            } else {
                snapshot.overallByKey[championKey]
            }
        } else if (jungleOnly) {
            snapshot.jungleByKey[championKey]
        } else {
            snapshot.overallByKey[championKey]
        }
    }

    fun filterAndSort(
        allChampions: List<Champion>,
        jungleOnly: Boolean,
        searchQuery: String,
        snapshot: ChampionTierSnapshot
    ): List<Champion> {
        val base = if (searchQuery.isNotBlank()) {
            allChampions.filter { KoreanSearch.matches(it, searchQuery) }
        } else if (jungleOnly) {
            allChampions.filter {
                JungleDatabase.isRecommendedJungler(it) || snapshot.jungleByKey.containsKey(it.key)
            }
        } else {
            allChampions
        }

        if (snapshot.isEmpty) {
            return base
        }

        return base.sortedWith { a, b ->
            val ea = displayEntryFor(a.key, jungleOnly, searchQuery, snapshot)
            val eb = displayEntryFor(b.key, jungleOnly, searchQuery, snapshot)
            when {
                ea != null && eb != null -> {
                    val cmp = entryComparator.compare(ea, eb)
                    if (cmp != 0) cmp else a.nameKo.compareTo(b.nameKo)
                }
                ea != null -> -1
                eb != null -> 1
                else -> a.nameKo.compareTo(b.nameKo)
            }
        }
    }

    fun buildTierGroups(
        allChampions: List<Champion>,
        jungleOnly: Boolean,
        searchQuery: String,
        snapshot: ChampionTierSnapshot
    ): List<ChampionTierGroup> {
        val sorted = filterAndSort(allChampions, jungleOnly, searchQuery, snapshot)
        if (sorted.isEmpty()) return emptyList()

        if (snapshot.isEmpty) {
            return listOf(
                ChampionTierGroup(
                    key = TierGroupKey.UNRANKED,
                    items = sorted.map { RankedChampionItem(it, null, null) }
                )
            )
        }

        val buckets = TierGroupKey.entries.associateWith { mutableListOf<RankedChampionItem>() }
        var nextRank = 1
        for (champ in sorted) {
            val entry = displayEntryFor(champ.key, jungleOnly, searchQuery, snapshot)
            val groupKey = groupKeyFor(entry)
            val displayRank = if (entry != null) nextRank++ else null
            buckets.getValue(groupKey).add(
                RankedChampionItem(
                    champion = champ,
                    tierEntry = entry,
                    displayRank = displayRank
                )
            )
        }

        return TierGroupKey.entries.mapNotNull { key ->
            val items = buckets.getValue(key)
            if (items.isEmpty()) null else ChampionTierGroup(key = key, items = items)
        }
    }
}
