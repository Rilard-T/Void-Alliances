package com.voidalliances.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.voidalliances.core.model.CargoAutoRoute
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.StarSystem
import kotlin.math.hypot

// ==========================================================================
// [V66b-1] Слой визуализации односторонних (`A → B`), двусторонних (`A ↔ B`)
// и поставленных на паузу (`paused == true`) автомаршрутов снабжения
// `CargoAutoRoute` поверх гиперсети Галактики.
// 0 аллокаций в `Canvas` draw-loop: все рёбра и подписи предвычисляются в
// `remember`, а дуги и стрелки рисуются через переиспользуемые `Path` и `Stroke`.
// ==========================================================================

internal data class GalaxyAutoRouteEdge(
    val fromSystem: StarSystem,
    val toSystem: StarSystem,
    val fromIdx: Int,
    val toIdx: Int,
    val activeCount: Int,
    val pausedCount: Int,
    val bidirectional: Boolean,
    val allPaused: Boolean,
    val badgeText: String,
)

/**
 * Агрегирует `CargoAutoRoute` по парам систем `{A, B}`:
 * - если есть обратный груз (`returnCargo.totalUnits > EPSILON`) или маршруты
 *   в обе стороны (`A→B` и `B→A`), ребро помечается как двустороннее (`A ↔ B`);
 * - маршруты на паузе (`paused == true`, напр. после `PAUSE_TARGET_CAPTURED`)
 *   тоже отображаются приглушённым янтарно-красным пунктиром с меткой паузы.
 */
internal fun buildGalaxyAutoRouteEdges(
    routes: List<CargoAutoRoute>,
    planets: List<Planet>,
    systemsById: Map<String, StarSystem>,
    systemIndexById: Map<String, Int>,
): List<GalaxyAutoRouteEdge> {
    if (routes.isEmpty()) return emptyList()
    val planetsById = planets.associateBy { it.id }

    class Accumulator(
        val canonicalFromId: String,
        val canonicalToId: String,
    ) {
        var forwardActive = 0
        var reverseActive = 0
        var pausedCount = 0
        var hasReturnCargo = false
    }

    val byPair = LinkedHashMap<String, Accumulator>()
    routes.forEach { route ->
        val fromSysId = planetsById[route.fromPlanetId]?.systemId ?: return@forEach
        val toSysId = planetsById[route.toPlanetId]?.systemId ?: return@forEach
        if (fromSysId == toSysId) return@forEach
        if (fromSysId !in systemsById || toSysId !in systemsById) return@forEach

        val key = if (fromSysId < toSysId) "$fromSysId|$toSysId" else "$toSysId|$fromSysId"
        val acc = byPair.getOrPut(key) { Accumulator(fromSysId, toSysId) }
        val isForward = fromSysId == acc.canonicalFromId
        if (route.paused) {
            acc.pausedCount++
        } else {
            if (isForward) acc.forwardActive++ else acc.reverseActive++
        }
        if (route.returnCargo.totalUnits > Resources.EPSILON) {
            acc.hasReturnCargo = true
        }
    }

    return byPair.values.mapNotNull { acc ->
        val fromSys = systemsById[acc.canonicalFromId] ?: return@mapNotNull null
        val toSys = systemsById[acc.canonicalToId] ?: return@mapNotNull null
        val fromIdx = systemIndexById[fromSys.id] ?: -1
        val toIdx = systemIndexById[toSys.id] ?: -1
        val activeCount = acc.forwardActive + acc.reverseActive
        val allPaused = activeCount == 0 && acc.pausedCount > 0
        val bidirectional = acc.hasReturnCargo || (acc.forwardActive > 0 && acc.reverseActive > 0)
        val total = activeCount + acc.pausedCount
        val badgeText = when {
            allPaused -> if (acc.pausedCount > 1) "ПАУЗА ×${acc.pausedCount}" else "ПАУЗА"
            bidirectional -> if (total > 1) "АВТО A↔B ×$total" else "АВТО A↔B"
            else -> if (total > 1) "АВТО A→B ×$total" else "АВТО A→B"
        }
        GalaxyAutoRouteEdge(
            fromSystem = fromSys,
            toSystem = toSys,
            fromIdx = fromIdx,
            toIdx = toIdx,
            activeCount = activeCount,
            pausedCount = acc.pausedCount,
            bidirectional = bidirectional,
            allPaused = allPaused,
            badgeText = badgeText,
        )
    }
}

/**
 * Отрисовка автомаршрутов `A → B` / `A ↔ B` и маршрутов на паузе в `DrawScope`
 * без покадровых аллокаций.
 */
