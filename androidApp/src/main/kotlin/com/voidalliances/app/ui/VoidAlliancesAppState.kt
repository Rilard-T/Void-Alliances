package com.voidalliances.app.ui

import android.content.Context
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.render.SystemCameraFocus
import com.voidalliances.app.ui.hud.HudChromePrefs
import com.voidalliances.app.ui.hud.HudScalePrefs
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.app.ui.hud.HudTunerPrefs
import com.voidalliances.app.ui.hud.TunerPickerState
import com.voidalliances.core.balance.SimulationSpeed
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.protocol.SetSimulationSpeedCommand
import com.voidalliances.core.transport.LocalServerTransport
import com.voidalliances.core.tutorial.PrologueTrackerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** [V20-07/V63d] Подлёт камеры системы к планете перед открытием Split-экрана, мс. */
private const val BASE_FLY_IN_MS = 450L

/** [V20-07] Уезд панели и гашение маркеров при возврате в систему, мс. */
private const val BASE_EXIT_MS = 240L

/** [V55] Хвост отлёта камеры с планеты (совпадает с `BASE_EXIT_MS`): скрывает ПРОЛОГ/ромбы на время отлёта. */
private const val PLANET_DEPARTURE_MS = 420L

/**
 * Общий срез производных значений одного кадра композиции, передаваемый в
 * эффекты, 3D-сцену, HUD и оверлеи без перекрёстных зависимостей.
 */
internal class VoidAlliancesFrame(
    val now: Long,
    val ownedPlanets: List<Planet>,
    val ownedPlanetIds: Set<String>,
    val ownPlanet: Planet?,
    val drawerOpen: Boolean,
    val modalOpen: Boolean,
    val overlayOpen: Boolean,
    val battleBannerVisible: Boolean,
    val activeSystemId: String?,
    val safeInsets: WindowInsets,
    val uiState: GameState,
    val selectedRemotePlanet: Planet?,
    val focusedPlanetId: String?,
    val systemCameraFocus: SystemCameraFocus?,
    val prologueStatus: PrologueTrackerStatus,
    val hudInsets: HudSafeInsets,
)

/**
 * State-holder корневого экрана [VoidAlliancesApp]: все `remember`-состояния,
 * `rememberSaveable`-история отчётов и общие экшены навигации/выбора.
 */
