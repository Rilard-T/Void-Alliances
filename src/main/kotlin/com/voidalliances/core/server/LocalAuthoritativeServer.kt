package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.economy.DailyContracts
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FleetPreset
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.LaunchFleetsRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.offline.OfflineProgress
import com.voidalliances.core.tutorial.Prologue
import com.voidalliances.core.tutorial.PrologueStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * Локальная имитация авторитарного сервера.
 *
 * Принципы, которые важно сохранить при переносе на настоящий бэкенд:
 *  1. Клиент не мутирует состояние — только вызывает команды.
 *  2. Любая команда сначала «догоняет» время: начисляет ресурсы, завершает
 *     стройки, очереди производства, миссии и бои, и только потом валидирует действие.
 *  3. Все таймеры и деньги проверяются здесь; UI-слой не является источником истины.
 *  4. Косметика списывает только stellarCredits и никогда не меняет статы.
 *  5. Бой считает [CombatEngine] — тот же движок, что и на клиенте для превью,
 *     поэтому исход и реплей обязаны совпасть при одинаковом seed.
 *
 * Класс выступает тонким фасадом-диспетчером над доменными обработчиками
 * (`AdminQaHandler`, `ProfileAndAllianceHandler`, `BuildingAndQueueHandler`,
 * `EconomyAndLogisticsHandler`, `FleetAndMissionHandler`, `CombatAndRaidHandler`)
 * и детерминированным движком тика (`ServerTickResolver`, `MissionResolutionResolver`).
 *
 * @param storageFile файл сохранения; `null` — чисто in-memory режим (тесты).
 * @param clock источник UTC-времени в мс; подменяется в тестах для детерминизма.
 * @param json JSON-формат с поддержкой структурных ключей (Map<ShipType, Int>).
 * @param seed стартовое состояние, если файла сохранения ещё нет.
 * @param missionIdFactory генератор id миссий (подменяется в тестах при необходимости).
 * @param orderIdFactory генератор id заказов производства.
 * @param combatEngine боевой движок; в тестах можно подменить, но по умолчанию
 *   используется детерминированный [CombatEngine].
 */
