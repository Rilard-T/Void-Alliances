package com.voidalliances.core.server

import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * [V27-04] Сквозная проверка `transferFlagshipEscort`: кнопки `− / + / МАКС`
 * в `ФЛОТ → ЭСКОРТ / АНГАР` идут через `LocalServerTransport`, поэтому тест
 * поднимает полную цепочку транспорт → `LocalGameServer` → сервер.
 *
 * Раньше `LocalServerTransport` не переопределял этот метод, и вызов падал
 * в no-op-дефолт `GameApiService` (`getPlayerState()`): `НА БОРТУ` и
 * `СЛОТЫ` не менялись.
 */
class FlagshipEscortTransportTest {

    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)

    private fun transport(): LocalServerTransport {
        val storage = Files.createTempDirectory("escort-transfer-test").resolve("save.json").toFile()
        val authoritative = LocalAuthoritativeServer(
            storageFile = storage,
            clock = { 1_700_000_000_000L },
        )
        val server = LocalGameServer(
            authoritative,
            adminEnabled = true,
            playerId = authoritative.state.value.player.id,
        )
        return LocalServerTransport(server, playerId = authoritative.state.value.player.id)
    }

    private fun loadOf(state: com.voidalliances.core.model.GameState, planetId: String) =
        state.flagshipLoads.firstOrNull { it.planetId == planetId && it.flagship.id == carrier.id }

    @Test
    fun `plus and max move escorts from orbit into the hangar through the transport`() = runTest {
        val game = transport()
        val initial = game.getPlayerState()
        val planet = initial.planets.first { it.ownerId == initial.player.id }
        val onOrbitBefore = planet.stationedFleet[interceptor] ?: 0
        assertTrue(onOrbitBefore > 0, "в стартовом сейве есть перехватчики на орбите")

        // Шаг `+`: ровно один корабль уходит в ангар.
        val afterPlus = game.transferFlagshipEscort(planet.id, carrier, interceptor, 1)
        assertEquals(1, loadOf(afterPlus, planet.id)?.escorts?.get(interceptor))
        assertEquals(onOrbitBefore - 1, afterPlus.planet(planet.id)!!.stationedFleet[interceptor] ?: 0)

        // Шаг `МАКС`: в ангар уходит всё, что есть на орбите.
        val afterMax = game.transferFlagshipEscort(planet.id, carrier, interceptor, onOrbitBefore)
        val loaded = loadOf(afterMax, planet.id)!!.escorts[interceptor] ?: 0
        assertEquals(onOrbitBefore, loaded)
        assertTrue((afterMax.planet(planet.id)!!.stationedFleet[interceptor] ?: 0) == 0)
    }

    @Test
    fun `minus unloads one escort back to the planet`() = runTest {
        val game = transport()
        val initial = game.getPlayerState()
        val planet = initial.planets.first { it.ownerId == initial.player.id }
        val onOrbitBefore = planet.stationedFleet[interceptor] ?: 0

        game.transferFlagshipEscort(planet.id, carrier, interceptor, 2)
        val afterMinus = game.transferFlagshipEscort(planet.id, carrier, interceptor, -1)
        assertEquals(1, loadOf(afterMinus, planet.id)?.escorts?.get(interceptor))
        assertEquals(onOrbitBefore - 1, afterMinus.planet(planet.id)!!.stationedFleet[interceptor] ?: 0)

        // Выгрузка последнего корабля убирает пустую запись ангара.
        val emptied = game.transferFlagshipEscort(planet.id, carrier, interceptor, -1)
        assertEquals(null, loadOf(emptied, planet.id))
        assertEquals(onOrbitBefore, emptied.planet(planet.id)!!.stationedFleet[interceptor] ?: 0)
    }

    @Test
    fun `cargo transport is rejected by the hangar rules`() = runTest {
        val game = transport()
        val planet = game.getPlayerState().let { state -> state.planets.first { it.ownerId == state.player.id } }

        val error = assertFailsWith<GameException> {
            game.transferFlagshipEscort(planet.id, carrier, cargo, 1)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, error.code)
    }

    @Test
    fun `loading more than available or beyond hangar capacity is reported`() = runTest {
        val game = transport()
        val initial = game.getPlayerState()
        val planet = initial.planets.first { it.ownerId == initial.player.id }
        val onOrbit = planet.stationedFleet[interceptor] ?: 0

        // Просим больше, чем есть: сервер грузит ровно доступное число.
        val capped = game.transferFlagshipEscort(planet.id, carrier, interceptor, onOrbit + 50)
        assertEquals(onOrbit, loadOf(capped, planet.id)?.escorts?.get(interceptor))

        // Ангар заполнен по доступным кораблям: следующий шаг `+` даёт отказ.
        val error = assertFailsWith<GameException> {
            game.transferFlagshipEscort(planet.id, carrier, interceptor, 1)
        }
        assertEquals(GameErrorCode.CARGO_CAPACITY_EXCEEDED, error.code)
    }
}
