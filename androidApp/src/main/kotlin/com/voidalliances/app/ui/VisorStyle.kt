package com.voidalliances.app.ui

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.app.ui.hud.LocalHudTuner
import com.voidalliances.app.ui.hud.TunerTarget
import com.voidalliances.app.ui.hud.tunerTarget
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.voidalliances.app.R
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.ui.hud.TapThrottle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.core.economy.ColonySummary
import com.voidalliances.core.economy.CommanderBonus
import com.voidalliances.core.economy.CommanderProfile
import com.voidalliances.core.model.CosmeticCatalog
import com.voidalliances.core.model.CosmeticCategory
import com.voidalliances.core.model.CosmeticItem
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.progression.CommanderMilestone
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

/** [V47] Добыча в час для окна профиля `ECHO` — формат как в окне `ИМПЕРИЯ`. */
private fun formatEchoRatePerHour(perSecond: Double): String {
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
private val LocalInsideModalBackdrop = compositionLocalOf { false }

/** Признак компактного диалога внутри `VisorModalBackdrop`. */
private val LocalVisorModalCompact = compositionLocalOf { false }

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
    return when {
        rounded >= 10_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        rounded >= 1_000_000 -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
        rounded >= 100_000 -> String.format(Locale.US, "%.0fK", value / 1000.0)
        rounded >= 10_000 -> String.format(Locale.US, "%.1fK", value / 1000.0)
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

/** Плотность подложки «визорных» капсул: `#0B1422` при ~85% альфы. */
const val VISOR_CAPSULE_ALPHA = 0.85f

/**
 * Плавающая полупрозрачная капсула со скосами 45°: тонкая циановая обводка,
 * мягкая верхняя акцентная линия и угловая подсветка. Жесты не перехватывает —
 * кликабельность добавляют вызывающие стороны ([VisorCapsuleBox]).
 */
@Composable
fun VisorCapsule(
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    containerAlpha: Float = VISOR_CAPSULE_ALPHA,
    shape: Shape = VisorCapsuleShape(7.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(VisorColors.Surface.copy(alpha = containerAlpha.coerceIn(0f, 1f)), shape)
            .border(1.dp, accent.copy(alpha = 0.42f), shape)
            .drawBehind {
                val stroke = 1.3.dp.toPx()
                val y = 0.7.dp.toPx()
                drawLine(
                    accent.copy(alpha = 0.75f),
                    Offset(7.dp.toPx(), y),
                    Offset(size.width * 0.42f, y),
                    stroke,
                )
                drawLine(
                    accent.copy(alpha = 0.45f),
                    Offset(size.width * 0.58f, y),
                    Offset(size.width - 7.dp.toPx(), y),
                    stroke,
                )
            }
            .padding(contentPadding),
        contentAlignment = contentAlignment,
    ) {
        content()
    }
}

/**
 * Кликабельная «визорная» капсула: тот же отклик, что у [VisorPressableBox]
 * (сжатие `0.96f`, haptic, контрастный `Disabled`), но со скосами 45° и
 * полупрозрачной подложкой плавающего HUD.
 */
@Composable
fun VisorCapsuleBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    enabled: Boolean = true,
    chamfer: Dp = 5.dp,
    containerAlpha: Float = VISOR_CAPSULE_ALPHA,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    val shape = remember(chamfer) { VisorCapsuleShape(chamfer) }
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = VisorColors.Surface.copy(alpha = containerAlpha.coerceIn(0f, 1f)),
        pressedFill = VisorColors.AccentSoftFill,
        border = accent.copy(alpha = 0.40f),
        pressedBorder = accent,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        contentAlignment = contentAlignment,
        disabledAlpha = 0.55f,
        disabledFill = VisorColors.Surface.copy(alpha = 0.70f),
        disabledBorder = VisorColors.TextSecondary.copy(alpha = 0.35f),
        content = content,
    )
}

/** [V62c] Пиксельные инсеты 9-slice PNG (в исходных пикселях файла). */
data class NineSliceInsets(
    val leftPx: Int,
    val topPx: Int,
    val rightPx: Int,
    val bottomPx: Int,
)

/**
 * [V62c] Реальные инсеты 9-slice по PNG из `res/drawable-nodpi/`.
 * Углы хранят фаски и свечение, тянутся только центральные участки.
 */
fun nineSliceInsetsFor(@DrawableRes resId: Int): NineSliceInsets = when (resId) {
    // hud_btn_action_glow.png (263×132, bbox 6..257 × 6..127): мягкое свечение
    // и скруглённая фаска выходят за 40 px от каждого края.
    R.drawable.hud_btn_action_glow -> NineSliceInsets(40, 40, 40, 40)
    // hud_btn_action_normal.png (233×101) и muted (232×101): фаска ~12 px.
    R.drawable.hud_btn_action_normal,
    R.drawable.hud_btn_action_muted -> NineSliceInsets(16, 16, 16, 16)
    // Вкладки: hud_tab_active (222×94), hud_tab_inactive (191×64).
    R.drawable.hud_tab_active -> NineSliceInsets(14, 14, 14, 14)
    R.drawable.hud_tab_inactive -> NineSliceInsets(12, 12, 12, 12)
    // Будущий PNG-пак окон (hud_panel_frame_bg 397×417).
    R.drawable.hud_panel_frame_bg -> NineSliceInsets(40, 40, 40, 40)
    // [V63c] Чистый стеклянный пак V63 (androidApp/NINE_SLICE_INSETS.txt).
    // [V62d] Инсеты уменьшены: углы не съедают рабочую площадь компактных окон.
    R.drawable.hud_modal_frame_large -> NineSliceInsets(24, 24, 24, 24)
    R.drawable.hud_modal_frame_compact -> NineSliceInsets(20, 20, 20, 20)
    R.drawable.hud_modal_card_bg -> NineSliceInsets(14, 14, 14, 14)
    R.drawable.hud_modal_btn_primary -> NineSliceInsets(18, 18, 18, 18)
    R.drawable.hud_modal_btn_secondary -> NineSliceInsets(16, 16, 16, 16)
    else -> NineSliceInsets(16, 16, 16, 16)
}

/**
 * [V62c] Переиспользуемый 9-slice рендерер PNG на `Canvas`.
 *
 * `ImageBitmap` декодируется один раз на `resId` и кэшируется в `remember`.
 * Четыре угла рисуются 1-в-1 без растяжения пропорций, центральные сегменты
 * тянутся под размер контейнера. Если контейнер меньше суммы инсетов, углы
 * пропорционально сжимаются, чтобы не накладываться и не обрезаться.
 */
