package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FleetTroopOverview
import com.voidalliances.core.fleet.FleetTroopSummary
import com.voidalliances.core.fleet.TransportRunTimings
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import java.util.Locale

/** Вкладки единого меню флота. */
private enum class FleetTab(val label: String) {
    CARRIER("ФЛАГМАН"),
    TRANSPORT("ТРАНСПОРТ"),
}

/**
 * Единое меню флота: «Авианосец» (флагман как ядро флота) и «Транспорт»
 * (грузовые корабли, трюм и маршруты доставки вне боевого строя).
 *
 * Все числа пересчитываются из авторитетного [GameState]. План десанта и
 * выбранный флагман по планетам общие с окном отправки миссии, поэтому при
 * переключении между экранами выбор не теряется. Имя флагмана хранится в
 * профиле (`PlayerProfile.flagshipName`) и переживает перелёты.
 */
@Composable
fun FleetTroopScreen(
    state: GameState,
    accent: Color,
    plans: Map<String, Map<TroopType, Int>> = emptyMap(),
    onPlansChange: (Map<String, Map<TroopType, Int>>) -> Unit = {},
    flagships: Map<String, ShipType> = emptyMap(),
    onFlagshipsChange: (Map<String, ShipType>) -> Unit = {},
    flagshipLimit: Int = 1,
    now: Long = state.serverTimestamp,
    /** Быстрый вход из карточки колонии: сразу открыть «ТРАНСПОРТ» с этой целью. */
    initialTransportTargetId: String? = null,
    onRenameFlagship: (String) -> Unit = {},
    onRelocateFlagship: (
        originPlanetId: String,
        targetPlanetId: String,
        flagship: ShipType,
        ships: Map<ShipType, Int>,
        troops: Map<TroopType, Int>,
    ) -> Unit = { _, _, _, _, _ -> },
    onLaunchTransport: (
        originPlanetId: String,
        targetPlanetId: String,
        ships: Map<ShipType, Int>,
        cargo: Resources,
    ) -> Unit = { _, _, _, _ -> },
    /** Апгрейд существующего флагмана на следующий тир на планете остановки. */
    onUpgradeFlagship: (planetId: String, flagship: ShipType) -> Unit = { _, _ -> },
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fleetKey = remember(state.player.id, state.planets, state.fleets, state.flagshipLoads) {
        val owned = state.planets
            .filter { it.ownerId == state.player.id }
            .map { listOf(it.id, it.hqLevel, it.stationedFleet, it.garrison, it.shipBuildQueue, it.troopBuildQueue) }
        val fleetKeys = state.fleets
            .filter { it.ownerId == state.player.id }
            .map { listOf(it.missionId, it.status, it.originPlanetId, it.targetPlanetId, it.ships, it.troops) }
        owned to fleetKeys
    }
    val summaries = remember(fleetKey) { FleetTroopOverview.summarize(state) }
    val totals = remember(fleetKey) { FleetTroopOverview.totals(state) }
    val flagshipCount = remember(fleetKey) { FleetLoadout.empireFlagshipCount(state) }
    val ownedPlanets = remember(state.player.id, state.planets) {
        state.planets.filter { it.ownerId == state.player.id }
    }
    // Для быстрого входа цель известна, а отправителя выбираем детерминированно:
    // ближайшая по списку своя колония с транспортом на орбите.
    val transportOriginId = remember(initialTransportTargetId, ownedPlanets) {
        val targetId = initialTransportTargetId
        if (targetId == null) null
        else ownedPlanets.firstOrNull {
            it.id != targetId && FleetLoadout.transportShips(it.stationedFleet).isNotEmpty()
        }?.id ?: ownedPlanets.firstOrNull { it.id != targetId }?.id
    }
    val carrierMission = remember(fleetKey) {
        state.fleets.firstOrNull { mission ->
            mission.ownerId == state.player.id &&
                mission.ships.any { (ship, count) -> ship.hull == ShipClass.CARRIER && count > 0 }
        }
    }
    val corePlanet = remember(fleetKey) {
        ownedPlanets.firstOrNull { FleetLoadout.flagshipCandidates(it.stationedFleet).isNotEmpty() }
    }
    val coreFlagship = remember(fleetKey, corePlanet?.id, flagships[corePlanet?.id]) {
        carrierMission?.ships?.entries
            ?.firstOrNull { it.key.hull == ShipClass.CARRIER && it.value > 0 }
            ?.key
            ?: corePlanet?.let { planet ->
                FleetLoadout.resolveFlagship(planet.stationedFleet, flagships[planet.id])
            }
    }
    val coreEscort = remember(fleetKey, corePlanet?.id, coreFlagship?.id) {
        carrierMission?.ships
            ?.filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO }
            ?.filterValues { it > 0 }
            ?: state.flagshipLoads
                .firstOrNull {
                    it.planetId == corePlanet?.id &&
                        it.flagship.id == coreFlagship?.id &&
                        it.escorts.isNotEmpty()
                }
                ?.escorts
                .orEmpty()
    }
    val coreTroops = carrierMission?.troops ?: plans[corePlanet?.id].orEmpty()
    val transportMissions = remember(fleetKey) {
        state.fleets.filter { it.ownerId == state.player.id && it.missionType == MissionType.TRANSPORT }
    }

    var tab by remember(initialTransportTargetId) {
        mutableStateOf(if (initialTransportTargetId != null) FleetTab.TRANSPORT else FleetTab.CARRIER)
    }
    val flagshipName = state.player.flagshipName.ifBlank { "ФЛАГМАН" }
    val positionText = when {
        carrierMission != null -> missionPosition(carrierMission, now)
        corePlanet != null -> "${corePlanet.name.uppercase(Locale.US)} · ОРБИТА ${corePlanet.orbit}"
        else -> "НЕТ АВИАНОСЦА В ИМПЕРИИ"
    }
    // Цена апгрейда — разница стоимости тиров, платится со склада планеты
    // остановки. Пока флагман в полёте или на максимуме, кнопка заблокирована.
    val upgradeNextTier = coreFlagship?.let { FlagshipUpgrade.nextTier(it.tier) }
    val upgradeCost = if (coreFlagship != null && upgradeNextTier != null) {
        FlagshipUpgrade.cost(coreFlagship, upgradeNextTier)
    } else {
        null
    }
    val upgradeBlockedReason: String? = when {
        coreFlagship == null -> "НЕТ АВИАНОСЦА ДЛЯ АПГРЕЙДА"
        carrierMission != null -> "ФЛАГМАН В ПОЛЁТЕ: АПГРЕЙД НА ПЛАНЕТЕ ОСТАНОВКИ"
        upgradeNextTier == null -> "ФЛАГМАН УЖЕ MK3"
        upgradeCost != null && corePlanet != null && !corePlanet.resources.covers(upgradeCost) ->
            "НЕ ХВАТАЕТ РЕСУРСОВ НА ПЛАНЕТЕ ОСТАНОВКИ"
        else -> null
    }

    BackHandler(onBack = onClose)

    VisorModalBackdrop(
        onDismiss = onClose,
        modifier = modifier,
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        val cardMaxWidth = if (spec.drawerTwoColumns) maxOf(spec.modalMaxWidth, 640.dp) else spec.modalMaxWidth
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = cardMaxWidth)
                .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(240.dp)),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VisorModalHeader(
                    title = "ФЛОТ",
                    onClose = onClose,
                    accent = accent,
                )

                VisorTabStrip(
                    tabs = FleetTab.entries.map { it.label to null },
                    selectedIndex = FleetTab.entries.indexOf(tab).coerceAtLeast(0),
                    accent = accent,
                    onSelect = { idx -> tab = FleetTab.entries[idx] },
                    height = 24.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

                when (tab) {
                    FleetTab.CARRIER -> {
                        LazyColumn(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "fleet-summary") {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    VisorText(
                                        "КОРАБЛИ: ${totals.shipCount} · ДЕСАНТ НА ПЛАНЕТАХ: ${totals.garrisonCount} · " +
                                            "В ПОЛЁТЕ: ${totals.inTransitShipCount} КОР. / ${totals.inTransitTroopCount} ДЕС.",
                                        style = VisorType.micro,
                                        color = VisorColors.TextDim,
                                        maxLines = 2,
                                    )
                                    VisorText(
                                        "ФЛАГМАНЫ ИМПЕРИИ: $flagshipCount / $flagshipLimit · " +
                                            "ИМЯ: ${flagshipName.uppercase(Locale.US)}",
                                        style = VisorType.micro,
                                        color = if (flagshipCount >= flagshipLimit) VisorColors.Warning else VisorColors.TextDim,
                                        maxLines = 2,
                                    )
                                }
                            }
                            item(key = "core") {
                                FlagshipCoreCard(
                                    name = flagshipName,
                                    flagship = coreFlagship,
                                    position = positionText,
                                    escort = coreEscort,
                                    troops = coreTroops,
                                    canRelocate = carrierMission == null && corePlanet != null && coreFlagship != null,
                                    targets = ownedPlanets.filter { it.id != corePlanet?.id },
                                    accent = accent,
                                    onRename = onRenameFlagship,
                                    upgradeTarget = upgradeNextTier,
                                    upgradeCost = upgradeCost,
                                    upgradeBlockedReason = upgradeBlockedReason,
                                    onUpgrade = {
                                        if (corePlanet != null && coreFlagship != null) {
                                            onUpgradeFlagship(corePlanet.id, coreFlagship)
                                        }
                                    },
                                    onRelocate = { targetId ->
                                        if (corePlanet != null && coreFlagship != null) {
                                            onRelocateFlagship(
                                                corePlanet.id,
                                                targetId,
                                                coreFlagship,
                                                mapOf(coreFlagship to 1) + coreEscort,
                                                coreTroops,
                                            )
                                        }
                                    },
                                )
                            }
                            if (summaries.isEmpty()) {
                                item(key = "empty") {
                                    VisorText(
                                        "НЕТ КОЛОНИЙ ПОД КОНТРОЛЕМ",
                                        style = VisorType.micro,
                                        color = VisorColors.TextDim,
                                    )
                                }
                            } else {
                                items(summaries, key = { it.planetId }) { summary ->
                                    val rawPlan = plans[summary.planetId].orEmpty()
                                    val normalizedPlan = remember(summary.ships, summary.garrison, rawPlan) {
                                        FleetLoadout.normalize(summary.ships, summary.garrison, rawPlan)
                                    }
                                    val resolvedFlagship = remember(summary.ships, flagships[summary.planetId]) {
                                        FleetLoadout.resolveFlagship(summary.ships, flagships[summary.planetId])
                                    }
                                    FleetTroopPlanetCard(
                                        summary = summary,
                                        accent = accent,
                                        twoColumns = spec.drawerTwoColumns,
                                        flagshipName = flagshipName,
                                        plan = normalizedPlan,
                                        flagship = resolvedFlagship,
                                        onFlagshipChange = { ship ->
                                            onFlagshipsChange(flagships + (summary.planetId to ship))
                                        },
                                        onPlanChange = { next ->
                                            onPlansChange(plans + (summary.planetId to next))
                                        },
                                    )
                                }
                            }
                        }
                    }
                    FleetTab.TRANSPORT -> {
                        val transportSummaries = remember(summaries) {
                            summaries.filter { FleetLoadout.transportShips(it.ships).isNotEmpty() }
                        }
                        val transportListState = rememberLazyListState()
                        LaunchedEffect(transportOriginId, transportSummaries) {
                            if (transportOriginId != null) {
                                val index = transportSummaries.indexOfFirst { it.planetId == transportOriginId }
                                // Строка 0 — подсказка вкладки, дальше карточки колоний с транспортом.
                                if (index >= 0) transportListState.scrollToItem(index + 1)
                            }
                        }
                        LazyColumn(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            state = transportListState,
                            contentPadding = PaddingValues(bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "cargo-note") {
                                VisorText(
                                    "КОРАБЛИ: ${totals.shipCount} · ГРУЗОВЫЕ КОРАБЛИ ЛЕТЯТ ВНЕ БОЕВОГО СТРОЯ: ПОСЛЕ ДОСТАВКИ ОСТАЮТСЯ НА ПЛАНЕТЕ НАЗНАЧЕНИЯ.",
                                    style = VisorType.micro,
                                    color = VisorColors.TextDim,
                                    maxLines = 3,
                                )
                            }
                            if (transportSummaries.isEmpty()) {
                                item(key = "empty-cargo") {
                                    VisorText(
                                        if (summaries.isEmpty()) "НЕТ КОЛОНИЙ ПОД КОНТРОЛЕМ"
                                        else "НЕТ ТРАНСПОРТОВ НА КОЛОНИЯХ — ПОСТРОЙТЕ ТРАНСПОРТ В ВЕРФИ",
                                        style = VisorType.micro,
                                        color = VisorColors.TextDim,
                                    )
                                }
                            } else {
                                items(transportSummaries, key = { "cargo-${it.planetId}" }) { summary ->
                                    CargoPlanetCard(
                                        summary = summary,
                                        state = state,
                                        now = now,
                                        accent = accent,
                                        transportMissions = transportMissions,
                                        targets = ownedPlanets.filter { it.id != summary.planetId },
                                        initialTargetId = if (summary.planetId == transportOriginId) {
                                            initialTransportTargetId
                                        } else {
                                            null
                                        },
                                        highlighted = summary.planetId == transportOriginId,
                                        onLaunchTransport = onLaunchTransport,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Карточка флагмана как ядра флота: имя, позиция, эскорт, десант и
 * переименование/перемещение. Перемещение отправляет авианосец в `DEPLOY`
 * миссию только на свою планету — чужие цели остаются в окне атаки.
 */
@Composable
private fun FlagshipCoreCard(
    name: String,
    flagship: ShipType?,
    position: String,
    escort: Map<ShipType, Int>,
    troops: Map<TroopType, Int>,
    canRelocate: Boolean,
    targets: List<Planet>,
    accent: Color,
    onRename: (String) -> Unit,
    upgradeTarget: ShipTier? = null,
    upgradeCost: Resources? = null,
    upgradeBlockedReason: String? = null,
    onUpgrade: () -> Unit = {},
    onRelocate: (String) -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    var draft by remember(name) { mutableStateOf(name) }
    var moving by remember { mutableStateOf(false) }
    var targetId by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.VoidCores.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VisorText("ЯДРО ФЛОТА · ФЛАГМАН", style = VisorType.micro, color = VisorColors.VoidCores)
                VisorText(
                    name.uppercase(Locale.US),
                    style = VisorType.label,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                )
            }
            if (flagship != null) {
                VisorBadge(
                    text = "${flagship.hull.displayName.uppercase(Locale.US)} ${flagship.tier.name}",
                    color = VisorColors.VoidCores,
                )
            }
        }

        VisorText(position, style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
        VisorText(
            "ЭСКОРТ: " + if (escort.isEmpty()) "НЕ ЗАГРУЖЕН (ОТКРОЙТЕ АНГАР В ОКНЕ ОТПРАВКИ)"
            else escort.entries.joinToString(" · ") { "${it.key.hull.displayName} ${it.key.tier.name} × ${it.value}" },
            style = VisorType.micro,
            color = if (escort.isEmpty()) VisorColors.TextDim else VisorColors.TextPrimary,
            maxLines = 2,
        )
        VisorText(
            "ДЕСАНТ: " + if (troops.isEmpty()) "НЕТ"
            else troops.entries.joinToString(" · ") { "${it.key.displayName} ${it.value}" },
            style = VisorType.micro,
            color = if (troops.isEmpty()) VisorColors.TextDim else VisorColors.Gas,
            maxLines = 2,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = if (renaming) "ОТМЕНА" else "ПЕРЕИМЕНОВАТЬ",
                accent = VisorColors.TextDim,
                onClick = {
                    renaming = !renaming
                    if (!renaming) draft = name
                },
                modifier = Modifier.height(20.dp),
            )
            if (canRelocate) {
                VisorButton(
                    label = if (moving) "ОТМЕНА" else "ПЕРЕМЕСТИТЬ",
                    accent = VisorColors.VoidCores,
                    onClick = {
                        moving = !moving
                        if (!moving) targetId = null
                    },
                    modifier = Modifier.height(20.dp),
                )
            }
        }

        if (flagship != null) {
            val priceText = upgradeCost?.let {
                "${it.metal.toLong()} M · ${it.gas.toLong()} G · ${it.crystals.toLong()} C"
            }
            VisorText(
                if (upgradeTarget != null) {
                    "АПГРЕЙД ${flagship.tier.name} → ${upgradeTarget.name}: ${priceText ?: "БЕСПЛАТНО"} · РАЗНИЦА ТИРОВ"
                } else {
                    "МАКСИМАЛЬНЫЙ ТИР ${flagship.tier.name}"
                },
                style = VisorType.micro,
                color = if (upgradeBlockedReason == null) VisorColors.TextPrimary else VisorColors.TextDim,
                maxLines = 2,
            )
            if (upgradeBlockedReason != null) {
                VisorText(
                    upgradeBlockedReason,
                    style = VisorType.micro,
                    color = VisorColors.VesperaSecondary,
                    maxLines = 2,
                )
            }
            VisorButton(
                label = if (upgradeTarget != null) "АПГРЕЙД ДО ${upgradeTarget.name}" else "МАКСИМАЛЬНЫЙ ТИР",
                accent = VisorColors.VoidCores,
                enabled = upgradeBlockedReason == null && upgradeTarget != null,
                onClick = onUpgrade,
                modifier = Modifier.widthIn(min = 168.dp).height(22.dp),
            )
        }

        if (renaming) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    decorationBox = { inner ->
                        if (draft.isBlank()) {
                            VisorText("ИМЯ ФЛАГМАНА", style = VisorType.micro, color = VisorColors.TextDim)
                        }
                        inner()
                    },
                )
                VisorButton(
                    label = "СОХРАНИТЬ",
                    accent = accent,
                    onClick = {
                        onRename(draft.trim().ifBlank { "ФЛАГМАН" })
                        renaming = false
                    },
                    modifier = Modifier.height(22.dp),
                )
            }
        }

        if (moving && canRelocate) {
            VisorText(
                "КУДА ПЕРЕМЕСТИТЬ: СВОЯ ПЛАНЕТА · БЕЗ БОЯ · ДЕСАНТ ЛЕТИТ С АВИАНОСЦЕМ",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
            if (targets.isEmpty()) {
                VisorText("НЕТ ДРУГИХ КОЛОНИЙ", style = VisorType.micro, color = VisorColors.TextDim)
            }
            targets.forEach { target ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        target.name.uppercase(Locale.US),
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    VisorButton(
                        label = if (targetId == target.id) "ВЫБРАНО" else "ЦЕЛЬ",
                        accent = if (targetId == target.id) VisorColors.VoidCores else VisorColors.TextDim,
                        onClick = { targetId = target.id },
                        modifier = Modifier.width(72.dp).height(20.dp),
                    )
                }
            }
            val selected = targetId
            VisorButton(
                label = "ПЕРЕМЕСТИТЬ ФЛАГМАН",
                accent = VisorColors.VoidCores,
                enabled = selected != null,
                onClick = {
                    if (selected != null) {
                        onRelocate(selected)
                        moving = false
                        targetId = null
                    }
                },
                modifier = Modifier.widthIn(min = 168.dp).height(22.dp),
            )
        }
    }
}

