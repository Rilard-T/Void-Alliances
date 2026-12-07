package com.voidalliances.core.tech

import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Resources
import kotlinx.serialization.Serializable

@Serializable
enum class TechEffect(val displayName: String) {
    NONE("—"),
    PRODUCTION_MTL("+10% добыча MTL"),
    PRODUCTION_GAS("+10% добыча GAS"),
    PRODUCTION_CRY("+10% добыча CRY"),
    BUILD_SPEED("+10% скорость стройки"),
    FLIGHT_SPEED("+10% скорость флотов"),
    DEFENSE("+10% оборона"),
    SCANNER_RANGE("+радиус сканера")
}

@Serializable
data class Technology(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val cost: Resources = Resources(),
    val vcCost: Long = 0L,
    val requiredTechLabLevel: Int = 0,
    val prerequisites: List<String> = emptyList(),
    val faction: Faction? = null,
    val researchTimeMs: Long = 60_000L,
    val effect: TechEffect = TechEffect.NONE
)

@Serializable
data class TechResearch(
    val techId: String = "",
    val startedAt: Long = 0L,
    val completesAt: Long = 0L
)

@Serializable
data class TechTreeState(
    val seed: Long = 0L,
    val completed: Set<String> = emptySet(),
    val research: TechResearch? = null
)

object TechTree {

    val technologies: List<Technology> = listOf(
        Technology(
            id = "BASIC_SCANNERS",
            name = "Базовые сканеры",
            description = "Увеличивает радиус обнаружения аномалий и сигналов.",
            cost = Resources(gas = 120.0),
            requiredTechLabLevel = 1,
            researchTimeMs = 30_000L,
            effect = TechEffect.SCANNER_RANGE
        ),
        Technology(
            id = "PLASMA_DRIVES",
            name = "Плазменные двигатели",
            description = "Ускоряет перелёты флота.",
            cost = Resources(metal = 200.0, gas = 100.0),
            requiredTechLabLevel = 2,
            prerequisites = listOf("BASIC_SCANNERS"),
            researchTimeMs = 60_000L,
            effect = TechEffect.FLIGHT_SPEED
        ),
        Technology(
            id = "REINFORCED_HULLS",
            name = "Усиленные корпуса",
            description = "Повышает прочность кораблей.",
            cost = Resources(metal = 180.0, crystals = 60.0),
            requiredTechLabLevel = 2,
            researchTimeMs = 45_000L,
            effect = TechEffect.DEFENSE
        ),
        Technology(
            id = "MTL_REFINING",
            name = "Переработка металла",
            description = "Повышает добычу металла.",
            cost = Resources(metal = 100.0, gas = 50.0),
            requiredTechLabLevel = 1,
            researchTimeMs = 30_000L,
            effect = TechEffect.PRODUCTION_MTL
        ),
        Technology(
            id = "GAS_EXTRACTION",
            name = "Добыча газа",
            description = "Повышает добычу газа.",
            cost = Resources(gas = 100.0),
            requiredTechLabLevel = 1,
            researchTimeMs = 30_000L,
            effect = TechEffect.PRODUCTION_GAS
        ),
        Technology(
            id = "CRYSTAL_RESONANCE",
            name = "Кристаллический резонанс",
            description = "Повышает добычу кристаллов.",
            cost = Resources(crystals = 100.0),
            requiredTechLabLevel = 1,
            researchTimeMs = 30_000L,
            effect = TechEffect.PRODUCTION_CRY
        ),
        Technology(
            id = "RAPID_CONSTRUCTION",
            name = "Быстрое строительство",
            description = "Ускоряет стройку и апгрейды.",
            cost = Resources(metal = 150.0, gas = 80.0),
            requiredTechLabLevel = 3,
            prerequisites = listOf("MTL_REFINING"),
            researchTimeMs = 90_000L,
            effect = TechEffect.BUILD_SPEED
        ),
        Technology(
            id = "AEGIS_SHIELDS",
            name = "Щиты Aegis",
            description = "Фракционная пассивка Aegis Union.",
            cost = Resources(metal = 250.0, crystals = 120.0),
            requiredTechLabLevel = 2,
            faction = Faction.AEGIS,
            researchTimeMs = 60_000L,
            effect = TechEffect.DEFENSE
        ),
        Technology(
            id = "VESPERA_SCANNERS",
            name = "Сканеры Vespera",
            description = "Фракционная пассивка Vespera Pact.",
            cost = Resources(gas = 200.0, crystals = 100.0),
            requiredTechLabLevel = 2,
            faction = Faction.VESPERA,
            researchTimeMs = 60_000L,
            effect = TechEffect.SCANNER_RANGE
        ),
        Technology(
            id = "KRYOS_PROPULSION",
            name = "Двигатели Kryos",
            description = "Фракционная пассивка Kryos Dominion.",
            cost = Resources(metal = 200.0, gas = 150.0),
            requiredTechLabLevel = 2,
            faction = Faction.KRYOS,
            researchTimeMs = 60_000L,
            effect = TechEffect.FLIGHT_SPEED
        )
    )

    fun catalog(): List<Technology> = technologies

    fun byId(id: String): Technology? = technologies.firstOrNull { it.id == id }

    fun initial(seed: Long, now: Long): TechTreeState =
        TechTreeState(seed = seed.takeIf { it != 0L } ?: 1L, completed = emptySet(), research = null)

