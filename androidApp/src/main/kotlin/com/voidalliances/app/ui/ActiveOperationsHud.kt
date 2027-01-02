package com.voidalliances.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.voidalliances.app.ui.hud.LocalHudTuner
import com.voidalliances.core.model.MissionRules
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.ui.hud.ChamferedPanelShape
import com.voidalliances.app.ui.hud.HudChip
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudPressSurface
import com.voidalliances.app.ui.hud.HudTokens
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.summarizeBarracksQueue
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.raid.RaidIntel
import java.util.Locale

private data class ActiveOperationEntry(
    val key: String,
    /** [V63h] Ключ текущей фазы/цикла операции для чистого сброса `VisorProgressBar` при переходе фаз. */
    val phaseKey: String = "",
    val tag: String,
    val tagColor: Color,
    val icon: ImageVector?,
    val title: String,
    val status: String,
    /** [V64a-01] Локальное время завершения (`Готово в HH:MM` / `Завтра в HH:MM`). */
    val etaClock: String? = null,
    /** [V27-06] Состав операции: флагман/корабли/груз или оценка угрозы. */
    val detail: String? = null,
    /** [V70c] Компактная 1-строчная подстрока трофеев/груза на борту возвращающегося флота. */
    val cargoSubline: String? = null,
    val cargoSublineColor: Color = VisorColors.Gas,
    val progress: Float? = null,
    val actionLabel: String? = null,
    val actionShowVcIcon: Boolean = false,
    val actionEnabled: Boolean = false,
    val accent: Color,
    val onAction: () -> Unit = {},
    val recallLabel: String? = null,
    val onRecall: () -> Unit = {},
    /** [V63h] Переход и фокус камеры на активную миссию флота с закрытием попапа операций. */
    val onFocus: (() -> Unit)? = null,
)

/**
 * Collapsible Active Operations HUD showing live base constructions, shipyard/barracks queues,
 * and all fleet missions (transports, scouts, attacks, raids) with route, countdown, and [ЗАБРАТЬ] action.
 */
