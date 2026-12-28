package com.voidalliances.core.raid

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Чистый детерминированный расчёт PvE-налётов пиратов.
 *
 * Здесь нет ни Android, ни сети, ни `Math.random()`: исход зависит только от
 * состояния колонии и `seed`, поэтому ручной налёт из DEV-меню, автоматический
 * пассивный налёт и видимый налёт ([ActiveRaid]) считаются одной логикой, а тесты
 * воспроизводимы. Параметры приходят из [BalanceConfig.RaidRules].
 *
 * Правила:
 *  - бьют только по внешним колониям: родная система неприкосновенна бессрочно;
 *  - щит новичка (`RookieShield`) полностью блокирует налёты;
 *  - внешние колонии не захватываются, гарнизон не сбрасывается;
 *  - налёт списывает ресурсы с локального склада: 15% излишков при непрорванной
 *    обороне и 25% при прорыве; 20% текущего запаса каждого ресурса — несгораемый
 *    остаток склада;
 *  - `ORBITAL_DEFENSE` участвует в обороне (сила турелей) и даёт процентную
 *    скидку на долю вывоза за каждый уровень, но не ниже [Rules.minLootShare].
 */
object RaidResolver {

    /** Правила налёта; значения по умолчанию берутся из [BalanceConfig.RaidRules]. */
    data class Rules(
        val intervalMs: Long = 12 * 3_600_000L,
        val chance: Double = 0.35,
        val lootShare: Double = 0.15,
        val lootShareBroken: Double = 0.25,
        val protectedStockShare: Double = 0.20,
        val turretDiscountPerLevel: Double = 0.05,
        val minLootShare: Double = 0.03,
        val warningLeadMs: Long = 30 * 60_000L,
        val maxPerOfflineSession: Int = 2,
        val catchUpWindowMs: Long = 48 * 3_600_000L,
        val allyBonusPerMember: Int = 4,
        /** Несгораемый буфер склада: доля за каждый уровень Склада. */
        val stockBufferPerStorageLevel: Double = 0.0,
        /** Несгораемый буфер склада: доля за каждый уровень ШТАБА. */
        val stockBufferPerHqLevel: Double = 0.0,
        /** Потолок буфера склада независимо от уровней построек. */
        val maxStockBufferShare: Double = 0.30,
    ) {
        companion object {
            fun from(config: BalanceConfig.RaidRules): Rules = Rules(
                intervalMs = config.intervalMs,
                chance = config.chance,
                lootShare = config.lootShare,
                lootShareBroken = config.lootShareBroken,
                protectedStockShare = config.protectedStockShare,
                turretDiscountPerLevel = config.turretDiscountPerLevel,
                minLootShare = config.minLootShare,
                warningLeadMs = config.warningLeadMs,
                maxPerOfflineSession = config.maxPerOfflineSession,
                catchUpWindowMs = config.catchUpWindowMs,
            )

            fun from(config: BalanceConfig): Rules = from(config.raids).copy(
                stockBufferPerStorageLevel = config.homeDefense.stockBufferPerStorageLevel,
                stockBufferPerHqLevel = config.homeDefense.stockBufferPerHqLevel,
                maxStockBufferShare = config.homeDefense.maxStockBufferShare,
            )
        }
    }

    /** Силы обороны колонии на момент налёта. */
    data class Defense(
        val garrisonPower: Int,
        val stationPower: Int,
        val turretPower: Int,
        val allyBonus: Int,
    ) {
        val total: Int
            get() = garrisonPower + stationPower + turretPower + allyBonus
    }

    /** Итог налёта: колония с урезанным складом и разбор сил. */
    data class Outcome(
        val planetId: String,
        val colony: Planet,
        val defense: Defense,
        val raidPower: Int,
        /** Оборона не прорвана полностью (доля вывоза меньше). */
        val repelled: Boolean,
        val looted: Resources,
    )

    /**
     * Сид налёта из времени и id колонии: `hashCode` строки не зависит от
     * запуска JVM, поэтому один и тот же сейв даёт один и тот же налёт.
     */
    fun seedFor(now: Long, planetId: String): Long {
        var seed = 17L
        planetId.forEach { char -> seed = seed * 31L + char.code }
        return seed xor (now / 1000L)
    }

