package com.voidalliances.core.server

import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipBuildOrder
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.ShipyardQueueGroup
import com.voidalliances.core.model.TroopBuildOrder
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.BarracksQueueGroup
import com.voidalliances.core.model.summarizeBarracksQueue
import com.voidalliances.core.model.summarizeShipyardQueue
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BuildingQueueGuardTest {

    private var now = 1_700_000_000_000L

    private fun server(seed: GameState? = null): LocalAuthoritativeServer =
        if (seed == null) {
            LocalAuthoritativeServer(clock = { now })
        } else {
            LocalAuthoritativeServer(clock = { now }, seed = seed)
        }

    private fun GameState.withHomeSlots(transform: (List<BuildingSlot>) -> List<BuildingSlot>): GameState =
        copy(
            planets = planets.map { planet ->
                if (planet.id == "planet_helios") planet.copy(slots = transform(planet.slots)) else planet
            }
        )

    @Test
    fun `busy queue rejects new build and keeps planet stock and slots intact`() = runTest {
        val game = server()
        val started = game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        val beforeBlocked = started.planet("planet_helios")!!
        assertTrue(beforeBlocked.slot(7)!!.isUpgrading)

        val error = assertFailsWith<GameException> {
            game.startUpgrade("planet_helios", slotId = 1, buildingType = BuildingType.METAL_MINE)
        }
        assertEquals(GameErrorCode.BUILD_IN_PROGRESS, error.code)
        assertTrue(error.message.orEmpty().contains("уже идёт стройка"), "Понятная ошибка: ${error.message}")
        assertTrue(error.message.orEmpty().contains("слоте 7"), "Ошибка называет занятый слот: ${error.message}")

        val afterBlocked = game.getPlayerState().planet("planet_helios")!!
        assertEquals(beforeBlocked.resources.metal, afterBlocked.resources.metal, 1e-6)
        assertEquals(beforeBlocked.resources.gas, afterBlocked.resources.gas, 1e-6)
        assertEquals(beforeBlocked.resources.crystals, afterBlocked.resources.crystals, 1e-6)
        val blockedSlot = afterBlocked.slot(1)!!
        assertEquals(false, blockedSlot.isUpgrading, "Занятый слот не начал новую стройку")
        assertEquals(BuildingType.METAL_MINE, blockedSlot.type)
        assertEquals(2, blockedSlot.level)
        assertEquals(
            beforeBlocked.slot(7)!!.upgradeCompletesAt,
            afterBlocked.slot(7)!!.upgradeCompletesAt,
            "Текущая стройка не сдвинулась"
        )
    }

    @Test
    fun `new build starts right after speedup finishes the busy slot`() = runTest {
        val game = server()
        game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)

        val spedUp = game.speedUpWithCores("planet_helios", slotId = 7)
        val busySlot = spedUp.planet("planet_helios")!!.slot(7)!!
        assertEquals(1, busySlot.level)
        assertFalse(busySlot.isUpgrading)

        val next = game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        val nextSlot = next.planet("planet_helios")!!.slot(7)!!
        assertEquals(BuildingType.METAL_MINE, nextSlot.type)
        assertTrue(nextSlot.isUpgrading, "После ускорения очередь свободна для новой стройки")
    }

    @Test
    fun `new build starts after previous build completes by timer`() = runTest {
        val game = server()
        val started = game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        val completesAt = started.planet("planet_helios")!!.slot(7)!!.upgradeCompletesAt!!

        now = completesAt
        val completed = game.getPlayerState().planet("planet_helios")!!.slot(7)!!
        assertEquals(1, completed.level)
        assertFalse(completed.isUpgrading)

        val next = game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        assertTrue(next.planet("planet_helios")!!.slot(7)!!.isUpgrading)
    }

    @Test
    fun `batch shipyard order charges and rejects whole batch atomically and summary collapses queue`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val cost10 = Economy.shipCost(interceptor, 10)
        val cost15 = Economy.shipCost(interceptor, 15)
        val richHome = home.copy(
            resources = Resources(
                metal = 200_000.0,
                gas = 200_000.0,
                crystals = 200_000.0,
                serverTimestamp = now
            ),
            shipBuildQueue = emptyList()
        )
        val richGame = server(
            base.copy(
                planets = base.planets.map { if (it.id == home.id) richHome else it },
                fleets = emptyList()
            )
        )

        // x10: списывается вся партия, один совместимый заказ на 10 кораблей.
        val after10 = richGame.buildShips(home.id, interceptor, count = 10)
        val planet10 = after10.planet(home.id)!!
        val order10 = planet10.shipBuildQueue.single()
        assertEquals(10, order10.remainingCount)
        assertEquals(richHome.resources.metal - cost10.metal, planet10.resources.metal, 0.01)
        assertEquals(richHome.resources.gas - cost10.gas, planet10.resources.gas, 0.01)
        assertEquals(richHome.resources.crystals - cost10.crystals, planet10.resources.crystals, 0.01)

        // x5 поверх x10: суммарная стоимость 15 кораблей и сводка схлопывает две строки в одну.
        val after5 = richGame.buildShips(home.id, interceptor, count = 5)
        val planet15 = after5.planet(home.id)!!
        assertEquals(2, planet15.shipBuildQueue.size)
        assertEquals(richHome.resources.metal - cost15.metal, planet15.resources.metal, 0.01)
        val groups = summarizeShipyardQueue(planet15.shipBuildQueue, now)
        assertEquals(1, groups.size, "Два подряд заказа одного корабля схлопываются в одну группу")
        val group = groups.single()
        assertEquals(interceptor.blueprint, group.shipType)
        assertEquals(15, group.count)
        assertEquals(order10.completesAt, planet15.shipBuildQueue.first().completesAt)
        assertTrue(group.totalRemainingSec >= group.nextRemainingSec)

        // Нехватка ресурсов на всю партию x10 -> атомарный отказ без списания и без заказа.
        val cost5 = Economy.shipCost(interceptor, 5)
        val poorHome = home.copy(
            resources = Resources(
                metal = cost5.metal,
                gas = cost5.gas,
                crystals = cost5.crystals,
                serverTimestamp = now
            ),
            shipBuildQueue = emptyList()
        )
        val poorGame = server(
            base.copy(
                planets = base.planets.map { if (it.id == home.id) poorHome else it },
                fleets = emptyList()
            )
        )
        val error = assertFailsWith<GameException> {
            poorGame.buildShips(home.id, interceptor, count = 10)
        }
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, error.code)
        val poorAfter = poorGame.getPlayerState().planet(home.id)!!
        assertTrue(poorAfter.shipBuildQueue.isEmpty(), "Отказ не оставляет частичный заказ")
        assertEquals(cost5.metal, poorAfter.resources.metal, 0.01)
        assertEquals(cost5.gas, poorAfter.resources.gas, 0.01)
        assertEquals(cost5.crystals, poorAfter.resources.crystals, 0.01)

        // Допустимый диапазон партии — 1..20.
        val invalid = assertFailsWith<GameException> {
            richGame.buildShips(home.id, interceptor, count = 21)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, invalid.code)

        // Чистая сводка очереди: группы по типу корабля с таймерами.
        val orders = listOf(
            ShipBuildOrder("o1", interceptor, 1, now + 5_000L),
            ShipBuildOrder("o2", interceptor, 1, now + 12_000L),
            ShipBuildOrder("o3", fighter, 2, now + 20_000L),
            ShipBuildOrder("o4", interceptor, 1, now + 30_000L)
        )
        val summary = summarizeShipyardQueue(orders, now)
        assertEquals(
            listOf(
                ShipyardQueueGroup(interceptor.blueprint, 2, 5, 12),
                ShipyardQueueGroup(fighter.blueprint, 2, 20, 20),
                ShipyardQueueGroup(interceptor.blueprint, 1, 30, 30)
            ),
            summary
        )
    }

    @Test
    fun `67s build at 50s remaining charges vc while 180s build stays free`() = runTest {
        // Короткая стройка: GAS_EXTRACTOR ур.1 -> 2 на Helios (HQ2) = 67с.
        val shortGame = server()
        val shortStart = shortGame.startUpgrade("planet_helios", slotId = 2, buildingType = BuildingType.GAS_EXTRACTOR)
        val shortSlot = shortStart.planet("planet_helios")!!.slot(2)!!
        val shortTotalMs = shortSlot.upgradeCompletesAt!! - now
        assertEquals(67_000L, shortTotalMs)
        now = shortSlot.upgradeCompletesAt!! - 50_000L
        val vcBeforeShort = shortGame.getPlayerState().player.voidCores
        val shortAfter = shortGame.speedUpWithCores("planet_helios", slotId = 2)
        assertEquals(vcBeforeShort - 1L, shortAfter.player.voidCores, "67с-стройка не бесплатна")
        assertEquals(2, shortAfter.planet("planet_helios")!!.slot(2)!!.level)

        // Длинная стройка: Лаборатория ур.1 -> 2 (> 2 мин).
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val labSeed = base.copy(
            planets = base.planets.map { planet ->
                if (planet.id == home.id) {
                    planet.copy(
                        slots = planet.slots.map { slot ->
                            if (slot.slotId == 7) slot.copy(type = BuildingType.TECH_LAB, level = 1) else slot
                        }
                    )
                } else planet
            }
        )
        val longGame = server(labSeed)
        val longStart = longGame.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.TECH_LAB)
        val longSlot = longStart.planet("planet_helios")!!.slot(7)!!
        val longTotalMs = longSlot.upgradeCompletesAt!! - now
        assertTrue(longTotalMs > 120_000L, "Лаборатория длится больше 2 минут: $longTotalMs")
        now = longSlot.upgradeCompletesAt!! - 50_000L
        val vcBeforeLong = longGame.getPlayerState().player.voidCores
        val longAfter = longGame.speedUpWithCores("planet_helios", slotId = 7)
        assertEquals(vcBeforeLong, longAfter.player.voidCores, "Длинная стройка <= 60с завершается за 0 VC")
        assertEquals(2, longAfter.planet("planet_helios")!!.slot(7)!!.level)
    }

    @Test
    fun `barracks queue summary collapses consecutive equal orders and transport log is clear`() {
        val orders = listOf(
            TroopBuildOrder("t1", TroopType.INFANTRY, 5, now + 20_000L),
            TroopBuildOrder("t2", TroopType.INFANTRY, 5, now + 40_000L),
            TroopBuildOrder("t3", TroopType.INFANTRY, 5, now + 60_000L),
            TroopBuildOrder("t4", TroopType.INFANTRY, 5, now + 80_000L),
            TroopBuildOrder("t5", TroopType.MECH, 2, now + 120_000L)
        )
        val summary = summarizeBarracksQueue(orders, now)
        assertEquals(
            listOf(
                BarracksQueueGroup(TroopType.INFANTRY, 20, 20, 80),
                BarracksQueueGroup(TroopType.MECH, 2, 120, 120)
            ),
            summary
        )

        val cargo = Resources(metal = 600.0, gas = 300.0, crystals = 150.0)
        val detail = transportCompletedDetail(cargo, tradeHubLevel = 0)
        assertEquals("ДОСТАВЛЕНО: 600 MTL · 300 GAS · 150 CRY · +80 SC", detail)
        assertTrue(detail.contains("MTL") && detail.contains("GAS") && detail.contains("CRY"))
        assertFalse(detail.contains("завоз"))
        assertEquals("ДОСТАВЛЕНО: ГРУЗ ПУСТОЙ · +120 SC", transportCompletedDetail(Resources(), 1))
    }

    @Test
    fun `legacy save with two upgrading slots still completes both and blocks only new starts`() = runTest {
        val base = GameStateSeed.newGame(now)
        val legacy = base.withHomeSlots { slots ->
            slots.map { slot ->
                when (slot.slotId) {
                    1 -> slot.copy(upgradeCompletesAt = now + 60_000L)
                    2 -> slot.copy(upgradeCompletesAt = now + 120_000L)
                    else -> slot
                }
            }
        }
        val game = server(legacy)
        val start = game.getPlayerState().planet("planet_helios")!!

        val blocked = assertFailsWith<GameException> {
            game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        }
        assertEquals(GameErrorCode.BUILD_IN_PROGRESS, blocked.code)
        assertEquals(
            start.resources.metal,
            game.getPlayerState().planet("planet_helios")!!.resources.metal,
            1e-6,
            "Отказ не списывает ресурсы"
        )

        // Ускорение одной из старых строек работает и не трогает вторую.
        val spedUp = game.speedUpWithCores("planet_helios", slotId = 1)
        val planetAfterSpeedup = spedUp.planet("planet_helios")!!
        assertEquals(3, planetAfterSpeedup.slot(1)!!.level)
        assertFalse(planetAfterSpeedup.slot(1)!!.isUpgrading)
        assertTrue(planetAfterSpeedup.slot(2)!!.isUpgrading, "Вторая старая стройка продолжает тикать")

        // Пока вторая стройка активна, новая по-прежнему запрещена.
        val stillBusy = assertFailsWith<GameException> {
            game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        }
        assertEquals(GameErrorCode.BUILD_IN_PROGRESS, stillBusy.code)

        // Вторая старая стройка завершается по таймеру, затем старт разрешён.
        now = now + 120_000L
        val completed = game.getPlayerState().planet("planet_helios")!!
        assertEquals(2, completed.slot(2)!!.level, "Старая стройка завершилась по таймеру")
        assertFalse(completed.slot(2)!!.isUpgrading)
        val next = game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        assertTrue(next.planet("planet_helios")!!.slot(7)!!.isUpgrading)
    }
}
