package com.voidalliances.app.ui

import android.app.Activity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.SystemCameraFocus
import com.voidalliances.app.ui.hud.HudCalmChip
import com.voidalliances.app.ui.hud.HudChip
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.HudChromeAction
import com.voidalliances.app.ui.hud.HudChromePrefs
import com.voidalliances.app.ui.hud.HudChromeResource
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudFleetCard
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIconButton
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudPressSurface
import com.voidalliances.app.ui.hud.HudStatusStrip
import com.voidalliances.app.ui.hud.HudOverlay
import com.voidalliances.app.ui.hud.HudScalePrefs
import com.voidalliances.app.ui.hud.HudScaleScope
import com.voidalliances.app.ui.hud.HudTab
import com.voidalliances.app.ui.hud.NavDock
import com.voidalliances.app.ui.hud.PlayerCard
import com.voidalliances.app.ui.hud.ResourceBar
import com.voidalliances.app.ui.hud.ResourceUi
import com.voidalliances.app.ui.hud.SciFiBottomDock
import com.voidalliances.app.ui.hud.HudTokens
import com.voidalliances.app.ui.hud.LocalHudChromeV41
import com.voidalliances.app.ui.hud.LocalHudTuner
import com.voidalliances.app.ui.hud.LocalHudTunerUpdate
import com.voidalliances.app.ui.hud.LocalTunerPicker
import com.voidalliances.app.ui.hud.TunerPickerState
import com.voidalliances.app.ui.hud.TunerTarget
import com.voidalliances.app.ui.hud.tunerTarget
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.app.ui.hud.HudTunerOverlay
import com.voidalliances.app.ui.hud.HudTunerPrefs
import com.voidalliances.app.ui.hud.VisorEdges
import com.voidalliances.core.balance.SimulationSpeed
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.economy.commanderProfile
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import androidx.activity.compose.BackHandler
import com.voidalliances.core.tutorial.PrologueStep
import com.voidalliances.core.tutorial.PrologueTracker
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RookieShield
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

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

/** [V20-07/V63d] Подлёт камеры системы к планете перед открытием Split-экрана, мс. */
private const val BASE_FLY_IN_MS = 450L

/** [V25-01] Единый 3D-зум к своей колонии: длительность подлёта, мс. */
private const val BASE_APPROACH_MS = 500L

/** [V20-07/V63d] Задержка выезда правой панели — хвост подлёта камеры, мс. */
private const val BASE_PANEL_DELAY_MS = 80L

/** [V20-07] Уезд панели и гашение маркеров при возврате в систему, мс. */
private const val BASE_EXIT_MS = 240L

/** [V50] Выезд шторки чужой планеты до старта отлёта камеры, мс. */
private const val REMOTE_DRAWER_EXIT_MS = 200L

/** [V55] Хвост отлёта камеры с планеты (совпадает с `BASE_EXIT_MS`): скрывает ПРОЛОГ/ромбы на время отлёта. */
private const val PLANET_DEPARTURE_MS = 420L

