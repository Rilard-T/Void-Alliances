package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.GameState

/**
 * Минимальный мост [LocalAuthoritativeServer] → доменные обработчики (Шаг 2
 * рефакторинга). Контекст отдаёт обработчикам ровно то, что им нужно, и ничего:
 * приватные `StateFlow`, `mutex` и `lastRealNow` остаются собственностью фасада.
 *
 * @param clock источник UTC-времени в мс (тот же, что у фасада).
 * @param seed стартовое состояние матча (для чтения, не мутируется).
 * @param balance текущий живой конфиг баланса (только чтение).
 * @param updateBalance замена живого конфига ([applyBalance] / [resetBalance]);
 *   `@Volatile balanceConfig` по-прежнему принадлежит `LocalAuthoritativeServer`.
 * @param orderId генератор id заказов производства (тот же, что у фасада);
 *   `orderIdFactory` по-прежнему является приватным параметром фасада.
 * @param bridge мост на приватный `LocalAuthoritativeServer.mutate(...)`: те же
 *   параметры (`resetRaidSession`, `onPreAdvance`) и тот же `block`.
 */
internal class ServerContext(
    val clock: () -> Long,
    val seed: GameState,
    val balance: () -> BalanceConfig,
    val updateBalance: (BalanceConfig) -> Unit,
    val orderId: () -> String,
    /**
     * Мост к приватному `LocalAuthoritativeServer.mutate(...)`: та же сигнатура
     * (suspend, дефолты `resetRaidSession`/`onPreAdvance`) и порядок аргументов.
     */
    val bridge: suspend (
        resetRaidSession: Boolean,
        onPreAdvance: ((GameState) -> Unit)?,
        block: (GameState, Long) -> GameState,
    ) -> GameState,
) {

    /** Мост-обёртка с дефолтами фасада; вызывает поле [bridge]. */
    suspend fun mutate(
        resetRaidSession: Boolean = true,
        onPreAdvance: ((GameState) -> Unit)? = null,
        block: (GameState, Long) -> GameState,
    ): GameState = bridge(resetRaidSession, onPreAdvance, block)
}