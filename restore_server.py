import shutil
import subprocess
from pathlib import Path

target = Path("src/main/kotlin/com/voidalliances/core/server/LocalAuthoritativeServer.kt")
backup = Path("/tmp/LocalAuthoritativeServer.kt.bak")

if not backup.exists():
    shutil.copy2(target, backup)

head_lines = backup.read_text(encoding="utf-8").splitlines(keepends=True)[:701]

tail_code = """                departureTime = now,
                arrivalTime = now + seconds * 1_000L
            )
        }

        // 3. Обработка миссий флотов.
        state.fleets.forEach { mission ->
            if (now < mission.arrivalTime) {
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
                MissionType.DEPLOY -> {
                    if (target.ownerId == mission.ownerId) {
                        planets[target.id] = target.copy(
                            stationedFleet = mergeShips(target.stationedFleet, mission.ships),
                            garrison = mergeTroops(target.garrison, mission.troops),
                            resources = target.resources + mission.cargo
                        )
                    } else {
                        scheduleReturn(mission, mission.ships, mission.troops, target.systemId, target.orbit)
                    }
                }

                MissionType.TRANSPORT -> {
                    if (target.ownerId == mission.ownerId) {
                        planets[target.id] = target.copy(
                            resources = target.resources + mission.cargo
                        )
                        scheduleReturn(mission.copy(cargo = Resources.ZERO), mission.ships, mission.troops, target.systemId, target.orbit)
                    } else {
                        scheduleReturn(mission, mission.ships, mission.troops, target.systemId, target.orbit)
                    }
                }

                MissionType.SPY -> {
                    scheduleReturn(mission, mission.ships, mission.troops, target.systemId, target.orbit)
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
"""

target.write_text("".join(head_lines) + tail_code, encoding="utf-8")
print("Updated LocalAuthoritativeServer.kt successfully. Running gradle test...")
subprocess.run(["gradle", "test"], check=True)
