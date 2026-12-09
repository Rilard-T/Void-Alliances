package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.WarpBeaconState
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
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
    widthFraction: Float = 0.43f,
    minWidth: Dp = 260.dp,
    maxWidth: Dp = 350.dp,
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
            contentPadding = PaddingValues(10.dp),
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .widthIn(min = minWidth, max = maxWidth)
                .fillMaxHeight(),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
        "СКЛАД ПЛАНЕТЫ: ${formatAmount(resources.metal)} MTL · ${formatAmount(resources.gas)} GAS · ${formatAmount(resources.crystals)} CRY",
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
    onSpeedUpTroopOrder: (String) -> Unit = {},
    onBuildOrbitalDefense: (Int) -> Unit = {},
    onSpeedUpOrbitalDefenseOrder: (String) -> Unit = {},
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
    /** Глубокое сканирование межзвёздья (только для построенного Сканера). */
    onScanDeepSpace: (() -> Unit)? = null,
    /** Когда снова готов Сканер глубокого сканирования (UTC-мс). */
    deepScanReadyAt: Long = 0L,
    /** Сколько пиратских цитаделей уже раскрыто. */
    revealedCitadelCount: Int = 0,
) {
    // [V11-07] Заголовок слота (с номером) и `[ X ]` закреплены в шапке
    // `ActionDrawer` снаружи прокрутки, а склад планеты виден в верхнем HUD.
    // Две дублирующие строки убраны — предпросмотр и кнопка ПОСТРОИТЬ влезают
    // на 800×360 без прокрутки.
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    // Лаборатория и потолки уровней одинаковы для стройки и апгрейда этого слота.
    val slotTechLabLevel = planet.slots
        .filter { it.type == BuildingType.TECH_LAB }
        .maxOfOrNull { it.effectiveLevel } ?: 0
    if (slot.isUpgrading) {
        val upgradeTargetLevel = slot.level + 1
        val upgradeTotalMs = Economy.upgradeDurationSeconds(
            type = slot.type ?: BuildingType.HQ,
            currentLevel = slot.level,
            hqLevel = planet.hqLevel,
            techLabLevel = slotTechLabLevel,
            techTree = techTree,
        ).coerceAtLeast(1L) * 1000L
        slot.upgradeCompletesAt?.let { complete ->
            val remaining = (complete - now).coerceAtLeast(0L)
            val progress = (1f - remaining.toFloat() / upgradeTotalMs.toFloat()).coerceIn(0f, 1f)
            val cost = balanceConfig.speedup.costForMs(remaining, SpeedupKind.STANDARD)
            VisorText(
                "СТРОЙКА УР. $upgradeTargetLevel · ОСТАЛОСЬ ${formatDuration(remaining)}",
                style = VisorType.label,
                color = VisorColors.VesperaAccent,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Реальная шкала хода стройки вместо пустой широкой рамки.
                VisorProgressBar(
                    fraction = progress,
                    modifier = Modifier.weight(1f),
                    fillColor = VisorColors.AccentHighlight,
                    height = 7.dp,
                )
                VisorText(
                    "${(progress * 100).toInt()}%",
                    style = VisorType.micro,
                    color = accent,
                )
                VisorPrimaryButton(
                    label = formatSpeedupLabel(cost),
                    accent = if (cost > 0L) VisorColors.VoidCores else accent,
                    enabled = voidCores >= cost,
                    leading = if (cost > 0L) {
                        {
                            VisorIcon(
                                imageVector = VisorIcons.ResourceVoidCores,
                                tint = VisorColors.BgDeep,
                                size = 10.dp,
                            )
                        }
                    } else {
                        null
                    },
                    onClick = onSpeedUp,
                    modifier = Modifier.widthIn(min = 96.dp).heightIn(min = 24.dp),
                )
            }
        }
    } else if (slot.type != null) {
        val levelCap = balanceConfig.levels.maxLevelFor(slot.type)
        val atOrAboveCap = slot.level >= levelCap
        val aboveCap = slot.level > levelCap
        val slotNeedsRepair = CaptureDamage.needsRepair(slot)
        VisorText(
            when {
                aboveCap && slot.damaged -> "Уровень: ${slot.level} (наслед., макс. $levelCap · эфф. ${slot.effectiveLevel} · 50%)"
                aboveCap -> "Уровень: ${slot.level} (наслед. макс. $levelCap)"
                slot.damaged -> "Уровень: ${slot.level} (эфф. ${slot.effectiveLevel} · 50%)"
                slot.integrity < 100 -> "Уровень: ${slot.level} (целостность ${slot.integrity}%)"
                else -> "Уровень: ${slot.level}"
            },
            style = VisorType.body,
            color = if (slotNeedsRepair) VisorColors.ProgressAttack else VisorColors.TextPrimary,
        )
        // Сканер умеет разово раскрывать пиратскую цитадель в межзвёздье.
        if (slot.type == BuildingType.SCANNER && slot.effectiveLevel > 0 && onScanDeepSpace != null) {
            val scanReady = now >= deepScanReadyAt
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.AccentSoftFill.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(2.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(VisorIcons.BuildingScanner, tint = VisorColors.AccentHighlight, size = 12.dp)
                    VisorText(
                        "ГЛУБОКИЙ СКАНЕР",
                        style = VisorType.micro,
                        color = VisorColors.AccentHighlight,
                        modifier = Modifier.weight(1f),
                    )
                    VisorBadge(
                        text = "РАСКРЫТО: $revealedCitadelCount",
                        color = if (revealedCitadelCount > 0) VisorColors.PirateRaid else VisorColors.TextDim,
                    )
                }
                VisorText(
                    if (scanReady) "Сканер готов раскрыть ближайшую цель в межзвёздье"
                    else "ПЕРЕЗАРЯДКА · ${formatDuration((deepScanReadyAt - now).coerceAtLeast(0L))}",
                    style = VisorType.micro,
                    color = if (scanReady) VisorColors.TextDim else VisorColors.Warning,
                    maxLines = 2,
                )
                VisorPrimaryButton(
                    label = "СКАНИРОВАТЬ МЕЖЗВЁЗДЬЕ",
                    accent = VisorColors.AccentHighlight,
                    enabled = scanReady,
                    onClick = onScanDeepSpace,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            }
        }
        if (slotNeedsRepair) {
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
                            if (slot.damaged) "ТРЕБУЕТСЯ РЕМОНТ · АПГРЕЙД ЗАБЛОКИРОВАН"
                            else "ПОВРЕЖДЕНО (${slot.integrity}%) · ТРЕБУЕТСЯ РЕМОНТ",
                            style = VisorType.micro,
                            color = VisorColors.ProgressAttack,
                        )
                    }
                    VisorText(
                        "Ремонт (склад планеты): ${formatAmount(repairCost.metal)} MTL · ${formatAmount(repairCost.gas)} GAS · ${formatAmount(repairCost.crystals)} CRY",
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
        val techLabLevel = slotTechLabLevel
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
                "Стоимость: ${formatAmount(cost.metal)} MTL · ${formatAmount(cost.gas)} GAS · ${formatAmount(cost.crystals)} CRY",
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
                VisorText("ТРЕБУЕТСЯ ШТАБ УР. $targetLevel", style = VisorType.micro, color = VisorColors.VesperaAccent)
            }
            VisorButton(
                label = when {
                    slot.damaged -> "СНАЧАЛА РЕМОНТ"
                    else -> "УЛУЧШИТЬ · УР. $targetLevel"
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
                label = if (slot.damaged) "СНАЧАЛА РЕМОНТ" else "МАКС. УР. $levelCap",
                accent = accent,
                enabled = false,
                onClick = {},
                modifier = Modifier.fillMaxWidth().height(24.dp),
                // [QA-08] Заблокированная кнопка потолка остаётся читаемой.
                disabledLabelColor = VisorColors.TextSecondary,
            )
        }
    } else {
        val types = if (slot.isOrbitalSlot) {
            listOf(BuildingType.ORBITAL_DEFENSE)
        } else {
            BuildingType.entries.filter {
                it != BuildingType.ORBITAL_DEFENSE && (it != BuildingType.HQ || planet.hqLevel == 0)
            }
        }
        // [V9-08] Компактные низкие чипы выбора построек (26 dp), чтобы
        // карточка предпросмотра и кнопка ПОСТРОИТЬ помещались без скролла.
        var selectedBuildType by remember(slot.slotId, planet.id) {
            mutableStateOf<BuildingType?>(types.firstOrNull())
        }
        VisorText("ВЫБЕРИТЕ ПОСТРОЙКУ", style = VisorType.micro, color = accent)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            types.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { type ->
                        VisorChip(
                            label = shortName(type),
                            selected = type == selectedBuildType,
                            accent = accent,
                            onClick = { selectedBuildType = type },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f).height(26.dp),
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        val previewType = selectedBuildType
        if (previewType != null) {
            val buildCost = Economy.upgradeCost(previewType, 0)
            val buildSeconds = Economy.upgradeDurationSeconds(
                type = previewType,
                currentLevel = 0,
                hqLevel = planet.hqLevel,
                techLabLevel = slotTechLabLevel,
                techTree = techTree,
            )
            val buildEffect = BuildingEffects.describe(
                type = previewType,
                level = 1,
                hqLevel = planet.hqLevel,
                techLabLevel = slotTechLabLevel,
                tradeHubLevel = planet.slots
                    .filter { it.type == BuildingType.TRADE_HUB }
                    .sumOf { it.effectiveLevel },
                config = balanceConfig,
            )
            val blockedByHq = previewType != BuildingType.HQ && planet.hqLevel < 1
            val canAfford = localResources.covers(buildCost)
            VisorPanelShell(
                accent = accent,
                contentPadding = PaddingValues(7.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        previewType.displayName.uppercase(Locale.US),
                        style = VisorType.label,
                        color = VisorColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    VisorText(
                        formatDuration(buildSeconds * 1000L),
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                }
                VisorText(
                    "${buildEffect.current} · ${buildEffect.description}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
                VisorText(
                    "${formatAmount(buildCost.metal)} MTL · ${formatAmount(buildCost.gas)} GAS · ${formatAmount(buildCost.crystals)} CRY",
                    style = VisorType.micro,
                    color = if (canAfford) VisorColors.TextPrimary else VisorColors.ProgressAttack,
                    maxLines = 1,
                )
                if (blockedByHq || !canAfford) {
                    VisorText(
                        if (blockedByHq) "СНАЧАЛА ПОСТРОЙТЕ ШТАБ"
                        else "НЕ ХВАТАЕТ РЕСУРСОВ НА СКЛАДЕ ПЛАНЕТЫ",
                        style = VisorType.micro,
                        color = VisorColors.ProgressAttack,
                        maxLines = 1,
                    )
                }
                VisorPrimaryButton(
                    label = "ПОСТРОИТЬ",
                    accent = accent,
                    enabled = !blockedByHq && canAfford,
                    onClick = { onStartUpgrade(previewType) },
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                )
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
                VisorChip(
                    label = "${tier.name}${
                        when {
                            maxYardLevel < reqLevel -> " · ВЕРФЬ УР. $reqLevel"
                            techLabLevel < reqLab -> " · ЛАБ УР. $reqLab"
                            else -> ""
                        }
                    }",
                    selected = active,
                    accent = accent,
                    onClick = {
                        selectedTier = tier
                        // Ошибка прошлой вкладки не должна висеть на новой.
                        onClearError()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                )
            }
        }

        val reqYardLevel = ShipyardRules.shipyardLevelRequired(selectedTier)
        val reqLabLevel = ShipyardRules.techLabLevelRequired(selectedTier)
        // Тир открыт только когда хватает и верфи, и лаборатории: иначе сервер
        // отклонит заказ, а игрок увидит ошибку уже после нажатия.
        val tierUnlocked = maxYardLevel >= reqYardLevel && techLabLevel >= reqLabLevel
        val flagshipCapReached = empireFlagshipCount >= flagshipLimit
        VisorText(
            "ФЛАГМАНЫ: $empireFlagshipCount / $flagshipLimit" +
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
                    VisorSecondaryButton(
                        label = when {
                            maxYardLevel < reqYardLevel -> "ВЕРФЬ УР. $reqYardLevel"
                            techLabLevel < reqLabLevel -> "ЛАБ УР. $reqLabLevel"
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
                        modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 22.dp),
                    )
                }
                val shipBlockReason = when {
                    maxYardLevel < reqYardLevel -> "НУЖНА ВЕРФЬ УР. $reqYardLevel (ЕСТЬ $maxYardLevel)"
                    techLabLevel < reqLabLevel -> "НУЖНА ЛАБОРАТОРИЯ УР. $reqLabLevel (ЕСТЬ $techLabLevel)"
                    blockedByFlagshipCap -> "ДОСТИГНУТ ЛИМИТ ФЛАГМАНОВ ($empireFlagshipCount / $flagshipLimit) — ПОДНИМИТЕ ШТАБ ИЛИ ИССЛЕДУЙТЕ ТЕХНОЛОГИЮ ФЛОТА"
                    !canAfford -> buildString {
                        append("НЕ ХВАТАЕТ: ")
                        val missing = buildList {
                            if (localResources.metal < cost.metal) add("MTL")
                            if (localResources.gas < cost.gas) add("GAS")
                            if (localResources.crystals < cost.crystals) add("CRY")
                        }
                        append(missing.joinToString(" / ").ifEmpty { "РЕСУРСОВ" })
                    }
                    else -> null
                }
                VisorText(
                    "${formatAmount(cost.metal)} MTL · ${formatAmount(cost.gas)} GAS · ${formatAmount(cost.crystals)} CRY · ${formatDuration(buildSec * 1000L)}",
                    style = VisorType.micro,
                    color = if (canAfford) VisorColors.TextDim else VisorColors.ProgressAttack,
                )
                if (shipBlockReason != null) {
                    VisorText(
                        shipBlockReason,
                        style = VisorType.micro,
                        color = if (maxYardLevel >= reqYardLevel && techLabLevel < reqLabLevel) {
                            VisorColors.VesperaAccent
                        } else {
                            VisorColors.ProgressAttack
                        },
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
                // [QA-12] У носителя только десант: ресурсный трюм есть у транспорта.
                val capacityText = when (hull) {
                    ShipClass.CARRIER -> "ДЕСАНТ ${formatAmount(shipType.stats.troopCapacity)}"
                    ShipClass.CARGO -> "ТРЮМ ${formatAmount(shipType.stats.cargoCapacity)}"
                    else -> ""
                }
                // [QA-10] Статы — векторные иконки и целые числа.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(roleSummary, style = VisorType.micro, color = VisorColors.TextDim)
                    VisorStatReadout(VisorIcons.StatHull, shipType.stats.hp)
                    VisorStatReadout(VisorIcons.StatDamage, shipType.stats.damage)
                    VisorStatReadout(VisorIcons.StatSpeed, shipType.stats.speed)
                    if (capacityText.isNotEmpty()) {
                        VisorText(capacityText, style = VisorType.micro, color = VisorColors.TextDim)
                    }
                }
            }
        }

        if (planet.shipBuildQueue.isNotEmpty()) {
            VisorText("ОЧЕРЕДЬ ВЕРФИ", style = VisorType.micro, color = VisorColors.TextPrimary)
            planet.shipBuildQueue.forEach { order ->
                val rem = (order.completesAt - now).coerceAtLeast(0L)
                val coreCost = balanceConfig.speedup.costForMs(rem, SpeedupKind.STANDARD)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "${order.shipType.hull.displayName} ×${order.remainingCount} · ${formatDuration(rem)}",
                        style = VisorType.micro,
                        color = VisorColors.VesperaAccent,
                        maxLines = 2,
                        modifier = Modifier.weight(1f),
                    )
                    VisorSecondaryButton(
                        label = formatSpeedupLabel(coreCost, compact = true),
                        accent = if (coreCost > 0L) VisorColors.VoidCores else accent,
                        enabled = voidCores >= coreCost,
                        leading = if (coreCost > 0L) {
                            {
                                VisorIcon(
                                    imageVector = VisorIcons.ResourceVoidCores,
                                    tint = VisorColors.VoidCores,
                                    size = 10.dp,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = { onSpeedUpShipOrder(order.orderId) },
                        modifier = Modifier.widthIn(min = 82.dp).heightIn(min = 22.dp),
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
                    "${formatAmount(cost1.metal)} MTL · ${formatAmount(cost1.gas)} GAS · ${formatAmount(cost1.crystals)} CRY · ${formatDuration(buildSec * 1000L)}",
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
                val rem = (order.completesAt - now).coerceAtLeast(0L)
                val coreCost = balanceConfig.speedup.costForMs(rem, SpeedupKind.STANDARD)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "${order.troopType.displayName} ×${order.remainingCount} · ${formatDuration(rem)}",
                        style = VisorType.micro,
                        color = VisorColors.VesperaAccent,
                        maxLines = 2,
                        modifier = Modifier.weight(1f),
                    )
                    VisorSecondaryButton(
                        label = formatSpeedupLabel(coreCost, compact = true),
                        accent = if (coreCost > 0L) VisorColors.VoidCores else accent,
                        enabled = voidCores >= coreCost,
                        leading = if (coreCost > 0L) {
                            {
                                VisorIcon(
                                    imageVector = VisorIcons.ResourceVoidCores,
                                    tint = VisorColors.VoidCores,
                                    size = 10.dp,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = { onSpeedUpTroopOrder(order.orderId) },
                        modifier = Modifier.widthIn(min = 82.dp).heightIn(min = 22.dp),
                    )
                }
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
                "Лимит турелей ограничен уровнем Штаба",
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
                "Стоимость за 1: ${formatAmount(Economy.orbitalDefenseCost(slot.level, 1).metal)} MTL · ${formatAmount(Economy.orbitalDefenseCost(slot.level, 1).gas)} GAS · ${formatAmount(Economy.orbitalDefenseCost(slot.level, 1).crystals)} CRY",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
        if (planet.orbitalDefenseBuildQueue.isNotEmpty()) {
            VisorText("ОЧЕРЕДЬ ОБОРОНЫ", style = VisorType.micro, color = VisorColors.TextPrimary)
            planet.orbitalDefenseBuildQueue.forEach { order ->
                val rem = (order.completesAt - now).coerceAtLeast(0L)
                val coreCost = balanceConfig.speedup.costForMs(rem, SpeedupKind.STANDARD)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "Турели ПВО ×${order.remainingCount} · ${formatDuration(rem)}",
                        style = VisorType.micro,
                        color = VisorColors.VesperaAccent,
                        maxLines = 2,
                        modifier = Modifier.weight(1f),
                    )
                    VisorSecondaryButton(
                        label = formatSpeedupLabel(coreCost, compact = true),
                        accent = if (coreCost > 0L) VisorColors.VoidCores else accent,
                        enabled = voidCores >= coreCost,
                        leading = if (coreCost > 0L) {
                            {
                                VisorIcon(
                                    imageVector = VisorIcons.ResourceVoidCores,
                                    tint = VisorColors.VoidCores,
                                    size = 10.dp,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = { onSpeedUpOrbitalDefenseOrder(order.orderId) },
                        modifier = Modifier.widthIn(min = 82.dp).heightIn(min = 22.dp),
                    )
                }
            }
        }
    }

    // Снос — самое разрушительное действие панели, поэтому оно всегда в самом
    // низу, под производством и основными действиями.
    val demolishType = slot.type
    if (demolishType == BuildingType.ORBITAL_DEFENSE) {
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText(
            "ДЕМОНТАЖ ПВО НЕДОСТУПЕН",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
    } else if (demolishType != null && demolishType != BuildingType.HQ) {
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        val refund = Economy.upgradeCost(demolishType, (slot.level - 1).coerceAtLeast(0)) * 0.5
        VisorText(
            "СНОС: +${formatAmount(refund.metal)} MTL · +${formatAmount(refund.gas)} GAS · +${formatAmount(refund.crystals)} CRY",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
        VisorDangerButton(
            label = "СНЕСТИ ЗДАНИЕ",
            enabled = !slot.isUpgrading,
            onClick = onDemolish,
            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
        )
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
    /** Варп-маяк системы этой колонии (если он построен). */
    warpBeacon: WarpBeaconState? = null,
    /** Текущие правила варп-маяков из живого баланса сервера. */
    warpBeaconRules: BalanceConfig.WarpBeaconRules = BalanceConfig.default().warpBeacons,
    /** Построить варп-маяк со склада этой колонии. */
    onBuildWarpBeacon: (() -> Unit)? = null,
    /** Отремонтировать повреждённый варп-маяк со склада этой колонии. */
    onRepairWarpBeacon: (() -> Unit)? = null,
) {
    val damagedSlots = planet.slots.filter { CaptureDamage.needsRepair(it) }
    val damagedCount = damagedSlots.size
    val orbitalDefenseLevel = planet.slots
        .filter { it.type == BuildingType.ORBITAL_DEFENSE }
        .sumOf { it.effectiveLevel }
    // Название планеты и бейдж состояния уже закреплены в шапке `ActionDrawer`
    // снаружи прокрутки — здесь не дублируем строку с именем колонии.
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    VisorText(
        "${planet.biome.displayName.uppercase(Locale.US)} · ОРБИТА ${planet.orbit} · ШТАБ УР. ${planet.hqLevel}" +
            if (orbitalDefenseLevel > 0) " · ОБОРОНА УР. $orbitalDefenseLevel" else "",
        style = VisorType.micro,
        color = VisorColors.TextDim,
    )
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
    item {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
    val production = Economy.productionPerSecond(planet, faction, balanceConfig, techTree)
    val storageCap = Economy.storageCapacity(planet)
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText("СКЛАД И ДОБЫЧА В ЧАС", style = VisorType.micro, color = accent)
            VisorText("ЛИМИТ ${formatAmount(storageCap)}", style = VisorType.micro, color = VisorColors.TextDim)
        }
        VisorStatWell(modifier = Modifier.fillMaxWidth()) {
            HudResourceReadout(VisorIcons.ResourceMetal, localResources.metal, VisorColors.Metal, 11.dp)
            HudResourceReadout(VisorIcons.ResourceGas, localResources.gas, VisorColors.Gas, 11.dp)
            HudResourceReadout(VisorIcons.ResourceCrystal, localResources.crystals, VisorColors.Crystals, 11.dp)
        }
        VisorStatWell(modifier = Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.ResourceMetal, tint = VisorColors.Metal, size = 10.dp)
                VisorText("+${formatAmount(production.metal * Economy.SECONDS_PER_HOUR)}/ч", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.ResourceGas, tint = VisorColors.Gas, size = 10.dp)
                VisorText("+${formatAmount(production.gas * Economy.SECONDS_PER_HOUR)}/ч", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.ResourceCrystal, tint = VisorColors.Crystals, size = 10.dp)
                VisorText("+${formatAmount(production.crystals * Economy.SECONDS_PER_HOUR)}/ч", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
        }
        VisorStatWell(modifier = Modifier.fillMaxWidth()) {
            VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = accent, size = 12.dp)
            VisorText(
                if (orbitalDefenseLevel > 0) "ОРБИТАЛЬНАЯ ОБОРОНА (ПВО) · УР. $orbitalDefenseLevel"
                else "ОРБИТАЛЬНАЯ ОБОРОНА (ПВО) · НЕТ",
                style = VisorType.micro,
                color = if (orbitalDefenseLevel > 0) VisorColors.TextPrimary else VisorColors.TextDim,
            )
        }
    }
    // Варп-маяк системы: статус, цена постройки или ремонта со склада колонии.
    run {
        val beaconCost = WarpBeaconOps.buildCost(warpBeaconRules)
        val beaconRepairCost = WarpBeaconOps.repairCost(warpBeaconRules)
        val status = WarpBeaconOps.statusLabel(warpBeacon, warpBeaconRules)
        val statusColor = when {
            warpBeacon == null -> VisorColors.TextDim
            warpBeacon.isOperational(warpBeaconRules.operationalIntegrityFloor) -> VisorColors.AccentHighlight
            else -> VisorColors.Warning
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = statusColor, size = 12.dp)
                VisorText(
                    "ВАРП-МАЯК СИСТЕМЫ",
                    style = VisorType.micro,
                    color = accent,
                    modifier = Modifier.weight(1f),
                )
                VisorBadge(text = status, color = statusColor)
            }
            when {
                warpBeacon == null -> {
                    VisorText(
                        "Нужен ШТАБ ур. ${warpBeaconRules.requiredHqLevel} и ${formatAmount(beaconCost.metal)} MTL · " +
                            "${formatAmount(beaconCost.gas)} GAS · ${formatAmount(beaconCost.crystals)} CRY",
                        style = VisorType.micro,
                        color = if (localResources.covers(beaconCost)) VisorColors.TextDim else VisorColors.Danger,
                        maxLines = 2,
                    )
                    if (onBuildWarpBeacon != null) {
                        VisorPrimaryButton(
                            label = "ПОСТРОИТЬ МАЯК",
                            accent = accent,
                            enabled = localResources.covers(beaconCost) && planet.hqLevel >= warpBeaconRules.requiredHqLevel,
                            onClick = onBuildWarpBeacon,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                        )
                    }
                }
                warpBeacon.integrity < warpBeaconRules.maxIntegrity -> {
                    VisorText(
                        "Ремонт: ${formatAmount(beaconRepairCost.metal)} MTL · " +
                            "${formatAmount(beaconRepairCost.gas)} GAS · ${formatAmount(beaconRepairCost.crystals)} CRY",
                        style = VisorType.micro,
                        color = if (localResources.covers(beaconRepairCost)) VisorColors.TextDim else VisorColors.Danger,
                        maxLines = 2,
                    )
                    if (onRepairWarpBeacon != null) {
                        VisorPrimaryButton(
                            label = "РЕМОНТ МАЯКА",
                            accent = VisorColors.Warning,
                            enabled = localResources.covers(beaconRepairCost),
                            onClick = onRepairWarpBeacon,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                        )
                    }
                }
                else -> {
                    VisorText(
                        "Ускоряет межсистемный перелёт при маяках в обеих системах",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 2,
                    )
                }
            }
        }
    }
    // [UX-05] Целостность построек: спокойный статус при 100%, иначе список повреждений с ремонтом.
    if (damagedCount == 0) {
        VisorStatWell(modifier = Modifier.fillMaxWidth()) {
            VisorIcon(VisorIcons.Wrench, tint = VisorColors.Gas, size = 12.dp)
            VisorText("Все постройки целы (100%)", style = VisorType.micro, color = VisorColors.Gas)
        }
    } else {
        val allRepairCost = CaptureDamage.repairAllCost(planet)
        val canRepairAll = localResources.covers(allRepairCost) && onRepairAll != null
        Column(
            Modifier
                .fillMaxWidth()
                .background(VisorColors.Warning.copy(alpha = 0.08f), RoundedCornerShape(2.dp))
                .border(1.dp, VisorColors.Warning.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(VisorIcons.AlertDamage, tint = VisorColors.Warning, size = 12.dp)
                VisorText(
                    "ЦЕЛОСТНОСТЬ ПОСТРОЕК · ПОВР. $damagedCount",
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    modifier = Modifier.weight(1f),
                )
            }
            damagedSlots.forEach { slot ->
                val type = slot.type ?: return@forEach
                val slotCost = CaptureDamage.repairCostOf(slot)
                val badgeColor = if (slot.integrity < BuildingSlot.DAMAGED_INTEGRITY_THRESHOLD) {
                    VisorColors.Danger
                } else {
                    VisorColors.Warning
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                        .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.buildingIcon(type), tint = badgeColor, size = 12.dp)
                        VisorText(
                            "${shortName(type)} УР.${slot.level}",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        VisorBadge(text = "${slot.integrity}%", color = badgeColor)
                    }
                    if (slotCost != null) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                "${formatAmount(slotCost.metal)} MTL · ${formatAmount(slotCost.gas)} GAS · ${formatAmount(slotCost.crystals)} CRY",
                                style = VisorType.micro,
                                color = if (localResources.covers(slotCost)) VisorColors.TextDim else VisorColors.Danger,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                            if (onRepairSlot != null) {
                                VisorSecondaryButton(
                                    label = "РЕМОНТИРОВАТЬ",
                                    accent = VisorColors.Warning,
                                    enabled = localResources.covers(slotCost),
                                    onClick = { onRepairSlot(slot.slotId) },
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (damagedCount > 1 && onRepairAll != null) {
                VisorText(
                    "Все разом: ${formatAmount(allRepairCost.metal)} MTL · ${formatAmount(allRepairCost.gas)} GAS · ${formatAmount(allRepairCost.crystals)} CRY",
                    style = VisorType.micro,
                    color = if (localResources.covers(allRepairCost)) VisorColors.TextPrimary else VisorColors.Danger,
                    maxLines = 2,
                )
                VisorPrimaryButton(
                    label = "РЕМОНТ ВСЕХ ($damagedCount)",
                    accent = VisorColors.Warning,
                    enabled = canRepairAll,
                    onClick = onRepairAll,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            }
        }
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
    // Транспорт (CARGO) не входит в боевой орбитальный счётчик: у него своя
    // роль в разделе «ФЛОТ → ТРАНСПОРТ» (B1/B2).
    val orbitalWarships = planet.stationedFleet.filterKeys { it.hull != ShipClass.CARGO }
    val fleetCount = orbitalWarships.values.sum()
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
        if (orbitalWarships.isNotEmpty()) {
            orbitalWarships.entries.filter { it.value > 0 }.forEach { (ship, count) ->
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
            VisorText("На орбите нет боевых кораблей — стройте на Верфи", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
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
            label = "ПОСЛЕДНИЙ БОЙ · ПОВТОР",
            accent = VisorColors.ProgressDefender,
            onClick = { onOpenReplay(lastBattleId) },
            modifier = Modifier.fillMaxWidth().height(24.dp),
        )
    }
    }
    }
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
    // Выбранный флагман по планетам-источникам: id планеты -> носитель.
    flagships: Map<String, ShipType> = emptyMap(),
    onFlagshipChange: (String, ShipType) -> Unit = { _, _ -> },
    /** Шаблоны предзагрузки флагмана: тап в окне штурма применяет состав. */
    templates: List<FlagshipLoadoutTemplate> = emptyList(),
    onApplyTemplate: (planetId: String, flagship: ShipType, template: FlagshipLoadoutTemplate) -> Unit =
        { _, _, _ -> },
    onSaveTemplate: (String, Map<TroopType, Int>) -> Unit = { _, _ -> },
    onLaunchMission: (Planet, MissionType, Map<ShipType, Int>, Map<TroopType, Int>, Resources) -> Unit,
    onClose: () -> Unit,
) {
    // [DR-04] Одна колонка с вкладками вместо тесной двухколоночной сетки:
    // чипы колоний, кнопки MAX и правый край больше не обрезаются.
    val ownedPlanetIds = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.map { it.id }.toSet()
    }
    val liveTargetPlanet = state.planet(targetPlanet.id) ?: targetPlanet
    val isOwnTarget = liveTargetPlanet.id in ownedPlanetIds || liveTargetPlanet.ownerId == state.player.id
    val owner = liveTargetPlanet.ownerId?.let { state.playerById(it) }
    val minCaptureHq = state.balanceConfig.capture.minimumHqLevel
    // Протекторат ограничивает игрока, а не цель: пока ШТАБ игрока ниже порога,
    // PvP-атаки недоступны. NPC-планеты и свои планеты не блокируются.
    val ownHq = state.planets.filter { it.ownerId == state.player.id }.maxOfOrNull { it.hqLevel } ?: 0
    val underProtectorate = owner != null && !isOwnTarget && ownHq < minCaptureHq

    // При переброске на свою планету исключаем саму цель из источников вылета.
    val selectableOrigins = if (isOwnTarget) {
        originOptions.filter { it.id != targetPlanet.id }.ifEmpty { originOptions }
    } else {
        originOptions
    }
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

    // Флагман: носитель на орбите выбранной планеты. Выбор нормализуется по
    // живому флоту: если выбранный корабль погиб или ушёл с орбиты, план
    // переезжает на старший доступный носитель.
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
    // [QA-02] Носитель не участвует в выборе счётчиков `− / + / MAX` ни в одном
    // режиме вылета: он закреплён в шапке ядра флота (штурм, аномалия, переброска).
    val escortAvailable = combatAvailable.filterKeys { it.hull != ShipClass.CARRIER }
    // Разведка летит без носителя: он не подставляется как `1/1` и не учитывается.
    val spyFleet = combatSelectedFleet.filterKeys { it.hull != ShipClass.CARRIER }
    val samePlanetBlocked = isOwnTarget && selectedOrigin.id == targetPlanet.id
    val canLaunch = !samePlanetBlocked && availableShips.isNotEmpty() && selectedFleet.isNotEmpty()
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

    // Вкладки однозначные: для своей колонии строго ПЕРЕБРОСКА ФЛОТА и ТРАНСПОРТ.
    var tabIndex by remember(liveTargetPlanet.id) { mutableStateOf(0) }
    LaunchedEffect(isOwnTarget) {
        if (isOwnTarget && tabIndex > 1) tabIndex = 0
    }

    val originChips: @Composable () -> Unit = {
        if (selectableOrigins.size > 1) {
            VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.label, color = accent)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                selectableOrigins.forEach { origin ->
                    VisorChip(
                        label = "${shortLabel(origin.name, 12)} · ${FleetLoadout.combatShips(origin.stationedFleet).values.sum()}",
                        selected = origin.id == selectedOrigin.id,
                        accent = accent,
                        onClick = {
                            if (origin.id != selectedOriginId) {
                                selectedOriginId = origin.id
                                applyOriginDraft(origin)
                            }
                        },
                        modifier = Modifier.heightIn(min = 24.dp),
                    )
                }
            }
        }
    }

    val flagshipSection: @Composable () -> Unit = {
        val flagshipCandidates = FleetLoadout.flagshipCandidates(combatAvailable)
        if (flagshipCandidates.isEmpty()) {
            VisorText(
                "НЕТ НОСИТЕЛЯ · ДЛЯ ШТУРМА И ДЕСАНТА НУЖЕН ФЛАГМАН",
                style = VisorType.micro,
                color = VisorColors.ProgressAttack,
                maxLines = 2,
            )
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.VoidCores.copy(alpha = 0.08f), RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.VoidCores.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorBadge(text = "★ НОСИТЕЛЬ · ФЛАГМАН", color = VisorColors.VoidCores)
                VisorText(
                    flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
            if (flagshipCandidates.size > 1) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    flagshipCandidates.forEach { ship ->
                        VisorChip(
                            label = "${ship.hull.displayName} ${ship.tier.name}",
                            selected = ship == flagship,
                            accent = VisorColors.VoidCores,
                            onClick = {
                                onFlagshipChange(selectedOrigin.id, ship)
                                if ((selectedShips[ship] ?: 0) < 1) {
                                    selectedShips = selectedShips.toMutableMap().apply { put(ship, 1) }
                                }
                            },
                            modifier = Modifier.heightIn(min = 24.dp),
                        )
                    }
                }
            }
        }
    }

    val troopsSection: @Composable () -> Unit = {
        if (troopCapacity > 0) {
            val capacityUnits = troopCapacity.toInt()
            val usedWeight = selectedTroops.entries.sumOf { (troop, count) ->
                MissionRules.troopWeight(troop) * count
            }
            val totalOnboard = selectedTroops.values.sum()
            val totalGarrison = selectedOrigin.garrison.values.sum()
            val freeOnPlanet = (totalGarrison - totalOnboard).coerceAtLeast(0)
            val freeCapacityWeight = (capacityUnits - usedWeight).coerceAtLeast(0)
            VisorPanelShell(
                accent = VisorColors.Gas,
                containerAlpha = 0.85f,
                contentPadding = PaddingValues(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(imageVector = VisorIcons.Helmet, tint = VisorColors.Gas, size = 13.dp)
                    VisorText(
                        "ДЕСАНТ НА БОРТУ ФЛАГМАНА",
                        style = VisorType.micro,
                        color = VisorColors.Gas,
                        modifier = Modifier.weight(1f),
                    )
                    VisorBadge(text = "$usedWeight / $capacityUnits", color = VisorColors.Gas)
                }
                // Шаблоны предзагрузки: тап подставляет десант шаблона в один тап.
                val selectedFlagship = FleetLoadout.resolveFlagship(selectedShips, flagships[selectedOrigin.id])
                if (templates.isNotEmpty() && selectedFlagship != null) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        templates.forEach { template ->
                            VisorChip(
                                label = template.name,
                                selected = false,
                                onClick = {
                                    updateTroops(template.troops)
                                    onApplyTemplate(selectedOrigin.id, selectedFlagship, template)
                                },
                                accent = VisorColors.Gas,
                            )
                        }
                        VisorSecondaryButton(
                            label = "СОХР. ШАБЛОН",
                            accent = VisorColors.Gas,
                            onClick = { onSaveTemplate("ДЕСАНТ ${templates.size + 1}", selectedTroops) },
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 22.dp),
                        )
                    }
                }
                if (totalOnboard == 0 && totalGarrison == 0) {
                    VisorText(
                        "Десант обучается в Казарме",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                } else {
                    VisorStatWell(modifier = Modifier.fillMaxWidth()) {
                        VisorIcon(imageVector = VisorIcons.Helmet, tint = VisorColors.Gas, size = 11.dp)
                        VisorText(
                            "НА БОРТУ: $totalOnboard / $capacityUnits · НА ПЛАНЕТЕ: $freeOnPlanet",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                    }
                    VisorProgressBar(
                        fraction = if (capacityUnits > 0) usedWeight.toFloat() / capacityUnits.toFloat() else 0f,
                        fillColor = if (usedWeight <= capacityUnits) VisorColors.Gas else VisorColors.ProgressAttack,
                        height = 5.dp,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        VisorSecondaryButton(
                            label = "ПОГРУЗИТЬ ВСЁ",
                            accent = VisorColors.Gas,
                            enabled = freeOnPlanet > 0 && freeCapacityWeight > 0,
                            onClick = {
                                updateTroops(
                                    FleetLoadout.suggestedLoad(selectedShips, selectedOrigin.garrison),
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                        )
                        if (totalOnboard > 0) {
                            VisorSecondaryButton(
                                label = "СНЯТЬ",
                                accent = VisorColors.TextSecondary,
                                onClick = { updateTroops(emptyMap()) },
                                modifier = Modifier.heightIn(min = 24.dp),
                            )
                        }
                    }
                    FleetLoadout.LOAD_ORDER.forEach { troop ->
                        val availableTroops = selectedOrigin.garrison[troop] ?: 0
                        val sel = selectedTroops[troop] ?: 0
                        if (availableTroops <= 0 && sel <= 0) return@forEach
                        val weight = MissionRules.troopWeight(troop)
                        val usedByOthers = (usedWeight - sel * weight).coerceAtLeast(0)
                        val maxCount = DropStepper.maxCount(troop, availableTroops, usedByOthers, capacityUnits)
                        val remainingOnPlanet = (availableTroops - sel).coerceAtLeast(0)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorIcon(
                                imageVector = VisorIcons.troopIcon(troop),
                                tint = if (sel > 0) VisorColors.Gas else VisorColors.TextSecondary,
                                size = 12.dp,
                            )
                            VisorText(
                                "${troop.displayName}: $sel (СВОБ. $remainingOnPlanet)",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                VisorSecondaryButton(
                                    label = "−",
                                    accent = accent,
                                    enabled = sel > 0,
                                    onClick = {
                                        val next = (sel - 1).coerceAtLeast(0)
                                        updateTroops(
                                            if (next == 0) selectedTroops - troop else selectedTroops + (troop to next),
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                                VisorSecondaryButton(
                                    label = "+1",
                                    accent = VisorColors.Gas,
                                    enabled = sel < maxCount,
                                    onClick = {
                                        updateTroops(selectedTroops + (troop to (sel + 1).coerceAtMost(maxCount)))
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                                VisorSecondaryButton(
                                    label = "МАКС",
                                    accent = VisorColors.Gas,
                                    enabled = sel < maxCount,
                                    onClick = {
                                        updateTroops(selectedTroops + (troop to maxCount))
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val strikeSection: @Composable () -> Unit = {
        VisorText("БОЕВОЙ СТРОЙ · ШТУРМ", style = VisorType.label, color = accent)
        // [QA-10] Страховка перед необратимым штурмом.
        VisorText(
            "При поражении флагман уйдёт в аварийный варп на ремонт и не погибнет",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )
        if (availableShips.isEmpty()) {
            VisorText(
                "НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}",
                style = VisorType.micro,
                color = VisorColors.ProgressAttack,
            )
        } else {
            flagshipSection()
            if (escortAvailable.isEmpty()) {
                VisorText(
                    "НЕТ ЭСКОРТА НА ОРБИТЕ · НОСИТЕЛЬ УЖЕ В ШАПКЕ ФЛОТА",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            } else {
                escortAvailable.forEach { (ship, maxCount) ->
                    FleetShipSelectorRow(
                        ship = ship,
                        selectedCount = selectedShips[ship] ?: 0,
                        maxCount = maxCount,
                        isFlagship = ship == flagship,
                        accent = accent,
                        stats = emptyList(),
                        onUpdateCount = { next ->
                            selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                        },
                    )
                }
            }
        }
        VisorText("УДАРНАЯ МОЩЬ: ${formatAmount(fleetPower)}", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText(
            "ДЕСАНТ (НОСИТЕЛЬ): ${formatAmount(troopCapacity)}",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
        VisorText("ВРЕМЯ ПОЛЁТА: ${formatDuration(eta)}", style = VisorType.micro, color = VisorColors.TextDim)
        if (!isOwnTarget && targetPlanet.ownerId != null && combatSelectedFleet.isNotEmpty() && selectedTroops.isEmpty()) {
            VisorText(
                "БЕЗ ДЕСАНТА: ОРБИТА БУДЕТ ЗАЧИЩЕНА, НО ПЛАНЕТА НЕ ЗАХВАЧЕНА",
                style = VisorType.micro,
                color = VisorColors.ProgressAttack,
                maxLines = 2,
            )
        }
        if (selectedOrigin.garrison.values.any { it > 0 } && troopCapacity <= 0.0) {
            VisorText(
                "ДЕСАНТ ПЕРЕВОЗИТ ТОЛЬКО НОСИТЕЛЬ (ТРАНСПОРТ — ТОЛЬКО ДЛЯ ГРУЗОВ)",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
        }
        troopsSection()
    }

    val spySection: @Composable () -> Unit = {
        VisorText("РАЗВЕДКА ПЛАНЕТЫ", style = VisorType.label, color = accent)
        // Разведка не требует штурмового флагмана: достаточно любого боевого корабля.
        VisorText(
            "НОСИТЕЛЬ НЕ ТРЕБУЕТСЯ · ДОСТАТОЧНО ОДНОГО КОРАБЛЯ",
            style = VisorType.micro,
            color = VisorColors.XylarAccent,
            maxLines = 2,
        )
        if (escortAvailable.isEmpty()) {
            VisorText(
                "НЕТ КОРАБЛЕЙ ДЛЯ РАЗВЕДКИ НА ${selectedOrigin.name.uppercase(Locale.US)}",
                style = VisorType.micro,
                color = VisorColors.VesperaSecondary,
                maxLines = 2,
            )
        } else {
            escortAvailable.forEach { (ship, maxCount) ->
                FleetShipSelectorRow(
                    ship = ship,
                    selectedCount = selectedShips[ship] ?: 0,
                    maxCount = maxCount,
                    isFlagship = false,
                    accent = accent,
                    stats = listOf(VisorIcons.StatSpeed to ship.stats.speed),
                    onUpdateCount = { next ->
                        selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                    },
                )
            }
        }
        VisorText("ВРЕМЯ РАЗВЕДКИ: ${formatDuration(spyEta)}", style = VisorType.micro, color = VisorColors.TextDim)
        val spyReport = state.spyReports[targetPlanet.id]
        if (spyReport != null) {
            val ageMinutes = spyReport.ageMs(state.serverTimestamp) / 60_000L
            VisorText(
                "ПОСЛЕДНИЕ ДАННЫЕ: ШТАБ ${spyReport.hqLevel} · ГАРНИЗОН ${spyReport.garrison.values.sum()} · " +
                    "ФЛОТ ${spyReport.stationedFleet.values.sum()} · ${ageMinutes} МИН НАЗАД",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 3,
            )
        } else {
            VisorText(
                "ДАННЫХ РАЗВЕДКИ НЕТ",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
    }

    val transportSection: @Composable () -> Unit = {
        VisorText("СНАБЖЕНИЕ / ТРАНСПОРТ", style = VisorType.label, color = VisorColors.VesperaSecondary)
        VisorText(
            "ГРУЗЫ MTL / GAS / CRY И СНАБЖЕНИЕ КОЛОНИЙ · НЕ ВХОДИТ В БОЕВОЙ СТРОЙ",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
        if (transportAvailable.isEmpty()) {
            VisorText("НЕТ ТРАНСПОРТОВ НА ОРБИТЕ", style = VisorType.micro, color = VisorColors.TextDim)
        } else {
            transportAvailable.forEach { (ship, maxCount) ->
                FleetShipSelectorRow(
                    ship = ship,
                    selectedCount = selectedShips[ship] ?: 0,
                    maxCount = maxCount,
                    isFlagship = false,
                    accent = VisorColors.VesperaSecondary,
                    stats = listOf(
                        VisorIcons.CargoContainer to ship.stats.cargoCapacity,
                        VisorIcons.StatSpeed to ship.stats.speed,
                    ),
                    onUpdateCount = { next ->
                        selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                    },
                )
            }
        }
        PlanetStock(selectedOrigin.resources, accent)
        VisorText(
            "В ТРЮМЕ: ${formatAmount(cargoSelected)} / ${formatAmount(cargoCapacity)} · СВОБОДНО ${formatAmount(cargoFree)}",
            style = VisorType.micro,
            color = if (cargoFree <= 0.0 && cargoCapacity > 0) VisorColors.VesperaSecondary else VisorColors.TextDim,
        )
        VisorProgressBar(
            fraction = if (cargoCapacity > 0.0) (cargoSelected / cargoCapacity).toFloat() else 0f,
            fillColor = VisorColors.VesperaSecondary,
            height = 5.dp,
        )
        CargoStepperRow(
            label = "MTL",
            color = VisorColors.Metal,
            value = cargoMetal,
            step = 100.0,
            canAdd = cargoFree > 0.0 && selectedOrigin.resources.metal > cargoMetal,
            maxAddable = minOf(selectedOrigin.resources.metal, cargoMetal + cargoFree),
            onChange = { cargoMetal = it },
            accent = accent,
        )
        CargoStepperRow(
            label = "GAS",
            color = VisorColors.Gas,
            value = cargoGas,
            step = 100.0,
            canAdd = cargoFree > 0.0 && selectedOrigin.resources.gas > cargoGas,
            maxAddable = minOf(selectedOrigin.resources.gas, cargoGas + cargoFree),
            onChange = { cargoGas = it },
            accent = accent,
        )
        CargoStepperRow(
            label = "CRY",
            color = VisorColors.Crystals,
            value = cargoCrystal,
            step = 50.0,
            canAdd = cargoFree > 0.0 && selectedOrigin.resources.crystals > cargoCrystal,
            maxAddable = minOf(selectedOrigin.resources.crystals, cargoCrystal + cargoFree),
            onChange = { cargoCrystal = it },
            accent = accent,
        )
        // Тот же прогноз, что и в «ФЛОТ → ТРАНСПОРТ»: перелёт, разгрузка и возврат.
        val transportTimings = FleetLoadout.transportRunTimings(
            state = state,
            originPlanetId = selectedOrigin.id,
            targetPlanetId = targetPlanet.id,
            ships = selectedFleet,
        )
        if (transportTimings != null) {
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

    // [QA-04] Своя колония — это не бой: только переброска флота и транспорт,
    // без вкладок ШТУРМ / РАЗВЕДКА и боевых предупреждений.
    val deploySection: @Composable () -> Unit = {
        VisorText("ПЕРЕБРОСКА ФЛОТА НА СВОЮ КОЛОНИЮ", style = VisorType.label, color = accent)
        VisorText(
            "КОРАБЛИ И ДЕСАНТ ПЕРЕХОДЯТ НА ОРБИТУ ЦЕЛИ · БЕЗ БОЯ",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
        flagshipSection()
        if (escortAvailable.isEmpty()) {
            VisorText(
                "НЕТ ЭСКОРТА НА ОРБИТЕ · НОСИТЕЛЬ УЖЕ В ШАПКЕ ФЛОТА",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        } else {
            escortAvailable.forEach { (ship, maxCount) ->
                FleetShipSelectorRow(
                    ship = ship,
                    selectedCount = selectedShips[ship] ?: 0,
                    maxCount = maxCount,
                    isFlagship = false,
                    accent = accent,
                    stats = emptyList(),
                    onUpdateCount = { next ->
                        selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                    },
                )
            }
        }
        VisorText("ВРЕМЯ ПЕРЕЛЁТА: ${formatDuration(eta)}", style = VisorType.micro, color = VisorColors.TextDim)
        troopsSection()
    }

    val blockReason: String? = when {
        samePlanetBlocked -> "ЗАБЛОКИРОВАНО: НУЖНА ДРУГАЯ КОЛОНИЯ-ИСТОЧНИК"
        availableShips.isEmpty() -> "ЗАБЛОКИРОВАНО: НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}"
        isOwnTarget -> when (tabIndex) {
            0 -> if (selectedFleet.isEmpty()) "ВЫБЕРИТЕ КОРАБЛИ ДЛЯ ПЕРЕБРОСКИ" else null
            else -> when {
                transportSelectedFleet.isEmpty() ->
                    "ВЫБЕРИТЕ ТРАНСПОРТ · БЕЗ ТРАНСПОРТА ГРУЗ НЕ ПЕРЕВЕЗТИ"
                selectedFleet.isEmpty() -> "ВЫБЕРИТЕ КОРАБЛИ ДЛЯ ПЕРЕБРОСКИ"
                else -> null
            }
        }
        tabIndex == 1 -> if (spyFleet.isEmpty()) "ВЫБЕРИТЕ КОРАБЛЬ ДЛЯ РАЗВЕДКИ" else null
        tabIndex == 2 -> when {
            transportSelectedFleet.isEmpty() -> "ВЫБЕРИТЕ ТРАНСПОРТ · БЕЗ ТРАНСПОРТА ГРУЗ НЕ ПЕРЕВЕЗТИ"
            selectedFleet.isEmpty() -> "ВЫБЕРИТЕ КОРАБЛИ ДЛЯ ПЕРЕБРОСКИ"
            else -> null
        }
        targetPlanet.ownerId == null -> when {
            selectedFleet.isEmpty() -> "ВЫБЕРИТЕ КОРАБЛИ ДЛЯ КОЛОНИЗАЦИИ"
            !hasColonizeHull -> "ДЛЯ КОЛОНИЗАЦИИ НУЖЕН НОСИТЕЛЬ ИЛИ ТРАНСПОРТ"
            needsCarrierForColonize && !hasFlagship -> "ДЛЯ МЕЖСИСТЕМНОЙ КОЛОНИЗАЦИИ И ДЕСАНТА НУЖЕН НОСИТЕЛЬ"
            else -> null
        }
        underProtectorate -> "АТАКА ЗАБЛОКИРОВАНА: ВАШ ШТАБ НИЖЕ УР. $minCaptureHq"
        combatSelectedFleet.isEmpty() -> "ВЫБЕРИТЕ БОЕВОЙ СТРОЙ"
        !hasFlagship -> "АТАКА ЗАБЛОКИРОВАНА: НУЖЕН НОСИТЕЛЬ-ФЛАГМАН"
        else -> null
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Закреплённая шапка цели.
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(
                imageVector = VisorIcons.factionEmblem(owner?.faction ?: state.player.faction),
                tint = if (owner == null) VisorColors.TextDim else VisorColors.RivalAccent,
                size = 14.dp,
            )
            VisorText(
                liveTargetPlanet.name.uppercase(Locale.US),
                style = VisorType.label,
                color = VisorColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            if (underProtectorate) {
                VisorBadge(text = "ЩИТ НОВИЧКА", color = VisorColors.VesperaSecondary)
            }
        }
        VisorText(
            "${liveTargetPlanet.biome.displayName.uppercase(Locale.US)} · ОРБИТА ${liveTargetPlanet.orbit} · " +
                "ШТАБ УР. ${liveTargetPlanet.hqLevel} · ВЛАДЕЛЕЦ: ${if (isOwnTarget) state.player.nickname else owner?.nickname ?: "НЕЙТРАЛ"}",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
        VisorTabStrip(
            tabs = if (isOwnTarget) {
                listOf("ПЕРЕБРОСКА ФЛОТА" to null, "ТРАНСПОРТ" to null)
            } else {
                listOf("ШТУРМ" to null, "РАЗВЕДКА" to null, "ТРАНСПОРТ" to null)
            },
            selectedIndex = tabIndex.coerceAtMost(if (isOwnTarget) 1 else 2),
            accent = accent,
            onSelect = { tabIndex = it },
            height = 26.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            originChips()
            when {
                isOwnTarget && tabIndex == 0 -> deploySection()
                isOwnTarget -> transportSection()
                tabIndex == 0 -> strikeSection()
                tabIndex == 1 -> spySection()
                else -> transportSection()
            }
        }
        // Закреплённый низ: ровно одна основная кнопка и понятная причина блокировки.
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        if (blockReason != null) {
            VisorText(blockReason, style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
        }
        val launchLabel = when {
            isOwnTarget -> if (tabIndex == 0) "ПЕРЕБРОСКА" else "ТРАНСПОРТ"
            tabIndex == 1 -> "РАЗВЕДКА"
            tabIndex == 2 -> "ТРАНСПОРТ"
            targetPlanet.ownerId == null -> "КОЛОНИЗАЦИЯ"
            else -> "ОТПРАВИТЬ ФЛОТ · АТАКА"
        }
        VisorPrimaryButton(
            label = launchLabel,
            accent = accent,
            enabled = blockReason == null && canLaunch,
            onClick = {
                when {
                    isOwnTarget && tabIndex == 0 -> onLaunchMission(
                        selectedOrigin, MissionType.DEPLOY, selectedFleet, selectedTroops,
                        Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                    )
                    isOwnTarget -> onLaunchMission(
                        selectedOrigin, MissionType.TRANSPORT, selectedFleet, emptyMap(),
                        Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                    )
                    tabIndex == 1 -> onLaunchMission(
                        selectedOrigin, MissionType.SPY, spyFleet, emptyMap(), Resources(),
                    )
                    tabIndex == 2 -> onLaunchMission(
                        selectedOrigin,
                        MissionType.TRANSPORT,
                        selectedFleet,
                        emptyMap(),
                        Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                    )
                    targetPlanet.ownerId == null -> onLaunchMission(
                        selectedOrigin, MissionType.COLONIZE, selectedFleet, selectedTroops,
                        Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                    )
                    else -> onLaunchMission(
                        selectedOrigin, MissionType.ATTACK, combatSelectedFleet, selectedTroops, Resources(),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
        )
    }
}

/** Компактный шаг груза `− / + / MAX` для строки ресурса в транспортной вкладке. */
@Composable
private fun CargoStepperRow(
    label: String,
    color: Color,
    value: Double,
    step: Double,
    canAdd: Boolean,
    maxAddable: Double,
    onChange: (Double) -> Unit,
    accent: Color,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorText("$label: ${formatAmount(value)}", style = VisorType.micro, color = color)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "-",
                accent = accent,
                enabled = value > 0,
                onClick = { onChange((value - step).coerceAtLeast(0.0)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "+",
                accent = accent,
                enabled = canAdd,
                onClick = { onChange(minOf(value + step, maxAddable)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "ВСЕ",
                accent = accent,
                enabled = canAdd,
                onClick = { onChange(maxAddable) },
                modifier = Modifier.width(38.dp).height(22.dp),
            )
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
    // Мирный сигнал без носителя — только перехватчики; с носителем игрок
    // может отправить обычный боевой флот, если сам так решит.
    var peacefulCombatFleet by remember(anomaly.id) { mutableStateOf(false) }

    fun applyOriginDraft(origin: Planet) {
        if (peaceful && !peacefulCombatFleet) {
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
    // [DR-06] Без носителя на мирный сигнал допускаются строго перехватчики.
    val peacefulInterceptorShips = availableShips
        .filterKeys { FleetLoadout.isPeacefulSignalHull(it.hull) }
    val displayShips = if (peaceful && !peacefulCombatFleet) {
        peacefulInterceptorShips
    } else {
        FleetLoadout.combatShips(availableShips)
    }
    LaunchedEffect(selectedOrigin.id, displayShips) {
        val clamped = selectedShips.mapNotNull { (ship, count) ->
            val max = displayShips[ship] ?: 0
            val next = count.coerceAtMost(max)
            if (next > 0) ship to next else null
        }.toMap()
        if (clamped != selectedShips) selectedShips = clamped
    }

    val peacefulWithoutFlagship = peaceful && !peacefulCombatFleet
    val flagship = if (peacefulWithoutFlagship) {
        null
    } else {
        FleetLoadout.resolveFlagship(displayShips, flagships[selectedOrigin.id])
    }
    LaunchedEffect(selectedOrigin.id, flagship, peacefulWithoutFlagship) {
        if (!peacefulWithoutFlagship && flagship != null && flagship != flagships[selectedOrigin.id]) {
            onFlagshipChange(selectedOrigin.id, flagship)
        }
    }
    // Носитель всегда входит в боевой состав аномалии: он закреплён в шапке,
    // поэтому даже после переключений состава остаётся ровно 1.
    LaunchedEffect(selectedOrigin.id, flagship, peacefulWithoutFlagship) {
        if (!peacefulWithoutFlagship && flagship != null && (selectedShips[flagship] ?: 0) < 1) {
            selectedShips = selectedShips + (flagship to 1)
        }
    }

    val selectedFleet = selectedShips.filterValues { it > 0 }
    val canLaunch = displayShips.isNotEmpty() && selectedFleet.isNotEmpty()
    val hasCombatShip = selectedFleet.keys.any { it.hull != ShipClass.CARGO }
    val hasFlagship = MissionRules.hasFlagship(selectedFleet)
    // Счётчики эскорта без носителя на орбите неактивны: без флагмана лететь
    // на охраняемый сигнал нельзя, и кнопки не должны делать вид, что можно.
    val escortEnabled = peacefulWithoutFlagship || flagship != null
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
                    tint = if (peaceful) VisorColors.XylarAccent else VisorColors.PirateRaid,
                    size = 14.dp,
                )
                VisorText(anomaly.type.displayName.uppercase(Locale.US), style = VisorType.label, color = VisorColors.VesperaAccent)
            }
            VisorText(
                "ИСТЕКАЕТ: ${formatDuration(anomaly.expiresAt - now)} · ${if (peaceful) "МИРНЫЙ СИГНАЛ" else "РИСК ${anomaly.riskLevel} · ЭТАПОВ ${anomaly.stages}"}",
                style = VisorType.micro,
                color = if (peaceful) VisorColors.XylarAccent else VisorColors.TextDim,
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
                        else -> "ОЖИДАНИЕ"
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
                VisorText("МИРНЫЙ СИГНАЛ: ОХРАНЫ НЕТ", style = VisorType.micro, color = VisorColors.XylarAccent)
            } else {
                VisorText("ОХРАНА (${anomaly.guardFaction.displayName}): ${anomaly.guardFleet.values.sum()} КОР.", style = VisorType.micro, color = VisorColors.ProgressAttack)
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
                // [V11-05] Только ненулевые части награды — как в карточках контрактов.
                val rewardParts = buildList {
                    if (anomaly.rewardResources.metal > 0.5) add("${formatAmount(anomaly.rewardResources.metal)} MTL")
                    if (anomaly.rewardResources.gas > 0.5) add("${formatAmount(anomaly.rewardResources.gas)} GAS")
                    if (anomaly.rewardResources.crystals > 0.5) add("${formatAmount(anomaly.rewardResources.crystals)} CRY")
                    if (anomaly.guaranteedVoidCores > 0L) add("${anomaly.guaranteedVoidCores} VC")
                }
                VisorText(
                    "НАГРАДА: " + if (rewardParts.isEmpty()) "—" else rewardParts.joinToString(" · "),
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
                VisorText(
                    "БЕЗ НОСИТЕЛЯ ЛЕТЯТ ТОЛЬКО ПЕРЕХВАТЧИКИ — ЭТОГО ДЛЯ СБОРА ДОСТАТОЧНО",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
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
                    // [DR-06] Режим отряда: перехватчики без носителя либо боевой флот с ним.
                    val peacefulFlagShips = FleetLoadout.combatShips(availableShips)
                    val canUseCombatFleet = FleetLoadout.flagshipCandidates(peacefulFlagShips).isNotEmpty()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VisorChip(
                            label = "ПЕРЕХВАТЧИКИ",
                            selected = !peacefulCombatFleet,
                            accent = VisorColors.XylarAccent,
                            onClick = { peacefulCombatFleet = false },
                            modifier = Modifier.weight(1f),
                        )
                        VisorChip(
                            label = "С НОСИТЕЛЕМ",
                            selected = peacefulCombatFleet,
                            accent = accent,
                            enabled = canUseCombatFleet,
                            onClick = { peacefulCombatFleet = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    VisorText(
                        if (peacefulCombatFleet) {
                            "БОЕВОЙ ФЛОТ С НОСИТЕЛЕМ · БЕЗ НЕГО ВЫЛЕТ ЗАБЛОКИРОВАН"
                        } else {
                            "ОТРЯД ПЕРЕХВАТЧИКОВ · НОСИТЕЛЬ НЕ ТРЕБУЕТСЯ"
                        },
                        style = VisorType.micro,
                        color = VisorColors.XylarAccent,
                        maxLines = 2,
                    )
                    if (peaceful) {
                        // [QA-10] Страховка мирного сигнала.
                        VisorText(
                            "Без флагмана подходят только Перехватчики — флот вернётся с добычей",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 2,
                        )
                    }
                } else {
                    // [QA-02] Флагман закреплён в шапке ядра флота: его нельзя
                    // выкрутить минусом в 0/1, счётчики ниже — только эскорт.
                    val flagshipCandidates = FleetLoadout.flagshipCandidates(displayShips)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(VisorColors.VoidCores.copy(alpha = 0.08f), RoundedCornerShape(2.dp))
                            .border(1.dp, VisorColors.VoidCores.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorBadge(text = "★ НОСИТЕЛЬ · ФЛАГМАН", color = VisorColors.VoidCores)
                        VisorText(
                            flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (flagshipCandidates.size > 1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            flagshipCandidates.forEach { ship ->
                                VisorChip(
                                    label = "${ship.hull.displayName} ${ship.tier.name}",
                                    selected = ship == flagship,
                                    accent = VisorColors.VoidCores,
                                    onClick = {
                                        onFlagshipChange(selectedOrigin.id, ship)
                                        if ((selectedShips[ship] ?: 0) < 1) {
                                            selectedShips = selectedShips + (ship to 1)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                displayShips.filterKeys { it.hull != ShipClass.CARRIER }.forEach { (ship, maxCount) ->
                    FleetShipSelectorRow(
                        ship = ship,
                        selectedCount = selectedShips[ship] ?: 0,
                        maxCount = maxCount,
                        isFlagship = false,
                        accent = accent,
                        controlsEnabled = escortEnabled,
                        stats = shipStatReadouts(ship),
                        onUpdateCount = { next ->
                            selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                        },
                    )
                }
                VisorButton(
                    label = "АВТОПОДБОР",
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
            !peaceful && !hasFlagship -> "ЗАБЛОКИРОВАНО: НУЖЕН НОСИТЕЛЬ-ФЛАГМАН В СОСТАВЕ"
            !peaceful && !hasCombatShip -> "ЗАБЛОКИРОВАНО: НУЖЕН БОЕВОЙ КОРАБЛЬ"
            else -> null
        }
        if (anomalyHint != null) {
            VisorText(anomalyHint, style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
        }
        VisorButton(
            label = if (peaceful) "СБОР / ИССЛЕДОВАНИЕ" else "БОЕВОЙ ВЫЛЕТ (PvE)",
            accent = if (peaceful) VisorColors.XylarAccent else accent,
            enabled = canLaunch && !missingRequired && (peacefulWithoutFlagship || (hasFlagship && hasCombatShip)),
            onClick = { onRaid(selectedOrigin, selectedFleet) },
            modifier = Modifier.fillMaxWidth().height(26.dp),
        )
    }
}

/** [QA-10] Статы корабля иконками: корпус, урон, скорость. */
private fun shipStatReadouts(ship: ShipType): List<Pair<ImageVector, Double>> = listOf(
    VisorIcons.StatHull to ship.stats.hp,
    VisorIcons.StatDamage to ship.stats.damage,
    VisorIcons.StatSpeed to ship.stats.speed,
)

@Composable
private fun FleetShipSelectorRow(
    ship: ShipType,
    selectedCount: Int,
    maxCount: Int,
    isFlagship: Boolean,
    accent: Color,
    /** Иконки статов корабля: корпус / урон / скорость / груз. */
    stats: List<Pair<ImageVector, Double>> = emptyList(),
    /** Без носителя на орбите счётчики эскорта неактивны. */
    controlsEnabled: Boolean = true,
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
            if (stats.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    stats.forEach { (icon, value) ->
                        VisorStatReadout(icon, value, VisorColors.TextDim)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "-",
                accent = accent,
                enabled = controlsEnabled && selectedCount > 0,
                onClick = { onUpdateCount((selectedCount - 1).coerceAtLeast(0)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "+",
                accent = accent,
                enabled = controlsEnabled && selectedCount < maxCount,
                onClick = { onUpdateCount((selectedCount + 1).coerceAtMost(maxCount)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "ВСЕ",
                accent = accent,
                enabled = controlsEnabled && selectedCount < maxCount,
                onClick = { onUpdateCount(maxCount) },
                modifier = Modifier.width(38.dp).height(22.dp),
            )
        }
    }
}

/** Короткое русское название постройки для чипов и строк списка. */
fun shortName(type: BuildingType): String = when (type) {
    BuildingType.HQ -> "ШТАБ"
    BuildingType.METAL_MINE -> "МЕТАЛЛ"
    BuildingType.GAS_EXTRACTOR -> "ГАЗ"
    BuildingType.CRYSTAL_SYNTHESIZER -> "КРИСТАЛЛЫ"
    BuildingType.STORAGE -> "СКЛАД"
    BuildingType.SHIPYARD -> "ВЕРФЬ"
    BuildingType.BARRACKS -> "КАЗАРМЫ"
    BuildingType.SCANNER -> "СКАНЕР"
    BuildingType.TECH_LAB -> "ЛАБОРАТОРИЯ"
    BuildingType.TRADE_HUB -> "ТОРГОВЛЯ"
    BuildingType.ORBITAL_DEFENSE -> "ОБОРОНА"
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
        mission.targetAnomalyId != null -> "РЕЙД"
        else -> mission.missionType.displayName.uppercase(Locale.US)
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
                "ГРУЗ: ${formatAmount(mission.cargo.metal)} MTL · ${formatAmount(mission.cargo.gas)} GAS · ${formatAmount(mission.cargo.crystals)} CRY",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (isArrived) {
            val orbitRemainingMs = (mission.orbitEndsAt - now).coerceAtLeast(0L)
            val boostCost = state.balanceConfig.speedup.costForMs(orbitRemainingMs, SpeedupKind.MISSION)
            VisorPrimaryButton(
                label = formatMissionCompleteLabel(
                    missionType = mission.missionType,
                    remainingMs = orbitRemainingMs,
                    cost = boostCost,
                ),
                accent = if (boostCost > 0L) VisorColors.VoidCores else VisorColors.AegisAccent,
                enabled = state.player.voidCores >= boostCost,
                leading = if (boostCost > 0L) {
                    {
                        VisorIcon(
                            imageVector = VisorIcons.ResourceVoidCores,
                            tint = VisorColors.BgDeep,
                            size = 10.dp,
                        )
                    }
                } else {
                    null
                },
                onClick = onBoost,
                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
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
    /** Открыть общий центрированный `FlagshipRenameDialog` в полноэкранном модальном слое. */
    onRequestRenameFlagship: () -> Unit = {},
    /** Апгрейд MK1 → MK2 → MK3 на планете остановки. */
    onUpgradeFlagship: () -> Unit = {},
    /** Состояние носителя: повреждение аварийным варпом и прогресс ремонта. */
    flagshipCondition: com.voidalliances.core.model.FlagshipCondition? = null,
    /** Стоимость ремонта по тиру (MTL / GAS / CRY). */
    flagshipRepairCost: Resources = Resources(),
    /** Текущее игровое время для прогресса ремонта. */
    now: Long = 0L,
    /** Запуск ремонта повреждённого флагмана со склада планеты. */
    onRepairFlagship: () -> Unit = {},
    /** Остаток VC и правила ускорения капитального ремонта. */
    voidCores: Long = 0L,
    speedupRules: BalanceConfig.SpeedupRules = BalanceConfig.SpeedupRules(),
    onSpeedUpFlagshipRepair: (() -> Unit)? = null,
) {
    val activeShips = FleetLoadout.combatShips(planet.stationedFleet)
    val totalShips = activeShips.values.sum()
    val hasCarrier = activeShips.keys.any { it.hull == ShipClass.CARRIER }
    val troopCap = activeShips.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count }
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
            text = if (hasCarrier) "★ НОСИТЕЛЬ" else "ПАТРУЛЬ",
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
        // Ветеранский ранг: бейдж, прогресс до следующего ранга и бонусы.
        val veteranXp = flagshipCondition?.veteranXp ?: 0
        VisorBadge(
            text = FlagshipVeterancy.badgeText(veteranXp),
            color = VisorColors.VoidCores,
        )
        if (FlagshipVeterancy.nextRankXp(veteranXp) != null) {
            VisorProgressBar(
                fraction = FlagshipVeterancy.progress(veteranXp),
                fillColor = VisorColors.VoidCores,
                height = 3.dp,
            )
        }
        VisorText(
            FlagshipVeterancy.bonusLine(veteranXp),
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )
        // [BTL-03] Повреждённый флагман: ремонт и блокировка боевых вылетов.
        if (flagshipCondition != null && flagshipCondition.damaged) {
            val underRepair = flagshipCondition.isUnderRepair(now)
            VisorBadge(
                text = if (underRepair) "РЕМОНТ В ПРОЦЕССЕ" else "ТРЕБУЕТСЯ РЕМОНТ",
                color = VisorColors.Warning,
            )
            VisorProgressBar(
                fraction = flagshipCondition.repairProgress(now),
                fillColor = VisorColors.Warning,
                height = 4.dp,
            )
            if (underRepair) {
                val repairRemainingMs = (flagshipCondition.repairCompletesAt - now).coerceAtLeast(0L)
                val speedupCost = speedupRules.costForMs(repairRemainingMs, SpeedupKind.FLAGSHIP_REPAIR)
                VisorText(
                    "ГОТОВ ЧЕРЕЗ ${formatDuration(repairRemainingMs)} · " +
                        "БОЕВЫЕ ВЫЛЕТЫ ЗАБЛОКИРОВАНЫ",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                )
                if (onSpeedUpFlagshipRepair != null) {
                    VisorSecondaryButton(
                        label = formatSpeedupLabel(speedupCost),
                        accent = if (speedupCost > 0L) VisorColors.VoidCores else VisorColors.Warning,
                        enabled = voidCores >= speedupCost,
                        leading = if (speedupCost > 0L) {
                            {
                                VisorIcon(
                                    imageVector = VisorIcons.ResourceVoidCores,
                                    tint = VisorColors.VoidCores,
                                    size = 10.dp,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = onSpeedUpFlagshipRepair,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
                    )
                }
            } else {
                val affordable = planet.resources.covers(flagshipRepairCost)
                VisorText(
                    "РЕМОНТ: MTL ${flagshipRepairCost.metal.toLong()} · GAS ${flagshipRepairCost.gas.toLong()} · " +
                        "CRY ${flagshipRepairCost.crystals.toLong()}",
                    style = VisorType.micro,
                    color = if (affordable) VisorColors.TextPrimary else VisorColors.TextSecondary,
                    maxLines = 2,
                )
                VisorPrimaryButton(
                    label = "РЕМОНТИРОВАТЬ",
                    onClick = onRepairFlagship,
                    enabled = affordable,
                    accent = VisorColors.Warning,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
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
                    label = "НАЗВАТЬ",
                    accent = accent,
                    onClick = onRequestRenameFlagship,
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
                    label = "НАЗВАТЬ",
                    accent = accent,
                    onClick = onRequestRenameFlagship,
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
        // [QA-12] Трюма у носителя нет: эскорт и десант без ресурсной метрики.
        VisorText(
            "ДЕСАНТНЫХ МЕСТ: ${formatAmount(troopCap)} · КАЗАРМА: $garrisonCount",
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

/**
 * Демо-планета для `@Preview` ключевых состояний дровера: пустой слот,
 * Верфь с идущей стройкой и карточка «БАЗА → ИНФО».
 */
private fun previewDrawerPlanet(now: Long = 1_700_000_000_000L): Planet = Planet(
    id = "pl_1",
    systemId = "sys_1",
    ownerId = "p1",
    name = "Helios Prime",
    biome = Biome.TERRAN,
    resources = Resources(metal = 4_200.0, gas = 2_100.0, crystals = 640.0),
    slots = listOf(
        BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2),
        BuildingSlot(slotId = 1, type = BuildingType.SHIPYARD, level = 1, upgradeCompletesAt = now + 120_000L),
        BuildingSlot(slotId = 2),
        BuildingSlot(slotId = 3, type = BuildingType.METAL_MINE, level = 3, integrity = 72),
    ),
    stationedFleet = mapOf(
        ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 3,
        ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
    ),
    garrison = mapOf(TroopType.INFANTRY to 12),
    orbit = 2,
)

/** [DR-01] Пустой слот: чипы построек, предпросмотр и кнопка подтверждения. */
@Preview(
    name = "Drawer Empty Slot 800x360 (1.0x font)",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Preview(
    name = "Drawer Empty Slot 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewDrawerEmptySlot800x360() {
    val now = 1_700_000_000_000L
    val planet = remember { previewDrawerPlanet(now) }
    Box(Modifier.fillMaxSize().background(VisorColors.Void).padding(8.dp)) {
        Column(Modifier.align(Alignment.CenterEnd).width(340.dp)) {
            SlotActionContent(
                planet = planet,
                slot = planet.slots.first { it.type == null },
                now = now,
                voidCores = 40,
                accent = VisorColors.AccentPrimary,
                onStartUpgrade = {},
                onSpeedUp = {},
            )
        }
    }
}

/** [DR-02] Верфь с идущей стройкой: шкала прогресса и кнопка ускорения. */
@Preview(
    name = "Drawer Shipyard 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewDrawerShipyard800x360() {
    val now = 1_700_000_000_000L
    val planet = remember { previewDrawerPlanet(now) }
    Box(Modifier.fillMaxSize().background(VisorColors.Void).padding(8.dp)) {
        Column(Modifier.align(Alignment.CenterEnd).width(340.dp)) {
            SlotActionContent(
                planet = planet,
                slot = planet.slots.first { it.type == BuildingType.SHIPYARD },
                now = now,
                voidCores = 40,
                accent = VisorColors.AccentPrimary,
                onStartUpgrade = {},
                onSpeedUp = {},
            )
        }
    }
}

/** [UX-05] Карточка «БАЗА → ИНФО»: 800×360 при 1.0× и 1.3× шрифте. */
@Preview(
    name = "Drawer Planet Info 800x360 (1.0x font)",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Preview(
    name = "Drawer Planet Info 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewDrawerPlanetInfo800x360() {
    val now = 1_700_000_000_000L
    val planet = remember { previewDrawerPlanet(now) }
    Box(Modifier.fillMaxSize().background(VisorColors.Void).padding(8.dp)) {
        ActionDrawer(
            visible = true,
            accent = VisorColors.AccentPrimary,
            scrollable = false,
            headerTitle = planet.name.uppercase(Locale.US),
            headerBadge = "ПОВР. 1",
            headerBadgeColor = VisorColors.Warning,
            headerIcon = VisorIcons.factionEmblem(Faction.AEGIS),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            PlanetActionContent(
                planet = planet,
                faction = Faction.AEGIS,
                now = now,
                lastBattleId = null,
                accent = VisorColors.AccentPrimary,
                onOpenReplay = {},
                onRepairSlot = {},
                onRepairAll = {},
            )
        }
    }
}

/**
 * [P16] Карточка раскрытой пиратской цитадели в межзвёздном пространстве.
 *
 * Показывает силу охраны, трофеи и таймер исчезновения. Кнопка отправляет
 * боевой флот с флагманом с выбранной колонии: состав — носитель и все
 * боевые корабли на орбите (транспорт в штурме не участвует).
 */
@Composable
fun CitadelActionContent(
    state: GameState,
    citadel: PirateCitadel,
    now: Long,
    accent: Color,
    onAttack: (Planet) -> Unit,
    onClose: () -> Unit = {},
) {
    val candidates = state.planets.filter { planet ->
        planet.ownerId == state.player.id &&
            planet.stationedFleet.any { (ship, count) -> count > 0 && ship.hull == ShipClass.CARRIER }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText(
            "МЕЖЗВЁЗДЬЕ · СИЛА ОХРАНЫ ${citadel.powerTier} · ДО ИСЧЕЗНОВЕНИЯ ${formatDuration((citadel.expiresAtMs - now).coerceAtLeast(0L))}",
            style = VisorType.micro,
            color = VisorColors.PirateRaid,
            maxLines = 2,
        )
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.PirateRaid.copy(alpha = 0.10f), RoundedCornerShape(2.dp))
                        .border(1.dp, VisorColors.PirateRaid.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                        .padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.FactionPirates, tint = VisorColors.PirateRaid, size = 13.dp)
                        VisorText(
                            citadel.name.uppercase(Locale.US),
                            style = VisorType.label,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    VisorStatWell(modifier = Modifier.fillMaxWidth()) {
                        HudResourceReadout(VisorIcons.ResourceMetal, citadel.rewardMetal, VisorColors.Metal, 11.dp)
                        HudResourceReadout(VisorIcons.ResourceGas, citadel.rewardGas, VisorColors.Gas, 11.dp)
                        HudResourceReadout(VisorIcons.ResourceCrystal, citadel.rewardCrystal, VisorColors.Crystals, 11.dp)
                    }
                    VisorText(
                        "ТРОФЕИ · +${citadel.rewardVc} VC · +${citadel.bonusFlagshipXp} XP ФЛАГМАНА",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                    VisorText(
                        "Нужен флагман. Охрана сильнее обычной аномалии.",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 2,
                    )
                }
            }
            if (candidates.isEmpty()) {
                item {
                    VisorText(
                        "Нет готового флагмана на орбите колонии",
                        style = VisorType.micro,
                        color = VisorColors.Danger,
                        maxLines = 2,
                    )
                }
            }
            items(candidates.size) { index ->
                val planet = candidates[index]
                val ships = planet.stationedFleet.filterKeys { it.hull != ShipClass.CARGO }
                val shipCount = ships.values.sum()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                        .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    VisorText(
                        "${planet.name.uppercase(Locale.US)} · $shipCount КОР.",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 1,
                    )
                    VisorPrimaryButton(
                        label = "ШТУРМОВАТЬ ЦИТАДЕЛЬ",
                        accent = VisorColors.PirateRaid,
                        enabled = shipCount > 0,
                        onClick = { onAttack(planet) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                    )
                }
            }
        }
        VisorSecondaryButton(
            label = "ЗАКРЫТЬ",
            accent = accent,
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
        )
    }
}
