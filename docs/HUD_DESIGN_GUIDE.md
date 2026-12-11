# HUD_DESIGN_GUIDE — как сделать интерфейс как на концепте

**Область работы: только органы управления (HUD) поверх карты.** Карта системы, планеты, события-ромбы и корабли уже работают и не трогаются на шагах 1–5. Компоненты `PlanetSphere`, `SpaceBackground` и `SystemOrbitView` из кода ниже подключать к существующей карте **не нужно**, они оставлены на будущее или для изолированных превью.

Положи файл в репозиторий (`docs/HUD_DESIGN_GUIDE.md`). Дальше отправляй агенту промпты из раздела 5 **по одному**, после каждого проверяй результат (раздел 6).

Почему так: слабые модели хуже справляются с абстрактным «нарисуй как на референсе» без точных параметров. Поэтому весь базовый слой здесь задан **текстом, токенами и готовым кодом**. Агенту остаётся аккуратно создать компоненты и подключить их к существующим экранам без ломки логики.

> Код написан без компиляции. Если что-то не собирается, пришли текст ошибки — поправим.

---

## 1. Что такое «стиль концепта» (одним абзацем)

Тёмный космос с туманностью и звёздами. Поверх него полупрозрачные тёмно-синие панели со **скошенными углами**, тонкой голубой рамкой (градиент) и мягким голубым свечением. Акцентный цвет — холодный голубой. Шрифт — заглавные буквы с разрежением, технологичный. Планеты — объёмные шары с подсветкой с одной стороны и тонким ободком атмосферы. Орбиты — тонкие полупрозрачные эллипсы. Оранжевая и красная точки — только индикаторы уведомлений.

## 2. Жёсткие правила для агента

1. Только Jetpack Compose (2D) для слоя HUD. Никакого 3D, OpenGL, SurfaceView, новых библиотек и зависимостей.
2. Не менять игровую логику, модуль `core`, модели данных и навигацию. Менять только внешний вид (слой HUD в `androidApp`).
3. Карту (орбиты, планеты, события, корабли, фон) в рамках промптов 1–5 не трогать: менять только слой органов управления поверх неё.
4. Панели, кнопки, чипы — только через `Modifier.hudPanel(...)` и компоненты из `HudWidgets.kt`. Не рисовать их голыми `Box` с `background(Color.Black)`.
5. Все обработчики нажатий, данные и переходы сохранять как есть. Новые функции не добавлять, существующие не удалять.
6. Иконки — векторные drawable из `res/drawable`. Не использовать эмодзи и текстовые символы вместо иконок (исключение — явные текстовые режимы вроде `1x` / `ОТЛ` внутри `content` кнопки, где так указано в промпте).
7. Один промпт = одна задача. После каждой: `gradle clean test --offline` и `gradle -p androidApp clean assembleDebug --offline` (либо точный локальный аналог, если окружение ограничивает объём кэшей), потом обновить `PROJECT_STATUS.md`.
8. Если чего-то не хватает (иконка, ресурс), сделать заглушку и написать об этом в отчёте, а не придумывать своё оформление.
9. Всегда учитывать безопасные зоны / вырезы (`safeDrawingPadding` / `displayCutout`) в ландшафтной ориентации, чтобы края HUD не прилипали к вырезам экрана или краям вьюпорта.

## 3. Токены дизайна

Цвета (примерные, снято с концепта):

| Назначение | Значение |
|---|---|
| Фон космоса | `#040913` |
| Панель (верх → низ) | `#0E2238` → `#07121F`, прозрачность 85% |
| Акцент (голубой) | `#5BD1FF` |
| Приглушённый акцент (рамки) | `#2B6F94` |
| Текст основной | `#E6F4FF` |
| Текст вторичный | `#8FB3C9` |
| Уведомление | оранжевый `#FFA726`, красный `#FF4D4D` |
| Солнце | `#FFC46B` |

Размеры: срез угла панелей 8–14 dp; кнопка-иконка 40–44 dp; рамка 1 dp; отступы внутри панелей 16×8 dp; активная вкладка нижней навигации 64 dp, остальные 46 dp.

