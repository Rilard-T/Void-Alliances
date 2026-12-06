package com.voidalliances.app.ui

import com.voidalliances.core.combat.BattlePhase
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.GroundProgress
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.combat.PhaseTransition
import com.voidalliances.core.combat.ShieldImpact
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class BattleProgressMetrics(
    val attackerShare: Float,
    val phaseLabel: String,
)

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
) {
    val metrics = remember(replay, playbackMs / 50L) {
        computeBattleProgressAt(replay, playbackMs)
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Top tactical strength balance bar synced to CombatEngine progress.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent)))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                val atkPct = (metrics.attackerShare * 100f).roundToInt().coerceIn(0, 100)
                val defPct = 100 - atkPct
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    VisorText(
                        "ATTACKER $atkPct%",
                        style = VisorType.micro,
                        color = VisorColors.ProgressAttack,
                    )
                    VisorText(
                        metrics.phaseLabel,
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                    VisorText(
                        "DEFENDER $defPct%",
                        style = VisorType.micro,
                        color = VisorColors.ProgressDefender,
                    )
                }
                Spacer(Modifier.height(3.dp))
                val atkWeight = metrics.attackerShare.coerceIn(0.01f, 0.99f)
                Row(Modifier.fillMaxWidth().height(3.dp)) {
                    Box(Modifier.fillMaxHeight().weight(atkWeight).background(VisorColors.ProgressAttack))
                    Box(Modifier.fillMaxHeight().weight(1f - atkWeight).background(VisorColors.ProgressDefender))
                }
            }

            Spacer(Modifier.weight(1f))

            // Bottom replay controls: speed and camera mode are split into separate
            // rows so labels and buttons never overlap on narrow screens.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1, 2, 4).forEach { value ->
                            val selected = speed == value
                            Box(
                                Modifier
                                    .width(28.dp)
                                    .height(22.dp)
                                    .background(
                                        if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                                        RoundedCornerShape(2.dp),
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) accent.copy(alpha = 0.7f) else VisorColors.Hairline,
                                        RoundedCornerShape(2.dp),
                                    )
                                    .pointerInput(value) { detectTapGestures { onSpeedChange(value) } },
                                contentAlignment = Alignment.Center,
                            ) {
                                VisorText(
                                    "${value}x",
                                    style = VisorType.micro,
                                    color = if (selected) accent else VisorColors.TextDim,
                                )
                            }
                        }
                    }
                    VisorButton(
                        label = if (paused) "▶" else "⏸",
                        accent = VisorColors.TextDim,
                        onClick = onPauseToggle,
                        modifier = Modifier.width(28.dp).height(22.dp),
                    )
                    VisorButton(
                        label = "SKIP ≫",
                        accent = VisorColors.ProgressDefender,
                        onClick = onSkip,
                        modifier = Modifier.width(64.dp).height(22.dp),
                    )
                }
            }
        }
        val showGroundPanel = metrics.phaseLabel == "GROUND ASSAULT" || hasGroundAssault(replay)
        val hasAttackerTroops = replay.report.survivingAttackerTroops.isNotEmpty() ||
            replay.report.attackerLosses.troops.isNotEmpty()
        if (showGroundPanel && hasAttackerTroops) {
            GroundAssaultPanel(
                replay = replay,
                share = metrics.attackerShare,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp, top = 72.dp),
            )
        }
    }
}

