package com.voidalliances.app.ui.hud

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voidalliances.app.R

/**
 * [V41] Новый каркас HUD на готовых PNG-ассетах (`res/drawable-nodpi/`).
 *
 * Файл только рисует: состояние, обработчики и данные приходят снаружи.
 * Тумблер `HudChromePrefs` (`HUD: V41 / LEGACY`) переключает этот каркас на
 * старый без перезапуска. Старые виджеты `HudWidgets.kt` не тронуты.
 */

/**
 * [V41] Текущий режим HUD для глубоких слоёв (пины планеты, панель `БАЗА`).
 * Ставится один раз в `VoidAlliancesApp`; по умолчанию `true`.
 */
val LocalHudChromeV41 = staticCompositionLocalOf { true }

/** [V43] Максимум скошенных кнопок в правом верхнем баре (ГАЛАКТИКА). */
private const val MAX_TOP_ACTIONS = 6

/** [V41] Все графические ассеты HUD v2.2 в одном месте. */
object HudAssets {
    // Подложки верхнего бара и дока
    val TopResourcesBg = R.drawable.hud_top_resources_bg
    val TopProfileBg = R.drawable.hud_top_profile_bg
    val BottomDockBg = R.drawable.hud_bottom_dock_bg
    val FleetCardBg = R.drawable.hud_fleet_card_bg
    val PanelFrameBg = R.drawable.hud_panel_frame_bg

    // Визорные вставки
    val VisorRailLeft = R.drawable.hud_visor_rail_left
    val VisorRailRight = R.drawable.hud_visor_rail_right
    val VisorTopConnector = R.drawable.hud_visor_top_connector
    val VisorEdgeTopLeft = R.drawable.hud_visor_edge_top_left
    val VisorEdgeTopRight = R.drawable.hud_visor_edge_top_right
    val VisorEdgeBottomLeft = R.drawable.hud_visor_edge_bottom_left
    val VisorEdgeBottomRight = R.drawable.hud_visor_edge_bottom_right

    // Кнопки
    val OpsBtnBg = R.drawable.hud_ops_btn_bg
    val HomeBtnBg = R.drawable.hud_home_btn_bg
    val UtilSquareBg = R.drawable.hud_util_square_bg
    val TopBtnNormal = R.drawable.hud_top_btn_normal
    val TopBtnActive = R.drawable.hud_top_btn_active
    val TopBtnEndcap = R.drawable.hud_top_btn_endcap
    val ActionGlow = R.drawable.hud_btn_action_glow
    val ActionNormal = R.drawable.hud_btn_action_normal
    val TabActive = R.drawable.hud_tab_active
    val TabInactive = R.drawable.hud_tab_inactive

    // Орбитальные пины
    val OrbitalPinOccupied = R.drawable.hud_orbital_pin_occupied
    val OrbitalPinEmpty = R.drawable.hud_orbital_pin_empty

    // Ресурсы
    val ResMetal = R.drawable.ic_res_mtl
    val ResGas = R.drawable.ic_res_gas
    val ResCrystal = R.drawable.ic_res_cry
    val ResVc = R.drawable.ic_res_vc

    // Режимы
    val ModeGalaxy = R.drawable.ic_mode_galaxy
    val ModeSystem = R.drawable.ic_mode_system
    val ModeBase = R.drawable.ic_mode_base

    // Верхний бар
    val TopQuest = R.drawable.ic_top_quest
    val TopAtom = R.drawable.ic_top_atom
    val TopLog = R.drawable.ic_top_log
    val TopSearch = R.drawable.ic_top_search
    val TopBookmark = R.drawable.ic_top_bookmark
    val TopSettings = R.drawable.ic_top_settings
}

/** Иконка-ассет без подкраски: цвета берутся из PNG. */
@Composable
fun HudAssetIcon(
    @DrawableRes icon: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
) {
    Image(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit,
        alpha = alpha,
    )
}

/**
 * Подложка-ассет поверх контейнера.
 *
 * [V41-fix] По умолчанию `ContentScale.Fit`: PNG не сплющивается под размер
 * контейнера, а сохраняет свои пропорции и центрируется в нём.
 */
@Composable
fun HudAssetBg(
    @DrawableRes asset: Int,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    contentScale: ContentScale = ContentScale.Fit,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(modifier) {
        Image(
            painter = painterResource(asset),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = contentScale,
            alignment = Alignment.Center,
            alpha = alpha,
        )
        content()
    }
}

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

