package com.voidalliances.core.fleet

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.model.FlagshipCondition
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipReserveEntry
import com.voidalliances.core.model.FlagshipUids
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import kotlin.math.sqrt

/** Итог аварийного варпа: новое состояние, обновлённый отчёт и колония приюта. */
data class EmergencyWarpResult(
    val state: GameState,
    val report: BattleReport,
    val destination: Planet?,
    val message: String
) {
    val warped: Boolean get() = destination != null
}

/**
 * Судьба флагмана и его ремонт.
 *
 * Правила GoF:A: носитель не теряется навсегда. При поражении флота он
 * уходит в аварийный варп на ближайшую подконтрольную колонию в состоянии
 * тяжёлого повреждения, сохраняя своё имя (`flagshipNames`), тир и
 * ветеранский ранг. Пока идёт ремонт, боевые вылеты заблокированы.
 *
 * Всё считается детерминированно от состояния (без `Random`), поэтому тесты
 * и сервер получают одинаковый результат.
 */
object FlagshipOps {

    /** Флагман-носитель в составе флота или null. */
    fun carrierOf(ships: Map<ShipType, Int>): ShipType? =
        ships.entries
            .filter { it.key.hull == ShipClass.CARRIER && it.value > 0 }
            .map { it.key }
            .minByOrNull { it.id }

    /**
     * Ближайшая подконтрольная колония для аварийного варпа.
     *
     * Сначала своя планета в той же системе (минимальный id), затем — по
     * евклидовой дистанции между системами; планета-цель боя исключается.
     * Fallback — родная колония (столица), затем любая своя планета.
     */
    fun nearestColony(state: GameState, battleSystemId: String, excludePlanetId: String): Planet? {
        val owned = state.planets.filter { it.ownerId == state.player.id && it.id != excludePlanetId }
        if (owned.isEmpty()) return null
        val origin = state.system(battleSystemId)
        val systems = state.systems.associateBy { it.id }
        fun distance(planet: Planet): Double {
            if (planet.systemId == battleSystemId) return 0.0
            val from = origin ?: return Double.MAX_VALUE
            val to = systems[planet.systemId] ?: return Double.MAX_VALUE
            val dx = to.x - from.x
            val dy = to.y - from.y
            return sqrt(dx * dx + dy * dy)
        }
        val sorted = owned.sortedWith(compareBy({ distance(it) }, { it.id }))
        return sorted.firstOrNull { it.systemId == battleSystemId }
            ?: sorted.firstOrNull()
            ?: owned.firstOrNull { it.capitalFaction != null }
    }

