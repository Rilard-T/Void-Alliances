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
    ANOMALY_EXPIRED,

    /** Щит новичка активен: налёты недоступны (можно снять вручную). */
    ROOKIE_SHIELD_ACTIVE,

    /** Здание повреждено захватом: апгрейд запрещён до ремонта. */
    BUILDING_DAMAGED,

    /** Здание не повреждено: чинить нечего. */
    BUILDING_NOT_DAMAGED,

    /** Флагман повреждён аварийным варпом: боевой вылет заблокирован до ремонта. */
    FLAGSHIP_DAMAGED,

    /** Флагман не повреждён: ремонт не требуется. */
    FLAGSHIP_NOT_DAMAGED,

    /** Ремонт флагмана уже запущен. */
    FLAGSHIP_REPAIR_IN_PROGRESS
}

/** Ошибка бизнес-логики авторитарного сервера. */
class GameException(
    val code: GameErrorCode,
    message: String
) : RuntimeException(message)
