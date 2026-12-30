package com.voidalliances.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.render.PlanetLightSettings
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Базовый интерактивный слой дизайн-системы Starlight.
 *
 * Каждый кликабельный примитив HUD (кнопка, чип, вкладка) собирается здесь,
 * чтобы живой отклик на нажатие был одинаковым по всему приложению:
 * сжатие до `0.96f`, кратковременная акцентная подсветка рамки/фона,
 * `ripple` строго по контуру (`clip(shape)`), лёгкий haptic-отклик и
 * явное приглушённое состояние `enabled = false` без анимации и вибрации.
 */
@Composable
internal fun VisorPressSurface(
    enabled: Boolean,
    shape: Shape,
    fill: Color,
    pressedFill: Color,
    border: Color,
    pressedBorder: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** [V62e-6b] Нижний цвет вертикального градиента заливки (`null` — плоский `fill`). */
    fillBottom: Color? = null,
    /** [V62e-6b] Толщина рамки (для контрастной красной кнопки 1.2 dp). */
    borderWidth: Dp = 1.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    contentAlignment: Alignment = Alignment.Center,
    disabledAlpha: Float = 0.45f,
    disabledFill: Color? = null,
    disabledBorder: Color = VisorColors.BorderSubtle.copy(alpha = 0.85f),
    /** [V62b] PNG-подложка `hud_btn_action_*` для единого стиля кнопок HUD. */
    @DrawableRes backdrop: Int? = null,
    backdropAlpha: Float = 1f,
    content: @Composable () -> Unit,
) {
    // Всегда держим актуальную лямбду: иначе при неизменном `enabled` вызывается
    // устаревшее замыкание (ломало `-`/`+` в ActionDrawer и залипание скорости).
    val currentOnClick by rememberUpdatedState(onClick)
    // [V62c] PNG-подложка рисуется 9-slice без растяжения фасок и свечения.
    val backdropInsets = backdrop?.let { nineSliceInsetsFor(it) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val active = enabled && pressed
    val scale by animateFloatAsState(
        targetValue = if (active) 0.985f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "visorPressScale",
    )
    LaunchedEffect(pressed, enabled) {
        if (pressed && enabled && PlanetLightSettings.vibrationEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val activeBorder = when {
        !enabled -> disabledBorder
        pressed -> pressedBorder
        else -> border
    }
    Box(
        modifier = modifier
            // [V62d] Комфортная минимальная тап-зона кнопок на смартфоне.
            .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else disabledAlpha)
            .then(if (backdrop == null) Modifier.clip(shape) else Modifier)
            .then(
                if (enabled && !active && fillBottom != null) {
                    Modifier.background(Brush.verticalGradient(listOf(fill, fillBottom)), shape)
                } else {
                    Modifier.background(
                        when {
                            !enabled && disabledFill != null -> disabledFill
                            active -> pressedFill
                            else -> fill
                        },
                        shape,
                    )
                },
            )
            .then(
                if (activeBorder == Color.Transparent) {
                    Modifier
                } else {
                    Modifier.border(borderWidth, activeBorder, shape)
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = if (enabled) LocalIndication.current else null,
                enabled = enabled,
                onClick = {
                    TacticalAudioEngine.play(TacticalSound.UI_TAP)
                    currentOnClick()
                },
            ),
        contentAlignment = contentAlignment,
    ) {
        if (backdrop != null && backdropInsets != null) {
            NineSliceImage(
                resId = backdrop,
                modifier = Modifier.matchParentSize(),
                insetLeftPx = backdropInsets.leftPx,
                insetTopPx = backdropInsets.topPx,
                insetRightPx = backdropInsets.rightPx,
                insetBottomPx = backdropInsets.bottomPx,
                alpha = backdropAlpha.coerceIn(0f, 1f),
            )
        }
        Box(
            modifier = Modifier.padding(contentPadding),
            contentAlignment = contentAlignment,
        ) {
            content()
        }
    }
}

/**
 * [UX-01] Публичный pressable-корпус HUD: произвольное содержимое (строка
 * списка, компактная иконочная кнопка) с общим откликом нажатия — сжатием
 * `0.96f`, акцентной вспышкой рамки и haptic-откликом.
 */
@Composable
fun VisorPressableBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
    contentAlignment: Alignment = Alignment.CenterStart,
    /** Контур отклика: по умолчанию скошенный срез 45° в стиле HUD v2.1. */
    shape: Shape = CutCornerShape(5.dp),
    fill: Color = VisorColors.HudCard.copy(alpha = 0.86f),
    border: Color = VisorColors.PanelBorder.copy(alpha = 0.75f),
    content: @Composable () -> Unit,
) {
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = fill,
        pressedFill = VisorColors.AccentSoftFill.copy(alpha = 0.88f),
        border = border,
        pressedBorder = VisorColors.AccentHighlight,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        contentAlignment = contentAlignment,
        content = content,
    )
}


/**
 * Компактная квадратная иконка-кнопка (`36–40.dp` зона тапа): карандаш
 * переименования, стрелка аккордеона, иконки нижней навигации.
 * Нажатие даёт тот же отклик, что и остальные примитивы HUD.
 */
@Composable
fun VisorIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    enabled: Boolean = true,
    size: Dp = 28.dp,
) {
    VisorPressSurface(
        enabled = enabled,
        shape = remember { CutCornerShape(5.dp) },
        fill = VisorColors.BgDeep,
        pressedFill = VisorColors.AccentSoftFill,
        border = VisorColors.BorderSubtle,
        pressedBorder = accent,
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.size(size),
    ) {
        VisorIcon(
            imageVector = icon,
            tint = if (enabled) accent else VisorColors.TextSecondary,
            size = 15.dp,
            contentDescription = contentDescription,
        )
    }
}

