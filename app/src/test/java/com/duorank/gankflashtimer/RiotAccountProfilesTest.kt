package com.duorank.gankflashtimer

import com.duorank.gankflashtimer.domain.RiotAccountProfiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RiotAccountProfilesTest {
    @Test
    fun normalize_andIsValid_trimSpacesAroundHash() {
        assertEquals("Hide on bush#KR1", RiotAccountProfiles.normalize("  Hide on bush # KR1  "))
        assertEquals("NoTagName", RiotAccountProfiles.normalize(" NoTagName "))
        assertTrue(RiotAccountProfiles.isValid("닉네임 # KR1"))
        assertFalse(RiotAccountProfiles.isValid("닉네임만"))
        assertFalse(RiotAccountProfiles.isValid("#KR1"))
        assertFalse(RiotAccountProfiles.isValid("닉네임#"))
        assertFalse(RiotAccountProfiles.isValid("   "))
    }

    @Test
    fun addAccount_deduplicatesCaseInsensitivelyAndRejectsInvalid() {
        val (added1, active1) = RiotAccountProfiles.addAccount(emptyList(), "Main # KR1")
        assertEquals(listOf("Main#KR1"), added1)
        assertEquals("Main#KR1", active1)

        val (added2, active2) = RiotAccountProfiles.addAccount(added1, "main#kr1")
        assertEquals(listOf("Main#KR1"), added2)
        assertEquals("Main#KR1", active2)

        val (added3, active3) = RiotAccountProfiles.addAccount(added2, "Smurf#JP1")
        assertEquals(listOf("Main#KR1", "Smurf#JP1"), added3)
        assertEquals("Smurf#JP1", active3)

        val (unchanged, rejected) = RiotAccountProfiles.addAccount(added3, "InvalidWithoutHash")
        assertEquals(added3, unchanged)
        assertNull(rejected)
    }

    @Test
    fun removeAccount_fallsBackToNextAccountWhenActiveRemoved() {
        val list = listOf("Main#KR1", "Sub#KR1", "Third#KR1")
        val (rem1, act1) = RiotAccountProfiles.removeAccount(list, "sub#kr1", "Main#KR1")
        assertEquals(listOf("Main#KR1", "Third#KR1"), rem1)
        assertEquals("Main#KR1", act1)

        val (rem2, act2) = RiotAccountProfiles.removeAccount(list, "Main#KR1", "Main#KR1")
        assertEquals(listOf("Sub#KR1", "Third#KR1"), rem2)
        assertEquals("Sub#KR1", act2)

        val (rem3, act3) = RiotAccountProfiles.removeAccount(listOf("Only#KR1"), "Only#KR1", "Only#KR1")
        assertTrue(rem3.isEmpty())
        assertEquals("", act3)
    }

    @Test
    fun migrateLegacy_prependsLegacyIdIfMissing() {
        val (list1, act1) = RiotAccountProfiles.migrateLegacy(emptyList(), "OldMain # KR1")
        assertEquals(listOf("OldMain#KR1"), list1)
        assertEquals("OldMain#KR1", act1)

        val (list2, act2) = RiotAccountProfiles.migrateLegacy(listOf("Sub#KR1", "sub#kr1"), "OldMain#KR1")
        assertEquals(listOf("OldMain#KR1", "Sub#KR1"), list2)
        assertEquals("OldMain#KR1", act2)

        val (list3, act3) = RiotAccountProfiles.migrateLegacy(listOf("A#KR1", "B#KR1"), "")
        assertEquals(listOf("A#KR1", "B#KR1"), list3)
        assertEquals("A#KR1", act3)
    }
}