@Composable
private fun FleetTroopPlanetCard(
    summary: FleetTroopSummary,
    accent: Color,
    twoColumns: Boolean,
    flagshipName: String,
    plan: Map<TroopType, Int>,
    flagship: ShipType?,
    onFlagshipChange: (ShipType) -> Unit,
    onPlanChange: (Map<TroopType, Int>) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        VisorText(
            "${summary.planetName.uppercase(Locale.US)} · ${summary.systemName.uppercase(Locale.US)} · HQ ${summary.hqLevel}",
            style = VisorType.label,
            color = VisorColors.TextPrimary,
            maxLines = 2,
        )

        if (twoColumns) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FleetOrbitalSection(
                        summary = summary,
                        accent = accent,
                        flagshipName = flagshipName,
                        flagship = flagship,
                        onFlagshipChange = onFlagshipChange,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TroopLoadSection(summary = summary, accent = accent, plan = plan, onPlanChange = onPlanChange)
                }
            }
        } else {
            FleetOrbitalSection(
                summary = summary,
                accent = accent,
                flagshipName = flagshipName,
                flagship = flagship,
                onFlagshipChange = onFlagshipChange,
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            TroopLoadSection(summary = summary, accent = accent, plan = plan, onPlanChange = onPlanChange)
        }
        Spacer(Modifier.height(1.dp))
    }
}

