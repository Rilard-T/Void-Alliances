package com.voidalliances.app.ui

import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.WarpBeaconState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.hypot
import androidx.compose.ui.text.TextMeasurer
import com.voidalliances.app.ui.hud.HudTunerConfig

// [V62e-4c/V69b] Canvas-секции сущностей карты Галактики: маршруты флотов,
// стычки ИИ-альянсов (`7a`), авто-маршруты, звёзды, телеметрия, маяки,
// цитадели и подписи систем. 0 аллокаций: буферы передаются по ссылке.

internal fun DrawScope.drawGalaxySection7MissionRoutes(
    galaxyMissionRoutes: List<GalaxyMissionRoute>,
    state: GameState,
    w: Float,
    h: Float,
    zoom: Float,
    pan: Offset,
    viewRect: Rect,
    bounds: DoubleArray,
    showActivity: Boolean,
    lod: GalaxyZoomLod,
    margin: Float,
    atmosphereCache: GalaxyAtmosphereCache,
    reusableShapePath: Path,
    now: Long,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    screenPad: Float,
    labelPad: Float,
    labelPadY: Float,
    labelCollider: GalaxyLabelCollider,
    textMeasurer: TextMeasurer,
) {
    // --- 7. [V62e-4c] Маршруты и маркеры флотов игрока (вкл. цитадели) ---
    for (i in galaxyMissionRoutes.indices) {
        val route = galaxyMissionRoutes[i]
        val mission = route.mission
        val a = galaxyProjectPoint(route.startGx, route.startGy, viewRect, zoom, pan, bounds)
        val b = galaxyProjectPoint(route.endGx, route.endGy, viewRect, zoom, pan, bounds)
        if (!isGalaxySegmentVisible(a.x, a.y, b.x, b.y, w, h, margin)) continue
        val isArrived = mission.status == MissionStatus.ARRIVED
        val isPeacefulRoute = mission.targetAnomalyId?.let { state.anomaly(it)?.isPeaceful == true } == true ||
            (mission.targetAnomalyId != null && mission.missionType == MissionType.SPY)
        val isCombat = mission.missionType == MissionType.ATTACK && !isPeacefulRoute
        // Циан — транспорт/разведка/переброска; янтарь — рейд; красный — штурм цитадели.
        val color = when {
            route.citadelTarget -> VisorColors.PirateRaid
            isCombat -> VisorColors.Warning
            else -> VisorColors.AccentHighlight
        }
        val routeAlpha = if (showActivity) 1f else 0.55f
        drawLine(
            color = color.copy(alpha = 0.14f * routeAlpha),
            start = a,
            end = b,
            strokeWidth = 3.dp.toPx(),
        )
        reusableShapePath.reset()
        reusableShapePath.moveTo(a.x, a.y)
        reusableShapePath.lineTo(b.x, b.y)
        drawPath(
            path = reusableShapePath,
            color = color.copy(alpha = 0.80f * routeAlpha),
            style = atmosphereCache.missionDashStroke,
        )
        drawCircle(color = color.copy(alpha = 0.70f), radius = 3.dp.toPx(), center = a)

        val dirX = b.x - a.x
        val dirY = b.y - a.y
        val len = hypot(dirX, dirY).coerceAtLeast(1e-3f)
        val ux = dirX / len
        val uy = dirY / len
        val progress = when {
            isArrived -> 1f
            mission.arrivalTime > mission.departureTime ->
                ((now - mission.departureTime).toFloat() /
                    (mission.arrivalTime - mission.departureTime).toFloat()).coerceIn(0f, 1f)
            else -> 1f
        }
        val px = a.x + dirX * progress
        val py = a.y + dirY * progress
        val markerSize = (if (lod == GalaxyZoomLod.MACRO) 6.dp else 8.dp).toPx()

        // Пульсирующий индикатор у цели в фазе ожидания/орбиты.
        if (isArrived) {
            val pulse = ((now % 1400L).toFloat() / 1400f)
            drawCircle(
                color = color.copy(alpha = (0.70f * (1f - pulse)).coerceIn(0f, 1f)),
                radius = (10.dp + 14.dp * pulse).toPx(),
                center = b,
                style = atmosphereCache.missionArrivedRingStroke,
            )
            drawCircle(
                color = color.copy(alpha = 0.32f),
                radius = 7.dp.toPx(),
                center = b,
            )
        }

        // Шеврон, ориентированный по курсу полёта (переиспользуем `reusableShapePath`).
        val nx = -uy
        val ny = ux
        reusableShapePath.reset()
        reusableShapePath.moveTo(px + ux * markerSize, py + uy * markerSize)
        reusableShapePath.lineTo(
            px - ux * markerSize * 0.85f + nx * markerSize * 0.85f,
            py - uy * markerSize * 0.85f + ny * markerSize * 0.85f,
        )
        reusableShapePath.lineTo(px - ux * markerSize * 0.35f, py - uy * markerSize * 0.35f)
        reusableShapePath.lineTo(
            px - ux * markerSize * 0.85f - nx * markerSize * 0.85f,
            py - uy * markerSize * 0.85f - ny * markerSize * 0.85f,
        )
        reusableShapePath.close()
        drawPath(
            reusableShapePath,
            color = Color(0xFF040811).copy(alpha = 0.85f * routeAlpha),
            style = if (lod == GalaxyZoomLod.MACRO) {
                atmosphereCache.missionChevronOutlineFarStroke
            } else {
                atmosphereCache.missionChevronOutlineNearStroke
            },
        )
        drawPath(reusableShapePath, color = color.copy(alpha = routeAlpha))

        if (lod != GalaxyZoomLod.MACRO && isScreenPointVisible(px, py, 64.dp.toPx(), w, h)) {
            val tag = when {
                route.citadelTarget -> "ШТУРМ"
                isPeacefulRoute -> "РАЗВЕДКА"
                mission.missionType == MissionType.ATTACK -> "РЕЙД"
                mission.missionType == MissionType.TRANSPORT -> "ГРУЗ"
                mission.missionType == MissionType.DEPLOY -> "ПЕРЕБРОС"
                mission.missionType == MissionType.COLONIZE -> "КОЛОН."
                else -> "РАЗВЕДКА"
            }
            clipRect(safeLeft, safeTop, safeRight, safeBottom) {
                drawLabel(
                    text = if (isArrived) "$tag · ОРБИТА" else tag,
                    centerX = px,
                    topY = py - 22.dp.toPx(),
                    style = atmosphereCache.missionTagStyle,
                    color = color,
                    attempts = 2,
                    safeLeft = safeLeft, safeTop = safeTop, safeRight = safeRight, safeBottom = safeBottom, screenPad = screenPad, labelPad = labelPad, labelPadY = labelPadY, labelCollider = labelCollider, textMeasurer = textMeasurer
                )
            }
        }
    }
}

