package com.voidalliances.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.combat.WeaponStyle
import com.voidalliances.core.model.Faction
import kotlin.math.cos
import kotlin.math.sin

/**
 * Строго 2D-голографический Canvas боя в стиле Visor HUD v2.2.
 *
 * Глубокий тёмно-синий тактический фон, тонкая сетка, радиальное виньетирование,
 * чёткое разделение сторон (атакующий — циан, защитник — янтарь/алый),
 * силуэты классов, плавное движение отрядов по траекториям манёвров,
 * лазерные/плазменные трассеры, вспышки попаданий и щитов, переход к
 * наземному штурму. Никакого 3D-рендера.
 */
@Composable
internal fun HoloReplayCanvas(
    report: BattleReport,
    playbackMs: Long,
    visualPlaybackMs: Long,
    visualOrbitalDurationMs: Long,
    accent: Color,
    attackerFaction: Faction,
    balance: ForceBalance,
    groundStartMs: Long?,
    units: List<HoloUnit>,
    formation: List<HoloFormationGroup>,
    volleys: List<HoloVolley>,
    destroyedAt: Map<String, Long>,
    modifier: Modifier = Modifier,
) {
    val groundStart = groundStartMs
    val countPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val fieldLeft = 10.dp.toPx()
        val fieldRight = (w - 10.dp.toPx()).coerceAtLeast(fieldLeft + 1f)
        val fieldTop = 22.dp.toPx()
        val fieldBottom = (h - 20.dp.toPx()).coerceAtLeast(fieldTop + 1f)

        // 1. Глубокий тёмно-синий фон и радиальное виньетирование.
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(HoloBgTop, HoloBgMid, HoloBgDeep),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            size = size,
        )
        // 2. Тонкая голографическая сетка.
        val cell = 20.dp.toPx()
        var gx = 0f
        var gxi = 0
        while (gx <= w + cell) {
            drawLine(
                VisorColors.BorderSubtle.copy(alpha = if (gxi % 4 == 0) 0.20f else 0.09f),
                Offset(gx, 0f),
                Offset(gx, h),
                if (gxi % 4 == 0) 0.8.dp.toPx() else 0.5.dp.toPx(),
            )
            gx += cell
            gxi++
        }
        var gy = 0f
        var gyi = 0
        while (gy <= h + cell) {
            drawLine(
                VisorColors.BorderSubtle.copy(alpha = if (gyi % 4 == 0) 0.20f else 0.09f),
                Offset(0f, gy),
                Offset(w, gy),
                if (gyi % 4 == 0) 0.8.dp.toPx() else 0.5.dp.toPx(),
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
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, HoloBgDeep.copy(alpha = 0.88f)),
                center = Offset(w / 2f, h / 2f),
                radius = maxOf(w, h) * 0.66f,
            ),
            size = size,
        )

        if (groundStart != null && playbackMs >= groundStart) {
            drawGroundHolo(
                report = report,
                playbackMs = playbackMs,
                groundStartMs = groundStart,
                accent = accent,
                fieldLeft = fieldLeft,
                fieldRight = fieldRight,
                fieldTop = fieldTop,
                fieldBottom = fieldBottom,
            )
        } else {
            drawOrbitalHolo(
                report = report,
                visualPlaybackMs = visualPlaybackMs,
                visualOrbitalDurationMs = visualOrbitalDurationMs,
                formation = formation,
                volleys = volleys,
                countPaint = countPaint,
                fieldLeft = fieldLeft,
                fieldRight = fieldRight,
                fieldTop = fieldTop,
                fieldBottom = fieldBottom,
            )
        }
    }
}

