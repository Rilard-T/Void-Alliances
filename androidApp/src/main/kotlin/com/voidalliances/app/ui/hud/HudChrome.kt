package com.voidalliances.app.ui.hud

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * [V41a] Переиспользуемые примитивы нового HUD: панель, верхний бар и нижний док.
 *
 * Файл только рисует. Состояние, обработчики и данные приходят снаружи, поэтому
 * тот же набор пригодится для `V41b` (правая панель `БАЗА` и модалки).
 */

// ---------- Служебный текст ----------

/** Одна строка без переноса: подписи V41 не рвутся и не обрезаются по краю. */
@Composable
private fun ChromeLabel(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: Color? = null,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = if (color == null) style else style.copy(color = color),
        maxLines = 1,
        softWrap = false,
    )
}

// ---------- Подложка панели ----------

/**
 * Скошенная подложка: градиент `PanelBgTop → PanelBgBottom`, контур
 * `BorderDefault`, верхний блик `TopEdgeHighlight` и мягкое свечение.
 */
private fun Modifier.sciFiChrome(
    shape: Shape,
    active: Boolean = false,
    glow: Boolean = false,
): Modifier = this
    .drawBehind {
        if (glow) {
            for (i in 1..3) {
                drawCircle(
                    color = HudTokens.CyanGlow.copy(alpha = 0.30f / i),
                    radius = size.maxDimension / 2f + i * 2.dp.toPx(),
                )
            }
        }
    }
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                if (active) HudTokens.ActiveTabBgTop else HudTokens.PanelBgTop,
                if (active) HudTokens.ActiveTabBgBottom else HudTokens.PanelBgBottom,
            ),
        ),
    )
    .drawBehind {
        // Верхний блик: тонкая светлая линия по верхней грани.
        drawLine(
            color = HudTokens.TopEdgeHighlight,
            start = Offset(2.dp.toPx(), 0.5.dp.toPx()),
            end = Offset(size.width - 2.dp.toPx(), 0.5.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
    }
    .border(
        width = if (active) 1.5.dp else 1.dp,
        color = if (active) HudTokens.BorderActive else HudTokens.BorderDefault,
        shape = shape,
    )

/**
 * Контейнер панели V41 на `ChamferedPanelShape`.
 *
 * @param active подсветка контура `BorderActive` (выбранная вкладка, открытая панель).
 * @param glow внешнее циановое свечение.
 */
@Composable
fun SciFiPanel(
    modifier: Modifier = Modifier,
    shape: Shape = HudChamferedPanel,
    active: Boolean = false,
    glow: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.sciFiChrome(shape = shape, active = active, glow = glow).padding(contentPadding),
        content = content,
    )
}

// ---------- Верхний бар ----------

/** Ресурс верхней плашки: иконка, значение и короткая метка (`MTL`, `GAS`, ...). */
data class HudChromeResource(
    @DrawableRes val icon: Int,
    val value: String,
    val label: String,
    val tint: Color = HudTokens.TextPrimary,
)

/** Кнопка верхнего правого блока иконок. */
data class HudChromeAction(
    @DrawableRes val icon: Int,
    val onClick: () -> Unit,
    val label: String? = null,
    /** Красная точка `BadgeAlert`, если есть непрочитанное. */
    val alert: Boolean = false,
    /** Янтарный счётчик (`12`) вместо точки. */
    val counter: String? = null,
    val active: Boolean = false,
)

/**
 * Верхний бар V41: профиль и контекст слева, трапеция ресурсов по центру,
 * ряд скошенных кнопок справа. Высота роли `44..48 dp`.
 *
 * [V41a] Панель сама уходит от вырезов экрана и от закруглений углов:
 * `safeDrawing` плюс гарантированный внешний отступ `12 x 8 dp`. Поэтому
 * крайние кнопки не упираются в скругление и не режутся камерой.
 *
 * Дубля `ФЛОТ` здесь нет: карточка флота живёт в нижнем доке.
 */
@Composable
fun SciFiTopBar(
    contextLabel: String,
    playerTitle: String,
    resources: List<HudChromeResource>,
    actions: List<HudChromeAction>,
    modifier: Modifier = Modifier,
    profileAlert: Boolean = false,
    height: Dp = 46.dp,
    onProfileClick: () -> Unit = {},
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(height)) {
        // Слева: скошенный блок профиля и контекстная подпись экрана.
        Row(
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HudPressSurface(
                onClick = onProfileClick,
                modifier = Modifier.height(38.dp).sciFiChrome(HudSlantedButton),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HudGlyph(HudIcons.MenuGrid, 18.dp, HudTokens.TextPrimary)
                    ChromeLabel(playerTitle, HudType.Heading)
                }
                if (profileAlert) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(3.dp).size(6.dp)
                            .background(HudTokens.BadgeAlert, CircleShape),
                    )
                }
            }
            ChromeLabel(
                text = contextLabel,
                style = HudType.Caption,
                color = HudTokens.TextSecondary,
                modifier = Modifier.widthIn(max = 190.dp),
            )
        }

        // Центр: трапеция ресурсов со свечением по нижней грани.
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .sciFiChrome(HudResourceTrapezoid)
                .drawBehind {
                    val y = size.height - 1.dp.toPx()
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, HudTokens.CyanGlow, HudTokens.BorderActive, HudTokens.CyanGlow, Color.Transparent),
                        ),
                        start = Offset(size.width * 0.10f, y),
                        end = Offset(size.width * 0.90f, y),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }
                .padding(start = 20.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            resources.forEach { resource ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    HudGlyph(resource.icon, 15.dp, resource.tint)
                    ChromeLabel(resource.value, HudType.ResourceValue, color = resource.tint)
                    ChromeLabel(resource.label, HudType.Micro)
                }
            }
        }

        // Справа: скошенные кнопки разделов, скорости и DEV/настроек.
        Row(
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            actions.forEach { action ->
                val slanted = Modifier
                    .then(
                        if (action.label != null) {
                            Modifier.height(40.dp).widthIn(min = 52.dp)
                        } else {
                            Modifier.size(width = 40.dp, height = 40.dp)
                        },
                    )
                    .sciFiChrome(HudSlantedButton, active = action.active)
                HudPressSurface(
                    onClick = action.onClick,
                    modifier = slanted,
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        HudGlyph(action.icon, 21.dp, if (action.active) HudTokens.BorderActive else HudTokens.TextPrimary)
                        action.label?.let { ChromeLabel(it, HudType.Tab, color = HudTokens.TextPrimary) }
                    }
                    val badge = action.counter ?: if (action.alert) "!" else null
                    if (badge != null) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(3.dp)
                                .widthIn(min = 14.dp).height(14.dp)
                                .background(HudTokens.BadgeAlert, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            ChromeLabel(badge, HudType.Micro, color = Color.White)
                        }
                    }
                }
            }
        }
        }
    }
}

