package com.voidalliances.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.derivedStateOf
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
import com.voidalliances.core.model.Faction

/** Вкладки тактического экрана: чистый отчёт и 2D-голографическая запись. */
private enum class ReplayTab(val title: String) {
    REPORT("ОТЧЁТ"),
    RECORD("ЗАПИСЬ")
}

private val SCRUBBER_TICKS = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
private val SPEED_OPTIONS = intArrayOf(1, 2, 4)

@Composable
fun BattleReplayHud(
    replay: BattleReplay,
    playbackMsProvider: () -> Long,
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
    val tabLabels = remember { tabs.map { it.title to null } }
    // Вкладка `ОТЧЁТ` открывается первой: чистая сводка без плеера.
    var selectedTab by remember(report.battleId) { mutableStateOf(ReplayTab.REPORT) }
    LaunchedEffect(selectedTab) {
        onRecordTabActiveChange(selectedTab == ReplayTab.RECORD)
    }
    val tabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    // [V70d] Все тяжёлые структуры голограммы предвычисляются ровно 1 раз в `remember(replay)`.
    val precomputed = remember(replay) { buildHoloReplayPrecomputed(replay) }
    val duration = precomputed.durationMs
    val outcome = remember(report, localPlayerId) { outcomeLabel(report, localPlayerId) }
    val headlineColor = if (outcome == "ПОРАЖЕНИЕ") VisorColors.Danger else accent
    val totalRounds = (report.spaceRounds + report.groundRounds).coerceAtLeast(1)
    val roundStartsMs = precomputed.roundStartsMs
    val stepSeek = onStepSeek ?: onSeek

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Закреплённая шапка: тип операции, цель и итог. Никаких `BATTLE_...` ID.
        // Не зависит от покадрового `playbackMs` и не рекомпозируется во время проигрывания.
        VisorModalHeader(
            title = report.operationKind.title,
            subtitle = reportHeaderSubtitle(report, outcome),
            hudIcon = HudIcons.Target,
            onClose = onSkip,
            accent = headlineColor,
        )

        // Закреплённая полоса вкладок `ОТЧЁТ` / `ЗАПИСЬ` — вне прокручиваемого контента.
        VisorTabStrip(
            tabs = tabLabels,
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
                    precomputed = precomputed,
                    playbackMsProvider = playbackMsProvider,
                    outcome = outcome,
                    accent = accent,
                    attackerFaction = attackerFaction,
                )
            }
        }

        // Панель воспроизведения строго на вкладке `ЗАПИСЬ`.
        if (selectedTab == ReplayTab.RECORD) {
            ReplayTransport(
                playbackMsProvider = playbackMsProvider,
                durationMs = duration,
                report = report,
                visualGroundStartMs = precomputed.visualGroundStartMs,
                roundStartsMs = roundStartsMs,
                totalRounds = totalRounds,
                accent = accent,
                paused = paused,
                speed = speed,
                onSeekFraction = { fraction -> onSeek((duration * fraction).toLong()) },
                onFirstRound = { stepSeek(roundStartsMs.firstOrNull() ?: 0L) },
                onPrevRound = {
                    val cur = playbackMsProvider()
                    val prevIdx = roundStartsMs.indexOfLast { it < cur - 50L }
                    stepSeek(if (prevIdx >= 0) roundStartsMs[prevIdx] else 0L)
                },
                onNextRound = {
                    val cur = playbackMsProvider()
                    val nextIdx = roundStartsMs.indexOfFirst { it > cur + 50L }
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
 * [V70d] Скраббер читает `playbackMsProvider` строго в фазе Draw (`Canvas`), а часы
 * и номер раунда изолированы через `derivedStateOf` (обновление <= 1 Гц / на смене раунда).
 */
@Composable
private fun ReplayTransport(
    playbackMsProvider: () -> Long,
    durationMs: Long,
    report: BattleReport,
    visualGroundStartMs: Long?,
    roundStartsMs: List<Long>,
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
    val isSpaceAnomaly = remember(report) { report.isSpaceAnomalyBattle() || report.isCitadelRaid() }
    val durationClock = remember(durationMs) { replayClock(durationMs) }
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
            VisorText(
                if (isSpaceAnomaly && report.groundRounds == 0) {
                    "КОСМ. ${report.spaceRounds} Р."
                } else {
                    "КОСМ. ${report.spaceRounds} Р. · НАЗЕМ. ${report.groundRounds} Р."
                },
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
            ReplayClockLabel(
                playbackMsProvider = playbackMsProvider,
                durationClock = durationClock,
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
                val cy = size.height * 0.5f
                val progress = if (durationMs > 0L) {
                    (playbackMsProvider().toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val trackStroke = 2.dp.toPx()
                drawLine(VisorColors.BorderSubtle, Offset(0f, cy), Offset(w, cy), trackStroke)
                drawLine(
                    accent.copy(alpha = 0.90f),
                    Offset(0f, cy),
                    Offset(w * progress, cy),
                    trackStroke,
                )
                // Метка перехода к наземному штурму.
                if (visualGroundStartMs != null && durationMs > 0L) {
                    val gx = (w * (visualGroundStartMs.toFloat() / durationMs.toFloat())).coerceIn(0f, w)
                    val markHalfH = 6.dp.toPx()
                    drawLine(
                        HoloDefenderAlert.copy(alpha = 0.85f),
                        Offset(gx, cy - markHalfH),
                        Offset(gx, cy + markHalfH),
                        1.4.dp.toPx(),
                    )
                }
                val tickHalfH = 4.dp.toPx()
                val tickStroke = 1.dp.toPx()
                val tickColor = VisorColors.TextSecondary.copy(alpha = 0.55f)
                val maxTickX = (w - 0.5f).coerceAtLeast(0f)
                for (i in SCRUBBER_TICKS.indices) {
                    val x = (w * SCRUBBER_TICKS[i]).coerceIn(0f, maxTickX)
                    drawLine(
                        tickColor,
                        Offset(x, cy - tickHalfH),
                        Offset(x, cy + tickHalfH),
                        tickStroke,
                    )
                }
                val head = w * progress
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
            for (i in SPEED_OPTIONS.indices) {
                val value = SPEED_OPTIONS[i]
                VisorTab(
                    label = "${value}×",
                    selected = speed == value,
                    onClick = { onSpeedChange(value) },
                    accent = accent,
                    modifier = Modifier.heightIn(min = 26.dp),
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp),
                )
            }
            ReplayRoundLabel(
                playbackMsProvider = playbackMsProvider,
                roundStartsMs = roundStartsMs,
                totalRounds = totalRounds,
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
private fun ReplayClockLabel(
    playbackMsProvider: () -> Long,
    durationClock: String,
) {
    val wholeSecond by remember(playbackMsProvider) {
        derivedStateOf { (playbackMsProvider() / 1_000L).coerceAtLeast(0L) }
    }
    VisorText(
        "${replayClock(wholeSecond * 1_000L)} / $durationClock",
        style = VisorType.micro,
        color = VisorColors.TextPrimary,
    )
}

@Composable
private fun ReplayRoundLabel(
    playbackMsProvider: () -> Long,
    roundStartsMs: List<Long>,
    totalRounds: Int,
    modifier: Modifier = Modifier,
) {
    val currentRound by remember(playbackMsProvider, roundStartsMs, totalRounds) {
        derivedStateOf {
            val ms = playbackMsProvider()
            (roundStartsMs.indexOfLast { it <= ms + 10L } + 1).coerceIn(1, totalRounds)
        }
    }
    VisorText(
        "РАУНД $currentRound / $totalRounds",
        style = VisorType.micro,
        color = VisorColors.TextPrimary,
        maxLines = 1,
        modifier = modifier,
    )
}

@Composable
private fun RecordTab(
    report: BattleReport,
    precomputed: HoloReplayPrecomputed,
    playbackMsProvider: () -> Long,
    outcome: String,
    accent: Color,
    attackerFaction: Faction,
) {
    val isSpaceAnomaly = remember(report) { report.isSpaceAnomalyBattle() || report.isCitadelRaid() }
    val groundStartMs = precomputed.groundStartMs

    Box(
        Modifier
            .fillMaxSize()
            .background(HoloBgDeep, RoundedCornerShape(4.dp)),
    ) {
        HoloReplayCanvas(
            report = report,
            precomputed = precomputed,
            visualPlaybackMsProvider = playbackMsProvider,
            accent = accent,
            modifier = Modifier.fillMaxSize(),
        )
        RecordTopBarOverlay(
            precomputed = precomputed,
            playbackMsProvider = playbackMsProvider,
            groundStartMs = groundStartMs,
            isSpaceAnomaly = isSpaceAnomaly,
            attackerFaction = attackerFaction,
            accent = accent,
        )
        RecordFinishStampOverlay(
            report = report,
            precomputed = precomputed,
            playbackMsProvider = playbackMsProvider,
            groundStartMs = groundStartMs,
            outcome = outcome,
        )
        RecordBottomBarOverlay(
            report = report,
            precomputed = precomputed,
            playbackMsProvider = playbackMsProvider,
            groundStartMs = groundStartMs,
            isSpaceAnomaly = isSpaceAnomaly,
        )
    }
}

@Composable
private fun BoxScope.RecordTopBarOverlay(
    precomputed: HoloReplayPrecomputed,
    playbackMsProvider: () -> Long,
    groundStartMs: Long?,
    isSpaceAnomaly: Boolean,
    attackerFaction: Faction,
    accent: Color,
) {
    val phaseCode by remember(precomputed, playbackMsProvider, groundStartMs) {
        derivedStateOf {
            if (groundStartMs == null) {
                0
            } else {
                val eff = precomputed.toEffectiveMs(playbackMsProvider())
                when {
                    eff < groundStartMs -> 0
                    eff - groundStartMs <= 1_800L -> 2
                    else -> 1
                }
            }
        }
    }
    val inGround = phaseCode != 0
    val transitionFlash = phaseCode == 2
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
}

@Composable
private fun BoxScope.RecordFinishStampOverlay(
    report: BattleReport,
    precomputed: HoloReplayPrecomputed,
    playbackMsProvider: () -> Long,
    groundStartMs: Long?,
    outcome: String,
) {
    val isFinished by remember(precomputed, playbackMsProvider) {
        derivedStateOf { playbackMsProvider() >= precomputed.durationMs }
    }
    if (!isFinished) return
    val finalBalance = remember(report, precomputed) {
        forceBalanceAt(report, precomputed.rawDurationMs)
    }
    val inGroundAtEnd = groundStartMs != null && precomputed.rawDurationMs >= groundStartMs
    val unitLabel = if (inGroundAtEnd) "ЕД." else "КОР."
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
            "АТАКА ${finalBalance.attackerLeft} $unitLabel · ПОТЕРИ ПРОТИВНИКА ${finalBalance.defenderLost}",
            style = VisorType.micro,
            color = VisorColors.TextPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun BoxScope.RecordBottomBarOverlay(
    report: BattleReport,
    precomputed: HoloReplayPrecomputed,
    playbackMsProvider: () -> Long,
    groundStartMs: Long?,
    isSpaceAnomaly: Boolean,
) {
    val balanceStep by remember(precomputed, playbackMsProvider) {
        derivedStateOf {
            precomputed.balanceStepKey(precomputed.toEffectiveMs(playbackMsProvider()))
        }
    }
    val inGround by remember(precomputed, playbackMsProvider, groundStartMs) {
        derivedStateOf {
            groundStartMs != null && precomputed.toEffectiveMs(playbackMsProvider()) >= groundStartMs
        }
    }
    val balance = remember(report, precomputed, balanceStep) {
        val sampleMs = when {
            balanceStep > precomputed.destroyEventTimesMs.size -> precomputed.rawDurationMs
            balanceStep <= 0 -> -1L
            else -> precomputed.destroyEventTimesMs[balanceStep - 1]
        }
        forceBalanceAt(report, sampleMs)
    }
    val unitLabel = if (inGround) "ЕД." else "КОР."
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