/**
 * Квадратная иконка-кнопка раздела HUD с числовым/символьным бейджем
 * (непрочитанные события, входящие заявки, доступные контракты и технологии).
 *
 * Бейдж — маленькая капсула в правом верхнем углу: не расширяет кнопку и не
 * ломает `SubcomposeLayout` верхнего бара на `800×360` при `fontScale = 1.3f`.
 */
@Composable
fun VisorBadgeIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    enabled: Boolean = true,
    size: Dp = 26.dp,
    badge: String? = null,
    badgeColor: Color = accent,
    /** Скос иконки: единая скошенная геометрия визора. */
    shape: Shape = CutCornerShape(4.dp),
    containerAlpha: Float = 0.88f,
) {
    Box(modifier = modifier.size(size)) {
        VisorPressSurface(
            enabled = enabled,
            shape = shape,
            fill = VisorColors.Surface.copy(alpha = containerAlpha.coerceIn(0f, 1f)),
            pressedFill = VisorColors.AccentSoftFill,
            border = VisorColors.BorderSubtle,
            pressedBorder = accent,
            onClick = onClick,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            VisorIcon(
                imageVector = icon,
                tint = if (enabled) accent else VisorColors.TextSecondary,
                size = 15.dp,
                contentDescription = contentDescription,
            )
        }
        if (!badge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .height(9.dp)
                    .background(badgeColor, RoundedCornerShape(3.dp))
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                VisorText(
                    badge,
                    style = VisorType.micro.copy(fontSize = 7.sp, letterSpacing = 0.sp),
                    color = VisorColors.BgDeep,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Акцентная CTA-кнопка панели: заливка `AccentPrimary`, контрастная тёмная подпись. */
@Composable
fun VisorPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = VisorColors.AccentPrimary,
    leading: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
    style: TextStyle = VisorType.micro,
    /** Переопределение цвета подписи: тёмный текст на светлой заливке обязателен. */
    labelColor: Color? = null,
) {
    val shape = remember { CutCornerShape(5.dp) }
    // [V62e-5a] Основное действие: тёмное стекло #102434/#132C40, чёткая
    // ледяная рамка #52C7E0 и светлый текст #E6F4FA, скошенные углы 5 dp.
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = VisorColors.ActionFillTop,
        fillBottom = VisorColors.ActionFillBottom,
        pressedFill = VisorColors.AccentSoftFill,
        border = if (enabled) VisorColors.ActionBorderActive.copy(alpha = 0.85f) else VisorColors.BorderSubtle,
        pressedBorder = VisorColors.AccentHighlight,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        disabledAlpha = 0.55f,
        disabledFill = VisorColors.HudGlass.copy(alpha = 0.70f),
        disabledBorder = VisorColors.BorderSubtle,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            VisorText(
                label.uppercase(Locale.US),
                style = style,
                color = labelColor ?: if (enabled) VisorColors.ActionText else VisorColors.TextSecondary,
            )
        }
    }
}

/**
 * [V43] Основное действие в стиле Visor: тёмное стекло с циановой рамкой и
 * светлым текстом. Заменяет сплошную яркую заливку с чёрным текстом в
 * модалках `КОНТРАКТЫ` и `БОЙ`.
 */
@Composable
fun VisorGlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = VisorColors.AccentPrimary,
    leading: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
    style: TextStyle = VisorType.micro,
) {
    val shape = remember { CutCornerShape(5.dp) }
    val amber = label.contains("VC", ignoreCase = true)
    // [V62e-5a] Кнопка действия: тёмное стекло #102434, рамка #3B7B96.
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = VisorColors.ActionFillTop,
        fillBottom = VisorColors.ActionFillBottom,
        pressedFill = VisorColors.AccentSoftFill,
        border = if (enabled) VisorColors.ActionBorder else VisorColors.BorderSubtle,
        pressedBorder = VisorColors.ActionBorderActive,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        disabledAlpha = 0.55f,
        disabledFill = VisorColors.HudGlass.copy(alpha = 0.70f),
        disabledBorder = VisorColors.BorderSubtle,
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
                    amber -> VisorColors.HudAmber
                    else -> VisorColors.ActionText
                },
            )
        }
    }
}

