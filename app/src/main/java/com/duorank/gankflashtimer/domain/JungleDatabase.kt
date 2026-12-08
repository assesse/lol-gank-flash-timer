package com.duorank.gankflashtimer.domain

enum class JungleArchetype(val badgeKo: String) {
    CHEESE_LV2("2렙·변칙갱"),
    EARLY_3CAMP("3캠 초반갱"),
    HYPER_FARM("초고속 풀캠"),
    STANDARD_CLEAR("정석 풀캠"),
    OFFMETA("비주류·변칙")
}

data class JungleProfile(
    val championId: String,
    val archetype: JungleArchetype,
    val isMainstreamOrKnownJg: Boolean,
    val lv2GankWindow: IntRange?,
    val lv3GankWindow: IntRange?,
    val fullClearFinishSec: Int,
    val firstFullGankWindow: IntRange,
    val secondClearBotWindow: IntRange,
    val lv6SpikeWindow: IntRange
)

/**
 * 2026 Season (Season 16) Summoner's Rift timings:
 * - Jungle camps spawn at 0:55 (55s)
 * - Scuttle Crabs spawn at 2:55 (175s)
 */
object JungleDatabase {
    const val CAMP_SPAWN_SEC = 55
    const val SCUTTLE_SPAWN_SEC = 175

    private val curated: Map<String, JungleProfile> = listOf(
        // === 2렙 / 극초반 변칙 갱킹 ===
        cheese("Shaco", true, 90..115, 122..145, 168),
        cheese("Twitch", true, 90..118, 125..148, 178),
        cheese("Camille", true, 94..118, 126..150, 178),
        cheese("JarvanIV", true, 95..118, 125..150, 169),
        cheese("XinZhao", true, 96..118, 125..150, 168),
        cheese("Sylas", true, 98..120, 126..152, 174),
        cheese("Pantheon", true, 98..120, 126..150, 172),
        cheese("Nunu", true, 96..120, 125..150, 170),
        cheese("Blitzcrank", false, 98..122, 130..155, 182),
        cheese("Pyke", false, 96..120, 128..152, 180),

        // === 3캠 초반 갱킹 / 육식 ===
        early3("LeeSin", true, 125..150, 165),
        early3("Elise", true, 124..148, 168),
        early3("Nidalee", true, 122..145, 158),
        early3("RekSai", true, 125..148, 166),
        early3("Vi", true, 128..152, 167),
        early3("Kindred", true, 126..150, 167),
        early3("Warwick", true, 126..150, 169),
        early3("Rammus", true, 128..152, 170),
        early3("Gragas", true, 128..152, 168),
        early3("Poppy", true, 128..152, 169),
        early3("Briar", true, 126..150, 167),
        early3("Taliyah", true, 128..152, 166),
        early3("Trundle", true, 128..150, 168),
        early3("Maokai", true, 130..154, 170),
        early3("Sejuani", true, 130..154, 170),
        early3("Zac", true, 132..155, 169),
        early3("Rengar", true, 128..152, 166),
        early3("Khazix", true, 128..152, 166),
        early3("Talon", true, 126..150, 163),
        early3("Naafiri", true, 128..152, 165),
        early3("Locke", true, 126..150, 165),
        early3("MonkeyKing", true, 128..152, 167),
        early3("Jax", true, 130..154, 168),

        // === 초고속 풀캠 (0:55 젠 기준 2:24 ~ 2:40 완료) ===
        hyper("Karthus", true, 146),
        hyper("Zyra", true, 148),
        hyper("Brand", true, 150),
        hyper("Zed", true, 149),
        hyper("Udyr", true, 152),
        hyper("Ivern", true, 145),
        hyper("Fiddlesticks", true, 154),
        hyper("Lillia", true, 155),
        hyper("Shyvana", true, 155),
        hyper("Darius", true, 155),
        hyper("DrMundo", true, 157),
        hyper("Morgana", true, 156),
        hyper("Nocturne", true, 158),
        hyper("Diana", true, 158),
        hyper("Hecarim", true, 157),
        hyper("Belveth", true, 158),
        hyper("MasterYi", true, 159),

        // === 정석 풀캠 + 비주류/신규 정글 픽 ===
        standard("Zaahen", true, 168, lv3 = 132..152),
        standard("Mordekaiser", true, 166, lv3 = null),
        standard("Viego", true, 164, lv3 = 130..152),
        standard("Graves", true, 164, lv3 = 130..150),
        standard("Kayn", true, 160, lv3 = 128..150),
        standard("Evelynn", true, 163, lv3 = null),
        standard("Ekko", true, 165, lv3 = 130..152),
        standard("Volibear", true, 163, lv3 = 128..150),
        standard("Amumu", true, 165, lv3 = 130..152),
        standard("Skarner", true, 166, lv3 = 130..152),
        standard("Gwen", true, 163, lv3 = null),
        standard("Rumble", true, 164, lv3 = 132..152),
        standard("Ambessa", true, 167, lv3 = 132..152),
        standard("Sett", true, 168, lv3 = 132..154),
        standard("Garen", true, 167, lv3 = null),
        standard("Sion", true, 168, lv3 = null),
        standard("Yorick", true, 166, lv3 = null),
        standard("Nasus", true, 170, lv3 = null),
        standard("Chogath", true, 168, lv3 = null),
        standard("Malphite", true, 170, lv3 = null),
        standard("Nautilus", true, 172, lv3 = 134..156),
        standard("Shen", true, 172, lv3 = 130..152),

        // === 비주류 변칙 정글 ===
        offMeta("Yunara", 176, lv3 = 136..158),
        offMeta("Mel", 175, lv3 = 135..156),
        offMeta("Teemo", 175, lv3 = 132..154),
        offMeta("Taric", 174, lv3 = 134..156),
        offMeta("Yone", 170, lv3 = 134..155),
        offMeta("Yasuo", 171, lv3 = 134..155),
        offMeta("Ezreal", 174, lv3 = 128..150),
        offMeta("Kaisa", 173, lv3 = null),
        offMeta("Qiyana", 168, lv3 = 128..150),
        offMeta("Neeko", 170, lv3 = 130..152),
        offMeta("Aurora", 171, lv3 = 132..154),
        offMeta("Jayce", 170, lv3 = 130..152),
        offMeta("Aatrox", 169, lv3 = 132..154),
        offMeta("Olaf", 161, lv3 = 128..150),
        offMeta("Kled", 172, lv3 = 128..150),
        offMeta("Fizz", 174, lv3 = 132..154),
        offMeta("Alistar", 178, lv3 = 124..148),
        offMeta("Leona", 178, lv3 = 126..150),
        offMeta("Bard", 180, lv3 = 128..152),
        offMeta("TwistedFate", 176, lv3 = 128..150)
    ).associateBy { it.championId }

