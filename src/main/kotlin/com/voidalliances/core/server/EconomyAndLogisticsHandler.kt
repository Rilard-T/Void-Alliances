package com.voidalliances.core.server

import com.voidalliances.core.alliance.AiWorldOps
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.economy.DailyContracts
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.CosmeticCatalog
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.equippedWith
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.progression.CommanderXpSource
import com.voidalliances.core.tech.TechTree
import kotlin.random.Random

/**
 * Экономика, контракты, косметика, варп-маяки и авто-маршруты грузов (Шаг 3
 * рефакторинга: 1-в-1 перенос из [LocalAuthoritativeServer], логика, строки и
 * порядок мутаций не менялись).
 *
 * Мосты наружу — только через [ServerContext]: `mutate` (догон времени + publish
 * + persist) и чтение `balance`.
 */
internal class EconomyAndLogisticsHandler(private val ctx: ServerContext) {

    /** Создать авто-маршрут грузового транспорта между своими колониями. */
    suspend fun createCargoAutoRoute(
        fromPlanetId: String,
        toPlanetId: String,
        metalAmount: Double,
        gasAmount: Double,
        crystalsAmount: Double,
        keepReserveMetal: Double,
        keepReserveGas: Double,
        keepReserveCrystals: Double,
    ): GameState = createBidirectionalCargoAutoRoute(
        fromPlanetId = fromPlanetId,
        toPlanetId = toPlanetId,
        metalAmount = metalAmount,
        gasAmount = gasAmount,
        crystalsAmount = crystalsAmount,
        keepReserveMetal = keepReserveMetal,
        keepReserveGas = keepReserveGas,
        keepReserveCrystals = keepReserveCrystals
    )

    /** [V66a-2] Создать двусторонний авто-маршрут A <-> B с резервом склада. */
    suspend fun createBidirectionalCargoAutoRoute(
        fromPlanetId: String,
        toPlanetId: String,
        metalAmount: Double,
        gasAmount: Double,
        crystalsAmount: Double,
        keepReserveMetal: Double = 0.0,
        keepReserveGas: Double = 0.0,
        keepReserveCrystals: Double = 0.0,
        returnMetalAmount: Double = 0.0,
        returnGasAmount: Double = 0.0,
        returnCrystalAmount: Double = 0.0,
        reservePercent: Int = 0,
    ): GameState = ctx.mutate { current, now ->
        CargoRouteOps.create(
            state = current,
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
            reservePercent = reservePercent,
            now = now
        )
    }

    /** Включить или приостановить авто-маршрут. */
    suspend fun toggleCargoAutoRoute(routeId: String, enabled: Boolean): GameState =
        ctx.mutate { current, _ -> CargoRouteOps.toggle(current, routeId, enabled) }

    /** Удалить авто-маршрут. */
    suspend fun deleteCargoAutoRoute(routeId: String): GameState =
        ctx.mutate { current, _ -> CargoRouteOps.delete(current, routeId) }

