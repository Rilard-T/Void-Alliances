package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlanetSize

/**
 * Авторитативные правила слотов, специализации и построек планеты.
 *
 * [V66a-1] GOFA-модель газовых гигантов: гигант — неколонизируемый и
 * незахватываемый 3D-ориентир системы (источник богатых газовых аномалий),
 * а не орбитальная платформа. Единый монолитный цикл захвата действует только
 * на твёрдые планеты:
 *  - твёрдые планеты — 5/6/8 наземных слотов по размеру плюс орбитальный слот;
 *  - газовый гигант — без сетки застройки, без владения и без захвата;
 *  - уникальные здания (ШТАБ, ВЕРФЬ, СКЛАД, ЛАБОРАТОРИЯ, КАЗАРМЫ, ОБОРОНА) — макс. 1;
 *  - добывающие шахты одного ресурса — макс. 2 на твёрдой планете.
 *
 * Старые сейвы не ломаются: уже построенные здания и занятые слоты сохраняются,
 * блокируется только строительство новых сверх лимита.
 */
object PlanetBuildingRules {

    const val MAX_EXTRACTORS_PER_TYPE = 2

    /** Уникальные здания: не более одного на планету. */
    val UNIQUE_BUILDINGS: Set<BuildingType> = setOf(
        BuildingType.HQ,
        BuildingType.SHIPYARD,
        BuildingType.STORAGE,
        BuildingType.TECH_LAB,
        BuildingType.BARRACKS,
        BuildingType.ORBITAL_DEFENSE
    )

    /** Добывающие здания, ограниченные по числу копий. */
    val EXTRACTOR_BUILDINGS: Set<BuildingType> = setOf(
        BuildingType.METAL_MINE,
        BuildingType.GAS_EXTRACTOR,
        BuildingType.CRYSTAL_SYNTHESIZER
    )

    const val PULSAR_COLONIZE_BLOCK_REASON =
        "Смертельный радиационный фон пульсара — колонизация невозможна"

    fun isGasGiant(planet: Planet): Boolean = planet.biome == Biome.GAS_GIANT

    fun isPulsarDebris(planet: Planet): Boolean = planet.isPulsarDebris

    fun isUninhabitable(planet: Planet): Boolean = isGasGiant(planet) || isPulsarDebris(planet)

    fun effectiveSize(planet: Planet): PlanetSize =
        if (planet.capitalFaction != null || planet.id == "planet_helios") {
            PlanetSize.LARGE
        } else {
            planet.planetSize
        }

    /** Число наземных слотов твёрдой планеты (5/6/8 по размеру). */
    fun slotLimit(planet: Planet): Int = effectiveSize(planet).groundSlots

    /** Максимум наземных слотов: у газового гиганта и пульсарного обломка сетки застройки нет. */
    fun maxGroundSlots(planet: Planet): Int =
        if (isUninhabitable(planet)) 0 else slotLimit(planet)

    /**
     * Видимые UI индексы наземных слотов: строго лимит планеты (`5 / 6 / 8`),
     * плюс уже построенные/строящиеся слоты старых сейвов сверх лимита.
     */
    fun visibleGroundSlotIndices(planet: Planet): List<Int> {
        if (isUninhabitable(planet)) return emptyList()
        val limit = maxGroundSlots(planet)
        val base = (0 until limit).toList()
        val preserved = planet.slots
            .filter { !it.isOrbitalSlot && it.slotId !in 0 until limit && (it.type != null || it.isUpgrading) }
            .map { it.slotId }
            .sorted()
        return (base + preserved).distinct().sorted()
    }

    /** Видимые наземные слоты планеты без фантомных пустых сверх лимита. */
    fun visibleGroundSlots(planet: Planet): List<BuildingSlot> {
        val ids = visibleGroundSlotIndices(planet).toSet()
        return planet.slots.filter { !it.isOrbitalSlot && it.slotId in ids }
    }

    /** Полный список видимых slotId (наземные + орбитальный; у газового гиганта и обломка пульсара пусто). */
    fun visibleSlotIds(planet: Planet): List<Int> =
        if (isUninhabitable(planet)) {
            emptyList()
        } else {
            visibleGroundSlotIndices(planet) + BuildingSlot.ORBITAL_SLOT_ID
        }