@Composable
private fun FleetOrbitalSection(
    summary: FleetTroopSummary,
    accent: Color,
    flagshipName: String,
    flagship: ShipType?,
    onFlagshipChange: (ShipType) -> Unit,
) {
    // Авианосец — ядро флота, а не обычный наборный юнит: он показан отдельной
    // карточкой выше, а здесь остаются только эскорт и транспортные корабли.
    val lineShips = summary.ships.filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO }
    val cargoShips = summary.ships.filterKeys { it.hull == ShipClass.CARGO }
    VisorText(
        "ФЛОТ: ${summary.shipCount} КОР. · ДЕСАНТНЫХ МЕСТ ${FleetLoadout.formatCapacity(summary.troopCapacity)} · " +
            "ТРЮМ ${FleetLoadout.formatCapacity(summary.cargoCapacity)}",
        style = VisorType.micro,
        color = if (summary.hasFleet) accent else VisorColors.TextDim,
        maxLines = 2,
    )
    if (summary.hasFleet) {
        VisorText(
            "ЯДРО: ${flagshipName.uppercase(Locale.US)} " +
                (flagship?.let { "· ${it.hull.displayName} ${it.tier.name}" } ?: "· НЕ НАЗНАЧЕН"),
            style = VisorType.micro,
            color = VisorColors.VoidCores,
            maxLines = 1,
        )
        lineShips.forEach { (ship, count) ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 1.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.shipSilhouette(ship.hull),
                    tint = accent,
                    size = 13.dp,
                )
                VisorBadge(text = shipRoleBadge(ship.hull), color = accent)
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name} × $count",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        cargoShips.forEach { (ship, count) ->
            VisorText(
                "ТРАНСПОРТ: ${ship.hull.displayName} ${ship.tier.name} × $count · " +
                    "ТРЮМ ${FleetLoadout.formatCapacity(ship.stats.cargoCapacity * count)} · ВНЕ БОЯ",
                style = VisorType.micro,
                color = VisorColors.Gas,
                maxLines = 2,
            )
        }
        if (lineShips.isEmpty() && cargoShips.isEmpty()) {
            VisorText("ТОЛЬКО ФЛАГМАН НА ОРБИТЕ", style = VisorType.micro, color = VisorColors.TextDim)
        }
        val candidates = FleetLoadout.flagshipCandidates(summary.ships)
        if (candidates.isEmpty()) {
            VisorText(
                "НЕТ ФЛАГМАНА · НУЖЕН АВИАНОСЕЦ",
                style = VisorType.micro,
                color = VisorColors.ProgressAttack,
            )
        } else {
            VisorText(
                "ФЛАГМАН ДЛЯ ОТПРАВКИ: " +
                    (flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН"),
                style = VisorType.micro,
                color = VisorColors.VoidCores,
                maxLines = 2,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                candidates.forEach { ship ->
                    val selected = ship == flagship
                    VisorButton(
                        label = "${ship.hull.displayName} ${ship.tier.name}",
                        accent = if (selected) VisorColors.VoidCores else VisorColors.TextDim,
                        onClick = { onFlagshipChange(ship) },
                        modifier = Modifier.width(96.dp).height(20.dp),
                    )
                }
            }
        }
    } else {
        VisorText("ОРБИТА ПУСТА", style = VisorType.micro, color = VisorColors.TextDim)
    }
    if (summary.inTransitShipCount > 0 || summary.inTransitTroopCount > 0) {
        VisorText(
            "В ПУТИ: " + summary.inTransitShips.entries.joinToString(" · ") {
                "${it.key.hull.displayName} ${it.key.tier.name} × ${it.value}"
            } + if (summary.inTransitTroopCount > 0) {
                " · ДЕСАНТ ${summary.inTransitTroops.entries.joinToString(" · ") { "${it.key.displayName} ${it.value}" }}"
            } else "",
            style = VisorType.micro,
            color = VisorColors.VesperaSecondary,
            maxLines = 2,
        )
    }
}