// ---------- Нижний док ----------

/**
 * Круглый индикатор активного режима: двойное циановое кольцо и свечение `CyanGlow`.
 */
@Composable
fun BottomDockOrb(
    @DrawableRes icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 60.dp,
) {
    HudPressSurface(
        onClick = null,
        modifier = modifier.size(size).drawBehind {
            val r = this.size.minDimension / 2f
            drawCircle(HudTokens.CyanGlow, radius = r * 1.28f)
            drawCircle(HudTokens.CyanGlow.copy(alpha = 0.55f), radius = r * 1.10f)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(HudTokens.ActiveTabBgTop, HudTokens.PanelBgBottom),
                    ),
                )
                .border(2.dp, HudTokens.BorderActive, CircleShape)
                .padding(5.dp)
                .border(1.dp, HudTokens.BorderActive.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            HudGlyph(icon, 28.dp, HudTokens.BorderActive)
        }
    }
}

/**
 * Нижний док V41 для всех трёх режимов.
 *
 * Слева — `ОПЕРАЦИИ · N` с янтарным индикатором (`+ ДОМ` в Галактике и
 * компактная кнопка действий в Базе), в центре — шар активного режима с
 * трапециевидными крыльями соседних, справа — голографическая карточка `ФЛОТ`.
 *
 * [V41a] Хитбоксы выросли: `ОПЕРАЦИИ` — `44 dp`, крылья — `46 dp`, шар — `60 dp`
 * с подписью режима, карточка `ФЛОТ` — `96 x 56 dp`. Док сам учитывает вырез
 * экрана (`safeDrawing`) и держит внешний отступ `12 x 8 dp`.
 */
