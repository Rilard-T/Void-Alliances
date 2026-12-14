# HUD_DESIGN_GUIDE v2.1 — органы управления как на концепте

Положи в репозиторий (`docs/HUD_DESIGN_GUIDE.md`, заменив старую версию). Отправляй агенту промпты из раздела 5 **по одному**.

**Область работы: только органы управления (HUD) поверх карты.** Карту, планеты, события, корабли и космический фон не трогать, их делают отдельно.

> Код написан без компиляции. Если не соберётся, пришли текст ошибки — поправим.

---

## 1. Главная идея: 1 dp в коде = 1 пиксель концепта

Концепты нарисованы на экране высотой 640 px. `HudOverlay` сам подгоняет масштаб к высоте экрана через `LocalDensity`, поэтому **все размеры в коде (dp и sp) соответствуют пикселям концепта** (системный `fontScale` фиксируется в `1f`, чтобы крупный шрифт телефона не ломал раскладку HUD).

Если на телефоне всё мелковато, у `HudOverlay` есть параметр `referenceHeight` (по умолчанию `640f`). Меньшее значение (например, `560f`) увеличивает весь HUD пропорционально.

### Масштаб HUD (`85% / 95% / 105%`)

В `НАСТРОЙКИ → ИНТЕРФЕЙС И ЗВУК` три пресета: `КОМПАКТНЫЙ (85%)`, `СТАНДАРТ (95%)` (по умолчанию), `КРУПНЫЙ (105%)`. Выбор хранится в `SharedPreferences` (`HudScalePrefs`) и передаётся в `HudOverlay(userScale = …)`, который умножает базовый масштаб на `0.85…1.05`. Порог читаемости: шрифт не ниже 10–11 sp, зоны нажатия ключевых кнопок — не ниже 44 dp. Карта и 3D-сцена не масштабируются.

Модалки: `СЛОТЫ КОЛОНИИ` — до 560 dp шириной с плотной шапкой.

## 2. Жёсткие правила для агента

1. Только Jetpack Compose (2D). Никаких новых библиотек и зависимостей.
2. Не менять: карту, фон, планеты, события, корабли, игровую логику, `core`, модели данных, навигацию.
3. Все обработчики нажатий, данные и переходы сохранять как есть. Новые функции не добавлять, существующие не удалять.
4. Панели, кнопки, чипы только через `Modifier.hudPanel(...)` и компоненты из `HudWidgets.kt`. Нельзя рисовать свои панели голыми `Box` с цветом.
5. Размеры (dp/sp) задавать числами из этого гайда. Своих чисел не придумывать.
6. Иконки только векторные drawable (viewport 24, линейный стиль, штрих 1.8, цвет задаётся кодом через tint). Не эмодзи и не текстовые символы.
7. Один промпт = одна задача. После каждой: `gradle test` и `gradle -p androidApp compileDebugKotlin` (без `clean`, без `--offline`, `assembleDebug` не запускать согласно `AGENTS.md`), затем обновить `PROJECT_STATUS.md`.
8. Если чего-то не хватает, сделать заглушку и написать об этом в отчёте.
9. Учитывать вырез камеры (`WindowInsets.displayCutout`) во внешнем контейнере `HudOverlay` до подмены `LocalDensity`, чтобы левый и правый края HUD не попадали под фронтальную камеру.

## 3. Спецификация по концептам (в пикселях концепта, экран 640 высотой)

Общий стиль: панели тёмно-синие полупрозрачные, срез **всех четырёх углов** около 8 px, рамка 1 px голубая, мягкое свечение. Заглавные буквы с разрежением. Имена («ECHO · Эгида») пишутся в обычном регистре.

### Общие элементы (на всех экранах)

