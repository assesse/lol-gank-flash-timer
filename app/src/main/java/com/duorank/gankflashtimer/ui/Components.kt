package com.duorank.gankflashtimer.ui

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.duorank.gankflashtimer.domain.Champion
import com.duorank.gankflashtimer.domain.EnemyRole
import com.duorank.gankflashtimer.domain.EnemyStartSide
import com.duorank.gankflashtimer.domain.GankAlertLevel
import com.duorank.gankflashtimer.domain.JungleTrackerEngine
import com.duorank.gankflashtimer.domain.JungleTrackerState
import com.duorank.gankflashtimer.domain.KoreanSearch
import com.duorank.gankflashtimer.domain.MapPoint
import com.duorank.gankflashtimer.domain.SightedZone
import com.duorank.gankflashtimer.domain.TeamSide
import java.net.URLEncoder

fun openOpggLivePage(context: Context, riotId: String) {
    val clean = riotId.trim()
    if (clean.isEmpty()) return
    val name = clean.substringBefore('#').trim()
    val tag = clean.substringAfter('#', "KR1").trim().ifEmpty { "KR1" }
    val slug = URLEncoder.encode("$name-$tag", "UTF-8").replace("+", "%20")
    val url = "https://www.op.gg/summoners/kr/$slug/ingame"
    runCatching {
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
            .launchUrl(context, Uri.parse(url))
    }
}