internal fun DrawScope.drawGalaxySection7aAiSkirmishes(
    showActivity: Boolean,
    demoMode: Boolean,
    aiSkirmishRoutes: List<GalaxyAiSkirmishRoute>,
    lod: GalaxyZoomLod,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    w: Float,
    h: Float,
    margin: Float,
    reusableShapePath: Path,
    aiSkirmishDashStroke: Stroke,
    now: Long,
    atmosphereCache: GalaxyAtmosphereCache,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    screenPad: Float,
    labelPad: Float,
    labelPadY: Float,
    labelCollider: GalaxyLabelCollider,
    textMeasurer: TextMeasurer,
) {
    // --- 7a. [V69b] Пунктирные маршруты стычек ИИ-альянсов (0 аллокаций, только слой Активность, не в Демо) ---
    if (showActivity && !demoMode && aiSkirmishRoutes.isNotEmpty()) {
        val skirmishMarkerSize = (if (lod == GalaxyZoomLod.MACRO) 4.5.dp else 6.dp).toPx()
        val skirmishLabelOffsetY = 18.dp.toPx()
        val skirmishVisibleMargin = 64.dp.toPx()
        for (i in aiSkirmishRoutes.indices) {
            val route = aiSkirmishRoutes[i]
            if (route.fromIdx !in sysScreenX.indices || route.toIdx !in sysScreenX.indices) continue
            val ax = sysScreenX[route.fromIdx]
            val ay = sysScreenY[route.fromIdx]
            val bx = sysScreenX[route.toIdx]
            val by = sysScreenY[route.toIdx]
            if (!isGalaxySegmentVisible(ax, ay, bx, by, w, h, margin)) continue
            reusableShapePath.reset()
            reusableShapePath.moveTo(ax, ay)
            reusableShapePath.lineTo(bx, by)
            drawPath(
                path = reusableShapePath,
                color = route.color.copy(alpha = 0.78f),
                style = aiSkirmishDashStroke,
            )
            val dirX = bx - ax
            val dirY = by - ay
            val len = hypot(dirX, dirY).coerceAtLeast(1e-3f)
            val ux = dirX / len
            val uy = dirY / len
            val progress = if (route.resolvesAtMs > route.departedAtMs) {
                ((now - route.departedAtMs).toFloat() /
                    (route.resolvesAtMs - route.departedAtMs).toFloat()).coerceIn(0f, 1f)
            } else {
                0.5f
            }
            val px = ax + dirX * progress
            val py = ay + dirY * progress
            val nx = -uy
            val ny = ux
            reusableShapePath.reset()
            reusableShapePath.moveTo(px + ux * skirmishMarkerSize, py + uy * skirmishMarkerSize)
            reusableShapePath.lineTo(
                px - ux * skirmishMarkerSize * 0.85f + nx * skirmishMarkerSize * 0.85f,
                py - uy * skirmishMarkerSize * 0.85f + ny * skirmishMarkerSize * 0.85f,
            )
            reusableShapePath.lineTo(
                px - ux * skirmishMarkerSize * 0.35f,
                py - uy * skirmishMarkerSize * 0.35f,
            )
            reusableShapePath.lineTo(
                px - ux * skirmishMarkerSize * 0.85f - nx * skirmishMarkerSize * 0.85f,
                py - uy * skirmishMarkerSize * 0.85f - ny * skirmishMarkerSize * 0.85f,
            )
            reusableShapePath.close()
            drawPath(
                reusableShapePath,
                color = Color(0xFF040811).copy(alpha = 0.82f),
                style = if (lod == GalaxyZoomLod.MACRO) {
                    atmosphereCache.missionChevronOutlineFarStroke
                } else {
                    atmosphereCache.missionChevronOutlineNearStroke
                },
            )
            drawPath(reusableShapePath, color = route.color.copy(alpha = 0.92f))
            if (lod != GalaxyZoomLod.MACRO && isScreenPointVisible(px, py, skirmishVisibleMargin, w, h)) {
                clipRect(safeLeft, safeTop, safeRight, safeBottom) {
                    drawLabel(
                        text = route.tag,
                        centerX = px,
                        topY = py - skirmishLabelOffsetY,
                        style = atmosphereCache.missionTagStyle,
                        color = route.color,
                        attempts = 2,
                        safeLeft = safeLeft, safeTop = safeTop, safeRight = safeRight, safeBottom = safeBottom, screenPad = screenPad, labelPad = labelPad, labelPadY = labelPadY, labelCollider = labelCollider, textMeasurer = textMeasurer
                    )
                }
            }
        }
    }
}

