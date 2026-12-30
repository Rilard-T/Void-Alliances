package com.voidalliances.app.ui

import com.voidalliances.core.model.StarSystem
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.hypot
import androidx.compose.ui.text.TextMeasurer
import com.voidalliances.app.ui.hud.HudTunerConfig

// [V65a/V66b-1] Canvas-секции фона карты Галактики: бездна, туманность,
// звёздное поле, сетка `A1..P24`, мембраны фракций/альянсов и гиперлинии.
// 0 аллокаций в DrawScope: все кисти, штрихи и буферы передаются по ссылке.

internal fun DrawScope.drawGalaxySection0Abyss(
    w: Float,
    h: Float,
    cx: Float,
    cy: Float,
    pan: Offset,
    atmosphereCache: GalaxyAtmosphereCache,
) {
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
}

internal fun DrawScope.drawGalaxySection1Nebula(
    w: Float,
    h: Float,
    zoom: Float,
    pan: Offset,
    showCosmos: Boolean,
    lodProfile: GalaxyLodProfile,
    atmosphereCache: GalaxyAtmosphereCache,
) {
    // --- 1. [V65a] Объёмный диагональный рукав туманности и многослойное звёздное поле ---
    // На вкладках АЛЬЯНСЫ / АКТИВНОСТЬ оставляем приглушённую подложку космоса,
    // чтобы фон не проваливался в плоский цвет; на КОСМОС — полная слоистость.
    val minDim = minOf(w, h)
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
        if (!isScreenPointVisible(px, py, boundR, w, h)) continue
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
}

internal fun DrawScope.drawGalaxySection2FieldStars(
    w: Float,
    h: Float,
    pan: Offset,
    lod: GalaxyZoomLod,
    showCosmos: Boolean,
    lodProfile: GalaxyLodProfile,
    atmosphereCache: GalaxyAtmosphereCache,
) {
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
            if (!isScreenPointVisible(px, py, haloPx, w, h)) continue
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
}

internal fun DrawScope.drawGalaxySection4SectorGrid(
    w: Float,
    h: Float,
    zoom: Float,
    pan: Offset,
    viewRect: Rect,
    lod: GalaxyZoomLod,
    showLabels: Boolean,
    tuner: HudTunerConfig,
    projPadX: Float,
    projPadY: Float,
    projSpanW: Float,
    projSpanH: Float,
    projCx: Float,
    projCy: Float,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    atmosphereCache: GalaxyAtmosphereCache,
    textMeasurer: TextMeasurer,
) {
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
}

