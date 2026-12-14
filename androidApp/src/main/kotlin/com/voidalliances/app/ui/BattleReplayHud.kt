package com.voidalliances.app.ui

import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleVisualEvent
import com.voidalliances.core.combat.BuildingDamageReport
import com.voidalliances.core.combat.GroundSectorId
import com.voidalliances.core.combat.GroundSectorReport
import com.voidalliances.core.combat.GroundSectorStatus
import com.voidalliances.core.combat.ShieldImpact
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.combat.WeaponFire
import com.voidalliances.core.combat.WeaponStyle
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.core.combat.BattleCosmetics
import com.voidalliances.core.combat.BattleLosses
import com.voidalliances.core.model.Resources
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Вкладки тактического реплея. */
private enum class ReplayTab(val title: String) {
    ORBIT("ОРБИТА"),
    GROUND("ШТУРМ ПОВЕРХНОСТИ"),
    SUMMARY("СВОДКА")
}

/** Окно, в котором держим трассеры/ракеты на тактическом радаре, мс. */
private const val RADAR_TRAIL_MS = 2_200L

/** Окно вспышек попаданий по щиту/корпусу, мс. */
private const val IMPACT_TRAIL_MS = 900L

/** Окно затухания уничтоженной единицы, мс. */
private const val DESTROY_TRAIL_MS = 700L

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
    val attackerHull: Float
        get() = if (attackerStart <= 0) 1f else attackerLeft.toFloat() / attackerStart.toFloat()
    val defenderHull: Float
        get() = if (defenderStart <= 0) 1f else defenderLeft.toFloat() / defenderStart.toFloat()
}

/** Состояние сектора поверхности по реальным данным `GroundAssault`. */
private enum class SectorCondition(val label: String) {
    INTACT("УЦЕЛЕЛ"),
    DAMAGED("ПОВРЕЖДЁН"),
    DESTROYED("РАЗРУШЕН")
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
    onSeek: (Long) -> Unit = {},
) {
    val report = replay.report
    val isAnomalyBattle = report.operationKind == BattleOperationKind.ANOMALY_BATTLE ||
        report.planetId.startsWith("anomaly_", ignoreCase = true) ||
        report.battleId.contains("ANOMALY", ignoreCase = true)
    val tabs = remember(isAnomalyBattle) {
        // У аномалий нет поверхности: вкладка `ШТУРМ ПОВЕРХНОСТИ` скрыта.
        if (isAnomalyBattle) listOf(ReplayTab.ORBIT, ReplayTab.SUMMARY) else ReplayTab.entries
    }
    // Вкладка `СВОДКА` остаётся открытой по умолчанию при входе в отчёт боя.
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
    val duration = replay.durationMs.coerceAtLeast(1L)
    val progress = (playbackMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Закреплённая шапка: тип операции, цель и итог. Никаких `BATTLE_...` ID.
        VisorModalHeader(
            title = reportHeaderTitle(report),
            subtitle = "${report.operationKind.title} · ${outcome}",
            hudIcon = HudIcons.Target,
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
                ReplayTab.GROUND -> GroundPhaseTab(
                    report = report,
                    playbackMs = playbackMs,
                    progress = progress,
                    accent = accent,
                )
                ReplayTab.SUMMARY -> SummaryTab(report = report, outcome = outcome, accent = headlineColor)
            }
        }

        // Закреплённые контролы реплея: шкала фаз, пауза/пуск, скорость, выход.
        ReplayTransport(
            playbackMs = playbackMs,
            durationMs = duration,
            progress = progress,
            report = report,
            accent = accent,
            paused = paused,
            speed = speed,
            onSeekFraction = { fraction -> onSeek((duration * fraction).toLong()) },
            onPauseToggle = onPauseToggle,
            onSpeedChange = onSpeedChange,
            onSkip = onSkip,
        )
    }
}

/**
 * Шкала фаз боя + управление воспроизведением.
 *
 * Шкала кликабельна: тап по дорожке переводит реплей в эту точку таймлайна.
 */
