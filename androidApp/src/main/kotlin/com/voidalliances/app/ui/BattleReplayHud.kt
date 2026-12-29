package com.voidalliances.app.ui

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
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.combat.BattleCosmetics
import com.voidalliances.core.combat.BattleLosses
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattlePhase
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.combat.BattleVisualEvent
import com.voidalliances.core.combat.BuildingDamageReport
import com.voidalliances.core.combat.GroundProgress
import com.voidalliances.core.combat.GroundSectorId
import com.voidalliances.core.combat.GroundSectorReport
import com.voidalliances.core.combat.GroundSectorStatus
import com.voidalliances.core.combat.PhaseTransition
import com.voidalliances.core.combat.ShieldImpact
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.combat.WeaponFire
import com.voidalliances.core.combat.WeaponStyle
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * [V62e-4b] Текст судьбы флагмана без дубля «ФЛАГМАН ФЛАГМАН».
 * Имя по умолчанию — «ФЛАГМАН», а ядро уже добавляет префикс «Флагман»,
 * поэтому сводка боя схлопывает повторный префикс в один.
 */
private fun formattedFlagshipFate(raw: String): String {
    val upper = raw.uppercase(Locale.US)
    if (!upper.startsWith("ФЛАГМАН ")) return upper
    var rest = upper.removePrefix("ФЛАГМАН ").trimStart()
    while (rest.startsWith("ФЛАГМАН ") || rest.startsWith("ФЛАГМАН(")) {
        rest = rest.removePrefix("ФЛАГМАН").trimStart()
    }
    return if (rest.isBlank()) "ФЛАГМАН" else "ФЛАГМАН $rest"
}

/** Вкладки тактического экрана: чистый отчёт и 2D-голографическая запись. */
private enum class ReplayTab(val title: String) {
    REPORT("ОТЧЁТ"),
    RECORD("ЗАПИСЬ")
}

/** Окно, в котором держим трассеры/ракеты на тактической голограмме, мс. */
private const val RADAR_TRAIL_MS = 2_200L

/** Окно вспышек попаданий по щиту/корпусу, мс. */
private const val IMPACT_TRAIL_MS = 900L

/** Окно затухания уничтоженной единицы, мс. */
private const val DESTROY_TRAIL_MS = 700L

/** [V62e-8] Минимальная живая длительность 2D-реплея на скорости 1x (~4.8 сек). */
private const val MIN_VISUAL_REPLAY_MS = 4_800L

/** Глубокий тёмно-синий тактический фон голограммы. */
private val HoloBgTop = Color(0xFF082036)
private val HoloBgMid = Color(0xFF051524)
private val HoloBgDeep = Color(0xFF020811)

/** Янтарно-алый цвет защищающейся стороны. */
private val HoloDefender = Color(0xFFF59E0B)
private val HoloDefenderAlert = Color(0xFFEF4444)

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
    onStepSeek: ((Long) -> Unit)? = null,
    onRecordTabActiveChange: (Boolean) -> Unit = {},
) {
    val report = replay.report
    val tabs = ReplayTab.entries
    // Вкладка `ОТЧЁТ` открывается первой: чистая сводка без плеера.
    var selectedTab by remember(report.battleId) { mutableStateOf(ReplayTab.REPORT) }
    LaunchedEffect(selectedTab) {
        onRecordTabActiveChange(selectedTab == ReplayTab.RECORD)
    }
    val tabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val rawDuration = replay.durationMs.coerceAtLeast(1L)
    val duration = maxOf(rawDuration, MIN_VISUAL_REPLAY_MS)
    val effectivePlaybackMs = if (duration > rawDuration) {
        ((playbackMs.toDouble() / duration.toDouble()) * rawDuration.toDouble()).toLong().coerceIn(0L, rawDuration)
    } else {
        playbackMs
    }
    val balance = remember(replay, effectivePlaybackMs / 120L) { forceBalanceAt(report, effectivePlaybackMs) }
    val outcome = outcomeLabel(report, localPlayerId)
    val headlineColor = if (outcome == "ПОРАЖЕНИЕ") VisorColors.Danger else accent
    val progress = (playbackMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val groundStartMs = remember(report) { groundAssaultStartMs(report) }
    val visualGroundStartMs = remember(groundStartMs, rawDuration, duration) {
        groundStartMs?.let {
            ((it.toDouble() / rawDuration.toDouble()) * duration.toDouble()).toLong().coerceIn(0L, duration)
        }
    }
    val visualOrbitalDurationMs = (visualGroundStartMs ?: duration).coerceAtLeast(MIN_VISUAL_REPLAY_MS)
    val units = remember(report, groundStartMs) { buildHoloUnits(report, groundStartMs) }
    val formation = remember(report, visualOrbitalDurationMs) {
        buildHoloFormation(report, visualOrbitalDurationMs)
    }
    val volleys = remember(report, formation, visualOrbitalDurationMs) {
        buildHoloVolleys(report, formation, visualOrbitalDurationMs)
    }
    val destroyedAt = remember(report) {
        report.events.filterIsInstance<UnitDestroyed>()
            .groupBy { it.squadId }
            .mapValues { (_, events) -> events.minOf { it.timestampMs } }
    }
    val totalRounds = (report.spaceRounds + report.groundRounds).coerceAtLeast(1)
    val roundStartsMs = remember(report, rawDuration, duration, groundStartMs) {
        buildRoundStartTimestampsMs(
            report = report,
            rawDurationMs = rawDuration,
            visualDurationMs = duration,
            groundStartRawMs = groundStartMs,
        )
    }
    val currentRound = (roundStartsMs.indexOfLast { it <= playbackMs + 10L } + 1)
        .coerceIn(1, totalRounds)
    val stepSeek = onStepSeek ?: onSeek

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Закреплённая шапка: тип операции, цель и итог. Никаких `BATTLE_...` ID.
        VisorModalHeader(
            title = report.operationKind.title,
            subtitle = reportHeaderSubtitle(report, outcome),
            hudIcon = HudIcons.Target,
            onClose = onSkip,
            accent = headlineColor,
        )

        // Закреплённая полоса вкладок `ОТЧЁТ` / `ЗАПИСЬ` — вне прокручиваемого контента.
        VisorTabStrip(
            tabs = tabs.map { it.title to null },
            selectedIndex = tabIndex,
            accent = accent,
            onSelect = { idx -> selectedTab = tabs[idx.coerceIn(0, tabs.lastIndex)] },
            height = 24.dp,
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                ReplayTab.REPORT -> ReportTab(
                    report = report,
                    outcome = outcome,
                    accent = headlineColor,
                    attackerFaction = attackerFaction,
                )
                ReplayTab.RECORD -> RecordTab(
                    report = report,
                    playbackMs = effectivePlaybackMs,
                    visualPlaybackMs = playbackMs,
                    visualOrbitalDurationMs = visualOrbitalDurationMs,
                    accent = accent,
                    attackerFaction = attackerFaction,
                    balance = balance,
                    groundStartMs = groundStartMs,
                    units = units,
                    formation = formation,
                    volleys = volleys,
                    destroyedAt = destroyedAt,
                )
            }
        }

        // Панель воспроизведения строго на вкладке `ЗАПИСЬ`.
        if (selectedTab == ReplayTab.RECORD) {
            ReplayTransport(
                playbackMs = playbackMs,
                durationMs = duration,
                progress = progress,
                report = report,
                groundStartMs = groundStartMs,
                currentRound = currentRound,
                totalRounds = totalRounds,
                accent = accent,
                paused = paused,
                speed = speed,
                onSeekFraction = { fraction -> onSeek((duration * fraction).toLong()) },
                onFirstRound = { stepSeek(roundStartsMs.firstOrNull() ?: 0L) },
                onPrevRound = {
                    val prevIdx = roundStartsMs.indexOfLast { it < playbackMs - 50L }
                    stepSeek(if (prevIdx >= 0) roundStartsMs[prevIdx] else 0L)
                },
                onNextRound = {
                    val nextIdx = roundStartsMs.indexOfFirst { it > playbackMs + 50L }
                    stepSeek(if (nextIdx >= 0) roundStartsMs[nextIdx] else duration)
                },
                onLastRound = { stepSeek(duration) },
                onPauseToggle = onPauseToggle,
                onSpeedChange = onSpeedChange,
                onShowReport = { selectedTab = ReplayTab.REPORT },
            )
        }
    }
}

/**
 * Компактная панель управления реплеем Visor HUD v2.2.
 *
 * Только для вкладки `ЗАПИСЬ`: Play/Pause, скраббер с меткой перехода к
 * наземной фазе, скорость `1x / 2x / 4x` и возврат к отчёту.
 */
