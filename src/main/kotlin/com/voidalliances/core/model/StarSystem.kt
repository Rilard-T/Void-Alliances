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
    val y: Double,
    /** [V66a-1] Спектральный класс звезды; дефолт G для старых сейвов. */
    val starClass: StarClass = StarClass.G,
    /** [V66a-1] Координатная метка сетки A1..P24 (пустая у старых сейвов). */
    val gridCode: String = "",
    /** [V66a-1] Стратегический узел гиперсети (варп-реле / пиратская цитадель). */
    val checkpoint: HyperCheckpoint = HyperCheckpoint.NONE
)

/** Тип PvE-активности в системе. Влияет только на состав охраны и награду. */
@Serializable
enum class AnomalyType(val displayName: String) {
    /**
     * Открытая боевая точка пиратов с заранее видимым составом охраны:
     * называется «Пиратский патруль», чтобы название не выдавало скрытую засаду.
     */
    PIRATE_AMBUSH("Пиратский патруль"),

    /** Брошенный крейсер: слабая охрана, шанс косметики. */
    DERELICT_CRUISER("Брошенный крейсер"),

    /** Астероидный тайник: без охраны, только ресурсы и voidCores. */
    ASTEROID_CACHE("Астероидный тайник"),

    /**
     * [V66a-1] Богатая газовая аномалия рядом с газовым гигантом (GOFA).
     * Мирный сигнал: разовый пакет GAS на склад планеты-источника за вылет
     * флота, без складов и перевозок.
     */
    GAS_ANOMALY("Газовая аномалия")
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
    val guardFaction: Faction = Faction.XYLAR,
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
    val angleRad: Double = 0.0,
    /**
     * [V64c-01] Точный радиус орбиты аномалии в единицах сцены системы (`> 0.0`),
     * гарантированно вне запретных колец звезды и планет.
     * Дефолт `0.0` сохраняет обратную совместимость со старыми JSON-сейвами.
     */
    val orbitRadius: Double = 0.0,
    /**
     * Множитель живучести (HP/щитов) охраны аномалии в PvE-бою.
     * Дефолт `1.0` сохраняет обратную совместимость со старыми сейвами;
     * значения `> 1.0` удлиняют ранние/средние PvE-бои до 3–5 тактических
     * раундов без раздувания разового залпа пиратов.
     */
    val guardDefenseMultiplier: Double = 1.0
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

    /** Канонические пресеты охраны PvE-аномалий (ранний/средний этап: 3–5 раундов). */
    object PvEPresets {
        /** Стартовый брошенный крейсер в Sol: доступная победа для стартового флота за 3–4 раунда. */
        val DERELICT_SOL_GUARD: Map<ShipType, Int> = mapOf(
            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 1
        )
        const val DERELICT_SOL_DEFENSE_MULT: Double = 2.4

        /** Типовой брошенный крейсер: смешанный строй (перехватчики + истребитель), 3–5 раундов. */
        val DERELICT_CRUISER_GUARD: Map<ShipType, Int> = mapOf(
            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2,
            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 1
        )
        const val DERELICT_CRUISER_DEFENSE_MULT: Double = 2.0

        /** Средняя пиратская засада: полная связка INTERCEPTOR / FIGHTER / BOMBER, 3–5 раундов. */
        val PIRATE_AMBUSH_GUARD: Map<ShipType, Int> = mapOf(
            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2,
            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 1,
            ShipType(ShipClass.BOMBER, ShipTier.MK1) to 1
        )
        const val PIRATE_AMBUSH_DEFENSE_MULT: Double = 1.45
    }

    companion object {
        /** Владелец-заглушка для пиратской охраны: у него нет профиля игрока. */
        const val PIRATE_OWNER_ID = "npc_pirates"
    }
}