internal fun DrawScope.drawGalaxySection7bAutoRoutes(
    galaxyAutoRoutes: List<GalaxyAutoRouteEdge>,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    w: Float,
    h: Float,
    margin: Float,
    now: Long,
    lod: GalaxyZoomLod,
    showActivity: Boolean,
    showCosmos: Boolean,
    showLabels: Boolean,
    atmosphereCache: GalaxyAtmosphereCache,
    reusableArcPath: Path,
    reusableShapePath: Path,
    screenPad: Float,
    labelPad: Float,
    labelPadY: Float,
    labelCollider: GalaxyLabelCollider,
    textMeasurer: TextMeasurer,
) {
    // --- 7b. [V66b-1] Двусторонние (`A ↔ B`), односторонние и паузные авто-маршруты (0 аллокаций) ---
    if (galaxyAutoRoutes.isNotEmpty()) {
        clipRect(safeLeft, safeTop, safeRight, safeBottom) {
            drawGalaxyAutoRoutes(
                edges = galaxyAutoRoutes,
                sysScreenX = sysScreenX,
                sysScreenY = sysScreenY,
                w = w,
                h = h,
                margin = margin,
                nowMs = now,
                lod = lod,
                showActivity = showActivity,
                showCosmos = showCosmos,
                showLabels = showLabels,
                cache = atmosphereCache,
                reusableArcPath = reusableArcPath,
                reusableArrowPath = reusableShapePath,
                drawRouteLabel = { text, lx, ly, style, col ->
                    drawLabel(text = text, centerX = lx, topY = ly, style = style, color = col, attempts = 2,
                        safeLeft = safeLeft, safeTop = safeTop, safeRight = safeRight, safeBottom = safeBottom, screenPad = screenPad, labelPad = labelPad, labelPadY = labelPadY, labelCollider = labelCollider, textMeasurer = textMeasurer
                    )
                },
            )
        }
    }
}