    /**
     * Аварийный варп флагмана после поражения.
     *
     * @param committedShips состав атакующего флота (для типа носителя, даже
     *   если движок посчитал его погибшим).
     * @param repairRules коэффициенты из [BalanceConfig].
     */
    fun applyEmergencyWarp(
        state: GameState,
        report: BattleReport,
        originPlanetId: String,
        battleSystemId: String,
        committedShips: Map<ShipType, Int>,
        rules: BalanceConfig.FlagshipRepairRules = BalanceConfig.FlagshipRepairRules(),
        veteran: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules()
    ): EmergencyWarpResult {
        if (report.winnerId == report.attackerPlayerId) {
            return EmergencyWarpResult(state, report, null, "")
        }
        val carrier = carrierOf(committedShips)
            ?: return EmergencyWarpResult(state, report, null, "")
        val destination = nearestColony(state, battleSystemId, excludePlanetId = originPlanetId)
            ?: return EmergencyWarpResult(state, report, null, "")

        val oldKey = FlagshipNames.key(originPlanetId, carrier)
        val newKey = FlagshipNames.key(destination.id, carrier)
        val name = FlagshipNames.nameOf(state.player, originPlanetId, carrier)

        // Имя и состояние носителя переезжают на ключ новой планеты; старый
        // ключ обязательно удаляется, чтобы новый носитель на прежней планете
        // не унаследовал чужое имя.
        val names = FlagshipNames.migrated(state.player.flagshipNames, oldKey, newKey) - oldKey
        val previous = state.player.flagshipConditions[oldKey]
        // Отступление даёт опыт: носитель не теряется и возвращается с боем.
        val veteranXp = (previous?.veteranXp ?: 0).coerceAtLeast(0) + veteran.xpEmergencyWarp.coerceAtLeast(0)
        val condition = (previous ?: FlagshipCondition(flagshipId = oldKey, tier = carrier.tier))
            .warpedCopy(newKey, carrier.tier)
            .copy(
                damagePercent = rules.emergencyDamagePercent.coerceIn(1, 100),
                flagshipUid = previous?.flagshipUid?.ifBlank {
                    FlagshipUids.uid(state.player.id, originPlanetId, carrier)
                } ?: FlagshipUids.uid(state.player.id, originPlanetId, carrier),
                veteranXp = veteranXp,
                veteranRank = FlagshipVeterancy.rankFor(veteranXp, veteran)
            )
        val conditions = state.player.flagshipConditions - oldKey + (newKey to condition)

        // Ранг 2/3 сохраняет часть эскорта при отступлении: детерминированно,
        // по доле от потерянных кораблей, без случайных значений.
        val escortSave = FlagshipVeterancy.bonusesForXp(veteranXp, veteran).escortSave
        val survivorsWithoutCarrier = report.survivingAttackerShips
            .mapValues { (_, count) -> count }
            .toMutableMap()
            .also { map ->
                if (escortSave > 0.0) {
                    committedShips.forEach { (ship, committed) ->
                        if (ship.hull == ShipClass.CARRIER || committed <= 0) return@forEach
                        val survived = map[ship] ?: 0
                        val lost = (committed - survived).coerceAtLeast(0)
                        val saved = (lost * escortSave).toInt()
                        if (saved > 0) map[ship] = survived + saved.coerceAtMost(lost)
                    }
                }
                val left = (map[carrier] ?: 0) - 1
                if (left > 0) map[carrier] = left else map.remove(carrier)
            }

        val updatedPlanets = state.planets.map { planet ->
            if (planet.id == destination.id) {
                planet.copy(
                    stationedFleet = planet.stationedFleet.toMutableMap().also { fleet ->
                        fleet[carrier] = (fleet[carrier] ?: 0) + 1
                    }
                )
            } else {
                planet
            }
        }

        val message = "Флагман $name (${carrier.tier.name}) ушёл в аварийный варп на " +
            "${destination.name} — требуется ремонт"
        val updatedReport = report.copy(
            survivingAttackerShips = survivorsWithoutCarrier,
            flagshipFate = message
        )
        val updatedState = state.copy(
            player = state.player.copy(flagshipNames = names, flagshipConditions = conditions),
            planets = updatedPlanets
        )
        return EmergencyWarpResult(updatedState, updatedReport, destination, message)
    }

