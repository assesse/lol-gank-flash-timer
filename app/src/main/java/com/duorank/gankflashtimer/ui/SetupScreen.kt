package com.duorank.gankflashtimer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duorank.gankflashtimer.ChampionFilter
import com.duorank.gankflashtimer.MainUiState
import com.duorank.gankflashtimer.R
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.ChampionTierGroup
import com.duorank.gankflashtimer.domain.CosmicSource
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.FlashCalculator
import com.duorank.gankflashtimer.domain.JungleArchetype
import com.duorank.gankflashtimer.domain.JungleDatabase
import com.duorank.gankflashtimer.domain.LolPsPatchOption
import com.duorank.gankflashtimer.domain.LolPsRankedTier
import com.duorank.gankflashtimer.domain.RankedChampionItem
import com.duorank.gankflashtimer.domain.TeamSide
import com.duorank.gankflashtimer.domain.TierGroupKey
import kotlinx.coroutines.delay

@Composable
fun SetupScreen(
    uiState: MainUiState,
    onSelectTeamSide: (TeamSide) -> Unit,
    onSwapScannedTeams: () -> Unit,
    onCaptureLoadingScreen: () -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onSyncLiveFromRiot: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (ChampionFilter) -> Unit,
    onSelectEnemyJungler: (Champion) -> Unit,
    onStartGame: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRiotKeyRenewal: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onToggleAutoDetectMatch: (Boolean) -> Unit,
    onRefreshTierList: () -> Unit,
    onUpdateLolPsConfig: (tierId: Int, versionId: Int) -> Unit
) {
    var showRiotIdPrompt by remember { mutableStateOf(false) }
    var showLolPsConfigDialog by remember { mutableStateOf(false) }
    var showAutoDetectPopup by remember { mutableStateOf(false) }
    var autoDetectPopupNonce by remember { mutableIntStateOf(0) }
    var promptRiotId by remember(uiState.settings.myRiotId) { mutableStateOf(uiState.settings.myRiotId) }
    val expandedOverrides = remember(uiState.championFilter) { mutableStateMapOf<TierGroupKey, Boolean>() }

    LaunchedEffect(autoDetectPopupNonce) {
        if (autoDetectPopupNonce > 0) {
            delay(4000L)
            showAutoDetectPopup = false
        }
    }

    val selectedJungler = uiState.enemyJungler
    val hasScannedLineup = uiState.enemies.any { it.champion != null && it.role != EnemyRole.JG }

    val autoOn = uiState.settings.autoDetectMatch
    val autoStateColor = when {
        uiState.isAutoWatchActive -> HextechColors.SafeEmerald
        !autoOn -> HextechColors.TextMuted
        uiState.isWaitingRiotActivation -> HextechColors.CosmicCyan
        else -> HextechColors.WarningAmber
    }
    val autoStateBg = when {
        uiState.isAutoWatchActive -> HextechColors.SafeBg
        !autoOn -> HextechColors.SurfaceElevated
        uiState.isWaitingRiotActivation -> HextechColors.CyanSurface
        else -> HextechColors.WarningBg
    }
    val autoStatusText = when {
        uiState.isAutoWatchActive -> "자동 감지 ON · 15초 간격 감시 중 (${uiState.settings.myRiotId})"
        !autoOn -> "자동 감지 OFF · 수동 모드"
        uiState.isWaitingRiotActivation -> "자동 감지 ON · Riot 키 반영 대기 중"
        uiState.isRiotKeyExpiredError -> "자동 감지 정지 · Riot API 키 만료"
        else -> "자동 감지 ON · 설정에서 Riot ID·키 입력 필요"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HextechColors.BgObsidian)
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
        // 1. Minimalist Top Header: Title + Our Team Side Toggle + Settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_spell_flash),
                    contentDescription = null,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(AppShapes.Chip)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "갱 · 스펠 타이머",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HextechColors.TextPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Team side selector pill
                Row(
                    modifier = Modifier
                        .clip(AppShapes.Control)
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                        .padding(2.dp)
                ) {
                    TeamSidePill(
                        label = "블루팀",
                        selected = uiState.ourTeamSide == TeamSide.BLUE,
                        activeColor = HextechColors.TeamBlue,
                        onClick = { onSelectTeamSide(TeamSide.BLUE) }
                    )
                    TeamSidePill(
                        label = "레드팀",
                        selected = uiState.ourTeamSide == TeamSide.RED,
                        activeColor = HextechColors.TeamRed,
                        onClick = { onSelectTeamSide(TeamSide.RED) }
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(AppShapes.Control)
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                        .clickable { onOpenSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_settings),
                        contentDescription = "설정",
                        tint = HextechColors.HextechGold,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Optional compact update available banner
        val updateRelease = uiState.availableUpdate
        if (updateRelease != null || uiState.isDownloadingUpdate) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.Control)
                    .background(HextechColors.WarningBg)
                    .border(1.dp, HextechColors.HextechGold.copy(alpha = 0.65f), AppShapes.Control)
                    .clickable { onOpenUpdateDialog() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_update),
                        contentDescription = null,
                        tint = HextechColors.HextechGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (uiState.isDownloadingUpdate) {
                            "업데이트 다운로드 중... ${uiState.updateDownloadProgress}%"
                        } else {
                            "새 버전 ${updateRelease?.tagName.orEmpty()} 업데이트 가능"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.HextechGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(AppShapes.Chip)
                        .background(HextechColors.HextechGold)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (uiState.isDownloadingUpdate) "보기" else "업데이트",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = HextechColors.OnAccent
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // 2. Compact Action Bar: Capture | Gallery | Auto-Detect Radar | Live Sync
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(AppShapes.Control)
                    .background(HextechColors.SurfaceElevated)
                    .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.55f), AppShapes.Control)
                    .clickable(enabled = !uiState.isScanning) { onCaptureLoadingScreen() },
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isScanning) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = HextechColors.CosmicCyan
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = uiState.scanStatusBanner ?: "인식 중...",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.CosmicCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_hex_camera),
                            contentDescription = null,
                            tint = HextechColors.CosmicCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "로딩 촬영",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.TextPrimary
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(AppShapes.Control)
                    .background(HextechColors.SurfaceElevated)
                    .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                    .clickable(enabled = !uiState.isScanning) { onPickGalleryPhoto() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_hex_gallery),
                    contentDescription = "이미지 첨부",
                    tint = HextechColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(AppShapes.Control)
                    .background(autoStateBg)
                    .border(
                        width = 1.dp,
                        color = if (autoOn) autoStateColor.copy(alpha = 0.65f) else HextechColors.BorderSubtle,
                        shape = AppShapes.Control
                    )
                    .clickable {
                        showAutoDetectPopup = true
                        autoDetectPopupNonce++
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_hex_radar),
                    contentDescription = "자동 감지 상태",
                    tint = autoStateColor,
                    modifier = Modifier.size(18.dp)
                )
                if (autoOn) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 5.dp, end = 5.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(autoStateColor)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(AppShapes.Control)
                    .background(HextechColors.SurfaceElevated)
                    .border(1.dp, HextechColors.HextechGold.copy(alpha = 0.5f), AppShapes.Control)
                    .clickable(enabled = !uiState.isScanning) {
                        if (uiState.settings.myRiotId.isBlank()) {
                            showRiotIdPrompt = true
                        } else {
                            onSyncLiveFromRiot(null)
                        }
                    }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_live),
                        contentDescription = null,
                        tint = HextechColors.HextechGold,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "실시간",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.HextechGold
                    )
                }
            }
        }

        // Compact status / error / Riot key activation banner (only shown when active)
        if ((!uiState.isScanning && (uiState.scanStatusBanner != null || uiState.scanErrorBanner != null)) ||
            uiState.isWaitingRiotActivation
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            val isWaiting = uiState.isWaitingRiotActivation && uiState.scanErrorBanner == null
            val isErr = uiState.scanErrorBanner != null
            when {
                isWaiting -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppShapes.Control)
                            .background(HextechColors.WarningBg)
                            .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.45f), AppShapes.Control)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = HextechColors.CosmicCyan
                        )
                        Text(
                            text = uiState.scanStatusBanner
                                ?: "새 Riot 키 서버 반영 대기 중... (보통 1~2분 소요)",
                            fontSize = 12.sp,
                            color = HextechColors.CosmicCyan,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                isErr && uiState.isRiotKeyExpiredError -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppShapes.Control)
                            .background(HextechColors.DangerBg)
                            .border(1.dp, HextechColors.DangerCrimson.copy(alpha = 0.45f), AppShapes.Control)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = uiState.scanErrorBanner.orEmpty(),
                            fontSize = 12.sp,
                            color = HextechColors.DangerCrimson,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(HextechColors.HextechGold.copy(alpha = 0.18f))
                                .border(1.dp, HextechColors.HextechGold.copy(alpha = 0.7f), AppShapes.Chip)
                                .clickable { onOpenRiotKeyRenewal() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_hex_key),
                                    contentDescription = null,
                                    tint = HextechColors.HextechGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Riot 키 갱신",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = HextechColors.HextechGold
                                )
                            }
                        }
                    }
                }
                else -> {
                    Text(
                        text = uiState.scanErrorBanner ?: uiState.scanStatusBanner.orEmpty(),
                        fontSize = 12.sp,
                        color = if (isErr) HextechColors.DangerCrimson else HextechColors.SafeEmerald,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AppShapes.Control)
                            .background(if (isErr) HextechColors.DangerBg else HextechColors.SafeBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // 3. Scanned 5-Enemy Preview Strip (shown once a scan/sync populates enemies)
        if (hasScannedLineup) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.Card)
                    .background(HextechColors.SurfaceCard)
                    .border(1.dp, HextechColors.BorderSubtle, AppShapes.Card)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    uiState.enemies.forEach { slot ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                ChampionAvatar(
                                    champion = slot.champion,
                                    size = 38.dp,
                                    borderColor = if (slot.role == EnemyRole.JG) HextechColors.HextechGold else HextechColors.BorderSubtle,
                                    fallbackLabel = slot.role.label
                                )
                                val badgeText = when {
                                    slot.cosmicSource == CosmicSource.RIOT_CONFIRMED && slot.hasCosmicInsight -> "✓"
                                    slot.hasCosmicInsight -> "우"
                                    slot.cosmicSource == CosmicSource.INSPIRATION_CANDIDATE -> "?"
                                    else -> null
                                }
                                if (badgeText != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .background(HextechColors.CosmicCyan),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = badgeText,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.Black
                                        )
                                    }
                                }
                            }
                            Text(
                                text = slot.role.label,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = HextechColors.TextSecondary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(AppShapes.Control)
                        .background(HextechColors.SurfaceElevated)
                        .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                        .clickable { onSwapScannedTeams() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "반전 ⇄",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.TextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 4. Search & Filter Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = "상대 정글 검색 (자헨, ㅈㅎ, ㄹㅅ, 카서스...)",
                        color = HextechColors.TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = AppShapes.Card,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HextechColors.HextechGold,
                    unfocusedBorderColor = HextechColors.BorderSubtle,
                    focusedTextColor = HextechColors.TextPrimary,
                    unfocusedTextColor = HextechColors.TextPrimary
                )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChipButton(
                label = "정글 픽",
                selected = uiState.championFilter == ChampionFilter.JUNGLE_PICKS && uiState.searchQuery.isBlank(),
                onClick = {
                    onSearchQueryChange("")
                    onFilterChange(ChampionFilter.JUNGLE_PICKS)
                }
            )
            FilterChipButton(
                label = "전체 ${uiState.allChampions.size}",
                selected = uiState.championFilter == ChampionFilter.ALL && uiState.searchQuery.isBlank(),
                onClick = {
                    onSearchQueryChange("")
                    onFilterChange(ChampionFilter.ALL)
                }
            )
            Spacer(modifier = Modifier.weight(1f))
            if (uiState.searchQuery.isNotBlank()) {
                Text(
                    text = "${uiState.filteredChampions.size}명",
                    fontSize = 12.sp,
                    color = HextechColors.TextSecondary
                )
            } else {
                val activeRankedTier = LolPsRankedTier.fromTierId(uiState.settings.lolPsTierId)
                val tierLabel = when {
                    uiState.isRefreshingTierList -> "LOL.PS 갱신"
                    !uiState.tierSnapshot.isEmpty -> {
                        val patch = uiState.tierSnapshot.patchVersion.ifBlank { "최신" }
                        "${activeRankedTier.shortLabelKo} · $patch ▾"
                    }
                    else -> "LOL.PS 설정 · 재시도 ▾"
                }
                val isEmptyNoLoad = uiState.tierSnapshot.isEmpty && !uiState.isRefreshingTierList
                Row(
                    modifier = Modifier
                        .clip(AppShapes.Chip)
                        .background(HextechColors.SurfaceElevated)
                        .border(
                            width = 1.dp,
                            color = when {
                                uiState.isRefreshingTierList -> HextechColors.CosmicCyan.copy(alpha = 0.6f)
                                isEmptyNoLoad -> HextechColors.WarningAmber.copy(alpha = 0.6f)
                                else -> HextechColors.BorderSubtle
                            },
                            shape = AppShapes.Chip
                        )
                        .clickable { showLolPsConfigDialog = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (uiState.isRefreshingTierList) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 1.5.dp,
                            color = HextechColors.CosmicCyan
                        )
                    }
                    Text(
                        text = tierLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            uiState.isRefreshingTierList -> HextechColors.CosmicCyan
                            isEmptyNoLoad -> HextechColors.WarningAmber
                            else -> HextechColors.TextSecondary
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 5. Tier-Grouped Framed Champion Containers (strictly ordered, zero cross-tier mixing)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(uiState.tierGroups, key = { it.key.name }) { group ->
                val isExpanded = if (uiState.searchQuery.isNotBlank() || uiState.tierSnapshot.isEmpty) {
                    true
                } else {
                    expandedOverrides[group.key]
                        ?: if (uiState.championFilter == ChampionFilter.JUNGLE_PICKS) {
                            group.key.defaultExpandedJungle
                        } else {
                            group.key.defaultExpandedAll
                        }
                }
                val titleOverride = if (uiState.tierSnapshot.isEmpty && group.key == TierGroupKey.UNRANKED) {
                    if (uiState.championFilter == ChampionFilter.JUNGLE_PICKS) "추천 정글" else "전체 챔피언"
                } else {
                    group.key.titleKo
                }
                TierGroupCard(
                    group = group,
                    title = titleOverride,
                    isExpanded = isExpanded,
                    selectedJunglerId = selectedJungler?.id,
                    onToggleExpand = {
                        if (uiState.searchQuery.isBlank() && !uiState.tierSnapshot.isEmpty) {
                            expandedOverrides[group.key] = !isExpanded
                        }
                    },
                    onSelectChampion = onSelectEnemyJungler
                )
            }
        }

        // 6. Sticky Start CTA Bar
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppShapes.Card)
                .background(HextechColors.SurfaceElevated)
                .border(1.dp, HextechColors.BorderSubtle, AppShapes.Card)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                ChampionAvatar(
                    champion = selectedJungler,
                    size = 42.dp,
                    borderColor = if (selectedJungler != null) HextechColors.HextechGold else HextechColors.BorderSubtle,
                    fallbackLabel = "JG"
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = selectedJungler?.nameKo ?: "상대 정글 선택",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = selectedJungler?.let {
                        val p = JungleDatabase.getProfile(it)
                        "${p.archetype.badgeKo} · 풀캠 ${FlashCalculator.formatMinSec(p.fullClearFinishSec)}"
                    } ?: "정글 없이 스펠 타이머만 시작 가능"
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = HextechColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = onStartGame,
                shape = AppShapes.Card,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HextechColors.HextechGold,
                    contentColor = HextechColors.OnAccent
                )
            ) {
                Text(
                    text = "게임 시작 ▶",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        }

        // Bottom floating popup showing Riot auto-detect ON/OFF state on radar icon tap
        AnimatedVisibility(
            visible = showAutoDetectPopup,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 78.dp)
        ) {
            val popupBorderColor = when {
                uiState.isAutoWatchActive -> HextechColors.SafeEmerald.copy(alpha = 0.75f)
                !autoOn -> HextechColors.BorderStrong
                uiState.isWaitingRiotActivation -> HextechColors.CosmicCyan.copy(alpha = 0.75f)
                else -> HextechColors.WarningAmber.copy(alpha = 0.75f)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapes.Card)
                    .background(HextechColors.SurfaceElevated)
                    .border(1.dp, popupBorderColor, AppShapes.Card)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(autoStateColor)
                    )
                    Text(
                        text = autoStatusText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HextechColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (autoOn && uiState.isRiotKeyExpiredError) {
                        Box(
                            modifier = Modifier
                                .clip(AppShapes.Chip)
                                .background(HextechColors.HextechGold.copy(alpha = 0.18f))
                                .border(1.dp, HextechColors.HextechGold.copy(alpha = 0.7f), AppShapes.Chip)
                                .clickable {
                                    showAutoDetectPopup = false
                                    onOpenRiotKeyRenewal()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "키 갱신",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HextechColors.HextechGold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(AppShapes.Chip)
                            .background(if (autoOn) HextechColors.DangerBg else HextechColors.SafeBg)
                            .border(
                                width = 1.dp,
                                color = if (autoOn) HextechColors.DangerBorder else HextechColors.SafeEmerald,
                                shape = AppShapes.Chip
                            )
                            .clickable {
                                onToggleAutoDetectMatch(!autoOn)
                                autoDetectPopupNonce++
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (autoOn) "끄기" else "켜기",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (autoOn) HextechColors.DangerTextSoft else HextechColors.SafeEmerald
                        )
                    }
                }
            }
        }
    }

    if (showRiotIdPrompt) {
        AlertDialog(
            onDismissRequest = { showRiotIdPrompt = false },
            containerColor = HextechColors.SurfaceDark,
            title = {
                Text("소환사명#태그", color = HextechColors.HextechGold, fontWeight = FontWeight.Bold)
            },
            text = {
                OutlinedTextField(
                    value = promptRiotId,
                    onValueChange = { promptRiotId = it },
                    placeholder = { Text("예: 닉네임#KR1", color = HextechColors.TextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HextechColors.HextechGold,
                        unfocusedBorderColor = HextechColors.BorderSubtle,
                        focusedTextColor = HextechColors.TextPrimary,
                        unfocusedTextColor = HextechColors.TextPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRiotIdPrompt = false
                        onSyncLiveFromRiot(promptRiotId)
                    }
                ) {
                    Text("불러오기", color = HextechColors.HextechGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRiotIdPrompt = false }) {
                    Text("취소", color = HextechColors.TextSecondary)
                }
            }
        )
    }

    if (showLolPsConfigDialog) {
        LolPsConfigDialog(
            currentTierId = uiState.settings.lolPsTierId,
            currentVersionId = uiState.settings.lolPsVersionId,
            availablePatches = uiState.tierSnapshot.availablePatches,
            onApply = { tierId, versionId ->
                onUpdateLolPsConfig(tierId, versionId)
                showLolPsConfigDialog = false
            },
            onRefreshNow = {
                onRefreshTierList()
                showLolPsConfigDialog = false
            },
            onDismiss = { showLolPsConfigDialog = false }
        )
    }
}

