package com.voidalliances.core.server

import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class LocalAuthoritativeServerTest {

    private var now: Long = 1_700_000_000_000L

    private fun server(storageFile: File? = null) =
        LocalAuthoritativeServer(storageFile = storageFile, clock = { now })

    /** Флагман: без авианосца бой запрещён правилом запуска. */
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)

    /** Дожимает орбитальную процедуру прибывшей миссии до её конца. */
    private suspend fun advanceOrbit(game: LocalAuthoritativeServer, missionId: String) {
        val arrived = game.getPlayerState().mission(missionId)
        assertNotNull(arrived)
        assertEquals(MissionStatus.ARRIVED, arrived.status)
        now = arrived.orbitEndsAt
        game.getPlayerState()
    }

    /** Двигает часы шагами, которые не режутся лимитом dt сервера. */
    private suspend fun advanceTo(game: LocalAuthoritativeServer, target: Long) {
        while (now < target) {
            now = minOf(target, now + 300_000L)
            game.getPlayerState()
        }
    }

    /** Вторая своя планета рядом: цель переброски/транспорта в тестах. */
    private fun GameStateSeedSecondHome(base: com.voidalliances.core.model.GameState) =
        base.planet("planet_helios")!!.copy(
            id = "planet_second",
            name = "Second Home",
            orbit = 4,
            garrison = emptyMap(),
            stationedFleet = emptyMap()
        )

    @Test
    fun `building level cannot exceed HQ level`() = runTest {
        val game = server()
        // Штаб 2 уровня, шахта уже 2 уровня: апгрейд до 3 запрещён правилом HQ.
        val error = assertFailsWithGameException {
            game.startUpgrade("planet_helios", slotId = 1, buildingType = BuildingType.METAL_MINE)
        }
        assertEquals(GameErrorCode.HQ_LEVEL_TOO_LOW, error.code)

        // Сам штаб можно улучшить выше 2-го уровня, что открывает апгрейды остальным постройкам.
        val hqUpgrade = game.startUpgrade("planet_helios", slotId = 0, buildingType = BuildingType.HQ)
        val upgradingHq = hqUpgrade.planet("planet_helios")!!.slot(0)!!
        now = upgradingHq.upgradeCompletesAt!!
        val upgraded = game.getPlayerState().planet("planet_helios")!!
        assertEquals(3, upgraded.hqLevel)
        // После HQ 3 уровня шахту можно улучшить до 3 уровня.
        val mineUpgrade = game.startUpgrade("planet_helios", slotId = 1, buildingType = BuildingType.METAL_MINE)
        assertTrue(mineUpgrade.planet("planet_helios")!!.slot(1)!!.isUpgrading)
    }

    @Test
    fun `captured buildings stay damaged until repaired from the planet stock`() = runTest {
        val hq = BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 5)
        val mine = BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 4, damaged = true)
        val captured = Planet(
            id = "planet_captured_outpost",
            systemId = "system_vega",
            ownerId = "player_local",
            name = "Captured Outpost",
            biome = Biome.VOLCANIC,
            orbit = 4,
            slots = listOf(hq, mine),
            resources = Resources(metal = 60_000.0, gas = 20_000.0, crystals = 2_000.0, serverTimestamp = now)
        )
        val base = GameStateSeed.newGame(now)
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + captured)
        )

        // Повреждённое здание не апгрейдится до ремонта.
        val blocked = runCatching {
            game.startUpgrade("planet_captured_outpost", slotId = 1, buildingType = BuildingType.METAL_MINE)
        }.exceptionOrNull() as? GameException
        assertEquals(GameErrorCode.BUILDING_DAMAGED, blocked?.code)

        val before = game.getPlayerState().planet("planet_captured_outpost")!!
        val repairedState = game.repairBuilding("planet_captured_outpost", slotId = 1)
        val planet = repairedState.planet("planet_captured_outpost")!!
        assertFalse(planet.slot(1)!!.damaged, "Ремонт снимает повреждение")
        assertEquals(4, planet.slot(1)!!.level, "Уровень здания сохранён")
        assertEquals(5, planet.hqLevel, "HQ захваченной планеты сохранён")
        assertTrue(planet.resources.metal < before.resources.metal, "Ремонт оплачен со склада планеты")

        val again = runCatching {
            game.repairBuilding("planet_captured_outpost", slotId = 1)
        }.exceptionOrNull() as? GameException
        assertEquals(GameErrorCode.BUILDING_NOT_DAMAGED, again?.code)
    }

    /** Захваченная колония под ремонт: HQ 5 и все здания повреждены. */
    private fun capturedColony(
        resources: Resources,
        damaged: Boolean = true
    ) = Planet(
        id = "planet_captured_outpost",
        systemId = "system_vega",
        ownerId = "player_local",
        name = "Captured Outpost",
        biome = Biome.VOLCANIC,
        orbit = 4,
        slots = listOf(
            BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 5),
            BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 4, damaged = damaged),
            BuildingSlot(slotId = 2, type = BuildingType.STORAGE, level = 3, damaged = damaged)
        ),
        resources = resources
    )

    @Test
    fun `mass repair clears every damaged building from the planet stock`() = runTest {
        val base = GameStateSeed.newGame(now)
        val colony = capturedColony(
            Resources(metal = 60_000.0, gas = 20_000.0, crystals = 2_000.0, serverTimestamp = now)
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + colony)
        )
        val before = game.getPlayerState().planet(colony.id)!!
        val cost = CaptureDamage.repairAllCost(before)

        val repairedState = game.repairAllBuildings(colony.id)
        val planet = repairedState.planet(colony.id)!!
        assertTrue(planet.slots.none { it.damaged }, "Массовый ремонт чинит все здания")
        assertEquals(5, planet.hqLevel, "HQ сохраняется")
        assertEquals(4, planet.slot(1)!!.level, "Уровень здания сохраняется")
        assertEquals(before.resources.metal - cost.metal, planet.resources.metal, 1e-6)
        assertEquals(before.resources.gas - cost.gas, planet.resources.gas, 1e-6)
        assertTrue(
            repairedState.empireEvents.any { it.planetId == colony.id }, "Массовый ремонт пишет событие колонии"
        )

        val again = runCatching { game.repairAllBuildings(colony.id) }.exceptionOrNull() as? GameException
        assertEquals(GameErrorCode.BUILDING_NOT_DAMAGED, again?.code)
    }

    @Test
    fun `mass repair refuses without enough planet stock`() = runTest {
        val base = GameStateSeed.newGame(now)
        val colony = capturedColony(
            Resources(metal = 1.0, gas = 0.0, crystals = 0.0, serverTimestamp = now)
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + colony)
        )
        val error = runCatching { game.repairAllBuildings(colony.id) }.exceptionOrNull() as? GameException
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, error?.code)
        assertTrue(
            error?.message?.contains("Captured Outpost") == true,
            "Ошибка называет планету и её остаток: ${error?.message}"
        )
        val damageLeft = game.getPlayerState().planet(colony.id)!!.slots.count { it.damaged }
        assertEquals(2, damageLeft, "Без ресурсов повреждения двух зданий остаются")
    }

    @Test
    fun `capture keeps HQ and buildings but damages them`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val upgradedHome = home.copy(
            slots = home.slots.map { if (it.type == BuildingType.HQ) it.copy(level = 4) else it }
        )
        val target = Planet(
            id = "planet_rival_fort",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Rival Fort",
            biome = Biome.BARREN,
            orbit = 6,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 5),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 4),
                BuildingSlot(slotId = 2, type = BuildingType.STORAGE, level = 3)
            ),
            garrison = mapOf(TroopType.INFANTRY to 8),
            stationedFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2),
            resources = Resources(metal = 900.0, gas = 400.0, crystals = 60.0, serverTimestamp = now)
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(
                planets = base.planets.map { if (it.id == home.id) upgradedHome else it } + target
            )
        )
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = target.id,
                missionType = MissionType.ATTACK,
                ships = mapOf(
                    ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
                    carrier to 1
                ),
                troops = mapOf(TroopType.INFANTRY to 20)
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        advanceOrbit(game, mission.missionId)

        val captured = game.getPlayerState().planet(target.id)!!
        assertEquals("player_local", captured.ownerId)
        // Захват не обнуляет HQ и уровни построек — они остаются повреждёнными.
        assertEquals(5, captured.hqLevel)
        assertEquals(4, captured.slot(1)!!.level)
        assertEquals(3, captured.slot(2)!!.level)
        assertFalse(captured.slot(0)!!.damaged, "HQ при захвате не повреждается")
        assertTrue(captured.slot(1)!!.damaged, "Шахта переходит повреждённой")
        assertTrue(captured.slot(2)!!.damaged, "Склад переходит повреждённым")
    }

    @Test
    fun `upgrade completes by UTC timer and starts producing`() = runTest {
        val game = server()
        val before = game.getPlayerState().planet("planet_helios")!!

        val started = game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        val upgrading = started.planet("planet_helios")!!.slot(7)!!
        assertEquals(0, upgrading.level)
        assertNotNull(upgrading.upgradeCompletesAt)
        assertTrue(started.planet("planet_helios")!!.resources.metal < before.resources.metal)

        // Прыгаем ровно к моменту завершения стройки.
        now = upgrading.upgradeCompletesAt!!
        val completed = game.getPlayerState().planet("planet_helios")!!.slot(7)!!
        assertEquals(1, completed.level)
        assertNull(completed.upgradeCompletesAt)
    }

    @Test
    fun `speed up spends cores and finishes immediately`() = runTest {
        val game = server()
        val shipyardSlot = game.getPlayerState().planet("planet_helios")!!.slots
            .first { it.type == BuildingType.SHIPYARD }
        game.startUpgrade("planet_helios", slotId = shipyardSlot.slotId, buildingType = BuildingType.SHIPYARD)
        val before = game.getPlayerState().player.voidCores

        val after = game.speedUpWithCores("planet_helios", slotId = shipyardSlot.slotId)
        val slot = after.planet("planet_helios")!!.slot(shipyardSlot.slotId)!!
        assertEquals(shipyardSlot.level + 1, slot.level)
        assertNull(slot.upgradeCompletesAt)
        assertTrue(after.player.voidCores < before)

        // Повторное ускорение уже нечего завершать.
        val error = assertFailsWithGameException {
            game.speedUpWithCores("planet_helios", slotId = shipyardSlot.slotId)
        }
        assertEquals(GameErrorCode.NO_BUILD_IN_PROGRESS, error.code)
    }

    @Test
    fun `cosmetic purchase uses only stellar credits and changes loadout`() = runTest {
        val game = server()
        val before = game.getPlayerState().player

        val after = game.equipCosmetic("trail_ion_blue")
        assertEquals(before.stellarCredits - 200L, after.player.stellarCredits)
        assertEquals(before.voidCores, after.player.voidCores)
        assertEquals("trail_ion_blue", after.player.cosmetics.engineTrailId)
        assertTrue("trail_ion_blue" in after.ownedCosmetics)

        // Повторная экипировка не списывает деньги второй раз.
        val again = game.equipCosmetic("trail_ion_blue")
        assertEquals(after.player.stellarCredits, again.player.stellarCredits)
    }

    @Test
    fun `fleet reserves ships and arrives on schedule`() = runTest {
        val game = server()
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)
        val before = game.getPlayerState()

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_kepler",
                missionType = MissionType.SPY,
                // [QA-12] Груз летит на транспорте: у носителя ресурсного трюма нет.
                ships = mapOf(interceptor to 1, carrier to 1, cargoShip to 1),
                troops = mapOf(TroopType.INFANTRY to 2),
                cargo = Resources(metal = 100.0, gas = 50.0)
            )
        )

        val mission = launched.fleets.single()
        assertEquals(MissionStatus.IN_TRANSIT, mission.status)
        assertTrue(mission.arrivalTime > before.serverTimestamp)

        val origin = launched.planet("planet_helios")!!
        assertEquals(3, origin.stationedFleet[interceptor])
        assertEquals(38, origin.garrison[TroopType.INFANTRY])
        assertEquals(before.planet("planet_helios")!!.resources.metal - 100.0, origin.resources.metal)

        now = mission.arrivalTime
        val arrived = game.getPlayerState().mission(mission.missionId)
        assertEquals(MissionStatus.ARRIVED, arrived?.status)
    }

    @Test
    fun `state survives JSON round trip with structured ship keys`() = runTest {
        val directory = Files.createTempDirectory("void-alliances").toFile()
        val file = File(directory, "state.json")

        val first = server(file)
        // BOMBER в сиде нет, поэтому проверяем именно восстановленную постройку.
        val bomber = ShipType(ShipClass.BOMBER, ShipTier.MK1)
        val order = first.buildShips("planet_helios", bomber, count = 1)
            .planet("planet_helios")!!.shipBuildQueue.single()
        // Корабль появляется только после таймера верфи.
        now = order.completesAt
        first.getPlayerState()

        val restored = server(file).getPlayerState()
        // Количество планет задаётся сидом (домашняя система + соседние), поэтому
        // сравниваем с сидом, а не с прежним жёстким «3».
        assertEquals(GameStateSeed.newGame(now).planets.size, restored.planets.size)
        assertEquals(1, restored.planet("planet_helios")!!.stationedFleet[bomber.blueprint])
    }


    @Test
    fun `deploy transfers fleet to own planet without return`() = runTest {
        val base = GameStateSeed.newGame(now)
        val second = base.planet("planet_helios")!!.copy(id = "planet_second", name = "Second Home", garrison = emptyMap(), stationedFleet = emptyMap())
        val game = LocalAuthoritativeServer(clock = { now }, seed = base.copy(planets = base.planets + second))
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_second",
                missionType = MissionType.DEPLOY,
                ships = mapOf(carrier to 1, cargoShip to 1),
                troops = mapOf(TroopType.INFANTRY to 2)
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        // [V62e-7a] Переброска флагмана прибывает сразу, без орбитальной процедуры.
        val arrived = game.getPlayerState()
        val target = arrived.planet("planet_second")!!
        assertEquals(1, target.stationedFleet[carrier])
        assertEquals(1, target.stationedFleet[cargoShip])
        assertEquals(2, target.garrison[TroopType.INFANTRY])
        assertTrue(arrived.fleets.isEmpty())
        val load = arrived.flagshipLoads.single { it.planetId == "planet_second" }
        assertEquals(2, load.troops[TroopType.INFANTRY])
        assertEquals(0, arrived.planet("planet_helios")!!.stationedFleet.getOrDefault(cargoShip, 0))
    }

    @Test
    fun `troop capacity is validated on launch`() = runTest {
        val game = server()
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val error = assertFailsWithGameException {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = "planet_kepler",
                    missionType = MissionType.SPY,
                    ships = mapOf(interceptor to 1),
                    troops = mapOf(TroopType.INFANTRY to 1)
                )
            )
        }
        assertEquals(GameErrorCode.TROOP_CAPACITY_EXCEEDED, error.code)
    }

    @Test
    fun `demolish building refunds half of base cost`() = runTest {
        val game = server()
        val before = game.getPlayerState().planet("planet_helios")!!
        val slot = before.slot(1)!!
        val expectedRefund = com.voidalliances.core.economy.Economy.upgradeCost(slot.type!!, (slot.level - 1).coerceAtLeast(0)) * 0.5

        val after = game.demolishBuilding("planet_helios", slotId = 1)
        val planet = after.planet("planet_helios")!!
        assertNull(planet.slot(1)!!.type)
        assertEquals(0, planet.slot(1)!!.level)
        assertTrue(planet.resources.metal >= before.resources.metal + expectedRefund.metal - 0.001)
    }

    @Test
    fun `attack without flagship is rejected`() = runTest {
        val game = server()
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)
        val error = assertFailsWithGameException {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = "planet_kepler",
                    missionType = MissionType.ATTACK,
                    ships = mapOf(cargoShip to 1),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, error.code)
        assertTrue(game.getPlayerState().fleets.isEmpty())
    }

    @Test
    fun `attack on HQ5 planet in home system captures it`() = runTest {
        val base = GameStateSeed.newGame(now)
        val target = base.planet("planet_vesta")!!.copy(
            ownerId = "npc_guard",
            systemId = "system_sol",
            slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 5))
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = base.copy(planets = base.planets.map { if (it.id == "planet_vesta") target else it }))
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_vesta",
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 20),
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        advanceOrbit(game, mission.missionId)
        val after = game.getPlayerState()
        assertEquals("player_local", after.planet("planet_vesta")!!.ownerId)
        assertTrue(after.battleReports.any { it.isPlanetCaptured })
        // Здания доступны: HQ присутствует.
        assertTrue(after.planet("planet_vesta")!!.slots.any { it.type == BuildingType.HQ })
    }

    @Test
    fun `attack on HQ3 planet captures it`() = runTest {
        val base = GameStateSeed.newGame(now)
        val target = base.planet("planet_kepler")!!.copy(
            ownerId = "npc_guard",
            slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 3))
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = base.copy(planets = base.planets.map { if (it.id == "planet_kepler") target else it }))
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_kepler",
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 20),
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        advanceOrbit(game, mission.missionId)
        val after = game.getPlayerState()
        assertEquals("player_local", after.planet("planet_kepler")!!.ownerId)
        assertTrue(after.battleReports.any { it.isPlanetCaptured })
    }

    @Test
    fun `capture in adjacent system keeps slots and adds HQ without duplicate ids`() = runTest {
        val base = GameStateSeed.newGame(now)
        val origin = base.planet("planet_helios")!!
        val target = base.planet("planet_kepler")!!.copy(
            ownerId = "npc_guard",
            slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.METAL_MINE, level = 1))
        )
        assertTrue(origin.systemId != target.systemId)
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets.map { if (it.id == target.id) target else it })
        )
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = origin.id,
                targetPlanetId = target.id,
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 20),
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        advanceOrbit(game, mission.missionId)
        val after = game.getPlayerState()
        val captured = after.planet(target.id)!!
        assertEquals("player_local", captured.ownerId)
        assertEquals(BuildingType.METAL_MINE, captured.slot(0)!!.type)
        val hq = captured.slots.single { it.type == BuildingType.HQ }
        assertEquals(1, hq.level)
        assertTrue(hq.slotId != 0)
        assertEquals(captured.slots.size, captured.slots.map { it.slotId }.distinct().size)
    }

    @Test
    fun `time scale speeds up simulation`() = runTest {
        var now = 1_700_000_000_000L
        val game = LocalAuthoritativeServer(clock = { now })
        game.timeScale = 5.0
        game.getPlayerState()
        val before = game.getPlayerState().serverTimestamp
        now += 1000L
        val after = game.getPlayerState().serverTimestamp
        assertTrue(after - before >= 4000L, "Ускорение времени должно масштабировать прошедшее время")
        assertEquals(5.0, game.timeScale)
    }

    private suspend fun assertFailsWithGameException(block: suspend () -> Unit): GameException {
        try {
            block()
        } catch (error: GameException) {
            return error
        }
        fail("Ожидалась GameException, но операция завершилась успешно")
    }

    @Test
    fun `spy mission stores intelligence report`() = runTest {
        val game = server()
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_kepler",
                missionType = MissionType.SPY,
                ships = mapOf(interceptor to 1)
            )
        )
        val mission = launched.fleets.single()
        // Разведка летит ускоренным маршрутом, а не обычные часы.
        assertTrue(mission.arrivalTime - mission.departureTime <= LocalAuthoritativeServer.SPY_MAX_TRAVEL_MS)
        now = mission.arrivalTime
        val onOrbit = game.getPlayerState()
        assertEquals(MissionStatus.ARRIVED, onOrbit.mission(mission.missionId)?.status)
        val collected = game.collectMission(mission.missionId)
        val report = collected.spyReports["planet_kepler"]
        assertNotNull(report)
        assertEquals(collected.planet("planet_kepler")!!.ownerId, report!!.ownerId)
        assertTrue(report.hqLevel >= 0)
    }

    @Test
    fun `tech lab reduces ship build time`() {
        val ship = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        assertTrue(Economy.shipBuildSeconds(ship, 1) < Economy.shipBuildSeconds(ship, 0))
    }

    @Test
    fun `volcanic biome boosts metal production`() = runTest {
        val game = server()
        val base = game.getPlayerState().planet("planet_helios")!!
        val terran = base.copy(biome = Biome.TERRAN)
        val volcanic = base.copy(biome = Biome.VOLCANIC)
        // XYLAR: TERRAN и VOLCANIC для него одинаково чужие по affinity,
        // поэтому виден чистый биомный перекос в пользу профильного металла.
        assertTrue(Economy.productionPerSecond(volcanic, Faction.XYLAR).metal > Economy.productionPerSecond(terran, Faction.XYLAR).metal)
    }

    @Test
    fun `attack unlocks when player HQ reaches capture threshold`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val upgradedHome = home.copy(
            slots = home.slots.map { if (it.type == BuildingType.HQ) it.copy(level = 4) else it }
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets.map { if (it.id == home.id) upgradedHome else it })
        )
        // Сосед под протекторатом (HQ 1), но у игрока уже HQ 4 — захват должен открыться.
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = "planet_vesta",
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 20)
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        advanceOrbit(game, mission.missionId)
        val after = game.getPlayerState()
        assertEquals("player_local", after.planet("planet_vesta")!!.ownerId)
        assertTrue(after.battleReports.any { it.isPlanetCaptured })
    }

    @Test
    fun `game clock keeps running after time acceleration`() = runTest {
        var clock = 1_700_000_000_000L
        val game = LocalAuthoritativeServer(clock = { clock })
        // Ускоряем симуляцию: serverTimestamp уходит вперёд реальных часов.
        game.timeScale = 60.0
        clock += 1_000L
        val accelerated = game.getPlayerState().serverTimestamp
        assertTrue(accelerated > clock)
        // Возвращаем 1x: время не замирает, а продолжает идти от последней метки.
        game.timeScale = 1.0
        clock += 1_000L
        val resumed = game.getPlayerState().serverTimestamp
        assertEquals(accelerated + 1_000L, resumed)
    }

    // ---------------------------------------------------------------------------------------------
    // Переброска и колонизация: флот, десант и груз не исчезают без следа
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `deploy returns the fleet home when the target planet is lost`() = runTest {
        val base = GameStateSeed.newGame(now)
        val seed = base.copy(planets = base.planets + GameStateSeedSecondHome(base))
        val game = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)
        // Домашняя планета уже имеет флот и гарнизон из сида: сравниваем прирост.
        val homeFleet = game.getPlayerState().planet("planet_helios")!!.stationedFleet
        val homeCargo = homeFleet.getOrDefault(cargoShip, 0)
        val homeInfantry = game.getPlayerState().planet("planet_helios")!!.garrison
            .getOrDefault(TroopType.INFANTRY, 0)

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_second",
                missionType = MissionType.DEPLOY,
                ships = mapOf(carrier to 1, cargoShip to 1),
                troops = mapOf(TroopType.INFANTRY to 2)
            )
        )
        val mission = launched.fleets.single()
        // Планету-цель захватил соперник, пока флот был в пути.
        val hijacked = launched.copy(
            planets = launched.planets.map { planet ->
                if (planet.id == "planet_second") planet.copy(ownerId = "player_rival") else planet
            }
        )
        now = mission.arrivalTime
        val target = LocalAuthoritativeServer(clock = { now }, seed = hijacked)
        advanceTo(target, mission.arrivalTime)

        val arrived = target.getPlayerState()
        // Корабли и десант не оседают у соперника: флот ушёл в обратный рейс.
        assertEquals(0, arrived.planet("planet_second")!!.stationedFleet.getOrDefault(cargoShip, 0))
        assertEquals(0, arrived.planet("planet_second")!!.garrison.getOrDefault(TroopType.INFANTRY, 0))
        val returning = arrived.fleets.single()
        assertEquals(MissionStatus.RETURNING, returning.status)

        advanceTo(target, returning.arrivalTime)
        val home = target.getPlayerState()
        // Флот ушёл с базы и вернулся целиком: состав совпадает с исходным.
        assertEquals(homeCargo, home.planet("planet_helios")!!.stationedFleet.getOrDefault(cargoShip, 0))
        assertEquals(homeInfantry, home.planet("planet_helios")!!.garrison.getOrDefault(TroopType.INFANTRY, 0))
        assertTrue(home.fleets.isEmpty())
    }

    @Test
    fun `colonization lands the troops and sends the whole fleet home`() = runTest {
        val game = server()
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val homeBefore = game.getPlayerState().planet("planet_helios")!!
        val homeCargo = homeBefore.stationedFleet.getOrDefault(cargoShip, 0)
        val homeInterceptor = homeBefore.stationedFleet.getOrDefault(interceptor, 0)

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_sol_horizon",
                missionType = MissionType.COLONIZE,
                ships = mapOf(carrier to 1, cargoShip to 1, interceptor to 1),
                troops = mapOf(TroopType.INFANTRY to 3),
                cargo = Resources(metal = 100.0, gas = 50.0, crystals = 10.0)
            )
        )
        val mission = launched.fleets.single()
        advanceTo(game, mission.arrivalTime)
        val orbitEnds = game.getPlayerState().mission(mission.missionId)!!.orbitEndsAt
        advanceTo(game, orbitEnds)

        val colonizedState = game.getPlayerState()
        val colonized = colonizedState.planet("planet_sol_horizon")!!
        assertEquals(launched.player.id, colonized.ownerId)
        // На колонии остаются только высаженный десант и груз.
        assertTrue(colonized.stationedFleet.isEmpty())
        assertEquals(3, colonized.garrison.getOrDefault(TroopType.INFANTRY, 0))
        assertTrue(colonized.resources.metal >= 600.0)

        // Вся эскадра, включая боевой эскорт, летит домой своим ходом.
        val returning = colonizedState.fleets.single()
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertEquals(1, returning.ships.getOrDefault(cargoShip, 0))
        assertEquals(1, returning.ships.getOrDefault(interceptor, 0))

        advanceTo(game, returning.arrivalTime)
        val homeState = game.getPlayerState()
        val home = homeState.planet("planet_helios")!!
        val hangarInterceptors = homeState.flagshipLoads
            .filter { it.planetId == "planet_helios" }
            .sumOf { it.escorts.getOrDefault(interceptor, 0) }
        // Корабли не пропали: транспорт на орбите, перехватчик вернулся на базу (в ангар флагмана или на орбиту).
        assertEquals(homeCargo, home.stationedFleet.getOrDefault(cargoShip, 0))
        assertEquals(homeInterceptor, home.stationedFleet.getOrDefault(interceptor, 0) + hangarInterceptors)
        assertTrue(homeState.fleets.isEmpty())
    }

    /**
     * Сквозной сценарий поставки: колонизация с пустым складом → транспорт
     * с грузом → разгрузка на колонии → постройка первого HQ.
     *
     * Стартовый склад не тянет HQ 1, поэтому в сид добавляются транспорты:
     * в игре их строит верфь, здесь — сетап теста, чтобы проверять доставку.
     */
    @Test
    fun `cargo delivery builds the first HQ on a fresh colony end to end`() = runTest {
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)
        val base = GameStateSeed.newGame(now)
        val frontier = Planet(
            id = "planet_frontier",
            systemId = "system_vega",
            ownerId = null,
            name = "Frontier",
            biome = Biome.BARREN,
            orbit = 4,
            resources = Resources(serverTimestamp = now)
        )
        val home = base.planet("planet_helios")!!
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(
                planets = base.planets.filterNot { it.id == home.id } + home.copy(
                    // merge, а не `+`: иначе значение по ключу заменялось, а не складывалось.
                    stationedFleet = home.stationedFleet.toMutableMap().apply { merge(cargoShip, 3, Int::plus) }
                ) + frontier
            )
        )

        // 1. Колонизация с пустым трюмом: у колонии пустой склад и нет HQ.
        // Межсистемная колонизация с десантом летит на авианосце.
        val colonization = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_frontier",
                missionType = MissionType.COLONIZE,
                ships = mapOf(carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 2),
                cargo = Resources()
            )
        )
        val colonyMission = colonization.fleets.single()
        advanceTo(game, colonyMission.arrivalTime)
        advanceTo(game, game.getPlayerState().mission(colonyMission.missionId)!!.orbitEndsAt)

        val fresh = game.getPlayerState().planet("planet_frontier")!!
        assertEquals("player_local", fresh.ownerId)
        assertEquals(0, fresh.hqLevel)
        assertEquals(0.0, fresh.resources.totalUnits, 1e-9)
        val rejected = runCatching {
            game.startUpgrade("planet_frontier", slotId = 0, buildingType = BuildingType.HQ)
        }.exceptionOrNull() as? GameException
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, rejected?.code)

        // 2. Транспорт с грузом: ровно стоимость HQ 1 на трёх транспортах.
        val cost = Economy.upgradeCost(BuildingType.HQ, 0)
        val homeBefore = game.getPlayerState().planet("planet_helios")!!.resources
        val delivery = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_frontier",
                missionType = MissionType.DEPLOY,
                ships = mapOf(cargoShip to 3),
                cargo = cost
            )
        )
        // Колонизационная эскадра уже летит домой — выбираем именно транспорт.
        val transportMission = delivery.fleets.first {
            it.missionType == MissionType.DEPLOY && it.targetPlanetId == "planet_frontier"
        }
        advanceTo(game, transportMission.arrivalTime)
        advanceTo(game, game.getPlayerState().mission(transportMission.missionId)!!.orbitEndsAt)

        val supplied = game.getPlayerState().planet("planet_frontier")!!
        assertTrue(supplied.resources.covers(cost), "Груз должен лечь на локальный склад колонии")
        assertTrue(
            game.getPlayerState().planet("planet_helios")!!.resources.metal < homeBefore.metal,
            "Стоимость груза списывается со склада планеты вылета"
        )

        // 3. Первый HQ строится на доставленные ресурсы со склада колонии.
        val after = game.startUpgrade("planet_frontier", slotId = 0, buildingType = BuildingType.HQ)
        val building = after.planet("planet_frontier")!!.slot(0)!!
        assertEquals(BuildingType.HQ, building.type)
        assertTrue(building.isUpgrading)
        advanceTo(game, building.upgradeCompletesAt!!)
        assertEquals(1, game.getPlayerState().planet("planet_frontier")!!.hqLevel)
    }

    @Test
    fun `home system planet is not captured even when the assault wins`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        // Игрок дорос до HQ 4: протекторат больше не блокирует атаку.
        val upgradedHome = home.copy(
            slots = home.slots.map { if (it.type == BuildingType.HQ) it.copy(level = 4) else it }
        )
        // Планета-столица соперника (`capitalFaction`) лежит в его родной
        // системе Sol: даже выигранный штурм не меняет её владельца.
        val target = base.planet("planet_vesta")!!.copy(
            capitalFaction = Faction.AEGIS,
            slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 5))
        )
        val seed = base.copy(
            planets = base.planets.map {
                when (it.id) {
                    home.id -> upgradedHome
                    target.id -> target
                    else -> it
                }
            }
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = target.id,
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 20)
            )
        )
        val mission = launched.fleets.single()
        advanceTo(game, mission.arrivalTime)
        val orbitEnds = game.getPlayerState().mission(mission.missionId)!!.orbitEndsAt
        advanceTo(game, orbitEnds)

        val after = game.getPlayerState()
        val planet = after.planet(target.id)!!
        val report = after.battleReports.single()
        // Штурм выигран (десант выжил), но планета родной системы не отдана.
        assertEquals(launched.player.id, report.winnerId)
        assertTrue(report.survivingAttackerTroops.isNotEmpty())
        assertTrue(report.homeSystemProtected)
        assertFalse(report.isPlanetCaptured)
        assertEquals("player_rival", planet.ownerId)
        // Столица соперника остаётся его столицей: признак не стирается.
        assertEquals(Faction.AEGIS, planet.capitalFaction)
        // Трофеи не начислены: захвата не было.
        assertTrue(report.lootedResources.totalUnits <= Resources.EPSILON)

        // Выживший флот вернулся домой, а не осел у соперника.
        val returning = after.fleets.single()
        assertEquals(MissionStatus.RETURNING, returning.status)
        advanceTo(game, returning.arrivalTime)
        val finalState = game.getPlayerState()
        assertTrue(finalState.fleets.isEmpty())
        val homeAfter = finalState.planet(home.id)!!.stationedFleet
        val hangarFighters = finalState.flagshipLoads
            .filter { it.planetId == home.id }
            .sumOf { it.escorts.getOrDefault(fighter, 0) }
        // На базе ровно вернувшиеся боевые корабли: истребители (в ангаре/на орбите) и авианосец не пропали.
        assertEquals(returning.ships.getOrDefault(fighter, 0), homeAfter.getOrDefault(fighter, 0) + hangarFighters)
        assertEquals(returning.ships.getOrDefault(carrier, 0), homeAfter.getOrDefault(carrier, 0))
    }

    @Test
    fun `colonization returns the fleet when the target is taken first`() = runTest {
        val game = server()
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)
        val homeBefore = game.getPlayerState().planet("planet_helios")!!
        val homeCargo = homeBefore.stationedFleet.getOrDefault(cargoShip, 0)
        val homeInfantry = homeBefore.garrison.getOrDefault(TroopType.INFANTRY, 0)
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_sol_horizon",
                missionType = MissionType.COLONIZE,
                ships = mapOf(carrier to 1, cargoShip to 1),
                troops = mapOf(TroopType.INFANTRY to 2),
                cargo = Resources(metal = 100.0, gas = 50.0, crystals = 10.0)
            )
        )
        val mission = launched.fleets.single()
        // Время шло, и на планету уже сел соперник.
        val hijacked = launched.copy(
            planets = launched.planets.map { planet ->
                if (planet.id == "planet_sol_horizon") planet.copy(ownerId = "player_rival") else planet
            }
        )
        now = mission.arrivalTime
        val target = LocalAuthoritativeServer(clock = { now }, seed = hijacked)
        advanceTo(target, mission.arrivalTime)
        val orbitEnds = target.getPlayerState().mission(mission.missionId)!!.orbitEndsAt
        advanceTo(target, orbitEnds)

        val arrived = target.getPlayerState()
        assertEquals(0, arrived.planet("planet_sol_horizon")!!.stationedFleet.getOrDefault(cargoShip, 0))
        assertEquals(0, arrived.planet("planet_sol_horizon")!!.garrison.getOrDefault(TroopType.INFANTRY, 0))
        val returning = arrived.fleets.single()
        assertEquals(MissionStatus.RETURNING, returning.status)

        advanceTo(target, returning.arrivalTime)
        val home = target.getPlayerState().planet("planet_helios")!!
        // Корабли и десант возвращаются домой, а не оседают на чужой планете.
        assertEquals(homeCargo, home.stationedFleet.getOrDefault(cargoShip, 0))
        assertEquals(homeInfantry, home.garrison.getOrDefault(TroopType.INFANTRY, 0))
    }

    @Test
    fun `cancelled mission returns to another own planet when the origin is lost`() = runTest {
        val base = GameStateSeed.newGame(now)
        val seed = base.copy(planets = base.planets + GameStateSeedSecondHome(base))
        val game = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_second",
                missionType = MissionType.TRANSPORT,
                ships = mapOf(carrier to 1, cargoShip to 1),
                troops = mapOf(TroopType.INFANTRY to 2),
                cargo = Resources(metal = 50.0)
            )
        )
        val mission = launched.fleets.single()
        // Домашнюю планету захватили, пока транспорт был в пути.
        val hijacked = launched.copy(
            planets = launched.planets.map { planet ->
                if (planet.id == "planet_helios") planet.copy(ownerId = "player_rival") else planet
            }
        )
        now = mission.arrivalTime
        val server = LocalAuthoritativeServer(clock = { now }, seed = hijacked)
        val cancelled = server.cancelMission(mission.missionId)

        assertEquals(0, cancelled.planet("planet_helios")!!.stationedFleet.getOrDefault(cargoShip, 0))
        val berth = cancelled.planet("planet_second")!!
        assertEquals(1, berth.stationedFleet.getOrDefault(cargoShip, 0))
        assertEquals(2, berth.garrison.getOrDefault(TroopType.INFANTRY, 0))
        assertTrue(cancelled.fleets.isEmpty())
    }

    @Test
    fun `mk3 needs a third level tech lab`() = runTest {
        val base = GameStateSeed.newGame(now)
        fun withLab(level: Int) = base.copy(
            planets = base.planets.map { planet ->
                if (planet.id != "planet_helios") planet else planet.copy(
                    slots = planet.slots.map { slot ->
                        when (slot.slotId) {
                            5 -> slot.copy(level = 3) // верфь 3 уровня
                            7 -> slot.copy(type = BuildingType.TECH_LAB, level = level)
                            else -> slot
                        }
                    }
                )
            }
        )
        val mk3 = ShipType(ShipClass.FIGHTER, ShipTier.MK3)

        // Лаборатория 2: MK3 ещё закрыт.
        val lab2 = LocalAuthoritativeServer(clock = { now }, seed = withLab(2))
        val error = assertFailsWithGameException { lab2.buildShips("planet_helios", mk3, count = 1) }
        assertEquals(GameErrorCode.SHIPYARD_LEVEL_TOO_LOW, error.code)
        // MK2 не требует «ложного» высокого уровня: хватает лаборатории 1.
        lab2.buildShips("planet_helios", ShipType(ShipClass.FIGHTER, ShipTier.MK2), count = 1)

        // Лаборатория 3: MK3 разрешён.
        val lab3 = LocalAuthoritativeServer(clock = { now }, seed = withLab(3))
        val ordered = lab3.buildShips("planet_helios", mk3, count = 1)
        assertEquals(1, ordered.planet("planet_helios")!!.shipBuildQueue.size)
    }

    @Test
    fun `space anomaly required ship classes default empty`() {
        val anomaly = SpaceAnomaly(
            id = "a1",
            systemId = "sys1",
            type = AnomalyType.ASTEROID_CACHE,
            expiresAt = now + 1000
        )
        assertTrue(anomaly.requiredShipClasses.isEmpty())
        assertEquals(1, anomaly.riskLevel)
        assertEquals(1, anomaly.stages)
    }

    @Test
    fun `flagship build respects empire colony limit`() = runTest {
        val base = GameStateSeed.newGame(now)
        val helios = base.planet("planet_helios")!!.copy(
            resources = Resources(metal = 50_000.0, gas = 50_000.0, crystals = 50_000.0),
            stationedFleet = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1),
        )
        val server = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets.map { if (it.id == helios.id) helios else it }),
        )
        // При 1 колонии и 1 уже имеющемся флагмане второй флагман блокируется.
        val err = assertFailsWithGameException {
            server.buildShips("planet_helios", ShipType(ShipClass.CARRIER, ShipTier.MK1), count = 1)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, err.code)
        assertTrue(err.message!!.contains("лимит флагманов", ignoreCase = true))
    }

    @Test
    fun `launch cancel and deploy write empire events`() = runTest {
        val clockNow = now
        val base = GameStateSeed.newGame(clockNow)
        val ownPlanets = base.planets.filter { it.ownerId == base.player.id }
        val helios = ownPlanets.first().copy(
            stationedFleet = mapOf(ShipType(ShipClass.CARGO, ShipTier.MK1) to 1),
            resources = Resources(metal = 1000.0, gas = 1000.0, crystals = 1000.0),
        )
        val target = base.planets.first { it.ownerId == null }
        val server = LocalAuthoritativeServer(
            clock = { clockNow },
            seed = base.copy(planets = base.planets.map { if (it.id == helios.id) helios else it }),
        )
        val launched = server.launchFleet(
            LaunchFleetRequest(
                originPlanetId = helios.id,
                targetPlanetId = target.id,
                missionType = MissionType.TRANSPORT,
                ships = mapOf(ShipType(ShipClass.CARGO, ShipTier.MK1) to 1),
            )
        )
        assertTrue(launched.empireEvents.any { it.kind == EmpireEventKind.FLEET_LAUNCHED })
        val missionId = launched.fleets.last().missionId
        val cancelled = server.cancelMission(missionId)
        assertTrue(cancelled.empireEvents.any { it.kind == EmpireEventKind.MISSION_CANCELLED })
    }

    @Test
    fun `empty cargo transfer from non-home colony stays at destination and is not combat fleet`() = runTest {
        var clockNow = now
        val base = GameStateSeed.newGame(clockNow)
        val home = base.planets.first { it.ownerId == base.player.id }
        val colony = base.planets.first { it.ownerId == null && it.systemId == home.systemId }
        val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)

        val seeded = base.copy(
            planets = base.planets.map { planet ->
                when (planet.id) {
                    home.id -> planet.copy(stationedFleet = emptyMap())
                    colony.id -> planet.copy(
                        ownerId = base.player.id,
                        stationedFleet = mapOf(cargoShip to 1),
                        resources = Resources(),
                    )
                    else -> planet
                }
            }
        )
        val server = LocalAuthoritativeServer(clock = { clockNow }, seed = seeded)

        // Перегон порожняком (0 ресурсов) с не-домашней колонии на домашнюю планету.
        val launched = server.launchFleet(
            LaunchFleetRequest(
                originPlanetId = colony.id,
                targetPlanetId = home.id,
                missionType = MissionType.TRANSPORT,
                ships = mapOf(cargoShip to 1),
                cargo = Resources(),
            )
        )
        val mission = launched.fleets.single { it.missionType == MissionType.TRANSPORT }
        assertEquals(colony.id, mission.originPlanetId)
        assertEquals(home.id, mission.targetPlanetId)
        assertEquals(0.0, mission.cargo.totalUnits, 1e-6)
        assertNull(launched.planet(colony.id)!!.stationedFleet[cargoShip])

        // Дожидаемся прибытия и завершаем орбитальную разгрузку.
        clockNow = mission.arrivalTime
        val arrived = server.getPlayerState()
        assertEquals(MissionStatus.ARRIVED, arrived.mission(mission.missionId)!!.status)
        val afterArrival = server.collectMission(mission.missionId)

        // Миссия завершена без автовозврата; транспорт остался на планете назначения.
        assertTrue(afterArrival.fleets.none { it.missionId == mission.missionId })
        val destination = afterArrival.planet(home.id)!!
        assertEquals(1, destination.stationedFleet[cargoShip])
        assertNull(afterArrival.planet(colony.id)!!.stationedFleet[cargoShip])

        // Транспорт не считается боевым флотом/патрулём.
        assertTrue(com.voidalliances.core.fleet.FleetLoadout.combatShips(destination.stationedFleet).isEmpty())
    }

    @Test
    fun `cannot attack or spy own second colony`() = runTest {
        val base = GameStateSeed.newGame(now)
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val home = base.planet("planet_helios")!!
        val secondColony = base.planet("planet_sol_umbra")!!.copy(ownerId = base.player.id)
        val seeded = base.copy(
            planets = base.planets.map { planet ->
                when (planet.id) {
                    home.id -> home.copy(
                        stationedFleet = mapOf(
                            carrier to 1,
                            interceptor to 2,
                            ShipType(ShipClass.CARGO, ShipTier.MK1) to 1,
                        ),
                    )
                    secondColony.id -> secondColony
                    else -> planet
                }
            }
        )
        val server = LocalAuthoritativeServer(clock = { now }, seed = seeded)

        val attackErr = assertFailsWithGameException {
            server.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = home.id,
                    targetPlanetId = secondColony.id,
                    missionType = MissionType.ATTACK,
                    ships = mapOf(carrier to 1, interceptor to 1),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, attackErr.code)

        val spyErr = assertFailsWithGameException {
            server.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = home.id,
                    targetPlanetId = secondColony.id,
                    missionType = MissionType.SPY,
                    ships = mapOf(interceptor to 1),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, spyErr.code)

        // Переброска и транспорт на вторую свою колонию разрешены.
        val deployed = server.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = secondColony.id,
                missionType = MissionType.DEPLOY,
                ships = mapOf(interceptor to 1),
            )
        )
        assertTrue(deployed.fleets.any { it.missionType == MissionType.DEPLOY && it.targetPlanetId == secondColony.id })

        val transported = server.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = secondColony.id,
                missionType = MissionType.TRANSPORT,
                ships = mapOf(ShipType(ShipClass.CARGO, ShipTier.MK1) to 1),
            )
        )
        assertTrue(transported.fleets.any { it.missionType == MissionType.TRANSPORT && it.targetPlanetId == secondColony.id })
    }

    @Test
    fun `anomaly raid loot matches across storage report and log and fleet return has no duplicate prefix`() = runTest {
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val base = server().getPlayerState()
        val home = base.planet("planet_helios")!!
        val anomaly = SpaceAnomaly(
            id = "anom_v63e_loot",
            systemId = home.systemId,
            type = AnomalyType.PIRATE_AMBUSH,
            expiresAt = now + 60 * 60_000L,
            riskLevel = 1,
            stages = 1,
            guardFleet = mapOf(interceptor to 1),
            rewardResources = Resources(metal = 1800.0, gas = 800.0, crystals = 180.0),
            guaranteedVoidCores = 15L,
            guardFaction = Faction.PIRATES
        )
        val veteranBase = com.voidalliances.core.fleet.FlagshipVeterancy.award(
            state = base.copy(
                anomalies = listOf(anomaly),
                planets = base.planets.map { planet ->
                    if (planet.id == home.id) {
                        planet.copy(
                            stationedFleet = mapOf(
                                carrier to 1,
                                interceptor to 6,
                                fighter to 4
                            )
                        )
                    } else {
                        planet
                    }
                }
            ),
            planetId = home.id,
            ships = mapOf(carrier to 1),
            xp = base.balanceConfig.flagshipVeteran.rank2Xp,
            rules = base.balanceConfig.flagshipVeteran
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = veteranBase)
        val beforeHome = game.getPlayerState().planet(home.id)!!
        val beforeVc = game.getPlayerState().player.voidCores

        val launched = game.raidAnomaly(
            com.voidalliances.core.net.RaidAnomalyRequest(
                originPlanetId = home.id,
                anomalyId = anomaly.id,
                ships = mapOf(carrier to 1, interceptor to 6, fighter to 4)
            )
        )
        val mission = launched.fleets.single()
        advanceTo(game, mission.arrivalTime)
        val orbitEnds = game.getPlayerState().mission(mission.missionId)!!.orbitEndsAt
        advanceTo(game, orbitEnds)

        val afterBattle = game.getPlayerState()
        val report = afterBattle.battleReports.last { it.planetId == anomaly.id }
        assertEquals(afterBattle.player.id, report.winnerId)
        val expectedLoot = com.voidalliances.core.fleet.FlagshipVeterancy.lootResources(
            anomaly.rewardResources,
            com.voidalliances.core.fleet.FlagshipVeterancy.lootMultiplier(
                veteranBase,
                home.id,
                mapOf(carrier to 1),
                veteranBase.balanceConfig.flagshipVeteran
            )
        )
        assertTrue(expectedLoot.metal > anomaly.rewardResources.metal, "Veteran rank should boost loot")
        assertEquals(expectedLoot.metal, report.lootedResources.metal, 1e-3)
        assertEquals(expectedLoot.gas, report.lootedResources.gas, 1e-3)
        assertEquals(expectedLoot.crystals, report.lootedResources.crystals, 1e-3)
        assertEquals(15L, report.rewardVoidCores)

        val afterHome = afterBattle.planet(home.id)!!
        val elapsedToBattleSec = ((afterHome.resources.serverTimestamp - beforeHome.resources.serverTimestamp) / 1000.0).coerceAtLeast(0.0)
        val prodPerSec = Economy.productionPerSecond(beforeHome, afterBattle.player.faction, afterBattle.balanceConfig, afterBattle.techTree)
        // [V70c] Сразу после боя MTL/GAS/CRY ещё НЕ на складе, а летят домой в трюме; VC начислены сразу.
        assertEquals(0.0, (afterHome.resources.metal - beforeHome.resources.metal) - prodPerSec.metal * elapsedToBattleSec, 1.0)
        assertEquals(0.0, (afterHome.resources.gas - beforeHome.resources.gas) - prodPerSec.gas * elapsedToBattleSec, 1.0)
        assertEquals(0.0, (afterHome.resources.crystals - beforeHome.resources.crystals) - prodPerSec.crystals * elapsedToBattleSec, 1.0)
        assertEquals(15L, afterBattle.player.voidCores - beforeVc)

        val returning = afterBattle.fleets.single()
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertEquals(expectedLoot.metal, returning.cargo.metal, 1e-3)
        assertEquals(expectedLoot.gas, returning.cargo.gas, 1e-3)
        assertEquals(expectedLoot.crystals, returning.cargo.crystals, 1e-3)

        val raidEvent = afterBattle.empireEvents.last { it.kind == EmpireEventKind.ANOMALY_RAIDED }
        assertTrue(raidEvent.detail.contains("НА БОРТУ"), raidEvent.detail)
        assertTrue(raidEvent.detail.contains("+${expectedLoot.metal.toLong()} MTL"), raidEvent.detail)
        assertTrue(raidEvent.detail.contains("+${expectedLoot.gas.toLong()} GAS"), raidEvent.detail)
        assertTrue(raidEvent.detail.contains("+${expectedLoot.crystals.toLong()} CRY"), raidEvent.detail)
        assertTrue(raidEvent.detail.contains("+15 VC"), raidEvent.detail)

        advanceTo(game, returning.arrivalTime)
        val afterReturn = game.getPlayerState()
        val landedHome = afterReturn.planet(home.id)!!
        val elapsedToReturnSec = ((landedHome.resources.serverTimestamp - beforeHome.resources.serverTimestamp) / 1000.0).coerceAtLeast(0.0)
        assertEquals(expectedLoot.metal, (landedHome.resources.metal - beforeHome.resources.metal) - prodPerSec.metal * elapsedToReturnSec, 1.0)
        assertEquals(expectedLoot.gas, (landedHome.resources.gas - beforeHome.resources.gas) - prodPerSec.gas * elapsedToReturnSec, 1.0)
        assertEquals(expectedLoot.crystals, (landedHome.resources.crystals - beforeHome.resources.crystals) - prodPerSec.crystals * elapsedToReturnSec, 1.0)
        assertEquals(15L, afterReturn.player.voidCores - beforeVc)

        val returnEvent = afterReturn.empireEvents.last { it.kind == EmpireEventKind.FLEET_RETURNED }
        assertEquals("ФЛОТ ВЕРНУЛСЯ · HELIOS PRIME", returnEvent.title)
        assertFalse(returnEvent.detail.contains("HELIOS PRIME", ignoreCase = true), returnEvent.detail)
        assertTrue(returnEvent.detail.contains("×"), returnEvent.detail)
        assertTrue(returnEvent.detail.contains("ТРОФЕИ ВЫГРУЖЕНЫ"), returnEvent.detail)
        assertTrue(returnEvent.detail.contains("+${expectedLoot.metal.toLong()} MTL"), returnEvent.detail)
    }

    @Test
    fun `peaceful anomaly launch logs RAZVEDKA instead of ATAKA and matches completion entry`() = runTest {
        val base = server().getPlayerState()
        val home = base.planet("planet_helios")!!
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val peacefulAnomaly = SpaceAnomaly(
            id = "anom_peaceful_log_v63g",
            systemId = home.systemId,
            type = AnomalyType.ASTEROID_CACHE,
            expiresAt = now + 60 * 60_000L,
            riskLevel = 1,
            stages = 1,
            guardFleet = emptyMap(),
            rewardResources = Resources(metal = 600.0, gas = 300.0, crystals = 90.0),
            guaranteedVoidCores = 5L,
            guardFaction = Faction.PIRATES
        )
        assertTrue(peacefulAnomaly.isPeaceful)
        val seeded = base.copy(
            anomalies = listOf(peacefulAnomaly),
            planets = base.planets.map { planet ->
                if (planet.id == home.id) {
                    planet.copy(stationedFleet = mapOf(interceptor to 2))
                } else {
                    planet
                }
            }
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = seeded)

        val launched = game.raidAnomaly(
            com.voidalliances.core.net.RaidAnomalyRequest(
                originPlanetId = home.id,
                anomalyId = peacefulAnomaly.id,
                ships = mapOf(interceptor to 2)
            )
        )
        val expectedTitle = "РАЗВЕДКА: ${peacefulAnomaly.type.displayName.uppercase()}"
        val launchEvent = launched.empireEvents.last { it.kind == EmpireEventKind.FLEET_LAUNCHED }
        assertEquals(expectedTitle, launchEvent.title)
        assertFalse(launchEvent.title.startsWith("АТАКА"), launchEvent.title)

        val mission = launched.fleets.single()
        advanceTo(game, mission.arrivalTime)
        val orbitEnds = game.getPlayerState().mission(mission.missionId)!!.orbitEndsAt
        advanceTo(game, orbitEnds)

        val completed = game.getPlayerState()
        val scoutEvent = completed.empireEvents.last { it.kind == EmpireEventKind.ANOMALY_SCOUTED }
        assertEquals(expectedTitle, scoutEvent.title)
    }

    @Test
    fun `qa midgame preset sets home HQ to level 4 and adds 3 consecutive ship built records`() = runTest {
        val base = server().getPlayerState()
        val home = base.planet("planet_helios")!!
        val game = LocalAuthoritativeServer(clock = { now }, seed = base)

        val updated = game.adminApplyQaMidgamePreset(home.id)
        val updatedHome = updated.planet(home.id)!!
        assertTrue(updatedHome.hqLevel >= 4, "Home HQ should be >= 4, got ${updatedHome.hqLevel}")

        val shipBuiltIndices = updated.empireEvents.mapIndexedNotNull { idx, evt ->
            if (evt.kind == EmpireEventKind.SHIP_BUILT && evt.planetId == updatedHome.id) idx else null
        }.takeLast(3)
        assertEquals(3, shipBuiltIndices.size)
        assertEquals(listOf(shipBuiltIndices[0], shipBuiltIndices[0] + 1, shipBuiltIndices[0] + 2), shipBuiltIndices)
        val tail = shipBuiltIndices.map { updated.empireEvents[it] }
        assertTrue(tail.all { it.title == tail.first().title })
        assertTrue(tail.all { it.detail.endsWith("ШТ.") })
    }

    @Test
    fun `idle resource ticks throttle disk persist while mutations and completions persist immediately`() = runTest {
        val saveFile = Files.createTempFile("void_v67d_persist", ".json").toFile()
        saveFile.delete()
        try {
            val game = server(storageFile = saveFile)
            assertTrue(saveFile.exists(), "Initial seed must be persisted")
            // First tick bootstraps initial NPC contracts/tech board (significant change -> persisted).
            now += 1_000L
            game.getPlayerState()
            val baselineJson = saveFile.readText()

            // No-op read at same timestamp does not rewrite disk.
            game.getPlayerState()
            assertEquals(baselineJson, saveFile.readText(), "No-op getPlayerState must not rewrite JSON")

            // Pure resource tick (< 15s) updates in-memory state but throttles disk write.
            now += 2_000L
            val ticked = game.getPlayerState()
            assertEquals(now, ticked.serverTimestamp)
            assertEquals(baselineJson, saveFile.readText(), "Pure resource tick < 15s must not rewrite JSON")

            // Explicit flushPersist() flushes deferred resource tick immediately (onPause/onStop path).
            game.flushPersist()
            val afterFlushJson = saveFile.readText()
            assertTrue(afterFlushJson.contains("\"serverTimestamp\": $now"), "flushPersist must write latest timestamp")

            // Pure resource tick >= 15s persists automatically.
            now += LocalAuthoritativeServer.RESOURCE_TICK_PERSIST_INTERVAL_MS
            game.getPlayerState()
            val afterThrottleJson = saveFile.readText()
            assertTrue(afterThrottleJson.contains("\"serverTimestamp\": $now"), "Tick >= 15s must persist automatically")

            // Real player mutation (startUpgrade) persists immediately even 1s after last persist.
            now += 1_000L
            val upgraded = game.startUpgrade("planet_helios", slotId = 0, buildingType = BuildingType.HQ)
            val completeAt = upgraded.planet("planet_helios")!!.slot(0)!!.upgradeCompletesAt!!
            val afterMutationJson = saveFile.readText()
            assertTrue(afterMutationJson.contains("\"upgradeCompletesAt\": $completeAt"), "Player mutation must persist immediately")

            // Building completion on getPlayerState() persists immediately even if < 15s since last persist.
            now = completeAt
            val completed = game.getPlayerState()
            assertEquals(3, completed.planet("planet_helios")!!.hqLevel)
            val afterCompleteJson = saveFile.readText()
            assertTrue(afterCompleteJson.contains("\"serverTimestamp\": $completeAt"), "Significant tick completion must persist immediately")
        } finally {
            saveFile.delete()
        }
    }
}

