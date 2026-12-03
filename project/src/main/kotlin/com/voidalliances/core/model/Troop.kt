package com.voidalliances.core.model

/**
 * Каталог стоимости и времени постройки десанта.
 *
 * Боевые статы десанта живут в `CombatCatalog` (combat-модуль), а экономика —
 * здесь, чтобы модель не зависела от боевого движка.
 */
object TroopCatalog {

    /** Стоимость одной единицы десанта (без множителей). */
    private val costTable: Map<TroopType, Resources> = mapOf(
        TroopType.INFANTRY to Resources(metal = 120.0, gas = 40.0, crystals = 0.0),
        TroopType.MECH to Resources(metal = 420.0, gas = 160.0, crystals = 40.0),
        TroopType.SIEGE_TANK to Resources(metal = 800.0, gas = 320.0, crystals = 90.0)
    )

    /** Базовое время постройки одной единицы в секундах. */
    private val buildSecondsTable: Map<TroopType, Long> = mapOf(
        TroopType.INFANTRY to 20L,
        TroopType.MECH to 45L,
        TroopType.SIEGE_TANK to 90L
    )

    /** Минимальный уровень казармы для типа войск. */
    private val barracksLevelTable: Map<TroopType, Int> = mapOf(
        TroopType.INFANTRY to 1,
        TroopType.MECH to 2,
        TroopType.SIEGE_TANK to 3
    )

    fun cost(troop: TroopType, count: Int): Resources {
        val base = costTable.getValue(troop)
        return base * count.toDouble()
    }

    fun buildSeconds(troop: TroopType): Long = buildSecondsTable.getValue(troop)

    fun barracksLevelRequired(troop: TroopType): Int = barracksLevelTable.getValue(troop)
}
