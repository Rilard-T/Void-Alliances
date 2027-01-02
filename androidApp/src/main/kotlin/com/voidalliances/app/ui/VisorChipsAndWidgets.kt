package com.voidalliances.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import com.voidalliances.app.ui.hud.LocalHudTuner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * Селектор колонии/фильтра: `selected = true` — циановая подсветка,
 * акцентная рамка и полоса, `selected = false` — спокойный тёмный чип.
 */
@Composable
fun VisorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = VisorColors.AccentPrimary,
    leading: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    style: TextStyle = VisorType.micro,
    /** Контур чипа: по умолчанию скошенный срез 45° в стиле HUD v2.1. */
    shape: Shape = CutCornerShape(5.dp),
) {
    // [V62b] Спокойный утопленный чип: тёмная карточка `#0A1926` и стальная кромка.
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = if (selected) VisorColors.AccentSoftFill.copy(alpha = 0.94f) else VisorColors.HudCard.copy(alpha = 0.86f),
        pressedFill = VisorColors.AccentSoftFill.copy(alpha = 0.88f),
        border = if (selected) VisorColors.AccentHighlight.copy(alpha = 0.90f) else VisorColors.BorderStrong.copy(alpha = 0.60f),
        pressedBorder = accent,
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            VisorText(
                label.uppercase(Locale.US),
                style = style,
                color = when {
                    !enabled -> VisorColors.TextSecondary
                    selected -> VisorColors.TextPrimary
                    else -> VisorColors.TextSecondary
                },
            )
        }
    }
}

/**
 * [V62b] Селектор вкладок на PNG-фактуре `hud_tab_active` / `hud_tab_inactive`
 * — единый стиль скошенных табов шторки `БАЗЫ` для всех модальных окон.
 */
@Composable
fun VisorTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = VisorColors.AccentPrimary,
    leading: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
    style: TextStyle = VisorType.micro,
) {
    val shape = remember { CutCornerShape(5.dp) }
    // [V62e-6b] Активная вкладка: мягкий внутренний циановый градиент
    // #17435E -> #0E2B3E и яркая ледяная кромка #56D4EE; неактивная —
    // тёмный сланец и стальная рамка.
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = if (selected) VisorColors.TabActiveTop else VisorColors.HudCard.copy(alpha = 0.86f),
        fillBottom = if (selected) VisorColors.TabActiveBottom else null,
        pressedFill = VisorColors.AccentSoftFill.copy(alpha = 0.88f),
        border = if (selected) VisorColors.TabActiveBorder else VisorColors.BorderSubtle,
        pressedBorder = VisorColors.AccentHighlight,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            VisorText(
                label.uppercase(Locale.US),
                style = style,
                color = when {
                    !enabled -> VisorColors.TextSecondary
                    selected -> VisorColors.TextPrimary
                    else -> VisorColors.TextSecondary
                },
            )
        }
    }
}

/**
 * [V27-11] Мягкий край прокрутки: тонкий градиент в цвет панели поверх
 * верхней и нижней кромки списка. Карточки уезжают в фон, а не режутся
 * жёсткой линией контейнера. Жесты не перехватываются: рисует `drawWithContent`.
 */
fun Modifier.scrollEdgeFade(
    topColor: Color = VisorColors.Surface,
    bottomColor: Color = VisorColors.BgDeep,
    height: Dp = 14.dp,
): Modifier = drawWithContent {
    drawContent()
    val fade = height.toPx().coerceAtMost(size.height * 0.35f)
    if (fade <= 0f) return@drawWithContent
    // Верхняя кромка: цвет панели -> прозрачность.
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(topColor.copy(alpha = 0.92f), Color.Transparent),
            startY = 0f,
            endY = fade,
        ),
        size = Size(size.width, fade),
    )
    // Нижняя кромка: прозрачность -> цвет панели.
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, bottomColor.copy(alpha = 0.92f)),
            startY = size.height - fade,
            endY = size.height,
        ),
        topLeft = Offset(0f, size.height - fade),
        size = Size(size.width, fade),
    )
}

/**
 * Тёмный скошенный корпус карточки Visor HUD v2.2: `#0B1422`, контур `BorderSubtle`
 * и тонкая верхняя циановая акцентная линия с учётом `panelBgAlpha` / `panelBorderAlpha`.
 */
@Composable
fun VisorPanelShell(
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    containerAlpha: Float = 0.96f,
    contentPadding: PaddingValues = PaddingValues(8.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val tuner = LocalHudTuner.current
    val cardAlpha = (0.86f * containerAlpha.coerceIn(0f, 1f) * tuner.panelBgAlpha.coerceAtLeast(0.70f)).coerceIn(0f, 1f)
    val shape = remember { CutCornerShape(6.dp) }
    // [V62e-6b] Вложенная карточка: синее стекло #10293D -> #0B1D2C и
    // тонкая стальная рамка #2F5B78.
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        VisorColors.ActionFillTop.copy(alpha = cardAlpha),
                        VisorColors.ActionFillBottom.copy(alpha = cardAlpha),
                    ),
                ),
                shape,
            )
            .border(1.dp, VisorColors.PanelBorder.copy(alpha = 0.80f), shape),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

