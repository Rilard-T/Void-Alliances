package com.voidalliances.app.ui.hud

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * [V41a] Токены дизайн-системы HUD: подложки, контуры, свечение, текст и бейджи.
 *
 * Только значения: ни одного виджета и ни одной функции. Старый `HudColors`
 * остаётся нетронутым, поэтому LEGACY-HUD продолжает работать как раньше.
 */
object HudTokens {
    // --- Подложки: вертикальный градиент панелей -------------------------
    val PanelBgTop = Color(0xDF0E2133)
    val PanelBgBottom = Color(0xEB07111C)

    /** Тёмный слот внутри панели (ресурс, карточка, кнопка). */
    val SlotBg = Color(0xB80A1927)

    /** Активная вкладка: чуть светлее и синее обычной панели. */
    val ActiveTabBgTop = Color(0xCC164663)
    val ActiveTabBgBottom = Color(0xCC0D2B40)

    // --- Контуры и свет ---------------------------------------------------
    val BorderDefault = Color(0x882E5F7E)
    val BorderActive = Color(0xFF5CE1F0)

    /** Верхний блик панели: тонкая светлая линия по верхней грани. */
    val TopEdgeHighlight = Color(0x558AE8FF)

    /** Свечение активного режима и кнопок. */
    val CyanGlow = Color(0x4438BDF8)

    // --- Текст и бейджи ---------------------------------------------------
    val TextPrimary = Color(0xFFF0F8FF)
    val TextSecondary = Color(0xFF8FB3C9)
    val TextMuted = Color(0xFF5A7B91)
    val BadgeAmber = Color(0xFFF59E0B)
    val BadgeAlert = Color(0xFFEF4444)
}

/**
 * [V41a] Типографика HUD V41.
 *
 * Все числа, ресурсы и таймеры идут с `tnum`: цифры одинаковой ширины, поэтому
 * значения не «прыгают» при каждом тике. Заголовки и вкладки — капсом с
 * разрядкой `0.8–1.2 sp` и одной строкой.
 */
object HudType {
    private const val TABULAR = "tnum"

    // [V62e-6b] Чистый SansSerif во всём HUD: без моноширинного «терминала».
    // Капс-подписи с аккуратной разрядкой 0.4–0.6 sp, цифры с `tnum`.

    /** Крупное число ресурса на верхней плашке. */
    val ResourceValue = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.2.sp,
        color = HudTokens.TextPrimary,
        fontFeatureSettings = TABULAR,
    )

    /** [V41-fix] Компактное число ресурса: четыре слота помещаются в плашку. */
    val ResourceValueCompact = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.2.sp,
        color = HudTokens.TextPrimary,
        fontFeatureSettings = TABULAR,
    )

    /** Число в доке и счётчик операций. */
    val Numeric = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.4.sp,
        color = HudTokens.TextPrimary,
        fontFeatureSettings = TABULAR,
    )

    /** Подпись/иконная надпись кнопки верхнего бара. */
    val Heading = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 0.6.sp,
        color = HudTokens.TextPrimary,
    )

    /** Вкладка дока (`ГАЛАКТИКА` / `СИСТЕМА` / `БАЗА`). */
    val Tab = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        color = HudTokens.TextSecondary,
    )

    /** Контекстная подпись под именем командира. */
    val Caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.4.sp,
        color = HudTokens.TextSecondary,
    )

    /** Мелкие метки: сокращения ресурсов, счётчики. */
    val Micro = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 9.sp,
        letterSpacing = 0.5.sp,
        color = HudTokens.TextMuted,
        fontFeatureSettings = TABULAR,
    )
}
