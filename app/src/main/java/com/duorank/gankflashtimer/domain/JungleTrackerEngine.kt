package com.duorank.gankflashtimer.domain

data class MapPoint(val x: Float, val y: Float)

enum class ClearMilestone {
    TOP_QUADRANT_DONE,
    FIVE_CAMP,
    SIX_CAMP
}

data class CampMilestones(
    val topQuadrantSec: Int,
    val fiveCampSec: Int,
    val sixCampSec: Int
)

data class JungleTrackerState(
    val alertLevel: GankAlertLevel,
    val statusHeadline: String,
    val phaseDetail: String,
    val activeOrNextWindowLabel: String,
    val secondsUntilDanger: Int?,
    val markerPoint: MapPoint,
    val ghostMarkerPoint: MapPoint?,
    val pathPoints: List<MapPoint>,
    val botDangerHighlight: Boolean,
    val isFirstClearDone: Boolean = false
)

object JungleTrackerEngine {
    val BOT_CLASH_POINT = MapPoint(0.84f, 0.84f)
    val BOT_RIVER_ENTRY = MapPoint(0.74f, 0.72f)
    val TOP_LANE_POINT = MapPoint(0.16f, 0.16f)
    val MID_LANE_POINT = MapPoint(0.50f, 0.50f)

    private const val APPROACHING_LEAD_SEC = 12
    private const val DEFAULT_FULL_CLEAR_SEC = 168

    fun campMilestones(champion: Champion?): CampMilestones {
        val fullSec = champion?.let { JungleDatabase.getProfile(it).fullClearFinishSec } ?: DEFAULT_FULL_CLEAR_SEC
        val clearDur = (fullSec - JungleDatabase.CAMP_SPAWN_SEC).coerceAtLeast(30)
        val topQuadrantSec = JungleDatabase.CAMP_SPAWN_SEC + kotlin.math.round(clearDur * 0.50).toInt()
        val fiveCampSec = JungleDatabase.CAMP_SPAWN_SEC + kotlin.math.round(clearDur * 0.83).toInt()
        return CampMilestones(
            topQuadrantSec = topQuadrantSec,
            fiveCampSec = fiveCampSec,
            sixCampSec = fullSec
        )
    }

    fun milestoneVoiceLine(milestone: ClearMilestone, startSide: EnemyStartSide): VoiceLine = when (milestone) {
        ClearMilestone.TOP_QUADRANT_DONE ->
            if (startSide == EnemyStartSide.BOT_SIDE) VoiceLine.BOT_QUADRANT_DONE
            else VoiceLine.TOP_QUADRANT_DONE
        ClearMilestone.FIVE_CAMP -> VoiceLine.FIVE_CAMP
        ClearMilestone.SIX_CAMP ->
            if (startSide == EnemyStartSide.BOT_SIDE) VoiceLine.SIX_CAMP_TOP
            else VoiceLine.SIX_CAMP_BOT
    }

    fun milestoneVoiceText(milestone: ClearMilestone, startSide: EnemyStartSide): String =
        milestoneVoiceLine(milestone, startSide).textKo

    /**
     * Enemy Top-Side jungle buff coordinate (used for minimap tap hit-testing and markers)
     */
    fun enemyTopStartNode(ourTeamSide: TeamSide): MapPoint = when (ourTeamSide) {
        TeamSide.BLUE -> MapPoint(0.53f, 0.27f) // Enemy Red team's Blue Buff (top-side)
        TeamSide.RED -> MapPoint(0.26f, 0.48f)  // Enemy Blue team's Red Buff (top-side)
    }

    /**
     * Enemy Bot-Side jungle buff coordinate
     */
    fun enemyBotStartNode(ourTeamSide: TeamSide): MapPoint = when (ourTeamSide) {
        TeamSide.BLUE -> MapPoint(0.74f, 0.52f) // Enemy Red team's Red Buff (bot-side)
        TeamSide.RED -> MapPoint(0.47f, 0.73f)  // Enemy Blue team's Blue Buff (bot-side)
    }

    private fun enemyFountain(ourTeamSide: TeamSide): MapPoint = when (ourTeamSide) {
        TeamSide.BLUE -> MapPoint(0.92f, 0.08f)
        TeamSide.RED -> MapPoint(0.08f, 0.92f)
    }

