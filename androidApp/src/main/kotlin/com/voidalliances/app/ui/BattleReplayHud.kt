package com.voidalliances.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.model.Faction

/** Вкладки тактического экрана: чистый отчёт и 2D-голографическая запись. */
private enum class ReplayTab(val title: String) {
    REPORT("ОТЧЁТ"),
    RECORD("ЗАПИСЬ")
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
                    durationMs = duration,
                    visualOrbitalDurationMs = visualOrbitalDurationMs,
                    outcome = outcome,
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

@Composable
private fun RecordTab(
    report: BattleReport,
    playbackMs: Long,
    visualPlaybackMs: Long,
    durationMs: Long,
    visualOrbitalDurationMs: Long,
    outcome: String,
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
    val isFinished = visualPlaybackMs >= durationMs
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
        val unitLabel = if (inGround) "ЕД." else "КОР."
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
        // [V70b] Финальный штамп исхода поверх голограммы при `t >= duration` (0 аллокаций в DrawScope).
        if (isFinished) {
            val stampLabel = when (outcome) {
                "ПОБЕДА" -> "ПОБЕДА"
                "ПОРАЖЕНИЕ" -> "ПОРАЖЕНИЕ"
                "НИЧЬЯ" -> "НИЧЬЯ"
                else -> outcome
            }
            val stampColor = when (outcome) {
                "ПОБЕДА" -> VisorColors.Gas
                "ПОРАЖЕНИЕ" -> VisorColors.Danger
                else -> VisorColors.Warning
            }
            val stampShape = remember { RoundedCornerShape(6.dp) }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(VisorColors.BgDeep.copy(alpha = 0.86f), stampShape)
                    .border(1.4.dp, stampColor.copy(alpha = 0.90f), stampShape)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                VisorText(
                    stampLabel,
                    style = VisorType.title,
                    color = stampColor,
                    maxLines = 1,
                )
                VisorText(
                    "АТАКА ${balance.attackerLeft} $unitLabel · ПОТЕРИ ПРОТИВНИКА ${balance.defenderLost}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                )
            }
        }
        // Нижняя строка: потери и состояние сторон по таймлайну (в финале правая сводка всегда сохраняется).
        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(
                "АТАКА ${balance.attackerLeft} $unitLabel · ПОТЕРИ ${balance.attackerLost}",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
            val defenderSummary = when {
                isSpaceAnomaly -> "ЦЕЛИ ${balance.defenderLeft} КОР. · ПОТЕРИ ${balance.defenderLost}"
                else -> "ОБОРОНА ${balance.defenderLeft} $unitLabel · ПОТЕРИ ${balance.defenderLost}"
            }
            VisorText(
                defenderSummary,
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        }
    }
}