internal fun DrawScope.drawGalaxySection8Stars(
    systems: List<StarSystem>,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    starVisuals: Map<String, GalaxyStarVisual>,
    selectedSystemId: String?,
    systemTelemetryById: Map<String, GalaxySystemTelemetry>,
    homeSystemId: String?,
    systemColors: Map<String, Color>,
    lodProfile: GalaxyLodProfile,
    lod: GalaxyZoomLod,
    atmosphereCache: GalaxyAtmosphereCache,
    tuner: HudTunerConfig,
    now: Long,
    showActivity: Boolean,
    zoom: Float,
    w: Float,
    h: Float,
    reusableShapePath: Path,
) {
    // --- 8. Спектральные звёзды `StarClass`, чокпоинты и пиратский фронтир (с viewport culling) ---
    val telemetryAlpha = ((zoom - 0.92f) / 0.23f).coerceIn(0f, 1f)
    val nodeScaleClamped = tuner.galaxyNodeScale.coerceIn(0.6f, 1.8f)
    for (i in systems.indices) {
        val system = systems[i]
        val px = sysScreenX[i]
        val py = sysScreenY[i]
        val visual = starVisuals[system.id] ?: GalaxyStarVisuals.forClass(system.starClass)
        val starCullR = (visual.haloRadiusDp * 2.4f + 16f).dp.toPx() * nodeScaleClamped
        if (!isScreenPointVisible(px, py, starCullR, w, h)) continue
        val p = Offset(px, py)
        val tel = systemTelemetryById[system.id]
        val isSelected = system.id == selectedSystemId
        val hasIncomingRaid = tel?.hasIncomingRaid == true
        val own = tel != null && tel.ownPlanets > 0
        val isHome = system.id == homeSystemId
        val ownerColor = systemColors[system.id] ?: VisorColors.TextDim
        if (lodProfile.lightweightStars) {
            drawMacroStarNode(
                center = p,
                visual = visual,
                ownerColor = ownerColor,
                hasOwnColony = own,
                isHome = isHome,
                selected = isSelected,
                cache = atmosphereCache,
                nowMs = now,
                nodeScale = nodeScaleClamped,
            )
        } else {
            drawSpectralStar(
                center = p,
                visual = visual,
                lod = lod,
                ownerColor = ownerColor,
                hasOwnColony = own,
                selected = isSelected,
                isHome = isHome,
                cache = atmosphereCache,
                nowMs = now,
                nodeScale = tuner.galaxyNodeScale,
                borderAlpha = tuner.galaxyBorderAlpha,
                tiltSeed = (system.id.hashCode() and 0x7fffffff).toFloat(),
                outerBoost = if (tel?.isOuterStar == true) 1f else 0f,
                telemetryAlpha = telemetryAlpha,
            )
        }
        // Маркер стратегического чокпоинта (Древнее варп-реле / Пиратская цитадель) на всех зумах.
        if (system.checkpoint != HyperCheckpoint.NONE) {
            drawGalaxyCheckpointMarker(
                center = p,
                checkpoint = system.checkpoint,
                lod = lod,
                cache = atmosphereCache,
                reusablePath = reusableShapePath,
                nowMs = now,
            )
        } else if (tel?.isPirate == true) {
            // Пираты вне альянсов: предупреждающее пунктирное кольцо вместо альянсовой мембраны.
            drawPirateFrontierMarker(center = p, lod = lod, cache = atmosphereCache)
        }
        if (hasIncomingRaid) {
            drawCircle(
                color = VisorColors.PirateRaid.copy(alpha = if (showActivity) 0.95f else 0.85f),
                radius = visual.haloRadiusDp + 9f,
                center = p,
                style = if (showActivity) atmosphereCache.raidAlertActiveStroke else atmosphereCache.raidAlertStroke,
            )
        }
        // --- 8b. Активность: события в системах ---
        if (showActivity && tel != null && tel.activeAnomalies > 0) {
            drawCircle(
                color = VisorColors.Warning.copy(alpha = 0.75f),
                radius = 13.dp.toPx(),
                center = p,
                style = atmosphereCache.anomalyRingStroke,
            )
        }
    }
}

