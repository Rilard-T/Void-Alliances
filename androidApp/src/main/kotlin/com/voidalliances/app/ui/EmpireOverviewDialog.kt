package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.R
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.tech.TechTreeState
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipBuildOrder
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.raid.ActiveRaid
import java.util.Locale

/**
 * [UX-02] Сводка колоний «Империя»: быстрый обзор всех подконтрольных колоний
 * со складами `MTL / GAS / CRY`, активными стройками/верфью, повреждениями
 * инфраструктуры, стоящими флагманами и транспортами.
 */
@Composable
fun EmpireOverviewDialog(
    state: GameState,
    selectedPlanetId: String?,
    accent: Color,
    now: Long,
    onSelectColony: (Planet) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectSystem: (StarSystem) -> Unit = {},
) {
    val ownedPlanets = remember(state.player.id, state.planets) {
        state.planets.filter { it.ownerId == state.player.id }
    }
    val systemGroups = remember(state.systems, ownedPlanets) {
        val bySystem = ownedPlanets.groupBy { it.systemId }
        val ordered = mutableListOf<Pair<StarSystem, List<Planet>>>()
        state.systems.forEach { sys ->
            val list = bySystem[sys.id]
            if (!list.isNullOrEmpty()) {
                ordered += sys to list
            }
        }
        bySystem.forEach { (sysId, list) ->
            if (ordered.none { it.first.id == sysId }) {
                ordered += StarSystem(id = sysId, name = sysId, x = 0.0, y = 0.0) to list
            }
        }
        ordered
    }
    BackHandler(onBack = onClose)
    // Состояние прокрутки живёт на уровне диалога и не зависит от тиков `state`/`now`.
    val colonyListState = rememberLazyListState()

    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        val totalMetal = remember(ownedPlanets) { ownedPlanets.sumOf { it.resources.metal } }
        val totalGas = remember(ownedPlanets) { ownedPlanets.sumOf { it.resources.gas } }
        val totalCrystals = remember(ownedPlanets) { ownedPlanets.sumOf { it.resources.crystals } }
        VisorPanel(
            accent = VisorColors.AccentPrimary,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val hasScrollableOverflow by remember {
                    derivedStateOf {
                        colonyListState.canScrollForward || colonyListState.canScrollBackward
                    }
                }
                val canScrollDown by remember {
                    derivedStateOf { colonyListState.canScrollForward }
                }
                val visibleColonyCount by remember {
                    derivedStateOf {
                        colonyListState.layoutInfo.visibleItemsInfo.count { info ->
                            (info.key as? String)?.startsWith("colony_") == true
                        }
                    }
                }

                VisorModalHeader(
                    title = "ИМПЕРИЯ",
                    subtitle = "Подконтрольных колоний: ${ownedPlanets.size} · Сводка складов и производств",
                    hudIcon = HudIcons.Emblem,
                    accent = VisorColors.AccentPrimary,
                    onClose = onClose,
                )

                if (ownedPlanets.isNotEmpty()) {
                    VisorStatWell(Modifier.fillMaxWidth()) {
                        VisorText(
                            "ИТОГО (${ownedPlanets.size}):",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                        )
                        Row(
                            Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HudStatTag(HudIcons.Metal, "MTL ${formatAmount(totalMetal)}", textColor = HudColors.TextPrimary)
                            HudStatTag(HudIcons.Fuel, "GAS ${formatAmount(totalGas)}", textColor = HudColors.TextPrimary)
                            HudStatTag(HudIcons.Crystal, "CRY ${formatAmount(totalCrystals)}", textColor = HudColors.TextPrimary)
                            HudStatTag(HudIcons.Core, "VC ${state.player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                        }
                        if (hasScrollableOverflow && visibleColonyCount in 1 until ownedPlanets.size) {
                            VisorText(
                                "Видно $visibleColonyCount из ${ownedPlanets.size} ↕",
                                style = VisorType.micro,
                                color = VisorColors.AccentHighlight,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LazyColumn(
                        state = colonyListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .scrollEdgeFade(),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (ownedPlanets.isEmpty()) {
                            item(key = "empty") {
                                VisorText(
                                    "Нет подконтрольных колоний",
                                    style = VisorType.micro,
                                    color = VisorColors.TextSecondary,
                                )
                            }
                        } else {
                            systemGroups.forEach { (system, planetsInSystem) ->
                                item(key = "sys_${system.id}") {
                                    VisorPressableBox(
                                        onClick = { onSelectSystem(system) },
                                        accent = VisorColors.AccentPrimary,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            HudGlyph(
                                                icon = HudIcons.NavSystem,
                                                size = 14.dp,
                                                tint = HudColors.Accent,
                                            )
                                            VisorText(
                                                "${system.name.uppercase(Locale.US)} · ${planetsInSystem.size} ${ruPlural(planetsInSystem.size, "колония", "колонии", "колоний")}",
                                                style = VisorType.label,
                                                color = VisorColors.TextPrimary,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f),
                                            )
                                            VisorText(
                                                "СИСТЕМА →",
                                                style = VisorType.micro,
                                                color = VisorColors.AccentPrimary,
                                            )
                                        }
                                    }
                                }
                                items(planetsInSystem, key = { "colony_${it.id}" }) { planet ->
                                    val activeRaid = state.activeRaids
                                        .filter { it.targetPlanetId == planet.id && it.arrivesAt > now }
                                        .minByOrNull { it.arrivesAt }
                                    val hasReadyMission = state.fleets.any { mission ->
                                        mission.ownerId == state.player.id &&
                                            (mission.originPlanetId == planet.id || mission.targetPlanetId == planet.id) &&
                                            mission.status == MissionStatus.ARRIVED &&
                                            mission.orbitEndsAt <= now
                                    }
                                    EmpireColonyRow(
                                        planet = planet,
                                        player = state.player,
                                        selected = planet.id == selectedPlanetId,
                                        incomingRaid = activeRaid,
                                        hasReadyMission = hasReadyMission,
                                        accent = VisorColors.AccentPrimary,
                                        now = now,
                                        balanceConfig = state.balanceConfig,
                                        techTree = state.techTree,
                                        onClick = { onSelectColony(planet) },
                                    )
                                }
                            }
                        }
                    }

                    // [V65d-2] Явный вертикальный индикатор прокрутки строго вне текста колоний.
                    if (hasScrollableOverflow) {
                        EmpireScrollTrack(
                            listState = colonyListState,
                            modifier = Modifier
                                .width(5.dp)
                                .fillMaxHeight()
                                .padding(vertical = 2.dp),
                        )
                    }
                }

                // Ненавязчивая нижняя полоса вне карточек, когда ниже скрыты ещё колонии из «ИТОГО».
                if (canScrollDown) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(3.dp))
                            .background(VisorColors.BgDeep.copy(alpha = 0.82f))
                            .border(0.8.dp, VisorColors.BorderSubtle, RoundedCornerShape(3.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorText(
                            "Прокрутите список ниже ▾ — ещё колонии учтены в «ИТОГО»",
                            style = VisorType.micro,
                            color = VisorColors.AccentHighlight,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmpireColonyRow(
    planet: Planet,
    player: PlayerProfile,
    selected: Boolean,
    incomingRaid: ActiveRaid?,
    hasReadyMission: Boolean = false,
    accent: Color,
    now: Long,
    /** [A5] Баланс и техи для расчёта добычи в час. */
    balanceConfig: BalanceConfig = BalanceConfig.default(),
    techTree: TechTreeState = TechTreeState(),
    onClick: () -> Unit,
) {
    val damagedCount = planet.slots.count { CaptureDamage.needsRepair(it) }
    val activeSlot = planet.slots.firstOrNull { it.isUpgrading }
    val firstShipOrder = planet.shipBuildQueue.firstOrNull()
    val firstTroopOrder = planet.troopBuildQueue.firstOrNull()
    val carriers = planet.stationedFleet.entries
        .filter { (ship, count) -> ship.hull == ShipClass.CARRIER && count > 0 }
        .map { it.key }
    val transportCount = planet.stationedFleet.entries
        .filter { (ship, count) -> ship.hull == ShipClass.CARGO && count > 0 }
        .sumOf { it.value }

    val rowAccent = when {
        incomingRaid != null -> VisorColors.PirateRaid
        selected -> VisorColors.AccentHighlight
        damagedCount > 0 -> VisorColors.Warning
        else -> accent
    }

    VisorPressableBox(
        onClick = onClick,
        accent = rowAccent,
        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudGlyph(
                    icon = HudIcons.NavBase,
                    size = 15.dp,
                    tint = if (selected) VisorColors.AccentHighlight else HudColors.Accent,
                )
                VisorText(
                    planet.name.uppercase(Locale.US),
                    style = VisorType.label,
                    color = if (selected) VisorColors.AccentHighlight else VisorColors.TextPrimary,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                val hasActiveWork = activeSlot != null || firstShipOrder != null || firstTroopOrder != null
                val hasDamaged = planet.slots.any { it.type != null && it.integrity < 100 }
                val storageCap = Economy.storageCapacity(planet).coerceAtLeast(1.0)
                val maxStockRatio = maxOf(
                    planet.resources.metal,
                    planet.resources.gas,
                    planet.resources.crystals,
                ) / storageCap
                if (hasActiveWork) {
                    HudGlyph(icon = HudIcons.Wrench, size = 13.dp, tint = HudColors.Accent)
                }
                if (carriers.isNotEmpty()) {
                    HudGlyph(icon = HudIcons.Fleet, size = 13.dp, tint = Color(0xFFE6F1FC))
                }
                if (hasDamaged) {
                    VisorIcon(imageVector = VisorIcons.AlertDamage, tint = VisorColors.Danger, size = 13.dp)
                } else if (maxStockRatio >= 0.95) {
                    VisorBadge(text = "СКЛАД ≥95%", color = VisorColors.Danger)
                } else if (maxStockRatio >= 0.80) {
                    VisorBadge(text = "СКЛАД ≥80%", color = VisorColors.Warning)
                }
                val hasDamagedFlagship = carriers.any { carrier ->
                    FlagshipConditions.of(player, planet.id, carrier).damaged
                }
                if (hasReadyMission) {
                    VisorBadge(text = "ГОТОВО", color = VisorColors.Gas)
                } else if (activeSlot == null && !hasDamaged && !hasDamagedFlagship && incomingRaid == null) {
                    VisorBadge(text = "СВОБОДНА", color = VisorColors.Gas)
                }
                VisorBadge(
                    text = "ШТАБ ${planet.hqLevel}",
                    color = if (selected) VisorColors.AccentHighlight else VisorColors.AccentPrimary,
                )
                if (damagedCount > 0) {
                    VisorBadge(text = "ПОВР. $damagedCount", color = VisorColors.Warning)
                }
                if (incomingRaid != null) {
                    VisorBadge(text = "НАЛЁТ", color = VisorColors.PirateRaid)
                }
            }

            // [V65d-2] Три компактных индикатора заполненности локальных складов (MTL / GAS / CRY)
            // в % от капа (янтарный >= 80%, красный >= 95%) вместе с часовой добычей.
            val storageCap = Economy.storageCapacity(planet).coerceAtLeast(1.0)
            val production = Economy.productionPerSecond(planet, player.faction, balanceConfig, techTree)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColonyResourceFillCell(
                    icon = HudIcons.Metal,
                    code = "MTL",
                    amount = planet.resources.metal,
                    capacity = storageCap,
                    ratePerHour = production.metal * Economy.SECONDS_PER_HOUR,
                    normalTint = VisorColors.Metal,
                    modifier = Modifier.weight(1f),
                )
                ColonyResourceFillCell(
                    icon = HudIcons.Fuel,
                    code = "GAS",
                    amount = planet.resources.gas,
                    capacity = storageCap,
                    ratePerHour = production.gas * Economy.SECONDS_PER_HOUR,
                    normalTint = VisorColors.Gas,
                    modifier = Modifier.weight(1f),
                )
                ColonyResourceFillCell(
                    icon = HudIcons.Crystal,
                    code = "CRY",
                    amount = planet.resources.crystals,
                    capacity = storageCap,
                    ratePerHour = production.crystals * Economy.SECONDS_PER_HOUR,
                    normalTint = VisorColors.Crystals,
                    modifier = Modifier.weight(1f),
                )
            }

            val buildStatus = buildList {
                if (activeSlot != null) {
                    val rem = ((activeSlot.upgradeCompletesAt ?: now) - now).coerceAtLeast(0L)
                    val bName = activeSlot.type?.let(::shortName) ?: "Слот"
                    add("Стройка: $bName ур. ${activeSlot.level + 1} · ${formatDuration(rem)}")
                }
                if (firstShipOrder != null) {
                    val rem = (firstShipOrder.completesAt - now).coerceAtLeast(0L)
                    add("Верфь ×${planet.shipBuildQueue.sumOf { it.remainingCount }} · ${formatDuration(rem)}")
                } else if (firstTroopOrder != null) {
                    val rem = (firstTroopOrder.completesAt - now).coerceAtLeast(0L)
                    add("Казармы ×${planet.troopBuildQueue.sumOf { it.remainingCount }} · ${formatDuration(rem)}")
                }
            }.joinToString(" · ")

            if (buildStatus.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    HudGlyph(icon = HudIcons.Wrench, size = 12.dp, tint = HudColors.Accent)
                    VisorText(
                        buildStatus,
                        style = VisorType.micro,
                        color = VisorColors.AccentHighlight,
                        maxLines = 2,
                    )
                }
            }

            if (carriers.isNotEmpty() || transportCount > 0) {
                // [A5] Флот и транспорты идут отдельными строками: на масштабе
                // `105%` строка `MTL ... · ФЛОТ ...` больше не режется справа.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (carriers.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HudGlyph(
                                icon = HudIcons.Fleet,
                                tint = HudColors.Accent,
                                size = 13.dp,
                            )
                            val carrierText = carriers.joinToString(", ") { carrier ->
                                val name = FlagshipNames.nameOf(player, planet.id, carrier)
                                val cond = FlagshipConditions.of(player, planet.id, carrier)
                                if (cond.damaged) "$name (РЕМОНТ)" else "$name ${carrier.tier.name}"
                            }
                            VisorText(
                                carrierText.uppercase(Locale.US),
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (transportCount > 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HudGlyph(
                                icon = HudIcons.Box,
                                tint = HudColors.TextSecondary,
                                size = 13.dp,
                            )
                            VisorText(
                                "Транспортов: $transportCount",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * [V65d-2] Ячейка ресурса колонии: объём, часовая выработка, процент заполнения склада и мини-шкала
 * (янтарная при `>= 80%`, красная при `>= 95%`).
 */
@Composable
private fun ColonyResourceFillCell(
    icon: Int,
    code: String,
    amount: Double,
    capacity: Double,
    ratePerHour: Double,
    normalTint: Color,
    modifier: Modifier = Modifier,
) {
    val safeCap = capacity.coerceAtLeast(1.0)
    val ratio = (amount / safeCap).coerceIn(0.0, 1.0).toFloat()
    // [V70a-2] Заполнение склада не может превышать 100% даже при оверфлоу/бонусе.
    val pct = kotlin.math.round((amount / safeCap).coerceIn(0.0, 1.0) * 100.0).toInt().coerceIn(0, 100)
    val statusColor = when {
        ratio >= 0.95f -> VisorColors.Danger
        ratio >= 0.80f -> VisorColors.Warning
        else -> normalTint
    }
    val pctColor = when {
        ratio >= 0.95f -> VisorColors.Danger
        ratio >= 0.80f -> VisorColors.Warning
        else -> VisorColors.TextSecondary
    }
    val cellShape = remember { RoundedCornerShape(3.dp) }
    val borderColor = when {
        ratio >= 0.95f -> VisorColors.Danger.copy(alpha = 0.65f)
        ratio >= 0.80f -> VisorColors.Warning.copy(alpha = 0.55f)
        else -> VisorColors.PanelBorder.copy(alpha = 0.65f)
    }
    Column(
        modifier = modifier
            .clip(cellShape)
            .background(VisorColors.PanelGlassBottom.copy(alpha = 0.86f), cellShape)
            .border(0.8.dp, borderColor, cellShape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudGlyph(icon = icon, size = 11.dp, tint = statusColor)
            VisorText(
                "$code ${formatEmpireAmount(amount)}",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            VisorText(
                "$pct%",
                style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                color = pctColor,
                maxLines = 1,
            )
        }
        VisorProgressBar(
            fraction = ratio,
            fillColor = statusColor,
            height = 3.dp,
        )
        VisorText(
            "+${formatEmpireAmount(ratePerHour)}/ч · кап ${formatEmpireAmount(safeCap)}",
            style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
            color = VisorColors.TextSecondary,
            maxLines = 1,
        )
    }
}

/** [V70a-2] Единый формат чисел в карточке колонии: `1 000..9 999` с пробелом тысяч, `>= 10 000` через `K`/`M`. */
private fun formatEmpireAmount(value: Double): String {
    val rounded = kotlin.math.round(value).toLong()
    return if (rounded in 1_000L..9_999L) {
        val thousands = rounded / 1_000L
        val rem = rounded % 1_000L
        String.format(java.util.Locale.US, "%d %03d", thousands, rem)
    } else {
        formatAmount(value)
    }
}

/** [V65d-2] Внешний трек прокрутки списка колоний (не перекрывает текст строк). */
@Composable
private fun EmpireScrollTrack(
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val thumbBounds by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val visible = info.visibleItemsInfo.size
            if (total <= 0 || visible <= 0 || visible >= total) {
                0f to 1f
            } else {
                val frac = (visible.toFloat() / total.toFloat()).coerceIn(0.16f, 0.85f)
                val maxIndex = (total - visible).coerceAtLeast(1)
                val progress = (listState.firstVisibleItemIndex.toFloat() / maxIndex.toFloat()).coerceIn(0f, 1f)
                val start = progress * (1f - frac)
                start to frac
            }
        }
    }
    Canvas(modifier) {
        val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        drawRoundRect(
            color = VisorColors.ProgressTrack,
            cornerRadius = corner,
        )
        val (startFraction, heightFraction) = thumbBounds
        val thumbH = (size.height * heightFraction).coerceAtLeast(14.dp.toPx()).coerceAtMost(size.height)
        val thumbTop = ((size.height - thumbH) * (startFraction / (1f - heightFraction).coerceAtLeast(0.001f)))
            .coerceIn(0f, (size.height - thumbH).coerceAtLeast(0f))
        drawRoundRect(
            color = VisorColors.AccentHighlight.copy(alpha = 0.88f),
            topLeft = Offset(0f, thumbTop),
            size = Size(size.width, thumbH),
            cornerRadius = corner,
        )
    }
}

@Composable
private fun EmpireOverviewPreviewSample() {
    val now = 1_700_000_000_000L
    val player = PlayerProfile(
        id = "p1",
        nickname = "COMMANDER",
        faction = Faction.AEGIS,
        voidCores = 24,
        flagshipNames = mapOf("pl_1:CARRIER_MK1" to "Аврора"),
    )
    val planet1 = Planet(
        id = "pl_1",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        orbit = 1,
        resources = Resources(metal = 14_200.0, gas = 6_450.0, crystals = 1_920.0),
        slots = listOf(
            BuildingSlot(0, BuildingType.HQ, level = 5, upgradeCompletesAt = now + 240_000L),
            BuildingSlot(1, BuildingType.SHIPYARD, level = 2),
        ),
        shipBuildQueue = listOf(
            ShipBuildOrder("o1", ShipType(ShipClass.FIGHTER, ShipTier.MK1), 2, now + 90_000L),
        ),
        stationedFleet = mapOf(
            ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
            ShipType(ShipClass.CARGO, ShipTier.MK1) to 3,
        ),
    )
    val planet2 = Planet(
        id = "pl_2",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Vesta Outpost",
        biome = Biome.ICE,
        orbit = 3,
        resources = Resources(metal = 2_100.0, gas = 840.0, crystals = 150.0),
        slots = listOf(
            BuildingSlot(0, BuildingType.HQ, level = 2),
            BuildingSlot(1, BuildingType.METAL_MINE, level = 2, integrity = 68),
        ),
        stationedFleet = mapOf(
            ShipType(ShipClass.CARGO, ShipTier.MK1) to 1,
        ),
    )
    val state = GameState(
        player = player,
        systems = listOf(StarSystem(id = "sys_1", name = "Solis", x = 0.0, y = 0.0)),
        planets = listOf(planet1, planet2),
        serverTimestamp = now,
    )
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        EmpireOverviewDialog(
            state = state,
            selectedPlanetId = planet1.id,
            accent = VisorColors.AccentPrimary,
            now = now,
            onSelectColony = {},
            onClose = {},
        )
    }
}

@Preview(name = "Empire Overview 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewEmpireOverview800x360() {
    EmpireOverviewPreviewSample()
}

@Preview(
    name = "Empire Overview 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewEmpireOverviewLargeFont800x360() {
    EmpireOverviewPreviewSample()
}
