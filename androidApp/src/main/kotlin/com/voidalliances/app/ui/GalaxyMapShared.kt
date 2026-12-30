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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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

// ==========================================================================
// [GALAXY-LOD] Карта большой галактики (100–300+ систем).
// Многослойный параллакс-фон, спектральные звёзды, LOD по масштабу камеры,
// отсечение за пределами экрана, слои карты и навигация (ДОМ, поиск, закладки).
// ==========================================================================

/** [V64e/V65a/V66b-1] Предвычисленная мини-телеметрия и подписи звёздной системы (0 аллокаций в кадре). */
internal data class GalaxySystemTelemetry(
    val totalPlanets: Int,
    val ownPlanets: Int,
    val rivalPlanets: Int,
    val stationedCombatShips: Int,
    val hasCarrier: Boolean,
    val activeAnomalies: Int,
    val hasIncomingRaid: Boolean,
    val hasRealFaction: Boolean,
    val isAlly: Boolean,
    val isPirate: Boolean,
    val aiAllianceSlot: Int,
    val checkpoint: HyperCheckpoint,
    val isOuterStar: Boolean,
    val upperName: String,
    val subLabelMid: String,
    val subLabelNear: String,
)

/** [V69e] Максимальная длина ребра гиперлинии (в координатах галактики) для объединения систем в один локальный кластер альянса. */
internal const val GALAXY_ALLIANCE_CLUSTER_MAX_EDGE_DIST = 42.0

/** [V69e] Отступ сглаженного контура локального кластера альянса (примерно в 2 раза плотнее прежнего пузыря). */
internal const val GALAXY_ALLIANCE_CONTOUR_PAD = 4.6

/** [V69e] Геометрический режим локального кластера альянса (предвычисляется в remember, 0 аллокаций в Canvas). */
internal enum class GalaxyAllianceClusterKind {
    /** 1 система: плотный компактный круглый ореол вокруг звезды. */
    HALO,
    /** 2 системы, соединённые ребром: плотная капсула (stadium) строго вдоль гиперлинии. */
    CAPSULE,
    /** 3+ систем без чужих/нейтральных систем и SOL внутри оболочки: компактный сглаженный контур. */
    CONTOUR,
    /** 3+ систем, чья выпуклая оболочка задевает чужую систему или SOL: ореолы звёзд + узкие коридоры по гиперлиниям. */
    CORRIDORS,
}

/** [V69e] Один локальный связный кластер альянса с предвычисленной геометрией (0 аллокаций в DrawScope). */
internal class GalaxyAllianceCluster(
    val kind: GalaxyAllianceClusterKind,
    val systemIndices: IntArray,
    val edgeFromIndices: IntArray,
    val edgeToIndices: IntArray,
    val contourGx: FloatArray,
    val contourGy: FloatArray,
    val gx: Double,
    val gy: Double,
    val radius: Double,
    val hasCapital: Boolean,
)

/** Зона влияния альянса: набор локальных связных кластеров и палитра (0 аллокаций в кадре). */
internal data class GalaxyAllianceZone(
    val tag: String,
    val gx: Double,
    val gy: Double,
    val radius: Double,
    val own: Boolean,
    val color: Color,
    val paletteSlot: Int,
    /** [V69d] Индексы систем альянса в `state.systems` для фолбэк-якоря метки (0 аллокаций в кадре). */
    val systemIndices: IntArray = IntArray(0),
    /** [V69e] Локальные связные кластеры альянса (столичный первый, далее по убыванию размера). */
    val clusters: List<GalaxyAllianceCluster> = emptyList(),
)

/** [V62e-4c] Маршрут летящего флота игрока на карте Галактика (включая цитадели). */
internal data class GalaxyMissionRoute(
    val mission: FleetMission,
    val startGx: Double,
    val startGy: Double,
    val endGx: Double,
    val endGy: Double,
    val citadelTarget: Boolean,
)

