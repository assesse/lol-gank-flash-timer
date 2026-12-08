package com.duorank.gankflashtimer.domain

data class RoleCandidate(
    val champion: Champion?,
    val spell1Id: Long,
    val spell2Id: Long,
    val perkIds: List<Long> = emptyList(),
    val perkStyle: Long = 0L,
    val perkSubStyle: Long = 0L
)

/**
 * Exact 5! permutation role solver for Riot Spectator-V5 participants.
 * Combines 2026 Season 16 champion lane priors, Summoner Spell weights (Smite/TP/Barrier/Heal/Exhaust),
 * and Keystone/Secondary rune signals (Guardian/Glacial/Aftershock/Grasp/Aery/Lethal Tempo).
 */
object RoleClassifier {
    private const val SPELL_CLEANSE = 1L
    private const val SPELL_EXHAUST = 3L
    private const val SPELL_HEAL = 7L
    private const val SPELL_GHOST = 6L
    private const val SPELL_SMITE = 11L
    private const val SPELL_TELEPORT = 12L
    private const val SPELL_IGNITE = 14L
    private const val SPELL_BARRIER = 21L

    private const val PERK_LETHAL_TEMPO = 8008L
    private const val PERK_PTA = 8005L
    private const val PERK_FLEET = 8021L
    private const val PERK_AERY = 8214L
    private const val PERK_GRASP = 8437L
    private const val PERK_AFTERSHOCK = 8439L
    private const val PERK_GUARDIAN = 8465L
    private const val PERK_GLACIAL = 8351L

    private class RoleWeights(
        val top: Int = 0,
        val jg: Int = 0,
        val mid: Int = 0,
        val bot: Int = 0,
        val sup: Int = 0
    ) {
        fun forRole(role: EnemyRole): Int = when (role) {
            EnemyRole.TOP -> top
            EnemyRole.JG -> jg
            EnemyRole.MID -> mid
            EnemyRole.BOT -> bot
            EnemyRole.SUP -> sup
        }
    }

    private fun w(top: Int = 0, jg: Int = 0, mid: Int = 0, bot: Int = 0, sup: Int = 0) =
        RoleWeights(top, jg, mid, bot, sup)

