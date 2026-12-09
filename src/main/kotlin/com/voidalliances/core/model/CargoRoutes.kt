package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Авто-маршрут грузового транспорта между двумя своими колониями.
 *
 * Маршрут описывает повторяющийся рейс `fromPlanetId -> toPlanetId`:
 * корабли класса [ShipClass.CARGO] вывозят ресурсы сверх резерва
 * ([keepReserveMetal] / [keepReserveGas] / [keepReserveCrystal]) и после
 * разгрузки возвращаются порожняком на планету отправления (челночный режим).
 *
 * Все поля имеют безопасные дефолты, поэтому старые сейвы читаются без
 * ошибок: список маршрутов просто пуст.
 *
 * @property metalAmount сколько MTL нужно вывезти за один рейс (не больше склада сверх резерва и трюма).
 * @property pausedReason понятная русская причина мягкой паузы; `null` — паузы нет.
 * @property lastRunAtMs игровое время последнего запуска рейса.
 * @property activeMissionId id незавершённой транспортной миссии этого маршрута.
 */
@Serializable
data class CargoAutoRoute(
    val id: String = "",
    val fromPlanetId: String = "",
    val toPlanetId: String = "",
    val metalAmount: Double = 0.0,
    val gasAmount: Double = 0.0,
    val crystalAmount: Double = 0.0,
    val keepReserveMetal: Double = 0.0,
    val keepReserveGas: Double = 0.0,
    val keepReserveCrystal: Double = 0.0,
    val enabled: Boolean = true,
    val pausedReason: String? = null,
    val lastRunAtMs: Long = 0L,
    val activeMissionId: String? = null
) {
    /** Запрошенный за рейс груз. */
    val requestedCargo: Resources
        get() = Resources(
            metal = metalAmount.coerceAtLeast(0.0),
            gas = gasAmount.coerceAtLeast(0.0),
            crystals = crystalAmount.coerceAtLeast(0.0)
        )

    /** Резерв, который маршрут не трогает. */
    val reserveCargo: Resources
        get() = Resources(
            metal = keepReserveMetal.coerceAtLeast(0.0),
            gas = keepReserveGas.coerceAtLeast(0.0),
            crystals = keepReserveCrystal.coerceAtLeast(0.0)
        )

    /** У маршрута есть что вывозить. */
    val hasCargoRequest: Boolean
        get() = requestedCargo.totalUnits > Resources.EPSILON
}