Шрифт: заглавные, `letterSpacing` 1–1.2 sp. Для кириллицы подойдут Exo 2 или Play (Google Fonts), положить в `res/font`. Пока шрифта нет, используется `FontFamily.SansSerif`.

## 4. Готовый код

Во всех файлах замени `REPLACE` в `package` на реальный пакет `androidApp` (например `com.example.voidalliances`), а `Text` импортируй из того Material, который уже используется в проекте. Проверь, чтобы имена новых типов (`HudColors`, `HudFont`, `HudText`, `hudPanel`, `HudOverlay`, `NavDock` и др.) не конфликтовали с уже существующими в проекте.

### 4.1 `ui/hud/HudTheme.kt`

```kotlin
package REPLACE.ui.hud

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object HudColors {
    val SpaceDeep = Color(0xFF040913)
    val PanelTop = Color(0xD90E2238)
    val PanelBottom = Color(0xD907121F)
    val Accent = Color(0xFF5BD1FF)
    val AccentDim = Color(0xFF2B6F94)
    val TextPrimary = Color(0xFFE6F4FF)
    val TextSecondary = Color(0xFF8FB3C9)
    val Warning = Color(0xFFFFA726)
    val Alert = Color(0xFFFF4D4D)
    val Sun = Color(0xFFFFC46B)
}

// Когда добавишь шрифт в res/font, замени на FontFamily(Font(R.font.exo2_regular), ...)
val HudFont: FontFamily = FontFamily.SansSerif

object HudText {
    val Value = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, color = HudColors.TextPrimary,
    )
    val Title = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp, letterSpacing = 0.5.sp, color = HudColors.TextPrimary,
    )
    val Label = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, letterSpacing = 1.2.sp, color = HudColors.TextSecondary,
    )
    val Caption = TextStyle(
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun cutPath(size: Size, c: Float) = Path().apply {
    moveTo(c, 0f); lineTo(size.width - c, 0f); lineTo(size.width, c)
    lineTo(size.width, size.height - c); lineTo(size.width - c, size.height)
    lineTo(c, size.height); lineTo(0f, size.height - c); lineTo(0f, c); close()
}

/** Панель в стиле HUD: скошенные углы, градиентная заливка, рамка и свечение. */
fun Modifier.hudPanel(
    cut: Dp = 12.dp,
    glow: Boolean = true,
    active: Boolean = false,
): Modifier {
    val shape = CutCornerShape(cut)
    val edge = if (active) HudColors.Accent else HudColors.AccentDim
    return this
        .drawBehind {
            if (glow) {
                val path = cutPath(size, cut.toPx())
                for (i in 1..4) {
                    drawPath(
                        path,
                        HudColors.Accent.copy(alpha = 0.10f / i),
                        style = Stroke(width = (i * 3).dp.toPx()),
                    )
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ---------- Фон ----------

private class Star(val x: Float, val y: Float, val r: Float, val a: Float)

/** Звёздное небо с туманностью. Звёзды генерируются один раз (seed), без анимации. */
@Composable
fun SpaceBackground(
    modifier: Modifier = Modifier,
    seed: Int = 7,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val stars = remember(seed) {
        val rnd = Random(seed)
        List(220) { Star(rnd.nextFloat(), rnd.nextFloat(), 0.4f + rnd.nextFloat() * 1.2f, 0.25f + rnd.nextFloat() * 0.75f) }
    }
    Box(modifier.fillMaxSize().background(HudColors.SpaceDeep)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0x552B5C9E), Color.Transparent),
                    center = Offset(size.width * 0.8f, size.height * 0.25f),
                    radius = size.width * 0.45f,
                ),
            )
            drawRect(
                Brush.radialGradient(
                    listOf(Color(0x44163B6E), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.75f),
                    radius = size.width * 0.4f,
                ),
            )
            stars.forEach { s ->
                drawCircle(Color.White.copy(alpha = s.a), s.r.dp.toPx(), Offset(s.x * size.width, s.y * size.height))
            }
        }
        content()
    }
}

// ---------- Планета ----------

/** Объёмный шар: подсветка слева-сверху, тень справа-снизу, ободок атмосферы, внешнее свечение. */
@Composable
fun PlanetSphere(base: Color, diameter: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(diameter)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(
            Brush.radialGradient(listOf(base.copy(alpha = 0.35f), Color.Transparent), center = c, radius = r * 1.5f),
            radius = r * 1.5f, center = c,
        )
        drawCircle(
            Brush.radialGradient(
                0f to lerp(base, Color.White, 0.35f),
                0.55f to base,
                1f to lerp(base, Color.Black, 0.75f),
                center = Offset(this.size.width * 0.35f, this.size.height * 0.3f),
                radius = r * 1.3f,
            ),
            radius = r, center = c,
        )
        drawCircle(HudColors.Accent.copy(alpha = 0.4f), radius = r, center = c, style = Stroke(1.dp.toPx()))
    }
}

// ---------- Кнопки и чипы ----------

/** Квадратная кнопка. badge — цвет точки уведомления, badgeText — число или «!» в кружке. */
@Composable
fun HudIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Color? = null,
    badgeText: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.size(40.dp).hudPanel(cut = 8.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (badgeText != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(2.dp)
                    .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
                    .background(badge ?: HudColors.Warning, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(badgeText, style = HudText.Caption.copy(color = Color.Black, fontSize = 9.sp))
            }
        } else if (badge != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(8.dp).background(badge, CircleShape))
        }
    }
}

/** Текстовая плашка, например «ОПЕРАЦИИ · 2». */
@Composable
fun HudChip(
    text: String,
    modifier: Modifier = Modifier,
    badge: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(modifier.hudPanel(cut = 10.dp).then(clickMod).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(text.uppercase(), style = HudText.Label.copy(color = HudColors.Accent))
        if (badge != null) {
            Box(Modifier.align(Alignment.TopEnd).size(7.dp).background(badge, CircleShape))
        }
    }
}

// ---------- Карточки и панели ----------

/** Карточка игрока: круглый аватар с буквой и две строки текста. */
@Composable
fun PlayerCard(
    initial: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier.hudPanel(cut = 12.dp).then(clickMod).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(34.dp).border(1.5.dp, HudColors.Accent, CircleShape), contentAlignment = Alignment.Center) {
            Text(initial.take(1).uppercase(), style = HudText.Value.copy(color = HudColors.Accent))
        }
        Column {
            Text(title, style = HudText.Title.copy(fontSize = 15.sp))
            Text(subtitle.uppercase(), style = HudText.Caption)
        }
    }
}

/** Узкая статусная полоса, например «ВАРП-МАЯК · АКТИВЕН». */
@Composable
fun HudStatusStrip(text: String, modifier: Modifier = Modifier, color: Color = HudColors.Accent) {
    Row(
        modifier.hudPanel(cut = 8.dp, active = true).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(text.uppercase(), style = HudText.Label.copy(color = color))
    }
}

/** Карточка флота: иконка + две строки. */
@Composable
fun HudFleetCard(
    title: String,
    subtitle: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.hudPanel(cut = 12.dp).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(30.dp), colorFilter = ColorFilter.tint(HudColors.Accent))
        Column {
            Text(title.uppercase(), style = HudText.Caption)
            Text(subtitle.uppercase(), style = HudText.Value)
        }
    }
}

/** Боковая панель с заголовком (например, слоты постройки на экране «База»). */
@Composable
fun HudSidePanel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.hudPanel(cut = 14.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title.uppercase(), style = HudText.Title)
        content()
    }
}

/** Вкладки в ряд: СЛОТЫ / ФЛОТ / ИНФО. */
@Composable
fun HudTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f)
                    .hudPanel(cut = 8.dp, glow = false, active = i == selected)
                    .clickable { onSelect(i) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label.uppercase(),
                    style = HudText.Label.copy(color = if (i == selected) HudColors.Accent else HudColors.TextSecondary),
                )
            }
        }
    }
}

/** Строка списка: название, необязательный прогресс-бар и содержимое справа (значение или кнопка). */
@Composable
fun HudProgressRow(
    title: String,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().hudPanel(cut = 8.dp, glow = false).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title.uppercase(), style = HudText.Value.copy(fontSize = 14.sp))
            if (progress != null) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(HudColors.AccentDim.copy(alpha = 0.35f), CircleShape)) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(HudColors.Accent, CircleShape))
                }
            }
        }
        trailing()
    }
}

/** Каркас HUD: шесть слотов по краям экрана с учётом безопасных зон. Карта лежит под ним и не затрагивается. */
@Composable
fun HudOverlay(
    modifier: Modifier = Modifier,
    topStart: @Composable () -> Unit = {},
    topCenter: @Composable () -> Unit = {},
    topEnd: @Composable () -> Unit = {},
    bottomStart: @Composable () -> Unit = {},
    bottomCenter: @Composable () -> Unit = {},
    bottomEnd: @Composable () -> Unit = {},
) {
    Box(modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
        Box(Modifier.align(Alignment.TopStart)) { topStart() }
        Box(Modifier.align(Alignment.TopCenter)) { topCenter() }
        Box(Modifier.align(Alignment.TopEnd)) { topEnd() }
        Box(Modifier.align(Alignment.BottomStart)) { bottomStart() }
        Box(Modifier.align(Alignment.BottomCenter)) { bottomCenter() }
        Box(Modifier.align(Alignment.BottomEnd)) { bottomEnd() }
    }
}

// ---------- Верхняя панель ресурсов ----------

data class ResourceUi(@DrawableRes val icon: Int, val value: String, val tint: Color)

@Composable
fun ResourceBar(items: List<ResourceUi>, modifier: Modifier = Modifier) {
    Row(
        modifier.hudPanel(cut = 14.dp).padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(painterResource(r.icon), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(r.tint))
                Text(r.value, style = HudText.Value)
            }
        }
    }
}

// ---------- Нижняя навигация ----------

enum class HudTab(val label: String) { GALAXY("ГАЛАКТИКА"), SYSTEM("СИСТЕМА"), BASE("БАЗА") }

/** Активная вкладка — большой светящийся круг, остальные — маленькие панели. */
@Composable
fun NavDock(
    selected: HudTab,
    icons: Map<HudTab, Int>,
    onSelect: (HudTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
        HudTab.entries.forEach { tab ->
            val isSel = tab == selected
            val d = if (isSel) 64.dp else 46.dp
            val boxMod = if (isSel) {
                Modifier.size(d)
                    .drawBehind {
                        for (i in 1..4) {
                            drawCircle(HudColors.Accent.copy(alpha = 0.12f / i), radius = size.minDimension / 2 + (i * 4).dp.toPx())
                        }
                    }
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFF123A5A), HudColors.PanelBottom)))
                    .border(2.dp, HudColors.Accent, CircleShape)
            } else {
                Modifier.size(d).hudPanel(cut = 10.dp)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clickable { onSelect(tab) },
            ) {
                Box(boxMod, contentAlignment = Alignment.Center) {
                    Image(
                        painterResource(icons.getValue(tab)), null,
                        Modifier.size(if (isSel) 34.dp else 26.dp),
                        colorFilter = ColorFilter.tint(if (isSel) HudColors.Accent else HudColors.TextSecondary),
                    )
                }
                Text(tab.label, style = HudText.Caption.copy(color = if (isSel) HudColors.Accent else HudColors.TextSecondary))
            }
        }
    }
}

// ---------- Экран «Система»: орбиты и планеты ----------

data class OrbitBody(
    val id: String,
    val name: String,
    val orbit: Int,          // номер орбиты 0..3 (0 — ближняя к звезде)
    val angleDeg: Float,     // положение на орбите, 0..360
    val diameter: Dp,
    val color: Color,
)

private const val ORBIT_TILT = 0.42f
private fun orbitFrac(i: Int) = 0.12f + 0.12f * i

@Composable
fun SystemOrbitView(
    bodies: List<OrbitBody>,
    modifier: Modifier = Modifier,
    orbitCount: Int = 4,
    onBodyClick: (OrbitBody) -> Unit = {},
) {
    BoxWithConstraints(modifier) {
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            for (i in 0 until orbitCount) {
                val rx = size.width * orbitFrac(i)
                val ry = rx * ORBIT_TILT
                drawOval(
                    HudColors.Accent.copy(alpha = 0.28f),
                    topLeft = Offset(c.x - rx, c.y - ry),
                    size = Size(rx * 2, ry * 2),
                    style = Stroke(1.dp.toPx()),
                )
            }
        }
        PlanetSphere(HudColors.Sun, 30.dp, Modifier.align(Alignment.Center))
        bodies.forEach { b ->
            val rx = w * orbitFrac(b.orbit)
            val ry = rx * ORBIT_TILT
            val a = Math.toRadians(b.angleDeg.toDouble())
            val x = w / 2 + rx * cos(a).toFloat() - b.diameter / 2
            val y = h / 2 + ry * sin(a).toFloat() - b.diameter / 2
            Row(
                Modifier.offset(x, y).clickable { onBodyClick(b) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlanetSphere(b.color, b.diameter)
                Text(b.name.uppercase(), style = HudText.Label.copy(color = HudColors.TextPrimary))
            }
        }
    }
}
```