internal fun DrawScope.drawGalaxySection8cRadialTelemetry(
    systems: List<StarSystem>,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    systemTelemetryById: Map<String, GalaxySystemTelemetry>,
    starVisuals: Map<String, GalaxyStarVisual>,
    accent: Color,
    lodProfile: GalaxyLodProfile,
    lod: GalaxyZoomLod,
    atmosphereCache: GalaxyAtmosphereCache,
    tuner: HudTunerConfig,
    zoom: Float,
    w: Float,
    h: Float,
) {
    val telemetryAlpha = ((zoom - 0.92f) / 0.23f).coerceIn(0f, 1f)
    val nodeScaleClamped = tuner.galaxyNodeScale.coerceIn(0.6f, 1.8f)
    // --- 8c. [V64e / V63c-03] Радиальная мини-телеметрия вокруг звёзд на среднем/ближнем зуме ---
    if (lodProfile.drawRadialTelemetry && telemetryAlpha > 0.04f) {
        val baseStroke = atmosphereCache.telemetryBaseStroke
        val carrierStroke = atmosphereCache.telemetryCarrierStroke
        val minTelR = (22.5.dp.toPx() * nodeScaleClamped).coerceAtLeast(20.dp.toPx())
        val maxTelR = (35.dp.toPx() * nodeScaleClamped).coerceAtLeast(minTelR)
        for (i in systems.indices) {
            val system = systems[i]
            val tel = systemTelemetryById[system.id] ?: continue
            if (tel.totalPlanets == 0 && tel.stationedCombatShips == 0 &&
                tel.activeAnomalies == 0 && !tel.hasIncomingRaid
            ) continue
            val px = sysScreenX[i]
            val py = sysScreenY[i]
            val visual = starVisuals[system.id] ?: GalaxyStarVisuals.forClass(system.starClass)
            val telR = (visual.haloRadiusDp.coerceIn(11f, 16f).dp.toPx() * 1.54f *
                (if (lod == GalaxyZoomLod.TACTICAL) 1.15f else 0.98f) * nodeScaleClamped)
                .coerceIn(minTelR, maxTelR)
            if (!isScreenPointVisible(px, py, telR + 8.dp.toPx(), w, h)) continue
            val arcTopLeft = Offset(px - telR, py - telR)
            val arcSize = Size(telR * 2f, telR * 2f)

            // 1) Верхне-левая дуга: сегменты планет (до 6).
            val segCount = tel.totalPlanets.coerceIn(0, 6)
            if (segCount > 0) {
                val spanDeg = 68f
                val gapDeg = 5.5f
                val segDeg = ((spanDeg - gapDeg * (segCount - 1)) / segCount).coerceAtLeast(4f)
                for (seg in 0 until segCount) {
                    val segColor = when {
                        seg < tel.ownPlanets -> accent.copy(alpha = 0.88f * telemetryAlpha)
                        seg < tel.ownPlanets + tel.rivalPlanets ->
                            VisorColors.RivalAccent.copy(alpha = 0.78f * telemetryAlpha)
                        else -> VisorColors.TextSecondary.copy(alpha = 0.42f * telemetryAlpha)
                    }
                    drawArc(
                        color = segColor,
                        startAngle = 196f + seg * (segDeg + gapDeg),
                        sweepAngle = segDeg,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = baseStroke,
                    )
                }
            }

            // 2) Верхне-правая дуга: дислоцированный флот / авианосец игрока.
            if (tel.stationedCombatShips > 0) {
                val fleetSweep = (22f + (tel.stationedCombatShips.coerceAtMost(8) * 5f)).coerceAtMost(62f)
                drawArc(
                    color = VisorColors.AccentHighlight.copy(alpha = 0.86f * telemetryAlpha),
                    startAngle = 282f,
                    sweepAngle = fleetSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = if (tel.hasCarrier) carrierStroke else baseStroke,
                )
            }

            // 3) Нижне-левая дуга: угроза налёта или сегменты аномалий.
            if (tel.hasIncomingRaid) {
                drawArc(
                    color = VisorColors.PirateRaid.copy(alpha = 0.92f * telemetryAlpha),
                    startAngle = 118f,
                    sweepAngle = 46f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = carrierStroke,
                )
            } else if (tel.activeAnomalies > 0) {
                val anomSegs = tel.activeAnomalies.coerceAtMost(3)
                val segDeg = 11f
                val gapDeg = 5.5f
                for (seg in 0 until anomSegs) {
                    drawArc(
                        color = VisorColors.Warning.copy(alpha = 0.72f * telemetryAlpha),
                        startAngle = 118f + seg * (segDeg + gapDeg),
                        sweepAngle = segDeg,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = baseStroke,
                    )
                }
            }
        }
    }
}

