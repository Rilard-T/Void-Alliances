package com.voidalliances.core.server

import com.voidalliances.core.alliance.AllianceApplications
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.commanderProfile
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameState
import com.voidalliances.core.protocol.AdminAdjustTimersCommand
import com.voidalliances.core.protocol.AdminTriggerRaidCommand
import com.voidalliances.core.protocol.CommandResult
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DevRaidAndBalanceSyncTest {

    @Test
    fun `AdminTriggerRaidCommand schedules visible ActiveRaid on chosen planet with custom delay and resolves on arrival`() = runTest {
        var now = 1_700_000_000_000L
        val storage = Files.createTempDirectory("dev-raid-test").resolve("save.json").toFile()
        val authoritative = LocalAuthoritativeServer(storageFile = storage, clock = { now })
        val gameServer = LocalGameServer(authoritative, adminEnabled = true, playerId = authoritative.state.value.player.id)
        val transport = LocalServerTransport(gameServer, playerId = authoritative.state.value.player.id)

        val targetPlanet = transport.getPlayerState().ownedPlanets().first()
        val res = transport.submitCommand(
            AdminTriggerRaidCommand(
                planetId = targetPlanet.id,
                arrivalDelayMs = 45_000L,
            ),
        )
        assertTrue(res is CommandResult.Accepted)

        val scheduledState = transport.getPlayerState()
        val pending = scheduledState.activeRaids.single()
        assertEquals(targetPlanet.id, pending.targetPlanetId)
        assertEquals(targetPlanet.systemId, pending.targetSystemId)
        assertEquals(now + 45_000L, pending.arrivesAt)
        assertTrue(pending.raidPower >= 20)
        assertTrue(scheduledState.empireEvents.any { it.kind == EmpireEventKind.PIRATE_RAID_WARNING && it.planetId == targetPlanet.id })

        // Advance past arrival time -> raid resolves automatically and clears activeRaids.
        now += 50_000L
        val afterArrival = transport.getPlayerState()
        assertTrue(afterArrival.activeRaids.isEmpty())
        assertTrue(afterArrival.empireEvents.any { it.kind == EmpireEventKind.PIRATE_RAID && it.planetId == targetPlanet.id })
    }

    @Test
    fun `AdminAdjustTimersCommand accelerates pending ActiveRaid arrival`() = runTest {
        val now = 1_700_000_000_000L
        val storage = Files.createTempDirectory("dev-raid-timer-test").resolve("save.json").toFile()
        val authoritative = LocalAuthoritativeServer(storageFile = storage, clock = { now })
        val gameServer = LocalGameServer(authoritative, adminEnabled = true, playerId = authoritative.state.value.player.id)
        val transport = LocalServerTransport(gameServer, playerId = authoritative.state.value.player.id)

        val targetPlanet = transport.getPlayerState().ownedPlanets().first()
        transport.submitCommand(AdminTriggerRaidCommand(planetId = targetPlanet.id, arrivalDelayMs = 90_000L))
        val adjusted = transport.submitCommand(AdminAdjustTimersCommand(deltaMs = -60_000L))
        assertTrue(adjusted is CommandResult.Accepted)
        val raid = transport.getPlayerState().activeRaids.single()
        assertEquals(now + 30_000L, raid.arrivesAt)
    }

    @Test
    fun `applyBalance and resetBalance immediately propagate live BalanceConfig into client GameState limits`() = runTest {
        val now = 1_700_000_000_000L
        val storage = Files.createTempDirectory("dev-balance-sync-test").resolve("save.json").toFile()
        val authoritative = LocalAuthoritativeServer(storageFile = storage, clock = { now })
        val gameServer = LocalGameServer(authoritative, adminEnabled = true, playerId = authoritative.state.value.player.id)
        val transport = LocalServerTransport(gameServer, playerId = authoritative.state.value.player.id)

        val initial = transport.createAlliance("Vanguard", "VNG")
        val initialAlliance = initial.playerAlliance()!!
        val initialProduction = initial.commanderProfile().productionPerSecond.metal
        assertEquals(1, FleetLoadout.flagshipLimit(initial))

        val custom = BalanceConfig.default().copy(
            production = BalanceConfig.ProductionRules(metalMultiplier = 5.0, gasMultiplier = 5.0, crystalsMultiplier = 5.0),
            flagship = BalanceConfig.FlagshipRules(maxFlagshipsBase = 4, extraFlagshipsPerColony = 2, maxFlagshipsAbsolute = 20),
            allianceAi = BalanceConfig.AllianceAiRules(maxMembers = initialAlliance.members.size),
            capture = BalanceConfig.CaptureRules(minimumHqLevel = 5),
        )
        val updatedState = transport.applyBalance(custom.toJson())

        assertEquals(5.0, updatedState.balanceConfig.production.metalMultiplier, 1e-6)
        assertEquals(4, FleetLoadout.flagshipLimit(updatedState))
        assertFalse(AllianceApplications.hasRoom(updatedState.playerAlliance()!!, updatedState.balanceConfig.allianceAi))
        val updatedProfile = updatedState.commanderProfile()
        assertEquals(initialProduction * 5.0, updatedProfile.productionPerSecond.metal, 1e-3)
        assertTrue(updatedProfile.bonuses.any { it.value == "HQ 5+" })

        val resetState = transport.resetBalance()
        assertEquals(1.0, resetState.balanceConfig.production.metalMultiplier, 1e-6)
        assertEquals(1, FleetLoadout.flagshipLimit(resetState))
        assertTrue(AllianceApplications.hasRoom(resetState.playerAlliance()!!, resetState.balanceConfig.allianceAi))
    }

    @Test
    fun `GameState deserialization without balanceConfig field falls back to default BalanceConfig and AdminTriggerRaidCommand round-trips`() {
        val json = LocalAuthoritativeServer.DEFAULT_JSON
        val now = 1_700_000_000_000L
        val state = GameStateSeed.newGame(now)
        val encoded = json.encodeToString(GameState.serializer(), state)
        val stripped = encoded.replace(Regex(",\\s*\"balanceConfig\"\\s*:\\s*\\{[\\s\\S]*\\}\\s*(?=\\})"), "")
        val decoded = json.decodeFromString(GameState.serializer(), stripped)
        assertEquals(BalanceConfig.default(), decoded.balanceConfig)

        val cmd: PlayerCommand = AdminTriggerRaidCommand(planetId = "p1", arrivalDelayMs = 15_000L)
        val cmdJson = json.encodeToString(PlayerCommand.serializer(), cmd)
        assertEquals(cmd, json.decodeFromString(PlayerCommand.serializer(), cmdJson))
    }
}
