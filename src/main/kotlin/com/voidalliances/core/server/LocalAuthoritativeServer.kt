package com.voidalliances.core.server

import com.voidalliances.core.alliance.AllianceAi
import com.voidalliances.core.alliance.AllianceApplications
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.contracts.ContractResource
import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.contracts.NpcContract
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipOps
import com.voidalliances.core.fleet.FlagshipTemplateOps
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceMessage
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.CosmeticCatalog
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.offline.OfflineProgress
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import com.voidalliances.core.raid.PirateCitadelOps
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RaidResolver
import com.voidalliances.core.raid.RaidShield
import com.voidalliances.core.raid.RookieShield
import com.voidalliances.core.model.ShipBuildOrder
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipLoad
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetPreset
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.SpyReport
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopBuildOrder
import com.voidalliances.core.model.OrbitalDefenseBuildOrder
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.equippedWith
import com.voidalliances.core.tutorial.Prologue
import com.voidalliances.core.tutorial.PrologueStep
import com.voidalliances.core.tutorial.PrologueTracker
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.LaunchFleetsRequest
import com.voidalliances.core.net.RaidAnomalyRequest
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
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.random.Random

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
 * Состояние живёт в памяти, но после каждой успешной команды сериализуется в JSON
 * (если задан [storageFile]) — этого достаточно для локальной разработки и тестов.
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

    // Доменные обработчики Шага 2: админ/QA и профиль/альянс/пролог.
    // Создаются до init-блока: его advance-чела вызывают profileAndAllianceHandler.applyPrologue.
    private val serverContext = ServerContext(
        clock = clock,
        seed = seed,
        balance = { this.balanceConfig },
        updateBalance = ::setLiveBalanceConfig,
        orderId = orderIdFactory,
    ) { resetRaidSession, onPreAdvance, block ->
        mutate(resetRaidSession = resetRaidSession, onPreAdvance = onPreAdvance, block = block)
    }
    private val adminQaHandler = AdminQaHandler(serverContext)
    private val profileAndAllianceHandler = ProfileAndAllianceHandler(serverContext)

    // Доменные обработчики Шага 3: постройки/очереди и экономика/логистика.
    private val buildingAndQueueHandler = BuildingAndQueueHandler(serverContext)
    private val economyAndLogisticsHandler = EconomyAndLogisticsHandler(serverContext)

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

    @Volatile
    override var offlineElapsedMs: Long = 0L
        private set

    private val _authoritativeState: MutableStateFlow<GameState>
    private val _state: MutableStateFlow<GameState>
    override lateinit var state: StateFlow<GameState>

    init {
        val initial = loadOrSeed(storageFile, json, seed, balanceConfig)
        val start = clock()
        val offlineElapsed = (start - initial.serverTimestamp).coerceAtLeast(0L)
        // Сразу догоняем время: игрок мог отсутствовать, пока сервер не работал.
        // Точкой отсчёта служит метка сейва, поэтому офлайн-прогресс считается
        // как раньше, а сейв «из будущего» (после ускорения времени) не
        // замораживает симуляцию на часы.
        // Догоняем время чанками из BalanceConfig: `advance` ограничивает dt,
        // поэтому 8 часов офлайна нельзя провернуть одним вызовом.
        val chunkMs = balanceConfig.offline.chunkMs
        val catchUpEnd = start.coerceAtMost(initial.serverTimestamp + balanceConfig.offline.maxCatchUpMs)
        lastRealNow = initial.serverTimestamp
        val chunks = OfflineProgress.chunks(initial.serverTimestamp, catchUpEnd, chunkMs)
        var fresh = initial
        chunks.forEach { chunk -> fresh = advance(fresh, chunk.toMs) }
        if (chunks.isEmpty()) fresh = advance(initial, start)
        lastRealNow = start
        offlineElapsedMs = offlineElapsed
        val caughtUpMs = (catchUpEnd - initial.serverTimestamp).coerceAtLeast(0L)
        val summary = OfflineProgress.summarize(
            before = initial,
            after = fresh,
            elapsedMs = offlineElapsed,
            chunks = chunks.size,
            caughtUpMs = caughtUpMs,
        )
        val hasSummaryCounters = summary.buildingsCompleted > 0 ||
            summary.shipsBuilt > 0 ||
            summary.troopsBuilt > 0 ||
            summary.missionsCompleted > 0 ||
            summary.raids > 0
        // [V51] Запись «ОФЛАЙН: ПРОПУЩЕНО 0 МИН» в журнал не попадает:
        // нужен реальный офлайн-период (минимум 1 минута), иначе при
        // открытии приложения пишется мусорная нулевая строка.
        val hasRealOfflinePeriod = summary.elapsedMs >= 60_000L
        fresh = if (summary.hasChanges) {
            fresh.copy(
                lastOfflineSummary = summary,
                // Минимальная индикация в существующем журнале: одна строка
                // со структурированной сводкой офлайн-догона (только если есть
                // ненулевые счётчики построек, кораблей, десанта, миссий или налётов).
                empireEvents = if (hasSummaryCounters && hasRealOfflinePeriod) {
                    (fresh.empireEvents + EmpireEvent(
                        id = "evt_${UUID.randomUUID()}",
                        timestamp = start,
                        kind = EmpireEventKind.OFFLINE_SUMMARY,
                        title = "ОФЛАЙН: ПРОПУЩЕНО ${summary.elapsedMs / 60_000L} МИН",
                        detail = buildList {
                            if (summary.buildingsCompleted > 0) add("ПОСТРОЙКИ ${summary.buildingsCompleted}")
                            if (summary.shipsBuilt > 0) add("КОРАБЛИ ${summary.shipsBuilt}")
                            if (summary.troopsBuilt > 0) add("ДЕСАНТ ${summary.troopsBuilt}")
                            if (summary.missionsCompleted > 0) add("МИССИИ ${summary.missionsCompleted}")
                            if (summary.raids > 0) add("НАЛЁТЫ ${summary.raids} (ОТБИТО ${summary.raidsRepelled})")
                        }.joinToString(" · "),
                    )).takeLast(80)
                } else {
                    fresh.empireEvents
                },
            )
        } else {
            fresh.copy(lastOfflineSummary = null)
        }
        _authoritativeState = MutableStateFlow(fresh)
        _state = MutableStateFlow(clientState(fresh, balanceConfig, timeScale))
        state = _state.asStateFlow()
        persist(storageFile, json, fresh)
    }

    // Опрос состояния не считается действием игрока: счётчик налётов продолжает
    // копиться, пока идёт офлайн-догон, и сбрасывается только на действия.
    override suspend fun getPlayerState(): GameState = mutate(resetRaidSession = false) { current, _ -> current }

    override suspend fun startUpgrade(
        planetId: String,
        slotId: Int,
        buildingType: BuildingType
    ): GameState = buildingAndQueueHandler.startUpgrade(planetId, slotId, buildingType)

    override suspend fun demolishBuilding(planetId: String, slotId: Int): GameState =
        buildingAndQueueHandler.demolishBuilding(planetId, slotId)

    /**
     * Ремонт повреждённого здания при захвате планеты.
     *
     * Стоимость — половина стоимости текущего уровня здания со склада
     * планеты; после ремонта здание снова работает в полную силу и апгрейдится.
     */
    override suspend fun repairBuilding(planetId: String, slotId: Int): GameState =
        buildingAndQueueHandler.repairBuilding(planetId, slotId)

    /**
     * Массовый ремонт колонии: чинит все повреждённые захватом здания одним
     * действием со склада этой же планеты.
     *
     * Точечный [repairBuilding] не меняется. Если на складе не хватает
     * ресурсов, сервер отказывает и называет планету и её остаток; если чинить
     * нечего — [GameErrorCode.BUILDING_NOT_DAMAGED]. Уровни и HQ сохраняются.
     */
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

    override suspend fun launchFleet(request: LaunchFleetRequest): GameState =
        mutate { current, now -> launchFleetLocked(current, now, request) }

    /**
     * Досрочно завершить процедуру на орбите.
     *
     * Плашка миссии больше не «схлопывает» флот: она лишь сокращает орбитальный
     * таймер. Исход считается тем же кодом, что и по расписанию, а выжившие
     * уходят в обратный рейс (RETURNING) и летят домой своим таймером.
     */
    override suspend fun collectMission(missionId: String): GameState {
        var preMissionStatus: MissionStatus? = null
        return mutate(
            onPreAdvance = { pre -> preMissionStatus = pre.mission(missionId)?.status }
        ) { current, now ->
            val mission = current.mission(missionId)
            if (mission == null) {
                if (preMissionStatus == MissionStatus.ARRIVED) {
                    return@mutate current
                }
                throw GameException(GameErrorCode.NOT_FOUND, "Миссия $missionId не найдена")
            }
            if (mission.status == MissionStatus.RETURNING && preMissionStatus == MissionStatus.ARRIVED) {
                // Орбитальный таймер уже истёк: сбор строго бесплатный.
                return@mutate current
            }
            // [V24-19] ФОРСАЖ больше не «схлопывает» миссию и не телепортирует
            // флот домой: он сокращает только текущую фазу, а исход считает тот
            // же `advance`, что и обычный таймер. Поэтому:
            //  - TRANSIT   -> прилёт и орбитальная процедура на цели;
            //  - ARRIVED   -> результат/трофеи процедуры и честный RETURNING;
            //  - RETURNING -> завершение обратного рейса на базу.
            val phaseEndsAt: Long = when (mission.status) {
                MissionStatus.IN_TRANSIT -> mission.arrivalTime
                MissionStatus.ARRIVED -> mission.orbitEndsAt
                MissionStatus.RETURNING -> mission.arrivalTime
                else -> throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Миссия $missionId уже завершена"
                )
            }
            val remainingMs = (phaseEndsAt - now).coerceAtLeast(0L)
            val coreCost = if (remainingMs > 0L) {
                current.chargeCores(completesAt = phaseEndsAt, now = now, kind = SpeedupKind.MISSION, balanceConfig = balanceConfig)
            } else {
                0L
            }
            val forced = current.copy(
                player = current.player.copy(voidCores = current.player.voidCores - coreCost),
                fleets = current.fleets.map { m ->
                    if (m.missionId != missionId) return@map m
                    when (m.status) {
                        // Полёт к цели: флот сразу прибывает и начинает процедуру.
                        MissionStatus.IN_TRANSIT -> m.copy(arrivalTime = now)
                        // Орбита задания: сжимаем процедуру до минимума, но строго
                        // больше её начала — иначе `advance` восстановит полную
                        // длительность, и флот останется на орбите.
                        MissionStatus.ARRIVED -> {
                            val started = if (m.orbitStartedAt > 0L) m.orbitStartedAt else m.arrivalTime
                            m.copy(orbitEndsAt = (started + 1L).coerceAtMost(m.orbitEndsAt))
                        }
                        // Обратный рейс: флот долетает до базы своим кодом `advance`.
                        MissionStatus.RETURNING -> m.copy(arrivalTime = now)
                        else -> m
                    }
                }
            )
            // +1 мс игрового времени: advance должен увидеть, что процедура закончилась.
            advance(forced, clock(), extraElapsedMs = 1L)
        }
    }

    /**
     * Безопасно отменить активную миссию или переброску.
     *
     * Миссия удаляется из списка, а её флот, десант и груз возвращаются на
     * планету-источник. Для уже возвращающегося флота возврат завершается
     * немедленно, чтобы не оставлять «зависших» задач после перезапуска.
     */
    override suspend fun cancelMission(missionId: String): GameState = mutate { current, _ ->
        val mission = current.mission(missionId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Миссия $missionId не найдена")
        // Планета-источник могла быть потеряна, пока флот летел: корабли, десант и
        // груз возвращаются на ближайшую свою планету, а не пропадают.
        val origin = current.ownedBerth(mission.originPlanetId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета-источник не найдена")
        val restored = origin.copy(
            stationedFleet = mergeShips(origin.stationedFleet, mission.ships),
            garrison = mergeTroops(origin.garrison, mission.troops),
            resources = origin.resources + mission.cargo
        )
        current.replacePlanet(restored).copy(
            fleets = current.fleets.filterNot { it.missionId == missionId },
            empireEvents = (current.empireEvents + EmpireEvent(
                id = "evt_${UUID.randomUUID()}",
                timestamp = current.serverTimestamp,
                kind = EmpireEventKind.MISSION_CANCELLED,
                title = "ФЛОТ ОТОЗВАН: ${mission.targetName ?: mission.targetId}",
                detail = mission.ships.entries.joinToString(" · ") { "${it.key.hull.displayName} ${it.value}" },
                planetId = origin.id
            )).takeLast(80)
        )
    }

    override suspend fun abortMission(missionId: String): GameState = cancelMission(missionId)

    /**
     * Стартовый экран: имя командира и выбор расы.
     *
     * Сервер принимает только валидное имя и известную фракцию, поэтому клиент
     * не может записать пустой ник или «чужую» расу из запроса.
     */
    override suspend fun initializeProfile(nickname: String, faction: Faction): GameState =
        profileAndAllianceHandler.initializeProfile(nickname, faction)

    /**
     * Переименование флагмана: имя живёт в профиле, поэтому не теряется при
     * перелётах и выгрузке ангара. Пустое имя отклоняется — для сброса к
     * дефолту UI присылает «ФЛАГМАН».
     */
    override suspend fun renameFlagship(name: String): GameState = mutate { current, _ ->
        val clean = name.trim().replace("\n", " ").take(24)
        if (clean.length < 2) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Имя флагмана должно быть не короче 2 символов")
        }
        current.copy(player = current.player.copy(flagshipName = clean))
    }

    /**
     * Переименование конкретного флагмана по его `flagshipId`
     * (`planetId:ShipType.id`, см. [FlagshipNames.key]).
     *
     * Сервер проверяет, что планета из ключа принадлежит игроку, и хранит имя
     * только для этого носителя: остальные флагманы империи сохраняют
     * собственные имена (или общее имя профиля как дефолт).
     */
    override suspend fun renameFlagship(flagshipId: String, name: String): GameState = mutate { current, _ ->
        val clean = FlagshipNames.normalize(name)
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Имя флагмана должно быть не короче 2 символов")
        val planetId = FlagshipNames.planetIdOf(flagshipId)
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Некорректный идентификатор флагмана")
        if (current.planet(planetId)?.ownerId != current.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "Планета остановки флагмана не принадлежит игроку")
        }
        current.copy(
            player = current.player.copy(
                flagshipNames = current.player.flagshipNames + (flagshipId to clean),
                flagshipName = current.player.flagshipName.ifBlank { clean },
            ),
        )
    }

    /** Сохранить шаблон предзагрузки флагмана из текущего состава. */
    override suspend fun saveFlagshipTemplate(
        name: String,
        troops: Map<TroopType, Int>,
        escorts: Map<ShipType, Int>,
    ): GameState = mutate { current, now ->
        FlagshipTemplateOps.save(current, name, troops, escorts, now)
    }

    /** Переименовать сохранённый шаблон предзагрузки. */
    override suspend fun renameFlagshipTemplate(templateId: String, name: String): GameState =
        mutate { current, now -> FlagshipTemplateOps.rename(current, templateId, name, now) }

    /** Удалить шаблон предзагрузки. */
    override suspend fun deleteFlagshipTemplate(templateId: String): GameState =
        mutate { current, _ -> FlagshipTemplateOps.delete(current, templateId) }

    /** Создать авто-маршрут грузового транспорта между своими колониями. */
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

    /** Включить или приостановить авто-маршрут. */
    override suspend fun toggleCargoAutoRoute(routeId: String, enabled: Boolean): GameState =
        economyAndLogisticsHandler.toggleCargoAutoRoute(routeId, enabled)

    /** Удалить авто-маршрут. */
    override suspend fun deleteCargoAutoRoute(routeId: String): GameState =
        economyAndLogisticsHandler.deleteCargoAutoRoute(routeId)

    /** Применить шаблон к флагману на орбите колонии за один тап. */
    override suspend fun applyFlagshipTemplate(
        templateId: String,
        planetId: String,
        flagship: ShipType,
    ): GameState = mutate { current, now ->
        FlagshipTemplateOps.apply(current, templateId, planetId, flagship, now)
    }

    /**
     * Ручной налёт из DEV-меню: тот же [RaidResolver], что и автоматический.
     *
     * Бьёт только по внешним колониям (родная система неприкосновенна),
     * списывает часть локального склада и никогда не делит гарнизон.
     */
    override suspend fun pirateRaid(planetId: String?): GameState = mutate { current, now ->
        val rules = RaidResolver.Rules.from(balanceConfig)
        if (rookieShieldActive(current, now, balanceConfig)) {
            throw GameException(
                GameErrorCode.ROOKIE_SHIELD_ACTIVE,
                "Щит новичка активен: налёты недоступны (снимите щит в профиле)"
            )
        }
        val homeSystemId = current.homeSystemIdOf(current.player.id)
        val requested = planetId?.let { current.planet(it) }
        if (requested != null && requested.ownerId == current.player.id &&
            homeSystemId != null && requested.systemId == homeSystemId
        ) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Родная система неприкосновенна: налёту доступны только внешние колонии"
            )
        }
        val colony = requested?.takeIf { it.ownerId == current.player.id }
            ?: current.planets
                .filter { it.ownerId == current.player.id && (homeSystemId == null || it.systemId != homeSystemId) }
                .maxByOrNull { it.resources.totalUnits }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Нет внешней колонии для налёта")
        if (RaidShield.isActive(colony, now)) {
            val minutes = ((colony.raidShieldUntilMs - now) / 60_000L).coerceAtLeast(1L)
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Щит после налёта активен ещё $minutes мин: повторный налёт невозможен"
            )
        }
        val allyBonus = rules.allyBonusPerMember * current.allyCount()
        val outcome = RaidResolver.resolve(
            colony = colony,
            homeSystemId = homeSystemId,
            seed = RaidResolver.seedFor(now, colony.id),
            now = now,
            rules = rules,
            allyBonus = allyBonus,
            techTree = current.techTree
        ) ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Родная система неприкосновенна")
        // Щит после налёта: 4 ч, повторный — 8 ч, дальше — 12 ч.
        val raided = current.replacePlanet(
            RaidShield.afterRaid(outcome.colony, now, balanceConfig.homeDefense)
        )
        // Прорыв обороны повреждает варп-маяк системы (если он есть).
        val damaged = if (outcome.repelled) raided else WarpBeaconOps.damage(
            raided, colony.systemId, balanceConfig.warpBeacons
        )
        damaged.copy(
            empireEvents = current.empireEvents + raidEvent(now, outcome)
        )
    }

    /**
     * Ручное включение/снятие щита новичка (тумблер в профиле).
     *
     * Родная система защищена бессрочно и без щита — это правило не трогает.
     */
    override suspend fun setRookieShieldEnabled(enabled: Boolean): GameState = mutate { current, _ ->
        current.copy(
            player = current.player.copy(rookieShieldDisabledManually = !enabled)
        )
    }

    /** Активен ли щит новичка «Б + В» для текущего игрока. */

    /**
     * Полный сброс тестовой сессии к чистому старту (без перезапуска приложения).
     */
    override suspend fun resetSession(): GameState = mutex.withLock {
        val now = clock()
        val seed = GameStateSeed.newGame(now)
        val fresh = advance(seed, now)
        lastRealNow = now
        offlineElapsedMs = 0L
        timeScale = 1.0
        _authoritativeState.value = fresh
        _state.value = clientState(fresh, balanceConfig, timeScale)
        withContext(Dispatchers.IO) { persist(storageFile, json, fresh) }
        clientState(fresh, balanceConfig, timeScale)
    }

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

    /**
     * Награда шага 7-шагового пролога.
     *
     * Сервер сам проверяет выполнение шага по состоянию мира и запрещает
     * повторный сбор. Ресурсы идут на склад домашней (столичной) колонии, а
     * если её нет — на первую доступную; VC начисляются в профиль.
     */
    override suspend fun claimPrologueReward(stepId: String): GameState =
        profileAndAllianceHandler.claimPrologueReward(stepId)

    override suspend fun setAllianceDiplomacy(targetPlayerId: String, status: DiplomaticStatus): GameState =
        profileAndAllianceHandler.setAllianceDiplomacy(targetPlayerId, status)


    /**
     * Рейд на PvE-аномалию — это та же миссия ATTACK, только целью служит
     * `targetAnomalyId`. Отдельного движка/типа миссии нет: правило одно для
     * PvP-атак и PvE, поэтому награда и потери считаются одинаково.
     */
    override suspend fun raidAnomaly(request: RaidAnomalyRequest): GameState =
        mutate { current, now ->
            launchFleetLocked(
                current,
                now,
                LaunchFleetRequest(
                    originPlanetId = request.originPlanetId,
                    targetPlanetId = request.anomalyId,
                    missionType = MissionType.ATTACK,
                    ships = request.ships,
                    troops = request.troops,
                    cargo = request.cargo
                )
            )
        }

    override suspend fun equipCosmetic(itemId: String): GameState =
        economyAndLogisticsHandler.equipCosmetic(itemId)

    /**
     * Запускает фоновый тик (в Android — из ViewModel scope).
     * Раз в [intervalMs] сервер догоняет время и публикует новый снимок в [state],
     * чтобы таймеры и добыча обновлялись без действий игрока.
     * В продакшене этот цикл заменяется пушем с бэкенда.
     */
    fun startAutoTick(scope: CoroutineScope, intervalMs: Long = 1_000L) {
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(intervalMs)
                getPlayerState()
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Отладочные/админ-команды (только dev/admin)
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

    /**
     * Спавнит PvE-событие в выбранной системе (по умолчанию — в системе игрока).
     *
     * Тип `null` означает «случайное» из [AnomalyType.entries]: консоль
     * разработчика передаёт либо конкретный тип, либо этот вариант.
     * Событие сразу попадает в авторитарное состояние и в снимок клиента.
     */
    suspend fun adminSpawnAnomaly(
        systemId: String? = null,
        anomalyType: AnomalyType? = null
    ): GameState = adminQaHandler.adminSpawnAnomaly(systemId, anomalyType)

    /**
     * Активный поиск событий сканером.
     *
     * Доступен только в системе, где у игрока есть планета со сканером
     * (`scannerLevel > 0`), уважает кулдаун и лимит активных событий, а место
     * события выбирается с разбросом по системе.
     */
    override suspend fun scanForEvent(systemId: String): GameState =
        economyAndLogisticsHandler.scanForEvent(systemId)

    /** Построить варп-маяк в системе колонии со склада этой колонии. */
    override suspend fun buildWarpBeacon(planetId: String): GameState =
        economyAndLogisticsHandler.buildWarpBeacon(planetId)

    /** Отремонтировать повреждённый варп-маяк системы со склада колонии. */
    override suspend fun repairWarpBeacon(planetId: String): GameState =
        economyAndLogisticsHandler.repairWarpBeacon(planetId)

    /**
     * Глубокое сканирование межзвёздья Сканером колонии.
     * Раскрывает ближайшую скрытую пиратскую цитадель; кулдаун по планете.
     */
    override suspend fun scanDeepSpace(planetId: String): GameState = mutate { current, now ->
        val state = if (current.pirateCitadels.isEmpty()) {
            PirateCitadelOps.refresh(current, now, balanceConfig.pirateCitadels)
        } else {
            current
        }
        PirateCitadelOps.scan(state, planetId, now, balanceConfig.pirateCitadels)
    }

    /** Отправить боевой флот с флагманом на штурм раскрытой цитадели. */
    override suspend fun attackPirateCitadel(
        originPlanetId: String,
        citadelId: String,
        ships: Map<ShipType, Int>,
        troops: Map<TroopType, Int>
    ): GameState = mutate { current, now ->
        launchCitadelAssaultLocked(current, now, originPlanetId, citadelId, ships, troops)
    }

    /**
     * Штурм пиратской цитадели: та же миссия ATTACK, что и рейд на аномалию,
     * но целью служит `targetCitadelId` в межзвёздном пространстве.
     */
    private fun launchCitadelAssaultLocked(
        current: GameState,
        now: Long,
        originPlanetId: String,
        citadelId: String,
        requestShips: Map<ShipType, Int>,
        requestTroops: Map<TroopType, Int>
    ): GameState {
        val origin = current.requireOwnedPlanet(originPlanetId)
        val citadel = PirateCitadelOps.revealed(current, citadelId, now)
            ?: throw GameException(
                GameErrorCode.NOT_FOUND,
                "Цитадель не раскрыта или уже исчезла"
            )
        if (requestShips.isEmpty() || requestShips.values.all { it <= 0 }) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флот должен содержать хотя бы один корабль")
        }
        val ships = normalizeFleet(requestShips)
        val availableShips = normalizeFleet(origin.stationedFleet)
        ships.forEach { (ship, count) ->
            val available = availableShips[ship] ?: 0
            if (available < count) {
                throw GameException(
                    GameErrorCode.FLEET_UNAVAILABLE,
                    "На планете только $available ${ship.id}, запрошено $count"
                )
            }
        }
        if (!MissionRules.hasFlagship(ships)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Для штурма цитадели нужен флагман-авианосец")
        }
        if (ships.any { it.key.hull == ShipClass.CARGO }) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Транспорт не участвует в штурме цитадели")
        }
        run {
            val damagedCarrier = FlagshipOps.blockedCombatCarrier(current, origin.id, ships, now) ?: return@run
            val condition = FlagshipConditions.of(current.player, origin.id, damagedCarrier)
            throw GameException(
                GameErrorCode.FLAGSHIP_DAMAGED,
                "Флагман повреждён (${condition.damagePercent}%) и не может вылетать"
            )
        }
        val troops = requestTroops.filterValues { it > 0 }
        troops.forEach { (troop, count) ->
            val available = origin.garrison[troop] ?: 0
            if (available < count) {
                throw GameException(
                    GameErrorCode.FLEET_UNAVAILABLE,
                    "В гарнизоне только $available ${troop.name}, запрошено $count"
                )
            }
        }
        val originSystem = current.system(origin.systemId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Система колонии не найдена")
        val distance = PirateCitadelOps.distanceFrom(originSystem, citadel)
        val baseSeconds = Economy.anomalyTravelSeconds(
            distance, ships, current.player.faction, balanceConfig, current.techTree
        )
        val travelSeconds = FlagshipVeterancy.travelSecondsFor(
            state = current,
            originPlanetId = origin.id,
            ships = ships,
            baseSeconds = baseSeconds,
            rules = balanceConfig.flagshipVeteran
        )
        val remainingFleet = availableShips.mapValues { (ship, total) -> total - (ships[ship] ?: 0) }
            .filterValues { it > 0 }
        val remainingGarrison = origin.garrison.mapValues { (troop, total) ->
            total - (troops[troop] ?: 0)
        }.filterValues { it > 0 }
        val mission = FleetMission(
            missionId = missionIdFactory(),
            ownerId = current.player.id,
            originPlanetId = origin.id,
            missionType = MissionType.ATTACK,
            ships = ships,
            troops = troops,
            cargo = Resources(),
            departureTime = now,
            arrivalTime = now + travelSeconds * 1000L,
            status = MissionStatus.IN_TRANSIT,
            targetName = citadel.name,
            targetCitadelId = citadel.id
        )
        return current
            .replacePlanet(
                origin.copy(
                    stationedFleet = remainingFleet,
                    garrison = remainingGarrison
                )
            )
            .copy(
                fleets = current.fleets + mission,
                // Отметка для пролога: шаг «разведка» не откатывается после возврата.
                player = current.player.copy(hasDispatchedFleet = true),
                empireEvents = (current.empireEvents + EmpireEvent(
                    id = "evt_${UUID.randomUUID()}",
                    timestamp = now,
                    kind = EmpireEventKind.FLEET_LAUNCHED,
                    title = "ШТУРМ ЦИТАДЕЛИ: ${citadel.name.uppercase()}",
                    detail = "ИЗ ${origin.name.uppercase()} · ${ships.values.sum()} КОР. · ${travelSeconds}С",
                    planetId = origin.id
                )).takeLast(80)
            )
    }

    /** Применить JSON-пресет баланса на живом сервере (без перезапуска матча). */
    override suspend fun applyBalance(json: String): GameState =
        adminQaHandler.applyBalance(json)

    /** Сбросить баланс к дефолтным значениям. */
    override suspend fun resetBalance(): GameState =
        adminQaHandler.resetBalance()

    /** Текущий баланс как JSON (для экспорта из DEV-консоли). */
    override fun exportBalance(): String = adminQaHandler.exportBalance()

    /** Текущие параметры баланса (только чтение, для UI). */
    fun balance(): BalanceConfig = balanceConfig

    // ---------------------------------------------------------------------------------------------
    // Флагман: ангар, готовые флоты и отправка нескольких флотов
    // ---------------------------------------------------------------------------------------------

    /**
     * Погрузка малых боевых кораблей в ангар флагмана.
     *
     * Флагман остаётся на планете до вылета, а эскорты физически списываются
     * со `stationedFleet` — иначе их можно было бы отправить дважды.
     * Транспорт в ангар не грузится (см. [FlagshipHangar.validateLoad]).
     */
    override suspend fun loadFlagship(
        planetId: String,
        flagship: ShipType,
        escorts: Map<ShipType, Int>
    ): GameState = mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флагманом может быть только авианосец")
        }
        val ownFleet = normalizeFleet(planet.stationedFleet)
        if ((ownFleet[flagship.blueprint] ?: 0) <= 0) {
            throw GameException(GameErrorCode.FLEET_UNAVAILABLE, "На планете нет такого авианосца")
        }
        val cleanEscorts = normalizeFleet(escorts)
        val existing = current.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        }
        val merged = (existing?.escorts ?: emptyMap()).toMutableMap()
        cleanEscorts.forEach { (ship, count) ->
            merged[ship.blueprint] = (merged[ship.blueprint] ?: 0) + count
        }
        // Сначала тип корабля: транспорт и второй авианосец в ангар не идут.
        cleanEscorts.forEach { (ship, count) ->
            if (count <= 0) return@forEach
            if (!FlagshipHangar.isHangarCapable(ship)) {
                throw GameException(GameErrorCode.INVALID_REQUEST, "Этот корабль не грузится в ангар: ${ship.id}")
            }
        }
        // Затем проверяем вместимость ангара (до проверки наличия на планете),
        // чтобы переполнение давало понятное сообщение «Ангар переполнен».
        FlagshipHangar.validateLoad(flagship.tier, merged)?.let { reason ->
            throw GameException(GameErrorCode.CARGO_CAPACITY_EXCEEDED, reason)
        }
        // И только потом — что кораблей достаточно на планете.
        cleanEscorts.forEach { (ship, count) ->
            if (count <= 0) return@forEach
            val available = ownFleet[ship.blueprint] ?: 0
            if (available < count) {
                throw GameException(GameErrorCode.FLEET_UNAVAILABLE, "На планете только $available ${ship.id}")
            }
        }
        val updatedFleet = ownFleet.mapValues { (ship, total) -> total - (cleanEscorts[ship] ?: 0) }
            .filterValues { it > 0 }
        val load = FlagshipLoad(
            planetId = planetId,
            flagship = flagship.blueprint,
            escorts = merged.filterValues { it > 0 },
            troops = existing?.troops.orEmpty(),
            updatedAt = now
        )
        current.copy(
            planets = current.planets.map {
                if (it.id == planetId) it.copy(stationedFleet = updatedFleet) else it
            },
            flagshipLoads = current.flagshipLoads.filterNot {
                it.planetId == planetId && it.flagship.id == flagship.id
            } + load
        )
    }

    /**
     * Шаг эскорта на один или несколько кораблей в любую сторону.
     *
     * Нужен кнопкам `− / + / МАКС` в окне `ФЛОТ`: [unloadFlagship] выгружает
     * весь ангар, а здесь переносится ровно `abs(delta)` кораблей одного типа.
     * Флагман в полёте не грузит эскорт — на планете просто нет носителя.
     */
    override suspend fun transferFlagshipEscort(
        planetId: String,
        flagship: ShipType,
        ship: ShipType,
        delta: Int
    ): GameState = mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флагманом может быть только авианосец")
        }
        if (!FlagshipHangar.isHangarCapable(ship)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Этот корабль не грузится в ангар: ${ship.id}")
        }
        if (delta == 0) return@mutate current
        val ownFleet = normalizeFleet(planet.stationedFleet)
        val load = current.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        }
        val escorts = (load?.escorts ?: emptyMap()).toMutableMap()
        val onboard = escorts[ship.blueprint] ?: 0
        val updatedFleet = ownFleet.toMutableMap()
        if (delta > 0) {
            if ((ownFleet[flagship.blueprint] ?: 0) <= 0) {
                val inFlight = current.fleets.any { mission ->
                    mission.ownerId == current.player.id &&
                        mission.ships.any { (type, count) -> count > 0 && type.blueprint == flagship.blueprint }
                }
                throw GameException(
                    if (inFlight) GameErrorCode.INVALID_REQUEST else GameErrorCode.FLEET_UNAVAILABLE,
                    if (inFlight) "Флагман в полёте: погрузка доступна только на планете остановки"
                    else "На планете нет такого авианосца"
                )
            }
            val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
            val free = FlagshipHangar.freeSlots(flagship.tier, escorts)
            val available = ownFleet[ship.blueprint] ?: 0
            val fits = minOf(delta, available, free / slot)
            if (fits <= 0) {
                val reason = if (free / slot <= 0) {
                    "Ангар полон: занято ${FlagshipHangar.usedSlots(escorts)} из " +
                        "${FlagshipHangar.capacitySlots(flagship.tier)} слотов"
                } else {
                    "На орбите нет свободных кораблей: ${ship.id}"
                }
                throw GameException(GameErrorCode.CARGO_CAPACITY_EXCEEDED, reason)
            }
            escorts[ship.blueprint] = onboard + fits
            val left = available - fits
            if (left > 0) updatedFleet[ship.blueprint] = left else updatedFleet.remove(ship.blueprint)
        } else {
            val take = minOf(-delta, onboard)
            if (take <= 0) {
                throw GameException(GameErrorCode.NOT_FOUND, "В ангаре нет кораблей: ${ship.id}")
            }
            val left = onboard - take
            if (left > 0) escorts[ship.blueprint] = left else escorts.remove(ship.blueprint)
            updatedFleet[ship.blueprint] = (ownFleet[ship.blueprint] ?: 0) + take
        }
        val nextLoad = if (escorts.values.any { it > 0 }) {
            FlagshipLoad(
                planetId = planetId,
                flagship = flagship.blueprint,
                escorts = escorts.filterValues { it > 0 },
                troops = load?.troops.orEmpty(),
                updatedAt = now
            )
        } else {
            null
        }
        current.copy(
            planets = current.planets.map {
                if (it.id == planetId) {
                    it.copy(stationedFleet = updatedFleet.filterValues { count -> count > 0 })
                } else {
                    it
                }
            },
            flagshipLoads = current.flagshipLoads.filterNot {
                it.planetId == planetId && it.flagship.id == flagship.id
            } + listOfNotNull(nextLoad)
        )
    }

    /** Выгрузить ангар флагмана обратно на планету. */
    override suspend fun unloadFlagship(planetId: String, flagship: ShipType): GameState = mutate { current, _ ->
        current.requireOwnedPlanet(planetId)
        val load = current.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        } ?: throw GameException(GameErrorCode.NOT_FOUND, "Ангар флагмана пуст")
        current.copy(
            planets = current.planets.map {
                if (it.id == planetId) it.copy(stationedFleet = mergeShips(it.stationedFleet, load.escorts)) else it
            },
            flagshipLoads = current.flagshipLoads - load
        )
    }

    /**
     * Апгрейд существующего флагмана на следующий тир (MK2 / MK3).
     *
     * Второй флагман не создаётся: корабль на орбите планеты остановки меняет
     * тир, поэтому лимит флагманов не затрагивается. Цена — разница стоимости
     * тиров по каталогу и списывается строго со склада этой планеты. Эскорт из
     * ангара переезжает в новый (более вместимый) ангар, а не влезшие корабли
     * возвращаются на планету — ничего не теряется.
     */
    override suspend fun upgradeFlagship(planetId: String, flagship: ShipType): GameState = mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Апгрейдится только флагман-авианосец")
        }
        // [V62e-4c] Сломанный/ремонтируемый флагман не апгрейдится: иначе
        // эксплойт позволял мгновенно «починить» его сменой тира.
        val upgradeCondition = FlagshipConditions.of(current.player, planetId, flagship)
        if (!upgradeCondition.isCombatReady(now)) {
            throw GameException(
                GameErrorCode.FLAGSHIP_DAMAGED,
                "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА: флагман на планете ${planet.name} ремонтируется"
            )
        }
        val oldType = flagship.blueprint
        val ownFleet = normalizeFleet(planet.stationedFleet)
        if ((ownFleet[oldType] ?: 0) <= 0) {
            val inFlight = current.fleets.any { mission ->
                mission.ownerId == current.player.id &&
                    mission.ships.any { (ship, count) -> count > 0 && ship.blueprint == oldType }
            }
            throw GameException(
                if (inFlight) GameErrorCode.INVALID_REQUEST else GameErrorCode.FLEET_UNAVAILABLE,
                if (inFlight) "Флагман в полёте: апгрейд доступен только на планете остановки"
                else "На планете ${planet.name} нет флагмана ${oldType.id}"
            )
        }
        val nextTier = FlagshipUpgrade.nextTier(flagship.tier)
            ?: throw GameException(
                GameErrorCode.MAX_LEVEL_REACHED,
                "Флагман уже максимального тира ${flagship.tier.name}"
            )
        val newType = oldType.copy(tier = nextTier)
        val cost = FlagshipUpgrade.cost(oldType, nextTier)
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Не хватает ресурсов на складе планеты ${planet.name}: нужно $cost, есть ${planet.resources}"
            )
        }

        // Эскорт из старого ангара переносим в новый: тир растёт, поэтому
        // обычно всё помещается, но лишнее детерминированно возвращается на планету.
        val load = current.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        }
        val rules = balanceConfig.flagship
        val capacity = rules.capacitySlots(nextTier)
        fun slotsOf(ship: ShipType): Int =
            rules.classSlots(ship.hull) * (ship.tier.ordinal + 1)
        var used = 0
        val kept = linkedMapOf<ShipType, Int>()
        val overflow = linkedMapOf<ShipType, Int>()
        load?.escorts.orEmpty().forEach { (ship, count) ->
            if (count <= 0) return@forEach
            val slot = slotsOf(ship)
            val fits = if (slot <= 0) 0 else ((capacity - used) / slot).coerceIn(0, count)
            if (fits > 0) {
                kept[ship] = fits
                used += fits * slot
            }
            if (count - fits > 0) overflow[ship] = count - fits
        }

        val fleet = ownFleet.toMutableMap()
        val remaining = (fleet[oldType] ?: 0) - 1
        if (remaining > 0) fleet[oldType] = remaining else fleet.remove(oldType)
        fleet[newType] = (fleet[newType] ?: 0) + 1
        overflow.forEach { (ship, count) ->
            fleet[ship] = (fleet[ship] ?: 0) + count
        }
        // [V62e-7a] При апгрейде десант возвращается на планету (остаётся в
        // гарнизоне), а в ангаре нового тира остаётся только влезший эскорт.
        val upgradedLoad = load?.let { FlagshipLoad(planetId, newType, kept, now) }
        // Личное имя носителя переезжает на ключ нового тира: MK1 -> MK2 -> MK3
        // не должны терять пользовательское название.
        val renamedFlagships = FlagshipNames.migrated(
            names = current.player.flagshipNames,
            fromKey = FlagshipNames.key(planetId, oldType),
            toKey = FlagshipNames.key(planetId, newType),
        )
        // Состояние носителя тоже переезжает на ключ нового тира: uid, опыт
        // и ранг ветеранства не теряются при MK1 -> MK2 -> MK3.
        val oldKey = FlagshipNames.key(planetId, oldType)
        val newKey = FlagshipNames.key(planetId, newType)
        val storedCondition = current.player.flagshipConditions[oldKey]
        val migratedConditions = if (storedCondition != null) {
            current.player.flagshipConditions - oldKey +
                (newKey to storedCondition.relocatedCopy(newKey, nextTier))
        } else {
            current.player.flagshipConditions
        }
        current.copy(
            player = current.player.copy(
                flagshipNames = renamedFlagships,
                flagshipConditions = migratedConditions
            ),
            planets = current.planets.map {
                if (it.id == planetId) {
                    it.copy(
                        stationedFleet = fleet.filterValues { count -> count > 0 },
                        resources = it.resources - cost
                    )
                } else {
                    it
                }
            },
            flagshipLoads = current.flagshipLoads.filterNot {
                it.planetId == planetId && it.flagship.id == flagship.id
            } + listOfNotNull(upgradedLoad)
        )
    }

    /**
     * Ремонт повреждённого аварийным варпом флагмана со склада планеты.
     *
     * Стоимость и длительность — по тиру из `BalanceConfig.flagshipRepair`.
     * До завершения таймера носитель заблокирован для боевых вылетов.
     */
    override suspend fun repairFlagship(planetId: String, flagship: ShipType): GameState = mutate { current, now ->
        FlagshipOps.startRepair(
            state = current,
            planetId = planetId,
            ship = flagship,
            now = now,
            rules = balanceConfig.flagshipRepair
        )
    }

    override suspend fun speedUpFlagshipRepair(planetId: String, flagship: ShipType): GameState = mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Ускоряется только ремонт флагмана-носителя")
        }
        if ((planet.stationedFleet[flagship] ?: 0) <= 0) {
            throw GameException(GameErrorCode.FLEET_UNAVAILABLE, "На планете ${planet.name} нет флагмана ${flagship.id}")
        }
        val condition = FlagshipConditions.of(current.player, planetId, flagship)
        if (!condition.isUnderRepair(now)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Ремонт флагмана на планете ${planet.name} не запущен")
        }
        val coreCost = current.chargeCores(completesAt = condition.repairCompletesAt, now = now, kind = SpeedupKind.FLAGSHIP_REPAIR, balanceConfig = balanceConfig)
        val repairedPlayer = FlagshipConditions.with(current.player, condition.repairedCopy(now))
        current.copy(player = repairedPlayer.copy(voidCores = repairedPlayer.voidCores - coreCost))
    }

    // ---------------------------------------------------------------------
    // Контракты NPC-связных (Aegis Union, Vespera Pact, Xylar Hive)
    // ---------------------------------------------------------------------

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

    override suspend fun startResearch(techId: String, planetId: String?): GameState =
        economyAndLogisticsHandler.startResearch(techId, planetId)

    override suspend fun cancelResearch(): GameState =
        economyAndLogisticsHandler.cancelResearch()

    override suspend fun speedUpResearch(): GameState =
        economyAndLogisticsHandler.speedUpResearch()

    /** Сохранить/обновить готовый флот (флагман + ангар). */
    override suspend fun saveFleetPreset(preset: FleetPreset): GameState = mutate { current, now ->
        preset.validate()?.let { reason ->
            throw GameException(GameErrorCode.INVALID_REQUEST, reason)
        }
        if (current.planet(preset.homePlanetId)?.ownerId != current.player.id) {
            throw GameException(GameErrorCode.NOT_OWNER, "Планета пресета не ваша")
        }
        val saved = preset.copy(updatedAt = now)
        current.copy(
            fleetPresets = current.fleetPresets.filterNot { it.id == preset.id } + saved
        )
    }

    override suspend fun deleteFleetPreset(presetId: String): GameState = mutate { current, _ ->
        current.copy(fleetPresets = current.fleetPresets.filterNot { it.id == presetId })
    }

    /**
     * Отправка одного или нескольких готовых флотов одним действием.
     *
     * Каждый пресет разворачивает свой ангар обратно на планету и уходит
     * обычной миссией; это позволяет отправить 2+ флота, не пересчитывая
     * каждый корабль вручную. Транспорт в пресете летит отдельной миссией
     * `TRANSPORT` со своим таймером.
     */
    override suspend fun launchFleets(request: LaunchFleetsRequest): GameState = mutate { current, now ->
        if (request.presetIds.isEmpty()) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Не выбрано ни одного флота")
        }
        var state = current
        request.presetIds.forEach { presetId ->
            val preset = state.fleetPresets.firstOrNull { it.id == presetId }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Флот $presetId не найден")
            // Возвращаем ангар на планету, чтобы launchFleetLocked списал его штатно.
            val load = state.flagshipLoads.firstOrNull {
                it.planetId == preset.homePlanetId && it.flagship.id == preset.flagship.id
            }
            if (load != null) {
                state = state.copy(
                    planets = state.planets.map {
                        if (it.id == preset.homePlanetId) it.copy(
                            stationedFleet = mergeShips(it.stationedFleet, load.escorts)
                        ) else it
                    },
                    flagshipLoads = state.flagshipLoads - load
                )
            }
            state = launchFleetLocked(
                state,
                now,
                LaunchFleetRequest(
                    originPlanetId = preset.homePlanetId,
                    targetPlanetId = request.targetPlanetId,
                    missionType = request.missionType,
                    ships = preset.ships,
                    troops = preset.troops,
                    cargo = preset.cargo
                )
            )
        }
        state
    }

    /**
     * Изменить активные таймеры.
     * deltaMs может быть отрицательным; reset=true завершает активные таймеры.
     */
    suspend fun adminAdjustTimers(
        planetId: String?,
        deltaMs: Long,
        reset: Boolean
    ): GameState = adminQaHandler.adminAdjustTimers(planetId, deltaMs, reset)

    /**
     * [V63g] QA-пресет «Мидгейм» (только DEV MENU): выставляет ШТАБ домашней планеты
     * не ниже ур. 4 (открывает чип `ВАРП-МАЯК · ПОСТРОИТЬ`) и добавляет 3 подряд
     * завершённых записи верфи `SHIP_BUILT` в журнал для проверки группировки `N ШТ.`.
     */
    suspend fun adminApplyQaMidgamePreset(
        planetId: String? = null
    ): GameState = adminQaHandler.adminApplyQaMidgamePreset(planetId)

    /**
     * Запланировать пиратский налёт на выбранную планету (только dev/admin).
     * При [arrivalDelayMs] > 0 создаёт видимый [ActiveRaid] с предупреждением и обратным
     * отсчётом до прибытия; при `0` рассчитывает прибытие мгновенно.
     */
    suspend fun adminTriggerRaid(
        planetId: String? = null,
        arrivalDelayMs: Long = 30_000L
    ): GameState = adminQaHandler.adminTriggerRaid(planetId, arrivalDelayMs)

    // ---------------------------------------------------------------------------------------------
    // Отправка флота
    // ---------------------------------------------------------------------------------------------

    private fun launchFleetLocked(current: GameState, now: Long, request: LaunchFleetRequest): GameState {
        val origin = current.requireOwnedPlanet(request.originPlanetId)
        val targetPlanet = current.planet(request.targetPlanetId)
        val targetAnomaly = if (targetPlanet == null) current.anomaly(request.targetPlanetId) else null

        when {
            targetPlanet != null -> {
                if (origin.id == targetPlanet.id) {
                    throw GameException(GameErrorCode.INVALID_REQUEST, "Флот не может лететь на свою же планету")
                }
                when (request.missionType) {
                    MissionType.COLONIZE -> {
                        if (targetPlanet.ownerId != null) {
                            throw GameException(GameErrorCode.INVALID_REQUEST, "Колонизировать можно только нейтральную планету")
                        }
                    }
                    MissionType.DEPLOY -> {
                        if (targetPlanet.ownerId != current.player.id) {
                            throw GameException(GameErrorCode.INVALID_REQUEST, "Переброска возможна только на свои планеты")
                        }
                    }
                    MissionType.ATTACK -> {
                        if (targetPlanet.ownerId == current.player.id) {
                            throw GameException(GameErrorCode.INVALID_REQUEST, "Нельзя атаковать собственную колонию")
                        }
                        current.ensureAttackAllowed(targetPlanet, balanceConfig)
                    }
                    MissionType.SPY -> {
                        if (targetPlanet.ownerId == current.player.id) {
                            throw GameException(GameErrorCode.INVALID_REQUEST, "Нельзя отправлять разведку на собственную колонию")
                        }
                    }
                    else -> Unit
                }
            }

            targetAnomaly != null -> {
                if (!targetAnomaly.isActiveAt(now)) {
                    throw GameException(
                        GameErrorCode.ANOMALY_EXPIRED,
                        "Аномалия ${targetAnomaly.id} уже исчезла"
                    )
                }
                if (request.missionType != MissionType.ATTACK) {
                    throw GameException(
                        GameErrorCode.INVALID_REQUEST,
                        "На аномалию отправляют только боевой флот (ATTACK)"
                    )
                }
                if (targetAnomaly.requiredShipClasses.isNotEmpty()) {
                    val present = request.ships.keys.map { it.hull }.toSet()
                    val missing = targetAnomaly.requiredShipClasses.filter { it !in present }
                    if (missing.isNotEmpty()) {
                        throw GameException(
                            GameErrorCode.INVALID_REQUEST,
                            "Для сигнала нужны корабли: ${missing.joinToString { it.displayName }}"
                        )
                    }
                }
            }

            else -> throw GameException(
                GameErrorCode.NOT_FOUND,
                "Цель ${request.targetPlanetId} не найдена"
            )
        }

        // Нулевые/отрицательные записи (промежуточное состояние сборки) игнорируем,
        // чтобы не выдавать ложное красное сообщение.
        if (request.ships.isEmpty() || request.ships.values.all { it <= 0 }) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флот должен содержать хотя бы один корабль")
        }

        val ships = normalizeFleet(request.ships)
        val availableShips = normalizeFleet(origin.stationedFleet)
        ships.forEach { (ship, count) ->
            val available = availableShips[ship] ?: 0
            if (available < count) {
                throw GameException(
                    GameErrorCode.FLEET_UNAVAILABLE,
                    "На планете только $available ${ship.id}, запрошено $count"
                )
            }
        }
        // [V62e-7a] Переброска флагмана на свою колонию забирает ангар
        // (эскорт и погруженный десант) с собой, а не оставляет его на орбите.
        val relocationCarrier = if (
            request.missionType == MissionType.DEPLOY &&
            targetPlanet != null &&
            targetPlanet.ownerId == current.player.id &&
            MissionRules.hasFlagship(ships)
        ) {
            FlagshipOps.carrierOf(ships)
        } else {
            null
        }
        val relocationLoad = relocationCarrier?.let { carrier ->
            current.flagshipLoads.firstOrNull {
                it.planetId == origin.id && it.flagship.id == carrier.id
            }
        }
        val missionShips = if (relocationLoad != null) mergeShips(ships, relocationLoad.escorts) else ships
        val missionTroops = if (
            relocationLoad != null && request.troops.values.none { it > 0 }
        ) {
            relocationLoad.troops.filterValues { it > 0 }
        } else {
            request.troops
        }
        val nextFlagshipLoads = if (relocationLoad != null) {
            current.flagshipLoads.filterNot {
                it.planetId == origin.id && it.flagship.id == relocationCarrier?.id
            }
        } else {
            current.flagshipLoads
        }
        missionTroops.forEach { (troop, count) ->
            val available = origin.garrison[troop] ?: 0
            if (available < count) {
                throw GameException(
                    GameErrorCode.FLEET_UNAVAILABLE,
                    "На планете только $available ${troop.name}, запрошено $count"
                )
            }
        }

        val cargo = request.cargo
        if (!origin.resources.covers(cargo)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "На планете недостаточно груза для погрузки"
            )
        }
        val targetSystemId = targetPlanet?.systemId ?: requireNotNull(targetAnomaly).systemId
        val isInterSystem = origin.systemId != targetSystemId
        val isPeacefulAnomaly = targetAnomaly != null && targetAnomaly.isPeaceful
        val hasTroops = request.troops.values.any { it > 0 }
        val isCombatAssault = request.missionType == MissionType.ATTACK && !isPeacefulAnomaly

        // Бой на планете или охраняемой аномалии начинается только с флагманом-авианосцем;
        // мирные/исследовательские сигналы доступны лёгким кораблям (перехватчик/транспорт)
        // без авианосца. Транспорт не входит в боевой штурм.
        if (isCombatAssault && !MissionRules.hasFlagship(missionShips)) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Для боя нужен флагман: включите в состав авианосец"
            )
        }
        if (isCombatAssault && missionShips.any { it.key.hull == ShipClass.CARGO }) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Транспорт не участвует в боевом штурме — оставьте его для грузов и снабжения"
            )
        }
        // Повреждённый аварийным варпом флагман не выходит в бой и не
        // перебрасывается на другую колонию, пока идёт ремонт.
        if (isCombatAssault || request.missionType == MissionType.DEPLOY) {
            val damagedCarrier = FlagshipOps.blockedCombatCarrier(current, origin.id, missionShips, now)
            if (damagedCarrier != null) {
                val condition = FlagshipConditions.of(current.player, origin.id, damagedCarrier)
                throw GameException(
                    GameErrorCode.FLAGSHIP_DAMAGED,
                    "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА: флагман ${damagedCarrier.hull.displayName} повреждён (" +
                        "${condition.damagePercent}%) и не может вылетать/перебрасываться: сначала завершите ремонт"
                )
            }
        }
        // Мирный сигнал без флагмана: быстрый отряд — строго перехватчики.
        // С носителем в составе можно лететь любым боевым флотом.
        if (isPeacefulAnomaly && !MissionRules.hasFlagship(missionShips)) {
            val forbidden = missionShips.keys
                .filter { !FleetLoadout.isPeacefulSignalHull(it.hull) }
                .map { it.hull }
                .distinct()
            if (forbidden.isNotEmpty()) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Без носителя на мирный сигнал летят только перехватчики: уберите " +
                        forbidden.joinToString { it.displayName }
                )
            }
        }
        if (request.missionType == MissionType.COLONIZE) {
            if ((isInterSystem || hasTroops) && !MissionRules.hasFlagship(missionShips)) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Для межсистемной колонизации и перевозки десанта нужен авианосец"
                )
            }
            if (missionShips.none { it.key.hull == ShipClass.CARRIER || it.key.hull == ShipClass.CARGO }) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Для колонизации нужен авианосец или транспортный корабль"
                )
            }
        }

        val cargoCapacity = missionShips.entries.sumOf { (ship, count) ->
            ship.stats.cargoCapacity * count
        }
        if (cargo.totalUnits > cargoCapacity + Resources.EPSILON) {
            throw GameException(
                GameErrorCode.CARGO_CAPACITY_EXCEEDED,
                "Трюм ${cargo.totalUnits} больше вместимости $cargoCapacity"
            )
        }

        val troopWeight: (TroopType) -> Int = { troop ->
            when (troop) {
                TroopType.INFANTRY -> 1
                TroopType.MECH -> 4
                TroopType.SIEGE_TANK -> 10
            }
        }
        val requestedTroopLoad = missionTroops.entries.sumOf { (troop, count) -> troopWeight(troop) * count }
        val troopCapacity = missionShips.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count }
        if (requestedTroopLoad > troopCapacity + 1e-9) {
            throw GameException(
                GameErrorCode.TROOP_CAPACITY_EXCEEDED,
                "Десант $requestedTroopLoad больше вместимости $troopCapacity"
            )
        }

        // Дистанция считается по реальным 2D-координатам (x, y) внутри системы
        // и 3-сегментному маршруту с варпом по координатам систем (gx, gy).
        val originCoords = current.planetLocalCoords(origin)
        val targetCoords = when {
            targetPlanet != null -> current.planetLocalCoords(targetPlanet)
            else -> current.anomalyLocalCoords(requireNotNull(targetAnomaly))
        }
        val dist = current.system(origin.systemId)?.let { from ->
            current.system(targetSystemId)?.let { to ->
                Economy.distanceUnits(from, originCoords, to, targetCoords)
            }
        } ?: Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
        val baseTravelSeconds = if (targetAnomaly != null || request.missionType == MissionType.SPY) {
            // Разведка и PvE-сигналы используют ускоренный маршрут из BalanceConfig.
            Economy.anomalyTravelSeconds(dist, missionShips, current.player.faction, balanceConfig, current.techTree)
        } else {
            Economy.travelSeconds(dist, missionShips, current.player.faction, balanceConfig, current.techTree)
        }
        // Ветеранский ранг флагмана ускоряет перелёт (только прикладной бонус).
        val veteranSeconds = FlagshipVeterancy.travelSecondsFor(
            state = current,
            originPlanetId = origin.id,
            ships = missionShips,
            baseSeconds = baseTravelSeconds,
            rules = balanceConfig.flagshipVeteran
        )
        // Варп-маяки в ОБЕИХ системах дают короткий коридор (−38%).
        // Один маяк или повреждённый маяк ускорения не дают.
        val beaconFactor = WarpBeaconOps.travelTimeFactor(
            state = current,
            fromSystemId = origin.systemId,
            toSystemId = targetSystemId,
            rules = balanceConfig.warpBeacons
        )
        val travelSeconds = if (beaconFactor < 1.0) {
            (veteranSeconds * beaconFactor).toLong()
                .coerceAtLeast(balanceConfig.missions.minTravelSeconds.coerceAtLeast(1L))
        } else {
            veteranSeconds
        }
        val arrivalTime = now + travelSeconds * 1000L

        val remainingFleet = availableShips.mapValues { (ship, total) -> total - (ships[ship] ?: 0) }
            .filterValues { it > 0 }
        val remainingGarrison = origin.garrison.mapValues { (troop, total) ->
            total - (missionTroops[troop] ?: 0)
        }.filterValues { it > 0 }

        val targetDisplayName = targetAnomaly?.type?.displayName ?: targetPlanet?.name
        val mission = FleetMission(
            missionId = missionIdFactory(),
            ownerId = current.player.id,
            originPlanetId = origin.id,
            targetPlanetId = targetPlanet?.id,
            missionType = request.missionType,
            ships = missionShips,
            troops = missionTroops,
            cargo = cargo,
            departureTime = now,
            arrivalTime = arrivalTime,
            status = MissionStatus.IN_TRANSIT,
            targetAnomalyId = targetAnomaly?.id,
            targetName = targetDisplayName,
            targetSystemId = targetSystemId
        )

        // [V63g] Мирные аномалии пишутся в стартовый журнал как `РАЗВЕДКА: <название>`,
        // совпадая с бейджем полёта и итоговой записью `ANOMALY_SCOUTED`.
        val launchTitle = if (isPeacefulAnomaly) {
            "РАЗВЕДКА: ${(targetDisplayName ?: targetSystemId).uppercase()}"
        } else {
            "${request.missionType.displayName.uppercase()}: ${targetDisplayName ?: targetSystemId}"
        }
        return current
            .replacePlanet(
                origin.copy(
                    resources = origin.resources - cargo,
                    stationedFleet = remainingFleet,
                    garrison = remainingGarrison
                )
            )
            .copy(
                fleets = current.fleets + mission,
                flagshipLoads = nextFlagshipLoads,
                // Отметка для пролога: шаг «разведка» не откатывается после возврата.
                player = current.player.copy(hasDispatchedFleet = true),
                empireEvents = (current.empireEvents + EmpireEvent(
                    id = "evt_${UUID.randomUUID()}",
                    timestamp = now,
                    kind = EmpireEventKind.FLEET_LAUNCHED,
                    title = launchTitle,
                    detail = "ИЗ ${origin.name.uppercase()} · ${missionShips.values.sum()} КОР. · ${travelSeconds}С",
                    planetId = origin.id,
                    anomalyId = targetAnomaly?.id
                )).takeLast(80)
            )
    }

    // ---------------------------------------------------------------------------------------------
    // Время и начисления
    // ---------------------------------------------------------------------------------------------

    /**
     * «Догоняет» состояние до [now]:
     *  1. Для каждой планеты кусочно начисляет добычу, разбивая интервал в моменты
     *     завершения строек (иначе улучшенная шахта давала бы новый доход за всё
     *     прошедшее время, включая период до своего завершения).
     *  2. Завершает стройки и заказы производства (корабли/десант).
     *  3. Удаляет истёкшие PvE-аномалии.
     *  4. Обрабатывает флоты: бой по прибытии, возврат выживших домой.
     *
     * Бой считается здесь же, поэтому исход не зависит от того, был ли клиент
     * онлайн в момент прибытия: он просто увидит готовый BattleReport и реплей.
     */
    private fun advance(state: GameState, realNow: Long, extraElapsedMs: Long = 0L): GameState {
        // Масштабирование игрового времени для ускоренной отладки: прошедшее
        // реальное время умножается на timeScale. При timeScale == 1 поведение
        // полностью совпадает с обычным.
        val scale = timeScale.coerceAtLeast(0.1)
        val previousRealNow = lastRealNow
        lastRealNow = realNow
        // Ограничиваем реальное dt за кадр, чтобы после сворачивания/паузы
        // или резкой смены множителя не проматывать симуляцию на часы.
        // Дельта берётся от предыдущего вызова, а не от serverTimestamp: игровое
        // время может законно опережать реальные часы (ускорение симуляции).
        // Потолок dt — тот же размер чанка из BalanceConfig (10 минут
        // дублировали константой в сервере — убрано).
        val realDelta = (realNow - previousRealNow).coerceIn(0L, balanceConfig.offline.chunkMs)
        if (realDelta <= 0L && extraElapsedMs <= 0L) return state
        val now = state.serverTimestamp + (realDelta.toDouble() * scale).toLong() +
            (extraElapsedMs * scale).toLong()
        // Защита от перевода часов назад: время вперёд не идёт, состояние не откатываем.
        if (now <= state.serverTimestamp) return state

        // 1. Экономика и очереди производства.
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        state.planets.forEach { planet ->
            val planetTechTree = if (planet.ownerId == state.player.id) state.techTree else TechTreeState()
            planets[planet.id] = advancePlanet(
                planet = planet,
                faction = state.player.faction,
                from = state.serverTimestamp,
                now = now,
                techTree = planetTechTree,
                worldSeed = state.worldSeed,
            )
        }

        // 2. Аномалии живут ограниченное время.
        val anomalies = state.anomalies.associateBy { it.id }.toMutableMap()
        anomalies.entries.removeAll { !it.value.isActiveAt(now) }

        val reports = state.battleReports.toMutableList()
        var player = state.player
        // Пассивный доход stellarCredits от торговых узлов.
        val elapsedSeconds = ((now - state.serverTimestamp) / 1000L).coerceAtLeast(0L)
        val tradeHubLevels = state.planets
            .filter { it.ownerId == state.player.id }
            .sumOf { planet -> planet.slots.filter { it.type == BuildingType.TRADE_HUB }.sumOf { it.level } }
        if (elapsedSeconds > 0L && tradeHubLevels > 0) {
            player = player.copy(stellarCredits = player.stellarCredits + elapsedSeconds * tradeHubLevels.toLong())
        }
        val ownedCosmetics = state.ownedCosmetics.toMutableSet()
        val resolvedFleets = mutableListOf<FleetMission>()
        val flagshipLoads = state.flagshipLoads.toMutableList()
        // Отчёты разведки, собранные на орбите в этом тике.
        val spyReportsToAdd = mutableMapOf<String, SpyReport>()
        // Новые записи журнала событий империи за этот тик.
        val empireEventsToAdd = mutableListOf<EmpireEvent>()
        // Цитадели, зачищенные в этом тике: удаляются одним проходом в конце.
        val clearedCitadels = mutableSetOf<String>()

        /** Отправляет выживших обратно на планету-источник (или закрывает миссию). */
        fun scheduleReturn(
            mission: FleetMission,
            ships: Map<ShipType, Int>,
            troops: Map<TroopType, Int>,
            targetSystemId: String?,
            targetOrbit: Int,
            cargoReturn: Resources? = null
        ) {
            val returnCargo = cargoReturn ?: mission.cargo
            // Кораблей не осталось — лететь некому, миссия закрывается.
            // Из боя сюда не попадают: победить на орбите без живых кораблей
            // нельзя, поэтому десант не высаживается, а выживших кораблей нет.
            if (ships.isEmpty()) return
            val seconds = run {
                val origin = state.planet(mission.originPlanetId)
                val destSystemId = targetSystemId ?: mission.targetSystemId
                val from = origin?.let { state.system(it.systemId) }
                val to = destSystemId?.let { state.system(it) }
                val dist = if (origin != null && from != null && to != null) {
                    val originCoords = state.planetLocalCoords(origin)
                    val targetCoords = mission.targetPlanetId?.let { state.planet(it)?.let { p -> state.planetLocalCoords(p) } }
                        ?: mission.targetAnomalyId?.let { state.anomaly(it)?.let { a -> state.anomalyLocalCoords(a) } }
                        ?: (OrbitalMotion.radius(targetOrbit).toDouble() to 0.0)
                    Economy.distanceUnits(from, originCoords, to, targetCoords)
                } else {
                    Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
                }
                if (mission.targetAnomalyId != null || mission.missionType == MissionType.SPY) {
                    Economy.anomalyTravelSeconds(dist, ships, state.player.faction, balanceConfig, state.techTree)
                } else {
                    Economy.travelSeconds(dist, ships, state.player.faction, balanceConfig, state.techTree)
                }
            }
            resolvedFleets += mission.copy(
                ships = ships,
                troops = troops,
                cargo = cargoReturn ?: mission.cargo,
                status = MissionStatus.RETURNING,
                // Обратный рейс идёт по тому же маршруту и тоже с анимацией на карте.
                // [V24-19] Минимум 1 с: возврат всегда виден как перелёт, а не телепорт.
                orbitStartedAt = 0L,
                orbitEndsAt = 0L,
                departureTime = now,
                arrivalTime = now + seconds.coerceAtLeast(1L) * 1000L
            )
        }

        for (mission in state.fleets) {
            // --- Обратный рейс: выжившие возвращаются на планету-источник ---
            if (mission.status == MissionStatus.RETURNING) {
                if (now < mission.arrivalTime) {
                    resolvedFleets += mission
                    continue
                }
                val home = planets[mission.originPlanetId]
                val homeIsOurs = home != null && home.ownerId == state.player.id
                val berth = if (homeIsOurs) home else state.ownedBerth(mission.originPlanetId)
                if (home != null && !homeIsOurs && berth != null) {
                    // База потеряна, пока флот был в рейде: корабли, десант и груз
                    // не отдаются врагу и не телепортируются — флот идёт на
                    // ближайшую свою планету своим обычным ходом.
                    val seconds = state.travelSecondsBetween(
                        balanceConfig = balanceConfig,
                        originPlanetId = berth.id,
                        targetSystemId = home.systemId,
                        targetOrbit = home.orbit,
                        ships = mission.ships,
                        accelerated = mission.targetAnomalyId != null || mission.missionType == MissionType.SPY
                    )
                    resolvedFleets += mission.copy(
                        originPlanetId = berth.id,
                        status = MissionStatus.RETURNING,
                        departureTime = now,
                        arrivalTime = now + seconds * 1000L
                    )
                    continue
                }
                val landing = if (homeIsOurs) home else berth
                if (landing != null) {
                    val returningCarrier = FlagshipOps.carrierOf(mission.ships)
                    val orbitalShips: Map<ShipType, Int>
                    if (returningCarrier != null) {
                        val existingLoad = flagshipLoads.firstOrNull {
                            it.planetId == landing.id && it.flagship.id == returningCarrier.id
                        }
                        val hangarMap = existingLoad?.escorts.orEmpty().toMutableMap()
                        val orbitalMap = mutableMapOf<ShipType, Int>()
                        val capacity = FlagshipHangar.capacitySlots(returningCarrier.tier)
                        var used = FlagshipHangar.usedSlots(hangarMap)
                        // Детерминированный порядок заполнения ангара при возврате:
                        // пригодный эскорт возвращается в ангар флагмана в пределах capacitySlots,
                        // а переполнение и носитель/транспорт — в stationedFleet на орбиту.
                        val sortedEntries = mission.ships.entries
                            .filter { it.value > 0 }
                            .sortedWith(
                                compareByDescending<Map.Entry<ShipType, Int>> { FlagshipHangar.slotCost(it.key) }
                                    .thenBy { it.key.id }
                            )
                        for ((ship, count) in sortedEntries) {
                            if (ship.hull == ShipClass.CARRIER || !FlagshipHangar.isHangarCapable(ship)) {
                                orbitalMap[ship] = (orbitalMap[ship] ?: 0) + count
                                continue
                            }
                            val slotCost = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                            val fitCount = ((capacity - used).coerceAtLeast(0) / slotCost).coerceAtMost(count)
                            if (fitCount > 0) {
                                hangarMap[ship] = (hangarMap[ship] ?: 0) + fitCount
                                used += fitCount * slotCost
                            }
                            val overflow = count - fitCount
                            if (overflow > 0) {
                                orbitalMap[ship] = (orbitalMap[ship] ?: 0) + overflow
                            }
                        }
                        val mergedLoadTroops = mergeTroops(existingLoad?.troops.orEmpty(), mission.troops)
                        flagshipLoads.removeAll {
                            it.planetId == landing.id && it.flagship.id == returningCarrier.id
                        }
                        val cleanEscorts = hangarMap.filterValues { it > 0 }
                        if (cleanEscorts.isNotEmpty() || mergedLoadTroops.isNotEmpty()) {
                            flagshipLoads += FlagshipLoad(
                                planetId = landing.id,
                                flagship = returningCarrier.blueprint,
                                escorts = cleanEscorts,
                                troops = mergedLoadTroops,
                                updatedAt = now
                            )
                        }
                        orbitalShips = orbitalMap
                    } else {
                        orbitalShips = mission.ships
                    }
                    planets[landing.id] = landing.copy(
                        stationedFleet = mergeShips(landing.stationedFleet, orbitalShips),
                        garrison = mergeTroops(landing.garrison, mission.troops),
                        // Груз, взятый в рейд, возвращается домой.
                        resources = landing.resources + mission.cargo
                    )
                }
                // Долетевшая обратная миссия выполнена и удаляется из списка.
                val sortedReturning = mission.ships.entries
                    .filter { it.value > 0 }
                    .sortedWith(
                        compareByDescending<Map.Entry<ShipType, Int>> { it.key.hull == ShipClass.CARRIER }
                            .thenBy { it.key.hull.ordinal }
                            .thenBy { it.key.tier.ordinal }
                    )
                val landingName = landing?.name?.takeIf { it.isNotBlank() }?.uppercase()
                val returnTitle = if (landingName != null) {
                    "ФЛОТ ВЕРНУЛСЯ · $landingName"
                } else {
                    "ФЛОТ ВЕРНУЛСЯ"
                }
                val shipsSummary = sortedReturning.joinToString(" · ") { "${it.key.hull.displayName} ×${it.value}" }
                val cargoParts = buildList {
                    if (mission.cargo.metal > 0.5) add("+${mission.cargo.metal.toLong()} MTL")
                    if (mission.cargo.gas > 0.5) add("+${mission.cargo.gas.toLong()} GAS")
                    if (mission.cargo.crystals > 0.5) add("+${mission.cargo.crystals.toLong()} CRY")
                }
                val returnDetail = buildList {
                    if (shipsSummary.isNotBlank()) add(shipsSummary)
                    if (cargoParts.isNotEmpty()) add("ГРУЗ: ${cargoParts.joinToString(" ")}")
                }.joinToString(" · ")
                empireEventsToAdd += EmpireEvent(
                    id = "evt_${UUID.randomUUID()}",
                    timestamp = now,
                    kind = EmpireEventKind.FLEET_RETURNED,
                    title = returnTitle,
                    detail = returnDetail,
                    planetId = landing?.id ?: mission.originPlanetId
                )
                continue
            }

            if (now < mission.arrivalTime) {
                resolvedFleets += mission
                continue
            }

            // [V62e-7a] Переброска флагмана на свою колонию — чистый перелёт:
            // по прибытии сразу встаём на орбиту цели без «орбитальной процедуры»,
            // а эскорт и десант остаются на борту (см. ветку DEPLOY ниже).
            val isFlagshipRelocation = mission.missionType == MissionType.DEPLOY &&
                MissionRules.hasFlagship(mission.ships)
            // --- Прибытие: флот выходит на орбиту цели и отрабатывает процедуру ---
            if (mission.status == MissionStatus.IN_TRANSIT) {
                if (!isFlagshipRelocation) {
                    resolvedFleets += mission.copy(
                        status = MissionStatus.ARRIVED,
                        orbitStartedAt = mission.arrivalTime,
                        orbitEndsAt = mission.arrivalTime + MissionRules.orbitProcedureMs(mission, balanceConfig)
                    )
                    continue
                }
            }
            val orbitStartedAt = if (mission.orbitStartedAt > 0L) mission.orbitStartedAt else mission.arrivalTime
            val orbitEndsAt = if (isFlagshipRelocation) {
                mission.arrivalTime
            } else if (mission.orbitEndsAt > orbitStartedAt) {
                mission.orbitEndsAt
            } else {
                mission.arrivalTime + MissionRules.orbitProcedureMs(mission, balanceConfig)
            }
            val orbitMission = mission.copy(
                status = if (isFlagshipRelocation) MissionStatus.ARRIVED else mission.status,
                orbitStartedAt = orbitStartedAt,
                orbitEndsAt = orbitEndsAt
            )
            // Процедура ещё идёт: флот висит на орбите, ничего не «схлопывается».
            if (!isFlagshipRelocation && now < orbitEndsAt) {
                resolvedFleets += orbitMission
                continue
            }

            val targetAnomaly = orbitMission.targetAnomalyId?.let { anomalies[it] }
            val targetPlanet = orbitMission.targetPlanetId?.let { planets[it] }

            when {
                // --- Штурм пиратской цитадели в межзвёздном пространстве ---
                orbitMission.targetCitadelId != null -> {
                    val citadel = state.pirateCitadels
                        .firstOrNull { it.id == orbitMission.targetCitadelId }
                    if (citadel == null || !citadel.isActiveAt(now)) {
                        // Цитадель исчезла, пока флот летел: возвращаемся без награды.
                        scheduleReturn(orbitMission, orbitMission.ships, orbitMission.troops, null, targetOrbit = 0)
                        continue
                    }
                    val guard = PirateCitadelOps.guardFleet(citadel)
                    val seed = battleSeed(orbitMission)
                    val resolution = combatEngine.resolve(
                        BattleSetup(
                            planet = citadel.asBattlePlanet(guard),
                            attacker = BattleForce(
                                playerId = state.player.id,
                                faction = state.player.faction,
                                ships = orbitMission.ships,
                                troops = orbitMission.troops,
                                cosmetics = state.player.cosmetics,
                                defenseMultiplier = TechTree.defenseMultiplier(state.techTree)
                            ),
                            defenderPlayerId = SpaceAnomaly.PIRATE_OWNER_ID,
                            defenderFaction = Faction.PIRATES,
                            seed = seed,
                            damageRules = balanceConfig.battleDamage,
                            operationKind = BattleOperationKind.PIRATE_RAID
                        )
                    )
                    var report = resolution.report
                    val wonCitadel = report.winnerId == state.player.id
                    if (wonCitadel) {
                        val rawLoot = citadel.rewardResources
                        report = report.copy(
                            lootedResources = rawLoot,
                            rewardVoidCores = citadel.rewardVc.coerceAtLeast(0L)
                        )
                        // Трофеи идут на планету-источник сразу: их нельзя
                        // потерять на обратном пути.
                        planets[orbitMission.originPlanetId]?.let { origin ->
                            planets[origin.id] = origin.copy(resources = origin.resources + rawLoot)
                        }
                        player = player.copy(voidCores = player.voidCores + citadel.rewardVc.coerceAtLeast(0L))
                        player = FlagshipVeterancy.award(
                            state = state.copy(player = player),
                            planetId = orbitMission.originPlanetId,
                            ships = orbitMission.ships,
                            xp = citadel.bonusFlagshipXp.coerceAtLeast(0),
                            rules = balanceConfig.flagshipVeteran
                        ).player
                        clearedCitadels += citadel.id
                        empireEventsToAdd += EmpireEvent(
                            id = "evt_${UUID.randomUUID()}",
                            timestamp = now,
                            kind = EmpireEventKind.ANOMALY_RAIDED,
                            title = "ЦИТАДЕЛЬ ВЗЯТА: ${citadel.name.uppercase()}",
                            detail = "ПОБЕДА · +${rawLoot.metal.toInt()} MTL · +${rawLoot.crystals.toInt()} CRY · +${citadel.rewardVc} VC · +${citadel.bonusFlagshipXp} XP",
                            planetId = orbitMission.originPlanetId,
                            battleId = report.battleId
                        )
                    } else {
                        // Поражение: флагман уходит аварийным варпом, цитадель остаётся.
                        val battleSnapshot = state.copy(planets = planets.values.toList(), player = player)
                        val warp = FlagshipOps.applyEmergencyWarp(
                            state = battleSnapshot,
                            report = report,
                            originPlanetId = orbitMission.originPlanetId,
                            battleSystemId = PirateCitadel.DEEP_SPACE_SYSTEM_ID,
                            committedShips = orbitMission.ships,
                            rules = balanceConfig.flagshipRepair,
                            veteran = balanceConfig.flagshipVeteran
                        )
                        warp.destination?.let { refuge ->
                            report = warp.report
                            player = warp.state.player
                            warp.state.planets.firstOrNull { it.id == refuge.id }?.let { planets[refuge.id] = it }
                            empireEventsToAdd += EmpireEvent(
                                id = "evt_${UUID.randomUUID()}",
                                timestamp = now,
                                kind = EmpireEventKind.BATTLE_LOST,
                                title = "АВАРИЙНЫЙ ВАРП: ${refuge.name.uppercase()}",
                                detail = warp.message.uppercase(),
                                planetId = refuge.id,
                                battleId = report.battleId
                            )
                        }
                        empireEventsToAdd += EmpireEvent(
                            id = "evt_${UUID.randomUUID()}",
                            timestamp = now,
                            kind = EmpireEventKind.ANOMALY_FAILED,
                            title = "ШТУРМ ПРОВАЛЕН: ${citadel.name.uppercase()}",
                            detail = "ОТСТУПЛЕНИЕ",
                            planetId = orbitMission.originPlanetId,
                            battleId = report.battleId
                        )
                    }
                    reports += report
                    scheduleReturn(
                        orbitMission,
                        report.survivingAttackerShips,
                        report.survivingAttackerTroops,
                        null,
                        targetOrbit = 0
                    )
                }

                // --- PvE: рейд на аномалию ---
                orbitMission.targetAnomalyId != null -> {
                    if (targetAnomaly == null) {
                        // Аномалия истекла, пока флот летел: возвращаемся без награды.
                        scheduleReturn(
                            orbitMission,
                            orbitMission.ships,
                            orbitMission.troops,
                            state.systemIdOf(orbitMission.targetAnomalyId),
                            targetOrbit = 0
                        )
                        continue
                    }

                    // Мирный сигнал (без охраны): без боя, сразу награда/сбор.
                    if (targetAnomaly.isPeaceful) {
                        val peacefulLoot = FlagshipVeterancy.lootResources(
                            targetAnomaly.rewardResources,
                            FlagshipVeterancy.lootMultiplier(
                                state,
                                orbitMission.originPlanetId,
                                orbitMission.ships,
                                balanceConfig.flagshipVeteran
                            )
                        )
                        planets[orbitMission.originPlanetId]?.let { origin ->
                            planets[origin.id] = origin.copy(
                                resources = origin.resources + peacefulLoot
                            )
                        }
                        player = player.copy(voidCores = player.voidCores + targetAnomaly.guaranteedVoidCores)
                        anomalies.remove(targetAnomaly.id)
                        empireEventsToAdd += EmpireEvent(
                            id = "evt_${UUID.randomUUID()}",
                            timestamp = now,
                            kind = EmpireEventKind.ANOMALY_SCOUTED,
                            title = "РАЗВЕДКА: ${targetAnomaly.type.displayName.uppercase()}",
                            detail = "+${peacefulLoot.metal.toInt()} MTL · +${peacefulLoot.gas.toInt()} GAS · +${peacefulLoot.crystals.toInt()} CRY · +${targetAnomaly.guaranteedVoidCores} VC",
                            planetId = orbitMission.originPlanetId,
                            anomalyId = targetAnomaly.id
                        )
                        scheduleReturn(
                            orbitMission,
                            orbitMission.ships,
                            orbitMission.troops,
                            targetAnomaly.systemId,
                            targetOrbit = 0
                        )
                        continue
                    }

                    val seed = battleSeed(orbitMission)
                    val resolution = combatEngine.resolve(
                        BattleSetup(
                            planet = targetAnomaly.asBattlePlanet(),
                            attacker = BattleForce(
                                playerId = state.player.id,
                                faction = state.player.faction,
                                ships = orbitMission.ships,
                                troops = orbitMission.troops,
                                cosmetics = state.player.cosmetics,
                                defenseMultiplier = TechTree.defenseMultiplier(state.techTree)
                            ),
                            defenderPlayerId = SpaceAnomaly.PIRATE_OWNER_ID,
                            defenderFaction = targetAnomaly.guardFaction,
                            seed = seed,
                            damageRules = balanceConfig.battleDamage,
                            operationKind = if (targetAnomaly.type == AnomalyType.PIRATE_AMBUSH) {
                                BattleOperationKind.PIRATE_RAID
                            } else {
                                BattleOperationKind.ANOMALY_BATTLE
                            }
                        )
                    )
                    val rawReport = resolution.report
                    val wonAnomaly = rawReport.winnerId == state.player.id
                    // [V63e] Единый расчёт реально начисленных трофеев (с ветеранским
                    // модификатором флагмана) используется в BattleReport, начислении
                    // на склад и в записи ЖУРНАЛА СОБЫТИЙ — цифры строго совпадают.
                    val combatLoot = if (wonAnomaly) {
                        FlagshipVeterancy.lootResources(
                            targetAnomaly.rewardResources,
                            FlagshipVeterancy.lootMultiplier(
                                state,
                                orbitMission.originPlanetId,
                                orbitMission.ships,
                                balanceConfig.flagshipVeteran
                            )
                        )
                    } else {
                        Resources()
                    }
                    var report = if (wonAnomaly) {
                        rawReport.copy(
                            lootedResources = combatLoot,
                            rewardVoidCores = targetAnomaly.guaranteedVoidCores
                        )
                    } else {
                        rawReport
                    }
                    // Провал рейда: флагман уходит аварийным варпом на ближайшую
                    // свою колонию, а не пропадает навсегда.
                    if (!wonAnomaly) {
                        val battleSnapshot = state.copy(
                            planets = planets.values.toList(),
                            player = player
                        )
                        val warp = FlagshipOps.applyEmergencyWarp(
                            state = battleSnapshot,
                            report = report,
                            originPlanetId = orbitMission.originPlanetId,
                            battleSystemId = targetAnomaly.systemId,
                            committedShips = orbitMission.ships,
                            rules = balanceConfig.flagshipRepair,
                            veteran = balanceConfig.flagshipVeteran
                        )
                        warp.destination?.let { refuge ->
                            report = warp.report
                            player = warp.state.player
                            warp.state.planets.firstOrNull { it.id == refuge.id }?.let { planets[refuge.id] = it }
                            empireEventsToAdd += EmpireEvent(
                                id = "evt_${UUID.randomUUID()}",
                                timestamp = now,
                                kind = EmpireEventKind.BATTLE_LOST,
                                title = "АВАРИЙНЫЙ ВАРП: ${refuge.name.uppercase()}",
                                detail = warp.message.uppercase(),
                                planetId = refuge.id,
                                battleId = report.battleId
                            )
                        }
                    }
                    reports += report

                    if (wonAnomaly) {
                        // Награда начисляется сразу на планету-источник, чтобы её
                        // нельзя было потерять вместе с флотом на обратном пути.
                        // Ветеранский ранг флагмана уже применён к `combatLoot`.
                        planets[orbitMission.originPlanetId]?.let { origin ->
                            planets[origin.id] = origin.copy(
                                resources = origin.resources + combatLoot
                            )
                        }
                        player = player.copy(voidCores = player.voidCores + targetAnomaly.guaranteedVoidCores)
                        // Опыт за победу над боевой аномалией.
                        player = FlagshipVeterancy.award(
                            state = state.copy(player = player),
                            planetId = orbitMission.originPlanetId,
                            ships = orbitMission.ships,
                            xp = balanceConfig.flagshipVeteran.xpBattleWin,
                            rules = balanceConfig.flagshipVeteran
                        ).player
                        // Успешный рейд «закрывает» точку: она одноразовая.
                        anomalies.remove(targetAnomaly.id)
                        rollCosmeticDrop(targetAnomaly, seed)?.let { ownedCosmetics += it }
                        val lootDetailParts = buildList {
                            add("ПОБЕДА")
                            if (combatLoot.metal > 0.5) add("+${combatLoot.metal.toLong()} MTL")
                            if (combatLoot.gas > 0.5) add("+${combatLoot.gas.toLong()} GAS")
                            if (combatLoot.crystals > 0.5) add("+${combatLoot.crystals.toLong()} CRY")
                            if (targetAnomaly.guaranteedVoidCores > 0L) add("+${targetAnomaly.guaranteedVoidCores} VC")
                        }
                        empireEventsToAdd += EmpireEvent(
                            id = "evt_${UUID.randomUUID()}",
                            timestamp = now,
                            kind = EmpireEventKind.ANOMALY_RAIDED,
                            title = "РЕЙД: ${targetAnomaly.type.displayName.uppercase()}",
                            detail = lootDetailParts.joinToString(" · "),
                            planetId = orbitMission.originPlanetId,
                            battleId = report.battleId,
                            anomalyId = targetAnomaly.id
                        )
                    } else {
                        empireEventsToAdd += EmpireEvent(
                            id = "evt_${UUID.randomUUID()}",
                            timestamp = now,
                            kind = EmpireEventKind.ANOMALY_FAILED,
                            title = "РЕЙД ПРОВАЛЕН: ${targetAnomaly.type.displayName.uppercase()}",
                            detail = "ОТСТУПЛЕНИЕ",
                            planetId = orbitMission.originPlanetId,
                            battleId = report.battleId,
                            anomalyId = targetAnomaly.id
                        )
                    }

                    scheduleReturn(
                        orbitMission,
                        report.survivingAttackerShips,
                        report.survivingAttackerTroops,
                        targetAnomaly.systemId,
                        targetOrbit = 0
                    )
                }

                // Цели больше нет: флот возвращается домой по таймеру.
                targetPlanet == null -> {
                    scheduleReturn(orbitMission, orbitMission.ships, orbitMission.troops, null, targetOrbit = 0)
                }

                // --- Переброска: флот остаётся на своей планете, возврата нет ---
                orbitMission.missionType == MissionType.DEPLOY -> {
                    if (targetPlanet.ownerId == state.player.id) {
                        val relocatedCarrier = FlagshipOps.carrierOf(orbitMission.ships)
                        // Эскорт и десант флагмана остаются на борту: эскорт
                        // уезжает в ангар цели, десант — в гарнизон и в резерв
                        // FlagshipLoad.troops (модель хранит его в гарнизоне).
                        val hangarEscorts = if (relocatedCarrier != null) {
                            orbitMission.ships.filter { (ship, count) ->
                                count > 0 && ship.hull != ShipClass.CARRIER &&
                                    FlagshipHangar.isHangarCapable(ship)
                            }
                        } else {
                            emptyMap()
                        }
                        val orbitalShips = if (relocatedCarrier != null) {
                            orbitMission.ships.filter { (ship, count) ->
                                count > 0 && !(
                                    ship.hull != ShipClass.CARRIER &&
                                        FlagshipHangar.isHangarCapable(ship)
                                    )
                            }
                        } else {
                            orbitMission.ships
                        }
                        if (relocatedCarrier != null) {
                            val existingLoad = flagshipLoads.firstOrNull {
                                it.planetId == targetPlanet.id && it.flagship.id == relocatedCarrier.id
                            }
                            val mergedEscorts = mergeShips(existingLoad?.escorts.orEmpty(), hangarEscorts)
                            val mergedLoadTroops = mergeTroops(existingLoad?.troops.orEmpty(), orbitMission.troops)
                            flagshipLoads.removeAll {
                                it.planetId == targetPlanet.id && it.flagship.id == relocatedCarrier.id
                            }
                            if (mergedEscorts.isNotEmpty() || mergedLoadTroops.isNotEmpty()) {
                                flagshipLoads += FlagshipLoad(
                                    planetId = targetPlanet.id,
                                    flagship = relocatedCarrier.blueprint,
                                    escorts = mergedEscorts,
                                    troops = mergedLoadTroops,
                                    updatedAt = now
                                )
                            }
                        }
                        planets[targetPlanet.id] = targetPlanet.copy(
                            stationedFleet = mergeShips(targetPlanet.stationedFleet, orbitalShips),
                            garrison = mergeTroops(targetPlanet.garrison, orbitMission.troops),
                            resources = targetPlanet.resources + orbitMission.cargo
                        )
                        empireEventsToAdd += EmpireEvent(
                            id = "evt_${UUID.randomUUID()}",
                            timestamp = now,
                            kind = EmpireEventKind.DEPLOY_COMPLETED,
                            title = "ПЕРЕБРОСКА НА ${targetPlanet.name.uppercase()}",
                            detail = "${orbitMission.ships.values.sum()} КОР. · ${orbitMission.troops.values.sum()} ДЕС.",
                            planetId = targetPlanet.id
                        )
                        // Имя и состояние носителя переезжают на ключ новой
                        // планеты, а старый ключ удаляется: новый носитель,
                        // построенный на прежней планете, не должен унаследовать
                        // чужое имя и чужой ремонт.
                        if (relocatedCarrier != null) {
                            val fromKey = FlagshipNames.key(orbitMission.originPlanetId, relocatedCarrier)
                            // Свободный слот на планете-цели: второй носитель того же
                            // типа получает ключ с суффиксом `#2`, поэтому метаданные
                            // двух носителей на одной планете не перетираются.
                            val destSlot =
                                (targetPlanet.stationedFleet[relocatedCarrier] ?: 0).coerceAtLeast(0)
                            val toKey = FlagshipConditions.keyFor(
                                targetPlanet.id,
                                relocatedCarrier,
                                destSlot
                            )
                            val movedNames = FlagshipNames.migrated(player.flagshipNames, fromKey, toKey) - fromKey
                            val storedCondition = player.flagshipConditions[fromKey]
                            val movedConditions = if (storedCondition != null) {
                                player.flagshipConditions - fromKey +
                                    (toKey to storedCondition.relocatedCopy(toKey, relocatedCarrier.tier))
                            } else {
                                player.flagshipConditions - fromKey
                            }
                            player = player.copy(
                                flagshipNames = movedNames,
                                flagshipConditions = movedConditions
                            )
                        }
                    } else {
                        // Планета больше не наша: корабли, десант и груз не оседают
                        // у соперника, а идут обратным рейсом на базу.
                        scheduleReturn(
                            orbitMission,
                            orbitMission.ships,
                            orbitMission.troops,
                            targetPlanet.systemId,
                            targetPlanet.orbit
                        )
                    }
                }

                // --- Колонизация: на планете остаётся десант, флот летит домой ---
                orbitMission.missionType == MissionType.COLONIZE -> {
                    if (targetPlanet.ownerId == null) {
                        // На новой колонии остаются только высаженные войска и
                        // груз: корабли (и транспорты, и боевой эскорт) не
                        // пропадают, а возвращаются на базу своим ходом.
                        // Бесплатного HQ на новой колонии нет: склад пустой,
                        // поэтому первый штаб строится после доставки ресурсов
                        // транспортом. Сетка слотов при этом готова сразу.
                        val colonized = targetPlanet.copy(
                            ownerId = state.player.id,
                            garrison = mergeTroops(targetPlanet.garrison, orbitMission.troops),
                            resources = targetPlanet.resources + orbitMission.cargo
                        ).ensureBuildingSlots()
                        planets[colonized.id] = colonized
                        empireEventsToAdd += EmpireEvent(
                            id = "evt_${UUID.randomUUID()}",
                            timestamp = now,
                            kind = EmpireEventKind.COLONIZATION_COMPLETED,
                            title = "КОЛОНИЗАЦИЯ: ${targetPlanet.name.uppercase()}",
                            detail = "ДЕСАНТ ВЫСАЖЕН · НУЖЕН HQ 1",
                            planetId = colonized.id
                        )
                        // Груз выгружен на колонии, поэтому обратно он не летит.
                        scheduleReturn(
                            orbitMission,
                            orbitMission.ships,
                            emptyMap(),
                            targetPlanet.systemId,
                            targetPlanet.orbit,
                            cargoReturn = Resources()
                        )
                    } else {
                        // Планету заняли, пока колонизатор летел: корабли, десант и
                        // груз возвращаются домой, а не пропадают без следа.
                        scheduleReturn(
                            orbitMission,
                            orbitMission.ships,
                            orbitMission.troops,
                            targetPlanet.systemId,
                            targetPlanet.orbit
                        )
                    }
                }

                // --- Разведка: отчёт по завершении процедуры + автовозврат ---
                orbitMission.missionType == MissionType.SPY -> {
                    val originPlanet = planets[orbitMission.originPlanetId]
                    val originScannerLevel = originPlanet?.slots
                        ?.filter { it.type == BuildingType.SCANNER }
                        ?.maxOfOrNull { it.level } ?: 0
                    spyReportsToAdd[targetPlanet.id] = SpyReport(
                        planetId = targetPlanet.id,
                        systemId = targetPlanet.systemId,
                        observedAt = now,
                        ownerId = targetPlanet.ownerId,
                        hqLevel = targetPlanet.hqLevel,
                        garrison = targetPlanet.garrison,
                        stationedFleet = targetPlanet.stationedFleet,
                        orbitalDefenseLevel = targetPlanet.slots
                            .firstOrNull { it.type == BuildingType.ORBITAL_DEFENSE }?.level ?: 0,
                        resources = targetPlanet.resources,
                        scannerLevel = originScannerLevel
                    )
                    player = player.copy(stellarCredits = player.stellarCredits + 50L)
                    empireEventsToAdd += EmpireEvent(
                        id = "evt_${UUID.randomUUID()}",
                        timestamp = now,
                        kind = EmpireEventKind.SPY_COMPLETED,
                        title = "РАЗВЕДКА: ${targetPlanet.name.uppercase()}",
                        detail = "HQ ${targetPlanet.hqLevel} · +50 SC",
                        planetId = orbitMission.originPlanetId
                    )
                    scheduleReturn(
                        orbitMission,
                        orbitMission.ships,
                        orbitMission.troops,
                        targetPlanet.systemId,
                        targetPlanet.orbit
                    )
                }

                // --- Транспорт: на своей колонии выгружается и остаётся на орбите назначения ---
                orbitMission.missionType == MissionType.TRANSPORT -> {
                    val ownTarget = targetPlanet.ownerId == state.player.id
                    if (ownTarget) {
                        // Авто-маршрут работает челноком: груз выгружается, а
                        // транспорты сразу идут порожняком домой. Ручной рейс
                        // по-прежнему остаётся на планете назначения.
                        val autoRoute = player.cargoAutoRoutes.any {
                            it.activeMissionId == orbitMission.missionId
                        }
                        val delivered = targetPlanet.copy(
                            stationedFleet = if (autoRoute) {
                                targetPlanet.stationedFleet
                            } else {
                                mergeShips(targetPlanet.stationedFleet, orbitMission.ships)
                            },
                            garrison = mergeTroops(targetPlanet.garrison, orbitMission.troops),
                            resources = targetPlanet.resources + orbitMission.cargo
                        )
                        planets[targetPlanet.id] = delivered
                        val tradeHubLevel = targetPlanet.slots
                            .filter { it.type == BuildingType.TRADE_HUB }
                            .maxOfOrNull { it.level } ?: 0
                        player = player.copy(stellarCredits = player.stellarCredits + 80L + 40L * tradeHubLevel)
                        empireEventsToAdd += EmpireEvent(
                            id = "evt_${UUID.randomUUID()}",
                            timestamp = now,
                            kind = EmpireEventKind.TRANSPORT_COMPLETED,
                            title = "ТРАНСПОРТ: ${targetPlanet.name.uppercase()}",
                            detail = "+${80L + 40L * tradeHubLevel} SC",
                            planetId = targetPlanet.id
                        )
                        if (autoRoute) {
                            scheduleReturn(
                                orbitMission,
                                orbitMission.ships,
                                emptyMap(),
                                targetPlanet.systemId,
                                targetPlanet.orbit,
                                cargoReturn = Resources.ZERO
                            )
                        }
                    } else {
                        scheduleReturn(
                            orbitMission,
                            orbitMission.ships,
                            orbitMission.troops,
                            targetPlanet.systemId,
                            targetPlanet.orbit,
                            cargoReturn = orbitMission.cargo
                        )
                    }
                }

                // --- PvP: штурм планеты ---
                else -> {
                    val resolution = combatEngine.resolve(
                        BattleSetup(
                            planet = targetPlanet,
                            attacker = BattleForce(
                                playerId = state.player.id,
                                faction = state.player.faction,
                                ships = orbitMission.ships,
                                troops = orbitMission.troops,
                                cosmetics = state.player.cosmetics,
                                defenseMultiplier = TechTree.defenseMultiplier(state.techTree)
                            ),
                            defenderPlayerId = targetPlanet.ownerId ?: SpaceAnomaly.PIRATE_OWNER_ID,
                            defenderFaction = state.factionOf(targetPlanet.ownerId),
                            defenderCosmetics = state.playerById(targetPlanet.ownerId)?.cosmetics
                                ?: CosmeticLoadout(),
                            seed = battleSeed(orbitMission),
                            defenderDefenseMultiplier = if (targetPlanet.ownerId == state.player.id) {
                                TechTree.defenseMultiplier(state.techTree)
                            } else {
                                1.0
                            },
                            damageRules = balanceConfig.battleDamage,
                            operationKind = BattleOperationKind.COLONY_ASSAULT
                        )
                    )
                    val rawReport = resolution.report
                    // Родная (стартовая) система владельца неприкосновенна:
                    // выигранный штурм не меняет ownerId, иначе один удачный
                    // бой отнимал бы стартовый мир и приводил к game over.
                    val homeProtected = targetPlanet.ownerId
                        ?.let { owner -> state.homeSystemIdOf(owner) == targetPlanet.systemId } ?: false
                    var report = if (rawReport.isPlanetCaptured && homeProtected) {
                        // Домашняя система защищена от полного захвата: владелец
                        // не меняется, трофеи штурма не начисляются. Ограниченный
                        // грабёж домашней планеты даёт только налёт
                        // (`RaidResolver.homeLootOf`).
                        rawReport.copy(
                            isPlanetCaptured = false,
                            lootedResources = Resources(),
                            homeSystemProtected = true
                        )
                    } else {
                        rawReport
                    }
                    // Поражение с флагманом: носитель не теряется, а уходит
                    // аварийным варпом на ближайшую свою колонию повреждённым.
                    if (report.winnerId != state.player.id) {
                        val battleSnapshot = state.copy(
                            planets = planets.values.toList(),
                            player = player
                        )
                        val warp = FlagshipOps.applyEmergencyWarp(
                            state = battleSnapshot,
                            report = report,
                            originPlanetId = orbitMission.originPlanetId,
                            battleSystemId = targetPlanet.systemId,
                            committedShips = orbitMission.ships,
                            rules = balanceConfig.flagshipRepair,
                            veteran = balanceConfig.flagshipVeteran
                        )
                        warp.destination?.let { refuge ->
                            report = warp.report
                            player = warp.state.player
                            warp.state.planets.firstOrNull { it.id == refuge.id }?.let { planets[refuge.id] = it }
                            empireEventsToAdd += EmpireEvent(
                                id = "evt_${UUID.randomUUID()}",
                                timestamp = now,
                                kind = EmpireEventKind.BATTLE_LOST,
                                title = "АВАРИЙНЫЙ ВАРП: ${refuge.name.uppercase()}",
                                detail = warp.message.uppercase(),
                                planetId = refuge.id,
                                battleId = report.battleId
                            )
                        }
                    }
                    reports += report
                    // Опыт флагмана: захват планеты весит больше простой победы.
                    if (report.winnerId == state.player.id) {
                        player = FlagshipVeterancy.award(
                            state = state.copy(player = player),
                            planetId = orbitMission.originPlanetId,
                            ships = orbitMission.ships,
                            xp = if (report.isPlanetCaptured) {
                                balanceConfig.flagshipVeteran.xpPlanetCapture
                            } else {
                                balanceConfig.flagshipVeteran.xpBattleWin
                            },
                            rules = balanceConfig.flagshipVeteran
                        ).player
                    }
                    empireEventsToAdd += EmpireEvent(
                        id = "evt_${UUID.randomUUID()}",
                        timestamp = now,
                        kind = when {
                            report.isPlanetCaptured -> EmpireEventKind.PLANET_CAPTURED
                            report.homeSystemProtected && report.winnerId == state.player.id ->
                                EmpireEventKind.BATTLE_WON
                            report.homeSystemProtected -> EmpireEventKind.BATTLE_LOST
                            report.winnerId == state.player.id -> EmpireEventKind.BATTLE_WON
                            else -> EmpireEventKind.BATTLE_LOST
                        },
                        title = when {
                            report.isPlanetCaptured -> "ПЛАНЕТА ЗАХВАЧЕНА: ${targetPlanet.name.uppercase()}"
                            report.homeSystemProtected ->
                                "РОДНАЯ СИСТЕМА ЗАЩИЩЕНА: ${targetPlanet.name.uppercase()}"
                            report.winnerId == state.player.id -> "БОЙ ВЫИГРАН: ${targetPlanet.name.uppercase()}"
                            else -> "ПОРАЖЕНИЕ: ${targetPlanet.name.uppercase()}"
                        },
                        detail = if (report.homeSystemProtected) {
                            "РОДНАЯ СИСТЕМА · РАУНДЫ ${report.spaceRounds + report.groundRounds}"
                        } else {
                            "РАУНДЫ ${report.spaceRounds + report.groundRounds}"
                        },
                        planetId = targetPlanet.id,
                        battleId = report.battleId
                    )

                    if (report.isPlanetCaptured) {
                        // Хук смены владельца: носители прежнего хозяина
                        // эвакуируются в резерв или на соседнюю колонию профиля.
                        val evacuated = FlagshipOps.evacuateFlagshipsOnOwnershipChange(
                            state = state.copy(planets = planets.values.toList(), player = player),
                            planetId = targetPlanet.id,
                            newOwnerId = state.player.id,
                            now = now,
                            rules = balanceConfig.flagshipRepair
                        )
                        player = evacuated.state.player
                        evacuated.state.planets.forEach { planets[it.id] = it }
                        // Движок уже переписал ownerId, гарнизон и орбитальный флот.
                        val capturedPlanet = resolution.planet.copy(
                            // Груз, привезённый десантом, выгружается на захваченной планете.
                            resources = resolution.planet.resources + orbitMission.cargo
                        )
                        // После захвата планета гарантированно становится колонией игрока:
                        // создаём HQ 1 уровня в свободном слоте, не затирая чужие здания.
                        // Захват сохраняет уровень HQ и постройки: они переходят
                        // новому владельцу повреждёнными (работают вполсилы).
                        planets[targetPlanet.id] = capturedPlanet.withNewOwner()
                        // Трофеи доставляются на планету-источник в момент захвата.
                        planets[orbitMission.originPlanetId]?.let { origin ->
                            planets[origin.id] = origin.copy(
                                resources = origin.resources + report.lootedResources
                            )
                        }
                        // Новая колония: носители из орбитального резерва
                        // возвращаются повреждёнными, с именами и опытом.
                        val restored = FlagshipOps.restoreReserve(
                            state.copy(planets = planets.values.toList(), player = player),
                            targetPlanet.id
                        )
                        player = restored.player
                        restored.planets.forEach { planets[it.id] = it }
                    } else {
                        // Планета осталась за защитником: сохраняем его потери
                        // и отправляем выживший флот атакующего домой.
                        planets[targetPlanet.id] = if (report.homeSystemProtected) {
                            // Родная система: планета и трофеи остаются у защитника,
                            // а выживший десант уходит обратно вместе с флотом.
                            resolution.planet.copy(
                                ownerId = targetPlanet.ownerId,
                                capitalFaction = targetPlanet.capitalFaction,
                                garrison = report.survivingDefenderTroops,
                                stationedFleet = report.survivingDefenderShips,
                                resources = targetPlanet.resources
                            )
                        } else {
                            resolution.planet
                        }
                        scheduleReturn(
                            orbitMission,
                            report.survivingAttackerShips,
                            report.survivingAttackerTroops,
                            targetPlanet.systemId,
                            targetPlanet.orbit
                        )
                    }
                }
            }
        }


        // Журнал событий: завершение строек/найма по таймерам.
        state.planets.forEach { oldPlanet ->
            val newPlanet = planets[oldPlanet.id] ?: return@forEach
            oldPlanet.slots.forEach { oldSlot ->
                val newSlot = newPlanet.slots.firstOrNull { it.slotId == oldSlot.slotId } ?: return@forEach
                if (oldSlot.upgradeCompletesAt != null && oldSlot.upgradeCompletesAt <= now &&
                    newSlot.upgradeCompletesAt == null && newSlot.level > oldSlot.level && oldSlot.type != null
                ) {
                    empireEventsToAdd += EmpireEvent(
                        id = "evt_${UUID.randomUUID()}",
                        timestamp = now,
                        kind = EmpireEventKind.BUILDING_COMPLETED,
                        title = "СТРОЙКА: ${oldSlot.type}",
                        detail = "УР.${newSlot.level}",
                        planetId = oldPlanet.id
                    )
                }
            }
            oldPlanet.shipBuildQueue.forEach { oldOrder ->
                if (oldOrder.completesAt <= now && newPlanet.shipBuildQueue.none { it.orderId == oldOrder.orderId }) {
                    empireEventsToAdd += EmpireEvent(
                        id = "evt_${UUID.randomUUID()}",
                        timestamp = now,
                        kind = EmpireEventKind.SHIP_BUILT,
                        title = "ВЕРФЬ: ${oldOrder.shipType.hull.displayName}",
                        detail = "${oldOrder.remainingCount} ШТ.",
                        planetId = oldPlanet.id
                    )
                }
            }
            oldPlanet.troopBuildQueue.forEach { oldOrder ->
                if (oldOrder.completesAt <= now && newPlanet.troopBuildQueue.none { it.orderId == oldOrder.orderId }) {
                    empireEventsToAdd += EmpireEvent(
                        id = "evt_${UUID.randomUUID()}",
                        timestamp = now,
                        kind = EmpireEventKind.TROOP_BUILT,
                        title = "КАЗАРМА: ${oldOrder.troopType.displayName}",
                        detail = "${oldOrder.remainingCount} ШТ.",
                        planetId = oldPlanet.id
                    )
                }
            }
        }

        // Пассивная генерация: редкий спавн без сканера, с кулдауном,
        // вероятностью и лимитом активных событий на систему.
        val lastPassiveEventAt = maybeSpawnPassiveEvent(state, anomalies, planets, now)

        // Системы, где налёт прорвал оборону: маяк там получает повреждение.
        val beaconDamagedSystems = mutableSetOf<String>()
        val (lastPirateRaidAt, pirateRaidCount, activeRaids) =
            maybePirateRaid(state, planets, now, empireEventsToAdd, beaconDamagedSystems)
        var warpBeacons = state.warpBeacons
        beaconDamagedSystems.forEach { systemId ->
            warpBeacons = WarpBeaconOps.damage(
                state.copy(warpBeacons = warpBeacons),
                systemId,
                balanceConfig.warpBeacons
            ).warpBeacons
        }

        val existingEventIds = state.empireEvents.mapTo(HashSet()) { it.id }
        val uniqueNewEvents = empireEventsToAdd
            .filter { it.id !in existingEventIds }
            .distinctBy { it.id }
        val boundedClearedCitadels = (state.clearedCitadelIds + clearedCitadels)
            .toList()
            .takeLast(64)
            .toSet()
        val activeScanCooldowns = state.deepScanCooldowns.filterValues { it > now }

        val advanced = state.copy(
            player = player,
            planets = planets.values.toList(),
            flagshipLoads = flagshipLoads.toList(),
            fleets = resolvedFleets,
            anomalies = anomalies.values.toList(),
            ownedCosmetics = ownedCosmetics,
            battleReports = reports.takeLast(MAX_BATTLE_REPORTS),
            spyReports = state.spyReports + spyReportsToAdd,
            empireEvents = (state.empireEvents + uniqueNewEvents).takeLast(80),
            serverTimestamp = now,
            timeScale = scale,
            // Сводка живёт до нового офлайн-догона (её читает журнал/HUD).
            lastOfflineSummary = state.lastOfflineSummary,
            lastPassiveEventAt = lastPassiveEventAt,
            lastPirateRaidAt = lastPirateRaidAt,
            pirateRaidCount = pirateRaidCount,
            activeRaids = activeRaids,
            // Контракты NPC-связных: истечение сроков, кулдауны и окно
            // обновления догоняются здесь же — без задних начислений.
            contracts = Contracts.advance(state.contracts, now, state.worldSeed),
            // Дерево технологий: завершение текущего исследования при догоне.
            techTree = com.voidalliances.core.tech.TechTree.advance(state.techTree, now, state.worldSeed),
            // Зачищенные цитадели уходят из мира и больше не спавнятся (история ограничена 64 ID).
            pirateCitadels = state.pirateCitadels.filterNot { it.id in clearedCitadels },
            clearedCitadelIds = boundedClearedCitadels,
            deepScanCooldowns = activeScanCooldowns,
            warpBeacons = warpBeacons
        )
        // Авто-маршруты грузовых транспортов: детерминированный тик после
        // обработки миссий, чтобы челнок сначала вернулся домой, а уже потом
        // запускался следующий рейс.
        val withCargoRoutes = CargoRouteOps.tick(advanced, now) { snapshot, request ->
            launchFleetLocked(snapshot, now, request)
        }
        // Детерминированный спавн/истечение временных пиратских цитаделей
        // в межзвёздном пространстве (seed + номер временного окна).
        val withCitadels = PirateCitadelOps.refresh(withCargoRoutes, now, balanceConfig.pirateCitadels)
        // Лёгкие ИИ-альянсы: заявки, общий чат и поддержка союзников —
        // только по детерминированному расписанию, без тяжёлой симуляции.
        val withAlliances = AllianceAi.tick(withCitadels, now, balanceConfig.allianceAi)
        // Пролог-обучение: шаги закрываются по фактическим изменениям
        // состояния (стройка, верфь, миссия, сигнал, альянс), в любом порядке.
        return profileAndAllianceHandler.applyPrologue(
            withAlliances,
            Prologue.detect(state, advanced) + Prologue.detect(withCitadels, withAlliances),
            now
        )
    }

    /**
     * «Золотая середина» пассивного спавна: проверка раз в `passiveCheckMs`,
     * шанс `passiveChance`, не более `maxActivePerSystem` событий на систему.
     *
     * @return новая метка последней проверки (её пишем в состояние).
     */
    private fun maybeSpawnPassiveEvent(
        state: GameState,
        anomalies: MutableMap<String, SpaceAnomaly>,
        planets: MutableMap<String, Planet>,
        now: Long
    ): Long {
        val rules = balanceConfig.events
        val last = state.lastPassiveEventAt
        if (now - last < rules.passiveCheckMs) return last
        val systems = state.ownedPlanets().map { it.systemId }.distinct()
        if (systems.isEmpty()) return now
        val rng = Random(now / rules.passiveCheckMs * 131L + systems.size)
        if (rng.nextDouble() > rules.passiveChance) return now
        val systemId = systems[rng.nextInt(systems.size)]
        if (!EventSpawnRules.canSpawn(systemId, anomalies.values.toList(), now, rules.maxActivePerSystem)) {
            return now
        }
        val spot = EventSpawnRules.pickSpot(
            systemId = systemId,
            planets = planets.values.toList(),
            anomalies = anomalies.values.toList(),
            now = now,
            seed = rng.nextLong(),
            minDistance = rules.minDistance
        ) ?: return now
        val type = AnomalyType.entries[rng.nextInt(AnomalyType.entries.size)]
        val anomaly = buildAnomaly(type, systemId, now, spot, balanceConfig = balanceConfig, idPrefix = "anomaly_passive")
        anomalies[anomaly.id] = anomaly
        return now
    }

    /**
     * Кусочное начисление добычи и завершение строек на одной планете.
     *
     * Очереди производства не влияют на добычу, поэтому их можно применить
     * до начисления: заказ завершается ровно в свой `completesAt`, а не в
     * «конец интервала». Несколько заказов обрабатываются по времени завершения,
     * чтобы порядок пополнения флота был детерминирован.
     */
    /**
     * Пассивные налёты на внешние колонии за прошедшее игровое время.
     *
     * Интервалы и цели считает [RaidResolver]; сервер только ведёт счётчики:
     * не больше [RaidResolver.Rules.maxPerOfflineSession] налётов за офлайн-сессию,
     * а родная система отсекается самим резолвером.
     */
    private fun maybePirateRaid(
        state: GameState,
        planets: MutableMap<String, Planet>,
        now: Long,
        events: MutableList<EmpireEvent>,
        damagedSystems: MutableSet<String> = mutableSetOf()
    ): Triple<Long, Int, List<ActiveRaid>> {
        val rules = RaidResolver.Rules.from(balanceConfig)
        // Щит новичка: пока он действует, автоматические налёты не планируются и
        // не запускаются. Уже обнаруженный налёт снимается вместе со щитом, а
        // якорь расписания (`lastPirateRaidAt`) двигается вместе с временем —
        // поэтому после истечения/снятия щита нет ни «залипания» расписания,
        // ни пачки налётов задним числом за время защиты.
        val scannerLevel = RaidIntel.empireScannerLevel(state.planets, state.player.id)
        val allyBonus = rules.allyBonusPerMember * state.allyCount()
        if (rookieShieldActive(state, now, balanceConfig)) {
            // Обнаруженные налёты щит снимает, новые не планируются. Исключение —
            // налёт из DEV-меню ([ActiveRaid.shieldBypass]): отладочный вызов
            // должен доходить до прибытия даже на защищённом новом мире.
            val kept = mutableListOf<ActiveRaid>()
            state.activeRaids.forEach { raid ->
                if (!raid.shieldBypass) return@forEach
                val colony = planets[raid.targetPlanetId]
                when {
                    raid.arrivesAt > now -> kept += raid
                    colony != null && colony.ownerId == state.player.id -> {
                        val outcome = RaidResolver.resolveArrival(colony, raid.raidPower, rules, allyBonus, state.techTree)
                        planets[colony.id] = outcome.colony
                        events += raidEvent(raid.arrivesAt, outcome)
                    }
                }
            }
            return Triple(now, 0, kept)
        }
        val pending = mutableListOf<ActiveRaid>()

        // 1. Видимые налёты, чей срок прибытия наступил: защита считается
        //    по текущему состоянию колонии, поэтому игрок успевает среагировать.
        state.activeRaids.forEach { raid ->
            val colony = planets[raid.targetPlanetId]
            when {
                // Щит после налёта блокирует повторные налёты до его конца.
                raid.arrivesAt > now -> pending += raid
                colony != null && RaidShield.isActive(colony, now) -> Unit
                colony != null && colony.ownerId == state.player.id -> {
                    val outcome = RaidResolver.resolveArrival(colony, raid.raidPower, rules, allyBonus, state.techTree)
                    planets[colony.id] = RaidShield.afterRaid(
                        outcome.colony,
                        raid.arrivesAt,
                        balanceConfig.homeDefense
                    )
                    if (!outcome.repelled) damagedSystems += colony.systemId
                    events += raidEvent(raid.arrivesAt, outcome)
                }
            }
        }

        // 2. Новые налёты — не чаще раза в 12 часов и не больше лимита.
        var raids = state.pirateRaidCount.coerceAtLeast(0)
        // Якорь расписания — последний проверенный интервал. У нового мира (0)
        // это текущее время: первый налёт не приходит «задним числом» за прошлые
        // сутки. У старых сейвов окно догона ограничено catchUpWindowMs.
        var last = when {
            state.lastPirateRaidAt > 0L -> maxOf(state.lastPirateRaidAt, now - rules.catchUpWindowMs)
            else -> now
        }
        if (raids < rules.maxPerOfflineSession) {
            val homeSystemId = state.homeSystemIdOf(state.player.id)
            val pendingTargets = pending.mapTo(HashSet()) { it.targetPlanetId }
            val colonies = planets.values
                .filter { it.ownerId == state.player.id && (homeSystemId == null || it.systemId != homeSystemId) }
                .filter { !RaidShield.isActive(it, now) && it.id !in pendingTargets }
                .sortedBy { it.id }
            var interval = RaidResolver.nextInterval(last, now, rules)
            while (interval != null && raids < rules.maxPerOfflineSession) {
                val eligible = colonies.filter { it.id !in pendingTargets }
                val roll = Random(interval / rules.intervalMs * 97L + eligible.size)
                if (eligible.isNotEmpty() && roll.nextDouble() <= rules.chance) {
                    val colony = RaidResolver.pickTarget(eligible, roll.nextLong())
                    if (colony != null) {
                        val planned = RaidResolver.plan(
                            colony = colony,
                            now = interval,
                            seed = RaidResolver.seedFor(interval, colony.id),
                            rules = rules
                        )
                        if (planned.arrivesAt <= now) {
                            val outcome = RaidResolver.resolveArrival(
                                colony = planets[colony.id] ?: colony,
                                raidPower = planned.raidPower,
                                rules = rules,
                                allyBonus = allyBonus,
                                techTree = state.techTree
                            )
                            val shielded = RaidShield.afterRaid(
                                outcome.colony,
                                planned.arrivesAt,
                                balanceConfig.homeDefense
                            )
                            planets[colony.id] = shielded
                            if (!outcome.repelled) damagedSystems += colony.systemId
                            events += raidEvent(planned.arrivesAt, outcome)
                        } else {
                            pending += planned
                            pendingTargets += colony.id
                            events += warningEvent(now, planned, colony.name, scannerLevel)
                        }
                        raids++
                    }
                }
                last = interval
                interval = RaidResolver.nextInterval(last, now, rules)
            }
        }
        // Возвращаем именно якорь последнего проверенного интервала: если писать
        // `now` каждый тик, следующее окно сдвигалось бы вместе с часами и
        // расписание налётов «залипало» навсегда.
        return Triple(last, raids, pending)
    }

    private fun advancePlanet(
        planet: Planet,
        faction: Faction,
        from: Long,
        now: Long,
        techTree: TechTreeState = TechTreeState(),
        worldSeed: Long = 0L,
    ): Planet {
        var current = completeProduction(planet, now)
        // Стройки, чей таймер уже истёк к моменту now, не должны зависать,
        // даже если serverTimestamp планеты равен now (нулевая дельта добычи).
        val completedThreshold = now
        var cursor = current.resources.serverTimestamp.takeIf { it > 0L }?.coerceAtLeast(from) ?: from
        if (now <= cursor) {
            return current.copy(
                slots = current.slots.map { slot ->
                    val completesAt = slot.upgradeCompletesAt
                    if (completesAt != null && completesAt <= completedThreshold) {
                        slot.copy(level = slot.level + 1, upgradeCompletesAt = null)
                    } else {
                        slot
                    }
                }
            )
        }

        // Стройки, которые уже завершились к моменту cursor, применяем сразу:
        // их время истекло до начала начисления.
        current = current.copy(
            slots = current.slots.map { slot ->
                val completesAt = slot.upgradeCompletesAt
                if (completesAt != null && completesAt <= cursor) {
                    slot.copy(level = slot.level + 1, upgradeCompletesAt = null)
                } else {
                    slot
                }
            }
        )

        while (true) {
            val nextSlotCompletion = current.slots
                .mapNotNull { it.upgradeCompletesAt }
                .filter { it > cursor && it <= now }
                .minOrNull()
            val nextTechCompletion = techTree.research?.completesAt
                ?.takeIf { it > cursor && it <= now }
            val nextCompletion = listOfNotNull(nextSlotCompletion, nextTechCompletion).minOrNull()
            val until = nextCompletion ?: now
            val seconds = (until - cursor) / 1000.0

            if (seconds > 0.0) {
                // Офлайн-догон обязан считать добычу по тому же балансу и технологиям,
                // что и тик: иначе догон чанками расходится.
                val activeTechTree = TechTree.advance(techTree, cursor, worldSeed)
                val rate = Economy.productionPerSecond(current, faction, balanceConfig, activeTechTree)
                val capacity = Economy.storageCapacity(current)
                current = current.copy(
                    resources = current.resources
                        .accrued(rate, seconds, capacity)
                        .copy(serverTimestamp = until)
                )
            }

            if (nextCompletion == null) break

            // Стройка завершается ровно в until: уровень растёт, и следующий
            // отрезок интервала считается уже с новой добычей/вместимостью.
            current = current.copy(
                slots = current.slots.map { slot ->
                    val completesAt = slot.upgradeCompletesAt
                    if (completesAt != null && completesAt <= until) {
                        slot.copy(level = slot.level + 1, upgradeCompletesAt = null)
                    } else {
                        slot
                    }
                }
            )
            cursor = until
        }

        return current.copy(resources = current.resources.copy(serverTimestamp = now))
    }

    /**
     * Завершает заказы верфи и казармы, чей таймер уже истёк.
     * Корабли/десант появляются разом и не могут быть потеряны: они либо в очереди,
     * либо уже на планете.
     */
    private fun completeProduction(planet: Planet, now: Long): Planet {
        if (!planet.hasProductionInProgress) return planet

        var fleet = planet.stationedFleet
        val pendingShipOrders = mutableListOf<ShipBuildOrder>()
        planet.shipBuildQueue.sortedBy { it.completesAt }.forEach { order ->
            if (order.completesAt <= now) {
                val count = order.remainingCount.coerceAtLeast(0)
                if (count > 0) {
                    fleet = mergeShips(fleet, mapOf(order.shipType to count))
                }
            } else {
                pendingShipOrders += order
            }
        }

        var garrison = planet.garrison
        val pendingTroopOrders = mutableListOf<TroopBuildOrder>()
        planet.troopBuildQueue.sortedBy { it.completesAt }.forEach { order ->
            if (order.completesAt <= now) {
                val count = order.remainingCount.coerceAtLeast(0)
                if (count > 0) {
                    garrison = mergeTroops(garrison, mapOf(order.troopType to count))
                }
            } else {
                pendingTroopOrders += order
            }
        }

        var slots = planet.slots
        val pendingOrbitalOrders = mutableListOf<OrbitalDefenseBuildOrder>()
        planet.orbitalDefenseBuildQueue.sortedBy { it.completesAt }.forEach { order ->
            if (order.completesAt <= now) {
                val count = order.remainingCount.coerceAtLeast(0)
                if (count > 0) {
                    slots = slots.map { slot ->
                        if (slot.type == BuildingType.ORBITAL_DEFENSE) {
                            slot.copy(level = slot.level + count)
                        } else slot
                    }
                }
            } else {
                pendingOrbitalOrders += order
            }
        }

        return planet.copy(
            stationedFleet = fleet,
            garrison = garrison,
            slots = slots,
            shipBuildQueue = pendingShipOrders,
            troopBuildQueue = pendingTroopOrders,
            orbitalDefenseBuildQueue = pendingOrbitalOrders
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Вспомогательные функции
    // ---------------------------------------------------------------------------------------------

    /**
     * Выполняет команду под Mutex, предварительно догоняя время.
     * Возвращает новый снимок и сохраняет его в StateFlow + JSON.
     */
    private suspend fun mutate(
        /** Сбрасывать ли счётчик налётов офлайн-сессии (игрок снова действует). */
        resetRaidSession: Boolean = true,
        onPreAdvance: ((GameState) -> Unit)? = null,
        block: (GameState, Long) -> GameState
    ): GameState = mutex.withLock {
        val realNow = clock()
        onPreAdvance?.invoke(_authoritativeState.value)
        val advanced = advance(_authoritativeState.value, realNow)
        // Завершённые ремонты флагманов снимаются лениво и детерминированно:
        // отметка повреждения не остаётся висеть после окончания таймера.
        val sweptPlayer = FlagshipConditions.swept(advanced.player, advanced.serverTimestamp)
        val current = if (sweptPlayer === advanced.player) advanced else advanced.copy(player = sweptPlayer)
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
        _authoritativeState.value = next
        _state.value = clientState(next, balanceConfig, timeScale)
        withContext(Dispatchers.IO) { persist(storageFile, json, next) }
        clientState(next, balanceConfig, timeScale)
    }

    companion object {
        /** Протекторат снимается, когда HQ игрока достигает этого уровня. */
        const val PROTECTORATE_HQ_LEVEL = 3

        /** Максимальная длительность полёта разведки (ускоренный маршрут), 180 с. */
        const val SPY_MAX_TRAVEL_MS = 180_000L

        /** Максимальный реальный dt за кадр (10 мин), чтобы после паузы не было скачка. */


        /** Сколько последних боёв хранится в GameState (иначе JSON растёт бесконечно). */
        const val MAX_BATTLE_REPORTS = 50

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
