package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.commanderProfile
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.fail
import com.voidalliances.core.model.GameException
import kotlin.test.assertTrue

/**
 * Тесты новых механик: генерация систем, имперская казна, штурм планеты,
 * спавн событий, видимость межсистемных флотов и профиль командира.
 */
class MechanicsTest {

    private var now: Long = 1_700_000_000_000L

    private fun server() = LocalAuthoritativeServer(clock = { now })

    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)

    // ---------------------------------------------------------------------------------------------
    // Генерация систем и планет
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `home system has three or four planets and new systems have four or five`() {
        val state = GameStateSeed.newGame(now)

        val homePlanets = state.planets.filter { it.systemId == "system_sol" }
        assertTrue(homePlanets.size in 3..4, "В родной системе должно быть 3–4 планеты, было ${homePlanets.size}")

        assertEquals(24, state.systems.size, "[V66a-1] Большая Галактика на 24 системы")

        state.systems.forEach { system ->
            val planets = state.planets.filter { it.systemId == system.id }
            if (system.starClass == com.voidalliances.core.model.StarClass.PULSAR) {
                assertTrue(planets.size in 2..3, "${system.id} (PULSAR) должен иметь 2–3 обломка, было ${planets.size}")
            } else {
                assertTrue(planets.size in 3..5, "${system.id} должен иметь 3–5 планет, было ${planets.size}")
            }
            // Орбиты не пересекаются.
            assertEquals(planets.size, planets.map { it.orbit }.distinct().size)
            planets.forEach { planet ->
                assertTrue(planet.id.isNotBlank())
                assertTrue(planet.orbit >= 1)
                assertTrue(planet.biome in Biome.entries)
            }
        }

        // Идентификаторы планет уникальны во всём мире.
        assertEquals(state.planets.size, state.planets.map { it.id }.distinct().size)
    }

    // ---------------------------------------------------------------------------------------------
    // Казна империи и строительство на захваченных планетах
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `captured planet gets full build grid and can be developed`() = runTest {
        val game = server()
        val target = game.getPlayerState().planets.first { it.ownerId == null }
        assertTrue(target.slots.isEmpty(), "У нейтральной планеты в сиде нет слотов")

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = target.id,
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 20)
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        // Бой считается по завершении процедуры на орбите.
        val onOrbit = game.getPlayerState().mission(mission.missionId)!!
        assertEquals(MissionStatus.ARRIVED, onOrbit.status)
        now = onOrbit.orbitEndsAt
        val captured = game.getPlayerState().planet(target.id)!!
        assertEquals("player_local", captured.ownerId)
        assertTrue(captured.slots.count { it.type == null } >= 5, "На захваченной планете должны быть свободные слоты")

        val freeSlot = captured.slots.first { it.type == null && !it.isOrbitalSlot }.slotId
        val afterBuild = game.startUpgrade(captured.id, freeSlot, BuildingType.METAL_MINE)
        val slot = afterBuild.planet(captured.id)!!.slot(freeSlot)!!
        assertEquals(BuildingType.METAL_MINE, slot.type)
        assertTrue(slot.isUpgrading, "Стройка на захваченной планете должна запускаться")
    }

    @Test
    fun `colony build is paid only from its own planet stock`() = runTest {
        val base = GameStateSeed.newGame(now)
        val colonySlots = listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1)) +
            (1..9).map { BuildingSlot(slotId = it) } +
            BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID)
        val poorColony = Planet(
            id = "planet_colony",
            systemId = "system_sol",
            ownerId = "player_local",
            name = "Empty Colony",
            biome = Biome.BARREN,
            orbit = 9,
            resources = Resources(),
            slots = colonySlots
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + poorColony)
        )

        val homeBefore = game.getPlayerState().planet("planet_helios")!!.resources
        // Общего котла больше нет: пустая колония не оплачивает стройку
        // ресурсами метрополии, сервер честно отказывает.
        val rejected = runCatching {
            game.startUpgrade("planet_colony", slotId = 1, buildingType = BuildingType.METAL_MINE)
        }.exceptionOrNull() as? GameException
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, rejected?.code)

        // Ресурсы попадают на колонию только явной логистикой (перевозка флотом
        // или админ-начисление), а не переливом из общей казны.
        game.adminAddResources(
            planetId = "planet_colony",
            metal = 2_000.0,
            gas = 1_000.0,
            crystals = 200.0,
            cap = 200_000.0
        )
        val after = game.startUpgrade("planet_colony", slotId = 1, buildingType = BuildingType.METAL_MINE)

        assertTrue(after.planet("planet_colony")!!.resources.metal < 2_000.0, "Стоимость платит колония")
        assertEquals(
            homeBefore.metal,
            after.planet("planet_helios")!!.resources.metal,
            1e-6,
            "Метрополия не оплачивает стройку другой колонии"
        )
        assertTrue(after.planet("planet_colony")!!.slot(1)!!.isUpgrading)
        // Суммарная сводка по империи остаётся только для отображения.
        assertTrue(after.empireResources().metal > 0.0)
        assertEquals(
            after.ownedPlanets().size,
            after.commanderProfile().colonies.size
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Штурм планеты: манёвры для всех ролей
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `planet assault emits maneuvers for ships, ground troops and orbital defense`() {
        val target = Planet(
            id = "planet_fortress",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Fortress",
            biome = Biome.VOLCANIC,
            slots = listOf(BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID, type = BuildingType.ORBITAL_DEFENSE, level = 1)),
            garrison = mapOf(TroopType.INFANTRY to 6, TroopType.MECH to 1)
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = target,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.VESPERA,
                    ships = mapOf(fighter to 12, cargo to 1),
                    troops = mapOf(TroopType.INFANTRY to 20)
                ),
                defenderPlayerId = "player_rival",
                defenderFaction = Faction.AEGIS,
                seed = 4242L
            )
        )

        val maneuvers = resolution.report.events.filterIsInstance<SquadManeuver>()
        assertTrue(maneuvers.any { it.shipType != null }, "Корабли должны получать манёвры")
        assertTrue(maneuvers.any { it.troopType != null }, "Десант должен получать манёвры наземного яруса")
        assertTrue(
            maneuvers.any { it.shipType == null && it.troopType == null },
            "Орбитальная оборона должна получать манёвр, а не стоять в одной точке"
        )

        // Никакие два отряда не заканчивают манёвр в одной точке: иначе они слипаются.
        val ends = maneuvers.map { m ->
            val p = m.trajectoryControlPoints.last()
            Triple(p.x, p.y, p.z)
        }
        assertEquals(ends.size, ends.distinct().size, "Финальные точки отрядов не должны совпадать")

        // Десант летит в своём (наземном) ярусе, а не в общей точке орбитального боя.
        val groundEnds = maneuvers.filter { it.troopType != null }.map { it.trajectoryControlPoints.last() }
        assertTrue(groundEnds.isNotEmpty())
        assertTrue(groundEnds.all { it.y < 0.0 }, "Десант должен идти ниже орбитальной плоскости")
        assertNotEquals(0, maneuvers.size)
    }

    // ---------------------------------------------------------------------------------------------
    // Спавн событий в текущей системе (DEV)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `admin spawn creates the selected event in the current system and shows it to the client`() = runTest {
        val game = server()
        val before = game.getPlayerState()

        val spawned = game.adminSpawnAnomaly(anomalyType = AnomalyType.PIRATE_AMBUSH)
        assertEquals(before.anomalies.size + 1, spawned.anomalies.size)

        val newAnomaly = spawned.anomalies.first { a -> before.anomalies.none { it.id == a.id } }
        assertEquals(AnomalyType.PIRATE_AMBUSH, newAnomaly.type)
        assertEquals("system_sol", newAnomaly.systemId)
        assertTrue(newAnomaly.guardFleet.isNotEmpty())

        // Событие сразу попадает в клиентский снимок (видно на карте системы).
        val clientSnapshot = game.getPlayerState()
        assertTrue(clientSnapshot.anomalies.any { it.id == newAnomaly.id })
    }

    @Test
    fun `random spawn adds exactly one event`() = runTest {
        val game = server()
        val before = game.getPlayerState().anomalies.size
        val spawned = game.adminSpawnAnomaly()
        assertEquals(before + 1, spawned.anomalies.size)
    }

    // ---------------------------------------------------------------------------------------------
    // Видимость межсистемных флотов
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `inter-system mission is visible in both departure and target systems`() = runTest {
        val game = server()
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_kepler",
                missionType = MissionType.SPY,
                ships = mapOf(interceptor to 1)
            )
        )
        val mission = launched.fleets.single()
        val state = game.getPlayerState()

        val (originSystem, targetSystem) = state.missionSystems(mission)
        assertEquals("system_sol", originSystem)
        assertEquals("system_kepler", targetSystem)
        assertTrue(state.isCrossSystem(mission))

        assertTrue(
            state.missionsInSystem("system_sol").any { it.missionId == mission.missionId },
            "На вылете флот должен отображаться в системе-источнике"
        )
        assertTrue(
            state.missionsInSystem("system_kepler").any { it.missionId == mission.missionId },
            "При подлёте флот должен отображаться в целевой системе"
        )
        assertTrue(state.missionsInSystem("system_vega").none { it.missionId == mission.missionId })
        assertEquals(MissionStatus.IN_TRANSIT, mission.status)
    }

    // ---------------------------------------------------------------------------------------------
    // Время и орбитальное движение
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `state exposes time scale and the simulation clock advances continuously`() = runTest {
        var clock = 1_700_000_000_000L
        val game = LocalAuthoritativeServer(clock = { clock })

        assertEquals(1.0, game.getPlayerState().timeScale)
        game.timeScale = 20.0
        clock += 1_000L
        val accelerated = game.getPlayerState()
        assertEquals(20.0, accelerated.timeScale)

        val mark = accelerated.serverTimestamp
        clock += 500L
        val next = game.getPlayerState()
        assertEquals(mark + 10_000L, next.serverTimestamp, "Часы должны идти с множителем 20x")
        assertTrue(next.serverTimestamp > clock, "Игровое время опережает реальные часы при ускорении")
    }

    // ---------------------------------------------------------------------------------------------
    // Профиль командира и эффекты зданий
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `commander profile lists bonuses and colonies`() {
        val state = GameStateSeed.newGame(now)
        val profile = state.commanderProfile(BalanceConfig.default())

        assertEquals(state.ownedPlanets().size, profile.colonyCount)
        assertEquals(profile.colonyCount, profile.colonies.size)
        // Бонусы зданий — локальные, поэтому они живут в карточке планеты,
        // а имперский профиль содержит только общие модификаторы.
        val planetBonuses = profile.colonies.flatMap { it.bonuses }
        assertTrue(planetBonuses.any { it.label.contains("СКАНЕР") || it.label.contains("ШТАБ") })
        assertTrue(profile.bonuses.any { it.label.contains("ШТУРМ") })
        assertTrue(
            profile.bonuses.none { it.label.contains("ЛАБОРАТОРИЯ") },
            "Лаборатория не должна давать имперский бонус: он действует только на своей планете"
        )
        assertTrue(profile.totalResources.metal > 0.0)
        assertTrue(profile.productionPerSecond.metal >= 0.0)
        assertTrue(profile.colonies.any { it.planetId == "planet_helios" })
    }

    private suspend fun assertFailsWithGameException(block: suspend () -> Unit): GameException {
        try {
            block()
        } catch (error: GameException) {
            return error
        }
        fail("Ожидалась GameException, но операция завершилась успешно")
    }

    // ---------------------------------------------------------------------------------------------
    // Локальные бонусы зданий: лаборатория действует только на своей планете
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `tech lab speeds up production only on its own planet`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val labPlanet = home.copy(
            id = "planet_lab",
            name = "Lab World",
            orbit = 7,
            slots = home.slots + BuildingSlot(slotId = 12, type = BuildingType.TECH_LAB, level = 3)
        )
        val plainPlanet = home.copy(
            id = "planet_plain",
            name = "Plain World",
            orbit = 8,
            slots = home.slots
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + labPlanet + plainPlanet)
        )

        // Верфь на планете с лабораторией строится быстрее, чем на соседней.
        val labOrder = game.buildShips("planet_lab", fighter, count = 1)
            .planet("planet_lab")!!.shipBuildQueue.single()
        val plainOrder = game.buildShips("planet_plain", fighter, count = 1)
            .planet("planet_plain")!!.shipBuildQueue.single()
        val labSeconds = labOrder.completesAt - game.getPlayerState().serverTimestamp
        val plainSeconds = plainOrder.completesAt - game.getPlayerState().serverTimestamp
        assertTrue(
            labSeconds < plainSeconds,
            "Лаборатория должна ускорять верфь только на своей планете: $labSeconds vs $plainSeconds"
        )

        // Стройка зданий: та же локальность, бонус идёт от лаборатории планеты.
        val labUpgrade = game.startUpgrade("planet_lab", slotId = 7, buildingType = BuildingType.METAL_MINE)
        val plainUpgrade = game.startUpgrade("planet_plain", slotId = 7, buildingType = BuildingType.METAL_MINE)
        val labSlot = labUpgrade.planet("planet_lab")!!.slot(7)!!
        val plainSlot = plainUpgrade.planet("planet_plain")!!.slot(7)!!
        assertTrue(
            (labSlot.upgradeCompletesAt!! - labUpgrade.serverTimestamp) <
                (plainSlot.upgradeCompletesAt!! - plainUpgrade.serverTimestamp),
            "Лаборатория ускоряет стройку только на планете, где она построена"
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Флагман: обязателен для боя, в тылу и всегда на карте
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `attack requires a flagship carrier`() = runTest {
        val game = server()
        val error = assertFailsWithGameException {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = "planet_kepler",
                    missionType = MissionType.ATTACK,
                    ships = mapOf(fighter to 2, cargo to 1)
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, error.code)
        assertTrue(game.getPlayerState().fleets.isEmpty())

        // С авианосцем миссия запускается (транспорт остаётся в блоке снабжения).
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_kepler",
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1)
            )
        )
        assertEquals(1, launched.fleets.size)
    }

    @Test
    fun `combat engine marks flagship and keeps it behind the line`() {
        val target = Planet(
            id = "planet_flagship_target",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Flagship Target",
            biome = Biome.DESERT,
            stationedFleet = mapOf(fighter to 1)
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = target,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.AEGIS,
                    ships = mapOf(fighter to 6, carrier to 1)
                ),
                defenderPlayerId = "player_rival",
                defenderFaction = Faction.XYLAR,
                seed = 777L
            )
        )
        val maneuvers = resolution.report.events.filterIsInstance<SquadManeuver>()
        val flagship = maneuvers.single { it.flagship }
        assertEquals(ShipClass.CARRIER, flagship.shipType?.hull)
        assertEquals(BattleSide.ATTACKER, flagship.side)
        assertEquals(resolution.report.flagshipShipType?.hull, ShipClass.CARRIER)

        // Флагман стоит дальше от центра боя, чем истребители своего строя.
        val flagshipX = kotlin.math.abs(flagship.trajectoryControlPoints.last().x)
        val fighterX = maneuvers
            .filter { it.side == BattleSide.ATTACKER && it.shipType?.hull == ShipClass.FIGHTER }
            .maxOf { kotlin.math.abs(it.trajectoryControlPoints.last().x) }
        assertTrue(flagshipX > fighterX, "Флагман должен держаться в тылу строя")
    }

    // ---------------------------------------------------------------------------------------------
    // Степпер десанта: шаг ровно 1 и границы 0..максимум
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `drop stepper changes count by one within limits`() {
        assertEquals(1, DropStepper.STEP)
        assertEquals(2, DropStepper.decrease(3))
        assertEquals(0, DropStepper.decrease(0))
        assertEquals(8, DropStepper.decrease(9))
        // Шаг 1, ограничен доступным гарнизоном и весом.
        assertEquals(1, DropStepper.increase(TroopType.INFANTRY, 0, available = 20, usedWeight = 0, capacity = 100))
        assertEquals(19, DropStepper.increase(TroopType.INFANTRY, 18, available = 20, usedWeight = 18, capacity = 100))
        // Мех весит 4: шаг 1 урезается остатком вместимости и складом.
        assertEquals(1, DropStepper.increase(TroopType.MECH, 0, available = 10, usedWeight = 0, capacity = 10))
        // Ноль и максимум — достижимые границы.
        assertEquals(0, DropStepper.maxCount(TroopType.INFANTRY, available = 0, usedWeight = 0, capacity = 100))
        assertEquals(5, DropStepper.maxCount(TroopType.INFANTRY, available = 50, usedWeight = 0, capacity = 5))
    }

    // ---------------------------------------------------------------------------------------------
    // Орбитальное движение планет
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `planet orbit angle advances continuously in real time`() {
        val start = now
        val a0 = OrbitalMotion.angleRad(0, "planet_helios", start)
        val a1 = OrbitalMotion.angleRad(0, "planet_helios", start + 5_000L)
        val a2 = OrbitalMotion.angleRad(0, "planet_helios", start + 10_000L)
        assertTrue(kotlin.math.abs(a1 - a0) > 0.001, "Планета должна двигаться по орбите уже за 5 секунд")
        assertTrue(kotlin.math.abs(a2 - a1) > 0.001)
        // Соседние планеты не совпадают по фазе.
        assertNotEquals(a0, OrbitalMotion.angleRad(1, "planet_vesta", start))
        // Позиция действительно смещается (а не только угол).
        val p0 = OrbitalMotion.position(0, "planet_helios", 2, start)
        val p1 = OrbitalMotion.position(0, "planet_helios", 2, start + 30_000L)
        assertNotEquals(p0, p1)
    }

    // ---------------------------------------------------------------------------------------------
    // Жизненный цикл миссии: орбитальная фаза + автовозврат
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `mission works an orbit timer then returns home automatically`() = runTest {
        val game = server()
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_kepler",
                missionType = MissionType.SPY,
                ships = mapOf(interceptor to 1)
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        val onOrbit = game.getPlayerState().mission(mission.missionId)!!
        assertEquals(MissionStatus.ARRIVED, onOrbit.status)
        assertEquals(mission.arrivalTime, onOrbit.orbitStartedAt)
        assertTrue(onOrbit.orbitEndsAt > onOrbit.orbitStartedAt)
        // Пока идёт процедура, ничего не «схлопывается».
        assertTrue(game.getPlayerState().spyReports.isEmpty())

        // Нажатие на плашку лишь ускоряет процедуру: флот уходит в RETURNING.
        val forced = game.collectMission(mission.missionId)
        val returning = forced.mission(mission.missionId)!!
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertTrue(forced.spyReports.containsKey("planet_kepler"))
        assertTrue(returning.arrivalTime > forced.serverTimestamp)

        // Автовозврат по таймеру: дома корабль снова на планете.
        now = returning.arrivalTime
        val home = game.getPlayerState()
        assertTrue(home.mission(mission.missionId) == null)
        assertEquals(4, home.planet("planet_helios")!!.stationedFleet[interceptor])
    }

    // ---------------------------------------------------------------------------------------------
    // Фракции и флагман в 3D-сцене
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `battle maneuvers keep each squad on its own side and faction`() {
        val target = Planet(
            id = "planet_faction_filter",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Faction Check",
            biome = Biome.ICE,
            slots = listOf(
                BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID, type = BuildingType.ORBITAL_DEFENSE, level = 1)
            ),
            stationedFleet = mapOf(interceptor to 1)
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = target,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.VESPERA,
                    ships = mapOf(fighter to 2, carrier to 1)
                ),
                defenderPlayerId = "player_rival",
                defenderFaction = Faction.AEGIS,
                seed = 2024L
            )
        )
        val maneuvers = resolution.report.events.filterIsInstance<SquadManeuver>()
        // Один отряд — одно событие: рендер не должен задваивать модели.
        assertEquals(maneuvers.size, maneuvers.map { it.squadId }.distinct().size)
        maneuvers.forEach { m ->
            val expected = if (m.side == BattleSide.ATTACKER) Faction.VESPERA else Faction.AEGIS
            assertEquals(expected, m.faction, "Отряд ${m.squadId} должен принадлежать своей стороне")
        }
        // Орбитальная оборона не появляется у атакующего.
        assertTrue(maneuvers.none { it.side == BattleSide.ATTACKER && it.shipType == null && it.troopType == null })
    }

    @Test
    fun `building effects show explicit percentages for scanner and tech lab`() {
        val scanner = BuildingEffects.describe(BuildingType.SCANNER, level = 1, hqLevel = 2)
        assertTrue(scanner.description.isNotBlank())
        assertTrue(scanner.current.contains("+2.0"), "Сканер должен показывать прирост радиуса за уровень")
        assertTrue(scanner.next.contains("8.0") || scanner.next.contains("9.0"))

        val lab = BuildingEffects.describe(BuildingType.TECH_LAB, level = 1, hqLevel = 2)
        assertTrue(lab.current.contains("10%"), "Лаборатория должна показывать +10% к верфи")
        assertTrue(lab.next.contains("20%"))

        val mine = BuildingEffects.describe(BuildingType.METAL_MINE, level = 2, hqLevel = 4)
        assertTrue(mine.current.contains("/ч"))
    }

    @Test
    fun `scanner description shows raid intel tier now and after upgrade`() {
        // Сканер 1: только факт угрозы; следующий уровень открывает таймер,
        // а сила и состав ждут сканера 4.
        val low = BuildingEffects.describe(BuildingType.SCANNER, level = 1, hqLevel = 2)
        assertTrue(low.current.contains("налёты: только факт угрозы"), low.current)
        assertTrue(low.next.contains("налёты: точный таймер прибытия"), low.next)
        assertTrue(low.next.contains("далее: сила и состав — Сканер 4"), low.next)

        // Сканер 3: таймер уже есть, следующий уровень раскрывает силу и состав.
        val mid = BuildingEffects.describe(BuildingType.SCANNER, level = 3, hqLevel = 4)
        assertTrue(mid.current.contains("налёты: точный таймер прибытия"), mid.current)
        assertTrue(mid.next.contains("налёты: таймер, сила и состав"), mid.next)
        assertTrue(!mid.next.contains("далее:"), "Полный профиль — новых ступеней нет: ${mid.next}")

        // Сканер 4+: полные разведданные, повышать больше нечего.
        val full = BuildingEffects.describe(BuildingType.SCANNER, level = 4, hqLevel = 4)
        assertTrue(full.current.contains("налёты: таймер, сила и состав"), full.current)
        assertTrue(!full.next.contains("далее:"), full.next)
    }

    @Test
    fun `shipyard and lab requirements share a single table`() {
        // Верфь: MK1/MK2/MK3 = 1/2/3 уровня.
        assertEquals(1, ShipyardRules.shipyardLevelRequired(ShipTier.MK1))
        assertEquals(2, ShipyardRules.shipyardLevelRequired(ShipTier.MK2))
        assertEquals(3, ShipyardRules.shipyardLevelRequired(ShipTier.MK3))
        // Лаборатория: MK1 без лаборатории, MK2 — 1, MK3 — 3.
        // UI (`ActionDrawer`) и сервер читают эту таблицу, поэтому MK3 нигде
        // не требует лабораторию 2-го уровня.
        assertEquals(0, ShipyardRules.techLabLevelRequired(ShipTier.MK1))
        assertEquals(1, ShipyardRules.techLabLevelRequired(ShipTier.MK2))
        assertEquals(3, ShipyardRules.techLabLevelRequired(ShipTier.MK3))
        assertTrue(
            ShipyardRules.techLabLevelRequired(ShipTier.MK3) >
                ShipyardRules.techLabLevelRequired(ShipTier.MK2)
        )
    }
}
