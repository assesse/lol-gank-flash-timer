package com.duorank.gankflashtimer.domain

import kotlin.math.max
import kotlin.math.min

enum class VoiceAction(val labelKo: String) {
    FLASH_DOWN("점멸 시작"),
    FLASH_UP("점멸 취소"),
    ULT_DOWN("궁극기 시작"),
    ULT_UP("궁극기 취소"),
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

    private val ULT_UP_TRIGGERS = listOf(
        "온궁", "온 궁", "궁있", "궁 있", "궁살", "궁 살", "궁복귀", "궁 복귀",
        "궁취소", "궁 취소", "궁극기있", "궁극기 있", "궁극기취소", "궁극기 취소"
    )

    private val LUCIDITY_TRIGGERS = listOf(
        "쿨감신", "쿨감 신", "아이오니아", "쿨신"
    )

    private val ULT_DOWN_TRIGGERS = listOf(
        "노궁극기", "노궁", "노 궁", "노공", "노 공", "로궁", "로 궁", "로공", "누궁", "너궁", "농궁",
        "무궁", "노구", "녹음", "노알", "노 알",
        "궁극기없", "궁극기 없", "궁극기빠", "궁극기 빠", "궁극기씀", "궁극기 씀", "궁극기썼", "궁극기 썼",
        "궁없", "궁 없", "궁빠", "궁 빠", "궁뺌", "궁 뺌", "궁뺐", "궁 뺐",
        "궁씀", "궁 씀", "궁썼", "궁 썼", "궁나감", "궁 나감"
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
        "Karthus" to listOf("카서스"),
        "Malphite" to listOf("말파", "말파이트"),
        "Nocturne" to listOf("녹턴"),
        "Amumu" to listOf("무무", "아무무"),
        "Galio" to listOf("갈리오"),
        "Shen" to listOf("쉔"),
        "Ashe" to listOf("애쉬"),
        "Leona" to listOf("레오나"),
        "Rakan" to listOf("라칸"),
        "Gragas" to listOf("그라", "그라가스"),
        "Sejuani" to listOf("세주", "세주아니"),
        "Vi" to listOf("바이"),
        "MonkeyKing" to listOf("오공"),
        "Sylas" to listOf("사일", "사일러스"),
        "Orianna" to listOf("오리", "오리아나"),
        "Lissandra" to listOf("리산", "리산드라"),
        "Zed" to listOf("제드"),
        "Yone" to listOf("요네"),
        "Yasuo" to listOf("야스오")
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

    private data class TriggerMatch(
        val start: Int,
        val end: Int,
        val action: VoiceAction
    )

    private val SORTED_TRIGGERS: List<Pair<String, VoiceAction>> by lazy {
        buildList {
            ULT_UP_TRIGGERS.forEach { add(normalizeKo(it) to VoiceAction.ULT_UP) }
            FLASH_UP_TRIGGERS.forEach { add(normalizeKo(it) to VoiceAction.FLASH_UP) }
            LUCIDITY_TRIGGERS.forEach { add(normalizeKo(it) to VoiceAction.LUCIDITY_ON) }
            ULT_DOWN_TRIGGERS.forEach { add(normalizeKo(it) to VoiceAction.ULT_DOWN) }
            FLASH_DOWN_TRIGGERS.forEach { add(normalizeKo(it) to VoiceAction.FLASH_DOWN) }
        }.distinctBy { it.first }
            .sortedWith(compareByDescending<Pair<String, VoiceAction>> { it.first.length })
    }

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
        val matches = findAllTriggers(norm)
        if (matches.isEmpty()) return emptyList()

        val results = mutableListOf<ParsedVoiceCommand>()
        var cursor = 0
        var idx = 0
        while (idx < matches.size) {
            val first = matches[idx]
            val prefixRaw = norm.substring(cursor, first.start)
            val actions = mutableListOf(first.action)
            var j = idx + 1
            while (j < matches.size) {
                val gap = norm.substring(matches[j - 1].end, matches[j].start)
                if (isActionConnector(gap)) {
                    actions.add(matches[j].action)
                    j++
                } else {
                    break
                }
            }
            cursor = matches[j - 1].end
            idx = j

            val segmentNorm = prefixRaw
                .removePrefix("상대")
                .removePrefix("적")
                .trim()
            if (segmentNorm.isEmpty()) continue

            val segmentRoles = resolveRolesForSegment(segmentNorm, cleaned, enemies)
            for (role in segmentRoles) {
                for (act in actions) {
                    results.add(
                        ParsedVoiceCommand(
                            role = role,
                            action = act,
                            matchedLabel = cleaned
                        )
                    )
                }
            }
        }

        return results.distinctBy { it.role to it.action }
    }

    private fun findAllTriggers(norm: String): List<TriggerMatch> {
        val found = mutableListOf<TriggerMatch>()
        var pos = 0
        while (pos < norm.length) {
            var matched = false
            for ((trig, action) in SORTED_TRIGGERS) {
                if (trig.isNotEmpty() && norm.startsWith(trig, startIndex = pos)) {
                    found.add(TriggerMatch(pos, pos + trig.length, action))
                    pos += trig.length
                    matched = true
                    break
                }
            }
            if (!matched) pos++
        }
        return found
    }

    private fun isActionConnector(gap: String): Boolean {
        return gap.isEmpty() || gap in setOf("랑", "이랑", "하고", "와", "과", "그리고", "에", "도", "다")
    }

    private fun resolveRolesForSegment(
        searchAreaNorm: String,
        rawFullText: String,
        enemies: List<EnemySlot>
    ): List<EnemyRole> {
        val matchedRoles = linkedSetOf<EnemyRole>()

        // 1. Role keywords (supports multi-target like "상대 미드 정글 노플" or "원딜 서폿 노궁")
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

        // 3. Fuzzy Jamo match (handles STT phonetic variants like "자연 노궁" -> Zaahen)
        if (matchedRoles.isEmpty()) {
            val rawTokens = rawFullText
                .replace(Regex("^(상대|적)\\s*"), "")
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
            for (token in rawTokens) {
                val tokNorm = normalizeKo(token)
                if (searchAreaNorm.contains(tokNorm)) {
                    findFuzzyEnemyChampion(tokNorm, enemies)?.let { matchedRoles.add(it) }
                }
            }
            if (matchedRoles.isEmpty() && searchAreaNorm.length >= 2) {
                findFuzzyEnemyChampion(searchAreaNorm, enemies)?.let { matchedRoles.add(it) }
            }
        }

        return matchedRoles.toList()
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