@Composable
private fun ReplayTransport(
    playbackMs: Long,
    durationMs: Long,
    progress: Float,
    report: BattleReport,
    groundStartMs: Long?,
    currentRound: Int,
    totalRounds: Int,
    accent: Color,
    paused: Boolean,
    speed: Int,
    onSeekFraction: (Float) -> Unit,
    onFirstRound: () -> Unit,
    onPrevRound: () -> Unit,
    onNextRound: () -> Unit,
    onLastRound: () -> Unit,
    onPauseToggle: () -> Unit,
    onSpeedChange: (Int) -> Unit,
    onShowReport: () -> Unit,
) {
    VisorPanelShell(
        accent = accent,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isSpaceAnomaly = report.isSpaceAnomalyBattle() || report.isCitadelRaid()
            VisorText(
                if (isSpaceAnomaly && report.groundRounds == 0) {
                    "КОСМ. ${report.spaceRounds} Р."
                } else {
                    "КОСМ. ${report.spaceRounds} Р. · НАЗЕМ. ${report.groundRounds} Р."
                },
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
                .height(16.dp)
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
                drawLine(VisorColors.BorderSubtle, Offset(0f, cy), Offset(w, cy), 2.dp.toPx())
                drawLine(
                    accent.copy(alpha = 0.90f),
                    Offset(0f, cy),
                    Offset(w * progress, cy),
                    2.dp.toPx(),
                )
                // Метка перехода к наземному штурму.
                if (groundStartMs != null && durationMs > 0L) {
                    val gx = (w * (groundStartMs.toFloat() / durationMs.toFloat())).coerceIn(0f, w)
                    drawLine(
                        HoloDefenderAlert.copy(alpha = 0.85f),
                        Offset(gx, cy - 6.dp.toPx()),
                        Offset(gx, cy + 6.dp.toPx()),
                        1.4.dp.toPx(),
                    )
                }
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { tick ->
                    val x = (w * tick).coerceIn(0f, (w - 0.5f).coerceAtLeast(0f))
                    drawLine(
                        VisorColors.TextSecondary.copy(alpha = 0.55f),
                        Offset(x, cy - 4.dp.toPx()),
                        Offset(x, cy + 4.dp.toPx()),
                        1.dp.toPx(),
                    )
                }
                val head = w * progress.coerceIn(0f, 1f)
                drawCircle(accent, 4.dp.toPx(), Offset(head, cy))
                drawCircle(VisorColors.BgDeep, 2.dp.toPx(), Offset(head, cy))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorSecondaryButton(
                label = "|<",
                onClick = onFirstRound,
                accent = accent,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.widthIn(min = 28.dp).heightIn(min = 26.dp),
            )
            VisorSecondaryButton(
                label = "<<",
                onClick = onPrevRound,
                accent = accent,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.widthIn(min = 28.dp).heightIn(min = 26.dp),
            )
            VisorBadgeIconButton(
                icon = if (paused) VisorIcons.ReplayPlay else VisorIcons.ReplayPause,
                contentDescription = if (paused) "Пуск" else "Пауза",
                onClick = onPauseToggle,
                accent = accent,
                size = 26.dp,
            )
            VisorSecondaryButton(
                label = ">>",
                onClick = onNextRound,
                accent = accent,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.widthIn(min = 28.dp).heightIn(min = 26.dp),
            )
            VisorSecondaryButton(
                label = ">|",
                onClick = onLastRound,
                accent = accent,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.widthIn(min = 28.dp).heightIn(min = 26.dp),
            )
            listOf(1, 2, 4).forEach { value ->
                VisorTab(
                    label = "${value}×",
                    selected = speed == value,
                    onClick = { onSpeedChange(value) },
                    accent = accent,
                    modifier = Modifier.heightIn(min = 26.dp),
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp),
                )
            }
            VisorText(
                "РАУНД $currentRound / $totalRounds",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            VisorSecondaryButton(
                label = "К ОТЧЁТУ",
                onClick = onShowReport,
                accent = VisorColors.TextSecondary,
                modifier = Modifier.heightIn(min = 26.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// ВКЛАДКА `ОТЧЁТ` // ЧИСТАЯ СВОДКА
// ---------------------------------------------------------------------------------------------

@Composable
private fun ReportTab(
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
            val survivingDefenders = report.survivingDefenderShips.values.sum() + report.survivingDefenderTurrets
            VisorText(
                "ВЫЖИЛО: АТАКУЮЩИЙ $survivingAttackers КОР. · ЗАЩИТНИК $survivingDefenders ЕД.",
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
// ВКЛАДКА `ЗАПИСЬ` // СТРОГО 2D-ГОЛОГРАФИЧЕСКИЙ РЕПЛЕЙ
// ---------------------------------------------------------------------------------------------

/** Одна боевая единица на 2D-голограмме: отряд с траекторией и временем старта. */
private data class HoloUnit(
    val id: String,
    val side: BattleSide,
    val hull: ShipClass?,
    val flagship: Boolean,
    /** Точки траектории в мировых координатах (x — продольная ось, y — поперечная). */
    val trajectory: List<Offset>,
    val startMs: Long,
    val durationMs: Long,
    /** Нормированная позиция 0..1 для старых реплеев без манёвров. */
    val fallback: Offset,
)

/** [V63e] Одна группа кораблей/турелей с реальным количеством и шкалой HP. */
private data class HoloFormationGroup(
    val id: String,
    val side: BattleSide,
    val hull: ShipClass?,
    val flagship: Boolean,
    val initialCount: Int,
    val survivingCount: Int,
    val visibleCount: Int,
    val baseFracX: Float,
    val baseFracY: Float,
    val weaponStyle: WeaponStyle,
    val instances: List<HoloShipInstance>,
)

/** [V63e] Отдельный силуэт корабля в строю с фазой манёвра и временем уничтожения. */
private data class HoloShipInstance(
    val id: String,
    val groupId: String,
    val side: BattleSide,
    val hull: ShipClass?,
    val flagship: Boolean,
    val baseFracX: Float,
    val baseFracY: Float,
    val maneuverAmpX: Float,
    val maneuverAmpY: Float,
    val maneuverPhase: Float,
    val maneuverFreq: Float,
    /** Время уничтожения в визуальном таймлайне (мс), `null` — дожил до конца боя. */
    val destroyAtVisualMs: Long?,
)

/** [V63e] Детерминированный импульсный залп между двумя живыми кораблями. */
private data class HoloVolley(
    val shooterId: String,
    val targetId: String,
    val fromSide: BattleSide,
    val style: WeaponStyle,
    val fireMs: Long,
    val flightMs: Long,
)

@Composable
private fun RecordTab(
    report: BattleReport,
    playbackMs: Long,
    visualPlaybackMs: Long,
    visualOrbitalDurationMs: Long,
    accent: Color,
    attackerFaction: Faction,
    balance: ForceBalance,
    groundStartMs: Long?,
    units: List<HoloUnit>,
    formation: List<HoloFormationGroup>,
    volleys: List<HoloVolley>,
    destroyedAt: Map<String, Long>,
) {
    val inGround = groundStartMs != null && playbackMs >= groundStartMs
    val transitionFlash = groundStartMs != null && inGround &&
        playbackMs - groundStartMs in 0L..1_800L
    Box(
        Modifier
            .fillMaxSize()
            .background(HoloBgDeep, RoundedCornerShape(4.dp)),
    ) {
        HoloReplayCanvas(
            report = report,
            playbackMs = playbackMs,
            visualPlaybackMs = visualPlaybackMs,
            visualOrbitalDurationMs = visualOrbitalDurationMs,
            accent = accent,
            attackerFaction = attackerFaction,
            balance = balance,
            groundStartMs = groundStartMs,
            units = units,
            formation = formation,
            volleys = volleys,
            destroyedAt = destroyedAt,
            modifier = Modifier.fillMaxSize(),
        )
        val isSpaceAnomaly = report.isSpaceAnomalyBattle() || report.isCitadelRaid()
        // Верхняя строка: стороны боя и текущая фаза.
        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(
                "АТАКА · ${attackerFaction.shortTag()}",
                style = VisorType.micro,
                color = VisorColors.AccentHighlight,
            )
            VisorBadge(
                text = when {
                    transitionFlash -> "ПЕРЕХОД К НАЗЕМНОМУ ШТУРМУ"
                    inGround -> "ФАЗА 2 · НАЗЕМНЫЙ ШТУРМ"
                    isSpaceAnomaly -> "КОСМИЧЕСКИЙ БОЙ"
                    else -> "ФАЗА 1 · ОРБИТА"
                },
                color = if (inGround) HoloDefender else accent,
            )
            VisorText(
                if (isSpaceAnomaly) "ПРОТИВНИК" else "ОБОРОНА",
                style = VisorType.micro,
                color = HoloDefender,
            )
        }
        // Нижняя строка: потери и состояние сторон по таймлайну.
        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(
                "АТАКА ${balance.attackerLeft} ЕД. · ПОТЕРИ ${balance.attackerLost}",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
            val defenderSummary = when {
                isSpaceAnomaly && balance.defenderLeft <= 0 -> "ПОТЕРИ ${balance.defenderLost}"
                isSpaceAnomaly -> "ПОТЕРИ ${balance.defenderLost} · ЦЕЛИ ${balance.defenderLeft} ЕД."
                else -> "ПОТЕРИ ${balance.defenderLost} · ОБОРОНА ${balance.defenderLeft} ЕД."
            }
            VisorText(
                defenderSummary,
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        }
    }
}

/**
 * Строго 2D-голографический Canvas боя в стиле Visor HUD v2.2.
 *
 * Глубокий тёмно-синий тактический фон, тонкая сетка, радиальное виньетирование,
 * чёткое разделение сторон (атакующий — циан, защитник — янтарь/алый),
 * силуэты классов, плавное движение отрядов по траекториям манёвров,
 * лазерные/плазменные трассеры, вспышки попаданий и щитов, переход к
 * наземному штурму. Никакого 3D-рендера.
 */
@Composable
private fun HoloReplayCanvas(
    report: BattleReport,
    playbackMs: Long,
    visualPlaybackMs: Long,
    visualOrbitalDurationMs: Long,
    accent: Color,
    attackerFaction: Faction,
    balance: ForceBalance,
    groundStartMs: Long?,
    units: List<HoloUnit>,
    formation: List<HoloFormationGroup>,
    volleys: List<HoloVolley>,
    destroyedAt: Map<String, Long>,
    modifier: Modifier = Modifier,
) {
    val inGround = groundStartMs != null && playbackMs >= groundStartMs
    val countPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val fieldLeft = 10.dp.toPx()
        val fieldRight = (w - 10.dp.toPx()).coerceAtLeast(fieldLeft + 1f)
        val fieldTop = 22.dp.toPx()
        val fieldBottom = (h - 20.dp.toPx()).coerceAtLeast(fieldTop + 1f)

        // 1. Глубокий тёмно-синий фон и радиальное виньетирование.
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(HoloBgTop, HoloBgMid, HoloBgDeep),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            size = size,
        )
        // 2. Тонкая голографическая сетка.
        val cell = 20.dp.toPx()
        var gx = 0f
        var gxi = 0
        while (gx <= w + cell) {
            drawLine(
                VisorColors.BorderSubtle.copy(alpha = if (gxi % 4 == 0) 0.20f else 0.09f),
                Offset(gx, 0f),
                Offset(gx, h),
                if (gxi % 4 == 0) 0.8.dp.toPx() else 0.5.dp.toPx(),
            )
            gx += cell
            gxi++
        }
        var gy = 0f
        var gyi = 0
        while (gy <= h + cell) {
            drawLine(
                VisorColors.BorderSubtle.copy(alpha = if (gyi % 4 == 0) 0.20f else 0.09f),
                Offset(0f, gy),
                Offset(w, gy),
                if (gyi % 4 == 0) 0.8.dp.toPx() else 0.5.dp.toPx(),
            )
            gy += cell
            gyi++
        }
        // Медленная сканирующая линия голограммы.
        val sweep = ((playbackMs % 3600L).toFloat() / 3600f) * h
        drawLine(
            accent.copy(alpha = 0.16f),
            Offset(0f, sweep),
            Offset(w, sweep),
            1.dp.toPx(),
        )
        // 3. Радиальное виньетирование по краям.
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, HoloBgDeep.copy(alpha = 0.88f)),
                center = Offset(w / 2f, h / 2f),
                radius = maxOf(w, h) * 0.66f,
            ),
            size = size,
        )

        if (inGround && groundStartMs != null) {
            drawGroundHolo(
                report = report,
                playbackMs = playbackMs,
                groundStartMs = groundStartMs,
                accent = accent,
                fieldLeft = fieldLeft,
                fieldRight = fieldRight,
                fieldTop = fieldTop,
                fieldBottom = fieldBottom,
            )
        } else {
            drawOrbitalHolo(
                report = report,
                visualPlaybackMs = visualPlaybackMs,
                visualOrbitalDurationMs = visualOrbitalDurationMs,
                formation = formation,
                volleys = volleys,
                countPaint = countPaint,
                fieldLeft = fieldLeft,
                fieldRight = fieldRight,
                fieldTop = fieldTop,
                fieldBottom = fieldBottom,
            )
        }
    }
}

private fun DrawScope.drawOrbitalHolo(
    report: BattleReport,
    visualPlaybackMs: Long,
    visualOrbitalDurationMs: Long,
    formation: List<HoloFormationGroup>,
    volleys: List<HoloVolley>,
    countPaint: android.graphics.Paint,
    fieldLeft: Float,
    fieldRight: Float,
    fieldTop: Float,
    fieldBottom: Float,
) {
    val fieldW = fieldRight - fieldLeft
    val fieldH = fieldBottom - fieldTop
    val cy = fieldTop + fieldH * 0.5f
    val orbitalProgress = (visualPlaybackMs.toFloat() / visualOrbitalDurationMs.toFloat().coerceAtLeast(1f))
        .coerceIn(0f, 1f)

    val isSpaceAnomaly = report.isSpaceAnomalyBattle() || report.isCitadelRaid()
    val attackerAxis = fieldLeft + fieldW * 0.06f
    val defenderAxis: Float
    if (isSpaceAnomaly) {
        // [V62e-8] Для космических аномалий без штурма планеты не рисуем 2D-планету
        // справа — показываем чистый глубокий космос с тактической сеткой столкновения.
        val cx = fieldLeft + fieldW * 0.5f
        val sectorR = (fieldH * 0.24f).coerceAtLeast(18.dp.toPx())
        drawCircle(
            color = VisorColors.BorderSubtle.copy(alpha = 0.28f),
            radius = sectorR,
            center = Offset(cx, cy),
            style = Stroke(
                width = 0.8.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx())),
            ),
        )
        defenderAxis = fieldRight - fieldW * 0.06f
    } else {
        // Планета обороны справа и её орбитальные кольца.
        val planetX = fieldLeft + fieldW * 0.82f
        val planetR = (fieldH * 0.15f).coerceAtLeast(10.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF12395A), Color(0xFF071A2B)),
                center = Offset(planetX - planetR * 0.25f, cy - planetR * 0.25f),
                radius = planetR * 1.6f,
            ),
            radius = planetR,
            center = Offset(planetX, cy),
        )
        drawCircle(HoloDefender.copy(alpha = 0.55f), planetR, Offset(planetX, cy), style = Stroke(1.2.dp.toPx()))
        for (ring in 1..3) {
            val rr = planetR * (1.45f + ring * 0.48f)
            drawCircle(
                color = if (ring == 2) HoloDefenderAlert.copy(alpha = 0.24f) else VisorColors.BorderSubtle.copy(alpha = 0.42f),
                radius = rr,
                center = Offset(planetX, cy),
                style = Stroke(
                    width = if (ring == 2) 1.1.dp.toPx() else 0.7.dp.toPx(),
                    pathEffect = if (ring != 2) {
                        PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))
                    } else null,
                ),
            )
        }
        defenderAxis = planetX + planetR * 1.25f
    }

    // Базовые оси сторон: слева атака (циан), справа противник/оборона (янтарь).
    drawLine(
        VisorColors.AccentHighlight.copy(alpha = 0.36f),
        Offset(attackerAxis, fieldTop + 2.dp.toPx()),
        Offset(attackerAxis, fieldBottom - 2.dp.toPx()),
        1.dp.toPx(),
    )
    drawLine(
        HoloDefender.copy(alpha = 0.40f),
        Offset((fieldRight - fieldW * 0.04f).coerceAtMost(defenderAxis), fieldTop + 2.dp.toPx()),
        Offset((fieldRight - fieldW * 0.04f).coerceAtMost(defenderAxis), fieldBottom - 2.dp.toPx()),
        1.dp.toPx(),
    )
    drawLine(
        VisorColors.BorderSubtle.copy(alpha = 0.26f),
        Offset(attackerAxis, cy),
        Offset(fieldRight - fieldW * 0.04f, cy),
        0.8.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx())),
    )

    // [V63e] Плавное боевое маневрирование каждого корабля в эшелоне:
    // сближение (0..0.18), дуги облёта / перестроение по Y и X (0.18..0.90), удержание (0.90..1.0).
    val approachK = (orbitalProgress / 0.18f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val maneuverEnv = when {
        orbitalProgress < 0.18f -> approachK * 0.35f
        orbitalProgress < 0.90f -> 1f
        else -> (1f - (orbitalProgress - 0.90f) / 0.10f).coerceIn(0.25f, 1f)
    }
    val timeSec = visualPlaybackMs / 1000f
    val shipPositions = HashMap<String, Offset>(formation.sumOf { it.instances.size })
    val allInstances = formation.flatMap { it.instances }
    allInstances.forEach { inst ->
        val dir = if (inst.side == BattleSide.ATTACKER) 1f else -1f
        val startBack = if (inst.flagship) 0.03f else 0.08f
        val approachOffset = (1f - approachK) * -startBack * dir
        val weaveX = sin(timeSec * inst.maneuverFreq + inst.maneuverPhase) * inst.maneuverAmpX * maneuverEnv
        val weaveY = cos(timeSec * inst.maneuverFreq * 0.85f + inst.maneuverPhase * 1.3f) * inst.maneuverAmpY * maneuverEnv
        val px = (fieldLeft + fieldW * (inst.baseFracX + approachOffset) + weaveX.dp.toPx())
            .coerceIn(fieldLeft + 14.dp.toPx(), fieldRight - 14.dp.toPx())
        val py = (fieldTop + fieldH * inst.baseFracY + weaveY.dp.toPx())
            .coerceIn(fieldTop + 14.dp.toPx(), fieldBottom - 18.dp.toPx())
        shipPositions[inst.id] = Offset(px, py)
    }

    // Флагманы рисуются первыми в тылу, эскорт — поверх.
    val orderedInstances = allInstances.filter { it.flagship } + allInstances.filterNot { it.flagship }
    orderedInstances.forEach { inst ->
        val center = shipPositions[inst.id] ?: return@forEach
        val destroyAt = inst.destroyAtVisualMs
        val baseColor = if (inst.side == BattleSide.ATTACKER) VisorColors.AccentPrimary else HoloDefender
        val facing = if (inst.side == BattleSide.ATTACKER) 1f else -1f
        if (destroyAt != null && visualPlaybackMs >= destroyAt) {
            // [V63e] Вспышка и распад при уничтожении, после чего корабль ПОЛНОСТЬЮ исчезает.
            val ageMs = visualPlaybackMs - destroyAt
            if (ageMs in 0L..DESTROY_TRAIL_MS) {
                drawDestroyFlare(center, ageMs, baseColor)
            }
            return@forEach
        }
        drawHoloShipGlyph(
            hull = inst.hull,
            center = center,
            facing = facing,
            color = baseColor,
            alpha = 1f,
            flagship = inst.flagship,
        )
    }

    // [V64a-05] Компактные полоски прочности (HP) и живые дроби `живых / всего` у каждой эскадрильи (включая `0/N`).
    countPaint.textSize = 8.2.dp.toPx()
    formation.forEach { group ->
        val aliveInstances = group.instances.filter { inst ->
            val d = inst.destroyAtVisualMs
            d == null || visualPlaybackMs < d
        }
        val aliveRatio = aliveInstances.size.toFloat() / group.instances.size.toFloat().coerceAtLeast(1f)
        val hpFraction = when {
            aliveInstances.isEmpty() -> 0f
            group.survivingCount == 0 && orbitalProgress >= 0.90f -> 0f
            else -> {
                val targetFinal = group.survivingCount.toFloat() / group.initialCount.toFloat().coerceAtLeast(1f)
                (aliveRatio * (1f - orbitalProgress * 0.15f) + targetFinal * (orbitalProgress * 0.15f))
                    .coerceIn(0f, 1f)
            }
        }
        val liveCount = when {
            aliveInstances.isEmpty() || hpFraction <= 0.01f -> 0
            orbitalProgress >= 0.99f -> group.survivingCount.coerceIn(0, group.initialCount)
            aliveInstances.size == group.instances.size -> group.initialCount
            else -> kotlin.math.ceil(group.initialCount * aliveRatio.toDouble()).toInt()
                .coerceIn(group.survivingCount.coerceAtLeast(1), group.initialCount)
        }
        val sideColor = if (group.side == BattleSide.ATTACKER) VisorColors.AccentHighlight else HoloDefender
        if (aliveInstances.isNotEmpty() && hpFraction > 0.01f) {
            var sumX = 0f
            var maxY = 0f
            aliveInstances.forEach { inst ->
                val p = shipPositions[inst.id] ?: return@forEach
                sumX += p.x
                if (p.y > maxY) maxY = p.y
            }
            val cx = sumX / aliveInstances.size
            val barW = (if (group.flagship) 30.dp else 24.dp).toPx()
            val barH = 3.dp.toPx()
            val barLeft = cx - barW / 2f
            val barTop = (maxY + (if (group.flagship) 13.dp else 9.dp).toPx()).coerceAtMost(fieldBottom - 14.dp.toPx())
            drawRect(
                color = Color(0xFF030B14).copy(alpha = 0.88f),
                topLeft = Offset(barLeft, barTop),
                size = Size(barW, barH),
            )
            drawRect(
                color = sideColor.copy(alpha = 0.92f),
                topLeft = Offset(barLeft, barTop),
                size = Size(barW * hpFraction, barH),
            )
            drawRect(
                color = VisorColors.BorderSubtle.copy(alpha = 0.70f),
                topLeft = Offset(barLeft, barTop),
                size = Size(barW, barH),
                style = Stroke(0.6.dp.toPx()),
            )
            countPaint.color = android.graphics.Color.argb(
                235,
                (sideColor.red * 255).toInt(),
                (sideColor.green * 255).toInt(),
                (sideColor.blue * 255).toInt(),
            )
            val labelY = (barTop + barH + 8.5.dp.toPx()).coerceAtMost(fieldBottom - 3.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText(
                "$liveCount/${group.initialCount}",
                cx,
                labelY,
                countPaint,
            )
        } else {
            // Уничтоженная эскадрилья: компактная приглушённая метка `0/N` в точке строя.
            val cx = (fieldLeft + fieldW * group.baseFracX)
                .coerceIn(fieldLeft + 16.dp.toPx(), fieldRight - 16.dp.toPx())
            val cy = (fieldTop + fieldH * group.baseFracY)
                .coerceIn(fieldTop + 14.dp.toPx(), fieldBottom - 6.dp.toPx())
            val deadColor = VisorColors.Danger
            countPaint.color = android.graphics.Color.argb(
                185,
                (deadColor.red * 255).toInt(),
                (deadColor.green * 255).toInt(),
                (deadColor.blue * 255).toInt(),
            )
            drawContext.canvas.nativeCanvas.drawText(
                "0/${group.initialCount}",
                cx,
                cy,
                countPaint,
            )
        }
    }

    // [V63e] Летящие короткие импульсы/трассеры и вспышки попаданий/щита (никаких сплошных линий!).
    val impactGlowMs = 240L
    volleys.forEach { volley ->
        val dt = visualPlaybackMs - volley.fireMs
        if (dt < 0L || dt > volley.flightMs + impactGlowMs) return@forEach
        val start = shipPositions[volley.shooterId] ?: return@forEach
        val end = shipPositions[volley.targetId] ?: return@forEach
        val fromAttacker = volley.fromSide == BattleSide.ATTACKER
        val tracer = if (fromAttacker) VisorColors.AccentHighlight else HoloDefender
        val hitColor = if (fromAttacker) HoloDefender else VisorColors.AccentHighlight
        val segX = end.x - start.x
        val segY = end.y - start.y

        if (dt <= volley.flightMs) {
            val t = (dt.toFloat() / volley.flightMs.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            val tailT = (t - 0.16f).coerceAtLeast(0f)
            val headPt = Offset(start.x + segX * t, start.y + segY * t)
            val tailPt = Offset(start.x + segX * tailT, start.y + segY * tailT)
            when (volley.style) {
                WeaponStyle.MISSILE -> {
                    drawLine(
                        HoloDefenderAlert.copy(alpha = 0.65f),
                        tailPt,
                        headPt,
                        1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())),
                    )
                    drawCircle(HoloDefenderAlert.copy(alpha = 0.95f), 2.5.dp.toPx(), headPt)
                    drawCircle(Color.White.copy(alpha = 0.90f), 1.0.dp.toPx(), headPt)
                }
                WeaponStyle.PLASMA -> {
                    drawLine(tracer.copy(alpha = 0.35f), tailPt, headPt, 4.6.dp.toPx())
                    drawLine(tracer.copy(alpha = 0.95f), tailPt, headPt, 1.9.dp.toPx())
                    drawCircle(tracer, 2.8.dp.toPx(), headPt)
                    drawCircle(Color.White.copy(alpha = 0.92f), 1.2.dp.toPx(), headPt)
                }
                else -> {
                    drawLine(tracer.copy(alpha = 0.38f), tailPt, headPt, 3.6.dp.toPx())
                    drawLine(tracer.copy(alpha = 0.98f), tailPt, headPt, 1.5.dp.toPx())
                    drawCircle(Color.White.copy(alpha = 0.92f), 1.1.dp.toPx(), headPt)
                }
            }
        }
        // Вспышка попадания и щитовое кольцо на цели.
        if (dt >= (volley.flightMs * 0.84f).toLong()) {
            val hitAge = ((dt - (volley.flightMs * 0.84f).toLong()).toFloat() /
                (volley.flightMs * 0.16f + impactGlowMs).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val fade = 1f - hitAge
            drawCircle(
                color = hitColor.copy(alpha = 0.78f * fade),
                radius = 4.5.dp.toPx() + 9.5.dp.toPx() * hitAge,
                center = end,
                style = Stroke(1.4.dp.toPx()),
            )
            val hexR = 4.5.dp.toPx() * (0.75f + 0.55f * fade)
            val hex = Path()
            for (corner in 0 until 6) {
                val angle = (Math.PI / 3.0 * corner - Math.PI / 6.0).toFloat()
                val hx = end.x + cos(angle) * hexR
                val hy = end.y + sin(angle) * hexR
                if (corner == 0) hex.moveTo(hx, hy) else hex.lineTo(hx, hy)
            }
            hex.close()
            drawPath(
                hex,
                HoloDefenderAlert.copy(alpha = 0.72f * fade),
                style = Stroke(0.9.dp.toPx()),
            )
        }
    }
}

/**
 * [V63e] Строит эшелоны обоих флотов с реальным отображением числа единиц:
 * до 5 отдельных силуэтов на класс (3 вражеских истребителя = 3 отдельных истребителя!).
 * Потери распределяются детерминированно по орбитальной фазе.
 */
private fun buildHoloFormation(
    report: BattleReport,
    visualOrbitalDurationMs: Long,
): List<HoloFormationGroup> {
    val result = mutableListOf<HoloFormationGroup>()
    val baseSeed = report.battleId.hashCode() and 0x7fffffff

    fun addSide(
        side: BattleSide,
        surviving: Map<ShipType, Int>,
        lost: Map<ShipType, Int>,
        extraTurretsTotal: Int,
        extraTurretsSurviving: Int,
    ) {
        val merged = mergedShips(surviving, lost)
        val entries = merged.entries.sortedWith(
            compareByDescending<Map.Entry<ShipType, Int>> { it.key.hull == ShipClass.CARRIER }
                .thenBy { it.key.hull.ordinal }
                .thenBy { it.key.tier.ordinal },
        )
        val hasCarrier = entries.any { it.key.hull == ShipClass.CARRIER }
        val escorts = entries.filterNot { it.key.hull == ShipClass.CARRIER }
        val escortCount = escorts.size + if (extraTurretsTotal > 0) 1 else 0

        entries.forEachIndexed { entryIdx, (ship, initial) ->
            val isFlagship = ship.hull == ShipClass.CARRIER
            val surv = surviving[ship] ?: 0
            val visible = initial.coerceIn(1, 5)
            val lostVisible = (visible - if (surv == 0) 0 else kotlin.math.ceil(surv.toDouble() * visible / initial.toDouble()).toInt())
                .coerceIn(0, visible)
            val escortIdx = if (isFlagship) 0 else entryIdx - (if (hasCarrier) 1 else 0)
            val groupCenterY = if (isFlagship) {
                0.50f
            } else {
                val span = 0.56f
                val step = if (escortCount <= 1) 0f else span / (escortCount - 1)
                if (escortCount <= 1) 0.50f else (0.22f + escortIdx * step)
            }
            val groupCenterX = when {
                side == BattleSide.ATTACKER && isFlagship -> 0.14f
                side == BattleSide.ATTACKER -> 0.30f + (escortIdx % 2) * 0.06f
                isFlagship -> 0.86f
                else -> 0.70f - (escortIdx % 2) * 0.06f
            }
            val weaponStyle = when (ship.hull) {
                ShipClass.CARRIER -> WeaponStyle.PLASMA
                ShipClass.BOMBER -> WeaponStyle.MISSILE
                else -> WeaponStyle.LASER
            }
            val groupId = "${side.name}_${ship.id}"
            val instances = List(visible) { i ->
                val instSeed = (baseSeed + groupId.hashCode() * 17 + i * 53) and 0x7fffffff
                val wedgeOffset = if (visible <= 1) 0f else (i - (visible - 1) * 0.5f)
                val ySpacing = if (visible <= 1) 0f else (0.14f / (visible - 1).coerceAtLeast(1)).coerceAtLeast(0.065f)
                val xStagger = if (isFlagship) 0f else kotlin.math.abs(wedgeOffset) * 0.032f * (if (side == BattleSide.ATTACKER) -1f else 1f)
                val destroyAt = if (i < lostVisible) {
                    val slot = (i + 1).toFloat() / (lostVisible + 1).toFloat()
                    val u = (0.24f + slot * 0.62f + ((instSeed % 11) - 5) * 0.012f).coerceIn(0.22f, 0.88f)
                    (visualOrbitalDurationMs * u).toLong()
                } else {
                    null
                }
                HoloShipInstance(
                    id = "${groupId}_$i",
                    groupId = groupId,
                    side = side,
                    hull = ship.hull,
                    flagship = isFlagship,
                    baseFracX = (groupCenterX + xStagger).coerceIn(0.10f, 0.90f),
                    baseFracY = (groupCenterY + wedgeOffset * ySpacing).coerceIn(0.16f, 0.84f),
                    maneuverAmpX = if (isFlagship) 6f else 12f + (instSeed % 9),
                    maneuverAmpY = if (isFlagship) 7f else 10f + (instSeed % 8),
                    maneuverPhase = (instSeed % 628) / 100f,
                    maneuverFreq = if (isFlagship) 0.9f else 1.55f + ((instSeed % 9) * 0.12f),
                    destroyAtVisualMs = destroyAt,
                )
            }
            result += HoloFormationGroup(
                id = groupId,
                side = side,
                hull = ship.hull,
                flagship = isFlagship,
                initialCount = initial,
                survivingCount = surv,
                visibleCount = visible,
                baseFracX = groupCenterX,
                baseFracY = groupCenterY,
                weaponStyle = weaponStyle,
                instances = instances,
            )
        }
        if (extraTurretsTotal > 0) {
            val visible = extraTurretsTotal.coerceIn(1, 4)
            val lostVisible = (visible - if (extraTurretsSurviving == 0) 0 else kotlin.math.ceil(extraTurretsSurviving.toDouble() * visible / extraTurretsTotal.toDouble()).toInt())
                .coerceIn(0, visible)
            val groupId = "${side.name}_turrets"
            val instances = List(visible) { i ->
                val destroyAt = if (i < lostVisible) {
                    val u = (0.30f + (i + 1).toFloat() / (lostVisible + 1) * 0.56f).coerceIn(0.26f, 0.88f)
                    (visualOrbitalDurationMs * u).toLong()
                } else {
                    null
                }
                HoloShipInstance(
                    id = "${groupId}_$i",
                    groupId = groupId,
                    side = side,
                    hull = null,
                    flagship = false,
                    baseFracX = 0.78f,
                    baseFracY = (0.28f + i * 0.14f).coerceIn(0.18f, 0.82f),
                    maneuverAmpX = 0f,
                    maneuverAmpY = 0f,
                    maneuverPhase = 0f,
                    maneuverFreq = 0f,
                    destroyAtVisualMs = destroyAt,
                )
            }
            result += HoloFormationGroup(
                id = groupId,
                side = side,
                hull = null,
                flagship = false,
                initialCount = extraTurretsTotal,
                survivingCount = extraTurretsSurviving,
                visibleCount = visible,
                baseFracX = 0.78f,
                baseFracY = 0.50f,
                weaponStyle = WeaponStyle.LASER,
                instances = instances,
            )
        }
    }

    addSide(
        side = BattleSide.ATTACKER,
        surviving = report.survivingAttackerShips,
        lost = report.attackerLosses.ships,
        extraTurretsTotal = 0,
        extraTurretsSurviving = 0,
    )
    addSide(
        side = BattleSide.DEFENDER,
        surviving = report.survivingDefenderShips,
        lost = report.defenderLosses.ships,
        extraTurretsTotal = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits,
        extraTurretsSurviving = report.survivingDefenderTurrets,
    )
    return result
}

/** [V63e] Генерирует детерминированный поток летящих трассеров строго между живыми кораблями. */
private fun buildHoloVolleys(
    report: BattleReport,
    formation: List<HoloFormationGroup>,
    visualOrbitalDurationMs: Long,
): List<HoloVolley> {
    val attackers = formation.filter { it.side == BattleSide.ATTACKER }.flatMap { group ->
        group.instances.map { it to group.weaponStyle }
    }
    val defenders = formation.filter { it.side == BattleSide.DEFENDER }.flatMap { group ->
        group.instances.map { it to group.weaponStyle }
    }
    if (attackers.isEmpty() || defenders.isEmpty()) return emptyList()
    val seed = report.battleId.hashCode() and 0x7fffffff
    val volleys = mutableListOf<HoloVolley>()
    val startMs = (visualOrbitalDurationMs * 0.12f).toLong()
    val endMs = (visualOrbitalDurationMs * 0.88f).toLong()
    val stepMs = 175L
    var tick = 0
    var fireMs = startMs
    while (fireMs <= endMs) {
        val fromAttacker = tick % 2 == 0
        val shooters = (if (fromAttacker) attackers else defenders).filter { (inst, _) ->
            inst.destroyAtVisualMs == null || fireMs < inst.destroyAtVisualMs
        }
        val targets = (if (fromAttacker) defenders else attackers).filter { (inst, _) ->
            inst.destroyAtVisualMs == null || fireMs < inst.destroyAtVisualMs
        }
        if (shooters.isNotEmpty() && targets.isNotEmpty()) {
            val sIdx = (seed + tick * 7) % shooters.size
            val tIdx = (seed + tick * 13 + 3) % targets.size
            val (shooter, style) = shooters[sIdx]
            val (target, _) = targets[tIdx]
            val flightMs = when (style) {
                WeaponStyle.MISSILE -> 430L
                WeaponStyle.PLASMA -> 370L
                else -> 320L
            }
            volleys += HoloVolley(
                shooterId = shooter.id,
                targetId = target.id,
                fromSide = if (fromAttacker) BattleSide.ATTACKER else BattleSide.DEFENDER,
                style = style,
                fireMs = fireMs,
                flightMs = flightMs,
            )
        }
        tick++
        fireMs += stepMs + ((seed + tick * 29) % 70).toLong()
    }
    return volleys
}

/** Нормированная позиция для старого реплея без манёвров. */
private fun defaultLinePoint(
    attackerSide: Boolean,
    squadId: String,
    fieldLeft: Float,
    fieldRight: Float,
    fieldTop: Float,
    fieldH: Float,
): Offset {
    val lane = (squadId.hashCode() and 0x7FFFFFFF) % 5
    val fx = if (attackerSide) 0.30f else 0.68f
    val fy = 0.18f + 0.16f * lane
    return Offset(
        fieldLeft + (fieldRight - fieldLeft) * fx,
        fieldTop + fieldH * fy,
    )
}

private fun isAttackerSquad(squadId: String): Boolean =
    squadId.contains("attacker", ignoreCase = true)

/** Позиция отряда по кубической кривой Безье на момент [playbackMs]. */
private fun holoUnitPosition(
    unit: HoloUnit,
    playbackMs: Long,
    fieldLeft: Float,
    fieldRight: Float,
    fieldTop: Float,
    fieldBottom: Float,
): Offset {
    val fieldW = fieldRight - fieldLeft
    val fieldH = fieldBottom - fieldTop
    if (unit.trajectory.size < 2) {
        return Offset(
            fieldLeft + fieldW * unit.fallback.x,
            fieldTop + fieldH * unit.fallback.y,
        )
    }
    val t = if (unit.durationMs <= 0L) {
        1f
    } else {
        ((playbackMs - unit.startMs).toFloat() / unit.durationMs.toFloat()).coerceIn(0f, 1f)
    }
    val raw = bezierPoint(unit.trajectory, t)
    // X: -450..450 -> 0.09..0.91 от ширины поля; Y (глубина) -> вертикаль.
    val nx = (0.5f + raw.x / 1000f).coerceIn(0.08f, 0.92f)
    val ny = (0.5f + raw.y / 260f).coerceIn(0.14f, 0.86f)
    return Offset(
        fieldLeft + fieldW * nx,
        fieldTop + fieldH * ny,
    )
}

private fun bezierPoint(points: List<Offset>, t: Float): Offset {
    if (points.isEmpty()) return Offset.Zero
    if (points.size == 1) return points.first()
    val p0 = points.first()
    val p3 = points.last()
    val p1 = points.getOrElse(1) { p0 }
    val p2 = points.getOrElse(2) { p3 }
    val u = 1f - t
    val x = u * u * u * p0.x + 3f * u * u * t * p1.x + 3f * u * t * t * p2.x + t * t * t * p3.x
    val y = u * u * u * p0.y + 3f * u * u * t * p1.y + 3f * u * t * t * p2.y + t * t * t * p3.y
    return Offset(x, y)
}

/**
 * Отряды для голограммы: манёвры из событий боя, а для старых реплеев без
 * событий — статичная раскладка по составу сторон.
 */
private fun buildHoloUnits(report: BattleReport, groundStartMs: Long?): List<HoloUnit> {
    val orbitalLimit = groundStartMs ?: Long.MAX_VALUE
    val maneuvers = report.events.filterIsInstance<SquadManeuver>()
        .filter { event ->
            event.timestampMs < orbitalLimit &&
                (event.shipType != null ||
                    (event.side == BattleSide.DEFENDER && event.troopType == null))
        }
    val fromManeuvers = maneuvers.map { event ->
        HoloUnit(
            id = event.squadId,
            side = event.side,
            hull = event.shipType?.hull,
            flagship = event.flagship,
            trajectory = event.trajectoryControlPoints.map { point ->
                Offset(point.x.toFloat(), point.z.toFloat())
            },
            startMs = event.timestampMs,
            durationMs = event.durationMs,
            fallback = Offset(if (event.side == BattleSide.ATTACKER) 0.25f else 0.70f, 0.5f),
        )
    }
    if (fromManeuvers.isNotEmpty()) return fromManeuvers

    // Fallback: по одному силуэту на класс корабля.
    val result = mutableListOf<HoloUnit>()
    val attackers = mergedShips(report.survivingAttackerShips, report.attackerLosses.ships)
    attackers.entries.sortedBy { it.key.id }.forEachIndexed { index, (ship, _) ->
        val flagship = ship.hull == ShipClass.CARRIER
        result += HoloUnit(
            id = "fallback_attacker_${ship.id}",
            side = BattleSide.ATTACKER,
            hull = ship.hull,
            flagship = flagship,
            trajectory = emptyList(),
            startMs = 0L,
            durationMs = 0L,
            fallback = Offset(
                if (flagship) 0.12f else 0.26f + (index % 3) * 0.04f,
                0.24f + (index % 5) * 0.13f,
            ),
        )
    }
    val defenders = mergedShips(report.survivingDefenderShips, report.defenderLosses.ships)
    defenders.entries.sortedBy { it.key.id }.forEachIndexed { index, (ship, _) ->
        val flagship = ship.hull == ShipClass.CARRIER
        result += HoloUnit(
            id = "fallback_defender_${ship.id}",
            side = BattleSide.DEFENDER,
            hull = ship.hull,
            flagship = flagship,
            trajectory = emptyList(),
            startMs = 0L,
            durationMs = 0L,
            fallback = Offset(
                if (flagship) 0.88f else 0.72f - (index % 3) * 0.04f,
                0.24f + (index % 5) * 0.13f,
            ),
        )
    }
    val turrets = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits
    if (turrets > 0) {
        result += HoloUnit(
            id = "fallback_defender_orbital_defense",
            side = BattleSide.DEFENDER,
            hull = null,
            flagship = false,
            trajectory = emptyList(),
            startMs = 0L,
            durationMs = 0L,
            fallback = Offset(0.77f, 0.56f),
        )
    }
    return result
}

/** Расширяющееся кольцо затухания уничтоженной единицы с искрами. */
private fun DrawScope.drawDestroyFlare(center: Offset, ageMillis: Long, tint: Color) {
    val age = (ageMillis.toFloat() / DESTROY_TRAIL_MS.toFloat()).coerceIn(0f, 1f)
    val fade = 1f - age
    drawCircle(
        color = VisorColors.Danger.copy(alpha = 0.90f * fade),
        radius = 5.dp.toPx() + 15.dp.toPx() * age,
        center = center,
        style = Stroke(1.8.dp.toPx()),
    )
    drawCircle(
        color = HoloDefender.copy(alpha = 0.80f * fade),
        radius = 2.dp.toPx() + 7.dp.toPx() * age,
        center = center,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.85f * fade * fade),
        radius = 3.dp.toPx() * (1f - age * 0.5f),
        center = center,
    )
    val sparkInner = 4.dp.toPx() + 6.dp.toPx() * age
    val sparkOuter = 8.dp.toPx() + 13.dp.toPx() * age
    for (s in 0 until 6) {
        val ang = (Math.PI / 3.0 * s + 0.35).toFloat()
        drawLine(
            color = tint.copy(alpha = 0.75f * fade),
            start = Offset(center.x + cos(ang) * sparkInner, center.y + sin(ang) * sparkInner),
            end = Offset(center.x + cos(ang) * sparkOuter, center.y + sin(ang) * sparkOuter),
            strokeWidth = 1.1.dp.toPx(),
        )
    }
}

