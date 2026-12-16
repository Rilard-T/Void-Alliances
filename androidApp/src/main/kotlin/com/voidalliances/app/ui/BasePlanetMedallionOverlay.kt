package com.voidalliances.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.render.SceneLayout
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.LocalHudTuner
import com.voidalliances.app.ui.hud.TunerTarget
import com.voidalliances.app.ui.hud.hudBuildingIconRes
import com.voidalliances.app.ui.hud.tunerTarget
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
    val hudTuner = LocalHudTuner.current
    val medTune = hudTuner.planetMedallions
    val medGlobal = hudTuner.globalHudScale.coerceIn(0.70f, 1.40f)
    val medScale = (medTune.scale * medGlobal).coerceIn(0.20f, 3.0f)
    val medOffsetXPx = with(density) { medTune.offsetX.dp.toPx() }
    val medOffsetYPx = with(density) { medTune.offsetY.dp.toPx() }
    // [V61] Сдвиг внутренностей медальонов отдельно от блока.
    val medContentXPx = with(density) { medTune.contentOffsetX.dp.toPx() }
    val medContentYPx = with(density) { medTune.contentOffsetY.dp.toPx() }
    val occupiedSizeDp = ((if (medTune.width > 0f) medTune.width else 39f) * medScale).coerceAtLeast(12f)
    val emptySizeDp = ((if (medTune.height > 0f) medTune.height else 33f) * medScale).coerceAtLeast(10f)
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

        // [V62b] Безопасный горизонтальный кламп: при открытой правой шторке
        // `БАЗЫ` маркеры и их подписи не заезжают под её левый край.
        val drawerReservePx = if (drawerOpen) {
            with(density) { (maxW * 0.40f).toPx() }
        } else {
            0f
        }
        val markerWidthPx = with(density) { 72.dp.toPx() }
        val markerMinLeftPx = with(density) { 2.dp.toPx() }
        val markerMaxLeftPx = (
            with(density) { maxW.toPx() } - drawerReservePx - markerWidthPx - with(density) { 4.dp.toPx() }
            ).coerceAtLeast(markerMinLeftPx)

        if (calloutAlpha > 0.01f) {
            // [V59b] Медальоны рисуются в нативных dp экрана (вне 640-скейла):
            // занятый слот 39 dp, пустой слот 33 dp.
            val halfSlotBoxPx = remember(density, medScale) { with(density) { (36f * medScale).dp.roundToPx() } }
            val medallionCenterPx = with(density) { (occupiedSizeDp * 0.5f).dp.roundToPx() }
            val emptyCenterPx = with(density) { (emptySizeDp * 0.5f).dp.roundToPx() }
            val holoCyan = Color(0xFF4CEBFF)
            val holoCyanInner = Color(0xFFA8F6FF)
            val holoGlassCenter = Color(0xFF13486B).copy(alpha = 0.74f)
            val holoGlassEdge = Color(0xFF0A283D).copy(alpha = 0.70f)
            planet.slots.forEachIndexed { index, slot ->
                if (!isVisible(index)) return@forEachIndexed
                key(planet.id, slot.slotId) {
                    val (posXPx, posYPx) = positionPx(index)
                    val occupied = slot.type != null
                    val constructing = occupied && (slot.isUpgrading || slot.level < 1)
                    val needsRepair = CaptureDamage.needsRepair(slot)
                    val ringColor = when {
                        needsRepair -> VisorColors.ProgressAttack
                        else -> holoCyan
                    }
                    val selected = selectedSlotId == slot.slotId
                    Column(
                        Modifier
                            .graphicsLayer {
                                alpha = calloutAlpha * medTune.alpha
                                translationX = (posXPx - halfSlotBoxPx + medOffsetXPx + medContentXPx)
                                    .coerceIn(markerMinLeftPx, markerMaxLeftPx)
                                translationY = posYPx - (if (occupied) medallionCenterPx else emptyCenterPx) + medOffsetYPx + medContentYPx
                            }
                            .width(72.dp)
                            .tunerTarget(TunerTarget.MEDALLIONS)
                            .pointerInput(planet.id, slot.slotId) {
                                detectTapGestures { currentOnSlotSelected(slot.slotId) }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (occupied) {
                            // [V60b] Живой переключатель: PNG `hud_orbital_pin_occupied` / стекло.
                            Box(
                                Modifier.size(occupiedSizeDp.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                // [V61] Свечение работает и в PNG-режиме; `0f` — выключено.
                                val assetGlow = (medTune.glowAlpha / 0.5f).coerceIn(0f, 2f)
                                if (assetGlow > 0.01f) {
                                    Canvas(Modifier.matchParentSize()) {
                                        val r = size.minDimension / 2f
                                        val c = Offset(size.width / 2f, size.height / 2f)
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    Color(0xFF4CEBFF).copy(alpha = (0.35f * assetGlow).coerceIn(0f, 1f)),
                                                    Color.Transparent,
                                                ),
                                                center = c,
                                                radius = r * 1.35f,
                                            ),
                                            radius = r * 1.35f,
                                            center = c,
                                        )
                                    }
                                }
                                if (medTune.useAsset) {
                                    Image(
                                        painter = painterResource(HudAssets.OrbitalPinOccupied),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .matchParentSize()
                                            .graphicsLayer {
                                                scaleX = medTune.bgScaleX.coerceIn(0.50f, 2.00f)
                                                scaleY = medTune.bgScaleY.coerceIn(0.50f, 2.00f)
                                            },
                                        contentScale = ContentScale.Fit,
                                        alpha = medTune.bgAlpha.coerceIn(0f, 1f),
                                    )
                                    if (medTune.borderAlpha > 0.001f) {
                                        Canvas(Modifier.matchParentSize()) {
                                            val r = size.minDimension / 2f
                                            val c = Offset(size.width / 2f, size.height / 2f)
                                            drawCircle(
                                                color = Color(0xFF4CEBFF).copy(alpha = medTune.borderAlpha.coerceIn(0f, 1f)),
                                                radius = r * 0.94f,
                                                center = c,
                                                style = Stroke(1.2.dp.toPx()),
                                            )
                                        }
                                    }
                                } else {
                                    Canvas(Modifier.matchParentSize()) {
                                        val r = size.minDimension / 2f
                                        val c = Offset(size.width / 2f, size.height / 2f)
                                        val glow = (medTune.glowAlpha / 0.5f).coerceIn(0f, 2f)
                                        if (glow > 0.01f) {
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    colors = listOf(
                                                        Color(0xFF4CEBFF).copy(alpha = (0.35f * glow).coerceIn(0f, 1f)),
                                                        Color.Transparent,
                                                    ),
                                                    center = c,
                                                    radius = r * 1.35f,
                                                ),
                                                radius = r * 1.35f,
                                                center = c,
                                            )
                                        }
                                        drawCircle(
                                            color = Color(0xFF0A283D).copy(alpha = medTune.bgAlpha.coerceIn(0f, 1f)),
                                            radius = r * 0.94f,
                                            center = c,
                                        )
                                        drawCircle(
                                            color = Color(0xFF4CEBFF).copy(alpha = medTune.borderAlpha.coerceIn(0f, 1f)),
                                            radius = r * 0.94f,
                                            center = c,
                                            style = Stroke(1.4.dp.toPx()),
                                        )
                                    }
                                }
                                val type = slot.type
                                if (type != null) {
                                    if (needsRepair) {
                                        Box(
                                            Modifier.offset(
                                                x = medTune.iconOffsetX.dp,
                                                y = medTune.iconOffsetY.dp,
                                            ),
                                        ) {
                                            VisorIcon(
                                                imageVector = VisorIcons.buildingIcon(type),
                                                tint = VisorColors.Warning,
                                                size = 18.dp * medTune.iconScale,
                                            )
                                        }
                                    } else {
                                        Image(
                                            painter = painterResource(hudBuildingIconRes(type)),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(20.dp * medTune.iconScale)
                                                .offset(
                                                    x = medTune.iconOffsetX.dp,
                                                    y = (-2f + medTune.iconOffsetY).dp,
                                                ),
                                            contentScale = ContentScale.Fit,
                                        )
                                    }
                                }
                                // Акцент выбранного/строящегося слота — тонкое кольцо поверх PNG.
                                if (selected || constructing) {
                                    Canvas(Modifier.matchParentSize()) {
                                        val r = size.minDimension / 2f
                                        val c = Offset(size.width / 2f, size.height * 0.44f)
                                        if (constructing) {
                                            drawCircle(
                                                color = VisorColors.Warning.copy(alpha = 0.30f + 0.55f * pulse),
                                                radius = r * 0.94f,
                                                center = c,
                                                style = Stroke(1.6.dp.toPx()),
                                            )
                                        }
                                        if (selected) {
                                            drawCircle(
                                                color = ringColor.copy(alpha = 0.92f),
                                                radius = r * 0.94f,
                                                center = c,
                                                style = Stroke(1.4.dp.toPx()),
                                            )
                                        }
                                    }
                                }
                            }
                            // Тёмная капсула уровня (`#07131E` alpha 0.88, стальная кромка 0.8 dp).
                            Box(
                                Modifier
                                    .offset(
                                        x = medTune.textOffsetX.dp,
                                        y = (-3f + medTune.textOffsetY).dp,
                                    )
                                    .background(Color(0xFF07131E).copy(alpha = 0.88f), RoundedCornerShape(4.dp))
                                    .border(0.8.dp, Color(0xFF3D5B70).copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                    .padding(
                                        horizontal = (5f + medTune.paddingH).coerceAtLeast(0f).dp,
                                        vertical = (1f + medTune.paddingV).coerceAtLeast(0f).dp,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                VisorText(
                                    "УР. ${slot.level}",
                                    style = VisorType.micro.copy(
                                        fontSize = (10.sp * medTune.textScale.coerceIn(0.5f, 2f)),
                                        lineHeight = (11.sp * medTune.textScale.coerceIn(0.5f, 2f)),
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.35.sp,
                                    ),
                                    color = Color(0xFFF4FBFF),
                                )
                            }
                        } else {
                            // [V60b] Живой переключатель: PNG `hud_orbital_pin_empty` / стекло.
                            if (medTune.useAsset) {
                                Box(
                                    Modifier.size(emptySizeDp.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val assetGlow = (medTune.glowAlpha / 0.5f).coerceIn(0f, 2f)
                                    if (assetGlow > 0.01f) {
                                        Canvas(Modifier.matchParentSize()) {
                                            val r = size.minDimension / 2f
                                            val c = Offset(size.width / 2f, size.height / 2f)
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    colors = listOf(
                                                        Color(0xFF4CEBFF).copy(alpha = (0.24f * assetGlow).coerceIn(0f, 1f)),
                                                        Color.Transparent,
                                                    ),
                                                    center = c,
                                                    radius = r * 1.35f,
                                                ),
                                                radius = r * 1.35f,
                                                center = c,
                                            )
                                        }
                                    }
                                    Image(
                                        painter = painterResource(HudAssets.OrbitalPinEmpty),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .matchParentSize()
                                            .graphicsLayer {
                                                scaleX = medTune.bgScaleX.coerceIn(0.50f, 2.00f)
                                                scaleY = medTune.bgScaleY.coerceIn(0.50f, 2.00f)
                                            },
                                        contentScale = ContentScale.Fit,
                                        alpha = medTune.bgAlpha.coerceIn(0f, 1f),
                                    )
                                    if (medTune.borderAlpha > 0.001f) {
                                        Canvas(Modifier.matchParentSize()) {
                                            val r = size.minDimension / 2f
                                            val c = Offset(size.width / 2f, size.height / 2f)
                                            drawCircle(
                                                color = Color(0xFF4CEBFF).copy(alpha = medTune.borderAlpha.coerceIn(0f, 1f)),
                                                radius = r * 0.86f,
                                                center = c,
                                                style = Stroke(1.2.dp.toPx()),
                                            )
                                        }
                                    }
                                }
                            } else {
                                Canvas(Modifier.size(emptySizeDp.dp)) {
                                    val r = size.minDimension / 2f
                                    val c = Offset(size.width / 2f, size.height / 2f)
                                    val glow = (medTune.glowAlpha / 0.5f).coerceIn(0f, 2f)
                                    if (glow > 0.01f) {
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    Color(0xFF4CEBFF).copy(alpha = (0.24f * glow).coerceIn(0f, 1f)),
                                                    Color.Transparent,
                                                ),
                                                center = c,
                                                radius = r * 1.35f,
                                            ),
                                            radius = r * 1.35f,
                                            center = c,
                                        )
                                    }
                                    drawCircle(
                                        color = Color(0xFF0A283D).copy(alpha = medTune.bgAlpha.coerceIn(0f, 1f)),
                                        radius = r * 0.86f,
                                        center = c,
                                    )
                                    drawCircle(
                                        color = Color(0xFF4CEBFF).copy(alpha = medTune.borderAlpha.coerceIn(0f, 1f)),
                                        radius = r * 0.86f,
                                        center = c,
                                        style = Stroke(1.2.dp.toPx()),
                                    )
                                    val plus = Color(0xFFA8F6FF).copy(alpha = medTune.borderAlpha.coerceIn(0f, 1f))
                                    drawLine(plus, Offset(c.x - r * 0.34f, c.y), Offset(c.x + r * 0.34f, c.y), 1.8.dp.toPx())
                                    drawLine(plus, Offset(c.x, c.y - r * 0.34f), Offset(c.x, c.y + r * 0.34f), 1.8.dp.toPx())
                                }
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
                // [V62b] Подпись правых слотов (2 часа и правее) уходит ВЛЕВО от
                // иконки и никогда не заходит под шторку `БАЗЫ`.
                val placeLeft = drawerOpen || posX > maxW * 0.40f
                val drawerReserveDp = with(density) { drawerReservePx.toDp() }
                val maxAnchorX = (maxW - calloutWidth - 12.dp - drawerReserveDp).coerceAtLeast(12.dp)
                val rawAnchorX = if (placeLeft) posX - 38.dp - calloutWidth else posX + 38.dp
                val anchorX = rawAnchorX.coerceIn(12.dp, maxAnchorX)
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
                        // [V62b] Векторная мини-иконка часов вместо символа `↻`,
                        // который читался как буква `G`.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Canvas(
                                Modifier.size(9.dp),
                                ) {
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val r = size.minDimension / 2f - 0.8.dp.toPx()
                                val clockColor = VisorColors.HudTextSoft
                                drawCircle(
                                    color = clockColor,
                                    radius = r,
                                    center = c,
                                    style = Stroke(1.dp.toPx()),
                                )
                                drawLine(clockColor, c, Offset(c.x, c.y - r * 0.55f), 1.dp.toPx())
                                drawLine(clockColor, c, Offset(c.x + r * 0.45f, c.y), 1.dp.toPx())
                            }
                            VisorText(
                                formatDuration(complete - now),
                                style = VisorType.micro,
                                color = VisorColors.HudTextSoft,
                            )
                        }
                    }
                }
            }
        }
    }
}
