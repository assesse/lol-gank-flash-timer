package com.duorank.gankflashtimer.domain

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
    val overallByKey: Map<Int, ChampionTierEntry> = emptyMap()
) {
    val isEmpty: Boolean
        get() = jungleByKey.isEmpty() && overallByKey.isEmpty()

    fun isStale(nowMs: Long, ttlMs: Long = DEFAULT_CACHE_TTL_MS): Boolean {
        return isEmpty || (nowMs - fetchedAtMs) >= ttlMs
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
}
