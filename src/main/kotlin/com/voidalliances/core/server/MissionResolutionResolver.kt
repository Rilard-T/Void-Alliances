package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipOps
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipLoad
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlanetIntelReport
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.SpyReport
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.progression.CommanderXpSource
import com.voidalliances.core.raid.PirateCitadelOps
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState

/**
 * Общее изменяемое состояние одного тика разрешения миссий.
 *
 * Все коллекции мутируются ровно в том же порядке, что и в прежнем монолите
 * `LocalAuthoritativeServer.advance`, сохраняя детерминизм от `seed`.
 */
internal class MissionTickScratch(
    val state: GameState,
    val now: Long,
    val balanceConfig: BalanceConfig,
    val planets: MutableMap<String, Planet>,
    val anomalies: MutableMap<String, SpaceAnomaly>,
    var player: PlayerProfile,
    val reports: MutableList<BattleReport>,
    val ownedCosmetics: MutableSet<String>,
    val resolvedFleets: MutableList<FleetMission>,
    val flagshipLoads: MutableList<FlagshipLoad>,
    val spyReportsToAdd: MutableMap<String, SpyReport>,
    val planetIntelToAdd: MutableMap<String, PlanetIntelReport>,
    val empireEventsToAdd: MutableList<EmpireEvent>,
    val clearedCitadels: MutableSet<String>,
    var completedOperations: Int = 0,
    val tensionDeltas: MutableMap<String, Int> = mutableMapOf(),
    val clearedAnomalyIdsThisTick: MutableSet<String> = mutableSetOf(),
)

/**
 * Детерминированный резолвер фаз миссий (`IN_TRANSIT`, `ARRIVED`, `RETURNING`),
 * перебросок, колонизации, разведки, транспорта и боевых столкновений (цитадели,
 * аномалии, PvP-штурм планет).
 *
 * Шаг 4 рефакторинга: 1-в-1 перенос цикла миссий из `LocalAuthoritativeServer.advance`.
 */
