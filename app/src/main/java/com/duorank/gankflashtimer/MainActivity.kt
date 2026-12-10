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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.duorank.gankflashtimer.domain.ObjectiveTeam
import com.duorank.gankflashtimer.ui.GeminiAudioRecorder
import com.duorank.gankflashtimer.ui.HextechTheme
import com.duorank.gankflashtimer.ui.InGameScreen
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
                var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }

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
                            onOpenSettings = { showSettings = true }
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
                            onCycleAlertMode = viewModel::cycleAlertMode
                        )
                    }
                }

                if (showSettings) {
                    SettingsSheet(
                        settings = uiState.settings,
                        isTestingGemini = uiState.isTestingGemini,
                        geminiTestStatus = uiState.geminiTestStatus,
                        isTestingRiot = uiState.isTestingRiot,
                        riotTestStatus = uiState.riotTestStatus,
                        isGeneratingVoices = uiState.isGeneratingVoices,
                        voiceGenStatus = uiState.voiceGenStatus,
                        voiceRecordings = uiState.voiceRecordings,
                        onSelectVoiceTone = viewModel::setVoiceTone,
                        onSelectVoiceSensitivity = viewModel::setVoiceSensitivity,
                        onGenerateGeminiVoices = viewModel::generateGeminiVoices,
                        onTestGemini = viewModel::testGeminiConnection,
                        onTestRiot = viewModel::testRiotConnection,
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
            }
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
