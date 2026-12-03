package com.voidalliances.core.transport

import com.voidalliances.core.protocol.CommandResult
import com.voidalliances.core.protocol.GameSnapshot
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.protocol.ServerEvent
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

enum class TransportConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING
}

/**
 * Сменный транспорт клиента. Локальная реализация работает в процессе,
 * удалённая — через сеть, но интерфейс одинаков для UI.
 */
interface ServerTransport {
    val connectionState: StateFlow<TransportConnectionState>
    val snapshots: StateFlow<GameSnapshot?>
    val events: SharedFlow<ServerEvent>

    suspend fun connect(sessionId: String? = null, playerId: String? = null): String
    suspend fun disconnect()
    suspend fun reconnect(): String

    suspend fun submitCommand(command: PlayerCommand): CommandResult
    suspend fun syncState(sinceRevision: Long? = null): GameSnapshot?
}