internal fun DrawScope.drawGalaxySection9WarpBeacons(
    systems: List<StarSystem>,
    warpBeacons: Map<String, WarpBeaconState>,
    lod: GalaxyZoomLod,
    showActivity: Boolean,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    w: Float,
    h: Float,
    reusableShapePath: Path,
) {
    // --- 9. Варп-маяки (средний и ближний зум, с viewport culling) ---
    if (lod != GalaxyZoomLod.MACRO && showActivity && warpBeacons.isNotEmpty()) {
        val beaconCull = 24.dp.toPx()
        for (i in systems.indices) {
            val system = systems[i]
            val beacon = warpBeacons[system.id] ?: continue
            if (!beacon.isOperational(WarpBeaconState.DEFAULT_INTEGRITY_FLOOR)) continue
            val cxSys = sysScreenX[i]
            val cySys = sysScreenY[i]
            if (!isScreenPointVisible(cxSys, cySys, beaconCull, w, h)) continue
            val bx = cxSys + 13f
            val by = cySys - 13f
            reusableShapePath.reset()
            reusableShapePath.moveTo(bx, by - 4f)
            reusableShapePath.lineTo(bx + 4f, by)
            reusableShapePath.lineTo(bx, by + 4f)
            reusableShapePath.lineTo(bx - 4f, by)
            reusableShapePath.close()
            drawPath(reusableShapePath, color = VisorColors.AccentHighlight.copy(alpha = 0.9f))
        }
    }
}

