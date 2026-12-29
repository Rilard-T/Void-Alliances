package com.voidalliances.core.combat

import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import kotlin.math.ceil
import kotlin.math.min
import kotlin.random.Random

/**
 * Авторитарный боевой движок.
 *
 * Один и тот же код выполняется на сервере (для честного исхода) и может быть
 * запущен на клиенте для предпросмотра — результат обязан совпасть, потому что
 * вся случайность берётся из `Random(seed)`, а входные коллекции сортируются.
 *
 * Движок не меняет GameState сам: он возвращает [BattleResolution] с обновлённой
 * планетой, которую серверный слой сохраняет атомарно.
 */
class CombatEngine {

    /**
     * Проводит полный двухфазный штурм.
     *
     * 1. ORBITAL_BATTLE: флот атакующего против флота защитника и турелей
     *    (уровень здания ORBITAL_DEFENSE = количество батарей).
     * 2. GROUND_ASSAULT: только если атакующий победил на орбите и привёз десант.
     *    Победа в обеих фазах захватывает планету (меняется ownerId).
     */
    fun resolve(setup: BattleSetup): BattleResolution {
        // Единственный источник случайности. VFX-скины и прочая косметика
        // не должны вызывать дополнительные вызовы rng, иначе реплей разойдётся.
        val rng = Random(setup.seed)
        val events = mutableListOf<BattleVisualEvent>()

        val attackerShips = normalizeShips(setup.attacker.ships)
        val defenderShips = normalizeShips(setup.defender.ships)
        val attackerCombatShips = attackerShips.filterKeys { it.hull != ShipClass.CARGO }
        val attackerCargoShips = attackerShips.filterKeys { it.hull == ShipClass.CARGO }
        val defenderCombatShips = defenderShips.filterKeys { it.hull != ShipClass.CARGO }
        val defenderCargoShips = defenderShips.filterKeys { it.hull == ShipClass.CARGO }
        val attackerTroops = normalizeTroops(setup.attacker.troops)
        val defenderTroops = normalizeTroops(setup.defender.troops)
        val turretLevel = turretLevel(setup.planet)

        // Транспорты (CARGO) не участвуют в боевом строю: в бою сражаются только боевые корабли и авианосец.
        val attackerSpace = buildShipSquads(BattleSide.ATTACKER, setup.attacker, attackerCombatShips)
        val defenderSpace = buildShipSquads(BattleSide.DEFENDER, setup.defender, defenderCombatShips).toMutableList()
        if (turretLevel > 0) {
            val stats = CombatCatalog.orbitalDefenseStats(setup.defender.faction)
            val defMult = setup.defender.defenseMultiplier.coerceAtLeast(0.1)
            defenderSpace += MutableSquad(
                squadId = "defender_orbital_defense",
                side = BattleSide.DEFENDER,
                type = CombatantType.ORBITAL_DEFENSE,
                shipType = null,
                troopType = null,
                faction = setup.defender.faction,
                initialCount = turretLevel,
                hpPerUnit = stats.hp * defMult,
                shieldPerUnit = stats.shield * defMult,
                damagePerUnit = stats.damage
            )
        }

        events += PhaseTransition(timestampMs = 0L, newPhase = BattlePhase.ORBITAL_BATTLE)

        // Флагман защитника тоже держит тыл: передаём его squadId, чтобы
        // emitManeuvers пометил его как flagship и отодвинул назад.
        val defenderFlagshipSquadId = defenderSpace
            .firstOrNull { it.type == CombatantType.CARRIER }
            ?.squadId

        // Флагман атакующего ведёт бой из тыла, с его мостика идёт вид BRIDGE COCKPIT
        // и он остаётся на карте.
        val attackerFlagshipSquadId = attackerSpace
            .firstOrNull { it.type == CombatantType.CARRIER }
            ?.squadId

        // Манёвры показываем до первого залпа: эскадрильи выходят на дистанцию.
        var clock = 50L
        clock = emitManeuvers(attackerSpace, BattleSide.ATTACKER, rng, events, clock, attackerFlagshipSquadId)
        clock = emitManeuvers(defenderSpace, BattleSide.DEFENDER, rng, events, clock, defenderFlagshipSquadId)

        val combatStart = clock + 200L
        val attackerVfx = weaponVfx(setup.attacker.cosmetics.weaponVfxId, setup.attacker.cosmetics.shipSkinId)
        val defenderVfx = weaponVfx(setup.defender.cosmetics.weaponVfxId, setup.defender.cosmetics.shipSkinId)

        var spaceRounds = 0
        for (round in 1..CombatRules.MAX_SPACE_ROUNDS) {
            if (attackerSpace.none { it.alive } || defenderSpace.none { it.alive }) break
            spaceRounds = round
            clock = combatStart + (round - 1) * CombatRules.ROUND_DURATION_MS
            runRound(
                attackerSquads = attackerSpace,
                defenderSquads = defenderSpace,
                attackerFaction = setup.attacker.faction,
                defenderFaction = setup.defender.faction,
                attackerVfx = attackerVfx,
                defenderVfx = defenderVfx,
                at = clock,
                rng = rng,
                events = events
            )
        }

        val spaceWonByAttacker = attackerSpace.any { it.alive } && defenderSpace.none { it.alive }

        val attackerShipSurvivors = mergeShipMaps(
            shipSurvivors(attackerSpace),
            if (spaceWonByAttacker) attackerCargoShips else emptyMap()
        )
        val defenderCombatSurvivors = shipSurvivors(defenderSpace)
        val turretSurvivors = defenderSpace
            .filter { it.type == CombatantType.ORBITAL_DEFENSE }
            .sumOf { it.unitCount }

        // --- Фаза 2: наземный штурм ------------------------------------------------
        // Газовый гигант не имеет твёрдой поверхности: контроль переходит по
        // итогам космического боя на орбите, фазы наземного десанта нет.
        val isGasGiant = setup.planet.biome == Biome.GAS_GIANT
        var groundRounds = 0
        var groundWonByAttacker = isGasGiant && spaceWonByAttacker
        var attackerGround: List<MutableSquad> = emptyList()
        var defenderGround: List<MutableSquad> = emptyList()
        val landed = !isGasGiant && spaceWonByAttacker && attackerTroops.isNotEmpty()
        val groundStart = combatStart + spaceRounds * CombatRules.ROUND_DURATION_MS + 400L

        if (landed) {
            attackerGround = buildTroopSquads(BattleSide.ATTACKER, setup.attacker, attackerTroops)
            defenderGround = buildTroopSquads(BattleSide.DEFENDER, setup.defender, defenderTroops)
            // Десант получает собственные манёвры в наземном ярусе — те же правила
            // ролей/дистанций, что и у кораблей. Без них 3D-сцена ставила все отряды
            // в одну точку, и штурм выглядел как слипшийся клубок.
            emitManeuvers(attackerGround, BattleSide.ATTACKER, rng, events, groundStart)
            emitManeuvers(defenderGround, BattleSide.DEFENDER, rng, events, groundStart + 80L)

            val groundProgressEvents = mutableListOf<GroundProgress>()
            if (defenderGround.isEmpty()) {
                // Гарнизона нет — планета переходит без боя, но наземная фаза
                // всё равно проходит на таймлайне, чтобы клиент видел счётчики.
                groundWonByAttacker = attackerGround.any { it.alive }
                val groundDuration = maxOf(CombatRules.GROUND_MIN_DURATION_MS, 5 * CombatRules.ROUND_DURATION_MS)
                events += PhaseTransition(timestampMs = groundStart, newPhase = BattlePhase.GROUND_ASSAULT, durationMs = groundDuration)
                for (index in 0 until 5) {
                    val at = groundStart + (index + 1) * (groundDuration / 5)
                    val share = if (attackerGround.any { it.alive }) 1.0 else 0.0
                    groundProgressEvents += GroundProgress(
                        timestampMs = at,
                        attackerStrength = share,
                        defenderStrength = 0.0,
                        sectorsCaptured = (index + 1).coerceAtMost(5),
                        sectorsTotal = 5
                    )
                }
                events += groundProgressEvents
            } else {
                for (round in 1..CombatRules.MAX_GROUND_ROUNDS) {
                    if (attackerGround.none { it.alive } || defenderGround.none { it.alive }) break
                    groundRounds = round
                    val roundAt = groundStart + 200L + (round - 1) * CombatRules.ROUND_DURATION_MS
                    runRound(
                        attackerSquads = attackerGround,
                        defenderSquads = defenderGround,
                        attackerFaction = setup.attacker.faction,
                        defenderFaction = setup.defender.faction,
                        attackerVfx = attackerVfx,
                        defenderVfx = defenderVfx,
                        at = roundAt,
                        rng = rng,
                        events = events
                    )
                    // Прогресс наземной фазы: живые единицы на момент roundAt.
                    val attackerStrength = if (attackerGround.any { it.alive }) 1.0 else 0.0
                    val defenderStrength = if (defenderGround.any { it.alive }) 1.0 else 0.0
                    val sectorsCaptured = when {
                        defenderGround.none { it.alive } && attackerGround.any { it.alive } -> 5
                        else -> (round * 5) / CombatRules.MAX_GROUND_ROUNDS
                    }
                    groundProgressEvents += GroundProgress(
                        timestampMs = roundAt + 260L,
                        attackerStrength = attackerStrength,
                        defenderStrength = defenderStrength,
                        sectorsCaptured = sectorsCaptured,
                        sectorsTotal = 5
                    )
                }
                groundWonByAttacker = defenderGround.none { it.alive } && attackerGround.any { it.alive }
                val groundDuration = maxOf(CombatRules.GROUND_MIN_DURATION_MS, maxOf(1, groundRounds) * CombatRules.ROUND_DURATION_MS + 400L)
                events += PhaseTransition(timestampMs = groundStart, newPhase = BattlePhase.GROUND_ASSAULT, durationMs = groundDuration)
                events += groundProgressEvents
            }
        }

        val isPlanetCaptured = if (isGasGiant) spaceWonByAttacker else landed && groundWonByAttacker
        val defenderShipSurvivors = if (isPlanetCaptured) {
            defenderCombatSurvivors
        } else {
            mergeShipMaps(defenderCombatSurvivors, defenderCargoShips)
        }
        val winnerId = when {
            isGasGiant -> if (spaceWonByAttacker) setup.attacker.playerId else setup.defender.playerId
            !spaceWonByAttacker -> setup.defender.playerId
            landed && !groundWonByAttacker -> setup.defender.playerId
            else -> setup.attacker.playerId
        }

        val attackerTroopSurvivors = when {
            isGasGiant -> attackerTroops
            !landed -> if (spaceWonByAttacker) attackerTroops else emptyMap()
            else -> troopSurvivors(attackerGround)
        }
        val defenderTroopSurvivors = if (landed) troopSurvivors(defenderGround) else defenderTroops

        val lootedResources = if (isPlanetCaptured) {
            calculateLoot(setup.planet.resources, attackerShipSurvivors)
        } else {
            Resources()
        }

        // Наземная фаза: 4 тактических сектора, привязанных к реальным
        // постройкам планеты, и мягкий ступенчатый урон зданиям (5–40%).
        // Здание не сносится в ноль и не теряет уровень — только целостность.
        val groundOutcome = GroundAssault.resolve(
            planet = setup.planet,
            seed = setup.seed,
            groundFought = landed && defenderGround.isNotEmpty(),
            groundWonByAttacker = groundWonByAttacker,
            spaceWonByAttacker = spaceWonByAttacker,
            captured = isPlanetCaptured,
            rules = setup.damageRules
        )

        val updatedPlanet = if (isPlanetCaptured) {
            groundOutcome.planet.copy(
                ownerId = setup.attacker.playerId,
                resources = (setup.planet.resources - lootedResources).nonNegative(),
                garrison = if (isGasGiant) emptyMap() else attackerTroopSurvivors,
                stationedFleet = attackerShipSurvivors
            )
        } else {
            groundOutcome.planet.copy(
                garrison = if (isGasGiant) emptyMap() else defenderTroopSurvivors,
                stationedFleet = defenderShipSurvivors
            )
        }

        val report = BattleReport(
            battleId = "battle_${setup.planet.id}_${setup.seed}",
            planetId = setup.planet.id,
            seed = setup.seed,
            attackerPlayerId = setup.attacker.playerId,
            defenderPlayerId = setup.defender.playerId,
            winnerId = winnerId,
            isPlanetCaptured = isPlanetCaptured,
            attackerLosses = BattleLosses(
                ships = shipLosses(attackerShips, attackerShipSurvivors),
                troops = if (!landed && !spaceWonByAttacker) emptyMap() else troopLosses(attackerTroops, attackerTroopSurvivors)
            ),
            defenderLosses = BattleLosses(
                ships = shipLosses(defenderShips, defenderShipSurvivors),
                troops = troopLosses(defenderTroops, defenderTroopSurvivors),
                orbitalDefenseUnits = (turretLevel - turretSurvivors).coerceAtLeast(0)
            ),
            lootedResources = lootedResources,
            cosmeticLoadouts = BattleCosmetics(
                attacker = setup.attacker.cosmetics,
                defender = setup.defender.cosmetics
            ),
            // Сортировка гарантирует монотонный таймлайн для проигрывателя.
            events = events.sortedBy { it.timestampMs },
            spaceRounds = spaceRounds,
            groundRounds = groundRounds,
            survivingAttackerShips = attackerShipSurvivors,
            survivingAttackerTroops = attackerTroopSurvivors,
            survivingDefenderShips = defenderShipSurvivors,
            survivingDefenderTroops = defenderTroopSurvivors,
            survivingDefenderTurrets = turretSurvivors,
            targetName = setup.planet.name,
            operationKind = setup.operationKind,
            groundSectors = groundOutcome.sectors,
            buildingDamage = groundOutcome.buildingDamage,
            orbitalCapture = isGasGiant,
            flagshipShipType = attackerFlagshipSquadId?.let { id ->
                attackerSpace.firstOrNull { it.squadId == id }?.shipType
            }
        )

        return BattleResolution(report = report, planet = updatedPlanet)
    }