internal fun DrawScope.drawGalaxySection4bSystemMembranes(
    systems: List<StarSystem>,
    systemTelemetryById: Map<String, GalaxySystemTelemetry>,
    allianceCoveredSystemIds: Set<String>,
    systemMembraneShapes: Map<String, GalaxyMembraneShape>,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    systemColors: Map<String, Color>,
    accent: Color,
    showAlliances: Boolean,
    lodProfile: GalaxyLodProfile,
    lod: GalaxyZoomLod,
    zoom: Float,
    w: Float,
    h: Float,
    tuner: HudTunerConfig,
    atmosphereCache: GalaxyAtmosphereCache,
    reusableZonePath: Path,
) {
    // --- 4b. [V65a/V66b-1] Органические мягкие мембраны контроля фракций ---
    // В MACRO-режиме на плотной карте (300 систем) отключаются — остаются только крупные
    // мембраны альянсов/империи. Пираты строго без мембран.
    val borderAlphaGlobal = tuner.galaxyBorderAlpha.coerceIn(0f, 1f)
    val zoneStrokeAlpha = if (showAlliances) 0.44f else 0.28f
    val zoneFillAlpha = if (showAlliances) 0.68f else 0.36f
    val clusterDensityScale = 1f / (1f + 0.0046f * (systems.size - 12).coerceAtLeast(0))
    val minMembraneR = (36.dp.toPx() * clusterDensityScale).coerceAtLeast(16.dp.toPx())
    val maxMembraneR = 184.dp.toPx() * clusterDensityScale.coerceAtLeast(0.55f)
    val baseMembranePx = 58.dp.toPx() * clusterDensityScale *
        zoom.coerceIn(0.70f, 2.25f) * tuner.galaxyNodeScale.coerceIn(0.6f, 1.8f)
    val membraneR = baseMembranePx.coerceIn(minMembraneR, maxMembraneR)

    if (lodProfile.drawSystemMembranes) {
        for (i in systems.indices) {
            val system = systems[i]
            val tel = systemTelemetryById[system.id] ?: continue
            if (!tel.hasRealFaction || tel.isPirate) continue
            if ((showAlliances || lod == GalaxyZoomLod.MACRO) && system.id in allianceCoveredSystemIds) continue
            val shape = systemMembraneShapes[system.id] ?: continue
            val px = sysScreenX[i]
            val py = sysScreenY[i]
            val cullR = membraneR * shape.maxRadiusFactor * 1.32f
            if (!isScreenPointVisible(px, py, cullR, w, h)) continue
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
}

internal fun DrawScope.drawGalaxySection5AllianceMembranes(
    showAlliances: Boolean,
    lod: GalaxyZoomLod,
    showLabels: Boolean,
    bounds: DoubleArray,
    viewRect: Rect,
    w: Float,
    h: Float,
    zoom: Float,
    pan: Offset,
    allianceZones: List<GalaxyAllianceZone>,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    atmosphereCache: GalaxyAtmosphereCache,
    reusableZonePath: Path,
    tuner: HudTunerConfig,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    backdropLabels: ArrayList<GalaxyBackdropLabel>,
) {
    // --- 5. [V69e] Локальные связные территории альянсов (ореол / капсула / контур / коридоры) ---
    // Никаких глобальных пузырей поверх SOL и чужих систем; 0 новых аллокаций в DrawScope.
    if (showAlliances || lod == GalaxyZoomLod.MACRO) {
        val borderAlpha = tuner.galaxyBorderAlpha.coerceIn(0f, 1f)
        val allianceModeBoost = if (showAlliances) 0.72f else 0.56f
        val spanX = (0.60f * w) / (bounds[1] - bounds[0]).toFloat().coerceAtLeast(1e-3f)
        val spanY = (0.50f * h) / (bounds[3] - bounds[2]).toFloat().coerceAtLeast(1e-3f)
        val avgSpan = (spanX + spanY) * 0.5f
        val clusterDensityScale = 1f / (1f + 0.0046f * (sysScreenX.size - 12).coerceAtLeast(0))
        val starHaloR = (26.dp.toPx() * clusterDensityScale *
            zoom.coerceIn(0.70f, 2.25f) * tuner.galaxyNodeScale.coerceIn(0.6f, 1.8f))
            .coerceIn(13.dp.toPx(), 42.dp.toPx())
        val capsuleR = (starHaloR * 0.78f).coerceIn(10.dp.toPx(), 32.dp.toPx())
        val corridorR = (starHaloR * 0.44f).coerceIn(6.dp.toPx(), 18.dp.toPx())

        for (i in allianceZones.indices) {
            val zone = allianceZones[i]
            val clusters = zone.clusters
            if (clusters.isEmpty()) continue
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

            // Выбираем лучший видимый локальный кластер для метки `◆ TAG`:
            // `clusters` уже отсортирован [столичный первый, далее крупнейшие].
            var anchorCluster: GalaxyAllianceCluster? = null
            var anchorVisCount = 0
            var anchorVisSumX = 0f
            var anchorVisSumY = 0f

            for (c in clusters.indices) {
                val cluster = clusters[c]
                var visCount = 0
                var visSumX = 0f
                var visSumY = 0f
                val sysIdx = cluster.systemIndices
                for (s in sysIdx.indices) {
                    val idx = sysIdx[s]
                    if (idx !in sysScreenX.indices || idx !in sysScreenY.indices) continue
                    val sx = sysScreenX[idx]
                    val sy = sysScreenY[idx]
                    if (isScreenPointVisible(sx, sy, 0f, w, h)) {
                        visCount++
                        visSumX += sx
                        visSumY += sy
                    }
                }
                if (anchorCluster == null && visCount > 0) {
                    anchorCluster = cluster
                    anchorVisCount = visCount
                    anchorVisSumX = visSumX
                    anchorVisSumY = visSumY
                }

                when (cluster.kind) {
                    GalaxyAllianceClusterKind.HALO -> {
                        if (sysIdx.isEmpty()) continue
                        val idx = sysIdx[0]
                        if (idx !in sysScreenX.indices || idx !in sysScreenY.indices) continue
                        val px = sysScreenX[idx]
                        val py = sysScreenY[idx]
                        if (!isScreenPointVisible(px, py, starHaloR * 1.35f, w, h)) continue
                        withTransform({
                            translate(left = px, top = py)
                            scale(scaleX = starHaloR * 1.24f, scaleY = starHaloR * 1.18f, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = outerGlowBrush, radius = 1f, center = Offset.Zero, alpha = 0.62f * allianceModeBoost)
                        }
                        withTransform({
                            translate(left = px, top = py)
                            scale(scaleX = starHaloR, scaleY = starHaloR, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = fillBrush, radius = 1f, center = Offset.Zero, alpha = 0.72f * allianceModeBoost)
                        }
                        if (borderAlpha > 0.02f) {
                            val center = Offset(px, py)
                            drawCircle(
                                color = color.copy(alpha = 0.10f * borderAlpha * allianceModeBoost),
                                radius = starHaloR,
                                center = center,
                                style = atmosphereCache.membraneOuterGlowStroke,
                            )
                            drawCircle(
                                color = color.copy(alpha = 0.20f * borderAlpha * allianceModeBoost),
                                radius = starHaloR,
                                center = center,
                                style = atmosphereCache.membraneMidGlowStroke,
                            )
                            drawCircle(
                                color = color.copy(alpha = 0.52f * borderAlpha * allianceModeBoost),
                                radius = starHaloR,
                                center = center,
                                style = atmosphereCache.membraneRimStroke,
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.18f * borderAlpha * allianceModeBoost),
                                radius = starHaloR,
                                center = center,
                                style = atmosphereCache.membraneCoreStroke,
                            )
                        }
                    }

                    GalaxyAllianceClusterKind.CAPSULE -> {
                        if (cluster.edgeFromIndices.isEmpty() || cluster.edgeToIndices.isEmpty()) continue
                        val u = cluster.edgeFromIndices[0]
                        val v = cluster.edgeToIndices[0]
                        if (u !in sysScreenX.indices || v !in sysScreenX.indices) continue
                        val x1 = sysScreenX[u]
                        val y1 = sysScreenY[u]
                        val x2 = sysScreenX[v]
                        val y2 = sysScreenY[v]
                        if (!isGalaxySegmentVisible(x1, y1, x2, y2, w, h, capsuleR * 1.6f)) continue
                        buildAllianceCapsulePath(x1, y1, x2, y2, capsuleR, reusableZonePath)
                        withTransform({
                            translate(left = x1, top = y1)
                            scale(scaleX = starHaloR * 1.05f, scaleY = starHaloR * 1.05f, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = outerGlowBrush, radius = 1f, center = Offset.Zero, alpha = 0.42f * allianceModeBoost)
                        }
                        withTransform({
                            translate(left = x2, top = y2)
                            scale(scaleX = starHaloR * 1.05f, scaleY = starHaloR * 1.05f, pivot = Offset.Zero)
                        }) {
                            drawCircle(brush = outerGlowBrush, radius = 1f, center = Offset.Zero, alpha = 0.42f * allianceModeBoost)
                        }
                        drawPath(
                            path = reusableZonePath,
                            color = color.copy(alpha = 0.14f * allianceModeBoost),
                        )
                        if (borderAlpha > 0.02f) {
                            drawAllianceContourStrokes(
                                path = reusableZonePath,
                                color = color,
                                borderAlpha = borderAlpha,
                                allianceModeBoost = allianceModeBoost,
                                atmosphereCache = atmosphereCache,
                            )
                        }
                    }

                    GalaxyAllianceClusterKind.CONTOUR -> {
                        if (cluster.contourGx.size < 3) continue
                        val p = galaxyProjectPoint(cluster.gx, cluster.gy, viewRect, zoom, pan, bounds)
                        val boundR = (cluster.radius.toFloat() * avgSpan * zoom) + starHaloR * 1.4f
                        if (!isScreenPointVisible(p.x, p.y, boundR, w, h)) continue
                        buildAllianceSmoothContourPath(
                            contourGx = cluster.contourGx,
                            contourGy = cluster.contourGy,
                            viewRect = viewRect,
                            zoom = zoom,
                            pan = pan,
                            bounds = bounds,
                            outPath = reusableZonePath,
                        )
                        for (s in sysIdx.indices) {
                            val idx = sysIdx[s]
                            if (idx !in sysScreenX.indices) continue
                            val sx = sysScreenX[idx]
                            val sy = sysScreenY[idx]
                            if (!isScreenPointVisible(sx, sy, starHaloR * 1.2f, w, h)) continue
                            withTransform({
                                translate(left = sx, top = sy)
                                scale(scaleX = starHaloR, scaleY = starHaloR, pivot = Offset.Zero)
                            }) {
                                drawCircle(brush = outerGlowBrush, radius = 1f, center = Offset.Zero, alpha = 0.36f * allianceModeBoost)
                            }
                        }
                        drawPath(
                            path = reusableZonePath,
                            color = color.copy(alpha = 0.14f * allianceModeBoost),
                        )
                        if (borderAlpha > 0.02f) {
                            drawAllianceContourStrokes(
                                path = reusableZonePath,
                                color = color,
                                borderAlpha = borderAlpha,
                                allianceModeBoost = allianceModeBoost,
                                atmosphereCache = atmosphereCache,
                            )
                        }
                    }

                    GalaxyAllianceClusterKind.CORRIDORS -> {
                        val edgeFrom = cluster.edgeFromIndices
                        val edgeTo = cluster.edgeToIndices
                        for (e in edgeFrom.indices) {
                            val u = edgeFrom[e]
                            val v = edgeTo[e]
                            if (u !in sysScreenX.indices || v !in sysScreenX.indices) continue
                            val x1 = sysScreenX[u]
                            val y1 = sysScreenY[u]
                            val x2 = sysScreenX[v]
                            val y2 = sysScreenY[v]
                            if (!isGalaxySegmentVisible(x1, y1, x2, y2, w, h, corridorR * 1.6f)) continue
                            buildAllianceCapsulePath(x1, y1, x2, y2, corridorR, reusableZonePath)
                            drawPath(
                                path = reusableZonePath,
                                color = color.copy(alpha = 0.13f * allianceModeBoost),
                            )
                            if (borderAlpha > 0.02f) {
                                drawPath(
                                    path = reusableZonePath,
                                    color = color.copy(alpha = 0.34f * borderAlpha * allianceModeBoost),
                                    style = atmosphereCache.membraneRimStroke,
                                )
                            }
                        }
                        val nodeR = starHaloR * 0.90f
                        for (s in sysIdx.indices) {
                            val idx = sysIdx[s]
                            if (idx !in sysScreenX.indices) continue
                            val sx = sysScreenX[idx]
                            val sy = sysScreenY[idx]
                            if (!isScreenPointVisible(sx, sy, nodeR * 1.3f, w, h)) continue
                            withTransform({
                                translate(left = sx, top = sy)
                                scale(scaleX = nodeR * 1.18f, scaleY = nodeR * 1.18f, pivot = Offset.Zero)
                            }) {
                                drawCircle(brush = outerGlowBrush, radius = 1f, center = Offset.Zero, alpha = 0.50f * allianceModeBoost)
                            }
                            withTransform({
                                translate(left = sx, top = sy)
                                scale(scaleX = nodeR, scaleY = nodeR, pivot = Offset.Zero)
                            }) {
                                drawCircle(brush = fillBrush, radius = 1f, center = Offset.Zero, alpha = 0.64f * allianceModeBoost)
                            }
                            if (borderAlpha > 0.02f) {
                                val center = Offset(sx, sy)
                                drawCircle(
                                    color = color.copy(alpha = 0.48f * borderAlpha * allianceModeBoost),
                                    radius = nodeR,
                                    center = center,
                                    style = atmosphereCache.membraneRimStroke,
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.16f * borderAlpha * allianceModeBoost),
                                    radius = nodeR,
                                    center = center,
                                    style = atmosphereCache.membraneCoreStroke,
                                )
                            }
                        }
                    }
                }
            }

            if (showLabels && lod != GalaxyZoomLod.TACTICAL && anchorCluster != null) {
                // [V67b/V68b-2/V69d/V69e] Подпись альянса (`◆ AEGS`, `◆ VESP`, `◆ XYLR`):
                // привязана к столичному или крупнейшему видимому локальному кластеру, зажата в safeRect
                // ниже верхней полосы и `Термо/FPS` (`safeTop + 30.dp`) с гарантированным фолбэком.
                val showAllianceBadge = showAlliances && anchorVisCount > 0
                val p = galaxyProjectPoint(anchorCluster.gx, anchorCluster.gy, viewRect, zoom, pan, bounds)
                val r = maxOf(anchorCluster.radius.toFloat() * avgSpan * zoom, starHaloR)
                val clusterCenterVisible = isScreenPointVisible(p.x, p.y, r * 1.2f, w, h)
                val minAllianceTop = (safeTop + 30.dp.toPx())
                    .coerceAtMost((safeBottom - 18.dp.toPx()).coerceAtLeast(safeTop))
                val maxAllianceTop = (safeBottom - 16.dp.toPx()).coerceAtLeast(minAllianceTop)
                val anchorMargin = 28.dp.toPx()
                val safeAnchorLeft = (safeLeft + anchorMargin)
                    .coerceAtMost((safeRight - anchorMargin).coerceAtLeast(safeLeft + anchorMargin))
                val safeAnchorRight = (safeRight - anchorMargin).coerceAtLeast(safeAnchorLeft)
                val centerInSafe = clusterCenterVisible &&
                    p.x >= safeLeft && p.x <= safeRight &&
                    p.y >= minAllianceTop && p.y <= safeBottom
                val useVisibleCentroid = showAllianceBadge && !centerInSafe
                val belowY = p.y + r * 0.72f + 6.dp.toPx()
                val preferredY = if (useVisibleCentroid) {
                    anchorVisSumY / anchorVisCount.toFloat() + 26.dp.toPx()
                } else if (belowY + 18.dp.toPx() > safeBottom) {
                    p.y - r * 0.56f
                } else {
                    belowY
                }
                val rawAnchorX = if (useVisibleCentroid) {
                    anchorVisSumX / anchorVisCount.toFloat()
                } else {
                    p.x
                }
                val anchorX = rawAnchorX.coerceIn(safeAnchorLeft, safeAnchorRight)
                val safeAllianceY = preferredY.coerceIn(minAllianceTop, maxAllianceTop)
                if (isScreenPointVisible(anchorX, safeAllianceY, 0f, w, h) || showAllianceBadge) {
                    backdropLabels.add(
                        GalaxyBackdropLabel(
                            text = "◆ ${zone.tag.uppercase(Locale.US)}",
                            x = anchorX,
                            y = safeAllianceY,
                            style = atmosphereCache.allianceBackdropStyle,
                            color = color.copy(alpha = 0.92f),
                            minTopY = minAllianceTop,
                        ),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawAllianceContourStrokes(
    path: Path,
    color: Color,
    borderAlpha: Float,
    allianceModeBoost: Float,
    atmosphereCache: GalaxyAtmosphereCache,
) {
    drawPath(
        path = path,
        color = color.copy(alpha = 0.08f * borderAlpha * allianceModeBoost),
        style = atmosphereCache.membraneOuterGlowStroke,
    )
    drawPath(
        path = path,
        color = color.copy(alpha = 0.16f * borderAlpha * allianceModeBoost),
        style = atmosphereCache.membraneMidGlowStroke,
    )
    drawPath(
        path = path,
        color = color.copy(alpha = 0.50f * borderAlpha * allianceModeBoost),
        style = atmosphereCache.membraneRimStroke,
    )
    drawPath(
        path = path,
        color = Color.White.copy(alpha = 0.18f * borderAlpha * allianceModeBoost),
        style = atmosphereCache.membraneCoreStroke,
    )
}

/**
 * [V69e] Строит капсулу (stadium) вокруг отрезка (x1, y1)-(x2, y2) радиуса [r]
 * в переиспользуемый [outPath] через кубические полуокружности (0 аллокаций).
 */
private fun buildAllianceCapsulePath(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    r: Float,
    outPath: Path,
) {
    outPath.reset()
    val dx = x2 - x1
    val dy = y2 - y1
    val len = hypot(dx, dy)
    val k = 0.5522848f * r
    if (len < 0.5f) {
        outPath.moveTo(x1 + r, y1)
        outPath.cubicTo(x1 + r, y1 + k, x1 + k, y1 + r, x1, y1 + r)
        outPath.cubicTo(x1 - k, y1 + r, x1 - r, y1 + k, x1 - r, y1)
        outPath.cubicTo(x1 - r, y1 - k, x1 - k, y1 - r, x1, y1 - r)
        outPath.cubicTo(x1 + k, y1 - r, x1 + r, y1 - k, x1 + r, y1)
        outPath.close()
        return
    }
    val ux = dx / len
    val uy = dy / len
    val nx = -uy
    val ny = ux
    val nrX = nx * r
    val nrY = ny * r
    val urX = ux * r
    val urY = uy * r
    val nkX = nx * k
    val nkY = ny * k
    val ukX = ux * k
    val ukY = uy * k

    outPath.moveTo(x1 + nrX, y1 + nrY)
    outPath.lineTo(x2 + nrX, y2 + nrY)
    // Полуокружность вокруг (x2, y2): +n -> +u -> -n
    outPath.cubicTo(
        x2 + nrX + ukX, y2 + nrY + ukY,
        x2 + urX + nkX, y2 + urY + nkY,
        x2 + urX, y2 + urY,
    )
    outPath.cubicTo(
        x2 + urX - nkX, y2 + urY - nkY,
        x2 - nrX + ukX, y2 - nrY + ukY,
        x2 - nrX, y2 - nrY,
    )
    outPath.lineTo(x1 - nrX, y1 - nrY)
    // Полуокружность вокруг (x1, y1): -n -> -u -> +n
    outPath.cubicTo(
        x1 - nrX - ukX, y1 - nrY - ukY,
        x1 - urX - nkX, y1 - urY - nkY,
        x1 - urX, y1 - urY,
    )
    outPath.cubicTo(
        x1 - urX + nkX, y1 - urY + nkY,
        x1 + nrX - ukX, y1 + nrY - ukY,
        x1 + nrX, y1 + nrY,
    )
    outPath.close()
}

/**
 * [V69e] Проецирует предвычисленный скруглённый контур кластера в экранные координаты
 * и строит замкнутый C¹-сплайн (квадратичный по серединам) в [outPath] без аллокаций.
 */
private fun buildAllianceSmoothContourPath(
    contourGx: FloatArray,
    contourGy: FloatArray,
    viewRect: Rect,
    zoom: Float,
    pan: Offset,
    bounds: DoubleArray,
    outPath: Path,
) {
    outPath.reset()
    val n = contourGx.size
    if (n < 3) return
    val projPadX = viewRect.width * GALAXY_CLUSTER_PAD
    val projPadY = viewRect.height * GALAXY_CLUSTER_PAD
    val projSpanW = viewRect.width - 2f * projPadX
    val projSpanH = viewRect.height - 2f * projPadY
    val projCx = viewRect.left + viewRect.width * 0.5f
    val projCy = viewRect.top + viewRect.height * 0.5f
    val invSpanGx = 1.0 / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)
    val invSpanGy = 1.0 / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)

    fun projX(gx: Float): Float {
        val nx = ((gx.toDouble() - bounds[0]) * invSpanGx).toFloat()
        val baseX = viewRect.left + projPadX + nx * projSpanW
        return projCx + (baseX - projCx) * zoom + pan.x
    }

    fun projY(gy: Float): Float {
        val ny = ((gy.toDouble() - bounds[2]) * invSpanGy).toFloat()
        val baseY = viewRect.top + projPadY + ny * projSpanH
        return projCy + (baseY - projCy) * zoom + pan.y
    }

    val lastX = projX(contourGx[n - 1])
    val lastY = projY(contourGy[n - 1])
    var currX = projX(contourGx[0])
    var currY = projY(contourGy[0])
    outPath.moveTo((lastX + currX) * 0.5f, (lastY + currY) * 0.5f)
    for (k in 0 until n) {
        val nextIdx = if (k + 1 < n) k + 1 else 0
        val nextX = projX(contourGx[nextIdx])
        val nextY = projY(contourGy[nextIdx])
        outPath.quadraticTo(currX, currY, (currX + nextX) * 0.5f, (currY + nextY) * 0.5f)
        currX = nextX
        currY = nextY
    }
    outPath.close()
}

internal fun DrawScope.drawGalaxySection6Hyperlanes(
    w: Float,
    h: Float,
    margin: Float,
    lod: GalaxyZoomLod,
    lodProfile: GalaxyLodProfile,
    tuner: HudTunerConfig,
    hyperlanesIndexed: List<Pair<Int, Int>>,
    systems: List<StarSystem>,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    systemTelemetryById: Map<String, GalaxySystemTelemetry>,
    atmosphereCache: GalaxyAtmosphereCache,
) {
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
                    val fromSys = systems[u]
                    val toSys = systems[v]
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
}