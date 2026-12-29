package com.voidalliances.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// ==========================================================================
// [V65a] Атмосфера карты Галактики уровня Visor HUD Concept:
// 1) Объёмный диагональный рукав туманности (глубокие холодные облака, светлые
//    внутренние волокна, тёмные пылевые рифты, фиолетовые/тёплые краевые акценты)
//    и детерминированное трёхслойное звёздное поле с мягкими ореолами;
// 2) Органические мембраны контроля (замкнутый C¹ кубический сплайн Catmull-Rom
//    по 10 контрольным точкам с детерминированной модуляцией радиуса от id);
// 3) Мягкое периферийное затухание тактической сетки A1..P24 без внешней рамки;
// 4) Выразительные узлы звёзд с наклонными эллиптическими орбитами и тонкие
//    гиперлинии со световым акцентом у концов;
// 5) 0 покадровых аллокаций Brush / Path / Stroke / TextStyle в DrawScope.
// ==========================================================================

internal enum class GalaxyNebulaRole {
    /** Широкая холодная сине-бирюзовая основа диагонального рукава. */
    SPINE,
    /** Более светлые внутренние волокна и газовые сгустки рукава. */
    FILAMENT,
    /** Тёмные пылевые прожилки поглощения, создающие объём и контраст для подписей. */
    DUST_RIFT,
    /** Деликатные холодно-фиолетовые и тёплые звёздные акценты по краям рукава. */
    EDGE_ACCENT,
    /** Далёкие туманные облака глубокого космоса вне главного рукава. */
    DEEP_VOID,
}

internal data class GalaxyAtmosphericCloud(
    val nx: Float,
    val ny: Float,
    val radius: Float,
    val brushIdx: Int,
    val role: GalaxyNebulaRole,
    val depth: Float,
    val aspect: Float,
    val angleDeg: Float,
    val alphaScale: Float = 1f,
)

internal data class GalaxyStarPinpoint(
    val nx: Float,
    val ny: Float,
    val radiusPx: Float,
    val alpha: Float,
    val depth: Float,
    val color: Color,
)

internal data class GalaxyDistantHaloStar(
    val nx: Float,
    val ny: Float,
    val coreRadiusPx: Float,
    val haloRadiusDp: Float,
    val alpha: Float,
    val depth: Float,
    val warm: Boolean,
)

/**
 * [V65a] Предвычисленная форма органической мембраны контроля (10 контрольных точек
 * замкнутого кубического Catmull-Rom сплайна в единичном пространстве `[-1.25..1.25]`).
 *
 * Хранит как готовый `unitPath` (для градиентной заливки через `withTransform` без `clipPath`
 * и без аллокаций), так и массивы контрольных точек Безье для точного масштабирования
 * контура в экранные пиксели с равномерной толщиной `Stroke`.
 */
internal class GalaxyMembraneShape(
    val count: Int,
    val px: FloatArray,
    val py: FloatArray,
    val c1x: FloatArray,
    val c1y: FloatArray,
    val c2x: FloatArray,
    val c2y: FloatArray,
    val unitPath: Path,
    val maxRadiusFactor: Float,
) {
    /** Заполняет переиспользуемый [outPath] в экранных координатах (`0` аллокаций). */
    fun buildScreenPath(center: Offset, baseRadius: Float, outPath: Path): Path {
        outPath.reset()
        if (count <= 0) return outPath
        val cx = center.x
        val cy = center.y
        outPath.moveTo(cx + px[0] * baseRadius, cy + py[0] * baseRadius)
        for (i in 0 until count) {
            val next = (i + 1) % count
            outPath.cubicTo(
                cx + c1x[i] * baseRadius,
                cy + c1y[i] * baseRadius,
                cx + c2x[i] * baseRadius,
                cy + c2y[i] * baseRadius,
                cx + px[next] * baseRadius,
                cy + py[next] * baseRadius,
            )
        }
        outPath.close()
        return outPath
    }
}

/**
 * Детерминированный 64-битный миксер хэша идентификатора системы/альянса (Stafford Mix13).
 * Даёт равномерное распределение фаз даже для коротких строк (`"sol"`, `"s1"`, `"al_1"`).
 */
internal fun mixGalaxyDeterministicSeed(id: String, salt: Long = 0x65A0_2026L): Long {
    var h = salt xor (id.length.toLong() * -0x61c8864680b583ebL)
    for (i in id.indices) {
        h = (h xor id[i].code.toLong()) * -0x40a7b892e31b1a47L
        h = h xor (h ushr 29)
    }
    h = (h xor (h ushr 30)) * -0x40a7b892e31b1a47L
    h = (h xor (h ushr 27)) * -0x6b2fb644ecceee15L
    return h xor (h ushr 31)
}

private fun seedUnitFloat(seed: Long, shift: Int): Float =
    (((seed ushr shift) and 0xFFFFL).toFloat() / 65535f)

/**
 * [V65a] Строит детерминированную органическую замкнутую мембрану по [controlPoints]
 * (`8..12`, по умолчанию `10`) точкам с мягкой многогармонической модуляцией радиуса
 * и лёгкой эллиптической асимметрией от [key]. Без острых углов и без «циркульного» круга.
 */
