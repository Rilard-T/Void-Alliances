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