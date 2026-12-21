package com.duorank.gankflashtimer

import com.duorank.gankflashtimer.domain.AppUpdateVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateVersionTest {
    @Test
    fun normalize_stripsLeadingVAndWhitespace() {
        assertEquals("1.1.5", AppUpdateVersion.normalize("v1.1.5"))
        assertEquals("1.1.5", AppUpdateVersion.normalize(" V1.1.5 "))
        assertEquals("2.0.0", AppUpdateVersion.normalize("2.0.0"))
        assertEquals("", AppUpdateVersion.normalize("   "))
    }

    @Test
    fun isNewer_comparesSemanticVersionsCorrectly() {
        assertTrue(AppUpdateVersion.isNewer("v1.1.5", "1.1.4"))
        assertTrue(AppUpdateVersion.isNewer("v1.2.0", "1.1.9"))
        assertTrue(AppUpdateVersion.isNewer("v2.0", "1.9.9"))
        assertTrue(AppUpdateVersion.isNewer("1.1.5.1", "1.1.5"))
        assertTrue(AppUpdateVersion.isNewer("v1.1.5-hotfix", "1.1.4"))

        assertFalse(AppUpdateVersion.isNewer("v1.1.5", "1.1.5"))
        assertFalse(AppUpdateVersion.isNewer("1.1.5", "v1.1.5"))
        assertFalse(AppUpdateVersion.isNewer("v1.1.4", "1.1.5"))
        assertFalse(AppUpdateVersion.isNewer("v1.1.0", "1.1.0.0"))
        assertFalse(AppUpdateVersion.isNewer("", "1.1.4"))
        assertFalse(AppUpdateVersion.isNewer("invalid", "1.1.4"))
    }

    @Test
    fun selectApkDownloadUrl_prefersCanonicalApkName() {
        val assets = listOf(
            "notes.txt" to "https://example.com/notes.txt",
            "other-debug.apk" to "https://example.com/other.apk",
            "lol-gank-flash-timer.apk" to "https://example.com/main.apk"
        )
        assertEquals("https://example.com/main.apk", AppUpdateVersion.selectApkDownloadUrl(assets))

        val fallbackAssets = listOf(
            "checksums.txt" to "https://example.com/checksums.txt",
            "app-release.APK" to "https://example.com/app-release.APK"
        )
        assertEquals("https://example.com/app-release.APK", AppUpdateVersion.selectApkDownloadUrl(fallbackAssets))

        assertNull(AppUpdateVersion.selectApkDownloadUrl(listOf("readme.md" to "https://example.com/r.md")))
        assertNull(AppUpdateVersion.selectApkDownloadUrl(emptyList()))
    }

    @Test
    fun formatFileSize_formatsMbKbAndEmpty() {
        assertEquals("", AppUpdateVersion.formatFileSize(0L))
        assertEquals("", AppUpdateVersion.formatFileSize(500L))
        assertEquals("256 KB", AppUpdateVersion.formatFileSize(256L * 1024L))
        assertEquals("8.4 MB", AppUpdateVersion.formatFileSize(8_808_038L))
    }
}
