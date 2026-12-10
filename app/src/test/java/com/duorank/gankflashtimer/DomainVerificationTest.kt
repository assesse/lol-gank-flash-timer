package com.duorank.gankflashtimer

import com.duorank.gankflashtimer.data.ChampionRepository
import com.duorank.gankflashtimer.data.GeminiAudioCommandClient
import com.duorank.gankflashtimer.data.GeminiTtsClient
import com.duorank.gankflashtimer.data.GeminiVisionClient
import com.duorank.gankflashtimer.data.RiotSpectatorClient
import com.duorank.gankflashtimer.data.SettingsStore
import com.duorank.gankflashtimer.data.VoiceRecordingStore
import com.duorank.gankflashtimer.domain.AdaptiveSpeechDetector
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.ClearMilestone
import com.duorank.gankflashtimer.domain.CosmicSource
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.EnemySlot
import com.duorank.gankflashtimer.domain.EnemyStartSide
import com.duorank.gankflashtimer.domain.FlashCalculator
import com.duorank.gankflashtimer.domain.FlashVoiceBatcher
import com.duorank.gankflashtimer.domain.FlashVoiceType
import com.duorank.gankflashtimer.domain.GankAlertLevel
import com.duorank.gankflashtimer.domain.JungleDatabase
import com.duorank.gankflashtimer.domain.JungleTrackerEngine
import com.duorank.gankflashtimer.domain.KoreanSearch
import com.duorank.gankflashtimer.domain.ObjectiveState
import com.duorank.gankflashtimer.domain.ObjectiveTracker
import com.duorank.gankflashtimer.domain.RoleCandidate
import com.duorank.gankflashtimer.domain.RoleClassifier
import com.duorank.gankflashtimer.domain.TeamSide
import com.duorank.gankflashtimer.domain.VoiceAction
import com.duorank.gankflashtimer.domain.VoiceCommandParser
import com.duorank.gankflashtimer.domain.VoiceLine
import com.duorank.gankflashtimer.domain.VoiceSensitivity
import com.duorank.gankflashtimer.ui.AlertController
import com.duorank.gankflashtimer.ui.NoteSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DomainVerificationTest {

    private fun loadBundledChampions(): List<Champion> {
        val candidates = listOf(
            File("src/main/assets/champions.json"),
            File("app/src/main/assets/champions.json")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("champions.json not found from cwd=${File(".").absolutePath}")
        return ChampionRepository.parseChampionsJson(file.readText(Charsets.UTF_8))
    }

    @Test
    fun flashCooldownCalculationsAreExact() {
        assertEquals(300, FlashCalculator.effectiveFlashCooldownSec(false, false))
        assertEquals(254, FlashCalculator.effectiveFlashCooldownSec(true, false))
        assertEquals(273, FlashCalculator.effectiveFlashCooldownSec(false, true))
        assertEquals(234, FlashCalculator.effectiveFlashCooldownSec(true, true))

        // Mid-countdown toggle & -10s adjustment test
        val castAt = 10_000L
        val now = 70_000L // 60s elapsed
        assertEquals(240, FlashCalculator.remainingFlashSec(castAt, now, false, false))
        // User toggles Cosmic Insight ON mid-countdown -> total becomes 254s, remaining drops from 240 to 194
        assertEquals(194, FlashCalculator.remainingFlashSec(castAt, now, true, false))
        // User taps -10s late correction -> castAt shifts -10s (70s elapsed) -> 184s left
        assertEquals(184, FlashCalculator.remainingFlashSec(castAt - 10_000L, now, true, false))
    }

    @Test
    fun allBundledChampionsParseWithoutBomAndResolveProfiles() {
        val champs = loadBundledChampions()
        assertTrue("Expected at least 172 champions, found ${champs.size}", champs.size >= 172)

        val zaahen = champs.firstOrNull { it.id == "Zaahen" }
        val mordekaiser = champs.firstOrNull { it.id == "Mordekaiser" }
        val leeSin = champs.firstOrNull { it.id == "LeeSin" }
        val karthus = champs.firstOrNull { it.id == "Karthus" }

        assertNotNull(zaahen)
        assertNotNull(mordekaiser)
        assertNotNull(leeSin)
        assertNotNull(karthus)

        // Choseong & Korean name search
        assertTrue(KoreanSearch.matches(zaahen!!, "ㅈㅎ"))
        assertTrue(KoreanSearch.matches(zaahen, "자헨"))
        assertTrue(KoreanSearch.matches(leeSin!!, "ㄹㅅ"))
        assertTrue(KoreanSearch.matches(karthus!!, "ㅋㅅㅅ"))
        assertTrue(KoreanSearch.matches(mordekaiser!!, "ㅁㄷ"))

        // Every single champion resolves a valid 2026 JungleProfile
        champs.forEach { champ ->
            val p = JungleDatabase.getProfile(champ)
            assertTrue(p.fullClearFinishSec in 140..190)
            assertTrue(p.firstFullGankWindow.first > p.fullClearFinishSec)
        }
    }

    @Test
    fun jungleTracker2026SeasonWindowsAndTeamCoordinates() {
        val champs = loadBundledChampions()
        val leeSin = champs.first { it.id == "LeeSin" }
        val karthus = champs.first { it.id == "Karthus" }
        val zaahen = champs.first { it.id == "Zaahen" }
        val shaco = champs.first { it.id == "Shaco" }

        // 0:40 -> waiting for 0:55 camp spawn
        val preSpawn = JungleTrackerEngine.evaluate(zaahen, TeamSide.BLUE, EnemyStartSide.UNKNOWN, 40)
        assertEquals(GankAlertLevel.SAFE, preSpawn.alertLevel)

        // Shaco Lv2 cheese at 1:40 (100s) triggers DANGER on Bot
        val shacoLv2 = JungleTrackerEngine.evaluate(shaco, TeamSide.BLUE, EnemyStartSide.UNKNOWN, 100)
        assertEquals(GankAlertLevel.DANGER, shacoLv2.alertLevel)

        // Lee Sin 3-camp Bot gank at 2:15 (135s) when starting Bot or Unknown
        val lee3Camp = JungleTrackerEngine.evaluate(leeSin, TeamSide.BLUE, EnemyStartSide.UNKNOWN, 135)
        assertEquals(GankAlertLevel.DANGER, lee3Camp.alertLevel)

        // Karthus Diamond 1-Smite hyper-clear finishes ~2:34 (154s), threatens Bot at 2:44 (164s)
        val karthusGank = JungleTrackerEngine.evaluate(karthus, TeamSide.BLUE, EnemyStartSide.TOP_SIDE, 164)
        assertEquals(GankAlertLevel.DANGER, karthusGank.alertLevel)

        // Zaahen Bot-side start (Bot->Top) clears away from Bot at 2:55 (175s) -> SAFE at Bot
        val zaahenBotStart = JungleTrackerEngine.evaluate(zaahen, TeamSide.BLUE, EnemyStartSide.BOT_SIDE, 175)
        assertEquals(GankAlertLevel.SAFE, zaahenBotStart.alertLevel)

        // Blue vs Red team enemy jungle nodes sit on opposite halves of the map
        assertNotEquals(
            JungleTrackerEngine.enemyTopStartNode(TeamSide.BLUE),
            JungleTrackerEngine.enemyTopStartNode(TeamSide.RED)
        )
    }

    @Test
    fun riotSpectatorParserExtractsCosmicInsight8347AndSmite() {
        val champs = loadBundledChampions()
        val sampleJson = """
            {
              "gameLength": 120,
              "participants": [
                {"puuid":"me-puuid","riotId":"MyDuo#KR1","teamId":100,"spell1Id":4,"spell2Id":7,"championId":222,"perks":{"perkIds":[8008,8347],"perkStyle":8000,"perkSubStyle":8300}},
                {"puuid":"e1","riotId":"EnemyTop#KR1","teamId":200,"spell1Id":4,"spell2Id":12,"championId":82,"perks":{"perkIds":[8010,8444],"perkStyle":8000,"perkSubStyle":8400}},
                {"puuid":"e2","riotId":"EnemyMid#KR1","teamId":200,"spell1Id":4,"spell2Id":14,"championId":103,"perks":{"perkIds":[8112,8226],"perkStyle":8100,"perkSubStyle":8200}},
                {"puuid":"e3","riotId":"EnemyJg#KR1","teamId":200,"spell1Id":11,"spell2Id":4,"championId":904,"perks":{"perkIds":[8010,8347],"perkStyle":8000,"perkSubStyle":8300}},
                {"puuid":"e4","riotId":"EnemyBot#KR1","teamId":200,"spell1Id":4,"spell2Id":21,"championId":51,"perks":{"perkIds":[8021,8347],"perkStyle":8000,"perkSubStyle":8300}},
                {"puuid":"e5","riotId":"EnemySup#KR1","teamId":200,"spell1Id":14,"spell2Id":3,"championId":412,"perks":{"perkIds":[8439,8347],"perkStyle":8400,"perkSubStyle":8300}}
              ]
            }
        """.trimIndent()

        val client = RiotSpectatorClient()
        val parsed = client.parseSpectatorJson(sampleJson, "me-puuid", champs)

        assertEquals(TeamSide.BLUE, parsed.ourTeamSide)
        assertEquals(5, parsed.enemies.size)
        // Regardless of Riot draft order (Top, Mid, Jg, Bot, Sup), RoleClassifier restores TOP/JG/MID/BOT/SUP
        assertEquals("Mordekaiser", parsed.enemies[0].champion?.id) // TOP
        assertEquals("Zaahen", parsed.enemies[1].champion?.id)      // JG (Smite)
        assertEquals("Ahri", parsed.enemies[2].champion?.id)        // MID
        assertEquals("Caitlyn", parsed.enemies[3].champion?.id)     // BOT
        assertEquals("Thresh", parsed.enemies[4].champion?.id)      // SUP
        assertEquals("Zaahen", parsed.enemyJungler?.id)

        // Cosmic Insight 8347 accuracy
        val top = parsed.enemies.first { it.role == EnemyRole.TOP }
        val jg = parsed.enemies.first { it.role == EnemyRole.JG }
        val sup = parsed.enemies.first { it.role == EnemyRole.SUP }

        assertFalse(top.hasCosmicInsight)
        assertEquals(CosmicSource.RIOT_CONFIRMED, top.cosmicSource)
        assertTrue(jg.hasCosmicInsight)
        assertTrue(jg.hasFlashSpell)
        assertFalse(sup.hasFlashSpell) // Ignite + Exhaust (no Flash)
        assertTrue(sup.hasCosmicInsight)
    }

    @Test
    fun roleClassifierSolvesScrambledLobbyOrderAndFlexPicks() {
        val champs = loadBundledChampions()
        fun byId(id: String) = champs.first { it.id == id }

        // Completely scrambled Riot draft order: [SUP Lux, BOT Yunara, TOP Mordekaiser, MID Ahri, JG Zaahen]
        val candidates = listOf(
            RoleCandidate(byId("Lux"), 4L, 14L, listOf(8214L, 8347L)),         // Lux Aery+Ignite -> SUP
            RoleCandidate(byId("Yunara"), 4L, 21L, listOf(8008L)),              // Yunara Barrier+LT -> BOT
            RoleCandidate(byId("Mordekaiser"), 4L, 12L, listOf(8010L)),         // Mordekaiser TP -> TOP
            RoleCandidate(byId("Ahri"), 4L, 12L, listOf(8112L)),                // Ahri TP -> MID
            RoleCandidate(byId("Zaahen"), 11L, 4L, listOf(8010L, 8347L))        // Zaahen Smite -> JG
        )

        val assigned = RoleClassifier.assignRoles(candidates)
        assertEquals("Mordekaiser", candidates[assigned[0]].champion?.id) // TOP
        assertEquals("Zaahen", candidates[assigned[1]].champion?.id)      // JG
        assertEquals("Ahri", candidates[assigned[2]].champion?.id)        // MID
        assertEquals("Yunara", candidates[assigned[3]].champion?.id)      // BOT
        assertEquals("Lux", candidates[assigned[4]].champion?.id)         // SUP
    }

    @Test
    fun alertControllerGeneratesAudiblePcmSamples() {
        val notes = listOf(
            NoteSpec(880.0, 110, 45),
            NoteSpec(1174.66, 110, 45),
            NoteSpec(1396.91, 180, 0)
        )
        val samples = AlertController.generatePcmSamples(notes, 44100)
        val expectedSamples = notes.sumOf { ((it.durationMs * 44100) / 1000) + ((it.gapAfterMs * 44100) / 1000) }
        assertEquals(expectedSamples, samples.size)

        val maxAbs = samples.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("Expected audible PCM peak > 15000, got $maxAbs", maxAbs > 15000)
        assertEquals(0, samples.first().toInt())
    }

    @Test
    fun campMilestonesAndVoiceTextsAreAccurateFor2026Season() {
        val champs = loadBundledChampions()
        val zaahen = champs.first { it.id == "Zaahen" }
        val karthus = champs.first { it.id == "Karthus" }

        val zMs = JungleTrackerEngine.campMilestones(zaahen)
        assertTrue(zMs.topQuadrantSec in 110..124)
        assertTrue(zMs.fiveCampSec in 148..162)
        assertEquals(172, zMs.sixCampSec)
        assertTrue(zMs.topQuadrantSec < zMs.fiveCampSec && zMs.fiveCampSec < zMs.sixCampSec)

        val kMs = JungleTrackerEngine.campMilestones(karthus)
        assertTrue(kMs.topQuadrantSec < zMs.topQuadrantSec)
        assertEquals(154, kMs.sixCampSec)

        assertEquals("윗캠프 정리 끝났습니다. 아래쪽 동선 주의하세요.", JungleTrackerEngine.milestoneVoiceText(ClearMilestone.TOP_QUADRANT_DONE, EnemyStartSide.TOP_SIDE))
        assertEquals("아랫캠프 정리 끝났습니다. 위쪽 동선 이동 중입니다.", JungleTrackerEngine.milestoneVoiceText(ClearMilestone.TOP_QUADRANT_DONE, EnemyStartSide.BOT_SIDE))
        assertEquals("5캠 끝났습니다. 시야 작업 준비하세요.", JungleTrackerEngine.milestoneVoiceText(ClearMilestone.FIVE_CAMP, EnemyStartSide.UNKNOWN))
        assertEquals("풀캠 끝날 시간입니다. 정글 대비하십시오.", JungleTrackerEngine.milestoneVoiceText(ClearMilestone.SIX_CAMP, EnemyStartSide.UNKNOWN))
        assertEquals("풀캠 끝날 시간입니다. 탑 쪽 동선입니다.", JungleTrackerEngine.milestoneVoiceText(ClearMilestone.SIX_CAMP, EnemyStartSide.BOT_SIDE))
    }

    @Test
    fun flashVoiceBatcherCoalescesMultiRoleAndPreventsDuplicates() {
        val slots = listOf(
            EnemySlot(EnemyRole.TOP, flashCastElapsedMs = null, flashEventId = 0L),
            EnemySlot(EnemyRole.JG, flashCastElapsedMs = null, flashEventId = 0L),
            EnemySlot(EnemyRole.MID, flashCastElapsedMs = 100L, flashEventId = 1L),
            EnemySlot(EnemyRole.BOT, flashCastElapsedMs = 200L, flashEventId = 2L),
            EnemySlot(EnemyRole.SUP, flashCastElapsedMs = 200L, flashEventId = 3L)
        )
        val a30 = mutableMapOf<EnemyRole, Long>()
        val aUp = mutableMapOf<EnemyRole, Long>()

        // BOT hits 30s while SUP is at 35s (within 8s coalesce window), MID is at 90s -> batch BOT+SUP once!
        val ev30 = FlashVoiceBatcher.evaluate(
            enemies = slots,
            remainingByRole = mapOf(EnemyRole.MID to 90, EnemyRole.BOT to 30, EnemyRole.SUP to 35),
            announced30sEventIds = a30,
            announcedUpEventIds = aUp
        )
        assertEquals(1, ev30.size)
        assertEquals(FlashVoiceType.SOON_30S, ev30[0].type)
        assertEquals(listOf(EnemyRole.BOT, EnemyRole.SUP), ev30[0].roles)
        assertEquals("원딜, 서폿 플 30초 남았습니다.", ev30[0].textKo)

        // 5 seconds later when SUP reaches 30s, it MUST NOT repeat!
        val ev30Dup = FlashVoiceBatcher.evaluate(
            enemies = slots,
            remainingByRole = mapOf(EnemyRole.MID to 85, EnemyRole.BOT to 25, EnemyRole.SUP to 30),
            announced30sEventIds = a30,
            announcedUpEventIds = aUp
        )
        assertTrue(ev30Dup.isEmpty())

        // Later BOT hits 0s while SUP is at 4s (within 6s UP coalesce window) -> batch BOT+SUP UP once!
        val evUp = FlashVoiceBatcher.evaluate(
            enemies = slots,
            remainingByRole = mapOf(EnemyRole.MID to 60, EnemyRole.BOT to 0, EnemyRole.SUP to 4),
            announced30sEventIds = a30,
            announcedUpEventIds = aUp
        )
        assertEquals(1, evUp.size)
        assertEquals(FlashVoiceType.UP, evUp[0].type)
        assertEquals("원딜, 서폿 플 돌았습니다.", evUp[0].textKo)

        // 4 seconds later when SUP hits 0s, MUST NOT repeat!
        val evUpDup = FlashVoiceBatcher.evaluate(
            enemies = listOf(slots[2], slots[4]),
            remainingByRole = mapOf(EnemyRole.MID to 56, EnemyRole.SUP to 0),
            announced30sEventIds = a30,
            announcedUpEventIds = aUp
        )
        assertTrue(evUpDup.isEmpty())
    }

    @Test
    fun geminiTtsClientWavHeaderAndBundledMp3AssetsValid() {
        val tts = GeminiTtsClient()
        assertEquals(24000, tts.parseSampleRateFromMime("audio/L16;codec=pcm;rate=24000"))
        assertEquals("gemini-3.8-flash-lite-tts", tts.pickBestTtsModel(listOf("gemini-2.5-flash", "gemini-3.8-flash-tts", "gemini-3.8-flash-lite-tts")))
        val transcript = tts.buildTtsTranscript("  용 30초 전입니다.  ")
        assertEquals("용 30초 전입니다.", transcript)
        assertTrue(!transcript.contains("비서") && !transcript.contains("읽어주세요"))

        val wav = tts.wrapPcmAsWav(ByteArray(100), sampleRate = 24000)
        assertEquals(144, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))

        val rawDirCandidates = listOf(File("src/main/res/raw"), File("app/src/main/res/raw"))
        val rawDir = rawDirCandidates.firstOrNull { it.exists() } ?: error("res/raw not found")
        val mp3s = rawDir.listFiles { f -> f.extension == "mp3" }.orEmpty()
        assertEquals(58, mp3s.size)
        assertTrue(mp3s.all { it.length() > 3000L })
    }

    @Test
    fun adaptiveSpeechDetectorIgnoresPcBangClicksAndCapturesVoice() {
        val detector = AdaptiveSpeechDetector()
        fun frameWithRms(amp: Short): ShortArray = ShortArray(AdaptiveSpeechDetector.FRAME_SIZE) { i ->
            if (i % 2 == 0) amp else (-amp).toShort()
        }

        // 2 seconds (100 frames) of steady PC방 ambient music (RMS 700) -> 0 triggers
        repeat(100) {
            assertEquals(null, detector.processFrame(frameWithRms(700)))
        }
        // Sharp 40ms mechanical keyboard click spike (2 frames of RMS 3200) -> 0 triggers!
        repeat(2) {
            assertEquals(null, detector.processFrame(frameWithRms(3200)))
        }
        repeat(20) {
            assertEquals(null, detector.processFrame(frameWithRms(700)))
        }
        assertFalse(detector.isSpeaking)

        // Sustained 900ms human speech ("이즈 노플", 45 frames at RMS 3200) followed by 600ms quiet tail (30 frames)
        var captured = null as com.duorank.gankflashtimer.domain.CompletedUtterance?
        repeat(45) {
            val res = detector.processFrame(frameWithRms(3200))
            if (res != null) captured = res
        }
        assertTrue(detector.isSpeaking)
        repeat(30) {
            val res = detector.processFrame(frameWithRms(600))
            if (res != null) captured = res
        }
        assertNotNull("Expected sustained speech over PC방 noise to be captured", captured)
        assertTrue("Expected >= 1300ms including 500ms pre-roll, got ${captured!!.durationMs}ms", captured!!.durationMs >= 1300L)
    }

    @Test
    fun pcBangVoiceCallsAndGeminiAudioJsonParseAccurately() {
        val champs = loadBundledChampions()
        fun slot(role: EnemyRole, id: String) = EnemySlot(role = role, champion = champs.first { it.id == id })
        val enemies = listOf(
            slot(EnemyRole.TOP, "Mordekaiser"),
            slot(EnemyRole.JG, "Zaahen"),
            slot(EnemyRole.MID, "Ahri"),
            slot(EnemyRole.BOT, "Ezreal"),
            slot(EnemyRole.SUP, "Thresh")
        )

        // Exact user recordings & valid Korean STT variants
        assertEquals(listOf(EnemyRole.JG), VoiceCommandParser.parse(listOf("정글 노플"), enemies).map { it.role })
        assertEquals(listOf(EnemyRole.JG), VoiceCommandParser.parse(listOf("정글 노풀"), enemies).map { it.role })
        assertEquals(listOf(EnemyRole.MID), VoiceCommandParser.parse(listOf("미드 플 빠짐"), enemies).map { it.role })
        assertEquals(listOf(EnemyRole.JG, EnemyRole.MID), VoiceCommandParser.parse(listOf("상대 미드 정글 노플"), enemies).map { it.role })
        assertEquals(listOf(EnemyRole.BOT), VoiceCommandParser.parse(listOf("이즈 노플"), enemies).map { it.role })
        assertEquals(listOf(EnemyRole.BOT), VoiceCommandParser.parse(listOf("이즈 플 빠짐"), enemies).map { it.role })
        assertTrue(VoiceCommandParser.parse(listOf("바텀 풀캠 조심"), enemies).isEmpty())

        // Gemini Audio JSON parser + strict anti-hallucination guard
        val audioClient = GeminiAudioCommandClient()
        val parsed = audioClient.parseAudioCommandJson(
            """{"heard":"상대 미드 정글 노플","commands":[{"role":"MID","action":"FLASH_DOWN"},{"role":"JG","action":"FLASH_DOWN"}]}""",
            enemies
        )
        assertEquals("상대 미드 정글 노플", parsed.heardText)
        assertEquals(listOf(EnemyRole.MID, EnemyRole.JG), parsed.commands.map { it.role })
        assertTrue(parsed.commands.all { it.action == VoiceAction.FLASH_DOWN })

        val hallu1 = audioClient.parseAudioCommandJson(
            """{"heard":"정글 온다","commands":[{"role":"JG","action":"FLASH_DOWN"}]}""",
            enemies
        )
        assertTrue("Expected phantom 노플 from '정글 온다' to be blocked", hallu1.commands.isEmpty())

        val hallu2 = audioClient.parseAudioCommandJson(
            """{"heard":"원딜 플 있나?","commands":[{"role":"BOT","action":"FLASH_DOWN"}]}""",
            enemies
        )
        assertTrue("Expected question '원딜 플 있나?' to be blocked", hallu2.commands.isEmpty())

        val hallu3 = audioClient.parseAudioCommandJson(
            """{"heard":"","commands":[{"role":"JG","action":"FLASH_DOWN"}]}""",
            enemies
        )
        assertTrue("Expected empty heard hallucination to be blocked", hallu3.commands.isEmpty())

        val chatter = audioClient.parseAudioCommandJson(
            """{"heard":"아 까비","commands":[]}""",
            enemies
        )
        assertTrue(chatter.commands.isEmpty())
    }

    @Test
    fun voiceCommandParserHandlesKoreanCallsFuzzySttAndRejectsChatter() {
        val champs = loadBundledChampions()
        fun slot(role: EnemyRole, id: String) = EnemySlot(role = role, champion = champs.first { it.id == id })
        val enemies = listOf(
            slot(EnemyRole.TOP, "Mordekaiser"),
            slot(EnemyRole.JG, "Zaahen"),
            slot(EnemyRole.MID, "Ahri"),
            slot(EnemyRole.BOT, "Jinx"),
            slot(EnemyRole.SUP, "Thresh")
        )

        // Role callouts & valid variants
        val botNoFlash = VoiceCommandParser.parse(listOf("원딜 노플"), enemies)
        assertEquals(1, botNoFlash.size)
        assertEquals(EnemyRole.BOT, botNoFlash[0].role)
        assertEquals(VoiceAction.FLASH_DOWN, botNoFlash[0].action)

        val botFlashMissing = VoiceCommandParser.parse(listOf("원딜 점멸 없음"), enemies)
        assertEquals(1, botFlashMissing.size)
        assertEquals(EnemyRole.BOT, botFlashMissing[0].role)
        assertEquals(VoiceAction.FLASH_DOWN, botFlashMissing[0].action)

        // Multi-target callout
        val duoNoFlash = VoiceCommandParser.parse(listOf("원딜 서폿 노플"), enemies)
        assertEquals(listOf(EnemyRole.BOT, EnemyRole.SUP), duoNoFlash.map { it.role })
        assertTrue(duoNoFlash.all { it.action == VoiceAction.FLASH_DOWN })

        // Champion & fuzzy STT ("자연 노플" -> Zaahen JG, "쓰레시 노풀" -> Thresh SUP)
        val zaahenCall = VoiceCommandParser.parse(listOf("자연 노플"), enemies)
        assertEquals(EnemyRole.JG, zaahenCall.single().role)

        val threshCall = VoiceCommandParser.parse(listOf("쓰레시 노풀"), enemies)
        assertEquals(EnemyRole.SUP, threshCall.single().role)

        // Cancel & Lucidity Boots
        val cancelBot = VoiceCommandParser.parse(listOf("원딜 온플"), enemies)
        assertEquals(VoiceAction.FLASH_UP, cancelBot.single().action)
        assertEquals(EnemyRole.BOT, cancelBot.single().role)

        val bootsSup = VoiceCommandParser.parse(listOf("서폿 쿨감신"), enemies)
        assertEquals(VoiceAction.LUCIDITY_ON, bootsSup.single().action)
        assertEquals(EnemyRole.SUP, bootsSup.single().role)

        // Normal duo chatter, ordinary Korean words, questions, speculative speech & TTS playback must produce zero commands
        val nonCommands = listOf(
            "바텀 뒤로 빠져",
            "육캠 끝, 바텀 조심",
            "용 치자",
            "정글 오픈",
            "미드 오픈",
            "원딜 딜 높음",
            "바텀으로 풀푸시",
            "원딜 점멸 조심",
            "정글 플래시 있어?",
            "정글 노플인가?",
            "원딜 플 빠진거 같은데",
            "미드 노플이면 들어가자",
            "원딜 플 안 빠졌어",
            "정글 녹음"
        )
        for (phrase in nonCommands) {
            val res = VoiceCommandParser.parse(listOf(phrase), enemies)
            assertTrue("Expected false-positive phrase to be rejected: $phrase -> $res", res.isEmpty())
        }
    }

    @Test
    fun geminiLoadingParserMapsChampionsAndInspirationTree() {
        val champs = loadBundledChampions()
        val json = """
            ```json
            {
              "blueTeam": [
                {"role":"TOP","championName":"아트록스","riotId":"Ally1#KR1","hasFlash":true,"hasSmite":false,"hasInspirationTree":false},
                {"role":"JG","championName":"리 신","riotId":"Ally2#KR1","hasFlash":true,"hasSmite":true,"hasInspirationTree":true},
                {"role":"MID","championName":"아리","riotId":"Ally3#KR1","hasFlash":true,"hasSmite":false,"hasInspirationTree":false},
                {"role":"BOT","championName":"유나라","riotId":"Ally4#KR1","hasFlash":true,"hasSmite":false,"hasInspirationTree":false},
                {"role":"SUP","championName":"쓰레쉬","riotId":"Ally5#KR1","hasFlash":true,"hasSmite":false,"hasInspirationTree":true}
              ],
              "redTeam": [
                {"role":"TOP","championName":"모데카이저","riotId":"Red1#KR1","hasFlash":true,"hasSmite":false,"hasInspirationTree":false},
                {"role":"JG","championName":"자헨","riotId":"Red2#KR1","hasFlash":true,"hasSmite":true,"hasInspirationTree":true},
                {"role":"MID","championName":"빅토르","riotId":"Red3#KR1","hasFlash":true,"hasSmite":false,"hasInspirationTree":false},
                {"role":"BOT","championName":"카이사","riotId":"Red4#KR1","hasFlash":true,"hasSmite":false,"hasInspirationTree":true},
                {"role":"SUP","championName":"샤코","riotId":"Red5#KR1","hasFlash":false,"hasSmite":false,"hasInspirationTree":false}
              ]
            }
            ```
        """.trimIndent()

        val client = GeminiVisionClient()
        val result = client.parseLoadingJson(json, "gemini-3.8-flash", champs)

        assertEquals("Yunara", result.blueTeam[3].champion?.id)
        assertEquals("Zaahen", result.redTeam[1].champion?.id)
        assertTrue(result.redTeam[1].hasSmite)
        assertTrue(result.redTeam[1].hasInspirationTree)
        assertFalse(result.redTeam[0].hasInspirationTree)
        assertFalse(result.redTeam[4].hasFlash)
        assertEquals("", SettingsStore.DEFAULT_RIOT_API_KEY)
    }

    @Test
    fun jungleTrackerStopsAfterFirstClearBriefing() {
        val champs = loadBundledChampions()
        val leeSin = champs.first { it.id == "LeeSin" }
        val karthus = champs.first { it.id == "Karthus" }

        // Top-side start remains active during 1st-clear windows
        val activeFirstClear = JungleTrackerEngine.evaluate(
            champion = leeSin,
            ourTeamSide = TeamSide.BLUE,
            startSide = EnemyStartSide.TOP_SIDE,
            gameTimeSec = 175
        )
        assertFalse(activeFirstClear.isFirstClearDone)

        // Past 1st clear / initial briefing (formerly 2nd clear & Lv6 windows) -> stays SAFE & stops
        for (sec in listOf(220, 260, 340, 500)) {
            val doneState = JungleTrackerEngine.evaluate(
                champion = leeSin,
                ourTeamSide = TeamSide.BLUE,
                startSide = EnemyStartSide.TOP_SIDE,
                gameTimeSec = sec
            )
            assertTrue("Expected isFirstClearDone=true at t=$sec", doneState.isFirstClearDone)
            assertEquals(GankAlertLevel.SAFE, doneState.alertLevel)
            assertNull(doneState.secondsUntilDanger)
            assertEquals("첫 동선 브리핑 완료", doneState.statusHeadline)
            assertTrue(doneState.pathPoints.isEmpty())
            assertFalse(doneState.botDangerHighlight)
        }

        // Bot-side start ends right after 1st full clear finish (+10s buffer)
        val finishSec = JungleDatabase.getProfile(karthus).fullClearFinishSec
        val beforeBotEnd = JungleTrackerEngine.evaluate(
            champion = karthus,
            ourTeamSide = TeamSide.BLUE,
            startSide = EnemyStartSide.BOT_SIDE,
            gameTimeSec = finishSec
        )
        assertFalse(beforeBotEnd.isFirstClearDone)

        val afterBotEnd = JungleTrackerEngine.evaluate(
            champion = karthus,
            ourTeamSide = TeamSide.BLUE,
            startSide = EnemyStartSide.BOT_SIDE,
            gameTimeSec = finishSec + 11
        )
        assertTrue(afterBotEnd.isFirstClearDone)
        assertEquals(GankAlertLevel.SAFE, afterBotEnd.alertLevel)
        assertNull(afterBotEnd.secondsUntilDanger)
        assertTrue(afterBotEnd.pathPoints.isEmpty())
    }

    @Test
    fun fastKoreanCalloutAndGeminiThinkingPartParsingWorkReliably() {
        val detector = AdaptiveSpeechDetector()
        fun frameWithRms(amp: Short): ShortArray = ShortArray(AdaptiveSpeechDetector.FRAME_SIZE) { i ->
            if (i % 2 == 0) amp else (-amp).toShort()
        }

        // Steady PC방 noise floor
        repeat(40) { assertNull(detector.processFrame(frameWithRms(600))) }
        // Fast 4-syllable Korean callout ("정글 노플") with ~240ms voiced frames & brief consonant dip
        var captured: com.duorank.gankflashtimer.domain.CompletedUtterance? = null
        repeat(7) { detector.processFrame(frameWithRms(2400))?.let { captured = it } }
        repeat(2) { detector.processFrame(frameWithRms(750))?.let { captured = it } } // consonant dip
        repeat(5) { detector.processFrame(frameWithRms(2200))?.let { captured = it } }
        assertTrue(detector.isSpeaking)
        // Quiet tail triggers end
        repeat(20) { detector.processFrame(frameWithRms(500))?.let { captured = it } }
        assertNotNull("Expected fast '정글 노플' (~240ms voiced) to be captured", captured)
        assertFalse(detector.lastDropWasTooShort)

        // Thinking-part JSON extraction skips {"thought":true}
        val audioClient = GeminiAudioCommandClient()
        val rawApiJson = """
            {
              "candidates": [{
                "content": {
                  "parts": [
                    {"thought": true, "text": "Analyzing Korean audio clip..."},
                    {"text": "```json\n{\"heard\":\"정글 노플\",\"commands\":[{\"role\":\"정글\",\"action\":\"NO_FLASH\"}]}\n```"}
                  ]
                }
              }]
            }
        """.trimIndent()
        val extracted = audioClient.extractResponseText(rawApiJson)
        val champs = loadBundledChampions()
        fun slot(role: EnemyRole, id: String) = EnemySlot(role = role, champion = champs.first { it.id == id })
        val enemies = listOf(
            slot(EnemyRole.TOP, "Mordekaiser"),
            slot(EnemyRole.JG, "LeeSin"),
            slot(EnemyRole.MID, "Ahri"),
            slot(EnemyRole.BOT, "Ezreal"),
            slot(EnemyRole.SUP, "Thresh")
        )
        val parsed = audioClient.parseAudioCommandJson(extracted, enemies, modelUsed = "gemini-2.5-flash")
        assertEquals("정글 노플", parsed.heardText)
        assertEquals(listOf(EnemyRole.JG), parsed.commands.map { it.role })
        assertEquals(listOf(VoiceAction.FLASH_DOWN), parsed.commands.map { it.action })

        // Plain-text non-JSON fallback
        val plainParsed = audioClient.parseAudioCommandJson("정글 노플", enemies)
        assertEquals(listOf(EnemyRole.JG), plainParsed.commands.map { it.role })

        // Quiet desk-distance PCM normalization (peak 2000 -> amplified up toward 12000 within 6x cap without overflow)
        val quiet = shortArrayOf(0, 2000, -2000, 1000)
        val boosted = audioClient.normalizePcm16(quiet)
        assertTrue("Expected boosted peak >= 10000, got ${boosted[1]}", boosted[1] >= 10000)
        assertEquals((-boosted[1]).toShort(), boosted[2])
    }

    @Test
    fun googleErrorMessageParserExtractsReadableBillingReason() {
        val raw402 = """
            {
              "error": {
                "code": 402,
                "message": "Your project spend limit has been reached.",
                "status": "FAILED_PRECONDITION"
              }
            }
        """.trimIndent()
        val msg = GeminiVisionClient().extractGoogleErrorMessage(raw402)
        assertTrue(msg.contains("Your project spend limit has been reached."))
        assertTrue(msg.contains("FAILED_PRECONDITION"))
    }

    @Test
    fun ultimateCooldownDataMathAndVoiceCommandsVerify() {
        val champs = loadBundledChampions()
        assertEquals(173, champs.size)
        assertTrue(champs.all { it.ultCd.size == 3 && it.ultCd.all { cd -> cd > 0 } && it.ultNameKo.isNotBlank() })

        val leeSin = champs.first { it.id == "LeeSin" }
        val karthus = champs.first { it.id == "Karthus" }
        val tahmKench = champs.first { it.id == "TahmKench" }
        val zaahen = champs.first { it.id == "Zaahen" }

        assertEquals(listOf(110, 85, 60), leeSin.ultCd)
        assertEquals(listOf(200, 180, 160), karthus.ultCd)
        assertEquals(listOf(120, 100, 80), tahmKench.ultCd)
        assertEquals(listOf(110, 95, 80), zaahen.ultCd)

        // Ult rank scales by game clock (JG R1 before 19:30, R2 at 22:00, R3 at 31:00)
        assertEquals(110, FlashCalculator.effectiveUltCooldownSec(leeSin, EnemyRole.JG, gameTimeSec = 600, hasLucidityBoots = false))
        assertEquals(85, FlashCalculator.effectiveUltCooldownSec(leeSin, EnemyRole.JG, gameTimeSec = 1320, hasLucidityBoots = false))
        assertEquals(60, FlashCalculator.effectiveUltCooldownSec(leeSin, EnemyRole.JG, gameTimeSec = 1860, hasLucidityBoots = false))

        // Lucidity Boots (+10 AH) and Ultimate Hunter reduce Ult cooldown (110 / 1.10 = 100; 110 / (1 + (10 + 16)/100) = 87)
        assertEquals(100, FlashCalculator.effectiveUltCooldownSec(leeSin, EnemyRole.JG, gameTimeSec = 600, hasLucidityBoots = true))
        assertEquals(87, FlashCalculator.effectiveUltCooldownSec(leeSin, EnemyRole.JG, gameTimeSec = 600, hasLucidityBoots = true, hasUltimateHunter = true))

        // Cosmic Insight affects Flash ONLY, never Ult
        assertEquals(110, FlashCalculator.effectiveUltCooldownSec(leeSin, EnemyRole.JG, gameTimeSec = 600, hasLucidityBoots = false, rankOverride = 1))

        fun slot(role: EnemyRole, champ: Champion, ultEventId: Long = 0L, ultCastElapsedMs: Long? = null) =
            EnemySlot(role = role, champion = champ, ultEventId = ultEventId, ultCastElapsedMs = ultCastElapsedMs)

        val ahri = champs.first { it.id == "Ahri" }
        val ezreal = champs.first { it.id == "Ezreal" }
        val thresh = champs.first { it.id == "Thresh" }
        val mord = champs.first { it.id == "Mordekaiser" }
        val enemies = listOf(
            slot(EnemyRole.TOP, mord),
            slot(EnemyRole.JG, leeSin),
            slot(EnemyRole.MID, ahri),
            slot(EnemyRole.BOT, ezreal),
            slot(EnemyRole.SUP, thresh)
        )

        // Ultimate voice commands ("XX 노궁", "XX 궁 없어", "녹음" STT mishearing, multi-role, multi-clause, cancel)
        val jgUlt = VoiceCommandParser.parse(listOf("정글 노궁"), enemies)
        assertEquals(listOf(EnemyRole.JG to VoiceAction.ULT_DOWN), jgUlt.map { it.role to it.action })

        val leeUlt = VoiceCommandParser.parse(listOf("리신 궁 없어"), enemies)
        assertEquals(listOf(EnemyRole.JG to VoiceAction.ULT_DOWN), leeUlt.map { it.role to it.action })

        val jgUltVariant = VoiceCommandParser.parse(listOf("정글 궁 빠짐"), enemies)
        assertEquals(listOf(EnemyRole.JG to VoiceAction.ULT_DOWN), jgUltVariant.map { it.role to it.action })

        val duoUlt = VoiceCommandParser.parse(listOf("원딜 서폿 노궁"), enemies)
        assertEquals(
            listOf(EnemyRole.BOT to VoiceAction.ULT_DOWN, EnemyRole.SUP to VoiceAction.ULT_DOWN),
            duoUlt.map { it.role to it.action }
        )

        val bothOnBot = VoiceCommandParser.parse(listOf("원딜 노플 노궁"), enemies)
        assertEquals(
            listOf(EnemyRole.BOT to VoiceAction.FLASH_DOWN, EnemyRole.BOT to VoiceAction.ULT_DOWN),
            bothOnBot.map { it.role to it.action }
        )

        val multiClause = VoiceCommandParser.parse(listOf("정글 노플 미드 노궁"), enemies)
        assertEquals(
            listOf(EnemyRole.JG to VoiceAction.FLASH_DOWN, EnemyRole.MID to VoiceAction.ULT_DOWN),
            multiClause.map { it.role to it.action }
        )

        val midCancel = VoiceCommandParser.parse(listOf("미드 온궁"), enemies)
        assertEquals(listOf(EnemyRole.MID to VoiceAction.ULT_UP), midCancel.map { it.role to it.action })

        // Gemini JSON parsing for ULT_DOWN + ULT_UP
        val audioClient = GeminiAudioCommandClient()
        val parsedJson = audioClient.parseAudioCommandJson(
            """{"heard":"정글 노플 미드 노궁","commands":[{"role":"JG","action":"FLASH_DOWN"},{"role":"MID","action":"ULT_DOWN"}]}""",
            enemies
        )
        assertEquals(
            listOf(EnemyRole.JG to VoiceAction.FLASH_DOWN, EnemyRole.MID to VoiceAction.ULT_DOWN),
            parsedJson.commands.map { it.role to it.action }
        )

        // Coalesced Ult UP voice batcher ("미드, 정글 궁 돌았습니다.")
        val activeUltEnemies = listOf(
            slot(EnemyRole.JG, leeSin, ultEventId = 10L, ultCastElapsedMs = 1000L),
            slot(EnemyRole.MID, ahri, ultEventId = 11L, ultCastElapsedMs = 1000L)
        )
        val announcedUlt = mutableMapOf<EnemyRole, Long>()
        val ultEvent = FlashVoiceBatcher.evaluateUltUp(
            enemies = activeUltEnemies,
            remainingUltByRole = mapOf(EnemyRole.JG to 0, EnemyRole.MID to 4),
            announcedUltUpEventIds = announcedUlt
        )
        assertNotNull(ultEvent)
        assertEquals(FlashVoiceType.ULT_UP, ultEvent!!.type)
        assertEquals("정글, 미드 궁 돌았습니다.", ultEvent.textKo)
        assertEquals(10L, announcedUlt[EnemyRole.JG])
        assertEquals(11L, announcedUlt[EnemyRole.MID])
    }

    @Test
    fun objectiveTimersVoiceParsingAndBriefingsWorkSafely() {
        val enemies = listOf(EnemySlot(role = EnemyRole.JG, champion = null))

        // Confirmed Dragon & Baron voice commands
        val enemyDragon = VoiceCommandParser.parse(listOf("상대 용 먹었네"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_DRAGON_ENEMY), enemyDragon.map { it.action })

        val allyFirstDragon = VoiceCommandParser.parse(listOf("우리 1용이네"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_DRAGON_ALLY), allyFirstDragon.map { it.action })
        assertEquals(1, allyFirstDragon.first().objectiveCount)

        val enemySecondDragon = VoiceCommandParser.parse(listOf("상대 2용 먹었어"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_DRAGON_ENEMY), enemySecondDragon.map { it.action })
        assertEquals(2, enemySecondDragon.first().objectiveCount)

        val dragonStolen = VoiceCommandParser.parse(listOf("용 뺏겼네"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_DRAGON_ENEMY), dragonStolen.map { it.action })

        val enemySoul = VoiceCommandParser.parse(listOf("상대 영혼 먹었네"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_DRAGON_ENEMY), enemySoul.map { it.action })
        assertEquals(4, enemySoul.first().objectiveCount)

        val allyElder = VoiceCommandParser.parse(listOf("우리 장로 잡았어"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_DRAGON_ALLY), allyElder.map { it.action })

        val allyBaron = VoiceCommandParser.parse(listOf("우리 바론 먹었네"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_BARON_ALLY), allyBaron.map { it.action })

        val enemyBaron = VoiceCommandParser.parse(listOf("상대 바론 먹었어"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_BARON_ENEMY), enemyBaron.map { it.action })

        val cancelDragon = VoiceCommandParser.parse(listOf("용 취소"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_DRAGON_CANCEL), cancelDragon.map { it.action })

        val cancelBaron = VoiceCommandParser.parse(listOf("바론 취소"), enemies)
        assertEquals(listOf(VoiceAction.OBJ_BARON_CANCEL), cancelBaron.map { it.action })

        // Speculative / uncertain / ongoing / question objective speech MUST be rejected
        val speculativePhrases = listOf(
            "상대 용 먹은거 같은데",
            "용 먹은 것 같아",
            "용 먹었나?",
            "상대 3용이라 막아야 돼",
            "용 치자",
            "바론 먹는 중",
            "바론 먹었을 수도",
            "유용하게 쓰자"
        )
        for (phrase in speculativePhrases) {
            val parsed = VoiceCommandParser.parse(listOf(phrase), enemies)
            assertTrue("Speculative phrase should be ignored: $phrase -> $parsed", parsed.isEmpty())
        }

        // Gemini JSON speculative safety double-check
        val audioClient = GeminiAudioCommandClient()
        val halluSpec = audioClient.parseAudioCommandJson(
            """{"heard":"상대 용 먹은거 같은데","commands":[{"role":"OBJECTIVE","action":"OBJ_DRAGON_ENEMY"}]}""",
            enemies
        )
        assertTrue(halluSpec.commands.isEmpty())

        val validJsonObj = audioClient.parseAudioCommandJson(
            """{"heard":"우리 2용이네","commands":[{"role":"OBJECTIVE","action":"OBJ_DRAGON_ALLY","count":2}]}""",
            enemies
        )
        assertEquals(listOf(VoiceAction.OBJ_DRAGON_ALLY), validJsonObj.commands.map { it.action })
        assertEquals(2, validJsonObj.commands.first().objectiveCount)

        // ObjectiveTracker: initial 90s / 30s & respawn 90s / 30s + Elder 6:00 phase
        val fired = mutableSetOf<String>()
        val initObj = ObjectiveState()
        val at330 = ObjectiveTracker.evaluateBriefingsToSpeak(
            state = initObj,
            gameTimeSec = 210, // 3:30 -> 90s before 5:00 Dragon
            isGameClockRunning = true,
            nowElapsedMs = 0L,
            alreadyFiredKeys = fired
        )
        assertEquals(listOf(VoiceLine.DRAGON_90), at330.map { it.voiceLine })
        at330.forEach { fired.add(it.key) }

        val at330Repeat = ObjectiveTracker.evaluateBriefingsToSpeak(
            state = initObj,
            gameTimeSec = 211,
            isGameClockRunning = true,
            nowElapsedMs = 0L,
            alreadyFiredKeys = fired
        )
        assertTrue(at330Repeat.isEmpty())

        val at1830Baron = ObjectiveTracker.evaluateBriefingsToSpeak(
            state = initObj,
            gameTimeSec = 1110, // 18:30 -> 90s before 20:00 Baron
            isGameClockRunning = true,
            nowElapsedMs = 0L,
            alreadyFiredKeys = fired
        )
        assertEquals(listOf(VoiceLine.BARON_90), at1830Baron.map { it.voiceLine })

        val elderRespawn = ObjectiveState(
            allyDragonCount = 4,
            enemyDragonCount = 2,
            isElderPhase = true,
            dragonDownElapsedMs = 10_000L,
            dragonDownGameSec = 1500,
            dragonEventId = 5L
        )
        assertEquals(1860, ObjectiveTracker.returnDragonGameSec(elderRespawn))
        assertEquals(330, ObjectiveTracker.remainingDragonSec(elderRespawn, 40_000L))
        val elder30 = ObjectiveTracker.evaluateBriefingsToSpeak(
            state = elderRespawn,
            gameTimeSec = 1830,
            isGameClockRunning = false,
            nowElapsedMs = 10_000L + 330_000L, // 30s left on Elder
            alreadyFiredKeys = fired
        )
        assertEquals(listOf(VoiceLine.ELDER_30), elder30.map { it.voiceLine })
    }

    @Test
    fun voiceRecordingStoreSavesUpdatesPrunesAndSanitizesNames() {
        val tempDir = java.nio.file.Files.createTempDirectory("voice_rec_test").toFile()
        try {
            val store = VoiceRecordingStore(baseDir = tempDir, maxEntries = 2)
            val samples1 = ShortArray(1600) { if (it % 2 == 0) 2000 else -2000 } // 100ms, peak 2000, rms 2000
            val e1 = store.saveRawWav(samples1, sampleRate = 16000, createdAtMs = 1_700_000_001_000L)
            assertEquals(100L, e1.durationMs)
            assertEquals(2000, e1.peakAmp)
            assertEquals(2000, e1.rms)

            val wavFile1 = File(e1.filePath)
            assertTrue(wavFile1.exists())
            val wavBytes = wavFile1.readBytes()
            assertEquals(44 + samples1.size * 2, wavBytes.size)
            assertEquals("RIFF", String(wavBytes, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(wavBytes, 8, 4, Charsets.US_ASCII))

            val updated = store.updateResult(
                id = e1.id,
                heardText = "정글 노플/테스트",
                resultSummary = "정글 노플",
                wasTriggered = true,
                isError = false
            )
            assertNotNull(updated)
            assertTrue(updated!!.wasTriggered)
            val exportName = store.buildExportDisplayName(updated)
            assertTrue(exportName.endsWith(".wav"))
            assertTrue(exportName.contains("_발동_"))
            assertFalse(exportName.contains('/'))

            // Add 2 more entries to verify pruning keeps only newest 2 files
            val e2 = store.saveRawWav(samples1, sampleRate = 16000, createdAtMs = 1_700_000_002_000L)
            val e3 = store.saveRawWav(samples1, sampleRate = 16000, createdAtMs = 1_700_000_003_000L)
            val listed = store.listEntries()
            assertEquals(listOf(e3.id, e2.id), listed.map { it.id })
            assertFalse(wavFile1.exists())

            store.clearAll()
            assertTrue(store.listEntries().isEmpty())
            assertFalse(File(e3.filePath).exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun blindSttJsonParsingAndNoiseVibrationGateRejectRealFalsePositives() {
        val champs = loadBundledChampions()
        fun slot(role: EnemyRole, id: String) = EnemySlot(role = role, champion = champs.first { it.id == id })
        val enemies = listOf(
            slot(EnemyRole.TOP, "Sion"),
            slot(EnemyRole.JG, "LeeSin"),
            slot(EnemyRole.MID, "Ahri"),
            slot(EnemyRole.BOT, "Lucian"),
            slot(EnemyRole.SUP, "Leona")
        )
        val audioClient = GeminiAudioCommandClient()

        // 1. Blind/Glossary STT format: non-speech & non-clear_speech audio_type MUST return empty
        val noSpeech = audioClient.parseAudioCommandJson("""{"speech":false,"text":""}""", enemies)
        assertTrue(noSpeech.commands.isEmpty())
        assertEquals("", noSpeech.heardText)

        val clicksSfx = audioClient.parseAudioCommandJson("""{"audio_type":"clicks_or_sfx","text":"정글 노플"}""", enemies)
        assertTrue("Expected clicks_or_sfx to reject leaked text", clicksSfx.commands.isEmpty())

        val noiseOnly = audioClient.parseAudioCommandJson("""{"audio_type":"noise_only","text":""}""", enemies)
        assertTrue(noiseOnly.commands.isEmpty())

        // 2. Clear speech Korean transcriptions + balanced phonetic variants parse cleanly via VoiceCommandParser
        val jgCall = audioClient.parseAudioCommandJson("""{"audio_type":"clear_speech","text":"정글 노플"}""", enemies)
        assertEquals(listOf(EnemyRole.JG to VoiceAction.FLASH_DOWN), jgCall.commands.map { it.role to it.action })

        val botLoCall = audioClient.parseAudioCommandJson("""{"audio_type":"clear_speech","text":"원딜 로플"}""", enemies)
        assertEquals(listOf(EnemyRole.BOT to VoiceAction.FLASH_DOWN), botLoCall.commands.map { it.role to it.action })

        val midUltGon = audioClient.parseAudioCommandJson("""{"audio_type":"clear_speech","text":"미드 노공"}""", enemies)
        assertEquals(listOf(EnemyRole.MID to VoiceAction.ULT_DOWN), midUltGon.commands.map { it.role to it.action })

        val leonaCall = audioClient.parseAudioCommandJson("""{"speech":true,"text":"레오나 노플"}""", enemies)
        assertEquals(listOf(EnemyRole.SUP to VoiceAction.FLASH_DOWN), leonaCall.commands.map { it.role to it.action })

        val lucianCall = audioClient.parseAudioCommandJson("""{"speech":true,"text":"루시 노플"}""", enemies)
        assertEquals(listOf(EnemyRole.BOT to VoiceAction.FLASH_DOWN), lucianCall.commands.map { it.role to it.action })

        // 3. Real ignored phrases from user's 103-clip audit must NEVER fire Flash/Ult/Objective commands
        val realIgnoredTranscripts = listOf(
            "아 그래?",
            "플 쓸 거면 사이온한테 쓰지",
            "플 안 빠졌잖아 씨발 찍었잖아",
            "곧 용 나와서 용",
            "아 이 새끼 탑 플래시는"
        )
        for (phrase in realIgnoredTranscripts) {
            val res = audioClient.parseAudioCommandJson("""{"speech":true,"text":"$phrase"}""", enemies)
            assertTrue("Expected ignored real transcript to produce empty commands: $phrase -> ${res.commands}", res.commands.isEmpty())
        }

        // 4. AdaptiveSpeechDetector rejects steady ambient hiss (~600 RMS) and 250Hz vibration motor hum (ZCR ~0.031)
        val detector = AdaptiveSpeechDetector()
        fun frameHiss(amp: Short) = ShortArray(AdaptiveSpeechDetector.FRAME_SIZE) { i ->
            if (i % 2 == 0) amp else (-amp).toShort()
        }
        repeat(60) {
            assertNull(detector.processFrame(frameHiss(600)))
        }
        assertFalse(detector.isSpeaking)

        // 250Hz sine wave at amplitude 2800 (RMS ~1980, ZCR ~0.031 < 0.045) simulating phone vibration motor hum
        var sampleIdx = 0
        var motorCaptured: com.duorank.gankflashtimer.domain.CompletedUtterance? = null
        repeat(25) {
            val frame = ShortArray(AdaptiveSpeechDetector.FRAME_SIZE) {
                val v = (kotlin.math.sin(2.0 * Math.PI * 250.0 * sampleIdx / 16000.0) * 2800.0).toInt().toShort()
                sampleIdx++
                v
            }
            detector.processFrame(frame)?.let { motorCaptured = it }
        }
        repeat(25) {
            detector.processFrame(frameHiss(400))?.let { motorCaptured = it }
        }
        assertNull("Pure 250Hz vibration motor hum (low ZCR) must be rejected by post-capture gate", motorCaptured)

        // 5. VoiceSensitivity.HIGH captures soft speech (RMS 1000 over 350 floor) while STRICT rejects it
        val softDetectorHigh = AdaptiveSpeechDetector()
        val softDetectorStrict = AdaptiveSpeechDetector()
        repeat(40) {
            softDetectorHigh.processFrame(frameHiss(350), VoiceSensitivity.HIGH)
            softDetectorStrict.processFrame(frameHiss(350), VoiceSensitivity.STRICT)
        }
        var capturedHigh: com.duorank.gankflashtimer.domain.CompletedUtterance? = null
        var capturedStrict: com.duorank.gankflashtimer.domain.CompletedUtterance? = null
        repeat(15) {
            softDetectorHigh.processFrame(frameHiss(1000), VoiceSensitivity.HIGH)?.let { capturedHigh = it }
            softDetectorStrict.processFrame(frameHiss(1000), VoiceSensitivity.STRICT)?.let { capturedStrict = it }
        }
        repeat(22) {
            softDetectorHigh.processFrame(frameHiss(300), VoiceSensitivity.HIGH)?.let { capturedHigh = it }
            softDetectorStrict.processFrame(frameHiss(300), VoiceSensitivity.STRICT)?.let { capturedStrict = it }
        }
        assertNotNull("Expected VoiceSensitivity.HIGH to capture softer speech (RMS 1000)", capturedHigh)
        assertNull("Expected VoiceSensitivity.STRICT to reject softer speech (RMS 1000)", capturedStrict)
    }
}
