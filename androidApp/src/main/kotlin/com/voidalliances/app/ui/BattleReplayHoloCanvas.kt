package com.voidalliances.app.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.combat.WeaponStyle
import kotlin.math.cos
import kotlin.math.sin

/**
 * [V70d] Кэш примитивов отрисовки 2D-голограммы боя (создаётся 1 раз на `density`,
 * исключая любые аллокации `Stroke`, `PathEffect`, `Path`, `Paint` и `String` внутри `DrawScope`).
 */
internal class HoloCanvasStyles(density: Density) {
    private val px: Float = density.density
    private fun dpPx(dp: Float): Float = dp * px

    val stroke06 = Stroke(dpPx(0.6f))
    val stroke09 = Stroke(dpPx(0.9f))
    val stroke10 = Stroke(dpPx(1.0f))
    val stroke11 = Stroke(dpPx(1.1f))
    val stroke12 = Stroke(dpPx(1.2f))
    val stroke14 = Stroke(dpPx(1.4f))
    val stroke16 = Stroke(dpPx(1.6f))
    val stroke18 = Stroke(dpPx(1.8f))

    val sectorDashStroke = Stroke(
        width = dpPx(0.8f),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dpPx(5f), dpPx(6f))),
    )
    val orbitRingDashStroke = Stroke(
        width = dpPx(0.7f),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dpPx(4f), dpPx(5f))),
    )
    val carrierRingDashStroke = Stroke(
        width = dpPx(0.8f),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dpPx(3f), dpPx(4f))),
    )
    val centerAxisDashEffect = PathEffect.dashPathEffect(floatArrayOf(dpPx(6f), dpPx(7f)))
    val missileDashEffect = PathEffect.dashPathEffect(floatArrayOf(dpPx(3f), dpPx(2.5f)))
    val groundCorridorDashEffect = PathEffect.dashPathEffect(floatArrayOf(dpPx(4f), dpPx(4f)))
    val groundTrailDashEffect = PathEffect.dashPathEffect(floatArrayOf(dpPx(3f), dpPx(4f)))

    val reusablePath = Path()
    val labelBuilder = StringBuilder(16)
    val countPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
        fontFeatureSettings = "tnum"
        textSize = dpPx(8.2f)
    }
}

private val HOLO_BG_COLORS = listOf(HoloBgTop, HoloBgMid, HoloBgDeep)
private val HOLO_VIGNETTE_COLORS = listOf(Color.Transparent, HoloBgDeep.copy(alpha = 0.88f))
private val HOLO_PLANET_COLORS = listOf(Color(0xFF12395A), Color(0xFF071A2B))

/**
 * Строго 2D-голографический Canvas боя в стиле Visor HUD v2.2.
 *
 * [V70d] Читает `visualPlaybackMsProvider` строго в фазе Draw (`drawWithCache` -> `onDrawBehind`)
 * без рекомпозиции HUD и с 0 новых аллокаций внутри `DrawScope`. Никакого 3D-рендера.
 */
