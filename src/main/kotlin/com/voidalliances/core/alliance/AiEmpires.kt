package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.GameState

/**
 * [V66a-1 / V69a] Точка входа детерминированной симуляции живых ИИ-альянсов.
 *
 * Делегирует мировой 30-минутный пульс и офлайн-расчёт в [AiWorldOps]:
 *  - никакого `Math.random()` — только `worldSeed`, номер окна и стабильные id;
 *  - домашняя система игрока (`SOL`) неприкосновенна всегда;
 *  - при активном `RookieShield` боты не расширяются и не планируют AI-налёты;
 *  - на не-пульсовых секундных тиках возвращает тот же объект `state` (`===`).
 */
object AiEmpireExpansion {

    /** Окно ИИ-тика: раз в 30 минут. */
    const val TICK_INTERVAL_MS: Long = 30L * 60_000L

    /** Предел уровня ИИ-базы, чтобы лёгкая симуляция оставалась дешёвой. */
    const val MAX_AI_BUILDING_LEVEL: Int = 4

    fun tick(
        state: GameState,
        now: Long,
        config: BalanceConfig = state.balanceConfig,
        intervalMs: Long = config.aiEmpire.pulseIntervalMs,
        eventId: (() -> String)? = null
    ): GameState = if (eventId != null) {
        AiWorldOps.tick(
            state = state,
            now = now,
            config = config,
            intervalMs = intervalMs,
            eventId = eventId
        )
    } else {
        AiWorldOps.tick(
            state = state,
            now = now,
            config = config,
            intervalMs = intervalMs
        )
    }

    /** Офлайн-расчёт ИИ-мира без грифинга: <= 2 раунда роста, <= 1 захват, 0 AI-налётов. */
    fun settleOffline(
        state: GameState,
        now: Long,
        config: BalanceConfig = state.balanceConfig,
        eventId: (() -> String)? = null
    ): GameState = if (eventId != null) {
        AiWorldOps.settleOffline(
            state = state,
            now = now,
            config = config,
            eventId = eventId
        )
    } else {
        AiWorldOps.settleOffline(
            state = state,
            now = now,
            config = config
        )
    }
}
