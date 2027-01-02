package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.voidalliances.app.render.SystemCameraFocus
import com.voidalliances.app.ui.hud.LocalHudChromeV41
import com.voidalliances.app.ui.hud.LocalHudTuner
import com.voidalliances.app.ui.hud.LocalHudTunerUpdate
import com.voidalliances.app.ui.hud.LocalTunerPicker
import com.voidalliances.app.ui.hud.TunerTarget
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.tutorial.PrologueTracker

/**
 * Корневой экран Void Alliances.
 *
 * Подключён напрямую к [GameApiService.state] (StateFlow<GameState>): любой тик
 * авторитарного сервера перерисовывает HUD, а все действия уходят обратно
 * suspend-вызовами, поэтому UI не может рассинхронизироваться с сервером.
 */
@Composable
fun VoidAlliancesApp(
    game: GameApiService,
    modifier: Modifier = Modifier,
) {
    val state by game.state.collectAsState()
    val appState = rememberVoidAlliancesAppState(game = game, initialState = state)

    // Игровые часы идут со скоростью сервера: на 5x/20x/60x таймеры, флоты и
    // орбиты не отстают от симуляции и не дёргаются между снимками.
    val now = state.serverTimestamp +
        ((System.currentTimeMillis() - appState.lastStateWallMs).coerceAtLeast(0L) * state.timeScale).toLong()
    val ownedPlanets = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }
    }
    val ownedPlanetIds = remember(ownedPlanets) { ownedPlanets.mapTo(HashSet()) { it.id } }
    val ownPlanet = appState.selectedPlanetId
        ?.let { state.planet(it) }
        ?.takeIf { it.id in ownedPlanetIds }
        ?: ownedPlanets.firstOrNull()
    // [17a] На БАЗЕ слот и инфо-карточка живут в закреплённой Split-панели,
    // поэтому шторка из-за них не открывается: она осталась для СИСТЕМЫ,
    // карточек объектов и логистических вылетов.
    val drawerOpen = appState.visorVisible && ownPlanet != null && (
        (appState.scale != MapScale.BASE && (appState.selectedSlotId != null || appState.planetPanelOpen)) ||
            appState.selectedRemotePlanetId != null ||
            appState.selectedAnomalyId != null ||
            appState.selectedCitadelId != null ||
            appState.selectedMissionId != null ||
            appState.selectedStationedFleetPlanetId != null
        )
    val modalOpen = appState.showSettings || appState.showProfile || appState.showCosmetics ||
        appState.battleSummaryReport != null || appState.activeReplay != null ||
        appState.showEmpireLog || appState.showAlliance || appState.showFleetTroops ||
        appState.showContracts || appState.showTech || appState.showDebugLog ||
        appState.showAdminPanel || appState.showOfflineSummary || appState.showPrologue ||
        appState.showBaseSlots || appState.showEmpireOverview ||
        appState.orbitFlagshipRenameTarget != null || appState.showExitConfirm ||
        !state.profileInitialized
    val overlayOpen = modalOpen || drawerOpen
    // [V63g] Центральная плашка боя держится гарантированные 10 с реального ВИДИМОГО показа:
    // таймер не сгорает, пока плашка скрыта за модалкой/DEV MENU, и не сбрасывается на смене фаз флота.
    val battleBannerVisible = appState.battleBannerReport != null &&
        appState.visorVisible && appState.battleSummaryReport == null &&
        appState.activeReplay == null && !modalOpen
    val activeSystemId = appState.selectedSystemId ?: ownPlanet?.systemId ?: state.systems.firstOrNull()?.id
    val safeInsets = WindowInsets.safeDrawing.union(WindowInsets.displayCutout)
    val uiState = remember(state, appState.dismissedMissionIds) {
        if (appState.dismissedMissionIds.isEmpty()) state
        else state.copy(fleets = state.fleets.filterNot { it.missionId in appState.dismissedMissionIds })
    }
    // [V48] Единый планетарный 3D-зум для ЛЮБОЙ выбранной планеты: своя
    // колония на БАЗЕ, подход к своей колонии и чужая/нейтральная планета в
    // СИСТЕМЕ используют один и тот же режим рендерера (`basePlanetId`).
    // [V50] Единый источник истины для чужой планеты: шапка шторки, тело
    // карточки и `basePlanetId` 3D-рендерера читают один и тот же id.
    val selectedRemotePlanet = appState.selectedRemotePlanetId?.let { state.planet(it) }
    val focusedPlanetId: String? = when (appState.scale) {
        MapScale.BASE -> ownPlanet?.id
        // [V50] Пока шторка чужой планеты уезжает, фокус и 3D-сфера остаются на ней.
        MapScale.SYSTEM -> appState.approachPlanetId ?: selectedRemotePlanet?.id ?: appState.pendingRemoteExitId
        else -> null
    }
    val systemCameraFocus = when {
        appState.scale != MapScale.SYSTEM -> null
        appState.selectedMissionId != null -> SystemCameraFocus.MissionFocus(appState.selectedMissionId!!)
        appState.selectedStationedFleetPlanetId != null ->
            SystemCameraFocus.StationedFleetFocus(appState.selectedStationedFleetPlanetId!!)
        else -> null
    }
    // [V67b/V67c] Единый кэшированный источник истины для счётчика Пролога на HUD и в модалке.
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
    // [V46] Единый верхний/нижний запас от верхнего бара и блока `ОПЕРАЦИИ`:
    // HudOverlay уже добавляет `24 dp` по периметру для угловых слотов.
    val hudInsets = remember(appState.hudTunerConfig) { computeHudSafeInsets(appState.hudTunerConfig) }

    val frame = VoidAlliancesFrame(
        now = now,
        ownedPlanets = ownedPlanets,
        ownedPlanetIds = ownedPlanetIds,
        ownPlanet = ownPlanet,
        drawerOpen = drawerOpen,
        modalOpen = modalOpen,
        overlayOpen = overlayOpen,
        battleBannerVisible = battleBannerVisible,
        activeSystemId = activeSystemId,
        safeInsets = safeInsets,
        uiState = uiState,
        selectedRemotePlanet = selectedRemotePlanet,
        focusedPlanetId = focusedPlanetId,
        systemCameraFocus = systemCameraFocus,
        prologueStatus = prologueStatus,
        hudInsets = hudInsets,
    )
    appState.syncFrame(
        state = state,
        ownedPlanetIds = ownedPlanetIds,
        ownPlanet = ownPlanet,
        drawerOpen = drawerOpen,
    )

    VoidAlliancesAppEffects(
        appState = appState,
        state = state,
        frame = frame,
    )

    // [V44e] Тап по фону открывает параметры текущей сцены.
    appState.tunerPicker.sceneTarget = {
        when (appState.scale) {
            MapScale.BASE -> TunerTarget.SCENE_BASE
            MapScale.GALAXY -> TunerTarget.SCENE_GALAXY
            else -> TunerTarget.SCENE_SYSTEM
        }
    }

    CompositionLocalProvider(
        LocalVisorPalette provides StarlightVisorPalette,
        // [V41] Глубокие слои (панель БАЗА, пины планеты) читают тумблер отсюда.
        LocalHudChromeV41 provides appState.hudChromeV41,
        // [V44] Конфиг тюнера для HUD, меню, карты и 3D-сцены.
        LocalHudTuner provides appState.hudTunerConfig,
        // [V45] Колбэк обновления конфига для drag-режима тюнера.
        LocalHudTunerUpdate provides appState.updateHudTuner,
        // [V44e] Состояние режима `🎯 ВЫБОР` для всех помеченных блоков HUD.
        LocalTunerPicker provides appState.tunerPicker,
    ) {
        Box(modifier.fillMaxSize().background(VisorColors.Void)) {
            // --- 1. Слой OpenGL-сцены, 2D-карт и угловых вставок визора (zIndex 0f..3f) ---
            VoidAlliancesSceneLayer(
                appState = appState,
                state = state,
                frame = frame,
            )

            // --- 2. Основной адаптивный HUD визора поверх OpenGL-сцены (zIndex 10f) ---
            VoidAlliancesHudLayer(
                appState = appState,
                state = state,
                frame = frame,
            )

            // --- 3–4. Тосты (42f), шторка (14f..15f), плашка боя (22f), Split-БАЗА,
            // модальный слой (40f), монитор (95f), тюнер (100f) и сплэш Key Art (90f) ---
            VoidAlliancesOverlays(
                appState = appState,
                state = state,
                frame = frame,
            )
        }
    }
}