## 5. Промпты для агента (по одному!)

Перед каждым промптом можно добавлять в начало: «Прочитай `docs/HUD_DESIGN_GUIDE.md`, разделы 1–3, и соблюдай правила из раздела 2».

### Промпт 1. Подключить код

```text
Прочитай docs/HUD_DESIGN_GUIDE.md.
Задача: создать в androidApp (в пакете UI рядом с существующими экранами) папку ui/hud и три файла:
HudTheme.kt, HudPanel.kt, HudWidgets.kt. Код взять дословно из разделов 4.1–4.3 гайда.
Заменить REPLACE в package на реальный пакет проекта. Text импортировать из того Material,
который уже используется в проекте (material или material3).
Больше ничего не менять. Прогнать gradle clean test --offline и
gradle -p androidApp clean assembleDebug --offline. Исправить только ошибки компиляции
в этих трёх файлах. Обновить PROJECT_STATUS.md.
```

### Промпт 2. Превью компонентов

```text
Создай файл ui/hud/HudPreview.kt с одним @Preview (device = "spec:width=915dp,height=412dp",
ландшафт) на тёмном фоне (HudColors.SpaceDeep). Внутри HudOverlay покажи: PlayerCard и HudChip("Империя · 4")
сверху слева; ResourceBar с 4 ресурсами (иконки-заглушки из res/drawable, значения 151K, 62K, 34K, 352)
сверху по центру; ряд из трёх HudIconButton справа вверху (badgeText "3" с Warning, badgeText "!" с Alert,
без badge); HudChip("Операции · 0") и HudStatusStrip("Варп-маяк · Активен") снизу слева (одна под другой);
NavDock с выбранной вкладкой SYSTEM по центру внизу; HudFleetCard и HudChip("Лог") справа внизу.
Если нужных иконок нет, создай простые векторные drawable (ic_metal, ic_gas, ic_crystal,
ic_core, ic_nav_galaxy, ic_nav_system, ic_nav_base, ic_settings, ic_tasks, ic_science).
Игровой код не трогать. Собрать, обновить PROJECT_STATUS.md.
```

