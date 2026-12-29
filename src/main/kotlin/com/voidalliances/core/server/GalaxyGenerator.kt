package com.voidalliances.core.server

import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.Hyperlane
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.StarSystem
import kotlin.math.hypot

/**
 * [V66a-1] Детерминированный генератор Большой Галактики на 24 системы.
 *
 * - Ядро (`SOL`, `Kepler Reach`, `Vega Drift`, `Orion Spur`) сохраняет
 *   узнаваемые координаты и идентификаторы.
 * - Гиперсеть — связный граф без случайности: каждая новая система цепляется
 *   к двум ближайшим уже подключённым, поэтому из `SOL` достижимы все 24.
 * - 2–3 стратегических узла-чокпоинта: два Древних варп-реле в ядре и одна
 *   крупная пиратская цитадель на фронтире.
 * - Сетка `gridCode` лежит в диапазоне A1..P24.
 */
object GalaxyGenerator {

    const val SYSTEM_COUNT = 24
    const val HOME_SYSTEM_ID = "system_sol"

    data class GalaxyMap(
        val systems: List<StarSystem>,
        val hyperlanes: List<Hyperlane>
    ) {
        val warpRelays: List<StarSystem> get() = systems.filter { it.checkpoint == HyperCheckpoint.WARP_RELAY }
        val pirateCitadels: List<StarSystem> get() = systems.filter { it.checkpoint == HyperCheckpoint.PIRATE_CITADEL }
        val checkpoints: List<StarSystem> get() = systems.filter { it.checkpoint != HyperCheckpoint.NONE }
    }

    /** Системы фронтира, которые держат пираты (стихийная враждебная сила). */
    val PIRATE_FRONTIER_SYSTEM_IDS: Set<String> = setOf(
        "system_deneb",
        "system_betelgeuse",
        "system_regulus",
        "system_fomalhaut",
        "system_tarazed",
        "system_mira"
    )

    private data class SeedSystem(
        val id: String,
        val name: String,
        val x: Double,
        val y: Double,
        val starClass: StarClass,
        val checkpoint: HyperCheckpoint = HyperCheckpoint.NONE
    )

    private val CORE_SYSTEMS: List<SeedSystem> = listOf(
        SeedSystem("system_sol", "Sol", 0.0, 0.0, StarClass.G),
        SeedSystem("system_kepler", "Kepler Reach", 14.0, 9.0, StarClass.A, HyperCheckpoint.WARP_RELAY),
        SeedSystem("system_vega", "Vega Drift", -17.0, 13.0, StarClass.F, HyperCheckpoint.WARP_RELAY),
        SeedSystem("system_orion", "Orion Spur", 21.0, -15.0, StarClass.K)
    )

    private val FRONTIER_SYSTEMS: List<SeedSystem> = listOf(
        SeedSystem("system_altair", "Altair Gate", 34.0, 2.0, StarClass.M),
        SeedSystem("system_rigel", "Rigel Crossing", 28.0, 24.0, StarClass.BINARY),
        SeedSystem("system_deneb", "Deneb Expanse", -8.0, 34.0, StarClass.PULSAR, HyperCheckpoint.PIRATE_CITADEL),
        SeedSystem("system_antares", "Antares Verge", 42.0, -20.0, StarClass.M),
        SeedSystem("system_procyon", "Procyon Loop", -32.0, 28.0, StarClass.A),
        SeedSystem("system_capella", "Capella Drift", -38.0, -12.0, StarClass.G),
        SeedSystem("system_pollux", "Pollux Reach", -26.0, -32.0, StarClass.K),
        SeedSystem("system_arcturus", "Arcturus Rim", 8.0, -38.0, StarClass.F),
        SeedSystem("system_sirius", "Sirius Bastion", 30.0, -42.0, StarClass.A),
        SeedSystem("system_canopus", "Canopus March", -46.0, 10.0, StarClass.M),
        SeedSystem("system_achernar", "Achernar Rift", -44.0, -34.0, StarClass.BINARY),
        SeedSystem("system_betelgeuse", "Betelgeuse Deep", 18.0, 42.0, StarClass.PULSAR),
        SeedSystem("system_aldebaran", "Aldebaran Hold", 48.0, 14.0, StarClass.K),
        SeedSystem("system_spica", "Spica Threshold", 52.0, -6.0, StarClass.G),
        SeedSystem("system_regulus", "Regulus Spur", -58.0, 26.0, StarClass.A),
        SeedSystem("system_fomalhaut", "Fomalhaut Frontier", -18.0, -56.0, StarClass.M),
        SeedSystem("system_algol", "Algol Fen", 36.0, 46.0, StarClass.F),
        SeedSystem("system_mira", "Mira Shoal", 62.0, 28.0, StarClass.G),
        SeedSystem("system_izar", "Izar Shelf", -62.0, -14.0, StarClass.K),
        SeedSystem("system_tarazed", "Tarazed Deep", -36.0, -54.0, StarClass.BINARY)
    )

