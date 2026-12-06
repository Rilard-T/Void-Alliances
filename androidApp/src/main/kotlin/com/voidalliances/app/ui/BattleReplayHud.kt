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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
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
    val report = replay.report
    val latestGroundProgress = report.events.filterIsInstance<GroundProgress>().maxByOrNull { it.timestampMs }
    val atkTroops = report.survivingAttackerTroops.values.sum() + report.attackerLosses.troops.values.sum()
    val defTroops = report.survivingDefenderTroops.values.sum() + report.defenderLosses.troops.values.sum()
    val atkShips = report.survivingAttackerShips.values.sum() + report.attackerLosses.ships.values.sum()
    val defShips = report.survivingDefenderShips.values.sum() + report.defenderLosses.ships.values.sum()
    val defTurrets = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits
    val sectors = (latestGroundProgress?.sectorsTotal ?: 3).coerceIn(3, 5)
    val animatedShare by animateFloatAsState(targetValue = metrics.attackerShare.coerceIn(0f, 1f), animationSpec = tween(700), label = "groundShare")
    val captured = when {
        latestGroundProgress != null -> latestGroundProgress.sectorsCaptured.coerceIn(0, sectors)
        report.isPlanetCaptured -> sectors
        hasGroundAssault(replay) -> (animatedShare * sectors).roundToInt().coerceIn(0, sectors)
        else -> 0
    }
    val transition = rememberInfiniteTransition(label = "groundAssault")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Restart),
        label = "groundSweep",
    )

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Верхняя полоса баланса сил
        VisorPanel(
            accent = accent,
            containerAlpha = 0.94f,
            chamfer = 6.dp,
            consumeClicks = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val atkPct = (metrics.attackerShare * 100f).roundToInt().coerceIn(0, 100)
            val defPct = 100 - atkPct
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    VisorIcon(
                        imageVector = VisorIcons.factionEmblem(attackerFaction),
                        tint = VisorColors.ProgressAttack,
                        size = 12.dp,
                    )
                    VisorText(
                        "ATTACKER $atkPct%",
                        style = VisorType.micro,
                        color = VisorColors.ProgressAttack,
                    )
                }
                VisorBadge(text = metrics.phaseLabel, color = accent)
                VisorText(
                    "DEFENDER $defPct%",
                    style = VisorType.micro,
                    color = VisorColors.ProgressDefender,
                )
            }
            Spacer(Modifier.height(4.dp))
            val atkWeight = metrics.attackerShare.coerceIn(0.01f, 0.99f)
            Row(Modifier.fillMaxWidth().height(4.dp)) {
                Box(Modifier.fillMaxHeight().weight(atkWeight).background(VisorColors.ProgressAttack))
                Box(Modifier.fillMaxHeight().weight(1f - atkWeight).background(VisorColors.ProgressDefender))
            }
        }

        // Центр: 2D-схема секторов боя (слева) и тактическая сводка потерь (справа)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VisorPanel(
                accent = accent,
                containerAlpha = 0.94f,
                chamfer = 8.dp,
                consumeClicks = true,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier.weight(1.15f).fillMaxHeight(),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText("HOLO-TABLE // 2D-СХЕМА СЕКТОРОВ", style = VisorType.label, color = VisorColors.TextPrimary)
                    VisorBadge(text = "$captured/$sectors", color = VisorColors.ProgressAttack)
                }
                Spacer(Modifier.height(4.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GroundSectorsDiagram(
                        sectorsTotal = sectors,
                        sectorsCaptured = captured,
                        attackerTroopsLabel = "АТАКА: $atkShips кор. · $atkTroops дес.",
                        defenderTroopsLabel = "ОБОРОНА: $defShips кор. · $defTroops дес. · $defTurrets тур.",
                        accent = accent,
                        sweepPhase = sweep,
                        canvasHeightDp = 116,
                    )
                }
            }

            VisorPanel(
                accent = VisorColors.ProgressDefender,
                containerAlpha = 0.94f,
                chamfer = 8.dp,
                consumeClicks = true,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier.weight(0.85f).fillMaxHeight(),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText("ТАКТИЧЕСКАЯ СВОДКА", style = VisorType.label, color = VisorColors.TextPrimary)
                    if (report.isPlanetCaptured) {
                        VisorBadge(text = "! 50% ПОВРЕЖДЕНО", color = VisorColors.ProgressAttack)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisorText(
                        "РАУНДЫ: ${report.spaceRounds} КОСМ. / ${report.groundRounds} НАЗ.",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                    BattleLossesColumn(
                        title = "ПОТЕРИ АТАКУЮЩЕГО",
                        color = VisorColors.ProgressAttack,
                        ships = report.attackerLosses.ships,
                        troops = report.attackerLosses.troops,
                        turretsLost = 0,
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                    BattleLossesColumn(
                        title = "ПОТЕРИ ЗАЩИТНИКА",
                        color = VisorColors.ProgressDefender,
                        ships = report.defenderLosses.ships,
                        troops = report.defenderLosses.troops,
                        turretsLost = report.defenderLosses.orbitalDefenseUnits,
                    )
                }
            }
        }

        // Нижняя панель управления схемой
        VisorPanel(
            accent = accent,
            containerAlpha = 0.94f,
            chamfer = 6.dp,
            consumeClicks = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    "REPLAY // ${report.battleId.take(8).uppercase(Locale.US)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val currentOnSpeedChange by rememberUpdatedState(onSpeedChange)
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
                                .pointerInput(value) { detectTapGestures { currentOnSpeedChange(value) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            VisorText(
                                "${value}x",
                                style = VisorType.micro,
                                color = if (selected) accent else VisorColors.TextDim,
                            )
                        }
                    }
                    VisorButton(
                        label = if (paused) "▶" else "⏸",
                        accent = VisorColors.TextDim,
                        onClick = onPauseToggle,
                        modifier = Modifier.width(28.dp).height(22.dp),
                    )
                }
                VisorButton(
                    label = "К ОТЧЁТУ",
                    accent = VisorColors.ProgressDefender,
                    onClick = onSkip,
                    modifier = Modifier.width(96.dp).height(22.dp),
                )
            }
        }
    }
}

