package com.duorank.gankflashtimer.domain

import kotlin.math.max
import kotlin.math.min

enum class VoiceAction(val labelKo: String) {
    FLASH_DOWN("점멸 시작"),
    FLASH_UP("점멸 취소"),
    LUCIDITY_ON("쿨감신 ON")
}

data class ParsedVoiceCommand(
    val role: EnemyRole,
    val action: VoiceAction,
    val matchedLabel: String
)

object VoiceCommandParser {

    private val FLASH_UP_TRIGGERS = listOf(
        "온플", "플있", "플 있", "플살", "플 살", "플복귀", "플 복귀", "플취소", "플 취소", "점멸있", "점멸 있"
    )

    private val LUCIDITY_TRIGGERS = listOf(
        "쿨감신", "쿨감 신", "아이오니아", "쿨신"
    )

    private val FLASH_DOWN_TRIGGERS = listOf(
        "노플래시", "노플레시", "노플", "노풀", "노 풀", "높을", "높음", "노블", "너플", "로플", "로 풀", "로 플", "로풀",
        "호풀", "호 풀", "호플", "호 플", "오플", "오풀",
        "노폴", "노프", "노품", "오픈", "노플래", "노플레",
        "플래시없", "플래시 없", "플래쉬없", "플래쉬 없",
        "플없", "플 없", "플빠", "플 빠", "플뺌", "플 뺌", "플뺐", "플 뺐", "플씀", "플 씀", "플썼", "플 썼",
        "플나감", "플 나감", "점멸빠", "점멸 빠", "점멸씀", "점멸 씀", "점멸썼", "점멸 썼",
        "점멸없", "점멸 없", "점멸", "플래시", "플래쉬", "플러시"
    )

    private val ROLE_KEYWORDS: List<Pair<EnemyRole, List<String>>> = listOf(
        EnemyRole.TOP to listOf("탑라이너", "탑솔", "탑"),
        EnemyRole.JG to listOf("정글러", "정글", "정굴", "정그"),
        EnemyRole.MID to listOf("미드라이너", "미드"),
        EnemyRole.BOT to listOf("원딜러", "원딜", "바텀", "봇", "에이디", "애디", "원디"),
        EnemyRole.SUP to listOf("서포터", "서포트", "서폿", "서포", "서퍼", "서팟")
    )

    private val CHAMPION_NICKNAMES: Map<String, List<String>> = mapOf(
        "Zaahen" to listOf("자헨", "자연", "자핸", "자현", "자행"),
        "LeeSin" to listOf("리신", "이신"),
        "Mordekaiser" to listOf("모데", "모데카이저", "모데카"),
        "JarvanIV" to listOf("자르반"),
        "XinZhao" to listOf("짜오", "신짜오"),
        "MasterYi" to listOf("마이", "마스터이"),
        "DrMundo" to listOf("문도"),
        "Volibear" to listOf("볼베", "볼리베어"),
        "TwistedFate" to listOf("트페"),
        "MissFortune" to listOf("미포"),
        "Blitzcrank" to listOf("블츠", "블리츠"),
        "Caitlyn" to listOf("케틀", "케이틀린"),
        "Ezreal" to listOf("이즈", "이즈리얼", "이주", "이지", "이준호", "이준"),
        "Thresh" to listOf("쓰레시", "쓰레쉬", "스레쉬", "스레시"),
        "Nautilus" to listOf("노틸", "노틸러스"),
        "Vladimir" to listOf("블라디"),
        "Fiddlesticks" to listOf("피들"),
        "Graves" to listOf("그브", "그레이브즈"),
        "Khazix" to listOf("카직", "카직스"),
        "Hecarim" to listOf("헤카", "헤카림"),
        "AurelionSol" to listOf("아우솔"),
        "Kassadin" to listOf("카사", "카사딘"),
        "Jinx" to listOf("징크스", "징크"),
        "Kaisa" to listOf("카이사", "카사"),
        "Yunara" to listOf("유나라"),
        "Locke" to listOf("로크", "로케"),
        "Lux" to listOf("럭스"),
        "Ahri" to listOf("아리"),
        "Karthus" to listOf("카서스")
    )

