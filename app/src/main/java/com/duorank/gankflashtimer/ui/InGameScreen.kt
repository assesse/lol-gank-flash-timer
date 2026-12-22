package com.duorank.gankflashtimer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.duorank.gankflashtimer.MainUiState
import com.duorank.gankflashtimer.R
import com.duorank.gankflashtimer.domain.AlertMode
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.CosmicSource
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.EnemySlot
import com.duorank.gankflashtimer.domain.EnemyStartSide
import com.duorank.gankflashtimer.domain.FlashCalculator
import com.duorank.gankflashtimer.domain.GankAlertLevel
import com.duorank.gankflashtimer.domain.JungleDatabase
import com.duorank.gankflashtimer.domain.JungleTrackerEngine
import com.duorank.gankflashtimer.domain.ObjectiveState
import com.duorank.gankflashtimer.domain.ObjectiveTeam
import com.duorank.gankflashtimer.domain.ObjectiveTracker
import com.duorank.gankflashtimer.domain.SightedZone

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InGameScreen(
    uiState: MainUiState,
    onBackToSetup: () -> Unit,
    onToggleGameClock: () -> Unit,
    onAdjustGameClock: (Int) -> Unit,
    onSyncClock55: () -> Unit,
    onResetGameClock: () -> Unit,
    onSelectStartSide: (EnemyStartSide) -> Unit,
    onReportSighted: (SightedZone) -> Unit,
    onTriggerFlash: (EnemyRole) -> Unit,
    onAdjustFlashLate: (EnemyRole) -> Unit,
    onCancelFlash: (EnemyRole) -> Unit,
    onTriggerUlt: (EnemyRole) -> Unit,
    onAdjustUltLate: (EnemyRole) -> Unit,
    onCancelUlt: (EnemyRole) -> Unit,
    onCycleUltRank: (EnemyRole) -> Unit,
    onToggleCosmic: (EnemyRole) -> Unit,
    onToggleLucidity: (EnemyRole) -> Unit,
    onRecordDragon: (ObjectiveTeam) -> Unit,
    onAdjustDragonLate: () -> Unit,
    onCancelDragon: () -> Unit,
    onCycleDragonCount: (ObjectiveTeam) -> Unit,
    onRecordBaron: () -> Unit,
    onAdjustBaronLate: () -> Unit,
    onCancelBaron: () -> Unit,
    onAssignChampion: (EnemyRole, Champion) -> Unit,
    onSwapRoles: (EnemyRole, EnemyRole) -> Unit,
    onToggleVoice: () -> Unit,
    onCycleAlertMode: () -> Unit,
    onOpenDuoDialog: () -> Unit
) {
    val context = LocalContext.current
    var pickerTargetRole by remember { mutableStateOf<EnemyRole?>(null) }
    var manualJungleCollapsed by remember { mutableStateOf<Boolean?>(null) }

    val tracker = uiState.trackerState
    LaunchedEffect(tracker.isFirstClearDone) {
        manualJungleCollapsed = if (tracker.isFirstClearDone) true else null
    }
    val isJungleCollapsed = manualJungleCollapsed ?: tracker.isFirstClearDone

    val pulseTransition = rememberInfiniteTransition(label = "dangerBorder")
    val dangerPulse by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "dangerPulse"
    )

    val panelBorderColor = when (tracker.alertLevel) {
        GankAlertLevel.DANGER -> HextechColors.DangerCrimson.copy(alpha = dangerPulse)
        GankAlertLevel.APPROACHING -> HextechColors.WarningAmber.copy(alpha = 0.85f)
        GankAlertLevel.SAFE -> HextechColors.BorderSubtle
    }
    val panelBgColor by animateColorAsState(
        targetValue = when (tracker.alertLevel) {
            GankAlertLevel.DANGER -> HextechColors.DangerBg
            GankAlertLevel.APPROACHING -> HextechColors.WarningBg
            GankAlertLevel.SAFE -> HextechColors.SurfaceCard
        },
        label = "panelBg"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(HextechColors.BgObsidian)
            .safeDrawingPadding()
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        // S26 Ultra (~747dp safe height @ 600dpi): ensure full tactical panel & start-side pills never clip
        val tacticalHeight = if (maxHeight >= 710.dp) 152.dp else 144.dp
        val minimapSize = if (maxHeight >= 710.dp) 132.dp else 124.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // 1. Compact HUD Top Bar: Back | Clock (-5 / 02:45 / +5 / 0:55) | OP.GG + Mic + Alert Mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(AppShapes.Control)
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                        .clickable { onBackToSetup() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("←", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                }

                // Game Clock Cluster
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(AppShapes.Card)
                        .background(HextechColors.SurfaceElevated)
                        .border(
                            width = 1.dp,
                            color = if (uiState.isGameClockRunning) HextechColors.SafeEmerald.copy(alpha = 0.7f) else HextechColors.BorderSubtle,
                            shape = AppShapes.Card
                        )
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                ) {
                    SmallClockBtn("-5") { onAdjustGameClock(-5) }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .combinedClickable(
                                onClick = onToggleGameClock,
                                onLongClick = onResetGameClock
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (uiState.isGameClockRunning) HextechColors.SafeEmerald
                                    else HextechColors.WarningAmber
                                )
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = FlashCalculator.formatClockMinSec(uiState.gameTimeSec),
                            style = TextStyle(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextPrimary,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    SmallClockBtn("+5") { onAdjustGameClock(5) }

                    if (uiState.gameTimeSec < 75) {
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(HextechColors.PrimaryAccent.copy(alpha = 0.16f))
                                .border(1.dp, HextechColors.PrimaryAccent.copy(alpha = 0.65f), AppShapes.Chip)
                                .clickable { onSyncClock55() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "0:55",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.PrimaryAccent
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val lookupId = uiState.lookupRiotId
                    if (lookupId != null) {
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(AppShapes.Control)
                                .background(HextechColors.SurfaceElevated)
                                .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.55f), AppShapes.Control)
                                .clickable { openOpggLivePage(context, lookupId) }
                                .padding(horizontal = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "전적",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.CosmicCyan
                            )
                        }
                    }

                    val alertIconRes = when (uiState.settings.alertMode) {
                        AlertMode.SOUND_VIBRATE -> R.drawable.ic_hex_sound
                        AlertMode.VIBRATE_ONLY -> R.drawable.ic_hex_vibrate
                        AlertMode.VISUAL_ONLY -> R.drawable.ic_hex_mute
                    }
                    val alertIconTint = when (uiState.settings.alertMode) {
                        AlertMode.SOUND_VIBRATE -> HextechColors.HextechGold
                        AlertMode.VIBRATE_ONLY -> HextechColors.CosmicCyan
                        AlertMode.VISUAL_ONLY -> HextechColors.TextMuted
                    }
                    val micBg = when {
                        uiState.isVoiceSpeechActive || uiState.isAnalyzingVoice ->
                            HextechColors.CosmicCyan.copy(alpha = 0.28f)
                        uiState.isVoiceListening ->
                            HextechColors.SafeEmerald.copy(alpha = 0.22f)
                        else -> HextechColors.SurfaceElevated
                    }
                    val micBorder = when {
                        uiState.isVoiceSpeechActive || uiState.isAnalyzingVoice -> HextechColors.CosmicCyan
                        uiState.isVoiceListening -> HextechColors.SafeEmerald
                        else -> HextechColors.BorderSubtle
                    }
                    val micTint = when {
                        uiState.isVoiceSpeechActive || uiState.isAnalyzingVoice -> HextechColors.CosmicCyan
                        uiState.isVoiceListening -> HextechColors.SafeEmerald
                        else -> HextechColors.TextSecondary
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(AppShapes.Control)
                            .background(micBg)
                            .border(
                                width = if (uiState.isVoiceListening) 1.5.dp else 1.dp,
                                color = micBorder,
                                shape = AppShapes.Control
                            )
                            .clickable { onToggleVoice() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_hex_mic),
                            contentDescription = "음성 인식",
                            tint = micTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(AppShapes.Control)
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                            .clickable { onCycleAlertMode() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(alertIconRes),
                            contentDescription = "알림 모드",
                            tint = alertIconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // 2. Upper Tactical Panel: Auto-collapses after 1st clear briefing so Flash cards expand larger
            val pillText = uiState.lastVoiceFeedback ?: when {
                uiState.isAnalyzingVoice -> "음성 인식 중..."
                uiState.isVoiceSpeechActive -> "듣는 중..."
                else -> null
            }

            if (isJungleCollapsed) {
                val collapsedHeadlineColor = if (tracker.isFirstClearDone) {
                    HextechColors.TextSecondary
                } else {
                    when (tracker.alertLevel) {
                        GankAlertLevel.DANGER -> HextechColors.DangerCrimson
                        GankAlertLevel.APPROACHING -> HextechColors.WarningAmber
                        GankAlertLevel.SAFE -> HextechColors.TextSecondary
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(AppShapes.Card)
                        .background(if (!tracker.isFirstClearDone) panelBgColor else HextechColors.SurfaceCard)
                        .border(1.dp, if (!tracker.isFirstClearDone) panelBorderColor else HextechColors.BorderSubtle, AppShapes.Card)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val jgChamp = uiState.enemyJungler
                    ChampionAvatar(
                        champion = jgChamp,
                        size = 26.dp,
                        borderColor = HextechColors.BorderSubtle,
                        fallbackLabel = "JG"
                    )
                    Text(
                        text = if (tracker.isFirstClearDone) {
                            "${jgChamp?.nameKo ?: "정글 미지정"} · 첫 동선 브리핑 완료"
                        } else {
                            "${jgChamp?.nameKo ?: "정글"} · ${tracker.statusHeadline}"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = collapsedHeadlineColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (pillText != null) {
                        val pillColor = when {
                            uiState.lastVoiceFeedback != null && uiState.isVoiceFeedbackError -> HextechColors.WarningAmber
                            uiState.lastVoiceFeedback != null -> HextechColors.SafeEmerald
                            else -> HextechColors.CosmicCyan
                        }
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Card)
                                .background(HextechColors.SurfaceDark.copy(alpha = 0.92f))
                                .border(1.dp, pillColor, AppShapes.Card)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = pillText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = pillColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (uiState.duoState.isConnected) {
                        val duoColor = if (uiState.duoState.isPartnerOnline) {
                            HextechColors.SafeEmerald
                        } else {
                            HextechColors.WarningAmber
                        }
                        Row(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(
                                    if (uiState.duoState.isPartnerOnline) HextechColors.SafeBg else HextechColors.WarningBg
                                )
                                .border(1.dp, duoColor.copy(alpha = 0.65f), AppShapes.Chip)
                                .clickable { onOpenDuoDialog() }
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(duoColor)
                            )
                            Text(
                                text = "듀오",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = duoColor
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.BorderSubtle, AppShapes.Chip)
                            .clickable { manualJungleCollapsed = false }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "동선 ▾",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.TextPrimary
                        )
                    }
                }
            } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(tacticalHeight)
            ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(AppShapes.Card)
                    .background(panelBgColor)
                    .border(
                        width = if (tracker.alertLevel == GankAlertLevel.DANGER) 2.dp else 1.dp,
                        color = panelBorderColor,
                        shape = AppShapes.Card
                    )
                    .padding(7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SummonerRiftMinimap(
                    ourTeamSide = uiState.ourTeamSide,
                    startSide = uiState.enemyStartSide,
                    trackerState = tracker,
                    gameTimeSec = uiState.gameTimeSec,
                    modifier = Modifier.size(minimapSize),
                    onSelectStartSide = onSelectStartSide,
                    onReportSighted = onReportSighted
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Enemy Jungler Chip
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val jgChamp = uiState.enemyJungler
                        ChampionAvatar(
                            champion = jgChamp,
                            size = 30.dp,
                            borderColor = HextechColors.HextechGold,
                            fallbackLabel = "JG"
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = jgChamp?.nameKo ?: "정글 미지정",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val milestones = JungleTrackerEngine.campMilestones(jgChamp)
                            val badge = jgChamp?.let {
                                val p = JungleDatabase.getProfile(it)
                                "${p.archetype.badgeKo} · 윗${FlashCalculator.formatMinSec(milestones.topQuadrantSec)}·6캠${FlashCalculator.formatMinSec(milestones.sixCampSec)}"
                            } ?: "윗${FlashCalculator.formatMinSec(milestones.topQuadrantSec)}·5캠${FlashCalculator.formatMinSec(milestones.fiveCampSec)}·6캠${FlashCalculator.formatMinSec(milestones.sixCampSec)}"
                            Text(
                                text = badge,
                                fontSize = 9.5.sp,
                                color = HextechColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        if (uiState.duoState.isConnected) {
                            val duoColor = if (uiState.duoState.isPartnerOnline) {
                                HextechColors.SafeEmerald
                            } else {
                                HextechColors.WarningAmber
                            }
                            Row(
                                modifier = Modifier
                                    .clip(AppShapes.Chip)
                                    .background(
                                        if (uiState.duoState.isPartnerOnline) HextechColors.SafeBg else HextechColors.WarningBg
                                    )
                                    .border(1.dp, duoColor.copy(alpha = 0.65f), AppShapes.Chip)
                                    .clickable { onOpenDuoDialog() }
                                    .padding(horizontal = 5.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(duoColor)
                                )
                                Text(
                                    text = "듀오",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = duoColor
                                )
                            }
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(HextechColors.SurfaceElevated)
                                .border(1.dp, HextechColors.BorderSubtle, AppShapes.Chip)
                                .clickable { manualJungleCollapsed = true }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "접기 ▴",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.TextSecondary
                            )
                        }
                    }

                    // Bot Gank Alert Status Block
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppShapes.Control)
                            .background(Color(0x55000000))
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        val statusColor = when (tracker.alertLevel) {
                            GankAlertLevel.DANGER -> HextechColors.DangerCrimson
                            GankAlertLevel.APPROACHING -> HextechColors.WarningAmber
                            GankAlertLevel.SAFE -> HextechColors.SafeEmerald
                        }
                        Text(
                            text = tracker.statusHeadline,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tracker.activeOrNextWindowLabel,
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.TextPrimary,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val delta = tracker.secondsUntilDanger
                            if (delta != null && delta > 0) {
                                Text(
                                    text = "-${delta}s",
                                    style = TextStyle(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (delta <= 12) HextechColors.WarningAmber else HextechColors.TextSecondary,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }

                    // 3 Tactile Start-Side Pills (explicit height prevents clipping at 600dpi)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EnemyStartSide.entries.forEach { side ->
                            val selected = uiState.enemyStartSide == side
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(AppShapes.Chip)
                                    .background(if (selected) HextechColors.HextechGold.copy(alpha = 0.24f) else Color(0x44000000))
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) HextechColors.HextechGold else HextechColors.BorderSubtle,
                                        shape = AppShapes.Chip
                                    )
                                    .clickable { onSelectStartSide(side) }
                                    .padding(horizontal = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = side.labelKo,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selected) HextechColors.HextechGold else HextechColors.TextSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            if (pillText != null) {
                val pillColor = when {
                    uiState.lastVoiceFeedback != null && uiState.isVoiceFeedbackError -> HextechColors.WarningAmber
                    uiState.lastVoiceFeedback != null -> HextechColors.SafeEmerald
                    else -> HextechColors.CosmicCyan
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .clip(AppShapes.Control)
                        .background(HextechColors.SurfaceDark.copy(alpha = 0.92f))
                        .border(1.dp, pillColor, AppShapes.Control)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = pillText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            }
            }

            // 2.5 Compact Neutral Objective Timer Bar (Dragon/Elder + Baron Nashor)
            ObjectiveTimerBar(
                objectives = uiState.objectives,
                nowElapsedMs = uiState.nowElapsedMs,
                gameTimeSec = uiState.gameTimeSec,
                isGameClockRunning = uiState.isGameClockRunning,
                onRecordDragon = onRecordDragon,
                onAdjustDragonLate = onAdjustDragonLate,
                onCancelDragon = onCancelDragon,
                onCycleDragonCount = onCycleDragonCount,
                onRecordBaron = onRecordBaron,
                onAdjustBaronLate = onAdjustBaronLate,
                onCancelBaron = onCancelBaron
            )

            // 3. Five Enemy Flash Timer Cards (TOP, JG, MID, BOT, SUP — ZERO SCROLL)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                uiState.enemies.forEach { slot ->
                    EnemyFlashCard(
                        slot = slot,
                        nowElapsedMs = uiState.nowElapsedMs,
                        gameTimeSec = uiState.gameTimeSec,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        onTapAvatar = { pickerTargetRole = slot.role },
                        onTapFlash = { onTriggerFlash(slot.role) },
                        onTapMinus10 = { onAdjustFlashLate(slot.role) },
                        onTapCancel = { onCancelFlash(slot.role) },
                        onTapUlt = { onTriggerUlt(slot.role) },
                        onLongPressUlt = { onCycleUltRank(slot.role) },
                        onTapUltMinus10 = { onAdjustUltLate(slot.role) },
                        onTapUltCancel = { onCancelUlt(slot.role) },
                        onToggleCosmic = { onToggleCosmic(slot.role) },
                        onToggleLucidity = { onToggleLucidity(slot.role) }
                    )
                }
            }
        }
    }

    pickerTargetRole?.let { targetRole ->
        ChampionPickerSheet(
            title = "${targetRole.label} 챔피언 변경 · 라인 맞바꾸기",
            champions = uiState.allChampions,
            currentRole = targetRole,
            onSwapWithRole = { otherRole ->
                onSwapRoles(targetRole, otherRole)
                pickerTargetRole = null
            },
            onSelect = { champ ->
                onAssignChampion(targetRole, champ)
                pickerTargetRole = null
            },
            onDismiss = { pickerTargetRole = null }
        )
    }
}

@Composable
private fun SmallClockBtn(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(AppShapes.Chip)
            .background(HextechColors.SurfaceDark)
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = HextechColors.TextSecondary
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ObjectiveTimerBar(
    objectives: ObjectiveState,
    nowElapsedMs: Long,
    gameTimeSec: Int,
    isGameClockRunning: Boolean,
    onRecordDragon: (ObjectiveTeam) -> Unit,
    onAdjustDragonLate: () -> Unit,
    onCancelDragon: () -> Unit,
    onCycleDragonCount: (ObjectiveTeam) -> Unit,
    onRecordBaron: () -> Unit,
    onAdjustBaronLate: () -> Unit,
    onCancelBaron: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val dragonRem = ObjectiveTracker.remainingDragonSec(objectives, nowElapsedMs)
    val dragonReturnSec = ObjectiveTracker.returnDragonGameSec(objectives)
    val dragonInitRem = if (!objectives.isDragonOnRespawn &&
        objectives.dragonEventId == 0L &&
        (isGameClockRunning || gameTimeSec > 0) &&
        gameTimeSec < ObjectiveTracker.DRAGON_FIRST_SPAWN_SEC
    ) {
        ObjectiveTracker.DRAGON_FIRST_SPAWN_SEC - gameTimeSec
    } else null
    val dragonUrgent = (dragonRem != null && dragonRem <= 30) || (dragonInitRem != null && dragonInitRem <= 30)
    val dragonWardSoon = (dragonRem != null && dragonRem in 31..90) || (dragonInitRem != null && dragonInitRem in 31..90)

    val dragonBorderColor = when {
        dragonUrgent -> HextechColors.DangerCrimson
        objectives.isElderPhase && objectives.isDragonOnRespawn -> HextechColors.UltViolet
        objectives.isDragonOnRespawn -> HextechColors.FlashGold
        dragonWardSoon -> HextechColors.WarningAmber
        else -> HextechColors.BorderSubtle
    }
    val dragonBgColor = when {
        dragonUrgent -> HextechColors.DangerBg
        objectives.isElderPhase && objectives.isDragonOnRespawn -> HextechColors.UltSurface
        objectives.isDragonOnRespawn -> HextechColors.FlashGold.copy(alpha = 0.12f)
        else -> HextechColors.SurfaceCard
    }

    val baronRem = ObjectiveTracker.remainingBaronSec(objectives, nowElapsedMs)
    val baronReturnSec = ObjectiveTracker.returnBaronGameSec(objectives)
    val baronInitRem = if (!objectives.isBaronOnRespawn &&
        objectives.baronEventId == 0L &&
        (isGameClockRunning || gameTimeSec > 0) &&
        gameTimeSec < ObjectiveTracker.BARON_FIRST_SPAWN_SEC
    ) {
        ObjectiveTracker.BARON_FIRST_SPAWN_SEC - gameTimeSec
    } else null
    val baronUrgent = (baronRem != null && baronRem <= 30) || (baronInitRem != null && baronInitRem <= 30)
    val baronWardSoon = (baronRem != null && baronRem in 31..90) || (baronInitRem != null && baronInitRem in 31..90)

    val baronBorderColor = when {
        baronUrgent -> HextechColors.DangerCrimson
        objectives.isBaronOnRespawn -> HextechColors.UltViolet
        baronWardSoon -> HextechColors.WarningAmber
        else -> HextechColors.BorderSubtle
    }
    val baronBgColor = when {
        baronUrgent -> HextechColors.DangerBg
        objectives.isBaronOnRespawn -> HextechColors.UltSurface
        else -> HextechColors.SurfaceCard
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Left: Dragon / Elder (Full-height touch zones)
        Row(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight()
                .clip(AppShapes.Card)
                .background(dragonBgColor)
                .border(if (objectives.isDragonOnRespawn || dragonUrgent) 1.5.dp else 1.dp, dragonBorderColor, AppShapes.Card),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dragonRem != null) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAdjustDragonLate()
                        }
                        .padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (objectives.isElderPhase) "장로" else "용",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (objectives.isElderPhase) HextechColors.UltViolet else HextechColors.FlashGold
                            )
                            Text(
                                text = FlashCalculator.formatMinSec(dragonRem),
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (dragonUrgent) HextechColors.DangerTextSoft else HextechColors.TextPrimary,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                    val subText = buildString {
                        dragonReturnSec?.let { append("@${FlashCalculator.formatMinSec(it)} · ") }
                        append("아${objectives.allyDragonCount}:적${objectives.enemyDragonCount}")
                    }
                    Text(
                        text = subText,
                        fontSize = 9.sp,
                        color = HextechColors.TextSecondary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(dragonBorderColor.copy(alpha = 0.45f))
                )
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .fillMaxHeight()
                        .background(HextechColors.DangerBg)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onCancelDragon()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = HextechColors.DangerTextSoft)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(end = 2.dp)
                    ) {
                        Text(
                            text = if (objectives.isElderPhase) "장로" else "드래곤",
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (objectives.isElderPhase) HextechColors.UltViolet else HextechColors.TextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                        val readyLabel = when {
                            dragonInitRem != null -> "-${FlashCalculator.formatMinSec(dragonInitRem)}"
                            isGameClockRunning || gameTimeSec >= ObjectiveTracker.DRAGON_FIRST_SPAWN_SEC -> "출현"
                            else -> "5:00"
                        }
                        Text(
                            text = readyLabel,
                            style = TextStyle(
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dragonWardSoon || dragonUrgent) HextechColors.WarningAmber else HextechColors.TextMuted,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(AppShapes.Chip)
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.45f), AppShapes.Chip)
                            .combinedClickable(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRecordDragon(ObjectiveTeam.ALLY)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onCycleDragonCount(ObjectiveTeam.ALLY)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "우리 ${objectives.allyDragonCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HextechColors.CosmicCyan,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(AppShapes.Chip)
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.DangerCrimson.copy(alpha = 0.45f), AppShapes.Chip)
                            .combinedClickable(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRecordDragon(ObjectiveTeam.ENEMY)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onCycleDragonCount(ObjectiveTeam.ENEMY)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "상대 ${objectives.enemyDragonCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HextechColors.DangerTextSoft,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Right: Baron Nashor (Whole card clickable when ready, split when active)
        Row(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .clip(AppShapes.Card)
                .background(baronBgColor)
                .border(if (objectives.isBaronOnRespawn || baronUrgent) 1.5.dp else 1.dp, baronBorderColor, AppShapes.Card),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (baronRem != null) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAdjustBaronLate()
                        }
                        .padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "바론",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.UltViolet
                            )
                            Text(
                                text = FlashCalculator.formatMinSec(baronRem),
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (baronUrgent) HextechColors.DangerTextSoft else HextechColors.TextPrimary,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                    Text(
                        text = baronReturnSec?.let { "@${FlashCalculator.formatMinSec(it)}" } ?: "6:00 리스폰",
                        fontSize = 9.sp,
                        color = HextechColors.TextSecondary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(baronBorderColor.copy(alpha = 0.45f))
                )
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .fillMaxHeight()
                        .background(HextechColors.DangerBg)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onCancelBaron()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = HextechColors.DangerTextSoft)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRecordBaron()
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = "바론",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.TextSecondary
                        )
                        val baronReady = when {
                            baronInitRem != null -> "-${FlashCalculator.formatMinSec(baronInitRem)}"
                            isGameClockRunning || gameTimeSec >= ObjectiveTracker.BARON_FIRST_SPAWN_SEC -> "출현"
                            else -> "20:00"
                        }
                        Text(
                            text = baronReady,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (baronWardSoon || baronUrgent) HextechColors.WarningAmber else HextechColors.TextMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.UltViolet.copy(alpha = 0.45f), AppShapes.Chip)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "처치",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HextechColors.UltViolet
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EnemyFlashCard(
    slot: EnemySlot,
    nowElapsedMs: Long,
    gameTimeSec: Int,
    modifier: Modifier = Modifier,
    onTapAvatar: () -> Unit,
    onTapFlash: () -> Unit,
    onTapMinus10: () -> Unit,
    onTapCancel: () -> Unit,
    onTapUlt: () -> Unit,
    onLongPressUlt: () -> Unit,
    onTapUltMinus10: () -> Unit,
    onTapUltCancel: () -> Unit,
    onToggleCosmic: () -> Unit,
    onToggleLucidity: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val totalCdSec = FlashCalculator.effectiveFlashCooldownSec(slot.hasCosmicInsight, slot.hasLucidityBoots)
    val remainingSec = FlashCalculator.remainingFlashSec(
        castElapsedMs = slot.flashCastElapsedMs,
        nowElapsedMs = nowElapsedMs,
        hasCosmicInsight = slot.hasCosmicInsight,
        hasLucidityBoots = slot.hasLucidityBoots
    )
    val isCountingDown = slot.hasFlashSpell && slot.flashCastElapsedMs != null && remainingSec > 0
    val progressFraction = if (isCountingDown && totalCdSec > 0) {
        (remainingSec.toFloat() / totalCdSec.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val returnGameSec = if (isCountingDown) {
        FlashCalculator.returnGameTimeSec(slot.flashCastGameSec, slot.hasCosmicInsight, slot.hasLucidityBoots)
    } else null

    val ultRefGameSec = slot.ultCastGameSec?.takeIf { it > 0 } ?: gameTimeSec
    val ultRank = FlashCalculator.effectiveUltRank(slot.role, ultRefGameSec, slot.ultRankOverride)
    val totalUltCdSec = FlashCalculator.effectiveUltCooldownSec(
        champion = slot.champion,
        role = slot.role,
        gameTimeSec = ultRefGameSec,
        hasLucidityBoots = slot.hasLucidityBoots,
        hasUltimateHunter = slot.hasUltimateHunter,
        rankOverride = slot.ultRankOverride
    )
    val remainingUltSec = FlashCalculator.remainingUltSec(
        slot = slot,
        nowElapsedMs = nowElapsedMs,
        currentGameTimeSec = gameTimeSec
    )
    val isUltCountingDown = slot.ultCastElapsedMs != null && remainingUltSec > 0
    val ultProgressFraction = if (isUltCountingDown && totalUltCdSec > 0) {
        (remainingUltSec.toFloat() / totalUltCdSec.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val returnUltGameSec = if (isUltCountingDown) {
        FlashCalculator.returnUltGameTimeSec(slot, gameTimeSec)
    } else null

    val cardBorder = when {
        (isCountingDown && remainingSec <= 30) || (isUltCountingDown && remainingUltSec <= 15) ->
            HextechColors.WarningAmber.copy(alpha = 0.85f)
        else -> HextechColors.BorderSubtle
    }

    Row(
        modifier = modifier
            .clip(AppShapes.Card)
            .background(HextechColors.SurfaceCard)
            .border(1.dp, cardBorder, AppShapes.Card)
            .padding(horizontal = 5.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Left: Role + Champion Avatar (tap to pick/swap)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .width(44.dp)
                .fillMaxHeight()
                .clip(AppShapes.Control)
                .clickable { onTapAvatar() }
        ) {
            Box(contentAlignment = Alignment.TopStart) {
                ChampionAvatar(
                    champion = slot.champion,
                    size = 38.dp,
                    borderColor = when {
                        isCountingDown -> if (remainingSec <= 30) HextechColors.WarningAmber else HextechColors.FlashGold
                        isUltCountingDown -> if (remainingUltSec <= 15) HextechColors.WarningAmber else HextechColors.UltViolet
                        slot.role == EnemyRole.JG -> HextechColors.PrimaryAccent
                        else -> HextechColors.BorderSubtle
                    },
                    fallbackLabel = slot.role.label
                )
                if (slot.champion != null) {
                    Box(
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .background(HextechColors.BgObsidian.copy(alpha = 0.9f))
                            .border(0.75.dp, HextechColors.BorderSubtle, AppShapes.Chip)
                            .padding(horizontal = 3.dp, vertical = 0.5.dp)
                    ) {
                        Text(
                            text = slot.role.label,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (slot.role == EnemyRole.JG) HextechColors.PrimaryAccent else HextechColors.TextSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = slot.champion?.nameKo ?: slot.role.label,
                fontSize = 9.sp,
                color = HextechColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Center-Left: Flash Timer Tile — Cooldown-Only Lighting
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(AppShapes.Control)
                .background(
                    when {
                        !slot.hasFlashSpell -> HextechColors.SurfaceDark
                        isCountingDown -> if (remainingSec <= 30) HextechColors.WarningBg else HextechColors.FlashGold.copy(alpha = 0.16f)
                        else -> HextechColors.SurfaceElevated
                    }
                )
                .border(
                    width = if (isCountingDown) 1.5.dp else 1.dp,
                    color = when {
                        !slot.hasFlashSpell -> HextechColors.BorderSubtle
                        isCountingDown -> if (remainingSec <= 30) HextechColors.WarningAmber else HextechColors.FlashGold
                        else -> HextechColors.BorderSubtle
                    },
                    shape = AppShapes.Control
                )
                .then(
                    if (!slot.hasFlashSpell || !isCountingDown) {
                        Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTapFlash()
                        }
                    } else Modifier
                )
        ) {
            if (!slot.hasFlashSpell) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "점멸 없음",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.TextMuted
                    )
                }
            } else if (!isCountingDown) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_spell_flash),
                                contentDescription = "Flash",
                                modifier = Modifier
                                    .size(22.dp)
                                    .alpha(0.75f)
                                    .clip(AppShapes.Chip)
                                    .border(1.dp, HextechColors.BorderStrong, AppShapes.Chip)
                            )
                            Text(
                                text = "점멸",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.TextMuted
                            )
                        }
                        Text(
                            text = FlashCalculator.formatMinSec(totalCdSec),
                            style = TextStyle(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (totalCdSec < 300) HextechColors.CosmicCyan else HextechColors.TextMuted,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                    Text(
                        text = "ON",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.TextMuted
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .background(
                            if (remainingSec <= 30) HextechColors.WarningAmber.copy(alpha = 0.24f)
                            else HextechColors.FlashGold.copy(alpha = 0.22f)
                        )
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTapMinus10()
                            }
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = FlashCalculator.formatMinSec(remainingSec),
                            style = TextStyle(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (remainingSec <= 30) HextechColors.WarningAmber else HextechColors.FlashGold,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        if (returnGameSec != null && (gameTimeSec > 0 || (slot.flashCastGameSec ?: 0) > 0)) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "@${FlashCalculator.formatClockMinSec(returnGameSec)}",
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.CosmicCyan,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(HextechColors.BorderSubtle)
                    )
                    Box(
                        modifier = Modifier
                            .width(32.dp)
                            .fillMaxHeight()
                            .background(HextechColors.DangerBg)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTapCancel()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "✕",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HextechColors.DangerTextSoft
                        )
                    }
                }
            }
        }

        // Center-Right: Ultimate (R) Timer Tile — Cooldown-Only Lighting
        val isFormUlt = slot.champion?.isFormOrShortUlt == true
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(AppShapes.Control)
                .background(
                    when {
                        isUltCountingDown -> if (remainingUltSec <= 15) HextechColors.WarningBg else HextechColors.UltViolet.copy(alpha = 0.16f)
                        isFormUlt -> HextechColors.SurfaceDark
                        else -> HextechColors.SurfaceElevated
                    }
                )
                .border(
                    width = if (isUltCountingDown) 1.5.dp else 1.dp,
                    color = when {
                        isUltCountingDown -> if (remainingUltSec <= 15) HextechColors.WarningAmber else HextechColors.UltViolet
                        else -> HextechColors.BorderSubtle
                    },
                    shape = AppShapes.Control
                )
                .then(
                    if (!isUltCountingDown) {
                        Modifier.combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTapUlt()
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressUlt()
                            }
                        )
                    } else Modifier
                )
        ) {
            if (!isUltCountingDown) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            UltSpellIcon(ultIconUrl = slot.champion?.ultIconUrl, isFormUlt = isFormUlt)
                            Text(
                                text = "궁",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.TextMuted
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(
                                    if (slot.ultRankOverride != null) HextechColors.CyanSurface
                                    else HextechColors.SurfaceDark
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (slot.ultRankOverride != null) HextechColors.CosmicCyan else HextechColors.BorderSubtle,
                                    shape = AppShapes.Chip
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onLongPressUlt()
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (slot.ultRankOverride != null) "R$ultRank*" else "R$ultRank",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (slot.ultRankOverride != null) HextechColors.CosmicCyan else HextechColors.TextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isFormUlt) "변신" else "ON",
                            fontSize = if (isFormUlt) 12.sp else 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.TextMuted
                        )
                        Text(
                            text = FlashCalculator.formatMinSec(totalUltCdSec),
                            style = TextStyle(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.TextMuted,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ultProgressFraction)
                        .background(
                            if (remainingUltSec <= 15) HextechColors.WarningAmber.copy(alpha = 0.24f)
                            else HextechColors.UltVioletDeep.copy(alpha = 0.34f)
                        )
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTapUltMinus10()
                            }
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = FlashCalculator.formatMinSec(remainingUltSec),
                            style = TextStyle(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (remainingUltSec <= 15) HextechColors.WarningAmber else HextechColors.UltViolet,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        if (returnUltGameSec != null && (gameTimeSec > 0 || (slot.ultCastGameSec ?: 0) > 0)) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "@${FlashCalculator.formatClockMinSec(returnUltGameSec)}",
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.CosmicCyan,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(HextechColors.BorderSubtle)
                    )
                    Box(
                        modifier = Modifier
                            .width(32.dp)
                            .fillMaxHeight()
                            .background(HextechColors.DangerBg)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTapUltCancel()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "✕",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HextechColors.DangerTextSoft
                        )
                    }
                }
            }
        }

        // Right: Full-Height Labeled Cosmic Insight (우통) & Lucidity Boots (쿨신) Pill Toggles
        Column(
            modifier = Modifier
                .width(46.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HastePillToggle(
                drawableRes = R.drawable.ic_rune_cosmic,
                active = slot.hasCosmicInsight,
                activeRing = HextechColors.CosmicCyan,
                activeBg = HextechColors.CyanSurface,
                badge = when {
                    slot.cosmicSource == CosmicSource.RIOT_CONFIRMED && slot.hasCosmicInsight -> "✓"
                    slot.cosmicSource == CosmicSource.INSPIRATION_CANDIDATE && !slot.hasCosmicInsight -> "?"
                    else -> null
                },
                badgeColor = if (slot.cosmicSource == CosmicSource.RIOT_CONFIRMED) HextechColors.SafeEmerald else HextechColors.CosmicCyan,
                label = "우통",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleCosmic()
                }
            )
            HastePillToggle(
                drawableRes = R.drawable.ic_item_lucidity,
                active = slot.hasLucidityBoots,
                activeRing = HextechColors.LucidityBlue,
                activeBg = HextechColors.LucidityBlue.copy(alpha = 0.16f),
                badge = if (slot.hasUltimateHunter) "궁" else null,
                badgeColor = HextechColors.UltViolet,
                label = "쿨신",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleLucidity()
                }
            )
        }
    }
}

