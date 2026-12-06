package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

enum class MapScale(val label: String) {
    GALAXY("GALAXY"),
    SYSTEM("SYSTEM"),
    BASE("BASE"),
}

/**
 * Единый нижний переключатель масштаба:
 * [ GALAXY | SYSTEM | BASE ].
 */
@Composable
fun BottomScaleNavBar(
    selected: MapScale,
    accent: Color,
    onSelect: (MapScale) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = MapScale.entries
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val fontScale = density.fontScale
    // При крупном системном шрифте сегменты переходят на micro без разрядки:
    // подписи остаются целыми, а полоса — компактной.
    val tabStyle = if (fontScale > 1.15f) {
        VisorType.micro.copy(letterSpacing = 0.4.sp)
    } else {
        VisorType.label
    }
    val segmentPadding = if (fontScale > 1.15f) 7.dp else 9.dp
    // Ширина считается по реально измеренному тексту (с учётом fontScale):
    // все три режима всегда видны целиком, без многоточий и растягивания.
    val stripWidth = remember(fontScale, density) {
        val widest = entries.maxOf { entry ->
            measurer.measure(entry.label.uppercase(Locale.US), tabStyle).size.width
        }
        with(density) { (widest.toDp() + segmentPadding * 2) * entries.size + 2.dp }
    }
    VisorTabStrip(
        tabs = entries.map { it.label to null },
        selectedIndex = entries.indexOf(selected).coerceAtLeast(0),
        accent = accent,
        onSelect = { idx -> onSelect(entries[idx]) },
        height = 24.dp,
        fillWidth = true,
        textStyle = tabStyle,
        segmentPadding = segmentPadding,
        modifier = modifier.width(stripWidth),
    )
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
            if (hidden) "▸ VISOR" else "▾ VISOR",
            style = VisorType.micro,
            color = if (hidden) accent else VisorColors.TextDim,
        )
    }
}
