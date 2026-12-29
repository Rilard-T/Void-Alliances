package com.voidalliances.core.serialization

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SaveSchemaResetTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `old 4-system save with gas giant base resets cleanly into new 24-system galaxy`() = runTest {
        val fresh = GameStateSeed.newGame(now)
        val coreSystemIds = setOf("system_sol", "system_kepler", "system_vega", "system_orion")
        val oldGasBase = Planet(
            id = "planet_old_gas_base",
            systemId = "system_sol",
            ownerId = fresh.player.id,
            name = "Old Orbital Platform",
            biome = Biome.GAS_GIANT,
            orbit = 9,
            slots = listOf(BuildingSlot(slotId = 10, type = BuildingType.GAS_EXTRACTOR, level = 3)),
            resources = Resources(metal = 1_000.0, gas = 1_000.0, crystals = 1_000.0, serverTimestamp = now)
        )
        val oldSave = fresh.copy(
            systems = fresh.systems.filter { it.id in coreSystemIds },
            hyperlanes = emptyList(),
            planets = fresh.planets.filter { it.systemId in coreSystemIds } + oldGasBase,
            anomalies = emptyList(),
            saveSchemaVersion = GameState.LEGACY_SAVE_SCHEMA_VERSION,
            serverTimestamp = now - 60_000L
        )
        assertEquals(4, oldSave.systems.size)

        val dir = Files.createTempDirectory("void-alliances-schema-reset").toFile()
        val file = File(dir, "state.json")
        file.writeText(LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(oldSave))

        val server = LocalAuthoritativeServer(storageFile = file, clock = { now })
        val state = server.getPlayerState()
        assertEquals(24, state.systems.size, "Старый 4-системный сейв должен сброситься в 24-системную Галактику")
        assertEquals(GameState.CURRENT_SAVE_SCHEMA_VERSION, state.saveSchemaVersion)
        assertEquals(fresh.systems, state.systems)
        assertEquals(fresh.hyperlanes, state.hyperlanes)
        assertTrue(state.planets.none { it.id == "planet_old_gas_base" }, "Старая база на газовом гиганте не мигрирует")
        assertTrue(state.planets.none { it.biome == Biome.GAS_GIANT && it.ownerId == fresh.player.id })
        assertEquals(fresh.planets.map { it.id }.sorted(), state.planets.map { it.id }.sorted())
        // Персист после сброса уже несёт новую версию схемы.
        val onDisk = LocalAuthoritativeServer.DEFAULT_JSON.decodeFromString<GameState>(file.readText())
        assertEquals(GameState.CURRENT_SAVE_SCHEMA_VERSION, onDisk.saveSchemaVersion)
    }

    @Test
    fun `legacy JSON without saveSchemaVersion field also triggers clean reset`() = runTest {
        val fresh = GameStateSeed.newGame(now)
        val encoded = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(fresh)
        val withoutVersion = encoded.replace(
            Regex(",\\s*\"saveSchemaVersion\"\\s*:\\s*\\d+"),
            ""
        )
        assertNotEquals(encoded, withoutVersion)
        val dir = Files.createTempDirectory("void-alliances-schema-legacy").toFile()
        val file = File(dir, "legacy.json")
        file.writeText(withoutVersion)
        val server = LocalAuthoritativeServer(storageFile = file, clock = { now })
        val state = server.getPlayerState()
        assertEquals(24, state.systems.size)
        assertEquals(GameState.CURRENT_SAVE_SCHEMA_VERSION, state.saveSchemaVersion)
    }

    @Test
    fun `new save passes JSON round trip and reload`() = runTest {
        val json = LocalAuthoritativeServer.DEFAULT_JSON
        val seed = GameStateSeed.newGame(now)
        val encoded = json.encodeToString(GameState.serializer(), seed)
        val decoded = json.decodeFromString<GameState>(encoded)
        assertEquals(seed, decoded)
        assertEquals(24, decoded.systems.size)
        assertEquals(GameState.CURRENT_SAVE_SCHEMA_VERSION, decoded.saveSchemaVersion)

        val dir = Files.createTempDirectory("void-alliances-schema-new").toFile()
        val file = File(dir, "state.json")
        val first = LocalAuthoritativeServer(storageFile = file, clock = { now })
        val before = first.getPlayerState()
        val restored = LocalAuthoritativeServer(storageFile = file, clock = { now }).getPlayerState()
        assertEquals(before, restored)
        assertEquals(24, restored.systems.size)
        assertEquals(GameState.CURRENT_SAVE_SCHEMA_VERSION, restored.saveSchemaVersion)
    }
}
