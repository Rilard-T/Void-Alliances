package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.combat.CombatOddsRules
import com.voidalliances.core.economy.BiomeEfficiencyTier
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.BusyQueueIntercept
import com.voidalliances.core.economy.BusyQueueInterceptRules
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.PlanetRatingRules
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipConditions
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
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.PirateCitadelOps
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AnomalyActionContent(
    state: GameState,
    originPlanet: Planet,
    originOptions: List<Planet> = listOf(originPlanet),
    anomaly: SpaceAnomaly,
    now: Long,
    accent: Color,
    flagships: Map<String, ShipType> = emptyMap(),
    onFlagshipChange: (String, ShipType) -> Unit = { _, _ -> },
    onRaid: (Planet, Map<ShipType, Int>) -> Unit,
    onClose: () -> Unit,
    /** [V70a-2] Переход к активному флоту операции (`К ФЛОТУ →`). */
    onFocusMission: ((String) -> Unit)? = null,
    onOpenShipyard: ((planetId: String) -> Unit)? = null,
    onOpenFleet: (() -> Unit)? = null,
    /** [V65h-2] Вариант B: открыть ФЛОТ → ФЛАГМАНЫ на выбранном флагмане с возвратом к карточке. */
    onOpenFlagshipComposition: ((Planet, ShipType) -> Unit)? = null,
    onAutoLoadFlagshipEscort: ((planetId: String, flagship: ShipType) -> Unit)? = null,
    /** [V67b] 1-тап выгрузка 1 лёгкого корабля из ангара флагмана на орбиту этой колонии. */
    onUnloadOneFromFlagship: ((planetId: String, flagship: ShipType, ship: ShipType) -> Unit)? = null,
) {
    val peaceful = anomaly.isPeaceful
    val peacefulTextColor = Color(0xFFB8D0E4)
    // [V62e-7a] Источник вылета — только реальные колонии игрока из состояния.
    // Чужие/служебные записи (включая синтетическую планету аномалии) отсекаются,
    // а подписи чипов берут каноническое имя планеты.
    val sourcePlanets = remember(originOptions, state.planets, state.player.id, anomaly.id, originPlanet.id) {
        val owned = originOptions.mapNotNull { option ->
            state.planets.firstOrNull { it.id == option.id && it.ownerId == state.player.id }
        }.distinctBy { it.id }
        owned.ifEmpty {
            state.planets.filter { it.ownerId == state.player.id && it.id != anomaly.id }
                .ifEmpty { listOf(originPlanet) }
        }
    }
    // Храним только id планеты-источника, чтобы 500мс-обновление GameState не
    // сбрасывало выбор второй и последующих колоний обратно на стартовую планету.
    // Для мирного сигнала сразу подбираем ближайшую нашу планету (включая другие
    // системы) со свободным разведчиком или транспортом, без требования авианосца.
    var selectedOriginId by remember(anomaly.id, originPlanet.id) {
        val initial = if (peaceful) {
            FleetLoadout.resolvePeacefulAnomalyOrigin(state, sourcePlanets, originPlanet, anomaly)
        } else {
            FleetLoadout.resolveReadyOrigin(
                state = state,
                originOptions = sourcePlanets,
                fallbackOrigin = originPlanet,
                targetSystemId = anomaly.systemId,
            )
        }
        mutableStateOf(initial.id)
    }
    val selectedOrigin = FleetLoadout.resolveOrigin(sourcePlanets, selectedOriginId, originPlanet)
    var selectedShips by remember(anomaly.id) { mutableStateOf<Map<ShipType, Int>>(emptyMap()) }
    // Мирный сигнал без носителя — только перехватчики; с носителем игрок
    // может отправить обычный боевой флот, если сам так решит.
    var peacefulCombatFleet by remember(anomaly.id) { mutableStateOf(false) }

    fun applyOriginDraft(origin: Planet) {
        if (peaceful && !peacefulCombatFleet) {
            selectedShips = FleetLoadout.draftForPeacefulAnomaly(origin, anomaly.requiredShipClasses).selectedShips
        } else {
            val draft = FleetLoadout.draftForOrigin(
                origin = origin,
                savedFlagship = flagships[origin.id],
                includeFlagship = true,
            )
            val draftFlagship = draft.flagship
            val hangarEscorts = if (draftFlagship != null) {
                state.flagshipLoads
                    .firstOrNull { it.planetId == origin.id && it.flagship.id == draftFlagship.id }
                    ?.escorts.orEmpty()
                    .filterKeys { FlagshipHangar.isHangarCapable(it) }
                    .filterValues { it > 0 }
            } else {
                emptyMap()
            }
            val mergedDraft = FleetLoadout.combatShips(draft.selectedShips).toMutableMap()
            hangarEscorts.forEach { (ship, count) ->
                mergedDraft[ship] = maxOf(mergedDraft[ship] ?: 0, count)
            }
            selectedShips = mergedDraft
            if (draftFlagship != null && draftFlagship != flagships[origin.id]) {
                onFlagshipChange(origin.id, draftFlagship)
            }
        }
    }

    LaunchedEffect(anomaly.id, selectedOrigin.id) {
        applyOriginDraft(selectedOrigin)
    }

    val availableShips = selectedOrigin.stationedFleet.filterValues { it > 0 }
    // [DR-06] Без носителя на мирный сигнал допускаются строго перехватчики.
    val peacefulInterceptorShips = availableShips
        .filterKeys { FleetLoadout.isPeacefulSignalHull(it.hull) }
    val displayShips = if (peaceful && !peacefulCombatFleet) {
        peacefulInterceptorShips
    } else {
        FleetLoadout.combatShips(availableShips)
    }
    val peacefulWithoutFlagship = peaceful && !peacefulCombatFleet
    // [V67b] После 1-тап выгрузки перехватчика из ангара сразу подставляем 1 корабль в черновик.
    LaunchedEffect(peacefulWithoutFlagship, selectedOrigin.id, peacefulInterceptorShips) {
        if (peacefulWithoutFlagship && selectedShips.values.none { it > 0 } && peacefulInterceptorShips.isNotEmpty()) {
            val preferred = FleetLoadout.preferredPeacefulAnomalyShip(availableShips, anomaly.requiredShipClasses)
                ?: peacefulInterceptorShips.keys.first()
            selectedShips = mapOf(preferred to 1)
        }
    }
    val hangarPeacefulCandidate: Pair<ShipType, ShipType>? = remember(state.flagshipLoads, selectedOrigin.id) {
        state.flagshipLoads
            .filter { it.planetId == selectedOrigin.id }
            .flatMap { load ->
                load.escorts.entries
                    .filter { (ship, count) -> count > 0 && FleetLoadout.isPeacefulSignalHull(ship.hull) }
                    .map { (ship, _) -> load.flagship to ship }
            }
            .sortedWith(compareByDescending<Pair<ShipType, ShipType>> { it.second.stats.speed }.thenBy { it.second.id })
            .firstOrNull()
    }
    val flagship = if (peacefulWithoutFlagship) {
        null
    } else {
        FleetLoadout.resolveFlagship(displayShips, flagships[selectedOrigin.id])
    }
    LaunchedEffect(selectedOrigin.id, flagship, peacefulWithoutFlagship) {
        if (!peacefulWithoutFlagship && flagship != null && flagship != flagships[selectedOrigin.id]) {
            onFlagshipChange(selectedOrigin.id, flagship)
        }
    }
    // Носитель всегда входит в боевой состав аномалии: он закреплён в шапке,
    // поэтому даже после переключений состава остаётся ровно 1.
    LaunchedEffect(selectedOrigin.id, flagship, peacefulWithoutFlagship) {
        if (!peacefulWithoutFlagship && flagship != null && (selectedShips[flagship] ?: 0) < 1) {
            selectedShips = selectedShips + (flagship to 1)
        }
    }
    // [V40-03] Эскорт и десант из загруженного ангара флагмана летят вместе с носителем:
    // подставляем их в счётчики сигнала вместо сброса в 0.
    val flagshipLoad = if (peacefulWithoutFlagship || flagship == null) {
        null
    } else {
        state.flagshipLoads.firstOrNull {
            it.planetId == selectedOrigin.id && it.flagship.id == flagship.id
        }
    }
    val loadedEscorts = flagshipLoad?.escorts.orEmpty()
        .filterKeys { FlagshipHangar.isHangarCapable(it) }
        .filterValues { it > 0 }
    val loadedTroopsCount = flagshipLoad?.troops.orEmpty().values.sum().coerceAtLeast(0)
    val countersShips = displayShips.toMutableMap().apply {
        loadedEscorts.forEach { (ship, count) -> put(ship, (get(ship) ?: 0) + count) }
    }
    LaunchedEffect(selectedOrigin.id, flagship, loadedEscorts) {
        if (!peacefulWithoutFlagship && flagship != null) {
            var next = selectedShips
            var changed = false
            loadedEscorts.forEach { (ship, count) ->
                if ((next[ship] ?: 0) < count) {
                    next = next + (ship to count)
                    changed = true
                }
            }
            if (changed) selectedShips = next
        }
    }
    LaunchedEffect(selectedOrigin.id, countersShips, flagship, peacefulWithoutFlagship) {
        val clamped = FleetLoadout.clampEscortSelection(
            selected = selectedShips,
            available = countersShips,
            flagship = flagship.takeUnless { peacefulWithoutFlagship },
            required = loadedEscorts,
        )
        if (clamped != selectedShips) selectedShips = clamped
    }

    // [V70b] Вариант B: при боевом вылете с флагманом состав эскорта берётся напрямую
    // из актуального `state.flagshipLoads` без промежуточного кэша `selectedShips` —
    // исключает рассинхрон между «Ангар X/Y», блоком «ЭСКОРТ ФЛАГМАНА» и нижней сводкой
    // после возврата из экрана «ФЛОТ».
    val selectedFleet: Map<ShipType, Int> = if (!peacefulWithoutFlagship && flagship != null) {
        buildMap {
            put(flagship, 1)
            loadedEscorts.forEach { (ship, count) ->
                if (count > 0) put(ship, count)
            }
        }
    } else {
        selectedShips.filterValues { it > 0 }
    }
    val scannerLevel = selectedOrigin.scannerLevel
    val combatOdds = remember(peaceful, anomaly, selectedFleet, state.player.faction, state.techTree, scannerLevel) {
        if (!peaceful && selectedFleet.isNotEmpty()) {
            CombatOddsRules.estimateAnomalyBattle(
                anomaly = anomaly,
                attackerShips = selectedFleet,
                attackerFaction = state.player.faction,
                attackerTech = state.techTree,
                revealComposition = Economy.revealsFleetComposition(scannerLevel),
            )
        } else {
            null
        }
    }
    val canLaunch = displayShips.isNotEmpty() && selectedFleet.isNotEmpty()
    val hasCombatShip = selectedFleet.keys.any { it.hull != ShipClass.CARGO }
    val hasFlagship = MissionRules.hasFlagship(selectedFleet)
    // Счётчики эскорта без носителя на орбите неактивны: без флагмана лететь
    // на охраняемый сигнал нельзя, и кнопки не должны делать вид, что можно.
    val escortEnabled = peacefulWithoutFlagship || flagship != null
    val missingRequired = anomaly.requiredShipClasses.isNotEmpty() &&
        anomaly.requiredShipClasses.any { req -> selectedFleet.none { it.key.hull == req && it.value > 0 } }
    val fromSys = state.system(selectedOrigin.systemId)
    val toSys = state.system(anomaly.systemId)
    val distance = if (fromSys != null && toSys != null) {
        Economy.distanceUnits(
            from = fromSys,
            originCoords = state.planetLocalCoords(selectedOrigin),
            to = toSys,
            targetCoords = state.anomalyLocalCoords(anomaly),
        )
    } else Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
    val isInterSystem = selectedOrigin.systemId != anomaly.systemId
    val dualBeaconActive = isInterSystem && WarpBeaconOps.isDualCorridorActive(
        state = state,
        fromSystemId = selectedOrigin.systemId,
        toSystemId = anomaly.systemId,
        rules = state.balanceConfig.warpBeacons,
    )
    val interSystemFuelGas = if (isInterSystem && selectedFleet.isNotEmpty()) {
        Economy.interSystemFuelCost(
            ships = selectedFleet,
            distanceUnits = distance,
            dualBeaconActive = dualBeaconActive,
            balanceConfig = state.balanceConfig,
        )
    } else {
        0.0
    }
    val fuelInsufficient = interSystemFuelGas > Resources.EPSILON &&
        selectedOrigin.resources.gas < interSystemFuelGas - Resources.EPSILON
    val salvageHoldCapacity = remember(selectedFleet, state.techTree, state.balanceConfig) {
        FleetLoadout.salvageCapacity(selectedFleet, state.techTree, state.balanceConfig)
    }

    val assignedMission = state.fleets.firstOrNull {
        it.ownerId == state.player.id &&
            it.targetAnomalyId == anomaly.id &&
            (it.status == MissionStatus.IN_TRANSIT || it.status == MissionStatus.ARRIVED)
    }
    val activeMission = assignedMission?.takeIf { it.status == MissionStatus.IN_TRANSIT }
    // [V70b] Мгновенная блокировка повторного клика и защита от 1-секундного «призрака»
    // `Ангар 0 / 8 · Ангар пуст`, пока `unloadFlagship` + `raidAnomaly` выполняются.
    var launching by remember(anomaly.id) { mutableStateOf(false) }
    LaunchedEffect(launching, assignedMission) {
        if (launching && assignedMission != null) {
            launching = false
        } else if (launching) {
            kotlinx.coroutines.delay(2_000L)
            launching = false
        }
    }
    val bodyScroll = rememberScrollState()
    val orbitMs = state.balanceConfig.missions.anomalyOrbitMs
    val travelMs = if (selectedFleet.isEmpty()) 0L else Economy.anomalyTravelSeconds(distance, selectedFleet, state.player.faction, state.balanceConfig, state.techTree) * 1000L

    // [V62e-6a] По цели уже летит или дежурит наш флот: вместо формы
    // повторного вылета показываем карточку статуса текущей операции.
    if (assignedMission != null) {
        // [V70a-2] Локальный тик таймера каждые 200 мс: карточка операции
        // обновляется даже если родительский `now` не пересчитал композицию,
        // поэтому `НА ОРБИТЕ` / `ПРИБЫТИЕ ЧЕРЕЗ` не замирает на `00:20 / 00:20`.
        var liveNow by remember(assignedMission.missionId) { mutableStateOf(now) }
        LaunchedEffect(assignedMission.missionId, now, state.timeScale) {
            val baseNow = now
            val startWall = android.os.SystemClock.elapsedRealtime()
            val scale = state.timeScale.coerceAtLeast(0.1)
            liveNow = baseNow
            while (true) {
                val elapsed = (android.os.SystemClock.elapsedRealtime() - startWall).coerceAtLeast(0L)
                liveNow = baseNow + (elapsed * scale).toLong()
                kotlinx.coroutines.delay(200L)
            }
        }
        val orbitProcMs = MissionRules.orbitProcedureMs(assignedMission, state.balanceConfig)
        val rawOrbitEnds = if (assignedMission.status == MissionStatus.ARRIVED && assignedMission.orbitEndsAt > 0L) {
            assignedMission.orbitEndsAt
        } else {
            assignedMission.arrivalTime + orbitProcMs
        }
        val showOrbit = assignedMission.status == MissionStatus.ARRIVED ||
            (assignedMission.status == MissionStatus.IN_TRANSIT && liveNow >= assignedMission.arrivalTime && orbitProcMs > 0L)
        val showReturning = showOrbit && rawOrbitEnds > 0L && liveNow >= rawOrbitEnds
        val missionStatus = when {
            showReturning -> "ВОЗВРАТ"
            showOrbit -> "НА ОРБИТЕ"
            assignedMission.status == MissionStatus.IN_TRANSIT -> "В ПУТИ"
            else -> "АКТИВНА"
        }
        val ceilMs: (Long) -> Long = { raw -> ((raw.coerceAtLeast(1L) + 999L) / 1000L) * 1000L }
        val remainingMs = when {
            showReturning -> ceilMs((assignedMission.arrivalTime - assignedMission.departureTime).coerceAtLeast(1_000L))
            showOrbit -> ceilMs(rawOrbitEnds - liveNow)
            assignedMission.status == MissionStatus.IN_TRANSIT -> ceilMs(assignedMission.arrivalTime - liveNow)
            else -> 0L
        }
        val focusMission = onFocusMission
        val missionShips = assignedMission.ships.filterValues { it > 0 }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VisorText(
                "ОПЕРАЦИЯ УЖЕ АКТИВНА · $missionStatus",
                style = VisorType.label,
                color = VisorColors.VesperaAccent,
                maxLines = 2,
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            VisorPanelShell(Modifier.fillMaxWidth()) {
                VisorText(
                    "СТАТУС МИССИИ: $missionStatus",
                    style = VisorType.micro,
                    color = VisorColors.VesperaAccent,
                )
                if (remainingMs > 0L) {
                    VisorText(
                        when {
                            showReturning -> "ВОЗВРАТ: ${formatDuration(remainingMs)}"
                            showOrbit -> "НА ОРБИТЕ: ${formatDuration(remainingMs)} / ${formatDuration(orbitMs)}"
                            else -> "ПРИБЫТИЕ ЧЕРЕЗ ${formatDuration(remainingMs)}"
                        },
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                }
                VisorText(
                    "СОСТАВ: " + if (missionShips.isEmpty()) "—" else
                        missionShips.entries.joinToString(" · ") {
                            "${it.key.hull.displayName} ${it.key.tier.name} ×${it.value}"
                        },
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 3,
                )
                VisorText(
                    "ПОВТОРНАЯ ОТПРАВКА ВТОРОГО ФЛОТА НА ЭТУ ЦЕЛЬ НЕДОСТУПНА",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (focusMission != null) {
                    VisorPrimaryButton(
                        label = "К ФЛОТУ →",
                        accent = accent,
                        onClick = {
                            onClose()
                            focusMission(assignedMission.missionId)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                    )
                }
                VisorSecondaryButton(
                    label = "ЗАКРЫТЬ",
                    accent = accent,
                    onClick = onClose,
                    modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                )
            }
        }
        return
    }

    if (launching) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VisorText(
                "ОПЕРАЦИЯ УЖЕ АКТИВНА · ОТПРАВКА ФЛОТА",
                style = VisorType.label,
                color = VisorColors.VesperaAccent,
                maxLines = 2,
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            VisorPanelShell(Modifier.fillMaxWidth()) {
                VisorText(
                    "Флот выводится на курс операции…",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.weight(1f))
            VisorSecondaryButton(
                label = "ЗАКРЫТЬ",
                accent = accent,
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
            )
        }
        return
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Закреплённая строка статуса сигнала (без дубля заголовка ActionDrawer).
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(
                imageVector = if (peaceful) VisorIcons.BuildingScanner else VisorIcons.FactionPirates,
                tint = if (peaceful) peacefulTextColor else VisorColors.PirateRaid,
                size = 14.dp,
            )
            VisorText(
                "ИСТЕКАЕТ: ${formatDuration(anomaly.expiresAt - now)} · " +
                    if (peaceful) "МИРНЫЙ СИГНАЛ" else "РИСК ${anomaly.riskLevel} · ЭТАПОВ ${anomaly.stages}",
                style = VisorType.micro,
                color = if (peaceful) peacefulTextColor else VisorColors.TextDim,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .scrollEdgeFade(height = 8.dp)
                .verticalScroll(bodyScroll)
                .padding(top = 4.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (sourcePlanets.size > 1) {
                VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.label, color = accent)
                // [V65h-2] Полные имена планет без обрезки (`KEPLER DRIF`) —
                // чипы идут вертикально на всю ширину панели.
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    sourcePlanets.forEach { origin ->
                        val originShipCount = if (peaceful) {
                            origin.stationedFleet.values.sum()
                        } else {
                            FleetLoadout.combatShips(origin.stationedFleet).values.sum()
                        }
                        VisorChip(
                            label = "${origin.name.uppercase(Locale.US)} · $originShipCount",
                            selected = origin.id == selectedOrigin.id,
                            accent = accent,
                            onClick = {
                                if (origin.id != selectedOriginId) {
                                    selectedOriginId = origin.id
                                    applyOriginDraft(origin)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
                        )
                    }
                }
            }
            VisorStatWell(Modifier.fillMaxWidth()) {
                PlanetStock(selectedOrigin.resources, accent)
            }
            VisorText(
                if (travelMs > 0L) "ПОЛЁТ ${formatDuration(travelMs)} + ОРБИТА ${formatDuration(orbitMs)}"
                else "ОРБИТАЛЬНАЯ ПРОЦЕДУРА: ${formatDuration(orbitMs)}",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
            if (isInterSystem && interSystemFuelGas > 0.5) {
                val beaconTag = if (dualBeaconActive) " (−25% маяки)" else ""
                VisorText(
                    "Топливо: ${formatAmount(interSystemFuelGas)} GAS$beaconTag",
                    style = VisorType.micro,
                    color = if (fuelInsufficient) VisorColors.Danger else VisorColors.Gas,
                    maxLines = 2,
                )
            }
            if (selectedFleet.isNotEmpty()) {
                VisorText(
                    "Трофейный отсек: до ${formatAmount(salvageHoldCapacity)}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary.copy(alpha = 0.88f),
                    maxLines = 1,
                )
            }
            VisorText("СТАТУС МИССИИ: НЕ НАЗНАЧЕНА", style = VisorType.micro, color = VisorColors.TextDim)
            if (anomaly.requiredShipClasses.isNotEmpty()) {
                VisorText("ТРЕБУЮТСЯ КОРАБЛИ: ${anomaly.requiredShipClasses.joinToString(", ") { it.displayName }}", style = VisorType.micro, color = VisorColors.VesperaAccent, maxLines = 2)
            }
            if (peaceful) {
                VisorText("МИРНЫЙ СИГНАЛ: ОХРАНЫ НЕТ", style = VisorType.micro, color = peacefulTextColor)
            } else {
                // [V24-06] Фракция охраны — по-русски, без сырого `Xylar Hive`.
                VisorText("ОХРАНА (${anomaly.guardFaction.displayNameRu}): ${anomaly.guardFleet.values.sum()} КОР.", style = VisorType.micro, color = VisorColors.ProgressAttack)
                if (Economy.revealsFleetComposition(scannerLevel)) {
                    VisorText(
                        "СОСТАВ ОХРАНЫ: ${anomaly.guardFleet.entries.joinToString(" · ") { "${it.key.hull.displayName} ${it.value}" }}",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 2,
                    )
                } else {
                    VisorText("СОСТАВ ОХРАНЫ: СКРЫТ (СКАНЕР УР.1)", style = VisorType.micro, color = VisorColors.TextDim)
                }
            }
            if (Economy.revealsAnomalyDetails(scannerLevel)) {
                // [V11-05] Только ненулевые части награды — как в карточках контрактов.
                val rewardParts = buildList {
                    if (anomaly.rewardResources.metal > 0.5) add("${formatAmount(anomaly.rewardResources.metal)} MTL")
                    if (anomaly.rewardResources.gas > 0.5) add("${formatAmount(anomaly.rewardResources.gas)} GAS")
                    if (anomaly.rewardResources.crystals > 0.5) add("${formatAmount(anomaly.rewardResources.crystals)} CRY")
                    if (anomaly.guaranteedVoidCores > 0L) add("${anomaly.guaranteedVoidCores} VC")
                }
                VisorText(
                    "НАГРАДА: " + if (rewardParts.isEmpty()) "—" else rewardParts.joinToString(" · "),
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                )
            } else {
                VisorText("НАГРАДА: ??? (СКАНЕР УР.2 ДЛЯ ТОЧНЫХ ДАННЫХ)", style = VisorType.micro, color = VisorColors.TextDim)
            }
            if (peaceful) {
                VisorText(
                    "БЕЗ НОСИТЕЛЯ ДОСТУПНЫ ПЕРЕХВАТЧИКИ И ТРАНСПОРТЫ — ТРАНСПОРТ ВМЕЩАЕТ БОЛЬШЕ ТРОФЕЕВ",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            if (activeMission != null) {
                VisorText(
                    "ФЛОТ В ПУТИ: ${formatDuration(activeMission.arrivalTime - now)}",
                    style = VisorType.label,
                    color = VisorColors.VesperaAccent,
                )
            }
            if (displayShips.isNotEmpty()) {
                if (peaceful) {
                    // [DR-06/V71a] Режим отряда: перехватчики/транспорты без носителя либо боевой флот с ним.
                    val peacefulFlagShips = FleetLoadout.combatShips(availableShips)
                    val canUseCombatFleet = FleetLoadout.flagshipCandidates(peacefulFlagShips).isNotEmpty()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VisorChip(
                            label = "ЛЁГКИЕ / ТРАНСПОРТ",
                            selected = !peacefulCombatFleet,
                            accent = VisorColors.AccentPrimary,
                            onClick = { peacefulCombatFleet = false },
                            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                        )
                        VisorChip(
                            label = "С НОСИТЕЛЕМ",
                            selected = peacefulCombatFleet,
                            accent = accent,
                            enabled = canUseCombatFleet,
                            onClick = { peacefulCombatFleet = true },
                            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                        )
                    }
                    VisorText(
                        if (peacefulCombatFleet) {
                            "БОЕВОЙ ФЛОТ С НОСИТЕЛЕМ · БЕЗ НЕГО ВЫЛЕТ ЗАБЛОКИРОВАН"
                        } else {
                            "ПЕРЕХВАТЧИКИ И ТРАНСПОРТ · НОСИТЕЛЬ НЕ ТРЕБУЕТСЯ"
                        },
                        style = VisorType.micro,
                        color = if (peacefulCombatFleet) VisorColors.Warning else peacefulTextColor,
                        maxLines = 2,
                    )
                    if (peaceful) {
                        // [QA-10/V71a] Страховка мирного сигнала.
                        VisorText(
                            "Без флагмана подходят Перехватчики и Транспорты — флот вернётся с добычей",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 2,
                        )
                    }
                } else {
                    // [QA-02] Флагман закреплён в шапке ядра флота: его нельзя
                    // выкрутить минусом в 0/1, счётчики ниже — только эскорт.
                    val flagshipCandidates = FleetLoadout.flagshipCandidates(displayShips)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(6.dp))
                            .border(0.8.dp, Color(0xFF2E526B).copy(alpha = 0.32f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorBadge(text = "★ НОСИТЕЛЬ · ФЛАГМАН", color = VisorColors.VoidCores)
                        VisorText(
                            flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (flagshipCandidates.size > 1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            flagshipCandidates.forEach { ship ->
                                VisorChip(
                                    label = "${ship.hull.displayName} ${ship.tier.name}",
                                    selected = ship == flagship,
                                    accent = VisorColors.VoidCores,
                                    onClick = {
                                        onFlagshipChange(selectedOrigin.id, ship)
                                        if ((selectedShips[ship] ?: 0) < 1) {
                                            selectedShips = selectedShips + (ship to 1)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                if (flagship != null && !peacefulWithoutFlagship) {
                    // [V65h-2] Вариант B: с выбранным флагманом летит строго его текущий эскорт
                    // из ангара. Состав только для чтения, без скачущих `+ / - / МАКС`.
                    val hangarEscorts = flagshipLoad?.escorts.orEmpty()
                        .filterKeys { FlagshipHangar.isHangarCapable(it) }
                        .filterValues { it > 0 }
                    val hangarUsed = FlagshipHangar.usedSlots(flagshipLoad?.escorts.orEmpty())
                    val hangarCap = FlagshipHangar.capacitySlots(flagship.tier)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(6.dp))
                            .border(0.8.dp, Color(0xFF2E526B).copy(alpha = 0.32f), RoundedCornerShape(6.dp))
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorBadge(text = "Ангар $hangarUsed / $hangarCap", color = VisorColors.VoidCores)
                            VisorText(
                                "ЭСКОРТ ФЛАГМАНА",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            if (onOpenFlagshipComposition != null || onOpenFleet != null) {
                                VisorSecondaryButton(
                                    label = "ИЗМЕНИТЬ СОСТАВ",
                                    accent = VisorColors.VoidCores,
                                    onClick = {
                                        if (onOpenFlagshipComposition != null) {
                                            onOpenFlagshipComposition(selectedOrigin, flagship)
                                        } else {
                                            onOpenFleet?.invoke()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                            }
                        }
                        if (hangarEscorts.isEmpty()) {
                            VisorText(
                                "Ангар пуст · загрузите эскорт в окне флагмана",
                                style = VisorType.micro,
                                color = VisorColors.TextDim,
                                maxLines = 2,
                            )
                        } else {
                            hangarEscorts.entries
                                .sortedWith(compareBy({ it.key.hull.ordinal }, { it.key.tier.ordinal }))
                                .forEach { (ship, count) ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VisorIcon(
                                            imageVector = VisorIcons.shipSilhouette(ship.hull),
                                            tint = VisorColors.VoidCores,
                                            size = 12.dp,
                                        )
                                        VisorText(
                                            "${ship.hull.displayName} ${ship.tier.name}",
                                            style = VisorType.micro,
                                            color = VisorColors.TextPrimary,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f),
                                        )
                                        VisorText("×$count", style = VisorType.micro, color = accent)
                                    }
                                }
                        }
                        VisorText(
                            "Эскорт летит строго из ангара флагмана",
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                            maxLines = 2,
                        )
                    }
                } else {
                    // [V62e-7b] «АВТОПОДБОР» вверху секции состава, до списка кораблей.
                    VisorButton(
                        label = "АВТОПОДБОР",
                        accent = accent,
                        enabled = displayShips.isNotEmpty(),
                        onClick = {
                            val first = if (peaceful) {
                                FleetLoadout.preferredPeacefulAnomalyShip(availableShips, anomaly.requiredShipClasses)
                                    ?: displayShips.keys.first()
                            } else {
                                flagship ?: displayShips.keys.first()
                            }
                            selectedShips = mapOf(first to 1)
                        },
                        modifier = Modifier.fillMaxWidth().height(22.dp),
                    )
                    countersShips.filterKeys { it.hull != ShipClass.CARRIER }.forEach { (ship, _) ->
                        val effectiveMax = FleetLoadout.escortSelectionMax(
                            ship = ship,
                            available = countersShips,
                            selected = selectedShips,
                            flagship = flagship.takeUnless { peacefulWithoutFlagship },
                        )
                        FleetShipSelectorRow(
                            ship = ship,
                            selectedCount = selectedShips[ship] ?: 0,
                            maxCount = effectiveMax,
                            isFlagship = false,
                            accent = accent,
                            controlsEnabled = escortEnabled,
                            stats = shipStatReadouts(ship),
                            onUpdateCount = { next ->
                                selectedShips = if (next == 0) selectedShips - ship else selectedShips + (ship to next)
                            },
                        )
                    }
                }
            } else {
                VisorText("НЕТ СВОБОДНОГО ФЛОТА НА ${selectedOrigin.name.uppercase(Locale.US)}", style = VisorType.micro, color = VisorColors.ProgressAttack)
                if (peacefulWithoutFlagship && hangarPeacefulCandidate != null && onUnloadOneFromFlagship != null) {
                    val (carrierShip, scoutShip) = hangarPeacefulCandidate
                    VisorSecondaryButton(
                        label = "ВЫГРУЗИТЬ 1 ИЗ ФЛАГМАНА",
                        accent = VisorColors.AccentHighlight,
                        onClick = { onUnloadOneFromFlagship(selectedOrigin.id, carrierShip, scoutShip) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                    )
                }
            }
            if ((displayShips.isEmpty() || (!peacefulWithoutFlagship && flagship == null)) &&
                (onOpenShipyard != null || onOpenFleet != null)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (onOpenShipyard != null) {
                        VisorSecondaryButton(
                            label = "К ВЕРФИ",
                            accent = accent,
                            onClick = { onOpenShipyard(selectedOrigin.id) },
                            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                        )
                    }
                    if (onOpenFleet != null) {
                        VisorSecondaryButton(
                            label = "ФЛОТ",
                            accent = VisorColors.AccentPrimary,
                            onClick = onOpenFleet,
                            modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                        )
                    }
                }
            }
            // [V63e] Запас снизу скролла, чтобы подсказка мирной аномалии
            // не срезалась закреплённым футером с кнопкой запуска.
            Spacer(Modifier.height(48.dp))
        }

        // Закреплённый низ: состав вылета, предупреждение и кнопка запуска.
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            val escortCountSelected = selectedFleet.entries
                .filter { it.key.hull != ShipClass.CARRIER && it.key.hull != ShipClass.CARGO }
                .sumOf { it.value }
            val freeCombatShipsAvailable = countersShips.entries
                .filter { it.key.hull != ShipClass.CARRIER && it.key.hull != ShipClass.CARGO }
                .sumOf { it.value }
            val loneCarrierWarning = !peacefulWithoutFlagship && hasFlagship &&
                escortCountSelected == 0 && freeCombatShipsAvailable > 0
            if (loneCarrierWarning) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.Warning.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                        .border(0.8.dp, VisorColors.Warning.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisorIcon(VisorIcons.AlertDamage, VisorColors.Warning, size = 12.dp)
                    VisorText(
                        "Флагман без эскорта",
                        style = VisorType.micro,
                        color = VisorColors.Warning,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    // [V63e] В 1 тап загружает доступный эскорт колонии в ангар флагмана
                    // и сразу обновляет состав и сводку вылета.
                    if (flagship != null) {
                        VisorChip(
                            label = "АВТО",
                            selected = false,
                            accent = VisorColors.Warning,
                            onClick = {
                                val hangar = flagshipLoad?.escorts.orEmpty()
                                var free = (FlagshipHangar.capacitySlots(flagship.tier) -
                                    FlagshipHangar.usedSlots(hangar)).coerceAtLeast(0)
                                val availableEscort = FleetLoadout.combatShips(selectedOrigin.stationedFleet)
                                    .filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO }
                                val nextSelected = selectedShips.toMutableMap()
                                nextSelected[flagship] = maxOf(nextSelected[flagship] ?: 0, 1)
                                availableEscort.keys
                                    .sortedWith(compareBy({ it.hull.ordinal }, { it.tier.ordinal }))
                                    .forEach { ship ->
                                        val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                                        val fits = minOf(availableEscort[ship] ?: 0, free / slot)
                                        if (fits > 0) {
                                            nextSelected[ship] = (nextSelected[ship] ?: 0) + fits
                                            free -= fits * slot
                                        }
                                    }
                                selectedShips = nextSelected
                                onAutoLoadFlagshipEscort?.invoke(selectedOrigin.id, flagship)
                            },
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 22.dp),
                        )
                    }
                }
            }
            if (selectedFleet.isNotEmpty()) {
                val fleetOrder = listOf(
                    ShipClass.CARRIER to "Носитель",
                    ShipClass.INTERCEPTOR to "Перехв.",
                    ShipClass.FIGHTER to "Истр.",
                    ShipClass.BOMBER to "Бомб.",
                    ShipClass.CARGO to "Трансп.",
                )
                val summaryParts = buildList {
                    fleetOrder.forEach { (hull, shortName) ->
                        val count = selectedFleet.entries
                            .filter { it.key.hull == hull }
                            .sumOf { it.value }
                        if (count > 0) add("$shortName ×$count")
                    }
                    if (!peacefulWithoutFlagship && hasFlagship && loadedTroopsCount > 0) {
                        add("Десант ×$loadedTroopsCount")
                    }
                }
                if (summaryParts.isNotEmpty()) {
                    VisorText(
                        summaryParts.joinToString(" · "),
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary.copy(alpha = 0.90f),
                        maxLines = 1,
                    )
                }
            }
            val anomalyHint = when {
                displayShips.isEmpty() -> "ЗАБЛОКИРОВАНО: НЕТ КОРАБЛЕЙ НА ${selectedOrigin.name.uppercase(Locale.US)}"
                !canLaunch -> "ЗАБЛОКИРОВАНО: ВЫБЕРИТЕ ХОТЯ БЫ ОДИН КОРАБЛЬ"
                missingRequired -> "ЗАБЛОКИРОВАНО: НУЖНЫ ${anomaly.requiredShipClasses.joinToString(", ") { it.displayName }}"
                !peaceful && !hasFlagship -> "ЗАБЛОКИРОВАНО: НУЖЕН НОСИТЕЛЬ-ФЛАГМАН В СОСТАВЕ"
                !peaceful && !hasCombatShip -> "ЗАБЛОКИРОВАНО: НУЖЕН БОЕВОЙ КОРАБЛЬ"
                fuelInsufficient -> "Недостаточно газа для межзвёздного прыжка: нужно ${interSystemFuelGas.toLong()} GAS"
                else -> null
            }
            combatOdds?.let { odds ->
                val verdictColor = combatVerdictColor(odds.verdict)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(verdictColor.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
                        .border(0.8.dp, verdictColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorBadge(text = odds.verdict.label, color = verdictColor)
                        VisorText(
                            odds.advice,
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    odds.tacticalHint?.let { hint ->
                        VisorText(
                            hint,
                            style = VisorType.micro,
                            color = VisorColors.AccentHighlight,
                            maxLines = 2,
                        )
                    }
                }
            }
            if (anomalyHint != null) {
                VisorText(
                    anomalyHint,
                    style = VisorType.micro,
                    color = if (fuelInsufficient) VisorColors.Danger else VisorColors.VesperaSecondary,
                    maxLines = 2,
                )
            }
            val launchEnabled = !launching && canLaunch && !missingRequired && !fuelInsufficient &&
                (peacefulWithoutFlagship || (hasFlagship && hasCombatShip))
            if (peaceful) {
                // [V47] Тактическая палитра Visor HUD v2.2: глубокий сине-стальной
                // фон и циановая обводка вместо фиолетовой заливки.
                VisorGlassButton(
                    label = "СБОР / ИССЛЕДОВАНИЕ",
                    accent = VisorColors.AccentPrimary,
                    enabled = launchEnabled,
                    onClick = {
                        if (!launching) {
                            launching = true
                            onRaid(selectedOrigin, selectedFleet)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
                )
            } else {
                VisorPrimaryButton(
                    label = "БОЕВОЙ ВЫЛЕТ (PvE)",
                    accent = accent,
                    enabled = launchEnabled,
                    onClick = {
                        if (!launching) {
                            launching = true
                            onRaid(selectedOrigin, selectedFleet)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
                )
            }
        }
    }
}

/**
 * [P16] Карточка раскрытой пиратской цитадели в межзвёздном пространстве.
 *
 * Показывает силу охраны, трофеи и таймер исчезновения. Кнопка отправляет
 * боевой флот с флагманом с выбранной колонии: состав — носитель и все
 * боевые корабли на орбите (транспорт в штурме не участвует).
 */
@Composable
fun CitadelActionContent(
    state: GameState,
    citadel: PirateCitadel,
    now: Long,
    accent: Color,
    onAttack: (Planet, Map<ShipType, Int>) -> Unit,
    onClose: () -> Unit = {},
) {
    // [V62e-4c] Штурм цитадели: выбор колонии-источника (автовыбор через
    // resolveReadyOrigin), выбор флагмана и состава эскорта через общий
    // FleetShipSelectorRow / FleetStepperRow и честная оценка соотношения сил.
    val ownedPlanets = state.planets.filter { planet -> planet.ownerId == state.player.id }
    val carrierColonies = ownedPlanets.filter { planet ->
        FleetLoadout.combatShips(planet.stationedFleet).keys.any { it.hull == ShipClass.CARRIER }
    }
    val autoOrigin = carrierColonies.takeIf { it.isNotEmpty() }?.let {
        FleetLoadout.resolveReadyOrigin(
            state = state,
            originOptions = it,
            fallbackOrigin = it.first(),
            targetSystemId = null,
        )
    }
    var selectedOriginId by remember(citadel.id) { mutableStateOf<String?>(autoOrigin?.id) }
    val selectedOrigin = carrierColonies.firstOrNull { it.id == selectedOriginId } ?: autoOrigin
    var selectedShips by remember(citadel.id) { mutableStateOf<Map<ShipType, Int>>(emptyMap()) }

    val displayShips = selectedOrigin?.let { FleetLoadout.combatShips(it.stationedFleet) }.orEmpty()
    val flagship = FleetLoadout.resolveFlagship(displayShips, null)
    val flagships = FleetLoadout.flagshipCandidates(displayShips)
    val flagshipReady = if (selectedOrigin != null && flagship != null) {
        FlagshipConditions.of(state.player, selectedOrigin.id, flagship).isCombatReady(now)
    } else {
        true
    }

    LaunchedEffect(citadel.id, selectedOrigin?.id) {
        val origin = selectedOrigin ?: return@LaunchedEffect
        val draft = FleetLoadout.draftForOrigin(origin = origin, includeFlagship = true)
        selectedShips = FleetLoadout.combatShips(draft.selectedShips)
    }
    LaunchedEffect(selectedOrigin?.id, displayShips) {
        var next = selectedShips
        if (flagship != null && (next[flagship] ?: 0) < 1) {
            next = next + (flagship to 1)
        }
        val clamped = FleetLoadout.clampEscortSelection(
            selected = next,
            available = displayShips,
            flagship = flagship,
        )
        if (clamped != selectedShips) selectedShips = clamped
    }

    val selectedFleet = selectedShips.filterValues { it > 0 }
    val hasFlagship = MissionRules.hasFlagship(selectedFleet)
    val guardFleet = PirateCitadelOps.guardFleet(citadel)
    val citadelDistance = selectedOrigin?.let { origin ->
        state.system(origin.systemId)?.let { sys -> PirateCitadelOps.distanceFrom(sys, citadel) }
    } ?: Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
    val citadelFuelGas = if (selectedOrigin != null && selectedFleet.isNotEmpty()) {
        Economy.interSystemFuelCost(
            ships = selectedFleet,
            distanceUnits = citadelDistance,
            dualBeaconActive = false,
            balanceConfig = state.balanceConfig,
        )
    } else {
        0.0
    }
    val citadelFuelInsufficient = selectedOrigin != null &&
        citadelFuelGas > Resources.EPSILON &&
        selectedOrigin.resources.gas < citadelFuelGas - Resources.EPSILON
    val citadelSalvageCap = remember(selectedFleet, state.techTree, state.balanceConfig) {
        FleetLoadout.salvageCapacity(selectedFleet, state.techTree, state.balanceConfig)
    }
    val citadelTacticalHint = remember(guardFleet) {
        CombatOddsRules.tacticalCounterHint(
            defenderShips = guardFleet,
            intelFreshness = com.voidalliances.core.model.ScoutFreshness.FRESH,
            revealAllowed = true,
        )
    }

    fun fleetPower(ships: Map<ShipType, Int>): Double =
        ships.entries.sumOf { (ship, count) ->
            (ship.stats.hp + ship.stats.shield + ship.stats.damage * 2.0) * count.coerceAtLeast(0)
        }
    val guardPower = fleetPower(guardFleet)
    val ourPower = fleetPower(selectedFleet)
    val oddsRatio = if (guardPower > 0.0) ourPower / guardPower else if (ourPower > 0.0) 2.0 else 0.0
    val (oddsText, oddsColor) = when {
        selectedFleet.isEmpty() -> "ВЫБЕРИТЕ ФЛОТ" to VisorColors.TextSecondary
        oddsRatio >= 1.25 -> "ВЫСОКИЕ ШАНСЫ" to VisorColors.Gas
        oddsRatio >= 0.8 -> "РИСКОВАННО" to VisorColors.Warning
        else -> "ОПАСНО: ПЕРЕВЕС ОХРАНЫ" to VisorColors.ProgressAttack
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        VisorText(
            "МЕЖЗВЁЗДЬЕ · СИЛА ОХРАНЫ ${citadel.powerTier} · ДО ИСЧЕЗНОВЕНИЯ ${formatDuration((citadel.expiresAtMs - now).coerceAtLeast(0L))}",
            style = VisorType.micro,
            color = VisorColors.PirateRaid,
            maxLines = 2,
        )
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).scrollEdgeFade(),
            contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(6.dp))
                        .border(0.8.dp, Color(0xFF2E526B).copy(alpha = 0.32f), RoundedCornerShape(6.dp))
                        .padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.FactionPirates, tint = VisorColors.PirateRaid, size = 13.dp)
                        VisorText(
                            citadel.name.uppercase(Locale.US),
                            style = VisorType.label,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    VisorStatWell(modifier = Modifier.fillMaxWidth()) {
                        HudResourceReadout(VisorIcons.ResourceMetal, citadel.rewardMetal, VisorColors.Metal, 11.dp)
                        HudResourceReadout(VisorIcons.ResourceGas, citadel.rewardGas, VisorColors.Gas, 11.dp)
                        HudResourceReadout(VisorIcons.ResourceCrystal, citadel.rewardCrystal, VisorColors.Crystals, 11.dp)
                    }
                    VisorText(
                        "ТРОФЕИ · +${citadel.rewardVc} VC · +${citadel.bonusFlagshipXp} XP ФЛАГМАНА",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                    VisorText(
                        "Нужен флагман. Охрана сильнее обычной аномалии.",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        maxLines = 2,
                    )
                }
            }
            if (carrierColonies.isEmpty()) {
                item {
                    VisorText(
                        "Нет готового флагмана на орбите колонии",
                        style = VisorType.micro,
                        color = VisorColors.Danger,
                        maxLines = 2,
                    )
                }
            } else if (selectedOrigin != null) {
                item {
                    VisorText("ИСТОЧНИК ВЫЛЕТА", style = VisorType.label, color = accent)
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        carrierColonies.forEach { origin ->
                            val originShips = FleetLoadout.combatShips(origin.stationedFleet).values.sum()
                            VisorChip(
                                label = "${origin.name.uppercase(Locale.US)} · $originShips",
                                selected = origin.id == selectedOrigin.id,
                                accent = accent,
                                onClick = {
                                    if (origin.id != selectedOrigin.id) selectedOriginId = origin.id
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
                            )
                        }
                    }
                }
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(6.dp))
                            .border(0.8.dp, Color(0xFF2E526B).copy(alpha = 0.32f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorBadge(text = "★ НОСИТЕЛЬ · ФЛАГМАН", color = VisorColors.VoidCores)
                            VisorText(
                                flagship?.let { "${it.hull.displayName} ${it.tier.name}" } ?: "НЕ ВЫБРАН",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (flagships.size > 1) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                flagships.forEach { ship ->
                                    VisorChip(
                                        label = "${ship.hull.displayName} ${ship.tier.name}",
                                        selected = ship == flagship,
                                        accent = VisorColors.VoidCores,
                                        onClick = {
                                            selectedShips = selectedShips
                                                .filterKeys { it.hull != ShipClass.CARRIER } + (ship to 1)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        if (flagship == null) {
                            VisorText(
                                "НУЖЕН ФЛАГМАН-НОСИТЕЛЬ НА ОРБИТЕ ЭТОЙ КОЛОНИИ",
                                style = VisorType.micro,
                                color = VisorColors.Danger,
                                maxLines = 2,
                            )
                        } else if (!flagshipReady) {
                            VisorText(
                                "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА: ФЛАГМАН НЕ ГОТОВ К ВЫЛЕТУ",
                                style = VisorType.micro,
                                color = VisorColors.Warning,
                                maxLines = 2,
                            )
                        }
                    }
                }
                displayShips.filterKeys { it.hull != ShipClass.CARRIER }.forEach { (ship, _) ->
                    item(key = "citadel-ship-${selectedOrigin.id}-${ship.id}") {
                        FleetShipSelectorRow(
                            ship = ship,
                            selectedCount = selectedShips[ship] ?: 0,
                            maxCount = FleetLoadout.escortSelectionMax(
                                ship = ship,
                                available = displayShips,
                                selected = selectedShips,
                                flagship = flagship,
                            ),
                            isFlagship = false,
                            accent = accent,
                            controlsEnabled = flagship != null,
                            stats = shipStatReadouts(ship),
                            onUpdateCount = { next ->
                                selectedShips = if (next == 0) {
                                    selectedShips - ship
                                } else {
                                    selectedShips + (ship to next)
                                }
                            },
                        )
                    }
                }
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F1D2B).copy(alpha = 0.80f), RoundedCornerShape(6.dp))
                            .border(0.8.dp, oddsColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        VisorText(
                            "ОЦЕНКА СИЛ · ФЛОТ ${formatAmount(ourPower)} ПРОТИВ ОХРАНЫ ${formatAmount(guardPower)}",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 2,
                        )
                        VisorText(
                            oddsText,
                            style = VisorType.label,
                            color = oddsColor,
                            maxLines = 2,
                        )
                        VisorText(
                            "ОХРАНА: ${guardFleet.values.sum()} КОР. · " +
                                guardFleet.entries.joinToString(" · ") {
                                    "${it.key.hull.displayName} ${it.key.tier.name} ×${it.value}"
                                },
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                            maxLines = 2,
                        )
                        if (selectedFleet.isNotEmpty()) {
                            VisorText(
                                "Трофейный отсек: до ${formatAmount(citadelSalvageCap)}",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary.copy(alpha = 0.90f),
                                maxLines = 1,
                            )
                            if (citadelFuelGas > 0.5) {
                                VisorText(
                                    "Топливо: ${formatAmount(citadelFuelGas)} GAS",
                                    style = VisorType.micro,
                                    color = if (citadelFuelInsufficient) VisorColors.Danger else VisorColors.Gas,
                                    maxLines = 1,
                                )
                            }
                        }
                        citadelTacticalHint?.let { hint ->
                            VisorText(
                                hint,
                                style = VisorType.micro,
                                color = VisorColors.AccentHighlight,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
        val launchEnabled = selectedOrigin != null &&
            selectedFleet.isNotEmpty() &&
            hasFlagship &&
            flagshipReady &&
            !citadelFuelInsufficient &&
            selectedFleet.keys.none { it.hull == ShipClass.CARGO }
        Column(
            Modifier.fillMaxWidth().padding(bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (selectedOrigin != null && !launchEnabled) {
                val hint = when {
                    flagship == null -> "НУЖЕН ФЛАГМАН-НОСИТЕЛЬ"
                    !flagshipReady -> "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА: ФЛАГМАН НЕ ГОТОВ"
                    !hasFlagship -> "ВЫБЕРИТЕ ФЛАГМАН В СОСТАВЕ ФЛОТА"
                    selectedFleet.isEmpty() -> "ВЫБЕРИТЕ ХОТЯ БЫ ОДИН КОРАБЛЬ"
                    citadelFuelInsufficient -> "Недостаточно газа для межзвёздного прыжка: нужно ${citadelFuelGas.toLong()} GAS"
                    else -> "ПРОВЕРЬТЕ СОСТАВ ФЛОТА"
                }
                VisorText(
                    hint,
                    style = VisorType.micro,
                    color = if (citadelFuelInsufficient) VisorColors.Danger else VisorColors.Warning,
                    maxLines = 2,
                )
            }
            VisorPrimaryButton(
                label = if (selectedFleet.isEmpty()) {
                    "ШТУРМОВАТЬ ЦИТАДЕЛЬ"
                } else {
                    "ШТУРМОВАТЬ ЦИТАДЕЛЬ · ${selectedFleet.values.sum()} КОР."
                },
                accent = VisorColors.PirateRaid,
                enabled = launchEnabled,
                onClick = {
                    val origin = selectedOrigin
                    if (origin != null) onAttack(origin, selectedFleet)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
            )
            VisorSecondaryButton(
                label = "ЗАКРЫТЬ",
                accent = accent,
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
            )
        }
    }
}

/** [V64f] Запрос на старт стройки при занятой очереди планеты. */
data class PendingBusyStart(
    val planetId: String,
    val slotId: Int,
    val type: BuildingType
)

/**
 * [V64f] Компактный блок 5-звёздочной оценки богатства планеты (`MTL/GAS/CRY`)
 * и биомной эффективности для фракции игрока.
 */
@Composable
fun PlanetRatingBlock(
    planet: Planet,
    faction: Faction,
    config: BalanceConfig = BalanceConfig.default(),
    modifier: Modifier = Modifier
) {
    val rating = remember(planet.biome, planet.resourceBonus, faction, config) {
        PlanetRatingRules.evaluate(planet, faction, config)
    }
    val biomeColor = when (rating.biome.tier) {
        BiomeEfficiencyTier.OPTIMAL -> VisorColors.Gas
        BiomeEfficiencyTier.NEUTRAL -> VisorColors.TextSecondary
        BiomeEfficiencyTier.COMPLEX -> VisorColors.Warning
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RatingStarGroup("MTL", VisorColors.Metal, rating.stars.metal)
            RatingStarGroup("GAS", VisorColors.Gas, rating.stars.gas)
            RatingStarGroup("CRY", VisorColors.Crystals, rating.stars.crystals)
        }
        VisorText(
            rating.biome.statusLabel,
            style = VisorType.micro.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
            color = biomeColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RatingStarGroup(label: String, color: Color, stars: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VisorText(
            label,
            style = VisorType.micro.copy(fontSize = 8.sp, lineHeight = 9.sp),
            color = color,
            maxLines = 1,
            softWrap = false
        )
        StarRow(stars = stars, color = color)
    }
}

@Composable
private fun StarRow(stars: Int, color: Color) {
    val count = PlanetRatingRules.MAX_STARS
    Canvas(modifier = Modifier.width((count * 8).dp).height(9.dp)) {
        val cell = size.width / count
        val outer = minOf(cell * 0.46f, size.height * 0.48f)
        val inner = outer * 0.42f
        for (index in 0 until count) {
            val cx = cell * (index + 0.5f)
            val cy = size.height / 2f
            val path = Path()
            for (point in 0 until 10) {
                val angle = -PI / 2.0 + point * PI / 5.0
                val radius = if (point % 2 == 0) outer else inner
                val x = cx + (cos(angle) * radius).toFloat()
                val y = cy + (sin(angle) * radius).toFloat()
                if (point == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            if (index < stars) {
                drawPath(path, color)
            } else {
                drawPath(path, color.copy(alpha = 0.55f), style = Stroke(width = 1.dp.toPx()))
            }
        }
    }
}

/**
 * [V64f] Тактический диалог перехвата занятой очереди строительства.
 * Цена ускорения и проверка ресурсов пересчитываются на лету по актуальному
 * состоянию планеты; при нехватке VC или ресурсов кнопка подтверждения
 * заблокирована с понятной причиной.
 */
@Composable
fun BusyQueueConfirmOverlay(
    pending: PendingBusyStart?,
    state: GameState,
    now: Long,
    balanceConfig: BalanceConfig,
    onDismiss: () -> Unit,
    onConfirm: (BusyQueueIntercept) -> Unit,
    notice: String? = null,
) {
    if (notice != null) {
        Box(
            modifier = Modifier.fillMaxSize().zIndex(41f),
            contentAlignment = Alignment.BottomCenter
        ) {
            VisorToast(
                message = notice,
                tone = VisorColors.AccentHighlight,
                prefix = "ГОТОВО",
                modifier = Modifier.padding(bottom = 54.dp)
            )
        }
    }
    if (pending == null) return
    val planet = state.planet(pending.planetId)
    val intercept = planet?.let {
        BusyQueueInterceptRules.evaluate(
            planet = it,
            newSlotId = pending.slotId,
            newType = pending.type,
            voidCores = state.player.voidCores,
            now = now,
            config = balanceConfig
        )
    }
    if (intercept == null) {
        LaunchedEffect(pending) { onDismiss() }
        return
    }
    VisorModalBackdrop(
        onDismiss = onDismiss,
        modifier = Modifier.zIndex(41f),
        compact = true
    ) {
        VisorModalSurface(
            // [V65d-1] Компактная модалка ~52–56% ширины ландшафта (800×360 -> ~432 dp).
            modifier = Modifier.fillMaxWidth(0.54f).widthIn(max = 440.dp),
            compact = true,
            accent = if (intercept.speedupCost > 0L) VisorColors.VoidCores else VisorColors.AccentPrimary,
            contentPadding = PaddingValues(8.dp)
        ) {
            VisorModalHeader(
                title = "ОЧЕРЕДЬ СТРОИТЕЛЬСТВА ЗАНЯТА",
                subtitle = planet?.name?.uppercase(Locale.US),
                onClose = onDismiss,
                accent = if (intercept.speedupCost > 0L) VisorColors.VoidCores else VisorColors.AccentPrimary
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                VisorPanelShell(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        VisorText(
                            "СЕЙЧАС: ${intercept.busyType?.displayName?.uppercase(Locale.US) ?: "СТРОЙКА"}",
                            style = VisorType.micro,
                            color = VisorColors.VesperaAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        VisorText(
                            "ОСТАЛОСЬ ${formatDuration(intercept.busyRemainingMs)}",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 1
                        )
                        VisorText(
                            "НОВАЯ: ${intercept.newType.displayName.uppercase(Locale.US)}",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        VisorText(
                            "${formatAmount(intercept.newCost.metal)} MTL · " +
                                "${formatAmount(intercept.newCost.gas)} GAS · " +
                                "${formatAmount(intercept.newCost.crystals)} CRY",
                            style = VisorType.micro,
                            color = if (intercept.hasEnoughResources) VisorColors.TextDim else VisorColors.ProgressAttack,
                            maxLines = 2
                        )
                    }
                }
                VisorText(
                    intercept.prompt,
                    style = VisorType.body,
                    color = VisorColors.TextPrimary,
                    maxLines = 3
                )
                intercept.blockReason?.let { reason ->
                    VisorText(
                        reason,
                        style = VisorType.micro,
                        color = VisorColors.Danger,
                        maxLines = 3
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VisorSecondaryButton(
                        label = "ОТМЕНА",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 30.dp)
                    )
                    VisorPrimaryButton(
                        label = if (intercept.speedupCost == 0L) {
                            "БЕСПЛАТНО И ЗАПУСТИТЬ"
                        } else {
                            intercept.confirmLabel
                        },
                        accent = if (intercept.speedupCost > 0L) VisorColors.VoidCores else VisorColors.AccentPrimary,
                        enabled = intercept.canConfirm,
                        onClick = { onConfirm(intercept) },
                        modifier = Modifier.weight(2f).heightIn(min = 30.dp)
                    )
                }
            }
        }
    }
}