@Composable
fun ActiveOperationsHud(
    state: GameState,
    now: Long,
    accent: Color,
    onSpeedUpBuilding: (planetId: String, slotId: Int) -> Unit,
    onSpeedUpShipOrder: (planetId: String, orderId: String) -> Unit,
    onSpeedUpTroopOrder: (planetId: String, orderId: String) -> Unit,
    onCollectMission: (missionId: String) -> Unit,
    onSpeedUpOrbitalDefenseOrder: (planetId: String, orderId: String) -> Unit = { _, _ -> },
    /**
     * Ручной отзыв флота домой (кнопка [ВЕРНУТЬ] в строке миссии).
     * Сервер снимает миссию и возвращает корабли/десант/груз на базу.
     */
    onCancelMission: (missionId: String) -> Unit = {},
    /** [V63h] Фокус камеры на активной миссии флота из панели `ОПЕРАЦИИ`. */
    onFocusMission: ((missionId: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    /**
     * Необязательный потолок высоты; при `Dp.Unspecified` высоту регулирует
     * родительский `Column` через `weight(1f, fill = false)`.
     */
    contentMaxHeight: Dp = Dp.Unspecified,
    forceCollapse: Boolean = false,
    /**
     * Чип в нижнем левом углу HUD: раскрытый список операций рендерится ВЫШЕ
     * чипа, чтобы панель не уходила за нижний край экрана.
     */
    anchorBottom: Boolean = false,
    /**
     * Оформление HUD v2.1: чип `ОПЕРАЦИИ · N` рисуется компонентом `HudChip`,
     * панель ограничена `470 dp`. По умолчанию false — экраны «База» и «Галактика»
     * остаются на прежнем визорном чипе.
     */
    hudStyle: Boolean = false,
    /**
     * [V41a] Внешнее управление раскрытием: кнопка `ОПЕРАЦИИ · N` живёт в новом
     * нижнем доке, а сама панель остаётся здесь. `null` — старое поведение.
     */
    expandedOverride: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    /** [V41a] Скрыть встроенный чип: в `V41` его заменяет кнопка дока. */
    showChip: Boolean = true,
    /** [V41a] Сообщает наружу число операций для кнопки дока. */
    onOperationCountChange: ((Int) -> Unit)? = null,
) {
    // По умолчанию список операций свёрнут в компактную кнопку `OPS · N`,
    // чтобы не загромождать карту системы и галактики.
    var expandedLocal by remember { mutableStateOf(false) }
    val expanded = expandedOverride ?: expandedLocal
    fun setExpanded(value: Boolean) {
        expandedLocal = value
        onExpandedChange?.invoke(value)
    }
    LaunchedEffect(forceCollapse) {
        if (forceCollapse) setExpanded(false)
    }

    val isPanelVisible = expanded && !forceCollapse
    // [V67d] В свёрнутом состоянии считаем только лёгкие счётчики и флаг угрозы
    // без построения строк операций, `Calendar` и `RaidIntel.report`.
    val planetOpsCount = remember(state.planets, state.player.id) {
        var count = 0
        state.planets.forEach { planet ->
            if (planet.ownerId == state.player.id) {
                count += planet.slots.count { it.isUpgrading }
                count += planet.shipBuildQueue.size
                if (planet.troopBuildQueue.isNotEmpty()) {
                    count += summarizeBarracksQueue(planet.troopBuildQueue, 0L).size
                }
                count += planet.orbitalDefenseBuildQueue.size
            }
        }
        count
    }
    val pendingRaidCount = remember(state.activeRaids, now) {
        if (state.activeRaids.isEmpty()) 0 else state.activeRaids.count { it.arrivesAt > now }
    }
    val hasThreat = pendingRaidCount > 0
    val totalOps = pendingRaidCount + planetOpsCount + state.fleets.size
    val currentOnOperationCountChange by rememberUpdatedState(onOperationCountChange)
    // [V67d] Уведомляем док строго при реальном изменении числа операций, не на каждый рекомпоз.
    LaunchedEffect(totalOps) {
        currentOnOperationCountChange?.invoke(totalOps)
    }

    // Полный `buildList` строим строго при раскрытой панели (`expanded && !forceCollapse`).
    val operations = if (!isPanelVisible) {
        emptyList()
    } else {
        val ownPlanets = state.planets.filter { it.ownerId == state.player.id }
        val pendingRaids = state.activeRaids.filter { it.arrivesAt > now }.sortedBy { it.arrivesAt }
        // Ступень разведки налётов: таймер открывается со среднего сканера,
        // сила и состав — только с высокого ([RaidIntel]).
        val raidScannerLevel = RaidIntel.empireScannerLevel(state.planets, state.player.id)
        val speedupRules = state.balanceConfig.speedup
        // [V65h-1] Единый источник настенного времени для `Готово в HH:mm`: считаем строго
        // от `remainingMs` относительно локального `System.currentTimeMillis()`, чтобы
        // сдвиг серверного `state.serverTimestamp` (ускорение/таймскип) не давал `+5ч`.
        val wallNowMs = System.currentTimeMillis()
        buildList {
        // 0. Incoming pirate raids
        pendingRaids.forEach { raid ->
            val planetName = state.planet(raid.targetPlanetId)?.name?.uppercase(Locale.US) ?: "ПЛАНЕТА"
            val intel = RaidIntel.report(
                raid = raid,
                scannerLevel = raidScannerLevel,
                now = now,
                planetName = state.planet(raid.targetPlanetId)?.name,
            )
            val arrivalText = intel.etaMs
                ?.let { "ПРИБЫТИЕ · ${formatDuration(it)}" }
                ?: "ПРИБЫТИЕ · СРОК НЕИЗВЕСТЕН"
            val isAiAllianceRaid = raid.attackerKind == RaidAttackerKind.AI_ALLIANCE
            val attackerLabel = intel.attackerLabel.ifBlank { raid.attackerLabel.ifBlank { "ПИРАТЫ" } }
            add(
                ActiveOperationEntry(
                    key = "raid_${raid.id}",
                    tag = "НАЛЁТ",
                    tagColor = VisorColors.PirateRaid,
                    icon = VisorIcons.FactionPirates,
                    title = if (isAiAllianceRaid) {
                        "$attackerLabel → $planetName · ${intel.powerLabel}"
                    } else {
                        "$planetName · ${intel.powerLabel}"
                    },
                    status = arrivalText,
                    etaClock = intel.etaMs?.let { formatCompletionClock(it, wallNowMs).ifEmpty { null } },
                    detail = intel.compositionLabel
                        ?: if (isAiAllianceRaid) {
                            "$attackerLabel · Оценка угрозы: ${intel.powerLabel}"
                        } else {
                            "Оценка угрозы: ${intel.powerLabel}"
                        },
                    accent = VisorColors.PirateRaid,
                ),
            )
        }

        // 1. Base constructions
        ownPlanets.forEach { planet ->
            val techLabLevel = planet.slots
                .filter { it.type == BuildingType.TECH_LAB }
                .maxOfOrNull { it.effectiveLevel } ?: 0
            planet.slots.filter { it.isUpgrading }.forEach { slot ->
                val complete = slot.upgradeCompletesAt ?: now
                val rem = (complete - now).coerceAtLeast(0L)
                val totalMs = slot.type?.let { type ->
                    Economy.upgradeDurationSeconds(
                        type = type,
                        currentLevel = slot.level,
                        hqLevel = planet.hqLevel,
                        techLabLevel = techLabLevel,
                        techTree = state.techTree,
                    ).coerceAtLeast(1L) * 1000L
                } ?: 1_000L
                val progress = (1f - rem.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                val cost = speedupRules.costForMs(rem, SpeedupKind.STANDARD, totalMs)
                add(
                    ActiveOperationEntry(
                        key = "upg_${planet.id}_${slot.slotId}",
                        phaseKey = "${slot.level}_$complete",
                        tag = "СТРОЙ",
                        tagColor = VisorColors.VesperaAccent,
                        icon = slot.type?.let { VisorIcons.buildingIcon(it) },
                        title = "${slot.type?.let(::shortName) ?: "УЧАСТОК"} УР.${slot.level + 1} · ${planet.name.uppercase(Locale.US)}",
                        status = formatDuration(rem),
                        etaClock = formatCompletionClock(rem, wallNowMs).ifEmpty { null },
                        progress = progress,
                        actionLabel = formatSpeedupLabel(cost, compact = true),
                        actionShowVcIcon = cost > 0L,
                        actionEnabled = state.player.voidCores >= cost,
                        accent = if (cost > 0L) VisorColors.VoidCores else accent,
                        onAction = { onSpeedUpBuilding(planet.id, slot.slotId) },
                    ),
                )
            }

            // 2. Shipyard orders (последовательная очередь Верфи)
            planet.shipBuildQueue.forEachIndexed { idx, order ->
                val rem = (order.completesAt - now).coerceAtLeast(0L)
                val orderDurationMs = (
                    Economy.shipBuildSeconds(order.shipType, techLabLevel) *
                        order.remainingCount.toLong() * 1000L
                    ).coerceAtLeast(1_000L)
                val prevCompletesAt = planet.shipBuildQueue.getOrNull(idx - 1)?.completesAt
                val orderStartAt = prevCompletesAt ?: (order.completesAt - orderDurationMs)
                val progress = when {
                    now <= orderStartAt -> 0f
                    now >= order.completesAt -> 1f
                    else -> ((now - orderStartAt).toFloat() / (order.completesAt - orderStartAt).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                }
                val cost = speedupRules.costForMs(rem, SpeedupKind.STANDARD, orderDurationMs)
                add(
                    ActiveOperationEntry(
                        key = "ship_${planet.id}_${order.orderId}",
                        phaseKey = "${order.remainingCount}_${order.completesAt}",
                        tag = "ВЕРФЬ",
                        tagColor = accent,
                        icon = VisorIcons.shipSilhouette(order.shipType.hull),
                        title = "${order.shipType.hull.displayName} ×${order.remainingCount} · ${planet.name.uppercase(Locale.US)}",
                        status = formatDuration(rem),
                        etaClock = formatCompletionClock(rem, wallNowMs).ifEmpty { null },
                        progress = progress,
                        actionLabel = formatSpeedupLabel(cost, compact = true),
                        actionShowVcIcon = cost > 0L,
                        actionEnabled = state.player.voidCores >= cost,
                        accent = if (cost > 0L) VisorColors.VoidCores else accent,
                        onAction = { onSpeedUpShipOrder(planet.id, order.orderId) },
                    ),
                )
            }

            // 3. Barracks orders (последовательная очередь Казарм) —
            // [V65h-2] схлопываем одинаковые заказы через `summarizeBarracksQueue`:
            // 4 заказа «Пехота ×5» показываются одной строкой «Пехота ×20 · MM:SS».
            val sortedTroops = planet.troopBuildQueue.sortedBy { it.completesAt }
            summarizeBarracksQueue(planet.troopBuildQueue, now).forEach { group ->
                val ordersOfType = sortedTroops.filter { it.troopType == group.troopType }
                val firstOrder = ordersOfType.firstOrNull()
                val lastOrder = ordersOfType.lastOrNull()
                val unitSec = (TroopCatalog.buildSeconds(group.troopType).toDouble() / (1.0 + 0.1 * techLabLevel))
                    .toLong()
                    .coerceAtLeast(1L)
                val orderDurationMs = (
                    unitSec * (firstOrder?.remainingCount ?: group.count).toLong() * 1000L
                    ).coerceAtLeast(1_000L)
                val groupTotalMs = ordersOfType.sumOf { o ->
                    unitSec * o.remainingCount.toLong() * 1000L
                }.coerceAtLeast(1_000L)
                val firstCompletesAt = firstOrder?.completesAt ?: now
                val groupEndsAt = lastOrder?.completesAt ?: firstCompletesAt
                val rem = (firstCompletesAt - now).coerceAtLeast(0L)
                val groupRemainingMs = (groupEndsAt - now).coerceAtLeast(0L)
                val groupStartAt = (groupEndsAt - groupTotalMs).coerceAtMost(firstCompletesAt)
                val progress = when {
                    now <= groupStartAt -> 0f
                    now >= groupEndsAt -> 1f
                    else -> ((now - groupStartAt).toFloat() / (groupEndsAt - groupStartAt).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                }
                val cost = firstOrder?.let {
                    speedupRules.costForMs(rem, SpeedupKind.STANDARD, orderDurationMs)
                } ?: 0L
                if (firstOrder != null) {
                    add(
                        ActiveOperationEntry(
                            key = "troop_${planet.id}_${group.troopType.name}",
                            phaseKey = "${group.count}_$groupEndsAt",
                            tag = "КАЗАРМЫ",
                            tagColor = accent,
                            icon = VisorIcons.troopIcon(group.troopType),
                            title = "${group.troopType.displayName} ×${group.count} · ${planet.name.uppercase(Locale.US)}",
                            status = formatDuration(groupRemainingMs),
                            etaClock = formatCompletionClock(groupRemainingMs, wallNowMs).ifEmpty { null },
                            progress = progress,
                            actionLabel = formatSpeedupLabel(cost, compact = true),
                            actionShowVcIcon = cost > 0L,
                            actionEnabled = state.player.voidCores >= cost,
                            accent = if (cost > 0L) VisorColors.VoidCores else accent,
                            onAction = { onSpeedUpTroopOrder(planet.id, firstOrder.orderId) },
                        ),
                    )
                }
            }

            // 4. Orbital defense turret queue (ПВО)
            val orbitalLevel = planet.slots
                .firstOrNull { it.type == BuildingType.ORBITAL_DEFENSE }
                ?.level
                ?.coerceAtLeast(1) ?: 1
            planet.orbitalDefenseBuildQueue.forEachIndexed { idx, order ->
                val rem = (order.completesAt - now).coerceAtLeast(0L)
                val orderDurationMs = (
                    Economy.orbitalDefenseBuildSeconds(orbitalLevel, order.remainingCount, state.techTree) * 1000L
                    ).coerceAtLeast(1_000L)
                val prevCompletesAt = planet.orbitalDefenseBuildQueue.getOrNull(idx - 1)?.completesAt
                val orderStartAt = prevCompletesAt ?: (order.completesAt - orderDurationMs)
                val progress = when {
                    now <= orderStartAt -> 0f
                    now >= order.completesAt -> 1f
                    else -> ((now - orderStartAt).toFloat() / (order.completesAt - orderStartAt).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                }
                val cost = speedupRules.costForMs(rem, SpeedupKind.STANDARD, orderDurationMs)
                add(
                    ActiveOperationEntry(
                        key = "aa_${planet.id}_${order.orderId}",
                        phaseKey = "${order.remainingCount}_${order.completesAt}",
                        tag = "ПВО",
                        tagColor = accent,
                        icon = VisorIcons.buildingIcon(BuildingType.ORBITAL_DEFENSE),
                        title = "Турели ПВО ×${order.remainingCount} · ${planet.name.uppercase(Locale.US)}",
                        status = formatDuration(rem),
                        etaClock = formatCompletionClock(rem, wallNowMs).ifEmpty { null },
                        progress = progress,
                        actionLabel = formatSpeedupLabel(cost, compact = true),
                        actionShowVcIcon = cost > 0L,
                        actionEnabled = state.player.voidCores >= cost,
                        accent = if (cost > 0L) VisorColors.VoidCores else accent,
                        onAction = { onSpeedUpOrbitalDefenseOrder(planet.id, order.orderId) },
                    ),
                )
            }
        }

        // 5. Active fleets (transports, scouts, attacks, PvE raids, returning)
        state.fleets.forEach { mission ->
            val originName = state.planet(mission.originPlanetId)?.name?.uppercase(Locale.US) ?: "ПЛАНЕТА"
            val targetName = localizedMissionTargetName(state, mission)?.uppercase(Locale.US)
                ?: mission.missionType.displayName.uppercase(Locale.US)
            val isArrived = mission.status == MissionStatus.ARRIVED
            val isReturning = mission.status == MissionStatus.RETURNING
            val targetAnomaly = mission.targetAnomalyId?.let { state.anomaly(it) }
            val isPeacefulAnomaly = targetAnomaly?.isPeaceful == true ||
                (mission.targetAnomalyId != null && mission.missionType == MissionType.SPY)
            val isFlagshipRelocation = mission.missionType == MissionType.DEPLOY &&
                MissionRules.hasFlagship(mission.ships)
            val orbitProcedureMs = MissionRules.orbitProcedureMs(mission, state.balanceConfig)
            val effectiveArrived = isArrived || (
                mission.status == MissionStatus.IN_TRANSIT &&
                    now >= mission.arrivalTime &&
                    !isFlagshipRelocation &&
                    orbitProcedureMs > 0L
                )
            val orbitEndsAt = if (isArrived && mission.orbitEndsAt > 0L) {
                mission.orbitEndsAt
            } else {
                mission.arrivalTime + orbitProcedureMs
            }
            val effectiveReturning = isReturning || (effectiveArrived && orbitEndsAt > 0L && now >= orbitEndsAt)
            val showArrived = effectiveArrived && !effectiveReturning
            val ceilMs: (Long) -> Long = { raw -> ((raw.coerceAtLeast(1L) + 999L) / 1000L) * 1000L }
            val orbitRemaining = ceilMs(orbitEndsAt - now)
            val route = if (effectiveReturning) "$targetName → $originName" else "$originName → $targetName"
            // [V62e-4c] Приписка «(БЕЗ ДЕСАНТА)» нужна только наземному штурму
            // планеты без войск. Чисто космические миссии и цитадели её не получают.
            val spaceOnlyMission = mission.targetCitadelId != null || mission.targetAnomalyId != null
            val noGroundForce = mission.missionType == MissionType.ATTACK &&
                !spaceOnlyMission &&
                !mission.hasGroundAssaultForce
            val tag = when {
                showArrived -> "ОРБИТА"
                effectiveReturning -> "ВОЗВР"
                mission.targetAnomalyId != null && isPeacefulAnomaly -> "РАЗВЕДКА"
                mission.targetAnomalyId != null -> "РЕЙД"
                else -> when (mission.missionType) {
                    MissionType.ATTACK -> "АТАКА"
                    MissionType.TRANSPORT -> "ГРУЗ"
                    MissionType.DEPLOY -> "ПЕРЕБРОС"
                    MissionType.COLONIZE -> "КОЛОНИЯ"
                    MissionType.SPY -> "РАЗВЕДКА"
                }
            }
            val peacefulMission = isPeacefulAnomaly || when (mission.missionType) {
                MissionType.TRANSPORT, MissionType.SPY,
                MissionType.DEPLOY, MissionType.COLONIZE -> true
                MissionType.ATTACK -> false
            }
            val tagColor = when {
                showArrived -> VisorColors.AegisAccent
                effectiveReturning -> accent
                peacefulMission -> accent
                else -> VisorColors.Warning
            }
            val missionIcon = when {
                mission.targetAnomalyId != null && isPeacefulAnomaly -> VisorIcons.Radar
                mission.targetAnomalyId != null -> VisorIcons.Crosshair
                mission.missionType == MissionType.TRANSPORT -> VisorIcons.CargoContainer
                mission.missionType == MissionType.SPY -> VisorIcons.Radar
                mission.missionType == MissionType.DEPLOY -> VisorIcons.EscortShip
                mission.missionType == MissionType.COLONIZE -> VisorIcons.NavBase
                mission.missionType == MissionType.ATTACK -> VisorIcons.Crosshair
                else -> mission.ships.keys.firstOrNull()?.hull?.let { VisorIcons.shipSilhouette(it) }
            }
            val missionPhaseKey = when {
                showArrived -> "ARRIVED_$orbitEndsAt"
                effectiveReturning -> "RETURNING_${mission.arrivalTime}"
                else -> "${mission.status.name}_${mission.departureTime}_${mission.arrivalTime}"
            }
            val flightProgress = when {
                showArrived -> {
                    val orbitStart = mission.arrivalTime
                    val orbitTotalMs = (orbitEndsAt - orbitStart).coerceAtLeast(1L)
                    ((now - orbitStart).toFloat() / orbitTotalMs.toFloat()).coerceIn(0f, 1f)
                }
                effectiveReturning && !isReturning -> 0f
                else -> {
                    val totalFlightMs = (mission.arrivalTime - mission.departureTime).coerceAtLeast(1L)
                    ((now - mission.departureTime).toFloat() / totalFlightMs.toFloat()).coerceIn(0f, 1f)
                }
            }
            val boostRemainingMs = if (isArrived) (mission.orbitEndsAt - now).coerceAtLeast(0L) else 0L
            // [V65h-2] Полная длительность фазы для правила `> 2 мин`.
            val missionPhaseTotalMs = if (isArrived) {
                (orbitEndsAt - mission.arrivalTime).coerceAtLeast(1L)
            } else {
                (mission.arrivalTime - mission.departureTime).coerceAtLeast(1L)
            }
            val boostCost = if (isArrived) {
                speedupRules.costForMs(boostRemainingMs, SpeedupKind.MISSION, missionPhaseTotalMs)
            } else {
                0L
            }
            // [V27-06] Краткий состав операции: флагман, корабли, десант и груз.
            val shipTotal = mission.ships.values.sum()
            val troopTotal = mission.troops.values.sum()
            val cargoUnits = (
                mission.cargo.metal + mission.cargo.gas + mission.cargo.crystals
                ).toLong()
            val isTrophyReturn = mission.targetAnomalyId != null ||
                mission.targetCitadelId != null ||
                mission.missionType == MissionType.ATTACK ||
                mission.missionType == MissionType.SPY
            val cargoParts = buildList {
                if (mission.cargo.metal > Resources.EPSILON) add("${formatAmount(mission.cargo.metal)} MTL")
                if (mission.cargo.gas > Resources.EPSILON) add("${formatAmount(mission.cargo.gas)} GAS")
                if (mission.cargo.crystals > Resources.EPSILON) add("${formatAmount(mission.cargo.crystals)} CRY")
            }
            val cargoSubline = if (effectiveReturning && cargoParts.isNotEmpty()) {
                val label = if (isTrophyReturn) "Трофеи на борту" else "Груз на борту"
                "$label: ${cargoParts.joinToString(" · ")}"
            } else {
                null
            }
            val composition = buildList {
                if (shipTotal > 0) add("Корабли: $shipTotal")
                if (troopTotal > 0) add("десант: $troopTotal")
                if (cargoSubline == null && cargoUnits > 0L) add("груз: $cargoUnits")
            }.joinToString(" · ")
            val etaRemMs = when {
                showArrived -> orbitRemaining
                effectiveReturning && !isReturning ->
                    ceilMs((mission.arrivalTime - mission.departureTime).coerceAtLeast(1_000L))
                else -> ceilMs(mission.arrivalTime - now)
            }
            add(
                ActiveOperationEntry(
                    key = "fleet_${mission.missionId}",
                    phaseKey = missionPhaseKey,
                    tag = tag,
                    tagColor = tagColor,
                    icon = missionIcon,
                    title = if (noGroundForce) "$route (БЕЗ ДЕСАНТА)" else route,
                    status = if (showArrived) {
                        // [V62e-4c] Понятная фаза ожидания на орбите.
                        val phase = if (mission.missionType == MissionType.ATTACK && !isPeacefulAnomaly) {
                            "ПОДГОТОВКА К БОЮ"
                        } else {
                            "ОРБИТАЛЬНАЯ ПРОЦЕДУРА"
                        }
                        "$phase · ${formatDuration(orbitRemaining)}"
                    } else if (effectiveReturning && !isReturning) {
                        formatDuration(ceilMs((mission.arrivalTime - mission.departureTime).coerceAtLeast(1_000L)))
                    } else {
                        formatDuration(ceilMs(mission.arrivalTime - now))
                    },
                    etaClock = formatCompletionClock(etaRemMs, wallNowMs).ifEmpty { null },
                    detail = composition.ifEmpty { null },
                    cargoSubline = cargoSubline,
                    cargoSublineColor = if (isTrophyReturn) VisorColors.Gas else VisorColors.AccentHighlight,
                    progress = flightProgress,
                    actionLabel = if (isArrived) {
                        // [V62e-4c] Обработчик `collectMission` досрочно завершает
                        // орбитальную процедуру (бесплатно или за VC), поэтому
                        // подпись говорит прямо, что делает кнопка.
                        // [V65h-2] Кнопка однозначно говорит о своём действии:
                        // `collectMission` досрочно завершает орбитальную процедуру и выдаёт результат.
                        when {
                            mission.missionType == MissionType.SPY && boostRemainingMs <= 0L ->
                                "ЗАБРАТЬ ОТЧЁТ"
                            boostRemainingMs <= 0L -> "К РЕЗУЛЬТАТУ"
                            boostCost > 0L -> "УСКОРИТЬ ($boostCost VC)"
                            else -> "БЕСПЛАТНО"
                        }
                    } else {
                        null
                    },
                    actionShowVcIcon = isArrived && boostCost > 0L,
                    actionEnabled = !isArrived || state.player.voidCores >= boostCost,
                    recallLabel = if (!isArrived && !isReturning) "ВЕРНУТЬ" else null,
                    onRecall = { onCancelMission(mission.missionId) },
                    accent = if (boostCost > 0L) VisorColors.VoidCores else VisorColors.AegisAccent,
                    onAction = { onCollectMission(mission.missionId) },
                    onFocus = if (onFocusMission != null) {
                        {
                            setExpanded(false)
                            onFocusMission(mission.missionId)
                        }
                    } else {
                        null
                    },
                ),
            )
        }
        }
    }

    Column(
        modifier = modifier.wrapContentSize(if (anchorBottom) Alignment.BottomStart else Alignment.TopStart),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        val currentExpanded by rememberUpdatedState(expanded)

        // [VISOR] Компактный скошенный чип `ОПЕРАЦИИ · N`.
        @Composable
        fun OperationsChip() {
        if (hudStyle) {
            HudChip(
                text = "Операции ·",
                accent = totalOps.toString(),
                badge = when {
                    hasThreat -> HudColors.Alert
                    totalOps > 0 -> HudColors.Warning
                    else -> null
                },
                active = expanded,
                onClick = { setExpanded(!currentExpanded) },
            )
            return
        }
        VisorChip(
            label = if (expanded) "ОПЕРАЦИИ · $totalOps ▴" else "ОПЕРАЦИИ · $totalOps ▾",
            selected = expanded,
            onClick = { setExpanded(!currentExpanded) },
            accent = if (hasThreat) VisorColors.PirateRaid else accent,
            enabled = true,
            leading = if (totalOps > 0) {
                {
                    // [V26-05] Оранжевая точка активных операций; красная — только
                    // при реальном налёте.
                    Box(
                        Modifier
                            .size(5.dp)
                            .background(if (hasThreat) VisorColors.PirateRaid else VisorColors.Warning, CircleShape),
                    )
                }
            } else {
                null
            },
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
            modifier = Modifier
                .widthIn(min = 104.dp, max = 168.dp)
                .heightIn(min = 24.dp),
            shape = remember { VisorCapsuleShape(5.dp) },
        )
        }

        @Composable
        fun OperationsPanel() {
        if (expanded && !forceCollapse) {
            // [A1-fix] Ноль операций: вместо пустого тёмного блока — одна
            // компактная строка «Нет активных операций».
            // [V62a] Новый HUD: широкая комфортная панель в спокойном стиле
            // (`#07131E` alpha 0.92, скошенный угол, стальной кант `#3D5B70`).
            if (hudStyle) {
                OperationsHudWindow(
                    totalOps = totalOps,
                    operations = operations,
                    anchorBottom = anchorBottom,
                    onClose = { setExpanded(false) },
                )
                return
            }
            if (operations.isEmpty()) {
                Row(
                    Modifier
                        .background(
                            VisorColors.Panel.copy(alpha = 0.62f),
                            remember { VisorCapsuleShape(5.dp) },
                        )
                        .border(
                            1.dp,
                            VisorColors.AccentPrimary.copy(alpha = 0.35f),
                            remember { VisorCapsuleShape(5.dp) },
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "Нет активных операций",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 1,
                    )
                }
                return
            }
            val tuner = LocalHudTuner.current
            // [V33-08] Окно `ОПЕРАЦИИ` в едином стиле Visor HUD v2.2:
            // единая скошенная шапка `VisorModalHeader` с кнопкой закрытия >= 40 dp.
            VisorPanel(
                modifier = if (hudStyle) {
                    Modifier.widthIn(min = 340.dp, max = 500.dp).heightIn(max = 270.dp)
                } else {
                    Modifier.widthIn(min = 300.dp, max = 380.dp).heightIn(max = 270.dp)
                },
                accent = VisorColors.AccentPrimary,
                containerAlpha = 0.97f,
                chamfer = 8.dp,
                consumeClicks = true,
                contentPadding = PaddingValues(10.dp),
            ) {
                CompositionLocalProvider(
                    LocalVisorModalBodyScale provides tuner.panelBodyTextScale.coerceIn(0.4f, 2.5f),
                ) {
                    VisorModalHeader(
                        title = "ОПЕРАЦИИ · $totalOps",
                        hudIcon = HudIcons.Tasks,
                        accent = VisorColors.AccentPrimary,
                        onClose = { setExpanded(false) },
                    )

                    val resolvedMaxHeight = if (contentMaxHeight != Dp.Unspecified) {
                        contentMaxHeight.coerceAtMost(if (hudStyle) 216.dp else 236.dp)
                    } else {
                        if (hudStyle) 216.dp else 236.dp
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .heightIn(max = resolvedMaxHeight)
                            .scrollEdgeFade()
                            .verticalScroll(rememberScrollState(), reverseScrolling = false)
                            .padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (operations.isEmpty()) {
                            // Короткое аккуратное состояние вместо громоздкой пустоты.
                            VisorText(
                                "Активных операций сейчас нет",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        } else {
                            operations.forEach { op ->
                                key(op.key, op.phaseKey) {
                                    OperationRow(
                                        tag = op.tag,
                                        tagColor = op.tagColor,
                                        icon = op.icon,
                                        title = op.title,
                                        status = op.status,
                                        etaClock = op.etaClock,
                                        detail = op.detail,
                                        cargoSubline = op.cargoSubline,
                                        cargoSublineColor = op.cargoSublineColor,
                                        progress = op.progress,
                                        actionLabel = op.actionLabel,
                                        actionShowVcIcon = op.actionShowVcIcon,
                                        actionEnabled = op.actionEnabled,
                                        recallLabel = op.recallLabel,
                                        onRecall = op.onRecall,
                                        accent = op.accent,
                                        onAction = op.onAction,
                                        onFocus = op.onFocus,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        if (anchorBottom) {
            OperationsPanel()
            if (showChip) OperationsChip()
        } else {
            if (showChip) OperationsChip()
            OperationsPanel()
        }
    }
}

@Composable
private fun OperationRow(
    tag: String,
    tagColor: Color,
    title: String,
    status: String,
    /** [V64a-01] Локальное время завершения (`Готово в HH:MM` / `Завтра в HH:MM`). */
    etaClock: String? = null,
    /** [V27-06] Краткий состав операции или оценка угрозы. */
    detail: String? = null,
    /** [V70c] Компактная 1-строчная подстрока трофеев/груза на борту возвращающегося флота. */
    cargoSubline: String? = null,
    cargoSublineColor: Color = VisorColors.Gas,
    actionLabel: String?,
    actionEnabled: Boolean,
    accent: Color,
    onAction: () -> Unit,
    /** Необязательная тактическая иконка операции (`VisorIcons`). */
    icon: ImageVector? = null,
    /** Доля прогресса стройки / очереди / полёта `0..1`. */
    progress: Float? = null,
    /** Показывать иконку VC на кнопке ускорения (при цене > 0). */
    actionShowVcIcon: Boolean = false,
    /** Вторая кнопка (ручной отзыв флота); null — не показывать. */
    recallLabel: String? = null,
    onRecall: () -> Unit = {},
    /** [V63h] Фокус камеры на флоте по клику на строку или иконку прицела. */
    onFocus: (() -> Unit)? = null,
) {
    VisorPanelShell(
        accent = tagColor,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    if (onFocus != null) {
                        Modifier.pointerInput(title, status) { detectTapGestures { onFocus() } }
                    } else {
                        Modifier
                    },
                ),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                VisorIcon(imageVector = icon, tint = tagColor, size = 12.dp)
            }
            VisorBadge(text = tag, color = tagColor)
            // [V33-08] Крупнее и контрастнее: название операции, цель и
            // налёты читаются на 800×360 при `1.0f` и `1.3f`.
            VisorText(
                title,
                style = VisorType.telemetry,
                color = VisorColors.TextPrimary,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
            if (onFocus != null) {
                val focusShape = remember { RoundedCornerShape(4.dp) }
                HudPressSurface(
                    onClick = onFocus,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(focusShape)
                        .background(VisorColors.BgDeep.copy(alpha = 0.72f), focusShape)
                        .border(0.9.dp, VisorColors.AccentPrimary.copy(alpha = 0.55f), focusShape),
                    contentAlignment = Alignment.Center,
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.Crosshair,
                        tint = VisorColors.AccentPrimary,
                        size = 13.dp,
                    )
                }
            }
        }
        if (detail != null) {
            // Состав операции: флагман/корабли/груз или оценка угрозы рейда.
            VisorText(
                detail,
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (cargoSubline != null) {
            VisorText(
                cargoSubline,
                style = VisorType.micro,
                color = cargoSublineColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (progress != null) {
            VisorProgressBar(
                fraction = progress.coerceIn(0f, 1f),
                fillColor = tagColor,
                height = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Крупный читаемый таймер (`MM:SS` / `HH:MM`) и спокойная подпись времени завершения.
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                VisorText(
                    status,
                    style = VisorType.label.copy(
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (
                        status.startsWith("ПОДГОТОВКА К БОЮ") ||
                        status.startsWith("ОРБИТАЛЬНАЯ ПРОЦЕДУРА")
                    ) tagColor else VisorColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!etaClock.isNullOrEmpty()) {
                    VisorText(
                        etaClock,
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (recallLabel != null) {
                // [V65d-2] Компактная кнопка отзыва справа с двухшаговой защитой от случайного тапа при скролле.
                SafeFleetRecallControl(onConfirmRecall = onRecall)
            }
            if (actionLabel != null) {
                VisorSecondaryButton(
                    label = actionLabel,
                    accent = VisorColors.AccentPrimary,
                    enabled = actionEnabled,
                    leading = if (actionShowVcIcon) {
                        { HudGlyph(HudIcons.Core, 11.dp, VisorColors.VoidCores) }
                    } else {
                        null
                    },
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.widthIn(min = 86.dp).heightIn(min = 38.dp),
                )
            }
        }
    }
}

// ---------- [V62a] Окно `ОПЕРАЦИИ` в стиле нового HUD ----------

private val OPS_PANEL_TOP = Color(0xFF0B1C2B)
private val OPS_PANEL_BOTTOM = Color(0xFF07131E)
private val OPS_STEEL_EDGE = Color(0xFF3D5B70)
private val OPS_ROW_BG = Color(0xFF0B1B2A)

/**
 * [V62a] Широкая панель `ОПЕРАЦИИ · N`: `~56%` ширины и до `65–72%` высоты
 * экрана. Выводит ВСЕ активные операции в `LazyColumn` без жёстких лимитов,
 * чтобы сразу были видны 4–6 строк.
 *
 * Оболочка — плотное тёмное стекло `#07131E` (`alpha 0.92`) со скошенными
 * углами и спокойной стальной кромкой `#3D5B70` (`alpha 0.40`), без яркой
 * неоново-синей обводки.
 */
@Composable
private fun OperationsHudWindow(
    totalOps: Int,
    operations: List<ActiveOperationEntry>,
    anchorBottom: Boolean,
    onClose: () -> Unit,
) {
    // [V62d-3] Панель прижата к левому нижнему углу: контейнер не имеет
    // обработчиков касаний, поэтому тапы справа от панели проходят на карту.
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomStart,
    ) {
        val panelW = (maxWidth * 0.56f).coerceIn(300.dp, 460.dp)
        val heightFraction = if (anchorBottom) 0.74f else 0.62f
        val panelMaxH = (maxHeight * heightFraction).coerceAtLeast(200.dp)
        val shape = ChamferedPanelShape(
            topLeft = 14.dp,
            topRight = 4.dp,
            bottomRight = 14.dp,
            bottomLeft = 4.dp,
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .width(panelW)
                .heightIn(max = panelMaxH)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            OPS_PANEL_TOP.copy(alpha = 0.95f),
                            OPS_PANEL_BOTTOM.copy(alpha = 0.92f),
                        ),
                    ),
                )
                .border(1.dp, OPS_STEEL_EDGE.copy(alpha = 0.40f), shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                HudGlyph(HudIcons.Tasks, 18.dp, HudTokens.BorderActive)
                BasicText(
                    text = "ОПЕРАЦИИ · $totalOps",
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        color = HudTokens.TextPrimary,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                )
                val closeShape = ChamferedPanelShape(
                    topLeft = 8.dp,
                    topRight = 2.dp,
                    bottomRight = 8.dp,
                    bottomLeft = 2.dp,
                )
                HudPressSurface(
                    onClick = onClose,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(closeShape)
                        .background(OPS_ROW_BG.copy(alpha = 0.90f), closeShape)
                        .border(1.dp, OPS_STEEL_EDGE.copy(alpha = 0.45f), closeShape),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = "✕",
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HudTokens.TextPrimary,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (operations.isEmpty()) {
                BasicText(
                    text = "Активных операций сейчас нет",
                    style = TextStyle(fontSize = 13.sp, color = HudTokens.TextSecondary),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                )
            } else {
                // Высота по контенту: без пустого "хвоста" после короткой операции.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = (panelMaxH - 62.dp).coerceAtLeast(80.dp))
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    operations.forEach { op ->
                        key(op.key, op.phaseKey) {
                            OperationHudRow(op = op)
                        }
                    }
                }
            }
        }
    }
}

private fun hudOperationTypeTag(tag: String): String = when (tag) {
    "НАЛЁТ" -> "МИССИЯ"
    "АТАКА", "ГРУЗ", "ПЕРЕБРОС", "КОЛОНИЯ", "РАЗВЕДКА", "РЕЙД", "ОРБИТА", "ВОЗВР" -> "ФЛОТ"
    "ИССЛЕД" -> "ИССЛЕД."
    else -> "СТРОЙКА"
}

@Composable
private fun OperationHudRow(op: ActiveOperationEntry) {
    val shape = ChamferedPanelShape(
        topLeft = 8.dp,
        topRight = 2.dp,
        bottomRight = 8.dp,
        bottomLeft = 2.dp,
    )
    val focusAction = op.onFocus
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(OPS_ROW_BG.copy(alpha = 0.78f), shape)
            .border(1.dp, OPS_STEEL_EDGE.copy(alpha = 0.28f), shape)
            .then(
                if (focusAction != null) {
                    Modifier.pointerInput(op.key) { detectTapGestures { focusAction() } }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (op.icon != null) {
                HudGlyph(op.icon, 16.dp, op.tagColor)
            }
            val badgeShape = RoundedCornerShape(3.dp)
            Box(
                Modifier
                    .background(op.tagColor.copy(alpha = 0.16f), badgeShape)
                    .border(1.dp, op.tagColor.copy(alpha = 0.45f), badgeShape)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                BasicText(
                    text = hudOperationTypeTag(op.tag),
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp,
                        color = op.tagColor,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            BasicText(
                text = op.title,
                style = TextStyle(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = HudTokens.TextPrimary,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Column(horizontalAlignment = Alignment.End) {
                BasicText(
                    text = op.status,
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        color = if (
                            op.status.startsWith("ПОДГОТОВКА К БОЮ") ||
                            op.status.startsWith("ОРБИТАЛЬНАЯ ПРОЦЕДУРА")
                        ) op.tagColor else HudTokens.TextPrimary,
                    ),
                    maxLines = 1,
                    softWrap = false,
                )
                if (!op.etaClock.isNullOrEmpty()) {
                    BasicText(
                        text = op.etaClock,
                        style = TextStyle(
                            fontSize = 9.5.sp,
                            fontFeatureSettings = "tnum",
                            color = HudTokens.TextSecondary,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            if (focusAction != null) {
                val targetShape = remember { RoundedCornerShape(4.dp) }
                HudPressSurface(
                    onClick = focusAction,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(targetShape)
                        .background(VisorColors.BgDeep.copy(alpha = 0.72f), targetShape)
                        .border(0.9.dp, VisorColors.AccentPrimary.copy(alpha = 0.55f), targetShape),
                    contentAlignment = Alignment.Center,
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.Crosshair,
                        tint = VisorColors.AccentPrimary,
                        size = 14.dp,
                    )
                }
            }
        }
        if (op.detail != null) {
            BasicText(
                text = op.detail,
                style = TextStyle(fontSize = 10.5.sp, color = HudTokens.TextSecondary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (op.cargoSubline != null) {
            BasicText(
                text = op.cargoSubline,
                style = TextStyle(fontSize = 10.sp, color = op.cargoSublineColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (op.progress != null) {
            VisorProgressBar(
                fraction = op.progress,
                fillColor = op.tagColor,
                height = 4.dp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val recall = op.recallLabel
        val action = op.actionLabel?.replace("УСКОР.", "УСКОРИТЬ")?.replace("ФОРСАЖ", "УСКОРИТЬ")
        if (recall != null || action != null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (recall != null) {
                    // [V65d-2] Компактный отзыв справа с защитой от мисклика при прокрутке списка ОПЕРАЦИИ · N.
                    SafeFleetRecallControl(onConfirmRecall = op.onRecall)
                }
                if (action != null) {
                    HudOperationButton(
                        label = action,
                        enabled = op.actionEnabled,
                        showVc = op.actionShowVcIcon,
                        onClick = op.onAction,
                    )
                }
            }
        }
    }
}

/**
 * [V65d-2] Компактный правый контрол отзыва эскадры с двухшаговым подтверждением (3.5 с):
 * исключает случайный разворот флота одним касанием во время прокрутки списка `ОПЕРАЦИИ · N`.
 */
@Composable
private fun SafeFleetRecallControl(
    onConfirmRecall: () -> Unit,
) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            kotlinx.coroutines.delay(3_500L)
            armed = false
        }
    }
    if (!armed) {
        VisorSecondaryButton(
            label = "↩ ОТОЗВАТЬ",
            accent = VisorColors.BorderStrong,
            labelColor = VisorColors.TextSecondary,
            borderColor = VisorColors.BorderStrong.copy(alpha = 0.75f),
            onClick = { armed = true },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
            modifier = Modifier.heightIn(min = 26.dp),
        )
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorSecondaryButton(
                label = "НЕТ",
                accent = VisorColors.BorderSubtle,
                onClick = { armed = false },
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                modifier = Modifier.heightIn(min = 26.dp),
            )
            VisorDangerButton(
                label = "ВЕРНУТЬ ↩",
                onClick = {
                    armed = false
                    onConfirmRecall()
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                modifier = Modifier.heightIn(min = 26.dp),
            )
        }
    }
}

/** Кнопка операции: `≥ 34 dp`, текст `11.5 sp` в одну строку, спокойное стекло. */
@Composable
private fun HudOperationButton(
    label: String,
    enabled: Boolean,
    showVc: Boolean,
    onClick: () -> Unit,
) {
    val shape = ChamferedPanelShape(
        topLeft = 8.dp,
        topRight = 3.dp,
        bottomRight = 8.dp,
        bottomLeft = 3.dp,
    )
    HudPressSurface(
        onClick = if (enabled) onClick else null,
        modifier = Modifier
            .heightIn(min = 34.dp)
            .widthIn(min = 102.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF14304A).copy(alpha = if (enabled) 0.95f else 0.50f),
                        Color(0xFF0B2236).copy(alpha = if (enabled) 0.95f else 0.50f),
                    ),
                ),
            )
            .border(1.dp, OPS_STEEL_EDGE.copy(alpha = 0.55f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (showVc) {
                HudGlyph(HudIcons.Core, 12.dp, HudTokens.BadgeAmber)
            }
            BasicText(
                text = label.uppercase(),
                style = TextStyle(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp,
                    color = if (enabled) HudTokens.TextPrimary else HudTokens.TextMuted,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
