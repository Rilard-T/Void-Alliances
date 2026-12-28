package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources

/**
 * Результат предвалидации перехвата занятой очереди строительства планеты.
 *
 * @property busySlotId слот, в котором уже идёт стройка.
 * @property busyType тип текущей постройки (для подписи в диалоге).
 * @property busyRemainingMs остаток текущей стройки на момент проверки.
 * @property speedupCost стоимость ускорения текущей стройки по [BalanceConfig.SpeedupRules].
 * @property newCost цена новой постройки/апгрейда со склада планеты.
 * @property hasEnoughVc хватает ли `VC` на ускорение.
 * @property hasEnoughResources хватает ли `MTL/GAS/CRY` склада на новую постройку.
 */
data class BusyQueueIntercept(
    val planetId: String,
    val newSlotId: Int,
    val newType: BuildingType,
    val busySlotId: Int,
    val busyType: BuildingType?,
    val busyRemainingMs: Long,
    val speedupCost: Long,
    val newCost: Resources,
    val hasEnoughVc: Boolean,
    val hasEnoughResources: Boolean,
    val canConfirm: Boolean,
    val blockReason: String?,
    val prompt: String,
    val confirmLabel: String,
    val resultNotice: String
)

/**
 * Чистая предвалидация умного перехвата занятой очереди строительства.
 *
 * Правила безопасности:
 *  - перехват срабатывает только если на планете уже идёт стройка в ДРУГОМ слоте;
 *  - цена ускорения считается строго по единой формуле [BalanceConfig.SpeedupRules]
 *    (`<= 60 c` => `0 VC`);
 *  - подтверждение запрещено, если не хватает `VC` на ускорение ИЛИ ресурсов
 *    склада на новую постройку — это защищает от списания `VC` без запуска новой стройки.
 */
object BusyQueueInterceptRules {

    fun evaluate(
        planet: Planet,
        newSlotId: Int,
        newType: BuildingType,
        voidCores: Long,
        now: Long,
        config: BalanceConfig = BalanceConfig.default()
    ): BusyQueueIntercept? {
        val busySlot = planet.slots.firstOrNull { it.slotId != newSlotId && it.isUpgrading } ?: return null
        val completesAt = busySlot.upgradeCompletesAt ?: return null
        val targetSlot = planet.slot(newSlotId) ?: return null

        val remainingMs = (completesAt - now).coerceAtLeast(0L)
        val speedupCost = config.speedup.costForMs(remainingMs, SpeedupKind.STANDARD)
        val currentLevel = if (targetSlot.type == null) 0 else targetSlot.level
        val newCost = Economy.upgradeCost(newType, currentLevel)

        val hasEnoughVc = voidCores >= speedupCost
        val hasEnoughResources = planet.resources.covers(newCost)
        val blockReason = when {
            !hasEnoughVc && !hasEnoughResources ->
                "Не хватает $speedupCost VC на ускорение и ресурсов на складе планеты для новой постройки"
            !hasEnoughVc -> "Не хватает $speedupCost VC на ускорение текущей постройки"
            !hasEnoughResources -> "Не хватает ресурсов на складе планеты для новой постройки"
            else -> null
        }
        val free = speedupCost == 0L
        val prompt = if (free) {
            "Завершить текущую постройку бесплатно (0 VC) и сразу запустить новую?"
        } else {
            "Ускорить текущую постройку за $speedupCost VC и сразу запустить новую?"
        }
        val confirmLabel = if (free) {
            "ЗАВЕРШИТЬ (0 VC) И ЗАПУСТИТЬ"
        } else {
            "УСКОРИТЬ ($speedupCost VC) И ЗАПУСТИТЬ"
        }
        val busyName = busySlot.type?.displayName ?: "Стройка"
        return BusyQueueIntercept(
            planetId = planet.id,
            newSlotId = newSlotId,
            newType = newType,
            busySlotId = busySlot.slotId,
            busyType = busySlot.type,
            busyRemainingMs = remainingMs,
            speedupCost = speedupCost,
            newCost = newCost,
            hasEnoughVc = hasEnoughVc,
            hasEnoughResources = hasEnoughResources,
            canConfirm = hasEnoughVc && hasEnoughResources,
            blockReason = blockReason,
            prompt = prompt,
            confirmLabel = confirmLabel,
            resultNotice = "$busyName завершена · ${newType.displayName} запущена"
        )
    }
}