/** [V69b] Маршрут активной стычки ИИ-альянсов на 2D-карте Галактики (0 аллокаций в Canvas). */
internal data class GalaxyAiSkirmishRoute(
    val fromIdx: Int,
    val toIdx: Int,
    val color: Color,
    val departedAtMs: Long,
    val resolvesAtMs: Long,
    val tag: String,
)

/** Подпись фона (сектор, зона альянса): ставится последней и только на свободное место. */
internal data class GalaxyBackdropLabel(
    val text: String,
    val x: Float,
    val y: Float,
    val style: TextStyle,
    val color: Color,
    val minTopY: Float = Float.NaN,
)

/** [V64e] Буквенно-цифровая тактическая сетка секторов Галактики: `A..P` (16 строк) × `1..24` (24 столбца). */
internal const val GALAXY_SECTOR_GRID_COLS = 24
internal const val GALAXY_SECTOR_GRID_ROWS = 16

/** [V64e] Код сектора сетки `A1..P24` для столбца `0..23` и строки `0..15`. */
internal fun galaxySectorLabel(col: Int, row: Int): String {
    val safeCol = col.coerceIn(0, GALAXY_SECTOR_GRID_COLS - 1)
    val safeRow = row.coerceIn(0, GALAXY_SECTOR_GRID_ROWS - 1)
    return "${'A' + safeRow}${safeCol + 1}"
}

/**
 * [V64e] Точный угол направления стрелки кнопки `ДОМ` в градусах Canvas (`0°` = вправо, `+90°` = вниз).
 *
 * Возвращает `null`, если домашняя система уже находится в центре безопасного вьюпорта
 * (в пределах [centerTolerancePx]), чтобы стрелка аккуратно скрывалась.
 */
internal fun galaxyHomeDirectionDeg(
    dx: Float,
    dy: Float,
    centerTolerancePx: Float,
): Float? {
    if (!dx.isFinite() || !dy.isFinite()) return null
    val dist = hypot(dx, dy)
    if (!dist.isFinite() || dist <= centerTolerancePx.coerceAtLeast(0f)) return null
    return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
}

/**
 * [V64e] Планета принадлежит реальной фракции/игроку/альянсу, а не нейтральному
 * NPC-аванпосту фронтира (`npc_kepler`, `npc_vega_*`, `npc_orion_*`).
 */
internal fun isRealFactionPlanet(planet: Planet): Boolean {
    if (planet.capitalFaction != null) return true
    val owner = planet.ownerId ?: return false
    return !owner.startsWith("npc_", ignoreCase = true)
}

// [V57] Диапазон зума карты Галактики: `0.65f..2.8f` (в демо 300 систем — до ×9).
internal const val GALAXY_MIN_SCALE = 0.65f
internal const val GALAXY_MAX_SCALE = 2.8f
internal const val GALAXY_DEMO_MAX_SCALE = 9f
// [V57] Внутренний отступ кластера систем в `galaxySafeRect` на `zoom = 1f` (20% >= 18%).
internal const val GALAXY_CLUSTER_PAD = 0.20f

// [V25-03] Безопасная область отрисовки подписей систем, @TAG и маркеров:
// ниже верхнего бара ресурсов/иконок, ниже ряда чипов слоёв и правых кнопок,
// выше нижней трапеции навигации и уже боковых скобок визора.
internal const val GALAXY_SAFE_TOP_DP = 84
internal const val GALAXY_SAFE_BOTTOM_DP = 56
internal const val GALAXY_SAFE_SIDE_DP = 20

// [V47] Внешние звёзды галактики: усиленный ореол и чёткие орбитальные кольца.
internal val GALAXY_OUTER_STARS = setOf("VEGA DRIFT", "ORION SPUR", "KEPLER REACH")

private val galaxyCoordRegex = Regex("^\\s*(-?\\d+(?:[.,]\\d+)?)\\s*[,;:\\s]\\s*(-?\\d+(?:[.,]\\d+)?)\\s*$")

/** Невидимая за пределами экрана точка: отсечение (viewport culling). */
internal fun Offset.isOnScreen(w: Float, h: Float, margin: Float): Boolean =
    x >= -margin && y >= -margin && x <= w + margin && y <= h + margin

