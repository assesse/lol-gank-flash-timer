package com.duorank.gankflashtimer.domain

import kotlin.math.max
import kotlin.math.min

enum class VoiceAction(
    val labelKo: String,
    val isObjective: Boolean = false,
    val isClockSync: Boolean = false
) {
    FLASH_DOWN("점멸 시작"),
    FLASH_UP("점멸 취소"),
    ULT_DOWN("궁극기 시작"),
    ULT_UP("궁극기 취소"),
    LUCIDITY_ON("쿨감신 ON"),
    OBJ_DRAGON_ALLY("우리 용 획득", isObjective = true),
    OBJ_DRAGON_ENEMY("상대 용 획득", isObjective = true),
    OBJ_DRAGON_CANCEL("용 타이머 취소", isObjective = true),
    OBJ_BARON_ALLY("우리 바론 획득", isObjective = true),
    OBJ_BARON_ENEMY("상대 바론 획득", isObjective = true),
    OBJ_BARON_CANCEL("바론 타이머 취소", isObjective = true),
    CLOCK_SYNC_00("협곡 진입 0:00 동기화", isClockSync = true),
    CLOCK_SYNC_30("미니언 생성 0:30 동기화", isClockSync = true),
    CLOCK_SYNC_55("정글 캠프 0:55 동기화", isClockSync = true)
}

