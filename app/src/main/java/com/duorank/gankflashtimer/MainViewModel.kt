package com.duorank.gankflashtimer

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.duorank.gankflashtimer.data.AppSettings
import com.duorank.gankflashtimer.data.AppUpdateClient
import com.duorank.gankflashtimer.data.ChampionRepository
import com.duorank.gankflashtimer.data.DuoSyncClient
import com.duorank.gankflashtimer.data.GeminiAudioCommandClient
import com.duorank.gankflashtimer.data.GeminiQuotaOrBillingException
import com.duorank.gankflashtimer.data.GeminiTtsClient
import com.duorank.gankflashtimer.data.GeminiVisionClient
import com.duorank.gankflashtimer.data.LoadingScanResult
import com.duorank.gankflashtimer.data.LiveMatchProbeResult
import com.duorank.gankflashtimer.data.LiveMatchResult
import com.duorank.gankflashtimer.data.LolPsTierClient
import com.duorank.gankflashtimer.data.RiotApiAuthException
import com.duorank.gankflashtimer.data.RiotRateLimitException
import com.duorank.gankflashtimer.data.RiotSpectatorClient
import com.duorank.gankflashtimer.data.ScannedPlayer
import com.duorank.gankflashtimer.data.SettingsStore
import com.duorank.gankflashtimer.data.VoiceRecordingEntry
import com.duorank.gankflashtimer.data.VoiceRecordingStore
import com.duorank.gankflashtimer.domain.AlertMode
import com.duorank.gankflashtimer.domain.AppReleaseInfo
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.ChampionTierGroup
import com.duorank.gankflashtimer.domain.ChampionTierSnapshot
import com.duorank.gankflashtimer.domain.ChampionTierSorter
import com.duorank.gankflashtimer.domain.ClearMilestone
import com.duorank.gankflashtimer.domain.CosmicSource
import com.duorank.gankflashtimer.domain.DuoConnectionState
import com.duorank.gankflashtimer.domain.DuoMemberRole
import com.duorank.gankflashtimer.domain.DuoRoomSnapshot
import com.duorank.gankflashtimer.domain.DuoSyncPolicy
import com.duorank.gankflashtimer.domain.DuoUiState
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.EnemySlot
import com.duorank.gankflashtimer.domain.EnemyStartSide
import com.duorank.gankflashtimer.domain.FlashCalculator
import com.duorank.gankflashtimer.domain.FlashVoiceBatcher
import com.duorank.gankflashtimer.domain.FlashVoiceEvent
import com.duorank.gankflashtimer.domain.FlashVoiceType
import com.duorank.gankflashtimer.domain.GankAlertLevel
import com.duorank.gankflashtimer.domain.JungleDatabase
import com.duorank.gankflashtimer.domain.JungleTrackerEngine
import com.duorank.gankflashtimer.domain.JungleTrackerState
import com.duorank.gankflashtimer.domain.KoreanSearch
import com.duorank.gankflashtimer.domain.MatchAutoSyncPolicy
import com.duorank.gankflashtimer.domain.ObjectiveBriefingMatch
import com.duorank.gankflashtimer.domain.ObjectiveState
import com.duorank.gankflashtimer.domain.ObjectiveTeam
import com.duorank.gankflashtimer.domain.ObjectiveTracker
import com.duorank.gankflashtimer.domain.ParsedVoiceCommand
import com.duorank.gankflashtimer.domain.RiotAccountProfiles
import com.duorank.gankflashtimer.domain.RiotKeyExtractor
import com.duorank.gankflashtimer.domain.SightedZone
import com.duorank.gankflashtimer.domain.TeamSide
import com.duorank.gankflashtimer.domain.VoiceAction
import com.duorank.gankflashtimer.domain.VoiceCommandParser
import com.duorank.gankflashtimer.domain.VoiceLine
import com.duorank.gankflashtimer.domain.VoiceSensitivity
import com.duorank.gankflashtimer.domain.VoiceTone
import com.duorank.gankflashtimer.ui.AlertController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class AppScreen {
    SETUP,
    IN_GAME
}

enum class ChampionFilter {
    JUNGLE_PICKS,
    ALL
}