internal fun DrawScope.drawGalaxySection10PirateCitadels(
    pirateCitadels: List<PirateCitadel>,
    now: Long,
    w: Float,
    h: Float,
    zoom: Float,
    pan: Offset,
    viewRect: Rect,
    bounds: DoubleArray,
    lod: GalaxyZoomLod,
    atmosphereCache: GalaxyAtmosphereCache,
    reusableShapePath: Path,
    showLabels: Boolean,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    screenPad: Float,
    labelPad: Float,
    labelPadY: Float,
    labelCollider: GalaxyLabelCollider,
    textMeasurer: TextMeasurer,
) {
    // --- 10. Пиратские цитадели: крупные цели на любом зуме (0 аллокаций filter) ---
    val citadelPulse = ((now % 1800L).toFloat() / 1800f)
    val citadelCull = 44.dp.toPx()
    for (i in pirateCitadels.indices) {
        val citadel = pirateCitadels[i]
        if (!citadel.discoveredByPlayer || !citadel.isActiveAt(now)) continue
        val p = galaxyProjectPoint(citadel.gx, citadel.gy, viewRect, zoom, pan, bounds)
        if (!isScreenPointVisible(p.x, p.y, citadelCull, w, h)) continue
        val r = if (lod == GalaxyZoomLod.MACRO) 9f else 13f
        drawCircle(
            color = VisorColors.PirateRaid.copy(alpha = (0.55f * (1f - citadelPulse)).coerceIn(0f, 1f)),
            radius = r + 10.dp.toPx() * citadelPulse,
            center = p,
            style = atmosphereCache.citadelPulseStroke,
        )
        drawCircle(color = VisorColors.PirateRaid.copy(alpha = 0.22f), radius = r, center = p)
        drawCircle(
            color = VisorColors.PirateRaid.copy(alpha = 0.90f),
            radius = r,
            center = p,
            style = atmosphereCache.citadelRingStroke,
        )
        reusableShapePath.reset()
        reusableShapePath.moveTo(p.x, p.y - 5f)
        reusableShapePath.lineTo(p.x + 5f, p.y)
        reusableShapePath.lineTo(p.x, p.y + 5f)
        reusableShapePath.lineTo(p.x - 5f, p.y)
        reusableShapePath.close()
        drawPath(reusableShapePath, color = VisorColors.PirateRaid)
        if (showLabels) {
            val remaining = formatDuration((citadel.expiresAtMs - now).coerceAtLeast(0L))
            val label = if (lod == GalaxyZoomLod.MACRO) "ЦИТ · $remaining" else "ЦИТАДЕЛЬ · $remaining"
            clipRect(safeLeft, safeTop, safeRight, safeBottom) {
                drawLabel(
                    text = label,
                    centerX = p.x,
                    topY = p.y + r + 2.dp.toPx(),
                    style = if (lod == GalaxyZoomLod.TACTICAL) atmosphereCache.citadelStyleNear else atmosphereCache.citadelStyleFar,
                    color = VisorColors.PirateRaid,
                    attempts = 2,
                    safeLeft = safeLeft, safeTop = safeTop, safeRight = safeRight, safeBottom = safeBottom, screenPad = screenPad, labelPad = labelPad, labelPadY = labelPadY, labelCollider = labelCollider, textMeasurer = textMeasurer
                )
            }
        }
    }
}