    suspend fun equipCosmetic(itemId: String): GameState = ctx.mutate { current, _ ->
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
     * Активный поиск событий сканером.
     *
     * Доступен только в системе, где у игрока есть планета со сканером
     * (`scannerLevel > 0`), уважает кулдаун и лимит активных событий, а место
     * события выбирается с разбросом по системе.
     */
    suspend fun scanForEvent(systemId: String): GameState = ctx.mutate { current, now ->
        val scanner = current.planets
            .filter { it.ownerId == current.player.id && it.systemId == systemId }
            .maxByOrNull { it.scannerLevel }
        if (scanner == null) {
            throw GameException(GameErrorCode.NOT_FOUND, "В этой системе нет вашей планеты со сканером")
        }
        if (scanner.scannerLevel <= 0) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Сканер не построен: нужен уровень 1+")
        }
        val readyAt = current.eventScanCooldowns[systemId] ?: 0L
        if (now < readyAt) {
            val seconds = ((readyAt - now) / 1000L).coerceAtLeast(1L)
            throw GameException(GameErrorCode.INVALID_REQUEST, "Сканер перезаряжается: $seconds с")
        }
        if (!EventSpawnRules.canSpawn(systemId, current.anomalies, now, ctx.balance().events.maxActivePerSystem)) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "В системе уже ${ctx.balance().events.maxActivePerSystem} активных событий"
            )
        }
        val seed = (now / 1000L) * 31 + systemId.hashCode()
        val spot = EventSpawnRules.pickSpot(
            systemId = systemId,
            planets = current.planets,
            anomalies = current.anomalies,
            now = now,
            seed = seed,
            minDistance = ctx.balance().events.minDistance
        ) ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Свободных точек в системе нет")
        val system = current.system(systemId)
        val gasGiants = current.planets.count {
            it.systemId == systemId && it.biome == com.voidalliances.core.model.Biome.GAS_GIANT
        }
        val type = EventSpawnRules.rollAnomalyType(
            starClass = system?.starClass ?: com.voidalliances.core.model.StarClass.G,
            gasGiantsInSystem = gasGiants,
            roll = Random(seed).nextInt(10_000)
        )
        val balanceConfig = ctx.balance()
        val anomaly = buildAnomaly(
            type = type,
            systemId = systemId,
            now = now,
            spot = spot,
            balanceConfig = balanceConfig,
            idPrefix = "anomaly_scan",
            entityId = ctx.entityId,
            referenceHourly = Economy.referenceHourlyIncome(current, balanceConfig),
            system = system,
            playerBaselinePower = com.voidalliances.core.balance.WorldDifficulty.typicalPlayerFleetPower(current),
            seed = seed,
        )
        current.copy(
            anomalies = current.anomalies + anomaly,
            eventScanCooldowns = current.eventScanCooldowns + (systemId to now + ctx.balance().events.scannerCooldownMs)
        )
    }

    /** Построить варп-маяк в системе колонии со склада этой колонии. */
    suspend fun buildWarpBeacon(planetId: String): GameState = ctx.mutate { current, now ->
        WarpBeaconOps.build(current, planetId, now, ctx.balance().warpBeacons)
    }

    /** Отремонтировать повреждённый варп-маяк системы со склада колонии. */
    suspend fun repairWarpBeacon(planetId: String): GameState = ctx.mutate { current, _ ->
        WarpBeaconOps.repair(current, planetId, ctx.balance().warpBeacons)
    }

    // ---------------------------------------------------------------------
    // Контракты NPC-связных (Aegis Union, Vespera Pact, Xylar Hive)
    // ---------------------------------------------------------------------

    suspend fun acceptContract(contractId: String, planetId: String): GameState = ctx.mutate { current, now ->
        current.requireOwnedPlanet(planetId)
        val hqLevel = Contracts.empireHqLevel(current.planets, current.player.id)
        val board = Contracts.normalize(
            current.contracts,
            current.worldSeed,
            now,
            hqLevel,
            hourlyIncome = current.contractHourlyIncome(ctx.balance())
        )
        val offer = board.offer(contractId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Контракт $contractId не найден")
        if (offer.status != com.voidalliances.core.contracts.ContractStatus.OFFERED) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Контракт уже принят")
        }
        if (offer.expiresAt in 1..now) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Срок контракта истёк")
        }
        val standing = board.standingFor(offer.broker)
        if (standing.cooldownUntil > now) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Связной ${offer.broker.displayName} на кулдауне: новые контракты после ${
                    standing.cooldownUntil
                }"
            )
        }
        current.copy(contracts = Contracts.accept(board, contractId, now))
    }

    suspend fun deliverContract(contractId: String, planetId: String): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        val hqLevel = Contracts.empireHqLevel(current.planets, current.player.id)
        val board = Contracts.advance(
            current.contracts,
            now,
            current.worldSeed,
            hqLevel,
            hourlyIncome = current.contractHourlyIncome(ctx.balance())
        )
        val contract = board.offer(contractId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Контракт $contractId не найден")
        if (contract.status != com.voidalliances.core.contracts.ContractStatus.ACTIVE) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Сначала примите контракт")
        }
        val available = planet.resources.amountOf(contract.resource)
        val delivery = Contracts.deliver(board, contractId, available, now)
            ?: throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "На складе ${planet.name} нет ${contract.resource.shortLabel} для поставки"
            )
        val spent = com.voidalliances.core.model.Resources.ZERO.withAmountOf(contract.resource, delivery.spent)
        val updatedPlanet = planet.copy(resources = planet.resources - spent + delivery.reward)
        var next = current.replacePlanet(updatedPlanet).copy(contracts = delivery.board)
        if (delivery.completed) {
            next = next.copy(
                player = next.player.copy(voidCores = next.player.voidCores + delivery.rewardVoidCores),
                alliances = AiWorldOps.adjustTensionForBroker(
                    alliances = next.alliances,
                    playerId = next.player.id,
                    broker = delivery.contract.broker,
                    delta = -ctx.balance().aiEmpire.tensionContractDelta
                )
            )
            next = next.recordDailyProgress(DailyTaskKind.COMPLETE_FACTION_CONTRACT, 1, now, ctx.balance())
            next = next.withContractEvent(
                kind = EmpireEventKind.CONTRACT_COMPLETED,
                now = now,
                title = "КОНТРАКТ: ${delivery.contract.title}",
                detail = "${delivery.contract.broker.displayName} · +${delivery.reputationGain} РЕПУТАЦИИ · " +
                    "+${delivery.rewardVoidCores} VC",
                planetId = planet.id,
                eventId = ctx.eventId,
            )
            next = CommanderProgression.addXp(
                next,
                CommanderProgression.xpFor(CommanderXpSource.FACTION_CONTRACT),
                CommanderXpSource.FACTION_CONTRACT,
                now,
                ctx.eventId
            )
        }
        next
    }

    suspend fun declineContract(contractId: String): GameState = ctx.mutate { current, now ->
        val hqLevel = Contracts.empireHqLevel(current.planets, current.player.id)
        val board = Contracts.normalize(
            current.contracts,
            current.worldSeed,
            now,
            hqLevel,
            hourlyIncome = current.contractHourlyIncome(ctx.balance())
        )
        val offer = board.offer(contractId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Контракт $contractId не найден")
        val updated = Contracts.decline(board, contractId, now)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Контракт $contractId не найден")
        current.copy(
            contracts = updated,
            alliances = AiWorldOps.adjustTensionForBroker(
                alliances = current.alliances,
                playerId = current.player.id,
                broker = offer.broker,
                delta = ctx.balance().aiEmpire.tensionDeclineDelta
            )
        ).withContractEvent(
            kind = EmpireEventKind.CONTRACT_DECLINED,
            now = now,
            title = "ОТКАЗ: ${offer.broker.displayName}",
            detail = "СЛОТ СВОБОДЕН · КУЛДАУН ${
                (Contracts.declineCooldownMs(board.standingFor(offer.broker).reputation) / 60_000L)
            } МИН · ДОСТАВЛЕННОЕ НЕ ВОЗВРАЩАЕТСЯ",
            planetId = null,
            eventId = ctx.eventId,
        )
    }

    suspend fun replaceContract(contractId: String): GameState = ctx.mutate { current, now ->
        val hqLevel = Contracts.empireHqLevel(current.planets, current.player.id)
        val hourlyIncome = current.contractHourlyIncome(ctx.balance())
        val board = Contracts.normalize(
            current.contracts,
            current.worldSeed,
            now,
            hqLevel,
            hourlyIncome = hourlyIncome
        )
        val offer = board.offer(contractId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Контракт $contractId не найден")
        if (offer.status != com.voidalliances.core.contracts.ContractStatus.OFFERED) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Заменить можно только предложенный контракт")
        }
        val updated = Contracts.replace(board, contractId, now, hqLevel, hourlyIncome)
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Замена недоступна")
        current.copy(contracts = updated)
    }

    suspend fun speedUpContractRefresh(): GameState {
        var preAdvanceBoard: com.voidalliances.core.contracts.NpcContractBoard? = null
        return ctx.mutate(onPreAdvance = { pre -> preAdvanceBoard = pre.contracts }) { current, now ->
            val raw = preAdvanceBoard ?: current.contracts
            val hqLevel = Contracts.empireHqLevel(current.planets, current.player.id)
            val hourlyIncome = current.contractHourlyIncome(ctx.balance())
            val board = Contracts.advance(
                current.contracts,
                now,
                current.worldSeed,
                hqLevel,
                hourlyIncome = hourlyIncome
            )
            // [V63i] Если доска до тика была пустой или окно обновления уже наступило,
            // `Contracts.advance` уже бесплатно обновил предложения — не списываем VC зря.
            val wasEmpty = raw.offers.isEmpty() || current.contracts.offers.isEmpty()
            val windowAlreadyOpen = raw.refreshAt <= 0L || Contracts.refreshRemainingMs(raw, now) <= 0L
            if (wasEmpty || windowAlreadyOpen) {
                if (board.offers.isNotEmpty()) {
                    return@mutate current.copy(contracts = board)
                }
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Нет доступных контрактов для обновления: VC не списаны"
                )
            }
            if (!Contracts.canSpeedUp(board, now)) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Все связные на кулдауне или заняты активными контрактами: ускорять обновление некому"
                )
            }
            val updatedBoard = Contracts.speedUp(board, now, hqLevel, hourlyIncome)
            // [V63i] Жёсткий пост-гард: если ускорение не породило новых предложений, VC не списываем.
            if (updatedBoard.offers.isEmpty() || updatedBoard.offers == board.offers) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Обновление контрактов не дало новых предложений: VC не списаны"
                )
            }
            val cost = Contracts.refreshCost(board)
            if (current.player.voidCores < cost) {
                throw GameException(
                    GameErrorCode.INSUFFICIENT_CORES,
                    "Нужно $cost VC, доступно ${current.player.voidCores}"
                )
            }
            current.copy(
                player = current.player.copy(voidCores = current.player.voidCores - cost),
                contracts = updatedBoard,
            )
        }
    }

    suspend fun startResearch(techId: String, planetId: String?): GameState = ctx.mutate { current, now ->
        val tech = TechTree.byId(techId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Технология $techId не найдена")
        val target = if (planetId != null) {
            current.requireOwnedPlanet(planetId)
        } else {
            current.ownedPlanets().firstOrNull()
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Нет подконтрольной планеты для оплаты исследования")
        }
        val techLabLevel = TechTree.empireTechLabLevel(current.planets, current.player.id)
        TechTree.researchBlockReason(current.techTree, techId, techLabLevel, current.player.faction)?.let { reason ->
            throw GameException(GameErrorCode.INVALID_REQUEST, reason)
        }
        val missingLabel = TechTree.missingResourcesLabel(tech.cost, target.resources)
        if (missingLabel != null) {
            val missing = Resources(
                metal = (tech.cost.metal - target.resources.metal).coerceAtLeast(0.0),
                gas = (tech.cost.gas - target.resources.gas).coerceAtLeast(0.0),
                crystals = (tech.cost.crystals - target.resources.crystals).coerceAtLeast(0.0)
            )
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Недостаточно ресурсов на складе ${target.name}: не хватает ${missing.formatCompact()}"
            )
        }
        if (tech.vcCost > 0L && current.player.voidCores < tech.vcCost) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_CORES,
                "Нужно ${tech.vcCost} VC, доступно ${current.player.voidCores}"
            )
        }
        val updatedPlanet = target.copy(resources = (target.resources - tech.cost).nonNegative())
        val updatedPlayer = if (tech.vcCost > 0L) {
            current.player.copy(voidCores = current.player.voidCores - tech.vcCost)
        } else {
            current.player
        }
        current.replacePlanet(updatedPlanet).copy(
            player = updatedPlayer,
            techTree = TechTree.start(
                current.techTree,
                techId,
                now,
                techLabLevel,
                current.player.faction,
                sourcePlanetId = target.id
            )
        ).recordDailyProgress(DailyTaskKind.START_RESEARCH, 1, now, ctx.balance())
    }

    suspend fun cancelResearch(): GameState = ctx.mutate { current, now ->
        current.copy(techTree = TechTree.cancelResearch(current.techTree))
    }

    suspend fun speedUpResearch(): GameState = ctx.mutate { current, now ->
        val research = current.techTree.research
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Нет активного исследования")
        val coreCost = current.chargeCores(completesAt = research.completesAt, now = now, kind = SpeedupKind.STANDARD, balanceConfig = ctx.balance())
        val completed = current.copy(
            player = current.player.copy(voidCores = current.player.voidCores - coreCost),
            techTree = current.techTree.copy(
                completed = current.techTree.completed + research.techId,
                research = null
            )
        )
        // [V66a-2] Базовый XP за исследование; ускорение за VC бонуса не даёт.
        CommanderProgression.addXp(
            completed,
            CommanderProgression.xpFor(CommanderXpSource.TECH_COMPLETE, speedupWithVc = true),
            CommanderXpSource.TECH_COMPLETE,
            now,
            ctx.eventId
        )
    }

    // ---------------------------------------------------------------------
    // Ежедневные контракты (Daily Contracts)
    // ---------------------------------------------------------------------

    suspend fun claimDailyTask(taskId: String, targetPlanetId: String): GameState = ctx.mutate { current, now ->
        val planet = resolveDailyRewardPlanet(current, targetPlanetId)
        val board = DailyContracts.ensureCurrentDay(current, now, ctx.balance())
        val claim = DailyContracts.claimTask(board, taskId)
        applyDailyClaim(
            state = current,
            planet = planet,
            claim = claim,
            now = now,
            eventTitle = "ЕЖЕДНЕВНЫЙ КОНТРАКТ: ${claim.title.uppercase()}"
        )
    }

    suspend fun claimDailySeriesBonus(targetPlanetId: String): GameState = ctx.mutate { current, now ->
        val planet = resolveDailyRewardPlanet(current, targetPlanetId)
        val board = DailyContracts.ensureCurrentDay(current, now, ctx.balance())
        val claim = DailyContracts.claimSeriesBonus(board)
        applyDailyClaim(
            state = current,
            planet = planet,
            claim = claim,
            now = now,
            eventTitle = "ДНЕВНОЙ БОНУС СЕРИИ"
        )
    }

    private fun resolveDailyRewardPlanet(
        state: GameState,
        targetPlanetId: String
    ): com.voidalliances.core.model.Planet =
        if (targetPlanetId.isNotBlank()) {
            state.requireOwnedPlanet(targetPlanetId)
        } else {
            state.ownedPlanets().firstOrNull()
                ?: throw GameException(
                    GameErrorCode.NOT_FOUND,
                    "Нет подконтрольной колонии для получения награды"
                )
        }

    private fun applyDailyClaim(
        state: GameState,
        planet: com.voidalliances.core.model.Planet,
        claim: com.voidalliances.core.economy.DailyClaimResult,
        now: Long,
        eventTitle: String
    ): GameState {
        val updatedPlanet = planet.copy(resources = planet.resources + claim.rewardResources)
        val updatedPlayer = state.player.copy(
            voidCores = state.player.voidCores + claim.rewardVoidCores.toLong()
        )
        val detailParts = buildList {
            if (claim.rewardResources.metal > 0.5) add("+${claim.rewardResources.metal.toLong()} MTL")
            if (claim.rewardResources.gas > 0.5) add("+${claim.rewardResources.gas.toLong()} GAS")
            if (claim.rewardResources.crystals > 0.5) add("+${claim.rewardResources.crystals.toLong()} CRY")
            if (claim.rewardVoidCores > 0) add("+${claim.rewardVoidCores} VC")
            add(planet.name.uppercase())
        }
        val rewarded = state
            .replacePlanet(updatedPlanet)
            .copy(
                player = updatedPlayer,
                dailyContractBoard = claim.board
            )
            .withContractEvent(
                kind = EmpireEventKind.CONTRACT_COMPLETED,
                now = now,
                title = eventTitle,
                detail = detailParts.joinToString(" · "),
                planetId = planet.id,
                eventId = ctx.eventId
            )
        return CommanderProgression.addXp(
            rewarded,
            CommanderProgression.xpFor(CommanderXpSource.DAILY_CONTRACT),
            CommanderXpSource.DAILY_CONTRACT,
            now,
            ctx.eventId
        )
    }
}