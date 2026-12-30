package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.combat.CombatOddsRules
import com.voidalliances.core.combat.CombatOddsEstimate
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.PlanetBuildingRules
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlanetIntelView
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ScoutFreshness
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.resolvePlanetIntelView
import com.voidalliances.core.model.summarizeBarracksQueue
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.app.ui.hud.HudChip
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudAssetBg
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.hudBuildingIconRes
import com.voidalliances.app.ui.hud.HudPressSurface
import com.voidalliances.app.ui.hud.HudTabs
import com.voidalliances.app.ui.hud.LocalHudChromeV41
import com.voidalliances.app.ui.hud.V41ActionButton
import com.voidalliances.app.ui.hud.V41HudTabs
import com.voidalliances.app.ui.hud.TunerTarget
import com.voidalliances.app.ui.hud.tunerTarget
import com.voidalliances.app.ui.hud.HudText
import com.voidalliances.app.ui.hud.hudPanel
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** [V44c] Скругление карточек шторки `БАЗЫ` — из `HUD & 3D TUNER` (`МЕНЮ`). */
@Composable
private fun drawerCardRadius(): Dp =
    com.voidalliances.app.ui.hud.LocalHudTuner.current.drawerCardRadiusDp.dp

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
    /** [V65d-1] Быстрый запрос транспорта на эту колонию (ФЛОТ → ТРАНСПОРТ с целью). */
    onRequestTransport: (() -> Unit)? = null,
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
    /** Показывать ли подзаголовок биома/орбиты/ШТАБа (отключается во вкладке БАЗА -> ИНФО). */
    showSubtitle: Boolean = true,
) {
    val damagedSlots = planet.slots.filter { CaptureDamage.needsRepair(it) }
    val damagedCount = damagedSlots.size
    val orbitalDefenseLevel = planet.slots
        .filter { it.type == BuildingType.ORBITAL_DEFENSE }
        .sumOf { it.effectiveLevel }
    // Название планеты и бейдж состояния уже закреплены в шапке `ActionDrawer`
    // снаружи прокрутки — здесь не дублируем строку с именем колонии.
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (showSubtitle) {
        VisorText(
            "${planet.biome.displayName.uppercase(Locale.US)} · ОРБИТА ${planet.orbit} · ШТАБ УР. ${planet.hqLevel}" +
                if (orbitalDefenseLevel > 0) " · ОБОРОНА УР. $orbitalDefenseLevel" else "",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
    }
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f),
        contentPadding = PaddingValues(top = 4.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
    item {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    // [V65h-2] Кнопки управления и запроса транспорта — на первом экране, без обрезки.
    if (onOpenBase != null || onRequestTransport != null) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onOpenBase != null) {
                VisorButton(
                    label = "УПРАВЛЯТЬ БАЗОЙ",
                    accent = accent,
                    onClick = onOpenBase,
                    modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                )
            }
            if (onRequestTransport != null) {
                VisorButton(
                    label = "ЗАПРОСИТЬ ТРАНСПОРТ",
                    accent = VisorColors.VesperaSecondary,
                    onClick = onRequestTransport,
                    modifier = Modifier.weight(1.4f).heightIn(min = 28.dp),
                )
            }
        }
    }
    val production = Economy.productionPerSecond(planet, faction, balanceConfig, techTree)
    val storageCap = Economy.storageCapacity(planet)
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(drawerCardRadius()))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(drawerCardRadius()))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // [V40-04] Правая метка `ЛИМИТ` остаётся внутри панели на 800x360:
            // левая подпись забирает свободную ширину и режется, а не выдавливает соседа.
            VisorText(
                "СКЛАД И ДОБЫЧА В ЧАС",
                style = VisorType.micro,
                color = accent,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            VisorText("ЛИМИТ ${formatAmount(storageCap)}", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 1)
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
        PlanetRatingBlock(
            planet = planet,
            faction = faction,
            config = balanceConfig,
            modifier = Modifier.fillMaxWidth()
        )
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
                .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(drawerCardRadius()))
                .border(1.dp, VisorColors.Hairline, RoundedCornerShape(drawerCardRadius()))
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = statusColor, size = 12.dp)
                VisorText(
                    "ВАРП-МАЯК",
                    style = VisorType.label,
                    color = accent,
                    maxLines = 1,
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
                        maxLines = 3,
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
                        maxLines = 3,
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
                .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(drawerCardRadius()))
                .border(0.8.dp, Color(0xFF2E526B).copy(alpha = 0.32f), RoundedCornerShape(drawerCardRadius()))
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
                        .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(drawerCardRadius()))
                        .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(drawerCardRadius()))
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
    // [17a] Переброска флота и транспорта больше не дублируются в карточке
    // колонии: обе отправки живут строго во вкладке «ФЛОТ» панели БАЗЫ.
    if (onOpenFleetTroops != null) {
        VisorButton(
            label = "ФЛОТ И ДЕСАНТ",
            accent = VisorColors.VesperaSecondary,
            onClick = onOpenFleetTroops,
            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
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
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(drawerCardRadius()))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(drawerCardRadius()))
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
            summarizeBarracksQueue(planet.troopBuildQueue, now).forEach { group ->
                VisorText(
                    "${group.troopType.displayName} × ${group.count} · ${formatQueueMmSs(group.nextRemainingSec)}",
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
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
    /** [17a] Стартовая вкладка: своя колония — 0 ПЕРЕБРОСКА / 1 ТРАНСПОРТ. */
    initialTabIndex: Int = 0,
    onOpenShipyard: ((planetId: String) -> Unit)? = null,
    onOpenFleet: (() -> Unit)? = null,
    /** [V63k] Быстрое перебазирование носителя на тыловую колонию с десантом (через DEPLOY). */
    onRelocateCarrier: ((originPlanetId: String, targetPlanetId: String, flagship: ShipType) -> Unit)? = null,
    /** [V65d-1] Перелистывание планет текущей системы стрелками `<` / `>` в шапке. */
    onSwitchTarget: ((Planet) -> Unit)? = null,
    /** [V66b-2] Текущее игровое время для расчёта свежести разведки и активных аномалий. */
    now: Long = state.serverTimestamp,
    /** [V66b-2] 1-тап отправка разведчика без закрытия карточки и без смены вкладки. */
    onQuickScout: ((Planet, Map<ShipType, Int>) -> Unit)? = null,
    /** [V66b-2] Короткое уведомление `VisorToast` после 1-тап разведки. */
    onReconNotice: ((String) -> Unit)? = null,
    /** [V66b-2] Переход фокуса с газового гиганта на активную газовую аномалию в системе. */
    onFocusAnomaly: ((SpaceAnomaly) -> Unit)? = null,
    /** [V67b] 1-тап выгрузка 1 лёгкого корабля из ангара флагмана на орбиту этой колонии. */
    onUnloadOneFromFlagship: ((planetId: String, flagship: ShipType, ship: ShipType) -> Unit)? = null,
) {
    // [DR-04] Одна колонка с вкладками вместо тесной двухколоночной сетки:
    // чипы колоний, кнопки MAX и правый край больше не обрезаются.
    val ownedPlanetIds = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.map { it.id }.toSet()
    }
    val liveTargetPlanet = state.planet(targetPlanet.id) ?: targetPlanet
    val isOwnTarget = liveTargetPlanet.id in ownedPlanetIds || liveTargetPlanet.ownerId == state.player.id
    val isGasGiantTarget = liveTargetPlanet.biome == Biome.GAS_GIANT || PlanetBuildingRules.isGasGiant(liveTargetPlanet)
    val isPulsarDebrisTarget = liveTargetPlanet.isPulsarDebris ||
        state.system(liveTargetPlanet.systemId)?.starClass == StarClass.PULSAR
    val isColonizeTarget = !isOwnTarget && liveTargetPlanet.ownerId == null && !isGasGiantTarget && !isPulsarDebrisTarget
    val owner = liveTargetPlanet.ownerId?.let { state.playerById(it) }
    val planetIntelEntry = state.planetIntel[liveTargetPlanet.id]
    val intelBucket = if (isOwnTarget || planetIntelEntry == null) 0L else now / 5_000L
    val intelView: PlanetIntelView? = remember(
        liveTargetPlanet,
        planetIntelEntry,
        state.player.id,
        state.alliances,
        intelBucket,
    ) {
        resolvePlanetIntelView(state, liveTargetPlanet.id, now)
    }
    val isFriendlyTarget = isOwnTarget || (intelView?.friendly == true)
    val isHostileTarget = !isFriendlyTarget && liveTargetPlanet.ownerId != null && !isGasGiantTarget && !isPulsarDebrisTarget
    val commanderLevel = remember(state.planets, state.techTree, state.contracts.standings, state.player) {
        CommanderProgression.level(state)
    }
    val colonyLimit = CommanderProgression.maxColoniesForLevel(commanderLevel)
    val ownedColoniesCount = ownedPlanetIds.size
    val colonyLimitReached = isColonizeTarget && ownedColoniesCount >= colonyLimit
    val minCaptureHq = state.balanceConfig.capture.minimumHqLevel
    // Протекторат ограничивает игрока, а не цель: пока ШТАБ игрока ниже порога,
    // PvP-атаки недоступны. NPC-планеты и свои планеты не блокируются.
    val ownHq = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.maxOfOrNull { it.hqLevel } ?: 0
    }
    val underProtectorate = owner != null && !isOwnTarget && ownHq < minCaptureHq

    // [V66b-2] GOFA-модель: газовый гигант — чистая компактная инфо-карточка без штурма, колонизации и слотов.
    if (isGasGiantTarget) {
        val systemPlanets = remember(state.planets, liveTargetPlanet.systemId) {
            state.planets.filter { it.systemId == liveTargetPlanet.systemId }.sortedBy { it.orbit }
        }
        val targetIndex = systemPlanets.indexOfFirst { it.id == liveTargetPlanet.id }
        val prevTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
            systemPlanets[(targetIndex - 1 + systemPlanets.size) % systemPlanets.size]
        } else null
        val nextTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
            systemPlanets[(targetIndex + 1) % systemPlanets.size]
        } else null
        val activeGasAnomaly = remember(state.anomalies, liveTargetPlanet.systemId, now) {
            state.anomalies.firstOrNull {
                it.systemId == liveTargetPlanet.systemId &&
                    it.type == AnomalyType.GAS_ANOMALY &&
                    it.isActiveAt(now)
            }
        }
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onSwitchTarget != null && prevTarget != null) {
                    VisorPressableBox(
                        onClick = { onSwitchTarget(prevTarget) },
                        accent = VisorColors.ActionBorder,
                        shape = CutCornerShape(4.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.width(22.dp).height(26.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            VisorText("<", style = VisorType.label, color = VisorColors.TextPrimary)
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    VisorText(
                        "Газовый гигант · Колонизация невозможна",
                        style = VisorType.label,
                        color = VisorColors.Gas,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    VisorText(
                        "ОРБИТА ${liveTargetPlanet.orbit}",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 1,
                    )
                }
                if (onSwitchTarget != null && nextTarget != null) {
                    VisorPressableBox(
                        onClick = { onSwitchTarget(nextTarget) },
                        accent = VisorColors.ActionBorder,
                        shape = CutCornerShape(4.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.width(22.dp).height(26.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            VisorText(">", style = VisorType.label, color = VisorColors.TextPrimary)
                        }
                    }
                }
            }
            VisorPanelShell(
                accent = VisorColors.Gas,
                containerAlpha = 0.86f,
                contentPadding = PaddingValues(9.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                VisorText(
                    "Орбитальный ориентир · Повышенная активность газовых аномалий",
                    style = VisorType.body,
                    color = VisorColors.TextPrimary,
                    maxLines = 3,
                )
                Spacer(Modifier.height(4.dp))
                VisorText(
                    if (activeGasAnomaly != null) {
                        "В системе обнаружена активная газовая аномалия — отправьте флот на сбор GAS."
                    } else {
                        "Новые аномалии периодически появляются в секторе."
                    },
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 3,
                )
            }
            Spacer(Modifier.weight(1f))
            if (activeGasAnomaly != null && onFocusAnomaly != null) {
                VisorPrimaryButton(
                    label = "К ГАЗОВОЙ АНОМАЛИИ",
                    accent = VisorColors.Gas,
                    onClick = { onFocusAnomaly(activeGasAnomaly) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                )
            }
        }
        return
    }

    // [V66c] Пульсарные системы — честные рейдовые зоны без колонизации, штурма и застройки.
    if (isPulsarDebrisTarget) {
        val systemPlanets = remember(state.planets, liveTargetPlanet.systemId) {
            state.planets.filter { it.systemId == liveTargetPlanet.systemId }.sortedBy { it.orbit }
        }
        val targetIndex = systemPlanets.indexOfFirst { it.id == liveTargetPlanet.id }
        val prevTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
            systemPlanets[(targetIndex - 1 + systemPlanets.size) % systemPlanets.size]
        } else null
        val nextTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
            systemPlanets[(targetIndex + 1) % systemPlanets.size]
        } else null
        val activePulsarAnomaly = remember(state.anomalies, liveTargetPlanet.systemId, now) {
            state.anomalies.firstOrNull {
                it.systemId == liveTargetPlanet.systemId && it.isActiveAt(now)
            }
        }
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onSwitchTarget != null && prevTarget != null) {
                    VisorPressableBox(
                        onClick = { onSwitchTarget(prevTarget) },
                        accent = VisorColors.ActionBorder,
                        shape = CutCornerShape(4.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.width(22.dp).height(26.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            VisorText("<", style = VisorType.label, color = VisorColors.TextPrimary)
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    VisorText(
                        "Пульсарный обломок · Колонизация невозможна",
                        style = VisorType.label,
                        color = VisorColors.AccentHighlight,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    VisorText(
                        "ОРБИТА ${liveTargetPlanet.orbit} · ${liveTargetPlanet.biome.displayName.uppercase(Locale.US)}",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 1,
                    )
                }
                if (onSwitchTarget != null && nextTarget != null) {
                    VisorPressableBox(
                        onClick = { onSwitchTarget(nextTarget) },
                        accent = VisorColors.ActionBorder,
                        shape = CutCornerShape(4.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.width(22.dp).height(26.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            VisorText(">", style = VisorType.label, color = VisorColors.TextPrimary)
                        }
                    }
                }
            }
            VisorPanelShell(
                accent = VisorColors.AccentHighlight,
                containerAlpha = 0.86f,
                contentPadding = PaddingValues(9.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                VisorText(
                    "Смертельный радиационный фон пульсара · Рейдовая зона с повышенной активностью аномалий",
                    style = VisorType.body,
                    color = VisorColors.TextPrimary,
                    maxLines = 3,
                )
                Spacer(Modifier.height(4.dp))
                VisorText(
                    if (activePulsarAnomaly != null) {
                        "В секторе активна аномалия «${activePulsarAnomaly.type.displayName}» — можно сразу отправить рейд."
                    } else {
                        "Новые аномалии периодически появляются в секторе."
                    },
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 3,
                )
            }
            Spacer(Modifier.weight(1f))
            if (activePulsarAnomaly != null && onFocusAnomaly != null) {
                VisorPrimaryButton(
                    label = "К АНОМАЛИИ СЕКТОРА",
                    accent = VisorColors.AccentHighlight,
                    onClick = { onFocusAnomaly(activePulsarAnomaly) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                )
            }
        }
        return
    }

    // При переброске на свою планету исключаем саму цель из источников вылета.
    val selectableOrigins = if (isOwnTarget) {
        originOptions.filter { it.id != targetPlanet.id }.ifEmpty { originOptions }
    } else {
        originOptions
    }
    var selectedOriginId by remember(targetPlanet.id, originPlanet.id) {
        mutableStateOf(
            FleetLoadout.resolveReadyOrigin(
                state = state,
                originOptions = originOptions,
                fallbackOrigin = originPlanet,
                targetSystemId = targetPlanet.systemId,
                excludePlanetId = if (isOwnTarget) targetPlanet.id else null,
                preferTransports = isOwnTarget && initialTabIndex == 1,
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
    // [V40-03] Загруженный ангар флагмана: эти эскорты уже списаны с орбиты
    // в `flagshipLoads`, но летят вместе с носителем. Считаем их доступными
    // и сразу подставляем в счётчики, а не сбрасываем в 0.
    val loadedEscorts = state.flagshipLoads
        .firstOrNull { it.planetId == selectedOrigin.id && it.flagship == flagship }
        ?.escorts.orEmpty()
        .filterKeys { FlagshipHangar.isHangarCapable(it) }
        .filterValues { it > 0 }
    LaunchedEffect(selectedOrigin.id, flagship, loadedEscorts) {
        if (flagship != null) {
            var next = selectedShips
            var changed = false
            if ((next[flagship] ?: 0) < 1) {
                next = next + (flagship to 1)
                changed = true
            }
            loadedEscorts.forEach { (ship, count) ->
                if ((next[ship] ?: 0) < count) {
                    next = next + (ship to count)
                    changed = true
                }
            }
            if (changed) selectedShips = next
        }
    }
    // Живые счётчики кораблей: орбита планеты + загруженный ангар флагмана.
    val countersShips = availableShips.toMutableMap().apply {
        loadedEscorts.forEach { (ship, count) -> put(ship, (get(ship) ?: 0) + count) }
    }
    LaunchedEffect(selectedOrigin.id, countersShips, flagship, loadedEscorts) {
        val clampedShips = FleetLoadout.clampEscortSelection(
            selected = selectedShips,
            available = countersShips,
            flagship = flagship,
            required = loadedEscorts,
        )
        if (clampedShips != selectedShips) {
            selectedShips = clampedShips
        }
    }
    val selectedFleet = selectedShips.filterValues { it > 0 }
    val systemPlanets = remember(state.planets, liveTargetPlanet.systemId) {
        state.planets.filter { it.systemId == liveTargetPlanet.systemId }.sortedBy { it.orbit }
    }
    val combatAvailable = FleetLoadout.combatShips(availableShips)
    val transportAvailable = FleetLoadout.transportShips(availableShips)
    val transportsInTransit = remember(state.fleets, state.player.id) {
        state.fleets
            .filter { it.ownerId == state.player.id && it.missionType == MissionType.TRANSPORT }
            .sumOf { mission -> FleetLoadout.transportShips(mission.ships).values.sum() }
    }
    val combatSelectedFleet = FleetLoadout.combatShips(selectedFleet)
    val transportSelectedFleet = FleetLoadout.transportShips(selectedFleet)
    // [V65d-1 / V66b-2 / V67c] Живая оценка шансов боя (`CombatOddsRules`) в `remember`.
    val defenderFaction = owner?.faction ?: Faction.PIRATES
    val effectiveFreshness = if (isFriendlyTarget) ScoutFreshness.FRESH else (intelView?.freshness ?: ScoutFreshness.NONE)
    val planetCombatOdds: CombatOddsEstimate? = remember(
        isOwnTarget,
        isColonizeTarget,
        liveTargetPlanet,
        combatSelectedFleet,
        selectedTroops,
        state.player.faction,
        defenderFaction,
        state.techTree,
        effectiveFreshness,
    ) {
        when {
            isOwnTarget || isColonizeTarget || combatSelectedFleet.isEmpty() -> null
            else -> CombatOddsRules.estimatePlanetAssault(
                planet = liveTargetPlanet,
                attackerShips = combatSelectedFleet,
                attackerTroops = selectedTroops,
                attackerFaction = state.player.faction,
                defenderFaction = defenderFaction,
                attackerTech = state.techTree,
                scoutFreshness = effectiveFreshness,
            )
        }
    }
    // [QA-02] Носитель не участвует в выборе счётчиков `− / + / MAX` ни в одном
    // режиме вылета: он закреплён в шапке ядра флота (штурм, аномалия, переброска).
    val escortAvailable = combatAvailable.filterKeys { it.hull != ShipClass.CARRIER }
        .toMutableMap()
        .apply {
            loadedEscorts.forEach { (ship, count) ->
                if (ship.hull != ShipClass.CARRIER) put(ship, (get(ship) ?: 0) + count)
            }
        }
    // [V67b] Разведка летит без носителя, поэтому считает СТРОГО свободные корабли
    // на орбите (`stationedFleet`), не смешивая с эскортом внутри `flagshipLoads`.
    val freeScoutAvailable = combatAvailable.filterKeys { it.hull != ShipClass.CARRIER }
    var selectedSpyShips by remember(targetPlanet.id, selectedOrigin.id) {
        val fastest = freeScoutAvailable.keys
            .sortedWith(compareByDescending<ShipType> { it.stats.speed }.thenBy { it.id })
            .firstOrNull()
        mutableStateOf<Map<ShipType, Int>>(if (fastest != null) mapOf(fastest to 1) else emptyMap())
    }
    LaunchedEffect(selectedOrigin.id, freeScoutAvailable) {
        val clamped = selectedSpyShips
            .mapNotNull { (ship, count) ->
                val max = freeScoutAvailable[ship] ?: 0
                val kept = count.coerceIn(0, max)
                if (kept > 0) ship to kept else null
            }
            .toMap()
        val next = if (clamped.isEmpty() && freeScoutAvailable.isNotEmpty()) {
            val fastest = freeScoutAvailable.keys
                .sortedWith(compareByDescending<ShipType> { it.stats.speed }.thenBy { it.id })
                .first()
            mapOf(fastest to 1)
        } else {
            clamped
        }
        if (next != selectedSpyShips) selectedSpyShips = next
    }
    // [V67b] Кандидат на 1-тап выгрузку из ангара Флагмана на орбите выбранной колонии.
    val hangarScoutCandidate: Pair<ShipType, ShipType>? = remember(state.flagshipLoads, selectedOrigin.id) {
        state.flagshipLoads
            .filter { it.planetId == selectedOrigin.id }
            .flatMap { load ->
                load.escorts.entries
                    .filter { (ship, count) ->
                        count > 0 && (ship.hull == ShipClass.INTERCEPTOR || ship.hull == ShipClass.FIGHTER)
                    }
                    .map { (ship, _) -> load.flagship to ship }
            }
            .sortedWith(
                compareBy<Pair<ShipType, ShipType>> { it.second.hull != ShipClass.INTERCEPTOR }
                    .thenByDescending { it.second.stats.speed }
                    .thenBy { it.second.id }
            )
            .firstOrNull()
    }
    val spyFleet = selectedSpyShips
        .filterValues { it > 0 }
        .filterKeys { (freeScoutAvailable[it] ?: 0) > 0 }
    val samePlanetBlocked = isOwnTarget && selectedOrigin.id == targetPlanet.id
    val canLaunch = !samePlanetBlocked && availableShips.isNotEmpty() && selectedFleet.isNotEmpty()
    val hasFlagship = MissionRules.hasFlagship(combatSelectedFleet)
    val isInterSystem = selectedOrigin.systemId != targetPlanet.systemId
    val hasSelectedTroops = selectedTroops.values.any { it > 0 }
    val needsCarrierForColonize = isInterSystem || hasSelectedTroops
    val hasColonizeHull = selectedFleet.keys.any { it.hull == ShipClass.CARRIER || it.hull == ShipClass.CARGO }

    val fleetPower = selectedFleet.entries.sumOf { (ship, count) -> ship.stats.damage * count }
    val cargoCapacity = FleetLoadout.cargoCapacity(selectedFleet)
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
    var tabIndex by remember(liveTargetPlanet.id, initialTabIndex) {
        mutableStateOf(initialTabIndex.coerceIn(0, if (isOwnTarget) 1 else 2))
    }
    LaunchedEffect(isOwnTarget) {
        if (isOwnTarget && tabIndex > 1) tabIndex = 0
    }
    val bodyScroll = rememberScrollState()
    LaunchedEffect(tabIndex, liveTargetPlanet.id) {
        bodyScroll.scrollTo(0)
    }

    val deadEndActions: @Composable () -> Unit = {
        if (onOpenShipyard != null || onOpenFleet != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onOpenShipyard != null) {
                    VisorSecondaryButton(
                        label = "К ВЕРФИ",
                        accent = accent,
                        onClick = { onOpenShipyard(selectedOrigin.id) },
                        modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                    )
                }
                if (onOpenFleet != null) {
                    VisorSecondaryButton(
                        label = "ФЛОТ",
                        accent = VisorColors.AccentPrimary,
                        onClick = onOpenFleet,
                        modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                    )
                }
            }
        }
    }

    val originChips: @Composable () -> Unit = {
        if (selectableOrigins.size > 1) {
            VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.label, color = accent)
            // [V65h-2] Полные имена планет без обрезки (`KEPLER DRIF`) —
            // чипы идут вертикально на всю ширину панели.
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                selectableOrigins.forEach { origin ->
                    val originShipCount = when {
                        (isOwnTarget && tabIndex == 1) || (!isOwnTarget && tabIndex == 2) ->
                            FleetLoadout.transportShips(origin.stationedFleet).values.sum()
                        !isOwnTarget && tabIndex == 1 ->
                            FleetLoadout.combatShips(origin.stationedFleet)
                                .filterKeys { it.hull != ShipClass.CARRIER }
                                .values.sum()
                        else -> FleetLoadout.combatShips(origin.stationedFleet).values.sum()
                    }
                    VisorChip(
                        label = "${origin.name.uppercase(Locale.US)} · $originShipCount",
                        selected = origin.id == selectedOrigin.id,
                        accent = accent,
                        onClick = {
                            if (origin.id != selectedOriginId) {
                                selectedOriginId = origin.id
                                applyOriginDraft(origin)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                    )
                }
            }
        }
    }

    val flagshipSection: @Composable () -> Unit = {
        val flagshipCandidates = FleetLoadout.flagshipCandidates(combatAvailable)
        if (flagshipCandidates.isEmpty()) {
            VisorText(
                "На орбите выбранной колонии нет флагмана",
                style = VisorType.micro,
                color = VisorColors.ProgressAttack,
                maxLines = 2,
            )
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(drawerCardRadius()))
                    .border(0.8.dp, Color(0xFF2E526B).copy(alpha = 0.32f), RoundedCornerShape(drawerCardRadius()))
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
                // [V63k] Если на колонии вылета не хватает десанта под шаблон или вместимость,
                // показываем колонии империи со свободным десантом и быструю переброску носителя (DEPLOY).
                val otherTroopColonies = originOptions
                    .filter { it.id != selectedOrigin.id && it.garrison.values.sum() > 0 }
                    .sortedWith(compareByDescending<Planet> { it.garrison.values.sum() }.thenBy { it.name })
                val templateMissingTroops = templates.any { tpl ->
                    tpl.troops.any { (troop, needed) -> needed > (selectedOrigin.garrison[troop] ?: 0) }
                }
                if (otherTroopColonies.isNotEmpty() &&
                    (totalGarrison == 0 || freeOnPlanet == 0 || templateMissingTroops || totalGarrison < capacityUnits)
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(VisorColors.Void.copy(alpha = 0.60f), RoundedCornerShape(4.dp))
                            .border(1.dp, VisorColors.Gas.copy(alpha = 0.40f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        VisorText(
                            "СВОБОДНЫЙ ДЕСАНТ В ИМПЕРИИ: " + otherTroopColonies.joinToString(" · ") {
                                "${it.name.uppercase(Locale.US)} (${it.garrison.values.sum()})"
                            },
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 2,
                        )
                        if (selectedFlagship != null && onRelocateCarrier != null) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                otherTroopColonies.forEach { colony ->
                                    val count = colony.garrison.values.sum()
                                    VisorSecondaryButton(
                                        label = "НОСИТЕЛЬ → ${shortLabel(colony.name.uppercase(Locale.US), 12)} ($count)",
                                        accent = VisorColors.Gas,
                                        onClick = { onRelocateCarrier(selectedOrigin.id, colony.id, selectedFlagship) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.heightIn(min = 22.dp),
                                    )
                                }
                            }
                        }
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
                        // [V62e-3] Строка десанта — тот же компактный степпер
                        // `FleetStepperRow` с удобными кнопками `− / + / ВСЕ`.
                        FleetStepperRow {
                            VisorIcon(
                                imageVector = VisorIcons.troopIcon(troop),
                                tint = if (sel > 0) VisorColors.Gas else VisorColors.TextSecondary,
                                size = 13.dp,
                            )
                            VisorText(
                                "${troop.displayName}: $sel (СВОБ. $remainingOnPlanet)",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                    modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                                )
                                VisorSecondaryButton(
                                    label = "+",
                                    accent = VisorColors.Gas,
                                    enabled = sel < maxCount,
                                    onClick = {
                                        updateTroops(selectedTroops + (troop to (sel + 1).coerceAtMost(maxCount)))
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                    modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                                )
                                VisorSecondaryButton(
                                    label = "ВСЕ",
                                    accent = VisorColors.Gas,
                                    enabled = sel < maxCount,
                                    onClick = {
                                        updateTroops(selectedTroops + (troop to maxCount))
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.widthIn(min = 52.dp).heightIn(min = 34.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // [V66b-2] Тактическая разведка (GOFA) и 1-тап кнопка `РАЗВЕДАТЬ` для вражеских/пиратских планет.
    val triggerQuickScout: () -> Unit = {
        val candidateOrigins = listOf(selectedOrigin) + selectableOrigins.filter { it.id != selectedOrigin.id }
        val match = candidateOrigins.firstNotNullOfOrNull { origin ->
            val scouts = FleetLoadout.combatShips(origin.stationedFleet)
                .filterKeys { it.hull != ShipClass.CARRIER }
                .filterValues { it > 0 }
            val fastest = scouts.entries
                .sortedWith(compareByDescending<Map.Entry<ShipType, Int>> { it.key.stats.speed }.thenBy { it.key.id })
                .firstOrNull()?.key
            fastest?.let { origin to it }
        }
        if (match != null) {
            val (scoutOrigin, scoutShip) = match
            val shipsMap = mapOf(scoutShip to 1)
            if (onQuickScout != null) {
                onQuickScout(scoutOrigin, shipsMap)
            } else {
                onLaunchMission(scoutOrigin, MissionType.SPY, shipsMap, emptyMap(), Resources())
            }
            onReconNotice?.invoke("Разведчик вылетел с ${scoutOrigin.name} на ${liveTargetPlanet.name}")
        } else {
            tabIndex = 1
            onReconNotice?.invoke("Нет свободного корабля для разведки — выберите колонию или закажите на верфи")
        }
    }

    val tacticalIntelCard: @Composable () -> Unit = {
        if (!isOwnTarget && !isColonizeTarget && intelView != null) {
            if (isHostileTarget) {
                val (freshLabel, freshColor) = when (intelView.freshness) {
                    ScoutFreshness.FRESH -> intelView.badgeText to VisorColors.Gas
                    ScoutFreshness.AGING -> "${intelView.ageHours}ч назад" to VisorColors.Warning
                    ScoutFreshness.STALE -> "Данные устарели" to VisorColors.TextSecondary
                    ScoutFreshness.NONE -> "Нет разведданных" to VisorColors.Warning
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.Void.copy(alpha = 0.72f), RoundedCornerShape(drawerCardRadius()))
                        .border(1.dp, freshColor.copy(alpha = 0.50f), RoundedCornerShape(drawerCardRadius()))
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorBadge(text = freshLabel, color = freshColor)
                        Spacer(Modifier.weight(1f))
                        VisorSecondaryButton(
                            label = "РАЗВЕДАТЬ",
                            accent = VisorColors.AccentHighlight,
                            onClick = triggerQuickScout,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 24.dp),
                        )
                    }
                    if (!intelView.exactDefenseVisible && !intelView.telemetryStale) {
                        VisorText(
                            "Скрыто — отправьте разведчика",
                            style = VisorType.micro,
                            color = VisorColors.Warning,
                            maxLines = 2,
                        )
                    } else {
                        val fleetSum = intelView.visibleFleet?.values?.sum() ?: 0
                        val turretLvl = intelView.visibleTurretLevel ?: 0
                        val garrisonSum = intelView.visibleGarrison?.values?.sum() ?: 0
                        VisorText(
                            "Флот: $fleetSum · Турели: ур. $turretLvl · Гарнизон: $garrisonSum",
                            style = VisorType.micro,
                            color = if (intelView.telemetryStale) VisorColors.TextSecondary else VisorColors.TextPrimary,
                            maxLines = 2,
                        )
                        if (intelView.telemetryStale) {
                            VisorText(
                                "Данные могли устареть — обновите разведку",
                                style = VisorType.micro,
                                color = VisorColors.Warning,
                                maxLines = 2,
                            )
                        }
                    }
                }
            } else if (isFriendlyTarget) {
                val fleetSum = intelView.visibleFleet?.values?.sum() ?: 0
                val turretLvl = intelView.visibleTurretLevel ?: 0
                val garrisonSum = intelView.visibleGarrison?.values?.sum() ?: 0
                VisorStatWell(Modifier.fillMaxWidth()) {
                    VisorBadge(text = "СОЮЗНИК", color = VisorColors.Gas)
                    VisorText(
                        "Флот: $fleetSum · Турели: ур. $turretLvl · Гарнизон: $garrisonSum",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    val strikeSection: @Composable () -> Unit = {
        VisorText(
            if (isColonizeTarget) "ЭКСПЕДИЦИЯ · КОЛОНИЗАЦИЯ" else "БОЕВОЙ СТРОЙ · ШТУРМ",
            style = VisorType.label,
            color = accent,
        )
        tacticalIntelCard()
        // [QA-10] Страховка перед необратимым штурмом или подсказка для колонизации.
        VisorText(
            if (isColonizeTarget) "Колонизация: нужен носитель или транспорт"
            else "ⓘ Поражение: флагман уходит в аварийный варп на ремонт",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (isColonizeTarget) {
            VisorStatWell(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    VisorText(
                        "Без затрат ресурсов · Колоний: $ownedColoniesCount / $colonyLimit",
                        style = VisorType.micro,
                        color = if (colonyLimitReached) VisorColors.Warning else VisorColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (colonyLimitReached) {
                        VisorText(
                            "Достигнут лимит колоний — повысьте Уровень Командира (ур. $commanderLevel)",
                            style = VisorType.micro,
                            color = VisorColors.Warning,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        VisorText(
                            "Время полёта: ${formatDuration(eta)}",
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (availableShips.isEmpty()) {
            VisorText(
                "НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}",
                style = VisorType.micro,
                color = VisorColors.ProgressAttack,
            )
            deadEndActions()
        } else {
            flagshipSection()
            if (flagship == null && (!isColonizeTarget || isInterSystem || transportAvailable.isEmpty())) {
                deadEndActions()
            }
            if (escortAvailable.isEmpty()) {
                if (flagship != null) {
                    VisorText(
                        "НЕТ ЭСКОРТА НА ОРБИТЕ · НОСИТЕЛЬ УЖЕ В ШАПКЕ ФЛОТА",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                }
            } else {
                escortAvailable.forEach { (ship, _) ->
                    FleetShipSelectorRow(
                        ship = ship,
                        selectedCount = selectedShips[ship] ?: 0,
                        maxCount = FleetLoadout.escortSelectionMax(
                            ship = ship,
                            available = escortAvailable,
                            selected = selectedShips,
                            flagship = flagship,
                        ),
                        isFlagship = ship == flagship,
                        accent = accent,
                        stats = emptyList(),
                        onUpdateCount = { next ->
                            selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                        },
                    )
                }
            }
            if (isColonizeTarget && !isInterSystem && transportAvailable.isNotEmpty()) {
                transportAvailable.forEach { (ship, maxCount) ->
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
        }
        VisorText("УДАРНАЯ МОЩЬ: ${formatAmount(fleetPower)}", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText(
            "ДЕСАНТ (НОСИТЕЛЬ): ${formatAmount(troopCapacity)}",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
        if (!isColonizeTarget) {
            VisorText("ВРЕМЯ ПОЛЁТА: ${formatDuration(eta)}", style = VisorType.micro, color = VisorColors.TextDim)
        }
        if (!isGasGiantTarget && !isOwnTarget && targetPlanet.ownerId != null && combatSelectedFleet.isNotEmpty() && selectedTroops.isEmpty()) {
            VisorText(
                "Без десанта орбита будет зачищена, но планета не захвачена.",
                style = VisorType.micro,
                color = VisorColors.ProgressAttack,
                maxLines = 2,
            )
        }
        if (!isGasGiantTarget && selectedOrigin.garrison.values.any { it > 0 } && troopCapacity <= 0.0) {
            VisorText(
                "Десант перевозит только носитель. Транспорт — только для грузов.",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
        }
        // Для газового гиганта наземная вкладка десанта скрыта: захват орбитальный.
        if (!isGasGiantTarget) {
            troopsSection()
        }
    }

    val spySection: @Composable () -> Unit = {
        VisorText("РАЗВЕДКА ПЛАНЕТЫ", style = VisorType.label, color = accent)
        // Разведка не требует штурмового флагмана: достаточно любого боевого корабля.
        VisorText(
            "Носитель не требуется. Достаточно одного корабля.",
            style = VisorType.micro,
            color = VisorColors.XylarAccent,
            maxLines = 2,
        )
        if (freeScoutAvailable.isEmpty()) {
            VisorText(
                "НЕТ СВОБОДНЫХ КОРАБЛЕЙ ДЛЯ РАЗВЕДКИ НА ${selectedOrigin.name.uppercase(Locale.US)}",
                style = VisorType.micro,
                color = VisorColors.VesperaSecondary,
                maxLines = 2,
            )
            if (hangarScoutCandidate != null && onUnloadOneFromFlagship != null) {
                val (carrierShip, scoutShip) = hangarScoutCandidate
                VisorSecondaryButton(
                    label = "ВЫГРУЗИТЬ 1 ИЗ ФЛАГМАНА",
                    accent = VisorColors.AccentHighlight,
                    onClick = { onUnloadOneFromFlagship(selectedOrigin.id, carrierShip, scoutShip) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            }
            deadEndActions()
        } else {
            freeScoutAvailable.forEach { (ship, maxCount) ->
                FleetShipSelectorRow(
                    ship = ship,
                    selectedCount = selectedSpyShips[ship] ?: 0,
                    maxCount = maxCount,
                    isFlagship = false,
                    accent = accent,
                    stats = listOf(VisorIcons.StatSpeed to ship.stats.speed),
                    onUpdateCount = { next ->
                        selectedSpyShips = if (next == 0) selectedSpyShips - ship else selectedSpyShips + (ship to next)
                    },
                )
            }
        }
        VisorText("ВРЕМЯ РАЗВЕДКИ: ${formatDuration(spyEta)}", style = VisorType.micro, color = VisorColors.TextDim)
        val intelReport = intelView?.report
        if (intelView != null && intelReport != null) {
            VisorText(
                "${intelView.badgeText.uppercase(Locale.US)} · ШТАБ ${intelView.hqLevel} · " +
                    "ТУРЕЛИ УР. ${intelView.visibleTurretLevel ?: 0} · " +
                    "ГАРНИЗОН ${intelView.visibleGarrison?.values?.sum() ?: 0} · " +
                    "ФЛОТ ${intelView.visibleFleet?.values?.sum() ?: 0}",
                style = VisorType.micro,
                color = if (intelView.telemetryStale) VisorColors.Warning else VisorColors.TextDim,
                maxLines = 3,
            )
        } else {
            val spyReport = state.spyReports[targetPlanet.id]
            if (spyReport != null) {
                val ageMinutes = spyReport.ageMs(now) / 60_000L
                VisorText(
                    "ПОСЛЕДНИЕ ДАННЫЕ: ШТАБ ${spyReport.hqLevel} · ГАРНИЗОН ${spyReport.garrison.values.sum()} · " +
                        "ФЛОТ ${spyReport.stationedFleet.values.sum()} · ${ageMinutes} МИН НАЗАД",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 3,
                )
            } else {
                VisorText(
                    "Нет разведданных — отправьте разведчика",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
    }

    val transportSection: @Composable () -> Unit = {
        VisorText("СНАБЖЕНИЕ / ТРАНСПОРТ", style = VisorType.label, color = VisorColors.VesperaSecondary)
        VisorText(
            "Грузы MTL / GAS / CRY и снабжение колоний. Транспорт не входит в боевой строй.",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
        if (transportAvailable.isEmpty()) {
            VisorText(
                if (transportsInTransit > 0) "0 СВОБОДНЫХ ТРАНСПОРТОВ — ДОЖДИТЕСЬ ВОЗВРАТА"
                else "НЕТ ТРАНСПОРТОВ НА ОРБИТЕ — ЗАКАЖИТЕ НА ВЕРФИ",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
            deadEndActions()
        } else {
            transportAvailable.forEach { (ship, maxCount) ->
                FleetShipSelectorRow(
                    ship = ship,
                    selectedCount = selectedShips[ship] ?: 0,
                    maxCount = maxCount,
                    isFlagship = false,
                    accent = VisorColors.VesperaSecondary,
                    stats = listOf(
                        VisorIcons.CargoContainer to FleetLoadout.cargoCapacity(mapOf(ship to 1)),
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
        if (flagship == null) {
            deadEndActions()
        }
        if (escortAvailable.isEmpty()) {
            if (flagship != null) {
                VisorText(
                    "НЕТ ЭСКОРТА НА ОРБИТЕ · НОСИТЕЛЬ УЖЕ В ШАПКЕ ФЛОТА",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        } else {
            escortAvailable.forEach { (ship, _) ->
                FleetShipSelectorRow(
                    ship = ship,
                    selectedCount = selectedShips[ship] ?: 0,
                    maxCount = FleetLoadout.escortSelectionMax(
                        ship = ship,
                        available = escortAvailable,
                        selected = selectedShips,
                        flagship = flagship,
                    ),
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
        targetPlanet.ownerId == null && !isGasGiantTarget -> when {
            colonyLimitReached ->
                "ДОСТИГНУТ ЛИМИТ КОЛОНИЙ ($ownedColoniesCount / $colonyLimit) · ПОВЫСЬТЕ УРОВЕНЬ КОМАНДИРА"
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

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // [V65d-1] Компактная шапка цели: стрелки < / > текущей системы и 2 строки метаданных.
        val targetIndex = systemPlanets.indexOfFirst { it.id == liveTargetPlanet.id }
        val prevTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
            systemPlanets[(targetIndex - 1 + systemPlanets.size) % systemPlanets.size]
        } else null
        val nextTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
            systemPlanets[(targetIndex + 1) % systemPlanets.size]
        } else null
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onSwitchTarget != null && prevTarget != null) {
                VisorPressableBox(
                    onClick = { onSwitchTarget(prevTarget) },
                    accent = VisorColors.ActionBorder,
                    shape = CutCornerShape(4.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(22.dp).height(26.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        VisorText("<", style = VisorType.label, color = VisorColors.TextPrimary)
                    }
                }
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                VisorText(
                    "${liveTargetPlanet.biome.displayName.uppercase(Locale.US)} · ОРБИТА ${liveTargetPlanet.orbit} · " +
                        (if (isGasGiantTarget) "ОРБИТАЛЬНАЯ ПЛАТФОРМА"
                        else "ШТАБ УР. ${liveTargetPlanet.hqLevel}"),
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.factionEmblem(owner?.faction ?: state.player.faction),
                        tint = if (owner == null) VisorColors.TextDim else VisorColors.RivalAccent,
                        size = 12.dp,
                    )
                    VisorText(
                        "Владелец: ${if (isOwnTarget) state.player.nickname else localizedCommanderName(owner?.nickname ?: "нейтрал")}",
                        style = VisorType.micro,
                        color = if (owner == null || isOwnTarget) VisorColors.TextSecondary else VisorColors.RivalAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (underProtectorate) {
                        VisorBadge(text = "ЩИТ НОВИЧКА", color = VisorColors.VesperaSecondary)
                    }
                }
            }
            if (onSwitchTarget != null && nextTarget != null) {
                VisorPressableBox(
                    onClick = { onSwitchTarget(nextTarget) },
                    accent = VisorColors.ActionBorder,
                    shape = CutCornerShape(4.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(22.dp).height(26.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        VisorText(">", style = VisorType.label, color = VisorColors.TextPrimary)
                    }
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(drawerCardRadius()))
                .border(1.dp, VisorColors.Hairline, RoundedCornerShape(drawerCardRadius()))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            PlanetRatingBlock(
                planet = liveTargetPlanet,
                faction = state.player.faction,
                config = state.balanceConfig,
                modifier = Modifier.fillMaxWidth()
            )
        }
        VisorTabStrip(
            tabs = if (isOwnTarget) {
                listOf("ПЕРЕБРОСКА ФЛОТА" to null, "ТРАНСПОРТ" to null)
            } else {
                listOf(
                    when {
                        isGasGiantTarget -> "ЗАХВАТ ОРБИТЫ"
                        isColonizeTarget -> "КОЛОНИЗАЦИЯ"
                        else -> "ШТУРМ"
                    } to null,
                    "РАЗВЕДКА" to null,
                    "ТРАНСПОРТ" to null,
                )
            },
            selectedIndex = tabIndex.coerceAtMost(if (isOwnTarget) 1 else 2),
            accent = accent,
            onSelect = { tabIndex = it },
            height = 20.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .scrollEdgeFade(height = 8.dp)
                .verticalScroll(bodyScroll)
                .padding(top = 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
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
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            // [V65d-1 / V66b-2] Живой вердикт боя над кнопкой отправки с защитой от утечки без разведки.
            if (!isOwnTarget && tabIndex == 0 && planetCombatOdds != null) {
                if (planetCombatOdds.requiresRecon) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(VisorColors.Warning.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                            .border(0.8.dp, VisorColors.Warning.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorBadge(text = "РАЗВЕДКА", color = VisorColors.Warning)
                        VisorText(
                            "Прогноз недоступен без разведки",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    val verdictColor = combatVerdictColor(planetCombatOdds.verdict)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(verdictColor.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
                            .border(0.8.dp, verdictColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorBadge(text = planetCombatOdds.verdict.label, color = verdictColor)
                        VisorText(
                            planetCombatOdds.advice,
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (blockReason != null) {
                VisorText(blockReason, style = VisorType.micro, color = VisorColors.VesperaSecondary, maxLines = 2)
            }
            val launchLabel = when {
                isOwnTarget -> if (tabIndex == 0) "ПЕРЕБРОСКА" else "ТРАНСПОРТ"
                tabIndex == 1 -> "РАЗВЕДКА"
                tabIndex == 2 -> "ТРАНСПОРТ"
                isGasGiantTarget -> "РАЗВЕРНУТЬ ПЛАТФОРМУ"
                targetPlanet.ownerId == null -> "КОЛОНИЗАЦИЯ"
                else -> "ОТПРАВИТЬ ФЛОТ • АТАКА"
            }
            VisorPrimaryButton(
                label = launchLabel,
                accent = accent,
                enabled = blockReason == null && if (!isOwnTarget && tabIndex == 1) {
                    !samePlanetBlocked && spyFleet.isNotEmpty()
                } else {
                    canLaunch
                },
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
                        targetPlanet.ownerId == null && !isGasGiantTarget -> onLaunchMission(
                            selectedOrigin, MissionType.COLONIZE, selectedFleet, selectedTroops,
                            Resources(metal = cargoMetal, gas = cargoGas, crystals = cargoCrystal),
                        )
                        else -> onLaunchMission(
                            selectedOrigin, MissionType.ATTACK, combatSelectedFleet,
                            if (isGasGiantTarget) emptyMap() else selectedTroops, Resources(),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
            )
        }
    }
}

/** Вкладки закреплённой тактической панели БАЗЫ (Split-экран, проход 17a). */
enum class BasePlanetTab(val title: String) {
    // [V26-05] Вкладка показывает именно слоты (`СЛОТЫ / ФЛОТ / ИНФО`).
    BUILDINGS("СЛОТЫ"),
    FLEET("ФЛОТ"),
    INFO("ИНФО"),
}

/**
 * [17a] Правая часть Split-экрана БАЗЫ: закреплённая тактическая панель
 * колонии. Шапка и вкладки не скроллятся, содержимое вкладки живёт ниже.
 *
 * - ПОСТРОЙКИ: единый список слотов (уровень, прогресс стройки, целостность).
 *   Тап по слоту открывает карточку слота прямо здесь, с кнопкой «← СЛОТЫ».
 * - ФЛОТ: орбита и логистика этой колонии (`fleetContent`).
 * - ИНФО: экономика, ПВО, варп-маяк, ремонт, повтор боя (`infoContent`).
 *
 * `infoContent` владеет прокруткой сам (LazyColumn внутри), поэтому панель
 * не оборачивает его во второй `verticalScroll`.
 */
@Composable
fun PlanetBaseSplitPanel(
    planet: Planet,
    faction: Faction,
    accent: Color,
    now: Long,
    selectedTab: BasePlanetTab,
    onTabSelect: (BasePlanetTab) -> Unit,
    selectedSlotId: Int?,
    onSlotSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    techTree: TechTreeState = TechTreeState(),
    fleetContent: @Composable () -> Unit = {},
    infoContent: @Composable () -> Unit = {},
    slotDetailContent: @Composable (BuildingSlot) -> Unit = {},
    balanceConfig: BalanceConfig = BalanceConfig.default(),
    /** [V27-07] Компактные действия прямо в строке слота списка `СЛОТЫ`. */
    onSpeedUpSlot: (BuildingSlot) -> Unit = {},
    onUpgradeSlot: (BuildingSlot) -> Unit = {},
    /** [V43] Закреплённая кнопка `УЛУЧШИТЬ` под содержимым слота. */
    onStartUpgrade: ((BuildingSlot, BuildingType) -> Unit)? = null,
    /** [V63a] Быстрое перелистывание колоний `<` / `>` в шапке БАЗЫ. */
    onPrevColony: (() -> Unit)? = null,
    onNextColony: (() -> Unit)? = null,
    /** [V62e-6b] Тап по заголовку колонии сразу открывает окно ИМПЕРИИ поверх панели. */
    onOpenEmpire: (() -> Unit)? = null,
    /** [V62e-7b] Кнопка «✕» в шапке сразу закрывает планету и возвращает в СИСТЕМУ. */
    onClosePanel: (() -> Unit)? = null,
    /** [V63k] Истина, если апгрейд ШТАБА (`3 → 4`) снимет активный щит новичка. */
    rookieShieldLiftsOnHqUpgrade: Boolean = false,
) {
    val selectedSlot = selectedSlotId?.let { planet.slot(it) }
    val v41 = LocalHudChromeV41.current
    val tuner = com.voidalliances.app.ui.hud.LocalHudTuner.current
    val drawerTune = tuner.planetDrawer
    val drawerGlobal = tuner.globalHudScale.coerceIn(0.70f, 1.40f)
    // [V62e-4b] Панель БАЗЫ занимает всю выделенную ширину (42–46% экрана,
    // ориентир 340–380 dp) без внутреннего сжатия 0.92: «ЛАБОРАТОРИЯ»,
    // «ТОРГОВЫЙ ПОСТ» и «ОРБИТАЛЬНАЯ ОБОРОНА» помещаются без троеточий.
    // Ширина и отступы привязаны к реальным BoxWithConstraints.maxWidth / maxHeight
    // (в активной LocalDensity, включая hudScale = 90% / 100% / 110%).
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.CenterEnd,
    ) {
        val safeEnd = 6.dp
        val safeTop = 3.dp
        val safeBottom = 3.dp
        val availWidth = (maxWidth - safeEnd).coerceAtLeast(180.dp)
        val availHeight = (maxHeight - safeTop - safeBottom).coerceAtLeast(160.dp)
        val drawerWidth = (
            if (drawerTune.width > 0f) drawerTune.width.dp else availWidth
            ).coerceIn(
            180.dp.coerceAtMost(availWidth),
            availWidth,
        )
        val compact = availHeight < 310.dp
        val narrowDrawer = drawerWidth < 295.dp
        // [V61] Даём шторке свободно ехать за пальцем в обе стороны (`✋` 1-в-1),
        // но не выкидываем её целиком за край экрана.
        val clampedOffsetX = (tuner.planetDrawerOffsetX + drawerTune.offsetX)
            .coerceIn(-availWidth.value * 0.6f, availWidth.value * 0.6f).dp
        val clampedOffsetY = (tuner.planetDrawerOffsetY + drawerTune.offsetY)
            .coerceIn(-availHeight.value * 0.5f, availHeight.value * 0.5f).dp
        val panelChamfer = 8.dp
        val panelShape = remember {
            CutCornerShape(topStart = panelChamfer, topEnd = 3.dp, bottomEnd = 6.dp, bottomStart = 3.dp)
        }
        // [V62e-7b] Плотное стекло ~0.94: нижний док не просвечивает сквозь панель БАЗЫ.
        val glassTop = VisorColors.PanelGlassTop.copy(alpha = (0.94f * drawerTune.bgAlpha.coerceIn(0f, 1f)).coerceIn(0f, 1f))
        val glassBottom = VisorColors.PanelGlassBottom.copy(alpha = (0.94f * drawerTune.bgAlpha.coerceIn(0f, 1f)).coerceIn(0f, 1f))
        val cyanFrame = VisorColors.TabActiveBorder
        val steelEdge = VisorColors.PanelBorder

        Box(
            Modifier
                .padding(top = safeTop, bottom = safeBottom, end = safeEnd)
                .width(drawerWidth)
                .then(
                    if (drawerTune.height > 0f) Modifier.height(drawerTune.height.dp)
                    else Modifier.fillMaxHeight(),
                )
                .offset(x = clampedOffsetX, y = clampedOffsetY)
                .graphicsLayer {
                    alpha = drawerTune.alpha
                    val s = (drawerTune.scale * drawerGlobal).coerceIn(0.2f, 3f)
                    scaleX = s
                    scaleY = s
                }
                .drawBehind {
                    val glow = (drawerTune.glowAlpha / 0.5f).coerceIn(0f, 2f)
                    if (glow > 0.01f) {
                        drawRect(
                            color = Color(0xFF5C7F96).copy(alpha = (0.12f * glow).coerceIn(0f, 0.4f)),
                            topLeft = Offset(-5.dp.toPx(), -5.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(
                                size.width + 10.dp.toPx(),
                                size.height + 10.dp.toPx(),
                            ),
                        )
                    }
                }
                .clip(panelShape)
                .then(
                    if (drawerTune.borderAlpha > 0.001f) {
                        Modifier.border(
                            1.dp,
                            steelEdge.copy(alpha = drawerTune.borderAlpha.coerceIn(0f, 1f)),
                            panelShape,
                        )
                    } else {
                        Modifier
                    },
                )
                .tunerTarget(TunerTarget.PLANET_DRAWER)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            // [V60b] Живой переключатель: PNG `hud_panel_frame_bg` / стекло Compose.
            // [V61] `bgAlpha` — альфа подложки, `bgScaleX/Y` — только масштаб
            // подложки/PNG, без искажения текста и иконок.
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = drawerTune.bgScaleX.coerceIn(0.50f, 2.00f)
                        scaleY = drawerTune.bgScaleY.coerceIn(0.50f, 2.00f)
                    }
                    .clip(panelShape),
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Brush.verticalGradient(listOf(glassTop, glassBottom))),
                )
                if (drawerTune.useAsset) {
                    HudAssetBg(
                        HudAssets.PanelFrameBg,
                        Modifier.matchParentSize(),
                        alpha = drawerTune.bgAlpha,
                        contentScale = ContentScale.FillBounds,
                    )
                }
            }
            val innerPadH = (tuner.planetDrawerPaddingDp.coerceIn(7f, 9f) + drawerTune.paddingH)
                .coerceAtLeast(0f).dp
            val innerPadV = (tuner.planetDrawerPaddingDp * 0.35f + drawerTune.paddingV)
                .coerceAtLeast(4f).dp
            val framePadding = PaddingValues(
                start = innerPadH,
                end = innerPadH,
                top = innerPadV,
                bottom = innerPadV,
            )
            // [V61] Контент и подложка — разные слои: подложка остаётся на месте
            // (только `bgScaleX/Y`/`bgAlpha`), а `contentOffsetX/Y` двигает
            // исключительно тексты, иконки и строки внутри шторки.
            Box(
                Modifier
                    .matchParentSize()
                    .offset(
                        x = drawerTune.contentOffsetX.dp,
                        y = drawerTune.contentOffsetY.dp,
                    ),
            ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(framePadding),
                verticalArrangement = Arrangement.spacedBy(
                    ((if (compact) 2f else 3f) + drawerTune.gap * 0.5f).coerceAtLeast(0f).dp,
                ),
            ) {
                Row(
                    // [V62e-8] Достаточные боковые отступы: `<` не выходит за скос, `>` и `✕` в едином ряду.
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(
                        (4f + drawerTune.gap * 0.4f).coerceAtLeast(0f).dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onPrevColony != null) {
                        VisorPressableBox(
                            onClick = onPrevColony,
                            accent = VisorColors.ActionBorder,
                            shape = CutCornerShape(4.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.width(24.dp).height(26.dp),
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                VisorText(
                                    "<",
                                    style = VisorType.label.copy(fontSize = 11.sp, lineHeight = 12.sp, letterSpacing = 0.sp),
                                    color = Color(0xFFE6F1FC),
                                )
                            }
                        }
                    }
                    // [V62e-6b] Шапка по концепту: ОДНА строка «HELIOS PRIME · ШТАБ УР. 4»,
                    // кликабельная — сразу открывает окно ИМПЕРИИ поверх панели.
                    // Биом, орбита и бейдж ИНФРА перенесены во вкладку ИНФО.
                    val headerTitleScale = tuner.panelTitleTextScale.coerceIn(0.85f, 1.15f) *
                        drawerTune.textScale.coerceIn(0.5f, 2f)
                    Row(
                        Modifier
                            .weight(1f)
                            .offset(
                                x = drawerTune.textOffsetX.dp,
                                y = drawerTune.textOffsetY.dp,
                            )
                            .clip(CutCornerShape(5.dp))
                            .then(
                                if (onOpenEmpire != null) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onOpenEmpire,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 2.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.offset(
                                x = drawerTune.iconOffsetX.dp,
                                y = drawerTune.iconOffsetY.dp,
                            ),
                        ) {
                            VisorIcon(
                                imageVector = VisorIcons.factionEmblem(faction),
                                tint = cyanFrame,
                                size = 14.dp * drawerTune.iconScale,
                            )
                        }
                        VisorText(
                            "${planet.name.uppercase(Locale.US)} · ШТАБ УР. ${planet.hqLevel}",
                            style = VisorType.label.copy(
                                fontSize = 12.5.sp * headerTitleScale,
                                lineHeight = 14.sp * headerTitleScale,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp,
                            ),
                            color = Color(0xFFEAF2F8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (onOpenEmpire != null) {
                            VisorText(
                                "▾",
                                style = VisorType.label.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 12.sp,
                                    letterSpacing = 0.sp,
                                ),
                                color = cyanFrame,
                                maxLines = 1,
                            )
                        }
                    }
                    if (onNextColony != null) {
                        VisorPressableBox(
                            onClick = onNextColony,
                            accent = VisorColors.ActionBorder,
                            shape = CutCornerShape(4.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.width(24.dp).height(26.dp),
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                VisorText(
                                    ">",
                                    style = VisorType.label.copy(fontSize = 11.sp, lineHeight = 12.sp, letterSpacing = 0.sp),
                                    color = Color(0xFFE6F1FC),
                                )
                            }
                        }
                    }
                    if (onClosePanel != null) {
                        // [V62e-7b] «✕» сразу закрывает БАЗУ и возвращает на СИСТЕМУ.
                        VisorPressableBox(
                            onClick = onClosePanel,
                            accent = cyanFrame,
                            shape = CutCornerShape(5.dp),
                            fill = VisorColors.ActionFillTop.copy(alpha = 0.92f),
                            border = VisorColors.ActionBorder.copy(alpha = 0.90f),
                            contentPadding = PaddingValues(0.dp),
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.width(26.dp).height(26.dp),
                        ) {
                            VisorText(
                                "✕",
                                style = VisorType.title.copy(fontSize = 13.sp, lineHeight = 14.sp, letterSpacing = 0.sp),
                                color = Color(0xFFEAF4FB),
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Divider))
                // [V59b] Скошенные табы СЛОТЫ | ФЛОТ | ИНФО с ярким циановым свечением активной вкладки.
                BasePlanetChamferTabs(
                    labels = BasePlanetTab.values().map { it.title },
                    selected = selectedTab.ordinal,
                    onSelect = { index -> onTabSelect(BasePlanetTab.values()[index]) },
                    textScale = tuner.panelTitleTextScale.coerceIn(0.85f, 1.12f),
                    modifier = Modifier.fillMaxWidth(),
                )
                val hideProductionForSlotDetail = selectedTab == BasePlanetTab.BUILDINGS && selectedSlot != null
                if ((!compact || v41) && !hideProductionForSlotDetail) {
                    val production = Economy.productionPerSecond(planet, faction, balanceConfig, techTree)
                    val hour = Economy.SECONDS_PER_HOUR
                    // [V62e-6b] ОДНА горизонтальная строка из двух компактных
                    // стеклянных ячеек: «ДОБЫЧА» слева | «СКЛАД» справа.
                    val metricStyle = VisorType.micro.copy(
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                    )
                    val cellShape = CutCornerShape(5.dp)
                    val cellBaseModifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    VisorColors.ActionFillTop.copy(alpha = 0.86f),
                                    VisorColors.ActionFillBottom.copy(alpha = 0.86f),
                                ),
                            ),
                            cellShape,
                        )
                        .border(1.dp, VisorColors.PanelBorder.copy(alpha = 0.75f), cellShape)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).then(cellBaseModifier),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HudGlyph(HudIcons.Pickaxe, 9.dp, cyanFrame)
                            VisorText("ДОБЫЧА", style = metricStyle, color = cyanFrame, maxLines = 1, softWrap = false)
                            Row(
                                Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HudGlyph(HudIcons.Metal, 8.dp, VisorColors.Metal)
                                VisorText("+${formatAmount(production.metal * hour)}", style = metricStyle, color = VisorColors.Metal, maxLines = 1, softWrap = false)
                                HudGlyph(HudIcons.Fuel, 8.dp, VisorColors.Gas)
                                VisorText("+${formatAmount(production.gas * hour)}", style = metricStyle, color = VisorColors.Gas, maxLines = 1, softWrap = false)
                                HudGlyph(HudIcons.Crystal, 8.dp, VisorColors.Crystals)
                                VisorText("+${formatAmount(production.crystals * hour)}", style = metricStyle, color = VisorColors.Crystals, maxLines = 1, softWrap = false)
                            }
                        }

                    }
                }
                when (selectedTab) {
                    BasePlanetTab.BUILDINGS -> {
                        if (selectedSlot != null) {
                            Column(
                                Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (v41) {
                                        V41ActionButton(
                                            label = "← СЛОТЫ",
                                            onClick = { onSlotSelect(null) },
                                            height = 26.dp,
                                        )
                                    } else {
                                        VisorSecondaryButton(
                                            label = "← СЛОТЫ",
                                            accent = accent,
                                            onClick = { onSlotSelect(null) },
                                            modifier = Modifier.heightIn(min = 24.dp),
                                        )
                                    }
                                    VisorText(
                                        selectedSlot.type?.let { shortName(it) } ?: "ПУСТОЙ СЛОТ",
                                        style = VisorType.micro,
                                        color = VisorColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (selectedSlot.integrity < 100) {
                                        VisorBadge(
                                            text = "${selectedSlot.integrity}%",
                                            color = if (selectedSlot.integrity < BuildingSlot.DAMAGED_INTEGRITY_THRESHOLD) {
                                                VisorColors.Danger
                                            } else {
                                                VisorColors.Warning
                                            },
                                        )
                                    }
                                }
                                // [V60a/V63g] Информационная часть карточки прокручивается
                                // отдельно от закреплённой снизу кнопки `УЛУЧШИТЬ`, с
                                // мягким нижним fade-градиентом и подсказкой, пока есть прокрутка.
                                val slotDetailScroll = rememberScrollState()
                                LaunchedEffect(selectedSlot.slotId) {
                                    slotDetailScroll.scrollTo(0)
                                }
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .clipToBounds(),
                                    ) {
                                        Column(
                                            Modifier
                                                .fillMaxSize()
                                                .verticalScroll(slotDetailScroll)
                                                // [V65h-2] Нижний запас: контент не уходит под плашку прокрутки.
                                                .padding(bottom = 20.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            slotDetailContent(selectedSlot)
                                            // [V63e] Запас в прокрутке, чтобы красная кнопка
                                            // `СНЕСТИ ЗДАНИЕ` полностью уходила выше закреплённой кнопки апгрейда.
                                            Spacer(Modifier.height(72.dp))
                                        }
                                    }
                                    if (slotDetailScroll.canScrollForward) {
                                        // [V65h-2] Плашка живёт в отдельной нижней полосе ВНЕ скролла
                                        // и не перекрывает цены, описания и характеристики юнитов.
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(16.dp)
                                                .background(VisorColors.PanelGlassBottom.copy(alpha = 0.94f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            VisorText(
                                                "▾ ПРОКРУТКА",
                                                style = VisorType.micro.copy(fontSize = 8.sp, lineHeight = 9.sp),
                                                color = VisorColors.AccentPrimary.copy(alpha = 0.86f),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                            if (onStartUpgrade != null) {
                                // [V60a] Кнопка действия закреплена снизу над футером.
                                Box(Modifier.fillMaxWidth().height(1.dp).background(steelEdge.copy(alpha = 0.38f)))
                                SlotStickyUpgrade(
                                    planet = planet,
                                    slot = selectedSlot,
                                    accent = accent,
                                    balanceConfig = balanceConfig,
                                    onStartUpgrade = onStartUpgrade,
                                    rookieShieldLiftsOnHqUpgrade = rookieShieldLiftsOnHqUpgrade,
                                )
                            }
                        } else {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .drawWithContent {
                                        drawContent()
                                        val fade = 18.dp.toPx().coerceAtMost(size.height * 0.30f)
                                        if (fade > 0f) {
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(Color.Transparent, Color(0xFF0D1B28).copy(alpha = 0.92f)),
                                                    startY = size.height - fade,
                                                    endY = size.height,
                                                ),
                                                topLeft = Offset(0f, size.height - fade),
                                                size = androidx.compose.ui.geometry.Size(size.width, fade),
                                            )
                                        }
                                    }
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 22.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                // [V65h-2] Видимые слоты планеты: без фантомных пустых сверх лимита
                                // (`5 / 6 / 8`), построенные здания сверху, свободные слоты блоком снизу.
                                val visibleSlotIds = PlanetBuildingRules.visibleSlotIds(planet).toSet()
                                val visibleSlots = planet.slots
                                    .filter { it.slotId in visibleSlotIds }
                                    .sortedWith(compareBy({ it.type == null && !it.isUpgrading }, { it.slotId }))
                                visibleSlots.forEach { slot ->
                                    BaseSlotRow(
                                        planet = planet,
                                        slot = slot,
                                        now = now,
                                        accent = cyanFrame,
                                        techTree = techTree,
                                        balanceConfig = balanceConfig,
                                        compact = compact,
                                        narrowDrawer = narrowDrawer,
                                        onClick = { onSlotSelect(slot.slotId) },
                                        onSpeedUp = { onSpeedUpSlot(slot) },
                                        onUpgrade = {
                                            // [V63k] При апгрейде ШТАБА 3 → 4, снимающем щит новичка,
                                            // открываем карточку слота с предупреждением до старта.
                                            if (slot.type == BuildingType.HQ && rookieShieldLiftsOnHqUpgrade) {
                                                onSlotSelect(slot.slotId)
                                            } else {
                                                onUpgradeSlot(slot)
                                            }
                                        },
                                        rookieShieldLiftsOnHqUpgrade = rookieShieldLiftsOnHqUpgrade,
                                    )
                                }
                                if (planet.shipBuildQueue.isNotEmpty() || planet.troopBuildQueue.isNotEmpty()) {
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(steelEdge.copy(alpha = 0.38f)))
                                    VisorText("ПРОИЗВОДСТВО", style = VisorType.micro, color = VisorColors.TextPrimary)
                                    planet.shipBuildQueue.forEach { order ->
                                        VisorText(
                                            "${order.shipType.hull.displayName} ${order.shipType.tier.name} × " +
                                                "${order.remainingCount} · ${formatDuration(order.completesAt - now)}",
                                            style = VisorType.micro,
                                            color = VisorColors.VesperaAccent,
                                            maxLines = 2,
                                        )
                                    }
                                    summarizeBarracksQueue(planet.troopBuildQueue, now).forEach { group ->
                                        VisorText(
                                            "${group.troopType.displayName} × ${group.count} · ${formatQueueMmSs(group.nextRemainingSec)}",
                                            style = VisorType.micro,
                                            color = VisorColors.VesperaAccent,
                                            maxLines = 2,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    BasePlanetTab.FLEET -> {
                        val fleetScroll = rememberScrollState()
                        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(fleetScroll)
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                fleetContent()
                            }
                            androidx.compose.animation.AnimatedVisibility(
                                visible = fleetScroll.canScrollForward,
                                enter = androidx.compose.animation.fadeIn(tween(150)),
                                exit = androidx.compose.animation.fadeOut(tween(150)),
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    VisorColors.PanelGlassBottom.copy(alpha = 0.94f),
                                                ),
                                            ),
                                        ),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    VisorText(
                                        "▾",
                                        style = VisorType.micro,
                                        color = VisorColors.AccentHighlight.copy(alpha = 0.96f),
                                        modifier = Modifier.padding(bottom = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                    BasePlanetTab.INFO -> {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            infoContent()
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * [V59b] Скошенные табы `СЛОТЫ | ФЛОТ | ИНФО` по концепту Planet Base:
 * активная вкладка с ярким циановым свечением снизу и чёткой рамкой.
 */
@Composable
private fun BasePlanetChamferTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    textScale: Float,
    modifier: Modifier = Modifier,
) {
    val tabShape = remember {
        CutCornerShape(topStart = 7.dp, topEnd = 2.dp, bottomEnd = 5.dp, bottomStart = 2.dp)
    }
    // [V62b] Единые табы гибридного HUD на PNG `hud_tab_active/inactive`.
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            HudPressSurface(
                onClick = { if (!active) onSelect(index) },
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(tabShape),
                contentAlignment = Alignment.Center,
            ) {
                // [V62e-6b] Активная вкладка: циановый градиент #17435E -> #0E2B3E
                // и ледяная кромка #56D4EE; неактивная — тёмный сланец и сталь.
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            brush = if (active) {
                                Brush.verticalGradient(
                                    listOf(VisorColors.TabActiveTop, VisorColors.TabActiveBottom),
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        VisorColors.ActionFillTop.copy(alpha = 0.88f),
                                        VisorColors.ActionFillBottom.copy(alpha = 0.88f),
                                    ),
                                )
                            },
                            shape = tabShape,
                        )
                        .border(
                            1.dp,
                            if (active) VisorColors.TabActiveBorder else VisorColors.PanelBorder.copy(alpha = 0.85f),
                            tabShape,
                        ),
                ) {
                    if (active) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(VisorColors.TabActiveBorder.copy(alpha = 0.92f)),
                        )
                    }
                }
                VisorText(
                    label.uppercase(Locale.US),
                    style = VisorType.micro.copy(
                        fontSize = (9.5.sp * textScale),
                        lineHeight = (11.sp * textScale),
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = 0.45.sp,
                    ),
                    color = if (active) VisorColors.TextPrimary else VisorColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Слот колонии в едином списке вкладки «ПОСТРОЙКИ»: иконка, имя, уровень,
 * прогресс/таймер, выработка и компактное действие справа.
 *
 * [V49] Своя компактная строка со шкалой уровня/прогресса под названием,
 * ценой на кнопке действия и выработкой справа: в панель влезает 5–6 построек.
 */
@Composable
private fun BaseSlotRow(
    planet: Planet,
    slot: BuildingSlot,
    now: Long,
    accent: Color,
    techTree: TechTreeState,
    balanceConfig: BalanceConfig,
    onClick: () -> Unit,
    compact: Boolean = false,
    narrowDrawer: Boolean = false,
    onSpeedUp: () -> Unit = {},
    onUpgrade: () -> Unit = {},
    rookieShieldLiftsOnHqUpgrade: Boolean = false,
) {
    val type = slot.type
    val rowShape = remember { CutCornerShape(topStart = 6.dp, topEnd = 2.dp, bottomEnd = 4.dp, bottomStart = 2.dp) }
    val buttonShape = remember { CutCornerShape(topStart = 5.dp, topEnd = 2.dp, bottomEnd = 5.dp, bottomStart = 2.dp) }
    val cyanBright = VisorColors.TabActiveBorder
    val steelBorder = VisorColors.PanelBorder.copy(alpha = 0.85f)
    val rowGlass = Brush.verticalGradient(
        listOf(
            VisorColors.ActionFillTop.copy(alpha = 0.84f),
            VisorColors.ActionFillBottom.copy(alpha = 0.84f),
        ),
    )

    // [V59b] Чистая строка пустого слота `[+] ПУСТОЙ СЛОТ` без лишней пустой шкалы.
    if (type == null) {
        val emptyLabel = "ПУСТОЙ СЛОТ"
        val emptyRowShape = CutCornerShape(5.dp)
        HudPressSurface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp)
                .clip(emptyRowShape)
                .background(rowGlass, emptyRowShape)
                .border(1.dp, steelBorder, emptyRowShape),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .width(24.dp)
                        .height(24.dp)
                        .background(VisorColors.ActionFillBottom.copy(alpha = 0.90f), CutCornerShape(4.dp))
                        .border(1.dp, steelBorder.copy(alpha = 0.75f), CutCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    VisorText(
                        "+",
                        style = VisorType.label.copy(
                            fontSize = 13.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp,
                        ),
                        color = Color(0xFFBFD8EA),
                    )
                }
                VisorText(
                    emptyLabel,
                    style = VisorType.label.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.3.sp,
                    ),
                    color = Color(0xFF96B6D1),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }

    val title = shortName(type)
    val needsRepair = CaptureDamage.needsRepair(slot)
    val upgradeProgress: Float? = if (slot.isUpgrading) {
        slot.upgradeCompletesAt?.let { complete ->
            val techLabLevel = planet.slots
                .filter { it.type == BuildingType.TECH_LAB }
                .maxOfOrNull { it.effectiveLevel } ?: 0
            val totalMs = Economy.upgradeDurationSeconds(
                type = type,
                currentLevel = slot.level,
                hqLevel = planet.hqLevel,
                techLabLevel = techLabLevel,
                techTree = techTree,
            ).coerceAtLeast(1L) * 1000L
            (1f - (complete - now).coerceAtLeast(0L).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        }
    } else {
        null
    }
    val effectLine: String? = if (slot.effectiveLevel > 0) {
        val lvl = slot.effectiveLevel
        when (type) {
            BuildingType.METAL_MINE ->
                "${formatAmount(Economy.productionPerHour(type, lvl, planet.hqLevel))} MTL/ч"
            BuildingType.GAS_EXTRACTOR ->
                "${formatAmount(Economy.productionPerHour(type, lvl, planet.hqLevel))} GAS/ч"
            BuildingType.CRYSTAL_SYNTHESIZER ->
                "${formatAmount(Economy.productionPerHour(type, lvl, planet.hqLevel))} CRY/ч"
            BuildingType.HQ -> {
                val prodPct = kotlin.math.round(Economy.HQ_PRODUCTION_BONUS_PER_LEVEL * lvl * 100.0).toInt()
                val buildPct = kotlin.math.round(Economy.HQ_BUILD_SPEED_BONUS_PER_LEVEL * lvl * 100.0).toInt()
                "+$prodPct% ДОБЫЧА · +$buildPct% СТРОЙКА"
            }
            BuildingType.STORAGE ->
                "склад ${formatAmount(Economy.storageCapacityFor(lvl, planet.hqLevel))}"
            BuildingType.ORBITAL_DEFENSE ->
                "ПВО: $lvl бат."
            else -> {
                val techLabLevel = planet.slots
                    .filter { it.type == BuildingType.TECH_LAB }
                    .maxOfOrNull { it.effectiveLevel } ?: 0
                val tradeHubLevel = planet.slots
                    .filter { it.type == BuildingType.TRADE_HUB }
                    .sumOf { it.effectiveLevel }
                BuildingEffects.describe(
                    type = type,
                    level = lvl,
                    hqLevel = planet.hqLevel,
                    techLabLevel = techLabLevel,
                    tradeHubLevel = tradeHubLevel.coerceAtLeast(lvl),
                    config = balanceConfig,
                ).current
            }
        }
    } else {
        null
    }
    val remainingMs = if (slot.isUpgrading) {
        (slot.upgradeCompletesAt ?: now).let { (it - now).coerceAtLeast(0L) }
    } else {
        null
    }
    val levelCap = PlanetBuildingRules.levelCap(planet, type, balanceConfig)
    val atMaxLevel = slot.level >= levelCap
    val upgradeCost = if (!atMaxLevel && slot.level > 0) Economy.upgradeCost(type, slot.level) else null
    val hasUpgradeRes = upgradeCost == null || planet.resources.covers(upgradeCost)
    val canUpgrade = !slot.isUpgrading &&
        !needsRepair &&
        slot.level > 0 &&
        !atMaxLevel &&
        (type != BuildingType.HQ || hasUpgradeRes)
    val speedupCost = if (slot.isUpgrading) {
        // [V65h-2] Полная базовая длительность стройки: правило `0 VC` только для `> 2 мин`.
        val speedupTotalMs = type?.let { t ->
            val labLevel = planet.slots
                .filter { it.type == BuildingType.TECH_LAB }
                .maxOfOrNull { it.effectiveLevel } ?: 0
            Economy.upgradeDurationSeconds(
                type = t,
                currentLevel = slot.level,
                hqLevel = planet.hqLevel,
                techLabLevel = labLevel,
                techTree = techTree,
            ).coerceAtLeast(1L) * 1000L
        }
        balanceConfig.speedup.costForMs(remainingMs ?: 0L, SpeedupKind.STANDARD, speedupTotalMs)
    } else {
        0L
    }
    // [V62e-7b] Полная цена апгрейда: все ненулевые ресурсы с микро-иконками.
    val upgradePriceEntries: List<Triple<ImageVector, String, Color>> = if (canUpgrade && upgradeCost != null) {
        buildList {
            if (upgradeCost.metal > 0.0) {
                add(Triple(VisorIcons.ResourceMetal, formatCompactAmount(upgradeCost.metal), VisorColors.Metal))
            }
            if (upgradeCost.gas > 0.0) {
                add(Triple(VisorIcons.ResourceGas, formatCompactAmount(upgradeCost.gas), VisorColors.Gas))
            }
            if (upgradeCost.crystals > 0.0) {
                add(Triple(VisorIcons.ResourceCrystal, formatCompactAmount(upgradeCost.crystals), VisorColors.Crystals))
            }
        }
    } else {
        emptyList()
    }
    val actionLabel = when {
        slot.isUpgrading -> if (speedupCost > 0L) {
            "УСКОРИТЬ · ${formatCompactAmount(speedupCost.toDouble())} VC"
        } else {
            "БЕСПЛАТНО"
        }
        canUpgrade -> if (type == BuildingType.HQ && rookieShieldLiftsOnHqUpgrade) {
            "УЛУЧШИТЬ · ⚠ ЩИТ"
        } else {
            "УЛУЧШИТЬ"
        }
        else -> null
    }
    val hqStatusLabel = if (type == BuildingType.HQ && actionLabel == null) {
        when {
            needsRepair -> "РЕМОНТ"
            atMaxLevel -> "МАКС."
            !hasUpgradeRes -> "НЕХВАТКА"
            else -> null
        }
    } else {
        null
    }
    val levelBarFraction: Float = when {
        upgradeProgress != null -> upgradeProgress
        else -> {
            val cap = levelCap.coerceAtLeast(1)
            (slot.effectiveLevel.toFloat() / cap.toFloat()).coerceIn(0f, 1f)
        }
    }
    val productionGainLabel: String? = if (
        slot.effectiveLevel > 0 && !slot.isUpgrading &&
        (type == BuildingType.METAL_MINE || type == BuildingType.GAS_EXTRACTOR ||
            type == BuildingType.CRYSTAL_SYNTHESIZER)
    ) {
        "+${formatCompactAmount(Economy.productionPerHour(type, slot.effectiveLevel, planet.hqLevel))}/ч"
    } else {
        null
    }
    val trailingGain = productionGainLabel ?: hqStatusLabel ?: if (actionLabel == null) {
        if (atMaxLevel) "МАКС." else effectLine
    } else {
        null
    }
    val trailingColor = when (hqStatusLabel) {
        "РЕМОНТ", "НЕХВАТКА" -> VisorColors.Warning
        "МАКС." -> VisorColors.AccentHighlight
        else -> cyanBright
    }
    val tunerRow = com.voidalliances.app.ui.hud.LocalHudTuner.current.drawerRowHeightDp
    // [V62e-6b] Строка слота по концепту: 40–44 dp, в панель БАЗЫ
    // одновременно помещается 5 слотов.
    // [V65d-1] Компактные слоты 36–38 dp: в панель влезает больше строк.
    val rowHeightDp = (if (tunerRow == com.voidalliances.app.ui.hud.HudTunerConfig.DEFAULT.drawerRowHeightDp) {
        36f
    } else {
        tunerRow.coerceIn(34f, 40f)
    }).dp

    HudPressSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = rowHeightDp)
            .clip(rowShape)
            .background(rowGlass, rowShape)
            .border(
                width = 1.dp,
                color = if (slot.isUpgrading) VisorColors.TabActiveBorder.copy(alpha = 0.75f) else steelBorder,
                shape = rowShape,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // [V62d-4] Сканер, Лаборатория и Торговый пост — собственные
            // векторные иконки; остальные типы остаются на PNG `ic_bldg_*`.
            // [V62e-6b] Иконка здания в аккуратной стеклянной рамке.
            val vectorIcon = VisorIcons.buildingVectorIconOrNull(type)
            // [V65d-1] Тонкое цветовое кодирование иконок по ролям зданий.
            val roleColor = buildingRoleColor(type)
            Box(
                Modifier
                    .width(24.dp)
                    .height(24.dp)
                    .background(VisorColors.ActionFillBottom.copy(alpha = 0.90f), CutCornerShape(4.dp))
                    .border(
                        1.dp,
                        if (needsRepair) VisorColors.Warning else roleColor.copy(alpha = 0.60f),
                        CutCornerShape(4.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (vectorIcon != null) {
                    VisorIcon(
                        imageVector = vectorIcon,
                        tint = if (needsRepair) VisorColors.Warning else roleColor,
                        size = 15.dp,
                    )
                } else {
                    Image(
                        painter = painterResource(hudBuildingIconRes(type)),
                        contentDescription = null,
                        modifier = Modifier.width(16.dp).height(16.dp),
                        contentScale = ContentScale.Fit,
                        alpha = if (needsRepair) 0.75f else 1f,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // [V62e-6b] Одна строка «НАЗВАНИЕ · УР. N»: SansSerif Medium 11.5–12 sp.
                VisorText(
                    "${title.uppercase(Locale.US)} · УР. ${slot.effectiveLevel}",
                    style = VisorType.label.copy(
                        fontSize = if (narrowDrawer) 11.sp else 12.sp,
                        lineHeight = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.3.sp,
                    ),
                    color = Color(0xFFEAF2F8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // [V62e-6b] Тонкая горизонтальная полоса прогресса уровня/стройки:
                // ледяной циан #56D4EE на тёмном треке #132A3C.
                val visibleBarFraction = when {
                    levelBarFraction <= 0f -> 0f
                    upgradeProgress != null -> levelBarFraction.coerceIn(0.04f, 1f)
                    else -> levelBarFraction.coerceIn(0.10f, 1f)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(VisorColors.ProgressTrack, RoundedCornerShape(1.5.dp)),
                ) {
                    if (visibleBarFraction > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(visibleBarFraction)
                                .height(3.dp)
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color(0xFF2E9FC0), VisorColors.IceCyan),
                                    ),
                                    shape = RoundedCornerShape(1.5.dp),
                                ),
                        )
                    }
                }
            }
            if (actionLabel != null) {
                // [V62b] Кнопка действия на `hud_btn_action_glow/normal`:
                // ускорение за VC — янтарный текст без сплошной жёлтой заливки.
                val isSpeedup = slot.isUpgrading
                val showPriceRow = !isSpeedup && canUpgrade && upgradePriceEntries.isNotEmpty()
                HudPressSurface(
                    // [V62d-4] Без средств на складе не шлём запрос: предупреждение
                    // уже показано в карточке, тост поверх планеты не нужен.
                    onClick = {
                        if (isSpeedup) onSpeedUp() else if (hasUpgradeRes) onUpgrade()
                    },
                    modifier = Modifier
                        .heightIn(min = if (showPriceRow) 30.dp else 26.dp, max = if (showPriceRow) 42.dp else 28.dp)
                        .clip(buttonShape),
                    contentAlignment = Alignment.Center,
                ) {
                    // [V62e-5a] Кнопка действия: тёмное стекло #102434/#132C40,
                    // тонкая рамка #3B7B96/#52C7E0 и светлый текст #E6F4FA.
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(VisorColors.ActionFillTop, VisorColors.ActionFillBottom),
                                ),
                                buttonShape,
                            )
                            .border(
                                1.dp,
                                if (isSpeedup) VisorColors.ActionBorderActive else VisorColors.ActionBorder,
                                buttonShape,
                            ),
                    )
                    if (showPriceRow) {
                        Column(
                            modifier = Modifier.padding(horizontal = if (narrowDrawer) 5.dp else 7.dp, vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            VisorText(
                                actionLabel,
                                style = VisorType.micro.copy(
                                    fontSize = if (narrowDrawer) 8.sp else 8.5.sp,
                                    lineHeight = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp,
                                ),
                                color = VisorColors.ActionText,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                upgradePriceEntries.forEach { (icon, amount, color) ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        HudGlyph(icon, 8.dp, color)
                                        VisorText(
                                            amount,
                                            style = VisorType.micro.copy(
                                                fontSize = if (narrowDrawer) 7.5.sp else 8.sp,
                                                lineHeight = 9.sp,
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = 0.sp,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = color,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        VisorText(
                            actionLabel,
                            style = VisorType.micro.copy(
                                fontSize = if (narrowDrawer) 8.5.sp else 9.5.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp,
                            ),
                            color = if (isSpeedup && actionLabel.contains("VC")) {
                                Color(0xFFF5C451)
                            } else {
                                VisorColors.ActionText
                            },
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = if (narrowDrawer) 6.dp else 8.dp, vertical = 4.dp),
                        )
                    }
                }
            } else if (trailingGain != null) {
                VisorText(
                    trailingGain,
                    style = VisorType.micro.copy(
                        fontSize = if (narrowDrawer) 9.sp else 9.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.15.sp,
                    ),
                    color = trailingColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * [V43] Закреплённая кнопка действия слота.
 *
 * Раньше `УЛУЧШИТЬ` стояла в конце прокручиваемого содержимого и уезжала
 * за нижний край панели — под ценой оставался пустой тёмный блок.
 */
@Composable
private fun SlotStickyUpgrade(
    planet: Planet,
    slot: BuildingSlot,
    accent: Color,
    balanceConfig: BalanceConfig,
    onStartUpgrade: (BuildingSlot, BuildingType) -> Unit,
    rookieShieldLiftsOnHqUpgrade: Boolean = false,
) {
    val type = slot.type ?: return
    if (slot.isUpgrading) return
    val levelCap = PlanetBuildingRules.levelCap(planet, type, balanceConfig)
    if (slot.level >= levelCap) {
        VisorText(
            "МАКС. УР. $levelCap · ДАЛЬШЕ НЕ ПРОКАЧИВАЕТСЯ",
            style = VisorType.micro,
            color = VisorColors.Warning,
            maxLines = 1,
        )
        return
    }
    val targetLevel = slot.level + 1
    val blockedByHq = PlanetBuildingRules.requiresHqLevel(planet, type) && targetLevel > planet.hqLevel
    val cost = Economy.upgradeCost(type, slot.level)
    val hasRes = planet.resources.metal >= cost.metal &&
        planet.resources.gas >= cost.gas &&
        planet.resources.crystals >= cost.crystals
    val enabled = !slot.damaged && !blockedByHq && hasRes
    val label = when {
        slot.damaged -> "СНАЧАЛА РЕМОНТ"
        blockedByHq -> "НУЖЕН ШТАБ УР. $targetLevel"
        else -> "УЛУЧШИТЬ · УР. $targetLevel"
    }
    // [V60a] Кнопка на готовом PNG `hud_btn_action_*`, одна строка, без обрезки.
    HudPressSurface(
        onClick = { if (enabled) onStartUpgrade(slot, type) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
        contentAlignment = Alignment.Center,
    ) {
        // [V62e-5a] Кнопка действия: тёмное стекло #102434/#132C40,
        // рамка #52C7E0 или стальная #264359 в недоступном состоянии.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        if (enabled) {
                            listOf(VisorColors.ActionFillTop, VisorColors.ActionFillBottom)
                        } else {
                            listOf(
                                VisorColors.HudGlass.copy(alpha = 0.90f),
                                VisorColors.HudCard.copy(alpha = 0.90f),
                            )
                        },
                    ),
                    CutCornerShape(5.dp),
                )
                .border(
                    1.dp,
                    if (enabled) VisorColors.ActionBorderActive.copy(alpha = 0.85f) else VisorColors.BorderSubtle,
                    CutCornerShape(5.dp),
                ),
        )
        VisorText(
            label.uppercase(Locale.US),
            style = VisorType.micro.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
            ),
            color = if (enabled) VisorColors.ActionText else VisorColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

/** [17a] `@Preview` Split-экрана БАЗЫ: слева 3D-сфера, справа закреплённая панель. */
private fun previewBaseSplitPlanet(now: Long = 1_700_000_000_000L): Planet = Planet(
    id = "pl_base",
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
        ShipType(ShipClass.CARGO, ShipTier.MK1) to 2,
    ),
    garrison = mapOf(TroopType.INFANTRY to 12),
    orbit = 2,
)

@Preview(
    name = "Base Split 800x360 (1.0x font)",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Preview(
    name = "Base Split 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewBaseSplit800x360() {
    val now = 1_700_000_000_000L
    val planet = remember { previewBaseSplitPlanet(now) }
    Row(Modifier.fillMaxSize().background(VisorColors.Void)) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.44f)
                .background(VisorColors.BgDeep)
                .border(1.dp, VisorColors.Hairline),
            contentAlignment = Alignment.Center,
        ) {
            VisorText("3D-СФЕРА ПЛАНЕТЫ", style = VisorType.micro, color = VisorColors.TextDim)
        }
        PlanetBaseSplitPanel(
            planet = planet,
            faction = Faction.AEGIS,
            accent = VisorColors.AccentPrimary,
            now = now,
            selectedTab = BasePlanetTab.FLEET,
            onTabSelect = {},
            selectedSlotId = null,
            onSlotSelect = {},
            // Те же отступы, что в приложении: верхний HUD и нижний док.
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.56f)
                .padding(top = 44.dp, bottom = 76.dp, end = 8.dp),
            fleetContent = {
                VisorText("ОРБИТАЛЬНЫЙ ПАТРУЛЬ · 4 КОР.", style = VisorType.micro, color = VisorColors.TextPrimary)
                VisorText("ГРУЗОВЫЕ ТРАНСПОРТЫ: 2", style = VisorType.micro, color = VisorColors.VesperaSecondary)
                VisorPrimaryButton(
                    label = "ПЕРЕБРОСКА ФЛОТА",
                    onClick = {},
                    accent = VisorColors.AccentPrimary,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
                VisorPrimaryButton(
                    label = "ТРАНСПОРТ",
                    onClick = {},
                    accent = VisorColors.Gas,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            },
        )
    }
}
