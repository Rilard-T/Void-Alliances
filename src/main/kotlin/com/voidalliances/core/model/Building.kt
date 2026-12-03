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
 */
@Serializable
data class BuildingSlot(
    val slotId: Int,
    val type: BuildingType? = null,
    val level: Int = 0,
    val upgradeCompletesAt: Long? = null
) {
    /** Идёт ли стройка прямо сейчас. */
    val isUpgrading: Boolean
        get() = upgradeCompletesAt != null

    val isOrbitalSlot: Boolean
        get() = slotId == ORBITAL_SLOT_ID

    companion object {
        const val ORBITAL_SLOT_ID = 10
    }
}
