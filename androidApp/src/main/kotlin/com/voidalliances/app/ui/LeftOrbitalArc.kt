package com.voidalliances.app.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class MapScale(val label: String) {
    GALAXY("ГАЛАКТИКА"),
    SYSTEM("СИСТЕМА"),
    BASE("БАЗА"),
}

/** Векторная иконка режима для гибридной нижней навигации. */
val MapScale.icon: ImageVector
    get() = when (this) {
        MapScale.GALAXY -> VisorIcons.NavGalaxy
        MapScale.SYSTEM -> VisorIcons.NavSystem
        MapScale.BASE -> VisorIcons.NavBase
    }

/**
 * Гибридный переключатель масштаба `ГАЛАКТИКА / СИСТЕМА / БАЗА`.
 *
 * Все три иконки присутствуют всегда и никогда не обрезаются: неактивные
 * вкладки — компактные квадратные кнопки (`36.dp`, зона тапа ≥ 36.dp),
 * активная раскрывается в циановую пилюлю `[иконка + подпись]`. Раньше полоса
 * сжималась под ширину и на 800×360 `БАЗА` схлопывалась в `...`.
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
    val shape = remember { RoundedCornerShape(6.dp) }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapScale.entries.forEach { scale ->
            val active = scale == selected
            val interaction = remember(scale) { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            if (active) {
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(shape)
                        .background(VisorColors.AccentSoftFill, shape)
                        .border(1.dp, accent, shape)
                        .pointerInput(scale) {
                            detectTapGestures {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnSelect(scale)
                            }
                        }
                        .padding(horizontal = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(imageVector = scale.icon, tint = accent, size = 15.dp)
                    VisorText(
                        scale.label,
                        style = VisorType.micro.copy(letterSpacing = 0.3.sp),
                        color = accent,
                        maxLines = 1,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(shape)
                        .background(
                            if (pressed) VisorColors.AccentSoftFill else VisorColors.Panel.copy(alpha = 0.92f),
                            shape,
                        )
                        .border(1.dp, if (pressed) accent else VisorColors.BorderSubtle, shape)
                        .clickable(interactionSource = interaction, indication = null) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnSelect(scale)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    VisorIcon(
                        imageVector = scale.icon,
                        tint = if (pressed) accent else VisorColors.TextSecondary,
                        size = 17.dp,
                    )
                }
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
    val shape = remember { TacticalChamferShape(5.dp) }
    Box(
        modifier
            .height(24.dp)
            .clip(shape)
            .background(VisorColors.Panel.copy(alpha = 0.92f), shape)
            .border(1.dp, accent.copy(alpha = if (hidden) 0.8f else 0.45f), shape)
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
