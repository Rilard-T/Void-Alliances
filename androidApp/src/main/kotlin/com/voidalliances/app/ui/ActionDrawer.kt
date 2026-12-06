package com.voidalliances.app.ui

import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.voidalliances.app.render.PlanetLightSettings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(animationSpec = tween(220), initialOffsetX = { it }) + fadeIn(tween(180)),
        exit = slideOutHorizontally(animationSpec = tween(180), targetOffsetX = { it }) + fadeOut(tween(140)),
        modifier = modifier,
    ) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.97f,
            chamfer = 10.dp,
            consumeClicks = true,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .widthIn(min = 260.dp, max = 640.dp)
                .fillMaxHeight(),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorButton(
                        label = "[ X ]",
                        accent = VisorColors.TextDim,
                        onClick = onClose,
                        modifier = Modifier.width(56.dp).height(22.dp),
                    )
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
    /** Сбрасывает прошлую ошибку верфи при смене вкладки MK1/MK2/MK3 или выборе корабля. */
    onClearError: () -> Unit = {},
    /** Склад этой планеты: стоимость строительства списывается только отсюда. */
    localResources: Resources = planet.resources,
) {
    VisorText(
        if (slot.isOrbitalSlot) "ORBITAL SLOT" else "SLOT ${"%02d".format(slot.slotId)}",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    VisorText(
        slot.type?.displayName?.uppercase(Locale.US)
            ?: if (slot.isOrbitalSlot) "ORBITAL DEFENSE SITE" else "EMPTY SITE",
        style = VisorType.label,
        color = VisorColors.TextPrimary,
    )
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
        VisorText("Уровень: ${slot.level}", style = VisorType.body, color = VisorColors.TextPrimary)
        val targetLevel = slot.level + 1
        val blockedByHq = slot.type != BuildingType.HQ && targetLevel > planet.hqLevel
        val cost = Economy.upgradeCost(slot.type, slot.level)
        val techLabLevel = planet.slots.filter { it.type == BuildingType.TECH_LAB }.maxOfOrNull { it.level } ?: 0
        val seconds = Economy.upgradeDurationSeconds(slot.type, slot.level, planet.hqLevel, techLabLevel)
        // Явный эффект здания: что даёт текущий уровень и какой будет прирост.
        val effect = BuildingEffects.describe(
            type = slot.type,
            level = slot.level,
            hqLevel = planet.hqLevel,
            techLabLevel = techLabLevel,
            tradeHubLevel = planet.slots
                .filter { it.type == BuildingType.TRADE_HUB }
                .sumOf { it.level }
                .coerceAtLeast(slot.level),
        )
        VisorText(effect.description, style = VisorType.micro, color = VisorColors.TextDim)
        VisorText("Сейчас: ${effect.current}", style = VisorType.micro, color = accent)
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
            label = if (targetLevel > BuildingType.MAX_BUILDING_LEVEL) "MAX LEVEL" else "UPGRADE · LVL $targetLevel",
            accent = accent,
            enabled = !blockedByHq && hasRes && targetLevel <= BuildingType.MAX_BUILDING_LEVEL,
            onClick = { onStartUpgrade(slot.type) },
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )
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
                                onClearError()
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
                    VisorText(
                        "${hull.displayName.uppercase(Locale.US)} ${selectedTier.name}",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                    )
                    VisorButton(
                        label = when {
                            maxYardLevel < reqYardLevel -> "YARD L$reqYardLevel"
                            techLabLevel < reqLabLevel -> "LAB L$reqLabLevel"
                            else -> "СТРОИТЬ"
                        },
                        accent = accent,
                        enabled = tierUnlocked && canAfford,
                        onClick = {
                            // Выбор доступного корабля снимает прошлую ошибку верфи.
                            onClearError()
                            onBuildShip(shipType)
                        },
                        modifier = Modifier.width(84.dp).height(20.dp),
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
                VisorText(
                    when (hull) {
                        ShipClass.INTERCEPTOR -> "ПЕРЕХВАТ"
                        ShipClass.FIGHTER -> "УДАР"
                        ShipClass.BOMBER -> "УДАР ПО КРУПНЫМ"
                        ShipClass.CARRIER -> "НОСИТЕЛЬ / ФЛАГМАН"
                        ShipClass.CARGO -> "ТРАНСПОРТ"
                    } + " · HP ${formatAmount(shipType.stats.hp)} · DMG ${formatAmount(shipType.stats.damage)} · SPD ${formatAmount(shipType.stats.speed)} · TR ${formatAmount(shipType.stats.troopCapacity)}",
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
                    VisorText(
                        troop.displayName.uppercase(Locale.US),
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                    )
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
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText("ОРБИТАЛЬНАЯ ОБОРОНА // ТУРЕЛИ", style = VisorType.label, color = accent)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1, 5, 10).forEach { count ->
                val cost = Economy.orbitalDefenseCost(slot.level, count)
                val buildSec = Economy.orbitalDefenseBuildSeconds(slot.level, count)
                val canAfford = localResources.covers(cost)
                VisorButton(
                    label = "+$count",
                    accent = accent,
                    enabled = canAfford,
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
) {
    VisorText(planet.name.uppercase(Locale.US), style = VisorType.label, color = VisorColors.TextPrimary)
    VisorText("ORBIT ${planet.orbit} · HQ ${planet.hqLevel}", style = VisorType.micro, color = VisorColors.TextDim)
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    PlanetStock(localResources, accent)
    VisorText(
        "НА ПЛАНЕТЕ: ${formatAmount(planet.resources.metal)} M · ${formatAmount(planet.resources.gas)} G · ${formatAmount(planet.resources.crystals)} C",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    val production = Economy.productionPerSecond(planet, faction)
    VisorText(
        "PROD/s ${formatAmount(production.metal)} / ${formatAmount(production.gas)} / ${formatAmount(production.crystals)}",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    val fleetCount = planet.stationedFleet.values.sum()
    val garrisonCount = planet.garrison.values.sum()
    VisorText("FLEET $fleetCount · GARRISON $garrisonCount", style = VisorType.micro, color = VisorColors.TextDim)
    if (planet.stationedFleet.isNotEmpty()) {
        planet.stationedFleet.entries.forEach { (ship, count) ->
            VisorText("· ${ship.hull.displayName} (${ship.tier.name}): $count", style = VisorType.micro, color = VisorColors.TextPrimary)
        }
    } else {
        VisorText("Стройте корабли в слоте Верфи (SHIPYARD)", style = VisorType.micro, color = VisorColors.TextDim)
    }
    if (planet.shipBuildQueue.isNotEmpty() || planet.troopBuildQueue.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        VisorText("ПРОИЗВОДСТВО", style = VisorType.micro, color = VisorColors.TextPrimary)
        planet.shipBuildQueue.forEach { order ->
            VisorText(
                "${order.shipType.id} × ${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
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
    // Протекторат ограничивает игрока, а не цель: пока HQ игрока ниже порога,
    // PvP-атаки недоступны. NPC-планеты и свои планеты не блокируются.
    val ownHq = state.planets.filter { it.ownerId == state.player.id }.maxOfOrNull { it.hqLevel } ?: 0
    val underProtectorate = owner != null && targetPlanet.ownerId != state.player.id && ownHq < 3

    var selectedOrigin by remember(originPlanet.id, originOptions) {
        mutableStateOf(originOptions.firstOrNull { it.id == originPlanet.id } ?: originOptions.firstOrNull() ?: originPlanet)
    }

    val fromSys = state.system(selectedOrigin.systemId)
    val toSys = state.system(targetPlanet.systemId)
    val distance = if (fromSys != null && toSys != null) {
        Economy.distanceUnits(fromSys, selectedOrigin.orbit, toSys, targetPlanet.orbit)
    } else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS

    var selectedShips by remember { mutableStateOf<Map<ShipType, Int>>(emptyMap()) }
    var selectedTroops by remember { mutableStateOf<Map<TroopType, Int>>(emptyMap()) }
    var cargoMetal by remember { mutableStateOf(0.0) }
    var cargoGas by remember { mutableStateOf(0.0) }
    var cargoCrystal by remember { mutableStateOf(0.0) }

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

    // План из раздела «Флот и десант» применяется при открытии отправки:
    // десант подрезается по живому гарнизону и вместимости кораблей на
    // орбите, поэтому улететь больше, чем есть и чем влезает, нельзя.
    LaunchedEffect(selectedOrigin.id) {
        val availableShips = selectedOrigin.stationedFleet.filterValues { it > 0 }
        val plan = FleetLoadout.planForMission(
            ships = availableShips,
            garrison = selectedOrigin.garrison,
            planned = troopPlans[selectedOrigin.id].orEmpty(),
        )
        selectedShips = if (plan.isEmpty()) emptyMap() else availableShips
        selectedTroops = plan
        cargoMetal = 0.0
        cargoGas = 0.0
        cargoCrystal = 0.0
    }

    // Корабли или гарнизон изменились (потери, возврат флота): уже
    // выбранный десант подрезается по живому состоянию, без выхода за
    // пределы вместимости и склада.
    LaunchedEffect(selectedOrigin, selectedShips) {
        if (selectedTroops.isNotEmpty()) {
            val normalized = FleetLoadout.planForMission(
                ships = selectedShips,
                garrison = selectedOrigin.garrison,
                planned = selectedTroops,
            )
            if (normalized != selectedTroops) selectedTroops = normalized
        }
    }

    val availableShips = selectedOrigin.stationedFleet.filterValues { it > 0 }
    // Флагман: авианосец на орбите выбранной планеты. Выбор нормализуется по
    // живому флоту: если выбранный корабль погиб или ушёл с орбиты, план
    // переезжает на старший доступный авианосец, а не на несуществующий.
    val flagship = FleetLoadout.resolveFlagship(availableShips, flagships[selectedOrigin.id])
    LaunchedEffect(selectedOrigin.id, availableShips.keys) {
        if (flagship != null && flagship != flagships[selectedOrigin.id]) {
            onFlagshipChange(selectedOrigin.id, flagship)
            // Флагман обязателен для боя: он входит в состав, но не больше,
            // чем стоит на орбите.
            if ((selectedShips[flagship] ?: 0) < 1) {
                selectedShips = selectedShips.toMutableMap().apply { put(flagship, 1) }
            }
        }
    }
    val selectedFleet = selectedShips.filterValues { it > 0 }
    val canLaunch = availableShips.isNotEmpty() && selectedFleet.isNotEmpty()
    // Бой начинается только с флагманом: авианосец обязателен.
    val hasFlagship = MissionRules.hasFlagship(selectedFleet)

    val fleetPower = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.damage * count }
    val cargoCapacity = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.cargoCapacity * count }
    val troopCapacity = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count }
    val eta = if (selectedFleet.isNotEmpty()) Economy.travelSeconds(distance, selectedFleet, state.player.faction) * 1000L else 0L
    val spyEta = if (selectedFleet.isNotEmpty()) Economy.anomalyTravelSeconds(distance, selectedFleet, state.player.faction) * 1000L else 0L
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
            VisorText("ЗАЩИТА НОВИЧКА: PVP-АТАКИ ДО HQ 3, РАЗВЕДКА ДОСТУПНА", style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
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
            "РАДИУС ОБНАРУЖЕНИЯ: ${formatAmount(selectedOrigin.detectionRadius)} ЕД.",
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

        if (originOptions.size > 1) {
            VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.label, color = accent)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                originOptions.forEach { origin ->
                    val selected = origin.id == selectedOrigin.id
                    VisorButton(
                        label = "${shortLabel(origin.name, 12)} · ${origin.stationedFleet.values.sum()}",
                        accent = if (selected) accent else VisorColors.TextDim,
                        onClick = { selectedOrigin = origin },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
            }
        }
        VisorText("FLEET COMPOSER", style = VisorType.label, color = accent)
        if (availableShips.isEmpty()) {
            VisorText("НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}", style = VisorType.micro, color = VisorColors.ProgressAttack)
        } else {
            val flagshipCandidates = FleetLoadout.flagshipCandidates(availableShips)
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
            availableShips.forEach { (ship, maxCount) ->
                val sel = selectedShips[ship] ?: 0
                val isFlagship = ship == flagship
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
                            "${ship.hull.displayName} (${ship.tier.name}): $sel / $maxCount",
                            style = VisorType.micro,
                            color = if (isFlagship) VisorColors.TextPrimary else VisorColors.TextDim,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VisorButton(label = "-", accent = accent, enabled = sel > 0, onClick = {
                            selectedShips = selectedShips.toMutableMap().apply { put(ship, (sel - 1).coerceAtLeast(0)) }
                        }, modifier = Modifier.width(24.dp).height(20.dp))
                        VisorButton(label = "+", accent = accent, enabled = sel < maxCount, onClick = {
                            selectedShips = selectedShips.toMutableMap().apply { put(ship, sel + 1) }
                        }, modifier = Modifier.width(24.dp).height(20.dp))
                        VisorButton(label = "MAX", accent = accent, enabled = sel < maxCount, onClick = {
                            selectedShips = selectedShips.toMutableMap().apply { put(ship, maxCount) }
                        }, modifier = Modifier.width(36.dp).height(20.dp))
                    }
                }
            }
        }
    }

    val rightSetupSection: @Composable ColumnScope.() -> Unit = {
        VisorText("УДАРНАЯ МОЩЬ: ${formatAmount(fleetPower)}", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText("ТРЮМ: ${formatAmount(cargoCapacity)} · ДЕСАНТ: ${formatAmount(troopCapacity)}", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText("ВРЕМЯ ПОЛЁТА: ${formatDuration(eta)} · РАЗВЕДКА: ${formatDuration(spyEta)}", style = VisorType.micro, color = VisorColors.TextDim)
        if (targetPlanet.ownerId != state.player.id && selectedFleet.isNotEmpty() && selectedTroops.isEmpty()) {
            VisorText("БЕЗ ДЕСАНТА: ОРБИТА БУДЕТ ЗАЧИЩЕНА, НО ПЛАНЕТА НЕ ЗАХВАЧЕНА", style = VisorType.micro, color = VisorColors.ProgressAttack, maxLines = 2)
        }
        if (selectedFleet.isNotEmpty() && !hasFlagship) {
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
                        }, modifier = Modifier.width(32.dp).height(20.dp))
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
                        }, modifier = Modifier.width(32.dp).height(20.dp))
                        VisorButton(label = "MAX", accent = accent, enabled = sel < maxCount, onClick = {
                            updateTroops(selectedTroops + (troop to maxCount))
                        }, modifier = Modifier.width(36.dp).height(20.dp))
                    }
                }
            }
        }

        VisorText("ГРУЗ (MTL/GAS/CRY)", style = VisorType.label, color = accent)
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
                VisorButton(label = "-", accent = accent, enabled = cargoMetal > 0, onClick = { cargoMetal = (cargoMetal - 100.0).coerceAtLeast(0.0) }, modifier = Modifier.width(24.dp).height(20.dp))
                VisorButton(label = "+", accent = accent, enabled = cargoFree >= 1.0 && selectedOrigin.resources.metal > cargoMetal, onClick = {
                    cargoMetal = minOf(cargoMetal + 100.0, cargoMetal + cargoFree, selectedOrigin.resources.metal)
                }, modifier = Modifier.width(24.dp).height(20.dp))
                VisorButton(label = "MAX", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.metal > cargoMetal, onClick = {
                    cargoMetal = minOf(selectedOrigin.resources.metal, cargoMetal + cargoFree)
                }, modifier = Modifier.width(36.dp).height(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VisorText("GAS: ${formatAmount(cargoGas)}", style = VisorType.micro, color = VisorColors.Gas)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VisorButton(label = "-", accent = accent, enabled = cargoGas > 0, onClick = { cargoGas = (cargoGas - 100.0).coerceAtLeast(0.0) }, modifier = Modifier.width(24.dp).height(20.dp))
                VisorButton(label = "+", accent = accent, enabled = cargoFree >= 1.0 && selectedOrigin.resources.gas > cargoGas, onClick = {
                    cargoGas = minOf(cargoGas + 100.0, cargoGas + cargoFree, selectedOrigin.resources.gas)
                }, modifier = Modifier.width(24.dp).height(20.dp))
                VisorButton(label = "MAX", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.gas > cargoGas, onClick = {
                    cargoGas = minOf(selectedOrigin.resources.gas, cargoGas + cargoFree)
                }, modifier = Modifier.width(36.dp).height(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VisorText("CRY: ${formatAmount(cargoCrystal)}", style = VisorType.micro, color = VisorColors.Crystals)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VisorButton(label = "-", accent = accent, enabled = cargoCrystal > 0, onClick = { cargoCrystal = (cargoCrystal - 50.0).coerceAtLeast(0.0) }, modifier = Modifier.width(24.dp).height(20.dp))
                VisorButton(label = "+", accent = accent, enabled = cargoFree >= 1.0 && selectedOrigin.resources.crystals > cargoCrystal, onClick = {
                    cargoCrystal = minOf(cargoCrystal + 50.0, cargoCrystal + cargoFree, selectedOrigin.resources.crystals)
                }, modifier = Modifier.width(24.dp).height(20.dp))
                VisorButton(label = "MAX", accent = accent, enabled = cargoFree > 0.0 && selectedOrigin.resources.crystals > cargoCrystal, onClick = {
                    cargoCrystal = minOf(selectedOrigin.resources.crystals, cargoCrystal + cargoFree)
                }, modifier = Modifier.width(36.dp).height(20.dp))
            }
        }
    }

    val launchBarSection: @Composable ColumnScope.() -> Unit = {
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        val hint = when {
            availableShips.isEmpty() -> "ЗАБЛОКИРОВАНО: НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}"
            !canLaunch -> "ЗАБЛОКИРОВАНО: ВЫБЕРИТЕ ХОТЯ БЫ ОДИН КОРАБЛЬ ДЛЯ МИССИИ"
            underProtectorate -> "АТАКА ЗАБЛОКИРОВАНА: ВАШ HQ < 3"
            !hasFlagship -> "АТАКА ЗАБЛОКИРОВАНА: НУЖЕН АВИАНОСЕЦ-ФЛАГМАН"
            else -> null
        }
        if (hint != null) {
            VisorText(hint, style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "РАЗВЕДКА (SPY)",
                accent = accent,
                enabled = canLaunch,
                onClick = { onLaunchMission(selectedOrigin, MissionType.SPY, selectedFleet, selectedTroops, Resources()) },
                modifier = Modifier.weight(1f).height(26.dp),
            )
            VisorButton(
                label = "ТРАНСПОРТ",
                accent = accent,
                enabled = canLaunch,
                onClick = { onLaunchMission(selectedOrigin, MissionType.TRANSPORT, selectedFleet, selectedTroops, Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal)) },
                modifier = Modifier.weight(1f).height(26.dp),
            )
        }
        VisorButton(
            label = if (underProtectorate) "АТАКА (НУЖЕН HQ 3)" else "ОТПРАВИТЬ ФЛОТ (АТАКА)",
            accent = VisorColors.ProgressAttack,
            enabled = canLaunch && !underProtectorate && hasFlagship,
            onClick = { onLaunchMission(selectedOrigin, MissionType.ATTACK, selectedFleet, selectedTroops, Resources()) },
            modifier = Modifier.fillMaxWidth().height(26.dp),
        )
        if (targetPlanet.ownerId == state.player.id) {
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
                enabled = canLaunch,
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
    onRaid: (Planet, Map<ShipType, Int>) -> Unit,
    onClose: () -> Unit,
) {
    var selectedOrigin by remember(originPlanet.id, originOptions) {
        mutableStateOf(originOptions.firstOrNull { it.id == originPlanet.id } ?: originOptions.firstOrNull() ?: originPlanet)
    }
    var selectedShips by remember { mutableStateOf<Map<ShipType, Int>>(emptyMap()) }
    LaunchedEffect(selectedOrigin.id) { selectedShips = emptyMap() }
    val availableShips = selectedOrigin.stationedFleet.filterValues { it > 0 }
    val selectedFleet = selectedShips.filterValues { it > 0 }
    val canLaunch = availableShips.isNotEmpty() && selectedFleet.isNotEmpty()
    val hasCombatShip = selectedFleet.keys.any { it.hull != ShipClass.CARGO }
    val fromSys = state.system(selectedOrigin.systemId)
    val toSys = state.system(anomaly.systemId)
    val distance = if (fromSys != null && toSys != null) {
        Economy.distanceUnits(fromSys, selectedOrigin.orbit, toSys, 0)
    } else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS

    val assignedMission = state.fleets.firstOrNull { it.targetAnomalyId == anomaly.id }
    val activeMission = assignedMission?.takeIf { it.status == com.voidalliances.core.model.MissionStatus.IN_TRANSIT }

    if (originOptions.size > 1) {
        VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.micro, color = VisorColors.TextDim)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            originOptions.forEach { origin ->
                VisorButton(
                    label = "${shortLabel(origin.name, 12)} · ${origin.stationedFleet.values.sum()}",
                    accent = if (origin.id == selectedOrigin.id) accent else VisorColors.TextDim,
                    onClick = { selectedOrigin = origin },
                    modifier = Modifier.weight(1f).height(20.dp),
                )
            }
        }
    }
    VisorText(anomaly.type.displayName.uppercase(Locale.US), style = VisorType.label, color = VisorColors.VesperaAccent)
    VisorText("ИСТЕКАЕТ: ${formatDuration(anomaly.expiresAt - now)}", style = VisorType.micro, color = VisorColors.TextDim)
    VisorText("ТИП ОБЪЕКТА: ${anomaly.type.displayName.uppercase(Locale.US)}", style = VisorType.micro, color = VisorColors.TextDim)
    VisorText("РИСК ЗАСАДЫ: ${if (anomaly.isPeaceful) "НЕТ" else anomaly.riskLevel} · ЭТАПОВ: ${anomaly.stages}", style = VisorType.micro, color = if (anomaly.isPeaceful) VisorColors.KryosAccent else VisorColors.TextDim)
    VisorText("ВРЕМЯ ИССЛЕДОВАНИЯ: ${formatDuration(Economy.anomalyTravelSeconds(distance, if (selectedFleet.isEmpty()) emptyMap() else selectedFleet, state.player.faction) * 1000L + 10000L)}", style = VisorType.micro, color = VisorColors.TextDim)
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
    if (anomaly.riskLevel > 1) {
        VisorText("РИСК: ${anomaly.riskLevel} · ЭТАПОВ: ${anomaly.stages}", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
    }
    val peaceful = anomaly.isPeaceful
    val scannerLevel = originPlanet.scannerLevel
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
        "РАДИУС ОБНАРУЖЕНИЯ: ${formatAmount(originPlanet.detectionRadius)} ЕД.",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    if (peaceful) {
        VisorText("СБОР / ИССЛЕДОВАНИЕ: бой не требуется, награда начисляется без потерь", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    if (activeMission != null) {
        VisorText(
            "ФЛОТ В ПУТИ: ${formatDuration(activeMission.arrivalTime - now)}",
            style = VisorType.label,
            color = VisorColors.VesperaAccent,
        )
    }
    if (availableShips.isNotEmpty()) {
        availableShips.forEach { (ship, maxCount) ->
            val sel = selectedShips[ship] ?: 0
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    VisorText("${ship.hull.displayName} (${ship.tier.name}): $sel / $maxCount", style = VisorType.micro, color = VisorColors.TextPrimary)
                    VisorText(
                        when (ship.hull) {
                            ShipClass.INTERCEPTOR -> "ПЕРЕХВАТ"
                            ShipClass.FIGHTER -> "УДАР"
                            ShipClass.BOMBER -> "УДАР ПО КРУПНЫМ"
                            ShipClass.CARRIER -> "НОСИТЕЛЬ / ФЛАГМАН"
                            ShipClass.CARGO -> "ТРАНСПОРТ"
                        } + " · HP ${formatAmount(ship.stats.hp)} · DMG ${formatAmount(ship.stats.damage)} · SPD ${formatAmount(ship.stats.speed)}",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    VisorButton(label = "-", accent = accent, enabled = sel > 0, onClick = {
                        selectedShips = selectedShips.toMutableMap().apply { put(ship, (sel - 1).coerceAtLeast(0)) }
                    }, modifier = Modifier.width(24.dp).height(20.dp))
                    VisorButton(label = "+", accent = accent, enabled = sel < maxCount, onClick = {
                        selectedShips = selectedShips.toMutableMap().apply { put(ship, sel + 1) }
                    }, modifier = Modifier.width(24.dp).height(20.dp))
                }
            }
        }
        VisorButton(
            label = "МИНИМАЛЬНЫЙ НАРЯД",
            accent = accent,
            enabled = availableShips.isNotEmpty(),
            onClick = {
                val first = availableShips.keys.firstOrNull { it.hull != ShipClass.CARGO } ?: availableShips.keys.first()
                selectedShips = mapOf(first to 1)
            },
            modifier = Modifier.fillMaxWidth().height(22.dp),
        )
        if (selectedFleet.isNotEmpty()) {
            val eta = Economy.anomalyTravelSeconds(distance, selectedFleet, state.player.faction) * 1000L
            VisorText("ВРЕМЯ ПОЛЁТА: ${formatDuration(eta)}", style = VisorType.micro, color = VisorColors.TextDim)
        }
    } else {
        VisorText("НЕТ СВОБОДНОГО ФЛОТА НА ${originPlanet.name.uppercase(Locale.US)}", style = VisorType.micro, color = VisorColors.ProgressAttack)
    }
    VisorButton(
        label = if (peaceful) "СБОР / ИССЛЕДОВАНИЕ" else "БОЕВОЙ ВЫЛЕТ (PvE)",
        accent = if (peaceful) VisorColors.KryosAccent else accent,
        enabled = canLaunch && (peaceful || hasCombatShip),
        onClick = { onRaid(selectedOrigin, selectedFleet) },
        modifier = Modifier.fillMaxWidth().height(26.dp),
    )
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
