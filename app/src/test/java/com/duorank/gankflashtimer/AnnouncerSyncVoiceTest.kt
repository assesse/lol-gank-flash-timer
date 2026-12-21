package com.duorank.gankflashtimer

import com.duorank.gankflashtimer.data.GeminiAudioCommandClient
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.EnemySlot
import com.duorank.gankflashtimer.domain.VoiceAction
import com.duorank.gankflashtimer.domain.VoiceCommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncerSyncVoiceTest {

    private val emptyEnemies = EnemyRole.entries.map { EnemySlot(role = it) }

    @Test
    fun parsesRiftWelcomeAndGameStartTo00() {
        val welcome = VoiceCommandParser.parse(listOf("소환사의 협곡에 오신 것을 환영합니다"), emptyEnemies)
        assertEquals(1, welcome.size)
        assertEquals(VoiceAction.CLOCK_SYNC_00, welcome.first().action)

        val shortWelcome = VoiceCommandParser.parse(listOf("협곡에 오신 것을 환영합니다"), emptyEnemies)
        assertEquals(VoiceAction.CLOCK_SYNC_00, shortWelcome.first().action)

        val manual = VoiceCommandParser.parse(listOf("게임 시작"), emptyEnemies)
        assertEquals(VoiceAction.CLOCK_SYNC_00, manual.first().action)
    }

    @Test
    fun parsesMinionSpawnTo30AndBlocksCountdownAnnouncement() {
        val spawn = VoiceCommandParser.parse(listOf("미니언들이 생성되었습니다"), emptyEnemies)
        assertEquals(1, spawn.size)
        assertEquals(VoiceAction.CLOCK_SYNC_30, spawn.first().action)

        val countdown = VoiceCommandParser.parse(listOf("미니언 생성까지 30초 남았습니다"), emptyEnemies)
        assertTrue(countdown.isEmpty())
    }

    @Test
    fun parsesCampSpawn55Shortcut() {
        val camp = VoiceCommandParser.parse(listOf("55초"), emptyEnemies)
        assertEquals(1, camp.size)
        assertEquals(VoiceAction.CLOCK_SYNC_55, camp.first().action)
    }

    @Test
    fun geminiAudioJsonParsesAnnouncerTranscripts() {
        val client = GeminiAudioCommandClient()
        val r00 = client.parseAudioCommandJson(
            rawJson = """{"audio_type":"clear_speech","text":"소환사의 협곡에 오신 것을 환영합니다"}""",
            enemies = emptyEnemies
        )
        assertEquals(1, r00.commands.size)
        assertEquals(VoiceAction.CLOCK_SYNC_00, r00.commands.first().action)

        val r30 = client.parseAudioCommandJson(
            rawJson = """{"audio_type":"clear_speech","text":"미니언들이 생성되었습니다"}""",
            enemies = emptyEnemies
        )
        assertEquals(1, r30.commands.size)
        assertEquals(VoiceAction.CLOCK_SYNC_30, r30.commands.first().action)

        val direct = client.parseAudioCommandJson(
            rawJson = """{"audio_type":"clear_speech","text":"미니언들이 생성되었습니다","commands":[{"action":"CLOCK_SYNC_30"}]}""",
            enemies = emptyEnemies
        )
        assertEquals(1, direct.commands.size)
        assertEquals(VoiceAction.CLOCK_SYNC_30, direct.commands.first().action)
    }
}
