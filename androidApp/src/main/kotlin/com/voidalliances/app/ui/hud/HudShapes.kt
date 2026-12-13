package com.voidalliances.app.ui.hud

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * [V41a] Геометрия HUD V41: скосы 45° вместо `RoundedCornerShape`.
 *
 * Каждый размер задаётся в `dp` и режется строго по диагонали, поэтому панель
 * читается как «срез брони», а не как карточка с радиусом.
 */

/** Скошенный прямоугольник с независимым срезом на каждом углу. */
private class ChamferedShape(
    private val topLeft: Dp,
    private val topRight: Dp,
    private val bottomRight: Dp,
    private val bottomLeft: Dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val maxX = size.width / 2f
        val maxY = size.height / 2f
        val limit = maxX.coerceAtMost(maxY)
        with(density) {
            val tl = topLeft.toPx().coerceIn(0f, limit)
            val tr = topRight.toPx().coerceIn(0f, limit)
            val br = bottomRight.toPx().coerceIn(0f, limit)
            val bl = bottomLeft.toPx().coerceIn(0f, limit)
            val path = Path().apply {
                moveTo(tl, 0f)
                lineTo(size.width - tr, 0f)
                lineTo(size.width, tr)
                lineTo(size.width, size.height - br)
                lineTo(size.width - br, size.height)
                lineTo(bl, size.height)
                lineTo(0f, size.height - bl)
                lineTo(0f, tl)
                close()
            }
            return Outline.Generic(path)
        }
    }
}

/** Центральная плашка ресурсов: ровный верх и срезанные внутрь нижние углы. */
private class TrapezoidShape(private val cut: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        with(density) {
            val c = cut.toPx()
                .coerceAtMost(size.width / 2f)
                .coerceAtMost(size.height)
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width - c, size.height)
                lineTo(c, size.height)
                close()
            }
            return Outline.Generic(path)
        }
    }
}

/** Скошенная кнопка: верх сдвинут вправо, низ — влево (скос 45°). */
private class SlantedShape(private val slant: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        with(density) {
            val s = slant.toPx()
                .coerceAtMost(size.width / 2f)
                .coerceAtMost(size.height / 2f)
            val path = Path().apply {
                moveTo(s, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width - s, size.height)
                lineTo(0f, size.height)
                close()
            }
            return Outline.Generic(path)
        }
    }
}

/**
 * Плашка ресурсов верхнего бара: ровный верх, скошенные внутрь нижние углы
 * (`cut = 16 dp`).
 */
fun TopResourceTrapezoidShape(cut: Dp = 16.dp): Shape = TrapezoidShape(cut)

/** Базовый скошенный прямоугольник для панелей, профиля, `ОПЕРАЦИИ` и `ФЛОТ`. */
fun ChamferedPanelShape(
    topLeft: Dp = 10.dp,
    topRight: Dp = 10.dp,
    bottomRight: Dp = 10.dp,
    bottomLeft: Dp = 10.dp,
): Shape = ChamferedShape(topLeft, topRight, bottomRight, bottomLeft)

/** Скошенные кнопки верхнего правого блока и крылья нижнего дока. */
fun SlantedIconButtonShape(slant: Dp = 8.dp): Shape = SlantedShape(slant)

/** Вкладка верхнего бара: срезаны только верхние углы. */
fun HudV41TabShape(cut: Dp = 8.dp): Shape =
    CutCornerShape(topStart = cut, topEnd = cut, bottomEnd = 0.dp, bottomStart = 0.dp)

/** Скос панели по умолчанию: один на все панели, чтобы не плодить объекты. */
val HudChamferedPanel: Shape = ChamferedPanelShape()

/** Плашка ресурсов по умолчанию (`cut = 16 dp`). */
val HudResourceTrapezoid: Shape = TopResourceTrapezoidShape()

/** Скошенная кнопка-иконка по умолчанию (`slant = 8 dp`). */
val HudSlantedButton: Shape = SlantedIconButtonShape()
