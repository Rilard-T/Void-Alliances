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
     * Состояние тумблера щита новичка в профиле.
     *
     * @property available тумблер имеет смысл: без ручного снятия щит был бы активен
     *   (`hqLevel <= maxHqLevel` или возраст аккаунта `< durationMs`). Если щит уже
     *   не может действовать, тумблер в профиле не показывается.
     * @property active щит действует прямо сейчас (доступен и не снят вручную).
     */
    data class ToggleState(
        val available: Boolean,
        val active: Boolean
    )

    /**
     * Состояние ручного тумблера для профиля.
     *
     * Отдельный метод, а не только [isActive]: UI нужно отличать «щит снят
     * вручную, но его можно вернуть» от «щит больше не применяется».
     */
    fun toggleState(
        playerCreatedAt: Long,
        now: Long,
        hqLevel: Int,
        disabledManually: Boolean = false,
        rules: BalanceConfig.RookieShieldRules = BalanceConfig.RookieShieldRules(),
    ): ToggleState {
        val eligible = hqLevel <= rules.maxHqLevel ||
            (playerCreatedAt > 0L && now - playerCreatedAt in 0 until rules.durationMs)
        return ToggleState(
            available = eligible,
            active = eligible && !disabledManually
        )
    }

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

    /**
     * Истина, если щит новичка активен сейчас именно за счёт порога уровня ШТАБА
     * (`maxHqLevel`), а возраст аккаунта его уже не удерживает — то есть
     * улучшение ШТАБА до [targetHqLevel] (`3 → 4`) снимет защиту новичка.
     */
    fun willLiftOnHqUpgrade(
        playerCreatedAt: Long,
        now: Long,
        currentEmpireMaxHq: Int,
        targetHqLevel: Int,
        disabledManually: Boolean = false,
        rules: BalanceConfig.RookieShieldRules = BalanceConfig.RookieShieldRules(),
    ): Boolean {
        val activeBefore = isActive(
            playerCreatedAt = playerCreatedAt,
            now = now,
            hqLevel = currentEmpireMaxHq,
            disabledManually = disabledManually,
            rules = rules,
        )
        if (!activeBefore) return false
        val activeAfter = isActive(
            playerCreatedAt = playerCreatedAt,
            now = now,
            hqLevel = maxOf(currentEmpireMaxHq, targetHqLevel),
            disabledManually = disabledManually,
            rules = rules,
        )
        return !activeAfter
    }
}
