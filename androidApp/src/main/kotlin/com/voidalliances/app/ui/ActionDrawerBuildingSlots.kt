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
import com.voidalliances.core.economy.PlanetBuildingRules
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
import com.voidalliances.core.model.summarizeBarracksQueue
import com.voidalliances.core.model.summarizeShipyardQueue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.ui.hud.HudPressSurface
import java.util.Locale

@Composable
fun SlotActionContent(
    planet: Planet,
    slot: BuildingSlot,
    now: Long,
    voidCores: Long,
    accent: Color,
    onStartUpgrade: (BuildingType) -> Unit,
    onSpeedUp: () -> Unit,
    onBuildShip: (ShipType, Int) -> Unit = { _, _ -> },
    /** [V65d-1] Мгновенный VisorToast после успешного заказа партии кораблей. */
    onShipQueued: (String) -> Unit = {},
    onSpeedUpShipOrder: (String) -> Unit = {},
    onBuildTroop: (TroopType, Int) -> Unit = { _, _ -> },
    /** [V65h-2] Мгновенный VisorToast после найма десанта. */
    onTroopQueued: (String) -> Unit = {},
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
    /** [V43] Скрывает кнопку `УЛУЧШИТЬ` в прокрутке: её место занимает закреплённая внизу панели. */
    showUpgradeButton: Boolean = true,
    /** [V63k] Истина, если улучшение ШТАБА (`3 → 4`) снимет активную защиту новичка. */
    rookieShieldLiftsOnHqUpgrade: Boolean = false,
    /** [V64a-02] Фракция владельца колонии для точного расчёта добычи `Economy.productionPerSecond`. */
    faction: Faction = Faction.AEGIS,
) {
    // [V11-07] Заголовок слота (с номером) и `[ X ]` закреплены в шапке
    // `ActionDrawer` снаружи прокрутки, а склад планеты виден в верхнем HUD.
    // Две дублирующие строки убраны — предпросмотр и кнопка ПОСТРОИТЬ влезают
    // на 800×360 без прокрутки.
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    // [V65d-1/V65h-2] Верфь, торговля и казармы: основное действие сверху, метаданные улучшения — сворачиваемая плашка.
    val isProductionSlot = slot.type == BuildingType.SHIPYARD ||
        slot.type == BuildingType.TRADE_HUB ||
        slot.type == BuildingType.BARRACKS
    var upgradeMetaExpanded by remember(slot.slotId, planet.id) { mutableStateOf(!isProductionSlot) }
    // Лаборатория и потолки уровней одинаковы для стройки и апгрейда этого слота.
    val slotTechLabLevel = planet.slots
        .filter { it.type == BuildingType.TECH_LAB }
        .maxOfOrNull { it.effectiveLevel } ?: 0
    val planetProduction = Economy.productionPerSecond(planet, faction, balanceConfig, techTree)
    if (slot.type == BuildingType.SHIPYARD && slot.level >= 1) {
        ShipyardProductionContent(
            planet = planet,
            slot = slot,
            now = now,
            voidCores = voidCores,
            accent = accent,
            localResources = localResources,
            empireFlagshipCount = empireFlagshipCount,
            flagshipLimit = flagshipLimit,
            balanceConfig = balanceConfig,
            techTree = techTree,
            onBuildShip = onBuildShip,
            onSpeedUpShipOrder = onSpeedUpShipOrder,
            onClearError = onClearError,
            onShipQueued = onShipQueued,
        )
    }
    if (slot.type == BuildingType.TRADE_HUB && slot.level >= 1) {
        TradeHubExchangeContent(
            planet = planet,
            slot = slot,
            accent = accent,
            balanceConfig = balanceConfig,
        )
    }
    if (slot.type == BuildingType.BARRACKS && slot.level >= 1) {
        BarracksProductionContent(
            planet = planet,
            slot = slot,
            now = now,
            voidCores = voidCores,
            accent = accent,
            localResources = localResources,
            balanceConfig = balanceConfig,
            techTree = techTree,
            onBuildTroop = onBuildTroop,
            onTroopQueued = onTroopQueued,
            onSpeedUpTroopOrder = onSpeedUpTroopOrder,
        )
    }
    if (isProductionSlot) {
        val metaCap = PlanetBuildingRules.levelCap(planet, slot.type!!, balanceConfig)
        val metaShape = RoundedCornerShape(4.dp)
        HudPressSurface(
            onClick = { upgradeMetaExpanded = !upgradeMetaExpanded },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp)
                .clip(metaShape)
                .background(VisorColors.SurfaceElevated.copy(alpha = 0.85f), metaShape)
                .border(1.dp, VisorColors.BorderSubtle, metaShape),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(VisorIcons.buildingIcon(slot.type!!), tint = accent, size = 12.dp)
                VisorText(
                    "Улучшение · Ур. ${slot.level} / $metaCap",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                VisorText(
                    if (upgradeMetaExpanded) "▴ Свернуть" else "▾ Показать",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
    if (!isProductionSlot || upgradeMetaExpanded) {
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
            val cost = balanceConfig.speedup.costForMs(remaining, SpeedupKind.STANDARD, upgradeTotalMs)
            val etaClock = formatCompletionClock(remaining, now)
            VisorText(
                "СТРОЙКА УР. $upgradeTargetLevel · ОСТАЛОСЬ ${formatDuration(remaining)}",
                style = VisorType.label,
                color = VisorColors.VesperaAccent,
                maxLines = 2,
            )
            if (etaClock.isNotEmpty()) {
                VisorText(
                    etaClock,
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 1,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Реальная шкала хода стройки вместо пустой широкой рамки.
                androidx.compose.runtime.key(planet.id, slot.slotId, slot.level, complete) {
                    VisorProgressBar(
                        fraction = progress,
                        modifier = Modifier.weight(1f),
                        fillColor = VisorColors.AccentHighlight,
                        height = 7.dp,
                    )
                }
                VisorText(
                    "${(progress * 100).toInt()}%",
                    style = VisorType.micro,
                    color = accent,
                )
            }
            VisorPrimaryButton(
                label = formatSpeedupLabel(cost),
                accent = if (cost > 0L) VisorColors.VoidCores else accent,
                enabled = voidCores >= cost,
                leading = if (cost > 0L) {
                    {
                        VisorIcon(
                            imageVector = VisorIcons.ResourceVoidCores,
                            tint = VisorColors.HudAmber,
                            size = 10.dp,
                        )
                    }
                } else {
                    null
                },
                onClick = onSpeedUp,
                modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
            )
        }
    } else if (slot.type != null) {
        val levelCap = PlanetBuildingRules.levelCap(planet, slot.type, balanceConfig)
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
                    .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(6.dp))
                    .border(0.8.dp, Color(0xFF264359).copy(alpha = 0.32f), RoundedCornerShape(6.dp))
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
                        .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(6.dp))
                        .border(0.8.dp, Color(0xFF264359).copy(alpha = 0.32f), RoundedCornerShape(6.dp))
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
        val blockedByHq = !atOrAboveCap &&
            PlanetBuildingRules.requiresHqLevel(planet, slot.type) &&
            targetLevel > planet.hqLevel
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
        VisorText(
            sentenceCase(effect.description),
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 8,
            overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
        )
        VisorText("Сейчас: ${effect.current}", style = VisorType.micro, color = accent, maxLines = 2)
        if (!blockedByCap) {
            VisorText("След. ур.: ${effect.next}", style = VisorType.micro, color = VisorColors.VesperaAccent, maxLines = 2)
            // Стоимость платится со склада этой планеты, а не из общего котла.
            val hasRes = localResources.covers(cost)
            VisorText(
                "Стоимость: ${formatAmount(cost.metal)} MTL · ${formatAmount(cost.gas)} GAS · ${formatAmount(cost.crystals)} CRY",
                style = VisorType.micro,
                color = if (hasRes) VisorColors.TextDim else VisorColors.ProgressAttack,
                maxLines = 2,
            )
            if (!hasRes) {
                val waitHint = if (!blockedByHq) {
                    computeResourceWaitHint(cost, localResources, planetProduction, now)
                } else {
                    null
                }
                if (waitHint != null) {
                    VisorText(
                        waitHint.text,
                        style = VisorType.micro,
                        color = if (waitHint.isWarning) VisorColors.Warning else VisorColors.TextSecondary,
                        maxLines = 2,
                    )
                } else {
                    VisorText(
                        "Не хватает ресурсов на складе планеты. Перевези их флотом.",
                        style = VisorType.micro,
                        color = VisorColors.ProgressAttack,
                    )
                }
            }
            VisorText("Время: ${formatDuration(seconds * 1000L)}", style = VisorType.micro, color = VisorColors.TextDim)
            if (blockedByHq) {
                VisorText("ТРЕБУЕТСЯ ШТАБ УР. $targetLevel", style = VisorType.micro, color = VisorColors.VesperaAccent)
            }
            if (slot.type == BuildingType.HQ && rookieShieldLiftsOnHqUpgrade) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.Warning.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                        .border(1.dp, VisorColors.Warning.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ShieldDefense, tint = VisorColors.Warning, size = 12.dp)
                        VisorText(
                            "ЗАЩИТА НОВИЧКА БУДЕТ СНЯТА",
                            style = VisorType.micro,
                            color = VisorColors.Warning,
                            maxLines = 1,
                        )
                    }
                    VisorText(
                        "После улучшения ШТАБА до ур. $targetLevel на внешние колонии смогут совершать налёты пираты (родная система под защитой).",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 3,
                    )
                }
            }
            if (showUpgradeButton) {
                VisorButton(
                    label = when {
                        slot.damaged -> "СНАЧАЛА РЕМОНТ"
                        else -> "УЛУЧШИТЬ · УР. $targetLevel"
                    },
                    accent = accent,
                    enabled = !slot.damaged && !blockedByHq && hasRes,
                    onClick = { onStartUpgrade(slot.type) },
                    // [A1] Кнопка не тоньше `30 dp`: нижняя кромка прокрутки
                    // больше не срезает её наполовину.
                    modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
                )
            }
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
            if (showUpgradeButton) {
                VisorButton(
                    label = if (slot.damaged) "СНАЧАЛА РЕМОНТ" else "МАКС. УР. $levelCap",
                    accent = accent,
                    enabled = false,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
                    // [QA-08] Заблокированная кнопка потолка остаётся читаемой.
                    disabledLabelColor = VisorColors.TextSecondary,
                )
            }
        }
    } else {
        // Свободный слот принимает только разрешённые планетой постройки:
        // лимит слотов, уникальность зданий, лимит шахт и орбитальная платформа газового гиганта.
        val types = PlanetBuildingRules.allowedBuildTypes(planet, balanceConfig)
        // [V65d-1] Компактная 2-колоночная вертикальная сетка карточек выбора постройки.
        var selectedBuildType by remember(slot.slotId, planet.id) {
            mutableStateOf<BuildingType?>(types.firstOrNull())
        }
        VisorText("Выберите постройку", style = VisorType.micro, color = accent)
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            types.chunked(2).forEach { rowTypes ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowTypes.forEach { type ->
                        val selected = type == selectedBuildType
                        val cardCost = Economy.upgradeCost(type, 0)
                        val cardShape = RoundedCornerShape(4.dp)
                        HudPressSurface(
                            onClick = { selectedBuildType = type },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(cardShape)
                                .background(
                                    if (selected) VisorColors.AccentSoftFill.copy(alpha = 0.90f)
                                    else VisorColors.Surface.copy(alpha = 0.80f),
                                    cardShape,
                                )
                                .border(
                                    if (selected) 1.2.dp else 1.dp,
                                    if (selected) VisorColors.BorderActive else VisorColors.BorderSubtle,
                                    cardShape,
                                ),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.buildingIcon(type),
                                    tint = buildingRoleColor(type),
                                    size = 13.dp,
                                )
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                ) {
                                    VisorText(
                                        shortName(type),
                                        style = VisorType.micro,
                                        color = if (selected) VisorColors.TextPrimary else VisorColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    VisorText(
                                        "${formatAmount(cardCost.metal)}/${formatAmount(cardCost.gas)}/${formatAmount(cardCost.crystals)}",
                                        style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                                        color = VisorColors.TextDim,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    if (rowTypes.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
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
            val blockedByHq = PlanetBuildingRules.requiresHqLevel(planet, previewType) && planet.hqLevel < 1
            val canAfford = localResources.covers(buildCost)
            VisorPanelShell(
                accent = accent,
                contentPadding = PaddingValues(5.dp),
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
                // [V62e-3] Описание эффекта выводится полностью, без обрезки
                // «усиливает ...» у Орбитальной обороны и других построек.
                VisorText(
                    "${buildEffect.current} · ${sentenceCase(buildEffect.description)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 4,
                    overflow = TextOverflow.Clip,
                )
                VisorText(
                    "${formatAmount(buildCost.metal)} MTL · ${formatAmount(buildCost.gas)} GAS · ${formatAmount(buildCost.crystals)} CRY",
                    style = VisorType.micro,
                    color = if (canAfford) VisorColors.TextPrimary else VisorColors.ProgressAttack,
                    maxLines = 3,
                    overflow = TextOverflow.Clip,
                )
                if (blockedByHq) {
                    VisorText(
                        "СНАЧАЛА ПОСТРОЙТЕ ШТАБ",
                        style = VisorType.micro,
                        color = VisorColors.ProgressAttack,
                        maxLines = 2,
                        overflow = TextOverflow.Clip,
                    )
                } else if (!canAfford) {
                    val waitHint = computeResourceWaitHint(buildCost, localResources, planetProduction, now)
                    VisorText(
                        waitHint?.text ?: "НЕ ХВАТАЕТ РЕСУРСОВ НА СКЛАДЕ ПЛАНЕТЫ",
                        style = VisorType.micro,
                        color = if (waitHint?.isWarning == true) VisorColors.Warning else VisorColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Clip,
                    )
                }
                VisorGlassButton(
                    label = "ПОСТРОИТЬ",
                    accent = accent,
                    enabled = !blockedByHq && canAfford,
                    onClick = { onStartUpgrade(previewType) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                )
            }
        }
    }

    }  // close metadata gate

    // Орбитальная оборона: строительство турелей с выбором партии 1/5/10.
    if (slot.type == BuildingType.ORBITAL_DEFENSE && slot.level >= 1) {
        val orbitalCap = PlanetBuildingRules.levelCap(planet, BuildingType.ORBITAL_DEFENSE, balanceConfig)
        val queuedTurrets = planet.orbitalDefenseBuildQueue.sumOf { it.remainingCount }
        val remainingOrbitalCapacity = (orbitalCap - slot.level - queuedTurrets).coerceAtLeast(0)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText("ОРБИТАЛЬНАЯ ОБОРОНА · ТУРЕЛИ", style = VisorType.label, color = accent)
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
                val orderTotalMs = (Economy.orbitalDefenseBuildSeconds(slot.level, order.remainingCount, techTree) * 1000L)
                    .coerceAtLeast(1_000L)
                val coreCost = balanceConfig.speedup.costForMs(rem, SpeedupKind.STANDARD, orderTotalMs)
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

/**
 * [V65d-1] Верфь: основное действие сверху, партия ×1/×5/×10, компактные
 * 2-строчные карточки кораблей и схлопнутая очередь через `summarizeShipyardQueue`.
 */
@Composable
private fun ShipyardProductionContent(
    planet: Planet,
    slot: BuildingSlot,
    now: Long,
    voidCores: Long,
    accent: Color,
    localResources: Resources,
    empireFlagshipCount: Int,
    flagshipLimit: Int,
    balanceConfig: BalanceConfig,
    techTree: TechTreeState,
    onBuildShip: (ShipType, Int) -> Unit,
    onSpeedUpShipOrder: (String) -> Unit,
    onClearError: () -> Unit,
    onShipQueued: (String) -> Unit,
) {
    val maxYardLevel = planet.slots
        .filter { it.type == BuildingType.SHIPYARD }
        .maxOfOrNull { it.level } ?: slot.level
    val techLabLevel = planet.slots
        .filter { it.type == BuildingType.TECH_LAB }
        .maxOfOrNull { it.level } ?: 0
    var selectedTier by remember { mutableStateOf(ShipTier.MK1) }
    var batchCount by remember { mutableStateOf(1) }
    val queuedCount = planet.shipBuildQueue.sumOf { it.remainingCount.coerceAtLeast(0) }

    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorText(
            "Верфь · заказ кораблей",
            style = VisorType.label,
            color = accent,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (queuedCount > 0) {
            VisorBadge(text = "ОЧЕРЕДЬ ×$queuedCount", color = VisorColors.VesperaAccent)
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        ShipTier.entries.forEach { tier ->
            val active = tier == selectedTier
            val reqLevel = ShipyardRules.shipyardLevelRequired(tier)
            val reqLab = ShipyardRules.techLabLevelRequired(tier)
            VisorChip(
                label = "${tier.name}${
                    when {
                        maxYardLevel < reqLevel -> " · В$reqLevel"
                        techLabLevel < reqLab -> " · Л$reqLab"
                        else -> ""
                    }
                }",
                selected = active,
                accent = accent,
                onClick = {
                    selectedTier = tier
                    onClearError()
                },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
            )
        }
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorText("Партия", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 1)
        listOf(1, 5, 10).forEach { count ->
            VisorChip(
                label = "×$count",
                selected = batchCount == count,
                accent = accent,
                onClick = { batchCount = count },
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 1.dp),
                modifier = Modifier.weight(1f).heightIn(min = 22.dp),
            )
        }
    }

    val reqYardLevel = ShipyardRules.shipyardLevelRequired(selectedTier)
    val reqLabLevel = ShipyardRules.techLabLevelRequired(selectedTier)
    val tierUnlocked = maxYardLevel >= reqYardLevel && techLabLevel >= reqLabLevel
    val flagshipCapReached = empireFlagshipCount >= flagshipLimit
    val flagshipsOnOrbit = planet.stationedFleet.entries.sumOf { (ship, count) ->
        if (ship.hull == ShipClass.CARRIER && count > 0) count else 0
    }
    VisorText(
        "Флагманы: $empireFlagshipCount / $flagshipLimit · на орбите $flagshipsOnOrbit" +
            if (flagshipCapReached) " · лимит достигнут" else "",
        style = VisorType.micro,
        color = if (flagshipCapReached) VisorColors.VesperaSecondary else VisorColors.TextDim,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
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
        val cost = Economy.shipCost(shipType, batchCount)
        val buildSec = Economy.shipBuildSeconds(shipType, techLabLevel)
        val totalSec = buildSec * batchCount
        val canAfford = localResources.covers(cost)
        val blockedByFlagshipCap = hull == ShipClass.CARRIER && flagshipCapReached
        val tacticalRoleHint = when (hull) {
            ShipClass.INTERCEPTOR -> "Разведчик · ×1.6 по истребителям"
            ShipClass.FIGHTER -> "Эскорт · ×1.6 по бомбардировщикам"
            ShipClass.BOMBER -> "Удар · ×1.8 по носителям и ПВО"
            ShipClass.CARRIER -> "Флагман, ангар и десант · ×1.5 по перехватчикам"
            ShipClass.CARGO -> "Перевозка ресурсов · не участвует в бою"
        }
        val capacityText = when (hull) {
            ShipClass.CARRIER -> " · десант ${formatAmount(shipType.stats.troopCapacity)}"
            ShipClass.CARGO -> " · трюм ${formatAmount(FleetLoadout.cargoCapacity(mapOf(shipType to 1)))}"
            else -> ""
        }
        val shipBlockReason = when {
            maxYardLevel < reqYardLevel -> "Нужна верфь ур. $reqYardLevel (есть $maxYardLevel)"
            techLabLevel < reqLabLevel -> "Нужна лаборатория ур. $reqLabLevel (есть $techLabLevel)"
            blockedByFlagshipCap -> "Лимит флагманов достигнут ($empireFlagshipCount / $flagshipLimit)"
            !canAfford -> buildString {
                append("Не хватает: ")
                val missing = buildList {
                    if (localResources.metal < cost.metal) add("MTL")
                    if (localResources.gas < cost.gas) add("GAS")
                    if (localResources.crystals < cost.crystals) add("CRY")
                }
                append(missing.joinToString(" / ").ifEmpty { "ресурсов" })
            }
            else -> null
        }
        val cardShape = RoundedCornerShape(3.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .background(Color.White.copy(alpha = 0.03f), cardShape)
                .border(1.dp, VisorColors.Hairline, cardShape)
                .padding(horizontal = 5.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.shipSilhouette(hull),
                    tint = if (hull == ShipClass.CARRIER) VisorColors.VoidCores else accent,
                    size = 13.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    VisorText(
                        "${hull.displayName} ${selectedTier.name}",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    VisorText(
                        tacticalRoleHint,
                        style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                        color = VisorColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                        onClearError()
                        onBuildShip(shipType, batchCount)
                        onShipQueued("В очередь: ${shipType.hull.displayName} ×$batchCount")
                    },
                    modifier = Modifier.widthIn(min = 82.dp).heightIn(min = 22.dp),
                )
            }
            VisorText(
                "${formatAmount(cost.metal)} MTL · ${formatAmount(cost.gas)} GAS · " +
                    "${formatAmount(cost.crystals)} CRY · ${formatDuration(totalSec * 1000L)} · " +
                    "HP ${shipType.stats.hp} / УРОН ${shipType.stats.damage} / СК ${shipType.stats.speed}$capacityText",
                style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                color = if (canAfford) VisorColors.TextDim else VisorColors.ProgressAttack,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (shipBlockReason != null) {
                VisorText(
                    shipBlockReason,
                    style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                    color = if (maxYardLevel >= reqYardLevel && techLabLevel < reqLabLevel) {
                        VisorColors.VesperaAccent
                    } else {
                        VisorColors.ProgressAttack
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (planet.shipBuildQueue.isNotEmpty()) {
        val groups = summarizeShipyardQueue(planet.shipBuildQueue, now)
        val sortedOrders = planet.shipBuildQueue.sortedBy { it.completesAt }
        VisorText("Очередь верфи", style = VisorType.micro, color = VisorColors.TextPrimary)
        groups.forEach { group ->
            val order = sortedOrders.firstOrNull { it.shipType.blueprint == group.shipType.blueprint }
            val remMs = (order?.completesAt?.minus(now) ?: 0L).coerceAtLeast(0L)
            val orderTotalMs = (Economy.shipBuildSeconds(group.shipType, techLabLevel) *
                (order?.remainingCount ?: group.count).toLong() * 1000L).coerceAtLeast(1_000L)
            val coreCost = balanceConfig.speedup.costForMs(remMs, SpeedupKind.STANDARD, orderTotalMs)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    "${group.shipType.hull.displayName} ×${group.count} · ${formatQueueMmSs(group.nextRemainingSec)}",
                    style = VisorType.micro,
                    color = VisorColors.VesperaAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                VisorSecondaryButton(
                    label = formatSpeedupLabel(coreCost, compact = true),
                    accent = if (coreCost > 0L) VisorColors.VoidCores else accent,
                    enabled = order != null && voidCores >= coreCost,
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
                    onClick = { order?.let { onSpeedUpShipOrder(it.orderId) } },
                    modifier = Modifier.widthIn(min = 80.dp).heightIn(min = 22.dp),
                )
            }
        }
    }
}

/**
 * [V65h-2] Казармы: блок найма десанта сверху, метаданные улучшения — в сворачиваемой плашке.
 * Очередь схлопывается через `summarizeBarracksQueue`; при найме показывается `VisorToast`.
 */
@Composable
private fun BarracksProductionContent(
    planet: Planet,
    slot: BuildingSlot,
    now: Long,
    voidCores: Long,
    accent: Color,
    localResources: Resources,
    balanceConfig: BalanceConfig,
    techTree: TechTreeState,
    onBuildTroop: (TroopType, Int) -> Unit,
    onTroopQueued: (String) -> Unit,
    onSpeedUpTroopOrder: (String) -> Unit,
) {
    val barracksLevel = planet.slots
        .filter { it.type == BuildingType.BARRACKS }
        .maxOfOrNull { it.level } ?: slot.level
    val techLabLevel = planet.slots
        .filter { it.type == BuildingType.TECH_LAB }
        .maxOfOrNull { it.level } ?: 0
    val queuedCount = planet.troopBuildQueue.sumOf { it.remainingCount.coerceAtLeast(0) }
    val queueGroups = summarizeBarracksQueue(planet.troopBuildQueue, now)
    val sortedOrders = planet.troopBuildQueue.sortedBy { it.completesAt }

    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorText(
            "Казармы · найм десанта",
            style = VisorType.label,
            color = accent,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (queuedCount > 0) {
            VisorBadge(text = "ОЧЕРЕДЬ ×$queuedCount", color = VisorColors.VesperaAccent)
        }
    }
    // [V65h-2] Компактный бейдж активной очереди прямо вверху блока найма.
    queueGroups.firstOrNull()?.let { first ->
        VisorText(
            "В найме: ${first.troopType.displayName} ×${first.count} · ${formatQueueMmSs(first.nextRemainingSec)}",
            style = VisorType.micro,
            color = VisorColors.VesperaAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    TroopType.entries.forEach { troop ->
        val cost1 = TroopCatalog.cost(troop, 1)
        val buildSec = TroopCatalog.buildSeconds(troop)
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
                            onClick = {
                                onBuildTroop(troop, count)
                                onTroopQueued("В найм: ${troop.displayName} ×$count")
                            },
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
    if (queueGroups.isNotEmpty()) {
        VisorText("ОЧЕРЕДЬ КАЗАРМ", style = VisorType.micro, color = VisorColors.TextPrimary)
        queueGroups.forEach { group ->
            val firstOrder = sortedOrders.firstOrNull { it.troopType == group.troopType }
            val perUnitMs = (TroopCatalog.buildSeconds(group.troopType).toDouble() / (1.0 + 0.1 * techLabLevel))
                .toLong().coerceAtLeast(1L) * 1000L
            val orderTotalMs = (perUnitMs * (firstOrder?.remainingCount ?: group.count).toLong())
                .coerceAtLeast(1_000L)
            val coreCost = balanceConfig.speedup.costForMs(
                (firstOrder?.completesAt?.minus(now) ?: 0L).coerceAtLeast(0L),
                SpeedupKind.STANDARD,
                orderTotalMs,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    "${group.troopType.displayName} ×${group.count} · ${formatQueueMmSs(group.nextRemainingSec)}",
                    style = VisorType.micro,
                    color = VisorColors.VesperaAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                VisorSecondaryButton(
                    label = formatSpeedupLabel(coreCost, compact = true),
                    accent = if (coreCost > 0L) VisorColors.VoidCores else accent,
                    enabled = firstOrder != null && voidCores >= coreCost,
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
                    onClick = { firstOrder?.let { onSpeedUpTroopOrder(it.orderId) } },
                    modifier = Modifier.widthIn(min = 82.dp).heightIn(min = 22.dp),
                )
            }
        }
    }
}

/** [V65d-1] Торговля: сводка автообмена ресурсами сверху, метаданные улучшения ниже. */
@Composable
private fun TradeHubExchangeContent(
    planet: Planet,
    slot: BuildingSlot,
    accent: Color,
    balanceConfig: BalanceConfig,
) {
    val tradeLevel = planet.slots
        .filter { it.type == BuildingType.TRADE_HUB }
        .sumOf { it.effectiveLevel }
        .coerceAtLeast(slot.effectiveLevel.coerceAtLeast(1))
    val effect = BuildingEffects.describe(
        type = BuildingType.TRADE_HUB,
        level = slot.effectiveLevel.coerceAtLeast(1),
        hqLevel = planet.hqLevel,
        techLabLevel = planet.techLabLevel,
        tradeHubLevel = tradeLevel,
        config = balanceConfig,
    )
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Surface.copy(alpha = 0.80f), RoundedCornerShape(4.dp))
            .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(VisorIcons.BuildingTradeHub, tint = buildingRoleColor(BuildingType.TRADE_HUB), size = 13.dp)
            VisorText(
                "Торговля · автообмен ресурсов",
                style = VisorType.label,
                color = accent,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            VisorBadge(text = "УР. ${slot.level}", color = accent)
        }
        VisorText(effect.current, style = VisorType.micro, color = VisorColors.TextPrimary, maxLines = 2)
        VisorText(
            sentenceCase(effect.description),
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** [V65d-1] Секунды очереди в формате `MM:SS`. */
internal fun formatQueueMmSs(totalSec: Long): String {
    val sec = totalSec.coerceAtLeast(0L)
    val m = sec / 60L
    val s = sec % 60L
    return String.format(Locale.US, "%02d:%02d", m, s)
}

private data class ResourceWaitHint(
    val text: String,
    val isWarning: Boolean,
)

/**
 * [V64a-02] Авто-расчёт ожидания ресурсов для постройки/апгрейда слота
 * по текущей добыче колонии (`Economy.productionPerSecond`).
 */
private fun computeResourceWaitHint(
    cost: Resources,
    stock: Resources,
    productionPerSec: Resources,
    nowMs: Long,
): ResourceWaitHint? {
    val defM = (cost.metal - stock.metal).coerceAtLeast(0.0)
    val defG = (cost.gas - stock.gas).coerceAtLeast(0.0)
    val defC = (cost.crystals - stock.crystals).coerceAtLeast(0.0)
    if (defM <= 0.0 && defG <= 0.0 && defC <= 0.0) return null

    val zeroRateMissing = buildList {
        if (defM > 0.0 && productionPerSec.metal <= 0.0) add("MTL")
        if (defG > 0.0 && productionPerSec.gas <= 0.0) add("GAS")
        if (defC > 0.0 && productionPerSec.crystals <= 0.0) add("CRY")
    }
    if (zeroRateMissing.isNotEmpty()) {
        return ResourceWaitHint(
            text = "Нет добычи ${zeroRateMissing.joinToString("/")} — постройте добычу или доставьте транспортом",
            isWarning = true,
        )
    }

    var maxSec = 0.0
    if (defM > 0.0) maxSec = maxOf(maxSec, defM / productionPerSec.metal)
    if (defG > 0.0) maxSec = maxOf(maxSec, defG / productionPerSec.gas)
    if (defC > 0.0) maxSec = maxOf(maxSec, defC / productionPerSec.crystals)
    val waitSec = kotlin.math.ceil(maxSec).toLong().coerceAtLeast(1L)
    val text = if (waitSec > 86_400L) {
        val days = waitSec / 86_400L
        val hours = (waitSec % 86_400L) / 3_600L
        "Накопится через ~${days}д ${hours}ч"
    } else {
        val durationStr = formatWaitDuration(waitSec)
        val etaClock = formatCompletionClock(waitSec * 1000L, nowMs)
        if (etaClock.isNotEmpty()) "Накопится через ~$durationStr · $etaClock"
        else "Накопится через ~$durationStr"
    }
    return ResourceWaitHint(text = text, isWarning = false)
}

private fun formatWaitDuration(totalSec: Long): String {
    val h = totalSec / 3_600L
    val m = (totalSec % 3_600L) / 60L
    val s = totalSec % 60L
    return when {
        h > 0L -> "${h}ч ${m}м"
        m > 0L -> "${m}м"
        else -> "${s}с"
    }
}