class LocalAuthoritativeServer(
    private val storageFile: File? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val json: Json = LocalAuthoritativeServer.DEFAULT_JSON,
    seed: GameState = GameStateSeed.newGame(clock()),
    private val missionIdFactory: () -> String = { "mission_${UUID.randomUUID()}" },
    private val orderIdFactory: () -> String = { "order_${UUID.randomUUID()}" },
    private val combatEngine: CombatEngine = CombatEngine(),
    balanceConfig: BalanceConfig = BalanceConfig.default()
) : GameApiService {

    /**
     * Живой конфиг баланса: DEV-консоль применяет JSON без перезапуска матча
     * ([applyBalance]), сбрасывает к дефолту ([resetBalance]) и экспортирует
     * текущие значения ([exportBalance]).
     */
    @Volatile
    private var balanceConfig: BalanceConfig = balanceConfig.sanitized()

    /**
     * Монотонные детерминированные счётчики ID событий журнала (`evt_<N>`) и
     * игровых сущностей (`anomaly_*`, `alliance_*`, `msg_*`). Инициализируются
     * в `init` после `loadOrSeed` и при `resetSession`, чтобы исключить коллизии
     * после перезагрузки сейва и гарантировать воспроизводимость от `seed`.
     */
    private val eventSequence = AtomicLong(0L)
    private val entitySequence = AtomicLong(0L)

    private fun nextEventId(): String = "evt_${eventSequence.incrementAndGet()}"

    private fun nextEntityId(prefix: String): String = "${prefix}_${entitySequence.incrementAndGet()}"

    private fun seedIdSequences(state: GameState) {
        val maxEventSeq = state.empireEvents.maxOfOrNull { event ->
            event.id.removePrefix("evt_").takeIf { it != event.id }?.toLongOrNull() ?: 0L
        } ?: 0L
        eventSequence.set(maxOf(maxEventSeq, state.empireEvents.size.toLong()))

        val maxAnomalySeq = state.anomalies.maxOfOrNull { trailingNumericId(it.id) } ?: 0L
        val maxAllianceSeq = state.alliances.maxOfOrNull { trailingNumericId(it.id) } ?: 0L
        val maxMessageSeq = state.alliances.flatMap { it.messages }.maxOfOrNull { trailingNumericId(it.id) } ?: 0L
        val existingEntityCount = state.anomalies.size.toLong() +
            state.alliances.size.toLong() +
            state.alliances.sumOf { it.messages.size.toLong() }
        entitySequence.set(maxOf(maxAnomalySeq, maxAllianceSeq, maxMessageSeq, existingEntityCount))
    }

    private fun trailingNumericId(id: String): Long =
        id.substringAfterLast('_', missingDelimiterValue = "").toLongOrNull() ?: 0L

    // Единый контекст и доменные обработчики: создаются до init-блока, так как
    // офлайн-догон вызывает `tickResolver` и `profileAndAllianceHandler.applyPrologue`.
    private val serverContext = ServerContext(
        clock = clock,
        seed = seed,
        balance = { this.balanceConfig },
        updateBalance = ::setLiveBalanceConfig,
        orderId = orderIdFactory,
        missionId = missionIdFactory,
        eventId = { this.nextEventId() },
        entityId = { prefix -> this.nextEntityId(prefix) },
        advance = { state, realNow, extraElapsedMs ->
            advance(state, realNow, extraElapsedMs)
        },
    ) { resetRaidSession, onPreAdvance, block ->
        mutate(resetRaidSession = resetRaidSession, onPreAdvance = onPreAdvance, block = block)
    }
    private val adminQaHandler = AdminQaHandler(serverContext)
    private val profileAndAllianceHandler = ProfileAndAllianceHandler(serverContext)
    private val buildingAndQueueHandler = BuildingAndQueueHandler(serverContext)
    private val economyAndLogisticsHandler = EconomyAndLogisticsHandler(serverContext)
    private val fleetAndMissionHandler = FleetAndMissionHandler(serverContext)
    private val combatAndRaidHandler = CombatAndRaidHandler(serverContext)
    private val tickResolver = ServerTickResolver(
        balance = { this.balanceConfig },
        combatEngine = combatEngine,
        eventId = { this.nextEventId() },
        entityId = { prefix -> this.nextEntityId(prefix) },
        launchFleet = fleetAndMissionHandler::launchFleetLocked,
        maybePirateRaid = combatAndRaidHandler::maybePirateRaid,
        applyPrologue = profileAndAllianceHandler::applyPrologue,
    )

    /** Точка записи живого конфига баланса (вызывается из [AdminQaHandler]). */
    private fun setLiveBalanceConfig(value: BalanceConfig) {
        balanceConfig = value
    }

    /** Множитель скорости игрового времени (1x, 5x, 20x, 60x для отладки). */
    @Volatile
    var timeScale: Double = 1.0
        set(value) {
            field = value.coerceAtLeast(0.1)
        }

    /** Алиасы для совместимости с возможными именами в тестах/клиенте. */
    var timeMultiplier: Double
        get() = timeScale
        set(value) { timeScale = value }
    var speedMultiplier: Double
        get() = timeScale
        set(value) { timeScale = value }
    var simulationSpeed: Double
        get() = timeScale
        set(value) { timeScale = value }

    private val mutex = Mutex()

    /**
     * Реальное время предыдущего вызова [advance]. Дельту считаем от него, а не
     * от `serverTimestamp`: при ускорении игровое время уходит вперёд реальных
     * часов, и сравнение с ним замораживало бы симуляцию после перезапуска.
     */
    @Volatile
    private var lastRealNow: Long = 0L

    /** [V67d] Реальное время последней записи JSON на диск и флаг несохранённого ресурсного тика. */
    @Volatile
    private var lastPersistedRealMs: Long = 0L

    @Volatile
    private var hasUnpersistedTickState: Boolean = false

    @Volatile
    override var offlineElapsedMs: Long = 0L
        private set

    private val _authoritativeState: MutableStateFlow<GameState>
    private val _state: MutableStateFlow<GameState>
    override lateinit var state: StateFlow<GameState>

    init {
        val initial = loadOrSeed(storageFile, json, seed, this.balanceConfig)
        seedIdSequences(initial)
        val start = clock()
        val offlineElapsed = (start - initial.serverTimestamp).coerceAtLeast(0L)
        // Сразу догоняем время чанками из BalanceConfig: `advance` ограничивает dt,
        // поэтому 8 часов офлайна нельзя провернуть одним вызовом.
        val chunkMs = this.balanceConfig.offline.chunkMs
        val catchUpEnd = start.coerceAtMost(initial.serverTimestamp + this.balanceConfig.offline.maxCatchUpMs)
        lastRealNow = initial.serverTimestamp
        val chunks = OfflineProgress.chunks(initial.serverTimestamp, catchUpEnd, chunkMs)
        var fresh = initial
        chunks.forEach { chunk -> fresh = advance(fresh, chunk.toMs, aiEmpirePaused = true) }
        if (chunks.isEmpty()) fresh = advance(initial, start)
        // [V65g] После суточного офлайн-капа всегда синхронизируем часы состояния
        // с реальным `start` (`nowMs`): хвост 31.5 ч не остаётся в прошлом, и
        // повторный вход не запускает ещё один 24-часовой догон/дюп наград.
        fresh = tickResolver.alignClockAfterOffline(fresh, start)
        // [V69a] Офлайн-расчёт ИИ-мира: <= 2 раунда роста, <= 1 захват, 0 AI-налётов, отмена pending.
        fresh = tickResolver.settleOfflineAi(fresh, start)
        val ensuredDaily = DailyContracts.ensureCurrentDay(fresh, start, this.balanceConfig)
        if (ensuredDaily !== fresh.dailyContractBoard) {
            fresh = fresh.copy(dailyContractBoard = ensuredDaily)
        }
        lastRealNow = start
        offlineElapsedMs = offlineElapsed
        val caughtUpMs = (catchUpEnd - initial.serverTimestamp).coerceAtLeast(0L)
        fresh = tickResolver.applyOfflineSummary(
            initial = initial,
            fresh = fresh,
            start = start,
            offlineElapsed = offlineElapsed,
            chunksCount = chunks.size,
            caughtUpMs = caughtUpMs,
        )
        _authoritativeState = MutableStateFlow(fresh)
        _state = MutableStateFlow(clientState(fresh, this.balanceConfig, timeScale))
        state = _state.asStateFlow()
        persist(storageFile, json, fresh)
        lastPersistedRealMs = start
        hasUnpersistedTickState = false
    }

    // ---------------------------------------------------------------------------------------------
    // Состояние, сессия и фоновый тик
    // ---------------------------------------------------------------------------------------------

    // Опрос состояния не считается действием игрока: счётчик налётов продолжает
    // копиться, пока идёт офлайн-догон, и сбрасывается только на действия.
    // [V67d] Чтение/фоновый тик не пишет JSON на диск каждые 500–1000 мс вхолостую.
    override suspend fun getPlayerState(): GameState =
        mutate(resetRaidSession = false, isPlayerMutation = false) { current, _ -> current }

    /**
     * [V67d] Принудительно сбрасывает на диск отложенный ресурсный тик
     * (вызывается из жизненного цикла приложения при `onPause`/`onStop`).
     */
    suspend fun flushPersist() = mutex.withLock {
        if (!hasUnpersistedTickState) return@withLock
        val current = _authoritativeState.value
        withContext(Dispatchers.IO) { persist(storageFile, json, current) }
        lastPersistedRealMs = clock()
        hasUnpersistedTickState = false
    }

    /** Полный сброс тестовой сессии к чистому старту (без перезапуска приложения). */
    override suspend fun resetSession(): GameState = mutex.withLock {
        val now = clock()
        val seed = GameStateSeed.newGame(now)
        seedIdSequences(seed)
        val advanced = advance(seed, now)
        val fresh = advanced.copy(
            dailyContractBoard = DailyContracts.ensureCurrentDay(advanced, advanced.serverTimestamp, balanceConfig)
        )
        lastRealNow = now
        offlineElapsedMs = 0L
        timeScale = 1.0
        _authoritativeState.value = fresh
        val freshClient = clientState(fresh, balanceConfig, timeScale)
        _state.value = freshClient
        withContext(Dispatchers.IO) { persist(storageFile, json, fresh) }
        lastPersistedRealMs = now
        hasUnpersistedTickState = false
        freshClient
    }

    /**
     * Запускает фоновый тик (в Android — из ViewModel scope).
     * Раз в [intervalMs] сервер догоняет время и публикует новый снимок в [state],
     * чтобы таймеры и добыча обновлялись без действий игрока.
     */
    fun startAutoTick(scope: CoroutineScope, intervalMs: Long = 1_000L) {
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(intervalMs)
                getPlayerState()
            }
        }
    }

    /** Текущие параметры баланса (только чтение, для UI). */
    fun balance(): BalanceConfig = balanceConfig

    // ---------------------------------------------------------------------------------------------
    // Постройки и очереди производства (BuildingAndQueueHandler)
    // ---------------------------------------------------------------------------------------------

    override suspend fun startUpgrade(
        planetId: String,
        slotId: Int,
        buildingType: BuildingType
    ): GameState = buildingAndQueueHandler.startUpgrade(planetId, slotId, buildingType)

    override suspend fun demolishBuilding(planetId: String, slotId: Int): GameState =
        buildingAndQueueHandler.demolishBuilding(planetId, slotId)

    override suspend fun repairBuilding(planetId: String, slotId: Int): GameState =
        buildingAndQueueHandler.repairBuilding(planetId, slotId)

    override suspend fun repairAllBuildings(planetId: String): GameState =
        buildingAndQueueHandler.repairAllBuildings(planetId)

    override suspend fun speedUpWithCores(planetId: String, slotId: Int): GameState =
        buildingAndQueueHandler.speedUpWithCores(planetId, slotId)

    override suspend fun buildShips(
        planetId: String,
        shipType: ShipType,
        count: Int
    ): GameState = buildingAndQueueHandler.buildShips(planetId, shipType, count)

    override suspend fun buildTroops(
        planetId: String,
        troopType: TroopType,
        count: Int
    ): GameState = buildingAndQueueHandler.buildTroops(planetId, troopType, count)

    override suspend fun buildOrbitalDefense(
        planetId: String,
        count: Int
    ): GameState = buildingAndQueueHandler.buildOrbitalDefense(planetId, count)

    override suspend fun speedUpOrbitalDefenseBuild(planetId: String, orderId: String): GameState =
        buildingAndQueueHandler.speedUpOrbitalDefenseBuild(planetId, orderId)

    override suspend fun speedUpShipBuild(planetId: String, orderId: String): GameState =
        buildingAndQueueHandler.speedUpShipBuild(planetId, orderId)

    override suspend fun speedUpTroopBuild(planetId: String, orderId: String): GameState =
        buildingAndQueueHandler.speedUpTroopBuild(planetId, orderId)

    // ---------------------------------------------------------------------------------------------
    // Флоты, миссии, ангары и флагманы (FleetAndMissionHandler)
    // ---------------------------------------------------------------------------------------------

    override suspend fun launchFleet(request: LaunchFleetRequest): GameState =
        fleetAndMissionHandler.launchFleet(request)

    override suspend fun collectMission(missionId: String): GameState =
        fleetAndMissionHandler.collectMission(missionId)

    override suspend fun cancelMission(missionId: String): GameState =
        fleetAndMissionHandler.cancelMission(missionId)

    override suspend fun abortMission(missionId: String): GameState =
        fleetAndMissionHandler.abortMission(missionId)

    override suspend fun renameFlagship(name: String): GameState =
        fleetAndMissionHandler.renameFlagship(name)

    /** Переименование конкретного флагмана по ключу [FlagshipNames.key]. */
    override suspend fun renameFlagship(flagshipId: String, name: String): GameState =
        fleetAndMissionHandler.renameFlagship(flagshipId, name)

    /** [V71b] Переключатель «Избегать боя» для конкретного флагмана. */
    override suspend fun setFlagshipAvoidCombat(flagshipId: String, avoidCombat: Boolean): GameState =
        fleetAndMissionHandler.setFlagshipAvoidCombat(flagshipId, avoidCombat)

    override suspend fun saveFlagshipTemplate(
        name: String,
        troops: Map<TroopType, Int>,
        escorts: Map<ShipType, Int>,
    ): GameState = fleetAndMissionHandler.saveFlagshipTemplate(name, troops, escorts)

    override suspend fun renameFlagshipTemplate(templateId: String, name: String): GameState =
        fleetAndMissionHandler.renameFlagshipTemplate(templateId, name)

    override suspend fun deleteFlagshipTemplate(templateId: String): GameState =
        fleetAndMissionHandler.deleteFlagshipTemplate(templateId)

    override suspend fun applyFlagshipTemplate(
        templateId: String,
        planetId: String,
        flagship: ShipType,
    ): GameState = fleetAndMissionHandler.applyFlagshipTemplate(templateId, planetId, flagship)

    override suspend fun raidAnomaly(request: RaidAnomalyRequest): GameState =
        fleetAndMissionHandler.raidAnomaly(request)

    override suspend fun loadFlagship(
        planetId: String,
        flagship: ShipType,
        escorts: Map<ShipType, Int>
    ): GameState = fleetAndMissionHandler.loadFlagship(planetId, flagship, escorts)

    override suspend fun transferFlagshipEscort(
        planetId: String,
        flagship: ShipType,
        ship: ShipType,
        delta: Int
    ): GameState = fleetAndMissionHandler.transferFlagshipEscort(planetId, flagship, ship, delta)

    override suspend fun unloadFlagship(planetId: String, flagship: ShipType): GameState =
        fleetAndMissionHandler.unloadFlagship(planetId, flagship)

    override suspend fun upgradeFlagship(planetId: String, flagship: ShipType): GameState =
        fleetAndMissionHandler.upgradeFlagship(planetId, flagship)

    override suspend fun repairFlagship(planetId: String, flagship: ShipType): GameState =
        fleetAndMissionHandler.repairFlagship(planetId, flagship)

    override suspend fun speedUpFlagshipRepair(planetId: String, flagship: ShipType): GameState =
        fleetAndMissionHandler.speedUpFlagshipRepair(planetId, flagship)

    override suspend fun saveFleetPreset(preset: FleetPreset): GameState =
        fleetAndMissionHandler.saveFleetPreset(preset)

    override suspend fun deleteFleetPreset(presetId: String): GameState =
        fleetAndMissionHandler.deleteFleetPreset(presetId)

    override suspend fun launchFleets(request: LaunchFleetsRequest): GameState =
        fleetAndMissionHandler.launchFleets(request)

    // ---------------------------------------------------------------------------------------------
    // Налёты, щит новичка и пиратские цитадели (CombatAndRaidHandler)
    // ---------------------------------------------------------------------------------------------

    override suspend fun pirateRaid(planetId: String?): GameState =
        combatAndRaidHandler.pirateRaid(planetId)

    override suspend fun setRookieShieldEnabled(enabled: Boolean): GameState =
        combatAndRaidHandler.setRookieShieldEnabled(enabled)

    override suspend fun scanDeepSpace(planetId: String): GameState =
        combatAndRaidHandler.scanDeepSpace(planetId)

    override suspend fun attackPirateCitadel(
        originPlanetId: String,
        citadelId: String,
        ships: Map<ShipType, Int>,
        troops: Map<TroopType, Int>
    ): GameState = combatAndRaidHandler.attackPirateCitadel(originPlanetId, citadelId, ships, troops)

    // ---------------------------------------------------------------------------------------------
    // Профиль, альянсы и пролог (ProfileAndAllianceHandler)
    // ---------------------------------------------------------------------------------------------

    override suspend fun initializeProfile(nickname: String, faction: Faction): GameState =
        profileAndAllianceHandler.initializeProfile(nickname, faction)

    override suspend fun createAlliance(name: String, tag: String): GameState =
        profileAndAllianceHandler.createAlliance(name, tag)

    override suspend fun joinAlliance(allianceId: String): GameState =
        profileAndAllianceHandler.joinAlliance(allianceId)

    override suspend fun leaveAlliance(): GameState =
        profileAndAllianceHandler.leaveAlliance()

    override suspend fun sendAllianceMessage(text: String): GameState =
        profileAndAllianceHandler.sendAllianceMessage(text)

    override suspend fun acceptAllianceApplication(applicationId: String): GameState =
        profileAndAllianceHandler.acceptAllianceApplication(applicationId)

    override suspend fun rejectAllianceApplication(applicationId: String): GameState =
        profileAndAllianceHandler.rejectAllianceApplication(applicationId)

    override suspend fun markPrologueStep(step: PrologueStep): GameState =
        profileAndAllianceHandler.markPrologueStep(step)

    override suspend fun dismissPrologue(): GameState =
        profileAndAllianceHandler.dismissPrologue()

    override suspend fun claimPrologueReward(stepId: String): GameState =
        profileAndAllianceHandler.claimPrologueReward(stepId)

    override suspend fun setAllianceDiplomacy(targetPlayerId: String, status: DiplomaticStatus): GameState =
        profileAndAllianceHandler.setAllianceDiplomacy(targetPlayerId, status)

    // ---------------------------------------------------------------------------------------------
    // Экономика, логистика, контракты, технологии и косметика (EconomyAndLogisticsHandler)
    // ---------------------------------------------------------------------------------------------

    override suspend fun createCargoAutoRoute(
        fromPlanetId: String,
        toPlanetId: String,
        metalAmount: Double,
        gasAmount: Double,
        crystalsAmount: Double,
        keepReserveMetal: Double,
        keepReserveGas: Double,
        keepReserveCrystals: Double,
    ): GameState = economyAndLogisticsHandler.createCargoAutoRoute(
        fromPlanetId,
        toPlanetId,
        metalAmount,
        gasAmount,
        crystalsAmount,
        keepReserveMetal,
        keepReserveGas,
        keepReserveCrystals
    )

    override suspend fun createBidirectionalCargoAutoRoute(
        fromPlanetId: String,
        toPlanetId: String,
        metalAmount: Double,
        gasAmount: Double,
        crystalsAmount: Double,
        keepReserveMetal: Double,
        keepReserveGas: Double,
        keepReserveCrystals: Double,
        returnMetalAmount: Double,
        returnGasAmount: Double,
        returnCrystalAmount: Double,
        reservePercent: Int
    ): GameState = economyAndLogisticsHandler.createBidirectionalCargoAutoRoute(
        fromPlanetId = fromPlanetId,
        toPlanetId = toPlanetId,
        metalAmount = metalAmount,
        gasAmount = gasAmount,
        crystalsAmount = crystalsAmount,
        keepReserveMetal = keepReserveMetal,
        keepReserveGas = keepReserveGas,
        keepReserveCrystals = keepReserveCrystals,
        returnMetalAmount = returnMetalAmount,
        returnGasAmount = returnGasAmount,
        returnCrystalAmount = returnCrystalAmount,
        reservePercent = reservePercent
    )

    override suspend fun toggleCargoAutoRoute(routeId: String, enabled: Boolean): GameState =
        economyAndLogisticsHandler.toggleCargoAutoRoute(routeId, enabled)

    override suspend fun deleteCargoAutoRoute(routeId: String): GameState =
        economyAndLogisticsHandler.deleteCargoAutoRoute(routeId)

    override suspend fun equipCosmetic(itemId: String): GameState =
        economyAndLogisticsHandler.equipCosmetic(itemId)

    override suspend fun scanForEvent(systemId: String): GameState =
        economyAndLogisticsHandler.scanForEvent(systemId)

    override suspend fun buildWarpBeacon(planetId: String): GameState =
        economyAndLogisticsHandler.buildWarpBeacon(planetId)

    override suspend fun repairWarpBeacon(planetId: String): GameState =
        economyAndLogisticsHandler.repairWarpBeacon(planetId)

    override suspend fun acceptContract(contractId: String, planetId: String): GameState =
        economyAndLogisticsHandler.acceptContract(contractId, planetId)

    override suspend fun deliverContract(contractId: String, planetId: String): GameState =
        economyAndLogisticsHandler.deliverContract(contractId, planetId)

    override suspend fun declineContract(contractId: String): GameState =
        economyAndLogisticsHandler.declineContract(contractId)

    override suspend fun replaceContract(contractId: String): GameState =
        economyAndLogisticsHandler.replaceContract(contractId)

    override suspend fun speedUpContractRefresh(): GameState =
        economyAndLogisticsHandler.speedUpContractRefresh()

    override suspend fun claimDailyTask(taskId: String, targetPlanetId: String): GameState =
        economyAndLogisticsHandler.claimDailyTask(taskId, targetPlanetId)

    override suspend fun claimDailySeriesBonus(targetPlanetId: String): GameState =
        economyAndLogisticsHandler.claimDailySeriesBonus(targetPlanetId)

    override suspend fun startResearch(techId: String, planetId: String?): GameState =
        economyAndLogisticsHandler.startResearch(techId, planetId)

    override suspend fun cancelResearch(): GameState =
        economyAndLogisticsHandler.cancelResearch()

    override suspend fun speedUpResearch(): GameState =
        economyAndLogisticsHandler.speedUpResearch()

    // ---------------------------------------------------------------------------------------------
    // Отладочные/админ-команды и живой баланс (AdminQaHandler)
    // ---------------------------------------------------------------------------------------------

    /** Добавить базовые ресурсы с капом. planetId=null — всем планетам игрока. */
    suspend fun adminAddResources(
        planetId: String?,
        metal: Double,
        gas: Double,
        crystals: Double,
        cap: Double
    ): GameState = adminQaHandler.adminAddResources(planetId, metal, gas, crystals, cap)

    /** Добавить редкую валюту игроку. */
    suspend fun adminAddRareCurrency(
        stellarCredits: Long,
        voidCores: Long
    ): GameState = adminQaHandler.adminAddRareCurrency(stellarCredits, voidCores)

    /** Спавнит PvE-событие в выбранной системе (по умолчанию — в системе игрока). */
    suspend fun adminSpawnAnomaly(
        systemId: String? = null,
        anomalyType: AnomalyType? = null
    ): GameState = adminQaHandler.adminSpawnAnomaly(systemId, anomalyType)

    /** Применить JSON-пресет баланса на живом сервере (без перезапуска матча). */
    override suspend fun applyBalance(json: String): GameState =
        adminQaHandler.applyBalance(json)

    /** Сбросить баланс к дефолтным значениям. */
    override suspend fun resetBalance(): GameState =
        adminQaHandler.resetBalance()

    /** Текущий баланс как JSON (для экспорта из DEV-консоли). */
    override fun exportBalance(): String = adminQaHandler.exportBalance()

    /** Изменить активные таймеры (deltaMs может быть отрицательным; reset=true завершает таймеры). */
    suspend fun adminAdjustTimers(
        planetId: String?,
        deltaMs: Long,
        reset: Boolean
    ): GameState = adminQaHandler.adminAdjustTimers(planetId, deltaMs, reset)

    /** QA-пресет «Мидгейм» (только DEV MENU). */
    suspend fun adminApplyQaMidgamePreset(
        planetId: String? = null
    ): GameState = adminQaHandler.adminApplyQaMidgamePreset(planetId)

    /** Запланировать пиратский налёт на выбранную планету (только dev/admin). */
    suspend fun adminTriggerRaid(
        planetId: String? = null,
        arrivalDelayMs: Long = 30_000L
    ): GameState = adminQaHandler.adminTriggerRaid(planetId, arrivalDelayMs)

    // ---------------------------------------------------------------------------------------------
    // Ядро времени и сериализованных мутаций
    // ---------------------------------------------------------------------------------------------

    private fun advance(
        state: GameState,
        realNow: Long,
        extraElapsedMs: Long = 0L,
        aiEmpirePaused: Boolean = false
    ): GameState {
        val scale = timeScale.coerceAtLeast(0.1)
        val previousRealNow = lastRealNow
        lastRealNow = realNow
        val realDelta = (realNow - previousRealNow).coerceIn(0L, balanceConfig.offline.chunkMs)
        if (realDelta <= 0L && extraElapsedMs <= 0L) return state
        val now = state.serverTimestamp + (realDelta.toDouble() * scale).toLong() +
            (extraElapsedMs * scale).toLong()
        if (now <= state.serverTimestamp) return state
        return tickResolver.advance(state = state, now = now, scale = scale, aiEmpirePaused = aiEmpirePaused)
    }

    /**
     * Выполняет команду под Mutex, предварительно догоняя время.
     * Возвращает новый снимок и сохраняет его в StateFlow + JSON.
     *
     * [V67d] Реальные команды игрока (`isPlayerMutation = true`) и любые
     * значимые изменения мира (завершение строек, очередей, миссий, боёв,
     * налётов, аномалий, исследований, контрактов, пролога) пишутся на диск
     * немедленно. Чисто ресурсные фоновые тики (`getPlayerState`) троттлятся
     * интервалом [RESOURCE_TICK_PERSIST_INTERVAL_MS] и сбрасываются через
     * [flushPersist] при паузе/сворачивании приложения.
     */
    private suspend fun mutate(
        /** Сбрасывать ли счётчик налётов офлайн-сессии (игрок снова действует). */
        resetRaidSession: Boolean = true,
        isPlayerMutation: Boolean = true,
        onPreAdvance: ((GameState) -> Unit)? = null,
        block: (GameState, Long) -> GameState
    ): GameState = mutex.withLock {
        val prev = _authoritativeState.value
        val realNow = clock()
        onPreAdvance?.invoke(prev)
        val advanced = advance(prev, realNow)
        // Завершённые ремонты флагманов снимаются лениво и детерминированно:
        // отметка повреждения не остаётся висеть после окончания таймера.
        val sweptPlayer = FlagshipConditions.swept(advanced.player, advanced.serverTimestamp)
        val swept = if (sweptPlayer === advanced.player) advanced else advanced.copy(player = sweptPlayer)
        val ensuredDaily = DailyContracts.ensureCurrentDay(swept, swept.serverTimestamp, balanceConfig)
        val current = if (ensuredDaily === swept.dailyContractBoard) swept else swept.copy(dailyContractBoard = ensuredDaily)
        // Команды получают уже «догнанное» (и, при ускорении, масштабированное)
        // время, чтобы таймеры/прибытие считались в том же масштабе, что и тики.
        val now = current.serverTimestamp
        val applied = block(current, now)
        // Пролог: шаги закрываются по фактическим изменениям, а не по командам,
        // поэтому подходит и для UI-меток, и для любых действий игрока.
        val withTutorial = profileAndAllianceHandler.applyPrologue(applied, Prologue.detect(current, applied), now)
        // Действие игрока закрывает офлайн-сессию: лимит налётов снова полный.
        val next = if (resetRaidSession && withTutorial.pirateRaidCount != 0) {
            withTutorial.copy(pirateRaidCount = 0)
        } else {
            withTutorial
        }
        val stateChanged = next != prev
        val existingClient = _state.value
        val metaChanged = existingClient.timeScale != timeScale || existingClient.balanceConfig != balanceConfig
        if (!stateChanged && !isPlayerMutation && !metaChanged) {
            return@withLock existingClient
        }
        if (stateChanged) {
            _authoritativeState.value = next
        }
        val nextClient = clientState(next, balanceConfig, timeScale)
        if (existingClient != nextClient) {
            _state.value = nextClient
        }
        if (isPlayerMutation) {
            withContext(Dispatchers.IO) { persist(storageFile, json, next) }
            lastPersistedRealMs = realNow
            hasUnpersistedTickState = false
        } else if (stateChanged) {
            val significant = hasSignificantStateChange(prev, next)
            val throttleDue = (realNow - lastPersistedRealMs) >= RESOURCE_TICK_PERSIST_INTERVAL_MS
            if (significant || throttleDue) {
                withContext(Dispatchers.IO) { persist(storageFile, json, next) }
                lastPersistedRealMs = realNow
                hasUnpersistedTickState = false
            } else {
                hasUnpersistedTickState = true
            }
        }
        nextClient
    }

    /**
     * [V67d] Возвращает `true`, если между `prev` и `next` изменилось что-либо
     * кроме `serverTimestamp` и накопленных ресурсов планет (т.е. завершилась
     * стройка, верфь/казарма/ПВО, миссия, бой, налёт, исследование, контракт и т.д.).
     */
    private fun hasSignificantStateChange(prev: GameState, next: GameState): Boolean {
        if (prev === next) return false
        if (prev.player != next.player ||
            prev.fleets != next.fleets ||
            prev.battleReports != next.battleReports ||
            prev.empireEvents != next.empireEvents ||
            prev.activeRaids != next.activeRaids ||
            prev.aiSkirmishes != next.aiSkirmishes ||
            prev.lastAiPlayerRaidAt != next.lastAiPlayerRaidAt ||
            prev.anomalies != next.anomalies ||
            prev.techTree != next.techTree ||
            prev.contracts != next.contracts ||
            prev.dailyContractBoard != next.dailyContractBoard ||
            prev.prologue != next.prologue ||
            prev.alliances != next.alliances ||
            prev.otherPlayers != next.otherPlayers ||
            prev.flagshipLoads != next.flagshipLoads ||
            prev.warpBeacons != next.warpBeacons ||
            prev.pirateCitadels != next.pirateCitadels ||
            prev.clearedCitadelIds != next.clearedCitadelIds ||
            prev.spyReports != next.spyReports ||
            prev.planetIntel != next.planetIntel ||
            prev.ownedCosmetics != next.ownedCosmetics ||
            prev.fleetPresets != next.fleetPresets ||
            prev.eventScanCooldowns != next.eventScanCooldowns ||
            prev.deepScanCooldowns != next.deepScanCooldowns ||
            prev.profileInitialized != next.profileInitialized ||
            prev.pirateRaidCount != next.pirateRaidCount ||
            prev.planets.size != next.planets.size
        ) {
            return true
        }
        for (i in prev.planets.indices) {
            val a = prev.planets[i]
            val b = next.planets[i]
            if (a === b) continue
            if (a.id != b.id ||
                a.ownerId != b.ownerId ||
                a.name != b.name ||
                a.slots != b.slots ||
                a.garrison != b.garrison ||
                a.stationedFleet != b.stationedFleet ||
                a.shipBuildQueue != b.shipBuildQueue ||
                a.troopBuildQueue != b.troopBuildQueue ||
                a.orbitalDefenseBuildQueue != b.orbitalDefenseBuildQueue ||
                a.raidShieldUntilMs != b.raidShieldUntilMs ||
                a.lastRaidAtMs != b.lastRaidAtMs ||
                a.raidsInWindow != b.raidsInWindow
            ) {
                return true
            }
        }
        return false
    }

    companion object {
        /** Протекторат снимается, когда HQ игрока достигает этого уровня. */
        const val PROTECTORATE_HQ_LEVEL = 3

        /** Максимальная длительность полёта разведки (ускоренный маршрут), 180 с. */
        const val SPY_MAX_TRAVEL_MS = 180_000L

        /** Сколько последних боёв хранится в GameState (иначе JSON растёт бесконечно). */
        const val MAX_BATTLE_REPORTS = 50

        /** [V67d] Интервал фоновой записи JSON при чисто ресурсных тиках (15 с). */
        const val RESOURCE_TICK_PERSIST_INTERVAL_MS = 15_000L

        /**
         * allowStructuredMapKeys обязателен: `Map<ShipType, Int>` сериализуется
         * как массив пар [{"hull":...,"tier":...}, 5], а не как объект с ключами.
         * ignoreUnknownKeys позволяет клиенту пережить добавление новых полей сервером.
         */
        val DEFAULT_JSON: Json = Json {
            prettyPrint = true
            encodeDefaults = true
            ignoreUnknownKeys = true
            allowStructuredMapKeys = true
        }
    }
}
