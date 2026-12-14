package com.voidalliances.app.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Трапеция, сужающаяся книзу (панель ресурсов). */
val HudTabShape: Shape = GenericShape { size, _ ->
    val s = size.height * 0.35f
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - s, size.height)
    lineTo(s, size.height)
    close()
}

/** Вкладка нижней навигации: скошены только верхние углы. */
fun hudTopCutShape(cut: Dp): Shape =
    CutCornerShape(topStart = cut, topEnd = cut, bottomEnd = 0.dp, bottomStart = 0.dp)

/** Панель HUD: срезанные углы, тёмная градиентная заливка `#0B1422` → `#060B14`, тонкая рамка, мягкое свечение. */
fun Modifier.hudPanel(
    cut: Dp = 8.dp,
    glow: Boolean = true,
    active: Boolean = false,
    opaque: Boolean = false,
    shape: Shape = CutCornerShape(cut),
): Modifier {
    val edge = if (active) HudColors.Accent else HudColors.Border
    val topFill = if (opaque) HudColors.ModalTop else HudColors.PanelTop
    val bottomFill = if (opaque) HudColors.ModalBottom else HudColors.PanelBottom
    return this
        .drawBehind {
            if (glow) {
                val outline = shape.createOutline(size, layoutDirection, this)
                if (outline is Outline.Generic) {
                    val k = if (active) 1.8f else 0.9f
                    for (i in 1..3) {
                        drawPath(
                            outline.path,
                            HudColors.Accent.copy(alpha = 0.045f * k / i),
                            style = Stroke(width = (i * 3).dp.toPx()),
                        )
                    }
                }
            }
        }
        .clip(shape)
        .background(Brush.verticalGradient(listOf(topFill, bottomFill)))
        .border(
            1.dp,
            Brush.linearGradient(listOf(edge, HudColors.AccentDim.copy(alpha = 0.55f), edge)),
            shape,
        )
}
