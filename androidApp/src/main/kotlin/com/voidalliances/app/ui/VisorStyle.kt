package com.voidalliances.app.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.app.ui.hud.LocalHudTuner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.core.model.Faction
import java.util.Locale
import kotlin.math.roundToLong

/** [V47] Добыча в час для окна профиля `ECHO` — формат как в окне `ИМПЕРИЯ`. */
internal fun formatEchoRatePerHour(perSecond: Double): String {
    val perHour = perSecond * com.voidalliances.core.economy.Economy.SECONDS_PER_HOUR
    return when {
        perHour >= 10_000.0 -> String.format(Locale.US, "%.1fK", perHour / 1000.0)
        perHour >= 1_000.0 -> String.format(Locale.US, "%.2fK", perHour / 1000.0)
        perHour >= 100.0 -> String.format(Locale.US, "%.0f", perHour)
        perHour >= 10.0 -> String.format(Locale.US, "%.1f", perHour)
        else -> String.format(Locale.US, "%.2f", perHour)
    }
}

object VisorColors {
    // Figma Starlight HUD core tokens
    val BgDeep = Color(0xFF060B14)
    val Scrim = Color(0xFF040810)

    /** [V54] Плотная подложка поверх всего HUD под любым модальным окном. */
    val HudModalScrim = Color(0xFF040A12).copy(alpha = 0.88f)
    // [V62e-5a] Палитра тёмного графитово-синего стекла по концепту БАЗЫ.
    val Surface = Color(0xFF0D1B28)
    val SurfaceElevated = Color(0xFF122334)
    val BorderSubtle = Color(0xFF264359)
    val BorderStrong = Color(0xFF2E526B)
    val Divider = Color(0xFF1E3548)
    val BorderActive = Color(0xFF67D8EE)
    val AccentPrimary = Color(0xFF52C7E0)
    val AccentHighlight = Color(0xFF67D8EE)
    val AccentSoftFill = Color(0xFF163B50)
    val TextPrimary = Color(0xFFEAF2F8)
    val TextSecondary = Color(0xFF89A3B8)
    // [V62e-6b] Стекло панелей и кнопок по концептам БАЗЫ / СИСТЕМЫ.
    val PanelGlassTop = Color(0xFF0C1E30)
    val PanelGlassBottom = Color(0xFF071320)
    val PanelBorder = Color(0xFF2F5B78)
    val TabActiveTop = Color(0xFF17435E)
    val TabActiveBottom = Color(0xFF0E2B3E)
    val TabActiveBorder = Color(0xFF56D4EE)
    val IceCyan = Color(0xFF56D4EE)
    val ProgressTrack = Color(0xFF132A3C)
    val ActionFillTop = Color(0xFF10293D)
    val ActionFillBottom = Color(0xFF0B1D2C)
    val ActionBorder = Color(0xFF4393B3)
    val ActionBorderActive = Color(0xFF52C7E0)
    val ActionText = Color(0xFFE8F6FC)
    val DangerGlassTop = Color(0xFF38131B)
    val DangerGlassBottom = Color(0xFF250B11)
    val DangerBorder = Color(0xFFEF4444)
    val DangerText = Color(0xFFFFD4D4)
    val Warning = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)
    val RivalAccent = Color(0xFF818CF8)

    // Legacy aliases mapped to the unified Starlight palette
    val Void = BgDeep
    val Panel = Surface
    val Hairline = Divider
    val TextDim = TextSecondary

    val AegisAccent = AccentPrimary
    val AegisSecondary = TextSecondary
    val XylarAccent = RivalAccent
    val XylarSecondary = TextPrimary
    val VesperaAccent = AccentHighlight
    val VesperaSecondary = Warning

    // Семантические цвета ресурсов и угроз.
    val Metal = Color(0xFFCBD5E1)
    val Gas = Color(0xFF34D399)
    val Crystals = Color(0xFFA78BFA)
    val VoidCores = Color(0xFFFBBF24)
    val PirateRaid = Danger

    val ProgressAttack = Danger
    val ProgressDefender = Warning
    val MilitaryBadge = Color(0xFFF87171)
    val ButtonDisabled = Color(0x800F1C2E)

    // [V62d-1] Глубокий тёмно-циановый визор: полупрозрачное стекло и
    // холодно-циановая 1dp-окантовка без грязных оттенков.
    val HudGlass = Color(0xFF09131E)
    val HudCard = Color(0xFF0F1D2B)
    val HudCardDeep = Color(0xFF122334)
    val HudSteel = Color(0xFF2E526B)
    val HudGlassDeep = Color(0xFF0D1B28)
    val HudTextSoft = Color(0xFF89A3B8)
    val HudAmber = Color(0xFFF5C451)
}