| Элемент | Размер и вид | Положение |
|---|---|---|
| Карточка игрока | ≈250×50; слева значок меню (сетка 3×3, 20 px), две строки: имя 20sp SemiBold белым и подпись 12sp капсом приглушённым; справа эмблема 26 px | левый верх, отступ 24 |
| Панель ресурсов | высота ≈52; **сужается книзу** (трапеция), слева круглая кнопка Σ 28 px, затем 4 пары «иконка 24 + значение 20sp SemiBold»; под панелью по центру светящаяся линия | верх по центру, **вплотную к верхнему краю** |
| Кнопки сверху справа | 64×46, срез 8, иконка 24; красная точка 10 px справа вверху у науки и журнала (числа на кнопках, если они есть в игре, в оранжевом кружке) | правый верх, зазор 6 |
| «ОПЕРАЦИИ · 2» | ≈165×49, текст 15sp белый, цифра **оранжевая**, оранжевая точка в углу; раскрытая панель — **440–500 dp** шириной, до **250 dp** высотой со скроллом | **верх**, сразу под карточкой игрока (topStart); левый низ свободен под «ВАРП-МАЯК» |
| Нижняя навигация | вкладка 84×64, срезаны только верхние углы, иконка 28 + подпись 12sp внутри; **активная в центре**: круг 96 с двойным кольцом, свечением, иконка 44 | низ по центру, **вплотную к нижнему краю** |
| Карточка «ФЛОТ» | ≈170×95, подпись «ФЛОТ» 12sp слева внизу | правый низ |

Порядок вкладок: активная всегда в центре. Система: Галактика · **Система** · База. База: Галактика · **База** · Система. Галактика: Система · **Галактика** · База.

### Экран «Система»
Подпись в карточке: «Система · SOL». Справа вверху 4 кнопки: задачи, наука (красная точка), журнал (красная точка), настройки. Сверху под карточкой игрока «Операции · N». Внизу слева «ВАРП-МАЯК» (статус системы). Справа внизу «Флот». Ресурсы суммарные по империи.

### Экран «База»
Подпись: «База · Helios Prime». Ресурсы показывают **планету** (в концепте 42K / 5.4K / 1.7K / 319), Σ переключает на суммарные. Сверху под карточкой игрока чип «Операции · N»; слева внизу осталась только квадратная кнопка с гаечным ключом (48×48, реестр слотов). Карточки «Флот» нет. **Справа панель** шириной **38–40% экрана** (≈320 dp на 800×360, `HudLayoutSpec.ownPlanetDrawerFraction`), высотой строго в безопасной зоне между верхним и нижним HUD, прижата к правому краю:

- заголовок «HELIOS PRIME · ШТАБ УР. 4» (18sp, часть «ШТАБ УР. 4» голубая);
- три вкладки в ряд: СЛОТЫ (активная) / ФЛОТ / ИНФО;
- два чипа в ряд: «Добыча: +1525/ч» и «Склад: 42.0K» (с иконками);
- список построек (`HudProgressRow`, плотные строки: 5–6 сразу): слева иконка 24, название 13sp капсом («ШАХТА МЕТАЛЛА · УР. 6»), под ним одна строка `ДОСТР. 01:24 · ВЫРАБОТКА` и тонкий прогресс-бар (4 px), справа компактная кнопка `УСКОРИТЬ` или `УЛУЧШИТЬ` (высота ≥ 26 dp, те же обработчики);
- пустой слот: «+ Пустой слот»;
- нижняя строка: две квадратные иконки-кнопки (молния, прицел).

### Экран «Галактика»
Подпись: «Галактика · Сектор Orion». Под карточкой игрока три фильтра-чипа (компактные): КОСМОС (активный), АЛЬЯНСЫ, АКТИВНОСТЬ. Справа вверху 6 кнопок: задачи, наука, журнал, поиск, закладка, настройки (красная точка). Внизу слева «ДОМ» (кнопка со стрелкой навигации) и «Операции · 2» в один ряд. Справа внизу «Флот».

## 4. Готовый код

