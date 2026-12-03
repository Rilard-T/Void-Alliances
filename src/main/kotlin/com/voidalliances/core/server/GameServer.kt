package com.voidalliances.core.server

import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.protocol.CommandResult
import com.voidalliances.core.protocol.GameSnapshot
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.protocol.ServerEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Авторитарный сервер игры.
 *
 * Расширяет [GameApiService], чтобы существующий UI мог работать без изменений,
 * но добавляет явный протокол команд ([PlayerCommand]) и потоки снимков/событий.
 *
 * Все мутации состояния происходят только через [submitCommand] или методы
 * [GameApiService]; клиент не меняет [GameState] напрямую.
 */
interface GameServer : GameApiService {

    /** Идентификатор текущей серверной сессии. */
    val sessionId: String

    /** Монотонно растущий снимок состояния, обновляемый после каждой команды/тика. */
    val snapshots: StateFlow<GameSnapshot>

    /** Поток серверных событий (ошибки, завершение миссий, смена скорости и т.д.). */
    val events: SharedFlow<ServerEvent>

    /** Отправить команду на сервер и дождаться нового снимка. */
    suspend fun submitCommand(command: PlayerCommand): GameSnapshot

    /**
     * Отправить команду и получить явный результат Accepted/Rejected.
     * По умолчанию оборачивает [submitCommand].
     */
    suspend fun submitCommandResult(command: PlayerCommand): CommandResult {
        return try {
            CommandResult.Accepted(submitCommand(command), command::class.simpleName)
        } catch (error: GameException) {
            CommandResult.Rejected(
                requestId = command.requestId,
                code = error.code.name,
                message = error.message ?: error.code.name,
                snapshot = snapshots.value
            )
        }
    }

    /** Запросить синхронизацию состояния начиная с указанной ревизии. */
    suspend fun syncState(sinceRevision: Long? = null): GameSnapshot

    /** Запустить фоновый тик симуляции в заданном scope. */
    fun startAutoTick(scope: CoroutineScope, intervalMs: Long = 1_000L)
}