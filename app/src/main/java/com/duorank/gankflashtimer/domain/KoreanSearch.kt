package com.duorank.gankflashtimer.domain

object KoreanSearch {
    private val CHOSEONG = charArrayOf(
        'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ',
        'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )

    private val ALIAS_TO_ID = mapOf(
        "자르반" to "JarvanIV",
        "ㅈㄹㅂ" to "JarvanIV",
        "자르반4세" to "JarvanIV",
        "누누" to "Nunu",
        "ㄴㄴ" to "Nunu",
        "트페" to "TwistedFate",
        "ㅌㅍ" to "TwistedFate",
        "마이" to "MasterYi",
        "ㅁㅇ" to "MasterYi",
        "마스터이" to "MasterYi",
        "문도" to "DrMundo",
        "ㅁㄷ" to "DrMundo",
        "볼베" to "Volibear",
        "ㅂㅂ" to "Volibear",
        "모데" to "Mordekaiser",
        "리신" to "LeeSin",
        "ㄹㅅ" to "LeeSin",
        "신짜오" to "XinZhao",
        "ㅅㅉㅇ" to "XinZhao",
        "오공" to "MonkeyKing",
        "ㅇㄱ" to "MonkeyKing",
        "카직스" to "Khazix",
        "미포" to "MissFortune",
        "ㅁㅍ" to "MissFortune",
        "블츠" to "Blitzcrank",
        "ㅂㅊ" to "Blitzcrank",
        "탐켄치" to "TahmKench",
        "솔" to "AurelionSol",
        "아우솔" to "AurelionSol",
        "자헨" to "Zaahen",
        "ㅈㅎ" to "Zaahen"
    )

    fun extractChoseong(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch in '\uAC00'..'\uD7A3') {
                val idx = (ch.code - 0xAC00) / (21 * 28)
                sb.append(CHOSEONG[idx])
            } else if (!ch.isWhitespace()) {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    fun normalize(text: String): String {
        return text.lowercase()
            .replace(" ", "")
            .replace("'", "")
            .replace(".", "")
            .replace("-", "")
            .replace("&", "")
    }

    fun isPureJamo(query: String): Boolean {
        val trimmed = query.replace(" ", "")
        if (trimmed.isEmpty()) return false
        return trimmed.all { it in CHOSEONG }
    }

    fun matches(champion: Champion, rawQuery: String): Boolean {
        val q = normalize(rawQuery)
        if (q.isEmpty()) return true

        val aliasId = ALIAS_TO_ID[q]
        if (aliasId != null && champion.id.equals(aliasId, ignoreCase = true)) {
            return true
        }

        val normKo = normalize(champion.nameKo)
        val normEn = normalize(champion.id)

        if (normKo.contains(q) || normEn.contains(q)) return true

        if (isPureJamo(rawQuery)) {
            val cho = extractChoseong(normKo)
            if (cho.contains(q)) return true
        }

        return false
    }

    fun findBestMatch(champions: List<Champion>, nameFromVision: String): Champion? {
        val q = normalize(nameFromVision)
        if (q.isEmpty()) return null

        champions.firstOrNull { normalize(it.nameKo) == q || normalize(it.id) == q }?.let { return it }
        ALIAS_TO_ID[q]?.let { aliasId ->
            champions.firstOrNull { it.id.equals(aliasId, ignoreCase = true) }?.let { return it }
        }
        champions.firstOrNull {
            val nk = normalize(it.nameKo)
            val ne = normalize(it.id)
            (nk.length >= 2 && (nk.contains(q) || q.contains(nk))) ||
                (ne.length >= 3 && (ne.contains(q) || q.contains(ne)))
        }?.let { return it }

        return null
    }
}
