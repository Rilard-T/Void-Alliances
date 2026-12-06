package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

enum class MapScale(val label: String) {
    GALAXY("GALAXY"),
    SYSTEM("SYSTEM"),
    BASE("BASE"),
}

/** Один уровень сжатия полосы `GALAXY | SYSTEM | BASE`. */
private data class ScaleNavTier(
    val style: TextStyle,
    val padding: Dp,
    val height: Dp,
)

/**
 * Единый нижний переключатель масштаба:
 * [ GALAXY | SYSTEM | BASE ].
 *
 * Ширина считается по измеренному тексту. Если свободного места меньше
 * измеренной полосы (очень узкий экран или крупный шрифт), включается
 * каскад более плотных тиров: сначала сжимаются отступы сегментов, затем
 * кегль. Подписи никогда не обрезаются многоточием.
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

    BoxWithConstraints(modifier) {
        val available = maxWidth
        val (tier, stripWidth) = remember(available, fontScale, density) {
            val base = if (fontScale > 1.15f) {
                ScaleNavTier(VisorType.micro.copy(letterSpacing = 0.4.sp), 7.dp, 24.dp)
            } else {
                ScaleNavTier(VisorType.label, 9.dp, 24.dp)
            }
            val tiers = listOf(
                base,
                ScaleNavTier(VisorType.micro.copy(letterSpacing = 0.2.sp), 6.dp, 24.dp),
                ScaleNavTier(VisorType.micro.copy(fontSize = 7.sp, letterSpacing = 0.sp), 4.dp, 22.dp),
                ScaleNavTier(VisorType.micro.copy(fontSize = 6.sp, letterSpacing = 0.sp), 3.dp, 20.dp),
                ScaleNavTier(VisorType.micro.copy(fontSize = 5.sp, letterSpacing = 0.sp), 2.dp, 18.dp),
            )
            fun widthOf(candidate: ScaleNavTier): Dp {
                val widest = entries.maxOf { entry ->
                    measurer.measure(entry.label.uppercase(Locale.US), candidate.style).size.width
                }
                return with(density) {
                    (widest.toDp() + candidate.padding * 2) * entries.size + 2.dp
                }
            }
            val fitting = tiers.firstOrNull { widthOf(it) <= available } ?: tiers.last()
            fitting to widthOf(fitting)
        }
        VisorTabStrip(
            tabs = entries.map { it.label to null },
            selectedIndex = entries.indexOf(selected).coerceAtLeast(0),
            accent = accent,
            onSelect = { idx -> onSelect(entries[idx]) },
            height = tier.height,
            fillWidth = true,
            textStyle = tier.style,
            segmentPadding = tier.padding,
            modifier = Modifier.width(minOf(stripWidth, available)),
        )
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
            if (hidden) "▸ VISOR" else "▾ VISOR",
            style = VisorType.micro,
            color = if (hidden) accent else VisorColors.TextDim,
        )
    }
}