data class MainUiState(
    val screen: AppScreen = AppScreen.SETUP,
    val allChampions: List<Champion> = emptyList(),
    val searchQuery: String = "",
    val championFilter: ChampionFilter = ChampionFilter.JUNGLE_PICKS,
    val settings: AppSettings = AppSettings(),

    // Game & Enemy State
    val ourTeamSide: TeamSide = TeamSide.BLUE,
    val enemies: List<EnemySlot> = EnemyRole.entries.map { EnemySlot(role = it) },
    val lastScanResult: LoadingScanResult? = null,
    val enemyStartSide: EnemyStartSide = EnemyStartSide.UNKNOWN,
    val sightedZone: SightedZone = SightedZone.NONE,
    val sightedAtGameSec: Int = 0,

    // Scan / Sync Status
    val isScanning: Boolean = false,
    val scanStatusBanner: String? = null,
    val scanErrorBanner: String? = null,

    // Clock & Live Timers
    val gameTimeSec: Int = 0,
    val isGameClockRunning: Boolean = false,
    val nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    val trackerState: JungleTrackerState = JungleTrackerEngine.evaluate(
        champion = null,
        ourTeamSide = TeamSide.BLUE,
        startSide = EnemyStartSide.UNKNOWN,
        gameTimeSec = 0
    ),
    val objectives: ObjectiveState = ObjectiveState(),

    // Settings verification feedback
    val isTestingGemini: Boolean = false,
    val geminiTestStatus: String? = null,
    val isTestingRiot: Boolean = false,
    val riotTestStatus: String? = null,
    val isWaitingRiotActivation: Boolean = false,
    val riotActivationElapsedSec: Int = 0,
    val isRiotKeyExpiredError: Boolean = false,
    val isAutoWatchActive: Boolean = false,

    // LOL.PS live tier ranking cache
    val tierSnapshot: ChampionTierSnapshot = ChampionTierSnapshot(),
    val isRefreshingTierList: Boolean = false,

    // Voice Command & TTS Generation State
    val isVoiceListening: Boolean = false,
    val isVoiceSpeechActive: Boolean = false,
    val isAnalyzingVoice: Boolean = false,
    val lastVoiceFeedback: String? = null,
    val isVoiceFeedbackError: Boolean = false,
    val forceLocalVoiceFallback: Boolean = false,
    val isGeneratingVoices: Boolean = false,
    val voiceGenStatus: String? = null,
    val voiceRecordings: List<VoiceRecordingEntry> = emptyList(),

    // In-app GitHub Releases Auto-Update State
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: AppReleaseInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val updateDownloadProgress: Int = 0,
    val updateStatusMessage: String? = null,
    val readyToInstallApkPath: String? = null,

    // Firebase RTDB Duo Real-time Sync State
    val duoState: DuoUiState = DuoUiState()
) {
    val enemyJungler: Champion?
        get() = enemies.firstOrNull { it.role == EnemyRole.JG }?.champion

    val filteredChampions: List<Champion>
        get() = ChampionTierSorter.filterAndSort(
            allChampions = allChampions,
            jungleOnly = true,
            searchQuery = searchQuery,
            snapshot = tierSnapshot
        )

    val tierGroups: List<ChampionTierGroup>
        get() = ChampionTierSorter.buildTierGroups(
            allChampions = allChampions,
            jungleOnly = true,
            searchQuery = searchQuery,
            snapshot = tierSnapshot
        )

    val shouldKeepScreenOn: Boolean
        get() = screen == AppScreen.IN_GAME ||
            isGameClockRunning ||
            enemies.any { it.isFlashOnCooldown || it.isUltOnCooldown }

    val lookupRiotId: String?
        get() = settings.myRiotId.takeIf { it.isNotBlank() }
            ?: enemies.firstNotNullOfOrNull { it.riotId?.takeIf { id -> id.isNotBlank() } }
            ?: lastScanResult?.let { scan ->
                (scan.blueTeam + scan.redTeam).firstOrNull { it.riotId.isNotBlank() }?.riotId
            }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val geminiClient = GeminiVisionClient()
    private val geminiTtsClient = GeminiTtsClient()
    private val geminiAudioClient = GeminiAudioCommandClient()
    private val riotClient = RiotSpectatorClient()
    private val lolPsTierClient = LolPsTierClient()
    private val appUpdateClient = AppUpdateClient()
    private val alertController = AlertController(application)
    private val voiceRecordingStore = VoiceRecordingStore(application)
    private val duoSyncClient = DuoSyncClient()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    // Monotonic anchor for zero-drift game clock
    private var gameClockBaseSec: Int = 0
    private var gameClockAnchorElapsedMs: Long = 0L
    private var lastAlertLevel: GankAlertLevel = GankAlertLevel.SAFE
    private val firedMilestones = mutableSetOf<ClearMilestone>()
    private val firedObjectiveBriefings = mutableSetOf<String>()
    private val announced30sEventIds = mutableMapOf<EnemyRole, Long>()
    private val announcedUpEventIds = mutableMapOf<EnemyRole, Long>()
    private val announcedUltUpEventIds = mutableMapOf<EnemyRole, Long>()
    private val prefetchingKeys = mutableSetOf<String>()
    private var nextFlashEventId: Long = 1L
    private var nextUltEventId: Long = 1L
    private var nextDragonEventId: Long = 1L
    private var nextBaronEventId: Long = 1L
    private val lastVoiceTriggerAtMs = mutableMapOf<Pair<EnemyRole, VoiceAction>, Long>()
    private var voiceFeedbackSetAtMs: Long = 0L
    private var inFlightVoiceAnalyses: Int = 0
    private var riotActivationJob: Job? = null
    private var tierRefreshJob: Job? = null

    // Riot Spectator-v5 automatic match lifecycle sync state
    private var isAppInForeground: Boolean = true
    private var autoSyncJob: Job? = null
    private var activeGameId: Long? = null
    private var activeGameBoundAtElapsedMs: Long = 0L
    private var dismissedGameId: Long? = null
    private var hasClockAutoSynced: Boolean = false
    private var isClockManuallyAdjusted: Boolean = false
    private var loadingClockSyncAttempts: Int = 0
    private var consecutiveNotFoundCount: Int = 0

    // Duo real-time sync guard & LWW watermarks
    private var isApplyingRemoteSync: Boolean = false
    private var localMatchResetNonce: Long = 0L
    private var lastRemoteResetNonce: Long = 0L
    private var lastRemoteMetaAt: Long = 0L
    private var lastRemoteClockAt: Long = 0L
    private var lastRemoteJungleAt: Long = 0L
    private var lastRemoteDragonAt: Long = 0L
    private var lastRemoteBaronAt: Long = 0L
    private var lastRemoteObjCountAt: Long = 0L
    private val lastRemoteFlashAt = mutableMapOf<EnemyRole, Long>()
    private val lastRemoteUltAt = mutableMapOf<EnemyRole, Long>()
    private val lastRemoteConfigAt = mutableMapOf<EnemyRole, Long>()

    fun isTtsSpeaking(): Boolean = alertController.isTtsSpeaking

    fun setOnTtsSpeakingChanged(listener: ((Boolean) -> Unit)?) {
        alertController.onSpeakingStateChanged = listener
    }

    init {
        val loadedSettings = settingsStore.load()
        val cachedTiers = settingsStore.loadTierSnapshot()
        val champs = runCatching { ChampionRepository.loadFromAssets(application) }.getOrDefault(emptyList())
        _uiState.update {
            it.copy(
                allChampions = champs,
                settings = loadedSettings,
                ourTeamSide = loadedSettings.teamSide,
                tierSnapshot = cachedTiers
            )
        }
        startTicker()
        refreshVoiceRecordings()
        if (cachedTiers.isStaleFor(System.currentTimeMillis(), loadedSettings.lolPsTierId, loadedSettings.lolPsVersionId)) {
            refreshTierList(force = false)
        }
        if (loadedSettings.geminiApiKey.isNotBlank()) {
            probeGeminiOnStartup(loadedSettings.geminiApiKey, loadedSettings.geminiModel)
        }
        if (loadedSettings.riotApiKey.isNotBlank()) {
            probeRiotKeyOnStartup(
                riotKey = loadedSettings.riotApiKey,
                platform = loadedSettings.riotPlatform,
                updatedAtMs = loadedSettings.riotKeyUpdatedAtMs
            )
        }
        checkForAppUpdate(manual = false)
        restartAutoSyncLoop()
    }

    private fun probeRiotKeyOnStartup(riotKey: String, platform: String, updatedAtMs: Long) {
        if (RiotKeyExtractor.isWithinPropagationWindow(updatedAtMs)) {
            _uiState.update {
                it.copy(
                    isWaitingRiotActivation = true,
                    riotTestStatus = "방금 갱신한 Riot 키 서버 반영 확인 중...",
                    scanStatusBanner = "방금 갱신한 Riot 키 서버 반영 확인 중..."
                )
            }
            startRiotKeyActivationWatch(riotKey, platform)
            return
        }
        viewModelScope.launch {
            val res = riotClient.verifyApiKey(riotKey, platform)
            val err = res.exceptionOrNull()
            if (err is RiotApiAuthException) {
                _uiState.update { cur ->
                    if (cur.settings.riotApiKey.trim() == riotKey.trim() &&
                        !cur.isWaitingRiotActivation &&
                        !cur.isScanning &&
                        cur.screen == AppScreen.SETUP
                    ) {
                        cur.copy(
                            isRiotKeyExpiredError = true,
                            isAutoWatchActive = false,
                            scanErrorBanner = "Riot API 키가 만료되었습니다. 아래 버튼으로 바로 갱신하세요.",
                            riotTestStatus = "Riot API 키가 만료되었습니다 (HTTP ${err.statusCode})."
                        )
                    } else {
                        cur
                    }
                }
                autoSyncJob?.cancel()
                autoSyncJob = null
            } else {
                restartAutoSyncLoop()
            }
        }
    }

    fun checkForAppUpdate(manual: Boolean = false) {
        val st = _uiState.value
        if (st.isCheckingUpdate || st.isDownloadingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateStatusMessage = if (manual) "최신 버전 확인 중..." else it.updateStatusMessage
                )
            }
            val result = appUpdateClient.checkLatestRelease(BuildConfig.VERSION_NAME)
            result.fold(
                onSuccess = { release ->
                    if (release != null) {
                        _uiState.update { cur ->
                            cur.copy(
                                isCheckingUpdate = false,
                                availableUpdate = release,
                                showUpdateDialog = cur.screen == AppScreen.SETUP,
                                updateStatusMessage = "새 버전 ${release.tagName} 업데이트 가능"
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isCheckingUpdate = false,
                                availableUpdate = null,
                                showUpdateDialog = false,
                                updateStatusMessage = if (manual) "최신 버전입니다 (v${BuildConfig.VERSION_NAME})" else null
                            )
                        }
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = if (manual) (e.message ?: "업데이트 확인 실패") else null
                        )
                    }
                }
            )
        }
    }

    fun openUpdateDialog() {
        if (_uiState.value.availableUpdate != null) {
            _uiState.update { it.copy(showUpdateDialog = true) }
        }
    }

    fun dismissUpdateDialog() {
        if (!_uiState.value.isDownloadingUpdate) {
            _uiState.update { it.copy(showUpdateDialog = false) }
        }
    }

    fun startUpdateDownloadAndInstall() {
        val release = _uiState.value.availableUpdate ?: return
        if (_uiState.value.isDownloadingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    updateDownloadProgress = 0,
                    updateStatusMessage = "${release.tagName} 다운로드 중... 0%",
                    readyToInstallApkPath = null
                )
            }
            val result = appUpdateClient.downloadApk(
                context = getApplication(),
                release = release
            ) { pct ->
                _uiState.update {
                    it.copy(
                        updateDownloadProgress = pct,
                        updateStatusMessage = "${release.tagName} 다운로드 중... $pct%"
                    )
                }
            }
            result.fold(
                onSuccess = { apkFile ->
                    _uiState.update {
                        it.copy(
                            isDownloadingUpdate = false,
                            updateDownloadProgress = 100,
                            showUpdateDialog = false,
                            updateStatusMessage = "다운로드 완료 · 설치 화면을 엽니다",
                            readyToInstallApkPath = apkFile.absolutePath
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isDownloadingUpdate = false,
                            updateStatusMessage = "다운로드 실패: ${e.message ?: "네트워크 오류"}"
                        )
                    }
                }
            )
        }
    }

    fun consumeReadyToInstallApk() {
        _uiState.update { it.copy(readyToInstallApkPath = null) }
    }

    private fun probeGeminiOnStartup(apiKey: String, preferredModel: String) {
        viewModelScope.launch {
            geminiClient.probeWorkingFlashModel(apiKey, preferredModel)
                .onSuccess { model ->
                    geminiAudioClient.setVerifiedWorkingModel(model)
                }
                .onFailure { err ->
                    runCatching { Log.w("GankTimer", "Startup Gemini probe failed: ${err.message}") }
                }
        }
    }

    private fun startTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(200L)
                val now = SystemClock.elapsedRealtime()
                val current = _uiState.value

                val computedGameSec = if (current.isGameClockRunning) {
                    val deltaSec = ((now - gameClockAnchorElapsedMs) / 1000L).toInt().coerceAtLeast(0)
                    (gameClockBaseSec + deltaSec).coerceAtLeast(0)
                } else {
                    current.gameTimeSec
                }

                // Compute remaining Flash seconds BEFORE clearing expired timers so coalesced UP announcements fire cleanly
                val remainingByRole = mutableMapOf<EnemyRole, Int>()
                for (slot in current.enemies) {
                    if (slot.isFlashOnCooldown) {
                        remainingByRole[slot.role] = FlashCalculator.remainingFlashSec(
                            castElapsedMs = slot.flashCastElapsedMs,
                            nowElapsedMs = now,
                            hasCosmicInsight = slot.hasCosmicInsight,
                            hasLucidityBoots = slot.hasLucidityBoots
                        )
                    }
                }

                // Compute remaining Ult seconds BEFORE clearing expired timers so coalesced ULT_UP announcements fire cleanly
                val remainingUltByRole = mutableMapOf<EnemyRole, Int>()
                for (slot in current.enemies) {
                    if (slot.isUltOnCooldown) {
                        remainingUltByRole[slot.role] = FlashCalculator.remainingUltSec(
                            slot = slot,
                            nowElapsedMs = now,
                            currentGameTimeSec = computedGameSec
                        )
                    }
                }

                var spokenFlashThisTick = false
                if (current.screen == AppScreen.IN_GAME) {
                    val flashEvents = FlashVoiceBatcher.evaluate(
                        enemies = current.enemies,
                        remainingByRole = remainingByRole,
                        announced30sEventIds = announced30sEventIds,
                        announcedUpEventIds = announcedUpEventIds
                    )
                    if (flashEvents.isNotEmpty()) {
                        spokenFlashThisTick = true
                        // Prioritize UP event if both occur simultaneously
                        val primary = flashEvents.first()
                        playFlashEventWithLatencyGuard(primary, current.settings.voiceTone, current.settings.alertMode)
                    }

                    if (!spokenFlashThisTick) {
                        val ultEvent = FlashVoiceBatcher.evaluateUltUp(
                            enemies = current.enemies,
                            remainingUltByRole = remainingUltByRole,
                            announcedUltUpEventIds = announcedUltUpEventIds
                        )
                        if (ultEvent != null) {
                            spokenFlashThisTick = true
                            playFlashEventWithLatencyGuard(ultEvent, current.settings.voiceTone, current.settings.alertMode)
                        }
                    }

                    // Silently pre-cache upcoming dynamic multi-role Flash & Ult callouts when Gemini key is set
                    val geminiKey = current.settings.geminiApiKey.trim()
                    if (geminiKey.isNotEmpty()) {
                        val upcoming = FlashVoiceBatcher.upcomingToPrefetch(
                            enemies = current.enemies,
                            remainingByRole = remainingByRole,
                            announced30sEventIds = announced30sEventIds,
                            announcedUpEventIds = announcedUpEventIds
                        )
                        for (u in upcoming) {
                            if (!alertController.hasBundledFlash(current.settings.voiceTone, u.roles, u.type)) {
                                prefetchDynamicFlashClip(geminiKey, current.settings.voiceTone, u)
                            }
                        }
                        FlashVoiceBatcher.upcomingUltToPrefetch(
                            enemies = current.enemies,
                            remainingUltByRole = remainingUltByRole,
                            announcedUltUpEventIds = announcedUltUpEventIds
                        )?.let { u ->
                            if (!alertController.hasBundledFlash(current.settings.voiceTone, u.roles, u.type)) {
                                prefetchDynamicFlashClip(geminiKey, current.settings.voiceTone, u)
                            }
                        }
                    }
                }

                val updatedEnemies = current.enemies.map { slot ->
                    var nextSlot = slot
                    if (nextSlot.isFlashOnCooldown) {
                        val rem = remainingByRole[nextSlot.role] ?: 0
                        if (rem <= 0) {
                            nextSlot = nextSlot.copy(flashCastElapsedMs = null, flashCastGameSec = null, flashEventId = 0L)
                        }
                    }
                    if (nextSlot.isUltOnCooldown) {
                        val remUlt = remainingUltByRole[nextSlot.role] ?: 0
                        if (remUlt <= 0 && (current.screen != AppScreen.IN_GAME || announcedUltUpEventIds[nextSlot.role] == nextSlot.ultEventId)) {
                            nextSlot = nextSlot.copy(ultCastElapsedMs = null, ultCastGameSec = null, ultEventId = 0L)
                        }
                    }
                    nextSlot
                }

                // Clear expired 25s sighted zone
                val activeSighted = if (current.sightedZone != SightedZone.NONE &&
                    (computedGameSec - current.sightedAtGameSec) in 0..25
                ) {
                    current.sightedZone
                } else {
                    SightedZone.NONE
                }

                val tracker = JungleTrackerEngine.evaluate(
                    champion = updatedEnemies.firstOrNull { it.role == EnemyRole.JG }?.champion,
                    ourTeamSide = current.ourTeamSide,
                    startSide = current.enemyStartSide,
                    gameTimeSec = computedGameSec,
                    sightedZone = activeSighted,
                    sightedAgeSec = computedGameSec - current.sightedAtGameSec
                )

                var spokeCampThisTick = false
                if (current.screen == AppScreen.IN_GAME && current.isGameClockRunning && !tracker.isFirstClearDone) {
                    val jgChamp = updatedEnemies.firstOrNull { it.role == EnemyRole.JG }?.champion
                    val milestones = JungleTrackerEngine.campMilestones(jgChamp)
                    val milestonePairs = listOf(
                        ClearMilestone.TOP_QUADRANT_DONE to milestones.topQuadrantSec,
                        ClearMilestone.FIVE_CAMP to milestones.fiveCampSec,
                        ClearMilestone.SIX_CAMP to milestones.sixCampSec
                    )
                    var spokeMilestoneThisTick = false
                    for ((milestone, sec) in milestonePairs) {
                        if (milestone !in firedMilestones) {
                            if (computedGameSec in sec..(sec + 4)) {
                                firedMilestones.add(milestone)
                                val line = JungleTrackerEngine.milestoneVoiceLine(milestone, current.enemyStartSide)
                                if (!spokenFlashThisTick) {
                                    playCampLineWithLatencyGuard(line, current.settings.voiceTone, current.settings.alertMode)
                                    spokeCampThisTick = true
                                }
                                spokeMilestoneThisTick = true
                            } else if (computedGameSec > sec + 4) {
                                // User jumped clock past this milestone: mark silently without speaking stale callout
                                firedMilestones.add(milestone)
                            }
                        }
                    }

                    if (!spokeMilestoneThisTick && !spokenFlashThisTick) {
                        if (tracker.alertLevel == GankAlertLevel.DANGER &&
                            lastAlertLevel != GankAlertLevel.DANGER
                        ) {
                            alertController.triggerGankDangerAlert(current.settings.alertMode)
                        } else if (tracker.alertLevel == GankAlertLevel.APPROACHING &&
                            lastAlertLevel == GankAlertLevel.SAFE
                        ) {
                            alertController.triggerGankApproachingAlert(current.settings.alertMode)
                        }
                    }
                }
                lastAlertLevel = tracker.alertLevel

                // Evaluate 90s ward-prep and 30s spawn briefings for Dragon/Elder & Baron before clearing 0s timers
                var nextObjectives = current.objectives
                if (current.screen == AppScreen.IN_GAME) {
                    val objBriefings = ObjectiveTracker.evaluateBriefingsToSpeak(
                        state = nextObjectives,
                        gameTimeSec = computedGameSec,
                        isGameClockRunning = current.isGameClockRunning,
                        nowElapsedMs = now,
                        alreadyFiredKeys = firedObjectiveBriefings
                    )
                    if (objBriefings.isNotEmpty()) {
                        objBriefings.forEach { firedObjectiveBriefings.add(it.key) }
                        val primaryObj = objBriefings.first()
                        if (!spokenFlashThisTick && !spokeCampThisTick) {
                            playCampLineWithLatencyGuard(
                                primaryObj.voiceLine,
                                current.settings.voiceTone,
                                current.settings.alertMode
                            )
                        }
                        showVoiceBanner("⚔ ${primaryObj.bannerTitle}", isError = false)
                    }
                }
                if (nextObjectives.isDragonOnRespawn &&
                    (ObjectiveTracker.remainingDragonSec(nextObjectives, now) ?: 1) <= 0
                ) {
                    nextObjectives = nextObjectives.copy(dragonDownElapsedMs = null, dragonDownGameSec = null)
                }
                if (nextObjectives.isBaronOnRespawn &&
                    (ObjectiveTracker.remainingBaronSec(nextObjectives, now) ?: 1) <= 0
                ) {
                    nextObjectives = nextObjectives.copy(baronDownElapsedMs = null, baronDownGameSec = null)
                }

                val latestFeedback = _uiState.value.lastVoiceFeedback
                val latestFeedbackError = _uiState.value.isVoiceFeedbackError
                val activeFeedback = if (latestFeedback != null &&
                    (now - voiceFeedbackSetAtMs) <= 4500L
                ) {
                    latestFeedback
                } else null

                _uiState.update {
                    it.copy(
                        nowElapsedMs = now,
                        gameTimeSec = computedGameSec,
                        enemies = updatedEnemies,
                        sightedZone = activeSighted,
                        trackerState = tracker,
                        objectives = nextObjectives,
                        lastVoiceFeedback = activeFeedback,
                        isVoiceFeedbackError = if (activeFeedback != null) latestFeedbackError else false
                    )
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setChampionFilter(filter: ChampionFilter) {
        _uiState.update { it.copy(championFilter = filter) }
    }

    fun updateLolPsConfig(tierId: Int, versionId: Int) {
        val cleanVersionId = versionId.coerceAtLeast(0)
        settingsStore.saveLolPsConfig(tierId, cleanVersionId)
        _uiState.update {
            it.copy(
                settings = it.settings.copy(
                    lolPsTierId = tierId,
                    lolPsVersionId = cleanVersionId
                )
            )
        }
        refreshTierList(force = true)
    }

    fun refreshTierList(force: Boolean = true) {
        val cur = _uiState.value
        if (!force && cur.isRefreshingTierList) return
        val tierId = cur.settings.lolPsTierId
        val versionId = cur.settings.lolPsVersionId
        if (!force && !cur.tierSnapshot.isStaleFor(System.currentTimeMillis(), tierId, versionId)) return

        tierRefreshJob?.cancel()
        tierRefreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingTierList = true) }
            val result = lolPsTierClient.fetchTierSnapshot(
                tierId = tierId,
                versionId = versionId
            )
            result.fold(
                onSuccess = { snapshot ->
                    settingsStore.saveTierSnapshot(snapshot)
                    _uiState.update {
                        it.copy(
                            tierSnapshot = snapshot,
                            isRefreshingTierList = false
                        )
                    }
                },
                onFailure = { err ->
                    runCatching { Log.w("GankTimer", "LOL.PS tier refresh failed: ${err.message}") }
                    _uiState.update { it.copy(isRefreshingTierList = false) }
                }
            )
        }
    }

    fun setTeamSide(side: TeamSide) {
        settingsStore.saveTeamSide(side)
        _uiState.update { st ->
            val updatedEnemies = st.lastScanResult?.let { scan ->
                val enemyRow = if (side == TeamSide.BLUE) scan.redTeam else scan.blueTeam
                slotsFromScanned(enemyRow)
            } ?: st.enemies
            st.copy(
                ourTeamSide = side,
                settings = st.settings.copy(teamSide = side),
                enemies = updatedEnemies,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = updatedEnemies.firstOrNull { it.role == EnemyRole.JG }?.champion,
                    ourTeamSide = side,
                    startSide = st.enemyStartSide,
                    gameTimeSec = st.gameTimeSec
                )
            )
        }
        pushMetaIfSynced()
        if (_uiState.value.lastScanResult != null) {
            pushAllEnemiesIfSynced()
        }
    }

    fun swapScannedTeams() {
        val nextSide = if (_uiState.value.ourTeamSide == TeamSide.BLUE) TeamSide.RED else TeamSide.BLUE
        setTeamSide(nextSide)
    }

    fun selectEnemyJungler(champion: Champion) {
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == EnemyRole.JG) {
                    slot.copy(champion = champion)
                } else {
                    slot
                }
            }
            st.copy(
                enemies = updated,
                scanErrorBanner = null,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = champion,
                    ourTeamSide = st.ourTeamSide,
                    startSide = st.enemyStartSide,
                    gameTimeSec = st.gameTimeSec
                )
            )
        }
        pushEnemyConfigIfSynced(EnemyRole.JG)
    }

    fun assignChampionToSlot(role: EnemyRole, champion: Champion) {
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role) slot.copy(champion = champion) else slot
            }
            st.copy(
                enemies = updated,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = updated.firstOrNull { it.role == EnemyRole.JG }?.champion,
                    ourTeamSide = st.ourTeamSide,
                    startSide = st.enemyStartSide,
                    gameTimeSec = st.gameTimeSec
                )
            )
        }
        pushEnemyConfigIfSynced(role)
    }

    fun swapEnemyRoles(roleA: EnemyRole, roleB: EnemyRole) {
        if (roleA == roleB) return
        _uiState.update { st ->
            val idxA = st.enemies.indexOfFirst { it.role == roleA }
            val idxB = st.enemies.indexOfFirst { it.role == roleB }
            if (idxA !in st.enemies.indices || idxB !in st.enemies.indices) return@update st

            val mutable = st.enemies.toMutableList()
            val slotA = mutable[idxA]
            val slotB = mutable[idxB]
            mutable[idxA] = slotB.copy(role = roleA)
            mutable[idxB] = slotA.copy(role = roleB)

            st.copy(
                enemies = mutable,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = mutable.firstOrNull { it.role == EnemyRole.JG }?.champion,
                    ourTeamSide = st.ourTeamSide,
                    startSide = st.enemyStartSide,
                    gameTimeSec = st.gameTimeSec
                )
            )
        }
        pushAllEnemiesIfSynced()
    }

    fun setAppForeground(inForeground: Boolean) {
        if (isAppInForeground == inForeground) return
        isAppInForeground = inForeground
        restartAutoSyncLoop()
    }

    fun setAutoDetectMatch(enabled: Boolean) {
        settingsStore.saveAutoDetectMatch(enabled)
        _uiState.update {
            it.copy(settings = it.settings.copy(autoDetectMatch = enabled))
        }
        restartAutoSyncLoop()
    }

    fun startGame() {
        dismissedGameId = null
        lastAlertLevel = GankAlertLevel.SAFE
        firedMilestones.clear()
        firedObjectiveBriefings.clear()
        announced30sEventIds.clear()
        announcedUpEventIds.clear()
        announcedUltUpEventIds.clear()
        _uiState.update { it.copy(screen = AppScreen.IN_GAME) }
        restartAutoSyncLoop()
        pushFullMatchStateIfSynced()
    }

    fun backToSetup() {
        dismissedGameId = activeGameId
        activeGameId = null
        activeGameBoundAtElapsedMs = 0L
        hasClockAutoSynced = false
        isClockManuallyAdjusted = false
        loadingClockSyncAttempts = 0
        consecutiveNotFoundCount = 0
        _uiState.update {
            it.copy(
                screen = AppScreen.SETUP,
                isVoiceListening = false,
                isVoiceSpeechActive = false,
                isAnalyzingVoice = false,
                lastVoiceFeedback = null
            )
        }
        restartAutoSyncLoop()
        if (_uiState.value.duoState.myRole == DuoMemberRole.HOST) {
            pushMetaIfSynced()
        }
    }

    fun toggleGameClock() {
        isClockManuallyAdjusted = true
        val now = SystemClock.elapsedRealtime()
        _uiState.update { st ->
            if (st.isGameClockRunning) {
                val deltaSec = ((now - gameClockAnchorElapsedMs) / 1000L).toInt().coerceAtLeast(0)
                val exact = (gameClockBaseSec + deltaSec).coerceAtLeast(0)
                gameClockBaseSec = exact
                st.copy(gameTimeSec = exact, isGameClockRunning = false)
            } else {
                gameClockBaseSec = st.gameTimeSec
                gameClockAnchorElapsedMs = now
                st.copy(isGameClockRunning = true)
            }
        }
        pushClockIfSynced()
    }

    fun adjustGameClock(deltaSec: Int) {
        isClockManuallyAdjusted = true
        val now = SystemClock.elapsedRealtime()
        _uiState.update { st ->
            val next = (st.gameTimeSec + deltaSec).coerceAtLeast(0)
            gameClockBaseSec = next
            gameClockAnchorElapsedMs = now
            st.copy(
                gameTimeSec = next,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = st.enemyJungler,
                    ourTeamSide = st.ourTeamSide,
                    startSide = st.enemyStartSide,
                    gameTimeSec = next
                )
            )
        }
        pushClockIfSynced()
    }

    fun syncGameClockTo55() {
        isClockManuallyAdjusted = true
        val now = SystemClock.elapsedRealtime()
        gameClockBaseSec = JungleDatabase.CAMP_SPAWN_SEC
        gameClockAnchorElapsedMs = now
        _uiState.update { st ->
            st.copy(
                gameTimeSec = JungleDatabase.CAMP_SPAWN_SEC,
                isGameClockRunning = true,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = st.enemyJungler,
                    ourTeamSide = st.ourTeamSide,
                    startSide = st.enemyStartSide,
                    gameTimeSec = JungleDatabase.CAMP_SPAWN_SEC
                )
            )
        }
        pushClockIfSynced()
    }

    fun resetGameClock() {
        isClockManuallyAdjusted = true
        val now = SystemClock.elapsedRealtime()
        gameClockBaseSec = 0
        gameClockAnchorElapsedMs = now
        lastAlertLevel = GankAlertLevel.SAFE
        firedMilestones.clear()
        firedObjectiveBriefings.clear()
        _uiState.update { st ->
            st.copy(
                gameTimeSec = 0,
                isGameClockRunning = false,
                sightedZone = SightedZone.NONE,
                objectives = ObjectiveState(),
                trackerState = JungleTrackerEngine.evaluate(
                    champion = st.enemyJungler,
                    ourTeamSide = st.ourTeamSide,
                    startSide = st.enemyStartSide,
                    gameTimeSec = 0
                )
            )
        }
        pushClockIfSynced()
        pushJungleIfSynced()
        pushObjectivesIfSynced(updateDragon = true, updateBaron = true, updateCounts = true)
    }

    fun setEnemyStartSide(side: EnemyStartSide) {
        _uiState.update { st ->
            st.copy(
                enemyStartSide = side,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = st.enemyJungler,
                    ourTeamSide = st.ourTeamSide,
                    startSide = side,
                    gameTimeSec = st.gameTimeSec
                )
            )
        }
        pushJungleIfSynced()
    }

    fun reportSighted(zone: SightedZone) {
        _uiState.update { st ->
            val nextZone = if (st.sightedZone == zone) SightedZone.NONE else zone
            st.copy(
                sightedZone = nextZone,
                sightedAtGameSec = st.gameTimeSec
            )
        }
        pushJungleIfSynced()
    }

    fun triggerFlash(role: EnemyRole, castElapsedOverrideMs: Long? = null) {
        val now = SystemClock.elapsedRealtime()
        val effectiveCastMs = castElapsedOverrideMs?.coerceAtMost(now) ?: now
        val lateOffsetSec = ((now - effectiveCastMs) / 1000L).toInt().coerceAtLeast(0)
        var reEnabledSpell = false
        var startedClock = false
        var firedFlash = false
        _uiState.update { st ->
            val slot = st.enemies.firstOrNull { it.role == role } ?: return@update st
            if (!slot.hasFlashSpell) {
                // Re-enable Flash spell if user tapped NO FLASH slot
                reEnabledSpell = true
                val reEnabled = st.enemies.map {
                    if (it.role == role) it.copy(hasFlashSpell = true) else it
                }
                return@update st.copy(enemies = reEnabled)
            }
            if (slot.isFlashOnCooldown) return@update st

            // Auto-start game clock if it was still sitting idle at 0:00
            val shouldStartClock = !st.isGameClockRunning && st.gameTimeSec == 0
            if (shouldStartClock) {
                startedClock = true
                gameClockBaseSec = lateOffsetSec
                gameClockAnchorElapsedMs = now
            }

            firedFlash = true
            val eventId = nextFlashEventId++
            val castGameSec = (st.gameTimeSec - lateOffsetSec).coerceAtLeast(0)
            val updated = st.enemies.map {
                if (it.role == role) {
                    it.copy(
                        flashCastElapsedMs = effectiveCastMs,
                        flashCastGameSec = castGameSec,
                        flashEventId = eventId
                    )
                } else it
            }
            st.copy(
                enemies = updated,
                gameTimeSec = if (shouldStartClock) lateOffsetSec else st.gameTimeSec,
                isGameClockRunning = if (shouldStartClock) true else st.isGameClockRunning
            )
        }
        if (reEnabledSpell) pushEnemyConfigIfSynced(role)
        if (startedClock) pushClockIfSynced()
        if (firedFlash) pushEnemyFlashIfSynced(role)
    }

    fun adjustFlashLate(role: EnemyRole, deltaSec: Int = -10) {
        var adjusted = false
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role && slot.flashCastElapsedMs != null) {
                    adjusted = true
                    val newElapsed = slot.flashCastElapsedMs + (deltaSec * 1000L)
                    val newGameSec = slot.flashCastGameSec?.let { (it + deltaSec).coerceAtLeast(0) }
                    slot.copy(
                        flashCastElapsedMs = newElapsed,
                        flashCastGameSec = newGameSec
                    )
                } else slot
            }
            st.copy(enemies = updated)
        }
        if (adjusted) pushEnemyFlashIfSynced(role)
    }

    fun cancelFlash(role: EnemyRole) {
        announced30sEventIds.remove(role)
        announcedUpEventIds.remove(role)
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role) {
                    slot.copy(flashCastElapsedMs = null, flashCastGameSec = null, flashEventId = 0L)
                } else slot
            }
            st.copy(enemies = updated)
        }
        pushEnemyFlashIfSynced(role)
    }

    fun triggerUlt(role: EnemyRole, castElapsedOverrideMs: Long? = null) {
        val now = SystemClock.elapsedRealtime()
        val effectiveCastMs = castElapsedOverrideMs?.coerceAtMost(now) ?: now
        val lateOffsetSec = ((now - effectiveCastMs) / 1000L).toInt().coerceAtLeast(0)
        var startedClock = false
        var firedUlt = false
        _uiState.update { st ->
            val slot = st.enemies.firstOrNull { it.role == role } ?: return@update st
            if (slot.isUltOnCooldown) return@update st

            val shouldStartClock = !st.isGameClockRunning && st.gameTimeSec == 0
            if (shouldStartClock) {
                startedClock = true
                gameClockBaseSec = lateOffsetSec
                gameClockAnchorElapsedMs = now
            }

            firedUlt = true
            val eventId = nextUltEventId++
            val castGameSec = (st.gameTimeSec - lateOffsetSec).coerceAtLeast(0)
            val updated = st.enemies.map {
                if (it.role == role) {
                    it.copy(
                        ultCastElapsedMs = effectiveCastMs,
                        ultCastGameSec = castGameSec,
                        ultEventId = eventId
                    )
                } else it
            }
            st.copy(
                enemies = updated,
                gameTimeSec = if (shouldStartClock) lateOffsetSec else st.gameTimeSec,
                isGameClockRunning = if (shouldStartClock) true else st.isGameClockRunning
            )
        }
        if (startedClock) pushClockIfSynced()
        if (firedUlt) pushEnemyUltIfSynced(role)
    }

    fun adjustUltLate(role: EnemyRole, deltaSec: Int = -10) {
        var adjusted = false
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role && slot.ultCastElapsedMs != null) {
                    adjusted = true
                    val newElapsed = slot.ultCastElapsedMs + (deltaSec * 1000L)
                    val newGameSec = slot.ultCastGameSec?.let { (it + deltaSec).coerceAtLeast(0) }
                    slot.copy(
                        ultCastElapsedMs = newElapsed,
                        ultCastGameSec = newGameSec
                    )
                } else slot
            }
            st.copy(enemies = updated)
        }
        if (adjusted) pushEnemyUltIfSynced(role)
    }

    fun cancelUlt(role: EnemyRole) {
        announcedUltUpEventIds.remove(role)
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role) {
                    slot.copy(ultCastElapsedMs = null, ultCastGameSec = null, ultEventId = 0L)
                } else slot
            }
            st.copy(enemies = updated)
        }
        pushEnemyUltIfSynced(role)
    }

    fun recordDragonTaken(
        team: ObjectiveTeam,
        explicitCount: Int? = null,
        elapsedOverrideMs: Long? = null
    ) {
        val now = SystemClock.elapsedRealtime()
        val effectiveMs = elapsedOverrideMs?.coerceAtMost(now) ?: now
        val lateOffsetSec = ((now - effectiveMs) / 1000L).toInt().coerceAtLeast(0)
        firedObjectiveBriefings.removeAll { it.startsWith("dragon:") }
        _uiState.update { st ->
            val obj = st.objectives
            val downGameSec = if (st.isGameClockRunning || st.gameTimeSec > 0) {
                (st.gameTimeSec - lateOffsetSec).coerceAtLeast(0)
            } else null

            val nextAlly: Int
            val nextEnemy: Int
            if (obj.isElderPhase) {
                nextAlly = obj.allyDragonCount
                nextEnemy = obj.enemyDragonCount
            } else if (team == ObjectiveTeam.ALLY) {
                nextAlly = explicitCount?.coerceIn(0, 4) ?: (obj.allyDragonCount + 1).coerceAtMost(4)
                nextEnemy = obj.enemyDragonCount
            } else {
                nextAlly = obj.allyDragonCount
                nextEnemy = explicitCount?.coerceIn(0, 4) ?: (obj.enemyDragonCount + 1).coerceAtMost(4)
            }

            val nextElderPhase = obj.isElderPhase || nextAlly >= 4 || nextEnemy >= 4
            val eventId = nextDragonEventId++
            st.copy(
                objectives = obj.copy(
                    allyDragonCount = nextAlly,
                    enemyDragonCount = nextEnemy,
                    isElderPhase = nextElderPhase,
                    dragonDownElapsedMs = effectiveMs,
                    dragonDownGameSec = downGameSec,
                    dragonEventId = eventId
                )
            )
        }
        pushObjectivesIfSynced(updateDragon = true, updateBaron = false, updateCounts = true)
    }

    fun adjustDragonLate(deltaSec: Int = -10) {
        var adjusted = false
        _uiState.update { st ->
            val obj = st.objectives
            val downMs = obj.dragonDownElapsedMs ?: return@update st
            adjusted = true
            st.copy(
                objectives = obj.copy(
                    dragonDownElapsedMs = downMs + (deltaSec * 1000L),
                    dragonDownGameSec = obj.dragonDownGameSec?.let { (it + deltaSec).coerceAtLeast(0) }
                )
            )
        }
        if (adjusted) pushObjectivesIfSynced(updateDragon = true, updateBaron = false, updateCounts = false)
    }

    fun cancelDragonTimer() {
        firedObjectiveBriefings.removeAll { it.startsWith("dragon:") }
        _uiState.update { st ->
            st.copy(
                objectives = st.objectives.copy(
                    dragonDownElapsedMs = null,
                    dragonDownGameSec = null,
                    dragonEventId = 0L
                )
            )
        }
        pushObjectivesIfSynced(updateDragon = true, updateBaron = false, updateCounts = false)
    }

    fun cycleDragonCount(team: ObjectiveTeam) {
        _uiState.update { st ->
            val obj = st.objectives
            val nextAlly = if (team == ObjectiveTeam.ALLY) (obj.allyDragonCount + 1) % 5 else obj.allyDragonCount
            val nextEnemy = if (team == ObjectiveTeam.ENEMY) (obj.enemyDragonCount + 1) % 5 else obj.enemyDragonCount
            val nextElder = nextAlly >= 4 || nextEnemy >= 4
            st.copy(
                objectives = obj.copy(
                    allyDragonCount = nextAlly,
                    enemyDragonCount = nextEnemy,
                    isElderPhase = nextElder
                )
            )
        }
        pushObjectivesIfSynced(updateDragon = false, updateBaron = false, updateCounts = true)
    }

    fun recordBaronTaken(elapsedOverrideMs: Long? = null) {
        val now = SystemClock.elapsedRealtime()
        val effectiveMs = elapsedOverrideMs?.coerceAtMost(now) ?: now
        val lateOffsetSec = ((now - effectiveMs) / 1000L).toInt().coerceAtLeast(0)
        firedObjectiveBriefings.removeAll { it.startsWith("baron:") }
        _uiState.update { st ->
            val downGameSec = if (st.isGameClockRunning || st.gameTimeSec > 0) {
                (st.gameTimeSec - lateOffsetSec).coerceAtLeast(0)
            } else null
            val eventId = nextBaronEventId++
            st.copy(
                objectives = st.objectives.copy(
                    baronDownElapsedMs = effectiveMs,
                    baronDownGameSec = downGameSec,
                    baronEventId = eventId
                )
            )
        }
        pushObjectivesIfSynced(updateDragon = false, updateBaron = true, updateCounts = false)
    }

    fun adjustBaronLate(deltaSec: Int = -10) {
        var adjusted = false
        _uiState.update { st ->
            val obj = st.objectives
            val downMs = obj.baronDownElapsedMs ?: return@update st
            adjusted = true
            st.copy(
                objectives = obj.copy(
                    baronDownElapsedMs = downMs + (deltaSec * 1000L),
                    baronDownGameSec = obj.baronDownGameSec?.let { (it + deltaSec).coerceAtLeast(0) }
                )
            )
        }
        if (adjusted) pushObjectivesIfSynced(updateDragon = false, updateBaron = true, updateCounts = false)
    }

    fun cancelBaronTimer() {
        firedObjectiveBriefings.removeAll { it.startsWith("baron:") }
        _uiState.update { st ->
            st.copy(
                objectives = st.objectives.copy(
                    baronDownElapsedMs = null,
                    baronDownGameSec = null,
                    baronEventId = 0L
                )
            )
        }
        pushObjectivesIfSynced(updateDragon = false, updateBaron = true, updateCounts = false)
    }

    fun cycleUltRank(role: EnemyRole) {
        var appliedLabel = "자동"
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role) {
                    val nextRank = when (slot.ultRankOverride) {
                        null -> 1
                        1 -> 2
                        2 -> 3
                        else -> null
                    }
                    appliedLabel = nextRank?.let { "R$it 고정" } ?: "자동(Lv추정)"
                    slot.copy(ultRankOverride = nextRank)
                } else slot
            }
            st.copy(enemies = updated)
        }
        showVoiceBanner("궁 레벨 설정: ${role.spokenKo} $appliedLabel", isError = false)
        pushEnemyConfigIfSynced(role)
    }

    fun toggleCosmicInsight(role: EnemyRole) {
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role) {
                    val nextOn = !slot.hasCosmicInsight
                    val nextSource = if (slot.cosmicSource == CosmicSource.RIOT_CONFIRMED) {
                        if (nextOn) CosmicSource.MANUAL_ON else CosmicSource.MANUAL_OFF
                    } else if (nextOn) {
                        CosmicSource.MANUAL_ON
                    } else {
                        CosmicSource.MANUAL_OFF
                    }
                    slot.copy(hasCosmicInsight = nextOn, cosmicSource = nextSource)
                } else slot
            }
            st.copy(enemies = updated)
        }
        pushEnemyConfigIfSynced(role)
    }

    fun toggleLucidityBoots(role: EnemyRole) {
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role) {
                    slot.copy(hasLucidityBoots = !slot.hasLucidityBoots)
                } else slot
            }
            st.copy(enemies = updated)
        }
        pushEnemyConfigIfSynced(role)
    }

    fun toggleHasFlashSpell(role: EnemyRole) {
        _uiState.update { st ->
            val updated = st.enemies.map { slot ->
                if (slot.role == role) {
                    val nextHasFlash = !slot.hasFlashSpell
                    slot.copy(
                        hasFlashSpell = nextHasFlash,
                        flashCastElapsedMs = if (nextHasFlash) slot.flashCastElapsedMs else null,
                        flashCastGameSec = if (nextHasFlash) slot.flashCastGameSec else null
                    )
                } else slot
            }
            st.copy(enemies = updated)
        }
        pushEnemyConfigIfSynced(role)
        pushEnemyFlashIfSynced(role)
    }

    fun cycleAlertMode() {
        val all = AlertMode.entries
        val cur = _uiState.value.settings.alertMode
        val next = all[(all.indexOf(cur) + 1) % all.size]
        settingsStore.saveAlertMode(next)
        _uiState.update { it.copy(settings = it.settings.copy(alertMode = next)) }
        alertController.triggerUiConfirm(next)
    }

    fun setVoiceTone(tone: VoiceTone) {
        settingsStore.saveVoiceTone(tone)
        _uiState.update {
            it.copy(
                settings = it.settings.copy(voiceTone = tone),
                voiceGenStatus = null
            )
        }
    }

    fun setVoiceSensitivity(sensitivity: VoiceSensitivity) {
        settingsStore.saveVoiceSensitivity(sensitivity)
        _uiState.update {
            it.copy(settings = it.settings.copy(voiceSensitivity = sensitivity))
        }
    }

    fun testAlertSound(toneOverride: VoiceTone? = null): Boolean {
        val st = _uiState.value
        val tone = toneOverride ?: st.settings.voiceTone
        return alertController.triggerTestVoice(tone, st.settings.alertMode)
    }

    fun generateGeminiVoices(apiKey: String, tone: VoiceTone) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            _uiState.update { it.copy(voiceGenStatus = "Gemini API 키를 먼저 입력해 주세요.") }
            return
        }
        setVoiceTone(tone)
        viewModelScope.launch {
            val targets = buildList {
                VoiceLine.entries.forEach { add("camp_${it.key}" to it.textKo) }
                listOf(
                    listOf(EnemyRole.BOT) to FlashVoiceType.SOON_30S,
                    listOf(EnemyRole.SUP) to FlashVoiceType.SOON_30S,
                    listOf(EnemyRole.BOT, EnemyRole.SUP) to FlashVoiceType.SOON_30S,
                    listOf(EnemyRole.BOT) to FlashVoiceType.UP,
                    listOf(EnemyRole.SUP) to FlashVoiceType.UP,
                    listOf(EnemyRole.BOT, EnemyRole.SUP) to FlashVoiceType.UP
                ).forEach { (roles, type) ->
                    add(
                        FlashVoiceBatcher.buildCacheKey(roles, type) to
                            FlashVoiceBatcher.buildFlashText(roles, type)
                    )
                }
            }
            _uiState.update {
                it.copy(
                    isGeneratingVoices = true,
                    voiceGenStatus = "Gemini ${tone.labelKo} 음성 생성 중 (0/${targets.size})..."
                )
            }

            val latencies = mutableListOf<Long>()
            var lastErr: String? = null
            for ((idx, pair) in targets.withIndex()) {
                val (cacheKey, textKo) = pair
                val outFile = alertController.cachedFileForKey(tone, cacheKey)
                val res = geminiTtsClient.synthesizeTextToFile(
                    apiKey = cleanKey,
                    textKo = textKo,
                    tone = tone,
                    outFile = outFile
                )
                res.fold(
                    onSuccess = { ms -> latencies.add(ms) },
                    onFailure = { e -> lastErr = e.message }
                )
                _uiState.update {
                    it.copy(voiceGenStatus = "Gemini ${tone.labelKo} 음성 생성 중 (${idx + 1}/${targets.size})...")
                }
            }

            if (latencies.isNotEmpty()) {
                val avgMs = latencies.average().toLong()
                _uiState.update {
                    it.copy(
                        isGeneratingVoices = false,
                        voiceGenStatus = "✓ Gemini ${tone.labelKo} ${latencies.size}개 캐시 완료 (평균 ${avgMs}ms)"
                    )
                }
                alertController.playCachedOrBundledCamp(
                    line = VoiceLine.SIX_CAMP_BOT,
                    tone = tone,
                    mode = _uiState.value.settings.alertMode,
                    vibrate = false
                )
            } else {
                _uiState.update {
                    it.copy(
                        isGeneratingVoices = false,
                        voiceGenStatus = "생성 실패 (내장 Neural 음성으로 대체됨): ${lastErr ?: "네트워크 오류"}"
                    )
                }
            }
        }
    }

    private fun playCampLineWithLatencyGuard(line: VoiceLine, tone: VoiceTone, mode: AlertMode) {
        // Bundled Neural MP3s already cover all 11 camp/objective briefings with 0ms latency and clean audio
        alertController.playCachedOrBundledCamp(line, tone, mode)
    }

    private fun playFlashEventWithLatencyGuard(event: FlashVoiceEvent, tone: VoiceTone, mode: AlertMode) {
        if (mode != AlertMode.SOUND_VIBRATE ||
            alertController.hasBundledFlash(tone, event.roles, event.type)
        ) {
            alertController.playCachedOrBundledFlash(event, tone, mode)
            return
        }
        val cached = alertController.cachedFileForKey(tone, event.cacheKey)
        val geminiKey = _uiState.value.settings.geminiApiKey.trim()
        if ((cached.exists() && cached.length() > 1000L) || geminiKey.isEmpty()) {
            alertController.playCachedOrBundledFlash(event, tone, mode)
            return
        }
        viewModelScope.launch {
            val ms = withTimeoutOrNull(GEMINI_LIVE_BUDGET_MS) {
                geminiTtsClient.synthesizeTextToFile(
                    apiKey = geminiKey,
                    textKo = event.textKo,
                    tone = tone,
                    outFile = cached
                ).getOrNull()
            }
            if (ms == null) {
                alertController.playCachedOrBundledFlash(event, tone, mode)
                launch {
                    geminiTtsClient.synthesizeTextToFile(geminiKey, textKo = event.textKo, tone = tone, outFile = cached)
                }
            } else {
                alertController.playCachedOrBundledFlash(event, tone, mode)
            }
        }
    }

    private fun prefetchDynamicFlashClip(apiKey: String, tone: VoiceTone, event: FlashVoiceEvent) {
        val out = alertController.cachedFileForKey(tone, event.cacheKey)
        if (out.exists() && out.length() > 1000L) return
        val lockKey = "${tone.cacheDirName}_${event.cacheKey}"
        if (!prefetchingKeys.add(lockKey)) return
        viewModelScope.launch {
            try {
                geminiTtsClient.synthesizeTextToFile(
                    apiKey = apiKey,
                    textKo = event.textKo,
                    tone = tone,
                    outFile = out
                )
            } finally {
                prefetchingKeys.remove(lockKey)
            }
        }
    }

    fun setVoiceListening(active: Boolean) {
        _uiState.update {
            it.copy(
                isVoiceListening = active,
                isVoiceSpeechActive = if (active) it.isVoiceSpeechActive else false,
                isAnalyzingVoice = if (active) it.isAnalyzingVoice else false
            )
        }
    }

    fun setVoiceSpeechActive(active: Boolean) {
        _uiState.update { it.copy(isVoiceSpeechActive = active) }
    }

    fun showVoiceBanner(message: String, isError: Boolean = false) {
        voiceFeedbackSetAtMs = SystemClock.elapsedRealtime()
        _uiState.update {
            it.copy(
                lastVoiceFeedback = message,
                isVoiceFeedbackError = isError
            )
        }
    }

    fun onVoiceSpeechTooShort() {
        if (_uiState.value.screen != AppScreen.IN_GAME) return
        showVoiceBanner("🎙 짧게 끊김 (조금 더 또렷하게)", isError = true)
    }

    fun setAutoSaveVoiceClips(enabled: Boolean) {
        settingsStore.saveAutoSaveVoiceClips(enabled)
        _uiState.update {
            it.copy(settings = it.settings.copy(autoSaveVoiceClips = enabled))
        }
    }

    fun refreshVoiceRecordings() {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { voiceRecordingStore.listEntries() }
            _uiState.update { it.copy(voiceRecordings = items) }
        }
    }

    fun playVoiceRecording(entry: VoiceRecordingEntry): Boolean {
        return alertController.playRecordedClip(java.io.File(entry.filePath))
    }

    fun deleteVoiceRecording(id: String) {
        viewModelScope.launch {
            val next = withContext(Dispatchers.IO) {
                voiceRecordingStore.deleteEntry(id)
                voiceRecordingStore.listEntries()
            }
            _uiState.update { it.copy(voiceRecordings = next) }
        }
    }

    fun clearVoiceRecordings() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { voiceRecordingStore.clearAll() }
            _uiState.update { it.copy(voiceRecordings = emptyList()) }
        }
    }

    fun handleCapturedAudioUtterance(pcmSamples: ShortArray, utteranceStartElapsedMs: Long) {
        val st = _uiState.value
        if (st.screen != AppScreen.IN_GAME) return
        val geminiKey = st.settings.geminiApiKey.trim()
        if (geminiKey.isEmpty()) {
            showVoiceBanner("🎙 Gemini API 키 없음", isError = true)
            return
        }

        viewModelScope.launch {
            inFlightVoiceAnalyses++
            _uiState.update { it.copy(isAnalyzingVoice = true) }
            var savedEntryId: String? = null
            try {
                if (st.settings.autoSaveVoiceClips) {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching { voiceRecordingStore.saveRawWav(pcmSamples) }.getOrNull()
                    }
                    savedEntryId = saved?.id
                    if (saved != null) {
                        val updatedList = withContext(Dispatchers.IO) { voiceRecordingStore.listEntries() }
                        _uiState.update { it.copy(voiceRecordings = updatedList) }
                    }
                }

                val result = geminiAudioClient.recognizeCommands(
                    apiKey = geminiKey,
                    preferredModel = st.settings.geminiModel,
                    pcmSamples = pcmSamples,
                    enemies = _uiState.value.enemies
                )

                var outcomeHeard = ""
                var outcomeSummary = "무음/미인식"
                var outcomeTriggered = false
                var outcomeError = false

                result.onSuccess { audioRes ->
                    outcomeHeard = audioRes.heardText
                    if (audioRes.commands.isNotEmpty()) {
                        val applied = applyParsedVoiceCommands(
                            commands = audioRes.commands,
                            heardPreview = audioRes.heardText,
                            castElapsedOverrideMs = utteranceStartElapsedMs
                        )
                        if (applied.isNotEmpty()) {
                            outcomeTriggered = true
                            outcomeSummary = applied.joinToString(" · ")
                        } else {
                            outcomeSummary = "중복/쿨타임 중 무시"
                        }
                    } else if (audioRes.heardText.isNotBlank()) {
                        if (VoiceCommandParser.hasObjectiveKeyword(audioRes.heardText) &&
                            VoiceCommandParser.isSpeculativeOrNonKillObjectiveSpeech(audioRes.heardText)
                        ) {
                            outcomeSummary = "추측/미확정 보류"
                            showVoiceBanner("🎙 추측/미확정 보류: \"${audioRes.heardText.take(22)}\"", isError = false)
                        } else {
                            outcomeSummary = "명령 없음"
                            showVoiceBanner("🎙 인식: \"${audioRes.heardText.take(26)}\"", isError = false)
                        }
                    } else {
                        outcomeSummary = "무음/배경 소음"
                        showVoiceBanner("🎙 음성 작음/무음 인식", isError = true)
                    }
                }.onFailure { err ->
                    outcomeError = true
                    if (err is GeminiQuotaOrBillingException) {
                        outcomeSummary = "결제/한도 오류 (${err.httpCode})"
                        _uiState.update { it.copy(forceLocalVoiceFallback = true) }
                        showVoiceBanner("🎙 Gemini 결제/한도(${err.httpCode}) → 무료 음성인식 자동 전환", isError = true)
                    } else {
                        val errText = err.message?.replace("\n", " ")?.take(56) ?: "응답 없음"
                        outcomeSummary = "API 오류: $errText"
                        showVoiceBanner("🎙 API 오류: $errText", isError = true)
                    }
                }

                savedEntryId?.let { id ->
                    val refreshed = withContext(Dispatchers.IO) {
                        val updated = voiceRecordingStore.updateResult(
                            id = id,
                            heardText = outcomeHeard,
                            resultSummary = outcomeSummary,
                            wasTriggered = outcomeTriggered,
                            isError = outcomeError
                        )
                        if (updated != null) {
                            voiceRecordingStore.exportToPublicRecordings(getApplication(), updated)
                        }
                        voiceRecordingStore.listEntries()
                    }
                    _uiState.update { it.copy(voiceRecordings = refreshed) }
                }
            } finally {
                inFlightVoiceAnalyses = (inFlightVoiceAnalyses - 1).coerceAtLeast(0)
                _uiState.update { it.copy(isAnalyzingVoice = inFlightVoiceAnalyses > 0) }
            }
        }
    }

    fun handleVoiceHypotheses(hypotheses: List<String>, isFinal: Boolean = true) {
        val st = _uiState.value
        if (st.screen != AppScreen.IN_GAME) return
        runCatching { Log.i("GankTimer", "LocalSTT final=$isFinal hypotheses=$hypotheses") }
        val commands = VoiceCommandParser.parse(hypotheses, st.enemies)
        if (commands.isNotEmpty()) {
            applyParsedVoiceCommands(
                commands = commands,
                heardPreview = commands.firstOrNull()?.matchedLabel,
                castElapsedOverrideMs = null
            )
        } else if (isFinal) {
            hypotheses.firstOrNull()?.takeIf { it.isNotBlank() }?.let { heard ->
                if (VoiceCommandParser.hasObjectiveKeyword(heard) &&
                    VoiceCommandParser.isSpeculativeOrNonKillObjectiveSpeech(heard)
                ) {
                    showVoiceBanner("🎙 추측/미확정 보류: \"${heard.take(22)}\"", isError = false)
                } else {
                    showVoiceBanner("🎙 인식: \"${heard.take(26)}\"", isError = false)
                }
            }
        }
    }

    private fun applyParsedVoiceCommands(
        commands: List<ParsedVoiceCommand>,
        heardPreview: String?,
        castElapsedOverrideMs: Long?
    ): List<String> {
        val now = SystemClock.elapsedRealtime()
        val appliedSummaries = mutableListOf<String>()
        val alreadyCoolingRoles = mutableListOf<String>()

        for (cmd in commands) {
            val key = cmd.role to cmd.action
            val prevAt = lastVoiceTriggerAtMs[key] ?: 0L
            if (now - prevAt < 4000L) continue
            lastVoiceTriggerAtMs[key] = now

            when (cmd.action) {
                VoiceAction.FLASH_DOWN -> {
                    val slot = _uiState.value.enemies.firstOrNull { it.role == cmd.role }
                    if (slot != null && !slot.isFlashOnCooldown) {
                        if (!slot.hasFlashSpell) {
                            toggleHasFlashSpell(cmd.role)
                        }
                        triggerFlash(cmd.role, castElapsedOverrideMs)
                        appliedSummaries.add("${cmd.role.spokenKo} 노플")
                    } else if (slot != null && slot.isFlashOnCooldown) {
                        alreadyCoolingRoles.add(cmd.role.spokenKo)
                    }
                }
                VoiceAction.FLASH_UP -> {
                    val slot = _uiState.value.enemies.firstOrNull { it.role == cmd.role }
                    if (slot != null && slot.isFlashOnCooldown) {
                        cancelFlash(cmd.role)
                        appliedSummaries.add("${cmd.role.spokenKo} 취소")
                    }
                }
                VoiceAction.ULT_DOWN -> {
                    val slot = _uiState.value.enemies.firstOrNull { it.role == cmd.role }
                    if (slot != null && !slot.isUltOnCooldown) {
                        triggerUlt(cmd.role, castElapsedOverrideMs)
                        appliedSummaries.add("${cmd.role.spokenKo} 노궁")
                    } else if (slot != null && slot.isUltOnCooldown) {
                        alreadyCoolingRoles.add("${cmd.role.spokenKo} 궁")
                    }
                }
                VoiceAction.ULT_UP -> {
                    val slot = _uiState.value.enemies.firstOrNull { it.role == cmd.role }
                    if (slot != null && slot.isUltOnCooldown) {
                        cancelUlt(cmd.role)
                        appliedSummaries.add("${cmd.role.spokenKo} 궁 취소")
                    }
                }
                VoiceAction.LUCIDITY_ON -> {
                    val slot = _uiState.value.enemies.firstOrNull { it.role == cmd.role }
                    if (slot != null && !slot.hasLucidityBoots) {
                        toggleLucidityBoots(cmd.role)
                        appliedSummaries.add("${cmd.role.spokenKo} 쿨감신")
                    }
                }
                VoiceAction.OBJ_DRAGON_ALLY -> {
                    recordDragonTaken(
                        team = ObjectiveTeam.ALLY,
                        explicitCount = cmd.objectiveCount,
                        elapsedOverrideMs = castElapsedOverrideMs
                    )
                    val stackSuffix = cmd.objectiveCount?.let { " ${it}스택" }.orEmpty()
                    appliedSummaries.add("우리 용$stackSuffix")
                }
                VoiceAction.OBJ_DRAGON_ENEMY -> {
                    recordDragonTaken(
                        team = ObjectiveTeam.ENEMY,
                        explicitCount = cmd.objectiveCount,
                        elapsedOverrideMs = castElapsedOverrideMs
                    )
                    val stackSuffix = cmd.objectiveCount?.let { " ${it}스택" }.orEmpty()
                    appliedSummaries.add("상대 용$stackSuffix")
                }
                VoiceAction.OBJ_DRAGON_CANCEL -> {
                    if (_uiState.value.objectives.isDragonOnRespawn) {
                        cancelDragonTimer()
                        appliedSummaries.add("용 취소")
                    }
                }
                VoiceAction.OBJ_BARON_ALLY -> {
                    recordBaronTaken(elapsedOverrideMs = castElapsedOverrideMs)
                    appliedSummaries.add("우리 바론")
                }
                VoiceAction.OBJ_BARON_ENEMY -> {
                    recordBaronTaken(elapsedOverrideMs = castElapsedOverrideMs)
                    appliedSummaries.add("상대 바론")
                }
                VoiceAction.OBJ_BARON_CANCEL -> {
                    if (_uiState.value.objectives.isBaronOnRespawn) {
                        cancelBaronTimer()
                        appliedSummaries.add("바론 취소")
                    }
                }
                VoiceAction.CLOCK_SYNC_00 -> {
                    if (syncGameClockFromVoice(targetSec = 0, utteranceStartElapsedMs = castElapsedOverrideMs)) {
                        appliedSummaries.add("협곡 진입 0:00 동기화")
                    }
                }
                VoiceAction.CLOCK_SYNC_30 -> {
                    val wasRunning = _uiState.value.isGameClockRunning
                    if (syncGameClockFromVoice(
                            targetSec = 30,
                            utteranceStartElapsedMs = castElapsedOverrideMs,
                            allowMidSyncCalibration = true
                        )
                    ) {
                        appliedSummaries.add(if (wasRunning) "0:30 정밀 보정" else "미니언 생성 0:30 동기화")
                    }
                }
                VoiceAction.CLOCK_SYNC_55 -> {
                    if (syncGameClockFromVoice(targetSec = 55, utteranceStartElapsedMs = castElapsedOverrideMs)) {
                        appliedSummaries.add("캠프 젠 0:55 동기화")
                    }
                }
            }
        }

        if (appliedSummaries.isNotEmpty()) {
            alertController.triggerUiConfirm(_uiState.value.settings.alertMode)
            val prefix = heardPreview?.takeIf { it.isNotBlank() }?.let { "\"$it\" → " }.orEmpty()
            showVoiceBanner("🎙 $prefix${appliedSummaries.joinToString(" · ")}", isError = false)
        } else if (alreadyCoolingRoles.isNotEmpty()) {
            showVoiceBanner("🎙 ${alreadyCoolingRoles.distinct().joinToString(", ")} 이미 쿨타임 중", isError = false)
        }
        return appliedSummaries
    }

    fun selectRiotAccount(riotId: String) {
        val norm = RiotAccountProfiles.normalize(riotId)
        if (norm.isBlank()) return
        val cur = _uiState.value.settings
        val (accounts, active) = RiotAccountProfiles.addAccount(cur.riotAccounts, norm)
        settingsStore.saveRiotAccounts(accounts, active ?: norm)
        val reloaded = settingsStore.load()
        dismissedGameId = null
        activeGameId = null
        hasClockAutoSynced = false
        isClockManuallyAdjusted = false
        consecutiveNotFoundCount = 0
        _uiState.update { it.copy(settings = reloaded, isRiotKeyExpiredError = it.isRiotKeyExpiredError) }
        restartAutoSyncLoop()
    }

    fun addRiotAccount(rawRiotId: String): Boolean {
        val cur = _uiState.value.settings
        val (accounts, added) = RiotAccountProfiles.addAccount(cur.riotAccounts, rawRiotId)
        if (added == null) return false
        settingsStore.saveRiotAccounts(accounts, added)
        val reloaded = settingsStore.load()
        dismissedGameId = null
        activeGameId = null
        hasClockAutoSynced = false
        isClockManuallyAdjusted = false
        consecutiveNotFoundCount = 0
        _uiState.update { it.copy(settings = reloaded) }
        restartAutoSyncLoop()
        return true
    }

    fun removeRiotAccount(riotId: String) {
        val cur = _uiState.value.settings
        val (remaining, nextActive) = RiotAccountProfiles.removeAccount(cur.riotAccounts, riotId, cur.myRiotId)
        settingsStore.saveRiotAccounts(remaining, nextActive)
        val reloaded = settingsStore.load()
        dismissedGameId = null
        activeGameId = null
        consecutiveNotFoundCount = 0
        _uiState.update { it.copy(settings = reloaded) }
        restartAutoSyncLoop()
    }

    fun saveSettings(
        geminiApiKey: String,
        geminiModel: String,
        riotApiKey: String,
        myRiotId: String,
        riotPlatform: String
    ) {
        val prevSettings = _uiState.value.settings
        val geminiKeyChanged = geminiApiKey.trim() != prevSettings.geminiApiKey.trim()
        val geminiModelChanged = geminiModel.trim() != prevSettings.geminiModel.trim()
        val riotKeyChanged = riotApiKey.trim() != prevSettings.riotApiKey.trim()
        val riotIdChanged = myRiotId.trim() != prevSettings.myRiotId.trim()
        val platformChanged = riotPlatform.trim().lowercase() != prevSettings.riotPlatform.trim().lowercase()

        if (!geminiKeyChanged && !geminiModelChanged && !riotKeyChanged && !riotIdChanged && !platformChanged) {
            return
        }

        settingsStore.saveApiSettings(geminiApiKey, geminiModel, riotApiKey, myRiotId, riotPlatform)
        val reloaded = settingsStore.load()
        if (riotKeyChanged) {
            riotActivationJob?.cancel()
            riotActivationJob = null
        }
        if (riotIdChanged || platformChanged) {
            riotClient.clearPuuidCache()
            dismissedGameId = null
            activeGameId = null
            consecutiveNotFoundCount = 0
        }
        _uiState.update {
            it.copy(
                settings = reloaded,
                forceLocalVoiceFallback = if (geminiKeyChanged || geminiModelChanged) false else it.forceLocalVoiceFallback,
                geminiTestStatus = if (geminiKeyChanged || geminiModelChanged) null else it.geminiTestStatus,
                riotTestStatus = if (riotKeyChanged) null else it.riotTestStatus,
                isWaitingRiotActivation = if (riotKeyChanged) false else it.isWaitingRiotActivation,
                riotActivationElapsedSec = if (riotKeyChanged) 0 else it.riotActivationElapsedSec,
                isRiotKeyExpiredError = if (riotKeyChanged) false else it.isRiotKeyExpiredError
            )
        }
        if (geminiKeyChanged && reloaded.geminiApiKey.length >= 20) {
            probeGeminiOnStartup(reloaded.geminiApiKey, reloaded.geminiModel)
        }
        if (riotKeyChanged || riotIdChanged || platformChanged) {
            restartAutoSyncLoop()
        }
    }

    fun applyRenewedRiotApiKey(rawKey: String) {
        val cleanKey = RiotKeyExtractor.extractFirstKey(rawKey) ?: rawKey.trim()
        if (cleanKey.isBlank()) return
        settingsStore.saveRiotApiKey(cleanKey)
        val reloaded = settingsStore.load()
        _uiState.update {
            it.copy(
                settings = reloaded,
                isWaitingRiotActivation = true,
                riotActivationElapsedSec = 0,
                isTestingRiot = false,
                isRiotKeyExpiredError = false,
                isAutoWatchActive = false,
                riotTestStatus = "새 Riot 키 저장 완료 · 서버 반영 대기 중 (보통 1~2분 소요)...",
                scanStatusBanner = "새 Riot 키 저장 완료 · 서버 반영 확인 중 (보통 1~2분 소요)...",
                scanErrorBanner = null
            )
        }
        restartAutoSyncLoop()
        startRiotKeyActivationWatch(cleanKey, reloaded.riotPlatform)
    }

    private fun startRiotKeyActivationWatch(riotKey: String, platform: String) {
        riotActivationJob?.cancel()
        riotActivationJob = viewModelScope.launch {
            val startElapsedMs = SystemClock.elapsedRealtime()
            while (isActive) {
                val result = riotClient.verifyApiKey(riotKey, platform)
                if (result.isSuccess) {
                    val elapsed = ((SystemClock.elapsedRealtime() - startElapsedMs) / 1000L)
                        .toInt()
                        .coerceAtLeast(1)
                    _uiState.update {
                        it.copy(
                            isWaitingRiotActivation = false,
                            riotActivationElapsedSec = elapsed,
                            isTestingRiot = false,
                            isRiotKeyExpiredError = false,
                            riotTestStatus = "연결 성공 · 새 Riot 키 검증 완료 ✓ (${elapsed}초)",
                            scanStatusBanner = "새 Riot 키 검증 완료 ✓ (${elapsed}초) · 이제 ⚡ 실시간 조회 가능",
                            scanErrorBanner = null
                        )
                    }
                    restartAutoSyncLoop()
                    return@launch
                }

                val err = result.exceptionOrNull()
                val elapsedNow = ((SystemClock.elapsedRealtime() - startElapsedMs) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
                if (elapsedNow >= RIOT_ACTIVATION_MAX_WAIT_SEC) {
                    _uiState.update {
                        it.copy(
                            isWaitingRiotActivation = false,
                            riotActivationElapsedSec = elapsedNow,
                            isRiotKeyExpiredError = true,
                            riotTestStatus = "키는 저장되었으나 3분간 미반영 상태입니다. 잠시 후 [Riot 확인]을 다시 눌러주세요.",
                            scanStatusBanner = null,
                            scanErrorBanner = "Riot 키 반영이 지연되고 있습니다. 잠시 후 ⚡ 실시간 또는 ⚙ [Riot 확인]을 눌러주세요."
                        )
                    }
                    return@launch
                }

                repeat(RIOT_ACTIVATION_POLL_INTERVAL_SEC) {
                    delay(1000L)
                    val sec = ((SystemClock.elapsedRealtime() - startElapsedMs) / 1000L)
                        .toInt()
                        .coerceAtLeast(0)
                    val statusMsg = if (err is RiotApiAuthException) {
                        "새 Riot 키 서버 반영 대기 중... (${sec}초 경과 · 보통 1~2분 소요)"
                    } else {
                        "새 Riot 키 반영 재확인 대기 중... (${sec}초 경과)"
                    }
                    _uiState.update { cur ->
                        if (!cur.isWaitingRiotActivation) {
                            cur
                        } else {
                            cur.copy(
                                riotActivationElapsedSec = sec,
                                riotTestStatus = statusMsg,
                                scanStatusBanner = if (cur.isScanning) cur.scanStatusBanner else statusMsg
                            )
                        }
                    }
                }
            }
        }
    }

    fun testGeminiConnection(apiKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingGemini = true, geminiTestStatus = null) }
            val result = geminiClient.probeWorkingFlashModel(apiKey, _uiState.value.settings.geminiModel)
            result.fold(
                onSuccess = { model ->
                    geminiAudioClient.setVerifiedWorkingModel(model)
                    _uiState.update {
                        it.copy(
                            isTestingGemini = false,
                            forceLocalVoiceFallback = false,
                            geminiTestStatus = "연결 성공 · 작동 모델: $model"
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isTestingGemini = false,
                            geminiTestStatus = e.message ?: "연결 실패"
                        )
                    }
                }
            )
        }
    }

    fun testRiotConnection(riotApiKey: String, platform: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingRiot = true, riotTestStatus = null) }
            val result = riotClient.verifyApiKey(riotApiKey, platform)
            result.fold(
                onSuccess = { msg ->
                    riotActivationJob?.cancel()
                    riotActivationJob = null
                    _uiState.update {
                        it.copy(
                            isTestingRiot = false,
                            isWaitingRiotActivation = false,
                            isRiotKeyExpiredError = false,
                            riotTestStatus = msg
                        )
                    }
                    restartAutoSyncLoop()
                },
                onFailure = { e ->
                    val cur = _uiState.value
                    val isSameSavedKey = riotApiKey.trim() == cur.settings.riotApiKey.trim()
                    val isPropagating = e is RiotApiAuthException &&
                        isSameSavedKey &&
                        RiotKeyExtractor.isWithinPropagationWindow(cur.settings.riotKeyUpdatedAtMs)
                    val msg = when {
                        isPropagating -> {
                            val code = (e as RiotApiAuthException).statusCode
                            "발급 직후에는 서버 반영까지 1~2분 걸릴 수 있습니다. 잠시 후 다시 확인해 주세요 (HTTP $code)."
                        }
                        else -> e.message ?: "Riot 키 확인 실패"
                    }
                    _uiState.update {
                        it.copy(
                            isTestingRiot = false,
                            isRiotKeyExpiredError = e is RiotApiAuthException && !isPropagating,
                            riotTestStatus = msg
                        )
                    }
                }
            )
        }
    }

    fun scanLoadingScreen(bitmap: Bitmap) {
        val st = _uiState.value
        val geminiKey = st.settings.geminiApiKey.trim()
        if (geminiKey.isEmpty()) {
            _uiState.update {
                it.copy(scanErrorBanner = "우측 상단 ⚙ 설정에서 Gemini API 키를 먼저 입력해 주세요.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanStatusBanner = "Gemini 로딩화면 인식 중...",
                    scanErrorBanner = null
                )
            }

            val scanRes = geminiClient.analyzeLoadingScreen(
                apiKey = geminiKey,
                preferredModel = st.settings.geminiModel,
                bitmap = bitmap,
                champions = st.allChampions
            )

            scanRes.fold(
                onSuccess = { result ->
                    val detectedSide = detectTeamSideFromRiotId(
                        myRiotId = st.settings.myRiotId,
                        blue = result.blueTeam,
                        red = result.redTeam
                    ) ?: st.ourTeamSide

                    settingsStore.saveTeamSide(detectedSide)
                    val enemyTeam = if (detectedSide == TeamSide.BLUE) result.redTeam else result.blueTeam
                    val baseSlots = slotsFromScanned(enemyTeam)

                    _uiState.update { cur ->
                        cur.copy(
                            ourTeamSide = detectedSide,
                            settings = cur.settings.copy(teamSide = detectedSide),
                            lastScanResult = result,
                            enemies = baseSlots,
                            scanStatusBanner = "인식 완료 (${result.modelUsed}) · 영감 룬 자동 필터링됨",
                            trackerState = JungleTrackerEngine.evaluate(
                                champion = baseSlots.firstOrNull { it.role == EnemyRole.JG }?.champion,
                                ourTeamSide = detectedSide,
                                startSide = cur.enemyStartSide,
                                gameTimeSec = cur.gameTimeSec
                            )
                        )
                    }
                    pushMetaIfSynced()
                    pushAllEnemiesIfSynced()

                    // Tier 1 upgrade: Try Riot Spectator-V5 for 100% Cosmic Insight (8347) confirmation
                    val riotKey = st.settings.riotApiKey.trim()
                    val candidateRiotId = st.settings.myRiotId.takeIf { it.isNotBlank() }
                        ?: (result.blueTeam + result.redTeam).firstOrNull { '#' in it.riotId }?.riotId

                    if (riotKey.isNotEmpty() && !candidateRiotId.isNullOrBlank()) {
                        _uiState.update {
                            it.copy(scanStatusBanner = "Riot API로 우주적 통찰력(8347) 정밀 조회 중...")
                        }
                        val liveRes = riotClient.fetchLiveMatch(
                            riotApiKey = riotKey,
                            riotId = candidateRiotId,
                            platform = st.settings.riotPlatform,
                            champions = st.allChampions
                        )
                        liveRes.fold(
                            onSuccess = { live ->
                                applyLiveMatchResult(live, preserveExistingRoleOrder = true)
                                _uiState.update {
                                    it.copy(
                                        isScanning = false,
                                        scanStatusBanner = "Riot API 연동 완료 · 우통 100% 확정 ✓"
                                    )
                                }
                            },
                            onFailure = {
                                _uiState.update {
                                    it.copy(
                                        isScanning = false,
                                        scanStatusBanner = "로딩 스캔 완료 · 영감 룬 미보유 적 자동 제외됨"
                                    )
                                }
                            }
                        )
                    } else {
                        _uiState.update { it.copy(isScanning = false) }
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            scanStatusBanner = null,
                            scanErrorBanner = e.message ?: "이미지 인식 중 오류가 발생했습니다."
                        )
                    }
                }
            )
        }
    }

    fun syncLiveFromRiot(overrideRiotId: String? = null) {
        val st = _uiState.value
        val riotKey = st.settings.riotApiKey.trim()
        val riotId = overrideRiotId?.trim()?.takeIf { it.isNotEmpty() } ?: st.settings.myRiotId.trim()

        if (riotKey.isEmpty()) {
            _uiState.update {
                it.copy(
                    isRiotKeyExpiredError = true,
                    scanErrorBanner = "Riot API 키가 없습니다. 아래 [🔑 Riot 키 갱신] 버튼으로 발급해 주세요."
                )
            }
            return
        }
        if (riotId.isEmpty()) {
            _uiState.update { it.copy(scanErrorBanner = "소환사명#태그를 입력하면 실시간 게임을 불러옵니다.") }
            return
        }

        if (!overrideRiotId.isNullOrBlank() && overrideRiotId != st.settings.myRiotId) {
            settingsStore.saveApiSettings(
                geminiApiKey = st.settings.geminiApiKey,
                geminiModel = st.settings.geminiModel,
                riotApiKey = riotKey,
                myRiotId = riotId,
                riotPlatform = st.settings.riotPlatform
            )
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanStatusBanner = "Riot 실시간 게임 조회 중 ($riotId)...",
                    scanErrorBanner = null
                )
            }

            val res = riotClient.fetchLiveMatch(
                riotApiKey = riotKey,
                riotId = riotId,
                platform = st.settings.riotPlatform,
                champions = st.allChampions
            )

            res.fold(
                onSuccess = { live ->
                    riotActivationJob?.cancel()
                    riotActivationJob = null
                    val curScreen = _uiState.value.screen
                    if (curScreen == AppScreen.SETUP && live.gameId > 0L) {
                        dismissedGameId = live.gameId
                    }
                    applyLiveMatchResult(
                        live = live,
                        preserveExistingRoleOrder = false,
                        allowAutoStartClock = curScreen == AppScreen.IN_GAME
                    )
                    _uiState.update {
                        it.copy(
                            isScanning = false,
                            isWaitingRiotActivation = false,
                            isRiotKeyExpiredError = false,
                            settings = settingsStore.load(),
                            scanStatusBanner = "Riot 실시간 연동 완료 · 우통 100% 확정 ✓"
                        )
                    }
                    restartAutoSyncLoop()
                },
                onFailure = { e ->
                    val cur = _uiState.value
                    when {
                        e is RiotApiAuthException && cur.isWaitingRiotActivation -> {
                            _uiState.update {
                                it.copy(
                                    isScanning = false,
                                    scanErrorBanner = null,
                                    isRiotKeyExpiredError = false,
                                    scanStatusBanner = "새 Riot 키가 아직 서버 반영 중입니다 (발급 후 1~2분 소요). 잠시 후 다시 눌러주세요."
                                )
                            }
                        }
                        e is RiotApiAuthException && RiotKeyExtractor.isWithinPropagationWindow(cur.settings.riotKeyUpdatedAtMs) -> {
                            _uiState.update {
                                it.copy(
                                    isScanning = false,
                                    isRiotKeyExpiredError = true,
                                    scanStatusBanner = null,
                                    scanErrorBanner = "방금 갱신한 Riot 키가 아직 서버 반영 중일 수 있습니다 (1~2분 소요). 잠시 후 다시 시도해 주세요."
                                )
                            }
                        }
                        e is RiotApiAuthException -> {
                            _uiState.update {
                                it.copy(
                                    isScanning = false,
                                    isRiotKeyExpiredError = true,
                                    scanStatusBanner = null,
                                    scanErrorBanner = "Riot API 키가 만료되었습니다 (HTTP ${e.statusCode}). 아래에서 바로 갱신할 수 있습니다."
                                )
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    isScanning = false,
                                    isRiotKeyExpiredError = false,
                                    scanStatusBanner = null,
                                    scanErrorBanner = e.message ?: "실시간 게임 조회 실패"
                                )
                            }
                        }
                    }
                }
            )
        }
    }

    private fun restartAutoSyncLoop() {
        autoSyncJob?.cancel()
        autoSyncJob = null

        val st = _uiState.value
        val pausedForDuoHost = DuoSyncPolicy.shouldPauseLocalRiotPolling(st.duoState)
        val canWatch = isAppInForeground &&
            !pausedForDuoHost &&
            st.settings.autoDetectMatch &&
            st.settings.riotApiKey.isNotBlank() &&
            st.settings.myRiotId.isNotBlank() &&
            !st.isWaitingRiotActivation &&
            !st.isRiotKeyExpiredError

        if (!canWatch) {
            if (st.isAutoWatchActive) {
                _uiState.update { it.copy(isAutoWatchActive = false) }
            }
            return
        }

        // Never auto-kick manual/offline IN_GAME sessions without a bound Riot gameId
        if (st.screen == AppScreen.IN_GAME && activeGameId == null) {
            if (st.isAutoWatchActive) {
                _uiState.update { it.copy(isAutoWatchActive = false) }
            }
            return
        }

        _uiState.update { it.copy(isAutoWatchActive = true) }

        autoSyncJob = viewModelScope.launch {
            var firstSetupTick = true
            while (isActive) {
                val cur = _uiState.value
                if (!isAppInForeground ||
                    !cur.settings.autoDetectMatch ||
                    cur.settings.riotApiKey.isBlank() ||
                    cur.settings.myRiotId.isBlank() ||
                    cur.isWaitingRiotActivation ||
                    cur.isRiotKeyExpiredError
                ) {
                    _uiState.update { it.copy(isAutoWatchActive = false) }
                    return@launch
                }

                if (cur.screen == AppScreen.SETUP) {
                    if (firstSetupTick) {
                        firstSetupTick = false
                        delay(1500L)
                    } else {
                        delay(MatchAutoSyncPolicy.SETUP_POLL_INTERVAL_SEC * 1000L)
                    }

                    val check = _uiState.value
                    if (!isAppInForeground || check.screen != AppScreen.SETUP || check.isScanning) {
                        continue
                    }

                    val res = riotClient.probeLiveMatch(
                        riotApiKey = check.settings.riotApiKey,
                        riotId = check.settings.myRiotId,
                        platform = check.settings.riotPlatform,
                        champions = check.allChampions
                    )
                    res.fold(
                        onSuccess = { probe ->
                            when (probe) {
                                is LiveMatchProbeResult.Active -> {
                                    val live = probe.match
                                    if (MatchAutoSyncPolicy.shouldAutoEnterMatch(live.gameId, dismissedGameId)) {
                                        val est = MatchAutoSyncPolicy.estimateMidGameClockSec(
                                            gameStartTimeMs = live.gameStartTimeMs,
                                            gameLengthSec = live.gameLengthSec,
                                            nowEpochMs = System.currentTimeMillis()
                                        )
                                        val banner = if (est != null) {
                                            "진행 중 게임 감지 · 시간 ${FlashCalculator.formatClockMinSec(est)} 동기화"
                                        } else {
                                            "게임 감지 · 아나운서 음성('협곡에 오신 것을...') 대기 중"
                                        }
                                        resetMatchStateForNewGame(live, banner)
                                        firstSetupTick = false
                                    }
                                }
                                LiveMatchProbeResult.NotInGame -> {
                                    dismissedGameId = null
                                }
                            }
                        },
                        onFailure = { e ->
                            when (e) {
                                is RiotApiAuthException -> {
                                    if (RiotKeyExtractor.isWithinPropagationWindow(check.settings.riotKeyUpdatedAtMs)) {
                                        delay(15_000L)
                                    } else {
                                        _uiState.update {
                                            it.copy(
                                                isRiotKeyExpiredError = true,
                                                isAutoWatchActive = false,
                                                scanErrorBanner = "Riot API 키가 만료되었습니다. 갱신 후 자동 감지가 재개됩니다."
                                            )
                                        }
                                        return@launch
                                    }
                                }
                                is RiotRateLimitException -> {
                                    val waitSec = (e.retryAfterSec ?: MatchAutoSyncPolicy.RATE_LIMIT_BACKOFF_SEC)
                                        .coerceIn(15, 180)
                                    delay(waitSec * 1000L)
                                }
                                else -> {
                                    delay(MatchAutoSyncPolicy.TRANSIENT_ERROR_BACKOFF_SEC * 1000L)
                                }
                            }
                        }
                    )
                } else {
                    // IN_GAME: surrender/remake-aware end detection + loading->live clock sync
                    if (activeGameId == null) {
                        _uiState.update { it.copy(isAutoWatchActive = false) }
                        return@launch
                    }

                    val wallElapsedSec = ((SystemClock.elapsedRealtime() - activeGameBoundAtElapsedMs) / 1000L)
                        .toInt()
                        .coerceAtLeast(0)
                    val effectiveElapsedSec = maxOf(cur.gameTimeSec, wallElapsedSec)
                    val decision = MatchAutoSyncPolicy.nextInGamePoll(
                        effectiveElapsedSec = effectiveElapsedSec,
                        hasClockSynced = hasClockAutoSynced,
                        isClockManuallyAdjusted = isClockManuallyAdjusted,
                        loadingSyncAttempts = loadingClockSyncAttempts,
                        consecutiveNotFoundCount = consecutiveNotFoundCount
                    )
                    delay(decision.delaySec * 1000L)

                    val check = _uiState.value
                    if (!isAppInForeground ||
                        check.screen != AppScreen.IN_GAME ||
                        activeGameId == null ||
                        check.isScanning
                    ) {
                        continue
                    }

                    val res = riotClient.probeLiveMatch(
                        riotApiKey = check.settings.riotApiKey,
                        riotId = check.settings.myRiotId,
                        platform = check.settings.riotPlatform,
                        champions = check.allChampions
                    )
                    res.fold(
                        onSuccess = { probe ->
                            when (probe) {
                                is LiveMatchProbeResult.Active -> {
                                    val live = probe.match
                                    consecutiveNotFoundCount = 0
                                    if (live.gameId > 0L && activeGameId != null && live.gameId != activeGameId) {
                                        resetMatchStateForNewGame(live, "새 게임 감지 · 라인업 자동 갱신")
                                    }
                                }
                                LiveMatchProbeResult.NotInGame -> {
                                    consecutiveNotFoundCount++
                                    if (MatchAutoSyncPolicy.shouldConfirmGameEnded(consecutiveNotFoundCount)) {
                                        handleAutoGameEnded()
                                        firstSetupTick = false
                                    }
                                }
                            }
                        },
                        onFailure = { e ->
                            when (e) {
                                is RiotApiAuthException -> {
                                    _uiState.update {
                                        it.copy(
                                            isRiotKeyExpiredError = true,
                                            isAutoWatchActive = false
                                        )
                                    }
                                    return@launch
                                }
                                is RiotRateLimitException -> {
                                    val waitSec = (e.retryAfterSec ?: MatchAutoSyncPolicy.RATE_LIMIT_BACKOFF_SEC)
                                        .coerceIn(15, 180)
                                    delay(waitSec * 1000L)
                                }
                                else -> {
                                    delay(MatchAutoSyncPolicy.TRANSIENT_ERROR_BACKOFF_SEC * 1000L)
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    private fun resetMatchStateForNewGame(live: LiveMatchResult, banner: String) {
        val now = SystemClock.elapsedRealtime()
        gameClockBaseSec = 0
        gameClockAnchorElapsedMs = now
        lastAlertLevel = GankAlertLevel.SAFE
        firedMilestones.clear()
        firedObjectiveBriefings.clear()
        announced30sEventIds.clear()
        announcedUpEventIds.clear()
        announcedUltUpEventIds.clear()
        isClockManuallyAdjusted = false
        hasClockAutoSynced = false
        loadingClockSyncAttempts = 0
        consecutiveNotFoundCount = 0
        dismissedGameId = null

        _uiState.update { cur ->
            cur.copy(
                enemyStartSide = EnemyStartSide.UNKNOWN,
                sightedZone = SightedZone.NONE,
                sightedAtGameSec = 0,
                gameTimeSec = 0,
                isGameClockRunning = false,
                objectives = ObjectiveState(),
                scanErrorBanner = null
            )
        }
        applyLiveMatchResult(
            live = live,
            preserveExistingRoleOrder = false,
            allowAutoStartClock = true
        )
        _uiState.update { cur ->
            cur.copy(
                screen = AppScreen.IN_GAME,
                scanStatusBanner = banner,
                scanErrorBanner = null
            )
        }
        alertController.triggerUiConfirm(_uiState.value.settings.alertMode)
        showVoiceBanner(banner, isError = false)
        localMatchResetNonce++
        pushFullMatchStateIfSynced()
    }

    private fun handleAutoGameEnded() {
        val now = SystemClock.elapsedRealtime()
        gameClockBaseSec = 0
        gameClockAnchorElapsedMs = now
        lastAlertLevel = GankAlertLevel.SAFE
        firedMilestones.clear()
        firedObjectiveBriefings.clear()
        announced30sEventIds.clear()
        announcedUpEventIds.clear()
        announcedUltUpEventIds.clear()
        activeGameId = null
        activeGameBoundAtElapsedMs = 0L
        dismissedGameId = null
        hasClockAutoSynced = false
        isClockManuallyAdjusted = false
        loadingClockSyncAttempts = 0
        consecutiveNotFoundCount = 0

        val alertMode = _uiState.value.settings.alertMode
        _uiState.update { cur ->
            val blankEnemies = EnemyRole.entries.map { EnemySlot(role = it) }
            cur.copy(
                screen = AppScreen.SETUP,
                enemies = blankEnemies,
                lastScanResult = null,
                enemyStartSide = EnemyStartSide.UNKNOWN,
                sightedZone = SightedZone.NONE,
                sightedAtGameSec = 0,
                gameTimeSec = 0,
                isGameClockRunning = false,
                objectives = ObjectiveState(),
                isVoiceListening = false,
                isVoiceSpeechActive = false,
                isAnalyzingVoice = false,
                lastVoiceFeedback = null,
                scanStatusBanner = "게임 종료 감지 · 다음 게임 시작 자동 대기 중",
                scanErrorBanner = null,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = null,
                    ourTeamSide = cur.ourTeamSide,
                    startSide = EnemyStartSide.UNKNOWN,
                    gameTimeSec = 0
                )
            )
        }
        alertController.triggerUiConfirm(alertMode)
        localMatchResetNonce++
        pushFullMatchStateIfSynced()
    }

    private fun syncGameClockFromVoice(
        targetSec: Int,
        utteranceStartElapsedMs: Long?,
        allowMidSyncCalibration: Boolean = false
    ): Boolean {
        val st = _uiState.value
        val now = SystemClock.elapsedRealtime()
        val anchor = utteranceStartElapsedMs?.coerceAtMost(now) ?: now
        val elapsedSinceUtterance = ((now - anchor) / 1000L).toInt().coerceAtLeast(0)
        val desiredNowSec = targetSec + elapsedSinceUtterance

        val allowed = when (targetSec) {
            0 -> !st.isGameClockRunning && st.gameTimeSec == 0
            30 -> (!st.isGameClockRunning && st.gameTimeSec == 0) ||
                (allowMidSyncCalibration &&
                    st.isGameClockRunning &&
                    !isClockManuallyAdjusted &&
                    st.gameTimeSec in 15..48 &&
                    kotlin.math.abs(st.gameTimeSec - desiredNowSec) >= 2)
            55 -> !st.isGameClockRunning || st.gameTimeSec < 75
            else -> false
        }
        if (!allowed) return false

        gameClockBaseSec = targetSec
        gameClockAnchorElapsedMs = anchor
        hasClockAutoSynced = true

        _uiState.update { cur ->
            cur.copy(
                gameTimeSec = desiredNowSec,
                isGameClockRunning = true,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = cur.enemyJungler,
                    ourTeamSide = cur.ourTeamSide,
                    startSide = cur.enemyStartSide,
                    gameTimeSec = desiredNowSec
                )
            )
        }
        pushClockIfSynced()
        return true
    }

    private fun applyLiveMatchResult(
        live: LiveMatchResult,
        preserveExistingRoleOrder: Boolean = false,
        allowAutoStartClock: Boolean = false
    ) {
        val now = SystemClock.elapsedRealtime()
        settingsStore.saveTeamSide(live.ourTeamSide)
        activeGameId = live.gameId.takeIf { it > 0L }
        activeGameBoundAtElapsedMs = now

        val estimatedSec = MatchAutoSyncPolicy.estimateMidGameClockSec(
            gameStartTimeMs = live.gameStartTimeMs,
            gameLengthSec = live.gameLengthSec,
            nowEpochMs = System.currentTimeMillis()
        )
        val shouldApplyClock = !isClockManuallyAdjusted && estimatedSec != null
        if (shouldApplyClock) {
            gameClockBaseSec = estimatedSec!!
            gameClockAnchorElapsedMs = now
            hasClockAutoSynced = true
        }
        _uiState.update { cur ->
            val nextTime = if (shouldApplyClock) estimatedSec!! else cur.gameTimeSec
            val nextRunning = when {
                shouldApplyClock && allowAutoStartClock -> true
                else -> cur.isGameClockRunning
            }

            // If loading screen already placed champions in exact TOP/JG/MID/BOT/SUP order,
            // match Riot Spectator slots by championId to preserve lane positions while upgrading perks/spells.
            val mergedEnemies = if (preserveExistingRoleOrder && cur.enemies.count { it.champion != null } >= 4) {
                val byChampId = live.enemies.filter { it.champion != null }.associateBy { it.champion!!.id }
                val matchedCount = cur.enemies.count { it.champion != null && byChampId.containsKey(it.champion.id) }
                if (matchedCount >= 3) {
                    cur.enemies.map { existing ->
                        val riotSlot = existing.champion?.id?.let { byChampId[it] }
                        if (riotSlot != null) {
                            existing.copy(
                                riotId = riotSlot.riotId ?: existing.riotId,
                                hasFlashSpell = riotSlot.hasFlashSpell,
                                hasCosmicInsight = riotSlot.hasCosmicInsight,
                                cosmicSource = CosmicSource.RIOT_CONFIRMED,
                                hasUltimateHunter = riotSlot.hasUltimateHunter
                            )
                        } else {
                            existing
                        }
                    }
                } else {
                    live.enemies
                }
            } else {
                live.enemies
            }

            val jgChamp = mergedEnemies.firstOrNull { it.role == EnemyRole.JG }?.champion ?: live.enemyJungler
            cur.copy(
                ourTeamSide = live.ourTeamSide,
                settings = cur.settings.copy(teamSide = live.ourTeamSide),
                enemies = mergedEnemies,
                gameTimeSec = nextTime,
                isGameClockRunning = nextRunning,
                trackerState = JungleTrackerEngine.evaluate(
                    champion = jgChamp,
                    ourTeamSide = live.ourTeamSide,
                    startSide = cur.enemyStartSide,
                    gameTimeSec = nextTime
                )
            )
        }
        pushMetaIfSynced()
        pushAllEnemiesIfSynced()
        if (shouldApplyClock) pushClockIfSynced()
    }

    private fun detectTeamSideFromRiotId(
        myRiotId: String,
        blue: List<ScannedPlayer>,
        red: List<ScannedPlayer>
    ): TeamSide? {
        val target = myRiotId.substringBefore('#').lowercase().replace(" ", "")
        if (target.length < 2) return null
        if (blue.any { it.riotId.substringBefore('#').lowercase().replace(" ", "").contains(target) }) {
            return TeamSide.BLUE
        }
        if (red.any { it.riotId.substringBefore('#').lowercase().replace(" ", "").contains(target) }) {
            return TeamSide.RED
        }
        return null
    }

    private fun slotsFromScanned(players: List<ScannedPlayer>): List<EnemySlot> {
        val roles = EnemyRole.entries
        val mapped = players.take(5).mapIndexed { index, p ->
            val role = p.role
            val cosmicSource = if (p.hasInspirationTree) {
                CosmicSource.INSPIRATION_CANDIDATE
            } else {
                CosmicSource.NO_INSPIRATION
            }
            // JG & SUP with Inspiration tree almost always run Cosmic Insight; laners stay toggleable candidate
            val defaultCosmicOn = p.hasInspirationTree && (p.hasSmite || role == EnemyRole.JG || role == EnemyRole.SUP)
            EnemySlot(
                role = role,
                champion = p.champion,
                riotId = p.riotId.takeIf { it.isNotBlank() },
                hasFlashSpell = p.hasFlash,
                hasCosmicInsight = defaultCosmicOn,
                cosmicSource = cosmicSource
            )
        }
        // Ensure Smite holder is placed in JG slot if not already at index 1
        val smiteIdx = players.indexOfFirst { it.hasSmite }
        if (smiteIdx in mapped.indices && smiteIdx != 1 && mapped.size == 5) {
            val mutable = mapped.toMutableList()
            val smiteSlot = mutable[smiteIdx]
            mutable[smiteIdx] = mutable[1]
            mutable[1] = smiteSlot
            return mutable.mapIndexed { idx, slot -> slot.copy(role = roles[idx]) }
        }
        return if (mapped.size == 5) mapped else EnemyRole.entries.mapIndexed { idx, role ->
            mapped.getOrNull(idx)?.copy(role = role) ?: EnemySlot(role = role)
        }
    }

    // =========================================================================
    // Firebase RTDB Real-time Duo Sync
    // =========================================================================

    fun clearDuoError() {
        _uiState.update { it.copy(duoState = it.duoState.copy(errorMessage = null)) }
    }

    fun createDuoRoom() {
        if (_uiState.value.duoState.connectionState == DuoConnectionState.CONNECTING) return
        resetRemoteSyncWatermarks()
        _uiState.update {
            it.copy(
                duoState = it.duoState.copy(
                    connectionState = DuoConnectionState.CONNECTING,
                    errorMessage = null
                )
            )
        }
        viewModelScope.launch {
            val st = _uiState.value
            val nowElapsed = SystemClock.elapsedRealtime()
            val nowEpoch = System.currentTimeMillis()
            val offset = duoSyncClient.currentServerTimeOffsetMs()
            val clockAnchorServerMs = if (st.isGameClockRunning) {
                DuoSyncPolicy.elapsedToServerMs(gameClockAnchorElapsedMs, nowElapsed, nowEpoch, offset)
            } else 0L
            val flashServerMap = st.enemies.associate { slot ->
                slot.role to slot.flashCastElapsedMs?.let {
                    DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
                }
            }
            val ultServerMap = st.enemies.associate { slot ->
                slot.role to slot.ultCastElapsedMs?.let {
                    DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
                }
            }
            val dragonServerMs = st.objectives.dragonDownElapsedMs?.let {
                DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
            }
            val baronServerMs = st.objectives.baronDownElapsedMs?.let {
                DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
            }

            val res = duoSyncClient.createRoom(
                screen = st.screen.name,
                ourTeamSide = st.ourTeamSide,
                activeGameId = activeGameId ?: 0L,
                matchResetNonce = localMatchResetNonce,
                clockRunning = st.isGameClockRunning,
                clockBaseSec = gameClockBaseSec,
                clockAnchorServerMs = clockAnchorServerMs,
                enemies = st.enemies,
                enemyFlashServerMs = flashServerMap,
                enemyUltServerMs = ultServerMap,
                startSide = st.enemyStartSide,
                sightedZone = st.sightedZone,
                sightedAtGameSec = st.sightedAtGameSec,
                objectives = st.objectives,
                dragonDownServerMs = dragonServerMs,
                baronDownServerMs = baronServerMs,
                onSnapshot = ::applyRemoteRoomSnapshot,
                onConnectionChanged = ::onDuoConnectionStateChanged
            )
            res.fold(
                onSuccess = { (code, uid) ->
                    settingsStore.saveLastDuoRoomCode(code)
                    _uiState.update { cur ->
                        cur.copy(
                            settings = cur.settings.copy(lastDuoRoomCode = code),
                            duoState = DuoUiState(
                                connectionState = DuoConnectionState.CONNECTED,
                                roomCode = code,
                                myUid = uid,
                                myRole = DuoMemberRole.HOST,
                                hostUid = uid,
                                isPartnerOnline = false,
                                onlineMemberCount = 1,
                                serverTimeOffsetMs = duoSyncClient.currentServerTimeOffsetMs(),
                                errorMessage = null
                            )
                        )
                    }
                    showVoiceBanner("듀오 방 생성됨 · 코드 $code", isError = false)
                    restartAutoSyncLoop()
                },
                onFailure = { err ->
                    _uiState.update { cur ->
                        cur.copy(
                            duoState = cur.duoState.copy(
                                connectionState = DuoConnectionState.ERROR,
                                errorMessage = err.message ?: "듀오 방 생성에 실패했습니다."
                            )
                        )
                    }
                }
            )
        }
    }

    fun joinDuoRoom(rawCode: String) {
        if (_uiState.value.duoState.connectionState == DuoConnectionState.CONNECTING) return
        val normalized = DuoSyncPolicy.normalizeRoomCode(rawCode)
        if (!DuoSyncPolicy.isValidRoomCode(normalized)) {
            _uiState.update {
                it.copy(
                    duoState = it.duoState.copy(
                        connectionState = DuoConnectionState.ERROR,
                        errorMessage = "6자리 방 코드를 정확히 입력해 주세요."
                    )
                )
            }
            return
        }
        resetRemoteSyncWatermarks()
        _uiState.update {
            it.copy(
                duoState = it.duoState.copy(
                    connectionState = DuoConnectionState.CONNECTING,
                    errorMessage = null
                )
            )
        }
        viewModelScope.launch {
            val res = duoSyncClient.joinRoom(
                rawCode = normalized,
                onSnapshot = ::applyRemoteRoomSnapshot,
                onConnectionChanged = ::onDuoConnectionStateChanged
            )
            res.fold(
                onSuccess = { (code, uid, role) ->
                    settingsStore.saveLastDuoRoomCode(code)
                    _uiState.update { cur ->
                        cur.copy(
                            settings = cur.settings.copy(lastDuoRoomCode = code),
                            duoState = DuoUiState(
                                connectionState = DuoConnectionState.CONNECTED,
                                roomCode = code,
                                myUid = uid,
                                myRole = role,
                                hostUid = if (role == DuoMemberRole.HOST) uid else "",
                                isPartnerOnline = false,
                                onlineMemberCount = 1,
                                serverTimeOffsetMs = duoSyncClient.currentServerTimeOffsetMs(),
                                errorMessage = null
                            )
                        )
                    }
                    showVoiceBanner("듀오 방 연결됨 · $code", isError = false)
                    restartAutoSyncLoop()
                },
                onFailure = { err ->
                    _uiState.update { cur ->
                        cur.copy(
                            duoState = cur.duoState.copy(
                                connectionState = DuoConnectionState.ERROR,
                                errorMessage = err.message ?: "듀오 방 참여에 실패했습니다."
                            )
                        )
                    }
                }
            )
        }
    }

    fun leaveDuoRoom() {
        duoSyncClient.leaveRoom()
        resetRemoteSyncWatermarks()
        _uiState.update { it.copy(duoState = DuoUiState()) }
        showVoiceBanner("듀오 방에서 나왔습니다", isError = false)
        restartAutoSyncLoop()
    }

    private fun onDuoConnectionStateChanged(state: DuoConnectionState, offsetMs: Long) {
        val prevPaused = DuoSyncPolicy.shouldPauseLocalRiotPolling(_uiState.value.duoState)
        _uiState.update { cur ->
            if (cur.duoState.roomCode.isBlank()) cur
            else cur.copy(
                duoState = cur.duoState.copy(
                    connectionState = state,
                    serverTimeOffsetMs = offsetMs
                )
            )
        }
        val nextPaused = DuoSyncPolicy.shouldPauseLocalRiotPolling(_uiState.value.duoState)
        if (prevPaused != nextPaused) {
            restartAutoSyncLoop()
        }
    }

    private fun resetRemoteSyncWatermarks() {
        lastRemoteResetNonce = 0L
        lastRemoteMetaAt = 0L
        lastRemoteClockAt = 0L
        lastRemoteJungleAt = 0L
        lastRemoteDragonAt = 0L
        lastRemoteBaronAt = 0L
        lastRemoteObjCountAt = 0L
        lastRemoteFlashAt.clear()
        lastRemoteUltAt.clear()
        lastRemoteConfigAt.clear()
    }

    private fun applyRemoteRoomSnapshot(snapshot: DuoRoomSnapshot) {
        val myUid = _uiState.value.duoState.myUid.ifBlank { duoSyncClient.currentUid().orEmpty() }
        if (myUid.isBlank()) return

        val prevDuo = _uiState.value.duoState
        val prevPaused = DuoSyncPolicy.shouldPauseLocalRiotPolling(prevDuo)

        val hostUid = snapshot.meta?.hostUid.orEmpty().ifBlank { prevDuo.hostUid }
        val myRole = if (hostUid.isNotEmpty() && hostUid == myUid) DuoMemberRole.HOST else DuoMemberRole.GUEST
        val onlineCount = snapshot.members.values.count { it.online }
        val partnerOnline = snapshot.members.any { (uid, m) -> uid != myUid && m.online }
        val offsetMs = duoSyncClient.currentServerTimeOffsetMs()

        val updatedDuo = prevDuo.copy(
            roomCode = snapshot.roomCode,
            myUid = myUid,
            myRole = myRole,
            hostUid = hostUid,
            isPartnerOnline = partnerOnline,
            onlineMemberCount = onlineCount,
            serverTimeOffsetMs = offsetMs
        )

        _uiState.update { it.copy(duoState = updatedDuo) }
        if (prevPaused != DuoSyncPolicy.shouldPauseLocalRiotPolling(updatedDuo)) {
            restartAutoSyncLoop()
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        var pendingBanner: String? = null
        var playConfirmTone = false

        isApplyingRemoteSync = true
        try {
            val curBefore = _uiState.value

            // 1. Meta & Screen transitions / Reset Nonce
            snapshot.meta?.let { meta ->
                val isSelfMeta = meta.updatedBy.isNotEmpty() && meta.updatedBy == myUid
                val isNewerMeta = meta.updatedAt > lastRemoteMetaAt
                if (!isSelfMeta && isNewerMeta) {
                    lastRemoteMetaAt = meta.updatedAt
                    val side = runCatching { TeamSide.valueOf(meta.ourTeamSide) }.getOrDefault(curBefore.ourTeamSide)
                    val targetScreen = if (meta.screen == AppScreen.IN_GAME.name) AppScreen.IN_GAME else AppScreen.SETUP
                    val didReset = meta.matchResetNonce > lastRemoteResetNonce
                    if (didReset) {
                        lastRemoteResetNonce = meta.matchResetNonce
                        localMatchResetNonce = maxOf(localMatchResetNonce, meta.matchResetNonce)
                        lastAlertLevel = GankAlertLevel.SAFE
                        firedMilestones.clear()
                        firedObjectiveBriefings.clear()
                        announced30sEventIds.clear()
                        announcedUpEventIds.clear()
                        announcedUltUpEventIds.clear()
                        hasClockAutoSynced = false
                        isClockManuallyAdjusted = false
                    }
                    if (meta.activeGameId > 0L) {
                        activeGameId = meta.activeGameId
                    }
                    val screenChanged = targetScreen != curBefore.screen
                    if (screenChanged && targetScreen == AppScreen.IN_GAME) {
                        lastAlertLevel = GankAlertLevel.SAFE
                        firedMilestones.clear()
                        firedObjectiveBriefings.clear()
                        announced30sEventIds.clear()
                        announcedUpEventIds.clear()
                        announcedUltUpEventIds.clear()
                        pendingBanner = "듀오 → 게임 화면 진입"
                        playConfirmTone = true
                    } else if (screenChanged && targetScreen == AppScreen.SETUP && myRole == DuoMemberRole.GUEST) {
                        pendingBanner = if (didReset) "듀오 → 게임 종료 감지" else "듀오 → 대기 화면으로 이동"
                    }
                    _uiState.update { st ->
                        st.copy(
                            ourTeamSide = side,
                            screen = if (myRole == DuoMemberRole.GUEST || targetScreen == AppScreen.IN_GAME) targetScreen else st.screen,
                            scanStatusBanner = if (screenChanged && targetScreen == AppScreen.SETUP && didReset) {
                                "듀오 방장 게임 종료 감지 · 대기 중"
                            } else st.scanStatusBanner
                        )
                    }
                } else if (meta.matchResetNonce > lastRemoteResetNonce) {
                    lastRemoteResetNonce = meta.matchResetNonce
                    localMatchResetNonce = maxOf(localMatchResetNonce, meta.matchResetNonce)
                }
            }

            // 2. Clock sync
            snapshot.clock?.let { clock ->
                val decision = DuoSyncPolicy.resolveClockMerge(
                    remote = clock,
                    myUid = myUid,
                    lastAppliedClockAt = lastRemoteClockAt,
                    nowElapsedMs = nowElapsed,
                    nowEpochMs = nowEpoch,
                    serverTimeOffsetMs = offsetMs
                )
                if (clock.updatedAt > lastRemoteClockAt && clock.updatedBy != myUid) {
                    lastRemoteClockAt = clock.updatedAt
                }
                if (decision.shouldApply) {
                    gameClockBaseSec = decision.baseSec
                    gameClockAnchorElapsedMs = decision.anchorElapsedMs
                    _uiState.update { st ->
                        st.copy(
                            gameTimeSec = decision.currentGameSec,
                            isGameClockRunning = decision.running,
                            trackerState = JungleTrackerEngine.evaluate(
                                champion = st.enemyJungler,
                                ourTeamSide = st.ourTeamSide,
                                startSide = st.enemyStartSide,
                                gameTimeSec = decision.currentGameSec
                            )
                        )
                    }
                    if (pendingBanner == null && _uiState.value.screen == AppScreen.IN_GAME) {
                        pendingBanner = decision.bannerMessage
                    }
                }
            }

            // 3. Enemies (config + Flash + Ult)
            val currentState = _uiState.value
            val champsById = currentState.allChampions.associateBy { it.id }
            var enemiesMutated = false
            val mergedEnemies = currentState.enemies.map { localSlot ->
                val remote = snapshot.enemies[localSlot.role] ?: return@map localSlot
                var nextSlot = localSlot

                // Config merge (champion, riotId, flash spell, runes, boots, ultRank)
                val prevConfigAt = lastRemoteConfigAt[localSlot.role] ?: 0L
                if (remote.configUpdatedAt > prevConfigAt && remote.configUpdatedBy != myUid) {
                    lastRemoteConfigAt[localSlot.role] = remote.configUpdatedAt
                    val champ = remote.championId.takeIf { it.isNotBlank() }?.let { champsById[it] }
                    val cosmicSource = runCatching { CosmicSource.valueOf(remote.cosmicSource) }
                        .getOrDefault(CosmicSource.MANUAL_OFF)
                    nextSlot = nextSlot.copy(
                        champion = champ,
                        riotId = remote.riotId.takeIf { it.isNotBlank() },
                        hasFlashSpell = remote.hasFlashSpell,
                        hasCosmicInsight = remote.hasCosmicInsight,
                        cosmicSource = cosmicSource,
                        hasUltimateHunter = remote.hasUltimateHunter,
                        hasLucidityBoots = remote.hasLucidityBoots,
                        ultRankOverride = remote.ultRankOverride
                    )
                    enemiesMutated = true
                }

                // Flash merge
                val prevFlashAt = lastRemoteFlashAt[localSlot.role] ?: 0L
                val flashDecision = DuoSyncPolicy.resolveFlashMerge(
                    localSlot = nextSlot,
                    remote = remote,
                    myUid = myUid,
                    lastAppliedFlashAt = prevFlashAt,
                    nowElapsedMs = nowElapsed,
                    nowEpochMs = nowEpoch,
                    serverTimeOffsetMs = offsetMs
                )
                if (remote.flashUpdatedAt > prevFlashAt && remote.flashUpdatedBy != myUid) {
                    lastRemoteFlashAt[localSlot.role] = remote.flashUpdatedAt
                }
                if (flashDecision.shouldApply) {
                    if (flashDecision.castElapsedMs == null) {
                        announced30sEventIds.remove(localSlot.role)
                        announcedUpEventIds.remove(localSlot.role)
                    }
                    nextSlot = nextSlot.copy(
                        flashCastElapsedMs = flashDecision.castElapsedMs,
                        flashCastGameSec = flashDecision.castGameSec,
                        flashEventId = flashDecision.eventId
                    )
                    enemiesMutated = true
                    if (!flashDecision.suppressBanner && flashDecision.bannerMessage != null) {
                        pendingBanner = flashDecision.bannerMessage
                        if (flashDecision.shouldPlayConfirmTone) playConfirmTone = true
                    }
                }

                // Ult merge
                val prevUltAt = lastRemoteUltAt[localSlot.role] ?: 0L
                val ultDecision = DuoSyncPolicy.resolveUltMerge(
                    localSlot = nextSlot,
                    remote = remote,
                    myUid = myUid,
                    lastAppliedUltAt = prevUltAt,
                    currentGameTimeSec = _uiState.value.gameTimeSec,
                    nowElapsedMs = nowElapsed,
                    nowEpochMs = nowEpoch,
                    serverTimeOffsetMs = offsetMs
                )
                if (remote.ultUpdatedAt > prevUltAt && remote.ultUpdatedBy != myUid) {
                    lastRemoteUltAt[localSlot.role] = remote.ultUpdatedAt
                }
                if (ultDecision.shouldApply) {
                    if (ultDecision.castElapsedMs == null) {
                        announcedUltUpEventIds.remove(localSlot.role)
                    }
                    nextSlot = nextSlot.copy(
                        ultCastElapsedMs = ultDecision.castElapsedMs,
                        ultCastGameSec = ultDecision.castGameSec,
                        ultEventId = ultDecision.eventId
                    )
                    enemiesMutated = true
                    if (!ultDecision.suppressBanner && ultDecision.bannerMessage != null) {
                        pendingBanner = ultDecision.bannerMessage
                        if (ultDecision.shouldPlayConfirmTone) playConfirmTone = true
                    }
                }

                nextSlot
            }

            if (enemiesMutated) {
                _uiState.update { st ->
                    st.copy(
                        enemies = mergedEnemies,
                        trackerState = JungleTrackerEngine.evaluate(
                            champion = mergedEnemies.firstOrNull { it.role == EnemyRole.JG }?.champion,
                            ourTeamSide = st.ourTeamSide,
                            startSide = st.enemyStartSide,
                            gameTimeSec = st.gameTimeSec
                        )
                    )
                }
            }

            // 4. Jungle tracking
            snapshot.jungle?.let { jg ->
                if (jg.updatedAt > lastRemoteJungleAt && jg.updatedBy != myUid) {
                    lastRemoteJungleAt = jg.updatedAt
                    val side = runCatching { EnemyStartSide.valueOf(jg.enemyStartSide) }
                        .getOrDefault(EnemyStartSide.UNKNOWN)
                    val zone = runCatching { SightedZone.valueOf(jg.sightedZone) }
                        .getOrDefault(SightedZone.NONE)
                    _uiState.update { st ->
                        st.copy(
                            enemyStartSide = side,
                            sightedZone = zone,
                            sightedAtGameSec = jg.sightedAtGameSec,
                            trackerState = JungleTrackerEngine.evaluate(
                                champion = st.enemyJungler,
                                ourTeamSide = st.ourTeamSide,
                                startSide = side,
                                gameTimeSec = st.gameTimeSec
                            )
                        )
                    }
                }
            }

            // 5. Objectives
            snapshot.objectives?.let { obj ->
                var nextObj = _uiState.value.objectives
                var objChanged = false

                if (obj.countUpdatedAt > lastRemoteObjCountAt && obj.countUpdatedBy != myUid) {
                    lastRemoteObjCountAt = obj.countUpdatedAt
                    nextObj = nextObj.copy(
                        allyDragonCount = obj.allyDragonCount.coerceIn(0, 4),
                        enemyDragonCount = obj.enemyDragonCount.coerceIn(0, 4),
                        isElderPhase = obj.isElderPhase || obj.allyDragonCount >= 4 || obj.enemyDragonCount >= 4
                    )
                    objChanged = true
                }
                if (obj.dragonUpdatedAt > lastRemoteDragonAt && obj.dragonUpdatedBy != myUid) {
                    lastRemoteDragonAt = obj.dragonUpdatedAt
                    firedObjectiveBriefings.removeAll { it.startsWith("dragon:") }
                    val elapsedMs = obj.dragonDownServerMs?.let {
                        DuoSyncPolicy.serverToElapsedMs(it, nowElapsed, nowEpoch, offsetMs)
                    }
                    nextObj = nextObj.copy(
                        allyDragonCount = obj.allyDragonCount.coerceIn(0, 4),
                        enemyDragonCount = obj.enemyDragonCount.coerceIn(0, 4),
                        isElderPhase = obj.isElderPhase || obj.allyDragonCount >= 4 || obj.enemyDragonCount >= 4,
                        dragonDownElapsedMs = elapsedMs,
                        dragonDownGameSec = obj.dragonDownGameSec,
                        dragonEventId = obj.dragonEventId
                    )
                    objChanged = true
                    if (elapsedMs != null) {
                        pendingBanner = "듀오 → 용 타이머 동기화"
                        playConfirmTone = true
                    } else if (_uiState.value.objectives.isDragonOnRespawn) {
                        pendingBanner = "듀오 → 용 타이머 취소"
                    }
                }
                if (obj.baronUpdatedAt > lastRemoteBaronAt && obj.baronUpdatedBy != myUid) {
                    lastRemoteBaronAt = obj.baronUpdatedAt
                    firedObjectiveBriefings.removeAll { it.startsWith("baron:") }
                    val elapsedMs = obj.baronDownServerMs?.let {
                        DuoSyncPolicy.serverToElapsedMs(it, nowElapsed, nowEpoch, offsetMs)
                    }
                    nextObj = nextObj.copy(
                        baronDownElapsedMs = elapsedMs,
                        baronDownGameSec = obj.baronDownGameSec,
                        baronEventId = obj.baronEventId
                    )
                    objChanged = true
                    if (elapsedMs != null) {
                        pendingBanner = "듀오 → 바론 타이머 동기화"
                        playConfirmTone = true
                    } else if (_uiState.value.objectives.isBaronOnRespawn) {
                        pendingBanner = "듀오 → 바론 타이머 취소"
                    }
                }
                if (objChanged) {
                    _uiState.update { it.copy(objectives = nextObj) }
                }
            }
        } finally {
            isApplyingRemoteSync = false
        }

        if (playConfirmTone) {
            alertController.triggerUiConfirm(_uiState.value.settings.alertMode)
        }
        if (pendingBanner != null) {
            showVoiceBanner(pendingBanner, isError = false)
        }
    }

    private fun pushMetaIfSynced() {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        duoSyncClient.pushMeta(
            screen = st.screen.name,
            ourTeamSide = st.ourTeamSide,
            activeGameId = activeGameId ?: 0L,
            matchResetNonce = localMatchResetNonce,
            updatedBy = st.duoState.myUid
        )
    }

    private fun pushClockIfSynced() {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        val offset = duoSyncClient.currentServerTimeOffsetMs()
        val anchorServerMs = if (st.isGameClockRunning) {
            DuoSyncPolicy.elapsedToServerMs(gameClockAnchorElapsedMs, nowElapsed, nowEpoch, offset)
        } else 0L
        duoSyncClient.pushClock(
            running = st.isGameClockRunning,
            baseSec = if (st.isGameClockRunning) gameClockBaseSec else st.gameTimeSec,
            anchorServerMs = anchorServerMs,
            updatedBy = st.duoState.myUid
        )
    }

    private fun pushEnemyFlashIfSynced(role: EnemyRole) {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        val slot = st.enemies.firstOrNull { it.role == role } ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        val offset = duoSyncClient.currentServerTimeOffsetMs()
        val serverMs = slot.flashCastElapsedMs?.let {
            DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
        }
        duoSyncClient.pushEnemyFlash(
            role = role,
            castServerMs = serverMs,
            castGameSec = slot.flashCastGameSec,
            eventId = slot.flashEventId,
            updatedBy = st.duoState.myUid
        )
    }

    private fun pushEnemyUltIfSynced(role: EnemyRole) {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        val slot = st.enemies.firstOrNull { it.role == role } ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        val offset = duoSyncClient.currentServerTimeOffsetMs()
        val serverMs = slot.ultCastElapsedMs?.let {
            DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
        }
        duoSyncClient.pushEnemyUlt(
            role = role,
            castServerMs = serverMs,
            castGameSec = slot.ultCastGameSec,
            eventId = slot.ultEventId,
            updatedBy = st.duoState.myUid
        )
    }

    private fun pushEnemyConfigIfSynced(role: EnemyRole) {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        val slot = st.enemies.firstOrNull { it.role == role } ?: return
        duoSyncClient.pushEnemyConfig(
            role = role,
            slot = slot,
            updatedBy = st.duoState.myUid
        )
    }

    private fun pushAllEnemiesIfSynced() {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        val offset = duoSyncClient.currentServerTimeOffsetMs()
        val flashMap = st.enemies.associate { slot ->
            slot.role to slot.flashCastElapsedMs?.let {
                DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
            }
        }
        val ultMap = st.enemies.associate { slot ->
            slot.role to slot.ultCastElapsedMs?.let {
                DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
            }
        }
        duoSyncClient.pushAllEnemies(
            enemies = st.enemies,
            enemyFlashServerMs = flashMap,
            enemyUltServerMs = ultMap,
            updatedBy = st.duoState.myUid
        )
    }

    private fun pushJungleIfSynced() {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        duoSyncClient.pushJungle(
            startSide = st.enemyStartSide,
            sightedZone = st.sightedZone,
            sightedAtGameSec = st.sightedAtGameSec,
            updatedBy = st.duoState.myUid
        )
    }

    private fun pushObjectivesIfSynced(
        updateDragon: Boolean,
        updateBaron: Boolean,
        updateCounts: Boolean
    ) {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        val offset = duoSyncClient.currentServerTimeOffsetMs()
        val dragonServerMs = st.objectives.dragonDownElapsedMs?.let {
            DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
        }
        val baronServerMs = st.objectives.baronDownElapsedMs?.let {
            DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
        }
        duoSyncClient.pushObjectives(
            objectives = st.objectives,
            dragonDownServerMs = dragonServerMs,
            baronDownServerMs = baronServerMs,
            updateDragon = updateDragon,
            updateBaron = updateBaron,
            updateCounts = updateCounts,
            updatedBy = st.duoState.myUid
        )
    }

    private fun pushFullMatchStateIfSynced() {
        if (isApplyingRemoteSync) return
        val st = _uiState.value
        if (!st.duoState.isConnected || st.duoState.myUid.isBlank()) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        val offset = duoSyncClient.currentServerTimeOffsetMs()
        val anchorServerMs = if (st.isGameClockRunning) {
            DuoSyncPolicy.elapsedToServerMs(gameClockAnchorElapsedMs, nowElapsed, nowEpoch, offset)
        } else 0L
        val flashMap = st.enemies.associate { slot ->
            slot.role to slot.flashCastElapsedMs?.let {
                DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
            }
        }
        val ultMap = st.enemies.associate { slot ->
            slot.role to slot.ultCastElapsedMs?.let {
                DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
            }
        }
        val dragonServerMs = st.objectives.dragonDownElapsedMs?.let {
            DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
        }
        val baronServerMs = st.objectives.baronDownElapsedMs?.let {
            DuoSyncPolicy.elapsedToServerMs(it, nowElapsed, nowEpoch, offset)
        }
        duoSyncClient.pushFullMatchState(
            screen = st.screen.name,
            ourTeamSide = st.ourTeamSide,
            activeGameId = activeGameId ?: 0L,
            matchResetNonce = localMatchResetNonce,
            clockRunning = st.isGameClockRunning,
            clockBaseSec = if (st.isGameClockRunning) gameClockBaseSec else st.gameTimeSec,
            clockAnchorServerMs = anchorServerMs,
            enemies = st.enemies,
            enemyFlashServerMs = flashMap,
            enemyUltServerMs = ultMap,
            startSide = st.enemyStartSide,
            sightedZone = st.sightedZone,
            sightedAtGameSec = st.sightedAtGameSec,
            objectives = st.objectives,
            dragonDownServerMs = dragonServerMs,
            baronDownServerMs = baronServerMs,
            updatedBy = st.duoState.myUid
        )
    }

    override fun onCleared() {
        super.onCleared()
        tierRefreshJob?.cancel()
        autoSyncJob?.cancel()
        riotActivationJob?.cancel()
        duoSyncClient.disconnect()
        alertController.release()
    }

    companion object {
        private const val GEMINI_LIVE_BUDGET_MS = 950L
        private const val RIOT_ACTIVATION_MAX_WAIT_SEC = 180
        private const val RIOT_ACTIVATION_POLL_INTERVAL_SEC = 10
    }
}