@Composable
fun NineSliceImage(
    @DrawableRes resId: Int,
    modifier: Modifier = Modifier,
    insetLeftPx: Int = 16,
    insetTopPx: Int = 16,
    insetRightPx: Int = 16,
    insetBottomPx: Int = 16,
    alpha: Float = 1f,
) {
    val context = LocalContext.current
    val bitmap = remember(resId) {
        runCatching {
            BitmapFactory.decodeResource(context.resources, resId)?.asImageBitmap()
        }.getOrNull()
    }
    val a = alpha.coerceIn(0f, 1f)
    if (bitmap == null || a <= 0.001f) return
    Canvas(modifier) {
        val sw = bitmap.width
        val sh = bitmap.height
        if (sw <= 0 || sh <= 0) return@Canvas
        val il = insetLeftPx.coerceIn(0, sw / 2)
        val ir = insetRightPx.coerceIn(0, sw - il)
        val it = insetTopPx.coerceIn(0, sh / 2)
        val ib = insetBottomPx.coerceIn(0, sh - it)
        val dw = size.width.roundToInt()
        val dh = size.height.roundToInt()
        if (dw <= 0 || dh <= 0) return@Canvas
        val cornerSumX = (il + ir).coerceAtLeast(1)
        val cornerSumY = (it + ib).coerceAtLeast(1)
        val scale = minOf(1f, dw.toFloat() / cornerSumX, dh.toFloat() / cornerSumY)
        val dL = (il * scale).roundToInt().coerceIn(0, dw / 2)
        val dR = (ir * scale).roundToInt().coerceIn(0, dw - dL)
        val dT = (it * scale).roundToInt().coerceIn(0, dh / 2)
        val dB = (ib * scale).roundToInt().coerceIn(0, dh - dT)
        val srcX = intArrayOf(0, il, sw - ir, sw)
        val srcY = intArrayOf(0, it, sh - ib, sh)
        val dstX = intArrayOf(0, dL, dw - dR, dw)
        val dstY = intArrayOf(0, dT, dh - dB, dh)
        for (row in 0..2) {
            val sY = srcY[row]
            val sH = srcY[row + 1] - sY
            val dY = dstY[row]
            val dH = dstY[row + 1] - dY
            if (sH <= 0 || dH <= 0) continue
            for (col in 0..2) {
                val sX = srcX[col]
                val sW = srcX[col + 1] - sX
                val dX = dstX[col]
                val dW = dstX[col + 1] - dX
                if (sW <= 0 || dW <= 0) continue
                drawImage(
                    image = bitmap,
                    srcOffset = IntOffset(sX, sY),
                    srcSize = IntSize(sW, sH),
                    dstOffset = IntOffset(dX, dY),
                    dstSize = IntSize(dW, dH),
                    alpha = a,
                )
            }
        }
    }
}

/**
 * Единый контейнер VisorPanel (Visor HUD v2.2): скошенные со всех углов грани,
 * тёмный градиент `#0B1422` → `#060B14`, тонкая обводка `#1C324A` и
 * мягкая циановая световая линия по верхней кромке.
 * Честно применяет `panelBgAlpha` и `panelBorderAlpha` из `HudTunerConfig`.
 */
@Composable
fun VisorPanel(
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    containerAlpha: Float = 0.97f,
    chamfer: Dp = 8.dp,
    showGrid: Boolean = false,
    consumeClicks: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(8.dp),
    /** [V63c] Растягивать внутреннюю колонку по высоте (для полноэкранных меню и шторок). */
    fillHeight: Boolean = false,
    /** [V62c] Опциональная PNG-рамка окна (9-slice). `null` — чистое стекло. */
    @DrawableRes frameRes: Int? = null,
    frameInsets: NineSliceInsets = nineSliceInsetsFor(frameRes ?: 0),
    content: @Composable ColumnScope.() -> Unit,
) {
    val tuner = LocalHudTuner.current
    val shape = remember(chamfer) { CutCornerShape(chamfer) }
    val clickBlocker = if (consumeClicks) {
        // Регистрируем pointerInput-барьер на панели без вызова change.consume():
        // в Compose hit-test останавливается на этом sibling-узле и не проваливается
        // в подложку модалки или 3D-сцену, а дочерние verticalScroll/LazyColumn/VisorButton
        // получают события на Main/Final без принудительной отмены.
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Final)
                }
            }
        }
    } else {
        Modifier
    }
    // [V62c] Единый контейнер гибридного HUD: матовое тёмное стекло `#07131E`
    // alpha 0.94, спокойная стальная кромка `#3D5B70` alpha 0.42 и мягкий
    // верхний белый блик. Растянутый `hud_panel_frame_bg` с `FillBounds` убран;
    // под будущий PNG-пак окон оставлен опциональный 9-slice `frameRes`.
    val baseAlpha = (containerAlpha / 0.98f).coerceIn(0f, 1f)
    val glassAlpha = (0.86f * baseAlpha * tuner.panelBgAlpha).coerceIn(0f, 1f)
    val borderAlpha = tuner.panelBorderAlpha.coerceIn(0f, 1f)

    // [V62e-6b] Глубокое холодное синее стекло по концептам: градиент
    // #0C1E30 -> #071320 (alpha ~0.86), стальная рамка 1 dp #2F5B78 и
    // светлый блик по верхней кромке.
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        VisorColors.PanelGlassTop.copy(alpha = glassAlpha),
                        VisorColors.PanelGlassBottom.copy(alpha = glassAlpha),
                    ),
                ),
                shape,
            )
            .then(
                if (borderAlpha > 0.001f) {
                    Modifier.border(1.dp, VisorColors.PanelBorder.copy(alpha = 0.92f * borderAlpha), shape)
                } else {
                    Modifier
                },
            )
            .then(clickBlocker)
            .drawBehind {
                if (borderAlpha <= 0.01f) return@drawBehind
                val c = chamfer.toPx().coerceAtMost(minOf(size.width, size.height) * 0.25f)
                val y = 1.dp.toPx()
                drawLine(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            VisorColors.AccentHighlight.copy(alpha = 0.30f * borderAlpha),
                            Color.Transparent,
                        ),
                    ),
                    Offset(c + 6.dp.toPx(), y),
                    Offset((size.width - c - 6.dp.toPx()).coerceAtLeast(c + 7.dp.toPx()), y),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    ) {
        Column(
            modifier = (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).padding(contentPadding),
            content = content,
        )
    }
}

/**
 * [V62b] Единая оболочка модального окна нового гибридного HUD.
 * Тонкая обёртка над [VisorPanel]: PNG `hud_modal_frame_large/compact` 9-slice.
 */
