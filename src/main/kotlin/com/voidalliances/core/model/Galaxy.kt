package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * [V66a-1] Спектральный класс звезды (Вариант A).
 *
 * Класс влияет ТОЛЬКО на распределение биомов планет системы и таблицу/редкость
 * спавна аномалий. Он не даёт скрытых боевых или экономических штрафов и не
 * читается формулами урона/добычи/времени полёта.
 */
@Serializable
enum class StarClass(val displayName: String) {
    G("G — жёлтый карлик"),
    A("A — бело-голубая"),
    K("K — оранжевый карлик"),
    M("M — красный карлик"),
    F("F — жёлто-белая"),
    PULSAR("Пульсар"),
    BINARY("Двойная звезда")
}

/**
 * [V66a-1] Стратегический узел гиперсети (чокпоинт).
 *
 * - [WARP_RELAY] — Древнее варп-реле: пассивный бонус скорости транзита для
 *   владельца/альянса, без складов и перевозок.
 * - [PIRATE_CITADEL] — крупная пиратская цитадель на фронтире.
 */
@Serializable
enum class HyperCheckpoint(val displayName: String) {
    NONE("Обычная система"),
    WARP_RELAY("Древнее варп-реле"),
    PIRATE_CITADEL("Пиратская цитадель")
}

/** [V66a-1] Ребро гиперсети между двумя звёздными системами. */
@Serializable
data class Hyperlane(
    val id: String = "",
    val fromSystemId: String = "",
    val toSystemId: String = ""
) {
    fun connects(systemId: String): Boolean = fromSystemId == systemId || toSystemId == systemId
    fun other(systemId: String): String = if (fromSystemId == systemId) toSystemId else fromSystemId
}

/**
 * [V66a-1] Правила Варианта A для [StarClass] и бонус варп-реле.
 *
 * Детерминированно и без скрытых боевых/экономических модификаторов.
 */
object GalaxyRules {

    /** Доля ускорения транзита через Древнее варп-реле (12%). */
    const val WARP_RELAY_TIME_BONUS: Double = 0.12
    const val WARP_RELAY_TIME_FACTOR: Double = 1.0 - WARP_RELAY_TIME_BONUS

    /** Веса биомов для класса звезды (Вариант A: только биомы). */
    fun biomeWeights(starClass: StarClass): Map<Biome, Int> = when (starClass) {
        StarClass.G -> mapOf(
            Biome.TERRAN to 30, Biome.DESERT to 18, Biome.ICE to 14,
            Biome.VOLCANIC to 12, Biome.BARREN to 10, Biome.TOXIC to 8,
            Biome.CRYSTAL to 4, Biome.GAS_GIANT to 4
        )
        StarClass.A -> mapOf(
            Biome.TERRAN to 20, Biome.DESERT to 18, Biome.ICE to 16,
            Biome.VOLCANIC to 14, Biome.CRYSTAL to 12, Biome.BARREN to 8,
            Biome.TOXIC to 6, Biome.GAS_GIANT to 6
        )
        StarClass.F -> mapOf(
            Biome.TERRAN to 26, Biome.DESERT to 16, Biome.ICE to 14,
            Biome.VOLCANIC to 12, Biome.TOXIC to 12, Biome.BARREN to 10,
            Biome.CRYSTAL to 5, Biome.GAS_GIANT to 5
        )
        StarClass.K -> mapOf(
            Biome.TERRAN to 24, Biome.DESERT to 20, Biome.BARREN to 16,
            Biome.VOLCANIC to 12, Biome.ICE to 10, Biome.CRYSTAL to 8,
            Biome.TOXIC to 6, Biome.GAS_GIANT to 4
        )
        StarClass.M -> mapOf(
            Biome.BARREN to 24, Biome.DESERT to 20, Biome.ICE to 16,
            Biome.VOLCANIC to 14, Biome.TERRAN to 10, Biome.CRYSTAL to 8,
            Biome.TOXIC to 5, Biome.GAS_GIANT to 3
        )
        StarClass.PULSAR -> mapOf(
            Biome.CRYSTAL to 42,
            Biome.VOLCANIC to 32,
            Biome.BARREN to 26
        )
        StarClass.BINARY -> mapOf(
            Biome.CRYSTAL to 22, Biome.VOLCANIC to 18, Biome.DESERT to 16,
            Biome.ICE to 14, Biome.TERRAN to 12, Biome.TOXIC to 8,
            Biome.BARREN to 6, Biome.GAS_GIANT to 4
        )
    }

