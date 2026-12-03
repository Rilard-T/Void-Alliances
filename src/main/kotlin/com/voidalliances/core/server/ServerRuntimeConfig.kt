package com.voidalliances.core.server

/**
 * Конфигурация серверного процесса.
 *
 * Админ-действия по умолчанию выключены и включаются только явным флагом
 * окружения, чтобы отладочные команды не попали в продакшен.
 */
data class ServerRuntimeConfig(
    val adminEnabled: Boolean = false,
    val idempotencyEnabled: Boolean = true
) {
    companion object {
        fun fromEnvironment(): ServerRuntimeConfig {
            val admin = System.getenv("VOID_ALLIANCES_ADMIN_ENABLED")
                ?.equals("true", ignoreCase = true) == true ||
                System.getenv("ADMIN_ENABLED")?.equals("true", ignoreCase = true) == true
            return ServerRuntimeConfig(adminEnabled = admin)
        }
    }
}