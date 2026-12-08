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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
    onCycleAlertMode: () -> Unit
) {
    val context = LocalContext.current
    var pickerTargetRole by remember { mutableStateOf<EnemyRole?>(null) }
    var forceExpandJungle by remember { mutableStateOf(false) }

    val tracker = uiState.trackerState
    LaunchedEffect(tracker.isFirstClearDone) {
        if (!tracker.isFirstClearDone) {
            forceExpandJungle = false
        }
    }
    val isJungleCollapsed = tracker.isFirstClearDone && !forceExpandJungle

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
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        // S26 Ultra (~860dp safe height) gets lush 192dp tactical top panel; smaller screens scale cleanly
        val tacticalHeight = if (maxHeight >= 760.dp) 176.dp else 154.dp
        val minimapSize = if (maxHeight >= 760.dp) 158.dp else 140.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 1. Compact HUD Top Bar: Back | Clock (-5s / 02:45 / +5s / 0:55) | OP.GG + Mic + Alert Mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(9.dp))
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
                        .clip(RoundedCornerShape(11.dp))
                        .background(HextechColors.SurfaceElevated)
                        .border(
                            width = 1.dp,
                            color = if (uiState.isGameClockRunning) HextechColors.SafeEmerald.copy(alpha = 0.65f) else HextechColors.BorderSubtle,
                            shape = RoundedCornerShape(11.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 3.dp)
                ) {
                    SmallClockBtn("-5s") { onAdjustGameClock(-5) }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(
                                onClick = onToggleGameClock,
                                onLongClick = onResetGameClock
                            )
                            .padding(horizontal = 5.dp, vertical = 2.dp)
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
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = FlashCalculator.formatClockMinSec(uiState.gameTimeSec),
                            style = TextStyle(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextPrimary,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    SmallClockBtn("+5s") { onAdjustGameClock(5) }

                    if (uiState.gameTimeSec < 75) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(HextechColors.HextechGold.copy(alpha = 0.2f))
                                .border(1.dp, HextechColors.HextechGold.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                                .clickable { onSyncClock55() }
                                .padding(horizontal = 5.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "0:55",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.HextechGold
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
                                .clip(RoundedCornerShape(9.dp))
                                .background(HextechColors.SurfaceElevated)
                                .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                                .clickable { openOpggLivePage(context, lookupId) }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "전적↗",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.CosmicCyan
                            )
                        }
                    }

                    val alertIcon = when (uiState.settings.alertMode) {
                        AlertMode.SOUND_VIBRATE -> "🔊"
                        AlertMode.VIBRATE_ONLY -> "📳"
                        AlertMode.VISUAL_ONLY -> "🔇"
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
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(micBg)
                            .border(
                                width = if (uiState.isVoiceListening) 1.5.dp else 1.dp,
                                color = micBorder,
                                shape = RoundedCornerShape(9.dp)
                            )
                            .clickable { onToggleVoice() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (uiState.isVoiceListening) "🎙" else "🎤", fontSize = 14.sp)
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(9.dp))
                            .clickable { onCycleAlertMode() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(alertIcon, fontSize = 15.sp)
                    }
                }
            }

            // 2. Upper Tactical Panel: Auto-collapses after 1st clear briefing so Flash cards expand larger
            val pillText = uiState.lastVoiceFeedback ?: when {
                uiState.isAnalyzingVoice -> "🎙 음성 인식 중..."
                uiState.isVoiceSpeechActive -> "🎙 듣는 중..."
                else -> null
            }

            if (isJungleCollapsed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HextechColors.SurfaceCard)
                        .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val jgChamp = uiState.enemyJungler
                    ChampionAvatar(
                        champion = jgChamp,
                        size = 28.dp,
                        borderColor = HextechColors.BorderSubtle,
                        fallbackLabel = "JG"
                    )
                    Text(
                        text = "${jgChamp?.nameKo ?: "정글 미지정"} · 첫 동선 브리핑 완료",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HextechColors.TextSecondary,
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
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xE60B1726))
                                .border(1.dp, pillColor, RoundedCornerShape(14.dp))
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
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                            .clickable { forceExpandJungle = true }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "열기 ▾",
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
                    .clip(RoundedCornerShape(16.dp))
                    .background(panelBgColor)
                    .border(
                        width = if (tracker.alertLevel == GankAlertLevel.DANGER) 2.dp else 1.dp,
                        color = panelBorderColor,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                            size = 34.dp,
                            borderColor = HextechColors.HextechGold,
                            fallbackLabel = "JG"
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = jgChamp?.nameKo ?: "정글 미지정",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val milestones = JungleTrackerEngine.campMilestones(jgChamp)
                            val badge = jgChamp?.let {
                                val p = JungleDatabase.getProfile(it)
                                "${p.archetype.badgeKo} · 윗 ${FlashCalculator.formatMinSec(milestones.topQuadrantSec)} · 5캠 ${FlashCalculator.formatMinSec(milestones.fiveCampSec)} · 6캠 ${FlashCalculator.formatMinSec(milestones.sixCampSec)}"
                            } ?: "윗 ${FlashCalculator.formatMinSec(milestones.topQuadrantSec)} · 5캠 ${FlashCalculator.formatMinSec(milestones.fiveCampSec)} · 6캠 ${FlashCalculator.formatMinSec(milestones.sixCampSec)}"
                            Text(
                                text = badge,
                                fontSize = 10.sp,
                                color = HextechColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (tracker.isFirstClearDone) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(HextechColors.SurfaceElevated)
                                    .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { forceExpandJungle = false }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "접기 ▴",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.TextSecondary
                                )
                            }
                        }
                    }

                    // Bot Gank Alert Status Block
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x55000000))
                            .padding(horizontal = 9.dp, vertical = 7.dp)
                    ) {
                        val statusColor = when (tracker.alertLevel) {
                            GankAlertLevel.DANGER -> HextechColors.DangerCrimson
                            GankAlertLevel.APPROACHING -> HextechColors.WarningAmber
                            GankAlertLevel.SAFE -> HextechColors.SafeEmerald
                        }
                        Text(
                            text = tracker.statusHeadline,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tracker.activeOrNextWindowLabel,
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.TextPrimary,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            val delta = tracker.secondsUntilDanger
                            if (delta != null && delta > 0) {
                                Text(
                                    text = "-${delta}s",
                                    style = TextStyle(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (delta <= 12) HextechColors.WarningAmber else HextechColors.TextSecondary,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }

                    // 3 Tactile Start-Side Pills (Synced with Minimap)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EnemyStartSide.entries.forEach { side ->
                            val selected = uiState.enemyStartSide == side
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) HextechColors.HextechGold.copy(alpha = 0.24f) else Color(0x44000000))
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) HextechColors.HextechGold else HextechColors.BorderSubtle,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectStartSide(side) }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = side.labelKo,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selected) HextechColors.HextechGold else HextechColors.TextSecondary,
                                    maxLines = 1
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
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE60B1726))
                        .border(1.dp, pillColor, RoundedCornerShape(20.dp))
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
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
            .clip(RoundedCornerShape(7.dp))
            .background(HextechColors.SurfaceDark)
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 5.dp),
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
        objectives.isElderPhase && objectives.isDragonOnRespawn -> Color(0xFFA855F7)
        objectives.isDragonOnRespawn -> HextechColors.HextechGold
        dragonWardSoon -> HextechColors.WarningAmber
        else -> HextechColors.BorderSubtle
    }
    val dragonBgColor = when {
        dragonUrgent -> Color(0xFF281219)
        objectives.isElderPhase && objectives.isDragonOnRespawn -> Color(0xFF1E132E)
        objectives.isDragonOnRespawn -> Color(0xFF1F1912)
        else -> HextechColors.SurfaceDark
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
        objectives.isBaronOnRespawn -> Color(0xFF9333EA)
        baronWardSoon -> HextechColors.WarningAmber
        else -> HextechColors.BorderSubtle
    }
    val baronBgColor = when {
        baronUrgent -> Color(0xFF281219)
        objectives.isBaronOnRespawn -> Color(0xFF1B122A)
        else -> HextechColors.SurfaceDark
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Left: Dragon / Elder
        Row(
            modifier = Modifier
                .weight(1.18f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(dragonBgColor)
                .border(1.dp, dragonBorderColor, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (dragonRem != null) {
                Column(verticalArrangement = Arrangement.Center) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (objectives.isElderPhase) "장로" else "용",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (objectives.isElderPhase) Color(0xFFD8B4FE) else HextechColors.HextechGold
                        )
                        Text(
                            text = FlashCalculator.formatMinSec(dragonRem),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = if (dragonUrgent) Color(0xFFFCA5A5) else HextechColors.TextPrimary
                        )
                    }
                    val subText = buildString {
                        dragonReturnSec?.let { append("@${FlashCalculator.formatMinSec(it)} · ") }
                        append("${objectives.allyDragonCount}:${objectives.enemyDragonCount}")
                    }
                    Text(
                        text = subText,
                        fontSize = 9.sp,
                        color = HextechColors.TextSecondary,
                        maxLines = 1
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 30.dp, height = 28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(7.dp))
                            .clickable { onAdjustDragonLate() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-10", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF2B181C))
                            .border(1.dp, Color(0xFF7F1D1D), RoundedCornerShape(7.dp))
                            .clickable { onCancelDragon() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFCA5A5))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = if (objectives.isElderPhase) "장로" else "드래곤",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (objectives.isElderPhase) Color(0xFFD8B4FE) else HextechColors.HextechGold
                    )
                    val readyLabel = when {
                        dragonInitRem != null -> "-${FlashCalculator.formatMinSec(dragonInitRem)}"
                        isGameClockRunning || gameTimeSec >= ObjectiveTracker.DRAGON_FIRST_SPAWN_SEC -> "출현"
                        else -> "5:00"
                    }
                    Text(
                        text = readyLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dragonWardSoon || dragonUrgent) HextechColors.WarningAmber else HextechColors.TextMuted
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF112936))
                            .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                            .combinedClickable(
                                onClick = { onRecordDragon(ObjectiveTeam.ALLY) },
                                onLongClick = { onCycleDragonCount(ObjectiveTeam.ALLY) }
                            )
                            .padding(horizontal = 7.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "아${objectives.allyDragonCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7DD3FC)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF2D161E))
                            .border(1.dp, HextechColors.DangerCrimson.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                            .combinedClickable(
                                onClick = { onRecordDragon(ObjectiveTeam.ENEMY) },
                                onLongClick = { onCycleDragonCount(ObjectiveTeam.ENEMY) }
                            )
                            .padding(horizontal = 7.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "적${objectives.enemyDragonCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFCA5A5)
                        )
                    }
                }
            }
        }

        // Right: Baron Nashor
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(baronBgColor)
                .border(1.dp, baronBorderColor, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (baronRem != null) {
                Column(verticalArrangement = Arrangement.Center) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "바론",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC084FC)
                        )
                        Text(
                            text = FlashCalculator.formatMinSec(baronRem),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = if (baronUrgent) Color(0xFFFCA5A5) else HextechColors.TextPrimary
                        )
                    }
                    Text(
                        text = baronReturnSec?.let { "@${FlashCalculator.formatMinSec(it)}" } ?: "6:00 리스폰",
                        fontSize = 9.sp,
                        color = HextechColors.TextSecondary,
                        maxLines = 1
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 30.dp, height = 28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(HextechColors.SurfaceElevated)
                            .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(7.dp))
                            .clickable { onAdjustBaronLate() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-10", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = HextechColors.TextPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF2B181C))
                            .border(1.dp, Color(0xFF7F1D1D), RoundedCornerShape(7.dp))
                            .clickable { onCancelBaron() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFCA5A5))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = "바론",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFC084FC)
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
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFF26173B))
                        .border(1.dp, Color(0xFF9333EA), RoundedCornerShape(7.dp))
                        .clickable { onRecordBaron() }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "처치",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE9D5FF)
                    )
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
            HextechColors.WarningAmber.copy(alpha = 0.8f)
        isCountingDown || isUltCountingDown -> HextechColors.BorderSubtle
        slot.role == EnemyRole.BOT || slot.role == EnemyRole.SUP -> HextechColors.HextechGold.copy(alpha = 0.35f)
        else -> HextechColors.BorderSubtle
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(HextechColors.SurfaceCard)
            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Left: Role + Champion Avatar (tap to pick/swap)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onTapAvatar() }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(48.dp)
            ) {
                Box(contentAlignment = Alignment.TopStart) {
                    ChampionAvatar(
                        champion = slot.champion,
                        size = 42.dp,
                        borderColor = if (slot.role == EnemyRole.JG) HextechColors.HextechGold else HextechColors.BorderSubtle,
                        fallbackLabel = slot.role.label
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xDD080D14))
                            .border(0.75.dp, HextechColors.BorderSubtle, RoundedCornerShape(5.dp))
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = slot.role.label,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (slot.role == EnemyRole.BOT || slot.role == EnemyRole.SUP) {
                                HextechColors.HextechGold
                            } else {
                                HextechColors.TextPrimary
                            }
                        )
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
        }

        // Center-Left: 1-Tap Flash Timer Box
        Box(
            modifier = Modifier
                .weight(1.04f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(11.dp))
                .background(
                    when {
                        !slot.hasFlashSpell -> HextechColors.SurfaceDark
                        isCountingDown -> Color(0xFF101826)
                        else -> HextechColors.FlashGold.copy(alpha = 0.14f)
                    }
                )
                .border(
                    width = 1.dp,
                    color = when {
                        !slot.hasFlashSpell -> HextechColors.BorderSubtle
                        isCountingDown -> if (remainingSec <= 30) HextechColors.WarningAmber else HextechColors.BorderSubtle
                        else -> HextechColors.FlashGold.copy(alpha = 0.65f)
                    },
                    shape = RoundedCornerShape(11.dp)
                )
                .clickable { onTapFlash() }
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
                // Flash is UP ("ON")
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_spell_flash),
                            contentDescription = "Flash",
                            modifier = Modifier
                                .size(25.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, HextechColors.FlashGold, RoundedCornerShape(6.dp))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ON",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HextechColors.FlashGold
                        )
                    }

                    Text(
                        text = FlashCalculator.formatMinSec(totalCdSec),
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.TextSecondary,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .background(
                            if (remainingSec <= 30) HextechColors.WarningAmber.copy(alpha = 0.20f)
                            else HextechColors.DangerCrimson.copy(alpha = 0.22f)
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = FlashCalculator.formatMinSec(remainingSec),
                            style = TextStyle(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (remainingSec <= 30) HextechColors.WarningAmber else HextechColors.TextPrimary,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        if (returnGameSec != null && (gameTimeSec > 0 || (slot.flashCastGameSec ?: 0) > 0)) {
                            Text(
                                text = "@ ${FlashCalculator.formatClockMinSec(returnGameSec)}",
                                style = TextStyle(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.CosmicCyan,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x88000000))
                                .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(6.dp))
                                .clickable { onTapMinus10() }
                                .padding(horizontal = 5.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "-10",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextPrimary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x88000000))
                                .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(6.dp))
                                .clickable { onTapCancel() }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Center-Right: 1-Tap Ultimate (R) Timer Box (Long press cycles R1/R2/R3/Auto)
        val isFormUlt = slot.champion?.isFormOrShortUlt == true
        Box(
            modifier = Modifier
                .weight(1.0f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(11.dp))
                .background(
                    when {
                        isUltCountingDown -> Color(0xFF131126)
                        isFormUlt -> HextechColors.SurfaceDark
                        else -> HextechColors.UltViolet.copy(alpha = 0.13f)
                    }
                )
                .border(
                    width = 1.dp,
                    color = when {
                        isUltCountingDown -> if (remainingUltSec <= 15) HextechColors.WarningAmber else HextechColors.UltViolet.copy(alpha = 0.55f)
                        isFormUlt -> HextechColors.BorderSubtle
                        else -> HextechColors.UltViolet.copy(alpha = 0.60f)
                    },
                    shape = RoundedCornerShape(11.dp)
                )
                .combinedClickable(
                    onClick = onTapUlt,
                    onLongClick = onLongPressUlt
                )
        ) {
            if (!isUltCountingDown) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UltSpellIcon(ultIconUrl = slot.champion?.ultIconUrl, isFormUlt = isFormUlt)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isFormUlt) "변신" else "ON",
                            fontSize = if (isFormUlt) 12.sp else 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isFormUlt) HextechColors.TextMuted else HextechColors.UltViolet
                        )
                    }

                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
                        Text(
                            text = if (slot.ultRankOverride != null) "R$ultRank*" else "R$ultRank",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (slot.ultRankOverride != null) HextechColors.HextechGold else HextechColors.TextMuted
                        )
                        Text(
                            text = FlashCalculator.formatMinSec(totalUltCdSec),
                            style = TextStyle(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.TextSecondary,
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
                            if (remainingUltSec <= 15) HextechColors.WarningAmber.copy(alpha = 0.22f)
                            else HextechColors.UltVioletDeep.copy(alpha = 0.34f)
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = FlashCalculator.formatMinSec(remainingUltSec),
                            style = TextStyle(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (remainingUltSec <= 15) HextechColors.WarningAmber else HextechColors.UltViolet,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        if (returnUltGameSec != null && (gameTimeSec > 0 || (slot.ultCastGameSec ?: 0) > 0)) {
                            Text(
                                text = "@ ${FlashCalculator.formatClockMinSec(returnUltGameSec)}",
                                style = TextStyle(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HextechColors.CosmicCyan,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x88000000))
                                .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(6.dp))
                                .clickable { onTapUltMinus10() }
                                .padding(horizontal = 5.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "-10",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextPrimary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x88000000))
                                .border(1.dp, HextechColors.BorderSubtle, RoundedCornerShape(6.dp))
                                .clickable { onTapUltCancel() }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Right: Stacked Cosmic Insight (우통 +18) & Lucidity Boots (쿨감신 +10) Toggles
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HasteIconToggle(
                drawableRes = R.drawable.ic_rune_cosmic,
                active = slot.hasCosmicInsight,
                activeRing = HextechColors.CosmicCyan,
                badge = when {
                    slot.cosmicSource == CosmicSource.RIOT_CONFIRMED && slot.hasCosmicInsight -> "✓"
                    slot.cosmicSource == CosmicSource.INSPIRATION_CANDIDATE && !slot.hasCosmicInsight -> "?"
                    else -> null
                },
                badgeColor = if (slot.cosmicSource == CosmicSource.RIOT_CONFIRMED) HextechColors.SafeEmerald else HextechColors.CosmicCyan,
                label = "우통",
                onClick = onToggleCosmic
            )
            HasteIconToggle(
                drawableRes = R.drawable.ic_item_lucidity,
                active = slot.hasLucidityBoots,
                activeRing = HextechColors.LucidityBlue,
                badge = if (slot.hasUltimateHunter) "궁사" else null,
                badgeColor = HextechColors.UltViolet,
                label = "쿨감신",
                onClick = onToggleLucidity
            )
        }
    }
}

