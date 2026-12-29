package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Заказ на постройку кораблей на верфи.
 *
 * Очередь последовательная: пока не завершится текущий заказ, следующий
 * не начинается. Стоимость списывается сразу при постановке в очередь,
 * а корабли появляются на орбите только в момент [completesAt] — это делает
 * ускорение за voidCores честной покупкой времени, а не ресурсов.
 *
 * @property remainingCount сколько кораблей ещё не передано флоту.
 *   При завершении заказа корабли добавляются разом, а заказ удаляется.
 * @property completesAt UTC-мс завершения всего заказа.
 */
@Serializable
data class ShipBuildOrder(
    val orderId: String,
    val shipType: ShipType,
    val remainingCount: Int,
    val completesAt: Long
)

/** Компактная группа одинаковых заказов верфи для сводки очереди. */
data class ShipyardQueueGroup(
    val shipType: ShipType,
    val count: Int,
    /** Секунды до выхода следующего корабля группы (минимум 0). */
    val nextRemainingSec: Long,
    /** Секунды до выхода последнего корабля группы (минимум 0). */
    val totalRemainingSec: Long
)

/**
 * Схлопывает подряд идущие заказы верфи одного типа корабля в компактные группы.
 *
 * Чистая функция без побочных эффектов: порядок — по времени завершения.
 * Косметический скин не дробит группу (`ShipType.blueprint`).
 */
fun summarizeShipyardQueue(orders: List<ShipBuildOrder>, nowMs: Long): List<ShipyardQueueGroup> {
    if (orders.isEmpty()) return emptyList()
    fun remainingSec(completesAt: Long): Long =
        ((completesAt - nowMs).coerceAtLeast(0L) + 999L) / 1000L

    val groups = mutableListOf<ShipyardQueueGroup>()
    var index = 0
    val sorted = orders.sortedBy { it.completesAt }
    while (index < sorted.size) {
        val first = sorted[index]
        val blueprint = first.shipType.blueprint
        var count = 0
        var lastCompletesAt = first.completesAt
        var next = index
        while (next < sorted.size && sorted[next].shipType.blueprint == blueprint) {
            count += sorted[next].remainingCount.coerceAtLeast(0)
            lastCompletesAt = sorted[next].completesAt
            next++
        }
        if (count > 0) {
            groups += ShipyardQueueGroup(
                shipType = blueprint,
                count = count,
                nextRemainingSec = remainingSec(first.completesAt),
                totalRemainingSec = remainingSec(lastCompletesAt)
            )
        }
        index = next
    }
    return groups
}

/**
 * Заказ на постройку десанта в казарме.
 * Семантика та же, что у [ShipBuildOrder]: ресурсы сразу, войска в [completesAt].
 */
@Serializable
data class TroopBuildOrder(
    val orderId: String,
    val troopType: TroopType,
    val remainingCount: Int,
    val completesAt: Long
)

/** Компактная группа одинаковых заказов казармы для сводки очереди. */
data class BarracksQueueGroup(
    val troopType: TroopType,
    val count: Int,
    /** Секунды до выхода следующего отряда группы (минимум 0). */
    val nextRemainingSec: Long,
    /** Секунды до выхода последнего отряда группы (минимум 0). */
    val totalRemainingSec: Long
)

/**
 * Схлопывает подряд идущие заказы казармы одного типа десанта в группы.
 *
 * Чистая функция без побочных эффектов: порядок — по времени завершения.
 * Аналогично [summarizeShipyardQueue]: `Пехота ×5` × 4 -> `Пехота ×20`.
 */
fun summarizeBarracksQueue(orders: List<TroopBuildOrder>, nowMs: Long): List<BarracksQueueGroup> {
    if (orders.isEmpty()) return emptyList()
    fun remainingSec(completesAt: Long): Long =
        ((completesAt - nowMs).coerceAtLeast(0L) + 999L) / 1000L

    val groups = mutableListOf<BarracksQueueGroup>()
    var index = 0
    val sorted = orders.sortedBy { it.completesAt }
    while (index < sorted.size) {
        val first = sorted[index]
        var count = 0
        var lastCompletesAt = first.completesAt
        var next = index
        while (next < sorted.size && sorted[next].troopType == first.troopType) {
            count += sorted[next].remainingCount.coerceAtLeast(0)
            lastCompletesAt = sorted[next].completesAt
            next++
        }
        if (count > 0) {
            groups += BarracksQueueGroup(
                troopType = first.troopType,
                count = count,
                nextRemainingSec = remainingSec(first.completesAt),
                totalRemainingSec = remainingSec(lastCompletesAt)
            )
        }
        index = next
    }
    return groups
}

/**
 * Заказ на постройку орбитальных турелей обороны.
 * По завершению увеличивает уровень здания ORBITAL_DEFENSE на [remainingCount].
 */
@Serializable
data class OrbitalDefenseBuildOrder(
    val orderId: String,
    val remainingCount: Int,
    val completesAt: Long
)
