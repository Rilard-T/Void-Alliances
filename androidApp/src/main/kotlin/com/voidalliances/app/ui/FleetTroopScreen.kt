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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FleetTroopOverview
import com.voidalliances.core.fleet.FleetTroopSummary
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import java.util.Locale

/**
 * Раздел «Флот и десант»: отдельный экран, не связанный с окном отправки в бой.
 *
 * Здесь игрок видит по каждой колонии, что стоит на орбите, что находится в
 * казарме и что уже ушло в миссии, а затем проверяет и настраивает загрузку
 * десанта на свои корабли.
 *
 * Все числа каждый кадр пересчитываются из авторитетного [GameState], а план
 * загрузки хранится только как намерение и каждый раз нормализуется
 * ([FleetLoadout.normalize]): если десант погиб или ушёл в другой миссии,
 * счётчики экрана уменьшатся сами, без рассинхрона с сервером.
 *
 * План хранится не здесь, а в общем состоянии приложения: то же самое
 * намерение применяется в окне отправки миссии с этой планеты-источника
 * ([FleetLoadout.planForMission]), поэтому десант не нужно набирать заново.
 */
@Composable
fun FleetTroopScreen(
    state: GameState,
    accent: Color,
    // План загрузки по планетам (id планеты -> десант) — общий с окном
    // отправки миссии, а не локальный для этого экрана.
    plans: Map<String, Map<TroopType, Int>> = emptyMap(),
    onPlansChange: (Map<String, Map<TroopType, Int>>) -> Unit = {},
    // Выбранный флагман по планетам (id планеты -> авианосец) — общий с окном
    // отправки миссии, поэтому в обоих окнах это один и тот же корабль.
    flagships: Map<String, ShipType> = emptyMap(),
    onFlagshipsChange: (Map<String, ShipType>) -> Unit = {},
    flagshipLimit: Int = 1,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fleetKey = remember(state.player.id, state.planets, state.fleets) {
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
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText("ФЛОТ И ДЕСАНТ", style = VisorType.title, color = VisorColors.TextPrimary)
                    VisorButton(
                        label = "[ X ]",
                        accent = VisorColors.TextDim,
                        onClick = onClose,
                        modifier = Modifier.width(56.dp).height(22.dp),
                    )
                }
                VisorText(
                    "КОРАБЛИ: ${totals.shipCount} · ДЕСАНТ НА ПЛАНЕТАХ: ${totals.garrisonCount} · " +
                        "В ПОЛЁТЕ: ${totals.inTransitShipCount} КОР. / ${totals.inTransitTroopCount} ДЕС.",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
                VisorText(
                    "ФЛАГМАНЫ ИМПЕРИИ: $flagshipCount / $flagshipLimit · ПЛАН ПОДСТАВИТСЯ ПРИ ОТПРАВКЕ МИССИИ",
                    style = VisorType.micro,
                    color = if (flagshipCount >= flagshipLimit) VisorColors.VesperaSecondary else VisorColors.TextDim,
                    maxLines = 2,
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (summaries.isEmpty()) {
                        item(key = "empty") {
                            VisorText("НЕТ КОЛОНИЙ ПОД КОНТРОЛЕМ", style = VisorType.micro, color = VisorColors.TextDim)
                        }
                    } else {
                        items(summaries, key = { it.planetId }) { summary ->
                            val rawPlan = plans[summary.planetId].orEmpty()
                            val normalizedPlan = remember(summary.ships, summary.garrison, rawPlan) {
                                FleetLoadout.normalize(summary.ships, summary.garrison, rawPlan)
                            }
                            val rawFlagship = flagships[summary.planetId]
                            val resolvedFlagship = remember(summary.ships, rawFlagship) {
                                FleetLoadout.resolveFlagship(summary.ships, rawFlagship)
                            }
                            FleetTroopPlanetCard(
                                summary = summary,
                                accent = accent,
                                twoColumns = spec.drawerTwoColumns,
                                plan = normalizedPlan,
                                // Флагман нормализуется по живому флоту планеты: если
                                // выбранный авианосец ушёл/погиб, карточка показывает
                                // старший доступный, а не выдуманный корабль.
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

                VisorButton(
                    label = "ЗАКРЫТЬ",
                    accent = VisorColors.TextDim,
                    onClick = onClose,
                    modifier = Modifier.width(96.dp).height(22.dp),
                )
            }
        }
    }
}

@Composable
private fun FleetTroopPlanetCard(
    summary: FleetTroopSummary,
    accent: Color,
    twoColumns: Boolean,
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
                    FleetOrbitalSection(summary = summary, accent = accent, flagship = flagship, onFlagshipChange = onFlagshipChange)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TroopLoadSection(summary = summary, accent = accent, plan = plan, onPlanChange = onPlanChange)
                }
            }
        } else {
            FleetOrbitalSection(summary = summary, accent = accent, flagship = flagship, onFlagshipChange = onFlagshipChange)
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
    flagship: ShipType?,
    onFlagshipChange: (ShipType) -> Unit,
) {
    VisorText(
        "ФЛОТ: ${summary.shipCount} КОР. · ДЕСАНТНЫХ МЕСТ ${FleetLoadout.formatCapacity(summary.troopCapacity)} · " +
            "ТРЮМ ${FleetLoadout.formatCapacity(summary.cargoCapacity)}",
        style = VisorType.micro,
        color = if (summary.hasFleet) accent else VisorColors.TextDim,
        maxLines = 2,
    )
    if (summary.hasFleet) {
        summary.ships.forEach { (ship, count) ->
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
                            Modifier.padding(vertical = 1.dp)
                        },
                    ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.shipSilhouette(ship.hull),
                    tint = if (isFlagship) VisorColors.VoidCores else accent,
                    size = 13.dp,
                )
                VisorBadge(text = shipRoleBadge(ship.hull), color = if (isFlagship) VisorColors.VoidCores else accent)
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name} × $count",
                    style = VisorType.micro,
                    color = if (isFlagship) VisorColors.TextPrimary else VisorColors.TextDim,
                    modifier = Modifier.weight(1f),
                )
                if (isFlagship) {
                    VisorBadge(text = "★ ФЛАГМАН", color = VisorColors.VoidCores)
                }
            }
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
                "ФЛАГМАН: ${flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН"}",
                style = VisorType.micro,
                color = VisorColors.VoidCores,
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
