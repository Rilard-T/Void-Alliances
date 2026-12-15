package com.voidalliances.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.render.SceneLayout
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.rememberProjectionFrame
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.model.Planet
import java.util.Locale

/**
 * [V53] Тактические голографические медальоны построек поверх 3D-сферы `БАЗЫ`.
 *
 * Заменяет тусклые пины `hud_orbital_pin_*` на контрастные круглые медальоны:
 * плотная тёмно-синяя стеклянная подложка, двойная циановая окантовка, яркая
 * иконка и тёмная плашка `УР. X`. Пустые слоты — скруглённый пунктирный квадрат
 * с `+`. Проекция координат и клики те же, что у `PlanetBaseScreen`.
 */
@Composable
fun PlanetBaseMedallionOverlay(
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
    val calloutAlpha by animateFloatAsState(
        targetValue = if (showCallouts) 1f else 0f,
        animationSpec = tween(durationMillis = if (showCallouts) 280 else 160),
        label = "baseSlotMarkerAlpha",
    )
    val pulse by rememberInfiniteTransition(label = "baseMedallionPulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "baseMedallionPulseAlpha",
    )

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight

        if (backdrop && projection == null) {
            Canvas(Modifier.fillMaxSize()) {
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

        fun fallback(index: Int): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> {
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

        fun position(index: Int): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> {
            val (px, py) = positionPx(index)
            return with(density) { px.toDp() } to with(density) { py.toDp() }
        }

        fun isVisible(index: Int): Boolean {
            if (projection == null) return true
            if (frame.size < index * 3 + 3) return false
            return frame[index * 3 + 2] > 0.5f
        }

        if (calloutAlpha > 0.01f) {
            val halfSlotBoxPx = remember(density) { with(density) { 32.dp.roundToPx() } }
            val medallionCenterPx = remember(density) { with(density) { 15.dp.roundToPx() } }
            val emptyCenterPx = remember(density) { with(density) { 12.5.dp.roundToPx() } }
            planet.slots.forEachIndexed { index, slot ->
                if (!isVisible(index)) return@forEachIndexed
                key(planet.id, slot.slotId) {
                    val (posXPx, posYPx) = positionPx(index)
                    val occupied = slot.type != null
                    val constructing = occupied && (slot.isUpgrading || slot.level < 1)
                    val needsRepair = CaptureDamage.needsRepair(slot)
                    val markerColor = when {
                        needsRepair -> VisorColors.ProgressAttack
                        slot.isOrbitalSlot -> VisorColors.AccentHighlight
                        else -> accent
                    }
                    val selected = selectedSlotId == slot.slotId
                    Column(
                        Modifier
                            .graphicsLayer {
                                alpha = calloutAlpha
                                translationX = posXPx - halfSlotBoxPx
                                translationY = posYPx - if (occupied) medallionCenterPx else emptyCenterPx
                            }
                            .width(64.dp)
                            .pointerInput(planet.id, slot.slotId) {
                                detectTapGestures { currentOnSlotSelected(slot.slotId) }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (occupied) {
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .drawBehind {
                                        val r = size.minDimension / 2f
                                        val c = Offset(size.width / 2f, size.height / 2f)
                                        if (constructing) {
                                            drawCircle(
                                                color = VisorColors.Warning.copy(alpha = 0.25f + 0.55f * pulse),
                                                radius = r * 1.05f,
                                                center = c,
                                                style = Stroke(1.6.dp.toPx()),
                                            )
                                            drawCircle(
                                                color = VisorColors.AccentHighlight.copy(alpha = 0.10f + 0.30f * pulse),
                                                radius = r * 1.18f,
                                                center = c,
                                                style = Stroke(2.2.dp.toPx()),
                                            )
                                        }
                                        // Плотная тёмно-синяя стеклянная подложка.
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    Color(0xFF15335A).copy(alpha = 0.88f),
                                                    Color(0xFF071224).copy(alpha = 0.86f),
                                                ),
                                                center = Offset(c.x, c.y - r * 0.30f),
                                                radius = r * 1.25f,
                                            ),
                                            radius = r * 0.96f,
                                            center = c,
                                        )
                                        // Тонкая светящаяся циановая окантовка (`1.2 dp`).
                                        drawCircle(
                                            color = VisorColors.AccentPrimary.copy(alpha = 0.24f),
                                            radius = r * 0.99f,
                                            center = c,
                                            style = Stroke(2.4.dp.toPx()),
                                        )
                                        drawCircle(
                                            color = VisorColors.BorderActive.copy(alpha = 0.96f),
                                            radius = r * 0.94f,
                                            center = c,
                                            style = Stroke(1.2.dp.toPx()),
                                        )
                                        drawCircle(
                                            color = VisorColors.AccentHighlight.copy(alpha = 0.42f),
                                            radius = r * 0.80f,
                                            center = c,
                                            style = Stroke(0.7.dp.toPx()),
                                        )
                                        if (selected) {
                                            drawCircle(
                                                color = VisorColors.AccentHighlight.copy(alpha = 0.95f),
                                                radius = r * 1.03f,
                                                center = c,
                                                style = Stroke(1.5.dp.toPx()),
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val type = slot.type
                                if (type != null) {
                                    VisorIcon(
                                        imageVector = VisorIcons.buildingIcon(type),
                                        tint = if (needsRepair) VisorColors.Warning else Color(0xFFEAF7FF),
                                        size = 15.dp,
                                    )
                                }
                            }
                            // Компактная плашка уровня под кругом (`9 sp`).
                            Box(
                                Modifier
                                    .offset(y = (-2).dp)
                                    .background(VisorColors.BgDeep.copy(alpha = 0.92f), RoundedCornerShape(3.dp))
                                    .border(0.8.dp, markerColor.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
                                    .padding(horizontal = 3.dp, vertical = 0.5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                VisorText(
                                    "УР. ${slot.level}",
                                    style = VisorType.micro.copy(
                                        fontSize = 9.sp,
                                        lineHeight = 10.sp,
                                        letterSpacing = 0.3.sp,
                                    ),
                                    color = VisorColors.TextPrimary,
                                )
                            }
                        } else {
                            // Пустой слот: деликатный полупрозрачный пунктирный квадрат `25 dp` с лёгким `+`.
                            Canvas(Modifier.size(25.dp)) {
                                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                drawRoundRect(
                                    color = VisorColors.BgDeep.copy(alpha = 0.42f),
                                    cornerRadius = corner,
                                )
                                drawRoundRect(
                                    color = VisorColors.AccentPrimary.copy(alpha = 0.72f),
                                    cornerRadius = corner,
                                    style = Stroke(
                                        width = 1.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 3.5f), 0f),
                                    ),
                                )
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val arm = size.minDimension * 0.22f
                                val stroke = 1.3.dp.toPx()
                                drawLine(
                                    color = Color(0xFFEAF7FF).copy(alpha = 0.85f),
                                    start = Offset(c.x - arm, c.y),
                                    end = Offset(c.x + arm, c.y),
                                    strokeWidth = stroke,
                                )
                                drawLine(
                                    color = Color(0xFFEAF7FF).copy(alpha = 0.85f),
                                    start = Offset(c.x, c.y - arm),
                                    end = Offset(c.x, c.y + arm),
                                    strokeWidth = stroke,
                                )
                            }
                        }
                    }
                }
            }
        }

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
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(labelInsets)
                    .padding(start = 16.dp, top = 48.dp),
            ) {
                VisorText(
                    "БАЗА · ${planet.name.uppercase(Locale.US)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        }

        if (showCallouts && !drawerOpen) selectedSlotId?.let { sid ->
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
