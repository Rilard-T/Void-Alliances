package com.voidalliances.app.ui

import com.voidalliances.app.R
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.render.AssetDataCache
import com.voidalliances.app.render.BattleSceneState
import com.voidalliances.core.combat.BattleCameraMode
import com.voidalliances.core.combat.BattlePhase
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.combat.PhaseTransition
import com.voidalliances.core.combat.ShieldImpact
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class BattleProgressMetrics(
    val attackerShare: Float,
    val phaseLabel: String,
)

/** Factions whose cockpit art can be inspected from the bridge test picker. */
private val DEBUG_BRIDGE_FACTIONS = listOf(Faction.VESPERA, Faction.AEGIS, Faction.KRYOS)

@Composable
fun BattleReplayHud(
    replay: BattleReplay,
    playbackMs: Long,
    accent: Color,
    attackerFaction: Faction,
    speed: Int,
    cameraMode: BattleCameraMode,
    onSpeedChange: (Int) -> Unit,
    onCameraChange: (BattleCameraMode) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = remember(replay, playbackMs / 50L) {
        computeBattleProgressAt(replay, playbackMs)
    }
    // Visual-only bridge preview: swapping it never touches the player's faction
    // or the server state, it just picks which `bridge_*.png` is composited.
    var bridgePreview by remember(replay) { mutableStateOf<Faction?>(null) }
    val bridgeFaction = bridgePreview ?: attackerFaction

    Box(modifier.fillMaxSize()) {
        if (cameraMode == BattleCameraMode.BRIDGE_COCKPIT) {
            BridgeCockpitOverlay(
                faction = bridgeFaction,
                playbackMs = playbackMs,
                phaseLabel = metrics.phaseLabel,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(Modifier.fillMaxSize()) {
            // Top tactical strength balance bar synced to CombatEngine progress.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent)))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                val atkPct = (metrics.attackerShare * 100f).roundToInt().coerceIn(0, 100)
                val defPct = 100 - atkPct
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    VisorText(
                        "ATTACKER $atkPct%",
                        style = VisorType.micro,
                        color = VisorColors.ProgressAttack,
                    )
                    VisorText(
                        metrics.phaseLabel,
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                    VisorText(
                        "DEFENDER $defPct%",
                        style = VisorType.micro,
                        color = VisorColors.ProgressDefender,
                    )
                }
                Spacer(Modifier.height(3.dp))
                val atkWeight = metrics.attackerShare.coerceIn(0.01f, 0.99f)
                Row(Modifier.fillMaxWidth().height(3.dp)) {
                    Box(Modifier.fillMaxHeight().weight(atkWeight).background(VisorColors.ProgressAttack))
                    Box(Modifier.fillMaxHeight().weight(1f - atkWeight).background(VisorColors.ProgressDefender))
                }
            }

            Spacer(Modifier.weight(1f))

            // Debug bridge picker: sits directly above the replay controls, inside
            // thumb reach, and only appears while the cockpit art is on screen.
            if (cameraMode == BattleCameraMode.BRIDGE_COCKPIT) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "BRIDGE TEST",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DEBUG_BRIDGE_FACTIONS.forEach { faction ->
                            val selected = bridgeFaction == faction
                            Box(
                                Modifier
                                    .height(22.dp)
                                    .background(
                                        if (selected) accent.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.35f),
                                        RoundedCornerShape(2.dp),
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) accent.copy(alpha = 0.75f) else VisorColors.Hairline,
                                        RoundedCornerShape(2.dp),
                                    )
                                    .pointerInput(faction) { detectTapGestures { bridgePreview = faction } }
                                    .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                VisorText(
                                    faction.shortTag(),
                                    style = VisorType.micro,
                                    color = if (selected) accent else VisorColors.TextDim,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    VisorText(
                        if (bridgePreview == null) "REAL" else "PREVIEW",
                        style = VisorType.micro,
                        color = if (bridgePreview == null) VisorColors.TextDim else accent,
                    )
                }
            }

            // Bottom replay controls: speed and camera mode are split into separate
            // rows so labels and buttons never overlap on narrow screens.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1, 2, 4).forEach { value ->
                            val selected = speed == value
                            Box(
                                Modifier
                                    .width(28.dp)
                                    .height(22.dp)
                                    .background(
                                        if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                                        RoundedCornerShape(2.dp),
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) accent.copy(alpha = 0.7f) else VisorColors.Hairline,
                                        RoundedCornerShape(2.dp),
                                    )
                                    .pointerInput(value) { detectTapGestures { onSpeedChange(value) } },
                                contentAlignment = Alignment.Center,
                            ) {
                                VisorText(
                                    "${value}x",
                                    style = VisorType.micro,
                                    color = if (selected) accent else VisorColors.TextDim,
                                )
                            }
                        }
                    }
                    VisorButton(
                        label = "SKIP ≫",
                        accent = VisorColors.ProgressDefender,
                        onClick = onSkip,
                        modifier = Modifier.width(64.dp).height(22.dp),
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BattleCameraMode.entries.forEach { mode ->
                        val label = if (mode == BattleCameraMode.BRIDGE_COCKPIT) "BRIDGE COCKPIT" else "ORBIT VIEW"
                        val selected = cameraMode == mode
                        Box(
                            Modifier
                                .height(22.dp)
                                .background(
                                    if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                                    RoundedCornerShape(2.dp),
                                )
                                .border(
                                    1.dp,
                                    if (selected) accent.copy(alpha = 0.7f) else VisorColors.Hairline,
                                    RoundedCornerShape(2.dp),
                                )
                                .pointerInput(mode) { detectTapGestures { onCameraChange(mode) } }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            VisorText(
                                label,
                                style = VisorType.micro,
                                color = if (selected) accent else VisorColors.TextDim,
                            )
                        }
                    }
                }
            }
        }
        if (metrics.phaseLabel == "GROUND ASSAULT") {
            GroundAssaultPanel(
                replay = replay,
                share = metrics.attackerShare,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp, top = 72.dp),
            )
        }
    }
}