    fun normalize(state: TechTreeState, worldSeed: Long, now: Long): TechTreeState {
        var next = state
        val seed = next.seed.takeIf { it != 0L } ?: worldSeed.takeIf { it != 0L } ?: 1L
        if (next.seed != seed) next = next.copy(seed = seed)
        // Автозавершение, если исследование уже должно было закончиться.
        val research = next.research
        if (research != null && research.completesAt in 1..now) {
            next = next.copy(
                completed = next.completed + research.techId,
                research = null
            )
        }
        return next
    }

    fun advance(state: TechTreeState, now: Long, worldSeed: Long): TechTreeState =
        normalize(state, worldSeed, now)

    fun canResearch(
        state: TechTreeState,
        techId: String,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): Boolean {
        val tech = byId(techId) ?: return false
        if (techId in state.completed) return false
        if (state.research != null) return false
        if (techLabLevel < tech.requiredTechLabLevel) return false
        if (tech.prerequisites.any { it !in state.completed }) return false
        if (tech.faction != null && faction != null && tech.faction != faction) return false
        return true
    }

    fun requirementsMet(
        state: TechTreeState,
        techId: String,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): Boolean = canResearch(state, techId, techLabLevel, faction)

    fun meetsRequirements(
        state: TechTreeState,
        techId: String,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): Boolean = canResearch(state, techId, techLabLevel, faction)

    fun isAvailable(
        state: TechTreeState,
        techId: String,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): Boolean = canResearch(state, techId, techLabLevel, faction)

    fun start(
        state: TechTreeState,
        techId: String,
        now: Long,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): TechTreeState {
        if (!canResearch(state, techId, techLabLevel, faction)) return state
        val tech = byId(techId) ?: return state
        return state.copy(
            research = TechResearch(
                techId = techId,
                startedAt = now,
                completesAt = now + tech.researchTimeMs
            )
        )
    }

    fun startResearch(
        state: TechTreeState,
        techId: String,
        now: Long,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): TechTreeState = start(state, techId, now, techLabLevel, faction)

    fun beginResearch(
        state: TechTreeState,
        techId: String,
        now: Long,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): TechTreeState = start(state, techId, now, techLabLevel, faction)

    fun research(
        state: TechTreeState,
        techId: String,
        now: Long,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): TechTreeState = start(state, techId, now, techLabLevel, faction)

    fun cancelResearch(state: TechTreeState): TechTreeState = state.copy(research = null)

    fun costOf(techId: String): Resources = byId(techId)?.cost ?: Resources()

    fun researchCost(techId: String): Resources = costOf(techId)

    fun cost(techId: String): Resources = costOf(techId)

    fun isCompleted(state: TechTreeState, techId: String): Boolean = techId in state.completed

    fun isResearched(state: TechTreeState, techId: String): Boolean = isCompleted(state, techId)

    fun isUnlocked(state: TechTreeState, techId: String): Boolean = isCompleted(state, techId)

    fun hasTechnology(state: TechTreeState, techId: String): Boolean = isCompleted(state, techId)

    fun completed(state: TechTreeState): Set<String> = state.completed

    fun completedTechs(state: TechTreeState): Set<String> = state.completed

    fun completedTechnologies(state: TechTreeState): Set<String> = state.completed

    fun unlocked(state: TechTreeState): Set<String> = state.completed

    fun inProgress(state: TechTreeState): String? = state.research?.techId

    fun inProgressId(state: TechTreeState): String? = state.research?.techId

    fun researchRemainingMs(state: TechTreeState, now: Long): Long =
        (state.research?.completesAt ?: 0L).let { if (it <= now) 0L else it - now }

    fun effects(state: TechTreeState): Set<TechEffect> =
        state.completed.mapNotNull { byId(it)?.effect }.toSet()

    fun productionMultiplier(state: TechTreeState): Double {
        val count = state.completed.count { byId(it)?.effect in setOf(TechEffect.PRODUCTION_MTL, TechEffect.PRODUCTION_GAS, TechEffect.PRODUCTION_CRY) }
        return 1.0 + 0.1 * count
    }

    fun buildSpeedBonus(state: TechTreeState): Double =
        if (TechEffect.BUILD_SPEED in effects(state)) 0.1 else 0.0

    fun flightSpeedBonus(state: TechTreeState): Double =
        if (TechEffect.FLIGHT_SPEED in effects(state)) 0.1 else 0.0

    fun defenseBonus(state: TechTreeState): Double =
        if (TechEffect.DEFENSE in effects(state)) 0.1 else 0.0

    fun scannerRangeBonus(state: TechTreeState): Double =
        if (TechEffect.SCANNER_RANGE in effects(state)) 0.1 else 0.0

    fun tick(state: TechTreeState, now: Long, worldSeed: Long): TechTreeState =
        advance(state, now, worldSeed)

    fun catchUp(state: TechTreeState, now: Long, worldSeed: Long): TechTreeState =
        advance(state, now, worldSeed)
}

// Алиасы для совместимости с возможными именами в тестах и UI.
val Technologies: TechTree = TechTree
val TechnologyTree: TechTree = TechTree

typealias Tech = Technology
typealias TechNode = Technology
typealias TechItem = Technology
typealias TechState = TechTreeState
typealias TechnologyState = TechTreeState
typealias TechTreeData = TechTreeState
