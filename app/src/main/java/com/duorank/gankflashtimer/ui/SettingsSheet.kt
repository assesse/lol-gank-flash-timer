package com.duorank.gankflashtimer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import com.duorank.gankflashtimer.BuildConfig
import com.duorank.gankflashtimer.data.AppSettings
import com.duorank.gankflashtimer.data.VoiceRecordingEntry
import com.duorank.gankflashtimer.domain.AppReleaseInfo
import com.duorank.gankflashtimer.domain.RiotKeyExtractor
import com.duorank.gankflashtimer.domain.VoiceSensitivity
import com.duorank.gankflashtimer.domain.VoiceTone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: AppSettings,
    isTestingGemini: Boolean,
    geminiTestStatus: String?,
    isTestingRiot: Boolean,
    riotTestStatus: String?,
    isWaitingRiotActivation: Boolean,
    availableUpdate: AppReleaseInfo?,
    isCheckingUpdate: Boolean,
    isDownloadingUpdate: Boolean,
    updateDownloadProgress: Int,
    updateStatusMessage: String?,
    onCheckAppUpdate: () -> Unit,
    onStartAppUpdate: () -> Unit,
    isGeneratingVoices: Boolean,
    voiceGenStatus: String?,
    voiceRecordings: List<VoiceRecordingEntry>,
    onSelectVoiceTone: (VoiceTone) -> Unit,
    onSelectVoiceSensitivity: (VoiceSensitivity) -> Unit,
    onGenerateGeminiVoices: (String, VoiceTone) -> Unit,
    onTestGemini: (String) -> Unit,
    onTestRiot: (String, String) -> Unit,
    onOpenRiotKeyRenewal: () -> Unit,
    onTestAlertSound: (VoiceTone) -> Unit,
    onToggleAutoSaveVoice: (Boolean) -> Unit,
    onPlayVoiceRecording: (VoiceRecordingEntry) -> Unit,
    onShareVoiceRecording: (VoiceRecordingEntry) -> Unit,
    onDeleteVoiceRecording: (String) -> Unit,
    onClearVoiceRecordings: () -> Unit,
    onSave: (geminiKey: String, geminiModel: String, riotKey: String, riotId: String, platform: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var geminiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var geminiModel by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel) }
    var riotKey by remember(settings.riotApiKey) { mutableStateOf(settings.riotApiKey) }
    var myRiotId by remember(settings.myRiotId) { mutableStateOf(settings.myRiotId) }
    var showGeminiKey by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = HextechColors.HextechGold,
        unfocusedBorderColor = HextechColors.BorderSubtle,
        focusedTextColor = HextechColors.TextPrimary,
        unfocusedTextColor = HextechColors.TextPrimary,
        focusedLabelColor = HextechColors.HextechGold,
        unfocusedLabelColor = HextechColors.TextSecondary
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HextechColors.SurfaceDark,
        contentColor = HextechColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "API · 소환사 연동 설정",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = HextechColors.HextechGold
            )

            // Gemini API Key (Google AI Pro Developer Credit)
            OutlinedTextField(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                label = { Text("Gemini API 키 (로딩화면 촬영 인식)") },
                placeholder = { Text("AIza...", color = HextechColors.TextMuted) },
                visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Text(
                        text = if (showGeminiKey) "숨김" else "보기",
                        color = HextechColors.CosmicCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable { showGeminiKey = !showGeminiKey }
                            .padding(horizontal = 8.dp)
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = geminiModel,
                    onValueChange = { geminiModel = it },
                    label = { Text("모델 (비우면 자동)") },
                    placeholder = { Text("gemini-3.8-flash", color = HextechColors.TextMuted, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors
                )
                OutlinedButton(
                    onClick = { onTestGemini(geminiKey) },
                    enabled = !isTestingGemini && geminiKey.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(54.dp)
                ) {
                    Text(
                        text = if (isTestingGemini) "확인 중..." else "키 확인",
                        color = HextechColors.CosmicCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (geminiTestStatus != null) {
                Text(
                    text = geminiTestStatus,
                    fontSize = 12.sp,
                    color = if ("성공" in geminiTestStatus) HextechColors.SafeEmerald else HextechColors.DangerCrimson
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HextechColors.BorderSubtle)
            )

            // My Riot ID
            OutlinedTextField(
                value = myRiotId,
                onValueChange = { myRiotId = it },
                label = { Text("내 소환사명#태그 (실시간 우통·진영 자동 인식)") },
                placeholder = { Text("예: 내닉네임#KR1", color = HextechColors.TextMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors
            )

            // Riot API Key
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = riotKey,
                    onValueChange = { riotKey = it },
                    label = { Text("Riot API 키 (우통 8347 자동 확인)") },
                    placeholder = { Text("RGAPI-...", color = HextechColors.TextMuted) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors
                )
                OutlinedButton(
                    onClick = { onTestRiot(riotKey, settings.riotPlatform) },
                    enabled = !isTestingRiot && riotKey.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(54.dp)
                ) {
                    Text(
                        text = if (isTestingRiot) "확인 중..." else "Riot 확인",
                        color = HextechColors.HextechGold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedButton(
                onClick = onOpenRiotKeyRenewal,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "🔑 포털에서 Riot 키 갱신 (로그인 유지 · 자동 저장)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = HextechColors.HextechGold
                )
            }

            if (riotTestStatus != null) {
                val isSuccess = "성공" in riotTestStatus || "완료" in riotTestStatus
                val isWaiting = isWaitingRiotActivation || "대기" in riotTestStatus || "반영까지" in riotTestStatus
                val statusColor = when {
                    isSuccess -> HextechColors.SafeEmerald
                    isWaiting -> HextechColors.CosmicCyan
                    else -> HextechColors.DangerCrimson
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isWaitingRiotActivation) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = HextechColors.CosmicCyan
                        )
                    }
                    Text(
                        text = riotTestStatus,
                        fontSize = 12.sp,
                        color = statusColor,
                        lineHeight = 16.sp
                    )
                }
            }

            RiotKeyExtractor.formatKeyAgeHint(settings.riotKeyUpdatedAtMs)?.let { ageHint ->
                Text(
                    text = ageHint,
                    fontSize = 11.sp,
                    color = if ("만료 예상" in ageHint) HextechColors.WarningAmber else HextechColors.TextMuted
                )
            }

            Text(
                text = "개발자 키(RGAPI)는 24시간마다 갱신되며, 만료 시 로딩화면 '영감' 룬 자동 판별 및 OP.GG 실시간 탭으로 즉시 전환됩니다.",
                fontSize = 11.sp,
                color = HextechColors.TextSecondary,
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Voice Tone Selector (여성 비서 / 남성 관제관)
            Text(
                text = "음성 브리핑 톤 (캠프 · 점멸 알림)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = HextechColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceTone.entries.forEach { tone ->
                    val selected = settings.voiceTone == tone
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) HextechColors.HextechGold.copy(alpha = 0.22f)
                                else HextechColors.SurfaceElevated
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) HextechColors.HextechGold else HextechColors.BorderSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectVoiceTone(tone) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tone.labelKo,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (selected) HextechColors.HextechGold else HextechColors.TextPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onGenerateGeminiVoices(geminiKey, settings.voiceTone) },
                    enabled = !isGeneratingVoices && geminiKey.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isGeneratingVoices) "생성 중..." else "✨ Gemini 음성 생성",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.HextechGold
                    )
                }

                OutlinedButton(
                    onClick = { onTestAlertSound(settings.voiceTone) },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "🔊 소리 · 음성 테스트",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.CosmicCyan
                    )
                }
            }

            if (voiceGenStatus != null) {
                Text(
                    text = voiceGenStatus,
                    fontSize = 12.sp,
                    color = if (voiceGenStatus.startsWith("✓")) HextechColors.SafeEmerald else HextechColors.TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Voice Sensitivity Selector (민감 / 표준 / 엄격(PC방))
            Text(
                text = "음성 포착 민감도 (환경 맞춤 설정)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = HextechColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceSensitivity.entries.forEach { sens ->
                    val selected = settings.voiceSensitivity == sens
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) HextechColors.CosmicCyan.copy(alpha = 0.20f)
                                else HextechColors.SurfaceElevated
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) HextechColors.CosmicCyan else HextechColors.BorderSubtle,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectVoiceSensitivity(sens) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sens.labelKo,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (selected) HextechColors.CosmicCyan else HextechColors.TextPrimary
                        )
                    }
                }
            }
            Text(
                text = "조용한 방은 민감, 일반 환경은 표준(권장), 시끄러운 PC방은 엄격(PC방)을 선택하세요.",
                fontSize = 11.sp,
                color = HextechColors.TextMuted
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Voice Recording Auto-Save & Playback Review
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "🎙 음성 인식 녹음본 자동저장 (${voiceRecordings.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = HextechColors.TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (voiceRecordings.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF2B141A))
                                .border(1.dp, Color(0xFF7F1D1D), RoundedCornerShape(8.dp))
                                .clickable { onClearVoiceRecordings() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "전체 삭제",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFCA5A5)
                            )
                        }
                    }
                    val autoSave = settings.autoSaveVoiceClips
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (autoSave) HextechColors.SafeEmerald.copy(alpha = 0.22f) else HextechColors.SurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (autoSave) HextechColors.SafeEmerald else HextechColors.BorderSubtle,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onToggleAutoSaveVoice(!autoSave) }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (autoSave) "자동저장 ON" else "자동저장 OFF",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (autoSave) HextechColors.SafeEmerald else HextechColors.TextMuted
                        )
                    }
                }
            }
            Text(
                text = "내장 저장소(Recordings/LoLGankTimer) 및 앱 내에 최근 50개가 .wav로 자동 저장됩니다.",
                fontSize = 11.sp,
                color = HextechColors.TextMuted
            )

            if (voiceRecordings.isEmpty()) {
                Text(
                    text = "아직 저장된 녹음본이 없습니다. 인게임에서 마이크(🎙)가 켜진 상태로 발화하면 여기에 저장됩니다.",
                    fontSize = 11.sp,
                    color = HextechColors.TextMuted,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                var showAllRecordings by remember { mutableStateOf(false) }
                val visibleRecordings = if (showAllRecordings) voiceRecordings else voiceRecordings.take(6)
                val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleRecordings.forEach { rec ->
                        val statusTag = when {
                            rec.wasTriggered -> "발동"
                            rec.isError -> "오류"
                            else -> "무시"
                        }
                        val statusColor = when {
                            rec.wasTriggered -> HextechColors.SafeEmerald
                            rec.isError -> HextechColors.DangerCrimson
                            else -> HextechColors.TextMuted
                        }
                        val secStr = String.format(Locale.US, "%.1fs", rec.durationMs / 1000.0)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(HextechColors.SurfaceElevated)
                                .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(statusColor.copy(alpha = 0.2f))
                                            .border(1.dp, statusColor.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = statusTag,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = statusColor
                                        )
                                    }
                                    Text(
                                        text = "${timeFmt.format(Date(rec.createdAtMs))} · $secStr · peak ${rec.peakAmp}",
                                        fontSize = 10.sp,
                                        color = HextechColors.TextSecondary
                                    )
                                }
                            }
                            Text(
                                text = "인식: \"${rec.heardText.ifBlank { "(무음/미인식)" }}\" → ${rec.resultSummary}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HextechColors.TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF102837))
                                        .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                                        .clickable { onPlayVoiceRecording(rec) }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("▶ 재생", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HextechColors.CosmicCyan)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(HextechColors.SurfaceDark)
                                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(7.dp))
                                        .clickable { onShareVoiceRecording(rec) }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("공유", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF2B141A))
                                        .border(1.dp, Color(0xFF7F1D1D), RoundedCornerShape(7.dp))
                                        .clickable { onDeleteVoiceRecording(rec.id) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("✕", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFCA5A5))
                                }
                            }
                        }
                    }

                    if (voiceRecordings.size > 6) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(HextechColors.SurfaceElevated)
                                .clickable { showAllRecordings = !showAllRecordings }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showAllRecordings) "최근 6개만 보기 ▴" else "이전 녹음본 ${voiceRecordings.size - 6}개 더 보기 ▾",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.HextechGold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HextechColors.BorderSubtle)
            )

            // App Auto-Update Section
            Text(
                text = "앱 업데이트 (현재 버전: v${BuildConfig.VERSION_NAME})",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = HextechColors.TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (availableUpdate != null) {
                    OutlinedButton(
                        onClick = onStartAppUpdate,
                        enabled = !isDownloadingUpdate,
                        modifier = Modifier
                            .weight(1.3f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (isDownloadingUpdate) {
                                "다운로드 중 ${updateDownloadProgress}%"
                            } else {
                                "⬇ ${availableUpdate.tagName} 지금 업데이트"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.HextechGold
                        )
                    }
                }
                OutlinedButton(
                    onClick = onCheckAppUpdate,
                    enabled = !isCheckingUpdate && !isDownloadingUpdate,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isCheckingUpdate) "확인 중..." else "🔄 업데이트 확인",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.CosmicCyan
                    )
                }
            }

            if (isDownloadingUpdate) {
                LinearProgressIndicator(
                    progress = { updateDownloadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = HextechColors.HextechGold,
                    trackColor = HextechColors.SurfaceElevated
                )
            }

            if (updateStatusMessage != null) {
                val color = when {
                    "최신 버전" in updateStatusMessage || "완료" in updateStatusMessage -> HextechColors.SafeEmerald
                    "실패" in updateStatusMessage -> HextechColors.DangerCrimson
                    else -> HextechColors.CosmicCyan
                }
                Text(
                    text = updateStatusMessage,
                    fontSize = 11.sp,
                    color = color
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onSave(geminiKey, geminiModel, riotKey, myRiotId, settings.riotPlatform)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HextechColors.HextechGold,
                    contentColor = Color(0xFF0A0E14)
                )
            ) {
                Text("저장", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