internal fun DrawScope.drawOrbitalHolo(
    report: BattleReport,
    visualPlaybackMs: Long,
    visualOrbitalDurationMs: Long,
    formation: List<HoloFormationGroup>,
    volleys: List<HoloVolley>,
    countPaint: android.graphics.Paint,
    fieldLeft: Float,
    fieldRight: Float,
    fieldTop: Float,
    fieldBottom: Float,
) {
    val fieldW = fieldRight - fieldLeft
    val fieldH = fieldBottom - fieldTop
    val cy = fieldTop + fieldH * 0.5f
    val orbitalProgress = (visualPlaybackMs.toFloat() / visualOrbitalDurationMs.toFloat().coerceAtLeast(1f))
        .coerceIn(0f, 1f)

    val isSpaceAnomaly = report.isSpaceAnomalyBattle() || report.isCitadelRaid()
    val attackerAxis = fieldLeft + fieldW * 0.06f
    val defenderAxis: Float
    if (isSpaceAnomaly) {
        // [V62e-8] Для космических аномалий без штурма планеты не рисуем 2D-планету
        // справа — показываем чистый глубокий космос с тактической сеткой столкновения.
        val cx = fieldLeft + fieldW * 0.5f
        val sectorR = (fieldH * 0.24f).coerceAtLeast(18.dp.toPx())
        drawCircle(
            color = VisorColors.BorderSubtle.copy(alpha = 0.28f),
            radius = sectorR,
            center = Offset(cx, cy),
            style = Stroke(
                width = 0.8.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx())),
            ),
        )
        defenderAxis = fieldRight - fieldW * 0.06f
    } else {
        // Планета обороны справа и её орбитальные кольца.
        val planetX = fieldLeft + fieldW * 0.82f
        val planetR = (fieldH * 0.15f).coerceAtLeast(10.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF12395A), Color(0xFF071A2B)),
                center = Offset(planetX - planetR * 0.25f, cy - planetR * 0.25f),
                radius = planetR * 1.6f,
            ),
            radius = planetR,
            center = Offset(planetX, cy),
        )
        drawCircle(HoloDefender.copy(alpha = 0.55f), planetR, Offset(planetX, cy), style = Stroke(1.2.dp.toPx()))
        for (ring in 1..3) {
            val rr = planetR * (1.45f + ring * 0.48f)
            drawCircle(
                color = if (ring == 2) HoloDefenderAlert.copy(alpha = 0.24f) else VisorColors.BorderSubtle.copy(alpha = 0.42f),
                radius = rr,
                center = Offset(planetX, cy),
                style = Stroke(
                    width = if (ring == 2) 1.1.dp.toPx() else 0.7.dp.toPx(),
                    pathEffect = if (ring != 2) {
                        PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))
                    } else null,
                ),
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
    drawLine(
        HoloDefender.copy(alpha = 0.40f),
        Offset((fieldRight - fieldW * 0.04f).coerceAtMost(defenderAxis), fieldTop + 2.dp.toPx()),
        Offset((fieldRight - fieldW * 0.04f).coerceAtMost(defenderAxis), fieldBottom - 2.dp.toPx()),
        1.dp.toPx(),
    )
    drawLine(
        VisorColors.BorderSubtle.copy(alpha = 0.26f),
        Offset(attackerAxis, cy),
        Offset(fieldRight - fieldW * 0.04f, cy),
        0.8.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx())),
    )

    // [V63e] Плавное боевое маневрирование каждого корабля в эшелоне:
    // сближение (0..0.18), дуги облёта / перестроение по Y и X (0.18..0.90), удержание (0.90..1.0).
    val approachK = (orbitalProgress / 0.18f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val maneuverEnv = when {
        orbitalProgress < 0.18f -> approachK * 0.35f
        orbitalProgress < 0.90f -> 1f
        else -> (1f - (orbitalProgress - 0.90f) / 0.10f).coerceIn(0.25f, 1f)
    }
    val timeSec = visualPlaybackMs / 1000f
    val shipPositions = HashMap<String, Offset>(formation.sumOf { it.instances.size })
    val allInstances = formation.flatMap { it.instances }
    allInstances.forEach { inst ->
        val dir = if (inst.side == BattleSide.ATTACKER) 1f else -1f
        val startBack = if (inst.flagship) 0.03f else 0.08f
        val approachOffset = (1f - approachK) * -startBack * dir
        val weaveX = sin(timeSec * inst.maneuverFreq + inst.maneuverPhase) * inst.maneuverAmpX * maneuverEnv
        val weaveY = cos(timeSec * inst.maneuverFreq * 0.85f + inst.maneuverPhase * 1.3f) * inst.maneuverAmpY * maneuverEnv
        val px = (fieldLeft + fieldW * (inst.baseFracX + approachOffset) + weaveX.dp.toPx())
            .coerceIn(fieldLeft + 14.dp.toPx(), fieldRight - 14.dp.toPx())
        val py = (fieldTop + fieldH * inst.baseFracY + weaveY.dp.toPx())
            .coerceIn(fieldTop + 14.dp.toPx(), fieldBottom - 18.dp.toPx())
        shipPositions[inst.id] = Offset(px, py)
    }

    // Флагманы рисуются первыми в тылу, эскорт — поверх.
    val orderedInstances = allInstances.filter { it.flagship } + allInstances.filterNot { it.flagship }
    orderedInstances.forEach { inst ->
        val center = shipPositions[inst.id] ?: return@forEach
        val destroyAt = inst.destroyAtVisualMs
        val baseColor = if (inst.side == BattleSide.ATTACKER) VisorColors.AccentPrimary else HoloDefender
        val facing = if (inst.side == BattleSide.ATTACKER) 1f else -1f
        if (destroyAt != null && visualPlaybackMs >= destroyAt) {
            // [V63e] Вспышка и распад при уничтожении, после чего корабль ПОЛНОСТЬЮ исчезает.
            val ageMs = visualPlaybackMs - destroyAt
            if (ageMs in 0L..DESTROY_TRAIL_MS) {
                drawDestroyFlare(center, ageMs, baseColor)
            }
            return@forEach
        }
        drawHoloShipGlyph(
            hull = inst.hull,
            center = center,
            facing = facing,
            color = baseColor,
            alpha = 1f,
            flagship = inst.flagship,
        )
    }

    // [V64a-05] Компактные полоски прочности (HP) и живые дроби `живых / всего` у каждой эскадрильи (включая `0/N`).
    countPaint.textSize = 8.2.dp.toPx()
    formation.forEach { group ->
        val aliveInstances = group.instances.filter { inst ->
            val d = inst.destroyAtVisualMs
            d == null || visualPlaybackMs < d
        }
        val aliveRatio = aliveInstances.size.toFloat() / group.instances.size.toFloat().coerceAtLeast(1f)
        val hpFraction = when {
            aliveInstances.isEmpty() -> 0f
            group.survivingCount == 0 && orbitalProgress >= 0.90f -> 0f
            else -> {
                val targetFinal = group.survivingCount.toFloat() / group.initialCount.toFloat().coerceAtLeast(1f)
                (aliveRatio * (1f - orbitalProgress * 0.15f) + targetFinal * (orbitalProgress * 0.15f))
                    .coerceIn(0f, 1f)
            }
        }
        val liveCount = when {
            aliveInstances.isEmpty() || hpFraction <= 0.01f -> 0
            orbitalProgress >= 0.99f -> group.survivingCount.coerceIn(0, group.initialCount)
            aliveInstances.size == group.instances.size -> group.initialCount
            else -> kotlin.math.ceil(group.initialCount * aliveRatio.toDouble()).toInt()
                .coerceIn(group.survivingCount.coerceAtLeast(1), group.initialCount)
        }
        val sideColor = if (group.side == BattleSide.ATTACKER) VisorColors.AccentHighlight else HoloDefender
        if (aliveInstances.isNotEmpty() && hpFraction > 0.01f) {
            var sumX = 0f
            var maxY = 0f
            aliveInstances.forEach { inst ->
                val p = shipPositions[inst.id] ?: return@forEach
                sumX += p.x
                if (p.y > maxY) maxY = p.y
            }
            val cx = sumX / aliveInstances.size
            val barW = (if (group.flagship) 30.dp else 24.dp).toPx()
            val barH = 3.dp.toPx()
            val barLeft = cx - barW / 2f
            val barTop = (maxY + (if (group.flagship) 13.dp else 9.dp).toPx()).coerceAtMost(fieldBottom - 14.dp.toPx())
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
                style = Stroke(0.6.dp.toPx()),
            )
            countPaint.color = android.graphics.Color.argb(
                235,
                (sideColor.red * 255).toInt(),
                (sideColor.green * 255).toInt(),
                (sideColor.blue * 255).toInt(),
            )
            val labelY = (barTop + barH + 8.5.dp.toPx()).coerceAtMost(fieldBottom - 3.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(
                "$liveCount/${group.initialCount}",
                cx,
                labelY,
                countPaint,
            )
        } else {
            // Уничтоженная эскадрилья: компактная приглушённая метка `0/N` в точке строя.
            val cx = (fieldLeft + fieldW * group.baseFracX)
                .coerceIn(fieldLeft + 16.dp.toPx(), fieldRight - 16.dp.toPx())
            val cy = (fieldTop + fieldH * group.baseFracY)
                .coerceIn(fieldTop + 14.dp.toPx(), fieldBottom - 6.dp.toPx())
            val deadColor = VisorColors.Danger
            countPaint.color = android.graphics.Color.argb(
                185,
                (deadColor.red * 255).toInt(),
                (deadColor.green * 255).toInt(),
                (deadColor.blue * 255).toInt(),
            )
            drawContext.canvas.nativeCanvas.drawText(
                "0/${group.initialCount}",
                cx,
                cy,
                countPaint,
            )
        }
    }

    // [V63e] Летящие короткие импульсы/трассеры и вспышки попаданий/щита (никаких сплошных линий!).
    val impactGlowMs = 240L
    volleys.forEach { volley ->
        val dt = visualPlaybackMs - volley.fireMs
        if (dt < 0L || dt > volley.flightMs + impactGlowMs) return@forEach
        val start = shipPositions[volley.shooterId] ?: return@forEach
        val end = shipPositions[volley.targetId] ?: return@forEach
        val fromAttacker = volley.fromSide == BattleSide.ATTACKER
        val tracer = if (fromAttacker) VisorColors.AccentHighlight else HoloDefender
        val hitColor = if (fromAttacker) HoloDefender else VisorColors.AccentHighlight
        val segX = end.x - start.x
        val segY = end.y - start.y

        if (dt <= volley.flightMs) {
            val t = (dt.toFloat() / volley.flightMs.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            val tailT = (t - 0.16f).coerceAtLeast(0f)
            val headPt = Offset(start.x + segX * t, start.y + segY * t)
            val tailPt = Offset(start.x + segX * tailT, start.y + segY * tailT)
            when (volley.style) {
                WeaponStyle.MISSILE -> {
                    drawLine(
                        HoloDefenderAlert.copy(alpha = 0.65f),
                        tailPt,
                        headPt,
                        1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())),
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
        if (dt >= (volley.flightMs * 0.84f).toLong()) {
            val hitAge = ((dt - (volley.flightMs * 0.84f).toLong()).toFloat() /
                (volley.flightMs * 0.16f + impactGlowMs).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val fade = 1f - hitAge
            drawCircle(
                color = hitColor.copy(alpha = 0.78f * fade),
                radius = 4.5.dp.toPx() + 9.5.dp.toPx() * hitAge,
                center = end,
                style = Stroke(1.4.dp.toPx()),
            )
            val hexR = 4.5.dp.toPx() * (0.75f + 0.55f * fade)
            val hex = Path()
            for (corner in 0 until 6) {
                val angle = (Math.PI / 3.0 * corner - Math.PI / 6.0).toFloat()
                val hx = end.x + cos(angle) * hexR
                val hy = end.y + sin(angle) * hexR
                if (corner == 0) hex.moveTo(hx, hy) else hex.lineTo(hx, hy)
            }
            hex.close()
            drawPath(
                hex,
                HoloDefenderAlert.copy(alpha = 0.72f * fade),
                style = Stroke(0.9.dp.toPx()),
            )
        }
    }
}

/** Расширяющееся кольцо затухания уничтоженной единицы с искрами. */
internal fun DrawScope.drawDestroyFlare(center: Offset, ageMillis: Long, tint: Color) {
    val age = (ageMillis.toFloat() / DESTROY_TRAIL_MS.toFloat()).coerceIn(0f, 1f)
    val fade = 1f - age
    drawCircle(
        color = VisorColors.Danger.copy(alpha = 0.90f * fade),
        radius = 5.dp.toPx() + 15.dp.toPx() * age,
        center = center,
        style = Stroke(1.8.dp.toPx()),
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
    for (s in 0 until 6) {
        val ang = (Math.PI / 3.0 * s + 0.35).toFloat()
        drawLine(
            color = tint.copy(alpha = 0.75f * fade),
            start = Offset(center.x + cos(ang) * sparkInner, center.y + sin(ang) * sparkInner),
            end = Offset(center.x + cos(ang) * sparkOuter, center.y + sin(ang) * sparkOuter),
            strokeWidth = 1.1.dp.toPx(),
        )
    }
}
