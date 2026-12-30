package com.voidalliances.app.ui

import com.voidalliances.app.R
import com.voidalliances.app.render.CrossSystemLeg
import com.voidalliances.app.render.ProjectionSnapshot
import com.voidalliances.app.render.SceneLayout
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.rememberProjectionFrame
import com.voidalliances.app.render.rememberProjectionSnapshotState
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.model.AiSkirmishKind
import com.voidalliances.core.model.AllianceRules
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarClass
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
    val snapshotState = rememberProjectionSnapshotState(projection, active = showCallouts)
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
    projectionActive: Boolean = showLabels,
) {
    val ownPlanet = remember(state.planets, state.player.id) {
        state.planets.firstOrNull { it.ownerId == state.player.id }
    }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val system = remember(state.systems, activeSystemId) {
        activeSystemId?.let { state.system(it) }
    }
    // Ступень разведки налётов по лучшему сканеру империи ([RaidIntel]).
    val raidScannerLevel = remember(state.planets, state.player.id) {
        RaidIntel.empireScannerLevel(state.planets, state.player.id)
    }
    // [V44] Размер подписей планет и флотов карты системы из `HUD & 3D TUNER`.
    val mapLabelScale = com.voidalliances.app.ui.hud.LocalHudTuner.current
        .mapLabelTextScale.coerceIn(0.5f, 2.5f)
    // [V62e-7b] Подписи карты: SansSerif, ровный трекинг и табличные цифры.
    val mapLabelStyle = remember(mapLabelScale) {
        VisorType.micro.copy(
            fontSize = VisorType.micro.fontSize * mapLabelScale,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.4.sp,
            fontFeatureSettings = "tnum",
        )
    }

    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection, active = projectionActive)

    val planets = remember(state.planets, activeSystemId) {
        state.planets.filter { it.systemId == activeSystemId }
    }
    val anomalyTimeBucket = if (state.anomalies.isEmpty()) 0L else now / 1_000L
    val anomalies = remember(state.anomalies, activeSystemId, anomalyTimeBucket) {
        state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
    }
    val missions = remember(state.fleets, state.planets, state.anomalies, activeSystemId) {
        state.missionsInSystem(activeSystemId)
    }
    val stationedFleetPlanets = remember(state.planets, activeSystemId) {
        state.stationedFleetPlanetsInSystem(activeSystemId)
    }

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
    val ownPlanet = remember(state.planets, state.player.id) {
        state.planets.firstOrNull { it.ownerId == state.player.id }
    }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection)
    val planets = remember(state.planets, activeSystemId) {
        state.planets.filter { it.systemId == activeSystemId }
    }
    val anomalyTimeBucket = if (state.anomalies.isEmpty()) 0L else now / 1_000L
    val anomalies = remember(state.anomalies, activeSystemId, anomalyTimeBucket) {
        state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight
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
                AnomalyType.GAS_ANOMALY -> VisorIcons.ResourceGas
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

/** [V64e/V65a/V66b-1] Предвычисленная мини-телеметрия и подписи звёздной системы (0 аллокаций в кадре). */
private data class GalaxySystemTelemetry(
    val totalPlanets: Int,
    val ownPlanets: Int,
    val rivalPlanets: Int,
    val stationedCombatShips: Int,
    val hasCarrier: Boolean,
    val activeAnomalies: Int,
    val hasIncomingRaid: Boolean,
    val hasRealFaction: Boolean,
    val isAlly: Boolean,
    val isPirate: Boolean,
    val aiAllianceSlot: Int,
    val checkpoint: HyperCheckpoint,
    val isOuterStar: Boolean,
    val upperName: String,
    val subLabelMid: String,
    val subLabelNear: String,
)

/** Зона влияния альянса (центр, радиус и палитра в координатах галактики). */
private data class GalaxyAllianceZone(
    val tag: String,
    val gx: Double,
    val gy: Double,
    val radius: Double,
    val own: Boolean,
    val color: Color,
    val paletteSlot: Int,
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

/** [V69b] Маршрут активной стычки ИИ-альянсов на 2D-карте Галактики (0 аллокаций в Canvas). */
private data class GalaxyAiSkirmishRoute(
    val fromIdx: Int,
    val toIdx: Int,
    val color: Color,
    val departedAtMs: Long,
    val resolvesAtMs: Long,
    val tag: String,
)

/** Подпись фона (сектор, зона альянса): ставится последней и только на свободное место. */
private data class GalaxyBackdropLabel(
    val text: String,
    val x: Float,
    val y: Float,
    val style: TextStyle,
    val color: Color,
    val minTopY: Float = Float.NaN,
)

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
 * [V65a/V66b-1] Светящийся звёздный узел галактики уровня Visor HUD Concept:
 * многослойный мягкий ореол по спектральному классу [StarClass] (0 аллокаций Brush в кадре),
 * оптические затухающие лучи, горячее ядро и наклонные эллиптические кольца-орбиты.
 */
private fun DrawScope.drawSpectralStar(
    center: Offset,
    visual: GalaxyStarVisual,
    lod: GalaxyZoomLod,
    ownerColor: Color,
    hasOwnColony: Boolean,
    selected: Boolean,
    isHome: Boolean,
    cache: GalaxyAtmosphereCache,
    nowMs: Long = 0L,
    /** [V44] Масштаб узлов из `HUD & 3D TUNER`. */
    nodeScale: Float = 1f,
    /** [V44] Прозрачность контуров системы из `HUD & 3D TUNER`. */
    borderAlpha: Float = 1f,
    /** Детерминированный угол наклона орбитальных колечек. */
    tiltSeed: Float = 0f,
    /** [V47] `1f` — внешняя звезда с усиленным свечением и кольцами. */
    outerBoost: Float = 0f,
    /** Плавное приглушение внешней орбиты при проявлении радиальной телеметрии на ближнем зуме. */
    telemetryAlpha: Float = 0f,
) {
    val clampedNodeScale = nodeScale.coerceIn(0.4f, 2.4f)
    val scale = when (lod) {
        GalaxyZoomLod.MACRO -> 0.86f
        GalaxyZoomLod.SECTOR -> 1.04f
        GalaxyZoomLod.TACTICAL -> 1.22f
    } * clampedNodeScale
    val coreR = (visual.coreRadiusDp.coerceIn(3.2f, 5.0f).dp.toPx()) * scale
    val haloR = (visual.haloRadiusDp.coerceIn(10f, 16f) * 1.46f).dp.toPx() * scale * (1.0f + 0.14f * outerBoost)
    val ringAlpha = borderAlpha.coerceIn(0f, 1f)
    val tiltDeg = -23f + ((tiltSeed % 46f) + 46f) % 46f

    val wideBrush = when (visual.starClass) {
        StarClass.G -> cache.starWarmWideBrush
        StarClass.K -> cache.starOrangeWideBrush
        StarClass.M -> cache.starRedWideBrush
        StarClass.F -> cache.starYellowWhiteWideBrush
        StarClass.A -> cache.starCoolWideBrush
        StarClass.PULSAR -> cache.starPulsarWideBrush
        StarClass.BINARY -> cache.starCoolWideBrush
    }
    val midBrush = when (visual.starClass) {
        StarClass.G -> cache.starWarmMidBrush
        StarClass.K -> cache.starOrangeMidBrush
        StarClass.M -> cache.starRedMidBrush
        StarClass.F -> cache.starYellowWhiteMidBrush
        StarClass.A -> cache.starCoolMidBrush
        StarClass.PULSAR -> cache.starCoolMidBrush
        StarClass.BINARY -> cache.starBinaryMidBrush
    }
    val innerBrush = if (visual.isWarm) cache.starWarmInnerBrush else cache.starCoolInnerBrush

    // 1) Широкий атмосферный ореол (мягко вплавляет звезду в туманность).
    val wideCoronaR = haloR * (1.40f + 0.16f * outerBoost + if (isHome) 0.16f else 0f)
    val wideAlpha = (0.86f + 0.14f * outerBoost + if (isHome) 0.10f else 0f).coerceAtMost(1f)
    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = tiltDeg, pivot = Offset.Zero)
        scale(scaleX = wideCoronaR * 1.12f, scaleY = wideCoronaR * 0.90f, pivot = Offset.Zero)
    }) {
        drawCircle(brush = wideBrush, radius = 1f, center = Offset.Zero, alpha = wideAlpha)
    }

    // 2) Средняя спектральная корона.
    withTransform({
        translate(left = center.x, top = center.y)
        scale(scaleX = haloR, scaleY = haloR, pivot = Offset.Zero)
    }) {
        drawCircle(brush = midBrush, radius = 1f, center = Offset.Zero)
    }
    // 3) Внутреннее горячее свечение.
    val innerCoronaR = haloR * (0.62f + if (isHome) 0.10f else 0f)
    withTransform({
        translate(left = center.x, top = center.y)
        scale(scaleX = innerCoronaR, scaleY = innerCoronaR, pivot = Offset.Zero)
    }) {
        drawCircle(brush = innerBrush, radius = 1f, center = Offset.Zero)
    }

    // 4) [V65a] Наклонные тонкие эллиптические кольца-орбиты вокруг звезды.
    val orbitColor = when {
        hasOwnColony || selected -> ownerColor
        else -> visual.secondaryColor
    }
    if (ringAlpha > 0.02f) {
        val maxOuterOrbitRx = (18.4.dp.toPx() * clampedNodeScale).coerceAtLeast(12.dp.toPx())
        val rx1 = (coreR * 2.28f)
            .coerceAtLeast(9.8.dp.toPx() * scale.coerceAtMost(1.35f))
            .coerceAtMost(maxOuterOrbitRx * 0.72f)
        val ry1 = rx1 * 0.40f
        val rx2 = (rx1 * 1.38f).coerceAtMost(maxOuterOrbitRx)
        val ry2 = rx2 * 0.38f
        val telemetryDamp = 1f - 0.24f * telemetryAlpha.coerceIn(0f, 1f)

        if (lod != GalaxyZoomLod.MACRO) {
            val rx0 = rx1 * 0.66f
            val ry0 = rx0 * 0.44f
            withTransform({ rotate(degrees = tiltDeg - 10f, pivot = center) }) {
                drawOval(
                    color = orbitColor.copy(alpha = (0.34f * ringAlpha).coerceAtMost(0.54f)),
                    topLeft = Offset(center.x - rx0, center.y - ry0),
                    size = Size(rx0 * 2f, ry0 * 2f),
                    style = cache.starOrbitInnerStroke,
                )
            }
        }

        val alpha1 = ((if (lod == GalaxyZoomLod.MACRO) 0.52f else 0.76f) * ringAlpha)
            .times(1f + 0.18f * outerBoost)
            .coerceAtMost(0.90f)
        withTransform({ rotate(degrees = tiltDeg, pivot = center) }) {
            drawOval(
                color = orbitColor.copy(alpha = alpha1),
                topLeft = Offset(center.x - rx1, center.y - ry1),
                size = Size(rx1 * 2f, ry1 * 2f),
                style = cache.starOrbitPrimaryStroke,
            )
            if (lod != GalaxyZoomLod.MACRO) {
                val orbAngle = (tiltSeed * 0.031f) % (2f * PI.toFloat())
                val ox = center.x + cos(orbAngle) * rx1
                val oy = center.y + sin(orbAngle) * ry1
                drawCircle(
                    color = Color.White.copy(alpha = (alpha1 * 0.88f).coerceAtMost(0.86f)),
                    radius = 1.15.dp.toPx(),
                    center = Offset(ox, oy),
                )
            }
        }

        val alpha2 = ((if (lod == GalaxyZoomLod.MACRO) 0.34f else 0.52f) * ringAlpha * telemetryDamp)
            .times(1f + 0.18f * outerBoost)
            .coerceAtMost(0.76f)
        withTransform({ rotate(degrees = tiltDeg + 13f, pivot = center) }) {
            drawOval(
                color = orbitColor.copy(alpha = alpha2),
                topLeft = Offset(center.x - rx2, center.y - ry2),
                size = Size(rx2 * 2f, ry2 * 2f),
                style = cache.starOrbitSecondaryStroke,
            )
            if (lod == GalaxyZoomLod.TACTICAL) {
                val orbAngle2 = ((tiltSeed * 0.019f) + 2.2f) % (2f * PI.toFloat())
                val ox2 = center.x + cos(orbAngle2) * rx2
                val oy2 = center.y + sin(orbAngle2) * ry2
                drawCircle(
                    color = orbitColor.copy(alpha = (alpha2 * 1.1f).coerceAtMost(0.80f)),
                    radius = 1.0.dp.toPx(),
                    center = Offset(ox2, oy2),
                )
            }
        }
    }

    // 5) Плавные затухающие оптические лучи звезды (единичный Brush, 0 аллокаций).
    val rayH = haloR * (if (lod == GalaxyZoomLod.MACRO) 1.25f else 1.58f)
    val rayV = rayH * 0.68f
    val rayThick = 1.15.dp.toPx()
    withTransform({
        translate(left = center.x - rayH * 0.5f, top = center.y)
        scale(scaleX = rayH, scaleY = 1f, pivot = Offset.Zero)
    }) {
        drawRect(
            brush = cache.starRayBrush,
            topLeft = Offset(0f, -rayThick * 0.5f),
            size = Size(1f, rayThick),
            alpha = 0.74f,
        )
    }
    withTransform({
        translate(left = center.x, top = center.y - rayV * 0.5f)
        rotate(degrees = 90f, pivot = Offset.Zero)
        scale(scaleX = rayV, scaleY = 1f, pivot = Offset.Zero)
    }) {
        drawRect(
            brush = cache.starRayBrush,
            topLeft = Offset(0f, -rayThick * 0.42f),
            size = Size(1f, rayThick * 0.84f),
            alpha = 0.54f,
        )
    }

    when (visual.starClass) {
        StarClass.BINARY -> {
            val dx = haloR * 0.28f
            val dy = dx * 0.36f
            drawCircle(visual.coreColor, radius = coreR * 0.72f, center = Offset(center.x - dx, center.y - dy))
            drawCircle(Color.White.copy(alpha = 0.94f), radius = coreR * 0.38f, center = Offset(center.x - dx, center.y - dy))
            drawCircle(visual.secondaryColor, radius = coreR * 0.56f, center = Offset(center.x + dx, center.y + dy))
            drawCircle(Color.White.copy(alpha = 0.85f), radius = coreR * 0.26f, center = Offset(center.x + dx, center.y + dy))
        }

        StarClass.PULSAR -> {
            val pulse = 0.78f + 0.22f * sin(((nowMs % 1600L).toFloat() / 1600f) * (2f * PI.toFloat()))
            val beam = haloR * 1.48f * pulse
            val beamThick = 1.55.dp.toPx()
            withTransform({
                translate(left = center.x, top = center.y)
                rotate(degrees = tiltDeg - 28f, pivot = Offset.Zero)
                translate(left = -beam, top = 0f)
                scale(scaleX = beam * 2f, scaleY = 1f, pivot = Offset.Zero)
            }) {
                drawRect(
                    brush = cache.starRayBrush,
                    topLeft = Offset(0f, -beamThick * 0.5f),
                    size = Size(1f, beamThick),
                    alpha = 0.92f,
                )
            }
            drawCircle(visual.haloColor.copy(alpha = 0.55f * pulse), radius = coreR * 1.35f, center = center)
            drawCircle(visual.coreColor, radius = coreR * 0.86f, center = center)
            drawCircle(Color.White, radius = coreR * 0.48f, center = center)
        }

        else -> {
            val rCore = if (lod == GalaxyZoomLod.MACRO) coreR * 0.78f else coreR
            drawCircle(visual.coreColor, radius = rCore, center = center)
            drawCircle(Color.White.copy(alpha = 0.95f), radius = rCore * 0.52f, center = center)
        }
    }

    if (hasOwnColony && ringAlpha > 0.02f) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.68f * ringAlpha),
            radius = coreR + 4.2.dp.toPx(),
            center = center,
            style = cache.starColonyRingStroke,
        )
    }
    if (isHome && ringAlpha > 0.02f) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.50f * ringAlpha),
            radius = coreR + 7.2.dp.toPx(),
            center = center,
            style = cache.starHomeRingStroke,
        )
    }
    if (selected && ringAlpha > 0.02f) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.88f * ringAlpha),
            radius = coreR + 10.6.dp.toPx(),
            center = center,
            style = cache.starSelectedRingStroke,
        )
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
    // Навигация: поиск с фильтрами, закладки, перебор домашней системы и колоний.
    var navTab by remember { mutableStateOf(GalaxyNavTab.SEARCH) }
    var navOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf(GalaxySearchFilter.ALL) }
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
    val starVisuals = remember(state.systems) {
        state.systems.associate { it.id to GalaxyStarVisuals.forClass(it.starClass) }
    }
    val allianceTagBySystem = remember(state.alliances, state.planets) {
        val memberTag = HashMap<String, String>()
        state.alliances.forEach { alliance ->
            val tag = alliance.tag.ifBlank { alliance.name }
            alliance.members.forEach { member ->
                if (member.playerId.isNotBlank() && !AllianceRules.isPirateId(member.playerId)) {
                    memberTag[member.playerId] = tag
                }
            }
        }
        val result = HashMap<String, String>()
        state.planets.forEach { planet ->
            val owner = planet.ownerId ?: return@forEach
            val tag = memberTag[owner] ?: return@forEach
            if (result[planet.systemId] == null) result[planet.systemId] = tag
        }
        result
    }
    val allianceSlotBySystem = remember(state.alliances, state.planets, state.player.id) {
        val memberSlot = HashMap<String, Int>()
        state.alliances.forEach { alliance ->
            val isPlayerAlliance = alliance.members.any { it.playerId == state.player.id }
            if (isPlayerAlliance) return@forEach
            val slot = GalaxyAlliancePalette.paletteSlot(alliance)
            alliance.members.forEach { member ->
                if (member.playerId.isNotBlank() && !AllianceRules.isPirateId(member.playerId)) {
                    memberSlot[member.playerId] = slot
                }
            }
        }
        val result = HashMap<String, Int>()
        state.planets.forEach { planet ->
            val owner = planet.ownerId ?: return@forEach
            val slot = memberSlot[owner] ?: return@forEach
            if (result[planet.systemId] == null) result[planet.systemId] = slot
        }
        result
    }
    val allianceColorBySystem = remember(allianceSlotBySystem, state.alliances, state.planets, state.player.id, accent) {
        val result = HashMap<String, Color>()
        allianceSlotBySystem.forEach { (sysId, slot) ->
            result[sysId] = GalaxyAlliancePalette.colorForSlot(slot)
        }
        val playerAllianceIds = state.alliances
            .firstOrNull { a -> a.members.any { it.playerId == state.player.id } }
            ?.members?.map { it.playerId }?.toSet().orEmpty()
        state.planets.forEach { planet ->
            val owner = planet.ownerId ?: return@forEach
            if (owner in playerAllianceIds && planet.systemId !in result) {
                result[planet.systemId] = if (owner == state.player.id) accent else VisorColors.VesperaAccent
            }
        }
        result
    }
    val allianceZones = remember(state.alliances, state.planets, state.systems, state.player.id, accent) {
        val byId = state.systems.associateBy { it.id }
        state.alliances.mapNotNull { alliance ->
            val memberIds = alliance.members
                .map { it.playerId }
                .filter { it.isNotBlank() && !AllianceRules.isPirateId(it) }
                .toSet()
            val owned = state.planets
                .filter { it.ownerId != null && it.ownerId in memberIds }
                .mapNotNull { byId[it.systemId] }
                .distinctBy { it.id }
            if (owned.isEmpty()) return@mapNotNull null
            val gx = owned.map { it.x }.average()
            val gy = owned.map { it.y }.average()
            val radius = owned.maxOf { hypot(it.x - gx, it.y - gy) }.coerceAtLeast(5.0)
            val isOwn = state.player.id in memberIds
            val slot = GalaxyAlliancePalette.paletteSlot(alliance)
            GalaxyAllianceZone(
                tag = alliance.tag.ifBlank { alliance.name },
                gx = gx,
                gy = gy,
                radius = radius * 1.38,
                own = isOwn,
                color = GalaxyAlliancePalette.colorForAlliance(alliance, isOwn, accent),
                paletteSlot = slot,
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

    // Порядок подписей: важные системы (выбранная, SOL, чокпоинты, свои, закладки) ставятся первыми.
    val labelOrder = remember(state.systems, ownSystemIds, homeSystemId, selectedSystemId, bookmarks) {
        state.systems.sortedWith(
            compareBy<StarSystem> {
                when {
                    it.id == selectedSystemId -> 0
                    it.id == homeSystemId -> 1
                    it.checkpoint != HyperCheckpoint.NONE -> 2
                    it.id in ownSystemIds -> 3
                    it.id in bookmarks -> 4
                    else -> 5
                }
            }.thenBy { it.id },
        )
    }

    // Гиперсеть: используем канонические `state.hyperlanes` из ядра (`V66a-1`),
    // а при их отсутствии (демо 300 систем / старый сейв) строим детерминированный граф.
    val hyperlanes = remember(state.systems, state.hyperlanes, systemsById) {
        if (state.hyperlanes.isNotEmpty()) {
            state.hyperlanes.mapNotNull { lane ->
                val a = systemsById[lane.fromSystemId] ?: return@mapNotNull null
                val b = systemsById[lane.toSystemId] ?: return@mapNotNull null
                a to b
            }
        } else {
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
                val extraNeighbors = if (sys.size > GalaxyZoomLodResolver.DENSE_SYSTEM_THRESHOLD) 1 else 2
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
                        .take(extraNeighbors)
                    nearest.forEach { v ->
                        edges += if (u < v) u to v else v to u
                    }
                }
                edges.map { (u, v) -> sys[u] to sys[v] }
            }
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
    val systemColors = remember(state.systems, planetsBySystem, state.player, alliedMemberIds, allianceColorBySystem, accent) {
        state.systems.associate { s ->
            val sysPlanets = planetsBySystem[s.id].orEmpty()
            val color = when {
                sysPlanets.any { it.ownerId == state.player.id } -> accent
                sysPlanets.any { it.ownerId != null && it.ownerId in alliedMemberIds } -> VisorColors.VesperaAccent
                allianceColorBySystem[s.id] != null -> allianceColorBySystem.getValue(s.id)
                isPirateControlledSystem(s, sysPlanets) -> VisorColors.PirateRaid
                sysPlanets.any { isRealFactionPlanet(it) } -> VisorColors.RivalAccent
                else -> VisorColors.TextDim
            }
            s.id to color
        }
    }

    // [V64e/V65a/V66b-1] Предвычисленная радиальная мини-телеметрия и подписи по системам (0 аллокаций в кадре).
    val systemTelemetryById = remember(
        state.systems,
        planetsBySystem,
        anomaliesBySystem,
        raidsBySystem,
        allianceTagBySystem,
        allianceSlotBySystem,
        alliedMemberIds,
        starVisuals,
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
            var isAlly = false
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
                    else -> {
                        if (planet.ownerId != null && planet.ownerId in alliedMemberIds) {
                            isAlly = true
                        }
                        if (isRealFactionPlanet(planet) && !AllianceRules.isPirateId(planet.ownerId)) {
                            rivalCount++
                        }
                    }
                }
            }
            val activeAnomalies = anomaliesBySystem[s.id].orEmpty().count { it.isActiveAt(now) }
            val incomingRaid = raidsBySystem[s.id].orEmpty().any { it.arrivesAt > now }
            val isPirate = ownCount == 0 && !isAlly && rivalCount == 0 && isPirateControlledSystem(s, sysPlanets)
            val aiSlot = allianceSlotBySystem[s.id] ?: -1
            val upperName = s.name.uppercase(Locale.US)
            val tag = allianceTagBySystem[s.id]?.takeIf { it.isNotBlank() }?.let { "@${it.uppercase(Locale.US)}" }
            val cpShort = when (s.checkpoint) {
                HyperCheckpoint.WARP_RELAY -> "РЕЛЕ"
                HyperCheckpoint.PIRATE_CITADEL -> "ЦИТАДЕЛЬ"
                HyperCheckpoint.NONE -> null
            }
            val starShort = (starVisuals[s.id] ?: GalaxyStarVisuals.forClass(s.starClass)).shortBadge
            val subMid = buildString {
                if (tag != null) append(tag)
                if (cpShort != null) {
                    if (isNotEmpty()) append(" · ")
                    append(cpShort)
                } else if (isPirate && isEmpty()) {
                    append("ПИРАТЫ")
                }
            }.trimEnd(' ', '·')
            val subNear = buildString {
                if (s.gridCode.isNotBlank()) {
                    append(s.gridCode)
                    append(" · ")
                }
                append(starShort)
                append(" · ")
                append(sysPlanets.size)
                append(" пл")
                if (cpShort != null) {
                    append(" · ")
                    append(cpShort)
                } else if (tag != null) {
                    append(" · ")
                    append(tag)
                } else if (isPirate) {
                    append(" · ПИРАТЫ")
                }
                if (activeAnomalies > 0) {
                    append(" · ")
                    append(activeAnomalies)
                    append(" анм")
                }
            }.trimEnd(' ', '·')
            s.id to GalaxySystemTelemetry(
                totalPlanets = sysPlanets.size,
                ownPlanets = ownCount,
                rivalPlanets = rivalCount,
                stationedCombatShips = stationedCombat,
                hasCarrier = hasCarrier,
                activeAnomalies = activeAnomalies,
                hasIncomingRaid = incomingRaid,
                hasRealFaction = (ownCount > 0 || rivalCount > 0) && !isPirate,
                isAlly = ownCount == 0 && isAlly,
                isPirate = isPirate,
                aiAllianceSlot = aiSlot,
                checkpoint = s.checkpoint,
                isOuterStar = upperName in GALAXY_OUTER_STARS,
                upperName = upperName,
                subLabelMid = subMid,
                subLabelNear = subNear,
            )
        }
    }

    // [V65a] Предвычисленный кэш атмосферы, органических мембран и буферов экранных проекций (0 аллокаций в кадре).
    val atmosphereCache = rememberGalaxyAtmosphereCache(
        accent = accent,
        labelScale = tuner.galaxyLabelScale,
    )
    val systemIndexById = remember(state.systems) {
        val map = HashMap<String, Int>(state.systems.size * 2)
        state.systems.forEachIndexed { idx, sys -> map[sys.id] = idx }
        map
    }
    val hyperlanesIndexed = remember(hyperlanes, systemIndexById) {
        hyperlanes.mapNotNull { (fromSys, toSys) ->
            val u = systemIndexById[fromSys.id] ?: return@mapNotNull null
            val v = systemIndexById[toSys.id] ?: return@mapNotNull null
            u to v
        }
    }
    val labelOrderIndices = remember(labelOrder, systemIndexById) {
        IntArray(labelOrder.size) { idx -> systemIndexById[labelOrder[idx].id] ?: -1 }
    }
    val sysScreenX = remember(state.systems.size) { FloatArray(state.systems.size) }
    val sysScreenY = remember(state.systems.size) { FloatArray(state.systems.size) }
    val systemMembraneShapes = remember(state.systems) {
        state.systems.associate { s -> s.id to createOrganicMembraneShape(s.id, controlPoints = 10) }
    }
    val allianceMembraneShapes = remember(allianceZones) {
        allianceZones.associate { z -> z.tag to createOrganicMembraneShape("alliance:${z.tag}", controlPoints = 11) }
    }
    val reusableLabelCollider = remember { GalaxyLabelCollider(96) }
    val reusableBackdropLabels = remember { ArrayList<GalaxyBackdropLabel>(16) }
    val reusableZonePath = remember { Path() }
    val reusableArcPath = remember { Path() }
    val reusableShapePath = remember { Path() }
    val compassArrowPath = remember { Path() }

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

    // [V66b-1] Межзвёздные авто-маршруты снабжения (A → B, A ↔ B и на паузе).
    val galaxyAutoRoutes = remember(state.player.cargoAutoRoutes, state.planets, systemsById, systemIndexById) {
        buildGalaxyAutoRouteEdges(
            routes = state.player.cargoAutoRoutes,
            planets = state.planets,
            systemsById = systemsById,
            systemIndexById = systemIndexById,
        )
    }

    // [V69b] Активные стычки ИИ-альянсов и переиспользуемый пунктир (0 аллокаций в Canvas).
    val aiSkirmishDashStroke = remember(density) {
        Stroke(
            width = with(density) { 1.35.dp.toPx() },
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(
                    with(density) { 5.dp.toPx() },
                    with(density) { 4.dp.toPx() },
                ),
                0f,
            ),
        )
    }
    val aiSkirmishRoutes = remember(state.aiSkirmishes, state.alliances, systemIndexById) {
        if (state.aiSkirmishes.isEmpty()) {
            emptyList()
        } else {
            val alliancesById = state.alliances.associateBy { it.id }
            state.aiSkirmishes.mapNotNull { skirmish ->
                val fromIdx = systemIndexById[skirmish.fromSystemId] ?: return@mapNotNull null
                val toIdx = systemIndexById[skirmish.toSystemId] ?: return@mapNotNull null
                if (fromIdx == toIdx) return@mapNotNull null
                val alliance = alliancesById[skirmish.attackerAllianceId]
                val leaderFaction = alliance?.member(skirmish.attackerLeaderId)?.faction
                    ?: alliance?.member(alliance.leaderId)?.faction
                val color = when {
                    skirmish.kind == AiSkirmishKind.PIRATE_RAID -> VisorColors.PirateRaid
                    leaderFaction == Faction.AEGIS -> GalaxyAlliancePalette.AEGIS_ACCORD
                    leaderFaction == Faction.VESPERA -> GalaxyAlliancePalette.VESPERA_COMPACT
                    leaderFaction == Faction.XYLAR -> GalaxyAlliancePalette.XYLAR_VANGUARD
                    alliance != null -> GalaxyAlliancePalette.colorForSlot(GalaxyAlliancePalette.paletteSlot(alliance))
                    else -> GalaxyAlliancePalette.FALLBACK_RIVAL
                }
                val tag = when (skirmish.kind) {
                    AiSkirmishKind.RELAY_CONTEST -> "РЕЛЕ"
                    AiSkirmishKind.PIRATE_RAID -> "РЕЙД"
                    AiSkirmishKind.BORDER_RAID -> "СТЫЧКА"
                }
                GalaxyAiSkirmishRoute(
                    fromIdx = fromIdx,
                    toIdx = toIdx,
                    color = color,
                    departedAtMs = skirmish.departedAtMs,
                    resolvesAtMs = skirmish.resolvesAtMs,
                    tag = tag,
                )
            }
        }
    }

    // [V66b-1/V67c] Результаты поиска с быстрыми фильтрами; квантизация `now` (5с)
    // исключает перефильтрацию 300 систем каждые 500 мс.
    val galaxyAnomalyTimeBucket = if (anomaliesBySystem.isEmpty()) 0L else now / 5_000L
    val searchRows = remember(
        query,
        searchFilter,
        state.systems,
        planetsBySystem,
        anomaliesBySystem,
        ownSystemIds,
        allianceTagBySystem,
        allianceColorBySystem,
        galaxyAnomalyTimeBucket,
        accent,
    ) {
        filterGalaxySearchRows(
            systems = state.systems,
            planetsBySystem = planetsBySystem,
            anomaliesBySystem = anomaliesBySystem,
            ownSystemIds = ownSystemIds,
            allianceTagBySystem = allianceTagBySystem,
            allianceColorBySystem = allianceColorBySystem,
            nowMs = now,
            query = query,
            filter = searchFilter,
            accent = accent,
        )
    }
    val bookmarkRows = remember(
        bookmarks,
        systemsById,
        planetsBySystem,
        anomaliesBySystem,
        ownSystemIds,
        allianceTagBySystem,
        allianceColorBySystem,
        galaxyAnomalyTimeBucket,
        accent,
    ) {
        val list = bookmarks.mapNotNull { systemsById[it] }
        filterGalaxySearchRows(
            systems = list,
            planetsBySystem = planetsBySystem,
            anomaliesBySystem = anomaliesBySystem,
            ownSystemIds = ownSystemIds,
            allianceTagBySystem = allianceTagBySystem,
            allianceColorBySystem = allianceColorBySystem,
            nowMs = now,
            query = "",
            filter = GalaxySearchFilter.ALL,
            accent = accent,
        )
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
    val citadelTimeBucket = if (state.pirateCitadels.isEmpty()) 0L else now / 5_000L
    val activeDiscoveredCitadels = remember(state.pirateCitadels, citadelTimeBucket) {
        state.pirateCitadels.filter { it.discoveredByPlayer && it.isActiveAt(now) }
    }
    val tapCitadels by rememberUpdatedState(activeDiscoveredCitadels)
    val tapBookmarks by rememberUpdatedState(bookmarks)

    var mapRootOffsetPx by remember { mutableStateOf(Offset.Zero) }
    val prologueStatus = remember(
        state.planets,
        state.fleets,
        state.techTree,
        state.contracts.standings,
        state.player.claimedPrologueSteps,
        state.player.prologueDismissed,
        state.player.hasDispatchedFleet,
        state.balanceConfig.prologue,
    ) { PrologueTracker.status(state) }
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
            val lodProfile = GalaxyZoomLodResolver.resolve(zoom, state.systems.size, demoMode)
            val lod = lodProfile.lod
            val margin = 48.dp.toPx()

            // Переиспользуемый примитивный коллайдер подписей (0 аллокаций в кадре).
            val labelCollider = reusableLabelCollider
            labelCollider.clear()
            val backdropLabels = reusableBackdropLabels
            backdropLabels.clear()

            val labelPad = 4.5.dp.toPx()
            val labelPadY = 1.5.dp.toPx()
            val screenPad = 4.dp.toPx()
            // [V25-03 / V51] Единая безопасная область карты между верхним баром/вкладками и нижним доком.
            val viewRect = galaxySafeRect(w, h)
            val safeLeft = viewRect.left
            val safeTop = viewRect.top
            val safeRight = viewRect.right
            val safeBottom = viewRect.bottom

            // [V65a] Однократная проекция всех систем на текущий кадр (0 аллокаций Offset-массивов).
            val projPadX = viewRect.width * GALAXY_CLUSTER_PAD
            val projPadY = viewRect.height * GALAXY_CLUSTER_PAD
            val projSpanW = viewRect.width - 2f * projPadX
            val projSpanH = viewRect.height - 2f * projPadY
            val projCx = viewRect.left + viewRect.width * 0.5f
            val projCy = viewRect.top + viewRect.height * 0.5f
            val invSpanGx = 1.0 / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)
            val invSpanGy = 1.0 / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)
            for (i in state.systems.indices) {
                val sys = state.systems[i]
                val nx = ((sys.x - bounds[0]) * invSpanGx).coerceIn(0.0, 1.0).toFloat()
                val ny = ((sys.y - bounds[2]) * invSpanGy).coerceIn(0.0, 1.0).toFloat()
                val baseX = viewRect.left + projPadX + nx * projSpanW
                val baseY = viewRect.top + projPadY + ny * projSpanH
                sysScreenX[i] = projCx + (baseX - projCx) * zoom + pan.x
                sysScreenY[i] = projCy + (baseY - projCy) * zoom + pan.y
            }

            fun isScreenPointVisible(px: Float, py: Float, cullMargin: Float): Boolean =
                px >= -cullMargin && py >= -cullMargin && px <= w + cullMargin && py <= h + cullMargin

            /**
             * Ставит подпись у [topY] без покадровых `TextStyle.copy(...)` и без аллокаций `Rect`.
             * Возвращает нижнюю границу размещённой подписи (`Float.NaN`, если не поместилась).
             */
            fun drawLabel(
                text: String,
                centerX: Float,
                topY: Float,
                style: TextStyle,
                color: Color,
                pill: Boolean = false,
                attempts: Int = 1,
                altTopY: Float = Float.NaN,
            ): Float {
                if (text.isEmpty()) return Float.NaN
                val layout = textMeasurer.measure(
                    text = text,
                    style = style,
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
                var placedTop = Float.NaN
                val maxAttempts = attempts.coerceIn(1, 4)
                val candL = left - labelPad
                val candR = left + tw + labelPad
                for (attempt in 0 until maxAttempts) {
                    val candT = top + attempt * (th + labelPadY)
                    val candB = candT + th
                    if (candB > safeBottom || candR > safeRight) break
                    if (!labelCollider.overlaps(candL, candT - labelPadY, candR, candB + labelPadY)) {
                        placedTop = candT
                        labelCollider.add(candL, candT - labelPadY, candR, candB + labelPadY)
                        break
                    }
                }
                // [V67b] Запасная позиция (над звездой): если подпись под соседней звездой
                // пересекается в коллайдере, пробуем разместить её сверху без наезда.
                if (!placedTop.isFinite() && altTopY.isFinite()) {
                    val altT = (altTopY - th).coerceIn(safeTop, (safeBottom - th).coerceAtLeast(safeTop))
                    val altB = altT + th
                    if (altB <= safeBottom && candR <= safeRight &&
                        !labelCollider.overlaps(candL, altT - labelPadY, candR, altB + labelPadY)
                    ) {
                        placedTop = altT
                        labelCollider.add(candL, altT - labelPadY, candR, altB + labelPadY)
                    }
                }
                if (!placedTop.isFinite()) return Float.NaN
                if (pill) {
                    drawRoundRect(
                        color = VisorColors.Panel.copy(alpha = 0.65f),
                        topLeft = Offset(candL, placedTop),
                        size = Size(candR - candL, th),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
                drawText(
                    textLayoutResult = layout,
                    color = color,
                    topLeft = Offset(left, placedTop),
                )
                return placedTop + th
            }

            /** Подпись фона: без плашки, с мягким 3-шаговым подбором свободной строки (0 аллокаций). */
            fun drawBackdropLabel(label: GalaxyBackdropLabel) {
                val layout = textMeasurer.measure(
                    text = label.text,
                    style = label.style,
                    maxLines = 1,
                    softWrap = false,
                )
                val tw = layout.size.width.toFloat()
                val th = layout.size.height.toFloat()
                val left = (label.x - tw / 2f)
                    .coerceAtLeast(safeLeft + screenPad)
                    .coerceAtMost((safeRight - tw - screenPad).coerceAtLeast(safeLeft + screenPad))
                val effectiveMinTop = if (label.minTopY.isFinite()) maxOf(safeTop, label.minTopY) else safeTop
                val maxTop = (safeBottom - th).coerceAtLeast(effectiveMinTop)
                val baseTop = label.y.coerceIn(effectiveMinTop, maxTop)
                val candL = left - labelPad
                val candR = left + tw + labelPad
                val pinnedNearTop = baseTop <= effectiveMinTop + 1f
                var placedTop = Float.NaN
                for (attempt in 0 until 3) {
                    val deltaY = when (attempt) {
                        0 -> 0f
                        1 -> if (pinnedNearTop) th + 3.dp.toPx() else -(th + 3.dp.toPx())
                        else -> if (pinnedNearTop) (th + 3.dp.toPx()) * 2f else th + 3.dp.toPx()
                    }
                    val candT = (baseTop + deltaY).coerceIn(effectiveMinTop, maxTop)
                    val candB = candT + th
                    if (!labelCollider.overlaps(candL, candT, candR, candB)) {
                        placedTop = candT
                        labelCollider.add(candL, candT, candR, candB)
                        break
                    }
                }
                if (!placedTop.isFinite()) return
                drawText(
                    textLayoutResult = layout,
                    color = label.color,
                    topLeft = Offset(left, placedTop),
                )
            }

            // --- 0. [V65a] Глубокая космическая бездна с мягким виньетированием к краям ---
            drawRect(color = Color(0xFF030711))
            val minDim = minOf(w, h)
            val maxDim = maxOf(w, h)
            withTransform({
                translate(left = cx + pan.x * 0.04f, top = cy + pan.y * 0.04f)
                rotate(degrees = -26f, pivot = Offset.Zero)
                scale(scaleX = maxDim * 0.78f, scaleY = minDim * 0.88f, pivot = Offset.Zero)
            }) {
                drawCircle(
                    brush = atmosphereCache.deepBackdropBrush,
                    radius = 1f,
                    center = Offset.Zero,
                )
            }

            // --- 1. [V65a] Объёмный диагональный рукав туманности и многослойное звёздное поле ---
            // На вкладках АЛЬЯНСЫ / АКТИВНОСТЬ оставляем приглушённую подложку космоса,
            // чтобы фон не проваливался в плоский цвет; на КОСМОС — полная слоистость.
            val cosmosNebulaBoost = if (showCosmos) 1f else 0.34f
            val zoomNebScale = 0.92f + (zoom - 1f) * 0.16f
            val clouds = atmosphereCache.clouds
            for (i in clouds.indices) {
                val cloud = clouds[i]
                if ((!showCosmos || !lodProfile.drawFullNebula) &&
                    cloud.role != GalaxyNebulaRole.SPINE && cloud.role != GalaxyNebulaRole.DEEP_VOID
                ) {
                    continue
                }
                val px = cloud.nx * w + pan.x * cloud.depth
                val py = cloud.ny * h + pan.y * cloud.depth
                val radius = cloud.radius * minDim * zoomNebScale
                val rx = radius * cloud.aspect
                val ry = (radius / cloud.aspect).coerceAtLeast(radius * 0.32f)
                val boundR = maxOf(rx, ry)
                if (!isScreenPointVisible(px, py, boundR)) continue
                val brush = when (cloud.role) {
                    GalaxyNebulaRole.SPINE ->
                        atmosphereCache.spineBrushes[cloud.brushIdx % atmosphereCache.spineBrushes.size]
                    GalaxyNebulaRole.FILAMENT ->
                        atmosphereCache.filamentBrushes[cloud.brushIdx % atmosphereCache.filamentBrushes.size]
                    GalaxyNebulaRole.DUST_RIFT ->
                        atmosphereCache.dustRiftBrush
                    GalaxyNebulaRole.EDGE_ACCENT ->
                        atmosphereCache.edgeAccentBrushes[cloud.brushIdx % atmosphereCache.edgeAccentBrushes.size]
                    GalaxyNebulaRole.DEEP_VOID ->
                        atmosphereCache.deepVoidBrushes[cloud.brushIdx % atmosphereCache.deepVoidBrushes.size]
                }
                val cloudAlpha = (cloud.alphaScale * cosmosNebulaBoost).coerceIn(0f, 1f)
                withTransform({
                    translate(left = px, top = py)
                    rotate(degrees = cloud.angleDeg, pivot = Offset.Zero)
                    scale(scaleX = rx, scaleY = ry, pivot = Offset.Zero)
                }) {
                    drawCircle(
                        brush = brush,
                        radius = 1f,
                        center = Offset.Zero,
                        alpha = cloudAlpha,
                    )
                }
            }

            // --- 2. [V65a/V66b-1] Детерминированный трёхслойный фон далёких звёзд (с LOD-шагом) ---
            val starRadiusLodScale = if (lod == GalaxyZoomLod.MACRO) 0.92f else 1.06f
            val fieldStarAlphaBoost = if (showCosmos) 1.0f else 0.42f
            val starStep = lodProfile.backgroundStarStep.coerceAtLeast(1)
            val fieldStars = atmosphereCache.fieldStars
            var fi = 0
            while (fi < fieldStars.size) {
                val star = fieldStars[fi]
                val px = ((star.nx * w + pan.x * star.depth) % w + w) % w
                val py = ((star.ny * h + pan.y * star.depth) % h + h) % h
                drawCircle(
                    color = star.color.copy(alpha = (star.alpha * fieldStarAlphaBoost).coerceAtMost(0.86f)),
                    radius = star.radiusPx * starRadiusLodScale,
                    center = Offset(px, py),
                )
                fi += starStep
            }
            if (showCosmos && lodProfile.drawFullNebula) {
                // Россыпь мелких звёздных скоплений вдоль самого диагонального рукава.
                val armStars = atmosphereCache.armMicroStars
                var ai = 0
                while (ai < armStars.size) {
                    val star = armStars[ai]
                    val px = ((star.nx * w + pan.x * star.depth) % w + w) % w
                    val py = ((star.ny * h + pan.y * star.depth) % h + h) % h
                    drawCircle(
                        color = star.color.copy(alpha = star.alpha),
                        radius = star.radiusPx * starRadiusLodScale,
                        center = Offset(px, py),
                    )
                    ai += starStep
                }
                // Редкие тёплые и ледяные далёкие звёздочки с мягким ореолом (с viewport culling).
                val haloStars = atmosphereCache.distantHaloStars
                for (i in haloStars.indices) {
                    val hs = haloStars[i]
                    val px = ((hs.nx * w + pan.x * hs.depth) % w + w) % w
                    val py = ((hs.ny * h + pan.y * hs.depth) % h + h) % h
                    val haloPx = hs.haloRadiusDp.dp.toPx() * starRadiusLodScale
                    if (!isScreenPointVisible(px, py, haloPx)) continue
                    val hBrush = if (hs.warm) atmosphereCache.haloStarWarmBrush else atmosphereCache.haloStarCoolBrush
                    withTransform({
                        translate(left = px, top = py)
                        scale(scaleX = haloPx, scaleY = haloPx, pivot = Offset.Zero)
                    }) {
                        drawCircle(
                            brush = hBrush,
                            radius = 1f,
                            center = Offset.Zero,
                            alpha = hs.alpha,
                        )
                    }
                    drawCircle(
                        color = Color.White.copy(alpha = (hs.alpha * 1.15f).coerceAtMost(0.92f)),
                        radius = hs.coreRadiusPx * starRadiusLodScale,
                        center = Offset(px, py),
                    )
                }
            }

            // --- 4. [V65a] Тактическая сетка секторов `A1..P24` без жёсткой внешней рамки ---
            // Убран внешний прямоугольный контур (`col = 0/24`, `row = 0/16`), а внутренние
            // линии и крайние подписи мягко затухают к периферии галактического поля.
            run {
                val borderAlpha = tuner.galaxyBorderAlpha.coerceIn(0f, 1f)
                val gridMinorAlpha = (0.052f * borderAlpha * if (lod == GalaxyZoomLod.MACRO) 0.72f else 1f)
                    .coerceAtMost(0.072f)
                val gridMajorAlpha = (0.105f * borderAlpha * if (lod == GalaxyZoomLod.MACRO) 0.76f else 1f)
                    .coerceAtMost(0.135f)
                if (gridMinorAlpha > 0.004f) {
                    val gridLeft = projCx + ((viewRect.left + projPadX - 0.25f * projSpanW) - projCx) * zoom + pan.x
                    val gridRight = projCx + ((viewRect.left + projPadX + 1.25f * projSpanW) - projCx) * zoom + pan.x
                    val gridTop = projCy + ((viewRect.top + projPadY - 0.25f * projSpanH) - projCy) * zoom + pan.y
                    val gridBottom = projCy + ((viewRect.top + projPadY + 1.25f * projSpanH) - projCy) * zoom + pan.y
                    val gridW = (gridRight - gridLeft).coerceAtLeast(1f)
                    val gridH = (gridBottom - gridTop).coerceAtLeast(1f)
                    val cellW = (gridW / GALAXY_SECTOR_GRID_COLS).coerceAtLeast(1f)
                    val cellH = (gridH / GALAXY_SECTOR_GRID_ROWS).coerceAtLeast(1f)
                    val minorStroke = 0.55.dp.toPx()
                    val majorStroke = 0.80.dp.toPx()

                    if (gridBottom >= -2f && gridTop <= h + 2f) {
                        for (col in 1 until GALAXY_SECTOR_GRID_COLS) {
                            val x = gridLeft + col * cellW
                            if (x < -2f || x > w + 2f) continue
                            val featherX = galaxyGridEdgeFeather(col.toFloat() / GALAXY_SECTOR_GRID_COLS.toFloat())
                            val major = col % 4 == 0
                            val baseAlpha = (if (major) gridMajorAlpha else gridMinorAlpha) * (0.18f + 0.82f * featherX)
                            if (baseAlpha <= 0.003f) continue
                            val strokeW = if (major) majorStroke else minorStroke
                            withTransform({
                                translate(left = x, top = gridTop)
                                scale(scaleX = 1f, scaleY = gridH, pivot = Offset.Zero)
                            }) {
                                drawRect(
                                    brush = if (major) atmosphereCache.gridVertMajorBrush else atmosphereCache.gridVertMinorBrush,
                                    topLeft = Offset(-strokeW * 0.5f, 0f),
                                    size = Size(strokeW, 1f),
                                    alpha = baseAlpha,
                                )
                            }
                        }
                    }

                    if (gridRight >= -2f && gridLeft <= w + 2f) {
                        for (row in 1 until GALAXY_SECTOR_GRID_ROWS) {
                            val y = gridTop + row * cellH
                            if (y < -2f || y > h + 2f) continue
                            val featherY = galaxyGridEdgeFeather(row.toFloat() / GALAXY_SECTOR_GRID_ROWS.toFloat())
                            val major = row % 4 == 0
                            val baseAlpha = (if (major) gridMajorAlpha else gridMinorAlpha) * (0.18f + 0.82f * featherY)
                            if (baseAlpha <= 0.003f) continue
                            val strokeW = if (major) majorStroke else minorStroke
                            withTransform({
                                translate(left = gridLeft, top = y)
                                scale(scaleX = gridW, scaleY = 1f, pivot = Offset.Zero)
                            }) {
                                drawRect(
                                    brush = if (major) atmosphereCache.gridHorizMajorBrush else atmosphereCache.gridHorizMinorBrush,
                                    topLeft = Offset(0f, -strokeW * 0.5f),
                                    size = Size(1f, strokeW),
                                    alpha = baseAlpha,
                                )
                            }
                        }
                    }

                    // Плавное затухание подписей секторов на экстремальных зумах и к периферии поля.
                    val fadeIn = ((zoom - 0.72f) / 0.38f).coerceIn(0f, 1f)
                    val fadeOut = (1f - ((zoom - 2.35f) / 0.55f).coerceIn(0f, 0.48f))
                    val sectorLabelBaseAlpha = (0.27f * fadeIn * fadeOut * borderAlpha).coerceIn(0f, 0.29f)
                    if (showLabels && sectorLabelBaseAlpha > 0.025f) {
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
                        val labelTable = atmosphereCache.sectorLabelTable
                        clipRect(safeLeft, safeTop, safeRight, safeBottom) {
                            for (row in minRow..maxRow) {
                                if (row % rowStep != 0) continue
                                val ly = gridTop + row * cellH + insetY
                                if (ly < safeTop || ly > safeBottom - 10.dp.toPx()) continue
                                val fy = galaxyGridEdgeFeather((row + 0.5f) / GALAXY_SECTOR_GRID_ROWS.toFloat())
                                for (col in minCol..maxCol) {
                                    if (col % colStep != 0) continue
                                    val lx = gridLeft + col * cellW + insetX
                                    if (lx < safeLeft || lx > safeRight - 18.dp.toPx()) continue
                                    val fx = galaxyGridEdgeFeather((col + 0.5f) / GALAXY_SECTOR_GRID_COLS.toFloat())
                                    val peripheralWeight = (0.24f + 0.76f * (fx * fy)).coerceIn(0f, 1f)
                                    val cellAlpha = sectorLabelBaseAlpha * peripheralWeight
                                    if (cellAlpha < 0.03f) continue
                                    val code = labelTable[row][col]
                                    val layout = textMeasurer.measure(
                                        text = code,
                                        style = atmosphereCache.sectorLabelStyle,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    drawText(
                                        textLayoutResult = layout,
                                        color = VisorColors.TextSecondary,
                                        alpha = cellAlpha,
                                        topLeft = Offset(lx, ly),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- 4b. [V65a/V66b-1] Органические мягкие мембраны контроля фракций ---
            // В MACRO-режиме на плотной карте (300 систем) отключаются — остаются только крупные
            // мембраны альянсов/империи. Пираты строго без мембран.
            val borderAlphaGlobal = tuner.galaxyBorderAlpha.coerceIn(0f, 1f)
            val zoneStrokeAlpha = if (showAlliances) 0.44f else 0.28f
            val zoneFillAlpha = if (showAlliances) 0.68f else 0.36f
            val clusterDensityScale = 1f / (1f + 0.0046f * (state.systems.size - 12).coerceAtLeast(0))
            val minMembraneR = (36.dp.toPx() * clusterDensityScale).coerceAtLeast(16.dp.toPx())
            val maxMembraneR = 184.dp.toPx() * clusterDensityScale.coerceAtLeast(0.55f)
            val baseMembranePx = 58.dp.toPx() * clusterDensityScale *
                zoom.coerceIn(0.70f, 2.25f) * tuner.galaxyNodeScale.coerceIn(0.6f, 1.8f)
            val membraneR = baseMembranePx.coerceIn(minMembraneR, maxMembraneR)

            if (lodProfile.drawSystemMembranes) {
                for (i in state.systems.indices) {
                    val system = state.systems[i]
                    val tel = systemTelemetryById[system.id] ?: continue
                    if (!tel.hasRealFaction || tel.isPirate) continue
                    if ((showAlliances || lod == GalaxyZoomLod.MACRO) && system.id in allianceCoveredSystemIds) continue
                    val shape = systemMembraneShapes[system.id] ?: continue
                    val px = sysScreenX[i]
                    val py = sysScreenY[i]
                    val cullR = membraneR * shape.maxRadiusFactor * 1.32f
                    if (!isScreenPointVisible(px, py, cullR)) continue
                    val p = Offset(px, py)
                    val own = tel.ownPlanets > 0
                    val isAlly = tel.isAlly
                    val aiSlot = tel.aiAllianceSlot
                    val color = when {
                        own -> accent
                        isAlly -> VisorColors.VesperaAccent
                        aiSlot in atmosphereCache.membraneFillAi.indices -> GalaxyAlliancePalette.colorForSlot(aiSlot)
                        else -> systemColors[system.id] ?: VisorColors.RivalAccent
                    }
                    val outerGlowBrush = when {
                        own -> atmosphereCache.membraneOuterGlowOwn
                        isAlly -> atmosphereCache.membraneOuterGlowAlly
                        aiSlot in atmosphereCache.membraneOuterGlowAi.indices -> atmosphereCache.membraneOuterGlowAi[aiSlot]
                        else -> atmosphereCache.membraneOuterGlowRival
                    }
                    val fillBrush = when {
                        own -> atmosphereCache.membraneFillOwn
                        isAlly -> atmosphereCache.membraneFillAlly
                        aiSlot in atmosphereCache.membraneFillAi.indices -> atmosphereCache.membraneFillAi[aiSlot]
                        else -> atmosphereCache.membraneFillRival
                    }
                    // [V67b] В режиме КОСМОС (без слоя АЛЬЯНСЫ) убираем плотные 4-слойные
                    // цветные круги ИИ-альянсов — оставляем только лёгкий ненавязчивый ореол владения.
                    if (!showAlliances && lod != GalaxyZoomLod.MACRO) {
                        val subtleHaloR = membraneR * 0.56f
                        withTransform({
                            translate(left = px, top = py)
                            scale(scaleX = subtleHaloR, scaleY = subtleHaloR * 0.94f, pivot = Offset.Zero)
                        }) {
                            drawCircle(
                                brush = outerGlowBrush,
                                radius = 1f,
                                center = Offset.Zero,
                                alpha = if (own) 0.42f else 0.26f,
                            )
                        }
                        continue
                    }
                    // 1) Очень мягкое внешнее свечение территории.
                    val haloR = membraneR * 1.24f
                    withTransform({
                        translate(left = px, top = py)
                        scale(scaleX = haloR, scaleY = haloR * 0.94f, pivot = Offset.Zero)
                    }) {
                        drawCircle(
                            brush = outerGlowBrush,
                            radius = 1f,
                            center = Offset.Zero,
                            alpha = 0.64f,
                        )
                    }
                    // 2) Мягкая градиентная заливка к центру/краю точно по форме органического сплайна.
                    withTransform({
                        translate(left = px, top = py)
                        scale(scaleX = membraneR, scaleY = membraneR, pivot = Offset.Zero)
                    }) {
                        drawPath(
                            path = shape.unitPath,
                            brush = fillBrush,
                            alpha = zoneFillAlpha,
                        )
                    }
                    // 3) Тонкий светящийся контур цвета империи/фракции + мягкий ореол штриха.
                    if (borderAlphaGlobal > 0.02f) {
                        val membrane = shape.buildScreenPath(p, membraneR, reusableZonePath)
                        drawPath(
                            path = membrane,
                            color = color.copy(alpha = (zoneStrokeAlpha * 0.14f * borderAlphaGlobal).coerceAtMost(0.09f)),
                            style = atmosphereCache.membraneOuterGlowStroke,
                        )
                        drawPath(
                            path = membrane,
                            color = color.copy(alpha = (zoneStrokeAlpha * 0.28f * borderAlphaGlobal).coerceAtMost(0.16f)),
                            style = atmosphereCache.membraneMidGlowStroke,
                        )
                        drawPath(
                            path = membrane,
                            color = color.copy(alpha = (zoneStrokeAlpha * borderAlphaGlobal).coerceAtMost(0.50f)),
                            style = atmosphereCache.membraneRimStroke,
                        )
                        drawPath(
                            path = membrane,
                            color = Color.White.copy(alpha = (zoneStrokeAlpha * 0.24f * borderAlphaGlobal).coerceAtMost(0.18f)),
                            style = atmosphereCache.membraneCoreStroke,
                        )
                    }
                }
            }

            // --- 5. Органические мембраны 3 смешанных ИИ-альянсов и альянса игрока ---
            if (showAlliances || lod == GalaxyZoomLod.MACRO) {
                val borderAlpha = borderAlphaGlobal
                val allianceModeBoost = if (showAlliances) 0.66f else 0.56f
                val spanX = (0.60f * w) / (bounds[1] - bounds[0]).toFloat().coerceAtLeast(1e-3f)
                val spanY = (0.50f * h) / (bounds[3] - bounds[2]).toFloat().coerceAtLeast(1e-3f)
                for (i in allianceZones.indices) {
                    val zone = allianceZones[i]
                    val shape = allianceMembraneShapes[zone.tag] ?: continue
                    val p = projectPoint(zone.gx, zone.gy, w, h, zoom, pan)
                    val r = (zone.radius.toFloat() * (spanX + spanY) * 0.5f * zoom).coerceAtLeast(38.dp.toPx())
                    val cullR = r * shape.maxRadiusFactor * 1.32f
                    if (!isScreenPointVisible(p.x, p.y, cullR)) continue
                    val color = zone.color
                    val outerGlowBrush = when {
                        zone.own -> atmosphereCache.membraneOuterGlowOwn
                        zone.paletteSlot in atmosphereCache.membraneOuterGlowAi.indices ->
                            atmosphereCache.membraneOuterGlowAi[zone.paletteSlot]
                        else -> atmosphereCache.membraneOuterGlowRival
                    }
                    val fillBrush = when {
                        zone.own -> atmosphereCache.membraneFillOwn
                        zone.paletteSlot in atmosphereCache.membraneFillAi.indices ->
                            atmosphereCache.membraneFillAi[zone.paletteSlot]
                        else -> atmosphereCache.membraneFillRival
                    }
                    withTransform({
                        translate(left = p.x, top = p.y)
                        scale(scaleX = r * 1.24f, scaleY = r * 1.16f, pivot = Offset.Zero)
                    }) {
                        drawCircle(brush = outerGlowBrush, radius = 1f, center = Offset.Zero, alpha = allianceModeBoost)
                    }
                    withTransform({
                        translate(left = p.x, top = p.y)
                        scale(scaleX = r, scaleY = r, pivot = Offset.Zero)
                    }) {
                        drawPath(path = shape.unitPath, brush = fillBrush, alpha = 0.82f * allianceModeBoost)
                    }
                    if (borderAlpha > 0.02f) {
                        val organic = shape.buildScreenPath(p, r, reusableZonePath)
                        drawPath(
                            path = organic,
                            color = color.copy(alpha = 0.07f * borderAlpha * allianceModeBoost),
                            style = atmosphereCache.membraneOuterGlowStroke,
                        )
                        drawPath(
                            path = organic,
                            color = color.copy(alpha = 0.14f * borderAlpha * allianceModeBoost),
                            style = atmosphereCache.membraneMidGlowStroke,
                        )
                        drawPath(
                            path = organic,
                            color = color.copy(alpha = 0.46f * borderAlpha * allianceModeBoost),
                            style = atmosphereCache.membraneRimStroke,
                        )
                        drawPath(
                            path = organic,
                            color = Color.White.copy(alpha = 0.16f * borderAlpha * allianceModeBoost),
                            style = atmosphereCache.membraneCoreStroke,
                        )
                    }
                    if (showLabels && lod != GalaxyZoomLod.TACTICAL) {
                        // [V67b/V68b-2] Подпись альянса (`◆ AEGS`, `◆ VESP`, `◆ XYLR`): зажата строго ниже
                        // верхней полосы ресурсов и пилюли `Термо/FPS` (`safeTop + 30.dp`), а у нижней
                        // кромки поднимается внутрь зоны, не уходя под верхний HUD.
                        val minAllianceTop = (safeTop + 30.dp.toPx())
                            .coerceAtMost((safeBottom - 18.dp.toPx()).coerceAtLeast(safeTop))
                        val maxAllianceTop = (safeBottom - 16.dp.toPx()).coerceAtLeast(minAllianceTop)
                        val belowY = p.y + r * 0.64f + 4.dp.toPx()
                        val preferredY = if (belowY + 18.dp.toPx() > safeBottom) {
                            p.y - r * 0.48f
                        } else {
                            belowY
                        }
                        val safeAllianceY = preferredY.coerceIn(minAllianceTop, maxAllianceTop)
                        backdropLabels.add(
                            GalaxyBackdropLabel(
                                text = "◆ ${zone.tag.uppercase(Locale.US)}",
                                x = p.x.coerceIn(safeLeft + 28.dp.toPx(), safeRight - 28.dp.toPx()),
                                y = safeAllianceY,
                                style = atmosphereCache.allianceBackdropStyle,
                                color = color.copy(alpha = 0.92f),
                                minTopY = minAllianceTop,
                            ),
                        )
                    }
                }
            }

            // --- 6. [V65a/V66b-1] Гиперлинии: в MACRO лёгкие тонкие нити без блума (0 аллокаций) ---
            run {
                val lineAlpha = (tuner.galaxyLineAlpha.coerceIn(0f, 1f) *
                    if (lod == GalaxyZoomLod.MACRO) 0.76f else 1f).coerceIn(0f, 1f)
                if (lineAlpha > 0.01f) {
                    if (lodProfile.lightweightHyperlanes) {
                        val thinStroke = 0.75.dp.toPx()
                        val macroLaneColor = Color(0xFF72C2EC).copy(alpha = (0.30f * lineAlpha).coerceIn(0f, 1f))
                        for (i in hyperlanesIndexed.indices) {
                            val (u, v) = hyperlanesIndexed[i]
                            val x1 = sysScreenX[u]
                            val y1 = sysScreenY[u]
                            val x2 = sysScreenX[v]
                            val y2 = sysScreenY[v]
                            if (!isGalaxySegmentVisible(x1, y1, x2, y2, w, h, margin)) continue
                            drawLine(
                                color = macroLaneColor,
                                start = Offset(x1, y1),
                                end = Offset(x2, y2),
                                strokeWidth = thinStroke,
                            )
                        }
                    } else {
                        val strokeW = (if (lod == GalaxyZoomLod.TACTICAL) 1.05.dp else 0.85.dp).toPx()
                        val glowW = (if (lod == GalaxyZoomLod.TACTICAL) 3.0.dp else 2.2.dp).toPx()
                        for (i in hyperlanesIndexed.indices) {
                            val (u, v) = hyperlanesIndexed[i]
                            val x1 = sysScreenX[u]
                            val y1 = sysScreenY[u]
                            val x2 = sysScreenX[v]
                            val y2 = sysScreenY[v]
                            if (!isGalaxySegmentVisible(x1, y1, x2, y2, w, h, margin)) continue
                            val fromSys = state.systems[u]
                            val toSys = state.systems[v]
                            val fromTel = systemTelemetryById[fromSys.id]
                            val toTel = systemTelemetryById[toSys.id]
                            val startTerm = when {
                                fromTel != null && fromTel.ownPlanets > 0 -> atmosphereCache.hyperlaneTerminalOwnBrush
                                fromTel != null && fromTel.isAlly -> atmosphereCache.hyperlaneTerminalAllyBrush
                                fromTel != null && fromTel.rivalPlanets > 0 -> atmosphereCache.hyperlaneTerminalRivalBrush
                                else -> atmosphereCache.hyperlaneTerminalNeutralBrush
                            }
                            val endTerm = when {
                                toTel != null && toTel.ownPlanets > 0 -> atmosphereCache.hyperlaneTerminalOwnBrush
                                toTel != null && toTel.isAlly -> atmosphereCache.hyperlaneTerminalAllyBrush
                                toTel != null && toTel.rivalPlanets > 0 -> atmosphereCache.hyperlaneTerminalRivalBrush
                                else -> atmosphereCache.hyperlaneTerminalNeutralBrush
                            }
                            drawGalaxyHyperlane(
                                p1 = Offset(x1, y1),
                                p2 = Offset(x2, y2),
                                lineAlpha = lineAlpha,
                                strokeW = strokeW,
                                glowW = glowW,
                                startTerminalBrush = startTerm,
                                endTerminalBrush = endTerm,
                                cache = atmosphereCache,
                            )
                        }
                    }
                }
            }

            // --- 7. [V62e-4c] Маршруты и маркеры флотов игрока (вкл. цитадели) ---
            for (i in galaxyMissionRoutes.indices) {
                val route = galaxyMissionRoutes[i]
                val mission = route.mission
                val a = projectPoint(route.startGx, route.startGy, w, h, zoom, pan)
                val b = projectPoint(route.endGx, route.endGy, w, h, zoom, pan)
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

                if (lod != GalaxyZoomLod.MACRO && isScreenPointVisible(px, py, 64.dp.toPx())) {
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
                        )
                    }
                }
            }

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
                    if (lod != GalaxyZoomLod.MACRO && isScreenPointVisible(px, py, skirmishVisibleMargin)) {
                        clipRect(safeLeft, safeTop, safeRight, safeBottom) {
                            drawLabel(
                                text = route.tag,
                                centerX = px,
                                topY = py - skirmishLabelOffsetY,
                                style = atmosphereCache.missionTagStyle,
                                color = route.color,
                                attempts = 2,
                            )
                        }
                    }
                }
            }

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
                            drawLabel(text = text, centerX = lx, topY = ly, style = style, color = col, attempts = 2)
                        },
                    )
                }
            }

            // --- 8. Спектральные звёзды `StarClass`, чокпоинты и пиратский фронтир (с viewport culling) ---
            val telemetryAlpha = ((zoom - 0.92f) / 0.23f).coerceIn(0f, 1f)
            val nodeScaleClamped = tuner.galaxyNodeScale.coerceIn(0.6f, 1.8f)
            for (i in state.systems.indices) {
                val system = state.systems[i]
                val px = sysScreenX[i]
                val py = sysScreenY[i]
                val visual = starVisuals[system.id] ?: GalaxyStarVisuals.forClass(system.starClass)
                val starCullR = (visual.haloRadiusDp * 2.4f + 16f).dp.toPx() * nodeScaleClamped
                if (!isScreenPointVisible(px, py, starCullR)) continue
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

            // --- 8c. [V64e / V63c-03] Радиальная мини-телеметрия вокруг звёзд на среднем/ближнем зуме ---
            if (lodProfile.drawRadialTelemetry && telemetryAlpha > 0.04f) {
                val baseStroke = atmosphereCache.telemetryBaseStroke
                val carrierStroke = atmosphereCache.telemetryCarrierStroke
                val minTelR = (22.5.dp.toPx() * nodeScaleClamped).coerceAtLeast(20.dp.toPx())
                val maxTelR = (35.dp.toPx() * nodeScaleClamped).coerceAtLeast(minTelR)
                for (i in state.systems.indices) {
                    val system = state.systems[i]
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
                    if (!isScreenPointVisible(px, py, telR + 8.dp.toPx())) continue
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

            // --- 9. Варп-маяки (средний и ближний зум, с viewport culling) ---
            if (lod != GalaxyZoomLod.MACRO && showActivity && state.warpBeacons.isNotEmpty()) {
                val beaconCull = 24.dp.toPx()
                for (i in state.systems.indices) {
                    val system = state.systems[i]
                    val beacon = state.warpBeacons[system.id] ?: continue
                    if (!beacon.isOperational(WarpBeaconState.DEFAULT_INTEGRITY_FLOOR)) continue
                    val cxSys = sysScreenX[i]
                    val cySys = sysScreenY[i]
                    if (!isScreenPointVisible(cxSys, cySys, beaconCull)) continue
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

            // --- 10. Пиратские цитадели: крупные цели на любом зуме (0 аллокаций filter) ---
            val citadelPulse = ((now % 1800L).toFloat() / 1800f)
            val citadelCull = 44.dp.toPx()
            for (i in state.pirateCitadels.indices) {
                val citadel = state.pirateCitadels[i]
                if (!citadel.discoveredByPlayer || !citadel.isActiveAt(now)) continue
                val p = projectPoint(citadel.gx, citadel.gy, w, h, zoom, pan)
                if (!isScreenPointVisible(p.x, p.y, citadelCull)) continue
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
                        )
                    }
                }
            }

            // --- 11. Подписи систем: 3-уровневый LOD, жёсткий бюджет, bounding-box отсечение и 0 аллокаций ---
            if (showLabels) {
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
                        val system = state.systems[sysIdx]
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
                                )
                            }
                        }
                    }

                    // --- 12. Подписи фона: секторы и зоны альянсов — только на свободном месте ---
                    for (i in 0 until backdropLabels.size) {
                        drawBackdropLabel(backdropLabels[i])
                    }
                }
            }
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

        // --- Компас: стрелка к выбранной системе / SOL у края экрана с безопасными отступами ---
        val selectedSysObj = selectedSystemId?.let { systemsById[it] }
        val homeSystem = homeSystemId?.let { systemsById[it] }
        if ((selectedSysObj != null || homeSystem != null) && maxWPx > 1f && maxHPx > 1f) {
            val compassZoom = zoomScale.takeIf { it.isFinite() }
                ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
            val compassPan = clampGalaxyPan(panOffset, maxWPx, maxHPx, compassZoom)
            val compassTarget: StarSystem? = when {
                selectedSysObj != null -> {
                    val selScreen = projectSystem(selectedSysObj, maxWPx, maxHPx, compassZoom, compassPan)
                    if (selScreen.x !in 0f..maxWPx || selScreen.y !in 0f..maxHPx) {
                        selectedSysObj
                    } else {
                        homeSystem?.takeIf { hs ->
                            val hsScreen = projectSystem(hs, maxWPx, maxHPx, compassZoom, compassPan)
                            hsScreen.x !in 0f..maxWPx || hsScreen.y !in 0f..maxHPx
                        }
                    }
                }
                else -> homeSystem?.takeIf { hs ->
                    val hsScreen = projectSystem(hs, maxWPx, maxHPx, compassZoom, compassPan)
                    hsScreen.x !in 0f..maxWPx || hsScreen.y !in 0f..maxHPx
                }
            }
            if (compassTarget != null) {
                val targetScreen = projectSystem(compassTarget, maxWPx, maxHPx, compassZoom, compassPan)
                val viewRect = galaxySafeRect(maxWPx, maxHPx)
                val safeCenterPoint = safeCenter(maxWPx, maxHPx)
                val centerX = safeCenterPoint.x
                val centerY = safeCenterPoint.y
                val dx = targetScreen.x - centerX
                val dy = targetScreen.y - centerY

                val halfPillWPx = with(density) { 42.dp.toPx() }
                val halfPillHPx = with(density) { 12.dp.toPx() }
                val clearancePx = with(density) { 10.dp.toPx() }
                val rampPx = with(density) { 32.dp.toPx() }
                val hudPx = (maxHPx / 640f) * safeHudScale
                val topBarBottomPx = ((tuner.topMarginDp +
                    maxOf(tuner.topBarHeightDp, tuner.resTrapezoidHeightDp, tuner.topButtonsSizeDp) + 10f) * hudPx)
                    .coerceIn(0f, viewRect.top)
                val minEdgeX = maxOf(viewRect.left + halfPillWPx + with(density) { 4.dp.toPx() }, with(density) { 54.dp.toPx() })
                val maxEdgeX = minOf(viewRect.right - halfPillWPx - with(density) { 4.dp.toPx() }, maxWPx - with(density) { 54.dp.toPx() })
                val minEdgeY = maxOf(topBarBottomPx + halfPillHPx + with(density) { 6.dp.toPx() }, with(density) { 34.dp.toPx() })
                val maxEdgeY = minOf(viewRect.bottom - halfPillHPx - with(density) { 8.dp.toPx() }, maxHPx - with(density) { 52.dp.toPx() })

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
                    val hasCitadelOrCargoChip = galaxyAutoRoutes.isNotEmpty() ||
                        state.pirateCitadels.any { it.discoveredByPlayer && it.isActiveAt(now) }
                    if (hasCitadelOrCargoChip) stackBottomHudDp += 34f
                    if (state.activeRaids.any { it.arrivesAt > now }) stackBottomHudDp += 34f
                    if (prologueBannerVisible) {
                        val prologueTune = tuner.prologueChip
                        val chipH = maxOf(prologueTune.height, 40f) * prologueTune.scale.coerceIn(0.40f, 2.00f)
                        stackBottomHudDp += 8f + chipH + prologueTune.offsetY.coerceAtLeast(0f)
                    }
                    val estRightHudDp = 24f + (if (prologueBannerVisible) 276f else 244f) +
                        (if (prologueBannerVisible) tuner.prologueChip.offsetX.coerceAtLeast(0f) else 0f)
                    Rect(
                        left = 0f,
                        top = 0f,
                        right = (estRightHudDp * hudPx).coerceAtMost(maxWPx * 0.48f),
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
                        ).coerceAtMost(maxWPx * 0.48f)
                        val bottom = maxOf(
                            measuredTopStart?.bottom ?: 0f,
                            measuredPrologue?.bottom ?: 0f,
                            fallbackBottom,
                        ).coerceAtMost((maxEdgeY - halfPillHPx).coerceAtLeast(minEdgeY))
                        if (right > 1f && bottom > 1f) Rect(0f, 0f, right, bottom) else null
                    }
                    else -> estimatedObstacle
                }
                // Верхний правый блок (6 кнопок HUD) и нижний док (`ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`).
                val topRightObstacle = Rect(
                    left = (maxWPx - 240f * hudPx).coerceAtLeast(maxWPx * 0.58f),
                    top = 0f,
                    right = maxWPx,
                    bottom = topBarBottomPx,
                )
                val bottomCenterObstacle = Rect(
                    left = (maxWPx * 0.22f),
                    top = viewRect.bottom,
                    right = (maxWPx * 0.78f),
                    bottom = maxHPx,
                )

                val compassCenterPx = resolveGalaxyCompassCenterSafePx(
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
                    topRightObstacle = topRightObstacle,
                    bottomCenterObstacle = bottomCenterObstacle,
                )
                val angleDeg = galaxyHomeDirectionDeg(
                    dx = targetScreen.x - compassCenterPx.x,
                    dy = targetScreen.y - compassCenterPx.y,
                    centerTolerancePx = 0f,
                ) ?: galaxyHomeDirectionDeg(dx, dy, centerTolerancePx = 0f) ?: 0f
                val edgeX = with(density) { compassCenterPx.x.toDp() }
                val edgeY = with(density) { compassCenterPx.y.toDp() }

                // Дистанция от центра обзора до цели в координатах галактики.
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
                val distance = hypot(compassTarget.x - viewGx, compassTarget.y - viewGy)

                Box(
                    modifier = Modifier
                        .offset(x = edgeX - 42.dp, y = edgeY - 11.dp)
                        .width(84.dp),
                ) {
                    VisorPressableBox(
                        onClick = { centerOnSystem(compassTarget, 1.35f) },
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

        // --- [V66b-1] Панель навигации: поиск с фильтрами, колонии и закладки (`GalaxySearchFilter.kt`) ---
        if (navOpen) {
            val navStartPad = with(density) { (maxHPx * 0.135f).toDp() }.coerceIn(56.dp, 68.dp)
            GalaxyNavSearchPanel(
                navTab = navTab,
                onNavTabChange = { navTab = it },
                query = query,
                onQueryChange = { query = it },
                activeFilter = searchFilter,
                onFilterChange = { searchFilter = it },
                searchRows = searchRows,
                bookmarkRows = bookmarkRows,
                filteredColonies = filteredColonies,
                hasAnyColonies = colonyRows.isNotEmpty(),
                bookmarks = bookmarks,
                onToggleBookmark = { id ->
                    bookmarks = if (id in bookmarks) bookmarks - id else bookmarks + id
                },
                onSelectSystem = { system ->
                    centerOnSystem(system, 1.6f)
                    navOpen = false
                },
                onClose = { navOpen = false },
                accent = accent,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = navStartPad, top = 112.dp, bottom = 74.dp),
            )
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
    val stars = remember {
        val rng = java.util.Random(42L)
        List(180) {
            GalaxyStarPinpoint(
                nx = rng.nextFloat(),
                ny = rng.nextFloat(),
                radiusPx = 0.4f + rng.nextFloat() * 0.8f,
                alpha = 0.15f + rng.nextFloat() * 0.32f,
                depth = 0f,
                color = if (it % 5 == 0) Color(0xFF9ED0FF) else Color.White,
            )
        }
    }
    val backdropBrush = remember {
        Brush.radialGradient(
            colors = listOf(Color(0xFF0A2038), Color(0xFF030711)),
            center = Offset.Zero,
            radius = 1f,
        )
    }
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            // [V29-02 / V65a] Непрозрачная глубоко-синяя подложка (0 аллокаций в кадре):
            // при переходе в ГАЛАКТИКУ совпадает с фоном `GalaxyMapLayer`.
            drawRect(color = Color(0xFF030711))
            val r = maxOf(size.width, size.height) * 0.85f
            withTransform({
                translate(left = size.width * 0.5f, top = size.height * 0.44f)
                rotate(degrees = -25f, pivot = Offset.Zero)
                scale(scaleX = r, scaleY = r * 0.72f, pivot = Offset.Zero)
            }) {
                drawCircle(brush = backdropBrush, radius = 1f, center = Offset.Zero)
            }
            for (i in stars.indices) {
                val s = stars[i]
                drawCircle(
                    color = s.color.copy(alpha = s.alpha),
                    radius = s.radiusPx,
                    center = Offset(s.nx * size.width, s.ny * size.height),
                )
            }
        }
    }
}
