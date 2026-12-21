package com.duorank.gankflashtimer

import com.duorank.gankflashtimer.data.LolPsTierClient
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.ChampionTierEntry
import com.duorank.gankflashtimer.domain.ChampionTierSnapshot
import com.duorank.gankflashtimer.domain.ChampionTierSorter
import com.duorank.gankflashtimer.domain.LolPsPatchOption
import com.duorank.gankflashtimer.domain.LolPsRankedTier
import com.duorank.gankflashtimer.domain.TierGroupKey
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LolPsTierClientTest {

    @Test
    fun buildStatsDataUrl_appendsTierAndOptionalVersion() {
        val client = LolPsTierClient()
        assertEquals(
            "https://lol.ps/statistics/__data.json?tier=13",
            client.buildStatsDataUrl(tierId = 13, versionId = 0)
        )
        assertEquals(
            "https://lol.ps/statistics/__data.json?tier=13&version=160",
            client.buildStatsDataUrl(tierId = 13, versionId = 160)
        )
    }

    @Test
    fun parseSvelteKitDataJson_extractsPatchVersionsAppliedQueryAndRankings() {
        val raw = """
            {
              "type": "data",
              "nodes": [
                null,
                { "type": "data", "data": [{ "locale": 1 }, "ko"] },
                {
                  "type": "data",
                  "data": [
                    { "regionStatsStatus": 1, "initialQuery": 8, "tierlist": 11 },
                    [2],
                    { "latestDescription": 3, "activeVersions": 4, "pendingVersionId": -1 },
                    "26.24",
                    [5, 6],
                    { "versionId": 7, "description": 3 },
                    { "versionId": 9, "description": 10 },
                    161,
                    { "tierId": 40, "versionId": 9 },
                    160,
                    "26.23",
                    { "rows": 12 },
                    [13, 22, 31],
                    { "championId": 14, "laneId": 15, "opTier": 16, "isOp": 17, "opScore": 18, "ranking": 19, "overallRanking": 20, "extra": 21 },
                    64, 1, 1, true, "57.73", 1, 1, -1,
                    { "championId": 23, "laneId": 24, "opTier": 25, "isOp": 26, "opScore": 27, "ranking": 28, "overallRanking": 29, "extra": 30 },
                    143, 1, 1, false, "55.18", 2, 6, -1,
                    { "championId": 32, "laneId": 33, "opTier": 34, "isOp": 35, "opScore": 36, "ranking": 37, "overallRanking": 38, "extra": 39 },
                    143, 4, 3, false, "49.10", 12, 80, -1,
                    13
                  ]
                }
              ]
            }
        """.trimIndent()

        val client = LolPsTierClient()
        val snap = client.parseSvelteKitDataJson(
            rawJson = raw,
            fetchedAtMs = 123_456L,
            requestedTierId = 13,
            requestedVersionId = 160
        )

        assertEquals("LOL.PS", snap.source)
        assertEquals(13, snap.appliedTierId)
        assertEquals(160, snap.appliedVersionId)
        assertEquals("26.23", snap.patchVersion)
        assertEquals(
            listOf(LolPsPatchOption(161, "26.24"), LolPsPatchOption(160, "26.23")),
            snap.availablePatches
        )

        // Jungle map only contains laneId == 1 rows
        assertEquals(2, snap.jungleByKey.size)
        val lee = snap.jungleByKey[64]
        assertNotNull(lee)
        assertTrue(lee!!.isOp)
        assertEquals("OP", lee.badgeLabel)
        assertEquals(57.73, lee.score, 0.001)

        val zyraJg = snap.jungleByKey[143]
        assertNotNull(zyraJg)
        assertFalse(zyraJg!!.isOp)
        assertEquals("1T", zyraJg.badgeLabel)

        // Overall map keeps better entry when Zyra appears in Jungle (T1 #6) and Support (T3 #80)
        val zyraOverall = snap.overallByKey[143]
        assertNotNull(zyraOverall)
        assertEquals(1, zyraOverall!!.tier)
        assertEquals(6, zyraOverall.rank)
    }

    @Test
    fun gsonRoundTripPreservesTierSnapshotAndPatchOptions() {
        val original = ChampionTierSnapshot(
            source = "LOL.PS",
            patchVersion = "26.24",
            fetchedAtMs = 999L,
            jungleByKey = mapOf(
                64 to ChampionTierEntry(championKey = 64, tier = 1, isOp = true, score = 57.73, rank = 1),
                143 to ChampionTierEntry(championKey = 143, tier = 1, isOp = false, score = 55.18, rank = 2)
            ),
            overallByKey = mapOf(
                64 to ChampionTierEntry(championKey = 64, tier = 1, isOp = true, score = 57.73, rank = 1),
                41 to ChampionTierEntry(championKey = 41, tier = 1, isOp = true, score = 56.45, rank = 2)
            ),
            appliedTierId = LolPsRankedTier.DIAMOND_PLUS.tierId,
            appliedVersionId = 161,
            availablePatches = listOf(
                LolPsPatchOption(161, "26.24"),
                LolPsPatchOption(160, "26.23")
            )
        )

        val gson = Gson()
        val restored = gson.fromJson(gson.toJson(original), ChampionTierSnapshot::class.java)
        assertEquals(original, restored)
    }

    @Test
    fun buildTierGroups_separatesTiersStrictlyWithContinuousRankNumbers() {
        val lee = Champion(id = "LeeSin", key = 64, nameKo = "리 신")
        val zyra = Champion(id = "Zyra", key = 143, nameKo = "자이라")
        val jarvan = Champion(id = "JarvanIV", key = 59, nameKo = "자르반 4세")
        val brand = Champion(id = "Brand", key = 63, nameKo = "브랜드")
        val all = listOf(brand, jarvan, zyra, lee)

        val snap = ChampionTierSnapshot(
            patchVersion = "26.24",
            fetchedAtMs = 1_000L,
            jungleByKey = mapOf(
                64 to ChampionTierEntry(64, tier = 1, isOp = true, score = 57.7, rank = 1),
                143 to ChampionTierEntry(143, tier = 1, isOp = false, score = 55.1, rank = 2),
                59 to ChampionTierEntry(59, tier = 2, isOp = false, score = 52.6, rank = 3)
            )
        )

        val groups = ChampionTierSorter.buildTierGroups(all, jungleOnly = true, searchQuery = "", snapshot = snap)
        assertEquals(
            listOf(TierGroupKey.OP, TierGroupKey.TIER_1, TierGroupKey.TIER_2, TierGroupKey.UNRANKED),
            groups.map { it.key }
        )
        assertEquals(listOf("LeeSin"), groups[0].items.map { it.champion.id })
        assertEquals(listOf(1), groups[0].items.map { it.displayRank })

        assertEquals(listOf("Zyra"), groups[1].items.map { it.champion.id })
        assertEquals(listOf(2), groups[1].items.map { it.displayRank })

        assertEquals(listOf("JarvanIV"), groups[2].items.map { it.champion.id })
        assertEquals(listOf(3), groups[2].items.map { it.displayRank })

        assertEquals(listOf("Brand"), groups[3].items.map { it.champion.id })
        assertNull(groups[3].items.first().displayRank)
    }

    @Test
    fun filterAndSort_sortsJungleAndAllTabsAndSearchByTier() {
        val lee = Champion(id = "LeeSin", key = 64, nameKo = "리 신")
        val zyra = Champion(id = "Zyra", key = 143, nameKo = "자이라")
        val brand = Champion(id = "Brand", key = 63, nameKo = "브랜드")
        val gangplank = Champion(id = "Gangplank", key = 41, nameKo = "갱플랭크")
        val offMetaNewJg = Champion(id = "Sona", key = 37, nameKo = "소나")

        val all = listOf(offMetaNewJg, gangplank, brand, zyra, lee)
        val snap = ChampionTierSnapshot(
            patchVersion = "26.24",
            fetchedAtMs = 1_000L,
            jungleByKey = mapOf(
                37 to ChampionTierEntry(37, tier = 2, isOp = false, score = 52.0, rank = 5),
                64 to ChampionTierEntry(64, tier = 1, isOp = true, score = 57.7, rank = 1),
                143 to ChampionTierEntry(143, tier = 1, isOp = false, score = 55.1, rank = 2)
            ),
            overallByKey = mapOf(
                41 to ChampionTierEntry(41, tier = 1, isOp = true, score = 56.4, rank = 2),
                64 to ChampionTierEntry(64, tier = 1, isOp = true, score = 57.7, rank = 1),
                143 to ChampionTierEntry(143, tier = 1, isOp = false, score = 55.1, rank = 4)
            )
        )

        val jgSorted = ChampionTierSorter.filterAndSort(all, jungleOnly = true, searchQuery = "", snapshot = snap)
        assertEquals(listOf("LeeSin", "Zyra", "Sona", "Brand"), jgSorted.map { it.id })

        val allSorted = ChampionTierSorter.filterAndSort(all, jungleOnly = false, searchQuery = "", snapshot = snap)
        assertEquals(listOf("LeeSin", "Gangplank", "Zyra", "Brand", "Sona"), allSorted.map { it.id })

        val searchRes = ChampionTierSorter.filterAndSort(all, jungleOnly = true, searchQuery = "ㄹㅅ", snapshot = snap)
        assertEquals(listOf("LeeSin"), searchRes.map { it.id })

        assertEquals("2T", ChampionTierSorter.displayEntryFor(37, jungleOnly = true, searchQuery = "", snapshot = snap)?.badgeLabel)
        assertNull(ChampionTierSorter.displayEntryFor(37, jungleOnly = false, searchQuery = "", snapshot = snap))
    }

    @Test
    fun snapshotIsStaleFor_respectsTtlTierAndVersion() {
        val ttl = ChampionTierSnapshot.DEFAULT_CACHE_TTL_MS
        val fresh = ChampionTierSnapshot(
            fetchedAtMs = 1_000_000L,
            jungleByKey = mapOf(64 to ChampionTierEntry(64, 1, true, 57.7, 1)),
            appliedTierId = 2,
            appliedVersionId = 161
        )

        assertFalse(fresh.isStaleFor(nowMs = 1_000_000L + 10_000L, requestedTierId = 2, requestedVersionId = 0))
        assertFalse(fresh.isStaleFor(nowMs = 1_000_000L + 10_000L, requestedTierId = 2, requestedVersionId = 161))
        assertTrue(fresh.isStaleFor(nowMs = 1_000_000L + ttl, requestedTierId = 2, requestedVersionId = 0))
        assertTrue(fresh.isStaleFor(nowMs = 1_000_000L + 10_000L, requestedTierId = 13, requestedVersionId = 0))
        assertTrue(fresh.isStaleFor(nowMs = 1_000_000L + 10_000L, requestedTierId = 2, requestedVersionId = 160))
    }
}
