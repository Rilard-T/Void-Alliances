package com.voidalliances.core.server

import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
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
