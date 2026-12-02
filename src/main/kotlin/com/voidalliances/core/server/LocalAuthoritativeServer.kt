package com.voidalliances.core.server

import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.CosmeticCatalog
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipBuildOrder
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopBuildOrder
import com.voidalliances.core.model.OrbitalDefenseBuildOrder
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.equippedWith
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.net.LaunchFleetRequest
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
    private val json: Json = DEFAULT_JSON,
    seed: GameState = GameStateSeed.newGame(clock()),
    private val missionIdFactory: () -> String = { "mission_${UUID.randomUUID()}" },
    private val orderIdFactory: () -> String = { "order_${UUID.randomUUID()}" },
    private val combatEngine: CombatEngine = CombatEngine()
) : GameApiService {

    private val mutex = Mutex()

    private val _state: MutableStateFlow<GameState>
    override val state: StateFlow<GameState>

    init {
        val initial = loadOrSeed(seed)
        // Сразу догоняем время: игрок мог отсутствовать, пока сервер не работал.
        val fresh = advance(initial, clock())
        _state = MutableStateFlow(fresh)
        state = _state.asStateFlow()
        persist(fresh)
    }

    override suspend fun getPlayerState(): GameState = mutate { current, _ -> current }

    override suspend fun startUpgrade(
        planetId: String,
        slotId: Int,
        buildingType: BuildingType
    ): GameState = mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        val slot = planet.slot(slotId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Слот $slotId не существует на планете $planetId")

        if (slot.isUpgrading) {
            throw GameException(
                GameErrorCode.BUILD_IN_PROGRESS,
                "В слоте $slotId уже идёт стройка до ${slot.upgradeCompletesAt}"
            )
        }
        if (slot.type != null && slot.type != buildingType) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Слот $slotId занят зданием ${slot.type}; снести здание нельзя"
            )
        }
        if (slot.isOrbitalSlot && buildingType != BuildingType.ORBITAL_DEFENSE) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "На орбитальном слоте можно строить только орбитальную оборону"
            )
        }
        if (!slot.isOrbitalSlot && buildingType == BuildingType.ORBITAL_DEFENSE) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Орбитальная оборона строится в выделенном орбитальном слоте"
            )
        }
        if (slot.level >= BuildingType.MAX_BUILDING_LEVEL) {
            throw GameException(GameErrorCode.MAX_LEVEL_REACHED, "Достигнут максимальный уровень здания")
        }
        // На планете может быть только один HQ: запрещаем постройку второго HQ в пустом слоте,
        // но разрешаем улучшение уже существующего штаба выше 2-го уровня.
        if (buildingType == BuildingType.HQ && slot.type == null && planet.hqLevel > 0) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "На планете уже есть штаб")
        }

        val targetLevel = slot.level + 1
        // Правило: уровень любого здания не может превышать уровень HQ на этой планете.
        // Для самого HQ правило не применяется — он и есть точка отсчёта.
        if (buildingType != BuildingType.HQ && targetLevel > planet.hqLevel) {
            throw GameException(
                GameErrorCode.HQ_LEVEL_TOO_LOW,
                "Уровень $targetLevel превышает уровень штаба ${planet.hqLevel}"
            )
        }

        val cost = Economy.upgradeCost(buildingType, slot.level)
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Нужно $cost, доступно ${planet.resources}"
            )
        }

        val durationSeconds = Economy.upgradeDurationSeconds(buildingType, slot.level, planet.hqLevel)
        // Ресурсы списываются сразу при старте стройки — так же ведёт себя настоящий сервер.
        val updated = planet.copy(
            resources = planet.resources - cost,
            slots = planet.slots.map { existing ->
                if (existing.slotId == slotId) {
                    existing.copy(
                        type = buildingType,
                        upgradeCompletesAt = now + durationSeconds * 1000L
                    )
                } else {
                    existing
                }
            }
        )
        current.replacePlanet(updated)
    }

    override suspend fun speedUpWithCores(planetId: String, slotId: Int): GameState = mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        val slot = planet.slot(slotId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Слот $slotId не существует")
        val completesAt = slot.upgradeCompletesAt
            ?: throw GameException(GameErrorCode.NO_BUILD_IN_PROGRESS, "В слоте $slotId нет стройки")

        val coreCost = current.chargeCores(completesAt, now)
        val updatedPlanet = planet.copy(
            slots = planet.slots.map { existing ->
                if (existing.slotId == slotId) {
                    existing.copy(level = existing.level + 1, upgradeCompletesAt = null)
                } else {
                    existing
                }
            }
        )
        current
            .replacePlanet(updatedPlanet)
            .copy(player = current.player.copy(voidCores = current.player.voidCores - coreCost))
    }

    override suspend fun buildShips(
        planetId: String,
        shipType: ShipType,
        count: Int
    ): GameState = mutate { current, now ->
        if (count <= 0) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Количество кораблей должно быть положительным")
        }
        val planet = current.requireOwnedPlanet(planetId)

        // Верфь должна соответствовать tier: MK1 — уровень 1, MK2 — 2, MK3 — 3.
        val shipyardLevel = planet.slots
            .filter { it.type == BuildingType.SHIPYARD }
            .maxOfOrNull { it.level } ?: 0
        val requiredShipyardLevel = shipType.tier.ordinal + 1
        if (shipyardLevel < requiredShipyardLevel) {
            throw GameException(
                GameErrorCode.SHIPYARD_LEVEL_TOO_LOW,
                "Для ${shipType.tier} нужна верфь уровня $requiredShipyardLevel (есть $shipyardLevel)"
            )
        }

        // Косметика не должна дробить склад на разные стопки одинаковых кораблей.
        val blueprint = shipType.blueprint
        val cost = Economy.shipCost(blueprint, count)
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Нужно $cost, доступно ${planet.resources}"
            )
        }

        // Очередь последовательная: новый заказ стартует после последнего в очереди,
        // иначе два заказа строились бы параллельно на одной верфи.
        val startAt = queueStart(now, planet.shipBuildQueue.map { it.completesAt })
        val order = ShipBuildOrder(
            orderId = orderIdFactory(),
            shipType = blueprint,
            remainingCount = count,
            completesAt = startAt + Economy.shipBuildSeconds(blueprint) * count.toLong()
        )
        current.replacePlanet(
            planet.copy(
                resources = planet.resources - cost,
                shipBuildQueue = planet.shipBuildQueue + order
            )
        )
    }

    override suspend fun buildTroops(
        planetId: String,
        troopType: TroopType,
        count: Int
    ): GameState = mutate { current, now ->
        if (count <= 0) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Количество десанта должно быть положительным")
        }
        val planet = current.requireOwnedPlanet(planetId)

        val barracksLevel = planet.slots
            .filter { it.type == BuildingType.BARRACKS }
            .maxOfOrNull { it.level } ?: 0
        val requiredBarracksLevel = TroopCatalog.barracksLevelRequired(troopType)
        if (barracksLevel < requiredBarracksLevel) {
            throw GameException(
                GameErrorCode.BARRACKS_LEVEL_TOO_LOW,
                "Для ${troopType.displayName} нужна казарма уровня $requiredBarracksLevel (есть $barracksLevel)"
            )
        }

        val cost = TroopCatalog.cost(troopType, count)
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Нужно $cost, доступно ${planet.resources}"
            )
        }

        val startAt = queueStart(now, planet.troopBuildQueue.map { it.completesAt })
        val order = TroopBuildOrder(
            orderId = orderIdFactory(),
            troopType = troopType,
            remainingCount = count,
            completesAt = startAt + TroopCatalog.buildSeconds(troopType) * count.toLong()
        )
        current.replacePlanet(
            planet.copy(
                resources = planet.resources - cost,
                troopBuildQueue = planet.troopBuildQueue + order
            )
        )
    }

    override suspend fun buildOrbitalDefense(
        planetId: String,
        count: Int
    ): GameState = mutate { current, now ->
        if (count <= 0) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Количество турелей должно быть положительным")
        }
        val planet = current.requireOwnedPlanet(planetId)

        val orbitalSlot = planet.slots.firstOrNull { it.type == BuildingType.ORBITAL_DEFENSE }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Орбитальный слот не найден")
        val level = orbitalSlot.level.coerceAtLeast(1)

        val cost = Economy.orbitalDefenseCost(level, count)
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Нужно $cost, доступно ${planet.resources}"
            )
        }

        val startAt = queueStart(now, planet.orbitalDefenseBuildQueue.map { it.completesAt })
        val order = OrbitalDefenseBuildOrder(
            orderId = orderIdFactory(),
            remainingCount = count,
            completesAt = startAt + Economy.orbitalDefenseBuildSeconds(level, count)
        )
        current.replacePlanet(
            planet.copy(
                resources = planet.resources - cost,
                orbitalDefenseBuildQueue = planet.orbitalDefenseBuildQueue + order
            )
        )
    }

    override suspend fun speedUpOrbitalDefenseBuild(planetId: String, orderId: String): GameState =
        mutate { current, now ->
            val planet = current.requireOwnedPlanet(planetId)
            val order = planet.orbitalDefenseBuildQueue.firstOrNull { it.orderId == orderId }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Заказ $orderId не найден в очереди орбитальной обороны")

            val coreCost = current.chargeCores(order.completesAt, now)

            val updatedPlanet = planet.copy(
                orbitalDefenseBuildQueue = planet.orbitalDefenseBuildQueue - order
            )
            // Увеличиваем уровень ORBITAL_DEFENSE на количество турелей.
            val upgradedSlots = updatedPlanet.slots.map { slot ->
                if (slot.type == BuildingType.ORBITAL_DEFENSE) {
                    slot.copy(level = slot.level + order.remainingCount)
                } else slot
            }
            current.replacePlanet(updatedPlanet.copy(slots = upgradedSlots))
        }

    override suspend fun speedUpShipBuild(planetId: String, orderId: String): GameState =
        mutate { current, now ->
            val planet = current.requireOwnedPlanet(planetId)
            val order = planet.shipBuildQueue.firstOrNull { it.orderId == orderId }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Заказ $orderId не найден в очереди верфи")

            val coreCost = current.chargeCores(order.completesAt, now)
            current
                .replacePlanet(
                    planet.copy(
                        stationedFleet = mergeShips(
                            planet.stationedFleet,
                            mapOf(order.shipType to order.remainingCount)
                        ),
                        shipBuildQueue = planet.shipBuildQueue - order
                    )
                )
                .copy(player = current.player.copy(voidCores = current.player.voidCores - coreCost))
        }

    override suspend fun speedUpTroopBuild(planetId: String, orderId: String): GameState =
        mutate { current, now ->
            val planet = current.requireOwnedPlanet(planetId)
            val order = planet.troopBuildQueue.firstOrNull { it.orderId == orderId }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Заказ $orderId не найден в очереди казармы")

            val coreCost = current.chargeCores(order.completesAt, now)
            current
                .replacePlanet(
                    planet.copy(
                        garrison = mergeTroops(
                            planet.garrison,
                            mapOf(order.troopType to order.remainingCount)
                        ),
                        troopBuildQueue = planet.troopBuildQueue - order
                    )
                )
                .copy(player = current.player.copy(voidCores = current.player.voidCores - coreCost))
        }

    override suspend fun launchFleet(request: LaunchFleetRequest): GameState =
        mutate { current, now -> launchFleetLocked(current, now, request) }

    override suspend fun collectMission(missionId: String): GameState = mutate { current, _ ->
        val mission = current.mission(missionId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Миссия $missionId не найдена")
        if (mission.status != MissionStatus.ARRIVED) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Миссия $missionId ещё не прибыла")
        }

        val planets = current.planets.associateBy { it.id }.toMutableMap()
        val targetPlanet = mission.targetPlanetId?.let { planets[it] }
        var player = current.player

        if (mission.missionType == MissionType.DEPLOY && targetPlanet != null && targetPlanet.ownerId == player.id) {
            planets[targetPlanet.id] = targetPlanet.copy(
                stationedFleet = mergeShips(targetPlanet.stationedFleet, mission.ships),
                garrison = mergeTroops(targetPlanet.garrison, mission.troops),
                resources = targetPlanet.resources + mission.cargo
            )
        } else {
            val deliverToTarget = mission.missionType == MissionType.TRANSPORT &&
                targetPlanet != null && targetPlanet.ownerId == player.id
            if (deliverToTarget && targetPlanet != null) {
                planets[targetPlanet.id] = targetPlanet.copy(
                    resources = targetPlanet.resources + mission.cargo
                )
            }
            planets[mission.originPlanetId]?.let { origin ->
                val returnedCargo = if (deliverToTarget) Resources() else mission.cargo
                val tradeBonus = if (mission.missionType == MissionType.TRANSPORT && !deliverToTarget) {
                    Resources(metal = 150.0, gas = 75.0)
                } else {
                    Resources()
                }
                planets[origin.id] = origin.copy(
                    stationedFleet = mergeShips(origin.stationedFleet, mission.ships),
                    garrison = mergeTroops(origin.garrison, mission.troops),
                    resources = origin.resources + returnedCargo + tradeBonus
                )
            }
            if (mission.missionType == MissionType.SPY) {
                player = player.copy(stellarCredits = player.stellarCredits + 50L)
            } else if (mission.missionType == MissionType.TRANSPORT) {
                player = player.copy(stellarCredits = player.stellarCredits + 80L)
            }
        }

        current.copy(
            player = player,
            planets = planets.values.toList(),
            fleets = current.fleets.filterNot { it.missionId == missionId }
        )
    }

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

    override suspend fun equipCosmetic(itemId: String): GameState = mutate { current, _ ->
        val item = CosmeticCatalog.find(itemId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Косметика $itemId не найдена")

        var player = current.player
        var owned = current.ownedCosmetics

        if (itemId !in owned) {
            // Только stellarCredits. voidCores здесь принципиально не принимаются.
            if (player.stellarCredits < item.priceStellarCredits) {
                throw GameException(
                    GameErrorCode.INSUFFICIENT_CREDITS,
                    "Нужно ${item.priceStellarCredits} SC, доступно ${player.stellarCredits}"
                )
            }
            player = player.copy(stellarCredits = player.stellarCredits - item.priceStellarCredits)
            owned = owned + itemId
        }

        player = player.copy(cosmetics = player.cosmetics.equippedWith(item))
        current.copy(player = player, ownedCosmetics = owned)
    }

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
    // Отправка флота
    // ---------------------------------------------------------------------------------------------

    private fun launchFleetLocked(current: GameState, now: Long , request: LaunchFleetRequest): GameState {
        val origin = current.requireOwnedPlanet(request.originPlanetId)
        val targetPlanet = current.planet(request.targetPlanetId)
        val targetAnomaly = if (targetPlanet == null) current.anomaly(request.targetPlanetId) else null

        when {
            targetPlanet != null -> {
                if (origin.id == targetPlanet.id) {
                    throw GameException(GameErrorCode.INVALID_REQUEST, "Флот не может лететь ѽа свою же планету")
                }
                if (request.missionType == MissionType.ATTACK) {
                    current.ensureAttackAllowed(targetPlanet)
                }
            }

            targetAnomaly != null -> {
                if (!targetAnomaly.isActiveAt(now)) {
                    throw GameException(
                        GameErrorCode.ANOMALY_EXPIRED,
                        "Аномалия $:{targetAnomaly.id} Ѓже исчезла "
                    )
                }
                if (request.missionType != MissionType.ATTACK) {
                    throw GameException(
                        GameErrorCode.INVALID_REQUEST,
                        "На аномалию отправляют только боевой флот (ATTACK)"
                    )
                }
            }

            else -> throw GameException(
                GameErrorCode.NOT_FOUND,
                "Цель ${request.targetPlanetId} не найдена"
            )
        }

        if (request.ships.isEmpty()) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флот должен содержать хотя бы один корабль")
        }
        if (request.ships.values.any { it <= 0 } || request.troops.values.any { it <= 0 }) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Количество кораблей и войск должно быть положительным")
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
        request.troops.forEach { (troop, count) ->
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
        val cargoCapacity = ships.entries.sumOf { (ship, count) ->
            ship.stats.cargoCapacity * count
        }
        if (cargo.totalUnits > cargoCapacity + Resources.EPSILON) {
            throw GameException(
                GameErrorCode.CARGO_CAPACITY_EXCEEDED,
                "Трюм ${cargo.totalUnits} больше вместимости $cargoCapacity"
            )
        }

        // Дистанция считается по координатам систем и орбитам планет, а скорость
        // ограничена самым медленным кораблём флота. Для PvE-аномалий полёт ускорен (10-15 с).
        val targetSystemId = targetPlanet?.systemId ?: requireNotNull(targetAnomaly).systemId
        val targetOrbit = targetPlanet?.orbit ?: 0
        val travelSeconds = if (targetAnomaly != null) {
            val dist = current.system(origin.systemId)?.let { from ->
                current.system(targetSystemId)?.let { to ->
                    Economy.distanceUnits(from, origin.orbit, to, targetOrbit)
                }
            } ?: Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
            Economy.anomalyTravelSeconds(dist, ships, current.player.faction)
        } else {
            current.travelSecondsBetween(origin.id, targetSystemId, targetOrbit, ships)
        }
        val arrivalTime = now + travelSeconds * 1000L

        val remainingFleet = availableShips.mapValues { (ship, total) -> total - (ships[ship] ?: 0) }
            .filterValues { it > 0 }
        val remainingGarrison = origin.garrison.mapValues { (troop, total) ->
            total - (request.troops[troop] ?: 0)
        }.filterValues { it > 0 }

        val mission = FleetMission(
            missionId = missionIdFactory(),
            ownerId = current.player.id,
            originPlanetId = origin.id,
            targetPlanetId = targetPlanet?.id,
            missionType = request.missionType,
            ships = ships,
            troops = request.troops,
            cargo = cargo,
            departureTime = now,
            arrivalTime = arrivalTime,
            status = MissionStatus.IN_TRANSIT,
            targetAnomalyId = targetAnomaly?.id
        )

        return current
            .replacePlanet(
                origin.copy(
                    resources = origin.resources - cargo,
                    stationedFleet = remainingFleet,
                    garrison = remainingGarrison

                )
            )
            .copy(fleets = current.fleets + mission)
    }

    // ---------------------------------------------------------------------------------------------
    // Время  м начисляет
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
    private fun advance(state: GameState, now: Long): GameState {
        // Защита от перевода часов назад: время вперёд не идёт, состояние не откатываем.
        if (now <= state.serverTimestamp) return state

        // 1. Экономика и очереди производства.
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        state.planets.forEach { planet ->
            planets[planet.id] = advancePlanet(planet, state.player.faction, state.serverTimestamp, now)
        }

        // 2. Аномалии живут ограниченное время.
        val anomalies = state.anomalies.associateBy { it.id }.toMutableMap()
        anomalies.entries.removeAll { !it.value.isActiveAt(now) }

        val reports = state.battleReports.toMutableList()
        var player = state.player
        val ownedCosmetics = state.ownedCosmetics.toMutableSet()
        val resolvedFleets = mutableListOf<FleetMission>()

        /** Отправляет выживших обратно на планету-источник (или закрывает миссию). */
        fun scheduleReturn(
            mission: FleetMission,
            ships: Map<ShipType, Int>,
            troops: Map<TroopType, Int>,
            targetSystemId: String?,
            targetOrbit: Int
        ) {
            // Без кораблей десант вернуться не может: миссия просто закрывается.
            if (ships.isEmpty()) return
            val seconds = if (mission.targetAnomalyId != null) {
                val origin = state.planet(mission.originPlanetId)
                val dist = if (origin != null && targetSystemId != null) {
                    val from = state.system(origin.systemId)
                    val to = state.system(targetSystemId)
                    if (from != null && to != null) Economy.distanceUnits(from, origin.orbit, to, targetOrbit)
                    else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
                } else {
                    Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
                }
                Economy.anomalyTravelSeconds(dist, ships, state.player.faction)
            } else {
                state.travelSecondsBetween(mission.originPlanetId, targetSystemId, targetOrbit, ships)
            }
            resolvedFleets += mission.copy(
                ships = ships,
                troops = troops,
                status = MissionStatus.RETURNING,
                departureTime = now,
                arrivalTime = now + seconds * 1_000L
            )
        }

        // 3. Обработка миссий флотов.
        state.fleets.forEach { mission ->
            if (now < mission.arrivalTime || mission.status == MissionStatus.ARRIVED) {
                resolvedFleets += mission
                return@forEach
            }

            if (mission.status == MissionStatus.RETURNING) {
                val origin = planets[mission.originPlanetId]
                if (origin != null) {
                    planets[origin.id] = origin.copy(
                        stationedFleet = mergeShips(origin.stationedFleet, mission.ships),
                        garrison = mergeTroops(origin.garrison, mission.troops),
                        resources = origin.resources + mission.cargo
                    )
                }
                return@forEach
            }

            // Рейд на PvE-аномалию.
            val anomalyId = mission.targetAnomalyId
            if (anomalyId != null) {
                val anomaly = anomalies[anomalyId]
                if (anomaly == null || !anomaly.isActiveAt(now)) {
                    scheduleReturn(mission, mission.ships, mission.troops, null, 1)
                    return@forEach
                }
                val battleSeed = mission.missionId.hashCode().toLong() xor now
                val resolution = combatEngine.resolve(
                    BattleSetup(
                        planet = anomaly.asBattlePlanet(),
                        attacker = BattleForce(
                            playerId = mission.ownerId,
                            faction = state.player.faction,
                            ships = mission.ships,
                            troops = emptyMap(),
                            cosmetics = state.player.cosmetics
                        ),
                        defenderPlayerId = SpaceAnomaly.PIRATE_OWNER_ID,
                        defenderFaction = anomaly.guardFaction,
                        seed = battleSeed
                    )
                )
                val won = resolution.report.winnerId == mission.ownerId
                val loot = if (won) anomaly.rewardResources else Resources.ZERO
                val coresReward = if (won) anomaly.guaranteedVoidCores else 0L
                val droppedCosmetic = if (won && anomaly.cosmeticDropPool.isNotEmpty() && anomaly.cosmeticDropChance > 0.0) {
                    val roll = ((battleSeed ushr 1) % 10_000L).toDouble() / 10_000.0
                    if (roll < anomaly.cosmeticDropChance) {
                        val idx = ((battleSeed ushr 15) % anomaly.cosmeticDropPool.size.toLong()).toInt().coerceAtLeast(0)
                        anomaly.cosmeticDropPool[idx]
                    } else null
                } else null

                if (droppedCosmetic != null) {
                    ownedCosmetics += droppedCosmetic
                }
                if (coresReward > 0L) {
                    player = player.copy(voidCores = player.voidCores + coresReward)
                }
                reports += resolution.report.copy(
                    lootedResources = loot,
                    rewardVoidCores = coresReward
                )
                if (won) {
                    anomalies.remove(anomalyId)
                }
                scheduleReturn(
                    mission.copy(cargo = mission.cargo + loot),
                    resolution.report.survivingAttackerShips,
                    mission.troops,
                    anomaly.systemId,
                    1
                )
                return@forEach
            }

            // Миссия на планету.
            val targetPlanetId = mission.targetPlanetId
            val target = targetPlanetId?.let { planets[it] }
            if (target == null) {
                scheduleReturn(mission, mission.ships, mission.troops, null, 1)
                return@forEach
            }

            when (mission.missionType) {
                MissionType.TRANSPORT -> {
                    if (target.ownerId == null) {
                        val baseSlots = if (target.slots.isEmpty()) {
                            listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1))
                        } else {
                            target.slots.map { slot ->
                                if (slot.slotId == 0) slot.copy(type = BuildingType.HQ, level = maxOf(1, slot.level))
                                else slot
                            }
                        }
                        planets[target.id] = target.copy(
                            ownerId = mission.ownerId,
                            slots = baseSlots
                        )
                    }
                    resolvedFleets += mission.copy(status = MissionStatus.ARRIVED)
                }

                MissionType.DEPLOY, MissionType.SPY -> {
                    resolvedFleets += mission.copy(status = MissionStatus.ARRIVED)
                }

                MissionType.ATTACK -> {
                    val defenderProfile = state.playerById(target.ownerId)
                    val battleSeed = mission.missionId.hashCode().toLong() xor now
                    val resolution = combatEngine.resolve(
                        BattleSetup(
                            planet = target,
                            attacker = BattleForce(
                                playerId = mission.ownerId,
                                faction = state.player.faction,
                                ships = mission.ships,
                                troops = mission.troops,
                                cosmetics = state.player.cosmetics
                            ),
                            defenderPlayerId = target.ownerId ?: "neutral",
                            defenderFaction = defenderProfile?.faction ?: Faction.AEGIS,
                            defenderCosmetics = defenderProfile?.cosmetics ?: CosmeticLoadout(),
                            seed = battleSeed
                        )
                    )
                    planets[target.id] = resolution.planet
                    reports += resolution.report
                    if (resolution.report.isPlanetCaptured) {
                        val updated = planets.getValue(target.id)
                        planets[target.id] = updated.copy(
                            stationedFleet = mergeShips(updated.stationedFleet, resolution.report.survivingAttackerShips),
                            garrison = mergeTroops(updated.garrison, resolution.report.survivingAttackerTroops),
                            resources = updated.resources + mission.cargo
                        )
                    } else {
                        scheduleReturn(
                            mission.copy(cargo = mission.cargo + resolution.report.lootedResources),
                            resolution.report.survivingAttackerShips,
                            resolution.report.survivingAttackerTroops,
                            target.systemId,
                            target.orbit
                        )
                    }
                }
            }
        }

        return state.copy(
            player = player,
            planets = planets.values.toList(),
            fleets = resolvedFleets,
            ownedCosmetics = ownedCosmetics,
            anomalies = anomalies.values.toList(),
            battleReports = reports,
            serverTimestamp = now
        )
    }

    private fun advancePlanet(planet: Planet, faction: Faction, fromMs: Long, toMs: Long): Planet {
        var current = planet
        var cursor = fromMs

        val buildingEvents = current.slots
            .mapNotNull { it.upgradeCompletesAt }
            .filter { it in (fromMs + 1)..toMs }
            .distinct()
            .sorted()

        for (eventTime in buildingEvents) {
            current = accrueResources(current, faction, cursor, eventTime)
            cursor = eventTime
            current = current.copy(
                slots = current.slots.map { slot ->
                    val doneAt = slot.upgradeCompletesAt
                    if (doneAt != null && doneAt <= eventTime) {
                        slot.copy(level = slot.level + 1, upgradeCompletesAt = null)
                    } else {
                        slot
                    }
                }
            )
        }

        if (cursor < toMs) {
            current = accrueResources(current, faction, cursor, toMs)
        }

        // Завершение заказов верфи.
        var fleet = current.stationedFleet
        val remainingShips = mutableListOf<ShipBuildOrder>()
        current.shipBuildQueue.forEach { order ->
            if (order.completesAt <= toMs) {
                fleet = mergeShips(fleet, mapOf(order.shipType to order.remainingCount))
            } else {
                remainingShips += order
            }
        }

        // Завершение заказов казарм.
        var garrison = current.garrison
        val remainingTroops = mutableListOf<TroopBuildOrder>()
        current.troopBuildQueue.forEach { order ->
            if (order.completesAt <= toMs) {
                garrison = mergeTroops(garrison, mapOf(order.troopType to order.remainingCount))
            } else {
                remainingTroops += order
            }
        }

        // Завершение заказов орбитальной обороны.
        var defenseBonusLevels = 0
        val remainingDefense = mutableListOf<OrbitalDefenseBuildOrder>()
        current.orbitalDefenseBuildQueue.forEach { order ->
            if (order.completesAt <= toMs) {
                defenseBonusLevels += order.remainingCount
            } else {
                remainingDefense += order
            }
        }

        val updatedSlots = if (defenseBonusLevels > 0) {
            current.slots.map { slot ->
                if (slot.isOrbitalSlot) {
                    slot.copy(
                        type = BuildingType.ORBITAL_DEFENSE,
                        level = (slot.level + defenseBonusLevels).coerceAtMost(BuildingType.MAX_BUILDING_LEVEL)
                    )
                } else {
                    slot
                }
            }
        } else {
            current.slots
        }

        return current.copy(
            slots = updatedSlots,
            stationedFleet = fleet,
            garrison = garrison,
            shipBuildQueue = remainingShips,
            troopBuildQueue = remainingTroops,
            orbitalDefenseBuildQueue = remainingDefense
        )
    }

    private fun accrueResources(planet: Planet, faction: Faction, fromMs: Long, toMs: Long): Planet {
        if (toMs <= fromMs) return planet
        if (planet.ownerId == null) {
            return planet.copy(resources = planet.resources.copy(serverTimestamp = toMs))
        }
        val seconds = (toMs - fromMs) / 1000.0
        val rate = Economy.productionPerSecond(planet, faction)
        val capacity = Economy.storageCapacity(planet)
        val updated = planet.resources
            .accrued(rate, seconds, capacity)
            .copy(serverTimestamp = toMs)
        return planet.copy(resources = updated)
    }

    private suspend fun mutate(block: (current: GameState, now: Long) -> GameState): GameState =
        mutex.withLock {
            val now = clock()
            val advanced = advance(_state.value, now)
            val next = block(advanced, now)
            _state.value = next
            persist(next)
            next
        }

    private fun GameState.requireOwnedPlanet(planetId: String): Planet {
        val planet = planet(planetId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета $planetId не найдена")
        if (planet.ownerId != player.id) {
            throw GameException(GameErrorCode.NOT_OWNER, "Планета $planetId не принадлежит игроку")
        }
        return planet
    }

    private fun GameState.replacePlanet(updated: Planet): GameState =
        copy(planets = planets.map { if (it.id == updated.id) updated else it })

    private fun GameState.chargeCores(completesAt: Long, now: Long): Long {
        val remainingMs = (completesAt - now).coerceAtLeast(0L)
        val cost = Economy.speedUpCoreCost(remainingMs)
        if (player.voidCores < cost) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_CORES,
                "Недостаточно voidCores: нужно $cost, есть ${player.voidCores}"
            )
        }
        return cost
    }

    private fun GameState.ensureAttackAllowed(target: Planet) {
        if (target.ownerId == player.id) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Нельзя атаковать собственную планету")
        }
        val targetOwner = target.ownerId ?: return
        val isRivalPlayer = otherPlayers.any { it.id == targetOwner }
        if (!isRivalPlayer) return

        val attackerMaxHq = planets.filter { it.ownerId == player.id }.maxOfOrNull { it.hqLevel } ?: 0
        val defenderMaxHq = planets.filter { it.ownerId == targetOwner }.maxOfOrNull { it.hqLevel } ?: 0
        if (attackerMaxHq < 3 || defenderMaxHq < 3) {
            throw GameException(
                GameErrorCode.PROTECTORATE_ACTIVE,
                "PvP-атака недоступна под защитой протектората"
            )
        }
    }

    private fun queueStart(now: Long, existingEnds: List<Long>): Long =
        maxOf(now, existingEnds.maxOrNull() ?: now)

    private fun normalizeFleet(fleet: Map<ShipType, Int>): Map<ShipType, Int> {
        val result = mutableMapOf<ShipType, Int>()
        fleet.forEach { (ship, count) ->
            if (count > 0) {
                val bp = ship.blueprint
                result[bp] = (result[bp] ?: 0) + count
            }
        }
        return result
    }

    private fun GameState.travelSecondsBetween(
        originPlanetId: String,
        targetSystemId: String?,
        targetOrbit: Int,
        ships: Map<ShipType, Int>
    ): Long {
        val origin = planet(originPlanetId)
        val dist = if (origin != null && targetSystemId != null) {
            val from = system(origin.systemId)
            val to = system(targetSystemId)
            if (from != null && to != null) Economy.distanceUnits(from, origin.orbit, to, targetOrbit)
            else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
        } else {
            Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
        }
        return Economy.travelSeconds(dist, ships, player.faction)
    }

    private fun mergeShips(a: Map<ShipType, Int>, b: Map<ShipType, Int>): Map<ShipType, Int> {
        val result = a.toMutableMap()
        b.forEach { (type, count) ->
            if (count > 0) {
                val bp = type.blueprint
                result[bp] = (result[bp] ?: 0) + count
            }
        }
        return result.filterValues { it > 0 }
    }

    private fun mergeTroops(a: Map<TroopType, Int>, b: Map<TroopType, Int>): Map<TroopType, Int> {
        val result = a.toMutableMap()
        b.forEach { (type, count) ->
            if (count > 0) result[type] = (result[type] ?: 0) + count
        }
        return result.filterValues { it > 0 }
    }

    private fun loadOrSeed(seed: GameState): GameState {
        val file = storageFile ?: return seed
        if (!file.exists()) return seed
        return runCatching {
            json.decodeFromString(GameState.serializer(), file.readText())
        }.getOrElse { seed }
    }

    private fun persist(state: GameState) {
        val file = storageFile ?: return
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(GameState.serializer(), state))
    }

    companion object {
        val DEFAULT_JSON: Json = Json {
            prettyPrint = false
            ignoreUnknownKeys = true
            encodeDefaults = true
            allowStructuredMapKeys = true
        }
    }
}