### Промпт 3. Экран «Система» (только органы управления)

```text
Прочитай docs/HUD_DESIGN_GUIDE.md. Карта системы (орбиты, планеты, события-ромбы, корабли)
уже работает и НЕ ТРОГАЕТСЯ. Меняется только слой органов управления поверх неё.
Найди существующий экран «Система» и в нём весь HUD: верхнюю панель, кнопки, нижнюю навигацию,
левые нижние плашки, карточку флота. Замени их оформление на компоненты из ui/hud, сохранив
все данные, onClick-обработчики и переходы. Новые функции не добавлять, существующие не удалять.
Собери всё внутри одного HudOverlay(...) поверх карты (карта остаётся под ним как есть):
- topStart: Column(spacedBy 8.dp): PlayerCard("E", "ECHO · Эгида", "Система · SOL") и HudChip("Империя · 4");
- topCenter: ResourceBar с 4 ресурсами (данные из текущего состояния);
- topEnd: Row(spacedBy 8.dp) из HudIconButton по одному на каждую существующую верхнюю кнопку
  (числа и «!» на них передавать через badgeText; цвет badge: Warning для чисел, Alert для «!»;
  кнопки «1x» и «ОТЛ» это Text внутри content);
- bottomStart: Column(spacedBy 8.dp): HudChip("Операции · N") и под ним HudStatusStrip("Варп-маяк · Активен");
  плашки не должны перекрываться;
- bottomCenter: NavDock(selected = SYSTEM) с переходами на существующие экраны;
- bottomEnd: Row(spacedBy 8.dp): HudFleetCard("Флот", "Носитель") и HudChip("Лог").
Запрещено: менять карту, рисовать свои фигуры и панели, добавлять зависимости, менять core.
Собрать (обе gradle-команды), обновить PROJECT_STATUS.md, перечислить изменённые файлы.
```

