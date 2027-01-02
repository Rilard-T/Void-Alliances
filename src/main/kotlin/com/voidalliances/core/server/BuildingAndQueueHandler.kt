package com.voidalliances.core.server

import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.progression.CommanderXpSource
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.OrbitalDefenseBuildOrder
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipBuildOrder
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.TroopBuildOrder
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.TroopType

/**
 * Постройки, верфи и производство (Шаг 3 рефакторинга: 1-в-1 перенос из
 * [LocalAuthoritativeServer], логика, строки и порядок мутаций не менялись).
 *
 * Мосты наружу — только через [ServerContext]: `mutate` (догон времени + publish
 * + persist), чтение `balance` и генератор id заказов `orderId`.
 */
internal class BuildingAndQueueHandler(private val ctx: ServerContext) {

    suspend fun startUpgrade(
        planetId: String,
        slotId: Int,
        buildingType: BuildingType
    ): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        // [V66a-1/V66c] Газовый гигант и пульсарные обломки не застраиваются вообще.
        if (com.voidalliances.core.economy.PlanetBuildingRules.isUninhabitable(planet) ||
            current.system(planet.systemId)?.starClass == com.voidalliances.core.model.StarClass.PULSAR
        ) {
            val reason = if (planet.isPulsarDebris ||
                current.system(planet.systemId)?.starClass == com.voidalliances.core.model.StarClass.PULSAR
            ) {
                com.voidalliances.core.economy.PlanetBuildingRules.PULSAR_COLONIZE_BLOCK_REASON
            } else {
                com.voidalliances.core.economy.PlanetBuildingRules
                    .newBuildingBlockReason(planet, buildingType, ctx.balance())
                    ?: "Газовый гигант неколонизируем: строительство запрещено"
            }
            throw GameException(GameErrorCode.INVALID_REQUEST, reason)
        }
        val slot = planet.slot(slotId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Слот $slotId не существует на планете ${planet.name}")

        if (slot.damaged) {
            throw GameException(
                GameErrorCode.BUILDING_DAMAGED,
                "Здание в слоте $slotId повреждено: сначала ремонт за склад планеты"
            )
        }
        if (slot.isUpgrading) {
            throw GameException(
                GameErrorCode.BUILD_IN_PROGRESS,
                "В слоте $slotId уже идёт стройка до ${slot.upgradeCompletesAt}"
            )
        }
        // Единая очередь строительства планеты: модификатора числа одновременных
        // строек в core нет, поэтому в другом слоте уже идущая стройка блокирует
        // старт новой. Старые сейвы с двумя тикающими стройками не ломаются:
        // их завершение и ускорение идут прежними путями, блокируется только
        // запуск новой стройки поверх занятой очереди.
        val busySlot = planet.slots.firstOrNull { it.slotId != slotId && it.isUpgrading }
        if (busySlot != null) {
            val busyName = busySlot.type?.displayName ?: "стройка"
            throw GameException(
                GameErrorCode.BUILD_IN_PROGRESS,
                "На планете ${planet.name} уже идёт стройка в слоте ${busySlot.slotId} ($busyName): " +
                    "завершите или ускорьте её перед запуском новой"
            )
        }
        if (slot.type != null && slot.type != buildingType) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Слот $slotId занят зданием ${slot.type?.displayName ?: "—"}; снести здание нельзя"
            )
        }
        // Лимит слотов и запреты биома действуют только для НОВОГО строительства:
        // уже построенные здания старых сейвов можно прокачивать как раньше.
        if (slot.type == null) {
            com.voidalliances.core.economy.PlanetBuildingRules.slotBlockReason(planet, slotId)?.let { reason ->
                throw GameException(GameErrorCode.INVALID_REQUEST, reason)
            }
            com.voidalliances.core.economy.PlanetBuildingRules
                .newBuildingBlockReason(planet, buildingType, ctx.balance())?.let { reason ->
                    throw GameException(GameErrorCode.INVALID_REQUEST, reason)
                }
        }
        // Потолок уровней настраивается в балансе: штаб и обычные здания
        // растут раздельно; у орбитальной платформы газового гиганта свой потолок.
        // Уже более высокий уровень из старого сейва не понижается —
        // блокируется только следующая прокачка.
        val levelCap = com.voidalliances.core.economy.PlanetBuildingRules.levelCap(planet, buildingType, ctx.balance())
        if (slot.level >= levelCap) {
            throw GameException(
                GameErrorCode.MAX_LEVEL_REACHED,
                "Достигнут максимальный уровень здания: $levelCap"
            )
        }

        val targetLevel = slot.level + 1
        // Правило: уровень любого здания не может превышать уровень HQ на этой планете.
        // Для самого HQ и орбитальной платформы газового гиганта правило не применяется.
        if (com.voidalliances.core.economy.PlanetBuildingRules.requiresHqLevel(planet, buildingType) &&
            targetLevel > planet.hqLevel
        ) {
            throw GameException(
                GameErrorCode.HQ_LEVEL_TOO_LOW,
                "Уровень $targetLevel превышает уровень штаба ${planet.hqLevel}"
            )
        }

        val cost = Economy.upgradeCost(buildingType, slot.level, ctx.balance())
        // Стоимость проверяется и списывается по казне всей империи, а не по
        // этой планете: склад колонии локальный, общий котёл империи больше не
        // оплачивает стройку — ресурсы нужно завезти на планету заранее.
        val techLabLevel = planet.slots.filter { it.type == BuildingType.TECH_LAB }.maxOfOrNull { it.level } ?: 0
        val durationSeconds = Economy.upgradeDurationSeconds(
            buildingType,
            slot.level,
            planet.hqLevel,
            techLabLevel,
            current.techTree
        )
        // Ресурсы списываются сразу при старте стройки — так же ведёт себя настоящий сервер.
        val updated = planet.copy(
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
            .payPlanetCost(planet.id, cost)
            .recordDailyProgress(DailyTaskKind.UPGRADE_BUILDING, 1, now, ctx.balance())
    }

    suspend fun demolishBuilding(planetId: String, slotId: Int): GameState = ctx.mutate { current, _ ->
        val planet = current.requireOwnedPlanet(planetId)
        val slot = planet.slot(slotId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Слот $slotId не существует на планете ${planet.name}")
        val type = slot.type
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "В слоте $slotId нет здания")
        if (type == BuildingType.HQ) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Штаб нельзя снести")
        }
        if (slot.isUpgrading) {
            throw GameException(GameErrorCode.BUILD_IN_PROGRESS, "Нельзя снести здание во время стройки")
        }
        val refundCost = Economy.upgradeCost(type, (slot.level - 1).coerceAtLeast(0), ctx.balance())
        val refund = refundCost * 0.5
        val updated = planet.copy(
            resources = planet.resources + refund,
            slots = planet.slots.map { existing ->
                if (existing.slotId == slotId) {
                    existing.copy(type = null, level = 0, upgradeCompletesAt = null)
                } else {
                    existing
                }
            }
        )
        current.replacePlanet(updated)
    }

    /**
     * Ремонт повреждённого здания при захвате планеты.
     *
     * Стоимость — половина стоимости текущего уровня здания со склада
     * планеты; после ремонта здание снова работает в полную силу и апгрейдится.
     */
    suspend fun repairBuilding(planetId: String, slotId: Int): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        val slot = planet.slot(slotId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Слот $slotId не существует на планете ${planet.name}")
        val type = slot.type
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "В слоте $slotId нет здания")
        if (!slot.damaged && slot.integrity >= 100) {
            throw GameException(GameErrorCode.BUILDING_NOT_DAMAGED, "Здание в слоте $slotId не повреждено")
        }
        if (slot.isUpgrading) {
            throw GameException(GameErrorCode.BUILD_IN_PROGRESS, "Нельзя чинить здание во время стройки")
        }
        val cost = CaptureDamage.repairCost(type, slot.level)
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Не хватает ресурсов на ремонт на складе планеты ${planet.name}: нужно ${cost.formatCompact()}, есть ${planet.resources.formatCompact()}"
            )
        }
        val updated = planet.copy(
            resources = planet.resources - cost,
            slots = planet.slots.map { existing ->
                if (existing.slotId == slotId) {
                    existing.copy(damaged = false, integrity = 100)
                } else {
                    existing
                }
            }
        )
        // [V66a-2] Базовый XP за ремонт повреждённого трофейного здания.
        CommanderProgression.addXp(
            current.replacePlanet(updated),
            CommanderProgression.xpFor(CommanderXpSource.BUILDING_REPAIR),
            CommanderXpSource.BUILDING_REPAIR,
            now,
            ctx.eventId
        )
    }

    /**
     * Массовый ремонт колонии: чинит все повреждённые захватом здания одним
     * действием со склада этой же планеты.
     *
     * Точечный [repairBuilding] не меняется. Если на складе не хватает
     * ресурсов, сервер отказывает и называет планету и её остаток; если чинить
     * нечего — [GameErrorCode.BUILDING_NOT_DAMAGED]. Уровни и HQ сохраняются.
     */
    suspend fun repairAllBuildings(planetId: String): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        val cost = CaptureDamage.repairAllCost(planet)
        if (cost.totalUnits <= Resources.EPSILON) {
            throw GameException(
                GameErrorCode.BUILDING_NOT_DAMAGED,
                "На планете ${planet.name} нет повреждённых зданий"
            )
        }
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Не хватает ресурсов на ремонт всех зданий на складе планеты ${planet.name}: нужно ${cost.formatCompact()}, есть ${planet.resources.formatCompact()}"
            )
        }
        val damagedCount = planet.slots.count { CaptureDamage.needsRepair(it) }
        val updated = planet.copy(
            resources = planet.resources - cost,
            slots = planet.slots.map { existing ->
                if (existing.damaged || existing.integrity < 100) {
                    existing.copy(damaged = false, integrity = 100)
                } else {
                    existing
                }
            }
        )
        val repaired = current.replacePlanet(updated).copy(
            empireEvents = current.empireEvents + EmpireEvent(
                id = ctx.eventId(),
                timestamp = now,
                kind = EmpireEventKind.COLONY_REPAIRED,
                title = "РЕМОНТ КОЛОНИИ: ${planet.name.uppercase()}",
                detail = "ЗДАНИЙ ВОССТАНОВЛЕНО: $damagedCount",
                planetId = planet.id
            )
        )
        // [V66a-2] XP за ремонт трофейных зданий (по одной награде на здание).
        CommanderProgression.addXp(
            repaired,
            CommanderProgression.xpFor(CommanderXpSource.BUILDING_REPAIR) * damagedCount.coerceAtLeast(1),
            CommanderXpSource.BUILDING_REPAIR,
            now,
            ctx.eventId
        )
    }

    suspend fun speedUpWithCores(planetId: String, slotId: Int): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        val slot = planet.slot(slotId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Слот $slotId не существует")
        val completesAt = slot.upgradeCompletesAt
            ?: throw GameException(GameErrorCode.NO_BUILD_IN_PROGRESS, "В слоте $slotId нет стройки")

        val techLabLevel = planet.slots
            .filter { it.type == BuildingType.TECH_LAB }
            .maxOfOrNull { it.level } ?: 0
        val totalDurationMs = slot.type?.let { type ->
            Economy.upgradeDurationSeconds(
                type = type,
                currentLevel = slot.level,
                hqLevel = planet.hqLevel,
                techLabLevel = techLabLevel,
                techTree = current.techTree
            ) * 1000L
        }
        val coreCost = current.chargeCores(
            completesAt = completesAt,
            now = now,
            balanceConfig = ctx.balance(),
            totalDurationMs = totalDurationMs
        )
        val updatedPlanet = planet.copy(
            slots = planet.slots.map { existing ->
                if (existing.slotId == slotId) {
                    existing.copy(level = existing.level + 1, upgradeCompletesAt = null)
                } else {
                    existing
                }
            }
        )
        val slotType = planet.slot(slotId)?.type
        val completed = current
            .replacePlanet(updatedPlanet)
            .copy(player = current.player.copy(voidCores = current.player.voidCores - coreCost))
            .copy(empireEvents = current.empireEvents + EmpireEvent(
                id = ctx.eventId(),
                timestamp = now,
                kind = EmpireEventKind.BUILDING_COMPLETED,
                title = "СТРОЙКА (УСКОРЕНИЕ): ${slotType?.displayName ?: "—"}",
                detail = "УР.${(planet.slot(slotId)?.level ?: 0) + 1}",
                planetId = planetId
            ))
        // [V66a-2] Ровно базовый XP события; ускорение за VC бонуса не даёт.
        CommanderProgression.addXp(
            completed,
            CommanderProgression.xpFor(CommanderXpSource.BUILDING_COMPLETE, speedupWithVc = true),
            CommanderXpSource.BUILDING_COMPLETE,
            now,
            ctx.eventId
        )
    }

    suspend fun buildShips(
        planetId: String,
        shipType: ShipType,
        count: Int = 1
    ): GameState = ctx.mutate { current, now ->
        if (count !in 1..20) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Количество кораблей за один заказ должно быть от 1 до 20"
            )
        }
        val planet = current.requireOwnedPlanet(planetId)

        // Верфь должна соответствовать тиру: MK1 — уровень 1, MK2 — 2, MK3 — 3.
        val shipyardLevel = planet.slots
            .filter { it.type == BuildingType.SHIPYARD }
            .maxOfOrNull { it.level } ?: 0
        val requiredShipyardLevel = ShipyardRules.shipyardLevelRequired(shipType.tier)
        if (shipyardLevel < requiredShipyardLevel) {
            throw GameException(
                GameErrorCode.SHIPYARD_LEVEL_TOO_LOW,
                "Для ${shipType.tier} нужна верфь уровня $requiredShipyardLevel (есть $shipyardLevel)"
            )
        }

        // Технологическая лаборатория открывает MK2/MK3: MK2 — с лаборатории 1,
        // MK3 — только с лаборатории 3 (та же таблица, что видит игрок в верфи).
        val techLabLevel = planet.slots
            .filter { it.type == BuildingType.TECH_LAB }
            .maxOfOrNull { it.level } ?: 0
        val requiredTechLabLevel = ShipyardRules.techLabLevelRequired(shipType.tier)
        if (techLabLevel < requiredTechLabLevel) {
            throw GameException(
                GameErrorCode.SHIPYARD_LEVEL_TOO_LOW,
                "Для ${shipType.tier} нужна лаборатория уровня $requiredTechLabLevel (есть $techLabLevel)"
            )
        }

        // Косметика не должна дробить склад на разные стопки одинаковых кораблей.
        val blueprint = shipType.blueprint
        if (blueprint.hull == ShipClass.CARRIER) {
            // Глобальный лимит на профиль: орбиты + миссии + очереди верфей.
            val currentFlagships = FleetLoadout.empireFlagshipCount(current)
            val flagshipLimit = FleetLoadout.empireFlagshipLimit(current, ctx.balance().flagshipLimit)
            if (currentFlagships + count > flagshipLimit) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Достигнут лимит флагманов империи ($currentFlagships/$flagshipLimit): " +
                        "поднимите ШТАБ колонии или исследуйте технологию флота"
                )
            }
        }
        val cost = Economy.shipCost(blueprint, count)

        // Очередь последовательная: новый заказ стартует после последнего в очереди,
        // иначе два заказа строились бы параллельно на одной верфи.
        val startAt = queueStart(now, planet.shipBuildQueue.map { it.completesAt })
        val order = ShipBuildOrder(
            orderId = ctx.orderId(),
            shipType = blueprint,
            remainingCount = count,
            completesAt = startAt + Economy.shipBuildSeconds(blueprint, techLabLevel) * count.toLong() * 1000L
        )
        current.replacePlanet(
            planet.copy(
                shipBuildQueue = planet.shipBuildQueue + order
            )
        ).payPlanetCost(planet.id, cost)
            .recordDailyProgress(DailyTaskKind.BUILD_SHIPS, count, now, ctx.balance())
    }

    suspend fun buildTroops(
        planetId: String,
        troopType: TroopType,
        count: Int
    ): GameState = ctx.mutate { current, now ->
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

        val techLabLevel = planet.slots
            .filter { it.type == BuildingType.TECH_LAB }
            .maxOfOrNull { it.level } ?: 0
        val requiredTechLabLevel = when (troopType) {
            TroopType.INFANTRY -> 0
            TroopType.MECH -> 1
            TroopType.SIEGE_TANK -> 2
        }
        if (techLabLevel < requiredTechLabLevel) {
            throw GameException(
                GameErrorCode.BARRACKS_LEVEL_TOO_LOW,
                "Для ${troopType.displayName} нужна лаборатория уровня $requiredTechLabLevel (есть $techLabLevel)"
            )
        }

        val cost = TroopCatalog.cost(troopType, count)

        val startAt = queueStart(now, planet.troopBuildQueue.map { it.completesAt })
        val order = TroopBuildOrder(
            orderId = ctx.orderId(),
            troopType = troopType,
            remainingCount = count,
            completesAt = startAt + (TroopCatalog.buildSeconds(troopType).toDouble() / (1.0 + 0.1 * techLabLevel)).toLong().coerceAtLeast(1L) * count.toLong() * 1000L
        )
        current.replacePlanet(
            planet.copy(
                troopBuildQueue = planet.troopBuildQueue + order
            )
        ).payPlanetCost(planet.id, cost)
            .recordDailyProgress(DailyTaskKind.TRAIN_TROOPS, count, now, ctx.balance())
    }

    suspend fun buildOrbitalDefense(
        planetId: String,
        count: Int
    ): GameState = ctx.mutate { current, now ->
        if (count <= 0) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Количество турелей должно быть положительным")
        }
        val planet = current.requireOwnedPlanet(planetId)

        val orbitalSlot = planet.slots.firstOrNull { it.type == BuildingType.ORBITAL_DEFENSE }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Орбитальный слот не найден")
        val levelCap = com.voidalliances.core.economy.PlanetBuildingRules
            .levelCap(planet, BuildingType.ORBITAL_DEFENSE, ctx.balance())
        val queued = planet.orbitalDefenseBuildQueue.sumOf { it.remainingCount }
        if (orbitalSlot.level + queued + count > levelCap) {
            throw GameException(
                GameErrorCode.MAX_LEVEL_REACHED,
                "Достигнут максимальный уровень здания: $levelCap"
            )
        }
        val level = orbitalSlot.level.coerceAtLeast(1)

        val cost = Economy.orbitalDefenseCost(level, count)

        val startAt = queueStart(now, planet.orbitalDefenseBuildQueue.map { it.completesAt })
        val order = OrbitalDefenseBuildOrder(
            orderId = ctx.orderId(),
            remainingCount = count,
            completesAt = startAt + Economy.orbitalDefenseBuildSeconds(level, count, current.techTree) * 1000L
        )
        current.replacePlanet(
            planet.copy(
                orbitalDefenseBuildQueue = planet.orbitalDefenseBuildQueue + order
            )
        ).payPlanetCost(planet.id, cost)
    }

    suspend fun speedUpOrbitalDefenseBuild(planetId: String, orderId: String): GameState =
        ctx.mutate { current, now ->
            val planet = current.requireOwnedPlanet(planetId)
            val order = planet.orbitalDefenseBuildQueue.firstOrNull { it.orderId == orderId }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Заказ не найден в очереди орбитальной обороны")

            val orbitalSlot = planet.slots.firstOrNull { it.type == BuildingType.ORBITAL_DEFENSE }
            val orbitalLevel = (orbitalSlot?.level ?: 1).coerceAtLeast(1)
            val totalDurationMs = Economy.orbitalDefenseBuildSeconds(
                orbitalLevel,
                order.remainingCount,
                current.techTree
            ) * 1000L
            val coreCost = current.chargeCores(
                completesAt = order.completesAt,
                now = now,
                balanceConfig = ctx.balance(),
                totalDurationMs = totalDurationMs
            )

            val updatedPlanet = planet.copy(
                orbitalDefenseBuildQueue = planet.orbitalDefenseBuildQueue - order
            )
            // Увеличиваем уровень ORBITAL_DEFENSE на количество турелей.
            val upgradedSlots = updatedPlanet.slots.map { slot ->
                if (slot.type == BuildingType.ORBITAL_DEFENSE) {
                    slot.copy(level = slot.level + order.remainingCount)
                } else slot
            }
            current
                .replacePlanet(updatedPlanet.copy(slots = upgradedSlots))
                .copy(player = current.player.copy(voidCores = current.player.voidCores - coreCost))
        }

    suspend fun speedUpShipBuild(planetId: String, orderId: String): GameState =
        ctx.mutate { current, now ->
            val planet = current.requireOwnedPlanet(planetId)
            val order = planet.shipBuildQueue.firstOrNull { it.orderId == orderId }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Заказ не найден в очереди верфи")

            val techLabLevel = planet.slots
                .filter { it.type == BuildingType.TECH_LAB }
                .maxOfOrNull { it.level } ?: 0
            val totalDurationMs = Economy.shipBuildSeconds(order.shipType, techLabLevel) *
                order.remainingCount.toLong() * 1000L
            val coreCost = current.chargeCores(
                completesAt = order.completesAt,
                now = now,
                balanceConfig = ctx.balance(),
                totalDurationMs = totalDurationMs
            )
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
                .copy(empireEvents = current.empireEvents + EmpireEvent(
                    id = ctx.eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.SHIP_BUILT,
                    title = "ВЕРФЬ (УСКОРЕНИЕ): ${order.shipType.hull.displayName}",
                    detail = "${order.remainingCount} ШТ.",
                    planetId = planetId
                ))
        }

    suspend fun speedUpTroopBuild(planetId: String, orderId: String): GameState =
        ctx.mutate { current, now ->
            val planet = current.requireOwnedPlanet(planetId)
            val order = planet.troopBuildQueue.firstOrNull { it.orderId == orderId }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Заказ не найден в очереди казармы")

            val techLabLevel = planet.slots
                .filter { it.type == BuildingType.TECH_LAB }
                .maxOfOrNull { it.level } ?: 0
            val perUnitSeconds = (com.voidalliances.core.model.TroopCatalog.buildSeconds(order.troopType).toDouble() /
                (1.0 + 0.1 * techLabLevel)).toLong().coerceAtLeast(1L)
            val totalDurationMs = perUnitSeconds * order.remainingCount.toLong() * 1000L
            val coreCost = current.chargeCores(
                completesAt = order.completesAt,
                now = now,
                balanceConfig = ctx.balance(),
                totalDurationMs = totalDurationMs
            )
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
                .copy(empireEvents = current.empireEvents + EmpireEvent(
                    id = ctx.eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.TROOP_BUILT,
                    title = "КАЗАРМА (УСКОРЕНИЕ): ${order.troopType.displayName}",
                    detail = "${order.remainingCount} ШТ.",
                    planetId = planetId
                ))
        }
}