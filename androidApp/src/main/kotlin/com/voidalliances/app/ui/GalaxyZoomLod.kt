package com.voidalliances.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceRules
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.server.GalaxyGenerator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ==========================================================================
// [V66b-1] 3-уровневый Zoom-LOD карты Галактики, спектральные профили
// `StarClass`, тактические маркеры чокпоинтов (Варп-реле / Цитадель),
// палитра 3 смешанных ИИ-альянсов, беспримесный коллайдер подписей
// (0 аллокаций в `DrawScope`) и безопасный кламп указателя `св.г`.
// ==========================================================================

/**
 * 3 уровня детализации карты Галактики:
 * - [MACRO] — дальний обзор: органические мембраны и подписи альянсов/секторов,
 *   лёгкие точки-звёзды по `StarClass`, тонкие гиперлинии без блума, чёткие
 *   маркеры чокпоинтов и `SOL`.
 * - [SECTOR] — средний зум: строгий viewport culling, бюджет подписей с отсечением
 *   коллизий bounding-box, видимые автомаршруты `A ↔ B`, флоты и компактные иконки.
 * - [TACTICAL] — близкий зум: полные подписи (имя + сетка `A1..P24` + `StarClass` /
 *   число планет / чокпоинт), полная детализация маршрутов `A ↔ B` и телеметрии.
 */
internal enum class GalaxyZoomLod {
    MACRO,
    SECTOR,
    TACTICAL,
}

/**
 * Предвычисленный профиль LOD для кадра `Canvas`.
 * Все экземпляры — константы в [GalaxyZoomLodResolver], поэтому в `draw`-цикле
 * **0 аллокаций**.
 */
internal class GalaxyLodProfile(
    val lod: GalaxyZoomLod,
    val lightweightHyperlanes: Boolean,
    val lightweightStars: Boolean,
    val drawSystemMembranes: Boolean,
    val drawFullNebula: Boolean,
    val backgroundStarStep: Int,
    val drawRadialTelemetry: Boolean,
    val showOnlyKeyLabels: Boolean,
    val showSubLabels: Boolean,
    val maxSystemLabels: Int,
    val maxLabelAttempts: Int,
)

internal object GalaxyZoomLodResolver {
    // Пороги для стандартной 24-системной Галактики.
    const val STANDARD_SECTOR_ZOOM = 0.95f
    const val STANDARD_TACTICAL_ZOOM = 1.60f

    // Пороги для плотной карты / `ДЕМО 300 СИСТЕМ` (initial zoom = 1.0f -> MACRO).
    const val DENSE_SYSTEM_THRESHOLD = 48
    const val DENSE_SECTOR_ZOOM = 1.45f
    const val DENSE_TACTICAL_ZOOM = 3.00f

    private val STANDARD_MACRO = GalaxyLodProfile(
        lod = GalaxyZoomLod.MACRO,
        lightweightHyperlanes = true,
        lightweightStars = true,
        drawSystemMembranes = true,
        drawFullNebula = true,
        backgroundStarStep = 1,
        drawRadialTelemetry = false,
        showOnlyKeyLabels = true,
        showSubLabels = false,
        maxSystemLabels = 8,
        maxLabelAttempts = 2,
    )

    private val STANDARD_SECTOR = GalaxyLodProfile(
        lod = GalaxyZoomLod.SECTOR,
        lightweightHyperlanes = false,
        lightweightStars = false,
        drawSystemMembranes = true,
        drawFullNebula = true,
        backgroundStarStep = 1,
        drawRadialTelemetry = true,
        showOnlyKeyLabels = false,
        showSubLabels = true,
        maxSystemLabels = 24,
        maxLabelAttempts = 2,
    )

    private val STANDARD_TACTICAL = GalaxyLodProfile(
        lod = GalaxyZoomLod.TACTICAL,
        lightweightHyperlanes = false,
        lightweightStars = false,
        drawSystemMembranes = true,
        drawFullNebula = true,
        backgroundStarStep = 1,
        drawRadialTelemetry = true,
        showOnlyKeyLabels = false,
        showSubLabels = true,
        maxSystemLabels = 32,
        maxLabelAttempts = 3,
    )