/**
 * [V65a/V66b-1] Светящийся звёздный узел галактики уровня Visor HUD Concept:
 * многослойный мягкий ореол по спектральному классу [StarClass] (0 аллокаций Brush в кадре),
 * оптические затухающие лучи, горячее ядро и наклонные эллиптические кольца-орбиты.
 */
internal fun DrawScope.drawSpectralStar(
    center: Offset,
    visual: GalaxyStarVisual,
    lod: GalaxyZoomLod,
    ownerColor: Color,
    hasOwnColony: Boolean,
    selected: Boolean,
    isHome: Boolean,
    cache: GalaxyAtmosphereCache,
    nowMs: Long = 0L,
    /** [V44] Масштаб узлов из `HUD & 3D TUNER`. */
    nodeScale: Float = 1f,
    /** [V44] Прозрачность контуров системы из `HUD & 3D TUNER`. */
    borderAlpha: Float = 1f,
    /** Детерминированный угол наклона орбитальных колечек. */
    tiltSeed: Float = 0f,
    /** [V47] `1f` — внешняя звезда с усиленным свечением и кольцами. */
    outerBoost: Float = 0f,
    /** Плавное приглушение внешней орбиты при проявлении радиальной телеметрии на ближнем зуме. */
    telemetryAlpha: Float = 0f,
) {
    val clampedNodeScale = nodeScale.coerceIn(0.4f, 2.4f)
    val scale = when (lod) {
        GalaxyZoomLod.MACRO -> 0.86f
        GalaxyZoomLod.SECTOR -> 1.04f
        GalaxyZoomLod.TACTICAL -> 1.22f
    } * clampedNodeScale
    val coreR = (visual.coreRadiusDp.coerceIn(3.2f, 5.0f).dp.toPx()) * scale
    val haloR = (visual.haloRadiusDp.coerceIn(10f, 16f) * 1.46f).dp.toPx() * scale * (1.0f + 0.14f * outerBoost)
    val ringAlpha = borderAlpha.coerceIn(0f, 1f)
    val tiltDeg = -23f + ((tiltSeed % 46f) + 46f) % 46f

    val wideBrush = when (visual.starClass) {
        StarClass.G -> cache.starWarmWideBrush
        StarClass.K -> cache.starOrangeWideBrush
        StarClass.M -> cache.starRedWideBrush
        StarClass.F -> cache.starYellowWhiteWideBrush
        StarClass.A -> cache.starCoolWideBrush
        StarClass.PULSAR -> cache.starPulsarWideBrush
        StarClass.BINARY -> cache.starCoolWideBrush
    }
    val midBrush = when (visual.starClass) {
        StarClass.G -> cache.starWarmMidBrush
        StarClass.K -> cache.starOrangeMidBrush
        StarClass.M -> cache.starRedMidBrush
        StarClass.F -> cache.starYellowWhiteMidBrush
        StarClass.A -> cache.starCoolMidBrush
        StarClass.PULSAR -> cache.starCoolMidBrush
        StarClass.BINARY -> cache.starBinaryMidBrush
    }
    val innerBrush = if (visual.isWarm) cache.starWarmInnerBrush else cache.starCoolInnerBrush

    // 1) Широкий атмосферный ореол (мягко вплавляет звезду в туманность).
    val wideCoronaR = haloR * (1.40f + 0.16f * outerBoost + if (isHome) 0.16f else 0f)
    val wideAlpha = (0.86f + 0.14f * outerBoost + if (isHome) 0.10f else 0f).coerceAtMost(1f)
    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = tiltDeg, pivot = Offset.Zero)
        scale(scaleX = wideCoronaR * 1.12f, scaleY = wideCoronaR * 0.90f, pivot = Offset.Zero)
    }) {
        drawCircle(brush = wideBrush, radius = 1f, center = Offset.Zero, alpha = wideAlpha)
    }

    // 2) Средняя спектральная корона.
    withTransform({
        translate(left = center.x, top = center.y)
        scale(scaleX = haloR, scaleY = haloR, pivot = Offset.Zero)
    }) {
        drawCircle(brush = midBrush, radius = 1f, center = Offset.Zero)
    }
    // 3) Внутреннее горячее свечение.
    val innerCoronaR = haloR * (0.62f + if (isHome) 0.10f else 0f)
    withTransform({
        translate(left = center.x, top = center.y)
        scale(scaleX = innerCoronaR, scaleY = innerCoronaR, pivot = Offset.Zero)
    }) {
        drawCircle(brush = innerBrush, radius = 1f, center = Offset.Zero)
    }

    // 4) [V65a] Наклонные тонкие эллиптические кольца-орбиты вокруг звезды.
    val orbitColor = when {
        hasOwnColony || selected -> ownerColor
        else -> visual.secondaryColor
    }
    if (ringAlpha > 0.02f) {
        val maxOuterOrbitRx = (18.4.dp.toPx() * clampedNodeScale).coerceAtLeast(12.dp.toPx())
        val rx1 = (coreR * 2.28f)
            .coerceAtLeast(9.8.dp.toPx() * scale.coerceAtMost(1.35f))
            .coerceAtMost(maxOuterOrbitRx * 0.72f)
        val ry1 = rx1 * 0.40f
        val rx2 = (rx1 * 1.38f).coerceAtMost(maxOuterOrbitRx)
        val ry2 = rx2 * 0.38f
        val telemetryDamp = 1f - 0.24f * telemetryAlpha.coerceIn(0f, 1f)

        if (lod != GalaxyZoomLod.MACRO) {
            val rx0 = rx1 * 0.66f
            val ry0 = rx0 * 0.44f
            withTransform({ rotate(degrees = tiltDeg - 10f, pivot = center) }) {
                drawOval(
                    color = orbitColor.copy(alpha = (0.34f * ringAlpha).coerceAtMost(0.54f)),
                    topLeft = Offset(center.x - rx0, center.y - ry0),
                    size = Size(rx0 * 2f, ry0 * 2f),
                    style = cache.starOrbitInnerStroke,
                )
            }
        }

        val alpha1 = ((if (lod == GalaxyZoomLod.MACRO) 0.52f else 0.76f) * ringAlpha)
            .times(1f + 0.18f * outerBoost)
            .coerceAtMost(0.90f)
        withTransform({ rotate(degrees = tiltDeg, pivot = center) }) {
            drawOval(
                color = orbitColor.copy(alpha = alpha1),
                topLeft = Offset(center.x - rx1, center.y - ry1),
                size = Size(rx1 * 2f, ry1 * 2f),
                style = cache.starOrbitPrimaryStroke,
            )
            if (lod != GalaxyZoomLod.MACRO) {
                val orbAngle = (tiltSeed * 0.031f) % (2f * PI.toFloat())
                val ox = center.x + cos(orbAngle) * rx1
                val oy = center.y + sin(orbAngle) * ry1
                drawCircle(
                    color = Color.White.copy(alpha = (alpha1 * 0.88f).coerceAtMost(0.86f)),
                    radius = 1.15.dp.toPx(),
                    center = Offset(ox, oy),
                )
            }
        }

        val alpha2 = ((if (lod == GalaxyZoomLod.MACRO) 0.34f else 0.52f) * ringAlpha * telemetryDamp)
            .times(1f + 0.18f * outerBoost)
            .coerceAtMost(0.76f)
        withTransform({ rotate(degrees = tiltDeg + 13f, pivot = center) }) {
            drawOval(
                color = orbitColor.copy(alpha = alpha2),
                topLeft = Offset(center.x - rx2, center.y - ry2),
                size = Size(rx2 * 2f, ry2 * 2f),
                style = cache.starOrbitSecondaryStroke,
            )
            if (lod == GalaxyZoomLod.TACTICAL) {
                val orbAngle2 = ((tiltSeed * 0.019f) + 2.2f) % (2f * PI.toFloat())
                val ox2 = center.x + cos(orbAngle2) * rx2
                val oy2 = center.y + sin(orbAngle2) * ry2
                drawCircle(
                    color = orbitColor.copy(alpha = (alpha2 * 1.1f).coerceAtMost(0.80f)),
                    radius = 1.0.dp.toPx(),
                    center = Offset(ox2, oy2),
                )
            }
        }
    }

    // 5) Плавные затухающие оптические лучи звезды (единичный Brush, 0 аллокаций).
    val rayH = haloR * (if (lod == GalaxyZoomLod.MACRO) 1.25f else 1.58f)
    val rayV = rayH * 0.68f
    val rayThick = 1.15.dp.toPx()
    withTransform({
        translate(left = center.x - rayH * 0.5f, top = center.y)
        scale(scaleX = rayH, scaleY = 1f, pivot = Offset.Zero)
    }) {
        drawRect(
            brush = cache.starRayBrush,
            topLeft = Offset(0f, -rayThick * 0.5f),
            size = Size(1f, rayThick),
            alpha = 0.74f,
        )
    }
    withTransform({
        translate(left = center.x, top = center.y - rayV * 0.5f)
        rotate(degrees = 90f, pivot = Offset.Zero)
        scale(scaleX = rayV, scaleY = 1f, pivot = Offset.Zero)
    }) {
        drawRect(
            brush = cache.starRayBrush,
            topLeft = Offset(0f, -rayThick * 0.42f),
            size = Size(1f, rayThick * 0.84f),
            alpha = 0.54f,
        )
    }

    when (visual.starClass) {
        StarClass.BINARY -> {
            val dx = haloR * 0.28f
            val dy = dx * 0.36f
            drawCircle(visual.coreColor, radius = coreR * 0.72f, center = Offset(center.x - dx, center.y - dy))
            drawCircle(Color.White.copy(alpha = 0.94f), radius = coreR * 0.38f, center = Offset(center.x - dx, center.y - dy))
            drawCircle(visual.secondaryColor, radius = coreR * 0.56f, center = Offset(center.x + dx, center.y + dy))
            drawCircle(Color.White.copy(alpha = 0.85f), radius = coreR * 0.26f, center = Offset(center.x + dx, center.y + dy))
        }

        StarClass.PULSAR -> {
            val pulse = 0.78f + 0.22f * sin(((nowMs % 1600L).toFloat() / 1600f) * (2f * PI.toFloat()))
            val beam = haloR * 1.48f * pulse
            val beamThick = 1.55.dp.toPx()
            withTransform({
                translate(left = center.x, top = center.y)
                rotate(degrees = tiltDeg - 28f, pivot = Offset.Zero)
                translate(left = -beam, top = 0f)
                scale(scaleX = beam * 2f, scaleY = 1f, pivot = Offset.Zero)
            }) {
                drawRect(
                    brush = cache.starRayBrush,
                    topLeft = Offset(0f, -beamThick * 0.5f),
                    size = Size(1f, beamThick),
                    alpha = 0.92f,
                )
            }
            drawCircle(visual.haloColor.copy(alpha = 0.55f * pulse), radius = coreR * 1.35f, center = center)
            drawCircle(visual.coreColor, radius = coreR * 0.86f, center = center)
            drawCircle(Color.White, radius = coreR * 0.48f, center = center)
        }

        else -> {
            val rCore = if (lod == GalaxyZoomLod.MACRO) coreR * 0.78f else coreR
            drawCircle(visual.coreColor, radius = rCore, center = center)
            drawCircle(Color.White.copy(alpha = 0.95f), radius = rCore * 0.52f, center = center)
        }
    }

    if (hasOwnColony && ringAlpha > 0.02f) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.68f * ringAlpha),
            radius = coreR + 4.2.dp.toPx(),
            center = center,
            style = cache.starColonyRingStroke,
        )
    }
    if (isHome && ringAlpha > 0.02f) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.50f * ringAlpha),
            radius = coreR + 7.2.dp.toPx(),
            center = center,
            style = cache.starHomeRingStroke,
        )
    }
    if (selected && ringAlpha > 0.02f) {
        drawCircle(
            color = ownerColor.copy(alpha = 0.88f * ringAlpha),
            radius = coreR + 10.6.dp.toPx(),
            center = center,
            style = cache.starSelectedRingStroke,
        )
    }
}