@Composable
private fun TierGroupCard(
    group: ChampionTierGroup,
    title: String,
    isExpanded: Boolean,
    selectedJunglerId: String?,
    onToggleExpand: () -> Unit,
    onSelectChampion: (Champion) -> Unit
) {
    val borderColor = when (group.key) {
        TierGroupKey.OP -> HextechColors.FlashGold.copy(alpha = 0.7f)
        TierGroupKey.TIER_1 -> HextechColors.CosmicCyan.copy(alpha = 0.6f)
        TierGroupKey.TIER_2 -> HextechColors.SafeEmerald.copy(alpha = 0.55f)
        TierGroupKey.TIER_3 -> HextechColors.BorderStrong
        TierGroupKey.TIER_4, TierGroupKey.TIER_5, TierGroupKey.UNRANKED -> HextechColors.BorderSubtle
    }
    val headerBg = when (group.key) {
        TierGroupKey.OP -> HextechColors.WarningBg
        TierGroupKey.TIER_1 -> HextechColors.CyanSurface
        TierGroupKey.TIER_2 -> HextechColors.SafeBg
        TierGroupKey.TIER_3 -> HextechColors.SurfaceElevated
        TierGroupKey.TIER_4, TierGroupKey.TIER_5, TierGroupKey.UNRANKED -> HextechColors.SurfaceDark
    }
    val titleColor = when (group.key) {
        TierGroupKey.OP -> HextechColors.FlashGold
        TierGroupKey.TIER_1 -> HextechColors.CosmicCyan
        TierGroupKey.TIER_2 -> HextechColors.SafeEmerald
        TierGroupKey.TIER_3 -> HextechColors.TextPrimary
        TierGroupKey.TIER_4, TierGroupKey.TIER_5, TierGroupKey.UNRANKED -> HextechColors.TextSecondary
    }
    val chevronRot by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "tierChevron_${group.key.name}"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShapes.Card)
            .background(HextechColors.SurfaceCard)
            .border(1.dp, borderColor, AppShapes.Card)
    ) {
        // Framed tier header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .clickable { onToggleExpand() }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .background(titleColor)
                )
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = titleColor
                )
                Text(
                    text = "${group.items.size}명",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HextechColors.TextMuted
                )
                if (isExpanded && (group.key == TierGroupKey.OP || group.key == TierGroupKey.TIER_1)) {
                    Text(
                        text = "순위순 →",
                        fontSize = 9.sp,
                        color = HextechColors.TextMuted
                    )
                }
            }
            Icon(
                painter = painterResource(R.drawable.ic_hex_chevron),
                contentDescription = null,
                tint = HextechColors.TextMuted,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(chevronRot)
            )
        }

        // Strict left-to-right 5-per-row body (never mixes tiers)
        AnimatedVisibility(visible = isExpanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HextechColors.BorderSubtle)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val rows = group.items.chunked(5)
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            rowItems.forEach { item ->
                                TierChampionSlot(
                                    item = item,
                                    isSelected = item.champion.id == selectedJunglerId,
                                    onClick = { onSelectChampion(item.champion) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(5 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TierChampionSlot(
    item: RankedChampionItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val champ = item.champion
    val profile = JungleDatabase.getProfile(champ)
    val dotColor = when (profile.archetype) {
        JungleArchetype.CHEESE_LV2 -> HextechColors.DangerCrimson
        JungleArchetype.EARLY_3CAMP -> HextechColors.WarningAmber
        JungleArchetype.HYPER_FARM -> HextechColors.CosmicCyan
        JungleArchetype.STANDARD_CLEAR -> HextechColors.SafeEmerald
        JungleArchetype.OFFMETA -> HextechColors.TextMuted
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(AppShapes.Control)
            .background(if (isSelected) HextechColors.HextechGold.copy(alpha = 0.18f) else Color.Transparent)
            .then(
                if (isSelected) {
                    Modifier.border(1.5.dp, HextechColors.HextechGold, AppShapes.Control)
                } else {
                    Modifier
                }
            )
            .clickable { onClick() }
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        Box {
            ChampionAvatar(
                champion = champ,
                size = 46.dp,
                borderColor = if (isSelected) HextechColors.HextechGold else HextechColors.BorderSubtle
            )
            if (item.displayRank != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(AppShapes.Chip)
                        .background(HextechColors.SurfaceDark.copy(alpha = 0.9f))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${item.displayRank}",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (item.displayRank == 1) HextechColors.FlashGold else HextechColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(1.5.dp, HextechColors.SurfaceCard, CircleShape)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = champ.nameKo,
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) HextechColors.HextechGold else HextechColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LolPsConfigDialog(
    currentTierId: Int,
    currentVersionId: Int,
    availablePatches: List<LolPsPatchOption>,
    onApply: (tierId: Int, versionId: Int) -> Unit,
    onRefreshNow: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftTierId by remember(currentTierId) { mutableIntStateOf(currentTierId) }
    var draftVersionId by remember(currentVersionId) { mutableIntStateOf(currentVersionId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HextechColors.SurfaceDark,
        shape = AppShapes.Card,
        title = {
            Text(
                text = "LOL.PS 티어표 기준",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = HextechColors.HextechGold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                val selected = draftTierId == tier.tierId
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
                                        .clickable { draftTierId = tier.tierId }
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
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "패치 버전",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.TextSecondary
                    )
                    val patchChoices = listOf(LolPsPatchOption(0, "최신 자동")) + availablePatches
                    patchChoices.chunked(2).forEach { rowPatches ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowPatches.forEach { patch ->
                                val selected = draftVersionId == patch.versionId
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
                                        .clickable { draftVersionId = patch.versionId }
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
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (draftTierId == currentTierId && draftVersionId == currentVersionId) {
                        onRefreshNow()
                    } else {
                        onApply(draftTierId, draftVersionId)
                    }
                },
                shape = AppShapes.Control,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HextechColors.PrimaryAccent,
                    contentColor = HextechColors.OnAccent
                )
            ) {
                Text("적용 · 갱신", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", color = HextechColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun TeamSidePill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(AppShapes.Control)
            .background(if (selected) activeColor.copy(alpha = 0.28f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) Color.White else HextechColors.TextSecondary
        )
    }
}

@Composable
private fun FilterChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(AppShapes.Chip)
            .background(if (selected) HextechColors.HextechGold.copy(alpha = 0.2f) else HextechColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) HextechColors.HextechGold else HextechColors.BorderSubtle,
                shape = AppShapes.Chip
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) HextechColors.HextechGold else HextechColors.TextSecondary
        )
    }
}