@Suppress("DEPRECATION")
private val starlightPlatformStyle = PlatformTextStyle(includeFontPadding = true)

object VisorType {
    // [V62e-6b] Чистый SansSerif вместо моноширинного «терминального» шрифта:
    // капс-заголовки с аккуратной разрядкой 0.3–0.6 sp, описания без разрядки,
    // табличные цифры `tnum` для ресурсов, таймеров, добычи/ч и цен.
    val telemetry = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 9.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum",
        platformStyle = starlightPlatformStyle,
    )
    val micro = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 8.sp,
        lineHeight = 10.sp,
        letterSpacing = 0.5.sp,
        fontFeatureSettings = "tnum",
        platformStyle = starlightPlatformStyle,
    )
    val label = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 8.5.sp,
        lineHeight = 11.sp,
        letterSpacing = 0.5.sp,
        fontFeatureSettings = "tnum",
        platformStyle = starlightPlatformStyle,
    )
    val title = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
        platformStyle = starlightPlatformStyle,
    )
    val body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 9.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
        platformStyle = starlightPlatformStyle,
    )
}

data class FactionPalette(
    val title: String,
    val accent: Color,
    val secondary: Color,
    val panelBg: Color = VisorColors.Surface,
    val hairline: Color = VisorColors.BorderSubtle,
)

val StarlightVisorPalette = FactionPalette(
    title = "Starlight HUD",
    accent = VisorColors.AccentPrimary,
    secondary = VisorColors.TextSecondary,
    panelBg = VisorColors.Surface,
    hairline = VisorColors.BorderSubtle,
)

fun Faction.visorPalette(): FactionPalette = when (this) {
    Faction.AEGIS -> StarlightVisorPalette.copy(title = displayNameRu)
    Faction.XYLAR -> StarlightVisorPalette.copy(title = displayNameRu)
    Faction.VESPERA -> StarlightVisorPalette.copy(title = displayNameRu)
    Faction.PIRATES -> FactionPalette(
        title = displayNameRu,
        accent = VisorColors.Danger,
        secondary = VisorColors.Warning,
        panelBg = VisorColors.Surface,
        hairline = VisorColors.BorderSubtle,
    )
}

/**
 * Режим цветовой темы интерфейса: по умолчанию повторяет палитру выбранного вида,
 * либо принудительно использует палитру любого из трёх видов.
 */
enum class UiThemeMode(val label: String) {
    BY_SPECIES("ПО ВИДУ"),
    AEGIS("AEGIS"),
    VESPERA("VESPERA"),
    XYLAR("XYLAR"),
    ;

    fun resolveFaction(playerFaction: Faction): Faction = when (this) {
        BY_SPECIES -> playerFaction
        AEGIS -> Faction.AEGIS
        VESPERA -> Faction.VESPERA
        XYLAR -> Faction.XYLAR
    }

    companion object {
        fun fromKey(raw: String?): UiThemeMode =
            entries.firstOrNull { it.name == raw } ?: BY_SPECIES
    }
}

val LocalVisorPalette = compositionLocalOf { StarlightVisorPalette }

/**
 * Масштаб основного текста внутри модальных окон и шторок из `HudTunerConfig.panelBodyTextScale`.
 * По умолчанию `1f`, чтобы не влиять на верхний HUD, нижний док и 3D-подписи.
 */
val LocalVisorModalBodyScale = compositionLocalOf { 1f }

/** Признак вложенного `VisorModalBackdrop`, чтобы не удваивать сдвиг и масштаб тюнера. */
internal val LocalInsideModalBackdrop = compositionLocalOf { false }

/** Признак компактного диалога внутри `VisorModalBackdrop`. */
internal val LocalVisorModalCompact = compositionLocalOf { false }

/** [V63c] Полноэкранная доля ширины основных меню (`~0.96f` по умолчанию). */
@Composable
fun visorModalWidthFraction(): Float {
    val configured = LocalHudTuner.current.modalWidthFraction
    return if (configured == HudTunerConfig.DEFAULT.modalWidthFraction) {
        0.96f
    } else {
        configured.coerceIn(0.40f, 0.98f)
    }
}

/** [V63c] Полноэкранная доля высоты основных меню (`~0.94f`). */
fun visorModalHeightFraction(): Float = 0.94f