@Composable
fun SciFiBottomDock(
    selected: HudTab,
    onSelect: (HudTab) -> Unit,
    modifier: Modifier = Modifier,
    opsCount: Int = 0,
    opsExpanded: Boolean = false,
    onOpsClick: (() -> Unit)? = null,
    onHomeClick: (() -> Unit)? = null,
    baseActionLabel: String? = null,
    onBaseActionClick: (() -> Unit)? = null,
    fleetCount: String? = null,
    onFleetClick: (() -> Unit)? = null,
    height: Dp = 64.dp,
) {
    val others = HudTab.entries.filter { it != selected }
    val wingStart = others.getOrNull(0)
    val wingEnd = others.getOrNull(1)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
    Box(Modifier.fillMaxWidth().height(height)) {
        // Слева: операции, `ДОМ` и компактное действие БАЗЫ.
        Row(
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HudPressSurface(
                onClick = onOpsClick,
                modifier = Modifier.height(44.dp).sciFiChrome(HudSlantedButton, active = opsExpanded),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HudGlyph(HudIcons.Bolt, 17.dp, HudTokens.BorderActive)
                    ChromeLabel("ОПЕРАЦИИ · $opsCount", HudType.Tab, color = HudTokens.TextPrimary)
                }
                if (opsCount > 0) {
                    // Янтарный индикатор активных миссий.
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(6.dp)
                            .background(HudTokens.BadgeAmber, CircleShape),
                    )
                }
            }
            if (onHomeClick != null) {
                HudPressSurface(
                    onClick = onHomeClick,
                    modifier = Modifier.height(44.dp).sciFiChrome(HudSlantedButton),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        HudGlyph(HudIcons.HomeArrow, 17.dp, HudTokens.BorderActive)
                        ChromeLabel("ДОМ", HudType.Tab, color = HudTokens.TextPrimary)
                    }
                }
            }
            if (baseActionLabel != null && onBaseActionClick != null) {
                HudPressSurface(
                    onClick = onBaseActionClick,
                    modifier = Modifier.size(width = 44.dp, height = 44.dp).sciFiChrome(HudSlantedButton),
                    contentAlignment = Alignment.Center,
                ) {
                    HudGlyph(HudIcons.Wrench, 18.dp, HudTokens.TextPrimary)
                }
            }
        }

        // Центр: крылья соседних режимов и шар активного.
        Row(
            modifier = Modifier.align(Alignment.Center).fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            wingStart?.let { tab ->
                DockWing(tab = tab, active = false, onClick = { onSelect(tab) })
            }
            // [V41a] Шар-режим выступает над линией дока, под ним — подпись.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp),
                modifier = Modifier.offset(y = (-2).dp),
            ) {
                BottomDockOrb(icon = dockIcon(selected), label = selected.label)
                ChromeLabel(selected.label, HudType.Micro, color = HudTokens.BorderActive)
            }
            wingEnd?.let { tab ->
                DockWing(tab = tab, active = false, onClick = { onSelect(tab) })
            }
        }

        // Справа: голографическая карточка `ФЛОТ` (только СИСТЕМА и ГАЛАКТИКА).
        if (selected != HudTab.BASE && onFleetClick != null) {
            HudPressSurface(
                onClick = onFleetClick,
                modifier = Modifier.align(Alignment.CenterEnd)
                    .size(width = 96.dp, height = 56.dp)
                    .sciFiChrome(ChamferedPanelShape(topLeft = 0.dp, topRight = 12.dp, bottomRight = 0.dp, bottomLeft = 12.dp)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HudGlyph(HudIcons.Fleet, 24.dp, HudTokens.BorderActive)
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        ChromeLabel("ФЛОТ", HudType.Tab, color = HudTokens.TextPrimary)
                        fleetCount?.let { ChromeLabel(it, HudType.Numeric, color = HudTokens.TextSecondary) }
                    }
                }
            }
        }
    }
    }
}

/** Трапециевидное крыло соседнего режима с тонкими горизонтальными линиями. */
@Composable
private fun DockWing(tab: HudTab, active: Boolean, onClick: () -> Unit) {
    HudPressSurface(
        onClick = onClick,
        modifier = Modifier.height(46.dp)
            .sciFiChrome(
                ChamferedPanelShape(topLeft = 10.dp, topRight = 0.dp, bottomRight = 10.dp, bottomLeft = 0.dp),
                active = active,
            )
            .drawBehind {
                val inset = 5.dp.toPx()
                repeat(2) { line ->
                    val y = size.height * (0.5f + (line - 0.5f) * 0.7f)
                    drawLine(
                        color = HudTokens.BorderDefault,
                        start = Offset(inset, y),
                        end = Offset(size.width - inset, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            HudGlyph(dockIcon(tab), 17.dp, HudTokens.TextSecondary)
            ChromeLabel(tab.label, HudType.Tab)
        }
    }
}

/** Иконка режима для шара и крыльев дока. */
private fun dockIcon(tab: HudTab): Int = when (tab) {
    HudTab.GALAXY -> HudIcons.NavGalaxy
    HudTab.SYSTEM -> HudIcons.NavSystem
    HudTab.BASE -> HudIcons.NavBase
}