/**
 * Мостик от HUD v2.1 к внутренним органам карты Галактики.
 * HUD рисует кнопки, а жесты (перебор домашних систем, поиск, закладки)
 * остаются внутри [GalaxyMapLayer].

 * Возвращает максимальные `|pan|` по осям в пикселях.
 */
/**
 * [V57] Мягкие границы панорамирования карты «Галактика»: не дают увести ВЕСЬ
 * кластер систем за пределы экрана, но позволяют свободно двигать `SOL` и все
 * крайние системы внутри `galaxySafeRect` и не блокируют pinch-zoom.
 */
internal fun galaxyPanLimits(
    w: Float,
    h: Float,
    zoom: Float,
    maxScale: Float = GALAXY_MAX_SCALE,
): Pair<Float, Float> {
    if (w <= 1f || h <= 1f || !zoom.isFinite()) return 0f to 0f
    val safeZoom = zoom.coerceIn(GALAXY_MIN_SCALE, maxScale)
    val halfClusterW = w * (0.5f - GALAXY_CLUSTER_PAD) * safeZoom
    val halfClusterH = h * (0.5f - GALAXY_CLUSTER_PAD) * safeZoom
    val maxX = (w * 0.36f + halfClusterW * 0.68f).coerceAtLeast(w * 0.30f)
    val maxY = (h * 0.36f + halfClusterH * 0.68f).coerceAtLeast(h * 0.30f)
    return maxX to maxY
}

