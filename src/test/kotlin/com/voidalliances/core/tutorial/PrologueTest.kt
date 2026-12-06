package com.voidalliances.core.tutorial

import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.server.LocalGameServer
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrologueTest {

    private val now = 1_700_000_000_000L

    private fun player() = PlayerProfile(
        id = "player_local",
        nickname = "Commander",
        faction = Faction.VESPERA
    )

    private fun state(
        planets: List<Planet> = emptyList(),
        alliances: List<Alliance> = emptyList(),
        progress: PrologueProgress = PrologueProgress()
    ) = GameState(
        player = player(),
        planets = planets,
        alliances = alliances,
        serverTimestamp = now,
        prologue = progress
    )

    private fun planet(slots: List<BuildingSlot>) = Planet(
        id = "planet_helios",
        systemId = "system_sol",
        ownerId = "player_local",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        slots = slots
    )

    @Test
    fun stepsCompleteInAnyOrder() {
        var progress = PrologueProgress()
        progress = Prologue.mark(progress, PrologueStep.ALLIANCE, now)
        progress = Prologue.mark(progress, PrologueStep.BUILDING, now + 1L)
        assertEquals(
            setOf(PrologueStep.ALLIANCE, PrologueStep.BUILDING),
            progress.completed
        )
        // Подсказка предлагает только ещё не пройденный шаг, но не блокирует.
        assertEquals(PrologueStep.SYSTEM_MAP, progress.nextHint)
        assertEquals(now, progress.startedAt)
    }

    @Test
    fun markIsIdempotent() {
        val first = Prologue.mark(PrologueProgress(), PrologueStep.MISSION, now)
        val repeated = Prologue.mark(first, PrologueStep.MISSION, now + 5_000L)
        assertEquals(first, repeated)
    }

    @Test
    fun dismissedPrologueHasNoHintsOrProgress() {
        val dismissed = PrologueProgress(dismissed = true)
        assertNull(dismissed.nextHint)
        assertEquals(dismissed, Prologue.mark(dismissed, PrologueStep.SHIPYARD, now))
        assertTrue(Prologue.detect(state(), state()).isEmpty())
    }

    @Test
    fun completedPrologueHasNoHints() {
        var progress = PrologueProgress()
        PrologueStep.entries.forEach { progress = Prologue.mark(progress, it, now) }
        assertTrue(progress.isComplete)
        assertNull(progress.nextHint)
    }

    @Test
    fun detectsBuildingUpgradeAndCompletion() {
        val before = state(
            planets = listOf(planet(listOf(BuildingSlot(slotId = 0, type = null, level = 0))))
        )
        val started = state(
            planets = listOf(
                planet(listOf(BuildingSlot(slotId = 0, type = BuildingType.METAL_MINE, level = 0)))
            )
        )
        val completed = state(
            planets = listOf(
                planet(listOf(BuildingSlot(slotId = 0, type = BuildingType.METAL_MINE, level = 1)))
            )
        )
        assertTrue(Prologue.detect(before, started).contains(PrologueStep.BUILDING))
        assertTrue(Prologue.detect(before, completed).contains(PrologueStep.BUILDING))
    }

    @Test
    fun detectsOrbitalDefense() {
        val before = state(
            planets = listOf(planet(listOf(BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID))))
        )
        val after = state(
            planets = listOf(
                planet(
                    listOf(
                        BuildingSlot(
                            slotId = BuildingSlot.ORBITAL_SLOT_ID,
                            type = BuildingType.ORBITAL_DEFENSE,
                            level = 1
                        )
                    )
                )
            )
        )
        assertTrue(Prologue.detect(before, after).contains(PrologueStep.DEFENSE))
    }

    @Test
    fun detectsAllianceJoin() {
        val before = state()
        val alliance = Alliance(
            id = "alliance_local",
            name = "Local Pact",
            tag = "LOC",
            leaderId = "player_local",
            members = listOf(
                AllianceMember(
                    playerId = "player_local",
                    nickname = "Commander",
                    faction = Faction.VESPERA,
                    role = AllianceRole.LEADER,
                    joinedAt = now
                )
            ),
            createdAt = now
        )
        val after = state(alliances = listOf(alliance))
        assertTrue(Prologue.detect(before, after).contains(PrologueStep.ALLIANCE))
        assertFalse(Prologue.detect(after, after).contains(PrologueStep.ALLIANCE))
    }

    @Test
    fun transportPropagatesMarkAndDismissPrologue() = runTest {
        val underlying = LocalAuthoritativeServer(clock = { now }, seed = GameStateSeed.newGame(now))
        val transport = LocalServerTransport(LocalGameServer(underlying, playerId = underlying.state.value.player.id))

        val marked = transport.markPrologueStep(PrologueStep.SYSTEM_MAP)
        assertTrue(PrologueStep.SYSTEM_MAP in marked.prologue.completed)
        assertFalse(marked.prologue.dismissed)

        val dismissed = transport.dismissPrologue()
        assertTrue(dismissed.prologue.dismissed)
        assertNull(dismissed.prologue.nextHint)
        assertTrue(transport.state.value.prologue.dismissed)
    }
}
