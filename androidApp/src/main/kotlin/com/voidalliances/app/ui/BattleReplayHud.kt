package com.voidalliances.app.ui

import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BuildingDamageReport
import com.voidalliances.core.combat.GroundSectorId
import com.voidalliances.core.combat.GroundSectorReport
import com.voidalliances.core.combat.GroundSectorStatus
import com.voidalliances.core.combat.ShieldImpact
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.combat.WeaponFire
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.core.combat.BattleCosmetics
import com.voidalliances.core.combat.BattleLosses
import com.voidalliances.core.model.Resources
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Вкладки тактического реплея. */
private enum class ReplayTab(val title: String) {
    ORBIT("ОРБИТА"),
    GROUND("ШТУРМ ПОВЕРХНОСТИ"),
    SUMMARY("СВОДКА")
}

/**
 * Согласованная сводка сил и потерь.
 *
 * Считается от реальных живых единиц (корабли + десант + турели), а не от
 * условного «веса HP», поэтому шкала не показывает ложные `96% / 4%` при
 * статусе «Без потерь». Никаких сырых английских enum в UI.
 */
private data class ForceBalance(
    val attackerStart: Int,
    val defenderStart: Int,
    val attackerLeft: Int,
    val defenderLeft: Int,
    val attackerLost: Int,
    val defenderLost: Int
) {
    val totalLeft: Int get() = attackerLeft + defenderLeft
    val attackerShare: Float
        get() = if (totalLeft <= 0) 0.5f else attackerLeft.toFloat() / totalLeft.toFloat()
    val defenderShare: Float get() = 1f - attackerShare
}

