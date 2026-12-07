package com.voidalliances.app.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voidalliances.core.economy.ColonySummary
import com.voidalliances.core.economy.CommanderBonus
import com.voidalliances.core.economy.CommanderProfile
import com.voidalliances.core.model.CosmeticCatalog
import com.voidalliances.core.model.CosmeticCategory
import com.voidalliances.core.model.CosmeticItem
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import java.util.Locale
import kotlin.math.roundToLong

object VisorColors {
    val Void = Color(0xFF05070C)
    val Panel = Color(0xFF070B14)
    val Hairline = Color(0x3394A3B8)
    val TextPrimary = Color(0xFFE2E8F0)
    val TextDim = Color(0xFF94A3B8)

    // Фракционные акценты: Aegis Union, Kryos Dominion, Vespera Pact.
    val AegisAccent = Color(0xFF38BDF8)
    val AegisSecondary = Color(0xFF94A3B8)
    val KryosAccent = Color(0xFF818CF8)
    val KryosSecondary = Color(0xFFE0F2FE)
    val VesperaAccent = Color(0xFF2DD4BF)
    val VesperaSecondary = Color(0xFFF59E0B)

    // Семантические цвета ресурсов и угроз.
    val Metal = Color(0xFFCBD5E1)
    val Gas = Color(0xFF34D399)
    val Crystals = Color(0xFFA78BFA)
    val VoidCores = Color(0xFFFBBF24)
    val PirateRaid = Color(0xFFFB7185)

    val ProgressAttack = Color(0xFFFB7185)
    val ProgressDefender = Color(0xFFF59E0B)
    val ButtonDisabled = Color(0x3FFFFFFF)
}

object VisorType {
    val telemetry = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 0.4.sp, fontFeatureSettings = "tnum")
    val micro = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 8.sp, letterSpacing = 1.1.sp, fontFeatureSettings = "tnum")
    val label = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 9.sp, letterSpacing = 1.0.sp, fontFeatureSettings = "tnum")
    val title = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    val body = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 0.3.sp, fontFeatureSettings = "tnum")
}

data class FactionPalette(
    val title: String,
    val accent: Color,
    val secondary: Color,
    val panelBg: Color = VisorColors.Panel,
    val hairline: Color = VisorColors.Hairline,
)

fun Faction.visorPalette(): FactionPalette = when (this) {
    Faction.AEGIS -> FactionPalette(
        title = "Aegis Union",
        accent = VisorColors.AegisAccent,
        secondary = VisorColors.AegisSecondary,
        panelBg = Color(0xFF070C16),
        hairline = Color(0x3838BDF8),
    )
    Faction.KRYOS -> FactionPalette(
        title = "Kryos Dominion",
        accent = VisorColors.KryosAccent,
        secondary = VisorColors.KryosSecondary,
        panelBg = Color(0xFF0B0A1A),
        hairline = Color(0x38818CF8),
    )
    Faction.VESPERA -> FactionPalette(
        title = "Vespera Pact",
        accent = VisorColors.VesperaAccent,
        secondary = VisorColors.VesperaSecondary,
        panelBg = Color(0xFF061314),
        hairline = Color(0x382DD4BF),
    )
    Faction.PIRATES -> FactionPalette("PIRATE_RAID", VisorColors.PirateRaid, VisorColors.VesperaSecondary)
}

/**
 * Режим цветовой темы интерфейса: по умолчанию повторяет палитру выбранного вида,
 * либо принудительно использует палитру любого из трёх видов.
 */
enum class UiThemeMode(val label: String) {
    BY_SPECIES("ПО ВИДУ"),
    AEGIS("AEGIS"),
    VESPERA("VESPERA"),
    KRYOS("KRYOS"),
    ;

    fun resolveFaction(playerFaction: Faction): Faction = when (this) {
        BY_SPECIES -> playerFaction
        AEGIS -> Faction.AEGIS
        VESPERA -> Faction.VESPERA
        KRYOS -> Faction.KRYOS
    }

    companion object {
        fun fromKey(raw: String?): UiThemeMode =
            entries.firstOrNull { it.name == raw } ?: BY_SPECIES
    }
}

