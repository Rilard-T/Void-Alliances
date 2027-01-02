package com.voidalliances.app.ui

import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.StarSystem
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CoroutineScope
import com.voidalliances.app.ui.hud.HudTunerConfig

internal fun galaxySafeRect(
    w: Float,
    h: Float,
    safeHudScale: Float,
    tuner: HudTunerConfig,
): Rect {
    if (w <= 1f || h <= 1f) return Rect(0f, 0f, w.coerceAtLeast(1f), h.coerceAtLeast(1f))
    val hudPx = (h / 640f) * safeHudScale
    val topHudDp = (tuner.topMarginDp +
        maxOf(tuner.topBarHeightDp, tuner.resTrapezoidHeightDp, tuner.topButtonsSizeDp) +
        38f + (tuner.galaxyTabsTopOffsetDp + tuner.galaxyTabsOffsetY).coerceAtLeast(0f))
        .coerceIn(72f, 220f)
    val bottomHudDp = (tuner.bottomMarginDp +
        maxOf(tuner.dockHeightDp, tuner.dockOrbSizeDp + 24f) + 12f)
        .coerceIn(68f, 220f)
    val sidePx = (tuner.safeLeftDp.coerceAtLeast(GALAXY_SAFE_SIDE_DP.toFloat()) * hudPx)
        .coerceAtMost(w * 0.16f)
    val left = sidePx
    val right = (w - sidePx).coerceAtLeast(left + 1f)
    val top = (topHudDp * hudPx).coerceIn(0f, h * 0.38f)
    val bottom = (h - bottomHudDp * hudPx).coerceIn(top + 1f, h)
    return Rect(left, top, right, bottom)
}

internal fun clampGalaxyPan(
    rawPan: Offset,
    w: Float,
    h: Float,
    zoom: Float,
    safeHudScale: Float,
    tuner: HudTunerConfig,
    maxGalaxyScale: Float,
): Offset {
    if (w <= 1f || h <= 1f || !rawPan.x.isFinite() || !rawPan.y.isFinite()) return Offset.Zero
    val view = galaxySafeRect(w, h, safeHudScale, tuner)
    val (maxPanX, maxPanY) = galaxyPanLimits(view.width, view.height, zoom, maxGalaxyScale)
    return Offset(
        x = rawPan.x.coerceIn(-maxPanX, maxPanX),
        y = rawPan.y.coerceIn(-maxPanY, maxPanY),
    )
}

