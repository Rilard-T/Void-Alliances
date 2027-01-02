package com.voidalliances.app.ui

import com.voidalliances.app.render.CrossSystemLeg
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.tutorial.PrologueTracker
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Job
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.PI

/**
 * Все миссии, которые должны быть видны на карте системы: локальные и
 * межсистемные (на вылете из этой системы и на подлёте к ней).
 */


fun GameState.stationedFleetPlanetsInSystem(systemId: String?): List<Planet> {
    if (systemId == null) return emptyList()
    // [V63d] Флот/флагман на орбите определяется строго по реальному `stationedFleet`
    // планеты (носитель всегда присутствует в `stationedFleet`, пока он на орбите).
    return planets.filter {
        it.systemId == systemId &&
            it.ownerId == player.id &&
            it.stationedFleet.any { (ship, count) -> count > 0 && ship.hull != ShipClass.CARGO }
    }
}

/**
 * Направление на границу системы для каждого межсистемного флота.
 * Ключ — id миссии; значение говорит, вылетает флот из этой системы или входит в неё.
 */
fun GameState.crossSystemLegs(systemId: String?): Map<String, CrossSystemLeg> {
    if (systemId == null) return emptyMap()
    val result = mutableMapOf<String, CrossSystemLeg>()
    fleets.forEach { mission ->
        val (originSysId, targetSysId) = missionSystems(mission)
        if (originSysId == null || targetSysId == null) return@forEach
        if (originSysId == targetSysId) return@forEach
        val from = system(originSysId) ?: return@forEach
        val to = system(targetSysId) ?: return@forEach
        val baseSeed = if (worldSeed != 0L) worldSeed else 20251206L
        val legSeed = baseSeed xor from.id.hashCode().toLong() xor (to.id.hashCode().toLong() shl 16)
        val outgoing = OrbitalMotion.warpExitAngleRad(
            currentGx = from.x,
            currentGy = from.y,
            targetGx = to.x,
            targetGy = to.y,
            seed = legSeed,
        ).toFloat()
        when (systemId) {
            originSysId -> result[mission.missionId] = CrossSystemLeg(leaving = true, edgeAngleRad = outgoing)
            targetSysId -> result[mission.missionId] = CrossSystemLeg(
                leaving = false,
                edgeAngleRad = outgoing + PI.toFloat()
            )
        }
    }
    return result
}

/**
 * Мостик от HUD v2.1 к внутренним органам карты Галактики.
 * HUD рисует кнопки, а жесты (перебор домашних систем, поиск, закладки)
 * остаются внутри [GalaxyMapLayer].
 */
class GalaxyMapActions {
    internal var cycleHomeAction: (() -> Unit)? = null
    internal var openSearchAction: (() -> Unit)? = null
    internal var openBookmarksAction: (() -> Unit)? = null
    internal var openColoniesAction: (() -> Unit)? = null
    /** [V64e] Направление от центра вьюпорта к домашней системе в градусах Canvas (`null`, когда камера на ней). */
    internal var homeDirectionDeg: Float? by mutableStateOf(null)
    /** [V64i] Измеренный экранный прямоугольник верхнего левого стека HUD на Галактике (root px). */
    internal var topStartHudBoundsPx: Rect? by mutableStateOf(null)
    /** [V64i] Измеренный экранный прямоугольник баннера `ПРОЛОГ · X/7` на Галактике (root px, `null` когда скрыт). */
    internal var prologueChipBoundsPx: Rect? by mutableStateOf(null)
    /** [V70a-2] Измеренный экранный прямоугольник пилюли компаса (root px, `null` когда скрыт). */
    internal var compassBoundsPx: Rect? by mutableStateOf(null)

    /** Перебор домашней системы и своих колоний, как у прежней кнопки `ДОМ`. */
    fun cycleHome() {
        cycleHomeAction?.invoke()
    }

    /** Открыть/закрыть панель поиска систем. */
    fun openSearch() {
        openSearchAction?.invoke()
    }

    /** Открыть панель закладок. */
    fun openBookmarks() {
        openBookmarksAction?.invoke()
    }

