package com.voidalliances.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.LocalHudTuner
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.core.model.Faction
import java.util.Locale

@Composable
fun VisorModalHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    subtitle: String? = null,
    @DrawableRes hudIcon: Int? = null,
    leading: (@Composable () -> Unit)? = null,
    trailingExtra: (@Composable RowScope.() -> Unit)? = null,
) {
    val headerShape = remember { CutCornerShape(6.dp) }
    // [V44c] Заголовок и подпись модалки — из вкладки `ТЕКСТ` тюнера.
    // Панель `БАЗЫ` читает те же поля из `ActionDrawerPlanet.kt`.
    val tuner = LocalHudTuner.current
    val bgAlpha = (0.88f * tuner.panelBgAlpha).coerceIn(0f, 1f)
    val borderAlpha = tuner.panelBorderAlpha.coerceIn(0f, 1f)
    val titleScale = tuner.panelTitleTextScale.coerceIn(0.4f, 2.5f)
    val bodyScale = tuner.panelBodyTextScale.coerceIn(0.4f, 2.5f)
    // [V62b] Единая спокойная шапка гибридного HUD: тёмное стекло, стальная
    // кромка, белый полужирный заголовок, серо-циановая подпись и тонкий
    // разделитель. Яркая синяя рамка и неоновый маркер убраны.
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(headerShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            VisorColors.PanelGlassTop.copy(alpha = bgAlpha),
                            VisorColors.PanelGlassBottom.copy(alpha = bgAlpha),
                        ),
                    ),
                    headerShape,
                )
                .then(
                    if (borderAlpha > 0.001f) {
                        Modifier.border(1.dp, VisorColors.PanelBorder.copy(alpha = 0.85f * borderAlpha), headerShape)
                    } else {
                        Modifier
                    },
                )
                .padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hudIcon != null) {
                HudGlyph(icon = hudIcon, size = 15.dp, tint = HudColors.Accent)
            } else if (leading != null) {
                leading()
            }
            CompositionLocalProvider(LocalVisorModalBodyScale provides 1f) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    VisorText(
                        title,
                        style = VisorType.title.copy(
                            fontSize = 13.5.sp * titleScale,
                            lineHeight = 16.sp * titleScale,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        VisorText(
                            subtitle,
                            style = VisorType.micro.copy(
                                fontSize = 10.sp * bodyScale,
                                lineHeight = 12.sp * bodyScale,
                            ),
                            color = VisorColors.HudTextSoft,
                            maxLines = 2,
                        )
                    }
                }
            }
            if (trailingExtra != null) {
                trailingExtra()
            }
            CompositionLocalProvider(LocalVisorModalBodyScale provides 1f) {
                // [V62e-6b] Заметная кнопка закрытия: 32 dp, скошенный
                // стеклянный квадрат со светлым ✕ и чёткой рамкой.
                VisorPressSurface(
                    enabled = true,
                    shape = remember { CutCornerShape(5.dp) },
                    fill = VisorColors.ActionFillTop,
                    fillBottom = VisorColors.ActionFillBottom,
                    pressedFill = VisorColors.AccentSoftFill,
                    border = VisorColors.ActionBorder,
                    pressedBorder = VisorColors.AccentHighlight,
                    onClick = onClose,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    VisorText(
                        "✕",
                        style = VisorType.title.copy(fontSize = 13.sp, lineHeight = 14.sp, letterSpacing = 0.sp),
                        color = Color(0xFFEAF4FB),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(VisorColors.Divider),
        )
    }
}

@Composable
fun VisorBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    backgroundAlpha: Float = 0.16f,
    borderAlpha: Float = 0.55f,
) {
    val badgeShape = remember { CutCornerShape(3.dp) }
    Box(
        modifier = modifier
            .clip(badgeShape)
            .background(color.copy(alpha = backgroundAlpha), badgeShape)
            .border(1.dp, color.copy(alpha = borderAlpha), badgeShape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        VisorText(text, style = VisorType.micro, color = color)
    }
}

@Composable
fun VisorSegmentedBar(
    fraction: Float,
    fillColor: Color,
    modifier: Modifier = Modifier,
    segments: Int = 10,
    trackColor: Color = VisorColors.Hairline,
    height: Dp = 6.dp,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val filledCount = kotlin.math.ceil((clamped * segments).toDouble()).toInt().coerceIn(0, segments)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until segments) {
            val active = clamped > 0f && i < filledCount
            Box(
                Modifier
                    .weight(1f)
                    .height(height)
                    .background(
                        if (active) fillColor else trackColor,
                        RoundedCornerShape(1.dp),
                    ),
            )
        }
    }
}