/**
 * Вкладка «Транспорт»: грузовые корабли планеты, их трюм, локальный склад и
 * активные рейсы доставки. Боевой состав сюда не попадает — `CARGO` всегда
 * вне строя.
 */
@Composable
private fun CargoPlanetCard(
    summary: FleetTroopSummary,
    state: GameState,
    now: Long,
    accent: Color,
    transportMissions: List<FleetMission>,
    targets: List<Planet>,
    initialTargetId: String? = null,
    highlighted: Boolean = false,
    onLaunchTransport: (String, String, Map<ShipType, Int>, Resources) -> Unit,
) {
    val cargoShips = summary.ships.filterKeys { it.hull == ShipClass.CARGO && (summary.ships[it] ?: 0) > 0 }
    val resources = state.planet(summary.planetId)?.resources ?: Resources.ZERO
    val totalTransports = cargoShips.values.sum()
    // null — «все доступные»: после возврата транспортов выбор сам расширится.
    var transportCount by remember(summary.planetId) { mutableStateOf<Int?>(null) }
    val sendCount = (transportCount ?: totalTransports).coerceIn(0, totalTransports)
    val sendShips = takeTransportShips(cargoShips, sendCount)
    val stayingTransports = totalTransports - sendCount
    val capacity = FleetLoadout.cargoCapacity(sendShips)
    val routes = transportMissions.filter {
        it.originPlanetId == summary.planetId || it.targetPlanetId == summary.planetId
    }
    var targetId by remember(summary.planetId, initialTargetId) { mutableStateOf(initialTargetId) }
    var metal by remember(summary.planetId) { mutableStateOf(0.0) }
    var gas by remember(summary.planetId) { mutableStateOf(0.0) }
    var crystals by remember(summary.planetId) { mutableStateOf(0.0) }
    // Показываем и отправляем ровно то, что влезет: подрезаем по складу и трюму.
    val cargo = FleetLoadout.clampCargo(
        Resources(metal = metal, gas = gas, crystals = crystals),
        resources,
        capacity,
    )
    val free = (capacity - cargo.totalUnits).coerceAtLeast(0.0)

    fun apply(next: Resources) {
        val fitted = FleetLoadout.clampCargo(next, resources, capacity)
        metal = fitted.metal
        gas = fitted.gas
        crystals = fitted.crystals
    }

    fun resetDraft() {
        targetId = null
        transportCount = null
        metal = 0.0
        gas = 0.0
        crystals = 0.0
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .border(
                width = 1.dp,
                color = if (highlighted) VisorColors.Gas.copy(alpha = 0.75f) else VisorColors.Hairline,
                shape = RoundedCornerShape(2.dp),
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(
                "${summary.planetName.uppercase(Locale.US)} · ${summary.systemName.uppercase(Locale.US)}",
                style = VisorType.label,
                color = VisorColors.TextPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 2,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (highlighted) {
                    VisorBadge(text = "ОТПРАВИТЕЛЬ", color = VisorColors.Gas)
                }
                VisorBadge(text = "ВНЕ БОЯ", color = VisorColors.Gas)
            }
        }

        if (cargoShips.isEmpty()) {
            VisorText(
                "НЕТ ТРАНСПОРТА — ПОСТРОЙТЕ ТРАНСПОРТ В ВЕРФИ",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
        } else {
            cargoShips.forEach { (ship, count) ->
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name} × $count · " +
                        "ТРЮМ ${FleetLoadout.formatCapacity(ship.stats.cargoCapacity * count)}",
                    style = VisorType.micro,
                    color = VisorColors.Gas,
                    maxLines = 2,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    "ТРАНСПОРТОВ В РЕЙС: $sendCount / $totalTransports",
                    style = VisorType.micro,
                    color = if (sendCount > 0) VisorColors.Gas else VisorColors.TextDim,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    VisorButton(
                        label = "-",
                        accent = accent,
                        enabled = sendCount > 0,
                        onClick = { transportCount = (sendCount - 1).coerceAtLeast(0) },
                        modifier = Modifier.width(26.dp).height(22.dp),
                    )
                    VisorButton(
                        label = "+",
                        accent = accent,
                        enabled = sendCount < totalTransports,
                        onClick = { transportCount = (sendCount + 1).coerceAtMost(totalTransports) },
                        modifier = Modifier.width(26.dp).height(22.dp),
                    )
                    VisorButton(
                        label = "ВСЕ",
                        accent = accent,
                        enabled = sendCount < totalTransports,
                        onClick = { transportCount = null },
                        modifier = Modifier.width(40.dp).height(22.dp),
                    )
                }
            }
            VisorText(
                "ОСТАНЕТСЯ НА ПЛАНЕТЕ: $stayingTransports ТРАНСПОРТ(ОВ) · " +
                    "ТРЮМ РЕЙСА: ${FleetLoadout.formatCapacity(capacity)}",
                style = VisorType.micro,
                color = if (sendCount > 0) VisorColors.TextDim else VisorColors.VesperaSecondary,
                maxLines = 2,
            )
        }

        VisorText(
            "ТРЮМ: ${FleetLoadout.formatCapacity(cargo.totalUnits)} / ${FleetLoadout.formatCapacity(capacity)} · " +
                "СВОБОДНО ${FleetLoadout.formatCapacity(free)} · СКЛАД: " +
                "М ${FleetLoadout.formatCapacity(resources.metal)} · " +
                "Г ${FleetLoadout.formatCapacity(resources.gas)} · " +
                "К ${FleetLoadout.formatCapacity(resources.crystals)}",
            style = VisorType.micro,
            color = if (capacity > 0.0 && free <= 0.0) VisorColors.VesperaSecondary else VisorColors.TextDim,
            maxLines = 3,
        )
        VisorSegmentedBar(
            fraction = if (capacity > 0.0) (cargo.totalUnits / capacity).toFloat().coerceIn(0f, 1f) else 0f,
            fillColor = VisorColors.Gas,
            segments = 12,
            height = 5.dp,
        )

        if (targets.isEmpty()) {
            VisorText(
                "НЕТ ДРУГИХ КОЛОНИЙ — ГРУЗОВОЙ РЕЙС ОТПРАВИТЬ НЕКУДА",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
        } else {
            VisorText("ГРУЗ В РЕЙС", style = VisorType.label, color = accent)
            CargoResourceRow(
                label = "МЕТАЛЛ",
                color = VisorColors.Metal,
                amount = cargo.metal,
                stock = resources.metal,
                free = (capacity - cargo.gas - cargo.crystals).coerceAtLeast(0.0),
                step = 100.0,
                accent = accent,
                onChange = { apply(Resources(metal = it, gas = cargo.gas, crystals = cargo.crystals)) },
            )
            CargoResourceRow(
                label = "ГАЗ",
                color = VisorColors.Gas,
                amount = cargo.gas,
                stock = resources.gas,
                free = (capacity - cargo.metal - cargo.crystals).coerceAtLeast(0.0),
                step = 100.0,
                accent = accent,
                onChange = { apply(Resources(metal = cargo.metal, gas = it, crystals = cargo.crystals)) },
            )
            CargoResourceRow(
                label = "КРИСТАЛЛЫ",
                color = VisorColors.Crystals,
                amount = cargo.crystals,
                stock = resources.crystals,
                free = (capacity - cargo.metal - cargo.gas).coerceAtLeast(0.0),
                step = 50.0,
                accent = accent,
                onChange = { apply(Resources(metal = cargo.metal, gas = cargo.gas, crystals = it)) },
            )

            VisorText(
                "ЦЕЛЬ РЕЙСА: СВОЯ ПЛАНЕТА · БЕЗ БОЯ · ТРАНСПОРТ ВНЕ СТРОЯ",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
            targets.forEach { target ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        target.name.uppercase(Locale.US),
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    VisorButton(
                        label = if (targetId == target.id) "ВЫБРАНО" else "ЦЕЛЬ",
                        accent = if (targetId == target.id) VisorColors.Gas else VisorColors.TextDim,
                        onClick = { targetId = target.id },
                        modifier = Modifier.width(72.dp).height(20.dp),
                    )
                }
            }

            val selected = targetId
            // Прогноз до отправки: те же правила, что у серверной миссии.
            val timings = selected?.let { target ->
                FleetLoadout.transportRunTimings(state, summary.planetId, target, sendShips)
            }
            if (timings != null) {
                VisorText(
                    transportTimingLine(timings),
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
                VisorText(
                    transportCycleLine(timings, state.timeScale),
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                )
            }
            val blockedHint = when {
                cargoShips.isEmpty() -> "НЕТ ТРАНСПОРТА НА ОРБИТЕ"
                sendCount <= 0 -> "ВЫБЕРИТЕ ХОТЯ БЫ ОДИН ТРАНСПОРТ"
                selected == null -> "ВЫБЕРИТЕ ПЛАНЕТУ-ЦЕЛЬ"
                capacity <= 0.0 -> "НУЛЕВОЙ ТРЮМ — НУЖЕН ТРАНСПОРТ"
                else -> null
            }
            if (blockedHint != null) {
                VisorText(
                    blockedHint,
                    style = VisorType.micro,
                    color = VisorColors.VesperaSecondary,
                    maxLines = 2,
                )
            } else {
                val cargoSummary = if (cargo.totalUnits > Resources.EPSILON) {
                    "${FleetLoadout.formatCapacity(cargo.totalUnits)} ГРУЗА"
                } else {
                    "ПОРОЖНЯКОМ (0 ГРУЗА)"
                }
                VisorText(
                    "К ОТПРАВКЕ: $sendCount ТРАНСПОРТ(ОВ) · $cargoSummary · " +
                        "НА ПЛАНЕТЕ ОСТАНЕТСЯ $stayingTransports",
                    style = VisorType.micro,
                    color = VisorColors.Gas,
                    maxLines = 2,
                )
            }
            VisorButton(
                label = "ОТПРАВИТЬ РЕЙС",
                accent = VisorColors.Gas,
                enabled = blockedHint == null,
                onClick = {
                    if (selected != null && blockedHint == null) {
                        onLaunchTransport(summary.planetId, selected, sendShips, cargo)
                        resetDraft()
                    }
                },
                modifier = Modifier.widthIn(min = 168.dp).height(22.dp),
            )
        }

        VisorText(
            "МАРШРУТЫ ДОСТАВКИ: ${routes.size}",
            style = VisorType.micro,
            color = if (routes.isEmpty()) VisorColors.TextDim else accent,
            maxLines = 1,
        )
        routes.forEach { mission ->
            VisorText(
                routeLine(mission, state, now),
                style = VisorType.micro,
                color = if (mission.status == MissionStatus.RETURNING) VisorColors.VesperaSecondary else VisorColors.TextPrimary,
                maxLines = 2,
            )
        }
        if (routes.isEmpty() && cargoShips.isNotEmpty()) {
            VisorText(
                "НЕТ АКТИВНЫХ РЕЙСОВ",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
    }
}

/** Строка прогноза плеч рейса — общая для «ФЛОТ → ТРАНСПОРТ» и `ActionDrawer`. */
internal fun transportTimingLine(timings: TransportRunTimings): String =
    "В ПУТИ: ${formatDuration(timings.outboundMs)} · " +
        "РАЗГРУЗКА: ${formatDuration(timings.orbitMs)} · " +
        "ВОЗВРАТ: ${formatDuration(timings.returnMs)}"

/** Строка полного цикла с реальной длительностью при ускорении симуляции. */
internal fun transportCycleLine(timings: TransportRunTimings, timeScale: Double): String =
    "ПОЛНЫЙ ЦИКЛ: ${formatDuration(timings.fullCycleMs)}" +
        if (timeScale > 1.05) {
            " · ПРИ ×${timeScale.toInt()}: ${formatDuration((timings.fullCycleMs / timeScale).toLong())}"
        } else {
            ""
        }

/**
 * Выбирает [count] транспортов для рейса: сначала самые вместительные тиры,
 * чтобы тот же выбор давал максимальный трюм. Не взятые транспорты остаются
 * на орбите планеты.
 */
private fun takeTransportShips(ships: Map<ShipType, Int>, count: Int): Map<ShipType, Int> {
    if (count <= 0) return emptyMap()
    var left = count
    val picked = linkedMapOf<ShipType, Int>()
    ships.entries
        .filter { it.value > 0 }
        .sortedWith(
            compareByDescending<Map.Entry<ShipType, Int>> { it.key.stats.cargoCapacity }
                .thenBy { it.key.id }
        )
        .forEach { (ship, available) ->
            if (left <= 0) return@forEach
            val take = minOf(left, available)
            if (take > 0) {
                picked[ship] = take
                left -= take
            }
        }
    return picked
}

/**
 * Одна строка выбора ресурса в трюм: ±шаг и MAX ограничены и складом планеты,
 * и свободным местом (остальные ресурсы в трюме не вытесняются).
 */
@Composable
private fun CargoResourceRow(
    label: String,
    amount: Double,
    stock: Double,
    free: Double,
    step: Double,
    color: Color,
    accent: Color,
    onChange: (Double) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorText(
            "$label: ${FleetLoadout.formatCapacity(amount)} / ${FleetLoadout.formatCapacity(stock)}",
            style = VisorType.micro,
            color = color,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "-",
                accent = accent,
                enabled = amount > 0.0,
                onClick = { onChange((amount - step).coerceAtLeast(0.0)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "+",
                accent = accent,
                enabled = free > 0.0 && stock > amount,
                onClick = { onChange(minOf(amount + step, amount + free, stock)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "MAX",
                accent = accent,
                enabled = free > 0.0 && stock > amount,
                onClick = { onChange(minOf(stock, amount + free)) },
                modifier = Modifier.width(38.dp).height(22.dp),
            )
        }
    }
}

private fun routeLine(mission: FleetMission, state: GameState, now: Long): String {
    val origin = state.planet(mission.originPlanetId)?.name ?: mission.originPlanetId
    val target = mission.targetName ?: mission.targetPlanetId?.let { state.planet(it)?.name ?: it } ?: "—"
    val timer = when (mission.status) {
        MissionStatus.IN_TRANSIT -> "ПОЛЁТ ${mission.remainingSeconds(now)} С"
        MissionStatus.ARRIVED -> "НА ОРБИТЕ ${mission.orbitRemainingSeconds(now)} С"
        MissionStatus.RETURNING -> "ВОЗВРАТ ${mission.remainingSeconds(now)} С"
    }
    return "$origin → $target · $timer · " +
        mission.cargo.entries().joinToString(" ") { (kind, value) ->
            if (value <= 0) "" else "${kind.uppercase(Locale.US)} ${FleetLoadout.formatCapacity(value)}"
        }.trim()
}

private fun com.voidalliances.core.model.Resources.entries(): List<Pair<String, Double>> =
    listOf(
        "М" to metal,
        "Г" to gas,
        "К" to crystals,
    )

private fun missionPosition(mission: FleetMission, now: Long): String {
    val target = mission.targetName ?: mission.targetPlanetId ?: mission.targetAnomalyId ?: "ЦЕЛЬ"
    val timer = when (mission.status) {
        MissionStatus.IN_TRANSIT -> "ПОЛЁТ ${mission.remainingSeconds(now)} С"
        MissionStatus.ARRIVED -> "ОРБИТА ${mission.orbitRemainingSeconds(now)} С"
        MissionStatus.RETURNING -> "ВОЗВРАТ ${mission.remainingSeconds(now)} С"
    }
    return "МИССИЯ ${mission.missionType.displayName.uppercase(Locale.US)} → " +
        "$target · $timer"
}

@Composable
private fun TroopLoadSection(
    summary: FleetTroopSummary,
    accent: Color,
    plan: Map<TroopType, Int>,
    onPlanChange: (Map<TroopType, Int>) -> Unit,
) {
    VisorText(
        "КАЗАРМА: " + if (summary.garrisonCount == 0) "НЕТ ДЕСАНТА" else
            summary.garrison.entries.joinToString(" · ") { "${it.key.displayName} ${it.value}" },
        style = VisorType.micro,
        color = VisorColors.TextDim,
        maxLines = 2,
    )

    val capacity = summary.troopCapacity
    val used = FleetLoadout.loadWeight(plan)
    VisorText(
        "ЗАГРУЗКА ДЕСАНТА: $used / ${FleetLoadout.formatCapacity(capacity)}",
        style = VisorType.micro,
        color = if (used > 0) VisorColors.Gas else VisorColors.TextDim,
    )
    val loadFraction = if (capacity > 0.0) (used / capacity).toFloat().coerceIn(0f, 1f) else 0f
    VisorSegmentedBar(
        fraction = loadFraction,
        fillColor = if (used <= capacity) VisorColors.Gas else VisorColors.ProgressAttack,
        segments = 12,
        height = 5.dp,
    )

    if (summary.garrisonCount == 0) {
        VisorText(
            "ДЕСАНТА НЕТ — НАЙМИТЕ В КАЗАРМЕ",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
    } else if (capacity <= 0.0) {
        VisorText(
            "НУЖЕН АВИАНОСЕЦ НА ОРБИТЕ — ДЕСАНТ ПЕРЕВОЗИТ ТОЛЬКО АВИАНОСЕЦ",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
    } else {
        FleetLoadout.LOAD_ORDER.forEach { troop ->
            val available = summary.garrison[troop] ?: 0
            if (available <= 0) return@forEach
            val current = plan[troop] ?: 0
            val otherWeight = FleetLoadout.loadWeight(plan - troop).toDouble()
            val max = FleetLoadout.maxTroops(troop, available, otherWeight, capacity)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.troopIcon(troop),
                        tint = if (current > 0) VisorColors.Gas else VisorColors.TextDim,
                        size = 12.dp,
                    )
                    VisorText(
                        "${troop.displayName.uppercase(Locale.US)}: $current / $available",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    VisorButton(
                        label = "−",
                        accent = accent,
                        enabled = current > 0,
                        onClick = {
                            onPlanChange(
                                FleetLoadout.normalize(
                                    summary.ships,
                                    summary.garrison,
                                    plan + (troop to (current - 1).coerceAtLeast(0)),
                                ),
                            )
                        },
                        modifier = Modifier.width(24.dp).height(20.dp),
                    )
                    VisorButton(
                        label = "+",
                        accent = accent,
                        enabled = current < max,
                        onClick = {
                            onPlanChange(
                                FleetLoadout.normalize(
                                    summary.ships,
                                    summary.garrison,
                                    plan + (troop to (current + 1).coerceAtMost(max)),
                                ),
                            )
                        },
                        modifier = Modifier.width(24.dp).height(20.dp),
                    )
                    VisorButton(
                        label = "MAX",
                        accent = accent,
                        enabled = current < max,
                        onClick = {
                            onPlanChange(
                                FleetLoadout.normalize(
                                    summary.ships,
                                    summary.garrison,
                                    plan + (troop to max),
                                ),
                            )
                        },
                        modifier = Modifier.width(40.dp).height(20.dp),
                    )
                }
            }
        }

        val problems = FleetLoadout.problems(summary.ships, summary.garrison, plan)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            VisorButton(
                label = "АВТО",
                accent = accent,
                onClick = { onPlanChange(summary.suggestedLoad()) },
                modifier = Modifier.width(56.dp).height(20.dp),
            )
            VisorButton(
                label = "СБРОС",
                accent = VisorColors.TextDim,
                enabled = plan.isNotEmpty(),
                onClick = { onPlanChange(emptyMap()) },
                modifier = Modifier.width(64.dp).height(20.dp),
            )
            if (problems.isEmpty() && plan.isNotEmpty()) {
                VisorText("ПЛАН ГОТОВ", style = VisorType.micro, color = VisorColors.Gas)
            }
        }
        problems.forEach { problem ->
            VisorText(
                problem,
                style = VisorType.micro,
                color = VisorColors.ProgressAttack,
                maxLines = 2,
            )
        }
    }
}

fun shipRoleBadge(hull: ShipClass): String = when (hull) {
    ShipClass.INTERCEPTOR -> "ПЕРЕХВАТ"
    ShipClass.FIGHTER -> "ШТУРМ"
    ShipClass.BOMBER -> "БОМБАРД"
    ShipClass.CARRIER -> "НОСИТЕЛЬ"
    ShipClass.CARGO -> "ТРАНСПОРТ"
}
