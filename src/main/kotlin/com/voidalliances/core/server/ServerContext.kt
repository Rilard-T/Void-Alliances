package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.GameState

/**
 * Минимальный мост [LocalAuthoritativeServer] → доменные обработчики (Шаги 2–4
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
 * @param missionId генератор id миссий (тот же, что у фасада);
 *   `missionIdFactory` по-прежнему является приватным параметром фасада.
 * @param eventId монотонный детерминированный генератор id событий журнала (`evt_<N>`).
 * @param entityId монотонный детерминированный генератор id сущностей (`<prefix>_<N>`).
 * @param advance мост к `LocalAuthoritativeServer.advance(...)` для досрочного
 *   завершения фаз миссии (`collectMission`); `lastRealNow` и `timeScale`
 *   остаются приватными полями фасада.
 * @param bridge мост на приватный `LocalAuthoritativeServer.mutate(...)`: те же
 *   параметры (`resetRaidSession`, `onPreAdvance`) и тот же `block`.
 */
internal class ServerContext(
    val clock: () -> Long,
    val seed: GameState,
    val balance: () -> BalanceConfig,
    val updateBalance: (BalanceConfig) -> Unit,
    val orderId: () -> String,
    val missionId: () -> String,
    val eventId: () -> String,
    val entityId: (String) -> String,
    val advance: (state: GameState, realNow: Long, extraElapsedMs: Long) -> GameState,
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
