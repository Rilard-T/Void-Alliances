package com.voidalliances.app.ui

import com.voidalliances.app.render.CrossSystemLeg
import com.voidalliances.app.render.SceneLayout
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.rememberProjectionFrame
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2

/**
 * Все миссии, которые должны быть видны на карте системы: локальные и
 * межсистемные (на вылете из этой системы и на подлёте к ней).
 */


/**
 * Направление на границу системы для каждого межсистемного флота.
 * Ключ — id миссии; значение говорит, вылетает флот из этой системы или входит в неё.
 */
fun GameState.crossSystemLegs(systemId: String?): Map<String, CrossSystemLeg> {
    if (systemId == null) return emptyMap()
    val result = mutableMapOf<String, CrossSystemLeg>()
    fleets.forEach { mission ->
        val (originSysId, targetSysId) = missionSystems(mission)
        if (originSysId == null || targetSysId == null) return@forEach
        if (originSysId == targetSysId) return@forEach
        val from = system(originSysId) ?: return@forEach
        val to = system(targetSysId) ?: return@forEach
        val outgoing = atan2((to.y - from.y).toFloat(), (to.x - from.x).toFloat())
        when (systemId) {
            originSysId -> result[mission.missionId] = CrossSystemLeg(leaving = true, edgeAngleRad = outgoing)
            targetSysId -> result[mission.missionId] = CrossSystemLeg(
                leaving = false,
                edgeAngleRad = outgoing + PI.toFloat()
            )
        }
    }
    return result
}

