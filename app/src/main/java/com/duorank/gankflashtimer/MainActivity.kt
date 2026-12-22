package com.duorank.gankflashtimer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.duorank.gankflashtimer.domain.AppUpdateVersion
import com.duorank.gankflashtimer.domain.ObjectiveTeam
import com.duorank.gankflashtimer.ui.AppShapes
import com.duorank.gankflashtimer.ui.DuoRoomDialog
import com.duorank.gankflashtimer.ui.GeminiAudioRecorder
import com.duorank.gankflashtimer.ui.HextechColors
import com.duorank.gankflashtimer.ui.HextechTheme
import com.duorank.gankflashtimer.ui.InGameScreen
import com.duorank.gankflashtimer.ui.RiotKeyRenewalScreen
import com.duorank.gankflashtimer.ui.SettingsSheet
import com.duorank.gankflashtimer.ui.SetupScreen
import com.duorank.gankflashtimer.ui.VoiceCommandListener
import java.io.File

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var voiceListener: VoiceCommandListener? = null
    private var geminiAudioRecorder: GeminiAudioRecorder? = null

    private fun startBestVoiceEngine() {
        val st = viewModel.uiState.value
        val useGeminiAudio = st.settings.geminiApiKey.isNotBlank() && !st.forceLocalVoiceFallback
        if (useGeminiAudio) {
            voiceListener?.stop()
            geminiAudioRecorder?.start()
        } else {
            geminiAudioRecorder?.stop()
            voiceListener?.start()
        }
    }

    private fun stopAllVoiceEngines() {
        geminiAudioRecorder?.stop()
        voiceListener?.stop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val listener = VoiceCommandListener(
            context = this,
            isTtsSpeaking = { viewModel.isTtsSpeaking() },
            onHypotheses = viewModel::handleVoiceHypotheses,
            onStateChanged = viewModel::setVoiceListening,
            onSpeechActiveChanged = viewModel::setVoiceSpeechActive,
            onError = { msg ->
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        )
        val recorder = GeminiAudioRecorder(
            context = this,
            isTtsSpeaking = { viewModel.isTtsSpeaking() },
            sensitivityProvider = { viewModel.uiState.value.settings.voiceSensitivity },
            onStateChanged = viewModel::setVoiceListening,
            onSpeechActiveChanged = viewModel::setVoiceSpeechActive,
            onUtteranceCaptured = viewModel::handleCapturedAudioUtterance,
            onSpeechTooShort = viewModel::onVoiceSpeechTooShort,
            onError = { msg ->
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        )
        voiceListener = listener
        geminiAudioRecorder = recorder
        viewModel.setOnTtsSpeakingChanged { speaking ->
            listener.setPausedForTts(speaking)
            recorder.setPausedForTts(speaking)
        }

        setContent {
            HextechTheme {
                val uiState by viewModel.uiState.collectAsState()
                val context = LocalContext.current
                val view = LocalView.current
                var showSettings by remember { mutableStateOf(false) }
                var showDuoDialog by remember { mutableStateOf(false) }
                var showRiotRenewal by remember { mutableStateOf(false) }
                var reopenSettingsAfterRenewal by remember { mutableStateOf(false) }
                var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
                var pendingInstallApkPath by remember { mutableStateOf<String?>(null) }

                val unknownSourcesLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    val path = pendingInstallApkPath
                    pendingInstallApkPath = null
                    if (path != null && packageManager.canRequestPackageInstalls()) {
                        installApkFile(path)
                    } else if (path != null) {
                        Toast.makeText(
                            context,
                            "설치 권한 허용 후 다시 업데이트를 눌러주세요.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                LaunchedEffect(uiState.readyToInstallApkPath) {
                    val path = uiState.readyToInstallApkPath ?: return@LaunchedEffect
                    viewModel.consumeReadyToInstallApk()
                    if (packageManager.canRequestPackageInstalls()) {
                        installApkFile(path)
                    } else {
                        pendingInstallApkPath = path
                        Toast.makeText(
                            context,
                            "앱 내 업데이트 설치를 위해 '이 출처 허용'을 1회만 켜주세요.",
                            Toast.LENGTH_LONG
                        ).show()
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        )
                        unknownSourcesLauncher.launch(settingsIntent)
                    }
                }

                // Enforce screen stays awake whenever InGame HUD is open OR any timer/clock is active
                LaunchedEffect(uiState.shouldKeepScreenOn) {
                    view.keepScreenOn = uiState.shouldKeepScreenOn
                    if (uiState.shouldKeepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                DisposableEffect(Unit) {
                    onDispose {
                        view.keepScreenOn = false
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                val takePictureLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicture()
                ) { success ->
                    val uri = pendingCaptureUri
                    if (success && uri != null) {
                        decodeBitmapFromUri(uri)?.let { bmp ->
                            viewModel.scanLoadingScreen(bmp)
                        } ?: Toast.makeText(context, "촬영 이미지를 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                    }
                }

                val launchCameraWithUri: () -> Unit = {
                    val uri = createTempCaptureUri()
                    pendingCaptureUri = uri
                    takePictureLauncher.launch(uri)
                }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        launchCameraWithUri()
                    } else {
                        Toast.makeText(context, "카메라 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
                    }
                }

                val galleryLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        decodeBitmapFromUri(uri)?.let { bmp ->
                            viewModel.scanLoadingScreen(bmp)
                        } ?: Toast.makeText(context, "이미지를 불러오지 못했습니다.", Toast.LENGTH_SHORT).show()
                    }
                }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        startBestVoiceEngine()
                    } else {
                        Toast.makeText(context, "음성 명령을 쓰려면 마이크 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
                    }
                }

                LaunchedEffect(uiState.screen) {
                    if (uiState.screen != AppScreen.IN_GAME) {
                        stopAllVoiceEngines()
                    } else if (!uiState.isGameClockRunning && uiState.gameTimeSec == 0) {
                        val micGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (micGranted) {
                            startBestVoiceEngine()
                        }
                    }
                }
                LaunchedEffect(uiState.forceLocalVoiceFallback) {
                    if (uiState.forceLocalVoiceFallback && uiState.isVoiceListening) {
                        startBestVoiceEngine()
                    }
                }

                when (uiState.screen) {
                    AppScreen.SETUP -> {
                        SetupScreen(
                            uiState = uiState,
                            onSelectTeamSide = viewModel::setTeamSide,
                            onSwapScannedTeams = viewModel::swapScannedTeams,
                            onCaptureLoadingScreen = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    launchCameraWithUri()
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            onPickGalleryPhoto = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onSyncLiveFromRiot = viewModel::syncLiveFromRiot,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onFilterChange = viewModel::setChampionFilter,
                            onSelectEnemyJungler = viewModel::selectEnemyJungler,
                            onStartGame = viewModel::startGame,
                            onOpenSettings = { showSettings = true },
                            onOpenRiotKeyRenewal = {
                                reopenSettingsAfterRenewal = false
                                showRiotRenewal = true
                            },
                            onOpenUpdateDialog = viewModel::openUpdateDialog,
                            onToggleAutoDetectMatch = viewModel::setAutoDetectMatch,
                            onRefreshTierList = { viewModel.refreshTierList(force = true) },
                            onUpdateLolPsConfig = viewModel::updateLolPsConfig,
                            onOpenDuoDialog = { showDuoDialog = true }
                        )
                    }

                    AppScreen.IN_GAME -> {
                        InGameScreen(
                            uiState = uiState,
                            onBackToSetup = viewModel::backToSetup,
                            onToggleGameClock = viewModel::toggleGameClock,
                            onAdjustGameClock = viewModel::adjustGameClock,
                            onSyncClock55 = viewModel::syncGameClockTo55,
                            onResetGameClock = viewModel::resetGameClock,
                            onSelectStartSide = viewModel::setEnemyStartSide,
                            onReportSighted = viewModel::reportSighted,
                            onTriggerFlash = viewModel::triggerFlash,
                            onAdjustFlashLate = { role -> viewModel.adjustFlashLate(role, -10) },
                            onCancelFlash = viewModel::cancelFlash,
                            onTriggerUlt = viewModel::triggerUlt,
                            onAdjustUltLate = { role -> viewModel.adjustUltLate(role, -10) },
                            onCancelUlt = viewModel::cancelUlt,
                            onCycleUltRank = viewModel::cycleUltRank,
                            onToggleCosmic = viewModel::toggleCosmicInsight,
                            onToggleLucidity = viewModel::toggleLucidityBoots,
                            onRecordDragon = { team -> viewModel.recordDragonTaken(team) },
                            onAdjustDragonLate = { viewModel.adjustDragonLate(-10) },
                            onCancelDragon = viewModel::cancelDragonTimer,
                            onCycleDragonCount = viewModel::cycleDragonCount,
                            onRecordBaron = { viewModel.recordBaronTaken() },
                            onAdjustBaronLate = { viewModel.adjustBaronLate(-10) },
                            onCancelBaron = viewModel::cancelBaronTimer,
                            onAssignChampion = viewModel::assignChampionToSlot,
                            onSwapRoles = viewModel::swapEnemyRoles,
                            onToggleVoice = {
                                if (uiState.isVoiceListening) {
                                    stopAllVoiceEngines()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        startBestVoiceEngine()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            onCycleAlertMode = viewModel::cycleAlertMode,
                            onOpenDuoDialog = { showDuoDialog = true }
                        )
                    }
                }

                if (showDuoDialog && !showRiotRenewal) {
                    DuoRoomDialog(
                        duoState = uiState.duoState,
                        lastRoomCode = uiState.settings.lastDuoRoomCode,
                        onCreateRoom = viewModel::createDuoRoom,
                        onJoinRoom = viewModel::joinDuoRoom,
                        onLeaveRoom = viewModel::leaveDuoRoom,
                        onClearError = viewModel::clearDuoError,
                        onDismiss = { showDuoDialog = false }
                    )
                }

                if (showSettings && !showRiotRenewal) {
                    SettingsSheet(
                        settings = uiState.settings,
                        isTestingGemini = uiState.isTestingGemini,
                        geminiTestStatus = uiState.geminiTestStatus,
                        isTestingRiot = uiState.isTestingRiot,
                        riotTestStatus = uiState.riotTestStatus,
                        isWaitingRiotActivation = uiState.isWaitingRiotActivation,
                        availableUpdate = uiState.availableUpdate,
                        isCheckingUpdate = uiState.isCheckingUpdate,
                        isDownloadingUpdate = uiState.isDownloadingUpdate,
                        updateDownloadProgress = uiState.updateDownloadProgress,
                        updateStatusMessage = uiState.updateStatusMessage,
                        onCheckAppUpdate = { viewModel.checkForAppUpdate(manual = true) },
                        onStartAppUpdate = viewModel::startUpdateDownloadAndInstall,
                        isGeneratingVoices = uiState.isGeneratingVoices,
                        voiceGenStatus = uiState.voiceGenStatus,
                        voiceRecordings = uiState.voiceRecordings,
                        onSelectRiotAccount = viewModel::selectRiotAccount,
                        onAddRiotAccount = viewModel::addRiotAccount,
                        onRemoveRiotAccount = viewModel::removeRiotAccount,
                        onSelectVoiceTone = viewModel::setVoiceTone,
                        onSelectVoiceSensitivity = viewModel::setVoiceSensitivity,
                        onGenerateGeminiVoices = viewModel::generateGeminiVoices,
                        onTestGemini = viewModel::testGeminiConnection,
                        onTestRiot = viewModel::testRiotConnection,
                        onOpenRiotKeyRenewal = {
                            showSettings = false
                            reopenSettingsAfterRenewal = true
                            showRiotRenewal = true
                        },
                        onTestAlertSound = { tone ->
                            val audible = viewModel.testAlertSound(tone)
                            if (!audible) {
                                Toast.makeText(
                                    context,
                                    "휴대폰 미디어 볼륨이 0입니다. 측면 볼륨 키로 올려주세요.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onToggleAutoSaveVoice = viewModel::setAutoSaveVoiceClips,
                        onToggleAutoDetectMatch = viewModel::setAutoDetectMatch,
                        tierSnapshot = uiState.tierSnapshot,
                        isRefreshingTierList = uiState.isRefreshingTierList,
                        onUpdateLolPsConfig = viewModel::updateLolPsConfig,
                        onRefreshTierList = { viewModel.refreshTierList(force = true) },
                        onPlayVoiceRecording = { rec ->
                            if (!viewModel.playVoiceRecording(rec)) {
                                Toast.makeText(context, "녹음 파일을 재생할 수 없습니다.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onShareVoiceRecording = { rec ->
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    File(rec.filePath)
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "audio/wav"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "녹음본 공유"))
                            }.onFailure {
                                Toast.makeText(context, "녹음본 공유를 시작할 수 없습니다.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDeleteVoiceRecording = viewModel::deleteVoiceRecording,
                        onClearVoiceRecordings = viewModel::clearVoiceRecordings,
                        onSave = viewModel::saveSettings,
                        onDismiss = { showSettings = false }
                    )
                }

                if (showRiotRenewal) {
                    RiotKeyRenewalScreen(
                        currentSavedKey = uiState.settings.riotApiKey,
                        onKeyCaptured = { key ->
                            viewModel.applyRenewedRiotApiKey(key)
                            Toast.makeText(
                                context,
                                "새 Riot 키 자동 적용 완료 · 서버 검증 중 (1~2분 소요)",
                                Toast.LENGTH_LONG
                            ).show()
                            showRiotRenewal = false
                            showSettings = false
                            reopenSettingsAfterRenewal = false
                        },
                        onDismiss = {
                            showRiotRenewal = false
                            if (reopenSettingsAfterRenewal) {
                                reopenSettingsAfterRenewal = false
                                showSettings = true
                            }
                        }
                    )
                }

                val updateRelease = uiState.availableUpdate
                if (uiState.showUpdateDialog &&
                    updateRelease != null &&
                    uiState.screen == AppScreen.SETUP &&
                    !showRiotRenewal
                ) {
                    AlertDialog(
                        onDismissRequest = {
                            if (!uiState.isDownloadingUpdate) {
                                viewModel.dismissUpdateDialog()
                            }
                        },
                        containerColor = HextechColors.SurfaceDark,
                        shape = AppShapes.Card,
                        title = {
                            Text(
                                text = "새 버전 ${updateRelease.tagName} 출시",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.HextechGold
                            )
                        },
                        text = {
                            Column(
                                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = updateRelease.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.TextPrimary
                                )
                                val sizeLabel = AppUpdateVersion.formatFileSize(updateRelease.apkSizeBytes)
                                if (sizeLabel.isNotEmpty()) {
                                    Text(
                                        text = "설치 파일 크기: $sizeLabel",
                                        fontSize = 11.sp,
                                        color = HextechColors.TextSecondary
                                    )
                                }
                                if (updateRelease.notes.isNotBlank()) {
                                    Text(
                                        text = updateRelease.notes.take(800),
                                        fontSize = 12.sp,
                                        color = HextechColors.TextSecondary,
                                        modifier = androidx.compose.ui.Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 180.dp)
                                            .verticalScroll(rememberScrollState())
                                    )
                                }
                                if (uiState.isDownloadingUpdate) {
                                    LinearProgressIndicator(
                                        progress = { uiState.updateDownloadProgress / 100f },
                                        modifier = androidx.compose.ui.Modifier
                                            .fillMaxWidth()
                                            .height(6.dp),
                                        color = HextechColors.HextechGold,
                                        trackColor = HextechColors.SurfaceElevated
                                    )
                                    Text(
                                        text = "다운로드 중... ${uiState.updateDownloadProgress}%",
                                        fontSize = 12.sp,
                                        color = HextechColors.CosmicCyan
                                    )
                                } else if (uiState.updateStatusMessage != null &&
                                    "실패" in uiState.updateStatusMessage.orEmpty()
                                ) {
                                    Text(
                                        text = uiState.updateStatusMessage.orEmpty(),
                                        fontSize = 12.sp,
                                        color = HextechColors.DangerCrimson
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = viewModel::startUpdateDownloadAndInstall,
                                enabled = !uiState.isDownloadingUpdate,
                                shape = AppShapes.Control,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HextechColors.PrimaryAccent,
                                    contentColor = HextechColors.OnAccent
                                )
                            ) {
                                Text(
                                    text = if (uiState.isDownloadingUpdate) "다운로드 중..." else "지금 업데이트",
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = viewModel::dismissUpdateDialog,
                                enabled = !uiState.isDownloadingUpdate
                            ) {
                                Text("나중에", color = HextechColors.TextSecondary)
                            }
                        }
                    )
                }
            }
        }
    }

    private fun installApkFile(apkPath: String) {
        runCatching {
            val file = File(apkPath)
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        }.onFailure { err ->
            Toast.makeText(
                this,
                "설치 화면을 열 수 없습니다: ${err.message ?: "오류"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun createTempCaptureUri(): Uri {
        val dir = File(cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "loading_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
    }

    private fun decodeBitmapFromUri(uri: Uri): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(contentResolver, uri)
            }
        }.getOrNull()
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppForeground(true)
    }

    override fun onStop() {
        super.onStop()
        viewModel.setAppForeground(false)
    }

    override fun onPause() {
        super.onPause()
        stopAllVoiceEngines()
    }

    override fun onDestroy() {
        viewModel.setOnTtsSpeakingChanged(null)
        geminiAudioRecorder?.destroy()
        geminiAudioRecorder = null
        voiceListener?.destroy()
        voiceListener = null
        super.onDestroy()
    }
}
