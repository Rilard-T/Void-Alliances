package com.voidalliances.app.ui.hud

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.R

/**
 * Единая текстовая строка HUD на `BasicText`.
 * В проекте нет зависимости `material3`, поэтому `Text` заменён на `BasicText`.
 */
@Composable
private fun HudLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BasicText(text = text, modifier = modifier, style = style, overflow = overflow, maxLines = maxLines)
}

@Composable
private fun HudLabel(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BasicText(text = text, modifier = modifier, style = style, overflow = overflow, maxLines = maxLines)
}

// ---------- Каркас ----------

/**
 * Каркас HUD. Внутри 1 dp = 1 пиксель концепта (экран высотой referenceHeight).
 * Внешний контейнер учитывает displayCutout до подмены LocalDensity, чтобы края HUD не резались камерой.
 * Карта лежит под ним и не затрагивается.
 */
@Composable
fun HudOverlay(
    modifier: Modifier = Modifier,
    referenceHeight: Float = 640f,
    /**
     * [V27-05] Пользовательский масштаб HUD из настроек: `0.90f / 1.00f / 1.10f`.
     * Меняет только размеры HUD поверх карты: карта и 3D-сцена не масштабируются.
     */
    userScale: Float = 1f,
    topStart: @Composable () -> Unit = {},
    topCenter: @Composable () -> Unit = {},
    topEnd: @Composable () -> Unit = {},
    bottomStart: @Composable () -> Unit = {},
    bottomCenter: @Composable () -> Unit = {},
    bottomEnd: @Composable () -> Unit = {},
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Пресеты не опускаются ниже 90%: шрифт остаётся не меньше 10–11 sp,
        // а зоны нажатия ключевых кнопок — не меньше 44 dp.
        val scale = constraints.maxHeight / referenceHeight * userScale.coerceIn(0.90f, 1.10f)
        CompositionLocalProvider(LocalDensity provides Density(scale, 1f)) {
            Box(Modifier.fillMaxSize()) {
                // [V27-02] Вырез камеры учитывают только элементы у краёв. Центр
                // дока считается от всего экрана, иначе он уезжает на телефонах
                // с несимметричным вырезом.
                Box(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(24.dp),
                ) {
                    Box(Modifier.align(Alignment.TopStart)) { topStart() }
                    Box(Modifier.align(Alignment.TopEnd)) { topEnd() }
                    Box(Modifier.align(Alignment.BottomStart)) { bottomStart() }
                    Box(Modifier.align(Alignment.BottomEnd)) { bottomEnd() }
                }
                // Эти два элемента стоят вплотную к верхнему и нижнему краям
                Box(Modifier.align(Alignment.TopCenter)) { topCenter() }
                Box(Modifier.align(Alignment.BottomCenter)) { bottomCenter() }
            }
        }
    }
}

/**
 * [V38-01] Единый масштаб HUD (`90 / 100 / 110%`) для окон, которые живут
 * вне `HudOverlay`: модалки верхнего слоя и правая панель `БАЗЫ`.
 *
 * Плотность умножается на пресет, поэтому `dp`, `sp` и отступы внутри окон
 * меняются вместе с HUD, а не остаются в жёстких размерах. `fontScale`
 * системы сохраняется: крупный шрифт телефона по-прежнему читаем.
 */
@Composable
fun HudScaleScope(
    userScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val base = LocalDensity.current
    val factor = userScale.coerceIn(0.90f, 1.10f)
    CompositionLocalProvider(
        LocalDensity provides Density(base.density * factor, base.fontScale),
    ) { content() }
}

/** 22 контурные векторные иконки HUD 24×24 (штрих 1.8, цвет задаётся кодом). */
object HudIcons {
    val MenuGrid = R.drawable.ic_menu_grid
    val Emblem = R.drawable.ic_emblem
    val Tasks = R.drawable.ic_tasks
    val Science = R.drawable.ic_science
    val Codex = R.drawable.ic_codex
    val Settings = R.drawable.ic_settings
    val Search = R.drawable.ic_search
    val Bookmark = R.drawable.ic_bookmark
    val HomeArrow = R.drawable.ic_home_arrow
    val Wrench = R.drawable.ic_wrench
    val NavGalaxy = R.drawable.ic_nav_galaxy
    val NavSystem = R.drawable.ic_nav_system
    val NavBase = R.drawable.ic_nav_base
    val Metal = R.drawable.ic_metal
    val Fuel = R.drawable.ic_fuel
    val Crystal = R.drawable.ic_crystal
    val Core = R.drawable.ic_core
    val Fleet = R.drawable.ic_fleet
    val Pickaxe = R.drawable.ic_pickaxe
    val Box = R.drawable.ic_box
    val Bolt = R.drawable.ic_bolt
    val Target = R.drawable.ic_target

