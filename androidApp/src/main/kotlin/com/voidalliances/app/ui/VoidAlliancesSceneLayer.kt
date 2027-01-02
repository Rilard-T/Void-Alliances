package com.voidalliances.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.ui.hud.HudScalePrefs
import com.voidalliances.app.ui.hud.VisorEdges
import com.voidalliances.core.model.GameState
import kotlinx.coroutines.delay

/** [17a] Доля ширины экрана под открытую 3D-сферу планеты на Split-экране БАЗЫ. */
// [V38-02] Панель колонии — 34% ширины (`~272 dp` на 800×360): слотов и
// кнопок видно больше, 3D-планете остаётся две трети кадра.
private const val BASE_SPLIT_3D_FRACTION = 0.62f

/**
 * [V39-04] Сдвиг центра проекции под Split-панель БАЗЫ.
 *
 * `0.36` подбирался под долю `0.60`. Теперь сдвиг считается из реальной
 * ширины панели, поэтому смена `BASE_SPLIT_3D_FRACTION` не сдвигает кадр
 * прыжком, а рендерер ведёт его плавно.
 */
private const val BASE_SCREEN_SHIFT_NDC = 0.36f * (1f - BASE_SPLIT_3D_FRACTION) / 0.40f

/**
 * Слой OpenGL-сцены (`zIndex 0f..2.2f`), защитной подложки `V70b` (`StarfieldBackdrop`)
 * при возврате из `GALAXY` в `SYSTEM`, 2D-карт/пинов и угловых вставок визора (`zIndex 3f`).
 */