Во всех файлах замени `REPLACE` в `package` на реальный пакет `androidApp`. Если в проекте нет `material3`, замени `Text` на `BasicText` из `androidx.compose.foundation.text` (через приватный helper `HudLabel`, не добавляя новых зависимостей).

### 4.1 `ui/hud/HudTheme.kt`

```kotlin
package REPLACE.ui.hud

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object HudColors {
    val PanelTop = Color(0xCC0C1D31)
    val PanelBottom = Color(0xCC060F1B)
    val Accent = Color(0xFF5BD1FF)
    val AccentDim = Color(0xFF2B6F94)
    val TextPrimary = Color(0xFFE6F4FF)
    val TextSecondary = Color(0xFF8FB3C9)
    val Warning = Color(0xFFFFA726)
    val Alert = Color(0xFFFF4D4D)
}

// Когда добавишь шрифт (Exo 2 / Play) в res/font, замени на FontFamily(Font(R.font....))
val HudFont: FontFamily = FontFamily.SansSerif

object HudText {
    val Title = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, color = HudColors.TextPrimary,
    )
    val Value = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, color = HudColors.TextPrimary,
    )
    val Label = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 15.sp, letterSpacing = 1.2.sp, color = HudColors.TextPrimary,
    )
    val Caption = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, letterSpacing = 1.2.sp, color = HudColors.TextSecondary,
    )
    val Tiny = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 10.sp, letterSpacing = 1.sp, color = HudColors.TextSecondary,
    )
}
```

### 4.2 `ui/hud/HudPanel.kt`

```kotlin
package REPLACE.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Трапеция, сужающаяся книзу (панель ресурсов). */
val HudTabShape: Shape = GenericShape { size, _ ->
    val s = size.height * 0.35f
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - s, size.height)
    lineTo(s, size.height)
    close()
}

/** Вкладка нижней навигации: скошены только верхние углы. */
fun hudTopCutShape(cut: Dp): Shape =
    CutCornerShape(topStart = cut, topEnd = cut, bottomEnd = 0.dp, bottomStart = 0.dp)

/** Панель HUD: срезанные углы, градиентная заливка, тонкая рамка, мягкое свечение. */
fun Modifier.hudPanel(
    cut: Dp = 8.dp,
    glow: Boolean = true,
    active: Boolean = false,
    shape: Shape = CutCornerShape(cut),
): Modifier {
    val edge = if (active) HudColors.Accent else HudColors.AccentDim
    return this
        .drawBehind {
            if (glow) {
                val outline = shape.createOutline(size, layoutDirection, this)
                if (outline is Outline.Generic) {
                    val k = if (active) 2f else 1f
                    for (i in 1..4) {
                        drawPath(
                            outline.path,
                            HudColors.Accent.copy(alpha = 0.05f * k / i),
                            style = Stroke(width = (i * 3).dp.toPx()),
                        )
                    }
                }
            }
        }
        .clip(shape)
        .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)))
        .border(
            1.dp,
            Brush.linearGradient(listOf(edge, HudColors.AccentDim.copy(alpha = 0.5f), edge)),
            shape,
        )
}
```

### 4.3 `ui/hud/HudWidgets.kt`

