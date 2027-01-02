package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * Компактная тактическая карточка для 3D-фокуса на летящем или патрулирующем миссионном флоте.
 */
@Composable
fun MissionFocusContent(
    state: GameState,
    mission: FleetMission,
    now: Long,
    accent: Color,
    onRecall: () -> Unit,
    onBoost: () -> Unit,
    onReturnToSystem: () -> Unit,
    activeSystemId: String? = null,
) {
    // [V70b] Локальный тик 250 мс: обратный отсчёт гиперперехода и пути обновляется плавно.
    var liveNow by remember(mission.missionId) { mutableStateOf(now) }
    LaunchedEffect(mission.missionId, now, state.timeScale) {
        val baseNow = now
        val startWall = android.os.SystemClock.elapsedRealtime()
        val scale = state.timeScale.coerceAtLeast(0.1)
        liveNow = baseNow
        while (true) {
            val elapsed = (android.os.SystemClock.elapsedRealtime() - startWall).coerceAtLeast(0L)
            liveNow = baseNow + (elapsed * scale).toLong()
            kotlinx.coroutines.delay(250L)
        }
    }
    val originPlanet = state.planet(mission.originPlanetId)
    val originName = originPlanet?.name?.uppercase(Locale.US) ?: "ПЛАНЕТА"
    val targetName = localizedMissionTargetName(state, mission)?.uppercase(Locale.US)
        ?: mission.missionType.displayName.uppercase(Locale.US)
    val originSystemId = originPlanet?.systemId
    val targetSystemId = mission.targetPlanetId?.let { state.planet(it)?.systemId }
        ?: mission.targetAnomalyId?.let { state.anomaly(it)?.systemId }
    val isInterstellar = (originSystemId != null && targetSystemId != null && originSystemId != targetSystemId) ||
        mission.targetCitadelId != null
    val isArrived = mission.status == MissionStatus.ARRIVED
    val isReturning = mission.status == MissionStatus.RETURNING
    val targetAnomaly = mission.targetAnomalyId?.let { state.anomaly(it) }
    val isPeacefulAnomaly = targetAnomaly?.isPeaceful == true ||
        (mission.targetAnomalyId != null && mission.missionType == MissionType.SPY)
    val isFlagshipRelocation = mission.missionType == MissionType.DEPLOY &&
        MissionRules.hasFlagship(mission.ships)
    val orbitProcedureMs = MissionRules.orbitProcedureMs(mission, state.balanceConfig)
    // [V63e] На границе `arrivalTime` / `orbitEndsAt` сразу переходим в следующую
    // фазу без залипания на `00:00` или `ГОТОВО`.
    val effectiveArrived = isArrived || (
        mission.status == MissionStatus.IN_TRANSIT &&
            liveNow >= mission.arrivalTime &&
            !isFlagshipRelocation &&
            orbitProcedureMs > 0L
        )
    val orbitEndsAt = if (isArrived && mission.orbitEndsAt > 0L) {
        mission.orbitEndsAt
    } else {
        mission.arrivalTime + orbitProcedureMs
    }
    val effectiveReturning = isReturning || (effectiveArrived && orbitEndsAt > 0L && liveNow >= orbitEndsAt)
    val showArrived = effectiveArrived && !effectiveReturning
    // [V70b] Межзвёздный гиперпереход (`LEG_FRACTION .. 1 - LEG_FRACTION`) или ожидание
    // входа кораблей в целевую 3D-систему до момента `ВАРП ВХОД` (`1 - LEG_FRACTION`).
    val legDurationMs = (mission.arrivalTime - mission.departureTime).coerceAtLeast(0L)
    val departWarpAtMs = if (isInterstellar && !showArrived && legDurationMs > 0L) {
        WarpJumpWindow.jumpTimeMs(mission, departing = true)
    } else {
        null
    }
    val enterSystemAtMs = if (isInterstellar && !showArrived && legDurationMs > 0L) {
        WarpJumpWindow.jumpTimeMs(mission, departing = false)
    } else {
        null
    }
    val destSystemId = if (effectiveReturning) originSystemId else targetSystemId
    val inDeepHypertransit = departWarpAtMs != null && enterSystemAtMs != null &&
        liveNow >= departWarpAtMs && liveNow < enterSystemAtMs
    val awaitingEntryInViewedSystem = enterSystemAtMs != null &&
        liveNow < enterSystemAtMs &&
        (activeSystemId == null || activeSystemId == destSystemId)
    val showHypertransitBanner = isInterstellar && !showArrived &&
        (inDeepHypertransit || awaitingEntryInViewedSystem)
    val statusBadge = when {
        showArrived -> "НА ОРБИТЕ"
        inDeepHypertransit -> "ГИПЕРПЕРЕХОД"
        effectiveReturning -> "ВОЗВРАТ"
        mission.targetAnomalyId != null && isPeacefulAnomaly -> "РАЗВЕДКА"
        mission.targetAnomalyId != null -> "РЕЙД"
        else -> mission.missionType.displayName.uppercase(Locale.US)
    }
    // Свой и союзный флот (включая ТРАНСПОРТ MK1) всегда в спокойной окраске:
    // тревожный красный — только у врагов и пиратов.
    val hostileMission = state.isHostileOwner(mission.ownerId)
    val friendlyMissionColor = when {
        mission.ownerId == state.player.id -> accent
        state.isFriendlyOwner(mission.ownerId) -> VisorColors.RivalAccent
        else -> VisorColors.TextPrimary
    }
    val statusColor = when {
        hostileMission -> VisorColors.ProgressAttack
        showArrived -> VisorColors.AegisAccent
        inDeepHypertransit -> VisorColors.AccentHighlight
        effectiveReturning -> accent
        mission.targetAnomalyId != null && isPeacefulAnomaly -> VisorColors.XylarAccent
        mission.targetAnomalyId != null -> VisorColors.VesperaAccent
        else -> friendlyMissionColor
    }
    fun ceilDurationMs(rawMs: Long): Long = ((rawMs.coerceAtLeast(1L) + 999L) / 1000L) * 1000L
    val remainingMs = when {
        showArrived -> ceilDurationMs(orbitEndsAt - liveNow)
        effectiveReturning && !isReturning -> ceilDurationMs((mission.arrivalTime - mission.departureTime).coerceAtLeast(1_000L))
        else -> ceilDurationMs(mission.arrivalTime - liveNow)
    }
    val enterSystemRemainingMs = enterSystemAtMs?.let { ceilDurationMs(it - liveNow) }
    // [V70c] Возврат с аномалии: физические ресурсы MTL/GAS/CRY летят в `mission.cargo`
    // и выгружаются на склад строго при посадке; VC уже зачислены на аккаунт.
    val anomalyReport = if (mission.targetAnomalyId != null) {
        state.battleReports.lastOrNull { it.planetId == mission.targetAnomalyId }
    } else {
        null
    }
    val anomalyVc = anomalyReport?.rewardVoidCores ?: 0L
    val anomalyEvent = if (mission.targetAnomalyId != null) {
        state.empireEvents.lastOrNull {
            it.anomalyId == mission.targetAnomalyId && it.kind in setOf(
                EmpireEventKind.ANOMALY_RAIDED,
                EmpireEventKind.ANOMALY_SCOUTED,
                EmpireEventKind.ANOMALY_FAILED,
            )
        }
    } else {
        null
    }
    val hasCargoOnBoard = mission.cargo.metal > Resources.EPSILON ||
        mission.cargo.gas > Resources.EPSILON ||
        mission.cargo.crystals > Resources.EPSILON
    val isTrophyMission = mission.targetAnomalyId != null ||
        mission.targetCitadelId != null ||
        mission.missionType == MissionType.ATTACK ||
        mission.missionType == MissionType.SPY
    val showReturningCargoBlock = effectiveReturning && hasCargoOnBoard
    val hasCargoShips = mission.ships.any { (ship, count) -> count > 0 && ship.hull == ShipClass.CARGO }
    val cargoSummary: String? = when {
        showReturningCargoBlock -> null
        hasCargoOnBoard ->
            "ГРУЗ: ${formatAmount(mission.cargo.metal)} MTL · ${formatAmount(mission.cargo.gas)} GAS · " +
                "${formatAmount(mission.cargo.crystals)} CRY"
        effectiveReturning && mission.targetAnomalyId != null && anomalyVc > 0L ->
            "VC ПОЛУЧЕНО: +$anomalyVc VC"
        effectiveReturning && mission.targetAnomalyId != null &&
            (anomalyReport != null || anomalyEvent?.kind == EmpireEventKind.ANOMALY_FAILED) ->
            "ТРОФЕИ НА БОРТУ: НЕТ"
        hasCargoShips -> "ГРУЗ: ТРЮМ ПУСТ"
        else -> null
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorBadge(text = statusBadge, color = statusColor)
        VisorText(
            if (effectiveReturning) "$targetName → $originName" else "$originName → $targetName",
            style = VisorType.label,
            color = VisorColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
    VisorText(
        if (showArrived) "Орбитальная процедура: ${formatDuration(remainingMs)}"
        else "Время в пути: ${formatDuration(remainingMs)}",
        style = VisorType.micro,
        color = statusColor,
    )
    if (showHypertransitBanner && enterSystemRemainingMs != null) {
        val hyperColor = if (hostileMission) VisorColors.ProgressAttack else VisorColors.AccentHighlight
        Box(
            Modifier
                .fillMaxWidth()
                .background(hyperColor.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                .border(0.8.dp, hyperColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp),
        ) {
            VisorText(
                "В ГИПЕРПЕРЕХОДЕ · Вход в систему через ${formatDuration(enterSystemRemainingMs)}",
                style = VisorType.micro,
                color = hyperColor,
                maxLines = 2,
            )
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VisorText("СОСТАВ ФЛОТА", style = VisorType.micro, color = accent)
        // [V62e-7a] Флагман-носитель всегда первой строкой списка.
        mission.ships.entries
            .filter { it.value > 0 }
            .sortedWith(
                compareByDescending<Map.Entry<ShipType, Int>> { it.key.hull == ShipClass.CARRIER }
                    .thenBy { it.key.hull.ordinal }
                    .thenBy { it.key.tier.ordinal }
            )
            .forEach { (ship, count) ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.shipSilhouette(ship.hull),
                    tint = if (ship.hull == ShipClass.CARRIER) VisorColors.VoidCores else accent,
                    size = 12.dp,
                )
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorText("×$count", style = VisorType.micro, color = accent)
            }
        }
        val totalTroops = mission.troops.values.sum()
        if (totalTroops > 0) {
            VisorText(
                "ДЕСАНТ: " + mission.troops.entries.filter { it.value > 0 }
                    .joinToString(" · ") { "${it.key.displayName} ${it.value}" },
                style = VisorType.micro,
                color = VisorColors.Gas,
                maxLines = 2,
            )
        }
        if (cargoSummary != null) {
            VisorText(
                cargoSummary,
                style = VisorType.micro,
                color = if (cargoSummary.startsWith("ТРОФЕИ") || cargoSummary.startsWith("VC")) {
                    VisorColors.Gas
                } else {
                    VisorColors.TextDim
                },
                maxLines = 2,
            )
        }
    }

    if (showReturningCargoBlock) {
        val cargoAccent = if (isTrophyMission) VisorColors.Gas else VisorColors.AccentPrimary
        val cargoBorder = if (isTrophyMission) {
            VisorColors.Gas.copy(alpha = 0.45f)
        } else {
            VisorColors.BorderSubtle
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(VisorColors.BgDeep, RoundedCornerShape(4.dp))
                .border(1.dp, cargoBorder, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VisorText(
                if (isTrophyMission) "ТРОФЕИ НА БОРТУ" else "ГРУЗ НА БОРТУ",
                style = VisorType.micro,
                color = cargoAccent,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (mission.cargo.metal > Resources.EPSILON) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceMetal, VisorColors.Metal, size = 11.dp)
                        VisorText(
                            "${formatAmount(mission.cargo.metal)} MTL",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                    }
                }
                if (mission.cargo.gas > Resources.EPSILON) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceGas, VisorColors.Gas, size = 11.dp)
                        VisorText(
                            "${formatAmount(mission.cargo.gas)} GAS",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                    }
                }
                if (mission.cargo.crystals > Resources.EPSILON) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceCrystal, VisorColors.Crystals, size = 11.dp)
                        VisorText(
                            "${formatAmount(mission.cargo.crystals)} CRY",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                    }
                }
            }
            VisorText(
                "ДОСТАВКА: $originName",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 1,
            )
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showArrived) {
            val orbitRemainingMs = (orbitEndsAt - liveNow).coerceAtLeast(0L)
            // [V65h-2] Полная длительность орбитальной процедуры для правила `> 2 мин`.
            val orbitTotalMs = (orbitEndsAt - mission.arrivalTime).coerceAtLeast(1L)
            val boostCost = state.balanceConfig.speedup.costForMs(
                orbitRemainingMs,
                SpeedupKind.MISSION,
                orbitTotalMs,
            )
            VisorPrimaryButton(
                label = formatMissionCompleteLabel(
                    missionType = mission.missionType,
                    remainingMs = orbitRemainingMs,
                    cost = boostCost,
                ),
                accent = if (boostCost > 0L) VisorColors.VoidCores else VisorColors.AegisAccent,
                enabled = state.player.voidCores >= boostCost,
                leading = if (boostCost > 0L) {
                    {
                        VisorIcon(
                            imageVector = VisorIcons.ResourceVoidCores,
                            tint = VisorColors.HudAmber,
                            size = 10.dp,
                        )
                    }
                } else {
                    null
                },
                onClick = onBoost,
                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
            )
        } else if (!effectiveReturning) {
            // [V62e-7b] Единый стиль опасной кнопки: красная стеклянная VisorDangerButton.
            VisorDangerButton(
                label = "ВЕРНУТЬ",
                onClick = onRecall,
                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
            )
        }
        VisorSecondaryButton(
            label = "ОБЗОР СИСТЕМЫ",
            accent = VisorColors.AccentPrimary,
            onClick = onReturnToSystem,
            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
        )
    }
}