### Промпт 4. Экран «База»

```text
Найди экран «База». Планета и слоты на ней не трогать. Заменить оформление HUD так же, как на
экране «Система» (HudOverlay, те же компоненты, NavDock с selected = BASE).
Правую панель переделать на HudSidePanel(title = «Helios Prime · Штаб ур. 4»), внутри по порядку:
1) HudTabs(["Слоты","Флот","Инфо"]) с существующим состоянием выбранной вкладки;
2) две строки текста «Добыча: +1525/ч» и «Склад: 42.0K» (HudText.Label);
3) список построек: каждая как HudProgressRow(title = «Шахта металла · ур. 6», progress = текущий
   прогресс постройки или null), справа в trailing либо значение «+480/ч» (HudText.Value),
   либо HudChip с onClick для «Ускорить · 4 VC» / «Улучшить · 12K MTL»;
4) пустой слот как HudChip("+ Пустой слот").
Данные и обработчики брать из существующего кода. Обе gradle-команды, PROJECT_STATUS.md.
```

### Промпт 5. Экран «Галактика»

```text
Найди экран «Галактика». Карту звёзд и связей не трогать. Заменить оформление HUD так же, как
на «Система» (HudOverlay, NavDock с selected = GALAXY). Фильтры «Космос / Альянсы / Активность»
сделать через HudTabs в topStart под PlayerCard. Слева внизу HudChip("Дом") и HudChip("Операции · N")
в Row. Обе gradle-команды, PROJECT_STATUS.md.
```

