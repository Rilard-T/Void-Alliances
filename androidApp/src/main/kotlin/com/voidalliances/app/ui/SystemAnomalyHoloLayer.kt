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
            val anomalyColor = if (anomaly.isPeaceful) VisorColors.XylarAccent else VisorColors.VesperaAccent
            val alertColor = if (anomaly.isPeaceful) VisorColors.XylarAccent else VisorColors.ProgressAttack
            val currentAnomaly by rememberUpdatedState(anomaly)
            val currentOnAnomaly by rememberUpdatedState(onAnomaly)
            val coreTapDp = SystemTapResolver.ANOMALY_HOLO_CORE_TAP_DP.dp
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
                    // [V50/V63g] Визуальный ромб остаётся компактным (16 dp),
                    // но центрирован в комфортном мобильном тач-хитбоксе 36×36 dp
                    // поверх слоя бейджей (`zIndex 2.2f`); внешний радиус 34 dp
                    // добирается умным 3D-хит-тестом `StarSystemRenderer.findTapTarget`.
                    Box(
                        modifier = Modifier.size(coreTapDp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(16.dp)) {
                            val c = Offset(size.width / 2f, size.height / 2f)
                            val half = size.width / 2f
                            val diamond = Path().apply {
                                moveTo(c.x, 0f)
                                lineTo(size.width, c.y)
                                lineTo(c.x, size.height)
                                lineTo(0f, c.y)
                                close()
                            }
                            drawPath(diamond, color = anomalyColor.copy(alpha = 0.14f))
                            drawPath(diamond, color = anomalyColor, style = Stroke(1.4.dp.toPx()))
                            val inner = half * 0.46f
                            drawLine(anomalyColor.copy(alpha = 0.55f), Offset(c.x - inner, c.y), Offset(c.x + inner, c.y), 1.dp.toPx())
                            drawLine(anomalyColor.copy(alpha = 0.55f), Offset(c.x, c.y - inner), Offset(c.x, c.y + inner), 1.dp.toPx())
                            drawCircle(alertColor, radius = 2.4.dp.toPx(), center = c)
                            if (!anomaly.isPeaceful) {
                                drawCircle(
                                    color = alertColor,
                                    radius = 1.8.dp.toPx(),
                                    center = Offset(size.width * 0.76f, size.height * 0.24f),
                                )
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
