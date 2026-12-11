package com.voidalliances.app.ui.hud

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ---------- Текст ----------

/**
 * Единая текстовая строка HUD на `BasicText`.
 * В проекте нет зависимости `material3`, поэтому `Text` заменён на `BasicText`.
 */
@Composable
private fun HudLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = HudText.Value,
) {
    BasicText(text = text, modifier = modifier, style = style)
}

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
                HudLabel(badgeText, style = HudText.Caption.copy(color = Color.Black, fontSize = 9.sp))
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
        HudLabel(text.uppercase(), style = HudText.Label.copy(color = HudColors.Accent))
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
            HudLabel(initial.take(1).uppercase(), style = HudText.Value.copy(color = HudColors.Accent))
        }
        Column {
            HudLabel(title, style = HudText.Title.copy(fontSize = 15.sp))
            HudLabel(subtitle.uppercase(), style = HudText.Caption)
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
        HudLabel(text.uppercase(), style = HudText.Label.copy(color = color))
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
            HudLabel(title.uppercase(), style = HudText.Caption)
            HudLabel(subtitle.uppercase(), style = HudText.Value)
        }
    }
}

/** Боковая панель с заголовком (например, слоты постройки на экране «База»). */
@Composable
fun HudSidePanel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.hudPanel(cut = 14.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HudLabel(title.uppercase(), style = HudText.Title)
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
                HudLabel(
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
            HudLabel(title.uppercase(), style = HudText.Value.copy(fontSize = 14.sp))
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
                HudLabel(r.value, style = HudText.Value)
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
                HudLabel(tab.label, style = HudText.Caption.copy(color = if (isSel) HudColors.Accent else HudColors.TextSecondary))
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
                HudLabel(b.name.uppercase(), style = HudText.Label.copy(color = HudColors.TextPrimary))
            }
        }
    }
}