@Composable
fun VisorModalSurface(
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    containerAlpha: Float = 0.98f,
    chamfer: Dp = 8.dp,
    compact: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(8.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    VisorPanel(
        modifier = modifier,
        accent = accent,
        containerAlpha = containerAlpha,
        chamfer = chamfer,
        consumeClicks = true,
        contentPadding = contentPadding,
        frameRes = if (compact) R.drawable.hud_modal_frame_compact else R.drawable.hud_modal_frame_large,
        content = content,
    )
}

@Composable
fun VisorModalBackdrop(
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    backdropAlpha: Float = 0.78f,
    applyImePadding: Boolean = false,
    compact: Boolean = false,
    contentPadding: PaddingValues? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val tuner = LocalHudTuner.current
    val nested = LocalInsideModalBackdrop.current
    // [V28-01] Один тап по подложке — одно закрытие, без двойного срабатывания.
    val dismissThrottle = remember { TapThrottle() }
    // [V34-02] Закрытие включается через ~280 мс после появления модалки:
    // второй тап быстрого дабл-тапа по кнопке открытия не закрывает её сразу.
    var dismissArmed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(280)
        dismissArmed = true
    }
    if (!nested) {
        DisposableEffect(Unit) {
            TacticalAudioEngine.play(TacticalSound.MODAL_OPEN)
            onDispose {
                TacticalAudioEngine.play(TacticalSound.MODAL_CLOSE)
            }
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(VisorColors.Scrim.copy(alpha = backdropAlpha)),
    ) {
        val screenMaxHeight = maxHeight
        // Sibling-подложка позади VisorPanel: ловит тапы только снаружи панели
        // и не мешает прокрутке/кликам внутри самой панели.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onDismiss != null) {
                    if (onDismiss != null) {
                        detectTapGestures {
                            if (dismissArmed && dismissThrottle.accept()) currentOnDismiss?.invoke()
                        }
                    } else {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Final)
                            }
                        }
                    }
                },
        )
        // Трансформация из тюнера применяется к контейнеру содержимого модалки,
        // а не к полноэкранному scrim-фону, чтобы при масштабе/сдвиге не
        // открывались светлые щели по краям экрана.
        val modalTransform = if (!nested) {
            Modifier
                .offset(x = tuner.modalOffsetX.dp, y = tuner.modalOffsetY.dp)
                .graphicsLayer(
                    scaleX = tuner.modalWidthScale,
                    scaleY = tuner.modalHeightScale,
                )
                .tunerTarget(TunerTarget.MODAL_WINDOW)
        } else {
            Modifier
        }
        CompositionLocalProvider(
            LocalInsideModalBackdrop provides true,
            LocalVisorModalCompact provides compact,
            LocalVisorModalBodyScale provides tuner.panelBodyTextScale.coerceIn(0.4f, 2.5f),
        ) {
            val resolvedPadding = contentPadding ?: if (compact) {
                PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            } else {
                PaddingValues(horizontal = 2.dp, vertical = 2.dp)
            }
            val containerMod = if (compact) {
                val heightCap = (screenMaxHeight * 0.90f).coerceAtLeast(220.dp)
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .then(if (applyImePadding) Modifier.imePadding() else Modifier)
                    .safeDrawingPadding()
                    .padding(resolvedPadding)
                    .heightIn(max = heightCap)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .then(modalTransform)
            } else {
                Modifier
                    .align(Alignment.Center)
                    .fillMaxSize()
                    .then(if (applyImePadding) Modifier.imePadding() else Modifier)
                    .safeDrawingPadding()
                    .padding(resolvedPadding)
                    .then(modalTransform)
            }
            BoxWithConstraints(
                modifier = containerMod,
                contentAlignment = contentAlignment,
                content = content,
            )
        }
    }
}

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

/** Короткая строка доктрины происхождения вида (5–8%, без привязки к союзникам). */
private fun Faction.originDoctrineLine(): String = when (this) {
    Faction.AEGIS -> "Союз Эгиды · Происхождение: +6% щит и броня"
    Faction.XYLAR -> "Улей Ксилар · Происхождение: +7% урон оружия"
    Faction.VESPERA -> "Пакт Весперы · Происхождение: +6% добыча и полёт"
    Faction.PIRATES -> "Вольные корсары"
}

/** Описание разблокировок и наград вехи Уровня Командира. */
private fun commanderMilestoneSummary(milestone: CommanderMilestone): String {
    val prev = (milestone.level - 1).coerceAtLeast(1)
    val unlocks = buildList {
        val prevCol = CommanderProgression.maxColoniesForLevel(prev)
        val curCol = CommanderProgression.maxColoniesForLevel(milestone.level)
        if (curCol > prevCol) add("Колонии → $curCol")
        val prevFlag = CommanderProgression.maxFlagshipsForLevel(prev)
        val curFlag = CommanderProgression.maxFlagshipsForLevel(milestone.level)
        if (curFlag > prevFlag) add("Флагманы → $curFlag")
        val prevRoute = CommanderProgression.maxAutoRoutesForLevel(prev)
        val curRoute = CommanderProgression.maxAutoRoutesForLevel(milestone.level)
        if (curRoute > prevRoute) add("Автомаршруты → $curRoute")
        if (milestone.hasReward) {
            add(
                "+${milestone.rewardMetal.toLong()} MTL · +${milestone.rewardGas.toLong()} GAS · " +
                    "+${milestone.rewardCrystals.toLong()} CRY",
            )
        }
    }
    return if (unlocks.isEmpty()) milestone.title else unlocks.joinToString(" · ")
}

