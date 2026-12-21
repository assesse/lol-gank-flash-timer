package com.duorank.gankflashtimer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duorank.gankflashtimer.BuildConfig
import com.duorank.gankflashtimer.R
import com.duorank.gankflashtimer.data.AppSettings
import com.duorank.gankflashtimer.data.GeminiVisionClient
import com.duorank.gankflashtimer.data.VoiceRecordingEntry
import com.duorank.gankflashtimer.domain.AppReleaseInfo
import com.duorank.gankflashtimer.domain.ChampionTierSnapshot
import com.duorank.gankflashtimer.domain.LolPsPatchOption
import com.duorank.gankflashtimer.domain.LolPsRankedTier
import com.duorank.gankflashtimer.domain.RiotKeyExtractor
import com.duorank.gankflashtimer.domain.VoiceSensitivity
import com.duorank.gankflashtimer.domain.VoiceTone
import kotlinx.coroutines.delay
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
    onSelectRiotAccount: (String) -> Unit,
    onAddRiotAccount: (String) -> Boolean,
    onRemoveRiotAccount: (String) -> Unit,
    onSelectVoiceTone: (VoiceTone) -> Unit,
    onSelectVoiceSensitivity: (VoiceSensitivity) -> Unit,
    onGenerateGeminiVoices: (String, VoiceTone) -> Unit,
    onTestGemini: (String) -> Unit,
    onTestRiot: (String, String) -> Unit,
    onOpenRiotKeyRenewal: () -> Unit,
    onTestAlertSound: (VoiceTone) -> Unit,
    onToggleAutoSaveVoice: (Boolean) -> Unit,
    onToggleAutoDetectMatch: (Boolean) -> Unit,
    tierSnapshot: ChampionTierSnapshot,
    isRefreshingTierList: Boolean,
    onUpdateLolPsConfig: (tierId: Int, versionId: Int) -> Unit,
    onRefreshTierList: () -> Unit,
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
    var showGeminiKey by remember { mutableStateOf(false) }

    val latestGeminiKey by rememberUpdatedState(geminiKey)
    val latestGeminiModel by rememberUpdatedState(geminiModel)
    val latestRiotKey by rememberUpdatedState(riotKey)
    val latestSettings by rememberUpdatedState(settings)
    val latestOnSave by rememberUpdatedState(onSave)

    val flushApiFields: () -> Unit = {
        val gKey = latestGeminiKey
        val gModel = latestGeminiModel
        val rKey = latestRiotKey
        val cur = latestSettings
        if (gKey.trim() != cur.geminiApiKey.trim() ||
            gModel.trim() != cur.geminiModel.trim() ||
            rKey.trim() != cur.riotApiKey.trim()
        ) {
            latestOnSave(gKey, gModel, rKey, cur.myRiotId, cur.riotPlatform)
        }
    }

    LaunchedEffect(geminiKey, geminiModel, riotKey) {
        delay(450L)
        flushApiFields()
    }
    DisposableEffect(Unit) {
        onDispose {
            flushApiFields()
        }
    }

    // Multi-account add form state
    var showAddAccountForm by remember(settings.riotAccounts.isEmpty()) {
        mutableStateOf(settings.riotAccounts.isEmpty())
    }
    var newAccountDraft by remember { mutableStateOf("") }
    var addAccountError by remember { mutableStateOf<String?>(null) }

    // Collapsible sections (ordered by frequency & importance)
    val riotHasIssue = riotKey.isBlank() || (riotTestStatus != null &&
        "성공" !in riotTestStatus &&
        "완료" !in riotTestStatus &&
        "대기" !in riotTestStatus &&
        "반영까지" !in riotTestStatus)
    var expandRiotManual by remember { mutableStateOf(riotHasIssue) }
    var expandLolPsConfig by remember { mutableStateOf(false) }
    var expandRecordings by remember { mutableStateOf(false) }
    var expandGemini by remember { mutableStateOf(settings.geminiApiKey.isBlank()) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = HextechColors.HextechGold,
        unfocusedBorderColor = HextechColors.BorderSubtle,
        focusedTextColor = HextechColors.TextPrimary,
        unfocusedTextColor = HextechColors.TextPrimary,
        focusedLabelColor = HextechColors.HextechGold,
        unfocusedLabelColor = HextechColors.TextSecondary
    )

    ModalBottomSheet(
        onDismissRequest = {
            flushApiFields()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = HextechColors.SurfaceDark,
        contentColor = HextechColors.TextPrimary,
        shape = AppShapes.Card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet title row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_settings),
                        contentDescription = null,
                        tint = HextechColors.HextechGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "설정",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = HextechColors.HextechGold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(AppShapes.Chip)
                        .background(HextechColors.SafeBg)
                        .border(1.dp, HextechColors.SafeEmerald.copy(alpha = 0.5f), AppShapes.Chip)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "자동 저장",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.SafeEmerald
                    )
                }
            }

            // 1. 소환사 계정 · Riot 연동 (가장 자주 전환/갱신하므로 최상단, 기본 펼침)
            SettingsSectionCard(
                iconRes = R.drawable.ic_hex_account,
                iconTint = HextechColors.HextechGold,
                title = "소환사 계정 · Riot 연동",
                badgeText = if (settings.riotAccounts.isNotEmpty()) "${settings.riotAccounts.size}개" else null,
                badgeColor = HextechColors.HextechGold,
                collapsible = false,
                expanded = true,
                onToggleExpand = {},
                headerAction = {
                    if (settings.riotAccounts.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(HextechColors.HextechGold.copy(alpha = 0.16f))
                                .border(1.dp, HextechColors.HextechGold.copy(alpha = 0.55f), AppShapes.Chip)
                                .clickable {
                                    showAddAccountForm = !showAddAccountForm
                                    addAccountError = null
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (showAddAccountForm) "닫기" else "+ 추가",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.HextechGold
                            )
                        }
                    }
                }
            ) {
                // Multi-account list
                if (settings.riotAccounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        settings.riotAccounts.forEach { account ->
                            val isActive = account.equals(settings.myRiotId, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(AppShapes.Card)
                                    .background(
                                        if (isActive) HextechColors.HextechGold.copy(alpha = 0.14f)
                                        else HextechColors.SurfaceElevated
                                    )
                                    .border(
                                        width = if (isActive) 1.4.dp else 1.dp,
                                        color = if (isActive) HextechColors.HextechGold else HextechColors.BorderSubtle,
                                        shape = AppShapes.Card
                                    )
                                    .clickable { onSelectRiotAccount(account) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isActive) {
                                        Box(
                                            modifier = Modifier
                                                .clip(AppShapes.Chip)
                                                .background(HextechColors.HextechGold)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "사용 중",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF0A0E14)
                                            )
                                        }
                                    }
                                    Text(
                                        text = account,
                                        fontSize = 13.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isActive) HextechColors.TextPrimary else HextechColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(AppShapes.Chip)
                                        .background(HextechColors.DangerBg)
                                        .border(1.dp, HextechColors.DangerBorder.copy(alpha = 0.8f), AppShapes.Chip)
                                        .clickable { onRemoveRiotAccount(account) }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "✕",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = HextechColors.DangerTextSoft
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "등록된 소환사 계정이 없습니다. 아래에서 추가해 주세요.",
                        fontSize = 11.sp,
                        color = HextechColors.TextMuted
                    )
                }

                // Inline add-account form
                AnimatedVisibility(visible = showAddAccountForm) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newAccountDraft,
                                onValueChange = {
                                    newAccountDraft = it
                                    addAccountError = null
                                },
                                label = { Text("소환사명#태그 추가") },
                                placeholder = { Text("예: 내닉네임#KR1", color = HextechColors.TextMuted) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.Card,
                                colors = fieldColors
                            )
                            Button(
                                onClick = {
                                    if (onAddRiotAccount(newAccountDraft)) {
                                        newAccountDraft = ""
                                        addAccountError = null
                                        showAddAccountForm = false
                                    } else {
                                        addAccountError = "소환사명#태그 형식으로 입력하세요 (예: 닉네임#KR1)."
                                    }
                                },
                                enabled = newAccountDraft.isNotBlank(),
                                shape = AppShapes.Card,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 15.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HextechColors.HextechGold,
                                    contentColor = Color(0xFF0A0E14)
                                )
                            ) {
                                Text("추가", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        if (addAccountError != null) {
                            Text(
                                text = addAccountError.orEmpty(),
                                fontSize = 11.sp,
                                color = HextechColors.DangerCrimson
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HextechColors.BorderSubtle)
                )

                // Smart Riot auto start/clock/end detection toggle
                val autoDetect = settings.autoDetectMatch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AppShapes.Control)
                        .clickable { onToggleAutoDetectMatch(!autoDetect) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "게임 자동 시작 · 시간 · 종료 감지",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.TextPrimary
                        )
                        Text(
                            text = "로딩 자동 진입 · 시간 동기화 · 리메이크(3:45)·서렌(15:20+) 구간만 종료 확인",
                            fontSize = 10.sp,
                            color = HextechColors.TextMuted,
                            lineHeight = 14.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .background(if (autoDetect) HextechColors.SafeBg else HextechColors.SurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (autoDetect) HextechColors.SafeEmerald else HextechColors.BorderSubtle,
                                shape = AppShapes.Chip
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (autoDetect) "ON" else "OFF",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (autoDetect) HextechColors.SafeEmerald else HextechColors.TextMuted
                        )
                    }
                }

                // Primary 1-tap Riot key renewal button
                Button(
                    onClick = onOpenRiotKeyRenewal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = AppShapes.Card,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HextechColors.HextechGold.copy(alpha = 0.16f),
                        contentColor = HextechColors.HextechGold
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_key),
                        contentDescription = null,
                        tint = HextechColors.HextechGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "포털에서 Riot 키 갱신 (자동 적용)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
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
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 2.dp,
                                color = HextechColors.CosmicCyan
                            )
                        }
                        Text(
                            text = riotTestStatus,
                            fontSize = 11.sp,
                            color = statusColor,
                            lineHeight = 15.sp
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

                // Collapsible manual Riot API key entry
                val manualChevronRot by animateFloatAsState(
                    targetValue = if (expandRiotManual) 180f else 0f,
                    label = "riotManualChevron"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AppShapes.Control)
                        .clickable { expandRiotManual = !expandRiotManual }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "직접 입력 · 수동 확인",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HextechColors.TextSecondary
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_chevron),
                        contentDescription = null,
                        tint = HextechColors.TextMuted,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(manualChevronRot)
                    )
                }

                AnimatedVisibility(visible = expandRiotManual) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = riotKey,
                                onValueChange = { riotKey = it },
                                label = { Text("Riot API 키 (우통 8347)") },
                                placeholder = { Text("RGAPI-...", color = HextechColors.TextMuted) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = AppShapes.Card,
                                colors = fieldColors
                            )
                            OutlinedButton(
                                onClick = { onTestRiot(riotKey, settings.riotPlatform) },
                                enabled = !isTestingRiot && riotKey.isNotBlank(),
                                shape = AppShapes.Card,
                                modifier = Modifier.height(52.dp)
                            ) {
                                Text(
                                    text = if (isTestingRiot) "확인..." else "확인",
                                    color = HextechColors.HextechGold,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Text(
                            text = "개발자 키(RGAPI)는 24시간마다 만료되며, 만료 시 로딩화면 '영감' 룬 자동 판별로 동작합니다.",
                            fontSize = 10.sp,
                            color = HextechColors.TextMuted,
                            lineHeight = 14.sp
                        )
                    }
                }
            }

            // 1-2. LOL.PS 티어표 기준 (티어대 · 패치 버전 선택, 기본 접힘)
            val activeRankedTier = LolPsRankedTier.fromTierId(settings.lolPsTierId)
            val patchBadge = tierSnapshot.patchVersion.ifBlank { "최신" }
            SettingsSectionCard(
                iconRes = R.drawable.ic_hex_live,
                iconTint = HextechColors.CosmicCyan,
                title = "LOL.PS 티어표 기준",
                badgeText = "${activeRankedTier.shortLabelKo} · $patchBadge",
                badgeColor = HextechColors.CosmicCyan,
                collapsible = true,
                expanded = expandLolPsConfig,
                onToggleExpand = { expandLolPsConfig = !expandLolPsConfig }
            ) {
                Text(
                    text = "티어대",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = HextechColors.TextSecondary
                )
                LolPsRankedTier.entries.chunked(3).forEach { rowTiers ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowTiers.forEach { tier ->
                            val selected = settings.lolPsTierId == tier.tierId
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(AppShapes.Chip)
                                    .background(if (selected) HextechColors.HextechGold.copy(alpha = 0.2f) else HextechColors.SurfaceElevated)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) HextechColors.HextechGold else HextechColors.BorderSubtle,
                                        shape = AppShapes.Chip
                                    )
                                    .clickable { onUpdateLolPsConfig(tier.tierId, settings.lolPsVersionId) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tier.shortLabelKo,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selected) HextechColors.HextechGold else HextechColors.TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "패치 버전",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = HextechColors.TextSecondary
                )
                val patchChoices = listOf(LolPsPatchOption(0, "최신 자동")) + tierSnapshot.availablePatches
                patchChoices.chunked(2).forEach { rowPatches ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowPatches.forEach { patch ->
                            val selected = settings.lolPsVersionId == patch.versionId
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(AppShapes.Chip)
                                    .background(if (selected) HextechColors.CyanSurface else HextechColors.SurfaceElevated)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) HextechColors.CosmicCyan else HextechColors.BorderSubtle,
                                        shape = AppShapes.Chip
                                    )
                                    .clickable { onUpdateLolPsConfig(settings.lolPsTierId, patch.versionId) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = patch.description,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selected) HextechColors.CosmicCyan else HextechColors.TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                        if (rowPatches.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                OutlinedButton(
                    onClick = onRefreshTierList,
                    enabled = !isRefreshingTierList,
                    shape = AppShapes.Control,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    if (isRefreshingTierList) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = HextechColors.CosmicCyan
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = if (isRefreshingTierList) "티어표 갱신 중..." else "지금 티어표 갱신",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.CosmicCyan
                    )
                }
            }

            // 2. 음성 인식 · 브리핑 (환경 따라 자주 변경 -> 기본 펼침)
            SettingsSectionCard(
                iconRes = R.drawable.ic_hex_sound,
                iconTint = HextechColors.CosmicCyan,
                title = "음성 인식 · 브리핑",
                badgeText = settings.voiceSensitivity.labelKo,
                badgeColor = HextechColors.CosmicCyan,
                collapsible = false,
                expanded = true,
                onToggleExpand = {}
            ) {
                Text(
                    text = "음성 포착 민감도",
                    fontSize = 11.sp,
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
                                .clip(AppShapes.Control)
                                .background(
                                    if (selected) HextechColors.CosmicCyan.copy(alpha = 0.20f)
                                    else HextechColors.SurfaceElevated
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) HextechColors.CosmicCyan else HextechColors.BorderSubtle,
                                    shape = AppShapes.Control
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
                    text = "조용한 방은 민감, 일반은 표준(권장), PC방은 엄격을 선택하세요.",
                    fontSize = 10.sp,
                    color = HextechColors.TextMuted
                )

                Text(
                    text = "브리핑 음성 톤",
                    fontSize = 11.sp,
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
                                .clip(AppShapes.Control)
                                .background(
                                    if (selected) HextechColors.HextechGold.copy(alpha = 0.22f)
                                    else HextechColors.SurfaceElevated
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) HextechColors.HextechGold else HextechColors.BorderSubtle,
                                    shape = AppShapes.Control
                                )
                                .clickable { onSelectVoiceTone(tone) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tone.labelKo,
                                fontSize = 12.sp,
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
                            .height(42.dp),
                        shape = AppShapes.Card,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_hex_spark),
                            contentDescription = null,
                            tint = HextechColors.HextechGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isGeneratingVoices) "생성 중..." else "음성 생성",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.HextechGold
                        )
                    }

                    OutlinedButton(
                        onClick = { onTestAlertSound(settings.voiceTone) },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = AppShapes.Card,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_hex_sound),
                            contentDescription = null,
                            tint = HextechColors.CosmicCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "소리 테스트",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.CosmicCyan
                        )
                    }
                }

                if (voiceGenStatus != null) {
                    Text(
                        text = voiceGenStatus,
                        fontSize = 11.sp,
                        color = if (voiceGenStatus.startsWith("✓")) HextechColors.SafeEmerald else HextechColors.TextSecondary
                    )
                }
            }

            // 3. 음성 녹음본 보관함 (필요할 때만 펼쳐 확인 -> 기본 접힘)
            val autoSave = settings.autoSaveVoiceClips
            SettingsSectionCard(
                iconRes = R.drawable.ic_hex_mic,
                iconTint = if (autoSave) HextechColors.SafeEmerald else HextechColors.TextSecondary,
                title = "음성 녹음본 (${voiceRecordings.size})",
                badgeText = null,
                badgeColor = HextechColors.SafeEmerald,
                collapsible = true,
                expanded = expandRecordings,
                onToggleExpand = { expandRecordings = !expandRecordings },
                headerAction = {
                    Box(
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .background(if (autoSave) HextechColors.SafeEmerald.copy(alpha = 0.2f) else HextechColors.SurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (autoSave) HextechColors.SafeEmerald else HextechColors.BorderSubtle,
                                shape = AppShapes.Chip
                            )
                            .clickable { onToggleAutoSaveVoice(!autoSave) }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (autoSave) "자동저장 ON" else "OFF",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (autoSave) HextechColors.SafeEmerald else HextechColors.TextMuted
                        )
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "최근 50개 .wav 자동 보관",
                        fontSize = 11.sp,
                        color = HextechColors.TextMuted
                    )
                    if (voiceRecordings.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(HextechColors.DangerBg)
                                .border(1.dp, HextechColors.DangerBorder, AppShapes.Chip)
                                .clickable { onClearVoiceRecordings() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "전체 삭제",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.DangerTextSoft
                            )
                        }
                    }
                }

                if (voiceRecordings.isEmpty()) {
                    Text(
                        text = "아직 저장된 녹음본이 없습니다. 인게임에서 마이크가 켜진 상태로 발화하면 저장됩니다.",
                        fontSize = 11.sp,
                        color = HextechColors.TextMuted,
                        modifier = Modifier.padding(vertical = 2.dp)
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
                                    .clip(AppShapes.Control)
                                    .background(HextechColors.SurfaceElevated)
                                    .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(AppShapes.Chip)
                                            .background(statusColor.copy(alpha = 0.2f))
                                            .border(1.dp, statusColor.copy(alpha = 0.65f), AppShapes.Chip)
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
                                            .clip(AppShapes.Chip)
                                            .background(HextechColors.CyanSurface)
                                            .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.6f), AppShapes.Chip)
                                            .clickable { onPlayVoiceRecording(rec) }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("▶ 재생", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HextechColors.CosmicCyan)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(AppShapes.Chip)
                                            .background(HextechColors.SurfaceDark)
                                            .border(1.dp, HextechColors.BorderSubtle, AppShapes.Chip)
                                            .clickable { onShareVoiceRecording(rec) }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("공유", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(AppShapes.Chip)
                                            .background(HextechColors.DangerBg)
                                            .border(1.dp, HextechColors.DangerBorder, AppShapes.Chip)
                                            .clickable { onDeleteVoiceRecording(rec.id) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("✕", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HextechColors.DangerTextSoft)
                                    }
                                }
                            }
                        }

                        if (voiceRecordings.size > 6) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(AppShapes.Control)
                                    .background(HextechColors.SurfaceElevated)
                                    .clickable { showAllRecordings = !showAllRecordings }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (showAllRecordings) "최근 6개만 보기" else "이전 녹음본 ${voiceRecordings.size - 6}개 더 보기",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.HextechGold
                                )
                            }
                        }
                    }
                }
            }

            // 4. Gemini AI 설정 (한 번 설정하면 거의 안 바꿈 -> 키 있으면 기본 접힘)
            SettingsSectionCard(
                iconRes = R.drawable.ic_hex_spark,
                iconTint = if (geminiKey.isNotBlank()) HextechColors.SafeEmerald else HextechColors.WarningAmber,
                title = "Gemini AI 설정",
                badgeText = if (geminiKey.isNotBlank()) "설정됨" else "미설정",
                badgeColor = if (geminiKey.isNotBlank()) HextechColors.SafeEmerald else HextechColors.WarningAmber,
                collapsible = true,
                expanded = expandGemini,
                onToggleExpand = { expandGemini = !expandGemini }
            ) {
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = { Text("Gemini API 키 (로딩화면 · 음성)") },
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
                    shape = AppShapes.Card,
                    colors = fieldColors
                )

                val presetList = GeminiVisionClient.RECOMMENDED_MODEL_PRESETS
                val matchedPreset = presetList.firstOrNull {
                    it.modelId.equals(geminiModel.trim(), ignoreCase = true)
                }
                var showModelMenu by remember { mutableStateOf(false) }
                var isCustomModelMode by remember(geminiModel) {
                    mutableStateOf(geminiModel.isNotBlank() && matchedPreset == null)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(AppShapes.Card)
                                .background(HextechColors.SurfaceElevated)
                                .border(1.dp, HextechColors.BorderSubtle, AppShapes.Card)
                                .clickable { showModelMenu = true }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = "모델 선택",
                                    fontSize = 9.sp,
                                    color = HextechColors.TextMuted
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isCustomModelMode && geminiModel.isNotBlank() -> geminiModel
                                            isCustomModelMode -> "직접 입력"
                                            else -> matchedPreset?.labelKo ?: "자동 선택 (권장)"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = HextechColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val activeBadge = if (!isCustomModelMode) matchedPreset?.badgeKo else null
                                    if (!activeBadge.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(AppShapes.Chip)
                                                .background(HextechColors.CyanSurface)
                                                .border(0.75.dp, HextechColors.CosmicCyan.copy(alpha = 0.5f), AppShapes.Chip)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = activeBadge,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = HextechColors.CosmicCyan,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_hex_chevron),
                                contentDescription = null,
                                tint = HextechColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showModelMenu,
                            onDismissRequest = { showModelMenu = false },
                            modifier = Modifier
                                .background(HextechColors.SurfaceDark)
                                .border(1.dp, HextechColors.BorderStrong, AppShapes.Control)
                        ) {
                            presetList.forEach { preset ->
                                val selected = !isCustomModelMode && preset.modelId.equals(geminiModel.trim(), ignoreCase = true)
                                DropdownMenuItem(
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = preset.labelKo,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                                                    color = if (selected) HextechColors.HextechGold else HextechColors.TextPrimary
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(AppShapes.Chip)
                                                        .background(if (selected) HextechColors.WarningBg else HextechColors.SurfaceElevated)
                                                        .border(
                                                            0.75.dp,
                                                            if (selected) HextechColors.HextechGold.copy(alpha = 0.6f) else HextechColors.BorderSubtle,
                                                            AppShapes.Chip
                                                        )
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        text = preset.badgeKo,
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (selected) HextechColors.HextechGold else HextechColors.CosmicCyan
                                                    )
                                                }
                                            }
                                            Text(
                                                text = preset.descKo,
                                                fontSize = 10.sp,
                                                color = HextechColors.TextSecondary
                                            )
                                        }
                                    },
                                    onClick = {
                                        isCustomModelMode = false
                                        geminiModel = preset.modelId
                                        showModelMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = "직접 입력",
                                            fontSize = 12.sp,
                                            fontWeight = if (isCustomModelMode) FontWeight.ExtraBold else FontWeight.Bold,
                                            color = if (isCustomModelMode) HextechColors.HextechGold else HextechColors.TextPrimary
                                        )
                                        Text(
                                            text = "원하는 Gemini 모델 ID를 직접 기입",
                                            fontSize = 10.sp,
                                            color = HextechColors.TextSecondary
                                        )
                                    }
                                },
                                onClick = {
                                    isCustomModelMode = true
                                    showModelMenu = false
                                }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onTestGemini(geminiKey) },
                        enabled = !isTestingGemini && geminiKey.isNotBlank(),
                        shape = AppShapes.Card,
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text(
                            text = if (isTestingGemini) "확인..." else "키 확인",
                            color = HextechColors.CosmicCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }

                AnimatedVisibility(visible = isCustomModelMode) {
                    OutlinedTextField(
                        value = geminiModel,
                        onValueChange = { geminiModel = it },
                        label = { Text("커스텀 모델 ID") },
                        placeholder = { Text("gemini-2.5-flash", color = HextechColors.TextMuted, fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.Card,
                        colors = fieldColors
                    )
                }

                if (geminiTestStatus != null) {
                    Text(
                        text = geminiTestStatus,
                        fontSize = 11.sp,
                        color = if ("성공" in geminiTestStatus) HextechColors.SafeEmerald else HextechColors.DangerCrimson
                    )
                }
            }

            // 5. 앱 업데이트 (접기/펼치기 없이 바로 탭해서 확인·설치)
            val hasUpdate = availableUpdate != null
            val updateCardBorder = if (hasUpdate) {
                HextechColors.HextechGold.copy(alpha = 0.65f)
            } else {
                HextechColors.BorderSubtle
            }
            val updateActionEnabled = !isDownloadingUpdate && (hasUpdate || !isCheckingUpdate)
            val updateActionLabel = when {
                isDownloadingUpdate -> "다운로드 ${updateDownloadProgress}%"
                hasUpdate -> "${availableUpdate?.tagName.orEmpty()} 설치"
                isCheckingUpdate -> "확인 중..."
                else -> "업데이트 확인"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.Card)
                    .background(HextechColors.SurfaceCard)
                    .border(1.dp, updateCardBorder, AppShapes.Card)
                    .clickable(enabled = updateActionEnabled) {
                        if (hasUpdate) onStartAppUpdate() else onCheckAppUpdate()
                    }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_hex_update),
                            contentDescription = null,
                            tint = if (hasUpdate) HextechColors.HextechGold else HextechColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "앱 업데이트",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HextechColors.TextPrimary
                        )
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(HextechColors.SurfaceElevated)
                                .border(0.8.dp, HextechColors.BorderSubtle, AppShapes.Chip)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.TextMuted
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .background(if (hasUpdate) HextechColors.HextechGold else HextechColors.CyanSurface)
                            .then(
                                if (hasUpdate) {
                                    Modifier
                                } else {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = HextechColors.CosmicCyan.copy(alpha = 0.6f),
                                        shape = AppShapes.Chip
                                    )
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = updateActionLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (hasUpdate) HextechColors.OnAccent else HextechColors.CosmicCyan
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
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    iconRes: Int,
    iconTint: Color,
    title: String,
    badgeText: String?,
    badgeColor: Color,
    collapsible: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "sectionChevron"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.Card)
            .background(HextechColors.SurfaceCard)
            .border(1.dp, HextechColors.BorderSubtle, AppShapes.Card)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (collapsible) Modifier.clickable { onToggleExpand() } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HextechColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (badgeText != null) {
                    Box(
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .background(badgeColor.copy(alpha = 0.16f))
                            .border(0.8.dp, badgeColor.copy(alpha = 0.55f), AppShapes.Chip)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                headerAction?.invoke()
                if (collapsible) {
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_chevron),
                        contentDescription = null,
                        tint = HextechColors.TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(chevronRot)
                    )
                }
            }
        }

        if (collapsible) {
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}
