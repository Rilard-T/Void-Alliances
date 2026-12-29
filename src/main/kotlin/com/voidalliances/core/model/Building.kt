package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Типы зданий на планете.
 *
 * MAX_BUILDING_LEVEL ограничивает любую постройку, включая HQ.
 * Дополнительно действует правило: уровень не-HQ здания не может превышать
 * уровень HQ на этой же планете (проверяется в LocalAuthoritativeServer).
 */
@Serializable
enum class BuildingType(val displayName: String) {
    HQ("Штаб"),
    METAL_MINE("Металлодобытчик"),
    GAS_EXTRACTOR("Газовый экстрактор"),
    CRYSTAL_SYNTHESIZER("Синтезатор кристаллов"),
    STORAGE("Склад"),
    SHIPYARD("Верфь"),
    BARRACKS("Казармы"),
    SCANNER("Сканер"),
    TECH_LAB("Лаборатория"),
    TRADE_HUB("Торговый узел"),
    ORBITAL_DEFENSE("Орбитальная оборона");

    companion object {
        const val MAX_BUILDING_LEVEL = 30
    }
}

/**
 * Слот застройки на планете.
 *
 * @property type `null` — пустой слот; при первом апгрейде игрок выбирает тип.
 * @property level 0 для пустого слота, иначе текущий уровень здания.
 * @property upgradeCompletesAt UTC-мс, когда текущая стройка завершится;
 *   `null` — стройка не идёт. Уровень увеличивается только сервером в момент
 *   `now >= upgradeCompletesAt`, а не клиентом.
 * @property damaged здание повреждено при захвате планеты: работает вполсилы и
 *   не апгрейдится до ремонта за часть стоимости со склада планеты.
 *   HQ при захвате не повреждается (иначе теряется смысл захвата).
 */
@Serializable
data class BuildingSlot(
    val slotId: Int,
    val type: BuildingType? = null,
    val level: Int = 0,
    val upgradeCompletesAt: Long? = null,
    val damaged: Boolean = false,
    /**
     * Целостность здания в процентах (100 — целое). Мягкий урон штурма и
     * налёта снижает её на 5–40%, но никогда не обнуляет здание. Старые
     * сейвы без поля читаются как 100%.
     */
    val integrity: Int = 100
) {
    /** Идёт ли стройка прямо сейчас. */
    val isUpgrading: Boolean
        get() = upgradeCompletesAt != null

    /**
     * Действующий уровень здания: повреждённое работает вполсилы.
     * Экономика, сканер и лаборатория читают именно его, а `level` остаётся
     * номинальным уровнем здания для ремонта и апгрейда после ремонта.
     */
    val effectiveLevel: Int
        get() = if (damaged || integrity <= DAMAGED_INTEGRITY_THRESHOLD) level / 2 else level

    val isOrbitalSlot: Boolean
        get() = slotId in ORBITAL_SLOT_IDS

    companion object {
        const val ORBITAL_SLOT_ID = 10

        /** Орбитальные слоты: 10 — обычная орбитальная оборона, 11–12 — платформа газового гиганта. */
        val ORBITAL_SLOT_IDS: IntRange = 10..12

        /** Ниже этой целостности здание работает вполсилы до ремонта. */
        const val DAMAGED_INTEGRITY_THRESHOLD = 50
    }
}