@Composable
fun BattleReplayScreen(
    replay: BattleReplay,
    accent: Color,
    attackerFaction: Faction = Faction.AEGIS,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Реплей больше не анимируется: показываем итоговую тактическую сводку.
    var playbackMs by remember(replay) { mutableLongStateOf(replay.durationMs.coerceAtLeast(0L)) }
    var exited by remember(replay) { mutableStateOf(false) }
    val currentOnExit by rememberUpdatedState(onExit)

    fun finishOnce() {
        if (!exited) {
            exited = true
            currentOnExit()
        }
    }

    Box(modifier.fillMaxSize().background(VisorColors.Void)) {
        BattleReplayHud(
            replay = replay,
            playbackMs = playbackMs,
            accent = accent,
            attackerFaction = attackerFaction,
            speed = 1,
            paused = true,
            onSpeedChange = { },
            onPauseToggle = { },
            onSkip = { finishOnce() },
            modifier = Modifier.fillMaxSize(),
        )
        VisorText(
            "REPLAY // ${replay.report.battleId.take(8).uppercase(Locale.US)}",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            modifier = Modifier.align(Alignment.TopStart).padding(14.dp, 40.dp),
        )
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
    val playerWon = report.winnerId == localPlayerId
    val bloodless = report.isBloodlessCapture()
    val headline = when {
        bloodless && report.isPlanetCaptured && playerWon -> "СЕКТОР ЗАХВАЧЕН БЕЗ БОЯ"
        bloodless && playerWon -> "РАЗВЕДКА СЕКТОРА // БЕЗ СОПРОТИВЛЕНИЯ"
        report.isPlanetCaptured && playerWon -> "ПОБЕДА // ПЛАНЕТА ЗАХВАЧЕНА"
        playerWon -> "ПОБЕДА // БОЙ ЗАВЕРШЁН"
        else -> "ПОРАЖЕНИЕ // ОТСТУПЛЕНИЕ"
    }
    val headlineColor = if (playerWon) accent else VisorColors.ProgressAttack
    // Десант не высаживали вовсе (чистый космический бой) — это и есть причина,
    // по которой планету не взяли.
    val noLandingTroops = report.survivingAttackerTroops.isEmpty() &&
        report.attackerLosses.troops.isEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(VisorColors.Void.copy(alpha = 0.96f))
                .safeDrawingPadding()
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center,
        ) {
            val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
            VisorPanel(
                // Плотная подложка (>= 0.96f) поверх HUD без прокликивания фона.
                accent = headlineColor,
                containerAlpha = 0.97f,
                consumeClicks = true,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .widthIn(max = spec.modalMaxWidth)
                    .heightIn(max = (maxHeight * 0.88f).coerceAtLeast(240.dp)),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(headline, style = VisorType.title, color = headlineColor)
                VisorButton(
                    label = "[ X ]",
                    accent = VisorColors.TextDim,
                    onClick = onDismiss,
                    modifier = Modifier.width(42.dp).height(22.dp),
                )
            }
            VisorText(
                if (bloodless) {
                    "СЕКТОР ${report.battleId.take(16).uppercase(Locale.US)} · СОПРОТИВЛЕНИЯ НЕ ОБНАРУЖЕНО"
                } else {
                    "БОЙ ${report.battleId.take(16).uppercase(Locale.US)} · РАУНДЫ: ${report.spaceRounds} КОСМ. / ${report.groundRounds} НАЗ."
                },
                                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            if (!report.isPlanetCaptured) {
                // Планета не была захвачена — сводка говорит об этом прямо.
                VisorText(
                    when {
                        report.homeSystemProtected ->
                            "ПЛАНЕТА НЕ ЗАХВАЧЕНА · РОДНАЯ СИСТЕМА ЗАЩИЩЕНА"
                        noLandingTroops -> "ПЛАНЕТА НЕ ЗАХВАЧЕНА · ДЕСАНТ НЕ ВЫСАЖЕН"
                        playerWon -> "ПЛАНЕТА НЕ ЗАХВАЧЕНА · ОРБИТУ УДЕРЖАЛ ГАРНИЗОН"
                        else -> "ПЛАНЕТА НЕ ЗАХВАЧЕНА · АТАКА ОТБИТА"
                    },
                    style = VisorType.micro,
                    color = VisorColors.ProgressDefender,
                    maxLines = 2,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    VisorText("ПОТЕРИ АТАКУЮЩЕГО", style = VisorType.micro, color = VisorColors.ProgressAttack)
                    if (report.attackerLosses.totalUnits == 0) {
                        VisorText("Без потерь", style = VisorType.micro, color = VisorColors.TextDim)
                    } else {
                        report.attackerLosses.ships.forEach { (ship, count) ->
                            VisorText("${ship.hull.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                        report.attackerLosses.troops.forEach { (troop, count) ->
                            VisorText("${troop.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    VisorText("ПОТЕРИ ЗАЩИТНИКА", style = VisorType.micro, color = VisorColors.ProgressDefender)
                    if (report.defenderLosses.totalUnits == 0) {
                        VisorText("Без потерь", style = VisorType.micro, color = VisorColors.TextDim)
                    } else {
                        report.defenderLosses.ships.forEach { (ship, count) ->
                            VisorText("${ship.hull.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                        report.defenderLosses.troops.forEach { (troop, count) ->
                            VisorText("${troop.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                        if (report.defenderLosses.orbitalDefenseUnits > 0) {
                            VisorText("Турели: -${report.defenderLosses.orbitalDefenseUnits}", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                    }
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            VisorText("ТРОФЕИ И НАГРАДЫ (НАЧИСЛЕНО)", style = VisorType.micro, color = VisorColors.VesperaAccent)
            val loot = report.lootedResources
            val hasRewards = loot.metal > 0.5 || loot.gas > 0.5 || loot.crystals > 0.5 || report.rewardVoidCores > 0
            if (hasRewards) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (loot.metal > 0.5) VisorText("+${formatAmount(loot.metal)} MTL", style = VisorType.label, color = VisorColors.TextPrimary)
                    if (loot.gas > 0.5) VisorText("+${formatAmount(loot.gas)} GAS", style = VisorType.label, color = VisorColors.TextPrimary)
                    if (loot.crystals > 0.5) VisorText("+${formatAmount(loot.crystals)} CRY", style = VisorType.label, color = VisorColors.TextPrimary)
                    if (report.rewardVoidCores > 0) VisorText("+${report.rewardVoidCores} VC", style = VisorType.label, color = VisorColors.VesperaAccent)
                }
            } else {
                VisorText("Ресурсы не захвачены", style = VisorType.micro, color = VisorColors.TextDim)
            }

            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VisorButton(
                    label = "ЗАКРЫТЬ",
                    accent = VisorColors.TextDim,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(26.dp),
                )
            }
                }
            }
        }
    }
}

private fun hasGroundAssault(replay: BattleReplay): Boolean {
    return replay.report.events.any { it is PhaseTransition && it.newPhase == BattlePhase.GROUND_ASSAULT } ||
        replay.report.groundRounds > 0 ||
        (replay.report.isPlanetCaptured &&
            (replay.report.survivingAttackerTroops.isNotEmpty() ||
                replay.report.attackerLosses.troops.isNotEmpty()))
}

@Composable
private fun GroundAssaultPanel(
    replay: BattleReplay,
    share: Float,
    modifier: Modifier = Modifier,
) {
    val report = replay.report
    val hasAttackerTroops = report.survivingAttackerTroops.isNotEmpty() || report.attackerLosses.troops.isNotEmpty()
    if (!hasAttackerTroops) return
    val latestGroundProgress = report.events.filterIsInstance<GroundProgress>().maxByOrNull { it.timestampMs }
    val atkTroops = report.survivingAttackerTroops.values.sum() + report.attackerLosses.troops.values.sum()
    val defTroops = report.survivingDefenderTroops.values.sum() + report.defenderLosses.troops.values.sum()
    val atkShips = report.survivingAttackerShips.values.sum() + report.attackerLosses.ships.values.sum()
    val defShips = report.survivingDefenderShips.values.sum() + report.defenderLosses.ships.values.sum()
    val defTurrets = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits
    val sectors = latestGroundProgress?.sectorsTotal ?: 5
    val animatedShare by animateFloatAsState(targetValue = share.coerceIn(0f, 1f), animationSpec = tween(700), label = "groundShare")
    val captured = latestGroundProgress?.sectorsCaptured?.coerceIn(0, sectors)
        ?: (animatedShare * sectors).roundToInt().coerceIn(0, sectors)
    val transition = rememberInfiniteTransition(label = "groundAssault")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Restart),
        label = "groundSweep",
    )

    Column(
        modifier
            .width(250.dp)
            .background(VisorColors.Panel.copy(alpha = 0.90f))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VisorText("GROUND ASSAULT // HOLO-TABLE", style = VisorType.label, color = VisorColors.TextPrimary)
        VisorText("Тактический стол: захват секторов", style = VisorType.micro, color = VisorColors.TextDim)
        Spacer(Modifier.height(2.dp))
        Canvas(Modifier.fillMaxWidth().height(92.dp)) {
            val w = size.width
            val h = size.height
            val cell = 18.dp.toPx()
            val cols = (w / cell).toInt().coerceAtLeast(6)
            val rows = (h / cell).toInt().coerceAtLeast(4)
            // Surface grid / relief.
            for (x in 0..cols) {
                drawLine(
                    color = VisorColors.Hairline.copy(alpha = 0.35f),
                    start = Offset(x * cell, 0f),
                    end = Offset(x * cell, h),
                    strokeWidth = 0.6.dp.toPx(),
                )
            }
            for (y in 0..rows) {
                drawLine(
                    color = VisorColors.Hairline.copy(alpha = 0.35f),
                    start = Offset(0f, y * cell),
                    end = Offset(w, y * cell),
                    strokeWidth = 0.6.dp.toPx(),
                )
            }
            // Relief contour around the centre.
            drawOval(
                color = VisorColors.AegisAccent.copy(alpha = 0.18f),
                topLeft = Offset(w * 0.18f, h * 0.18f),
                size = Size(w * 0.64f, h * 0.64f),
                style = Stroke(1.2.dp.toPx()),
            )
            // Capture lane and markers.
            val laneY = h * 0.5f
            drawLine(
                color = VisorColors.ProgressDefender.copy(alpha = 0.5f),
                start = Offset(10.dp.toPx(), laneY),
                end = Offset(w - 10.dp.toPx(), laneY),
                strokeWidth = 1.4.dp.toPx(),
            )
            val spacing = (w - 20.dp.toPx()) / (sectors - 1).coerceAtLeast(1)
            for (i in 0 until sectors) {
                val x = 10.dp.toPx() + spacing * i
                val color = if (i < captured) VisorColors.ProgressAttack else VisorColors.ProgressDefender
                // Tank/mech forward markers (attacker).
                if (i <= captured) {
                    drawRoundRect(
                        color = VisorColors.ProgressAttack.copy(alpha = 0.85f),
                        topLeft = Offset(x - 5.dp.toPx(), laneY - 16.dp.toPx()),
                        size = Size(10.dp.toPx(), 8.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx()),
                    )
                }
                // Infantry/support markers follow behind.
                if (i >= captured - 1 && i <= captured + 1) {
                    drawCircle(
                        color = VisorColors.AegisAccent.copy(alpha = 0.8f),
                        radius = 3.dp.toPx(),
                        center = Offset(x, laneY + 12.dp.toPx()),
                    )
                }
                drawCircle(color = color.copy(alpha = 0.28f), radius = 10.dp.toPx(), center = Offset(x, laneY))
                drawCircle(color = color, radius = 6.dp.toPx(), center = Offset(x, laneY), style = Stroke(1.2.dp.toPx()))
                drawCircle(color = Color.White, radius = 1.8.dp.toPx(), center = Offset(x, laneY))
            }
            // Animated vanguard and trailing infantry.
            val laneWidth = w - 20.dp.toPx()
            val vanguardX = 10.dp.toPx() + laneWidth * animatedShare
            drawRoundRect(
                color = VisorColors.ProgressAttack.copy(alpha = 0.95f),
                topLeft = Offset(vanguardX - 7.dp.toPx(), laneY - 20.dp.toPx()),
                size = Size(14.dp.toPx(), 10.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            drawCircle(
                color = VisorColors.AegisAccent.copy(alpha = 0.9f),
                radius = 4.dp.toPx(),
                center = Offset(vanguardX - 16.dp.toPx(), laneY + 14.dp.toPx()),
            )
            drawCircle(
                color = VisorColors.AegisAccent.copy(alpha = 0.9f),
                radius = 4.dp.toPx(),
                center = Offset(vanguardX - 28.dp.toPx(), laneY + 14.dp.toPx()),
            )
            // Cover markers behind infantry.
            for (i in 0..2) {
                val coverX = vanguardX - 42.dp.toPx() + i * 12.dp.toPx()
                drawRoundRect(
                    color = VisorColors.TextDim.copy(alpha = 0.35f),
                    topLeft = Offset(coverX, laneY + 20.dp.toPx()),
                    size = Size(8.dp.toPx(), 6.dp.toPx()),
                    cornerRadius = CornerRadius(1.dp.toPx()),
                )
            }
            // Sweeping assault highlight.
            drawCircle(
                color = VisorColors.ProgressAttack.copy(alpha = 0.25f + 0.25f * sweep),
                radius = (12.dp.toPx() + 6.dp.toPx() * sweep),
                center = Offset(vanguardX, laneY),
                style = Stroke(1.6.dp.toPx()),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            VisorText("ЗАХВАЧЕНО $captured/$sectors", style = VisorType.micro, color = VisorColors.ProgressAttack)
            VisorText("ПРОГРЕСС ${(animatedShare * 100f).roundToInt()}%", style = VisorType.micro, color = VisorColors.TextDim)
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(VisorColors.Hairline)) {
            Box(Modifier.fillMaxWidth(animatedShare.coerceIn(0f, 1f)).height(3.dp).background(VisorColors.ProgressAttack))
        }
        Spacer(Modifier.height(2.dp))
        VisorText("АТАКА: $atkShips кор. · $atkTroops дес.", style = VisorType.micro, color = VisorColors.ProgressAttack)
        VisorText("ОБОРОНА: $defShips кор. · $defTroops дес. · $defTurrets тур.", style = VisorType.micro, color = VisorColors.ProgressDefender)
    }
}

/**
 * Computes attacker/defender balance at [playbackMs] directly from CombatEngine's
 * maneuvers, ShieldImpact and UnitDestroyed events.
 */
private fun computeBattleProgressAt(replay: BattleReplay, playbackMs: Long): BattleProgressMetrics {
    val report = replay.report
    val events = report.events

    val squadSide = mutableMapOf<String, BattleSide>()
    val squadShipType = mutableMapOf<String, ShipType?>()
    events.filterIsInstance<SquadManeuver>().forEach { m ->
        squadSide[m.squadId] = m.side
        squadShipType[m.squadId] = m.shipType
    }

    val initAttacker = sideStrength(
        report.survivingAttackerShips,
        report.attackerLosses.ships,
        report.survivingAttackerTroops,
        report.attackerLosses.troops,
        orbitalTurrets = 0,
    ).coerceAtLeast(1.0)
    val initDefender = sideStrength(
        report.survivingDefenderShips,
        report.defenderLosses.ships,
        report.survivingDefenderTroops,
        report.defenderLosses.troops,
        orbitalTurrets = report.defenderLosses.orbitalDefenseUnits + report.survivingDefenderTurrets,
    ).coerceAtLeast(1.0)

    var lostAttacker = 0.0
    var lostDefender = 0.0
    var attackerShield = 1f
    var defenderShield = 1f
    var currentPhase = BattlePhase.ORBITAL_BATTLE

    events.forEach { ev ->
        if (ev.timestampMs > playbackMs) return@forEach
        when (ev) {
            is PhaseTransition -> currentPhase = ev.newPhase
            is ShieldImpact -> {
                val side = inferSide(ev.targetSquadId, squadSide)
                val ratio = ev.remainingShieldRatio.toFloat().coerceIn(0f, 1f)
                if (side == BattleSide.ATTACKER) attackerShield = ratio else defenderShield = ratio
            }
            is UnitDestroyed -> {
                val fade = ((playbackMs - ev.timestampMs).toFloat() / 220f).coerceIn(0.15f, 1f)
                val unitHp = squadShipType[ev.squadId]?.stats?.hp
                    ?: if (ev.squadId.contains("orbital_defense")) 400.0 else 120.0
                val lostValue = unitHp * ev.unitsLost * fade
                if (inferSide(ev.squadId, squadSide) == BattleSide.ATTACKER) {
                    lostAttacker += lostValue
                } else {
                    lostDefender += lostValue
                }
            }
            else -> Unit
        }
    }

    val atkPower = (initAttacker - lostAttacker).coerceAtLeast(0.0) * (0.72 + 0.28 * attackerShield)
    val defPower = (initDefender - lostDefender).coerceAtLeast(0.0) * (0.72 + 0.28 * defenderShield)
    val total = (atkPower + defPower).coerceAtLeast(1.0)
    val share = (atkPower / total).toFloat().coerceIn(0.04f, 0.96f)

    val phaseText = if (currentPhase == BattlePhase.GROUND_ASSAULT) "GROUND ASSAULT" else "ORBITAL ENGAGEMENT"
    return BattleProgressMetrics(
        attackerShare = share,
        phaseLabel = phaseText,
    )
}

private fun inferSide(squadId: String, known: Map<String, BattleSide>): BattleSide {
    known[squadId]?.let { return it }
    if (squadId.startsWith("defender") || squadId.contains("kryos")) return BattleSide.DEFENDER
    return BattleSide.ATTACKER
}

/** Sum of remaining and lost units as an initial-strength baseline. */
private fun sideStrength(
    survivingShips: Map<ShipType, Int>,
    lostShips: Map<ShipType, Int>,
    survivingTroops: Map<TroopType, Int>,
    lostTroops: Map<TroopType, Int>,
    orbitalTurrets: Int,
): Double {
    var total = orbitalTurrets * 400.0
    survivingShips.forEach { (ship, count) ->
        total += ship.stats.hp * count
    }
    lostShips.forEach { (ship, count) ->
        total += ship.stats.hp * count
    }
    survivingTroops.forEach { (_, count) ->
        total += 100.0 * count
    }
    lostTroops.forEach { (_, count) ->
        total += 100.0 * count
    }
    return total
}
