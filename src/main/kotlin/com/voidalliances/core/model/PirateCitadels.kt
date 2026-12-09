package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Временная пиратская цитадель в межзвёздном пространстве.
 *
 * Цитадель висит МЕЖДУ системами, а не внутри системы. Игрок видит её на карте
 * галактики только после того, как Сканер раскрыл её ([discoveredByPlayer]).
 * После штурма цитадель помечается [cleared] и удаляется из списка мира.
 *
 * Все поля имеют безопасные дефолты, поэтому старые сейвы читаются без ошибок.
 *
 * @property gx галактическая координата X (не привязана к системе).
 * @property gy галактическая координата Y.
 * @property powerTier сила охраны: 1 — слабая, 3 — очень сильная.
 * @property expiresAtMs момент исчезновения цели (UTC-мс).
 * @property rewardMetal трофеи MTL при победе.
 * @property rewardGas трофеи GAS при победе.
 * @property rewardCrystal трофеи CRY при победе.
 * @property rewardVc небольшое количество VC в рамках суточного баланса.
 * @property bonusFlagshipXp повышенный опыт флагмана за штурм.
 */
@Serializable
data class PirateCitadel(
    val id: String = "",
    val name: String = "",
    val gx: Double = 0.0,
    val gy: Double = 0.0,
    val powerTier: Int = 1,
    val discoveredByPlayer: Boolean = false,
    val expiresAtMs: Long = 0L,
    val cleared: Boolean = false,
    val rewardMetal: Double = 0.0,
    val rewardGas: Double = 0.0,
    val rewardCrystal: Double = 0.0,
    val rewardVc: Long = 0L,
    val bonusFlagshipXp: Int = 0
) {
    /** Цель ещё жива на момент [now]. */
    fun isActiveAt(now: Long): Boolean = !cleared && expiresAtMs > now

    /** Трофеи цитадели одним пакетом ресурсов. */
    val rewardResources: Resources
        get() = Resources(
            metal = rewardMetal.coerceAtLeast(0.0),
            gas = rewardGas.coerceAtLeast(0.0),
            crystals = rewardCrystal.coerceAtLeast(0.0)
        )

    /**
     * Синтетическая «планета»-опора для [com.voidalliances.core.combat.CombatEngine].
     *
     * Движок берёт силы защитника только из планеты, поэтому гарнизон цитадели
     * описывается как орбитальный флот без наземных войск и без зданий.
     */
    fun asBattlePlanet(guardFleet: Map<ShipType, Int>): Planet = Planet(
        id = id,
        systemId = DEEP_SPACE_SYSTEM_ID,
        ownerId = SpaceAnomaly.PIRATE_OWNER_ID,
        name = name.ifBlank { "Пиратская цитадель" },
        biome = Biome.DESERT,
        slots = emptyList(),
        garrison = emptyMap(),
        stationedFleet = guardFleet
    )

    companion object {
        /** Псевдо-система для целей вне звёздных систем. */
        const val DEEP_SPACE_SYSTEM_ID = "deep_space"
    }
}