/** Второстепенное действие: 9-slice `hud_modal_btn_secondary` и читаемый текст. */
@Composable
fun VisorSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = VisorColors.AccentPrimary,
    leading: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
    style: TextStyle = VisorType.micro,
    labelColor: Color? = null,
    borderColor: Color = Color.Transparent,
) {
    val shape = remember { CutCornerShape(5.dp) }
    val amber = label.contains("VC", ignoreCase = true)
    // [V62e-5a] Второстепенное действие: тёмный сланец #0F1D2B, стальная рамка.
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = VisorColors.HudCard.copy(alpha = 0.88f),
        pressedFill = VisorColors.AccentSoftFill.copy(alpha = 0.88f),
        border = if (borderColor == Color.Transparent) VisorColors.BorderSubtle else borderColor,
        pressedBorder = VisorColors.ActionBorderActive,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        disabledAlpha = 0.55f,
        disabledFill = VisorColors.HudGlass.copy(alpha = 0.70f),
        disabledBorder = VisorColors.BorderSubtle,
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
                    labelColor != null -> labelColor
                    amber -> VisorColors.HudAmber
                    else -> VisorColors.ActionText
                },
            )
        }
    }
}

/** Деструктивное действие: спокойная `hud_modal_btn_secondary` со сдержанным красным тоном. */
@Composable
fun VisorDangerButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
    style: TextStyle = VisorType.micro,
) {
    val shape = remember { CutCornerShape(5.dp) }
    // [V62e-6b] Деструктивное действие: тёмно-бордовое стекло #38131B -> #250B11,
    // контрастная красная рамка 1.2 dp #EF4444 (alpha 0.88) и текст #FFD4D4.
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = VisorColors.DangerGlassTop,
        fillBottom = VisorColors.DangerGlassBottom,
        pressedFill = VisorColors.Danger.copy(alpha = 0.28f),
        border = VisorColors.DangerBorder.copy(alpha = 0.88f),
        pressedBorder = VisorColors.DangerBorder,
        borderWidth = 1.2.dp,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        disabledAlpha = 0.55f,
        disabledFill = VisorColors.HudGlass.copy(alpha = 0.70f),
        disabledBorder = VisorColors.BorderSubtle,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            VisorText(
                label.uppercase(Locale.US),
                style = style,
                color = if (enabled) VisorColors.DangerText else VisorColors.TextSecondary,
            )
        }
    }
}
