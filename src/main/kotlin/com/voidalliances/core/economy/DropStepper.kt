package com.voidalliances.core.economy

import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.TroopType

/**
 * Степпер десанта в окне высадки.
 *
 * Раньше `+`/`-` меняли количество ровно на одну единицу, поэтому набрать
 * 30 пехотинцев или 10 танков приходилось десятками нажатий. Теперь шаг — 5
 * единиц (в пределах свободной вместимости), а `-` снимает такой же блок.
 *
 * Логика вынесена в core, чтобы её можно было проверить юнит-тестами и чтобы
 * клиент не мог выбрать больше, чем сервер разрешит (вес десанта учитывается
 * так же, как в проверке трюма).
 */
object DropStepper {

    /** Сколько единиц добавляет/снимает одно нажатие. */
    const val STEP = 5

    /**
     * Новое количество после нажатия `+`.
     *
     * @param count текущее количество этого типа войск.
     * @param available сколько единиц есть в гарнизоне планеты.
     * @param usedWeight уже занятая вместимость десанта (вес всех типов).
     * @param capacity полная вместимость десанта выбранного флота.
     */
    fun increase(
        troop: TroopType,
        count: Int,
        available: Int,
        usedWeight: Int,
        capacity: Int,
        step: Int = STEP
    ): Int {
        val weight = MissionRules.troopWeight(troop).coerceAtLeast(1)
        val freeWeight = (capacity - usedWeight).coerceAtLeast(0)
        val byCapacity = freeWeight / weight
        val byAvailable = (available - count).coerceAtLeast(0)
        val add = minOf(step.coerceAtLeast(1), byCapacity, byAvailable)
        return (count + add).coerceAtLeast(0)
    }

    /** Новое количество после нажатия `-` (никогда не ниже нуля). */
    fun decrease(count: Int, step: Int = STEP): Int =
        (count - step.coerceAtLeast(1)).coerceAtLeast(0)

    /** Максимум этого типа войск с учётом веса и свободной вместимости. */
    fun maxCount(troop: TroopType, available: Int, usedWeight: Int, capacity: Int): Int {
        val weight = MissionRules.troopWeight(troop).coerceAtLeast(1)
        return minOf(available.coerceAtLeast(0), ((capacity - usedWeight).coerceAtLeast(0)) / weight)
    }
}