    // ---------------------------------------------------------------------------------------------
    // Раунд
    // ---------------------------------------------------------------------------------------------

    /**
     * Один раунд пространственного или наземного боя.
     *
     * Инициатива VESPERA означает, что его залпы применяются до ответных.
     * Если VESPERA нет ни с одной стороны (или обе стороны VESPERA),
     * залпы считаются одновременными.
     */
    private fun runRound(
        attackerSquads: List<MutableSquad>,
        defenderSquads: List<MutableSquad>,
        attackerFaction: Faction,
        defenderFaction: Faction,
        attackerVfx: String?,
        defenderVfx: String?,
        at: Long,
        rng: Random,
        events: MutableList<BattleVisualEvent>
    ) {
        val attackerFirst = CombatRules.hasInitiative(attackerFaction) &&
            !CombatRules.hasInitiative(defenderFaction)
        val defenderFirst = CombatRules.hasInitiative(defenderFaction) &&
            !CombatRules.hasInitiative(attackerFaction)

        when {
            attackerFirst -> {
                val volleys = buildVolleys(attackerSquads, defenderSquads, rng, at, attackerVfx, events)
                applyVolleys(volleys, at, events)
                val reply = buildVolleys(defenderSquads, attackerSquads, rng, at + 200L, defenderVfx, events)
                applyVolleys(reply, at + 200L, events)
            }

            defenderFirst -> {
                val volleys = buildVolleys(defenderSquads, attackerSquads, rng, at, defenderVfx, events)
                applyVolleys(volleys, at, events)
                val reply = buildVolleys(attackerSquads, defenderSquads, rng, at + 200L, attackerVfx, events)
                applyVolleys(reply, at + 200L, events)
            }

            else -> {
                val attackerVolleys = buildVolleys(attackerSquads, defenderSquads, rng, at, attackerVfx, events)
                val defenderVolleys = buildVolleys(defenderSquads, attackerSquads, rng, at, defenderVfx, events)
                applyVolleys(attackerVolleys, at, events)
                applyVolleys(defenderVolleys, at, events)
            }
        }
    }

