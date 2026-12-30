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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
fun SystemMapLayer(
    state: GameState,
    accent: Color,
    onPlanet: (Planet) -> Unit,
    modifier: Modifier = Modifier,
    systemId: String? = null,
    onAnomaly: (SpaceAnomaly) -> Unit = {},
    onMission: (FleetMission) -> Unit = {},
    onStationedFleet: (Planet) -> Unit = {},
    projection: ScreenProjection? = null,
    backdrop: Boolean = true,
    showLabels: Boolean = true,
    showHeaderLabel: Boolean = false,
    labelInsets: WindowInsets = WindowInsets(0),
    now: Long = System.currentTimeMillis(),
    selectedAnomalyId: String? = null,
    selectedMissionId: String? = null,
    selectedStationedFleetPlanetId: String? = null,
    projectionActive: Boolean = showLabels,
) {
    val ownPlanet = remember(state.planets, state.player.id) {
        state.planets.firstOrNull { it.ownerId == state.player.id }
    }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val system = remember(state.systems, activeSystemId) {
        activeSystemId?.let { state.system(it) }
    }
    // Ступень разведки налётов по лучшему сканеру империи ([RaidIntel]).
    val raidScannerLevel = remember(state.planets, state.player.id) {
        RaidIntel.empireScannerLevel(state.planets, state.player.id)
    }
    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection, active = projectionActive)

    val planets = remember(state.planets, activeSystemId) {
        state.planets.filter { it.systemId == activeSystemId }
    }
    val anomalyTimeBucket = if (state.anomalies.isEmpty()) 0L else now / 1_000L
    val anomalies = remember(state.anomalies, activeSystemId, anomalyTimeBucket) {
        state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
    }
    val missions = remember(state.fleets, state.planets, state.anomalies, activeSystemId) {
        state.missionsInSystem(activeSystemId)
    }
    val stationedFleetPlanets = remember(state.planets, activeSystemId) {
        state.stationedFleetPlanetsInSystem(activeSystemId)
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight
        if (backdrop) {
            Canvas(Modifier.fillMaxSize()) {
                val rng = java.util.Random(13)
                repeat(120) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.25f + rng.nextFloat() * 0.3f),
                        radius = 0.6f + rng.nextFloat() * 0.8f,
                        center = Offset(rng.nextFloat() * size.width, rng.nextFloat() * size.height),
                    )
                }
            }
        }

        SystemMapLabelsOverlay(
            state = state,
            accent = accent,
            activeSystemId = activeSystemId,
            system = system,
            planets = planets,
            anomalies = anomalies,
            missions = missions,
            stationedFleetPlanets = stationedFleetPlanets,
            projection = projection,
            frame = frame,
            density = density,
            maxW = maxW,
            maxH = maxH,
            now = now,
            showLabels = showLabels,
            showHeaderLabel = showHeaderLabel,
            labelInsets = labelInsets,
            selectedMissionId = selectedMissionId,
            selectedStationedFleetPlanetId = selectedStationedFleetPlanetId,
            onPlanet = onPlanet,
            onAnomaly = onAnomaly,
            onMission = onMission,
            onStationedFleet = onStationedFleet,
        )
    }
}