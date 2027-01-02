package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.voidalliances.core.combat.BattlePhase
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BuildingDamageReport
import com.voidalliances.core.combat.GroundProgress
import com.voidalliances.core.combat.GroundSectorId
import com.voidalliances.core.combat.GroundSectorStatus
import com.voidalliances.core.combat.PhaseTransition
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType

// ---------------------------------------------------------------------------------------------
// ВКЛАДКА `ОТЧЁТ` // ЧИСТАЯ СВОДКА
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ReportTab(
    report: BattleReport,
    outcome: String,
    accent: Color,
    attackerFaction: Faction,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        VisorPanelShell(accent = accent, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    VisorText("СВОДКА ОПЕРАЦИИ", style = VisorType.label, color = accent)
                    VisorText(
                        report.targetName.ifBlank { "СЕКТОР" }.uppercase(),
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                }
                VisorBadge(text = outcome, color = accent)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val captured = report.isPlanetCaptured
                val raidWon = report.winnerId == report.attackerPlayerId
                val spaceAnomaly = report.isSpaceAnomalyBattle()
                val isSpaceOnly = (spaceAnomaly || report.isCitadelRaid() || report.orbitalCapture) && report.groundRounds == 0
                VisorText(
                    if (isSpaceOnly) {
                        "ФАЗЫ: КОСМ. ${report.spaceRounds} Р."
                    } else {
                        "ФАЗЫ: КОСМ. ${report.spaceRounds} Р. · НАЗЕМ. ${report.groundRounds} Р."
                    },
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
                VisorText(
                    when {
                        report.orbitalCapture && captured -> "ПЛАТФОРМА РАЗВЁРНУТА"
                        captured -> "ПЛАНЕТА ЗАХВАЧЕНА"
                        report.isCitadelRaid() -> if (raidWon) "ЗАСАДА УНИЧТОЖЕНА" else "РЕЙД ОТБИТ"
                        spaceAnomaly -> if (raidWon) "КОСМИЧЕСКАЯ ЦЕЛЬ ЗАЧИЩЕНА" else "ОТСТУПЛЕНИЕ"
                        else -> "ПЛАНЕТА НЕ ЗАХВАЧЕНА"
                    },
                    style = VisorType.micro,
                    color = if (captured || ((report.isCitadelRaid() || spaceAnomaly) && raidWon)) VisorColors.Gas else VisorColors.Warning,
                )
            }
            if (report.flagshipFate.isNotBlank()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.BorderSubtle))
                VisorText(
                    formattedFlagshipFate(report.flagshipFate),
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    maxLines = 3,
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LossesWell(
                title = "ПОТЕРИ АТАКУЮЩЕГО",
                color = VisorColors.AccentPrimary,
                ships = report.attackerLosses.ships,
                troops = report.attackerLosses.troops,
                turrets = 0,
                modifier = Modifier.weight(1f),
            )
            LossesWell(
                title = "ПОТЕРИ ЗАЩИТНИКА",
                color = HoloDefender,
                ships = report.defenderLosses.ships,
                troops = report.defenderLosses.troops,
                turrets = report.defenderLosses.orbitalDefenseUnits,
                modifier = Modifier.weight(1f),
            )
        }

        VisorPanelShell(accent = VisorColors.VesperaAccent, modifier = Modifier.fillMaxWidth()) {
            VisorText("ТРОФЕИ И НАГРАДЫ", style = VisorType.micro, color = VisorColors.VesperaAccent)
            val loot = report.lootedResources
            val hasRewards = loot.metal > 0.5 || loot.gas > 0.5 || loot.crystals > 0.5 || report.rewardVoidCores > 0
            if (hasRewards) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (loot.metal > 0.5) VisorText("+${formatAmount(loot.metal)} MTL", style = VisorType.label, color = VisorColors.Metal)
                    if (loot.gas > 0.5) VisorText("+${formatAmount(loot.gas)} GAS", style = VisorType.label, color = VisorColors.Gas)
                    if (loot.crystals > 0.5) VisorText("+${formatAmount(loot.crystals)} CRY", style = VisorType.label, color = VisorColors.Crystals)
                    if (report.rewardVoidCores > 0) VisorText("+${report.rewardVoidCores} VC", style = VisorType.label, color = VisorColors.VoidCores)
                }
            } else {
                VisorText("РЕСУРСЫ НЕ ЗАХВАЧЕНЫ", style = VisorType.micro, color = VisorColors.TextSecondary)
            }
        }

        // --- Орбитальная фаза и состав сторон ---
        VisorPanelShell(accent = accent, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText("ОРБИТАЛЬНАЯ ФАЗА", style = VisorType.label, color = VisorColors.AccentHighlight)
                VisorBadge(text = formatRoundsLabel(report.spaceRounds), color = accent)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EchelonWell(
                    title = "АТАКУЮЩИЙ · ${attackerFaction.shortTag()}",
                    color = VisorColors.AccentPrimary,
                    ships = mergedShips(report.survivingAttackerShips, report.attackerLosses.ships),
                    turrets = 0,
                    modifier = Modifier.weight(1f),
                )
                EchelonWell(
                    title = "ЗАЩИТНИК",
                    color = HoloDefender,
                    ships = mergedShips(report.survivingDefenderShips, report.defenderLosses.ships),
                    turrets = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits,
                    modifier = Modifier.weight(1f),
                )
            }
            val survivingAttackers = report.survivingAttackerShips.values.sum()
            val survivingDefenderShips = report.survivingDefenderShips.values.sum()
            val survivingDefenderTurrets = report.survivingDefenderTurrets
            val hasOrbitalTurrets = survivingDefenderTurrets > 0 || report.defenderLosses.orbitalDefenseUnits > 0
            val defenderSummaryText = if (hasOrbitalTurrets && survivingDefenderTurrets > 0) {
                "$survivingDefenderShips КОР. + $survivingDefenderTurrets ПВО"
            } else {
                "$survivingDefenderShips КОР."
            }
            VisorText(
                "ВЫЖИЛО: АТАКУЮЩИЙ $survivingAttackers КОР. · ЗАЩИТНИК $defenderSummaryText",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        }

        // --- Наземная фаза ---
        if (report.hasPlanetGroundPhase()) {
        VisorPanelShell(accent = HoloDefender, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText("НАЗЕМНАЯ ФАЗА", style = VisorType.label, color = HoloDefender)
                if (report.groundSectors.isNotEmpty()) {
                    val captured = report.groundSectors.count { it.status == GroundSectorStatus.CAPTURED }
                    val breached = report.groundSectors.count { it.status == GroundSectorStatus.BREACHED }
                    VisorBadge(
                        text = "ЗАХВАЧЕНО $captured / ${report.groundSectors.size}",
                        color = if (captured > 0) VisorColors.Danger else if (breached > 0) VisorColors.Warning else VisorColors.Gas,
                    )
                }
            }
            if (report.groundSectors.isEmpty()) {
                VisorText(
                    if (report.groundRounds == 0) "НАЗЕМНЫЙ ШТУРМ НЕ ПРОВОДИЛСЯ"
                    else "СЕКТОРА ПОВЕРХНОСТИ НЕ СОХРАНЕНЫ В ОТЧЁТЕ",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
            } else {
                report.groundSectors.forEach { sector ->
                    val condition = sectorCondition(sector)
                    val statusColor = sectorConditionColor(condition)
                    VisorStatWell(Modifier.fillMaxWidth()) {
                        VisorText(
                            sector.sector.displayName,
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        VisorText(
                            "УРОН ${sector.damagePercent}%",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                        )
                        VisorBadge(text = condition.label, color = statusColor)
                    }
                }
            }
            if (report.buildingDamage.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.BorderSubtle))
                report.buildingDamage.forEach { damage ->
                    BuildingIntegrityRow(damage)
                }
            }
        }
        }
    }
}