    /** Все иконки в порядке гайда — для превью и проверки стиля. */
    val all: List<Int> = listOf(
        MenuGrid, Emblem, Tasks, Science, Codex, Settings, Search, Bookmark, HomeArrow, Wrench,
        NavGalaxy, NavSystem, NavBase, Metal, Fuel, Crystal, Core, Fleet, Pickaxe, Box, Bolt, Target,
    )
}

/** Иконка с заданным цветом. */
@Composable
fun HudGlyph(
    @DrawableRes icon: Int,
    size: Dp = 24.dp,
    tint: Color = HudColors.Accent,
    modifier: Modifier = Modifier,
    contentDescription: String? = defaultHudAssetContentDescription(icon),
) {
    Image(painterResource(icon), contentDescription, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** Та же иконка, но из библиотеки `ImageVector` (`VisorIcons`). */
@Composable
fun HudGlyph(imageVector: ImageVector, size: Dp = 24.dp, tint: Color = HudColors.Accent, modifier: Modifier = Modifier) {
    Image(imageVector, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

// ---------- Тактильный отклик кнопок и чипов ----------

@Composable
private fun Modifier.hudClickable(
    onClick: () -> Unit,
    enabled: Boolean = true,
): Modifier {
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "hudPressScale",
    )
    LaunchedEffect(pressed, enabled) {
        if (pressed && enabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = if (enabled) LocalIndication.current else null,
            enabled = enabled,
            onClick = { currentOnClick() },
        )
}

/** Компактный счётчик ресурса/значения с контурной иконкой 24×24 (`strokeWidth = 1.8`). */
@Composable
fun HudStatTag(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = HudColors.Accent,
    textColor: Color = HudColors.TextPrimary,
    iconSize: Dp = 14.dp,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HudGlyph(icon = icon, size = iconSize, tint = tint)
        HudLabel(text = text, style = HudText.Tiny.copy(color = textColor, letterSpacing = 0.5.sp))
    }
}

// ---------- Кнопки и чипы ----------

/**
 * [V32-01] Общий отклик нажатия HUD: сжатие `0.97f`, вспышка фона, `ripple`
 * по контуру и haptic. Без `onClick` — простой контейнер без отклика.
 * Нужен, чтобы ни один кликабельный элемент не оставался «голым» `.clickable`.
 */
@Composable
fun HudPressSurface(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    flash: Color = HudColors.Accent,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "hudPressScale",
    )
    val clickMod = if (onClick != null) {
        // [V34-01] Haptic только в подтверждённом клике: прокрутка списка поверх
        // чипа больше не даёт ложную вибрацию при смене `pressed`.
        Modifier.clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        )
    } else {
        Modifier
    }
    Box(
        modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .background(if (pressed) flash.copy(alpha = 0.16f) else Color.Transparent)
            .then(clickMod),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Широкая кнопка углового HUD. [V27-05] 60×44: зона нажатия не меньше
 * `44 dp`, но второй ряд верхних чипов стал ниже и не давит на 3D-сцену.
 * badge — цвет точки, badgeText — число или «!» в кружке.
 */
@Composable
fun HudIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Color? = null,
    badgeText: String? = null,
    active: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    HudPressSurface(
        onClick = onClick,
        modifier = modifier.size(width = 60.dp, height = 44.dp)
            .hudPanel(cut = 8.dp, active = active),
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (badgeText != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(3.dp)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .background(badge ?: HudColors.Warning, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                HudLabel(badgeText, style = HudText.Tiny.copy(color = Color.Black))
            }
        } else if (badge != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(10.dp).background(badge, CircleShape))
        }
    }
}

/** Маленькая круглая кнопка (например, Σ). */
@Composable
fun HudRoundButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    HudPressSurface(
        onClick = onClick,
        modifier = modifier.size(28.dp).clip(CircleShape)
            .background(HudColors.PanelBottom)
            .border(1.dp, HudColors.AccentDim, CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * Плашка с текстом: «ОПЕРАЦИИ · 2» = HudChip("Операции ·", accent = "2", badge = Warning).
 * active = выбранный фильтр или кнопка действия (голубой текст и рамка). compact = мелкий фильтр.
 */
@Composable
fun HudChip(
    text: String,
    modifier: Modifier = Modifier,
    accent: String? = null,
    badge: Color? = null,
    active: Boolean = false,
    compact: Boolean = false,
    /** [V27-07] Одна строка без переноса: «ДОБЫЧА» и «СКЛАД» в шапке БАЗЫ. */
    singleLine: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val label = buildAnnotatedString {
        append(text.uppercase())
        if (accent != null) {
            append(" ")
            withStyle(SpanStyle(color = HudColors.Warning)) { append(accent.uppercase()) }
        }
    }
    val base = if (compact) HudText.Caption else HudText.Label
    val pad = if (compact) {
        PaddingValues(
            start = 10.dp,
            top = 4.dp,
            end = if (badge != null) 15.dp else 10.dp,
            bottom = 4.dp,
        )
    } else {
        PaddingValues(
            start = 16.dp,
            top = 9.dp,
            end = if (badge != null) 20.dp else 16.dp,
            bottom = 9.dp,
        )
    }
    HudPressSurface(
        onClick = onClick,
        modifier = modifier.hudPanel(cut = 7.dp, glow = active, active = active),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(pad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            leading?.invoke()
            HudLabel(
                text = label,
                style = base.copy(color = if (active) HudColors.Accent else HudColors.TextPrimary),
                maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
            )
        }
        if (badge != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 5.dp)
                    .size(7.dp)
                    .background(badge, CircleShape),
            )
        }
    }
}

// ---------- Карточки ----------

/** Карточка игрока: значок меню слева, две строки, эмблема справа. */
@Composable
fun PlayerCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    HudPressSurface(
        onClick = onClick,
        modifier = modifier.hudPanel(cut = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading?.invoke()
            Column {
                HudLabel(title, style = HudText.Title)
                HudLabel(subtitle.uppercase(), style = HudText.Caption)
            }
            trailing?.invoke()
        }
    }
}