    private fun enemyTopToBotCamps(ourTeamSide: TeamSide): List<MapPoint> = when (ourTeamSide) {
        TeamSide.BLUE -> listOf(
            MapPoint(0.53f, 0.27f), // Red's Blue
            MapPoint(0.44f, 0.22f), // Red's Gromp
            MapPoint(0.55f, 0.36f), // Red's Wolves
            MapPoint(0.67f, 0.44f), // Red's Raptors
            MapPoint(0.74f, 0.52f), // Red's Red
            MapPoint(0.84f, 0.58f)  // Red's Krugs -> right above Bot!
        )
        TeamSide.RED -> listOf(
            MapPoint(0.16f, 0.42f), // Blue's Krugs / Red quadrant
            MapPoint(0.26f, 0.48f), // Blue's Red
            MapPoint(0.33f, 0.56f), // Blue's Raptors
            MapPoint(0.45f, 0.64f), // Blue's Wolves
            MapPoint(0.47f, 0.73f), // Blue's Blue
            MapPoint(0.56f, 0.78f)  // Blue's Gromp -> Bot river!
        )
    }

    private fun enemyBotToTopCamps(ourTeamSide: TeamSide): List<MapPoint> =
        enemyTopToBotCamps(ourTeamSide).reversed()

    fun evaluate(
        champion: Champion?,
        ourTeamSide: TeamSide,
        startSide: EnemyStartSide,
        gameTimeSec: Int,
        sightedZone: SightedZone = SightedZone.NONE,
        sightedAgeSec: Int = 999
    ): JungleTrackerState {
        val profile = champion?.let { JungleDatabase.getProfile(it) }
            ?: JungleProfile(
                championId = "Default",
                archetype = JungleArchetype.STANDARD_CLEAR,
                isMainstreamOrKnownJg = false,
                lv2GankWindow = null,
                lv3GankWindow = 128..152,
                fullClearFinishSec = 171,
                firstFullGankWindow = 175..198,
                secondClearBotWindow = 248..282,
                lv6SpikeWindow = 325..375
            )

        // Build Bot-relevant 1st-clear danger windows based on enemy jungle start side
        val botWindows = buildList<Pair<IntRange, String>> {
            profile.lv2GankWindow?.let { add(it to "2렙 기습 바텀갱") }
            if (startSide != EnemyStartSide.TOP_SIDE) {
                profile.lv3GankWindow?.let { add(it to "3캠 초반 바텀갱") }
            }
            if (startSide != EnemyStartSide.BOT_SIDE) {
                add(profile.firstFullGankWindow to "풀캠 바텀·바위게 갱")
            }
        }.sortedBy { it.first.first }

        val firstRouteEndSec = if (startSide == EnemyStartSide.BOT_SIDE) {
            profile.fullClearFinishSec + 10
        } else {
            maxOf(profile.fullClearFinishSec + 10, profile.firstFullGankWindow.last)
        }

        // Check manual 25s sighted override first
        if (sightedZone != SightedZone.NONE && sightedAgeSec in 0..25) {
            return if (sightedZone == SightedZone.TOP_SIGHTED) {
                JungleTrackerState(
                    alertLevel = GankAlertLevel.SAFE,
                    statusHeadline = "탑 시야 포착 · 바텀 안전",
                    phaseDetail = "적 정글 탑 노출 (${25 - sightedAgeSec}초)",
                    activeOrNextWindowLabel = formatNextWindow(botWindows, gameTimeSec),
                    secondsUntilDanger = nextDangerDelta(botWindows, gameTimeSec),
                    markerPoint = TOP_LANE_POINT,
                    ghostMarkerPoint = null,
                    pathPoints = listOf(TOP_LANE_POINT),
                    botDangerHighlight = false
                )
            } else {
                JungleTrackerState(
                    alertLevel = GankAlertLevel.DANGER,
                    statusHeadline = "바텀 시야 포착 · 즉시 후퇴!",
                    phaseDetail = "적 정글 바텀 근처 (${25 - sightedAgeSec}초)",
                    activeOrNextWindowLabel = "실시간 포착됨",
                    secondsUntilDanger = 0,
                    markerPoint = BOT_RIVER_ENTRY,
                    ghostMarkerPoint = null,
                    pathPoints = listOf(BOT_RIVER_ENTRY, BOT_CLASH_POINT),
                    botDangerHighlight = true
                )
            }
        }

        if (gameTimeSec > firstRouteEndSec) {
            return JungleTrackerState(
                alertLevel = GankAlertLevel.SAFE,
                statusHeadline = "첫 동선 브리핑 완료",
                phaseDetail = "정글 타이머 종료 · 시야 기반 플레이",
                activeOrNextWindowLabel = "브리핑 완료",
                secondsUntilDanger = null,
                markerPoint = MID_LANE_POINT,
                ghostMarkerPoint = null,
                pathPoints = emptyList(),
                botDangerHighlight = false,
                isFirstClearDone = true
            )
        }

        // Evaluate active window / approaching / safe
        val activeWindow = botWindows.firstOrNull { gameTimeSec in it.first }
        val approachingWindow = if (activeWindow == null) {
            botWindows.firstOrNull {
                val delta = it.first.first - gameTimeSec
                delta in 1..APPROACHING_LEAD_SEC
            }
        } else null
        val nextWindow = botWindows.firstOrNull { gameTimeSec < it.first.first }

        val alertLevel = when {
            activeWindow != null -> GankAlertLevel.DANGER
            approachingWindow != null -> GankAlertLevel.APPROACHING
            else -> GankAlertLevel.SAFE
        }

        val (marker, ghost, path) = computeMapGeometry(
            profile = profile,
            ourTeamSide = ourTeamSide,
            startSide = startSide,
            gameTimeSec = gameTimeSec,
            alertLevel = alertLevel
        )

        val statusHeadline = when (alertLevel) {
            GankAlertLevel.DANGER -> "바텀 갱 위험! (${activeWindow!!.second})"
            GankAlertLevel.APPROACHING -> "바텀 접근 주의 · ${approachingWindow!!.first.first - gameTimeSec}초 전"
            GankAlertLevel.SAFE -> when {
                gameTimeSec < JungleDatabase.CAMP_SPAWN_SEC -> "0:55 첫 캠프 생성 대기"
                gameTimeSec <= profile.fullClearFinishSec && startSide == EnemyStartSide.BOT_SIDE ->
                    "바텀→탑 역동선 추정 (탑 주의)"
                gameTimeSec <= profile.fullClearFinishSec ->
                    "첫 캠프 클리어 중 (${FlashCalculator.formatMinSec(profile.fullClearFinishSec)} 완료)"
                gameTimeSec > 400 -> "중반 자유 동선 · 와드 시야 체크"
                else -> "클리어·귀환 정비 구간"
            }
        }

        val phaseDetail = when {
            gameTimeSec < JungleDatabase.CAMP_SPAWN_SEC ->
                "${JungleDatabase.CAMP_SPAWN_SEC - gameTimeSec}초 뒤 첫 캠프 젠"
            activeWindow != null ->
                "${FlashCalculator.formatClockMinSec(activeWindow.first.first)} ~ ${FlashCalculator.formatClockMinSec(activeWindow.first.last)}"
            approachingWindow != null ->
                "${approachingWindow.second} 진입 예상"
            nextWindow != null ->
                "다음: ${nextWindow.second}"
            else ->
                "오브젝트·시야 기반 동선"
        }

        val windowLabel = when {
            activeWindow != null ->
                "${FlashCalculator.formatClockMinSec(activeWindow.first.first)}~${FlashCalculator.formatClockMinSec(activeWindow.first.last)}"
            approachingWindow != null ->
                "${FlashCalculator.formatClockMinSec(approachingWindow.first.first)}~${FlashCalculator.formatClockMinSec(approachingWindow.first.last)}"
            nextWindow != null ->
                "${FlashCalculator.formatClockMinSec(nextWindow.first.first)}~${FlashCalculator.formatClockMinSec(nextWindow.first.last)}"
            else -> "자유 동선"
        }

        val delta = when (alertLevel) {
            GankAlertLevel.DANGER -> 0
            GankAlertLevel.APPROACHING -> approachingWindow!!.first.first - gameTimeSec
            GankAlertLevel.SAFE -> nextWindow?.let { it.first.first - gameTimeSec }
        }

        return JungleTrackerState(
            alertLevel = alertLevel,
            statusHeadline = statusHeadline,
            phaseDetail = phaseDetail,
            activeOrNextWindowLabel = windowLabel,
            secondsUntilDanger = delta,
            markerPoint = marker,
            ghostMarkerPoint = ghost,
            pathPoints = path,
            botDangerHighlight = alertLevel != GankAlertLevel.SAFE
        )
    }

