package com.voidalliances.app.ui

import com.voidalliances.app.R
import com.voidalliances.app.render.CrossSystemLeg
import com.voidalliances.app.render.ProjectionSnapshot
import com.voidalliances.app.render.SceneLayout
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.rememberProjectionFrame
import com.voidalliances.app.render.rememberProjectionSnapshotState
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.render.SystemTapResolver
import com.voidalliances.core.tutorial.PrologueTracker
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import com.voidalliances.app.ui.hud.HudAssetIcon
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudTokens
import com.voidalliances.app.ui.hud.LocalHudChromeV41
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Все миссии, которые должны быть видны на карте системы: локальные и
 * межсистемные (на вылете из этой системы и на подлёте к ней).
 */


fun GameState.stationedFleetPlanetsInSystem(systemId: String?): List<Planet> {
    if (systemId == null) return emptyList()
    // [V63d] Флот/флагман на орбите определяется строго по реальному `stationedFleet`
    // планеты (носитель всегда присутствует в `stationedFleet`, пока он на орбите).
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
    val snapshotState = rememberProjectionSnapshotState(projection)
    // [V41] Пины построек на ассетах `hud_orbital_pin_*`; LEGACY не меняется.
    val v41 = LocalHudChromeV41.current
    val currentOnSlotSelected by rememberUpdatedState(onSlotSelected)
    // [V20-07] Маркеры слотов проявляются коротким `fadeIn` на хвосте подлёта
    // камеры и гаснут при возврате в систему, а не появляются рывком.
    val calloutAlpha by animateFloatAsState(
        targetValue = if (showCallouts) 1f else 0f,
        animationSpec = tween(durationMillis = if (showCallouts) 160 else 140),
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

        fun fallbackPx(index: Int): Pair<Float, Float> {
            val (fx, fy) = SceneLayout.slotFractions.getOrElse(index) { 0.5f to 0.5f }
            return with(density) { (maxW * fx).toPx() to (maxH * fy).toPx() }
        }

        fun positionPx(snap: ProjectionSnapshot, index: Int): Pair<Float, Float> {
            if (projection != null && snap.hasIndex(index)) {
                return snap.x(index) to snap.y(index)
            }
            return fallbackPx(index)
        }

        fun position(snap: ProjectionSnapshot, index: Int): Pair<Dp, Dp> {
            val (px, py) = positionPx(snap, index)
            return with(density) { px.toDp() } to with(density) { py.toDp() }
        }

        fun isVisible(snap: ProjectionSnapshot, index: Int): Boolean {
            if (projection == null) return true
            return snap.isVisible(index)
        }

        if (calloutAlpha > 0.01f) {
            val halfSlotBoxPx = remember(density) { with(density) { 48.dp.roundToPx() } }
            val reticleCenterYPx = remember(density) { with(density) { 16.dp.roundToPx() } }
            // slot nodes
            planet.slots.forEachIndexed { index, slot ->
                key(planet.id, slot.slotId) {
                    val isBuilt = slot.type != null && (slot.level >= 1 || slot.isUpgrading)
                    val markerColor = slotCategoryColor(slot, accent)
                    Column(
                        Modifier
                            // [V63d] Субпиксельное позиционирование без рекомпозиций:
                            // снапшот читается строго внутри `graphicsLayer`.
                            .graphicsLayer {
                                val snap = snapshotState.value
                                if (!isVisible(snap, index)) {
                                    alpha = 0f
                                    translationX = -10_000f
                                    translationY = -10_000f
                                } else {
                                    val (posXPx, posYPx) = positionPx(snap, index)
                                    alpha = calloutAlpha
                                    translationX = posXPx - halfSlotBoxPx
                                    translationY = posYPx - reticleCenterYPx
                                }
                            }
                            .width(96.dp)
                            .pointerInput(planet.id, slot.slotId, index) {
                                detectTapGestures {
                                    if (isVisible(snapshotState.value, index)) {
                                        currentOnSlotSelected(slot.slotId)
                                    }
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (v41) {
                            // [V41-polish2] Пин на готовом ассете: занятый — иконка
                            // здания в круге и только `УР. X` в нижней тёмной плашке;
                            // пустой — 
                            // только `hud_orbital_pin_empty`, без старых бейджей.
                            Box(
                                Modifier
                                    .padding(top = 2.dp)
                                    .size(44.dp)
                                    .drawBehind {
                                        if (isBuilt) {
                                            val r = size.minDimension / 2f
                                            drawCircle(
                                                color = HudTokens.BorderActive.copy(alpha = 0.55f),
                                                radius = r * 0.96f,
                                                style = Stroke(1.5.dp.toPx()),
                                            )
                                            drawCircle(
                                                color = HudTokens.BorderActive.copy(alpha = 0.30f),
                                                radius = r * 1.12f,
                                                style = Stroke(1.dp.toPx()),
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                HudAssetIcon(
                                    if (isBuilt) HudAssets.OrbitalPinOccupied else HudAssets.OrbitalPinEmpty,
                                    40.dp,
                                )
                                if (isBuilt) {
                                    val builtType = slot.type
                                    if (builtType != null) {
                                        VisorIcon(
                                            imageVector = VisorIcons.buildingIcon(builtType),
                                            tint = if (CaptureDamage.needsRepair(slot)) {
                                                VisorColors.ProgressAttack
                                            } else {
                                                HudTokens.BorderActive
                                            },
                                            size = 16.dp,
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .background(VisorColors.BgDeep.copy(alpha = 0.88f), RoundedCornerShape(3.dp))
                                            .border(1.dp, markerColor.copy(alpha = 0.75f), RoundedCornerShape(3.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        VisorText(
                                            "УР. ${slot.level}",
                                            style = VisorType.micro,
                                            color = VisorColors.TextPrimary,
                                        )
                                    }
                                }
                            }
                        } else Box(
                            Modifier
                                .padding(top = 6.dp)
                                .size(20.dp)
                                // [V29-05] Тёмный ореол под маркером: значок слота
                                // читается и на терминаторе, и на ярком лимбе.
                                .drawBehind {
                                    drawCircle(
                                        color = VisorColors.BgDeep.copy(alpha = 0.62f),
                                        radius = size.minDimension * 0.66f,
                                    )
                                },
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
                        if (!v41 && slot.isOrbitalSlot) {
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
                                if (isBuilt && CaptureDamage.needsRepair(slot)) {
                                    VisorText("! 50%", style = VisorType.micro, color = VisorColors.ProgressAttack)
                                }
                            }
                        } else if (!v41 && isBuilt) {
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
                                // [V27-08] Тот же признак, что у карточки `ИНФРА 100%`:
                                // после полного ремонта красная метка пропадает.
                                if (CaptureDamage.needsRepair(slot)) {
                                    VisorText("! 50%", style = VisorType.micro, color = VisorColors.ProgressAttack)
                                }
                            }
                        } else if (!v41) {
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

        // [V33-11] Выноска выбранного слота — только при закрытой правой
        // панели: при открытом дровере текст уходит под его левую границу
        // и режется. На 3D-планете остаются компактные маркеры с уровнями.
        if (showCallouts && !drawerOpen) selectedSlotId?.let { sid ->
            val index = planet.slots.indexOfFirst { it.slotId == sid }
            if (index in planet.slots.indices) {
                val slot = planet.slots[index]
                val snap = snapshotState.value
                if (!isVisible(snap, index)) return@let
                val (posX, posY) = position(snap, index)
                val calloutWidth = 168.dp
                val placeLeft = drawerOpen || posX > maxW * 0.48f
                val rawAnchorX = if (placeLeft) posX - 38.dp - calloutWidth else posX + 38.dp
                val anchorX = rawAnchorX.coerceIn(12.dp, (maxW - calloutWidth - 12.dp).coerceAtLeast(12.dp))
                val anchorY = (posY - 54.dp).coerceIn(48.dp, (maxH - 96.dp).coerceAtLeast(48.dp))
                val calloutAccent = if (CaptureDamage.needsRepair(slot)) VisorColors.ProgressAttack else accent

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
                        if (CaptureDamage.needsRepair(slot)) {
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
            // [V27-05] Реестр слотов шире и без лишних вертикальных отступов
            // шапки: строки читаются сразу, а не «полоской» по центру.
            contentPadding = PaddingValues(6.dp),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.96f),
        ) {
            VisorModalHeader(
                title = "СЛОТЫ КОЛОНИИ",
                subtitle = planet.name.uppercase(Locale.US),
                accent = accent,
                onClose = onClose,
            )
            val damagedCount = planet.slots.count { CaptureDamage.needsRepair(it) }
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
                    .heightIn(max = 252.dp),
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
                    if (CaptureDamage.needsRepair(slot)) {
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
    // [V44] Размер подписей планет и флотов карты системы из `HUD & 3D TUNER`.
    val mapLabelScale = com.voidalliances.app.ui.hud.LocalHudTuner.current
        .mapLabelTextScale.coerceIn(0.5f, 2.5f)
    // [V62e-7b] Подписи карты: SansSerif, ровный трекинг и табличные цифры.
    val mapLabelStyle = VisorType.micro.copy(
        fontSize = VisorType.micro.fontSize * mapLabelScale,
        fontFamily = FontFamily.SansSerif,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = "tnum",
    )

    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight
        // [V63c-02] Безопасная нижняя зона над фиксированным доком `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`,
        // чтобы подписи нижних орбит (напр. `BELLONA 5` / `ORION 5`) не уходили под док.
        val hudRefScale = (maxH.value / 640f).coerceIn(0.55f, 1.25f)
        val dockSafeBottomDp = (128f * hudRefScale).dp.coerceIn(76.dp, 134.dp)
        val safeLabelMaxTop = (maxH - dockSafeBottomDp - 26.dp).coerceAtLeast(58.dp)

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
        val anomalyComfortPx = with(density) { SystemTapResolver.ANOMALY_TAP_COMFORT_DP.dp.toPx() }
        val anomalyCandidates = anomalies.mapIndexedNotNull { aIdx, _ ->
            val aProjIdx = planets.size + aIdx
            if (projection != null && frame.size >= aProjIdx * 3 + 3 && frame[aProjIdx * 3 + 2] > 0.5f) {
                SystemTapResolver.AnomalyCandidate(
                    index = aIdx,
                    x = frame[aProjIdx * 3],
                    y = frame[aProjIdx * 3 + 1],
                )
            } else {
                null
            }
        }
        val latestAnomalies by rememberUpdatedState(anomalies)
        val latestAnomalyCandidates by rememberUpdatedState(anomalyCandidates)
        val latestOnAnomaly by rememberUpdatedState(onAnomaly)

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
            // [V29-03] Прямоугольники уже поставленных подписей планет (в dp).
            // Метки флотов ниже ищут свободное место, чтобы не закрывать текст.
            val planetLabelRects = mutableListOf<Rect>()
            fun markerRect(top: Dp, left: Dp, width: Dp, height: Dp): Rect =
                Rect(left.value, top.value, (left + width).value, (top + height).value)

            /** Ставит метку в свободное место: исходная точка, выше или ниже подписи. */
            fun freeMarkerTop(desiredTop: Dp, left: Dp, width: Dp, height: Dp): Dp {
                val maxTop = (maxH - dockSafeBottomDp - height).coerceAtLeast(3.dp)
                fun fits(top: Dp): Boolean =
                    planetLabelRects.none { it.overlaps(markerRect(top, left, width, height)) }
                var top = desiredTop.coerceIn(3.dp, maxTop)
                repeat(3) {
                    val hit = planetLabelRects.firstOrNull {
                        it.overlaps(markerRect(top, left, width, height))
                    } ?: return top
                    val above = hit.top.dp - height - 3.dp
                    top = if (above >= 3.dp && fits(above)) above else hit.bottom.dp + 3.dp
                    top = top.coerceIn(3.dp, maxTop)
                }
                return top
            }
            val anomalyExclusionRects = anomalyCandidates.map { cand ->
                val ax = with(density) { cand.x.toDp() }
                val ay = with(density) { cand.y.toDp() }
                val pad = 14.dp
                markerRect(
                    top = ay - pad,
                    left = ax - pad,
                    width = pad * 2f,
                    height = pad * 2f,
                )
            }
            val minCaptureHq = state.balanceConfig.capture.minimumHqLevel
            val ownMaxHq = state.planets
                .filter { it.ownerId == state.player.id }
                .maxOfOrNull { it.hqLevel } ?: 0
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
                val hasDamaged = isOwn && CaptureDamage.planetNeedsRepair(p)
                val currentPlanet by rememberUpdatedState(p)
                val currentOnPlanet by rememberUpdatedState(onPlanet)
                // [V46] Чистые подписи планет в стиле Visor HUD v2.2: без серой коробки,
                // чистый белый/светло-голубой текст с мягкой тёмной тенью, смещённый
                // вправо от края сферы на `radius + 8 dp` (у правого края экрана — влево).
                val planetRadiusPx = if (hasProjection) projection?.radiusPx(index) ?: 0f else 0f
                val planetRadiusDp = with(density) { planetRadiusPx.toDp() }.coerceAtLeast(10.dp)
                val labelBoxW = 156.dp
                val estLabelW = 128.dp
                val rightStartX = posX + planetRadiusDp + 8.dp
                val placeLeft = rightStartX + estLabelW > maxW - 14.dp
                val boxLeftX = if (placeLeft) {
                    (posX - planetRadiusDp - 8.dp - labelBoxW).coerceAtLeast(8.dp)
                } else {
                    rightStartX.coerceAtMost((maxW - labelBoxW - 6.dp).coerceAtLeast(8.dp))
                }
                val anchorX = if (placeLeft) {
                    posX - planetRadiusDp - 8.dp - 54.dp
                } else {
                    rightStartX + 54.dp
                }
                val occupiedLeft = if (placeLeft) {
                    (posX - planetRadiusDp - 8.dp - 110.dp).coerceAtLeast(8.dp)
                } else {
                    rightStartX
                }
                val baseLabelTop = (posY - 12.dp).coerceIn(58.dp, safeLabelMaxTop)
                var labelTop = baseLabelTop
                var labelAttempts = 0
                while (
                    labelAttempts < 10 &&
                    (
                        placedLabelSpots.any { (spotX, spotY) ->
                            kotlin.math.abs((spotX - anchorX).value) < 126f &&
                                kotlin.math.abs((spotY - labelTop).value) < 22f
                        } ||
                            anomalyExclusionRects.any { rect ->
                                rect.overlaps(markerRect(labelTop, occupiedLeft, 114.dp, 24.dp))
                            }
                        )
                ) {
                    val preferredStep = if (labelAttempts % 2 == 0) -1 else 1
                    val mag = (labelAttempts / 2 + 1) * 22f
                    val rawCandidate = baseLabelTop + (preferredStep * mag).dp
                    val candidateTop = if (rawCandidate > safeLabelMaxTop) {
                        baseLabelTop - mag.dp
                    } else {
                        rawCandidate
                    }
                    labelTop = candidateTop.coerceIn(58.dp, safeLabelMaxTop)
                    labelAttempts++
                }
                val clampedTop = labelTop.coerceIn(58.dp, safeLabelMaxTop)
                placedLabelSpots += anchorX to clampedTop
                planetLabelRects += markerRect(clampedTop, occupiedLeft, 110.dp, 24.dp)
                // [V63d] Резервируем экранный диск самой планеты, чтобы бейдж
                // чужого или своего флота никогда не ложился поверх соседней сферы.
                val discPad = planetRadiusDp + 4.dp
                planetLabelRects += markerRect(
                    top = posY - discPad,
                    left = posX - discPad,
                    width = discPad * 2f,
                    height = discPad * 2f,
                )
                val isRivalPlayerPlanet = p.ownerId != null && !isOwn && state.playerById(p.ownerId) != null
                val isUnderProtectorate = isRivalPlayerPlanet && (ownMaxHq < minCaptureHq || p.hqLevel < minCaptureHq)
                val labelShadowStyle = mapLabelStyle.copy(
                    shadow = Shadow(
                        color = Color(0xEB020610),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 5f,
                    ),
                )
                var labelRowOffset by remember(p.id) { mutableStateOf(Offset.Zero) }
                val latestLabelBoxLeftPx by rememberUpdatedState(with(density) { boxLeftX.toPx() })
                val latestLabelBoxTopPx by rememberUpdatedState(with(density) { clampedTop.toPx() })
                val latestPlanetCenterX by rememberUpdatedState(with(density) { posX.toPx() })
                val latestPlanetCenterY by rememberUpdatedState(with(density) { posY.toPx() })
                Box(
                    Modifier
                        .offset(x = boxLeftX, y = clampedTop)
                        .width(labelBoxW)
                        .heightIn(min = 24.dp),
                    contentAlignment = if (placeLeft) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    Row(
                        Modifier
                            .wrapContentWidth()
                            .heightIn(min = 22.dp)
                            .onGloballyPositioned { labelRowOffset = it.positionInParent() }
                            .pointerInput(p.id) {
                                detectTapGestures { tapOffset ->
                                    val tapX = latestLabelBoxLeftPx + labelRowOffset.x + tapOffset.x
                                    val tapY = latestLabelBoxTopPx + labelRowOffset.y + tapOffset.y
                                    val anomalyIdx = SystemTapResolver.pickAnomalyOverBadge(
                                        tapX = tapX,
                                        tapY = tapY,
                                        badgeCenterX = latestPlanetCenterX,
                                        badgeCenterY = latestPlanetCenterY,
                                        anomalies = latestAnomalyCandidates,
                                        anomalyComfortPx = anomalyComfortPx,
                                    )
                                    val hitAnomaly = latestAnomalies.getOrNull(anomalyIdx)
                                    if (hitAnomaly != null) {
                                        latestOnAnomaly(hitAnomaly)
                                    } else {
                                        currentOnPlanet(currentPlanet)
                                    }
                                }
                            }
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (incomingRaid != null) {
                            VisorIcon(
                                imageVector = VisorIcons.FactionPirates,
                                tint = VisorColors.Danger,
                                size = 10.dp,
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .drawBehind {
                                        drawCircle(
                                            color = Color(0xB3020610),
                                            radius = size.minDimension * 0.85f,
                                        )
                                        if (isOwn) {
                                            drawCircle(
                                                color = ringColor.copy(alpha = 0.35f),
                                                radius = size.minDimension * 1.15f,
                                            )
                                        }
                                    }
                                    .background(ringColor, CircleShape),
                            )
                        }
                        VisorText(
                            shortLabel(p.name, 18).uppercase(Locale.US),
                            style = labelShadowStyle,
                            color = when {
                                incomingRaid != null -> VisorColors.PirateRaid
                                isOwn -> Color(0xFFF2F8FF)
                                else -> Color(0xFFD2E6FA)
                            },
                            maxLines = 1,
                        )
                        // [V63d] Компактная мини-иконка штаба + цифра уровня вместо `Ш4 / Ш1 / Ш0`;
                        // у вражеской планеты под протекторатом — уровень штаба и щит протектората.
                        if (isOwn || isUnderProtectorate) {
                            val hqTint = if (isOwn) accent else ringColor
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.BuildingHq,
                                    tint = hqTint,
                                    size = 10.dp,
                                )
                                VisorText(
                                    "${p.hqLevel}",
                                    style = labelShadowStyle,
                                    color = hqTint,
                                    maxLines = 1,
                                )
                                if (isUnderProtectorate) {
                                    VisorIcon(
                                        imageVector = VisorIcons.ShieldDefense,
                                        tint = VisorColors.AccentHighlight,
                                        size = 10.dp,
                                    )
                                }
                            }
                        }
                        if (hasDamaged) {
                            VisorText(
                                "!",
                                style = VisorType.micro.copy(
                                    shadow = Shadow(Color(0xEB020610), Offset(0f, 1f), 4f),
                                ),
                                color = VisorColors.ProgressAttack,
                            )
                        }
                    }
                }
            }

            // [V41-04] Рамки событий рисует отдельный `SystemAnomalyLayer`: он
            // не гаснет вместе с подписями планет при движении камеры.

            // [V57] Исключаем центральный диск Солнца из зоны размещения бейджей флотов/гарнизонов.
            val sunCenterX = maxW * 0.5f
            val sunCenterY = maxH * 0.40f
            planetLabelRects += markerRect(sunCenterY - 36.dp, sunCenterX - 42.dp, 84.dp, 72.dp)

            missions.forEachIndexed { mIdx, mission ->
                val projIdx = planets.size + anomalies.size + mIdx
                val hasProjection = projection != null && frame.size >= projIdx * 3 + 3
                if (!hasProjection || frame[projIdx * 3 + 2] <= 0.5f) return@forEachIndexed
                val posX = with(density) { frame[projIdx * 3].toDp() }
                val posY = with(density) { frame[projIdx * 3 + 1].toDp() }
                val isArrived = mission.status == MissionStatus.ARRIVED
                val isReturning = mission.status == MissionStatus.RETURNING
                // [V63d] На границе `arrivalTime` не залипаем в `ВАРП · 00:00`:
                // если миссия входит в орбитальную процедуру, сразу показываем `ОРБ · 00:10`,
                // а секунды обратного отсчёта округляем вверх (`ceil`), как в `WarpJumpWindow`.
                val isFlagshipRelocation = mission.missionType == MissionType.DEPLOY &&
                    MissionRules.hasFlagship(mission.ships)
                val orbitProcedureMs = MissionRules.orbitProcedureMs(mission, state.balanceConfig)
                val visualArrived = isArrived || (
                    mission.status == MissionStatus.IN_TRANSIT &&
                        now >= mission.arrivalTime &&
                        !isFlagshipRelocation &&
                        orbitProcedureMs > 0L
                    )
                val isCross = state.isCrossSystem(mission)
                val warpIndication = if (isCross && !visualArrived) {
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
                val targetAnomaly = mission.targetAnomalyId?.let { state.anomaly(it) }
                val isPeacefulAnomaly = targetAnomaly?.isPeaceful == true ||
                    (mission.targetAnomalyId != null && mission.missionType == MissionType.SPY)
                val badgeColor = when {
                    warpColor != null -> warpColor
                    hostile -> VisorColors.ProgressAttack
                    visualArrived -> VisorColors.AegisAccent
                    isReturning -> accent
                    mission.targetAnomalyId != null && isPeacefulAnomaly -> VisorColors.XylarAccent
                    mission.targetAnomalyId != null -> VisorColors.VesperaAccent
                    else -> friendlyColor
                }
                val prefix = when {
                    warpIndication != null -> WarpJumpWindow.countdownLabel(
                        warpIndication.remainingMs,
                        warpIndication.entering,
                    )
                    visualArrived -> "ОРБ"
                    isCross && isReturning -> "ВАРП ВХ"
                    isCross -> "ВАРП"
                    isReturning -> "ДОМ"
                    mission.targetAnomalyId != null && isPeacefulAnomaly -> "РАЗВЕДКА"
                    mission.targetAnomalyId != null -> "РЕЙД"
                    else -> missionTag(mission.missionType)
                }
                val remaining = if (visualArrived) {
                    val orbitEnds = if (isArrived && mission.orbitEndsAt > 0L) {
                        mission.orbitEndsAt
                    } else {
                        mission.arrivalTime + orbitProcedureMs
                    }
                    val remMs = (orbitEnds - now).coerceAtLeast(1L)
                    formatDuration(((remMs + 999L) / 1000L) * 1000L)
                } else {
                    val remMs = (mission.arrivalTime - now).coerceAtLeast(0L)
                    if (remMs > 0L) formatDuration(((remMs + 999L) / 1000L) * 1000L) else "00:01"
                }
                val isSelected = selectedMissionId == mission.missionId
                val currentMission by rememberUpdatedState(mission)
                val currentOnMission by rememberUpdatedState(onMission)
                // [V24-15] Метка флота стоит ровно на проекции 3D-корабля из
                // текущего кадра (орбита или полёт): угол и радиус совпадают с
                // моделью, а не считаются отдельной дугой вокруг планеты.
                // [V26-10] Якорь 2D-метки — точная проекция 3D-корабля:
                // иконка центрируется на ней без собственного вертикального сдвига.
                val iconX = posX.coerceIn(12.dp, (maxW - 12.dp).coerceAtLeast(12.dp))
                val iconY = posY.coerceIn(12.dp, (maxH - 12.dp).coerceAtLeast(12.dp))
                Box(
                    Modifier
                        .offset(x = iconX - 12.dp, y = iconY - 12.dp)
                        .size(24.dp)
                        .pointerInput(mission.missionId) {
                            detectTapGestures { currentOnMission(currentMission) }
                        },
                ) {
                    Canvas(Modifier.fillMaxSize()) {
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
                // [V24-14] Бейдж активной миссии — отдельная плашка над кораблём:
                // не наезжает на подпись планеты и на саму иконку флота.
                val badgeWidth = 88.dp
                val badgeHeight = 18.dp
                // [V27-05] Плашка флота `A` отодвинута от названия планеты:
                // больше 10 dp вправо и выше на 40 dp, затем `freeMarkerTop`
                // добирает пересечение с прямоугольниками подписей.
                val badgeX = (iconX + 18.dp)
                    .coerceAtMost((maxW - 92.dp).coerceAtLeast(6.dp))
                // [V29-03] Плашка не закрывает подпись планеты: при пересечении
                // уходит под или над ней, а не поверх текста в центре.
                val badgeY = freeMarkerTop(
                    desiredTop = (iconY - 40.dp).coerceAtLeast(4.dp),
                    left = badgeX,
                    width = badgeWidth,
                    height = badgeHeight,
                )
                Box(
                    Modifier
                        .offset(x = badgeX, y = badgeY)
                        .width(badgeWidth)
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
                }
            }

            stationedFleetPlanets.forEachIndexed { _, planet ->
                val pIdx = planets.indexOfFirst { it.id == planet.id }
                if (pIdx < 0) return@forEachIndexed
                val hasPlanetProj = projection != null && frame.size >= pIdx * 3 + 3
                if (!hasPlanetProj || frame[pIdx * 3 + 2] <= 0.5f) return@forEachIndexed
                val planetX = with(density) { frame[pIdx * 3].toDp() }
                val planetY = with(density) { frame[pIdx * 3 + 1].toDp() }
                val planetRadiusPx = projection?.radiusPx(pIdx) ?: 0f
                val planetRadiusDp = with(density) { planetRadiusPx.toDp() }.coerceAtLeast(10.dp)
                // [V63h] Скрываем бейдж, если планета ушла за видимые границы экрана.
                if (planetX < -planetRadiusDp || planetX > maxW + planetRadiusDp ||
                    planetY < -planetRadiusDp || planetY > maxH + planetRadiusDp
                ) return@forEachIndexed
                // [V62e-7a] В счётчик у планеты входят и корабли в ангаре
                // флагмана: погрузка эскорта не уменьшает общий флот.
                val hangarEscorts = state.flagshipLoads
                    .filter { it.planetId == planet.id }
                    .sumOf { load -> load.escorts.values.sum() }
                val shipCount = planet.stationedFleet.entries
                    .filter { it.key.hull != ShipClass.CARGO && it.value > 0 }
                    .sumOf { it.value } + hangarEscorts
                val hasCarrier = planet.stationedFleet.any { it.key.hull == ShipClass.CARRIER && it.value > 0 }
                val fleetColor = if (hasCarrier) VisorColors.AccentPrimary else accent
                val isSelected = selectedStationedFleetPlanetId == planet.id
                val currentPlanet by rememberUpdatedState(planet)
                val currentOnStationed by rememberUpdatedState(onStationedFleet)
                // [V63h] Фиксированная привязка 2D-бейджа стоящего флота к стабильной
                // проекции диска планеты (`planetProj` по `pIdx`), а не к орбитальной
                // точке `stationedPoses[sIdx]`: бейдж стоит сверху-слева (или сверху-справа,
                // если подпись планеты выведена слева) на дистанции `planetRadiusDp + отступ`,
                // не дёргается при патруле 3D-корабля, не уезжает поверх диска при зуме
                // и не пересекается с подписью планеты.
                val labelOnLeft = (planetX + planetRadiusDp + 8.dp + 128.dp) > maxW - 14.dp
                val sideSign = if (labelOnLeft) 1f else -1f
                val horizOffset = planetRadiusDp + 22.dp
                val vertOffset = planetRadiusDp + 16.dp
                val fleetMarkerX = (planetX + horizOffset * sideSign)
                    .coerceIn(36.dp, (maxW - 36.dp).coerceAtLeast(36.dp))
                val desiredCenterY = if (planetY - vertOffset >= 52.dp) {
                    planetY - vertOffset
                } else {
                    planetY + vertOffset
                }
                val fleetMarkerY = freeMarkerTop(
                    desiredTop = (desiredCenterY - 18.dp)
                        .coerceIn(48.dp, (maxH - dockSafeBottomDp - 36.dp).coerceAtLeast(48.dp)),
                    left = fleetMarkerX - 32.dp,
                    width = 64.dp,
                    height = 36.dp,
                ) + 18.dp
                // [V62e-7a] Увеличенная зона тапа 80×48 dp: визуальная плашка
                // остаётся 64×36 dp, но тап срабатывает стабильно с первого раза.
                // [V63g] При пересечении с компактной аномалией тап ближе к ней
                // отдаётся аномалии, не ломая обычный тап по флагману.
                val latestFleetBoxLeftPx by rememberUpdatedState(with(density) { (fleetMarkerX - 40.dp).toPx() })
                val latestFleetBoxTopPx by rememberUpdatedState(with(density) { (fleetMarkerY - 24.dp).toPx() })
                val latestFleetCenterPxX by rememberUpdatedState(with(density) { fleetMarkerX.toPx() })
                val latestFleetCenterPxY by rememberUpdatedState(with(density) { fleetMarkerY.toPx() })
                Box(
                    Modifier
                        .offset(x = fleetMarkerX - 40.dp, y = fleetMarkerY - 24.dp)
                        .width(80.dp)
                        .height(48.dp)
                        .pointerInput(planet.id) {
                            detectTapGestures { tapOffset ->
                                val tapX = latestFleetBoxLeftPx + tapOffset.x
                                val tapY = latestFleetBoxTopPx + tapOffset.y
                                val anomalyIdx = SystemTapResolver.pickAnomalyOverBadge(
                                    tapX = tapX,
                                    tapY = tapY,
                                    badgeCenterX = latestFleetCenterPxX,
                                    badgeCenterY = latestFleetCenterPxY,
                                    anomalies = latestAnomalyCandidates,
                                    anomalyComfortPx = anomalyComfortPx,
                                )
                                val hitAnomaly = latestAnomalies.getOrNull(anomalyIdx)
                                if (hitAnomaly != null) {
                                    latestOnAnomaly(hitAnomaly)
                                } else {
                                    currentOnStationed(currentPlanet)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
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

            // [V30-03] Маркер `ВАРП-МАЯК` с карты убран: статус маяка теперь
            // рисует только HUD (`HudStatusStrip`), второго чипа на экране нет.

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

/**
 * [V41-04] Рамки событий на карте системы — отдельным слоем без затухания.
 *
 * Слой не гаснет при движении камеры (`systemCameraFocus`), открытой карточке
 * события или выбранном слоте: иначе от события оставался голый 3D-ромб без
 * рамки и подписи. Индексы проекции те же, что у `SystemMapLayer`: аномалии
 * идут сразу после планет.
 */
@Composable
fun SystemAnomalyLayer(
    state: GameState,
    systemId: String?,
    projection: ScreenProjection?,
    now: Long = System.currentTimeMillis(),
    selectedAnomalyId: String? = null,
    hideSelectedLabel: Boolean = false,
    onAnomaly: (SpaceAnomaly) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ownPlanet = state.planets.firstOrNull { it.ownerId == state.player.id }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection)

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight
        val planets = state.planets.filter { it.systemId == activeSystemId }
        val anomalies = state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
        // [V62e-4c] Солнце и планеты — препятствия для 2D-биллбордов событий.
        val sunX = maxW * 0.5f
        val sunY = maxH * 0.40f
        val planetCenters = planets.indices.mapNotNull { planetIdx ->
            val hasPlanetProjection = projection != null && frame.size >= planetIdx * 3 + 3
            if (!hasPlanetProjection || frame[planetIdx * 3 + 2] <= 0.5f) {
                null
            } else {
                val px = with(density) { frame[planetIdx * 3].toDp() }
                val py = with(density) { frame[planetIdx * 3 + 1].toDp() }
                px to py
            }
        }

        anomalies.forEachIndexed { index, a ->
            val projectionIndex = planets.size + index
            val hasProjection = projection != null && frame.size >= projectionIndex * 3 + 3
            if (hasProjection && frame[projectionIndex * 3 + 2] <= 0.5f) return@forEachIndexed
            val rawX: Dp
            val rawY: Dp
            if (hasProjection) {
                rawX = with(density) { frame[projectionIndex * 3].toDp() }
                rawY = with(density) { frame[projectionIndex * 3 + 1].toDp() }
            } else {
                rawX = maxW * 0.75f
                rawY = maxH * (0.25f + index * 0.15f)
            }
            // [V62e-4c] Защитное смещение: биллборд не налезает на солнце и планеты.
            var cx = rawX
            var cy = rawY
            fun pushAway(ox: Dp, oy: Dp, clearance: Dp) {
                val dx = (cx - ox).value
                val dy = (cy - oy).value
                val dist = hypot(dx, dy)
                val clear = clearance.value
                if (dist < clear) {
                    val nx = if (dist > 0.5f) dx / dist else 0.62f
                    val ny = if (dist > 0.5f) dy / dist else -0.78f
                    cx = ox + (nx * clear).dp
                    cy = oy + (ny * clear).dp
                }
            }
            pushAway(sunX, sunY, 66.dp)
            planetCenters.forEach { (px, py) -> pushAway(px, py, 52.dp) }
            cx = cx.coerceIn(58.dp, (maxW - 58.dp).coerceAtLeast(58.dp))
            cy = cy.coerceIn(58.dp, (maxH - 46.dp).coerceAtLeast(58.dp))

            val selected = selectedAnomalyId == a.id
            val anomalyColor = if (a.isPeaceful) VisorColors.XylarAccent else VisorColors.VesperaAccent
            val anomalyIcon = when (a.type) {
                AnomalyType.PIRATE_AMBUSH -> VisorIcons.FactionPirates
                AnomalyType.DERELICT_CRUISER -> VisorIcons.Radar
                AnomalyType.ASTEROID_CACHE -> VisorIcons.BuildingScanner
            }
            val currentAnomaly by rememberUpdatedState(a)
            val currentOnAnomaly by rememberUpdatedState(onAnomaly)
            Box(
                // [V62e-4c/V63g] Экранный биллборд: фиксированный размер в dp с
                // комфортным мобильным хитбоксом (не менее 56 dp по вертикали).
                Modifier
                    .offset(x = cx - 58.dp, y = cy - 24.dp)
                    .width(116.dp)
                    .heightIn(min = 56.dp)
                    .pointerInput(a.id) { detectTapGestures { currentOnAnomaly(currentAnomaly) } },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        Modifier
                            .size(if (selected) 34.dp else 30.dp)
                            .background(VisorColors.BgDeep.copy(alpha = 0.90f), CircleShape)
                            .border(
                                width = if (selected) 2.dp else 1.4.dp,
                                color = anomalyColor.copy(alpha = if (selected) 1f else 0.85f),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        VisorIcon(
                            imageVector = anomalyIcon,
                            tint = anomalyColor,
                            size = 17.dp,
                        )
                        if (!a.isPeaceful) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 1.dp, y = (-1).dp)
                                    .size(7.dp)
                                    .background(VisorColors.ProgressAttack, CircleShape),
                            )
                        }
                    }
                    if (!selected || !hideSelectedLabel) {
                        Row(
                            Modifier
                                .background(VisorColors.Panel.copy(alpha = 0.88f), RoundedCornerShape(3.dp))
                                .border(1.dp, anomalyColor.copy(alpha = 0.60f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                shortLabel(a.type.displayName.uppercase(Locale.US), 16),
                                style = VisorType.micro,
                                color = anomalyColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==========================================================================
// [GALAXY-LOD] Карта большой галактики (100–300+ систем).
// Многослойный параллакс-фон, спектральные звёзды, LOD по масштабу камеры,
// отсечение за пределами экрана, слои карты и навигация (ДОМ, поиск, закладки).
// ==========================================================================

/** Уровень детализации карты галактики по масштабу камеры. */
private enum class GalaxyLod { FAR, MID, NEAR }

/** Вкладка компактной панели навигации карты. */
private enum class GalaxyNavTab { SEARCH, BOOKMARKS, COLONIES }

/**
 * Спектральный класс звезды.
 *
 * [core] / [halo] задают цвет ядра и ореола, [coreRadius] / [haloRadius] —
 * базовый размер в пикселях до умножения на коэффициент LOD.
 */
private enum class GalaxyStarClass(
    val label: String,
    val core: Color,
    val halo: Color,
    val coreRadius: Float,
    val haloRadius: Float,
) {
    O("O", Color(0xFFCFE4FF), Color(0xFF3B82F6), 5.2f, 15f),
    B("B", Color(0xFFE2EDFF), Color(0xFF60A5FA), 4.8f, 14f),
    A("A", Color(0xFFF5FAFF), Color(0xFF93C5FD), 4.4f, 13f),
    F("F", Color(0xFFFFFFFF), Color(0xFFE0F2FE), 4.0f, 12f),
    G("G", Color(0xFFFFF1BF), Color(0xFFFBBF24), 4.0f, 12f),
    K("K", Color(0xFFFFD6A0), Color(0xFFFB923C), 3.6f, 11f),
    M("M", Color(0xFFFFB0A0), Color(0xFFF87171), 3.2f, 10f),

    /** Нейтронная звезда: пульсар с крестом лучей. */
    PULSAR("ПУЛЬСАР", Color(0xFFE6FEFF), Color(0xFF22D3EE), 3.4f, 21f),

    /** Двойная система: два ядра рядом. */
    BINARY("ДВОЙНАЯ", Color(0xFFFFFFFF), Color(0xFFC4B5FD), 3.8f, 16f),

    /** Чёрная дыра: тёмное ядро в аккреционном кольце. */
    BLACK_HOLE("ЧЁРНАЯ ДЫРА", Color(0xFF050A12), Color(0xFF818CF8), 3.6f, 19f),
}

/** Один слой фона: пятно туманности с коэффициентом параллакса и эллиптической формой. */
private data class GalaxyNebula(
    val nx: Float,
    val ny: Float,
    val radius: Float,
    val paletteIdx: Int,
    val depth: Float,
    val aspect: Float = 1.35f,
    val angleDeg: Float = 0f,
)

/** [V64e] Предвычисленная мини-телеметрия звёздной системы для радиальных дуг без аллокаций в кадре. */
private data class GalaxySystemTelemetry(
    val totalPlanets: Int,
    val ownPlanets: Int,
    val rivalPlanets: Int,
    val stationedCombatShips: Int,
    val hasCarrier: Boolean,
    val activeAnomalies: Int,
    val hasIncomingRaid: Boolean,
)

/** Одна звезда звёздной пыли на фоне. */
private data class GalaxyDust(
    val nx: Float,
    val ny: Float,
    val radius: Float,
    val alpha: Float,
    val depth: Float,
)

/** Сектор галактики: постоянная область, помогает различать районы карты. */
private data class GalaxySector(val label: String, val gx: Double, val gy: Double)

/** Зона влияния альянса (центр и радиус в координатах галактики). */
private data class GalaxyAllianceZone(
    val tag: String,
    val gx: Double,
    val gy: Double,
    val radius: Double,
    val own: Boolean,
)

/** [V62e-4c] Маршрут летящего флота игрока на карте Галактика (включая цитадели). */
private data class GalaxyMissionRoute(
    val mission: FleetMission,
    val startGx: Double,
    val startGy: Double,
    val endGx: Double,
    val endGy: Double,
    val citadelTarget: Boolean,
)

/** [V63k] Активный межзвёздный авто-маршрут снабжения (`CargoAutoRoute`). */
private data class GalaxyCargoRouteEdge(
    val fromSystem: StarSystem,
    val toSystem: StarSystem,
    val routeCount: Int,
)

/** Подпись фона (сектор, зона альянса): ставится последней и только на свободное место. */
private data class GalaxyBackdropLabel(
    val text: String,
    val x: Float,
    val y: Float,
    val style: TextStyle,
    val color: Color,
)

private const val GALAXY_SECTOR_COLS = 4
private const val GALAXY_SECTOR_ROWS = 3

/** [V64e] Буквенно-цифровая тактическая сетка секторов Галактики: `A..P` (16 строк) × `1..24` (24 столбца). */
internal const val GALAXY_SECTOR_GRID_COLS = 24
internal const val GALAXY_SECTOR_GRID_ROWS = 16

/** [V64e] Код сектора сетки `A1..P24` для столбца `0..23` и строки `0..15`. */
internal fun galaxySectorLabel(col: Int, row: Int): String {
    val safeCol = col.coerceIn(0, GALAXY_SECTOR_GRID_COLS - 1)
    val safeRow = row.coerceIn(0, GALAXY_SECTOR_GRID_ROWS - 1)
    return "${'A' + safeRow}${safeCol + 1}"
}

/**
 * [V64e] Точный угол направления стрелки кнопки `ДОМ` в градусах Canvas (`0°` = вправо, `+90°` = вниз).
 *
 * Возвращает `null`, если домашняя система уже находится в центре безопасного вьюпорта
 * (в пределах [centerTolerancePx]), чтобы стрелка аккуратно скрывалась.
 */
internal fun galaxyHomeDirectionDeg(
    dx: Float,
    dy: Float,
    centerTolerancePx: Float,
): Float? {
    if (!dx.isFinite() || !dy.isFinite()) return null
    val dist = hypot(dx, dy)
    if (!dist.isFinite() || dist <= centerTolerancePx.coerceAtLeast(0f)) return null
    return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
}

/**
 * [V64e] Планета принадлежит реальной фракции/игроку/альянсу, а не нейтральному
 * NPC-аванпосту фронтира (`npc_kepler`, `npc_vega_*`, `npc_orion_*`).
 */
internal fun isRealFactionPlanet(planet: Planet): Boolean {
    if (planet.capitalFaction != null) return true
    val owner = planet.ownerId ?: return false
    return !owner.startsWith("npc_", ignoreCase = true)
}

// [V57] Диапазон зума карты Галактики: `0.65f..2.8f` (в демо 300 систем — до ×9).
private const val GALAXY_MIN_SCALE = 0.65f
private const val GALAXY_MAX_SCALE = 2.8f
private const val GALAXY_DEMO_MAX_SCALE = 9f
// [V57] Внутренний отступ кластера систем в `galaxySafeRect` на `zoom = 1f` (20% >= 18%).
private const val GALAXY_CLUSTER_PAD = 0.20f

// [V25-03] Безопасная область отрисовки подписей систем, @TAG и маркеров:
// ниже верхнего бара ресурсов/иконок, ниже ряда чипов слоёв и правых кнопок,
// выше нижней трапеции навигации и уже боковых скобок визора.
private const val GALAXY_SAFE_TOP_DP = 84
private const val GALAXY_SAFE_BOTTOM_DP = 56
private const val GALAXY_SAFE_SIDE_DP = 20

// [V47] Внешние звёзды галактики: усиленный ореол и чёткие орбитальные кольца.
private val GALAXY_OUTER_STARS = setOf("VEGA DRIFT", "ORION SPUR", "KEPLER REACH")

private val galaxyCoordRegex = Regex("^\\s*(-?\\d+(?:[.,]\\d+)?)\\s*[,;:\\s]\\s*(-?\\d+(?:[.,]\\d+)?)\\s*$")

/** Невидимая за пределами экрана точка: отсечение (viewport culling). */
private fun Offset.isOnScreen(w: Float, h: Float, margin: Float): Boolean =
    x >= -margin && y >= -margin && x <= w + margin && y <= h + margin

/**
 * Детерминированный спектральный класс системы: одинаковый при каждом кадре
 * и для одного и того же мира (`worldSeed`). Без `Math.random()`.
 */
private fun galaxyStarClass(system: StarSystem, seed: Long): GalaxyStarClass {
    val mix = system.id.hashCode().toLong() * 6364136223846793005L + seed * 1442695040888963407L
    val roll = (((mix ushr 19) and 0x3FFL).toInt()) % 100
    return when {
        roll < 2 -> GalaxyStarClass.BLACK_HOLE
        roll < 5 -> GalaxyStarClass.PULSAR
        roll < 9 -> GalaxyStarClass.BINARY
        roll < 13 -> GalaxyStarClass.O
        roll < 22 -> GalaxyStarClass.B
        roll < 36 -> GalaxyStarClass.A
        roll < 48 -> GalaxyStarClass.F
        roll < 64 -> GalaxyStarClass.G
        roll < 78 -> GalaxyStarClass.K
        else -> GalaxyStarClass.M
    }
}

/** Разбор запроса координат вида `12.4, -8.1`. */
private fun parseGalaxyCoords(raw: String): Pair<Double, Double>? {
    val match = galaxyCoordRegex.matchEntire(raw) ?: return null
    val gx = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
    val gy = match.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
    return gx to gy
}

/**
 * [V55/V64e] Органический замкнутый Bezier-контур зоны влияния (Catmull-Rom → cubicTo):
 * плавные C¹-кривые без резких треугольных полигонов и углов.
 * Переиспользует [outPath] (`reset()`), чтобы не аллоцировать `Path` на каждый кадр.
 */
private fun buildOrganicZonePath(
    center: Offset,
    baseRadius: Float,
    seed: Float,
    segments: Int = 18,
    outPath: Path = Path(),
): Path {
    val n = segments.coerceAtLeast(10)
    val step = (2.0 * PI / n).toFloat()
    fun ptX(idx: Int): Float {
        val theta = step * ((idx % n + n) % n)
        val wave = 1f +
            0.042f * sin(theta * 2f + seed) +
            0.024f * cos(theta * 3f - seed * 1.3f)
        return center.x + cos(theta) * baseRadius * wave
    }
    fun ptY(idx: Int): Float {
        val theta = step * ((idx % n + n) % n)
        val wave = 1f +
            0.042f * sin(theta * 2f + seed) +
            0.024f * cos(theta * 3f - seed * 1.3f)
        return center.y + sin(theta) * baseRadius * wave
    }
    outPath.reset()
    outPath.moveTo(ptX(0), ptY(0))
    for (i in 0 until n) {
        val p0x = ptX(i - 1)
        val p0y = ptY(i - 1)
        val p1x = ptX(i)
        val p1y = ptY(i)
        val p2x = ptX(i + 1)
        val p2y = ptY(i + 1)
        val p3x = ptX(i + 2)
        val p3y = ptY(i + 2)
        val c1x = p1x + (p2x - p0x) / 6f
        val c1y = p1y + (p2y - p0y) / 6f
        val c2x = p2x - (p3x - p1x) / 6f
        val c2y = p2y - (p3y - p1y) / 6f
        outPath.cubicTo(c1x, c1y, c2x, c2y, p2x, p2y)
    }
    outPath.close()
    return outPath
}

/**
 * [V46] Светящийся звёздный узел галактики в стиле Visor HUD v2.2:
 * радиальный ореол по спектральному классу, горячее ядро, лёгкие лучи и
 * 1–2 тонких эллиптических орбитальных колечка вокруг узла.
 */
private fun DrawScope.drawSpectralStar(
    center: Offset,
    starClass: GalaxyStarClass,
    lod: GalaxyLod,
    ownerColor: Color,
    hasOwnColony: Boolean,
    selected: Boolean,
    isHome: Boolean,
    /** [V44] Масштаб узлов из `HUD & 3D TUNER`. */
    nodeScale: Float = 1f,
    /** [V44] Прозрачность контуров системы из `HUD & 3D TUNER`. */
    borderAlpha: Float = 1f,
    /** Детерминированный угол наклона орбитальных колечек. */
    tiltSeed: Float = 0f,
    /** [V47] `1f` — внешняя звезда с усиленным свечением и кольцами. */
    outerBoost: Float = 0f,
) {
    val scale = when (lod) {
        GalaxyLod.FAR -> 0.86f
        GalaxyLod.MID -> 1.04f
        GalaxyLod.NEAR -> 1.24f
    } * nodeScale.coerceIn(0.4f, 2.4f)
    // [V57] Выразительные звёздные узлы в dp (не в сырых пикселях):
    // яркое белое ядро 4–5 dp + многослойная радиальная корона 18–26 dp + двойные эллиптические орбиты.
    val coreR = (starClass.coreRadius.coerceIn(3.8f, 5.0f).dp.toPx()) * scale
    val haloR = (starClass.haloRadius.coerceIn(11f, 16f) * 1.45f).dp.toPx() * scale * (1.0f + 0.14f * outerBoost)
    val ringAlpha = borderAlpha.coerceIn(0f, 1f)
    val tiltDeg = -22f + ((tiltSeed % 44f) + 44f) % 44f

    val isWarmStar = starClass == GalaxyStarClass.G ||
        starClass == GalaxyStarClass.K ||
        starClass == GalaxyStarClass.M ||
        isHome
    val warmTint = if (isWarmStar) Color(0xFFFFDE8A) else Color(0xFF7DD3FC)
    val outerTint = if (isWarmStar) Color(0xFFF59E0B) else Color(0xFF22D3EE)

    // [V57] Многослойная мягкая звёздная корона (18–26 dp):
    // дальняя дымка + средняя спектральная корона + горячее белое ядро.
    val wideCoronaR = haloR * (1.28f + 0.16f * outerBoost + if (isHome) 0.14f else 0f)
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to outerTint.copy(alpha = (0.34f + 0.10f * outerBoost + if (isHome) 0.08f else 0f).coerceAtMost(0.56f)),
                0.42f to outerTint.copy(alpha = 0.12f + 0.04f * outerBoost),
                1.0f to Color.Transparent,
            ),
            center = center,
            radius = wideCoronaR,
        ),
        radius = wideCoronaR,
        center = center,
    )

    // Средний спектральный ореол звезды.
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.96f),
                0.22f to warmTint.copy(alpha = (0.62f + 0.12f * outerBoost).coerceAtMost(0.90f)),
                0.56f to outerTint.copy(alpha = 0.22f + 0.08f * outerBoost),
                1.0f to Color.Transparent,
            ),
            center = center,
            radius = haloR,
        ),
        radius = haloR,
        center = center,
    )

    // Внутренняя горячая корона.
    if (starClass != GalaxyStarClass.BLACK_HOLE) {
        val innerCoronaR = haloR * (0.64f + if (isHome) 0.10f else 0f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.White,
                    0.34f to warmTint.copy(alpha = 0.68f),
                    0.72f to outerTint.copy(alpha = 0.18f),
                    1.0f to Color.Transparent,
                ),
                center = center,
                radius = innerCoronaR,
            ),
            radius = innerCoronaR,
            center = center,
        )
    }

    // [V57] Чёткие двойные тонкие эллиптические орбиты вокруг каждой звезды.
    val orbitColor = if (hasOwnColony || selected) ownerColor else if (isWarmStar) Color(0xFFFFDFA0) else Color(0xFF7DD3FC)
    if (ringAlpha > 0.02f) {
        val rx1 = (coreR * 2.55f).coerceAtLeast(11.dp.toPx() * scale)
        val ry1 = rx1 * 0.42f
        withTransform({ rotate(degrees = tiltDeg, pivot = center) }) {
            drawOval(
                color = orbitColor.copy(
                    alpha = ((if (lod == GalaxyLod.FAR) 0.50f else 0.72f) * ringAlpha)
                        .times(1f + 0.22f * outerBoost)
                        .coerceAtMost(0.88f),
                ),
                topLeft = Offset(center.x - rx1, center.y - ry1),
                size = Size(rx1 * 2f, ry1 * 2f),
                style = Stroke(width = 0.95.dp.toPx()),
            )
        }
        val rx2 = rx1 * 1.42f
        val ry2 = rx2 * 0.40f
        withTransform({ rotate(degrees = tiltDeg + 14f, pivot = center) }) {
            drawOval(
                color = orbitColor.copy(
                    alpha = ((if (lod == GalaxyLod.FAR) 0.34f else 0.50f) * ringAlpha)
                        .times(1f + 0.20f * outerBoost)
                        .coerceAtMost(0.76f),
                ),
                topLeft = Offset(center.x - rx2, center.y - ry2),
                size = Size(rx2 * 2f, ry2 * 2f),
                style = Stroke(width = 0.75.dp.toPx()),
            )
        }
    }

    // Тонкие 4-лучевые блики для яркого ощущения звезды.
    if (starClass != GalaxyStarClass.BLACK_HOLE) {
        val ray = haloR * (if (lod == GalaxyLod.FAR) 0.52f else 0.70f)
        val rayColor = Color.White.copy(alpha = 0.42f)
        drawLine(rayColor, Offset(center.x - ray, center.y), Offset(center.x + ray, center.y), strokeWidth = 0.85.dp.toPx())
        drawLine(rayColor, Offset(center.x, center.y - ray * 0.72f), Offset(center.x, center.y + ray * 0.72f), strokeWidth = 0.85.dp.toPx())
    }

    when (starClass) {
        GalaxyStarClass.BINARY -> {
            val dx = haloR * 0.30f
            drawCircle(starClass.core, radius = coreR * 0.66f, center = Offset(center.x - dx, center.y - dx * 0.35f))
            drawCircle(Color.White.copy(alpha = 0.9f), radius = coreR * 0.32f, center = Offset(center.x - dx, center.y - dx * 0.35f))
            drawCircle(starClass.core.copy(alpha = 0.88f), radius = coreR * 0.52f, center = Offset(center.x + dx, center.y + dx * 0.35f))
        }

        GalaxyStarClass.PULSAR -> {
            val beam = haloR * 1.25f
            drawLine(starClass.halo.copy(alpha = 0.55f), Offset(center.x - beam, center.y), Offset(center.x + beam, center.y), strokeWidth = 1.2f)
            drawLine(starClass.halo.copy(alpha = 0.35f), Offset(center.x, center.y - beam), Offset(center.x, center.y + beam), strokeWidth = 1.2f)
            drawCircle(starClass.core, radius = coreR * 0.82f, center = center)
            drawCircle(Color.White, radius = coreR * 0.42f, center = center)
        }

        GalaxyStarClass.BLACK_HOLE -> {
            drawCircle(starClass.halo.copy(alpha = 0.65f), radius = coreR * 1.65f, center = center, style = Stroke(1.6f))
            drawCircle(Color(0xFF02040A), radius = coreR * 1.05f, center = center)
        }

        else -> {
            val rCore = if (lod == GalaxyLod.FAR) coreR * 0.72f else coreR
            drawCircle(starClass.core, radius = rCore, center = center)
            drawCircle(Color.White.copy(alpha = 0.92f), radius = rCore * 0.48f, center = center)
        }
    }

    if (hasOwnColony && ringAlpha > 0.02f) {
        drawCircle(color = ownerColor.copy(alpha = 0.68f * ringAlpha), radius = coreR + 4.5f, center = center, style = Stroke(1.1f))
    }
    if (isHome && ringAlpha > 0.02f) {
        drawCircle(color = ownerColor.copy(alpha = 0.48f * ringAlpha), radius = coreR + 8f, center = center, style = Stroke(1.2f))
    }
    if (selected && ringAlpha > 0.02f) {
        drawCircle(color = ownerColor.copy(alpha = 0.88f * ringAlpha), radius = coreR + 12f, center = center, style = Stroke(1.3f))
    }
}

/**
 * Мостик от HUD v2.1 к внутренним органам карты Галактики.
 * HUD рисует кнопки, а жесты (перебор домашних систем, поиск, закладки)
 * остаются внутри [GalaxyMapLayer].
 */
class GalaxyMapActions {
    internal var cycleHomeAction: (() -> Unit)? = null
    internal var openSearchAction: (() -> Unit)? = null
    internal var openBookmarksAction: (() -> Unit)? = null
    internal var openColoniesAction: (() -> Unit)? = null
    /** [V64e] Направление от центра вьюпорта к домашней системе в градусах Canvas (`null`, когда камера на ней). */
    internal var homeDirectionDeg: Float? by mutableStateOf(null)
    /** [V64i] Измеренный экранный прямоугольник верхнего левого стека HUD на Галактике (root px). */
    internal var topStartHudBoundsPx: Rect? by mutableStateOf(null)
    /** [V64i] Измеренный экранный прямоугольник баннера `ПРОЛОГ · X/7` на Галактике (root px, `null` когда скрыт). */
    internal var prologueChipBoundsPx: Rect? by mutableStateOf(null)

    /** Перебор домашней системы и своих колоний, как у прежней кнопки `ДОМ`. */
    fun cycleHome() {
        cycleHomeAction?.invoke()
    }

    /** Открыть/закрыть панель поиска систем. */
    fun openSearch() {
        openSearchAction?.invoke()
    }

    /** Открыть панель закладок. */
    fun openBookmarks() {
        openBookmarksAction?.invoke()
    }

    /** [V27-12] Открыть список своих колоний с быстрым переходом. */
    fun openColonies() {
        openColoniesAction?.invoke()
    }
}

/**
 * [V33-05] Мягкие границы панорамирования карты «Галактика».
 *
 * Карта занимает 0.72 ширины и 0.48 высоты экрана, поэтому центр обзора
 * можно смещать только на долю её экранного размера. Так карта не уводится
 * в пустоту, а крайние системы остаются в безопасной зоне между кнопкой
 * `ДОМ` и блоком `ФЛОТ НОСИТЕЛЬ` / `ЛОГ` в правом нижнем углу.
 *
 * Возвращает максимальные `|pan|` по осям в пикселях.
 */
/**
 * [V57] Мягкие границы панорамирования карты «Галактика»: не дают увести ВЕСЬ
 * кластер систем за пределы экрана, но позволяют свободно двигать `SOL` и все
 * крайние системы внутри `galaxySafeRect` и не блокируют pinch-zoom.
 */
private fun galaxyPanLimits(
    w: Float,
    h: Float,
    zoom: Float,
    maxScale: Float = GALAXY_MAX_SCALE,
): Pair<Float, Float> {
    if (w <= 1f || h <= 1f || !zoom.isFinite()) return 0f to 0f
    val safeZoom = zoom.coerceIn(GALAXY_MIN_SCALE, maxScale)
    val halfClusterW = w * (0.5f - GALAXY_CLUSTER_PAD) * safeZoom
    val halfClusterH = h * (0.5f - GALAXY_CLUSTER_PAD) * safeZoom
    val maxX = (w * 0.36f + halfClusterW * 0.68f).coerceAtLeast(w * 0.30f)
    val maxY = (h * 0.36f + halfClusterH * 0.68f).coerceAtLeast(h * 0.30f)
    return maxX to maxY
}

/**
 * [V64i] Безопасный расчёт экранного центра краевого указателя домашней системы (`XX.X св.г`)
 * на карте Галактики.
 *
 * Пересекает луч от центра безопасного вьюпорта к дому с рамкой `[minX..maxX] × [minY..maxY]`
 * и мягко отводит пилюлю по `Y` ниже верхнего левого стека HUD (вкладки, легенда и активный
 * баннер `ПРОЛОГ · X/7 · НАГРАДА`), не затрагивая `galaxySafeRect`, сетку `A1..P24`,
 * дуги `CargoAutoRoute` и стрелку на кнопке `ДОМ`.
 */
internal fun resolveGalaxyCompassCenterPx(
    centerX: Float,
    centerY: Float,
    dx: Float,
    dy: Float,
    minX: Float,
    maxX: Float,
    minY: Float,
    maxY: Float,
    halfPillWPx: Float,
    halfPillHPx: Float,
    clearancePx: Float,
    rampPx: Float,
    topLeftObstacle: Rect?,
): Offset {
    val safeMinX = minX.coerceAtMost(maxX)
    val safeMaxX = maxX.coerceAtLeast(safeMinX)
    val safeMinY = minY.coerceAtMost(maxY)
    val safeMaxY = maxY.coerceAtLeast(safeMinY)

    val tx = when {
        dx > 0.01f -> ((safeMaxX - centerX).coerceAtLeast(0f)) / dx
        dx < -0.01f -> ((centerX - safeMinX).coerceAtLeast(0f)) / -dx
        else -> Float.MAX_VALUE
    }
    val ty = when {
        dy > 0.01f -> ((safeMaxY - centerY).coerceAtLeast(0f)) / dy
        dy < -0.01f -> ((centerY - safeMinY).coerceAtLeast(0f)) / -dy
        else -> Float.MAX_VALUE
    }
    val t = minOf(tx, ty, 1f)
    val rawX = (centerX + dx * t).coerceIn(safeMinX, safeMaxX)
    var resolvedY = (centerY + dy * t).coerceIn(safeMinY, safeMaxY)

    if (topLeftObstacle != null && topLeftObstacle.width > 0f && topLeftObstacle.height > 0f) {
        val cutRight = topLeftObstacle.right + clearancePx + halfPillWPx
        val cutBottom = (topLeftObstacle.bottom + clearancePx + halfPillHPx)
            .coerceIn(safeMinY, safeMaxY)
        if (rawX <= cutRight) {
            resolvedY = maxOf(resolvedY, cutBottom)
        } else if (rampPx > 0.01f && rawX < cutRight + rampPx) {
            val tRamp = ((rawX - cutRight) / rampPx).coerceIn(0f, 1f)
            val minAllowedY = cutBottom + (safeMinY - cutBottom) * tRamp
            resolvedY = maxOf(resolvedY, minAllowedY)
        }
    }
    return Offset(rawX, resolvedY.coerceIn(safeMinY, safeMaxY))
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
    /** [V24-20] DEV-демо 300 систем: компактная телеметрия поверх карты. */
    demoMode: Boolean = false,
    demoTotal: Int = 0,
    /** Фильтры слоёв карты: состояние живёт в HUD экрана «Галактика». */
    showCosmos: Boolean = true,
    showAlliances: Boolean = true,
    showActivity: Boolean = true,
    /** Действия карты для HUD: `ДОМ`, поиск, закладки. */
    actions: GalaxyMapActions? = null,
    /** [V51] Текущий масштаб HUD: верхний бар и док растут вместе с ним. */
    hudScale: Float = 1f,
    /** [V55] Отключает жесты карты, когда поверх открыта модалка (`ECHO`, `ИМПЕРИЯ` и др.). */
    gesturesEnabled: Boolean = true,
) {
    // Камера: панорамирование и зум по всей рабочей области экрана.
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoomScale by remember { mutableStateOf(1f) }
    val galaxyScope = rememberCoroutineScope()
    var cameraAnimJob by remember { mutableStateOf<Job?>(null) }
    // Навигация: поиск, закладки, перебор домашней системы и колоний.
    var navTab by remember { mutableStateOf(GalaxyNavTab.SEARCH) }
    var navOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var bookmarks by remember { mutableStateOf(emptyList<String>()) }
    var homeCycle by remember { mutableStateOf(0) }
    // [V24-20] Живой счётчик кадров для строки телеметрии демо-режима.
    var demoFps by remember { mutableIntStateOf(0) }

    val currentOnCoordsChange by rememberUpdatedState(onViewportCoordsChange)
    val currentOnSystem by rememberUpdatedState(onSystem)
    val currentOnCitadel by rememberUpdatedState(onCitadel)
    val currentGesturesEnabled by rememberUpdatedState(gesturesEnabled)
    val maxGalaxyScale = if (demoMode) GALAXY_DEMO_MAX_SCALE else GALAXY_MAX_SCALE
    // [V57] Автоматически закрываем левую панель навигации при открытии любой модалки.
    LaunchedEffect(gesturesEnabled) {
        if (!gesturesEnabled) navOpen = false
    }
    // [V44] Экран Галактики читает масштабы из `HUD & 3D TUNER`.
    val tuner = com.voidalliances.app.ui.hud.LocalHudTuner.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val safeHudScale = hudScale.coerceIn(0.80f, 1.30f)

    /**
     * [V55] Безопасная область карты в реальных пикселях HUD (`h / 640 * safeHudScale`):
     * между верхним баром/вкладками и нижним доком. Едина для проекции, тапов и клампа.
     */
    fun galaxySafeRect(w: Float, h: Float): Rect {
        if (w <= 1f || h <= 1f) return Rect(0f, 0f, w.coerceAtLeast(1f), h.coerceAtLeast(1f))
        val hudPx = (h / 640f) * safeHudScale
        val topHudDp = (tuner.topMarginDp +
            maxOf(tuner.topBarHeightDp, tuner.resTrapezoidHeightDp, tuner.topButtonsSizeDp) +
            38f + (tuner.galaxyTabsTopOffsetDp + tuner.galaxyTabsOffsetY).coerceAtLeast(0f))
            .coerceIn(72f, 220f)
        val bottomHudDp = (tuner.bottomMarginDp +
            maxOf(tuner.dockHeightDp, tuner.dockOrbSizeDp + 24f) + 12f)
            .coerceIn(68f, 220f)
        val sidePx = (tuner.safeLeftDp.coerceAtLeast(GALAXY_SAFE_SIDE_DP.toFloat()) * hudPx)
            .coerceAtMost(w * 0.16f)
        val left = sidePx
        val right = (w - sidePx).coerceAtLeast(left + 1f)
        val top = (topHudDp * hudPx).coerceIn(0f, h * 0.38f)
        val bottom = (h - bottomHudDp * hudPx).coerceIn(top + 1f, h)
        return Rect(left, top, right, bottom)
    }

    /** [V57] Мягкий кламп `pan`: не даёт увести весь кластер за экран, не блокируя pan/zoom. */
    fun clampGalaxyPan(rawPan: Offset, w: Float, h: Float, zoom: Float): Offset {
        if (w <= 1f || h <= 1f || !rawPan.x.isFinite() || !rawPan.y.isFinite()) return Offset.Zero
        val view = galaxySafeRect(w, h)
        val (maxPanX, maxPanY) = galaxyPanLimits(view.width, view.height, zoom, maxGalaxyScale)
        return Offset(
            x = rawPan.x.coerceIn(-maxPanX, maxPanX),
            y = rawPan.y.coerceIn(-maxPanY, maxPanY),
        )
    }

    // [V27-06] Рамка карты считается только по валидным координатам. Раньше
    // одна система с `NaN` в `x/y` делала `bounds` нечисловым: все проекции
    // становились `NaN`, и первый вход на «Галактику» показывал пустое звёздное
    // поле без систем (повторный вход пересобирал камеру и всё появлялось).
    val bounds = remember(state.systems) {
        val valid = state.systems.filter { it.x.isFinite() && it.y.isFinite() }
        if (valid.isEmpty()) {
            doubleArrayOf(-30.0, 30.0, -30.0, 30.0)
        } else {
            val rawMinX = valid.minOf { it.x }
            val rawMaxX = valid.maxOf { it.x }
            val rawMinY = valid.minOf { it.y }
            val rawMaxY = valid.maxOf { it.y }
            val cx = (rawMinX + rawMaxX) * 0.5
            val cy = (rawMinY + rawMaxY) * 0.5
            val halfSpanX = ((rawMaxX - rawMinX) * 0.5).coerceAtLeast(10.0)
            val halfSpanY = ((rawMaxY - rawMinY) * 0.5).coerceAtLeast(10.0)
            if (!cx.isFinite() || !cy.isFinite() || !halfSpanX.isFinite() || !halfSpanY.isFinite()) {
                doubleArrayOf(-30.0, 30.0, -30.0, 30.0)
            } else {
                doubleArrayOf(cx - halfSpanX, cx + halfSpanX, cy - halfSpanY, cy + halfSpanY)
            }
        }
    }

    // Индексы по системам: один проход вместо фильтров на каждую звезду.
    val systemsById = remember(state.systems) { state.systems.associateBy { it.id } }
    val planetsBySystem = remember(state.planets) { state.planets.groupBy { it.systemId } }
    val anomaliesBySystem = remember(state.anomalies) { state.anomalies.groupBy { it.systemId } }
    val raidsBySystem = remember(state.activeRaids) { state.activeRaids.groupBy { it.targetSystemId } }
    val ownSystemIds = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.map { it.systemId }.toSet()
    }
    val starClasses = remember(state.systems, state.worldSeed) {
        state.systems.associate { it.id to galaxyStarClass(it, state.worldSeed) }
    }
    val allianceTagBySystem = remember(state.alliances, state.planets) {
        val memberTag = HashMap<String, String>()
        state.alliances.forEach { alliance ->
            val tag = alliance.tag.ifBlank { alliance.name }
            alliance.members.forEach { member -> if (member.playerId.isNotBlank()) memberTag[member.playerId] = tag }
        }
        val result = HashMap<String, String>()
        state.planets.forEach { planet ->
            val owner = planet.ownerId ?: return@forEach
            val tag = memberTag[owner] ?: return@forEach
            if (result[planet.systemId] == null) result[planet.systemId] = tag
        }
        result
    }
    val allianceZones = remember(state.alliances, state.planets, state.systems, state.player.id) {
        val byId = state.systems.associateBy { it.id }
        state.alliances.mapNotNull { alliance ->
            val memberIds = alliance.members.map { it.playerId }.toSet()
            val owned = state.planets
                .filter { it.ownerId != null && it.ownerId in memberIds }
                .mapNotNull { byId[it.systemId] }
                .distinctBy { it.id }
            if (owned.isEmpty()) return@mapNotNull null
            val gx = owned.map { it.x }.average()
            val gy = owned.map { it.y }.average()
            val radius = owned.maxOf { hypot(it.x - gx, it.y - gy) }.coerceAtLeast(5.0)
            GalaxyAllianceZone(
                tag = alliance.tag.ifBlank { alliance.name },
                gx = gx,
                gy = gy,
                radius = radius * 1.4,
                own = state.player.id in memberIds,
            )
        }
    }

    val homeSystemId = remember(state.planets, state.systems) {
        state.homeSystemIdOf(state.player.id)
            ?: state.planets.firstOrNull { it.ownerId == state.player.id }?.systemId
            ?: state.systems.firstOrNull()?.id
    }
    val homeTargets = remember(homeSystemId, ownSystemIds) {
        (listOfNotNull(homeSystemId) + ownSystemIds).distinct()
    }

    // Порядок подписей: важные системы ставятся первыми, чтобы в плотном
    // кластере их не вытеснили случайные соседи.
    val labelOrder = remember(state.systems, ownSystemIds, homeSystemId, selectedSystemId, bookmarks) {
        state.systems.sortedWith(
            compareBy<StarSystem> {
                when {
                    it.id == selectedSystemId -> 0
                    it.id == homeSystemId -> 1
                    it.id in ownSystemIds -> 2
                    it.id in bookmarks -> 3
                    else -> 4
                }
            }.thenBy { it.id },
        )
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

    val alliedMemberIds = remember(state.alliances, state.player.id) {
        state.alliances
            .firstOrNull { alliance -> alliance.members.any { it.playerId == state.player.id } }
            ?.members
            ?.map { it.playerId }
            ?.filter { it != state.player.id }
            ?.toSet()
            .orEmpty()
    }
    val allianceCoveredSystemIds = remember(state.alliances, state.planets) {
        val memberIds = state.alliances.flatMap { it.members }.map { it.playerId }.toSet()
        state.planets
            .filter { it.ownerId != null && it.ownerId in memberIds }
            .map { it.systemId }
            .toSet()
    }
    val systemColors = remember(state.systems, state.planets, state.player, alliedMemberIds, accent) {
        state.systems.associate { s ->
            val sysPlanets = state.planets.filter { it.systemId == s.id }
            val color = when {
                sysPlanets.any { it.ownerId == state.player.id } -> accent
                sysPlanets.any { it.ownerId != null && it.ownerId in alliedMemberIds } -> VisorColors.VesperaAccent
                // [V64e] Нейтральные NPC-аванпосты (`npc_kepler` и т.п.) не красятся как чужая фракция.
                sysPlanets.any { isRealFactionPlanet(it) } -> VisorColors.RivalAccent
                else -> VisorColors.TextDim
            }
            s.id to color
        }
    }

    // [V64e] Предвычисленная радиальная мини-телеметрия по системам (0 аллокаций в кадре).
    val systemTelemetryById = remember(
        state.systems,
        planetsBySystem,
        anomaliesBySystem,
        raidsBySystem,
        state.flagshipLoads,
        state.player.id,
        now,
    ) {
        state.systems.associate { s ->
            val sysPlanets = planetsBySystem[s.id].orEmpty()
            var ownCount = 0
            var rivalCount = 0
            var stationedCombat = 0
            var hasCarrier = false
            sysPlanets.forEach { planet ->
                when {
                    planet.ownerId == state.player.id -> {
                        ownCount++
                        planet.stationedFleet.forEach { (ship, count) ->
                            if (count > 0 && ship.hull != ShipClass.CARGO) {
                                stationedCombat += count
                                if (ship.hull == ShipClass.CARRIER) hasCarrier = true
                            }
                        }
                    }
                    isRealFactionPlanet(planet) -> rivalCount++
                }
            }
            val activeAnomalies = anomaliesBySystem[s.id].orEmpty().count { it.isActiveAt(now) }
            val incomingRaid = raidsBySystem[s.id].orEmpty().any { it.arrivesAt > now }
            s.id to GalaxySystemTelemetry(
                totalPlanets = sysPlanets.size,
                ownPlanets = ownCount,
                rivalPlanets = rivalCount,
                stationedCombatShips = stationedCombat,
                hasCarrier = hasCarrier,
                activeAnomalies = activeAnomalies,
                hasIncomingRaid = incomingRaid,
            )
        }
    }

    // Сектора галактики: постоянная сетка, по которой видно разные районы карты.
    val sectors = remember(bounds) {
        buildList {
            for (row in 0 until GALAXY_SECTOR_ROWS) {
                for (col in 0 until GALAXY_SECTOR_COLS) {
                    val gx = bounds[0] + (col + 0.5) / GALAXY_SECTOR_COLS * (bounds[1] - bounds[0])
                    val gy = bounds[2] + (row + 0.5) / GALAXY_SECTOR_ROWS * (bounds[3] - bounds[2])
                    val letter = 'A' + row * GALAXY_SECTOR_COLS + col
                    add(GalaxySector(label = "СЕКТОР $letter", gx = gx, gy = gy))
                }
            }
        }
    }

    // [V64e] Многослойные космические туманности в холодной научной палитре Starlight.
    // Все радиальные кисти кэшируются единичным радиусом и масштабируются через `withTransform`
    // (0 аллокаций Brush/Shader на кадр).
    val nebulaPalette = remember {
        listOf(
            Color(0xFF154374), // глубокий кобальт
            Color(0xFF135578), // холодный циан-морской
            Color(0xFF282B6B), // космический индиго
            Color(0xFF0E4B66), // научный бирюзово-синий
            Color(0xFF1E3766), // сумеречный стальной
        )
    }
    val nebulaOuterBrushes = remember(nebulaPalette) {
        nebulaPalette.map { col ->
            Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to col.copy(alpha = 0.105f),
                    0.38f to col.copy(alpha = 0.052f),
                    0.72f to col.copy(alpha = 0.016f),
                    1.0f to Color.Transparent,
                ),
                center = Offset.Zero,
                radius = 1f,
            )
        }
    }
    val nebulaMidBrushes = remember(nebulaPalette) {
        nebulaPalette.map { col ->
            Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to col.copy(alpha = 0.145f),
                    0.36f to col.copy(alpha = 0.068f),
                    0.74f to col.copy(alpha = 0.014f),
                    1.0f to Color.Transparent,
                ),
                center = Offset.Zero,
                radius = 1f,
            )
        }
    }
    val nebulaCoreBrushes = remember {
        listOf(
            Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF38BDF8).copy(alpha = 0.075f),
                    0.50f to Color(0xFF38BDF8).copy(alpha = 0.022f),
                    1.0f to Color.Transparent,
                ),
                center = Offset.Zero,
                radius = 1f,
            ),
            Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF818CF8).copy(alpha = 0.068f),
                    0.50f to Color(0xFF818CF8).copy(alpha = 0.020f),
                    1.0f to Color.Transparent,
                ),
                center = Offset.Zero,
                radius = 1f,
            ),
        )
    }
    val diagBandBrushes = remember {
        listOf(
            Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF123B62).copy(alpha = 0.135f),
                    0.46f to Color(0xFF123B62).copy(alpha = 0.052f),
                    0.82f to Color.Transparent,
                    1.0f to Color.Transparent,
                ),
                center = Offset.Zero,
                radius = 1f,
            ),
            Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF1F275C).copy(alpha = 0.115f),
                    0.48f to Color(0xFF1F275C).copy(alpha = 0.042f),
                    0.84f to Color.Transparent,
                    1.0f to Color.Transparent,
                ),
                center = Offset.Zero,
                radius = 1f,
            ),
            Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF0E425C).copy(alpha = 0.120f),
                    0.45f to Color(0xFF0E425C).copy(alpha = 0.045f),
                    0.82f to Color.Transparent,
                    1.0f to Color.Transparent,
                ),
                center = Offset.Zero,
                radius = 1f,
            ),
        )
    }
    val territoryCloudBrushOwn = remember(accent) {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to accent.copy(alpha = 0.22f),
                0.48f to accent.copy(alpha = 0.10f),
                0.82f to accent.copy(alpha = 0.032f),
                1.0f to Color.Transparent,
            ),
            center = Offset.Zero,
            radius = 1f,
        )
    }
    val territoryCloudBrushAlly = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to VisorColors.VesperaAccent.copy(alpha = 0.20f),
                0.48f to VisorColors.VesperaAccent.copy(alpha = 0.09f),
                0.82f to VisorColors.VesperaAccent.copy(alpha = 0.028f),
                1.0f to Color.Transparent,
            ),
            center = Offset.Zero,
            radius = 1f,
        )
    }
    val territoryCloudBrushRival = remember {
        Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to VisorColors.RivalAccent.copy(alpha = 0.20f),
                0.48f to VisorColors.RivalAccent.copy(alpha = 0.09f),
                0.82f to VisorColors.RivalAccent.copy(alpha = 0.028f),
                1.0f to Color.Transparent,
            ),
            center = Offset.Zero,
            radius = 1f,
        )
    }
    val reusableZonePath = remember { Path() }
    val reusableArcPath = remember { Path() }
    val reusableShapePath = remember { Path() }
    val compassArrowPath = remember { Path() }
    val sectorLabelBaseStyle = remember {
        VisorType.micro.copy(
            fontSize = 7.5.sp,
            lineHeight = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.35.sp,
            color = VisorColors.TextSecondary,
        )
    }
    val nebulaField = remember(bounds) {
        val rng = java.util.Random(77)
        buildList {
            // Мягкие локальные рукава вдоль диагонали (нижний-левый -> верхний-правый).
            val armCenters = listOf(
                0.12f to 0.80f,
                0.24f to 0.68f,
                0.38f to 0.57f,
                0.53f to 0.47f,
                0.68f to 0.38f,
                0.80f to 0.29f,
                0.91f to 0.20f,
            )
            armCenters.forEachIndexed { idx, (ax, ay) ->
                add(
                    GalaxyNebula(
                        nx = ax + (rng.nextFloat() - 0.5f) * 0.06f,
                        ny = ay + (rng.nextFloat() - 0.5f) * 0.06f,
                        radius = 0.23f + rng.nextFloat() * 0.14f,
                        paletteIdx = idx % 5,
                        depth = 0.15f + (idx % 3) * 0.07f,
                        aspect = 1.32f + (idx % 3) * 0.14f,
                        angleDeg = -28f + (idx % 4) * 9f,
                    ),
                )
            }
            // Несколько тонких удалённых пятен глубокого космоса.
            repeat(7) { idx ->
                add(
                    GalaxyNebula(
                        nx = rng.nextFloat(),
                        ny = rng.nextFloat(),
                        radius = 0.16f + rng.nextFloat() * 0.14f,
                        paletteIdx = rng.nextInt(5),
                        depth = 0.09f + rng.nextFloat() * 0.16f,
                        aspect = 1.18f + rng.nextFloat() * 0.35f,
                        angleDeg = -45f + idx * 18f,
                    ),
                )
            }
        }
    }
    val parallaxStars = remember {
        val rng = java.util.Random(91)
        val depths = floatArrayOf(0.16f, 0.36f, 0.62f)
        List(300) {
            GalaxyDust(
                nx = rng.nextFloat(),
                ny = rng.nextFloat(),
                radius = 0.5f + rng.nextFloat() * 1.1f,
                alpha = 0.10f + rng.nextFloat() * 0.42f,
                depth = depths[rng.nextInt(depths.size)],
            )
        }
    }

    /** Экранная позиция мировых координат в текущей камере. */
    fun projectPoint(gx: Double, gy: Double, w: Float, h: Float, zoom: Float, pan: Offset): Offset {
        val view = galaxySafeRect(w, h)
        val nx = ((gx - bounds[0]) / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
        val ny = ((gy - bounds[2]) / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
        val padX = view.width * GALAXY_CLUSTER_PAD
        val padY = view.height * GALAXY_CLUSTER_PAD
        val baseX = view.left + padX + nx.toFloat() * (view.width - 2f * padX)
        val baseY = view.top + padY + ny.toFloat() * (view.height - 2f * padY)
        val cx = view.left + view.width * 0.5f
        val cy = view.top + view.height * 0.5f
        return Offset(
            x = cx + (baseX - cx) * zoom + pan.x,
            y = cy + (baseY - cy) * zoom + pan.y,
        )
    }

    fun projectSystem(system: StarSystem, w: Float, h: Float, zoom: Float, pan: Offset): Offset =
        projectPoint(system.x, system.y, w, h, zoom, pan)

    // [V62e-4c] Все активные межзвёздные миссии игрока: атаки цитаделей,
    // переброски, транспорт, разведка, колонизация, рейды и возвраты.
    val galaxyMissionRoutes = remember(
        state.fleets,
        state.planets,
        state.systems,
        state.pirateCitadels,
        state.player.id,
    ) {
        state.fleets.mapNotNull { mission ->
            if (mission.ownerId != state.player.id) return@mapNotNull null
            val originPlanet = state.planet(mission.originPlanetId) ?: return@mapNotNull null
            val originSys = state.system(originPlanet.systemId) ?: return@mapNotNull null
            val citadel = mission.targetCitadelId?.let { id ->
                state.pirateCitadels.firstOrNull { it.id == id }
            }
            val targetGx: Double
            val targetGy: Double
            if (citadel != null) {
                targetGx = citadel.gx
                targetGy = citadel.gy
            } else {
                val targetSysId = mission.targetPlanetId?.let { state.planet(it)?.systemId }
                    ?: mission.targetAnomalyId?.let { state.anomaly(it)?.systemId }
                    ?: mission.targetSystemId
                val targetSys = targetSysId?.let { state.system(it) } ?: return@mapNotNull null
                if (targetSys.id == originSys.id) return@mapNotNull null
                targetGx = targetSys.x
                targetGy = targetSys.y
            }
            val returning = mission.status == MissionStatus.RETURNING
            val startGx = if (returning) targetGx else originSys.x
            val startGy = if (returning) targetGy else originSys.y
            val endGx = if (returning) originSys.x else targetGx
            val endGy = if (returning) originSys.y else targetGy
            GalaxyMissionRoute(
                mission = mission,
                startGx = startGx,
                startGy = startGy,
                endGx = endGx,
                endGy = endGy,
                citadelTarget = citadel != null || mission.targetCitadelId != null,
            )
        }
    }

    // [V63k] Активные межзвёздные авто-маршруты снабжения (CargoAutoRoute).
    val galaxyCargoRoutes = remember(state.player.cargoAutoRoutes, state.planets, systemsById) {
        val planetsById = state.planets.associateBy { it.id }
        state.player.cargoAutoRoutes
            .filter { it.enabled && it.pausedReason == null }
            .mapNotNull { route ->
                val fromSysId = planetsById[route.fromPlanetId]?.systemId ?: return@mapNotNull null
                val toSysId = planetsById[route.toPlanetId]?.systemId ?: return@mapNotNull null
                if (fromSysId == toSysId) return@mapNotNull null
                if (fromSysId !in systemsById || toSysId !in systemsById) return@mapNotNull null
                fromSysId to toSysId
            }
            .groupingBy { it }
            .eachCount()
            .mapNotNull { (pair, count) ->
                val fromSys = systemsById[pair.first] ?: return@mapNotNull null
                val toSys = systemsById[pair.second] ?: return@mapNotNull null
                GalaxyCargoRouteEdge(fromSys, toSys, count)
            }
    }

    // Результаты поиска: имя, ближайшие к введённым координатам системы.
    val searchResults = remember(query, state.systems) {
        val text = query.trim()
        when {
            text.isEmpty() -> emptyList<StarSystem>()
            else -> {
                val coords = parseGalaxyCoords(text)
                if (coords != null) {
                    state.systems.sortedBy {
                        val dx = it.x - coords.first
                        val dy = it.y - coords.second
                        dx * dx + dy * dy
                    }.take(4)
                } else {
                    state.systems.filter { it.name.contains(text, ignoreCase = true) }.take(6)
                }
            }
        }
    }
    val bookmarkSystems = remember(bookmarks, systemsById) {
        bookmarks.mapNotNull { systemsById[it] }
    }
    // [V27-12] Свои колонии для панели «Колонии / Поиск»: планета + её система.
    // Пары сортируются по названию системы, затем по планете, чтобы список
    // не переставлялся между кадрами.
    val colonyRows = remember(state.planets, state.player.id, systemsById) {
        state.planets
            .filter { it.ownerId == state.player.id }
            .mapNotNull { planet -> systemsById[planet.systemId]?.let { planet to it } }
            .sortedWith(compareBy({ it.second.name.lowercase(Locale.US) }, { it.first.name.lowercase(Locale.US) }))
    }
    val filteredColonies = remember(query, colonyRows) {
        val text = query.trim()
        if (text.isEmpty()) {
            colonyRows
        } else {
            colonyRows.filter { (planet, system) ->
                system.name.contains(text, ignoreCase = true) ||
                    planet.name.contains(text, ignoreCase = true)
            }
        }
    }

    val textMeasurer = rememberTextMeasurer(cacheSize = 1200)

    val tapKey = state.systems.size to state.systems.firstOrNull()?.id
    val tapZoom by rememberUpdatedState(zoomScale)
    val tapPan by rememberUpdatedState(panOffset)
    val tapCitadels by rememberUpdatedState(state.pirateCitadels.filter { it.discoveredByPlayer && it.isActiveAt(now) })
    val tapBookmarks by rememberUpdatedState(bookmarks)

    var mapRootOffsetPx by remember { mutableStateOf(Offset.Zero) }
    val prologueStatus = remember(state) { PrologueTracker.status(state) }
    val prologueBannerVisible = showLabels && state.profileInitialized && prologueStatus.visible

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                mapRootOffsetPx = coords.positionInRoot()
            },
    ) {
        val maxWPx = with(density) { maxWidth.toPx() }
        val maxHPx = with(density) { maxHeight.toPx() }

        // [V55] Не сбрасываем `panOffset` и `zoomScale` при открытии/закрытии
        // модалок (`ECHO`, `ИМПЕРИЯ`, `TUNER`) и переключении вкладок — только
        // мягко клампим текущую камеру.
        var cameraReady by remember { mutableStateOf(false) }
        LaunchedEffect(maxWPx, maxHPx, safeHudScale, maxGalaxyScale) {
            if (maxWPx <= 1f || maxHPx <= 1f) return@LaunchedEffect
            val safeZoom = zoomScale.takeIf { it.isFinite() }
                ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
            if (safeZoom != zoomScale) zoomScale = safeZoom
            val clamped = clampGalaxyPan(panOffset, maxWPx, maxHPx, safeZoom)
            if (clamped != panOffset) panOffset = clamped
            cameraReady = true
        }

        /** Центр безопасной области в экранных координатах. */
        fun safeCenter(w: Float, h: Float): Offset {
            val view = galaxySafeRect(w, h)
            return Offset(view.left + view.width * 0.5f, view.top + view.height * 0.5f)
        }

        /** Целевой clamped `panOffset` для центрирования камеры на системе [system]. */
        fun targetPanForSystem(system: StarSystem, w: Float, h: Float, targetZoom: Float): Offset {
            val nx = ((system.x - bounds[0]) / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
            val ny = ((system.y - bounds[2]) / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
            val view = galaxySafeRect(w, h)
            val padX = view.width * GALAXY_CLUSTER_PAD
            val padY = view.height * GALAXY_CLUSTER_PAD
            val baseX = view.left + padX + nx.toFloat() * (view.width - 2f * padX)
            val baseY = view.top + padY + ny.toFloat() * (view.height - 2f * padY)
            val cx = view.left + view.width * 0.5f
            val cy = view.top + view.height * 0.5f
            // [V55] Точная формула центрирования: `cx + (baseX - cx) * z + pan.x == cx`
            // => `pan.x = -(baseX - cx) * z`, затем кламп в допустимых границах.
            return clampGalaxyPan(
                Offset(
                    x = -(baseX - cx) * targetZoom,
                    y = -(baseY - cy) * targetZoom,
                ),
                w,
                h,
                targetZoom,
            )
        }

        /** Плавное центрирование камеры на системе (при повторном нажатии ДОМ на SOL открывается система). */
        fun centerOnSystem(system: StarSystem, targetZoom: Float, smooth: Boolean = true) {
            if (maxWPx <= 1f || maxHPx <= 1f) return
            val w = maxWPx
            val h = maxHPx
            val safeTargetZoom = targetZoom.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale)
            val targetPan = targetPanForSystem(system, w, h, safeTargetZoom)
            cameraAnimJob?.cancel()
            if (!smooth) {
                zoomScale = safeTargetZoom
                panOffset = targetPan
                return
            }
            val startZoom = zoomScale.takeIf { it.isFinite() }
                ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
            val startPan = clampGalaxyPan(panOffset, w, h, startZoom)
            cameraAnimJob = galaxyScope.launch {
                animate(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 260),
                ) { t, _ ->
                    val z = startZoom + (safeTargetZoom - startZoom) * t
                    zoomScale = z
                    panOffset = clampGalaxyPan(
                        Offset(
                            x = startPan.x + (targetPan.x - startPan.x) * t,
                            y = startPan.y + (targetPan.y - startPan.y) * t,
                        ),
                        w,
                        h,
                        z,
                    )
                }
            }
        }

        LaunchedEffect(panOffset, zoomScale, bounds, maxWPx, maxHPx, cameraReady, safeHudScale, maxGalaxyScale, homeSystemId) {
            if (cameraReady && maxWPx > 1f && maxHPx > 1f) {
                val safeZoom = zoomScale.takeIf { it.isFinite() }
                    ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
                val safePan = clampGalaxyPan(panOffset, maxWPx, maxHPx, safeZoom)
                val view = galaxySafeRect(maxWPx, maxHPx)
                val cx = view.left + view.width * 0.5f
                val cy = view.top + view.height * 0.5f
                val baseX = cx - safePan.x / safeZoom
                val baseY = cy - safePan.y / safeZoom
                val padX = view.width * GALAXY_CLUSTER_PAD
                val padY = view.height * GALAXY_CLUSTER_PAD
                val nx = ((baseX - (view.left + padX)) / (view.width - 2f * padX).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val ny = ((baseY - (view.top + padY)) / (view.height - 2f * padY).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val gx = bounds[0] + nx * (bounds[1] - bounds[0])
                val gy = bounds[2] + ny * (bounds[3] - bounds[2])
                currentOnCoordsChange?.invoke(gx, gy, safeZoom)

                // [V64e] Обновляем угол стрелки кнопки `ДОМ` относительно безопасного центра экрана.
                val homeSys = homeSystemId?.let { systemsById[it] }
                val rawDeg = if (homeSys != null) {
                    val homeScreen = projectSystem(homeSys, maxWPx, maxHPx, safeZoom, safePan)
                    val tolPx = with(density) { 28.dp.toPx() }
                    galaxyHomeDirectionDeg(
                        dx = homeScreen.x - cx,
                        dy = homeScreen.y - cy,
                        centerTolerancePx = tolPx,
                    )
                } else {
                    null
                }
                val quantizedDeg = rawDeg?.roundToInt()?.toFloat()
                if (actions != null && actions.homeDirectionDeg != quantizedDeg) {
                    actions.homeDirectionDeg = quantizedDeg
                }
            }
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(tapKey, safeHudScale, maxGalaxyScale, showActivity, state.pirateCitadels.size) {
                    // [V57] Единый обработчик pan + pinch-zoom + tap прямо на Canvas:
                    // в V55 дочерний `Canvas.detectTapGestures` потреблял `ACTION_DOWN`
                    // в проходе Main раньше родительского `BoxWithConstraints`, из-за чего
                    // `awaitFirstDown(requireUnconsumed = true)` полностью замораживал pan/zoom.
                    val touchSlopPx = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentGesturesEnabled) return@awaitEachGesture
                        cameraAnimJob?.cancel()
                        val viewW = size.width.toFloat()
                        val viewH = size.height.toFloat()
                        val gestureView = galaxySafeRect(viewW, viewH)
                        val center = Offset(
                            gestureView.left + gestureView.width * 0.5f,
                            gestureView.top + gestureView.height * 0.5f,
                        )
                        val downPos = down.position
                        var lastCount = 1
                        var lastCentroid = downPos
                        var lastDistance = 0f
                        var pastSlop = false
                        var wasMultiTouch = false
                        while (true) {
                            val event = awaitPointerEvent()
                            if (!currentGesturesEnabled) break
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                // Одиночный тап без перетаскивания и без пинча:
                                // хит-тест звёздных систем и пиратских цитаделей.
                                if (!pastSlop && !wasMultiTouch) {
                                    val zoom = tapZoom.takeIf { it.isFinite() }
                                        ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
                                    val pan = clampGalaxyPan(tapPan, viewW, viewH, zoom)
                                    val tapRadius = when {
                                        zoom >= 1.6f -> 56.dp.toPx()
                                        zoom >= 0.95f -> 50.dp.toPx()
                                        else -> 48.dp.toPx()
                                    }
                                    var bestSystem: StarSystem? = null
                                    var bestDist = tapRadius * tapRadius
                                    state.systems.forEach { system ->
                                        val p = projectSystem(system, viewW, viewH, zoom, pan)
                                        if (!p.isOnScreen(viewW, viewH, tapRadius)) return@forEach
                                        val dx = p.x - downPos.x
                                        val dy = p.y - downPos.y
                                        val d = dx * dx + dy * dy
                                        if (d <= bestDist) {
                                            bestDist = d
                                            bestSystem = system
                                        }
                                    }
                                    // Раскрытые сканером цитадели кликабельны на любой вкладке.
                                    val citadelRadius = 28.dp.toPx()
                                    var bestCitadel: PirateCitadel? = null
                                    var bestCitadelDist = citadelRadius * citadelRadius
                                    tapCitadels.forEach { citadel ->
                                        val p = projectPoint(citadel.gx, citadel.gy, viewW, viewH, zoom, pan)
                                        val dx = p.x - downPos.x
                                        val dy = p.y - downPos.y
                                        val d = dx * dx + dy * dy
                                        if (d <= bestCitadelDist) {
                                            bestCitadelDist = d
                                            bestCitadel = citadel
                                        }
                                    }
                                    if (bestCitadel != null) {
                                        navOpen = false
                                        currentOnCitadel(bestCitadel!!)
                                        break
                                    }
                                    bestSystem?.let {
                                        navOpen = false
                                        currentOnSystem(it)
                                    }
                                }
                                break
                            }
                            val count = pressed.size
                            if (count >= 2) wasMultiTouch = true
                            val centroid = pressed.fold(Offset.Zero) { acc, change ->
                                acc + change.position
                            } / count.toFloat()
                            val distance = if (count >= 2) {
                                (pressed[0].position - pressed[1].position).getDistance()
                            } else {
                                0f
                            }
                            if (!pastSlop) {
                                pastSlop = count >= 2 ||
                                    (centroid - downPos).getDistance() > touchSlopPx
                            }
                            if (!pastSlop) {
                                lastCount = count
                                lastCentroid = centroid
                                lastDistance = distance
                                continue
                            }
                            if (count == lastCount) {
                                val panDelta = centroid - lastCentroid
                                var nextZoom = zoomScale
                                if (count >= 2 && lastDistance > 1f && distance > 1f) {
                                    val factor = (distance / lastDistance).coerceIn(0.82f, 1.22f)
                                    nextZoom = (zoomScale * factor).coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale)
                                }
                                if (nextZoom != zoomScale) {
                                    // Зум вокруг центроида пальцев.
                                    val k = nextZoom / zoomScale
                                    val anchor = centroid - center
                                    val panNow = clampGalaxyPan(panOffset, viewW, viewH, zoomScale)
                                    zoomScale = nextZoom
                                    panOffset = clampGalaxyPan(
                                        Offset(
                                            x = anchor.x - (anchor.x - panNow.x) * k,
                                            y = anchor.y - (anchor.y - panNow.y) * k,
                                        ),
                                        viewW,
                                        viewH,
                                        nextZoom,
                                    )
                                }
                                if (panDelta.x != 0f || panDelta.y != 0f) {
                                    val basePan = clampGalaxyPan(panOffset, viewW, viewH, zoomScale)
                                    panOffset = clampGalaxyPan(
                                        Offset(basePan.x + panDelta.x, basePan.y + panDelta.y),
                                        viewW,
                                        viewH,
                                        zoomScale,
                                    )
                                }
                                pressed.forEach { it.consume() }
                            }
                            // Плавная переякоровка при смене числа пальцев (`2 <-> 1`).
                            lastCount = count
                            lastCentroid = centroid
                            lastDistance = distance
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val zoom = zoomScale.takeIf { it.isFinite() }
                ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
            val pan = clampGalaxyPan(panOffset, w, h, zoom)
            val lod = when {
                zoom >= 1.6f -> GalaxyLod.NEAR
                zoom >= 0.95f -> GalaxyLod.MID
                else -> GalaxyLod.FAR
            }
            val margin = 48.dp.toPx()

            // Прямоугольники уже нарисованных подписей: без каши на 300+ системах.
            val placedLabels = mutableListOf<Rect>()
            // Подписи фона (сектора, зоны альянсов) ставим последними и только
            // там, где они не наезжают на имена систем.
            val backdropLabels = mutableListOf<GalaxyBackdropLabel>()

            val labelPad = 3.dp.toPx()
            val screenPad = 4.dp.toPx()
            // [V25-03] Жёсткий безопасный вьюпорт: подписи и теги рисуются только
            // внутри него и дополнительно обрезаются `clipRect`.
            // [V51] Единая безопасная область карты: считается от реального
            // размера полотна и масштаба HUD (верхний бар + вкладки + док).
            val viewRect = galaxySafeRect(w, h)
            val safeLeft = viewRect.left
            val safeTop = viewRect.top
            val safeRight = viewRect.right
            val safeBottom = viewRect.bottom
            val topLimit = safeTop
            val bottomLimit = safeBottom

            /**
             * Ставит подпись у [topY]: держит её в границах экрана и, если место
             * занято, сдвигает вниз до [attempts] раз. Возвращает занятый
             * прямоугольник или null, если свободного места нет.
             */
            val galaxyTextShadow = Shadow(
                color = Color(0xE6020610),
                offset = Offset(0f, 1.4f),
                blurRadius = 4f,
            )

            fun drawLabel(
                text: String,
                centerX: Float,
                topY: Float,
                style: TextStyle,
                color: Color,
                pill: Boolean = false,
                attempts: Int = 1,
            ): Rect? {
                if (text.isEmpty()) return null
                val layout = textMeasurer.measure(
                    text = text,
                    style = style.copy(color = color, shadow = galaxyTextShadow),
                    maxLines = 1,
                    softWrap = false,
                )
                val tw = layout.size.width.toFloat()
                val th = layout.size.height.toFloat()
                val left = (centerX - tw / 2f)
                    .coerceAtLeast(safeLeft + screenPad)
                    .coerceAtMost((safeRight - tw - screenPad).coerceAtLeast(safeLeft + screenPad))
                val top = topY
                    .coerceAtLeast(safeTop)
                    .coerceAtMost((safeBottom - th).coerceAtLeast(safeTop))
                var placed: Rect? = null
                for (attempt in 0 until attempts.coerceIn(1, 6)) {
                    val candidate = Rect(
                        left - labelPad,
                        top + attempt * th,
                        left + tw + labelPad,
                        top + (attempt + 1) * th,
                    )
                    // Подпись не получает место, если уезжает за безопасный вьюпорт.
                    if (candidate.bottom > safeBottom || candidate.right > safeRight) break
                    if (placedLabels.none { it.overlaps(candidate) }) {
                        placed = candidate
                        break
                    }
                }
                val rect = placed ?: return null
                placedLabels.add(rect)
                clipRect(safeLeft, safeTop, safeRight, safeBottom) {
                    if (pill) {
                        drawRoundRect(
                            color = VisorColors.Panel.copy(alpha = 0.65f),
                            topLeft = Offset(rect.left, rect.top),
                            size = Size(rect.width, rect.height),
                            cornerRadius = CornerRadius(2.dp.toPx()),
                        )
                    }
                    drawText(layout, topLeft = Offset(left, rect.top))
                }
                return rect
            }

            /** Подпись фона: без плашки и без сдвига, только на свободное место. */
            fun drawBackdropLabel(label: GalaxyBackdropLabel) {
                val layout = textMeasurer.measure(
                    text = label.text,
                    style = label.style.copy(color = label.color, shadow = galaxyTextShadow),
                    maxLines = 1,
                    softWrap = false,
                )
                val tw = layout.size.width.toFloat()
                val th = layout.size.height.toFloat()
                val left = (label.x - tw / 2f)
                    .coerceAtLeast(safeLeft + screenPad)
                    .coerceAtMost((safeRight - tw - screenPad).coerceAtLeast(safeLeft + screenPad))
                val top = label.y.coerceIn(safeTop, (safeBottom - th).coerceAtLeast(safeTop))
                val rect = Rect(left - labelPad, top, left + tw + labelPad, top + th)
                if (placedLabels.any { it.overlaps(rect) }) return
                placedLabels.add(rect)
                clipRect(safeLeft, safeTop, safeRight, safeBottom) {
                    drawText(layout, topLeft = Offset(left, top))
                }
            }

            // --- 0. [V64e] Глубокий тёмный космос `#040811` + многослойные рукава Млечного Пути ---
            drawRect(color = Color(0xFF040811))
            val diagShiftX = pan.x * 0.05f
            val diagShiftY = pan.y * 0.05f
            val minDim = minOf(w, h)
            val diagSpecs = listOf(
                Triple(Offset(w * 0.16f + diagShiftX, h * 0.80f + diagShiftY), minDim * 0.62f, 0),
                Triple(Offset(w * 0.50f + diagShiftX * 0.8f, h * 0.52f + diagShiftY * 0.8f), minDim * 0.54f, 1),
                Triple(Offset(w * 0.84f + diagShiftX, h * 0.24f + diagShiftY), minDim * 0.58f, 2),
            )
            diagSpecs.forEach { (center, rad, brushIdx) ->
                withTransform({
                    translate(left = center.x, top = center.y)
                    rotate(degrees = -26f, pivot = Offset.Zero)
                    scale(scaleX = rad * 1.45f, scaleY = rad * 0.82f, pivot = Offset.Zero)
                }) {
                    drawCircle(
                        brush = diagBandBrushes[brushIdx],
                        radius = 1f,
                        center = Offset.Zero,
                    )
                }
            }

            if (showCosmos) {
                // --- 1. [V64e] Многослойные туманности (кэшированные единичные Brush, 0 аллокаций) ---
                val zoomNebScale = 0.90f + (zoom - 1f) * 0.18f
                nebulaField.forEachIndexed { idx, nebula ->
                    val px = nebula.nx * w + pan.x * nebula.depth
                    val py = nebula.ny * h + pan.y * nebula.depth
                    val radius = nebula.radius * minDim * zoomNebScale
                    val outerRx = radius * 1.45f * nebula.aspect
                    val outerRy = radius * 1.45f / nebula.aspect
                    val boundR = maxOf(outerRx, outerRy)
                    if (!Offset(px, py).isOnScreen(w, h, boundR)) return@forEachIndexed
                    val pIdx = nebula.paletteIdx.coerceIn(0, nebulaOuterBrushes.lastIndex)
                    // Слой 1: внешняя рассеянная вуаль.
                    withTransform({
                        translate(left = px, top = py)
                        rotate(degrees = nebula.angleDeg, pivot = Offset.Zero)
                        scale(scaleX = outerRx, scaleY = outerRy, pivot = Offset.Zero)
                    }) {
                        drawCircle(
                            brush = nebulaOuterBrushes[pIdx],
                            radius = 1f,
                            center = Offset.Zero,
                        )
                    }
                    // Слой 2: тело локального рукава туманности.
                    val midRx = radius * nebula.aspect
                    val midRy = radius / nebula.aspect
                    withTransform({
                        translate(left = px, top = py)
                        rotate(degrees = nebula.angleDeg + 12f, pivot = Offset.Zero)
                        scale(scaleX = midRx, scaleY = midRy, pivot = Offset.Zero)
                    }) {
                        drawCircle(
                            brush = nebulaMidBrushes[pIdx],
                            radius = 1f,
                            center = Offset.Zero,
                        )
                    }
                    // Слой 3: тонкий оттеночный филамент внутри рукава.
                    val coreX = px + radius * 0.14f
                    val coreY = py - radius * 0.10f
                    val coreR = radius * 0.54f
                    withTransform({
                        translate(left = coreX, top = coreY)
                        rotate(degrees = nebula.angleDeg - 15f, pivot = Offset.Zero)
                        scale(scaleX = coreR * 1.25f, scaleY = coreR * 0.78f, pivot = Offset.Zero)
                    }) {
                        drawCircle(
                            brush = nebulaCoreBrushes[idx and 1],
                            radius = 1f,
                            center = Offset.Zero,
                        )
                    }
                }

                // --- 2. Звёздная пыль трёх слоёв: детерминированные оттенки и параллакс ---
                parallaxStars.forEachIndexed { idx, dust ->
                    val px = ((dust.nx * w + pan.x * dust.depth) % w + w) % w
                    val py = ((dust.ny * h + pan.y * dust.depth) % h + h) % h
                    val starColor = when (idx % 10) {
                        0, 3, 7 -> Color(0xFF9ED0FF)
                        9 -> Color(0xFFFFE4B5)
                        else -> Color(0xFFEAF3FF)
                    }
                    drawCircle(
                        color = starColor.copy(alpha = (dust.alpha * 1.15f).coerceAtMost(0.85f)),
                        radius = dust.radius * if (lod == GalaxyLod.FAR) 0.9f else 1.05f,
                        center = Offset(px, py),
                    )
                }
            }

            // --- 4. [V64e] Тактическая буквенно-цифровая сетка секторов `A1..P24` ---
            // Привязана к мировым координатам (`nx, ny in [-0.25, 1.25]` → равномерно покрывает
            // весь кластер систем). Подписи сдержанные и затухают на экстремальных зумах.
            run {
                val borderAlpha = tuner.galaxyBorderAlpha.coerceIn(0f, 1f)
                val gridMinorAlpha = (0.045f * borderAlpha * if (lod == GalaxyLod.FAR) 0.72f else 1f)
                    .coerceAtMost(0.065f)
                val gridMajorAlpha = (0.095f * borderAlpha * if (lod == GalaxyLod.FAR) 0.75f else 1f)
                    .coerceAtMost(0.12f)
                if (gridMinorAlpha > 0.004f) {
                    val padX = viewRect.width * GALAXY_CLUSTER_PAD
                    val padY = viewRect.height * GALAXY_CLUSTER_PAD
                    val vcx = viewRect.left + viewRect.width * 0.5f
                    val vcy = viewRect.top + viewRect.height * 0.5f
                    val spanW = viewRect.width - 2f * padX
                    val spanH = viewRect.height - 2f * padY
                    val gridLeft = vcx + ((viewRect.left + padX - 0.25f * spanW) - vcx) * zoom + pan.x
                    val gridRight = vcx + ((viewRect.left + padX + 1.25f * spanW) - vcx) * zoom + pan.x
                    val gridTop = vcy + ((viewRect.top + padY - 0.25f * spanH) - vcy) * zoom + pan.y
                    val gridBottom = vcy + ((viewRect.top + padY + 1.25f * spanH) - vcy) * zoom + pan.y
                    val cellW = ((gridRight - gridLeft) / GALAXY_SECTOR_GRID_COLS).coerceAtLeast(1f)
                    val cellH = ((gridBottom - gridTop) / GALAXY_SECTOR_GRID_ROWS).coerceAtLeast(1f)

                    val minorInk = VisorColors.Hairline.copy(alpha = gridMinorAlpha)
                    val majorInk = VisorColors.AccentPrimary.copy(alpha = gridMajorAlpha)
                    val minorStroke = 0.55.dp.toPx()
                    val majorStroke = 0.80.dp.toPx()

                    for (col in 0..GALAXY_SECTOR_GRID_COLS) {
                        val x = gridLeft + col * cellW
                        if (x < -2f || x > w + 2f) continue
                        val major = col % 4 == 0
                        drawLine(
                            color = if (major) majorInk else minorInk,
                            start = Offset(x, gridTop.coerceAtLeast(0f)),
                            end = Offset(x, gridBottom.coerceAtMost(h)),
                            strokeWidth = if (major) majorStroke else minorStroke,
                        )
                    }
                    for (row in 0..GALAXY_SECTOR_GRID_ROWS) {
                        val y = gridTop + row * cellH
                        if (y < -2f || y > h + 2f) continue
                        val major = row % 4 == 0
                        drawLine(
                            color = if (major) majorInk else minorInk,
                            start = Offset(gridLeft.coerceAtLeast(0f), y),
                            end = Offset(gridRight.coerceAtMost(w), y),
                            strokeWidth = if (major) majorStroke else minorStroke,
                        )
                    }

                    // Плавное затухание подписей секторов на экстремальных зумах.
                    val fadeIn = ((zoom - 0.72f) / 0.38f).coerceIn(0f, 1f)
                    val fadeOut = (1f - ((zoom - 2.35f) / 0.55f).coerceIn(0f, 0.48f))
                    val sectorLabelAlpha = (0.26f * fadeIn * fadeOut * borderAlpha).coerceIn(0f, 0.28f)
                    if (showLabels && sectorLabelAlpha > 0.03f) {
                        val colStep = when {
                            cellW < 34.dp.toPx() -> 4
                            cellW < 54.dp.toPx() -> 2
                            else -> 1
                        }
                        val rowStep = when {
                            cellH < 26.dp.toPx() -> 4
                            cellH < 44.dp.toPx() -> 2
                            else -> 1
                        }
                        val insetX = 3.dp.toPx()
                        val insetY = 2.dp.toPx()
                        val minCol = ((safeLeft - gridLeft) / cellW).toInt().coerceIn(0, GALAXY_SECTOR_GRID_COLS - 1)
                        val maxCol = ((safeRight - gridLeft) / cellW).toInt().coerceIn(0, GALAXY_SECTOR_GRID_COLS - 1)
                        val minRow = ((safeTop - gridTop) / cellH).toInt().coerceIn(0, GALAXY_SECTOR_GRID_ROWS - 1)
                        val maxRow = ((safeBottom - gridTop) / cellH).toInt().coerceIn(0, GALAXY_SECTOR_GRID_ROWS - 1)
                        clipRect(safeLeft, safeTop, safeRight, safeBottom) {
                            for (row in minRow..maxRow) {
                                if (row % rowStep != 0) continue
                                val ly = gridTop + row * cellH + insetY
                                if (ly < safeTop || ly > safeBottom - 10.dp.toPx()) continue
                                for (col in minCol..maxCol) {
                                    if (col % colStep != 0) continue
                                    val lx = gridLeft + col * cellW + insetX
                                    if (lx < safeLeft || lx > safeRight - 18.dp.toPx()) continue
                                    val code = galaxySectorLabel(col, row)
                                    val layout = textMeasurer.measure(
                                        text = code,
                                        style = sectorLabelBaseStyle,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    drawText(
                                        textLayoutResult = layout,
                                        color = VisorColors.TextSecondary,
                                        alpha = sectorLabelAlpha,
                                        topLeft = Offset(lx, ly),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- 4b. [V64e / V63-02] Мягкие многослойные облака контроля фракций ---
            // Рисуются ТОЛЬКО для реально контролируемых систем (империя игрока, союзники,
            // реальные игроки/альянсы/столицы), без артефактных серых кружков у нейтральных
            // NPC-аванпостов (`KEPLER REACH` и т.п.). Радиус клампится в `dp`, а не в сырых px.
            val borderAlphaGlobal = tuner.galaxyBorderAlpha.coerceIn(0f, 1f)
            val zoneStrokeAlpha = if (showAlliances) 0.54f else 0.34f
            val zoneCloudBoost = if (showAlliances) 1.25f else 0.85f
            val minMembraneR = 34.dp.toPx()
            val maxMembraneR = 180.dp.toPx()
            state.systems.forEach { system ->
                val sysPlanets = planetsBySystem[system.id].orEmpty()
                val own = system.id in ownSystemIds
                val hasRealFaction = own || sysPlanets.any { isRealFactionPlanet(it) }
                if (!hasRealFaction) return@forEach
                // На вкладке АЛЬЯНСЫ не дублируем мембрану под уже рисуемой зоной альянса.
                if (showAlliances && system.id in allianceCoveredSystemIds) return@forEach
                val p = projectSystem(system, w, h, zoom, pan)
                val isAlly = !own && sysPlanets.any { it.ownerId != null && it.ownerId in alliedMemberIds }
                val color = when {
                    own -> accent
                    isAlly -> VisorColors.VesperaAccent
                    else -> systemColors[system.id] ?: VisorColors.RivalAccent
                }
                val cloudBrush = when {
                    own -> territoryCloudBrushOwn
                    isAlly -> territoryCloudBrushAlly
                    else -> territoryCloudBrushRival
                }
                val membraneR = (56.dp.toPx() * zoom.coerceIn(0.70f, 2.2f) *
                    tuner.galaxyNodeScale.coerceIn(0.6f, 1.8f)).coerceIn(minMembraneR, maxMembraneR)
                if (!p.isOnScreen(w, h, membraneR * 1.45f)) return@forEach
                val seed = ((system.id.hashCode() and 0xffff) % 360) * 0.01745f
                // Мягкое внешнее атмосферное облако территории (кэшированный Brush, 0 аллокаций).
                val haloR = membraneR * 1.26f * zoneCloudBoost
                withTransform({
                    translate(left = p.x, top = p.y)
                    scale(scaleX = haloR, scaleY = haloR * 0.92f, pivot = Offset.Zero)
                }) {
                    drawCircle(brush = cloudBrush, radius = 1f, center = Offset.Zero)
                }
                val membrane = buildOrganicZonePath(p, membraneR, seed, segments = 18, outPath = reusableZonePath)
                drawPath(
                    path = membrane,
                    color = color.copy(alpha = if (showAlliances) 0.11f else 0.075f),
                )
                if (borderAlphaGlobal > 0.02f) {
                    drawPath(
                        membrane,
                        color = color.copy(alpha = (zoneStrokeAlpha * 0.28f * borderAlphaGlobal).coerceAtMost(0.18f)),
                        style = Stroke(width = 2.6.dp.toPx()),
                    )
                    drawPath(
                        membrane,
                        color = color.copy(alpha = (zoneStrokeAlpha * borderAlphaGlobal).coerceAtMost(0.60f)),
                        style = Stroke(width = 0.95.dp.toPx()),
                    )
                }
            }

            // --- 5. Мягкие облака влияния альянсов и кластеров ---
            if (showAlliances) {
                val borderAlpha = borderAlphaGlobal
                val spanX = (0.60f * w) / (bounds[1] - bounds[0]).toFloat().coerceAtLeast(1e-3f)
                val spanY = (0.50f * h) / (bounds[3] - bounds[2]).toFloat().coerceAtLeast(1e-3f)
                allianceZones.forEach { zone ->
                    val p = projectPoint(zone.gx, zone.gy, w, h, zoom, pan)
                    val r = (zone.radius.toFloat() * (spanX + spanY) * 0.5f * zoom).coerceAtLeast(36.dp.toPx())
                    if (!p.isOnScreen(w, h, r * 1.4f)) return@forEach
                    val color = if (zone.own) accent else VisorColors.RivalAccent
                    val cloudBrush = if (zone.own) territoryCloudBrushOwn else territoryCloudBrushRival
                    val seed = ((zone.tag.hashCode() and 0xffff) % 360) * 0.01745f
                    withTransform({
                        translate(left = p.x, top = p.y)
                        scale(scaleX = r * 1.32f, scaleY = r * 1.20f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = cloudBrush, radius = 1f, center = Offset.Zero)
                    }
                    val organic = buildOrganicZonePath(p, r, seed, segments = 18, outPath = reusableZonePath)
                    drawPath(
                        path = organic,
                        color = color.copy(alpha = 0.11f),
                    )
                    if (borderAlpha > 0.02f) {
                        drawPath(
                            organic,
                            color = color.copy(alpha = 0.16f * borderAlpha),
                            style = Stroke(width = 2.8.dp.toPx()),
                        )
                        drawPath(
                            organic,
                            color = color.copy(alpha = 0.56f * borderAlpha),
                            style = Stroke(width = 1.0.dp.toPx()),
                        )
                    }
                    if (showLabels && lod != GalaxyLod.NEAR) {
                        backdropLabels.add(
                            GalaxyBackdropLabel(
                                text = "◆ ${zone.tag.uppercase(Locale.US)}",
                                x = p.x,
                                y = p.y + r + 5.dp.toPx(),
                                style = VisorType.micro.copy(fontSize = 7.sp),
                                color = color.copy(alpha = 0.90f),
                            ),
                        )
                    }
                }
            }

            // --- 6. [V55] Тонкие чёткие гиперлинии на всех вкладках и LOD ---
            run {
                val lineAlpha = (tuner.galaxyLineAlpha.coerceIn(0f, 1f) *
                    if (lod == GalaxyLod.FAR) 0.78f else 1f).coerceIn(0f, 1f)
                if (lineAlpha > 0.01f) {
                    val strokeW = (if (lod == GalaxyLod.NEAR) 1.05.dp else 0.85.dp).toPx()
                    val glowW = (if (lod == GalaxyLod.NEAR) 2.4.dp else 1.8.dp).toPx()
                    hyperlanes.forEach { (fromSys, toSys) ->
                        val p1 = projectSystem(fromSys, w, h, zoom, pan)
                        val p2 = projectSystem(toSys, w, h, zoom, pan)
                        if (!p1.isOnScreen(w, h, margin) && !p2.isOnScreen(w, h, margin)) return@forEach
                        val c1 = systemColors[fromSys.id] ?: Color(0xFF68B6E4)
                        val c2 = systemColors[toSys.id] ?: Color(0xFF68B6E4)
                        drawLine(
                            brush = Brush.linearGradient(
                                0.00f to Color.Transparent,
                                0.20f to c1.copy(alpha = 0.13f * lineAlpha),
                                0.80f to c2.copy(alpha = 0.13f * lineAlpha),
                                1.00f to Color.Transparent,
                                start = p1,
                                end = p2,
                            ),
                            start = p1,
                            end = p2,
                            strokeWidth = glowW,
                        )
                        drawLine(
                            brush = Brush.linearGradient(
                                0.00f to c1.copy(alpha = 0.14f * lineAlpha),
                                0.18f to c1.copy(alpha = 0.58f * lineAlpha),
                                0.82f to c2.copy(alpha = 0.58f * lineAlpha),
                                1.00f to c2.copy(alpha = 0.14f * lineAlpha),
                                start = p1,
                                end = p2,
                            ),
                            start = p1,
                            end = p2,
                            strokeWidth = strokeW,
                        )
                    }
                }
            }

            // --- 7. [V62e-4c] Маршруты и маркеры флотов игрока (вкл. цитадели) ---
            galaxyMissionRoutes.forEach { route ->
                val mission = route.mission
                val a = projectPoint(route.startGx, route.startGy, w, h, zoom, pan)
                val b = projectPoint(route.endGx, route.endGy, w, h, zoom, pan)
                if (!a.isOnScreen(w, h, margin) && !b.isOnScreen(w, h, margin)) return@forEach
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
                drawLine(
                    color = color.copy(alpha = 0.80f * routeAlpha),
                    start = a,
                    end = b,
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(9.dp.toPx(), 6.dp.toPx()),
                        0f,
                    ),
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
                val markerSize = (if (lod == GalaxyLod.FAR) 6.dp else 8.dp).toPx()

                // Пульсирующий индикатор у цели в фазе ожидания/орбиты.
                if (isArrived) {
                    val pulse = ((now % 1400L).toFloat() / 1400f)
                    drawCircle(
                        color = color.copy(alpha = (0.70f * (1f - pulse)).coerceIn(0f, 1f)),
                        radius = (10.dp + 14.dp * pulse).toPx(),
                        center = b,
                        style = Stroke(1.4.dp.toPx()),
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
                    style = Stroke(
                        width = markerSize * 0.95f + 1.5.dp.toPx(),
                        join = StrokeJoin.Round,
                    ),
                )
                drawPath(reusableShapePath, color = color.copy(alpha = routeAlpha))

                if (lod != GalaxyLod.FAR) {
                    val tag = when {
                        route.citadelTarget -> "ШТУРМ"
                        isPeacefulRoute -> "РАЗВЕДКА"
                        mission.missionType == MissionType.ATTACK -> "РЕЙД"
                        mission.missionType == MissionType.TRANSPORT -> "ГРУЗ"
                        mission.missionType == MissionType.DEPLOY -> "ПЕРЕБРОС"
                        mission.missionType == MissionType.COLONIZE -> "КОЛОН."
                        else -> "РАЗВЕДКА"
                    }
                    drawLabel(
                        text = if (isArrived) "$tag · ОРБИТА" else tag,
                        centerX = px,
                        topY = py - 22.dp.toPx(),
                        style = VisorType.micro.copy(
                            fontSize = 7.5.sp,
                            fontFamily = FontFamily.SansSerif,
                            letterSpacing = 0.3.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = color,
                        attempts = 2,
                    )
                }
            }

            // --- 7b. [V63k] Активные авто-маршруты снабжения между системами ---
            if (galaxyCargoRoutes.isNotEmpty()) {
                val supplyColor = VisorColors.Gas
                val cargoAlpha = if (showActivity) 0.92f else 0.62f
                val dashOn = 7.dp.toPx()
                val dashOff = 6.dp.toPx()
                val dashPhase = -((now % 2400L).toFloat() / 2400f) * (dashOn + dashOff)
                val pulseT = (now % 3200L).toFloat() / 3200f
                galaxyCargoRoutes.forEach { edge ->
                    val a = projectSystem(edge.fromSystem, w, h, zoom, pan)
                    val b = projectSystem(edge.toSystem, w, h, zoom, pan)
                    if (!a.isOnScreen(w, h, margin) && !b.isOnScreen(w, h, margin)) return@forEach
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val len = hypot(dx, dy).coerceAtLeast(1e-3f)
                    val arcOffset = (14.dp.toPx()).coerceAtMost(len * 0.22f)
                    val ctrlX = (a.x + b.x) * 0.5f - (dy / len) * arcOffset
                    val ctrlY = (a.y + b.y) * 0.5f + (dx / len) * arcOffset
                    reusableArcPath.reset()
                    reusableArcPath.moveTo(a.x, a.y)
                    reusableArcPath.quadraticTo(ctrlX, ctrlY, b.x, b.y)
                    drawPath(
                        path = reusableArcPath,
                        color = supplyColor.copy(alpha = 0.16f * cargoAlpha),
                        style = Stroke(width = 3.2.dp.toPx()),
                    )
                    drawPath(
                        path = reusableArcPath,
                        color = supplyColor.copy(alpha = 0.78f * cargoAlpha),
                        style = Stroke(
                            width = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashOn, dashOff), dashPhase),
                        ),
                    )
                    // Бегущая точка снабжения по квадратичной кривой Безье (from → to).
                    val oneMinusT = 1f - pulseT
                    val dotX = oneMinusT * oneMinusT * a.x + 2f * oneMinusT * pulseT * ctrlX + pulseT * pulseT * b.x
                    val dotY = oneMinusT * oneMinusT * a.y + 2f * oneMinusT * pulseT * ctrlY + pulseT * pulseT * b.y
                    drawCircle(
                        color = supplyColor.copy(alpha = 0.92f * cargoAlpha),
                        radius = (if (lod == GalaxyLod.FAR) 2.5.dp else 3.2.dp).toPx(),
                        center = Offset(dotX, dotY),
                    )
                    if (showLabels && lod != GalaxyLod.FAR) {
                        val midX = 0.25f * a.x + 0.5f * ctrlX + 0.25f * b.x
                        val midY = 0.25f * a.y + 0.5f * ctrlY + 0.25f * b.y
                        val badgeText = if (edge.routeCount > 1) "АВТО-ГРУЗ ×${edge.routeCount}" else "АВТО-ГРУЗ"
                        drawLabel(
                            text = badgeText,
                            centerX = midX,
                            topY = midY - 12.dp.toPx(),
                            style = VisorType.micro.copy(
                                fontSize = 7.sp,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = 0.3.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = supplyColor,
                            attempts = 2,
                        )
                    }
                }
            }

            // --- 8. Спектральные звёзды систем (с отсечением за экраном) ---
            state.systems.forEach { system ->
                val p = projectSystem(system, w, h, zoom, pan)
                val starClass = starClasses[system.id] ?: GalaxyStarClass.G
                if (!p.isOnScreen(w, h, starClass.haloRadius * 1.6f + 20.dp.toPx())) return@forEach
                val isSelected = system.id == selectedSystemId
                val hasIncomingRaid = raidsBySystem[system.id]?.any { it.arrivesAt > now } == true
                val own = system.id in ownSystemIds
                val ownerColor = systemColors[system.id] ?: VisorColors.TextDim
                drawSpectralStar(
                    center = p,
                    starClass = starClass,
                    lod = lod,
                    ownerColor = ownerColor,
                    hasOwnColony = own,
                    selected = isSelected,
                    isHome = system.id == homeSystemId,
                    nodeScale = tuner.galaxyNodeScale,
                    borderAlpha = tuner.galaxyBorderAlpha,
                    tiltSeed = (system.id.hashCode() and 0x7fffffff).toFloat(),
                    outerBoost = if (system.name.uppercase(Locale.US) in GALAXY_OUTER_STARS) 1f else 0f,
                )
                if (hasIncomingRaid) {
                    // [A1-fix] На вкладке `АКТИВНОСТЬ` угроза подсвечена сильнее.
                    drawCircle(
                        color = VisorColors.PirateRaid.copy(alpha = if (showActivity) 0.95f else 0.85f),
                        radius = starClass.haloRadius + 9f,
                        center = p,
                        style = Stroke(if (showActivity) 1.9.dp.toPx() else 1.5.dp.toPx()),
                    )
                }
            }

            // --- 8b. Активность: события в системах ---
            if (showActivity) {
                anomaliesBySystem.forEach { (systemId, anomalies) ->
                    if (anomalies.none { it.isActiveAt(now) }) return@forEach
                    val system = systemsById[systemId] ?: return@forEach
                    val p = projectSystem(system, w, h, zoom, pan)
                    if (!p.isOnScreen(w, h, margin)) return@forEach
                    drawCircle(
                        color = VisorColors.Warning.copy(alpha = 0.75f),
                        radius = 13.dp.toPx(),
                        center = p,
                        style = Stroke(1.3.dp.toPx()),
                    )
                }
            }

            // --- 8c. [V64e / V63c-03] Радиальная мини-телеметрия вокруг звёзд на среднем/ближнем зуме ---
            // Компактные дуги без текстового шума:
            //   верх-лево (195°..265°) — сегменты планет (свои / чужие / фронтир);
            //   верх-право (280°..345°) — присутствие дислоцированного флота / флагмана;
            //   низ-лево (115°..165°) — входящий налёт или активные аномалии.
            val telemetryAlpha = ((zoom - 0.92f) / 0.23f).coerceIn(0f, 1f)
            if (telemetryAlpha > 0.04f) {
                val baseStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                val carrierStroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                val minTelR = 20.dp.toPx()
                val maxTelR = 34.dp.toPx()
                val nodeScaleClamped = tuner.galaxyNodeScale.coerceIn(0.6f, 1.8f)
                state.systems.forEach { system ->
                    val tel = systemTelemetryById[system.id] ?: return@forEach
                    if (tel.totalPlanets == 0 && tel.stationedCombatShips == 0 &&
                        tel.activeAnomalies == 0 && !tel.hasIncomingRaid
                    ) return@forEach
                    val p = projectSystem(system, w, h, zoom, pan)
                    val starClass = starClasses[system.id] ?: GalaxyStarClass.G
                    val telR = (starClass.haloRadius.coerceIn(11f, 16f).dp.toPx() * 1.45f *
                        (if (lod == GalaxyLod.NEAR) 1.12f else 0.96f) * nodeScaleClamped)
                        .coerceIn(minTelR, maxTelR)
                    if (!p.isOnScreen(w, h, telR + 8.dp.toPx())) return@forEach
                    val arcTopLeft = Offset(p.x - telR, p.y - telR)
                    val arcSize = Size(telR * 2f, telR * 2f)

                    // 1) Верхне-левая дуга: сегменты планет (до 6).
                    val segCount = tel.totalPlanets.coerceIn(0, 6)
                    if (segCount > 0) {
                        val spanDeg = 68f
                        val gapDeg = 5.5f
                        val segDeg = ((spanDeg - gapDeg * (segCount - 1)) / segCount).coerceAtLeast(4f)
                        for (i in 0 until segCount) {
                            val segColor = when {
                                i < tel.ownPlanets -> accent.copy(alpha = 0.88f * telemetryAlpha)
                                i < tel.ownPlanets + tel.rivalPlanets ->
                                    VisorColors.RivalAccent.copy(alpha = 0.78f * telemetryAlpha)
                                else -> VisorColors.TextSecondary.copy(alpha = 0.42f * telemetryAlpha)
                            }
                            drawArc(
                                color = segColor,
                                startAngle = 196f + i * (segDeg + gapDeg),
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
                        for (i in 0 until anomSegs) {
                            drawArc(
                                color = VisorColors.Warning.copy(alpha = 0.72f * telemetryAlpha),
                                startAngle = 118f + i * (segDeg + gapDeg),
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

            // --- 9. Варп-маяки (средний и ближний зум) ---
            if (lod != GalaxyLod.FAR && showActivity) {
                state.systems.forEach { system ->
                    val beacon = state.warpBeacons[system.id] ?: return@forEach
                    if (!beacon.isOperational(WarpBeaconState.DEFAULT_INTEGRITY_FLOOR)) return@forEach
                    val c = projectSystem(system, w, h, zoom, pan)
                    if (!c.isOnScreen(w, h, margin)) return@forEach
                    val p = Offset(c.x + 13f, c.y - 13f)
                    reusableShapePath.reset()
                    reusableShapePath.moveTo(p.x, p.y - 4f)
                    reusableShapePath.lineTo(p.x + 4f, p.y)
                    reusableShapePath.lineTo(p.x, p.y + 4f)
                    reusableShapePath.lineTo(p.x - 4f, p.y)
                    reusableShapePath.close()
                    drawPath(reusableShapePath, color = VisorColors.AccentHighlight.copy(alpha = 0.9f))
                }
            }

            // --- 10. Пиратские цитадели: крупные цели на любом зуме ---
            // Раскрытая глубоким сканером цель видна всегда, не только на вкладке «АКТИВНОСТЬ».
            val citadelPulse = ((now % 1800L).toFloat() / 1800f)
            state.pirateCitadels
                .filter { it.discoveredByPlayer && it.isActiveAt(now) }
                .forEach { citadel ->
                        val p = projectPoint(citadel.gx, citadel.gy, w, h, zoom, pan)
                        val r = if (lod == GalaxyLod.FAR) 9f else 13f
                        if (!p.isOnScreen(w, h, 40.dp.toPx())) return@forEach
                        // [V63k] Пульсирующее внешнее кольцо угрозы для обнаруженной цитадели.
                        drawCircle(
                            color = VisorColors.PirateRaid.copy(alpha = (0.55f * (1f - citadelPulse)).coerceIn(0f, 1f)),
                            radius = r + 10.dp.toPx() * citadelPulse,
                            center = p,
                            style = Stroke(1.2.dp.toPx()),
                        )
                        drawCircle(color = VisorColors.PirateRaid.copy(alpha = 0.22f), radius = r, center = p)
                        drawCircle(
                            color = VisorColors.PirateRaid.copy(alpha = 0.90f),
                            radius = r,
                            center = p,
                            style = Stroke(1.3.dp.toPx()),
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
                            val label = if (lod == GalaxyLod.FAR) "ЦИТ · $remaining" else "ЦИТАДЕЛЬ · $remaining"
                            drawLabel(
                                text = label,
                                centerX = p.x,
                                topY = p.y + r + 2.dp.toPx(),
                                style = VisorType.micro.copy(
                                    fontSize = if (lod == GalaxyLod.NEAR) 9.sp else 7.5.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = VisorColors.PirateRaid,
                                attempts = 2,
                            )
                        }
                    }

            // --- 11. Подписи систем: LOD по масштабу, только видимые ---
            if (showLabels) {
                // [V62e-7b] Подписи систем ГАЛАКТИКИ: SansSerif + табличные цифры.
                val nameStyle = when (lod) {
                    GalaxyLod.FAR -> VisorType.micro.copy(
                        fontSize = 8.sp,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 0.45.sp,
                        fontFeatureSettings = "tnum",
                    )
                    GalaxyLod.MID -> VisorType.label.copy(
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 0.4.sp,
                        fontFeatureSettings = "tnum",
                    )
                    GalaxyLod.NEAR -> VisorType.label.copy(
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 0.4.sp,
                        fontFeatureSettings = "tnum",
                    )
                }
                val subStyle = when (lod) {
                    GalaxyLod.FAR -> VisorType.micro.copy(
                        fontSize = 7.sp,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 0.35.sp,
                        fontFeatureSettings = "tnum",
                    )
                    GalaxyLod.MID -> VisorType.micro.copy(
                        fontSize = 7.sp,
                        lineHeight = 9.sp,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 0.35.sp,
                        fontFeatureSettings = "tnum",
                    )
                    GalaxyLod.NEAR -> VisorType.micro.copy(
                        fontSize = 8.5.sp,
                        lineHeight = 11.sp,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 0.35.sp,
                        fontFeatureSettings = "tnum",
                    )
                }
                // [V26-02] Бюджеты подписей: дальний и средний зум не дают
                // стены текста даже на 300 системах.
                var farLabelsPlaced = 0
                // [V27-11] Демо на 300 систем: на сильном отдалении имена
                // скрыты полностью (остаются только ДОМ и выбранная), иначе
                // бюджет 18 подписей всё равно превращался в стену текста.
                val farLabelBudget = if (demoMode) 0 else 18
                var midLabelsPlaced = 0
                val midLabelBudget = 38
                labelOrder.forEach { system ->
                    val p = projectSystem(system, w, h, zoom, pan)
                    if (!p.isOnScreen(w, h, margin)) return@forEach
                    val starClass = starClasses[system.id] ?: GalaxyStarClass.G
                    val own = system.id in ownSystemIds
                    val isHome = system.id == homeSystemId
                    val isSelected = system.id == selectedSystemId
                    val bookmarked = system.id in bookmarks
                    val sysPlanets = planetsBySystem[system.id].orEmpty()
                    val anomalyCount = anomaliesBySystem[system.id].orEmpty().count { it.isActiveAt(now) }
                    val tag = allianceTagBySystem[system.id]
                    val ownerColor = systemColors[system.id] ?: VisorColors.TextDim

                    // Дальний зум: без каши из мелких подписей — только ключевые системы.
                    // [V27-11] В демо-режиме на дальнем зуме остаются лишь
                    // выбранная система и ДОМ: имена не спорят со звёздами.
                    val showName = if (demoMode && lod == GalaxyLod.FAR) {
                        isSelected || isHome
                    } else {
                        true
                    }
                    val labelTop = p.y + (starClass.haloRadius.coerceIn(11f, 16f) * (if (lod == GalaxyLod.NEAR) 1.15f else 0.92f)).dp.toPx() + 4.dp.toPx()

                    if (bookmarked) {
                        val bp = Offset(p.x - 10f, p.y - 14f)
                        reusableShapePath.reset()
                        reusableShapePath.moveTo(bp.x, bp.y - 4f)
                        reusableShapePath.lineTo(bp.x + 4f, bp.y)
                        reusableShapePath.lineTo(bp.x, bp.y + 4f)
                        reusableShapePath.lineTo(bp.x - 4f, bp.y)
                        reusableShapePath.close()
                        drawPath(reusableShapePath, color = VisorColors.Warning)
                    }

                    if (showName) {
                        val important = isSelected || isHome || own || bookmarked
                        if (lod == GalaxyLod.FAR && farLabelsPlaced >= farLabelBudget && !important) return@forEach
                        // Средний зум: второстепенные имена скрываются после бюджета.
                        if (lod == GalaxyLod.MID && midLabelsPlaced >= midLabelBudget && !important) return@forEach
                        // Свои системы и ДОМ двигаются вниз при занятом месте,
                        // чужие ищут одно свободное место и иначе пропускаются.
                        val nameRect = drawLabel(
                            text = system.name.uppercase(Locale.US),
                            centerX = p.x,
                            topY = labelTop,
                            style = nameStyle.copy(
                                fontSize = nameStyle.fontSize * tuner.galaxyLabelScale,
                            ),
                            color = when {
                                isSelected -> ownerColor
                                raidsBySystem[system.id]?.any { it.arrivesAt > now } == true -> VisorColors.PirateRaid
                                else -> VisorColors.TextPrimary
                            },
                            attempts = if (important) 4 else 1,
                        ) ?: return@forEach
                        if (lod == GalaxyLod.FAR) farLabelsPlaced++
                        if (lod == GalaxyLod.MID) midLabelsPlaced++
                        if (lod != GalaxyLod.FAR) {
                            val subParts = buildList {
                                if (!tag.isNullOrBlank()) add("@${tag.uppercase(Locale.US)}")
                                if (lod == GalaxyLod.NEAR) {
                                    add("${sysPlanets.size} пл")
                                    if (anomalyCount > 0) add("$anomalyCount анм")
                                }
                            }
                            if (subParts.isNotEmpty()) {
                                // Отступ считается от измеренной высоты имени:
                                // при fontScale 1.3 строки не слипаются.
                                drawLabel(
                                    text = subParts.joinToString(" · "),
                                    centerX = p.x,
                                    topY = nameRect.bottom + 1.dp.toPx(),
                                    style = subStyle,
                                    color = if (own) ownerColor else VisorColors.TextSecondary,
                                    pill = false,
                                )
                            }
                        }
                    }
                }
            }

            // --- 12. Подписи фона: секторы и зоны альянсов — только на свободном месте ---
            backdropLabels.forEach { drawBackdropLabel(it) }
        }

        // [HUD v2.1] Органы карты (`ДОМ`, поиск, закладки) переехали в `HudOverlay`
        // экрана «Галактика». Карта отдаёт им те же действия, что были у своих кнопок.
        SideEffect {
            if (actions != null) {
                actions.cycleHomeAction = {
                    // [V63g] Кнопка `ДОМ`: если SOL смещена от центра — плавно
                    // центрируем карту на SOL; если SOL уже в центре (в допуске) —
                    // повторное нажатие открывает домашнюю систему SOL.
                    val targetHome = homeSystemId?.let { systemsById[it] }
                        ?: homeTargets.firstOrNull()?.let { systemsById[it] }
                    if (targetHome != null && maxWPx > 1f && maxHPx > 1f) {
                        val safeZoom = zoomScale.takeIf { it.isFinite() }
                            ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
                        val safePan = clampGalaxyPan(panOffset, maxWPx, maxHPx, safeZoom)
                        val homeScreen = projectSystem(targetHome, maxWPx, maxHPx, safeZoom, safePan)
                        val viewCenter = safeCenter(maxWPx, maxHPx)
                        val centerTolerancePx = with(density) { 28.dp.toPx() }
                        val clampedPanTolerancePx = with(density) { 14.dp.toPx() }
                        val homeTargetZoom = 1.35f.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale)
                        val homeTargetPan = targetPanForSystem(targetHome, maxWPx, maxHPx, homeTargetZoom)
                        val centeredOnScreen = hypot(
                            homeScreen.x - viewCenter.x,
                            homeScreen.y - viewCenter.y,
                        ) <= centerTolerancePx
                        val atClampedHomeTarget = hypot(
                            safePan.x - homeTargetPan.x,
                            safePan.y - homeTargetPan.y,
                        ) <= clampedPanTolerancePx &&
                            kotlin.math.abs(safeZoom - homeTargetZoom) <= 0.08f
                        if (centeredOnScreen || atClampedHomeTarget) {
                            cameraAnimJob?.cancel()
                            navOpen = false
                            currentOnSystem(targetHome)
                        } else {
                            centerOnSystem(targetHome, homeTargetZoom, smooth = true)
                        }
                    }
                }
                actions.openSearchAction = {
                    navOpen = !(navOpen && navTab == GalaxyNavTab.SEARCH)
                    navTab = GalaxyNavTab.SEARCH
                    // Старый запрос не должен встречать игрока пустым списком.
                    query = ""
                }
                actions.openBookmarksAction = {
                    navTab = GalaxyNavTab.BOOKMARKS
                    navOpen = true
                }
                actions.openColoniesAction = {
                    // Повторное нажатие закрывает панель, как и у поиска.
                    navOpen = !(navOpen && navTab == GalaxyNavTab.COLONIES)
                    navTab = GalaxyNavTab.COLONIES
                    query = ""
                }
            }
        }

        // --- Компас: стрелка к дому у края экрана ---
        val homeSystem = homeSystemId?.let { systemsById[it] }
        if (homeSystem != null && maxWPx > 1f && maxHPx > 1f) {
            val compassZoom = zoomScale.takeIf { it.isFinite() }
                ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
            val compassPan = clampGalaxyPan(panOffset, maxWPx, maxHPx, compassZoom)
            val homeScreen = projectSystem(homeSystem, maxWPx, maxHPx, compassZoom, compassPan)
            val onScreen = homeScreen.x in 0f..maxWPx && homeScreen.y in 0f..maxHPx
            if (!onScreen) {
                val viewRect = galaxySafeRect(maxWPx, maxHPx)
                val safeCenterPoint = safeCenter(maxWPx, maxHPx)
                val centerX = safeCenterPoint.x
                val centerY = safeCenterPoint.y
                val dx = homeScreen.x - centerX
                val dy = homeScreen.y - centerY

                val halfPillWPx = with(density) { 42.dp.toPx() }
                val halfPillHPx = with(density) { 12.dp.toPx() }
                val clearancePx = with(density) { 6.dp.toPx() }
                val rampPx = with(density) { 28.dp.toPx() }
                val hudPx = (maxHPx / 640f) * safeHudScale
                val topBarBottomPx = ((tuner.topMarginDp +
                    maxOf(tuner.topBarHeightDp, tuner.resTrapezoidHeightDp, tuner.topButtonsSizeDp) + 8f) * hudPx)
                    .coerceIn(0f, viewRect.top)
                val minEdgeX = maxOf(viewRect.left + halfPillWPx + with(density) { 2.dp.toPx() }, with(density) { 52.dp.toPx() })
                val maxEdgeX = minOf(viewRect.right - halfPillWPx - with(density) { 2.dp.toPx() }, maxWPx - with(density) { 52.dp.toPx() })
                val minEdgeY = maxOf(topBarBottomPx + halfPillHPx + with(density) { 4.dp.toPx() }, with(density) { 26.dp.toPx() })
                val maxEdgeY = minOf(viewRect.bottom - halfPillHPx - with(density) { 4.dp.toPx() }, maxHPx - with(density) { 26.dp.toPx() })

                val measuredTopStart = actions?.topStartHudBoundsPx
                    ?.takeIf { it.width > 1f && it.height > 1f }
                    ?.translate(-mapRootOffsetPx.x, -mapRootOffsetPx.y)
                val measuredPrologue = actions?.prologueChipBoundsPx
                    ?.takeIf { it.width > 1f && it.height > 1f }
                    ?.translate(-mapRootOffsetPx.x, -mapRootOffsetPx.y)

                val estimatedObstacle: Rect? = if (showLabels) {
                    var stackBottomHudDp = (tuner.topMarginDp +
                        maxOf(tuner.topBarHeightDp, tuner.resTrapezoidHeightDp, tuner.topButtonsSizeDp) + 8f) +
                        30f + (tuner.galaxyTabsTopOffsetDp + tuner.galaxyTabsOffsetY).coerceAtLeast(0f)
                    val hasControlled = state.planets.any { it.ownerId == state.player.id || isRealFactionPlanet(it) }
                    if (showAlliances || showActivity) {
                        stackBottomHudDp += 48f
                    } else if (showCosmos && hasControlled) {
                        stackBottomHudDp += 32f
                    }
                    val hasCitadelOrCargoChip = galaxyCargoRoutes.isNotEmpty() ||
                        state.pirateCitadels.any { it.discoveredByPlayer && it.isActiveAt(now) }
                    if (hasCitadelOrCargoChip) stackBottomHudDp += 34f
                    if (state.activeRaids.any { it.arrivesAt > now }) stackBottomHudDp += 34f
                    if (prologueBannerVisible) {
                        val prologueTune = tuner.prologueChip
                        val chipH = maxOf(prologueTune.height, 36f) * prologueTune.scale.coerceIn(0.40f, 2.00f)
                        stackBottomHudDp += 6f + chipH + prologueTune.offsetY.coerceAtLeast(0f)
                    }
                    val estRightHudDp = 24f + (if (prologueBannerVisible) 268f else 236f) +
                        (if (prologueBannerVisible) tuner.prologueChip.offsetX.coerceAtLeast(0f) else 0f)
                    Rect(
                        left = 0f,
                        top = 0f,
                        right = (estRightHudDp * hudPx).coerceAtMost(maxWPx * 0.46f),
                        bottom = (stackBottomHudDp * hudPx).coerceAtMost(maxEdgeY - halfPillHPx),
                    )
                } else {
                    null
                }

                val topLeftObstacle: Rect? = when {
                    measuredTopStart != null || measuredPrologue != null -> {
                        val fallbackRight = if (prologueBannerVisible && measuredPrologue == null) {
                            estimatedObstacle?.right ?: 0f
                        } else {
                            0f
                        }
                        val fallbackBottom = if (prologueBannerVisible && measuredPrologue == null) {
                            estimatedObstacle?.bottom ?: 0f
                        } else {
                            0f
                        }
                        val right = maxOf(
                            measuredTopStart?.right ?: 0f,
                            measuredPrologue?.right ?: 0f,
                            fallbackRight,
                        ).coerceAtMost(maxWPx * 0.46f)
                        val bottom = maxOf(
                            measuredTopStart?.bottom ?: 0f,
                            measuredPrologue?.bottom ?: 0f,
                            fallbackBottom,
                        ).coerceAtMost((maxEdgeY - halfPillHPx).coerceAtLeast(minEdgeY))
                        if (right > 1f && bottom > 1f) Rect(0f, 0f, right, bottom) else null
                    }
                    else -> estimatedObstacle
                }

                val compassCenterPx = resolveGalaxyCompassCenterPx(
                    centerX = centerX,
                    centerY = centerY,
                    dx = dx,
                    dy = dy,
                    minX = minEdgeX,
                    maxX = maxEdgeX,
                    minY = minEdgeY,
                    maxY = maxEdgeY,
                    halfPillWPx = halfPillWPx,
                    halfPillHPx = halfPillHPx,
                    clearancePx = clearancePx,
                    rampPx = rampPx,
                    topLeftObstacle = topLeftObstacle,
                )
                val angleDeg = galaxyHomeDirectionDeg(
                    dx = homeScreen.x - compassCenterPx.x,
                    dy = homeScreen.y - compassCenterPx.y,
                    centerTolerancePx = 0f,
                ) ?: galaxyHomeDirectionDeg(dx, dy, centerTolerancePx = 0f) ?: 0f
                val edgeX = with(density) { compassCenterPx.x.toDp() }
                val edgeY = with(density) { compassCenterPx.y.toDp() }

                // Дистанция от центра обзора до дома в координатах галактики.
                val viewBaseX = centerX - compassPan.x / compassZoom
                val viewBaseY = centerY - compassPan.y / compassZoom
                val padX = viewRect.width * GALAXY_CLUSTER_PAD
                val padY = viewRect.height * GALAXY_CLUSTER_PAD
                val nx = ((viewBaseX - (viewRect.left + padX)) /
                    (viewRect.width - 2f * padX).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val ny = ((viewBaseY - (viewRect.top + padY)) /
                    (viewRect.height - 2f * padY).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val viewGx = bounds[0] + nx * (bounds[1] - bounds[0])
                val viewGy = bounds[2] + ny * (bounds[3] - bounds[2])
                val distance = hypot(homeSystem.x - viewGx, homeSystem.y - viewGy)

                Box(
                    modifier = Modifier
                        .offset(x = edgeX - 42.dp, y = edgeY - 11.dp)
                        .width(84.dp),
                ) {
                    VisorPressableBox(
                        onClick = { centerOnSystem(homeSystem, 1.35f) },
                        accent = accent,
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Canvas(
                                Modifier
                                    .size(9.dp)
                                    .graphicsLayer { rotationZ = angleDeg },
                            ) {
                                compassArrowPath.reset()
                                compassArrowPath.moveTo(size.width, size.height / 2f)
                                compassArrowPath.lineTo(0f, 0f)
                                compassArrowPath.lineTo(0f, size.height)
                                compassArrowPath.close()
                                drawPath(compassArrowPath, color = accent)
                            }
                            VisorText(
                                " ${String.format(Locale.US, "%.1f", distance)} св.г",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        // --- Панель навигации: поиск по системам/координатам и закладки ---
        if (navOpen) {
            // [V63j] Сдвигаем панель правее левого HUD-визора (~42–51 dp) и даём
            // запасной горизонтальный padding, чтобы вкладки и поле ввода не прижимались к краю.
            val navStartPad = with(density) { (maxHPx * 0.135f).toDp() }.coerceIn(56.dp, 68.dp)
            VisorPanel(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = navStartPad, top = 128.dp)
                    .width(284.dp),
                accent = accent,
                consumeClicks = true,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                frameRes = R.drawable.hud_modal_frame_compact,
            ) {
                VisorModalHeader(
                    title = when (navTab) {
                        GalaxyNavTab.COLONIES -> "КОЛОНИИ"
                        GalaxyNavTab.SEARCH -> "ПОИСК"
                        GalaxyNavTab.BOOKMARKS -> "ЗАКЛАДКИ"
                    },
                    hudIcon = when (navTab) {
                        GalaxyNavTab.COLONIES -> HudIcons.NavBase
                        GalaxyNavTab.SEARCH -> HudIcons.Search
                        GalaxyNavTab.BOOKMARKS -> HudIcons.Bookmark
                    },
                    accent = accent,
                    onClose = { navOpen = false },
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorTab(
                        label = "Колонии",
                        selected = navTab == GalaxyNavTab.COLONIES,
                        // Сброс строки поиска: координаты из «Поиска» не должны
                        // прятать колонии под «НИЧЕГО НЕ НАЙДЕНО».
                        onClick = { navTab = GalaxyNavTab.COLONIES; query = "" },
                        accent = accent,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                    )
                    VisorTab(
                        label = "Поиск",
                        selected = navTab == GalaxyNavTab.SEARCH,
                        onClick = { navTab = GalaxyNavTab.SEARCH; query = "" },
                        accent = accent,
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                    )
                    VisorTab(
                        label = "Закладки",
                        selected = navTab == GalaxyNavTab.BOOKMARKS,
                        onClick = { navTab = GalaxyNavTab.BOOKMARKS; query = "" },
                        accent = accent,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                if (navTab != GalaxyNavTab.BOOKMARKS) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .background(VisorColors.BgDeep, RoundedCornerShape(2.dp))
                            .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(2.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        if (query.isEmpty()) {
                            VisorText(
                                if (navTab == GalaxyNavTab.COLONIES) {
                                    "ФИЛЬТР ПО СИСТЕМЕ ИЛИ КОЛОНИИ"
                                } else {
                                    "ИМЯ ИЛИ КООРД. · 12.4, -8.1"
                                },
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = VisorType.telemetry.copy(color = VisorColors.TextPrimary),
                            cursorBrush = SolidColor(VisorColors.AccentHighlight),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (navTab == GalaxyNavTab.COLONIES) {
                    // [V27-12] Мои колонии: тап по строке центрирует карту на
                    // системе колонии и закрывает панель.
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .heightIn(max = 132.dp),
                    ) {
                        if (filteredColonies.isEmpty()) {
                            item {
                                VisorText(
                                    if (colonyRows.isEmpty()) "СВОИХ КОЛОНИЙ НЕТ" else "НИЧЕГО НЕ НАЙДЕНО",
                                    style = VisorType.micro,
                                    color = VisorColors.TextSecondary,
                                )
                            }
                        }
                        items(filteredColonies, key = { it.first.id }) { (planet, system) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(planet.id, system.id) {
                                        detectTapGestures {
                                            centerOnSystem(system, 1.6f)
                                            navOpen = false
                                        }
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.NavBase,
                                    tint = accent,
                                    size = 12.dp,
                                )
                                Column(Modifier.weight(1f)) {
                                    VisorText(
                                        planet.name.uppercase(Locale.US),
                                        style = VisorType.micro,
                                        color = VisorColors.TextPrimary,
                                        maxLines = 1,
                                    )
                                    VisorText(
                                        "${system.name.uppercase(Locale.US)} · ШТАБ ${planet.hqLevel}",
                                        style = VisorType.micro.copy(fontSize = 7.sp),
                                        color = VisorColors.TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                                VisorIcon(
                                    imageVector = VisorIcons.NavGalaxy,
                                    tint = VisorColors.TextDim,
                                    size = 10.dp,
                                )
                            }
                        }
                    }
                }

                val rows = if (navTab == GalaxyNavTab.SEARCH) searchResults else bookmarkSystems
                // [V34-07] Результаты «Поиска» и «Закладки» рисуются одним
                // списком; раньше условие `== BOOKMARKS` оставляло поиск пустым.
                if (navTab != GalaxyNavTab.COLONIES) LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .heightIn(max = 116.dp),
                ) {
                    if (rows.isEmpty()) {
                        item {
                            VisorText(
                                when {
                                    navTab != GalaxyNavTab.SEARCH -> "ЗАКЛАДОК НЕТ"
                                    query.isBlank() -> "ВВЕДИТЕ ИМЯ ИЛИ КООРДИНАТЫ"
                                    else -> "НИЧЕГО НЕ НАЙДЕНО"
                                },
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 2.dp),
                            )
                        }
                    }
                    items(rows, key = { it.id }) { system ->
                        val bookmarked = system.id in bookmarks
                        val isOwn = system.id in ownSystemIds
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .pointerInput(system.id) {
                                        detectTapGestures { centerOnSystem(system, 1.6f) }
                                    }
                                    .padding(end = 4.dp),
                            ) {
                                Column {
                                    VisorText(
                                        system.name.uppercase(Locale.US),
                                        style = VisorType.micro,
                                        color = if (isOwn) accent else VisorColors.TextPrimary,
                                        maxLines = 1,
                                    )
                                    val tag = allianceTagBySystem[system.id]
                                    VisorText(
                                        buildString {
                                            append(String.format(Locale.US, "%.1f, %.1f", system.x, system.y))
                                            if (!tag.isNullOrBlank()) append(" · @${tag.uppercase(Locale.US)}")
                                        },
                                        style = VisorType.micro.copy(fontSize = 7.sp),
                                        color = VisorColors.TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                            VisorIconButton(
                                icon = VisorIcons.Star,
                                contentDescription = if (bookmarked) "Убрать из закладок" else "В закладки",
                                onClick = {
                                    bookmarks = if (bookmarked) bookmarks - system.id else bookmarks + system.id
                                },
                                accent = if (bookmarked) VisorColors.Warning else VisorColors.TextSecondary,
                                size = 24.dp,
                            )
                        }
                    }
                }
            }
        }

        if (showHeaderLabel) {
            Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 44.dp)) {
                VisorText(
                    "ГАЛАКТИКА · ${state.systems.size} СИСТЕМ · ${String.format(Locale.US, "×%.2f", zoomScale)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        }

        // [V24-20] Телеметрия демо-галактики: FPS и число видимых систем.
        if (demoMode) {
            val total = demoTotal.coerceAtLeast(state.systems.size)
            LaunchedEffect(Unit) {
                var frames = 0
                var windowStart = 0L
                while (true) {
                    withFrameNanos { frameTime ->
                        if (windowStart == 0L) windowStart = frameTime
                        frames += 1
                        val elapsed = frameTime - windowStart
                        if (elapsed >= 500_000_000L) {
                            demoFps = ((frames * 1_000_000_000L) / elapsed).toInt()
                            frames = 0
                            windowStart = frameTime
                        }
                    }
                }
            }
            val visible = remember(
                state.systems, zoomScale, panOffset, maxWPx, maxHPx, demoMode,
            ) {
                if (!demoMode || maxWPx <= 1f || maxHPx <= 1f) {
                    0
                } else {
                    state.systems.count { system ->
                        projectSystem(system, maxWPx, maxHPx, zoomScale, panOffset)
                            .isOnScreen(maxWPx, maxHPx, 12f)
                    }
                }
            }
            // [V27-11] Телеметрия ушла вниз вправо и получила подложку: на
            // прежнем верхнем месте счётчик FPS наезжал на имена систем.
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 12.dp, bottom = 92.dp)
                    .background(VisorColors.BgDeep.copy(alpha = 0.82f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                VisorText(
                    "ДЕМО $total · FPS $demoFps · ВИДНО $visible/$total",
                    style = VisorType.micro,
                    color = VisorColors.AccentHighlight,
                )
            }
        }
    }
}

@Preview(name = "Карта галактики 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Карта галактики 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewGalaxyMap800x360() {
    val now = 1_700_000_090_000L
    val player = PlayerProfile(id = "p1", nickname = "Капитан", faction = Faction.AEGIS)
    val rival = PlayerProfile(id = "p2", nickname = "Соперник", faction = Faction.XYLAR)
    val systems = listOf(
        StarSystem("s1", "Helios", -24.0, -8.0),
        StarSystem("s2", "Vega Port", -18.0, 4.0),
        StarSystem("s3", "Xylar", -10.0, -14.0),
        StarSystem("s4", "Tarsis", -4.0, 2.0),
        StarSystem("s5", "Nyx Gate", 6.0, -10.0),
        StarSystem("s6", "Orion Spur", 12.0, 6.0),
        StarSystem("s7", "Cinder", 20.0, -4.0),
        StarSystem("s8", "Halcyon", 26.0, 10.0),
        StarSystem("s9", "Rift", 2.0, 14.0),
        StarSystem("s10", "Дальний", -20.0, 16.0),
    )
    val planets = listOf(
        Planet("pl1", "s1", "p1", "Helios Prime", Biome.TERRAN, capitalFaction = Faction.AEGIS),
        Planet("pl2", "s2", "p1", "Vega Port", Biome.ICE),
        Planet("pl3", "s6", "p2", "Orion Spur", Biome.DESERT),
    )
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        GalaxyMapLayer(
            state = GameState(player = player, systems = systems, planets = planets, otherPlayers = listOf(rival)),
            accent = VisorColors.AccentPrimary,
            now = now,
            modifier = Modifier.fillMaxSize(),
        )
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
    // [V27-08] Красный только пока ремонт реально нужен (`integrity < 100` или
    // флаг повреждения захвата). Тогда после ремонта до 100% маркер снова нормальный.
    if (CaptureDamage.needsRepair(slot)) return VisorColors.Danger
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
            // [V29-02] Непрозрачная глубоко-синяя подложка: при переходе в
            // ГАЛАКТИКУ не бывает кадра чистого чёрного, пока карта готовит
            // первый кадр. Градиент совпадает с фоном `GalaxyMapLayer`.
            drawRect(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0A1728), VisorColors.BgDeep),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = maxOf(size.width, size.height) * 0.9f,
                ),
            )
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
