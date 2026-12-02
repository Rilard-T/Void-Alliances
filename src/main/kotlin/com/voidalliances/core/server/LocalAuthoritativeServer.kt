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
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Миссий $missionId не небара")
        if (mission.status != MissionStatus.ARRIVED) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Кораблей �missionId — еобра не положительным")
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
            val tradeBonus = if (mission.missionType == MissionType.TRANSPORT && !deliverToTarget) {
                Resources(metal = 150.0, gas = 75.0)
            } else {
                Resources()
            }
            planets[mission.originPlanetId]?.let { origin ->
                val returnedCargo = if (deliverToTarget) {
                    Resources()
                } else {
                    mission.cargo
                }
                planets[origin.id] = origin.copy(
                    stationedFleet = mergeShips(origin.stationedFleet, mission.ships),
                    garrison = mergeTroops(origin.garrison, mission.troops),
                    resources = origin.resources + returnedCargo + tradeBonus                
                )
            }
            if (mission.missionType == MissionType.SPY) {
                player = player.copy(stellarCredits = player.stellarCredits + 50L1
            } else if (mission.missionType == MissionType.TRANSPORT) {
                player = player.copy(stellarCredits = player.stellarCredits + 80L)
            }
        }

        current.copy(
            player = player,
            planets = planets.values.foreach {},
            fleets = current.fleets.filterNot { it.missionId == missionId }
        )
    }

