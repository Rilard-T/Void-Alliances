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
    // [V65h-1] Монотонный токен запроса подлёта: гарантирует, что отменённый
    // корутинный таймер `openBaseFor` никогда не вернёт БАЗУ после закрытия `[X]`.
    var approachRequestId by remember { mutableIntStateOf(0) }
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
    // [V63i] Последняя планета в фокусе (включая чужие вроде UMBRA REACH),
    // чтобы при закрытии отлёт камеры шёл именно от неё, а не от стартовой колонии.
    var lastPullBackPlanetId by remember { mutableStateOf<String?>(null) }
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
    // [V65h-2] Фокус `ФЛОТ → ФЛАГМАНЫ` на флагмане из карточки вылета аномалии.
    var fleetFlagshipFocusKey by remember { mutableStateOf<String?>(null) }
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
    var eventToastPrimed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        DevLog.info("App", "Void Alliances started: planets=${state.planets.size}, systems=${state.systems.size}")
    }
    LaunchedEffect(state.empireEvents) {
        val visibleEvents = state.empireEvents.filterNot(::isEmptyOfflineSummaryEvent)
        if (!eventToastPrimed) {
            visibleEvents.forEach { loggedEventIds.add(it.id) }
            eventToastPrimed = true
            return@LaunchedEffect
        }
        visibleEvents.forEach { evt ->
            if (loggedEventIds.add(evt.id)) {
                DevLog.info("Empire", "${evt.kind.name}: ${evt.title}${if (evt.detail.isNotBlank()) " — ${evt.detail}" else ""}")
                // [V70c] Спокойный тост мирной разведки (добыча на борту, VC получены)
                // и выгрузки трофеев при посадке возвращающегося флота на базу.
                when {
                    evt.kind == EmpireEventKind.ANOMALY_SCOUTED && evt.detail.isNotBlank() -> {
                        notice = if (evt.detail.contains("НА БОРТУ:")) {
                            val onboardPart = evt.detail.substringAfter("НА БОРТУ:").trim()
                            "${evt.title} · Добыча на борту (возврат): $onboardPart"
                        } else {
                            "${evt.title} · ${evt.detail}"
                        }
                    }
                    evt.kind == EmpireEventKind.FLEET_RETURNED && evt.detail.contains("ТРОФЕИ ВЫГРУЖЕНЫ:") -> {
                        val trophyPart = evt.detail.substringAfter("ТРОФЕИ ВЫГРУЖЕНЫ:").trim()
                        val baseName = evt.title.substringAfter("·", "").trim()
                        notice = if (baseName.isNotBlank()) {
                            "Трофеи выгружены · $baseName: $trophyPart"
                        } else {
                            "Трофеи выгружены на базу: $trophyPart"
                        }
                    }
                }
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
        approachRequestId++
        if (scale != MapScale.SYSTEM) {
            clearSelection()
            return
        }
        val leavingRemote = selectedRemotePlanetId
        val wasFocused = leavingRemote != null || approachPlanetId != null || pendingRemoteExitId != null
        lastPullBackPlanetId = leavingRemote ?: approachPlanetId ?: pendingRemoteExitId ?: lastPullBackPlanetId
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
        val myApproachToken = ++approachRequestId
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
                // [V65h-1] Переход прерываем, если за это время поступил новый запрос,
                // нажали `[X]` или игрок ушёл из системы — без двойного отскока.
                if (approachRequestId != myApproachToken || scale != MapScale.SYSTEM || approachPlanetId != target.id) {
                    return@launch
                }
                approachPlanetId = null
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
        if (scale != MapScale.BASE || baseLeaving) return
        // [V48/V65h-1] Пины построек гаснут в первом кадре ухода; отменяем любые
        // отложенные корутины входа, чтобы закрытие `[X]` шло ровно за один проход.
        approachRequestId++
        baseLeaving = true
        approachPlanetId = null
        basePanelVisible = false
        scope.launch {
            delay(BASE_EXIT_MS)
            if (scale == MapScale.BASE && baseLeaving) {
                clearSelection()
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
            // [V70b] Бесшовный выход из `GALAXY` в `SYSTEM`: держим `StarfieldBackdrop`
            // поверх `GLSurfaceView` (но ниже 2D-HUD) и не показываем 2D-подписи системы
            // до первого живого GL-кадра (с таймаутом-страховкой 220 мс).
            val glSurfaceHidden = scale == MapScale.GALAXY
            val glRenderPaused = modalOpen || splashVisible || glSurfaceHidden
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
                        if (!planetDepartureActive && !baseLeaving &&
                            (focusedPlanetId == null || planet.id != focusedPlanetId)
                        ) {
                            onPlanetFromMap(planet)
                        }
                    },
                    onAnomalyTap = { anomaly ->
                        if (!planetDepartureActive && !baseLeaving &&
                            focusedPlanetId == null && pendingRemoteExitId == null
                        ) {
                            clearSelection()
                            selectedAnomalyId = anomaly.id
                        }
                    },
                    suppressBackgroundTap = focusedPlanetId != null || pendingRemoteExitId != null,
                    renderPaused = glRenderPaused,
                    surfaceHidden = glSurfaceHidden,
                    onFirstFrameRendered = { systemGlFrameReady = true },
                    pullBackToken = if (scale == MapScale.BASE || focusedPlanetId != null) 0 else systemPullBackToken,
                    systemResetToken = if (scale == MapScale.BASE || focusedPlanetId != null) 0 else systemResetToken,
                    pullBackPlanetId = focusedPlanetId ?: lastPullBackPlanetId ?: ownPlanet?.id,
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
                if (!glSurfaceHidden && !systemGlFrameReady) {
                    Box(Modifier.fillMaxSize().background(VisorColors.Void).zIndex(1.5f))
                    StarfieldBackdrop(Modifier.fillMaxSize().zIndex(1.6f))
                }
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
                        val showMapLabels = systemGlFrameReady && visorVisible && !overlayOpen &&
                            focusedPlanetId == null && pendingRemoteExitId == null &&
                            !planetDepartureActive && systemCameraFocus == null &&
                            selectedSlotId == null && selectedAnomalyId == null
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
                            showLabels = showMapLabels || mapLabelsAlpha > 0.01f,
                            projectionActive = (showMapLabels || mapLabelsAlpha > 0.01f) && !modalOpen && !splashVisible,
                            labelInsets = safeInsets,
                            now = now,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = effectiveLabelsAlpha }
                                .zIndex(2.1f),
                        )
                        if (systemGlFrameReady && visorVisible && approachPlanetId == null && !planetDepartureActive &&
                            pendingRemoteExitId == null && (!overlayOpen || selectedAnomalyId != null)
                        ) {
                            SystemAnomalyHoloLayer(
                                state = uiState,
                                systemId = activeSystemId,
                                projection = projection,
                                selectedAnomalyId = selectedAnomalyId,
                                hideSelectedLabel = drawerOpen,
                                projectionActive = !modalOpen && !splashVisible,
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
            val ownedPlanets = remember(state.planets, state.player.id) {
                state.planets.filter { it.ownerId == state.player.id }
            }
            val ownedPlanetIds = remember(ownedPlanets) { ownedPlanets.mapTo(HashSet()) { it.id } }
            val ownedSystems = remember(state.systems, ownedPlanets) {
                state.systems.filter { sys -> ownedPlanets.any { it.systemId == sys.id } }
            }
            val homeSystemId = ownedPlanets.firstOrNull()?.systemId ?: state.systems.firstOrNull()?.id
            val raidAlertTimeBucket = if (state.activeRaids.isEmpty()) 0L else now / 1_000L
            val empireAlertLevel = remember(ownedPlanets, state.activeRaids, raidAlertTimeBucket) {
                computeEmpireAlertLevel(ownedPlanets, ownedPlanetIds, state.activeRaids, now)
            }
            val productionTooltipText = remember(scale, ownPlanet, ownedPlanets, state.player.faction, balanceConfig, state.techTree) {
                computeProductionTooltipText(scale, ownPlanet, ownedPlanets, state.player.faction, balanceConfig, state.techTree)
            }
            val unreadEmpireEvents = remember(state.empireEvents, seenEmpireEventIds) {
                state.empireEvents.count {
                    !isEmptyOfflineSummaryEvent(it) && it.id !in seenEmpireEventIds
                }
            }
            val hasRaidUnread = remember(state.empireEvents, seenEmpireEventIds) {
                state.empireEvents.any {
                    !isEmptyOfflineSummaryEvent(it) &&
                        it.id !in seenEmpireEventIds &&
                        (
                            it.kind == EmpireEventKind.PIRATE_RAID ||
                                it.kind == EmpireEventKind.PIRATE_RAID_WARNING ||
                                it.kind == EmpireEventKind.AI_RAID ||
                                it.kind == EmpireEventKind.AI_RAID_WARNING
                            )
                }
            }
            val activeSystemName = remember(state.systems, activeSystemId) {
                activeSystemId?.let { state.system(it)?.name } ?: "—"
            }
            val scaleHeaderLabel = remember(scale, activeSystemName, ownPlanet?.name, galaxyDemoEnabled, state.systems.size) {
                computeScaleHeaderLabel(
                    scale = scale,
                    activeSystemName = activeSystemName,
                    ownPlanetName = ownPlanet?.name,
                    galaxyDemoEnabled = galaxyDemoEnabled,
                    systemsCount = state.systems.size,
                )
            }

            val pendingAllianceApps = remember(state.alliances, state.player.id) {
                state.playerAlliance()?.pendingApplications?.size ?: 0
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
            // [QA-08/V67c] Бейджи разделов верхнего HUD в `remember` (не пересчитываются каждые 500 мс).
            val contractsTimeBucket = state.serverTimestamp / 5_000L
            val availableContracts = remember(state.contracts, state.planets, state.player.id, contractsTimeBucket) {
                computeAvailableContractsCount(state)
            }
            val availableTech = remember(state.techTree, state.planets, state.player.id) {
                computeAvailableTechCount(state)
            }
            val speedLabel = SimulationSpeed.labelFor(state.timeScale)
            // [V41] Живой счётчик карточки `ФЛОТ` в нижнем доке.
            val hudFleetCount = remember(state.fleets, ownedPlanets, state.player.id) {
                computeHudFleetCount(state.fleets, ownedPlanets, state.player.id)
            }
            // [V46] Единый верхний/нижний запас от верхнего бара и блока `ОПЕРАЦИИ`:
            // HudOverlay уже добавляет `24 dp` по периметру для угловых слотов.
            val hudInsets = remember(hudTunerConfig) { computeHudSafeInsets(hudTunerConfig) }
            val safeTopBelowBar = hudInsets.safeTopBelowBar
            val hudTopInsetBelowBar = hudInsets.hudTopInsetBelowBar
            val safeBottomAboveOps = hudInsets.safeBottomAboveOps
            val hudBottomInsetAboveOps = hudInsets.hudBottomInsetAboveOps
            // [V41a/V67c] Стабильный обработчик скорости для верхнего бара.
            val cycleSimulationSpeed: () -> Unit = remember(game, scope) {
                {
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
            }
            if (scale == MapScale.SYSTEM) {
                SystemHudSection(
                    hudState = SystemHudState(
                        game = game,
                        state = state,
                        accent = accent,
                        now = now,
                        scale = scale,
                        visorVisible = visorVisible,
                        hudChromeV41 = hudChromeV41,
                        hudScalePercent = hudScalePercent,
                        hudTunerConfig = hudTunerConfig,
                        hudTopInsetBelowBar = hudTopInsetBelowBar,
                        hudBottomInsetAboveOps = hudBottomInsetAboveOps,
                        activeSystemId = activeSystemId,
                        ownedPlanets = ownedPlanets,
                        ownedSystems = ownedSystems,
                        ownPlanet = ownPlanet,
                        focusedPlanetId = focusedPlanetId,
                        pendingRemoteExitId = pendingRemoteExitId,
                        planetDepartureActive = planetDepartureActive,
                        systemCameraFocus = systemCameraFocus,
                        highestHq = highestHq,
                        balanceConfig = balanceConfig,
                        scaleHeaderLabel = scaleHeaderLabel,
                        productionTooltipText = productionTooltipText,
                        availableContracts = availableContracts,
                        availableTech = availableTech,
                        unreadEmpireEvents = unreadEmpireEvents,
                        hasRaidUnread = hasRaidUnread,
                        pendingAllianceApps = pendingAllianceApps,
                        speedLabel = speedLabel,
                        hudFleetCount = hudFleetCount,
                        hudOpsExpanded = hudOpsExpanded,
                        hudOpsCount = hudOpsCount,
                        empireAlertLevel = empireAlertLevel,
                        modalOpen = modalOpen,
                        overlayOpen = overlayOpen,
                        drawerOpen = drawerOpen,
                        basePanelVisible = basePanelVisible,
                        showPrologue = showPrologue,
                        prologueStatus = prologueStatus,
                    ),
                    callbacks = SystemHudCallbacks(
                        runAction = { sound, block -> run(sound, block) },
                        onShowVisor = { visorVisible = true },
                        onNavigateHud = { nextScale ->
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
                        },
                        onOpenRaidPlanet = { raidPlanet ->
                            clearSelection()
                            selectedPlanetId = raidPlanet.id
                            selectedSystemId = raidPlanet.systemId
                            scale = MapScale.SYSTEM
                            planetPanelOpen = true
                        },
                        onOpenPrologue = { showPrologue = true },
                        onOpenContracts = { showContracts = true },
                        onOpenTech = { showTech = true },
                        onOpenEmpireLog = {
                            showEmpireLog = true
                            seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                        },
                        onOpenSettings = { showSettings = true },
                        onOpenProfile = { showProfile = true },
                        onOpenAlliance = { showAlliance = true },
                        onOpenCosmetics = { showCosmetics = true },
                        onCycleSpeed = cycleSimulationSpeed,
                        onToggleAdminPanel = { showAdminPanel = !showAdminPanel },
                        onSelectOwnedSystem = { sys ->
                            selectedSystemId = sys.id
                            ownedPlanets.firstOrNull { it.systemId == sys.id }?.let { selectedPlanetId = it.id }
                            clearSelection()
                            systemResetToken++
                        },
                        onOpenBeaconPlanet = { planet ->
                            clearSelection()
                            selectedPlanetId = planet.id
                            selectedSystemId = planet.systemId
                            planetPanelOpen = true
                        },
                        onCollectMission = { mid -> collectMissionSafely(mid) },
                        onFocusMission = { mid -> focusMissionFromOps(mid) },
                        onOpsExpandedChange = { hudOpsExpanded = it },
                        onOpsCountChange = { hudOpsCount = it },
                        onOpenFleetTroops = { showFleetTroops = true },
                        onOpenEmpireOverview = { showEmpireOverview = true },
                        onClosePlanetFocus = { closePlanetFocus() },
                    ),
                )
            } else if (scale == MapScale.BASE && ownPlanet != null) {
                val basePlanet = ownPlanet
                BaseHudSection(
                    hudState = BaseHudState(
                        game = game,
                        state = state,
                        basePlanet = basePlanet,
                        accent = accent,
                        now = now,
                        visorVisible = visorVisible,
                        hudChromeV41 = hudChromeV41,
                        hudScalePercent = hudScalePercent,
                        hudBottomInsetAboveOps = hudBottomInsetAboveOps,
                        scaleHeaderLabel = scaleHeaderLabel,
                        productionTooltipText = productionTooltipText,
                        availableContracts = availableContracts,
                        availableTech = availableTech,
                        unreadEmpireEvents = unreadEmpireEvents,
                        hasRaidUnread = hasRaidUnread,
                        pendingAllianceApps = pendingAllianceApps,
                        hudOpsExpanded = hudOpsExpanded,
                        hudOpsCount = hudOpsCount,
                        empireAlertLevel = empireAlertLevel,
                        modalOpen = modalOpen,
                        overlayOpen = overlayOpen,
                        drawerOpen = drawerOpen,
                        basePanelVisible = basePanelVisible,
                    ),
                    callbacks = BaseHudCallbacks(
                        runAction = { sound, block -> run(sound, block) },
                        onShowVisor = { visorVisible = true },
                        onNavigateHud = { nextScale ->
                            if (nextScale == MapScale.SYSTEM) {
                                selectedSystemId = basePlanet.systemId
                                clearSelection()
                                leaveBaseForSystem()
                            } else {
                                approachPlanetId = null
                                scale = nextScale
                                clearSelection()
                            }
                        },
                        onOpenContracts = { showContracts = true },
                        onOpenTech = { showTech = true },
                        onOpenEmpireLog = {
                            showEmpireLog = true
                            seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                        },
                        onOpenSettings = { showSettings = true },
                        onOpenProfile = { showProfile = true },
                        onCollectMission = { mid -> collectMissionSafely(mid) },
                        onFocusMission = { mid -> focusMissionFromOps(mid) },
                        onOpsExpandedChange = { hudOpsExpanded = it },
                        onOpsCountChange = { hudOpsCount = it },
                        onOpenEmpireOverview = { showEmpireOverview = true },
                        onOpenBaseSlots = { showBaseSlots = true },
                    ),
                )
            } else if (scale == MapScale.GALAXY) {
                GalaxyHudSection(
                    hudState = GalaxyHudState(
                        game = game,
                        state = state,
                        accent = accent,
                        now = now,
                        scale = scale,
                        visorVisible = visorVisible,
                        hudChromeV41 = hudChromeV41,
                        hudScalePercent = hudScalePercent,
                        hudTunerConfig = hudTunerConfig,
                        hudTopInsetBelowBar = hudTopInsetBelowBar,
                        hudBottomInsetAboveOps = hudBottomInsetAboveOps,
                        galaxyMapActions = galaxyMapActions,
                        galaxyShowCosmos = galaxyShowCosmos,
                        galaxyShowAlliances = galaxyShowAlliances,
                        galaxyShowActivity = galaxyShowActivity,
                        focusedPlanetId = focusedPlanetId,
                        pendingRemoteExitId = pendingRemoteExitId,
                        planetDepartureActive = planetDepartureActive,
                        highestHq = highestHq,
                        balanceConfig = balanceConfig,
                        scaleHeaderLabel = scaleHeaderLabel,
                        productionTooltipText = productionTooltipText,
                        availableContracts = availableContracts,
                        availableTech = availableTech,
                        unreadEmpireEvents = unreadEmpireEvents,
                        hasRaidUnread = hasRaidUnread,
                        pendingAllianceApps = pendingAllianceApps,
                        hudFleetCount = hudFleetCount,
                        hudOpsExpanded = hudOpsExpanded,
                        hudOpsCount = hudOpsCount,
                        empireAlertLevel = empireAlertLevel,
                        modalOpen = modalOpen,
                        overlayOpen = overlayOpen,
                        drawerOpen = drawerOpen,
                        basePanelVisible = basePanelVisible,
                        prologueStatus = prologueStatus,
                    ),
                    callbacks = GalaxyHudCallbacks(
                        runAction = { sound, block -> run(sound, block) },
                        onShowVisor = { visorVisible = true },
                        onNavigateHud = { nextScale ->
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
                        },
                        onSelectGalaxyLayer = { cosmos, alliances, activity ->
                            galaxyShowCosmos = cosmos
                            galaxyShowAlliances = alliances
                            galaxyShowActivity = activity
                        },
                        onOpenRaidPlanet = { raidPlanet ->
                            clearSelection()
                            selectedPlanetId = raidPlanet.id
                            selectedSystemId = raidPlanet.systemId
                            scale = MapScale.SYSTEM
                            planetPanelOpen = true
                        },
                        onOpenPrologue = { showPrologue = true },
                        onOpenContracts = { showContracts = true },
                        onOpenTech = { showTech = true },
                        onOpenEmpireLog = {
                            showEmpireLog = true
                            seenEmpireEventIds = state.empireEvents.map { it.id }.toSet()
                        },
                        onOpenSettings = { showSettings = true },
                        onOpenProfile = { showProfile = true },
                        onCollectMission = { mid -> collectMissionSafely(mid) },
                        onFocusMission = { mid -> focusMissionFromOps(mid) },
                        onOpsExpandedChange = { hudOpsExpanded = it },
                        onOpsCountChange = { hudOpsCount = it },
                        onOpenFleetTroops = { showFleetTroops = true },
                        onOpenSupplyRoutes = {
                            fleetTabRequest = 1
                            showFleetTroops = true
                        },
                        onOpenEmpireOverview = { showEmpireOverview = true },
                        onOpenCitadel = { citadel ->
                            clearSelection()
                            selectedCitadelId = citadel.id
                        },
                    ),
                )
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
            val activeError = error?.takeUnless { hideBaseResourceToast }
            val activeNotice = notice
            AnimatedVisibility(
                visible = activeError != null || activeNotice != null,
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
                if (activeError != null) {
                    VisorToast(
                        message = activeError,
                        tone = VisorColors.Danger,
                        prefix = "ОШИБКА",
                    )
                } else if (activeNotice != null) {
                    // [V70b] Информационные уведомления (включая награды мирной разведки)
                    // идут спокойным акцентом без красного префикса «ОШИБКА · ».
                    val noticeTone = if (activeNotice.contains("+")) {
                        VisorColors.Gas
                    } else {
                        VisorColors.AccentPrimary
                    }
                    VisorToast(
                        message = activeNotice,
                        tone = noticeTone,
                        prefix = "",
                    )
                }
            }

            // --- 3. Выдвижная шторка действий (zIndex 14f..15f) ---
            // [V9-06] Когда правый ActionDrawer закрыт, контейнер полностью исключается
            // из композиции и hit-test, чтобы правая часть экрана скроллила 3D-сцену.
            if (drawerOpen && ownPlanet != null) {
                AppActionDrawerHost(
                    drawerState = AppActionDrawerState(
                        game = game,
                        state = state,
                        uiState = uiState,
                        ownPlanet = ownPlanet,
                        accent = accent,
                        now = now,
                        scale = scale,
                        drawerOpen = drawerOpen,
                        focusedPlanetId = focusedPlanetId,
                        pendingRemoteExitId = pendingRemoteExitId,
                        safeInsets = safeInsets,
                        safeTopBelowBar = safeTopBelowBar,
                        hudTunerConfig = hudTunerConfig,
                        selectedSlotId = selectedSlotId,
                        selectedRemotePlanet = selectedRemotePlanet,
                        selectedRemotePlanetId = selectedRemotePlanetId,
                        approachPlanetId = approachPlanetId,
                        selectedAnomalyId = selectedAnomalyId,
                        selectedCitadelId = selectedCitadelId,
                        selectedMissionId = selectedMissionId,
                        selectedStationedFleetPlanetId = selectedStationedFleetPlanetId,
                        planetPanelOpen = planetPanelOpen,
                        remoteStartTab = remoteStartTab,
                        troopPlans = troopPlans,
                        flagshipPlans = flagshipPlans,
                        empireFlagshipCount = empireFlagshipCount,
                        flagshipLimit = flagshipLimit,
                        balanceConfig = balanceConfig,
                        activeSystemId = activeSystemId,
                    ),
                    callbacks = AppActionDrawerCallbacks(
                        runAction = { sound, block -> run(sound, block) },
                        onClearSelection = { clearSelection() },
                        onClosePlanetFocus = { closePlanetFocus() },
                        onResetSystemCamera = { systemResetToken++ },
                        onClearError = { error = null },
                        onCollectMission = { mid -> collectMissionSafely(mid) },
                        onRequestRenameFlagship = { target -> orbitFlagshipRenameTarget = target },
                        onOpenFleetTroops = {
                            clearSelection()
                            showFleetTroops = true
                        },
                        onRequestTransportFor = { planetId ->
                            clearSelection()
                            cargoRunTargetId = planetId
                            fleetTabRequest = 1
                            showFleetTroops = true
                        },
                        onSwitchPlanet = { planet -> onPlanetFromMap(planet) },
                        onOpenStationedPlanet = { planet ->
                            clearSelection()
                            selectedPlanetId = planet.id
                            selectedSystemId = planet.systemId
                            planetPanelOpen = true
                        },
                        onTroopPlanChange = { planetId, plan ->
                            if (plan.isEmpty()) {
                                troopPlans = troopPlans - planetId
                            } else if (troopPlans[planetId] != plan) {
                                troopPlans = troopPlans + (planetId to plan)
                            }
                        },
                        onFlagshipPlanChange = { planetId, ship ->
                            if (flagshipPlans[planetId] != ship) {
                                flagshipPlans = flagshipPlans + (planetId to ship)
                            }
                        },
                        onClearRemotePlanet = { selectedRemotePlanetId = null },
                        onOpenShipyardFor = { originId ->
                            clearSelection()
                            openBaseFor(originId)
                            baseTab = BasePlanetTab.BUILDINGS
                        },
                        onClearAnomaly = { selectedAnomalyId = null },
                        onClearCitadel = { selectedCitadelId = null },
                        onOpenBattleSummary = { rep -> battleSummaryReport = rep },
                        onOpenBaseFor = { planetId -> openBaseFor(planetId) },
                        // [V65h-2] Вариант B: из карточки вылета открываем ФЛОТ → ФЛАГМАНЫ
                        // на выбранном флагмане; выбор аномалии сохраняется — закрытие вернёт назад.
                        onOpenFleetFlagship = { originId, ship ->
                            fleetFlagshipFocusKey =
                                com.voidalliances.core.model.FlagshipNames.key(originId, ship)
                            fleetTabRequest = 0
                            cargoRunTargetId = null
                            showFleetTroops = true
                        },
                        onFocusAnomaly = { anomalyId ->
                            clearSelection()
                            selectedAnomalyId = anomalyId
                        },
                        onFocusMission = { missionId -> focusMissionFromOps(missionId) },
                    ),
                )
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
                BaseSplitPanelOverlay(
                    panelState = BaseSplitPanelState(
                        game = game,
                        state = state,
                        ownPlanet = ownPlanet,
                        ownedPlanets = ownedPlanets,
                        ownedPlanetIds = ownedPlanetIds,
                        accent = accent,
                        now = now,
                        hudScalePercent = hudScalePercent,
                        hudTunerConfig = hudTunerConfig,
                        safeTopBelowBar = safeTopBelowBar,
                        basePanelVisible = basePanelVisible,
                        baseTab = baseTab,
                        selectedSlotId = selectedSlotId,
                        flagshipPlans = flagshipPlans,
                        empireFlagshipCount = empireFlagshipCount,
                        flagshipLimit = flagshipLimit,
                        balanceConfig = balanceConfig,
                    ),
                    callbacks = BaseSplitPanelCallbacks(
                        runAction = { sound, block -> run(sound, block) },
                        onTabSelect = { baseTab = it },
                        onSlotSelect = { selectedSlotId = it },
                        onOpenBaseFor = { planetId -> openBaseFor(planetId) },
                        onOpenEmpireOverview = { showEmpireOverview = true },
                        onLeaveBaseForSystem = {
                            clearSelection()
                            leaveBaseForSystem()
                        },
                        onOpenFleetTroops = {
                            clearSelection()
                            showFleetTroops = true
                        },
                        onOpenFleetRelocate = {
                            clearSelection()
                            fleetTabRequest = 0
                            cargoRunTargetId = null
                            showFleetTroops = true
                        },
                        onOpenFleetTransport = {
                            clearSelection()
                            fleetTabRequest = 1
                            cargoRunTargetId = null
                            showFleetTroops = true
                        },
                        onRequestRenameFlagship = { target -> orbitFlagshipRenameTarget = target },
                        onOpenBattleSummary = { rep -> battleSummaryReport = rep },
                        onClearError = { error = null },
                    ),
                )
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
                            prologueStatus = prologueStatus,
                            showTech = showTech,
                            showFleetTroops = showFleetTroops,
                            troopPlans = troopPlans,
                            flagshipLimit = flagshipLimit,
                            cargoRunTargetId = cargoRunTargetId,
                            fleetTabRequest = fleetTabRequest,
                            fleetFlagshipFocusKey = fleetFlagshipFocusKey,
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
                                fleetFlagshipFocusKey = null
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
                            // [V65h-2] Из `ФЛОТ → ТРАНСПОРТ` открываем Верфь для заказа транспорта.
                            onOpenShipyardFor = { planetId ->
                                showFleetTroops = false
                                cargoRunTargetId = null
                                fleetTabRequest = null
                                fleetFlagshipFocusKey = null
                                openBaseFor(planetId)
                                baseTab = BasePlanetTab.BUILDINGS
                            },
                        ),
                    )
                }
            }
        // [V67c] Встроенный `Термо / FPS монитор` из DEV MENU (0 нагрузки при выключенном тумблере).
        ThermalMonitorHost(
            suppressed = splashVisible,
            modifier = Modifier.zIndex(95f),
        )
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