internal fun DrawScope.drawGalaxySection11SystemLabels(
    systems: List<StarSystem>,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    w: Float,
    h: Float,
    starVisuals: Map<String, GalaxyStarVisual>,
    systemTelemetryById: Map<String, GalaxySystemTelemetry>,
    homeSystemId: String?,
    selectedSystemId: String?,
    systemColors: Map<String, Color>,
    bookmarks: List<String>,
    labelOrderIndices: IntArray,
    lodProfile: GalaxyLodProfile,
    lod: GalaxyZoomLod,
    atmosphereCache: GalaxyAtmosphereCache,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    screenPad: Float,
    labelPad: Float,
    labelPadY: Float,
    labelCollider: GalaxyLabelCollider,
    textMeasurer: TextMeasurer,
    reusableShapePath: Path,
) {
    val nameStyle = when (lod) {
        GalaxyZoomLod.MACRO -> atmosphereCache.nameStyleFar
        GalaxyZoomLod.SECTOR -> atmosphereCache.nameStyleMid
        GalaxyZoomLod.TACTICAL -> atmosphereCache.nameStyleNear
    }
    val subStyle = when (lod) {
        GalaxyZoomLod.MACRO -> atmosphereCache.subStyleFar
        GalaxyZoomLod.SECTOR -> atmosphereCache.subStyleMid
        GalaxyZoomLod.TACTICAL -> atmosphereCache.subStyleNear
    }
    var labelsPlaced = 0
    val labelBudget = lodProfile.maxSystemLabels
    val labelMarginX = 64.dp.toPx()
    val labelMarginY = 44.dp.toPx()
    clipRect(safeLeft, safeTop, safeRight, safeBottom) {
        for (ordIdx in labelOrderIndices.indices) {
            val sysIdx = labelOrderIndices[ordIdx]
            if (sysIdx < 0) continue
            val px = sysScreenX[sysIdx]
            val py = sysScreenY[sysIdx]
            if (px < -labelMarginX || px > w + labelMarginX ||
                py < -labelMarginY || py > h + labelMarginY
            ) continue
            val system = systems[sysIdx]
            val tel = systemTelemetryById[system.id]
            val visual = starVisuals[system.id] ?: GalaxyStarVisuals.forClass(system.starClass)
            val own = tel != null && tel.ownPlanets > 0
            val isHome = system.id == homeSystemId
            val isSelected = system.id == selectedSystemId
            val isCheckpoint = system.checkpoint != HyperCheckpoint.NONE
            val bookmarked = system.id in bookmarks
            val ownerColor = systemColors[system.id] ?: VisorColors.TextDim
            val isKeyNode = isSelected || isHome || isCheckpoint || bookmarked

            if (bookmarked) {
                val bpx = px - 10f
                val bpy = py - 14f
                reusableShapePath.reset()
                reusableShapePath.moveTo(bpx, bpy - 4f)
                reusableShapePath.lineTo(bpx + 4f, bpy)
                reusableShapePath.lineTo(bpx, bpy + 4f)
                reusableShapePath.lineTo(bpx - 4f, bpy)
                reusableShapePath.close()
                drawPath(reusableShapePath, color = VisorColors.Warning)
            }

            if (lodProfile.showOnlyKeyLabels && !isKeyNode) continue
            if (labelsPlaced >= labelBudget && !isKeyNode) break

            val starHaloPx = (visual.haloRadiusDp.coerceIn(10f, 16f) *
                (if (lod == GalaxyZoomLod.TACTICAL) 1.18f else 0.92f)).dp.toPx()
            val labelTop = py + starHaloPx + 4.dp.toPx()
            val altAboveY = py - starHaloPx - 4.dp.toPx()
            val nameBottom = drawLabel(
                text = tel?.upperName ?: system.name.uppercase(Locale.US),
                centerX = px,
                topY = labelTop,
                style = nameStyle,
                color = when {
                    isSelected -> ownerColor
                    tel?.hasIncomingRaid == true -> VisorColors.PirateRaid
                    isCheckpoint && system.checkpoint == HyperCheckpoint.WARP_RELAY -> VisorColors.AccentHighlight
                    isCheckpoint && system.checkpoint == HyperCheckpoint.PIRATE_CITADEL -> VisorColors.PirateRaid
                    else -> VisorColors.TextPrimary
                },
                attempts = if (isKeyNode) lodProfile.maxLabelAttempts else 1,
                altTopY = altAboveY,
                safeLeft = safeLeft, safeTop = safeTop, safeRight = safeRight, safeBottom = safeBottom, screenPad = screenPad, labelPad = labelPad, labelPadY = labelPadY, labelCollider = labelCollider, textMeasurer = textMeasurer
            )
            if (!nameBottom.isFinite()) continue
            labelsPlaced++
            if (lodProfile.showSubLabels && tel != null) {
                val subText = if (lod == GalaxyZoomLod.TACTICAL) tel.subLabelNear else tel.subLabelMid
                if (subText.isNotEmpty()) {
                    drawLabel(
                        text = subText,
                        centerX = px,
                        topY = nameBottom + 1.dp.toPx(),
                        style = subStyle,
                        color = if (own) ownerColor else VisorColors.TextSecondary,
                        pill = false,
                        safeLeft = safeLeft, safeTop = safeTop, safeRight = safeRight, safeBottom = safeBottom, screenPad = screenPad, labelPad = labelPad, labelPadY = labelPadY, labelCollider = labelCollider, textMeasurer = textMeasurer
                    )
                }
            }
        }
    }

}

internal fun DrawScope.drawGalaxySection12BackdropLabels(
    backdropLabels: ArrayList<GalaxyBackdropLabel>,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    screenPad: Float,
    labelPad: Float,
    labelCollider: GalaxyLabelCollider,
    textMeasurer: TextMeasurer,
    zoom: Float = 1f,
    starScreenX: FloatArray? = null,
    starScreenY: FloatArray? = null,
    starHaloPx: FloatArray? = null,
) {
    clipRect(safeLeft, safeTop, safeRight, safeBottom) {
            // --- 12. Подписи фона: секторы и зоны альянсов — только на свободном месте ---
            for (i in 0 until backdropLabels.size) {
                drawBackdropLabel(backdropLabels[i],
                    safeLeft = safeLeft, safeTop = safeTop, safeRight = safeRight, safeBottom = safeBottom, screenPad = screenPad, labelPad = labelPad, labelCollider = labelCollider, textMeasurer = textMeasurer,
                    zoom = zoom, starScreenX = starScreenX, starScreenY = starScreenY, starHaloPx = starHaloPx,
                )
            }
    }

}