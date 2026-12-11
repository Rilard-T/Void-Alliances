package com.voidalliances.app.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun cutPath(size: Size, c: Float) = Path().apply {
    moveTo(c, 0f); lineTo(size.width - c, 0f); lineTo(size.width, c)
    lineTo(size.width, size.height - c); lineTo(size.width - c, size.height)
    lineTo(c, size.height); lineTo(0f, size.height - c); lineTo(0f, c); close()
}

/** Панель в стиле HUD: скошенные углы, градиентная заливка, рамка и свечение. */
fun Modifier.hudPanel(
    cut: Dp = 12.dp,
    glow: Boolean = true,
    active: Boolean = false,
): Modifier {
    val shape = CutCornerShape(cut)
    val edge = if (active) HudColors.Accent else HudColors.AccentDim
    return this
        .drawBehind {
            if (glow) {
                val path = cutPath(size, cut.toPx())
                for (i in 1..4) {
                    drawPath(
                        path,
                        HudColors.Accent.copy(alpha = 0.10f / i),
                        style = Stroke(width = (i * 3).dp.toPx()),
                    )
                }
            }
        }
        .clip(shape)
        .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)))
        .border(
            1.dp,
            Brush.linearGradient(listOf(edge, HudColors.AccentDim.copy(alpha = 0.5f), edge)),
            shape,
        )
}
