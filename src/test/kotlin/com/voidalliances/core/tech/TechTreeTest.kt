package com.voidalliances.core.tech

import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Resources
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TechTreeTest {

    private val now = 1_700_000_000_000L

    @Test
    fun requirementsAndCost() {
        val state = TechTree.initial(42L, now)
        // Базовый уровень лаборатории 0: ничего недоступно.
        assertFalse(TechTree.canResearch(state, "BASIC_SCANNERS", 0))
        // Уровень 1 открывает базовую технологию.
        assertTrue(TechTree.canResearch(state, "BASIC_SCANNERS", 1))
        assertEquals(Resources(gas = 120.0), TechTree.costOf("BASIC_SCANNERS"))
        // Несуществующая технология недоступна.
        assertFalse(TechTree.canResearch(state, "NOPE", 5))
        assertNull(TechTree.byId("NOPE"))
    }

    @Test
    fun prerequisitesBlockResearch() {
        val state = TechTree.initial(42L, now)
        // PLASMA_DRIVES требует BASIC_SCANNERS.
        assertFalse(TechTree.canResearch(state, "PLASMA_DRIVES", 2))
        val afterBasic = TechTree.start(state, "BASIC_SCANNERS", now, 1)
        val completed = TechTree.advance(afterBasic, now + 30_000L, 42L)
        assertTrue(TechTree.isCompleted(completed, "BASIC_SCANNERS"))
        assertTrue(TechTree.canResearch(completed, "PLASMA_DRIVES", 2))
    }

    @Test
    fun researchCompletesAndAppliesEffects() {
        val state = TechTree.initial(42L, now)
        val started = TechTree.start(state, "MTL_REFINING", now, 1)
        assertNotNull(started.research)
        assertEquals("MTL_REFINING", TechTree.inProgress(started))
        // До срока не завершено.
        val mid = TechTree.advance(started, now + 10_000L, 42L)
        assertEquals("MTL_REFINING", TechTree.inProgress(mid))
        // После срока завершено и эффект применён.
        val done = TechTree.advance(started, now + 30_000L, 42L)
        assertNull(done.research)
        assertTrue(TechTree.isCompleted(done, "MTL_REFINING"))
        assertTrue(TechEffect.PRODUCTION_MTL in TechTree.effects(done))
        assertTrue(TechTree.productionMultiplier(done) > 1.0)
    }

    @Test
    fun factionLockedTech() {
        val state = TechTree.initial(42L, now)
        assertFalse(TechTree.canResearch(state, "AEGIS_SHIELDS", 2, com.voidalliances.core.model.Faction.KRYOS))
        assertTrue(TechTree.canResearch(state, "AEGIS_SHIELDS", 2, com.voidalliances.core.model.Faction.AEGIS))
    }

    @Test
    fun cancelResearch() {
        val state = TechTree.initial(42L, now)
        val started = TechTree.start(state, "BASIC_SCANNERS", now, 1)
        val cancelled = TechTree.cancelResearch(started)
        assertNull(cancelled.research)
        assertFalse(TechTree.isCompleted(cancelled, "BASIC_SCANNERS"))
    }

    @Test
    fun oldSaveDecodesWithEmptyTechTree() {
        val json = LocalAuthoritativeServer.DEFAULT_JSON
        val legacy = """{"player":{"id":"p_old","nickname":"Old","faction":"AEGIS"}}"""
        val state = json.decodeFromString(GameState.serializer(), legacy)
        assertEquals(TechTreeState(), state.techTree)
        val normalized = TechTree.normalize(state.techTree, 99L, now)
        assertEquals(99L, normalized.seed)
    }

    @Test
    fun deterministicInitial() {
        assertEquals(TechTree.initial(7L, now), TechTree.initial(7L, now))
    }
}