internal fun DrawScope.drawGalaxyAutoRoutes(
    edges: List<GalaxyAutoRouteEdge>,
    sysScreenX: FloatArray,
    sysScreenY: FloatArray,
    w: Float,
    h: Float,
    margin: Float,
    nowMs: Long,
    lod: GalaxyZoomLod,
    showActivity: Boolean,
    showCosmos: Boolean,
    showLabels: Boolean,
    cache: GalaxyAtmosphereCache,
    reusableArcPath: Path,
    reusableArrowPath: Path,
    drawRouteLabel: (text: String, cx: Float, topY: Float, style: TextStyle, color: Color) -> Unit,
) {
    if (edges.isEmpty()) return
    // Показываем в `АКТИВНОСТЬ` на любом зуме и в `КОСМОС` на среднем/ближнем зуме.
    val visibleInCurrentMode = showActivity || (showCosmos && lod != GalaxyZoomLod.MACRO)
    if (!visibleInCurrentMode) return

    val activeColor = VisorColors.Gas
    val returnColor = VisorColors.AccentHighlight
    val pausedColor = VisorColors.Warning
    val pausedBorderColor = VisorColors.PirateRaid
    val baseAlpha = if (showActivity) 0.94f else 0.68f

    val dashSteps = cache.cargoDashStrokes
    val stepIdx = (((nowMs % 2200L) * dashSteps.size) / 2200L).toInt().coerceIn(0, dashSteps.lastIndex)
    val forwardDashStroke = dashSteps[stepIdx]
    val reverseDashStroke = dashSteps[(dashSteps.size - 1 - stepIdx).coerceIn(0, dashSteps.lastIndex)]
    val pulseT = (nowMs % 3000L).toFloat() / 3000f
    val arcCullMargin = margin + 26.dp.toPx()
    val arrowSize = when (lod) {
        GalaxyZoomLod.MACRO -> 4.2.dp.toPx()
        GalaxyZoomLod.SECTOR -> 5.4.dp.toPx()
        GalaxyZoomLod.TACTICAL -> 6.4.dp.toPx()
    }

    for (i in edges.indices) {
        val edge = edges[i]
        if (edge.fromIdx < 0 || edge.toIdx < 0 ||
            edge.fromIdx >= sysScreenX.size || edge.toIdx >= sysScreenX.size
        ) continue

        val ax = sysScreenX[edge.fromIdx]
        val ay = sysScreenY[edge.fromIdx]
        val bx = sysScreenX[edge.toIdx]
        val by = sysScreenY[edge.toIdx]
        if (!isGalaxySegmentVisible(ax, ay, bx, by, w, h, arcCullMargin)) continue

        val dx = bx - ax
        val dy = by - ay
        val len = hypot(dx, dy).coerceAtLeast(1e-3f)
        val nx = -dy / len
        val ny = dx / len
        val baseArcOffset = (15.dp.toPx()).coerceAtMost(len * 0.22f)

        if (edge.allPaused) {
            // Приглушённый янтарно-красный статичный пунктир + значок паузы `‖`.
            val ctrlX = (ax + bx) * 0.5f + nx * baseArcOffset
            val ctrlY = (ay + by) * 0.5f + ny * baseArcOffset
            reusableArcPath.reset()
            reusableArcPath.moveTo(ax, ay)
            reusableArcPath.quadraticTo(ctrlX, ctrlY, bx, by)
            drawPath(
                path = reusableArcPath,
                color = pausedBorderColor.copy(alpha = 0.14f * baseAlpha),
                style = cache.cargoGlowStroke,
            )
            drawPath(
                path = reusableArcPath,
                color = pausedColor.copy(alpha = 0.62f * baseAlpha),
                style = cache.cargoPausedDashStroke,
            )

            // Значок паузы `‖` в середине дуги.
            val midX = 0.25f * ax + 0.5f * ctrlX + 0.25f * bx
            val midY = 0.25f * ay + 0.5f * ctrlY + 0.25f * by
            val badgeR = 5.5.dp.toPx()
            drawCircle(color = Color(0xDD060B14), radius = badgeR, center = Offset(midX, midY))
            drawCircle(
                color = pausedColor.copy(alpha = 0.85f * baseAlpha),
                radius = badgeR,
                center = Offset(midX, midY),
                style = cache.citadelRingStroke,
            )
            val barH = 2.6.dp.toPx()
            val barOff = 1.6.dp.toPx()
            val barW = 1.3.dp.toPx()
            drawLine(pausedColor, Offset(midX - barOff, midY - barH), Offset(midX - barOff, midY + barH), barW)
            drawLine(pausedColor, Offset(midX + barOff, midY - barH), Offset(midX + barOff, midY + barH), barW)

            if (showLabels && lod != GalaxyZoomLod.MACRO) {
                drawRouteLabel(edge.badgeText, midX, midY + badgeR + 2.dp.toPx(), cache.cargoTagStyle, pausedColor)
            }
            continue
        }

        // Активная прямая ветка `A → B` (верхняя/левая дуга).
        val fwdCtrlX = (ax + bx) * 0.5f + nx * baseArcOffset
        val fwdCtrlY = (ay + by) * 0.5f + ny * baseArcOffset
        reusableArcPath.reset()
        reusableArcPath.moveTo(ax, ay)
        reusableArcPath.quadraticTo(fwdCtrlX, fwdCtrlY, bx, by)
        drawPath(
            path = reusableArcPath,
            color = activeColor.copy(alpha = 0.15f * baseAlpha),
            style = cache.cargoGlowStroke,
        )
        drawPath(
            path = reusableArcPath,
            color = activeColor.copy(alpha = 0.80f * baseAlpha),
            style = forwardDashStroke,
        )
        // Анимированная стрелка направления `A → B` по касательной кривой Безье.
        drawBezierArrowhead(
            ax = ax, ay = ay, cx = fwdCtrlX, cy = fwdCtrlY, bx = bx, by = by,
            t = pulseT,
            arrowSize = arrowSize,
            color = activeColor.copy(alpha = 0.95f * baseAlpha),
            reusablePath = reusableArrowPath,
        )

        if (edge.bidirectional) {
            // Обратная ветка `B → A` (симметричная нижняя/правая дуга).
            val revCtrlX = (ax + bx) * 0.5f - nx * baseArcOffset
            val revCtrlY = (ay + by) * 0.5f - ny * baseArcOffset
            reusableArcPath.reset()
            reusableArcPath.moveTo(bx, by)
            reusableArcPath.quadraticTo(revCtrlX, revCtrlY, ax, ay)
            drawPath(
                path = reusableArcPath,
                color = returnColor.copy(alpha = 0.14f * baseAlpha),
                style = cache.cargoGlowStroke,
            )
            drawPath(
                path = reusableArcPath,
                color = returnColor.copy(alpha = 0.76f * baseAlpha),
                style = reverseDashStroke,
            )
            val revT = (pulseT + 0.5f) % 1f
            drawBezierArrowhead(
                ax = bx, ay = by, cx = revCtrlX, cy = revCtrlY, bx = ax, by = ay,
                t = revT,
                arrowSize = arrowSize,
                color = returnColor.copy(alpha = 0.94f * baseAlpha),
                reusablePath = reusableArrowPath,
            )
        }

        if (showLabels && lod != GalaxyZoomLod.MACRO) {
            val midX = 0.25f * ax + 0.5f * fwdCtrlX + 0.25f * bx
            val midY = 0.25f * ay + 0.5f * fwdCtrlY + 0.25f * by
            if (midX >= -56.dp.toPx() && midX <= w + 56.dp.toPx() &&
                midY >= -36.dp.toPx() && midY <= h + 36.dp.toPx()
            ) {
                drawRouteLabel(
                    edge.badgeText,
                    midX,
                    midY - 12.dp.toPx(),
                    cache.cargoTagStyle,
                    if (edge.bidirectional) returnColor else activeColor,
                )
            }
        }
    }
}