/** Углублённый блок под статы, ресурсы и счётчики на `hud_modal_card_bg`. */
@Composable
fun VisorStatWell(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 7.dp, vertical = 4.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val tuner = LocalHudTuner.current
    val cardAlpha = (0.84f * tuner.panelBgAlpha.coerceAtLeast(0.70f)).coerceIn(0f, 1f)
    val shape = remember { CutCornerShape(4.dp) }
    // [V62e-6b] Углублённый блок под статы: #0A1826 alpha ~0.84 и рамка #2F5B78.
    Box(
        modifier = modifier
            .clip(shape)
            .background(VisorColors.PanelGlassBottom.copy(alpha = cardAlpha), shape)
            .border(0.8.dp, VisorColors.PanelBorder.copy(alpha = 0.80f), shape),
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * [V63h] Видимая шкала прогресса без перерасчёта layout на каждом тике:
 * - заливка рисуется напрямую в `drawBehind` поверх дорожки;
 * - рост (`target >= current`) плавно доезжает через `Animatable` (`220 мс`, `LinearEasing`);
 * - резкий сброс назад (`target < current - 0.05f`, смена фазы или переиспользование слота)
 *   выполняет мгновенный `snapTo(target)`, чтобы полоса никогда не «отматывалась» назад;
 * - субпроцентный джиттер снапшота (`< 0.01f` назад) поглощается без дёрганья.
 */
@Composable
fun VisorProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = VisorColors.IceCyan,
    height: Dp = 5.dp,
) {
    val target = fraction.coerceIn(0f, 1f)
    val animatedFraction = remember { Animatable(target) }
    LaunchedEffect(target) {
        val current = animatedFraction.value
        when {
            target < current - 0.05f -> animatedFraction.snapTo(target)
            target > current -> animatedFraction.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 220, easing = LinearEasing),
            )
            current - target >= 0.01f -> animatedFraction.snapTo(target)
        }
    }
    val shape = remember { RoundedCornerShape(1.dp) }
    val trackColor = VisorColors.ProgressTrack
    val borderColor = VisorColors.PanelBorder.copy(alpha = 0.85f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .drawBehind {
                val radiusPx = 1.dp.toPx()
                val corner = CornerRadius(radiusPx, radiusPx)
                drawRoundRect(
                    color = trackColor,
                    cornerRadius = corner,
                )
                val fillW = size.width * animatedFraction.value.coerceIn(0f, 1f)
                if (fillW > 0.5f) {
                    drawRoundRect(
                        color = fillColor,
                        size = Size(width = fillW, height = size.height),
                        cornerRadius = corner,
                    )
                }
                val strokePx = 0.8.dp.toPx()
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                    size = Size(
                        width = (size.width - strokePx).coerceAtLeast(0f),
                        height = (size.height - strokePx).coerceAtLeast(0f),
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = strokePx),
                )
            },
    )
}

/**
 * Приводит длинный служебный текст к регистру предложения: убирает сплошной КАПС
 * у описаний и подсказок, сохраняя короткие заголовки, чипы и кнопки в верхнем регистре.
 */
fun sentenceCase(text: String): String {
    if (text.isBlank()) return text
    // Длинные слова из одних кириллических заглавных опускаем в нижний регистр;
    // короткие аббревиатуры (`ПВО`, `ШТАБ`), латиница (`Aegis`, `MTL`) и цифры
    // остаются как есть, чтобы не портить имена и коды ресурсов.
    val fixed = text.split(' ').joinToString(" ") { word ->
        val core = word.trim(',', '.', ':', ';', '!', '?', '«', '»', '(', ')', '—', '·', '"')
        val isLongCyrillicCaps = core.length > 3 && core.all { it in 'А'..'Я' || it == 'Ё' }
        if (isLongCyrillicCaps) word.lowercase() else word
    }
    return fixed.replaceFirstChar { if (it.isLowerCase()) it.uppercaseChar() else it }
}

/**
 * Капсула-тост ошибок и предупреждений: тёмная подложка, цветная рамка.
 * Заменяет сырой красный текст, висящий поверх космоса.
 */
@Composable
fun VisorToast(
    message: String,
    modifier: Modifier = Modifier,
    tone: Color = VisorColors.Danger,
    prefix: String = "ОШИБКА",
) {
    val shape = remember { RoundedCornerShape(4.dp) }
    val isError = tone == VisorColors.Danger
    val textColor = if (isError) tone else VisorColors.TextPrimary
    val displayText = if (prefix.isNotBlank()) "$prefix · $message" else message
    Row(
        modifier = modifier
            .clip(shape)
            .background(VisorColors.BgDeep.copy(alpha = 0.96f), shape)
            .border(1.dp, tone.copy(alpha = if (isError) 0.90f else 0.78f), shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(12.dp)
                .background(tone, RoundedCornerShape(1.dp)),
        )
        VisorText(
            displayText,
            style = VisorType.micro,
            color = textColor,
            maxLines = 3,
            modifier = Modifier.widthIn(max = 460.dp),
        )
    }
}


/**
 * Угловой «визорный» виджет быстрого входа в `ФЛОТ`: скошенная капсула,
 * векторный силуэт флагмана/носителя и подпись `ФЛОТ`.
 */
@Composable
fun VisorFleetWidget(
    onClick: () -> Unit,
    accent: Color = VisorColors.AccentPrimary,
    modifier: Modifier = Modifier,
    label: String = "ФЛОТ",
) {
    VisorCapsuleBox(
        onClick = onClick,
        accent = accent,
        chamfer = 6.dp,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = modifier.heightIn(min = 34.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(
                imageVector = VisorIcons.shipSilhouette(com.voidalliances.core.model.ShipClass.CARRIER),
                tint = accent,
                size = 18.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                VisorText(label, style = VisorType.label, color = VisorColors.AccentHighlight)
                VisorText("НОСИТЕЛЬ", style = VisorType.micro, color = VisorColors.TextSecondary)
            }
        }
    }
}
