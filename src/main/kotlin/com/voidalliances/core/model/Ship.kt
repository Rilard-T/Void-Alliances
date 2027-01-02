package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/** Класс корпуса корабля. */
@Serializable
enum class ShipClass(val displayName: String) {
    INTERCEPTOR("Перехватчик"),
    FIGHTER("Истребитель"),
    BOMBER("Бомбардировщик"),
    CARRIER("Носитель"),
    CARGO("Транспорт")
}

/**
 * Технологический уровень корабля.
 *
 * @property combatMultiplier множитель hp/щита/урона/трюма относительно MK1.
 * @property speedMultiplier множитель скорости (растёт медленнее боевых статов).
 * @property costMultiplier множитель стоимости и времени постройки.
 */
@Serializable
enum class ShipTier(
    val combatMultiplier: Double,
    val speedMultiplier: Double,
    val costMultiplier: Double,
    val buildTimeMultiplier: Double = costMultiplier
) {
    MK1(1.0, 1.0, 1.0, 1.0),
    MK2(1.9, 1.1, 3.0, 2.4),
    MK3(3.4, 1.2, 7.8, 5.5)
}

/**
 * Боевые и транспортные характеристики.
 *
 * @property speed скорость в условных единицах карты за час. Время полёта
 *   считается как `distanceUnits / speed * 3600` секунд (см. Economy.travelSeconds).
 * @property cargoCapacity сколько единиц груза берёт один корабль. У носителя
 *   (`CARRIER`) ресурсного трюма нет: это боевое ядро с ангаром эскорта и
 *   десантным отсеком, а ресурсная логистика закреплена за `CARGO`.
 */
@Serializable
data class ShipStats(
    val hp: Double,
    val shield: Double,
    val damage: Double,
    val speed: Double,
    val cargoCapacity: Double,
    val troopCapacity: Double = 0.0
) {
    /**
     * Применяет фракционные бонусы. Щит и броня (hp) усиливаются у AEGIS,
     * урон — у XYLAR. Скорость сюда не входит: она применяется при расчёте
     * времени полёта, чтобы не хранить модифицированную скорость в состоянии.
     */
    fun withFaction(faction: Faction): ShipStats = copy(
        hp = hp * FactionBonus.armourMultiplier(faction),
        shield = shield * FactionBonus.shieldMultiplier(faction),
        damage = damage * FactionBonus.damageMultiplier(faction)
    )
}

/**
 * Конкретный корабль: корпус + tier + косметический скин.
 *
 * [skinId] участвует в равенстве data class, поэтому для складских карт
 * (`Map<ShipType, Int>`) используйте [blueprint] — он отбрасывает косметику,
 * чтобы одинаковые корабли не дробились на стопки из-за разных скинов.
 *
 * Статы не хранятся в JSON, а вычисляются из каталога: это единственный
 * источник истины для баланса. При ребалансе старые сейвы автоматически
 * получают новые значения.
 */
@Serializable
data class ShipType(
    val hull: ShipClass,
    val tier: ShipTier = ShipTier.MK1,
    val skinId: String? = null
) {
    /** Стабильный идентификатор для логов и UI, например `FIGHTER_MK2`. */
    val id: String
        get() = "${hull.name}_${tier.name}"

    /** Человекочитаемое русское название для сообщений игроку, например `Перехватчик MK1`. */
    val displayName: String
        get() = "${hull.displayName} ${tier.name}"

    val stats: ShipStats
        get() = ShipCatalog.stats(hull, tier)

    /** Корабль без косметики — ключ для складских карт и состава флота. */
    val blueprint: ShipType
        get() = if (skinId == null) this else copy(skinId = null)

    /** Характеристики с учётом фракции владельца. */
    fun statsFor(faction: Faction): ShipStats = stats.withFaction(faction)
}

/**
 * Каталог базовых характеристик и стоимости постройки кораблей.
 * Все числа — константы баланса, меняются только вместе с сервером.
 */
