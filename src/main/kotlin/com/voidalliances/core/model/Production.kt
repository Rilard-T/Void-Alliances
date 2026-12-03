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