@Composable
fun BattleReplayHud(
    replay: BattleReplay,
    playbackMs: Long,
    accent: Color,
    attackerFaction: Faction,
    speed: Int,
    paused: Boolean,
    onSpeedChange: (Int) -> Unit,
    onPauseToggle: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    localPlayerId: String = "",
) {
    val report = replay.report
    val isAnomalyBattle = report.operationKind == BattleOperationKind.ANOMALY_BATTLE ||
        report.planetId.startsWith("anomaly_", ignoreCase = true) ||
        report.battleId.contains("ANOMALY", ignoreCase = true)
    val tabs = remember(isAnomalyBattle) {
        if (isAnomalyBattle) listOf(ReplayTab.ORBIT, ReplayTab.SUMMARY) else ReplayTab.entries
    }
    // [V20-10] По умолчанию открыта `СВОДКА`: пока нет нового 2D-тактического
    // радара, вкладка `ОРБИТА` начиналась почти пустым чёрным полем.
    var selectedTab by remember(report.battleId) { mutableStateOf(ReplayTab.SUMMARY) }
    LaunchedEffect(report.battleId, isAnomalyBattle) {
        if (selectedTab !in tabs) {
            selectedTab = ReplayTab.SUMMARY
        }
    }
    val activeTab = if (selectedTab in tabs) selectedTab else ReplayTab.SUMMARY
    val tabIndex = tabs.indexOf(activeTab).coerceAtLeast(0)
    val balance = remember(replay, playbackMs / 120L) { forceBalanceAt(report, playbackMs) }
    val outcome = outcomeLabel(report, localPlayerId)
    val headlineColor = if (outcome == "ПОРАЖЕНИЕ") VisorColors.Danger else accent

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Закреплённая шапка: тип операции, цель и итог. Никаких `BATTLE_...` ID.
        VisorModalHeader(
            title = reportHeaderTitle(report),
            subtitle = "${report.operationKind.title} · ${outcome}",
            onClose = onSkip,
            accent = headlineColor,
        )

        // Закреплённая полоса вкладок — вне прокручиваемого контента.
        VisorTabStrip(
            tabs = tabs.map { it.title to null },
            selectedIndex = tabIndex,
            accent = accent,
            onSelect = { idx -> selectedTab = tabs[idx.coerceIn(0, tabs.lastIndex)] },
            height = 24.dp,
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                ReplayTab.ORBIT -> OrbitalPhaseTab(
                    report = report,
                    balance = balance,
                    playbackMs = playbackMs,
                    accent = accent,
                    attackerFaction = attackerFaction,
                )
                ReplayTab.GROUND -> GroundPhaseTab(report = report, accent = accent)
                ReplayTab.SUMMARY -> SummaryTab(report = report, outcome = outcome, accent = headlineColor)
            }
        }

        // Закреплённые контролы реплея: пауза/пуск, скорость и выход к отчёту.
        VisorPanelShell(
            accent = accent,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // [QA-10] Пуск/пауза — векторные иконки `▶ / ⏸` вместо текста.
                VisorBadgeIconButton(
                    icon = if (paused) VisorIcons.ReplayPlay else VisorIcons.ReplayPause,
                    contentDescription = if (paused) "Пуск" else "Пауза",
                    onClick = onPauseToggle,
                    accent = accent,
                    size = 26.dp,
                )
                listOf(1, 2).forEach { value ->
                    VisorTab(
                        label = "${value}×",
                        selected = speed == value,
                        onClick = { onSpeedChange(value) },
                        accent = accent,
                        modifier = Modifier.heightIn(min = 24.dp),
                    )
                }
                Box(Modifier.weight(1f))
                VisorSecondaryButton(
                    label = "К ОТЧЁТУ",
                    onClick = onSkip,
                    accent = VisorColors.TextSecondary,
                    modifier = Modifier.heightIn(min = 24.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// ОРБИТА // HOLO-TABLE
// ---------------------------------------------------------------------------------------------

@Composable
private fun OrbitalPhaseTab(
    report: BattleReport,
    balance: ForceBalance,
    playbackMs: Long,
    accent: Color,
    attackerFaction: Faction,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Шкала сил сторон: только реальные единицы, без ложных процентов.
        VisorPanelShell(accent = accent, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    "АТАКУЮЩИЙ · ${balance.attackerLeft} ЕД.",
                    style = VisorType.micro,
                    color = VisorColors.AccentPrimary,
                )
                VisorBadge(text = "ОРБИТАЛЬНАЯ ФАЗА", color = accent)
                VisorText(
                    "ЗАЩИТНИК · ${balance.defenderLeft} ЕД.",
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                )
            }
            Row(Modifier.fillMaxWidth().height(6.dp)) {
                val weight = balance.attackerShare.coerceIn(0.02f, 0.98f)
                Box(Modifier.fillMaxHeight().weight(weight).background(VisorColors.AccentPrimary))
                Box(Modifier.fillMaxHeight().weight(1f - weight).background(VisorColors.Warning))
            }
            VisorText(
                "ПОТЕРИ: АТАКУЮЩИЙ ${balance.attackerLost} · ЗАЩИТНИК ${balance.defenderLost}" +
                    if (balance.attackerLost + balance.defenderLost == 0) " · БЕЗ ПОТЕРЬ" else "",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        }

        HoloTable(
            report = report,
            playbackMs = playbackMs,
            accent = accent,
            attackerFaction = attackerFaction,
            balance = balance,
            // [T6] Голограмма `ОРБИТА` выше: силуэты и трассеры читаются на
            // тёмном фоне так же, как `ШТУРМ ПОВЕРХНОСТИ`.
            modifier = Modifier.fillMaxWidth().heightIn(min = 156.dp),
        )

        // Эшелоны сторон: читаемые силуэты классов, без абстрактных точек.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EchelonWell(
                title = "АТАКУЮЩИЙ",
                color = VisorColors.AccentPrimary,
                ships = mergedShips(report.survivingAttackerShips, report.attackerLosses.ships),
                turrets = 0,
                modifier = Modifier.weight(1f),
            )
            EchelonWell(
                title = "ЗАЩИТНИК",
                color = VisorColors.Warning,
                ships = mergedShips(report.survivingDefenderShips, report.defenderLosses.ships),
                turrets = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits,
                modifier = Modifier.weight(1f),
            )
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
    VisorPanelShell(accent = color, modifier = modifier, contentPadding = PaddingValues(8.dp)) {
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

/**
 * Двухфланговая тактическая голограмма: эшелоны атакующего и защитника
 * напротив друг друга, трассеры залпов по шагам реплея и щитовые вспышки.
 * Строго 2D Compose Canvas, без 3D-рендера боя.
 */
@Composable
private fun HoloTable(
    report: BattleReport,
    playbackMs: Long,
    accent: Color,
    attackerFaction: Faction,
    balance: ForceBalance,
    modifier: Modifier = Modifier,
) {
    val attackerShips = mergedShips(report.survivingAttackerShips, report.attackerLosses.ships)
    val defenderShips = mergedShips(report.survivingDefenderShips, report.defenderLosses.ships)
    val squads = remember(report) {
        report.events.filterIsInstance<SquadManeuver>().associateBy { it.squadId }
    }
    val shots = report.events.filterIsInstance<WeaponFire>()
        .filter { it.timestampMs <= playbackMs && it.timestampMs >= playbackMs - 2_200L }
    val impacts = report.events.filterIsInstance<ShieldImpact>()
        .filter { it.timestampMs <= playbackMs && it.timestampMs >= playbackMs - 900L }
    val hitSquads = impacts.map { it.targetSquadId }.toSet()

    Box(
        modifier
            .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
            .padding(4.dp),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val step = 18.dp.toPx()
            var gx = step
            while (gx < w) {
                drawLine(VisorColors.BorderSubtle.copy(alpha = 0.28f), Offset(gx, 0f), Offset(gx, h), 0.5.dp.toPx())
                gx += step
            }
            var gy = step
            while (gy < h) {
                drawLine(VisorColors.BorderSubtle.copy(alpha = 0.28f), Offset(0f, gy), Offset(w, gy), 0.5.dp.toPx())
                gy += step
            }

            val leftX = w * 0.17f
            val rightX = w * 0.83f
            val midY = h * 0.5f

            // Фланговые колонны эшелонов.
            drawLine(
                VisorColors.AccentPrimary.copy(alpha = 0.5f),
                Offset(leftX, h * 0.12f),
                Offset(leftX, h * 0.88f),
                1.2.dp.toPx(),
            )
            drawLine(
                VisorColors.Warning.copy(alpha = 0.5f),
                Offset(rightX, h * 0.12f),
                Offset(rightX, h * 0.88f),
                1.2.dp.toPx(),
            )

            // Силуэты классов: атакующий слева, защитник справа.
            drawFlank(leftX, attackSide = true, h, attackerShips, hitSquads, report)
            drawFlank(rightX, attackSide = false, h, defenderShips, hitSquads, report)

            // Центральная зона обмена залпами.
            drawCircle(
                VisorColors.AccentHighlight.copy(alpha = 0.18f),
                radius = (h * 0.24f).coerceAtLeast(16.dp.toPx()),
                center = Offset(w * 0.5f, midY),
            )

            // Трассеры по шагам реплея.
            shots.forEach { shot ->
                val from = squads[shot.attackerSquadId]
                val target = squads[shot.targetSquadId]
                val attackerSide = shot.attackerSquadId.startsWith("attacker")
                val fromOffset = Offset(
                    if (attackerSide) leftX + w * 0.06f else rightX - w * 0.06f,
                    midY - h * 0.14f + flankOffset(shot.attackerSquadId, h)
                )
                val toOffset = Offset(
                    if (target?.side?.name == "DEFENDER") rightX - w * 0.05f else leftX + w * 0.05f,
                    midY - h * 0.10f + flankOffset(shot.targetSquadId, h)
                )
                val tracerColor = if (attackerSide) VisorColors.AccentPrimary
                else VisorColors.Warning
                // Свечение под трассером + яркая линия: залп виден на голограмме.
                drawLine(
                    color = tracerColor.copy(alpha = 0.22f),
                    start = fromOffset,
                    end = toOffset,
                    strokeWidth = 4.dp.toPx(),
                )
                drawLine(
                    color = tracerColor.copy(alpha = 0.95f),
                    start = fromOffset,
                    end = toOffset,
                    strokeWidth = 2.dp.toPx(),
                )
            }

            // Щитовые вспышки: расширяющееся кольцо в точке попадания.
            impacts.forEach { impact ->
                val defenderSide = impact.targetSquadId.startsWith("defender")
                val impactX = if (defenderSide) rightX - w * 0.05f else leftX + w * 0.05f
                val impactY = midY - h * 0.10f + flankOffset(impact.targetSquadId, h)
                val age = ((playbackMs - impact.timestampMs).toFloat() / 900f).coerceIn(0f, 1f)
                val ringRadius = (10.dp.toPx() + 16.dp.toPx() * age)
                drawCircle(
                    color = VisorColors.AccentHighlight.copy(alpha = 0.75f * (1f - age)),
                    radius = ringRadius,
                    center = Offset(impactX, impactY),
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
        // Подписи сторон поверх голограммы, без сырых ID.
        Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 4.dp)) {
            VisorText("ЭШЕЛОН АТАКИ", style = VisorType.micro, color = VisorColors.AccentPrimary)
            Spacer(Modifier.weight(1f))
            VisorText("ЭШЕЛОН ОБОРОНЫ", style = VisorType.micro, color = VisorColors.Warning)
        }
        Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 4.dp)) {
            VisorText(
                "${attackerFaction.shortTag()} · ${balance.attackerLeft} ЕД.",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
            Spacer(Modifier.weight(1f))
            VisorText(
                "${balance.defenderLeft} ЕД. · СЕКТОР ОБОРОНЫ",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlank(
    x: Float,
    attackSide: Boolean,
    h: Float,
    ships: Map<ShipType, Int>,
    hitSquads: Set<String>,
    report: BattleReport,
) {
    if (ships.isEmpty()) return
    val color = if (attackSide) VisorColors.AccentPrimary else VisorColors.Warning
    val entries = ships.entries.sortedBy { it.key.id }
    val rowHeight = h * 0.16f
    val startY = h * 0.22f
    entries.forEachIndexed { index, (ship, count) ->
        val y = (startY + index * rowHeight).coerceAtMost(h - 10.dp.toPx())
        val shipId = "${if (attackSide) "attacker" else "defender"}_${ship.id}"
        val isHit = hitSquads.any { it == shipId }
        drawCircle(
            color = if (isHit) VisorColors.Danger.copy(alpha = 0.90f) else color.copy(alpha = 0.42f),
            radius = 8.dp.toPx(),
            center = Offset(x, y),
        )
        drawCircle(
            color = color.copy(alpha = 0.95f),
            radius = 8.dp.toPx(),
            center = Offset(x, y),
            style = Stroke(1.4.dp.toPx()),
        )
        // Носитель — крупный ромб, остальные — штрихи силуэта.
        if (ship.hull == com.voidalliances.core.model.ShipClass.CARRIER) {
            val r = 9.dp.toPx()
            val carrierStroke = 2.dp.toPx()
            drawLine(color, Offset(x - r, y), Offset(x, y - r), carrierStroke)
            drawLine(color, Offset(x, y - r), Offset(x + r, y), carrierStroke)
            drawLine(color, Offset(x + r, y), Offset(x, y + r), carrierStroke)
            drawLine(color, Offset(x, y + r), Offset(x - r, y), carrierStroke)
        } else {
            drawLine(
                color,
                Offset(x - 8.dp.toPx(), y + 3.dp.toPx()),
                Offset(x + (if (attackSide) 10 else -10).dp.toPx(), y - 3.dp.toPx()),
                2.6.dp.toPx(),
            )
        }
        drawRect(
            color = color.copy(alpha = 0.55f),
            topLeft = Offset(x - 2.5.dp.toPx(), y + 9.dp.toPx()),
            size = Size(5.dp.toPx(), (rowHeight * 0.35f * (count.coerceAtLeast(1))).coerceAtMost(rowHeight * 0.5f)),
        )
    }
}

private fun flankOffset(squadId: String, h: Float): Float {
    val index = (squadId.hashCode() and 0x7FFFFFFF) % 5
    return (index - 2) * h * 0.05f
}

// ---------------------------------------------------------------------------------------------
// ШТУРМ ПОВЕРХНОСТИ // GROUND ASSAULT
// ---------------------------------------------------------------------------------------------

@Composable
private fun GroundPhaseTab(report: BattleReport, accent: Color) {
    val sectors = report.groundSectors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (sectors.isEmpty()) {
            VisorPanelShell(accent = accent, modifier = Modifier.fillMaxWidth()) {
                VisorText("ШТУРМ ПОВЕРХНОСТИ · НЕТ ДАННЫХ", style = VisorType.label, color = accent)
                VisorText(
                    "В этом реплее наземная фаза не проводилась или сохранена старой версией.",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                )
            }
            return@Column
        }
        VisorPanelShell(accent = accent, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText("4 ТАКТИЧЕСКИХ СЕКТОРА", style = VisorType.label, color = VisorColors.TextPrimary)
                val capturedCount = sectors.count { it.status == GroundSectorStatus.CAPTURED }
                val breachedCount = sectors.count { it.status == GroundSectorStatus.BREACHED }
                VisorBadge(
                    text = "ЗАХВАЧЕНО $capturedCount / ${sectors.size}",
                    color = when {
                        capturedCount > 0 -> VisorColors.Danger
                        breachedCount > 0 -> VisorColors.Warning
                        else -> VisorColors.Gas
                    },
                )
            }
            VisorText(
                "Урон зданиям мягкий и ступенчатый: лёгкий налёт 5–10%, тяжёлый бой 15–20%, " +
                    "захват 30–40%. Здания не сносятся в ноль.",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 3,
            )
        }
        sectors.forEach { sector ->
            SectorCard(sector = sector, accent = accent)
        }
        if (report.buildingDamage.isNotEmpty()) {
            VisorPanelShell(accent = VisorColors.Warning, modifier = Modifier.fillMaxWidth()) {
                VisorText("СОСТОЯНИЕ ПОСТРОЕК", style = VisorType.label, color = VisorColors.Warning)
                report.buildingDamage.forEach { damage ->
                    BuildingIntegrityRow(damage)
                }
            }
        }
    }
}

@Composable
private fun SectorCard(sector: GroundSectorReport, accent: Color) {
    val statusColor = when (sector.status) {
        GroundSectorStatus.CAPTURED -> VisorColors.Danger
        GroundSectorStatus.BREACHED -> VisorColors.Warning
        GroundSectorStatus.HELD -> VisorColors.Gas
    }
    VisorPanelShell(accent = statusColor, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(sector.sector.displayName, style = VisorType.label, color = VisorColors.TextPrimary)
            VisorBadge(text = sector.status.displayName, color = statusColor)
        }
        VisorText(
            if (sector.buildings.isEmpty()) "ЗДАНИЙ НЕТ" else sector.buildings.joinToString(" · "),
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )
        VisorStatWell(Modifier.fillMaxWidth()) {
            VisorText("УРОН ${sector.damagePercent}%", style = VisorType.micro, color = statusColor)
            Box(Modifier.weight(1f))
            VisorText(
                "ЦЕЛОСТНОСТЬ ${(100 - sector.damagePercent).coerceIn(0, 100)}%",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
            )
        }
        VisorProgressBar(
            fraction = ((100 - sector.damagePercent).coerceIn(0, 100)).toFloat() / 100f,
            fillColor = when {
                sector.status == GroundSectorStatus.CAPTURED || sector.damagePercent >= 30 -> VisorColors.Danger
                sector.status == GroundSectorStatus.BREACHED || sector.damagePercent > 0 -> VisorColors.Warning
                else -> VisorColors.Gas
            },
            height = 4.dp,
        )
    }
}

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

// ---------------------------------------------------------------------------------------------
// СВОДКА
// ---------------------------------------------------------------------------------------------

@Composable
private fun SummaryTab(report: BattleReport, outcome: String, accent: Color) {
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
                Column(Modifier.weight(1f)) {
                    VisorText(report.operationKind.title, style = VisorType.label, color = accent)
                    VisorText(
                        report.targetName.ifBlank { "СЕКТОР" }.uppercase(),
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                }
                VisorBadge(text = outcome, color = accent)
            }
            VisorText(
                "РАУНДЫ: ${report.spaceRounds} КОСМ. / ${report.groundRounds} НАЗ.",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
            if (report.flagshipFate.isNotBlank()) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.BorderSubtle))
                VisorText(
                    report.flagshipFate.uppercase(),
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
                color = VisorColors.Warning,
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
    }
}

@Composable
private fun LossesWell(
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

// ---------------------------------------------------------------------------------------------
// Экран и модальный отчёт
// ---------------------------------------------------------------------------------------------

@Composable
fun BattleReplayScreen(
    replay: BattleReplay,
    accent: Color,
    attackerFaction: Faction = Faction.AEGIS,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    localPlayerId: String = "",
) {
    val duration = remember(replay) { replay.durationMs.coerceAtLeast(1L) }
    var playbackMs by remember(replay) { mutableLongStateOf(0L) }
    var paused by remember(replay) { mutableStateOf(false) }
    var speed by remember(replay) { mutableIntStateOf(1) }
    val currentOnExit by rememberUpdatedState(onExit)

    LaunchedEffect(replay, paused, speed) {
        if (paused) return@LaunchedEffect
        while (playbackMs < duration) {
            delay(60L)
            playbackMs = (playbackMs + 60L * speed).coerceAtMost(duration)
        }
        paused = true
    }

    BackHandler(onBack = currentOnExit)

    // Единый верхний модальный слой: плотная подложка не пропускает HUD,
    // журнал событий и боковые панели снизу.
    Box(modifier.fillMaxSize().zIndex(40f)) {
        VisorModalBackdrop(
            onDismiss = currentOnExit,
            backdropAlpha = 0.88f,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) {
            BattleReplayHud(
                replay = replay,
                playbackMs = playbackMs,
                accent = accent,
                attackerFaction = attackerFaction,
                speed = speed,
                paused = paused,
                onSpeedChange = { speed = it },
                onPauseToggle = { paused = !paused },
                onSkip = currentOnExit,
                localPlayerId = localPlayerId,
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            )
        }
    }
}

fun BattleReport.isBloodlessCapture(): Boolean =
    spaceRounds == 0 &&
        groundRounds == 0 &&
        defenderLosses.totalUnits == 0 &&
        attackerLosses.totalUnits == 0 &&
        survivingDefenderShips.isEmpty() &&
        survivingDefenderTroops.isEmpty()

@Composable
fun BattleSummaryDialog(
    report: BattleReport,
    localPlayerId: String,
    accent: Color,
    onDismiss: () -> Unit,
    onWatchReplay: (() -> Unit)? = null,
) {
    val outcome = outcomeLabel(report, localPlayerId)
    val headlineColor = if (outcome == "ПОРАЖЕНИЕ") VisorColors.Danger else accent
    val noLandingTroops = report.survivingAttackerTroops.isEmpty() && report.attackerLosses.troops.isEmpty()

    BackHandler(onBack = onDismiss)

    VisorModalBackdrop(
        onDismiss = onDismiss,
        backdropAlpha = 0.86f,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.zIndex(40f),
    ) {
        VisorPanelShell(
            accent = headlineColor,
            containerAlpha = 0.97f,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 540.dp)
                .heightIn(max = 320.dp),
        ) {
            VisorModalHeader(
                title = reportHeaderTitle(report),
                subtitle = "${report.operationKind.title} · $outcome",
                onClose = onDismiss,
                accent = headlineColor,
            )
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VisorText(
                    "РАУНДЫ: ${report.spaceRounds} КОСМ. / ${report.groundRounds} НАЗ.",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
                if (!report.isPlanetCaptured) {
                    VisorText(
                        when {
                            report.homeSystemProtected -> "ПЛАНЕТА НЕ ЗАХВАЧЕНА · РОДНАЯ СИСТЕМА ЗАЩИЩЕНА"
                            noLandingTroops -> "ПЛАНЕТА НЕ ЗАХВАЧЕНА · ДЕСАНТ НЕ ВЫСАЖЕН"
                            outcome == "ПОБЕДА" -> "ПЛАНЕТА НЕ ЗАХВАЧЕНА · ОРБИТУ УДЕРЖАЛ ГАРНИЗОН"
                            else -> "ПЛАНЕТА НЕ ЗАХВАЧЕНА · АТАКА ОТБИТА"
                        },
                        style = VisorType.micro,
                        color = VisorColors.Warning,
                        maxLines = 2,
                    )
                }
                if (report.flagshipFate.isNotBlank()) {
                    VisorText(
                        report.flagshipFate.uppercase(),
                        style = VisorType.micro,
                        color = VisorColors.Warning,
                        maxLines = 3,
                    )
                }
                if (report.groundSectors.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VisorText(
                            "СЕКТОРЫ: УДЕРЖАНО ${report.groundSectors.count { it.status == GroundSectorStatus.HELD }} · " +
                                "ПРОРВАНО ${report.groundSectors.count { it.status == GroundSectorStatus.BREACHED }} · " +
                                "ЗАХВАЧЕНО ${report.groundSectors.count { it.status == GroundSectorStatus.CAPTURED }}",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 2,
                        )
                    }
                    val totalDamage = report.buildingDamage.sumOf { it.damagePercent }
                    if (totalDamage > 0) {
                        VisorText(
                            "ЗДАНИЯ: МЯГКИЙ УРОН ${report.buildingDamage.minOf { it.damagePercent }}–" +
                                "${report.buildingDamage.maxOf { it.damagePercent }}% · ИНТЕГРАЛЬНОСТЬ СОХРАНЕНА",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 2,
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.BorderSubtle))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        color = VisorColors.Warning,
                        ships = report.defenderLosses.ships,
                        troops = report.defenderLosses.troops,
                        turrets = report.defenderLosses.orbitalDefenseUnits,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onWatchReplay != null) {
                    VisorPrimaryButton(
                        label = "СХЕМА БОЯ",
                        onClick = onWatchReplay,
                        accent = accent,
                        modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                    )
                }
                VisorSecondaryButton(
                    label = "ЗАКРЫТЬ",
                    onClick = onDismiss,
                    accent = VisorColors.TextSecondary,
                    modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Данные и форматирование
// ---------------------------------------------------------------------------------------------

/** Понятный заголовок: тип операции + человекочитаемая цель, без `BATTLE_...` ID. */
private fun reportHeaderTitle(report: BattleReport): String {
    val target = report.targetName.ifBlank { report.operationKind.title }
    return "${report.operationKind.title} · ${target.uppercase()}"
}

private fun outcomeLabel(report: BattleReport, localPlayerId: String): String {
    val playerId = localPlayerId.ifBlank { report.attackerPlayerId }
    return when {
        report.isPlanetCaptured && report.winnerId == playerId -> "ПОБЕДА"
        report.homeSystemProtected && report.winnerId == playerId -> "ПОБЕДА"
        report.isPlanetCaptured -> "ПОРАЖЕНИЕ"
        report.winnerId == playerId -> if (report.spaceRounds == 0 && report.groundRounds == 0) "ОТСТУПЛЕНИЕ" else "ПОБЕДА"
        else -> "ПОРАЖЕНИЕ"
    }
}

/** Сводка сил и потерь на момент [playbackMs] от реальных единиц. */
private fun forceBalanceAt(report: BattleReport, playbackMs: Long): ForceBalance {
    val attackerStart = report.survivingAttackerShips.values.sum() +
        report.attackerLosses.ships.values.sum() +
        report.survivingAttackerTroops.values.sum() +
        report.attackerLosses.troops.values.sum()
    val defenderStart = report.survivingDefenderShips.values.sum() +
        report.defenderLosses.ships.values.sum() +
        report.survivingDefenderTroops.values.sum() +
        report.defenderLosses.troops.values.sum() +
        report.survivingDefenderTurrets +
        report.defenderLosses.orbitalDefenseUnits

    var lostAttacker = 0
    var lostDefender = 0
    report.events.forEach { event ->
        if (event is UnitDestroyed && event.timestampMs <= playbackMs) {
            if (event.squadId.startsWith("attacker") || event.squadId.contains("attacker")) {
                lostAttacker += event.unitsLost
            } else {
                lostDefender += event.unitsLost
            }
        }
    }
    return ForceBalance(
        attackerStart = attackerStart,
        defenderStart = defenderStart,
        attackerLeft = (attackerStart - lostAttacker).coerceAtLeast(0),
        defenderLeft = (defenderStart - lostDefender).coerceAtLeast(0),
        attackerLost = lostAttacker,
        defenderLost = lostDefender,
    )
}

private fun mergedShips(surviving: Map<ShipType, Int>, lost: Map<ShipType, Int>): Map<ShipType, Int> {
    val result = linkedMapOf<ShipType, Int>()
    surviving.forEach { (ship, count) -> if (count > 0) result[ship.blueprint] = (result[ship.blueprint] ?: 0) + count }
    lost.forEach { (ship, count) -> if (count > 0) result[ship.blueprint] = (result[ship.blueprint] ?: 0) + count }
    return result
}

/** Единая русская терминология классов: Носитель / Флагман, без сырых enum. */
private fun shipClassName(ship: ShipType): String = when (ship.hull) {
    com.voidalliances.core.model.ShipClass.CARRIER -> "Носитель"
    com.voidalliances.core.model.ShipClass.INTERCEPTOR -> "Перехватчик"
    com.voidalliances.core.model.ShipClass.FIGHTER -> "Истребитель"
    com.voidalliances.core.model.ShipClass.BOMBER -> "Бомбардировщик"
    com.voidalliances.core.model.ShipClass.CARGO -> "Транспорт"
}

// ---------------------------------------------------------------------------------------------
// Предпросмотры (800×360, шрифт 1.0× и 1.3×)
// ---------------------------------------------------------------------------------------------

private fun previewReport(): BattleReport = BattleReport(
    battleId = "battle_anomaly_seed",
    planetId = "planet_preview",
    seed = 7L,
    attackerPlayerId = "p1",
    defenderPlayerId = "npc",
    winnerId = "p1",
    isPlanetCaptured = false,
    attackerLosses = BattleLosses(
        ships = mapOf(ShipType(com.voidalliances.core.model.ShipClass.FIGHTER, com.voidalliances.core.model.ShipTier.MK1) to 2),
        troops = mapOf(TroopType.INFANTRY to 4),
    ),
    defenderLosses = BattleLosses(
        ships = mapOf(ShipType(com.voidalliances.core.model.ShipClass.INTERCEPTOR, com.voidalliances.core.model.ShipTier.MK1) to 3),
        orbitalDefenseUnits = 1,
    ),
    lootedResources = Resources(metal = 1200.0, gas = 400.0, crystals = 90.0),
    cosmeticLoadouts = BattleCosmetics(),
    events = emptyList(),
    spaceRounds = 4,
    groundRounds = 3,
    survivingAttackerShips = mapOf(
        ShipType(com.voidalliances.core.model.ShipClass.CARRIER, com.voidalliances.core.model.ShipTier.MK1) to 1,
        ShipType(com.voidalliances.core.model.ShipClass.FIGHTER, com.voidalliances.core.model.ShipTier.MK1) to 5,
    ),
    survivingAttackerTroops = mapOf(TroopType.INFANTRY to 12),
    survivingDefenderShips = emptyMap(),
    survivingDefenderTroops = mapOf(TroopType.INFANTRY to 3),
    targetName = "Колония Веспера",
    operationKind = BattleOperationKind.COLONY_ASSAULT,
    groundSectors = GroundSectorId.entries.mapIndexed { index, sector ->
        GroundSectorReport(
            sector = sector,
            status = if (index == 0) GroundSectorStatus.CAPTURED else GroundSectorStatus.BREACHED,
            buildings = sector.buildingTypes.take(2).map { it.displayName },
            damagePercent = 18,
        )
    },
    buildingDamage = GroundSectorId.entries.take(2).mapIndexed { index, sector ->
        BuildingDamageReport(
            slotId = index,
            buildingName = sector.buildingTypes.first().displayName,
            damagePercent = 18,
            integrityPercent = 82,
            sector = sector,
        )
    },
    flagshipFate = "Флагман Аврора (MK1) ушёл в аварийный варп на Колония Альфа — требуется ремонт",
)

@Preview(name = "Battle Replay 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewBattleReplay800x360() {
    val replay = remember { previewReport().toReplay() }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        BattleReplayScreen(
            replay = replay,
            accent = VisorColors.AccentPrimary,
            onExit = {},
            modifier = Modifier.fillMaxSize().padding(6.dp),
        )
    }
}

@Preview(
    name = "Battle Replay 800x360 (1.3x)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewBattleReplay800x360LargeFont() {
    val replay = remember { previewReport().toReplay() }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        BattleReplayScreen(
            replay = replay,
            accent = VisorColors.AccentPrimary,
            onExit = {},
            modifier = Modifier.fillMaxSize().padding(6.dp),
        )
    }
}