val LocalVisorPalette = compositionLocalOf { Faction.AEGIS.visorPalette() }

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

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "READY"
    val totalSec = ms / 1000L
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return when {
        h > 0 -> String.format(Locale.US, "%dh %02dm", h, m)
        m > 0 -> String.format(Locale.US, "%02d:%02d", m, s)
        else -> String.format(Locale.US, "00:%02d", s)
    }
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
 * Единый контейнер VisorPanel: скошенная геометрия, плотная подложка,
 * тонкие сканлайны и угловые тактические скобки.
 */
@Composable
fun VisorPanel(
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AegisAccent,
    containerAlpha: Float = 0.96f,
    chamfer: Dp = 8.dp,
    showGrid: Boolean = true,
    consumeClicks: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = remember(chamfer) { TacticalChamferShape(chamfer) }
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
    val paletteBg = LocalVisorPalette.current.panelBg
    Column(
        modifier = modifier
            .clip(shape)
            .background(paletteBg.copy(alpha = containerAlpha.coerceIn(0f, 1f)))
            .then(clickBlocker)
            .drawBehind {
                val c = chamfer.toPx().coerceAtMost(minOf(size.width, size.height) * 0.25f)
                if (showGrid) {
                    val step = 6.dp.toPx()
                    var y = step
                    while (y < size.height) {
                        drawLine(
                            color = accent.copy(alpha = 0.04f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 0.7.dp.toPx(),
                        )
                        y += step
                    }
                }
                val outline = Path().apply {
                    moveTo(c, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height - c)
                    lineTo(size.width - c, size.height)
                    lineTo(0f, size.height)
                    lineTo(0f, c)
                    close()
                }
                drawPath(outline, color = accent.copy(alpha = 0.45f), style = Stroke(1.dp.toPx()))
                // Яркие диагональные угловые скобки (HUD brackets).
                val bracket = 12.dp.toPx().coerceAtMost(minOf(size.width, size.height) * 0.35f)
                val stroke = 1.6.dp.toPx()
                drawLine(accent.copy(alpha = 0.9f), Offset(c, 0f), Offset(c + bracket, 0f), stroke)
                drawLine(accent.copy(alpha = 0.9f), Offset(0f, c), Offset(0f, c + bracket), stroke)
                drawLine(accent.copy(alpha = 0.9f), Offset(0f, c), Offset(c, 0f), stroke)
                drawLine(
                    accent.copy(alpha = 0.9f),
                    Offset(size.width - c - bracket, size.height),
                    Offset(size.width - c, size.height),
                    stroke,
                )
                drawLine(
                    accent.copy(alpha = 0.9f),
                    Offset(size.width, size.height - c - bracket),
                    Offset(size.width, size.height - c),
                    stroke,
                )
                drawLine(
                    accent.copy(alpha = 0.9f),
                    Offset(size.width - c, size.height),
                    Offset(size.width, size.height - c),
                    stroke,
                )
            }
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun VisorModalBackdrop(
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    backdropAlpha: Float = 0.96f,
    applyImePadding: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VisorColors.Void.copy(alpha = backdropAlpha)),
    ) {
        // Sibling-подложка позади VisorPanel: ловит тапы только снаружи панели
        // и не мешает прокрутке/кликам внутри самой панели.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onDismiss != null) {
                    if (onDismiss != null) {
                        detectTapGestures { currentOnDismiss?.invoke() }
                    } else {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Final)
                            }
                        }
                    }
                },
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .then(if (applyImePadding) Modifier.imePadding() else Modifier)
                .padding(contentPadding),
            contentAlignment = contentAlignment,
            content = content,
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
    Box(
        modifier = modifier
            .background(color.copy(alpha = backgroundAlpha), RoundedCornerShape(2.dp))
            .border(1.dp, color.copy(alpha = borderAlpha), RoundedCornerShape(2.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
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
    Faction.AEGIS -> "AEGIS"
    Faction.KRYOS -> "KRYOS"
    Faction.VESPERA -> "VESPERA"
    Faction.PIRATES -> "PIRATES"
}

@Composable
fun VisorText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = VisorType.label,
    color: Color = VisorColors.TextPrimary,
    maxLines: Int = 1,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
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
            .background(VisorColors.Void, CircleShape)
            .border(1.dp, faction.visorAccent().copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        VisorText(initial, style = VisorType.micro, color = faction.visorAccent())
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
    onDismiss: () -> Unit,
) {
    val accent = themeAccent
    // Ступень разведки налётов по лучшему сканеру империи: точный отсчёт
    // до прибытия открывается со среднего сканера ([RaidIntel]).
    val raidScannerLevel = profile.colonies.maxOfOrNull { it.scannerLevel } ?: 0
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        VisorModalBackdrop(
            onDismiss = onDismiss,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
            val twoColumns = spec.widthClass != HudWidthClass.NARROW
            VisorPanel(
                accent = accent,
                containerAlpha = 0.98f,
                consumeClicks = true,
                contentPadding = PaddingValues(12.dp),
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = spec.modalMaxWidth)
                    .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(220.dp)),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PlayerAvatar(player.faction, player.nickname, size = 32.dp)
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorIcon(
                                imageVector = VisorIcons.factionEmblem(player.faction),
                                tint = accent,
                                size = 14.dp,
                            )
                            VisorText(player.nickname.uppercase(Locale.US), style = VisorType.title, color = VisorColors.TextPrimary)
                        }
                        VisorText(
                            "${profile.rank} // ${player.faction.visorPalette().title} // ${profile.colonyCount} КОЛОНИЙ",
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                        )
                    }
                    VisorButton(label = "[ X ]", accent = VisorColors.TextDim, onClick = onDismiss, modifier = Modifier.width(48.dp).height(22.dp))
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    VisorText("VC: ${player.voidCores}", style = VisorType.micro, color = VisorColors.VoidCores)
                    VisorText("STL: ${player.stellarCredits}", style = VisorType.micro, color = VisorColors.TextDim)
                    VisorText(
                        "КАЗНА: ${formatAmount(profile.totalResources.metal)} M · ${formatAmount(profile.totalResources.gas)} G · ${formatAmount(profile.totalResources.crystals)} C",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                        modifier = Modifier.weight(1f),
                    )
                }
                VisorText(
                    "ДОБЫЧА: ${formatAmount(profile.productionPerSecond.metal)} / ${formatAmount(profile.productionPerSecond.gas)} / ${formatAmount(profile.productionPerSecond.crystals)} в сек.",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
                if (rookieShieldAvailable) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VisorText("ЩИТ НОВИЧКА", style = VisorType.micro, color = VisorColors.TextDim)
                        VisorBadge(
                            text = if (rookieShieldEnabled) "АКТИВЕН" else "СНЯТ",
                            color = if (rookieShieldEnabled) accent else VisorColors.TextDim,
                        )
                        Spacer(Modifier.weight(1f))
                        VisorButton(
                            label = if (rookieShieldEnabled) "[ СНЯТЬ ]" else "[ ВКЛЮЧИТЬ ]",
                            accent = if (rookieShieldEnabled) VisorColors.TextDim else accent,
                            onClick = { onToggleRookieShield(!rookieShieldEnabled) },
                            modifier = Modifier.width(104.dp).height(22.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (twoColumns) {
                    // Двухколоночная раскладка: слева имперские бонусы,
                    // справа — колонии со своими (локальными) бонусами построек.
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            VisorText("ИМПЕРСКИЕ БОНУСЫ", style = VisorType.label, color = accent)
                            profile.bonuses.forEach { bonus -> BonusRow(bonus = bonus, accent = accent) }
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                        ) {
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
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        VisorModalBackdrop(
            onDismiss = onDismiss,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
            VisorPanel(
                accent = accent,
                containerAlpha = 0.98f,
                consumeClicks = true,
                contentPadding = PaddingValues(12.dp),
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = spec.modalMaxWidth.coerceAtMost(560.dp))
                    .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(220.dp)),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.factionEmblem(player.faction),
                        tint = accent,
                        size = 14.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        VisorText("КОСМЕТИКА ПЛАНЕТ И ЗВЁЗД", style = VisorType.title, color = VisorColors.TextPrimary)
                        VisorText(
                            "STL: ${player.stellarCredits} · КУПЛЕНО ${ownedCosmetics.size}",
                            style = VisorType.micro,
                            color = VisorColors.TextDim,
                        )
                    }
                    VisorButton(
                        label = "[ X ]",
                        accent = VisorColors.TextDim,
                        onClick = onDismiss,
                        modifier = Modifier.width(48.dp).height(22.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CosmeticCatalog.profileItems.groupBy { it.category }.forEach { (category, items) ->
                        VisorText(category.visorTitle(), style = VisorType.label, color = accent)
                        items.forEach { cosmetic ->
                            CosmeticRow(
                                cosmetic = cosmetic,
                                owned = ownedCosmetics.contains(cosmetic.id),
                                equipped = player.cosmetics.isEquipped(cosmetic),
                                accent = accent,
                                onToggle = { onEquip(cosmetic.id) },
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    VisorText(
                        "ПОКУПКА СПИСЫВАЕТ ТОЛЬКО STL И НЕ ВЛИЯЕТ НА БОЙ, ДОБЫЧУ И ТАЙМЕРЫ.",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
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
    val accent = faction.visorAccent()
    val canStart = nickname.trim().length >= 2
    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false),
    ) {
        VisorModalBackdrop(
            onDismiss = null,
        ) {
            VisorPanel(
                accent = accent,
                containerAlpha = 0.98f,
                consumeClicks = true,
                contentPadding = PaddingValues(18.dp),
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 420.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    VisorText("НОВЫЙ КОМАНДИР", style = VisorType.title, color = VisorColors.TextPrimary)
                    VisorText("ВВЕДИТЕ ИМЯ И ВЫБЕРИТЕ РАСУ", style = VisorType.micro, color = VisorColors.TextDim)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .background(VisorColors.Void.copy(alpha = 0.8f), RoundedCornerShape(2.dp))
                            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                            .padding(horizontal = 8.dp),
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
                    VisorText("РАСА", style = VisorType.micro, color = VisorColors.TextDim)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(Faction.AEGIS, Faction.KRYOS, Faction.VESPERA).forEach { option ->
                            val selected = option == faction
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(30.dp)
                                    .background(
                                        if (selected) option.visorAccent().copy(alpha = 0.18f) else VisorColors.Void.copy(alpha = 0.25f),
                                        RoundedCornerShape(2.dp),
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) option.visorAccent().copy(alpha = 0.8f) else VisorColors.Hairline,
                                        RoundedCornerShape(2.dp),
                                    )
                                    .pointerInput(option) { detectTapGestures { faction = option } },
                                contentAlignment = Alignment.Center,
                            ) {
                                VisorText(
                                    option.shortTag(),
                                    style = VisorType.micro,
                                    color = if (selected) option.visorAccent() else VisorColors.TextDim,
                                )
                            }
                        }
                    }
                    VisorButton(
                        label = "НАЧАТЬ СЛУЖБУ",
                        accent = accent,
                        enabled = canStart,
                        onClick = { onConfirm(nickname.trim(), faction) },
                        modifier = Modifier.fillMaxWidth().height(30.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun BonusRow(bonus: CommanderBonus, accent: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            VisorText(bonus.label, style = VisorType.label, color = VisorColors.TextPrimary)
            if (bonus.detail.isNotEmpty()) {
                VisorText(bonus.detail, style = VisorType.micro, color = VisorColors.TextDim)
            }
        }
        VisorText(bonus.value, style = VisorType.telemetry, color = accent)
    }
}

@Composable
fun ColonyRow(
    colony: ColonySummary,
    accent: Color,
    incomingRaidRemainingMs: Long? = null,
    onClick: () -> Unit,
) {
    val currentOnClick by rememberUpdatedState(onClick)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .pointerInput(colony.planetId) { detectTapGestures { currentOnClick() } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(colony.name.uppercase(Locale.US), style = VisorType.label, color = VisorColors.TextPrimary)
                if (incomingRaidRemainingMs != null) {
                    VisorBadge(
                        text = "⚠ НАЛЁТ ${formatDuration(incomingRaidRemainingMs)}",
                        color = VisorColors.PirateRaid,
                    )
                }
            }
            VisorText(
                "${colony.systemName} · ${colony.biomeName} · HQ ${colony.hqLevel}" +
                    if (colony.isUpgrading) " · В РАБОТЕ" else "",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
            // Бонусы зданий этой планеты: они не переносятся на другие колонии.
            colony.bonuses.forEach { bonus ->
                VisorText(
                    "${bonus.label}: ${bonus.value}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
        }
        VisorText(
            "${formatAmount(colony.resources.metal)}M · ФЛОТ ${colony.fleetCount}",
            style = VisorType.micro,
            color = accent,
        )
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
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            VisorText(cosmetic.name, style = VisorType.label, color = VisorColors.TextPrimary)
            VisorText(
                "${cosmetic.rarity.name} · ${cosmetic.category.name}",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
        VisorButton(
            label = when {
                equipped -> "АКТИВНО"
                owned -> "НАДЕТЬ"
                else -> "${cosmetic.priceStellarCredits} STL"
            },
            accent = accent,
            enabled = !equipped,
            onClick = onToggle,
            modifier = Modifier.width(110.dp).height(22.dp),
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
) {
    // Всегда держим актуальную лямбду: иначе `pointerInput(enabled)` при
    // неизменном `enabled = true` вызывает устаревшее замыкание (ломало `-`/`+`
    // в ActionDrawer и заставляло кнопку скорости залипать на `5x`).
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .background(
                when {
                    !enabled -> VisorColors.ButtonDisabled
                    pressed -> accent.copy(alpha = 0.24f)
                    else -> VisorColors.Panel.copy(alpha = 0.82f)
                },
                RoundedCornerShape(2.dp),
            )
            .border(
                1.dp,
                when {
                    !enabled -> VisorColors.Hairline
                    pressed -> accent.copy(alpha = 0.92f)
                    else -> accent.copy(alpha = 0.55f)
                },
                RoundedCornerShape(2.dp),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = { currentOnClick() },
            )
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        VisorText(
            label.uppercase(Locale.US),
            style = VisorType.micro,
            color = if (enabled) VisorColors.TextPrimary else VisorColors.TextDim,
        )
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
    val shape = remember { TacticalChamferShape(6.dp) }
    val interactions = remember(tabs.size) { List(tabs.size) { MutableInteractionSource() } }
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
            .height(height)
            .clip(shape)
            .background(VisorColors.Panel.copy(alpha = 0.96f), shape)
            .border(1.dp, accent.copy(alpha = 0.55f), shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, (label, badgeTint) ->
            val selected = index == selectedIndex
            val itemAccent = badgeTint ?: accent
            val itemMod = if (fillWidth) Modifier.weight(1f) else Modifier
            val pressed by interactions[index].collectIsPressedAsState()
            if (index > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .padding(vertical = 4.dp)
                        .background(VisorColors.Hairline),
                )
            }
            Box(
                modifier = itemMod
                    .fillMaxHeight()
                    // Активный сегмент — плотная акцентная заливка с тёмным
                    // текстом: состояние читается и на тёмной сцене, и на светлой.
                    .background(
                        when {
                            selected -> itemAccent
                            pressed -> itemAccent.copy(alpha = 0.30f)
                            else -> Color.Transparent
                        },
                    )
                    .clickable(
                        interactionSource = interactions[index],
                        indication = null,
                        onClick = { currentOnSelect(index) },
                    )
                    .padding(horizontal = resolvedPadding),
                contentAlignment = Alignment.Center,
            ) {
                VisorText(
                    label.uppercase(Locale.US),
                    style = resolvedStyle,
                    color = when {
                        selected -> VisorColors.Void
                        pressed -> VisorColors.TextPrimary
                        else -> VisorColors.TextDim
                    },
                )
            }
        }
    }
}