    /**
     * Формирует залпы: каждая живая эскадрилья выбирает случайную живую цель.
     *
     * Уклонение проверяется для цели-фракции VESPERA (10%). Промах всё равно
     * порождает WeaponFire, чтобы в 3D-сцене был выстрел, но без ShieldImpact.
     */
    private fun buildVolleys(
        firing: List<MutableSquad>,
        targetPool: List<MutableSquad>,
        rng: Random,
        at: Long,
        vfxSkinId: String?,
        events: MutableList<BattleVisualEvent>
    ): List<Volley> {
        val aliveTargets = targetPool.filter { it.alive }.sortedBy { it.squadId }
        if (aliveTargets.isEmpty()) return emptyList()

        return firing.filter { it.alive }.sortedBy { it.squadId }.map { squad ->
            val target = aliveTargets[rng.nextInt(aliveTargets.size)]
            val evaded = rng.nextDouble() < CombatRules.evasionChance(target.faction)
            val damage = if (evaded) {
                0.0
            } else {
                CombatRules.volleyDamage(
                    unitCount = squad.unitCount,
                    damagePerUnit = squad.damagePerUnit,
                    attacker = squad.type,
                    defender = target.type
                )
            }
            events += WeaponFire(
                timestampMs = at,
                attackerSquadId = squad.squadId,
                targetSquadId = target.squadId,
                weaponStyle = weaponStyleFor(squad.type),
                vfxSkinId = vfxSkinId
            )
            Volley(attacker = squad, target = target, damage = damage, evaded = evaded)
        }
    }

