package com.voidalliances.core.raid

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Planet

/**
 * Автоматический защитный щит после успешного налёта.
 *
 * Первый налёт включает щит на
 * [BalanceConfig.HomeDefenseRules.raidShieldDurationMs] (4 ч). Повторный налёт
 * в окне [BalanceConfig.HomeDefenseRules.raidShieldRepeatWindowMs] (сутки)
 * даёт [BalanceConfig.HomeDefenseRules.raidShieldRepeatDurationMs] (8 ч), а
 * третий и следующие — потолок
 * [BalanceConfig.HomeDefenseRules.raidShieldMaxDurationMs] (12 ч).
 *
 * Пока щит активен, новые налёты на планету не планируются и не приходят.
 * Всё считается от состояния планеты, без `Random`, поэтому тесты
 * воспроизводимы.
 */
object RaidShield {

    /** Активен ли щит планеты на момент [now]. */
    fun isActive(colony: Planet, now: Long): Boolean =
        colony.raidShieldUntilMs > now

    /** Сколько налётов уже пришлось на окно повторов. */
    fun recentRaids(colony: Planet, now: Long, rules: BalanceConfig.HomeDefenseRules): Int {
        val last = colony.lastRaidAtMs
        if (last <= 0L) return 0
        val window = rules.raidShieldRepeatWindowMs.coerceAtLeast(1L)
        return if (now - last <= window) colony.raidsInWindow.coerceAtLeast(0) else 0
    }

    /** Длительность щита для следующего налёта: 4 ч → 8 ч → 12 ч. */
    fun durationFor(recentRaids: Int, rules: BalanceConfig.HomeDefenseRules): Long {
        val base = rules.raidShieldDurationMs.coerceAtLeast(1L)
        val repeat = rules.raidShieldRepeatDurationMs.coerceAtLeast(base)
        val cap = rules.raidShieldMaxDurationMs.coerceAtLeast(repeat)
        return when {
            recentRaids <= 1 -> base
            recentRaids == 2 -> repeat
            else -> cap
        }
    }

    /**
     * Планета после завершённого налёта: включает щит и двигает счётчик
     * повторов. Владелец и склад уже изменены резолвером налёта.
     */
    fun afterRaid(
        colony: Planet,
        now: Long,
        rules: BalanceConfig.HomeDefenseRules = BalanceConfig.HomeDefenseRules()
    ): Planet {
        val recent = recentRaids(colony, now, rules) + 1
        val until = now + durationFor(recent, rules)
        return colony.copy(
            raidShieldUntilMs = maxOf(colony.raidShieldUntilMs, until),
            lastRaidAtMs = now,
            raidsInWindow = recent
        )
    }
}