internal fun createOrganicMembraneShape(
    key: String,
    controlPoints: Int = 10,
): GalaxyMembraneShape {
    val n = controlPoints.coerceIn(8, 12)
    val h1 = mixGalaxyDeterministicSeed(key, 0x517C_C1B7_2722_0A95L)
    val h2 = mixGalaxyDeterministicSeed(key, -0x391F_5B2C_4418_71D3L)

    val twoPi = (2.0 * PI).toFloat()
    val ph2 = seedUnitFloat(h1, 0) * twoPi
    val ph3 = seedUnitFloat(h1, 16) * twoPi
    val ph4 = seedUnitFloat(h1, 32) * twoPi
    val rotRad = (seedUnitFloat(h1, 48) - 0.5f) * 1.25f // ~±36° наклон вытянутости

    // Амплитуды гармоник подобраны так, чтобы силуэт уверенно уходил от окружности
    // (~±16..22% модуляции), но сохранял положительную кривизну без петель и изломов.
    val amp2 = 0.085f + seedUnitFloat(h2, 0) * 0.045f   // 0.085..0.130 (эллиптическая волна)
    val amp3 = 0.060f + seedUnitFloat(h2, 16) * 0.040f  // 0.060..0.100 (трёхлопастная асимметрия)
    val amp4 = 0.025f + seedUnitFloat(h2, 32) * 0.022f  // 0.025..0.047 (мягкая локальная бухта)
    val stretchX = 1.05f + seedUnitFloat(h2, 48) * 0.09f // 1.05..1.14
    val stretchY = 1f / stretchX
    val cosRot = cos(rotRad)
    val sinRot = sin(rotRad)

    val px = FloatArray(n)
    val py = FloatArray(n)
    var maxR = 1f
    val step = twoPi / n.toFloat()

    for (i in 0 until n) {
        val theta = step * i
        val pointHash = mixGalaxyDeterministicSeed(key, 0x100L + i * 0x9E37L)
        val micro = (seedUnitFloat(pointHash, 11) - 0.5f) * 0.052f
        val r = (1f +
            amp2 * sin(theta * 2f + ph2) +
            amp3 * cos(theta * 3f - ph3) +
            amp4 * sin(theta * 4f + ph4) +
            micro).coerceIn(0.78f, 1.24f)
        val lx = cos(theta) * r * stretchX
        val ly = sin(theta) * r * stretchY
        val rx = lx * cosRot - ly * sinRot
        val ry = lx * sinRot + ly * cosRot
        px[i] = rx
        py[i] = ry
        val dist = hypot(rx, ry)
        if (dist > maxR) maxR = dist
    }

    val c1x = FloatArray(n)
    val c1y = FloatArray(n)
    val c2x = FloatArray(n)
    val c2y = FloatArray(n)
    val tension = 1f / 5.6f // Чуть мягче стандартного 1/6 для бархатного C¹-перехода
    val unitPath = Path()
    unitPath.moveTo(px[0], py[0])
    for (i in 0 until n) {
        val p0 = (i - 1 + n) % n
        val p1 = i
        val p2 = (i + 1) % n
        val p3 = (i + 2) % n
        c1x[i] = px[p1] + (px[p2] - px[p0]) * tension
        c1y[i] = py[p1] + (py[p2] - py[p0]) * tension
        c2x[i] = px[p2] - (px[p3] - px[p1]) * tension
        c2y[i] = py[p2] - (py[p3] - py[p1]) * tension
        unitPath.cubicTo(c1x[i], c1y[i], c2x[i], c2y[i], px[p2], py[p2])
    }
    unitPath.close()

    return GalaxyMembraneShape(
        count = n,
        px = px,
        py = py,
        c1x = c1x,
        c1y = c1y,
        c2x = c2x,
        c2y = c2y,
        unitPath = unitPath,
        maxRadiusFactor = maxR,
    )
}

/**
 * [V65a] Плавное затухание тактической сетки `A1..P24` к периферии галактического поля.
 * На краях (`u = 0` и `u = 1`) возвращает `0f`, в рабочей центральной зоне плавно выходит на `1f`.
 */
