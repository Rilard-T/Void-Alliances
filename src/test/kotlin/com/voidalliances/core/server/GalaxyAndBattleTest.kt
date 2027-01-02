package com.voidalliances.core.server

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Тесты модуля 2.5: связка сервера и боевого движка, очереди производства,
 * протекторат новичков и PvE-аномалии. Чистый JUnit4, без Robolectric.
 */
class GalaxyAndBattleTest {

    private var now: Long = 1_700_000_000_000L

    private fun server() = LocalAuthoritativeServer(clock = { now })

    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)

    // ---------------------------------------------------------------------------------------------
    // а) Полный цикл ATTACK: бой -> отчёт -> захват планеты
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `attack mission resolves battle saves report and captures planet`() = runTest {
        val game = server()

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_kepler",
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 10),
                cargo = Resources(metal = 100.0)
            )
        )
        val mission = launched.fleets.single()
        assertEquals(MissionStatus.IN_TRANSIT, mission.status)

        // Прыгаем к моменту прибытия: флот выходит на орбиту, а бой сервер
        // проводит по завершении орбитальной процедуры.
        now = mission.arrivalTime
        val onOrbit = game.getPlayerState()
        assertEquals(MissionStatus.ARRIVED, onOrbit.mission(mission.missionId)?.status)
        assertTrue(onOrbit.mission(mission.missionId)!!.orbitEndsAt > mission.arrivalTime)
        val after = advanceOrbit(game, mission.missionId)

        val report = after.battleReports.single()
        assertEquals("planet_kepler", report.planetId)
        assertEquals("player_local", report.attackerPlayerId)
        assertTrue(report.isPlanetCaptured, "Пустая нейтральная планета должна быть захвачена десантом")
        assertTrue(report.events.isNotEmpty(), "Реплей должен содержать события")
        // Орбитальной обороны у нейтральной планеты нет — космическая фаза без раундов.
        assertEquals(0, report.spaceRounds)

        // Владелец сменился, отчёт лёг в GameState, реплей собирается из отчёта.
        assertEquals("player_local", after.planet("planet_kepler")!!.ownerId)
        assertNotNull(after.replayFor(report.battleId))
        assertTrue(after.replayFor(report.battleId)!!.durationMs > 0L)

        // Трофеи (30%) ушли с захваченной планеты на планету-источник,
        // а привезённый десантом груз (100 металла) выгружен на захваченной планете.
        val captured = after.planet("planet_kepler")!!
        assertTrue(abs(captured.resources.metal - (400.0 * 0.7 + 100.0)) < 1e-6)
        assertTrue(report.lootedResources.metal > 0.0)

        // Миссия завершена: флот остался на захваченной планете, а не «завис» в полёте.
        assertNull(after.mission(mission.missionId))
        assertTrue(after.planet("planet_kepler")!!.stationedFleet.containsKey(fighter.blueprint))

        // Отчёт с sealed-событиями и структурными ключами переживает JSON.
        val encoded = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(after)
        val restored = LocalAuthoritativeServer.DEFAULT_JSON.decodeFromString<GameState>(encoded)
        assertEquals(report, restored.battleReports.single())
    }

    @Test
    fun `orbit victory without landing sends surviving fleet home`() = runTest {
        // Флот без десанта побеждает на орбите, но планету не захватывает:
        // выжившие обязаны уйти домой отдельной миссией RETURNING.
        val base = GameStateSeed.newGame(now)
        val guardedTarget = Planet(
            id = "planet_npc_guard",
            systemId = "system_kepler",
            ownerId = "npc_guard",
            name = "Guard Post",
            biome = Biome.DESERT,
            orbit = 4,
            stationedFleet = mapOf(fighter to 1)
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + guardedTarget)
        )

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_npc_guard",
                missionType = MissionType.ATTACK,
                ships = mapOf(fighter to 2, carrier to 1)
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        // На орбите флот ещё работает: бой считается по окончании процедуры.
        assertEquals(MissionStatus.ARRIVED, game.getPlayerState().mission(mission.missionId)?.status)
        val after = advanceOrbit(game, mission.missionId)

        val report = after.battleReports.single()
        assertTrue(!report.isPlanetCaptured)
        // Планета осталась за NPC.
        assertEquals("npc_guard", after.planet("planet_npc_guard")!!.ownerId)

        val returning = after.mission(mission.missionId)
        assertNotNull(returning)
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertTrue(returning.arrivalTime > mission.arrivalTime)
        assertEquals(report.survivingAttackerShips, returning.ships)

        // Дома выжившие снова на базе (эскорт вернулся в ангар флагмана).
        now = returning.arrivalTime
        val home = game.getPlayerState()
        assertTrue(home.fleets.none { it.missionId == mission.missionId })
        val homeFightersOnOrbit = home.planet("planet_helios")!!.stationedFleet[fighter] ?: 0
        val homeFightersInHangar = home.flagshipLoads
            .filter { it.planetId == "planet_helios" }
            .sumOf { it.escorts[fighter] ?: 0 }
        assertEquals(2, homeFightersOnOrbit + homeFightersInHangar)
        assertEquals(2, homeFightersInHangar)
    }

    // ---------------------------------------------------------------------------------------------
    // б) Очередь постройки кораблей по таймеру
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `ship build queue completes by timer and can be sped up with cores`() = runTest {
        val game = server()
        val before = game.getPlayerState().planet("planet_helios")!!
        val shipsBefore = before.stationedFleet[interceptor] ?: 0

        val started = game.buildShips("planet_helios", interceptor, count = 2)
        val planet = started.planet("planet_helios")!!
        val order = planet.shipBuildQueue.single()
        assertEquals(2, order.remainingCount)
        assertEquals(interceptor.blueprint, order.shipType)
        // Ресурсы списаны сразу, а корабли ещё не появились.
        assertTrue(planet.resources.metal < before.resources.metal)
        assertEquals(shipsBefore, planet.stationedFleet[interceptor] ?: 0)

        // За секунду до таймера флот не меняется.
        now = order.completesAt - 1
        assertEquals(
            shipsBefore,
            game.getPlayerState().planet("planet_helios")!!.stationedFleet[interceptor] ?: 0
        )

        // В момент completesAt появляются оба корабля, очередь очищается.
        now = order.completesAt
        val completed = game.getPlayerState().planet("planet_helios")!!
        assertTrue(completed.shipBuildQueue.isEmpty())
        assertEquals(shipsBefore + 2, completed.stationedFleet[interceptor])

        // Ускорение за voidCores завершает заказ мгновенно (> 60 сек стоит VC).
        val coresBefore = game.getPlayerState().player.voidCores
        val bomber = ShipType(ShipClass.BOMBER, ShipTier.MK1)
        val bombersBefore = afterSpeedUpBombersBefore(game.getPlayerState().planet("planet_helios")!!, bomber)
        val queued = game.buildShips("planet_helios", bomber, count = 2)
            .planet("planet_helios")!!.shipBuildQueue.single()
        val spedUp = game.speedUpShipBuild("planet_helios", queued.orderId)
        val afterSpeedUp = spedUp.planet("planet_helios")!!
        assertTrue(afterSpeedUp.shipBuildQueue.isEmpty())
        assertEquals(bombersBefore + 2, afterSpeedUp.stationedFleet[bomber])
        assertTrue(spedUp.player.voidCores < coresBefore)
    }

    private fun afterSpeedUpBombersBefore(
        planet: Planet,
        ship: ShipType
    ): Int = planet.stationedFleet[ship] ?: 0

    // ---------------------------------------------------------------------------------------------
    // в) Протекторат новичков и успешный рейд на PvE-аномалию
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `pvp attack blocked under protectorate while pve anomaly raid succeeds`() = runTest {
        val game = server()

        val error = assertFailsWithGameException {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = "planet_vesta",
                    missionType = MissionType.ATTACK,
                    ships = mapOf(interceptor to 2)
                )
            )
        }
        assertEquals(GameErrorCode.PROTECTORATE_ACTIVE, error.code)
        assertTrue(game.getPlayerState().fleets.isEmpty(), "Отклонённая атака не должна создавать миссию")

        // Протекторат не мешает PvE: аномалию можно фармить новичку.
        val coresBefore = game.getPlayerState().player.voidCores
        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = "planet_helios",
                anomalyId = "anomaly_cache",
                ships = mapOf(interceptor to 2)
            )
        )
        val mission = launched.fleets.single()
        assertEquals("anomaly_cache", mission.targetAnomalyId)

        now = mission.arrivalTime
        val after = advanceOrbit(game, mission.missionId)

        // Аномалия одноразовая и исчезает после успешного рейда.
        assertTrue(after.anomalies.none { it.id == "anomaly_cache" })
        assertTrue(after.player.voidCores > coresBefore)
        // Мирный сигнал (без охраны) не порождает боевой отчёт.
        assertEquals(0, after.battleReports.size)

        // Флот не «исчезает»: выжившие летят домой отдельной обратной миссией.
        val returning = after.fleets.single { it.missionId == mission.missionId }
        assertEquals(MissionStatus.RETURNING, returning.status)

        now = returning.arrivalTime
        val home = game.getPlayerState()
        assertTrue(home.fleets.none { it.missionId == mission.missionId })
        assertEquals(4, home.planet("planet_helios")!!.stationedFleet[interceptor])
        // Гарнизон вернулся с рейда.
        assertEquals(40, home.planet("planet_helios")!!.garrison[TroopType.INFANTRY])
    }

    @Test
    fun `travel time follows system coordinates and slowest ship`() {
        val sol = StarSystem(id = "system_sol", name = "Sol", x = 0.0, y = 0.0)
        val kepler = StarSystem(id = "system_kepler", name = "Kepler", x = 3.0, y = 4.0)

        // Разные системы: евклидова дистанция 5 units.
        assertEquals(5.0, Economy.distanceUnits(sol, 2, kepler, 3), 1e-9)
        // Одна система: разница орбит * шаг, но не меньше минимума.
        assertEquals(
            Economy.MIN_DISTANCE_UNITS,
            Economy.distanceUnits(sol, 1, sol, 2),
            1e-9
        )
        assertEquals(6.0, Economy.distanceUnits(sol, 1, sol, 4), 1e-9)

        // Время полёта ограничено самым медленным кораблём флота.
        // На коротком участке перехватчик упирается в минимум 25 с, а транспорт на длинном маршруте летит дольше.
        val mixed = Economy.travelSeconds(31.0, mapOf(interceptor to 1, cargoShip to 1), Faction.AEGIS)
        val fastOnly = Economy.travelSeconds(10.0, mapOf(interceptor to 1), Faction.AEGIS)
        assertTrue(mixed > Economy.travelSeconds(31.0, mapOf(interceptor to 1), Faction.AEGIS), "Транспорт медленнее перехватчика и задаёт время полёта")

        assertEquals(Economy.MIN_TRAVEL_SECONDS, fastOnly)
        assertTrue(mixed >= Economy.MIN_TRAVEL_SECONDS)
        val anomaly = Economy.anomalyTravelSeconds(5.0, mapOf(interceptor to 1), Faction.AEGIS)
        assertTrue(
            anomaly in Economy.MIN_TRAVEL_SECONDS..Economy.MAX_ANOMALY_TRAVEL_SECONDS,
            "Полёт на аномалию должен длиться ${Economy.MIN_TRAVEL_SECONDS}–${Economy.MAX_ANOMALY_TRAVEL_SECONDS} с, а не $anomaly"
        )
    }

    // ---------------------------------------------------------------------------------------------
    // г) Очередь казарм: постройка десанта по таймеру
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `troop build queue completes by timer`() = runTest {
        val game = server()
        val before = game.getPlayerState().planet("planet_helios")!!
        val troopsBefore = before.garrison[TroopType.INFANTRY] ?: 0

        val started = game.buildTroops("planet_helios", TroopType.INFANTRY, count = 5)
        val planet = started.planet("planet_helios")!!
        val order = planet.troopBuildQueue.single()
        assertEquals(5, order.remainingCount)
        assertEquals(TroopType.INFANTRY, order.troopType)
        assertTrue(planet.resources.metal < before.resources.metal)
        assertEquals(troopsBefore, planet.garrison[TroopType.INFANTRY] ?: 0)

        now = order.completesAt - 1
        assertEquals(
            troopsBefore,
            game.getPlayerState().planet("planet_helios")!!.garrison[TroopType.INFANTRY] ?: 0
        )

        now = order.completesAt
        val completed = game.getPlayerState().planet("planet_helios")!!
        assertTrue(completed.troopBuildQueue.isEmpty())
        assertEquals(troopsBefore + 5, completed.garrison[TroopType.INFANTRY])
    }

    // ---------------------------------------------------------------------------------------------
    // д) Миссия TRANSPORT: списание/зачисление ресурсов и возврат транспортов
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `transport mission transfers resources and returns ships`() = runTest {
        val base = GameStateSeed.newGame(now)
        val second = Planet(
            id = "planet_second",
            systemId = "system_sol",
            ownerId = base.player.id,
            name = "Second Base",
            biome = Biome.TERRAN,
            orbit = 4,
            resources = Resources(metal = 100.0, gas = 50.0, crystals = 10.0, serverTimestamp = now),
            slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1))
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = base.copy(planets = base.planets + second))
        val originBefore = game.getPlayerState().planet("planet_helios")!!
        val cargo = Resources(metal = 500.0, gas = 200.0, crystals = 50.0)

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_second",
                missionType = MissionType.TRANSPORT,
                ships = mapOf(cargoShip to 1),
                cargo = cargo
            )
        )
        val mission = launched.fleets.single()
        val originAfterLaunch = launched.planet("planet_helios")!!
        assertTrue(originAfterLaunch.resources.metal < originBefore.resources.metal)
        assertEquals(0, originAfterLaunch.stationedFleet[cargoShip] ?: 0)

        now = mission.arrivalTime
        val arrived = game.getPlayerState()
        val missionArrived = arrived.mission(mission.missionId)
        assertNotNull(missionArrived)
        assertEquals(MissionStatus.ARRIVED, missionArrived.status)

        // Плашка ускоряет процедуру: груз выгружен, транспорт остаётся на планете назначения.
        val collected = game.collectMission(mission.missionId)
        val target = collected.planet("planet_second")!!
        assertTrue(target.resources.metal >= cargo.metal)
        assertEquals(1, target.stationedFleet[cargoShip])
        assertEquals(0, collected.planet("planet_helios")!!.stationedFleet[cargoShip] ?: 0)
        assertNull(collected.mission(mission.missionId))
    }

    // ---------------------------------------------------------------------------------------------
    // е) Колонизация нейтральной планеты транспортом
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `transport colonizes neutral planet without a free HQ`() = runTest {
        val base = GameStateSeed.newGame(now)
        val neutral = Planet(
            id = "planet_neutral",
            systemId = "system_kepler",
            ownerId = null,
            name = "Neutral Outpost",
            biome = Biome.ICE,
            orbit = 3,
            resources = Resources(metal = 100.0, gas = 50.0, crystals = 10.0, serverTimestamp = now)
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + neutral)
        )

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_neutral",
                missionType = MissionType.COLONIZE,
                ships = mapOf(carrier to 1, cargoShip to 1),
                cargo = Resources(metal = 50.0)
            )
        )
        val mission = launched.fleets.single()
        assertTrue(mission.arrivalTime > now)
        now = mission.arrivalTime
        val arrived = advanceOrbit(game, mission.missionId)
        val planet = arrived.planet("planet_neutral")!!
        assertEquals("player_local", planet.ownerId)
        // Бесплатного штаба нет: склад колонии пуст, поэтому первый HQ
        // строится только после доставки ресурсов транспортом.
        assertEquals(0, planet.hqLevel)
        // На складе только высаженный груз (нейтральные 100 + привезённые 50):
        // бесплатного штаба и бесплатных ресурсов нет.
        assertEquals(150.0, planet.resources.metal, 1e-9)
        assertTrue(planet.slots.any { it.slotId == 0 && it.type == null }, "Сетка слотов должна быть готова")
    }

    @Test
    fun `anomaly exploration completes by timer and grants reward without desync`() = runTest {
        val game = server()
        val coresBefore = game.getPlayerState().player.voidCores
        val metalBefore = game.getPlayerState().planet("planet_helios")!!.resources.metal

        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = "planet_helios",
                anomalyId = "anomaly_cache",
                ships = mapOf(interceptor to 2)
            )
        )
        val mission = launched.fleets.single()

        // До прибытия награды нет.
        now = mission.arrivalTime - 1
        val inFlight = game.getPlayerState()
        assertEquals(coresBefore, inFlight.player.voidCores)

        // В момент прибытия — только выход на орбиту, процедура ещё идёт.
        now = mission.arrivalTime
        val arrived = game.getPlayerState()
        assertEquals(MissionStatus.ARRIVED, arrived.mission(mission.missionId)?.status)
        assertEquals(coresBefore, arrived.player.voidCores)

        // После завершения процедуры — VC зачислены сразу, аномалия закрыта,
        // а физические ресурсы MTL/GAS/CRY загружены на борт возвращающегося флота.
        now = arrived.mission(mission.missionId)!!.orbitEndsAt
        val completed = game.getPlayerState()
        assertTrue(completed.player.voidCores > coresBefore)
        assertTrue(completed.empireEvents.any { it.kind == com.voidalliances.core.model.EmpireEventKind.ANOMALY_SCOUTED })
        val returning = completed.fleets.single { it.missionId == mission.missionId }
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertTrue(returning.cargo.metal > 0.0)
        val metalBeforeLanding = completed.planet("planet_helios")!!.resources.metal
        assertTrue(metalBeforeLanding < metalBefore + returning.cargo.metal)

        // Строго при посадке дома ресурсы выгружаются на склад, VC не дублируются.
        val coresAfterOrbit = completed.player.voidCores
        now = returning.arrivalTime
        val landed = game.getPlayerState()
        assertTrue(landed.fleets.none { it.missionId == mission.missionId })
        assertEquals(coresAfterOrbit, landed.player.voidCores)
        assertTrue(landed.planet("planet_helios")!!.resources.metal >= metalBeforeLanding + returning.cargo.metal)
    }

    /**
     * Доводит время до конца процедуры на орбите: только тогда сервер считает
     * исход боя/рейда (флот сначала работает на орбите по таймеру).
     */
    private suspend fun advanceOrbit(game: LocalAuthoritativeServer, missionId: String): GameState {
        val arrived = game.getPlayerState().mission(missionId) ?: fail("Миссия не найдена")
        assertEquals(MissionStatus.ARRIVED, arrived.status)
        now = arrived.orbitEndsAt
        return game.getPlayerState().let { state ->
            // Один тик: исход уже посчитан (для боя миссия уходит в RETURNING).
            state
        }
    }

    private suspend fun assertFailsWithGameException(block: suspend () -> Unit): GameException {
        try {
            block()
        } catch (error: GameException) {
            return error
        }
        fail("Ожидалась GameException, но операция завершилась успешно")
    }
}