    // Explicit 2026 Season 16 role priors across all LoL champions (0..100 scale)
    private val championPriors: Map<String, RoleWeights> = buildMap {
        // === TOP PRIORS (with flex weights) ===
        listOf(
            "Aatrox" to w(top = 98, mid = 35, jg = 25),
            "Ambessa" to w(top = 96, mid = 45, jg = 55),
            "Camille" to w(top = 96, sup = 30, jg = 25),
            "Chogath" to w(top = 92, mid = 45, jg = 25),
            "Darius" to w(top = 98, jg = 45),
            "DrMundo" to w(top = 95, jg = 55),
            "Fiora" to w(top = 100),
            "Gangplank" to w(top = 96, mid = 40),
            "Garen" to w(top = 98, mid = 35),
            "Gnar" to w(top = 100),
            "Gwen" to w(top = 95, jg = 55),
            "Heimerdinger" to w(top = 75, mid = 70, sup = 60, bot = 35),
            "Illaoi" to w(top = 100),
            "Irelia" to w(top = 90, mid = 75),
            "Jax" to w(top = 95, jg = 55),
            "Jayce" to w(top = 90, mid = 70, jg = 20),
            "Kayle" to w(top = 92, mid = 55),
            "Kennen" to w(top = 92, mid = 55, sup = 20),
            "Kled" to w(top = 96, mid = 35),
            "KSante" to w(top = 98, mid = 30),
            "Malphite" to w(top = 94, mid = 45, sup = 35),
            "Mordekaiser" to w(top = 96, jg = 50, mid = 25),
            "Nasus" to w(top = 96, mid = 30, jg = 25),
            "Olaf" to w(top = 92, jg = 65),
            "Ornn" to w(top = 98, sup = 25),
            "Quinn" to w(top = 92, mid = 35, bot = 25),
            "Renekton" to w(top = 96, mid = 45),
            "Riven" to w(top = 98, mid = 30),
            "Rumble" to w(top = 92, mid = 55, jg = 50),
            "Sett" to w(top = 94, sup = 40, mid = 35, jg = 25),
            "Shen" to w(top = 92, sup = 65, jg = 25),
            "Singed" to w(top = 96, mid = 35),
            "Sion" to w(top = 96, jg = 35, sup = 25),
            "Teemo" to w(top = 92, sup = 45, jg = 30, mid = 25),
            "Tryndamere" to w(top = 96, mid = 45),
            "Urgot" to w(top = 98),
            "Vayne" to w(bot = 92, top = 72),
            "Vladimir" to w(mid = 85, top = 85),
            "Yorick" to w(top = 96, jg = 45),
            "Zaahen" to w(top = 95, jg = 72, mid = 30)
        ).forEach { (k, v) -> put(k, v) }

        // === JUNGLE PRIORS ===
        listOf(
            "Amumu" to w(jg = 92, sup = 65, top = 25),
            "Belveth" to w(jg = 98, top = 25),
            "Briar" to w(jg = 96, top = 40),
            "Diana" to w(jg = 88, mid = 85),
            "Ekko" to w(jg = 86, mid = 86),
            "Elise" to w(jg = 94, sup = 55, mid = 25),
            "Evelynn" to w(jg = 100),
            "Fiddlesticks" to w(jg = 96, sup = 50),
            "Gragas" to w(top = 80, jg = 85, mid = 70, sup = 45),
            "Graves" to w(jg = 96, top = 35, mid = 25),
            "Hecarim" to w(jg = 100),
            "Ivern" to w(jg = 98, sup = 30),
            "JarvanIV" to w(jg = 96, sup = 35, top = 30),
            "Karthus" to w(jg = 92, bot = 55, mid = 45),
            "Kayn" to w(jg = 98, top = 25),
            "Khazix" to w(jg = 100),
            "Kindred" to w(jg = 98, bot = 25),
            "LeeSin" to w(jg = 96, top = 30, mid = 25),
            "Lillia" to w(jg = 96, top = 45),
            "Maokai" to w(sup = 82, jg = 84, top = 65),
            "MasterYi" to w(jg = 98, top = 20),
            "MonkeyKing" to w(jg = 88, top = 82),
            "Naafiri" to w(mid = 88, jg = 82, top = 35),
            "Nidalee" to w(jg = 96, mid = 30, sup = 25),
            "Nocturne" to w(jg = 94, mid = 40, top = 35),
            "Nunu" to w(jg = 96, mid = 35),
            "Poppy" to w(top = 82, jg = 85, sup = 78),
            "Rammus" to w(jg = 96, top = 30),
            "RekSai" to w(jg = 96, top = 45),
            "Rengar" to w(jg = 92, top = 65),
            "Sejuani" to w(jg = 92, top = 60),
            "Shaco" to w(jg = 92, sup = 65, top = 25),
            "Shyvana" to w(jg = 96, top = 30),
            "Skarner" to w(jg = 92, top = 65),
            "Taliyah" to w(mid = 88, jg = 88),
            "Talon" to w(mid = 88, jg = 86),
            "Trundle" to w(top = 86, jg = 86),
            "Udyr" to w(jg = 92, top = 65),
            "Vi" to w(jg = 98, mid = 25),
            "Viego" to w(jg = 96, mid = 35, top = 30),
            "Volibear" to w(top = 88, jg = 86),
            "Warwick" to w(top = 85, jg = 90),
            "XinZhao" to w(jg = 96, top = 30),
            "Zac" to w(jg = 92, top = 70, sup = 45)
        ).forEach { (k, v) -> put(k, v) }

        // === MID PRIORS ===
        listOf(
            "Ahri" to w(mid = 98, sup = 20),
            "Akali" to w(mid = 92, top = 75),
            "Akshan" to w(mid = 92, top = 55),
            "Anivia" to w(mid = 96, sup = 30),
            "Annie" to w(mid = 92, sup = 55),
            "AurelionSol" to w(mid = 98),
            "Aurora" to w(mid = 92, top = 78),
            "Azir" to w(mid = 98),
            "Cassiopeia" to w(mid = 94, top = 55, bot = 35),
            "Corki" to w(bot = 78, mid = 88),
            "Fizz" to w(mid = 96, jg = 25),
            "Galio" to w(mid = 92, sup = 65, top = 35),
            "Hwei" to w(mid = 94, sup = 65, bot = 45),
            "Kassadin" to w(mid = 100),
            "Katarina" to w(mid = 98),
            "Leblanc" to w(mid = 94, sup = 45),
            "Lissandra" to w(mid = 96, sup = 35),
            "Locke" to w(mid = 92, jg = 76, top = 40),
            "Lux" to w(sup = 84, mid = 88),
            "Malzahar" to w(mid = 98),
            "Mel" to w(mid = 92, sup = 76, bot = 45),
            "Neeko" to w(mid = 85, sup = 82, top = 35),
            "Orianna" to w(mid = 98),
            "Qiyana" to w(mid = 92, jg = 72),
            "Ryze" to w(mid = 94, top = 60),
            "Sylas" to w(mid = 90, top = 65, jg = 65, sup = 40),
            "Syndra" to w(mid = 96, bot = 30),
            "TwistedFate" to w(mid = 92, top = 45, bot = 35),
            "Veigar" to w(mid = 90, bot = 55, sup = 45),
            "Vex" to w(mid = 96),
            "Viktor" to w(mid = 96, bot = 35),
            "Xerath" to w(sup = 84, mid = 84),
            "Yasuo" to w(mid = 88, top = 70, bot = 55),
            "Yone" to w(mid = 88, top = 80),
            "Zed" to w(mid = 92, jg = 74),
            "Ziggs" to w(bot = 82, mid = 82, sup = 45),
            "Zoe" to w(mid = 92, sup = 50)
        ).forEach { (k, v) -> put(k, v) }

        // === BOT (ADC) PRIORS ===
        listOf(
            "Aphelios" to w(bot = 100),
            "Ashe" to w(bot = 95, sup = 58),
            "Caitlyn" to w(bot = 98, mid = 25),
            "Draven" to w(bot = 98, top = 25),
            "Ezreal" to w(bot = 96, mid = 35),
            "Jhin" to w(bot = 98),
            "Jinx" to w(bot = 100),
            "Kaisa" to w(bot = 98, mid = 35),
            "Kalista" to w(bot = 98, top = 25),
            "KogMaw" to w(bot = 98, mid = 30),
            "Lucian" to w(bot = 94, mid = 55, top = 30),
            "MissFortune" to w(bot = 96, sup = 35),
            "Nilah" to w(bot = 98),
            "Samira" to w(bot = 98),
            "Sivir" to w(bot = 100),
            "Smolder" to w(bot = 94, mid = 65, top = 45),
            "Tristana" to w(bot = 92, mid = 72),
            "Twitch" to w(bot = 94, sup = 45, jg = 40),
            "Varus" to w(bot = 96, top = 35, mid = 35),
            "Xayah" to w(bot = 100),
            "Yunara" to w(bot = 100),
            "Zeri" to w(bot = 98, mid = 35)
        ).forEach { (k, v) -> put(k, v) }

        // === SUPPORT PRIORS ===
        listOf(
            "Alistar" to w(sup = 98, top = 20),
            "Bard" to w(sup = 98),
            "Blitzcrank" to w(sup = 98),
            "Brand" to w(sup = 84, jg = 72, mid = 72, bot = 45),
            "Braum" to w(sup = 98),
            "Janna" to w(sup = 98, top = 20),
            "Karma" to w(sup = 90, mid = 68, top = 55),
            "Leona" to w(sup = 98),
            "Lulu" to w(sup = 96, mid = 30, top = 25),
            "Milio" to w(sup = 100),
            "Morgana" to w(sup = 88, jg = 72, mid = 65),
            "Nami" to w(sup = 100),
            "Nautilus" to w(sup = 96, top = 30, jg = 25),
            "Pantheon" to w(sup = 78, top = 80, mid = 76, jg = 68),
            "Pyke" to w(sup = 96, mid = 35),
            "Rakan" to w(sup = 98),
            "Rell" to w(sup = 98, jg = 30),
            "Renata" to w(sup = 100),
            "Senna" to w(sup = 92, bot = 65),
            "Seraphine" to w(sup = 88, bot = 75, mid = 65),
            "Sona" to w(sup = 100),
            "Soraka" to w(sup = 98),
            "Swain" to w(sup = 82, mid = 78, bot = 68, top = 55),
            "TahmKench" to w(sup = 86, top = 82),
            "Taric" to w(sup = 96, top = 25, jg = 25),
            "Thresh" to w(sup = 98),
            "Velkoz" to w(sup = 86, mid = 80),
            "Yuumi" to w(sup = 100),
            "Zilean" to w(sup = 92, mid = 60),
            "Zyra" to w(sup = 86, jg = 78, mid = 60)
        ).forEach { (k, v) -> put(k, v) }
    }