@Composable
internal fun BoxScope.VoidAlliancesSceneLayer(
    appState: VoidAlliancesAppState,
    state: GameState,
    frame: VoidAlliancesFrame,
) {
    val accent = StarlightVisorPalette.accent
    val focusedPlanetOwned = frame.focusedPlanetId != null && frame.focusedPlanetId in frame.ownedPlanetIds
    val basePinsVisible = focusedPlanetOwned && appState.scale == MapScale.BASE && !appState.baseLeaving
    val debugBasePlanet = appState.debugPlanetId?.let { state.planet(it) } ?: frame.ownPlanet
    val debugViewPlanet = debugBasePlanet?.let { planet ->
        appState.debugBiomeOverride?.let { planet.copy(biome = it) } ?: planet
    }

    // [V63d] Держим 3D-сцену системы и её буферы проекций живыми постоянно
    // (на ГАЛАКТИКЕ рендер ставится на паузу `0 FPS`, но EGL-контекст,
    // шейдеры и текстуры остаются тёплыми): переходы ГАЛАКТИКА -> СИСТЕМА,
    // смена системы и СИСТЕМА -> БАЗА идут без 0.3–0.5 с пустого космоса.
    val projection = remember { ScreenProjection(96) }
    val labelProjection = remember { ScreenProjection(96) }
    val baseProjection = remember { ScreenProjection(32) }
    val density = LocalDensity.current.density
    // [V70b] Бесшовный выход из `GALAXY` в `SYSTEM`: держим `StarfieldBackdrop`
    // поверх `GLSurfaceView` (но ниже 2D-HUD) и не показываем 2D-подписи системы
    // до первого живого GL-кадра (с таймаутом-страховкой 220 мс).
    val glSurfaceHidden = appState.scale == MapScale.GALAXY
    val glRenderPaused = frame.modalOpen || appState.splashVisible || glSurfaceHidden
    var prevGlSurfaceHidden by remember { mutableStateOf(glSurfaceHidden) }
    var systemGlFrameReady by remember { mutableStateOf(!glSurfaceHidden) }
    if (prevGlSurfaceHidden != glSurfaceHidden) {
        prevGlSurfaceHidden = glSurfaceHidden
        if (!glSurfaceHidden) {
            systemGlFrameReady = false
        }
    }
    LaunchedEffect(systemGlFrameReady, glSurfaceHidden, glRenderPaused) {
        if (!systemGlFrameReady && !glSurfaceHidden && !glRenderPaused) {
            delay(220L)
            systemGlFrameReady = true
        }
    }
    Box(Modifier.fillMaxSize()) {
        StarfieldBackdrop(Modifier.fillMaxSize().zIndex(-1f))
        StarSystem3DView(
            state = frame.uiState,
            accent = accent,
            projection = projection,
            systemId = frame.activeSystemId,
            cameraFocus = if (frame.focusedPlanetId != null) null else frame.systemCameraFocus,
            now = frame.now,
            onBackgroundTap = {
                if (frame.focusedPlanetId == null && appState.pendingRemoteExitId == null) {
                    appState.approachPlanetId = null
                    appState.clearSelection()
                }
            },
            onPlanetTap = { planet ->
                if (!appState.planetDepartureActive && !appState.baseLeaving &&
                    (frame.focusedPlanetId == null || planet.id != frame.focusedPlanetId)
                ) {
                    appState.onPlanetFromMap(planet)
                }
            },
            onAnomalyTap = { anomaly ->
                if (!appState.planetDepartureActive && !appState.baseLeaving &&
                    frame.focusedPlanetId == null && appState.pendingRemoteExitId == null
                ) {
                    appState.clearSelection()
                    appState.selectedAnomalyId = anomaly.id
                }
            },
            suppressBackgroundTap = frame.focusedPlanetId != null || appState.pendingRemoteExitId != null,
            renderPaused = glRenderPaused,
            surfaceHidden = glSurfaceHidden,
            onFirstFrameRendered = { systemGlFrameReady = true },
            pullBackToken = if (appState.scale == MapScale.BASE || frame.focusedPlanetId != null) {
                0
            } else {
                appState.systemPullBackToken
            },
            systemResetToken = if (appState.scale == MapScale.BASE || frame.focusedPlanetId != null) {
                0
            } else {
                appState.systemResetToken
            },
            pullBackPlanetId = frame.focusedPlanetId ?: appState.lastPullBackPlanetId ?: frame.ownPlanet?.id,
            basePlanetId = frame.focusedPlanetId,
            basePlanetOverride = if (appState.scale == MapScale.BASE && focusedPlanetOwned &&
                debugViewPlanet != null && debugViewPlanet.id == frame.ownPlanet?.id
            ) {
                debugViewPlanet
            } else {
                null
            },
            baseProjection = baseProjection,
            basePinsVisible = basePinsVisible,
            labelProjection = labelProjection,
            labelDensity = density,
            baseApproachToken = appState.baseApproachToken,
            baseSnap = appState.baseEntrySnap,
            baseScreenShiftNdc = BASE_SCREEN_SHIFT_NDC,
            autoRotate = appState.scale != MapScale.BASE,
            tuner = appState.hudTunerConfig,
            modifier = Modifier.fillMaxSize().zIndex(0f),
        )
        if (!glSurfaceHidden && !systemGlFrameReady) {
            Box(Modifier.fillMaxSize().background(VisorColors.Void).zIndex(1.5f))
            StarfieldBackdrop(Modifier.fillMaxSize().zIndex(1.6f))
        }
        when (appState.scale) {
            MapScale.GALAXY -> {
                // [QA-07] Непрозрачная подложка кадра перекрывает паузированную
                // 3D-сцену системы без пересоздания GL-поверхности.
                Box(Modifier.fillMaxSize().background(VisorColors.Void).zIndex(1.5f))
                StarfieldBackdrop(Modifier.fillMaxSize().zIndex(1.6f))
                val demoState = if (appState.galaxyDemoEnabled) {
                    remember { demoGalaxyGameState(GALAXY_DEMO_SYSTEM_COUNT) }
                } else {
                    null
                }
                GalaxyMapLayer(
                    state = demoState ?: frame.uiState,
                    accent = accent,
                    selectedSystemId = frame.activeSystemId,
                    demoMode = demoState != null,
                    demoTotal = GALAXY_DEMO_SYSTEM_COUNT,
                    showCosmos = appState.galaxyShowCosmos,
                    showAlliances = appState.galaxyShowAlliances,
                    showActivity = appState.galaxyShowActivity,
                    actions = appState.galaxyMapActions,
                    hudScale = HudScalePrefs.factor(appState.hudScalePercent),
                    gesturesEnabled = !frame.modalOpen,
                    onSystem = { system ->
                        if (demoState != null) {
                            appState.notice = "Демо-режим: вход в систему отключён"
                        } else {
                            appState.selectedSystemId = system.id
                            appState.clearSelection()
                            appState.scale = MapScale.SYSTEM
                        }
                    },
                    onCitadel = { citadel ->
                        appState.clearSelection()
                        appState.selectedCitadelId = citadel.id
                    },
                    showLabels = appState.visorVisible && (!frame.overlayOpen || appState.selectedAnomalyId != null),
                    now = frame.now,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f),
                )
            }
            MapScale.SYSTEM -> {
                val showMapLabels = systemGlFrameReady && appState.visorVisible && !frame.overlayOpen &&
                    frame.focusedPlanetId == null && appState.pendingRemoteExitId == null &&
                    !appState.planetDepartureActive && frame.systemCameraFocus == null &&
                    appState.selectedSlotId == null && appState.selectedAnomalyId == null
                val mapLabelsAlpha by animateFloatAsState(
                    targetValue = if (showMapLabels) 1f else 0f,
                    animationSpec = tween(durationMillis = if (showMapLabels) 110 else 150),
                    label = "systemMapLabelsAlpha",
                )
                // [V63c-02] Держим SystemMapLayer смонтированным на всём протяжении
                // `MapScale.SYSTEM`, чтобы `rememberProjectionFrame(labelProjection)`
                // оставался тёплым при выходе из `БАЗЫ` без пропадания пинов на 1–2 кадра.
                val effectiveLabelsAlpha = if (showMapLabels) maxOf(mapLabelsAlpha, 0.25f) else mapLabelsAlpha
                SystemMapLayer(
                    state = frame.uiState,
                    accent = accent,
                    systemId = frame.activeSystemId,
                    onPlanet = { planet -> appState.onPlanetFromMap(planet) },
                    onAnomaly = { anomaly ->
                        appState.clearSelection()
                        appState.selectedAnomalyId = anomaly.id
                    },
                    onMission = { mission ->
                        appState.clearSelection()
                        appState.selectedMissionId = mission.missionId
                    },
                    onStationedFleet = { planet ->
                        appState.clearSelection()
                        appState.selectedStationedFleetPlanetId = planet.id
                    },
                    projection = labelProjection,
                    backdrop = false,
                    selectedAnomalyId = appState.selectedAnomalyId,
                    selectedMissionId = appState.selectedMissionId,
                    selectedStationedFleetPlanetId = appState.selectedStationedFleetPlanetId,
                    showLabels = showMapLabels || mapLabelsAlpha > 0.01f,
                    projectionActive = (showMapLabels || mapLabelsAlpha > 0.01f) &&
                        !frame.modalOpen && !appState.splashVisible,
                    labelInsets = frame.safeInsets,
                    now = frame.now,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = effectiveLabelsAlpha }
                        .zIndex(2.1f),
                )
                if (systemGlFrameReady && appState.visorVisible && appState.approachPlanetId == null &&
                    !appState.planetDepartureActive && appState.pendingRemoteExitId == null &&
                    (!frame.overlayOpen || appState.selectedAnomalyId != null)
                ) {
                    SystemAnomalyHoloLayer(
                        state = frame.uiState,
                        systemId = frame.activeSystemId,
                        projection = projection,
                        selectedAnomalyId = appState.selectedAnomalyId,
                        hideSelectedLabel = frame.drawerOpen,
                        projectionActive = !frame.modalOpen && !appState.splashVisible,
                        onAnomaly = { anomaly ->
                            appState.clearSelection()
                            appState.selectedAnomalyId = anomaly.id
                        },
                        now = frame.now,
                        modifier = Modifier.fillMaxSize().zIndex(2.2f),
                    )
                }
            }
            MapScale.BASE -> {
                val planet = frame.ownPlanet
                if (planet != null && !appState.baseLeaving) {
                    PlanetBaseMedallionOverlay(
                        planet = planet,
                        selectedSlotId = appState.selectedSlotId,
                        onSlotSelected = { slotId ->
                            appState.baseTab = BasePlanetTab.BUILDINGS
                            appState.selectedSlotId = slotId
                            appState.planetPanelOpen = false
                            appState.selectedRemotePlanetId = null
                            appState.selectedAnomalyId = null
                        },
                        onPlanetSelected = {
                            appState.selectedSlotId = null
                            appState.selectedRemotePlanetId = null
                            appState.selectedAnomalyId = null
                            appState.planetPanelOpen = true
                            appState.baseTab = BasePlanetTab.INFO
                        },
                        now = frame.now,
                        accent = accent,
                        projection = baseProjection,
                        techTree = state.techTree,
                        backdrop = false,
                        // [V63d] 2D-пины готовы сразу на первом кадре БАЗЫ без ожидания панели.
                        showCallouts = appState.visorVisible && !frame.modalOpen && !appState.baseLeaving,
                        showInfoButton = false,
                        drawerOpen = frame.drawerOpen,
                        labelInsets = frame.safeInsets,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(2f),
                    )
                }
            }
        }
    }

    // [V41] Четыре угловые визорные вставки: стекло шлема поверх сцены,
    // но под кнопками HUD (`zIndex 3f`).
    if (appState.hudChromeV41 && appState.visorVisible) {
        // [V41-polish2] Открытая правая панель `БАЗЫ` или шторка действий
        // закрывает нижний правый клин: он больше не лежит под панелью.
        VisorEdges(
            modifier = Modifier.zIndex(3f),
            hideBottomRight = frame.drawerOpen || (appState.scale == MapScale.BASE && appState.basePanelVisible),
            // [A1-visual] Разрыв нижнего канта считается в масштабе HUD.
            userScale = HudScalePrefs.factor(appState.hudScalePercent),
        )
    }
}
