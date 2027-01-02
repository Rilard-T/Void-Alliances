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
fun BaseSlotsRegistryDialog(
    planet: Planet,
    accent: Color,
    now: Long,
    onClose: () -> Unit,
    onPickSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        VisorPanelShell(
            accent = accent,
            containerAlpha = 0.98f,
            // [V27-05] Реестр слотов шире и без лишних вертикальных отступов
            // шапки: строки читаются сразу, а не «полоской» по центру.
            contentPadding = PaddingValues(6.dp),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.96f),
        ) {
            VisorModalHeader(
                title = "СЛОТЫ КОЛОНИИ",
                subtitle = planet.name.uppercase(Locale.US),
                accent = accent,
                onClose = onClose,
            )
            val damagedCount = planet.slots.count { CaptureDamage.needsRepair(it) }
            VisorText(
                buildString {
                    append("${planet.slots.size} СЛОТОВ")
                    if (damagedCount > 0) append(" · ПОВРЕЖДЕНО $damagedCount")
                },
                style = VisorType.micro,
                color = if (damagedCount > 0) VisorColors.Warning else VisorColors.TextDim,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 252.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                items(planet.slots, key = { it.slotId }) { slot ->
                    BaseSlotRegistryRow(
                        slot = slot,
                        accent = accent,
                        now = now,
                        onClick = { onPickSlot(slot.slotId) },
                    )
                }
            }
        }
    }
}

