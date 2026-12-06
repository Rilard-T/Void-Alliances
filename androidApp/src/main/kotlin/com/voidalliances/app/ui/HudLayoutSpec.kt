package com.voidalliances.app.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class HudHeightClass { COMPACT, MEDIUM, EXPANDED }
enum class HudWidthClass { NARROW, STANDARD, WIDE }

/**
 * Централизованные адаптивные метрики HUD для разных размеров окна
 * (телефоны в sensorLandscape, split-screen и планшеты).
 */
@Immutable
data class HudLayoutSpec(
    val widthClass: HudWidthClass,
    val heightClass: HudHeightClass,
    val showFullTelemetry: Boolean,
    val leftColumnMaxWidth: Dp,
    val rightColumnWidth: Dp,
    val drawerMaxWidthFraction: Float,
    val drawerTwoColumns: Boolean,
    val modalMaxWidth: Dp,
) {
    companion object {
        fun from(maxWidth: Dp, maxHeight: Dp): HudLayoutSpec {
            val widthClass = when {
                maxWidth < 600.dp -> HudWidthClass.NARROW
                maxWidth < 900.dp -> HudWidthClass.STANDARD
                else -> HudWidthClass.WIDE
            }
            val heightClass = when {
                maxHeight < 380.dp -> HudHeightClass.COMPACT
                maxHeight < 560.dp -> HudHeightClass.MEDIUM
                else -> HudHeightClass.EXPANDED
            }
            return HudLayoutSpec(
                widthClass = widthClass,
                heightClass = heightClass,
                showFullTelemetry = maxWidth >= 560.dp,
                leftColumnMaxWidth = when (widthClass) {
                    HudWidthClass.NARROW -> (maxWidth * 0.44f).coerceAtLeast(168.dp)
                    HudWidthClass.STANDARD -> 260.dp
                    HudWidthClass.WIDE -> 320.dp
                },
                rightColumnWidth = when (widthClass) {
                    HudWidthClass.NARROW -> 180.dp
                    HudWidthClass.STANDARD -> 188.dp
                    HudWidthClass.WIDE -> 196.dp
                },
                drawerMaxWidthFraction = when (widthClass) {
                    HudWidthClass.NARROW -> 0.92f
                    HudWidthClass.STANDARD -> 0.66f
                    HudWidthClass.WIDE -> 0.48f
                },
                drawerTwoColumns = maxWidth >= 600.dp,
                modalMaxWidth = if (widthClass == HudWidthClass.WIDE) 640.dp else 560.dp,
            )
        }
    }
}