internal class MissionResolutionResolver(
    private val combatEngine: CombatEngine,
    private val eventId: () -> String,
) {

    /** [V66a-2] Начисляет XP Командира и переносит вехи/события в общее состояние тика. */
    private fun awardCommanderXp(
        scratch: MissionTickScratch,
        source: CommanderXpSource,
        now: Long
    ) {
        val snapshot = scratch.state.copy(
            player = scratch.player,
            planets = scratch.planets.values.toList()
        )
        val beforeIds = snapshot.empireEvents.mapTo(HashSet()) { it.id }
        val awarded = CommanderProgression.addXp(
            snapshot,
            CommanderProgression.xpFor(source),
            source,
            now,
            eventId
        )
        scratch.player = awarded.player
        awarded.planets.forEach { scratch.planets[it.id] = it }
        scratch.empireEventsToAdd += awarded.empireEvents.filter { it.id !in beforeIds }
    }

    fun resolveMissions(scratch: MissionTickScratch) {
        val state = scratch.state
        val now = scratch.now
        val balanceConfig = scratch.balanceConfig

        val returningMissions = mutableListOf<FleetMission>()
        val inTransitNotArrived = mutableListOf<FleetMission>()
        val justEnteredOrbit = mutableListOf<FleetMission>()
        val orbitingOrDue = mutableListOf<FleetMission>()

        for (mission in state.fleets) {
            if (mission.status == MissionStatus.RETURNING) {
                returningMissions += mission
                continue
            }
            if (now < mission.arrivalTime) {
                inTransitNotArrived += mission
                continue
            }
            // [V62e-7a] Переброска флагмана на свою колонию — чистый перелёт без орбитальной процедуры.
            val isFlagshipRelocation = mission.missionType == MissionType.DEPLOY &&
                MissionRules.hasFlagship(mission.ships)
            if (mission.status == MissionStatus.IN_TRANSIT && !isFlagshipRelocation) {
                justEnteredOrbit += mission.copy(
                    status = MissionStatus.ARRIVED,
                    orbitStartedAt = mission.arrivalTime,
                    orbitEndsAt = mission.arrivalTime + MissionRules.orbitProcedureMs(mission, balanceConfig)
                )
            } else {
                val orbitStartedAt = if (mission.orbitStartedAt > 0L) mission.orbitStartedAt else mission.arrivalTime
                val orbitEndsAt = if (isFlagshipRelocation) {
                    mission.arrivalTime
                } else if (mission.orbitEndsAt > orbitStartedAt) {
                    mission.orbitEndsAt
                } else {
                    mission.arrivalTime + MissionRules.orbitProcedureMs(mission, balanceConfig)
                }
                orbitingOrDue += mission.copy(
                    status = if (isFlagshipRelocation) MissionStatus.ARRIVED else mission.status,
                    orbitStartedAt = orbitStartedAt,
                    orbitEndsAt = orbitEndsAt
                )
            }
        }

        // 1. Обратные рейсы в детерминированном порядке (arrivalTime, missionId).
        returningMissions
            .sortedWith(compareBy<FleetMission> { it.arrivalTime }.thenBy { it.missionId })
            .forEach { resolveReturningMission(scratch, it) }

        // 2. [V71b] Орбитальный перехват на пульсарных аномалиях: если во время орбитальной
        //    фазы на пульсаре прибывает враждебный флот (не союзный альянс), запускается
        //    орбитальный бой перехвата через CombatEngine.
        val pulsarCandidates = (orbitingOrDue + justEnteredOrbit).filter { m ->
            val aId = m.targetAnomalyId ?: return@filter false
            val anomaly = scratch.anomalies[aId] ?: return@filter false
            state.system(anomaly.systemId)?.starClass == StarClass.PULSAR
        }
        val interceptedUpdates = mutableMapOf<String, FleetMission>()
        val interceptedEliminated = mutableSetOf<String>()
        pulsarCandidates
            .groupBy { it.targetAnomalyId!! }
            .toSortedMap()
            .forEach { (anomalyId, group) ->
                if (group.size < 2) return@forEach
                val anomaly = scratch.anomalies[anomalyId] ?: return@forEach
                val ordered = group.sortedWith(compareBy<FleetMission> { it.arrivalTime }.thenBy { it.missionId })
                var holder = ordered.first()
                for (idx in 1 until ordered.size) {
                    val challenger = ordered[idx]
                    val overlapsOrbit = challenger.arrivalTime <= holder.orbitEndsAt
                    if (overlapsOrbit && areHostileMissionOwners(state, holder.ownerId, challenger.ownerId)) {
                        val winner = resolvePulsarOrbitalInterception(scratch, anomaly, holder, challenger)
                        if (winner == null) {
                            interceptedEliminated += holder.missionId
                            interceptedEliminated += challenger.missionId
                            break
                        } else if (winner.missionId == challenger.missionId) {
                            interceptedEliminated += holder.missionId
                            holder = winner
                            interceptedUpdates[holder.missionId] = holder
                        } else {
                            interceptedEliminated += challenger.missionId
                            holder = winner
                            interceptedUpdates[holder.missionId] = holder
                        }
                    }
                }
            }

        // Оставляем ещё не прибывшие миссии (до финальной проверки зачищенных аномалий).
        val pendingAfterTick = mutableListOf<FleetMission>()
        pendingAfterTick += inTransitNotArrived

        // Миссии, только что вошедшие на орбиту (и не выбывшие в пульсарном перехвате).
        justEnteredOrbit.forEach { m ->
            if (m.missionId in interceptedEliminated) return@forEach
            val updated = interceptedUpdates[m.missionId] ?: m
            pendingAfterTick += updated
        }

        // 3. Разрешение готовых миссий в строгом детерминированном порядке:
        //    - обычные/пульсарные аномалии: (orbitEndsAt, missionId) — гонка за финиш;
        //    - планеты и цитадели: (arrivalTime, missionId) — последовательный штурм.
        val readyToResolve = mutableListOf<FleetMission>()
        orbitingOrDue.forEach { m ->
            if (m.missionId in interceptedEliminated) return@forEach
            val updated = interceptedUpdates[m.missionId] ?: m
            val isFlagshipRelocation = updated.missionType == MissionType.DEPLOY &&
                MissionRules.hasFlagship(updated.ships)
            if (!isFlagshipRelocation && now < updated.orbitEndsAt) {
                pendingAfterTick += updated
            } else {
                readyToResolve += updated
            }
        }

        val orderedReady = readyToResolve.sortedWith(
            compareBy<FleetMission>(
                { if (it.targetAnomalyId != null) 0 else 1 },
                { if (it.targetAnomalyId != null) it.orbitEndsAt else it.arrivalTime },
                { it.missionId }
            )
        )

        for (orbitMission in orderedReady) {
            val targetAnomaly = orbitMission.targetAnomalyId?.let { scratch.anomalies[it] }
            val targetPlanet = orbitMission.targetPlanetId?.let { scratch.planets[it] }

            when {
                // --- Штурм пиратской цитадели в межзвёздном пространстве ---
                orbitMission.targetCitadelId != null ->
                    resolveCitadelAssault(scratch, orbitMission)

                // --- PvE: рейд на аномалию ---
                orbitMission.targetAnomalyId != null ->
                    resolveAnomalyMission(scratch, orbitMission, orbitMission.targetAnomalyId, targetAnomaly)

                // Цели больше нет: флот возвращается домой по таймеру.
                targetPlanet == null ->
                    scheduleReturn(scratch, orbitMission, orbitMission.ships, orbitMission.troops, null, targetOrbit = 0)

                // --- Переброска: флот остаётся на своей планете, возврата нет ---
                orbitMission.missionType == MissionType.DEPLOY ->
                    resolveDeployMission(scratch, orbitMission, targetPlanet)

                // --- Колонизация: на планете остаётся десант, флот летит домой ---
                orbitMission.missionType == MissionType.COLONIZE ->
                    resolveColonizeMission(scratch, orbitMission, targetPlanet)

                // --- Разведка: отчёт по завершении процедуры + автовозврат ---
                orbitMission.missionType == MissionType.SPY ->
                    resolveSpyMission(scratch, orbitMission, targetPlanet)

                // --- Транспорт: на своей колонии выгружается и остаётся на орбите назначения ---
                orbitMission.missionType == MissionType.TRANSPORT ->
                    resolveTransportMission(scratch, orbitMission, targetPlanet)

                // --- PvP: штурм планеты ---
                else ->
                    resolvePlanetAssault(scratch, orbitMission, targetPlanet)
            }
        }

        // 4. [V71b] Гонка за финиш на обычной аномалии: если аномалия зачищена в этот тик,
        //    все остальные нацеленные на неё флоты в тот же тик получают событие
        //    «Цель уже зачищена» и без потерь разворачиваются в RETURNING.
        val clearedNow = scratch.clearedAnomalyIdsThisTick
        pendingAfterTick.forEach { mission ->
            val aId = mission.targetAnomalyId
            if (aId != null && aId in clearedNow) {
                emitAnomalyAlreadyClearedEvent(scratch, mission, aId)
                scheduleReturn(
                    scratch,
                    mission,
                    mission.ships,
                    mission.troops,
                    mission.targetSystemId ?: state.systemIdOf(aId),
                    targetOrbit = 0
                )
            } else {
                scratch.resolvedFleets += mission
            }
        }
    }

    /** [V71b] Являются ли два владельца миссий враждебными (не один игрок и не союзники по альянсу). */
    private fun areHostileMissionOwners(state: GameState, ownerA: String, ownerB: String): Boolean {
        if (ownerA == ownerB) return false
        val sameAlliance = state.alliances.any { alliance ->
            (alliance.contains(ownerA) && alliance.contains(ownerB)) ||
                (alliance.contains(ownerA) && alliance.diplomacy[ownerB] == DiplomaticStatus.ALLY) ||
                (alliance.contains(ownerB) && alliance.diplomacy[ownerA] == DiplomaticStatus.ALLY)
        }
        return !sameAlliance
    }

    /** [V71b] Детерминированный seed орбитального боя перехвата на пульсаре. */
    private fun interceptSeed(holder: FleetMission, challenger: FleetMission): Long {
        val h1 = holder.missionId.hashCode().toLong() * 0x9E37_79B9L
        val h2 = challenger.missionId.hashCode().toLong() * 0x85EB_CA6BL
        return maxOf(holder.arrivalTime, challenger.arrivalTime) xor h1 xor h2
    }

    /**
     * [V71b] Орбитальный бой перехвата двух враждебных флотов на пульсарной аномалии.
     * Возвращает миссию победителя с выжившими кораблями (или `null` при взаимном уничтожении).
     */
    private fun resolvePulsarOrbitalInterception(
        scratch: MissionTickScratch,
        anomaly: SpaceAnomaly,
        holder: FleetMission,
        challenger: FleetMission,
    ): FleetMission? {
        val state = scratch.state
        val now = scratch.now
        val balanceConfig = scratch.balanceConfig
        val planets = scratch.planets

        val orbitalZone = Planet(
            id = anomaly.id,
            systemId = anomaly.systemId,
            ownerId = holder.ownerId,
            name = "Орбита: ${anomaly.type.displayName}",
            biome = Biome.BARREN,
            slots = emptyList(),
            garrison = emptyMap(),
            stationedFleet = holder.ships
        )
        val challengerIsPlayer = challenger.ownerId == state.player.id
        val holderIsPlayer = holder.ownerId == state.player.id
        val resolution = combatEngine.resolve(
            BattleSetup(
                planet = orbitalZone,
                attacker = BattleForce(
                    playerId = challenger.ownerId,
                    faction = state.factionOf(challenger.ownerId),
                    ships = challenger.ships,
                    troops = emptyMap(),
                    cosmetics = if (challengerIsPlayer) state.player.cosmetics else CosmeticLoadout(),
                    defenseMultiplier = if (challengerIsPlayer) TechTree.defenseMultiplier(state.techTree) else 1.0
                ),
                defenderPlayerId = holder.ownerId,
                defenderFaction = state.factionOf(holder.ownerId),
                defenderCosmetics = if (holderIsPlayer) state.player.cosmetics else CosmeticLoadout(),
                seed = interceptSeed(holder, challenger),
                defenderDefenseMultiplier = if (holderIsPlayer) TechTree.defenseMultiplier(state.techTree) else 1.0,
                damageRules = balanceConfig.battleDamage,
                operationKind = BattleOperationKind.ANOMALY_BATTLE,
                attackerTech = if (challengerIsPlayer) state.techTree else TechTreeState(),
                balanceConfig = balanceConfig
            )
        )
        var report = resolution.report
        val challengerWon = report.winnerId == challenger.ownerId
        val loser = if (challengerWon) holder else challenger
        val loserSurvivors = if (challengerWon) report.survivingDefenderShips else report.survivingAttackerShips
        val winner = if (challengerWon) challenger else holder
        val winnerSurvivors = if (challengerWon) report.survivingAttackerShips else report.survivingDefenderShips

        if (loser.ownerId == state.player.id) {
            val battleSnapshot = state.copy(
                planets = planets.values.toList(),
                player = scratch.player
            )
            val warp = FlagshipOps.applyEmergencyWarp(
                state = battleSnapshot,
                report = report,
                originPlanetId = loser.originPlanetId,
                battleSystemId = anomaly.systemId,
                committedShips = loser.ships,
                rules = balanceConfig.flagshipRepair,
                veteran = balanceConfig.flagshipVeteran
            )
            warp.destination?.let { refuge ->
                report = warp.report
                scratch.player = warp.state.player
                warp.state.planets.firstOrNull { it.id == refuge.id }?.let { planets[refuge.id] = it }
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.BATTLE_LOST,
                    title = "АВАРИЙНЫЙ ВАРП: ${refuge.name.uppercase()}",
                    detail = warp.message.uppercase(),
                    planetId = refuge.id,
                    battleId = report.battleId
                )
            }
            val returnShips = if (warp.destination != null) {
                loserSurvivors.filterKeys { it.hull != ShipClass.CARRIER }
            } else {
                loserSurvivors
            }
            scheduleReturn(scratch, loser, returnShips, loser.troops, anomaly.systemId, targetOrbit = 0)
        } else {
            val fallbackReturn = if (loserSurvivors.isNotEmpty()) {
                loserSurvivors
            } else {
                // Флагман проигравшего уходит аварийным возвратом (не уничтожается).
                loser.ships.filterKeys { it.hull == ShipClass.CARRIER }
            }
            scheduleReturn(scratch, loser, fallbackReturn, loser.troops, anomaly.systemId, targetOrbit = 0)
        }

        scratch.reports += report
        val playerInvolved = holderIsPlayer || challengerIsPlayer
        if (playerInvolved) {
            val playerWon = winner.ownerId == state.player.id
            scratch.empireEventsToAdd += EmpireEvent(
                id = eventId(),
                timestamp = now,
                kind = if (playerWon) EmpireEventKind.BATTLE_WON else EmpireEventKind.BATTLE_LOST,
                title = "ОРБИТАЛЬНЫЙ ПЕРЕХВАТ: ${anomaly.type.displayName.uppercase()}",
                detail = if (playerWon) "ПОБЕДА НА ОРБИТЕ ПУЛЬСАРА · РАУНДЫ ${report.spaceRounds}"
                else "ПОРАЖЕНИЕ НА ОРБИТЕ ПУЛЬСАРА · РАУНДЫ ${report.spaceRounds}",
                planetId = if (playerWon) winner.originPlanetId else loser.originPlanetId,
                battleId = report.battleId,
                anomalyId = anomaly.id
            )
        }

        return if (winnerSurvivors.isEmpty()) null else winner.copy(ships = winnerSurvivors)
    }

    private fun emitAnomalyAlreadyClearedEvent(
        scratch: MissionTickScratch,
        mission: FleetMission,
        anomalyId: String
    ) {
        if (mission.ownerId != scratch.state.player.id) return
        val label = (mission.targetName ?: "АНОМАЛИЯ").uppercase()
        scratch.empireEventsToAdd += EmpireEvent(
            id = eventId(),
            timestamp = scratch.now,
            kind = EmpireEventKind.FLEET_RETURNED,
            title = "ЦЕЛЬ УЖЕ ЗАЧИЩЕНА: $label",
            detail = "Цель уже зачищена другим флотом · возврат без потерь",
            planetId = mission.originPlanetId,
            anomalyId = anomalyId
        )
    }

    /** Отправляет выживших обратно на планету-источник (или закрывает миссию). */
    private fun scheduleReturn(
        scratch: MissionTickScratch,
        mission: FleetMission,
        ships: Map<ShipType, Int>,
        troops: Map<TroopType, Int>,
        targetSystemId: String?,
        targetOrbit: Int,
        cargoReturn: Resources? = null
    ) {
        val state = scratch.state
        val now = scratch.now
        val balanceConfig = scratch.balanceConfig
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
        scratch.resolvedFleets += mission.copy(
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

    private fun resolveReturningMission(scratch: MissionTickScratch, mission: FleetMission) {
        val state = scratch.state
        val now = scratch.now
        val balanceConfig = scratch.balanceConfig
        val planets = scratch.planets
        val flagshipLoads = scratch.flagshipLoads

        if (now < mission.arrivalTime) {
            scratch.resolvedFleets += mission
            return
        }
        val home = planets[mission.originPlanetId]
        val homeIsOurs = home != null && home.ownerId == state.player.id
        val liveState = if (homeIsOurs) state else state.copy(planets = planets.values.toList())
        val berth = if (homeIsOurs) home else liveState.ownedBerth(mission.originPlanetId)
        if (home != null && !homeIsOurs && berth != null) {
            // База потеряна, пока флот был в рейде: корабли, десант и груз
            // не отдаются врагу и не телепортируются — флот идёт на
            // ближайшую свою планету своим обычным ходом.
            val seconds = liveState.travelSecondsBetween(
                balanceConfig = balanceConfig,
                originPlanetId = berth.id,
                targetSystemId = home.systemId,
                targetOrbit = home.orbit,
                ships = mission.ships,
                accelerated = mission.targetAnomalyId != null || mission.missionType == MissionType.SPY
            )
            scratch.resolvedFleets += mission.copy(
                originPlanetId = berth.id,
                status = MissionStatus.RETURNING,
                departureTime = now,
                arrivalTime = now + seconds * 1000L
            )
            return
        }
        if (home != null && !homeIsOurs) {
            // [V66a-2] Домашняя точка A потеряна на обратном плече: груз
            // сохраняется, маршрут уходит в мягкую паузу с понятной записью.
            val autoRoute = scratch.player.cargoAutoRoutes.firstOrNull {
                it.activeMissionId == mission.missionId
            }
            if (autoRoute != null && autoRoute.pausedReason != CargoRouteOps.PAUSE_TARGET_CAPTURED) {
                scratch.player = CargoRouteOps.pauseRoute(
                    scratch.player,
                    autoRoute.id,
                    CargoRouteOps.PAUSE_TARGET_CAPTURED
                )
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.TRANSPORT_COMPLETED,
                    title = "АВТОРАЗВОРОТ: ${home.name.uppercase()}",
                    detail = "Точка A потеряна · груз сохранён · маршрут приостановлен",
                    planetId = (berth ?: home).id
                )
            }
        }
        val landing = if (homeIsOurs) home else berth?.let { planets[it.id] ?: it }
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
        val isTrophyCargo = mission.targetAnomalyId != null ||
            mission.targetCitadelId != null ||
            mission.missionType == MissionType.ATTACK ||
            mission.missionType == MissionType.SPY
        val cargoParts = buildList {
            if (mission.cargo.metal > 0.5) add("+${mission.cargo.metal.toLong()} MTL")
            if (mission.cargo.gas > 0.5) add("+${mission.cargo.gas.toLong()} GAS")
            if (mission.cargo.crystals > 0.5) add("+${mission.cargo.crystals.toLong()} CRY")
        }
        val returnDetail = buildList {
            if (shipsSummary.isNotBlank()) add(shipsSummary)
            if (landing != null && cargoParts.isNotEmpty()) {
                val cargoLabel = if (isTrophyCargo) "ТРОФЕИ ВЫГРУЖЕНЫ" else "ГРУЗ"
                add("$cargoLabel: ${cargoParts.joinToString(" · ")}")
            }
        }.joinToString(" · ")
        scratch.empireEventsToAdd += EmpireEvent(
            id = eventId(),
            timestamp = now,
            kind = EmpireEventKind.FLEET_RETURNED,
            title = returnTitle,
            detail = returnDetail,
            planetId = landing?.id ?: mission.originPlanetId
        )
    }

    private fun resolveCitadelAssault(scratch: MissionTickScratch, orbitMission: FleetMission) {
        val state = scratch.state
        val now = scratch.now
        val balanceConfig = scratch.balanceConfig
        val planets = scratch.planets

        val citadel = state.pirateCitadels
            .firstOrNull { it.id == orbitMission.targetCitadelId }
        if (citadel == null || !citadel.isActiveAt(now)) {
            // Цитадель исчезла, пока флот летел: возвращаемся без награды.
            scheduleReturn(scratch, orbitMission, orbitMission.ships, orbitMission.troops, null, targetOrbit = 0)
            return
        }
        val guard = PirateCitadelOps.guardFleet(citadel, state)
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
                operationKind = BattleOperationKind.PIRATE_RAID,
                attackerTech = state.techTree,
                balanceConfig = balanceConfig
            )
        )
        var report = resolution.report
        val wonCitadel = report.winnerId == state.player.id
        var citadelReturnCargo = orbitMission.cargo
        if (wonCitadel) {
            val rawLoot = citadel.rewardResources
            val salvageCap = FleetLoadout.salvageCapacity(
                report.survivingAttackerShips,
                state.techTree,
                balanceConfig
            )
            val availableHold = (salvageCap - orbitMission.cargo.totalUnits).coerceAtLeast(0.0)
            val trim = FleetLoadout.trimToSalvageHold(rawLoot, availableHold)
            val loadedLoot = trim.loaded
            citadelReturnCargo = orbitMission.cargo + loadedLoot
            report = report.copy(
                lootedResources = loadedLoot,
                rewardVoidCores = citadel.rewardVc.coerceAtLeast(0L),
                salvageTruncated = trim.truncated
            )
            // VC и опыт начисляются на 100% сразу; физические MTL/GAS/CRY
            // едут домой в трофейном отсеке (`cargoReturn`).
            scratch.player = scratch.player.copy(
                voidCores = scratch.player.voidCores + citadel.rewardVc.coerceAtLeast(0L)
            )
            scratch.player = FlagshipVeterancy.award(
                state = state.copy(player = scratch.player),
                planetId = orbitMission.originPlanetId,
                ships = orbitMission.ships,
                xp = citadel.bonusFlagshipXp.coerceAtLeast(0),
                rules = balanceConfig.flagshipVeteran
            ).player
            scratch.clearedCitadels += citadel.id
            scratch.completedOperations++
            awardCommanderXp(scratch, CommanderXpSource.BATTLE_PARTICIPATION, now)
            awardCommanderXp(scratch, CommanderXpSource.BATTLE_VICTORY, now)
            val citadelLootParts = buildList {
                if (loadedLoot.metal > 0.5) add("+${loadedLoot.metal.toLong()} MTL")
                if (loadedLoot.gas > 0.5) add("+${loadedLoot.gas.toLong()} GAS")
                if (loadedLoot.crystals > 0.5) add("+${loadedLoot.crystals.toLong()} CRY")
            }
            val citadelDetail = buildList {
                add("ПОБЕДА")
                if (citadelLootParts.isNotEmpty()) {
                    add("НА БОРТУ: ${citadelLootParts.joinToString(" · ")}")
                }
                if (trim.truncated) add("ОТСЕК ЗАПОЛНЕН")
                if (citadel.rewardVc > 0L) add("+${citadel.rewardVc} VC")
                if (citadel.bonusFlagshipXp > 0) add("+${citadel.bonusFlagshipXp} XP")
            }.joinToString(" · ")
            scratch.empireEventsToAdd += EmpireEvent(
                id = eventId(),
                timestamp = now,
                kind = EmpireEventKind.ANOMALY_RAIDED,
                title = "ЦИТАДЕЛЬ ВЗЯТА: ${citadel.name.uppercase()}",
                detail = citadelDetail,
                planetId = orbitMission.originPlanetId,
                battleId = report.battleId
            )
        } else {
            awardCommanderXp(scratch, CommanderXpSource.BATTLE_PARTICIPATION, now)
            // Поражение: флагман уходит аварийным варпом, цитадель остаётся.
            val battleSnapshot = state.copy(planets = planets.values.toList(), player = scratch.player)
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
                scratch.player = warp.state.player
                warp.state.planets.firstOrNull { it.id == refuge.id }?.let { planets[refuge.id] = it }
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.BATTLE_LOST,
                    title = "АВАРИЙНЫЙ ВАРП: ${refuge.name.uppercase()}",
                    detail = warp.message.uppercase(),
                    planetId = refuge.id,
                    battleId = report.battleId
                )
            }
            scratch.empireEventsToAdd += EmpireEvent(
                id = eventId(),
                timestamp = now,
                kind = EmpireEventKind.ANOMALY_FAILED,
                title = "ШТУРМ ПРОВАЛЕН: ${citadel.name.uppercase()}",
                detail = "ОТСТУПЛЕНИЕ",
                planetId = orbitMission.originPlanetId,
                battleId = report.battleId
            )
        }
        scratch.reports += report
        scheduleReturn(
            scratch,
            orbitMission,
            report.survivingAttackerShips,
            report.survivingAttackerTroops,
            null,
            targetOrbit = 0,
            cargoReturn = citadelReturnCargo
        )
    }

    private fun resolveAnomalyMission(
        scratch: MissionTickScratch,
        orbitMission: FleetMission,
        targetAnomalyId: String,
        targetAnomaly: SpaceAnomaly?,
    ) {
        val state = scratch.state
        val now = scratch.now
        val balanceConfig = scratch.balanceConfig
        val planets = scratch.planets
        val anomalies = scratch.anomalies

        if (targetAnomaly == null) {
            if (targetAnomalyId in scratch.clearedAnomalyIdsThisTick) {
                emitAnomalyAlreadyClearedEvent(scratch, orbitMission, targetAnomalyId)
            }
            // Аномалия зачищена другим флотом или истекла: возвращаемся без потерь.
            scheduleReturn(
                scratch,
                orbitMission,
                orbitMission.ships,
                orbitMission.troops,
                orbitMission.targetSystemId ?: state.systemIdOf(targetAnomalyId),
                targetOrbit = 0
            )
            return
        }

        val isPlayerOwner = orbitMission.ownerId == state.player.id

        // Мирный сигнал (без охраны): без боя, VC и опыт начисляются сразу на 100%,
        // а физические ресурсы MTL / GAS / CRY ограничиваются сверху `salvageCapacity`
        // и едут домой в трофейном отсеке.
        if (targetAnomaly.isPeaceful) {
            val rawPeacefulLoot = if (isPlayerOwner) {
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
                targetAnomaly.rewardResources
            }
            val salvageCap = FleetLoadout.salvageCapacity(
                orbitMission.ships,
                if (isPlayerOwner) state.techTree else TechTreeState(),
                balanceConfig
            )
            val availableHold = (salvageCap - orbitMission.cargo.totalUnits).coerceAtLeast(0.0)
            val trim = FleetLoadout.trimToSalvageHold(rawPeacefulLoot, availableHold)
            val peacefulLoot = trim.loaded
            anomalies.remove(targetAnomaly.id)
            scratch.clearedAnomalyIdsThisTick += targetAnomaly.id
            if (isPlayerOwner) {
                scratch.player = scratch.player.copy(
                    voidCores = scratch.player.voidCores + targetAnomaly.guaranteedVoidCores
                )
                scratch.completedOperations++
                awardCommanderXp(
                    scratch,
                    if (targetAnomaly.type == AnomalyType.GAS_ANOMALY) CommanderXpSource.GAS_ANOMALY else CommanderXpSource.BATTLE_VICTORY,
                    now
                )
                val peacefulLootParts = buildList {
                    if (peacefulLoot.metal > 0.5) add("+${peacefulLoot.metal.toLong()} MTL")
                    if (peacefulLoot.gas > 0.5) add("+${peacefulLoot.gas.toLong()} GAS")
                    if (peacefulLoot.crystals > 0.5) add("+${peacefulLoot.crystals.toLong()} CRY")
                }
                val peacefulDetail = buildList {
                    if (peacefulLootParts.isNotEmpty()) {
                        add("НА БОРТУ: ${peacefulLootParts.joinToString(" · ")}")
                    }
                    if (trim.truncated) add("ОТСЕК ЗАПОЛНЕН")
                    if (targetAnomaly.guaranteedVoidCores > 0L) {
                        add("+${targetAnomaly.guaranteedVoidCores} VC ПОЛУЧЕНО")
                    }
                }.joinToString(" · ")
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.ANOMALY_SCOUTED,
                    title = "РАЗВЕДКА: ${targetAnomaly.type.displayName.uppercase()}",
                    detail = peacefulDetail,
                    planetId = orbitMission.originPlanetId,
                    anomalyId = targetAnomaly.id
                )
            }
            scheduleReturn(
                scratch,
                orbitMission,
                orbitMission.ships,
                orbitMission.troops,
                targetAnomaly.systemId,
                targetOrbit = 0,
                cargoReturn = orbitMission.cargo + peacefulLoot
            )
            return
        }

        val seed = battleSeed(orbitMission)
        val resolution = combatEngine.resolve(
            BattleSetup(
                planet = targetAnomaly.asBattlePlanet(),
                attacker = BattleForce(
                    playerId = orbitMission.ownerId,
                    faction = state.factionOf(orbitMission.ownerId),
                    ships = orbitMission.ships,
                    troops = orbitMission.troops,
                    cosmetics = if (isPlayerOwner) state.player.cosmetics else CosmeticLoadout(),
                    defenseMultiplier = if (isPlayerOwner) TechTree.defenseMultiplier(state.techTree) else 1.0
                ),
                defenderPlayerId = SpaceAnomaly.PIRATE_OWNER_ID,
                defenderFaction = targetAnomaly.guardFaction,
                seed = seed,
                defenderDefenseMultiplier = targetAnomaly.guardDefenseMultiplier.coerceAtLeast(0.1),
                damageRules = balanceConfig.battleDamage,
                operationKind = BattleOperationKind.ANOMALY_BATTLE,
                attackerTech = if (isPlayerOwner) state.techTree else TechTreeState(),
                balanceConfig = balanceConfig
            )
        )
        val rawReport = resolution.report
        val wonAnomaly = rawReport.winnerId == orbitMission.ownerId
        // [V63e/V71a] Единый расчёт реально погружённых трофеев (с ветеранским
        // модификатором флагмана и лимитом `salvageCapacity` выживших кораблей):
        // BattleReport, cargoReturn и ЖУРНАЛ СОБЫТИЙ строго совпадают.
        val rawCombatLoot = if (wonAnomaly) {
            if (isPlayerOwner) {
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
                targetAnomaly.rewardResources
            }
        } else {
            Resources()
        }
        val combatTrim = if (wonAnomaly) {
            val salvageCap = FleetLoadout.salvageCapacity(
                rawReport.survivingAttackerShips,
                if (isPlayerOwner) state.techTree else TechTreeState(),
                balanceConfig
            )
            val availableHold = (salvageCap - orbitMission.cargo.totalUnits).coerceAtLeast(0.0)
            FleetLoadout.trimToSalvageHold(rawCombatLoot, availableHold)
        } else {
            FleetLoadout.SalvageTrimResult(Resources.ZERO, truncated = false, capacity = 0.0)
        }
        val combatLoot = combatTrim.loaded
        var report = if (wonAnomaly) {
            rawReport.copy(
                lootedResources = combatLoot,
                rewardVoidCores = targetAnomaly.guaranteedVoidCores,
                salvageTruncated = combatTrim.truncated
            )
        } else {
            rawReport
        }
        // Провал рейда: флагман уходит аварийным варпом на ближайшую
        // свою колонию, а не пропадает навсегда.
        if (!wonAnomaly && isPlayerOwner) {
            val battleSnapshot = state.copy(
                planets = planets.values.toList(),
                player = scratch.player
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
                scratch.player = warp.state.player
                warp.state.planets.firstOrNull { it.id == refuge.id }?.let { planets[refuge.id] = it }
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.BATTLE_LOST,
                    title = "АВАРИЙНЫЙ ВАРП: ${refuge.name.uppercase()}",
                    detail = warp.message.uppercase(),
                    planetId = refuge.id,
                    battleId = report.battleId
                )
            }
        }
        scratch.reports += report

        if (wonAnomaly) {
            // Успешный рейд «закрывает» точку: она одноразовая.
            anomalies.remove(targetAnomaly.id)
            scratch.clearedAnomalyIdsThisTick += targetAnomaly.id
            if (isPlayerOwner) {
                scratch.player = scratch.player.copy(
                    voidCores = scratch.player.voidCores + targetAnomaly.guaranteedVoidCores
                )
                // Опыт за победу над боевой аномалией.
                scratch.player = FlagshipVeterancy.award(
                    state = state.copy(player = scratch.player),
                    planetId = orbitMission.originPlanetId,
                    ships = orbitMission.ships,
                    xp = balanceConfig.flagshipVeteran.xpBattleWin,
                    rules = balanceConfig.flagshipVeteran
                ).player
                scratch.completedOperations++
                awardCommanderXp(scratch, CommanderXpSource.BATTLE_PARTICIPATION, now)
                awardCommanderXp(scratch, CommanderXpSource.BATTLE_VICTORY, now)
                rollCosmeticDrop(targetAnomaly, seed)?.let { scratch.ownedCosmetics += it }
                val lootResourceParts = buildList {
                    if (combatLoot.metal > 0.5) add("+${combatLoot.metal.toLong()} MTL")
                    if (combatLoot.gas > 0.5) add("+${combatLoot.gas.toLong()} GAS")
                    if (combatLoot.crystals > 0.5) add("+${combatLoot.crystals.toLong()} CRY")
                }
                val lootDetailParts = buildList {
                    add("ПОБЕДА")
                    if (lootResourceParts.isNotEmpty()) {
                        add("НА БОРТУ: ${lootResourceParts.joinToString(" · ")}")
                    }
                    if (combatTrim.truncated) add("ОТСЕК ЗАПОЛНЕН")
                    if (targetAnomaly.guaranteedVoidCores > 0L) add("+${targetAnomaly.guaranteedVoidCores} VC")
                }
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.ANOMALY_RAIDED,
                    title = "РЕЙД: ${targetAnomaly.type.displayName.uppercase()}",
                    detail = lootDetailParts.joinToString(" · "),
                    planetId = orbitMission.originPlanetId,
                    battleId = report.battleId,
                    anomalyId = targetAnomaly.id
                )
            }
        } else if (isPlayerOwner) {
            awardCommanderXp(scratch, CommanderXpSource.BATTLE_PARTICIPATION, now)
            scratch.empireEventsToAdd += EmpireEvent(
                id = eventId(),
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
            scratch,
            orbitMission,
            report.survivingAttackerShips,
            report.survivingAttackerTroops,
            targetAnomaly.systemId,
            targetOrbit = 0,
            cargoReturn = if (wonAnomaly) orbitMission.cargo + combatLoot else orbitMission.cargo
        )
    }

    private fun resolveDeployMission(
        scratch: MissionTickScratch,
        orbitMission: FleetMission,
        targetPlanet: Planet,
    ) {
        val state = scratch.state
        val now = scratch.now
        val planets = scratch.planets
        val flagshipLoads = scratch.flagshipLoads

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
            scratch.empireEventsToAdd += EmpireEvent(
                id = eventId(),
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
                val movedNames = FlagshipNames.migrated(scratch.player.flagshipNames, fromKey, toKey) - fromKey
                val storedCondition = scratch.player.flagshipConditions[fromKey]
                val movedConditions = if (storedCondition != null) {
                    scratch.player.flagshipConditions - fromKey +
                        (toKey to storedCondition.relocatedCopy(toKey, relocatedCarrier.tier))
                } else {
                    scratch.player.flagshipConditions - fromKey
                }
                scratch.player = scratch.player.copy(
                    flagshipNames = movedNames,
                    flagshipConditions = movedConditions
                )
            }
        } else {
            // Планета больше не наша: корабли, десант и груз не оседают
            // у соперника, а идут обратным рейсом на базу.
            scheduleReturn(
                scratch,
                orbitMission,
                orbitMission.ships,
                orbitMission.troops,
                targetPlanet.systemId,
                targetPlanet.orbit
            )
        }
    }

    private fun resolveColonizeMission(
        scratch: MissionTickScratch,
        orbitMission: FleetMission,
        targetPlanet: Planet,
    ) {
        val state = scratch.state
        val now = scratch.now
        val planets = scratch.planets

        val colonyLimit = CommanderProgression.maxColoniesForLevel(
            CommanderProgression.levelForXp(scratch.player.commanderXp)
        )
        val colonyCount = scratch.planets.values.count { it.ownerId == state.player.id }
        val inPulsarSystem = state.system(targetPlanet.systemId)?.starClass == StarClass.PULSAR
        if (targetPlanet.ownerId == null && targetPlanet.isColonizable && !inPulsarSystem && colonyCount < colonyLimit) {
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
            scratch.empireEventsToAdd += EmpireEvent(
                id = eventId(),
                timestamp = now,
                kind = EmpireEventKind.COLONIZATION_COMPLETED,
                title = "КОЛОНИЗАЦИЯ: ${targetPlanet.name.uppercase()}",
                detail = "ДЕСАНТ ВЫСАЖЕН · НУЖЕН HQ 1",
                planetId = colonized.id
            )
            // Груз выгружен на колонии, поэтому обратно он не летит.
            scheduleReturn(
                scratch,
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
                scratch,
                orbitMission,
                orbitMission.ships,
                orbitMission.troops,
                targetPlanet.systemId,
                targetPlanet.orbit
            )
        }
    }

    private fun resolveSpyMission(
        scratch: MissionTickScratch,
        orbitMission: FleetMission,
        targetPlanet: Planet,
    ) {
        val now = scratch.now
        val originPlanet = scratch.planets[orbitMission.originPlanetId]
        val originScannerLevel = originPlanet?.slots
            ?.filter { it.type == BuildingType.SCANNER }
            ?.maxOfOrNull { it.level } ?: 0
        val orbitalDefenseLevel = targetPlanet.slots
            .filter { it.type == BuildingType.ORBITAL_DEFENSE }
            .maxOfOrNull { it.level } ?: 0
        scratch.spyReportsToAdd[targetPlanet.id] = SpyReport(
            planetId = targetPlanet.id,
            systemId = targetPlanet.systemId,
            observedAt = now,
            ownerId = targetPlanet.ownerId,
            hqLevel = targetPlanet.hqLevel,
            garrison = targetPlanet.garrison,
            stationedFleet = targetPlanet.stationedFleet,
            orbitalDefenseLevel = orbitalDefenseLevel,
            resources = targetPlanet.resources,
            scannerLevel = originScannerLevel
        )
        // [V66a-2] Тактический снимок для GOFA-модели разведки.
        scratch.planetIntelToAdd[targetPlanet.id] = PlanetIntelReport(
            planetId = targetPlanet.id,
            systemId = targetPlanet.systemId,
            scoutedAtMs = now,
            ownerId = targetPlanet.ownerId,
            hqLevel = targetPlanet.hqLevel,
            turretLevel = orbitalDefenseLevel,
            orbitalDefenseLevel = orbitalDefenseLevel,
            garrison = targetPlanet.garrison,
            stationedFleet = targetPlanet.stationedFleet,
            resources = targetPlanet.resources,
            scannerLevel = originScannerLevel
        )
        scratch.player = scratch.player.copy(stellarCredits = scratch.player.stellarCredits + 10L)
        targetPlanet.ownerId?.let { owner ->
            scratch.tensionDeltas.merge(owner, scratch.balanceConfig.aiEmpire.tensionSpyDelta, Int::plus)
        }
        awardCommanderXp(scratch, CommanderXpSource.RECON, now)
        scratch.empireEventsToAdd += EmpireEvent(
            id = eventId(),
            timestamp = now,
            kind = EmpireEventKind.SPY_COMPLETED,
            title = "РАЗВЕДКА: ${targetPlanet.name.uppercase()}",
            detail = "HQ ${targetPlanet.hqLevel} · +10 SC",
            planetId = orbitMission.originPlanetId
        )
        scheduleReturn(
            scratch,
            orbitMission,
            orbitMission.ships,
            orbitMission.troops,
            targetPlanet.systemId,
            targetPlanet.orbit
        )
    }

    private fun resolveTransportMission(
        scratch: MissionTickScratch,
        orbitMission: FleetMission,
        targetPlanet: Planet,
    ) {
        val state = scratch.state
        val now = scratch.now
        val planets = scratch.planets
        val ownTarget = targetPlanet.ownerId == state.player.id
        if (ownTarget) {
            // Авто-маршрут работает челноком: груз выгружается, а
            // транспорты сразу идут порожняком домой. Ручной рейс
            // по-прежнему остаётся на планете назначения.
            val autoRoute = scratch.player.cargoAutoRoutes.firstOrNull {
                it.activeMissionId == orbitMission.missionId
            }
            var delivered = targetPlanet.copy(
                stationedFleet = if (autoRoute != null) {
                    targetPlanet.stationedFleet
                } else {
                    mergeShips(targetPlanet.stationedFleet, orbitMission.ships)
                },
                garrison = mergeTroops(targetPlanet.garrison, orbitMission.troops),
                resources = targetPlanet.resources + orbitMission.cargo
            )
            // [V66a-2] Обратный груз B -> A: сначала выгрузка A -> B, затем
            // погрузка обратного груза с B с тем же резервом склада.
            var returnLoad = Resources.ZERO
            if (autoRoute != null && autoRoute.returnRequestedCargo.totalUnits > Resources.EPSILON) {
                val capacity = FleetLoadout.cargoCapacity(
                    orbitMission.ships,
                    state.techTree,
                    scratch.balanceConfig
                )
                returnLoad = CargoRouteOps.loadReturnFor(
                    route = autoRoute,
                    stock = delivered.resources,
                    capacity = capacity,
                    storageCapacity = Economy.storageCapacity(targetPlanet)
                )
                if (returnLoad.totalUnits > Resources.EPSILON) {
                    delivered = delivered.copy(resources = delivered.resources - returnLoad)
                }
            }
            planets[targetPlanet.id] = delivered
            val tradeHubLevel = targetPlanet.slots
                .filter { it.type == BuildingType.TRADE_HUB }
                .maxOfOrNull { it.level } ?: 0
            scratch.player = scratch.player.copy(
                stellarCredits = scratch.player.stellarCredits + 80L + 40L * tradeHubLevel
            )
            scratch.empireEventsToAdd += EmpireEvent(
                id = eventId(),
                timestamp = now,
                kind = EmpireEventKind.TRANSPORT_COMPLETED,
                title = "ТРАНСПОРТ: ${targetPlanet.name.uppercase()}",
                detail = transportCompletedDetail(orbitMission.cargo, tradeHubLevel),
                planetId = targetPlanet.id
            )
            if (autoRoute != null) {
                scheduleReturn(
                    scratch,
                    orbitMission,
                    orbitMission.ships,
                    emptyMap(),
                    targetPlanet.systemId,
                    targetPlanet.orbit,
                    cargoReturn = returnLoad
                )
            }
        } else {
            // [V66a-2] Безопасный авторазворот: цель в пути сменила владельца.
            // Груз не отдаётся врагу, маршрут уходит в паузу с причиной.
            val autoRoute = scratch.player.cargoAutoRoutes.firstOrNull {
                it.activeMissionId == orbitMission.missionId
            }
            if (autoRoute != null) {
                scratch.player = CargoRouteOps.pauseRoute(
                    scratch.player,
                    autoRoute.id,
                    CargoRouteOps.PAUSE_TARGET_CAPTURED
                )
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.TRANSPORT_COMPLETED,
                    title = "АВТОРАЗВОРОТ: ${targetPlanet.name.uppercase()}",
                    detail = "Цель потеряна · груз сохранён · маршрут приостановлен",
                    planetId = orbitMission.originPlanetId
                )
            }
            scheduleReturn(
                scratch,
                orbitMission,
                orbitMission.ships,
                orbitMission.troops,
                targetPlanet.systemId,
                targetPlanet.orbit,
                cargoReturn = orbitMission.cargo
            )
        }
    }

    private fun resolvePlanetAssault(
        scratch: MissionTickScratch,
        orbitMission: FleetMission,
        targetPlanet: Planet,
    ) {
        val state = scratch.state
        val now = scratch.now
        val balanceConfig = scratch.balanceConfig
        val planets = scratch.planets
        val attackerId = orbitMission.ownerId
        val isPlayerAttacker = attackerId == state.player.id

        // [V71b] Последовательное разрешение атак: всегда берём актуальное состояние
        // планеты после предыдущего штурма в том же тике.
        var battleTarget = planets[targetPlanet.id] ?: targetPlanet
        if (battleTarget.ownerId == attackerId) {
            // Планета уже захвачена предыдущим флотом того же владельца: без дружественного огня.
            scheduleReturn(
                scratch,
                orbitMission,
                orbitMission.ships,
                orbitMission.troops,
                battleTarget.systemId,
                battleTarget.orbit
            )
            return
        }

        // [V71b] «Избегать боя»: до начала орбитального боя уводим флагманы защитника
        // с включённой галкой вместе с ангаром на ближайшую безопасную колонию (или в резерв).
        if (battleTarget.ownerId == state.player.id && !isPlayerAttacker) {
            val preEvac = FlagshipOps.evacuateAvoidCombatFlagships(
                state = state.copy(
                    planets = planets.values.toList(),
                    player = scratch.player,
                    flagshipLoads = scratch.flagshipLoads.toList()
                ),
                planetId = battleTarget.id,
                now = now
            )
            if (preEvac.moved.isNotEmpty()) {
                scratch.player = preEvac.state.player
                preEvac.state.planets.forEach { planets[it.id] = it }
                scratch.flagshipLoads.clear()
                scratch.flagshipLoads.addAll(preEvac.state.flagshipLoads)
                battleTarget = planets[battleTarget.id] ?: battleTarget
                val destText = if (preEvac.toReserve) "В ОРБИТАЛЬНЫЙ РЕЗЕРВ" else "НА БЛИЖАЙШУЮ КОЛОНИЮ"
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.FLEET_RETURNED,
                    title = "УВОД ФЛАГМАНА: ${preEvac.moved.joinToString(", ").uppercase()}",
                    detail = "ИЗБЕГАТЬ БОЯ · УВЕДЁН $destText · КОРПУС ЦЕЛ",
                    planetId = battleTarget.id
                )
            }
        }

        val resolution = combatEngine.resolve(
            BattleSetup(
                planet = battleTarget,
                attacker = BattleForce(
                    playerId = attackerId,
                    faction = state.factionOf(attackerId),
                    ships = orbitMission.ships,
                    troops = orbitMission.troops,
                    cosmetics = if (isPlayerAttacker) state.player.cosmetics else CosmeticLoadout(),
                    defenseMultiplier = if (isPlayerAttacker) TechTree.defenseMultiplier(state.techTree) else 1.0
                ),
                defenderPlayerId = battleTarget.ownerId ?: SpaceAnomaly.PIRATE_OWNER_ID,
                defenderFaction = state.factionOf(battleTarget.ownerId),
                defenderCosmetics = state.playerById(battleTarget.ownerId)?.cosmetics
                    ?: CosmeticLoadout(),
                seed = battleSeed(orbitMission),
                defenderDefenseMultiplier = if (battleTarget.ownerId == state.player.id) {
                    TechTree.defenseMultiplier(state.techTree)
                } else {
                    1.0
                },
                damageRules = balanceConfig.battleDamage,
                operationKind = BattleOperationKind.COLONY_ASSAULT,
                attackerTech = if (isPlayerAttacker) state.techTree else TechTreeState(),
                balanceConfig = balanceConfig
            )
        )
        val rawReport = resolution.report
        // Родная (стартовая) система владельца неприкосновенна:
        // выигранный штурм не меняет ownerId, иначе один удачный
        // бой отнимал бы стартовый мир и приводил к game over.
        val homeProtected = (battleTarget.ownerId == state.player.id && battleTarget.systemId == "system_sol") || (
            battleTarget.ownerId
                ?.let { owner -> state.homeSystemIdOf(owner) == battleTarget.systemId } ?: false
            )
        var report = if (rawReport.isPlanetCaptured && homeProtected) {
            rawReport.copy(
                isPlanetCaptured = false,
                lootedResources = Resources(),
                homeSystemProtected = true
            )
        } else {
            rawReport
        }
        // Поражение с флагманом: носитель игрока не теряется, а уходит
        // аварийным варпом на ближайшую свою колонию повреждённым.
        if (isPlayerAttacker && report.winnerId != state.player.id) {
            val battleSnapshot = state.copy(
                planets = planets.values.toList(),
                player = scratch.player
            )
            val warp = FlagshipOps.applyEmergencyWarp(
                state = battleSnapshot,
                report = report,
                originPlanetId = orbitMission.originPlanetId,
                battleSystemId = battleTarget.systemId,
                committedShips = orbitMission.ships,
                rules = balanceConfig.flagshipRepair,
                veteran = balanceConfig.flagshipVeteran
            )
            warp.destination?.let { refuge ->
                report = warp.report
                scratch.player = warp.state.player
                warp.state.planets.firstOrNull { it.id == refuge.id }?.let { planets[refuge.id] = it }
                scratch.empireEventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.BATTLE_LOST,
                    title = "АВАРИЙНЫЙ ВАРП: ${refuge.name.uppercase()}",
                    detail = warp.message.uppercase(),
                    planetId = refuge.id,
                    battleId = report.battleId
                )
            }
        }
        scratch.reports += report
        // [V69a] Приграничная напряжённость ИИ-альянса за атаку/захват его планеты.
        if (isPlayerAttacker) {
            battleTarget.ownerId?.let { owner ->
                val delta = if (report.isPlanetCaptured) {
                    balanceConfig.aiEmpire.tensionCaptureDelta
                } else {
                    balanceConfig.aiEmpire.tensionAttackDelta
                }
                scratch.tensionDeltas.merge(owner, delta, Int::plus)
            }
            // [V66a-2] Опыт Командира: участие в бою и победа.
            awardCommanderXp(scratch, CommanderXpSource.BATTLE_PARTICIPATION, now)
            if (report.winnerId == state.player.id) {
                awardCommanderXp(scratch, CommanderXpSource.BATTLE_VICTORY, now)
            }
            // Опыт флагмана: захват планеты весит больше простой победы.
            if (report.winnerId == state.player.id) {
                scratch.completedOperations++
                scratch.player = FlagshipVeterancy.award(
                    state = state.copy(player = scratch.player),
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
        }
        if (isPlayerAttacker || battleTarget.ownerId == state.player.id) {
            scratch.empireEventsToAdd += EmpireEvent(
                id = eventId(),
                timestamp = now,
                kind = when {
                    report.isPlanetCaptured && isPlayerAttacker -> EmpireEventKind.PLANET_CAPTURED
                    report.isPlanetCaptured -> EmpireEventKind.BATTLE_LOST
                    report.homeSystemProtected && report.winnerId == state.player.id ->
                        EmpireEventKind.BATTLE_WON
                    report.homeSystemProtected -> EmpireEventKind.BATTLE_LOST
                    report.winnerId == state.player.id -> EmpireEventKind.BATTLE_WON
                    else -> EmpireEventKind.BATTLE_LOST
                },
                title = when {
                    report.isPlanetCaptured && isPlayerAttacker -> "ПЛАНЕТА ЗАХВАЧЕНА: ${battleTarget.name.uppercase()}"
                    report.isPlanetCaptured -> "КОЛОНИЯ ПОТЕРЯНА: ${battleTarget.name.uppercase()}"
                    report.homeSystemProtected ->
                        "РОДНАЯ СИСТЕМА ЗАЩИЩЕНА: ${battleTarget.name.uppercase()}"
                    report.winnerId == state.player.id -> "БОЙ ВЫИГРАН: ${battleTarget.name.uppercase()}"
                    else -> "ПОРАЖЕНИЕ: ${battleTarget.name.uppercase()}"
                },
                detail = when {
                    report.orbitalCapture -> "ОРБИТАЛЬНЫЙ ЗАХВАТ · КОСМ. ${report.spaceRounds} Р."
                    report.homeSystemProtected ->
                        "РОДНАЯ СИСТЕМА · РАУНДЫ ${report.spaceRounds + report.groundRounds}"
                    else -> "РАУНДЫ ${report.spaceRounds + report.groundRounds}"
                },
                planetId = battleTarget.id,
                battleId = report.battleId
            )
        }

        if (report.isPlanetCaptured) {
            // Хук смены владельца: носители прежнего хозяина
            // эвакуируются в резерв или на соседнюю колонию профиля.
            val evacuated = FlagshipOps.evacuateFlagshipsOnOwnershipChange(
                state = state.copy(planets = planets.values.toList(), player = scratch.player),
                planetId = battleTarget.id,
                newOwnerId = attackerId,
                now = now,
                rules = balanceConfig.flagshipRepair
            )
            scratch.player = evacuated.state.player
            evacuated.state.planets.forEach { planets[it.id] = it }
            // Движок уже переписал ownerId, гарнизон и орбитальный флот.
            val capturedPlanet = resolution.planet.copy(
                // Груз, привезённый десантом, выгружается на захваченной планете.
                resources = resolution.planet.resources + orbitMission.cargo
            )
            planets[battleTarget.id] = capturedPlanet.withNewOwner()
            // Трофеи доставляются на планету-источник в момент захвата.
            planets[orbitMission.originPlanetId]?.let { origin ->
                planets[origin.id] = origin.copy(
                    resources = origin.resources + report.lootedResources
                )
            }
            if (isPlayerAttacker) {
                // Новая колония игрока: носители из орбитального резерва возвращаются.
                val restored = FlagshipOps.restoreReserve(
                    state.copy(
                        planets = planets.values.toList(),
                        player = scratch.player,
                        flagshipLoads = scratch.flagshipLoads.toList()
                    ),
                    battleTarget.id
                )
                scratch.player = restored.player
                restored.planets.forEach { planets[it.id] = it }
                scratch.flagshipLoads.clear()
                scratch.flagshipLoads.addAll(restored.flagshipLoads)
            }
        } else {
            // Планета осталась за защитником: сохраняем его потери
            // и отправляем выживший флот атакующего домой.
            planets[battleTarget.id] = if (report.homeSystemProtected) {
                resolution.planet.copy(
                    ownerId = battleTarget.ownerId,
                    capitalFaction = battleTarget.capitalFaction,
                    garrison = report.survivingDefenderTroops,
                    stationedFleet = report.survivingDefenderShips,
                    resources = battleTarget.resources
                )
            } else {
                resolution.planet
            }
            scheduleReturn(
                scratch,
                orbitMission,
                report.survivingAttackerShips,
                report.survivingAttackerTroops,
                battleTarget.systemId,
                battleTarget.orbit
            )
        }
    }
}