@Composable
private fun UltSpellIcon(
    ultIconUrl: String?,
    isFormUlt: Boolean
) {
    val borderColor = if (isFormUlt) HextechColors.BorderSubtle else HextechColors.UltViolet
    Box(
        modifier = Modifier
            .size(25.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(HextechColors.UltVioletDeep.copy(alpha = if (isFormUlt) 0.18f else 0.35f))
            .border(1.dp, borderColor, RoundedCornerShape(6.dp)),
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
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = borderColor
                    )
                },
                loading = {
                    Text(
                        text = "R",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = borderColor
                    )
                }
            )
        } else {
            Text(
                text = "R",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = borderColor
            )
        }
    }
}

@Composable
private fun HasteIconToggle(
    drawableRes: Int,
    active: Boolean,
    activeRing: Color,
    badge: String?,
    badgeColor: Color,
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
    ) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = label,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .alpha(if (active) 1f else 0.30f)
                .border(
                    width = if (active) 1.5.dp else 1.dp,
                    color = if (active) activeRing else HextechColors.BorderSubtle,
                    shape = RoundedCornerShape(8.dp)
                )
        )
        if (badge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(badgeColor)
                    .padding(horizontal = 3.dp, vertical = 0.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badge,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.Black
                )
            }
        }
    }
}
