package com.voidalliances.core.fleet

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.FlagshipCondition
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUids
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Прикладные бонусы ветеранского ранга флагмана.
 *
 * Прямых бафов HP или урона нет: ранг ускоряет ремонт, полёт, повышает лут с
 * аномалий и сохраняет часть эскорта при отступлении.
 */
data class VeteranBonuses(
    val rank: Int,
    val title: String,
    /** Множитель длительности ремонта (1.0 — без бонуса). */
    val repairFactor: Double,
    /** Прибавка к скорости варпа/перелёта (0.10 — +10%). */
    val warpBonus: Double,
    /** Прибавка к луту с аномалий (0.15 — +15%). */
    val lootBonus: Double,
    /** Доля потерянного эскорта, которая переживает отступление. */
    val escortSave: Double
) {
    val lootMultiplier: Double get() = 1.0 + lootBonus

    /** Множитель времени перелёта: +10% скорости — это время / 1.1. */
    val warpTimeFactor: Double get() = 1.0 / (1.0 + warpBonus)

    val repairPercent: Int get() = ((1.0 - repairFactor) * 100.0).roundToInt()
    val warpPercent: Int get() = (warpBonus * 100.0).roundToInt()
    val lootPercent: Int get() = (lootBonus * 100.0).roundToInt()
    val escortSavePercent: Int get() = (escortSave * 100.0).roundToInt()
}

/**
 * Утилитарное ветеранство флагмана: 4 ранга по опыту флагмана.
 *
 * Ранг 0 «Новобранец» — базовые параметры, дальше «Опытный» (100 XP),
 * «Ветеран» (300 XP) и «Ас» (650 XP). Опыт хранится в
 * [FlagshipCondition.veteranXp] вместе с рангом и не сбрасывается ни
 * перебазированием, ни апгрейдом, ни аварийным варпом.
 *
 * Все расчёты детерминированы: никаких случайных значений.
 */
object FlagshipVeterancy {

    const val MAX_RANK: Int = 3

    /** Названия рангов по порядку (индекс — ранг). */
    val titles: List<String> = listOf("Новобранец", "Опытный", "Ветеран", "Ас")

    /** Ранг по опыту: последний достигнутый порог. */
    fun rankFor(xp: Int, rules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules()): Int {
        val safeXp = xp.coerceAtLeast(0)
        val thresholds = rules.thresholds()
        var rank = 0
        thresholds.forEachIndexed { index, threshold ->
            if (safeXp >= threshold.coerceAtLeast(0)) rank = index
        }
        return rank.coerceIn(0, MAX_RANK)
    }

    fun titleForRank(rank: Int): String = titles[rank.coerceIn(0, MAX_RANK)]

    /** Бонусы ранга. */
    fun bonusesOfRank(
        rank: Int,
        rules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules()
    ): VeteranBonuses {
        val safeRank = rank.coerceIn(0, MAX_RANK)
        val repair = when (safeRank) {
            0 -> 0.0
            1 -> rules.rank1RepairBonus
            2 -> rules.rank2RepairBonus
            else -> rules.rank3RepairBonus
        }
        val warp = when (safeRank) {
            0 -> 0.0
            1 -> rules.rank1WarpBonus
            2 -> rules.rank2WarpBonus
            else -> rules.rank3WarpBonus
        }
        val loot = when (safeRank) {
            0 -> 0.0
            1 -> rules.rank1LootBonus
            2 -> rules.rank2LootBonus
            else -> rules.rank3LootBonus
        }
        val escortSave = when (safeRank) {
            0, 1 -> 0.0
            2 -> rules.rank2EscortSave
            else -> rules.rank3EscortSave
        }
        return VeteranBonuses(
            rank = safeRank,
            title = titleForRank(safeRank),
            repairFactor = (1.0 - repair.coerceIn(0.0, 0.9)),
            warpBonus = warp.coerceAtLeast(0.0),
            lootBonus = loot.coerceAtLeast(0.0),
            escortSave = escortSave.coerceIn(0.0, 1.0)
        )
    }

    fun bonusesForXp(
        xp: Int,
        rules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules()
    ): VeteranBonuses = bonusesOfRank(rankFor(xp, rules), rules)

    /** Порог следующего ранга или null, если достигнут максимум. */
    fun nextRankXp(
        xp: Int,
        rules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules()
    ): Int? {
        val rank = rankFor(xp, rules)
        if (rank >= MAX_RANK) return null
        return rules.thresholds()[rank + 1].coerceAtLeast(0)
    }