    /** Детерминированный выбор биома по классу звезды и броску [roll] [0, total). */
    fun pickBiome(starClass: StarClass, roll: Int): Biome {
        val weights = biomeWeights(starClass)
        var remaining = roll.coerceAtLeast(0)
        Biome.entries.forEach { biome ->
            val weight = weights[biome] ?: 0
            if (remaining < weight) return biome
            remaining -= weight
        }
        return Biome.BARREN
    }

    fun biomeTotalWeight(starClass: StarClass): Int = biomeWeights(starClass).values.sum()

    /**
     * Таблица аномалий: класс звезды влияет только на редкость и тип спавна.
     * Для PULSAR/BINARY выше вес ценных аномалий; газовые гиганты повышают
     * шанс газовой аномалии (GOFA-модель).
     */
    fun anomalyWeights(starClass: StarClass, gasGiantsInSystem: Int): Map<AnomalyType, Int> {
        val gasBonus = gasGiantsInSystem.coerceAtLeast(0) * 14
        // [V66c] Пульсарные системы — честные рейдовые зоны без колонизации:
        // усиленный шанс боевых и кристаллических аномалий без скрытых штрафов для флота.
        if (starClass == StarClass.PULSAR) {
            return mapOf(
                AnomalyType.PIRATE_AMBUSH to 40,
                AnomalyType.DERELICT_CRUISER to 46,
                AnomalyType.ASTEROID_CACHE to 34,
                AnomalyType.GAS_ANOMALY to 4 + gasBonus
            )
        }
        val rareBonus = when (starClass) {
            StarClass.PULSAR -> 18
            StarClass.BINARY -> 12
            StarClass.A -> 6
            StarClass.F -> 4
            StarClass.G -> 2
            StarClass.K -> 1
            StarClass.M -> 0
        }
        return mapOf(
            AnomalyType.PIRATE_AMBUSH to 30,
            AnomalyType.DERELICT_CRUISER to 24 + rareBonus,
            AnomalyType.ASTEROID_CACHE to 20,
            AnomalyType.GAS_ANOMALY to 10 + gasBonus + rareBonus / 2
        )
    }

    /** Детерминированный выбор типа аномалии по таблице [StarClass] и газовым гигантам. */
    fun pickAnomalyType(starClass: StarClass, gasGiantsInSystem: Int, roll: Int): AnomalyType {
        val weights = anomalyWeights(starClass, gasGiantsInSystem)
        val total = weights.values.sum().coerceAtLeast(1)
        var remaining = Math.floorMod(roll, total)
        AnomalyType.entries.forEach { type ->
            val weight = weights[type] ?: 0
            if (remaining < weight) return type
            remaining -= weight
        }
        return AnomalyType.ASTEROID_CACHE
    }

    /** Шанс газовой аномалии в системе (детерминированная таблица, не RNG). */
    fun gasAnomalyChance(starClass: StarClass, gasGiantsInSystem: Int): Double {
        val weights = anomalyWeights(starClass, gasGiantsInSystem)
        val total = weights.values.sum().coerceAtLeast(1)
        return (weights[AnomalyType.GAS_ANOMALY] ?: 0).toDouble() / total
    }

    /** Есть ли в системе Древнее варп-реле. */
    fun hasWarpRelay(system: StarSystem?): Boolean =
        system?.checkpoint == HyperCheckpoint.WARP_RELAY
}