/**
 * Faction-specific panoramic flagship bridge in the spirit of Galaxy on Fire: Alliances:
 * - AEGIS: heavy angular armor struts, massive tactical consoles, 3 crew operator seats & #00E5FF holographics.
 * - KRYOS: curved bio-mechanical chitinous ribs, obsidian-emerald hull & #FF9100 amber holographics.
 * - VESPERA: sleek cobalt/chrome thin panoramic struts, curved glass visors & #FFD54F gold holographics.
 */
@Composable
private fun BridgeCockpitOverlay(
    faction: Faction,
    playbackMs: Long,
    phaseLabel: String,
    modifier: Modifier = Modifier,
) {
    val holoColor = when (faction) {
        Faction.AEGIS -> Color(0xFF00E5FF)
        Faction.KRYOS -> Color(0xFFFF9100)
        Faction.VESPERA -> Color(0xFFFFD54F)
        Faction.PIRATES -> Color(0xFFFF5252)
    }

    Box(modifier) {
        // Faction bridge art with a transparent viewport: drawn above the GL battle
        // scene, so the alpha channel composites the hull frame around the action.
        val bridgeArt = when (faction) {
            Faction.AEGIS -> R.drawable.bridge_aegis
            Faction.KRYOS -> R.drawable.bridge_kryos
            Faction.VESPERA -> R.drawable.bridge_vespera
            Faction.PIRATES -> R.drawable.bridge_kryos
        }
        val factionKey = faction.name.lowercase()
        // An OTA pack may replace the bridge art; otherwise the APK drawable is used.
        val cachedBridge = remember(factionKey, AssetDataCache.otaGeneration) {
            OtaAssets.bridgeBitmap(factionKey)?.asImageBitmap()
        }
        if (cachedBridge != null) {
            Image(
                bitmap = cachedBridge,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painterResource(bridgeArt),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        VisorText(
            "${faction.shortTag()} BRIDGE // $phaseLabel",
            style = VisorType.micro,
            color = holoColor.copy(alpha = 0.78f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 78.dp),
        )
    }
}

private fun DrawScope.drawAegisBridge(holo: Color, playbackMs: Long) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.45f
    val armorDark = Color(0xFF101822).copy(alpha = 0.90f)
    val armorMid = Color(0xFF1C2B3B).copy(alpha = 0.88f)
    val bevelEdge = Color(0xFF4F6B88).copy(alpha = 0.55f)
    val strokeThick = 2.dp.toPx()
    val strokeThin = 1.dp.toPx()

    // Heavy angular upper armored canopy visor.
    val topCanopy = Path().apply {
        moveTo(0f, 0f)
        lineTo(w, 0f)
        lineTo(w, h * 0.14f)
        lineTo(w * 0.82f, h * 0.08f)
        lineTo(w * 0.64f, h * 0.06f)
        lineTo(w * 0.36f, h * 0.06f)
        lineTo(w * 0.18f, h * 0.08f)
        lineTo(0f, h * 0.14f)
        close()
    }
    drawPath(topCanopy, color = armorDark)
    drawLine(bevelEdge, Offset(0f, h * 0.14f), Offset(w * 0.18f, h * 0.08f), strokeThick)
    drawLine(bevelEdge, Offset(w * 0.18f, h * 0.08f), Offset(w * 0.82f, h * 0.08f), strokeThin)
    drawLine(bevelEdge, Offset(w * 0.82f, h * 0.08f), Offset(w, h * 0.14f), strokeThick)

    // Left & right thick armored diagonal pillars.
    val leftPillar = Path().apply {
        moveTo(0f, h * 0.14f)
        lineTo(w * 0.16f, h * 0.08f)
        lineTo(w * 0.19f, h * 0.09f)
        lineTo(w * 0.10f, h * 0.78f)
        lineTo(0f, h * 0.84f)
        close()
    }
    val rightPillar = Path().apply {
        moveTo(w, h * 0.14f)
        lineTo(w * 0.84f, h * 0.08f)
        lineTo(w * 0.81f, h * 0.09f)
        lineTo(w * 0.90f, h * 0.78f)
        lineTo(w, h * 0.84f)
        close()
    }
    drawPath(leftPillar, color = armorMid)
    drawPath(rightPillar, color = armorMid)
    drawPath(leftPillar, color = bevelEdge, style = Stroke(strokeThin))
    drawPath(rightPillar, color = bevelEdge, style = Stroke(strokeThin))

    // Massive lower tactical console deck.
    val lowerConsole = Path().apply {
        moveTo(0f, h * 0.82f)
        lineTo(w * 0.16f, h * 0.75f)
        lineTo(w * 0.34f, h * 0.80f)
        lineTo(w * 0.66f, h * 0.80f)
        lineTo(w * 0.84f, h * 0.75f)
        lineTo(w, h * 0.82f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(lowerConsole, color = armorDark)
    drawLine(bevelEdge, Offset(0f, h * 0.82f), Offset(w * 0.16f, h * 0.75f), strokeThick)
    drawLine(bevelEdge, Offset(w * 0.16f, h * 0.75f), Offset(w * 0.34f, h * 0.80f), strokeThin)
    drawLine(bevelEdge, Offset(w * 0.34f, h * 0.80f), Offset(w * 0.66f, h * 0.80f), strokeThin)
    drawLine(bevelEdge, Offset(w * 0.66f, h * 0.80f), Offset(w * 0.84f, h * 0.75f), strokeThin)
    drawLine(bevelEdge, Offset(w * 0.84f, h * 0.75f), Offset(w, h * 0.82f), strokeThick)

    // 3 operator seats along the lower bridge deck (left, center-commander, right) + holographic monitors.
    val seatColor = Color(0xFF192433)
    val seatTrim = Color(0xFF49627D)
    fun drawSeat(sx: Float, sy: Float, seatW: Float, seatH: Float) {
        val backrest = Path().apply {
            moveTo(sx - seatW * 0.45f, sy + seatH)
            lineTo(sx - seatW * 0.50f, sy + seatH * 0.28f)
            lineTo(sx - seatW * 0.25f, sy)
            lineTo(sx + seatW * 0.25f, sy)
            lineTo(sx + seatW * 0.50f, sy + seatH * 0.28f)
            lineTo(sx + seatW * 0.45f, sy + seatH)
            close()
        }
        drawPath(backrest, color = seatColor)
        drawPath(backrest, color = seatTrim, style = Stroke(strokeThin))
        // Glowing tactical screen right in front of the operator.
        drawRoundRect(
            color = holo.copy(alpha = 0.28f),
            topLeft = Offset(sx - seatW * 0.55f, sy - 10.dp.toPx()),
            size = Size(seatW * 1.1f, 7.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
        drawRect(
            color = holo.copy(alpha = 0.65f),
            topLeft = Offset(sx - seatW * 0.55f, sy - 10.dp.toPx()),
            size = Size(seatW * 1.1f, 7.dp.toPx()),
            style = Stroke(0.8.dp.toPx()),
        )
    }
    drawSeat(w * 0.24f, h * 0.79f, 26.dp.toPx(), 42.dp.toPx())
    drawSeat(w * 0.50f, h * 0.82f, 30.dp.toPx(), 46.dp.toPx())
    drawSeat(w * 0.76f, h * 0.79f, 26.dp.toPx(), 42.dp.toPx())

    // Angular cyan (#00E5FF) holographic octagonal radar & aiming reticle.
    val rOut = 28.dp.toPx()
    val rIn = 11.dp.toPx()
    val oct = Path()
    for (i in 0 until 8) {
        val a = (i * 45.0 + 22.5) * PI / 180.0
        val px = cx + cos(a).toFloat() * rOut
        val py = cy + sin(a).toFloat() * rOut
        if (i == 0) oct.moveTo(px, py) else oct.lineTo(px, py)
    }
    oct.close()
    drawPath(oct, color = holo.copy(alpha = 0.26f), style = Stroke(strokeThin))
    drawRect(
        color = holo.copy(alpha = 0.45f),
        topLeft = Offset(cx - rIn, cy - rIn),
        size = Size(rIn * 2, rIn * 2),
        style = Stroke(strokeThin),
    )
    val gap = 14.dp.toPx()
    drawLine(holo.copy(alpha = 0.45f), Offset(cx - rOut - 14.dp.toPx(), cy), Offset(cx - gap, cy), strokeThin)
    drawLine(holo.copy(alpha = 0.45f), Offset(cx + gap, cy), Offset(cx + rOut + 14.dp.toPx(), cy), strokeThin)

    // Upper angular course bracket.
    val drift = sin(playbackMs / 3200.0).toFloat() * 14f
    val tapeY = h * 0.11f
    drawLine(holo.copy(alpha = 0.35f), Offset(cx - w * 0.15f, tapeY), Offset(cx + w * 0.15f, tapeY), strokeThin)
    for (i in -4..4) {
        val tx = cx + i * 16.dp.toPx() + (drift % 16f)
        drawLine(holo.copy(alpha = 0.55f), Offset(tx, tapeY), Offset(tx, tapeY + 4.dp.toPx()), strokeThin)
    }
}

private fun DrawScope.drawKryosBridge(holo: Color, playbackMs: Long) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.45f
    val obsidianDark = Color(0xFF07120E).copy(alpha = 0.92f)
    val chitinEmerald = Color(0xFF102A20).copy(alpha = 0.86f)
    val bioVein = Color(0xFF287455).copy(alpha = 0.55f)
    val strokeThin = 1.dp.toPx()
    val strokeRib = 2.dp.toPx()

    // Curved chitinous upper arch frame.
    val topArch = Path().apply {
        moveTo(0f, 0f)
        lineTo(w, 0f)
        lineTo(w, h * 0.18f)
        cubicTo(w * 0.78f, h * 0.04f, w * 0.22f, h * 0.04f, 0f, h * 0.18f)
        close()
    }
    drawPath(topArch, color = obsidianDark)
    val archVein = Path().apply {
        moveTo(0f, h * 0.18f)
        cubicTo(w * 0.22f, h * 0.04f, w * 0.78f, h * 0.04f, w, h * 0.18f)
    }
    drawPath(archVein, color = bioVein, style = Stroke(strokeRib))

    // Left & right organic curved chitin ribs.
    val leftRib = Path().apply {
        moveTo(0f, h * 0.16f)
        quadraticTo(w * 0.17f, h * 0.15f, w * 0.14f, h * 0.50f)
        quadraticTo(w * 0.12f, h * 0.74f, w * 0.04f, h * 0.88f)
        lineTo(0f, h * 0.90f)
        close()
    }
    val rightRib = Path().apply {
        moveTo(w, h * 0.16f)
        quadraticTo(w * 0.83f, h * 0.15f, w * 0.86f, h * 0.50f)
        quadraticTo(w * 0.88f, h * 0.74f, w * 0.96f, h * 0.88f)
        lineTo(w, h * 0.90f)
        close()
    }
    drawPath(leftRib, color = chitinEmerald)
    drawPath(rightRib, color = chitinEmerald)
    drawPath(leftRib, color = bioVein, style = Stroke(strokeThin))
    drawPath(rightRib, color = bioVein, style = Stroke(strokeThin))

    // Organic segmented bio-console at bottom.
    val bioConsole = Path().apply {
        moveTo(0f, h * 0.84f)
        cubicTo(w * 0.24f, h * 0.74f, w * 0.76f, h * 0.74f, w, h * 0.84f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(bioConsole, color = obsidianDark)
    val consoleRim = Path().apply {
        moveTo(0f, h * 0.84f)
        cubicTo(w * 0.24f, h * 0.74f, w * 0.76f, h * 0.74f, w, h * 0.84f)
    }
    drawPath(consoleRim, color = bioVein, style = Stroke(strokeRib))

    // Amber (#FF9100) organic bio-scanner pods & hexagonal aiming lattice.
    val pulse = (0.65f + 0.35f * sin(playbackMs / 600.0)).toFloat()
    val hexR = 26.dp.toPx()
    val hex = Path()
    for (i in 0 until 6) {
        val a = (i * 60.0) * PI / 180.0
        val px = cx + cos(a).toFloat() * hexR
        val py = cy + sin(a).toFloat() * hexR
        if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
    }
    hex.close()
    drawPath(hex, color = holo.copy(alpha = 0.32f * pulse), style = Stroke(strokeThin))
    drawArc(
        color = holo.copy(alpha = 0.45f),
        startAngle = 210f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = Offset(cx - 42.dp.toPx(), cy - 42.dp.toPx()),
        size = Size(84.dp.toPx(), 84.dp.toPx()),
        style = Stroke(strokeThin),
    )
    drawArc(
        color = holo.copy(alpha = 0.45f),
        startAngle = 30f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = Offset(cx - 42.dp.toPx(), cy - 42.dp.toPx()),
        size = Size(84.dp.toPx(), 84.dp.toPx()),
        style = Stroke(strokeThin),
    )
    // Amber bio-nodes along lower chitin console.
    for (i in -2..2) {
        val nx = cx + i * 48.dp.toPx()
        val ny = h * 0.83f + kotlin.math.abs(i) * 4.dp.toPx()
        drawCircle(holo.copy(alpha = 0.22f * pulse), radius = 10.dp.toPx(), center = Offset(nx, ny))
        drawCircle(holo.copy(alpha = 0.65f), radius = 4.dp.toPx(), center = Offset(nx, ny), style = Stroke(strokeThin))
    }
}

private fun DrawScope.drawVesperaBridge(holo: Color, playbackMs: Long) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.46f
    val cobaltDark = Color(0xFF0D1528).copy(alpha = 0.80f)
    val chromeTrim = Color(0xFF9FB8EA).copy(alpha = 0.65f)
    val strokeChrome = 1.6.dp.toPx()
    val strokeThin = 1.dp.toPx()

    // Sleek futuristic chrome/cobalt panoramic thin struts leaving maximum open view.
    val leftArch = Path().apply {
        moveTo(0f, h * 0.24f)
        quadraticTo(w * 0.14f, h * 0.08f, w * 0.32f, 0f)
    }
    val rightArch = Path().apply {
        moveTo(w, h * 0.24f)
        quadraticTo(w * 0.86f, h * 0.08f, w * 0.68f, 0f)
    }
    drawPath(leftArch, color = cobaltDark, style = Stroke(8.dp.toPx()))
    drawPath(rightArch, color = cobaltDark, style = Stroke(8.dp.toPx()))
    drawPath(leftArch, color = chromeTrim, style = Stroke(strokeChrome))
    drawPath(rightArch, color = chromeTrim, style = Stroke(strokeChrome))

    // Thin lower streamlined cobalt dashboard with chrome accent edge.
    val dash = Path().apply {
        moveTo(0f, h * 0.88f)
        quadraticTo(cx, h * 0.78f, w, h * 0.88f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(dash, color = cobaltDark)
    val dashRim = Path().apply {
        moveTo(0f, h * 0.88f)
        quadraticTo(cx, h * 0.78f, w, h * 0.88f)
    }
    drawPath(dashRim, color = chromeTrim, style = Stroke(strokeChrome))

    // Smooth curved glass visor arcs (Signature Vespera glass HUD).
    val arcDash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
    drawArc(
        color = holo.copy(alpha = 0.28f),
        startAngle = 135f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(cx - h * 0.44f, cy - h * 0.44f),
        size = Size(h * 0.88f, h * 0.88f),
        style = Stroke(strokeThin, pathEffect = arcDash),
    )
    drawArc(
        color = holo.copy(alpha = 0.28f),
        startAngle = -45f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(cx - h * 0.44f, cy - h * 0.44f),
        size = Size(h * 0.88f, h * 0.88f),
        style = Stroke(strokeThin, pathEffect = arcDash),
    )

    // Gold (#FFD54F) sleek circular targeting reticle & azimuth sweep.
    val sweepAngle = ((playbackMs / 35L) % 360L).toFloat()
    drawCircle(holo.copy(alpha = 0.25f), radius = 24.dp.toPx(), center = Offset(cx, cy), style = Stroke(strokeThin))
    drawArc(
        color = holo.copy(alpha = 0.65f),
        startAngle = sweepAngle,
        sweepAngle = 60f,
        useCenter = false,
        topLeft = Offset(cx - 24.dp.toPx(), cy - 24.dp.toPx()),
        size = Size(48.dp.toPx(), 48.dp.toPx()),
        style = Stroke(1.6.dp.toPx()),
    )
    drawCircle(holo.copy(alpha = 0.60f), radius = 4.dp.toPx(), center = Offset(cx, cy), style = Stroke(strokeThin))

    // Gold glass telemetry arc under top edge.
    drawArc(
        color = holo.copy(alpha = 0.36f),
        startAngle = 240f,
        sweepAngle = 60f,
        useCenter = false,
        topLeft = Offset(cx - w * 0.25f, h * 0.06f),
        size = Size(w * 0.50f, h * 0.22f),
        style = Stroke(strokeThin),
    )
}

@Composable
fun BattleReplayScreen(
    replay: BattleReplay,
    accent: Color,
    attackerFaction: Faction = Faction.AEGIS,
    biome: Biome = Biome.TERRAN,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    scene: @Composable BoxScope.(speed: Int, cameraMode: BattleCameraMode, playbackMs: Long, sceneState: BattleSceneState) -> Unit = { _, _, _, _ -> },
) {
    var speed by remember(replay) { mutableStateOf(1) }
    var cameraMode by remember(replay) { mutableStateOf(BattleCameraMode.BRIDGE_COCKPIT) }
    val sceneState = remember(replay) { BattleSceneState() }
    var playbackMs by remember(replay) { mutableLongStateOf(0L) }
    var exited by remember(replay) { mutableStateOf(false) }
    val currentOnExit by rememberUpdatedState(onExit)

    fun finishOnce() {
        if (!exited) {
            exited = true
            currentOnExit()
        }
    }

    LaunchedEffect(replay, sceneState) {
        while (isActive && !exited) {
            withFrameNanos {
                playbackMs = sceneState.playbackMs
                if (sceneState.finished) {
                    finishOnce()
                }
            }
        }
    }

    Box(modifier.fillMaxSize().background(VisorColors.Void)) {
        scene(speed, cameraMode, playbackMs, sceneState)
        BattleReplayHud(
            replay = replay,
            playbackMs = playbackMs,
            accent = accent,
            attackerFaction = attackerFaction,
            speed = speed,
            cameraMode = cameraMode,
            onSpeedChange = { speed = it },
            onCameraChange = { cameraMode = it },
            onSkip = { finishOnce() },
            modifier = Modifier.fillMaxSize(),
        )
        VisorText(
            "REPLAY // ${replay.report.battleId.take(8).uppercase(Locale.US)}",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            modifier = Modifier.align(Alignment.TopStart).padding(14.dp, 40.dp),
        )
    }
}

fun BattleReport.isBloodlessCapture(): Boolean =
    spaceRounds == 0 &&
        groundRounds == 0 &&
        defenderLosses.totalUnits == 0 &&
        attackerLosses.totalUnits == 0 &&
        survivingDefenderShips.isEmpty() &&
        survivingDefenderTroops.isEmpty()

@Composable
fun BattleSummaryDialog(
    report: BattleReport,
    localPlayerId: String,
    accent: Color,
    onDismiss: () -> Unit,
    onWatchReplay: (() -> Unit)? = null,
) {
    val playerWon = report.winnerId == localPlayerId
    val bloodless = report.isBloodlessCapture()
    val headline = when {
        bloodless && report.isPlanetCaptured && playerWon -> "СЕКТОР ЗАХВАЧЕН БЕЗ БОЯ"
        bloodless && playerWon -> "РАЗВЕДКА СЕКТОРА // БЕЗ СОПРОТИВЛЕНИЯ"
        report.isPlanetCaptured && playerWon -> "ПОБЕДА // ПЛАНЕТА ЗАХВАЧЕНА"
        playerWon -> "ПОБЕДА // БОЙ ЗАВЕРШЁН"
        else -> "ПОРАЖЕНИЕ // ОТСТУПЛЕНИЕ"
    }
    val headlineColor = if (playerWon) accent else VisorColors.ProgressAttack

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .width(420.dp)
                .background(VisorColors.Panel.copy(alpha = 0.96f))
                .border(1.dp, headlineColor.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(headline, style = VisorType.title, color = headlineColor)
                VisorButton(
                    label = "[ X ]",
                    accent = VisorColors.TextDim,
                    onClick = onDismiss,
                    modifier = Modifier.width(42.dp).height(22.dp),
                )
            }
            VisorText(
                if (bloodless) {
                    "СЕКТОР ${report.battleId.take(16).uppercase(Locale.US)} · СОПРОТИВЛЕНИЯ НЕ ОБНАРУЖЕНО"
                } else {
                    "БОЙ ${report.battleId.take(16).uppercase(Locale.US)} · РАУНДЫ: ${report.spaceRounds} КОСМ. / ${report.groundRounds} НАЗ."
                },
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    VisorText("ПОТЕРИ АТАКУЮЩЕГО", style = VisorType.micro, color = VisorColors.ProgressAttack)
                    if (report.attackerLosses.totalUnits == 0) {
                        VisorText("Без потерь", style = VisorType.micro, color = VisorColors.TextDim)
                    } else {
                        report.attackerLosses.ships.forEach { (ship, count) ->
                            VisorText("${ship.hull.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                        report.attackerLosses.troops.forEach { (troop, count) ->
                            VisorText("${troop.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    VisorText("ПОТЕРИ ЗАЩИТНИКА", style = VisorType.micro, color = VisorColors.ProgressDefender)
                    if (report.defenderLosses.totalUnits == 0) {
                        VisorText("Без потерь", style = VisorType.micro, color = VisorColors.TextDim)
                    } else {
                        report.defenderLosses.ships.forEach { (ship, count) ->
                            VisorText("${ship.hull.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                        report.defenderLosses.troops.forEach { (troop, count) ->
                            VisorText("${troop.displayName}: -$count", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                        if (report.defenderLosses.orbitalDefenseUnits > 0) {
                            VisorText("Турели: -${report.defenderLosses.orbitalDefenseUnits}", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                    }
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            VisorText("ТРОФЕИ И НАГРАДЫ (НАЧИСЛЕНО)", style = VisorType.micro, color = VisorColors.VesperaAccent)
            val loot = report.lootedResources
            val hasRewards = loot.metal > 0.5 || loot.gas > 0.5 || loot.crystals > 0.5 || report.rewardVoidCores > 0
            if (hasRewards) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (loot.metal > 0.5) VisorText("+${formatAmount(loot.metal)} MTL", style = VisorType.label, color = VisorColors.TextPrimary)
                    if (loot.gas > 0.5) VisorText("+${formatAmount(loot.gas)} GAS", style = VisorType.label, color = VisorColors.TextPrimary)
                    if (loot.crystals > 0.5) VisorText("+${formatAmount(loot.crystals)} CRY", style = VisorType.label, color = VisorColors.TextPrimary)
                    if (report.rewardVoidCores > 0) VisorText("+${report.rewardVoidCores} VC", style = VisorType.label, color = VisorColors.VesperaAccent)
                }
            } else {
                VisorText("Ресурсы не захвачены", style = VisorType.micro, color = VisorColors.TextDim)
            }

            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onWatchReplay != null && !bloodless) {
                    VisorButton(
                        label = "СМОТРЕТЬ 3D-РЕПЛЕЙ",
                        accent = accent,
                        onClick = onWatchReplay,
                        modifier = Modifier.weight(1f).height(26.dp),
                    )
                }
                VisorButton(
                    label = "ЗАКРЫТЬ",
                    accent = VisorColors.TextDim,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(26.dp),
                )
            }
        }
    }
}

@Composable
private fun GroundAssaultPanel(
    replay: BattleReplay,
    share: Float,
    modifier: Modifier = Modifier,
) {
    val report = replay.report
    val atkTroops = report.survivingAttackerTroops.values.sum() + report.attackerLosses.troops.values.sum()
    val defTroops = report.survivingDefenderTroops.values.sum() + report.defenderLosses.troops.values.sum()
    val atkShips = report.survivingAttackerShips.values.sum() + report.attackerLosses.ships.values.sum()
    val defShips = report.survivingDefenderShips.values.sum() + report.defenderLosses.ships.values.sum()
    val defTurrets = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits
    val sectors = 5
    val animatedShare by animateFloatAsState(targetValue = share.coerceIn(0f, 1f), animationSpec = tween(700), label = "groundShare")
    val captured = (animatedShare * sectors).roundToInt().coerceIn(0, sectors)
    val transition = rememberInfiniteTransition(label = "groundAssault")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Restart),
        label = "groundSweep",
    )

    Column(
        modifier
            .width(250.dp)
            .background(VisorColors.Panel.copy(alpha = 0.90f))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        VisorText("GROUND ASSAULT // HOLO-TABLE", style = VisorType.label, color = VisorColors.TextPrimary)
        VisorText("Тактический стол: захват секторов", style = VisorType.micro, color = VisorColors.TextDim)
        Spacer(Modifier.height(2.dp))
        Canvas(Modifier.fillMaxWidth().height(92.dp)) {
            val w = size.width
            val h = size.height
            val cell = 18.dp.toPx()
            val cols = (w / cell).toInt().coerceAtLeast(6)
            val rows = (h / cell).toInt().coerceAtLeast(4)
            // Surface grid / relief.
            for (x in 0..cols) {
                drawLine(
                    color = VisorColors.Hairline.copy(alpha = 0.35f),
                    start = Offset(x * cell, 0f),
                    end = Offset(x * cell, h),
                    strokeWidth = 0.6.dp.toPx(),
                )
            }
            for (y in 0..rows) {
                drawLine(
                    color = VisorColors.Hairline.copy(alpha = 0.35f),
                    start = Offset(0f, y * cell),
                    end = Offset(w, y * cell),
                    strokeWidth = 0.6.dp.toPx(),
                )
            }
            // Relief contour around the centre.
            drawOval(
                color = VisorColors.AegisAccent.copy(alpha = 0.18f),
                topLeft = Offset(w * 0.18f, h * 0.18f),
                size = Size(w * 0.64f, h * 0.64f),
                style = Stroke(1.2.dp.toPx()),
            )
            // Capture lane and markers.
            val laneY = h * 0.5f
            drawLine(
                color = VisorColors.ProgressDefender.copy(alpha = 0.5f),
                start = Offset(10.dp.toPx(), laneY),
                end = Offset(w - 10.dp.toPx(), laneY),
                strokeWidth = 1.4.dp.toPx(),
            )
            val spacing = (w - 20.dp.toPx()) / (sectors - 1).coerceAtLeast(1)
            for (i in 0 until sectors) {
                val x = 10.dp.toPx() + spacing * i
                val color = if (i < captured) VisorColors.ProgressAttack else VisorColors.ProgressDefender
                // Tank/mech forward markers (attacker).
                if (i <= captured) {
                    drawRoundRect(
                        color = VisorColors.ProgressAttack.copy(alpha = 0.85f),
                        topLeft = Offset(x - 5.dp.toPx(), laneY - 16.dp.toPx()),
                        size = Size(10.dp.toPx(), 8.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx()),
                    )
                }
                // Infantry/support markers follow behind.
                if (i >= captured - 1 && i <= captured + 1) {
                    drawCircle(
                        color = VisorColors.AegisAccent.copy(alpha = 0.8f),
                        radius = 3.dp.toPx(),
                        center = Offset(x, laneY + 12.dp.toPx()),
                    )
                }
                drawCircle(color = color.copy(alpha = 0.28f), radius = 10.dp.toPx(), center = Offset(x, laneY))
                drawCircle(color = color, radius = 6.dp.toPx(), center = Offset(x, laneY), style = Stroke(1.2.dp.toPx()))
                drawCircle(color = Color.White, radius = 1.8.dp.toPx(), center = Offset(x, laneY))
            }
            // Animated vanguard and trailing infantry.
            val laneWidth = w - 20.dp.toPx()
            val vanguardX = 10.dp.toPx() + laneWidth * animatedShare
            drawRoundRect(
                color = VisorColors.ProgressAttack.copy(alpha = 0.95f),
                topLeft = Offset(vanguardX - 7.dp.toPx(), laneY - 20.dp.toPx()),
                size = Size(14.dp.toPx(), 10.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            drawCircle(
                color = VisorColors.AegisAccent.copy(alpha = 0.9f),
                radius = 4.dp.toPx(),
                center = Offset(vanguardX - 16.dp.toPx(), laneY + 14.dp.toPx()),
            )
            drawCircle(
                color = VisorColors.AegisAccent.copy(alpha = 0.9f),
                radius = 4.dp.toPx(),
                center = Offset(vanguardX - 28.dp.toPx(), laneY + 14.dp.toPx()),
            )
            // Cover markers behind infantry.
            for (i in 0..2) {
                val coverX = vanguardX - 42.dp.toPx() + i * 12.dp.toPx()
                drawRoundRect(
                    color = VisorColors.TextDim.copy(alpha = 0.35f),
                    topLeft = Offset(coverX, laneY + 20.dp.toPx()),
                    size = Size(8.dp.toPx(), 6.dp.toPx()),
                    cornerRadius = CornerRadius(1.dp.toPx()),
                )
            }
            // Sweeping assault highlight.
            drawCircle(
                color = VisorColors.ProgressAttack.copy(alpha = 0.25f + 0.25f * sweep),
                radius = (12.dp.toPx() + 6.dp.toPx() * sweep),
                center = Offset(vanguardX, laneY),
                style = Stroke(1.6.dp.toPx()),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            VisorText("ЗАХВАЧЕНО $captured/$sectors", style = VisorType.micro, color = VisorColors.ProgressAttack)
            VisorText("ПРОГРЕСС ${(animatedShare * 100f).roundToInt()}%", style = VisorType.micro, color = VisorColors.TextDim)
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(VisorColors.Hairline)) {
            Box(Modifier.fillMaxWidth(animatedShare.coerceIn(0f, 1f)).height(3.dp).background(VisorColors.ProgressAttack))
        }
        Spacer(Modifier.height(2.dp))
        VisorText("АТАКА: $atkShips кор. · $atkTroops дес.", style = VisorType.micro, color = VisorColors.ProgressAttack)
        VisorText("ОБОРОНА: $defShips кор. · $defTroops дес. · $defTurrets тур.", style = VisorType.micro, color = VisorColors.ProgressDefender)
    }
}

/**
 * Computes attacker/defender balance at [playbackMs] directly from CombatEngine's
 * maneuvers, ShieldImpact and UnitDestroyed events.
 */
private fun computeBattleProgressAt(replay: BattleReplay, playbackMs: Long): BattleProgressMetrics {
    val report = replay.report
    val events = report.events

    val squadSide = mutableMapOf<String, BattleSide>()
    val squadShipType = mutableMapOf<String, ShipType?>()
    events.filterIsInstance<SquadManeuver>().forEach { m ->
        squadSide[m.squadId] = m.side
        squadShipType[m.squadId] = m.shipType
    }

    val initAttacker = sideStrength(
        report.survivingAttackerShips,
        report.attackerLosses.ships,
        report.survivingAttackerTroops,
        report.attackerLosses.troops,
        orbitalTurrets = 0,
    ).coerceAtLeast(1.0)
    val initDefender = sideStrength(
        report.survivingDefenderShips,
        report.defenderLosses.ships,
        report.survivingDefenderTroops,
        report.defenderLosses.troops,
        orbitalTurrets = report.defenderLosses.orbitalDefenseUnits + report.survivingDefenderTurrets,
    ).coerceAtLeast(1.0)

    var lostAttacker = 0.0
    var lostDefender = 0.0
    var attackerShield = 1f
    var defenderShield = 1f
    var currentPhase = BattlePhase.ORBITAL_BATTLE

    events.forEach { ev ->
        if (ev.timestampMs > playbackMs) return@forEach
        when (ev) {
            is PhaseTransition -> currentPhase = ev.newPhase
            is ShieldImpact -> {
                val side = inferSide(ev.targetSquadId, squadSide)
                val ratio = ev.remainingShieldRatio.toFloat().coerceIn(0f, 1f)
                if (side == BattleSide.ATTACKER) attackerShield = ratio else defenderShield = ratio
            }
            is UnitDestroyed -> {
                val fade = ((playbackMs - ev.timestampMs).toFloat() / 220f).coerceIn(0.15f, 1f)
                val unitHp = squadShipType[ev.squadId]?.stats?.hp
                    ?: if (ev.squadId.contains("orbital_defense")) 400.0 else 120.0
                val lostValue = unitHp * ev.unitsLost * fade
                if (inferSide(ev.squadId, squadSide) == BattleSide.ATTACKER) {
                    lostAttacker += lostValue
                } else {
                    lostDefender += lostValue
                }
            }
            else -> Unit
        }
    }

    val atkPower = (initAttacker - lostAttacker).coerceAtLeast(0.0) * (0.72 + 0.28 * attackerShield)
    val defPower = (initDefender - lostDefender).coerceAtLeast(0.0) * (0.72 + 0.28 * defenderShield)
    val total = (atkPower + defPower).coerceAtLeast(1.0)
    val share = (atkPower / total).toFloat().coerceIn(0.04f, 0.96f)

    val phaseText = if (currentPhase == BattlePhase.GROUND_ASSAULT) "GROUND ASSAULT" else "ORBITAL ENGAGEMENT"
    return BattleProgressMetrics(
        attackerShare = share,
        phaseLabel = phaseText,
    )
}

private fun inferSide(squadId: String, known: Map<String, BattleSide>): BattleSide {
    known[squadId]?.let { return it }
    if (squadId.startsWith("defender") || squadId.contains("kryos")) return BattleSide.DEFENDER
    return BattleSide.ATTACKER
}

/** Sum of remaining and lost units as an initial-strength baseline. */
private fun sideStrength(
    survivingShips: Map<ShipType, Int>,
    lostShips: Map<ShipType, Int>,
    survivingTroops: Map<TroopType, Int>,
    lostTroops: Map<TroopType, Int>,
    orbitalTurrets: Int,
): Double {
    var total = orbitalTurrets * 400.0
    survivingShips.forEach { (ship, count) ->
        total += ship.stats.hp * count
    }
    lostShips.forEach { (ship, count) ->
        total += ship.stats.hp * count
    }
    survivingTroops.forEach { (_, count) ->
        total += 100.0 * count
    }
    lostTroops.forEach { (_, count) ->
        total += 100.0 * count
    }
    return total
}