    private val CHOSEONG = charArrayOf(
        'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ',
        'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )
    private val JUNGSEONG = charArrayOf(
        'ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅗ', 'ㅘ',
        'ㅙ', 'ㅚ', 'ㅛ', 'ㅜ', 'ㅝ', 'ㅞ', 'ㅟ', 'ㅠ', 'ㅡ', 'ㅢ', 'ㅣ'
    )
    private val JONGSEONG = charArrayOf(
        '\u0000', 'ㄱ', 'ㄲ', 'ㄳ', 'ㄴ', 'ㄵ', 'ㄶ', 'ㄷ', 'ㄹ', 'ㄺ',
        'ㄻ', 'ㄼ', 'ㄽ', 'ㄾ', 'ㄿ', 'ㅀ', 'ㅁ', 'ㅂ', 'ㅄ', 'ㅅ',
        'ㅆ', 'ㅇ', 'ㅈ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )

    fun parse(hypotheses: List<String>, enemies: List<EnemySlot>): List<ParsedVoiceCommand> {
        for (raw in hypotheses) {
            val parsed = parseSingle(raw, enemies)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    internal fun parseSingle(rawText: String, enemies: List<EnemySlot>): List<ParsedVoiceCommand> {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return emptyList()

        val norm = normalizeKo(cleaned)
        val (action, triggerNorm) = detectAction(cleaned, norm) ?: return emptyList()

        // Extract prefix using normalized text as well so run-together STT like "이준호풀" / "정글로풀" works cleanly
        val normPrefix = norm.substringBefore(triggerNorm, missingDelimiterValue = norm)
            .removePrefix("상대")
            .removePrefix("적")
            .trim()
        val searchAreaNorm = normPrefix.ifEmpty { norm }

        val matchedRoles = linkedSetOf<EnemyRole>()

        // 1. Role keywords (supports multi-target like "상대 미드 정글 노플" or "원딜 서폿 노플")
        for ((role, aliases) in ROLE_KEYWORDS) {
            if (aliases.any { alias -> searchAreaNorm.contains(alias) }) {
                matchedRoles.add(role)
            }
        }

        // 2. Direct & nickname matches against the 5 active enemy champions
        for (slot in enemies) {
            val champ = slot.champion ?: continue
            val champNorm = normalizeKo(champ.nameKo)
            if (champNorm.length >= 2 && searchAreaNorm.contains(champNorm)) {
                matchedRoles.add(slot.role)
                continue
            }
            val nicks = CHAMPION_NICKNAMES[champ.id].orEmpty()
            if (nicks.any { nick -> searchAreaNorm.contains(nick) }) {
                matchedRoles.add(slot.role)
            }
        }

        // 3. Fuzzy Jamo match on tokens if nothing matched directly yet (handles STT phonetic variants like "자연 노플" -> 자헨)
        if (matchedRoles.isEmpty()) {
            val rawPrefix = cleaned.replace(Regex("^(상대|적)\\s*"), "").trim()
            val tokens = rawPrefix.split(Regex("\\s+")).filter { it.isNotBlank() }
            for (token in tokens) {
                val tokNorm = normalizeKo(token)
                if (tokNorm == triggerNorm) continue
                val bestRole = findFuzzyEnemyChampion(tokNorm, enemies)
                if (bestRole != null) {
                    matchedRoles.add(bestRole)
                }
            }
            if (matchedRoles.isEmpty() && searchAreaNorm.length >= 2) {
                findFuzzyEnemyChampion(searchAreaNorm, enemies)?.let { matchedRoles.add(it) }
            }
        }

        if (matchedRoles.isEmpty()) return emptyList()

        return matchedRoles.map { role ->
            ParsedVoiceCommand(
                role = role,
                action = action,
                matchedLabel = cleaned
            )
        }
    }

    private fun detectAction(raw: String, norm: String): Pair<VoiceAction, String>? {
        for (trig in FLASH_UP_TRIGGERS) {
            val tn = normalizeKo(trig)
            if (raw.contains(trig) || norm.contains(tn)) {
                return VoiceAction.FLASH_UP to tn
            }
        }
        for (trig in LUCIDITY_TRIGGERS) {
            val tn = normalizeKo(trig)
            if (raw.contains(trig) || norm.contains(tn)) {
                return VoiceAction.LUCIDITY_ON to tn
            }
        }
        for (trig in FLASH_DOWN_TRIGGERS) {
            val tn = normalizeKo(trig)
            if (raw.contains(trig) || norm.contains(tn)) {
                return VoiceAction.FLASH_DOWN to tn
            }
        }
        return null
    }

    private fun findFuzzyEnemyChampion(normTok: String, enemies: List<EnemySlot>): EnemyRole? {
        if (normTok.length < 2) return null
        val tokJamo = decomposeToJamo(normTok)

        var bestRole: EnemyRole? = null
        var bestScore = 0.0
        var secondScore = 0.0

        for (slot in enemies) {
            val champ = slot.champion ?: continue
            val candidates = buildList {
                add(normalizeKo(champ.nameKo))
                addAll(CHAMPION_NICKNAMES[champ.id].orEmpty())
            }
            val champBest = candidates.maxOfOrNull { cand ->
                val candJamo = decomposeToJamo(cand)
                val dist = levenshtein(tokJamo, candJamo)
                val maxLen = max(tokJamo.length, candJamo.length).coerceAtLeast(1)
                1.0 - (dist.toDouble() / maxLen.toDouble())
            } ?: 0.0

            if (champBest > bestScore) {
                secondScore = bestScore
                bestScore = champBest
                bestRole = slot.role
            } else if (champBest > secondScore) {
                secondScore = champBest
            }
        }

        return if (bestScore >= 0.65 && (bestScore - secondScore) >= 0.10) bestRole else null
    }

    private fun normalizeKo(text: String): String {
        return text.lowercase()
            .replace(" ", "")
            .replace("'", "")
            .replace(".", "")
            .replace(",", "")
            .replace("-", "")
    }

    private fun decomposeToJamo(text: String): String {
        val sb = StringBuilder(text.length * 3)
        for (ch in text) {
            if (ch in '\uAC00'..'\uD7A3') {
                val base = ch.code - 0xAC00
                val cho = base / (21 * 28)
                val jung = (base % (21 * 28)) / 28
                val jong = base % 28
                sb.append(CHOSEONG[cho])
                sb.append(JUNGSEONG[jung])
                if (jong > 0) sb.append(JONGSEONG[jong])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            System.arraycopy(cur, 0, prev, 0, cur.size)
        }
        return prev[b.length]
    }
}
