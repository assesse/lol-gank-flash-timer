package com.duorank.gankflashtimer.domain

object RiotAccountProfiles {
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        val hashIdx = trimmed.indexOf('#')
        if (hashIdx < 0) return trimmed
        val name = trimmed.substring(0, hashIdx).trim()
        val tag = trimmed.substring(hashIdx + 1).trim()
        return "$name#$tag"
    }

    fun isValid(raw: String): Boolean {
        val normalized = normalize(raw)
        val hashIdx = normalized.indexOf('#')
        if (hashIdx <= 0 || hashIdx >= normalized.lastIndex) return false
        val name = normalized.substring(0, hashIdx)
        val tag = normalized.substring(hashIdx + 1)
        return name.isNotBlank() && tag.isNotBlank()
    }

    fun addAccount(existing: List<String>, rawId: String): Pair<List<String>, String?> {
        val normalized = normalize(rawId)
        if (!isValid(normalized)) return existing to null
        val match = existing.firstOrNull { it.equals(normalized, ignoreCase = true) }
        return if (match != null) {
            existing to match
        } else {
            (existing + normalized) to normalized
        }
    }

    fun removeAccount(
        existing: List<String>,
        targetId: String,
        currentActiveId: String
    ): Pair<List<String>, String> {
        val cleanTarget = normalize(targetId)
        val remaining = existing.filterNot { it.equals(cleanTarget, ignoreCase = true) }
        val nextActive = if (normalize(currentActiveId).equals(cleanTarget, ignoreCase = true)) {
            remaining.firstOrNull().orEmpty()
        } else {
            currentActiveId
        }
        return remaining to nextActive
    }

    fun migrateLegacy(savedList: List<String>, legacyMyRiotId: String): Pair<List<String>, String> {
        val deduped = mutableListOf<String>()
        for (raw in savedList) {
            val norm = normalize(raw)
            if (norm.isNotBlank() && deduped.none { it.equals(norm, ignoreCase = true) }) {
                deduped.add(norm)
            }
        }
        val legacyNorm = normalize(legacyMyRiotId)
        if (legacyNorm.isNotBlank()) {
            val existingMatch = deduped.firstOrNull { it.equals(legacyNorm, ignoreCase = true) }
            if (existingMatch == null) {
                deduped.add(0, legacyNorm)
                return deduped to legacyNorm
            }
            return deduped to existingMatch
        }
        return deduped to deduped.firstOrNull().orEmpty()
    }
}
