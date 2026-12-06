package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.StarSystem

/**
 * Связный адаптивный каркас HUD по периметру экрана.
 *
 * Вместо жёстких смещений (`top = 44.dp`, `bottom = 40.dp`, `end = 180.dp`)
 * использует `Column` + `Row` + `weight(1f)`, учитывает `safeDrawingPadding()`
 * (вырезы/челка и системные жесты в `sensorLandscape`) и оставляет центр
 * полностью прозрачным для жестов и тапов по 3D-сцене.
 */
@Composable
fun AdaptiveHudScaffold(
    visorVisible: Boolean,
    modifier: Modifier = Modifier,
    topBar: @Composable (HudLayoutSpec) -> Unit,
    leftContent: @Composable ColumnScope.(HudLayoutSpec) -> Unit,
    rightContent: @Composable ColumnScope.(HudLayoutSpec) -> Unit,
    bottomBar: @Composable (HudLayoutSpec) -> Unit,
    minimizedToggle: @Composable () -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        val spec = HudLayoutSpec.from(maxWidth, maxHeight)
        val safeLeftMax = minOf(
            spec.leftColumnMaxWidth,
            (maxWidth - spec.rightColumnWidth - 24.dp).coerceAtLeast(120.dp),
        )
        if (!visorVisible) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                minimizedToggle()
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                topBar(spec)

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = minOf(168.dp, safeLeftMax), max = safeLeftMax)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        leftContent(spec)
                    }

                    // Прозрачный центр: не перехватывает тапы, оставляя 3D-сцену активной.
                    Spacer(modifier = Modifier.weight(1f))

                    Column(
                        modifier = Modifier
                            .width(spec.rightColumnWidth)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        rightContent(spec)
                    }
                }

                Spacer(Modifier.height(4.dp))

                bottomBar(spec)
            }
        }
    }
}