@Composable
fun PlanetBaseScreen(
    planet: Planet,
    selectedSlotId: Int?,
    onSlotSelected: (Int?) -> Unit,
    onPlanetSelected: () -> Unit,
    now: Long,
    accent: Color,
    modifier: Modifier = Modifier,
    projection: ScreenProjection? = null,
    backdrop: Boolean = true,
    showCallouts: Boolean = true,
    showInfoButton: Boolean = true,
    labelInsets: WindowInsets = WindowInsets(0),
) {
    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight

        if (backdrop && projection == null) {
            Canvas(Modifier.fillMaxSize()) {
                // starfield
                val rng = java.util.Random(7)
                repeat(90) {
                    val x = rng.nextFloat() * size.width
                    val y = rng.nextFloat() * size.height * 0.7f
                    drawCircle(
                        color = Color.White.copy(alpha = 0.3f + rng.nextFloat() * 0.4f),
                        radius = 0.8f + rng.nextFloat() * 0.8f,
                        center = Offset(x, y),
                    )
                }
                // planet limb
                val horizonY = size.height * 0.78f
                val planetR = size.width * 0.75f
                val center = Offset(size.width * 0.5f, horizonY + planetR)
                val brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0E1A2B), Color(0xFF05070C)),
                    center = Offset(center.x, center.y - planetR * 0.6f),
                    radius = planetR,
                )
                drawCircle(brush = brush, radius = planetR, center = center)
                drawCircle(
                    color = accent.copy(alpha = 0.35f),
                    radius = planetR,
                    center = center,
                    style = Stroke(1.dp.toPx()),
                )
            }
        }

        /** Static fallback position if the GL projection is unavailable. */
        fun fallback(index: Int): Pair<Dp, Dp> {
            val (fx, fy) = SceneLayout.slotFractions.getOrElse(index) { 0.5f to 0.5f }
            return (maxW * fx) to (maxH * fy)
        }

        fun position(index: Int): Pair<Dp, Dp> {
            if (projection != null && frame.size >= index * 3 + 3) {
                return with(density) { frame[index * 3].toDp() } to
                    with(density) { frame[index * 3 + 1].toDp() }
            }
            return fallback(index)
        }

        fun isVisible(index: Int): Boolean {
            if (projection == null || frame.size < index * 3 + 3) return true
            return frame[index * 3 + 2] > 0.5f
        }

        if (showCallouts) {
            // slot nodes
            planet.slots.forEachIndexed { index, slot ->
                if (!isVisible(index)) return@forEachIndexed
                val (posX, posY) = position(index)
                val isBuilt = slot.type != null && (slot.level >= 1 || slot.isUpgrading)
                val markerColor = when {
                    slot.damaged -> VisorColors.ProgressAttack
                    slot.isUpgrading -> VisorColors.VesperaAccent
                    slot.isOrbitalSlot -> VisorColors.AegisAccent
                    else -> accent
                }
                Box(
                    Modifier
                        .offset(x = posX - 24.dp, y = posY - 24.dp)
                        .size(48.dp)
                        .pointerInput(slot.slotId) { detectTapGestures { onSlotSelected(slot.slotId) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(20.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val r = size.width / 2f
                        if (selectedSlotId == slot.slotId) {
                            drawCircle(color = markerColor.copy(alpha = 0.22f), radius = r * 1.55f)
                            drawCircle(color = markerColor, radius = r, style = Stroke(1.3.dp.toPx()))
                        }
                        if (slot.isOrbitalSlot) {
                            drawCircle(color = markerColor.copy(alpha = 0.20f), radius = r * 0.9f)
                            drawCircle(color = markerColor, radius = r * 0.9f, style = Stroke(1.2.dp.toPx()))
                            drawCircle(color = Color.White, radius = 2.dp.toPx(), center = c)
                        } else if (isBuilt) {
                            val d = r * 0.68f
                            val diamond = Path().apply {
                                moveTo(c.x, c.y - d)
                                lineTo(c.x + d, c.y)
                                lineTo(c.x, c.y + d)
                                lineTo(c.x - d, c.y)
                                close()
                            }
                            drawPath(diamond, color = markerColor.copy(alpha = 0.24f))
                            drawPath(diamond, color = markerColor, style = Stroke(1.3.dp.toPx()))
                            drawCircle(color = Color.White, radius = 2.dp.toPx(), center = c)
                        } else {
                            drawLine(
                                color = accent.copy(alpha = 0.85f),
                                start = Offset(c.x - r * 0.55f, c.y),
                                end = Offset(c.x + r * 0.55f, c.y),
                                strokeWidth = 1.dp.toPx(),
                            )
                            drawLine(
                                color = accent.copy(alpha = 0.85f),
                                start = Offset(c.x, c.y - r * 0.55f),
                                end = Offset(c.x, c.y + r * 0.55f),
                                strokeWidth = 1.dp.toPx(),
                            )
                            drawCircle(color = accent, radius = 1.5f, center = c)
                        }
                    }
                    if (slot.isOrbitalSlot) {
                        val orbLabel = when {
                            isBuilt && slot.damaged -> "ORB-DEF L${slot.level} !"
                            isBuilt -> "ORB-DEF L${slot.level}"
                            else -> "+ ORB-DEF"
                        }
                        VisorText(
                            orbLabel,
                            style = VisorType.micro,
                            color = markerColor,
                            modifier = Modifier.offset(y = 14.dp),
                        )
                    } else if (isBuilt) {
                        val slotType = slot.type!!
                        VisorText(
                            if (slot.damaged) "${shortName(slotType)} L${slot.level} !" else "${shortName(slotType)} L${slot.level}",
                            style = VisorType.micro,
                            color = markerColor,
                            modifier = Modifier.offset(y = 14.dp),
                        )
                    }
                }
            }
        }

        // Окно планеты открывается кнопкой ИНФО (в адаптивном HUD переносится в нижнюю панель).
        if (showInfoButton) {
            VisorButton(
                label = "ИНФО",
                accent = accent,
                onClick = onPlanetSelected,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .windowInsetsPadding(labelInsets)
                    .padding(start = 20.dp, bottom = 40.dp)
                    .width(64.dp)
                    .height(22.dp),
            )
        }

        if (backdrop) {
            Box(Modifier.align(Alignment.TopStart).windowInsetsPadding(labelInsets).padding(start = 16.dp, top = 48.dp)) {
                VisorText(
                    "BASE // ${planet.name.uppercase(Locale.US)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        }

        // callout for the selected slot only
        if (showCallouts) selectedSlotId?.let { sid ->
            val index = planet.slots.indexOfFirst { it.slotId == sid }
            if (index in planet.slots.indices) {
                val slot = planet.slots[index]
                if (!isVisible(index)) return@let
                val (posX, posY) = position(index)
                val anchorX = minOf(posX + 72.dp, maxW - 168.dp)
                val anchorY = maxOf(posY - 56.dp, 8.dp)

                Canvas(Modifier.fillMaxSize()) {
                    drawLine(
                        color = accent.copy(alpha = 0.7f),
                        start = with(density) { Offset(posX.toPx(), posY.toPx()) },
                        end = with(density) { Offset(anchorX.toPx(), (anchorY + 6.dp).toPx()) },
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                Box(Modifier.offset(x = anchorX, y = anchorY).width(160.dp)) {
                    Column(Modifier.padding(start = 8.dp)) {
                        VisorText(
                            slot.type?.displayName?.uppercase(Locale.US) ?: "EMPTY SITE",
                            style = VisorType.label,
                            color = VisorColors.TextPrimary,
                        )
                        VisorText(
                            if (slot.damaged) "LVL ${slot.level} · ПОВРЕЖДЕНО (50%)" else "LVL ${slot.level}",
                            style = VisorType.micro,
                            color = if (slot.damaged) VisorColors.ProgressAttack else VisorColors.TextDim,
                        )
                        slot.upgradeCompletesAt?.let { complete ->
                            VisorText(
                                "↻ ${formatDuration(complete - now)}",
                                style = VisorType.micro,
                                color = VisorColors.VesperaAccent,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SystemMapLayer(
    state: GameState,
    accent: Color,
    onPlanet: (Planet) -> Unit,
    modifier: Modifier = Modifier,
    systemId: String? = null,
    onAnomaly: (SpaceAnomaly) -> Unit = {},
    projection: ScreenProjection? = null,
    backdrop: Boolean = true,
    showLabels: Boolean = true,
    showHeaderLabel: Boolean = false,
    labelInsets: WindowInsets = WindowInsets(0),
    now: Long = System.currentTimeMillis(),
    selectedAnomalyId: String? = null,
) {
    val ownPlanet = state.planets.firstOrNull { it.ownerId == state.player.id }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val system = activeSystemId?.let { state.system(it) }

    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight

        if (backdrop) {
            Canvas(Modifier.fillMaxSize()) {
                val rng = java.util.Random(13)
                repeat(120) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.25f + rng.nextFloat() * 0.3f),
                        radius = 0.6f + rng.nextFloat() * 0.8f,
                        center = Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height),
                    )
                }
            }
        }

        val planets = state.planets.filter { it.systemId == activeSystemId }
        val planetIds = planets.map { it.id }.toSet()
        val anomalies = state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
        val missions = state.missionsInSystem(activeSystemId)

        if (showLabels) {
            planets.forEachIndexed { index, p ->
                val hasProjection = projection != null && frame.size >= index * 3 + 3
                if (hasProjection && frame[index * 3 + 2] <= 0.5f) return@forEachIndexed
                val posX: Dp
                val posY: Dp
                if (hasProjection) {
                    posX = with(density) { frame[index * 3].toDp() }
                    posY = with(density) { frame[index * 3 + 1].toDp() }
                } else {
                    posX = maxW * (0.2f + (index % 3) * 0.3f)
                    posY = maxH * (0.35f + (index / 3) * 0.3f)
                }
                val isOwn = p.ownerId == state.player.id
                val ringColor = if (isOwn) accent else VisorColors.VesperaAccent
                val currentPlanet by rememberUpdatedState(p)
                val currentOnPlanet by rememberUpdatedState(onPlanet)
                Box(
                    Modifier
                        .offset(x = posX - 36.dp, y = posY - 36.dp)
                        .size(72.dp)
                        .pointerInput(p.id) { detectTapGestures { currentOnPlanet(currentPlanet) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(34.dp)) {
                        drawCircle(color = ringColor.copy(alpha = 0.15f), radius = size.width / 2f)
                        drawCircle(color = ringColor, radius = size.width / 2f, style = Stroke(1.dp.toPx()))
                    }
                    Column(
                        Modifier.align(Alignment.BottomCenter).offset(y = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        VisorText(
                            p.name.uppercase(Locale.US),
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                        VisorText(
                            if (isOwn) "HQ ${p.hqLevel} · OWN" else "HQ ${p.hqLevel}",
                            style = VisorType.micro,
                            color = if (isOwn) accent else VisorColors.TextDim,
                        )
                    }
                }
            }

            anomalies.forEachIndexed { index, a ->
                val projectionIndex = planets.size + index
                val hasProjection = projection != null && frame.size >= projectionIndex * 3 + 3
                if (hasProjection && frame[projectionIndex * 3 + 2] <= 0.5f) return@forEachIndexed
                val posX: Dp
                val posY: Dp
                if (hasProjection) {
                    posX = with(density) { frame[projectionIndex * 3].toDp() }
                    posY = with(density) { frame[projectionIndex * 3 + 1].toDp() }
                } else {
                    posX = maxW * 0.75f
                    posY = maxH * (0.25f + index * 0.15f)
                }
                val selected = selectedAnomalyId == a.id
                val anomalyColor = if (a.isPeaceful) VisorColors.KryosAccent else VisorColors.VesperaAccent
                val currentAnomaly by rememberUpdatedState(a)
                val currentOnAnomaly by rememberUpdatedState(onAnomaly)
                Box(
                    Modifier
                        .offset(x = posX - 32.dp, y = posY - 32.dp)
                        .size(64.dp)
                        .pointerInput(a.id) { detectTapGestures { currentOnAnomaly(currentAnomaly) } },
                    contentAlignment = Alignment.Center,
                ) {
                    // Компактная иконка по типу события вместо длинной подписи.
                    Canvas(Modifier.size(24.dp)) {
                        val path = Path().apply {
                            moveTo(size.width / 2f, 0f)
                            lineTo(size.width, size.height / 2f)
                            lineTo(size.width / 2f, size.height)
                            lineTo(0f, size.height / 2f)
                            close()
                        }
                        drawPath(path, color = anomalyColor, style = Stroke(1.4.dp.toPx()))
                        if (!a.isPeaceful) {
                            drawCircle(color = VisorColors.ProgressAttack, radius = 2.5.dp.toPx(), center = Offset(size.width * 0.75f, size.height * 0.25f))
                        }
                    }
                    // Полное название показываем только для выбранного события.
                    if (selected) {
                        VisorText(
                            a.type.displayName,
                            style = VisorType.micro,
                            color = anomalyColor,
                            modifier = Modifier.offset(y = 18.dp),
                        )
                    }
                }
            }

            missions.forEachIndexed { mIdx, mission ->
                val projIdx = planets.size + anomalies.size + mIdx
                val hasProjection = projection != null && frame.size >= projIdx * 3 + 3
                if (!hasProjection || frame[projIdx * 3 + 2] <= 0.5f) return@forEachIndexed
                val posX = with(density) { frame[projIdx * 3].toDp() }
                val posY = with(density) { frame[projIdx * 3 + 1].toDp() }
                val isReturning = mission.status == MissionStatus.RETURNING
                val isCross = state.isCrossSystem(mission)
                val badgeColor = when {
                    isReturning -> accent
                    mission.targetAnomalyId != null -> VisorColors.VesperaAccent
                    else -> VisorColors.ProgressAttack
                }
                val prefix = when {
                    isCross && isReturning -> "WARP IN"
                    isCross -> "WARP"
                    isReturning -> "HOME"
                    mission.targetAnomalyId != null -> "RAID"
                    else -> missionTag(mission.missionType)
                }
                val remaining = formatDuration((mission.arrivalTime - now).coerceAtLeast(0L))
                Box(
                    Modifier
                        .offset(x = posX - 44.dp, y = posY - 26.dp)
                        .background(VisorColors.Panel.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
                        .border(1.dp, badgeColor.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    VisorText(
                        "$prefix · $remaining",
                        style = VisorType.micro,
                        color = badgeColor,
                    )
                }
            }

            if (showHeaderLabel) {
                Box(Modifier.align(Alignment.TopStart).windowInsetsPadding(labelInsets).padding(start = 16.dp, top = 48.dp)) {
                    VisorText(
                        "SYSTEM // ${system?.name?.uppercase(Locale.US) ?: "—"}",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                }
            }
        }
    }
}

@Composable
fun GalaxyMapLayer(
    state: GameState,
    accent: Color,
    modifier: Modifier = Modifier,
    selectedSystemId: String? = null,
    onSystem: (StarSystem) -> Unit = {},
    showLabels: Boolean = true,
    showHeaderLabel: Boolean = false,
    now: Long = System.currentTimeMillis(),
) {
    // Панорамирование и зум галактики работают по всей рабочей области экрана,
    // включая пространство за пределами сферы графа систем.
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoomScale by remember { mutableStateOf(1f) }

    fun systemScreenPos(s: StarSystem, w: Float, h: Float): Offset {
        val baseX = ((s.x + 30.0) / 60.0).coerceIn(0.16, 0.78) * w
        val baseY = ((s.y + 30.0) / 60.0).coerceIn(0.22, 0.82) * h
        val cx = w * 0.5f
        val cy = h * 0.5f
        return Offset(
            x = cx + (baseX.toFloat() - cx) * zoomScale + panOffset.x,
            y = cy + (baseY.toFloat() - cy) * zoomScale + panOffset.y,
        )
    }

    val interSystemMissions = state.fleets.mapNotNull { mission ->
        val (originSysId, targetSysId) = state.missionSystems(mission)
        if (originSysId == null || targetSysId == null || originSysId == targetSysId) return@mapNotNull null
        val originSys = state.system(originSysId) ?: return@mapNotNull null
        val targetSys = state.system(targetSysId) ?: return@mapNotNull null
        Triple(mission, originSys, targetSys)
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    zoomScale = (zoomScale * zoom).coerceIn(0.65f, 2.4f)
                    val maxPanX = size.width * 0.45f
                    val maxPanY = size.height * 0.45f
                    panOffset = Offset(
                        x = (panOffset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                        y = (panOffset.y + pan.y).coerceIn(-maxPanY, maxPanY),
                    )
                }
            },
    ) {
        val density = LocalDensity.current
        val maxWPx = with(density) { maxWidth.toPx() }
        val maxHPx = with(density) { maxHeight.toPx() }
        Canvas(Modifier.fillMaxSize()) {
            val rng = java.util.Random(21)
            repeat(150) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.15f + rng.nextFloat() * 0.25f),
                    radius = 0.4f + rng.nextFloat() * 0.6f,
                    center = Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height),
                )
            }
            for (i in 1 until state.systems.size) {
                val p1 = systemScreenPos(state.systems[i - 1], size.width, size.height)
                val p2 = systemScreenPos(state.systems[i], size.width, size.height)
                drawLine(
                    color = accent.copy(alpha = 0.22f),
                    start = p1,
                    end = p2,
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // Межсистемные варп-коридоры: чистая сплошная траектория без пунктира.
            interSystemMissions.forEach { (mission, originSys, targetSys) ->
                val isReturning = mission.status == MissionStatus.RETURNING
                val startSys = if (isReturning) targetSys else originSys
                val endSys = if (isReturning) originSys else targetSys
                val a = systemScreenPos(startSys, size.width, size.height)
                val b = systemScreenPos(endSys, size.width, size.height)
                val ctrl = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f - 6.dp.toPx())
                val routePath = Path().apply {
                    moveTo(a.x, a.y)
                    quadraticTo(ctrl.x, ctrl.y, b.x, b.y)
                }
                val color = when {
                    isReturning -> accent
                    mission.missionType.name == "ATTACK" -> VisorColors.ProgressAttack
                    else -> VisorColors.VesperaAccent
                }
                drawPath(routePath, color = color.copy(alpha = 0.72f), style = Stroke(width = 1.6.dp.toPx()))

                val progress = if (mission.arrivalTime > mission.departureTime) {
                    ((now - mission.departureTime).toFloat() / (mission.arrivalTime - mission.departureTime).toFloat()).coerceIn(0f, 1f)
                } else 1f
                val s = 1f - progress
                val mx = s * s * a.x + 2 * s * progress * ctrl.x + progress * progress * b.x
                val my = s * s * a.y + 2 * s * progress * ctrl.y + progress * progress * b.y
                drawCircle(color = color.copy(alpha = 0.32f), radius = 10f, center = Offset(mx, my))
                drawCircle(color = color, radius = 4.5f, center = Offset(mx, my))
            }

            state.systems.forEach { s ->
                val center = systemScreenPos(s, size.width, size.height)
                val isSelected = s.id == selectedSystemId
                drawCircle(
                    color = if (isSelected) accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.15f),
                    radius = if (isSelected) 20f else 15f,
                    center = center,
                )
                drawCircle(
                    color = if (isSelected) accent else accent.copy(alpha = 0.7f),
                    radius = 4f,
                    center = center,
                )
            }
        }
        state.systems.forEach { s ->
            val pos = systemScreenPos(s, maxWPx, maxHPx)
            val posXDp = with(density) { pos.x.toDp() }
            val posYDp = with(density) { pos.y.toDp() }
            val isSelected = s.id == selectedSystemId
            val planetCount = state.planets.count { it.systemId == s.id }
            val anomalyCount = state.anomalies.count { it.systemId == s.id }
            val currentSystem by rememberUpdatedState(s)
            val currentOnSystem by rememberUpdatedState(onSystem)
            Box(
                Modifier
                    .offset(x = posXDp - 56.dp, y = posYDp - 22.dp)
                    .width(112.dp)
                    .pointerInput(s.id) { detectTapGestures { currentOnSystem(currentSystem) } },
                contentAlignment = Alignment.Center,
            ) {
                if (showLabels) {
                    Column(
                        Modifier.padding(top = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        VisorText(
                            s.name.uppercase(Locale.US),
                            style = VisorType.micro,
                            color = if (isSelected) accent else VisorColors.TextPrimary,
                        )
                        VisorText(
                            "$planetCount PL · $anomalyCount ANM",
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                        )
                    }
                }
            }
        }

        // Countdown badges over moving inter-system fleet markers.
        if (showLabels) {
            interSystemMissions.forEach { (mission, originSys, targetSys) ->
                val isReturning = mission.status == MissionStatus.RETURNING
                val startSys = if (isReturning) targetSys else originSys
                val endSys = if (isReturning) originSys else targetSys
                val a = systemScreenPos(startSys, maxWPx, maxHPx)
                val b = systemScreenPos(endSys, maxWPx, maxHPx)
                val ctrl = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f - with(density) { 6.dp.toPx() })
                val progress = if (mission.arrivalTime > mission.departureTime) {
                    ((now - mission.departureTime).toFloat() / (mission.arrivalTime - mission.departureTime).toFloat()).coerceIn(0f, 1f)
                } else 1f
                val s = 1f - progress
                val mxPx = s * s * a.x + 2 * s * progress * ctrl.x + progress * progress * b.x
                val myPx = s * s * a.y + 2 * s * progress * ctrl.y + progress * progress * b.y
                val mx = with(density) { mxPx.toDp() }
                val my = with(density) { myPx.toDp() }
                val badgeColor = when {
                    mission.status == MissionStatus.ARRIVED -> VisorColors.AegisAccent
                    isReturning -> accent
                    mission.missionType.name == "ATTACK" -> VisorColors.ProgressAttack
                    else -> VisorColors.VesperaAccent
                }
                val orbitLeft = mission.orbitRemainingSeconds(now) * 1000L
                val prefix = if (mission.status == MissionStatus.ARRIVED) "ORBIT" else if (isReturning) "RET" else missionTag(mission.missionType)
                val timeLabel = if (mission.status == MissionStatus.ARRIVED) formatDuration(orbitLeft)
                else formatDuration((mission.arrivalTime - now).coerceAtLeast(0L))
                Box(
                    Modifier
                        .offset(x = mx - 40.dp, y = my - 24.dp)
                        .background(VisorColors.Panel.copy(alpha = 0.86f), RoundedCornerShape(2.dp))
                        .border(1.dp, badgeColor.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    VisorText("$prefix · $timeLabel", style = VisorType.micro, color = badgeColor)
                }
            }

            if (showHeaderLabel) {
                Box(Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 48.dp)) {
                    VisorText("GALAXY // ${state.systems.size} SYSTEMS", style = VisorType.micro, color = VisorColors.TextDim)
                }
            }
        }
    }
}

/** Короткий читаемый тег типа миссии для орбитального маркера. */
private fun missionTag(type: MissionType): String = when (type) {
    MissionType.ATTACK -> "ATT"
    MissionType.TRANSPORT -> "TRAN"
    MissionType.DEPLOY -> "DEPL"
    MissionType.COLONIZE -> "COL"
    MissionType.SPY -> "SPY"
}

@Composable
fun StarfieldBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val rng = java.util.Random(42)
            repeat(180) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.15f + rng.nextFloat() * 0.3f),
                    radius = 0.4f + rng.nextFloat() * 0.8f,
                    center = Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height),
                )
            }
        }
    }
}