    /** [V27-12] Открыть список своих колоний с быстрым переходом. */
    fun openColonies() {
        openColoniesAction?.invoke()
    }
}

@Composable
fun GalaxyMapLayer(
    state: GameState,
    accent: Color,
    modifier: Modifier = Modifier,
    selectedSystemId: String? = null,
    onSystem: (StarSystem) -> Unit = {},
    /** Тап по раскрытой пиратской цитадели в межзвёздном пространстве. */
    onCitadel: (PirateCitadel) -> Unit = {},
    onViewportCoordsChange: ((gx: Double, gy: Double, zoom: Float) -> Unit)? = null,
    showLabels: Boolean = true,
    showHeaderLabel: Boolean = false,
    now: Long = System.currentTimeMillis(),
    /** [V24-20] DEV-демо 300 систем: компактная телеметрия поверх карты. */
    demoMode: Boolean = false,
    demoTotal: Int = 0,
    /** Фильтры слоёв карты: состояние живёт в HUD экрана «Галактика». */
    showCosmos: Boolean = true,
    showAlliances: Boolean = true,
    showActivity: Boolean = true,
    /** Действия карты для HUD: `ДОМ`, поиск, закладки. */
    actions: GalaxyMapActions? = null,
    /** [V51] Текущий масштаб HUD: верхний бар и док растут вместе с ним. */
    hudScale: Float = 1f,
    /** [V55] Отключает жесты карты, когда поверх открыта модалка (`ECHO`, `ИМПЕРИЯ` и др.). */
    gesturesEnabled: Boolean = true,
) {

    // Камера: панорамирование и зум по всей рабочей области экрана.
    val panOffsetState = remember { mutableStateOf(Offset.Zero) }
    var panOffset by panOffsetState
    val zoomScaleState = remember { mutableStateOf(1f) }
    var zoomScale by zoomScaleState
    val galaxyScope = rememberCoroutineScope()
    val cameraAnimJobState = remember { mutableStateOf<Job?>(null) }
    var cameraAnimJob by cameraAnimJobState
    // Навигация: поиск с фильтрами, закладки, перебор домашней системы и колоний.
    var navTab by remember { mutableStateOf(GalaxyNavTab.SEARCH) }
    var navOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf(GalaxySearchFilter.ALL) }
    var bookmarks by remember { mutableStateOf(emptyList<String>()) }
    var homeCycle by remember { mutableStateOf(0) }
    // [V24-20] Живой счётчик кадров для строки телеметрии демо-режима.
    val demoFpsState = remember { mutableIntStateOf(0) }

    val currentOnCoordsChangeState = rememberUpdatedState(onViewportCoordsChange)
    val currentOnCoordsChange by currentOnCoordsChangeState
    val currentOnSystemState = rememberUpdatedState(onSystem)
    val currentOnSystem by currentOnSystemState
    val currentOnCitadelState = rememberUpdatedState(onCitadel)
    val currentOnCitadel by currentOnCitadelState
    val currentGesturesEnabledState = rememberUpdatedState(gesturesEnabled)
    val currentGesturesEnabled by currentGesturesEnabledState
    val maxGalaxyScale = if (demoMode) GALAXY_DEMO_MAX_SCALE else GALAXY_MAX_SCALE
    // [V57] Автоматически закрываем левую панель навигации при открытии любой модалки.
    LaunchedEffect(gesturesEnabled) {
        if (!gesturesEnabled) navOpen = false
    }
    // [V44] Экран Галактики читает масштабы из `HUD & 3D TUNER`.
    val tuner = com.voidalliances.app.ui.hud.LocalHudTuner.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val safeHudScale = hudScale.coerceIn(0.80f, 1.30f)

    /** [V55] Безопасная область карты в реальных пикселях HUD. */
    fun galaxySafeRect(w: Float, h: Float): Rect = galaxySafeRect(w, h, safeHudScale, tuner)

    /** [V57] Мягкий кламп `pan`: не даёт увести весь кластер за экран, не блокируя pan/zoom. */
    fun clampGalaxyPan(rawPan: Offset, w: Float, h: Float, zoom: Float): Offset =
        clampGalaxyPan(rawPan, w, h, zoom, safeHudScale, tuner, maxGalaxyScale)

    // [V65a] Предвычисленные производные карты (0 аллокаций в кадре).
    val derived = rememberGalaxyMapDerivedData(
        state = state,
        accent = accent,
        selectedSystemId = selectedSystemId,
        bookmarks = bookmarks,
        now = now,
        density = density,
        tuner = tuner,
    )
    val bounds = derived.bounds
    val systemsById = derived.systemsById
    val planetsBySystem = derived.planetsBySystem
    val anomaliesBySystem = derived.anomaliesBySystem
    val ownSystemIds = derived.ownSystemIds
    val starVisuals = derived.starVisuals
    val allianceTagBySystem = derived.allianceTagBySystem
    val allianceColorBySystem = derived.allianceColorBySystem
    val allianceZones = derived.allianceZones
    val homeSystemId = derived.homeSystemId
    val homeTargets = derived.homeTargets
    val allianceCoveredSystemIds = derived.allianceCoveredSystemIds
    val systemColors = derived.systemColors
    val systemTelemetryById = derived.systemTelemetryById
    val atmosphereCache = derived.atmosphereCache
    val systemIndexById = derived.systemIndexById
    val hyperlanesIndexed = derived.hyperlanesIndexed
    val labelOrderIndices = derived.labelOrderIndices
    val aiSkirmishDashStroke = derived.aiSkirmishDashStroke
    val aiSkirmishRoutes = derived.aiSkirmishRoutes

    // Владение переиспользуемыми буферами кадра (передаются в DrawScope по ссылке).
    val sysScreenX = remember(state.systems.size) { FloatArray(state.systems.size) }
    val sysScreenY = remember(state.systems.size) { FloatArray(state.systems.size) }
    val systemMembraneShapes = remember(state.systems) {
        state.systems.associate { s -> s.id to createOrganicMembraneShape(s.id, controlPoints = 10) }
    }
    val reusableLabelCollider = remember { GalaxyLabelCollider(96) }
    val reusableBackdropLabels = remember { ArrayList<GalaxyBackdropLabel>(16) }
    // [V70a-2] Базовые радиусы гало звёзд в px (0 аллокаций в DrawScope).
    val starHaloPx = remember(state.systems, starVisuals, density) {
        val pxPerDp = density.density
        FloatArray(state.systems.size) { i ->
            val visual = starVisuals[state.systems[i].id]
            (visual?.haloRadiusDp ?: 12.5f) * pxPerDp
        }
    }
    val reusableZonePath = remember { Path() }
    val reusableArcPath = remember { Path() }
    val reusableShapePath = remember { Path() }
    val compassArrowPath = remember { Path() }

    /** Экранная позиция мировых координат в текущей камере. */
    fun projectPoint(gx: Double, gy: Double, w: Float, h: Float, zoom: Float, pan: Offset): Offset =
        galaxyProjectPoint(gx, gy, galaxySafeRect(w, h), zoom, pan, bounds)

    fun projectSystem(system: StarSystem, w: Float, h: Float, zoom: Float, pan: Offset): Offset =
        projectPoint(system.x, system.y, w, h, zoom, pan)

    // [V62e-4c/V66b-1/V67c] Маршруты, поиск и колонии (remember-производные).
    val routeSearch = rememberGalaxyMapRouteSearchData(
        state = state,
        accent = accent,
        query = query,
        searchFilter = searchFilter,
        bookmarks = bookmarks,
        now = now,
        derived = derived,
    )
    val galaxyMissionRoutes = routeSearch.galaxyMissionRoutes
    val galaxyAutoRoutes = routeSearch.galaxyAutoRoutes
    val searchRows = routeSearch.searchRows
    val bookmarkRows = routeSearch.bookmarkRows
    val colonyRows = routeSearch.colonyRows
    val filteredColonies = routeSearch.filteredColonies

    val textMeasurer = rememberTextMeasurer(cacheSize = 1200)

    val tapKey = state.systems.size to state.systems.firstOrNull()?.id
    val tapZoomState = rememberUpdatedState(zoomScale)
    val tapPanState = rememberUpdatedState(panOffset)
    val activeCitadelsKey = run {
        var acc = 17
        for (i in state.pirateCitadels.indices) {
            val c = state.pirateCitadels[i]
            if (c.discoveredByPlayer && c.isActiveAt(now)) acc = acc * 31 + c.id.hashCode()
        }
        acc
    }
    val activeDiscoveredCitadels = remember(state.pirateCitadels, activeCitadelsKey) {
        if (state.pirateCitadels.isEmpty()) emptyList()
        else state.pirateCitadels.filter { it.discoveredByPlayer && it.isActiveAt(now) }
    }
    val tapCitadelsState = rememberUpdatedState(activeDiscoveredCitadels)
    val hasPulsarSystem = remember(state.systems) {
        state.systems.any { it.starClass == com.voidalliances.core.model.StarClass.PULSAR }
    }
    // [V70d] На спокойной 2D-Галактике (нет миссий/стычек/авто-маршрутов/цитаделей/пульсаров в слое)
    // и при открытой модалке (`!gesturesEnabled`) фиксируем `canvasNow`, чтобы 1-Гц тик `now`
    // не триггерил полную перерисовку 16 слоёв Canvas и `TextMeasurer`.
    val hasLiveCanvasMotion = gesturesEnabled && (
        galaxyMissionRoutes.isNotEmpty() ||
        (showActivity && !demoMode && aiSkirmishRoutes.isNotEmpty()) ||
        ((showActivity || showCosmos) && galaxyAutoRoutes.isNotEmpty()) ||
        activeDiscoveredCitadels.isNotEmpty() ||
        (showActivity && hasPulsarSystem)
    )
    val lastCanvasNow = remember { longArrayOf(now) }
    if (hasLiveCanvasMotion) {
        lastCanvasNow[0] = now
    }
    val canvasNow = lastCanvasNow[0]

    var mapRootOffsetPx by remember { mutableStateOf(Offset.Zero) }
    val prologueStatus = remember(
        state.planets,
        state.fleets,
        state.techTree,
        state.contracts.standings,
        state.player.claimedPrologueSteps,
        state.player.prologueDismissed,
        state.player.hasDispatchedFleet,
        state.balanceConfig.prologue,
    ) { PrologueTracker.status(state) }
    val prologueBannerVisible = showLabels && state.profileInitialized && prologueStatus.visible

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                mapRootOffsetPx = coords.positionInRoot()
            },
    ) {
        val maxWPx = with(density) { maxWidth.toPx() }
        val maxHPx = with(density) { maxHeight.toPx() }
        val cameraReadyState = remember { mutableStateOf(false) }

        GalaxyCameraEffects(
            maxWPx = maxWPx,
            maxHPx = maxHPx,
            safeHudScale = safeHudScale,
            maxGalaxyScale = maxGalaxyScale,
            panOffsetState = panOffsetState,
            zoomScaleState = zoomScaleState,
            cameraReadyState = cameraReadyState,
            bounds = bounds,
            homeSystemId = homeSystemId,
            systemsById = systemsById,
            currentOnCoordsChangeState = currentOnCoordsChangeState,
            actions = actions,
            density = density,
            tuner = tuner,
        )

        /** Центр безопасной области в экранных координатах. */
        fun safeCenter(w: Float, h: Float): Offset = galaxySafeCenter(w, h, safeHudScale, tuner)

        /** Целевой clamped `panOffset` для центрирования камеры на системе [system]. */
        fun targetPanForSystem(system: StarSystem, w: Float, h: Float, targetZoom: Float): Offset =
            targetPanForSystem(system, bounds, w, h, targetZoom, safeHudScale, tuner, maxGalaxyScale)

        /** Плавное центрирование камеры на системе. */
        fun centerOnSystem(system: StarSystem, targetZoom: Float, smooth: Boolean = true) {
            centerOnSystem(
                system,
                targetZoom,
                smooth,
                maxWPx,
                maxHPx,
                maxGalaxyScale,
                safeHudScale,
                tuner,
                bounds,
                zoomScaleState,
                panOffsetState,
                cameraAnimJobState,
                galaxyScope,
            )
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(tapKey, safeHudScale, maxGalaxyScale, showActivity, state.pirateCitadels.size) {
                    galaxyMapPointerHandler(
                        state = state,
                        maxGalaxyScale = maxGalaxyScale,
                        gesturesEnabledState = currentGesturesEnabledState,
                        cameraJobState = cameraAnimJobState,
                        zoomState = zoomScaleState,
                        panState = panOffsetState,
                        tapZoomState = tapZoomState,
                        tapPanState = tapPanState,
                        tapCitadelsState = tapCitadelsState,
                        onSystem = { system -> currentOnSystem(system) },
                        onCitadel = { citadel -> currentOnCitadel(citadel) },
                        onNavOpenChange = { open -> navOpen = open },
                        safeHudScale = safeHudScale,
                        tuner = tuner,
                        bounds = bounds,
                    )
                },
        ) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val zoom = zoomScale.takeIf { it.isFinite() }
                ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
            val pan = clampGalaxyPan(panOffset, w, h, zoom)
            val lodProfile = GalaxyZoomLodResolver.resolve(zoom, state.systems.size, demoMode)
            val lod = lodProfile.lod
            val margin = 48.dp.toPx()

            // Переиспользуемый примитивный коллайдер подписей (0 аллокаций в кадре).
            val labelCollider = reusableLabelCollider
            labelCollider.clear()
            val backdropLabels = reusableBackdropLabels
            backdropLabels.clear()
            // [V70a-2] Резервируем экранные прямоугольники HUD (верхний левый стек,
            // ПРОЛОГ и пилюля компаса) с запасом 4 dp, чтобы подписи звёзд не наезжали на них.
            if (showLabels) {
                val rootOffX = mapRootOffsetPx.x
                val rootOffY = mapRootOffsetPx.y
                val hudPad = 4.dp.toPx()
                val hudRect = actions?.topStartHudBoundsPx
                if (hudRect != null) {
                    labelCollider.add(
                        hudRect.left - rootOffX - hudPad, hudRect.top - rootOffY - hudPad,
                        hudRect.right - rootOffX + hudPad, hudRect.bottom - rootOffY + hudPad,
                    )
                }
                val prologueRect = actions?.prologueChipBoundsPx
                if (prologueRect != null) {
                    labelCollider.add(
                        prologueRect.left - rootOffX - hudPad, prologueRect.top - rootOffY - hudPad,
                        prologueRect.right - rootOffX + hudPad, prologueRect.bottom - rootOffY + hudPad,
                    )
                }
                val compassRect = actions?.compassBoundsPx
                if (compassRect != null) {
                    labelCollider.add(
                        compassRect.left - rootOffX - hudPad, compassRect.top - rootOffY - hudPad,
                        compassRect.right - rootOffX + hudPad, compassRect.bottom - rootOffY + hudPad,
                    )
                }
            }

            val labelPad = 4.5.dp.toPx()
            val labelPadY = 1.5.dp.toPx()
            val screenPad = 4.dp.toPx()
            // [V25-03 / V51] Единая безопасная область карты между верхним баром/вкладками и нижним доком.
            val viewRect = galaxySafeRect(w, h)
            val safeLeft = viewRect.left
            val safeTop = viewRect.top
            val safeRight = viewRect.right
            val safeBottom = viewRect.bottom

            // [V65a] Однократная проекция всех систем на текущий кадр (0 аллокаций Offset-массивов).
            val projPadX = viewRect.width * GALAXY_CLUSTER_PAD
            val projPadY = viewRect.height * GALAXY_CLUSTER_PAD
            val projSpanW = viewRect.width - 2f * projPadX
            val projSpanH = viewRect.height - 2f * projPadY
            val projCx = viewRect.left + viewRect.width * 0.5f
            val projCy = viewRect.top + viewRect.height * 0.5f
            val invSpanGx = 1.0 / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)
            val invSpanGy = 1.0 / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)
            for (i in state.systems.indices) {
                val sys = state.systems[i]
                val nx = ((sys.x - bounds[0]) * invSpanGx).coerceIn(0.0, 1.0).toFloat()
                val ny = ((sys.y - bounds[2]) * invSpanGy).coerceIn(0.0, 1.0).toFloat()
                val baseX = viewRect.left + projPadX + nx * projSpanW
                val baseY = viewRect.top + projPadY + ny * projSpanH
                sysScreenX[i] = projCx + (baseX - projCx) * zoom + pan.x
                sysScreenY[i] = projCy + (baseY - projCy) * zoom + pan.y
            }

            // Порядок слоёв строго сохранён: 0 → 1 → 2 → 4 → 4b → 5 → 6 → 7 → 7a → 7b → 8 → 8c → 9 → 10 → 11 → 12.
            drawGalaxySection0Abyss(w, h, cx, cy, pan, atmosphereCache)
            drawGalaxySection1Nebula(w, h, zoom, pan, showCosmos, lodProfile, atmosphereCache)
            drawGalaxySection2FieldStars(w, h, pan, lod, showCosmos, lodProfile, atmosphereCache)
            drawGalaxySection4SectorGrid(
                w, h, zoom, pan, viewRect, lod, showLabels, tuner,
                projPadX, projPadY, projSpanW, projSpanH, projCx, projCy,
                safeLeft, safeTop, safeRight, safeBottom, atmosphereCache, textMeasurer,
            )
            drawGalaxySection4bSystemMembranes(
                state.systems, systemTelemetryById, allianceCoveredSystemIds, systemMembraneShapes,
                sysScreenX, sysScreenY, systemColors, accent, showAlliances, lodProfile, lod,
                zoom, w, h, tuner, atmosphereCache, reusableZonePath,
            )
            drawGalaxySection5AllianceMembranes(
                showAlliances, lod, showLabels, bounds, viewRect, w, h, zoom, pan,
                allianceZones, sysScreenX, sysScreenY,
                atmosphereCache, reusableZonePath, tuner,
                safeLeft, safeTop, safeRight, safeBottom, backdropLabels,
            )
            drawGalaxySection6Hyperlanes(
                w, h, margin, lod, lodProfile, tuner, hyperlanesIndexed, state.systems,
                sysScreenX, sysScreenY, systemTelemetryById, atmosphereCache,
            )
            drawGalaxySection7MissionRoutes(
                galaxyMissionRoutes, state, w, h, zoom, pan, viewRect, bounds, showActivity,
                lod, margin, atmosphereCache, reusableShapePath, canvasNow,
                safeLeft, safeTop, safeRight, safeBottom, screenPad, labelPad, labelPadY,
                labelCollider, textMeasurer,
            )
            drawGalaxySection7aAiSkirmishes(
                showActivity, demoMode, aiSkirmishRoutes, lod, sysScreenX, sysScreenY, w, h,
                margin, reusableShapePath, aiSkirmishDashStroke, canvasNow, atmosphereCache,
                safeLeft, safeTop, safeRight, safeBottom, screenPad, labelPad, labelPadY,
                labelCollider, textMeasurer,
            )
            drawGalaxySection7bAutoRoutes(
                galaxyAutoRoutes, safeLeft, safeTop, safeRight, safeBottom,
                sysScreenX, sysScreenY, w, h, margin, canvasNow, lod, showActivity, showCosmos,
                showLabels, atmosphereCache, reusableArcPath, reusableShapePath,
                screenPad, labelPad, labelPadY, labelCollider, textMeasurer,
            )
            drawGalaxySection8Stars(
                state.systems, sysScreenX, sysScreenY, starVisuals, selectedSystemId,
                systemTelemetryById, homeSystemId, systemColors, lodProfile, lod,
                atmosphereCache, tuner, canvasNow, showActivity, zoom, w, h, reusableShapePath,
            )
            drawGalaxySection8cRadialTelemetry(
                state.systems, sysScreenX, sysScreenY, systemTelemetryById, starVisuals,
                accent, lodProfile, lod, atmosphereCache, tuner, zoom, w, h,
            )
            drawGalaxySection9WarpBeacons(
                state.systems, state.warpBeacons, lod, showActivity,
                sysScreenX, sysScreenY, w, h, reusableShapePath,
            )
            drawGalaxySection10PirateCitadels(
                state.pirateCitadels, canvasNow, w, h, zoom, pan, viewRect, bounds, lod,
                atmosphereCache, reusableShapePath, showLabels,
                safeLeft, safeTop, safeRight, safeBottom, screenPad, labelPad, labelPadY,
                labelCollider, textMeasurer,
            )
            if (showLabels) {
                drawGalaxySection11SystemLabels(
                    state.systems, sysScreenX, sysScreenY, w, h, starVisuals,
                    systemTelemetryById, homeSystemId, selectedSystemId, systemColors,
                    bookmarks, labelOrderIndices, lodProfile, lod, atmosphereCache,
                    safeLeft, safeTop, safeRight, safeBottom, screenPad, labelPad, labelPadY,
                    labelCollider, textMeasurer, reusableShapePath,
                )
                drawGalaxySection12BackdropLabels(
                    backdropLabels, safeLeft, safeTop, safeRight, safeBottom,
                    screenPad, labelPad, labelCollider, textMeasurer,
                    zoom = zoom,
                    starScreenX = sysScreenX,
                    starScreenY = sysScreenY,
                    starHaloPx = starHaloPx,
                )
            }
        }

        // [HUD v2.1] Органы карты (`ДОМ`, поиск, закладки) переехали в `HudOverlay`
        // экрана «Галактика». Карта отдаёт им те же действия, что были у своих кнопок.
        SideEffect {
            if (actions != null) {
                actions.cycleHomeAction = {
                    // [V63g] Кнопка `ДОМ`: если SOL смещена от центра — плавно
                    // центрируем карту на SOL; если SOL уже в центре (в допуске) —
                    // повторное нажатие открывает домашнюю систему SOL.
                    val targetHome = homeSystemId?.let { systemsById[it] }
                        ?: homeTargets.firstOrNull()?.let { systemsById[it] }
                    if (targetHome != null && maxWPx > 1f && maxHPx > 1f) {
                        val safeZoom = zoomScale.takeIf { it.isFinite() }
                            ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
                        val safePan = clampGalaxyPan(panOffset, maxWPx, maxHPx, safeZoom)
                        val homeScreen = projectSystem(targetHome, maxWPx, maxHPx, safeZoom, safePan)
                        val viewCenter = safeCenter(maxWPx, maxHPx)
                        val centerTolerancePx = with(density) { 28.dp.toPx() }
                        val clampedPanTolerancePx = with(density) { 14.dp.toPx() }
                        val homeTargetZoom = 1.35f.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale)
                        val homeTargetPan = targetPanForSystem(targetHome, maxWPx, maxHPx, homeTargetZoom)
                        val centeredOnScreen = hypot(
                            homeScreen.x - viewCenter.x,
                            homeScreen.y - viewCenter.y,
                        ) <= centerTolerancePx
                        val atClampedHomeTarget = hypot(
                            safePan.x - homeTargetPan.x,
                            safePan.y - homeTargetPan.y,
                        ) <= clampedPanTolerancePx &&
                            kotlin.math.abs(safeZoom - homeTargetZoom) <= 0.08f
                        if (centeredOnScreen || atClampedHomeTarget) {
                            cameraAnimJob?.cancel()
                            navOpen = false
                            currentOnSystem(targetHome)
                        } else {
                            centerOnSystem(targetHome, homeTargetZoom, smooth = true)
                        }
                    }
                }
                actions.openSearchAction = {
                    navOpen = !(navOpen && navTab == GalaxyNavTab.SEARCH)
                    navTab = GalaxyNavTab.SEARCH
                    // Старый запрос не должен встречать игрока пустым списком.
                    query = ""
                }
                actions.openBookmarksAction = {
                    navTab = GalaxyNavTab.BOOKMARKS
                    navOpen = true
                }
                actions.openColoniesAction = {
                    // Повторное нажатие закрывает панель, как и у поиска.
                    navOpen = !(navOpen && navTab == GalaxyNavTab.COLONIES)
                    navTab = GalaxyNavTab.COLONIES
                    query = ""
                }
            }
        }

        GalaxyMapCompassOverlay(
            state = state,
            accent = accent,
            selectedSystemId = selectedSystemId,
            homeSystemId = homeSystemId,
            systemsById = systemsById,
            galaxyAutoRoutes = galaxyAutoRoutes,
            zoomScale = zoomScale,
            panOffset = panOffset,
            maxWPx = maxWPx,
            maxHPx = maxHPx,
            maxGalaxyScale = maxGalaxyScale,
            safeHudScale = safeHudScale,
            tuner = tuner,
            density = density,
            bounds = bounds,
            actions = actions,
            mapRootOffsetPx = mapRootOffsetPx,
            showLabels = showLabels,
            showCosmos = showCosmos,
            showAlliances = showAlliances,
            showActivity = showActivity,
            prologueBannerVisible = prologueBannerVisible,
            now = now,
            compassArrowPath = compassArrowPath,
            onCenterSystem = { system, targetZoom -> centerOnSystem(system, targetZoom) },
        )

        GalaxyMapNavPanelOverlay(
            navOpen = navOpen,
            navTab = navTab,
            query = query,
            searchFilter = searchFilter,
            searchRows = searchRows,
            bookmarkRows = bookmarkRows,
            filteredColonies = filteredColonies,
            hasAnyColonies = colonyRows.isNotEmpty(),
            bookmarks = bookmarks,
            accent = accent,
            maxHPx = maxHPx,
            density = density,
            onNavTabChange = { navTab = it },
            onQueryChange = { query = it },
            onFilterChange = { searchFilter = it },
            onToggleBookmark = { id ->
                bookmarks = if (id in bookmarks) bookmarks - id else bookmarks + id
            },
            onSelectSystem = { system ->
                centerOnSystem(system, 1.6f)
                navOpen = false
            },
            onClose = { navOpen = false },
        )

        if (showHeaderLabel) {
            Box(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 44.dp)) {
                VisorText(
                    "ГАЛАКТИКА · ${state.systems.size} СИСТЕМ · ${String.format(Locale.US, "×%.2f", zoomScale)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        }

        GalaxyMapDemoOverlay(
            state = state,
            demoMode = demoMode,
            demoTotal = demoTotal,
            zoomScale = zoomScale,
            panOffset = panOffset,
            maxWPx = maxWPx,
            maxHPx = maxHPx,
            demoFpsState = demoFpsState,
            safeHudScale = safeHudScale,
            tuner = tuner,
            bounds = bounds,
            active = gesturesEnabled,
        )
    }
}