/**
 * Узкая статусная полоса, например «ВАРП-МАЯК · АКТИВЕН».
 *
 * [V31-01] С `onClick` полоса становится кнопкой: сжатие до `0.97f`, вспышка
 * фона, `ripple` по контуру и лёгкий haptic — тап по статусу маяка тоже
 * даёт видимый отклик.
 */
@Composable
fun HudStatusStrip(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = HudColors.Accent,
    onClick: (() -> Unit)? = null,
) {
    HudPressSurface(
        onClick = onClick,
        modifier = modifier.hudPanel(cut = 6.dp, active = true),
        flash = color,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            HudLabel(text.uppercase(), style = HudText.Caption.copy(color = color))
        }
    }
}

/** Карточка флота: иконка + подпись «ФЛОТ» + название. */
@Composable
fun HudFleetCard(
    title: String,
    /** [V39-03] Вторая строка необязательна: нижняя кнопка теперь строго `ФЛОТ`. */
    subtitle: String? = null,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HudPressSurface(
        onClick = onClick,
        // [V27-05] Карточка `ФЛОТ · НОСИТЕЛЬ` компактнее по высоте: между
        // верхним и нижним HUD остаётся больше воздуха под планеты.
        modifier = modifier.heightIn(min = 50.dp).hudPanel(cut = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HudGlyph(icon, 38.dp)
            Column {
                // [V39-03] Без второй строки подпись читается крупно и ровно:
                // кнопка называется `ФЛОТ`, без дубля `НОСИТЕЛЬ`.
                HudLabel(
                    title.uppercase(),
                    style = if (subtitle.isNullOrBlank()) HudText.Title else HudText.Caption,
                )
                if (!subtitle.isNullOrBlank()) {
                    HudLabel(subtitle.uppercase(), style = HudText.Title)
                }
            }
        }
    }
}

// ---------- Верхняя панель ресурсов ----------

data class ResourceUi(@DrawableRes val icon: Int, val value: String, val tint: Color)