@Composable
fun ChampionAvatar(
    champion: Champion?,
    size: Dp,
    borderColor: Color = HextechColors.BorderSubtle,
    fallbackLabel: String = "?"
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(HextechColors.SurfaceElevated)
            .border(1.5.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (champion != null) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(champion.iconUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = champion.nameKo,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Text(
                        text = champion.nameKo.take(2),
                        color = HextechColors.HextechGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                error = {
                    Text(
                        text = champion.nameKo.take(2),
                        color = HextechColors.HextechGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        } else {
            Text(
                text = fallbackLabel,
                color = HextechColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SummonerRiftMinimap(
    ourTeamSide: TeamSide,
    startSide: EnemyStartSide,
    trackerState: JungleTrackerState,
    gameTimeSec: Int,
    modifier: Modifier = Modifier,
    onSelectStartSide: (EnemyStartSide) -> Unit,
    onReportSighted: (SightedZone) -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "minimapPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val topBuff = remember(ourTeamSide) { JungleTrackerEngine.enemyTopStartNode(ourTeamSide) }
    val botBuff = remember(ourTeamSide) { JungleTrackerEngine.enemyBotStartNode(ourTeamSide) }

    Box(
        modifier = modifier
            .clip(AppShapes.Card)
            .background(HextechColors.BgObsidian)
            .border(1.dp, HextechColors.BorderSubtle, AppShapes.Card)
            .pointerInput(ourTeamSide, startSide, gameTimeSec) {
                detectTapGestures { tap ->
                    val nx = tap.x / size.width.toFloat()
                    val ny = tap.y / size.height.toFloat()

                    val distTopBuff = kotlin.math.hypot((nx - topBuff.x).toDouble(), (ny - topBuff.y).toDouble())
                    val distBotBuff = kotlin.math.hypot((nx - botBuff.x).toDouble(), (ny - botBuff.y).toDouble())

                    when {
                        distTopBuff < 0.16 -> {
                            onSelectStartSide(
                                if (startSide == EnemyStartSide.TOP_SIDE) EnemyStartSide.UNKNOWN
                                else EnemyStartSide.TOP_SIDE
                            )
                        }
                        distBotBuff < 0.16 -> {
                            onSelectStartSide(
                                if (startSide == EnemyStartSide.BOT_SIDE) EnemyStartSide.UNKNOWN
                                else EnemyStartSide.BOT_SIDE
                            )
                        }
                        nx < 0.35f && ny < 0.35f && gameTimeSec >= 75 -> {
                            onReportSighted(SightedZone.TOP_SIGHTED)
                        }
                        nx > 0.65f && ny > 0.65f && gameTimeSec >= 75 -> {
                            onReportSighted(SightedZone.BOT_SIGHTED)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun pt(p: MapPoint) = Offset(p.x * w, p.y * h)

            // Jungle quadrant subtle terrain blocks (Tactical OLED)
            drawRoundRect(
                color = Color(0xFF0A0F16),
                topLeft = Offset(w * 0.14f, h * 0.14f),
                size = Size(w * 0.72f, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.06f, h * 0.06f)
            )

            // River diagonal (top-left to bottom-right)
            drawLine(
                color = Color(0xFF0F2430),
                start = Offset(w * 0.18f, h * 0.18f),
                end = Offset(w * 0.82f, h * 0.82f),
                strokeWidth = w * 0.085f,
                cap = StrokeCap.Round
            )

            // Outer Lanes (Top, Bot, Mid)
            val laneColor = Color(0xFF1E293B)
            val laneStroke = w * 0.042f
            // Top lane
            drawLine(laneColor, Offset(w * 0.10f, h * 0.82f), Offset(w * 0.10f, h * 0.10f), laneStroke, StrokeCap.Round)
            drawLine(laneColor, Offset(w * 0.10f, h * 0.10f), Offset(w * 0.82f, h * 0.10f), laneStroke, StrokeCap.Round)
            // Bot lane
            drawLine(laneColor, Offset(w * 0.18f, h * 0.90f), Offset(w * 0.90f, h * 0.90f), laneStroke, StrokeCap.Round)
            drawLine(laneColor, Offset(w * 0.90f, h * 0.90f), Offset(w * 0.90f, h * 0.18f), laneStroke, StrokeCap.Round)
            // Mid lane
            drawLine(laneColor, Offset(w * 0.14f, h * 0.86f), Offset(w * 0.86f, h * 0.14f), laneStroke * 0.9f, StrokeCap.Round)

            // Team bases (Blue bottom-left, Red top-right)
            drawCircle(
                color = if (ourTeamSide == TeamSide.BLUE) HextechColors.TeamBlue else HextechColors.TeamRed.copy(alpha = 0.65f),
                radius = w * 0.06f,
                center = Offset(w * 0.10f, h * 0.90f)
            )
            drawCircle(
                color = if (ourTeamSide == TeamSide.RED) HextechColors.TeamBlue else HextechColors.TeamRed,
                radius = w * 0.06f,
                center = Offset(w * 0.90f, h * 0.10f)
            )

            // Dragon & Baron pits
            drawCircle(color = HextechColors.CosmicCyan.copy(alpha = 0.25f), radius = w * 0.032f, center = Offset(w * 0.34f, h * 0.36f))
            drawCircle(color = HextechColors.UltViolet.copy(alpha = 0.25f), radius = w * 0.032f, center = Offset(w * 0.66f, h * 0.64f))

            // Bot lane highlight ring (Always visible anchor)
            val botCenter = pt(JungleTrackerEngine.BOT_CLASH_POINT)
            if (trackerState.botDangerHighlight) {
                val ringColor = if (trackerState.alertLevel == GankAlertLevel.DANGER) {
                    HextechColors.DangerCrimson
                } else {
                    HextechColors.WarningAmber
                }
                drawCircle(
                    color = ringColor.copy(alpha = 0.22f * pulse),
                    radius = w * 0.17f,
                    center = botCenter
                )
                drawCircle(
                    color = ringColor.copy(alpha = 0.75f * pulse),
                    radius = w * 0.11f,
                    center = botCenter,
                    style = Stroke(width = w * 0.018f)
                )
            } else {
                drawCircle(
                    color = HextechColors.SafeEmerald.copy(alpha = 0.35f),
                    radius = w * 0.085f,
                    center = botCenter,
                    style = Stroke(width = w * 0.012f)
                )
            }

            // Enemy Start Buff Tappable Nodes (Top-side vs Bot-side)
            val topPos = pt(topBuff)
            val botPos = pt(botBuff)
            val topSelected = startSide == EnemyStartSide.TOP_SIDE
            val botSelected = startSide == EnemyStartSide.BOT_SIDE

            drawCircle(
                color = if (topSelected) HextechColors.PrimaryAccent else Color(0xFF223044),
                radius = if (topSelected) w * 0.052f else w * 0.04f,
                center = topPos
            )
            drawCircle(
                color = if (botSelected) HextechColors.PrimaryAccent else Color(0xFF223044),
                radius = if (botSelected) w * 0.052f else w * 0.04f,
                center = botPos
            )

            // Dashed trajectory path
            if (trackerState.pathPoints.size >= 2) {
                val p = Path().apply {
                    val first = pt(trackerState.pathPoints.first())
                    moveTo(first.x, first.y)
                    trackerState.pathPoints.drop(1).forEach {
                        val next = pt(it)
                        lineTo(next.x, next.y)
                    }
                }
                val pathColor = when (trackerState.alertLevel) {
                    GankAlertLevel.DANGER -> HextechColors.DangerCrimson
                    GankAlertLevel.APPROACHING -> HextechColors.WarningAmber
                    GankAlertLevel.SAFE -> HextechColors.CosmicCyan.copy(alpha = 0.7f)
                }
                drawPath(
                    path = p,
                    color = pathColor,
                    style = Stroke(
                        width = w * 0.016f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                )
            }

            // Ghost marker if early gank splits route
            trackerState.ghostMarkerPoint?.let { g ->
                drawCircle(
                    color = HextechColors.TextSecondary.copy(alpha = 0.55f),
                    radius = w * 0.035f,
                    center = pt(g)
                )
            }

            // Active Enemy Jungler Marker
            val markerOffset = pt(trackerState.markerPoint)
            val markerColor = when (trackerState.alertLevel) {
                GankAlertLevel.DANGER -> HextechColors.DangerCrimson
                GankAlertLevel.APPROACHING -> HextechColors.WarningAmber
                GankAlertLevel.SAFE -> HextechColors.HextechGold
            }
            drawCircle(
                color = markerColor.copy(alpha = 0.30f + 0.35f * pulse),
                radius = w * 0.095f,
                center = markerOffset
            )
            drawCircle(
                color = markerColor,
                radius = w * 0.052f,
                center = markerOffset
            )
            drawCircle(
                color = Color.White,
                radius = w * 0.022f,
                center = markerOffset
            )
        }

        // Minimal corner labels for spatial clarity (no explanation clutter)
        Text(
            text = "TOP",
            color = HextechColors.TextMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
        )
        Text(
            text = "BOT",
            color = if (trackerState.botDangerHighlight) HextechColors.DangerCrimson else HextechColors.SafeEmerald,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChampionPickerSheet(
    title: String,
    champions: List<Champion>,
    currentRole: EnemyRole? = null,
    onSwapWithRole: ((EnemyRole) -> Unit)? = null,
    onSelect: (Champion) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, champions) {
        if (query.isBlank()) champions
        else champions.filter { KoreanSearch.matches(it, query) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HextechColors.SurfaceDark,
        contentColor = HextechColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(500.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = HextechColors.HextechGold
            )
            if (currentRole != null && onSwapWithRole != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "맞바꾸기",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = HextechColors.TextSecondary
                    )
                    EnemyRole.entries.forEach { target ->
                        val isSelf = target == currentRole
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(AppShapes.Control)
                                .background(
                                    if (isSelf) HextechColors.PrimaryAccent.copy(alpha = 0.2f)
                                    else HextechColors.SurfaceElevated
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelf) HextechColors.PrimaryAccent else HextechColors.BorderSubtle,
                                    shape = AppShapes.Control
                                )
                                .clickable(enabled = !isSelf) { onSwapWithRole(target) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isSelf) "${target.label}*" else "⇄ ${target.label}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelf) HextechColors.HextechGold else HextechColors.CosmicCyan
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("초성·이름 검색 (예: ㅈㅎ, 자헨, 카이사)", color = HextechColors.TextMuted, fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = AppShapes.Control,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HextechColors.HextechGold,
                    unfocusedBorderColor = HextechColors.BorderSubtle,
                    focusedTextColor = HextechColors.TextPrimary,
                    unfocusedTextColor = HextechColors.TextPrimary
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { champ ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(AppShapes.Card)
                            .clickable { onSelect(champ) }
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                    ) {
                        ChampionAvatar(
                            champion = champ,
                            size = 50.dp,
                            borderColor = HextechColors.BorderSubtle
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = champ.nameKo,
                            fontSize = 11.sp,
                            color = HextechColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