internal fun galaxyGridEdgeFeather(u: Float): Float {
    val clamped = u.coerceIn(0f, 1f)
    val edgeDist = minOf(clamped, 1f - clamped) // 0..0.5
    val t = (edgeDist / 0.28f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * [V65a] Быстрый тест видимости отрезка `(x1, y1) -> (x2, y2)` во вьюпорте `[0..w] × [0..h]`
 * с запасом [margin]: корректно сохраняет длинные линии на крупном зуме (когда оба конца
 * разлетелись по разные стороны экрана) и отсекает диагонали за углом экрана.
 */
internal fun isGalaxySegmentVisible(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    w: Float,
    h: Float,
    margin: Float,
): Boolean {
    val minX = -margin
    val maxX = w + margin
    val minY = -margin
    val maxY = h + margin
    if (maxOf(x1, x2) < minX || minOf(x1, x2) > maxX) return false
    if (maxOf(y1, y2) < minY || minOf(y1, y2) > maxY) return false
    // Отсечение диагонального отрезка, чей AABB задевает угол экрана, но сама прямая мимо:
    val dx = x2 - x1
    val dy = y2 - y1
    if (abs(dx) < 1f && abs(dy) < 1f) return true
    val c1 = dy * (minX - x1) - dx * (minY - y1)
    val c2 = dy * (maxX - x1) - dx * (minY - y1)
    val c3 = dy * (maxX - x1) - dx * (maxY - y1)
    val c4 = dy * (minX - x1) - dx * (maxY - y1)
    if (c1 > 0f && c2 > 0f && c3 > 0f && c4 > 0f) return false
    if (c1 < 0f && c2 < 0f && c3 < 0f && c4 < 0f) return false
    return true
}

/**
 * [V65a] Предвычисленный кэш всех `Brush`, `Stroke`, `TextStyle` и фоновых слоёв
 * карты Галактики. Гарантирует 0 покадровых аллокаций внутри `Canvas { ... }`.
 */
internal class GalaxyAtmosphereCache(
    val deepBackdropBrush: Brush,
    val spineBrushes: List<Brush>,
    val filamentBrushes: List<Brush>,
    val dustRiftBrush: Brush,
    val edgeAccentBrushes: List<Brush>,
    val deepVoidBrushes: List<Brush>,
    val clouds: List<GalaxyAtmosphericCloud>,
    val armMicroStars: List<GalaxyStarPinpoint>,
    val fieldStars: List<GalaxyStarPinpoint>,
    val distantHaloStars: List<GalaxyDistantHaloStar>,
    val haloStarCoolBrush: Brush,
    val haloStarWarmBrush: Brush,
    // Затухающая сетка A1..P24 (единичные градиентные кисти 0..1)
    val gridHorizMinorBrush: Brush,
    val gridHorizMajorBrush: Brush,
    val gridVertMinorBrush: Brush,
    val gridVertMajorBrush: Brush,
    // Органические мембраны фракций и альянсов
    val membraneOuterGlowOwn: Brush,
    val membraneOuterGlowAlly: Brush,
    val membraneOuterGlowRival: Brush,
    val membraneOuterGlowAi: List<Brush>,
    val membraneFillOwn: Brush,
    val membraneFillAlly: Brush,
    val membraneFillRival: Brush,
    val membraneFillAi: List<Brush>,
    val membraneOuterGlowStroke: Stroke,
    val membraneMidGlowStroke: Stroke,
    val membraneRimStroke: Stroke,
    val membraneCoreStroke: Stroke,
    // Гиперлинии (единичные горизонтальные кисти 0..1)
    val hyperlaneOuterGlowBrush: Brush,
    val hyperlaneCoreFilamentBrush: Brush,
    val hyperlaneTerminalOwnBrush: Brush,
    val hyperlaneTerminalAllyBrush: Brush,
    val hyperlaneTerminalRivalBrush: Brush,
    val hyperlaneTerminalNeutralBrush: Brush,
    // Звёздные узлы по спектральным классам `StarClass` (единичные радиальные кисти, 0 аллокаций)
    val starWarmWideBrush: Brush,
    val starWarmMidBrush: Brush,
    val starWarmInnerBrush: Brush,
    val starOrangeWideBrush: Brush,
    val starOrangeMidBrush: Brush,
    val starRedWideBrush: Brush,
    val starRedMidBrush: Brush,
    val starYellowWhiteWideBrush: Brush,
    val starYellowWhiteMidBrush: Brush,
    val starCoolWideBrush: Brush,
    val starCoolMidBrush: Brush,
    val starCoolInnerBrush: Brush,
    val starPulsarWideBrush: Brush,
    val starBinaryMidBrush: Brush,
    val starBlackHoleWideBrush: Brush,
    val starRayBrush: Brush,
    val starOrbitPrimaryStroke: Stroke,
    val starOrbitSecondaryStroke: Stroke,
    val starOrbitInnerStroke: Stroke,
    val starColonyRingStroke: Stroke,
    val starHomeRingStroke: Stroke,
    val starSelectedRingStroke: Stroke,
    val starBlackHoleRingStroke: Stroke,
    // Чокпоинты и пиратский фронтир
    val checkpointRelayStroke: Stroke,
    val checkpointCitadelStroke: Stroke,
    val pirateFrontierDashStroke: Stroke,
    // Штрихи маршрутов, телеметрии, событий и цитаделей
    val raidAlertStroke: Stroke,
    val raidAlertActiveStroke: Stroke,
    val anomalyRingStroke: Stroke,
    val telemetryBaseStroke: Stroke,
    val telemetryCarrierStroke: Stroke,
    val missionDashStroke: Stroke,
    val missionArrivedRingStroke: Stroke,
    val missionChevronOutlineFarStroke: Stroke,
    val missionChevronOutlineNearStroke: Stroke,
    val cargoGlowStroke: Stroke,
    val cargoDashStrokes: List<Stroke>,
    val cargoPausedDashStroke: Stroke,
    val citadelPulseStroke: Stroke,
    val citadelRingStroke: Stroke,
    val sectorLabelTable: Array<Array<String>>,
    // Предвычисленные стили текста (с тенью, для 100% попадания в кэш TextMeasurer)
    val sectorLabelStyle: TextStyle,
    val nameStyleFar: TextStyle,
    val nameStyleMid: TextStyle,
    val nameStyleNear: TextStyle,
    val subStyleFar: TextStyle,
    val subStyleMid: TextStyle,
    val subStyleNear: TextStyle,
    val missionTagStyle: TextStyle,
    val cargoTagStyle: TextStyle,
    val citadelStyleFar: TextStyle,
    val citadelStyleNear: TextStyle,
    val allianceBackdropStyle: TextStyle,
)

@Composable
internal fun rememberGalaxyAtmosphereCache(
    accent: Color,
    labelScale: Float,
): GalaxyAtmosphereCache {
    val density = LocalDensity.current
    val safeLabelScale = labelScale.coerceIn(0.5f, 2.5f)
    val staticPart = remember { buildStaticAtmosphereGeometry() }
    return remember(accent, density, safeLabelScale, staticPart) {
        buildGalaxyAtmosphereCache(accent, density, safeLabelScale, staticPart)
    }
}

private class StaticAtmosphereGeometry(
    val clouds: List<GalaxyAtmosphericCloud>,
    val armMicroStars: List<GalaxyStarPinpoint>,
    val fieldStars: List<GalaxyStarPinpoint>,
    val distantHaloStars: List<GalaxyDistantHaloStar>,
)

private fun buildStaticAtmosphereGeometry(): StaticAtmosphereGeometry {
    // Все генераторы строго детерминированы по фиксированным seed (без Math.random()).
    val clouds = buildList {
        val rng = java.util.Random(6500L)

        // 1) Основа диагонального рукава Млечного Пути (левый нижний -> правый верхний угол).
        val spineAnchors = arrayOf(
            0.07f to 0.89f,
            0.20f to 0.78f,
            0.34f to 0.66f,
            0.49f to 0.53f,
            0.64f to 0.41f,
            0.79f to 0.28f,
            0.93f to 0.15f,
        )
        spineAnchors.forEachIndexed { idx, (ax, ay) ->
            add(
                GalaxyAtmosphericCloud(
                    nx = ax + (rng.nextFloat() - 0.5f) * 0.04f,
                    ny = ay + (rng.nextFloat() - 0.5f) * 0.04f,
                    radius = 0.34f + (idx % 3) * 0.05f + rng.nextFloat() * 0.06f,
                    brushIdx = idx % 4,
                    role = GalaxyNebulaRole.SPINE,
                    depth = 0.07f + (idx % 3) * 0.03f,
                    aspect = 1.72f + (idx % 3) * 0.18f,
                    angleDeg = -28f + (idx % 3) * 3.5f,
                    alphaScale = if (idx in 2..4) 1.08f else 0.94f,
                ),
            )
        }

        // 2) Далёкие фоновые облака глубокого космоса в углах вне рукава (тонкая глубина).
        val deepVoidAnchors = arrayOf(
            0.14f to 0.22f,
            0.32f to 0.16f,
            0.72f to 0.82f,
            0.88f to 0.70f,
            0.52f to 0.88f,
        )
        deepVoidAnchors.forEachIndexed { idx, (vx, vy) ->
            add(
                GalaxyAtmosphericCloud(
                    nx = vx,
                    ny = vy,
                    radius = 0.26f + rng.nextFloat() * 0.10f,
                    brushIdx = idx % 3,
                    role = GalaxyNebulaRole.DEEP_VOID,
                    depth = 0.05f + (idx % 2) * 0.03f,
                    aspect = 1.35f + rng.nextFloat() * 0.25f,
                    angleDeg = -22f + idx * 14f,
                    alphaScale = 0.88f,
                ),
            )
        }

        // 3) Более светлые внутренние волокна и газовые сгустки вдоль рукава.
        val filamentCount = 14
        for (i in 0 until filamentCount) {
            val t = (i + 0.35f) / filamentCount.toFloat()
            val baseX = 0.06f + t * 0.88f
            val baseY = 0.90f - t * 0.78f
            // Две переплетённые нити рукава с небольшим поперечным смещением.
            val cross = (if (i % 2 == 0) 1f else -1f) * (0.025f + rng.nextFloat() * 0.055f)
            add(
                GalaxyAtmosphericCloud(
                    nx = baseX + cross * 0.62f + (rng.nextFloat() - 0.5f) * 0.03f,
                    ny = baseY + cross * 0.78f + (rng.nextFloat() - 0.5f) * 0.03f,
                    radius = 0.16f + rng.nextFloat() * 0.11f,
                    brushIdx = i % 4,
                    role = GalaxyNebulaRole.FILAMENT,
                    depth = 0.13f + (i % 4) * 0.045f,
                    aspect = 2.05f + rng.nextFloat() * 0.85f,
                    angleDeg = -33f + rng.nextFloat() * 16f,
                    alphaScale = 0.86f + rng.nextFloat() * 0.26f,
                ),
            )
        }

        // 4) Тёмные пылевые прожилки (рифты поглощения) внутри рукава — дают 3D-слоистость
        // и сохраняют высокий контраст центра карты без «грязной каши».
        val riftAnchors = arrayOf(
            0.22f to 0.74f,
            0.39f to 0.60f,
            0.55f to 0.48f,
            0.71f to 0.35f,
            0.85f to 0.22f,
        )
        riftAnchors.forEachIndexed { idx, (rx, ry) ->
            val side = if (idx % 2 == 0) 0.022f else -0.020f
            add(
                GalaxyAtmosphericCloud(
                    nx = rx + side,
                    ny = ry + side,
                    radius = 0.17f + (idx % 2) * 0.04f,
                    brushIdx = 0,
                    role = GalaxyNebulaRole.DUST_RIFT,
                    depth = 0.15f + (idx % 3) * 0.03f,
                    aspect = 2.75f + (idx % 2) * 0.45f,
                    angleDeg = -29f + (idx % 3) * 4f,
                    alphaScale = 1f,
                ),
            )
        }

        // 5) Деликатные холодно-фиолетовые и тёплые звёздные акценты по краям рукава.
        val edgeSpecs = arrayOf(
            // (nx, ny, brushIdx: 0/1 = violet/indigo, 2 = warm amber-gold)
            Triple(0.16f, 0.68f, 0),
            Triple(0.30f, 0.79f, 1),
            Triple(0.45f, 0.39f, 0),
            Triple(0.60f, 0.59f, 2),
            Triple(0.75f, 0.21f, 2),
            Triple(0.84f, 0.38f, 1),
            Triple(0.26f, 0.54f, 1),
            Triple(0.69f, 0.46f, 0),
        )
        edgeSpecs.forEachIndexed { idx, (ex, ey, bIdx) ->
            add(
                GalaxyAtmosphericCloud(
                    nx = ex + (rng.nextFloat() - 0.5f) * 0.025f,
                    ny = ey + (rng.nextFloat() - 0.5f) * 0.025f,
                    radius = 0.15f + rng.nextFloat() * 0.08f,
                    brushIdx = bIdx,
                    role = GalaxyNebulaRole.EDGE_ACCENT,
                    depth = 0.11f + (idx % 3) * 0.04f,
                    aspect = 1.55f + rng.nextFloat() * 0.45f,
                    angleDeg = -31f + (idx % 4) * 7f,
                    alphaScale = 0.92f,
                ),
            )
        }
    }

    // Слой E1: россыпь мелких звёздочек, сгущённая вдоль диагонального рукава Млечного Пути.
    val armRng = java.util.Random(6501L)
    val armStarColors = arrayOf(
        Color(0xFFE6F4FF),
        Color(0xFFBAE6FD),
        Color(0xFF93C5FD),
        Color(0xFFC7D2FE),
        Color(0xFFFDE68A),
    )
    val armMicroStars = List(220) { idx ->
        val t = armRng.nextFloat()
        // Треугольное распределение поперечного разброса даёт естественное сгущение к оси рукава.
        val spread = (armRng.nextFloat() - armRng.nextFloat()) * 0.21f
        val nx = ((0.03f + t * 0.94f + spread * 0.58f) % 1f + 1f) % 1f
        val ny = ((0.95f - t * 0.90f + spread * 0.82f) % 1f + 1f) % 1f
        val color = when {
            idx % 13 == 0 -> armStarColors[4]
            idx % 7 == 0 -> armStarColors[3]
            idx % 3 == 0 -> armStarColors[1]
            idx % 2 == 0 -> armStarColors[2]
            else -> armStarColors[0]
        }
        GalaxyStarPinpoint(
            nx = nx,
            ny = ny,
            radiusPx = 0.45f + armRng.nextFloat() * 0.72f,
            alpha = 0.16f + armRng.nextFloat() * 0.36f,
            depth = 0.10f + (idx % 3) * 0.05f,
            color = color,
        )
    }

    // Слой E2: глубокое трёхслойное параллакс-поле далёких звёзд по всему небу.
    val fieldRng = java.util.Random(6502L)
    val depths = floatArrayOf(0.16f, 0.35f, 0.58f)
    val fieldPalette = arrayOf(
        Color(0xFFEAF3FF),
        Color(0xFF9ED0FF),
        Color(0xFF7DD3FC),
        Color(0xFFD8B4FE),
        Color(0xFFFFE4B5),
    )
    val fieldStars = List(270) { idx ->
        val depth = depths[idx % depths.size]
        val brightRoll = fieldRng.nextFloat()
        val radius = if (brightRoll > 0.86f) {
            1.15f + fieldRng.nextFloat() * 0.65f
        } else {
            0.50f + fieldRng.nextFloat() * 0.82f
        }
        val color = when (idx % 12) {
            0, 4 -> fieldPalette[1]
            2, 9 -> fieldPalette[2]
            7 -> fieldPalette[3]
            11 -> fieldPalette[4]
            else -> fieldPalette[0]
        }
        GalaxyStarPinpoint(
            nx = fieldRng.nextFloat(),
            ny = fieldRng.nextFloat(),
            radiusPx = radius,
            alpha = (0.14f + brightRoll * 0.52f).coerceAtMost(0.76f),
            depth = depth,
            color = color,
        )
    }

    // Слой E3: редкие выразительные далёкие звёздочки (тёплые золотистые и ледяные голубые) с мягким ореолом.
    val haloRng = java.util.Random(6503L)
    val distantHaloStars = List(26) { idx ->
        val alongArm = idx < 17
        val nx: Float
        val ny: Float
        if (alongArm) {
            val t = (idx + 0.5f) / 17f + (haloRng.nextFloat() - 0.5f) * 0.05f
            val spread = (haloRng.nextFloat() - 0.5f) * 0.30f
            nx = (0.06f + t * 0.88f + spread * 0.55f).coerceIn(0.03f, 0.97f)
            ny = (0.92f - t * 0.84f + spread * 0.80f).coerceIn(0.04f, 0.96f)
        } else {
            nx = 0.05f + haloRng.nextFloat() * 0.90f
            ny = 0.06f + haloRng.nextFloat() * 0.88f
        }
        GalaxyDistantHaloStar(
            nx = nx,
            ny = ny,
            coreRadiusPx = 1.15f + haloRng.nextFloat() * 0.75f,
            haloRadiusDp = 4.6f + haloRng.nextFloat() * 4.2f,
            alpha = 0.44f + haloRng.nextFloat() * 0.34f,
            depth = 0.22f + (idx % 3) * 0.12f,
            warm = idx % 3 == 1,
        )
    }

    return StaticAtmosphereGeometry(
        clouds = clouds,
        armMicroStars = armMicroStars,
        fieldStars = fieldStars,
        distantHaloStars = distantHaloStars,
    )
}

private fun unitRadialBrush(vararg stops: Pair<Float, Color>): Brush =
    Brush.radialGradient(
        colorStops = stops,
        center = Offset.Zero,
        radius = 1f,
    )

private fun buildGalaxyAtmosphereCache(
    accent: Color,
    density: Density,
    labelScale: Float,
    staticPart: StaticAtmosphereGeometry,
): GalaxyAtmosphereCache = with(density) {
    val deepBackdropBrush = unitRadialBrush(
        0.00f to Color(0xFF081629),
        0.48f to Color(0xFF050D1A),
        0.82f to Color(0xFF030711),
        1.00f to Color(0xFF02050C),
    )

    // Глубокие холодные сине-бирюзовые облака пыли диагонального рукава.
    val spineBrushes = listOf(
        unitRadialBrush(
            0.00f to Color(0xFF104A7A).copy(alpha = 0.30f),
            0.34f to Color(0xFF0D3A64).copy(alpha = 0.19f),
            0.68f to Color(0xFF092545).copy(alpha = 0.065f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF0D5A78).copy(alpha = 0.28f),
            0.36f to Color(0xFF0A435E).copy(alpha = 0.17f),
            0.70f to Color(0xFF07283D).copy(alpha = 0.055f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF193E75).copy(alpha = 0.26f),
            0.38f to Color(0xFF132E5C).copy(alpha = 0.15f),
            0.72f to Color(0xFF0B1C3D).copy(alpha = 0.050f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF0E536E).copy(alpha = 0.29f),
            0.35f to Color(0xFF0C3E58).copy(alpha = 0.175f),
            0.70f to Color(0xFF082438).copy(alpha = 0.055f),
            1.00f to Color.Transparent,
        ),
    )

    // Светлые внутренние волокна и сгустки рукава.
    val filamentBrushes = listOf(
        unitRadialBrush(
            0.00f to Color(0xFF22A8CC).copy(alpha = 0.21f),
            0.32f to Color(0xFF16789A).copy(alpha = 0.115f),
            0.68f to Color(0xFF0E4D6B).copy(alpha = 0.032f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF38BDF8).copy(alpha = 0.175f),
            0.30f to Color(0xFF1D82B5).copy(alpha = 0.095f),
            0.66f to Color(0xFF104A73).copy(alpha = 0.026f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF22D3EE).copy(alpha = 0.155f),
            0.30f to Color(0xFF157F9C).copy(alpha = 0.085f),
            0.65f to Color(0xFF0C4861).copy(alpha = 0.024f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF4F9CF9).copy(alpha = 0.165f),
            0.34f to Color(0xFF2563A6).copy(alpha = 0.088f),
            0.68f to Color(0xFF133663).copy(alpha = 0.024f),
            1.00f to Color.Transparent,
        ),
    )

    // Тёмный пылевой рифт поглощения.
    val dustRiftBrush = unitRadialBrush(
        0.00f to Color(0xFF02060E).copy(alpha = 0.36f),
        0.42f to Color(0xFF030812).copy(alpha = 0.19f),
        0.78f to Color(0xFF030812).copy(alpha = 0.05f),
        1.00f to Color.Transparent,
    )

    // Краевые оттенки: холодно-фиолетовый, индиго и деликатный тёплый янтарно-звёздный.
    val edgeAccentBrushes = listOf(
        unitRadialBrush(
            0.00f to Color(0xFF7C6EF6).copy(alpha = 0.135f),
            0.40f to Color(0xFF4C3F9E).copy(alpha = 0.062f),
            0.76f to Color(0xFF261F59).copy(alpha = 0.016f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF6366F1).copy(alpha = 0.125f),
            0.42f to Color(0xFF373B8C).copy(alpha = 0.055f),
            0.78f to Color.Transparent,
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFFF59E0B).copy(alpha = 0.088f),
            0.38f to Color(0xFFB45309).copy(alpha = 0.038f),
            0.75f to Color.Transparent,
            1.00f to Color.Transparent,
        ),
    )

    val deepVoidBrushes = listOf(
        unitRadialBrush(
            0.00f to Color(0xFF0B2B4C).copy(alpha = 0.18f),
            0.48f to Color(0xFF071B33).copy(alpha = 0.08f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF141E46).copy(alpha = 0.16f),
            0.48f to Color(0xFF0B122B).copy(alpha = 0.07f),
            1.00f to Color.Transparent,
        ),
        unitRadialBrush(
            0.00f to Color(0xFF093145).copy(alpha = 0.17f),
            0.48f to Color(0xFF061D2B).copy(alpha = 0.075f),
            1.00f to Color.Transparent,
        ),
    )

    val haloStarCoolBrush = unitRadialBrush(
        0.00f to Color(0xFFE0F7FF).copy(alpha = 0.85f),
        0.22f to Color(0xFF5EEAD4).copy(alpha = 0.34f),
        0.52f to Color(0xFF38BDF8).copy(alpha = 0.12f),
        1.00f to Color.Transparent,
    )
    val haloStarWarmBrush = unitRadialBrush(
        0.00f to Color(0xFFFFF7ED).copy(alpha = 0.88f),
        0.22f to Color(0xFFFDE68A).copy(alpha = 0.36f),
        0.52f to Color(0xFFF59E0B).copy(alpha = 0.12f),
        1.00f to Color.Transparent,
    )

    // --- Тактическая сетка A1..P24: мягкое затухание линий к обоим концам ---
    val gridHorizMinorBrush = Brush.horizontalGradient(
        0.00f to Color.Transparent,
        0.16f to VisorColors.Hairline.copy(alpha = 0.52f),
        0.34f to VisorColors.Hairline,
        0.66f to VisorColors.Hairline,
        0.84f to VisorColors.Hairline.copy(alpha = 0.52f),
        1.00f to Color.Transparent,
        startX = 0f,
        endX = 1f,
    )
    val gridHorizMajorBrush = Brush.horizontalGradient(
        0.00f to Color.Transparent,
        0.15f to VisorColors.AccentPrimary.copy(alpha = 0.50f),
        0.34f to VisorColors.AccentPrimary,
        0.66f to VisorColors.AccentPrimary,
        0.85f to VisorColors.AccentPrimary.copy(alpha = 0.50f),
        1.00f to Color.Transparent,
        startX = 0f,
        endX = 1f,
    )
    val gridVertMinorBrush = Brush.verticalGradient(
        0.00f to Color.Transparent,
        0.16f to VisorColors.Hairline.copy(alpha = 0.52f),
        0.34f to VisorColors.Hairline,
        0.66f to VisorColors.Hairline,
        0.84f to VisorColors.Hairline.copy(alpha = 0.52f),
        1.00f to Color.Transparent,
        startY = 0f,
        endY = 1f,
    )
    val gridVertMajorBrush = Brush.verticalGradient(
        0.00f to Color.Transparent,
        0.15f to VisorColors.AccentPrimary.copy(alpha = 0.50f),
        0.34f to VisorColors.AccentPrimary,
        0.66f to VisorColors.AccentPrimary,
        0.85f to VisorColors.AccentPrimary.copy(alpha = 0.50f),
        1.00f to Color.Transparent,
        startY = 0f,
        endY = 1f,
    )

    // --- Органические мембраны контроля фракций ---
    fun buildMembraneOuterGlow(col: Color): Brush = unitRadialBrush(
        0.00f to col.copy(alpha = 0.14f),
        0.52f to col.copy(alpha = 0.085f),
        0.82f to col.copy(alpha = 0.028f),
        1.00f to Color.Transparent,
    )

    // Градиент заливки мембраны в единичном пространстве `unitPath` (радиус до ~1.22):
    // прозрачнее к центру (чтобы узел звезды и телеметрия не замыливались) и мягко
    // уплотняется к светящемуся краю мембраны.
    fun buildMembraneFill(col: Color): Brush = Brush.radialGradient(
        colorStops = arrayOf(
            0.00f to col.copy(alpha = 0.032f),
            0.42f to col.copy(alpha = 0.058f),
            0.74f to col.copy(alpha = 0.108f),
            0.96f to col.copy(alpha = 0.165f),
            1.00f to col.copy(alpha = 0.175f),
        ),
        center = Offset.Zero,
        radius = 1.18f,
    )

    val allyCol = VisorColors.VesperaAccent
    val rivalCol = VisorColors.RivalAccent
    val aiPalette = listOf(
        GalaxyAlliancePalette.VESPERA_COMPACT,
        GalaxyAlliancePalette.AEGIS_ACCORD,
        GalaxyAlliancePalette.XYLAR_VANGUARD,
    )
    val membraneOuterGlowAi = aiPalette.map { buildMembraneOuterGlow(it) }
    val membraneFillAi = aiPalette.map { buildMembraneFill(it) }

    // --- Изящные гиперлинии: мягкий световой акцент у звёзд и деликатный центр ---
    val neutralLaneCol = Color(0xFF72C2EC)
    val hyperlaneOuterGlowBrush = Brush.horizontalGradient(
        0.00f to Color.Transparent,
        0.05f to neutralLaneCol.copy(alpha = 0.22f),
        0.18f to neutralLaneCol.copy(alpha = 0.12f),
        0.50f to neutralLaneCol.copy(alpha = 0.045f),
        0.82f to neutralLaneCol.copy(alpha = 0.12f),
        0.95f to neutralLaneCol.copy(alpha = 0.22f),
        1.00f to Color.Transparent,
        startX = 0f,
        endX = 1f,
    )
    val hyperlaneCoreFilamentBrush = Brush.horizontalGradient(
        0.00f to Color.Transparent,
        0.035f to neutralLaneCol.copy(alpha = 0.52f),
        0.14f to neutralLaneCol.copy(alpha = 0.44f),
        0.34f to neutralLaneCol.copy(alpha = 0.23f),
        0.50f to neutralLaneCol.copy(alpha = 0.19f),
        0.66f to neutralLaneCol.copy(alpha = 0.23f),
        0.86f to neutralLaneCol.copy(alpha = 0.44f),
        0.965f to neutralLaneCol.copy(alpha = 0.52f),
        1.00f to Color.Transparent,
        startX = 0f,
        endX = 1f,
    )

    fun buildTerminalBrush(col: Color): Brush = Brush.horizontalGradient(
        0.00f to Color.Transparent,
        0.09f to col.copy(alpha = 0.72f),
        0.34f to col.copy(alpha = 0.44f),
        0.72f to col.copy(alpha = 0.10f),
        1.00f to Color.Transparent,
        startX = 0f,
        endX = 1f,
    )

    // --- Кисти звёздных узлов (0 аллокаций на звезду) ---
    val warmTint = Color(0xFFFFDE8A)
    val warmOuter = Color(0xFFF59E0B)
    val coolTint = Color(0xFF7DD3FC)
    val coolOuter = Color(0xFF22D3EE)

    val starWarmWideBrush = unitRadialBrush(
        0.00f to warmOuter.copy(alpha = 0.44f),
        0.38f to warmOuter.copy(alpha = 0.17f),
        0.72f to warmOuter.copy(alpha = 0.045f),
        1.00f to Color.Transparent,
    )
    val starWarmMidBrush = unitRadialBrush(
        0.00f to Color.White.copy(alpha = 0.96f),
        0.22f to warmTint.copy(alpha = 0.72f),
        0.55f to warmOuter.copy(alpha = 0.28f),
        1.00f to Color.Transparent,
    )
    val starWarmInnerBrush = unitRadialBrush(
        0.00f to Color.White,
        0.34f to warmTint.copy(alpha = 0.74f),
        0.72f to warmOuter.copy(alpha = 0.20f),
        1.00f to Color.Transparent,
    )
    // Спектральные классы K (оранжевый), M (красный карлик), F (яркий жёлто-белый).
    val starOrangeWideBrush = unitRadialBrush(
        0.00f to Color(0xFFF97316).copy(alpha = 0.44f),
        0.40f to Color(0xFFEA580C).copy(alpha = 0.18f),
        0.74f to Color(0xFF9A3412).copy(alpha = 0.045f),
        1.00f to Color.Transparent,
    )
    val starOrangeMidBrush = unitRadialBrush(
        0.00f to Color(0xFFFFF7ED).copy(alpha = 0.94f),
        0.24f to Color(0xFFFDBA74).copy(alpha = 0.72f),
        0.58f to Color(0xFFF97316).copy(alpha = 0.30f),
        1.00f to Color.Transparent,
    )
    val starRedWideBrush = unitRadialBrush(
        0.00f to Color(0xFFEF4444).copy(alpha = 0.46f),
        0.40f to Color(0xFFDC2626).copy(alpha = 0.19f),
        0.74f to Color(0xFF7F1D1D).copy(alpha = 0.05f),
        1.00f to Color.Transparent,
    )
    val starRedMidBrush = unitRadialBrush(
        0.00f to Color(0xFFFFE4E6).copy(alpha = 0.92f),
        0.24f to Color(0xFFFCA5A5).copy(alpha = 0.72f),
        0.58f to Color(0xFFEF4444).copy(alpha = 0.32f),
        1.00f to Color.Transparent,
    )
    val starYellowWhiteWideBrush = unitRadialBrush(
        0.00f to Color(0xFFFEF08A).copy(alpha = 0.42f),
        0.40f to Color(0xFFFDE047).copy(alpha = 0.16f),
        0.74f to Color(0xFFEAB308).copy(alpha = 0.04f),
        1.00f to Color.Transparent,
    )
    val starYellowWhiteMidBrush = unitRadialBrush(
        0.00f to Color.White.copy(alpha = 0.98f),
        0.26f to Color(0xFFFEF9C3).copy(alpha = 0.78f),
        0.60f to Color(0xFFFEF08A).copy(alpha = 0.26f),
        1.00f to Color.Transparent,
    )

    val starCoolWideBrush = unitRadialBrush(
        0.00f to coolOuter.copy(alpha = 0.42f),
        0.38f to coolOuter.copy(alpha = 0.16f),
        0.72f to Color(0xFF3B82F6).copy(alpha = 0.045f),
        1.00f to Color.Transparent,
    )
    val starCoolMidBrush = unitRadialBrush(
        0.00f to Color.White.copy(alpha = 0.96f),
        0.22f to coolTint.copy(alpha = 0.72f),
        0.55f to coolOuter.copy(alpha = 0.26f),
        1.00f to Color.Transparent,
    )
    val starCoolInnerBrush = unitRadialBrush(
        0.00f to Color.White,
        0.34f to coolTint.copy(alpha = 0.74f),
        0.72f to coolOuter.copy(alpha = 0.18f),
        1.00f to Color.Transparent,
    )

    val starPulsarWideBrush = unitRadialBrush(
        0.00f to Color(0xFF22D3EE).copy(alpha = 0.50f),
        0.40f to Color(0xFF06B6D4).copy(alpha = 0.18f),
        1.00f to Color.Transparent,
    )
    val starBinaryMidBrush = unitRadialBrush(
        0.00f to Color.White.copy(alpha = 0.92f),
        0.28f to Color(0xFFC4B5FD).copy(alpha = 0.64f),
        0.62f to Color(0xFF818CF8).copy(alpha = 0.22f),
        1.00f to Color.Transparent,
    )
    val starBlackHoleWideBrush = unitRadialBrush(
        0.00f to Color(0xFF02040A),
        0.36f to Color(0xFF818CF8).copy(alpha = 0.46f),
        0.68f to Color(0xFF4F46E5).copy(alpha = 0.16f),
        1.00f to Color.Transparent,
    )

    val starRayBrush = Brush.horizontalGradient(
        0.00f to Color.Transparent,
        0.26f to Color.White.copy(alpha = 0.22f),
        0.50f to Color.White.copy(alpha = 0.64f),
        0.74f to Color.White.copy(alpha = 0.22f),
        1.00f to Color.Transparent,
        startX = 0f,
        endX = 1f,
    )

    val galaxyTextShadow = Shadow(
        color = Color(0xEB020610),
        offset = Offset(0f, 1.4f),
        blurRadius = 4.2f,
    )

    val markerFarPx = 6.dp.toPx()
    val markerNearPx = 8.dp.toPx()
    val cargoDashOn = 7.dp.toPx()
    val cargoDashOff = 6.dp.toPx()
    val cargoDashPeriod = cargoDashOn + cargoDashOff
    val cargoDashStrokeW = 1.4.dp.toPx()
    val cargoDashStrokes = List(24) { step ->
        val phase = -(step.toFloat() / 24f) * cargoDashPeriod
        Stroke(
            width = cargoDashStrokeW,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(cargoDashOn, cargoDashOff), phase),
        )
    }
    val cargoPausedDashStroke = Stroke(
        width = cargoDashStrokeW,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()), 0f),
    )
    val pirateFrontierDashStroke = Stroke(
        width = 1.15.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f),
    )
    val sectorLabelTable = Array(GALAXY_SECTOR_GRID_ROWS) { row ->
        Array(GALAXY_SECTOR_GRID_COLS) { col ->
            galaxySectorLabel(col, row)
        }
    }

    GalaxyAtmosphereCache(
        deepBackdropBrush = deepBackdropBrush,
        spineBrushes = spineBrushes,
        filamentBrushes = filamentBrushes,
        dustRiftBrush = dustRiftBrush,
        edgeAccentBrushes = edgeAccentBrushes,
        deepVoidBrushes = deepVoidBrushes,
        clouds = staticPart.clouds,
        armMicroStars = staticPart.armMicroStars,
        fieldStars = staticPart.fieldStars,
        distantHaloStars = staticPart.distantHaloStars,
        haloStarCoolBrush = haloStarCoolBrush,
        haloStarWarmBrush = haloStarWarmBrush,
        gridHorizMinorBrush = gridHorizMinorBrush,
        gridHorizMajorBrush = gridHorizMajorBrush,
        gridVertMinorBrush = gridVertMinorBrush,
        gridVertMajorBrush = gridVertMajorBrush,
        membraneOuterGlowOwn = buildMembraneOuterGlow(accent),
        membraneOuterGlowAlly = buildMembraneOuterGlow(allyCol),
        membraneOuterGlowRival = buildMembraneOuterGlow(rivalCol),
        membraneOuterGlowAi = membraneOuterGlowAi,
        membraneFillOwn = buildMembraneFill(accent),
        membraneFillAlly = buildMembraneFill(allyCol),
        membraneFillRival = buildMembraneFill(rivalCol),
        membraneFillAi = membraneFillAi,
        membraneOuterGlowStroke = Stroke(width = 5.4.dp.toPx(), join = StrokeJoin.Round),
        membraneMidGlowStroke = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round),
        membraneRimStroke = Stroke(width = 1.12.dp.toPx(), join = StrokeJoin.Round),
        membraneCoreStroke = Stroke(width = 0.55.dp.toPx(), join = StrokeJoin.Round),
        hyperlaneOuterGlowBrush = hyperlaneOuterGlowBrush,
        hyperlaneCoreFilamentBrush = hyperlaneCoreFilamentBrush,
        hyperlaneTerminalOwnBrush = buildTerminalBrush(accent),
        hyperlaneTerminalAllyBrush = buildTerminalBrush(allyCol),
        hyperlaneTerminalRivalBrush = buildTerminalBrush(rivalCol),
        hyperlaneTerminalNeutralBrush = buildTerminalBrush(Color(0xFF9BE2FF)),
        starWarmWideBrush = starWarmWideBrush,
        starWarmMidBrush = starWarmMidBrush,
        starWarmInnerBrush = starWarmInnerBrush,
        starOrangeWideBrush = starOrangeWideBrush,
        starOrangeMidBrush = starOrangeMidBrush,
        starRedWideBrush = starRedWideBrush,
        starRedMidBrush = starRedMidBrush,
        starYellowWhiteWideBrush = starYellowWhiteWideBrush,
        starYellowWhiteMidBrush = starYellowWhiteMidBrush,
        starCoolWideBrush = starCoolWideBrush,
        starCoolMidBrush = starCoolMidBrush,
        starCoolInnerBrush = starCoolInnerBrush,
        starPulsarWideBrush = starPulsarWideBrush,
        starBinaryMidBrush = starBinaryMidBrush,
        starBlackHoleWideBrush = starBlackHoleWideBrush,
        starRayBrush = starRayBrush,
        starOrbitPrimaryStroke = Stroke(width = 0.92.dp.toPx()),
        starOrbitSecondaryStroke = Stroke(width = 0.72.dp.toPx()),
        starOrbitInnerStroke = Stroke(width = 0.55.dp.toPx()),
        starColonyRingStroke = Stroke(width = 1.05.dp.toPx()),
        starHomeRingStroke = Stroke(width = 1.15.dp.toPx()),
        starSelectedRingStroke = Stroke(width = 1.30.dp.toPx()),
        starBlackHoleRingStroke = Stroke(width = 1.45.dp.toPx()),
        checkpointRelayStroke = Stroke(width = 1.35.dp.toPx(), join = StrokeJoin.Miter),
        checkpointCitadelStroke = Stroke(width = 1.45.dp.toPx(), join = StrokeJoin.Miter),
        pirateFrontierDashStroke = pirateFrontierDashStroke,
        raidAlertStroke = Stroke(width = 1.5.dp.toPx()),
        raidAlertActiveStroke = Stroke(width = 1.9.dp.toPx()),
        anomalyRingStroke = Stroke(width = 1.3.dp.toPx()),
        telemetryBaseStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
        telemetryCarrierStroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
        missionDashStroke = Stroke(
            width = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx()), 0f),
        ),
        missionArrivedRingStroke = Stroke(width = 1.4.dp.toPx()),
        missionChevronOutlineFarStroke = Stroke(
            width = markerFarPx * 0.95f + 1.5.dp.toPx(),
            join = StrokeJoin.Round,
        ),
        missionChevronOutlineNearStroke = Stroke(
            width = markerNearPx * 0.95f + 1.5.dp.toPx(),
            join = StrokeJoin.Round,
        ),
        cargoGlowStroke = Stroke(width = 3.2.dp.toPx()),
        cargoDashStrokes = cargoDashStrokes,
        cargoPausedDashStroke = cargoPausedDashStroke,
        citadelPulseStroke = Stroke(width = 1.2.dp.toPx()),
        citadelRingStroke = Stroke(width = 1.3.dp.toPx()),
        sectorLabelTable = sectorLabelTable,
        sectorLabelStyle = VisorType.micro.copy(
            fontSize = 7.5.sp,
            lineHeight = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.35.sp,
            color = VisorColors.TextSecondary,
        ),
        nameStyleFar = VisorType.micro.copy(
            fontSize = 8.sp * labelScale,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.45.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        nameStyleMid = VisorType.label.copy(
            fontSize = 9.sp * labelScale,
            lineHeight = 11.sp * labelScale,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.4.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        nameStyleNear = VisorType.label.copy(
            fontSize = 11.sp * labelScale,
            lineHeight = 13.sp * labelScale,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.4.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        subStyleFar = VisorType.micro.copy(
            fontSize = 7.sp,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.35.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        subStyleMid = VisorType.micro.copy(
            fontSize = 7.sp,
            lineHeight = 9.sp,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.35.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        subStyleNear = VisorType.micro.copy(
            fontSize = 8.5.sp,
            lineHeight = 11.sp,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.35.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        missionTagStyle = VisorType.micro.copy(
            fontSize = 7.5.sp,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.3.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        cargoTagStyle = VisorType.micro.copy(
            fontSize = 7.sp,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.3.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        citadelStyleFar = VisorType.micro.copy(
            fontSize = 7.5.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        citadelStyleNear = VisorType.micro.copy(
            fontSize = 9.sp,
            fontFeatureSettings = "tnum",
            shadow = galaxyTextShadow,
        ),
        allianceBackdropStyle = VisorType.micro.copy(
            fontSize = 7.sp,
            shadow = galaxyTextShadow,
        ),
    )
}

/**
 * [V65a] Отрисовка изящной гиперлинии без аллокаций `Brush`:
 * мягкое свечение, деликатная полупрозрачная центральная нить и световые акценты
 * у концов при входе в гравитационный колодец звезды.
 */
internal fun DrawScope.drawGalaxyHyperlane(
    p1: Offset,
    p2: Offset,
    lineAlpha: Float,
    strokeW: Float,
    glowW: Float,
    startTerminalBrush: Brush,
    endTerminalBrush: Brush,
    cache: GalaxyAtmosphereCache,
) {
    val dx = p2.x - p1.x
    val dy = p2.y - p1.y
    val len = hypot(dx, dy)
    if (len < 2f) return
    val angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * (180.0 / PI)).toFloat()
    val terminalLen = (len * 0.28f).coerceIn(14.dp.toPx(), 64.dp.toPx()).coerceAtMost(len * 0.48f)
    val termFrac = (terminalLen / len).coerceIn(0.08f, 0.48f)

    withTransform({
        translate(left = p1.x, top = p1.y)
        rotate(degrees = angleDeg, pivot = Offset.Zero)
        scale(scaleX = len, scaleY = 1f, pivot = Offset.Zero)
    }) {
        // 1) Мягкое широкое внешнее свечение.
        drawRect(
            brush = cache.hyperlaneOuterGlowBrush,
            topLeft = Offset(0f, -glowW * 0.5f),
            size = Size(1f, glowW),
            alpha = lineAlpha,
        )
        // 2) Деликатная полупрозрачная связующая нить по всей длине.
        drawRect(
            brush = cache.hyperlaneCoreFilamentBrush,
            topLeft = Offset(0f, -strokeW * 0.5f),
            size = Size(1f, strokeW),
            alpha = lineAlpha,
        )
        // 3) Световой акцент у начала гиперлинии (соединение с первой звездой).
        withTransform({
            scale(scaleX = termFrac, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawRect(
                brush = startTerminalBrush,
                topLeft = Offset(0f, -glowW * 0.42f),
                size = Size(1f, glowW * 0.84f),
                alpha = (lineAlpha * 0.42f).coerceIn(0f, 1f),
            )
            drawRect(
                brush = startTerminalBrush,
                topLeft = Offset(0f, -strokeW * 0.62f),
                size = Size(1f, strokeW * 1.24f),
                alpha = lineAlpha,
            )
        }
        // 4) Световой акцент у конца гиперлинии (зеркально ко второй звезде).
        withTransform({
            translate(left = 1f, top = 0f)
            scale(scaleX = -termFrac, scaleY = 1f, pivot = Offset.Zero)
        }) {
            drawRect(
                brush = endTerminalBrush,
                topLeft = Offset(0f, -glowW * 0.42f),
                size = Size(1f, glowW * 0.84f),
                alpha = (lineAlpha * 0.42f).coerceIn(0f, 1f),
            )
            drawRect(
                brush = endTerminalBrush,
                topLeft = Offset(0f, -strokeW * 0.62f),
                size = Size(1f, strokeW * 1.24f),
                alpha = lineAlpha,
            )
        }
    }
}