/** Компактная строка реестра: иконка, название, уровень, целостность, стройка. */
@Composable
private fun BaseSlotRegistryRow(
    slot: BuildingSlot,
    accent: Color,
    now: Long,
    onClick: () -> Unit,
) {
    val completesAt = slot.upgradeCompletesAt
    VisorPressableBox(
        onClick = onClick,
        accent = accent,
        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(
                imageVector = slot.type?.let { VisorIcons.buildingIcon(it) } ?: VisorIcons.HudBaseSlots,
                tint = if (slot.type == null) VisorColors.TextDim else accent,
                size = 15.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                VisorText(
                    slot.type?.displayName ?: "Пустой слот",
                    style = VisorType.micro,
                    color = if (slot.type == null) VisorColors.TextSecondary else VisorColors.TextPrimary,
                    maxLines = 1,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText("УР. ${slot.level}", style = VisorType.micro, color = VisorColors.TextDim)
                    if (CaptureDamage.needsRepair(slot)) {
                        VisorText("ВПОЛСИЛЫ", style = VisorType.micro, color = VisorColors.ProgressAttack)
                    }
                    if (completesAt != null) {
                        VisorText(
                            "↻ ${formatDuration(completesAt - now)}",
                            style = VisorType.micro,
                            color = VisorColors.VesperaAccent,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (slot.integrity < 100) {
                VisorBadge(
                    text = "${slot.integrity}%",
                    color = if (slot.integrity < BuildingSlot.DAMAGED_INTEGRITY_THRESHOLD) {
                        VisorColors.Danger
                    } else {
                        VisorColors.Warning
                    },
                )
            }
        }
    }
}

@Preview(name = "Слоты колонии 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Слоты колонии 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewBaseSlotsRegistry800x360() {
    val now = 1_700_000_090_000L
    val planet = Planet(
        id = "pl_1",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        slots = listOf(
            BuildingSlot(0, BuildingType.HQ, level = 4, upgradeCompletesAt = now + 95_000L),
            BuildingSlot(1, BuildingType.METAL_MINE, level = 3, integrity = 62),
            BuildingSlot(2, BuildingType.SCANNER, level = 2, damaged = true, integrity = 40),
            BuildingSlot(3),
            BuildingSlot(10, BuildingType.ORBITAL_DEFENSE, level = 1),
        ),
    )
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        BaseSlotsRegistryDialog(
            planet = planet,
            accent = VisorColors.AccentPrimary,
            now = now,
            onClose = {},
            onPickSlot = {},
        )
    }
}

@Composable
fun SystemAnomalyLayer(
    state: GameState,
    systemId: String?,
    projection: ScreenProjection?,
    now: Long = System.currentTimeMillis(),
    selectedAnomalyId: String? = null,
    hideSelectedLabel: Boolean = false,
    onAnomaly: (SpaceAnomaly) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ownPlanet = remember(state.planets, state.player.id) {
        state.planets.firstOrNull { it.ownerId == state.player.id }
    }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection)
    val planets = remember(state.planets, activeSystemId) {
        state.planets.filter { it.systemId == activeSystemId }
    }
    val anomalyTimeBucket = if (state.anomalies.isEmpty()) 0L else now / 1_000L
    val anomalies = remember(state.anomalies, activeSystemId, anomalyTimeBucket) {
        state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val maxW = maxWidth
        val maxH = maxHeight
        // [V62e-4c] Солнце и планеты — препятствия для 2D-биллбордов событий.
        val sunX = maxW * 0.5f
        val sunY = maxH * 0.40f
        val planetCenters = planets.indices.mapNotNull { planetIdx ->
            val hasPlanetProjection = projection != null && frame.size >= planetIdx * 3 + 3
            if (!hasPlanetProjection || frame[planetIdx * 3 + 2] <= 0.5f) {
                null
            } else {
                val px = with(density) { frame[planetIdx * 3].toDp() }
                val py = with(density) { frame[planetIdx * 3 + 1].toDp() }
                px to py
            }
        }

        anomalies.forEachIndexed { index, a ->
            val projectionIndex = planets.size + index
            val hasProjection = projection != null && frame.size >= projectionIndex * 3 + 3
            if (hasProjection && frame[projectionIndex * 3 + 2] <= 0.5f) return@forEachIndexed
            val rawX: Dp
            val rawY: Dp
            if (hasProjection) {
                rawX = with(density) { frame[projectionIndex * 3].toDp() }
                rawY = with(density) { frame[projectionIndex * 3 + 1].toDp() }
            } else {
                rawX = maxW * 0.75f
                rawY = maxH * (0.25f + index * 0.15f)
            }
            // [V62e-4c] Защитное смещение: биллборд не налезает на солнце и планеты.
            var cx = rawX
            var cy = rawY
            fun pushAway(ox: Dp, oy: Dp, clearance: Dp) {
                val dx = (cx - ox).value
                val dy = (cy - oy).value
                val dist = hypot(dx, dy)
                val clear = clearance.value
                if (dist < clear) {
                    val nx = if (dist > 0.5f) dx / dist else 0.62f
                    val ny = if (dist > 0.5f) dy / dist else -0.78f
                    cx = ox + (nx * clear).dp
                    cy = oy + (ny * clear).dp
                }
            }
            pushAway(sunX, sunY, 66.dp)
            planetCenters.forEach { (px, py) -> pushAway(px, py, 52.dp) }
            cx = cx.coerceIn(58.dp, (maxW - 58.dp).coerceAtLeast(58.dp))
            cy = cy.coerceIn(58.dp, (maxH - 46.dp).coerceAtLeast(58.dp))

            val selected = selectedAnomalyId == a.id
            val riskTier = a.riskLevel.coerceIn(1, 3)
            val anomalyColor = when {
                a.isPeaceful && a.type == AnomalyType.GAS_ANOMALY -> VisorColors.Gas
                a.isPeaceful -> VisorColors.XylarAccent
                riskTier >= 3 -> VisorColors.Danger
                else -> VisorColors.Warning
            }
            val anomalyIcon = when (a.type) {
                AnomalyType.PIRATE_AMBUSH -> VisorIcons.FactionPirates
                AnomalyType.DERELICT_CRUISER -> VisorIcons.Radar
                AnomalyType.ASTEROID_CACHE -> VisorIcons.BuildingScanner
                AnomalyType.GAS_ANOMALY -> VisorIcons.ResourceGas
            }
            val currentAnomaly by rememberUpdatedState(a)
            val currentOnAnomaly by rememberUpdatedState(onAnomaly)
            Box(
                // [V62e-4c/V63g] Экранный биллборд: фиксированный размер в dp с
                // комфортным мобильным хитбоксом (не менее 56 dp по вертикали).
                Modifier
                    .offset(x = cx - 58.dp, y = cy - 24.dp)
                    .width(116.dp)
                    .heightIn(min = 56.dp)
                    .pointerInput(a.id) { detectTapGestures { currentOnAnomaly(currentAnomaly) } },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        Modifier
                            .size(if (selected) 34.dp else 30.dp)
                            .background(VisorColors.BgDeep.copy(alpha = 0.90f), CircleShape)
                            .border(
                                width = if (selected) 2.dp else 1.4.dp,
                                color = anomalyColor.copy(alpha = if (selected) 1f else 0.85f),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        VisorIcon(
                            imageVector = anomalyIcon,
                            tint = anomalyColor,
                            size = 17.dp,
                        )
                        if (!a.isPeaceful) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 1.dp, y = (-1).dp)
                                    .size(7.dp)
                                    .background(VisorColors.ProgressAttack, CircleShape),
                            )
                        }
                    }
                    if (!selected || !hideSelectedLabel) {
                        Row(
                            Modifier
                                .background(VisorColors.Panel.copy(alpha = 0.88f), RoundedCornerShape(3.dp))
                                .border(1.dp, anomalyColor.copy(alpha = 0.60f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                shortLabel(a.type.displayName.uppercase(Locale.US), 16),
                                style = VisorType.micro,
                                color = anomalyColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}