    /** Сила обороны: гарнизон (вес десанта), корабли на планете, турели, союз и технологии обороны. */
    fun defenseOf(
        colony: Planet,
        allyBonus: Int = 0,
        techTree: TechTreeState = TechTreeState(),
    ): Defense {
        val rawGarrison = colony.garrison.entries.sumOf { (troop, count) ->
            troopWeight(troop) * count.coerceAtLeast(0) * 2
        }
        val rawStation = colony.stationedFleet.entries.sumOf { (ship, count) ->
            (ship.stats.damage * count.coerceAtLeast(0)).toInt()
        }
        val rawTurret = turretLevel(colony) * TURRET_POWER
        val mult = TechTree.defenseMultiplier(techTree)
        return if (mult == 1.0) {
            Defense(
                garrisonPower = rawGarrison,
                stationPower = rawStation,
                turretPower = rawTurret,
                allyBonus = allyBonus.coerceAtLeast(0),
            )
        } else {
            Defense(
                garrisonPower = (rawGarrison * mult).roundToInt(),
                stationPower = (rawStation * mult).roundToInt(),
                turretPower = (rawTurret * mult).roundToInt(),
                allyBonus = allyBonus.coerceAtLeast(0),
            )
        }
    }

    /** Вклад развития колонии (уровни построек) в силу налётов. */
    fun developmentPower(colony: Planet): Int =
        colony.slots.filter { it.type != null }.sumOf { it.effectiveLevel }

    /**
     * Сила пиратской эскадры: база от HQ + развитие колонии + разброс от
     * `seed` (10..39), минимум 20. Всё детерминированно по `seed`.
     */
    fun raidPower(seed: Long, hqLevel: Int, development: Int = 0): Int =
        (hqLevel * 15 + development * 2 + Random(seed).nextInt(10, 40)).coerceAtLeast(20)

    /** Сила налёта именно этой колонии (HQ + развитие) по `seed`. */
    fun raidPowerFor(colony: Planet, seed: Long): Int =
        raidPower(seed, colony.hqLevel, developmentPower(colony))

    /** Уровень орбитальной обороны колонии (0 — турелей нет). */
    fun turretLevel(colony: Planet): Int =
        colony.slots
            .filter { it.type == BuildingType.ORBITAL_DEFENSE }
            .maxOfOrNull { it.effectiveLevel } ?: 0

    /** Итоговая доля вывоза с учётом прорыва и скидки от турелей. */
    fun lootShare(broken: Boolean, turretLevel: Int, rules: Rules = Rules()): Double {
        val base = if (broken) rules.lootShareBroken else rules.lootShare
        val discounted = base * (1.0 - turretLevel * rules.turretDiscountPerLevel)
        return discounted.coerceIn(rules.minLootShare, base)
    }

    /**
     * Доля склада, защищённая от грабежа.
     *
     * База — [Rules.protectedStockShare]; Склад и ШТАБ добавляют по
     * [Rules.stockBufferPerStorageLevel] / [Rules.stockBufferPerHqLevel] за
     * уровень. Итог не выше [Rules.maxStockBufferShare], поэтому склад никогда
     * не обнуляется налётом.
     */
    fun protectedShare(colony: Planet, rules: Rules = Rules()): Double {
        val storage = colony.slots
            .filter { it.type == BuildingType.STORAGE }
            .maxOfOrNull { it.effectiveLevel } ?: 0
        val hq = colony.hqLevel
        val buffer = rules.protectedStockShare +
            storage * rules.stockBufferPerStorageLevel + hq * rules.stockBufferPerHqLevel
        val cap = maxOf(rules.maxStockBufferShare, rules.protectedStockShare)
        return buffer.coerceIn(0.0, cap.coerceAtMost(0.95))
    }

    /**
     * Сколько ресурсов забирает налёт.
     *
     * Несгораемый остаток — [protectedShare] от текущего запаса каждого
     * ресурса; грабёж считается только от доступных излишков, поэтому доля
     * вывоза никогда не трогает защищённую часть склада.
     */
    fun lootOf(
        colony: Planet,
        turretLevel: Int,
        broken: Boolean,
        rules: Rules = Rules(),
    ): Resources {
        val share = lootShare(broken, turretLevel, rules)
        val protected = protectedShare(colony, rules)
        fun take(amount: Double): Double {
            val safe = amount.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            return (safe * (1.0 - protected) * share).coerceIn(0.0, safe)
        }
        val loot = Resources(
            metal = take(colony.resources.metal),
            gas = take(colony.resources.gas),
            crystals = take(colony.resources.crystals),
            serverTimestamp = colony.resources.serverTimestamp
        )
        // Округляем вниз до целых единиц: игрок не платит дробные ресурсы.
        return loot.copy(
            metal = Math.floor(loot.metal),
            gas = Math.floor(loot.gas),
            crystals = Math.floor(loot.crystals)
        )
    }

    /**
     * Грабёж домашней системы: владелец не меняется, вывозится только
     * ограниченная доля излишков ([BalanceConfig.HomeDefenseRules.homeLootShare]).
     *
     * Постройки не сносятся: урон остаётся лёгким и считается отдельно
     * ([BalanceConfig.HomeDefenseRules.homeStructureDamagePercent]).
     */
    fun homeLootOf(
        colony: Planet,
        rules: Rules = Rules(),
        homeShare: Double = 0.10,
    ): Resources {
        val protected = maxOf(protectedShare(colony, rules), 1.0 - homeShare.coerceIn(0.0, 1.0))
        fun take(amount: Double): Double {
            val safe = amount.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            return (safe * (1.0 - protected)).coerceIn(0.0, safe)
        }
        val loot = Resources(
            metal = take(colony.resources.metal),
            gas = take(colony.resources.gas),
            crystals = take(colony.resources.crystals),
            serverTimestamp = colony.resources.serverTimestamp
        )
        return loot.copy(
            metal = Math.floor(loot.metal),
            gas = Math.floor(loot.gas),
            crystals = Math.floor(loot.crystals)
        )
    }