@Composable
fun ResourceBar(
    items: List<ResourceUi>,
    modifier: Modifier = Modifier,
    onSigmaClick: (() -> Unit)? = null,
    /** [V43] `Σ` в светящемся кружке слева от `MTL`. */
    sigma: Boolean = false,
) {
    Row(
        modifier
            .hudPanel(glow = true, shape = HudTabShape)
            .drawBehind {
                val y = size.height - 1.dp.toPx()
                drawLine(
                    Brush.horizontalGradient(listOf(Color.Transparent, HudColors.Accent, Color.Transparent)),
                    Offset(size.width * 0.12f, y),
                    Offset(size.width * 0.88f, y),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            .padding(horizontal = 32.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // [V43] `Σ` в светящемся кружке слева от `MTL`: суммарный склад
        // империи на «СИСТЕМЕ» и «ГАЛАКТИКЕ».
        if (sigma) {
            Box(
                Modifier
                    .size(28.dp)
                    .then(
                        if (onSigmaClick != null) {
                            Modifier.clickable { onSigmaClick() }
                        } else {
                            Modifier
                        },
                    )
                    .drawBehind {
                        drawCircle(HudColors.Accent.copy(alpha = 0.14f), radius = size.minDimension / 2f)
                        drawCircle(
                            color = HudColors.Accent.copy(alpha = 0.75f),
                            radius = size.minDimension / 2f - 1.dp.toPx(),
                            style = Stroke(width = 1.4.dp.toPx()),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) { HudLabel("Σ", style = HudText.Value.copy(color = HudColors.Accent)) }
        } else if (onSigmaClick != null) {
            HudRoundButton(onSigmaClick) { HudLabel("Σ", style = HudText.Caption.copy(color = HudColors.TextPrimary)) }
        }
        items.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudGlyph(r.icon, 24.dp, r.tint)
                HudLabel(r.value, style = HudText.Value)
            }
        }
    }
}

// ---------- Нижняя навигация ----------

/**
 * Ограничитель повторных тапов: принимает не больше одного нажатия за [windowMs].
 * Нужен, чтобы двойной тап по вкладке или подложке модалки не срабатывал дважды.
 *
 * [V29-01] Окно действует отдельно для каждого `key`: быстрый переход между
 * разными вкладками проходит сразу, а второй тап по той же вкладке гасится.
 */
class TapThrottle(private val windowMs: Long = 280L) {
    private val lastAcceptMsByKey = HashMap<String, Long>()

    fun accept(key: String = DEFAULT_KEY): Boolean {
        val now = System.nanoTime() / 1_000_000L
        val last = lastAcceptMsByKey[key] ?: 0L
        if (now - last < windowMs) return false
        lastAcceptMsByKey[key] = now
        // Не держим в памяти давно протухшие ключи.
        if (lastAcceptMsByKey.size > 24) {
            lastAcceptMsByKey.entries.removeAll { now - it.value > windowMs * 4 }
        }
        return true
    }

    private companion object {
        const val DEFAULT_KEY = "default"
    }
}

enum class HudTab(val label: String) { GALAXY("ГАЛАКТИКА"), SYSTEM("СИСТЕМА"), BASE("БАЗА") }

/**
 * Трапеция боковой кнопки дока со скосом к центру.
 * `towardRight = true` — левая кнопка, косая грань справа.
 */
private fun dockTrapezoidShape(towardRight: Boolean): Shape = GenericShape { size, _ ->
    // Скос — 22% ширины кнопки: он читается как трапеция при любом HUD-масштабе.
    val c = size.width * 0.22f
    if (towardRight) {
        moveTo(0f, 0f)
        lineTo(size.width - c, 0f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
    } else {
        moveTo(c, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
    }
    close()
}

/**
 * [V43] Нижний док `СИСТЕМА / ГАЛАКТИКА / БАЗА` строго по концепту:
 * 1) центральный активный Orb 58 dp с двойным циановым кольцом, крупной
 *    иконкой и подписью через 4 dp под кольцом;
 * 2) две боковые скошенные трапеции с иконкой сверху и подписью внизу.
 * Нижний отступ 6 dp держит подпись внутри экрана даже при масштабе HUD 105%.
 */
@Composable
fun NavDock(
    selected: HudTab,
    icons: Map<HudTab, Int>,
    onSelect: (HudTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val others = HudTab.entries.filter { it != selected }
    val ordered = listOf(others[0], selected, others[1])
    // [V29-01] Один тап — один переход по этой вкладке: общее окно на весь док
    // блокировало быстрое переключение между разными вкладками.
    val tapThrottle = remember { TapThrottle() }
    Row(
        modifier.padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        ordered.forEach { tab ->
            if (tab == selected) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(58.dp)
                            .drawBehind {
                                for (i in 1..3) {
                                    drawCircle(
                                        HudColors.Accent.copy(alpha = 0.09f / i),
                                        radius = size.minDimension / 2 + (i * 4).dp.toPx(),
                                    )
                                }
                            }
                            .clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color(0xFF123A5A), HudColors.PanelBottom)))
                            // Внешнее и внутреннее кольца — двойной циановый свет.
                            .border(2.dp, HudColors.Accent, CircleShape)
                            .padding(4.dp)
                            .border(1.dp, HudColors.Accent.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { HudGlyph(icons.getValue(tab), 30.dp, HudColors.Accent) }
                    Spacer(Modifier.height(4.dp))
                    HudLabel(tab.label, style = HudText.Caption.copy(color = HudColors.Accent))
                }
            } else {
                HudPressSurface(
                    onClick = { if (tapThrottle.accept(tab.name)) onSelect(tab) },
                    modifier = Modifier.width(84.dp)
                        .hudPanel(shape = dockTrapezoidShape(towardRight = tab.ordinal < selected.ordinal)),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        HudGlyph(icons.getValue(tab), 26.dp, HudColors.TextSecondary)
                        HudLabel(tab.label, style = HudText.Caption.copy(color = HudColors.TextSecondary))
                    }
                }
            }
        }
    }
}

// ---------- Боковая панель (экран «База») ----------

/** Заголовок: title белым + titleAccent голубым, содержимое прокручивается, footer закреплён внизу. */
@Composable
fun HudSidePanel(
    title: String,
    modifier: Modifier = Modifier,
    titleAccent: String? = null,
    footer: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val heading = buildAnnotatedString {
        append(title.uppercase())
        if (titleAccent != null) {
            append(" · ")
            withStyle(SpanStyle(color = HudColors.Accent)) { append(titleAccent.uppercase()) }
        }
    }
    Column(modifier.hudPanel(cut = 12.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudLabel(heading, style = HudText.Title.copy(fontSize = 18.sp))
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
        if (footer != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                footer()
            }
        }
    }
}

/**
 * Вкладки в ряд: СЛОТЫ / ФЛОТ / ИНФО.
 * [V28-01] `compact` ужимает вертикальный отступ для экрана 800×360.
 */
@Composable
fun HudTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    // [V29-01] Повторный тап по той же вкладке не переключает её второй раз,
    // но другие вкладки остаются доступны сразу.
    val tapThrottle = remember { TapThrottle() }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)) {
        labels.forEachIndexed { i, label ->
            HudPressSurface(
                onClick = { if (i != selected && tapThrottle.accept("tab$i")) onSelect(i) },
                modifier = Modifier.weight(1f)
                    .hudPanel(cut = 7.dp, glow = false, active = i == selected),
                contentAlignment = Alignment.Center,
            ) {
                HudLabel(
                    label.uppercase(),
                    style = HudText.Caption.copy(
                        color = if (i == selected) HudColors.Accent else HudColors.TextSecondary,
                    ),
                    modifier = Modifier.padding(vertical = if (compact) 4.dp else 9.dp),
                )
            }
        }
    }
}

