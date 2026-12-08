package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.voidalliances.app.render.PlanetLightSettings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun ActionDrawer(
    visible: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = {},
    /** When false the content owns its scrolling and can pin a footer to the drawer bottom. */
    scrollable: Boolean = true,
    widthFraction: Float = 0.66f,
    minWidth: Dp = 260.dp,
    maxWidth: Dp = 640.dp,
    headerTitle: String? = null,
    headerBadge: String? = null,
    headerBadgeColor: Color = VisorColors.ProgressAttack,
    headerIcon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(animationSpec = tween(220), initialOffsetX = { it }) + fadeIn(tween(180)),
        exit = slideOutHorizontally(animationSpec = tween(180), targetOffsetX = { it }) + fadeOut(tween(140)),
        modifier = modifier,
    ) {
        // Контент рендерится только в открытом состоянии: при закрытии не
        // остаётся пустой чёрной рамки, которая мелькала на анимации.
        if (!visible) return@AnimatedVisibility
        VisorPanel(
            accent = accent,
            containerAlpha = 0.97f,
            chamfer = 10.dp,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .widthIn(min = minWidth, max = maxWidth)
                .fillMaxHeight(),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (headerTitle != null) Arrangement.spacedBy(6.dp) else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (headerTitle != null) {
                        if (headerIcon != null) {
                            VisorIcon(
                                imageVector = headerIcon,
                                tint = accent,
                                size = 14.dp,
                            )
                        }
                        VisorText(
                            headerTitle,
                            style = VisorType.label,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (headerBadge != null) {
                            VisorBadge(text = headerBadge, color = headerBadgeColor)
                        }
                    }
                    VisorButton(
                        label = "[ X ]",
                        accent = VisorColors.TextDim,
                        onClick = onClose,
                        modifier = Modifier.width(48.dp).height(22.dp),
                    )
                }
                if (headerTitle != null) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                }
                // Bounded region: a scrollable body, or content that pins its own action bar.
                val contentModifier = Modifier.fillMaxWidth().weight(1f)
                if (scrollable) {
                    Column(
                        contentModifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        content()
                    }
                } else {
                    Column(contentModifier) {
                        content()
                    }
                }
            }
        }
    }
}

/**
 * Казна империи: именно эти числа списываются при любой постройке,
 * поэтому они же показываются рядом с ценами.
 */
@Composable
fun PlanetStock(resources: Resources, accent: Color) {
    VisorText(
        "СКЛАД ПЛАНЕТЫ: ${formatAmount(resources.metal)} M · ${formatAmount(resources.gas)} G · ${formatAmount(resources.crystals)} C",
        style = VisorType.micro,
        color = accent,
    )
}

