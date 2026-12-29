package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.tech.TechTreeState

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
    val resultNotice: String,
    val effectiveHqLevel: Int = 0,
    val canStartNewBuild: Boolean = true
)

/**
 * Чистая предвалидация умного перехвата занятой очереди строительства.
 *
 * Правила безопасности:
 *  - перехват срабатывает только если на планете уже идёт стройка в ДРУГОМ слоте;
 *  - цена ускорения считается строго по единой формуле [BalanceConfig.SpeedupRules]
 *    (`<= 60 c` => `0 VC`);
 *  - зеркалит серверные предусловия `BuildingAndQueueHandler.startUpgrade`
 *    (принадлежность планеты, повреждения, занятость слота другим типом,
 *    дубликат `Штаба`/`Орбитальной обороны`, потолок уровней [BalanceConfig.LevelRules]
 *    и требование `nextLevel <= effectiveHqLevel` с учётом `effectiveHqLevel = currentHqLevel + 1`,
 *    если активная ускоряемая стройка — сам `HQ`);
 *  - подтверждение запрещено при нарушении любого правила старта, нехватке `VC`
 *    на ускорение ИЛИ ресурсов склада на новую постройку — это защищает от списания `VC`
 *    без запуска новой стройки.
 */
object BusyQueueInterceptRules {

    fun evaluate(
        planet: Planet,
        newSlotId: Int,
        newType: BuildingType,
        voidCores: Long,
        now: Long,
        config: BalanceConfig = BalanceConfig.default(),
        expectedOwnerId: String? = planet.ownerId,
        techTree: TechTreeState = TechTreeState(),
        busyTotalDurationMs: Long? = null
    ): BusyQueueIntercept? {
        val targetSlot = planet.slot(newSlotId) ?: return null
        if (targetSlot.isUpgrading) return null
        val otherBusySlots = planet.slots.filter { it.slotId != newSlotId && it.isUpgrading }
        val busySlot = otherBusySlots.firstOrNull() ?: return null
        val completesAt = busySlot.upgradeCompletesAt ?: return null

        val remainingMs = (completesAt - now).coerceAtLeast(0L)
        // [V65g] Полная длительность текущей стройки нужна для правила `0 VC`:
        // бесплатный дожим доступен только стройкам длиннее 2 минут.
        val techLabLevel = planet.slots
            .filter { it.type == BuildingType.TECH_LAB }
            .maxOfOrNull { it.level } ?: 0
        val totalDurationMs = busyTotalDurationMs ?: busySlot.type?.let { type ->
            Economy.upgradeDurationSeconds(
                type = type,
                currentLevel = busySlot.level,
                hqLevel = planet.hqLevel,
                techLabLevel = techLabLevel,
                techTree = techTree
            ) * 1000L
        }
        val speedupCost = config.speedup.costForMs(
            remainingMs = remainingMs,
            kind = SpeedupKind.STANDARD,
            totalDurationMs = totalDurationMs
        )
        val currentLevel = if (targetSlot.type == null) 0 else targetSlot.level
        val nextLevel = currentLevel + 1
        val levelCap = PlanetBuildingRules.levelCap(planet, newType, config)
        val currentHqLevel = planet.hqLevel
        val effectiveHqLevel = if (busySlot.type == BuildingType.HQ) {
            maxOf(currentHqLevel + 1, busySlot.level + 1)
        } else {
            currentHqLevel
        }
        val newCost = Economy.upgradeCost(newType, currentLevel)
        val slotRuleReason = if (targetSlot.type == null) {
            PlanetBuildingRules.slotBlockReason(planet, newSlotId)
                ?: PlanetBuildingRules.newBuildingBlockReason(planet, newType, config)
        } else {
            null
        }
        val hqDuplicate = newType == BuildingType.HQ && targetSlot.type == null &&
            (effectiveHqLevel > 0 || planet.slots.any { it.type == BuildingType.HQ })

        val ruleBlockReason = when {
            planet.ownerId == null || (expectedOwnerId != null && planet.ownerId != expectedOwnerId) ->
                "Планета не принадлежит вашей империи"
            targetSlot.damaged ->
                "Здание повреждено: сначала выполните ремонт"
            otherBusySlots.size > 1 ->
                "На планете активно несколько строек: сначала завершите текущие постройки"
            targetSlot.type != null && targetSlot.type != newType ->
                "Слот уже занят зданием «${targetSlot.type.displayName}»"
            slotRuleReason != null -> slotRuleReason
            currentLevel >= levelCap ->
                "Достигнут максимальный уровень здания ($levelCap)"
            hqDuplicate -> "На планете уже есть Штаб"
            PlanetBuildingRules.requiresHqLevel(planet, newType) && nextLevel > effectiveHqLevel ->
                if (effectiveHqLevel <= 0) {
                    "Требуется Штаб ур. $nextLevel (сначала постройте Штаб)"
                } else {
                    "Требуется Штаб ур. $nextLevel (сейчас Штаб ур. $effectiveHqLevel)"
                }
            else -> null
        }

        val canStartNewBuild = ruleBlockReason == null
        val hasEnoughVc = voidCores >= speedupCost
        val hasEnoughResources = planet.resources.covers(newCost)
        val blockReason = when {
            ruleBlockReason != null -> ruleBlockReason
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
            canConfirm = canStartNewBuild && hasEnoughVc && hasEnoughResources,
            blockReason = blockReason,
            prompt = prompt,
            confirmLabel = confirmLabel,
            resultNotice = "$busyName завершена · ${newType.displayName} запущена",
            effectiveHqLevel = effectiveHqLevel,
            canStartNewBuild = canStartNewBuild
        )
    }
}