@Composable
private fun EchelonWell(
    title: String,
    color: Color,
    ships: Map<ShipType, Int>,
    turrets: Int,
    modifier: Modifier = Modifier,
) {
    VisorStatWell(modifier = modifier) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            VisorText(title, style = VisorType.micro, color = color)
            if (ships.isEmpty() && turrets <= 0) {
                VisorText("НЕТ КОРАБЛЕЙ", style = VisorType.micro, color = VisorColors.TextSecondary)
            } else {
                ships.entries.sortedBy { it.key.id }.forEach { (ship, count) ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.shipSilhouette(ship.hull), tint = color, size = 11.dp)
                        VisorText(
                            "${shipClassName(ship)} × $count",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                    }
                }
                if (turrets > 0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = color, size = 11.dp)
                        VisorText("ПВО ОРБИТЫ × $turrets", style = VisorType.micro, color = VisorColors.TextPrimary)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// ВСПОМОГАТЕЛЬНЫЕ БЛОКИ ОТЧЁТА
// ---------------------------------------------------------------------------------------------

@Composable
private fun BuildingIntegrityRow(damage: BuildingDamageReport) {
    val integrityColor = when {
        damage.damagePercent <= 0 -> VisorColors.Gas
        damage.integrityPercent < 50 -> VisorColors.Danger
        else -> VisorColors.Warning
    }
    VisorStatWell(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            VisorText(damage.buildingName.uppercase(), style = VisorType.micro, color = VisorColors.TextPrimary)
            VisorText(
                "${damage.sector.displayName} · УРОН ${damage.damagePercent}%",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        }
        VisorText("${damage.integrityPercent}%", style = VisorType.label, color = integrityColor)
    }
}

@Composable
internal fun LossesWell(
    title: String,
    color: Color,
    ships: Map<ShipType, Int>,
    troops: Map<TroopType, Int>,
    turrets: Int,
    modifier: Modifier = Modifier,
) {
    VisorPanelShell(accent = color, modifier = modifier) {
        VisorText(title, style = VisorType.micro, color = color)
        if (ships.isEmpty() && troops.isEmpty() && turrets <= 0) {
            VisorText("БЕЗ ПОТЕРЬ", style = VisorType.micro, color = VisorColors.TextSecondary)
            return@VisorPanelShell
        }
        ships.entries.sortedBy { it.key.id }.forEach { (ship, count) ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.shipSilhouette(ship.hull), tint = color, size = 11.dp)
                VisorText("${shipClassName(ship)}: −$count", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
        }
        troops.entries.sortedBy { it.key.name }.forEach { (troop, count) ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.troopIcon(troop), tint = color, size = 11.dp)
                VisorText("${troop.displayName}: −$count", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
        }
        if (turrets > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = color, size = 11.dp)
                VisorText("ПВО ОРБИТЫ: −$turrets", style = VisorType.micro, color = VisorColors.TextPrimary)
            }
        }
    }
}