/**
 * Ресурс верхней плашки: иконка и значение.
 *
 * [V41-polish2] Текстовая метка (`MTL`, `GAS`, `CRY`, `VC`) больше не выводится:
 * на трапеции остаются только `[иконка MK-II] 182K`. Поле `label` сохранено
 * для совместимости вызовов и диагностики.
 */
data class HudChromeResource(
    @DrawableRes val icon: Int,
    val value: String,
    val label: String = "",
    val tint: Color = HudTokens.TextPrimary,
    /** `true` — цветная PNG-иконка без подкраски. */
    val untinted: Boolean = false,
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
    /** `true` — цветная PNG-иконка без подкраски. */
    val untinted: Boolean = false,
)

/**
 * Верхний бар V41: профиль и контекст слева, трапеция ресурсов по центру,
 * ряд скошенных кнопок справа. Высота роли `46 dp`.
 *
 * Панель уходит от вырезов экрана и закруглений: `safeDrawing` плюс внешний
 * отступ `14 x 8 dp`.
 */
@Composable
fun SciFiTopBar(
    contextLabel: String,
    playerTitle: String,
    resources: List<HudChromeResource>,
    actions: List<HudChromeAction>,
    modifier: Modifier = Modifier,
    profileAlert: Boolean = false,
    /** [V43-final] Выше роль `46 dp`: трапеция ресурсов читается крупнее. */
    height: Dp = 52.dp,
    onProfileClick: () -> Unit = {},
    /** `Σ`: суммарный склад империи. `null` — значка нет (`БАЗА`). */
    onSigmaClick: (() -> Unit)? = null,
    /** [V43] Сколько скошенных кнопок помещается: `4` на `СИСТЕМЕ`/`БАЗЕ`, `6` на `ГАЛАКТИКЕ`. */
    maxActions: Int = MAX_TOP_ACTIONS,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // [V43-fit] Профиль, трапеция ресурсов и кнопки стоят в одном `Row`:
        // ширина делится слотами с весом, поэтому они не перекрываются.
        Row(
            Modifier.fillMaxWidth().height(height),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Слева: профиль на `hud_top_profile_bg` и контекстная подпись экрана.
            // Слот с весом не даёт профилю заехать под трапецию.
            Box(Modifier.weight(1f).fillMaxHeight()) {
            HudPressSurface(
                onClick = onProfileClick,
                // Ширина по тексту, но не шире слота: длинное имя не заходит
                // под трапецию ресурсов.
                modifier = Modifier.align(Alignment.CenterStart)
                    .widthIn(min = 160.dp, max = 220.dp)
                    .height(height),
                contentAlignment = Alignment.CenterStart,
            ) {
                HudAssetBg(HudAssets.TopProfileBg, Modifier.matchParentSize())
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    HudGlyph(HudIcons.Emblem, 20.dp, HudTokens.TextPrimary)
                    // [V43] Подзаголовок `СИСТЕМА · SOL` больше не прилипает к
                    // нижней грани плашки: у колонки свой вертикальный зазор.
                    Column(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ChromeLabel(playerTitle, HudType.Heading)
                        ChromeLabel(contextLabel, HudType.Micro, color = HudTokens.TextSecondary)
                    }
                }
                if (profileAlert) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(6.dp)
                            .background(HudTokens.BadgeAlert, CircleShape),
                    )
                }
            }
            }

            // Центр: плашка ресурсов на `hud_top_resources_bg`.
            // [V43-final] Выровнена по одной линии с профилем и кнопками:
            // одна высота `height`, крупные иконки и нижняя подсветка ассета.
            // [V43-fit] Ширина по содержимому; на узком экране на трапеции
            // остаются компактные числа, но профиль и кнопки не перекрываются.
            HudAssetBg(
                asset = HudAssets.TopResourcesBg,
                modifier = Modifier.height(height).widthIn(min = 330.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // [V43-final] `Σ` в светящемся кружке слева от `MTL`.
                    if (onSigmaClick != null) {
                        HudPressSurface(
                            onClick = onSigmaClick,
                            modifier = Modifier.size(26.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(24.dp)
                                    .drawBehind {
                                        val r = size.minDimension / 2f
                                        drawCircle(HudTokens.CyanGlow, radius = r * 1.35f)
                                        drawCircle(
                                            HudTokens.BorderActive.copy(alpha = 0.35f),
                                            radius = r,
                                        )
                                    }
                                    .border(1.5.dp, HudTokens.BorderActive, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                ChromeLabel("Σ", HudType.Tab, color = HudTokens.BorderActive)
                            }
                        }
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(HudTokens.BorderDefault),
                        )
                    }
                    resources.forEach { resource ->
                        // [V41-polish2] Только иконка и сумма: без `MTL/GAS/CRY/VC`.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (resource.untinted) {
                                HudAssetIcon(resource.icon, 18.dp)
                            } else {
                                HudGlyph(resource.icon, 18.dp, resource.tint)
                            }
                            ChromeLabel(resource.value, HudType.ResourceValue, color = resource.tint)
                        }
                    }
                }
            }

            // Справа: плотный ряд скошенных кнопок на `hud_top_btn_*`.
            // Слот с весом прижимает кнопки к краю и держит их вне трапеции.
            Box(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // [V43] Геометрия по концептам: параллелограммы `46 dp` с
                // выраженным скосом `\` и ровным зазором `3 dp`, прижатые к
                // правому краю. Ассет растягивается по контейнеру (`FillBounds`),
                // поэтому скос виден, а не спрятан в центре квадрата.
                val shown = actions.take(maxActions)
                shown.forEachIndexed { index, action ->
                    val asset = when {
                        action.active -> HudAssets.TopBtnActive
                        index == shown.lastIndex -> HudAssets.TopBtnEndcap
                        else -> HudAssets.TopBtnNormal
                    }
                    // [V43-fit] Кнопка берёт долю слота и не шире `46 dp`: на
                    // узком экране ряд сжимается, а не наезжает на трапецию.
                    HudPressSurface(
                        onClick = action.onClick,
                        modifier = Modifier
                            .height(height)
                            .weight(1f, fill = false)
                            .widthIn(max = if (index == shown.lastIndex) 50.dp else 46.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        HudAssetBg(asset, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                        Row(
                            // [V41-polish2] Текст `1x` больше не упирается в скос
                            // подложки: у кнопки со значением свой отступ.
                            Modifier.padding(horizontal = if (action.label != null) 6.dp else 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (action.label != null) 2.dp else 4.dp),
                        ) {
                            if (action.untinted) {
                                HudAssetIcon(action.icon, 21.dp)
                            } else {
                                HudGlyph(
                                    action.icon,
                                    20.dp,
                                    if (action.active) HudTokens.BorderActive else HudTokens.TextPrimary,
                                )
                            }
                            action.label?.let { ChromeLabel(it, HudType.Tab, color = HudTokens.TextPrimary) }
                        }
                        // [V41-polish2] Красная точка `BadgeAlert` без цифры:
                        // есть непрочитанное событие. Счётчик остаётся плашкой.
                        val counter = action.counter
                        if (counter != null) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 5.dp)
                                    .widthIn(min = 14.dp).height(14.dp)
                                    .background(HudTokens.BadgeAlert, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                ChromeLabel(counter, HudType.Micro, color = Color.White)
                            }
                        } else if (action.alert) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 7.dp)
                                    .size(7.dp)
                                    .background(HudTokens.BadgeAlert, CircleShape),
                            )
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
 * Диаметр `58 dp`, иконка режима — цветной ассет `ic_mode_*`.
 */
@Composable
fun BottomDockOrb(
    @DrawableRes icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp,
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
            HudAssetIcon(icon, 30.dp)
        }
    }
}

