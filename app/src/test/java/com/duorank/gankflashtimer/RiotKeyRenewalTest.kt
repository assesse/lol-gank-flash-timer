package com.duorank.gankflashtimer

import com.duorank.gankflashtimer.domain.KeyCaptureDecision
import com.duorank.gankflashtimer.domain.RiotKeyExtractor
import com.duorank.gankflashtimer.domain.RiotPortalSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RiotKeyRenewalTest {
    private val sampleKeyA = "RGAPI-11111111-2222-3333-4444-555555555555"
    private val sampleKeyB = "RGAPI-aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"

    @Test
    fun extractFirstKey_handlesValidEmbeddedAndLowercasePrefix() {
        assertEquals(sampleKeyA, RiotKeyExtractor.extractFirstKey(sampleKeyA))
        assertEquals(sampleKeyA, RiotKeyExtractor.extractFirstKey(""""rgapi-11111111-2222-3333-4444-555555555555""""))
        assertEquals(sampleKeyB, RiotKeyExtractor.extractFirstKey("Key: $sampleKeyB (copied)"))
        assertNull(RiotKeyExtractor.extractFirstKey(null))
        assertNull(RiotKeyExtractor.extractFirstKey(""))
        assertNull(RiotKeyExtractor.extractFirstKey("RGAPI-1234-invalid"))
        assertNull(RiotKeyExtractor.extractFirstKey("RGAPI-11111111-2222-3333-4444-55555555555g"))
    }

    @Test
    fun maskKey_masksMiddleCharacters() {
        assertEquals("RGAPI-1111…5555", RiotKeyExtractor.maskKey(sampleKeyA))
        assertEquals("RGAPI-short", RiotKeyExtractor.maskKey("RGAPI-short"))
    }

    @Test
    fun decideDomCapture_preventsPrematureAutoCloseOnInitialLoad() {
        assertEquals(
            KeyCaptureDecision.IGNORE,
            RiotKeyExtractor.decideDomCapture(null, sampleKeyA, null)
        )
        assertEquals(
            KeyCaptureDecision.SAME_AS_SAVED,
            RiotKeyExtractor.decideDomCapture(sampleKeyA, sampleKeyA, sampleKeyA)
        )
        assertEquals(
            KeyCaptureDecision.CANDIDATE_READY,
            RiotKeyExtractor.decideDomCapture(sampleKeyB, "", sampleKeyB)
        )
        assertEquals(
            KeyCaptureDecision.CANDIDATE_READY,
            RiotKeyExtractor.decideDomCapture(sampleKeyB, sampleKeyA, sampleKeyB)
        )
        assertEquals(
            KeyCaptureDecision.AUTO_APPLY,
            RiotKeyExtractor.decideDomCapture(sampleKeyB, sampleKeyA, sampleKeyA)
        )
        assertEquals(
            KeyCaptureDecision.AUTO_APPLY,
            RiotKeyExtractor.decideDomCapture(sampleKeyB, "", sampleKeyA)
        )
        assertEquals(
            KeyCaptureDecision.AUTO_APPLY,
            RiotKeyExtractor.decideDomCapture(
                detectedKey = sampleKeyB,
                savedKey = sampleKeyA,
                initialPortalKey = sampleKeyB,
                regenRequestedRecently = true
            )
        )
        assertEquals(
            KeyCaptureDecision.AUTO_APPLY,
            RiotKeyExtractor.decideDomCapture(
                detectedKey = sampleKeyB,
                savedKey = "",
                initialPortalKey = null,
                sawPortalWithoutKey = true
            )
        )
        assertEquals(
            KeyCaptureDecision.SAME_AS_SAVED,
            RiotKeyExtractor.decideDomCapture(
                detectedKey = sampleKeyA,
                savedKey = sampleKeyA,
                initialPortalKey = sampleKeyA,
                regenRequestedRecently = true
            )
        )
    }

    @Test
    fun decideClipboardCapture_autoAppliesOnlyWhenDifferentFromSaved() {
        assertEquals(
            KeyCaptureDecision.IGNORE,
            RiotKeyExtractor.decideClipboardCapture("not a riot key", sampleKeyA)
        )
        assertEquals(
            KeyCaptureDecision.SAME_AS_SAVED,
            RiotKeyExtractor.decideClipboardCapture(sampleKeyA.lowercase(), sampleKeyA)
        )
        assertEquals(
            KeyCaptureDecision.AUTO_APPLY,
            RiotKeyExtractor.decideClipboardCapture(sampleKeyB, sampleKeyA)
        )
    }

    @Test
    fun propagationWindow_andKeyAgeHint_workAcrossRanges() {
        val base = 1_700_000_000_000L
        assertFalse(RiotKeyExtractor.isWithinPropagationWindow(0L, base))
        assertTrue(RiotKeyExtractor.isWithinPropagationWindow(base, base + 90_000L))
        assertTrue(RiotKeyExtractor.isWithinPropagationWindow(base, base + 180_000L))
        assertFalse(RiotKeyExtractor.isWithinPropagationWindow(base, base + 180_001L))
        assertFalse(RiotKeyExtractor.isWithinPropagationWindow(base + 1_000L, base))

        assertNull(RiotKeyExtractor.formatKeyAgeHint(0L, base))
        assertNull(RiotKeyExtractor.formatKeyAgeHint(base + 1000L, base))
        assertEquals(
            "마지막 갱신: 방금 전 (서버 반영에 1~2분 소요)",
            RiotKeyExtractor.formatKeyAgeHint(base, base + 60_000L)
        )
        assertEquals(
            "마지막 갱신: 15분 전",
            RiotKeyExtractor.formatKeyAgeHint(base, base + 15 * 60_000L)
        )
        assertEquals(
            "마지막 갱신: 5시간 전 (약 19시간 남음)",
            RiotKeyExtractor.formatKeyAgeHint(base, base + 5 * 3_600_000L)
        )
        assertEquals(
            "마지막 갱신: 25시간 전 (만료 예상 · 갱신 필요)",
            RiotKeyExtractor.formatKeyAgeHint(base, base + 25 * 3_600_000L)
        )
    }

    @Test
    fun parsePortalSnapshot_supportsRawAndDoubleEncodedJson() {
        val rawJson = """{"loggedIn":true,"hasLoginLink":false,"apiKey":"${sampleKeyA.lowercase()}","expiryText":"Expired on Dec 20","hasRegenerateForm":true,"regenRequestedRecently":true}"""
        val parsedRaw = RiotKeyExtractor.parsePortalSnapshot(rawJson)
        assertNotNull(parsedRaw)
        assertTrue(parsedRaw!!.isLoggedIn)
        assertFalse(parsedRaw.hasLoginLink)
        assertEquals(sampleKeyA, parsedRaw.apiKey)
        assertEquals("Expired on Dec 20", parsedRaw.expiryText)
        assertTrue(parsedRaw.hasRegenerateForm)
        assertTrue(parsedRaw.regenRequestedRecently)

        val doubleEncoded = "\"{\\\"loggedIn\\\":false,\\\"hasLoginLink\\\":true,\\\"apiKey\\\":\\\"\\\",\\\"expiryText\\\":\\\"\\\",\\\"hasRegenerateForm\\\":false}\""
        val parsedEscaped = RiotKeyExtractor.parsePortalSnapshot(doubleEncoded)
        assertNotNull(parsedEscaped)
        assertFalse(parsedEscaped!!.isLoggedIn)
        assertTrue(parsedEscaped.hasLoginLink)
        assertNull(parsedEscaped.apiKey)
        assertNull(parsedEscaped.expiryText)
        assertFalse(parsedEscaped.hasRegenerateForm)
        assertFalse(parsedEscaped.regenRequestedRecently)

        assertNull(RiotKeyExtractor.parsePortalSnapshot(null))
        assertNull(RiotKeyExtractor.parsePortalSnapshot("null"))
        assertNull(RiotKeyExtractor.parsePortalSnapshot("not json"))
    }

    @Test
    fun shouldAutoRedirectToLogin_andFormatPortalExpiryLabel() {
        val loggedOut = RiotPortalSnapshot(isLoggedIn = false, hasLoginLink = true, apiKey = null, hasRegenerateForm = false)
        assertTrue(RiotKeyExtractor.shouldAutoRedirectToLogin(loggedOut, alreadyRedirected = false))
        assertFalse(RiotKeyExtractor.shouldAutoRedirectToLogin(loggedOut, alreadyRedirected = true))

        val loggedIn = RiotPortalSnapshot(isLoggedIn = true, hasLoginLink = false, apiKey = sampleKeyA, hasRegenerateForm = true)
        assertFalse(RiotKeyExtractor.shouldAutoRedirectToLogin(loggedIn, alreadyRedirected = false))

        assertNull(RiotKeyExtractor.formatPortalExpiryLabel(null))
        assertNull(RiotKeyExtractor.formatPortalExpiryLabel("   "))
        assertEquals(
            "포털 키 만료됨 (아래에서 재발급 필요)",
            RiotKeyExtractor.formatPortalExpiryLabel("Expired on Dec 20, 2026")
        )
        assertEquals(
            "포털 만료: Expires: Mon, Dec 22, 2026 10:00 AM",
            RiotKeyExtractor.formatPortalExpiryLabel("Expires:\n  Mon, Dec 22, 2026 10:00 AM")
        )
    }
}
