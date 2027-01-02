package com.voidalliances.core.combat

import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import kotlinx.serialization.Serializable

/** Сторона боя. */
@Serializable
enum class BattleSide {
    ATTACKER,
    DEFENDER
}

/**
 * Все боевые единицы в одном перечислении.
 *
 * Корабли маппятся из [ShipType], наземные войска — из [TroopType].
 * ORBITAL_DEFENSE — планетарные турели (здание ORBITAL_DEFENSE), у них нет
 * корабля-носителя, но есть общий пул щитов/брони и урон.
 */
@Serializable
enum class CombatantType {
    INTERCEPTOR,
    FIGHTER,
    BOMBER,
    CARRIER,
    CARGO,
    ORBITAL_DEFENSE,
    INFANTRY,
    MECH,
    SIEGE_TANK;

    companion object {
        fun of(ship: ShipType): CombatantType = when (ship.hull) {
            ShipClass.INTERCEPTOR -> INTERCEPTOR
            ShipClass.FIGHTER -> FIGHTER
            ShipClass.BOMBER -> BOMBER
            ShipClass.CARRIER -> CARRIER
            ShipClass.CARGO -> CARGO
        }

        fun of(troop: TroopType): CombatantType = when (troop) {
            TroopType.INFANTRY -> INFANTRY
            TroopType.MECH -> MECH
            TroopType.SIEGE_TANK -> SIEGE_TANK
        }
    }
}

/** Фазы штурма. */
@Serializable
enum class BattlePhase {
    ORBITAL_BATTLE,
    GROUND_ASSAULT
}

/** Визуальный стиль оружия для 3D-сцены. */
@Serializable
enum class WeaponStyle {
    LASER,
    PLASMA,
    MISSILE,
    POINT_DEFENSE,
    ORBITAL_CANNON,
    GROUND_CANNON
}

/** Камера в 3D-реплее. */
@Serializable
enum class BattleCameraMode(val displayName: String) {
    /** Вид из рубки корабля: эффект присутствия, тряска при попаданиях. */
    BRIDGE_COCKPIT("Вид из рубки"),

    /** Орбитальная камера от третьего лица: виден весь строй и траектории. */
    THIRD_PERSON_ORBIT("Вид от 3-го лица")
}

/** Точка кубической кривой Безье (x, y, z в мировых координатах сцены). */
@Serializable
data class TrajectoryPoint(
    val x: Double,
    val y: Double,
    val z: Double
)

/**
 * Базовые характеристики отряда до применения фракционных бонусов.
 * Щиты и броня — пулы на весь отряд, а не на одну единицу.
 */
data class CombatStats(
    val hp: Double,
    val shield: Double,
    val damage: Double,
    val speed: Double = 0.0
) {
    /**
     * AEGIS: +15% к пулу брони и щитов.
     * XYLAR: +15% к урону.
     * VESPERA в статы не входит — у него уклонение и инициатива (см. CombatRules).
     */
    fun withFaction(faction: Faction): CombatStats = copy(
        hp = hp * FactionBonus.armourMultiplier(faction),
        shield = shield * FactionBonus.shieldMultiplier(faction),
        damage = damage * FactionBonus.damageMultiplier(faction)
    )
}

/**
 * Правила боя и константы баланса.
 *
 * Вся случайность идёт через `Random(seed)` в CombatEngine, поэтому одинаковый
 * seed + одинаковый вход дают одинаковый лог событий на сервере и клиенте.
 */
object CombatRules {

    /** Доля входящего урона, которую поглощает щит, пока он не исчерпан. */
    const val SHIELD_ABSORPTION_RATIO = 0.75

    /** Оставшаяся доля проходит в броню (корпус). */
    const val SHIELD_LEAK_RATIO = 0.25

    /** Лимит раундов космической фазы. По истечении атакующий отступает. */
    const val MAX_SPACE_ROUNDS = 15

    /** Лимит раундов наземной фазы (защита удерживается при истечении). */
    const val MAX_GROUND_ROUNDS = 15

    /** VESPERA: 10% шанс полностью уклониться от залпа. */
    const val VESPERA_EVASION_CHANCE = 0.10

    /** Доля ресурсов планеты, которую можно вывезти при захвате (до лимита трюма). */
    const val LOOT_FRACTION = 0.30

    /**
     * Трофейный отсек носителя (на MK1, растёт с тиром).
     *
     * Ресурсного трюма для перевозок у флагмана нет ([com.voidalliances.core.model.ShipCatalog]),
     * но боевые трофеи с захваченной планеты и находки аномалий обязаны
     * возвращаться на базу — иначе победа приносила бы пустой отчёт.
     */
    const val CARRIER_SALVAGE_HOLD = 1_200.0

    /** Длительность одного раунда на таймлайне реплея. */
    const val ROUND_DURATION_MS = 1_200L