@Composable
private fun UltSpellIcon(
    ultIconUrl: String?,
    isFormUlt: Boolean
) {
    val borderColor = if (isFormUlt) HextechColors.BorderStrong else HextechColors.BorderStrong
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(AppShapes.Chip)
            .background(HextechColors.SurfaceDark)
            .border(1.dp, borderColor, AppShapes.Chip),
        contentAlignment = Alignment.Center
    ) {
        if (!ultIconUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(ultIconUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "R",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    Text(
                        text = "R",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = borderColor
                    )
                },
                loading = {
                    Text(
                        text = "R",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = borderColor
                    )
                }
            )
        } else {
            Text(
                text = "R",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = borderColor
            )
        }
    }
}

@Composable
private fun HastePillToggle(
    drawableRes: Int,
    active: Boolean,
    activeRing: Color,
    activeBg: Color,
    badge: String?,
    badgeColor: Color,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(AppShapes.Chip)
            .background(if (active) activeBg else HextechColors.SurfaceDark)
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) activeRing else HextechColors.BorderSubtle,
                shape = AppShapes.Chip
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 3.dp)
        ) {
            Image(
                painter = painterResource(drawableRes),
                contentDescription = label,
                modifier = Modifier
                    .size(15.dp)
                    .clip(AppShapes.Chip)
                    .alpha(if (active) 1f else 0.38f)
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (active) HextechColors.TextPrimary else HextechColors.TextMuted,
                maxLines = 1,
                softWrap = false
            )
        }
        if (badge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
                    .padding(horizontal = 2.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badge,
                    fontSize = 6.5.sp,
                    lineHeight = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.Black
                )
            }
        }
    }
}