fun Faction.shortTag(): String = when (this) {
    Faction.AEGIS -> "Эгида"
    Faction.XYLAR -> "Ксилар"
    Faction.VESPERA -> "Веспера"
    Faction.PIRATES -> "Пираты"
}

@Composable
fun VisorText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = VisorType.label,
    color: Color = VisorColors.TextPrimary,
    maxLines: Int = 1,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    val bodyScale = LocalVisorModalBodyScale.current
    val resolvedStyle = if (bodyScale != 1f) {
        style.copy(
            color = color,
            fontSize = if (style.fontSize.value.isFinite() && style.fontSize.value > 0f) {
                style.fontSize * bodyScale
            } else {
                style.fontSize
            },
            lineHeight = if (style.lineHeight.value.isFinite() && style.lineHeight.value > 0f) {
                style.lineHeight * bodyScale
            } else {
                style.lineHeight
            },
        )
    } else {
        style.copy(color = color)
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = resolvedStyle,
        maxLines = maxLines,
        softWrap = softWrap,
        overflow = overflow,
    )
}

@Composable
fun PlayerAvatar(
    faction: Faction,
    nickname: String,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier,
) {
    val initial = if (nickname.isNotEmpty()) nickname.first().uppercase() else "?"
    Box(
        modifier = modifier
            .size(size)
            .background(VisorColors.HudGlass, CircleShape)
            .border(1.dp, VisorColors.HudSteel.copy(alpha = 0.85f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        VisorText(initial, style = VisorType.micro, color = Color(0xFFEAF4FB))
    }
}

@Composable
fun SettingsGlyph(onClick: () -> Unit, size: Dp = 24.dp) {
    val currentOnClick by rememberUpdatedState(onClick)
    Box(
        Modifier
            .size(size)
            .pointerInput(Unit) { detectTapGestures { currentOnClick() } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val pad = size.toPx() * 0.24f
            drawLine(
                start = Offset(pad, pad),
                end = Offset(size.toPx() - pad, size.toPx() - pad),
                color = VisorColors.TextPrimary,
                strokeWidth = 1.2f,
            )
            drawLine(
                start = Offset(pad, size.toPx() - pad),
                end = Offset(size.toPx() - pad, pad),
                color = VisorColors.TextPrimary,
                strokeWidth = 1.2f,
            )
        }
    }
}



@Composable
fun VisorButton(
    label: String,
    accent: Color = VisorColors.AegisAccent,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Цвет текста в заблокированном состоянии: по умолчанию приглушённый. */
    disabledLabelColor: Color = VisorColors.TextSecondary,
) {
    val shape = remember { CutCornerShape(5.dp) }
    val danger = accent == VisorColors.Danger
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = if (danger) VisorColors.DangerGlassTop else VisorColors.ActionFillTop,
        fillBottom = if (danger) VisorColors.DangerGlassBottom else VisorColors.ActionFillBottom,
        pressedFill = VisorColors.AccentSoftFill,
        border = if (danger) VisorColors.DangerBorder.copy(alpha = 0.88f) else VisorColors.ActionBorder,
        pressedBorder = VisorColors.ActionBorderActive,
        borderWidth = if (danger) 1.2.dp else 1.dp,
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
        disabledAlpha = 0.55f,
        disabledFill = VisorColors.HudGlass.copy(alpha = 0.70f),
        disabledBorder = VisorColors.BorderSubtle,
    ) {
        VisorText(
            label.uppercase(Locale.US),
            style = VisorType.micro,
            color = if (enabled) VisorColors.ActionText else disabledLabelColor,
        )
    }
}

/**
 * Компактный стат корабля: векторная иконка + целое число.
 * Единая замена текстовым `HP / DMG / SPD` во всех панелях.
 */
@Composable
fun VisorStatReadout(
    icon: ImageVector,
    value: Double,
    color: Color = VisorColors.TextDim,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorIcon(imageVector = icon, tint = color, size = 10.dp)
        VisorText(formatWhole(value), style = VisorType.micro, color = color)
    }
}

/**
 * Компактная скошенная плашка координат (`GX / GY` или `XY`) для нижнего левого угла HUD.
 */
@Composable
fun VisorCoordsPill(
    prefix: String,
    coords: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val shape = remember { TacticalChamferShape(5.dp) }
    Row(
        modifier = modifier
            .clip(shape)
            .background(VisorColors.Panel.copy(alpha = 0.88f), shape)
            .border(1.dp, accent.copy(alpha = 0.42f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorText(prefix, style = VisorType.micro, color = accent)
        VisorText(coords, style = VisorType.micro, color = VisorColors.TextPrimary)
    }
}
