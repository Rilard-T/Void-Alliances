package com.voidalliances.core.server

import com.voidalliances.core.model.Faction
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileSessionFixTest {

    private var now: Long = 1_700_000_000_000L

    private fun server(storageFile: File? = null) =
        LocalAuthoritativeServer(storageFile = storageFile, clock = { now })

    @Test
    fun `initializeProfile activates profile on clean start`() = runTest {
        val game = server()
        assertFalse(game.getPlayerState().profileInitialized)
        val state = game.initializeProfile("Commander", Faction.AEGIS)
        assertTrue(state.profileInitialized)
        assertEquals("Commander", state.player.nickname)
        assertEquals(Faction.AEGIS, state.player.faction)
        assertTrue(game.getPlayerState().profileInitialized)
    }

    @Test
    fun `resetSession returns to clean start and reopens profile selection`() = runTest {
        val dir = Files.createTempDirectory("void-alliances-reset").toFile()
        val file = File(dir, "void_alliances_save.json")
        val game = server(file)
        game.initializeProfile("Commander", Faction.KRYOS)
        assertTrue(game.getPlayerState().profileInitialized)

        game.resetSession()

        assertFalse(game.getPlayerState().profileInitialized)
        // Reset persists a fresh seed, so a new server reads the uninitialised state.
        val reloaded = LocalAuthoritativeServer(storageFile = file, clock = { now })
        assertFalse(reloaded.getPlayerState().profileInitialized)
    }
}