data class ParsedVoiceCommand(
    val role: EnemyRole,
    val action: VoiceAction,
    val matchedLabel: String,
    val objectiveCount: Int? = null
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
        "노궁극기", "노궁", "노 궁", "노공", "로궁", "노알", "노 알",
        "궁극기없", "궁극기 없", "궁극기빠", "궁극기 빠",
        "궁극기씀", "궁극기 씀", "궁극기썼", "궁극기 썼", "궁극기나감", "궁극기 나감",
        "궁없", "궁 없", "궁빠", "궁 빠", "궁뺌", "궁 뺌", "궁뺐", "궁 뺐",
        "궁씀", "궁 씀", "궁썼", "궁 썼", "궁나감", "궁 나감"
    )

    private val FLASH_DOWN_TRIGGERS = listOf(
        "노플래시", "노플레시", "노플래쉬", "노플", "노풀", "노 풀", "노 플",
        "로플", "너플",
        "플래시없", "플래시 없", "플래쉬없", "플래쉬 없",
        "플래시빠", "플래시 빠", "플래쉬빠", "플래쉬 빠",
        "플래시씀", "플래시 씀", "플래시썼", "플래시 썼",
        "플래쉬씀", "플래쉬 씀", "플래쉬썼", "플래쉬 썼",
        "플없", "플 없", "플빠", "플 빠", "플뺌", "플 뺌", "플뺐", "플 뺐",
        "플씀", "플 씀", "플썼", "플 썼", "플나감", "플 나감",
        "점멸빠", "점멸 빠", "점멸뺌", "점멸 뺌", "점멸뺐", "점멸 뺐",
        "점멸씀", "점멸 씀", "점멸썼", "점멸 썼",
        "점멸없", "점멸 없", "점멸나감", "점멸 나감"
    )

    private val SPELL_QUESTION_OR_SPECULATIVE_COMMON = listOf(
        "인가", "일까", "인지", "있나", "있냐", "없나", "없냐", "빠졌나", "빠졌냐", "썼나", "썼냐",
        "같은데", "거같", "것같", "같아", "같애", "같네", "일수도", "을수도", "수도있",
        "아마", "혹시", "모르겠", "이면", "라면", "조심", "빼자", "빼야", "안빠", "아직"
    )

    private val SPELL_DOWN_EXTRA_BLOCK_PATTERNS = listOf(
        "있어", "있음", "있지"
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
        "Yasuo" to listOf("야스오"),
        "Lucian" to listOf("루시", "루시안"),
        "Alistar" to listOf("알리"),
        "Sion" to listOf("사이온")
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

    private val CLOCK_00_TRIGGERS = listOf(
        "소환사의협곡에오신", "협곡에오신것을", "협곡에오신", "오신것을환영", "소환사의협곡",
        "welcometosummonersrift", "summonersrift",
        "게임시작", "겜시작", "시계시작", "타이머시작"
    )

    private val CLOCK_30_TRIGGERS = listOf(
        "미니언들이생성", "미니언이생성", "미니언생성되", "미니언생성됐", "미니언생성했", "미니언생성",
        "minionshavespawned"
    )

    private val CLOCK_30_EXCLUDE = listOf(
        "남았", "까지", "전", "예정"
    )

    private val CLOCK_55_TRIGGERS = listOf(
        "55초", "오십오초", "정글젠", "캠프젠", "첫캠프젠"
    )

    private fun parseClockSyncCommands(cleaned: String, norm: String): List<ParsedVoiceCommand> {
        val hasMinionExclude = CLOCK_30_EXCLUDE.any { norm.contains(it) }
        if (!hasMinionExclude && CLOCK_30_TRIGGERS.any { norm.contains(it) }) {
            return listOf(
                ParsedVoiceCommand(
                    role = EnemyRole.JG,
                    action = VoiceAction.CLOCK_SYNC_30,
                    matchedLabel = cleaned
                )
            )
        }
        if (CLOCK_00_TRIGGERS.any { norm.contains(it) }) {
            return listOf(
                ParsedVoiceCommand(
                    role = EnemyRole.JG,
                    action = VoiceAction.CLOCK_SYNC_00,
                    matchedLabel = cleaned
                )
            )
        }
        if (CLOCK_55_TRIGGERS.any { norm.contains(it) }) {
            return listOf(
                ParsedVoiceCommand(
                    role = EnemyRole.JG,
                    action = VoiceAction.CLOCK_SYNC_55,
                    matchedLabel = cleaned
                )
            )
        }
        return emptyList()
    }

    private val SPECULATIVE_OR_NONKILL_PATTERNS = listOf(
        "같은데", "거같", "것같", "같아", "같애", "같네", "같다", "같음", "같지",
        "일수도", "을수도", "수도있", "아닐까", "인가", "일까", "인지", "글쎄",
        "아마", "혹시", "추측", "예상", "모르겠", "확실",
        "먹었나", "먹었냐", "먹었니", "잡았나", "잡았냐", "잡았니",
        "뺏겼나", "뺏겼냐", "있나", "있냐", "몇용", "언제", "남았", "어디",
        "먹어야", "잡아야", "막아야", "치자", "칠까", "치네", "치는중", "치고있",
        "먹자", "먹을까", "먹으러", "먹는중", "먹고있",
        "잡자", "잡을까", "잡으러", "잡는중", "잡고있",
        "준비", "트라이", "주자", "버리", "포기", "뺏길", "스틸당할",
        "이라", "라면", "이면", "가자", "와드", "시야"
    )

    private val OBJECTIVE_KILL_VERBS = listOf(
        "먹었", "먹음", "먹네", "먹어", "잡았", "잡음", "잡네", "처치",
        "땄", "챙겼", "올렸", "뺏겼", "뺏김", "뺏었", "스틸"
    )

    internal fun isSpeculativeOrNonKillObjectiveSpeech(rawText: String): Boolean {
        if ('?' in rawText) return true
        val norm = normalizeKo(rawText)
        if (norm.contains("취소") || norm.contains("리셋") || norm.contains("초기화")) return false
        return SPECULATIVE_OR_NONKILL_PATTERNS.any { norm.contains(it) } ||
            Regex("(먹은|잡은|나간|끝난)듯").containsMatchIn(norm)
    }

    internal fun hasObjectiveKeyword(rawText: String): Boolean {
        val norm = normalizeKo(rawText)
        val hasBaron = norm.contains("바론") || norm.contains("내셔") || norm.contains("남작")
        if (hasBaron) return true
        if (norm.contains("드래곤") || norm.contains("장로") || norm.contains("영혼")) return true
        if (Regex("[1-4첫]용").containsMatchIn(norm)) return true
        if (Regex("(우리|상대|아군)(일|이|삼|사)용").containsMatchIn(norm)) return true
        if (Regex("상대용|우리용|아군용").containsMatchIn(norm)) return true
        return Regex("(^|\\s|[1-4첫])용(\\s|$|[가-힣])").containsMatchIn(rawText.trim().lowercase())
    }

    internal fun extractDragonStackCount(norm: String): Int? {
        return when {
            norm.contains("영혼") || norm.contains("4용") || Regex("(우리|상대|아군)사용(이네|이야|임|먹|잡|됐|됨)").containsMatchIn(norm) -> 4
            norm.contains("3용") || Regex("(우리|상대|아군)삼용").containsMatchIn(norm) -> 3
            norm.contains("2용") || Regex("(우리|상대|아군)이용(이네|이야|임|먹|잡|됐|됨)").containsMatchIn(norm) -> 2
            norm.contains("1용") || norm.contains("첫용") || Regex("(우리|상대|아군)일용").containsMatchIn(norm) -> 1
            else -> null
        }
    }

    private fun parseObjectiveCommands(cleaned: String, norm: String): List<ParsedVoiceCommand> {
        if (!hasObjectiveKeyword(cleaned)) return emptyList()
        if (isSpeculativeOrNonKillObjectiveSpeech(cleaned)) return emptyList()

        val hasBaron = norm.contains("바론") || norm.contains("내셔") || norm.contains("남작")
        val hasElder = norm.contains("장로")
        val hasSoul = norm.contains("영혼")
        val hasDragon = !hasBaron && (
            hasElder || hasSoul ||
                norm.contains("드래곤") ||
                Regex("[1-4첫]용").containsMatchIn(norm) ||
                Regex("상대용|우리용|아군용").containsMatchIn(norm) ||
                Regex("(우리|상대|아군)(일|이|삼|사)용").containsMatchIn(norm) ||
                Regex("(^|\\s|[1-4첫])용(\\s|$|[가-힣])").containsMatchIn(cleaned.lowercase())
            )

        val out = mutableListOf<ParsedVoiceCommand>()
        val isCancel = norm.contains("취소") || norm.contains("리셋") || norm.contains("초기화") || norm.contains("잘못")

        val isEnemyExplicit = norm.contains("상대") || norm.contains("적팀") || norm.contains("적이") ||
            norm.contains("뺏겼") || norm.contains("뺏김") || norm.contains("스틸당") ||
            Regex("(^|\\s)적\\s*(용|드래곤|장로|바론)").containsMatchIn(cleaned.lowercase())
        val isAllyExplicit = norm.contains("우리") || norm.contains("아군") || norm.contains("우리가")

        if (hasDragon) {
            if (isCancel) {
                out += ParsedVoiceCommand(
                    role = EnemyRole.JG,
                    action = VoiceAction.OBJ_DRAGON_CANCEL,
                    matchedLabel = cleaned
                )
            } else {
                val count = extractDragonStackCount(norm)
                val hasKillVerb = OBJECTIVE_KILL_VERBS.any { norm.contains(it) }
                val team: ObjectiveTeam? = when {
                    isEnemyExplicit && !isAllyExplicit -> ObjectiveTeam.ENEMY
                    isAllyExplicit && !isEnemyExplicit -> ObjectiveTeam.ALLY
                    hasElder && hasKillVerb -> ObjectiveTeam.ALLY
                    else -> null
                }
                if (team != null && (hasKillVerb || count != null || hasSoul)) {
                    out += ParsedVoiceCommand(
                        role = EnemyRole.JG,
                        action = if (team == ObjectiveTeam.ALLY) VoiceAction.OBJ_DRAGON_ALLY else VoiceAction.OBJ_DRAGON_ENEMY,
                        matchedLabel = cleaned,
                        objectiveCount = if (hasElder) null else count
                    )
                }
            }
        }

        if (hasBaron) {
            if (isCancel) {
                out += ParsedVoiceCommand(
                    role = EnemyRole.JG,
                    action = VoiceAction.OBJ_BARON_CANCEL,
                    matchedLabel = cleaned
                )
            } else {
                val hasKillVerb = OBJECTIVE_KILL_VERBS.any { norm.contains(it) }
                val hasAssertion = norm.contains("우리바론") || norm.contains("상대바론")
                if (hasKillVerb || hasAssertion) {
                    val action = if (isEnemyExplicit && !isAllyExplicit) {
                        VoiceAction.OBJ_BARON_ENEMY
                    } else {
                        VoiceAction.OBJ_BARON_ALLY
                    }
                    out += ParsedVoiceCommand(
                        role = EnemyRole.JG,
                        action = action,
                        matchedLabel = cleaned
                    )
                }
            }
        }

        return out
    }

    internal fun isSpeculativeOrQuestionSpellSpeech(
        rawText: String,
        includeUpAvailableWords: Boolean = true
    ): Boolean {
        if ('?' in rawText) return true
        val norm = normalizeKo(rawText)
        if (SPELL_QUESTION_OR_SPECULATIVE_COMMON.any { norm.contains(it) }) return true
        return includeUpAvailableWords && SPELL_DOWN_EXTRA_BLOCK_PATTERNS.any { norm.contains(it) }
    }

    internal fun hasConfirmedActionCue(rawText: String, action: VoiceAction): Boolean {
        if (rawText.isBlank()) return false
        val norm = normalizeKo(rawText)
        return when (action) {
            VoiceAction.FLASH_DOWN -> !isSpeculativeOrQuestionSpellSpeech(rawText, includeUpAvailableWords = true) &&
                FLASH_DOWN_TRIGGERS.any { norm.contains(normalizeKo(it)) }
            VoiceAction.FLASH_UP -> !isSpeculativeOrQuestionSpellSpeech(rawText, includeUpAvailableWords = false) &&
                FLASH_UP_TRIGGERS.any { norm.contains(normalizeKo(it)) }
            VoiceAction.ULT_DOWN -> !isSpeculativeOrQuestionSpellSpeech(rawText, includeUpAvailableWords = true) &&
                ULT_DOWN_TRIGGERS.any { norm.contains(normalizeKo(it)) }
            VoiceAction.ULT_UP -> !isSpeculativeOrQuestionSpellSpeech(rawText, includeUpAvailableWords = false) &&
                ULT_UP_TRIGGERS.any { norm.contains(normalizeKo(it)) }
            VoiceAction.LUCIDITY_ON -> !isSpeculativeOrQuestionSpellSpeech(rawText, includeUpAvailableWords = false) &&
                LUCIDITY_TRIGGERS.any { norm.contains(normalizeKo(it)) }
            VoiceAction.OBJ_DRAGON_ALLY,
            VoiceAction.OBJ_DRAGON_ENEMY,
            VoiceAction.OBJ_BARON_ALLY,
            VoiceAction.OBJ_BARON_ENEMY -> hasObjectiveKeyword(rawText) && !isSpeculativeOrNonKillObjectiveSpeech(rawText)
            VoiceAction.OBJ_DRAGON_CANCEL,
            VoiceAction.OBJ_BARON_CANCEL -> hasObjectiveKeyword(rawText) &&
                (norm.contains("취소") || norm.contains("리셋") || norm.contains("초기화") || norm.contains("잘못"))
            VoiceAction.CLOCK_SYNC_00 -> CLOCK_00_TRIGGERS.any { norm.contains(it) }
            VoiceAction.CLOCK_SYNC_30 -> CLOCK_30_EXCLUDE.none { norm.contains(it) } &&
                CLOCK_30_TRIGGERS.any { norm.contains(it) }
            VoiceAction.CLOCK_SYNC_55 -> CLOCK_55_TRIGGERS.any { norm.contains(it) }
        }
    }

    internal fun parseSingle(rawText: String, enemies: List<EnemySlot>): List<ParsedVoiceCommand> {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return emptyList()

        val norm = normalizeKo(cleaned)
        val clockSyncCmds = parseClockSyncCommands(cleaned, norm)
        if (clockSyncCmds.isNotEmpty()) return clockSyncCmds
        val objectiveCmds = parseObjectiveCommands(cleaned, norm)
        val matches = findAllTriggers(norm)
        if (matches.isEmpty()) return objectiveCmds

        val blockAllSpellCalls = isSpeculativeOrQuestionSpellSpeech(cleaned, includeUpAvailableWords = false)
        val blockDownSpellCalls = isSpeculativeOrQuestionSpellSpeech(cleaned, includeUpAvailableWords = true)
        val results = mutableListOf<ParsedVoiceCommand>()
        results.addAll(objectiveCmds)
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
                    if (blockAllSpellCalls) continue
                    if (blockDownSpellCalls && (act == VoiceAction.FLASH_DOWN || act == VoiceAction.ULT_DOWN)) {
                        continue
                    }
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

        return if (bestScore >= 0.72 && (bestScore - secondScore) >= 0.12) bestRole else null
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
