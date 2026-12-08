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
        // === 2렙 / 극초반 변칙 갱킹 (다이아 티어 · 1강타 풀캠 기준) ===
        cheese("Shaco", true, 92..116, 124..148, 172),
        cheese("Twitch", true, 92..118, 126..150, 181),
        cheese("Camille", true, 96..120, 128..152, 181),
        cheese("JarvanIV", true, 96..119, 126..151, 172),
        cheese("XinZhao", true, 97..119, 126..151, 171),
        cheese("Sylas", true, 99..121, 128..154, 177),
        cheese("Pantheon", true, 99..121, 128..152, 175),
        cheese("Nunu", true, 97..121, 126..152, 173),
        cheese("Blitzcrank", false, 99..123, 132..156, 185),
        cheese("Pyke", false, 97..121, 130..154, 183),

        // === 3캠 초반 갱킹 / 육식 (바위게용 2강타 세이브 기준 풀캠) ===
        early3("LeeSin", true, 125..150, 168),
        early3("Elise", true, 124..148, 172),
        early3("Nidalee", true, 122..146, 164),
        early3("RekSai", true, 125..149, 170),
        early3("Vi", true, 128..152, 171),
        early3("Kindred", true, 126..150, 170),
        early3("Warwick", true, 126..150, 173),
        early3("Rammus", true, 128..152, 174),
        early3("Gragas", true, 128..152, 172),
        early3("Poppy", true, 128..152, 173),
        early3("Briar", true, 126..150, 170),
        early3("Taliyah", true, 128..152, 169),
        early3("Trundle", true, 128..150, 172),
        early3("Maokai", true, 130..154, 174),
        early3("Sejuani", true, 130..154, 174),
        early3("Zac", true, 132..155, 173),
        early3("Rengar", true, 128..152, 169),
        early3("Khazix", true, 128..152, 169),
        early3("Talon", true, 126..150, 166),
        early3("Naafiri", true, 128..152, 168),
        early3("Locke", true, 126..150, 168),
        early3("MonkeyKing", true, 128..152, 171),
        early3("Jax", true, 130..154, 172),

        // === 초고속 풀캠 (0:55 젠, 다이아 1강타 기준 2:32 ~ 2:45 완료) ===
        hyper("Karthus", true, 154),
        hyper("Zyra", true, 155),
        hyper("Brand", true, 157),
        hyper("Zed", true, 156),
        hyper("Udyr", true, 159),
        hyper("Ivern", true, 152),
        hyper("Fiddlesticks", true, 160),
        hyper("Lillia", true, 161),
        hyper("Shyvana", true, 161),
        hyper("Darius", true, 162),
        hyper("DrMundo", true, 163),
        hyper("Morgana", true, 162),
        hyper("Nocturne", true, 164),
        hyper("Diana", true, 164),
        hyper("Hecarim", true, 163),
        hyper("Belveth", true, 164),
        hyper("MasterYi", true, 165),

        // === 정석 풀캠 + 비주류/신규 정글 픽 (다이아 1강타 2:44 ~ 2:55 기준) ===
        standard("Zaahen", true, 172, lv3 = 132..152),
        standard("Mordekaiser", true, 169, lv3 = null),
        standard("Viego", true, 167, lv3 = 130..152),
        standard("Graves", true, 167, lv3 = 130..150),
        standard("Kayn", true, 164, lv3 = 128..150),
        standard("Evelynn", true, 166, lv3 = null),
        standard("Ekko", true, 168, lv3 = 130..152),
        standard("Volibear", true, 166, lv3 = 128..150),
        standard("Amumu", true, 169, lv3 = 130..152),
        standard("Skarner", true, 170, lv3 = 130..152),
        standard("Gwen", true, 166, lv3 = null),
        standard("Rumble", true, 167, lv3 = 132..152),
        standard("Ambessa", true, 171, lv3 = 132..152),
        standard("Sett", true, 172, lv3 = 132..154),
        standard("Garen", true, 171, lv3 = null),
        standard("Sion", true, 172, lv3 = null),
        standard("Yorick", true, 170, lv3 = null),
        standard("Nasus", true, 174, lv3 = null),
        standard("Chogath", true, 172, lv3 = null),
        standard("Malphite", true, 174, lv3 = null),
        standard("Nautilus", true, 175, lv3 = 134..156),
        standard("Shen", true, 175, lv3 = 130..152),

        // === 비주류 변칙 정글 ===
        offMeta("Yunara", 179, lv3 = 136..158),
        offMeta("Mel", 178, lv3 = 135..156),
        offMeta("Teemo", 178, lv3 = 132..154),
        offMeta("Taric", 177, lv3 = 134..156),
        offMeta("Yone", 174, lv3 = 134..155),
        offMeta("Yasuo", 175, lv3 = 134..155),
        offMeta("Ezreal", 177, lv3 = 128..150),
        offMeta("Kaisa", 176, lv3 = null),
        offMeta("Qiyana", 172, lv3 = 128..150),
        offMeta("Neeko", 174, lv3 = 130..152),
        offMeta("Aurora", 174, lv3 = 132..154),
        offMeta("Jayce", 174, lv3 = 130..152),
        offMeta("Aatrox", 173, lv3 = 132..154),
        offMeta("Olaf", 164, lv3 = 128..150),
        offMeta("Kled", 175, lv3 = 128..150),
        offMeta("Fizz", 177, lv3 = 132..154),
        offMeta("Alistar", 181, lv3 = 126..150),
        offMeta("Leona", 181, lv3 = 128..152),
        offMeta("Bard", 183, lv3 = 130..154),
        offMeta("TwistedFate", 179, lv3 = 130..152)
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
            "Fighter" -> 172
            "Assassin" -> 171
            "Tank" -> 175
            "Mage" -> 176
            "Marksman" -> 178
            "Support" -> 182
            else -> 176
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
