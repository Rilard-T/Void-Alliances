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

    /** Приводит ресурсы к неотрицательным конечным значениям (защита от `-1e-7` и `NaN`). */
    fun nonNegative(): Resources = Resources(
        metal = metal.takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
        gas = gas.takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
        crystals = crystals.takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
        serverTimestamp = serverTimestamp
    )

    /** Компактная игровая строка ресурсов для ошибок и журналов (не меняет [toString]). */
    fun formatCompact(): String {
        fun part(value: Double): String {
            val safe = if (value.isFinite()) value else 0.0
            return kotlin.math.round(safe).toLong().toString()
        }
        return "MTL ${part(metal)} · GAS ${part(gas)} · CRY ${part(crystals)}"
    }

    /** Хватает ли ресурсов на оплату [cost]. Эпсилон гасит ошибку Double. */
    fun covers(cost: Resources): Boolean =
        cost.metal.isFinite() && cost.gas.isFinite() && cost.crystals.isFinite() &&
            metal + EPSILON >= cost.metal &&
            gas + EPSILON >= cost.gas &&
            crystals + EPSILON >= cost.crystals

    /**
     * Начисление добычи за [seconds] секунд с интенсивностью [ratePerSecond].
     * Каждый ресурс отдельно ограничивается вместимостью склада [capacityPerResource],
     * не теряя уже имеющийся избыток (награды, трофеи, контракты) и не уходя в минус.
     */
    fun accrued(ratePerSecond: Resources, seconds: Double, capacityPerResource: Double): Resources {
        val safeSeconds = if (seconds.isFinite() && seconds > 0.0) seconds else 0.0
        val cap = if (capacityPerResource.isFinite() && capacityPerResource > 0.0) capacityPerResource else 0.0

        fun accrueOne(current: Double, rate: Double): Double {
            val base = current.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            val safeRate = rate.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
            // Склад уже выше капа (награды/трофеи/старый сейв): сохраняем
            // текущее значение как есть, без урезания вниз и без ложного минуса.
            if (base >= cap) return base
            if (safeSeconds <= 0.0 || safeRate <= 0.0) return base
            val ceiling = maxOf(base, cap)
            return (base + safeRate * safeSeconds).coerceAtMost(ceiling)
        }

        return Resources(
            metal = accrueOne(metal, ratePerSecond.metal),
            gas = accrueOne(gas, ratePerSecond.gas),
            crystals = accrueOne(crystals, ratePerSecond.crystals),
            serverTimestamp = serverTimestamp
        )
    }

    companion object {
        const val EPSILON = 1e-6
        val ZERO = Resources()
    }
}