/** [V63g] Гарантированное видимое время показа плашки «БОЙ ЗАВЕРШЁН · ОТКРЫТЬ ОТЧЁТ →», мс. */
private const val BATTLE_BANNER_DURATION_MS = 10_000L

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
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        OtaAssets.initialize(context)
        OtaUpdater.initialize(context)
        PlanetLightSettings.load(context)
    }

    // [V27-05] Масштаб HUD из настроек (`85 / 95 / 105%`) живёт в активности и
    // сохраняется в `SharedPreferences`; карта и 3D-сцена не масштабируются.
    var hudScalePercent by remember { mutableIntStateOf(HudScalePrefs.load(context)) }
    // [V41a] Тумблер каркаса HUD: новый `V41` или прежний `LEGACY`. Живёт только
    // в локальных настройках, поэтому `@Serializable`-сейвы игры не меняются.
    var hudChromeV41 by remember { mutableStateOf(HudChromePrefs.load(context)) }
    // [V44] Live-тюнер HUD и 3D: включение и конфиг живут в `SharedPreferences`
    // и применяются мгновенно ко всем экранам, меню и 3D-камерам.
    var hudTunerEnabled by remember { mutableStateOf(HudTunerPrefs.loadEnabled(context)) }
    var hudTunerConfig by remember { mutableStateOf(HudTunerPrefs.load(context)) }
    // [V44b] Счётчик «тюнер только что включили»: панель разворачивается сама
    // сразу после переключателя `HUD & 3D TUNER` в `DEV MENU`.
    var hudTunerExpandSignal by remember { mutableIntStateOf(0) }
    // [V44e] Режим `🎯 ВЫБОР`: тап по блоку HUD открывает только его параметры.
    val tunerPicker = remember { TunerPickerState() }
    val updateHudTuner: (HudTunerConfig) -> Unit = { next ->
        hudTunerConfig = next
        HudTunerPrefs.save(context, next)
    }
    val toggleHudTuner: (Boolean) -> Unit = { enabled ->
        hudTunerEnabled = enabled
        HudTunerPrefs.saveEnabled(context, enabled)
    }
    // Раскрытая панель `ОПЕРАЦИИ` и счётчик операций для кнопки нижнего дока.
    var hudOpsExpanded by remember { mutableStateOf(false) }
    var hudOpsCount by remember { mutableIntStateOf(0) }
    val toggleHudChrome: (Boolean) -> Unit = { enabled ->
        hudChromeV41 = enabled
        HudChromePrefs.save(context, enabled)
    }

    var scale by remember { mutableStateOf(MapScale.BASE) }
    var selectedPlanetId by remember {
        mutableStateOf(state.planets.firstOrNull { it.ownerId == state.player.id }?.id)
    }
    var selectedSystemId by remember {
        mutableStateOf(state.planets.firstOrNull { it.ownerId == state.player.id }?.systemId ?: state.systems.firstOrNull()?.id)
    }
    var selectedSlotId by remember { mutableStateOf<Int?>(null) }
    // [V20-07] Плавный подлёт СИСТЕМА → БАЗА: планета, к которой летит камера,
    // видимость правой панели и токен подлёта для 3D-сферы.
    var approachPlanetId by remember { mutableStateOf<String?>(null) }
    var basePanelVisible by remember { mutableStateOf(false) }
    var baseApproachToken by remember { mutableIntStateOf(0) }
    // [V27-01] Вход на БАЗУ из ГАЛАКТИКИ/ИМПЕРИИ: камера ставится сразу, без подлёта.
    var baseEntrySnap by remember { mutableStateOf(false) }
    var systemPullBackToken by remember { mutableIntStateOf(0) }
    // [A4] Жёсткий сброс камеры `СИСТЕМЫ` в центр звезды и дефолтный зум.
    var systemResetToken by remember { mutableIntStateOf(0) }
    // [V48] Уход с БАЗЫ: 2D-пины построек скрываются мгновенно, без призраков.
    var baseLeaving by remember { mutableStateOf(false) }
    // [V50] Шторку чужой планеты убираем ДО старта отлёта: пока она уезжает,
    // камера ещё смотрит на планету; `pendingRemoteExitId` держит фокус.
    var pendingRemoteExitId by remember { mutableStateOf<String?>(null) }
    var remoteExitToken by remember { mutableIntStateOf(0) }
    // [V50] Камера ещё отлетает с планеты: ПРОЛОГ/ВАРП-МАЯК и ромбы не мигают.
    var planetDepartureActive by remember { mutableStateOf(false) }
    var planetDepartureToken by remember { mutableIntStateOf(0) }
    // [V48] Предыдущий масштаб: переход БАЗА -> СИСТЕМА идёт плавным отлётом,
    // а вход из ГАЛАКТИКИ сбрасывает камеру жёстко в обзор.
    var lastScaleForReset by remember { mutableStateOf<MapScale?>(null) }
    // [17a] Активная вкладка закреплённой панели БАЗЫ (Split-экран).
    var baseTab by remember { mutableStateOf(BasePlanetTab.BUILDINGS) }
    // [17a] Стартовая вкладка карточки своей колонии (0 переброска / 1 транспорт).
    var remoteStartTab by remember { mutableStateOf(0) }
    var selectedRemotePlanetId by remember { mutableStateOf<String?>(null) }
    var selectedAnomalyId by remember { mutableStateOf<String?>(null) }
    // Раскрытая пиратская цитадель в межзвёздном пространстве.
    var selectedCitadelId by remember { mutableStateOf<String?>(null) }
    var selectedMissionId by remember { mutableStateOf<String?>(null) }
    var selectedStationedFleetPlanetId by remember { mutableStateOf<String?>(null) }
    // Сводка «ПОКА ВАС НЕ БЫЛО» сначала только взводится: показываем её
    // позже, когда стейт игры и OTA-загрузка полностью готовы (HUD-05).
    var offlineSummaryArmed by remember { mutableStateOf(game.offlineElapsedMs >= 5 * 60 * 1000L) }
    var showOfflineSummary by remember { mutableStateOf(false) }
    var debugPlanetId by remember { mutableStateOf<String?>(null) }
    var debugBiomeOverride by remember { mutableStateOf<Biome?>(null) }
    var planetPanelOpen by remember { mutableStateOf(false) }
    var visorVisible by remember { mutableStateOf(true) }
    var showProfile by remember { mutableStateOf(false) }
    var showCosmetics by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showDebugLog by remember { mutableStateOf(false) }
    var showEmpireLog by remember { mutableStateOf(false) }
    var showAlliance by remember { mutableStateOf(false) }
    var showFleetTroops by remember { mutableStateOf(false) }
    var showContracts by remember { mutableStateOf(false) }
    var showTech by remember { mutableStateOf(false) }
    // [T5] Опциональный трекер 7-шагового пролога (чип в HUD + модальный слой).
    var showPrologue by remember { mutableStateOf(false) }
    // [UX-01] 2D-реестр слотов колонии (иконка-ключ в нижнем блоке БАЗЫ).
    var showBaseSlots by remember { mutableStateOf(false) }
    // [UX-02] Сводка колоний «Империя».
    var showEmpireOverview by remember { mutableStateOf(false) }
    // [V10-01] Подтверждение выхода по системной кнопке «Назад» на корневом уровне.
    var showExitConfirm by remember { mutableStateOf(false) }
    // [V9-18] Центрированный полноэкранный диалог переименования флагмана с орбиты (`flagshipKey` -> `initialName`).
    var orbitFlagshipRenameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Быстрый вход в «ФЛОТ → ТРАНСПОРТ»: планета-цель из карточки колонии.
    var cargoRunTargetId by remember { mutableStateOf<String?>(null) }
    // [V24-04] Стартовая вкладка «ФЛОТ» из вкладки ФЛОТ на базе (1 — ТРАНСПОРТ).
    var fleetTabRequest by remember { mutableStateOf<Int?>(null) }
    // [V24-20] DEV-демо карты: только в памяти, реальный сейв не меняется.
    var galaxyDemoEnabled by remember { mutableStateOf(false) }
    // Короткое сообщение вместо ошибки (например, блок входа в демо-систему).
    var notice by remember { mutableStateOf<String?>(null) }
    // План загрузки «Флот и десант» по планетам: общий для раздела
    // и для окна отправки миссии с этой планеты-источника, чтобы десант
    // не приходилось набирать заново.
    var troopPlans by remember { mutableStateOf<Map<String, Map<TroopType, Int>>>(emptyMap()) }
    // Выбранный флагман по планетам: общий выбор для обоих окон состава.
    var flagshipPlans by remember { mutableStateOf<Map<String, ShipType>>(emptyMap()) }
    var allianceNameInput by remember { mutableStateOf("") }
    var allianceTagInput by remember { mutableStateOf("") }
    var allianceMessageInput by remember { mutableStateOf("") }
    var seenEmpireEventIds by remember { mutableStateOf(emptySet<String>()) }
    var showAdminPanel by remember { mutableStateOf(false) }
    var activeReplay by remember { mutableStateOf<BattleReplay?>(null) }
    var battleSummaryReport by remember { mutableStateOf<BattleReport?>(null) }
    // Отчёт ждёт закрытия активной модалки/шторки, не всплывая поверх действия игрока.
    var pendingBattleSummary by remember { mutableStateOf<BattleReport?>(null) }
    var battleBannerReport by remember { mutableStateOf<BattleReport?>(null) }
    // [V63g] Оставшееся видимое время жизни плашки боя (мс): не сгорает, пока открыта модалка.
    var battleBannerRemainingMs by remember { mutableLongStateOf(0L) }
    var dismissedMissionIds by remember { mutableStateOf(emptySet<String>()) }
    var dismissedReportIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val seenReportIds = remember {
        state.battleReports.map { it.battleId }.toMutableSet()
    }

    val loggedEventIds = remember { mutableSetOf<String>() }
    LaunchedEffect(Unit) {
        DevLog.info("App", "Void Alliances started: planets=${state.planets.size}, systems=${state.systems.size}")
    }
    LaunchedEffect(state.empireEvents) {
        state.empireEvents.filterNot(::isEmptyOfflineSummaryEvent).forEach { evt ->
            if (loggedEventIds.add(evt.id)) {
                DevLog.info("Empire", "${evt.kind.name}: ${evt.title}${if (evt.detail.isNotBlank()) " — ${evt.detail}" else ""}")
            }
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    // Все таймеры миссий и строек живут в серверных метках, поэтому HUD обязан
    // считать время по часам сервера. После ускорения симуляции serverTimestamp
    // законно опережает реальные часы, и системные часы давали таймеры на часы вперёд.
    var lastStateWallMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.serverTimestamp) {
        lastStateWallMs = System.currentTimeMillis()
    }
    // Игровые часы идут со скоростью сервера: на 5x/20x/60x таймеры, флоты и
    // орбиты не отстают от симуляции и не дёргаются между снимками.
    val now = state.serverTimestamp +
        ((System.currentTimeMillis() - lastStateWallMs).coerceAtLeast(0L) * state.timeScale).toLong()

    LaunchedEffect(Unit) {
        while (true) {
            runCatching { game.getPlayerState() }
            delay(500)
        }
    }
    // [V63d] Точечная синхронизация на границе прибытия / конца орбитальной
    // процедуры флота: смена `IN_TRANSIT -> ARRIVED` проходит без 500-мс задержки.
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
        } else if (deltaRealMs in 1L..800L) {
            delay(deltaRealMs + 16L)
            runCatching { game.getPlayerState() }
        }
    }
    LaunchedEffect(state.battleReports) {
        val newest = state.battleReports.lastOrNull {
            it.battleId !in seenReportIds && it.battleId !in dismissedReportIds
        }
        state.battleReports.forEach { seenReportIds += it.battleId }
        if (newest != null) {
            DevLog.info("Battle", "Report ${newest.battleId}: winner=${newest.winnerId ?: "none"}, captured=${newest.isPlanetCaptured}")
            TacticalAudioEngine.play(TacticalSound.ALERT_PING)
            battleBannerReport = newest
            battleBannerRemainingMs = BATTLE_BANNER_DURATION_MS
            if (newest.isPlanetCaptured) {
                val capturedPlanet = state.planet(newest.planetId)
                if (capturedPlanet != null) {
                    selectedPlanetId = capturedPlanet.id
                    selectedSystemId = capturedPlanet.systemId
                    selectedSlotId = null
                    planetPanelOpen = false
                    selectedRemotePlanetId = null
                    selectedAnomalyId = null
                    // [V20-07] База открывается с плавным подлётом камеры.
                    // [V27-01] Из боя/карты сцена системы уже снята: сразу целевой кадр.
                    baseEntrySnap = true
                    baseLeaving = false
                    systemPullBackToken = 0
                    systemResetToken = 0
                    baseApproachToken++
                    scale = MapScale.BASE
                }
            }
            // [V62e-8] Без промежуточного авто-попапа: кликабельная плашка
            // «БОЙ ЗАВЕРШЁН · ОТЧЁТ» ведёт сразу в единый экран «ОТЧЁТ | ЗАПИСЬ».
        }
    }
    LaunchedEffect(error) {
        if (error != null) {
            delay(3500)
            error = null
        }
    }
    // После потери/смены владения выбранная планета может больше не принадлежать игроку.
    // Не позволяем UI показывать чужую планету как свою и переключаемся на ближайшую свою.
    LaunchedEffect(state.planets, state.player.id) {
        val selected = selectedPlanetId?.let { state.planet(it) }
        if (selected == null || selected.ownerId != state.player.id) {
            val fallback = state.planets.firstOrNull { it.ownerId == state.player.id }
            if (fallback != null) {
                selectedPlanetId = fallback.id
                selectedSystemId = fallback.systemId
            }
        }
    }

    val ownedPlanetIds = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.map { it.id }.toSet()
    }
    val ownPlanet = selectedPlanetId
        ?.let { state.planet(it) }
        ?.takeIf { it.id in ownedPlanetIds }
        ?: state.planets.firstOrNull { it.id in ownedPlanetIds }
    LaunchedEffect(ownPlanet?.id) {
        selectedSlotId = null
    }
    // [17a] На БАЗЕ слот и инфо-карточка живут в закреплённой Split-панели,
    // поэтому шторка из-за них не открывается: она осталась для СИСТЕМЫ,
    // карточек объектов и логистических вылетов.
    val drawerOpen = visorVisible && ownPlanet != null && (
        (scale != MapScale.BASE && (selectedSlotId != null || planetPanelOpen)) ||
            selectedRemotePlanetId != null ||
            selectedAnomalyId != null ||
            selectedCitadelId != null ||
            selectedMissionId != null ||
            selectedStationedFleetPlanetId != null
        )
    val modalOpen = showSettings || showProfile || showCosmetics || battleSummaryReport != null ||
        activeReplay != null || showEmpireLog || showAlliance || showFleetTroops || showContracts || showTech ||
        showDebugLog || showAdminPanel || showOfflineSummary ||
        showPrologue || showBaseSlots || showEmpireOverview || orbitFlagshipRenameTarget != null ||
        showExitConfirm || !state.profileInitialized
    val overlayOpen = modalOpen || drawerOpen
    // [V63g] Центральная плашка боя держится гарантированные 10 с реального ВИДИМОГО показа:
    // таймер не сгорает, пока плашка скрыта за модалкой/DEV MENU, и не сбрасывается на смене фаз флота.
    val battleBannerVisible = battleBannerReport != null &&
        visorVisible && battleSummaryReport == null && activeReplay == null && !modalOpen
    LaunchedEffect(battleBannerReport?.battleId, battleBannerVisible) {
        val reportId = battleBannerReport?.battleId ?: return@LaunchedEffect
        if (!battleBannerVisible) return@LaunchedEffect
        val waitMs = battleBannerRemainingMs.coerceAtLeast(0L)
        if (waitMs <= 0L) {
            if (battleBannerReport?.battleId == reportId) {
                battleBannerReport = null
            }
            return@LaunchedEffect
        }
        val startedAt = android.os.SystemClock.elapsedRealtime()
        try {
            delay(waitMs)
            if (battleBannerReport?.battleId == reportId) {
                battleBannerRemainingMs = 0L
                battleBannerReport = null
            }
        } finally {
            if (battleBannerReport?.battleId == reportId) {
                val elapsed = (android.os.SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
                battleBannerRemainingMs = (waitMs - elapsed).coerceAtLeast(0L)
            }
        }
    }
    // Отложенный отчёт боя открывается сам только после закрытия чужих модалок/шторки.
    LaunchedEffect(pendingBattleSummary, overlayOpen, activeReplay) {
        val pending = pendingBattleSummary
        if (pending != null && activeReplay == null && !overlayOpen) {
            battleSummaryReport = pending
            pendingBattleSummary = null
        }
    }
    // Сводка офлайна ждёт полной готовности стейта и загрузки: никогда не
    // появляется поверх «ЗАГРУЗКА ДАННЫХ» с нулями `+0 M · +0 G · +0 C`.
    val gameStateReady = state.serverTimestamp > 0L && state.systems.isNotEmpty()
    LaunchedEffect(gameStateReady, offlineSummaryArmed) {
        if (gameStateReady && offlineSummaryArmed) {
            showOfflineSummary = true
            offlineSummaryArmed = false
        }
    }
    // Пролог-обучение: отметки по осмотру карты и склада своей планеты.
    LaunchedEffect(scale, state.profileInitialized) {
        if (scale != MapScale.BASE && state.profileInitialized) {
            runCatching { game.markPrologueStep(PrologueStep.SYSTEM_MAP) }
        }
    }
    LaunchedEffect(drawerOpen, state.profileInitialized) {
        if (drawerOpen && state.profileInitialized) {
            runCatching { game.markPrologueStep(PrologueStep.PLANET_STOCK) }
        }
    }
    val debugBasePlanet = debugPlanetId?.let { state.planet(it) } ?: ownPlanet
    val debugViewPlanet = debugBasePlanet?.let { planet ->
        debugBiomeOverride?.let { planet.copy(biome = it) } ?: planet
    }
    val activeSystemId = selectedSystemId ?: ownPlanet?.systemId ?: state.systems.firstOrNull()?.id
    val safeInsets = WindowInsets.safeDrawing.union(WindowInsets.displayCutout)
    val activePalette = StarlightVisorPalette
    val accent = activePalette.accent
    val balanceConfig = state.balanceConfig
    val highestHq = state.planets
        .filter { it.ownerId == state.player.id }
        .maxOfOrNull { it.hqLevel } ?: 0
    val flagshipRules = balanceConfig.flagship
    val empireFlagshipCount = remember(state) { FleetLoadout.empireFlagshipCount(state) }
    // Глобальный лимит носителей на профиль: по ШТАБУ и технологии флота.
    val flagshipLimit = remember(state, balanceConfig.flagshipLimit) {
        FleetLoadout.empireFlagshipLimit(state, balanceConfig.flagshipLimit)
    }
    // Тумблер щита новичка в профиле: доступен, пока щит ещё может
    // действовать, и показывает ручное снятие из PlayerProfile.
    val rookieShield = RookieShield.toggleState(
        playerCreatedAt = state.player.createdAt,
        now = now,
        hqLevel = highestHq,
        disabledManually = state.player.rookieShieldDisabledManually,
        rules = balanceConfig.rookie,
    )
    // Сводка бонусов и колоний считается по тем же формулам, что и на сервере.
    val commander = remember(state, balanceConfig) { state.commanderProfile(balanceConfig) }
    val uiState = remember(state, dismissedMissionIds) {
        if (dismissedMissionIds.isEmpty()) state
        else state.copy(fleets = state.fleets.filterNot { it.missionId in dismissedMissionIds })
    }
    LaunchedEffect(uiState.fleets) {
        if (selectedMissionId != null && uiState.fleets.none { it.missionId == selectedMissionId }) {
            selectedMissionId = null
        }
    }
    LaunchedEffect(uiState.planets) {
        if (selectedStationedFleetPlanetId != null) {
            val planet = uiState.planet(selectedStationedFleetPlanetId!!)
            if (planet == null || planet.stationedFleet.values.none { it > 0 }) {
                selectedStationedFleetPlanetId = null
            }
        }
    }

    fun clearSelection() {
        selectedSlotId = null
        planetPanelOpen = false
        selectedRemotePlanetId = null
        selectedAnomalyId = null
        selectedMissionId = null
        selectedStationedFleetPlanetId = null
    }

    /** [V50] Отлёт камеры с планеты: HUD-плашки ждут конца движения. */
    fun beginPlanetDeparture() {
        planetDepartureActive = true
        val token = ++planetDepartureToken
        scope.launch {
            delay(PLANET_DEPARTURE_MS)
            if (planetDepartureToken == token) planetDepartureActive = false
        }
    }

    /** [V55] Выход из планетарного зума СИСТЕМЫ в обзор `(0, 0, 0)` немедленно в тот же кадр. */
    fun closePlanetFocus() {
        if (scale != MapScale.SYSTEM) {
            clearSelection()
            return
        }
        val leavingRemote = selectedRemotePlanetId
        val wasFocused = leavingRemote != null || approachPlanetId != null || pendingRemoteExitId != null
        approachPlanetId = null
        pendingRemoteExitId = null
        remoteExitToken++
        clearSelection()
        if (wasFocused) {
            // [V55] Немедленный плавный отлёт камеры в Overview в тот же кадр без паузы.
            systemPullBackToken++
            beginPlanetDeparture()
        } else {
            systemResetToken++
        }
    }

    val appHaptics = LocalHapticFeedback.current
    val seenRaidIds = remember { mutableSetOf<String>() }
    LaunchedEffect(state.activeRaids) {
        val hasNewRaid = state.activeRaids.any { it.id !in seenRaidIds && it.arrivesAt > now }
        state.activeRaids.forEach { if (it.id !in seenRaidIds) seenRaidIds += it.id }
        if (hasNewRaid) {
            TacticalAudioEngine.play(TacticalSound.ALERT_PING)
        }
    }

    fun run(successSound: TacticalSound? = null, block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }
                .onSuccess {
                    if (successSound != null) {
                        TacticalAudioEngine.play(successSound)
                        if (PlanetLightSettings.vibrationEnabled) {
                            appHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                }
                .onFailure { err ->
                    val msg = (err as? GameException)?.message ?: err.message ?: "Неизвестная ошибка"
                    DevLog.warn("Action", msg)
                    TacticalAudioEngine.play(TacticalSound.ALERT_PING)
                    error = msg
                }
        }
    }

    /**
     * [V20-07] Открыть Split-экран колонии с плавным 3D-подлётом.
     *
     * Из режима СИСТЕМА камера сначала летит к планете ([BASE_FLY_IN_MS]), и
     * только на хвосте подлёта открывается база, где сфера продолжает
     * приближение, а маркеры и правая панель выезжают внахлёст.
     */
    fun openBaseFor(planetId: String, instant: Boolean = false) {
        val target = state.planet(planetId) ?: return
        // [V38-03] БАЗА уже открыта на этой колонии: повторный тап по сфере или
        // вход из списка не трогает камеру. Раньше `snapToBase` ставил кадр
        // прыжком, и планета с маркерами слотов дёргалась.
        if (scale == MapScale.BASE &&
            selectedSystemId == target.systemId &&
            ownPlanet?.id == target.id
        ) {
            return
        }
        val crossingSystem = selectedSystemId != target.systemId
        baseLeaving = false
        // [V50] Новый вход отменяет хвост прошлого отлёта и любые токены сброса системы.
        pendingRemoteExitId = null
        remoteExitToken++
        planetDepartureActive = false
        planetDepartureToken++
        systemPullBackToken = 0
        systemResetToken = 0
        approachPlanetId = null
        // [V26-03] Целевая колония и её система фиксируются до смены режима:
        // вход из ИМПЕРИИ/ГАЛАКТИКИ всегда открывает систему этой колонии.
        selectedPlanetId = target.id
        selectedSystemId = target.systemId
        clearSelection()
        if (scale == MapScale.BASE) {
            // [V63e] Смена колонии на уже открытой БАЗЕ: в одной системе —
            // плавный дуговой перелёт, между системами — мгновенный снап с
            // синхронным списком планет и перепроекцией пинов.
            baseEntrySnap = crossingSystem
            basePanelVisible = true
        } else if (!instant && scale == MapScale.SYSTEM) {
            baseEntrySnap = false
            approachPlanetId = target.id
            scope.launch {
                delay(BASE_FLY_IN_MS)
                // Переход прерываем: если игрок за это время ушёл из системы
                // (ГАЛАКТИКА, карточка объекта), Split-экран не открывается.
                if (scale != MapScale.SYSTEM) return@launch
                if (approachPlanetId == target.id) approachPlanetId = null
                baseApproachToken++
                scale = MapScale.BASE
            }
        } else {
            // [V63e] Мгновенный атомарный вход (ИМПЕРИЯ/ГАЛАКТИКА/ТЕХНОЛОГИИ → БАЗА):
            // камера, `MapScale.BASE`, `selectedPlanetId`, панель БАЗЫ и пины
            // переключаются в одном состоянии без 0.5-с рассинхрона со старым HUD.
            baseEntrySnap = true
            basePanelVisible = true
            baseApproachToken++
            scale = MapScale.BASE
        }
    }

    /**
     * [V20-07] Возврат с базы в систему: панель уезжает вправо, маркеры гаснут,
     * затем камера системы плавно отходит к обзору звезды.
     */
    fun leaveBaseForSystem() {
        if (scale != MapScale.BASE) return
        // [V48] Пины построек (2D/3D) гаснут в первом же кадре ухода.
        baseLeaving = true
        approachPlanetId = null
        basePanelVisible = false
        scope.launch {
            delay(BASE_EXIT_MS)
            if (scale == MapScale.BASE) {
                // [V36-01] Карточка планеты и выбранный слот на БАЗЕ дровер
                // не открывают, но их флаги живут дальше. Без сброса на
                // кадре выхода в СИСТЕМУ дровер выезжал одновременно с
                // отлётом камеры, а `systemCameraFocus` снова тянул зум на
                // планету: два движения в одном кадре давали рывок.
                // Снимаем выбор в том же снимке, что и смену режима, поэтому
                // промежуточного кадра с открытой панелью нет.
                clearSelection()
                // [V36-01] Мгновенная посадка одноразовая: сбрасываем защёлку
                // на выходе, чтобы следующий сброс камеры не поставил кадр
                // прыжком.
                baseEntrySnap = false
                scale = MapScale.SYSTEM
                systemPullBackToken++
                beginPlanetDeparture()
            }
            baseLeaving = false
        }
    }

    /** [V24-07] Тап по планете на карте системы: диск 3D-сцены или подпись. */
    fun onPlanetFromMap(planet: Planet) {
        selectedSystemId = planet.systemId
        val isOwnColony = planet.id in ownedPlanetIds ||
            state.planet(planet.id)?.ownerId == state.player.id
        if (isOwnColony) {
            openBaseFor(planet.id)
        } else {
            // [V50] Тап по уже открытой планете не сбрасывает фокус и шторку.
            if (drawerOpen && scale == MapScale.SYSTEM && selectedRemotePlanetId == planet.id) return
            clearSelection()
            approachPlanetId = null
            pendingRemoteExitId = null
            remoteExitToken++
            planetDepartureActive = false
            planetDepartureToken++
            // [V48] Чужая/нейтральная планета идёт в тот же планетарный 3D-зум,
            // что и своя: камера, свет, наклон, масштаб и спин едины.
            selectedRemotePlanetId = planet.id
        }
    }

    /**
     * [V24-08] Единая лестница системной кнопки «Назад».
     * Возвращает `true`, если событие уже обработано.
     */
    fun dismissTopLayer(): Boolean {
        // 1) Любой диалог / модалка — закрыть верхний слой.
        if (showExitConfirm) {
            showExitConfirm = false
            return true
        }
        if (activeReplay != null) {
            val replay = activeReplay
            if (replay != null) {
                seenReportIds += replay.report.battleId
                if (replay.report.battleId !in dismissedReportIds) {
                    dismissedReportIds = dismissedReportIds + replay.report.battleId
                }
                if (battleBannerReport?.battleId == replay.report.battleId) {
                    battleBannerReport = null
                    battleBannerRemainingMs = 0L
                }
            }
            activeReplay = null
            battleSummaryReport = null
            pendingBattleSummary = null
            return true
        }
        if (battleSummaryReport != null) {
            val report = battleSummaryReport
            if (report != null) {
                seenReportIds += report.battleId
                if (report.battleId !in dismissedReportIds) {
                    dismissedReportIds = dismissedReportIds + report.battleId
                }
                if (battleBannerReport?.battleId == report.battleId) {
                    battleBannerReport = null
                    battleBannerRemainingMs = 0L
                }
            }
            battleSummaryReport = null
            return true
        }
        if (showAdminPanel) { showAdminPanel = false; return true }
        // Профиль нового мира закрыть нельзя: без него игра не начинается.
        if (!state.profileInitialized) return true
        if (showProfile) { showProfile = false; return true }
        if (showCosmetics) { showCosmetics = false; return true }
        if (showSettings) { showSettings = false; return true }
        if (showAlliance) { showAlliance = false; return true }
        if (showContracts) { showContracts = false; return true }
        if (showTech) { showTech = false; return true }
        if (showFleetTroops) { showFleetTroops = false; cargoRunTargetId = null; return true }
        if (showDebugLog) { showDebugLog = false; return true }
        if (showEmpireLog) { showEmpireLog = false; return true }
        if (showOfflineSummary) { showOfflineSummary = false; return true }
        if (showPrologue) { showPrologue = false; return true }
        if (showBaseSlots) { showBaseSlots = false; return true }
        if (showEmpireOverview) { showEmpireOverview = false; return true }
        if (orbitFlagshipRenameTarget != null) { orbitFlagshipRenameTarget = null; return true }
        // 2) Шторка действий или фокус объекта.
        // [A4] Закрытие панели в `СИСТЕМЕ` возвращает камеру в центр звезды.
        if (drawerOpen) {
            // [V50] Выход из планетарного зума: шторка уезжает до отлёта,
            // камера идёт плавным отлётом в Overview `(0, 0, 0)`.
            if (scale == MapScale.SYSTEM && (selectedRemotePlanetId != null || approachPlanetId != null)) {
                closePlanetFocus()
            } else {
                clearSelection()
                if (scale == MapScale.SYSTEM) systemResetToken++
            }
            return true
        }
        return false
    }

    // [A4/V48] Вход в `СИСТЕМУ` из `ГАЛАКТИКИ` возвращает камеру жёстко в
    // обзор. Выход из `БАЗЫ` идёт тем же плавным отлётом к Overview, поэтому
    // жёсткий сброс в этом переходе не срабатывает.
    LaunchedEffect(scale) {
        if (scale == MapScale.BASE) baseLeaving = false
        if (scale == MapScale.SYSTEM && lastScaleForReset != MapScale.BASE) {
            systemResetToken++
        }
        lastScaleForReset = scale
    }

    // [V24-08] Один обработчик вместо трёх конкурирующих `BackHandler`:
    // модалка → шторка → БАЗА → СИСТЕМА → ГАЛАКТИКА → подтверждение выхода.
    // Вложенные модалки со своим `BackHandler` по-прежнему закрываются первыми.
    BackHandler(enabled = true) {
        if (dismissTopLayer()) return@BackHandler
        when (scale) {
            MapScale.BASE -> leaveBaseForSystem()
            MapScale.SYSTEM -> {
                if (selectedRemotePlanetId != null || approachPlanetId != null || pendingRemoteExitId != null) {
                    // [V50] С планетарного зума BackHandler возвращает в Overview.
                    closePlanetFocus()
                } else {
                    approachPlanetId = null
                    clearSelection()
                    scale = MapScale.GALAXY
                }
            }
            MapScale.GALAXY -> showExitConfirm = true
        }
    }

    // Короткое служебное сообщение живёт 2 с и не требует закрытия.
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2_000L)
            notice = null
        }
    }

    fun focusMissionFromOps(missionId: String) {
        val mission = state.fleets.firstOrNull { it.missionId == missionId } ?: return
        val missionSystemId = when {
            mission.targetAnomalyId != null -> state.anomaly(mission.targetAnomalyId)?.systemId
            mission.status == MissionStatus.RETURNING -> state.planet(mission.originPlanetId)?.systemId
            else -> mission.targetPlanetId?.let { state.planet(it)?.systemId }
                ?: state.planet(mission.originPlanetId)?.systemId
        }
        hudOpsExpanded = false
        clearSelection()
        approachPlanetId = null
        baseLeaving = false
        if (missionSystemId != null) {
            selectedSystemId = missionSystemId
        }
        if (scale != MapScale.SYSTEM) {
            scale = MapScale.SYSTEM
        }
        selectedMissionId = missionId
    }

    fun collectMissionSafely(missionId: String) {
        scope.launch {
            runCatching { game.collectMission(missionId) }
                .onSuccess { dismissedMissionIds = dismissedMissionIds + missionId }
                .onFailure { err ->
                    val gameErr = err as? GameException
                    val isMissing = gameErr?.code == GameErrorCode.NOT_FOUND ||
                        (err.message?.contains("не найдена", ignoreCase = true) == true)
                    if (isMissing) {
                        dismissedMissionIds = dismissedMissionIds + missionId
                    } else {
                        error = gameErr?.message ?: err.message
                    }
                }
        }
    }

    // [V20-07] Подлёт к планете перед открытием базы: панели ещё нет,
    // камера ведёт планету в левую половину экрана.
    LaunchedEffect(scale, baseApproachToken) {
        if (scale != MapScale.BASE) {
            basePanelVisible = false
            return@LaunchedEffect
        }
        // [V63e] При мгновенном входе (ИМПЕРИЯ/ГАЛАКТИКА/межсистемное `< >`)
        // панель БАЗЫ уже видна в том же кадре — без мигания и 60-мс задержки.
        if (baseEntrySnap) {
            basePanelVisible = true
            return@LaunchedEffect
        }
        if (!basePanelVisible) {
            delay(BASE_PANEL_DELAY_MS)
            // [V23-01] Игрок мог вернуться в систему раньше: панель не должна
            // выехать на кадр при уже начавшемся отлёте.
            if (scale == MapScale.BASE) basePanelVisible = true
        }
    }

    // [V48] Единый планетарный 3D-зум для ЛЮБОЙ выбранной планеты: своя
    // колония на БАЗЕ, подход к своей колонии и чужая/нейтральная планета в
    // СИСТЕМЕ используют один и тот же режим рендерера (`basePlanetId`).
    // [V50] Единый источник истины для чужой планеты: шапка шторки, тело
    // карточки и `basePlanetId` 3D-рендерера читают один и тот же id.
    val selectedRemotePlanet = selectedRemotePlanetId?.let { state.planet(it) }
    LaunchedEffect(state.planets, activeSystemId) {
        val id = selectedRemotePlanetId ?: return@LaunchedEffect
        val planet = state.planet(id)
        if (planet == null || (scale == MapScale.SYSTEM && planet.systemId != activeSystemId)) {
            selectedRemotePlanetId = null
        }
    }
    val focusedPlanetId: String? = when (scale) {
        MapScale.BASE -> ownPlanet?.id
        // [V50] Пока шторка чужой планеты уезжает, фокус и 3D-сфера остаются на ней.
        MapScale.SYSTEM -> approachPlanetId ?: selectedRemotePlanet?.id ?: pendingRemoteExitId
        else -> null
    }
    val focusedPlanetOwned = focusedPlanetId != null && focusedPlanetId in ownedPlanetIds
    val basePinsVisible = focusedPlanetOwned && scale == MapScale.BASE && !baseLeaving
    val systemCameraFocus = when {
        scale != MapScale.SYSTEM -> null
        selectedMissionId != null -> SystemCameraFocus.MissionFocus(selectedMissionId!!)
        selectedStationedFleetPlanetId != null -> SystemCameraFocus.StationedFleetFocus(selectedStationedFleetPlanetId!!)
        else -> null
    }

    // [HUD v2.1] Экран «Галактика»: фильтры слоёв и мостик к жестам карты
    // (`ДОМ`, поиск, закладки) живут в HUD, а рисует их по-прежнему карта.
    val galaxyMapActions = remember { GalaxyMapActions() }
    // [V47] «Галактика» — три взаимоисключающие вкладки слоёв.
    var galaxyShowCosmos by remember { mutableStateOf(true) }
    var galaxyShowAlliances by remember { mutableStateOf(false) }
    var galaxyShowActivity by remember { mutableStateOf(false) }
    // [A1-fix] Сплэш/проверка обновлений: плавающий тюнер на это время скрыт.
    var splashVisible by remember { mutableStateOf(true) }

    // [V44e] Тап по фону открывает параметры текущей сцены.
    tunerPicker.sceneTarget = {
        when (scale) {
            MapScale.BASE -> TunerTarget.SCENE_BASE
            MapScale.GALAXY -> TunerTarget.SCENE_GALAXY
            else -> TunerTarget.SCENE_SYSTEM
        }
    }
    CompositionLocalProvider(
        LocalVisorPalette provides activePalette,
        // [V41] Глубокие слои (панель БАЗА, пины планеты) читают тумблер отсюда.
        LocalHudChromeV41 provides hudChromeV41,
        // [V44] Конфиг тюнера для HUD, меню, карты и 3D-сцены.
        LocalHudTuner provides hudTunerConfig,
        // [V45] Колбэк обновления конфига для drag-режима тюнера.
        LocalHudTunerUpdate provides updateHudTuner,
        // [V44e] Состояние режима `🎯 ВЫБОР` для всех помеченных блоков HUD.
        LocalTunerPicker provides tunerPicker,
    ) {
    Box(modifier.fillMaxSize().background(VisorColors.Void)) {
        // --- 0. Холодный запуск: Key Art поверх всего (zIndex 90f) ---
        // Слой объявлен первым по порядку отрисовки (zIndex 90f), но его
        // `BackHandler` регистрируется в конце файла — см. вызов ниже. ---
        // --- 1. Слой OpenGL-сцены и карты (zIndex 0f..2f) ---
            // [V63d] Держим 3D-сцену системы и её буферы проекций живыми постоянно
            // (на ГАЛАКТИКЕ рендер ставится на паузу `0 FPS`, но EGL-контекст,
            // шейдеры и текстуры остаются тёплыми): переходы ГАЛАКТИКА -> СИСТЕМА,
            // смена системы и СИСТЕМА -> БАЗА идут без 0.3–0.5 с пустого космоса.
            val projection = remember { ScreenProjection(96) }
            val labelProjection = remember { ScreenProjection(96) }
            val baseProjection = remember { ScreenProjection(32) }
            val density = LocalDensity.current.density
            Box(Modifier.fillMaxSize()) {
                StarfieldBackdrop(Modifier.fillMaxSize().zIndex(-1f))
                StarSystem3DView(
                    state = uiState,
                    accent = accent,
                    projection = projection,
                    systemId = activeSystemId,
                    cameraFocus = if (focusedPlanetId != null) null else systemCameraFocus,
                    now = now,
                    onBackgroundTap = {
                        if (focusedPlanetId == null && pendingRemoteExitId == null) {
                            approachPlanetId = null
                            clearSelection()
                        }
                    },
                    onPlanetTap = { planet ->
                        if (focusedPlanetId == null || planet.id != focusedPlanetId) {
                            onPlanetFromMap(planet)
                        }
                    },
                    onAnomalyTap = { anomaly ->
                        if (focusedPlanetId == null && pendingRemoteExitId == null) {
                            clearSelection()
                            selectedAnomalyId = anomaly.id
                        }
                    },
                    suppressBackgroundTap = focusedPlanetId != null || pendingRemoteExitId != null,
                    renderPaused = modalOpen || scale == MapScale.GALAXY,
                    pullBackToken = if (scale == MapScale.BASE || focusedPlanetId != null) 0 else systemPullBackToken,
                    systemResetToken = if (scale == MapScale.BASE || focusedPlanetId != null) 0 else systemResetToken,
                    pullBackPlanetId = focusedPlanetId ?: ownPlanet?.id,
                    basePlanetId = focusedPlanetId,
                    basePlanetOverride = if (scale == MapScale.BASE && focusedPlanetOwned &&
                        debugViewPlanet != null && debugViewPlanet.id == ownPlanet?.id) debugViewPlanet else null,
                    baseProjection = baseProjection,
                    basePinsVisible = basePinsVisible,
                    labelProjection = labelProjection,
                    labelDensity = density,
                    baseApproachToken = baseApproachToken,
                    baseSnap = baseEntrySnap,
                    baseScreenShiftNdc = BASE_SCREEN_SHIFT_NDC,
                    autoRotate = scale != MapScale.BASE,
                    tuner = hudTunerConfig,
                    modifier = Modifier.fillMaxSize().zIndex(0f),
                )
                when (scale) {
                    MapScale.GALAXY -> {
                        // [QA-07] Непрозрачная подложка кадра перекрывает паузированную
                        // 3D-сцену системы без пересоздания GL-поверхности.
                        Box(Modifier.fillMaxSize().background(VisorColors.Void).zIndex(1.5f))
                        StarfieldBackdrop(Modifier.fillMaxSize().zIndex(1.6f))
                        val demoState = if (galaxyDemoEnabled) {
                            remember { demoGalaxyGameState(GALAXY_DEMO_SYSTEM_COUNT) }
                        } else {
                            null
                        }
                        GalaxyMapLayer(
                            state = demoState ?: uiState,
                            accent = accent,
                            selectedSystemId = activeSystemId,
                            demoMode = demoState != null,
                            demoTotal = GALAXY_DEMO_SYSTEM_COUNT,
                            showCosmos = galaxyShowCosmos,
                            showAlliances = galaxyShowAlliances,
                            showActivity = galaxyShowActivity,
                            actions = galaxyMapActions,
                            hudScale = HudScalePrefs.factor(hudScalePercent),
                            gesturesEnabled = !modalOpen,
                            onSystem = { system ->
                                if (demoState != null) {
                                    notice = "Демо-режим: вход в систему отключён"
                                } else {
                                    selectedSystemId = system.id
                                    clearSelection()
                                    scale = MapScale.SYSTEM
                                }
                            },
                            onCitadel = { citadel ->
                                clearSelection()
                                selectedCitadelId = citadel.id
                            },
                            showLabels = visorVisible && (!overlayOpen || selectedAnomalyId != null),
                            now = now,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(2f),
                        )
                    }
                    MapScale.SYSTEM -> {
                        val showMapLabels = visorVisible && !overlayOpen &&
                            focusedPlanetId == null && pendingRemoteExitId == null &&
                            !planetDepartureActive && systemCameraFocus == null &&
                            selectedSlotId == null && selectedAnomalyId == null
                        val mapLabelsAlpha by animateFloatAsState(
                            targetValue = if (showMapLabels) 1f else 0f,
                            animationSpec = tween(durationMillis = if (showMapLabels) 140 else 180),
                            label = "systemMapLabelsAlpha",
                        )
                        if (mapLabelsAlpha > 0.01f) {
                            SystemMapLayer(
                                state = uiState,
                                accent = accent,
                                systemId = activeSystemId,
                                onPlanet = { planet -> onPlanetFromMap(planet) },
                                onAnomaly = { anomaly ->
                                    clearSelection()
                                    selectedAnomalyId = anomaly.id
                                },
                                onMission = { mission ->
                                    clearSelection()
                                    selectedMissionId = mission.missionId
                                },
                                onStationedFleet = { planet ->
                                    clearSelection()
                                    selectedStationedFleetPlanetId = planet.id
                                },
                                projection = labelProjection,
                                backdrop = false,
                                selectedAnomalyId = selectedAnomalyId,
                                selectedMissionId = selectedMissionId,
                                selectedStationedFleetPlanetId = selectedStationedFleetPlanetId,
                                showLabels = true,
                                labelInsets = safeInsets,
                                now = now,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = mapLabelsAlpha }
                                    .zIndex(2.1f),
                            )
                        }
                        if (visorVisible && approachPlanetId == null && !planetDepartureActive &&
                            pendingRemoteExitId == null && (!overlayOpen || selectedAnomalyId != null)
                        ) {
                            SystemAnomalyHoloLayer(
                                state = uiState,
                                systemId = activeSystemId,
                                projection = projection,
                                selectedAnomalyId = selectedAnomalyId,
                                hideSelectedLabel = drawerOpen,
                                onAnomaly = { anomaly ->
                                    clearSelection()
                                    selectedAnomalyId = anomaly.id
                                },
                                now = now,
                                modifier = Modifier.fillMaxSize().zIndex(2.2f),
                            )
                        }
                    }
                    MapScale.BASE -> {
                        val planet = ownPlanet
                        if (planet != null && !baseLeaving) {
                            PlanetBaseMedallionOverlay(
                                planet = planet,
                                selectedSlotId = selectedSlotId,
                                onSlotSelected = { slotId ->
                                    baseTab = BasePlanetTab.BUILDINGS
                                    selectedSlotId = slotId
                                    planetPanelOpen = false
                                    selectedRemotePlanetId = null
                                    selectedAnomalyId = null
                                },
                                onPlanetSelected = {
                                    selectedSlotId = null
                                    selectedRemotePlanetId = null
                                    selectedAnomalyId = null
                                    planetPanelOpen = true
                                    baseTab = BasePlanetTab.INFO
                                },
                                now = now,
                                accent = accent,
                                projection = baseProjection,
                                techTree = state.techTree,
                                backdrop = false,
                                // [V63d] 2D-пины готовы сразу на первом кадре БАЗЫ без ожидания панели.
                                showCallouts = visorVisible && !modalOpen && !baseLeaving,
                                showInfoButton = false,
                                drawerOpen = drawerOpen,
                                labelInsets = safeInsets,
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
            if (hudChromeV41 && visorVisible) {
                // [V41-polish2] Открытая правая панель `БАЗЫ` или шторка действий
                // закрывает нижний правый клин: он больше не лежит под панелью.
                VisorEdges(
                    modifier = Modifier.zIndex(3f),
                    hideBottomRight = drawerOpen || (scale == MapScale.BASE && basePanelVisible),
                    // [A1-visual] Разрыв нижнего канта считается в масштабе HUD.
                    userScale = HudScalePrefs.factor(hudScalePercent),
                )
            }

            // --- 2. Основной адаптивный HUD визора поверх OpenGL-сцены (zIndex 10f) ---
            val ownedPlanets = state.planets.filter { it.ownerId == state.player.id }
            val ownedPlanetIds = remember(ownedPlanets) { ownedPlanets.mapTo(HashSet()) { it.id } }
            val ownedSystems = remember(state.systems, ownedPlanets) {
                state.systems.filter { sys -> ownedPlanets.any { it.systemId == sys.id } }
            }
            val homeSystemId = ownedPlanets.firstOrNull()?.systemId ?: state.systems.firstOrNull()?.id
            val empireAlertLevel = remember(ownedPlanets, state.activeRaids, now) {
                computeEmpireAlertLevel(ownedPlanets, ownedPlanetIds, state.activeRaids, now)
            }
            val productionTooltipText = remember(scale, ownPlanet, ownedPlanets, state.player.faction, balanceConfig, state.techTree) {
                computeProductionTooltipText(scale, ownPlanet, ownedPlanets, state.player.faction, balanceConfig, state.techTree)
            }
            val unreadEmpireEvents = state.empireEvents.count {
                !isEmptyOfflineSummaryEvent(it) && it.id !in seenEmpireEventIds
            }
            val hasRaidUnread = state.empireEvents.any {
                !isEmptyOfflineSummaryEvent(it) &&
                    it.id !in seenEmpireEventIds &&
                    (it.kind == EmpireEventKind.PIRATE_RAID || it.kind == EmpireEventKind.PIRATE_RAID_WARNING)
            }
            val activeSystemName = activeSystemId?.let { state.system(it)?.name } ?: "—"
            val scaleHeaderLabel = computeScaleHeaderLabel(
                scale = scale,
                activeSystemName = activeSystemName,
                ownPlanetName = ownPlanet?.name,
                galaxyDemoEnabled = galaxyDemoEnabled,
                systemsCount = state.systems.size,
            )

            val pendingAllianceApps = state.playerAlliance()?.pendingApplications?.size ?: 0
            // [QA-08] Бейджи разделов верхнего HUD: сколько контрактов можно взять
            // и сколько технологий доступно к исследованию прямо сейчас.
            val availableContracts = computeAvailableContractsCount(state)
            val availableTech = computeAvailableTechCount(state)
            val speedLabel = SimulationSpeed.labelFor(state.timeScale)
            // [V41] Живой счётчик карточки `ФЛОТ` в нижнем доке.
            val hudFleetCount = remember(state.fleets, ownedPlanets, state.player.id) {
                computeHudFleetCount(state.fleets, ownedPlanets, state.player.id)
            }
            // [V46] Единый верхний/нижний запас от верхнего бара и блока `ОПЕРАЦИИ`:
            // HudOverlay уже добавляет `24 dp` по периметру для угловых слотов.
            val hudInsets = computeHudSafeInsets(hudTunerConfig)
            val safeTopBelowBar = hudInsets.safeTopBelowBar
            val hudTopInsetBelowBar = hudInsets.hudTopInsetBelowBar
            val safeBottomAboveOps = hudInsets.safeBottomAboveOps
            val hudBottomInsetAboveOps = hudInsets.hudBottomInsetAboveOps
            // [V41a] Один обработчик скорости для нового верхнего бара.
            val cycleSimulationSpeed: () -> Unit = {
                val nextScale = SimulationSpeed.nextScale(game.state.value.timeScale)
                val transport = game as? com.voidalliances.core.transport.LocalServerTransport
                scope.launch {
                    runCatching {
                        transport?.submitCommand(
                            com.voidalliances.core.protocol.SetSimulationSpeedCommand(scale = nextScale),
                        )
                    }
                }
            }
            if (scale == MapScale.SYSTEM) {
                // [HUD-DESIGN] Экран «Система»: слой органов управления собран в одном
                // `HudOverlay` из `ui/hud` поверх карты. Карта, 3D-сцена, данные и все
                // обработчики остаются прежними; экраны «Галактика» и «База» пока
                // используют прежний визорный HUD (их промпты — отдельно).
                val hudResources = state.empireResources()
                val navigateHud: (MapScale) -> Unit = { nextScale ->
                    if (nextScale == MapScale.BASE && ownPlanet != null) {
                        openBaseFor(ownPlanet.id)
                    } else if (nextScale == MapScale.SYSTEM) {
                        if (focusedPlanetId != null || selectedRemotePlanetId != null || approachPlanetId != null) {
                            closePlanetFocus()
                        } else if (
                            selectedAnomalyId != null || selectedCitadelId != null ||
                            selectedMissionId != null || selectedStationedFleetPlanetId != null ||
                            planetPanelOpen
                        ) {
                            clearSelection()
                            systemResetToken++
                        }
                    } else {
                        approachPlanetId = null
                        scale = nextScale
                        clearSelection()
                    }
                }
                val hudDockIcons = mapOf(
                    HudTab.GALAXY to HudIcons.NavGalaxy,
                    HudTab.SYSTEM to HudIcons.NavSystem,
                    HudTab.BASE to HudIcons.NavBase,
                )
                val hudAction: @Composable (Int, String?, Color?, () -> Unit) -> Unit =
                    { icon, badgeText, badgeColor, action ->
                        HudIconButton(
                            onClick = action,
                            badge = if (badgeText != null) badgeColor else null,
                            badgeText = badgeText,
                        ) {
                            HudGlyph(icon, 24.dp)
                        }
                    }
                if (!visorVisible) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .zIndex(10f),
                    ) {
                        VisorToggle(
                            hidden = true,
                            accent = accent,
                            onToggle = { visorVisible = true },
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                        NavDock(
                            selected = HudTab.SYSTEM,
                            icons = hudDockIcons,
                            onSelect = { tab ->
                                navigateHud(
                                    when (tab) {
                                        HudTab.GALAXY -> MapScale.GALAXY
                                        HudTab.SYSTEM -> MapScale.SYSTEM
                                        HudTab.BASE -> MapScale.BASE
                                    },
                                )
                                visorVisible = true
                            },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                } else if (hudChromeV41) {
                    // [V41a] Новый каркас «Система»: верхний бар и нижний док.
                    // Прежний HUD ниже не изменён и включается тумблером в DEV-меню.
                    HudOverlay(
                        modifier = Modifier.fillMaxSize().zIndex(10f),
                        userScale = HudScalePrefs.factor(hudScalePercent),
                        topStart = {
                            Column(
                                Modifier.padding(top = hudTopInsetBelowBar),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val v41Raid = state.activeRaids
                                    .filter { it.arrivesAt > now }
                                    .minByOrNull { it.arrivesAt }
                                if (v41Raid != null) {
                                    val raidPlanet = state.planet(v41Raid.targetPlanetId)
                                    val raidPlanetName = (raidPlanet?.name ?: v41Raid.targetPlanetId).uppercase(Locale.US)
                                    val raidIntel = RaidIntel.report(
                                        v41Raid,
                                        RaidIntel.empireScannerLevel(state.planets, state.player.id),
                                        now,
                                        raidPlanet?.name,
                                    )
                                    HudChip(
                                        text = "Налёт · $raidPlanetName · ${raidIntel.threatLabel}",
                                        accent = raidIntel.powerLabel,
                                        badge = HudTokens.BadgeAlert,
                                        compact = true,
                                        onClick = {
                                            if (raidPlanet != null) {
                                                clearSelection()
                                                selectedPlanetId = raidPlanet.id
                                                selectedSystemId = raidPlanet.systemId
                                                scale = MapScale.SYSTEM
                                                planetPanelOpen = true
                                            }
                                        },
                                    )
                                }
                                val v41Prologue = remember(state) { PrologueTracker.status(state) }
                                // [V50] ПРОЛОГ не возвращается, пока камера отлетает с планеты.
                                if (state.profileInitialized && v41Prologue.visible &&
                                    focusedPlanetId == null && pendingRemoteExitId == null && !planetDepartureActive
                                ) {
                                    // [V62a] Чип `ПРОЛОГ` — самостоятельный блок:
                                    // только `prologueChip`, старые `prologueOffsetX/Y` не суммируются.
                                    HudCalmChip(
                                        text = "ПРОЛОГ · ${v41Prologue.claimedCount}/${v41Prologue.total}",
                                        tune = hudTunerConfig.prologueChip,
                                        badge = if (v41Prologue.hasClaimable) HudTokens.BadgeAmber else null,
                                        onClick = { showPrologue = true },
                                        target = TunerTarget.PROLOGUE_CHIP,
                                    )
                                }
                            }
                        },
                        topCenter = {
                            V41HudTopBar(
                                contextLabel = scaleHeaderLabel,
                                playerTitle = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                                resources = listOf(
                                    HudChromeResource(HudAssets.ResMetal, formatAmount(hudResources.metal), "MTL", untinted = true),
                                    HudChromeResource(HudAssets.ResGas, formatAmount(hudResources.gas), "GAS", untinted = true),
                                    HudChromeResource(HudAssets.ResCrystal, formatAmount(hudResources.crystals), "CRY", untinted = true),
                                    HudChromeResource(HudAssets.ResVc, state.player.voidCores.toString(), "VC", HudTokens.BadgeAmber, untinted = true),
                                ),
                                // [V43] Строгий порядок по концептам:
                                // Контракты → Технологии → Журнал событий → Настройки.
                                // Скорость `1x` ушла в диалог `НАСТРОЙКИ`.
                                actions = buildList {
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopQuest,
                                            untinted = true,
                                            onClick = { showContracts = true },
                                            alert = availableContracts > 0,
                                            counter = availableContracts.takeIf { it > 0 }?.toString(),
                                        ),
                                    )
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopAtom,
                                            untinted = true,
                                            onClick = { showTech = true },
                                            alert = availableTech > 0,
                                            counter = availableTech.takeIf { it > 0 }?.toString(),
                                        ),
                                    )
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopLog,
                                            untinted = true,
                                            // [V43] Третья кнопка открывает игровой
                                            // `ЖУРНАЛ СОБЫТИЙ`, а не технический `DEBUG LOG`.
                                            onClick = {
                                                showEmpireLog = true
                                                seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                                            },
                                            alert = unreadEmpireEvents > 0,
                                        ),
                                    )
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopSettings,
                                            untinted = true,
                                            onClick = { showSettings = true },
                                            alert = hasRaidUnread || unreadEmpireEvents > 0,
                                        ),
                                    )
                                },
                                profileAlert = pendingAllianceApps > 0,
                                onProfileClick = { showProfile = true },
                                showSigma = true,
                                productionTooltipText = productionTooltipText,
                                onPrevContext = if (ownedSystems.size >= 2) {
                                    {
                                        val idx = ownedSystems.indexOfFirst { it.id == activeSystemId }.coerceAtLeast(0)
                                        val prev = ownedSystems[(idx - 1 + ownedSystems.size) % ownedSystems.size]
                                        selectedSystemId = prev.id
                                        ownedPlanets.firstOrNull { it.systemId == prev.id }?.let { selectedPlanetId = it.id }
                                        clearSelection()
                                        systemResetToken++
                                    }
                                } else {
                                    null
                                },
                                onNextContext = if (ownedSystems.size >= 2) {
                                    {
                                        val idx = ownedSystems.indexOfFirst { it.id == activeSystemId }.coerceAtLeast(0)
                                        val next = ownedSystems[(idx + 1) % ownedSystems.size]
                                        selectedSystemId = next.id
                                        ownedPlanets.firstOrNull { it.systemId == next.id }?.let { selectedPlanetId = it.id }
                                        clearSelection()
                                        systemResetToken++
                                    }
                                } else {
                                    null
                                },
                            )
                        },
                        topEnd = {
                            if (!overlayOpen && highestHq < balanceConfig.capture.minimumHqLevel) {
                                Column(
                                    modifier = Modifier.padding(top = hudTopInsetBelowBar),
                                    horizontalAlignment = Alignment.End,
                                ) {
                                    // [V62a] `ПРОТЕКТОРАТ` — самостоятельный блок в `HUD-ИНСПЕКТОРЕ`.
                                    HudCalmChip(
                                        text = "ПРОТЕКТОРАТ",
                                        tune = hudTunerConfig.protectorateChip,
                                        target = TunerTarget.PROTECTORATE_CHIP,
                                    )
                                }
                            }
                        },
                        bottomStart = {
                            Column(
                                Modifier.padding(bottom = hudBottomInsetAboveOps),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (!overlayOpen) {
                                    val systemBeacon = state.warpBeacons[activeSystemId]
                                    // [V63d] Скрываем плашку ВАРП-МАЯК, пока не достигнут
                                    // требуемый уровень ШТАБа; при доступности/наличии маяка
                                    // плашка аккуратно кликабельна и открывает инфо-экран маяка.
                                    if (focusedPlanetId == null &&
                                        pendingRemoteExitId == null && !planetDepartureActive
                                    ) {
                                        val isOp = systemBeacon?.isOperational(
                                            state.balanceConfig.warpBeacons.operationalIntegrityFloor,
                                        ) == true
                                        val beaconPlanet = state.planets
                                            .filter { it.ownerId == state.player.id && it.systemId == activeSystemId }
                                            .maxByOrNull { it.hqLevel }
                                        val reqHq = state.balanceConfig.warpBeacons.requiredHqLevel
                                        val maxHqInSystem = beaconPlanet?.hqLevel ?: 0
                                        val beaconAvailable = beaconPlanet != null && maxHqInSystem >= reqHq
                                        if (systemBeacon != null || beaconAvailable) {
                                            val beaconAccent = when {
                                                systemBeacon == null -> HudTokens.BorderActive
                                                isOp -> HudTokens.BorderActive
                                                else -> HudTokens.BadgeAmber
                                            }
                                            val beaconLabel = when {
                                                systemBeacon == null -> "ВАРП-МАЯК · ПОСТРОИТЬ"
                                                isOp -> "ВАРП-МАЯК · АКТИВЕН"
                                                else -> "ВАРП-МАЯК · ПОВРЕЖДЁН ${systemBeacon.integrity}%"
                                            }
                                            HudCalmChip(
                                                text = beaconLabel,
                                                tune = hudTunerConfig.warpBeaconChip,
                                                indicatorColor = beaconAccent,
                                                leadingVector = VisorIcons.WarpGate,
                                                forceBorderColor = beaconAccent,
                                                enabled = beaconPlanet != null,
                                                onClick = beaconPlanet?.let { planet ->
                                                    {
                                                        clearSelection()
                                                        selectedPlanetId = planet.id
                                                        selectedSystemId = planet.systemId
                                                        planetPanelOpen = true
                                                    }
                                                },
                                                target = TunerTarget.WARP_BEACON_CHIP,
                                            )
                                        }
                                    }
                                }
                                ActiveOperationsHud(
                                    state = state,
                                    now = now,
                                    accent = accent,
                                    onSpeedUpBuilding = { pid, sid -> run { game.speedUpWithCores(pid, sid) } },
                                    onSpeedUpShipOrder = { pid, oid -> run { game.speedUpShipBuild(pid, oid) } },
                                    onSpeedUpTroopOrder = { pid, oid -> run { game.speedUpTroopBuild(pid, oid) } },
                                    onSpeedUpOrbitalDefenseOrder = { pid, oid ->
                                        run { game.speedUpOrbitalDefenseBuild(pid, oid) }
                                    },
                                    onCollectMission = { mid -> collectMissionSafely(mid) },
                                    onCancelMission = { mid -> run { game.cancelMission(mid) } },
                                    onFocusMission = { mid -> focusMissionFromOps(mid) },
                                    contentMaxHeight = 180.dp,
                                    forceCollapse = modalOpen || overlayOpen,
                                    hudStyle = true,
                                    anchorBottom = true,
                                    showChip = false,
                                    expandedOverride = hudOpsExpanded,
                                    onExpandedChange = { hudOpsExpanded = it },
                                    onOperationCountChange = { hudOpsCount = it },
                                    // [V62a] Ширину и высоту окна `ОПЕРАЦИИ` считает само окно.
                                    modifier = Modifier,
                                )
                            }
                        },
                        bottomCenter = {
                            SciFiBottomDock(
                                selected = HudTab.SYSTEM,
                                onSelect = { tab ->
                                    navigateHud(
                                        when (tab) {
                                            HudTab.GALAXY -> MapScale.GALAXY
                                            HudTab.SYSTEM -> MapScale.SYSTEM
                                            HudTab.BASE -> MapScale.BASE
                                        },
                                    )
                                    hudOpsExpanded = false
                                },
                                opsCount = hudOpsCount,
                                opsExpanded = hudOpsExpanded,
                                onOpsClick = { hudOpsExpanded = !hudOpsExpanded },
                                onFleetClick = { showFleetTroops = true },
                                fleetCount = hudFleetCount,
                                onEmpireClick = {
                                    showEmpireOverview = true
                                    hudOpsExpanded = false
                                },
                                empireAlertLevel = empireAlertLevel,
                                hideFleetCard = drawerOpen,
                                // [V62e-7b] Правое крыло дока не просвечивает под шторкой/панелью.
                                hideRightWing = drawerOpen || (scale == MapScale.BASE && basePanelVisible),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        },
                    )
                } else {
                    HudOverlay(
                        modifier = Modifier.fillMaxSize().zIndex(10f),
                        userScale = HudScalePrefs.factor(hudScalePercent),
                        topStart = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PlayerCard(
                                    title = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                                    subtitle = scaleHeaderLabel,
                                    leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                                    trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                                    onClick = { showProfile = true },
                                )
                                // [V27-06] Компактный чип `ОПЕРАЦИИ · N` сразу под
                                // верхним баром; раскрытая панель растёт вниз.
                                ActiveOperationsHud(
                                    state = state,
                                    now = now,
                                    accent = accent,
                                    onSpeedUpBuilding = { pid, sid -> run { game.speedUpWithCores(pid, sid) } },
                                    onSpeedUpShipOrder = { pid, oid -> run { game.speedUpShipBuild(pid, oid) } },
                                    onSpeedUpTroopOrder = { pid, oid -> run { game.speedUpTroopBuild(pid, oid) } },
                                    onSpeedUpOrbitalDefenseOrder = { pid, oid ->
                                        run { game.speedUpOrbitalDefenseBuild(pid, oid) }
                                    },
                                    onCollectMission = { mid -> collectMissionSafely(mid) },
                                    onCancelMission = { mid -> run { game.cancelMission(mid) } },
                                    onFocusMission = { mid -> focusMissionFromOps(mid) },
                                    contentMaxHeight = 236.dp,
                                    forceCollapse = modalOpen || overlayOpen,
                                    hudStyle = true,
                                )
                                if (!modalOpen && ownedPlanets.isNotEmpty()) {
                                    HudChip(
                                        text = "Империя · ${ownedPlanets.size}",
                                        leading = { HudGlyph(HudIcons.Emblem, 16.dp) },
                                        onClick = { showEmpireOverview = true },
                                    )
                                }
                                // [V43/V48] Чип возврата виден и при открытой шторке
                                // чужой планеты; выход идёт плавным отлётом в Overview.
                                if (!modalOpen &&
                                    (focusedPlanetId != null || (systemCameraFocus != null && !overlayOpen))
                                ) {
                                    HudChip(
                                        text = if (focusedPlanetId != null) "← СИСТЕМА" else "← Обзор системы",
                                        onClick = { closePlanetFocus() },
                                    )
                                }
                                val soonestRaid = state.activeRaids
                                    .filter { it.arrivesAt > now }
                                    .minByOrNull { it.arrivesAt }
                                if (soonestRaid != null) {
                                    val raidPlanet = state.planet(soonestRaid.targetPlanetId)
                                    val raidPlanetName = (raidPlanet?.name ?: soonestRaid.targetPlanetId).uppercase(Locale.US)
                                    val raidIntel = RaidIntel.report(
                                        soonestRaid,
                                        RaidIntel.empireScannerLevel(state.planets, state.player.id),
                                        now,
                                        raidPlanet?.name,
                                    )
                                    val raidShape = remember { TacticalChamferShape(5.dp) }
                                    // [V32-01] Баннер налёта тоже получил отклик нажатия.
                                    HudPressSurface(
                                        onClick = {
                                            if (raidPlanet != null) {
                                                clearSelection()
                                                selectedPlanetId = raidPlanet.id
                                                selectedSystemId = raidPlanet.systemId
                                                scale = MapScale.SYSTEM
                                                planetPanelOpen = true
                                            }
                                        },
                                        flash = VisorColors.PirateRaid,
                                        modifier = Modifier
                                            .widthIn(max = 256.dp)
                                            .clip(raidShape)
                                            .background(VisorColors.Panel.copy(alpha = 0.94f), raidShape)
                                            .border(1.dp, VisorColors.PirateRaid.copy(alpha = 0.85f), raidShape),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            VisorIcon(VisorIcons.FactionPirates, tint = VisorColors.PirateRaid, size = 12.dp)
                                            VisorBadge(text = "НАЛЁТ", color = VisorColors.PirateRaid)
                                            VisorText(
                                                "$raidPlanetName · ${raidIntel.threatLabel}",
                                                style = VisorType.micro,
                                                color = VisorColors.TextPrimary,
                                                modifier = Modifier.weight(1f),
                                            )
                                            VisorText(raidIntel.powerLabel, style = VisorType.micro, color = VisorColors.PirateRaid)
                                        }
                                    }
                                }
                                val prologueStatus = remember(state) { PrologueTracker.status(state) }
                                // [V50] ПРОЛОГ не возвращается, пока камера отлетает с планеты.
                                if (state.profileInitialized && prologueStatus.visible &&
                                    focusedPlanetId == null && pendingRemoteExitId == null && !planetDepartureActive
                                ) {
                                    VisorChip(
                                        label = "ПРОЛОГ · ${prologueStatus.claimedCount}/${prologueStatus.total}",
                                        selected = showPrologue,
                                        onClick = { showPrologue = true },
                                        accent = accent,
                                        leading = if (prologueStatus.hasClaimable) {
                                            {
                                                Box(
                                                    Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(VisorColors.AccentHighlight),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        },
                        topCenter = {
                            ResourceBar(
                                sigma = true,
                                items = listOf(
                                    ResourceUi(HudIcons.Metal, formatAmount(hudResources.metal), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Fuel, formatAmount(hudResources.gas), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Crystal, formatAmount(hudResources.crystals), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Core, state.player.voidCores.toString(), HudColors.Warning),
                                ),
                            )
                        },
                        topEnd = {
                            if (!overlayOpen) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    // [HUD v2.1] Основной ряд: задачи, наука, журнал, настройки.
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        hudAction(
                                            HudIcons.Tasks,
                                            availableContracts.takeIf { it > 0 }?.toString(),
                                            HudColors.Warning,
                                        ) { showContracts = true }
                                        hudAction(
                                            HudIcons.Science,
                                            availableTech.takeIf { it > 0 }?.toString(),
                                            HudColors.Warning,
                                        ) { showTech = true }
                                        hudAction(
                                            HudIcons.Codex,
                                            when {
                                                hasRaidUnread -> "!"
                                                unreadEmpireEvents > 0 -> unreadEmpireEvents.toString()
                                                else -> null
                                            },
                                            if (hasRaidUnread) HudColors.Alert else HudColors.Warning,
                                        ) {
                                            showEmpireLog = true
                                            seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                                        }
                                        hudAction(HudIcons.Settings, null, null) { showSettings = true }
                                    }
                                    // [HUD v2.1] Второй ряд: остальные существующие кнопки компактными чипами.
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        HudChip(
                                            text = "Альянс ·",
                                            accent = pendingAllianceApps.takeIf { it > 0 }?.toString(),
                                            badge = if (pendingAllianceApps > 0) HudColors.Warning else null,
                                            compact = true,
                                            leading = { HudGlyph(HudIcons.Emblem, 16.dp, HudColors.Accent) },
                                            onClick = { showAlliance = true },
                                        )
                                        HudChip(
                                            text = "Косметика",
                                            compact = true,
                                            leading = { HudGlyph(HudIcons.Crystal, 16.dp, HudColors.Accent) },
                                            onClick = { showCosmetics = true },
                                        )
                                        HudChip(
                                            text = speedLabel,
                                            compact = true,
                                            onClick = {
                                                val nextScale = SimulationSpeed.nextScale(game.state.value.timeScale)
                                                val transport = game as? com.voidalliances.core.transport.LocalServerTransport
                                                scope.launch {
                                                    runCatching {
                                                        transport?.submitCommand(
                                                            com.voidalliances.core.protocol.SetSimulationSpeedCommand(scale = nextScale),
                                                        )
                                                    }
                                                }
                                            },
                                        )
                                        if (BuildConfig.ENABLE_DEV_MENU) {
                                            HudChip(
                                                text = "DEV",
                                                compact = true,
                                                leading = { HudGlyph(HudIcons.Wrench, 16.dp, HudColors.Accent) },
                                                onClick = { showAdminPanel = !showAdminPanel },
                                            )
                                        }
                                    }
                                    if (highestHq < balanceConfig.capture.minimumHqLevel) {
                                        ProtectorateBadge()
                                    }
                                }
                            }
                        },
                        bottomStart = {
                            if (!overlayOpen) {
                                // [HUD v2.1] Единственный экземпляр операций и варп-маяка на экране «Система»:
                                // старый дублирующий чип варп-маяка в MapLayers удалён, а тап по полосе
                                // открывает карточку своей колонии системы.
                                val systemBeacon = state.warpBeacons[activeSystemId]
                                if (focusedPlanetId == null &&
                                    pendingRemoteExitId == null && !planetDepartureActive
                                ) {
                                    val isOp = systemBeacon?.isOperational(
                                        state.balanceConfig.warpBeacons.operationalIntegrityFloor,
                                    ) == true
                                    val beaconPlanet = state.planets
                                        .filter { it.ownerId == state.player.id && it.systemId == activeSystemId }
                                        .maxByOrNull { it.hqLevel }
                                    val reqHq = state.balanceConfig.warpBeacons.requiredHqLevel
                                    val maxHqInSystem = beaconPlanet?.hqLevel ?: 0
                                    val beaconAvailable = beaconPlanet != null && maxHqInSystem >= reqHq
                                    if (systemBeacon != null || beaconAvailable) {
                                        val beaconAccent = when {
                                            systemBeacon == null -> HudColors.Accent
                                            isOp -> HudColors.Accent
                                            else -> HudColors.Warning
                                        }
                                        val beaconLabel = when {
                                            systemBeacon == null -> "Варп-маяк · Построить"
                                            isOp -> "Варп-маяк · Активен"
                                            else -> "Варп-маяк · Повреждён ${systemBeacon.integrity}%"
                                        }
                                        HudStatusStrip(
                                            text = beaconLabel,
                                            color = beaconAccent,
                                            onClick = beaconPlanet?.let { planet ->
                                                {
                                                    clearSelection()
                                                    selectedPlanetId = planet.id
                                                    selectedSystemId = planet.systemId
                                                    planetPanelOpen = true
                                                }
                                            },
                                            modifier = Modifier.widthIn(max = 236.dp),
                                        )
                                    }
                                }
                            }
                        },
                        bottomCenter = {
                            NavDock(
                                selected = HudTab.SYSTEM,
                                icons = hudDockIcons,
                                onSelect = { tab ->
                                    navigateHud(
                                        when (tab) {
                                            HudTab.GALAXY -> MapScale.GALAXY
                                            HudTab.SYSTEM -> MapScale.SYSTEM
                                            HudTab.BASE -> MapScale.BASE
                                        },
                                    )
                                },
                            )
                        },
                        bottomEnd = {
                            if (!overlayOpen) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    HudFleetCard(
                                        title = "Флот",
                                        icon = HudIcons.Fleet,
                                        onClick = { showFleetTroops = true },
                                    )
                                    // [V43] Технический `DEBUG LOG` перенесён в `DEV MENU`:
                                    // в нижнем баре его больше нет.
                                }
                            }
                        },
                    )
                }
            } else if (scale == MapScale.BASE && ownPlanet != null) {
                // [HUD v2.1] Экран «База»: 2D-слой органов управления собран в одном
                // `HudOverlay` поверх карты. Правая панель колонии живёт отдельно.
                val basePlanet = ownPlanet
                val hudDockIcons = mapOf(
                    HudTab.GALAXY to HudIcons.NavGalaxy,
                    HudTab.SYSTEM to HudIcons.NavSystem,
                    HudTab.BASE to HudIcons.NavBase,
                )
                val navigateHud: (MapScale) -> Unit = { nextScale ->
                    if (nextScale == MapScale.SYSTEM) {
                        selectedSystemId = basePlanet.systemId
                        clearSelection()
                        leaveBaseForSystem()
                    } else {
                        approachPlanetId = null
                        scale = nextScale
                        clearSelection()
                    }
                }
                val hudAction: @Composable (Int, String?, Color?, () -> Unit) -> Unit =
                    { icon, badgeText, badgeColor, action ->
                        HudIconButton(
                            onClick = action,
                            badge = if (badgeText != null) badgeColor else null,
                            badgeText = badgeText,
                        ) {
                            HudGlyph(icon, 24.dp)
                        }
                    }
                if (!visorVisible) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .zIndex(10f),
                    ) {
                        VisorToggle(
                            hidden = true,
                            accent = accent,
                            onToggle = { visorVisible = true },
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                        NavDock(
                            selected = HudTab.BASE,
                            icons = hudDockIcons,
                            onSelect = { tab ->
                                navigateHud(
                                    when (tab) {
                                        HudTab.GALAXY -> MapScale.GALAXY
                                        HudTab.SYSTEM -> MapScale.SYSTEM
                                        HudTab.BASE -> MapScale.BASE
                                    },
                                )
                                visorVisible = true
                            },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                } else if (hudChromeV41) {
                    // [V41a] Новый каркас «База»: верхний бар, нижний док и кнопка слотов.
                    // Правая панель колонии пока остаётся прежней (её черёд — в V41b).
                    HudOverlay(
                        modifier = Modifier.fillMaxSize().zIndex(10f),
                        userScale = HudScalePrefs.factor(hudScalePercent),
                        topCenter = {
                            V41HudTopBar(
                                contextLabel = scaleHeaderLabel,
                                playerTitle = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                                resources = listOf(
                                    HudChromeResource(HudAssets.ResMetal, formatAmount(basePlanet.resources.metal), "MTL", untinted = true),
                                    HudChromeResource(HudAssets.ResGas, formatAmount(basePlanet.resources.gas), "GAS", untinted = true),
                                    HudChromeResource(HudAssets.ResCrystal, formatAmount(basePlanet.resources.crystals), "CRY", untinted = true),
                                    HudChromeResource(HudAssets.ResVc, state.player.voidCores.toString(), "VC", HudTokens.BadgeAmber, untinted = true),
                                ),
                                // [V43] Строгий порядок по концептам:
                                // Контракты → Технологии → Журнал событий → Настройки.
                                // Скорость `1x` ушла в диалог `НАСТРОЙКИ`.
                                actions = buildList {
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopQuest,
                                            untinted = true,
                                            onClick = { showContracts = true },
                                            alert = availableContracts > 0,
                                            counter = availableContracts.takeIf { it > 0 }?.toString(),
                                        ),
                                    )
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopAtom,
                                            untinted = true,
                                            onClick = { showTech = true },
                                            alert = availableTech > 0,
                                            counter = availableTech.takeIf { it > 0 }?.toString(),
                                        ),
                                    )
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopLog,
                                            untinted = true,
                                            // [V43] Третья кнопка открывает игровой
                                            // `ЖУРНАЛ СОБЫТИЙ`, а не технический `DEBUG LOG`.
                                            onClick = {
                                                showEmpireLog = true
                                                seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                                            },
                                            alert = unreadEmpireEvents > 0,
                                        ),
                                    )
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopSettings,
                                            untinted = true,
                                            onClick = { showSettings = true },
                                            alert = hasRaidUnread || unreadEmpireEvents > 0,
                                        ),
                                    )
                                },
                                profileAlert = pendingAllianceApps > 0,
                                onProfileClick = { showProfile = true },
                                showSigma = false,
                                productionTooltipText = productionTooltipText,
                            )
                        },
                        bottomStart = {
                            if (!overlayOpen) {
                                ActiveOperationsHud(
                                    state = state,
                                    now = now,
                                    accent = accent,
                                    onSpeedUpBuilding = { pid, sid -> run { game.speedUpWithCores(pid, sid) } },
                                    onSpeedUpShipOrder = { pid, oid -> run { game.speedUpShipBuild(pid, oid) } },
                                    onSpeedUpTroopOrder = { pid, oid -> run { game.speedUpTroopBuild(pid, oid) } },
                                    onSpeedUpOrbitalDefenseOrder = { pid, oid ->
                                        run { game.speedUpOrbitalDefenseBuild(pid, oid) }
                                    },
                                    onCollectMission = { mid -> collectMissionSafely(mid) },
                                    onCancelMission = { mid -> run { game.cancelMission(mid) } },
                                    onFocusMission = { mid -> focusMissionFromOps(mid) },
                                    contentMaxHeight = 180.dp,
                                    forceCollapse = modalOpen || overlayOpen,
                                    hudStyle = true,
                                    anchorBottom = true,
                                    showChip = false,
                                    expandedOverride = hudOpsExpanded,
                                    onExpandedChange = { hudOpsExpanded = it },
                                    onOperationCountChange = { hudOpsCount = it },
                                    // [V62d-3] Снимаем прежний потолок 340 dp: окно
                                    // ОПЕРАЦИИ само считает ширину до 460 dp.
                                    modifier = Modifier
                                        .padding(bottom = hudBottomInsetAboveOps)
                                        .fillMaxWidth(),
                                )
                            }
                        },
                        bottomCenter = {
                            val baseDamagedCount = ownPlanet?.slots?.count { CaptureDamage.needsRepair(it) } ?: 0
                            SciFiBottomDock(
                                selected = HudTab.BASE,
                                onSelect = { tab ->
                                    navigateHud(
                                        when (tab) {
                                            HudTab.GALAXY -> MapScale.GALAXY
                                            HudTab.SYSTEM -> MapScale.SYSTEM
                                            HudTab.BASE -> MapScale.BASE
                                        },
                                    )
                                    hudOpsExpanded = false
                                },
                                opsCount = hudOpsCount,
                                opsExpanded = hudOpsExpanded,
                                onOpsClick = { hudOpsExpanded = !hudOpsExpanded },
                                // [V62e-8] Кнопка массового ремонта на БАЗЕ видна только при наличии повреждений.
                                baseActionLabel = baseDamagedCount.takeIf { it > 0 }?.toString(),
                                onBaseActionClick = if (baseDamagedCount > 0 && ownPlanet != null) {
                                    { run { game.repairAllBuildings(ownPlanet.id) } }
                                } else {
                                    null
                                },
                                onEmpireClick = {
                                    showEmpireOverview = true
                                    hudOpsExpanded = false
                                },
                                empireAlertLevel = empireAlertLevel,
                                hideFleetCard = true,
                                hideRightWing = drawerOpen || basePanelVisible,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        },
                    )
                } else {
                    HudOverlay(
                        modifier = Modifier.fillMaxSize().zIndex(10f),
                        userScale = HudScalePrefs.factor(hudScalePercent),
                        topStart = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PlayerCard(
                                    title = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                                    subtitle = scaleHeaderLabel,
                                    leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                                    trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                                    onClick = { showProfile = true },
                                )
                                // [V27-06] Чип `ОПЕРАЦИИ · N` — наверху под карточкой
                                // игрока: раскрытая панель растёт вниз и не закрывает док.
                                ActiveOperationsHud(
                                    state = state,
                                    now = now,
                                    accent = accent,
                                    onSpeedUpBuilding = { pid, sid -> run { game.speedUpWithCores(pid, sid) } },
                                    onSpeedUpShipOrder = { pid, oid -> run { game.speedUpShipBuild(pid, oid) } },
                                    onSpeedUpTroopOrder = { pid, oid -> run { game.speedUpTroopBuild(pid, oid) } },
                                    onSpeedUpOrbitalDefenseOrder = { pid, oid ->
                                        run { game.speedUpOrbitalDefenseBuild(pid, oid) }
                                    },
                                    onCollectMission = { mid -> collectMissionSafely(mid) },
                                    onCancelMission = { mid -> run { game.cancelMission(mid) } },
                                    onFocusMission = { mid -> focusMissionFromOps(mid) },
                                    contentMaxHeight = 236.dp,
                                    forceCollapse = modalOpen || overlayOpen,
                                    hudStyle = true,
                                )
                            }
                        },
                        topCenter = {
                            ResourceBar(
                                items = listOf(
                                    ResourceUi(HudIcons.Metal, formatAmount(basePlanet.resources.metal), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Fuel, formatAmount(basePlanet.resources.gas), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Crystal, formatAmount(basePlanet.resources.crystals), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Core, state.player.voidCores.toString(), HudColors.Warning),
                                ),
                            )
                        },
                        topEnd = {
                            if (!overlayOpen) {
                                // [HUD v2.1] Один ряд из 4 основных кнопок — без второго
                                // ряда, чтобы не спорить по высоте с правой панелью.
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    hudAction(
                                        HudIcons.Tasks,
                                        availableContracts.takeIf { it > 0 }?.toString(),
                                        HudColors.Warning,
                                    ) { showContracts = true }
                                    hudAction(
                                        HudIcons.Science,
                                        availableTech.takeIf { it > 0 }?.toString(),
                                        HudColors.Warning,
                                    ) { showTech = true }
                                    hudAction(
                                        HudIcons.Codex,
                                        when {
                                            hasRaidUnread -> "!"
                                            unreadEmpireEvents > 0 -> unreadEmpireEvents.toString()
                                            else -> null
                                        },
                                        if (hasRaidUnread) HudColors.Alert else HudColors.Warning,
                                    ) {
                                        showEmpireLog = true
                                        seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                                    }
                                    hudAction(HudIcons.Settings, null, null) { showSettings = true }
                                }
                            }
                        },
                        bottomStart = {
                            if (!overlayOpen) {
                                // [V27-06] `ОПЕРАЦИИ · N` переехал наверх: в левом
                                // нижнем углу остался только реестр слотов (`Wrench`).
                                HudIconButton(
                                    onClick = { showBaseSlots = true },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    HudGlyph(HudIcons.Wrench, 24.dp)
                                }
                            }
                        },
                        bottomCenter = {
                            NavDock(
                                selected = HudTab.BASE,
                                icons = hudDockIcons,
                                onSelect = { tab ->
                                    navigateHud(
                                        when (tab) {
                                            HudTab.GALAXY -> MapScale.GALAXY
                                            HudTab.SYSTEM -> MapScale.SYSTEM
                                            HudTab.BASE -> MapScale.BASE
                                        },
                                    )
                                },
                            )
                        },
                    )
                }
            } else if (scale == MapScale.GALAXY) {
                // [HUD v2.1] Экран «Галактика»: 2D-слой органов управления собран в
                // одном `HudOverlay` поверх карты. Карта, звёзды, подписи и жесты
                // остаются в `GalaxyMapLayer`.
                val hudResources = state.empireResources()
                val hudDockIcons = mapOf(
                    HudTab.GALAXY to HudIcons.NavGalaxy,
                    HudTab.SYSTEM to HudIcons.NavSystem,
                    HudTab.BASE to HudIcons.NavBase,
                )
                val navigateHud: (MapScale) -> Unit = { nextScale ->
                    if (nextScale == MapScale.BASE && ownPlanet != null) {
                        openBaseFor(ownPlanet.id)
                    } else if (nextScale == MapScale.SYSTEM) {
                        val targetSysId = selectedSystemId?.takeIf { sid ->
                            state.systems.any { it.id == sid }
                        } ?: homeSystemId
                        selectedSystemId = targetSysId
                        approachPlanetId = null
                        scale = MapScale.SYSTEM
                        clearSelection()
                    } else {
                        approachPlanetId = null
                        scale = nextScale
                        clearSelection()
                    }
                }
                val hudAction: @Composable (Int, String?, Color?, () -> Unit) -> Unit =
                    { icon, badgeText, badgeColor, action ->
                        HudIconButton(
                            onClick = action,
                            badge = if (badgeText != null) badgeColor else null,
                            badgeText = badgeText,
                        ) {
                            HudGlyph(icon, 24.dp)
                        }
                    }
                if (!visorVisible) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .zIndex(10f),
                    ) {
                        VisorToggle(
                            hidden = true,
                            accent = accent,
                            onToggle = { visorVisible = true },
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                        NavDock(
                            selected = HudTab.GALAXY,
                            icons = hudDockIcons,
                            onSelect = { tab ->
                                navigateHud(
                                    when (tab) {
                                        HudTab.GALAXY -> MapScale.GALAXY
                                        HudTab.SYSTEM -> MapScale.SYSTEM
                                        HudTab.BASE -> MapScale.BASE
                                    },
                                )
                                visorVisible = true
                            },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                } else if (hudChromeV41) {
                    // [V41a] Новый каркас «Галактика»: верхний бар, нижний док
                    // с кнопкой `ДОМ` и карточкой `ФЛОТ`.
                    HudOverlay(
                        modifier = Modifier.fillMaxSize().zIndex(10f),
                        userScale = HudScalePrefs.factor(hudScalePercent),
                        topStart = {
                            Column(
                                Modifier.padding(top = hudTopInsetBelowBar),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (!overlayOpen) {
                                    Row(
                                        modifier = Modifier
                                            .offset(
                                                x = hudTunerConfig.galaxyTabsOffsetX.dp,
                                                y = (hudTunerConfig.galaxyTabsTopOffsetDp + hudTunerConfig.galaxyTabsOffsetY).dp,
                                            )
                                            .graphicsLayer(
                                                scaleX = hudTunerConfig.galaxyTabsScale.coerceIn(0.4f, 2.5f),
                                                scaleY = hudTunerConfig.galaxyTabsScale.coerceIn(0.4f, 2.5f),
                                                transformOrigin = TransformOrigin(0f, 0.5f),
                                            )
                                            // [A1] Прокрутка вместо сжатия: при `85 / 95%`
                                            // вкладки держат натуральную ширину и не
                                            // налезают друг на друга.
                                            .horizontalScroll(rememberScrollState())
                                            .tunerTarget(TunerTarget.GALAXY_TABS),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        HudChip(
                                            text = "Космос",
                                            compact = true,
                                            active = galaxyShowCosmos,
                                            onClick = { galaxyShowCosmos = true; galaxyShowAlliances = false; galaxyShowActivity = false },
                                        )
                                        HudChip(
                                            text = "Альянсы",
                                            compact = true,
                                            active = galaxyShowAlliances,
                                            onClick = { galaxyShowCosmos = false; galaxyShowAlliances = true; galaxyShowActivity = false },
                                        )
                                        HudChip(
                                            text = "Активность",
                                            compact = true,
                                            active = galaxyShowActivity,
                                            onClick = { galaxyShowCosmos = false; galaxyShowAlliances = false; galaxyShowActivity = true },
                                        )
                                    }
                                    // [V55] Строго один ряд вкладок под `ECHO` (как на Galaxy Map):
                                    // 3-й ряд `КОЛОНИИ · N / ИМПЕРИЯ` убран (Империя по `Σ`, Колонии в Поиске).
                                }
                                if (!overlayOpen && (galaxyShowAlliances || galaxyShowActivity)) {
                                    // [V47] Легенда компактно под верхними вкладками,
                                    // только на вкладках `АЛЬЯНСЫ` / `АКТИВНОСТЬ`.
                                    GalaxyMapLegend(
                                        showAlliances = galaxyShowAlliances,
                                        showActivity = galaxyShowActivity,
                                        flightCount = state.fleets.count { it.ownerId == state.player.id },
                                        threatCount = state.activeRaids.count { it.arrivesAt > now } +
                                            state.anomalies.count { it.isActiveAt(now) },
                                    )
                                }
                                val v41Raid = state.activeRaids
                                    .filter { it.arrivesAt > now }
                                    .minByOrNull { it.arrivesAt }
                                if (v41Raid != null) {
                                    val raidPlanet = state.planet(v41Raid.targetPlanetId)
                                    val raidPlanetName = (raidPlanet?.name ?: v41Raid.targetPlanetId).uppercase(Locale.US)
                                    val raidIntel = RaidIntel.report(
                                        v41Raid,
                                        RaidIntel.empireScannerLevel(state.planets, state.player.id),
                                        now,
                                        raidPlanet?.name,
                                    )
                                    HudChip(
                                        text = "Налёт · $raidPlanetName · ${raidIntel.threatLabel}",
                                        accent = raidIntel.powerLabel,
                                        badge = HudTokens.BadgeAlert,
                                        compact = true,
                                        onClick = {
                                            if (raidPlanet != null) {
                                                clearSelection()
                                                selectedPlanetId = raidPlanet.id
                                                selectedSystemId = raidPlanet.systemId
                                                scale = MapScale.SYSTEM
                                                planetPanelOpen = true
                                            }
                                        },
                                    )
                                }
                                val v41Prologue = remember(state) { PrologueTracker.status(state) }
                                // [V50] ПРОЛОГ не возвращается, пока камера отлетает с планеты.
                                if (state.profileInitialized && v41Prologue.visible &&
                                    focusedPlanetId == null && pendingRemoteExitId == null && !planetDepartureActive
                                ) {
                                    // [V62a] Чип `ПРОЛОГ` — самостоятельный блок:
                                    // только `prologueChip`, старые `prologueOffsetX/Y` не суммируются.
                                    HudCalmChip(
                                        text = "ПРОЛОГ · ${v41Prologue.claimedCount}/${v41Prologue.total}",
                                        tune = hudTunerConfig.prologueChip,
                                        badge = if (v41Prologue.hasClaimable) HudTokens.BadgeAmber else null,
                                        onClick = { showPrologue = true },
                                        target = TunerTarget.PROLOGUE_CHIP,
                                    )
                                }
                            }
                        },
                        topCenter = {
                            V41HudTopBar(
                                contextLabel = scaleHeaderLabel,
                                playerTitle = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                                resources = listOf(
                                    HudChromeResource(HudAssets.ResMetal, formatAmount(hudResources.metal), "MTL", untinted = true),
                                    HudChromeResource(HudAssets.ResGas, formatAmount(hudResources.gas), "GAS", untinted = true),
                                    HudChromeResource(HudAssets.ResCrystal, formatAmount(hudResources.crystals), "CRY", untinted = true),
                                    HudChromeResource(HudAssets.ResVc, state.player.voidCores.toString(), "VC", HudTokens.BadgeAmber, untinted = true),
                                ),
                                // [V43] `ГАЛАКТИКА`: шесть кнопок по концептам —
                                // Контракты → Технологии → Журнал → Поиск → Закладки → Настройки.
                                actions = buildList {
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopQuest,
                                            untinted = true,
                                            onClick = { showContracts = true },
                                            alert = availableContracts > 0,
                                            counter = availableContracts.takeIf { it > 0 }?.toString(),
                                        ),
                                    )
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopAtom,
                                            untinted = true,
                                            onClick = { showTech = true },
                                            alert = availableTech > 0,
                                            counter = availableTech.takeIf { it > 0 }?.toString(),
                                        ),
                                    )
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopLog,
                                            untinted = true,
                                            // [V43] Третья кнопка открывает игровой
                                            // `ЖУРНАЛ СОБЫТИЙ`, а не технический `DEBUG LOG`.
                                            onClick = {
                                                showEmpireLog = true
                                                seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                                            },
                                            alert = unreadEmpireEvents > 0,
                                        ),
                                    )
                                    add(HudChromeAction(HudAssets.TopSearch, untinted = true, onClick = { galaxyMapActions.openSearch() }))
                                    add(HudChromeAction(HudAssets.TopBookmark, untinted = true, onClick = { galaxyMapActions.openBookmarks() }))
                                    add(
                                        HudChromeAction(
                                            icon = HudAssets.TopSettings,
                                            untinted = true,
                                            onClick = { showSettings = true },
                                            alert = hasRaidUnread || unreadEmpireEvents > 0,
                                        ),
                                    )
                                },
                                profileAlert = pendingAllianceApps > 0,
                                onProfileClick = { showProfile = true },
                                showSigma = true,
                                productionTooltipText = productionTooltipText,
                            )
                        },
                        bottomStart = {
                            Column(
                                Modifier.padding(bottom = hudBottomInsetAboveOps),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (!overlayOpen) {
                                    ActiveOperationsHud(
                                        state = state,
                                        now = now,
                                        accent = accent,
                                        onSpeedUpBuilding = { pid, sid -> run { game.speedUpWithCores(pid, sid) } },
                                        onSpeedUpShipOrder = { pid, oid -> run { game.speedUpShipBuild(pid, oid) } },
                                        onSpeedUpTroopOrder = { pid, oid -> run { game.speedUpTroopBuild(pid, oid) } },
                                        onSpeedUpOrbitalDefenseOrder = { pid, oid ->
                                            run { game.speedUpOrbitalDefenseBuild(pid, oid) }
                                        },
                                        onCollectMission = { mid -> collectMissionSafely(mid) },
                                        onCancelMission = { mid -> run { game.cancelMission(mid) } },
                                        onFocusMission = { mid -> focusMissionFromOps(mid) },
                                        contentMaxHeight = 180.dp,
                                        forceCollapse = modalOpen || overlayOpen,
                                        hudStyle = true,
                                        anchorBottom = true,
                                        showChip = false,
                                        expandedOverride = hudOpsExpanded,
                                        onExpandedChange = { hudOpsExpanded = it },
                                        onOperationCountChange = { hudOpsCount = it },
                                        // [V62d-3] Полная ширина слота: окно ОПЕРАЦИИ
                                        // выравнивается влево и не зажато справа.
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        },
                        bottomCenter = {
                            SciFiBottomDock(
                                selected = HudTab.GALAXY,
                                onSelect = { tab ->
                                    navigateHud(
                                        when (tab) {
                                            HudTab.GALAXY -> MapScale.GALAXY
                                            HudTab.SYSTEM -> MapScale.SYSTEM
                                            HudTab.BASE -> MapScale.BASE
                                        },
                                    )
                                    hudOpsExpanded = false
                                },
                                opsCount = hudOpsCount,
                                opsExpanded = hudOpsExpanded,
                                onOpsClick = { hudOpsExpanded = !hudOpsExpanded },
                                onHomeClick = { galaxyMapActions.cycleHome() },
                                onFleetClick = { showFleetTroops = true },
                                fleetCount = hudFleetCount,
                                onEmpireClick = {
                                    showEmpireOverview = true
                                    hudOpsExpanded = false
                                },
                                empireAlertLevel = empireAlertLevel,
                                hideFleetCard = drawerOpen,
                                hideRightWing = drawerOpen || (scale == MapScale.BASE && basePanelVisible),
                            )
                        },
                    )
                } else {
                    HudOverlay(
                        modifier = Modifier.fillMaxSize().zIndex(10f),
                        userScale = HudScalePrefs.factor(hudScalePercent),
                        topStart = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PlayerCard(
                                    title = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                                    subtitle = scaleHeaderLabel,
                                    leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                                    trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                                    onClick = { showProfile = true },
                                )
                                // [V27-06] Чип `ОПЕРАЦИИ · N` — сразу под верхним баром.
                                ActiveOperationsHud(
                                    state = state,
                                    now = now,
                                    accent = accent,
                                    onSpeedUpBuilding = { pid, sid -> run { game.speedUpWithCores(pid, sid) } },
                                    onSpeedUpShipOrder = { pid, oid -> run { game.speedUpShipBuild(pid, oid) } },
                                    onSpeedUpTroopOrder = { pid, oid -> run { game.speedUpTroopBuild(pid, oid) } },
                                    onSpeedUpOrbitalDefenseOrder = { pid, oid ->
                                        run { game.speedUpOrbitalDefenseBuild(pid, oid) }
                                    },
                                    onCollectMission = { mid -> collectMissionSafely(mid) },
                                    onCancelMission = { mid -> run { game.cancelMission(mid) } },
                                    onFocusMission = { mid -> focusMissionFromOps(mid) },
                                    contentMaxHeight = 236.dp,
                                    forceCollapse = modalOpen || overlayOpen,
                                    hudStyle = true,
                                )
                                if (!overlayOpen) {
                                    // [HUD v2.1] Три фильтра-чипа под карточкой игрока.
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        HudChip(
                                            text = "Космос",
                                            compact = true,
                                            active = galaxyShowCosmos,
                                            onClick = { galaxyShowCosmos = true; galaxyShowAlliances = false; galaxyShowActivity = false },
                                        )
                                        HudChip(
                                            text = "Альянсы",
                                            compact = true,
                                            active = galaxyShowAlliances,
                                            onClick = { galaxyShowCosmos = false; galaxyShowAlliances = true; galaxyShowActivity = false },
                                        )
                                        HudChip(
                                            text = "Активность",
                                            compact = true,
                                            active = galaxyShowActivity,
                                            onClick = { galaxyShowCosmos = false; galaxyShowAlliances = false; galaxyShowActivity = true },
                                        )
                                    }
                                    // [V55] Строго один ряд вкладок под `ECHO` (без 3-го ряда `КОЛОНИИ / ИМПЕРИЯ`).
                                    if (galaxyShowAlliances || galaxyShowActivity) {
                                        // [V47] Легенда компактно под верхними вкладками.
                                        GalaxyMapLegend(
                                            showAlliances = galaxyShowAlliances,
                                            showActivity = galaxyShowActivity,
                                            flightCount = state.fleets.count { it.ownerId == state.player.id },
                                            threatCount = state.activeRaids.count { it.arrivesAt > now } +
                                                state.anomalies.count { it.isActiveAt(now) },
                                        )
                                    }
                                }
                                val soonestRaid = state.activeRaids
                                    .filter { it.arrivesAt > now }
                                    .minByOrNull { it.arrivesAt }
                                if (soonestRaid != null) {
                                    val raidPlanet = state.planet(soonestRaid.targetPlanetId)
                                    val raidPlanetName =
                                        (raidPlanet?.name ?: soonestRaid.targetPlanetId).uppercase(Locale.US)
                                    val raidIntel = RaidIntel.report(
                                        soonestRaid,
                                        RaidIntel.empireScannerLevel(state.planets, state.player.id),
                                        now,
                                        raidPlanet?.name,
                                    )
                                    HudChip(
                                        text = "Налёт · $raidPlanetName · ${raidIntel.threatLabel}",
                                        accent = raidIntel.powerLabel,
                                        badge = HudColors.Alert,
                                        compact = true,
                                        onClick = {
                                            if (raidPlanet != null) {
                                                clearSelection()
                                                selectedPlanetId = raidPlanet.id
                                                selectedSystemId = raidPlanet.systemId
                                                scale = MapScale.SYSTEM
                                                planetPanelOpen = true
                                            }
                                        },
                                    )
                                }
                                val prologueStatus = remember(state) { PrologueTracker.status(state) }
                                // [V50] ПРОЛОГ не возвращается, пока камера отлетает с планеты.
                                if (state.profileInitialized && prologueStatus.visible &&
                                    focusedPlanetId == null && pendingRemoteExitId == null && !planetDepartureActive
                                ) {
                                    HudCalmChip(
                                        text = "ПРОЛОГ · ${prologueStatus.claimedCount}/${prologueStatus.total}",
                                        tune = hudTunerConfig.prologueChip,
                                        badge = if (prologueStatus.hasClaimable) HudTokens.BadgeAmber else null,
                                        onClick = { showPrologue = true },
                                        target = TunerTarget.PROLOGUE_CHIP,
                                    )
                                }
                            }
                        },
                        topCenter = {
                            ResourceBar(
                                sigma = true,
                                items = listOf(
                                    ResourceUi(HudIcons.Metal, formatAmount(hudResources.metal), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Fuel, formatAmount(hudResources.gas), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Crystal, formatAmount(hudResources.crystals), HudColors.TextPrimary),
                                    ResourceUi(HudIcons.Core, state.player.voidCores.toString(), HudColors.Warning),
                                ),
                            )
                        },
                        topEnd = {
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (!overlayOpen) {
                                    // [HUD v2.1] Шесть кнопок: задачи, наука, журнал,
                                    // поиск, закладки, настройки (красная точка).
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        hudAction(
                                            HudIcons.Tasks,
                                            availableContracts.takeIf { it > 0 }?.toString(),
                                            HudColors.Warning,
                                        ) { showContracts = true }
                                        hudAction(
                                            HudIcons.Science,
                                            availableTech.takeIf { it > 0 }?.toString(),
                                            HudColors.Warning,
                                        ) { showTech = true }
                                        hudAction(
                                            HudIcons.Codex,
                                            when {
                                                hasRaidUnread -> "!"
                                                unreadEmpireEvents > 0 -> unreadEmpireEvents.toString()
                                                else -> null
                                            },
                                            if (hasRaidUnread) HudColors.Alert else HudColors.Warning,
                                        ) {
                                            showEmpireLog = true
                                            seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                                        }
                                        hudAction(HudIcons.Search, null, null) { galaxyMapActions.openSearch() }
                                        hudAction(HudIcons.Bookmark, null, null) { galaxyMapActions.openBookmarks() }
                                        HudIconButton(
                                            onClick = { showSettings = true },
                                            badge = HudColors.Alert,
                                        ) {
                                            HudGlyph(HudIcons.Settings, 24.dp)
                                        }
                                    }
                                    if (highestHq < balanceConfig.capture.minimumHqLevel) {
                                        ProtectorateBadge()
                                    }
                                }
                            }
                        },
                        bottomStart = {
                            if (!overlayOpen) {
                                // [HUD v2.1] Единственный экземпляр операций на «Галактике»:
                                // старый нижний слой удалён полностью.
                                // [V27-06] `ОПЕРАЦИИ · N` живёт наверху; здесь
                                // остались только кнопки карты `ДОМ` / `ИМПЕРИЯ`.
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // [V53] Внизу слева — только `ДОМ`; колонии и империя
                                    // живут компактным рядом под верхними вкладками.
                                    HudChip(
                                        text = "Дом",
                                        compact = true,
                                        leading = { HudGlyph(HudIcons.HomeArrow, 16.dp, HudColors.Accent) },
                                        onClick = { galaxyMapActions.cycleHome() },
                                    )
                                }
                            }
                        },
                        bottomCenter = {
                            NavDock(
                                selected = HudTab.GALAXY,
                                icons = hudDockIcons,
                                onSelect = { tab ->
                                    navigateHud(
                                        when (tab) {
                                            HudTab.GALAXY -> MapScale.GALAXY
                                            HudTab.SYSTEM -> MapScale.SYSTEM
                                            HudTab.BASE -> MapScale.BASE
                                        },
                                    )
                                },
                            )
                        },
                        bottomEnd = {
                            if (!overlayOpen) {
                                HudFleetCard(
                                    title = "Флот",
                                    icon = HudIcons.Fleet,
                                    onClick = { showFleetTroops = true },
                                )
                            }
                        },
                    )
                }
            } else {
                // [HUD v2.1] Запасной слой: на «Базе» ещё нет своей планеты
                // (`ownPlanet == null`). Он не даёт экрану остаться без органов
                // управления: карточка игрока, кнопка визора и навигация.
                val fallbackDockIcons = mapOf(
                    HudTab.GALAXY to HudIcons.NavGalaxy,
                    HudTab.SYSTEM to HudIcons.NavSystem,
                    HudTab.BASE to HudIcons.NavBase,
                )
                val fallbackSelect: (MapScale) -> Unit = { nextScale ->
                    when {
                        nextScale == MapScale.BASE && ownPlanet != null -> openBaseFor(ownPlanet!!.id)
                        // Планеты ещё нет — остаёмся на месте.
                        nextScale == MapScale.BASE -> Unit
                        else -> {
                            approachPlanetId = null
                            scale = nextScale
                            clearSelection()
                        }
                    }
                }
                HudOverlay(
                    modifier = Modifier.fillMaxSize().zIndex(10f),
                    userScale = HudScalePrefs.factor(hudScalePercent),
                    topStart = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PlayerCard(
                                title = "${state.player.nickname.uppercase(Locale.US)} · ${state.player.faction.shortTag()}",
                                subtitle = scaleHeaderLabel,
                                leading = { HudGlyph(HudIcons.MenuGrid, 20.dp, HudColors.TextPrimary) },
                                trailing = { HudGlyph(HudIcons.Emblem, 26.dp) },
                                onClick = { showProfile = true },
                            )
                        }
                    },
                    topEnd = {
                        HudChip(
                            text = "Скрыть визор",
                            compact = true,
                            onClick = { visorVisible = false },
                        )
                    },
                    bottomCenter = {
                        NavDock(
                            selected = HudTab.BASE,
                            icons = fallbackDockIcons,
                            onSelect = { tab ->
                                fallbackSelect(
                                    when (tab) {
                                        HudTab.GALAXY -> MapScale.GALAXY
                                        HudTab.SYSTEM -> MapScale.SYSTEM
                                        HudTab.BASE -> MapScale.BASE
                                    },
                                )
                            },
                        )
                    },
                )
            }

            // [V62c] Старый процедурный слой синих боковых скобок
            // (`VisorSideBrackets`) удалён: визор и края экрана рисует только
            // `visorFrame` в `HudChrome.kt`.

            // --- Тосты ошибок: капсула с подложкой вне зоны «ОПЕРАЦИИ» -------
            // [V62d-4] На БАЗЕ нехватка ресурсов уже показана красным в правой
            // панели: не дублируем её плашкой поверх 3D-планеты.
            val hideBaseResourceToast = scale == MapScale.BASE &&
                error.orEmpty().contains("Не хватает ресурс", ignoreCase = true)
            AnimatedVisibility(
                visible = error != null && !hideBaseResourceToast,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 54.dp)
                    // [V27-13] Тост отказов выше модального слоя (40f): раньше
                    // отказ из «ФЛОТА», верфи или контрактов уходил под
                    // модалку и выглядел как молчаливое нажатие.
                    .zIndex(42f),
            ) {
                error?.takeUnless { hideBaseResourceToast }?.let { message ->
                    VisorToast(message = message, tone = VisorColors.Danger)
                }
                notice?.let { message ->
                    VisorToast(message = message, tone = VisorColors.AccentHighlight)
                }
            }

            // --- 3. Выдвижная шторка действий (zIndex 14f..15f) ---
            // [V9-06] Когда правый ActionDrawer закрыт, контейнер полностью исключается
            // из композиции и hit-test, чтобы правая часть экрана скроллила 3D-сцену.
            if (drawerOpen && ownPlanet != null) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        // [V62e-6b] Шторки рисуются поверх центрированного дока (10f).
                        .zIndex(16f),
                ) {
                    val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
                    val slot = selectedSlotId?.let { ownPlanet.slot(it) }
                    // [V50] Тело шторки и её заголовок берут одну и ту же планету.
                    val remotePlanet = selectedRemotePlanet
                    val selectedAnomaly = selectedAnomalyId?.let { state.anomaly(it) }
                    val selectedCitadel = selectedCitadelId?.let { id ->
                        state.pirateCitadels.firstOrNull { it.id == id }
                    }
                    val selectedMission = selectedMissionId?.let { mid -> uiState.fleets.firstOrNull { it.missionId == mid } }
                    val selectedStationedPlanet = selectedStationedFleetPlanetId
                        ?.let { pid -> uiState.planet(pid) }
                        ?.takeIf { it.stationedFleet.values.any { count -> count > 0 } }
                    // [V50] В планетарном зуме scrim выключен: иначе он перехватывает
                    // свайпы вращения планеты и одиночный тап закрывает шторку.
                    if (drawerOpen && focusedPlanetId == null && pendingRemoteExitId == null) {
                        // [V34-02] Scrim дровера активируется через ~280 мс после
                        // появления: второй тап быстрого дабл-тапа не закрывает панель.
                        var drawerDismissArmed by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) {
                            delay(280)
                            drawerDismissArmed = true
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(drawerDismissArmed) {
                                    detectTapGestures {
                                        if (drawerDismissArmed) clearSelection()
                                    }
                                },
                        )
                    }
                    // [V50] Вертикаль шторки чужой планеты = шторка БАЗЫ:
                    // от `safeTopBelowBar` до нижнего края экрана.
                    val remoteDrawerHudScale = (maxHeight / 640.dp).coerceIn(0.5f, 1.25f)
                    val safeBottomInset = safeInsets.asPaddingValues().calculateBottomPadding()
                    val remoteDrawerTop = (safeTopBelowBar + hudTunerConfig.planetDrawerTopOffsetDp.dp) * remoteDrawerHudScale
                    // [V62e-5a] Нижний зазор шторки — 8–10 dp от края экрана.
                    // Гигантский отступ над доком (81 dp) убран: шторка тянется
                    // на всю свободную высоту, а нижняя кнопка действия закреплена.
                    val remoteDrawerBottom = (
                        (hudTunerConfig.bottomMarginDp.dp + hudTunerConfig.planetDrawerBottomOffsetDp.dp) *
                            remoteDrawerHudScale
                        ).coerceIn(8.dp, 10.dp) + safeBottomInset
                    val remoteDrawerEnd = hudTunerConfig.safeRightDp.dp * remoteDrawerHudScale
                    val isCompactSystemFocusDrawer = scale == MapScale.SYSTEM &&
                        (planetPanelOpen || selectedMission != null || selectedStationedPlanet != null) &&
                        slot == null &&
                        remotePlanet == null &&
                        selectedAnomaly == null
                    val isCompactOwnPlanetDrawer = isCompactSystemFocusDrawer && planetPanelOpen
                    // Карточка планеты сама владеет прокруткой (шапка закреплена,
                    // содержимое — в LazyColumn), поэтому дровер не оборачивает её
                    // во второй verticalScroll.
                    val planetPanelOwnsScroll = planetPanelOpen &&
                        slot == null &&
                        selectedMission == null &&
                        selectedStationedPlanet == null &&
                        remotePlanet == null &&
                        selectedAnomaly == null
                    val ownPlanetDamagedCount = ownPlanet.slots.count { CaptureDamage.needsRepair(it) }
                    // [V57] Синхронизируем появление шторки чужой планеты со стартом
                    // зума: мягкий fade-in ~220 мс во время подлёта вместо мгновенного рывка.
                    var remoteDrawerAlphaTarget by remember(remotePlanet?.id) {
                        mutableStateOf(if (remotePlanet != null) 0f else 1f)
                    }
                    LaunchedEffect(remotePlanet?.id) {
                        if (remotePlanet != null) {
                            remoteDrawerAlphaTarget = 0f
                            delay(80L)
                            remoteDrawerAlphaTarget = 1f
                        } else {
                            remoteDrawerAlphaTarget = 1f
                        }
                    }
                    val remoteDrawerAlpha by animateFloatAsState(
                        targetValue = remoteDrawerAlphaTarget,
                        animationSpec = tween(durationMillis = 220),
                        label = "remoteDrawerFadeIn",
                    )
                    ActionDrawer(
                        visible = drawerOpen,
                        accent = accent,
                        onClose = {
                            // [V50] Шторка уезжает до старта отлёта камеры.
                            if (scale == MapScale.SYSTEM && (selectedRemotePlanetId != null || approachPlanetId != null)) {
                                closePlanetFocus()
                            } else {
                                clearSelection()
                                if (scale == MapScale.SYSTEM) systemResetToken++
                            }
                        },
                        scrollable = drawerOpen && !planetPanelOwnsScroll && remotePlanet == null && selectedAnomaly == null && selectedCitadel == null && selectedMission == null,
                        // [V62e-7b] Шторка полёта/орбиты — по высоте контента, без пустого провала.
                        wrapHeight = selectedMission != null,
                        // [V44] Ширина дровера — из `HUD & 3D TUNER` (`МЕНЮ`).
                        widthFraction = if (isCompactSystemFocusDrawer) {
                            hudTunerConfig.planetDrawerWidthFraction
                        } else {
                            spec.drawerMaxWidthFraction
                        },
                        // [V62e-7b] Полная высота шторки и ширина 335–380 dp.
                        minWidth = 335.dp,
                        maxWidth = 380.dp,
                        // [QA-08] Заголовок слота постройки (или ПВО) закреплён
                        // в шапке дровера вместе с `[ X ]` снаружи прокрутки.
                        headerTitle = when {
                            // [V11-07] Один заголовок: тип постройки или ПУСТОЙ
                            // СЛОТ · #N (номер слота больше не отдельной строкой).
                            slot != null -> slot.type?.displayName?.uppercase(java.util.Locale.US)
                                ?: "ПУСТОЙ СЛОТ"
                            planetPanelOwnsScroll -> ownPlanet.name.uppercase(java.util.Locale.US)
                            // [A5] Реальное имя выбранного объекта вместо `ПАНЕЛЬ`.
                            remotePlanet != null -> remotePlanet.name.uppercase(java.util.Locale.US)
                            selectedAnomaly != null ->
                                selectedAnomaly.type.displayName.uppercase(java.util.Locale.US)
                            selectedCitadel != null ->
                                selectedCitadel.name.ifBlank { "ПИРАТСКАЯ ЦИТАДЕЛЬ" }
                                    .uppercase(java.util.Locale.US)
                            selectedMission != null ->
                                (localizedMissionTargetName(state, selectedMission)
                                    ?: selectedMission.missionType.displayName)
                                    .uppercase(java.util.Locale.US)
                            selectedStationedPlanet != null ->
                                selectedStationedPlanet.name.uppercase(java.util.Locale.US)
                            else -> null
                        },
                        headerBadge = when {
                            slot != null && CaptureDamage.needsRepair(slot) -> "ПОВРЕЖДЕНО"
                            planetPanelOwnsScroll && ownPlanetDamagedCount > 0 -> "ПОВР. $ownPlanetDamagedCount"
                            planetPanelOwnsScroll -> "ИНФРА 100%"
                            else -> null
                        },
                        headerBadgeColor = when {
                            slot != null && CaptureDamage.needsRepair(slot) -> VisorColors.ProgressAttack
                            planetPanelOwnsScroll && ownPlanetDamagedCount > 0 -> VisorColors.Warning
                            planetPanelOwnsScroll -> VisorColors.Gas
                            else -> VisorColors.ProgressAttack
                        },
                        headerIcon = when {
                            slot != null -> slot.type?.let { VisorIcons.buildingIcon(it) }
                            planetPanelOwnsScroll -> VisorIcons.factionEmblem(state.player.faction)
                            else -> null
                        },
                        // Дровер зажат в безопасной зоне МЕЖДУ верхним HUD-баром
                        // (MTL/GAS/CRY/VC + меню) и нижней навигацией.
                        // [V33-10] Верхний отступ поднят до 66 dp: панель
                        // `ПЕРЕБРОСКА` / `РЕЙД` / карточка планеты начинается
                        // ниже ряда чипов `АЛЬЯНС / ФЛОТ / КОСМЕТИКА / 1X / DEV`
                        // и не накрывает его даже при шрифте 1.3×.
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .graphicsLayer { alpha = if (remotePlanet != null) remoteDrawerAlpha else 1f }
                            .padding(
                                top = if (remotePlanet != null) remoteDrawerTop else 60.dp,
                                bottom = if (remotePlanet != null) remoteDrawerBottom else 10.dp,
                                end = if (remotePlanet != null) remoteDrawerEnd else 6.dp,
                            )
                            .zIndex(16f),
                    ) {
                        when {
                            slot != null -> {
                                SlotActionContent(
                                    planet = ownPlanet,
                                    slot = slot,
                                    now = now,
                                    voidCores = state.player.voidCores,
                                    accent = accent,
                                    onStartUpgrade = { type ->
                                        run { game.startUpgrade(ownPlanet.id, slot.slotId, type) }
                                    },
                                    onSpeedUp = {
                                        run { game.speedUpWithCores(ownPlanet.id, slot.slotId) }
                                    },
                                    onBuildShip = { shipType ->
                                        run { game.buildShips(ownPlanet.id, shipType, count = 1) }
                                    },
                                    onSpeedUpShipOrder = { orderId ->
                                        run { game.speedUpShipBuild(ownPlanet.id, orderId) }
                                    },
                                    onBuildTroop = { troop, count ->
                                        run { game.buildTroops(ownPlanet.id, troop, count) }
                                    },
                                    onSpeedUpTroopOrder = { orderId ->
                                        run { game.speedUpTroopBuild(ownPlanet.id, orderId) }
                                    },
                                    onBuildOrbitalDefense = { count ->
                                        run { game.buildOrbitalDefense(ownPlanet.id, count) }
                                    },
                                    onSpeedUpOrbitalDefenseOrder = { orderId ->
                                        run { game.speedUpOrbitalDefenseBuild(ownPlanet.id, orderId) }
                                    },
                                    onDemolish = {
                                        run { game.demolishBuilding(ownPlanet.id, slot.slotId) }
                                    },
                                    onRepair = {
                                        run { game.repairBuilding(ownPlanet.id, slot.slotId) }
                                    },
                                    onClearError = { error = null },
                                    localResources = ownPlanet.resources,
                                    empireFlagshipCount = empireFlagshipCount,
                                    flagshipLimit = flagshipLimit,
                                    balanceConfig = balanceConfig,
                                    techTree = state.techTree,
                                    onScanDeepSpace = {
                                        run { game.scanDeepSpace(ownPlanet.id) }
                                    },
                                    deepScanReadyAt = state.deepScanCooldowns[ownPlanet.id] ?: 0L,
                                    revealedCitadelCount = state.pirateCitadels.count {
                                        it.discoveredByPlayer && it.isActiveAt(now)
                                    },
                                )
                            }
                            selectedMission != null -> {
                                MissionFocusContent(
                                    state = uiState,
                                    mission = selectedMission,
                                    now = now,
                                    accent = accent,
                                    onRecall = {
                                        run { game.cancelMission(selectedMission.missionId) }
                                    },
                                    onBoost = {
                                        collectMissionSafely(selectedMission.missionId)
                                    },
                                    onReturnToSystem = { clearSelection() },
                                )
                            }
                            selectedStationedPlanet != null -> {
                                val stationedSystemName = state.system(selectedStationedPlanet.systemId)?.name
                                    ?: selectedStationedPlanet.systemId
                                val stationedFlagship = FleetLoadout.resolveFlagship(
                                    selectedStationedPlanet.stationedFleet,
                                    flagshipPlans[selectedStationedPlanet.id],
                                )
                                val stationedLoad = stationedFlagship?.let { carrier ->
                                    state.flagshipLoads.firstOrNull {
                                        it.planetId == selectedStationedPlanet.id && it.flagship.id == carrier.id
                                    }
                                }
                                StationedFleetFocusContent(
                                    planet = selectedStationedPlanet,
                                    systemName = stationedSystemName,
                                    flagship = stationedFlagship,
                                    accent = accent,
                                    flagshipName = stationedFlagship?.let {
                                        FlagshipNames.nameOf(
                                            state.player,
                                            selectedStationedPlanet.id,
                                            it,
                                        )
                                    }.orEmpty(),
                                    onRequestRenameFlagship = {
                                        if (stationedFlagship != null) {
                                            val currentName = FlagshipNames.nameOf(
                                                state.player,
                                                selectedStationedPlanet.id,
                                                stationedFlagship,
                                            ).ifBlank { FlagshipNames.DEFAULT }
                                            orbitFlagshipRenameTarget = FlagshipNames.key(
                                                selectedStationedPlanet.id,
                                                stationedFlagship,
                                            ) to currentName
                                        }
                                    },
                                    onUpgradeFlagship = {
                                        if (stationedFlagship != null) {
                                            run {
                                                game.upgradeFlagship(
                                                    selectedStationedPlanet.id,
                                                    stationedFlagship,
                                                )
                                            }
                                        }
                                    },
                                    flagshipCondition = stationedFlagship?.let {
                                        com.voidalliances.core.model.FlagshipConditions.of(
                                            state.player,
                                            selectedStationedPlanet.id,
                                            it,
                                        )
                                    },
                                    flagshipRepairCost = stationedFlagship?.let {
                                        state.balanceConfig.flagshipRepair.cost(it.tier)
                                    } ?: Resources(),
                                    now = now,
                                    onRepairFlagship = {
                                        if (stationedFlagship != null) {
                                            run {
                                                game.repairFlagship(
                                                    selectedStationedPlanet.id,
                                                    stationedFlagship,
                                                )
                                            }
                                        }
                                    },
                                    voidCores = state.player.voidCores,
                                    speedupRules = balanceConfig.speedup,
                                    onSpeedUpFlagshipRepair = {
                                        if (stationedFlagship != null) {
                                            run {
                                                game.speedUpFlagshipRepair(
                                                    selectedStationedPlanet.id,
                                                    stationedFlagship,
                                                )
                                            }
                                        }
                                    },
                                    // [V62e-7a] Карточка с карты системы работает с тем же
                                    // ангаром, что и вкладка `БАЗА → ФЛОТ`: без этих
                                    // колбэков эскорт выглядел сброшенным.
                                    flagshipEscort = stationedLoad?.escorts.orEmpty(),
                                    onTransferEscort = { ship, delta ->
                                        stationedFlagship?.let { carrier ->
                                            run {
                                                game.transferFlagshipEscort(
                                                    selectedStationedPlanet.id,
                                                    carrier,
                                                    ship,
                                                    delta,
                                                )
                                            }
                                        }
                                    },
                                    onLoadEscortAuto = {
                                        stationedFlagship?.let { carrier ->
                                            val hangar = stationedLoad?.escorts.orEmpty()
                                            var free = (FlagshipHangar.capacitySlots(carrier.tier) -
                                                FlagshipHangar.usedSlots(hangar)).coerceAtLeast(0)
                                            val available = FleetLoadout.combatShips(
                                                selectedStationedPlanet.stationedFleet
                                            ).filterKeys {
                                                it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO
                                            }
                                            val load = linkedMapOf<ShipType, Int>()
                                            available.keys
                                                .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
                                                .forEach { ship ->
                                                    val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                                                    val fits = minOf(available[ship] ?: 0, free / slot)
                                                    if (fits > 0) {
                                                        load[ship] = fits
                                                        free -= fits * slot
                                                    }
                                                }
                                            if (load.isNotEmpty()) {
                                                run {
                                                    game.loadFlagship(
                                                        selectedStationedPlanet.id,
                                                        carrier,
                                                        load,
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onUnloadEscortAll = {
                                        stationedFlagship?.let { carrier ->
                                            run {
                                                game.unloadFlagship(
                                                    selectedStationedPlanet.id,
                                                    carrier,
                                                )
                                            }
                                        }
                                    },
                                    showRelocateAction = true,
                                    relocateTargets = state.planets.filter { it.ownerId == state.player.id },
                                    onRelocateFlagship = { targetId ->
                                        if (stationedFlagship != null) {
                                            run(TacticalSound.WARP_ENGAGE) {
                                                val relocateName = FlagshipNames.nameOf(
                                                    state.player,
                                                    selectedStationedPlanet.id,
                                                    stationedFlagship,
                                                )
                                                game.launchFleet(
                                                    LaunchFleetRequest(
                                                        originPlanetId = selectedStationedPlanet.id,
                                                        targetPlanetId = targetId,
                                                        missionType = com.voidalliances.core.model.MissionType.DEPLOY,
                                                        ships = mapOf(stationedFlagship to 1),
                                                        troops = stationedLoad?.troops.orEmpty(),
                                                    )
                                                )
                                                game.renameFlagship(
                                                    FlagshipNames.key(targetId, stationedFlagship),
                                                    relocateName,
                                                )
                                            }
                                        }
                                    },
                                    onOpenFleetTroops = {
                                        clearSelection()
                                        showFleetTroops = true
                                    },
                                    onOpenPlanet = {
                                        clearSelection()
                                        selectedPlanetId = selectedStationedPlanet.id
                                        selectedSystemId = selectedStationedPlanet.systemId
                                        planetPanelOpen = true
                                    },
                                    onReturnToSystem = { clearSelection() },
                                )
                            }
                            remotePlanet != null -> {
                                RemotePlanetActionContent(
                                    state = state,
                                    originPlanet = ownPlanet,
                                    originOptions = state.planets.filter { it.ownerId == state.player.id },
                                    targetPlanet = remotePlanet,
                                    accent = accent,
                                    twoColumns = spec.drawerTwoColumns,
                                    troopPlans = troopPlans,
                                    onTroopPlanChange = { planetId, plan ->
                                        if (plan.isEmpty()) {
                                            troopPlans = troopPlans - planetId
                                        } else if (troopPlans[planetId] != plan) {
                                            troopPlans = troopPlans + (planetId to plan)
                                        }
                                    },
                                    flagships = flagshipPlans,
                                    onFlagshipChange = { planetId, ship ->
                                        if (flagshipPlans[planetId] != ship) {
                                            flagshipPlans = flagshipPlans + (planetId to ship)
                                        }
                                    },
                                    templates = state.player.flagshipTemplates,
                                    onApplyTemplate = { planetId, flagship, template ->
                                        run { game.applyFlagshipTemplate(template.id, planetId, flagship) }
                                    },
                                    onSaveTemplate = { name, troops ->
                                        run { game.saveFlagshipTemplate(name, troops, emptyMap()) }
                                    },
                                    onLaunchMission = { origin, missionType, ships, troops, cargo ->
                                        run(TacticalSound.WARP_ENGAGE) {
                                            // [V40-03] Эскорт флагмана лежит в ангаре
                                            // (`flagshipLoads`), а не на орбите:
                                            // перед вылетом возвращаем его на планету.
                                            ships.keys
                                                .firstOrNull { it.hull == ShipClass.CARRIER }
                                                ?.let { carrier ->
                                                    val load = state.flagshipLoads.firstOrNull {
                                                        it.planetId == origin.id && it.flagship.id == carrier.id
                                                    }
                                                    if (load != null && load.escorts.isNotEmpty()) {
                                                        game.unloadFlagship(origin.id, carrier)
                                                    }
                                                }
                                            game.launchFleet(
                                                LaunchFleetRequest(
                                                    originPlanetId = origin.id,
                                                    targetPlanetId = remotePlanet.id,
                                                    missionType = missionType,
                                                    ships = ships,
                                                    troops = troops,
                                                    cargo = cargo,
                                                )
                                            )
                                            selectedRemotePlanetId = null
                                        }
                                    },
                                    onClose = {
                                        if (scale == MapScale.SYSTEM && selectedRemotePlanetId != null) {
                                            closePlanetFocus()
                                        } else {
                                            selectedRemotePlanetId = null
                                        }
                                    },
                                    initialTabIndex = remoteStartTab,
                                    onOpenShipyard = { originId ->
                                        clearSelection()
                                        openBaseFor(originId)
                                        baseTab = BasePlanetTab.BUILDINGS
                                    },
                                    onOpenFleet = {
                                        clearSelection()
                                        showFleetTroops = true
                                    },
                                )
                            }
                            selectedAnomaly != null -> {
                                AnomalyActionContent(
                                    state = state,
                                    originPlanet = ownPlanet,
                                    originOptions = state.planets.filter { it.ownerId == state.player.id },
                                    anomaly = selectedAnomaly,
                                    now = now,
                                    accent = accent,
                                    flagships = flagshipPlans,
                                    onFlagshipChange = { planetId, ship ->
                                        if (flagshipPlans[planetId] != ship) {
                                            flagshipPlans = flagshipPlans + (planetId to ship)
                                        }
                                    },
                                    onRaid = { origin, ships ->
                                        run(TacticalSound.WARP_ENGAGE) {
                                            // [V40-03] Эскорт флагмана из ангара
                                            // возвращается на планету перед вылетом
                                            // на боевой сигнал.
                                            ships.keys
                                                .firstOrNull { it.hull == ShipClass.CARRIER }
                                                ?.let { carrier ->
                                                    val load = state.flagshipLoads.firstOrNull {
                                                        it.planetId == origin.id && it.flagship.id == carrier.id
                                                    }
                                                    if (load != null && load.escorts.isNotEmpty()) {
                                                        game.unloadFlagship(origin.id, carrier)
                                                    }
                                                }
                                            game.raidAnomaly(
                                                RaidAnomalyRequest(
                                                    originPlanetId = origin.id,
                                                    anomalyId = selectedAnomaly.id,
                                                    ships = ships,
                                                )
                                            )
                                            selectedAnomalyId = null
                                        }
                                    },
                                    onClose = { selectedAnomalyId = null },
                                    onOpenShipyard = { originId ->
                                        clearSelection()
                                        openBaseFor(originId)
                                        baseTab = BasePlanetTab.BUILDINGS
                                    },
                                    onOpenFleet = {
                                        clearSelection()
                                        showFleetTroops = true
                                    },
                                    onAutoLoadFlagshipEscort = { originId, carrier ->
                                        val origin = state.planet(originId) ?: return@AnomalyActionContent
                                        val load = state.flagshipLoads.firstOrNull {
                                            it.planetId == originId && it.flagship.id == carrier.id
                                        }
                                        val hangar = load?.escorts.orEmpty()
                                        var free = (FlagshipHangar.capacitySlots(carrier.tier) -
                                            FlagshipHangar.usedSlots(hangar)).coerceAtLeast(0)
                                        val available = FleetLoadout.combatShips(origin.stationedFleet)
                                            .filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO }
                                        val toLoad = linkedMapOf<ShipType, Int>()
                                        available.keys
                                            .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
                                            .forEach { ship ->
                                                val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                                                val fits = minOf(available[ship] ?: 0, free / slot)
                                                if (fits > 0) {
                                                    toLoad[ship] = fits
                                                    free -= fits * slot
                                                }
                                            }
                                        if (toLoad.isNotEmpty()) {
                                            run { game.loadFlagship(originId, carrier, toLoad) }
                                        }
                                    },
                                )
                            }
                            selectedCitadel != null -> {
                                CitadelActionContent(
                                    state = state,
                                    citadel = selectedCitadel,
                                    now = now,
                                    accent = accent,
                                    onAttack = { planet, chosenShips ->
                                        if (chosenShips.isNotEmpty()) {
                                            run(TacticalSound.WARP_ENGAGE) {
                                                game.attackPirateCitadel(
                                                    originPlanetId = planet.id,
                                                    citadelId = selectedCitadel.id,
                                                    ships = chosenShips,
                                                )
                                            }
                                            selectedCitadelId = null
                                        }
                                    },
                                    onClose = { selectedCitadelId = null },
                                )
                            }
                            planetPanelOpen -> {
                                val lastBattle = state.battleReports.lastOrNull()
                                val planetRaid = state.activeRaids
                                    .filter { it.targetPlanetId == ownPlanet.id && it.arrivesAt > now }
                                    .minByOrNull { it.arrivesAt }
                                PlanetActionContent(
                                    planet = ownPlanet,
                                    faction = state.player.faction,
                                    now = now,
                                    lastBattleId = lastBattle?.battleId,
                                    accent = accent,
                                    onOpenReplay = { battleId ->
                                        val rep = state.battleReports.firstOrNull { it.battleId == battleId }
                                        if (rep != null) {
                                            battleSummaryReport = rep
                                        }
                                    },
                                    localResources = ownPlanet.resources,
                                    onOpenBase = if (scale == MapScale.SYSTEM) {
                                        { openBaseFor(ownPlanet.id) }
                                    } else {
                                        null
                                    },
                                    onOpenFleetTroops = {
                                        clearSelection()
                                        showFleetTroops = true
                                    },
                                    onRepairAll = {
                                        run { game.repairAllBuildings(ownPlanet.id) }
                                    },
                                    onRepairSlot = { slotId ->
                                        run { game.repairBuilding(ownPlanet.id, slotId) }
                                    },
                                    balanceConfig = balanceConfig,
                                    incomingRaid = planetRaid,
                                    raidScannerLevel = RaidIntel.empireScannerLevel(state.planets, state.player.id),
                                    techTree = state.techTree,
                                    warpBeacon = state.warpBeacons[ownPlanet.systemId],
                                    warpBeaconRules = balanceConfig.warpBeacons,
                                    onBuildWarpBeacon = {
                                        run(TacticalSound.BUILD_START) { game.buildWarpBeacon(ownPlanet.id) }
                                    },
                                    onRepairWarpBeacon = {
                                        run(TacticalSound.BUILD_START) { game.repairWarpBeacon(ownPlanet.id) }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // [V63e/V63g] Единая заметная стеклянная плашка «БОЙ ЗАВЕРШЁН · ОТКРЫТЬ ОТЧЁТ →»
            // по центру сверху (под полосой ресурсов) на гарантированные 10 сек видимого показа.
            battleBannerReport?.let { latestReport ->
                if (battleBannerVisible) {
                    BattleBannerOverlay(
                        report = latestReport,
                        localPlayerId = state.player.id,
                        onOpenReport = {
                            seenReportIds += latestReport.battleId
                            if (latestReport.battleId !in dismissedReportIds) {
                                dismissedReportIds = dismissedReportIds + latestReport.battleId
                            }
                            battleBannerReport = null
                            battleBannerRemainingMs = 0L
                            pendingBattleSummary = null
                            battleSummaryReport = null
                            activeReplay = latestReport.toReplay()
                        },
                        onDismiss = {
                            seenReportIds += latestReport.battleId
                            if (latestReport.battleId !in dismissedReportIds) {
                                dismissedReportIds = dismissedReportIds + latestReport.battleId
                            }
                            battleBannerReport = null
                            battleBannerRemainingMs = 0L
                            pendingBattleSummary = null
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = safeTopBelowBar + 6.dp)
                            .zIndex(22f),
                    )
                }
            }

            // --- 3a. [17a] Split-экран БАЗЫ: закреплённая правая панель колонии ---
            // Панель живёт независимо от `drawerOpen`: слот и ИНФО открываются
            // прямо здесь и не закрывают 3D-сферу слева.
            if (visorVisible && ownPlanet != null && scale == MapScale.BASE) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        // [V62e-6b] Панель БАЗЫ рисуется поверх центрированного дока (10f).
                        .zIndex(16f),
                ) {
                    HudScaleScope(HudScalePrefs.factor(hudScalePercent)) {
                    val lastBattle = state.battleReports.lastOrNull()
                    val planetRaid = state.activeRaids
                        .filter { it.targetPlanetId == ownPlanet.id && it.arrivesAt > now }
                        .minByOrNull { it.arrivesAt }
                    val splitFlagship = FleetLoadout.resolveFlagship(
                        ownPlanet.stationedFleet,
                        flagshipPlans[ownPlanet.id],
                    )
                    val splitSystemName = state.system(ownPlanet.systemId)?.name ?: ownPlanet.systemId
                    // [V62e-4b] Реальные границы панели БАЗЫ от экрана и тюнера:
                    // ширина 42–46% экрана (ориентир 340–380 dp на смартфоне в
                    // ландшафте) с безопасным coerceIn, чтобы 3D-планета слева
                    // оставалась хорошо видна и кликабельна, а названия построек
                    // не резались троеточием. Верх — ниже правых кнопок бара
                    // (`safeTopBelowBar + planetDrawerTopOffsetDp`), низ — выше
                    // тап-зоны правого крыла дока, справа — `safeRightDp`.
                    val hudToScreen = (maxHeight / 640.dp).coerceIn(0.5f, 1.25f)
                    // [V62e-5a] Правая панель БАЗЫ: 37–40% ширины экрана
                    // (~300–325 dp на смартфоне), полная высота от нижнего края
                    // верхней панели кнопок до 8–10 dp от низа экрана.
                    val basePanelWidthFraction = hudTunerConfig.planetDrawerWidthFraction
                        .coerceIn(0.42f, 0.46f)
                    // [V62e-7b] Ширина панели БАЗЫ 380 dp с адаптивным пределом
                    // для узких экранов: 3D-планета слева остаётся видна.
                    val basePanelWidth = (maxWidth * 0.47f)
                        .coerceAtMost(380.dp)
                        .coerceAtLeast(260.dp)
                    val basePanelTop = (safeTopBelowBar + hudTunerConfig.planetDrawerTopOffsetDp.dp * 0.5f) * hudToScreen
                    val basePanelBottomRaw = (
                        hudTunerConfig.planetDrawerBottomOffsetDp.dp * hudToScreen
                        ).coerceIn(8.dp, 10.dp)
                    val basePanelBottom = basePanelBottomRaw / HudScalePrefs.factor(hudScalePercent)
                    // [A1-fix] Раньше здесь складывались рамка `HudOverlay` (`24 dp`)
                    // и `safeRightDp` (`24 dp`) — получалось `48 dp` на сторону.
                    // Панель живёт вне `HudOverlay`, поэтому достаточно `safeRightDp`:
                    // суммарный отступ `~24 dp`, как у верхнего бара и дока.
                    val basePanelEnd = hudTunerConfig.safeRightDp.dp * hudToScreen
                    // [V20-07] Панель выезжает слева→вправо 0 = на месте,
                    // 1 = полностью за правым краем. Анимация та же при уходе.
                    val basePanelShift by animateFloatAsState(
                        targetValue = if (basePanelVisible) 0f else 1f,
                        animationSpec = tween(durationMillis = if (basePanelVisible) 300 else 200),
                        label = "baseSplitPanelShift",
                    )
                    PlanetBaseSplitPanel(
                        planet = ownPlanet,
                        faction = state.player.faction,
                        accent = accent,
                        now = now,
                        selectedTab = baseTab,
                        onTabSelect = { baseTab = it },
                        selectedSlotId = selectedSlotId,
                        onSlotSelect = { selectedSlotId = it },
                        techTree = state.techTree,
                        balanceConfig = balanceConfig,
                        // [V27-07] Компактные действия в строке слота идут в те же
                        // существующие обработчики, что и карточка слота.
                        onSpeedUpSlot = { slot ->
                            run { game.speedUpWithCores(ownPlanet.id, slot.slotId) }
                        },
                        onUpgradeSlot = { slot ->
                            slot.type?.let { type ->
                                run { game.startUpgrade(ownPlanet.id, slot.slotId, type) }
                            }
                        },
                        onPrevColony = if (ownedPlanets.size >= 2) {
                            {
                                val idx = ownedPlanets.indexOfFirst { it.id == ownPlanet.id }.coerceAtLeast(0)
                                val prev = ownedPlanets[(idx - 1 + ownedPlanets.size) % ownedPlanets.size]
                                openBaseFor(prev.id)
                            }
                        } else {
                            null
                        },
                        onNextColony = if (ownedPlanets.size >= 2) {
                            {
                                val idx = ownedPlanets.indexOfFirst { it.id == ownPlanet.id }.coerceAtLeast(0)
                                val next = ownedPlanets[(idx + 1) % ownedPlanets.size]
                                openBaseFor(next.id)
                            }
                        } else {
                            null
                        },
                        // [V62e-7b] Тап по заголовку открывает ИМПЕРИЮ поверх панели;
                        // кнопка «✕» сразу закрывает планету и возвращает на СИСТЕМУ.
                        onOpenEmpire = { showEmpireOverview = true },
                        onClosePanel = {
                            clearSelection()
                            leaveBaseForSystem()
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(basePanelWidth)
                            .padding(top = basePanelTop, bottom = basePanelBottom, end = basePanelEnd)
                            .graphicsLayer {
                                translationX = basePanelShift * (size.width + basePanelEnd.toPx())
                                clip = false
                            }
                            .zIndex(16f),
                        fleetContent = {
                            StationedFleetFocusContent(
                                planet = ownPlanet,
                                systemName = splitSystemName,
                                flagship = splitFlagship,
                                accent = accent,
                                onOpenFleetTroops = {
                                    clearSelection()
                                    showFleetTroops = true
                                },
                                onOpenPlanet = { baseTab = BasePlanetTab.INFO },
                                onReturnToSystem = {
                                    clearSelection()
                                    leaveBaseForSystem()
                                },
                                flagshipName = splitFlagship?.let {
                                    FlagshipNames.nameOf(state.player, ownPlanet.id, it)
                                }.orEmpty(),
                                onRequestRenameFlagship = {
                                    if (splitFlagship != null) {
                                        val currentName = FlagshipNames.nameOf(
                                            state.player,
                                            ownPlanet.id,
                                            splitFlagship,
                                        ).ifBlank { FlagshipNames.DEFAULT }
                                        orbitFlagshipRenameTarget = FlagshipNames.key(
                                            ownPlanet.id,
                                            splitFlagship,
                                        ) to currentName
                                    }
                                },
                                onUpgradeFlagship = {
                                    if (splitFlagship != null) {
                                        run { game.upgradeFlagship(ownPlanet.id, splitFlagship) }
                                    }
                                },
                                flagshipCondition = splitFlagship?.let {
                                    com.voidalliances.core.model.FlagshipConditions.of(
                                        state.player,
                                        ownPlanet.id,
                                        it,
                                    )
                                },
                                flagshipRepairCost = splitFlagship?.let {
                                    state.balanceConfig.flagshipRepair.cost(it.tier)
                                } ?: Resources(),
                                now = now,
                                onRepairFlagship = {
                                    if (splitFlagship != null) {
                                        run { game.repairFlagship(ownPlanet.id, splitFlagship) }
                                    }
                                },
                                voidCores = state.player.voidCores,
                                speedupRules = balanceConfig.speedup,
                                onSpeedUpFlagshipRepair = {
                                    if (splitFlagship != null) {
                                        run { game.speedUpFlagshipRepair(ownPlanet.id, splitFlagship) }
                                    }
                                },
                                // [V33-04] Погрузка эскорта на вкладке `БАЗА → ФЛОТ`.
                                flagshipEscort = splitFlagship?.let { carrier ->
                                    state.flagshipLoads.firstOrNull {
                                        it.planetId == ownPlanet.id && it.flagship.id == carrier.id
                                    }?.escorts.orEmpty()
                                }.orEmpty(),
                                onTransferEscort = { ship, delta ->
                                    splitFlagship?.let { carrier ->
                                        run { game.transferFlagshipEscort(ownPlanet.id, carrier, ship, delta) }
                                    }
                                },
                                onLoadEscortAuto = {
                                    splitFlagship?.let { carrier ->
                                        val hangar = state.flagshipLoads.firstOrNull {
                                            it.planetId == ownPlanet.id && it.flagship.id == carrier.id
                                        }?.escorts.orEmpty()
                                        var free = (FlagshipHangar.capacitySlots(carrier.tier) -
                                            FlagshipHangar.usedSlots(hangar)).coerceAtLeast(0)
                                        val available = FleetLoadout.combatShips(ownPlanet.stationedFleet)
                                            .filterKeys {
                                                it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO
                                            }
                                        val load = linkedMapOf<ShipType, Int>()
                                        available.keys
                                            .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
                                            .forEach { ship ->
                                                val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                                                val fits = minOf(available[ship] ?: 0, free / slot)
                                                if (fits > 0) {
                                                    load[ship] = fits
                                                    free -= fits * slot
                                                }
                                            }
                                        if (load.isNotEmpty()) {
                                            run { game.loadFlagship(ownPlanet.id, carrier, load) }
                                        }
                                    }
                                },
                                onUnloadEscortAll = {
                                    splitFlagship?.let { carrier ->
                                        run { game.unloadFlagship(ownPlanet.id, carrier) }
                                    }
                                },
                            )
                            // Доступные транспорты CARGO этой колонии.
                            val transports = FleetLoadout.transportShips(ownPlanet.stationedFleet)
                                .filterValues { it > 0 }
                            VisorText(
                                "ГРУЗОВЫЕ ТРАНСПОРТЫ: ${transports.values.sum()}",
                                style = VisorType.micro,
                                color = VisorColors.VesperaSecondary,
                            )
                            if (transports.isEmpty()) {
                                VisorText(
                                    "НЕТ ТРАНСПОРТОВ НА ОРБИТЕ — ЗАКАЖИТЕ НА ВЕРФИ",
                                    style = VisorType.micro,
                                    color = VisorColors.TextDim,
                                    maxLines = 2,
                                )
                            } else {
                                transports.forEach { (ship, count) ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VisorIcon(
                                            imageVector = VisorIcons.ShipCargo,
                                            tint = VisorColors.VesperaSecondary,
                                            size = 12.dp,
                                        )
                                        VisorText(
                                            "${ship.hull.displayName} ${ship.tier.name}: $count",
                                            style = VisorType.micro,
                                            color = VisorColors.TextPrimary,
                                        )
                                    }
                                }
                            }
                            // [17a] Две разные отправки без дублей: боевой перенос
                            // носителя/эскорта и грузовой рейс CARGO.
                            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                            VisorText(
                                "ОТПРАВКА С ЭТОЙ КОЛОНИИ",
                                style = VisorType.micro,
                                color = VisorColors.TextDim,
                            )
                            // [V24-04] Кнопки действительно открывают сценарий
                            // вылета: нужна вкладка «ФЛОТ» с «ПЕРЕМЕСТИТЬ» или
                            // «ТРАНСПОРТ». Раньше они ставили цель = сама база,
                            // отправка блокировалась и тап ни к чему не вёл.
                            val canRelocate = splitFlagship != null && ownedPlanetIds.size > 1
                            val canTransport = transports.isNotEmpty() && ownedPlanetIds.size > 1
                            VisorPrimaryButton(
                                label = "ПЕРЕБРОСКА ФЛОТА",
                                accent = accent,
                                enabled = canRelocate,
                                onClick = {
                                    clearSelection()
                                    fleetTabRequest = 0
                                    cargoRunTargetId = null
                                    showFleetTroops = true
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                            )
                            if (!canRelocate) {
                                VisorText(
                                    "НЕТ ДОСТУПНОГО ФЛАГМАНА НА ОРБИТЕ",
                                    style = VisorType.micro,
                                    color = VisorColors.TextDim,
                                    maxLines = 1,
                                )
                            }
                            VisorPrimaryButton(
                                label = "ТРАНСПОРТ",
                                accent = VisorColors.Gas,
                                enabled = canTransport,
                                onClick = {
                                    clearSelection()
                                    fleetTabRequest = 1
                                    cargoRunTargetId = null
                                    showFleetTroops = true
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                            )
                            if (!canTransport) {
                                VisorText(
                                    "НЕТ СВОБОДНОГО ТРАНСПОРТА НА КОЛОНИИ",
                                    style = VisorType.micro,
                                    color = VisorColors.TextDim,
                                    maxLines = 1,
                                )
                            }
                        },
                        infoContent = {
                            // [V62e-6b] Биом, орбита и бейдж ИНФРА перенесены из шапки
                            // БАЗЫ во вкладку ИНФО.
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorText(
                                    "${ownPlanet.biome.displayName.uppercase(java.util.Locale.US)} · ОРБИТА ${ownPlanet.orbit}",
                                    style = VisorType.micro,
                                    color = VisorColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                val infoDamaged = ownPlanet.slots.count { CaptureDamage.needsRepair(it) }
                                if (infoDamaged > 0) {
                                    VisorBadge(text = "ПОВР. $infoDamaged", color = VisorColors.Warning)
                                } else {
                                    VisorBadge(text = "ИНФРА 100%", color = VisorColors.Gas)
                                }
                            }
                            Box(Modifier.fillMaxWidth().weight(1f)) {
                            PlanetActionContent(
                                planet = ownPlanet,
                                faction = state.player.faction,
                                now = now,
                                lastBattleId = lastBattle?.battleId,
                                accent = accent,
                                onOpenReplay = { battleId ->
                                    val rep = state.battleReports.firstOrNull { it.battleId == battleId }
                                    if (rep != null) {
                                        battleSummaryReport = rep
                                    }
                                },
                                localResources = ownPlanet.resources,
                                onOpenFleetTroops = {
                                    clearSelection()
                                    showFleetTroops = true
                                },
                                onRepairAll = {
                                    run { game.repairAllBuildings(ownPlanet.id) }
                                },
                                onRepairSlot = { slotId ->
                                    run { game.repairBuilding(ownPlanet.id, slotId) }
                                },
                                balanceConfig = balanceConfig,
                                incomingRaid = planetRaid,
                                raidScannerLevel = RaidIntel.empireScannerLevel(state.planets, state.player.id),
                                techTree = state.techTree,
                                warpBeacon = state.warpBeacons[ownPlanet.systemId],
                                warpBeaconRules = balanceConfig.warpBeacons,
                                onBuildWarpBeacon = {
                                    run(TacticalSound.BUILD_START) { game.buildWarpBeacon(ownPlanet.id) }
                                },
                                onRepairWarpBeacon = {
                                    run(TacticalSound.BUILD_START) { game.repairWarpBeacon(ownPlanet.id) }
                                },
                                showSubtitle = false,
                            )
                            }
                            }
                        },
                        // [V43] Кнопка `УЛУЧШИТЬ` закреплена внизу панели слота.
                        onStartUpgrade = { slot, type ->
                            run(TacticalSound.BUILD_START) { game.startUpgrade(ownPlanet.id, slot.slotId, type) }
                        },
                        slotDetailContent = { slot ->
                            SlotActionContent(
                                planet = ownPlanet,
                                slot = slot,
                                now = now,
                                voidCores = state.player.voidCores,
                                accent = accent,
                                onStartUpgrade = { type ->
                                    run(TacticalSound.BUILD_START) { game.startUpgrade(ownPlanet.id, slot.slotId, type) }
                                },
                                onSpeedUp = {
                                    run { game.speedUpWithCores(ownPlanet.id, slot.slotId) }
                                },
                                onBuildShip = { shipType ->
                                    run(TacticalSound.BUILD_START) { game.buildShips(ownPlanet.id, shipType, count = 1) }
                                },
                                onSpeedUpShipOrder = { orderId ->
                                    run { game.speedUpShipBuild(ownPlanet.id, orderId) }
                                },
                                onBuildTroop = { troop, count ->
                                    run(TacticalSound.BUILD_START) { game.buildTroops(ownPlanet.id, troop, count) }
                                },
                                onSpeedUpTroopOrder = { orderId ->
                                    run { game.speedUpTroopBuild(ownPlanet.id, orderId) }
                                },
                                onBuildOrbitalDefense = { count ->
                                    run(TacticalSound.BUILD_START) { game.buildOrbitalDefense(ownPlanet.id, count) }
                                },
                                onSpeedUpOrbitalDefenseOrder = { orderId ->
                                    run { game.speedUpOrbitalDefenseBuild(ownPlanet.id, orderId) }
                                },
                                onDemolish = {
                                    run { game.demolishBuilding(ownPlanet.id, slot.slotId) }
                                },
                                onRepair = {
                                    run { game.repairBuilding(ownPlanet.id, slot.slotId) }
                                },
                                onClearError = { error = null },
                                localResources = ownPlanet.resources,
                                empireFlagshipCount = empireFlagshipCount,
                                flagshipLimit = flagshipLimit,
                                balanceConfig = balanceConfig,
                                techTree = state.techTree,
                                onScanDeepSpace = {
                                    run { game.scanDeepSpace(ownPlanet.id) }
                                },
                                deepScanReadyAt = state.deepScanCooldowns[ownPlanet.id] ?: 0L,
                                revealedCitadelCount = state.pirateCitadels.count {
                                    it.discoveredByPlayer && it.isActiveAt(now)
                                },
                                // [V43] Кнопка `УЛУЧШИТЬ` уже закреплена внизу панели:
                                // в прокрутке её второй экземпляр не нужен.
                                showUpgradeButton = false,
                            )
                        },
                    )
                    }
                }
            }

            // --- 4. Единый верхний модальный слой строго поверх всего HUD и шторок (zIndex 40f) ---
            // Сдвиг и масштаб тюнера (`modalOffsetX/Y`, `modalWidthScale/HeightScale`) применяются
            // внутри `VisorModalBackdrop` строго к содержимому окна, чтобы scrim всегда закрывал весь экран.
            if (modalOpen) {
                HudScaleScope(HudScalePrefs.factor(hudScalePercent)) {
                    AppModalHost(
                        hostState = AppModalHostState(
                            game = game,
                            state = state,
                            scope = scope,
                            accent = accent,
                            now = now,
                            safeInsets = safeInsets,
                            ownPlanet = ownPlanet,
                            selectedPlanetId = selectedPlanetId,
                            commander = commander,
                            rookieShieldAvailable = rookieShield.available,
                            rookieShieldEnabled = rookieShield.active,
                            visorVisible = visorVisible,
                            hudScalePercent = hudScalePercent,
                            debugPlanetName = debugBasePlanet?.name ?: "-",
                            debugBiomeName = (debugBiomeOverride ?: debugBasePlanet?.biome)?.name ?: "-",
                            speedLabel = speedLabel,
                            galaxyDemoEnabled = galaxyDemoEnabled,
                            hudChromeV41 = hudChromeV41,
                            hudTunerEnabled = hudTunerEnabled,
                            showExitConfirm = showExitConfirm,
                            showAdminPanel = showAdminPanel,
                            showProfile = showProfile,
                            showCosmetics = showCosmetics,
                            showSettings = showSettings,
                            battleSummaryReport = battleSummaryReport,
                            activeReplay = activeReplay,
                            showAlliance = showAlliance,
                            allianceNameInput = allianceNameInput,
                            allianceTagInput = allianceTagInput,
                            allianceMessageInput = allianceMessageInput,
                            showContracts = showContracts,
                            showBaseSlots = showBaseSlots,
                            orbitFlagshipRenameTarget = orbitFlagshipRenameTarget,
                            showEmpireOverview = showEmpireOverview,
                            showPrologue = showPrologue,
                            showTech = showTech,
                            showFleetTroops = showFleetTroops,
                            troopPlans = troopPlans,
                            flagshipLimit = flagshipLimit,
                            cargoRunTargetId = cargoRunTargetId,
                            fleetTabRequest = fleetTabRequest,
                            showDebugLog = showDebugLog,
                            showEmpireLog = showEmpireLog,
                            showOfflineSummary = showOfflineSummary,
                        ),
                        callbacks = AppModalHostCallbacks(
                            runAction = { sound, block -> run(sound, block) },
                            onDismissExitConfirm = { showExitConfirm = false },
                            onExitApp = {
                                showExitConfirm = false
                                (context as? Activity)?.finish()
                            },
                            onDismissAdminPanel = { showAdminPanel = false },
                            onOpenDebugLogFromAdmin = {
                                showAdminPanel = false
                                showDebugLog = true
                            },
                            onToggleGalaxyDemo = { enabled ->
                                galaxyDemoEnabled = enabled
                                if (enabled) {
                                    clearSelection()
                                    scale = MapScale.GALAXY
                                }
                            },
                            onToggleHudChrome = toggleHudChrome,
                            onToggleHudTunerFromAdmin = { enabled ->
                                toggleHudTuner(enabled)
                                if (enabled) {
                                    hudTunerExpandSignal++
                                    showAdminPanel = false
                                }
                            },
                            onSelectPlanetFromProfile = { planetId ->
                                val target = state.planet(planetId)
                                if (target != null && target.ownerId == state.player.id) {
                                    openBaseFor(target.id)
                                }
                                showProfile = false
                            },
                            onDismissProfile = { showProfile = false },
                            onDismissCosmetics = { showCosmetics = false },
                            onToggleVisor = { visorVisible = !visorVisible },
                            onSelectHudScale = { percent ->
                                hudScalePercent = HudScalePrefs.normalize(percent)
                                HudScalePrefs.save(context, hudScalePercent)
                            },
                            onCycleDebugPlanet = {
                                val planets = state.planets
                                if (planets.isNotEmpty()) {
                                    val currentId = debugPlanetId ?: ownPlanet?.id
                                    val idx = planets.indexOfFirst { it.id == currentId }
                                    val next = planets.getOrNull(if (idx < 0) 0 else (idx + 1) % planets.size)
                                    debugPlanetId = next?.id
                                    debugBiomeOverride = null
                                }
                            },
                            onCycleDebugBiome = {
                                val biomes = Biome.entries
                                val current = debugBiomeOverride ?: debugBasePlanet?.biome ?: Biome.TERRAN
                                val idx = biomes.indexOf(current).coerceAtLeast(0)
                                debugBiomeOverride = biomes[(idx + 1) % biomes.size]
                            },
                            onResetDebug = {
                                debugPlanetId = null
                                debugBiomeOverride = null
                            },
                            onOpenCosmeticsFromSettings = {
                                showSettings = false
                                showCosmetics = true
                            },
                            onOpenAllianceFromSettings = {
                                showSettings = false
                                showAlliance = true
                            },
                            onOpenDevMenuFromSettings = if (BuildConfig.ENABLE_DEV_MENU) {
                                {
                                    showSettings = false
                                    showAdminPanel = true
                                }
                            } else {
                                null
                            },
                            onCycleSpeed = cycleSimulationSpeed,
                            onRequestExitFromSettings = {
                                showSettings = false
                                showExitConfirm = true
                            },
                            onDismissSettings = { showSettings = false },
                            onDismissBattleSummary = { report ->
                                seenReportIds += report.battleId
                                if (report.battleId !in dismissedReportIds) {
                                    dismissedReportIds = dismissedReportIds + report.battleId
                                }
                                if (battleBannerReport?.battleId == report.battleId) {
                                    battleBannerReport = null
                                    battleBannerRemainingMs = 0L
                                }
                                battleSummaryReport = null
                            },
                            onWatchBattleReplay = { report ->
                                seenReportIds += report.battleId
                                if (report.battleId !in dismissedReportIds) {
                                    dismissedReportIds = dismissedReportIds + report.battleId
                                }
                                battleSummaryReport = null
                                activeReplay = report.toReplay()
                            },
                            onExitBattleReplay = { replay ->
                                seenReportIds += replay.report.battleId
                                if (replay.report.battleId !in dismissedReportIds) {
                                    dismissedReportIds = dismissedReportIds + replay.report.battleId
                                }
                                if (battleBannerReport?.battleId == replay.report.battleId) {
                                    battleBannerReport = null
                                    battleBannerRemainingMs = 0L
                                }
                                activeReplay = null
                                battleSummaryReport = null
                                pendingBattleSummary = null
                            },
                            onAllianceNameChange = { allianceNameInput = it },
                            onAllianceTagChange = { allianceTagInput = it },
                            onAllianceMessageChange = { allianceMessageInput = it },
                            onCloseAlliance = { showAlliance = false },
                            onCloseContracts = { showContracts = false },
                            onCloseBaseSlots = { showBaseSlots = false },
                            onPickBaseSlot = { slotId ->
                                showBaseSlots = false
                                baseTab = BasePlanetTab.BUILDINGS
                                basePanelVisible = true
                                selectedSlotId = slotId
                                planetPanelOpen = false
                                selectedRemotePlanetId = null
                                selectedAnomalyId = null
                                selectedMissionId = null
                                selectedStationedFleetPlanetId = null
                            },
                            onSaveOrbitFlagshipRename = { flagshipKey, newName ->
                                run { game.renameFlagship(flagshipKey, newName) }
                                orbitFlagshipRenameTarget = null
                            },
                            onDismissOrbitFlagshipRename = { orbitFlagshipRenameTarget = null },
                            onSelectColonyFromOverview = { colony ->
                                showEmpireOverview = false
                                openBaseFor(colony.id, instant = true)
                            },
                            onSelectSystemFromOverview = { sys ->
                                showEmpireOverview = false
                                selectedSystemId = sys.id
                                ownedPlanets.firstOrNull { it.systemId == sys.id }?.let { selectedPlanetId = it.id }
                                baseLeaving = false
                                basePanelVisible = false
                                approachPlanetId = null
                                clearSelection()
                                scale = MapScale.SYSTEM
                                systemResetToken++
                            },
                            onCloseEmpireOverview = { showEmpireOverview = false },
                            onDismissPrologue = {
                                showPrologue = false
                                run { game.dismissPrologue() }
                            },
                            onClosePrologue = { showPrologue = false },
                            onOpenBaseForLab = { targetPlanetId ->
                                showTech = false
                                openBaseFor(targetPlanetId, instant = true)
                                baseTab = BasePlanetTab.BUILDINGS
                            },
                            onCloseTech = { showTech = false },
                            onTroopPlansChange = { troopPlans = it },
                            onCloseFleetTroops = {
                                showFleetTroops = false
                                cargoRunTargetId = null
                                fleetTabRequest = null
                            },
                            onCloseDebugLog = { showDebugLog = false },
                            onOpenBattleReportFromLog = { battleId ->
                                val rep = state.battleReports.firstOrNull { it.battleId == battleId }
                                if (rep != null) {
                                    showEmpireLog = false
                                    activeReplay = rep.toReplay()
                                }
                            },
                            onCloseEmpireLog = { showEmpireLog = false },
                            onDismissOfflineSummary = { showOfflineSummary = false },
                        ),
                    )
                }
            }
        // [V44b] Тюнер живёт в корневом слое поверх HUD и шторок: он не
        // зависит от `modalOpen`, поэтому чип и панель не исчезают вместе
        // с `DEV MENU`.
        // [A1-fix] На экране сплэша/проверки обновлений панель тюнера не
        // показывается: он появляется только на игровых экранах.
        if (hudTunerEnabled && BuildConfig.ENABLE_DEV_MENU && !splashVisible) {
            HudTunerOverlay(
                config = hudTunerConfig,
                onChange = updateHudTuner,
                onReset = { updateHudTuner(HudTunerConfig.DEFAULT) },
                // [V44e] Выбор элемента тоже разворачивает панель.
                expandSignal = hudTunerExpandSignal + tunerPicker.expandSignal,
                picker = tunerPicker,
                // [V62e-4a] Модалки и шторки важнее инспектора: панель временно скрывается.
                suppressed = overlayOpen,
                modifier = Modifier.zIndex(100f),
            )
        }
        // [V27-10] Сплэш/гейт объявлен последним в корневом `Box`: его
        // `BackHandler` регистрируется после общего, поэтому «Назад» под
        // гейтом обновления ничего не закрывает. Отрисовка — по zIndex 90f.
        KeyArtSplashOverlay(
            modifier = Modifier.zIndex(90f),
            onVisibilityChange = { splashVisible = it },
        )
    }
    }
}