    fun getProfile(champion: Champion): JungleProfile {
        curated[champion.id]?.let { return it }
        return buildFallbackProfile(champion)
    }

    fun isRecommendedJungler(champion: Champion): Boolean {
        return curated[champion.id]?.isMainstreamOrKnownJg == true
    }

    private fun buildFallbackProfile(champion: Champion): JungleProfile {
        val primary = champion.tags.firstOrNull()
        val clearSec = when (primary) {
            "Fighter" -> 169
            "Assassin" -> 168
            "Tank" -> 173
            "Mage" -> 174
            "Marksman" -> 176
            "Support" -> 180
            else -> 174
        }
        val lv3 = if (primary in listOf("Assassin", "Fighter", "Tank", "Support")) 132..155 else null
        return JungleProfile(
            championId = champion.id,
            archetype = JungleArchetype.OFFMETA,
            isMainstreamOrKnownJg = false,
            lv2GankWindow = null,
            lv3GankWindow = lv3,
            fullClearFinishSec = clearSec,
            firstFullGankWindow = (clearSec + 4)..(clearSec + 28),
            secondClearBotWindow = (clearSec + 75)..(clearSec + 108),
            lv6SpikeWindow = 325..375
        )
    }

    private fun cheese(
        id: String,
        known: Boolean,
        lv2: IntRange,
        lv3: IntRange,
        fullSec: Int
    ) = JungleProfile(
        championId = id,
        archetype = JungleArchetype.CHEESE_LV2,
        isMainstreamOrKnownJg = known,
        lv2GankWindow = lv2,
        lv3GankWindow = lv3,
        fullClearFinishSec = fullSec,
        firstFullGankWindow = (fullSec + 5)..(fullSec + 26),
        secondClearBotWindow = (fullSec + 72)..(fullSec + 105),
        lv6SpikeWindow = 320..365
    )

    private fun early3(
        id: String,
        known: Boolean,
        lv3: IntRange,
        fullSec: Int
    ) = JungleProfile(
        championId = id,
        archetype = JungleArchetype.EARLY_3CAMP,
        isMainstreamOrKnownJg = known,
        lv2GankWindow = null,
        lv3GankWindow = lv3,
        fullClearFinishSec = fullSec,
        firstFullGankWindow = (fullSec + 4)..(fullSec + 25),
        secondClearBotWindow = (fullSec + 70)..(fullSec + 102),
        lv6SpikeWindow = 315..365
    )

    private fun hyper(
        id: String,
        known: Boolean,
        fullSec: Int
    ) = JungleProfile(
        championId = id,
        archetype = JungleArchetype.HYPER_FARM,
        isMainstreamOrKnownJg = known,
        lv2GankWindow = null,
        lv3GankWindow = null,
        fullClearFinishSec = fullSec,
        firstFullGankWindow = (fullSec + 5)..(fullSec + 30),
        secondClearBotWindow = (fullSec + 68)..(fullSec + 100),
        lv6SpikeWindow = 295..345
    )

    private fun standard(
        id: String,
        known: Boolean,
        fullSec: Int,
        lv3: IntRange?
    ) = JungleProfile(
        championId = id,
        archetype = JungleArchetype.STANDARD_CLEAR,
        isMainstreamOrKnownJg = known,
        lv2GankWindow = null,
        lv3GankWindow = lv3,
        fullClearFinishSec = fullSec,
        firstFullGankWindow = (fullSec + 4)..(fullSec + 26),
        secondClearBotWindow = (fullSec + 72)..(fullSec + 104),
        lv6SpikeWindow = 315..365
    )

    private fun offMeta(
        id: String,
        fullSec: Int,
        lv3: IntRange?
    ) = JungleProfile(
        championId = id,
        archetype = JungleArchetype.OFFMETA,
        isMainstreamOrKnownJg = false,
        lv2GankWindow = null,
        lv3GankWindow = lv3,
        fullClearFinishSec = fullSec,
        firstFullGankWindow = (fullSec + 5)..(fullSec + 28),
        secondClearBotWindow = (fullSec + 74)..(fullSec + 106),
        lv6SpikeWindow = 325..375
    )
}