    /**
     * Returns a list of indices into [candidates] ordered as [TOP, JG, MID, BOT, SUP].
     * Uses exact 5! (120 permutations) optimization when 5 candidates are present.
     */
    fun assignRoles(candidates: List<RoleCandidate>): List<Int> {
        if (candidates.size <= 1) return candidates.indices.toList()
        val roles = EnemyRole.entries
        val scoreMatrix = Array(candidates.size) { i ->
            IntArray(roles.size) { r -> scoreCandidateForRole(candidates[i], roles[r]) }
        }

        if (candidates.size == 5) {
            var bestScore = Int.MIN_VALUE
            var bestAssign = intArrayOf(0, 1, 2, 3, 4)
            val used = BooleanArray(5)
            val cur = IntArray(5)

            fun dfs(roleIdx: Int, accScore: Int) {
                if (roleIdx == 5) {
                    if (accScore > bestScore) {
                        bestScore = accScore
                        bestAssign = cur.copyOf()
                    }
                    return
                }
                for (candIdx in 0 until 5) {
                    if (!used[candIdx]) {
                        used[candIdx] = true
                        cur[roleIdx] = candIdx
                        dfs(roleIdx + 1, accScore + scoreMatrix[candIdx][roleIdx])
                        used[candIdx] = false
                    }
                }
            }
            dfs(0, 0)
            return bestAssign.toList()
        }

        // Greedy fallback for non-5 custom modes
        val remaining = candidates.indices.toMutableSet()
        val out = mutableListOf<Int>()
        for (r in roles.indices) {
            val best = remaining.maxByOrNull { scoreMatrix[it][r] } ?: break
            out.add(best)
            remaining.remove(best)
        }
        return out
    }