    /** Длительность манёвра эскадрильи по кривой Безье. */
    const val MANEUVER_DURATION_MS = 900L

    /**
     * Минимальная длительность наземной фазы (мс).
     *
     * Когда гарнизона нет, наземная фаза проходит на таймлайне, чтобы клиент
     * видел счётчики секторов и прогресс.
     */
    const val GROUND_MIN_DURATION_MS = 4_000L

    /**
     * [V71a] Матрица «камень-ножницы-бумага» с умеренным пиком `×1.45`
     * и штрафом `×0.75` на невыгодных матчапах (отсутствующая пара = `1.0`).
     */
    const val COUNTER_BONUS_MULTIPLIER = 1.45
    const val COUNTER_PENALTY_MULTIPLIER = 0.75

    private val counterMatrix: Map<Pair<CombatantType, CombatantType>, Double> = mapOf(
        // Выгодные контр-матчапы (×1.45)
        (CombatantType.INTERCEPTOR to CombatantType.FIGHTER) to COUNTER_BONUS_MULTIPLIER,
        (CombatantType.FIGHTER to CombatantType.BOMBER) to COUNTER_BONUS_MULTIPLIER,
        (CombatantType.BOMBER to CombatantType.CARRIER) to COUNTER_BONUS_MULTIPLIER,
        (CombatantType.BOMBER to CombatantType.ORBITAL_DEFENSE) to COUNTER_BONUS_MULTIPLIER,
        (CombatantType.CARRIER to CombatantType.INTERCEPTOR) to COUNTER_BONUS_MULTIPLIER,
        // Невыгодные обратные матчапы (×0.75)
        (CombatantType.FIGHTER to CombatantType.INTERCEPTOR) to COUNTER_PENALTY_MULTIPLIER,
        (CombatantType.BOMBER to CombatantType.FIGHTER) to COUNTER_PENALTY_MULTIPLIER,
        (CombatantType.INTERCEPTOR to CombatantType.CARRIER) to COUNTER_PENALTY_MULTIPLIER,
        (CombatantType.CARRIER to CombatantType.BOMBER) to COUNTER_PENALTY_MULTIPLIER
    )

    fun counterMultiplier(attacker: CombatantType, defender: CombatantType): Double =
        counterMatrix[attacker to defender] ?: 1.0

    /**
     * Урон одного залпа отряда.
     *
     * damage = unitCount * damagePerUnit * counterMultiplier
     *
     * Фракционный бонус XYLAR уже учтён в [CombatStats.withFaction], поэтому
     * здесь повторно не применяется.
     */
    fun volleyDamage(
        unitCount: Int,
        damagePerUnit: Double,
        attacker: CombatantType,
        defender: CombatantType
    ): Double {
        if (unitCount <= 0) return 0.0
        return unitCount * damagePerUnit * counterMultiplier(attacker, defender)
    }

    /** VESPERA получает +10% к уклонению и стреляет первым, если враг не VESPERA. */
    fun evasionChance(faction: Faction): Double =
        if (faction == Faction.VESPERA) VESPERA_EVASION_CHANCE else 0.0

    fun hasInitiative(faction: Faction): Boolean = faction == Faction.VESPERA
}

/**
 * Базовые статы кораблей, турелей и десанта.
 * Корабли берут статы из ShipCatalog и применяют фракционные бонусы.
 */
object CombatCatalog {

    fun shipStats(ship: ShipType, faction: Faction): CombatStats {
        val base = ship.stats
        return CombatStats(
            hp = base.hp,
            shield = base.shield,
            damage = base.damage,
            speed = base.speed
        ).withFaction(faction)
    }

    /**
     * Одна орбитальная батарея. Количество единиц отряда = уровень здания
     * ORBITAL_DEFENSE на планете.
     */
    val orbitalDefenseBattery: CombatStats = CombatStats(
        hp = 900.0,
        shield = 600.0,
        damage = 150.0
    )

    fun orbitalDefenseStats(faction: Faction): CombatStats =
        orbitalDefenseBattery.withFaction(faction)

    fun troopStats(troop: TroopType, faction: Faction): CombatStats = when (troop) {
        TroopType.INFANTRY -> CombatStats(hp = 70.0, shield = 15.0, damage = 20.0)
        TroopType.MECH -> CombatStats(hp = 260.0, shield = 60.0, damage = 55.0)
        TroopType.SIEGE_TANK -> CombatStats(hp = 480.0, shield = 40.0, damage = 110.0)
    }.withFaction(faction)
}


/**
 * Константы боевой сцены, нужные движку (тыловая позиция флагмана).
 *
 * 3D-хореография удалена; остаются только значения, используемые CombatEngine.
 */
object BattleScene {
    const val TRAJECTORY_SCALE = 0.085
    const val FLAGSHIP_REAR_X = 60.0
    const val FLAGSHIP_ECHELON_X_SERVER = FLAGSHIP_REAR_X / TRAJECTORY_SCALE
}
