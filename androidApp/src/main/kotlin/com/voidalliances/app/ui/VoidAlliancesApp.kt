package com.voidalliances.app.ui

import android.app.Activity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.R
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.SystemCameraFocus
import com.voidalliances.app.render.rememberProjectionFrame
import com.voidalliances.app.ui.hud.EmpireAlertLevel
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
import com.voidalliances.app.ui.hud.HudText
import com.voidalliances.app.ui.hud.NavDock
import com.voidalliances.app.ui.hud.PlayerCard
import com.voidalliances.app.ui.hud.ResourceBar
import com.voidalliances.app.ui.hud.ResourceUi
import com.voidalliances.app.ui.hud.SciFiBottomDock
import com.voidalliances.app.ui.hud.SciFiTopBar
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
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SimulationSpeed
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.commanderProfile
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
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
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.voidalliances.app.ota.ApkOtaPhase
import com.voidalliances.app.ota.ApkOtaState
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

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

/** [V20-07] Подлёт камеры системы к планете перед открытием Split-экрана, мс. */
private const val BASE_FLY_IN_MS = 620L

/** [V25-01] Единый 3D-зум к своей колонии: длительность подлёта, мс. */
private const val BASE_APPROACH_MS = 500L

/** [V20-07] Задержка выезда правой панели — хвост подлёта камеры, мс. */
private const val BASE_PANEL_DELAY_MS = 300L

/** [V20-07] Уезд панели и гашение маркеров при возврате в систему, мс. */
private const val BASE_EXIT_MS = 240L

/** [V50] Выезд шторки чужой планеты до старта отлёта камеры, мс. */
private const val REMOTE_DRAWER_EXIT_MS = 200L

