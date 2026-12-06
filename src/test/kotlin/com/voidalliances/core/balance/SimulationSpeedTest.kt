package com.voidalliances.core.balance

import com.voidalliances.core.protocol.SetSimulationSpeedCommand
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.server.LocalGameServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SimulationSpeedTest {

    @Test
    fun `simulation speed cycles cleanly 1x to 5x to 20x to 60x and back to 1x`() {
        assertEquals("1x", SimulationSpeed.labelFor(1.0))
        assertEquals(5.0, SimulationSpeed.nextScale(1.0))
        assertEquals(20.0, SimulationSpeed.nextScale(5.0))
        assertEquals(60.0, SimulationSpeed.nextScale(20.0))
        assertEquals(1.0, SimulationSpeed.nextScale(60.0))
    }

    @Test
    fun `server cycles through all speed presets without sticking at 5x`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id)

        val observed = mutableListOf<Double>()
        repeat(4) {
            val next = SimulationSpeed.nextScale(underlying.state.value.timeScale)
            server.submitCommand(SetSimulationSpeedCommand(scale = next))
            observed += underlying.state.value.timeScale
        }
        assertEquals(listOf(5.0, 20.0, 60.0, 1.0), observed)
    }
}