    /** Корректное склонение: `1 слот`, `2–4 слота`, `5–20 слотов`. */
    fun slotCountLabel(count: Int): String {
        val n = count.coerceAtLeast(0)
        val mod100 = n % 100
        val mod10 = n % 10
        val word = when {
            mod100 in 11..14 -> "слотов"
            mod10 == 1 -> "слот"
            mod10 in 2..4 -> "слота"
            else -> "слотов"
        }
        return "$n $word"
    }

    /** Полная сетка slotId твёрдой планеты; у газового гиганта и обломка пульсара — пусто. */
    fun slotIds(planet: Planet): List<Int> =
        if (isUninhabitable(planet)) {
            emptyList()
        } else {
            (0 until slotLimit(planet)).toList() + BuildingSlot.ORBITAL_SLOT_ID
        }

    /** Разрешён ли слот для НОВОГО строительства (занятые слоты старых сейвов не трогаем). */
    fun isSlotAllowedForNewBuild(planet: Planet, slotId: Int): Boolean =
        if (isUninhabitable(planet)) {
            false
        } else {
            slotId in 0 until slotLimit(planet) || slotId == BuildingSlot.ORBITAL_SLOT_ID
        }

    /** Потолок уровня здания на твёрдой планете. */
    fun levelCap(
        planet: Planet,
        type: BuildingType,
        config: BalanceConfig = BalanceConfig.default()
    ): Int = config.levels.maxLevelFor(type)

    /** Требуется ли для уровня здания соответствующий уровень ШТАБА. */
    fun requiresHqLevel(planet: Planet, type: BuildingType): Boolean =
        type != BuildingType.HQ

    /** На газовом гиганте и обломке пульсара нельзя построить ничего. */
    fun isAllowedOnPlanet(planet: Planet, type: BuildingType): Boolean =
        !isUninhabitable(planet)

    /** Понятная русская причина запрета НОВОГО здания (null — можно строить). */
    fun newBuildingBlockReason(
        planet: Planet,
        type: BuildingType,
        config: BalanceConfig = BalanceConfig.default()
    ): String? {
        if (isPulsarDebris(planet)) {
            return PULSAR_COLONIZE_BLOCK_REASON
        }
        if (isGasGiant(planet)) {
            return "Газовый гигант неколонизируем (GOFA-модель): на газовом гиганте нельзя " +
                "построить «${type.displayName}» — это ориентир системы, а не колония"
        }
        val existingCount = planet.slots.count { it.type == type }
        if (type in UNIQUE_BUILDINGS && existingCount > 0) {
            return when (type) {
                BuildingType.HQ -> "На планете уже есть Штаб"
                BuildingType.ORBITAL_DEFENSE -> "На планете уже есть Орбитальная оборона"
                else -> "На планете уже есть «${type.displayName}»: здание уникально (макс. 1)"
            }
        }
        if (type in EXTRACTOR_BUILDINGS) {
            val cap = MAX_EXTRACTORS_PER_TYPE
            if (existingCount >= cap) {
                return "Достигнут лимит добывающих зданий «${type.displayName}»: максимум $cap на планету"
            }
        }
        return null
    }

    /** Слоты доступны для нового строительства: лимит слотов и запрет газового гиганта/пульсара. */
    fun slotBlockReason(planet: Planet, slotId: Int): String? {
        if (isSlotAllowedForNewBuild(planet, slotId)) return null
        return when {
            isPulsarDebris(planet) -> PULSAR_COLONIZE_BLOCK_REASON
            isGasGiant(planet) ->
                "Газовый гигант неколонизируем (GOFA-модель): строительство на газовом гиганте запрещено"
            else ->
                "Слот ${slotId + 1} закрыт: лимит планеты ${slotCountLabel(slotLimit(planet))}"
        }
    }

    /** Список типов, которые можно поставить в пустой слот (для UI). */
    fun allowedBuildTypes(
        planet: Planet,
        config: BalanceConfig = BalanceConfig.default()
    ): List<BuildingType> = if (isUninhabitable(planet)) {
        emptyList()
    } else {
        BuildingType.entries.filter { type ->
            if (!isAllowedOnPlanet(planet, type)) return@filter false
            newBuildingBlockReason(planet, type, config) == null
        }
    }
}
