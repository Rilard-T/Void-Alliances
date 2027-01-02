package com.voidalliances.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.rememberProjectionFrame
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.render.SystemTapResolver

/**
 * [V48] Тактические голографические маркеры аномалий на карте СИСТЕМЫ.
 *
 * Заменяют прежние кислотно-жёлтые 3D-квадраты: мирный сигнал — циан, боевой
 * контакт — янтарный/алый. Подпись выбранного объекта — широкая пилюля
 * (`220 dp`), поэтому «Брошенный крейсер» и «Астероидный тайник» не режутся
 * многоточием.
 */
@Composable
internal fun SystemAnomalyHoloLayer(
    state: com.voidalliances.core.model.GameState,
    systemId: String?,
    projection: ScreenProjection?,
    now: Long = System.currentTimeMillis(),
    selectedAnomalyId: String? = null,
    hideSelectedLabel: Boolean = false,
    projectionActive: Boolean = true,
    onAnomaly: (SpaceAnomaly) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ownPlanet = remember(state.planets, state.player.id) {
        state.planets.firstOrNull { it.ownerId == state.player.id }
    }
    val activeSystemId = systemId ?: ownPlanet?.systemId
    val density = LocalDensity.current
    val frame = rememberProjectionFrame(projection, active = projectionActive)
    val planets = remember(state.planets, activeSystemId) {
        state.planets.filter { it.systemId == activeSystemId }
    }
    val anomalyTimeBucket = if (state.anomalies.isEmpty()) 0L else now / 1_000L
    val anomalies = remember(state.anomalies, activeSystemId, anomalyTimeBucket) {
        state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
    }
    Box(modifier.fillMaxSize()) {
        anomalies.forEachIndexed { index, anomaly ->
            val projectionIndex = planets.size + index
            val hasProjection = projection != null && frame.size >= projectionIndex * 3 + 3
            if (hasProjection && frame[projectionIndex * 3 + 2] <= 0.5f) return@forEachIndexed
            val posX = if (hasProjection) {
                with(density) { frame[projectionIndex * 3].toDp() }
            } else {
                0.dp
            }
            val posY = if (hasProjection) {
                with(density) { frame[projectionIndex * 3 + 1].toDp() }
            } else {
                0.dp
            }
            val selected = selectedAnomalyId == anomaly.id
            val riskTier = anomaly.riskLevel.coerceIn(1, 3)
            // [V71b] Визуальная градация аномалий: мирные/разведывательные — циан/изумруд,
            // боевые — янтарь (риск 1–2) и алый (риск 3, фронтир/пульсар).
            val anomalyColor = when {
                anomaly.isPeaceful && anomaly.type == com.voidalliances.core.model.AnomalyType.GAS_ANOMALY ->
                    VisorColors.Gas
                anomaly.isPeaceful -> VisorColors.XylarAccent
                riskTier >= 3 -> VisorColors.Danger
                else -> VisorColors.Warning
            }
            val alertColor = when {
                anomaly.isPeaceful -> anomalyColor
                riskTier >= 3 -> VisorColors.Danger
                else -> VisorColors.Warning
            }
            val diamondFillColor = anomalyColor.copy(alpha = 0.14f)
            val crossLineColor = anomalyColor.copy(alpha = 0.55f)
            val currentAnomaly by rememberUpdatedState(anomaly)
            val currentOnAnomaly by rememberUpdatedState(onAnomaly)
            val coreTapDp = SystemTapResolver.ANOMALY_HOLO_CORE_TAP_DP.dp
            // [V71b] 0 новых аллокаций в DrawScope: Path, Stroke и размеры в px кэшированы.
            val diamondPath = remember(anomaly.id) { Path() }
            val strokePx = with(density) { 1.4.dp.toPx() }
            val diamondStroke = remember(strokePx) { Stroke(strokePx) }
            val crossStrokePx = with(density) { 1.dp.toPx() }
            val coreRadiusPx = with(density) { 2.4.dp.toPx() }
            val pipRadiusPx = with(density) { 1.5.dp.toPx() }
            val pipSpacingPx = with(density) { 4.2.dp.toPx() }
            val chevronHalfPx = with(density) { 2.0.dp.toPx() }
            val chevronStrokePx = with(density) { 1.15.dp.toPx() }
            Box(
                modifier = Modifier
                    .offset(x = posX - 110.dp, y = posY - coreTapDp / 2)
                    .width(220.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopCenter, unbounded = true)
                        .pointerInput(anomaly.id) {
                            detectTapGestures { currentOnAnomaly(currentAnomaly) }
                        },
                ) {
                    // [V50/V63g/V71b] Компактный голографический ромб + 1–3 точки/шеврона риска
                    // без раздувания подписей, внутри комфортного тач-хитбокса 36×36 dp.
                    Box(
                        modifier = Modifier.size(coreTapDp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(width = 22.dp, height = 24.dp)) {
                            val cx = size.width * 0.5f
                            val dHalf = size.width * 0.36f
                            val cy = dHalf + 1f
                            diamondPath.reset()
                            diamondPath.moveTo(cx, cy - dHalf)
                            diamondPath.lineTo(cx + dHalf, cy)
                            diamondPath.lineTo(cx, cy + dHalf)
                            diamondPath.lineTo(cx - dHalf, cy)
                            diamondPath.close()
                            drawPath(diamondPath, color = diamondFillColor)
                            drawPath(diamondPath, color = anomalyColor, style = diamondStroke)
                            val inner = dHalf * 0.46f
                            drawLine(crossLineColor, Offset(cx - inner, cy), Offset(cx + inner, cy), crossStrokePx)
                            drawLine(crossLineColor, Offset(cx, cy - inner), Offset(cx, cy + inner), crossStrokePx)
                            drawCircle(alertColor, radius = coreRadiusPx, center = Offset(cx, cy))
                            // Компактные маркеры риска (1–3) прямо под ромбом без текстовых плашек.
                            val pipsY = cy + dHalf + pipRadiusPx * 2.1f
                            if (anomaly.isPeaceful) {
                                drawCircle(
                                    color = anomalyColor,
                                    radius = pipRadiusPx,
                                    center = Offset(cx, pipsY),
                                )
                            } else {
                                val startX = cx - (riskTier - 1) * pipSpacingPx * 0.5f
                                for (i in 0 until riskTier) {
                                    val px = startX + i * pipSpacingPx
                                    if (riskTier >= 3) {
                                        // Мини-шевроны для Кольца 3 (элитный/пульсарный контакт)
                                        drawLine(
                                            color = alertColor,
                                            start = Offset(px - chevronHalfPx, pipsY + chevronHalfPx * 0.5f),
                                            end = Offset(px, pipsY - chevronHalfPx * 0.55f),
                                            strokeWidth = chevronStrokePx,
                                        )
                                        drawLine(
                                            color = alertColor,
                                            start = Offset(px, pipsY - chevronHalfPx * 0.55f),
                                            end = Offset(px + chevronHalfPx, pipsY + chevronHalfPx * 0.5f),
                                            strokeWidth = chevronStrokePx,
                                        )
                                    } else {
                                        drawCircle(
                                            color = alertColor,
                                            radius = pipRadiusPx,
                                            center = Offset(px, pipsY),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (selected && !hideSelectedLabel) {
                        Box(
                            Modifier
                                .padding(top = 0.dp)
                                .widthIn(max = 220.dp)
                                .background(VisorColors.Panel.copy(alpha = 0.90f), RoundedCornerShape(2.dp))
                                .border(1.dp, anomalyColor.copy(alpha = 0.70f), RoundedCornerShape(2.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            VisorText(
                                anomaly.type.displayName,
                                style = VisorType.micro,
                                color = anomalyColor,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}