@Composable
internal fun HoloReplayCanvas(
    report: BattleReport,
    precomputed: HoloReplayPrecomputed,
    visualPlaybackMsProvider: () -> Long,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val styles = remember(density) { HoloCanvasStyles(density) }
    val shipPosX = remember(precomputed) { FloatArray(precomputed.orderedInstances.size) }
    val shipPosY = remember(precomputed) { FloatArray(precomputed.orderedInstances.size) }
    val groundStart = precomputed.groundStartMs
    val isSpaceAnomaly = remember(report) { report.isSpaceAnomalyBattle() || report.isCitadelRaid() }

    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val fieldLeft = 10.dp.toPx()
            val fieldRight = (w - 10.dp.toPx()).coerceAtLeast(fieldLeft + 1f)
            val fieldTop = 22.dp.toPx()
            val fieldBottom = (h - 20.dp.toPx()).coerceAtLeast(fieldTop + 1f)
            val fieldW = fieldRight - fieldLeft
            val fieldH = fieldBottom - fieldTop
            val cy = fieldTop + fieldH * 0.5f

            val bgBrush = Brush.linearGradient(
                colors = HOLO_BG_COLORS,
                start = Offset(0f, 0f),
                end = Offset(w, h),
            )
            val vignetteBrush = Brush.radialGradient(
                colors = HOLO_VIGNETTE_COLORS,
                center = Offset(w * 0.5f, h * 0.5f),
                radius = maxOf(w, h).coerceAtLeast(1f) * 0.66f,
            )
            val planetX = fieldLeft + fieldW * 0.82f
            val planetR = (fieldH * 0.15f).coerceAtLeast(10.dp.toPx())
            val planetBrush = if (isSpaceAnomaly) {
                null
            } else {
                Brush.radialGradient(
                    colors = HOLO_PLANET_COLORS,
                    center = Offset(planetX - planetR * 0.25f, cy - planetR * 0.25f),
                    radius = (planetR * 1.6f).coerceAtLeast(1f),
                )
            }

            onDrawBehind {
                val visualPlaybackMs = visualPlaybackMsProvider()
                val playbackMs = precomputed.toEffectiveMs(visualPlaybackMs)

                // 1. Глубокий тёмно-синий фон.
                drawRect(brush = bgBrush, size = size)

                // 2. Тонкая голографическая сетка.
                val cell = 20.dp.toPx()
                val majorStroke = 0.8.dp.toPx()
                val minorStroke = 0.5.dp.toPx()
                val majorColor = VisorColors.BorderSubtle.copy(alpha = 0.20f)
                val minorColor = VisorColors.BorderSubtle.copy(alpha = 0.09f)
                var gx = 0f
                var gxi = 0
                while (gx <= w + cell) {
                    val major = gxi % 4 == 0
                    drawLine(
                        if (major) majorColor else minorColor,
                        Offset(gx, 0f),
                        Offset(gx, h),
                        if (major) majorStroke else minorStroke,
                    )
                    gx += cell
                    gxi++
                }
                var gy = 0f
                var gyi = 0
                while (gy <= h + cell) {
                    val major = gyi % 4 == 0
                    drawLine(
                        if (major) majorColor else minorColor,
                        Offset(0f, gy),
                        Offset(w, gy),
                        if (major) majorStroke else minorStroke,
                    )
                    gy += cell
                    gyi++
                }
                // Медленная сканирующая линия голограммы.
                val sweep = ((playbackMs % 3600L).toFloat() / 3600f) * h
                drawLine(
                    accent.copy(alpha = 0.16f),
                    Offset(0f, sweep),
                    Offset(w, sweep),
                    1.dp.toPx(),
                )
                // 3. Радиальное виньетирование по краям.
                drawRect(brush = vignetteBrush, size = size)

                if (groundStart != null && playbackMs >= groundStart) {
                    drawGroundHolo(
                        report = report,
                        precomputed = precomputed,
                        playbackMs = playbackMs,
                        groundStartMs = groundStart,
                        accent = accent,
                        styles = styles,
                        fieldLeft = fieldLeft,
                        fieldRight = fieldRight,
                        fieldTop = fieldTop,
                        fieldBottom = fieldBottom,
                    )
                } else {
                    drawOrbitalHolo(
                        isSpaceAnomaly = isSpaceAnomaly,
                        visualPlaybackMs = visualPlaybackMs,
                        precomputed = precomputed,
                        styles = styles,
                        planetX = planetX,
                        planetR = planetR,
                        planetBrush = planetBrush,
                        shipPosX = shipPosX,
                        shipPosY = shipPosY,
                        fieldLeft = fieldLeft,
                        fieldRight = fieldRight,
                        fieldTop = fieldTop,
                        fieldBottom = fieldBottom,
                    )
                }
            }
        },
    )
}

