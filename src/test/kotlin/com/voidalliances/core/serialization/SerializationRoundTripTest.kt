package com.voidalliances.core.serialization

import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.GameState
import com.voidalliances.core.protocol.CreateAllianceCommand
import com.voidalliances.core.protocol.GameSnapshot
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.protocol.ServerEvent
import com.voidalliances.core.protocol.SnapshotUpdatedEvent
import com.voidalliances.core.protocol.SyncStateCommand
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class SerializationRoundTripTest {
    private val json = LocalAuthoritativeServer.DEFAULT_JSON

    @Test
    fun `GameState survives JSON round trip`() {
        val now = 1_700_000_000_000L
        val state = GameStateSeed.newGame(now)
        val encoded = json.encodeToString(GameState.serializer(), state)
        val decoded = json.decodeFromString(GameState.serializer(), encoded)
        assertEquals(state, decoded)
    }

    @Test
    fun `GameSnapshot and ServerEvent survive JSON round trip`() {
        val now = 1_700_000_000_000L
        val state = GameStateSeed.newGame(now)
        val snapshot = GameSnapshot(revision = 42L, serverTimestamp = now, state = state, sessionId = "session_test")
        val encodedSnapshot = json.encodeToString(GameSnapshot.serializer(), snapshot)
        assertEquals(snapshot, json.decodeFromString(GameSnapshot.serializer(), encodedSnapshot))

        val event = SnapshotUpdatedEvent(timestamp = now, revision = 42L, reason = "test")
        val encodedEvent = json.encodeToString(ServerEvent.serializer(), event)
        assertEquals(event, json.decodeFromString(ServerEvent.serializer(), encodedEvent))
    }

    @Test
    fun `PlayerCommand survives JSON round trip`() {
        val commands = listOf<PlayerCommand>(
            com.voidalliances.core.protocol.GetPlayerStateCommand(),
            com.voidalliances.core.protocol.SyncStateCommand(sinceRevision = 7L),
            CreateAllianceCommand(name = "Void Alliance", tag = "VOID")
        )
        commands.forEach { command ->
            val encoded = json.encodeToString(PlayerCommand.serializer(), command)
            val decoded = json.decodeFromString(PlayerCommand.serializer(), encoded)
            assertEquals(command, decoded)
        }
    }

    @Test
    fun `Alliance model survives JSON round trip`() {
        val alliance = Alliance(
            id = "alliance_test",
            name = "Void Alliance",
            tag = "VOID",
            leaderId = "player_local",
            diplomacy = mapOf("player_rival" to DiplomaticStatus.ENEMY)
        )
        val encoded = json.encodeToString(Alliance.serializer(), alliance)
        assertEquals(alliance, json.decodeFromString(Alliance.serializer(), encoded))
    }

    @Test
    fun `LocalAuthoritativeServer restores state after restart`() = runTest {
        val directory = Files.createTempDirectory("void-alliances-serialization").toFile()
        val file = File(directory, "state.json")
        val now = 1_700_000_000_000L
        val first = LocalAuthoritativeServer(storageFile = file, clock = { now })
        first.createAlliance("Void Alliance", "VOID")
        val before = first.getPlayerState()

        val restored = LocalAuthoritativeServer(storageFile = file, clock = { now }).getPlayerState()
        assertEquals(before, restored)
        assertEquals("VOID", restored.player.allianceTag)
    }
}