@Preview(name = "Карта галактики 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewGalaxyMap800x360() {
    val now = 1_700_000_090_000L
    val player = PlayerProfile(id = "p1", nickname = "Капитан", faction = Faction.AEGIS)
    val rival = PlayerProfile(id = "p2", nickname = "Соперник", faction = Faction.XYLAR)
    val systems = listOf(
        StarSystem("s1", "Helios", -24.0, -8.0),
        StarSystem("s2", "Vega Port", -18.0, 4.0),
        StarSystem("s3", "Xylar", -10.0, -14.0),
        StarSystem("s4", "Tarsis", -4.0, 2.0),
        StarSystem("s5", "Nyx Gate", 6.0, -10.0),
        StarSystem("s6", "Orion Spur", 12.0, 6.0),
        StarSystem("s7", "Cinder", 20.0, -4.0),
        StarSystem("s8", "Halcyon", 26.0, 10.0),
        StarSystem("s9", "Rift", 2.0, 14.0),
        StarSystem("s10", "Дальний", -20.0, 16.0),
    )
    val planets = listOf(
        Planet("pl1", "s1", "p1", "Helios Prime", Biome.TERRAN, capitalFaction = Faction.AEGIS),
        Planet("pl2", "s2", "p1", "Vega Port", Biome.ICE),
        Planet("pl3", "s6", "p2", "Orion Spur", Biome.DESERT),
    )
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        GalaxyMapLayer(
            state = GameState(player = player, systems = systems, planets = planets, otherPlayers = listOf(rival)),
            accent = VisorColors.AccentPrimary,
            now = now,
            modifier = Modifier.fillMaxSize(),
        )
    }
}