@Composable
private fun ReplayTransport(
    playbackMs: Long,
    durationMs: Long,
    progress: Float,
    report: BattleReport,
    accent: Color,
    paused: Boolean,
    speed: Int,
    onSeekFraction: (Float) -> Unit,
    onPauseToggle: () -> Unit,
    onSpeedChange: (Int) -> Unit,
    onSkip: () -> Unit,
) {
    VisorPanelShell(
        accent = accent,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(
                "КОСМ. ${report.spaceRounds} Р. · НАЗЕМ. ${report.groundRounds} Р.",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
            VisorText(
                "${replayClock(playbackMs)} / ${replayClock(durationMs)}",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(18.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (size.width > 0) {
                            onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val cy = size.height / 2f
                drawLine(
                    VisorColors.BorderSubtle,
                    Offset(0f, cy),
                    Offset(w, cy),
                    2.dp.toPx(),
                )
                drawLine(
                    accent.copy(alpha = 0.90f),
                    Offset(0f, cy),
                    Offset(w * progress, cy),
                    2.dp.toPx(),
                )
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { tick ->
                    val x = (w * tick).coerceIn(0f, (w - 0.5f).coerceAtLeast(0f))
                    drawLine(
                        VisorColors.TextSecondary.copy(alpha = 0.55f),
                        Offset(x, cy - 4.dp.toPx()),
                        Offset(x, cy + 4.dp.toPx()),
                        1.dp.toPx(),
                    )
                }
                val head = w * progress
                drawCircle(accent, 4.dp.toPx(), Offset(head, cy))
                drawCircle(VisorColors.BgDeep, 2.dp.toPx(), Offset(head, cy))
            }
        }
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

// ---------------------------------------------------------------------------------------------
// ОРБИТА // ТАКТИЧЕСКИЙ 2D-РАДАР
// ---------------------------------------------------------------------------------------------

@Composable
private fun OrbitalPhaseTab(
    report: BattleReport,
    balance: ForceBalance,
    playbackMs: Long,
    accent: Color,
    attackerFaction: Faction,
) {
    val attackerShield = shieldAt(report, playbackMs, "attacker")
    val defenderShield = shieldAt(report, playbackMs, "defender")
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Живые полоски щитов и корпуса обеих сторон.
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MeterColumn(
                    label = "ЩИТ ${(attackerShield * 100).roundToInt()}%",
                    value = attackerShield,
                    color = VisorColors.AccentHighlight,
                    modifier = Modifier.weight(1f),
                )
                MeterColumn(
                    label = "ЩИТ ${(defenderShield * 100).roundToInt()}%",
                    value = defenderShield,
                    color = VisorColors.Warning,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MeterColumn(
                    label = "КОРПУС ${(balance.attackerHull * 100).roundToInt()}%",
                    value = balance.attackerHull,
                    color = VisorColors.AccentPrimary,
                    modifier = Modifier.weight(1f),
                )
                MeterColumn(
                    label = "КОРПУС ${(balance.defenderHull * 100).roundToInt()}%",
                    value = balance.defenderHull,
                    color = VisorColors.Warning,
                    modifier = Modifier.weight(1f),
                )
            }
            VisorText(
                "ПОТЕРИ: АТАКУЮЩИЙ ${balance.attackerLost} · ЗАЩИТНИК ${balance.defenderLost}" +
                    if (balance.attackerLost + balance.defenderLost == 0) " · БЕЗ ПОТЕРЬ" else "",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        }

        OrbitalRadar(
            report = report,
            playbackMs = playbackMs,
            accent = accent,
            attackerFaction = attackerFaction,
            balance = balance,
            modifier = Modifier.fillMaxWidth().heightIn(min = 172.dp),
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
private fun MeterColumn(
    label: String,
    value: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        VisorText(label, style = VisorType.micro, color = color)
        VisorProgressBar(fraction = value, fillColor = color, height = 4.dp)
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

/** Одна боевая единица на радаре: класс, всего единиц и отметки гибели. */
private data class RadarGlyph(
    val hull: ShipClass?,
    val total: Int,
    val destroyedMarks: List<Long?>,
) {
    fun aliveAt(playbackMs: Long): Int = destroyedMarks.count { it == null || it > playbackMs }
    fun justDestroyedAt(playbackMs: Long): Boolean = destroyedMarks.any {
        it != null && playbackMs - it in 0..DESTROY_TRAIL_MS
    }
    fun latestDestroyAt(playbackMs: Long): Long? = destroyedMarks
        .filterNotNull()
        .filter { it <= playbackMs }
        .maxOrNull()
}

/**
 * Двухфланговый тактический 2D-радар в стиле `StarlightVisorPalette`:
 * концентрические кольца, секторная сетка, эшелоны атакующего слева и
 * защитника справа с векторными силуэтами классов, трассеры, ракеты,
 * вспышки попаданий и затухание уничтоженных единиц по таймлайну.
 * Строго 2D Compose Canvas, без 3D-рендера боя и кокпитов.
 */
@Composable
private fun OrbitalRadar(
    report: BattleReport,
    playbackMs: Long,
    accent: Color,
    attackerFaction: Faction,
    balance: ForceBalance,
    modifier: Modifier = Modifier,
) {
    val attackerShips = mergedShips(report.survivingAttackerShips, report.attackerLosses.ships)
    val defenderShips = mergedShips(report.survivingDefenderShips, report.defenderLosses.ships)
    val defenderTurrets = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits
    val attackerGlyphs = remember(report, playbackMs / 120L) {
        radarGlyphs(attackerShips, 0, report.events, "attacker")
    }
    val defenderGlyphs = remember(report, playbackMs / 120L) {
        radarGlyphs(defenderShips, defenderTurrets, report.events, "defender")
    }
    val lanes = remember(report) {
        report.events.filterIsInstance<SquadManeuver>().map { it.squadId }.distinct().sorted()
    }
    // [V27-09] На последнем кадре (`0:06 / 0:06`) окно трассеров уже уезжало
    // вперёд последнего залпа, и линия между эшелонами рисовалась пустой.
    // Якорь окна не выходит за последнее событие боя: финальный обмен выстрелами
    // остаётся видимым до конца воспроизведения.
    val lastEventMs = remember(report) { report.events.maxOfOrNull { it.timestampMs } ?: 0L }
    val trailAnchorMs = if (lastEventMs > 0L && playbackMs > lastEventMs + RADAR_TRAIL_MS) {
        lastEventMs
    } else {
        playbackMs
    }
    val shots = report.events.filterIsInstance<WeaponFire>()
        .filter { it.timestampMs <= trailAnchorMs && it.timestampMs >= trailAnchorMs - RADAR_TRAIL_MS }
    val impacts = report.events.filterIsInstance<ShieldImpact>()
        .filter { it.timestampMs <= trailAnchorMs && it.timestampMs >= trailAnchorMs - IMPACT_TRAIL_MS }

    fun laneOf(squadId: String): Int {
        val found = lanes.indexOf(squadId)
        return if (found >= 0) found % 5 else (squadId.hashCode() and 0x7FFFFFFF) % 5
    }

    Box(
        modifier
            .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
            .padding(4.dp),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topBand = 13.dp.toPx()
            val bottomBand = 13.dp.toPx()
            val fieldTop = topBand
            val fieldBottom = (h - bottomBand).coerceAtLeast(fieldTop + 1.dp.toPx())
            val fieldH = fieldBottom - fieldTop
            val cx = w * 0.5f
            val cy = fieldTop + fieldH * 0.5f
            val radarR = (fieldH * 0.46f).coerceAtMost(w * 0.24f).coerceAtLeast(12.dp.toPx())

            // Секторная сетка 30°: тонкие спицы от центра.
            repeat(12) { index ->
                val angle = (Math.PI * index / 6.0).toFloat()
                drawLine(
                    VisorColors.BorderSubtle.copy(alpha = 0.30f),
                    Offset(cx, cy),
                    Offset(cx + cos(angle) * radarR, cy + sin(angle) * radarR),
                    0.6.dp.toPx(),
                )
            }
            // Концентрические тактические кольца.
            for (ring in 1..3) {
                val radius = radarR * ring / 3f
                drawCircle(
                    color = if (ring == 3) accent.copy(alpha = 0.34f)
                    else VisorColors.BorderSubtle.copy(alpha = 0.55f),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = if (ring == 3) 1.1.dp.toPx() else 0.8.dp.toPx(),
                        pathEffect = if (ring == 2) {
                            PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx()))
                        } else null,
                    ),
                )
            }
            // Центральный сектор и линия противостояния.
            drawLine(
                VisorColors.AccentHighlight.copy(alpha = 0.20f),
                Offset(cx - radarR, cy),
                Offset(cx + radarR, cy),
                0.8.dp.toPx(),
            )
            drawCircle(accent.copy(alpha = 0.55f), 2.dp.toPx(), Offset(cx, cy))

            // Фланговые колонны эшелонов.
            val attackerX = w * 0.155f
            val defenderX = w * 0.845f
            drawLine(
                VisorColors.AccentPrimary.copy(alpha = 0.42f),
                Offset(attackerX, fieldTop + fieldH * 0.08f),
                Offset(attackerX, fieldTop + fieldH * 0.92f),
                1.dp.toPx(),
            )
            drawLine(
                VisorColors.Warning.copy(alpha = 0.42f),
                Offset(defenderX, fieldTop + fieldH * 0.08f),
                Offset(defenderX, fieldTop + fieldH * 0.92f),
                1.dp.toPx(),
            )
            // [V27-09] Базовая ось противостояния между эшелонами: даже когда
            // в окне нет трассеров, поле не выглядит пустым.
            drawLine(
                VisorColors.TextDim.copy(alpha = 0.20f),
                Offset(attackerX, cy),
                Offset(defenderX, cy),
                0.8.dp.toPx(),
            )

            fun glyphY(index: Int, count: Int): Float = if (count <= 1) {
                fieldTop + fieldH * 0.5f
            } else {
                fieldTop + fieldH * (0.18f + 0.64f * index / (count - 1).toFloat())
            }

            // Эшелон атакующего: векторные силуэты классов.
            attackerGlyphs.forEachIndexed { index, glyph ->
                val center = Offset(attackerX, glyphY(index, attackerGlyphs.size))
                val alive = glyph.aliveAt(playbackMs)
                val alpha = if (glyph.total <= 0) 0f
                else 0.26f + 0.74f * (alive.toFloat() / glyph.total.toFloat())
                drawRadarGlyph(glyph.hull, center, facing = 1f, color = VisorColors.AccentPrimary, alpha = alpha)
                if (glyph.justDestroyedAt(playbackMs)) {
                    val ageMillis = playbackMs - (glyph.latestDestroyAt(playbackMs) ?: playbackMs)
                    drawDestroyFlare(center, ageMillis)
                }
            }

            // Эшелон защитника: силуэты классов и турели ПВО.
            defenderGlyphs.forEachIndexed { index, glyph ->
                val center = Offset(defenderX, glyphY(index, defenderGlyphs.size))
                val alive = glyph.aliveAt(playbackMs)
                val alpha = if (glyph.total <= 0) 0f
                else 0.26f + 0.74f * (alive.toFloat() / glyph.total.toFloat())
                drawRadarGlyph(glyph.hull, center, facing = -1f, color = VisorColors.Warning, alpha = alpha)
                if (glyph.justDestroyedAt(playbackMs)) {
                    val ageMillis = playbackMs - (glyph.latestDestroyAt(playbackMs) ?: playbackMs)
                    drawDestroyFlare(center, ageMillis)
                }
            }

            // Трассеры и ракеты по шагам таймлайна.
            shots.forEach { shot ->
                val fromAttacker = shot.attackerSquadId.contains("attacker", ignoreCase = true)
                val startX = if (fromAttacker) attackerX + 14.dp.toPx() else defenderX - 14.dp.toPx()
                val endX = if (fromAttacker) defenderX - 14.dp.toPx() else attackerX + 14.dp.toPx()
                val start = Offset(startX, fieldTop + fieldH * (0.18f + 0.16f * laneOf(shot.attackerSquadId)))
                val end = Offset(endX, fieldTop + fieldH * (0.18f + 0.16f * laneOf(shot.targetSquadId)))
                val age = ((trailAnchorMs - shot.timestampMs).toFloat() / RADAR_TRAIL_MS).coerceIn(0f, 1f)
                val tracer = if (fromAttacker) VisorColors.AccentPrimary else VisorColors.Warning
                val strength = (1f - age) * 0.85f + 0.15f
                if (shot.weaponStyle == WeaponStyle.MISSILE) {
                    drawLine(
                        tracer.copy(alpha = 0.32f * strength),
                        start,
                        end,
                        1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(5.dp.toPx(), 5.dp.toPx()),
                        ),
                    )
                    val travel = age.coerceIn(0f, 1f)
                    val missile = Offset(
                        start.x + (end.x - start.x) * travel,
                        start.y + (end.y - start.y) * travel,
                    )
                    drawCircle(VisorColors.Danger.copy(alpha = strength), 2.2.dp.toPx(), missile)
                } else {
                    drawLine(tracer.copy(alpha = 0.18f * strength), start, end, 3.4.dp.toPx())
                    drawLine(tracer.copy(alpha = 0.92f * strength), start, end, 1.2.dp.toPx())
                }
            }

            // Вспышки попаданий: кольцо и гексагон в точке удара.
            impacts.forEach { impact ->
                val targetIsDefender = impact.targetSquadId.contains("defender", ignoreCase = true)
                val hitX = if (targetIsDefender) defenderX - 14.dp.toPx() else attackerX + 14.dp.toPx()
                val hitY = fieldTop + fieldH * (0.18f + 0.16f * laneOf(impact.targetSquadId))
                val age = ((trailAnchorMs - impact.timestampMs).toFloat() / IMPACT_TRAIL_MS).coerceIn(0f, 1f)
                val fade = 1f - age
                val intensity = impact.hitIntensity.toFloat().coerceIn(0.2f, 1f)
                drawCircle(
                    color = VisorColors.AccentHighlight.copy(alpha = 0.70f * fade),
                    radius = 7.dp.toPx() + 12.dp.toPx() * age,
                    center = Offset(hitX, hitY),
                    style = Stroke(1.6.dp.toPx()),
                )
                val hexRadius = 5.dp.toPx() * (0.7f + 0.6f * intensity)
                val hex = Path()
                for (corner in 0 until 6) {
                    val angle = (Math.PI / 3.0 * corner - Math.PI / 6.0).toFloat()
                    val px = hitX + cos(angle) * hexRadius
                    val py = hitY + sin(angle) * hexRadius
                    if (corner == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                }
                hex.close()
                drawPath(
                    hex,
                    VisorColors.Danger.copy(alpha = 0.75f * fade),
                    style = Stroke(1.dp.toPx()),
                )
            }
        }

        // Подписи сторон поверх радара, без сырых ID.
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

/** Расширяющееся кольцо затухания уничтоженной единицы. */
private fun DrawScope.drawDestroyFlare(center: Offset, ageMillis: Long) {
    val age = (ageMillis.toFloat() / DESTROY_TRAIL_MS.toFloat()).coerceIn(0f, 1f)
    drawCircle(
        color = VisorColors.Danger.copy(alpha = 0.85f * (1f - age)),
        radius = 5.dp.toPx() + 13.dp.toPx() * age,
        center = center,
        style = Stroke(1.8.dp.toPx()),
    )
    drawCircle(
        color = VisorColors.Warning.copy(alpha = 0.55f * (1f - age)),
        radius = 2.5.dp.toPx() + 5.dp.toPx() * age,
        center = center,
    )
}

/** Векторные силуэты классов: носитель, истребитель, перехватчик, бомбардировщик, ПВО. */
private fun DrawScope.drawRadarGlyph(
    hull: ShipClass?,
    center: Offset,
    facing: Float,
    color: Color,
    alpha: Float,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.01f) return
    val c = color.copy(alpha = a)
    val x = center.x
    val y = center.y
    val stroke = 1.3.dp.toPx()
    when (hull) {
        ShipClass.CARRIER -> {
            val length = 14.dp.toPx()
            val half = 5.5.dp.toPx()
            val path = Path().apply {
                moveTo(x - length * facing, y - half)
                lineTo(x + length * 0.55f * facing, y - half * 0.6f)
                lineTo(x + length * facing, y)
                lineTo(x + length * 0.55f * facing, y + half * 0.6f)
                lineTo(x - length * facing, y + half)
                close()
            }
            drawPath(path, c, style = Stroke(stroke))
            // Палуба и ангарные линии.
            drawLine(
                c.copy(alpha = a * 0.65f),
                Offset(x - length * 0.7f * facing, y - half * 0.35f),
                Offset(x + length * 0.7f * facing, y - half * 0.35f),
                0.9.dp.toPx(),
            )
            drawLine(
                c.copy(alpha = a * 0.65f),
                Offset(x - length * 0.7f * facing, y + half * 0.35f),
                Offset(x + length * 0.7f * facing, y + half * 0.35f),
                0.9.dp.toPx(),
            )
            drawCircle(c, 1.5.dp.toPx(), Offset(x - length * 0.15f * facing, y))
        }
        ShipClass.FIGHTER -> {
            val length = 11.dp.toPx()
            val half = 5.dp.toPx()
            val path = Path().apply {
                moveTo(x + length * facing, y)
                lineTo(x - length * 0.8f * facing, y - half)
                lineTo(x - length * 0.35f * facing, y)
                lineTo(x - length * 0.8f * facing, y + half)
                close()
            }
            drawPath(path, c, style = Stroke(stroke))
        }
        ShipClass.INTERCEPTOR -> {
            val length = 12.dp.toPx()
            val half = 3.6.dp.toPx()
            val path = Path().apply {
                moveTo(x + length * facing, y)
                lineTo(x - length * 0.7f * facing, y - half)
                lineTo(x - length * facing, y)
                lineTo(x - length * 0.7f * facing, y + half)
                close()
            }
            drawPath(path, c, style = Stroke(stroke))
            drawLine(
                c.copy(alpha = a * 0.7f),
                Offset(x - length * 0.6f * facing, y),
                Offset(x + length * 0.6f * facing, y),
                0.9.dp.toPx(),
            )
        }
        ShipClass.BOMBER -> {
            val length = 9.dp.toPx()
            val half = 4.6.dp.toPx()
            val path = Path().apply {
                moveTo(x + length * facing, y - half * 0.5f)
                lineTo(x + length * 0.4f * facing, y - half)
                lineTo(x - length * facing, y - half)
                lineTo(x - length * facing, y + half)
                lineTo(x + length * 0.4f * facing, y + half)
                lineTo(x + length * facing, y + half * 0.5f)
                close()
            }
            drawPath(path, c, style = Stroke(stroke))
            // Два двигателя в корме.
            drawCircle(c.copy(alpha = a * 0.8f), 1.5.dp.toPx(), Offset(x - length * 0.75f * facing, y - half * 0.45f))
            drawCircle(c.copy(alpha = a * 0.8f), 1.5.dp.toPx(), Offset(x - length * 0.75f * facing, y + half * 0.45f))
        }
        ShipClass.CARGO -> {
            val length = 8.dp.toPx()
            val half = 3.6.dp.toPx()
            val left = if (facing >= 0f) x - length else x - length
            drawRect(
                color = c,
                topLeft = Offset(left, y - half),
                size = Size(length * 2f, half * 2f),
                style = Stroke(stroke),
            )
        }
        null -> {
            // Турель ПВО: основание, стволы и захват цели.
            drawCircle(c, 4.6.dp.toPx(), center, style = Stroke(stroke))
            drawCircle(c.copy(alpha = a * 0.55f), 1.6.dp.toPx(), center)
            drawLine(
                c,
                Offset(x - 1.8.dp.toPx() * facing, y),
                Offset(x + 7.dp.toPx() * facing, y - 2.6.dp.toPx()),
                1.2.dp.toPx(),
            )
            drawLine(
                c,
                Offset(x - 1.8.dp.toPx() * facing, y),
                Offset(x + 7.dp.toPx() * facing, y + 2.6.dp.toPx()),
                1.2.dp.toPx(),
            )
            drawArc(
                color = c.copy(alpha = a * 0.45f),
                startAngle = if (facing > 0f) 120f else 300f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(x - 8.dp.toPx(), y - 8.dp.toPx()),
                size = Size(16.dp.toPx(), 16.dp.toPx()),
                style = Stroke(0.9.dp.toPx()),
            )
        }
    }
}

/** Раскладка единиц стороны по классам с отметками гибели из таймлайна. */
private fun radarGlyphs(
    ships: Map<ShipType, Int>,
    turrets: Int,
    events: List<BattleVisualEvent>,
    sideToken: String,
): List<RadarGlyph> {
    val perClass = linkedMapOf<ShipClass, Int>()
    ships.entries.sortedBy { it.key.id }.forEach { (ship, count) ->
        if (count > 0) perClass[ship.hull] = (perClass[ship.hull] ?: 0) + count
    }
    val ordered = mutableListOf<Pair<ShipClass?, Int>>()
    perClass.entries.sortedBy { it.key.ordinal }.forEach { ordered += it.key to it.value }
    if (turrets > 0) ordered += null to turrets
    if (ordered.isEmpty()) return emptyList()

    val marks = ordered.map { (_, count) -> MutableList<Long?>(count.coerceAtLeast(0)) { null } }
    val totalUnits = marks.sumOf { it.size }
    var cursor = 0
    events.filterIsInstance<UnitDestroyed>()
        .filter { it.squadId.contains(sideToken, ignoreCase = true) }
        .sortedBy { it.timestampMs }
        .forEach { event ->
            repeat(event.unitsLost.coerceAtLeast(0)) {
                if (cursor < totalUnits) {
                    var index = cursor
                    for (group in marks) {
                        if (index < group.size) {
                            group[index] = event.timestampMs
                            break
                        }
                        index -= group.size
                    }
                }
                cursor++
            }
        }
    return ordered.mapIndexed { index, (hull, count) ->
        RadarGlyph(hull = hull, total = count.coerceAtLeast(0), destroyedMarks = marks[index])
    }
}

/** Остаток щита стороны на момент [playbackMs] из последнего попадания. */
private fun shieldAt(report: BattleReport, playbackMs: Long, sideToken: String): Float {
    val impact = report.events.filterIsInstance<ShieldImpact>()
        .filter { it.timestampMs <= playbackMs && it.targetSquadId.contains(sideToken, ignoreCase = true) }
        .maxByOrNull { it.timestampMs }
    return (impact?.remainingShieldRatio ?: 1.0).toFloat().coerceIn(0f, 1f)
}

// ---------------------------------------------------------------------------------------------
// ШТУРМ ПОВЕРХНОСТИ // СКАН СЕКТОРА
// ---------------------------------------------------------------------------------------------

@Composable
private fun GroundPhaseTab(
    report: BattleReport,
    playbackMs: Long,
    progress: Float,
    accent: Color,
) {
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

        GroundAssaultScan(
            report = report,
            playbackMs = playbackMs,
            progress = progress,
            accent = accent,
            modifier = Modifier.fillMaxWidth().heightIn(min = 168.dp),
        )

        // Легенда секторов: реальные постройки и статус каждого узла.
        sectors.chunked(2).forEach { rowSectors ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowSectors.forEach { sector ->
                    SectorLegendChip(sector = sector, modifier = Modifier.weight(1f))
                }
                if (rowSectors.size == 1) Spacer(Modifier.weight(1f))
            }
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
private fun SectorLegendChip(sector: GroundSectorReport, modifier: Modifier = Modifier) {
    val condition = sectorCondition(sector)
    val color = sectorConditionColor(condition)
    VisorPanelShell(accent = color, modifier = modifier, contentPadding = PaddingValues(6.dp)) {
        VisorText(sector.sector.displayName, style = VisorType.micro, color = VisorColors.TextPrimary, maxLines = 1)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorBadge(text = condition.label, color = color)
            VisorText(
                "УРОН ${sector.damagePercent}%",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Тактический скан сектора поверхности планеты.
 *
 * Сетка 2×2 построена по реальным секторам `GroundAssault` из отчёта боя:
 * зоны высадки, маркеры отрядов десанта/мехов/техники, вспышки штурма и
 * цветовой статус каждого сектора. Строго 2D Compose Canvas.
 */
@Composable
private fun GroundAssaultScan(
    report: BattleReport,
    playbackMs: Long,
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val sectors = report.groundSectors
    val sectorByIndex = remember(report) {
        sectors.associateBy { it.sector.ordinal }
    }
    val squadKinds = remember(report) {
        (report.survivingAttackerTroops.keys + report.attackerLosses.troops.keys)
            .distinct()
            .sortedBy { it.ordinal }
    }
    val landingProgress = progress.coerceIn(0f, 1f)

    Box(
        modifier
            .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(3.dp))
            .padding(4.dp),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val topBand = 13.dp.toPx()
            val bottomBand = 13.dp.toPx()
            val fieldTop = topBand
            val fieldBottom = (h - bottomBand).coerceAtLeast(fieldTop + 1.dp.toPx())
            val fieldH = fieldBottom - fieldTop
            // Полоса зоны высадки слева.
            val landingX = w * 0.075f
            val mapLeft = w * 0.17f
            val mapRight = w * 0.985f
            val gap = 5.dp.toPx()
            val cellW = ((mapRight - mapLeft) - gap) / 2f
            val cellH = (fieldH - gap) / 2f

            // Сканирующие линии поверхности.
            var scanY = fieldTop
            while (scanY < fieldBottom) {
                drawLine(
                    VisorColors.BorderSubtle.copy(alpha = 0.16f),
                    Offset(mapLeft, scanY),
                    Offset(mapRight, scanY),
                    0.5.dp.toPx(),
                )
                scanY += 10.dp.toPx()
            }
            // Зона высадки: пунктирный коридор и три метки.
            drawLine(
                VisorColors.AccentPrimary.copy(alpha = 0.35f),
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
                drawPath(marker, VisorColors.AccentHighlight.copy(alpha = 0.75f))
            }

            fun cellCenter(index: Int): Offset {
                val col = index % 2
                val row = index / 2
                return Offset(
                    mapLeft + col * (cellW + gap) + cellW / 2f,
                    fieldTop + row * (cellH + gap) + cellH / 2f,
                )
            }

            // Четыре сектора построек.
            GroundSectorId.entries.forEach { sectorId ->
                val index = sectorId.ordinal
                val col = index % 2
                val row = index / 2
                val left = mapLeft + col * (cellW + gap)
                val top = fieldTop + row * (cellH + gap)
                val reportForSector = sectorByIndex[index]
                val condition = reportForSector?.let { sectorCondition(it) } ?: SectorCondition.INTACT
                val color = if (reportForSector == null) VisorColors.BorderSubtle
                else sectorConditionColor(condition)
                val observed = reportForSector != null
                drawRect(
                    color = color.copy(alpha = if (observed) 0.12f else 0.04f),
                    topLeft = Offset(left, top),
                    size = Size(cellW, cellH),
                )
                drawRect(
                    color = color.copy(alpha = if (observed) 0.72f else 0.30f),
                    topLeft = Offset(left, top),
                    size = Size(cellW, cellH),
                    style = Stroke(1.dp.toPx()),
                )
                // Уголки-засечки сектора.
                val tick = 5.dp.toPx()
                val tickColor = color.copy(alpha = 0.95f)
                drawLine(tickColor, Offset(left, top), Offset(left + tick, top), 1.6.dp.toPx())
                drawLine(tickColor, Offset(left, top), Offset(left, top + tick), 1.6.dp.toPx())
                drawLine(tickColor, Offset(left + cellW, top + cellH), Offset(left + cellW - tick, top + cellH), 1.6.dp.toPx())
                drawLine(tickColor, Offset(left + cellW, top + cellH), Offset(left + cellW, top + cellH - tick), 1.6.dp.toPx())
                // Штриховка повреждённого/разрушенного сектора.
                if (observed && condition != SectorCondition.INTACT) {
                    var hatch = left + 4.dp.toPx()
                    while (hatch < left + cellW - 2.dp.toPx()) {
                        drawLine(
                            color.copy(alpha = 0.20f),
                            Offset(hatch, top + cellH - 2.dp.toPx()),
                            Offset(hatch + 6.dp.toPx(), top + 2.dp.toPx()),
                            0.7.dp.toPx(),
                        )
                        hatch += 9.dp.toPx()
                    }
                }
                // Пульс штурма в секторе.
                if (observed && condition != SectorCondition.INTACT) {
                    val pulse = ((playbackMs % 900L).toFloat() / 900f).coerceIn(0f, 1f)
                    drawCircle(
                        color = color.copy(alpha = 0.55f * (1f - pulse)),
                        radius = 8.dp.toPx() + 16.dp.toPx() * pulse,
                        center = cellCenter(index),
                        style = Stroke(1.4.dp.toPx()),
                    )
                }
            }

            // Маркеры отрядов десанта/мехов/техники: высадка -> сектор.
            val targets = if (sectors.isEmpty()) emptyList() else sectors
            squadKinds.forEachIndexed { index, troop ->
                val start = Offset(landingX + 6.dp.toPx(), fieldTop + fieldH * (0.22f + 0.28f * (index % 3)))
                val targetIndex = if (targets.isEmpty()) index % 4
                else targets[index % targets.size].sector.ordinal
                val end = cellCenter(targetIndex)
                val startAt = 0.08f + 0.10f * index
                val travel = ((landingProgress - startAt) / 0.55f).coerceIn(0f, 1f)
                val eased = travel * travel * (3f - 2f * travel)
                val position = Offset(
                    start.x + (end.x - start.x) * eased,
                    start.y + (end.y - start.y) * eased,
                )
                drawLine(
                    VisorColors.AccentHighlight.copy(alpha = 0.22f),
                    start,
                    position,
                    1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
                )
                val markerColor = when (troop) {
                    TroopType.INFANTRY -> VisorColors.AccentPrimary
                    TroopType.MECH -> VisorColors.AccentHighlight
                    TroopType.SIEGE_TANK -> VisorColors.Warning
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
        }

        Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 4.dp)) {
            VisorText("ЗОНЫ ВЫСАДКИ", style = VisorType.micro, color = VisorColors.AccentHighlight)
            Spacer(Modifier.weight(1f))
            VisorText("СКАН СЕКТОРА ПОВЕРХНОСТИ", style = VisorType.micro, color = accent)
        }
        Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 4.dp)) {
            VisorText(
                "УЦЕЛЕЛ · ПОВРЕЖДЁН · РАЗРУШЕН",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
            Spacer(Modifier.weight(1f))
            VisorText(
                "ОТРЯДОВ ${squadKinds.size}",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun SectorCard(sector: GroundSectorReport, accent: Color) {
    val condition = sectorCondition(sector)
    val statusColor = sectorConditionColor(condition)
    VisorPanelShell(accent = statusColor, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(sector.sector.displayName, style = VisorType.label, color = VisorColors.TextPrimary)
            VisorBadge(text = condition.label, color = statusColor)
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
            fillColor = when (condition) {
                SectorCondition.DESTROYED -> VisorColors.Danger
                SectorCondition.DAMAGED -> VisorColors.Warning
                SectorCondition.INTACT -> VisorColors.Gas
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

private fun sectorCondition(sector: GroundSectorReport): SectorCondition = when {
    sector.status == GroundSectorStatus.CAPTURED || sector.damagePercent >= 30 -> SectorCondition.DESTROYED
    sector.status == GroundSectorStatus.BREACHED || sector.damagePercent > 0 -> SectorCondition.DAMAGED
    else -> SectorCondition.INTACT
}

private fun sectorConditionColor(condition: SectorCondition): Color = when (condition) {
    SectorCondition.INTACT -> VisorColors.Gas
    SectorCondition.DAMAGED -> VisorColors.Warning
    SectorCondition.DESTROYED -> VisorColors.Danger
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
                onSeek = { target ->
                    playbackMs = target.coerceIn(0L, duration)
                    if (playbackMs < duration) paused = false
                },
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
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        VisorPanel(
            accent = headlineColor,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .widthIn(max = spec.modalMaxWidth.coerceAtMost(560.dp))
                .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(240.dp)),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VisorModalHeader(
                    title = reportHeaderTitle(report),
                    subtitle = "${report.operationKind.title} · $outcome",
                    hudIcon = HudIcons.Target,
                    onClose = onDismiss,
                    accent = headlineColor,
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .scrollEdgeFade()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 12.dp),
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
                        // [V43] Тёмное стекло Visor вместо сплошной яркой заливки.
                        VisorGlassButton(
                            label = "СХЕМА БОЯ",
                            onClick = onWatchReplay,
                            accent = accent,
                            modifier = Modifier.weight(1f).heightIn(min = 32.dp),
                        )
                    }
                    VisorSecondaryButton(
                        label = "ЗАКРЫТЬ",
                        onClick = onDismiss,
                        accent = VisorColors.TextSecondary,
                        modifier = Modifier.weight(1f).heightIn(min = 32.dp),
                    )
                }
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

/** Часы реплея `м:сс` без сырых значений таймлайна. */
private fun replayClock(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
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
    ShipClass.CARRIER -> "Носитель"
    ShipClass.INTERCEPTOR -> "Перехватчик"
    ShipClass.FIGHTER -> "Истребитель"
    ShipClass.BOMBER -> "Бомбардировщик"
    ShipClass.CARGO -> "Транспорт"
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
        ships = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2),
        troops = mapOf(TroopType.INFANTRY to 4),
    ),
    defenderLosses = BattleLosses(
        ships = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 3),
        orbitalDefenseUnits = 1,
    ),
    lootedResources = Resources(metal = 1200.0, gas = 400.0, crystals = 90.0),
    cosmeticLoadouts = BattleCosmetics(),
    events = emptyList(),
    spaceRounds = 4,
    groundRounds = 3,
    survivingAttackerShips = mapOf(
        ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
        ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 5,
        ShipType(ShipClass.BOMBER, ShipTier.MK1) to 2,
    ),
    survivingAttackerTroops = mapOf(TroopType.INFANTRY to 12, TroopType.MECH to 3),
    survivingDefenderShips = emptyMap(),
    survivingDefenderTroops = mapOf(TroopType.INFANTRY to 3),
    targetName = "Колония Веспера",
    operationKind = BattleOperationKind.COLONY_ASSAULT,
    groundSectors = GroundSectorId.entries.mapIndexed { index, sector ->
        GroundSectorReport(
            sector = sector,
            status = when (index) {
                0 -> GroundSectorStatus.CAPTURED
                1 -> GroundSectorStatus.BREACHED
                else -> GroundSectorStatus.HELD
            },
            buildings = sector.buildingTypes.take(2).map { it.displayName },
            damagePercent = if (index == 0) 34 else if (index == 1) 12 else 0,
        )
    },
    buildingDamage = GroundSectorId.entries.take(2).mapIndexed { index, sector ->
        BuildingDamageReport(
            slotId = index,
            buildingName = sector.buildingTypes.first().displayName,
            damagePercent = if (index == 0) 34 else 12,
            integrityPercent = if (index == 0) 66 else 88,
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