@Composable
private fun BattleLossesColumn(
    title: String,
    color: Color,
    ships: Map<ShipType, Int>,
    troops: Map<TroopType, Int>,
    turretsLost: Int,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        VisorText(title, style = VisorType.micro, color = color)
        if (ships.isEmpty() && troops.isEmpty() && turretsLost <= 0) {
            VisorText("Без потерь", style = VisorType.micro, color = VisorColors.TextDim)
        } else {
            ships.forEach { (ship, count) ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    VisorIcon(VisorIcons.shipSilhouette(ship.hull), tint = color, size = 11.dp)
                    VisorText("${ship.hull.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                }
            }
            troops.forEach { (troop, count) ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    VisorIcon(VisorIcons.troopIcon(troop), tint = color, size = 11.dp)
                    VisorText("${troop.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                }
            }
            if (turretsLost > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = color, size = 11.dp)
                    VisorText("Турели: -$turretsLost", style = VisorType.micro, color = VisorColors.TextPrimary)
                }
            }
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
    // Реплей больше не анимируется в 3D: показываем тактическую 2D-схему секторов.
    val playbackMs = remember(replay) { replay.durationMs.coerceAtLeast(0L) }
    var exited by remember(replay) { mutableStateOf(false) }
    val currentOnExit by rememberUpdatedState(onExit)

    fun finishOnce() {
        if (!exited) {
            exited = true
            currentOnExit()
        }
    }

    BackHandler { finishOnce() }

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

    BackHandler(onBack = onDismiss)

    VisorModalBackdrop(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.zIndex(38f),
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        VisorPanel(
            // Плотная подложка (>= 0.96f) поверх HUD без прокликивания фона.
            accent = headlineColor,
            containerAlpha = 0.97f,
            consumeClicks = true,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = spec.modalMaxWidth)
                .heightIn(max = (maxHeight * 0.90f).coerceAtLeast(220.dp)),
        ) {
            // Закреплённая шапка
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(headline, style = VisorType.title, color = headlineColor, modifier = Modifier.weight(1f))
                VisorButton(
                    label = "[ X ]",
                    accent = VisorColors.TextDim,
                    onClick = onDismiss,
                    modifier = Modifier.width(42.dp).height(22.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            Spacer(Modifier.height(6.dp))

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VisorText(
                    if (bloodless) {
                        "СЕКТОР ${report.battleId.take(16).uppercase(Locale.US)} · СОПРОТИВЛЕНИЯ НЕ ОБНАРУЖЕНО"
                    } else {
                        "БОЙ ${report.battleId.take(16).uppercase(Locale.US)} · РАУНДЫ: ${report.spaceRounds} КОСМ. / ${report.groundRounds} НАЗ."
                    },
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
                if (report.isPlanetCaptured && playerWon) {
                    VisorBadge(
                        text = "! 50% ИНФРАСТРУКТУРА ПОВРЕЖДЕНА ПРИ ЗАХВАТЕ",
                        color = VisorColors.ProgressAttack,
                    )
                }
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
                if (!noLandingTroops || report.groundRounds > 0) {
                    val latestGround = report.events.filterIsInstance<GroundProgress>().maxByOrNull { it.timestampMs }
                    val totalSectors = (latestGround?.sectorsTotal ?: 3).coerceIn(3, 5)
                    val capturedSectors = when {
                        latestGround != null -> latestGround.sectorsCaptured.coerceIn(0, totalSectors)
                        report.isPlanetCaptured -> totalSectors
                        else -> 0
                    }
                    val atkSurviving = report.survivingAttackerTroops.values.sum()
                    val defSurviving = report.survivingDefenderTroops.values.sum()
                    GroundSectorsDiagram(
                        sectorsTotal = totalSectors,
                        sectorsCaptured = capturedSectors,
                        attackerTroopsLabel = "ДЕСАНТ: $atkSurviving",
                        defenderTroopsLabel = "ГАРНИЗОН: $defSurviving",
                        accent = headlineColor,
                        canvasHeightDp = 76,
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        VisorText("ПОТЕРИ АТАКУЮЩЕГО", style = VisorType.micro, color = VisorColors.ProgressAttack)
                        if (report.attackerLosses.totalUnits == 0) {
                            VisorText("Без потерь", style = VisorType.micro, color = VisorColors.TextDim)
                        } else {
                            report.attackerLosses.ships.forEach { (ship, count) ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    VisorIcon(VisorIcons.shipSilhouette(ship.hull), tint = VisorColors.ProgressAttack, size = 11.dp)
                                    VisorText("${ship.hull.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                                }
                            }
                            report.attackerLosses.troops.forEach { (troop, count) ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    VisorIcon(VisorIcons.troopIcon(troop), tint = VisorColors.ProgressAttack, size = 11.dp)
                                    VisorText("${troop.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        VisorText("ПОТЕРИ ЗАЩИТНИКА", style = VisorType.micro, color = VisorColors.ProgressDefender)
                        if (report.defenderLosses.totalUnits == 0) {
                            VisorText("Без потерь", style = VisorType.micro, color = VisorColors.TextDim)
                        } else {
                            report.defenderLosses.ships.forEach { (ship, count) ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    VisorIcon(VisorIcons.shipSilhouette(ship.hull), tint = VisorColors.ProgressDefender, size = 11.dp)
                                    VisorText("${ship.hull.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                                }
                            }
                            report.defenderLosses.troops.forEach { (troop, count) ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    VisorIcon(VisorIcons.troopIcon(troop), tint = VisorColors.ProgressDefender, size = 11.dp)
                                    VisorText("${troop.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                                }
                            }
                            if (report.defenderLosses.orbitalDefenseUnits > 0) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    VisorIcon(VisorIcons.BuildingOrbitalDefense, tint = VisorColors.ProgressDefender, size = 11.dp)
                                    VisorText("Турели: -${report.defenderLosses.orbitalDefenseUnits}", style = VisorType.micro, color = VisorColors.TextPrimary)
                                }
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
                        if (loot.metal > 0.5) VisorText("+${formatAmount(loot.metal)} MTL", style = VisorType.label, color = VisorColors.Metal)
                        if (loot.gas > 0.5) VisorText("+${formatAmount(loot.gas)} GAS", style = VisorType.label, color = VisorColors.Gas)
                        if (loot.crystals > 0.5) VisorText("+${formatAmount(loot.crystals)} CRY", style = VisorType.label, color = VisorColors.Crystals)
                        if (report.rewardVoidCores > 0) VisorText("+${report.rewardVoidCores} VC", style = VisorType.label, color = VisorColors.VoidCores)
                    }
                } else {
                    VisorText("Ресурсы не захвачены", style = VisorType.micro, color = VisorColors.TextDim)
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onWatchReplay != null) {
                    VisorButton(
                        label = "СХЕМА БОЯ",
                        accent = accent,
                        onClick = onWatchReplay,
                        modifier = Modifier.weight(1f).height(26.dp),
                    )
                }
                VisorButton(
                    label = "ЗАКРЫТЬ",
                    accent = VisorColors.TextDim,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(26.dp),
                )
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
    val sectors = (latestGroundProgress?.sectorsTotal ?: 3).coerceIn(3, 5)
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

    VisorPanel(
        modifier = modifier.width(268.dp),
        accent = VisorColors.ProgressAttack,
        containerAlpha = 0.94f,
        chamfer = 6.dp,
        consumeClicks = true,
        contentPadding = PaddingValues(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText("GROUND ASSAULT // HOLO-TABLE", style = VisorType.label, color = VisorColors.TextPrimary)
                VisorBadge(text = "$captured/$sectors", color = VisorColors.ProgressAttack)
            }
            VisorText("2D-схема секторов планеты", style = VisorType.micro, color = VisorColors.TextDim)

            GroundSectorsDiagram(
                sectorsTotal = sectors,
                sectorsCaptured = captured,
                attackerTroopsLabel = "АТАКА: $atkShips кор. · $atkTroops дес.",
                defenderTroopsLabel = "ОБОРОНА: $defShips кор. · $defTroops дес. · $defTurrets тур.",
                accent = VisorColors.ProgressAttack,
                sweepPhase = sweep,
                canvasHeightDp = 96,
            )
        }
    }
}

/**
 * Лёгкая 2D-голограмма секторов боя (A / B / C ...) в чистом Compose Canvas
 * без 3D-рендера боя: используется в `GroundAssaultPanel` и `BattleSummaryDialog`.
 */
@Composable
private fun GroundSectorsDiagram(
    sectorsTotal: Int,
    sectorsCaptured: Int,
    attackerTroopsLabel: String,
    defenderTroopsLabel: String,
    accent: Color,
    sweepPhase: Float = 0f,
    canvasHeightDp: Int = 84,
) {
    val count = sectorsTotal.coerceIn(3, 5)
    val captured = sectorsCaptured.coerceIn(0, count)
    val fraction = captured.toFloat() / count.toFloat()
    val sectorLabels = listOf("A", "B", "C", "D", "E").take(count)

    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(canvasHeightDp.dp)) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f
            val radius = (minOf(w, h) * 0.42f).coerceAtLeast(18.dp.toPx())

            // Тактическая сетка
            val step = 16.dp.toPx()
            var gx = step
            while (gx < w) {
                drawLine(VisorColors.Hairline.copy(alpha = 0.25f), Offset(gx, 0f), Offset(gx, h), 0.5.dp.toPx())
                gx += step
            }
            var gy = step
            while (gy < h) {
                drawLine(VisorColors.Hairline.copy(alpha = 0.25f), Offset(0f, gy), Offset(w, gy), 0.5.dp.toPx())
                gy += step
            }

            // Внешнее орбитальное кольцо и диск планеты
            drawCircle(
                color = accent.copy(alpha = 0.16f),
                radius = radius * 1.15f,
                center = Offset(cx, cy),
                style = Stroke(1.dp.toPx()),
            )

            val sweepDeg = 360f / count
            for (i in 0 until count) {
                val startDeg = -90f + i * sweepDeg
                val isCaptured = i < captured
                val sectorColor = if (isCaptured) VisorColors.ProgressAttack else VisorColors.ProgressDefender
                drawArc(
                    color = sectorColor.copy(alpha = if (isCaptured) 0.30f else 0.14f),
                    startAngle = startDeg + 2f,
                    sweepAngle = sweepDeg - 4f,
                    useCenter = true,
                    topLeft = Offset(cx - radius, cy - radius),
                    size = Size(radius * 2f, radius * 2f),
                )
                drawArc(
                    color = sectorColor.copy(alpha = 0.85f),
                    startAngle = startDeg + 2f,
                    sweepAngle = sweepDeg - 4f,
                    useCenter = false,
                    topLeft = Offset(cx - radius, cy - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(1.6.dp.toPx()),
                )

                // Линия границы сектора
                val rad = startDeg * PI.toFloat() / 180f
                drawLine(
                    color = VisorColors.Hairline.copy(alpha = 0.7f),
                    start = Offset(cx, cy),
                    end = Offset(cx + cos(rad) * radius, cy + sin(rad) * radius),
                    strokeWidth = 0.9.dp.toPx(),
                )

                // Узел сектора на дуге
                val midRad = (startDeg + sweepDeg * 0.5f) * PI.toFloat() / 180f
                val nodeCenter = Offset(cx + cos(midRad) * (radius * 0.62f), cy + sin(midRad) * (radius * 0.62f))
                drawCircle(color = sectorColor, radius = 3.2.dp.toPx(), center = nodeCenter)
                drawCircle(color = Color.White, radius = 1.2.dp.toPx(), center = nodeCenter)
            }

            // Внутренний командный узел
            drawCircle(color = VisorColors.Panel, radius = radius * 0.24f, center = Offset(cx, cy))
            drawCircle(color = accent.copy(alpha = 0.8f), radius = radius * 0.24f, center = Offset(cx, cy), style = Stroke(1.dp.toPx()))

            // Импульс сканера при активной анимации штурма
            if (sweepPhase > 0f) {
                drawCircle(
                    color = accent.copy(alpha = (1f - sweepPhase) * 0.35f),
                    radius = radius * (0.28f + 0.88f * sweepPhase),
                    center = Offset(cx, cy),
                    style = Stroke(1.2.dp.toPx()),
                )
            }
        }

        // Подписи секторов A / B / C ...
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            sectorLabels.forEachIndexed { idx, code ->
                val isCaptured = idx < captured
                VisorBadge(
                    text = "СЕКТОР $code",
                    color = if (isCaptured) VisorColors.ProgressAttack else VisorColors.ProgressDefender,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        VisorSegmentedBar(
            fraction = fraction,
            fillColor = VisorColors.ProgressAttack,
            trackColor = VisorColors.ProgressDefender.copy(alpha = 0.25f),
            segments = count * 2,
            height = 4.dp,
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(attackerTroopsLabel, style = VisorType.micro, color = VisorColors.ProgressAttack)
            VisorText(defenderTroopsLabel, style = VisorType.micro, color = VisorColors.ProgressDefender)
        }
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