```kotlin
package REPLACE.ui.hud

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    BoxWithConstraints(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
        val scale = constraints.maxHeight / referenceHeight
        CompositionLocalProvider(LocalDensity provides Density(scale, 1f)) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().padding(24.dp)) {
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

/** Иконка с заданным цветом. */
@Composable
fun HudGlyph(@DrawableRes icon: Int, size: Dp = 24.dp, tint: Color = HudColors.Accent, modifier: Modifier = Modifier) {
    Image(painterResource(icon), null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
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
                Text(badgeText, style = HudText.Tiny.copy(color = Color.Black))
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
            Text(label, style = base.copy(color = if (active) HudColors.Accent else HudColors.TextPrimary))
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
            Text(title, style = HudText.Title)
            Text(subtitle.uppercase(), style = HudText.Caption)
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
        Text(text.uppercase(), style = HudText.Caption.copy(color = color))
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
            Text(title.uppercase(), style = HudText.Caption)
            Text(subtitle.uppercase(), style = HudText.Title)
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
        if (onSigmaClick != null) {
            HudRoundButton(onSigmaClick) { Text("Σ", style = HudText.Caption.copy(color = HudColors.TextPrimary)) }
        }
        items.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudGlyph(r.icon, 24.dp, r.tint)
                Text(r.value, style = HudText.Value)
            }
        }
    }
}

// ---------- Нижняя навигация ----------

enum class HudTab(val label: String) { GALAXY("ГАЛАКТИКА"), SYSTEM("СИСТЕМА"), BASE("БАЗА") }

/** Активная вкладка всегда в центре, две остальные по бокам. */
@Composable
fun NavDock(
    selected: HudTab,
    icons: Map<HudTab, Int>,
    onSelect: (HudTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val others = HudTab.entries.filter { it != selected }
    val ordered = listOf(others[0], selected, others[1])
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        ordered.forEach { tab ->
            if (tab == selected) {
                Column(
                    Modifier.padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier.size(96.dp)
                            .drawBehind {
                                for (i in 1..5) {
                                    drawCircle(
                                        HudColors.Accent.copy(alpha = 0.10f / i),
                                        radius = size.minDimension / 2 + (i * 5).dp.toPx(),
                                    )
                                }
                            }
                            .clip(CircleShape)
                            .background(Brush.radialGradient(listOf(Color(0xFF123A5A), HudColors.PanelBottom)))
                            .border(2.dp, HudColors.Accent, CircleShape)
                            .padding(7.dp)
                            .border(1.dp, HudColors.Accent.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { HudGlyph(icons.getValue(tab), 44.dp) }
                    Text(tab.label, style = HudText.Caption.copy(color = HudColors.Accent))
                }
            } else {
                Column(
                    Modifier.width(84.dp)
                        .hudPanel(shape = hudTopCutShape(12.dp))
                        .clickable { onSelect(tab) }
                        .padding(top = 10.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HudGlyph(icons.getValue(tab), 28.dp, HudColors.TextSecondary)
                    Text(tab.label, style = HudText.Caption)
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
        Text(heading, style = HudText.Title.copy(fontSize = 18.sp))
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

/** Вкладки в ряд: СЛОТЫ / ФЛОТ / ИНФО. */
@Composable
fun HudTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f)
                    .hudPanel(cut = 7.dp, glow = false, active = i == selected)
                    .clickable { onSelect(i) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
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
    caption: String? = null,
    progress: Float? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().hudPanel(cut = 7.dp, glow = false).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) HudGlyph(icon, 26.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title.uppercase(), style = HudText.Label.copy(fontSize = 13.sp))
            if (caption != null) Text(caption.uppercase(), style = HudText.Tiny)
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
```

## 5. Промпты для агента (по одному!)

### Промпт A. Обновить компоненты (выполнить первым)

```text
Прочитай docs/HUD_DESIGN_GUIDE.md (версия 2.1). Работаем только с органами управления; карту, фон,
планеты, события и корабли не трогаем.
1) Полностью замени содержимое ui/hud/HudTheme.kt, HudPanel.kt и HudWidgets.kt кодом из разделов
   4.1–4.3 дословно. Замени REPLACE в package на реальный пакет. Если в проекте нет material3,
   используй BasicText из androidx.compose.foundation.text (как в текущей реализации HudLabel),
   не добавляя новых зависимостей.
2) В HudWidgets.kt больше нет SpaceBackground, PlanetSphere, SystemOrbitView и OrbitBody. Если эти вызовы
   или любые прежние правки фона карты есть в экранах или HudPreview.kt, убери/поправь их.
3) Удали все прежние обёртки HudScaled(...): масштаб теперь внутри HudOverlay.
4) Поправь вызовы во всех экранах под новые сигнатуры: PlayerCard(title, subtitle, leading, trailing),
   HudChip(text, accent = ...), ResourceBar(items, onSigmaClick), NavDock, HudIconButton.
Выполни gradle test и gradle -p androidApp compileDebugKotlin (без clean и --offline), обнови
PROJECT_STATUS.md, перечисли изменённые файлы. Ничего лишнего не добавляй.
```