    /**
     * Судьба флагмана обороны: носитель в гарнизоне уничтожен при защите колонии.
     *
     * Носитель не исчезает навсегда. Если колония захвачена и у игрока есть
     * другая своя колония, он уходит туда аварийным варпом; если колония
     * устояла или других колоний нет — остаётся повреждённым на текущей
     * колонии. Имя (`flagshipNames`), тир и ветеранство сохраняются, вылеты
     * блокируются до ремонта. Считается детерминированно от состояния.
     */
    fun applyDefenseLoss(
        state: GameState,
        report: BattleReport,
        defendedPlanetId: String,
        defendedSystemId: String,
        defenderShips: Map<ShipType, Int>,
        rules: BalanceConfig.FlagshipRepairRules = BalanceConfig.FlagshipRepairRules()
    ): EmergencyWarpResult {
        val carrier = carrierOf(defenderShips)
            ?: return EmergencyWarpResult(state, report, null, "")
        if ((report.defenderLosses.ships[carrier] ?: 0) <= 0) {
            return EmergencyWarpResult(state, report, null, "")
        }
        val damaged = rules.emergencyDamagePercent.coerceIn(1, 100)
        val oldKey = FlagshipNames.key(defendedPlanetId, carrier)
        val name = FlagshipNames.nameOf(state.player, defendedPlanetId, carrier)
        val previous = state.player.flagshipConditions[oldKey]
            ?: FlagshipCondition(flagshipId = oldKey, tier = carrier.tier)
        val refuge = if (report.isPlanetCaptured) {
            nearestColony(state, defendedSystemId, excludePlanetId = defendedPlanetId)
        } else {
            null
        }

        if (refuge != null) {
            val newKey = FlagshipNames.key(refuge.id, carrier)
            val names = FlagshipNames.migrated(state.player.flagshipNames, oldKey, newKey) - oldKey
            val conditions = state.player.flagshipConditions - oldKey +
                (newKey to previous.warpedCopy(newKey, carrier.tier).copy(damagePercent = damaged))
            val updatedPlanets = state.planets.map { planet ->
                when (planet.id) {
                    refuge.id -> planet.copy(
                        stationedFleet = planet.stationedFleet.toMutableMap().also { fleet ->
                            fleet[carrier] = (fleet[carrier] ?: 0) + 1
                        }
                    )
                    defendedPlanetId -> planet.copy(
                        stationedFleet = planet.stationedFleet.toMutableMap().also { fleet ->
                            val left = (fleet[carrier] ?: 0) - 1
                            if (left > 0) fleet[carrier] = left else fleet.remove(carrier)
                        }
                    )
                    else -> planet
                }
            }
            val survivors = report.survivingDefenderShips.toMutableMap().also { fleet ->
                val left = (fleet[carrier] ?: 0) - 1
                if (left > 0) fleet[carrier] = left else fleet.remove(carrier)
            }
            val message = "Флагман $name (${carrier.tier.name}) ушёл в аварийный варп на " +
                "${refuge.name} — требуется ремонт"
            return EmergencyWarpResult(
                state = state.copy(
                    player = state.player.copy(flagshipNames = names, flagshipConditions = conditions),
                    planets = updatedPlanets
                ),
                report = report.copy(survivingDefenderShips = survivors, flagshipFate = message),
                destination = refuge,
                message = message
            )
        }

        val planetName = state.planets.firstOrNull { it.id == defendedPlanetId }?.name ?: "колонии"
        val conditions = state.player.flagshipConditions +
            (oldKey to previous.warpedCopy(oldKey, carrier.tier).copy(damagePercent = damaged))
        val updatedPlanets = state.planets.map { planet ->
            if (planet.id == defendedPlanetId) {
                planet.copy(
                    stationedFleet = planet.stationedFleet.toMutableMap().also { fleet ->
                        fleet[carrier] = maxOf(fleet[carrier] ?: 0, 1)
                    }
                )
            } else {
                planet
            }
        }
        val survivors = report.survivingDefenderShips +
            (carrier to maxOf(report.survivingDefenderShips[carrier] ?: 0, 1))
        val message = "Флагман $name (${carrier.tier.name}) повреждён, но остался на " +
            "$planetName — требуется ремонт"
        return EmergencyWarpResult(
            state = state.copy(
                player = state.player.copy(flagshipConditions = conditions),
                planets = updatedPlanets
            ),
            report = report.copy(survivingDefenderShips = survivors, flagshipFate = message),
            destination = null,
            message = message
        )
    }

    /** Итог эвакуации носителей при смене владельца колонии. */
    data class EvacuationResult(
        val state: GameState,
        /** Имена эвакуированных носителей. */
        val moved: List<String> = emptyList(),
        /** Носители ушли в орбитальный резерв профиля. */
        val toReserve: Boolean = false,
    )

