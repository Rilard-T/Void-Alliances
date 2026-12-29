package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.raid.RookieShield

/**
 * [V66a-1] Лёгкий детерминированный ИИ-тик командующих.
 *
 * Боты смешанных ИИ-альянсов со временем отстраивают свои базы и осторожно
 * расширяются на ближайшие свободные твёрдые планеты по гиперсети.
 *
 * Жёсткие правила:
 *  - никакого `Math.random()` — только `worldSeed` и номер временного окна;
 *  - домашняя система игрока (`SOL`) неприкосновенна всегда;
 *  - при активном `RookieShield` боты не расширяются вовсе (только развивают
 *    уже свои базы), чтобы не душить новичка на старте;
 *  - газовые гиганты (GOFA) не колонизируются;
 *  - пираты вне альянсов и в экспансии не участвуют.
 */
object AiEmpireExpansion {

    /** Окно ИИ-тика: раз в 30 минут. */
    const val TICK_INTERVAL_MS: Long = 30L * 60_000L

    /** Предел уровня ИИ-базы, чтобы лёгкая симуляция оставалась дешёвой. */
    const val MAX_AI_BUILDING_LEVEL: Int = 4

    fun tick(
        state: GameState,
        now: Long,
        config: BalanceConfig = state.balanceConfig,
        intervalMs: Long = TICK_INTERVAL_MS
    ): GameState {
        if (now <= 0L || state.alliances.isEmpty()) return state
        val last = if (state.lastAiEmpireTickAt > 0L) state.lastAiEmpireTickAt else now
        if (now - last < intervalMs) return state
        val window = now / intervalMs.coerceAtLeast(1L)
        val seed = if (state.worldSeed != 0L) state.worldSeed else AllianceAi.DEFAULT_SEED
        val aiAlliances = state.alliances.filter { it.aiMembers.isNotEmpty() && !it.contains(state.player.id) }
        if (aiAlliances.isEmpty()) return state

        var planets = state.planets.associateBy { it.id }.toMutableMap()
        val homeSystemId = state.homeSystemIdOf(state.player.id) ?: "system_sol"
        val empireMaxHq = state.planets
            .filter { it.ownerId == state.player.id }
            .maxOfOrNull { it.hqLevel } ?: 0
        val shieldActive = RookieShield.isActive(
            playerCreatedAt = state.player.createdAt,
            now = now,
            hqLevel = empireMaxHq,
            disabledManually = state.player.rookieShieldDisabledManually,
            rules = config.rookie
        )

        // 1. Развитие баз: каждый тик одна постройка у одного ИИ-альянса.
        val builderAlliance = aiAlliances[Math.floorMod(mix(seed, window, 1L), aiAlliances.size.toLong()).toInt()]
        upgradeOneBase(builderAlliance, planets, seed, window)

        // 2. Осторожная экспансия: при RookieShield не расширяемся.
        if (!shieldActive) {
            val expanderAlliance = aiAlliances[Math.floorMod(mix(seed, window, 2L), aiAlliances.size.toLong()).toInt()]
            tryExpand(expanderAlliance, planets, state, homeSystemId, seed, window)
        }

        return state.copy(
            planets = state.planets.map { planets[it.id] ?: it },
            lastAiEmpireTickAt = now
        )
    }

    private fun upgradeOneBase(
        alliance: Alliance,
        planets: MutableMap<String, Planet>,
        seed: Long,
        window: Long
    ) {
        val owned = planets.values
            .filter { planet -> planet.ownerId != null && alliance.contains(planet.ownerId) && planet.isColonizable }
            .sortedWith(compareBy({ it.systemId }, { it.id }))
        if (owned.isEmpty()) return
        val planet = owned[Math.floorMod(mix(seed, window, 3L), owned.size.toLong()).toInt()]
        val slots = planet.slots.toMutableList()
        val upgradable = slots.indexOfFirst { slot ->
            slot.type != null && slot.level < MAX_AI_BUILDING_LEVEL && !slot.isUpgrading
        }
        if (upgradable >= 0) {
            val slot = slots[upgradable]
            slots[upgradable] = slot.copy(level = slot.level + 1)
            planets[planet.id] = planet.copy(slots = slots)
            return
        }
        val empty = slots.indexOfFirst { it.type == null && !it.isOrbitalSlot }
        if (empty >= 0 && planet.hqLevel > 0) {
            slots[empty] = slots[empty].copy(type = BuildingType.METAL_MINE, level = 1)
            planets[planet.id] = planet.copy(slots = slots)
        }
    }

    private fun tryExpand(
        alliance: Alliance,
        planets: MutableMap<String, Planet>,
        state: GameState,
        playerHomeSystemId: String,
        seed: Long,
        window: Long
    ) {
        val botIds = alliance.aiMembers.map { it.playerId }.toSet()
        val ownedSystemIds = planets.values
            .filter { it.ownerId in botIds }
            .map { it.systemId }
            .toSet()
        if (ownedSystemIds.isEmpty()) return
        val candidateSystemIds = (ownedSystemIds + ownedSystemIds.flatMap { state.hyperNeighbors(it) })
            .distinct()
            .filter { it != playerHomeSystemId }
            .sorted()
        val candidates = candidateSystemIds.flatMap { systemId ->
            planets.values
                .filter { planet ->
                    planet.systemId == systemId &&
                        planet.ownerId == null &&
                        planet.isColonizable &&
                        planet.biome != com.voidalliances.core.model.Biome.GAS_GIANT &&
                        state.system(planet.systemId)?.starClass != com.voidalliances.core.model.StarClass.PULSAR
                }
                .sortedBy { it.id }
        }
        if (candidates.isEmpty()) return
        val target = candidates[Math.floorMod(mix(seed, window, 4L), candidates.size.toLong()).toInt()]
        // Двойная проверка неприкосновенности домашней системы игрока.
        if (target.systemId == playerHomeSystemId) return
        val leaderId = alliance.leaderId.ifBlank { alliance.aiMembers.first().playerId }
        val hasCapital = planets.values.any { it.ownerId == leaderId && it.capitalFaction != null }
        val faction = alliance.member(leaderId)?.faction ?: Faction.AEGIS
        planets[target.id] = target.copy(
            ownerId = leaderId,
            capitalFaction = if (!hasCapital) faction else target.capitalFaction,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 1),
                BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID)
            ),
            garrison = mapOf(TroopType.INFANTRY to 6),
            stationedFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
        )
    }

    private fun mix(seed: Long, window: Long, salt: Long): Long {
        var z = seed xor (window * 0x9E3779B97F4A7C15uL.toLong()) xor (salt * 0xBF58476D1CE4E5B9uL.toLong())
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBuL.toLong()
        return z xor (z ushr 31)
    }
}