    private val DENSE_MACRO = GalaxyLodProfile(
        lod = GalaxyZoomLod.MACRO,
        lightweightHyperlanes = true,
        lightweightStars = true,
        drawSystemMembranes = false,
        drawFullNebula = false,
        backgroundStarStep = 2,
        drawRadialTelemetry = false,
        showOnlyKeyLabels = true,
        showSubLabels = false,
        maxSystemLabels = 4,
        maxLabelAttempts = 1,
    )

    private val DENSE_SECTOR = GalaxyLodProfile(
        lod = GalaxyZoomLod.SECTOR,
        lightweightHyperlanes = false,
        lightweightStars = false,
        drawSystemMembranes = true,
        drawFullNebula = false,
        backgroundStarStep = 2,
        drawRadialTelemetry = true,
        showOnlyKeyLabels = false,
        showSubLabels = true,
        maxSystemLabels = 18,
        maxLabelAttempts = 1,
    )

    private val DENSE_TACTICAL = GalaxyLodProfile(
        lod = GalaxyZoomLod.TACTICAL,
        lightweightHyperlanes = false,
        lightweightStars = false,
        drawSystemMembranes = true,
        drawFullNebula = true,
        backgroundStarStep = 1,
        drawRadialTelemetry = true,
        showOnlyKeyLabels = false,
        showSubLabels = true,
        maxSystemLabels = 28,
        maxLabelAttempts = 2,
    )

    /** Возвращает предвычисленный [GalaxyLodProfile] без аллокаций. */
    fun resolve(zoom: Float, systemCount: Int, demoMode: Boolean): GalaxyLodProfile {
        val dense = demoMode || systemCount > DENSE_SYSTEM_THRESHOLD
        return if (dense) {
            when {
                zoom >= DENSE_TACTICAL_ZOOM -> DENSE_TACTICAL
                zoom >= DENSE_SECTOR_ZOOM -> DENSE_SECTOR
                else -> DENSE_MACRO
            }
        } else {
            when {
                zoom >= STANDARD_TACTICAL_ZOOM -> STANDARD_TACTICAL
                zoom >= STANDARD_SECTOR_ZOOM -> STANDARD_SECTOR
                else -> STANDARD_MACRO
            }
        }
    }
}

/**
 * Примитивный коллайдер прямоугольников подписей на плоских `FloatArray`.
 * Заменяет `ArrayList<Rect>` и полностью исключает аллокации `Rect` в `Canvas`.
 */
internal class GalaxyLabelCollider(capacity: Int = 96) {
    private val cap = capacity.coerceAtLeast(16)
    private val lefts = FloatArray(cap)
    private val tops = FloatArray(cap)
    private val rights = FloatArray(cap)
    private val bottoms = FloatArray(cap)
    var count: Int = 0
        private set

    fun clear() {
        count = 0
    }

    fun overlaps(l: Float, t: Float, r: Float, b: Float): Boolean {
        for (i in 0 until count) {
            if (l < rights[i] && r > lefts[i] && t < bottoms[i] && b > tops[i]) {
                return true
            }
        }
        return false
    }

    fun add(l: Float, t: Float, r: Float, b: Float) {
        if (count >= cap) return
        lefts[count] = l
        tops[count] = t
        rights[count] = r
        bottoms[count] = b
        count++
    }
}

/**
 * Визуальный профиль спектрального класса [StarClass] на карте Галактики.
 * Чётко различает `G / A / K / M / F / PULSAR / BINARY` прямо на карте.
 */
internal data class GalaxyStarVisual(
    val starClass: StarClass,
    val shortBadge: String,
    val coreColor: Color,
    val haloColor: Color,
    val secondaryColor: Color,
    val coreRadiusDp: Float,
    val haloRadiusDp: Float,
    val isWarm: Boolean,
)