    private fun gridCode(index: Int): String {
        val col = ('A' + (index % 16))
        val row = 1 + ((index * 5 + (index / 16) * 11) % 24)
        return "$col$row"
    }

    fun generate(seed: Long = 0L): GalaxyMap {
        val descriptors = CORE_SYSTEMS + FRONTIER_SYSTEMS
        require(descriptors.size == SYSTEM_COUNT)
        val systems = descriptors.mapIndexed { index, d ->
            StarSystem(
                id = d.id,
                name = d.name,
                x = d.x,
                y = d.y,
                starClass = d.starClass,
                gridCode = gridCode(index),
                checkpoint = d.checkpoint
            )
        }
        val byId = systems.associateBy { it.id }

        // Порядок подключения: ядро, затем фронтир от ближних к дальним.
        val ordered = CORE_SYSTEMS.map { it.id } + FRONTIER_SYSTEMS
            .map { it.id }
            .sortedBy { id ->
                val s = byId.getValue(id)
                hypot(s.x, s.y) * 1000.0 + seedCoordsTie(s)
            }

        val edges = sortedSetOf<String>()
        fun addEdge(a: String, b: String) {
            if (a == b) return
            val key = if (a < b) "$a|$b" else "$b|$a"
            edges += key
        }

        // Ядро: цикл SOL — Kepler — Orion — Vega — SOL.
        addEdge("system_sol", "system_kepler")
        addEdge("system_sol", "system_vega")
        addEdge("system_kepler", "system_orion")
        addEdge("system_vega", "system_orion")

        val connected = mutableListOf("system_sol", "system_kepler", "system_vega", "system_orion")
        ordered.drop(4).forEach { id ->
            val current = byId.getValue(id)
            val nearest = connected
                .map { other -> other to hypot(current.x - byId.getValue(other).x, current.y - byId.getValue(other).y) }
                .sortedWith(compareBy({ it.second }, { it.first }))
            addEdge(id, nearest[0].first)
            if (nearest.size > 1) addEdge(id, nearest[1].first)
            connected += id
        }

        // Чокпоинты должны быть настоящими перекрёстками (степень >= 3).
        val checkpointIds = descriptors.filter { it.checkpoint != HyperCheckpoint.NONE }.map { it.id }
        checkpointIds.forEach { cp ->
            var degree = edges.count { it.split('|').contains(cp) }
            if (degree >= 3) return@forEach
            val current = byId.getValue(cp)
            val candidates = systems
                .filter { it.id != cp }
                .filter { other -> edges.none { it == (if (cp < other.id) "$cp|${other.id}" else "${other.id}|$cp") } }
                .map { other -> other.id to hypot(current.x - other.x, current.y - other.y) }
                .sortedWith(compareBy({ it.second }, { it.first }))
            candidates.take(3 - degree).forEach { (otherId, _) -> addEdge(cp, otherId) }
        }

        val hyperlanes = edges.mapIndexed { index, key ->
            val (a, b) = key.split('|')
            Hyperlane(id = "hyperlane_${index + 1}_${a.removePrefix("system_")}_${b.removePrefix("system_")}", fromSystemId = a, toSystemId = b)
        }
        return GalaxyMap(systems = systems, hyperlanes = hyperlanes)
    }

    /** Детерминированный тай-брейк по id без случайности (seed сохраняется в подписи). */
    private fun seedCoordsTie(system: StarSystem): Double =
        (system.id.hashCode().toLong() and 0xFFFFL).toDouble() / 100_000.0

    fun isPirateFrontier(systemId: String): Boolean = systemId in PIRATE_FRONTIER_SYSTEM_IDS

    /** Кластеры смешанных ИИ-альянсов по id систем (назначаются в GameStateSeed). */
    fun aiClusterSystems(): Map<String, List<String>> = mapOf(
        "alliance_vespera" to listOf("system_vega", "system_procyon", "system_capella"),
        "alliance_aegis" to listOf("system_kepler", "system_orion", "system_sirius", "system_antares"),
        "alliance_xylar" to listOf("system_altair", "system_izar", "system_achernar")
    )
}
