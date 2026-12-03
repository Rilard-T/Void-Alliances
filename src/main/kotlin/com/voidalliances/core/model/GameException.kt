package com.voidalliances.core.model

/**
 * Машиночитаемые коды ошибок сервера.
 * Клиент показывает локализованный текст по коду, а не по message.
 */
enum class GameErrorCode {
    INVALID_REQUEST,
    NOT_FOUND,
    NOT_OWNER,
    HQ_LEVEL_TOO_LOW,
    MAX_LEVEL_REACHED,
    BUILD_IN_PROGRESS,
    NO_BUILD_IN_PROGRESS,
    INSUFFICIENT_RESOURCES,
    INSUFFICIENT_CORES,
    INSUFFICIENT_CREDITS,
    SHIPYARD_LEVEL_TOO_LOW,
    BARRACKS_LEVEL_TOO_LOW,
    FLEET_UNAVAILABLE,
    CARGO_CAPACITY_EXCEEDED,
    TROOP_CAPACITY_EXCEEDED,
    COSMETIC_NOT_OWNED,

    /** Цель под протекторатом новичков: PvP-атака запрещена до HQ 3. */
    PROTECTORATE_ACTIVE,

    /** PvE-аномалия истекла до прибытия флота. */
    ANOMALY_EXPIRED
}

/** Ошибка бизнес-логики авторитарного сервера. */
class GameException(
    val code: GameErrorCode,
    message: String
) : RuntimeException(message)
