package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Звёздная система на галактической карте.
 *
 * Координаты заданы в условных единицах карты (1 unit ≈ «час полёта» при
 * скорости 3600 ед/час). Расстояние между системами считается по этим
 * координатам (см. `Economy.distanceUnits`), а внутри системы — по разнице
 * орбит планет (см. `Planet.orbit`).
 *
 * @property x горизонтальная координата в плоскости галактики.
 * @property y вертикальная координата в плоскости галактики.
 */
@Serializable
data class StarSystem(
    val id: String,
    val name: String,
    val x: Double,
    val y: Double
)

/** Тип PvE-активности в системе. Влияет только на состав охраны и награду. */
@Serializable
enum class AnomalyType(val displayName: String) {
    /** Пиратская засада: сильная охрана, ресурсы и voidCores. */
    PIRATE_AMBUSH("Пиратская засада"),

    /** Брошенный крейсер: слабая охрана, шанс косметики. */
    DERELICT_CRUISER("Брошенный крейсер"),

    /** Астероидный тайник: без охраны, только ресурсы и voidCores. */
    ASTEROID_CACHE("Астероидный тайник")
}

/**
 * Временная PvE-точка интереса.
 *
 * Аномалия живёт до [expiresAt] (UTC-мс) и исчезает из GameState сама.
 * Флот летит на неё обычной миссией `FleetMission` с `targetAnomalyId`,
 * а бой считается тем же `CombatEngine`: охрана описывается как «планета»
 * без гарнизона и турелей, но со `stationedFleet` (см. [asBattlePlanet]).
 *
 * @property guardFleet флот пиратов/дронов, охраняющий точку. Пусто — цель без боя.
 * @property guaranteedVoidCores сколько voidCores даётся за победу (гарантированно).
 * @property cosmeticDropChance шанс выпадения косметики [0..1]; бросок детерминирован seed'ом боя.
 * @property cosmeticDropPool id предметов из `CosmeticCatalog`, из которых выбирается дроп.
 */
@Serializable
data class SpaceAnomaly(
    val id: String,
    val systemId: String,
    val type: AnomalyType,
    val expiresAt: Long,
    val guardFleet: Map<ShipType, Int> = emptyMap(),
    val guardFaction: Faction = Faction.KRYOS,
    val rewardResources: Resources = Resources(),
    val guaranteedVoidCores: Long = 0L,
    val cosmeticDropChance: Double = 0.0,
    val cosmeticDropPool: List<String> = emptyList(),
    val requiredShipClasses: List<ShipClass> = emptyList(),
    val riskLevel: Int = 1,
    val stages: Int = 1,
    /**
     * Орбита события в системе. Задаётся при спавне (разброс по системе), чтобы
     * два события не висели в одной точке. Дефолт сохраняет старые сейвы.
     */
    val orbit: Int = 2,
    /** Угол на орбите, радианы. */
    val angleRad: Double = 0.0
) {
    /** Активна ли точка на момент [now]. */
    fun isActiveAt(now: Long): Boolean = expiresAt > now

    /** Мирный сигнал: без охраны — сбор/исследование без боя. */
    val isPeaceful: Boolean get() = guardFleet.isEmpty()

    /**
     * Синтетическая «планета»-опора для CombatEngine.
     *
     * Движок берёт силы защитника (флот, гарнизон, уровень турелей) только из
     * планеты, поэтому охрана аномалии описывается как орбитальный флот
     * нейтральной планеты без гарнизона и без зданий.
     */
    fun asBattlePlanet(): Planet = Planet(
        id = id,
        systemId = systemId,
        ownerId = PIRATE_OWNER_ID,
        name = type.displayName,
        biome = Biome.DESERT,
        slots = emptyList(),
        garrison = emptyMap(),
        stationedFleet = guardFleet
    )

    companion object {
        /** Владелец-заглушка для пиратской охраны: у него нет профиля игрока. */
        const val PIRATE_OWNER_ID = "npc_pirates"
    }
}