internal object GalaxyStarVisuals {
    private val G = GalaxyStarVisual(
        starClass = StarClass.G,
        shortBadge = "G",
        coreColor = Color(0xFFFFF3B8),
        haloColor = Color(0xFFFBBF24),
        secondaryColor = Color(0xFFFFDE8A),
        coreRadiusDp = 4.2f,
        haloRadiusDp = 12.5f,
        isWarm = true,
    )
    private val A = GalaxyStarVisual(
        starClass = StarClass.A,
        shortBadge = "A",
        coreColor = Color(0xFFF0F9FF),
        haloColor = Color(0xFF60A5FA),
        secondaryColor = Color(0xFF93C5FD),
        coreRadiusDp = 4.5f,
        haloRadiusDp = 13.5f,
        isWarm = false,
    )
    private val K = GalaxyStarVisual(
        starClass = StarClass.K,
        shortBadge = "K",
        coreColor = Color(0xFFFFD29D),
        haloColor = Color(0xFFF97316),
        secondaryColor = Color(0xFFFB923C),
        coreRadiusDp = 3.8f,
        haloRadiusDp = 11.5f,
        isWarm = true,
    )
    private val M = GalaxyStarVisual(
        starClass = StarClass.M,
        shortBadge = "M",
        coreColor = Color(0xFFFF9B85),
        haloColor = Color(0xFFEF4444),
        secondaryColor = Color(0xFFF87171),
        coreRadiusDp = 3.4f,
        haloRadiusDp = 10.5f,
        isWarm = true,
    )
    private val F = GalaxyStarVisual(
        starClass = StarClass.F,
        shortBadge = "F",
        coreColor = Color(0xFFFFFFF2),
        haloColor = Color(0xFFFEF08A),
        secondaryColor = Color(0xFFFDE68A),
        coreRadiusDp = 4.3f,
        haloRadiusDp = 13.0f,
        isWarm = true,
    )
    private val PULSAR = GalaxyStarVisual(
        starClass = StarClass.PULSAR,
        shortBadge = "ПУЛЬСАР",
        coreColor = Color(0xFFE0FEFF),
        haloColor = Color(0xFF22D3EE),
        secondaryColor = Color(0xFF67E8F9),
        coreRadiusDp = 3.6f,
        haloRadiusDp = 16.0f,
        isWarm = false,
    )
    private val BINARY = GalaxyStarVisual(
        starClass = StarClass.BINARY,
        shortBadge = "ДВОЙНАЯ",
        coreColor = Color(0xFFF5F3FF),
        haloColor = Color(0xFFC4B5FD),
        secondaryColor = Color(0xFFFDE68A),
        coreRadiusDp = 3.9f,
        haloRadiusDp = 14.5f,
        isWarm = false,
    )

    fun forClass(starClass: StarClass): GalaxyStarVisual = when (starClass) {
        StarClass.G -> G
        StarClass.A -> A
        StarClass.K -> K
        StarClass.M -> M
        StarClass.F -> F
        StarClass.PULSAR -> PULSAR
        StarClass.BINARY -> BINARY
    }
}

/**
 * Палитра 3 смешанных ИИ-альянсов (`Vespera Compact`, `Aegis Accord`, `Xylar Vanguard`)
 * с явным визуальным отличием от империи игрока (циан), союзников (бирюза) и пиратов (красный).
 */
internal object GalaxyAlliancePalette {
    val VESPERA_COMPACT = Color(0xFFA78BFA) // мягкий фиолетовый
    val AEGIS_ACCORD = Color(0xFFFBBF24)    // тёплый янтарь
    val XYLAR_VANGUARD = Color(0xFFE879F9)  // орхидея / маджента
    val FALLBACK_RIVAL = Color(0xFF818CF8)

    /** Индекс слота кэша мембран: 0 = Vespera, 1 = Aegis, 2 = Xylar, 3 = прочий соперник. */
    fun paletteSlot(alliance: Alliance): Int {
        val id = alliance.id.lowercase()
        val tag = alliance.tag.uppercase()
        return when {
            id.contains("vespera") || tag == "VESP" -> 0
            id.contains("aegis") || tag == "AEGS" -> 1
            id.contains("xylar") || tag == "XYLR" -> 2
            else -> ((alliance.id.hashCode() and 0x7fffffff) % 3)
        }
    }

