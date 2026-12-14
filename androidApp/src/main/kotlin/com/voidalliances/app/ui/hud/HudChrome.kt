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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.voidalliances.app.R
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound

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

/** [A1] Опорная высота чипа `ОПЕРАЦИИ` для пропорции ширины `150 : 38`. */
private const val OPS_CHIP_REFERENCE_HEIGHT_DP = 38f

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

/**
 * Одна строка без переноса: подписи V41 не рвутся и не обрезаются по краю.
 *
 * [V44] `scale` — живой масштаб текста из `HUD & 3D TUNER`: шрифт меняется
 * без перезапуска экрана.
 */
@Composable
private fun ChromeLabel(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: Color? = null,
    scale: Float = 1f,
) {
    val sized = if (scale == 1f) style else style.copy(fontSize = style.fontSize * scale)
    BasicText(
        text = text,
        modifier = modifier,
        style = if (color == null) sized else sized.copy(color = color),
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
    glowAlpha: Float = 0.30f,
    borderAlpha: Float = 1f,
    bgAlpha: Float = 1f,
): Modifier = this
    .drawBehind {
        if (glow) {
            for (i in 1..3) {
                drawCircle(
                    color = HudTokens.CyanGlow.copy(
                        alpha = (glowAlpha / i).coerceIn(0f, 1f),
                    ),
                    radius = size.maxDimension / 2f + i * 2.dp.toPx(),
                )
            }
        }
    }
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                (if (active) HudTokens.ActiveTabBgTop else HudTokens.PanelBgTop)
                    .copy(alpha = bgAlpha.coerceIn(0f, 1f)),
                (if (active) HudTokens.ActiveTabBgBottom else HudTokens.PanelBgBottom)
                    .copy(alpha = bgAlpha.coerceIn(0f, 1f)),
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
        color = (if (active) HudTokens.BorderActive else HudTokens.BorderDefault)
            .copy(alpha = borderAlpha.coerceIn(0f, 1f)),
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
    val tuner = LocalHudTuner.current
    Box(
        modifier = modifier
            .sciFiChrome(
                shape = shape,
                active = active,
                glow = glow,
                glowAlpha = tuner.trapezoidGlowAlpha,
                borderAlpha = tuner.panelBorderAlpha,
                bgAlpha = tuner.panelBgAlpha,
            )
            .padding(contentPadding),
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
    // [V44] Живые метрики верхнего бара из `HUD & 3D TUNER`.
    val tuner = LocalHudTuner.current
    val barHeight = tuner.topBarHeightDp.dp
    val resHeight = tuner.resTrapezoidHeightDp.dp
    val profileText = tuner.profileTextScale
    val resText = tuner.resValueTextScale
    val labelText = tuner.hudLabelTextScale
    // [V44c] Ряд кнопок экрана `ГАЛАКТИКА` (6 кнопок) — масштаб из вкладки
    // `ГАЛАКТИКА`; на 4 кнопках `СИСТЕМЫ`/`БАЗЫ` масштаб не меняется.
    val tabsScale = if (maxActions > 4) tuner.galaxyTabsScale.coerceIn(0.4f, 2.5f) else 1f
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // [V45] Без системного safeDrawing: отступ HUD только через tuner.safeLeftDp.
            // [V44] Регулируемый safe-area: левый слот прижат к левому краю,
            // правый — ровно к правому, без пустой дыры справа.
            .padding(
                start = tuner.safeLeftDp.dp,
                end = tuner.safeRightDp.dp,
                top = tuner.topMarginDp.dp,
                bottom = 0.dp,
            ),
    ) {
        // [V43-fit] Профиль, трапеция ресурсов и кнопки стоят в одном `Row`:
        // ширина делится слотами с весом, поэтому они не перекрываются.
        // [V45] Явная высота: контейнер не даёт дочерним fillMaxSize/fillMaxHeight
        // раздуться на весь экран. Строка растёт под крупнейший элемент тюнера.
        val btnScale = if (maxActions > 4) tuner.galaxyTabsScale.coerceIn(0.4f, 2.5f) else 1f
        val topBtnHeightDp = tuner.topButtonsSizeDp * 0.88f * btnScale
        // [A1-visual] Ширина трапеции: `~38–42%` кадра, но не больше свободного
        // места, чтобы не наехать на профиль и 6 правых кнопок `ГАЛАКТИКИ`.
        val resMaxWidth = (maxWidth.value * 0.42f).coerceAtLeast(360f)
        val resWidth = tuner.resTrapezoidMinWidthDp.coerceIn(360f, resMaxWidth)
        Row(
            Modifier
                .fillMaxWidth()
                .height(
                    maxOf(tuner.topBarHeightDp, tuner.resHeightDp, tuner.topButtonsSizeDp, topBtnHeightDp).dp,
                )
                // [A1-visual] Верхние декоративные крылья визора: идут от внешних
                // скосов трапеции почти по верхнему краю экрана, строго над
                // профилем и правыми кнопками.
                .drawBehind {
                    val stroke = 1.2.dp.toPx()
                    val color = HudTokens.BorderActive.copy(alpha = 0.22f * tuner.panelBorderAlpha)
                    // Строка начинается на `topMarginDp` ниже края экрана.
                    val yLine = -tuner.topMarginDp.dp.toPx() + 2.dp.toPx()
                    val outer = 12.dp.toPx()
                    val resHalfPx = resWidth.dp.toPx() / 2f
                    val innerLeft = size.width / 2f - resHalfPx
                    val innerRight = size.width / 2f + resHalfPx
                    drawLine(color, Offset(innerLeft, yLine), Offset(outer, yLine), stroke)
                    drawLine(color, Offset(innerRight, yLine), Offset(size.width - outer, yLine), stroke)
                    // Малые скосы вниз к углам, без разрыва с трапецией.
                    drawLine(color, Offset(outer, yLine), Offset(outer * 0.6f, yLine + 5.dp.toPx()), stroke)
                    drawLine(
                        color,
                        Offset(size.width - outer, yLine),
                        Offset(size.width - outer * 0.6f, yLine + 5.dp.toPx()),
                        stroke,
                    )
                },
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
                    .widthIn(
                        min = (tuner.profileWidthDp * 0.8f).dp,
                        max = tuner.profileWidthDp.dp,
                    )
                    .height(barHeight)
                    .offset(x = tuner.profileOffsetX.dp, y = tuner.profileOffsetY.dp)
                    .tunerTarget(TunerTarget.PROFILE),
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
                        ChromeLabel(playerTitle, HudType.Heading, scale = profileText * tuner.profileScale)
                        ChromeLabel(
                            contextLabel,
                            HudType.Micro,
                            color = HudTokens.TextSecondary,
                            scale = profileText * tuner.profileScale,
                        )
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
                modifier = Modifier
                    .height(resHeight)
                    .width(resWidth.dp)
                    // [A1-visual] Трапеция сидит вплотную к верхнему краю экрана:
                    // `resOffsetY = 0` плюс компенсация `topMarginDp` строки.
                    .offset(
                        x = tuner.resOffsetX.dp,
                        y = (tuner.resOffsetY - tuner.topMarginDp).dp,
                    )
                    .tunerTarget(TunerTarget.RESOURCES),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp).fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // [V43-final] `Σ` в светящемся кружке слева от `MTL`.
                    if (onSigmaClick != null) {
                        HudPressSurface(
                            onClick = onSigmaClick,
                            modifier = Modifier.size(tuner.resSigmaSizeDp.dp + 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(tuner.resSigmaSizeDp.dp)
                                    .drawBehind {
                                        val r = size.minDimension / 2f
                                        drawCircle(HudTokens.CyanGlow, radius = r * 1.35f)
                                        drawCircle(
                                            HudTokens.BorderActive.copy(alpha = 0.35f * tuner.hudButtonBorderAlpha),
                                            radius = r,
                                        )
                                    }
                                    .border(1.5.dp, HudTokens.BorderActive.copy(alpha = tuner.hudButtonBorderAlpha), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                ChromeLabel("Σ", HudType.Tab, color = HudTokens.BorderActive, scale = resText)
                            }
                        }
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(HudTokens.BorderDefault),
                        )
                    }
                    // [A1-visual] `MTL`, `GAS`, `CRY`, `VC` распределены
                    // равномерно по всей ширине трапеции.
                    Row(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        resources.forEach { resource ->
                            // [V41-polish2] Только иконка и сумма: без `MTL/GAS/CRY/VC`.
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (resource.untinted) {
                                    HudAssetIcon(resource.icon, tuner.resIconSizeDp.dp)
                                } else {
                                    HudGlyph(resource.icon, tuner.resIconSizeDp.dp, resource.tint)
                                }
                                ChromeLabel(
                                    resource.value,
                                    HudType.ResourceValue,
                                    color = resource.tint,
                                    scale = resText,
                                )
                            }
                        }
                    }
                }
            }

            // Справа: плотный ряд скошенных кнопок на `hud_top_btn_*`.
            // Слот с весом прижимает кнопки к краю и держит их вне трапеции.
            // [V46] Правые кнопки всегда управляются `TOP_BUTTONS` (`topButtonsOffsetX/Y`);
            // `GALAXY_TABS` привязан к ряду вкладок `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ`.
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .offset(
                        x = tuner.topButtonsOffsetX.dp,
                        y = tuner.topButtonsOffsetY.dp,
                    )
                    .tunerTarget(TunerTarget.TOP_BUTTONS),
            ) {
                val shown = actions.take(maxActions)
                val count = shown.size.coerceAtLeast(1)
                val totalGaps = tuner.topButtonsGapDp * (count - 1)
                val maxSlotBtnW = ((maxWidth.value - totalGaps) / count).coerceAtLeast(24f)
                // [V46] Почти квадратные тактические кнопки `1.06 : 0.88`,
                // на `ГАЛАКТИКЕ` пропорционально масштабируются через `galaxyTabsScale`
                // и не вытягиваются вертикально при росте `topButtonsSizeDp`.
                val desiredW = tuner.topButtonsSizeDp * 1.06f * tabsScale
                val btnW = minOf(desiredW, maxSlotBtnW)
                val btnH = btnW * (0.88f / 1.06f)
                val iconSizeDp = (btnH * 0.50f).coerceIn(14f, 32f).dp
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(
                        tuner.topButtonsGapDp.dp,
                        Alignment.End,
                    ),
                ) {
                    shown.forEachIndexed { index, action ->
                        val asset = when {
                            action.active -> HudAssets.TopBtnActive
                            index == shown.lastIndex -> HudAssets.TopBtnEndcap
                            else -> HudAssets.TopBtnNormal
                        }
                        HudPressSurface(
                            onClick = action.onClick,
                            modifier = Modifier.size(width = btnW.dp, height = btnH.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            HudAssetBg(asset, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                            Row(
                                Modifier.padding(horizontal = if (action.label != null) 4.dp else 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (action.label != null) 2.dp else 4.dp),
                            ) {
                                if (action.untinted) {
                                    HudAssetIcon(action.icon, iconSizeDp)
                                } else {
                                    HudGlyph(
                                        action.icon,
                                        iconSizeDp,
                                        if (action.active) HudTokens.BorderActive else HudTokens.TextPrimary,
                                    )
                                }
                                action.label?.let {
                                    ChromeLabel(
                                        it,
                                        HudType.Tab,
                                        color = HudTokens.TextPrimary,
                                        scale = labelText,
                                    )
                                }
                            }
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
        // [A1-visual] Свечение шара поджато: оно больше не забивает подпись
        // под шаром и нижнюю базовую линию дока.
        modifier = modifier.size(size).drawBehind {
            val r = this.size.minDimension / 2f
            drawCircle(HudTokens.CyanGlow.copy(alpha = 0.55f), radius = r * 1.12f)
            drawCircle(HudTokens.CyanGlow.copy(alpha = 0.45f), radius = r * 1.04f)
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
            // [V46] Иконка ~46% от диаметра шара: читается уверенно при любом размере.
            HudAssetIcon(icon, (size * 0.46f).coerceAtLeast(22.dp))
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
    // [V44] Живые метрики нижнего дока из `HUD & 3D TUNER`.
    val tuner = LocalHudTuner.current
    val dockHeight = tuner.dockHeightDp.dp
    val labelText = tuner.hudLabelTextScale

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // [V45] Без системного safeDrawing: отступ HUD только через tuner.safeLeftDp.
            .padding(
                start = tuner.safeLeftDp.dp,
                end = tuner.safeRightDp.dp,
                top = 0.dp,
                bottom = tuner.bottomMarginDp.dp,
            ),
    ) {
        // [V43-fit] Один `Row` вместо трёх наложенных слоёв: кнопки слева,
        // трапеция дока и карточка `ФЛОТ` делят ширину и не перекрываются.
        val compact = maxWidth < 900.dp
        val orbSizeDp = tuner.dockOrbSizeDp * tuner.dockOrbScale
        val wingHeightDp = tuner.dockWingHeightDp * tuner.dockWingScale
        // [V46] Запас высоты дока: шар + нижнее свечение + подпись активного экрана
        // всегда помещаются над нижним краем экрана без обрезки.
        val orbLiftExtraDp = (tuner.dockOrbLiftDp - 12f).coerceAtLeast(0f)
        val orbBlockHeightDp = orbSizeDp + tuner.dockOrbLabelGapDp + orbLiftExtraDp + 24f
        val dockRowHeightDp = maxOf(
            tuner.dockHeightDp,
            wingHeightDp + 8f,
            orbBlockHeightDp + 6f,
            tuner.opsChipHeightDp + 8f,
            tuner.fleetCardHeightDp + 8f,
        )
        Row(
            Modifier.fillMaxWidth().height(dockRowHeightDp.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // Слева: операции, `ДОМ` и утилита БАЗЫ.
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    // [A1] Небольшой зазор от угла рамки визора: чип `ОПЕРАЦИИ`
                    // больше не липнет к скошенному углу.
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HudPressSurface(
                        onClick = onOpsClick,
                        modifier = Modifier
                            // [A1] Ширина следует за высотой (пропорция `150 : 38`):
                            // при любом пресете HUD плашка держит форму и не сплющивается.
                            .width(
                                (tuner.opsChipHeightDp *
                                    (tuner.opsChipWidthDp / OPS_CHIP_REFERENCE_HEIGHT_DP)).dp,
                            )
                            .height(tuner.opsChipHeightDp.dp)
                            .offset(x = tuner.opsOffsetX.dp, y = tuner.opsOffsetY.dp)
                            .tunerTarget(TunerTarget.OPS_CHIP),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        HudAssetBg(
                            HudAssets.OpsBtnBg,
                            Modifier.matchParentSize(),
                            contentScale = ContentScale.FillBounds,
                        )
                        Row(
                            Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HudGlyph(HudIcons.Bolt, 17.dp, HudTokens.BorderActive)
                            ChromeLabel(
                                "ОПЕРАЦИИ · $opsCount",
                                HudType.Tab,
                                color = HudTokens.TextPrimary,
                                scale = labelText,
                            )
                        }
                        if (opsCount > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(4.dp).size(6.dp)
                                    .background(HudTokens.BadgeAmber, CircleShape),
                            )
                        }
                    }
                    if (onHomeClick != null) {
                        HudPressSurface(
                            onClick = onHomeClick,
                            modifier = Modifier.height(tuner.opsChipHeightDp.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            HudAssetBg(
                                HudAssets.HomeBtnBg,
                                Modifier.matchParentSize(),
                                contentScale = ContentScale.FillBounds,
                            )
                            Row(
                                Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                HudGlyph(HudIcons.HomeArrow, 17.dp, HudTokens.BorderActive)
                                ChromeLabel(
                                    "ДОМ",
                                    HudType.Tab,
                                    color = HudTokens.TextPrimary,
                                    scale = labelText,
                                )
                            }
                        }
                    }
                    if (baseActionLabel != null && onBaseActionClick != null) {
                        HudPressSurface(
                            onClick = onBaseActionClick,
                            modifier = Modifier.size(tuner.opsChipHeightDp.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            HudAssetBg(HudAssets.UtilSquareBg, Modifier.matchParentSize())
                            HudGlyph(HudIcons.Wrench, 18.dp, HudTokens.TextPrimary)
                        }
                    }
                }
            }

            // Центр: `hud_bottom_dock_bg` у нижнего края, крылья соседних режимов и шар.
            // [V46] Крылья и подпись под шаром выровнены по нижней линии дока, а сам шар
            // поднят над подписью, поэтому его нижнее кольцо не режется краем экрана.
            Box(
                modifier = Modifier
                    .height(dockRowHeightDp.dp)
                    .widthIn(min = if (compact) 272.dp else 300.dp)
                    // [A1-visual] Компенсация нижнего отступа контейнера: корпус
                    // крыльев стоит вплотную к нижней кромке экрана.
                    .offset(
                        x = tuner.dockOffsetX.dp,
                        y = (tuner.dockOffsetY + tuner.bottomMarginDp).dp,
                    )
                    .tunerTarget(TunerTarget.DOCK),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Image(
                    painter = painterResource(HudAssets.BottomDockBg),
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .matchParentSize(),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    wingStart?.let { tab ->
                        DockWing(
                            tab = tab,
                            active = false,
                            onClick = { onSelect(tab) },
                            offsetX = tuner.dockLeftWingOffsetX,
                            offsetY = tuner.dockLeftWingOffsetY,
                            wingScale = tuner.dockWingScale,
                            target = TunerTarget.DOCK_LEFT_WING,
                            // [A1-visual] Арка на правой (внутренней) грани.
                            cutOnRight = true,
                            cutRadius = (orbSizeDp / 2f + tuner.dockWingGapDp).dp,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        modifier = Modifier
                            .offset(
                                x = tuner.dockOrbOffsetX.dp,
                                y = (tuner.dockOrbOffsetY - orbLiftExtraDp).dp,
                            )
                            .tunerTarget(TunerTarget.DOCK_ORB)
                            .padding(start = (8f + tuner.dockWingGapDp).dp, end = (8f + tuner.dockWingGapDp).dp)
                            // [A1-visual] Подпись шара на той же нижней базовой
                            // линии, что подписи крыльев: `8 dp` от края экрана.
                            .padding(bottom = 8.dp),
                    ) {
                        BottomDockOrb(
                            icon = dockIcon(selected),
                            label = selected.label,
                            size = orbSizeDp.dp,
                        )
                        Spacer(Modifier.height(tuner.dockOrbLabelGapDp.coerceAtLeast(3f).dp))
                        Box(
                            Modifier
                                .background(HudTokens.PanelBgBottom.copy(alpha = 0.92f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ChromeLabel(
                                selected.label,
                                HudType.Tab,
                                color = HudTokens.BorderActive,
                                scale = labelText,
                            )
                        }
                    }
                    wingEnd?.let { tab ->
                        DockWing(
                            tab = tab,
                            active = false,
                            onClick = { onSelect(tab) },
                            offsetX = tuner.dockRightWingOffsetX,
                            offsetY = tuner.dockRightWingOffsetY,
                            wingScale = tuner.dockWingScale,
                            target = TunerTarget.DOCK_RIGHT_WING,
                            // [A1-visual] Арка на левой (внутренней) грани.
                            cutOnRight = false,
                            cutRadius = (orbSizeDp / 2f + tuner.dockWingGapDp).dp,
                        )
                    }
                }
            }

            // Справа: голографическая карточка `ФЛОТ` (только СИСТЕМА и ГАЛАКТИКА).
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (selected != HudTab.BASE) {
                    HudPressSurface(
                        onClick = onFleetClick ?: {},
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 4.dp)
                            .size(
                                width = tuner.fleetCardWidthDp.dp,
                                height = tuner.fleetCardHeightDp.dp,
                            )
                            .offset(x = tuner.fleetOffsetX.dp, y = tuner.fleetOffsetY.dp)
                            .tunerTarget(TunerTarget.FLEET_CARD),
                        // [A1-visual] Подпись `ФЛОТ` — в левом нижнем углу:
                        // текст и иконка больше не лежат поверх голограммы.
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        HudAssetBg(
                            HudAssets.FleetCardBg,
                            Modifier.matchParentSize(),
                            contentScale = ContentScale.FillBounds,
                        )
                        Column(
                            Modifier.padding(start = 10.dp, end = 8.dp, bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            ChromeLabel(
                                "ФЛОТ",
                                HudType.Tab,
                                color = HudTokens.TextPrimary,
                                scale = labelText,
                            )
                            fleetCount?.let {
                                ChromeLabel(
                                    it,
                                    HudType.Numeric,
                                    color = HudTokens.TextSecondary,
                                    scale = labelText,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * [A1-visual] Скошенное крыло дока с вогнутым дуговым вырезом (аркой) на
 * внутренней грани. Арка огибает внешнее кольцо центрального шара с ровным
 * зазором `dockWingGapDp`.
 */
private class DockWingShape(
    private val chamfer: Dp,
    private val cutRadius: Dp,
    /** `true` — вырез справа (левое крыло), `false` — слева (правое крыло). */
    private val cutOnRight: Boolean,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val ch = with(density) { chamfer.toPx() }
        val body = Path().apply {
            moveTo(ch, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - ch)
            lineTo(size.width - ch, size.height)
            lineTo(0f, size.height)
            close()
        }
        val r = with(density) { cutRadius.toPx() }
        if (r <= 0.01f) return Outline.Generic(body)
        // Круг с центром во внутреннем верхнем углу: сверху срезается
        // полукруглая арка под кольцо шара.
        val cut = Path().apply {
            addOval(
                Rect(
                    left = if (cutOnRight) size.width - r else -r,
                    top = -r,
                    right = if (cutOnRight) size.width + r else r,
                    bottom = r,
                ),
            )
        }
        return Outline.Generic(Path.combine(PathOperation.Difference, body, cut))
    }
}

/** Трапециевидное крыло соседнего режима с тонкими горизонтальными линиями. */
@Composable
private fun DockWing(
    tab: HudTab,
    active: Boolean,
    onClick: () -> Unit,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    wingScale: Float = 1f,
    target: TunerTarget = TunerTarget.DOCK,
    /** [A1-visual] Дуговой вырез на правой (внутренней) грани. */
    cutOnRight: Boolean = false,
    /** [A1-visual] Радиус арки; `0` — обычная скошенная трапеция. */
    cutRadius: Dp = 0.dp,
) {
    val tuner = LocalHudTuner.current
    val wingShape = DockWingShape(
        chamfer = 14.dp,
        cutRadius = cutRadius,
        cutOnRight = cutOnRight,
    )
    HudPressSurface(
        onClick = onClick,
        // [V43-final] Трапеция `46 dp`: крупная иконка сверху и подпись внутри.
        // [V44] Размеры трапеции и иконки — из `HUD & 3D TUNER`.
        modifier = Modifier
            .offset(x = offsetX.dp, y = offsetY.dp)
            .tunerTarget(target)
            .height((tuner.dockWingHeightDp * wingScale).dp)
            .widthIn(min = (tuner.dockWingWidthDp * wingScale).dp)
            .sciFiChrome(
                wingShape,
                active = active,
                // [V46] Корпус крыльев дока всегда сохраняет скошенную форму, тёмную
                // заливку и голубую обводку — `hudButtonBorderAlpha` гасит только
                // внутренние декоративные линии.
                borderAlpha = if (active) 1f else (0.78f * tuner.panelBorderAlpha).coerceIn(0.45f, 1f),
                bgAlpha = if (active) 0.96f else (0.88f * tuner.panelBgAlpha).coerceIn(0.60f, 0.96f),
            )
            .drawBehind {
                val inset = 5.dp.toPx()
                repeat(2) { line ->
                    val y = size.height * (0.5f + (line - 0.5f) * 0.7f)
                    drawLine(
                        color = HudTokens.BorderDefault.copy(alpha = tuner.hudButtonBorderAlpha),
                        start = Offset(inset, y),
                        end = Offset(size.width - inset, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            },
        // [A1-visual] Подпись крыла на общей нижней базовой линии дока.
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp).padding(bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // [V44] Крупная иконка режима сверху и подпись снизу внутри трапеции.
            HudAssetIcon(dockIcon(tab), (tuner.dockWingIconSizeDp * wingScale).dp)
            ChromeLabel(
                tab.label,
                HudType.Tab,
                scale = tuner.hudLabelTextScale,
            )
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
    /** [A1-visual] Пресет масштаба HUD: разрыв нижнего канта идёт по доку. */
    userScale: Float = 1f,
) {
    // [V44] Все параметры визора — из `HUD & 3D TUNER`: включение, альфа,
    // толщина канта, ширина и прозрачность рейлов.
    val tuner = LocalHudTuner.current
    if (!tuner.visorEnabled) return
    val visorAlpha = tuner.visorAlpha
    // [V43-final] Рамку визора держим внутри safe-area: углы скруглённого
    // экрана не срезают боковые рейлы и угловые вставки.
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            // [V45] Без системного safeDrawing: визор на всю ширину.
            .padding(tuner.visorRailMarginDp.dp)
            .tunerTarget(TunerTarget.VISOR_DECOR),
    ) {
        // [A1-visual] Ширина вырезa под док в экранных dp: док живёт внутри
        // `HudOverlay` со своим плотным масштабом.
        val hudScale = (maxHeight.value / 640f) * userScale.coerceIn(0.85f, 1.05f)
        val dockHalfWidthDp =
            ((tuner.dockWingWidthDp * 2f + tuner.dockOrbSizeDp) * 0.5f + 14f) * hudScale
        // Боковые рейлы по периметру экрана.
        Image(
            painter = painterResource(HudAssets.VisorRailLeft),
            contentDescription = null,
            // [V43-fit] `Crop` вместо `FillBounds`: рейл больше не растянут по
            // высоте, а обрезан по своей пропорции `108 x 711`.
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight()
                .width(tuner.visorRailWidthDp.dp),
            contentScale = ContentScale.Crop,
            alpha = visorAlpha * tuner.visorRailAlpha,
        )
        Image(
            painter = painterResource(HudAssets.VisorRailRight),
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                .width(tuner.visorRailWidthDp.dp),
            contentScale = ContentScale.Crop,
            alpha = visorAlpha * tuner.visorRailAlpha,
        )
        // [A1-visual] Кант визора по периметру с разрывом в центре нижнего
        // края: линия стыкуется с внешними скосами крыльев дока и позади
        // самого дока НЕ рисуется.
        if (tuner.visorBorderWidthDp > 0f) {
            val borderWidth = tuner.visorBorderWidthDp.dp
            Box(Modifier.matchParentSize().drawBehind {
                val t = borderWidth.toPx()
                val c = HudTokens.BorderActive.copy(alpha = 0.16f)
                val half = size.width / 2f
                val dockHalfWidth = dockHalfWidthDp.dp.toPx()
                // Верх, левый и правый рейлы.
                drawLine(c, Offset(0f, t / 2f), Offset(size.width, t / 2f), t)
                drawLine(c, Offset(t / 2f, 0f), Offset(t / 2f, size.height), t)
                drawLine(c, Offset(size.width - t / 2f, 0f), Offset(size.width - t / 2f, size.height), t)
                // Низ двумя сегментами с зазором под док.
                drawLine(c, Offset(0f, size.height - t / 2f), Offset(half - dockHalfWidth, size.height - t / 2f), t)
                drawLine(
                    c,
                    Offset(half + dockHalfWidth, size.height - t / 2f),
                    Offset(size.width, size.height - t / 2f),
                    t,
                )
            })
        }
        // [V41-polish2] Клинья `464 x 46` стали меньше: не налезают на
        // `ОПЕРАЦИИ`, `ДОМ`, `← ОБЗОР СИСТЕМЫ` и правую панель `БАЗЫ`.
        val visorModifier = Modifier.height(24.dp).width(196.dp)
        Image(
            painter = painterResource(HudAssets.VisorEdgeTopLeft),
            contentDescription = null,
            modifier = Modifier.align(Alignment.TopStart).then(visorModifier),
            contentScale = ContentScale.Fit,
            alpha = visorAlpha,
        )
        Image(
            painter = painterResource(HudAssets.VisorEdgeTopRight),
            contentDescription = null,
            modifier = Modifier.align(Alignment.TopEnd).then(visorModifier),
            contentScale = ContentScale.Fit,
            alpha = visorAlpha,
        )
        Image(
            painter = painterResource(HudAssets.VisorEdgeBottomLeft),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomStart).then(visorModifier),
            contentScale = ContentScale.Fit,
            alpha = visorAlpha,
        )
        if (!hideBottomRight) {
            Image(
                painter = painterResource(HudAssets.VisorEdgeBottomRight),
                contentDescription = null,
                modifier = Modifier.align(Alignment.BottomEnd).then(visorModifier),
                contentScale = ContentScale.Fit,
                alpha = visorAlpha,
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
                    scale = LocalHudTuner.current.panelTitleTextScale,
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
            modifier = Modifier.padding(horizontal = 7.dp),
            scale = LocalHudTuner.current.panelBodyTextScale,
        )
    }
}

/**
 * [A1] Компактная кнопка возврата `← СИСТЕМА` в стиле Visor HUD v2.2.
 *
 * Скошенная рамка `ChamferedPanelShape`, высота и тач-таргет не меньше `40 dp`.
 * Тап даёт звук `UI_TAP`; обработчик перехода передаёт вызывающий экран.
 */
@Composable
fun HudBackButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tuner = LocalHudTuner.current
    HudPressSurface(
        onClick = {
            TacticalAudioEngine.play(TacticalSound.UI_TAP)
            onClick()
        },
        modifier = modifier
            .heightIn(min = 40.dp)
            .sciFiChrome(
                ChamferedPanelShape(
                    topLeft = 10.dp,
                    topRight = 0.dp,
                    bottomRight = 10.dp,
                    bottomLeft = 0.dp,
                ),
                borderAlpha = tuner.hudButtonBorderAlpha.coerceAtLeast(0.55f),
                bgAlpha = tuner.panelBgAlpha.coerceIn(0.65f, 1f),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChromeLabel(
                "←",
                HudType.Tab,
                color = HudTokens.BorderActive,
                scale = tuner.hudLabelTextScale,
            )
            ChromeLabel(
                label.uppercase(),
                HudType.Tab,
                color = HudTokens.TextPrimary,
                scale = tuner.hudLabelTextScale,
            )
        }
    }
}