/**
 * [V64i] Безопасный расчёт экранного центра краевого указателя домашней системы (`XX.X св.г`)
 * на карте Галактики.
 *
 * Пересекает луч от центра безопасного вьюпорта к дому с рамкой `[minX..maxX] × [minY..maxY]`
 * и мягко отводит пилюлю по `Y` ниже верхнего левого стека HUD (вкладки, легенда и активный
 * баннер `ПРОЛОГ · X/7 · НАГРАДА`), не затрагивая `galaxySafeRect`, сетку `A1..P24`,
 * дуги `CargoAutoRoute` и стрелку на кнопке `ДОМ`.
 */
internal fun resolveGalaxyCompassCenterPx(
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
): Offset {
    val safeMinX = minX.coerceAtMost(maxX)
    val safeMaxX = maxX.coerceAtLeast(safeMinX)
    val safeMinY = minY.coerceAtMost(maxY)
    val safeMaxY = maxY.coerceAtLeast(safeMinY)

    val tx = when {
        dx > 0.01f -> ((safeMaxX - centerX).coerceAtLeast(0f)) / dx
        dx < -0.01f -> ((centerX - safeMinX).coerceAtLeast(0f)) / -dx
        else -> Float.MAX_VALUE
    }
    val ty = when {
        dy > 0.01f -> ((safeMaxY - centerY).coerceAtLeast(0f)) / dy
        dy < -0.01f -> ((centerY - safeMinY).coerceAtLeast(0f)) / -dy
        else -> Float.MAX_VALUE
    }
    val t = minOf(tx, ty, 1f)
    val rawX = (centerX + dx * t).coerceIn(safeMinX, safeMaxX)
    var resolvedY = (centerY + dy * t).coerceIn(safeMinY, safeMaxY)

    if (topLeftObstacle != null && topLeftObstacle.width > 0f && topLeftObstacle.height > 0f) {
        val cutRight = topLeftObstacle.right + clearancePx + halfPillWPx
        val cutBottom = (topLeftObstacle.bottom + clearancePx + halfPillHPx)
            .coerceIn(safeMinY, safeMaxY)
        if (rawX <= cutRight) {
            resolvedY = maxOf(resolvedY, cutBottom)
        } else if (rampPx > 0.01f && rawX < cutRight + rampPx) {
            val tRamp = ((rawX - cutRight) / rampPx).coerceIn(0f, 1f)
            val minAllowedY = cutBottom + (safeMinY - cutBottom) * tRamp
            resolvedY = maxOf(resolvedY, minAllowedY)
        }
    }
    return Offset(rawX, resolvedY.coerceIn(safeMinY, safeMaxY))
}