    fun colorForSlot(slot: Int): Color = when (slot) {
        0 -> VESPERA_COMPACT
        1 -> AEGIS_ACCORD
        2 -> XYLAR_VANGUARD
        else -> FALLBACK_RIVAL
    }

    fun colorForAlliance(alliance: Alliance, isPlayerAlliance: Boolean, accent: Color): Color =
        if (isPlayerAlliance) accent else colorForSlot(paletteSlot(alliance))
}

/** Является ли система частью пиратского фронтира или занята пиратами (строго вне альянсов). */
internal fun isPirateControlledSystem(system: StarSystem, systemPlanets: List<Planet>): Boolean {
    if (system.checkpoint == HyperCheckpoint.PIRATE_CITADEL) return true
    if (systemPlanets.any { AllianceRules.isPirateId(it.ownerId) }) return true
    return GalaxyGenerator.isPirateFrontier(system.id) &&
        systemPlanets.none { isRealFactionPlanet(it) }
}

/**
 * Быстрая отрисовка лёгкого узла звезды в режиме [GalaxyZoomLod.MACRO] (0 аллокаций):
 * 1 мягкий ореол + спектральное ядро + минимальный акцент для `PULSAR` / `BINARY` / `SOL`.
 */
internal fun DrawScope.drawMacroStarNode(
    center: Offset,
    visual: GalaxyStarVisual,
    ownerColor: Color,
    hasOwnColony: Boolean,
    isHome: Boolean,
    selected: Boolean,
    cache: GalaxyAtmosphereCache,
    nowMs: Long,
    nodeScale: Float,
) {
    val s = nodeScale.coerceIn(0.6f, 1.8f)
    val coreR = (visual.coreRadiusDp * 0.72f).dp.toPx() * s
    val haloR = (visual.haloRadiusDp * 0.78f).dp.toPx() * s

    drawCircle(
        color = visual.haloColor.copy(alpha = 0.24f),
        radius = haloR,
        center = center,
    )

    when (visual.starClass) {
        StarClass.BINARY -> {
            val dx = coreR * 0.72f
            drawCircle(visual.coreColor, radius = coreR * 0.78f, center = Offset(center.x - dx, center.y - dx * 0.3f))
            drawCircle(visual.secondaryColor, radius = coreR * 0.62f, center = Offset(center.x + dx, center.y + dx * 0.3f))
        }
        StarClass.PULSAR -> {
            val pulse = 0.75f + 0.25f * sin(((nowMs % 1600L).toFloat() / 1600f) * (2f * PI.toFloat()))
            val jet = haloR * 1.15f * pulse
            drawLine(
                color = visual.haloColor.copy(alpha = 0.72f),
                start = Offset(center.x - jet * 0.85f, center.y - jet * 0.45f),
                end = Offset(center.x + jet * 0.85f, center.y + jet * 0.45f),
                strokeWidth = 1.2.dp.toPx(),
            )
            drawCircle(visual.coreColor, radius = coreR * 0.95f, center = center)
        }
        else -> {
            drawCircle(visual.coreColor, radius = coreR, center = center)
            drawCircle(Color.White.copy(alpha = 0.90f), radius = coreR * 0.46f, center = center)
        }
    }

    if (isHome) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.85f),
            radius = coreR + 5.5.dp.toPx(),
            center = center,
            style = cache.starHomeRingStroke,
        )
    } else if (hasOwnColony) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.65f),
            radius = coreR + 3.5.dp.toPx(),
            center = center,
            style = cache.starColonyRingStroke,
        )
    }
    if (selected) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.92f),
            radius = coreR + 8.dp.toPx(),
            center = center,
            style = cache.starSelectedRingStroke,
        )
    }
}

/**
 * Тактический маркер стратегического чокпоинта на узле гиперсети (`0` аллокаций):
 * - [HyperCheckpoint.WARP_RELAY] — Древнее варп-реле (`Kepler Reach`, `Vega Drift`):
 *   двойной циановый ромб-шлюз с 4 направляющими рисками.
 * - [HyperCheckpoint.PIRATE_CITADEL] — Пиратская цитадель (`Deneb Expanse`):
 *   предупреждающий красно-янтарный восьмиугольный бастион с перекрестием.
 */
