package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipTemplateOps
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [V27-13] Лимит флагманов: заказ в верфи считается сразу, а не только после
 * выката на орбиту. Тест держит один активный носитель и один заказ в очереди
 * и проверяет блокировку следующего заказа.
 *
 * «Отмена» отдельного метода не имеет: слот освобождается, когда заказ
 * убирается из `shipBuildQueue`, поэтому освобождение проверяется на том же
 * предикате [FleetLoadout.empireFlagshipCount], что и у сервера.
 */
class FlagshipLimitTest {

    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
    private val homeId = "planet_helios"
    private var now: Long = 1_700_000_000_000L

    /** Лимит два носителя при любом ШТАБЕ: стартовый сейв уже имеет один. */
    private fun config(): BalanceConfig = BalanceConfig.default().copy(
        flagshipLimit = BalanceConfig.FlagshipLimitRules(hq1To2 = 2),
    )

    private fun seed(): GameState = GameStateSeed.newGame(now).let { base ->
        base.copy(
            anomalies = emptyList(),
            // [V68] Уровень Командира 3 открывает лимит 2 флагмана.
            player = base.player.copy(
                commanderXp = com.voidalliances.core.progression.CommanderProgression.thresholdForLevel(3)
            )
        )
    }

    /**
     * Свободные слоты по тому же правилу, что у сервера в `buildShips`:
     * лимит от ШТАБА/технологии минус все носители (орбиты + миссии + очередь).
     * `FleetLoadout.remainingFlagshipSlots` считает старое правило по числу колоний.
     */
    private fun freeFlagshipSlots(state: GameState): Int =
        (FleetLoadout.empireFlagshipLimit(state, config().flagshipLimit) -
            FleetLoadout.empireFlagshipCount(state)).coerceAtLeast(0)

    private fun server(config: BalanceConfig = config()) = LocalAuthoritativeServer(
        clock = { now },
        seed = seed(),
        balanceConfig = config,
    )

    @Test
    fun `one active flagship plus one in the shipyard fills the limit`() = runTest {
        val game = server()
        val before = game.getPlayerState()
        assertEquals(1, FleetLoadout.empireFlagshipCount(before), "на орбите стартовый носитель")
        assertEquals(2, FleetLoadout.empireFlagshipLimit(before, config().flagshipLimit))

        val queued = game.buildShips(homeId, carrier, 1)
        val planet = queued.planet(homeId)!!
        assertTrue(
            planet.shipBuildQueue.any { it.shipType.hull == ShipClass.CARRIER },
            "заказ носителя лежит в очереди верфи",
        )
        // Один на орбите + один в очереди = лимит занят полностью.
        assertEquals(2, FleetLoadout.empireFlagshipCount(queued))
        assertEquals(0, freeFlagshipSlots(queued))

        val error = assertFailsWith<GameException> {
            game.buildShips(homeId, carrier, 1)
        }
        assertTrue(
            error.message!!.contains("лимит", ignoreCase = true),
            "отказ называет причину: ${error.message}",
        )
    }

    @Test
    fun `finishing the order keeps the count and dropping it frees the slot`() = runTest {
        val game = server()
        val queued = game.buildShips(homeId, carrier, 1)
        val order = queued.planet(homeId)!!.shipBuildQueue.single()

        // Завершение стройки по таймеру: носитель уходит на орбиту, очередь
        // пуста, но флагман по-прежнему занимает один слот лимита.
        now = order.completesAt + 1_000L
        val finished = game.getPlayerState()
        val finishedPlanet = finished.planet(homeId)!!
        assertTrue(finishedPlanet.shipBuildQueue.isEmpty(), "очередь верфи пуста")
        assertEquals(2, finishedPlanet.stationedFleet[carrier] ?: 0)
        assertEquals(2, FleetLoadout.empireFlagshipCount(finished))

        // Отмена заказа: строка исчезает из очереди, и счётчик возвращается к 1.
        val cancelled = queued.copy(
            planets = queued.planets.map { planet ->
                if (planet.id == homeId) {
                    planet.copy(shipBuildQueue = planet.shipBuildQueue.filterNot { it.orderId == order.orderId })
                } else {
                    planet
                }
            },
        )
        assertEquals(1, FleetLoadout.empireFlagshipCount(cancelled))
        assertEquals(1, freeFlagshipSlots(cancelled))
        assertEquals(1, cancelled.planet(homeId)!!.stationedFleet[carrier] ?: 0)
    }

    @Test
    fun `template autoload resolves the same escorts twice and skips cargo`() = runTest {
        val base = seed()
        val template = FlagshipLoadoutTemplate(
            id = "tpl_assault",
            name = "ШТУРМ",
            escorts = mapOf(fighter to 2, interceptor to 1, cargo to 1),
        )
        val state = base.copy(player = base.player.copy(flagshipTemplates = listOf(template)))

        val first = FlagshipTemplateOps.apply(state, template.id, homeId, carrier, now)
        val second = FlagshipTemplateOps.apply(first, template.id, homeId, carrier, now)
        val a = first.flagshipLoads.single()
        val b = second.flagshipLoads.single()

        // Детерминированно: повторное применение даёт тот же эскорт.
        assertEquals(a.escorts, b.escorts)
        assertEquals(2, a.escorts[fighter])
        assertEquals(1, a.escorts[interceptor])
        // Транспорт в ангар не грузится, и на орбите он остаётся как был.
        assertFalse(a.escorts.containsKey(cargo))
        assertEquals(state.planet(homeId)!!.stationedFleet[cargo], second.planet(homeId)!!.stationedFleet[cargo])
        // Погрузка списала эскорт с орбиты: он не дублируется.
        assertNull(first.planet(homeId)!!.stationedFleet[fighter])
        assertTrue(a.usedSlots <= 8, "MK1 ангар вмещает 8 слотов")
    }
}