/**
 * Нижний док V41 для всех трёх режимов.
 *
 * Слева — `ОПЕРАЦИИ` на `hud_ops_btn_bg` с янтарным индикатором (`+ ДОМ` в
 * Галактике, утилиты в Базе), в центре — `hud_bottom_dock_bg` с шаром
 * активного режима, справа — карточка `ФЛОТ` на `hud_fleet_card_bg`.
 *
 * Док сам учитывает вырез экрана (`safeDrawing`) и держит отступ `14 x 8 dp`.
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
    /** [V43-final] Док крупнее: орб `58 dp` заметно выступает над крыльями. */
    height: Dp = 64.dp,
) {
    val others = HudTab.entries.filter { it != selected }
    val wingStart = others.getOrNull(0)
    val wingEnd = others.getOrNull(1)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // [V43-fit] Один `Row` вместо трёх наложенных слоёв: кнопки слева,
        // трапеция дока и карточка `ФЛОТ` делят ширину и не перекрываются.
        val compact = maxWidth < 900.dp
        Row(
            Modifier.fillMaxWidth().height(height),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Слева: операции, `ДОМ` и утилита БАЗЫ.
            Box(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HudPressSurface(
                    onClick = onOpsClick,
                    // [V43] Уверенная скошенная кнопка: высота `38 dp`, как у
                    // реестра слотов и кнопок действий панели.
                    // [V43-fit] Занимает свободное место слота, но не больше
                    // своего текста: на узком экране сжимается, а не вылезает.
                    modifier = Modifier.weight(1f, fill = false).height(38.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    HudAssetBg(HudAssets.OpsBtnBg, Modifier.matchParentSize())
                    Row(
                        Modifier.padding(horizontal = 14.dp),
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
                        modifier = Modifier.height(38.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        HudAssetBg(HudAssets.HomeBtnBg, Modifier.matchParentSize())
                        Row(
                            Modifier.padding(horizontal = 14.dp),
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
                        modifier = Modifier.size(38.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        HudAssetBg(HudAssets.UtilSquareBg, Modifier.matchParentSize())
                        HudGlyph(HudIcons.Wrench, 18.dp, HudTokens.TextPrimary)
                    }
                }
            }

            }

            // Центр: `hud_bottom_dock_bg`, крылья соседних режимов и шар.
            HudAssetBg(
                asset = HudAssets.BottomDockBg,
                // [V41-fix] Контейнер по содержимому (крылья + шар), сам ассет
                // рисуется через `Fit` и сохраняет пропорции `623 x 203`.
                modifier = Modifier.height(height).widthIn(min = if (compact) 272.dp else 300.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    wingStart?.let { tab ->
                        DockWing(tab = tab, active = false, onClick = { onSelect(tab) })
                    }
                    // [V43-final] Орб `58 dp` с двойным кольцом, подпись режима
                    // строго через `4 dp` под кольцом. Колонка поднята на
                    // `12 dp`, поэтому подпись видна при HUD 95–105% и не
                    // обрезается нижним краем дока.
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        modifier = Modifier.offset(y = (-12).dp).padding(horizontal = 8.dp),
                    ) {
                        BottomDockOrb(icon = dockIcon(selected), label = selected.label, size = 58.dp)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .background(HudTokens.PanelBgBottom.copy(alpha = 0.92f), CircleShape)
                                .padding(horizontal = 7.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ChromeLabel(
                                selected.label,
                                HudType.Micro,
                                color = HudTokens.BorderActive,
                            )
                        }
                    }
                    wingEnd?.let { tab ->
                        DockWing(tab = tab, active = false, onClick = { onSelect(tab) })
                    }
                }
            }

            // Справа: голографическая карточка `ФЛОТ` (только СИСТЕМА и ГАЛАКТИКА).
            Box(Modifier.weight(1f).fillMaxHeight()) {
            if (selected != HudTab.BASE && onFleetClick != null) {
                HudPressSurface(
                    onClick = onFleetClick,
                    modifier = Modifier.align(Alignment.CenterEnd).size(
                        width = if (compact) 88.dp else 96.dp,
                        height = 56.dp,
                    ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    HudAssetBg(HudAssets.FleetCardBg, Modifier.matchParentSize())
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
}

/** Трапециевидное крыло соседнего режима с тонкими горизонтальными линиями. */
@Composable
private fun DockWing(tab: HudTab, active: Boolean, onClick: () -> Unit) {
    HudPressSurface(
        onClick = onClick,
        // [V43-final] Трапеция `46 dp`: крупная иконка сверху и подпись внутри.
        modifier = Modifier.height(46.dp).widthIn(min = 84.dp)
            .sciFiChrome(
                ChamferedPanelShape(topLeft = 14.dp, topRight = 0.dp, bottomRight = 14.dp, bottomLeft = 0.dp),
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
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            HudAssetIcon(dockIcon(tab), 22.dp)
            ChromeLabel(tab.label, HudType.Tab)
        }
    }
}

/** Иконка режима для шара и крыльев дока. */
private fun dockIcon(tab: HudTab): Int = when (tab) {
    HudTab.GALAXY -> HudAssets.ModeGalaxy
    HudTab.SYSTEM -> HudAssets.ModeSystem
    HudTab.BASE -> HudAssets.ModeBase
}

// ---------- Визорные вставки ----------

/**
 * [V41] Четыре угловые вставки шлема вдоль краёв экрана, `Alpha(0.75f)`.
 *
 * Рисуются поверх 3D-сцены, но под кнопками HUD: стекло визора не должно
 * съедать тапы по доку и верхнему бару.
 */
@Composable
fun VisorEdges(
    modifier: Modifier = Modifier,
    alpha: Float = 0.65f,
    /** [V41-polish2] Нижний правый клин скрывается при открытой панели БАЗЫ. */
    hideBottomRight: Boolean = false,
) {
    // [V43-final] Рамку визора держим внутри safe-area: углы скруглённого
    // экрана не срезают боковые рейлы и угловые вставки.
    Box(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(4.dp),
    ) {
        // Боковые рейлы по периметру экрана.
        Image(
            painter = painterResource(HudAssets.VisorRailLeft),
            contentDescription = null,
            // [V43-fit] `Crop` вместо `FillBounds`: рейл больше не растянут по
            // высоте, а обрезан по своей пропорции `108 x 711`.
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight().width(8.dp),
            contentScale = ContentScale.Crop,
            alpha = alpha * 0.7f,
        )
        Image(
            painter = painterResource(HudAssets.VisorRailRight),
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(8.dp),
            contentScale = ContentScale.Crop,
            alpha = alpha * 0.7f,
        )
        // Тонкий циановый кант по всему периметру связывает рейлы и углы.
        Box(
            Modifier
                .matchParentSize()
                .border(1.dp, HudTokens.BorderActive.copy(alpha = 0.16f), HudChamferedPanel),
        )
        // [V41-polish2] Клинья `464 x 46` стали меньше: не налезают на
        // `ОПЕРАЦИИ`, `ДОМ`, `← ОБЗОР СИСТЕМЫ` и правую панель `БАЗЫ`.
        val visorModifier = Modifier.height(24.dp).width(196.dp)
        Image(
            painter = painterResource(HudAssets.VisorEdgeTopLeft),
            contentDescription = null,
            modifier = Modifier.align(Alignment.TopStart).then(visorModifier),
            contentScale = ContentScale.Fit,
            alpha = alpha,
        )
        Image(
            painter = painterResource(HudAssets.VisorEdgeTopRight),
            contentDescription = null,
            modifier = Modifier.align(Alignment.TopEnd).then(visorModifier),
            contentScale = ContentScale.Fit,
            alpha = alpha,
        )
        Image(
            painter = painterResource(HudAssets.VisorEdgeBottomLeft),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomStart).then(visorModifier),
            contentScale = ContentScale.Fit,
            alpha = alpha,
        )
        if (!hideBottomRight) {
            Image(
                painter = painterResource(HudAssets.VisorEdgeBottomRight),
                contentDescription = null,
                modifier = Modifier.align(Alignment.BottomEnd).then(visorModifier),
                contentScale = ContentScale.Fit,
                alpha = alpha,
            )
        }
    }
}

// ---------- Вкладки и кнопки действий панели БАЗА ----------

/** Три вкладки панели `БАЗА` на `hud_tab_active` / `hud_tab_inactive`. */
@Composable
fun V41HudTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
        labels.forEachIndexed { i, label ->
            val active = i == selected
            HudPressSurface(
                onClick = { if (!active) onSelect(i) },
                modifier = Modifier.weight(1f).height(if (compact) 28.dp else 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                HudAssetBg(
                    if (active) HudAssets.TabActive else HudAssets.TabInactive,
                    Modifier.matchParentSize(),
                    contentScale = ContentScale.Fit,
                )
                ChromeLabel(
                    label.uppercase(),
                    HudType.Tab,
                    color = if (active) HudTokens.BorderActive else HudTokens.TextSecondary,
                )
            }
        }
    }
}

/**
 * Кнопка действия на `hud_btn_action_glow` (основная) или
 * `hud_btn_action_normal` (обычная).
 */
@Composable
fun V41ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glow: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 32.dp,
) {
    HudPressSurface(
        onClick = if (enabled) onClick else null,
        modifier = modifier.height(height),
        contentAlignment = Alignment.Center,
    ) {
        HudAssetBg(
            if (glow) HudAssets.ActionGlow else HudAssets.ActionNormal,
            Modifier.matchParentSize(),
            alpha = if (enabled) 1f else 0.45f,
            contentScale = ContentScale.Crop,
        )
        ChromeLabel(
            label.uppercase(),
            HudType.Tab,
            color = if (enabled) HudTokens.TextPrimary else HudTokens.TextMuted,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}