### Промпт B. Иконки

```text
Создай векторные drawable в res/drawable (viewport 24x24, линейный стиль, штрих 1.8, скруглённые
концы, цвет #FFFFFF, цвет задаётся кодом): ic_menu_grid (сетка 3×3 точки), ic_emblem (щит с крыльями),
ic_tasks (планшет с галочками), ic_science (атом), ic_codex (книга), ic_settings (шестерёнка),
ic_search (лупа), ic_bookmark (закладка), ic_home_arrow (стрелка навигации), ic_wrench (гаечный ключ),
ic_nav_galaxy (спираль), ic_nav_system (орбиты вокруг точки), ic_nav_base (ракета),
ic_metal (слиток), ic_fuel (канистра), ic_crystal (кристалл), ic_core (кольцо с точкой),
ic_fleet (корабль), ic_pickaxe (кирка), ic_box (ящик), ic_bolt (молния), ic_target (прицел).
Если какие-то иконки уже есть в таком стиле, оставь их; примитивные заглушки замени.
Выполни gradle test и gradle -p androidApp compileDebugKotlin, обнови PROJECT_STATUS.md.
```

### Промпт C. Экран «Система»

```text
Прочитай docs/HUD_DESIGN_GUIDE.md (раздел 3 и код в разделе 4). Карту и фон не трогать.
Найди экран «Система» и приведи оформление ВСЕГО его HUD к HudOverlay(...) из v2.1. Данные и обработчики
сохрани, новых функций не добавляй, существующих не убирай.
- topStart: Column(spacedBy 8.dp): PlayerCard(title = "ECHO · Эгида", subtitle = "Система · SOL",
  leading = ic_menu_grid 20.dp, trailing = ic_emblem 26.dp) и HudChip("Империя · 4");
- topCenter: ResourceBar(items = текущие 4 ресурса, onSigmaClick = существующий переключатель если он есть, иначе null);
- topEnd: Row(spacedBy 6.dp) из HudIconButton по одному на каждую существующую верхнюю кнопку,
  порядок: задачи, наука (badge = Alert), журнал (badge = Alert), настройки; для остальных существующих
  кнопок (1x, таймер, ОТЛ и т.д.) используй HudChip(compact = true) во втором ряду (Column из двух Row),
  чтобы ничего не перекрывалось и не было прокрутки;
- bottomStart: не дублируй «Операции · N» и «Варп-маяк» поверх старого ActiveOperationsHud —
  либо переведи сам ActiveOperationsHud на HudChip("Операции ·", accent = "N", badge = Warning) и
  HudStatusStrip, либо перенеси их в bottomStart внутри HudOverlay и убери дубль из нижнего слоя;
- bottomCenter: NavDock(selected = SYSTEM);
- bottomEnd: HudFleetCard("Флот", "Носитель").
Размеры (dp/sp) не менять и не придумывать, они заданы в компонентах.
Выполни gradle test и gradle -p androidApp compileDebugKotlin, обнови PROJECT_STATUS.md.
```

### Промпт D. Экран «База»