/** Векторные силуэты классов на голограмме: носитель-флагман, эскорт, ПВО. */
private fun DrawScope.drawHoloShipGlyph(
    hull: ShipClass?,
    center: Offset,
    facing: Float,
    color: Color,
    alpha: Float,
    flagship: Boolean,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.01f) return
    val c = color.copy(alpha = a)
    val x = center.x
    val y = center.y
    val scale = if (flagship) 1.35f else 1f
    val stroke = (if (flagship) 1.6.dp else 1.2.dp).toPx()
    when (hull) {
        ShipClass.CARRIER -> {
            val length = 15.dp.toPx() * scale
            val half = 5.5.dp.toPx() * scale
            // Флагман: дополнительный пунктирный контур тыла.
            if (flagship) {
                drawCircle(
                    color = c.copy(alpha = a * 0.35f),
                    radius = length * 0.95f,
                    center = center,
                    style = Stroke(
                        width = 0.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
                    ),
                )
            }
            val path = Path().apply {
                moveTo(x - length * facing, y - half)
                lineTo(x + length * 0.55f * facing, y - half * 0.6f)
                lineTo(x + length * facing, y)
                lineTo(x + length * 0.55f * facing, y + half * 0.6f)
                lineTo(x - length * facing, y + half)
                close()
            }
            drawPath(path, c.copy(alpha = a * 0.20f))
            drawPath(path, c, style = Stroke(stroke))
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
            drawCircle(c, 1.6.dp.toPx(), Offset(x - length * 0.15f * facing, y))
        }
        ShipClass.FIGHTER -> {
            val length = 11.dp.toPx() * scale
            val half = 5.dp.toPx() * scale
            val path = Path().apply {
                moveTo(x + length * facing, y)
                lineTo(x - length * 0.8f * facing, y - half)
                lineTo(x - length * 0.35f * facing, y)
                lineTo(x - length * 0.8f * facing, y + half)
                close()
            }
            drawPath(path, c.copy(alpha = a * 0.18f))
            drawPath(path, c, style = Stroke(stroke))
        }
        ShipClass.INTERCEPTOR -> {
            val length = 12.dp.toPx() * scale
            val half = 3.6.dp.toPx() * scale
            val path = Path().apply {
                moveTo(x + length * facing, y)
                lineTo(x - length * 0.7f * facing, y - half)
                lineTo(x - length * facing, y)
                lineTo(x - length * 0.7f * facing, y + half)
                close()
            }
            drawPath(path, c.copy(alpha = a * 0.18f))
            drawPath(path, c, style = Stroke(stroke))
            drawLine(
                c.copy(alpha = a * 0.7f),
                Offset(x - length * 0.6f * facing, y),
                Offset(x + length * 0.6f * facing, y),
                0.9.dp.toPx(),
            )
        }
        ShipClass.BOMBER -> {
            val length = 9.dp.toPx() * scale
            val half = 4.6.dp.toPx() * scale
            val path = Path().apply {
                moveTo(x + length * facing, y - half * 0.5f)
                lineTo(x + length * 0.4f * facing, y - half)
                lineTo(x - length * facing, y - half)
                lineTo(x - length * facing, y + half)
                lineTo(x + length * 0.4f * facing, y + half)
                lineTo(x + length * facing, y + half * 0.5f)
                close()
            }
            drawPath(path, c.copy(alpha = a * 0.18f))
            drawPath(path, c, style = Stroke(stroke))
            drawCircle(c.copy(alpha = a * 0.8f), 1.5.dp.toPx(), Offset(x - length * 0.75f * facing, y - half * 0.45f))
            drawCircle(c.copy(alpha = a * 0.8f), 1.5.dp.toPx(), Offset(x - length * 0.75f * facing, y + half * 0.45f))
        }
        ShipClass.CARGO -> {
            val length = 8.dp.toPx() * scale
            val half = 3.6.dp.toPx() * scale
            drawRect(
                color = c.copy(alpha = a * 0.18f),
                topLeft = Offset(x - length, y - half),
                size = Size(length * 2f, half * 2f),
            )
            drawRect(
                color = c,
                topLeft = Offset(x - length, y - half),
                size = Size(length * 2f, half * 2f),
                style = Stroke(stroke),
            )
        }
        null -> {
            // Орбитальная оборона: основание, стволы и сектор захвата.
            drawCircle(c.copy(alpha = a * 0.14f), 5.4.dp.toPx(), center)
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

/**
 * Наземная фаза на той же 2D-голограмме: скан секторов поверхности,
 * зона высадки, маркеры отрядов и прогресс захвата из `GroundProgress`.
 */
private fun DrawScope.drawGroundHolo(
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

/** [V64a-05] Границы раундов (мс) на визуальном таймлайне реплея для пошаговой навигации. */
private fun buildRoundStartTimestampsMs(
    report: BattleReport,
    rawDurationMs: Long,
    visualDurationMs: Long,
    groundStartRawMs: Long?,
): List<Long> {
    val spaceRounds = report.spaceRounds.coerceAtLeast(0)
    val groundRounds = report.groundRounds.coerceAtLeast(0)
    val totalRounds = (spaceRounds + groundRounds).coerceAtLeast(1)
    if (spaceRounds == 0 && groundRounds == 0) return listOf(0L)

    val scale = visualDurationMs.toDouble() / rawDurationMs.coerceAtLeast(1L).toDouble()
    fun toVisual(rawMs: Long): Long =
        (rawMs.toDouble() * scale).toLong().coerceIn(0L, visualDurationMs)

    val starts = mutableListOf<Long>()
    val orbitalLimitRaw = groundStartRawMs ?: Long.MAX_VALUE
    val firstSpaceFireRaw = report.events
        .filterIsInstance<WeaponFire>()
        .firstOrNull { it.timestampMs < orbitalLimitRaw }
        ?.timestampMs
    if (spaceRounds > 0) {
        starts += 0L
        val baseSpaceRaw = firstSpaceFireRaw ?: 0L
        for (r in 1 until spaceRounds) {
            val rawMs = if (firstSpaceFireRaw != null) {
                baseSpaceRaw + r * com.voidalliances.core.combat.CombatRules.ROUND_DURATION_MS
            } else {
                ((groundStartRawMs ?: rawDurationMs) * r) / spaceRounds
            }
            starts += toVisual(rawMs)
        }
    }
    if (groundRounds > 0) {
        val gStartRaw = groundStartRawMs ?: (rawDurationMs / 2L)
        for (g in 0 until groundRounds) {
            val rawMs = gStartRaw + if (g == 0) 0L else 200L + g * com.voidalliances.core.combat.CombatRules.ROUND_DURATION_MS
            val vMs = if (starts.isEmpty() && g == 0) 0L else toVisual(rawMs)
            starts += vMs
        }
    }
    val normalized = starts.take(totalRounds).toMutableList()
    while (normalized.size < totalRounds) {
        val idx = normalized.size
        normalized += ((visualDurationMs * idx) / totalRounds).coerceIn(0L, visualDurationMs)
    }
    for (i in 1 until normalized.size) {
        if (normalized[i] <= normalized[i - 1]) {
            normalized[i] = (normalized[i - 1] + 1L).coerceAtMost(visualDurationMs)
        }
    }
    return normalized
}

/** Момент перехода к наземному штурму из событий или отчёта; `null` — наземной фазы не было. */
private fun groundAssaultStartMs(report: BattleReport): Long? {
    // Чисто космический бой (пиратский рейд/цитадель, разбитый атакующий, 0 наземных
    // раундов и планета не захвачена): реплей заканчивается сразу после космической фазы.
    if (!report.hasPlanetGroundPhase()) return null
    val transition = report.events.filterIsInstance<PhaseTransition>()
        .firstOrNull { it.newPhase == BattlePhase.GROUND_ASSAULT }
    if (transition != null) return transition.timestampMs
    if (report.groundSectors.isEmpty() && report.groundRounds <= 0) return null
    val last = report.events.maxOfOrNull { it.timestampMs } ?: return null
    return if (last > 0L) last / 2L else null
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
    val duration = remember(replay) { maxOf(replay.durationMs, MIN_VISUAL_REPLAY_MS) }
    var playbackMs by remember(replay) { mutableLongStateOf(0L) }
    var paused by remember(replay) { mutableStateOf(false) }
    var speed by remember(replay) { mutableIntStateOf(1) }
    // [V62e-6a] Тикер идёт только на вкладке `ЗАПИСЬ`: пока открыт `ОТЧЁТ`,
    // время стоит на 0:00 и не доигрывает реплей в фоне.
    var recordTabActive by remember(replay) { mutableStateOf(false) }
    val currentOnExit by rememberUpdatedState(onExit)

    LaunchedEffect(replay, paused, speed, recordTabActive) {
        if (!recordTabActive || paused) return@LaunchedEffect
        while (playbackMs < duration) {
            delay(33L)
            playbackMs = (playbackMs + 33L * speed).coerceAtMost(duration)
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
                onPauseToggle = {
                    // [V62e-7a] Доигранный реплей Play запускает с начала.
                    if (playbackMs >= duration) {
                        playbackMs = 0L
                        paused = false
                    } else {
                        paused = !paused
                    }
                },
                onSkip = currentOnExit,
                localPlayerId = localPlayerId,
                onSeek = { target ->
                    playbackMs = target.coerceIn(0L, duration)
                    if (playbackMs < duration) paused = false
                },
                onStepSeek = { target ->
                    paused = true
                    playbackMs = target.coerceIn(0L, duration)
                },
                onRecordTabActiveChange = { active -> recordTabActive = active },
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            )
        }
    }
}

private fun BattleReport.isCitadelRaid(): Boolean =
    operationKind == BattleOperationKind.PIRATE_RAID

/** Наземная фаза была: у пиратского рейда в космосе планетных секторов нет. */
private fun BattleReport.hasPlanetGroundPhase(): Boolean =
    !orbitalCapture && !isCitadelRaid() && (groundRounds > 0 || isPlanetCaptured)

/** [V62e-7a] Чисто космическая аномалия: наземной фазы у неё нет. */
private fun BattleReport.isSpaceAnomalyBattle(): Boolean =
    operationKind == BattleOperationKind.ANOMALY_BATTLE && !hasPlanetGroundPhase()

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
    val playerId = localPlayerId.ifBlank { report.attackerPlayerId }
    val isCitadelRaid = report.isCitadelRaid()
    val showGround = report.hasPlanetGroundPhase()
    val spaceAnomaly = report.isSpaceAnomalyBattle()
    val noLandingTroops = report.survivingAttackerTroops.isEmpty() && report.attackerLosses.troops.isEmpty()
    val loot = report.lootedResources
    val hasLoot = loot.metal > 0.5 || loot.gas > 0.5 || loot.crystals > 0.5 || report.rewardVoidCores > 0L
    val colonyStatus = when {
        isCitadelRaid -> if (report.winnerId == playerId) "ЗАСАДА УНИЧТОЖЕНА · ТРОФЕИ ЗАХВАЧЕНЫ" else "РЕЙД ОТБИТ · ФЛОТ ОТСТУПИЛ"
        spaceAnomaly -> if (report.winnerId == playerId) "ПОБЕДА В КОСМОСЕ" else "ПОРАЖЕНИЕ"
        report.orbitalCapture && report.isPlanetCaptured -> "ОРБИТАЛЬНАЯ ПЛАТФОРМА РАЗВЁРНУТА"
        report.isPlanetCaptured -> "КОЛОНИЯ ЗАХВАЧЕНА"
        report.homeSystemProtected -> "РОДНАЯ СИСТЕМА ЗАЩИЩЕНА"
        noLandingTroops -> "ДЕСАНТ НЕ ВЫСАЖЕН"
        outcome == "ПОБЕДА" -> "ОРБИТА ВЗЯТА · ГАРНИЗОН ДЕРЖИТ ПЛАНЕТУ"
        else -> "АТАКА ОТБИТА"
    }

    BackHandler(onBack = onDismiss)

    VisorModalBackdrop(
        onDismiss = onDismiss,
        backdropAlpha = 0.65f,
        compact = true,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        modifier = Modifier.zIndex(40f),
    ) {
        val panelMaxHeight = (maxHeight * 0.92f).coerceAtLeast(180.dp)
        VisorPanel(
            accent = headlineColor,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_compact,
            modifier = Modifier
                .fillMaxWidth(visorCompactModalWidthFraction())
                .wrapContentHeight()
                .heightIn(max = panelMaxHeight),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorModalHeader(
                    title = report.operationKind.title,
                    subtitle = reportHeaderSubtitle(report, outcome),
                    hudIcon = HudIcons.Target,
                    onClose = onDismiss,
                    accent = headlineColor,
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorBadge(text = outcome, color = headlineColor)
                        VisorText(
                            "ИТОГ: $colonyStatus",
                            style = VisorType.label,
                            color = headlineColor,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    VisorText(
                        "РАУНДЫ: ${report.spaceRounds} КОСМ. / ${report.groundRounds} НАЗ.",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                    if (report.flagshipFate.isNotBlank()) {
                        VisorText(
                            formattedFlagshipFate(report.flagshipFate),
                            style = VisorType.micro,
                            color = VisorColors.Warning,
                            maxLines = 3,
                        )
                    }
                    if (hasLoot) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText("ТРОФЕИ", style = VisorType.label, color = VisorColors.Gas)
                            if (loot.metal > 0.5) {
                                VisorIcon(VisorIcons.ResourceMetal, tint = VisorColors.Metal, size = 12.dp)
                                VisorText("+${formatAmount(loot.metal)}", style = VisorType.micro, color = VisorColors.TextPrimary)
                            }
                            if (loot.gas > 0.5) {
                                VisorIcon(VisorIcons.ResourceGas, tint = VisorColors.Gas, size = 12.dp)
                                VisorText("+${formatAmount(loot.gas)}", style = VisorType.micro, color = VisorColors.TextPrimary)
                            }
                            if (loot.crystals > 0.5) {
                                VisorIcon(VisorIcons.ResourceCrystal, tint = VisorColors.Crystals, size = 12.dp)
                                VisorText("+${formatAmount(loot.crystals)}", style = VisorType.micro, color = VisorColors.TextPrimary)
                            }
                            if (report.rewardVoidCores > 0L) {
                                VisorIcon(VisorIcons.ResourceVoidCores, tint = VisorColors.VoidCores, size = 12.dp)
                                VisorText("+${report.rewardVoidCores} VC", style = VisorType.micro, color = VisorColors.TextPrimary)
                            }
                        }
                    }
                    if (showGround && report.groundSectors.isNotEmpty()) {
                        VisorText(
                            "СЕКТОРЫ: УДЕРЖАНО ${report.groundSectors.count { it.status == GroundSectorStatus.HELD }} · " +
                                "ПРОРВАНО ${report.groundSectors.count { it.status == GroundSectorStatus.BREACHED }} · " +
                                "ЗАХВАЧЕНО ${report.groundSectors.count { it.status == GroundSectorStatus.CAPTURED }}",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 2,
                        )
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
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (onWatchReplay != null) {
                        // [V43] Тёмное стекло Visor вместо сплошной яркой заливки.
                        VisorGlassButton(
                            label = "СХЕМА БОЯ",
                            onClick = onWatchReplay,
                            accent = accent,
                            modifier = Modifier.weight(1f).heightIn(min = 36.dp),
                        )
                    }
                    VisorSecondaryButton(
                        label = "ЗАКРЫТЬ",
                        onClick = onDismiss,
                        accent = VisorColors.TextSecondary,
                        modifier = Modifier.weight(1f).heightIn(min = 36.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Данные и форматирование
// ---------------------------------------------------------------------------------------------

/** Подзаголовок шапки отчёта: цель операции (без дубля заголовка) и итог боя. */
private fun reportHeaderSubtitle(report: BattleReport, outcome: String): String {
    val target = report.targetName.trim()
    return if (target.isBlank() || target.equals(report.operationKind.title, ignoreCase = true)) {
        outcome
    } else {
        "${target.uppercase(Locale.US)} · $outcome"
    }
}

/** Корректная русская плюрализация числа раундов: 1 РАУНД, 2–4 РАУНДА, 5+ РАУНДОВ. */
private fun formatRoundsLabel(rounds: Int): String {
    val n = kotlin.math.abs(rounds)
    val mod100 = n % 100
    val mod10 = n % 10
    val word = when {
        mod100 in 11..14 -> "РАУНДОВ"
        mod10 == 1 -> "РАУНД"
        mod10 in 2..4 -> "РАУНДА"
        else -> "РАУНДОВ"
    }
    return "$rounds $word"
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
    val finalAttackerLeft = report.survivingAttackerShips.values.sum() +
        report.survivingAttackerTroops.values.sum()
    val finalDefenderLeft = report.survivingDefenderShips.values.sum() +
        report.survivingDefenderTroops.values.sum() +
        report.survivingDefenderTurrets
    val lastEventMs = report.events.maxOfOrNull { it.timestampMs } ?: 0L
    val atEnd = lastEventMs == 0L || playbackMs >= lastEventMs
    if (atEnd) {
        return ForceBalance(
            attackerStart = attackerStart,
            defenderStart = defenderStart,
            attackerLeft = finalAttackerLeft.coerceAtLeast(0),
            defenderLeft = finalDefenderLeft.coerceAtLeast(0),
            attackerLost = (attackerStart - finalAttackerLeft).coerceAtLeast(0),
            defenderLost = (defenderStart - finalDefenderLeft).coerceAtLeast(0),
        )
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
