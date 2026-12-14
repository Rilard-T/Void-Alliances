package com.voidalliances.app.ui.hud

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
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
) {
    BasicText(text = text, modifier = modifier, style = style)
}

@Composable
private fun HudLabel(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle,
) {
    BasicText(text = text, modifier = modifier, style = style)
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
    topStart: @Composable () -> Unit = {},
    topCenter: @Composable () -> Unit = {},
    topEnd: @Composable () -> Unit = {},
    bottomStart: @Composable () -> Unit = {},
    bottomCenter: @Composable () -> Unit = {},
    bottomEnd: @Composable () -> Unit = {},
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val scale = constraints.maxHeight / referenceHeight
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
fun HudGlyph(@DrawableRes icon: Int, size: Dp = 24.dp, tint: Color = HudColors.Accent, modifier: Modifier = Modifier) {
    Image(painterResource(icon), null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** Та же иконка, но из библиотеки `ImageVector` (`VisorIcons`). */
@Composable
fun HudGlyph(imageVector: ImageVector, size: Dp = 24.dp, tint: Color = HudColors.Accent, modifier: Modifier = Modifier) {
    Image(imageVector, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

// ---------- Кнопки и чипы ----------

/** Широкая кнопка 64×46. badge — цвет точки, badgeText — число или «!» в кружке. */
@Composable
fun HudIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Color? = null,
    badgeText: String? = null,
    active: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.size(width = 64.dp, height = 46.dp)
            .hudPanel(cut = 8.dp, active = active)
            .clickable(onClick = onClick),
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
    Box(
        modifier.size(28.dp).clip(CircleShape)
            .background(HudColors.PanelBottom)
            .border(1.dp, HudColors.AccentDim, CircleShape)
            .clickable(onClick = onClick),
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
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    val label = buildAnnotatedString {
        append(text.uppercase())
        if (accent != null) {
            append(" ")
            withStyle(SpanStyle(color = HudColors.Warning)) { append(accent.uppercase()) }
        }
    }
    val base = if (compact) HudText.Caption else HudText.Label
    val pad = if (compact) PaddingValues(horizontal = 12.dp, vertical = 5.dp)
    else PaddingValues(horizontal = 18.dp, vertical = 12.dp)
    Box(
        modifier.hudPanel(cut = 7.dp, glow = active, active = active).then(clickMod).padding(pad),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            leading?.invoke()
            HudLabel(
                text = label,
                style = base.copy(color = if (active) HudColors.Accent else HudColors.TextPrimary),
            )
        }
        if (badge != null) {
            Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(badge, CircleShape))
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
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier.hudPanel(cut = 9.dp).then(clickMod).padding(horizontal = 14.dp, vertical = 8.dp),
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

/** Узкая статусная полоса, например «ВАРП-МАЯК · АКТИВЕН». */
@Composable
fun HudStatusStrip(text: String, modifier: Modifier = Modifier, color: Color = HudColors.Accent) {
    Row(
        modifier.hudPanel(cut = 6.dp, active = true).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        HudLabel(text.uppercase(), style = HudText.Caption.copy(color = color))
    }
}

/** Карточка флота: иконка + подпись «ФЛОТ» + название. */
@Composable
fun HudFleetCard(
    title: String,
    subtitle: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.hudPanel(cut = 9.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HudGlyph(icon, 40.dp)
        Column {
            HudLabel(title.uppercase(), style = HudText.Caption)
            HudLabel(subtitle.uppercase(), style = HudText.Title)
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
    // [V29-01] Один тап — один переход по этой вкладке.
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
                Column(
                    Modifier.width(84.dp)
                        .hudPanel(shape = dockTrapezoidShape(towardRight = tab.ordinal < selected.ordinal))
                        .clickable { if (tapThrottle.accept(tab.name)) onSelect(tab) }
                        .padding(top = 8.dp, bottom = 7.dp),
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
            Box(
                Modifier.weight(1f)
                    .hudPanel(cut = 7.dp, glow = false, active = i == selected)
                    .clickable { if (i != selected && tapThrottle.accept("tab$i")) onSelect(i) }
                    .padding(vertical = if (compact) 4.dp else 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                HudLabel(
                    label.uppercase(),
                    style = HudText.Caption.copy(color = if (i == selected) HudColors.Accent else HudColors.TextSecondary),
                )
            }
        }
    }
}

/** Строка списка: иконка, название, подпись, прогресс-бар и содержимое справа (значение или кнопка). */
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
    trailing: (@Composable () -> Unit)? = null,
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier.fillMaxWidth().hudPanel(cut = 7.dp, glow = false).then(clickMod)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            HudGlyph(icon, 26.dp, iconTint)
        } else if (vectorIcon != null) {
            HudGlyph(vectorIcon, 26.dp, iconTint)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            HudLabel(title.uppercase(), style = HudText.Label.copy(fontSize = 13.sp))
            if (caption != null) HudLabel(caption.uppercase(), style = HudText.Tiny)
            if (progress != null) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(HudColors.AccentDim.copy(alpha = 0.35f), CircleShape)) {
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