```text
Прочитай docs/HUD_DESIGN_GUIDE.md (раздел 3, «Экран База», и код в разделе 4). Планету и слоты на ней не трогать.
HUD экрана «База» собери в HudOverlay(...):
- topStart: PlayerCard("ECHO · Эгида", "База · Helios Prime", leading/trailing как на «Система»);
- topCenter: ResourceBar (ресурсы планеты, Σ переключает на суммарные, если в игре это есть);
- topEnd: один ряд из 4 основных HudIconButton (задачи, наука, журнал, настройки), без второго ряда кнопок,
  чтобы не конфликтовать по высоте с HudSidePanel;
- bottomStart: Row(spacedBy 8.dp): HudChip("Операции ·", accent = "N", badge = Warning) и HudIconButton(ic_wrench)
  размером Modifier.size(46.dp) (без дублирования со старым ActiveOperationsHud);
- bottomCenter: NavDock(selected = BASE);
- bottomEnd: HudSidePanel(Modifier.width(360.dp).heightIn(max = 470.dp), title = "Helios Prime",
  titleAccent = "Штаб ур. 4", footer = { две квадратные HudIconButton (ic_bolt, ic_target) Modifier.size(40.dp) })
  внутри по порядку:
  1) HudTabs(listOf("Слоты","Флот","Инфо"), selected, onSelect) с существующим состоянием;
  2) Row(spacedBy 8.dp): HudChip(compact = true, leading = ic_pickaxe, text = «Добыча: +N/ч») и
     HudChip(compact = true, leading = ic_box, text = «Склад: N») с Modifier.weight(1f);
  3) для каждой постройки HudProgressRow(title = «Шахта металла · ур. 6», icon = её иконка,
     progress = прогресс постройки или null, caption = «Строится: HH:MM:SS» если строится,
     trailing = значение «+480/ч» (Text/HudLabel, HudText.Label) либо HudChip(active = true, compact = true,
     text = «Ускорить · 4 VC» / «Улучшить · 12K MTL», onClick = существующий));
  4) пустой слот: HudChip("+ Пустой слот") на всю ширину.
Данные брать из текущего состояния базы. Выполни gradle test и gradle -p androidApp compileDebugKotlin,
обнови PROJECT_STATUS.md.
```

### Промпт E. Экран «Галактика»

```text
Прочитай docs/HUD_DESIGN_GUIDE.md (раздел 3, «Экран Галактика»). Карту звёзд не трогать.
HUD собрать в HudOverlay(...):
- topStart: Column(spacedBy 8.dp): PlayerCard("ECHO · Эгида", "Галактика · Сектор Orion", leading/trailing как
  на «Система») и Row(spacedBy 8.dp) из трёх HudChip(compact = true): Космос (active = выбранный), Альянсы, Активность
  (существующее состояние фильтра);
- topCenter: ResourceBar как раньше;
- topEnd: Row(spacedBy 6.dp) HudIconButton: задачи, наука, журнал, поиск, закладка, настройки (badge = Alert у настроек);
- bottomStart: Row(spacedBy 8.dp): HudChip(leading = ic_home_arrow, text = "Дом") и
  HudChip("Операции ·", accent = "N", badge = Warning) (без дублирования со старым ActiveOperationsHud);
- bottomCenter: NavDock(selected = GALAXY);
- bottomEnd: HudFleetCard("Флот", "Носитель").
Выполни gradle test и gradle -p androidApp compileDebugKotlin, обнови PROJECT_STATUS.md.
```

## 6. Проверка результата (после каждого промпта)

1. Карточка игрока: значок меню слева, эмблема справа, имя крупнее подписи.
2. Панель ресурсов вплотную к верхнему краю, сужается книзу, слева круглая Σ, снизу светящаяся линия.
3. Кнопки справа вверху широкие (шире высоты), красные точки только у науки и журнала.
4. «Операции · N»: цифра оранжевая, остальное белое, оранжевая точка в углу, без дублирования со старым слоем.
5. Нижняя навигация вплотную к нижнему краю, активная вкладка в центре большим кругом, подписи внутри вкладок.
6. Левый и правый края HUD не обрезаются вырезом фронтальной камеры (`displayCutout`), ничего не перекрывается, карта выглядит как раньше.