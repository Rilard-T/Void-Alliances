package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Ресурсы планеты или груз флота.
 *
 * Значения дробные (Double), потому что добыча начисляется непрерывно:
 * за одну секунду шахта даёт, например, 0.33 металла. Округление до целых
 * делается только в UI. Дробная точность важна, иначе игрок терял бы ресурсы
 * при каждом тике сервера.
 *
 * [serverTimestamp] — момент UTC (ms since epoch), на который посчитаны значения.
 * Сервер при каждом запросе доначисляет добычу за `now - serverTimestamp`
 * и перезаписывает timestamp. У костов/resources-запросов timestamp равен 0
 * и смысла не несёт.
 */
@Serializable
data class Resources(
    val metal: Double = 0.0,
    val gas: Double = 0.0,
    val crystals: Double = 0.0,
    val serverTimestamp: Long = 0L
) {
    /** Суммарный объём груза — одна единица любого ресурса занимает одну единицу трюма. */
    val totalUnits: Double
        get() = metal + gas + crystals

    operator fun plus(other: Resources): Resources = Resources(
        metal = metal + other.metal,
        gas = gas + other.gas,
        crystals = crystals + other.crystals,
        serverTimestamp = maxOf(serverTimestamp, other.serverTimestamp)
    )

    operator fun minus(other: Resources): Resources = Resources(
        metal = metal - other.metal,
        gas = gas - other.gas,
        crystals = crystals - other.crystals,
        serverTimestamp = serverTimestamp
    )

    operator fun times(factor: Double): Resources = Resources(
        metal = metal * factor,
        gas = gas * factor,
        crystals = crystals * factor,
        serverTimestamp = serverTimestamp
    )

    /** Хватает ли ресурсов на оплату [cost]. Эпсилон гасит ошибку Double. */
    fun covers(cost: Resources): Boolean =
        metal + EPSILON >= cost.metal &&
            gas + EPSILON >= cost.gas &&
            crystals + EPSILON >= cost.crystals

    /**
     * Начисление добычи за [seconds] секунд с интенсивностью [ratePerSecond].
     * Каждый ресурс отдельно ограничивается вместимостью склада [capacityPerResource].
     */
    fun accrued(ratePerSecond: Resources, seconds: Double, capacityPerResource: Double): Resources =
        Resources(
            metal = (metal + ratePerSecond.metal * seconds).coerceAtMost(capacityPerResource),
            gas = (gas + ratePerSecond.gas * seconds).coerceAtMost(capacityPerResource),
            crystals = (crystals + ratePerSecond.crystals * seconds).coerceAtMost(capacityPerResource),
            serverTimestamp = serverTimestamp
        )

    companion object {
        const val EPSILON = 1e-6
        val ZERO = Resources()
    }
}