    /**
     * Эвакуация носителей при смене владельца колонии.
     *
     * Срабатывает даже если повреждённый или ремонтируемый флагман не
     * участвовал в бою:
     *  - ремонт прерывается, статус остаётся повреждённым
     *    (`damagePercent` не сбрасывается), uid/имя/тир/опыт сохраняются;
     *  - при наличии другой своей колонии носитель переходит аварийным варпом
     *    на ближайшую из них (свободный слот `#N` без коллизий);
     *  - если у игрока не осталось колоний, носитель уходит в орбитальный
     *    резерв профиля ([com.voidalliances.core.model.PlayerProfile.flagshipReserve])
     *    и не достаётся врагу.
     *
     * Считается детерминированно от состояния, без `Random`.
     */
    fun evacuateFlagshipsOnOwnershipChange(
        state: GameState,
        planetId: String,
        newOwnerId: String? = null,
        now: Long = 0L,
        rules: BalanceConfig.FlagshipRepairRules = BalanceConfig.FlagshipRepairRules(),
    ): EvacuationResult {
        val planet = state.planets.firstOrNull { it.id == planetId }
            ?: return EvacuationResult(state)
        if (planet.ownerId != state.player.id) return EvacuationResult(state)
        if (newOwnerId == state.player.id) return EvacuationResult(state)
        val carriers = planet.stationedFleet
            .filter { (ship, count) -> ship.hull == ShipClass.CARRIER && count > 0 }
            .keys
            .sortedBy { it.id }
        if (carriers.isEmpty()) return EvacuationResult(state)

        val refuge = nearestColony(state, planet.systemId, excludePlanetId = planetId)
        var names = state.player.flagshipNames
        var conditions = state.player.flagshipConditions
        var reserve = state.player.flagshipReserve
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        val moved = mutableListOf<String>()

        // Планета-цель теряет носителей сразу: иначе они остались бы врагу.
        val strippedFleet = planet.stationedFleet.toMutableMap()
        carriers.forEach { ship -> strippedFleet.remove(ship) }
        planets[planetId] = planet.copy(stationedFleet = strippedFleet)

        carriers.forEach { carrier ->
            val oldKey = FlagshipNames.key(planetId, carrier)
            val name = FlagshipNames.nameOf(state.player, planetId, carrier)
            val previous = conditions[oldKey]
                ?: FlagshipCondition(flagshipId = oldKey, tier = carrier.tier)
            // Ремонт прерывается, но повреждение не снимается: носитель
            // ждёт ремонта на новом месте.
            val damaged = previous.damagePercent.coerceIn(0, 100)
            conditions = conditions - oldKey
            moved += name

            if (refuge != null) {
                val destination = planets[refuge.id] ?: refuge
                val current = destination.stationedFleet[carrier] ?: 0
                val newKey = FlagshipConditions.keyFor(destination.id, carrier, current)
                names = FlagshipNames.migrated(names, oldKey, newKey)
                conditions = conditions + (newKey to previous.copy(
                    flagshipId = newKey,
                    tier = carrier.tier,
                    damagePercent = damaged,
                    repairStartedAt = 0L,
                    repairCompletesAt = 0L,
                    avoidCombat = previous.avoidCombat
                ))
                planets[destination.id] = destination.copy(
                    stationedFleet = destination.stationedFleet.toMutableMap().also { fleet ->
                        fleet[carrier] = current + 1
                    }
                )
            } else {
                names = names - oldKey
                reserve = reserve + FlagshipReserveEntry(
                    flagshipUid = previous.flagshipUid.ifBlank {
                        FlagshipUids.uid(state.player.id, planetId, carrier)
                    },
                    name = name,
                    ship = carrier,
                    veteranXp = previous.veteranXp.coerceAtLeast(0),
                    veteranRank = previous.veteranRank.coerceAtLeast(0),
                    damagePercent = damaged,
                    addedAt = now,
                    avoidCombat = previous.avoidCombat
                )
            }
        }

        return EvacuationResult(
            state = state.copy(
                player = state.player.copy(
                    flagshipNames = names,
                    flagshipConditions = conditions,
                    flagshipReserve = reserve
                ),
                planets = planets.values.toList()
            ),
            moved = moved,
            toReserve = refuge == null
        )
    }