    internal fun scoreCandidateForRole(candidate: RoleCandidate, role: EnemyRole): Int {
        var score = championPriorScore(candidate.champion, role)

        val spells = setOf(candidate.spell1Id, candidate.spell2Id)
        val hasSmite = SPELL_SMITE in spells

        if (hasSmite) {
            score += if (role == EnemyRole.JG) 1000 else -500
        } else if (role == EnemyRole.JG) {
            score -= 400
        }

        if (SPELL_TELEPORT in spells) {
            score += when (role) {
                EnemyRole.TOP -> 45
                EnemyRole.MID -> 35
                EnemyRole.BOT -> -18
                EnemyRole.SUP -> -90
                EnemyRole.JG -> -100
            }
        }
        if (SPELL_BARRIER in spells) {
            score += when (role) {
                EnemyRole.BOT -> 52
                EnemyRole.MID -> 14
                EnemyRole.SUP -> -25
                EnemyRole.TOP -> -30
                EnemyRole.JG -> -40
            }
        }
        if (SPELL_HEAL in spells) {
            score += when (role) {
                EnemyRole.BOT -> 38
                EnemyRole.SUP -> 28
                EnemyRole.TOP -> -35
                EnemyRole.MID -> -20
                EnemyRole.JG -> -40
            }
        }
        if (SPELL_EXHAUST in spells) {
            score += when (role) {
                EnemyRole.SUP -> 48
                EnemyRole.BOT -> 14
                EnemyRole.MID -> -10
                EnemyRole.TOP -> -25
                EnemyRole.JG -> -40
            }
        }
        if (SPELL_CLEANSE in spells) {
            score += when (role) {
                EnemyRole.BOT -> 32
                EnemyRole.MID -> 22
                EnemyRole.SUP -> -20
                EnemyRole.TOP -> -15
                EnemyRole.JG -> -40
            }
        }
        if (SPELL_IGNITE in spells) {
            score += when (role) {
                EnemyRole.SUP -> 30
                EnemyRole.MID -> 22
                EnemyRole.TOP -> 14
                EnemyRole.BOT -> -35
                EnemyRole.JG -> -15
            }
        }
        if (SPELL_GHOST in spells) {
            score += when (role) {
                EnemyRole.TOP -> 24
                EnemyRole.MID -> 10
                EnemyRole.BOT -> 8
                EnemyRole.SUP -> -20
                EnemyRole.JG -> 5
            }
        }

        // Rune Keystone signals
        val perks = candidate.perkIds.toSet()
        if (PERK_GUARDIAN in perks) {
            score += if (role == EnemyRole.SUP) 75 else -30
        }
        if (PERK_GLACIAL in perks) {
            score += if (role == EnemyRole.SUP) 55 else -10
        }
        if (PERK_AFTERSHOCK in perks) {
            score += when (role) {
                EnemyRole.SUP -> 35
                EnemyRole.JG -> 15
                EnemyRole.TOP -> 10
                EnemyRole.BOT -> -50
                EnemyRole.MID -> -15
            }
        }
        if (PERK_GRASP in perks) {
            score += when (role) {
                EnemyRole.TOP -> 35
                EnemyRole.SUP -> 10
                EnemyRole.BOT -> -55
                EnemyRole.JG -> -15
                EnemyRole.MID -> 0
            }
        }
        if (PERK_AERY in perks) {
            score += when (role) {
                EnemyRole.SUP -> 28
                EnemyRole.MID -> 18
                EnemyRole.TOP -> 8
                EnemyRole.BOT -> -15
                EnemyRole.JG -> -20
            }
        }
        val isMarksman = candidate.champion?.tags?.contains("Marksman") == true
        if (isMarksman && (PERK_LETHAL_TEMPO in perks || PERK_PTA in perks || PERK_FLEET in perks)) {
            if (role == EnemyRole.BOT) score += 20
        }

        return score
    }