object ShipCatalog {
    private val baseStats: Map<ShipClass, ShipStats> = mapOf(
        // [QA-12 / V71a] Обычный грузовой трюм для логистики колоний есть ТОЛЬКО у CARGO;
        // у носителя и всего боевого эскорта `cargoCapacity == 0.0` (трофеи везёт salvageHold).
        ShipClass.INTERCEPTOR to ShipStats(hp = 120.0, shield = 80.0, damage = 55.0, speed = 1150.0, cargoCapacity = 0.0, troopCapacity = 0.0),
        ShipClass.FIGHTER to ShipStats(hp = 220.0, shield = 120.0, damage = 90.0, speed = 620.0, cargoCapacity = 0.0, troopCapacity = 0.0),
        ShipClass.BOMBER to ShipStats(hp = 360.0, shield = 140.0, damage = 180.0, speed = 520.0, cargoCapacity = 0.0, troopCapacity = 0.0),
        ShipClass.CARRIER to ShipStats(hp = 900.0, shield = 400.0, damage = 60.0, speed = 380.0, cargoCapacity = 0.0, troopCapacity = 100.0),
        ShipClass.CARGO to ShipStats(hp = 300.0, shield = 90.0, damage = 5.0, speed = 420.0, cargoCapacity = 3_000.0, troopCapacity = 0.0)
    )

    /** Стоимость одного корабля MK1; для MK2/MK3 умножается на tier.costMultiplier. */
    private val baseCost: Map<ShipClass, Resources> = mapOf(
        ShipClass.INTERCEPTOR to Resources(metal = 350.0, gas = 120.0, crystals = 0.0),
        ShipClass.FIGHTER to Resources(metal = 600.0, gas = 220.0, crystals = 30.0),
        ShipClass.BOMBER to Resources(metal = 900.0, gas = 380.0, crystals = 60.0),
        ShipClass.CARRIER to Resources(metal = 2400.0, gas = 1100.0, crystals = 240.0),
        ShipClass.CARGO to Resources(metal = 500.0, gas = 150.0, crystals = 0.0)
    )

    /** Базовое время постройки одного корабля MK1 в секундах. */
    private val baseBuildSeconds: Map<ShipClass, Long> = mapOf(
        ShipClass.INTERCEPTOR to 45L,
        ShipClass.FIGHTER to 70L,
        ShipClass.BOMBER to 110L,
        ShipClass.CARRIER to 240L,
        ShipClass.CARGO to 80L
    )

    fun stats(hull: ShipClass, tier: ShipTier): ShipStats {
        val base = baseStats.getValue(hull)
        val explicitCargo = if (hull == ShipClass.CARGO) {
            com.voidalliances.core.balance.BalanceConfig.SalvageHoldRules().cargoHoldFor(tier)
        } else {
            0.0
        }
        return ShipStats(
            hp = base.hp * tier.combatMultiplier,
            shield = base.shield * tier.combatMultiplier,
            damage = base.damage * tier.combatMultiplier,
            speed = base.speed * tier.speedMultiplier,
            cargoCapacity = explicitCargo,
            troopCapacity = base.troopCapacity * tier.combatMultiplier
        )
    }

    fun cost(hull: ShipClass, tier: ShipTier): Resources =
        baseCost.getValue(hull) * tier.costMultiplier

    fun buildSeconds(hull: ShipClass, tier: ShipTier): Long =
        (baseBuildSeconds.getValue(hull) * tier.buildTimeMultiplier).toLong().coerceAtLeast(1L)
}

/**
 * Требования верфи и лаборатории для тиров кораблей.
 *
 * Единая точка правды: сервер проверяет ровно эти уровни, а экран верфи
 * показывает те же требования. Так кнопка не обещает недоступный тир и не
 * требует «ложного» уровня лаборатории для MK1/MK2.
 */
object ShipyardRules {

    /** Уровень верфи на планете: MK1 — 1, MK2 — 2, MK3 — 3. */
    fun shipyardLevelRequired(tier: ShipTier): Int = tier.ordinal + 1

    /**
     * Уровень лаборатории на планете: MK1 строится без лаборатории,
     * MK2 — с лаборатории 1, MK3 — только с лаборатории 3.
     */
    fun techLabLevelRequired(tier: ShipTier): Int = when (tier) {
        ShipTier.MK1 -> 0
        ShipTier.MK2 -> 1
        ShipTier.MK3 -> 3
    }
}
