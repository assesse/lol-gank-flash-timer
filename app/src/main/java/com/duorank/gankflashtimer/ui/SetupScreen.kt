package com.duorank.gankflashtimer.ui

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.duorank.gankflashtimer.domain.ChampionTierSorter
import com.duorank.gankflashtimer.domain.CosmicSource
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.FlashCalculator
import com.duorank.gankflashtimer.domain.JungleArchetype
import com.duorank.gankflashtimer.domain.JungleDatabase
import com.duorank.gankflashtimer.domain.TeamSide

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
    onRefreshTierList: () -> Unit
) {
    var showRiotIdPrompt by remember { mutableStateOf(false) }
    var promptRiotId by remember(uiState.settings.myRiotId) { mutableStateOf(uiState.settings.myRiotId) }

    val selectedJungler = uiState.enemyJungler
    val hasScannedLineup = uiState.enemies.any { it.champion != null && it.role != EnemyRole.JG }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HextechColors.BgObsidian)
            .safeDrawingPadding()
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

        // 2. Loading Screen Capture & Riot Live Sync Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(AppShapes.Card)
                    .background(HextechColors.SurfaceElevated)
                    .border(1.dp, HextechColors.CosmicCyan.copy(alpha = 0.55f), AppShapes.Card)
                    .clickable(enabled = !uiState.isScanning) { onCaptureLoadingScreen() },
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isScanning) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = HextechColors.CosmicCyan
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = uiState.scanStatusBanner ?: "인식 중...",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.CosmicCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_hex_camera),
                            contentDescription = null,
                            tint = HextechColors.CosmicCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "로딩화면 촬영",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = HextechColors.TextPrimary
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(AppShapes.Card)
                    .background(HextechColors.SurfaceElevated)
                    .border(1.dp, HextechColors.BorderSubtle, AppShapes.Card)
                    .clickable(enabled = !uiState.isScanning) { onPickGalleryPhoto() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_hex_gallery),
                    contentDescription = "이미지 첨부",
                    tint = HextechColors.TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clip(AppShapes.Card)
                    .background(HextechColors.SurfaceElevated)
                    .border(1.dp, HextechColors.HextechGold.copy(alpha = 0.5f), AppShapes.Card)
                    .clickable(enabled = !uiState.isScanning) {
                        if (uiState.settings.myRiotId.isBlank()) {
                            showRiotIdPrompt = true
                        } else {
                            onSyncLiveFromRiot(null)
                        }
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_hex_live),
                        contentDescription = null,
                        tint = HextechColors.HextechGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "실시간",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.HextechGold
                    )
                }
            }
        }

        // Slim 1-line Riot auto-detect status strip
        Spacer(modifier = Modifier.height(6.dp))
        val autoOn = uiState.settings.autoDetectMatch
        val dotColor = when {
            uiState.isAutoWatchActive -> HextechColors.SafeEmerald
            !autoOn -> HextechColors.TextMuted
            uiState.isRiotKeyExpiredError || uiState.settings.riotApiKey.isBlank() || uiState.settings.myRiotId.isBlank() -> HextechColors.WarningAmber
            else -> HextechColors.TextMuted
        }
        val autoStatusText = when {
            uiState.isAutoWatchActive -> "자동 감지 중 · 15초 간격 (${uiState.settings.myRiotId})"
            !autoOn -> "게임 자동 시작·종료 감지 꺼짐"
            uiState.isWaitingRiotActivation -> "Riot 키 반영 후 자동 감지 시작"
            uiState.isRiotKeyExpiredError -> "자동 감지 정지 · Riot 키 만료"
            else -> "자동 감지 대기 · 설정에서 Riot ID·키 입력"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppShapes.Control)
                .background(HextechColors.SurfaceCard)
                .border(1.dp, HextechColors.BorderSubtle, AppShapes.Control)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = autoStatusText,
                    fontSize = 11.sp,
                    color = if (uiState.isAutoWatchActive) HextechColors.TextPrimary else HextechColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(AppShapes.Chip)
                    .background(if (autoOn) HextechColors.SafeBg else HextechColors.SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (autoOn) HextechColors.SafeEmerald else HextechColors.BorderSubtle,
                        shape = AppShapes.Chip
                    )
                    .clickable { onToggleAutoDetectMatch(!autoOn) }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (autoOn) "자동 ON" else "자동 OFF",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (autoOn) HextechColors.SafeEmerald else HextechColors.TextMuted
                )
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
                val tierLabel = when {
                    uiState.isRefreshingTierList -> "LOL.PS 갱신"
                    !uiState.tierSnapshot.isEmpty -> {
                        val patch = uiState.tierSnapshot.patchVersion
                        if (patch.isNotBlank()) "LOL.PS $patch" else "LOL.PS 티어순"
                    }
                    else -> "LOL.PS 재시도"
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
                        .clickable(enabled = !uiState.isRefreshingTierList) { onRefreshTierList() }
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

        // 5. Champion Grid (4 columns sized cleanly for Galaxy S26 Ultra)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(uiState.filteredChampions, key = { it.id }) { champ ->
                val isSelected = selectedJungler?.id == champ.id
                val profile = JungleDatabase.getProfile(champ)
                val tierEntry = ChampionTierSorter.displayEntryFor(
                    championKey = champ.key,
                    jungleOnly = uiState.championFilter == ChampionFilter.JUNGLE_PICKS,
                    searchQuery = uiState.searchQuery,
                    snapshot = uiState.tierSnapshot
                )
                val dotColor = when (profile.archetype) {
                    JungleArchetype.CHEESE_LV2 -> HextechColors.DangerCrimson
                    JungleArchetype.EARLY_3CAMP -> HextechColors.WarningAmber
                    JungleArchetype.HYPER_FARM -> HextechColors.CosmicCyan
                    JungleArchetype.STANDARD_CLEAR -> HextechColors.SafeEmerald
                    JungleArchetype.OFFMETA -> HextechColors.TextMuted
                }

                Box(
                    modifier = Modifier
                        .clip(AppShapes.Card)
                        .background(if (isSelected) HextechColors.HextechGold.copy(alpha = 0.16f) else HextechColors.SurfaceCard)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) HextechColors.HextechGold else HextechColors.BorderSubtle,
                            shape = AppShapes.Card
                        )
                        .clickable { onSelectEnemyJungler(champ) }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Box {
                            ChampionAvatar(
                                champion = champ,
                                size = 52.dp,
                                borderColor = if (isSelected) HextechColors.HextechGold else HextechColors.BorderSubtle
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .border(1.5.dp, HextechColors.SurfaceCard, CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = champ.nameKo,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) HextechColors.HextechGold else HextechColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (tierEntry != null) {
                        val badgeFg = when {
                            tierEntry.isOp -> HextechColors.FlashGold
                            tierEntry.tier == 1 -> HextechColors.CosmicCyan
                            tierEntry.tier == 2 -> HextechColors.SafeEmerald
                            tierEntry.tier == 3 -> HextechColors.TextPrimary
                            else -> HextechColors.TextMuted
                        }
                        val badgeBg = when {
                            tierEntry.isOp -> HextechColors.WarningBg
                            tierEntry.tier == 1 -> HextechColors.CyanSurface
                            tierEntry.tier == 2 -> HextechColors.SafeBg
                            tierEntry.tier == 3 -> HextechColors.SurfaceElevated
                            else -> HextechColors.SurfaceDark
                        }
                        val badgeBorder = when {
                            tierEntry.isOp -> HextechColors.FlashGold
                            tierEntry.tier == 1 -> HextechColors.CosmicCyan
                            tierEntry.tier == 2 -> HextechColors.SafeEmerald
                            tierEntry.tier == 3 -> HextechColors.BorderStrong
                            else -> HextechColors.BorderSubtle
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 4.dp, top = 4.dp)
                                .clip(AppShapes.Chip)
                                .background(badgeBg)
                                .border(1.dp, badgeBorder.copy(alpha = 0.7f), AppShapes.Chip)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tierEntry.badgeLabel,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = badgeFg,
                                maxLines = 1
                            )
                        }
                    }
                }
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