@Composable
fun AdaptiveBottomHudBar(
    spec: HudLayoutSpec,
    scale: MapScale,
    accent: Color,
    ownedPlanets: List<Planet>,
    selectedPlanetId: String?,
    showInfoButton: Boolean,
    overlayOpen: Boolean,
    onInfoClick: () -> Unit,
    onSelectColony: (Planet) -> Unit,
    onSelectScale: (MapScale) -> Unit,
    onToggleVisor: () -> Unit,
    coordsPrefix: String? = null,
    coordsText: String? = null,
    onOpenFleetTroops: (() -> Unit)? = null,
    onOpenDebugLog: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val currentColony = ownedPlanets.firstOrNull { it.id == selectedPlanetId } ?: ownedPlanets.firstOrNull()
        val hasCoords = coordsPrefix != null && coordsText != null
        val hasUtilityRow = !overlayOpen && (
            hasCoords || showInfoButton || currentColony != null ||
                onOpenFleetTroops != null || onOpenDebugLog != null
            )
        if (hasUtilityRow) {
            var colonyDropdownOpen by remember { mutableStateOf(false) }
            val popupOffsetY = remember(density) { -with(density) { 28.dp.roundToPx() } }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasCoords) {
                    VisorCoordsPill(
                        prefix = coordsPrefix!!,
                        coords = coordsText!!,
                        accent = accent,
                    )
                }
                if (showInfoButton) {
                    VisorButton(
                        label = "ИНФО",
                        accent = accent,
                        onClick = onInfoClick,
                        modifier = Modifier.width(56.dp).height(22.dp),
                    )
                }
                if (currentColony != null) {
                    val currentDamaged = currentColony.slots.any { it.damaged }
                    val dropdownShape = remember { TacticalChamferShape(5.dp) }
                    val currentDropdownOpen by rememberUpdatedState(colonyDropdownOpen)
                    Box {
                        Row(
                            modifier = Modifier
                                .widthIn(min = 124.dp, max = 188.dp)
                                .height(22.dp)
                                .clip(dropdownShape)
                                .background(VisorColors.Panel.copy(alpha = 0.90f), dropdownShape)
                                .border(
                                    1.dp,
                                    if (currentDamaged) VisorColors.ProgressAttack.copy(alpha = 0.7f) else accent.copy(alpha = 0.50f),
                                    dropdownShape,
                                )
                                .pointerInput(Unit) { detectTapGestures { colonyDropdownOpen = !currentDropdownOpen } }
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                "${shortLabel(currentColony.name, 11)} · HQ${currentColony.hqLevel}",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                            )
                            if (currentDamaged) {
                                VisorText("!", style = VisorType.micro, color = VisorColors.ProgressAttack)
                            }
                            VisorText(if (colonyDropdownOpen) "▴" else "▾", style = VisorType.micro, color = accent)
                        }
                        if (colonyDropdownOpen) {
                            Popup(
                                alignment = Alignment.BottomStart,
                                offset = IntOffset(0, popupOffsetY),
                                onDismissRequest = { colonyDropdownOpen = false },
                            ) {
                                VisorPanel(
                                    accent = accent,
                                    containerAlpha = 0.98f,
                                    chamfer = 6.dp,
                                    consumeClicks = true,
                                    contentPadding = PaddingValues(6.dp),
                                    modifier = Modifier.width(204.dp),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 180.dp)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        ownedPlanets.forEach { colony ->
                                            val active = colony.id == selectedPlanetId
                                            val damaged = colony.slots.any { it.damaged }
                                            val label = buildString {
                                                append(shortLabel(colony.name, 12))
                                                append(" · HQ ${colony.hqLevel}")
                                                if (damaged) append(" !")
                                            }
                                            VisorButton(
                                                label = label,
                                                accent = when {
                                                    damaged -> VisorColors.ProgressAttack
                                                    active -> accent
                                                    else -> VisorColors.TextDim
                                                },
                                                onClick = {
                                                    colonyDropdownOpen = false
                                                    onSelectColony(colony)
                                                },
                                                modifier = Modifier.fillMaxWidth().height(22.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (onOpenFleetTroops != null) {
                    val currentOnFleet by rememberUpdatedState(onOpenFleetTroops)
                    val fleetShape = remember { TacticalChamferShape(5.dp) }
                    Row(
                        modifier = Modifier
                            .height(22.dp)
                            .clip(fleetShape)
                            .background(VisorColors.Panel.copy(alpha = 0.90f), fleetShape)
                            .border(1.dp, accent.copy(alpha = 0.55f), fleetShape)
                            .pointerInput(Unit) { detectTapGestures { currentOnFleet() } }
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ShipCarrier, tint = accent, size = 11.dp)
                        VisorText(
                            if (spec.widthClass == HudWidthClass.NARROW) "ФЛОТ" else "ФЛОТ И ДЕСАНТ",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                        )
                    }
                }
                if (onOpenDebugLog != null) {
                    VisorButton(
                        label = "LOG",
                        accent = VisorColors.VesperaSecondary,
                        onClick = onOpenDebugLog,
                        modifier = Modifier.width(42.dp).height(22.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VisorToggle(
                hidden = false,
                accent = accent,
                onToggle = onToggleVisor,
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = if (spec.widthClass == HudWidthClass.NARROW) Alignment.CenterEnd else Alignment.Center,
            ) {
                BottomScaleNavBar(
                    selected = scale,
                    accent = accent,
                    onSelect = onSelectScale,
                )
            }
            if (spec.widthClass != HudWidthClass.NARROW) {
                Spacer(Modifier.width(72.dp))
            }
        }
    }
}

@Composable
private fun AdaptiveHudPreviewSample() {
    val player = PlayerProfile(
        id = "p1",
        nickname = "Commander",
        faction = Faction.AEGIS,
        voidCores = 120,
        stellarCredits = 450,
    )
    val planet1 = Planet(
        id = "pl_1",
        systemId = "sys_1",
        name = "Helios Prime",
        orbit = 1,
        biome = Biome.TERRAN,
        ownerId = "p1",
        resources = Resources(metal = 12_400.0, gas = 6_200.0, crystals = 1_850.0),
        slots = listOf(
            BuildingSlot(1, BuildingType.HQ, level = 2, upgradeCompletesAt = System.currentTimeMillis() + 95_000L),
        ),
    )
    val planet2 = Planet(
        id = "pl_2",
        systemId = "sys_1",
        name = "Vesta Outpost",
        orbit = 2,
        biome = Biome.ICE,
        ownerId = "p1",
        resources = Resources(metal = 1_500.0, gas = 800.0, crystals = 200.0),
        slots = listOf(BuildingSlot(1, BuildingType.HQ, level = 1)),
    )
    val sampleState = GameState(
        player = player,
        systems = listOf(StarSystem(id = "sys_1", name = "Solis", x = 0.0, y = 0.0)),
        planets = listOf(planet1, planet2),
        serverTimestamp = System.currentTimeMillis(),
    )
    val accent = player.faction.visorAccent()
    val now = sampleState.serverTimestamp

    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        AdaptiveHudScaffold(
            visorVisible = true,
            topBar = { spec ->
                TopTelemetryBar(
                    player = player,
                    resources = planet1.resources,
                    voidCores = player.voidCores,
                    onProfileClick = {},
                    onSettingsClick = {},
                    compactOverride = spec.compactTopBar,
                    unreadEmpireEvents = 1,
                )
            },
            leftContent = { spec ->
                VisorText("BASE // HELIOS PRIME", style = VisorType.micro, color = VisorColors.TextDim)
                ActiveOperationsHud(
                    state = sampleState,
                    now = now,
                    accent = accent,
                    onSpeedUpBuilding = { _, _ -> },
                    onSpeedUpShipOrder = { _, _ -> },
                    onSpeedUpTroopOrder = { _, _ -> },
                    onCollectMission = {},
                    modifier = Modifier.weight(1f, fill = false),
                )
                VisorText(
                    "АДАПТИВНЫЙ РЕЖИМ · ${spec.widthClass.name}/${spec.heightClass.name}",
                    style = VisorType.micro,
                    color = accent,
                )
            },
            rightContent = {
                ProtectorateBadge()
            },
            bottomBar = { spec ->
                AdaptiveBottomHudBar(
                    spec = spec,
                    scale = MapScale.BASE,
                    accent = accent,
                    ownedPlanets = sampleState.planets,
                    selectedPlanetId = planet1.id,
                    showInfoButton = true,
                    overlayOpen = false,
                    onInfoClick = {},
                    onSelectColony = {},
                    onSelectScale = {},
                    onToggleVisor = {},
                    coordsPrefix = "XY",
                    coordsText = "+1.4 / -0.8",
                    onOpenFleetTroops = {},
                    onOpenDebugLog = {},
                )
            },
            minimizedToggle = {
                VisorToggle(hidden = true, accent = accent, onToggle = {})
            },
        )
    }
}

@Preview(name = "Compact 16:9 640x360", widthDp = 640, heightDp = 360, showBackground = true)
@Composable
private fun PreviewHudCompact640x360() {
    AdaptiveHudPreviewSample()
}

@Preview(name = "Wide Phone 20:9 890x390", widthDp = 890, heightDp = 390, showBackground = true)
@Composable
private fun PreviewHudWidePhone890x390() {
    AdaptiveHudPreviewSample()
}

@Preview(name = "Large Font 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewHudLargeFont800x360() {
    AdaptiveHudPreviewSample()
}

@Preview(name = "Tablet 1280x800", widthDp = 1280, heightDp = 800, showBackground = true)
@Composable
private fun PreviewHudTablet1280x800() {
    AdaptiveHudPreviewSample()
}