    /**
     * Рассчитывает налёт по текущему состоянию колонии.
     *
     * @param homeSystemId система-столица игрока; налёт на неё невозможен.
     * @param rookieShieldActive щит новичка ([RookieShield]) — налётов нет.
     * @return `null`, если бить нельзя, иначе итог налёта.
     */
    fun resolve(
        colony: Planet,
        homeSystemId: String?,
        seed: Long,
        now: Long = 0L,
        rules: Rules = Rules(),
        allyBonus: Int = 0,
        rookieShieldActive: Boolean = false,
        techTree: TechTreeState = TechTreeState(),
    ): Outcome? {
        if (homeSystemId != null && colony.systemId == homeSystemId) return null
        if (rookieShieldActive) return null
        val power = raidPowerFor(colony, seed)
        return resolveArrival(colony, power, rules, allyBonus, techTree)
    }

    /**
     * Итог прибывшего налёта: защита берётся по текущему состоянию колонии,
     * поэтому игрок успевает перебросить флот или подкрепить гарнизон в окне
     * реакции между предупреждением и `arrivesAt`.
     */
    fun resolveArrival(
        colony: Planet,
        raidPower: Int,
        rules: Rules = Rules(),
        allyBonus: Int = 0,
        techTree: TechTreeState = TechTreeState(),
    ): Outcome {
        val defense = defenseOf(colony, allyBonus, techTree)
        val broken = raidPower > defense.total
        val looted = lootOf(colony, turretLevel(colony), broken, rules)
        // Гарнизон и владелец не меняются: налёт — потери склада, не захват.
        return Outcome(
            planetId = colony.id,
            colony = colony.copy(resources = (colony.resources - looted).nonNegative()),
            defense = defense,
            raidPower = raidPower,
            repelled = !broken,
            looted = looted
        )
    }

    /**
     * Планирует видимый налёт на колонию: он прибудет через
     * [Rules.warningLeadMs], чтобы игрок успел среагировать.
     */
    fun plan(colony: Planet, now: Long, seed: Long, rules: Rules = Rules()): ActiveRaid =
        ActiveRaid(
            id = "raid_${colony.id}_$now",
            targetPlanetId = colony.id,
            targetSystemId = colony.systemId,
            arrivesAt = now + rules.warningLeadMs,
            raidPower = raidPowerFor(colony, seed),
        )

    /**
     * Внешние колонии, пригодные для автоматических пиратских налётов:
     * совсем не отстроенные форпосты без ШТАБА (`hqLevel == 0`) исключаются,
     * чтобы переход на `HQ 4` не бил по пустым только что основанным колониям.
     */
    fun eligibleAutoRaidTargets(colonies: List<Planet>): List<Planet> =
        colonies.filter { it.hqLevel >= 1 }

    /** Выбирает цель авто-налёта детерминированно по `seed` из отстроенных внешних колоний (`hqLevel >= 1`). */
    fun pickTarget(colonies: List<Planet>, seed: Long): Planet? {
        val eligible = eligibleAutoRaidTargets(colonies)
        return if (eligible.isEmpty()) null else eligible[Random(seed).nextInt(eligible.size)]
    }

    /**
     * Следующий интервал налёта строго после [lastRaidAt], но не позже [now].
     *
     * Окно догона ограничено [Rules.catchUpWindowMs], чтобы после долгого
     * отсутствия не прокручивать тысячи интервалов; интервал — раз в 12 часов,
     * поэтому налёты в принципе не чаще одного раза в 12 часов офлайна.
     */
    fun nextInterval(lastRaidAt: Long, now: Long, rules: Rules = Rules()): Long? {
        // Интервал отсчитывается от последнего налёта, а не от «круглых часов»:
        // иначе после 11 часов ожидания налёт мог проскочить раньше 12 часов.
        val from = if (lastRaidAt > 0L) lastRaidAt else maxOf(0L, now - rules.catchUpWindowMs)
        val next = from + rules.intervalMs
        return if (next <= now) next else null
    }

    private fun troopWeight(troop: TroopType): Int = when (troop) {
        TroopType.INFANTRY -> 1
        TroopType.MECH -> 4
        TroopType.SIEGE_TANK -> 10
    }

    /** Сила одной турели в обороне колонии. */
    const val TURRET_POWER = 12
}