    /** Прогресс 0..1 от текущего порога к следующему (1.0 на максимальном ранге). */
    fun progress(
        xp: Int,
        rules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules()
    ): Float {
        val rank = rankFor(xp, rules)
        val next = nextRankXp(xp, rules) ?: return 1f
        val from = rules.thresholds()[rank].coerceAtLeast(0)
        val span = (next - from).coerceAtLeast(1)
        return ((xp.coerceAtLeast(0) - from).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    /** Текст бейджа: `ВЕТЕРАН · 340/650 XP` или `АС · 700 XP`. */
    fun badgeText(
        xp: Int,
        rules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules()
    ): String {
        val rank = rankFor(xp, rules)
        val title = titleForRank(rank).uppercase()
        val next = nextRankXp(xp, rules)
        return if (next == null) "$title · ${xp.coerceAtLeast(0)} XP" else "$title · ${xp.coerceAtLeast(0)}/$next XP"
    }

    /** Короткая строка бонусов для карточки флагмана. */
    fun bonusLine(
        xp: Int,
        rules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules()
    ): String {
        val bonuses = bonusesForXp(xp, rules)
        if (bonuses.rank <= 0) return "БАЗОВЫЕ ПАРАМЕТРЫ"
        val parts = mutableListOf<String>()
        if (bonuses.repairPercent > 0) parts += "РЕМОНТ -${bonuses.repairPercent}%"
        if (bonuses.warpPercent > 0) parts += "ВАРП +${bonuses.warpPercent}%"
        if (bonuses.lootPercent > 0) parts += "ЛУТ +${bonuses.lootPercent}%"
        if (bonuses.escortSavePercent > 0) parts += "ЭСКОРТ -${bonuses.escortSavePercent}%"
        return parts.joinToString(" · ")
    }

    /** Время перелёта с бонусом варпа ранга (как минимум 1 секунда). */
    fun travelSeconds(baseSeconds: Long, warpBonus: Double): Long {
        if (baseSeconds <= 0L) return 0L
        val factor = 1.0 / (1.0 + warpBonus.coerceAtLeast(0.0))
        return (baseSeconds * factor).toLong().coerceAtLeast(1L)
    }

    /** Лут с аномалии с бонусом ранга (дробная часть отбрасывается). */
    fun lootAmount(base: Double, lootBonus: Double): Double =
        floor(base.coerceAtLeast(0.0) * (1.0 + lootBonus.coerceAtLeast(0.0)))

    /** Лут-ресурсы с бонусом ранга носителя в составе флота. */
    fun lootResources(loot: Resources, multiplier: Double): Resources {
        if (multiplier <= 1.0) return loot
        return Resources(
            metal = floor(loot.metal.coerceAtLeast(0.0) * multiplier),
            gas = floor(loot.gas.coerceAtLeast(0.0) * multiplier),
            crystals = floor(loot.crystals.coerceAtLeast(0.0) * multiplier)
        )
    }

    /** Время перелёта с учётом ранга носителя на планете-источнике. */
    fun travelSecondsFor(
        state: GameState,
        originPlanetId: String,
        ships: Map<ShipType, Int>,
        baseSeconds: Long,
        rules: BalanceConfig.FlagshipVeteranRules = state.balanceConfig.flagshipVeteran
    ): Long {
        if (baseSeconds <= 0L) return 0L
        val carrier = xpReceiver(ships) ?: return baseSeconds
        val condition = FlagshipConditions.of(state.player, originPlanetId, carrier)
        return travelSeconds(baseSeconds, bonusesForXp(condition.veteranXp, rules).warpBonus)
    }

    /** Носитель, который получает опыт из состава флота. */
    fun xpReceiver(ships: Map<ShipType, Int>): ShipType? = FlagshipOps.carrierOf(ships)

    /**
     * Начисляет опыт носителю в составе флота на планете [planetId].
     *
     * Возвращает состояние с обновлённым опытом, рангом и uid. Если флагмана в
     * составе нет, состояние не меняется. Сумма опыта детерминирована.
     */
    fun award(
        state: GameState,
        planetId: String,
        ships: Map<ShipType, Int>,
        xp: Int,
        rules: BalanceConfig.FlagshipVeteranRules = state.balanceConfig.flagshipVeteran
    ): GameState {
        if (xp <= 0) return state
        val carrier = xpReceiver(ships) ?: return state
        val key = FlagshipNames.key(planetId, carrier)
        val existing = state.player.flagshipConditions[key]
            ?: FlagshipCondition(
                flagshipId = key,
                flagshipUid = FlagshipUids.uid(state.player.id, planetId, carrier),
                tier = carrier.tier
            )
        val totalXp = (existing.veteranXp.coerceAtLeast(0) + xp)
        val updated = existing.copy(
            flagshipId = key,
            flagshipUid = existing.flagshipUid.ifBlank {
                FlagshipUids.uid(state.player.id, planetId, carrier)
            },
            tier = carrier.tier,
            veteranXp = totalXp,
            veteranRank = rankFor(totalXp, rules)
        )
        return state.copy(player = FlagshipConditions.with(state.player, updated))
    }

    /** Лут-множитель носителя на планете (1.0, если носителя нет или он без опыта). */
    fun lootMultiplier(
        state: GameState,
        planetId: String,
        ships: Map<ShipType, Int>,
        rules: BalanceConfig.FlagshipVeteranRules = state.balanceConfig.flagshipVeteran
    ): Double {
        val carrier = xpReceiver(ships) ?: return 1.0
        val condition = FlagshipConditions.of(state.player, planetId, carrier)
        return bonusesForXp(condition.veteranXp, rules).lootMultiplier
    }

    /** Множитель времени перелёта флота с носителем на планете (1.0 без бонуса). */
    fun warpTimeFactor(
        state: GameState,
        planetId: String,
        ships: Map<ShipType, Int>,
        rules: BalanceConfig.FlagshipVeteranRules = state.balanceConfig.flagshipVeteran
    ): Double {
        if (ships.keys.none { it.hull == ShipClass.CARRIER }) return 1.0
        val carrier = xpReceiver(ships) ?: return 1.0
        val condition = FlagshipConditions.of(state.player, planetId, carrier)
        return bonusesForXp(condition.veteranXp, rules).warpTimeFactor
    }
}
