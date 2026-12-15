package com.voidalliances.app.ui.hud

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.atan2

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

private val PROFILE_CHROME_SHAPE = ChamferedPanelShape(
    topLeft = 10.dp,
    topRight = 2.dp,
    bottomRight = 10.dp,
    bottomLeft = 2.dp,
)
private val TOP_BUTTON_CHROME_SHAPE = SlantedIconButtonShape(8.dp)
private val TACTICAL_CHIP_SHAPE = ChamferedPanelShape(
    topLeft = 10.dp,
    topRight = 0.dp,
    bottomRight = 10.dp,
    bottomLeft = 0.dp,
)
private val FLEET_CARD_SHAPE = ChamferedPanelShape(
    topLeft = 10.dp,
    topRight = 2.dp,
    bottomRight = 12.dp,
    bottomLeft = 2.dp,
)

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
        width = if (active) 1.8.dp else 1.6.dp,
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
        // [V49] Трапеция ресурсов занимает ~46–49% ширины экрана, а не только
        // фиксированные 600 dp. Слайдер ширины масштабирует долю вокруг
        // опорных 600 dp; на 6 кнопках ГАЛАКТИКИ цель чуть уже и плавно
        // сжимается по реальному свободному месту между профилем и кнопками.
        val shownActions = actions.take(maxActions)
        val actionCount = shownActions.size.coerceAtLeast(1)
        val desiredBtnW = tuner.topButtonsSizeDp * 1.06f * btnScale
        val buttonsBlockWidth = desiredBtnW * actionCount +
            tuner.topButtonsGapDp * (actionCount - 1)
        val centerX = maxWidth.value / 2f
        val profileRight = tuner.profileWidthDp + tuner.profileOffsetX.coerceAtLeast(0f)
        val buttonsLeft = maxWidth.value - buttonsBlockWidth -
            tuner.topButtonsOffsetX.coerceAtLeast(0f)
        val freeHalf = minOf(
            centerX - (profileRight + 12f),
            (buttonsLeft - 12f) - centerX,
        )
        val resMaxWidth = (freeHalf * 2f).coerceAtLeast(360f)
        val resWidthFactor = (tuner.resTrapezoidMinWidthDp / 600f).coerceIn(0.70f, 1.25f)
        val resTargetFraction = (if (actionCount > 4) 0.455f else 0.485f) * resWidthFactor
        val resWidth = (maxWidth.value * resTargetFraction).coerceIn(360f, resMaxWidth)
        Row(
            Modifier
                .fillMaxWidth()
                .height(
                    maxOf(tuner.topBarHeightDp, tuner.resHeightDp, tuner.topButtonsSizeDp, topBtnHeightDp).dp,
                )
                // [V49] Единый скошенный металлический/стеклянный козырёк:
                // тёмно-синяя полоса с циановым бликом идёт из верхних углов
                // и плавно переходит в борта трапеции ресурсов.
                .drawBehind {
                    val yTop = -tuner.topMarginDp.dp.toPx()
                    val resTop = yTop + tuner.resOffsetY.dp.toPx()
                    val resBottom = resTop + resHeight.toPx()
                    val resCenterX = size.width / 2f + tuner.resOffsetX.dp.toPx()
                    val resHalfPx = resWidth.dp.toPx() / 2f
                    val innerLeft = resCenterX - resHalfPx
                    val innerRight = resCenterX + resHalfPx
                    val bandBottom = yTop + 9.dp.toPx()
                    val corner = 18.dp.toPx()
                    val canopy = Path().apply {
                        moveTo(0f, yTop + corner)
                        lineTo(corner, yTop)
                        lineTo(size.width - corner, yTop)
                        lineTo(size.width, yTop + corner)
                        lineTo(size.width, bandBottom)
                        lineTo(innerRight + 3.dp.toPx(), bandBottom)
                        lineTo(innerRight - 5.dp.toPx(), resBottom)
                        lineTo(innerLeft + 5.dp.toPx(), resBottom)
                        lineTo(innerLeft - 3.dp.toPx(), bandBottom)
                        lineTo(0f, bandBottom)
                        close()
                    }
                    drawPath(
                        canopy,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xD90A1B2B), Color(0x9910263D), Color(0x3310263D)),
                            startY = yTop,
                            endY = resBottom,
                        ),
                    )
                    val rim = HudTokens.BorderActive.copy(alpha = 0.62f * tuner.panelBorderAlpha)
                    drawPath(
                        canopy,
                        color = HudTokens.CyanGlow.copy(alpha = 0.75f * tuner.panelBorderAlpha),
                        style = Stroke(width = 5.dp.toPx()),
                    )
                    drawPath(canopy, color = rim, style = Stroke(width = 1.8.dp.toPx()))
                    // Верхний внутренний блик стекла.
                    drawLine(
                        Color(0x99B8F4FF),
                        Offset(corner, yTop + 1.4.dp.toPx()),
                        Offset(size.width - corner, yTop + 1.4.dp.toPx()),
                        1.2.dp.toPx(),
                    )
                    // Мягкое циановое свечение нижней кромки трапеции ресурсов.
                    val glowY = resBottom + 0.5.dp.toPx()
                    drawLine(
                        HudTokens.CyanGlow.copy(alpha = 0.90f * tuner.panelBorderAlpha),
                        Offset(innerLeft + 12.dp.toPx(), glowY),
                        Offset(innerRight - 12.dp.toPx(), glowY),
                        6.dp.toPx(),
                    )
                    drawLine(
                        HudTokens.BorderActive.copy(alpha = 0.92f * tuner.panelBorderAlpha),
                        Offset(innerLeft + 10.dp.toPx(), glowY),
                        Offset(innerRight - 10.dp.toPx(), glowY),
                        1.8.dp.toPx(),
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
                // [V49] Плотная стеклянная заливка и контрастная скошенная рамка `1.6 dp`.
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            HudTokens.PanelBgTop.copy(alpha = tuner.panelBgAlpha.coerceIn(0f, 1f)),
                            PROFILE_CHROME_SHAPE,
                        ),
                )
                HudAssetBg(HudAssets.TopProfileBg, Modifier.matchParentSize())
                Box(
                    Modifier
                        .matchParentSize()
                        .border(
                            1.6.dp,
                            HudTokens.BorderActive.copy(alpha = 0.52f * tuner.panelBorderAlpha),
                            PROFILE_CHROME_SHAPE,
                        ),
                )
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    HudGlyph(
                        HudIcons.Emblem,
                        20.dp,
                        HudTokens.BorderActive.copy(alpha = 0.95f),
                        modifier = Modifier.drawBehind {
                            drawCircle(
                                HudTokens.CyanGlow.copy(alpha = 0.60f * tuner.panelBorderAlpha),
                                radius = size.minDimension * 0.68f,
                            )
                        },
                    )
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
                    Modifier.padding(horizontal = 26.dp).fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    // [V47] `Σ` строго внутри левой части трапеции.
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
                    }
                    // [V47] Все 5 элементов (`Σ`, `MTL`, `GAS`, `CRY`, `VC`) равномерно
                    // распределены по всей внутренней ширине трапеции.
                    resources.forEach { resource ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                            // [V49] Стеклянная заливка, скошенная рамка `1.6 dp` и яркость иконок.
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .background(
                                        HudTokens.PanelBgTop.copy(alpha = tuner.panelBgAlpha.coerceIn(0f, 1f)),
                                        TOP_BUTTON_CHROME_SHAPE,
                                    ),
                            )
                            HudAssetBg(asset, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .border(
                                        1.6.dp,
                                        HudTokens.BorderActive.copy(alpha = 0.58f * tuner.panelBorderAlpha),
                                        TOP_BUTTON_CHROME_SHAPE,
                                    ),
                            )
                            Row(
                                Modifier.padding(horizontal = if (action.label != null) 4.dp else 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (action.label != null) 2.dp else 4.dp),
                            ) {
                                if (action.untinted) {
                                    HudAssetIcon(
                                        action.icon,
                                        iconSizeDp,
                                        modifier = Modifier.drawBehind {
                                            drawCircle(
                                                HudTokens.CyanGlow.copy(alpha = 0.58f * tuner.panelBorderAlpha),
                                                radius = size.minDimension * 0.66f,
                                            )
                                        },
                                    )
                                } else {
                                    HudGlyph(
                                        action.icon,
                                        iconSizeDp,
                                        if (action.active) HudTokens.BorderActive else HudTokens.TextPrimary,
                                        modifier = Modifier.drawBehind {
                                            drawCircle(
                                                HudTokens.CyanGlow.copy(alpha = 0.50f * tuner.panelBorderAlpha),
                                                radius = size.minDimension * 0.66f,
                                            )
                                        },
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
        // [V49] Многослойный мягкий радиальный циановый bloom вокруг шара.
        modifier = modifier.size(size).drawBehind {
            val r = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        HudTokens.CyanGlow.copy(alpha = 0.95f),
                        HudTokens.CyanGlow.copy(alpha = 0.48f),
                        HudTokens.CyanGlow.copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = r * 1.62f,
                ),
                radius = r * 1.62f,
                center = center,
            )
            drawCircle(HudTokens.CyanGlow.copy(alpha = 0.58f), radius = r * 1.24f, center = center)
            drawCircle(HudTokens.CyanGlow.copy(alpha = 0.42f), radius = r * 1.12f, center = center)
            drawCircle(
                HudTokens.BorderActive.copy(alpha = 0.22f),
                radius = r * 1.07f,
                center = center,
                style = Stroke(width = 1.4.dp.toPx()),
            )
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
                .border(2.4.dp, HudTokens.BorderActive, CircleShape)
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
 * Совместимая обёртка над [UnifiedBottomDock]: старые вызовы сохраняют
 * сигнатуру, но геометрия дока собирается заново в одном координатном блоке.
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
    /** Сохранено для совместимости: высота дока считается из геометрии. */
    height: Dp = 64.dp,
) {
    UnifiedBottomDock(
        selected = selected,
        onSelect = onSelect,
        modifier = modifier,
        opsCount = opsCount,
        opsExpanded = opsExpanded,
        onOpsClick = onOpsClick,
        onHomeClick = onHomeClick,
        baseActionLabel = baseActionLabel,
        onBaseActionClick = onBaseActionClick,
        fleetCount = fleetCount,
        onFleetClick = onFleetClick,
    )
}

private const val DOCK_WING_CHAMFER_DP = 14f
private const val DOCK_ORB_GLOW_FACTOR = 1.12f
private const val DOCK_LABEL_BOTTOM_DP = 8f
private const val DOCK_ORB_LABEL_CLEARANCE_DP = 5f

/** Внешний радиус свечения шара дока в dp HUD-масштаба. */
private fun unifiedDockOrbOuterRadiusDp(tuner: HudTunerConfig): Float =
    tuner.dockOrbSizeDp * tuner.dockOrbScale * 0.5f * DOCK_ORB_GLOW_FACTOR

/** Половина ширины дока по нижней внешней кромке крыльев (dp HUD-масштаба). */
private fun unifiedDockHalfWidthDp(tuner: HudTunerConfig): Float =
    unifiedDockOrbOuterRadiusDp(tuner) +
        tuner.dockWingGapDp.coerceAtLeast(0f) +
        tuner.dockWingWidthDp * tuner.dockWingScale +
        DOCK_WING_CHAMFER_DP

/**
 * [V47] Единый нижний док: один координатный блок, прижатый к нижней кромке.
 *
 * Все три подписи лежат на одной базовой линии `8 dp` от края экрана.
 * Центральный шар поднят так, чтобы даже его внешнее свечение заканчивалось
 * выше букв подписи. Крылья рисуются аналитическим `Path` с точной дугой
 * `arcTo` вокруг шара (радиус `orbOuterRadius + dockWingGapDp`), а внешние
 * нижние скосы стыкуются с линией визора.
 */
@Composable
fun UnifiedBottomDock(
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
) {
    val tuner = LocalHudTuner.current
    val others = HudTab.entries.filter { it != selected }
    val wingStart = others.getOrNull(0)
    val wingEnd = others.getOrNull(1)
    val labelScale = tuner.hudLabelTextScale
    val labelHeightDp = 13f * labelScale
    val orbSizeDp = (tuner.dockOrbSizeDp * tuner.dockOrbScale).coerceAtLeast(24f)
    val orbOuterRadiusDp = orbSizeDp * 0.5f * DOCK_ORB_GLOW_FACTOR
    val innerArcRadiusDp = orbOuterRadiusDp + tuner.dockWingGapDp.coerceAtLeast(0f)
    val wingWidthDp = (tuner.dockWingWidthDp * tuner.dockWingScale).coerceAtLeast(40f)
    val wingHeightDp = (tuner.dockWingHeightDp * tuner.dockWingScale).coerceAtLeast(28f)
    val labelTopFromBottom = DOCK_LABEL_BOTTOM_DP + labelHeightDp
    // [V49] `dockOrbLiftDp` теперь реально приподнимает шар над подписями.
    val orbLiftDp = tuner.dockOrbLiftDp.coerceIn(0f, 60f)
    val orbCenterFromBottom = labelTopFromBottom + DOCK_ORB_LABEL_CLEARANCE_DP +
        orbOuterRadiusDp + orbLiftDp
    val dockHeightDp = orbCenterFromBottom + orbOuterRadiusDp
    val footHalfDp = minOf(44f * labelScale, innerArcRadiusDp * 0.86f)
    val wingIconSizeDp = (tuner.dockWingIconSizeDp * tuner.dockWingScale).coerceAtLeast(16f)

    BoxWithConstraints(modifier.fillMaxWidth().height(dockHeightDp.dp)) {
        val widthDp = maxWidth.value
        val cxDp = widthDp / 2f + tuner.dockOffsetX
        Canvas(Modifier.matchParentSize()) {
            val H = size.height
            val ww = wingWidthDp.dp.toPx()
            val wh = wingHeightDp.dp.toPx()
            val R = innerArcRadiusDp.dp.toPx()
            val ch = DOCK_WING_CHAMFER_DP.dp.toPx()
            val foot = footHalfDp.dp.toPx().coerceAtMost(R * 0.9f)
            val arcCxDefault = (cxDp + tuner.dockOrbOffsetX).dp.toPx()
            val orbScreenY = dockHeightDp - orbCenterFromBottom + tuner.dockOrbOffsetY
            val arcCyDefault = orbScreenY.dp.toPx()

            fun wingPath(left: Boolean, centerX: Float, centerY: Float): Path {
                val top = H - wh
                val dyTop = (top - centerY).coerceIn(-R, R)
                val topHalf = kotlin.math.sqrt((R * R - dyTop * dyTop).coerceAtLeast(0f))
                val delta = kotlin.math.sqrt((R * R - foot * foot).coerceAtLeast(0f))
                val endY = (centerY + delta).coerceAtMost(H - 2f)
                val oval = Rect(centerX - R, centerY - R, centerX + R, centerY + R)
                val path = Path()
                if (left) {
                    val outerBottomX = centerX - R - ww - ch
                    val outerTopX = centerX - R - ww
                    val innerTopX = centerX - topHalf
                    path.moveTo(outerBottomX, H)
                    path.lineTo(outerTopX, top)
                    path.lineTo(innerTopX, top)
                    val startDeg = Math.toDegrees(
                        atan2((top - centerY).toDouble(), (innerTopX - centerX).toDouble()),
                    ).toFloat()
                    val endDeg = Math.toDegrees(
                        atan2((endY - centerY).toDouble(), (-foot).toDouble()),
                    ).toFloat()
                    var sweep = endDeg - startDeg
                    if (sweep > 0f) sweep -= 360f
                    path.arcTo(oval, startDeg, sweep, false)
                    path.lineTo(centerX - foot, H)
                } else {
                    val outerBottomX = centerX + R + ww + ch
                    val outerTopX = centerX + R + ww
                    val innerTopX = centerX + topHalf
                    path.moveTo(outerBottomX, H)
                    path.lineTo(outerTopX, top)
                    path.lineTo(innerTopX, top)
                    val startDeg = Math.toDegrees(
                        atan2((top - centerY).toDouble(), (innerTopX - centerX).toDouble()),
                    ).toFloat()
                    val endDeg = Math.toDegrees(
                        atan2((endY - centerY).toDouble(), foot.toDouble()),
                    ).toFloat()
                    var sweep = endDeg - startDeg
                    if (sweep < 0f) sweep += 360f
                    path.arcTo(oval, startDeg, sweep, false)
                    path.lineTo(centerX + foot, H)
                }
                path.close()
                return path
            }

            val fill = Brush.verticalGradient(
                listOf(
                    HudTokens.PanelBgTop.copy(alpha = 0.98f),
                    HudTokens.PanelBgBottom.copy(alpha = 1f),
                ),
            )
            val border = HudTokens.BorderActive.copy(alpha = 0.82f * tuner.panelBorderAlpha)
            val stroke = Stroke(width = 1.8.dp.toPx())
            // [V49] Плавная скошенная рампа состыкует внешние скосы крыльев
            // с нижней линией визора и доводит её до нижней кромки экрана.
            fun drawOuterRamp(left: Boolean, centerX: Float) {
                val top = H - wh
                val outerTopX = if (left) centerX - R - ww else centerX + R + ww
                val outerBottomX = if (left) centerX - R - ww - ch else centerX + R + ww + ch
                val outSign = if (left) -1f else 1f
                val rampOuterBottomX = outerBottomX + outSign * 18.dp.toPx()
                val rampOuterTopX = outerTopX + outSign * 5.dp.toPx()
                val rampMidY = top + (H - top) * 0.56f
                val rampMidX = outerTopX + outSign * 2.dp.toPx()
                val ramp = Path().apply {
                    moveTo(outerTopX, top)
                    lineTo(outerBottomX, H)
                    lineTo(rampOuterBottomX, H)
                    lineTo(rampMidX, rampMidY)
                    lineTo(rampOuterTopX, top)
                    close()
                }
                drawPath(
                    ramp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            HudTokens.BorderActive.copy(alpha = 0.20f * tuner.panelBorderAlpha),
                            HudTokens.CyanGlow.copy(alpha = 0.45f * tuner.panelBorderAlpha),
                            HudTokens.BorderActive.copy(alpha = 0.12f * tuner.panelBorderAlpha),
                        ),
                        startY = top,
                        endY = H,
                    ),
                )
                drawLine(
                    HudTokens.BorderActive.copy(alpha = 0.62f * tuner.panelBorderAlpha),
                    Offset(rampOuterTopX, top),
                    Offset(rampOuterBottomX, H),
                    1.4.dp.toPx(),
                )
                drawLine(
                    HudTokens.BorderActive.copy(alpha = 0.48f * tuner.panelBorderAlpha),
                    Offset(outerBottomX, H),
                    Offset(rampOuterBottomX, H),
                    2.dp.toPx(),
                )
            }
            if (wingStart != null) {
                drawOuterRamp(true, arcCxDefault + tuner.dockLeftWingOffsetX.dp.toPx())
            }
            if (wingEnd != null) {
                drawOuterRamp(false, arcCxDefault + tuner.dockRightWingOffsetX.dp.toPx())
            }
            if (wingStart != null) {
                val leftX = arcCxDefault + tuner.dockLeftWingOffsetX.dp.toPx()
                val leftY = arcCyDefault + tuner.dockLeftWingOffsetY.dp.toPx()
                val leftPath = wingPath(true, leftX, leftY)
                drawPath(leftPath, brush = fill)
                drawPath(
                    leftPath,
                    color = HudTokens.CyanGlow.copy(alpha = 0.70f * tuner.panelBorderAlpha),
                    style = Stroke(width = 4.dp.toPx()),
                )
                drawPath(leftPath, color = border, style = stroke)
            }
            if (wingEnd != null) {
                val rightX = arcCxDefault + tuner.dockRightWingOffsetX.dp.toPx()
                val rightY = arcCyDefault + tuner.dockRightWingOffsetY.dp.toPx()
                val rightPath = wingPath(false, rightX, rightY)
                drawPath(rightPath, brush = fill)
                drawPath(
                    rightPath,
                    color = HudTokens.CyanGlow.copy(alpha = 0.70f * tuner.panelBorderAlpha),
                    style = Stroke(width = 4.dp.toPx()),
                )
                drawPath(rightPath, color = border, style = stroke)
            }
        }
        Box(Modifier.matchParentSize()) {
            // Центральный шар: центр поднят над подписями с запасом 5 dp.
            val orbCx = cxDp + tuner.dockOrbOffsetX
            val orbTopDp = dockHeightDp - orbCenterFromBottom + tuner.dockOrbOffsetY - orbSizeDp / 2f
            BottomDockOrb(
                icon = dockIcon(selected),
                label = selected.label,
                modifier = Modifier.offset(
                    x = (orbCx - orbSizeDp / 2f).dp,
                    y = orbTopDp.dp,
                ),
                size = orbSizeDp.dp,
            )
            // Подпись активного режима на общей базовой линии 8 dp.
            Box(
                modifier = Modifier
                    .offset(
                        x = (cxDp - 80f).dp,
                        y = (dockHeightDp - DOCK_LABEL_BOTTOM_DP - labelHeightDp).dp,
                    )
                    .width(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                ChromeLabel(
                    selected.label,
                    HudType.Tab,
                    color = HudTokens.BorderActive,
                    scale = labelScale,
                )
            }
            // Левое крыло: иконка по центру над подписью, само крыло кликабельно.
            wingStart?.let { tab ->
                Box(
                    Modifier
                        .offset(
                            x = (cxDp - innerArcRadiusDp - wingWidthDp +
                                tuner.dockLeftWingOffsetX).dp,
                            y = (dockHeightDp - wingHeightDp + tuner.dockLeftWingOffsetY).dp,
                        )
                        .size(width = wingWidthDp.dp, height = wingHeightDp.dp),
                ) {
                    HudPressSurface(
                        onClick = { onSelect(tab) },
                        modifier = Modifier.matchParentSize().tunerTarget(TunerTarget.DOCK_LEFT_WING),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Column(
                            Modifier.padding(bottom = DOCK_LABEL_BOTTOM_DP.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            HudAssetIcon(dockIcon(tab), wingIconSizeDp.dp)
                            ChromeLabel(
                                tab.label,
                                HudType.Tab,
                                color = HudTokens.TextSecondary,
                                scale = labelScale,
                            )
                        }
                    }
                }
            }
            // Правое крыло.
            wingEnd?.let { tab ->
                Box(
                    Modifier
                        .offset(
                            x = (cxDp + innerArcRadiusDp +
                                tuner.dockRightWingOffsetX).dp,
                            y = (dockHeightDp - wingHeightDp + tuner.dockRightWingOffsetY).dp,
                        )
                        .size(width = wingWidthDp.dp, height = wingHeightDp.dp),
                ) {
                    HudPressSurface(
                        onClick = { onSelect(tab) },
                        modifier = Modifier.matchParentSize().tunerTarget(TunerTarget.DOCK_RIGHT_WING),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Column(
                            Modifier.padding(bottom = DOCK_LABEL_BOTTOM_DP.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            HudAssetIcon(dockIcon(tab), wingIconSizeDp.dp)
                            ChromeLabel(
                                tab.label,
                                HudType.Tab,
                                color = HudTokens.TextSecondary,
                                scale = labelScale,
                            )
                        }
                    }
                }
            }
            // Нижний левый блок: `◄ ДОМ` слева, `ОПЕРАЦИИ` справа, равного размера.
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp, bottom = 4.dp)
                    .offset(x = tuner.opsOffsetX.dp, y = tuner.opsOffsetY.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // [V49] Массивные тактические плитки: реальная высота `54 dp`,
                // ширина `ОПЕРАЦИИ` — `196 dp`, плотная заливка и объёмная рамка.
                val chipW = tuner.opsChipWidthDp.dp
                val chipH = tuner.opsChipHeightDp.dp
                val chipLabelScale = labelScale * 1.24f
                if (onHomeClick != null) {
                    HudPressSurface(
                        onClick = onHomeClick,
                        modifier = Modifier.size(width = chipW, height = chipH),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(
                                    HudTokens.PanelBgTop.copy(alpha = 0.88f * tuner.panelBgAlpha.coerceIn(0f, 1f)),
                                    TACTICAL_CHIP_SHAPE,
                                ),
                        )
                        HudAssetBg(
                            HudAssets.HomeBtnBg,
                            Modifier.matchParentSize(),
                            contentScale = ContentScale.FillBounds,
                        )
                        Box(
                            Modifier
                                .matchParentSize()
                                .border(
                                    1.6.dp,
                                    HudTokens.BorderActive.copy(alpha = 0.72f * tuner.panelBorderAlpha),
                                    TACTICAL_CHIP_SHAPE,
                                ),
                        )
                        Row(
                            Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            HudGlyph(HudIcons.HomeArrow, 22.dp, HudTokens.BorderActive)
                            ChromeLabel(
                                "◄ ДОМ",
                                HudType.Heading,
                                color = HudTokens.TextPrimary,
                                scale = chipLabelScale,
                            )
                        }
                    }
                }
                if (onOpsClick != null) {
                    HudPressSurface(
                        onClick = onOpsClick,
                        modifier = Modifier
                            .size(width = chipW, height = chipH)
                            .tunerTarget(TunerTarget.OPS_CHIP),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(
                                    HudTokens.PanelBgTop.copy(alpha = 0.88f * tuner.panelBgAlpha.coerceIn(0f, 1f)),
                                    TACTICAL_CHIP_SHAPE,
                                ),
                        )
                        HudAssetBg(
                            HudAssets.OpsBtnBg,
                            Modifier.matchParentSize(),
                            contentScale = ContentScale.FillBounds,
                        )
                        Box(
                            Modifier
                                .matchParentSize()
                                .border(
                                    1.8.dp,
                                    HudTokens.BorderActive.copy(alpha = 0.82f * tuner.panelBorderAlpha),
                                    TACTICAL_CHIP_SHAPE,
                                ),
                        )
                        Row(
                            Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            HudGlyph(HudIcons.Bolt, 22.dp, HudTokens.BorderActive)
                            ChromeLabel(
                                "ОПЕРАЦИИ · $opsCount",
                                HudType.Heading,
                                color = HudTokens.TextPrimary,
                                scale = chipLabelScale,
                            )
                        }
                        if (opsCount > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(5.dp).size(7.dp)
                                    .background(HudTokens.BadgeAmber, CircleShape),
                            )
                        }
                    }
                }
                if (baseActionLabel != null && onBaseActionClick != null) {
                    HudPressSurface(
                        onClick = onBaseActionClick,
                        modifier = Modifier.size(chipH),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(
                                    HudTokens.PanelBgTop.copy(alpha = 0.88f * tuner.panelBgAlpha.coerceIn(0f, 1f)),
                                    TACTICAL_CHIP_SHAPE,
                                ),
                        )
                        HudAssetBg(HudAssets.UtilSquareBg, Modifier.matchParentSize())
                        Box(
                            Modifier
                                .matchParentSize()
                                .border(
                                    1.6.dp,
                                    HudTokens.BorderActive.copy(alpha = 0.72f * tuner.panelBorderAlpha),
                                    TACTICAL_CHIP_SHAPE,
                                ),
                        )
                        HudGlyph(HudIcons.Wrench, 24.dp, HudTokens.BorderActive)
                    }
                }
            }
            // Карточка `ФЛОТ`: чертёжная сетка на фоне, крупная голограмма
            // корабля по центру-справа без обрезки, слово `ФЛОТ` внизу слева.
            if (selected != HudTab.BASE) {
                val fleetW = tuner.fleetCardWidthDp.dp
                val fleetH = tuner.fleetCardHeightDp.dp
                HudPressSurface(
                    onClick = onFleetClick ?: {},
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 4.dp)
                        .offset(x = tuner.fleetOffsetX.dp, y = tuner.fleetOffsetY.dp)
                        .size(width = fleetW, height = fleetH)
                        .tunerTarget(TunerTarget.FLEET_CARD),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(
                                HudTokens.PanelBgTop.copy(alpha = tuner.panelBgAlpha.coerceIn(0f, 1f)),
                                FLEET_CARD_SHAPE,
                            ),
                    )
                    HudAssetBg(
                        HudAssets.FleetCardBg,
                        Modifier.matchParentSize(),
                        contentScale = ContentScale.FillBounds,
                    )
                    // Тонкая голографическая чертёжная сетка (blueprint grid).
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(FLEET_CARD_SHAPE)
                            .drawBehind {
                                val step = 12.dp.toPx()
                                val gridColor = HudTokens.BorderActive.copy(
                                    alpha = 0.13f * tuner.panelBorderAlpha,
                                )
                                val lineWidth = 0.8.dp.toPx()
                                var x = step
                                while (x < size.width) {
                                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), lineWidth)
                                    x += step
                                }
                                var y = step
                                while (y < size.height) {
                                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), lineWidth)
                                    y += step
                                }
                                drawLine(
                                    HudTokens.BorderActive.copy(alpha = 0.18f * tuner.panelBorderAlpha),
                                    Offset(0f, size.height * 0.68f),
                                    Offset(size.width, size.height * 0.68f),
                                    1.dp.toPx(),
                                )
                            },
                    )
                    Box(
                        Modifier
                            .matchParentSize()
                            .border(
                                1.6.dp,
                                HudTokens.BorderActive.copy(alpha = 0.56f * tuner.panelBorderAlpha),
                                FLEET_CARD_SHAPE,
                            ),
                    )
                    HudGlyph(
                        HudIcons.Fleet,
                        size = (tuner.fleetCardHeightDp * 0.74f)
                            .coerceIn(32f, 86f).dp,
                        tint = HudTokens.BorderActive.copy(alpha = 0.96f),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                            .drawBehind {
                                drawCircle(
                                    HudTokens.CyanGlow.copy(alpha = 0.55f * tuner.panelBorderAlpha),
                                    radius = size.minDimension * 0.56f,
                                )
                            },
                    )
                    ChromeLabel(
                        "ФЛОТ",
                        HudType.Heading,
                        color = HudTokens.TextPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 9.dp),
                        scale = labelScale * 1.18f,
                    )
                    fleetCount?.let { count ->
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 3.dp, end = 3.dp)
                                .widthIn(min = 15.dp)
                                .height(14.dp)
                                .background(HudTokens.SlotBg, CircleShape)
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ChromeLabel(
                                count,
                                HudType.Micro,
                                color = HudTokens.TextPrimary,
                                scale = labelScale,
                            )
                        }
                    }
                }
            }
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
        val hudScale = (maxHeight.value / 640f) * userScale.coerceIn(0.90f, 1.10f)
        val dockHalfWidthDp = unifiedDockHalfWidthDp(tuner) * hudScale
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
        // [V49] Выразительные светящиеся вертикальные циановые бары визора
        // по центру левой и правой кромок экрана.
        Box(
            Modifier.matchParentSize().drawBehind {
                val barHeight = (size.height * 0.30f).coerceIn(64.dp.toPx(), 210.dp.toPx())
                val top = (size.height - barHeight) / 2f
                val xInset = (tuner.visorRailWidthDp.dp.toPx() * 0.5f + 2.dp.toPx())
                    .coerceAtLeast(3.dp.toPx())
                val glowA = (0.55f + 0.45f * visorAlpha).coerceIn(0f, 1f)
                fun drawBar(cx: Float) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                HudTokens.CyanGlow.copy(alpha = 0.88f * glowA),
                                HudTokens.CyanGlow.copy(alpha = 0.88f * glowA),
                                Color.Transparent,
                            ),
                            startY = top,
                            endY = top + barHeight,
                        ),
                        topLeft = Offset(cx - 7.dp.toPx(), top),
                        size = Size(14.dp.toPx(), barHeight),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                HudTokens.BorderActive.copy(alpha = 0.95f * glowA),
                                HudTokens.BorderActive,
                                HudTokens.BorderActive.copy(alpha = 0.95f * glowA),
                                Color.Transparent,
                            ),
                            startY = top,
                            endY = top + barHeight,
                        ),
                        topLeft = Offset(cx - 2.dp.toPx(), top),
                        size = Size(4.dp.toPx(), barHeight),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFE8FBFF).copy(alpha = 0.92f * glowA),
                                Color(0xFFE8FBFF).copy(alpha = 0.92f * glowA),
                                Color.Transparent,
                            ),
                            startY = top,
                            endY = top + barHeight,
                        ),
                        topLeft = Offset(cx - 0.7.dp.toPx(), top),
                        size = Size(1.4.dp.toPx(), barHeight),
                    )
                }
                drawBar(xInset)
                drawBar(size.width - xInset)
            },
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
