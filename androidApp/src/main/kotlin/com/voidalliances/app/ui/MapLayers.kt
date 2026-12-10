package com.voidalliances.app.ui

import com.voidalliances.app.render.CrossSystemLeg
import com.voidalliances.app.render.SceneLayout
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.rememberProjectionFrame
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.raid.RaidIntel
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * Все миссии, которые должны быть видны на карте системы: локальные и
 * межсистемные (на вылете из этой системы и на подлёте к ней).
 */


fun GameState.stationedFleetPlanetsInSystem(systemId: String?): List<Planet> {
    if (systemId == null) return emptyList()
    return planets.filter {
        it.systemId == systemId &&
            it.ownerId == player.id &&
            it.stationedFleet.any { (ship, count) -> count > 0 && ship.hull != ShipClass.CARGO }
    }
}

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
        val baseSeed = if (worldSeed != 0L) worldSeed else 20251206L
        val legSeed = baseSeed xor from.id.hashCode().toLong() xor (to.id.hashCode().toLong() shl 16)
        val outgoing = OrbitalMotion.warpExitAngleRad(
            currentGx = from.x,
            currentGy = from.y,
            targetGx = to.x,
            targetGy = to.y,
            seed = legSeed,
        ).toFloat()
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
    drawerOpen: Boolean = false,
    labelInsets: WindowInsets = WindowInsets(0),
) {
    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection)
    val currentOnSlotSelected by rememberUpdatedState(onSlotSelected)
    // [V20-07] Маркеры слотов проявляются коротким `fadeIn` на хвосте подлёта
    // камеры и гаснут при возврате в систему, а не появляются рывком.
    val calloutAlpha by animateFloatAsState(
        targetValue = if (showCallouts) 1f else 0f,
        animationSpec = tween(durationMillis = if (showCallouts) 280 else 160),
        label = "baseSlotMarkerAlpha",
    )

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

        fun positionPx(index: Int): Pair<Float, Float> {
            if (projection != null && frame.size >= index * 3 + 3) {
                return frame[index * 3] to frame[index * 3 + 1]
            }
            val (dx, dy) = fallback(index)
            return with(density) { dx.toPx() to dy.toPx() }
        }

        fun position(index: Int): Pair<Dp, Dp> {
            val (px, py) = positionPx(index)
            return with(density) { px.toDp() } to with(density) { py.toDp() }
        }

        fun isVisible(index: Int): Boolean {
            if (projection == null) return true
            if (frame.size < index * 3 + 3) return false
            return frame[index * 3 + 2] > 0.5f
        }

        if (calloutAlpha > 0.01f) {
            val halfSlotBoxPx = remember(density) { with(density) { 48.dp.roundToPx() } }
            val reticleCenterYPx = remember(density) { with(density) { 16.dp.roundToPx() } }
            // slot nodes
            planet.slots.forEachIndexed { index, slot ->
                if (!isVisible(index)) return@forEachIndexed
                key(planet.id, slot.slotId) {
                    val (posXPx, posYPx) = positionPx(index)
                    val isBuilt = slot.type != null && (slot.level >= 1 || slot.isUpgrading)
                    val markerColor = slotCategoryColor(slot, accent)
                    Column(
                        Modifier
                            // [V20-08] Субпиксельное позиционирование: `graphicsLayer`
                            // вместо целочисленного `IntOffset`. Округление до целых
                            // пикселей на каждом кадре давало микрорывок маркеров
                            // при вращении сферы.
                            .graphicsLayer {
                                alpha = calloutAlpha
                                translationX = posXPx - halfSlotBoxPx
                                translationY = posYPx - reticleCenterYPx
                            }
                            .width(96.dp)
                            .pointerInput(planet.id, slot.slotId) {
                                detectTapGestures { currentOnSlotSelected(slot.slotId) }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.padding(top = 6.dp).size(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (slot.isOrbitalSlot) {
                                // ПВО на виде базы — щит, а не круглый прицел.
                                VisorIcon(
                                    imageVector = VisorIcons.ShieldDefense,
                                    tint = markerColor,
                                    size = if (selectedSlotId == slot.slotId) 20.dp else 17.dp,
                                )
                            } else {
                                Canvas(Modifier.fillMaxSize()) {
                                    val c = Offset(size.width / 2f, size.height / 2f)
                                    val r = size.width / 2f
                                    if (selectedSlotId == slot.slotId) {
                                        drawCircle(color = markerColor.copy(alpha = 0.22f), radius = r * 1.55f)
                                        drawCircle(color = markerColor, radius = r, style = Stroke(1.3.dp.toPx()))
                                    }
                                    if (isBuilt) {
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
                            }
                        }
                        if (slot.isOrbitalSlot) {
                            Row(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .background(VisorColors.Panel.copy(alpha = 0.88f), RoundedCornerShape(2.dp))
                                    .border(1.dp, markerColor.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.ShieldDefense,
                                    tint = markerColor,
                                    size = 16.dp,
                                )
                                // [V9-09] Чистая цифра уровня без префикса L и крупная иконка 16 dp.
                                VisorText(
                                    if (isBuilt) "${slot.level}" else "+",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                )
                                if (isBuilt && slot.damaged) {
                                    VisorText("! 50%", style = VisorType.micro, color = VisorColors.ProgressAttack)
                                }
                            }
                        } else if (isBuilt) {
                            val slotType = slot.type!!
                            Row(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .background(VisorColors.Panel.copy(alpha = 0.88f), RoundedCornerShape(2.dp))
                                    .border(1.dp, markerColor.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.buildingIcon(slotType),
                                    tint = markerColor,
                                    size = 16.dp,
                                )
                                // [V9-09] Иконка 16 dp + чистая цифра уровня без L.
                                VisorText(
                                    "${slot.level}",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                )
                                if (slot.damaged) {
                                    VisorText("! 50%", style = VisorType.micro, color = VisorColors.ProgressAttack)
                                }
                            }
                        } else {
                            // [V9-09] Пустой слот — компактный `[+]` в пунктирной рамке.
                            Row(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .background(VisorColors.Panel.copy(alpha = 0.82f), RoundedCornerShape(2.dp))
                                    .drawBehind {
                                        drawRoundRect(
                                            color = accent.copy(alpha = 0.65f),
                                            style = Stroke(
                                                width = 1.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                                            ),
                                        )
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorText("+", style = VisorType.micro, color = VisorColors.TextPrimary)
                            }
                        }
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
                    "БАЗА · ${planet.name.uppercase(Locale.US)}",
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
                val calloutWidth = 168.dp
                val placeLeft = drawerOpen || posX > maxW * 0.48f
                val rawAnchorX = if (placeLeft) posX - 38.dp - calloutWidth else posX + 38.dp
                val anchorX = rawAnchorX.coerceIn(12.dp, (maxW - calloutWidth - 12.dp).coerceAtLeast(12.dp))
                val anchorY = (posY - 54.dp).coerceIn(48.dp, (maxH - 96.dp).coerceAtLeast(48.dp))
                val calloutAccent = if (slot.damaged) VisorColors.ProgressAttack else accent

                Canvas(Modifier.fillMaxSize()) {
                    val startPt = with(density) { Offset(posX.toPx(), posY.toPx()) }
                    val targetEdgeX = if (placeLeft) anchorX + calloutWidth else anchorX
                    val kneeX = if (placeLeft) targetEdgeX + 10.dp else targetEdgeX - 10.dp
                    val kneePt = with(density) { Offset(kneeX.toPx(), (anchorY + 14.dp).toPx()) }
                    val endPt = with(density) { Offset(targetEdgeX.toPx(), (anchorY + 14.dp).toPx()) }
                    drawLine(calloutAccent.copy(alpha = 0.78f), startPt, kneePt, strokeWidth = 1.dp.toPx())
                    drawLine(calloutAccent.copy(alpha = 0.78f), kneePt, endPt, strokeWidth = 1.dp.toPx())
                }

                VisorPanel(
                    accent = calloutAccent,
                    containerAlpha = 0.94f,
                    chamfer = 5.dp,
                    showGrid = false,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                    modifier = Modifier
                        .offset {
                            with(density) {
                                IntOffset(anchorX.roundToPx(), anchorY.roundToPx())
                            }
                        }
                        .width(calloutWidth),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        slot.type?.let { type ->
                            VisorIcon(
                                imageVector = VisorIcons.buildingIcon(type),
                                tint = calloutAccent,
                                size = 12.dp,
                            )
                        }
                        VisorText(
                            slot.type?.displayName?.uppercase(Locale.US) ?: "ПУСТОЙ СЛОТ",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorText(
                            "УР. ${slot.level}",
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                        )
                        if (slot.damaged) {
                            VisorBadge(text = "! 50%", color = VisorColors.ProgressAttack)
                        }
                    }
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

/**
 * [UX-01] 2D-реестр всех слотов текущей планеты — аналог `Wrench` из GoF:A.
 * Шапка с `[ X ]` закреплена снаружи `LazyColumn`; тап по строке закрывает
 * реестр и сразу открывает слот в `ActionDrawer`.
 */
@Composable
fun BaseSlotsRegistryDialog(
    planet: Planet,
    accent: Color,
    now: Long,
    onClose: () -> Unit,
    onPickSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        VisorPanelShell(
            accent = accent,
            containerAlpha = 0.98f,
            contentPadding = PaddingValues(8.dp),
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth(0.94f),
        ) {
            VisorModalHeader(
                title = "СЛОТЫ КОЛОНИИ",
                subtitle = planet.name.uppercase(Locale.US),
                accent = accent,
                onClose = onClose,
            )
            val damagedCount = planet.slots.count { it.integrity < 100 || it.damaged }
            VisorText(
                buildString {
                    append("${planet.slots.size} СЛОТОВ")
                    if (damagedCount > 0) append(" · ПОВРЕЖДЕНО $damagedCount")
                },
                style = VisorType.micro,
                color = if (damagedCount > 0) VisorColors.Warning else VisorColors.TextDim,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 236.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                items(planet.slots, key = { it.slotId }) { slot ->
                    BaseSlotRegistryRow(
                        slot = slot,
                        accent = accent,
                        now = now,
                        onClick = { onPickSlot(slot.slotId) },
                    )
                }
            }
        }
    }
}

/** Компактная строка реестра: иконка, название, уровень, целостность, стройка. */
@Composable
private fun BaseSlotRegistryRow(
    slot: BuildingSlot,
    accent: Color,
    now: Long,
    onClick: () -> Unit,
) {
    val completesAt = slot.upgradeCompletesAt
    VisorPressableBox(
        onClick = onClick,
        accent = accent,
        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(
                imageVector = slot.type?.let { VisorIcons.buildingIcon(it) } ?: VisorIcons.HudBaseSlots,
                tint = if (slot.type == null) VisorColors.TextDim else accent,
                size = 15.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                VisorText(
                    slot.type?.displayName ?: "Пустой слот",
                    style = VisorType.micro,
                    color = if (slot.type == null) VisorColors.TextSecondary else VisorColors.TextPrimary,
                    maxLines = 1,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText("УР. ${slot.level}", style = VisorType.micro, color = VisorColors.TextDim)
                    if (slot.damaged) {
                        VisorText("ВПОЛСИЛЫ", style = VisorType.micro, color = VisorColors.ProgressAttack)
                    }
                    if (completesAt != null) {
                        VisorText(
                            "↻ ${formatDuration(completesAt - now)}",
                            style = VisorType.micro,
                            color = VisorColors.VesperaAccent,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (slot.integrity < 100) {
                VisorBadge(
                    text = "${slot.integrity}%",
                    color = if (slot.integrity < BuildingSlot.DAMAGED_INTEGRITY_THRESHOLD) {
                        VisorColors.Danger
                    } else {
                        VisorColors.Warning
                    },
                )
            }
        }
    }
}

@Preview(name = "Слоты колонии 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Слоты колонии 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewBaseSlotsRegistry800x360() {
    val now = 1_700_000_090_000L
    val planet = Planet(
        id = "pl_1",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        slots = listOf(
            BuildingSlot(0, BuildingType.HQ, level = 4, upgradeCompletesAt = now + 95_000L),
            BuildingSlot(1, BuildingType.METAL_MINE, level = 3, integrity = 62),
            BuildingSlot(2, BuildingType.SCANNER, level = 2, damaged = true, integrity = 40),
            BuildingSlot(3),
            BuildingSlot(10, BuildingType.ORBITAL_DEFENSE, level = 1),
        ),
    )
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        BaseSlotsRegistryDialog(
            planet = planet,
            accent = VisorColors.AccentPrimary,
            now = now,
            onClose = {},
            onPickSlot = {},
        )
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
    onMission: (FleetMission) -> Unit = {},
    onStationedFleet: (Planet) -> Unit = {},
    projection: ScreenProjection? = null,
    backdrop: Boolean = true,
    showLabels: Boolean = true,
    showHeaderLabel: Boolean = false,
    labelInsets: WindowInsets = WindowInsets(0),
    now: Long = System.currentTimeMillis(),
    selectedAnomalyId: String? = null,
    selectedMissionId: String? = null,
    selectedStationedFleetPlanetId: String? = null,
) {
    val ownPlanet = state.planets.firstOrNull { it.ownerId == state.player.id }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val system = activeSystemId?.let { state.system(it) }
    // Ступень разведки налётов по лучшему сканеру империи ([RaidIntel]).
    val raidScannerLevel = RaidIntel.empireScannerLevel(state.planets, state.player.id)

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
        val anomalies = state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
        val missions = state.missionsInSystem(activeSystemId)
        val stationedFleetPlanets = state.stationedFleetPlanetsInSystem(activeSystemId)

        if (showLabels) {
            // [MAP-03] Подписи планет в плотных системах не должны наезжать друг
            // на друга: занятые места сдвигают следующие подписи вверх.
            // [T6] На максимальном зуме-ауте диски планет крошечные, поэтому
            // второстепенные подписи скрываем и оставляем только свои колонии.
            val farOut = projection?.let { pr ->
                planets.isNotEmpty() && (0 until planets.size).all { pr.radiusPx(it) < 14f }
            } ?: false
            val anyOwnPlanetInSystem = planets.any { it.ownerId == state.player.id }
            val placedLabelSpots = mutableListOf<Pair<Dp, Dp>>()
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
                if (farOut) {
                    // Нет своих колоний в системе — оставляем две подписи.
                    if (anyOwnPlanetInSystem && !isOwn) return@forEachIndexed
                    if (!anyOwnPlanetInSystem && index >= 2) return@forEachIndexed
                }
                val incomingRaid = state.activeRaids
                    .filter { it.targetPlanetId == p.id && it.arrivesAt > now }
                    .minByOrNull { it.arrivesAt }
                val ringColor = when {
                    incomingRaid != null -> VisorColors.PirateRaid
                    isOwn -> accent
                    p.ownerId != null -> state.playerById(p.ownerId)?.faction?.let { VisorColors.RivalAccent } ?: VisorColors.RivalAccent
                    else -> VisorColors.TextDim
                }
                val hasDamaged = isOwn && p.slots.any { it.damaged }
                val currentPlanet by rememberUpdatedState(p)
                val currentOnPlanet by rememberUpdatedState(onPlanet)
                // [V9-07] Компактная однострочная плавающая подпись над планетой
                // (точка фракции + название + мини-тег) без толстой прямоугольной рамки.
                // [V11-04] Подпись — над верхним краем диска, а не на самой сфере.
                val planetRadiusPx = if (hasProjection) projection?.radiusPx(index) ?: 0f else 0f
                val baseLabelTop = posY - with(density) { planetRadiusPx.toDp() } - 8.dp
                var labelTop = baseLabelTop
                var labelAttempts = 0
                while (
                    labelAttempts < 8 &&
                    placedLabelSpots.any { (spotX, spotY) ->
                        // Ширина подписи — 108 dp: пересечение ловим по ней,
                        // а не только по центру, иначе строки слипаются в одну.
                        kotlin.math.abs((spotX - posX).value) < 158f &&
                            kotlin.math.abs((spotY - labelTop).value) < 22f
                    }
                ) {
                    labelTop -= 18.dp
                    labelAttempts++
                }
                val clampedTop = labelTop.coerceIn(42.dp, (maxH - 44.dp).coerceAtLeast(42.dp))
                placedLabelSpots += posX to clampedTop
                Box(
                    Modifier
                        .offset(x = posX - 80.dp, y = clampedTop)
                        // Ширина контейнера больше подписи: имя не сжимается и не рвётся.
                        .width(160.dp)
                        .heightIn(min = 28.dp)
                        .pointerInput(p.id) { detectTapGestures { currentOnPlanet(currentPlanet) } },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Row(
                        Modifier
                            .wrapContentWidth()
                            .background(VisorColors.BgDeep.copy(alpha = 0.68f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (incomingRaid != null) {
                            VisorIcon(
                                imageVector = VisorIcons.FactionPirates,
                                tint = VisorColors.Danger,
                                size = 9.dp,
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .background(ringColor, CircleShape),
                            )
                        }
                        VisorText(
                            shortLabel(p.name, 18).uppercase(Locale.US),
                            style = VisorType.micro,
                            color = when {
                                incomingRaid != null -> VisorColors.PirateRaid
                                isOwn -> VisorColors.TextPrimary
                                else -> VisorColors.TextSecondary
                            },
                            maxLines = 1,
                        )
                        if (isOwn) {
                            VisorText(
                                "Ш${p.hqLevel}",
                                style = VisorType.micro,
                                color = accent,
                                maxLines = 1,
                            )
                        }
                        if (hasDamaged) {
                            VisorText("!", style = VisorType.micro, color = VisorColors.ProgressAttack)
                        }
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
                val anomalyColor = if (a.isPeaceful) VisorColors.XylarAccent else VisorColors.VesperaAccent
                val currentAnomaly by rememberUpdatedState(a)
                val currentOnAnomaly by rememberUpdatedState(onAnomaly)
                Box(
                    Modifier
                        .offset(x = posX - 36.dp, y = posY - 32.dp)
                        .width(72.dp)
                        .pointerInput(a.id) { detectTapGestures { currentOnAnomaly(currentAnomaly) } },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Canvas(Modifier.padding(top = 20.dp).size(24.dp)) {
                        val path = Path().apply {
                            moveTo(size.width / 2f, 0f)
                            lineTo(size.width, size.height / 2f)
                            lineTo(size.width / 2f, size.height)
                            lineTo(0f, size.height / 2f)
                            close()
                        }
                        drawPath(path, color = anomalyColor.copy(alpha = 0.16f))
                        drawPath(path, color = anomalyColor, style = Stroke(1.4.dp.toPx()))
                        if (!a.isPeaceful) {
                            drawCircle(color = VisorColors.ProgressAttack, radius = 2.5.dp.toPx(), center = Offset(size.width * 0.75f, size.height * 0.25f))
                        }
                    }
                    if (selected) {
                        Box(
                            Modifier
                                .padding(top = 48.dp)
                                .background(VisorColors.Panel.copy(alpha = 0.88f), RoundedCornerShape(2.dp))
                                .border(1.dp, anomalyColor.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            VisorText(
                                a.type.displayName,
                                style = VisorType.micro,
                                color = anomalyColor,
                            )
                        }
                    }
                }
            }

            // [V9-05] Компактная орбитальная дуга непосредственно вокруг экранных координат
            // (planetScreenX, planetScreenY) планеты-якоря, без улёта маркеров на края экрана.
            val orbitArcIndexByPlanet = mutableMapOf<String, Int>()
            val arcAnglesDeg = floatArrayOf(35f, 145f, 70f, 110f, 10f, 170f)
            fun planetRadiusDp(planetId: String?): Dp {
                val index = planets.indexOfFirst { it.id == planetId }
                if (index < 0 || projection == null) return 0.dp
                return with(density) { projection.radiusPx(index).toDp() }
            }
            fun compactOrbitArcPos(planetId: String?, anchorX: Dp, anchorY: Dp): Pair<Dp, Dp> {
                val key = planetId ?: "${anchorX.value.toInt()}_${anchorY.value.toInt()}"
                val slotIdx = orbitArcIndexByPlanet[key] ?: 0
                orbitArcIndexByPlanet[key] = slotIdx + 1
                val ring = slotIdx / arcAnglesDeg.size
                val deg = arcAnglesDeg[slotIdx % arcAnglesDeg.size]
                val rad = Math.toRadians(deg.toDouble())
                // [V11-04] Строго за пределами диска планеты: экранный радиус +
                // 14 dp, внешние кольца — чуть шире. Без прижима к краям экрана.
                val radiusDp = planetRadiusDp(planetId) + 14.dp + (ring * 26f).dp
                val rawX = anchorX + (kotlin.math.cos(rad) * radiusDp.value).toFloat().dp
                val rawY = anchorY + (kotlin.math.sin(rad) * radiusDp.value).toFloat().dp
                return rawX to rawY
            }
            /** null — планета-якорь за камерой или вне экрана: маркеры скрываем. */
            fun planetAnchor(planetId: String?, fallbackX: Dp, fallbackY: Dp): Pair<Dp, Dp>? {
                val index = planets.indexOfFirst { it.id == planetId }
                if (index < 0 || projection == null || frame.size < index * 3 + 3) {
                    return fallbackX to fallbackY
                }
                if (frame[index * 3 + 2] <= 0.5f) return null
                return with(density) {
                    frame[index * 3].toDp() to frame[index * 3 + 1].toDp()
                }
            }

            missions.forEachIndexed { mIdx, mission ->
                val projIdx = planets.size + anomalies.size + mIdx
                val hasProjection = projection != null && frame.size >= projIdx * 3 + 3
                if (!hasProjection || frame[projIdx * 3 + 2] <= 0.5f) return@forEachIndexed
                val posX = with(density) { frame[projIdx * 3].toDp() }
                val posY = with(density) { frame[projIdx * 3 + 1].toDp() }
                val isArrived = mission.status == MissionStatus.ARRIVED
                val isReturning = mission.status == MissionStatus.RETURNING
                val isCross = state.isCrossSystem(mission)
                val warpIndication = if (isCross) {
                    state.crossSystemLegs(activeSystemId)[mission.missionId]?.let { leg ->
                        WarpJumpWindow.indication(
                            mission = mission,
                            now = now,
                            departing = WarpJumpWindow.departing(isReturning, leg.leaving),
                            hostile = state.isHostileOwner(mission.ownerId),
                        )
                    }
                } else {
                    null
                }
                // Тревога — только для враждебного/пиратского флота; свой и
                // союзный идут в штатной палитре без тревожного сигнала.
                val warpColor = warpIndication?.let { indication ->
                    when {
                        indication.tone == WarpJumpWindow.Tone.ALERT -> VisorColors.PirateRaid
                        mission.ownerId == state.player.id -> accent
                        state.isFriendlyOwner(mission.ownerId) -> VisorColors.RivalAccent
                        else -> VisorColors.TextPrimary
                    }
                }
                // Свой, союзный и нейтральный флот всегда в спокойной окраске на всех
                // фазах полёта (включая ТРАНСПОРТ MK1 / CARGO); тревожный красный
                // разрешён только враждебным и пиратским флотам.
                val hostile = state.isHostileOwner(mission.ownerId)
                val friendlyColor = when {
                    mission.ownerId == state.player.id -> accent
                    state.isFriendlyOwner(mission.ownerId) -> VisorColors.RivalAccent
                    isReturning -> accent
                    else -> VisorColors.TextPrimary
                }
                val badgeColor = when {
                    warpColor != null -> warpColor
                    hostile -> VisorColors.ProgressAttack
                    isArrived -> VisorColors.AegisAccent
                    isReturning -> accent
                    mission.targetAnomalyId != null -> VisorColors.VesperaAccent
                    else -> friendlyColor
                }
                val prefix = when {
                    warpIndication != null -> WarpJumpWindow.countdownLabel(
                        warpIndication.remainingMs,
                        warpIndication.entering,
                    )
                    isArrived -> "ОРБ"
                    isCross && isReturning -> "ВАРП ВХ"
                    isCross -> "ВАРП"
                    isReturning -> "ДОМ"
                    mission.targetAnomalyId != null -> "РЕЙД"
                    else -> missionTag(mission.missionType)
                }
                val remaining = if (isArrived) {
                    formatDuration(mission.orbitRemainingSeconds(now) * 1000L)
                } else {
                    formatDuration((mission.arrivalTime - now).coerceAtLeast(0L))
                }
                val isSelected = selectedMissionId == mission.missionId
                val currentMission by rememberUpdatedState(mission)
                val currentOnMission by rememberUpdatedState(onMission)
                val (markerX, markerY) = if (isArrived && mission.targetPlanetId != null) {
                    val anchor = planetAnchor(mission.targetPlanetId, posX, posY)
                        ?: return@forEachIndexed
                    compactOrbitArcPos(mission.targetPlanetId, anchor.first, anchor.second)
                } else {
                    posX.coerceIn(36.dp, (maxW - 36.dp).coerceAtLeast(36.dp)) to
                        (posY - 22.dp).coerceIn(42.dp, (maxH - 42.dp).coerceAtLeast(42.dp))
                }
                Box(
                    Modifier
                        .offset(x = markerX - 44.dp, y = markerY - 12.dp)
                        .width(88.dp)
                        .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                        .pointerInput(mission.missionId) {
                            detectTapGestures { currentOnMission(currentMission) }
                        },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        Modifier
                            .background(VisorColors.Panel.copy(alpha = 0.90f), RoundedCornerShape(2.dp))
                            .border(
                                if (isSelected) 1.4.dp else 1.dp,
                                badgeColor.copy(alpha = if (isSelected) 0.95f else 0.72f),
                                RoundedCornerShape(2.dp),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        VisorText(
                            if (warpIndication != null) prefix else "$prefix · $remaining",
                            style = VisorType.micro,
                            color = badgeColor,
                        )
                    }
                    Canvas(Modifier.padding(top = 15.dp).size(24.dp)) {
                        val r = size.width / 2f
                        drawCircle(
                            color = badgeColor.copy(alpha = if (isSelected) 0.30f else 0.14f),
                            radius = r,
                        )
                        drawCircle(
                            color = badgeColor.copy(alpha = if (isSelected) 0.95f else 0.65f),
                            radius = r,
                            style = Stroke(1.dp.toPx()),
                        )
                    }
                }
            }

            stationedFleetPlanets.forEachIndexed { sIdx, planet ->
                val projIdx = planets.size + anomalies.size + missions.size + sIdx
                val hasProjection = projection != null && frame.size >= projIdx * 3 + 3
                if (!hasProjection || frame[projIdx * 3 + 2] <= 0.5f) return@forEachIndexed
                val posX = with(density) { frame[projIdx * 3].toDp() }
                val posY = with(density) { frame[projIdx * 3 + 1].toDp() }
                val shipCount = planet.stationedFleet.entries
                    .filter { it.key.hull != ShipClass.CARGO && it.value > 0 }
                    .sumOf { it.value }
                val hasCarrier = planet.stationedFleet.any { it.key.hull == ShipClass.CARRIER && it.value > 0 }
                val fleetColor = if (hasCarrier) VisorColors.AccentPrimary else accent
                val isSelected = selectedStationedFleetPlanetId == planet.id
                val currentPlanet by rememberUpdatedState(planet)
                val currentOnStationed by rememberUpdatedState(onStationedFleet)
                // [V11-13] Метка и зона тапа привязаны к проекции самого
                // 3D-корабля на орбите (индекс stationed-поз в кадре), а не к
                // диску планеты с фиксированным смещением.
                val fleetMarkerX = posX
                val fleetMarkerY = posY
                Box(
                    Modifier
                        .offset(x = fleetMarkerX - 24.dp, y = fleetMarkerY - 14.dp)
                        .wrapContentSize()
                        .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                        .pointerInput(planet.id) {
                            detectTapGestures { currentOnStationed(currentPlanet) }
                        },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Row(
                        Modifier
                            .background(VisorColors.Surface.copy(alpha = 0.92f), RoundedCornerShape(3.dp))
                            .border(
                                if (isSelected) 1.4.dp else 1.dp,
                                fleetColor.copy(alpha = if (isSelected) 0.95f else 0.78f),
                                RoundedCornerShape(3.dp),
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(
                            imageVector = if (hasCarrier) VisorIcons.ShipCarrier else VisorIcons.ShipFighter,
                            tint = fleetColor,
                            size = 10.dp,
                        )
                        if (!hasCarrier || shipCount > 1) {
                            VisorText(
                                "$shipCount",
                                style = VisorType.micro,
                                color = fleetColor,
                            )
                        }
                    }
                }
            }

            // [T6] Варп-маяк системы: заметный кликабельный маркер на карте
            // `СИСТЕМА`, а не только строка в карточке колонии. Тап открывает
            // карточку колонии (там же постройка и ремонт маяка).
            val systemBeacon = activeSystemId?.let { state.warpBeacons[it] }
            if (systemBeacon != null) {
                val operational = systemBeacon.isOperational(WarpBeaconState.DEFAULT_INTEGRITY_FLOOR)
                val beaconColor = if (operational) VisorColors.AccentHighlight else VisorColors.Warning
                val beaconLabel = if (operational) {
                    "ВАРП-МАЯК · АКТИВЕН"
                } else {
                    "ВАРП-МАЯК · ПОВРЕЖДЁН ${systemBeacon.integrity}%"
                }
                val anchorPlanet = planets.firstOrNull { it.ownerId == state.player.id }
                    ?: planets.firstOrNull()
                val currentAnchor by rememberUpdatedState(anchorPlanet)
                val currentOnPlanet by rememberUpdatedState(onPlanet)
                VisorChip(
                    label = beaconLabel,
                    selected = operational,
                    accent = beaconColor,
                    leading = {
                        Canvas(Modifier.size(9.dp)) {
                            val diamond = Path().apply {
                                moveTo(size.width / 2f, 0f)
                                lineTo(size.width, size.height / 2f)
                                lineTo(size.width / 2f, size.height)
                                lineTo(0f, size.height / 2f)
                                close()
                            }
                            drawPath(diamond, color = beaconColor)
                        }
                    },
                    onClick = { currentAnchor?.let { currentOnPlanet(it) } },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .windowInsetsPadding(labelInsets)
                        .padding(start = 14.dp, bottom = 46.dp),
                )
            }

            if (showHeaderLabel) {
                Box(Modifier.align(Alignment.TopStart).windowInsetsPadding(labelInsets).padding(start = 16.dp, top = 48.dp)) {
                    VisorText(
                        "СИСТЕМА · ${system?.name?.uppercase(Locale.US) ?: "—"}",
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
    /** Тап по раскрытой пиратской цитадели в межзвёздном пространстве. */
    onCitadel: (PirateCitadel) -> Unit = {},
    onViewportCoordsChange: ((gx: Double, gy: Double, zoom: Float) -> Unit)? = null,
    showLabels: Boolean = true,
    showHeaderLabel: Boolean = false,
    now: Long = System.currentTimeMillis(),
) {
    // Панорамирование и зум галактики работают по всей рабочей области экрана,
    // включая пространство за пределами графа систем.
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoomScale by remember { mutableStateOf(1f) }
    val currentOnCoordsChange by rememberUpdatedState(onViewportCoordsChange)
    // Ступень разведки налётов по лучшему сканеру империи ([RaidIntel]).
    val raidScannerLevel = RaidIntel.empireScannerLevel(state.planets, state.player.id)

    val bounds = remember(state.systems) {
        if (state.systems.isEmpty()) {
            doubleArrayOf(-30.0, 30.0, -30.0, 30.0)
        } else {
            val rawMinX = state.systems.minOf { it.x }
            val rawMaxX = state.systems.maxOf { it.x }
            val rawMinY = state.systems.minOf { it.y }
            val rawMaxY = state.systems.maxOf { it.y }
            val cx = (rawMinX + rawMaxX) * 0.5
            val cy = (rawMinY + rawMaxY) * 0.5
            val halfSpanX = ((rawMaxX - rawMinX) * 0.5).coerceAtLeast(10.0)
            val halfSpanY = ((rawMaxY - rawMinY) * 0.5).coerceAtLeast(10.0)
            doubleArrayOf(cx - halfSpanX, cx + halfSpanX, cy - halfSpanY, cy + halfSpanY)
        }
    }

    // Детерминированный пространственный граф гиперлиний (Prim MST + 2 ближайших соседа).
    val hyperlanes = remember(state.systems) {
        val sys = state.systems
        if (sys.size < 2) {
            emptyList<Pair<StarSystem, StarSystem>>()
        } else {
            val edges = LinkedHashSet<Pair<Int, Int>>()
            val visited = BooleanArray(sys.size)
            visited[0] = true
            repeat(sys.size - 1) {
                var bestU = -1
                var bestV = -1
                var bestD = Double.MAX_VALUE
                for (u in sys.indices) {
                    if (!visited[u]) continue
                    for (v in sys.indices) {
                        if (visited[v]) continue
                        val dx = sys[u].x - sys[v].x
                        val dy = sys[u].y - sys[v].y
                        val d = dx * dx + dy * dy
                        if (d < bestD || (d == bestD && (bestV < 0 || sys[v].id < sys[bestV].id))) {
                            bestD = d
                            bestU = u
                            bestV = v
                        }
                    }
                }
                if (bestU >= 0 && bestV >= 0) {
                    visited[bestV] = true
                    edges += if (bestU < bestV) bestU to bestV else bestV to bestU
                }
            }
            for (u in sys.indices) {
                val nearest = sys.indices
                    .filter { it != u }
                    .sortedWith(
                        compareBy<Int> {
                            val dx = sys[u].x - sys[it].x
                            val dy = sys[u].y - sys[it].y
                            dx * dx + dy * dy
                        }.thenBy { sys[it].id },
                    )
                    .take(2)
                nearest.forEach { v ->
                    edges += if (u < v) u to v else v to u
                }
            }
            edges.map { (u, v) -> sys[u] to sys[v] }
        }
    }

    val systemColors = remember(state.systems, state.planets, state.player, state.otherPlayers, accent) {
        state.systems.associate { s ->
            val sysPlanets = state.planets.filter { it.systemId == s.id }
            val color = when {
                sysPlanets.any { it.ownerId == state.player.id } -> accent
                else -> {
                    val otherOwner = sysPlanets.firstNotNullOfOrNull { it.ownerId }
                    val capitalFaction = sysPlanets.firstNotNullOfOrNull { it.capitalFaction }
                    if (otherOwner != null || capitalFaction != null) {
                        VisorColors.RivalAccent
                    } else {
                        VisorColors.TextDim
                    }
                }
            }
            s.id to color
        }
    }

    /** Экранная позиция точки межзвёздья (та же проекция, что и у систем). */
    fun galaxyScreenPos(gx: Double, gy: Double, w: Float, h: Float): Offset {
        val nx = ((gx - bounds[0]) / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
        val ny = ((gy - bounds[2]) / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
        val baseX = (0.14 + nx * 0.72) * w
        val baseY = (0.26 + ny * 0.48) * h
        val cx = w * 0.5f
        val cy = h * 0.5f
        return Offset(
            x = cx + (baseX.toFloat() - cx) * zoomScale + panOffset.x,
            y = cy + (baseY.toFloat() - cy) * zoomScale + panOffset.y,
        )
    }

    fun systemScreenPos(s: StarSystem, w: Float, h: Float): Offset {
        val nx = ((s.x - bounds[0]) / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
        val ny = ((s.y - bounds[2]) / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
        val baseX = (0.14 + nx * 0.72) * w
        // Безопасные отступы камеры: крайние системы не уезжают под верхний HUD
        // и нижнюю навигацию даже на максимальном зуме.
        val baseY = (0.26 + ny * 0.48) * h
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
                    val nextZoom = (zoomScale * zoom).coerceIn(0.65f, 2.5f)
                    zoomScale = nextZoom
                    val maxPanX = size.width * 0.45f * nextZoom
                    val maxPanY = size.height * 0.30f * nextZoom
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

        LaunchedEffect(panOffset, zoomScale, bounds, maxWPx, maxHPx) {
            if (maxWPx > 1f && maxHPx > 1f) {
                val cx = maxWPx * 0.5f
                val cy = maxHPx * 0.5f
                val baseX = cx - panOffset.x / zoomScale
                val baseY = cy - panOffset.y / zoomScale
                val nx = ((baseX / maxWPx) - 0.14) / 0.72
                val ny = ((baseY / maxHPx) - 0.26) / 0.48
                val gx = bounds[0] + nx * (bounds[1] - bounds[0])
                val gy = bounds[2] + ny * (bounds[3] - bounds[2])
                currentOnCoordsChange?.invoke(gx, gy, zoomScale)
            }
        }

        Canvas(Modifier.fillMaxSize()) {
            val rng = java.util.Random(21)
            repeat(150) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.15f + rng.nextFloat() * 0.25f),
                    radius = 0.4f + rng.nextFloat() * 0.6f,
                    center = Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height),
                )
            }

            // Лёгкая тактическая координатная сетка галактики.
            val gridStep = (56.dp.toPx() * zoomScale).coerceIn(28.dp.toPx(), 110.dp.toPx())
            val offsetX = ((panOffset.x % gridStep) + gridStep) % gridStep
            val offsetY = ((panOffset.y % gridStep) + gridStep) % gridStep
            var gx = offsetX
            while (gx < size.width) {
                drawLine(VisorColors.Hairline.copy(alpha = 0.14f), Offset(gx, 0f), Offset(gx, size.height), 0.5.dp.toPx())
                gx += gridStep
            }
            var gy = offsetY
            while (gy < size.height) {
                drawLine(VisorColors.Hairline.copy(alpha = 0.14f), Offset(0f, gy), Offset(size.width, gy), 0.5.dp.toPx())
                gy += gridStep
            }

            // Пространственные гиперлинии между соседними системами с цветами фракций.
            hyperlanes.forEach { (fromSys, toSys) ->
                val p1 = systemScreenPos(fromSys, size.width, size.height)
                val p2 = systemScreenPos(toSys, size.width, size.height)
                val c1 = systemColors[fromSys.id] ?: VisorColors.TextDim
                val c2 = systemColors[toSys.id] ?: VisorColors.TextDim
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(c1.copy(alpha = 0.34f), c2.copy(alpha = 0.34f)),
                        start = p1,
                        end = p2,
                    ),
                    start = p1,
                    end = p2,
                    strokeWidth = 1.1.dp.toPx(),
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
                // Маршрут окрашивается по враждебности владельца, а не по типу миссии:
                // свой транспорт/атака не мигают красным цветом вражеского налёта.
                val color = when {
                    state.isHostileOwner(mission.ownerId) -> VisorColors.ProgressAttack
                    isReturning -> accent
                    mission.missionType.name == "ATTACK" -> VisorColors.AegisAccent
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
                val sysColor = systemColors[s.id] ?: VisorColors.TextDim
                val hasIncomingRaid = state.activeRaids.any { it.targetSystemId == s.id && it.arrivesAt > now }
                val haloR = if (isSelected) 22f else 15f
                drawCircle(
                    color = sysColor.copy(alpha = if (isSelected) 0.28f else 0.16f),
                    radius = haloR,
                    center = center,
                )
                if (hasIncomingRaid) {
                    drawCircle(
                        color = VisorColors.PirateRaid.copy(alpha = 0.88f),
                        radius = haloR + 8f,
                        center = center,
                        style = Stroke(1.5.dp.toPx()),
                    )
                }
                if (isSelected) {
                    drawCircle(
                        color = sysColor.copy(alpha = 0.75f),
                        radius = haloR + 5f,
                        center = center,
                        style = Stroke(1.1.dp.toPx()),
                    )
                }
                drawCircle(
                    color = if (isSelected) sysColor else sysColor.copy(alpha = 0.88f),
                    radius = if (isSelected) 5f else 4f,
                    center = center,
                )
            }

            // Маленький индикатор варп-маяка рядом с системой, где маяк активен.
            state.systems.forEach { s ->
                val beacon = state.warpBeacons[s.id] ?: return@forEach
                if (!beacon.isOperational(WarpBeaconState.DEFAULT_INTEGRITY_FLOOR)) return@forEach
                val c = systemScreenPos(s, size.width, size.height)
                val p = Offset(c.x + 12f, c.y - 12f)
                val path = Path().apply {
                    moveTo(p.x, p.y - 4f)
                    lineTo(p.x + 4f, p.y)
                    lineTo(p.x, p.y + 4f)
                    lineTo(p.x - 4f, p.y)
                    close()
                }
                drawPath(path, color = VisorColors.AccentHighlight.copy(alpha = 0.9f))
            }

            // Раскрытые пиратские цитадели в межзвёздном пространстве.
            state.pirateCitadels
                .filter { it.discoveredByPlayer && it.isActiveAt(now) }
                .forEach { citadel ->
                    val p = galaxyScreenPos(citadel.gx, citadel.gy, size.width, size.height)
                    drawCircle(
                        color = VisorColors.PirateRaid.copy(alpha = 0.22f),
                        radius = 13f,
                        center = p,
                    )
                    drawCircle(
                        color = VisorColors.PirateRaid.copy(alpha = 0.85f),
                        radius = 13f,
                        center = p,
                        style = Stroke(1.2.dp.toPx()),
                    )
                    val path = Path().apply {
                        moveTo(p.x, p.y - 6f)
                        lineTo(p.x + 6f, p.y)
                        lineTo(p.x, p.y + 6f)
                        lineTo(p.x - 6f, p.y)
                        close()
                    }
                    drawPath(path, color = VisorColors.PirateRaid)
                }
        }
        state.systems.forEach { s ->
            val pos = systemScreenPos(s, maxWPx, maxHPx)
            val posXDp = with(density) { pos.x.toDp() }
            val posYDp = with(density) { pos.y.toDp() }
            val isSelected = s.id == selectedSystemId
            val sysColor = systemColors[s.id] ?: VisorColors.TextDim
            val sysPlanets = state.planets.filter { it.systemId == s.id }
            val planetCount = sysPlanets.size
            val anomalyCount = state.anomalies.count { it.systemId == s.id && it.isActiveAt(now) }
            val hasOwn = sysPlanets.any { it.ownerId == state.player.id }
            val incomingSystemRaid = state.activeRaids
                .filter { it.targetSystemId == s.id && it.arrivesAt > now }
                .minByOrNull { it.arrivesAt }
            val currentSystem by rememberUpdatedState(s)
            val currentOnSystem by rememberUpdatedState(onSystem)
            Box(
                Modifier
                    .offset(x = posXDp - 70.dp, y = posYDp - 22.dp)
                    .width(140.dp)
                    .pointerInput(s.id) { detectTapGestures { currentOnSystem(currentSystem) } },
                contentAlignment = Alignment.Center,
            ) {
                if (showLabels) {
                    Column(
                        Modifier
                            .padding(top = 28.dp)
                            .background(VisorColors.Panel.copy(alpha = 0.82f), RoundedCornerShape(2.dp))
                            .border(
                                1.dp,
                                when {
                                    incomingSystemRaid != null -> VisorColors.PirateRaid.copy(alpha = 0.85f)
                                    isSelected -> sysColor.copy(alpha = 0.75f)
                                    else -> sysColor.copy(alpha = 0.32f)
                                },
                                RoundedCornerShape(2.dp),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // [QA-09] Имя системы больше не уходит в `…`:
                        // две строки и широкая плашка вместо одной строки.
                        VisorText(
                            s.name.uppercase(Locale.US),
                            style = VisorType.micro,
                            color = if (isSelected) sysColor else VisorColors.TextPrimary,
                            maxLines = 2,
                        )
                        // Компактный формат `4 пл · 1 анм` без лишних хвостов.
                        VisorText(
                            "$planetCount пл · $anomalyCount анм",
                            style = VisorType.micro,
                            color = if (hasOwn) sysColor else VisorColors.TextDim,
                        )
                        if (incomingSystemRaid != null) {
                            val raidIntel = RaidIntel.report(incomingSystemRaid, raidScannerLevel, now)
                            VisorText(
                                if (raidIntel.tier.hasTimer) {
                                    "⚠ НАЛЁТ ${raidIntel.threatLabel}"
                                } else {
                                    "⚠ УГРОЗА НАЛЁТА"
                                },
                                style = VisorType.micro,
                                color = VisorColors.PirateRaid,
                            )
                        }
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
                    state.isHostileOwner(mission.ownerId) -> VisorColors.ProgressAttack
                    mission.status == MissionStatus.ARRIVED -> VisorColors.AegisAccent
                    isReturning -> accent
                    mission.missionType.name == "ATTACK" -> VisorColors.AegisAccent
                    else -> VisorColors.VesperaAccent
                }
                val orbitLeft = mission.orbitRemainingSeconds(now) * 1000L
                val prefix = if (mission.status == MissionStatus.ARRIVED) "ОРБ" else if (isReturning) "ВОЗВР" else missionTag(mission.missionType)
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
                    VisorText("ГАЛАКТИКА · ${state.systems.size} СИСТЕМ", style = VisorType.micro, color = VisorColors.TextDim)
                }
            }
        }

        // Кликабельные маркеры раскрытых цитаделей: таймер исчезновения
        // и переход в карточку с отправкой флота на штурм.
        val currentOnCitadel by rememberUpdatedState(onCitadel)
        state.pirateCitadels
            .filter { it.discoveredByPlayer && it.isActiveAt(now) }
            .forEach { citadel ->
                val p = galaxyScreenPos(citadel.gx, citadel.gy, maxWPx, maxHPx)
                val px = with(density) { p.x.toDp() }
                val py = with(density) { p.y.toDp() }
                val currentCitadel by rememberUpdatedState(citadel)
                Box(
                    Modifier
                        .offset(x = px - 44.dp, y = py + 14.dp)
                        .width(88.dp)
                        .pointerInput(citadel.id) {
                            detectTapGestures { currentOnCitadel(currentCitadel) }
                        }
                        .background(VisorColors.Panel.copy(alpha = 0.84f), RoundedCornerShape(2.dp))
                        .border(1.dp, VisorColors.PirateRaid.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    VisorText(
                        "ЦИТ · ${formatDuration((citadel.expiresAtMs - now).coerceAtLeast(0L))}",
                        style = VisorType.micro,
                        color = VisorColors.PirateRaid,
                        maxLines = 1,
                    )
                }
            }
    }
}

/** Короткий читаемый тег типа миссии для орбитального маркера. */
private fun missionTag(type: MissionType): String = when (type) {
    MissionType.ATTACK -> "АТК"
    MissionType.TRANSPORT -> "ТРАН"
    MissionType.DEPLOY -> "ПЕРЕБ"
    MissionType.COLONIZE -> "КОЛ"
    MissionType.SPY -> "РАЗВ"
}

/**
 * [V9-09] Цветовая кодировка 3D-выносок на планете по категории здания:
 * янтарный — добыча, циан — инфраструктура/наука/склад, кораллово-красный — военные.
 */
private fun slotCategoryColor(slot: BuildingSlot, accent: Color): Color {
    if (slot.damaged) return VisorColors.Danger
    if (slot.isUpgrading) return VisorColors.VesperaAccent
    if (slot.isOrbitalSlot) return VisorColors.MilitaryBadge
    return when (slot.type) {
        BuildingType.METAL_MINE,
        BuildingType.GAS_EXTRACTOR,
        BuildingType.CRYSTAL_SYNTHESIZER,
        -> VisorColors.Warning
        BuildingType.SHIPYARD,
        BuildingType.BARRACKS,
        BuildingType.ORBITAL_DEFENSE,
        -> VisorColors.MilitaryBadge
        BuildingType.HQ,
        BuildingType.STORAGE,
        BuildingType.TECH_LAB,
        BuildingType.SCANNER,
        BuildingType.TRADE_HUB,
        -> VisorColors.AccentPrimary
        null -> accent
    }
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
