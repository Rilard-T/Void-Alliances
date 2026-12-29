package com.voidalliances.core.server

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.GalaxyGraph
import com.voidalliances.core.model.GalaxyRules
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.StarClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Galaxy24GeneratorTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `galaxy has exactly 24 systems in A1-P24 grid and 100 percent hyperlane connectivity from SOL`() {
        val state = GameStateSeed.newGame(now)
        assertEquals(24, state.systems.size)
        assertEquals(24, state.systems.map { it.id }.distinct().size)
        assertEquals(24, state.systems.map { it.gridCode }.distinct().size)
        val gridRegex = Regex("^[A-P]([1-9]|1[0-9]|2[0-4])$")
        state.systems.forEach { system ->
            assertTrue(gridRegex.matches(system.gridCode), "Код сетки ${system.gridCode} вне A1..P24")
        }
        val sol = state.systems.first { it.id == "system_sol" }
        assertEquals("Sol", sol.name)
        assertEquals(StarClass.G, sol.starClass)

        val ids = state.systems.map { it.id }
        assertTrue(
            GalaxyGraph.isConnected(ids, state.hyperlanes, "system_sol"),
            "Любая система должна быть достижима из SOL по гиперсети"
        )
        assertTrue(state.hyperlanes.isNotEmpty())
        assertTrue(state.hyperlanes.all { it.fromSystemId != it.toSystemId })
    }

    @Test
    fun `2 to 3 checkpoints include ancient warp relays and pirate citadel crossroads`() {
        val state = GameStateSeed.newGame(now)
        val checkpoints = state.systems.filter { it.checkpoint != HyperCheckpoint.NONE }
        assertTrue(checkpoints.size in 2..3, "Чокпоинтов должно быть 2–3, было ${checkpoints.size}")
        val relays = checkpoints.filter { it.checkpoint == HyperCheckpoint.WARP_RELAY }
        val citadels = checkpoints.filter { it.checkpoint == HyperCheckpoint.PIRATE_CITADEL }
        assertTrue(relays.isNotEmpty(), "Нужна хотя бы одна система с Древним варп-реле")
        assertTrue(citadels.isNotEmpty(), "Нужна хотя бы одна система с Пиратской цитаделью")
        checkpoints.forEach { system ->
            assertTrue(
                GalaxyGraph.degree(system.id, state.hyperlanes) >= 3,
                "Чокпоинт ${system.id} должен быть перекрёстком гиперсети"
            )
        }

        // Пассивный бонус реле: владельцу/союзнику транзит быстрее, чужим — нет.
        val relay = relays.first()
        val relayPlanet = state.planets.first { it.systemId == relay.id && it.isColonizable }
        val owned = state.copy(
            planets = state.planets.map {
                if (it.id == relayPlanet.id) it.copy(ownerId = state.player.id, capitalFaction = state.player.faction) else it
            }
        )
        val ownFactor = GalaxyGraph.warpRelayTimeFactor(owned, "system_sol", relay.id, state.player.id)
        assertEquals(GalaxyRules.WARP_RELAY_TIME_FACTOR, ownFactor, 1e-9)
        assertEquals(1.0, GalaxyGraph.warpRelayTimeFactor(owned, "system_sol", relay.id, "stranger"), 1e-9)
        assertEquals(1.0, GalaxyGraph.warpRelayTimeFactor(owned, "system_sol", "system_orion", state.player.id), 1e-9)
    }

    @Test
    fun `star classes are diverse and only affect biome and anomaly tables`() {
        val state = GameStateSeed.newGame(now)
        val classes = state.systems.map { it.starClass }.toSet()
        assertTrue(classes.size >= 5, "Классов звёзд должно быть разнообразие: $classes")
        assertTrue(StarClass.PULSAR in classes && StarClass.BINARY in classes)
        // Вариант A: таблицы биомов и аномалий зависят от класса,
        // но в модели нет боевых/экономических модификаторов от StarClass.
        assertTrue(GalaxyRules.biomeWeights(StarClass.PULSAR) != GalaxyRules.biomeWeights(StarClass.G))
        assertTrue(
            GalaxyRules.anomalyWeights(StarClass.PULSAR, 0)[com.voidalliances.core.model.AnomalyType.DERELICT_CRUISER]!! >
                GalaxyRules.anomalyWeights(StarClass.G, 0)[com.voidalliances.core.model.AnomalyType.DERELICT_CRUISER]!!
        )
        val fields = StarClass.entries.flatMap { it.javaClass.declaredFields.map { f -> f.name } }
        assertTrue(fields.none { it.contains("damage", true) || it.contains("armor", true) || it.contains("production", true) })
    }

    @Test
    fun `every system has valid planet count and value grows toward the frontier`() {
        val state = GameStateSeed.newGame(now)
        state.systems.forEach { system ->
            val planets = state.planets.filter { it.systemId == system.id }
            if (system.starClass == StarClass.PULSAR) {
                assertTrue(planets.size in 2..3, "${system.id} (PULSAR): ${planets.size} обломков")
            } else {
                assertTrue(planets.size in 3..5, "${system.id}: ${planets.size} планет")
            }
            assertEquals(planets.size, planets.map { it.orbit }.distinct().size, "Орбиты ${system.id} пересекаются")
        }
        assertTrue(state.planets.any { it.biome == Biome.GAS_GIANT })
        assertTrue(state.planets.any { it.isColonizable })
        // Газовые гиганты никогда не имеют владельца (GOFA).
        state.planets.filter { it.biome == Biome.GAS_GIANT }.forEach {
            assertEquals(null, it.ownerId, "Газовый гигант ${it.id} не должен принадлежать кому-либо")
        }
        // Фронтир богаче стартового кольца (больше ресурсов и бонусов).
        val coreAvg = state.planets
            .filter {
                it.systemId in setOf("system_kepler", "system_vega", "system_orion") &&
                    it.id != "planet_kepler" && it.isColonizable
            }
            .map { it.resources.totalUnits }
            .average()
        val frontierAvg = state.planets
            .filter { GalaxyGenerator.isPirateFrontier(it.systemId) && it.isColonizable }
            .map { it.resources.totalUnits }
            .average()
        assertTrue(frontierAvg > coreAvg, "Фронтир должен быть ценнее стартового кольца: $frontierAvg <= $coreAvg")
    }

    @Test
    fun `generation is deterministic by seed and world seed`() {
        val first = GameStateSeed.newGame(now)
        val second = GameStateSeed.newGame(now)
        assertEquals(first.systems, second.systems)
        assertEquals(first.hyperlanes, second.hyperlanes)
        assertEquals(first.planets, second.planets)
        assertEquals(first.anomalies, second.anomalies)
        assertEquals(first.alliances, second.alliances)
        val mapA = GalaxyGenerator.generate(12345L)
        val mapB = GalaxyGenerator.generate(12345L)
        assertEquals(mapA, mapB)
    }
}