/**
 * Наземная фаза на той же 2D-голограмме: скан секторов поверхности,
 * зона высадки, маркеры отрядов и прогресс захвата из `GroundProgress`.
 */
internal fun DrawScope.drawGroundHolo(
    report: BattleReport,
    playbackMs: Long,
    groundStartMs: Long,
    accent: Color,
    fieldLeft: Float,
    fieldRight: Float,
    fieldTop: Float,
    fieldBottom: Float,
) {
    val fieldW = fieldRight - fieldLeft
    val fieldH = fieldBottom - fieldTop
    val landingX = fieldLeft + fieldW * 0.07f
    val mapLeft = fieldLeft + fieldW * 0.17f
    val mapRight = fieldRight - 2.dp.toPx()
    val gap = 5.dp.toPx()
    val cellW = ((mapRight - mapLeft) - gap) / 2f
    val cellH = (fieldH - gap) / 2f
    val sectorByIndex = report.groundSectors.associateBy { it.sector.ordinal }

    // Горизонтальные линии сканирования поверхности.
    var scanY = fieldTop
    var row = 0
    while (scanY <= fieldBottom) {
        drawLine(
            VisorColors.BorderSubtle.copy(alpha = if (row % 4 == 0) 0.22f else 0.10f),
            Offset(fieldLeft, scanY),
            Offset(fieldRight, scanY),
            0.6.dp.toPx(),
        )
        scanY += 11.dp.toPx()
        row++
    }
    // Коридор высадки.
    drawLine(
        VisorColors.AccentHighlight.copy(alpha = 0.40f),
        Offset(landingX, fieldTop + 4.dp.toPx()),
        Offset(landingX, fieldBottom - 4.dp.toPx()),
        1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
    )
    for (zone in 0 until 3) {
        val zy = fieldTop + fieldH * (0.22f + 0.28f * zone)
        val marker = Path().apply {
            moveTo(landingX - 3.5.dp.toPx(), zy - 3.dp.toPx())
            lineTo(landingX + 4.5.dp.toPx(), zy)
            lineTo(landingX - 3.5.dp.toPx(), zy + 3.dp.toPx())
            close()
        }
        drawPath(marker, VisorColors.AccentHighlight.copy(alpha = 0.80f))
    }

    fun cellCenter(index: Int): Offset {
        val col = index % 2
        val cellRow = index / 2
        return Offset(
            mapLeft + col * (cellW + gap) + cellW / 2f,
            fieldTop + cellRow * (cellH + gap) + cellH / 2f,
        )
    }

    GroundSectorId.entries.forEach { sectorId ->
        val index = sectorId.ordinal
        val col = index % 2
        val cellRow = index / 2
        val left = mapLeft + col * (cellW + gap)
        val top = fieldTop + cellRow * (cellH + gap)
        val sectorReport = sectorByIndex[index]
        val condition = sectorReport?.let { sectorCondition(it) }
        val color = when (condition) {
            SectorCondition.DESTROYED -> VisorColors.Danger
            SectorCondition.DAMAGED -> HoloDefender
            SectorCondition.INTACT -> VisorColors.AccentHighlight
            null -> VisorColors.BorderSubtle
        }
        drawRect(
            color = color.copy(alpha = if (sectorReport != null) 0.12f else 0.04f),
            topLeft = Offset(left, top),
            size = Size(cellW, cellH),
        )
        drawRect(
            color = color.copy(alpha = if (sectorReport != null) 0.78f else 0.32f),
            topLeft = Offset(left, top),
            size = Size(cellW, cellH),
            style = Stroke(1.dp.toPx()),
        )
        val tick = 5.dp.toPx()
        drawLine(color, Offset(left, top), Offset(left + tick, top), 1.6.dp.toPx())
        drawLine(color, Offset(left, top), Offset(left, top + tick), 1.6.dp.toPx())
        drawLine(color, Offset(left + cellW, top + cellH), Offset(left + cellW - tick, top + cellH), 1.6.dp.toPx())
        drawLine(color, Offset(left + cellW, top + cellH), Offset(left + cellW, top + cellH - tick), 1.6.dp.toPx())
        if (sectorReport != null && condition != null && condition != SectorCondition.INTACT) {
            var hatch = left + 4.dp.toPx()
            while (hatch < left + cellW - 2.dp.toPx()) {
                drawLine(
                    color.copy(alpha = 0.22f),
                    Offset(hatch, top + cellH - 2.dp.toPx()),
                    Offset(hatch + 6.dp.toPx(), top + 2.dp.toPx()),
                    0.7.dp.toPx(),
                )
                hatch += 9.dp.toPx()
            }
            val pulse = ((playbackMs % 900L).toFloat() / 900f).coerceIn(0f, 1f)
            drawCircle(
                color = color.copy(alpha = 0.55f * (1f - pulse)),
                radius = 8.dp.toPx() + 16.dp.toPx() * pulse,
                center = cellCenter(index),
                style = Stroke(1.4.dp.toPx()),
            )
        }
    }

    // Прогресс наземной фазы по событиям `GroundProgress`.
    val transition = report.events.filterIsInstance<PhaseTransition>()
        .firstOrNull { it.newPhase == BattlePhase.GROUND_ASSAULT }
    val lastProgress = report.events.filterIsInstance<GroundProgress>()
        .filter { it.timestampMs <= playbackMs }
        .maxByOrNull { it.timestampMs }
    val durationMs = when {
        transition != null && transition.durationMs > 0L -> transition.durationMs
        report.events.isNotEmpty() -> {
            val end = report.events.maxOfOrNull { it.timestampMs } ?: groundStartMs
            (end - groundStartMs).coerceAtLeast(1_000L)
        }
        else -> 1_000L
    }
    val localProgress = ((playbackMs - groundStartMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val capturedShare = if (lastProgress != null && lastProgress.sectorsTotal > 0) {
        lastProgress.sectorsCaptured.toFloat() / lastProgress.sectorsTotal.toFloat()
    } else {
        localProgress
    }

    // Маркеры десанта: высадка слева -> сектора поверхности.
    val troopKinds = (report.survivingAttackerTroops.keys + report.attackerLosses.troops.keys)
        .distinct()
        .sortedBy { it.ordinal }
    troopKinds.forEachIndexed { index, troop ->
        val start = Offset(landingX + 6.dp.toPx(), fieldTop + fieldH * (0.22f + 0.28f * (index % 3)))
        val targetIndex = if (report.groundSectors.isEmpty()) index % 4
        else report.groundSectors[index % report.groundSectors.size].sector.ordinal
        val end = cellCenter(targetIndex)
        val startAt = 0.08f + 0.10f * index
        val travel = ((localProgress - startAt) / 0.55f).coerceIn(0f, 1f)
        val eased = travel * travel * (3f - 2f * travel)
        val position = Offset(
            start.x + (end.x - start.x) * eased,
            start.y + (end.y - start.y) * eased,
        )
        drawLine(
            VisorColors.AccentHighlight.copy(alpha = 0.24f),
            start,
            position,
            1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
        )
        val markerColor = when (troop) {
            TroopType.INFANTRY -> VisorColors.AccentHighlight
            TroopType.MECH -> accent
            TroopType.SIEGE_TANK -> HoloDefender
        }
        when (troop) {
            TroopType.INFANTRY -> drawCircle(
                markerColor.copy(alpha = 0.92f),
                3.2.dp.toPx(),
                position,
                style = Stroke(1.4.dp.toPx()),
            )
            TroopType.MECH -> {
                val tri = Path().apply {
                    moveTo(position.x, position.y - 4.dp.toPx())
                    lineTo(position.x + 3.6.dp.toPx(), position.y + 3.dp.toPx())
                    lineTo(position.x - 3.6.dp.toPx(), position.y + 3.dp.toPx())
                    close()
                }
                drawPath(tri, markerColor.copy(alpha = 0.92f), style = Stroke(1.4.dp.toPx()))
            }
            TroopType.SIEGE_TANK -> drawRect(
                color = markerColor.copy(alpha = 0.92f),
                topLeft = Offset(position.x - 3.4.dp.toPx(), position.y - 2.6.dp.toPx()),
                size = Size(6.8.dp.toPx(), 5.2.dp.toPx()),
                style = Stroke(1.4.dp.toPx()),
            )
        }
        if (eased > 0.92f) {
            drawCircle(
                color = markerColor.copy(alpha = 0.35f),
                radius = 6.dp.toPx(),
                center = position,
                style = Stroke(1.dp.toPx()),
            )
        }
    }

    // Полоса захвата секторов внизу поля.
    val barY = fieldBottom - 2.dp.toPx()
    drawLine(
        VisorColors.BorderSubtle.copy(alpha = 0.65f),
        Offset(mapLeft, barY),
        Offset(mapRight, barY),
        2.dp.toPx(),
    )
    drawLine(
        if (capturedShare > 0f) HoloDefenderAlert.copy(alpha = 0.90f) else VisorColors.AccentHighlight,
        Offset(mapLeft, barY),
        Offset(mapLeft + (mapRight - mapLeft) * capturedShare.coerceIn(0f, 1f), barY),
        2.dp.toPx(),
    )
}
