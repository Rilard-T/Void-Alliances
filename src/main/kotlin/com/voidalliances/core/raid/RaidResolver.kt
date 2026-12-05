package com.voidalliances.core.raid

import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.TroopType
import kotlin.random.Random

/**
 * Чистый детерминированный расчёт PvE-налётов (класс `RaidResolver`).
 *
 * Здесь нет ни Android, ни сети, ни `Math.random()`: исход зависит только от
 * состояния колонии и `seed`, поэтому ручной налёт из DEV-меню и автоматический
 * налёт в `advance` считаются одной логикой, а тесты воспроизводимы.
 *
 * Правила налёта:
 *  - бьют только по внешним колониям: родная система неприкосновенна;
 *  - гарнизон не делится пополам и планета не захватывается — налёт списывает
 *    часть локальных ресурсов колонии;
 *  - защищённая доля склада ([Rules.protectedStorageShare] от вместимости
 *    склада) не трогается никогда;
 *  - орбитальная оборона (`ORBITAL_DEFENSE`) снижает потери: турели сбивают
 *    часть мародёров, поэтому доля налёта падает;
 *  - в обороне участвуют гарнизон, корабли на орбите планеты
 *    (`stationedFleet`), турели и союзный бонус (по числу союзников).
 */
object RaidResolver {

    /** Правила налёта: константы баланса, не зависящие от времени. */
    data class Rules(
        /** Минимальный интервал между налётами (5 минут). */
        val intervalMs: Long = 300_000L,
        /** Шанс налёта на каждом интервале. */
        val chance: Double = 0.35,
        /** Потолок налётов за одну офлайн-сессию (догон времени). */
        val maxPerOfflineSession: Int = 2,
        /** Насколько сервер догоняет налёты после отсутствия игрока. */
        val catchUpWindowMs: Long = 6 * 3_600_000L,
        /** Доля склада, которую налёт не трогает (от вместимости склада). */
        val protectedStorageShare: Double = 0.35,
        /** Доля доступных ресурсов, которую забирают пираты без обороны. */
        val lootShare: Double = 0.25,
        /** Насколько каждая турель сбивает налёт (доля потерь). */
        val turretMitigationPerLevel: Double = 0.12,
        /** Сила союзной поддержки на одного союзника. */
        val allyBonusPerMember: Int = 4,
    )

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

    /** Сила обороны: гарнизон (вес десанта), корабли на планете, турели, союз. */
    fun defenseOf(colony: Planet, allyBonus: Int = 0): Defense {
        val garrisonPower = colony.garrison.entries.sumOf { (troop, count) ->
            troopWeight(troop) * count * 2
        }
        val stationPower = colony.stationedFleet.entries.sumOf { (ship, count) ->
            (ship.stats.damage * count).toInt()
        }
        return Defense(
            garrisonPower = garrisonPower,
            stationPower = stationPower,
            turretPower = turretLevel(colony) * TURRET_POWER,
            allyBonus = allyBonus.coerceAtLeast(0),
        )
    }

    /** Сила пиратской эскадры: база от HQ плюс разброс от `seed` (10..39). */
    fun raidPower(seed: Long, hqLevel: Int): Int =
        (hqLevel * 15 + Random(seed).nextInt(10, 40)).coerceAtLeast(20)

    /** Уровень орбитальной обороны колонии (0 — турелей нет). */
    fun turretLevel(colony: Planet): Int =
        colony.slots
            .filter { it.type == BuildingType.ORBITAL_DEFENSE }
            .maxOfOrNull { it.level } ?: 0

    /**
     * Сколько ресурсов забирает налёт: только из незащищённой части склада,
     * доля [Rules.lootShare] уменьшается турелями (они сбивают мародёров).
     */
    fun lootOf(colony: Planet, turretLevel: Int, rules: Rules = Rules()): Resources {
        val storage = Economy.storageCapacity(colony)
        val protectedShare = storage * rules.protectedStorageShare
        val mitigation = (1.0 - turretLevel * rules.turretMitigationPerLevel)
            .coerceIn(MIN_LOOT_MITIGATION, 1.0)
        fun take(amount: Double): Double =
            ((amount - protectedShare).coerceAtLeast(0.0) * rules.lootShare * mitigation)
                .coerceAtMost(amount)
        return Resources(
            metal = take(colony.resources.metal),
            gas = take(colony.resources.gas),
            crystals = take(colony.resources.crystals),
            serverTimestamp = colony.resources.serverTimestamp
        )
    }

    /**
     * Рассчитывает налёт на колонию.
     *
     * @param homeSystemId система-столица игрока; `null` — столицы нет,
     *   поэтому правило защиты родной системы не применяется.
     * @return `null`, если бить нельзя (это родная система), иначе итог налёта.
     */
    fun resolve(
        colony: Planet,
        homeSystemId: String?,
        seed: Long,
        rules: Rules = Rules(),
        allyBonus: Int = 0
    ): Outcome? {
        // Внешние колонии только: родная система неприкосновенна.
        if (homeSystemId != null && colony.systemId == homeSystemId) return null
        val defense = defenseOf(colony, allyBonus)
        val power = raidPower(seed, colony.hqLevel)
        val repelled = defense.total >= power
        val looted = if (repelled) Resources() else lootOf(colony, turretLevel(colony), rules)
        // Гарнизон и владелец не меняются: налёт — потери склада, не захват.
        return Outcome(
            planetId = colony.id,
            colony = colony.copy(resources = colony.resources - looted),
            defense = defense,
            raidPower = power,
            repelled = repelled,
            looted = looted
        )
    }

    /** Выбирает цель налёта детерминированно по `seed` из внешних колоний. */
    fun pickTarget(colonies: List<Planet>, seed: Long): Planet? =
        if (colonies.isEmpty()) null else colonies[Random(seed).nextInt(colonies.size)]

    /**
     * Следующий интервал налёта строго после [lastRaidAt], но не позже [now].
     * Окно догона ограничено [Rules.catchUpWindowMs], чтобы после долгого
     * отсутствия не прокручивать тысячи интервалов.
     */
    fun nextInterval(lastRaidAt: Long, now: Long, rules: Rules = Rules()): Long? {
        val start = maxOf(lastRaidAt, now - rules.catchUpWindowMs)
        var aligned = (start / rules.intervalMs) * rules.intervalMs
        if (aligned <= lastRaidAt) aligned += rules.intervalMs
        return if (aligned <= now) aligned else null
    }

    private fun troopWeight(troop: TroopType): Int = when (troop) {
        TroopType.INFANTRY -> 1
        TroopType.MECH -> 4
        TroopType.SIEGE_TANK -> 10
    }

    /** Сила одной турели в обороне колонии. */
    const val TURRET_POWER = 12

    /** Минимальная доля налёта: даже полный залп турелей не отменяет потери. */
    const val MIN_LOOT_MITIGATION = 0.1
}