    private fun computeMapGeometry(
        profile: JungleProfile,
        ourTeamSide: TeamSide,
        startSide: EnemyStartSide,
        gameTimeSec: Int,
        alertLevel: GankAlertLevel
    ): Triple<MapPoint, MapPoint?, List<MapPoint>> {
        val topToBot = enemyTopToBotCamps(ourTeamSide)
        val botToTop = enemyBotToTopCamps(ourTeamSide)
        val activeCamps = if (startSide == EnemyStartSide.BOT_SIDE) botToTop else topToBot
        val fountain = enemyFountain(ourTeamSide)

        if (gameTimeSec < JungleDatabase.CAMP_SPAWN_SEC) {
            val startCamp = activeCamps.first()
            val t = (gameTimeSec / JungleDatabase.CAMP_SPAWN_SEC.toFloat()).coerceIn(0f, 1f)
            val pos = lerp(fountain, startCamp, t)
            return Triple(pos, null, listOf(fountain, startCamp))
        }

        // First clear interpolation (0:55 .. fullClearFinishSec)
        if (gameTimeSec <= profile.fullClearFinishSec) {
            val clearDuration = (profile.fullClearFinishSec - JungleDatabase.CAMP_SPAWN_SEC).coerceAtLeast(30)
            val progress = ((gameTimeSec - JungleDatabase.CAMP_SPAWN_SEC) / clearDuration.toFloat()).coerceIn(0f, 1f)
            val mainPos = interpolatePolyline(activeCamps, progress)

            // If early gank window is active (e.g. Lee Sin 3-camp or Shaco Lv2), show Bot pressure vector
            val inEarlyThreat = (profile.lv2GankWindow != null && gameTimeSec in profile.lv2GankWindow) ||
                (profile.lv3GankWindow != null && gameTimeSec in profile.lv3GankWindow && startSide != EnemyStartSide.TOP_SIDE)
            if (inEarlyThreat) {
                return Triple(
                    BOT_RIVER_ENTRY,
                    mainPos,
                    listOf(enemyBotStartNode(ourTeamSide), BOT_RIVER_ENTRY, BOT_CLASH_POINT)
                )
            }

            val targetEnd = if (startSide == EnemyStartSide.BOT_SIDE) TOP_LANE_POINT else BOT_RIVER_ENTRY
            return Triple(mainPos, null, activeCamps + listOf(targetEnd))
        }

        // Post full clear (waiting for first-clear briefing window to finish)
        if (alertLevel == GankAlertLevel.DANGER || alertLevel == GankAlertLevel.APPROACHING) {
            val origin = activeCamps.last()
            return Triple(BOT_RIVER_ENTRY, null, listOf(origin, BOT_RIVER_ENTRY, BOT_CLASH_POINT))
        }

        val endAnchor = if (startSide == EnemyStartSide.BOT_SIDE) TOP_LANE_POINT else BOT_RIVER_ENTRY
        return Triple(endAnchor, null, listOf(activeCamps.last(), endAnchor))
    }

    private fun interpolatePolyline(points: List<MapPoint>, t: Float): MapPoint {
        if (points.isEmpty()) return MID_LANE_POINT
        if (points.size == 1) return points.first()
        val scaled = t.coerceIn(0f, 1f) * (points.size - 1)
        val idx = scaled.toInt().coerceAtMost(points.size - 2)
        val localT = scaled - idx
        return lerp(points[idx], points[idx + 1], localT)
    }

    private fun lerp(a: MapPoint, b: MapPoint, t: Float): MapPoint {
        return MapPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    }

    private fun formatNextWindow(windows: List<Pair<IntRange, String>>, gameTimeSec: Int): String {
        val next = windows.firstOrNull { gameTimeSec <= it.first.last } ?: return "자유 동선"
        return "${FlashCalculator.formatClockMinSec(next.first.first)}~${FlashCalculator.formatClockMinSec(next.first.last)}"
    }

    private fun nextDangerDelta(windows: List<Pair<IntRange, String>>, gameTimeSec: Int): Int? {
        val next = windows.firstOrNull { gameTimeSec < it.first.first } ?: return null
        return next.first.first - gameTimeSec
    }
}