    private fun championPriorScore(champion: Champion?, role: EnemyRole): Int {
        if (champion == null) return 0
        championPriors[champion.id]?.let { return it.forRole(role) }

        val primary = champion.tags.firstOrNull()
        val secondary = champion.tags.getOrNull(1)
        return when (primary) {
            "Marksman" -> if (role == EnemyRole.BOT) 90 else if (role == EnemyRole.MID) 30 else 10
            "Support" -> if (role == EnemyRole.SUP) 90 else if (role == EnemyRole.MID) 35 else 10
            "Mage" -> when (role) {
                EnemyRole.MID -> 82
                EnemyRole.SUP -> if (secondary == "Support") 78 else 48
                EnemyRole.BOT -> 25
                EnemyRole.TOP -> 25
                EnemyRole.JG -> 20
            }
            "Assassin" -> when (role) {
                EnemyRole.MID -> 80
                EnemyRole.JG -> 60
                EnemyRole.TOP -> 35
                EnemyRole.SUP -> 15
                EnemyRole.BOT -> 5
            }
            "Fighter" -> when (role) {
                EnemyRole.TOP -> 82
                EnemyRole.JG -> 55
                EnemyRole.MID -> 35
                EnemyRole.SUP -> 15
                EnemyRole.BOT -> 5
            }
            "Tank" -> when (role) {
                EnemyRole.TOP -> 75
                EnemyRole.SUP -> if (secondary == "Support") 82 else 55
                EnemyRole.JG -> 55
                EnemyRole.MID -> 15
                EnemyRole.BOT -> 5
            }
            else -> 20
        }
    }
}