/**
 * [V66a-1] Гиперсеть: проверка связности и пассивный бонус варп-реле.
 */
object GalaxyGraph {

    /** Все системы, достижимые из [startSystemId] по гиперлиниям. */
    fun reachable(systemIds: Collection<String>, hyperlanes: List<Hyperlane>, startSystemId: String): Set<String> {
        if (startSystemId !in systemIds) return emptySet()
        val adjacency = HashMap<String, MutableList<String>>()
        systemIds.forEach { adjacency[it] = mutableListOf() }
        hyperlanes.forEach { lane ->
            if (lane.fromSystemId in adjacency && lane.toSystemId in adjacency) {
                adjacency.getValue(lane.fromSystemId) += lane.toSystemId
                adjacency.getValue(lane.toSystemId) += lane.fromSystemId
            }
        }
        val visited = mutableSetOf(startSystemId)
        val queue = ArrayDeque<String>()
        queue += startSystemId
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            adjacency[current].orEmpty().forEach { next ->
                if (visited.add(next)) queue += next
            }
        }
        return visited
    }

    /** Связна ли гиперсеть: из [startSystemId] достижимы все [systemIds]. */
    fun isConnected(systemIds: Collection<String>, hyperlanes: List<Hyperlane>, startSystemId: String): Boolean =
        systemIds.isNotEmpty() && reachable(systemIds, hyperlanes, startSystemId).size == systemIds.size

    fun degree(systemId: String, hyperlanes: List<Hyperlane>): Int =
        hyperlanes.count { it.connects(systemId) }

    /**
     * Владеет ли [playerId] или его альянс системой [systemId].
     * Владение — хотя бы одна планета системы принадлежит игроку/союзнику.
     */
    fun systemControlledBy(state: GameState, systemId: String, playerId: String?): Boolean {
        if (playerId == null) return false
        val alliance = state.alliances.firstOrNull { it.contains(playerId) }
        return state.planets.any { planet ->
            if (planet.systemId != systemId) return@any false
            val ownerId = planet.ownerId ?: return@any false
            ownerId == playerId ||
                (alliance != null && (
                    alliance.contains(ownerId) || alliance.diplomacy[ownerId] == DiplomaticStatus.ALLY
                    ))
        }
    }

    /**
     * Пассивный бонус Древнего варп-реле для транзита между системами.
     *
     * Работает без складов и перевозок: если система-узел с реле принадлежит
     * владельцу флота или его альянсу, transit ускоряется на 12%.
     * Возвращает множитель времени (`< 1.0` — ускорение, иначе `1.0`).
     */
    fun warpRelayTimeFactor(
        state: GameState,
        fromSystemId: String?,
        toSystemId: String?,
        playerId: String?
    ): Double {
        if (fromSystemId == null || toSystemId == null || fromSystemId == toSystemId) return 1.0
        val touchesRelay = listOf(fromSystemId, toSystemId).any { systemId ->
            val system = state.system(systemId)
            GalaxyRules.hasWarpRelay(system) &&
                systemControlledBy(state, systemId, playerId)
        }
        return if (touchesRelay) GalaxyRules.WARP_RELAY_TIME_FACTOR else 1.0
    }
}

/**
 * [V66a-1] Инварианты альянсов: пираты строго вне альянсов.
 */
object AllianceRules {
    fun isPirateFaction(faction: Faction): Boolean = faction == Faction.PIRATES

    fun isPirateId(playerId: String?): Boolean =
        playerId != null && (playerId == SpaceAnomaly.PIRATE_OWNER_ID || playerId.startsWith("npc_pirate"))

    /** Может ли участник с [faction]/[playerId] вступить в альянс. */
    fun canJoinAlliance(playerId: String?, faction: Faction): Boolean =
        !isPirateFaction(faction) && !isPirateId(playerId)
}