/** [V63a] Доля ширины компактных диалогов (`ВЫХОД`, `ПОКА ВАС НЕ БЫЛО`, подтверждения). */
fun visorCompactModalWidthFraction(): Float = 0.74f

fun formatAmount(value: Double): String {
    val rounded = value.roundToLong()
    val abs = kotlin.math.abs(rounded)
    return when {
        abs >= 10_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        abs >= 1_000_000L -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
        abs >= 100_000L -> String.format(Locale.US, "%.0fK", value / 1000.0)
        abs >= 10_000L -> String.format(Locale.US, "%.1fK", value / 1000.0)
        abs >= 1_000L -> {
            val sign = if (rounded < 0L) "-" else ""
            String.format(Locale.US, "%s%d\u00A0%03d", sign, abs / 1_000L, abs % 1_000L)
        }
        else -> rounded.toString()
    }
}

/** [V62e-6b] Компактные тысячи для цен и выработки: 6.9K, 1.1K, 12K, 1.2M. */
fun formatCompactAmount(value: Double): String {
    val rounded = value.roundToLong()
    return when {
        rounded >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        rounded >= 10_000 -> String.format(Locale.US, "%.0fK", value / 1000.0)
        rounded >= 1_000 -> String.format(Locale.US, "%.1fK", value / 1000.0)
        else -> rounded.toString()
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "ГОТОВО"
    val totalSec = ms / 1000L
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return when {
        h > 0 -> String.format(Locale.US, "%dч %02dм", h, m)
        m > 0 -> String.format(Locale.US, "%02d:%02d", m, s)
        else -> String.format(Locale.US, "00:%02d", s)
    }
}

/**
 * [V64a-01] Локальное время завершения операции по текущему часовому поясу.
 * Возвращает пустую строку при `remainingMs <= 0L`.
 */
fun formatCompletionClock(remainingMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (remainingMs <= 0L) return ""
    val nowCal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
    val targetCal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs + remainingMs }
    val hh = targetCal.get(java.util.Calendar.HOUR_OF_DAY)
    val mm = targetCal.get(java.util.Calendar.MINUTE)
    val sameYear = nowCal.get(java.util.Calendar.YEAR) == targetCal.get(java.util.Calendar.YEAR)
    val nowDay = nowCal.get(java.util.Calendar.DAY_OF_YEAR)
    val targetDay = targetCal.get(java.util.Calendar.DAY_OF_YEAR)
    val nextDayCal = (nowCal.clone() as java.util.Calendar).apply {
        add(java.util.Calendar.DAY_OF_YEAR, 1)
    }
    val isTomorrow = nextDayCal.get(java.util.Calendar.YEAR) == targetCal.get(java.util.Calendar.YEAR) &&
        nextDayCal.get(java.util.Calendar.DAY_OF_YEAR) == targetDay
    return when {
        sameYear && nowDay == targetDay -> String.format(Locale.US, "Готово в %02d:%02d", hh, mm)
        isTomorrow -> String.format(Locale.US, "Завтра в %02d:%02d", hh, mm)
        else -> {
            val dd = targetCal.get(java.util.Calendar.DAY_OF_MONTH)
            val mo = targetCal.get(java.util.Calendar.MONTH) + 1
            String.format(Locale.US, "%02d.%02d в %02d:%02d", dd, mo, hh, mm)
        }
    }
}

/** Целое значение ресурса без дробей для статов и сводок. */
fun formatWhole(value: Double): String = value.roundToLong().toString()

/**
 * Единая подпись кнопок ускорения и ФОРСАЖ по динамической цене в VC.
 * [V65h-2] Бесплатное дожимание (`cost == 0`) везде читается как «БЕСПЛАТНО»,
 * без разнобоя «УСКОРИТЬ» / «ЗАВЕРШИТЬ».
 */
fun formatSpeedupLabel(
    cost: Long,
    isMission: Boolean = false,
    compact: Boolean = false,
): String = when {
    cost <= 0L -> "БЕСПЛАТНО"
    isMission -> "ФОРСАЖ · $cost VC"
    compact -> "УСКОР. · $cost VC"
    else -> "УСКОРИТЬ · $cost VC"
}

/**
 * [V65h-2] Подпись кнопки орбитальной процедуры/миссии по её реальному действию
 * (`collectMission` досрочно завершает процедуру и выдаёт результат):
 * - таймер завершён (`remainingMs <= 0`): «ЗАБРАТЬ ОТЧЁТ» / «К РЕЗУЛЬТАТУ»;
 * - бесплатно (`cost == 0`): «БЕСПЛАТНО»;
 * - иначе: «УСКОРИТЬ (N VC)».
 */
