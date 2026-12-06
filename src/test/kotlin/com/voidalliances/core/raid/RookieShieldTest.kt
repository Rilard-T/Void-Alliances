package com.voidalliances.core.raid

import com.voidalliances.core.balance.BalanceConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RookieShieldTest {

    private val now: Long = 1_700_000_000_000L
    private val rules = BalanceConfig.RookieShieldRules()

    @Test
    fun `toggle is available and active for a rookie profile`() {
        val toggle = RookieShield.toggleState(0L, now, hqLevel = 2, rules = rules)
        assertTrue(toggle.available, "Новичку тумблер доступен")
        assertTrue(toggle.active, "По умолчанию щит включён")
    }

    @Test
    fun `manual toggle disables the shield but keeps it available`() {
        val toggle = RookieShield.toggleState(
            playerCreatedAt = 0L,
            now = now,
            hqLevel = 2,
            disabledManually = true,
            rules = rules
        )
        assertTrue(toggle.available, "Щит можно вернуть тем же тумблером")
        assertFalse(toggle.active, "Снятый щит не действует")
    }

    @Test
    fun `young account keeps the toggle available above the HQ limit`() {
        val toggle = RookieShield.toggleState(
            playerCreatedAt = now - 3_600_000L,
            now = now,
            hqLevel = 7,
            rules = rules
        )
        assertTrue(toggle.available, "Возраст аккаунта меньше 24 часов — щит действует")
        assertTrue(toggle.active)
    }

    @Test
    fun `toggle is hidden when the shield can no longer apply`() {
        val old = RookieShield.toggleState(
            playerCreatedAt = now - 30 * 3_600_000L,
            now = now,
            hqLevel = 7,
            rules = rules
        )
        assertFalse(old.available, "Старый аккаунт с HQ выше 3 щита не имеет")
        assertFalse(old.active)

        val legacySave = RookieShield.toggleState(0L, now, hqLevel = 7, rules = rules)
        assertFalse(legacySave.available, "Сейв без createdAt: работает только правило HQ")
        assertFalse(legacySave.active)
    }

    @Test
    fun `toggle state agrees with the raid shield rule`() {
        val ages = listOf(0L, now - 3_600_000L, now - 30 * 3_600_000L)
        ages.forEach { createdAt ->
            listOf(1, 3, 4, 7).forEach { hqLevel ->
                listOf(false, true).forEach { disabled ->
                    val toggle = RookieShield.toggleState(createdAt, now, hqLevel, disabled, rules)
                    assertEquals(
                        RookieShield.isActive(createdAt, now, hqLevel, disabled, rules),
                        toggle.active,
                        "Тумблер и налётный щит считают одно и то же"
                    )
                    if (!disabled) {
                        assertEquals(toggle.active, toggle.available)
                    }
                }
            }
        }
    }
}