internal fun DrawScope.drawGalaxyCheckpointMarker(
    center: Offset,
    checkpoint: HyperCheckpoint,
    lod: GalaxyZoomLod,
    cache: GalaxyAtmosphereCache,
    reusablePath: Path,
    nowMs: Long,
) {
    if (checkpoint == HyperCheckpoint.NONE) return
    val scale = when (lod) {
        GalaxyZoomLod.MACRO -> 0.88f
        GalaxyZoomLod.SECTOR -> 1.05f
        GalaxyZoomLod.TACTICAL -> 1.18f
    }
    val cx = center.x
    val cy = center.y

    when (checkpoint) {
        HyperCheckpoint.WARP_RELAY -> {
            val r = 11.5.dp.toPx() * scale
            val innerR = 7.8.dp.toPx() * scale
            val relayColor = VisorColors.AccentHighlight
            val pulse = 0.72f + 0.28f * sin(((nowMs % 2400L).toFloat() / 2400f) * (2f * PI.toFloat()))

            // Внешний тактический ромб варп-реле.
            reusablePath.reset()
            reusablePath.moveTo(cx, cy - r)
            reusablePath.lineTo(cx + r, cy)
            reusablePath.lineTo(cx, cy + r)
            reusablePath.lineTo(cx - r, cy)
            reusablePath.close()
            drawPath(
                path = reusablePath,
                color = relayColor.copy(alpha = 0.14f * pulse),
            )
            drawPath(
                path = reusablePath,
                color = relayColor.copy(alpha = 0.86f),
                style = cache.checkpointRelayStroke,
            )

            // Внутренние скобки шлюза.
            val tick = 3.2.dp.toPx() * scale
            drawLine(relayColor.copy(alpha = 0.90f), Offset(cx - r - tick, cy), Offset(cx - innerR, cy), 1.2.dp.toPx())
            drawLine(relayColor.copy(alpha = 0.90f), Offset(cx + innerR, cy), Offset(cx + r + tick, cy), 1.2.dp.toPx())
            drawLine(relayColor.copy(alpha = 0.90f), Offset(cx, cy - r - tick), Offset(cx, cy - innerR), 1.2.dp.toPx())
            drawLine(relayColor.copy(alpha = 0.90f), Offset(cx, cy + innerR), Offset(cx, cy + r + tick), 1.2.dp.toPx())
        }

        HyperCheckpoint.PIRATE_CITADEL -> {
            val r = 12.dp.toPx() * scale
            val cut = r * 0.42f
            val threatColor = VisorColors.PirateRaid
            val pulse = ((nowMs % 2000L).toFloat() / 2000f)

            // Пульсирующая волна угрозы.
            drawCircle(
                color = threatColor.copy(alpha = (0.45f * (1f - pulse)).coerceIn(0f, 1f)),
                radius = r + 7.dp.toPx() * pulse,
                center = center,
                style = cache.citadelPulseStroke,
            )

            // Восьмиугольный контур бастиона цитадели.
            reusablePath.reset()
            reusablePath.moveTo(cx - cut, cy - r)
            reusablePath.lineTo(cx + cut, cy - r)
            reusablePath.lineTo(cx + r, cy - cut)
            reusablePath.lineTo(cx + r, cy + cut)
            reusablePath.lineTo(cx + cut, cy + r)
            reusablePath.lineTo(cx - cut, cy + r)
            reusablePath.lineTo(cx - r, cy + cut)
            reusablePath.lineTo(cx - r, cy - cut)
            reusablePath.close()
            drawPath(path = reusablePath, color = threatColor.copy(alpha = 0.16f))
            drawPath(path = reusablePath, color = threatColor.copy(alpha = 0.92f), style = cache.checkpointCitadelStroke)

            // Диагональные зубцы пиратского бастиона.
            val diag = r * 0.78f
            val outer = r * 1.16f
            val stroke = 1.3.dp.toPx()
            drawLine(VisorColors.Warning.copy(alpha = 0.88f), Offset(cx - diag, cy - diag), Offset(cx - outer, cy - outer), stroke)
            drawLine(VisorColors.Warning.copy(alpha = 0.88f), Offset(cx + diag, cy - diag), Offset(cx + outer, cy - outer), stroke)
            drawLine(VisorColors.Warning.copy(alpha = 0.88f), Offset(cx + diag, cy + diag), Offset(cx + outer, cy + outer), stroke)
            drawLine(VisorColors.Warning.copy(alpha = 0.88f), Offset(cx - diag, cy + diag), Offset(cx - outer, cy + outer), stroke)
        }

        HyperCheckpoint.NONE -> Unit
    }
}

