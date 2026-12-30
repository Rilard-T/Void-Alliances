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
import com.voidalliances.core.raid.RaidAttackerKind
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
internal fun drawerCardRadius(): Dp =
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
                val raidHeader = if (incomingRaid.attackerKind == RaidAttackerKind.AI_ALLIANCE) {
                    val attacker = raidIntel.attackerLabel.ifBlank {
                        incomingRaid.attackerLabel.ifBlank { "ПИРАТЫ" }
                    }
                    "НАЛЁТ · $attacker · ${raidIntel.timingLabel}"
                } else {
                    "НАЛЁТ ПИРАТОВ · ${raidIntel.timingLabel}"
                }
                VisorText(
                    raidHeader,
                    style = VisorType.micro,
                    color = VisorColors.PirateRaid,
                    maxLines = 2,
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
    PlanetActionDetails(
        planet = planet,
        faction = faction,
        accent = accent,
        localResources = localResources,
        balanceConfig = balanceConfig,
        techTree = techTree,
        warpBeacon = warpBeacon,
        warpBeaconRules = warpBeaconRules,
        onBuildWarpBeacon = onBuildWarpBeacon,
        onRepairWarpBeacon = onRepairWarpBeacon,
        damagedSlots = damagedSlots,
        damagedCount = damagedCount,
        orbitalDefenseLevel = orbitalDefenseLevel,
        onRepairAll = onRepairAll,
        onRepairSlot = onRepairSlot,
    )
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


/** Вкладки закреплённой тактической панели БАЗЫ (Split-экран, проход 17a). */
enum class BasePlanetTab(val title: String) {
    // [V26-05] Вкладка показывает именно слоты (`СЛОТЫ / ФЛОТ / ИНФО`).
    BUILDINGS("СЛОТЫ"),
    FLEET("ФЛОТ"),
    INFO("ИНФО"),
}
