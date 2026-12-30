package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FleetTroopSummary
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import java.util.Locale

/**
 * [V33-04] Блок «ЭСКОРТ / АНГАР»: погрузка малых боевых кораблей с орбиты
 * планеты в ангар флагмана и обратно.
 *
 * В ангар идут только перехватчики, истребители и бомбардировщики:
 * транспорт `CARGO` и второй носитель остаются отдельными юнитами.
 * Каждый шаг `− / +` уходит на сервер отдельной детерминированной командой,
 * `МАКС` грузит всё, что влезает по слотам, `ПОГРУЗИТЬ АВТО` — весь
 * оставшийся эскорт, `ВЫГРУЗИТЬ ВСЁ` возвращает ангар на планету.
 */
@Composable
internal fun EscortHangarSection(
    entry: FlagshipEntry,
    accent: Color,
    onTransfer: (ShipType, Int) -> Unit,
    onLoadAuto: () -> Unit,
    onUnloadAll: () -> Unit,
    otherColonyEscorts: List<Pair<String, Int>> = emptyList(),
) {
    val onboard = entry.escort
        .filterKeys { FlagshipHangar.isHangarCapable(it) }
        .filterValues { it > 0 }
    val available = entry.planetEscorts.filterValues { it > 0 }
    val rows = (available.keys + onboard.keys).distinct()
        .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
    val canAuto = available.isNotEmpty() && entry.escortFree > 0

    // [V65h-2] Один компактный заголовок без дубля «ЭСКОРТ / АНГАР»: счётчик совпадает с шапкой.
    VisorText(
        "СЛОТЫ АНГАРА ${entry.escortSlots} / ${entry.escortCapacity} · СВОБОДНО ${entry.escortFree}",
        style = VisorType.label,
        color = if (entry.escortFree == 0) VisorColors.Warning else accent,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
    VisorProgressBar(
        fraction = if (entry.escortCapacity > 0) {
            entry.escortSlots.toFloat() / entry.escortCapacity.toFloat()
        } else {
            0f
        },
        fillColor = if (entry.escortFree == 0) VisorColors.Warning else VisorColors.AccentHighlight,
    )

    rows.forEach { ship ->
        val onBoard = onboard[ship] ?: 0
        val onPlanet = available[ship] ?: 0
        val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
        val canLoadMore = onPlanet > 0 && entry.escortFree >= slot
        FleetStepperRow {
            VisorIcon(
                imageVector = VisorIcons.shipSilhouette(ship.hull),
                tint = if (onBoard > 0) VisorColors.AccentHighlight else VisorColors.TextSecondary,
                size = 13.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                )
                VisorText(
                    "НА БОРТУ $onBoard · НА ПЛАНЕТЕ $onPlanet · СЛОТОВ $slot",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VisorSecondaryButton(
                    label = "−",
                    accent = accent,
                    enabled = onBoard > 0,
                    onClick = { onTransfer(ship, -1) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                )
                VisorSecondaryButton(
                    label = "+",
                    accent = accent,
                    enabled = canLoadMore,
                    onClick = { onTransfer(ship, 1) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                )
                VisorSecondaryButton(
                    label = "МАКС",
                    accent = accent,
                    enabled = canLoadMore,
                    onClick = { onTransfer(ship, onPlanet) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.widthIn(min = 60.dp).heightIn(min = 34.dp),
                )
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorSecondaryButton(
            label = "ПОГРУЗИТЬ АВТО",
            accent = accent,
            enabled = canAuto,
            onClick = onLoadAuto,
            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
        )
        VisorSecondaryButton(
            label = "ВЫГРУЗИТЬ ВСЁ",
            accent = accent,
            enabled = onboard.values.any { it > 0 },
            onClick = onUnloadAll,
            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
        )
    }

    // Короткая и понятная причина, почему погрузка сейчас недоступна.
    // [V62e-4c] Явно называем планету флагмана и подсказываем, где есть корабли.
    val noneHere = "на ${entry.planetName} нет свободных боевых кораблей" +
        if (otherColonyEscorts.isEmpty()) {
            ""
        } else {
            " (есть на " + otherColonyEscorts.joinToString(", ") { "${it.first}: ${it.second}" } + ")"
        }
    val hangarFull = entry.escortFree == 0 && entry.escortCapacity > 0
    val reason = when {
        hangarFull -> null
        available.isEmpty() && onboard.isEmpty() -> noneHere
        available.isEmpty() -> "все боевые корабли планеты уже в ангаре"
        else -> null
    }
    VisorText(
        when {
            hangarFull -> "Ангар укомплектован · ${entry.escortSlots}/${entry.escortCapacity} слотов"
            reason != null -> "Погрузка недоступна: $reason"
            else -> "В ангар загружаются перехватчики, истребители и бомбардировщики"
        },
        style = VisorType.micro,
        color = when {
            hangarFull -> VisorColors.AccentHighlight
            reason != null -> VisorColors.Warning
            else -> VisorColors.TextSecondary
        },
        maxLines = 3,
    )
}

/** [V62e-3] Плотная полупрозрачная строка степпера на всю доступную ширину колонки. */
@Composable
internal fun FleetStepperRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = remember { CutCornerShape(4.dp) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(VisorColors.HudGlass.copy(alpha = 0.55f), shape)
            .border(1.dp, VisorColors.HudSteel.copy(alpha = 0.22f), shape)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * [FL-05] Обмен десантом «ПЛАНЕТА ⇄ ФЛАГМАН».
 *
 * Показывает реальную вместимость борта с полосой прогресса, русские названия
 * типов войск и двусторонний перенос: `−` (выгрузить на планету), `+`
 * (погрузить), `ВСЁ` (погрузить максимум) и отдельно «ВЫГРУЗИТЬ ВСЁ».
 */
@Composable
internal fun TroopExchangeSection(
    garrison: Map<TroopType, Int>,
    plan: Map<TroopType, Int>,
    ships: Map<ShipType, Int>,
    capacity: Double,
    accent: Color,
    onPlanChange: (Map<TroopType, Int>) -> Unit,
) {
    val used = FleetLoadout.loadWeight(plan).toDouble()
    // [V11-08] Пустые счётчики `− / + / ВСЁ` не нужны: если и на планете, и на
    // борту ноль войск — одна подсказка про найм.
    val hasAnyTroops = (garrison.values + plan.values).any { it > 0 }
    VisorText("ПЛАНЕТА ⇄ ФЛАГМАН", style = VisorType.label, color = accent)
    VisorText(
        "НА БОРТУ: ${FleetLoadout.formatCapacity(used)} / ${FleetLoadout.formatCapacity(capacity)}",
        style = VisorType.micro,
        color = if (used > 0) VisorColors.Gas else VisorColors.TextSecondary,
    )
    VisorProgressBar(
        fraction = if (capacity > 0.0) (used / capacity).toFloat().coerceIn(0f, 1f) else 0f,
        fillColor = VisorColors.Gas,
    )

    when {
        !hasAnyTroops -> VisorText(
            "ДЕСАНТА НЕТ — НАЙМИТЕ В КАЗАРМЕ",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
        )

        capacity <= 0.0 -> VisorText(
            "ДЕСАНТ ПЕРЕВОЗИТ ТОЛЬКО НОСИТЕЛЬ — НУЖЕН ФЛАГМАН НА ОРБИТЕ",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )

        else -> {
            FleetLoadout.LOAD_ORDER.forEach { troop ->
                val onPlanet = garrison[troop] ?: 0
                val onboard = plan[troop] ?: 0
                // [V62e-6a] «НА ПЛАНЕТЕ» — реальный свободный остаток
                // гарнизона после вычета уже погруженного на борт десанта.
                val onPlanetFree = (onPlanet - onboard).coerceAtLeast(0)
                if (onPlanet <= 0 && onboard <= 0) return@forEach
                val otherWeight = FleetLoadout.loadWeight(plan - troop).toDouble()
                val max = FleetLoadout.maxTroops(troop, onPlanet, otherWeight, capacity)
                FleetStepperRow {
                    VisorIcon(
                        imageVector = VisorIcons.troopIcon(troop),
                        tint = if (onboard > 0) VisorColors.Gas else VisorColors.TextSecondary,
                        size = 13.dp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        VisorText(
                            troop.displayName.uppercase(Locale.US),
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                        VisorText(
                            "НА БОРТУ $onboard · НА ПЛАНЕТЕ $onPlanetFree",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VisorSecondaryButton(
                            label = "−",
                            accent = accent,
                            enabled = onboard > 0,
                            onClick = {
                                onPlanChange(
                                    FleetLoadout.normalize(
                                        ships,
                                        garrison,
                                        plan + (troop to (onboard - 1).coerceAtLeast(0)),
                                    ),
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                        )
                        VisorSecondaryButton(
                            label = "+",
                            accent = accent,
                            enabled = onboard < max,
                            onClick = {
                                onPlanChange(
                                    FleetLoadout.normalize(
                                        ships,
                                        garrison,
                                        plan + (troop to (onboard + 1).coerceAtMost(max)),
                                    ),
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.widthIn(min = 38.dp).heightIn(min = 34.dp),
                        )
                        VisorSecondaryButton(
                            label = "ВСЁ",
                            accent = accent,
                            enabled = onboard < max,
                            onClick = {
                                onPlanChange(
                                    FleetLoadout.normalize(ships, garrison, plan + (troop to max)),
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.widthIn(min = 52.dp).heightIn(min = 34.dp),
                        )
                    }
                }
            }
            if (plan.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisorSecondaryButton(
                        label = "ВЫГРУЗИТЬ ВСЁ",
                        accent = accent,
                        onClick = { onPlanChange(emptyMap()) },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                    VisorSecondaryButton(
                        label = "ПОГРУЗИТЬ АВТО",
                        accent = accent,
                        onClick = { onPlanChange(FleetLoadout.suggestedLoad(ships, garrison)) },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                }
            }
            FleetLoadout.problems(ships, garrison, plan).forEach { problem ->
                VisorText(
                    problem,
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    maxLines = 2,
                )
            }
        }
    }
}

/** [FL-06] Колония без носителя, но с гарнизоном или боевым эскортом. */
@Composable
internal fun GarrisonWithoutFlagship(
    summary: FleetTroopSummary,
    accent: Color,
) {
    VisorPanelShell(accent = accent) {
        VisorText(
            "${summary.planetName.uppercase(Locale.US)} · ГАРНИЗОН БЕЗ ФЛАГМАНА",
            style = VisorType.label,
            color = VisorColors.Warning,
        )
        VisorText(
            "ДЕСАНТ: " + if (summary.garrisonCount == 0) "НЕТ" else
                summary.garrison.entries.joinToString(" · ") { "${it.key.displayName} ${it.value}" },
            style = VisorType.micro,
            color = if (summary.garrisonCount == 0) VisorColors.TextSecondary else VisorColors.TextPrimary,
            maxLines = 2,
        )
        val combat = FleetLoadout.combatShips(summary.ships)
        VisorText(
            "ЭСКОРТ НА ОРБИТЕ: " + if (combat.isEmpty()) "НЕТ" else
                combat.entries.joinToString(" · ") { "${it.key.hull.displayName} ${it.key.tier.name} × ${it.value}" },
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )
        VisorText(
            "ДЛЯ ПЕРЕВОЗКИ ДЕСАНТА НУЖЕН НОСИТЕЛЬ — ПОСТРОЙТЕ ИЛИ ПЕРЕБРОСЬТЕ ФЛАГМАН",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// ТРАНСПОРТ
// ---------------------------------------------------------------------------------------------
