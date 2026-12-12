package com.voidalliances.core.economy

import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources

/**
 * Чистые правила повреждения построек при захвате чужой планеты.
 *
 * В отличие от колонизации (пустая планета без бесплатного HQ), захват не
 * обнуляет [Planet.hqLevel] и не стирает постройки: новая власть получает их
 * повреждёнными. Повреждённое здание работает вполсилы
 * ([BuildingSlot.effectiveLevel]) и не апгрейдится, пока его не отремонтируют
 * за часть стоимости со склада планеты:
 *  - точечно — [repairCostOf] / [repaired];
 *  - всю колонию разом — [repairAllCost] / [repairedAll].
 */
object CaptureDamage {

    /** Ремонт стоит половину стоимости текущего уровня здания. */
    const val REPAIR_COST_SHARE = 0.5

    /**
     * Помечает не-штабные постройки повреждёнными, сохраняя уровни и HQ.
     *
     * Планета без HQ (например, нейтральная) не повреждается: там сначала
     * строится первый штаб, это отдельный сценарий колонизации/захвата.
     */
    fun markDamaged(planet: Planet): Planet = planet.ensureBuildingSlots().let { base ->
        if (base.hqLevel <= 0) {
            base
        } else {
            base.copy(
                slots = base.slots.map { slot ->
                    if (slot.type == null || slot.type == BuildingType.HQ) slot
                    else slot.copy(damaged = true)
                }
            )
        }
    }

    /** Требует ли слот ремонта (повреждение захвата или мягкий урон целостности). */
    fun needsRepair(slot: BuildingSlot): Boolean =
        slot.type != null && (slot.damaged || slot.integrity < 100)

    /**
     * [V27-08] Единый признак повреждения колонии для HUD и 3D-маркеров.
     *
     * 3D-маркер на орбите и карточка `ИНФРА 100%` обязаны читать одно и то же
     * состояние: после полного ремонта (`integrity == 100`, `damaged == false`)
     * признак равен `false` и красный маркер исчезает.
     */
    fun planetNeedsRepair(planet: Planet): Boolean = planet.slots.any { needsRepair(it) }

    /** Стоимость ремонта здания [type] текущего уровня [level]. */
    fun repairCost(type: BuildingType, level: Int): Resources =
        Economy.upgradeCost(type, (level - 1).coerceAtLeast(0)) * REPAIR_COST_SHARE

    /** Стоимость ремонта конкретного слота; `null` — чинить нечего. */
    fun repairCostOf(slot: BuildingSlot): Resources? {
        val type = slot.type ?: return null
        if (!slot.damaged && slot.integrity >= 100) return null
        return repairCost(type, slot.level)
    }

    /** Снимает повреждение со слота [slotId], сохраняя уровень и тип. */
    fun repaired(planet: Planet, slotId: Int): Planet =
        planet.copy(
            slots = planet.slots.map { slot ->
                if (slot.slotId == slotId) slot.copy(damaged = false, integrity = 100) else slot
            }
        )

    /**
     * Суммарная стоимость ремонта всех повреждённых зданий планеты.
     *
     * Пустая сумма (ноль) означает, что чинить нечего. Расчёт чисто
     * детерминированный: те же слоты и уровни дают ту же цену.
     */
    fun repairAllCost(planet: Planet): Resources =
        planet.slots
            .mapNotNull { repairCostOf(it) }
            .fold(Resources()) { total, cost -> total + cost }

    /** Снимает повреждения со всех зданий разом, сохраняя уровни и HQ. */
    fun repairedAll(planet: Planet): Planet =
        planet.copy(
            slots = planet.slots.map { slot ->
                if (slot.damaged || slot.integrity < 100) slot.copy(damaged = false, integrity = 100) else slot
            }
        )
}