internal fun galaxyProjectPoint(
    gx: Double,
    gy: Double,
    view: Rect,
    zoom: Float,
    pan: Offset,
    bounds: DoubleArray,
): Offset {
    val nx = ((gx - bounds[0]) / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
    val ny = ((gy - bounds[2]) / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
    val padX = view.width * GALAXY_CLUSTER_PAD
    val padY = view.height * GALAXY_CLUSTER_PAD
    val baseX = view.left + padX + nx.toFloat() * (view.width - 2f * padX)
    val baseY = view.top + padY + ny.toFloat() * (view.height - 2f * padY)
    val cx = view.left + view.width * 0.5f
    val cy = view.top + view.height * 0.5f
    return Offset(
        x = cx + (baseX - cx) * zoom + pan.x,
        y = cy + (baseY - cy) * zoom + pan.y,
    )
}

internal fun projectPoint(
    gx: Double,
    gy: Double,
    w: Float,
    h: Float,
    zoom: Float,
    pan: Offset,
    bounds: DoubleArray,
    safeHudScale: Float,
    tuner: HudTunerConfig,
): Offset = galaxyProjectPoint(gx, gy, galaxySafeRect(w, h, safeHudScale, tuner), zoom, pan, bounds)

internal fun projectSystem(
    system: StarSystem,
    w: Float,
    h: Float,
    zoom: Float,
    pan: Offset,
    bounds: DoubleArray,
    safeHudScale: Float,
    tuner: HudTunerConfig,
): Offset = projectPoint(system.x, system.y, w, h, zoom, pan, bounds, safeHudScale, tuner)

internal fun galaxySafeCenter(
    w: Float,
    h: Float,
    safeHudScale: Float,
    tuner: HudTunerConfig,
): Offset {
    val view = galaxySafeRect(w, h, safeHudScale, tuner)
    return Offset(view.left + view.width * 0.5f, view.top + view.height * 0.5f)
}

internal fun targetPanForSystem(
    system: StarSystem,
    bounds: DoubleArray,
    w: Float,
    h: Float,
    targetZoom: Float,
    safeHudScale: Float,
    tuner: HudTunerConfig,
    maxGalaxyScale: Float,
): Offset {
    val nx = ((system.x - bounds[0]) / (bounds[1] - bounds[0]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
    val ny = ((system.y - bounds[2]) / (bounds[3] - bounds[2]).coerceAtLeast(1e-3)).coerceIn(0.0, 1.0)
    val view = galaxySafeRect(w, h, safeHudScale, tuner)
    val padX = view.width * GALAXY_CLUSTER_PAD
    val padY = view.height * GALAXY_CLUSTER_PAD
    val baseX = view.left + padX + nx.toFloat() * (view.width - 2f * padX)
    val baseY = view.top + padY + ny.toFloat() * (view.height - 2f * padY)
    val cx = view.left + view.width * 0.5f
    val cy = view.top + view.height * 0.5f
    // [V55] Точная формула центрирования: `cx + (baseX - cx) * z + pan.x == cx`
    // => `pan.x = -(baseX - cx) * z`, затем кламп в допустимых границах.
    return clampGalaxyPan(
        Offset(
            x = -(baseX - cx) * targetZoom,
            y = -(baseY - cy) * targetZoom,
        ),
        w,
        h,
        targetZoom,
        safeHudScale,
        tuner,
        maxGalaxyScale,
    )
}

internal fun centerOnSystem(
    system: StarSystem,
    targetZoom: Float,
    smooth: Boolean,
    maxWPx: Float,
    maxHPx: Float,
    maxGalaxyScale: Float,
    safeHudScale: Float,
    tuner: HudTunerConfig,
    bounds: DoubleArray,
    zoomScaleState: MutableState<Float>,
    panOffsetState: MutableState<Offset>,
    cameraAnimJobState: MutableState<Job?>,
    galaxyScope: CoroutineScope,
) {
    if (maxWPx <= 1f || maxHPx <= 1f) return
    val w = maxWPx
    val h = maxHPx
    val safeTargetZoom = targetZoom.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale)
    val targetPan = targetPanForSystem(system, bounds, w, h, safeTargetZoom, safeHudScale, tuner, maxGalaxyScale)
    cameraAnimJobState.value?.cancel()
    if (!smooth) {
        zoomScaleState.value = safeTargetZoom
        panOffsetState.value = targetPan
        return
    }
    val startZoom = zoomScaleState.value.takeIf { it.isFinite() }
        ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
    val startPan = clampGalaxyPan(panOffsetState.value, w, h, startZoom, safeHudScale, tuner, maxGalaxyScale)
    cameraAnimJobState.value = galaxyScope.launch {
        animate(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260),
        ) { t, _ ->
            val z = startZoom + (safeTargetZoom - startZoom) * t
            zoomScaleState.value = z
            panOffsetState.value = clampGalaxyPan(
                Offset(
                    x = startPan.x + (targetPan.x - startPan.x) * t,
                    y = startPan.y + (targetPan.y - startPan.y) * t,
                ),
                w,
                h,
                z,
                safeHudScale,
                tuner,
                maxGalaxyScale,
            )
        }
    }
}

@Composable
internal fun GalaxyCameraEffects(
    maxWPx: Float,
    maxHPx: Float,
    safeHudScale: Float,
    maxGalaxyScale: Float,
    panOffsetState: MutableState<Offset>,
    zoomScaleState: MutableState<Float>,
    cameraReadyState: MutableState<Boolean>,
    bounds: DoubleArray,
    homeSystemId: String?,
    systemsById: Map<String, StarSystem>,
    currentOnCoordsChangeState: State<((gx: Double, gy: Double, zoom: Float) -> Unit)?>,
    actions: GalaxyMapActions?,
    density: Density,
    tuner: HudTunerConfig,
) {
    // [V55] Не сбрасываем `panOffset` и `zoomScale` при открытии/закрытии
    // модалок (`ECHO`, `ИМПЕРИЯ`, `TUNER`) и переключении вкладок — только
    // мягко клампим текущую камеру.
    LaunchedEffect(maxWPx, maxHPx, safeHudScale, maxGalaxyScale) {
        if (maxWPx <= 1f || maxHPx <= 1f) return@LaunchedEffect
        val safeZoom = zoomScaleState.value.takeIf { it.isFinite() }
            ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
        if (safeZoom != zoomScaleState.value) zoomScaleState.value = safeZoom
        val clamped = clampGalaxyPan(panOffsetState.value, maxWPx, maxHPx, safeZoom, safeHudScale, tuner, maxGalaxyScale)
        if (clamped != panOffsetState.value) panOffsetState.value = clamped
        cameraReadyState.value = true
    }

    LaunchedEffect(
        panOffsetState.value,
        zoomScaleState.value,
        bounds,
        maxWPx,
        maxHPx,
        cameraReadyState.value,
        safeHudScale,
        maxGalaxyScale,
        homeSystemId,
    ) {
        if (cameraReadyState.value && maxWPx > 1f && maxHPx > 1f) {
            val safeZoom = zoomScaleState.value.takeIf { it.isFinite() }
                ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
            val safePan = clampGalaxyPan(panOffsetState.value, maxWPx, maxHPx, safeZoom, safeHudScale, tuner, maxGalaxyScale)
            val view = galaxySafeRect(maxWPx, maxHPx, safeHudScale, tuner)
            val cx = view.left + view.width * 0.5f
            val cy = view.top + view.height * 0.5f
            val baseX = cx - safePan.x / safeZoom
            val baseY = cy - safePan.y / safeZoom
            val padX = view.width * GALAXY_CLUSTER_PAD
            val padY = view.height * GALAXY_CLUSTER_PAD
            val nx = ((baseX - (view.left + padX)) / (view.width - 2f * padX).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val ny = ((baseY - (view.top + padY)) / (view.height - 2f * padY).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val gx = bounds[0] + nx * (bounds[1] - bounds[0])
            val gy = bounds[2] + ny * (bounds[3] - bounds[2])
            currentOnCoordsChangeState.value?.invoke(gx, gy, safeZoom)

            // [V64e] Обновляем угол стрелки кнопки `ДОМ` относительно безопасного центра экрана.
            val homeSys = homeSystemId?.let { systemsById[it] }
            val rawDeg = if (homeSys != null) {
                val homeScreen = projectSystem(homeSys, maxWPx, maxHPx, safeZoom, safePan, bounds, safeHudScale, tuner)
                val tolPx = with(density) { 28.dp.toPx() }
                galaxyHomeDirectionDeg(
                    dx = homeScreen.x - cx,
                    dy = homeScreen.y - cy,
                    centerTolerancePx = tolPx,
                )
            } else {
                null
            }
            val quantizedDeg = rawDeg?.roundToInt()?.toFloat()
            if (actions != null && actions.homeDirectionDeg != quantizedDeg) {
                actions.homeDirectionDeg = quantizedDeg
            }
        }
    }
}

@Composable
internal fun rememberGalaxyMapRouteSearchData(
    state: GameState,
    accent: Color,
    query: String,
    searchFilter: GalaxySearchFilter,
    bookmarks: List<String>,
    now: Long,
    derived: GalaxyMapDerivedData,
): GalaxyMapRouteSearchData {
    val systemsById = derived.systemsById
    val systemIndexById = derived.systemIndexById
    val planetsBySystem = derived.planetsBySystem
    val anomaliesBySystem = derived.anomaliesBySystem
    val ownSystemIds = derived.ownSystemIds
    val allianceTagBySystem = derived.allianceTagBySystem
    val allianceColorBySystem = derived.allianceColorBySystem
    val galaxyMissionRoutes = remember(
        state.fleets,
        state.planets,
        state.systems,
        state.pirateCitadels,
        state.player.id,
    ) {
        state.fleets.mapNotNull { mission ->
            if (mission.ownerId != state.player.id) return@mapNotNull null
            val originPlanet = state.planet(mission.originPlanetId) ?: return@mapNotNull null
            val originSys = state.system(originPlanet.systemId) ?: return@mapNotNull null
            val citadel = mission.targetCitadelId?.let { id ->
                state.pirateCitadels.firstOrNull { it.id == id }
            }
            val targetGx: Double
            val targetGy: Double
            if (citadel != null) {
                targetGx = citadel.gx
                targetGy = citadel.gy
            } else {
                val targetSysId = mission.targetPlanetId?.let { state.planet(it)?.systemId }
                    ?: mission.targetAnomalyId?.let { state.anomaly(it)?.systemId }
                    ?: mission.targetSystemId
                val targetSys = targetSysId?.let { state.system(it) } ?: return@mapNotNull null
                if (targetSys.id == originSys.id) return@mapNotNull null
                targetGx = targetSys.x
                targetGy = targetSys.y
            }
            val returning = mission.status == MissionStatus.RETURNING
            val startGx = if (returning) targetGx else originSys.x
            val startGy = if (returning) targetGy else originSys.y
            val endGx = if (returning) originSys.x else targetGx
            val endGy = if (returning) originSys.y else targetGy
            GalaxyMissionRoute(
                mission = mission,
                startGx = startGx,
                startGy = startGy,
                endGx = endGx,
                endGy = endGy,
                citadelTarget = citadel != null || mission.targetCitadelId != null,
            )
        }
    }

    // [V66b-1] Межзвёздные авто-маршруты снабжения (A → B, A ↔ B и на паузе).
    val galaxyAutoRoutes = remember(state.player.cargoAutoRoutes, state.planets, systemsById, systemIndexById) {
        buildGalaxyAutoRouteEdges(
            routes = state.player.cargoAutoRoutes,
            planets = state.planets,
            systemsById = systemsById,
            systemIndexById = systemIndexById,
        )
    }

    // [V70d] Монотонный ключ активных аномалий: списки поиска/закладок перестраиваются
    // только при реальном появлении или истечении аномалии, а не по таймеру.
    val activeAnomaliesKey = run {
        var acc = 17
        for (i in state.anomalies.indices) {
            val a = state.anomalies[i]
            if (a.isActiveAt(now)) acc = acc * 31 + a.id.hashCode()
        }
        acc
    }
    val searchRows = remember(
        query,
        searchFilter,
        state.systems,
        planetsBySystem,
        anomaliesBySystem,
        ownSystemIds,
        allianceTagBySystem,
        allianceColorBySystem,
        activeAnomaliesKey,
        accent,
    ) {
        filterGalaxySearchRows(
            systems = state.systems,
            planetsBySystem = planetsBySystem,
            anomaliesBySystem = anomaliesBySystem,
            ownSystemIds = ownSystemIds,
            allianceTagBySystem = allianceTagBySystem,
            allianceColorBySystem = allianceColorBySystem,
            nowMs = now,
            query = query,
            filter = searchFilter,
            accent = accent,
        )
    }
    val bookmarkRows = remember(
        bookmarks,
        systemsById,
        planetsBySystem,
        anomaliesBySystem,
        ownSystemIds,
        allianceTagBySystem,
        allianceColorBySystem,
        activeAnomaliesKey,
        accent,
    ) {
        val list = bookmarks.mapNotNull { systemsById[it] }
        filterGalaxySearchRows(
            systems = list,
            planetsBySystem = planetsBySystem,
            anomaliesBySystem = anomaliesBySystem,
            ownSystemIds = ownSystemIds,
            allianceTagBySystem = allianceTagBySystem,
            allianceColorBySystem = allianceColorBySystem,
            nowMs = now,
            query = "",
            filter = GalaxySearchFilter.ALL,
            accent = accent,
        )
    }
    // [V27-12] Свои колонии для панели «Колонии / Поиск»: планета + её система.
    // Пары сортируются по названию системы, затем по планете, чтобы список
    // не переставлялся между кадрами.
    val colonyRows = remember(state.planets, state.player.id, systemsById) {
        state.planets
            .filter { it.ownerId == state.player.id }
            .mapNotNull { planet -> systemsById[planet.systemId]?.let { planet to it } }
            .sortedWith(compareBy({ it.second.name.lowercase(Locale.US) }, { it.first.name.lowercase(Locale.US) }))
    }
    val filteredColonies = remember(query, colonyRows) {
        val text = query.trim()
        if (text.isEmpty()) {
            colonyRows
        } else {
            colonyRows.filter { (planet, system) ->
                system.name.contains(text, ignoreCase = true) ||
                    planet.name.contains(text, ignoreCase = true)
            }
        }
    }
    return GalaxyMapRouteSearchData(
        galaxyMissionRoutes = galaxyMissionRoutes,
        galaxyAutoRoutes = galaxyAutoRoutes,
        searchRows = searchRows,
        bookmarkRows = bookmarkRows,
        colonyRows = colonyRows,
        filteredColonies = filteredColonies,
    )
}
internal class GalaxyMapRouteSearchData(
    val galaxyMissionRoutes: List<GalaxyMissionRoute>,
    val galaxyAutoRoutes: List<GalaxyAutoRouteEdge>,
    val searchRows: List<GalaxySearchSystemRow>,
    val bookmarkRows: List<GalaxySearchSystemRow>,
    val colonyRows: List<Pair<Planet, StarSystem>>,
    val filteredColonies: List<Pair<Planet, StarSystem>>,
)