/** Короткий читаемый тег типа миссии для орбитального маркера. */
internal fun missionTag(type: MissionType): String = when (type) {
    MissionType.ATTACK -> "АТК"
    MissionType.TRANSPORT -> "ТРАН"
    MissionType.DEPLOY -> "ПЕРЕБ"
    MissionType.COLONIZE -> "КОЛ"
    MissionType.SPY -> "РАЗВ"
}

/**
 * [V9-09] Цветовая кодировка 3D-выносок на планете по категории здания:
 * янтарный — добыча, циан — инфраструктура/наука/склад, кораллово-красный — военные.
 */
internal fun slotCategoryColor(slot: BuildingSlot, accent: Color): Color {
    // [V27-08] Красный только пока ремонт реально нужен (`integrity < 100` или
    // флаг повреждения захвата). Тогда после ремонта до 100% маркер снова нормальный.
    if (CaptureDamage.needsRepair(slot)) return VisorColors.Danger
    if (slot.isUpgrading) return VisorColors.VesperaAccent
    if (slot.isOrbitalSlot) return VisorColors.MilitaryBadge
    return when (slot.type) {
        BuildingType.METAL_MINE,
        BuildingType.GAS_EXTRACTOR,
        BuildingType.CRYSTAL_SYNTHESIZER,
        -> VisorColors.Warning
        BuildingType.SHIPYARD,
        BuildingType.BARRACKS,
        BuildingType.ORBITAL_DEFENSE,
        -> VisorColors.MilitaryBadge
        BuildingType.HQ,
        BuildingType.STORAGE,
        BuildingType.TECH_LAB,
        BuildingType.SCANNER,
        BuildingType.TRADE_HUB,
        -> VisorColors.AccentPrimary
        null -> accent
    }
}

