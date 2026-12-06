package com.voidalliances.core.raid

import com.voidalliances.core.balance.BalanceConfig

/**
 * Защита новичка «Б + В».
 *
 * Щит активен, пока на всех планетах игрока `hqLevel <= maxHqLevel` **ИЛИ**
 * с момента создания аккаунта прошло меньше `durationMs`, если игрок не снял его
 * вручную ([com.voidalliances.core.model.PlayerProfile.rookieShieldDisabledManually]).
 *
 * Родная система (`capitalFaction`) остаётся неприкосновенной бессрочно, даже при
 * снятом щите новичка: это проверяет [RaidResolver.resolve].
 */
object RookieShield {

    /**
     * Действует ли щит новичка.
     *
     * @param playerCreatedAt когда создан аккаунт (UTC-мс); `0` у старых сейвов —
     *   тогда возраст не учитывается, работает только правило уровня HQ.
     */
    fun isActive(
        playerCreatedAt: Long,
        now: Long,
        hqLevel: Int,
        disabledManually: Boolean = false,
        rules: BalanceConfig.RookieShieldRules = BalanceConfig.RookieShieldRules(),
    ): Boolean {
        if (disabledManually) return false
        if (hqLevel <= rules.maxHqLevel) return true
        if (playerCreatedAt <= 0L) return false
        val age = now - playerCreatedAt
        return age in 0 until rules.durationMs
    }
}
