package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.wrapContentSize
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
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel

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
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.weight(1f))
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
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = safeLeftMax)
                            .wrapContentSize(Alignment.TopStart),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        leftContent(spec)
                    }

                    // Прозрачный центр: не перехватывает тапы, оставляя 3D-сцену активной.
                    Spacer(modifier = Modifier.weight(1f))

                    Column(
                        modifier = Modifier
                            .widthIn(max = spec.rightColumnWidth)
                            .wrapContentSize(Alignment.TopEnd),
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
    onOpenBaseSlots: (() -> Unit)? = null,
    onOpenEmpireOverview: (() -> Unit)? = null,
    onSelectColony: (Planet) -> Unit,
    onSelectScale: (MapScale) -> Unit,
    onToggleVisor: () -> Unit,
    onOpenFleetTroops: (() -> Unit)? = null,
    onOpenContracts: (() -> Unit)? = null,
    onOpenTech: (() -> Unit)? = null,
    onOpenDebugLog: (() -> Unit)? = null,
    /** Кнопка `ДОМ` на нижней панели Галактики: возврат в родную систему. */
    onHomeClick: (() -> Unit)? = null,
    activeRaids: List<ActiveRaid> = emptyList(),
    now: Long = System.currentTimeMillis(),
) {
    val density = LocalDensity.current
    val currentColony = ownedPlanets.firstOrNull { it.id == selectedPlanetId } ?: ownedPlanets.firstOrNull()
    var colonyDropdownOpen by remember { mutableStateOf(false) }
    val popupOffsetY = remember(density) { -with(density) { 28.dp.roundToPx() } }
    // Крупный шрифт 1.3×+ сжимает боковые чипы, чтобы компактный переключатель
    // масштаба по центру всегда помещался целиком.
    val tightText = density.fontScale > 1.15f
    val rowSpacing = if (tightText) 4.dp else 6.dp
    val compactSideLabels = spec.widthClass != HudWidthClass.WIDE || tightText
    val chipShape = remember { VisorCapsuleShape(5.dp) }
    // Угловой виджет `ФЛОТ` живёт только на СИСТЕМЕ и ГАЛАКТИКЕ и скрывается
    // при открытой шторке действий или открытой Split-панели колонии.
    val showFleetWidget = !overlayOpen && scale != MapScale.BASE && onOpenFleetTroops != null

    // Три независимых слота (CenterStart / Center / CenterEnd):
    // центральный переключатель ГАЛАКТИКА / СИСТЕМА / БАЗА абсолютно неподвижен
    // независимо от появления/скрытия кнопки ИНФО или правых кнопок.
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 26.dp),
    ) {
        // [QA-03] Гибридная навигация: активная вкладка — пилюля, две другие —
        // компактные иконки. Центр больше не обрезается фиксированной шириной:
        // на 800×360 при fontScale 1.3 `БАЗА` всегда остаётся видимой.
        val centerReserve = if (tightText) 344.dp else 372.dp
        val sideMaxWidth = ((maxWidth - centerReserve - 12.dp) / 2f).coerceAtLeast(76.dp)

        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .widthIn(max = sideMaxWidth)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(rowSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorToggle(
                hidden = false,
                accent = accent,
                onToggle = onToggleVisor,
            )
            // [VISOR] `ДОМ` — только на Галактике: быстрый возврат в родную систему.
            if (!overlayOpen && scale == MapScale.GALAXY && onHomeClick != null) {
                VisorCapsuleBox(
                    onClick = onHomeClick,
                    accent = accent,
                    chamfer = 5.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    modifier = Modifier.heightIn(min = 26.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(imageVector = VisorIcons.Home, tint = accent, size = 12.dp)
                        VisorText("ДОМ", style = VisorType.micro, color = VisorColors.TextPrimary)
                    }
                }
            }
            if (!overlayOpen && currentColony != null) {
                val currentDamaged = currentColony.slots.any { it.type != null && (it.damaged || it.integrity < 100) }
                val soonestRaid = activeRaids.filter { it.arrivesAt > now }.minByOrNull { it.arrivesAt }
                val currentColonyRaid = activeRaids
                    .filter { it.targetPlanetId == currentColony.id && it.arrivesAt > now }
                    .minByOrNull { it.arrivesAt }
                val chipRaid = currentColonyRaid ?: soonestRaid
                // Ступень разведки налёта: на базовом сканере виден только факт
                // угрозы, точный отсчёт — со среднего ([RaidIntel]).
                val raidScannerLevel = ownedPlanets.maxOfOrNull { it.scannerLevel } ?: 0
                val chipAccent = when {
                    chipRaid != null -> VisorColors.PirateRaid
                    currentDamaged -> VisorColors.ProgressAttack
                    else -> accent
                }
                Box {
                    VisorChip(
                        label = buildString {
                            append("${shortLabel(currentColony.name, if (tightText) 7 else 9)} · ШТАБ ${currentColony.hqLevel}")
                            if (chipRaid != null) {
                                append(" ⚠ ${RaidIntel.report(chipRaid, raidScannerLevel, now).threatLabel}")
                            }
                            if (currentDamaged) append(" !")
                            if (onOpenEmpireOverview == null) {
                                append(if (colonyDropdownOpen) " ▴" else " ▾")
                            }
                        },
                        selected = if (onOpenEmpireOverview != null) false else colonyDropdownOpen,
                        onClick = {
                            if (onOpenEmpireOverview != null) {
                                onOpenEmpireOverview()
                            } else {
                                colonyDropdownOpen = !colonyDropdownOpen
                            }
                        },
                        accent = chipAccent,
                        leading = {
                            VisorIcon(
                                imageVector = VisorIcons.HudEmpire,
                                tint = chipAccent,
                                size = 12.dp,
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .widthIn(
                                min = if (tightText) 88.dp else 104.dp,
                                max = if (tightText) 152.dp else 192.dp,
                            )
                            .height(26.dp),
                        shape = chipShape,
                    )
                    if (onOpenEmpireOverview == null && colonyDropdownOpen) {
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
                                modifier = Modifier.width(236.dp),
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
                                        val colonyRaid = activeRaids
                                            .filter { it.targetPlanetId == colony.id && it.arrivesAt > now }
                                            .minByOrNull { it.arrivesAt }
                                        val label = buildString {
                                            append(shortLabel(colony.name, 12))
                                            append(" · ШТАБ ${colony.hqLevel}")
                                            if (colonyRaid != null) {
                                                append(" · ⚠ ${formatDuration(colonyRaid.arrivesAt - now)}")
                                            }
                                            if (damaged) append(" !")
                                        }
                                        VisorButton(
                                            label = label,
                                            accent = when {
                                                colonyRaid != null -> VisorColors.PirateRaid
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
            if (!overlayOpen && showInfoButton) {
                VisorCapsuleBox(
                    onClick = onInfoClick,
                    accent = accent,
                    chamfer = 5.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    modifier = Modifier.heightIn(min = 26.dp),
                ) {
                    VisorText("ИНФО", style = VisorType.micro, color = VisorColors.TextPrimary)
                }
                // [UX-01] 2D-реестр слотов колонии рядом с управлением базой:
                // иконка-ключ (36dp зона тапа) вместо вращения 3D-планеты.
                if (onOpenBaseSlots != null) {
                    VisorIconButton(
                        icon = VisorIcons.HudBaseSlots,
                        contentDescription = "Слоты колонии",
                        accent = accent,
                        onClick = onOpenBaseSlots,
                        size = 36.dp,
                    )
                }
            }
        }

        // Жёстко зафиксированная ширина центрального слота: переходник
        // ГАЛАКТИКА / СИСТЕМА / БАЗА всегда в одном и том же тире и позиции,
        // независимо от появления/скрытия боковых кнопок или открытия дровера.
        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center,
        ) {
            BottomScaleNavBar(
                selected = scale,
                accent = accent,
                onSelect = onSelectScale,
            )
        }

        // [VISOR] Справа снизу — угловой виджет быстрого входа в `ФЛОТ`
        // (скрыт на БАЗЕ, при открытой шторке действий и на Split-экране колонии).
        if (!overlayOpen && onOpenDebugLog != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .widthIn(max = sideMaxWidth + 96.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(rowSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showFleetWidget) {
                    VisorFleetWidget(
                        onClick = { onOpenFleetTroops?.invoke() },
                        accent = accent,
                    )
                }
                VisorCapsuleBox(
                    onClick = onOpenDebugLog,
                    accent = VisorColors.TextSecondary,
                    chamfer = 5.dp,
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp),
                    modifier = Modifier.heightIn(min = 26.dp),
                ) {
                    VisorText("ЛОГ", style = VisorType.micro, color = VisorColors.TextSecondary)
                }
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
                    screenLabel = "БАЗА · HELIOS PRIME",
                )
            },
            leftContent = { spec ->
                VisorText("БАЗА · HELIOS PRIME", style = VisorType.micro, color = VisorColors.TextDim)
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
                    onOpenFleetTroops = {},
                    onOpenContracts = {},
                    onOpenTech = {},
                    onOpenDebugLog = {},
                )
            },
            minimizedToggle = {
                VisorToggle(hidden = true, accent = accent, onToggle = {})
            },
        )
    }
}

@Preview(name = "Visor HUD 800x360 (1.0x)", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewVisorHud800x360() {
    AdaptiveHudPreviewSample()
}

@Preview(name = "Visor HUD 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewVisorHud800x360LargeFont() {
    AdaptiveHudPreviewSample()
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
