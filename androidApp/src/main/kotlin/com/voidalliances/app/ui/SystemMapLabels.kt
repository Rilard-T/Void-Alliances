package com.voidalliances.app.ui

import com.voidalliances.app.R
import com.voidalliances.app.render.CrossSystemLeg
import com.voidalliances.app.render.ProjectionSnapshot
import com.voidalliances.app.render.SceneLayout
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.rememberProjectionFrame
import com.voidalliances.app.render.rememberProjectionSnapshotState
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.model.AiSkirmishKind
import com.voidalliances.core.model.AllianceRules
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.render.SystemTapResolver
import com.voidalliances.core.tutorial.PrologueTracker
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import com.voidalliances.app.ui.hud.HudAssetIcon
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudTokens
import com.voidalliances.app.ui.hud.LocalHudChromeV41
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun BoxScope.SystemMapLabelsOverlay(
    state: GameState,
    accent: Color,
    activeSystemId: String?,
    system: StarSystem?,
    planets: List<Planet>,
    anomalies: List<SpaceAnomaly>,
    missions: List<FleetMission>,
    stationedFleetPlanets: List<Planet>,
    projection: ScreenProjection?,
    frame: FloatArray,
    density: Density,
    maxW: Dp,
    maxH: Dp,
    now: Long,
    showLabels: Boolean,
    showHeaderLabel: Boolean,
    labelInsets: WindowInsets,
    selectedMissionId: String?,
    selectedStationedFleetPlanetId: String?,
    onPlanet: (Planet) -> Unit,
    onAnomaly: (SpaceAnomaly) -> Unit,
    onMission: (FleetMission) -> Unit,
    onStationedFleet: (Planet) -> Unit,
) {
    // [V44] Размер подписей планет и флотов карты системы из `HUD & 3D TUNER`.
    val mapLabelScale = com.voidalliances.app.ui.hud.LocalHudTuner.current
        .mapLabelTextScale.coerceIn(0.5f, 2.5f)
    // [V62e-7b] Подписи карты: SansSerif, ровный трекинг и табличные цифры.
    val mapLabelStyle = remember(mapLabelScale) {
        VisorType.micro.copy(
            fontSize = VisorType.micro.fontSize * mapLabelScale,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.4.sp,
            fontFeatureSettings = "tnum",
        )
    }
    // [V63c-02] Безопасная нижняя зона над фиксированным доком `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`,
    // чтобы подписи нижних орбит (напр. `BELLONA 5` / `ORION 5`) не уходили под док.
    val hudRefScale = (maxH.value / 640f).coerceIn(0.55f, 1.25f)
    val dockSafeBottomDp = (128f * hudRefScale).dp.coerceIn(76.dp, 134.dp)
    val safeLabelMaxTop = (maxH - dockSafeBottomDp - 26.dp).coerceAtLeast(58.dp)
    val anomalyComfortPx = with(density) { SystemTapResolver.ANOMALY_TAP_COMFORT_DP.dp.toPx() }
    val anomalyCandidates = anomalies.mapIndexedNotNull { aIdx, _ ->
        val aProjIdx = planets.size + aIdx
        if (projection != null && frame.size >= aProjIdx * 3 + 3 && frame[aProjIdx * 3 + 2] > 0.5f) {
            SystemTapResolver.AnomalyCandidate(
                index = aIdx,
                x = frame[aProjIdx * 3],
                y = frame[aProjIdx * 3 + 1],
            )
        } else {
            null
        }
    }
    val latestAnomalies by rememberUpdatedState(anomalies)
    val latestAnomalyCandidates by rememberUpdatedState(anomalyCandidates)
    val latestOnAnomaly by rememberUpdatedState(onAnomaly)
    if (showLabels) {
    // [MAP-03] Подписи планет в плотных системах не должны наезжать друг
    // на друга: занятые места сдвигают следующие подписи вверх.
    // [T6] На максимальном зуме-ауте диски планет крошечные, поэтому
    // второстепенные подписи скрываем и оставляем только свои колонии.
    val farOut = projection?.let { pr ->
        planets.isNotEmpty() && (0 until planets.size).all { pr.radiusPx(it) < 14f }
    } ?: false
    val anyOwnPlanetInSystem = planets.any { it.ownerId == state.player.id }
    val placedLabelSpots = mutableListOf<Pair<Dp, Dp>>()
    // [V29-03] Прямоугольники уже поставленных подписей планет (в dp).
    // Метки флотов ниже ищут свободное место, чтобы не закрывать текст.
    val planetLabelRects = mutableListOf<Rect>()
    fun markerRect(top: Dp, left: Dp, width: Dp, height: Dp): Rect =
        Rect(left.value, top.value, (left + width).value, (top + height).value)

    /** Ставит метку в свободное место: исходная точка, выше или ниже подписи. */
    fun freeMarkerTop(desiredTop: Dp, left: Dp, width: Dp, height: Dp): Dp {
        val maxTop = (maxH - dockSafeBottomDp - height).coerceAtLeast(3.dp)
        fun fits(top: Dp): Boolean =
            planetLabelRects.none { it.overlaps(markerRect(top, left, width, height)) }
        var top = desiredTop.coerceIn(3.dp, maxTop)
        repeat(3) {
            val hit = planetLabelRects.firstOrNull {
                it.overlaps(markerRect(top, left, width, height))
            } ?: return top
            val above = hit.top.dp - height - 3.dp
            top = if (above >= 3.dp && fits(above)) above else hit.bottom.dp + 3.dp
            top = top.coerceIn(3.dp, maxTop)
        }
        return top
    }
    val anomalyExclusionRects = anomalyCandidates.map { cand ->
        val ax = with(density) { cand.x.toDp() }
        val ay = with(density) { cand.y.toDp() }
        val pad = 14.dp
        markerRect(
            top = ay - pad,
            left = ax - pad,
            width = pad * 2f,
            height = pad * 2f,
        )
    }
    val minCaptureHq = state.balanceConfig.capture.minimumHqLevel
    val ownMaxHq = state.planets
        .filter { it.ownerId == state.player.id }
        .maxOfOrNull { it.hqLevel } ?: 0
    planets.forEachIndexed { index, p ->
        val hasProjection = projection != null && frame.size >= index * 3 + 3
        if (hasProjection && frame[index * 3 + 2] <= 0.5f) return@forEachIndexed
        val posX: Dp
        val posY: Dp
        if (hasProjection) {
            posX = with(density) { frame[index * 3].toDp() }
            posY = with(density) { frame[index * 3 + 1].toDp() }
        } else {
            posX = maxW * (0.2f + (index % 3) * 0.3f)
            posY = maxH * (0.35f + (index / 3) * 0.3f)
        }
        val isOwn = p.ownerId == state.player.id
        if (farOut) {
            // Нет своих колоний в системе — оставляем две подписи.
            if (anyOwnPlanetInSystem && !isOwn) return@forEachIndexed
            if (!anyOwnPlanetInSystem && index >= 2) return@forEachIndexed
        }
        val incomingRaid = state.activeRaids
            .filter { it.targetPlanetId == p.id && it.arrivesAt > now }
            .minByOrNull { it.arrivesAt }
        val ringColor = when {
            incomingRaid != null -> VisorColors.PirateRaid
            isOwn -> accent
            p.ownerId != null -> state.playerById(p.ownerId)?.faction?.let { VisorColors.RivalAccent } ?: VisorColors.RivalAccent
            else -> VisorColors.TextDim
        }
        val hasDamaged = isOwn && CaptureDamage.planetNeedsRepair(p)
        val currentPlanet by rememberUpdatedState(p)
        val currentOnPlanet by rememberUpdatedState(onPlanet)
        // [V46] Чистые подписи планет в стиле Visor HUD v2.2: без серой коробки,
        // чистый белый/светло-голубой текст с мягкой тёмной тенью, смещённый
        // вправо от края сферы на `radius + 8 dp` (у правого края экрана — влево).
        val planetRadiusPx = if (hasProjection) projection?.radiusPx(index) ?: 0f else 0f
        val planetRadiusDp = with(density) { planetRadiusPx.toDp() }.coerceAtLeast(10.dp)
        val labelBoxW = 156.dp
        val estLabelW = 128.dp
        val rightStartX = posX + planetRadiusDp + 8.dp
        val placeLeft = rightStartX + estLabelW > maxW - 14.dp
        val boxLeftX = if (placeLeft) {
            (posX - planetRadiusDp - 8.dp - labelBoxW).coerceAtLeast(8.dp)
        } else {
            rightStartX.coerceAtMost((maxW - labelBoxW - 6.dp).coerceAtLeast(8.dp))
        }
        val anchorX = if (placeLeft) {
            posX - planetRadiusDp - 8.dp - 54.dp
        } else {
            rightStartX + 54.dp
        }
        val occupiedLeft = if (placeLeft) {
            (posX - planetRadiusDp - 8.dp - 110.dp).coerceAtLeast(8.dp)
        } else {
            rightStartX
        }
        val baseLabelTop = (posY - 12.dp).coerceIn(58.dp, safeLabelMaxTop)
        var labelTop = baseLabelTop
        var labelAttempts = 0
        while (
            labelAttempts < 10 &&
            (
                placedLabelSpots.any { (spotX, spotY) ->
                    kotlin.math.abs((spotX - anchorX).value) < 126f &&
                        kotlin.math.abs((spotY - labelTop).value) < 22f
                } ||
                    anomalyExclusionRects.any { rect ->
                        rect.overlaps(markerRect(labelTop, occupiedLeft, 114.dp, 24.dp))
                    }
                )
        ) {
            val preferredStep = if (labelAttempts % 2 == 0) -1 else 1
            val mag = (labelAttempts / 2 + 1) * 22f
            val rawCandidate = baseLabelTop + (preferredStep * mag).dp
            val candidateTop = if (rawCandidate > safeLabelMaxTop) {
                baseLabelTop - mag.dp
            } else {
                rawCandidate
            }
            labelTop = candidateTop.coerceIn(58.dp, safeLabelMaxTop)
            labelAttempts++
        }
        val clampedTop = labelTop.coerceIn(58.dp, safeLabelMaxTop)
        placedLabelSpots += anchorX to clampedTop
        planetLabelRects += markerRect(clampedTop, occupiedLeft, 110.dp, 24.dp)
        // [V63d] Резервируем экранный диск самой планеты, чтобы бейдж
        // чужого или своего флота никогда не ложился поверх соседней сферы.
        val discPad = planetRadiusDp + 4.dp
        planetLabelRects += markerRect(
            top = posY - discPad,
            left = posX - discPad,
            width = discPad * 2f,
            height = discPad * 2f,
        )
        val isRivalPlayerPlanet = p.ownerId != null && !isOwn && state.playerById(p.ownerId) != null
        val isUnderProtectorate = isRivalPlayerPlanet && (ownMaxHq < minCaptureHq || p.hqLevel < minCaptureHq)
        val labelShadowStyle = mapLabelStyle.copy(
            shadow = Shadow(
                color = Color(0xEB020610),
                offset = Offset(0f, 1.5f),
                blurRadius = 5f,
            ),
        )
        var labelRowOffset by remember(p.id) { mutableStateOf(Offset.Zero) }
        val latestLabelBoxLeftPx by rememberUpdatedState(with(density) { boxLeftX.toPx() })
        val latestLabelBoxTopPx by rememberUpdatedState(with(density) { clampedTop.toPx() })
        val latestPlanetCenterX by rememberUpdatedState(with(density) { posX.toPx() })
        val latestPlanetCenterY by rememberUpdatedState(with(density) { posY.toPx() })
        Box(
            Modifier
                .offset(x = boxLeftX, y = clampedTop)
                .width(labelBoxW)
                .heightIn(min = 24.dp),
            contentAlignment = if (placeLeft) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Row(
                Modifier
                    .wrapContentWidth()
                    .heightIn(min = 22.dp)
                    .onGloballyPositioned { labelRowOffset = it.positionInParent() }
                    .pointerInput(p.id) {
                        detectTapGestures { tapOffset ->
                            val tapX = latestLabelBoxLeftPx + labelRowOffset.x + tapOffset.x
                            val tapY = latestLabelBoxTopPx + labelRowOffset.y + tapOffset.y
                            val anomalyIdx = SystemTapResolver.pickAnomalyOverBadge(
                                tapX = tapX,
                                tapY = tapY,
                                badgeCenterX = latestPlanetCenterX,
                                badgeCenterY = latestPlanetCenterY,
                                anomalies = latestAnomalyCandidates,
                                anomalyComfortPx = anomalyComfortPx,
                            )
                            val hitAnomaly = latestAnomalies.getOrNull(anomalyIdx)
                            if (hitAnomaly != null) {
                                latestOnAnomaly(hitAnomaly)
                            } else {
                                currentOnPlanet(currentPlanet)
                            }
                        }
                    }
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (incomingRaid != null) {
                    VisorIcon(
                        imageVector = VisorIcons.FactionPirates,
                        tint = VisorColors.Danger,
                        size = 10.dp,
                    )
                } else {
                    Box(
                        Modifier
                            .size(6.dp)
                            .drawBehind {
                                drawCircle(
                                    color = Color(0xB3020610),
                                    radius = size.minDimension * 0.85f,
                                )
                                if (isOwn) {
                                    drawCircle(
                                        color = ringColor.copy(alpha = 0.35f),
                                        radius = size.minDimension * 1.15f,
                                    )
                                }
                            }
                            .background(ringColor, CircleShape),
                    )
                }
                VisorText(
                    shortLabel(p.name, 18).uppercase(Locale.US),
                    style = labelShadowStyle,
                    color = when {
                        incomingRaid != null -> VisorColors.PirateRaid
                        isOwn -> Color(0xFFF2F8FF)
                        else -> Color(0xFFD2E6FA)
                    },
                    maxLines = 1,
                )
                // [V63d] Компактная мини-иконка штаба + цифра уровня вместо `Ш4 / Ш1 / Ш0`;
                // у вражеской планеты под протекторатом — уровень штаба и щит протектората.
                if (isOwn || isUnderProtectorate) {
                    val hqTint = if (isOwn) accent else ringColor
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(
                            imageVector = VisorIcons.BuildingHq,
                            tint = hqTint,
                            size = 10.dp,
                        )
                        VisorText(
                            "${p.hqLevel}",
                            style = labelShadowStyle,
                            color = hqTint,
                            maxLines = 1,
                        )
                        if (isUnderProtectorate) {
                            VisorIcon(
                                imageVector = VisorIcons.ShieldDefense,
                                tint = VisorColors.AccentHighlight,
                                size = 10.dp,
                            )
                        }
                    }
                }
                if (hasDamaged) {
                    VisorText(
                        "!",
                        style = VisorType.micro.copy(
                            shadow = Shadow(Color(0xEB020610), Offset(0f, 1f), 4f),
                        ),
                        color = VisorColors.ProgressAttack,
                    )
                }
            }
        }
    }

    // [V41-04] Рамки событий рисует отдельный `SystemAnomalyLayer`: он
    // не гаснет вместе с подписями планет при движении камеры.

    // [V57] Исключаем центральный диск Солнца из зоны размещения бейджей флотов/гарнизонов.
    val sunCenterX = maxW * 0.5f
    val sunCenterY = maxH * 0.40f
    planetLabelRects += markerRect(sunCenterY - 36.dp, sunCenterX - 42.dp, 84.dp, 72.dp)

    missions.forEachIndexed { mIdx, mission ->
        val projIdx = planets.size + anomalies.size + mIdx
        val hasProjection = projection != null && frame.size >= projIdx * 3 + 3
        if (!hasProjection || frame[projIdx * 3 + 2] <= 0.5f) return@forEachIndexed
        val posX = with(density) { frame[projIdx * 3].toDp() }
        val posY = with(density) { frame[projIdx * 3 + 1].toDp() }
        val isArrived = mission.status == MissionStatus.ARRIVED
        val isReturning = mission.status == MissionStatus.RETURNING
        // [V63d] На границе `arrivalTime` не залипаем в `ВАРП · 00:00`:
        // если миссия входит в орбитальную процедуру, сразу показываем `ОРБ · 00:10`,
        // а секунды обратного отсчёта округляем вверх (`ceil`), как в `WarpJumpWindow`.
        val isFlagshipRelocation = mission.missionType == MissionType.DEPLOY &&
            MissionRules.hasFlagship(mission.ships)
        val orbitProcedureMs = MissionRules.orbitProcedureMs(mission, state.balanceConfig)
        val visualArrived = isArrived || (
            mission.status == MissionStatus.IN_TRANSIT &&
                now >= mission.arrivalTime &&
                !isFlagshipRelocation &&
                orbitProcedureMs > 0L
            )
        val isCross = state.isCrossSystem(mission)
        val warpIndication = if (isCross && !visualArrived) {
            state.crossSystemLegs(activeSystemId)[mission.missionId]?.let { leg ->
                WarpJumpWindow.indication(
                    mission = mission,
                    now = now,
                    departing = WarpJumpWindow.departing(isReturning, leg.leaving),
                    hostile = state.isHostileOwner(mission.ownerId),
                )
            }
        } else {
            null
        }
        // Тревога — только для враждебного/пиратского флота; свой и
        // союзный идут в штатной палитре без тревожного сигнала.
        val warpColor = warpIndication?.let { indication ->
            when {
                indication.tone == WarpJumpWindow.Tone.ALERT -> VisorColors.PirateRaid
                mission.ownerId == state.player.id -> accent
                state.isFriendlyOwner(mission.ownerId) -> VisorColors.RivalAccent
                else -> VisorColors.TextPrimary
            }
        }
        // Свой, союзный и нейтральный флот всегда в спокойной окраске на всех
        // фазах полёта (включая ТРАНСПОРТ MK1 / CARGO); тревожный красный
        // разрешён только враждебным и пиратским флотам.
        val hostile = state.isHostileOwner(mission.ownerId)
        val friendlyColor = when {
            mission.ownerId == state.player.id -> accent
            state.isFriendlyOwner(mission.ownerId) -> VisorColors.RivalAccent
            isReturning -> accent
            else -> VisorColors.TextPrimary
        }
        val targetAnomaly = mission.targetAnomalyId?.let { state.anomaly(it) }
        val isPeacefulAnomaly = targetAnomaly?.isPeaceful == true ||
            (mission.targetAnomalyId != null && mission.missionType == MissionType.SPY)
        val badgeColor = when {
            warpColor != null -> warpColor
            hostile -> VisorColors.ProgressAttack
            visualArrived -> VisorColors.AegisAccent
            isReturning -> accent
            mission.targetAnomalyId != null && isPeacefulAnomaly -> VisorColors.XylarAccent
            mission.targetAnomalyId != null -> VisorColors.VesperaAccent
            else -> friendlyColor
        }
        val prefix = when {
            warpIndication != null -> WarpJumpWindow.countdownLabel(
                warpIndication.remainingMs,
                warpIndication.entering,
            )
            visualArrived -> "ОРБ"
            isCross && isReturning -> "ВАРП ВХ"
            isCross -> "ВАРП"
            isReturning -> "ДОМ"
            mission.targetAnomalyId != null && isPeacefulAnomaly -> "РАЗВЕДКА"
            mission.targetAnomalyId != null -> "РЕЙД"
            else -> missionTag(mission.missionType)
        }
        val remaining = if (visualArrived) {
            val orbitEnds = if (isArrived && mission.orbitEndsAt > 0L) {
                mission.orbitEndsAt
            } else {
                mission.arrivalTime + orbitProcedureMs
            }
            val remMs = (orbitEnds - now).coerceAtLeast(1L)
            formatDuration(((remMs + 999L) / 1000L) * 1000L)
        } else {
            val remMs = (mission.arrivalTime - now).coerceAtLeast(0L)
            if (remMs > 0L) formatDuration(((remMs + 999L) / 1000L) * 1000L) else "00:01"
        }
        val isSelected = selectedMissionId == mission.missionId
        val currentMission by rememberUpdatedState(mission)
        val currentOnMission by rememberUpdatedState(onMission)
        // [V24-15] Метка флота стоит ровно на проекции 3D-корабля из
        // текущего кадра (орбита или полёт): угол и радиус совпадают с
        // моделью, а не считаются отдельной дугой вокруг планеты.
        // [V26-10] Якорь 2D-метки — точная проекция 3D-корабля:
        // иконка центрируется на ней без собственного вертикального сдвига.
        val iconX = posX.coerceIn(12.dp, (maxW - 12.dp).coerceAtLeast(12.dp))
        val iconY = posY.coerceIn(12.dp, (maxH - 12.dp).coerceAtLeast(12.dp))
        Box(
            Modifier
                .offset(x = iconX - 12.dp, y = iconY - 12.dp)
                .size(24.dp)
                .pointerInput(mission.missionId) {
                    detectTapGestures { currentOnMission(currentMission) }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.width / 2f
                drawCircle(
                    color = badgeColor.copy(alpha = if (isSelected) 0.30f else 0.14f),
                    radius = r,
                )
                drawCircle(
                    color = badgeColor.copy(alpha = if (isSelected) 0.95f else 0.65f),
                    radius = r,
                    style = Stroke(1.dp.toPx()),
                )
            }
        }
        // [V24-14] Бейдж активной миссии — отдельная плашка над кораблём:
        // не наезжает на подпись планеты и на саму иконку флота.
        val badgeWidth = 88.dp
        val badgeHeight = 18.dp
        // [V27-05] Плашка флота `A` отодвинута от названия планеты:
        // больше 10 dp вправо и выше на 40 dp, затем `freeMarkerTop`
        // добирает пересечение с прямоугольниками подписей.
        val badgeX = (iconX + 18.dp)
            .coerceAtMost((maxW - 92.dp).coerceAtLeast(6.dp))
        // [V29-03] Плашка не закрывает подпись планеты: при пересечении
        // уходит под или над ней, а не поверх текста в центре.
        val badgeY = freeMarkerTop(
            desiredTop = (iconY - 40.dp).coerceAtLeast(4.dp),
            left = badgeX,
            width = badgeWidth,
            height = badgeHeight,
        )
        Box(
            Modifier
                .offset(x = badgeX, y = badgeY)
                .width(badgeWidth)
                .pointerInput(mission.missionId) {
                    detectTapGestures { currentOnMission(currentMission) }
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier
                    .background(VisorColors.Panel.copy(alpha = 0.90f), RoundedCornerShape(2.dp))
                    .border(
                        if (isSelected) 1.4.dp else 1.dp,
                        badgeColor.copy(alpha = if (isSelected) 0.95f else 0.72f),
                        RoundedCornerShape(2.dp),
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                VisorText(
                    if (warpIndication != null) prefix else "$prefix · $remaining",
                    style = VisorType.micro,
                    color = badgeColor,
                )
            }
        }
    }

    stationedFleetPlanets.forEachIndexed { _, planet ->
        val pIdx = planets.indexOfFirst { it.id == planet.id }
        if (pIdx < 0) return@forEachIndexed
        val hasPlanetProj = projection != null && frame.size >= pIdx * 3 + 3
        if (!hasPlanetProj || frame[pIdx * 3 + 2] <= 0.5f) return@forEachIndexed
        val planetX = with(density) { frame[pIdx * 3].toDp() }
        val planetY = with(density) { frame[pIdx * 3 + 1].toDp() }
        val planetRadiusPx = projection?.radiusPx(pIdx) ?: 0f
        val planetRadiusDp = with(density) { planetRadiusPx.toDp() }.coerceAtLeast(10.dp)
        // [V63h] Скрываем бейдж, если планета ушла за видимые границы экрана.
        if (planetX < -planetRadiusDp || planetX > maxW + planetRadiusDp ||
            planetY < -planetRadiusDp || planetY > maxH + planetRadiusDp
        ) return@forEachIndexed
        // [V62e-7a] В счётчик у планеты входят и корабли в ангаре
        // флагмана: погрузка эскорта не уменьшает общий флот.
        val hangarEscorts = state.flagshipLoads
            .filter { it.planetId == planet.id }
            .sumOf { load -> load.escorts.values.sum() }
        val shipCount = planet.stationedFleet.entries
            .filter { it.key.hull != ShipClass.CARGO && it.value > 0 }
            .sumOf { it.value } + hangarEscorts
        val hasCarrier = planet.stationedFleet.any { it.key.hull == ShipClass.CARRIER && it.value > 0 }
        val fleetColor = if (hasCarrier) VisorColors.AccentPrimary else accent
        val isSelected = selectedStationedFleetPlanetId == planet.id
        val currentPlanet by rememberUpdatedState(planet)
        val currentOnStationed by rememberUpdatedState(onStationedFleet)
        // [V63h] Фиксированная привязка 2D-бейджа стоящего флота к стабильной
        // проекции диска планеты (`planetProj` по `pIdx`), а не к орбитальной
        // точке `stationedPoses[sIdx]`: бейдж стоит сверху-слева (или сверху-справа,
        // если подпись планеты выведена слева) на дистанции `planetRadiusDp + отступ`,
        // не дёргается при патруле 3D-корабля, не уезжает поверх диска при зуме
        // и не пересекается с подписью планеты.
        val labelOnLeft = (planetX + planetRadiusDp + 8.dp + 128.dp) > maxW - 14.dp
        val sideSign = if (labelOnLeft) 1f else -1f
        val horizOffset = planetRadiusDp + 22.dp
        val vertOffset = planetRadiusDp + 16.dp
        val fleetMarkerX = (planetX + horizOffset * sideSign)
            .coerceIn(36.dp, (maxW - 36.dp).coerceAtLeast(36.dp))
        val desiredCenterY = if (planetY - vertOffset >= 52.dp) {
            planetY - vertOffset
        } else {
            planetY + vertOffset
        }
        val fleetMarkerY = freeMarkerTop(
            desiredTop = (desiredCenterY - 18.dp)
                .coerceIn(48.dp, (maxH - dockSafeBottomDp - 36.dp).coerceAtLeast(48.dp)),
            left = fleetMarkerX - 32.dp,
            width = 64.dp,
            height = 36.dp,
        ) + 18.dp
        // [V62e-7a] Увеличенная зона тапа 80×48 dp: визуальная плашка
        // остаётся 64×36 dp, но тап срабатывает стабильно с первого раза.
        // [V63g] При пересечении с компактной аномалией тап ближе к ней
        // отдаётся аномалии, не ломая обычный тап по флагману.
        val latestFleetBoxLeftPx by rememberUpdatedState(with(density) { (fleetMarkerX - 40.dp).toPx() })
        val latestFleetBoxTopPx by rememberUpdatedState(with(density) { (fleetMarkerY - 24.dp).toPx() })
        val latestFleetCenterPxX by rememberUpdatedState(with(density) { fleetMarkerX.toPx() })
        val latestFleetCenterPxY by rememberUpdatedState(with(density) { fleetMarkerY.toPx() })
        Box(
            Modifier
                .offset(x = fleetMarkerX - 40.dp, y = fleetMarkerY - 24.dp)
                .width(80.dp)
                .height(48.dp)
                .pointerInput(planet.id) {
                    detectTapGestures { tapOffset ->
                        val tapX = latestFleetBoxLeftPx + tapOffset.x
                        val tapY = latestFleetBoxTopPx + tapOffset.y
                        val anomalyIdx = SystemTapResolver.pickAnomalyOverBadge(
                            tapX = tapX,
                            tapY = tapY,
                            badgeCenterX = latestFleetCenterPxX,
                            badgeCenterY = latestFleetCenterPxY,
                            anomalies = latestAnomalyCandidates,
                            anomalyComfortPx = anomalyComfortPx,
                        )
                        val hitAnomaly = latestAnomalies.getOrNull(anomalyIdx)
                        if (hitAnomaly != null) {
                            latestOnAnomaly(hitAnomaly)
                        } else {
                            currentOnStationed(currentPlanet)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .background(VisorColors.Surface.copy(alpha = 0.92f), RoundedCornerShape(3.dp))
                    .border(
                        if (isSelected) 1.4.dp else 1.dp,
                        fleetColor.copy(alpha = if (isSelected) 0.95f else 0.78f),
                        RoundedCornerShape(3.dp),
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = if (hasCarrier) VisorIcons.ShipCarrier else VisorIcons.ShipFighter,
                    tint = fleetColor,
                    size = 10.dp,
                )
                if (!hasCarrier || shipCount > 1) {
                    VisorText(
                        "$shipCount",
                        style = VisorType.micro,
                        color = fleetColor,
                    )
                }
            }
        }
    }

    // [V30-03] Маркер `ВАРП-МАЯК` с карты убран: статус маяка теперь
    // рисует только HUD (`HudStatusStrip`), второго чипа на экране нет.

    if (showHeaderLabel) {
        Box(Modifier.align(Alignment.TopStart).windowInsetsPadding(labelInsets).padding(start = 16.dp, top = 48.dp)) {
            VisorText(
                "СИСТЕМА · ${system?.name?.uppercase(Locale.US) ?: "—"}",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
    }
    }
}