    /**
     * [V71b] Автоматический увод флагмана с включённой галкой «Избегать боя»
     * вместе с приписанным ангаром до начала орбитального боя на атакованной колонии.
     *
     * Корпус остаётся целым (`damagePercent` не увеличивается), флагман и его
     * ангар (`FlagshipLoad.escorts`) переходят на ближайшую безопасную колонию
     * игрока (или в безопасный орбитальный резерв при отсутствии других колоний)
     * ценой сдачи орбиты.
     */
    fun evacuateAvoidCombatFlagships(
        state: GameState,
        planetId: String,
        now: Long = 0L
    ): EvacuationResult {
        val planet = state.planets.firstOrNull { it.id == planetId }
            ?: return EvacuationResult(state)
        if (planet.ownerId != state.player.id) return EvacuationResult(state)
        val avoidingCarriers = planet.stationedFleet
            .filter { (ship, count) ->
                ship.hull == ShipClass.CARRIER && count > 0 &&
                    FlagshipConditions.of(state.player, planetId, ship).avoidCombat
            }
            .keys
            .sortedBy { it.id }
        if (avoidingCarriers.isEmpty()) return EvacuationResult(state)

        val refuge = nearestColony(state, planet.systemId, excludePlanetId = planetId)
        var names = state.player.flagshipNames
        var conditions = state.player.flagshipConditions
        var reserve = state.player.flagshipReserve
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        val loads = state.flagshipLoads.toMutableList()
        val moved = mutableListOf<String>()

        val strippedFleet = planet.stationedFleet.toMutableMap()
        avoidingCarriers.forEach { ship -> strippedFleet.remove(ship) }
        planets[planetId] = planet.copy(stationedFleet = strippedFleet)

        avoidingCarriers.forEach { carrier ->
            val countOnPlanet = (planet.stationedFleet[carrier] ?: 0).coerceAtLeast(1)
            val oldKey = FlagshipNames.key(planetId, carrier)
            val name = FlagshipNames.nameOf(state.player, planetId, carrier)
            val previous = conditions[oldKey]
                ?: FlagshipCondition(
                    flagshipId = oldKey,
                    flagshipUid = FlagshipUids.uid(state.player.id, planetId, carrier),
                    tier = carrier.tier,
                    avoidCombat = true
                )
            val attachedLoad = loads.firstOrNull {
                it.planetId == planetId && it.flagship.blueprint == carrier.blueprint
            }
            if (attachedLoad != null) {
                loads.removeAll { it.planetId == planetId && it.flagship.blueprint == carrier.blueprint }
            }
            conditions = conditions - oldKey
            moved += name

            if (refuge != null) {
                val destination = planets[refuge.id] ?: refuge
                val current = destination.stationedFleet[carrier] ?: 0
                val newKey = FlagshipConditions.keyFor(destination.id, carrier, current)
                names = FlagshipNames.migrated(names, oldKey, newKey)
                conditions = conditions + (newKey to previous.copy(
                    flagshipId = newKey,
                    tier = carrier.tier,
                    avoidCombat = true
                ))
                val destFleet = destination.stationedFleet.toMutableMap()
                destFleet[carrier] = current + countOnPlanet
                val escorts = attachedLoad?.escorts.orEmpty().filterValues { it > 0 }
                if (escorts.isNotEmpty()) {
                    val existingDestLoad = loads.firstOrNull {
                        it.planetId == destination.id && it.flagship.blueprint == carrier.blueprint
                    }
                    if (existingDestLoad == null) {
                        loads += com.voidalliances.core.model.FlagshipLoad(
                            planetId = destination.id,
                            flagship = carrier.blueprint,
                            escorts = escorts,
                            updatedAt = now,
                            troops = emptyMap()
                        )
                    } else {
                        // На базе уже есть ангар этого тира — остаток безопасно паркуем на орбиту убежища.
                        escorts.forEach { (escortShip, escortCount) ->
                            destFleet[escortShip.blueprint] =
                                (destFleet[escortShip.blueprint] ?: 0) + escortCount
                        }
                    }
                }
                planets[destination.id] = destination.copy(stationedFleet = destFleet)
            } else {
                names = names - oldKey
                repeat(countOnPlanet) { slotIdx ->
                    reserve = reserve + FlagshipReserveEntry(
                        flagshipUid = previous.flagshipUid.ifBlank {
                            FlagshipUids.uid(state.player.id, planetId, carrier, slotIdx)
                        },
                        name = name,
                        ship = carrier,
                        veteranXp = previous.veteranXp.coerceAtLeast(0),
                        veteranRank = previous.veteranRank.coerceAtLeast(0),
                        damagePercent = previous.damagePercent.coerceIn(0, 100),
                        addedAt = now,
                        avoidCombat = true,
                        escorts = if (slotIdx == 0) attachedLoad?.escorts.orEmpty().filterValues { it > 0 } else emptyMap()
                    )
                }
            }
        }

        return EvacuationResult(
            state = state.copy(
                player = state.player.copy(
                    flagshipNames = names,
                    flagshipConditions = conditions,
                    flagshipReserve = reserve
                ),
                planets = state.planets.map { planets[it.id] ?: it },
                flagshipLoads = loads
            ),
            moved = moved,
            toReserve = refuge == null
        )
    }