@Composable
fun SlotActionContent(
    planet: Planet,
    slot: BuildingSlot,
    now: Long,
    voidCores: Long,
    accent: Color,
    onStartUpgrade: (BuildingType) -> Unit,
    onSpeedUp: () -> Unit,
    onBuildShip: (ShipType) -> Unit = {},
    onSpeedUpShipOrder: (String) -> Unit = {},
    onBuildTroop: (TroopType, Int) -> Unit = { _, _ -> },
    onBuildOrbitalDefense: (Int) -> Unit = {},
    onDemolish: () -> Unit = {},
    /** Ремонт повреждённого при захвате здания со склада планеты. */
    onRepair: (() -> Unit)? = null,
    /** Сбрасывает прошлую ошибку верфи при смене вкладки MK1/MK2/MK3 или выборе корабля. */
    onClearError: () -> Unit = {},
    /** Склад этой планеты: стоимость строительства списывается только отсюда. */
    localResources: Resources = planet.resources,
    /** Текущее число флагманов (авианосцев) игрока и лимит по империи. */
    empireFlagshipCount: Int = 0,
    flagshipLimit: Int = 1,
    /** Живая конфигурация баланса сервера (обновляется после правок в DEV). */
    balanceConfig: BalanceConfig = BalanceConfig.default(),
    /** Состояние дерева технологий для расчёта скорости стройки и производства. */
    techTree: TechTreeState = TechTreeState(),
) {
    VisorText(
        if (slot.isOrbitalSlot) "ORBITAL SLOT" else "SLOT ${"%02d".format(slot.slotId)}",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        slot.type?.let { type ->
            VisorIcon(
                imageVector = VisorIcons.buildingIcon(type),
                tint = if (slot.damaged) VisorColors.ProgressAttack else accent,
                size = 15.dp,
            )
        }
        VisorText(
            slot.type?.displayName?.uppercase(Locale.US)
                ?: if (slot.isOrbitalSlot) "ORBITAL DEFENSE SITE" else "EMPTY SITE",
            style = VisorType.label,
            color = VisorColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (slot.damaged) {
            VisorBadge(text = "ПОВРЕЖДЕНО", color = VisorColors.ProgressAttack)
        }
    }
    PlanetStock(localResources, accent)
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    if (slot.isUpgrading) {
        VisorText("СТРОЙКА ИДЁТ", style = VisorType.micro, color = VisorColors.TextDim)
        slot.upgradeCompletesAt?.let { complete ->
            VisorText("Осталось: ${formatDuration(complete - now)}", style = VisorType.label, color = VisorColors.VesperaAccent)
            val remaining = (complete - now).coerceAtLeast(0L)
            val cost = Economy.speedUpCoreCost(remaining)
            VisorButton(
                label = "FINISH · $cost VC",
                accent = accent,
                enabled = voidCores >= cost,
                onClick = onSpeedUp,
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        }
    } else if (slot.type != null) {
        val levelCap = balanceConfig.levels.maxLevelFor(slot.type)
        val atOrAboveCap = slot.level >= levelCap
        val aboveCap = slot.level > levelCap
        VisorText(
            when {
                aboveCap && slot.damaged -> "Уровень: ${slot.level} (наслед., макс. $levelCap · эфф. ${slot.effectiveLevel} · 50%)"
                aboveCap -> "Уровень: ${slot.level} (наслед. макс. $levelCap)"
                slot.damaged -> "Уровень: ${slot.level} (эфф. ${slot.effectiveLevel} · 50%)"
                else -> "Уровень: ${slot.level}"
            },
            style = VisorType.body,
            color = if (slot.damaged) VisorColors.ProgressAttack else VisorColors.TextPrimary,
        )
        if (slot.damaged) {
            val repairCost = CaptureDamage.repairCostOf(slot)
            if (repairCost != null) {
                val canRepair = localResources.covers(repairCost) && onRepair != null
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.ProgressAttack.copy(alpha = 0.08f), RoundedCornerShape(2.dp))
                        .border(1.dp, VisorColors.ProgressAttack.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.Wrench, tint = VisorColors.VesperaSecondary, size = 12.dp)
                        VisorText(
                            "ТРЕБУЕТСЯ РЕМОНТ · АПГРЕЙД ЗАБЛОКИРОВАН",
                            style = VisorType.micro,
                            color = VisorColors.ProgressAttack,
                        )
                    }
                    VisorText(
                        "Ремонт (склад планеты): ${formatAmount(repairCost.metal)} M · ${formatAmount(repairCost.gas)} G · ${formatAmount(repairCost.crystals)} C",
                        style = VisorType.micro,
                        color = if (localResources.covers(repairCost)) VisorColors.TextPrimary else VisorColors.ProgressAttack,
                        maxLines = 2,
                    )
                    VisorButton(
                        label = "РЕМОНТ ПОСТРОЙКИ",
                        accent = VisorColors.VesperaSecondary,
                        enabled = canRepair,
                        onClick = { onRepair?.invoke() },
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                    )
                }
            }
        }
        val targetLevel = slot.level + 1
        val blockedByHq = !atOrAboveCap && slot.type != BuildingType.HQ && targetLevel > planet.hqLevel
        // Потолок уровней настраивается в балансе: у штаба и обычных зданий
        // он свой. Уже более высокий уровень из старого сейва не блокирует игру.
        val blockedByCap = atOrAboveCap || targetLevel > levelCap
        val cost = Economy.upgradeCost(slot.type, slot.level)
        val techLabLevel = planet.slots.filter { it.type == BuildingType.TECH_LAB }.maxOfOrNull { it.effectiveLevel } ?: 0
        val seconds = Economy.upgradeDurationSeconds(slot.type, slot.level, planet.hqLevel, techLabLevel, techTree)
        // Явный эффект здания: что даёт текущий уровень и какой будет прирост.
        val effect = BuildingEffects.describe(
            type = slot.type,
            level = slot.effectiveLevel,
            hqLevel = planet.hqLevel,
            techLabLevel = techLabLevel,
            tradeHubLevel = planet.slots
                .filter { it.type == BuildingType.TRADE_HUB }
                .sumOf { it.effectiveLevel }
                .coerceAtLeast(slot.effectiveLevel),
            config = balanceConfig,
        )
        VisorText(effect.description, style = VisorType.micro, color = VisorColors.TextDim)
        VisorText("Сейчас: ${effect.current}", style = VisorType.micro, color = accent)
        if (!blockedByCap) {
            VisorText("След. ур.: ${effect.next}", style = VisorType.micro, color = VisorColors.VesperaAccent)
            // Стоимость платится со склада этой планеты, а не из общего котла.
            val hasRes = localResources.covers(cost)
            VisorText(
                "Стоимость: ${formatAmount(cost.metal)} M · ${formatAmount(cost.gas)} G · ${formatAmount(cost.crystals)} C",
                style = VisorType.micro,
                color = if (hasRes) VisorColors.TextDim else VisorColors.ProgressAttack,
            )
            if (!hasRes) {
                VisorText(
                    "НЕ ХВАТАЕТ НА СКЛАДЕ ПЛАНЕТЫ · ПЕРЕВЕЗИ РЕСУРСЫ ФЛОТОМ",
                    style = VisorType.micro,
                    color = VisorColors.ProgressAttack,
                )
            }
            VisorText("Время: ${formatDuration(seconds * 1000L)}", style = VisorType.micro, color = VisorColors.TextDim)
            if (blockedByHq) {
                VisorText("ТРЕБУЕТСЯ ШТАБ (HQ) УР. $targetLevel", style = VisorType.micro, color = VisorColors.VesperaAccent)
            }
            VisorButton(
                label = when {
                    slot.damaged -> "СНАЧАЛА РЕМОНТ"
                    else -> "UPGRADE · LVL $targetLevel"
                },
                accent = accent,
                enabled = !slot.damaged && !blockedByHq && hasRes,
                onClick = { onStartUpgrade(slot.type) },
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        } else {
            VisorText(
                if (aboveCap) {
                    "НАСЛЕДОВАННЫЙ УРОВЕНЬ ${slot.level} (МАКС. $levelCap) · ДАЛЬШЕ НЕ ПРОКАЧИВАЕТСЯ"
                } else {
                    "МАКСИМАЛЬНЫЙ УРОВЕНЬ: $levelCap · ДАЛЬШЕ НЕ ПРОКАЧИВАЕТСЯ"
                },
                style = VisorType.micro,
                color = VisorColors.Warning,
            )
            VisorButton(
                label = if (slot.damaged) "СНАЧАЛА РЕМОНТ" else "MAX LEVEL · $levelCap",
                accent = accent,
                enabled = false,
                onClick = {},
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        }
        if (slot.type != BuildingType.HQ) {
            val refund = Economy.upgradeCost(slot.type, (slot.level - 1).coerceAtLeast(0)) * 0.5
            VisorText(
                "СНОС: +${formatAmount(refund.metal)} M · +${formatAmount(refund.gas)} G · +${formatAmount(refund.crystals)} C",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
            VisorButton(
                label = "СНЕСТИ ЗДАНИЕ",
                accent = VisorColors.ProgressAttack,
                onClick = onDemolish,
                modifier = Modifier.fillMaxWidth().height(22.dp),
            )
        }
    } else {
        VisorText("ВЫБЕРИТЕ ПОСТРОЙКУ", style = VisorType.micro, color = VisorColors.TextDim)
        val types = if (slot.isOrbitalSlot) {
            listOf(BuildingType.ORBITAL_DEFENSE)
        } else {
            BuildingType.entries.filter {
                it != BuildingType.ORBITAL_DEFENSE && (it != BuildingType.HQ || planet.hqLevel == 0)
            }
        }
        types.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { type ->
                    VisorButton(
                        label = shortName(type),
                        accent = accent,
                        onClick = { onStartUpgrade(type) },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

    // Верфь: производство боевых и транспортных кораблей + очередь с таймером.
    if (slot.type == BuildingType.SHIPYARD && slot.level >= 1) {
        val maxYardLevel = planet.slots
            .filter { it.type == BuildingType.SHIPYARD }
            .maxOfOrNull { it.level } ?: slot.level
        // Лаборатория этой планеты: MK2 открывается с уровня 1, MK3 — с уровня 3.
        val techLabLevel = planet.slots
            .filter { it.type == BuildingType.TECH_LAB }
            .maxOfOrNull { it.level } ?: 0
        var selectedTier by remember { mutableStateOf(ShipTier.MK1) }

        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText("ВЕРФЬ // ПРОИЗВОДСТВО КОРАБЛЕЙ", style = VisorType.label, color = accent)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ShipTier.entries.forEach { tier ->
                val active = tier == selectedTier
                val reqLevel = ShipyardRules.shipyardLevelRequired(tier)
                val reqLab = ShipyardRules.techLabLevelRequired(tier)
                val unlocked = maxYardLevel >= reqLevel && techLabLevel >= reqLab
                val currentOnClearError by rememberUpdatedState(onClearError)
                Box(
                    Modifier
                        .weight(1f)
                        .height(20.dp)
                        .background(
                            if (active) accent.copy(alpha = 0.18f) else Color.Transparent,
                            RoundedCornerShape(2.dp),
                        )
                        .border(
                            1.dp,
                            if (active) accent else VisorColors.Hairline,
                            RoundedCornerShape(2.dp),
                        )
                        .pointerInput(tier, maxYardLevel, techLabLevel) {
                            detectTapGestures {
                                selectedTier = tier
                                // Ошибка прошлой вкладки не должна висеть на новой.
                                currentOnClearError()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    VisorText(
                        "${tier.name}${
                            when {
                                maxYardLevel < reqLevel -> " L$reqLevel"
                                techLabLevel < reqLab -> " LAB$reqLab"
                                else -> ""
                            }
                        }",
                        style = VisorType.micro,
                        color = if (active) accent else if (unlocked) VisorColors.TextPrimary else VisorColors.TextDim,
                    )
                }
            }
        }

        val reqYardLevel = ShipyardRules.shipyardLevelRequired(selectedTier)
        val reqLabLevel = ShipyardRules.techLabLevelRequired(selectedTier)
        // Тир открыт только когда хватает и верфи, и лаборатории: иначе сервер
        // отклонит заказ, а игрок увидит ошибку уже после нажатия.
        val tierUnlocked = maxYardLevel >= reqYardLevel && techLabLevel >= reqLabLevel
        val flagshipCapReached = empireFlagshipCount >= flagshipLimit
        VisorText(
            "ЛИМИТ ФЛАГМАНОВ: $empireFlagshipCount / $flagshipLimit" +
                if (flagshipCapReached) " · ЛИМИТ ДОСТИГНУТ" else "",
            style = VisorType.micro,
            color = if (flagshipCapReached) VisorColors.VesperaSecondary else VisorColors.TextDim,
        )
        val buildableClasses = listOf(
            ShipClass.INTERCEPTOR,
            ShipClass.FIGHTER,
            ShipClass.BOMBER,
            ShipClass.CARRIER,
            ShipClass.CARGO,
        )
        buildableClasses.forEach { hull ->
            val shipType = ShipType(hull, selectedTier)
            val cost = Economy.shipCost(shipType, 1)
            val buildSec = Economy.shipBuildSeconds(shipType, techLabLevel)
            // Стоимость списывается со склада этой планеты — по нему и проверяем.
            val canAfford = localResources.covers(cost)
            val blockedByFlagshipCap = hull == ShipClass.CARRIER && flagshipCapReached
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(
                            imageVector = VisorIcons.shipSilhouette(hull),
                            tint = if (hull == ShipClass.CARRIER) VisorColors.VoidCores else accent,
                            size = 14.dp,
                        )
                        VisorText(
                            "${hull.displayName.uppercase(Locale.US)} ${selectedTier.name}",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                    }
                    VisorButton(
                        label = when {
                            maxYardLevel < reqYardLevel -> "YARD L$reqYardLevel"
                            techLabLevel < reqLabLevel -> "LAB L$reqLabLevel"
                            blockedByFlagshipCap -> "ЛИМИТ"
                            else -> "СТРОИТЬ"
                        },
                        accent = accent,
                        enabled = tierUnlocked && canAfford && !blockedByFlagshipCap,
                        onClick = {
                            // Выбор доступного корабля снимает прошлую ошибку верфи.
                            onClearError()
                            onBuildShip(shipType)
                        },
                        modifier = Modifier.width(84.dp).height(20.dp),
                    )
                }
                if (blockedByFlagshipCap) {
                    VisorText(
                        "ДОСТИГНУТ ЛИМИТ ФЛАГМАНОВ ($empireFlagshipCount / $flagshipLimit) — ОСНУЙТЕ ИЛИ ЗАХВАТИТЕ КОЛОНИЮ",
                        style = VisorType.micro,
                        color = VisorColors.ProgressAttack,
                        maxLines = 2,
                    )
                }
                VisorText(
                    "${formatAmount(cost.metal)} M · ${formatAmount(cost.gas)} G · ${formatAmount(cost.crystals)} C · ${formatDuration(buildSec * 1000L)}",
                    style = VisorType.micro,
                    color = if (canAfford) VisorColors.TextDim else VisorColors.ProgressAttack,
                )
                if (maxYardLevel >= reqYardLevel && techLabLevel < reqLabLevel) {
                    // Прямо в строке корабля: чего не хватает для этого тира.
                    VisorText(
                        "НУЖНА ЛАБОРАТОРИЯ L$reqLabLevel (ЕСТЬ $techLabLevel)",
                        style = VisorType.micro,
                        color = VisorColors.VesperaAccent,
                        maxLines = 2,
                    )
                }
                val roleSummary = when (hull) {
                    ShipClass.INTERCEPTOR -> "ПЕРЕХВАТ"
                    ShipClass.FIGHTER -> "УДАР"
                    ShipClass.BOMBER -> "УДАР ПО КРУПНЫМ"
                    ShipClass.CARRIER -> "НОСИТЕЛЬ / ДЕСАНТ"
                    ShipClass.CARGO -> "ТРАНСПОРТ / ГРУЗ"
                }
                val capacityText = when (hull) {
                    ShipClass.CARRIER -> " · ДЕСАНТ ${formatAmount(shipType.stats.troopCapacity)} · ТРЮМ ${formatAmount(shipType.stats.cargoCapacity)}"
                    ShipClass.CARGO -> " · ТРЮМ ${formatAmount(shipType.stats.cargoCapacity)}"
                    else -> ""
                }
                VisorText(
                    "$roleSummary · HP ${formatAmount(shipType.stats.hp)} · DMG ${formatAmount(shipType.stats.damage)} · SPD ${formatAmount(shipType.stats.speed)}$capacityText",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        }

        if (planet.shipBuildQueue.isNotEmpty()) {
            VisorText("ОЧЕРЕДЬ ВЕРФИ", style = VisorType.micro, color = VisorColors.TextPrimary)
            planet.shipBuildQueue.forEach { order ->
                val rem = (order.completesAt - now).coerceAtLeast(0L)
                val coreCost = Economy.speedUpCoreCost(rem)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "${order.shipType.hull.displayName} ×${order.remainingCount} · ${formatDuration(rem)}",
                        style = VisorType.micro,
                        color = VisorColors.VesperaAccent,
                    )
                    VisorButton(
                        label = "${coreCost}VC",
                        accent = accent,
                        enabled = voidCores >= coreCost,
                        onClick = { onSpeedUpShipOrder(order.orderId) },
                        modifier = Modifier.width(54.dp).height(20.dp),
                    )
                }
            }
        }
    }

    // Казармы: найм наземных войск с выбором количества (1 / 5 / 10).
    if (slot.type == BuildingType.BARRACKS && slot.level >= 1) {
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText("КАЗАРМЫ // НАЙМ ДЕСАНТА", style = VisorType.label, color = accent)
        TroopType.entries.forEach { troop ->
            val cost1 = TroopCatalog.cost(troop, 1)
            val buildSec = TroopCatalog.buildSeconds(troop)
            val barracksLevel = planet.slots.filter { it.type == BuildingType.BARRACKS }.maxOfOrNull { it.level } ?: slot.level
            val unlocked = barracksLevel >= TroopCatalog.barracksLevelRequired(troop)
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(
                            imageVector = VisorIcons.troopIcon(troop),
                            tint = accent,
                            size = 13.dp,
                        )
                        VisorText(
                            troop.displayName.uppercase(Locale.US),
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1, 5, 10).forEach { count ->
                            val cost = TroopCatalog.cost(troop, count)
                            val canAfford = localResources.covers(cost)
                            VisorButton(
                                label = "$count",
                                accent = accent,
                                enabled = unlocked && canAfford,
                                onClick = { onBuildTroop(troop, count) },
                                modifier = Modifier.width(36.dp).height(20.dp),
                            )
                        }
                    }
                }
                VisorText(
                    "${formatAmount(cost1.metal)} M · ${formatAmount(cost1.gas)} G · ${formatAmount(cost1.crystals)} C · ${formatDuration(buildSec * 1000L)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
                VisorText(
                    when (troop) {
                        TroopType.INFANTRY -> "ШТУРМОВОЙ ДЕСАНТ"
                        TroopType.MECH -> "ТЯЖЁЛЫЙ ШТУРМ"
                        TroopType.SIEGE_TANK -> "ОСАДА"
                    } + " · ВЕС ${MissionRules.troopWeight(troop)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        }
        if (planet.troopBuildQueue.isNotEmpty()) {
            VisorText("ОЧЕРЕДЬ КАЗАРМ", style = VisorType.micro, color = VisorColors.TextPrimary)
            planet.troopBuildQueue.forEach { order ->
                VisorText(
                    "${order.troopType.displayName} ×${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
                    style = VisorType.micro,
                    color = VisorColors.VesperaAccent,
                )
            }
        }
    }

    // Орбитальная оборона: строительство турелей с выбором партии 1/5/10.
    if (slot.type == BuildingType.ORBITAL_DEFENSE && slot.level >= 1) {
        val orbitalCap = balanceConfig.levels.maxLevelFor(BuildingType.ORBITAL_DEFENSE)
        val queuedTurrets = planet.orbitalDefenseBuildQueue.sumOf { it.remainingCount }
        val remainingOrbitalCapacity = (orbitalCap - slot.level - queuedTurrets).coerceAtLeast(0)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText("ОРБИТАЛЬНАЯ ОБОРОНА // ТУРЕЛИ", style = VisorType.label, color = accent)
        if (remainingOrbitalCapacity <= 0) {
            VisorText(
                "ЛИМИТ ТУРЕЛЕЙ ДОСТИГНУТ (${slot.level}/$orbitalCap)",
                style = VisorType.micro,
                color = VisorColors.Warning,
            )
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 5, 10).forEach { count ->
                    val cost = Economy.orbitalDefenseCost(slot.level, count)
                    val buildSec = Economy.orbitalDefenseBuildSeconds(slot.level, count, techTree)
                    val canAfford = localResources.covers(cost)
                    val fitsCap = count <= remainingOrbitalCapacity
                    VisorButton(
                        label = "+$count",
                        accent = accent,
                        enabled = canAfford && fitsCap,
                        onClick = { onBuildOrbitalDefense(count) },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
            }
            VisorText(
                "Стоимость за 1: ${formatAmount(Economy.orbitalDefenseCost(slot.level, 1).metal)} M · ${formatAmount(Economy.orbitalDefenseCost(slot.level, 1).gas)} G · ${formatAmount(Economy.orbitalDefenseCost(slot.level, 1).crystals)} C",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
        if (planet.orbitalDefenseBuildQueue.isNotEmpty()) {
            VisorText("ОЧЕРЕДЬ ОБОРОНЫ", style = VisorType.micro, color = VisorColors.TextPrimary)
            planet.orbitalDefenseBuildQueue.forEach { order ->
                VisorText(
                    "×${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
                    style = VisorType.micro,
                    color = VisorColors.VesperaAccent,
                )
            }
        }
    }
}

@Composable
fun PlanetActionContent(
    planet: Planet,
    faction: Faction,
    now: Long,
    lastBattleId: String?,
    accent: Color = VisorColors.AegisAccent,
    onOpenReplay: (String) -> Unit,
    /** Склад этой планеты: по нему списывается стоимость построек и заказов. */
    localResources: Resources = planet.resources,
    /** Быстрый переход в полноэкранный режим базы (`MapScale.BASE`). */
    onOpenBase: (() -> Unit)? = null,
    /** Открыть раздел «Флот и десант». */
    onOpenFleetTroops: (() -> Unit)? = null,
    /** Открыть переброску флота / доставку груза на эту планету с другой колонии. */
    onOpenTransfer: (() -> Unit)? = null,
    /** Быстрый переход в «ФЛОТ → ТРАНСПОРТ» с этой планетой в качестве цели. */
    onOpenCargoRun: (() -> Unit)? = null,
    /** Массовый ремонт всех повреждённых построек планеты со склада этой планеты. */
    onRepairAll: (() -> Unit)? = null,
    /** Точечный ремонт выбранного слота со склада этой планеты. */
    onRepairSlot: ((Int) -> Unit)? = null,
    /** Живая конфигурация баланса сервера. */
    balanceConfig: BalanceConfig = BalanceConfig.default(),
    /** Ближайший обнаруженный пиратский налёт на эту планету (если есть). */
    incomingRaid: ActiveRaid? = null,
    /** Лучший сканер империи: от него зависит ступень разведки налёта. */
    raidScannerLevel: Int = 0,
    /** Состояние дерева технологий для актуального расчёта добычи. */
    techTree: TechTreeState = TechTreeState(),
) {
    val damagedSlots = planet.slots.filter { it.damaged && it.type != null }
    val damagedCount = damagedSlots.size
    val orbitalDefenseLevel = planet.slots
        .filter { it.type == BuildingType.ORBITAL_DEFENSE }
        .sumOf { it.effectiveLevel }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorIcon(
            imageVector = VisorIcons.factionEmblem(faction),
            tint = accent,
            size = 15.dp,
        )
        VisorText(
            planet.name.uppercase(Locale.US),
            style = VisorType.label,
            color = VisorColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (damagedCount > 0) {
            VisorBadge(text = "! 50% · $damagedCount", color = VisorColors.ProgressAttack)
        } else {
            VisorBadge(text = "ИНФРА 100%", color = VisorColors.Gas)
        }
    }
    VisorText(
        "${planet.biome.displayName.uppercase(Locale.US)} · ORBIT ${planet.orbit} · HQ ${planet.hqLevel}" +
            if (orbitalDefenseLevel > 0) " · DEF $orbitalDefenseLevel" else "",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    if (incomingRaid != null && incomingRaid.arrivesAt > now) {
        val raidIntel = RaidIntel.report(incomingRaid, raidScannerLevel, now, planet.name)
        Column(
            Modifier
                .fillMaxWidth()
                .background(VisorColors.PirateRaid.copy(alpha = 0.12f), RoundedCornerShape(2.dp))
                .border(1.dp, VisorColors.PirateRaid.copy(alpha = 0.80f), RoundedCornerShape(2.dp))
                .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(VisorIcons.FactionPirates, tint = VisorColors.PirateRaid, size = 13.dp)
                VisorText(
                    "НАЛЁТ ПИРАТОВ · ${raidIntel.timingLabel}",
                    style = VisorType.micro,
                    color = VisorColors.PirateRaid,
                    modifier = Modifier.weight(1f),
                )
                VisorBadge(text = raidIntel.powerLabel, color = VisorColors.PirateRaid)
            }
            raidIntel.compositionLabel?.let { composition ->
                VisorText(
                    composition,
                    style = VisorType.micro,
                    color = VisorColors.PirateRaid,
                    maxLines = 2,
                )
            }
            VisorText(
                "Усильте гарнизон, орбитальную оборону или перебросьте флот до прибытия.",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 2,
            )
            raidIntel.upgradeHint?.let { hint ->
                VisorText(
                    hint,
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        }
    }
    if (damagedCount > 0) {
        val allRepairCost = CaptureDamage.repairAllCost(planet)
        val canRepairAll = localResources.covers(allRepairCost) && onRepairAll != null
        Column(
            Modifier
                .fillMaxWidth()
                .background(VisorColors.ProgressAttack.copy(alpha = 0.08f), RoundedCornerShape(2.dp))
                .border(1.dp, VisorColors.ProgressAttack.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(VisorIcons.AlertDamage, tint = VisorColors.ProgressAttack, size = 12.dp)
                VisorText(
                    "ПОВРЕЖДЕНО ПОСТРОЕК: $damagedCount (! 50% МОЩН.)",
                    style = VisorType.micro,
                    color = VisorColors.ProgressAttack,
                    modifier = Modifier.weight(1f),
                )
            }
            damagedSlots.forEach { slot ->
                val type = slot.type ?: return@forEach
                val slotCost = CaptureDamage.repairCostOf(slot)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(VisorIcons.buildingIcon(type), tint = VisorColors.ProgressAttack, size = 11.dp)
                    VisorText(
                        "${shortName(type)} L${slot.level}→${slot.effectiveLevel}",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (slotCost != null && onRepairSlot != null) {
                        VisorButton(
                            label = "РЕМ",
                            accent = VisorColors.VesperaSecondary,
                            enabled = localResources.covers(slotCost),
                            onClick = { onRepairSlot(slot.slotId) },
                            modifier = Modifier.width(42.dp).height(18.dp),
                        )
                    }
                }
            }
            VisorText(
                "Все разом: ${formatAmount(allRepairCost.metal)} M · ${formatAmount(allRepairCost.gas)} G · ${formatAmount(allRepairCost.crystals)} C",
                style = VisorType.micro,
                color = if (localResources.covers(allRepairCost)) VisorColors.TextPrimary else VisorColors.ProgressAttack,
                maxLines = 2,
            )
            if (onRepairAll != null) {
                VisorButton(
                    label = "РЕМОНТ ВСЕХ ($damagedCount)",
                    accent = VisorColors.VesperaSecondary,
                    enabled = canRepairAll,
                    onClick = onRepairAll,
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                )
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VisorText("СКЛАД ПЛАНЕТЫ И ДОБЫЧА", style = VisorType.micro, color = accent)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResourceReadout("MTL", localResources.metal, VisorColors.Metal)
            ResourceReadout("GAS", localResources.gas, VisorColors.Gas)
            ResourceReadout("CRY", localResources.crystals, VisorColors.Crystals)
        }
        val production = Economy.productionPerSecond(planet, faction, balanceConfig, techTree)
        VisorText(
            "PROD/s ${formatAmount(production.metal)} M · ${formatAmount(production.gas)} G · ${formatAmount(production.crystals)} C",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
    }
    if (onOpenBase != null) {
        VisorButton(
            label = "УПРАВЛЯТЬ / БАЗА",
            accent = accent,
            onClick = onOpenBase,
            modifier = Modifier.fillMaxWidth().height(28.dp),
        )
    }
    if (onOpenFleetTroops != null || onOpenTransfer != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (onOpenFleetTroops != null) {
                VisorButton(
                    label = "ФЛОТ И ДЕСАНТ",
                    accent = VisorColors.VesperaSecondary,
                    onClick = onOpenFleetTroops,
                    modifier = Modifier.weight(1f).height(24.dp),
                )
            }
            if (onOpenTransfer != null) {
                VisorButton(
                    label = "ПЕРЕБРОСКА / ГРУЗ",
                    accent = accent,
                    onClick = onOpenTransfer,
                    modifier = Modifier.weight(1f).height(24.dp),
                )
            }
        }
    }
    if (onOpenCargoRun != null) {
        VisorButton(
            label = "ДОСТАВИТЬ ГРУЗ",
            accent = VisorColors.Gas,
            onClick = onOpenCargoRun,
            modifier = Modifier.fillMaxWidth().height(26.dp),
        )
    }
    val fleetCount = planet.stationedFleet.values.sum()
    val garrisonCount = planet.garrison.values.sum()
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        VisorText("ФЛОТ НА ОРБИТЕ: $fleetCount · ГАРНИЗОН: $garrisonCount", style = VisorType.micro, color = accent)
        if (planet.stationedFleet.isNotEmpty()) {
            planet.stationedFleet.entries.filter { it.value > 0 }.forEach { (ship, count) ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.shipSilhouette(ship.hull),
                        tint = if (ship.hull == ShipClass.CARRIER) VisorColors.VoidCores else accent,
                        size = 12.dp,
                    )
                    VisorText("${ship.hull.displayName} (${ship.tier.name}): $count", style = VisorType.micro, color = VisorColors.TextPrimary)
                }
            }
        } else {
            VisorText("На орбите нет кораблей — стройте в Верфи (SHIPYARD)", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
        }
        val activeGarrison = planet.garrison.filterValues { it > 0 }
        if (activeGarrison.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            VisorText("ДЕСАНТ В ГАРНИЗОНЕ", style = VisorType.micro, color = VisorColors.TextDim)
            activeGarrison.forEach { (troop, count) ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.troopIcon(troop),
                        tint = VisorColors.Gas,
                        size = 11.dp,
                    )
                    VisorText("${troop.displayName}: $count", style = VisorType.micro, color = VisorColors.TextPrimary)
                }
            }
        } else {
            VisorText("Гарнизон пуст — наймите десант в казармах", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
        }
        if (planet.shipBuildQueue.isNotEmpty() || planet.troopBuildQueue.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            VisorText("ПРОИЗВОДСТВО", style = VisorType.micro, color = VisorColors.TextPrimary)
            planet.shipBuildQueue.forEach { order ->
                VisorText(
                    "${order.shipType.hull.displayName} ${order.shipType.tier.name} × ${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
                    style = VisorType.micro,
                    color = VisorColors.VesperaAccent,
                )
            }
            planet.troopBuildQueue.forEach { order ->
                VisorText(
                    "${order.troopType.displayName} × ${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
                    style = VisorType.micro,
                    color = VisorColors.VesperaAccent,
                )
            }
        }
    }
    if (lastBattleId != null) {
        Spacer(Modifier.height(4.dp))
        VisorButton(
            label = "LAST BATTLE · RESULT",
            accent = VisorColors.ProgressDefender,
            onClick = { onOpenReplay(lastBattleId) },
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )
    }
    val lightCtx = LocalContext.current
    Spacer(Modifier.height(4.dp))
    VisorText("СВЕТ (БЫСТРЫЙ)", style = VisorType.micro, color = VisorColors.TextDim)
    Spacer(Modifier.height(2.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PlanetLightSettings.Preset.entries.forEach { p ->
            val selected = PlanetLightSettings.preset == p
            VisorButton(
                label = p.name,
                accent = if (selected) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                onClick = { PlanetLightSettings.savePreset(lightCtx, p) },
                modifier = Modifier.weight(1f).height(20.dp),
            )
        }
    }
}

@Composable
fun RemotePlanetActionContent(
    state: GameState,
    originPlanet: Planet,
    originOptions: List<Planet> = listOf(originPlanet),
    targetPlanet: Planet,
    accent: Color,
    twoColumns: Boolean = false,
    // Общий план «Флот и десант» по планетам-источникам: id планеты -> десант.
    troopPlans: Map<String, Map<TroopType, Int>> = emptyMap(),
    onTroopPlanChange: (String, Map<TroopType, Int>) -> Unit = { _, _ -> },
    // Выбранный флагман по планетам-источникам: id планеты -> авианосец.
    // Выбор общий с разделом «Флот и десант», поэтому это один и тот же корабль.
    flagships: Map<String, ShipType> = emptyMap(),
    onFlagshipChange: (String, ShipType) -> Unit = { _, _ -> },
    onLaunchMission: (Planet, MissionType, Map<ShipType, Int>, Map<TroopType, Int>, Resources) -> Unit,
    onClose: () -> Unit,
) {
    val owner = targetPlanet.ownerId?.let { state.playerById(it) }
    val isOwnTarget = targetPlanet.ownerId == state.player.id
    val minCaptureHq = state.balanceConfig.capture.minimumHqLevel
    // Протекторат ограничивает игрока, а не цель: пока HQ игрока ниже порога,
    // PvP-атаки недоступны. NPC-планеты и свои планеты не блокируются.
    val ownHq = state.planets.filter { it.ownerId == state.player.id }.maxOfOrNull { it.hqLevel } ?: 0
    val underProtectorate = owner != null && !isOwnTarget && ownHq < minCaptureHq

    // При переброске на свою планету исключаем саму цель из источников вылета.
    val selectableOrigins = if (isOwnTarget) {
        originOptions.filter { it.id != targetPlanet.id }.ifEmpty { originOptions }
    } else {
        originOptions
    }
    // Храним только id выбранного источника (без списка Planet в ключе remember),
    // иначе 500мс-опрос состояния каждый раз сбрасывал выбор обратно на первую планету.
    var selectedOriginId by remember(targetPlanet.id, originPlanet.id) {
        mutableStateOf(
            FleetLoadout.resolveOrigin(
                originOptions = originOptions,
                selectedOriginId = originPlanet.id,
                fallbackOrigin = originPlanet,
                excludePlanetId = if (isOwnTarget) targetPlanet.id else null,
            ).id,
        )
    }
    val selectedOrigin = FleetLoadout.resolveOrigin(
        originOptions = originOptions,
        selectedOriginId = selectedOriginId,
        fallbackOrigin = originPlanet,
        excludePlanetId = if (isOwnTarget) targetPlanet.id else null,
    )

    val fromSys = state.system(selectedOrigin.systemId)
    val toSys = state.system(targetPlanet.systemId)
    val distance = if (fromSys != null && toSys != null) {
        Economy.distanceUnits(
            from = fromSys,
            originCoords = state.planetLocalCoords(selectedOrigin),
            to = toSys,
            targetCoords = state.planetLocalCoords(targetPlanet),
        )
    } else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS

    var selectedShips by remember(targetPlanet.id) { mutableStateOf<Map<ShipType, Int>>(emptyMap()) }
    var selectedTroops by remember(targetPlanet.id) { mutableStateOf<Map<TroopType, Int>>(emptyMap()) }
    var cargoMetal by remember(targetPlanet.id) { mutableStateOf(0.0) }
    var cargoGas by remember(targetPlanet.id) { mutableStateOf(0.0) }
    var cargoCrystal by remember(targetPlanet.id) { mutableStateOf(0.0) }

    fun applyOriginDraft(origin: Planet) {
        val draft = FleetLoadout.draftForOrigin(
            origin = origin,
            savedTroopPlan = troopPlans[origin.id].orEmpty(),
            savedFlagship = flagships[origin.id],
            includeFlagship = !isOwnTarget,
        )
        selectedShips = draft.selectedShips
        selectedTroops = draft.selectedTroops
        cargoMetal = draft.cargo.metal
        cargoGas = draft.cargo.gas
        cargoCrystal = draft.cargo.crystals
        if (draft.flagship != null && draft.flagship != flagships[origin.id]) {
            onFlagshipChange(origin.id, draft.flagship)
        }
    }

    // Правка десанта здесь сразу уходит в общий план: при следующем
    // открытии окна состав подставится сам, и им же пользуется раздел
    // «Флот и десант».
    val updateTroops: (Map<TroopType, Int>) -> Unit = { next ->
        val normalized = FleetLoadout.planForMission(
            ships = selectedShips,
            garrison = selectedOrigin.garrison,
            planned = next,
        )
        selectedTroops = normalized
        onTroopPlanChange(selectedOrigin.id, normalized)
    }

    // При открытии и смене планеты-источника сбрасываем хвосты прежней планеты,
    // подтягиваем живой флот/десант выбранного источника и его флагман.
    LaunchedEffect(targetPlanet.id, selectedOrigin.id) {
        applyOriginDraft(selectedOrigin)
    }

    // Корабли или гарнизон изменились (потери, возврат флота): подрезаем выбранный
    // флот и десант по живому состоянию выбранной планеты-источника.
    val availableShips = selectedOrigin.stationedFleet.filterValues { it > 0 }
    LaunchedEffect(selectedOrigin.id, availableShips) {
        val clampedShips = selectedShips.mapNotNull { (ship, count) ->
            val max = availableShips[ship] ?: 0
            val next = count.coerceAtMost(max)
            if (next > 0) ship to next else null
        }.toMap()
        if (clampedShips != selectedShips) {
            selectedShips = clampedShips
        }
    }
    LaunchedEffect(selectedOrigin.id, selectedOrigin.garrison, selectedShips) {
        if (selectedTroops.isNotEmpty()) {
            val normalized = FleetLoadout.planForMission(
                ships = selectedShips,
                garrison = selectedOrigin.garrison,
                planned = selectedTroops,
            )
            if (normalized != selectedTroops) selectedTroops = normalized
        }
    }

    // Флагман: авианосец на орбите выбранной планеты. Выбор нормализуется по
    // живому флоту: если выбранный корабль погиб или ушёл с орбиты, план
    // переезжает на старший доступный авианосец, а не на несуществующий.
    val flagship = FleetLoadout.resolveFlagship(availableShips, flagships[selectedOrigin.id])
    LaunchedEffect(selectedOrigin.id, flagship) {
        if (flagship != null && flagship != flagships[selectedOrigin.id]) {
            onFlagshipChange(selectedOrigin.id, flagship)
        }
    }
    val selectedFleet = selectedShips.filterValues { it > 0 }
    val combatAvailable = FleetLoadout.combatShips(availableShips)
    val transportAvailable = FleetLoadout.transportShips(availableShips)
    val combatSelectedFleet = FleetLoadout.combatShips(selectedFleet)
    val transportSelectedFleet = FleetLoadout.transportShips(selectedFleet)
    val samePlanetBlocked = isOwnTarget && selectedOrigin.id == targetPlanet.id
    val canLaunch = !samePlanetBlocked && availableShips.isNotEmpty() && selectedFleet.isNotEmpty()
    // Бой начинается только с флагманом: авианосец обязателен и держит тыл боевого строя.
    val hasFlagship = MissionRules.hasFlagship(combatSelectedFleet)
    val isInterSystem = selectedOrigin.systemId != targetPlanet.systemId
    val hasSelectedTroops = selectedTroops.values.any { it > 0 }
    val needsCarrierForColonize = isInterSystem || hasSelectedTroops
    val hasColonizeHull = selectedFleet.keys.any { it.hull == ShipClass.CARRIER || it.hull == ShipClass.CARGO }

    val fleetPower = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.damage * count }
    val cargoCapacity = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.cargoCapacity * count }
    val troopCapacity = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count }
    LaunchedEffect(selectedOrigin.id, cargoCapacity, selectedOrigin.resources) {
        val clamped = FleetLoadout.clampCargo(
            requested = Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
            available = selectedOrigin.resources,
            capacity = cargoCapacity,
        )
        if (clamped.metal != cargoMetal) cargoMetal = clamped.metal
        if (clamped.gas != cargoGas) cargoGas = clamped.gas
        if (clamped.crystals != cargoCrystal) cargoCrystal = clamped.crystals
    }
    val eta = if (selectedFleet.isNotEmpty()) Economy.travelSeconds(distance, selectedFleet, state.player.faction, state.balanceConfig, state.techTree) * 1000L else 0L
    val spyEta = if (selectedFleet.isNotEmpty()) Economy.anomalyTravelSeconds(distance, selectedFleet, state.player.faction, state.balanceConfig, state.techTree) * 1000L else 0L
    val cargoSelected = cargoMetal + cargoGas + cargoCrystal
    val cargoFree = (cargoCapacity - cargoSelected).coerceAtLeast(0.0)

    val leftSection: @Composable ColumnScope.() -> Unit = {
        VisorText(targetPlanet.name.uppercase(Locale.US), style = VisorType.label, color = VisorColors.TextPrimary)
        VisorText(
            "${targetPlanet.biome.displayName.uppercase(Locale.US)} · ORBIT ${targetPlanet.orbit} · HQ ${targetPlanet.hqLevel}",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
        VisorText(
            "ВЛАДЕЛЕЦ: ${owner?.nickname ?: "NPC / НЕЙТРАЛ"}",
            style = VisorType.micro,
            color = if (underProtectorate) VisorColors.VesperaSecondary else VisorColors.TextDim,
        )
        if (underProtectorate) {
            VisorText("ЗАЩИТА НОВИЧКА: PVP-АТАКИ ДО HQ $minCaptureHq, РАЗВЕДКА ДОСТУПНА", style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
        }
        if (Economy.revealsFleetComposition(selectedOrigin.scannerLevel)) {
            val garrison = targetPlanet.garrison.filterValues { it > 0 }
            VisorText(
                "СКАН ГАРНИЗОНА: ${if (garrison.isEmpty()) "НЕТ" else garrison.entries.joinToString(" · ") { "${it.key.displayName} ${it.value}" }}",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
        } else {
            VisorText("СКАН ГАРНИЗОНА: СКРЫТ (СКАНЕР УР.1)", style = VisorType.micro, color = VisorColors.TextDim)
        }
        if (Economy.revealsAnomalyDetails(selectedOrigin.scannerLevel)) {
            VisorText(
                "СКАН РЕСУРСОВ ЦЕЛИ: ${formatAmount(targetPlanet.resources.metal)} MTL · ${formatAmount(targetPlanet.resources.gas)} GAS · ${formatAmount(targetPlanet.resources.crystals)} CRY",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
        } else {
            VisorText("СКАН РЕСУРСОВ ЦЕЛИ: ??? (СКАНЕР УР.2)", style = VisorType.micro, color = VisorColors.TextDim)
        }
        VisorText(
            "РАДИУС ОБНАРУЖЕНИЯ: ${formatAmount(Economy.scanRadiusUnits(selectedOrigin.scannerLevel, state.balanceConfig, state.techTree))} ЕД.",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
        val spyReport = state.spyReports[targetPlanet.id]
        if (spyReport != null) {
            val ageMinutes = spyReport.ageMs(state.serverTimestamp) / 60_000L
            VisorText(
                "РАЗВЕДКА: HQ ${spyReport.hqLevel} · ГАРНИЗОН ${spyReport.garrison.values.sum()} · ФЛОТ ${spyReport.stationedFleet.values.sum()} · РЕСУРСЫ ${formatAmount(spyReport.resources.metal)}/${formatAmount(spyReport.resources.gas)}/${formatAmount(spyReport.resources.crystals)} · АКТУАЛЬНОСТЬ ${ageMinutes} МИН",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 3,
            )
        } else {
            VisorText("РАЗВЕДКА: НЕТ ДАННЫХ — ОТПРАВЬТЕ РАЗВЕДКУ", style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

        if (selectableOrigins.size > 1) {
            VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.label, color = accent)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                selectableOrigins.forEach { origin ->
                    val selected = origin.id == selectedOrigin.id
                    VisorButton(
                        label = "${shortLabel(origin.name, 12)} · ${FleetLoadout.combatShips(origin.stationedFleet).values.sum()}",
                        accent = if (selected) accent else VisorColors.TextDim,
                        onClick = {
                            if (origin.id != selectedOriginId) {
                                selectedOriginId = origin.id
                                applyOriginDraft(origin)
                            }
                        },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
            }
        }
        VisorText("БОЕВОЙ СТРОЙ", style = VisorType.label, color = accent)
        if (availableShips.isEmpty()) {
            VisorText("НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}", style = VisorType.micro, color = VisorColors.ProgressAttack)
        } else {
            val flagshipCandidates = FleetLoadout.flagshipCandidates(combatAvailable)
            if (flagshipCandidates.isEmpty()) {
                VisorText(
                    "НЕТ ФЛАГМАНА · ДЛЯ ШТУРМА И ДЕСАНТА НУЖЕН АВИАНОСЕЦ",
                    style = VisorType.micro,
                    color = VisorColors.ProgressAttack,
                    maxLines = 2,
                )
            } else {
                VisorText(
                    "ФЛАГМАН: ${flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН"} · ВХОДИТ В СОСТАВ",
                    style = VisorType.micro,
                    color = VisorColors.VoidCores,
                    maxLines = 2,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    flagshipCandidates.forEach { ship ->
                        val selected = ship == flagship
                        VisorButton(
                            label = "${ship.hull.displayName} ${ship.tier.name}",
                            accent = if (selected) VisorColors.VoidCores else VisorColors.TextDim,
                            onClick = {
                                onFlagshipChange(selectedOrigin.id, ship)
                                if ((selectedShips[ship] ?: 0) < 1) {
                                    selectedShips = selectedShips.toMutableMap().apply { put(ship, 1) }
                                }
                            },
                            modifier = Modifier.weight(1f).height(22.dp),
                        )
                    }
                }
            }
            if (combatAvailable.isEmpty()) {
                VisorText("НЕТ БОЕВЫХ КОРАБЛЕЙ НА ОРБИТЕ", style = VisorType.micro, color = VisorColors.TextDim)
            } else {
                combatAvailable.forEach { (ship, maxCount) ->
                    FleetShipSelectorRow(
                        ship = ship,
                        selectedCount = selectedShips[ship] ?: 0,
                        maxCount = maxCount,
                        isFlagship = ship == flagship,
                        accent = accent,
                        subtitle = null,
                        onUpdateCount = { next ->
                            selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                        },
                    )
                }
            }
            if (transportAvailable.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                VisorText("СНАБЖЕНИЕ / ТРАНСПОРТ", style = VisorType.label, color = VisorColors.VesperaSecondary)
                VisorText(
                    "ГРУЗЫ MTL/GAS/CRY И СНАБЖЕНИЕ КОЛОНИЙ · НЕ ВХОДИТ В БОЕВОЙ СТРОЙ АТАКИ",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
                transportAvailable.forEach { (ship, maxCount) ->
                    FleetShipSelectorRow(
                        ship = ship,
                        selectedCount = selectedShips[ship] ?: 0,
                        maxCount = maxCount,
                        isFlagship = false,
                        accent = VisorColors.VesperaSecondary,
                        subtitle = "ТРЮМ ${formatAmount(ship.stats.cargoCapacity)} · SPD ${formatAmount(ship.stats.speed)}",
                        onUpdateCount = { next ->
                            selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                        },
                    )
                }
            }
        }
    }

    val rightSetupSection: @Composable ColumnScope.() -> Unit = {
        VisorText("УДАРНАЯ МОЩЬ: ${formatAmount(fleetPower)}", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText("ТРЮМ: ${formatAmount(cargoCapacity)} · ДЕСАНТ (АВИАНОСЕЦ): ${formatAmount(troopCapacity)}", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText("ВРЕМЯ ПОЛЁТА: ${formatDuration(eta)} · РАЗВЕДКА: ${formatDuration(spyEta)}", style = VisorType.micro, color = VisorColors.TextDim)
        if (targetPlanet.ownerId != state.player.id && combatSelectedFleet.isNotEmpty() && selectedTroops.isEmpty()) {
            VisorText("БЕЗ ДЕСАНТА: ОРБИТА БУДЕТ ЗАЧИЩЕНА, НО ПЛАНЕТА НЕ ЗАХВАЧЕНА", style = VisorType.micro, color = VisorColors.ProgressAttack, maxLines = 2)
        }
        if (selectedOrigin.garrison.values.any { it > 0 } && troopCapacity <= 0.0) {
            VisorText("ДЕСАНТ ПЕРЕВОЗИТ ТОЛЬКО АВИАНОСЕЦ (ТРАНСПОРТ ТОЛЬКО ДЛЯ ГРУЗОВ)", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
        }
        if (combatSelectedFleet.isNotEmpty() && !hasFlagship) {
            VisorText("ДЛЯ БОЯ НУЖЕН ФЛАГМАН-АВИАНОСЕЦ", style = VisorType.micro, color = VisorColors.ProgressAttack, maxLines = 2)
        }

        if (troopCapacity > 0) {
            VisorText("ДЕСАНТ", style = VisorType.label, color = accent)
            if (troopPlans[selectedOrigin.id].orEmpty().values.any { it > 0 }) {
                VisorText(
                    "ЕСТЬ ПЛАН ИЗ РАЗДЕЛА «ФЛОТ И ДЕСАНТ»",
                    style = VisorType.micro,
                    color = accent,
                    maxLines = 2,
                )
            }
            val capacityUnits = troopCapacity.toInt()
            val usedWeight = selectedTroops.entries.sumOf { (troop, count) ->
                MissionRules.troopWeight(troop) * count
            }
            VisorText(
                "ВМЕСТИМОСТЬ: $usedWeight / $capacityUnits · ШАГ ±${DropStepper.STEP}",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
            VisorSegmentedBar(
                fraction = if (capacityUnits > 0) usedWeight.toFloat() / capacityUnits.toFloat() else 0f,
                fillColor = if (usedWeight <= capacityUnits) VisorColors.Gas else VisorColors.ProgressAttack,
                segments = 10,
                height = 5.dp,
            )
            TroopType.entries.forEach { troop ->
                val sel = selectedTroops[troop] ?: 0
                val availableTroops = selectedOrigin.garrison[troop] ?: 0
                val weight = MissionRules.troopWeight(troop)
                val usedByOthers = (usedWeight - sel * weight).coerceAtLeast(0)
                val maxCount = DropStepper.maxCount(troop, availableTroops, usedByOthers, capacityUnits)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "${troop.displayName}: $sel / $maxCount",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VisorButton(label = "-${DropStepper.STEP}", accent = accent, enabled = sel > 0, onClick = {
                            updateTroops(selectedTroops + (troop to DropStepper.decrease(sel)))
                        }, modifier = Modifier.width(32.dp).height(22.dp))
                        VisorButton(label = "+${DropStepper.STEP}", accent = accent, enabled = sel < maxCount, onClick = {
                            updateTroops(
                                selectedTroops + (troop to DropStepper.increase(
                                    troop = troop,
                                    count = sel,
                                    available = availableTroops,
                                    usedWeight = usedWeight,
                                    capacity = capacityUnits,
                                )),
                            )
                        }, modifier = Modifier.width(32.dp).height(22.dp))
                        VisorButton(label = "MAX", accent = accent, enabled = sel < maxCount, onClick = {
                            updateTroops(selectedTroops + (troop to maxCount))
                        }, modifier = Modifier.width(38.dp).height(22.dp))
                    }
                }
            }
        }

        VisorText("ГРУЗ (MTL/GAS/CRY)", style = VisorType.label, color = accent)
        PlanetStock(selectedOrigin.resources, accent)
        VisorText(
            "В ТРЮМЕ: ${formatAmount(cargoSelected)} / ${formatAmount(cargoCapacity)} · СВОБОДНО ${formatAmount(cargoFree)}",
            style = VisorType.micro,
            color = if (cargoFree <= 0.0 && cargoCapacity > 0) VisorColors.VesperaSecondary else VisorColors.TextDim,
        )
        VisorSegmentedBar(
            fraction = if (cargoCapacity > 0.0) (cargoSelected / cargoCapacity).toFloat() else 0f,
            fillColor = VisorColors.VesperaSecondary,
            segments = 10,
            height = 5.dp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VisorText("MTL: ${formatAmount(cargoMetal)}", style = VisorType.micro, color = VisorColors.Metal)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VisorButton(label = "-", accent = accent, enabled = cargoMetal > 0, onClick = { cargoMetal = (cargoMetal - 100.0).coerceAtLeast(0.0) }, modifier = Modifier.width(26.dp).height(22.dp))
                VisorButton(label = "+", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.metal > cargoMetal, onClick = {
                    cargoMetal = minOf(cargoMetal + 100.0, cargoMetal + cargoFree, selectedOrigin.resources.metal)
                }, modifier = Modifier.width(26.dp).height(22.dp))
                VisorButton(label = "MAX", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.metal > cargoMetal, onClick = {
                    cargoMetal = minOf(selectedOrigin.resources.metal, cargoMetal + cargoFree)
                }, modifier = Modifier.width(38.dp).height(22.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VisorText("GAS: ${formatAmount(cargoGas)}", style = VisorType.micro, color = VisorColors.Gas)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VisorButton(label = "-", accent = accent, enabled = cargoGas > 0, onClick = { cargoGas = (cargoGas - 100.0).coerceAtLeast(0.0) }, modifier = Modifier.width(26.dp).height(22.dp))
                VisorButton(label = "+", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.gas > cargoGas, onClick = {
                    cargoGas = minOf(cargoGas + 100.0, cargoGas + cargoFree, selectedOrigin.resources.gas)
                }, modifier = Modifier.width(26.dp).height(22.dp))
                VisorButton(label = "MAX", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.gas > cargoGas, onClick = {
                    cargoGas = minOf(selectedOrigin.resources.gas, cargoGas + cargoFree)
                }, modifier = Modifier.width(38.dp).height(22.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VisorText("CRY: ${formatAmount(cargoCrystal)}", style = VisorType.micro, color = VisorColors.Crystals)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VisorButton(label = "-", accent = accent, enabled = cargoCrystal > 0, onClick = { cargoCrystal = (cargoCrystal - 50.0).coerceAtLeast(0.0) }, modifier = Modifier.width(26.dp).height(22.dp))
                VisorButton(label = "+", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.crystals > cargoCrystal, onClick = {
                    cargoCrystal = minOf(cargoCrystal + 50.0, cargoCrystal + cargoFree, selectedOrigin.resources.crystals)
                }, modifier = Modifier.width(26.dp).height(22.dp))
                VisorButton(label = "MAX", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.crystals > cargoCrystal, onClick = {
                    cargoCrystal = minOf(selectedOrigin.resources.crystals, cargoCrystal + cargoFree)
                }, modifier = Modifier.width(38.dp).height(22.dp))
            }
        }

        // Тот же прогноз, что и в «ФЛОТ → ТРАНСПОРТ»: перелёт, разгрузка и возврат.
        val transportTimings = FleetLoadout.transportRunTimings(
            state = state,
            originPlanetId = selectedOrigin.id,
            targetPlanetId = targetPlanet.id,
            ships = selectedFleet,
        )
        if (transportTimings != null) {
            VisorText("ТРАНСПОРТ", style = VisorType.label, color = VisorColors.Gas)
            VisorText(
                transportTimingLine(transportTimings),
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
            VisorText(
                transportCycleLine(transportTimings, state.timeScale),
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 2,
            )
        }
    }

    val launchBarSection: @Composable ColumnScope.() -> Unit = {
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        val hint = when {
            samePlanetBlocked -> "ЗАБЛОКИРОВАНО: НУЖНА ДРУГАЯ КОЛОНИЯ-ИСТОЧНИК ДЛЯ ПЕРЕБРОСКИ"
            availableShips.isEmpty() -> "ЗАБЛОКИРОВАНО: НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}"
            !canLaunch -> "ЗАБЛОКИРОВАНО: ВЫБЕРИТЕ ХОТЯ БЫ ОДИН КОРАБЛЬ ДЛЯ МИССИИ"
            !isOwnTarget && underProtectorate -> "АТАКА ЗАБЛОКИРОВАНА: ВАШ HQ < $minCaptureHq"
            !isOwnTarget && combatSelectedFleet.isEmpty() && transportSelectedFleet.isNotEmpty() ->
                "ТРАНСПОРТ ОТДЕЛЁН В БЛОК СНАБЖЕНИЯ: ДЛЯ АТАКИ НУЖЕН БОЕВОЙ СТРОЙ С АВИАНОСЦЕМ"
            !isOwnTarget && !hasFlagship -> "АТАКА ЗАБЛОКИРОВАНА: НУЖЕН АВИАНОСЕЦ-ФЛАГМАН"
            targetPlanet.ownerId == null && needsCarrierForColonize && !hasFlagship ->
                "ДЛЯ МЕЖСИСТЕМНОЙ КОЛОНИЗАЦИИ И ДЕСАНТА НУЖЕН АВИАНОСЕЦ"
            else -> null
        }
        if (hint != null) {
            VisorText(hint, style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!isOwnTarget) {
                VisorButton(
                    label = "РАЗВЕДКА (SPY)",
                    accent = accent,
                    enabled = canLaunch,
                    onClick = { onLaunchMission(selectedOrigin, MissionType.SPY, selectedFleet, emptyMap(), Resources()) },
                    modifier = Modifier.weight(1f).height(26.dp),
                )
            }
            VisorButton(
                label = "ТРАНСПОРТ",
                accent = accent,
                enabled = canLaunch,
                onClick = { onLaunchMission(selectedOrigin, MissionType.TRANSPORT, selectedFleet, emptyMap(), Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal)) },
                modifier = Modifier.weight(1f).height(26.dp),
            )
        }
        if (!isOwnTarget) {
            VisorButton(
                label = if (underProtectorate) "АТАКА (НУЖЕН HQ $minCaptureHq)" else "ОТПРАВИТЬ ФЛОТ (АТАКА)",
                accent = VisorColors.ProgressAttack,
                enabled = !samePlanetBlocked && combatSelectedFleet.isNotEmpty() && !underProtectorate && hasFlagship,
                onClick = { onLaunchMission(selectedOrigin, MissionType.ATTACK, combatSelectedFleet, selectedTroops, Resources()) },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
        }
        if (isOwnTarget) {
            VisorButton(
                label = "ПЕРЕБРОСКА (DEPLOY)",
                accent = accent,
                enabled = canLaunch,
                onClick = { onLaunchMission(selectedOrigin, MissionType.DEPLOY, selectedFleet, selectedTroops, Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal)) },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
        }
        if (targetPlanet.ownerId == null) {
            VisorButton(
                label = "КОЛОНИЗАЦИЯ",
                accent = accent,
                enabled = canLaunch && hasColonizeHull && (!needsCarrierForColonize || hasFlagship),
                onClick = { onLaunchMission(selectedOrigin, MissionType.COLONIZE, selectedFleet, selectedTroops, Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal)) },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
        }
    }

    if (twoColumns) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = leftSection,
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = rightSetupSection,
                )
                launchBarSection()
            }
        }
    } else {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                leftSection()
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                rightSetupSection()
            }
            launchBarSection()
        }
    }
}

@Composable
fun AnomalyActionContent(
    state: GameState,
    originPlanet: Planet,
    originOptions: List<Planet> = listOf(originPlanet),
    anomaly: SpaceAnomaly,
    now: Long,
    accent: Color,
    flagships: Map<String, ShipType> = emptyMap(),
    onFlagshipChange: (String, ShipType) -> Unit = { _, _ -> },
    onRaid: (Planet, Map<ShipType, Int>) -> Unit,
    onClose: () -> Unit,
) {
    val peaceful = anomaly.isPeaceful
    // Храним только id планеты-источника, чтобы 500мс-обновление GameState не
    // сбрасывало выбор второй и последующих колоний обратно на стартовую планету.
    // Для мирного сигнала сразу подбираем ближайшую нашу планету (включая другие
    // системы) со свободным разведчиком или транспортом, без требования авианосца.
    var selectedOriginId by remember(anomaly.id, originPlanet.id) {
        val initial = if (peaceful) {
            FleetLoadout.resolvePeacefulAnomalyOrigin(state, originOptions, originPlanet, anomaly)
        } else {
            FleetLoadout.resolveOrigin(originOptions, originPlanet.id, originPlanet)
        }
        mutableStateOf(initial.id)
    }
    val selectedOrigin = FleetLoadout.resolveOrigin(originOptions, selectedOriginId, originPlanet)
    var selectedShips by remember(anomaly.id) { mutableStateOf<Map<ShipType, Int>>(emptyMap()) }

    fun applyOriginDraft(origin: Planet) {
        if (peaceful) {
            selectedShips = FleetLoadout.draftForPeacefulAnomaly(origin, anomaly.requiredShipClasses).selectedShips
        } else {
            val draft = FleetLoadout.draftForOrigin(
                origin = origin,
                savedFlagship = flagships[origin.id],
                includeFlagship = true,
            )
            selectedShips = FleetLoadout.combatShips(draft.selectedShips)
            if (draft.flagship != null && draft.flagship != flagships[origin.id]) {
                onFlagshipChange(origin.id, draft.flagship)
            }
        }
    }

    LaunchedEffect(anomaly.id, selectedOrigin.id) {
        applyOriginDraft(selectedOrigin)
    }

    val availableShips = selectedOrigin.stationedFleet.filterValues { it > 0 }
    val displayShips = if (peaceful) availableShips else FleetLoadout.combatShips(availableShips)
    LaunchedEffect(selectedOrigin.id, displayShips) {
        val clamped = selectedShips.mapNotNull { (ship, count) ->
            val max = displayShips[ship] ?: 0
            val next = count.coerceAtMost(max)
            if (next > 0) ship to next else null
        }.toMap()
        if (clamped != selectedShips) selectedShips = clamped
    }

    val flagship = if (peaceful) null else FleetLoadout.resolveFlagship(displayShips, flagships[selectedOrigin.id])
    LaunchedEffect(selectedOrigin.id, flagship, peaceful) {
        if (!peaceful && flagship != null && flagship != flagships[selectedOrigin.id]) {
            onFlagshipChange(selectedOrigin.id, flagship)
        }
    }

    val selectedFleet = selectedShips.filterValues { it > 0 }
    val canLaunch = displayShips.isNotEmpty() && selectedFleet.isNotEmpty()
    val hasCombatShip = selectedFleet.keys.any { it.hull != ShipClass.CARGO }
    val hasFlagship = MissionRules.hasFlagship(selectedFleet)
    val missingRequired = anomaly.requiredShipClasses.isNotEmpty() &&
        anomaly.requiredShipClasses.any { req -> selectedFleet.none { it.key.hull == req && it.value > 0 } }
    val fromSys = state.system(selectedOrigin.systemId)
    val toSys = state.system(anomaly.systemId)
    val distance = if (fromSys != null && toSys != null) {
        Economy.distanceUnits(
            from = fromSys,
            originCoords = state.planetLocalCoords(selectedOrigin),
            to = toSys,
            targetCoords = state.anomalyLocalCoords(anomaly),
        )
    } else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS

    val assignedMission = state.fleets.firstOrNull { it.targetAnomalyId == anomaly.id }
    val activeMission = assignedMission?.takeIf { it.status == com.voidalliances.core.model.MissionStatus.IN_TRANSIT }
    val bodyScroll = rememberScrollState()
    val orbitMs = state.balanceConfig.missions.anomalyOrbitMs
    val travelMs = if (selectedFleet.isEmpty()) 0L else Economy.anomalyTravelSeconds(distance, selectedFleet, state.player.faction, state.balanceConfig, state.techTree) * 1000L

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Закреплённая шапка окна сигнала: при прокрутке заголовок не уезжает
        // на верхнюю кромку карточки и не обрезается.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = if (peaceful) VisorIcons.BuildingScanner else VisorIcons.FactionPirates,
                    tint = if (peaceful) VisorColors.KryosAccent else VisorColors.PirateRaid,
                    size = 14.dp,
                )
                VisorText(anomaly.type.displayName.uppercase(Locale.US), style = VisorType.label, color = VisorColors.VesperaAccent)
            }
            VisorText(
                "ИСТЕКАЕТ: ${formatDuration(anomaly.expiresAt - now)} · ${if (peaceful) "МИРНЫЙ СИГНАЛ" else "РИСК ${anomaly.riskLevel} · ЭТАПОВ ${anomaly.stages}"}",
                style = VisorType.micro,
                color = if (peaceful) VisorColors.KryosAccent else VisorColors.TextDim,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(bodyScroll),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (originOptions.size > 1) {
                VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.label, color = accent)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    originOptions.forEach { origin ->
                        val originShipCount = if (peaceful) {
                            origin.stationedFleet.values.sum()
                        } else {
                            FleetLoadout.combatShips(origin.stationedFleet).values.sum()
                        }
                        VisorButton(
                            label = "${shortLabel(origin.name, 12)} · $originShipCount",
                            accent = if (origin.id == selectedOrigin.id) accent else VisorColors.TextDim,
                            onClick = {
                                if (origin.id != selectedOriginId) {
                                    selectedOriginId = origin.id
                                    applyOriginDraft(origin)
                                }
                            },
                            modifier = Modifier.weight(1f).height(22.dp),
                        )
                    }
                }
            }
            PlanetStock(selectedOrigin.resources, accent)
            VisorText(
                if (travelMs > 0L) "ПОЛЁТ ${formatDuration(travelMs)} + ОРБИТА ${formatDuration(orbitMs)}"
                else "ОРБИТАЛЬНАЯ ПРОЦЕДУРА: ${formatDuration(orbitMs)}",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
            if (assignedMission != null) {
                VisorText(
                    "СТАТУС МИССИИ: ${when (assignedMission.status) {
                        com.voidalliances.core.model.MissionStatus.IN_TRANSIT -> "В ПУТИ"
                        com.voidalliances.core.model.MissionStatus.ARRIVED -> "НА ОРБИТЕ"
                        com.voidalliances.core.model.MissionStatus.RETURNING -> "ВОЗВРАТ"
                        else -> assignedMission.status.name
                    }}",
                    style = VisorType.micro,
                    color = VisorColors.VesperaAccent,
                )
            } else {
                VisorText("СТАТУС МИССИИ: НЕ НАЗНАЧЕНА", style = VisorType.micro, color = VisorColors.TextDim)
            }
            if (anomaly.requiredShipClasses.isNotEmpty()) {
                VisorText("ТРЕБУЮТСЯ КОРАБЛИ: ${anomaly.requiredShipClasses.joinToString(", ") { it.displayName }}", style = VisorType.micro, color = VisorColors.VesperaAccent, maxLines = 2)
            }
            val scannerLevel = selectedOrigin.scannerLevel
            if (peaceful) {
                VisorText("МИРНЫЙ СИГНАЛ: ОХРАНЫ НЕТ", style = VisorType.micro, color = VisorColors.KryosAccent)
            } else {
                VisorText("ОХРАНА (${anomaly.guardFaction.name}): ${anomaly.guardFleet.values.sum()} КОР.", style = VisorType.micro, color = VisorColors.ProgressAttack)
                if (Economy.revealsFleetComposition(scannerLevel)) {
                    VisorText(
                        "СОСТАВ ОХРАНЫ: ${anomaly.guardFleet.entries.joinToString(" · ") { "${it.key.hull.displayName} ${it.value}" }}",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 2,
                    )
                } else {
                    VisorText("СОСТАВ ОХРАНЫ: СКРЫТ (СКАНЕР УР.1)", style = VisorType.micro, color = VisorColors.TextDim)
                }
            }
            if (Economy.revealsAnomalyDetails(scannerLevel)) {
                VisorText(
                    "НАГРАДА: ${formatAmount(anomaly.rewardResources.metal)} MTL · ${formatAmount(anomaly.rewardResources.gas)} GAS · ${formatAmount(anomaly.rewardResources.crystals)} CRY · ${anomaly.guaranteedVoidCores} VC",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                )
            } else {
                VisorText("НАГРАДА: ??? (СКАНЕР УР.2 ДЛЯ ТОЧНЫХ ДАННЫХ)", style = VisorType.micro, color = VisorColors.TextDim)
            }
            VisorText(
                "РАДИУС ОБНАРУЖЕНИЯ: ${formatAmount(selectedOrigin.detectionRadius)} ЕД.",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
            if (peaceful) {
                VisorText("СБОР / ИССЛЕДОВАНИЕ: авианосец не требуется, достаточно разведчика или транспорта", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            if (activeMission != null) {
                VisorText(
                    "ФЛОТ В ПУТИ: ${formatDuration(activeMission.arrivalTime - now)}",
                    style = VisorType.label,
                    color = VisorColors.VesperaAccent,
                )
            }
            if (displayShips.isNotEmpty()) {
                if (peaceful) {
                    VisorText(
                        "ЛЁГКИЙ НАРЯД: АВИАНОСЕЦ НЕ ТРЕБУЕТСЯ · РАЗВЕДЧИК ИЛИ ТРАНСПОРТ",
                        style = VisorType.micro,
                        color = VisorColors.KryosAccent,
                        maxLines = 2,
                    )
                } else {
                    val flagshipCandidates = FleetLoadout.flagshipCandidates(displayShips)
                    if (flagshipCandidates.isEmpty()) {
                        VisorText(
                            "НЕТ ФЛАГМАНА · НУЖЕН АВИАНОСЕЦ НА ОРБИТЕ",
                            style = VisorType.micro,
                            color = VisorColors.ProgressAttack,
                            maxLines = 2,
                        )
                    } else {
                        VisorText(
                            "ФЛАГМАН: ${flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН"} · ВХОДИТ В СОСТАВ",
                            style = VisorType.micro,
                            color = VisorColors.VoidCores,
                            maxLines = 2,
                        )
                        if (flagshipCandidates.size > 1) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                flagshipCandidates.forEach { ship ->
                                    val selected = ship == flagship
                                    VisorButton(
                                        label = "${ship.hull.displayName} ${ship.tier.name}",
                                        accent = if (selected) VisorColors.VoidCores else VisorColors.TextDim,
                                        onClick = {
                                            onFlagshipChange(selectedOrigin.id, ship)
                                            if ((selectedShips[ship] ?: 0) < 1) {
                                                selectedShips = selectedShips + (ship to 1)
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(22.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                displayShips.forEach { (ship, maxCount) ->
                    FleetShipSelectorRow(
                        ship = ship,
                        selectedCount = selectedShips[ship] ?: 0,
                        maxCount = maxCount,
                        isFlagship = ship == flagship,
                        accent = accent,
                        subtitle = "HP ${formatAmount(ship.stats.hp)} · DMG ${formatAmount(ship.stats.damage)} · SPD ${formatAmount(ship.stats.speed)}",
                        onUpdateCount = { next ->
                            selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                        },
                    )
                }
                VisorButton(
                    label = "МИНИМАЛЬНЫЙ НАРЯД",
                    accent = accent,
                    enabled = displayShips.isNotEmpty(),
                    onClick = {
                        val first = if (peaceful) {
                            FleetLoadout.preferredPeacefulAnomalyShip(availableShips, anomaly.requiredShipClasses)
                                ?: displayShips.keys.first()
                        } else {
                            flagship ?: displayShips.keys.first()
                        }
                        selectedShips = mapOf(first to 1)
                    },
                    modifier = Modifier.fillMaxWidth().height(22.dp),
                )
            } else {
                VisorText("НЕТ СВОБОДНОГО ФЛОТА НА ${selectedOrigin.name.uppercase(Locale.US)}", style = VisorType.micro, color = VisorColors.ProgressAttack)
            }
        }

        // Закреплённый низ: причина блокировки и кнопка запуска вылета.
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        val anomalyHint = when {
            displayShips.isEmpty() -> "ЗАБЛОКИРОВАНО: НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}"
            !canLaunch -> "ЗАБЛОКИРОВАНО: ВЫБЕРИТЕ ХОТЯ БЫ ОДИН КОРАБЛЬ"
            missingRequired -> "ЗАБЛОКИРОВАНО: НУЖНЫ ${anomaly.requiredShipClasses.joinToString(", ") { it.displayName }}"
            !peaceful && !hasFlagship -> "ЗАБЛОКИРОВАНО: НУЖЕН АВИАНОСЕЦ-ФЛАГМАН В СОСТАВЕ"
            !peaceful && !hasCombatShip -> "ЗАБЛОКИРОВАНО: НУЖЕН БОЕВОЙ КОРАБЛЬ"
            else -> null
        }
        if (anomalyHint != null) {
            VisorText(anomalyHint, style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
        }
        VisorButton(
            label = if (peaceful) "СБОР / ИССЛЕДОВАНИЕ" else "БОЕВОЙ ВЫЛЕТ (PvE)",
            accent = if (peaceful) VisorColors.KryosAccent else accent,
            enabled = canLaunch && !missingRequired && (peaceful || (hasFlagship && hasCombatShip)),
            onClick = { onRaid(selectedOrigin, selectedFleet) },
            modifier = Modifier.fillMaxWidth().height(26.dp),
        )
    }
}

@Composable
private fun FleetShipSelectorRow(
    ship: ShipType,
    selectedCount: Int,
    maxCount: Int,
    isFlagship: Boolean,
    accent: Color,
    subtitle: String?,
    onUpdateCount: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (isFlagship) {
                    Modifier
                        .background(VisorColors.VoidCores.copy(alpha = 0.08f), RoundedCornerShape(2.dp))
                        .border(1.dp, VisorColors.VoidCores.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                } else {
                    Modifier
                },
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorBadge(text = shipRoleBadge(ship.hull), color = if (isFlagship) VisorColors.VoidCores else accent)
                if (isFlagship) {
                    VisorBadge(text = "★ ФЛАГМАН", color = VisorColors.VoidCores)
                }
            }
            VisorText(
                "${ship.hull.displayName} (${ship.tier.name}): $selectedCount / $maxCount",
                style = VisorType.micro,
                color = if (isFlagship) VisorColors.TextPrimary else VisorColors.TextDim,
            )
            if (subtitle != null) {
                VisorText(subtitle, style = VisorType.micro, color = VisorColors.TextDim)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "-",
                accent = accent,
                enabled = selectedCount > 0,
                onClick = { onUpdateCount((selectedCount - 1).coerceAtLeast(0)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "+",
                accent = accent,
                enabled = selectedCount < maxCount,
                onClick = { onUpdateCount((selectedCount + 1).coerceAtMost(maxCount)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "MAX",
                accent = accent,
                enabled = selectedCount < maxCount,
                onClick = { onUpdateCount(maxCount) },
                modifier = Modifier.width(38.dp).height(22.dp),
            )
        }
    }
}

fun shortName(type: BuildingType): String = when (type) {
    BuildingType.HQ -> "HQ"
    BuildingType.METAL_MINE -> "MINE"
    BuildingType.GAS_EXTRACTOR -> "GAS"
    BuildingType.CRYSTAL_SYNTHESIZER -> "CRYST"
    BuildingType.STORAGE -> "STORE"
    BuildingType.SHIPYARD -> "YARD"
    BuildingType.BARRACKS -> "BAR"
    BuildingType.SCANNER -> "SCAN"
    BuildingType.TECH_LAB -> "LAB"
    BuildingType.TRADE_HUB -> "TRADE"
    BuildingType.ORBITAL_DEFENSE -> "DEF"
}

/**
 * Компактная тактическая карточка для 3D-фокуса на летящем или патрулирующем миссионном флоте.
 */
@Composable
fun MissionFocusContent(
    state: GameState,
    mission: FleetMission,
    now: Long,
    accent: Color,
    onRecall: () -> Unit,
    onBoost: () -> Unit,
    onReturnToSystem: () -> Unit,
) {
    val originName = state.planet(mission.originPlanetId)?.name?.uppercase(Locale.US) ?: mission.originPlanetId
    val targetName = mission.targetName?.uppercase(Locale.US)
        ?: mission.targetPlanetId?.let { state.planet(it)?.name?.uppercase(Locale.US) }
        ?: mission.targetAnomalyId?.let { state.anomaly(it)?.type?.displayName?.uppercase(Locale.US) }
        ?: "ЦЕЛЬ"
    val isArrived = mission.status == MissionStatus.ARRIVED
    val isReturning = mission.status == MissionStatus.RETURNING
    val statusBadge = when {
        isArrived -> "НА ОРБИТЕ"
        isReturning -> "ВОЗВРАТ"
        else -> mission.missionType.name
    }
    // Свой и союзный флот (включая ТРАНСПОРТ MK1) всегда в спокойной окраске:
    // тревожный красный — только у врагов и пиратов.
    val hostileMission = state.isHostileOwner(mission.ownerId)
    val friendlyMissionColor = when {
        mission.ownerId == state.player.id -> accent
        state.isFriendlyOwner(mission.ownerId) -> VisorColors.RivalAccent
        else -> VisorColors.TextPrimary
    }
    val statusColor = when {
        hostileMission -> VisorColors.ProgressAttack
        isArrived -> VisorColors.AegisAccent
        isReturning -> accent
        mission.targetAnomalyId != null -> VisorColors.VesperaAccent
        else -> friendlyMissionColor
    }
    val remainingMs = if (isArrived) {
        mission.orbitRemainingSeconds(now) * 1000L
    } else {
        (mission.arrivalTime - now).coerceAtLeast(0L)
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorBadge(text = statusBadge, color = statusColor)
        VisorText(
            if (isReturning) "$targetName → $originName" else "$originName → $targetName",
            style = VisorType.label,
            color = VisorColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
    VisorText(
        if (isArrived) "Орбитальная процедура: ${formatDuration(remainingMs)}"
        else "Время в пути: ${formatDuration(remainingMs)}",
        style = VisorType.micro,
        color = statusColor,
    )

    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VisorText("СОСТАВ ФЛОТА", style = VisorType.micro, color = accent)
        mission.ships.entries.filter { it.value > 0 }.forEach { (ship, count) ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.shipSilhouette(ship.hull),
                    tint = if (ship.hull == ShipClass.CARRIER) VisorColors.VoidCores else accent,
                    size = 12.dp,
                )
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorText("×$count", style = VisorType.micro, color = accent)
            }
        }
        val totalTroops = mission.troops.values.sum()
        if (totalTroops > 0) {
            VisorText(
                "ДЕСАНТ: " + mission.troops.entries.filter { it.value > 0 }
                    .joinToString(" · ") { "${it.key.displayName} ${it.value}" },
                style = VisorType.micro,
                color = VisorColors.Gas,
                maxLines = 2,
            )
        }
        if (mission.cargo.totalUnits > 0.0) {
            VisorText(
                "ГРУЗ: ${formatAmount(mission.cargo.metal)} M · ${formatAmount(mission.cargo.gas)} G · ${formatAmount(mission.cargo.crystals)} C",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (isArrived) {
            VisorButton(
                label = "ФОРСАЖ",
                accent = VisorColors.AegisAccent,
                onClick = onBoost,
                modifier = Modifier.weight(1f).height(26.dp),
            )
        } else if (!isReturning) {
            VisorButton(
                label = "ВЕРНУТЬ",
                accent = VisorColors.ProgressAttack,
                onClick = onRecall,
                modifier = Modifier.weight(1f).height(26.dp),
            )
        }
        VisorButton(
            label = "ОБЗОР СИСТЕМЫ",
            accent = accent,
            onClick = onReturnToSystem,
            modifier = Modifier.weight(1f).height(26.dp),
        )
    }
}

/**
 * Компактная карточка стоящего на орбитальном патруле флота/авианосца у планеты.
 */
@Composable
fun StationedFleetFocusContent(
    planet: Planet,
    systemName: String,
    flagship: ShipType?,
    accent: Color,
    onOpenFleetTroops: () -> Unit,
    onOpenPlanet: () -> Unit,
    onReturnToSystem: () -> Unit,
    /** Личное имя конкретного флагмана по его `flagshipId` (см. [FlagshipNames]). */
    flagshipName: String = "",
    /** Переименование выбранного флагмана на орбите (null-имя отсекает сервер). */
    onRenameFlagship: (String) -> Unit = {},
    /** Апгрейд MK1 → MK2 → MK3 на планете остановки. */
    onUpgradeFlagship: () -> Unit = {},
) {
    var renaming by remember(planet.id, flagship?.id) { mutableStateOf(false) }
    var draft by remember(flagshipName) { mutableStateOf(flagshipName) }
    val activeShips = FleetLoadout.combatShips(planet.stationedFleet)
    val totalShips = activeShips.values.sum()
    val hasCarrier = activeShips.keys.any { it.hull == ShipClass.CARRIER }
    val troopCap = activeShips.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count }
    val cargoCap = activeShips.entries.sumOf { (ship, count) -> ship.stats.cargoCapacity * count }
    val garrisonCount = planet.garrison.values.sum()

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorIcon(
            imageVector = if (hasCarrier) VisorIcons.ShipCarrier else VisorIcons.ShipFighter,
            tint = if (hasCarrier) VisorColors.VoidCores else accent,
            size = 14.dp,
        )
        VisorText(
            planet.name.uppercase(Locale.US),
            style = VisorType.label,
            color = VisorColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        VisorBadge(
            text = if (hasCarrier) "★ АВИАНОСЕЦ" else "ПАТРУЛЬ",
            color = if (hasCarrier) VisorColors.VoidCores else accent,
        )
    }
    VisorText(
        "СИСТЕМА ${systemName.uppercase(Locale.US)} · ОРБИТАЛЬНЫЙ ПАТРУЛЬ · $totalShips КОР.",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    if (flagship != null) {
        VisorText(
            "ФЛАГМАН: ${flagship.hull.displayName.uppercase(Locale.US)} ${flagship.tier.name} · " +
                "ИМЯ: ${flagshipName.ifBlank { FlagshipNames.DEFAULT }.uppercase(Locale.US)}",
            style = VisorType.micro,
            color = VisorColors.VoidCores,
            maxLines = 2,
        )
        // Апгрейд тира прямо с орбитальной карточки: цена — разница тиров и
        // списание со склада этой же планеты остановки.
        val nextTier = FlagshipUpgrade.nextTier(flagship.tier)
        val upgradeCost = nextTier?.let { FlagshipUpgrade.cost(flagship, it) }
        if (nextTier != null && upgradeCost != null) {
            val affordable = planet.resources.covers(upgradeCost)
            VisorText(
                "УЛУЧШЕНИЕ ДО ${nextTier.name}: MTL ${upgradeCost.metal.toLong()} · " +
                    "GAS ${upgradeCost.gas.toLong()} · CRY ${upgradeCost.crystals.toLong()}",
                style = VisorType.micro,
                color = if (affordable) VisorColors.TextSecondary else VisorColors.Warning,
                maxLines = 2,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorSecondaryButton(
                    label = if (renaming) "ОТМЕНА" else "НАЗВАТЬ",
                    accent = accent,
                    onClick = {
                        renaming = !renaming
                        if (!renaming) draft = flagshipName
                    },
                    modifier = Modifier.weight(1f),
                )
                VisorSecondaryButton(
                    label = "УЛУЧШИТЬ ДО ${nextTier.name}",
                    accent = VisorColors.VoidCores,
                    enabled = affordable,
                    onClick = onUpgradeFlagship,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!affordable) {
                VisorText(
                    "НЕ ХВАТАЕТ РЕСУРСОВ НА СКЛАДЕ ${planet.name.uppercase(Locale.US)}",
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    maxLines = 2,
                )
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorSecondaryButton(
                    label = if (renaming) "ОТМЕНА" else "НАЗВАТЬ",
                    accent = accent,
                    onClick = {
                        renaming = !renaming
                        if (!renaming) draft = flagshipName
                    },
                    modifier = Modifier.weight(1f),
                )
                VisorText(
                    "МАКС. ТИР (MK3)",
                    style = VisorType.micro,
                    color = VisorColors.VoidCores,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (renaming) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it.take(24) },
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .background(VisorColors.Void, RoundedCornerShape(2.dp))
                        .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                        .padding(horizontal = 7.dp, vertical = 6.dp),
                    decorationBox = { inner ->
                        if (draft.isBlank()) {
                            VisorText("ИМЯ ФЛАГМАНА", style = VisorType.micro, color = VisorColors.TextDim)
                        }
                        inner()
                    },
                )
                VisorPrimaryButton(
                    label = "СОХРАНИТЬ",
                    accent = accent,
                    enabled = FlagshipNames.normalize(draft) != null,
                    onClick = {
                        onRenameFlagship(draft)
                        renaming = false
                    },
                )
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VisorText("ЭСКАДРА НА ОРБИТЕ", style = VisorType.micro, color = accent)
        activeShips.forEach { (ship, count) ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.shipSilhouette(ship.hull),
                    tint = if (ship.hull == ShipClass.CARRIER) VisorColors.VoidCores else accent,
                    size = 12.dp,
                )
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorText("×$count", style = VisorType.micro, color = accent)
            }
        }
        VisorText(
            "ДЕСАНТНЫХ МЕСТ: ${formatAmount(troopCap)} · ТРЮМ: ${formatAmount(cargoCap)} · КАЗАРМА: $garrisonCount",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorButton(
            label = "ФЛОТ И ДЕСАНТ",
            accent = VisorColors.VesperaSecondary,
            onClick = onOpenFleetTroops,
            modifier = Modifier.weight(1f).height(26.dp),
        )
        VisorButton(
            label = "ПЛАНЕТА",
            accent = accent,
            onClick = onOpenPlanet,
            modifier = Modifier.weight(1f).height(26.dp),
        )
    }
    VisorButton(
        label = "ОБЗОР СИСТЕМЫ",
        accent = accent,
        onClick = onReturnToSystem,
        modifier = Modifier.fillMaxWidth().height(24.dp),
    )
}
