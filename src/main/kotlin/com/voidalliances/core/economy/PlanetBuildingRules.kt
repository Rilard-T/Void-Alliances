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
 * Единая точка правды для `BuildingAndQueueHandler.startUpgrade`,
 * `BusyQueueInterceptRules.evaluate` и зеркальных подсказок UI:
 *  - газовый гигант — орбитальная платформа из 3 слотов без HQ и наземных зданий;
 *  - твёрдые планеты — 5/6/8 наземных слотов по размеру плюс орбитальный слот;
 *  - уникальные здания (ШТАБ, ВЕРФЬ, СКЛАД, ЛАБОРАТОРИЯ, КАЗАРМЫ, ОБОРОНА) — макс. 1;
 *  - добывающие шахты одного ресурса — макс. 2 на твёрдой планете и 1 на газовом гиганте.
 *
 * Старые сейвы не ломаются: уже построенные здания и занятые слоты сохраняются,
 * блокируется только строительство новых сверх лимита.
 */
object PlanetBuildingRules {

    const val GAS_GIANT_SLOTS = 3
    const val MAX_EXTRACTORS_PER_TYPE = 2
    const val GAS_GIANT_MAX_EXTRACTORS = 1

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

    /** Что можно строить на орбитальной платформе газового гиганта. */
    val GAS_GIANT_ALLOWED: Set<BuildingType> = setOf(
        BuildingType.GAS_EXTRACTOR,
        BuildingType.STORAGE,
        BuildingType.ORBITAL_DEFENSE
    )

    fun isGasGiant(planet: Planet): Boolean = planet.biome == Biome.GAS_GIANT

    fun effectiveSize(planet: Planet): PlanetSize =
        if (planet.capitalFaction != null || planet.id == "planet_helios") {
            PlanetSize.LARGE
        } else {
            planet.planetSize
        }

    /** Число наземных слотов планет; у газового гиганта — 3 орбитальных слота. */
    fun slotLimit(planet: Planet): Int =
        if (isGasGiant(planet)) GAS_GIANT_SLOTS else effectiveSize(planet).groundSlots

    /** [V65g] Максимум наземных слотов планеты (0 для газового гиганта). */
    fun maxGroundSlots(planet: Planet): Int =
        if (isGasGiant(planet)) 0 else slotLimit(planet)

    /**
     * [V65g] Видимые UI индексы наземных слотов: строго лимит планеты
     * (`5 / 6 / 8`), плюс уже построенные/строящиеся слоты старых сейвов
     * сверх лимита — пустые фантомные слоты №7–9 скрываются.
     */
    fun visibleGroundSlotIndices(planet: Planet): List<Int> {
        if (isGasGiant(planet)) return emptyList()
        val limit = maxGroundSlots(planet)
        val base = (0 until limit).toList()
        val preserved = planet.slots
            .filter { !it.isOrbitalSlot && it.slotId !in 0 until limit && (it.type != null || it.isUpgrading) }
            .map { it.slotId }
            .sorted()
        return (base + preserved).distinct().sorted()
    }

    /** [V65g] Видимые наземные слоты планеты без фантомных пустых сверх лимита. */
    fun visibleGroundSlots(planet: Planet): List<BuildingSlot> {
        val ids = visibleGroundSlotIndices(planet).toSet()
        return planet.slots.filter { !it.isOrbitalSlot && it.slotId in ids }
    }

    /** [V65g] Полный список видимых slotId (наземные + орбитальный/платформа). */
    fun visibleSlotIds(planet: Planet): List<Int> =
        if (isGasGiant(planet)) {
            slotIds(planet)
        } else {
            visibleGroundSlotIndices(planet) + BuildingSlot.ORBITAL_SLOT_ID
        }

    /** [V65g] Корректное склонение: `1 слот`, `2–4 слота`, `5–20 слотов`. */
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

    /** Полная сетка slotId, которую планета получает при колонизации/захвате. */
    fun slotIds(planet: Planet): List<Int> =
        if (isGasGiant(planet)) {
            BuildingSlot.ORBITAL_SLOT_IDS.toList()
        } else {
            (0 until slotLimit(planet)).toList() + BuildingSlot.ORBITAL_SLOT_ID
        }

    /** Разрешён ли слот для НОВОГО строительства (занятые слоты старых сейвов не трогаем). */
    fun isSlotAllowedForNewBuild(planet: Planet, slotId: Int): Boolean =
        if (isGasGiant(planet)) {
            slotId in BuildingSlot.ORBITAL_SLOT_IDS
        } else {
            slotId in 0 until slotLimit(planet) || slotId == BuildingSlot.ORBITAL_SLOT_ID
        }

    /** Потолок уровня: у орбитальной платформы свой независимый потолок без HQ. */
    fun levelCap(
        planet: Planet,
        type: BuildingType,
        config: BalanceConfig = BalanceConfig.default()
    ): Int =
        if (isGasGiant(planet)) {
            config.levels.orbitalPlatformMaxLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL)
        } else {
            config.levels.maxLevelFor(type)
        }

    /** Требуется ли для уровня здания соответствующий уровень ШТАБА. */
    fun requiresHqLevel(planet: Planet, type: BuildingType): Boolean =
        !isGasGiant(planet) && type != BuildingType.HQ

    fun isAllowedOnPlanet(planet: Planet, type: BuildingType): Boolean =
        if (isGasGiant(planet)) type in GAS_GIANT_ALLOWED else true

    /** Понятная русская причина запрета НОВОГО здания (null — можно строить). */
    fun newBuildingBlockReason(
        planet: Planet,
        type: BuildingType,
        config: BalanceConfig = BalanceConfig.default()
    ): String? {
        if (!isAllowedOnPlanet(planet, type)) {
            return "На газовом гиганте нельзя построить «${type.displayName}»: " +
                "доступны только Газовый экстрактор, Склад и Орбитальная оборона"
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
            val cap = if (isGasGiant(planet)) GAS_GIANT_MAX_EXTRACTORS else MAX_EXTRACTORS_PER_TYPE
            if (existingCount >= cap) {
                return "Достигнут лимит добывающих зданий «${type.displayName}»: максимум $cap на планету"
            }
        }
        return null
    }

    /** Слоты доступны для нового строительства: лимит слотов и запрет газового гиганта. */
    fun slotBlockReason(planet: Planet, slotId: Int): String? {
        if (isSlotAllowedForNewBuild(planet, slotId)) return null
        return if (isGasGiant(planet)) {
            "Газовый гигант имеет только $GAS_GIANT_SLOTS орбитальных слота платформы"
        } else {
            "Слот ${slotId + 1} закрыт: лимит планеты ${slotCountLabel(slotLimit(planet))}"
        }
    }

    /** Список типов, которые можно поставить в пустой слот (для UI). */
    fun allowedBuildTypes(
        planet: Planet,
        config: BalanceConfig = BalanceConfig.default()
    ): List<BuildingType> = BuildingType.entries.filter { type ->
        if (!isAllowedOnPlanet(planet, type)) return@filter false
        newBuildingBlockReason(planet, type, config) == null
    }
}
