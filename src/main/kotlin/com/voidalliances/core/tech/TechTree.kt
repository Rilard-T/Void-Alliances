package com.voidalliances.core.tech

import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import kotlinx.serialization.Serializable
import kotlin.math.ceil

@Serializable
enum class TechEffect(val displayName: String) {
    NONE("—"),
    PRODUCTION_MTL("+10% добыча MTL"),
    PRODUCTION_GAS("+10% добыча GAS"),
    PRODUCTION_CRY("+10% добыча CRY"),
    BUILD_SPEED("+10% скорость стройки"),
    FLIGHT_SPEED("+10% скорость флотов"),
    DEFENSE("+10% оборона"),
    SCANNER_RANGE("+радиус сканера"),
    LOGISTICS("+15% трюм и трофейный отсек")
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
    val completesAt: Long = 0L,
    val sourcePlanetId: String? = null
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
            cost = Resources(metal = 950.0, gas = 580.0, crystals = 180.0),
            requiredTechLabLevel = 3,
            prerequisites = listOf("MTL_REFINING"),
            researchTimeMs = 90_000L,
            effect = TechEffect.BUILD_SPEED
        ),
        Technology(
            id = "LOGISTICS_1",
            name = "Логистика I",
            description = "Увеличивает вместимость грузовых трюмов и трофейных отсеков на 15%.",
            cost = Resources(metal = 140.0, gas = 90.0, crystals = 30.0),
            requiredTechLabLevel = 1,
            researchTimeMs = 35_000L,
            effect = TechEffect.LOGISTICS
        ),
        Technology(
            id = "LOGISTICS_2",
            name = "Логистика II",
            description = "Дополнительно увеличивает вместимость трюмов и трофейных отсеков на 15%.",
            cost = Resources(metal = 260.0, gas = 170.0, crystals = 60.0),
            requiredTechLabLevel = 2,
            prerequisites = listOf("LOGISTICS_1"),
            researchTimeMs = 65_000L,
            effect = TechEffect.LOGISTICS
        ),
        Technology(
            id = "LOGISTICS_3",
            name = "Логистика III",
            description = "Продвинутая компоновка отсеков: ещё +15% к трюму и трофейному отсеку.",
            cost = Resources(metal = 1_100.0, gas = 720.0, crystals = 260.0),
            requiredTechLabLevel = 3,
            prerequisites = listOf("LOGISTICS_2"),
            researchTimeMs = 110_000L,
            effect = TechEffect.LOGISTICS
        ),
        Technology(
            id = "AEGIS_SHIELDS",
            name = "Щиты Эгиды",
            description = "Фракционная пассивка Союза Эгиды.",
            cost = Resources(metal = 250.0, crystals = 120.0),
            requiredTechLabLevel = 2,
            faction = Faction.AEGIS,
            researchTimeMs = 60_000L,
            effect = TechEffect.DEFENSE
        ),
        Technology(
            id = "VESPERA_SCANNERS",
            name = "Сканеры Весперы",
            description = "Фракционная пассивка Пакта Весперы.",
            cost = Resources(gas = 200.0, crystals = 100.0),
            requiredTechLabLevel = 2,
            faction = Faction.VESPERA,
            researchTimeMs = 60_000L,
            effect = TechEffect.SCANNER_RANGE
        ),
        Technology(
            id = "XYLAR_PROPULSION",
            name = "Двигатели Ксилара",
            description = "Фракционная пассивка Улья Ксилар.",
            cost = Resources(metal = 200.0, gas = 150.0),
            requiredTechLabLevel = 2,
            faction = Faction.XYLAR,
            researchTimeMs = 60_000L,
            effect = TechEffect.FLIGHT_SPEED
        )
    )

    const val BONUS_PER_TECH = 0.10

    fun catalog(): List<Technology> = technologies

    fun byId(id: String): Technology? = technologies.firstOrNull { it.id == id }

    fun initial(seed: Long, now: Long): TechTreeState =
        TechTreeState(seed = seed.takeIf { it != 0L } ?: 1L, completed = emptySet(), research = null)

    fun normalize(state: TechTreeState, worldSeed: Long, now: Long): TechTreeState {
        var next = state
        val seed = next.seed.takeIf { it != 0L } ?: worldSeed.takeIf { it != 0L } ?: 1L
        if (next.seed != seed) next = next.copy(seed = seed)
        // Автозавершение, если исследование уже должно было закончиться,
        // или очистка битой/неизвестной записи исследования (защита от вечно зависшего таймера).
        val research = next.research
        if (research != null) {
            if (byId(research.techId) == null) {
                next = next.copy(research = null)
            } else if (research.completesAt <= now) {
                next = next.copy(
                    completed = next.completed + research.techId,
                    research = null
                )
            }
        }
        return next
    }

    fun advance(state: TechTreeState, now: Long, worldSeed: Long): TechTreeState =
        normalize(state, worldSeed, now)

    /** Максимальный уровень лаборатории среди подконтрольных игроку планет. */
    fun empireTechLabLevel(planets: List<Planet>, ownerId: String?): Int {
        if (ownerId == null) return 0
        return planets.filter { it.ownerId == ownerId }.maxOfOrNull { it.techLabLevel } ?: 0
    }

    /** Причина, по которой исследование недоступно, либо `null`, если всё готово к запуску. */
    fun researchBlockReason(
        state: TechTreeState,
        techId: String,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): String? {
        val tech = byId(techId) ?: return "Технология $techId не найдена"
        if (techId in state.completed) return "Технология «${tech.name}» уже изучена"
        if (state.research != null) {
            val activeName = byId(state.research.techId)?.name ?: state.research.techId
            return "Уже исследуется: $activeName"
        }
        if (tech.faction != null && faction != null && tech.faction != faction) {
            return "Доступно только фракции ${tech.faction.displayNameRu}"
        }
        if (techLabLevel < tech.requiredTechLabLevel) {
            return "Нужна лаборатория ур. ${tech.requiredTechLabLevel} (есть $techLabLevel)"
        }
        val missingPrereqs = tech.prerequisites.filter { it !in state.completed }
        if (missingPrereqs.isNotEmpty()) {
            return "Требуется: ${missingPrereqs.joinToString { byId(it)?.name ?: it }}"
        }
        return null
    }

    /** Читаемый список недостающих ресурсов на складе, либо `null`, если ресурсов достаточно. */
    fun missingResourcesLabel(cost: Resources, available: Resources): String? {
        if (available.covers(cost)) return null
        val missing = buildList {
            if (cost.metal > available.metal + Resources.EPSILON) {
                add("${ceil(cost.metal - available.metal).toInt()} MTL")
            }
            if (cost.gas > available.gas + Resources.EPSILON) {
                add("${ceil(cost.gas - available.gas).toInt()} GAS")
            }
            if (cost.crystals > available.crystals + Resources.EPSILON) {
                add("${ceil(cost.crystals - available.crystals).toInt()} CRY")
            }
        }
        return if (missing.isEmpty()) null else missing.joinToString(" · ")
    }

    fun canResearch(
        state: TechTreeState,
        techId: String,
        techLabLevel: Int = 0,
        faction: Faction? = null
    ): Boolean = researchBlockReason(state, techId, techLabLevel, faction) == null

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
        faction: Faction? = null,
        sourcePlanetId: String? = null
    ): TechTreeState {
        if (!canResearch(state, techId, techLabLevel, faction)) return state
        val tech = byId(techId) ?: return state
        return state.copy(
            research = TechResearch(
                techId = techId,
                startedAt = now,
                completesAt = now + tech.researchTimeMs,
                sourcePlanetId = sourcePlanetId
            )
        )
    }

    fun startResearch(
        state: TechTreeState,
        techId: String,
        now: Long,
        techLabLevel: Int = 0,
        faction: Faction? = null,
        sourcePlanetId: String? = null
    ): TechTreeState = start(state, techId, now, techLabLevel, faction, sourcePlanetId)

    fun beginResearch(
        state: TechTreeState,
        techId: String,
        now: Long,
        techLabLevel: Int = 0,
        faction: Faction? = null,
        sourcePlanetId: String? = null
    ): TechTreeState = start(state, techId, now, techLabLevel, faction, sourcePlanetId)

    fun research(
        state: TechTreeState,
        techId: String,
        now: Long,
        techLabLevel: Int = 0,
        faction: Faction? = null,
        sourcePlanetId: String? = null
    ): TechTreeState = start(state, techId, now, techLabLevel, faction, sourcePlanetId)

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

    fun effectCount(state: TechTreeState, effect: TechEffect): Int =
        state.completed.count { byId(it)?.effect == effect }

    fun metalProductionBonus(state: TechTreeState): Double =
        BONUS_PER_TECH * effectCount(state, TechEffect.PRODUCTION_MTL)

    fun gasProductionBonus(state: TechTreeState): Double =
        BONUS_PER_TECH * effectCount(state, TechEffect.PRODUCTION_GAS)

    fun crystalsProductionBonus(state: TechTreeState): Double =
        BONUS_PER_TECH * effectCount(state, TechEffect.PRODUCTION_CRY)

    fun metalProductionMultiplier(state: TechTreeState): Double =
        1.0 + metalProductionBonus(state)

    fun gasProductionMultiplier(state: TechTreeState): Double =
        1.0 + gasProductionBonus(state)

    fun crystalsProductionMultiplier(state: TechTreeState): Double =
        1.0 + crystalsProductionBonus(state)

    fun productionMultiplier(state: TechTreeState): Double {
        val count = state.completed.count {
            byId(it)?.effect in setOf(
                TechEffect.PRODUCTION_MTL,
                TechEffect.PRODUCTION_GAS,
                TechEffect.PRODUCTION_CRY
            )
        }
        return 1.0 + BONUS_PER_TECH * count
    }

    fun buildSpeedBonus(state: TechTreeState): Double =
        BONUS_PER_TECH * effectCount(state, TechEffect.BUILD_SPEED)

    fun buildSpeedMultiplier(state: TechTreeState): Double =
        1.0 + buildSpeedBonus(state)

    fun flightSpeedBonus(state: TechTreeState): Double =
        BONUS_PER_TECH * effectCount(state, TechEffect.FLIGHT_SPEED)

    fun flightSpeedMultiplier(state: TechTreeState): Double =
        1.0 + flightSpeedBonus(state)

    fun defenseBonus(state: TechTreeState): Double =
        BONUS_PER_TECH * effectCount(state, TechEffect.DEFENSE)

    fun defenseMultiplier(state: TechTreeState): Double =
        1.0 + defenseBonus(state)

    fun scannerRangeBonus(state: TechTreeState): Double =
        BONUS_PER_TECH * effectCount(state, TechEffect.SCANNER_RANGE)

    fun scannerRangeMultiplier(state: TechTreeState): Double =
        1.0 + scannerRangeBonus(state)

    /** [V71a] Уровень исследованной технологии «Логистика» (по +15% за уровень). */
    fun logisticsLevel(state: TechTreeState): Int =
        effectCount(state, TechEffect.LOGISTICS)

    fun logisticsHoldBonus(
        state: TechTreeState,
        config: com.voidalliances.core.balance.BalanceConfig = com.voidalliances.core.balance.BalanceConfig.default(),
    ): Double = config.salvageHold.logisticsBonusPerLevel.coerceAtLeast(0.0) * logisticsLevel(state)

    fun logisticsHoldMultiplier(
        state: TechTreeState,
        config: com.voidalliances.core.balance.BalanceConfig = com.voidalliances.core.balance.BalanceConfig.default(),
    ): Double = config.salvageHold.logisticsMultiplier(logisticsLevel(state))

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