/**
 * Компактный маркер пиратского фронтира (без альянсовой мембраны) —
 * пунктирное предупреждающее кольцо, отличающее пиратские системы от альянсов.
 */
internal fun DrawScope.drawPirateFrontierMarker(
    center: Offset,
    lod: GalaxyZoomLod,
    cache: GalaxyAtmosphereCache,
) {
    val r = when (lod) {
        GalaxyZoomLod.MACRO -> 8.5.dp.toPx()
        GalaxyZoomLod.SECTOR -> 12.dp.toPx()
        GalaxyZoomLod.TACTICAL -> 14.dp.toPx()
    }
    drawCircle(
        color = VisorColors.PirateRaid.copy(alpha = 0.56f),
        radius = r,
        center = center,
        style = cache.pirateFrontierDashStroke,
    )
}

/**
 * [V66b-1] Расширенный безопасный расчёт позиции краевого указателя (`... св.г`)
 * с учётом:
 * - верхнего `TopTelemetryBar` + верхних правых кнопок;
 * - левой панели режимов карты, легенды и открытой карточки `ПРОЛОГ`;
 * - нижнего дока `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ` и его крыльев (`ДОМ`, `ФЛОТ`).
 */
internal fun resolveGalaxyCompassCenterSafePx(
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
    topRightObstacle: Rect? = null,
    bottomCenterObstacle: Rect? = null,
): Offset {
    var pos = resolveGalaxyCompassCenterPx(
        centerX = centerX,
        centerY = centerY,
        dx = dx,
        dy = dy,
        minX = minX,
        maxX = maxX,
        minY = minY,
        maxY = maxY,
        halfPillWPx = halfPillWPx,
        halfPillHPx = halfPillHPx,
        clearancePx = clearancePx,
        rampPx = rampPx,
        topLeftObstacle = topLeftObstacle,
    )

    val safeMinY = minY.coerceAtMost(maxY)
    val safeMaxY = maxY.coerceAtLeast(safeMinY)
    var rx = pos.x
    var ry = pos.y

    // Отвод от правого верхнего блока кнопок HUD.
    if (topRightObstacle != null && topRightObstacle.width > 0f && topRightObstacle.height > 0f) {
        val cutLeft = topRightObstacle.left - clearancePx - halfPillWPx
        val cutBottom = (topRightObstacle.bottom + clearancePx + halfPillHPx).coerceIn(safeMinY, safeMaxY)
        if (rx >= cutLeft) {
            ry = maxOf(ry, cutBottom)
        }
    }

    // Отвод от нижнего дока `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ` и его крыльев.
    if (bottomCenterObstacle != null && bottomCenterObstacle.width > 0f && bottomCenterObstacle.height > 0f) {
        val leftBound = bottomCenterObstacle.left - clearancePx - halfPillWPx
        val rightBound = bottomCenterObstacle.right + clearancePx + halfPillWPx
        val cutTop = (bottomCenterObstacle.top - clearancePx - halfPillHPx).coerceIn(safeMinY, safeMaxY)
        if (rx in leftBound..rightBound && ry > cutTop) {
            ry = cutTop
        }
    }

    return Offset(rx.coerceIn(minX, maxX.coerceAtLeast(minX)), ry.coerceIn(safeMinY, safeMaxY))
}