@Composable
fun StarfieldBackdrop(modifier: Modifier = Modifier) {
    val stars = remember {
        val rng = java.util.Random(42L)
        List(180) {
            GalaxyStarPinpoint(
                nx = rng.nextFloat(),
                ny = rng.nextFloat(),
                radiusPx = 0.4f + rng.nextFloat() * 0.8f,
                alpha = 0.15f + rng.nextFloat() * 0.32f,
                depth = 0f,
                color = if (it % 5 == 0) Color(0xFF9ED0FF) else Color.White,
            )
        }
    }
    val backdropBrush = remember {
        Brush.radialGradient(
            colors = listOf(Color(0xFF0A2038), Color(0xFF030711)),
            center = Offset.Zero,
            radius = 1f,
        )
    }
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            // [V29-02 / V65a] Непрозрачная глубоко-синяя подложка (0 аллокаций в кадре):
            // при переходе в ГАЛАКТИКУ совпадает с фоном `GalaxyMapLayer`.
            drawRect(color = Color(0xFF030711))
            val r = maxOf(size.width, size.height) * 0.85f
            withTransform({
                translate(left = size.width * 0.5f, top = size.height * 0.44f)
                rotate(degrees = -25f, pivot = Offset.Zero)
                scale(scaleX = r, scaleY = r * 0.72f, pivot = Offset.Zero)
            }) {
                drawCircle(brush = backdropBrush, radius = 1f, center = Offset.Zero)
            }
            for (i in stars.indices) {
                val s = stars[i]
                drawCircle(
                    color = s.color.copy(alpha = s.alpha),
                    radius = s.radiusPx,
                    center = Offset(s.nx * size.width, s.ny * size.height),
                )
            }
        }
    }
}