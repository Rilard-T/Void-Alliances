package com.voidalliances.core.server

import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.protocol.GetPlayerStateCommand
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.protocol.ServerEvent
import com.voidalliances.core.protocol.SetSimulationSpeedCommand
import com.voidalliances.core.protocol.StartUpgradeCommand
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LocalGameServerTest {

    @Test
    fun `submitCommand returns snapshot with incremented revision`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id)

        val before = server.snapshots.value.revision
        val snapshot = server.submitCommand(GetPlayerStateCommand())
        assertTrue(snapshot.revision > before)
        assertEquals(underlying.state.value.serverTimestamp, snapshot.serverTimestamp)
        assertEquals(underlying.state.value, snapshot.state)
    }

    @Test
    fun `command submission emits accepted event`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id)

        server.submitCommand(StartUpgradeCommand(planetId = "planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE))

        val event = server.events.first { it is com.voidalliances.core.protocol.CommandAcceptedEvent }
        assertTrue(event is com.voidalliances.core.protocol.CommandAcceptedEvent)
        assertEquals("StartUpgradeCommand", (event as com.voidalliances.core.protocol.CommandAcceptedEvent).commandType)
    }

    @Test
    fun `failed command emits failed event and rethrows`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id)

        var thrown = false
        try {
            server.submitCommand(StartUpgradeCommand(planetId = "planet_helios", slotId = 999, buildingType = BuildingType.METAL_MINE))
        } catch (_: com.voidalliances.core.model.GameException) {
            thrown = true
        }
        assertTrue(thrown)

        val event = server.events.first { it is com.voidalliances.core.protocol.CommandFailedEvent }
        assertTrue(event is com.voidalliances.core.protocol.CommandFailedEvent)
    }

    @Test
    fun `set simulation speed updates server and emits time scale event`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id)

        server.submitCommand(SetSimulationSpeedCommand(scale = 5.0))
        assertEquals(5.0, underlying.timeScale)
        val event = server.events.first { it is com.voidalliances.core.protocol.TimeScaleChangedEvent }
        assertTrue(event is com.voidalliances.core.protocol.TimeScaleChangedEvent)
        assertEquals(5.0, (event as com.voidalliances.core.protocol.TimeScaleChangedEvent).scale)
    }

    @Test
    fun `valid command is applied to state`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id, adminEnabled = true)

        val snapshot = server.submitCommand(
            com.voidalliances.core.protocol.StartUpgradeCommand(
                planetId = "planet_helios",
                slotId = 7,
                buildingType = com.voidalliances.core.model.BuildingType.METAL_MINE
            )
        )
        assertTrue(snapshot.state.planet("planet_helios")!!.slot(7)!!.isUpgrading)
    }

    @Test
    fun `invalid command is rejected with explicit result`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id, adminEnabled = true)

        val result = server.submitCommandResult(
            com.voidalliances.core.protocol.StartUpgradeCommand(
                planetId = "planet_helios",
                slotId = 999,
                buildingType = com.voidalliances.core.model.BuildingType.METAL_MINE
            )
        )
        assertTrue(result is com.voidalliances.core.protocol.CommandResult.Rejected)
        val rejected = result as com.voidalliances.core.protocol.CommandResult.Rejected
        assertEquals("NOT_FOUND", rejected.code)
    }

    @Test
    fun `admin command disabled is rejected`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id, adminEnabled = false)

        val result = server.submitCommandResult(
            com.voidalliances.core.protocol.AdminAddResourcesCommand(metal = 10.0)
        )
        assertTrue(result is com.voidalliances.core.protocol.CommandResult.Rejected)
    }

    @Test
    fun `admin add resources and rare currency works`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id, adminEnabled = true)
        val beforeMetal = underlying.state.value.planet("planet_helios")!!.resources.metal
        val beforeCredits = underlying.state.value.player.stellarCredits

        server.submitCommand(
            com.voidalliances.core.protocol.AdminAddResourcesCommand(
                planetId = "planet_helios",
                metal = 42.0
            )
        )
        server.submitCommand(
            com.voidalliances.core.protocol.AdminAddRareCurrencyCommand(stellarCredits = 7L, voidCores = 3L)
        )

        assertEquals(beforeMetal + 42.0, underlying.state.value.planet("planet_helios")!!.resources.metal)
        assertEquals(beforeCredits + 7L, underlying.state.value.player.stellarCredits)
        assertEquals(underlying.state.value.player.voidCores, server.state.value.player.voidCores)
    }

    @Test
    fun `admin adjust timers can reduce and reset`() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { 1_700_000_000_000L })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id, adminEnabled = true)
        server.submitCommand(
            com.voidalliances.core.protocol.StartUpgradeCommand(
                planetId = "planet_helios",
                slotId = 7,
                buildingType = com.voidalliances.core.model.BuildingType.METAL_MINE
            )
        )
        val before = underlying.state.value.planet("planet_helios")!!.slot(7)!!.upgradeCompletesAt!!

        server.submitCommand(
            com.voidalliances.core.protocol.AdminAdjustTimersCommand(
                planetId = "planet_helios",
                deltaMs = -1000L
            )
        )
        val reduced = underlying.state.value.planet("planet_helios")!!.slot(7)!!.upgradeCompletesAt!!
        assertTrue(reduced < before)

        server.submitCommand(
            com.voidalliances.core.protocol.AdminAdjustTimersCommand(
                planetId = "planet_helios",
                reset = true
            )
        )
        val reset = underlying.state.value.planet("planet_helios")!!.slot(7)!!.upgradeCompletesAt!!
        assertEquals(1_700_000_000_000L, reset)
    }

    @Test
    fun `snapshots update after tick`() = runTest {
        var now = 1_700_000_000_000L
        val underlying = LocalAuthoritativeServer(clock = { now })
        val server = LocalGameServer(underlying, playerId = underlying.state.value.player.id)

        val beforeRevision = server.snapshots.value.revision
        now += 1000L
        underlying.getPlayerState()
        server.submitCommand(GetPlayerStateCommand())
        assertTrue(server.snapshots.value.revision > beforeRevision)
    }
}