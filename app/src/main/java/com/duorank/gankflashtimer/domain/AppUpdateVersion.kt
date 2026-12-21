package com.duorank.gankflashtimer.domain

import kotlin.math.max

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

object AppUpdateVersion {
    private const val PREFERRED_APK_NAME = "lol-gank-flash-timer.apk"

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("v", ignoreCase = true)) {
            trimmed.substring(1).trim()
        } else {
            trimmed
        }
    }

    fun parseParts(version: String): List<Int> {
        val clean = normalize(version)
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (clean.isEmpty()) return emptyList()
        return clean.split('.')
            .mapNotNull { segment ->
                val digits = segment.trim().takeWhile { it.isDigit() }
                digits.toIntOrNull()
            }
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseParts(remoteVersion)
        if (remoteParts.isEmpty()) return false
        val currentParts = parseParts(currentVersion)
        val count = max(remoteParts.size, currentParts.size)
        for (i in 0 until count) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    fun selectApkDownloadUrl(assets: List<Pair<String, String>>): String? {
        val preferred = assets.firstOrNull { (name, url) ->
            name.equals(PREFERRED_APK_NAME, ignoreCase = true) && url.isNotBlank()
        }?.second
        if (preferred != null) return preferred
        return assets.firstOrNull { (name, url) ->
            name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()
        }?.second
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes >= 1_048_576L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
            bytes >= 1_024L -> "${bytes / 1_024L} KB"
            else -> ""
        }
    }
}