fun formatMissionCompleteLabel(
    missionType: com.voidalliances.core.model.MissionType,
    remainingMs: Long,
    cost: Long,
): String = when {
    remainingMs <= 0L ->
        if (missionType == com.voidalliances.core.model.MissionType.SPY) "ЗАБРАТЬ ОТЧЁТ"
        else "К РЕЗУЛЬТАТУ"
    cost <= 0L -> "БЕСПЛАТНО"
    else -> "УСКОРИТЬ ($cost VC)"
}

/**
 * Аккуратное сокращение подписи для кнопок и чипов HUD.
 *
 * Сначала отдаём целое первое слово (или всю подпись, если она помещается),
 * и только потом режем по границе слова с многоточием. Так в интерфейсе нет
 * тупых обрывов вида «АЛЬФА ЦЕН» — либо «АЛЬФА», либо «АЛЬФА ЦЕН…».
 */
fun shortLabel(text: String, maxChars: Int = 12): String {
    val trimmed = text.trim()
    if (trimmed.length <= maxChars) return trimmed
    val firstWord = trimmed.substringBefore(' ').trim()
    if (firstWord.length in 1..maxChars) return firstWord
    val cut = trimmed.take((maxChars - 1).coerceAtLeast(2)).trimEnd()
    val boundary = cut.lastIndexOf(' ')
    return (if (boundary > 0) cut.substring(0, boundary) else cut) + "…"
}

fun rankFor(hq: Int): String = when {
    hq <= 1 -> "Кадет"
    hq <= 3 -> "Лейтенант"
    hq <= 5 -> "Капитан"
    hq <= 8 -> "Командор"
    else -> "Адмирал"
}

/** Склонение русских существительных по числу (`1 колония`, `2 колонии`, `5 колоний`). */
fun ruPlural(count: Int, one: String, few: String, many: String): String {
    val abs = kotlin.math.abs(count)
    val mod100 = abs % 100
    val mod10 = abs % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

fun Faction.visorAccent(): Color = visorPalette().accent

fun Faction.visorSecondary(): Color = visorPalette().secondary

/**
 * Тактическая форма со скошенными под 45° углами (верхний левый и нижний правый).
 * Переводит [chamferSize] в пиксели через `Density`, чтобы контур `VisorPanel`
 * и обрезка совпадали пиксел-в-пиксель и не срезали шапки скролла.
 */
fun TacticalChamferShape(chamferSize: Dp = 8.dp): Shape = object : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val c = with(density) { chamferSize.toPx() }.coerceAtMost(minOf(size.width, size.height) * 0.25f)
        val path = Path().apply {
            moveTo(c, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - c)
            lineTo(size.width - c, size.height)
            lineTo(0f, size.height)
            lineTo(0f, c)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * Единая «визорная» капсула HUD: скосы под 45° со всех четырёх углов.
 * Используется плавающими капсулами верхнего/нижнего HUD и иконками-кнопками,
 * чтобы у всего интерфейса была одна геометрия.
 */
fun VisorCapsuleShape(chamfer: Dp = 7.dp): Shape = object : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val c = with(density) { chamfer.toPx() }
            .coerceAtMost(minOf(size.width, size.height) * 0.42f)
        val path = Path().apply {
            moveTo(c, 0f)
            lineTo(size.width - c, 0f)
            lineTo(size.width, c)
            lineTo(size.width, size.height - c)
            lineTo(size.width - c, size.height)
            lineTo(c, size.height)
            lineTo(0f, size.height - c)
            lineTo(0f, c)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * Трапециевидная капсула визора: верхняя кромка уже нижней.
 * Скошены все углы, но верхние — глубже (`topCut`), нижние — мягче (`bottomCut`).
 */
fun VisorTrapezoidShape(topCut: Dp = 10.dp, bottomCut: Dp = 4.dp): Shape = object : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val t = with(density) { topCut.toPx() }.coerceAtMost(minOf(size.width, size.height) * 0.42f)
        val b = with(density) { bottomCut.toPx() }.coerceAtMost(minOf(size.width, size.height) * 0.42f)
        val path = Path().apply {
            moveTo(t, 0f)
            lineTo(size.width - t, 0f)
            lineTo(size.width, b)
            lineTo(size.width, size.height - b)
            lineTo(size.width - b, size.height)
            lineTo(b, size.height)
            lineTo(0f, size.height - b)
            lineTo(0f, b)
            close()
        }
        return Outline.Generic(path)
    }
}