    /**
     * Восстановление носителей из орбитального резерва на новой колонии.
     *
     * Вызывается, когда у игрока снова появляется колония: носители
     * возвращаются с сохранёнными uid, именем, тиром, опытом, флагом avoidCombat
     * и приписанным ангаром (целыми, если уходили по «Избегать боя»).
     */
    fun restoreReserve(state: GameState, planetId: String): GameState {
        val reserve = state.player.flagshipReserve
        if (reserve.isEmpty()) return state
        val planet = state.planets.firstOrNull { it.id == planetId } ?: return state
        if (planet.ownerId != state.player.id) return state
        var names = state.player.flagshipNames
        var conditions = state.player.flagshipConditions
        val fleet = planet.stationedFleet.toMutableMap()
        val loads = state.flagshipLoads.toMutableList()
        reserve.forEach { entry ->
            val slot = fleet[entry.ship] ?: 0
            val key = FlagshipConditions.keyFor(planetId, entry.ship, slot)
            names = if (entry.name.isBlank()) names else names + (key to entry.name)
            conditions = conditions + (key to FlagshipCondition(
                flagshipId = key,
                flagshipUid = entry.flagshipUid,
                tier = entry.ship.tier,
                damagePercent = entry.damagePercent.coerceIn(0, 100),
                veteranXp = entry.veteranXp.coerceAtLeast(0),
                veteranRank = entry.veteranRank.coerceAtLeast(0),
                avoidCombat = entry.avoidCombat
            ))
            fleet[entry.ship] = slot + 1
            if (entry.escorts.isNotEmpty()) {
                val hasLoad = loads.any { it.planetId == planetId && it.flagship.blueprint == entry.ship.blueprint }
                if (!hasLoad) {
                    loads += com.voidalliances.core.model.FlagshipLoad(
                        planetId = planetId,
                        flagship = entry.ship.blueprint,
                        escorts = entry.escorts,
                        updatedAt = entry.addedAt
                    )
                } else {
                    entry.escorts.forEach { (escortShip, escortCount) ->
                        if (escortCount > 0) {
                            fleet[escortShip.blueprint] = (fleet[escortShip.blueprint] ?: 0) + escortCount
                        }
                    }
                }
            }
        }
        return state.copy(
            player = state.player.copy(
                flagshipNames = names,
                flagshipConditions = conditions,
                flagshipReserve = emptyList()
            ),
            planets = state.planets.map {
                if (it.id == planetId) it.copy(stationedFleet = fleet) else it
            },
            flagshipLoads = loads
        )
    }

    /** Носитель, который блокирует боевой вылет с этой планеты, или null. */
    fun blockedCombatCarrier(
        state: GameState,
        originPlanetId: String,
        ships: Map<ShipType, Int>,
        now: Long
    ): ShipType? {
        val carrier = carrierOf(ships) ?: return null
        val condition = FlagshipConditions.of(state.player, originPlanetId, carrier)
        return if (condition.isCombatReady(now)) null else carrier
    }

    /**
     * Запуск ремонта повреждённого флагмана со склада текущей планеты.
     *
     * Списывает `MTL / GAS / CRY` по тиру из [BalanceConfig] и ставит таймер;
     * боеготовность возвращается по завершении таймера.
     */
    fun startRepair(
        state: GameState,
        planetId: String,
        ship: ShipType,
        now: Long,
        rules: BalanceConfig.FlagshipRepairRules = BalanceConfig.FlagshipRepairRules()
    ): GameState {
        val planet = state.planets.firstOrNull { it.id == planetId }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета $planetId не найдена")
        if (planet.ownerId != state.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "Планета ${planet.name} не принадлежит игроку")
        }
        if (ship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Ремонтируется только флагман-носитель")
        }
        if ((planet.stationedFleet[ship] ?: 0) <= 0) {
            throw GameException(
                GameErrorCode.FLEET_UNAVAILABLE,
                "На планете ${planet.name} нет флагмана ${ship.displayName}"
            )
        }
        val key = FlagshipNames.key(planetId, ship)
        val condition = FlagshipConditions.of(state.player, planetId, ship)
        if (!condition.damaged) {
            throw GameException(
                GameErrorCode.FLAGSHIP_NOT_DAMAGED,
                "Флагман на планете ${planet.name} не повреждён"
            )
        }
        if (condition.isUnderRepair(now)) {
            throw GameException(
                GameErrorCode.FLAGSHIP_REPAIR_IN_PROGRESS,
                "Ремонт флагмана на планете ${planet.name} уже идёт"
            )
        }
        // Ветеранский ранг сокращает время ремонта (но не цену).
        val repairFactor = FlagshipVeterancy
            .bonusesForXp(condition.veteranXp, state.balanceConfig.flagshipVeteran)
            .repairFactor
        val cost = rules.cost(ship.tier)
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Не хватает ресурсов на ремонт флагмана на складе планеты ${planet.name}: " +
                    "нужно ${cost.formatCompact()}, есть ${planet.resources.formatCompact()}"
            )
        }
        val started = condition.copy(
            flagshipId = key,
            tier = ship.tier,
            repairStartedAt = now,
            repairCompletesAt = now +
                (rules.durationMs(ship.tier) * repairFactor).toLong().coerceAtLeast(1_000L)
        )
        return state
            .copy(player = FlagshipConditions.with(state.player, started))
            .let { withCondition ->
                withCondition.copy(
                    planets = withCondition.planets.map {
                        if (it.id == planetId) it.copy(resources = it.resources - cost) else it
                    }
                )
            }
    }
}
