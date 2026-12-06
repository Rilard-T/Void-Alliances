package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

enum class MapScale(val label: String) {
    GALAXY("GALAXY"),
    SYSTEM("SYSTEM"),
    BASE("BASE"),
}

/**
 * Horizontal bottom-center tactical scale bar in the style of BattleReplayHud buttons:
 * [ GALAXY ]  [ SYSTEM ]  [ BASE ].
 */
@Composable
fun BottomScaleNavBar(
    selected: MapScale,
    accent: Color,
    onSelect: (MapScale) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    Row(
        modifier = modifier,
        // Плотнее чипы: на 360dp полоса не доходит до VISOR и кнопок справа.
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapScale.entries.forEach { scale ->
            val isSelected = scale == selected
            Box(
                Modifier
                    .height(24.dp)
                    .background(
                        if (isSelected) accent.copy(alpha = 0.18f) else VisorColors.Panel.copy(alpha = 0.92f),
                        RoundedCornerShape(2.dp),
                    )
                    .border(
                        1.dp,
                        if (isSelected) accent.copy(alpha = 0.85f) else VisorColors.Hairline,
                        RoundedCornerShape(2.dp),
                    )
                    .pointerInput(scale) { detectTapGestures { currentOnSelect(scale) } }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                VisorText(
                    scale.label,
                    style = VisorType.micro,
                    color = if (isSelected) accent else VisorColors.TextDim,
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
    Box(
        modifier
            .height(24.dp)
            .background(VisorColors.Panel.copy(alpha = 0.92f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = if (hidden) 0.8f else 0.45f), RoundedCornerShape(2.dp))
            .pointerInput(Unit) { detectTapGestures { currentOnToggle() } }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        VisorText(
            // Короткая подпись: переключатель не должен наезжать на чипы
            // GALAXY/SYSTEM/BASE в нижнем центре экрана.
            if (hidden) "▸ VISOR" else "▾ VISOR",
            style = VisorType.micro,
            color = if (hidden) accent else VisorColors.TextDim,
        )
    }
}