    private fun applyVolleys(
        volleys: List<Volley>,
        at: Long,
        events: MutableList<BattleVisualEvent>
    ) {
        volleys.forEachIndexed { index, volley ->
            if (volley.evaded || !volley.target.alive || volley.damage <= 0.0) return@forEachIndexed

            val outcome = volley.target.applyDamage(volley.damage)
            val totalPool = (volley.target.initialHpPool + volley.target.initialShieldPool)
                .coerceAtLeast(1.0)
            val hitIntensity = (volley.damage / totalPool).coerceIn(0.0, 1.0)

            events += ShieldImpact(
                timestampMs = at + 30L + index,
                targetSquadId = volley.target.squadId,
                hitIntensity = hitIntensity,
                remainingShieldRatio = outcome.remainingShieldRatio
            )

            if (outcome.unitsLost > 0) {
                val explosionScale = (outcome.unitsLost.toDouble() / volley.target.initialUnitCount.coerceAtLeast(1))
                    .coerceIn(0.15, 1.0)
                events += UnitDestroyed(
                    timestampMs = at + 60L + index,
                    squadId = volley.target.squadId,
                    unitsLost = outcome.unitsLost,
                    explosionScale = explosionScale
                )
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // События манёвров
    // ---------------------------------------------------------------------------------------------

    private fun emitManeuvers(
        squads: List<MutableSquad>,
        side: BattleSide,
        rng: Random,
        events: MutableList<BattleVisualEvent>,
        startAt: Long,
        flagshipSquadId: String? = null
    ): Long {
        var timestamp = startAt
        squads.filter { it.shipType != null }.forEachIndexed { index, squad ->
            val sign = if (side == BattleSide.ATTACKER) -1.0 else 1.0
            val isFlagship = squad.squadId == flagshipSquadId
            val echelonX = when (squad.type) {
                // Авианосец — тыл строя: он ближе всех к своей базе и дальше всех
                // от авангарда, чтобы не попадать под первый фокус.
                // Крупная модель флагмана держится дальше от зоны перестрелки:
                // так корпус не перекрывает обзор из рубки и не задевает мелочь.
                CombatantType.CARRIER -> if (isFlagship) BattleScene.FLAGSHIP_ECHELON_X_SERVER else (BattleScene.FLAGSHIP_ECHELON_X_SERVER * 0.71)
                CombatantType.CARGO -> 250.0
                CombatantType.BOMBER -> 170.0
                CombatantType.FIGHTER -> 130.0
                else -> 100.0
            }
            val spreadZ = ((index % 7) - 3) * 40.0
            val spreadY = ((index % 5) - 2) * 22.0
            val start = TrajectoryPoint(
                x = sign * (echelonX + 90.0 + index * 18.0),
                y = spreadY * 1.25,
                z = spreadZ * 0.85
            )
            val end = TrajectoryPoint(
                x = sign * echelonX,
                y = spreadY,
                z = spreadZ
            )
            // Небольшой детерминированный разброс контрольных точек, чтобы строй
            // не летел идеальной прямой; значения берутся из общего rng.
            val c1 = TrajectoryPoint(
                x = start.x * 0.78 + end.x * 0.22,
                y = start.y * 0.65 + rng.nextDouble(-8.0, 8.0),
                z = start.z * 0.65 + rng.nextDouble(-6.0, 6.0)
            )
            val c2 = TrajectoryPoint(
                x = start.x * 0.25 + end.x * 0.75,
                y = end.y + rng.nextDouble(-6.0, 6.0),
                z = end.z + rng.nextDouble(-5.0, 5.0)
            )
            events += SquadManeuver(
                timestampMs = timestamp,
                squadId = squad.squadId,
                side = side,
                shipType = squad.shipType,
                trajectoryControlPoints = listOf(start, c1, c2, end),
                durationMs = CombatRules.MANEUVER_DURATION_MS,
                faction = squad.faction,
                troopType = squad.troopType,
                flagship = isFlagship
            )
            timestamp += 40L
        }

        // Не-корабельные отряды (орбитальные батареи и десант) получают
        // детерминированные манёвры без обращений к rng: последовательность
        // боевых бросков и реплей не должны сдвигаться.
        squads.filter { it.shipType == null }.forEachIndexed { index, squad ->
            val sign = if (side == BattleSide.ATTACKER) -1.0 else 1.0
            if (squad.type == CombatantType.ORBITAL_DEFENSE && side == BattleSide.ATTACKER) {
                // Орбитальная оборона есть только у защитника: не даём ей задвоиться
                // у атакующего и выступить «чужим» отрядом в его строю.
                return@forEachIndexed
            }
            val (echelonX, yBase, zSpread) = when (squad.type) {
                CombatantType.ORBITAL_DEFENSE -> Triple(210.0, -1.5, 12.0)
                CombatantType.INFANTRY -> Triple(64.0, -12.0, 16.0)
                CombatantType.MECH -> Triple(86.0, -11.0, 13.0)
                CombatantType.SIEGE_TANK -> Triple(104.0, -10.0, 11.0)
                else -> Triple(120.0, 2.0, 14.0)
            }
            val spreadZ = ((index % 5) - 2) * zSpread
            val depth = 120.0 + index * 26.0
            val start = TrajectoryPoint(x = sign * (echelonX + depth), y = yBase + 3.0, z = spreadZ)
            val c1 = TrajectoryPoint(x = start.x * 0.72 + sign * echelonX * 0.28, y = yBase + 1.2, z = spreadZ * 0.72)
            val c2 = TrajectoryPoint(x = sign * echelonX * 1.08, y = yBase + 0.1, z = spreadZ * 1.05)
            val end = TrajectoryPoint(x = sign * echelonX, y = yBase, z = spreadZ)
            events += SquadManeuver(
                timestampMs = timestamp,
                squadId = squad.squadId,
                side = side,
                shipType = null,
                trajectoryControlPoints = listOf(start, c1, c2, end),
                durationMs = CombatRules.MANEUVER_DURATION_MS,
                faction = squad.faction,
                troopType = squad.troopType
            )
            timestamp += 40L
        }
        return timestamp
    }

    // ---------------------------------------------------------------------------------------------
    // Сборка отрядов и итогов
    // ---------------------------------------------------------------------------------------------

    private fun buildShipSquads(
        side: BattleSide,
        force: BattleForce,
        ships: Map<ShipType, Int>
    ): List<MutableSquad> = ships.map { (ship, count) ->
        val stats = CombatCatalog.shipStats(ship, force.faction)
        val defMult = force.defenseMultiplier.coerceAtLeast(0.1)
        MutableSquad(
            squadId = squadId(side, ship.id),
            side = side,
            type = CombatantType.of(ship),
            shipType = ship,
            troopType = null,
            faction = force.faction,
            initialCount = count,
            hpPerUnit = stats.hp * defMult,
            shieldPerUnit = stats.shield * defMult,
            damagePerUnit = stats.damage
        )
    }

    private fun buildTroopSquads(
        side: BattleSide,
        force: BattleForce,
        troops: Map<TroopType, Int>
    ): List<MutableSquad> = troops.map { (troop, count) ->
        val stats = CombatCatalog.troopStats(troop, force.faction)
        val defMult = force.defenseMultiplier.coerceAtLeast(0.1)
        MutableSquad(
            squadId = squadId(side, "ground_${troop.name}"),
            side = side,
            type = CombatantType.of(troop),
            shipType = null,
            troopType = troop,
            faction = force.faction,
            initialCount = count,
            hpPerUnit = stats.hp * defMult,
            shieldPerUnit = stats.shield * defMult,
            damagePerUnit = stats.damage
        )
    }

    private fun shipSurvivors(squads: List<MutableSquad>): Map<ShipType, Int> {
        val result = mutableMapOf<ShipType, Int>()
        squads.filter { it.alive && it.shipType != null }.forEach { squad ->
            result.merge(requireNotNull(squad.shipType).blueprint, squad.unitCount, Int::plus)
        }
        return result.toSortedMap(compareBy { it.id })
    }

    private fun mergeShipMaps(base: Map<ShipType, Int>, extra: Map<ShipType, Int>): Map<ShipType, Int> {
        if (extra.isEmpty()) return base
        val result = base.toMutableMap()
        extra.forEach { (ship, count) ->
            if (count > 0) result.merge(ship.blueprint, count, Int::plus)
        }
        return result.toSortedMap(compareBy { it.id })
    }

    private fun troopSurvivors(squads: List<MutableSquad>): Map<TroopType, Int> {
        val result = mutableMapOf<TroopType, Int>()
        squads.filter { it.alive && it.troopType != null }.forEach { squad ->
            result.merge(requireNotNull(squad.troopType), squad.unitCount, Int::plus)
        }
        return result.toSortedMap(compareBy { it.name })
    }

    private fun shipLosses(initial: Map<ShipType, Int>, survivors: Map<ShipType, Int>): Map<ShipType, Int> {
        val result = mutableMapOf<ShipType, Int>()
        initial.forEach { (ship, count) ->
            val lost = count - (survivors[ship] ?: 0)
            if (lost > 0) result[ship] = lost
        }
        return result.toSortedMap(compareBy { it.id })
    }

    private fun troopLosses(initial: Map<TroopType, Int>, survivors: Map<TroopType, Int>): Map<TroopType, Int> {
        val result = mutableMapOf<TroopType, Int>()
        initial.forEach { (troop, count) ->
            val lost = count - (survivors[troop] ?: 0)
            if (lost > 0) result[troop] = lost
        }
        return result.toSortedMap(compareBy { it.name })
    }

    /**
     * Добыча: 30% каждого ресурса, но не больше свободного трюма выживших
     * кораблей. Если груз не помещается, все ресурсы урезаются пропорционально.
     */
    private fun calculateLoot(planetResources: Resources, survivingShips: Map<ShipType, Int>): Resources {
        val clean = planetResources.nonNegative()
        if (clean.totalUnits <= 0.0) {
            return Resources()
        }
        val desired = clean * CombatRules.LOOT_FRACTION
        // Трофейный отсек носителя считается отдельно от ресурсного трюма:
        // у флагмана его нет, но добыча с захваченной планеты возвращается.
        val capacity = FleetLoadout.lootCapacity(survivingShips)
        if (capacity <= 0.0 || desired.totalUnits <= 0.0) return Resources()

        val ratio = if (desired.totalUnits > capacity) capacity / desired.totalUnits else 1.0
        return (desired * ratio).nonNegative()
    }

    private fun turretLevel(planet: Planet): Int =
        planet.slots
            .filter { it.type == BuildingType.ORBITAL_DEFENSE }
            .maxOfOrNull { it.level } ?: 0

    private fun weaponStyleFor(type: CombatantType): WeaponStyle = when (type) {
        CombatantType.INTERCEPTOR -> WeaponStyle.LASER
        CombatantType.FIGHTER -> WeaponStyle.PLASMA
        CombatantType.BOMBER -> WeaponStyle.MISSILE
        CombatantType.CARRIER -> WeaponStyle.POINT_DEFENSE
        CombatantType.CARGO -> WeaponStyle.LASER
        CombatantType.ORBITAL_DEFENSE -> WeaponStyle.ORBITAL_CANNON
        CombatantType.INFANTRY -> WeaponStyle.GROUND_CANNON
        CombatantType.MECH -> WeaponStyle.GROUND_CANNON
        CombatantType.SIEGE_TANK -> WeaponStyle.GROUND_CANNON
    }

    private fun weaponVfx(weaponVfxId: String?, shipSkinId: String?): String? = weaponVfxId ?: shipSkinId

    private fun squadId(side: BattleSide, suffix: String): String =
        "${if (side == BattleSide.ATTACKER) "attacker" else "defender"}_$suffix"

    private fun normalizeShips(source: Map<ShipType, Int>): Map<ShipType, Int> {
        val merged = mutableMapOf<ShipType, Int>()
        source.forEach { (ship, count) ->
            if (count > 0) merged.merge(ship.blueprint, count, Int::plus)
        }
        return merged.toSortedMap(compareBy { it.id })
    }

    private fun normalizeTroops(source: Map<TroopType, Int>): Map<TroopType, Int> {
        val merged = mutableMapOf<TroopType, Int>()
        source.forEach { (troop, count) ->
            if (count > 0) merged.merge(troop, count, Int::plus)
        }
        return merged.toSortedMap(compareBy { it.name })
    }

    // ---------------------------------------------------------------------------------------------
    // Внутренние структуры
    // ---------------------------------------------------------------------------------------------

    private data class Volley(
        val attacker: MutableSquad,
        val target: MutableSquad,
        val damage: Double,
        val evaded: Boolean
    )

    private data class DamageOutcome(
        val unitsLost: Int,
        val remainingShieldRatio: Double
    )

    /**
     * Изменяемый отряд с общими пулами щита и брони.
     *
     * Щит: пока shieldPool > 0, поглощает 75% входящего урона, а 25% идёт
     * в броню. Когда щит исчерпан, весь урон идёт в броню.
     * Живые единицы = ceil(hpPool / hpPerUnit): отряд теряет корабль/солдата,
     * когда накопленный урон по броне «съедает» его hp.
     */
    private class MutableSquad(
        val squadId: String,
        val side: BattleSide,
        val type: CombatantType,
        val shipType: ShipType?,
        val troopType: TroopType?,
        val faction: Faction,
        initialCount: Int,
        val hpPerUnit: Double,
        val shieldPerUnit: Double,
        val damagePerUnit: Double
    ) {
        val safeHpPerUnit: Double = hpPerUnit.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
        val initialUnitCount: Int = initialCount.coerceAtLeast(0)
        var unitCount: Int = initialUnitCount
            private set
        var hpPool: Double = initialUnitCount * safeHpPerUnit
            private set
        var shieldPool: Double = initialUnitCount * (shieldPerUnit.takeIf { it.isFinite() && it > 0.0 } ?: 0.0)
            private set

        val initialHpPool: Double = hpPool
        val initialShieldPool: Double = shieldPool

        val alive: Boolean
            get() = unitCount > 0

        fun applyDamage(incoming: Double): DamageOutcome {
            if (!alive || !incoming.isFinite() || incoming <= 0.0) {
                return DamageOutcome(0, remainingShieldRatio())
            }

            if (shieldPool > 0.0) {
                // 75% гасит щит, 25% всегда проходит в корпус — так щит не делает
                // отряд неуязвимым и одновременно сохраняет смысл его пула.
                val absorbed = min(shieldPool, incoming * CombatRules.SHIELD_ABSORPTION_RATIO)
                shieldPool = (shieldPool - absorbed).coerceAtLeast(0.0)
                hpPool -= incoming * CombatRules.SHIELD_LEAK_RATIO
            } else {
                hpPool -= incoming
            }

            val previousCount = unitCount
            unitCount = if (hpPool <= 0.0) {
                0
            } else {
                ceil(hpPool / safeHpPerUnit).toInt().coerceAtMost(previousCount)
            }
            if (unitCount == 0) {
                hpPool = 0.0
                shieldPool = 0.0
            }

            return DamageOutcome(
                unitsLost = previousCount - unitCount,
                remainingShieldRatio = remainingShieldRatio()
            )
        }

        private fun remainingShieldRatio(): Double =
            if (initialShieldPool <= 0.0) 0.0 else (shieldPool / initialShieldPool).coerceIn(0.0, 1.0)
    }
}