/**
 * Компактная карточка стоящего на орбитальном патруле флота/авианосца у планеты.
 */
@Composable
fun StationedFleetFocusContent(
    planet: Planet,
    systemName: String,
    flagship: ShipType?,
    accent: Color,
    onOpenFleetTroops: () -> Unit,
    onOpenPlanet: () -> Unit,
    onReturnToSystem: () -> Unit,
    /** Личное имя конкретного флагмана по его `flagshipId` (см. [FlagshipNames]). */
    flagshipName: String = "",
    /** Открыть общий центрированный `FlagshipRenameDialog` в полноэкранном модальном слое. */
    onRequestRenameFlagship: () -> Unit = {},
    /** Апгрейд MK1 → MK2 → MK3 на планете остановки. */
    onUpgradeFlagship: () -> Unit = {},
    /** Состояние носителя: повреждение аварийным варпом и прогресс ремонта. */
    flagshipCondition: com.voidalliances.core.model.FlagshipCondition? = null,
    /** Стоимость ремонта по тиру (MTL / GAS / CRY). */
    flagshipRepairCost: Resources = Resources(),
    /** Текущее игровое время для прогресса ремонта. */
    now: Long = 0L,
    /** Запуск ремонта повреждённого флагмана со склада планеты. */
    onRepairFlagship: () -> Unit = {},
    /** Остаток VC и правила ускорения капитального ремонта. */
    voidCores: Long = 0L,
    speedupRules: BalanceConfig.SpeedupRules = BalanceConfig.SpeedupRules(),
    onSpeedUpFlagshipRepair: (() -> Unit)? = null,
    /** Текущий ангар выбранного флагмана: сколько каких кораблей уже на борту. */
    flagshipEscort: Map<ShipType, Int> = emptyMap(),
    /** Перенос эскорта на один корабль: `delta > 0` — погрузить, `< 0` — выгрузить. */
    onTransferEscort: (ShipType, Int) -> Unit = { _, _ -> },
    /** Погрузить весь свободный эскорт, который влезает в ангар. */
    onLoadEscortAuto: () -> Unit = {},
    /** Выгрузить весь ангар обратно на орбиту. */
    onUnloadEscortAll: () -> Unit = {},
    /** [V62e-7a] Кнопка переброски на свою колонию (только карточка с карты). */
    showRelocateAction: Boolean = false,
    /** Другие колонии игрока для переброски флагмана. */
    relocateTargets: List<Planet> = emptyList(),
    onRelocateFlagship: (String) -> Unit = {},
) {
    var relocateOpen by remember(planet.id, flagship) { mutableStateOf(false) }
    var relocateTargetId by remember(planet.id, flagship) { mutableStateOf<String?>(null) }
    val activeShips = FleetLoadout.combatShips(planet.stationedFleet)
    val hangarShips = flagshipEscort.values.filter { it > 0 }.sum()
    val totalShips = activeShips.values.sum() + hangarShips
    val hasCarrier = activeShips.keys.any { it.hull == ShipClass.CARRIER }
    val troopCap = activeShips.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count }
    val garrisonCount = planet.garrison.values.sum()
    // [V62e-4c] Сломанный/ремонтируемый флагман нельзя апгрейдить.
    val flagshipRepairLock = flagshipCondition != null &&
        flagshipCondition.damaged &&
        !flagshipCondition.isCombatReady(now)

    val customFlagshipName = flagshipName.trim()
        .takeIf { it.isNotBlank() && !it.equals(FlagshipNames.DEFAULT, ignoreCase = true) }
    val escortUsed = flagship?.let { FlagshipHangar.usedSlots(flagshipEscort) } ?: 0
    val escortCapacity = flagship?.let { FlagshipHangar.capacitySlots(it.tier) } ?: 0
    val escortFree = (escortCapacity - escortUsed).coerceAtLeast(0)
    // [V62e-8] Компактная 2-строчная шапка, чтобы секция «ЭСКОРТ / АНГАР» была видна сразу без скролла.
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorIcon(
            imageVector = if (hasCarrier) VisorIcons.ShipCarrier else VisorIcons.ShipFighter,
            tint = if (hasCarrier) VisorColors.VoidCores else accent,
            size = 13.dp,
        )
        VisorText(
            buildString {
                append(planet.name.uppercase(Locale.US))
                if (flagship != null) {
                    append(" · ${flagship.hull.displayName.uppercase(Locale.US)} ${flagship.tier.name}")
                    if (customFlagshipName != null) {
                        append(" «${customFlagshipName.uppercase(Locale.US)}»")
                    }
                }
            },
            style = VisorType.label,
            color = VisorColors.TextPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (flagship != null) {
            val veteranXp = flagshipCondition?.veteranXp ?: 0
            VisorBadge(
                text = FlagshipVeterancy.badgeText(veteranXp),
                color = VisorColors.VoidCores,
            )
        }
    }
    VisorText(
        buildString {
            append("${systemName.uppercase(Locale.US)} · $totalShips КОР.")
            if (flagship != null) {
                append(" · АНГАР $escortUsed/$escortCapacity · ДЕСАНТ ${formatAmount(flagship.stats.troopCapacity)}")
            }
        },
        style = VisorType.micro,
        color = VisorColors.TextDim,
        maxLines = 1,
    )
    if (flagship != null) {
        // [BTL-03] Повреждённый флагман: ремонт и блокировка боевых вылетов.
        if (flagshipCondition != null && flagshipCondition.damaged) {
            val underRepair = flagshipCondition.isUnderRepair(now)
            VisorBadge(
                text = if (underRepair) "РЕМОНТ В ПРОЦЕССЕ" else "ТРЕБУЕТСЯ РЕМОНТ",
                color = VisorColors.Warning,
            )
            androidx.compose.runtime.key(planet.id, flagshipCondition.repairCompletesAt) {
                VisorProgressBar(
                    fraction = flagshipCondition.repairProgress(now),
                    fillColor = VisorColors.Warning,
                    height = 4.dp,
                )
            }
            if (underRepair) {
                val repairRemainingMs = (flagshipCondition.repairCompletesAt - now).coerceAtLeast(0L)
                val speedupCost = speedupRules.costForMs(repairRemainingMs, SpeedupKind.FLAGSHIP_REPAIR)
                VisorText(
                    "ГОТОВ ЧЕРЕЗ ${formatDuration(repairRemainingMs)} · " +
                        "БОЕВЫЕ ВЫЛЕТЫ ЗАБЛОКИРОВАНЫ",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                )
                if (onSpeedUpFlagshipRepair != null) {
                    VisorSecondaryButton(
                        label = formatSpeedupLabel(speedupCost),
                        accent = if (speedupCost > 0L) VisorColors.VoidCores else VisorColors.Warning,
                        enabled = voidCores >= speedupCost,
                        leading = if (speedupCost > 0L) {
                            {
                                VisorIcon(
                                    imageVector = VisorIcons.ResourceVoidCores,
                                    tint = VisorColors.VoidCores,
                                    size = 10.dp,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = onSpeedUpFlagshipRepair,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
                    )
                }
            } else {
                val affordable = planet.resources.covers(flagshipRepairCost)
                VisorText(
                    "РЕМОНТ: MTL ${flagshipRepairCost.metal.toLong()} · GAS ${flagshipRepairCost.gas.toLong()} · " +
                        "CRY ${flagshipRepairCost.crystals.toLong()}",
                    style = VisorType.micro,
                    color = if (affordable) VisorColors.TextPrimary else VisorColors.TextSecondary,
                    maxLines = 2,
                )
                VisorPrimaryButton(
                    label = "РЕМОНТИРОВАТЬ",
                    onClick = onRepairFlagship,
                    enabled = affordable,
                    accent = VisorColors.Warning,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        // [V62e-8] Секция «ЭСКОРТ / АНГАР» сразу под компактной шапкой — видна без скролла.
        val escortAvailable = FleetLoadout.combatShips(planet.stationedFleet)
            .filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO }
        val escortOnboard = flagshipEscort
            .filterKeys { FlagshipHangar.isHangarCapable(it) }
            .filterValues { it > 0 }
        val escortRows = (escortAvailable.keys + escortOnboard.keys).distinct()
            .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
        val hangarFull = escortFree == 0 && escortCapacity > 0
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                VisorText("ЭСКОРТ / АНГАР", style = VisorType.label, color = VisorColors.AccentHighlight)
                VisorText(
                    if (hangarFull) "УКОМПЛЕКТОВАН · $escortUsed/$escortCapacity"
                    else "СЛОТЫ $escortUsed/$escortCapacity · СВОБ. $escortFree",
                    style = VisorType.micro,
                    color = if (hangarFull) VisorColors.AccentHighlight else VisorColors.TextPrimary,
                    maxLines = 1,
                )
            }
            // [V63e] Быстрые чипы АВТО и ВЫГРУЗИТЬ прямо в заголовке без скролла ниже 5 классов.
            VisorChip(
                label = "АВТО",
                selected = false,
                accent = accent,
                enabled = escortAvailable.isNotEmpty() && escortFree > 0,
                onClick = onLoadEscortAuto,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.heightIn(min = 22.dp),
            )
            VisorChip(
                label = "ВЫГРУЗИТЬ",
                selected = false,
                accent = VisorColors.TextSecondary,
                enabled = escortOnboard.isNotEmpty(),
                onClick = onUnloadEscortAll,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                modifier = Modifier.heightIn(min = 22.dp),
            )
        }
        VisorProgressBar(
            fraction = if (escortCapacity > 0) {
                escortUsed.toFloat() / escortCapacity.toFloat()
            } else {
                0f
            },
            fillColor = VisorColors.AccentHighlight,
        )
        escortRows.forEach { ship ->
            val onBoard = escortOnboard[ship] ?: 0
            val onPlanet = escortAvailable[ship] ?: 0
            val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
            val canLoadMore = onPlanet > 0 && escortFree >= slot
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorText(
                    "$onBoard / +$onPlanet",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    VisorSecondaryButton(
                        label = "−",
                        accent = accent,
                        enabled = onBoard > 0,
                        onClick = { onTransferEscort(ship, -1) },
                        modifier = Modifier.width(28.dp).heightIn(min = 24.dp),
                    )
                    VisorSecondaryButton(
                        label = "+",
                        accent = accent,
                        enabled = canLoadMore,
                        onClick = { onTransferEscort(ship, 1) },
                        modifier = Modifier.width(28.dp).heightIn(min = 24.dp),
                    )
                    VisorSecondaryButton(
                        label = "МАКС",
                        accent = accent,
                        enabled = canLoadMore,
                        onClick = { onTransferEscort(ship, onPlanet) },
                        modifier = Modifier.width(50.dp).heightIn(min = 24.dp),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VisorSecondaryButton(
                label = "ПОГРУЗИТЬ АВТО",
                accent = accent,
                enabled = escortAvailable.isNotEmpty() && escortFree > 0,
                onClick = onLoadEscortAuto,
                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
            )
            VisorSecondaryButton(
                label = "ВЫГРУЗИТЬ ВСЁ",
                accent = accent,
                enabled = escortOnboard.isNotEmpty(),
                onClick = onUnloadEscortAll,
                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
            )
        }
        val escortReason = when {
            hangarFull -> null
            escortAvailable.isEmpty() && escortOnboard.isEmpty() ->
                "НА ${planet.name.uppercase(Locale.US)} НЕТ СВОБОДНЫХ КОРАБЛЕЙ В ГАРНИЗОНЕ"
            escortAvailable.isEmpty() -> "ВСЕ БОЕВЫЕ КОРАБЛИ УЖЕ В АНГАРЕ"
            else -> null
        }
        if (hangarFull) {
            VisorText(
                "АНГАР УКОМПЛЕКТОВАН · $escortUsed/$escortCapacity",
                style = VisorType.micro,
                color = VisorColors.AccentHighlight,
                maxLines = 1,
            )
        } else if (escortReason != null) {
            VisorText(
                "ЗАГРУЗКА НЕДОСТУПНА: $escortReason",
                style = VisorType.micro,
                color = VisorColors.Warning,
                maxLines = 2,
            )
        }
        // Апгрейд тира прямо с орбитальной карточки: цена — разница тиров и
        // списание со склада этой же планеты остановки.
        val nextTier = FlagshipUpgrade.nextTier(flagship.tier)
        val upgradeCost = nextTier?.let { FlagshipUpgrade.cost(flagship, it) }
        if (nextTier != null && upgradeCost != null) {
            val affordable = planet.resources.covers(upgradeCost)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    "ДО ${nextTier.name}:",
                    style = VisorType.micro,
                    color = if (affordable) VisorColors.TextSecondary else VisorColors.Warning,
                )
                if (upgradeCost.metal > 0.0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceMetal, VisorColors.Metal, size = 11.dp)
                        VisorText(formatAmount(upgradeCost.metal), style = VisorType.micro, color = VisorColors.TextPrimary)
                    }
                }
                if (upgradeCost.gas > 0.0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceGas, VisorColors.Gas, size = 11.dp)
                        VisorText(formatAmount(upgradeCost.gas), style = VisorType.micro, color = VisorColors.TextPrimary)
                    }
                }
                if (upgradeCost.crystals > 0.0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceCrystal, VisorColors.Crystals, size = 11.dp)
                        VisorText(formatAmount(upgradeCost.crystals), style = VisorType.micro, color = VisorColors.TextPrimary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorSecondaryButton(
                    label = "НАЗВАТЬ",
                    accent = accent,
                    onClick = onRequestRenameFlagship,
                    modifier = Modifier.weight(1f),
                )
                VisorSecondaryButton(
                    label = if (flagshipRepairLock) {
                        "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА"
                    } else {
                        "УЛУЧШИТЬ ДО ${nextTier.name}"
                    },
                    accent = VisorColors.VoidCores,
                    enabled = affordable && !flagshipRepairLock,
                    onClick = onUpgradeFlagship,
                    modifier = Modifier.weight(1f),
                )
            }
            if (flagshipRepairLock) {
                VisorText(
                    "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА",
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    maxLines = 2,
                )
            }
            if (!affordable) {
                VisorText(
                    "НЕ ХВАТАЕТ РЕСУРСОВ НА СКЛАДЕ ${planet.name.uppercase(Locale.US)}",
                    style = VisorType.micro,
                    color = VisorColors.Warning,
                    maxLines = 2,
                )
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorSecondaryButton(
                    label = "НАЗВАТЬ",
                    accent = accent,
                    onClick = onRequestRenameFlagship,
                    modifier = Modifier.weight(1f),
                )
                VisorText(
                    "МАКС. ТИР (MK3)",
                    style = VisorType.micro,
                    color = VisorColors.VoidCores,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // [V63k] Компактная сводка, где в империи лежит свободный десант, и быстрое
        // перебазирование носителя на тыловую колонию (через стандартный DEPLOY).
        val otherTroopColonies = relocateTargets
            .filter { it.id != planet.id && it.garrison.values.sum() > 0 }
            .sortedWith(compareByDescending<Planet> { it.garrison.values.sum() }.thenBy { it.name })
        if (otherTroopColonies.isNotEmpty() && garrisonCount < flagship.stats.troopCapacity.toInt()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .border(1.dp, VisorColors.Gas.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(VisorIcons.Helmet, tint = VisorColors.Gas, size = 11.dp)
                    VisorText(
                        "СВОБОДНЫЙ ДЕСАНТ В ИМПЕРИИ: " + otherTroopColonies.joinToString(" · ") {
                            "${it.name.uppercase(Locale.US)} (${it.garrison.values.sum()})"
                        },
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                }
                if (showRelocateAction) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        otherTroopColonies.forEach { colony ->
                            val troopsHere = colony.garrison.values.sum()
                            VisorSecondaryButton(
                                label = "К ${shortLabel(colony.name.uppercase(Locale.US), 12)} ($troopsHere)",
                                accent = VisorColors.Gas,
                                enabled = !flagshipRepairLock,
                                onClick = { onRelocateFlagship(colony.id) },
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                                modifier = Modifier.heightIn(min = 24.dp),
                            )
                        }
                    }
                }
            }
        }
        // [V62e-7a] Переброска на свою колонию прямо с карты системы.
        if (showRelocateAction) {
            val targetChoices = relocateTargets.filter { it.id != planet.id }
            val selectedTargetId = relocateTargetId
                ?.takeIf { id -> targetChoices.any { it.id == id } }
                ?: targetChoices.firstOrNull()?.id
            val relocateLabel = when {
                flagshipRepairLock -> "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА"
                targetChoices.isEmpty() -> "ПЕРЕБРОСИТЬ НЕКУДА"
                else -> "ПЕРЕБРОСИТЬ НА КОЛОНИЮ"
            }
            if (!relocateOpen) {
                VisorSecondaryButton(
                    label = relocateLabel,
                    accent = accent,
                    enabled = targetChoices.isNotEmpty() && !flagshipRepairLock,
                    onClick = {
                        relocateTargetId = targetChoices.firstOrNull()?.id
                        relocateOpen = true
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            } else {
                VisorText(
                    "КУДА ПЕРЕБРОСИТЬ · СВОЯ ПЛАНЕТА · ДЕСАНТ И ЭСКОРТ ЛЕТЯТ С НОСИТЕЛЕМ",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                )
                if (targetChoices.isEmpty()) {
                    VisorText(
                        "НЕТ ДРУГИХ КОЛОНИЙ",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        targetChoices.forEach { target ->
                            VisorChip(
                                label = shortLabel(target.name.uppercase(Locale.US), 20),
                                selected = selectedTargetId == target.id,
                                accent = accent,
                                onClick = { relocateTargetId = target.id },
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisorGlassButton(
                        label = relocateLabel,
                        accent = accent,
                        enabled = selectedTargetId != null && !flagshipRepairLock,
                        onClick = {
                            selectedTargetId?.let { id ->
                                onRelocateFlagship(id)
                                relocateOpen = false
                                relocateTargetId = null
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                    )
                    VisorSecondaryButton(
                        label = "ОТМЕНА",
                        accent = accent,
                        onClick = {
                            relocateOpen = false
                            relocateTargetId = null
                        },
                        modifier = Modifier.heightIn(min = 26.dp),
                    )
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VisorText("ЭСКАДРА НА ОРБИТЕ", style = VisorType.micro, color = accent)
        activeShips.forEach { (ship, count) ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.shipSilhouette(ship.hull),
                    tint = if (ship.hull == ShipClass.CARRIER) VisorColors.VoidCores else accent,
                    size = 12.dp,
                )
                VisorText(
                    "${ship.hull.displayName.uppercase(Locale.US)} ${ship.tier.name}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorText("×$count", style = VisorType.micro, color = accent)
            }
        }
        // [QA-12] Трюма у носителя нет: эскорт и десант без ресурсной метрики.
        VisorText(
            "ДЕСАНТНЫХ МЕСТ: ${formatAmount(troopCap)} · КАЗАРМА: $garrisonCount",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            maxLines = 2,
        )
    }

    // [V62e-8] Секция «ЭСКОРТ / АНГАР» перенесена сразу под шапку флагмана выше.

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorButton(
            label = "ФЛОТ И ДЕСАНТ",
            accent = VisorColors.VesperaSecondary,
            onClick = onOpenFleetTroops,
            modifier = Modifier.weight(1.25f).heightIn(min = 28.dp),
        )
        // [V65h-2] «ПЛАНЕТА» без обрезки «ПЛА...»: ровная минимальная ширина.
        VisorButton(
            label = "ПЛАНЕТА",
            accent = accent,
            onClick = onOpenPlanet,
            modifier = Modifier.weight(1f).widthIn(min = 88.dp).heightIn(min = 28.dp),
        )
    }
    VisorButton(
        label = "ОБЗОР СИСТЕМЫ",
        accent = accent,
        onClick = onReturnToSystem,
        modifier = Modifier.fillMaxWidth().height(24.dp),
    )
}

/** [QA-10] Статы корабля иконками: корпус, урон, скорость. */
internal fun shipStatReadouts(ship: ShipType): List<Pair<ImageVector, Double>> = listOf(
    VisorIcons.StatHull to ship.stats.hp,
    VisorIcons.StatDamage to ship.stats.damage,
    VisorIcons.StatSpeed to ship.stats.speed,
)

@Composable
internal fun FleetShipSelectorRow(
    ship: ShipType,
    selectedCount: Int,
    maxCount: Int,
    isFlagship: Boolean,
    accent: Color,
    /** Иконки статов корабля: корпус / урон / скорость / груз. */
    stats: List<Pair<ImageVector, Double>> = emptyList(),
    /** Без носителя на орбите счётчики эскорта неактивны. */
    controlsEnabled: Boolean = true,
    onUpdateCount: (Int) -> Unit,
) {
    // [V62e-3] Строка выбора корабля переведена на общий компактный степпер
    // `FleetStepperRow` с удобными кнопками `− / + / ВСЕ` в стиле окна ФЛОТ.
    FleetStepperRow {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                VisorBadge(text = shipRoleBadge(ship.hull), color = if (isFlagship) VisorColors.VoidCores else accent)
                if (isFlagship) {
                    VisorBadge(text = "★ ФЛАГМАН", color = VisorColors.VoidCores)
                }
            }
            VisorText(
                "${ship.hull.displayName} (${ship.tier.name}): $selectedCount / $maxCount",
                style = VisorType.micro,
                color = if (isFlagship) VisorColors.TextPrimary else VisorColors.TextDim,
            )
            if (stats.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    stats.forEach { (icon, value) ->
                        VisorStatReadout(icon, value, VisorColors.TextDim)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorSecondaryButton(
                label = "−",
                accent = accent,
                enabled = controlsEnabled && selectedCount > 0,
                onClick = { onUpdateCount((selectedCount - 1).coerceAtLeast(0)) },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp),
                modifier = Modifier.widthIn(min = 34.dp).heightIn(min = 28.dp),
            )
            VisorSecondaryButton(
                label = "+",
                accent = accent,
                enabled = controlsEnabled && selectedCount < maxCount,
                onClick = { onUpdateCount((selectedCount + 1).coerceAtMost(maxCount)) },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp),
                modifier = Modifier.widthIn(min = 34.dp).heightIn(min = 28.dp),
            )
            VisorSecondaryButton(
                label = "ВСЕ",
                accent = accent,
                enabled = controlsEnabled && selectedCount < maxCount,
                onClick = { onUpdateCount(maxCount) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 1.dp),
                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 28.dp),
            )
        }
    }
}

/** Компактный шаг груза `− / + / MAX` для строки ресурса в транспортной вкладке. */
@Composable
internal fun CargoStepperRow(
    label: String,
    color: Color,
    value: Double,
    step: Double,
    canAdd: Boolean,
    maxAddable: Double,
    onChange: (Double) -> Unit,
    accent: Color,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorText("$label: ${formatAmount(value)}", style = VisorType.micro, color = color)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "-",
                accent = accent,
                enabled = value > 0,
                onClick = { onChange((value - step).coerceAtLeast(0.0)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "+",
                accent = accent,
                enabled = canAdd,
                onClick = { onChange(minOf(value + step, maxAddable)) },
                modifier = Modifier.width(26.dp).height(22.dp),
            )
            VisorButton(
                label = "ВСЕ",
                accent = accent,
                enabled = canAdd,
                onClick = { onChange(maxAddable) },
                modifier = Modifier.width(38.dp).height(22.dp),
            )
        }
    }
}