/** [V55] Хвост отлёта камеры с планеты (совпадает с `BASE_EXIT_MS`): скрывает ПРОЛОГ/ромбы на время отлёта. */
private const val PLANET_DEPARTURE_MS = 420L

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
    LaunchedEffect(state.battleReports) {
        val newest = state.battleReports.lastOrNull {
            it.battleId !in seenReportIds && it.battleId !in dismissedReportIds
        }
        state.battleReports.forEach { seenReportIds += it.battleId }
        if (newest != null) {
            DevLog.info("Battle", "Report ${newest.battleId}: winner=${newest.winnerId ?: "none"}, captured=${newest.isPlanetCaptured}")
            TacticalAudioEngine.play(TacticalSound.ALERT_PING)
            battleBannerReport = newest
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
    fun openBaseFor(planetId: String) {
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
        baseLeaving = false
        // [V50] Новый вход отменяет хвост прошлого отлёта и любые токены сброса системы.
        pendingRemoteExitId = null
        remoteExitToken++
        planetDepartureActive = false
        planetDepartureToken++
        systemPullBackToken = 0
        systemResetToken = 0
        // [V26-03] Целевая колония и её система фиксируются до смены режима:
        // вход из ИМПЕРИИ/ГАЛАКТИКИ всегда открывает систему этой колонии.
        selectedPlanetId = target.id
        selectedSystemId = target.systemId
        clearSelection()
        if (scale == MapScale.BASE) {
            // [V63c] Смена колонии на уже открытой БАЗЕ: панель не прячем и
            // токен подлёта не крутим, чтобы не было мигания панели/кадра.
            // В одной системе камера плавно летит baseA -> baseB, в другой —
            // StarSystem3DView мгновенно ставит снап новой планеты.
            baseEntrySnap = false
        } else if (scale == MapScale.SYSTEM) {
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
            // [V63c] Вход из ГАЛАКТИКИ / ИМПЕРИИ: плавный подлёт и приближение к планете.
            baseEntrySnap = false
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
                if (battleBannerReport?.battleId == replay.report.battleId) battleBannerReport = null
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
                if (battleBannerReport?.battleId == report.battleId) battleBannerReport = null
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
        basePanelVisible = false
        // [V27-01] При мгновенной посадке кадра панель выезжает сразу, иначе
        // планета уже сдвинута под панель, а самой панели ещё нет.
        delay(if (baseEntrySnap) 60L else BASE_PANEL_DELAY_MS)
        // [V23-01] Игрок мог вернуться в систему раньше: панель не должна
        // выехать на кадр при уже начавшемся отлёте.
        if (scale == MapScale.BASE) basePanelVisible = true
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
            when (scale) {
                MapScale.GALAXY -> {
                    // [QA-07] Непрозрачная подложка кадра: 3D-сфера системы не
                    // успевает исчезнуть и на кадр просвечивала серым при
                    // переходе СИСТЕМА → ГАЛАКТИКА.
                    Box(Modifier.fillMaxSize().background(VisorColors.Void).zIndex(1.5f))
                    // [V27-01] Пока карта галактики готовит первый кадр, вместо
                    // пустого цвета показываем звёздное поле: без «провала».
                    StarfieldBackdrop(Modifier.fillMaxSize().zIndex(1.6f))
                    // [V24-20] Демо-галактика на 300 систем собирается в
                    // памяти и не перезаписывает сейв игрока.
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
                        // [HUD v2.1] Чипы слоёв и кнопки карты теперь в `HudOverlay`.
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
                            // Тап по маркеру открывает карточку цитадели
                            // с кнопкой отправки флота на штурм.
                            clearSelection()
                            selectedCitadelId = citadel.id
                        },
                        // [V41-04] При открытом окне аномалии 2D-рамки событий
                        // остаются на карте: иначе от события оставался голый
                        // жёлтый ромб без рамки и подписи.
                        showLabels = visorVisible && (!overlayOpen || selectedAnomalyId != null),
                        now = now,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(2f),
                    )
                }
                MapScale.SYSTEM, MapScale.BASE -> {
                    // Fixed capacity prevents recreating ScreenProjection mid-flight when fleets launch/arrive.
                    val projection = remember(activeSystemId) {
                        ScreenProjection(96)
                    }
                    // [V48] Отдельный буфер подписей: сдвиг подписи от диска
                    // Солнца не двигает 3D-сферу и её боевые маркеры.
                    val labelProjection = remember(activeSystemId) {
                        ScreenProjection(96)
                    }
                    // [V25-01] Один буфер выносок слотов на оба режима экрана.
                    val baseProjection = remember { ScreenProjection(32) }
                    val density = LocalDensity.current.density
                    Box(Modifier.fillMaxSize()) {
                        // [V20-11] Звёздная подложка под GL-поверхностью: первый
                        // кадр после смены панели не даёт пустого фона.
                        StarfieldBackdrop(Modifier.fillMaxSize().zIndex(-1f))
                        // [V24-01] Одна живая 3D-сцена системы на оба экрана: на
                        // БАЗЕ она остаётся под сферой планеты, поэтому переход
                        // СИСТЕМА ↔ БАЗА не даёт пустого кадра, а возврат в
                        // систему не пересоздаёт GL-контекст и текстуры.
                        StarSystem3DView(
                            state = uiState,
                            accent = accent,
                            projection = projection,
                            systemId = activeSystemId,
                            // [V48] Любая выбранная планета (своя/чужая/нейтральная)
                            // идёт через единый режим планетарного кадра.
                            cameraFocus = if (focusedPlanetId != null) null else systemCameraFocus,
                            now = now,
                            onBackgroundTap = {
                                // [V50] В планетарном зуме тап по космосу не
                                // закрывает шторку и не сбрасывает фокус.
                                if (focusedPlanetId == null && pendingRemoteExitId == null) {
                                    approachPlanetId = null
                                    clearSelection()
                                }
                            },
                            // [V24-07] Тап по диску планеты (с запасом) выбирает её.
                            // [V50] Тап по той же открытой планете — не сброс фокуса.
                            onPlanetTap = { planet ->
                                if (focusedPlanetId == null || planet.id != focusedPlanetId) {
                                    onPlanetFromMap(planet)
                                }
                            },
                            // [V50] В планетарном зуме одиночный тап/свайп не
                            // закрывает шторку: выход только кнопкой/Back/доком.
                            suppressBackgroundTap = focusedPlanetId != null || pendingRemoteExitId != null,
                            // [T1] Модалка поверх сцены — полная пауза 3D-отрисовки.
                            renderPaused = modalOpen,
                            // [V20-07] Возврат с планеты в обзор системы.
                            pullBackToken = if (scale == MapScale.BASE || focusedPlanetId != null) 0 else systemPullBackToken,
                            systemResetToken = if (scale == MapScale.BASE || focusedPlanetId != null) 0 else systemResetToken,
                            pullBackPlanetId = focusedPlanetId ?: ownPlanet?.id,
                            // [V48] Единый режим планетарного зума: и своя колония,
                            // и чужая/нейтральная планета получают тот же кадр.
                            basePlanetId = focusedPlanetId,
                            basePlanetOverride = if (scale == MapScale.BASE && focusedPlanetOwned &&
                                debugViewPlanet != null && debugViewPlanet.id == ownPlanet?.id) debugViewPlanet else null,
                            baseProjection = baseProjection,
                            // [V48] Пины построек: только своя планета на БАЗЕ и
                            // без мгновенного ухода в СИСТЕМУ.
                            basePinsVisible = basePinsVisible,
                            labelProjection = labelProjection,
                            labelDensity = density,
                            // [V26-03] Вход на БАЗУ из ИМПЕРИИ/ГАЛАКТИКИ подтверждает зум.
                            baseApproachToken = baseApproachToken,
                            baseSnap = baseEntrySnap,
                            // [V39-04] Сдвиг под панель считается из её ширины.
                            baseScreenShiftNdc = BASE_SCREEN_SHIFT_NDC,
                            // [V40-01] На БАЗЕ автоповорот стоит, пока выбран
                            // слот/здание: пины построек не уходят за горизонт.
                            // [V41a] На БАЗЕ автоповорот выключен сразу при
                            // открытии экрана, а не только после выбора слота.
                            autoRotate = scale != MapScale.BASE,
                            // [V44] Живые параметры 3D из `HUD & 3D TUNER`.
                            tuner = hudTunerConfig,
                            modifier = Modifier.fillMaxSize().zIndex(0f),
                        )
                        if (scale == MapScale.SYSTEM) {
                            // [V36-02] Подписи планет и метки объектов больше не
                            // исчезают одним кадром при выборе: слой остаётся в
                            // композиции, пока альфа плавно уходит (180 мс), и так же
                            // проявляется, когда карточка/дровер закрыты.
                            // Альфа рисуется в `graphicsLayer` поверх готовой
                            // геометрии подписей, поэтому вёрстка при `800x360` и
                            // `fontScale = 1.0f / 1.3f` не пересчитывается.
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
                                        // [V62e-7a] Подписи/бейджи карты выше голо-маркеров
                                        // аномалий: они не перехватывают тапы по флоту.
                                        .zIndex(2.1f),
                                )
                            }
                            // [V41-04] Рамки событий живут в отдельном слое и не
                            // гаснут вместе с подписями: при движении камеры,
                            // выбранном слоте и открытой карточке события рамка
                            // остаётся на карте и не оставляет голый 3D-ромб.
                            // [V50] При старте входа на БАЗУ и отлёте ромбы гаснут сразу.
                            if (visorVisible && approachPlanetId == null && !planetDepartureActive &&
                                pendingRemoteExitId == null && (!overlayOpen || selectedAnomalyId != null)
                            ) {
                                // [V48] Тактические голографические маркеры и широкая
                                // пилюля подписи (без обрезки длинных названий).
                                SystemAnomalyHoloLayer(
                                    state = uiState,
                                    systemId = activeSystemId,
                                    projection = projection,
                                    selectedAnomalyId = selectedAnomalyId,
                                    onAnomaly = { anomaly ->
                                        clearSelection()
                                        selectedAnomalyId = anomaly.id
                                    },
                                    now = now,
                                    modifier = Modifier.fillMaxSize().zIndex(2f),
                                )
                            }
                        } else {
                            val planet = ownPlanet
                            if (planet != null && !baseLeaving) {
                                // [V25-01] Второй GLSurfaceView больше не кладётся сверху:
                                // ту же сферу рисует StarSystem3DView в режиме PLANET_BASE.
                                // Здесь остаётся только 2D-слой выносок слотов.
                                // [V48] При уходе в СИСТЕМУ слой снимается сразу, без
                                // анимации-призрака над уезжающей планетой.
                                PlanetBaseMedallionOverlay(
                                    planet = planet,
                                    selectedSlotId = selectedSlotId,
                                    onSlotSelected = { slotId ->
                                        // Выноска на сфере открывает слот в правой панели.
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
                                        // Тап по самой сфере — экономика колонии.
                                        baseTab = BasePlanetTab.INFO
                                    },
                                    now = now,
                                    accent = accent,
                                    projection = baseProjection,
                                    techTree = state.techTree,
                                    backdrop = false,
                                    // Панель справа не перекрывает сферу: выноски остаются.
                                    // [V25-01] Маркеры проявляются на хвосте baseBlend (0.35 -> 1).
                                    showCallouts = visorVisible && !modalOpen && basePanelVisible,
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
                val hasDamage = ownedPlanets.any { p ->
                    p.slots.any { it.type != null && it.integrity < 100 }
                }
                val hasRaid = state.activeRaids.any {
                    it.arrivesAt > now && it.targetPlanetId in ownedPlanetIds
                }
                when {
                    hasDamage || hasRaid -> EmpireAlertLevel.RED
                    ownedPlanets.any { p ->
                        val cap = Economy.storageCapacity(p).coerceAtLeast(1.0)
                        maxOf(p.resources.metal, p.resources.gas, p.resources.crystals) >= cap * 0.95
                    } -> EmpireAlertLevel.AMBER
                    else -> EmpireAlertLevel.NONE
                }
            }
            val productionTooltipText = remember(scale, ownPlanet, ownedPlanets, state.player.faction, balanceConfig, state.techTree) {
                fun rateStr(perHour: Double): String = when {
                    perHour >= 1000.0 -> formatAmount(perHour)
                    perHour >= 10.0 -> String.format(Locale.US, "%.0f", perHour)
                    perHour > 0.0 -> String.format(Locale.US, "%.1f", perHour)
                    else -> "0"
                }
                fun fillPct(p: Planet): Int {
                    val cap = Economy.storageCapacity(p).coerceAtLeast(1.0)
                    return ((maxOf(p.resources.metal, p.resources.gas, p.resources.crystals) / cap) * 100.0)
                        .roundToInt()
                        .coerceIn(0, 100)
                }
                if (scale == MapScale.BASE && ownPlanet != null) {
                    val prod = Economy.productionPerSecond(ownPlanet, state.player.faction, balanceConfig, state.techTree)
                    val pct = fillPct(ownPlanet)
                    "+${rateStr(prod.metal * 3600.0)}/ч MTL · +${rateStr(prod.gas * 3600.0)}/ч GAS · +${rateStr(prod.crystals * 3600.0)}/ч CRY · Склад $pct%"
                } else if (ownedPlanets.isNotEmpty()) {
                    var sumM = 0.0
                    var sumG = 0.0
                    var sumC = 0.0
                    var maxPct = 0
                    ownedPlanets.forEach { p ->
                        val prod = Economy.productionPerSecond(p, state.player.faction, balanceConfig, state.techTree)
                        sumM += prod.metal
                        sumG += prod.gas
                        sumC += prod.crystals
                        val pct = fillPct(p)
                        if (pct > maxPct) maxPct = pct
                    }
                    "+${rateStr(sumM * 3600.0)}/ч MTL · +${rateStr(sumG * 3600.0)}/ч GAS · +${rateStr(sumC * 3600.0)}/ч CRY · Склад $maxPct%"
                } else {
                    null
                }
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
            val scaleHeaderLabel = when (scale) {
                // [V25-04] В демо-режиме в капсуле — реальное число демо-систем,
                // а не размер обычного сейва игрока.
                MapScale.GALAXY -> {
                    val sysCount = if (galaxyDemoEnabled) GALAXY_DEMO_SYSTEM_COUNT else state.systems.size
                    "ГАЛАКТИКА · $sysCount ${ruPlural(sysCount, "СИСТЕМА", "СИСТЕМЫ", "СИСТЕМ")}"
                }
                MapScale.SYSTEM -> "СИСТЕМА · ${activeSystemName.uppercase()}"
                MapScale.BASE -> "БАЗА · ${(ownPlanet?.name ?: "—").uppercase()}"
            }

            val pendingAllianceApps = state.playerAlliance()?.pendingApplications?.size ?: 0
            // [QA-08] Бейджи разделов верхнего HUD: сколько контрактов можно взять
            // и сколько технологий доступно к исследованию прямо сейчас.
            val availableContracts = state.contracts.offers.count {
                it.status == com.voidalliances.core.contracts.ContractStatus.OFFERED
            }
            val hudTechLabLevel = com.voidalliances.core.tech.TechTree.empireTechLabLevel(
                state.planets,
                state.player.id,
            )
            val availableTech = com.voidalliances.core.tech.TechTree.technologies.count { tech ->
                com.voidalliances.core.tech.TechTree.canResearch(
                    state.techTree,
                    tech.id,
                    hudTechLabLevel,
                    state.player.faction,
                )
            }
            val speedLabel = SimulationSpeed.labelFor(state.timeScale)
            // [V41] Живой счётчик карточки `ФЛОТ` в нижнем доке.
            val hudFleetCount = remember(state.fleets, ownedPlanets, state.player.id) {
        val activeMissions = state.fleets.count { it.ownerId == state.player.id }
        val readyFlagships = ownedPlanets.sumOf { planet ->
            planet.stationedFleet.entries
                .filter { it.key.hull == ShipClass.CARRIER && it.value > 0 }
                .sumOf { it.value }
        }
        (activeMissions + readyFlagships).takeIf { it > 0 }?.toString()
    }
            // [V46] Единый верхний/нижний запас от верхнего бара и блока `ОПЕРАЦИИ`:
            // HudOverlay уже добавляет `24 dp` по периметру для угловых слотов.
            val safeTopBelowBar = (hudTunerConfig.topMarginDp +
                maxOf(
                    hudTunerConfig.topBarHeightDp,
                    hudTunerConfig.resTrapezoidHeightDp,
                    hudTunerConfig.topButtonsSizeDp,
                ) + 8f).dp
            val hudTopInsetBelowBar = (safeTopBelowBar - 24.dp).coerceAtLeast(0.dp)
            val safeBottomAboveOps = (hudTunerConfig.bottomMarginDp + 4f +
                hudTunerConfig.opsChipHeightDp +
                (-hudTunerConfig.opsOffsetY).coerceAtLeast(0f) + 8f).dp
            val hudBottomInsetAboveOps = (safeBottomAboveOps - 24.dp).coerceAtLeast(0.dp)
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
                                battleBannerReport?.let { latestReport ->
                                    if (battleSummaryReport == null && activeReplay == null) {
                                        HudChip(
                                            text = if (latestReport.winnerId == state.player.id) "Бой завершён · отчёт" else "Бой завершён",
                                            compact = true,
                                            onClick = {
                                                seenReportIds += latestReport.battleId
                                                if (latestReport.battleId !in dismissedReportIds) {
                                                    dismissedReportIds = dismissedReportIds + latestReport.battleId
                                                }
                                                battleBannerReport = null
                                                pendingBattleSummary = null
                                                battleSummaryReport = null
                                                activeReplay = latestReport.toReplay()
                                            },
                                        )
                                    }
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
                                    // [V62a] `ВАРП-МАЯК` всегда на `СИСТЕМЕ`: и когда не
                                    // построен (можно открыть и построить), и когда построен.
                                    if (focusedPlanetId == null &&
                                        pendingRemoteExitId == null && !planetDepartureActive
                                    ) {
                                        val isOp = systemBeacon?.isOperational(
                                            state.balanceConfig.warpBeacons.operationalIntegrityFloor,
                                        ) == true
                                        val beaconPlanet = state.planets.firstOrNull {
                                            it.ownerId == state.player.id && it.systemId == activeSystemId
                                        }
                                        val reqHq = state.balanceConfig.warpBeacons.requiredHqLevel
                                        val maxHqInSystem = state.planets
                                            .filter { it.ownerId == state.player.id && it.systemId == activeSystemId }
                                            .maxOfOrNull { it.hqLevel } ?: 0
                                        val beaconAvailable = beaconPlanet != null && maxHqInSystem >= reqHq
                                        val beaconAccent = when {
                                            systemBeacon == null && !beaconAvailable -> HudTokens.TextMuted
                                            systemBeacon == null -> HudTokens.TextSecondary
                                            isOp -> HudTokens.BorderActive
                                            else -> HudTokens.BadgeAmber
                                        }
                                        val beaconLabel = when {
                                            systemBeacon == null && !beaconAvailable -> "ВАРП-МАЯК · ШТАБ $reqHq"
                                            systemBeacon == null -> "ВАРП-МАЯК · НЕ ПОСТРОЕН"
                                            isOp -> "ВАРП-МАЯК · АКТИВЕН"
                                            else -> "ВАРП-МАЯК · ПОВРЕЖДЁН ${systemBeacon.integrity}%"
                                        }
                                        HudCalmChip(
                                            text = beaconLabel,
                                            tune = hudTunerConfig.warpBeaconChip,
                                            indicatorColor = beaconAccent,
                                            enabled = systemBeacon != null || beaconAvailable,
                                            onClick = beaconPlanet?.takeIf { systemBeacon != null || beaconAvailable }?.let { planet ->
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
                                battleBannerReport?.let { latestReport ->
                                    if (battleSummaryReport == null && activeReplay == null) {
                                        val won = latestReport.winnerId == state.player.id
                                        // [V62e-7b] Заметная плашка: чёткая янтарная/красная рамка
                                        // и нормальный размер вместо мелкой полоски.
                                        val bannerAccent = if (won) VisorColors.AccentHighlight else VisorColors.ProgressAttack
                                        Row(
                                            Modifier
                                                .widthIn(max = 320.dp)
                                                .background(VisorColors.Panel.copy(alpha = 0.97f), RoundedCornerShape(4.dp))
                                                .border(1.6.dp, bannerAccent.copy(alpha = 0.95f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 11.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            VisorText(
                                                when {
                                                    latestReport.isBloodlessCapture() -> "СЕКТОР ЗАНЯТ БЕЗ БОЯ"
                                                    won -> "БОЙ ЗАВЕРШЁН · НАГРАДА НА СЧЕТУ · ОТЧЁТ"
                                                    else -> "БОЙ ЗАВЕРШЁН · ОТЧЁТ"
                                                },
                                                style = VisorType.label.copy(
                                                    fontSize = 11.sp,
                                                    lineHeight = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                color = bannerAccent,
                                                maxLines = 2,
                                                modifier = Modifier.weight(1f),
                                            )
                                            VisorButton(
                                                label = "ОТЧЁТ",
                                                accent = bannerAccent,
                                                onClick = {
                                                    seenReportIds += latestReport.battleId
                                                    if (latestReport.battleId !in dismissedReportIds) {
                                                        dismissedReportIds = dismissedReportIds + latestReport.battleId
                                                    }
                                                    battleBannerReport = null
                                                    pendingBattleSummary = null
                                                    battleSummaryReport = null
                                                    activeReplay = latestReport.toReplay()
                                                },
                                                modifier = Modifier.width(76.dp).heightIn(min = 28.dp),
                                            )
                                            VisorButton(
                                                label = "×",
                                                accent = VisorColors.TextDim,
                                                onClick = {
                                                    seenReportIds += latestReport.battleId
                                                    if (latestReport.battleId !in dismissedReportIds) {
                                                        dismissedReportIds = dismissedReportIds + latestReport.battleId
                                                    }
                                                    battleBannerReport = null
                                                    pendingBattleSummary = null
                                                },
                                                modifier = Modifier.width(28.dp).heightIn(min = 28.dp),
                                            )
                                        }
                                    }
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
                                // [V62a] `ВАРП-МАЯК` всегда на `СИСТЕМЕ`: и когда не построен,
                                // и когда построен.
                                if (focusedPlanetId == null &&
                                    pendingRemoteExitId == null && !planetDepartureActive
                                ) {
                                    val isOp = systemBeacon?.isOperational(
                                        state.balanceConfig.warpBeacons.operationalIntegrityFloor,
                                    ) == true
                                    val beaconPlanet = state.planets.firstOrNull {
                                        it.ownerId == state.player.id && it.systemId == activeSystemId
                                    }
                                    val reqHq = state.balanceConfig.warpBeacons.requiredHqLevel
                                    val maxHqInSystem = state.planets
                                        .filter { it.ownerId == state.player.id && it.systemId == activeSystemId }
                                        .maxOfOrNull { it.hqLevel } ?: 0
                                    val beaconAvailable = beaconPlanet != null && maxHqInSystem >= reqHq
                                    val beaconAccent = when {
                                        systemBeacon == null && !beaconAvailable -> HudColors.TextSecondary.copy(alpha = 0.6f)
                                        systemBeacon == null -> HudColors.TextSecondary
                                        isOp -> HudColors.Accent
                                        else -> HudColors.Warning
                                    }
                                    val beaconLabel = when {
                                        systemBeacon == null && !beaconAvailable -> "Варп-маяк · Штаб $reqHq"
                                        systemBeacon == null -> "Варп-маяк · Не построен"
                                        isOp -> "Варп-маяк · Активен"
                                        else -> "Варп-маяк · Повреждён ${systemBeacon.integrity}%"
                                    }
                                    HudStatusStrip(
                                        text = beaconLabel,
                                        color = beaconAccent,
                                        onClick = beaconPlanet?.takeIf { systemBeacon != null || beaconAvailable }?.let { planet ->
                                            {
                                                clearSelection()
                                                selectedPlanetId = planet.id
                                                selectedSystemId = planet.systemId
                                                planetPanelOpen = true
                                            }
                                        },
                                        // [V27-02] Не заезжаем под центр дока на узком экране.
                                        modifier = Modifier.widthIn(max = 236.dp),
                                    )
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
                                battleBannerReport?.let { latestReport ->
                                    if (battleSummaryReport == null && activeReplay == null) {
                                        HudChip(
                                            text = if (latestReport.winnerId == state.player.id) "Бой завершён · отчёт" else "Бой завершён",
                                            compact = true,
                                            onClick = {
                                                seenReportIds += latestReport.battleId
                                                if (latestReport.battleId !in dismissedReportIds) {
                                                    dismissedReportIds = dismissedReportIds + latestReport.battleId
                                                }
                                                battleBannerReport = null
                                                pendingBattleSummary = null
                                                battleSummaryReport = null
                                                activeReplay = latestReport.toReplay()
                                            },
                                        )
                                    }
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
                                battleBannerReport?.let { latestReport ->
                                    if (battleSummaryReport == null && activeReplay == null) {
                                        val won = latestReport.winnerId == state.player.id
                                        HudChip(
                                            text = when {
                                                latestReport.isBloodlessCapture() -> "Сектор занят без боя"
                                                won -> "Бой завершён · награда на счету"
                                                else -> "Бой завершён"
                                            },
                                            accent = "Отчёт",
                                            compact = true,
                                            onClick = {
                                                seenReportIds += latestReport.battleId
                                                if (latestReport.battleId !in dismissedReportIds) {
                                                    dismissedReportIds = dismissedReportIds + latestReport.battleId
                                                }
                                                battleBannerReport = null
                                                pendingBattleSummary = null
                                                battleSummaryReport = null
                                                activeReplay = latestReport.toReplay()
                                            },
                                        )
                                    }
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
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(40f),
                ) {
                    // [V54] Плотная подложка поверх всего `HudOverlay`: визор, боковые
                    // бары и шар дока не просвечивают сквозь текст модалки.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(VisorColors.HudModalScrim),
                    )
                    if (showExitConfirm) {
                        ExitConfirmDialog(
                            accent = accent,
                            onDismiss = { showExitConfirm = false },
                            onExit = {
                                showExitConfirm = false
                                (context as? Activity)?.finish()
                            },
                        )
                    }
                    if (showAdminPanel && BuildConfig.ENABLE_DEV_MENU) {
                        DevMenuDialog(
                            game = game,
                            state = state,
                            selectedPlanetId = selectedPlanetId,
                            onDismiss = { showAdminPanel = false },
                            scope = scope,
                            accent = accent,
                            galaxyDemoEnabled = galaxyDemoEnabled,
                            // [V43] Технический `DEBUG LOG` живёт только в `DEV MENU`.
                            onOpenDebugLog = {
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
                            hudChromeV41 = hudChromeV41,
                            onToggleHudChrome = toggleHudChrome,
                            hudTunerEnabled = hudTunerEnabled,
                            // [V44b] Включение сразу закрывает `DEV MENU`: чип и
                            // панель тюнера живут в корневом слое, а не в модалке.
                            onToggleHudTuner = { enabled ->
                                toggleHudTuner(enabled)
                                if (enabled) {
                                    hudTunerExpandSignal++
                                    showAdminPanel = false
                                }
                            },
                        )
                    }

                    // Новый мир: пока профиль не инициализирован, показываем стартовый экран
                    // с вводом имени и выбором расы. Без него игра не начинается.
                    if (!state.profileInitialized) {
                        StartProfileDialog(
                            initialFaction = state.player.faction,
                            onConfirm = { nickname, faction ->
                                run { game.initializeProfile(nickname, faction) }
                            },
                        )
                    }
                    if (showProfile) {
                        ProfileDialog(
                            player = state.player,
                            profile = commander,
                            rookieShieldAvailable = rookieShield.available,
                            rookieShieldEnabled = rookieShield.active,
                            onToggleRookieShield = { enabled -> run { game.setRookieShieldEnabled(enabled) } },
                            themeAccent = accent,
                            activeRaids = state.activeRaids,
                            now = now,
                            onSelectPlanet = { planetId ->
                                val target = state.planet(planetId)
                                if (target != null && target.ownerId == state.player.id) {
                                    openBaseFor(target.id)
                                }
                                showProfile = false
                            },
                            onDismiss = { showProfile = false },
                        )
                    }
                    if (showCosmetics) {
                        CosmeticsDialog(
                            player = state.player,
                            ownedCosmetics = state.ownedCosmetics,
                            onEquip = { itemId -> run { game.equipCosmetic(itemId) } },
                            themeAccent = accent,
                            onDismiss = { showCosmetics = false },
                        )
                    }
                    if (showSettings) {
                        SettingsDialog(
                            visorVisible = visorVisible,
                            onToggleVisor = { visorVisible = !visorVisible },
                            accent = accent,
                            playerFaction = state.player.faction,
                            hudScale = hudScalePercent,
                            onSelectHudScale = { percent ->
                                hudScalePercent = HudScalePrefs.normalize(percent)
                                HudScalePrefs.save(context, hudScalePercent)
                            },
                            debugPlanetName = debugBasePlanet?.name ?: "-",
                            debugBiomeName = (debugBiomeOverride ?: debugBasePlanet?.biome)?.name ?: "-",
                            onCyclePlanet = {
                                val planets = state.planets
                                if (planets.isNotEmpty()) {
                                    val currentId = debugPlanetId ?: ownPlanet?.id
                                    val idx = planets.indexOfFirst { it.id == currentId }
                                    val next = planets.getOrNull(if (idx < 0) 0 else (idx + 1) % planets.size)
                                    debugPlanetId = next?.id
                                    debugBiomeOverride = null
                                }
                            },
                            onCycleBiome = {
                                val biomes = Biome.entries
                                val current = debugBiomeOverride ?: debugBasePlanet?.biome ?: Biome.TERRAN
                                val idx = biomes.indexOf(current).coerceAtLeast(0)
                                debugBiomeOverride = biomes[(idx + 1) % biomes.size]
                            },
                            onResetDebug = {
                                debugPlanetId = null
                                debugBiomeOverride = null
                            },
                            onResetSession = { run { game.resetSession() } },
                            // [V41-polish2] Экраны, чьих кнопок больше нет в верхнем баре,
                            // остаются доступны из `НАСТРОЕК`.
                            onOpenCosmetics = {
                                showSettings = false
                                showCosmetics = true
                            },
                            onOpenAlliance = {
                                showSettings = false
                                showAlliance = true
                            },
                            // [V43] Быстрый доступ к `DEV MENU` и скорости
                            // времени без кнопки `1x` в верхнем баре.
                            onOpenDevMenu = if (BuildConfig.ENABLE_DEV_MENU) {
                                {
                                    showSettings = false
                                    showAdminPanel = true
                                }
                            } else {
                                null
                            },
                            speedLabel = speedLabel,
                            onCycleSpeed = cycleSimulationSpeed,
                            onRequestExit = {
                                showSettings = false
                                showExitConfirm = true
                            },
                            onDismiss = { showSettings = false },
                        )
                    }
                    battleSummaryReport?.let { report ->
                        BattleSummaryDialog(
                            report = report,
                            localPlayerId = state.player.id,
                            accent = accent,
                            onDismiss = {
                                seenReportIds += report.battleId
                                if (report.battleId !in dismissedReportIds) {
                                    dismissedReportIds = dismissedReportIds + report.battleId
                                }
                                if (battleBannerReport?.battleId == report.battleId) {
                                    battleBannerReport = null
                                }
                                battleSummaryReport = null
                            },
                            onWatchReplay = {
                                seenReportIds += report.battleId
                                if (report.battleId !in dismissedReportIds) {
                                    dismissedReportIds = dismissedReportIds + report.battleId
                                }
                                battleSummaryReport = null
                                activeReplay = report.toReplay()
                            },
                        )
                    }
                    activeReplay?.let { replay ->
                        BattleReplayScreen(
                            replay = replay,
                            accent = accent,
                            attackerFaction = state.player.faction,
                            localPlayerId = state.player.id,
                            onExit = {
                                seenReportIds += replay.report.battleId
                                if (replay.report.battleId !in dismissedReportIds) {
                                    dismissedReportIds = dismissedReportIds + replay.report.battleId
                                }
                                if (battleBannerReport?.battleId == replay.report.battleId) {
                                    battleBannerReport = null
                                }
                                activeReplay = null
                                battleSummaryReport = null
                                pendingBattleSummary = null
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(safeInsets),
                        )
                    }
                    if (showAlliance) {
                        AllianceCompactModal(
                            state = state,
                            accent = accent,
                            allianceNameInput = allianceNameInput,
                            onAllianceNameChange = { allianceNameInput = it },
                            allianceTagInput = allianceTagInput,
                            onAllianceTagChange = { allianceTagInput = it },
                            messageInput = allianceMessageInput,
                            onMessageInputChange = { allianceMessageInput = it },
                            onJoinAlliance = { id -> run { game.joinAlliance(id) } },
                            onCreateAlliance = { name, tag -> run { game.createAlliance(name, tag) } },
                            onSendMessage = { text ->
                                scope.launch {
                                    runCatching { game.sendAllianceMessage(text) }
                                }
                            },
                            onSetDiplomacy = { playerId, status ->
                                run { game.setAllianceDiplomacy(playerId, status) }
                            },
                            onLeaveAlliance = { run { game.leaveAlliance() } },
                            onClose = { showAlliance = false },
                            onAcceptApplication = { applicationId ->
                                run { game.acceptAllianceApplication(applicationId) }
                            },
                            onRejectApplication = { applicationId ->
                                run { game.rejectAllianceApplication(applicationId) }
                            },
                        )
                    }
                    if (showContracts) {
                        ContractsScreen(
                            state = state,
                            accent = accent,
                            now = now,
                            onAccept = { contractId, planetId ->
                                run { game.acceptContract(contractId, planetId) }
                            },
                            onDeliver = { contractId, planetId ->
                                run { game.deliverContract(contractId, planetId) }
                            },
                            onDecline = { contractId -> run { game.declineContract(contractId) } },
                            onReplace = { contractId -> run { game.replaceContract(contractId) } },
                            onSpeedUpRefresh = { run { game.speedUpContractRefresh() } },
                            onClose = { showContracts = false },
                        )
                    }

                    // [UX-01] Реестр слотов: тап по строке закрывает его и
                    // сразу открывает выбранный слот в `ActionDrawer`.
                    if (showBaseSlots && ownPlanet != null) {
                        ColonySlotsRegistryModal(
                            planet = ownPlanet,
                            accent = accent,
                            now = now,
                            onClose = { showBaseSlots = false },
                            onPickSlot = { slotId ->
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
                        )
                    }
                    orbitFlagshipRenameTarget?.let { (flagshipKey, initialName) ->
                        FlagshipRenameDialog(
                            title = "ПЕРЕИМЕНОВАТЬ ФЛАГМАН",
                            initialName = initialName,
                            accent = accent,
                            onSave = { newName ->
                                run { game.renameFlagship(flagshipKey, newName) }
                                orbitFlagshipRenameTarget = null
                            },
                            onDismiss = { orbitFlagshipRenameTarget = null },
                        )
                    }
                    // [UX-02] Сводка колоний «Империя»: тап по колонии закрывает окно и
                    // переводит камеру/контекст в режим БАЗА.
                    if (showEmpireOverview) {
                        EmpireOverviewDialog(
                            state = state,
                            selectedPlanetId = selectedPlanetId ?: ownPlanet?.id,
                            accent = accent,
                            now = now,
                            onSelectColony = { colony ->
                                showEmpireOverview = false
                                selectedSystemId = colony.systemId
                                openBaseFor(colony.id)
                            },
                            onSelectSystem = { sys ->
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
                            onClose = { showEmpireOverview = false },
                        )
                    }
                    if (showPrologue) {
                        PrologueDialog(
                            state = state,
                            accent = accent,
                            onClaim = { stepId -> run { game.claimPrologueReward(stepId) } },
                            onDismiss = {
                                showPrologue = false
                                run { game.dismissPrologue() }
                            },
                            onClose = { showPrologue = false },
                        )
                    }
                    if (showTech) {
                        TechScreen(
                            state = state,
                            accent = accent,
                            now = now,
                            initialPlanetId = ownPlanet?.id,
                            onStartResearch = { techId, planetId ->
                                run(TacticalSound.BUILD_START) { game.startResearch(techId, planetId) }
                            },
                            onCancelResearch = { run { game.cancelResearch() } },
                            onSpeedUpResearch = { run { game.speedUpResearch() } },
                            onOpenBaseForLab = { targetPlanetId ->
                                showTech = false
                                openBaseFor(targetPlanetId)
                                baseTab = BasePlanetTab.BUILDINGS
                            },
                            onClose = { showTech = false },
                        )
                    }
                    if (showFleetTroops) {
                        FleetTroopScreen(
                            state = state,
                            accent = accent,
                            plans = troopPlans,
                            onPlansChange = { troopPlans = it },
                            flagshipLimit = flagshipLimit,
                            now = now,
                            initialTransportTargetId = cargoRunTargetId,
                            initialFleetTab = fleetTabRequest,
                            onRenameFlagship = { flagshipId, name ->
                                run { game.renameFlagship(flagshipId, name) }
                            },
                            onUpgradeFlagship = { planetId, flagship ->
                                run { game.upgradeFlagship(planetId, flagship) }
                            },
                            onRepairFlagship = { planetId, flagship ->
                                run { game.repairFlagship(planetId, flagship) }
                            },
                            templates = state.player.flagshipTemplates,
                            onApplyTemplate = { planetId, flagship, template ->
                                run { game.applyFlagshipTemplate(template.id, planetId, flagship) }
                            },
                            onSaveTemplate = { name, troops, escorts ->
                                run { game.saveFlagshipTemplate(name, troops, escorts) }
                            },
                            onLoadEscort = { planetId, flagship, escorts ->
                                run { game.loadFlagship(planetId, flagship, escorts) }
                            },
                            onTransferEscort = { planetId, flagship, ship, delta ->
                                run { game.transferFlagshipEscort(planetId, flagship, ship, delta) }
                            },
                            onUnloadEscort = { planetId, flagship ->
                                run { game.unloadFlagship(planetId, flagship) }
                            },
                            cargoRoutes = state.player.cargoAutoRoutes,
                            cargoRouteLimit = com.voidalliances.core.fleet.CargoRouteOps.limitFor(state),
                            onCreateCargoRoute = { route ->
                                run {
                                    game.createCargoAutoRoute(
                                        fromPlanetId = route.fromPlanetId,
                                        toPlanetId = route.toPlanetId,
                                        metalAmount = route.metalAmount,
                                        gasAmount = route.gasAmount,
                                        crystalsAmount = route.crystalAmount,
                                        keepReserveMetal = route.keepReserveMetal,
                                        keepReserveGas = route.keepReserveGas,
                                        keepReserveCrystals = route.keepReserveCrystal,
                                    )
                                }
                            },
                            onToggleCargoRoute = { routeId, enabled ->
                                run { game.toggleCargoAutoRoute(routeId, enabled) }
                            },
                            onDeleteCargoRoute = { routeId ->
                                run { game.deleteCargoAutoRoute(routeId) }
                            },
                            onRelocateFlagship = { originId, targetId, flagship, ships, troops ->
                                run(TacticalSound.WARP_ENGAGE) {
                                    // Личное имя носителя кочует на ключ планеты назначения:
                                    // иначе после переброски флагман потерял бы своё название.
                                    // [V62e-4c] Сначала фиксируем имя, затем выполняем
                                    // успешную переброску, и только после неё переименовываем:
                                    // при отказе launchFleet состояние остаётся прежним.
                                    val relocateName = FlagshipNames.nameOf(state.player, originId, flagship)
                                    // [V62e-7a] Сервер сам забирает ангар (эскорт и
                                    // погруженный десант) из FlagshipLoad: выгружать
                                    // его перед стартом больше не нужно.
                                    game.launchFleet(
                                        LaunchFleetRequest(
                                            originPlanetId = originId,
                                            targetPlanetId = targetId,
                                            missionType = com.voidalliances.core.model.MissionType.DEPLOY,
                                            ships = mapOf(flagship to 1),
                                            troops = troops,
                                        )
                                    )
                                    game.renameFlagship(
                                        FlagshipNames.key(targetId, flagship),
                                        relocateName,
                                    )
                                }
                            },
                            onLaunchTransport = { originId, targetId, ships, cargo ->
                                run(TacticalSound.WARP_ENGAGE) {
                                    game.launchFleet(
                                        LaunchFleetRequest(
                                            originPlanetId = originId,
                                            targetPlanetId = targetId,
                                            missionType = com.voidalliances.core.model.MissionType.TRANSPORT,
                                            ships = ships,
                                            cargo = cargo,
                                        )
                                    )
                                }
                            },
                            onClose = {
                                showFleetTroops = false
                                cargoRunTargetId = null
                                fleetTabRequest = null
                            },
                        )
                    }
                    if (showDebugLog) {
                        DebugLogOverlay(
                            onClose = { showDebugLog = false },
                        )
                    }
                    if (showEmpireLog) {
                        EmpireLogDialog(
                            events = state.empireEvents,
                            now = now,
                            onOpenBattleReport = { battleId ->
                                val rep = state.battleReports.firstOrNull { it.battleId == battleId }
                                if (rep != null) {
                                    showEmpireLog = false
                                    activeReplay = rep.toReplay()
                                }
                            },
                            onClose = { showEmpireLog = false },
                        )
                    }
                    if (showOfflineSummary) {
                        BackHandler(onBack = { showOfflineSummary = false })
                        VisorModalBackdrop(
                            onDismiss = { showOfflineSummary = false },
                            compact = true,
                            backdropAlpha = 0.45f,
                        ) {
                            val summary = state.lastOfflineSummary
                            val elapsed = game.offlineElapsedMs
                            val panelMaxHeight = (maxHeight * 0.82f).coerceAtLeast(200.dp)
                            val closeShape = remember { TacticalChamferShape(4.dp) }
                            val hasExtraOfflineSections = summary != null && (
                                summary.buildingsCompleted > 0 || summary.shipsBuilt > 0 ||
                                    summary.troopsBuilt > 0 || summary.buildingHighlights.isNotEmpty() ||
                                    summary.raids > 0 || summary.missionsCompleted > 0 ||
                                    summary.metalLost > 0.0 || summary.gasLost > 0.0 || summary.crystalsLost > 0.0
                                )
                            val offlinePanelModifier = if (hasExtraOfflineSections) {
                                Modifier
                                    .fillMaxWidth(visorCompactModalWidthFraction())
                                    .wrapContentHeight()
                                    .heightIn(max = panelMaxHeight)
                            } else {
                                // [V62e-8] Если показана только «ДОБЫЧА», делаем диалог компактным по ширине.
                                Modifier
                                    .widthIn(min = 240.dp, max = 300.dp)
                                    .wrapContentHeight()
                                    .heightIn(max = panelMaxHeight)
                            }
                            VisorPanel(
                                accent = accent,
                                containerAlpha = 0.98f,
                                consumeClicks = true,
                                contentPadding = PaddingValues(12.dp),
                                frameRes = R.drawable.hud_modal_frame_compact,
                                modifier = offlinePanelModifier,
                            ) {
                                Column(
                                    Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    // Единая шапка визора без вложенной рамки и круглой кнопки.
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        HudGlyph(HudIcons.Codex, 15.dp, accent)
                                        Column(
                                            Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp),
                                        ) {
                                            VisorText(
                                                "ПОКА ВАС НЕ БЫЛО",
                                                style = VisorType.label,
                                                color = VisorColors.TextPrimary,
                                                maxLines = 1,
                                            )
                                            VisorText(
                                                "ПРОШЛО: ${formatDuration(elapsed)}",
                                                style = VisorType.micro,
                                                color = VisorColors.TextSecondary,
                                                maxLines = 1,
                                            )
                                        }
                                        HudPressSurface(
                                            onClick = { showOfflineSummary = false },
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(closeShape)
                                                .background(VisorColors.HudGlass.copy(alpha = 0.85f), closeShape)
                                                .border(1.dp, VisorColors.HudSteel.copy(alpha = 0.40f), closeShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            VisorText("✕", style = VisorType.label, color = VisorColors.TextPrimary)
                                        }
                                    }
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(1f, fill = false)
                                            .verticalScroll(rememberScrollState())
                                            .padding(bottom = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (summary != null && summary.caughtUpMs in 1L until elapsed) {
                                            VisorText(
                                                "Догнано: ${formatDuration(summary.caughtUpMs)} из ${formatDuration(elapsed)}",
                                                style = VisorType.micro,
                                                color = VisorColors.Warning,
                                                maxLines = 2,
                                            )
                                        }
                                        if (summary == null || !summary.hasChanges) {
                                            VisorText(
                                                "Крупных событий не произошло",
                                                style = VisorType.micro,
                                                color = VisorColors.TextDim,
                                                maxLines = 2,
                                            )
                                        } else {
                                            val hasGains = summary.metalGained > 0.0 ||
                                                summary.gasGained > 0.0 || summary.crystalsGained > 0.0
                                            val hasLosses = summary.metalLost > 0.0 ||
                                                summary.gasLost > 0.0 || summary.crystalsLost > 0.0
                                            val hasSummary = hasGains || summary.voidCoresGained > 0L ||
                                                summary.buildingsCompleted > 0 || summary.shipsBuilt > 0 ||
                                                summary.troopsBuilt > 0 || summary.buildingHighlights.isNotEmpty() ||
                                                summary.raids > 0 || hasLosses
                                            val hasMissions = summary.missionsCompleted > 0
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                if (hasSummary) {
                                                    Column(
                                                        Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        if (hasGains || summary.voidCoresGained > 0L) {
                                                            VisorText("ДОБЫЧА", style = VisorType.label, color = accent)
                                                            if (summary.metalGained > 0.0) {
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    HudGlyph(HudIcons.Metal, 12.dp, VisorColors.Metal)
                                                                    VisorText("+${formatOfflineGain(summary.metalGained)}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                                                }
                                                            }
                                                            if (summary.gasGained > 0.0) {
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    HudGlyph(HudIcons.Fuel, 12.dp, VisorColors.Gas)
                                                                    VisorText("+${formatOfflineGain(summary.gasGained)}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                                                }
                                                            }
                                                            if (summary.crystalsGained > 0.0) {
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    HudGlyph(HudIcons.Crystal, 12.dp, VisorColors.Crystals)
                                                                    VisorText("+${formatOfflineGain(summary.crystalsGained)}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                                                }
                                                            }
                                                            if (summary.voidCoresGained > 0L) {
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    HudGlyph(HudIcons.Core, 12.dp, VisorColors.VoidCores)
                                                                    VisorText("+${summary.voidCoresGained}", style = VisorType.micro, color = VisorColors.VoidCores)
                                                                }
                                                            }
                                                        }
                                                        if (summary.buildingsCompleted > 0) {
                                                            VisorText("СТРОЙКИ: ${summary.buildingsCompleted}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                                        }
                                                        if (summary.shipsBuilt > 0) {
                                                            VisorText("КОРАБЛИ: ${summary.shipsBuilt}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                                        }
                                                        if (summary.troopsBuilt > 0) {
                                                            VisorText("ДЕСАНТ: ${summary.troopsBuilt}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                                        }
                                                        summary.buildingHighlights.forEach { line ->
                                                            VisorText(
                                                                "· $line",
                                                                style = VisorType.micro,
                                                                color = VisorColors.TextDim,
                                                                maxLines = 3,
                                                            )
                                                        }
                                                        if (summary.raids > 0) {
                                                            VisorText(
                                                                "НАЛЁТЫ: ${summary.raids} · ОТБИТО ${summary.raidsRepelled} · " +
                                                                    "ПРОРВАНО ${summary.raidsBreached}",
                                                                style = VisorType.micro,
                                                                color = VisorColors.TextPrimary,
                                                                maxLines = 2,
                                                            )
                                                        }
                                                        if (hasLosses) {
                                                            VisorText("ПОТЕРИ СКЛАДА", style = VisorType.label, color = VisorColors.Danger)
                                                            if (summary.metalLost > 0.0) {
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    HudGlyph(HudIcons.Metal, 12.dp, VisorColors.Metal)
                                                                    VisorText("−${formatAmount(summary.metalLost)}", style = VisorType.micro, color = VisorColors.Danger)
                                                                }
                                                            }
                                                            if (summary.gasLost > 0.0) {
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    HudGlyph(HudIcons.Fuel, 12.dp, VisorColors.Gas)
                                                                    VisorText("−${formatAmount(summary.gasLost)}", style = VisorType.micro, color = VisorColors.Danger)
                                                                }
                                                            }
                                                            if (summary.crystalsLost > 0.0) {
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    HudGlyph(HudIcons.Crystal, 12.dp, VisorColors.Crystals)
                                                                    VisorText("−${formatAmount(summary.crystalsLost)}", style = VisorType.micro, color = VisorColors.Danger)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                if (hasMissions) {
                                                    Column(
                                                        Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        VisorText(
                                                            "МИССИИ ФЛОТА: ${summary.missionsCompleted}",
                                                            style = VisorType.label,
                                                            color = accent,
                                                        )
                                                        summary.missionHighlights.forEach { line ->
                                                            VisorText(
                                                                "· $line",
                                                                style = VisorType.micro,
                                                                color = VisorColors.TextDim,
                                                                maxLines = 4,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    // Закреплённая кнопка `OK` всегда видна внизу окна.
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                        VisorPrimaryButton(
                                            label = "OK",
                                            accent = VisorColors.AccentPrimary,
                                            onClick = { showOfflineSummary = false },
                                            modifier = Modifier
                                                .widthIn(min = 120.dp)
                                                .heightIn(min = 36.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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

/**
 * Сплэш холодного запуска: Key Art на фоне `#080D16` и нижняя OTA-строка.
 *
 * [V27-10] Тап по фону больше ничего не пропускает. Раньше у картинки стоял
 * `.clickable(enabled = quiet || tapToContinue)`, где `tapToContinue` включался
 * через 2.6 с: любое нажатие в любом месте скрывало сплэш и сбрасывало игрока
 * на главный экран — в том числе при найденном или скачиваемом обновлении.
 * Теперь корневой слой сплэша перехватывает касания без побочных действий,
 * окно закрывается само только когда проверка закончилась без обновления,
 * а при подтверждённой новой версии оно держит вход до установки.
 */
@Composable
private fun KeyArtSplashOverlay(
    modifier: Modifier = Modifier,
    /** [A1-fix] Сообщает наружу, держит ли сплэш вход: тюнер на это время скрыт. */
    onVisibilityChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val otaState by OtaUpdater.state.collectAsState()
    var visible by remember { mutableStateOf(true) }
    var artVisible by remember { mutableStateOf(true) }
    var showStatusText by remember { mutableStateOf(true) }
    LaunchedEffect(visible) { onVisibilityChange(visible) }

    LaunchedEffect(Unit) {
        OtaUpdater.initialize(context)
        OtaUpdater.checkForUpdates(scope)
    }

    // Проверка закончилась без обновления или сеть недоступна и версия не
    // подтверждена — офлайн-исключение: штатный вход. Остальные фазы гейт
    // держат, таймера у них нет: сплэш закрывает только `quiet`.
    val quiet = otaState.phase == ApkOtaPhase.NONE ||
        (otaState.phase == ApkOtaPhase.ERROR && !otaState.updateConfirmed)

    LaunchedEffect(quiet) {
        if (quiet) {
            // [V58] Гасим текст версии сплэша до начала fade-out, чтобы он не просвечивал поверх БАЗЫ.
            delay(1_350L)
            showStatusText = false
            delay(250L)
            // [V62e-4b] Сначала арт гаснет на непрозрачной подложке `BgDeep`,
            // и только потом сплэш-слой снимается мгновенно: полупрозрачный
            // логотип STARLIGHT больше не накладывается поверх нижнего дока.
            artVisible = false
            delay(200L)
            visible = false
        } else {
            artVisible = true
            showStatusText = true
        }
    }

    // Пока гейт держит вход, системная кнопка «Назад» тоже ничего не делает.
    BackHandler(enabled = visible && !quiet) { }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)),
        // [V62e-4b] Чистое снятие слоя: арт уже погашен на сплошном фоне,
        // поэтому исчезновение без fade-out не оставляет «призрака» над HUD.
        exit = ExitTransition.None,
        modifier = modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
            AnimatedVisibility(
                visible = artVisible,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Image(
                    painter = painterResource(R.drawable.splash_key_art),
                    contentDescription = null,
                    // `Fit` вместо `Crop`: на 20:9 логотип STARLIGHT виден целиком.
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Прозрачный перехватчик касаний: жесты гасятся здесь и не доходят
            // до карты под сплэшем, но состояние игры не меняется.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        // [V37-01] `detectTapGestures` сам гасит down и up, поэтому
                        // нажатие не доходит до карты под сплэшем. Своего
                        // `consume()` у `PressGestureScope` нет (только
                        // `awaitRelease` / `tryAwaitRelease`) — сборка релиза
                        // падала именно на этом вызове.
                        detectTapGestures(onTap = {})
                    },
            )
            // [V58] Текст версии гаснет до начала fade-out сплэша.
            AnimatedVisibility(
                visible = showStatusText,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .zIndex(1f),
            ) {
                // [V62e-3] Статус OTA закреплён у верхнего края с safeDrawingPadding:
                // логотип STARLIGHT в нижней части арта остаётся полностью открытым.
                OtaSplashStatusBar(
                    state = otaState,
                    onUpdate = { OtaUpdater.startDownload(scope) },
                    onRetry = { OtaUpdater.retry(scope) },
                    onInstall = { OtaUpdater.install(context) },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

/** Компактная нижняя полоса OTA на сплэше: проверка, оффер, загрузка, установка. */
@Composable
private fun OtaSplashStatusBar(
    state: ApkOtaState,
    onUpdate: () -> Unit,
    onRetry: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Строка видна с первого кадра: `IDLE` до первого отчёта показываем как проверку.
    val phase = if (state.phase == ApkOtaPhase.IDLE) ApkOtaPhase.CHECKING else state.phase
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        VisorColors.BgDeep.copy(alpha = 0.78f),
                        VisorColors.Scrim.copy(alpha = 0.40f),
                        Color.Transparent,
                    ),
                ),
            )
            // [V62e-3] Верхний край с учётом системных панелей и выреза:
            // статус не касается логотипа «STARLIGHT» внизу сплэш-арта.
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (phase) {
            ApkOtaPhase.CHECKING -> {
                VisorText(
                    "ПРОВЕРКА ОБНОВЛЕНИЙ…",
                    style = VisorType.telemetry,
                    color = VisorColors.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                OtaIndeterminateLine()
            }

            ApkOtaPhase.AVAILABLE -> Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    VisorText(
                        "ДОСТУПНА ВЕРСИЯ ${state.versionName}",
                        style = VisorType.telemetry,
                        color = VisorColors.TextPrimary,
                    )
                    VisorText(
                        "Полное обновление игры",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                }
                // Обновление обязательно: у гейта только рабочее действие.
                VisorPrimaryButton(
                    label = "ОБНОВИТЬ",
                    onClick = onUpdate,
                    modifier = Modifier.height(26.dp),
                )
            }

            ApkOtaPhase.DOWNLOADING -> {
                VisorText(
                    "ЗАГРУЗКА ОБНОВЛЕНИЯ · ${(state.progress.coerceIn(0f, 1f) * 100f).toInt()}%",
                    style = VisorType.telemetry,
                    color = VisorColors.TextPrimary,
                )
                val trackShape = remember { RoundedCornerShape(999.dp) }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.40f)
                            .height(3.dp)
                            .clip(trackShape)
                            .background(VisorColors.BorderSubtle),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(state.progress.coerceIn(0f, 1f))
                                .height(3.dp)
                                .clip(trackShape)
                                .background(VisorColors.AccentHighlight),
                        )
                    }
                }
            }

            ApkOtaPhase.NONE -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                VisorText(
                    "ВЕРСИЯ АКТУАЛЬНА · ${BuildConfig.VERSION_NAME}",
                    style = VisorType.telemetry,
                    color = VisorColors.TextPrimary,
                )
                // [V62e-3] Технический отладочный счётчик (`manifest=... · 2D=... · 3D=...`)
                // скрыт из пользовательского сплэша: остаётся только статус версии.
            }

            ApkOtaPhase.ERROR -> if (state.updateConfirmed) {
                // Обновление найдено, но загрузка/проверка сорвалась: вход закрыт.
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        VisorText(
                            "ОБНОВЛЕНИЕ НЕ ЗАГРУЖЕНО",
                            style = VisorType.telemetry,
                            color = VisorColors.TextPrimary,
                        )
                        state.detail?.let {
                            VisorText(it, style = VisorType.micro, color = VisorColors.Warning, maxLines = 2)
                        }
                    }
                    VisorPrimaryButton(
                        label = "ПОВТОРИТЬ",
                        onClick = onRetry,
                        modifier = Modifier.height(26.dp),
                    )
                }
            } else Column {
                VisorText(
                    "ОБНОВЛЕНИЕ НЕ ПРОВЕРЕНО",
                    style = VisorType.telemetry,
                    color = VisorColors.TextSecondary,
                )
                // Причина видна сразу: таймаут, HTTP-код или разбор version.json.
                state.detail?.let {
                    VisorText(it, style = VisorType.micro, color = VisorColors.Warning)
                }
            }

            ApkOtaPhase.DOWNLOADED -> Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    VisorText(
                        "ОБНОВЛЕНИЕ ЗАГРУЖЕНО",
                        style = VisorType.telemetry,
                        color = VisorColors.TextPrimary,
                    )
                    state.detail?.let { detail ->
                        VisorText(detail, style = VisorType.micro, color = VisorColors.Warning)
                    }
                }
                VisorPrimaryButton(
                    label = "УСТАНОВИТЬ",
                    onClick = onInstall,
                    modifier = Modifier.height(26.dp),
                )
            }

            else -> Unit
        }
    }
}

/** Тонкий неопределённый циановый индикатор проверки обновлений. */
@Composable
private fun OtaIndeterminateLine() {
    val transition = rememberInfiniteTransition(label = "ota-splash")
    val sweep by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ota-splash-sweep",
    )
    val trackShape = remember { RoundedCornerShape(999.dp) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth(0.40f)
                .height(2.5.dp)
                .clip(trackShape)
                .background(VisorColors.BorderSubtle.copy(alpha = 0.75f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(sweep)
                    .height(2.5.dp)
                    .clip(trackShape)
                    .background(VisorColors.AccentHighlight),
            )
        }
    }
}

fun formatEventTime(timestamp: Long, now: Long): String {
    val diff = (now - timestamp).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> "только что"
        diff < 3_600_000L -> "${diff / 60_000L} мин назад"
        else -> java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
    }
}

/** Заменяет сырые имена enum построек, корпусов, войск и фракций в записях журнала на русские названия. */
private fun localizeEmpireEventText(raw: String): String {
    var result = localizeAllianceText(raw)
    // [V62e-5a] Имя флагмана по умолчанию — «ФЛАГМАН», а ядро добавляет
    // префикс «Флагман»: в журнале убираем дубль «ФЛАГМАН ФЛАГМАН».
    result = result.replace(Regex("""ФЛАГМАН\s+ФЛАГМАН\b""", RegexOption.IGNORE_CASE), "ФЛАГМАН")
    BuildingType.entries
        .sortedByDescending { it.name.length }
        .forEach { type ->
            if (result.contains(type.name)) {
                result = result.replace(Regex("\\b${Regex.escape(type.name)}\\b"), type.displayName)
            }
        }
    ShipClass.entries
        .sortedByDescending { it.name.length }
        .forEach { hull ->
            if (result.contains(hull.name)) {
                result = result.replace(Regex("\\b${Regex.escape(hull.name)}\\b"), hull.displayName)
            }
        }
    TroopType.entries
        .sortedByDescending { it.name.length }
        .forEach { troop ->
            if (result.contains(troop.name)) {
                result = result.replace(Regex("\\b${Regex.escape(troop.name)}\\b"), troop.displayName)
            }
        }
    return result
}

private val ZERO_MIN_REGEX = Regex("""\b0\s*МИН\b""", RegexOption.IGNORE_CASE)
private val NON_ZERO_DIGIT_REGEX = Regex("""[1-9]""")
private val OFFLINE_REPORT_TITLE_REGEX = Regex("""(ОФ+ЛАЙН|ОНЛАЙН\s*:\s*ОФ+ЛАЙН)""", RegexOption.IGNORE_CASE)
private val ZERO_BUILDINGS_REGEX = Regex("""ПОСТРОЙКИ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)
private val ZERO_SHIPS_REGEX = Regex("""КОРАБЛИ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)
private val ZERO_TROOPS_REGEX = Regex("""ДЕСАНТ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)
private val ZERO_MISSIONS_REGEX = Regex("""МИССИИ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)
private val ZERO_RAIDS_REGEX = Regex("""НАЛ[ЕЁ]ТЫ\s*:?\s*0\b""", RegexOption.IGNORE_CASE)

private fun isEmptyOfflineSummaryEvent(event: EmpireEvent): Boolean {
    val isOfflineReport = event.kind == EmpireEventKind.OFFLINE_SUMMARY ||
        OFFLINE_REPORT_TITLE_REGEX.containsMatchIn(event.title)
    if (!isOfflineReport) return false
    if (event.detail.isBlank()) return true
    if (!NON_ZERO_DIGIT_REGEX.containsMatchIn(event.detail)) return true
    val allZeroCounters = ZERO_BUILDINGS_REGEX.containsMatchIn(event.detail) &&
        ZERO_SHIPS_REGEX.containsMatchIn(event.detail) &&
        ZERO_TROOPS_REGEX.containsMatchIn(event.detail) &&
        ZERO_MISSIONS_REGEX.containsMatchIn(event.detail) &&
        ZERO_RAIDS_REGEX.containsMatchIn(event.detail)
    if (allZeroCounters) return true
    return ZERO_MIN_REGEX.containsMatchIn(event.title) &&
        !NON_ZERO_DIGIT_REGEX.containsMatchIn(event.detail)
}

private enum class EmpireLogFilter(val label: String) {
    ALL("ВСЕ"),
    COMBAT("БОИ"),
    BUILD("СТРОЙКА"),
    FLEET("ФЛОТ"),
}

private fun matchesLogFilter(kind: EmpireEventKind, filter: EmpireLogFilter): Boolean = when (filter) {
    EmpireLogFilter.ALL -> true
    EmpireLogFilter.COMBAT -> kind in setOf(
        EmpireEventKind.BATTLE_WON,
        EmpireEventKind.BATTLE_LOST,
        EmpireEventKind.PLANET_CAPTURED,
        EmpireEventKind.PIRATE_RAID,
        EmpireEventKind.PIRATE_RAID_WARNING,
        EmpireEventKind.ANOMALY_RAIDED,
        EmpireEventKind.ANOMALY_FAILED,
        EmpireEventKind.ALLIANCE_SUPPORT,
    )
    EmpireLogFilter.BUILD -> kind in setOf(
        EmpireEventKind.BUILDING_COMPLETED,
        EmpireEventKind.SHIP_BUILT,
        EmpireEventKind.TROOP_BUILT,
        EmpireEventKind.ORBITAL_DEFENSE_BUILT,
        EmpireEventKind.COLONY_REPAIRED,
    )
    EmpireLogFilter.FLEET -> kind in setOf(
        EmpireEventKind.FLEET_LAUNCHED,
        EmpireEventKind.FLEET_RETURNED,
        EmpireEventKind.DEPLOY_COMPLETED,
        EmpireEventKind.TRANSPORT_COMPLETED,
        EmpireEventKind.COLONIZATION_COMPLETED,
        EmpireEventKind.SPY_COMPLETED,
        EmpireEventKind.ANOMALY_SCOUTED,
        EmpireEventKind.MISSION_CANCELLED,
    )
}

/** [V62e-8] Единый компактный формат цифр добычи в окне «ПОКА ВАС НЕ БЫЛО» (`+12.2K`, `+7.7K`). */
private fun formatOfflineGain(amount: Double): String = when {
    amount >= 1_000_000.0 -> String.format(Locale.US, "%.1fM", amount / 1_000_000.0)
    amount >= 1_000.0 -> String.format(Locale.US, "%.1fK", amount / 1_000.0)
    else -> amount.toLong().toString()
}

private fun empireEventIcon(kind: EmpireEventKind): Int = when (kind) {
    EmpireEventKind.BUILDING_COMPLETED,
    EmpireEventKind.COLONY_REPAIRED,
    EmpireEventKind.ORBITAL_DEFENSE_BUILT,
    EmpireEventKind.SHIP_BUILT,
    EmpireEventKind.TROOP_BUILT,
    -> HudIcons.Wrench
    EmpireEventKind.FLEET_RETURNED,
    EmpireEventKind.FLEET_LAUNCHED,
    EmpireEventKind.DEPLOY_COMPLETED,
    EmpireEventKind.MISSION_CANCELLED,
    -> HudIcons.Fleet
    EmpireEventKind.BATTLE_WON,
    EmpireEventKind.BATTLE_LOST,
    EmpireEventKind.PLANET_CAPTURED,
    EmpireEventKind.PIRATE_RAID,
    EmpireEventKind.PIRATE_RAID_WARNING,
    EmpireEventKind.ANOMALY_RAIDED,
    EmpireEventKind.ANOMALY_FAILED,
    -> HudIcons.Target
    EmpireEventKind.ANOMALY_SCOUTED,
    EmpireEventKind.SPY_COMPLETED,
    -> HudIcons.Search
    EmpireEventKind.TRANSPORT_COMPLETED -> HudIcons.Box
    EmpireEventKind.COLONIZATION_COMPLETED -> HudIcons.NavBase
    EmpireEventKind.ALLIANCE_MEMBER_JOINED,
    EmpireEventKind.ALLIANCE_SUPPORT,
    -> HudIcons.Emblem
    EmpireEventKind.CONTRACT_COMPLETED,
    EmpireEventKind.CONTRACT_DECLINED,
    EmpireEventKind.PROLOGUE_STEP,
    -> HudIcons.Tasks
    EmpireEventKind.OFFLINE_SUMMARY -> HudIcons.Codex
}

/** [V62e-8] Акцентный цвет левой полоски журнала по категории: Стройка/Верфь, Флот, Бой. */
private fun empireEventAccent(kind: EmpireEventKind): Color = when (kind) {
    EmpireEventKind.PIRATE_RAID,
    EmpireEventKind.PIRATE_RAID_WARNING,
    EmpireEventKind.BATTLE_LOST,
    EmpireEventKind.ANOMALY_FAILED,
    -> VisorColors.Danger
    EmpireEventKind.BATTLE_WON,
    EmpireEventKind.PLANET_CAPTURED,
    EmpireEventKind.ANOMALY_RAIDED,
    -> VisorColors.Warning
    EmpireEventKind.BUILDING_COMPLETED,
    EmpireEventKind.SHIP_BUILT,
    EmpireEventKind.TROOP_BUILT,
    EmpireEventKind.ORBITAL_DEFENSE_BUILT,
    EmpireEventKind.COLONY_REPAIRED,
    -> VisorColors.Gas
    else -> VisorColors.AccentPrimary
}

private data class GroupedEmpireEvent(
    val event: EmpireEvent,
    val count: Int = 1,
)

/** [V62e-8] Схлопываем подряд идущие одинаковые записи постройки/ускорения кораблей и юнитов (`×N`). */
private fun groupConsecutiveLogEvents(events: List<EmpireEvent>): List<GroupedEmpireEvent> {
    if (events.isEmpty()) return emptyList()
    val groupableKinds = setOf(
        EmpireEventKind.SHIP_BUILT,
        EmpireEventKind.TROOP_BUILT,
        EmpireEventKind.ORBITAL_DEFENSE_BUILT,
    )
    val result = mutableListOf<GroupedEmpireEvent>()
    for (evt in events) {
        val last = result.lastOrNull()
        val canMerge = last != null &&
            evt.kind in groupableKinds &&
            last.event.kind == evt.kind &&
            last.event.title == evt.title &&
            last.event.detail == evt.detail &&
            last.event.planetId == evt.planetId &&
            last.event.battleId == null && evt.battleId == null
        if (canMerge && last != null) {
            result[result.lastIndex] = last.copy(count = last.count + 1)
        } else {
            result += GroupedEmpireEvent(evt, 1)
        }
    }
    return result
}

/**
 * [V27-07] Модальное окно «ЖУРНАЛ СОБЫТИЙ» в едином тёмном скошенном стиле HUD v2.1.
 */
@Composable
private fun EmpireLogDialog(
    events: List<EmpireEvent>,
    now: Long,
    onOpenBattleReport: (String) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    var filter by remember { mutableStateOf(EmpireLogFilter.ALL) }
    val nonEmptyEvents = remember(events) {
        events.filterNot(::isEmptyOfflineSummaryEvent)
    }
    val visibleEvents = remember(nonEmptyEvents, filter) {
        val filtered = nonEmptyEvents.filter { matchesLogFilter(it.kind, filter) }.reversed()
        groupConsecutiveLogEvents(filtered).take(24)
    }
    VisorModalBackdrop(onDismiss = onClose) {
        VisorPanel(
            accent = VisorColors.AccentPrimary,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VisorModalHeader(
                    title = "ЖУРНАЛ СОБЫТИЙ",
                    subtitle = "ЗАПИСЕЙ В ЛЕНТЕ: ${visibleEvents.size}",
                    hudIcon = HudIcons.Codex,
                    onClose = onClose,
                    accent = VisorColors.AccentPrimary,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EmpireLogFilter.entries.forEach { option ->
                        VisorChip(
                            label = option.label,
                            selected = filter == option,
                            accent = VisorColors.AccentPrimary,
                            onClick = { filter = option },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                            modifier = Modifier.heightIn(min = 24.dp),
                        )
                    }
                }
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .scrollEdgeFade(),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (visibleEvents.isEmpty()) {
                        item(key = "empty-events") {
                            VisorStatWell(Modifier.fillMaxWidth()) {
                                HudGlyph(HudIcons.Codex, 15.dp, HudColors.TextSecondary)
                                VisorText("СОБЫТИЙ ПОКА НЕТ", style = VisorType.micro, color = VisorColors.TextSecondary)
                            }
                        }
                    } else {
                        items(visibleEvents, key = { it.event.id }) { grouped ->
                            val event = grouped.event
                            val isDanger = event.kind == EmpireEventKind.PIRATE_RAID ||
                                event.kind == EmpireEventKind.PIRATE_RAID_WARNING ||
                                event.kind == EmpireEventKind.BATTLE_LOST ||
                                event.kind == EmpireEventKind.ANOMALY_FAILED
                            val eventColor = empireEventAccent(event.kind)
                            val rowShape = CutCornerShape(4.dp)
                            val baseTitle = localizeEmpireEventText(event.title)
                            val displayTitle = if (grouped.count > 1) "$baseTitle ×${grouped.count}" else baseTitle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(VisorColors.HudCard.copy(alpha = 0.86f), rowShape)
                                    .border(1.dp, VisorColors.BorderSubtle.copy(alpha = 0.85f), rowShape)
                                    .padding(horizontal = 7.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .width(3.dp)
                                        .height(26.dp)
                                        .background(eventColor.copy(alpha = 0.85f), RoundedCornerShape(2.dp)),
                                )
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    HudGlyph(
                                        icon = empireEventIcon(event.kind),
                                        size = 13.dp,
                                        tint = eventColor,
                                    )
                                    VisorText(
                                        formatEventTime(event.timestamp, now),
                                        style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                                        color = VisorColors.TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    VisorText(
                                        displayTitle,
                                        style = VisorType.label.copy(
                                            fontSize = 9.5.sp,
                                            lineHeight = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = if (isDanger) Color(0xFFFFC2C2) else VisorColors.TextPrimary,
                                        maxLines = 1,
                                    )
                                    val detail = localizeEmpireEventText(event.detail)
                                    VisorText(
                                        if (detail.isNotBlank()) "${event.kind.displayName} · $detail" else event.kind.displayName,
                                        style = VisorType.micro.copy(fontSize = 8.sp, lineHeight = 9.5.sp),
                                        color = VisorColors.TextSecondary,
                                        maxLines = 1,
                                    )
                                }
                                if (event.battleId != null) {
                                    VisorSecondaryButton(
                                        label = "ОТЧЁТ",
                                        accent = VisorColors.AccentPrimary,
                                        onClick = { onOpenBattleReport(event.battleId) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.heightIn(min = 22.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Empire Log 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Empire Log 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewEmpireLogDialog() {
    val now = 1_700_000_000_000L
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        EmpireLogDialog(
            events = listOf(
                EmpireEvent(
                    id = "e1",
                    timestamp = now - 45_000L,
                    kind = EmpireEventKind.BUILDING_COMPLETED,
                    title = "СТРОЙКА ЗАВЕРШЕНА: ШТАБ УР. 3",
                    detail = "Колония Гелиос Прайм получила новый уровень управления.",
                ),
                EmpireEvent(
                    id = "e2",
                    timestamp = now - 180_000L,
                    kind = EmpireEventKind.BATTLE_WON,
                    title = "ПОБЕДА У АНОМАЛИИ",
                    detail = "Добыча: MTL 650 · GAS 300 · CRY 75",
                    battleId = "b1",
                ),
            ),
            now = now,
            onOpenBattleReport = {},
            onClose = {},
        )
    }
}

/**
 * [V9-19] 2D-реестр слотов колонии: у пустых слотов скрывается подпись `УР. 0`.
 */
@Composable
private fun ColonySlotsRegistryModal(
    planet: Planet,
    accent: Color,
    now: Long,
    onClose: () -> Unit,
    onPickSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_compact,
            modifier = Modifier
                .fillMaxWidth(visorCompactModalWidthFraction())
                .widthIn(max = 460.dp)
                .fillMaxHeight(0.78f),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VisorModalHeader(
                    title = "СЛОТЫ КОЛОНИИ",
                    subtitle = planet.name.uppercase(java.util.Locale.US),
                    hudIcon = HudIcons.NavBase,
                    accent = accent,
                    onClose = onClose,
                )
                val damagedCount = planet.slots.count { it.integrity < 100 || it.damaged }
                VisorText(
                    buildString {
                        append("${planet.slots.size} СЛОТОВ")
                        if (damagedCount > 0) append(" · ПОВРЕЖДЕНО $damagedCount")
                    },
                    style = VisorType.micro,
                    color = if (damagedCount > 0) VisorColors.Warning else VisorColors.TextDim,
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .scrollEdgeFade(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(planet.slots, key = { it.slotId }) { slot ->
                        ColonySlotRegistryItem(
                            slot = slot,
                            accent = accent,
                            now = now,
                            onClick = { onPickSlot(slot.slotId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColonySlotRegistryItem(
    slot: BuildingSlot,
    accent: Color,
    now: Long,
    onClick: () -> Unit,
) {
    val completesAt = slot.upgradeCompletesAt
    val isEmptySlot = slot.type == null
    VisorPressableBox(
        onClick = onClick,
        accent = accent,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(
                imageVector = slot.type?.let { VisorIcons.buildingIcon(it) } ?: VisorIcons.HudBaseSlots,
                tint = if (isEmptySlot) VisorColors.TextDim else accent,
                size = 15.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                VisorText(
                    slot.type?.displayName ?: "Пустой слот",
                    style = VisorType.micro,
                    color = if (isEmptySlot) VisorColors.TextSecondary else VisorColors.TextPrimary,
                    maxLines = 1,
                )
                if (!isEmptySlot || slot.damaged || completesAt != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isEmptySlot) {
                            VisorText("УР. ${slot.level}", style = VisorType.micro, color = VisorColors.TextDim)
                        }
                        if (slot.damaged) {
                            VisorText("ВПОЛСИЛЫ", style = VisorType.micro, color = VisorColors.ProgressAttack)
                        }
                        if (completesAt != null) {
                            VisorText(
                                "↻ ${formatDuration(completesAt - now)}",
                                style = VisorType.micro,
                                color = VisorColors.VesperaAccent,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            if (slot.integrity < 100) {
                VisorBadge(
                    text = "${slot.integrity}%",
                    color = if (slot.integrity < BuildingSlot.DAMAGED_INTEGRITY_THRESHOLD) {
                        VisorColors.Danger
                    } else {
                        VisorColors.Warning
                    },
                )
            }
        }
    }
}

/**
 * [V10-01] Подтверждение выхода из приложения: системная кнопка «Назад» на
 * корневом уровне не закрывает игру без предупреждения.
 */
private val ExitDoorIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ExitDoor",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(13f, 4f)
            lineTo(6f, 4f)
            lineTo(6f, 20f)
            lineTo(13f, 20f)
            moveTo(10f, 12f)
            lineTo(20f, 12f)
            moveTo(16.5f, 8.5f)
            lineTo(20f, 12f)
            lineTo(16.5f, 15.5f)
        }
    }.build()
}

@Composable
private fun ExitConfirmDialog(
    accent: Color,
    onDismiss: () -> Unit,
    onExit: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    VisorModalBackdrop(onDismiss = onDismiss, compact = true) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            frameRes = R.drawable.hud_modal_frame_compact,
            modifier = Modifier
                .fillMaxWidth(visorCompactModalWidthFraction())
                .wrapContentHeight()
                .heightIn(max = (maxHeight * 0.72f).coerceAtLeast(180.dp)),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VisorModalHeader(
                    title = "ВЫХОД ИЗ ПРИЛОЖЕНИЯ",
                    leading = {
                        VisorIcon(
                            imageVector = ExitDoorIcon,
                            tint = VisorColors.TextPrimary,
                            size = 15.dp,
                        )
                    },
                    accent = accent,
                    onClose = onDismiss,
                )
                VisorText(
                    "Текущая сессия будет закрыта. Прогресс колоний и флотов сохранён.",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 4,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisorPrimaryButton(
                        label = "ОСТАТЬСЯ",
                        accent = accent,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 34.dp),
                    )
                    VisorSecondaryButton(
                        label = "ВЫЙТИ",
                        accent = accent,
                        labelColor = Color(0xFFFFA2A2),
                        onClick = onExit,
                        modifier = Modifier.weight(1f).heightIn(min = 34.dp),
                    )
                }
            }
        }
    }
}

@Preview(name = "Exit confirm 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Exit confirm 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewExitConfirmDialog() {
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        ExitConfirmDialog(accent = VisorColors.AccentPrimary, onDismiss = {}, onExit = {})
    }
}

/**
 * [V41a] Единый верхний бар V41 для трёх режимов (`СИСТЕМА`, `БАЗА`, `ГАЛАКТИКА`).
 *
 * Раньше полный вызов `SciFiTopBar` дублировался в каждой V41-ветке, и общие
 * размеры приходилось править трижды. Теперь ветки передают только данные.
 */
@Composable
private fun V41HudTopBar(
    contextLabel: String,
    playerTitle: String,
    resources: List<HudChromeResource>,
    actions: List<HudChromeAction>,
    profileAlert: Boolean,
    onProfileClick: () -> Unit,
    onSigmaClick: (() -> Unit)? = null,
    showSigma: Boolean = (onSigmaClick != null),
    productionTooltipText: String? = null,
    onPrevContext: (() -> Unit)? = null,
    onNextContext: (() -> Unit)? = null,
) {
    // [V43] Строго по концептам: на `СИСТЕМЕ` и `БАЗЕ` — 4 кнопки
    // (Контракты, Технологии, Журнал событий, Настройки), на `ГАЛАКТИКЕ` — 6
    // (плюс Поиск и Закладки). Скорости `1x` в баре больше нет.
    val galaxyScreen = contextLabel.startsWith("ГАЛАКТИКА")
    val visibleActions = if (galaxyScreen) {
        actions.take(6)
    } else {
        actions.filterNot { it.icon == HudAssets.TopSearch || it.icon == HudAssets.TopBookmark }
            .take(4)
    }
    SciFiTopBar(
        contextLabel = contextLabel,
        playerTitle = playerTitle,
        resources = resources,
        actions = visibleActions,
        profileAlert = profileAlert,
        onProfileClick = onProfileClick,
        onSigmaClick = onSigmaClick,
        showSigma = showSigma,
        productionTooltipText = productionTooltipText,
        onPrevContext = onPrevContext,
        onNextContext = onNextContext,
        maxActions = if (galaxyScreen) 6 else 4,
    )
}

/**
 * [A1-fix] Бейдж `ПРОТЕКТОРАТ` в правом верхнем углу `СИСТЕМЫ`.
 *
 * На фоне космоса тонкий контур и текст терялись. Здесь добавлены плотная
 * тёмная подложка и более яркая внешняя обводка: бейдж читается на звёздах.
 */
@Composable
private fun SystemProtectorateBadge() {
    Box(
        Modifier
            .background(Color(0xE6080D16), RoundedCornerShape(3.dp))
            .border(
                1.4.dp,
                VisorColors.AccentPrimary.copy(alpha = 0.92f),
                RoundedCornerShape(3.dp),
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        ProtectorateBadge()
    }
}

/**
 * [A1-fix] Компактная полупрозрачная легенда вкладок карты `ГАЛАКТИКИ`.
 *
 * Стоит внизу слева над `КОЛОНИИ` / `ИМПЕРИЯ`. На вкладке `АЛЬЯНСЫ` объясняет
 * цвета зон влияния, на вкладке `АКТИВНОСТЬ` даёт короткую сводку перелётов и
 * угроз; при нуле — строку «Активных угроз и перелётов нет».
 */
@Composable
private fun GalaxyMapLegend(
    showAlliances: Boolean,
    showActivity: Boolean,
    flightCount: Int,
    threatCount: Int,
) {
    if (!showAlliances && !showActivity) return
    Column(
        Modifier
            .background(Color(0xD907131E), RoundedCornerShape(6.dp))
            .border(
                1.dp,
                VisorColors.HudSteel.copy(alpha = 0.50f),
                RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (showAlliances) {
            // [V47] Легенда альянсов — только на вкладке `АЛЬЯНСЫ`.
            GalaxyLegendRow(VisorColors.AccentPrimary, "МОЙ АЛЬЯНС")
            GalaxyLegendRow(VisorColors.VesperaAccent, "СОЮЗНИКИ")
            GalaxyLegendRow(VisorColors.PirateRaid, "КОНФЛИКТ")
        } else {
            if (flightCount + threatCount == 0) {
                VisorText(
                    "Активных угроз и перелётов нет",
                    style = VisorType.micro.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                    color = VisorColors.HudTextSoft,
                    maxLines = 1,
                )
            } else {
                if (flightCount > 0) GalaxyLegendRow(VisorColors.Warning, "ПЕРЕЛЁТЫ · $flightCount")
                if (threatCount > 0) GalaxyLegendRow(VisorColors.PirateRaid, "УГРОЗЫ · $threatCount")
            }
        }
    }
}

/** Одна строка легенды: цветной маркер и подпись. */
@Composable
private fun GalaxyLegendRow(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        VisorText(
            label,
            style = VisorType.micro.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
            color = Color(0xFFE6F1FC),
            maxLines = 1,
        )
    }
}

/**
 * [V48] Тактические голографические маркеры аномалий на карте СИСТЕМЫ.
 *
 * Заменяют прежние кислотно-жёлтые 3D-квадраты: мирный сигнал — циан, боевой
 * контакт — янтарный/алый. Подпись выбранного объекта — широкая пилюля
 * (`220 dp`), поэтому «Брошенный крейсер» и «Астероидный тайник» не режутся
 * многоточием.
 */
@Composable
private fun SystemAnomalyHoloLayer(
    state: com.voidalliances.core.model.GameState,
    systemId: String?,
    projection: ScreenProjection?,
    now: Long = System.currentTimeMillis(),
    selectedAnomalyId: String? = null,
    onAnomaly: (SpaceAnomaly) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ownPlanet = state.planets.firstOrNull { it.ownerId == state.player.id }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection)
    Box(modifier.fillMaxSize()) {
        val planets = state.planets.filter { it.systemId == activeSystemId }
        val anomalies = state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
        anomalies.forEachIndexed { index, anomaly ->
            val projectionIndex = planets.size + index
            val hasProjection = projection != null && frame.size >= projectionIndex * 3 + 3
            if (hasProjection && frame[projectionIndex * 3 + 2] <= 0.5f) return@forEachIndexed
            val posX = if (hasProjection) {
                with(density) { frame[projectionIndex * 3].toDp() }
            } else {
                0.dp
            }
            val posY = if (hasProjection) {
                with(density) { frame[projectionIndex * 3 + 1].toDp() }
            } else {
                0.dp
            }
            val selected = selectedAnomalyId == anomaly.id
            val anomalyColor = if (anomaly.isPeaceful) VisorColors.XylarAccent else VisorColors.VesperaAccent
            val alertColor = if (anomaly.isPeaceful) VisorColors.XylarAccent else VisorColors.ProgressAttack
            val currentAnomaly by rememberUpdatedState(anomaly)
            val currentOnAnomaly by rememberUpdatedState(onAnomaly)
            Box(
                modifier = Modifier
                    .offset(x = posX - 110.dp, y = posY - 8.dp)
                    .width(220.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopCenter, unbounded = true)
                        .pointerInput(anomaly.id) {
                            detectTapGestures { currentOnAnomaly(currentAnomaly) }
                        },
                ) {
                    // [V50] Двойные ромбы аномалий уменьшены на ~33%.
                    Canvas(Modifier.size(16.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val half = size.width / 2f
                        val diamond = Path().apply {
                            moveTo(c.x, 0f)
                            lineTo(size.width, c.y)
                            lineTo(c.x, size.height)
                            lineTo(0f, c.y)
                            close()
                        }
                        drawPath(diamond, color = anomalyColor.copy(alpha = 0.14f))
                        drawPath(diamond, color = anomalyColor, style = Stroke(1.4.dp.toPx()))
                        val inner = half * 0.46f
                        drawLine(anomalyColor.copy(alpha = 0.55f), Offset(c.x - inner, c.y), Offset(c.x + inner, c.y), 1.dp.toPx())
                        drawLine(anomalyColor.copy(alpha = 0.55f), Offset(c.x, c.y - inner), Offset(c.x, c.y + inner), 1.dp.toPx())
                        drawCircle(alertColor, radius = 2.4.dp.toPx(), center = c)
                        if (!anomaly.isPeaceful) {
                            drawCircle(
                                color = alertColor,
                                radius = 1.8.dp.toPx(),
                                center = Offset(size.width * 0.76f, size.height * 0.24f),
                            )
                        }
                    }
                    if (selected) {
                        Box(
                            Modifier
                                .padding(top = 4.dp)
                                .widthIn(max = 220.dp)
                                .background(VisorColors.Panel.copy(alpha = 0.90f), RoundedCornerShape(2.dp))
                                .border(1.dp, anomalyColor.copy(alpha = 0.70f), RoundedCornerShape(2.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            VisorText(
                                anomaly.type.displayName,
                                style = VisorType.micro,
                                color = anomalyColor,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}