## 6. Проверка результата (после каждого промпта)

1. Все панели и кнопки со скошенными углами, градиентной тёмно-синей заливкой, голубой рамкой и лёгким свечением (не плоские контуры).
2. Активная вкладка нижней навигации большая, круглая, со свечением; остальные маленькие.
3. Плашки в углах не перекрывают друг друга (особенно «Операции» и «Варп-маяк»).
4. Числа на кнопках в круглых цветных значках, а не россыпью текста.
5. Текст не обрезается и не мелкий; заглавные буквы с разрежением.
6. Карта и события выглядят как раньше, все кнопки работают.
7. Безопасные зоны (`safeDrawingPadding` / `displayCutout`) в ландшафтной ориентации учтены, панели не упираются в вырез или край экрана.

Если что-то не так, пришли мне скриншот и номер промпта. Я скажу, что именно не совпадает, и дам точный текст правки для агента.

## 7. Отдельные задачи вне этого гайда (камера, рендер, сплэш)

Поскольку правила этого гайда запрещают менять 3D/рендер, камеру, навигацию и саму карту в рамках промптов 1–5, следующие визуальные баги выносятся в **отдельные задачи** (после завершения основного 2D-HUD или параллельно в отдельной ветке):
- **Кнопка «ДОМ» и масштаб планеты:** устранение стартового «сжатия»/смещения планеты при входе на домашнюю колонию до синхронизации камеры и размеров правой панели.
- **Переход на планету с карты системы:** синхронизация камеры, выбранного объекта и рендерера при тапе по планете, чтобы не было «дёрганья» и промежуточных кадров/маркеров.
- **Сплэш-экран:** устранение чрезмерного затемнения по краям/периферии, из-за которого арт читается только в центре.
- **Карта галактики при панорамировании и зуме:** сохранение контраста линий, секторов и сетки без «выцветания» при движении и масштабировании.

## 8. Что улучшить позже (необязательно)

- Добавить шрифт Exo 2 / Play и подключить в `HudFont`.
- Заменить векторные иконки на более проработанные (одна толщина линии, один стиль).
- Тонкая анимация: мягкая пульсация свечения у активной вкладки и точек уведомлений через `rememberInfiniteTransition`.
- Детальная художественная доводка сложных форм панелей и боковых рамок ближе к художественным концептам после стабилизации базового 2D-HUD.