package com.duorank.gankflashtimer

import com.duorank.gankflashtimer.data.LolPsTierClient
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.ChampionTierEntry
import com.duorank.gankflashtimer.domain.ChampionTierSnapshot
import com.duorank.gankflashtimer.domain.ChampionTierSorter
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LolPsTierClientTest {

    @Test
    fun parseSvelteKitDataJson_extractsPatchJungleAndBestOverall() {
        val raw = """
            {
              "type": "data",
              "nodes": [
                null,
                { "type": "data", "data": [{ "locale": 1 }, "ko"] },
                {
                  "type": "data",
                  "data": [
                    { "regionStatsStatus": 1, "tierlist": 4 },
                    [2],
                    { "latestDescription": 3, "pendingVersionId": -1 },
                    "26.24",
                    { "rows": 5 },
                    [6, 15, 24],
                    { "championId": 7, "laneId": 8, "opTier": 9, "isOp": 10, "opScore": 11, "ranking": 12, "overallRanking": 13, "extra": 14 },
                    64, 1, 1, true, "57.73", 1, 1, -1,
                    { "championId": 16, "laneId": 17, "opTier": 18, "isOp": 19, "opScore": 20, "ranking": 21, "overallRanking": 22, "extra": 23 },
                    143, 1, 1, false, "55.18", 2, 6, -1,
                    { "championId": 25, "laneId": 26, "opTier": 27, "isOp": 28, "opScore": 29, "ranking": 30, "overallRanking": 31, "extra": 32 },
                    143, 4, 3, false, "49.10", 12, 80, -1
                  ]
                }
              ]
            }
        """.trimIndent()

        val client = LolPsTierClient()
        val snap = client.parseSvelteKitDataJson(raw, fetchedAtMs = 123_456L)

        assertEquals("LOL.PS", snap.source)
        assertEquals("26.24", snap.patchVersion)
        assertEquals(123_456L, snap.fetchedAtMs)

        // Jungle map only contains laneId == 1 rows
        assertEquals(2, snap.jungleByKey.size)
        val lee = snap.jungleByKey[64]
        assertNotNull(lee)
        assertTrue(lee!!.isOp)
        assertEquals("OP", lee.badgeLabel)
        assertEquals(1, lee.tier)
        assertEquals(57.73, lee.score, 0.001)
        assertEquals(1, lee.rank)

        val zyraJg = snap.jungleByKey[143]
        assertNotNull(zyraJg)
        assertFalse(zyraJg!!.isOp)
        assertEquals("1T", zyraJg.badgeLabel)
        assertEquals(2, zyraJg.rank)

        // Overall map keeps better entry when Zyra appears in Jungle (T1 #6) and Support (T3 #80)
        val zyraOverall = snap.overallByKey[143]
        assertNotNull(zyraOverall)
        assertEquals(1, zyraOverall!!.tier)
        assertEquals(6, zyraOverall.rank)
        assertEquals(55.18, zyraOverall.score, 0.001)
    }

    @Test
    fun gsonRoundTripPreservesTierSnapshot() {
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
            )
        )

        val gson = Gson()
        val restored = gson.fromJson(gson.toJson(original), ChampionTierSnapshot::class.java)
        assertEquals(original, restored)
    }

    @Test
    fun filterAndSort_sortsJungleAndAllTabsAndSearchByTier() {
        val lee = Champion(id = "LeeSin", key = 64, nameKo = "리 신")
        val zyra = Champion(id = "Zyra", key = 143, nameKo = "자이라")
        val brand = Champion(id = "Brand", key = 63, nameKo = "브랜드")
        val gangplank = Champion(id = "Gangplank", key = 41, nameKo = "갱플랭크")
        val offMetaNewJg = Champion(id = "Sona", key = 37, nameKo = "소나") // Not in curated JG list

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

        // Jungle tab: OP (Lee) -> 1T (Zyra) -> 2T (Sona, pulled in from LOL.PS) -> unranked curated (Brand); GP excluded
        val jgSorted = ChampionTierSorter.filterAndSort(all, jungleOnly = true, searchQuery = "", snapshot = snap)
        assertEquals(listOf("LeeSin", "Zyra", "Sona", "Brand"), jgSorted.map { it.id })

        // All tab: Lee (#1 OP) -> Gangplank (#2 OP) -> Zyra (#4 1T) -> unranked alphabetical (Brand, Sona)
        val allSorted = ChampionTierSorter.filterAndSort(all, jungleOnly = false, searchQuery = "", snapshot = snap)
        assertEquals(listOf("LeeSin", "Gangplank", "Zyra", "Brand", "Sona"), allSorted.map { it.id })

        // Choseong search keeps Korean matching working
        val searchRes = ChampionTierSorter.filterAndSort(all, jungleOnly = true, searchQuery = "ㄹㅅ", snapshot = snap)
        assertEquals(listOf("LeeSin"), searchRes.map { it.id })

        // Badge lookup respects active tab
        assertEquals("2T", ChampionTierSorter.displayEntryFor(37, jungleOnly = true, searchQuery = "", snapshot = snap)?.badgeLabel)
        assertNull(ChampionTierSorter.displayEntryFor(37, jungleOnly = false, searchQuery = "", snapshot = snap))
    }

    @Test
    fun snapshotIsStale_respectsTtl() {
        val ttl = ChampionTierSnapshot.DEFAULT_CACHE_TTL_MS
        assertTrue(ChampionTierSnapshot().isStale(nowMs = 10_000L))

        val fresh = ChampionTierSnapshot(
            fetchedAtMs = 1_000_000L,
            jungleByKey = mapOf(64 to ChampionTierEntry(64, 1, true, 57.7, 1))
        )
        assertFalse(fresh.isStale(nowMs = 1_000_000L + ttl - 1L))
        assertTrue(fresh.isStale(nowMs = 1_000_000L + ttl))
    }
}