@Composable
private fun CommanderMilestoneRow(
    milestone: CommanderMilestone,
    currentLevel: Int,
    currentXp: Long,
    claimed: Boolean,
    accent: Color,
) {
    val passed = milestone.level <= currentLevel
    val isNext = milestone.level == currentLevel + 1
    val remainingXp = (CommanderProgression.thresholdForLevel(milestone.level) - currentXp).coerceAtLeast(0L)
    val borderColor = when {
        isNext -> accent.copy(alpha = 0.85f)
        passed -> VisorColors.Gas.copy(alpha = 0.45f)
        else -> VisorColors.BorderSubtle
    }
    val bgColor = when {
        isNext -> VisorColors.AccentSoftFill.copy(alpha = 0.65f)
        passed -> VisorColors.BgDeep.copy(alpha = 0.72f)
        else -> VisorColors.BgDeep.copy(alpha = 0.50f)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(bgColor, RoundedCornerShape(4.dp))
            .border(1.dp, borderColor, RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorBadge(
                text = "Ур. ${milestone.level}",
                color = when {
                    isNext -> accent
                    passed -> VisorColors.Gas
                    else -> VisorColors.TextSecondary
                },
            )
            VisorText(
                milestone.title,
                style = VisorType.micro,
                color = if (passed || isNext) VisorColors.TextPrimary else VisorColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            VisorBadge(
                text = when {
                    passed && milestone.hasReward && claimed -> "✓ ПОЛУЧЕНО"
                    passed -> "✓ ПРОЙДЕНО"
                    isNext -> "Ещё $remainingXp XP"
                    else -> "${CommanderProgression.thresholdForLevel(milestone.level)} XP"
                },
                color = when {
                    passed -> VisorColors.Gas
                    isNext -> VisorColors.AccentHighlight
                    else -> VisorColors.TextSecondary
                },
            )
        }
        VisorText(
            if (isNext) {
                "Ещё $remainingXp XP до Ур. ${milestone.level} «${milestone.title}» · ${commanderMilestoneSummary(milestone)}"
            } else {
                commanderMilestoneSummary(milestone)
            },
            style = VisorType.micro,
            color = if (isNext) VisorColors.TextPrimary else VisorColors.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ProfileDialog(
    player: PlayerProfile,
    profile: CommanderProfile,
    onSelectPlanet: (String) -> Unit = {},
    // Тумблер щита новичка: показывается, только пока щит ещё может
    // действовать, чтобы не предлагать переключатель без эффекта.
    rookieShieldAvailable: Boolean = false,
    rookieShieldEnabled: Boolean = true,
    onToggleRookieShield: (Boolean) -> Unit = {},
    themeAccent: Color = player.faction.visorAccent(),
    activeRaids: List<ActiveRaid> = emptyList(),
    now: Long = System.currentTimeMillis(),
    flagshipCount: Int = 0,
    autoRouteCount: Int = player.cargoAutoRoutes.size,
    onDismiss: () -> Unit,
) {
    val accent = themeAccent
    val commanderLevel = CommanderProgression.levelForXp(player.commanderXp)
    val commanderTitle = CommanderProgression.titleForLevel(commanderLevel)
    val xpIntoLevel = CommanderProgression.xpIntoLevel(player.commanderXp)
    val xpForNext = CommanderProgression.xpForNextLevel(commanderLevel).coerceAtLeast(1L)
    val xpFraction = (xpIntoLevel.toFloat() / xpForNext.toFloat()).coerceIn(0f, 1f)
    val maxColonies = CommanderProgression.maxColoniesForLevel(commanderLevel)
    val maxFlagships = CommanderProgression.maxFlagshipsForLevel(commanderLevel)
    val maxAutoRoutes = CommanderProgression.maxAutoRoutesForLevel(commanderLevel)
    val milestones = remember { CommanderProgression.milestones() }
    val visibleMilestones = remember(milestones, commanderLevel) {
        val startIdx = (commanderLevel - 3).coerceAtLeast(0)
        milestones.drop(startIdx)
    }
    // Ступень разведки налётов по лучшему сканеру империи: точный отсчёт
    // до прибытия открывается со среднего сканера ([RaidIntel]).
    val raidScannerLevel = profile.colonies.maxOfOrNull { it.scannerLevel } ?: 0
    var confirmRemoveRookieShield by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(
        onBack = {
            if (confirmRemoveRookieShield) confirmRemoveRookieShield = false else onDismiss()
        },
    )
    VisorModalBackdrop(
        onDismiss = onDismiss,
    ) {
        val twoColumns = maxWidth >= 520.dp
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            VisorModalHeader(
                title = "${player.nickname.uppercase(Locale.US)} · Ур. $commanderLevel · $commanderTitle",
                subtitle = player.faction.originDoctrineLine(),
                accent = accent,
                onClose = onDismiss,
                leading = { PlayerAvatar(player.faction, player.nickname, size = 28.dp) },
            )
            Spacer(Modifier.height(5.dp))
            // [V66b-2] Прогресс-бар Уровня Командира и 3 компактных чипа лимитов аккаунта.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.BgDeep.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                    .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "Ур. $commanderLevel · $commanderTitle",
                        style = VisorType.micro,
                        color = VisorColors.AccentHighlight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    VisorText(
                        "$xpIntoLevel / $xpForNext XP",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 1,
                    )
                }
                VisorProgressBar(
                    fraction = xpFraction,
                    fillColor = VisorColors.AccentHighlight,
                    height = 5.dp,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorBadge(
                        text = "Колонии ${profile.colonyCount} / $maxColonies",
                        color = if (profile.colonyCount >= maxColonies) VisorColors.Warning else VisorColors.AccentPrimary,
                    )
                    VisorBadge(
                        text = "Флагманы $flagshipCount / $maxFlagships",
                        color = if (flagshipCount >= maxFlagships) VisorColors.Warning else VisorColors.VoidCores,
                    )
                    VisorBadge(
                        text = "Автомаршруты $autoRouteCount / $maxAutoRoutes",
                        color = if (autoRouteCount >= maxAutoRoutes) VisorColors.Warning else VisorColors.Gas,
                    )
                }
                VisorText(
                    "XP за стройку, ремонт трофеев, технологии, контракты, бои и разведку.",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))

            if (twoColumns) {
                // Двухколоночная раскладка: слева дорожка вех и имперские бонусы,
                // справа — сводка ресурсов, щит новичка и планеты империи.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(end = 4.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        VisorText("ДОРОЖКА ВЕХ КОМАНДИРА", style = VisorType.label, color = accent)
                        visibleMilestones.forEach { milestone ->
                            CommanderMilestoneRow(
                                milestone = milestone,
                                currentLevel = commanderLevel,
                                currentXp = player.commanderXp,
                                claimed = milestone.level in player.claimedCommanderMilestones,
                                accent = accent,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        VisorText("ИМПЕРСКИЕ БОНУСЫ", style = VisorType.label, color = accent)
                        profile.bonuses.forEach { bonus -> BonusRow(bonus = bonus, accent = accent) }
                        Spacer(Modifier.height(12.dp))
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(end = 6.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            HudStatTag(HudIcons.Core, "VC ${player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                            VisorText(
                                "MTL ${formatAmount(profile.totalResources.metal)} · GAS ${formatAmount(profile.totalResources.gas)} · CRY ${formatAmount(profile.totalResources.crystals)}",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        VisorText(
                            "ДОБЫЧА/Ч: MTL ${formatEchoRatePerHour(profile.productionPerSecond.metal)}/ч · GAS ${formatEchoRatePerHour(profile.productionPerSecond.gas)}/ч · CRY ${formatEchoRatePerHour(profile.productionPerSecond.crystals)}/ч",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 2,
                        )
                        if (rookieShieldAvailable) {
                            VisorStatWell(Modifier.fillMaxWidth()) {
                                VisorText(
                                    "ЩИТ НОВИЧКА",
                                    style = VisorType.micro,
                                    color = VisorColors.TextSecondary,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f),
                                )
                                VisorBadge(
                                    text = if (rookieShieldEnabled) "АКТИВЕН" else "СНЯТ",
                                    color = if (rookieShieldEnabled) VisorColors.AccentPrimary else VisorColors.TextSecondary,
                                )
                                if (rookieShieldEnabled) {
                                    VisorSecondaryButton(
                                        label = "СНЯТЬ",
                                        accent = VisorColors.Warning,
                                        labelColor = VisorColors.HudAmber,
                                        borderColor = VisorColors.Warning.copy(alpha = 0.65f),
                                        onClick = { confirmRemoveRookieShield = true },
                                        modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 28.dp),
                                    )
                                } else {
                                    VisorPrimaryButton(
                                        label = "ВКЛЮЧИТЬ",
                                        accent = VisorColors.AccentPrimary,
                                        onClick = { onToggleRookieShield(true) },
                                        modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 28.dp),
                                    )
                                }
                            }
                        }
                        VisorText("ПЛАНЕТЫ ИМПЕРИИ", style = VisorType.label, color = accent)
                        profile.colonies.forEach { colony ->
                            val raid = activeRaids
                                .filter { it.targetPlanetId == colony.planetId && it.arrivesAt > now }
                                .minByOrNull { it.arrivesAt }
                            ColonyRow(
                                colony = colony,
                                accent = accent,
                                incomingRaidRemainingMs = raid
                                    ?.takeIf { RaidIntel.tierFor(raidScannerLevel).hasTimer }
                                    ?.let { it.arrivesAt - now },
                                onClick = { onSelectPlanet(colony.planetId) },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisorStatWell(Modifier.fillMaxWidth()) {
                        HudStatTag(HudIcons.Core, "VC ${player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                        VisorText(
                            "MTL ${formatAmount(profile.totalResources.metal)} · GAS ${formatAmount(profile.totalResources.gas)} · CRY ${formatAmount(profile.totalResources.crystals)}",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    VisorText(
                        "ДОБЫЧА/Ч: MTL ${formatEchoRatePerHour(profile.productionPerSecond.metal)}/ч · GAS ${formatEchoRatePerHour(profile.productionPerSecond.gas)}/ч · CRY ${formatEchoRatePerHour(profile.productionPerSecond.crystals)}/ч",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 2,
                    )
                    if (rookieShieldAvailable) {
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            VisorText(
                                "ЩИТ НОВИЧКА",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                            VisorBadge(
                                text = if (rookieShieldEnabled) "АКТИВЕН" else "СНЯТ",
                                color = if (rookieShieldEnabled) VisorColors.AccentPrimary else VisorColors.TextSecondary,
                            )
                            if (rookieShieldEnabled) {
                                VisorSecondaryButton(
                                    label = "СНЯТЬ",
                                    accent = VisorColors.Warning,
                                    labelColor = VisorColors.HudAmber,
                                    borderColor = VisorColors.Warning.copy(alpha = 0.65f),
                                    onClick = { confirmRemoveRookieShield = true },
                                    modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 28.dp),
                                )
                            } else {
                                VisorPrimaryButton(
                                    label = "ВКЛЮЧИТЬ",
                                    accent = VisorColors.AccentPrimary,
                                    onClick = { onToggleRookieShield(true) },
                                    modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 28.dp),
                                )
                            }
                        }
                    }
                    VisorText("ДОРОЖКА ВЕХ КОМАНДИРА", style = VisorType.label, color = accent)
                    visibleMilestones.forEach { milestone ->
                        CommanderMilestoneRow(
                            milestone = milestone,
                            currentLevel = commanderLevel,
                            currentXp = player.commanderXp,
                            claimed = milestone.level in player.claimedCommanderMilestones,
                            accent = accent,
                        )
                    }
                    VisorText("ИМПЕРСКИЕ БОНУСЫ", style = VisorType.label, color = accent)
                    profile.bonuses.forEach { bonus -> BonusRow(bonus = bonus, accent = accent) }
                    VisorText("ПЛАНЕТЫ ИМПЕРИИ", style = VisorType.label, color = accent)
                    profile.colonies.forEach { colony ->
                        val raid = activeRaids
                            .filter { it.targetPlanetId == colony.planetId && it.arrivesAt > now }
                            .minByOrNull { it.arrivesAt }
                        ColonyRow(
                            colony = colony,
                            accent = accent,
                            incomingRaidRemainingMs = raid
                                ?.takeIf { RaidIntel.tierFor(raidScannerLevel).hasTimer }
                                ?.let { it.arrivesAt - now },
                            onClick = { onSelectPlanet(colony.planetId) },
                        )
                    }
                }
            }
        }
        if (confirmRemoveRookieShield) {
                VisorModalBackdrop(
                    onDismiss = { confirmRemoveRookieShield = false },
                    compact = true,
                ) {
                    VisorPanel(
                        accent = VisorColors.Warning,
                        containerAlpha = 0.99f,
                        consumeClicks = true,
                        contentPadding = PaddingValues(12.dp),
                        frameRes = R.drawable.hud_modal_frame_compact,
                        modifier = Modifier
                            .fillMaxWidth(visorCompactModalWidthFraction())
                            .widthIn(max = 420.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VisorModalHeader(
                                title = "ЩИТ НОВИЧКА",
                                hudIcon = HudIcons.Emblem,
                                accent = VisorColors.Warning,
                                onClose = { confirmRemoveRookieShield = false },
                            )
                            VisorText(
                                "Снять щит новичка? Колонии станут доступны для налётов",
                                style = VisorType.body,
                                color = VisorColors.TextPrimary,
                                maxLines = 3,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VisorSecondaryButton(
                                    label = "ОТМЕНА",
                                    accent = VisorColors.AccentPrimary,
                                    onClick = { confirmRemoveRookieShield = false },
                                    modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                                )
                                VisorDangerButton(
                                    label = "СНЯТЬ ЩИТ",
                                    onClick = {
                                        confirmRemoveRookieShield = false
                                        onToggleRookieShield(false)
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
}

/**
 * Отдельный экран косметики планет и звёзд.
 *
 * Профиль командира больше не перегружен витриной: покупки и надевание
 * живут здесь и открываются из верхнего HUD. Косметика кораблей сюда не
 * попадает — [CosmeticCatalog.profileItems] отдаёт только планеты и звёзды.
 */
@Composable
fun CosmeticsDialog(
    player: PlayerProfile,
    ownedCosmetics: Set<String>,
    onEquip: (String) -> Unit,
    themeAccent: Color = player.faction.visorAccent(),
    onDismiss: () -> Unit,
) {
    val accent = themeAccent
    val lightCtx = LocalContext.current
    var lightPreset by remember { mutableStateOf(PlanetLightSettings.preset) }
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    VisorModalBackdrop(
        onDismiss = onDismiss,
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            VisorModalHeader(
                title = "КОСМЕТИКА ПЛАНЕТ И ЗВЁЗД",
                subtitle = "ЗВЁЗДЫ: ${player.stellarCredits} · КУПЛЕНО ${ownedCosmetics.size}",
                accent = VisorColors.AccentPrimary,
                hudIcon = HudIcons.Crystal,
                onClose = onDismiss,
            )
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .scrollEdgeFade()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VisorPanelShell(accent = VisorColors.AccentPrimary) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HudGlyph(HudIcons.Bolt, 16.dp, HudColors.Accent)
                        VisorText("ОСВЕЩЕНИЕ ПЛАНЕТЫ", style = VisorType.label, color = VisorColors.TextPrimary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        PlanetLightSettings.Preset.entries.forEach { preset ->
                            VisorChip(
                                label = when (preset) {
                                    PlanetLightSettings.Preset.DAY -> "ДЕНЬ"
                                    PlanetLightSettings.Preset.SIDE -> "БОК"
                                    PlanetLightSettings.Preset.NIGHT -> "НОЧЬ"
                                    PlanetLightSettings.Preset.AUTO -> "АВТО"
                                },
                                selected = lightPreset == preset,
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    lightPreset = preset
                                    PlanetLightSettings.savePreset(lightCtx, preset)
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                            )
                        }
                    }
                }
                CosmeticCatalog.profileItems.groupBy { it.category }.forEach { (category, items) ->
                    val sectionIcon = when (category) {
                        CosmeticCategory.PLANET_ATMOSPHERE,
                        CosmeticCategory.PLANET_NIGHT_LIGHTS,
                        CosmeticCategory.PLANET_ORBITAL_RING,
                        -> HudIcons.NavBase
                        else -> HudIcons.NavSystem
                    }
                    VisorPanelShell(accent = VisorColors.AccentPrimary) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HudGlyph(sectionIcon, 16.dp, HudColors.Accent)
                            VisorText(category.visorTitle(), style = VisorType.label, color = VisorColors.AccentHighlight)
                        }
                        items.forEach { cosmetic ->
                            CosmeticRow(
                                cosmetic = cosmetic,
                                owned = ownedCosmetics.contains(cosmetic.id),
                                equipped = player.cosmetics.isEquipped(cosmetic),
                                accent = VisorColors.AccentPrimary,
                                onToggle = { onEquip(cosmetic.id) },
                            )
                        }
                    }
                }
                VisorStatWell(Modifier.fillMaxWidth()) {
                    HudGlyph(HudIcons.Crystal, 14.dp, HudColors.TextSecondary)
                    VisorText(
                        "Косметика применяется только к планетам и звёздам и не влияет на бой, добычу и таймеры.",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            }
        }
}

private fun CosmeticCategory.visorTitle(): String = when (this) {
    CosmeticCategory.PLANET_ATMOSPHERE -> "АТМОСФЕРА ПЛАНЕТ"
    CosmeticCategory.PLANET_NIGHT_LIGHTS -> "НОЧНЫЕ ОГНИ"
    CosmeticCategory.PLANET_ORBITAL_RING -> "ОРБИТАЛЬНЫЕ КОЛЬЦА"
    CosmeticCategory.STAR_SPECTRUM -> "СПЕКТР ЗВЁЗД"
    CosmeticCategory.STAR_CORONA -> "КОРОНЫ ЗВЁЗД"
    CosmeticCategory.BINARY_SYSTEM -> "ДВОЙНЫЕ СИСТЕМЫ"
    CosmeticCategory.NEBULA_GLOW -> "ТУМАННОСТИ"
    CosmeticCategory.SHIP_SKIN,
    CosmeticCategory.TRAIL_VFX,
    CosmeticCategory.SHIELD_VFX,
    CosmeticCategory.WEAPON_VFX,
    CosmeticCategory.AVATAR_FRAME,
    CosmeticCategory.MONUMENT,
    -> name
}

private fun CosmeticLoadout.isEquipped(item: CosmeticItem): Boolean = when (item.category) {
    CosmeticCategory.SHIP_SKIN -> shipSkinId
    CosmeticCategory.TRAIL_VFX -> engineTrailId
    CosmeticCategory.SHIELD_VFX -> shieldVfxId
    CosmeticCategory.WEAPON_VFX -> weaponVfxId
    CosmeticCategory.AVATAR_FRAME -> avatarFrameId
    CosmeticCategory.MONUMENT -> planetMonumentId
    CosmeticCategory.PLANET_ATMOSPHERE -> planetAtmosphereId
    CosmeticCategory.PLANET_NIGHT_LIGHTS -> planetNightLightsId
    CosmeticCategory.PLANET_ORBITAL_RING -> planetOrbitalRingId
    CosmeticCategory.STAR_SPECTRUM -> starSpectrumId
    CosmeticCategory.STAR_CORONA -> starCoronaId
    CosmeticCategory.BINARY_SYSTEM -> binarySystemId
    CosmeticCategory.NEBULA_GLOW -> nebulaGlowId
} == item.id

/**
 * Стартовый экран нового профиля: имя командира и выбор расы.
 *
 * Показывается, только если сервер ещё не инициализировал профиль
 * (`GameState.profileInitialized == false`). В DEV-панели те же данные можно
 * переключить повторно.
 */
@Composable
fun StartProfileDialog(
    initialFaction: Faction,
    onConfirm: (String, Faction) -> Unit,
) {
    var nickname by remember { mutableStateOf("") }
    var faction by remember { mutableStateOf(initialFaction) }
    val accent = VisorColors.AccentPrimary
    val canStart = nickname.trim().length >= 2
    androidx.activity.compose.BackHandler(enabled = true) { }
    VisorModalBackdrop(
        onDismiss = null,
        applyImePadding = true,
    ) {
        val tuner = LocalHudTuner.current
        val headerShape = remember { CutCornerShape(6.dp) }
        val titleScale = tuner.panelTitleTextScale.coerceIn(0.4f, 2.5f)
        val bodyScale = tuner.panelBodyTextScale.coerceIn(0.4f, 2.5f)
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(14.dp),
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .heightIn(max = (maxHeight * 0.91f).coerceAtLeast(220.dp)),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(headerShape)
                        .background(VisorColors.HudGlass.copy(alpha = (0.94f * tuner.panelBgAlpha).coerceIn(0f, 1f)), headerShape)
                        .border(0.8.dp, VisorColors.HudSteel.copy(alpha = 0.38f * tuner.panelBorderAlpha.coerceIn(0f, 1f)), headerShape)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HudGlyph(icon = HudIcons.Emblem, size = 18.dp, tint = HudColors.Accent)
                    CompositionLocalProvider(LocalVisorModalBodyScale provides 1f) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            VisorText(
                                "НОВЫЙ КОМАНДИР",
                                style = VisorType.title.copy(
                                    fontSize = 13.5.sp * titleScale,
                                    lineHeight = 16.sp * titleScale,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = VisorColors.TextPrimary,
                                maxLines = 2,
                            )
                            VisorText(
                                "ВВЕДИТЕ ИМЯ И ВЫБЕРИТЕ ВИД / ПРОИСХОЖДЕНИЕ",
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
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .background(VisorColors.Void.copy(alpha = 0.8f), CutCornerShape(4.dp))
                        .border(1.dp, VisorColors.Hairline, CutCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = nickname,
                        onValueChange = { nickname = it.take(18) },
                        singleLine = true,
                        textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (nickname.isEmpty()) {
                        VisorText("ИМЯ КОМАНДИРА", style = VisorType.micro, color = VisorColors.TextDim)
                    }
                }
                VisorText("ВИД / ПРОИСХОЖДЕНИЕ", style = VisorType.micro, color = VisorColors.TextDim)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Faction.AEGIS, Faction.XYLAR, Faction.VESPERA).forEach { option ->
                        VisorChip(
                            label = option.shortTag(),
                            selected = option == faction,
                            accent = accent,
                            onClick = { faction = option },
                            modifier = Modifier.weight(1f).heightIn(min = 32.dp),
                        )
                    }
                }
                VisorPrimaryButton(
                    label = "НАЧАТЬ СЛУЖБУ",
                    accent = accent,
                    enabled = canStart,
                    onClick = { onConfirm(nickname.trim(), faction) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp),
                )
            }
        }
    }
}

@Composable
fun BonusRow(bonus: CommanderBonus, accent: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            VisorText(bonus.label, style = VisorType.label, color = VisorColors.TextPrimary, maxLines = 2)
            if (bonus.detail.isNotEmpty()) {
                VisorText(bonus.detail, style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
            }
        }
        val displayValue = formatCommanderBonusValue(bonus.value)
        VisorText(displayValue, style = VisorType.telemetry, color = VisorColors.HudTextSoft)
    }
}

/** [V67b] Приводит сырые множители (`×1.00`, `×1.15`, `+1.07`) к чистому `%`-формату (`+0%`, `+15%`, `+7%`). */
private fun formatCommanderBonusValue(raw: String): String {
    val trimmed = raw.trim()
    val multStr = when {
        trimmed.startsWith("×") -> trimmed.removePrefix("×")
        trimmed.startsWith("+") && trimmed.contains('.') && !trimmed.endsWith("%") && !trimmed.contains(' ') ->
            trimmed.removePrefix("+")
        else -> return raw
    }
    val mult = multStr.toDoubleOrNull() ?: return raw
    val pct = kotlin.math.round((mult - 1.0) * 100.0).toInt()
    return if (pct >= 0) "+$pct%" else "$pct%"
}

@Composable
fun ColonyRow(
    colony: ColonySummary,
    accent: Color,
    incomingRaidRemainingMs: Long? = null,
    onClick: () -> Unit,
) {
    VisorPressableBox(
        onClick = onClick,
        accent = accent,
        fill = VisorColors.BgDeep,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    colony.name.uppercase(Locale.US),
                    style = VisorType.label,
                    color = VisorColors.TextPrimary,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                if (incomingRaidRemainingMs != null) {
                    VisorBadge(
                        text = "НАЛЁТ ${formatDuration(incomingRaidRemainingMs)}",
                        color = VisorColors.PirateRaid,
                    )
                }
                VisorBadge(
                    text = "ШТАБ ${colony.hqLevel}",
                    color = accent,
                )
            }
            VisorText(
                "${colony.systemName} · ${colony.biomeName}" +
                    (if (colony.isUpgrading) " · В РАБОТЕ" else "") +
                    " · ФЛОТ ${colony.fleetCount}",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
            // [V62e-3] Структурированные строки колонии вместо плотной стены
            // моноширинного текста: склад и добыча с иконками ресурсов.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText("СКЛАД", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 1)
                HudStatTag(
                    icon = HudIcons.Metal,
                    text = formatAmount(colony.resources.metal),
                    tint = VisorColors.Metal,
                    textColor = VisorColors.TextPrimary,
                    iconSize = 11.dp,
                )
                HudStatTag(
                    icon = HudIcons.Fuel,
                    text = formatAmount(colony.resources.gas),
                    tint = VisorColors.Gas,
                    textColor = VisorColors.TextPrimary,
                    iconSize = 11.dp,
                )
                HudStatTag(
                    icon = HudIcons.Crystal,
                    text = formatAmount(colony.resources.crystals),
                    tint = VisorColors.Crystals,
                    textColor = VisorColors.TextPrimary,
                    iconSize = 11.dp,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudGlyph(HudIcons.Pickaxe, 10.dp, accent)
                VisorText("ДОБЫЧА", style = VisorType.micro, color = accent, maxLines = 1)
                HudStatTag(
                    icon = HudIcons.Metal,
                    text = "+${formatEchoRatePerHour(colony.production.metal)}/ч",
                    tint = VisorColors.Metal,
                    textColor = VisorColors.Metal,
                    iconSize = 10.dp,
                )
                HudStatTag(
                    icon = HudIcons.Fuel,
                    text = "+${formatEchoRatePerHour(colony.production.gas)}/ч",
                    tint = VisorColors.Gas,
                    textColor = VisorColors.Gas,
                    iconSize = 10.dp,
                )
                HudStatTag(
                    icon = HudIcons.Crystal,
                    text = "+${formatEchoRatePerHour(colony.production.crystals)}/ч",
                    tint = VisorColors.Crystals,
                    textColor = VisorColors.Crystals,
                    iconSize = 10.dp,
                )
            }
            // Бонусы зданий этой планеты: они не переносятся на другие колонии.
            colony.bonuses.forEach { bonus ->
                VisorText(
                    "${bonus.label}: ${bonus.value}",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
fun CosmeticRow(
    cosmetic: CosmeticItem,
    owned: Boolean,
    equipped: Boolean,
    accent: Color,
    onToggle: () -> Unit,
) {
    VisorStatWell(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            VisorText(cosmetic.name, style = VisorType.label, color = VisorColors.TextPrimary, maxLines = 2)
            VisorText(
                "${cosmeticRarityLabel(cosmetic.rarity)} · ${cosmeticCategoryLabel(cosmetic.category)}",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
        }
        when {
            equipped -> VisorSecondaryButton(
                label = "АКТИВНО",
                accent = accent,
                enabled = false,
                onClick = {},
                modifier = Modifier.widthIn(min = 96.dp).heightIn(min = 30.dp),
            )
            owned -> VisorPrimaryButton(
                label = "НАДЕТЬ",
                accent = VisorColors.AccentPrimary,
                onClick = onToggle,
                modifier = Modifier.widthIn(min = 96.dp).heightIn(min = 30.dp),
            )
            else -> VisorSecondaryButton(
                label = "${cosmetic.priceStellarCredits} ЗВЁЗД",
                accent = VisorColors.AccentPrimary,
                leading = { HudGlyph(HudIcons.Crystal, 12.dp, HudColors.Accent) },
                onClick = onToggle,
                modifier = Modifier.widthIn(min = 96.dp).heightIn(min = 30.dp),
            )
        }
    }
}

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
private fun VisorPressSurface(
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

/** Человекочитаемая редкость косметики вместо сырого имени enum. */
private fun cosmeticRarityLabel(rarity: com.voidalliances.core.model.CosmeticRarity): String = when (rarity) {
    com.voidalliances.core.model.CosmeticRarity.COMMON -> "ОБЫЧНЫЙ"
    com.voidalliances.core.model.CosmeticRarity.RARE -> "РЕДКИЙ"
    com.voidalliances.core.model.CosmeticRarity.EPIC -> "ЭПИЧЕСКИЙ"
    com.voidalliances.core.model.CosmeticRarity.LEGENDARY -> "ЛЕГЕНДАРНЫЙ"
}

/** Человекочитаемая категория косметики вместо `SHIP_SKIN`-подобных кодов. */
private fun cosmeticCategoryLabel(
    category: com.voidalliances.core.model.CosmeticCategory,
): String = when (category) {
    com.voidalliances.core.model.CosmeticCategory.SHIP_SKIN -> "КОРПУС"
    com.voidalliances.core.model.CosmeticCategory.TRAIL_VFX -> "СЛЕД"
    com.voidalliances.core.model.CosmeticCategory.SHIELD_VFX -> "ЩИТ"
    com.voidalliances.core.model.CosmeticCategory.WEAPON_VFX -> "ОРУЖИЕ"
    com.voidalliances.core.model.CosmeticCategory.AVATAR_FRAME -> "АВАТАР"
    com.voidalliances.core.model.CosmeticCategory.MONUMENT -> "МОНУМЕНТ"
    com.voidalliances.core.model.CosmeticCategory.PLANET_ATMOSPHERE -> "АТМОСФЕРА"
    com.voidalliances.core.model.CosmeticCategory.PLANET_NIGHT_LIGHTS -> "ОГНИ"
    com.voidalliances.core.model.CosmeticCategory.PLANET_ORBITAL_RING -> "КОЛЬЦА"
    com.voidalliances.core.model.CosmeticCategory.STAR_SPECTRUM -> "СПЕКТР"
    com.voidalliances.core.model.CosmeticCategory.STAR_CORONA -> "КОРОНА"
    com.voidalliances.core.model.CosmeticCategory.BINARY_SYSTEM -> "ДВОЙНАЯ"
    com.voidalliances.core.model.CosmeticCategory.NEBULA_GLOW -> "НЕБУЛА"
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
    Row(
        modifier = modifier
            .clip(shape)
            .background(VisorColors.BgDeep.copy(alpha = 0.96f), shape)
            .border(1.dp, tone.copy(alpha = 0.90f), shape)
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
            "$prefix · $message",
            style = VisorType.micro,
            color = tone,
            maxLines = 2,
            modifier = Modifier.widthIn(max = 340.dp),
        )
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

/**
 * Единая скошенная сегментированная полоса вкладок/переключателя режимов.
 */
@Composable
fun VisorTabStrip(
    tabs: List<Pair<String, Color?>>,
    selectedIndex: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 24.dp,
    fillWidth: Boolean = true,
    textStyle: TextStyle? = null,
    segmentPadding: Dp? = null,
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    // [V28-01] Вкладки модалок: повторный тап не срабатывает второй раз.
    val tapThrottle = remember { TapThrottle() }
    val segShape = remember { CutCornerShape(5.dp) }
    val interactions = remember(tabs.size) { List(tabs.size) { MutableInteractionSource() } }
    val haptics = LocalHapticFeedback.current
    // При системном шрифте 1.3×+ подписи вкладок уменьшаются до micro и теряют
    // разрядку: иначе «GALAXY»/«ДИПЛОМАТИЯ» уходят в многоточие.
    val fontScale = LocalDensity.current.fontScale
    val resolvedStyle = textStyle ?: if (fontScale > 1.15f) {
        VisorType.micro.copy(letterSpacing = 0.4.sp)
    } else {
        VisorType.label
    }
    val resolvedPadding = segmentPadding ?: if (fontScale > 1.15f) 7.dp else 10.dp
    Row(
        modifier = modifier
            .height(height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, (label, badgeTint) ->
            val selected = index == selectedIndex
            val itemAccent = badgeTint ?: VisorColors.AccentPrimary
            val itemMod = if (fillWidth) Modifier.weight(1f) else Modifier
            val pressed by interactions[index].collectIsPressedAsState()
            val segScale by animateFloatAsState(
                targetValue = if (pressed) 0.96f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "visorTabPressScale",
            )
            LaunchedEffect(pressed) {
                if (pressed && PlanetLightSettings.vibrationEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
            if (index > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .padding(vertical = 5.dp)
                        .background(VisorColors.HudSteel.copy(alpha = 0.22f)),
                )
            }
            Box(
                modifier = itemMod
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = segScale
                        scaleY = segScale
                    }
                    .clip(segShape)
                    .background(if (pressed) VisorColors.HudSteel.copy(alpha = 0.26f) else Color.Transparent)
                    .clickable(
                        interactionSource = interactions[index],
                        indication = LocalIndication.current,
                        onClick = {
                            // [V29-01] Окно защиты отдельное для каждой вкладки.
                            if (index != selectedIndex && tapThrottle.accept("seg$index")) {
                                TacticalAudioEngine.play(TacticalSound.UI_TAP)
                                currentOnSelect(index)
                            }
                        },
                    )
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                // [V62e-5a] Активная вкладка: градиент #163B50 и тонкая
                // ледяная кромка; неактивная — тёмный сланец и стальная рамка.
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            brush = if (selected) {
                                Brush.verticalGradient(
                                    listOf(VisorColors.AccentSoftFill, VisorColors.HudCardDeep),
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        VisorColors.HudCard.copy(alpha = 0.88f),
                                        VisorColors.HudGlass.copy(alpha = 0.88f),
                                    ),
                                )
                            },
                            shape = segShape,
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) VisorColors.AccentHighlight.copy(alpha = 0.90f) else VisorColors.BorderSubtle,
                            shape = segShape,
                        ),
                )
                VisorText(
                    label.uppercase(Locale.US),
                    style = resolvedStyle,
                    color = when {
                        selected -> VisorColors.TextPrimary
                        pressed -> VisorColors.ActionText
                        else -> VisorColors.TextSecondary
                    },
                    modifier = Modifier.padding(horizontal = resolvedPadding.coerceAtLeast(6.dp)),
                )
            }
        }
    }
}

/**
 * [V26-08] Русские имена NPC-альянсов.
 *
 * Названия задаются в сиде `core`, поэтому перевод живёт в UI-слое и
 * применяется только при показе (список альянсов, чат, дипломатия).
 */
fun localizedAllianceName(name: String): String = when (name.trim()) {
    "Vespera Compact" -> "Весперский Пакт"
    "Aegis Accord" -> "Согласие Эгиды"
    "Xylar Vanguard" -> "Авангард Ксилара"
    "Varden Veil" -> "Покров Вардена"
    else -> name
}

/**
 * [V27-07] Русская локализация имён сидированных ИИ-участников и NPC-командиров.
 * Идентификаторы `playerId` в `core` и собственные ники игрока не затрагиваются.
 */
fun localizedCommanderName(name: String): String = when (name.trim()) {
    "Nyx Ardent" -> "Никс Ардент"
    "Sable Vex" -> "Сейбл Векс"
    "Quill Marr" -> "Квилл Марр"
    "Brann Holt" -> "Бранн Холт"
    "Iris Vale" -> "Ирис Вейл"
    "Galen Rook" -> "Гален Рук"
    "Krios Dain" -> "Криос Дейн"
    "Mimir Ash" -> "Мимир Эш"
    "Erebus Thorn" -> "Эребус Торн"
    "Warden Kael" -> "Страж Каэль"
    "Commander" -> "Командир"
    else -> name
}

/**
 * [V27-07] Переводит остаточные англоязычные названия альянсов, фракций,
 * NPC-командиров и статусов в отображаемых сообщениях и уведомлениях альянса.
 */
fun localizeAllianceText(raw: String): String {
    if (raw.isBlank()) return raw
    var out = raw
    val replacements = listOf(
        "Vespera Compact" to "Весперский Пакт",
        "Aegis Accord" to "Согласие Эгиды",
        "Xylar Vanguard" to "Авангард Ксилара",
        "Varden Veil" to "Покров Вардена",
        "Aegis Union" to "Союз Эгиды",
        "Vespera Pact" to "Пакт Весперы",
        "Xylar Hive" to "Улей Ксилар",
        "Nyx Ardent" to "Никс Ардент",
        "Sable Vex" to "Сейбл Векс",
        "Quill Marr" to "Квилл Марр",
        "Brann Holt" to "Бранн Холт",
        "Iris Vale" to "Ирис Вейл",
        "Galen Rook" to "Гален Рук",
        "Krios Dain" to "Криос Дейн",
        "Mimir Ash" to "Мимир Эш",
        "Erebus Thorn" to "Эребус Торн",
        "Warden Kael" to "Страж Каэль",
    )
    replacements.forEach { (en, ru) ->
        if (out.contains(en, ignoreCase = true)) {
            out = out.replace(en, ru, ignoreCase = true)
        }
    }
    return out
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