/** Рисует стрелку-шеврон по квадратичной кривой Безье в точке [t] (`0` аллокаций). */
private fun DrawScope.drawBezierArrowhead(
    ax: Float,
    ay: Float,
    cx: Float,
    cy: Float,
    bx: Float,
    by: Float,
    t: Float,
    arrowSize: Float,
    color: Color,
    reusablePath: Path,
) {
    val omt = 1f - t
    val px = omt * omt * ax + 2f * omt * t * cx + t * t * bx
    val py = omt * omt * ay + 2f * omt * t * cy + t * t * by
    // Производная квадратичной Безье B'(t) = 2(1-t)(C-A) + 2t(B-C).
    val tx = 2f * omt * (cx - ax) + 2f * t * (bx - cx)
    val ty = 2f * omt * (cy - ay) + 2f * t * (by - cy)
    val tLen = hypot(tx, ty).coerceAtLeast(1e-3f)
    val ux = tx / tLen
    val uy = ty / tLen
    val pxN = -uy
    val pyN = ux

    reusablePath.reset()
    reusablePath.moveTo(px + ux * arrowSize, py + uy * arrowSize)
    reusablePath.lineTo(
        px - ux * arrowSize * 0.75f + pxN * arrowSize * 0.65f,
        py - uy * arrowSize * 0.75f + pyN * arrowSize * 0.65f,
    )
    reusablePath.lineTo(px - ux * arrowSize * 0.25f, py - uy * arrowSize * 0.25f)
    reusablePath.lineTo(
        px - ux * arrowSize * 0.75f - pxN * arrowSize * 0.65f,
        py - uy * arrowSize * 0.75f - pyN * arrowSize * 0.65f,
    )
    reusablePath.close()
    drawPath(path = reusablePath, color = color)
}