/**
 * Строка списка: иконка, название, подпись, прогресс-бар и содержимое справа
 * (значение или кнопка).
 *
 * [V38-02] `dense` ужимает строку панели построек `БАЗЫ`: иконка `22 dp`,
 * отступы `8/4 dp`, название `12 sp`. В один экран влезает больше слотов.
 */
@Composable
fun HudProgressRow(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    vectorIcon: ImageVector? = null,
    iconTint: Color = HudColors.Accent,
    caption: String? = null,
    progress: Float? = null,
    onClick: (() -> Unit)? = null,
    dense: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    HudPressSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().hudPanel(cut = 7.dp, glow = false),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.padding(
                horizontal = if (dense) 6.dp else 10.dp,
                vertical = if (dense) 4.dp else 6.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (dense) 5.dp else 8.dp),
        ) {
            val glyphSize = if (dense) 20.dp else 24.dp
            if (icon != null) {
                HudGlyph(icon, glyphSize, iconTint)
            } else if (vectorIcon != null) {
                HudGlyph(vectorIcon, glyphSize, iconTint)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (dense) 2.dp else 3.dp)) {
                HudLabel(
                    title.uppercase(),
                    style = HudText.Label.copy(fontSize = if (dense) 12.sp else 13.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (caption != null) {
                    HudLabel(caption.uppercase(), style = HudText.Tiny, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (progress != null) {
                    Box(
                        Modifier.fillMaxWidth().height(4.dp)
                            .background(HudColors.AccentDim.copy(alpha = 0.35f), CircleShape),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight()
                                .background(HudColors.Accent, CircleShape),
                        )
                    }
                }
            }
            trailing?.invoke()
        }
    }
}