internal class VoidAlliancesAppState(
    val game: GameApiService,
    val scope: CoroutineScope,
    val context: Context,
    private val appHaptics: HapticFeedback,
    initialState: GameState,
    dismissedReportIdsState: MutableState<List<String>>,
) {
    // [V27-05] Масштаб HUD из настроек (`85 / 95 / 105%`) живёт в активности и
    // сохраняется в `SharedPreferences`; карта и 3D-сцена не масштабируются.
    var hudScalePercent by mutableIntStateOf(HudScalePrefs.load(context))
    // [V41a] Тумблер каркаса HUD: новый `V41` или прежний `LEGACY`. Живёт только
    // в локальных настройках, поэтому `@Serializable`-сейвы игры не меняются.
    var hudChromeV41 by mutableStateOf(HudChromePrefs.load(context))
    // [V44] Live-тюнер HUD и 3D: включение и конфиг живут в `SharedPreferences`
    // и применяются мгновенно ко всем экранам, меню и 3D-камерам.
    var hudTunerEnabled by mutableStateOf(HudTunerPrefs.loadEnabled(context))
    var hudTunerConfig by mutableStateOf(HudTunerPrefs.load(context))
    // [V44b] Счётчик «тюнер только что включили»: панель разворачивается сама
    // сразу после переключателя `HUD & 3D TUNER` в `DEV MENU`.
    var hudTunerExpandSignal by mutableIntStateOf(0)
    // [V44e] Режим `🎯 ВЫБОР`: тап по блоку HUD открывает только его параметры.
    val tunerPicker = TunerPickerState()
    // Раскрытая панель `ОПЕРАЦИИ` и счётчик операций для кнопки нижнего дока.
    var hudOpsExpanded by mutableStateOf(false)
    var hudOpsCount by mutableIntStateOf(0)

    var scale by mutableStateOf(MapScale.BASE)
    var selectedPlanetId by mutableStateOf(
        initialState.planets.firstOrNull { it.ownerId == initialState.player.id }?.id,
    )
    var selectedSystemId by mutableStateOf(
        initialState.planets.firstOrNull { it.ownerId == initialState.player.id }?.systemId
            ?: initialState.systems.firstOrNull()?.id,
    )
    var selectedSlotId by mutableStateOf<Int?>(null)
    // [V20-07] Плавный подлёт СИСТЕМА → БАЗА: планета, к которой летит камера,
    // видимость правой панели и токен подлёта для 3D-сферы.
    var approachPlanetId by mutableStateOf<String?>(null)
    // [V65h-1] Монотонный токен запроса подлёта: гарантирует, что отменённый
    // корутинный таймер `openBaseFor` никогда не вернёт БАЗУ после закрытия `[X]`.
    var approachRequestId by mutableIntStateOf(0)
    var basePanelVisible by mutableStateOf(false)
    var baseApproachToken by mutableIntStateOf(0)
    // [V27-01] Вход на БАЗУ из ГАЛАКТИКИ/ИМПЕРИИ: камера ставится сразу, без подлёта.
    var baseEntrySnap by mutableStateOf(false)
    var systemPullBackToken by mutableIntStateOf(0)
    // [A4] Жёсткий сброс камеры `СИСТЕМЫ` в центр звезды и дефолтный зум.
    var systemResetToken by mutableIntStateOf(0)
    // [V48] Уход с БАЗЫ: 2D-пины построек скрываются мгновенно, без призраков.
    var baseLeaving by mutableStateOf(false)
    // [V50] Шторку чужой планеты убираем ДО старта отлёта: пока она уезжает,
    // камера ещё смотрит на планету; `pendingRemoteExitId` держит фокус.
    var pendingRemoteExitId by mutableStateOf<String?>(null)
    // [V63i] Последняя планета в фокусе (включая чужие вроде UMBRA REACH),
    // чтобы при закрытии отлёт камеры шёл именно от неё, а не от стартовой колонии.
    var lastPullBackPlanetId by mutableStateOf<String?>(null)
    var remoteExitToken by mutableIntStateOf(0)
    // [V50] Камера ещё отлетает с планеты: ПРОЛОГ/ВАРП-МАЯК и ромбы не мигают.
    var planetDepartureActive by mutableStateOf(false)
    var planetDepartureToken by mutableIntStateOf(0)
    // [V48] Предыдущий масштаб: переход БАЗА -> СИСТЕМА идёт плавным отлётом,
    // а вход из ГАЛАКТИКИ сбрасывает камеру жёстко в обзор.
    var lastScaleForReset by mutableStateOf<MapScale?>(null)
    // [17a] Активная вкладка закреплённой панели БАЗЫ (Split-экран).
    var baseTab by mutableStateOf(BasePlanetTab.BUILDINGS)
    // [17a] Стартовая вкладка карточки своей колонии (0 переброска / 1 транспорт).
    var remoteStartTab by mutableIntStateOf(0)
    var selectedRemotePlanetId by mutableStateOf<String?>(null)
    var selectedAnomalyId by mutableStateOf<String?>(null)
    // Раскрытая пиратская цитадель в межзвёздном пространстве.
    var selectedCitadelId by mutableStateOf<String?>(null)
    var selectedMissionId by mutableStateOf<String?>(null)
    var selectedStationedFleetPlanetId by mutableStateOf<String?>(null)
    // Сводка «ПОКА ВАС НЕ БЫЛО» сначала только взводится: показываем её
    // позже, когда стейт игры и OTA-загрузка полностью готовы (HUD-05).
    var offlineSummaryArmed by mutableStateOf(game.offlineElapsedMs >= 5 * 60 * 1000L)
    var showOfflineSummary by mutableStateOf(false)
    var debugPlanetId by mutableStateOf<String?>(null)
    var debugBiomeOverride by mutableStateOf<Biome?>(null)
    var planetPanelOpen by mutableStateOf(false)
    var visorVisible by mutableStateOf(true)
    var showProfile by mutableStateOf(false)
    var showCosmetics by mutableStateOf(false)
    var showSettings by mutableStateOf(false)
    var showDebugLog by mutableStateOf(false)
    var showEmpireLog by mutableStateOf(false)
    var showAlliance by mutableStateOf(false)
    var showFleetTroops by mutableStateOf(false)
    var showContracts by mutableStateOf(false)
    var showTech by mutableStateOf(false)
    // [T5] Опциональный трекер 7-шагового пролога (чип в HUD + модальный слой).
    var showPrologue by mutableStateOf(false)
    // [UX-01] 2D-реестр слотов колонии (иконка-ключ в нижнем блоке БАЗЫ).
    var showBaseSlots by mutableStateOf(false)
    // [UX-02] Сводка колоний «Империя».
    var showEmpireOverview by mutableStateOf(false)
    // [V10-01] Подтверждение выхода по системной кнопке «Назад» на корневом уровне.
    var showExitConfirm by mutableStateOf(false)
    // [V9-18] Центрированный полноэкранный диалог переименования флагмана с орбиты (`flagshipKey` -> `initialName`).
    var orbitFlagshipRenameTarget by mutableStateOf<Pair<String, String>?>(null)
    // Быстрый вход в «ФЛОТ → ТРАНСПОРТ»: планета-цель из карточки колонии.
    var cargoRunTargetId by mutableStateOf<String?>(null)
    // [V24-04] Стартовая вкладка «ФЛОТ» из вкладки ФЛОТ на базе (1 — ТРАНСПОРТ).
    var fleetTabRequest by mutableStateOf<Int?>(null)
    // [V65h-2] Фокус `ФЛОТ → ФЛАГМАНЫ` на флагмане из карточки вылета аномалии.
    var fleetFlagshipFocusKey by mutableStateOf<String?>(null)
    // [V24-20] DEV-демо карты: только в памяти, реальный сейв не меняется.
    var galaxyDemoEnabled by mutableStateOf(false)
    // Короткое сообщение вместо ошибки (например, блок входа в демо-систему).
    var notice by mutableStateOf<String?>(null)
    // План загрузки «Флот и десант» по планетам: общий для раздела
    // и для окна отправки миссии с этой планеты-источника, чтобы десант
    // не приходилось набирать заново.
    var troopPlans by mutableStateOf<Map<String, Map<TroopType, Int>>>(emptyMap())
    // Выбранный флагман по планетам: общий выбор для обоих окон состава.
    var flagshipPlans by mutableStateOf<Map<String, ShipType>>(emptyMap())
    var allianceNameInput by mutableStateOf("")
    var allianceTagInput by mutableStateOf("")
    var allianceMessageInput by mutableStateOf("")
    var seenEmpireEventIds by mutableStateOf(emptySet<String>())
    var showAdminPanel by mutableStateOf(false)
    var activeReplay by mutableStateOf<BattleReplay?>(null)
    var battleSummaryReport by mutableStateOf<BattleReport?>(null)
    // Отчёт ждёт закрытия активной модалки/шторки, не всплывая поверх действия игрока.
    var pendingBattleSummary by mutableStateOf<BattleReport?>(null)
    var battleBannerReport by mutableStateOf<BattleReport?>(null)
    // [V63g] Оставшееся видимое время жизни плашки боя (мс): не сгорает, пока открыта модалка.
    var battleBannerRemainingMs by mutableLongStateOf(0L)
    var dismissedMissionIds by mutableStateOf(emptySet<String>())
    var dismissedReportIds by dismissedReportIdsState
    val seenReportIds: MutableSet<String> = initialState.battleReports.map { it.battleId }.toMutableSet()
    val loggedEventIds: MutableSet<String> = mutableSetOf()
    var eventToastPrimed by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    // Все таймеры миссий и строек живут в серверных метках, поэтому HUD обязан
    // считать время по часам сервера. После ускорения симуляции serverTimestamp
    // законно опережает реальные часы, и системные часы давали таймеры на часы вперёд.
    var lastStateWallMs by mutableLongStateOf(System.currentTimeMillis())
    val seenRaidIds: MutableSet<String> = mutableSetOf()

    // [HUD v2.1] Экран «Галактика»: фильтры слоёв и мостик к жестам карты
    // (`ДОМ`, поиск, закладки) живут в HUD, а рисует их по-прежнему карта.
    val galaxyMapActions = GalaxyMapActions()
    // [V47] «Галактика» — три взаимоисключающие вкладки слоёв.
    var galaxyShowCosmos by mutableStateOf(true)
    var galaxyShowAlliances by mutableStateOf(false)
    var galaxyShowActivity by mutableStateOf(false)
    // [A1-fix] Сплэш/проверка обновлений: плавающий тюнер на это время скрыт.
    var splashVisible by mutableStateOf(true)

    // Снимок последнего кадра для колбэков и экшенов (без лишних рекомпозиций).
    private var currentState: GameState = initialState
    private var currentOwnedPlanetIds: Set<String> = emptySet()
    private var currentOwnPlanet: Planet? = null
    private var currentDrawerOpen: Boolean = false

    fun syncFrame(
        state: GameState,
        ownedPlanetIds: Set<String>,
        ownPlanet: Planet?,
        drawerOpen: Boolean,
    ) {
        currentState = state
        currentOwnedPlanetIds = ownedPlanetIds
        currentOwnPlanet = ownPlanet
        currentDrawerOpen = drawerOpen
    }

    val updateHudTuner: (HudTunerConfig) -> Unit = { next ->
        hudTunerConfig = next
        HudTunerPrefs.save(context, next)
    }

    val toggleHudTuner: (Boolean) -> Unit = { enabled ->
        hudTunerEnabled = enabled
        HudTunerPrefs.saveEnabled(context, enabled)
    }

    val toggleHudChrome: (Boolean) -> Unit = { enabled ->
        hudChromeV41 = enabled
        HudChromePrefs.save(context, enabled)
    }

    // [V41a/V67c] Стабильный обработчик скорости для верхнего бара.
    val cycleSimulationSpeed: () -> Unit = {
        val nextScale = SimulationSpeed.nextScale(game.state.value.timeScale)
        val transport = game as? LocalServerTransport
        scope.launch {
            runCatching {
                transport?.submitCommand(SetSimulationSpeedCommand(scale = nextScale))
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
        val target = currentState.planet(planetId) ?: return
        // [V38-03] БАЗА уже открыта на этой колонии: повторный тап по сфере или
        // вход из списка не трогает камеру. Раньше `snapToBase` ставил кадр
        // прыжком, и планета с маркерами слотов дёргалась.
        if (scale == MapScale.BASE && selectedSystemId == target.systemId && currentOwnPlanet?.id == target.id) {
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
        val isOwnColony = planet.id in currentOwnedPlanetIds ||
            currentState.planet(planet.id)?.ownerId == currentState.player.id
        if (isOwnColony) {
            openBaseFor(planet.id)
        } else {
            // [V50] Тап по уже открытой планете не сбрасывает фокус и шторку.
            if (currentDrawerOpen && scale == MapScale.SYSTEM && selectedRemotePlanetId == planet.id) return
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

    fun markBattleReportDismissed(battleId: String, clearBanner: Boolean = true) {
        seenReportIds += battleId
        if (battleId !in dismissedReportIds) dismissedReportIds = dismissedReportIds + battleId
        if (clearBanner && battleBannerReport?.battleId == battleId) {
            battleBannerReport = null
            battleBannerRemainingMs = 0L
        }
    }

    fun closeFleetTroopsModal() {
        showFleetTroops = false
        cargoRunTargetId = null
        fleetTabRequest = null
        fleetFlagshipFocusKey = null
    }

    /** [V24-08] Единая лестница системной кнопки «Назад». Возвращает `true`, если обработано. */
    fun dismissTopLayer(): Boolean {
        // 1) Любой диалог / модалка — закрыть верхний слой.
        if (showExitConfirm) { showExitConfirm = false; return true }
        if (activeReplay != null) {
            activeReplay?.let { markBattleReportDismissed(it.report.battleId) }
            activeReplay = null
            battleSummaryReport = null
            pendingBattleSummary = null
            return true
        }
        if (battleSummaryReport != null) {
            battleSummaryReport?.let { markBattleReportDismissed(it.battleId) }
            battleSummaryReport = null
            return true
        }
        if (showAdminPanel) { showAdminPanel = false; return true }
        // Профиль нового мира закрыть нельзя: без него игра не начинается.
        if (!currentState.profileInitialized) return true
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
        // [V71a] Развёрнутая панель «ОПЕРАЦИИ» закрывается по «Назад» до диалога выхода.
        if (hudOpsExpanded) { hudOpsExpanded = false; return true }
        // 2) Шторка действий или фокус объекта.
        // [A4] Закрытие панели в `СИСТЕМЕ` возвращает камеру в центр звезды.
        if (currentDrawerOpen) {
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

    fun focusMissionFromOps(missionId: String) {
        val mission = currentState.fleets.firstOrNull { it.missionId == missionId } ?: return
        val missionSystemId = when {
            mission.targetAnomalyId != null -> currentState.anomaly(mission.targetAnomalyId)?.systemId
            mission.status == MissionStatus.RETURNING -> currentState.planet(mission.originPlanetId)?.systemId
            else -> mission.targetPlanetId?.let { currentState.planet(it)?.systemId }
                ?: currentState.planet(mission.originPlanetId)?.systemId
        }
        hudOpsExpanded = false
        clearSelection()
        approachPlanetId = null
        baseLeaving = false
        if (missionSystemId != null) selectedSystemId = missionSystemId
        if (scale != MapScale.SYSTEM) scale = MapScale.SYSTEM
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
}

@Composable
internal fun rememberVoidAlliancesAppState(
    game: GameApiService,
    initialState: GameState,
): VoidAlliancesAppState {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val appHaptics = LocalHapticFeedback.current
    val dismissedReportIdsState = rememberSaveable { mutableStateOf(emptyList<String>()) }
    return remember(game, scope, context, appHaptics) {
        VoidAlliancesAppState(
            game = game,
            scope = scope,
            context = context,
            appHaptics = appHaptics,
            initialState = initialState,
            dismissedReportIdsState = dismissedReportIdsState,
        )
    }
}
