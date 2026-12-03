package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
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
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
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

    // ---------------------------------------------------------------------------------------------
    // Генерация систем и планет
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `home system has three or four planets and new systems have four or five`() {
        val state = GameStateSeed.newGame(now)

        val homePlanets = state.planets.filter { it.systemId == "system_sol" }
        assertTrue(homePlanets.size in 3..4, "В родной системе должно быть 3–4 планеты, было ${homePlanets.size}")

        assertEquals(4, state.systems.size, "Родная система + три соседних")

        listOf("system_vega", "system_orion").forEach { systemId ->
            val planets = state.planets.filter { it.systemId == systemId }
            assertTrue(planets.size in 4..5, "$systemId должен иметь 4–5 планет, было ${planets.size}")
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
                ships = mapOf(fighter to 2, cargo to 1),
                troops = mapOf(TroopType.INFANTRY to 20)
            )
        )
        now = launched.fleets.single().arrivalTime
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
    fun `colony build is paid from the imperial treasury`() = runTest {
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
        val after = game.startUpgrade("planet_colony", slotId = 1, buildingType = BuildingType.METAL_MINE)

        assertEquals(0.0, after.planet("planet_colony")!!.resources.metal, 1e-9)
        assertTrue(
            after.planet("planet_helios")!!.resources.metal < homeBefore.metal,
            "Стоимость должна списываться из казны империи, а не только с планеты стройки"
        )
        assertTrue(after.planet("planet_colony")!!.slot(1)!!.isUpgrading)
        // Добыча и учёт считаются по всей империи.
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
        assertTrue(profile.bonuses.any { it.label.contains("СКАНЕР") })
        assertTrue(profile.bonuses.any { it.label.contains("ЛАБОРАТОРИЯ") })
        assertTrue(profile.bonuses.any { it.label.contains("ШТУРМ") })
        assertTrue(profile.totalResources.metal > 0.0)
        assertTrue(profile.productionPerSecond.metal >= 0.0)
        assertTrue(profile.colonies.any { it.planetId == "planet_helios" })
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
}
