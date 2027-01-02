package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.combat.BattleCosmetics
import com.voidalliances.core.combat.BattleLosses
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BuildingDamageReport
import com.voidalliances.core.combat.GroundSectorId
import com.voidalliances.core.combat.GroundSectorReport
import com.voidalliances.core.combat.GroundSectorStatus
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType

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
    // [V70d] Храним прогресс в `MutableLongState` и НЕ читаем его в теле `BattleReplayScreen`,
    // чтобы покадровый тик перерисовывал только фазу Draw голограммы/скраббера.
    val playbackMsState = remember(replay) { mutableLongStateOf(0L) }
    var paused by remember(replay) { mutableStateOf(false) }
    var speed by remember(replay) { mutableIntStateOf(1) }
    // [V62e-6a] Тикер идёт только на вкладке `ЗАПИСЬ`: пока открыт `ОТЧЁТ`,
    // время стоит на 0:00 и не доигрывает реплей в фоне.
    var recordTabActive by remember(replay) { mutableStateOf(false) }
    val currentOnExit by rememberUpdatedState(onExit)

    // [V70d] Плавный vsync-цикл с честным потолком FPS (60 Плавный / 30 Эконом)
    // и полной остановкой (0% CPU) в паузе и на финальном кадре `t >= duration`.
    LaunchedEffect(replay, paused, speed, recordTabActive) {
        if (!recordTabActive || paused) return@LaunchedEffect
        if (playbackMsState.longValue >= duration) {
            paused = true
            return@LaunchedEffect
        }
        var lastFrameNs = 0L
        var lastPublishNs = 0L
        var pendingRealMs = 0L
        while (playbackMsState.longValue < duration) {
            withFrameNanos { frameNs ->
                val targetFps = if (PlanetLightSettings.renderProfile == PlanetLightSettings.RENDER_PROFILE_ECONOMY) {
                    30
                } else {
                    60
                }
                val minIntervalNs = (1_000_000_000L / targetFps) - 1_500_000L
                if (lastFrameNs != 0L) {
                    val dtMs = ((frameNs - lastFrameNs) / 1_000_000L).coerceIn(0L, 100L)
                    pendingRealMs += dtMs
                }
                lastFrameNs = frameNs
                if (pendingRealMs > 0L && (lastPublishNs == 0L || (frameNs - lastPublishNs) >= minIntervalNs)) {
                    val next = (playbackMsState.longValue + pendingRealMs * speed).coerceAtMost(duration)
                    playbackMsState.longValue = next
                    pendingRealMs = 0L
                    lastPublishNs = frameNs
                }
            }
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
                playbackMsProvider = { playbackMsState.longValue },
                accent = accent,
                attackerFaction = attackerFaction,
                speed = speed,
                paused = paused,
                onSpeedChange = { speed = it },
                onPauseToggle = {
                    // [V62e-7a] Доигранный реплей Play запускает с начала.
                    if (playbackMsState.longValue >= duration) {
                        playbackMsState.longValue = 0L
                        paused = false
                    } else {
                        paused = !paused
                    }
                },
                onSkip = currentOnExit,
                localPlayerId = localPlayerId,
                onSeek = { target ->
                    val clamped = target.coerceIn(0L, duration)
                    playbackMsState.longValue = clamped
                    if (clamped < duration) paused = false
                },
                onStepSeek = { target ->
                    paused = true
                    playbackMsState.longValue = target.coerceIn(0L, duration)
                },
                onRecordTabActiveChange = { active -> recordTabActive = active },
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            )
        }
    }
}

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
