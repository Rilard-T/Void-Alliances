package com.voidalliances.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.notifications.AttackNotificationScheduler
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaUpdater
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.tutorial.PrologueStep
import kotlinx.coroutines.delay

/** [V20-07/V63d] Задержка выезда правой панели — хвост подлёта камеры, мс. */
private const val BASE_PANEL_DELAY_MS = 80L

/** [V63g] Гарантированное видимое время показа плашки «БОЙ ЗАВЕРШЁН · ОТКРЫТЬ ОТЧЁТ →», мс. */
private const val BATTLE_BANNER_DURATION_MS = 10_000L

/**
 * Изолированные `LaunchedEffect`-хуки и корневой `BackHandler` для [VoidAlliancesApp].
 *
 * Порядок регистрации всех `LaunchedEffect` и корневого `BackHandler` сохранён 1:1
 * с исходным монолитом: корневой `BackHandler` регистрируется ДО `AppModalHost` и
 * `KeyArtSplashOverlay`, поэтому вложенные модалки и сплэш-гейт перехватывают «Назад» первыми.
 */
@Composable
internal fun VoidAlliancesAppEffects(
    appState: VoidAlliancesAppState,
    state: GameState,
    frame: VoidAlliancesFrame,
) {
    val game = appState.game
    val context = appState.context

    LaunchedEffect(Unit) {
        OtaAssets.initialize(context)
        OtaUpdater.initialize(context)
        PlanetLightSettings.load(context)
    }

    LaunchedEffect(Unit) {
        DevLog.info("App", "Void Alliances started: planets=${state.planets.size}, systems=${state.systems.size}")
    }

    LaunchedEffect(state.empireEvents) {
        val visibleEvents = state.empireEvents.filterNot(::isEmptyOfflineSummaryEvent)
        if (!appState.eventToastPrimed) {
            visibleEvents.forEach { appState.loggedEventIds.add(it.id) }
            appState.eventToastPrimed = true
            return@LaunchedEffect
        }
        visibleEvents.forEach { evt ->
            if (appState.loggedEventIds.add(evt.id)) {
                DevLog.info("Empire", "${evt.kind.name}: ${evt.title}${if (evt.detail.isNotBlank()) " — ${evt.detail}" else ""}")
                // [V70c] Спокойный тост мирной разведки (добыча на борту, VC получены)
                // и выгрузки трофеев при посадке возвращающегося флота на базу.
                when {
                    evt.kind == EmpireEventKind.ANOMALY_SCOUTED && evt.detail.isNotBlank() -> {
                        appState.notice = if (evt.detail.contains("НА БОРТУ:")) {
                            val onboardPart = evt.detail.substringAfter("НА БОРТУ:").trim()
                            "${evt.title} · Добыча на борту (возврат): $onboardPart"
                        } else {
                            "${evt.title} · ${evt.detail}"
                        }
                    }
                    evt.kind == EmpireEventKind.FLEET_RETURNED && evt.detail.contains("ТРОФЕИ ВЫГРУЖЕНЫ:") -> {
                        val trophyPart = evt.detail.substringAfter("ТРОФЕИ ВЫГРУЖЕНЫ:").trim()
                        val baseName = evt.title.substringAfter("·", "").trim()
                        appState.notice = if (baseName.isNotBlank()) {
                            "Трофеи выгружены · $baseName: $trophyPart"
                        } else {
                            "Трофеи выгружены на базу: $trophyPart"
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(state.serverTimestamp) {
        appState.lastStateWallMs = System.currentTimeMillis()
    }

    // [V67d] Дублирующий 500-мс опрос убран: единый 1000-мс источник тика
    // `startAutoTick` работает в `MainActivity` (между `onResume` и `onPause`).
    // [V63d] Точечная синхронизация на границе прибытия / конца орбитальной
    // процедуры флота: смена `IN_TRANSIT -> ARRIVED` проходит без задержки.
    LaunchedEffect(state.fleets, state.serverTimestamp, state.timeScale) {
        val scaleSpeed = state.timeScale.coerceAtLeast(0.1)
        val nextBoundarySimMs = state.fleets.mapNotNull { mission ->
            when (mission.status) {
                MissionStatus.IN_TRANSIT, MissionStatus.RETURNING -> mission.arrivalTime
                MissionStatus.ARRIVED -> mission.orbitEndsAt.takeIf { it > 0L }
            }
        }.minOrNull() ?: return@LaunchedEffect
        val deltaRealMs = ((nextBoundarySimMs - state.serverTimestamp) / scaleSpeed).toLong()
        if (deltaRealMs <= 0L) {
            runCatching { game.getPlayerState() }
        } else if (deltaRealMs in 1L..1_100L) {
            delay(deltaRealMs + 16L)
            runCatching { game.getPlayerState() }
        }
    }

    LaunchedEffect(state.battleReports) {
        val newest = state.battleReports.lastOrNull {
            it.battleId !in appState.seenReportIds && it.battleId !in appState.dismissedReportIds
        }
        state.battleReports.forEach { appState.seenReportIds += it.battleId }
        if (newest != null) {
            DevLog.info("Battle", "Report ${newest.battleId}: winner=${newest.winnerId ?: "none"}, captured=${newest.isPlanetCaptured}")
            TacticalAudioEngine.play(TacticalSound.ALERT_PING)
            appState.battleBannerReport = newest
            appState.battleBannerRemainingMs = BATTLE_BANNER_DURATION_MS
            if (newest.isPlanetCaptured) {
                val capturedPlanet = state.planet(newest.planetId)
                if (capturedPlanet != null) {
                    appState.selectedPlanetId = capturedPlanet.id
                    appState.selectedSystemId = capturedPlanet.systemId
                    appState.selectedSlotId = null
                    appState.planetPanelOpen = false
                    appState.selectedRemotePlanetId = null
                    appState.selectedAnomalyId = null
                    // [V20-07] База открывается с плавным подлётом камеры.
                    // [V27-01] Из боя/карты сцена системы уже снята: сразу целевой кадр.
                    appState.baseEntrySnap = true
                    appState.baseLeaving = false
                    appState.systemPullBackToken = 0
                    appState.systemResetToken = 0
                    appState.baseApproachToken++
                    appState.scale = MapScale.BASE
                }
            }
            // [V62e-8] Без промежуточного авто-попапа: кликабельная плашка
            // «БОЙ ЗАВЕРШЁН · ОТЧЁТ» ведёт сразу в единый экран «ОТЧЁТ | ЗАПИСЬ».
        }
    }

    LaunchedEffect(appState.error) {
        if (appState.error != null) {
            delay(3500)
            appState.error = null
        }
    }

    // После потери/смены владения выбранная планета может больше не принадлежать игроку.
    // Не позволяем UI показывать чужую планету как свою и переключаемся на ближайшую свою.
    LaunchedEffect(state.planets, state.player.id) {
        val selected = appState.selectedPlanetId?.let { state.planet(it) }
        if (selected == null || selected.ownerId != state.player.id) {
            val fallback = state.planets.firstOrNull { it.ownerId == state.player.id }
            if (fallback != null) {
                appState.selectedPlanetId = fallback.id
                appState.selectedSystemId = fallback.systemId
            }
        }
    }

    LaunchedEffect(frame.ownPlanet?.id) {
        appState.selectedSlotId = null
    }

    LaunchedEffect(appState.battleBannerReport?.battleId, frame.battleBannerVisible) {
        val reportId = appState.battleBannerReport?.battleId ?: return@LaunchedEffect
        if (!frame.battleBannerVisible) return@LaunchedEffect
        val waitMs = appState.battleBannerRemainingMs.coerceAtLeast(0L)
        if (waitMs <= 0L) {
            if (appState.battleBannerReport?.battleId == reportId) {
                appState.battleBannerReport = null
            }
            return@LaunchedEffect
        }
        val startedAt = SystemClock.elapsedRealtime()
        try {
            delay(waitMs)
            if (appState.battleBannerReport?.battleId == reportId) {
                appState.battleBannerRemainingMs = 0L
                appState.battleBannerReport = null
            }
        } finally {
            if (appState.battleBannerReport?.battleId == reportId) {
                val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
                appState.battleBannerRemainingMs = (waitMs - elapsed).coerceAtLeast(0L)
            }
        }
    }

    // Отложенный отчёт боя открывается сам только после закрытия чужих модалок/шторки.
    LaunchedEffect(appState.pendingBattleSummary, frame.overlayOpen, appState.activeReplay) {
        val pending = appState.pendingBattleSummary
        if (pending != null && appState.activeReplay == null && !frame.overlayOpen) {
            appState.battleSummaryReport = pending
            appState.pendingBattleSummary = null
        }
    }

    // Сводка офлайна ждёт полной готовности стейта и загрузки: никогда не
    // появляется поверх «ЗАГРУЗКА ДАННЫХ» с нулями `+0 M · +0 G · +0 C`.
    val gameStateReady = state.serverTimestamp > 0L && state.systems.isNotEmpty()
    LaunchedEffect(gameStateReady, appState.offlineSummaryArmed) {
        if (gameStateReady && appState.offlineSummaryArmed) {
            appState.showOfflineSummary = true
            appState.offlineSummaryArmed = false
        }
    }

    // Пролог-обучение: отметки по осмотру карты и склада своей планеты.
    LaunchedEffect(appState.scale, state.profileInitialized) {
        if (appState.scale != MapScale.BASE && state.profileInitialized) {
            runCatching { game.markPrologueStep(PrologueStep.SYSTEM_MAP) }
        }
    }

    LaunchedEffect(frame.drawerOpen, state.profileInitialized) {
        if (frame.drawerOpen && state.profileInitialized) {
            runCatching { game.markPrologueStep(PrologueStep.PLANET_STOCK) }
        }
    }

    LaunchedEffect(frame.uiState.fleets) {
        if (appState.selectedMissionId != null &&
            frame.uiState.fleets.none { it.missionId == appState.selectedMissionId }
        ) {
            appState.selectedMissionId = null
        }
    }

    LaunchedEffect(frame.uiState.planets) {
        val planetId = appState.selectedStationedFleetPlanetId
        if (planetId != null) {
            val planet = frame.uiState.planet(planetId)
            if (planet == null || planet.stationedFleet.values.none { it > 0 }) {
                appState.selectedStationedFleetPlanetId = null
            }
        }
    }

    val attackNotificationsEnabled by PlanetLightSettings.attackNotificationsFlow.collectAsState()
    LaunchedEffect(state.activeRaids, state.timeScale, attackNotificationsEnabled) {
        val hasNewRaid = state.activeRaids.any { it.id !in appState.seenRaidIds && it.arrivesAt > frame.now }
        state.activeRaids.forEach { if (it.id !in appState.seenRaidIds) appState.seenRaidIds += it.id }
        if (hasNewRaid) {
            TacticalAudioEngine.play(TacticalSound.ALERT_PING)
        }
        AttackNotificationScheduler.syncIncomingRaids(context, state)
    }

    // [A4/V48] Вход в `СИСТЕМУ` из `ГАЛАКТИКИ` возвращает камеру жёстко в
    // обзор. Выход из `БАЗЫ` идёт тем же плавным отлётом к Overview, поэтому
    // жёсткий сброс в этом переходе не срабатывает.
    LaunchedEffect(appState.scale) {
        if (appState.scale == MapScale.BASE) appState.baseLeaving = false
        if (appState.scale == MapScale.SYSTEM && appState.lastScaleForReset != MapScale.BASE) {
            appState.systemResetToken++
        }
        appState.lastScaleForReset = appState.scale
    }

    // [V24-08] Один обработчик вместо трёх конкурирующих `BackHandler`:
    // модалка → шторка → БАЗА → СИСТЕМА → ГАЛАКТИКА → подтверждение выхода.
    // Вложенные модалки со своим `BackHandler` по-прежнему закрываются первыми.
    BackHandler(enabled = true) {
        if (appState.dismissTopLayer()) return@BackHandler
        when (appState.scale) {
            MapScale.BASE -> appState.leaveBaseForSystem()
            MapScale.SYSTEM -> {
                if (appState.selectedRemotePlanetId != null ||
                    appState.approachPlanetId != null ||
                    appState.pendingRemoteExitId != null
                ) {
                    // [V50] С планетарного зума BackHandler возвращает в Overview.
                    appState.closePlanetFocus()
                } else {
                    appState.approachPlanetId = null
                    appState.clearSelection()
                    appState.scale = MapScale.GALAXY
                }
            }
            MapScale.GALAXY -> appState.showExitConfirm = true
        }
    }

    // [V71a] Уведомление о выгрузке трофеев живёт 4.5 с, чтобы не теряться при боевом баннере;
    // короткие служебные сообщения живут 2.5 с и не требуют закрытия.
    LaunchedEffect(appState.notice) {
        val currentNotice = appState.notice ?: return@LaunchedEffect
        val durationMs = if (currentNotice.startsWith("Трофеи выгружены")) 4_500L else 2_500L
        delay(durationMs)
        if (appState.notice == currentNotice) {
            appState.notice = null
        }
    }

    // [V20-07] Подлёт к планете перед открытием базы: панели ещё нет,
    // камера ведёт планету в левую половину экрана.
    LaunchedEffect(appState.scale, appState.baseApproachToken) {
        if (appState.scale != MapScale.BASE) {
            appState.basePanelVisible = false
            return@LaunchedEffect
        }
        // [V63e] При мгновенном входе (ИМПЕРИЯ/ГАЛАКТИКА/межсистемное `< >`)
        // панель БАЗЫ уже видна в том же кадре — без мигания и 60-мс задержки.
        if (appState.baseEntrySnap) {
            appState.basePanelVisible = true
            return@LaunchedEffect
        }
        if (!appState.basePanelVisible) {
            delay(BASE_PANEL_DELAY_MS)
            // [V23-01] Игрок мог вернуться в систему раньше: панель не должна
            // выехать на кадр при уже начавшемся отлёте.
            if (appState.scale == MapScale.BASE) appState.basePanelVisible = true
        }
    }

    LaunchedEffect(state.planets, frame.activeSystemId) {
        val id = appState.selectedRemotePlanetId ?: return@LaunchedEffect
        val planet = state.planet(id)
        if (planet == null || (appState.scale == MapScale.SYSTEM && planet.systemId != frame.activeSystemId)) {
            appState.selectedRemotePlanetId = null
        }
    }
}