internal fun DrawScope.drawOrbitalHolo(
    isSpaceAnomaly: Boolean,
    visualPlaybackMs: Long,
    precomputed: HoloReplayPrecomputed,
    styles: HoloCanvasStyles,
    planetX: Float,
    planetR: Float,
    planetBrush: Brush?,
    shipPosX: FloatArray,
    shipPosY: FloatArray,
    fieldLeft: Float,
    fieldRight: Float,
    fieldTop: Float,
    fieldBottom: Float,
) {
    val fieldW = fieldRight - fieldLeft
    val fieldH = fieldBottom - fieldTop
    val cy = fieldTop + fieldH * 0.5f
    val orbitalProgress = (visualPlaybackMs.toFloat() / precomputed.visualOrbitalDurationMs.toFloat().coerceAtLeast(1f))
        .coerceIn(0f, 1f)

    val attackerAxis = fieldLeft + fieldW * 0.06f
    val defenderAxis: Float
    if (isSpaceAnomaly || planetBrush == null) {
        // [V62e-8] Для космических аномалий без штурма планеты не рисуем 2D-планету
        // справа — показываем чистый глубокий космос с тактической сеткой столкновения.
        val cx = fieldLeft + fieldW * 0.5f
        val sectorR = (fieldH * 0.24f).coerceAtLeast(18.dp.toPx())
        drawCircle(
            color = VisorColors.BorderSubtle.copy(alpha = 0.28f),
            radius = sectorR,
            center = Offset(cx, cy),
            style = styles.sectorDashStroke,
        )
        defenderAxis = fieldRight - fieldW * 0.06f
    } else {
        // Планета обороны справа и её орбитальные кольца.
        drawCircle(
            brush = planetBrush,
            radius = planetR,
            center = Offset(planetX, cy),
        )
        drawCircle(HoloDefender.copy(alpha = 0.55f), planetR, Offset(planetX, cy), style = styles.stroke12)
        for (ring in 1..3) {
            val rr = planetR * (1.45f + ring * 0.48f)
            drawCircle(
                color = if (ring == 2) HoloDefenderAlert.copy(alpha = 0.24f) else VisorColors.BorderSubtle.copy(alpha = 0.42f),
                radius = rr,
                center = Offset(planetX, cy),
                style = if (ring == 2) styles.stroke11 else styles.orbitRingDashStroke,
            )
        }
        defenderAxis = planetX + planetR * 1.25f
    }

    // Базовые оси сторон: слева атака (циан), справа противник/оборона (янтарь).
    drawLine(
        VisorColors.AccentHighlight.copy(alpha = 0.36f),
        Offset(attackerAxis, fieldTop + 2.dp.toPx()),
        Offset(attackerAxis, fieldBottom - 2.dp.toPx()),
        1.dp.toPx(),
    )
    val clampedDefenderAxis = (fieldRight - fieldW * 0.04f).coerceAtMost(defenderAxis)
    drawLine(
        HoloDefender.copy(alpha = 0.40f),
        Offset(clampedDefenderAxis, fieldTop + 2.dp.toPx()),
        Offset(clampedDefenderAxis, fieldBottom - 2.dp.toPx()),
        1.dp.toPx(),
    )
    drawLine(
        VisorColors.BorderSubtle.copy(alpha = 0.26f),
        Offset(attackerAxis, cy),
        Offset(fieldRight - fieldW * 0.04f, cy),
        0.8.dp.toPx(),
        pathEffect = styles.centerAxisDashEffect,
    )

    // [V63e/V70d] Плавное боевое маневрирование каждого корабля (примитивные массивы, 0 аллокаций).
    val approachK = (orbitalProgress / 0.18f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val maneuverEnv = when {
        orbitalProgress < 0.18f -> approachK * 0.35f
        orbitalProgress < 0.90f -> 1f
        else -> (1f - (orbitalProgress - 0.90f) / 0.10f).coerceIn(0.25f, 1f)
    }
    val timeSec = visualPlaybackMs / 1000f
    val orderedInstances = precomputed.orderedInstances
    val minShipX = fieldLeft + 14.dp.toPx()
    val maxShipX = fieldRight - 14.dp.toPx()
    val minShipY = fieldTop + 14.dp.toPx()
    val maxShipY = fieldBottom - 18.dp.toPx()
    val pxPerDp = density
    for (i in orderedInstances.indices) {
        val inst = orderedInstances[i]
        val dir = if (inst.side == BattleSide.ATTACKER) 1f else -1f
        val startBack = if (inst.flagship) 0.03f else 0.08f
        val approachOffset = (1f - approachK) * -startBack * dir
        val weaveX = sin(timeSec * inst.maneuverFreq + inst.maneuverPhase) * inst.maneuverAmpX * maneuverEnv
        val weaveY = cos(timeSec * inst.maneuverFreq * 0.85f + inst.maneuverPhase * 1.3f) * inst.maneuverAmpY * maneuverEnv
        shipPosX[i] = (fieldLeft + fieldW * (inst.baseFracX + approachOffset) + weaveX * pxPerDp)
            .coerceIn(minShipX, maxShipX)
        shipPosY[i] = (fieldTop + fieldH * inst.baseFracY + weaveY * pxPerDp)
            .coerceIn(minShipY, maxShipY)
    }

    // Флагманы уже отсортированы первыми в `orderedInstances`, эскорт — поверх.
    for (i in orderedInstances.indices) {
        val inst = orderedInstances[i]
        val center = Offset(shipPosX[i], shipPosY[i])
        val destroyAt = inst.destroyAtVisualMs
        val baseColor = if (inst.side == BattleSide.ATTACKER) VisorColors.AccentPrimary else HoloDefender
        val facing = if (inst.side == BattleSide.ATTACKER) 1f else -1f
        if (destroyAt != null && visualPlaybackMs >= destroyAt) {
            // [V63e] Вспышка и распад при уничтожении, после чего корабль ПОЛНОСТЬЮ исчезает.
            val ageMs = visualPlaybackMs - destroyAt
            if (ageMs in 0L..DESTROY_TRAIL_MS) {
                drawDestroyFlare(center, ageMs, baseColor, styles)
            }
            continue
        }
        drawHoloShipGlyph(
            hull = inst.hull,
            center = center,
            facing = facing,
            color = baseColor,
            alpha = 1f,
            flagship = inst.flagship,
            reusablePath = styles.reusablePath,
            styles = styles,
        )
    }

    // [V64a-05/V70d] Компактные полоски прочности (HP) и живые дроби `живых / всего` (0 аллокаций).
    val formation = precomputed.formation
    val groupIndices = precomputed.groupInstanceIndices
    val countPaint = styles.countPaint
    val labelBuilder = styles.labelBuilder
    val barH = 3.dp.toPx()
    val barOffsetFlagship = 13.dp.toPx()
    val barOffsetEscort = 9.dp.toPx()
    val barWFlagship = 30.dp.toPx()
    val barWEscort = 24.dp.toPx()
    val barMaxTop = fieldBottom - 14.dp.toPx()
    val labelDy = barH + 8.5.dp.toPx()
    val labelMaxY = fieldBottom - 3.dp.toPx()
    val deadMinX = fieldLeft + 16.dp.toPx()
    val deadMaxX = fieldRight - 16.dp.toPx()
    val deadMinY = fieldTop + 14.dp.toPx()
    val deadMaxY = fieldBottom - 6.dp.toPx()
    val deadColorArgb = android.graphics.Color.argb(
        185,
        (VisorColors.Danger.red * 255).toInt(),
        (VisorColors.Danger.green * 255).toInt(),
        (VisorColors.Danger.blue * 255).toInt(),
    )

    for (gIdx in formation.indices) {
        val group = formation[gIdx]
        val indices = groupIndices[gIdx]
        val totalVisible = indices.size
        var aliveCount = 0
        var sumX = 0f
        var maxY = 0f
        for (k in indices.indices) {
            val instIdx = indices[k]
            if (instIdx < 0) continue
            val inst = orderedInstances[instIdx]
            val d = inst.destroyAtVisualMs
            if (d == null || visualPlaybackMs < d) {
                aliveCount++
                sumX += shipPosX[instIdx]
                val py = shipPosY[instIdx]
                if (py > maxY) maxY = py
            }
        }
        val aliveRatio = aliveCount.toFloat() / totalVisible.toFloat().coerceAtLeast(1f)
        val hpFraction = when {
            aliveCount == 0 -> 0f
            group.survivingCount == 0 && orbitalProgress >= 0.90f -> 0f
            else -> {
                val targetFinal = group.survivingCount.toFloat() / group.initialCount.toFloat().coerceAtLeast(1f)
                (aliveRatio * (1f - orbitalProgress * 0.15f) + targetFinal * (orbitalProgress * 0.15f))
                    .coerceIn(0f, 1f)
            }
        }
        val liveCount = when {
            aliveCount == 0 || hpFraction <= 0.01f -> 0
            orbitalProgress >= 0.99f -> group.survivingCount.coerceIn(0, group.initialCount)
            aliveCount == totalVisible -> group.initialCount
            else -> kotlin.math.ceil(group.initialCount * aliveRatio.toDouble()).toInt()
                .coerceIn(group.survivingCount.coerceAtLeast(1), group.initialCount)
        }
        val sideColor = if (group.side == BattleSide.ATTACKER) VisorColors.AccentHighlight else HoloDefender
        if (aliveCount > 0 && hpFraction > 0.01f) {
            val cx = sumX / aliveCount
            val barW = if (group.flagship) barWFlagship else barWEscort
            val barLeft = cx - barW * 0.5f
            val barTop = (maxY + if (group.flagship) barOffsetFlagship else barOffsetEscort).coerceAtMost(barMaxTop)
            drawRect(
                color = Color(0xFF030B14).copy(alpha = 0.88f),
                topLeft = Offset(barLeft, barTop),
                size = Size(barW, barH),
            )
            drawRect(
                color = sideColor.copy(alpha = 0.92f),
                topLeft = Offset(barLeft, barTop),
                size = Size(barW * hpFraction, barH),
            )
            drawRect(
                color = VisorColors.BorderSubtle.copy(alpha = 0.70f),
                topLeft = Offset(barLeft, barTop),
                size = Size(barW, barH),
                style = styles.stroke06,
            )
            countPaint.color = android.graphics.Color.argb(
                235,
                (sideColor.red * 255).toInt(),
                (sideColor.green * 255).toInt(),
                (sideColor.blue * 255).toInt(),
            )
            val labelY = (barTop + labelDy).coerceAtMost(labelMaxY)
            labelBuilder.setLength(0)
            labelBuilder.append(liveCount).append('/').append(group.initialCount)
            drawContext.canvas.nativeCanvas.drawText(
                labelBuilder,
                0,
                labelBuilder.length,
                cx,
                labelY,
                countPaint,
            )
        } else {
            val cx = (fieldLeft + fieldW * group.baseFracX).coerceIn(deadMinX, deadMaxX)
            val deadCy = (fieldTop + fieldH * group.baseFracY).coerceIn(deadMinY, deadMaxY)
            countPaint.color = deadColorArgb
            labelBuilder.setLength(0)
            labelBuilder.append("0/").append(group.initialCount)
            drawContext.canvas.nativeCanvas.drawText(
                labelBuilder,
                0,
                labelBuilder.length,
                cx,
                deadCy,
                countPaint,
            )
        }
    }

    // [V63e/V70d] Летящие короткие импульсы/трассеры и вспышки попаданий/щита (0 аллокаций).
    val impactGlowMs = 240L
    val indexedVolleys = precomputed.indexedVolleys
    val reusablePath = styles.reusablePath
    for (vIdx in indexedVolleys.indices) {
        val volley = indexedVolleys[vIdx]
        val dt = visualPlaybackMs - volley.fireMs
        if (dt < 0L || dt > volley.flightMs + impactGlowMs) continue
        val sx = shipPosX[volley.shooterIdx]
        val sy = shipPosY[volley.shooterIdx]
        val ex = shipPosX[volley.targetIdx]
        val ey = shipPosY[volley.targetIdx]
        val end = Offset(ex, ey)
        val fromAttacker = volley.fromSide == BattleSide.ATTACKER
        val tracer = if (fromAttacker) VisorColors.AccentHighlight else HoloDefender
        val hitColor = if (fromAttacker) HoloDefender else VisorColors.AccentHighlight
        val segX = ex - sx
        val segY = ey - sy

        if (dt <= volley.flightMs) {
            val t = (dt.toFloat() / volley.flightMs.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            val tailT = (t - 0.16f).coerceAtLeast(0f)
            val headPt = Offset(sx + segX * t, sy + segY * t)
            val tailPt = Offset(sx + segX * tailT, sy + segY * tailT)
            when (volley.style) {
                WeaponStyle.MISSILE -> {
                    drawLine(
                        HoloDefenderAlert.copy(alpha = 0.65f),
                        tailPt,
                        headPt,
                        1.4.dp.toPx(),
                        pathEffect = styles.missileDashEffect,
                    )
                    drawCircle(HoloDefenderAlert.copy(alpha = 0.95f), 2.5.dp.toPx(), headPt)
                    drawCircle(Color.White.copy(alpha = 0.90f), 1.0.dp.toPx(), headPt)
                }
                WeaponStyle.PLASMA -> {
                    drawLine(tracer.copy(alpha = 0.35f), tailPt, headPt, 4.6.dp.toPx())
                    drawLine(tracer.copy(alpha = 0.95f), tailPt, headPt, 1.9.dp.toPx())
                    drawCircle(tracer, 2.8.dp.toPx(), headPt)
                    drawCircle(Color.White.copy(alpha = 0.92f), 1.2.dp.toPx(), headPt)
                }
                else -> {
                    drawLine(tracer.copy(alpha = 0.38f), tailPt, headPt, 3.6.dp.toPx())
                    drawLine(tracer.copy(alpha = 0.98f), tailPt, headPt, 1.5.dp.toPx())
                    drawCircle(Color.White.copy(alpha = 0.92f), 1.1.dp.toPx(), headPt)
                }
            }
        }
        // Вспышка попадания и щитовое кольцо на цели.
        val hitThreshold = (volley.flightMs * 0.84f).toLong()
        if (dt >= hitThreshold) {
            val hitAge = ((dt - hitThreshold).toFloat() /
                (volley.flightMs * 0.16f + impactGlowMs).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val fade = 1f - hitAge
            drawCircle(
                color = hitColor.copy(alpha = 0.78f * fade),
                radius = 4.5.dp.toPx() + 9.5.dp.toPx() * hitAge,
                center = end,
                style = styles.stroke14,
            )
            val hexR = 4.5.dp.toPx() * (0.75f + 0.55f * fade)
            reusablePath.reset()
            for (corner in 0 until 6) {
                val angle = (Math.PI / 3.0 * corner - Math.PI / 6.0).toFloat()
                val hx = ex + cos(angle) * hexR
                val hy = ey + sin(angle) * hexR
                if (corner == 0) reusablePath.moveTo(hx, hy) else reusablePath.lineTo(hx, hy)
            }
            reusablePath.close()
            drawPath(
                reusablePath,
                HoloDefenderAlert.copy(alpha = 0.72f * fade),
                style = styles.stroke09,
            )
        }
    }
}

/** Расширяющееся кольцо затухания уничтоженной единицы с искрами (0 аллокаций). */
internal fun DrawScope.drawDestroyFlare(
    center: Offset,
    ageMillis: Long,
    tint: Color,
    styles: HoloCanvasStyles,
) {
    val age = (ageMillis.toFloat() / DESTROY_TRAIL_MS.toFloat()).coerceIn(0f, 1f)
    val fade = 1f - age
    drawCircle(
        color = VisorColors.Danger.copy(alpha = 0.90f * fade),
        radius = 5.dp.toPx() + 15.dp.toPx() * age,
        center = center,
        style = styles.stroke18,
    )
    drawCircle(
        color = HoloDefender.copy(alpha = 0.80f * fade),
        radius = 2.dp.toPx() + 7.dp.toPx() * age,
        center = center,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.85f * fade * fade),
        radius = 3.dp.toPx() * (1f - age * 0.5f),
        center = center,
    )
    val sparkInner = 4.dp.toPx() + 6.dp.toPx() * age
    val sparkOuter = 8.dp.toPx() + 13.dp.toPx() * age
    val sparkWidth = 1.1.dp.toPx()
    val sparkColor = tint.copy(alpha = 0.75f * fade)
    for (s in 0 until 6) {
        val ang = (Math.PI / 3.0 * s + 0.35).toFloat()
        val c = cos(ang)
        val sn = sin(ang)
        drawLine(
            color = sparkColor,
            start = Offset(center.x + c * sparkInner, center.y + sn * sparkInner),
            end = Offset(center.x + c * sparkOuter, center.y + sn * sparkOuter),
            strokeWidth = sparkWidth,
        )
    }
}
