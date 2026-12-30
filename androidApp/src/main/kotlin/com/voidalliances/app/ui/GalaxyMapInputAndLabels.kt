package com.voidalliances.app.ui

import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.StarSystem
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlinx.coroutines.Job
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.text.TextMeasurer
import com.voidalliances.app.ui.hud.HudTunerConfig

// [V57] Единый обработчик pan + pinch-zoom + tap прямо на Canvas (0 аллокаций в кадре).
internal suspend fun PointerInputScope.galaxyMapPointerHandler(
    state: GameState,
    maxGalaxyScale: Float,
    gesturesEnabledState: State<Boolean>,
    cameraJobState: State<Job?>,
    zoomState: MutableState<Float>,
    panState: MutableState<Offset>,
    tapZoomState: State<Float>,
    tapPanState: State<Offset>,
    tapCitadelsState: State<List<PirateCitadel>>,
    onSystem: (StarSystem) -> Unit,
    onCitadel: (PirateCitadel) -> Unit,
    onNavOpenChange: (Boolean) -> Unit,
    safeHudScale: Float,
    tuner: HudTunerConfig,
    bounds: DoubleArray,
) {
    fun galaxySafeRectLocal(w: Float, h: Float): Rect = galaxySafeRect(w, h, safeHudScale, tuner)
    fun clampPanLocal(rawPan: Offset, w: Float, h: Float, zoom: Float): Offset =
        clampGalaxyPan(rawPan, w, h, zoom, safeHudScale, tuner, maxGalaxyScale)
    fun projectPointFor(gx: Double, gy: Double, w: Float, h: Float, zoom: Float, pan: Offset): Offset =
        projectPoint(gx, gy, w, h, zoom, pan, bounds, safeHudScale, tuner)
    fun projectSystemFor(system: StarSystem, w: Float, h: Float, zoom: Float, pan: Offset): Offset =
        projectSystem(system, w, h, zoom, pan, bounds, safeHudScale, tuner)
    // [V57] Единый обработчик pan + pinch-zoom + tap прямо на Canvas:
    // в V55 дочерний `Canvas.detectTapGestures` потреблял `ACTION_DOWN`
    // в проходе Main раньше родительского `BoxWithConstraints`, из-за чего
    // `awaitFirstDown(requireUnconsumed = true)` полностью замораживал pan/zoom.
    val touchSlopPx = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!gesturesEnabledState.value) return@awaitEachGesture
        cameraJobState.value?.cancel()
        val viewW = size.width.toFloat()
        val viewH = size.height.toFloat()
        val gestureView = galaxySafeRectLocal(viewW, viewH)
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
            if (!gesturesEnabledState.value) break
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) {
                // Одиночный тап без перетаскивания и без пинча:
                // хит-тест звёздных систем и пиратских цитаделей.
                if (!pastSlop && !wasMultiTouch) {
                    val zoom = tapZoomState.value.takeIf { it.isFinite() }
                        ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
                    val pan = clampPanLocal(tapPanState.value, viewW, viewH, zoom)
                    val tapRadius = when {
                        zoom >= 1.6f -> 56.dp.toPx()
                        zoom >= 0.95f -> 50.dp.toPx()
                        else -> 48.dp.toPx()
                    }
                    var bestSystem: StarSystem? = null
                    var bestDist = tapRadius * tapRadius
                    state.systems.forEach { system ->
                        val p = projectSystemFor(system, viewW, viewH, zoom, pan)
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
                    tapCitadelsState.value.forEach { citadel ->
                        val p = projectPointFor(citadel.gx, citadel.gy, viewW, viewH, zoom, pan)
                        val dx = p.x - downPos.x
                        val dy = p.y - downPos.y
                        val d = dx * dx + dy * dy
                        if (d <= bestCitadelDist) {
                            bestCitadelDist = d
                            bestCitadel = citadel
                        }
                    }
                    if (bestCitadel != null) {
                        onNavOpenChange(false)
                        onCitadel(bestCitadel!!)
                        break
                    }
                    bestSystem?.let {
                        onNavOpenChange(false)
                        onSystem(it)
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
                var nextZoom = zoomState.value
                if (count >= 2 && lastDistance > 1f && distance > 1f) {
                    val factor = (distance / lastDistance).coerceIn(0.82f, 1.22f)
                    nextZoom = (zoomState.value * factor).coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale)
                }
                if (nextZoom != zoomState.value) {
                    // Зум вокруг центроида пальцев.
                    val k = nextZoom / zoomState.value
                    val anchor = centroid - center
                    val panNow = clampPanLocal(panState.value, viewW, viewH, zoomState.value)
                    zoomState.value = nextZoom
                    panState.value = clampPanLocal(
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
                    val basePan = clampPanLocal(panState.value, viewW, viewH, zoomState.value)
                    panState.value = clampPanLocal(
                        Offset(basePan.x + panDelta.x, basePan.y + panDelta.y),
                        viewW,
                        viewH,
                        zoomState.value,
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
}

internal fun isScreenPointVisible(
    px: Float,
    py: Float,
    cullMargin: Float,
    w: Float,
    h: Float,
): Boolean =
    px >= -cullMargin && py >= -cullMargin && px <= w + cullMargin && py <= h + cullMargin

/**
 * Ставит подпись у [topY] без покадровых `TextStyle.copy(...)` и без аллокаций `Rect`.
 * Возвращает нижнюю границу размещённой подписи (`Float.NaN`, если не поместилась).
 */
internal fun DrawScope.drawLabel(
    text: String,
    centerX: Float,
    topY: Float,
    style: TextStyle,
    color: Color,
    pill: Boolean = false,
    attempts: Int = 1,
    altTopY: Float = Float.NaN,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    screenPad: Float,
    labelPad: Float,
    labelPadY: Float,
    labelCollider: GalaxyLabelCollider,
    textMeasurer: TextMeasurer,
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

/** [V70a-2] Проверка пересечения прямоугольника подписи с гало звёзд (0 аллокаций). */
private fun labelRectHitsStarHalo(
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    xs: FloatArray,
    ys: FloatArray,
    halos: FloatArray,
    zoom: Float,
): Boolean {
    val count = minOf(xs.size, ys.size, halos.size)
    val z = zoom.coerceIn(0.75f, 2.25f)
    for (i in 0 until count) {
        val radius = halos[i] * z * 1.15f
        if (radius <= 0.5f) continue
        val hx = xs[i]
        val hy = ys[i]
        if (!hx.isFinite() || !hy.isFinite()) continue
        val nx = if (hx < l) l else if (hx > r) r else hx
        val ny = if (hy < t) t else if (hy > b) b else hy
        val dx = hx - nx
        val dy = hy - ny
        if (dx * dx + dy * dy < radius * radius) return true
    }
    return false
}

/** Подпись фона: без плашки, с мягким 3-шаговым подбором свободной строки (0 аллокаций). */
internal fun DrawScope.drawBackdropLabel(
    label: GalaxyBackdropLabel,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    screenPad: Float,
    labelPad: Float,
    labelCollider: GalaxyLabelCollider,
    textMeasurer: TextMeasurer,
    zoom: Float = 1f,
    starScreenX: FloatArray? = null,
    starScreenY: FloatArray? = null,
    starHaloPx: FloatArray? = null,
) {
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
    val maxLeft = (safeRight - tw - screenPad).coerceAtLeast(safeLeft + screenPad)
    val pinnedNearTop = baseTop <= effectiveMinTop + 1f
    val isAllianceBadge = label.minTopY.isFinite()
    var placedLeft = left
    var placedTop = Float.NaN
    val candL = left - labelPad
    val candR = left + tw + labelPad
    if (isAllianceBadge) {
        // [V69d] Метка альянса имеет приоритет: перебираем свободные позиции
        // вокруг clamped-якоря (в safeRect ниже safeTop + 30.dp), а при полной
        // занятости гарантированно рисуем в фолбэк-якоре, чтобы `◆ AEGS` не терялась.
        val rowStep = th + 3.dp.toPx()
        val colStep = maxOf(tw * 0.85f, 28.dp.toPx())
        var found = false
        var row = 0
        while (row < 7 && !found) {
            val rowDelta = when (row) {
                0 -> 0f
                1 -> if (pinnedNearTop) rowStep else -rowStep
                2 -> if (pinnedNearTop) rowStep * 2f else rowStep
                3 -> if (pinnedNearTop) rowStep * 3f else -rowStep * 2f
                4 -> if (pinnedNearTop) rowStep * 4f else rowStep * 2f
                5 -> if (pinnedNearTop) rowStep * 5f else -rowStep * 3f
                else -> if (pinnedNearTop) rowStep * 6f else rowStep * 3f
            }
            val candT = (baseTop + rowDelta).coerceIn(effectiveMinTop, maxTop)
            val candB = candT + th
            var col = 0
            while (col < 5 && !found) {
                val colDelta = when (col) {
                    0 -> 0f
                    1 -> colStep
                    2 -> -colStep
                    3 -> colStep * 2f
                    else -> -colStep * 2f
                }
                val candLeft = (left + colDelta).coerceIn(safeLeft + screenPad, maxLeft)
                val l = candLeft - labelPad
                val r = candLeft + tw + labelPad
                // [V70a-2] Для тегов альянсов сначала ищем позицию вне коллайдера и вне гало ближайших звёзд;
                // если все кандидаты заняты — сработает гарантированный фолбэк ниже.
                val hitsHalo = if (starHaloPx != null && starScreenX != null && starScreenY != null) {
                    labelRectHitsStarHalo(l, candT, r, candB, starScreenX, starScreenY, starHaloPx, zoom)
                } else {
                    false
                }
                if (!hitsHalo && !labelCollider.overlaps(l, candT, r, candB)) {
                    placedLeft = candLeft
                    placedTop = candT
                    labelCollider.add(l, candT, r, candB)
                    found = true
                }
                col++
            }
            row++
        }
        if (!found) {
            placedLeft = left
            placedTop = baseTop
            labelCollider.add(candL, baseTop, candR, baseTop + th)
        }
    } else {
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
    }
    drawText(
        textLayoutResult = layout,
        color = label.color,
        topLeft = Offset(placedLeft, placedTop),
    )
}
