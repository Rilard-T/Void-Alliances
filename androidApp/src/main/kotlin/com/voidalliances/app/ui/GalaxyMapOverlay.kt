package com.voidalliances.app.ui

import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.StarSystem
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.hypot
import androidx.compose.runtime.MutableState
import androidx.compose.ui.unit.Density
import com.voidalliances.app.ui.hud.HudTunerConfig

// [V64e/V64i] Компас карты Галактики и кнопка `ДОМ` (переход к выбранной системе / SOL).
@Composable
internal fun GalaxyMapCompassOverlay(
    state: GameState,
    accent: Color,
    selectedSystemId: String?,
    homeSystemId: String?,
    systemsById: Map<String, StarSystem>,
    galaxyAutoRoutes: List<GalaxyAutoRouteEdge>,
    zoomScale: Float,
    panOffset: Offset,
    maxWPx: Float,
    maxHPx: Float,
    maxGalaxyScale: Float,
    safeHudScale: Float,
    tuner: HudTunerConfig,
    density: Density,
    bounds: DoubleArray,
    actions: GalaxyMapActions?,
    mapRootOffsetPx: Offset,
    showLabels: Boolean,
    showCosmos: Boolean,
    showAlliances: Boolean,
    showActivity: Boolean,
    prologueBannerVisible: Boolean,
    now: Long,
    compassArrowPath: Path,
    onCenterSystem: (StarSystem, Float) -> Unit,
) {
    fun projectSystemLocal(system: StarSystem, w: Float, h: Float, zoom: Float, pan: Offset): Offset =
        projectSystem(system, w, h, zoom, pan, bounds, safeHudScale, tuner)
    fun clampPanLocal(rawPan: Offset, w: Float, h: Float, zoom: Float): Offset =
        clampGalaxyPan(rawPan, w, h, zoom, safeHudScale, tuner, maxGalaxyScale)
    fun galaxySafeRectLocal(w: Float, h: Float): Rect = galaxySafeRect(w, h, safeHudScale, tuner)
    fun safeCenterLocal(w: Float, h: Float): Offset = galaxySafeCenter(w, h, safeHudScale, tuner)
    // --- Компас: стрелка к выбранной системе / SOL у края экрана с безопасными отступами ---
    val selectedSysObj = selectedSystemId?.let { systemsById[it] }
    val homeSystem = homeSystemId?.let { systemsById[it] }
    if ((selectedSysObj != null || homeSystem != null) && maxWPx > 1f && maxHPx > 1f) {
        val compassZoom = zoomScale.takeIf { it.isFinite() }
            ?.coerceIn(GALAXY_MIN_SCALE, maxGalaxyScale) ?: 1f
        val compassPan = clampPanLocal(panOffset, maxWPx, maxHPx, compassZoom)
        val compassTarget: StarSystem? = when {
            selectedSysObj != null -> {
                val selScreen = projectSystemLocal(selectedSysObj, maxWPx, maxHPx, compassZoom, compassPan)
                if (selScreen.x !in 0f..maxWPx || selScreen.y !in 0f..maxHPx) {
                    selectedSysObj
                } else {
                    homeSystem?.takeIf { hs ->
                        val hsScreen = projectSystemLocal(hs, maxWPx, maxHPx, compassZoom, compassPan)
                        hsScreen.x !in 0f..maxWPx || hsScreen.y !in 0f..maxHPx
                    }
                }
            }
            else -> homeSystem?.takeIf { hs ->
                val hsScreen = projectSystemLocal(hs, maxWPx, maxHPx, compassZoom, compassPan)
                hsScreen.x !in 0f..maxWPx || hsScreen.y !in 0f..maxHPx
            }
        }
        if (compassTarget != null) {
            val targetScreen = projectSystemLocal(compassTarget, maxWPx, maxHPx, compassZoom, compassPan)
            val viewRect = galaxySafeRectLocal(maxWPx, maxHPx)
            val safeCenterPoint = safeCenterLocal(maxWPx, maxHPx)
            val centerX = safeCenterPoint.x
            val centerY = safeCenterPoint.y
            val dx = targetScreen.x - centerX
            val dy = targetScreen.y - centerY

            val halfPillWPx = with(density) { 42.dp.toPx() }
            val halfPillHPx = with(density) { 12.dp.toPx() }
            val clearancePx = with(density) { 10.dp.toPx() }
            val rampPx = with(density) { 32.dp.toPx() }
            val hudPx = (maxHPx / 640f) * safeHudScale
            val topBarBottomPx = ((tuner.topMarginDp +
                maxOf(tuner.topBarHeightDp, tuner.resTrapezoidHeightDp, tuner.topButtonsSizeDp) + 10f) * hudPx)
                .coerceIn(0f, viewRect.top)
            val minEdgeX = maxOf(viewRect.left + halfPillWPx + with(density) { 4.dp.toPx() }, with(density) { 54.dp.toPx() })
            val maxEdgeX = minOf(viewRect.right - halfPillWPx - with(density) { 4.dp.toPx() }, maxWPx - with(density) { 54.dp.toPx() })
            val minEdgeY = maxOf(topBarBottomPx + halfPillHPx + with(density) { 6.dp.toPx() }, with(density) { 34.dp.toPx() })
            val maxEdgeY = minOf(viewRect.bottom - halfPillHPx - with(density) { 8.dp.toPx() }, maxHPx - with(density) { 52.dp.toPx() })

            val measuredTopStart = actions?.topStartHudBoundsPx
                ?.takeIf { it.width > 1f && it.height > 1f }
                ?.translate(-mapRootOffsetPx.x, -mapRootOffsetPx.y)
            val measuredPrologue = actions?.prologueChipBoundsPx
                ?.takeIf { it.width > 1f && it.height > 1f }
                ?.translate(-mapRootOffsetPx.x, -mapRootOffsetPx.y)

            val estimatedObstacle: Rect? = if (showLabels) {
                var stackBottomHudDp = (tuner.topMarginDp +
                    maxOf(tuner.topBarHeightDp, tuner.resTrapezoidHeightDp, tuner.topButtonsSizeDp) + 8f) +
                    30f + (tuner.galaxyTabsTopOffsetDp + tuner.galaxyTabsOffsetY).coerceAtLeast(0f)
                val hasControlled = state.planets.any { it.ownerId == state.player.id || isRealFactionPlanet(it) }
                if (showAlliances || showActivity) {
                    stackBottomHudDp += 48f
                } else if (showCosmos && hasControlled) {
                    stackBottomHudDp += 32f
                }
                val hasCitadelOrCargoChip = galaxyAutoRoutes.isNotEmpty() ||
                    state.pirateCitadels.any { it.discoveredByPlayer && it.isActiveAt(now) }
                if (hasCitadelOrCargoChip) stackBottomHudDp += 34f
                if (state.activeRaids.any { it.arrivesAt > now }) stackBottomHudDp += 34f
                if (prologueBannerVisible) {
                    val prologueTune = tuner.prologueChip
                    val chipH = maxOf(prologueTune.height, 40f) * prologueTune.scale.coerceIn(0.40f, 2.00f)
                    stackBottomHudDp += 8f + chipH + prologueTune.offsetY.coerceAtLeast(0f)
                }
                val estRightHudDp = 24f + (if (prologueBannerVisible) 276f else 244f) +
                    (if (prologueBannerVisible) tuner.prologueChip.offsetX.coerceAtLeast(0f) else 0f)
                Rect(
                    left = 0f,
                    top = 0f,
                    right = (estRightHudDp * hudPx).coerceAtMost(maxWPx * 0.48f),
                    bottom = (stackBottomHudDp * hudPx).coerceAtMost(maxEdgeY - halfPillHPx),
                )
            } else {
                null
            }

            val topLeftObstacle: Rect? = when {
                measuredTopStart != null || measuredPrologue != null -> {
                    val fallbackRight = if (prologueBannerVisible && measuredPrologue == null) {
                        estimatedObstacle?.right ?: 0f
                    } else {
                        0f
                    }
                    val fallbackBottom = if (prologueBannerVisible && measuredPrologue == null) {
                        estimatedObstacle?.bottom ?: 0f
                    } else {
                        0f
                    }
                    val right = maxOf(
                        measuredTopStart?.right ?: 0f,
                        measuredPrologue?.right ?: 0f,
                        fallbackRight,
                    ).coerceAtMost(maxWPx * 0.48f)
                    val bottom = maxOf(
                        measuredTopStart?.bottom ?: 0f,
                        measuredPrologue?.bottom ?: 0f,
                        fallbackBottom,
                    ).coerceAtMost((maxEdgeY - halfPillHPx).coerceAtLeast(minEdgeY))
                    if (right > 1f && bottom > 1f) Rect(0f, 0f, right, bottom) else null
                }
                else -> estimatedObstacle
            }
            // Верхний правый блок (6 кнопок HUD) и нижний док (`ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`).
            val topRightObstacle = Rect(
                left = (maxWPx - 240f * hudPx).coerceAtLeast(maxWPx * 0.58f),
                top = 0f,
                right = maxWPx,
                bottom = topBarBottomPx,
            )
            val bottomCenterObstacle = Rect(
                left = (maxWPx * 0.22f),
                top = viewRect.bottom,
                right = (maxWPx * 0.78f),
                bottom = maxHPx,
            )

            val compassCenterPx = resolveGalaxyCompassCenterSafePx(
                centerX = centerX,
                centerY = centerY,
                dx = dx,
                dy = dy,
                minX = minEdgeX,
                maxX = maxEdgeX,
                minY = minEdgeY,
                maxY = maxEdgeY,
                halfPillWPx = halfPillWPx,
                halfPillHPx = halfPillHPx,
                clearancePx = clearancePx,
                rampPx = rampPx,
                topLeftObstacle = topLeftObstacle,
                topRightObstacle = topRightObstacle,
                bottomCenterObstacle = bottomCenterObstacle,
            )
            val angleDeg = galaxyHomeDirectionDeg(
                dx = targetScreen.x - compassCenterPx.x,
                dy = targetScreen.y - compassCenterPx.y,
                centerTolerancePx = 0f,
            ) ?: galaxyHomeDirectionDeg(dx, dy, centerTolerancePx = 0f) ?: 0f
            val edgeX = with(density) { compassCenterPx.x.toDp() }
            val edgeY = with(density) { compassCenterPx.y.toDp() }

            // Дистанция от центра обзора до цели в координатах галактики.
            val viewBaseX = centerX - compassPan.x / compassZoom
            val viewBaseY = centerY - compassPan.y / compassZoom
            val padX = viewRect.width * GALAXY_CLUSTER_PAD
            val padY = viewRect.height * GALAXY_CLUSTER_PAD
            val nx = ((viewBaseX - (viewRect.left + padX)) /
                (viewRect.width - 2f * padX).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val ny = ((viewBaseY - (viewRect.top + padY)) /
                (viewRect.height - 2f * padY).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val viewGx = bounds[0] + nx * (bounds[1] - bounds[0])
            val viewGy = bounds[2] + ny * (bounds[3] - bounds[2])
            val distance = hypot(compassTarget.x - viewGx, compassTarget.y - viewGy)

            DisposableEffect(actions) {
                onDispose { actions?.compassBoundsPx = null }
            }
            Box(
                modifier = Modifier
                    .offset(x = edgeX - 42.dp, y = edgeY - 11.dp)
                    .width(84.dp)
                    .onGloballyPositioned { coords ->
                        actions?.compassBoundsPx = coords.boundsInRoot()
                    },
            ) {
                VisorPressableBox(
                    onClick = { onCenterSystem(compassTarget, 1.35f) },
                    accent = accent,
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Canvas(
                            Modifier
                                .size(9.dp)
                                .graphicsLayer { rotationZ = angleDeg },
                        ) {
                            compassArrowPath.reset()
                            compassArrowPath.moveTo(size.width, size.height / 2f)
                            compassArrowPath.lineTo(0f, 0f)
                            compassArrowPath.lineTo(0f, size.height)
                            compassArrowPath.close()
                            drawPath(compassArrowPath, color = accent)
                        }
                        VisorText(
                            " ${String.format(Locale.US, "%.1f", distance)} св.г",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

// [V66b-1] Панель навигации: поиск с фильтрами, колонии и закладки (`GalaxySearchFilter.kt`).
@Composable
internal fun BoxScope.GalaxyMapNavPanelOverlay(
    navOpen: Boolean,
    navTab: GalaxyNavTab,
    query: String,
    searchFilter: GalaxySearchFilter,
    searchRows: List<GalaxySearchSystemRow>,
    bookmarkRows: List<GalaxySearchSystemRow>,
    filteredColonies: List<Pair<Planet, StarSystem>>,
    hasAnyColonies: Boolean,
    bookmarks: List<String>,
    accent: Color,
    maxHPx: Float,
    density: Density,
    onNavTabChange: (GalaxyNavTab) -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterChange: (GalaxySearchFilter) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onSelectSystem: (StarSystem) -> Unit,
    onClose: () -> Unit,
) {
    if (navOpen) {
            val navStartPad = with(density) { (maxHPx * 0.135f).toDp() }.coerceIn(56.dp, 68.dp)
            GalaxyNavSearchPanel(
                navTab = navTab,
                onNavTabChange = onNavTabChange,
                query = query,
                onQueryChange = onQueryChange,
                activeFilter = searchFilter,
                onFilterChange = onFilterChange,
                searchRows = searchRows,
                bookmarkRows = bookmarkRows,
                filteredColonies = filteredColonies,
                hasAnyColonies = hasAnyColonies,
                bookmarks = bookmarks,
                onToggleBookmark = onToggleBookmark,
                onSelectSystem = onSelectSystem,
                onClose = onClose,
                accent = accent,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = navStartPad, top = 112.dp, bottom = 74.dp),
            )
    }
}

// [V24-20] Телеметрия демо-галактики: FPS и число видимых систем.
@Composable
internal fun BoxScope.GalaxyMapDemoOverlay(
    state: GameState,
    demoMode: Boolean,
    demoTotal: Int,
    zoomScale: Float,
    panOffset: Offset,
    maxWPx: Float,
    maxHPx: Float,
    demoFpsState: MutableState<Int>,
    safeHudScale: Float,
    tuner: HudTunerConfig,
    bounds: DoubleArray,
) {
    if (demoMode) {
        // [V24-20] Телеметрия демо-галактики: FPS и число видимых систем.
        if (demoMode) {
            val total = demoTotal.coerceAtLeast(state.systems.size)
            LaunchedEffect(Unit) {
                var frames = 0
                var windowStart = 0L
                while (true) {
                    withFrameNanos { frameTime ->
                        if (windowStart == 0L) windowStart = frameTime
                        frames += 1
                        val elapsed = frameTime - windowStart
                        if (elapsed >= 500_000_000L) {
                            demoFpsState.value = ((frames * 1_000_000_000L) / elapsed).toInt()
                            frames = 0
                            windowStart = frameTime
                        }
                    }
                }
            }
            val visible = remember(
                state.systems, zoomScale, panOffset, maxWPx, maxHPx, demoMode,
            ) {
                if (!demoMode || maxWPx <= 1f || maxHPx <= 1f) {
                    0
                } else {
                    state.systems.count { system ->
                        projectSystem(system, maxWPx, maxHPx, zoomScale, panOffset, bounds, safeHudScale, tuner)
                            .isOnScreen(maxWPx, maxHPx, 12f)
                    }
                }
            }
            // [V27-11] Телеметрия ушла вниз вправо и получила подложку: на
            // прежнем верхнем месте счётчик FPS наезжал на имена систем.
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = 12.dp, bottom = 92.dp)
                    .background(VisorColors.BgDeep.copy(alpha = 0.82f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                VisorText(
                    "ДЕМО $total · FPS ${demoFpsState.value} · ВИДНО $visible/$total",
                    style = VisorType.micro,
                    color = VisorColors.AccentHighlight,
                )
            }
        }
    }
}