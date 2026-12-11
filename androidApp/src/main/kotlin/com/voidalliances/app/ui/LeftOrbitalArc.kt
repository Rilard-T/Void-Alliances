package com.voidalliances.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class MapScale(val label: String) {
    GALAXY("ГАЛАКТИКА"),
    SYSTEM("СИСТЕМА"),
    BASE("БАЗА"),
}

/** Векторная иконка режима для плавающего дока навигации. */
val MapScale.icon: ImageVector
    get() = when (this) {
        MapScale.GALAXY -> VisorIcons.NavGalaxy
        MapScale.SYSTEM -> VisorIcons.NavSystem
        MapScale.BASE -> VisorIcons.NavBase
    }

/**
 * Плавающий трапециевидный док `ГАЛАКТИКА / СИСТЕМА / БАЗА`.
 *
 * Три равных слота с фиксированными позициями: активный режим выделен крупным
 * светящимся кругом за иконкой, подпись видна у всех трёх кнопок. Ширина дока
 * ограничена `widthIn`, поэтому на `800×360` при `fontScale = 1.3f` подписи
 * не обрезаются и соседние кнопки не сдвигаются.
 */
@Composable
fun BottomScaleNavBar(
    selected: MapScale,
    accent: Color,
    onSelect: (MapScale) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val currentOnSelect by rememberUpdatedState(onSelect)
    val dockShape = remember { VisorTrapezoidShape(topCut = 12.dp, bottomCut = 4.dp) }
    val fontScale = LocalDensity.current.fontScale
    val tight = fontScale > 1.15f
    val labelStyle = if (tight) {
        VisorType.micro.copy(letterSpacing = 0.2.sp)
    } else {
        VisorType.label.copy(letterSpacing = 0.6.sp)
    }

    Row(
        modifier = modifier
            .widthIn(min = if (tight) 244.dp else 268.dp, max = 360.dp)
            .heightIn(min = 42.dp)
            .clip(dockShape)
            .background(VisorColors.Surface.copy(alpha = VISOR_CAPSULE_ALPHA), dockShape)
            .border(1.dp, accent.copy(alpha = 0.42f), dockShape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapScale.entries.forEach { scale ->
            val active = scale == selected
            val interaction = remember(scale) { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val scaleAnim by animateFloatAsState(
                targetValue = if (pressed) 0.96f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "navDockPress",
            )
            LaunchedEffect(pressed) {
                if (pressed) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 32.dp)
                    .graphicsLayer {
                        scaleX = scaleAnim
                        scaleY = scaleAnim
                    }
                    .clip(VisorCapsuleShape(5.dp))
                    .clickable(interactionSource = interaction, indication = null) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnSelect(scale)
                    }
                    .padding(horizontal = 3.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Крупный светящийся круг: только у активного режима.
                Box(
                    modifier = Modifier.size(if (tight) 28.dp else 30.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(if (tight) 28.dp else 30.dp)) {
                        val r = size.minDimension / 2f
                        if (active) {
                            drawCircle(accent.copy(alpha = 0.10f), radius = r)
                            drawCircle(accent.copy(alpha = 0.22f), radius = r * 0.84f)
                            drawCircle(
                                color = accent.copy(alpha = 0.95f),
                                radius = r * 0.72f,
                                style = Stroke(width = 1.4.dp.toPx()),
                            )
                            drawCircle(
                                color = VisorColors.AccentSoftFill.copy(alpha = 0.85f),
                                radius = r * 0.66f,
                            )
                        } else {
                            drawCircle(
                                color = VisorColors.BorderSubtle.copy(alpha = 0.85f),
                                radius = r * 0.72f,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                        }
                        // Нижняя акцентная засечка под иконкой: читаемый «прицел».
                        if (active) {
                            drawLine(
                                color = accent,
                                start = Offset(r - r * 0.30f, size.height - 1.dp.toPx()),
                                end = Offset(r + r * 0.30f, size.height - 1.dp.toPx()),
                                strokeWidth = 1.4.dp.toPx(),
                            )
                        }
                    }
                    VisorIcon(
                        imageVector = scale.icon,
                        tint = when {
                            active -> VisorColors.AccentHighlight
                            pressed -> accent
                            else -> VisorColors.TextSecondary
                        },
                        size = if (tight) 14.dp else 15.dp,
                    )
                }
                VisorText(
                    scale.label,
                    style = labelStyle,
                    color = when {
                        active -> VisorColors.AccentHighlight
                        pressed -> VisorColors.TextPrimary
                        else -> VisorColors.TextSecondary
                    },
                    maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
fun VisorToggle(
    hidden: Boolean,
    accent: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnToggle by rememberUpdatedState(onToggle)
    val shape = remember { VisorCapsuleShape(5.dp) }
    Box(
        modifier
            .heightIn(min = 26.dp)
            .clip(shape)
            .background(VisorColors.Surface.copy(alpha = VISOR_CAPSULE_ALPHA), shape)
            .border(1.dp, accent.copy(alpha = if (hidden) 0.8f else 0.40f), shape)
            .pointerInput(Unit) { detectTapGestures { currentOnToggle() } }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        VisorText(
            if (hidden) "▸ ВИЗОР" else "▾ ВИЗОР",
            style = VisorType.micro,
            color = if (hidden) accent else VisorColors.TextDim,
        )
    }
}
