package com.voidalliances.app.ui.hud

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.R
import com.voidalliances.app.ui.NineSliceImage
import com.voidalliances.app.ui.VisorIcon
import com.voidalliances.app.ui.VisorIcons
import com.voidalliances.app.ui.nineSliceInsetsFor
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.voidalliances.core.model.BuildingType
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

/** [V54] Альфа единого тонкого контура визора. */
private const val VISOR_STROKE_ALPHA = 0.52f

/** [V62d-1] Глубокое тёмно-циановое стекло визора. */
private val VISOR_GLASS_TOP = Color(0xFF0D2736)
private val VISOR_GLASS_BOTTOM = Color(0xFF071722)

/** [V62d-1] Холодно-циановая 1dp-окантовка тёмного стекла Compose. */
private val VISOR_STEEL_EDGE = Color(0xFF4EB2C8)

/** [V62a] Спокойное тёмно-синее матовое стекло чипов (`#081624`). */
private val CALM_GLASS_TOP = Color(0xFF0C1E2E)
private val CALM_GLASS_BOTTOM = Color(0xFF081624)

/** [V60b] Масштаб блока: локальный `scale` умножается на `globalHudScale`. */
private fun HudElementTune.effScale(tuner: HudTunerConfig): Float =
    (scale * tuner.globalHudScale).coerceIn(0.20f, 3.0f)

/** [V60b] Стеклянная подложка Compose для режима `useAsset = false`. */
@Composable
private fun GlassPanelBg(
    shape: Shape,
    bgAlpha: Float,
    borderAlpha: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        VISOR_GLASS_TOP.copy(alpha = bgAlpha.coerceIn(0f, 1f)),
                        VISOR_GLASS_BOTTOM.copy(alpha = bgAlpha.coerceIn(0f, 1f)),
                    ),
                ),
            )
            .then(
                if (borderAlpha > 0.001f) {
                    Modifier.border(1.dp, VISOR_STEEL_EDGE.copy(alpha = borderAlpha.coerceIn(0f, 1f)), shape)
                } else {
                    Modifier
                },
            ),
    )
}

/**
 * [V61] Мягкое циановое свечение блока под контентом. При `glowAlpha = 0f`
 * не рисуется вообще — ползунок «Свечение» честно отключает bloom.
 */
private fun Modifier.tunerGlow(
    glowAlpha: Float,
    spreadDp: Float = 5f,
    cornerDp: Float = 8f,
): Modifier = drawBehind {
    val g = glowAlpha.coerceIn(0f, 1f)
    if (g <= 0.01f) return@drawBehind
    val spread = spreadDp.dp.toPx()
    val r = androidx.compose.ui.geometry.CornerRadius(cornerDp.dp.toPx() + spread * 0.25f)
    for (i in 3 downTo 1) {
        val e = spread * (i / 3f)
        drawRoundRect(
            color = HudTokens.CyanGlow.copy(alpha = (g * 0.28f / i).coerceIn(0f, 1f)),
            topLeft = Offset(-e, -e),
            size = Size(size.width + e * 2f, size.height + e * 2f),
            cornerRadius = r,
        )
    }
}

/** [V61] Независимый масштаб подложки/PNG: иконки и текст не искажаются. */
private fun Modifier.bgScaled(tune: HudElementTune): Modifier = graphicsLayer {
    clip = false
    scaleX = tune.bgScaleX.coerceIn(0.50f, 2.00f)
    scaleY = tune.bgScaleY.coerceIn(0.50f, 2.00f)
}

/** [V61] Честная тонкая рамка блока: рисуется только при `borderAlpha > 0f`. */
@Composable
private fun BoxScope.AssetBorder(shape: Shape, alpha: Float) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.001f) return
    Box(Modifier.matchParentSize().border(1.dp, VISOR_STEEL_EDGE.copy(alpha = a), shape))
}

/** [V61] Обрезка PNG дока по линии верха крыльев: убирает арку и ступеньки сверху. */
private class DockWingsClipShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val top = size.height * 0.36f
        val path = Path().apply {
            moveTo(0f, top)
            lineTo(size.width, top)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

private val DOCK_WINGS_CLIP_SHAPE = DockWingsClipShape()

/** [V63a] Половина PNG дока: вырезает центральную арку целиком, оставляя только крылья. */
private class DockHalfClipShape(private val rightHalf: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path().apply {
            if (rightHalf) {
                val left = size.width * 0.645f
                moveTo(left, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(left, size.height)
            } else {
                val right = size.width * 0.355f
                moveTo(0f, 0f)
                lineTo(right, 0f)
                lineTo(right, size.height)
                lineTo(0f, size.height)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

private val DOCK_LEFT_HALF_SHAPE = DockHalfClipShape(false)
private val DOCK_RIGHT_HALF_SHAPE = DockHalfClipShape(true)

private val RES_GLASS_SHAPE = ChamferedPanelShape(
    topLeft = 14.dp,
    topRight = 14.dp,
    bottomRight = 6.dp,
    bottomLeft = 6.dp,
)

/**
 * [V59a] Ширина трапеции ресурсов в dp масштаба HUD (`~37%` ширины экрана при
 * дефолтном `resTrapezoidMinWidthDp = 420f`, пропорционально масштабируется
 * ползунком тюнера и не падает ниже `resTrapezoidMinWidthDp`).
 */
private fun computeResTrapezoidWidthDp(fullWidthHudDp: Float, tuner: HudTunerConfig): Float {
    val defaultMin = HudTunerConfig.DEFAULT.resTrapezoidMinWidthDp.coerceAtLeast(1f)
    val tunerRatio = (tuner.resTrapezoidMinWidthDp / defaultMin).coerceIn(0.6f, 1.8f)
    return maxOf(tuner.resTrapezoidMinWidthDp, fullWidthHudDp * 0.37f * tunerRatio)
}

private val PROFILE_CHROME_SHAPE = ChamferedPanelShape(
    topLeft = 12.dp,
    topRight = 3.dp,
    bottomRight = 12.dp,
    bottomLeft = 3.dp,
)
private val TOP_BUTTON_CHROME_SHAPE = SlantedIconButtonShape(10.dp)

/** [V62c] Реальная пропорция непрозрачного PNG `hud_top_btn_normal/endcap` (122×94). */
private const val TOP_BTN_ASSET_ASPECT = 122f / 94f

/** [V62c] Реальный `srcOffset/srcSize` (alpha > 8) PNG верхних кнопок. */
private fun topButtonSrcRect(asset: Int): Pair<IntOffset, IntSize> = when (asset) {
    // hud_top_btn_active.png: 164×131, непрозрачный bbox 5..159 × 6..126.
    HudAssets.TopBtnActive -> IntOffset(5, 6) to IntSize(154, 120)
    // hud_top_btn_normal/endcap.png: 129×101, bbox 4..126 × 4..98.
    else -> IntOffset(4, 4) to IntSize(122, 94)
}

/**
 * [V62c] Оригинальная PNG-подложка верхней кнопки целиком: металлическая
 * рамка и фаски не обрезаются `SlantedIconButtonShape` и не зумируются.
 */
@Composable
private fun TopButtonPng(
    asset: Int,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    val image = ImageBitmap.imageResource(asset)
    Canvas(modifier.graphicsLayer { clip = false }) {
        val (srcOffset, srcSize) = topButtonSrcRect(asset)
        drawImage(
            image = image,
            srcOffset = srcOffset,
            srcSize = srcSize,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            alpha = alpha.coerceIn(0f, 1f),
        )
    }
}
private val TACTICAL_CHIP_SHAPE = ChamferedPanelShape(
    topLeft = 12.dp,
    topRight = 0.dp,
    bottomRight = 12.dp,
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
    val DockOrbRing = R.drawable.hud_dock_orb_ring
    val FleetCardBg = R.drawable.hud_fleet_card_bg
    val PanelFrameBg = R.drawable.hud_panel_frame_bg
    val ModalCloseBg = R.drawable.hud_modal_close_bg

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
    val ActionMuted = R.drawable.hud_btn_action_muted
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

    // Иконки построек (`drawable-nodpi/ic_bldg_*`)
    val BldgMine = R.drawable.ic_bldg_mine
    val BldgLab = R.drawable.ic_bldg_lab
    val BldgHabitat = R.drawable.ic_bldg_habitat
    val BldgShipyard = R.drawable.ic_bldg_shipyard
    val BldgDefense = R.drawable.ic_bldg_defense
}

/** [V60a] Готовая PNG-иконка постройки; `ic_bldg_*` есть для 5 типов из 11. */
@DrawableRes
fun hudBuildingIconRes(type: BuildingType): Int = when (type) {
    BuildingType.HQ -> HudAssets.BldgHabitat
    BuildingType.METAL_MINE,
    BuildingType.GAS_EXTRACTOR,
    BuildingType.CRYSTAL_SYNTHESIZER -> HudAssets.BldgMine
    BuildingType.STORAGE -> HudAssets.BldgHabitat
    BuildingType.SHIPYARD -> HudAssets.BldgShipyard
    BuildingType.BARRACKS -> HudAssets.BldgHabitat
    BuildingType.SCANNER,
    BuildingType.TECH_LAB,
    BuildingType.TRADE_HUB -> HudAssets.BldgLab
    BuildingType.ORBITAL_DEFENSE -> HudAssets.BldgDefense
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
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    val sized = if (scale == 1f) style else style.copy(fontSize = style.fontSize * scale)
    BasicText(
        text = text,
        modifier = modifier,
        style = if (color == null) sized else sized.copy(color = color),
        maxLines = 1,
        softWrap = false,
        overflow = overflow,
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

/** [V63a] Уровень статуса империи для маячка на крыле `ИМПЕРИЯ`. */
enum class EmpireAlertLevel { NONE, AMBER, RED }

/**
 * Верхний бар V41: профиль и контекст слева, трапеция ресурсов по центру,
 * ряд скошенных кнопок справа. Высота роли `46 dp`.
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
    /** [V63a] Показывать ли значок `Σ` (скрыт на экране `БАЗА`). */
    showSigma: Boolean = (onSigmaClick != null),
    /** [V63a] Сводка добычи/склада для 3-секундного тултипа по тапу на ресурсы. */
    productionTooltipText: String? = null,
    /** [V63a] Стрелки перелистывания систем на экране `СИСТЕМА`. */
    onPrevContext: (() -> Unit)? = null,
    onNextContext: (() -> Unit)? = null,
    /** [V43] Сколько скошенных кнопок помещается: `4` на `СИСТЕМЕ`/`БАЗЕ`, `6` на `ГАЛАКТИКЕ`. */
    maxActions: Int = MAX_TOP_ACTIONS,
) {
    // [V44] Живые метрики верхнего бара из `HUD & 3D TUNER`.
    val tuner = LocalHudTuner.current
    val resTune = tuner.resourcesBar
    val profTune = tuner.profileBlock
    val tbTune = tuner.topRightButtons
    val resHeight = (if (resTune.height > 0f) resTune.height else tuner.resTrapezoidHeightDp).dp
    val profileText = tuner.profileTextScale
    val resText = tuner.resValueTextScale
    val labelText = tuner.hudLabelTextScale
    // [V44c] Ряд кнопок экрана `ГАЛАКТИКА` (6 кнопок) — масштаб из вкладки
    // `ГАЛАКТИКА`; на 4 кнопках `СИСТЕМЫ`/`БАЗЫ` масштаб не меняется.
    val tabsScale = if (maxActions > 4) tuner.galaxyTabsScale.coerceIn(0.4f, 2.5f) else 1f
    val topBtnHeightDp = if (tbTune.height > 0f) tbTune.height else tuner.topButtonsSizeDp * tabsScale
    val barHeightDp = maxOf(tuner.topBarHeightDp, tuner.resHeightDp, tuner.topButtonsSizeDp, topBtnHeightDp)

    var showTooltip by remember { mutableStateOf(false) }
    var tooltipSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(showTooltip, tooltipSeq) {
        if (showTooltip) {
            delay(3000L)
            showTooltip = false
        }
    }

    SubcomposeLayout(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = tuner.safeLeftDp.dp,
                end = tuner.safeRightDp.dp,
                top = tuner.topMarginDp.dp,
                bottom = 0.dp,
            ),
    ) { constraints ->
        val maxW = constraints.maxWidth
        val maxWDp = maxW.toDp().value
        val barH = barHeightDp.dp.roundToPx()
        val gapPx = 8.dp.roundToPx()

        val profW = if (profTune.width > 0f) profTune.width else tuner.profileWidthDp
        val profH = if (profTune.height > 0f) profTune.height else tuner.topBarHeightDp
        val profGap = profTune.gap.coerceAtLeast(-6f)

        val shown = actions.take(maxActions)
        val count = shown.size.coerceAtLeast(1)
        val tbGap = maxOf(4f, tuner.topButtonsGapDp + tbTune.gap).coerceAtMost(12f)
        val maxButtonsW = (maxWDp * 0.44f).coerceAtLeast(140f)
        val desiredBtnSize = if (tbTune.width > 0f) {
            tbTune.width
        } else if (tbTune.height > 0f) {
            tbTune.height
        } else {
            tuner.topButtonsSizeDp * tabsScale
        }
        val maxSlotBtnSize = ((maxButtonsW - tbGap * (count - 1)) / count).coerceAtLeast(26f)
        val btnSizeDp = minOf(desiredBtnSize, maxSlotBtnSize)
        val buttonsBlockWidthDp = btnSizeDp * count + tbGap * (count - 1)

        val profilePlaceables = subcompose("profile") {
            HudPressSurface(
                onClick = onProfileClick,
                modifier = Modifier
                    .widthIn(min = (profW * 0.8f).dp, max = profW.dp)
                    .height(profH.dp)
                    .offset(
                        x = (tuner.profileOffsetX + profTune.offsetX).dp,
                        y = (tuner.profileOffsetY + profTune.offsetY).dp,
                    )
                    .graphicsLayer {
                        alpha = profTune.alpha
                        val s = profTune.effScale(tuner)
                        scaleX = s
                        scaleY = s
                    }
                    .tunerTarget(TunerTarget.PROFILE),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .tunerGlow(profTune.glowAlpha, 4f, 6f)
                        .bgScaled(profTune),
                ) {
                    if (profTune.useAsset) {
                        HudAssetBg(
                            HudAssets.TopProfileBg,
                            Modifier.matchParentSize(),
                            alpha = profTune.bgAlpha,
                            contentScale = ContentScale.FillBounds,
                        )
                    } else {
                        GlassPanelBg(
                            PROFILE_CHROME_SHAPE,
                            profTune.bgAlpha,
                            profTune.borderAlpha,
                            Modifier.matchParentSize(),
                        )
                    }
                }
                AssetBorder(PROFILE_CHROME_SHAPE, profTune.borderAlpha)
                Row(
                    Modifier
                        .graphicsLayer {
                            translationX = profTune.contentOffsetX.dp.toPx()
                            translationY = profTune.contentOffsetY.dp.toPx()
                        }
                        .padding(
                            start = (12f + profGap + profTune.paddingH).coerceAtLeast(4f).dp,
                            end = (16f + profGap + profTune.paddingH).coerceAtLeast(14f).dp,
                            top = profTune.paddingV.coerceAtLeast(0f).dp,
                            bottom = profTune.paddingV.coerceAtLeast(0f).dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((9f + profGap).coerceAtLeast(2f).dp),
                ) {
                    HudGlyph(
                        HudIcons.Emblem,
                        28.dp * profTune.iconScale,
                        HudTokens.TextPrimary,
                        modifier = Modifier.offset(
                            x = profTune.iconOffsetX.dp,
                            y = profTune.iconOffsetY.dp,
                        ),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .offset(x = profTune.textOffsetX.dp, y = profTune.textOffsetY.dp)
                            .padding(vertical = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ChromeLabel(
                            playerTitle,
                            HudType.Heading,
                            scale = profileText * tuner.profileScale * profTune.textScale,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ChromeLabel(
                                contextLabel,
                                HudType.Caption.copy(fontSize = 9.sp, lineHeight = 11.sp),
                                color = HudTokens.TextSecondary,
                                scale = profileText * tuner.profileScale * profTune.textScale,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (onPrevContext != null && onNextContext != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    @Composable
                                    fun stepChip(glyph: String, onStep: () -> Unit) {
                                        Box(
                                            Modifier
                                                .size(18.dp)
                                                .clip(CutCornerShape(3.dp))
                                                .background(Color(0xCC0A1926))
                                                .border(0.8.dp, VISOR_STEEL_EDGE.copy(alpha = 0.55f), CutCornerShape(3.dp))
                                                .clickable {
                                                    TacticalAudioEngine.play(TacticalSound.UI_TAP)
                                                    onStep()
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            BasicText(
                                                text = glyph,
                                                style = HudType.Micro.copy(
                                                    fontSize = 10.sp,
                                                    color = HudTokens.TextPrimary,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    stepChip("<", onPrevContext)
                                    stepChip(">", onNextContext)
                                }
                            }
                        }
                    }
                }
                if (profileAlert) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(8.dp)
                            .background(HudTokens.BadgeAlert, CircleShape),
                    )
                }
            }
        }.map { it.measure(Constraints(maxWidth = maxW, maxHeight = barH)) }

        val buttonsPlaceables = subcompose("buttons") {
            // @LOCKED(id=top-right-buttons)
            Box(
                Modifier
                    .width(buttonsBlockWidthDp.dp)
                    .height(barHeightDp.dp)
                    .offset(
                        x = (tuner.topButtonsOffsetX + tbTune.offsetX).dp,
                        y = (tuner.topButtonsOffsetY + tbTune.offsetY).dp,
                    )
                    .graphicsLayer {
                        alpha = tbTune.alpha
                        val s = tbTune.effScale(tuner)
                        scaleX = s
                        scaleY = s
                    }
                    .tunerTarget(TunerTarget.TOP_BUTTONS),
                contentAlignment = Alignment.CenterEnd,
            ) {
                val iconSizeDp = ((btnSizeDp * 0.44f).coerceIn(16f, 32f) * tbTune.iconScale).dp
                Row(
                    modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(tbGap.dp, Alignment.End),
                ) {
                    shown.forEach { action ->
                        HudPressSurface(
                            onClick = action.onClick,
                            modifier = Modifier
                                .size(btnSizeDp.dp)
                                .tunerGlow(
                                    if (action.active) maxOf(tbTune.glowAlpha, 0.35f) else tbTune.glowAlpha,
                                    4f,
                                    6f,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.matchParentSize()) {
                                if (tbTune.useAsset) {
                                    Image(
                                        painter = painterResource(HudAssets.ModalCloseBg),
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        alpha = tbTune.bgAlpha.coerceIn(0f, 1f),
                                        modifier = Modifier.matchParentSize().bgScaled(tbTune),
                                    )
                                } else {
                                    Box(Modifier.matchParentSize().bgScaled(tbTune)) {
                                        GlassPanelBg(
                                            CircleShape,
                                            tbTune.bgAlpha,
                                            tbTune.borderAlpha,
                                            Modifier.matchParentSize(),
                                        )
                                    }
                                }
                                if (action.active) {
                                    Box(
                                        Modifier
                                            .matchParentSize()
                                            .padding(4.dp)
                                            .border(
                                                1.dp,
                                                HudTokens.BorderActive.copy(alpha = 0.72f),
                                                CutCornerShape(6.dp),
                                            ),
                                    )
                                }
                            }
                            Row(
                                Modifier
                                    .graphicsLayer {
                                        translationX = tbTune.contentOffsetX.dp.toPx()
                                        translationY = tbTune.contentOffsetY.dp.toPx()
                                    }
                                    .padding(
                                        horizontal = (4f + tbTune.paddingH).coerceAtLeast(0f).dp,
                                        vertical = tbTune.paddingV.coerceAtLeast(0f).dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                val iconModifier = Modifier.offset(
                                    x = tbTune.iconOffsetX.dp,
                                    y = tbTune.iconOffsetY.dp,
                                )
                                if (action.untinted) {
                                    HudAssetIcon(action.icon, iconSizeDp, iconModifier)
                                } else {
                                    HudGlyph(
                                        action.icon,
                                        iconSizeDp,
                                        if (action.active) HudTokens.BorderActive else HudTokens.TextPrimary,
                                        iconModifier,
                                    )
                                }
                                action.label?.let {
                                    ChromeLabel(
                                        it,
                                        HudType.Tab,
                                        color = HudTokens.TextPrimary,
                                        scale = labelText * tbTune.textScale,
                                        modifier = Modifier.offset(
                                            x = tbTune.textOffsetX.dp,
                                            y = tbTune.textOffsetY.dp,
                                        ),
                                    )
                                }
                            }
                            val counter = action.counter
                            if (counter != null) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp)
                                        .widthIn(min = 16.dp).height(16.dp)
                                        .background(HudTokens.BadgeAlert, CircleShape)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ChromeLabel(counter, HudType.Micro, color = Color.White, scale = 1.05f)
                                }
                            } else if (action.alert) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 3.dp)
                                        .size(8.dp)
                                        .background(HudTokens.BadgeAlert, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
            // @END-LOCKED
        }.map { it.measure(Constraints(maxWidth = maxW, maxHeight = barH)) }

        val profileW = profilePlaceables.maxOfOrNull { it.width } ?: 0
        val buttonsW = buttonsPlaceables.maxOfOrNull { it.width } ?: 0
        val profOffsetXPx = (tuner.profileOffsetX + profTune.offsetX).dp.roundToPx()
        val btnOffsetXPx = (tuner.topButtonsOffsetX + tbTune.offsetX).dp.roundToPx()
        val leftObstacleEnd = (profileW + profOffsetXPx).coerceAtLeast(0)
        val rightObstacleStart = (maxW - buttonsW + btnOffsetXPx).coerceAtMost(maxW)
        val leftEdge = (leftObstacleEnd + gapPx).coerceAtMost(maxW)
        val rightEdge = (rightObstacleStart - gapPx).coerceAtLeast(leftEdge)
        val availResPx = (rightEdge - leftEdge).coerceAtLeast(136.dp.roundToPx())

        val fullWidthHudDp = maxWDp + tuner.safeLeftDp + tuner.safeRightDp
        val desiredResWidthDp = if (resTune.width > 0f) resTune.width else computeResTrapezoidWidthDp(fullWidthHudDp, tuner)
        val desiredResPx = desiredResWidthDp.dp.roundToPx().coerceAtLeast(1)
        val actualResPx = minOf(desiredResPx, availResPx)
        val actualResDp = actualResPx.toDp()
        val compactScale = (actualResPx.toFloat() / desiredResPx.toFloat()).coerceIn(0.60f, 1f)

        val resPlaceables = subcompose("resources") {
            val resInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .width(actualResDp)
                    .height(resHeight)
                    .graphicsLayer {
                        alpha = resTune.alpha
                        val s = resTune.effScale(tuner)
                        scaleX = s
                        scaleY = s
                    }
                    .tunerTarget(TunerTarget.RESOURCES)
                    .clickable(
                        interactionSource = resInteraction,
                        indication = null,
                        enabled = !productionTooltipText.isNullOrBlank(),
                    ) {
                        TacticalAudioEngine.play(TacticalSound.UI_TAP)
                        showTooltip = !showTooltip
                        tooltipSeq++
                    }
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        val slant = minOf(24.dp.toPx(), w * 0.085f)
                        val flatWidth = (w - slant * 2f).coerceAtLeast(0f)
                        val glowAlpha = (tuner.trapezoidGlowAlpha * tuner.panelBorderAlpha *
                            (resTune.glowAlpha / 0.5f)).coerceIn(0f, 1f)
                        if (glowAlpha > 0.01f) {
                            val innerGlowH = 16.dp.toPx()
                            val outerGlowH = 20.dp.toPx()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        HudTokens.CyanGlow.copy(alpha = glowAlpha * 0.36f),
                                        HudTokens.BorderActive.copy(alpha = glowAlpha * 0.26f),
                                    ),
                                    startY = h - innerGlowH,
                                    endY = h,
                                ),
                                topLeft = Offset(slant, h - innerGlowH),
                                size = Size(flatWidth, innerGlowH),
                            )
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        HudTokens.BorderActive.copy(alpha = glowAlpha * 0.30f),
                                        HudTokens.CyanGlow.copy(alpha = glowAlpha * 0.20f),
                                        Color.Transparent,
                                    ),
                                    startY = h,
                                    endY = h + outerGlowH,
                                ),
                                topLeft = Offset(slant, h),
                                size = Size(flatWidth, outerGlowH),
                            )
                        }
                    },
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .bgScaled(resTune),
                ) {
                    if (resTune.useAsset) {
                        HudAssetBg(
                            HudAssets.TopResourcesBg,
                            Modifier.matchParentSize(),
                            alpha = resTune.bgAlpha,
                            contentScale = ContentScale.FillBounds,
                        )
                    } else {
                        GlassPanelBg(
                            RES_GLASS_SHAPE,
                            resTune.bgAlpha,
                            resTune.borderAlpha,
                            Modifier.matchParentSize(),
                        )
                    }
                }
                if (resTune.borderAlpha > 0.001f) {
                    Canvas(Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height
                        val slant = minOf(24.dp.toPx(), w * 0.085f)
                        val path = Path().apply {
                            moveTo(slant, 0f)
                            lineTo(w - slant, 0f)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(
                            path,
                            color = VISOR_STEEL_EDGE.copy(alpha = resTune.borderAlpha.coerceIn(0f, 1f)),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                }
                val itemScale = compactScale.coerceAtLeast(0.74f)
                val horizPad = ((24f * compactScale) + resTune.gap * 0.5f + resTune.paddingH).coerceAtLeast(4f).dp
                Row(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = resTune.contentOffsetX.dp.toPx()
                            translationY = resTune.contentOffsetY.dp.toPx()
                        }
                        .padding(
                            horizontal = horizPad,
                            vertical = resTune.paddingV.coerceAtLeast(0f).dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    val resSigmaDp = (tuner.resSigmaSizeDp * resTune.iconScale * itemScale).dp
                    val resIconDp = (tuner.resIconSizeDp * resTune.iconScale * itemScale).dp
                    if (showSigma) {
                        Box(
                            Modifier
                                .offset(x = resTune.iconOffsetX.dp, y = resTune.iconOffsetY.dp)
                                .size(resSigmaDp)
                                .background(VISOR_GLASS_BOTTOM.copy(alpha = 0.65f), CircleShape)
                                .border(1.dp, VISOR_STEEL_EDGE.copy(alpha = 0.38f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            ChromeLabel(
                                "Σ",
                                HudType.Tab,
                                color = HudTokens.TextPrimary,
                                scale = resText * resTune.textScale * itemScale,
                            )
                        }
                    }
                    resources.forEach { resource ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((5f * compactScale).coerceAtLeast(2f).dp),
                        ) {
                            val iconModifier = Modifier.offset(
                                x = resTune.iconOffsetX.dp,
                                y = resTune.iconOffsetY.dp,
                            )
                            if (resource.untinted) {
                                HudAssetIcon(resource.icon, resIconDp, iconModifier)
                            } else {
                                HudGlyph(resource.icon, resIconDp, resource.tint, iconModifier)
                            }
                            ChromeLabel(
                                resource.value,
                                HudType.ResourceValue,
                                color = resource.tint,
                                scale = resText * resTune.textScale * itemScale,
                                modifier = Modifier.offset(
                                    x = resTune.textOffsetX.dp,
                                    y = resTune.textOffsetY.dp,
                                ),
                            )
                        }
                    }
                }
            }
        }.map { it.measure(Constraints.fixedWidth(actualResPx)) }

        val resPlaceable = resPlaceables.firstOrNull()
        val resW = resPlaceable?.width ?: actualResPx
        val resH = resPlaceable?.height ?: resHeight.roundToPx()
        val centeredResX = (maxW - resW) / 2
        val clampedResX = centeredResX.coerceIn(leftEdge, (rightEdge - resW).coerceAtLeast(leftEdge))
        val resX = clampedResX + (tuner.resOffsetX + resTune.offsetX).dp.roundToPx()
        val resY = (tuner.resOffsetY + resTune.offsetY - tuner.topMarginDp).dp.roundToPx()

        val tooltipPlaceables = subcompose("tooltip") {
            AnimatedVisibility(
                visible = showTooltip && !productionTooltipText.isNullOrBlank(),
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(220)),
            ) {
                val pillShape = remember { CutCornerShape(6.dp) }
                Box(
                    Modifier
                        .clip(pillShape)
                        .background(Color(0xEB081624), pillShape)
                        .border(1.dp, VISOR_STEEL_EDGE.copy(alpha = 0.55f), pillShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    BasicText(
                        text = productionTooltipText.orEmpty(),
                        style = HudType.Caption.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            color = HudTokens.TextPrimary,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }.map { it.measure(Constraints(maxWidth = (maxW - 16.dp.roundToPx()).coerceAtLeast(100))) }

        layout(maxW, barH) {
            profilePlaceables.forEach { p ->
                p.placeRelative(0, (barH - p.height) / 2)
            }
            resPlaceables.forEach { p ->
                p.placeRelative(resX, resY)
            }
            buttonsPlaceables.forEach { p ->
                p.placeRelative(maxW - p.width, (barH - p.height) / 2)
            }
            tooltipPlaceables.forEach { p ->
                val tx = (resX + (resW - p.width) / 2).coerceIn(0, (maxW - p.width).coerceAtLeast(0))
                val ty = (resY + resH + 4.dp.roundToPx()).coerceAtLeast(resH + 2.dp.roundToPx())
                p.placeRelative(tx, ty)
            }
        }
    }
}

// ---------- Нижний док ----------

/**
 * Круглый индикатор активного режима: двойное циановое кольцо и свечение `CyanGlow`.
 * Диаметр `58 dp`, иконка режима — цветной ассет `ic_mode_*`.
 */
// @LOCKED(id=bottom-dock-orb)
@Composable
fun BottomDockOrb(
    @DrawableRes icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 58.dp,
    active: Boolean = true,
    labelScale: Float = 1f,
    onClick: (() -> Unit)? = null,
) {
    val orbTune = LocalHudTuner.current.dockOrb
    val glowFactor = if (active) (orbTune.glowAlpha / 0.5f).coerceIn(0f, 2f) else 0f
    val ringAlpha = (orbTune.bgAlpha * 2f).coerceIn(0.60f, 1f) * (if (active) 1f else 0.78f)
    val sx = orbTune.bgScaleX.coerceIn(0.50f, 2.00f)
    val sy = orbTune.bgScaleY.coerceIn(0.50f, 2.00f)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "dockOrbPress",
    )
    val margin = maxOf(size * 0.55f, 40.dp)
    val outerSize = size + margin * 2f
    val clickMod = if (onClick != null) {
        Modifier.clickable(interactionSource = interactionSource, indication = null) {
            TacticalAudioEngine.play(TacticalSound.UI_TAP)
            onClick()
        }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                clip = false
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(clickMod),
        contentAlignment = Alignment.Center,
    ) {
        if (glowFactor > 0.01f) {
            Canvas(
                Modifier
                    .requiredSize(outerSize)
                    .align(Alignment.Center)
                    .graphicsLayer { clip = false },
            ) {
                val r = (size.toPx() / 2f).coerceAtLeast(1f)
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            HudTokens.CyanGlow.copy(alpha = (0.50f * glowFactor).coerceIn(0f, 1f)),
                            HudTokens.CyanGlow.copy(alpha = (0.20f * glowFactor).coerceIn(0f, 1f)),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = r * 1.45f,
                    ),
                    radius = r * 1.45f,
                    center = center,
                )
            }
        }
        // [V62d] Векторное кольцо орба вместо растрового PNG: чёткая гранёная геометрия
        // без мыла при скейле.
        Canvas(
            Modifier
                .requiredSize(size)
                .graphicsLayer {
                    clip = false
                    scaleX = sx
                    scaleY = sy
                },
        ) {
            val r = this.size.minDimension / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val edge = VISOR_STEEL_EDGE.copy(alpha = (0.85f * ringAlpha).coerceIn(0f, 1f))
            val glassTop = Color(0xFF103446).copy(alpha = (0.90f * ringAlpha).coerceIn(0f, 1f))
            val glassBottom = Color(0xFF071925).copy(alpha = (0.94f * ringAlpha).coerceIn(0f, 1f))
            val outerR = r - 1.dp.toPx()
            drawCircle(
                brush = Brush.verticalGradient(listOf(glassTop, glassBottom), startY = c.y - outerR, endY = c.y + outerR),
                radius = outerR,
                center = c,
            )
            drawCircle(
                color = edge,
                radius = outerR,
                center = c,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = edge.copy(alpha = edge.alpha * 0.55f),
                radius = (outerR - 3.dp.toPx()).coerceAtLeast(1f),
                center = c,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawArc(
                color = Color.White.copy(alpha = (0.30f * ringAlpha).coerceIn(0f, 1f)),
                startAngle = 205f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(c.x - outerR, c.y - outerR),
                size = Size(outerR * 2f, outerR * 2f),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        HudAssetIcon(
            icon,
            (size * 0.34f).coerceAtLeast(24.dp) * orbTune.iconScale,
            alpha = if (active) 1f else 0.78f,
            modifier = Modifier.offset(
                x = (orbTune.contentOffsetX + orbTune.iconOffsetX).dp,
                y = (orbTune.contentOffsetY + orbTune.iconOffsetY - 8f).dp,
            ),
        )
        ChromeLabel(
            text = label,
            style = HudType.Tab,
            color = if (active) HudTokens.BorderActive else HudTokens.TextSecondary,
            scale = labelScale * orbTune.textScale,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = size * 0.20f)
                .offset(
                    x = (orbTune.contentOffsetX + orbTune.textOffsetX).dp,
                    y = (-(orbTune.contentOffsetY + orbTune.textOffsetY * 0.75f)).dp,
                ),
        )
    }
}
// @END-LOCKED

/**
 * Нижний док V41 для всех трёх режимов.
 *
 * Совместимая обёртка над [UnifiedBottomDock]: фиксированные слоты
 * `ГАЛАКТИКА | СИСТЕМА | ИМПЕРИЯ`.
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
    onEmpireClick: (() -> Unit)? = null,
    empireColonyCount: Int = 0,
    empireAlertLevel: EmpireAlertLevel = EmpireAlertLevel.NONE,
    hideFleetCard: Boolean = false,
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
        onEmpireClick = onEmpireClick,
        empireColonyCount = empireColonyCount,
        empireAlertLevel = empireAlertLevel,
        hideFleetCard = hideFleetCard,
    )
}

private const val DOCK_WING_CHAMFER_DP = 16f
private const val DOCK_ORB_GLOW_FACTOR = 1.04f
private const val DOCK_LABEL_BOTTOM_DP = 5f

/** [V61] Базовый подъём иконок/подписей дока (плюс ползунки `iconOffsetY/textOffsetY`). */
private const val DOCK_CONTENT_LIFT_DP = 3f
private const val DOCK_ORB_LABEL_CLEARANCE_DP = 2f

/** Внешний радиус свечения шара дока в dp HUD-масштаба. */
private fun unifiedDockOrbOuterRadiusDp(tuner: HudTunerConfig): Float =
    tuner.dockOrbSizeDp * tuner.dockOrbScale * 0.5f * DOCK_ORB_GLOW_FACTOR

/** Половина ширины дока по нижней внешней кромке крыльев (dp HUD-масштаба). */
private fun unifiedDockHalfWidthDp(tuner: HudTunerConfig): Float =
    unifiedDockOrbOuterRadiusDp(tuner) +
        tuner.dockWingGapDp.coerceAtLeast(0f) +
        tuner.dockWingWidthDp * tuner.dockWingScale +
        DOCK_WING_CHAMFER_DP

/** [V61] Геометрия крыла дока: внешний скос + дуга вокруг шара. */
private fun dockWingPath(
    left: Boolean,
    centerX: Float,
    centerY: Float,
    H: Float,
    ww: Float,
    wh: Float,
    R: Float,
    foot: Float,
    ch: Float,
): Path {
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
    onEmpireClick: (() -> Unit)? = null,
    empireColonyCount: Int = 0,
    empireAlertLevel: EmpireAlertLevel = EmpireAlertLevel.NONE,
    hideFleetCard: Boolean = false,
) {
    val tuner = LocalHudTuner.current
    val orbTune = tuner.dockOrb
    val wingsTune = tuner.dockWings
    val leftTune = tuner.bottomLeftControls
    val global = tuner.globalHudScale.coerceIn(0.70f, 1.40f)
    val galaxyActive = selected == HudTab.GALAXY
    val systemActive = selected == HudTab.SYSTEM
    val empireActive = selected == HudTab.BASE
    val labelScale = tuner.hudLabelTextScale
    val labelHeightDp = 13f * labelScale
    val orbBaseDp = if (orbTune.width > 0f) orbTune.width else tuner.dockOrbSizeDp * tuner.dockOrbScale
    val orbSizeDp = (orbBaseDp * orbTune.scale * global).coerceAtLeast(12f)
    val orbOuterRadiusDp = orbSizeDp * 0.5f * DOCK_ORB_GLOW_FACTOR
    val innerArcRadiusDp = orbOuterRadiusDp + tuner.dockWingGapDp.coerceAtLeast(0f)
    val baseWingW = if (wingsTune.width > 0f) wingsTune.width else tuner.dockWingWidthDp * tuner.dockWingScale
    val baseWingH = if (wingsTune.height > 0f) wingsTune.height else tuner.dockWingHeightDp * tuner.dockWingScale
    val wingWidthDp = (baseWingW * wingsTune.scale * global).coerceAtLeast(40f)
    val wingHeightDp = (baseWingH * wingsTune.scale * global).coerceAtLeast(28f)
    val wingLabelScale = labelScale * wingsTune.textScale
    val labelTopFromBottom = DOCK_LABEL_BOTTOM_DP + labelHeightDp
    // [V63a] Базовый подъём +6 dp: нижний край `hud_dock_orb_ring` на 6 часах не режется границей экрана.
    val orbLiftDp = tuner.dockOrbLiftDp.coerceIn(0f, 60f)
    val orbCenterFromBottom = labelTopFromBottom + DOCK_ORB_LABEL_CLEARANCE_DP + 6f +
        orbTune.gap.coerceAtLeast(-2f) +
        orbOuterRadiusDp + orbLiftDp
    // [V62a] Сверху оставлен запас под ореол шара: дуга и свечение не обрезаются.
    val dockHeightDp = orbCenterFromBottom + orbOuterRadiusDp + orbSizeDp * 0.55f + 46f
    val footHalfDp = minOf(44f * labelScale, innerArcRadiusDp * 0.86f)
    val wingIconSizeDp = (tuner.dockWingIconSizeDp * tuner.dockWingScale * wingsTune.iconScale)
        .coerceAtLeast(12f)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(dockHeightDp.dp)
            .graphicsLayer { clip = false },
    ) {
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
            val wingAlpha = wingsTune.bgAlpha.coerceIn(0f, 1f)
            val fill = Brush.verticalGradient(
                listOf(
                    VISOR_GLASS_TOP.copy(alpha = (wingAlpha + 0.04f).coerceAtMost(0.96f)),
                    VISOR_GLASS_BOTTOM.copy(alpha = (wingAlpha + 0.08f).coerceAtMost(0.98f)),
                ),
            )
            // [V60a] Спокойная стальная кромка крыльев вместо кислотного циана.
            // [V60b] При `useAsset = true` рисуется PNG `hud_bottom_dock_bg`,
            // параметрические крылья остаются для `useAsset = false`.
                            val border = VISOR_STEEL_EDGE.copy(alpha = maxOf(wingsTune.borderAlpha, 0.62f).coerceIn(0f, 1f))
            val stroke = Stroke(width = 1.dp.toPx())
            val glowFactor = wingsTune.glowAlpha.coerceIn(0f, 1f)
            fun leftWingPath(): Path {
                val leftX = arcCxDefault + (tuner.dockLeftWingOffsetX + wingsTune.offsetX).dp.toPx()
                val leftY = arcCyDefault + (tuner.dockLeftWingOffsetY + wingsTune.offsetY).dp.toPx()
                return dockWingPath(true, leftX, leftY, H, ww, wh, R, foot, ch)
            }
            fun rightWingPath(): Path {
                val rightX = arcCxDefault + (tuner.dockRightWingOffsetX + wingsTune.offsetX).dp.toPx()
                val rightY = arcCyDefault + (tuner.dockRightWingOffsetY + wingsTune.offsetY).dp.toPx()
                return dockWingPath(false, rightX, rightY, H, ww, wh, R, foot, ch)
            }
            if (!wingsTune.useAsset) {
                run {
                    val path = leftWingPath()
                    val leftGlow = if (galaxyActive) glowFactor else glowFactor * 0.65f
                    if (leftGlow > 0.01f) {
                        drawPath(
                            path,
                            color = HudTokens.CyanGlow.copy(alpha = 0.28f * leftGlow),
                            style = Stroke(width = 9.dp.toPx()),
                        )
                    }
                    drawPath(path, brush = fill)
                    drawPath(
                        path,
                        color = if (galaxyActive) HudTokens.BorderActive.copy(alpha = 0.65f) else border,
                        style = stroke,
                    )
                }
                run {
                    val path = rightWingPath()
                    val rightGlow = if (empireActive) glowFactor else glowFactor * 0.65f
                    if (rightGlow > 0.01f) {
                        drawPath(
                            path,
                            color = HudTokens.CyanGlow.copy(alpha = 0.28f * rightGlow),
                            style = Stroke(width = 9.dp.toPx()),
                        )
                    }
                    drawPath(path, brush = fill)
                    drawPath(
                        path,
                        color = if (empireActive) HudTokens.BorderActive.copy(alpha = 0.65f) else border,
                        style = stroke,
                    )
                }
            } else {
                val leftGlow = if (galaxyActive) glowFactor else glowFactor * 0.65f
                if (leftGlow > 0.01f) {
                    drawPath(
                        leftWingPath(),
                        color = HudTokens.CyanGlow.copy(alpha = 0.34f * leftGlow),
                        style = Stroke(width = 10.dp.toPx()),
                    )
                }
                val rightGlow = if (empireActive) glowFactor else glowFactor * 0.65f
                if (rightGlow > 0.01f) {
                    drawPath(
                        rightWingPath(),
                        color = HudTokens.CyanGlow.copy(alpha = 0.34f * rightGlow),
                        style = Stroke(width = 10.dp.toPx()),
                    )
                }
            }
        }
        // [V60b] PNG-ассет крыльев дока при `useAsset = true`.
        if (wingsTune.useAsset) {
            val pngW = ((if (wingsTune.width > 0f) wingsTune.width else unifiedDockHalfWidthDp(tuner) * 2f) *
                wingsTune.scale * global).coerceAtLeast(80f)
            // [V63a] Реальные пропорции PNG `hud_bottom_dock_bg` (623×203), центральная
            // арка полностью вырезана `DOCK_LEFT/RIGHT_HALF_SHAPE`, поверх стыка — 360° шар.
            val pngH = pngW * (203f / 623f)
            val pngBaseX = tuner.dockOffsetX + wingsTune.offsetX + wingsTune.contentOffsetX
            Image(
                painter = painterResource(HudAssets.BottomDockBg),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(
                        x = (pngBaseX + tuner.dockLeftWingOffsetX).dp,
                        y = (tuner.dockOffsetY + tuner.dockLeftWingOffsetY + wingsTune.offsetY).dp,
                    )
                    .size(width = pngW.dp, height = pngH.dp)
                    .graphicsLayer {
                        alpha = wingsTune.alpha
                        scaleX = wingsTune.bgScaleX.coerceIn(0.50f, 2.00f)
                        scaleY = wingsTune.bgScaleY.coerceIn(0.50f, 2.00f)
                        clip = true
                        shape = DOCK_LEFT_HALF_SHAPE
                    },
                contentScale = ContentScale.Fit,
                alpha = wingsTune.bgAlpha.coerceIn(0f, 1f),
            )
            Image(
                painter = painterResource(HudAssets.BottomDockBg),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(
                        x = (pngBaseX + tuner.dockRightWingOffsetX).dp,
                        y = (tuner.dockOffsetY + tuner.dockRightWingOffsetY + wingsTune.offsetY).dp,
                    )
                    .size(width = pngW.dp, height = pngH.dp)
                    .graphicsLayer {
                        alpha = wingsTune.alpha
                        scaleX = wingsTune.bgScaleX.coerceIn(0.50f, 2.00f)
                        scaleY = wingsTune.bgScaleY.coerceIn(0.50f, 2.00f)
                        clip = true
                        shape = DOCK_RIGHT_HALF_SHAPE
                    },
                contentScale = ContentScale.Fit,
                alpha = wingsTune.bgAlpha.coerceIn(0f, 1f),
            )
            // [V62d] Чёткая векторная гранёная кромка поверх PNG (PNG остаётся
            // фактурой стекла и не мылит геометрию крыльев).
            val edgeAlpha = maxOf(wingsTune.borderAlpha, 0.62f).coerceIn(0f, 1f)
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
                val border = VISOR_STEEL_EDGE.copy(alpha = edgeAlpha)
                val stroke = Stroke(width = 1.dp.toPx())
                val leftX = arcCxDefault + (tuner.dockLeftWingOffsetX + wingsTune.offsetX).dp.toPx()
                val leftY = arcCyDefault + (tuner.dockLeftWingOffsetY + wingsTune.offsetY).dp.toPx()
                drawPath(
                    dockWingPath(true, leftX, leftY, H, ww, wh, R, foot, ch),
                    color = if (galaxyActive) HudTokens.BorderActive.copy(alpha = 0.80f) else border,
                    style = stroke,
                )
                val rightX = arcCxDefault + (tuner.dockRightWingOffsetX + wingsTune.offsetX).dp.toPx()
                val rightY = arcCyDefault + (tuner.dockRightWingOffsetY + wingsTune.offsetY).dp.toPx()
                drawPath(
                    dockWingPath(false, rightX, rightY, H, ww, wh, R, foot, ch),
                    color = if (empireActive) HudTokens.BorderActive.copy(alpha = 0.80f) else border,
                    style = stroke,
                )
            }
        }
        Box(Modifier.matchParentSize()) {
            // Центральный шар: всегда `СИСТЕМА` (иконка + подпись внутри кольца).
            val orbCx = cxDp + tuner.dockOrbOffsetX + orbTune.offsetX
            val orbTopDp = dockHeightDp - orbCenterFromBottom + tuner.dockOrbOffsetY + orbTune.offsetY - orbSizeDp / 2f
            BottomDockOrb(
                icon = HudAssets.ModeSystem,
                label = HudTab.SYSTEM.label,
                active = systemActive,
                labelScale = labelScale,
                onClick = { onSelect(HudTab.SYSTEM) },
                modifier = Modifier
                    .offset(
                        x = (orbCx - orbSizeDp / 2f).dp,
                        y = orbTopDp.dp,
                    )
                    .graphicsLayer {
                        alpha = orbTune.alpha
                        clip = false
                    }
                    .tunerTarget(TunerTarget.DOCK_ORB),
                size = orbSizeDp.dp,
            )
            // Левое крыло: всегда `ГАЛАКТИКА`.
            Box(
                Modifier
                    .offset(
                        x = (cxDp - innerArcRadiusDp - wingWidthDp +
                            tuner.dockLeftWingOffsetX + wingsTune.offsetX).dp,
                        y = (dockHeightDp - wingHeightDp + tuner.dockLeftWingOffsetY +
                            wingsTune.offsetY).dp,
                    )
                    .size(width = wingWidthDp.dp, height = wingHeightDp.dp)
                    .graphicsLayer { alpha = wingsTune.alpha },
            ) {
                HudPressSurface(
                    onClick = { onSelect(HudTab.GALAXY) },
                    modifier = Modifier.matchParentSize().tunerTarget(TunerTarget.DOCK_LEFT_WING),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(
                        Modifier.padding(
                            start = wingsTune.paddingH.coerceAtLeast(0f).dp,
                            end = wingsTune.paddingH.coerceAtLeast(0f).dp,
                            bottom = DOCK_LABEL_BOTTOM_DP.dp,
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(
                            (4f + wingsTune.gap).coerceAtLeast(0f).dp,
                        ),
                    ) {
                        HudAssetIcon(
                            HudAssets.ModeGalaxy,
                            wingIconSizeDp.dp,
                            alpha = if (galaxyActive) 1f else 0.78f,
                            modifier = Modifier.offset(
                                x = (wingsTune.iconOffsetX + wingsTune.contentOffsetX).dp,
                                y = (-(DOCK_CONTENT_LIFT_DP + 1f + wingsTune.iconOffsetY + wingsTune.contentOffsetY)).dp,
                            ),
                        )
                        ChromeLabel(
                            HudTab.GALAXY.label,
                            HudType.Tab,
                            color = if (galaxyActive) HudTokens.BorderActive else HudTokens.TextSecondary,
                            scale = wingLabelScale,
                            modifier = Modifier.offset(
                                x = (wingsTune.textOffsetX + wingsTune.contentOffsetX).dp,
                                y = (-(DOCK_CONTENT_LIFT_DP + wingsTune.textOffsetY + wingsTune.contentOffsetY)).dp,
                            ),
                        )
                        if (galaxyActive) {
                            Box(
                                Modifier
                                    .offset(
                                        x = (wingsTune.textOffsetX + wingsTune.contentOffsetX).dp,
                                        y = (-(DOCK_CONTENT_LIFT_DP + wingsTune.textOffsetY + wingsTune.contentOffsetY)).dp,
                                    )
                                    .width(26.dp)
                                    .height(1.5.dp)
                                    .background(HudTokens.BorderActive.copy(alpha = 0.78f)),
                            )
                        }
                    }
                }
            }
            // Правое крыло: всегда `ИМПЕРИЯ` со счётчиком колоний и статус-маячком.
            Box(
                Modifier
                    .offset(
                        x = (cxDp + innerArcRadiusDp +
                            tuner.dockRightWingOffsetX + wingsTune.offsetX).dp,
                        y = (dockHeightDp - wingHeightDp + tuner.dockRightWingOffsetY +
                            wingsTune.offsetY).dp,
                    )
                    .size(width = wingWidthDp.dp, height = wingHeightDp.dp)
                    .graphicsLayer { alpha = wingsTune.alpha },
            ) {
                HudPressSurface(
                    onClick = { (onEmpireClick ?: { onSelect(HudTab.BASE) }).invoke() },
                    modifier = Modifier.matchParentSize().tunerTarget(TunerTarget.DOCK_RIGHT_WING),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Column(
                        Modifier.padding(
                            start = wingsTune.paddingH.coerceAtLeast(0f).dp,
                            end = wingsTune.paddingH.coerceAtLeast(0f).dp,
                            bottom = DOCK_LABEL_BOTTOM_DP.dp,
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(
                            (4f + wingsTune.gap).coerceAtLeast(0f).dp,
                        ),
                    ) {
                        VisorIcon(
                            imageVector = VisorIcons.HudEmpire,
                            tint = if (empireActive) HudTokens.BorderActive else HudTokens.TextSecondary,
                            size = wingIconSizeDp.dp,
                            modifier = Modifier.offset(
                                x = (wingsTune.iconOffsetX + wingsTune.contentOffsetX).dp,
                                y = (-(DOCK_CONTENT_LIFT_DP + 1f + wingsTune.iconOffsetY + wingsTune.contentOffsetY)).dp,
                            ),
                        )
                        ChromeLabel(
                            "ИМПЕРИЯ",
                            HudType.Tab,
                            color = if (empireActive) HudTokens.BorderActive else HudTokens.TextSecondary,
                            scale = wingLabelScale,
                            modifier = Modifier.offset(
                                x = (wingsTune.textOffsetX + wingsTune.contentOffsetX).dp,
                                y = (-(DOCK_CONTENT_LIFT_DP + wingsTune.textOffsetY + wingsTune.contentOffsetY)).dp,
                            ),
                        )
                        if (empireActive) {
                            Box(
                                Modifier
                                    .offset(
                                        x = (wingsTune.textOffsetX + wingsTune.contentOffsetX).dp,
                                        y = (-(DOCK_CONTENT_LIFT_DP + wingsTune.textOffsetY + wingsTune.contentOffsetY)).dp,
                                    )
                                    .width(26.dp)
                                    .height(1.5.dp)
                                    .background(HudTokens.BorderActive.copy(alpha = 0.78f)),
                            )
                        }
                    }
                    if (empireColonyCount > 0 || empireAlertLevel != EmpireAlertLevel.NONE) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (empireColonyCount > 0) {
                                Box(
                                    Modifier
                                        .background(Color(0xD9081624), CutCornerShape(4.dp))
                                        .border(0.8.dp, VISOR_STEEL_EDGE.copy(alpha = 0.55f), CutCornerShape(4.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ChromeLabel(
                                        empireColonyCount.toString(),
                                        HudType.Micro,
                                        color = if (empireActive) HudTokens.BorderActive else HudTokens.TextPrimary,
                                        scale = 0.95f,
                                    )
                                }
                            }
                            if (empireAlertLevel != EmpireAlertLevel.NONE) {
                                val dotColor = when (empireAlertLevel) {
                                    EmpireAlertLevel.RED -> HudTokens.BadgeAlert
                                    EmpireAlertLevel.AMBER -> HudTokens.BadgeAmber
                                    EmpireAlertLevel.NONE -> Color.Transparent
                                }
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(dotColor, CircleShape)
                                        .border(0.8.dp, Color(0xFF060E18), CircleShape),
                                )
                            }
                        }
                    }
                }
            }
            // Нижний левый блок: `◄ ДОМ` (`140×64 dp`), `ОПЕРАЦИИ · N` (`220×64 dp`), `🔧` (`64×64 dp`).
            val leftScale = leftTune.scale * global
            val leftGapDp = (8f + leftTune.gap).coerceAtLeast(0f)
            val rawOpsW = (if (leftTune.width > 0f) leftTune.width else tuner.opsChipWidthDp) * leftScale
            val rawHomeW = (
                if (leftTune.width > 0f) leftTune.width * (140f / 220f)
                else tuner.opsChipWidthDp * (140f / 220f)
                ) * leftScale
            val rawChipH = (if (leftTune.height > 0f) leftTune.height else tuner.opsChipHeightDp) * leftScale
            val itemCount = (if (onHomeClick != null) 1 else 0) +
                (if (onOpsClick != null) 1 else 0) +
                (if (baseActionLabel != null && onBaseActionClick != null) 1 else 0)
            val totalLeftW = (if (onHomeClick != null) rawHomeW else 0f) +
                (if (onOpsClick != null) rawOpsW else 0f) +
                (if (baseActionLabel != null && onBaseActionClick != null) rawChipH else 0f) +
                leftGapDp * (itemCount - 1).coerceAtLeast(0)
            val maxLeftAvail = (cxDp - unifiedDockHalfWidthDp(tuner) - 14f).coerceAtLeast(220f)
            val leftFit = if (totalLeftW > maxLeftAvail && totalLeftW > 0f) {
                (maxLeftAvail / totalLeftW).coerceIn(0.75f, 1f)
            } else {
                1f
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = 6.dp)
                    .offset(
                        x = (tuner.opsOffsetX + leftTune.offsetX).dp,
                        y = (tuner.opsOffsetY + leftTune.offsetY).dp,
                    )
                    .graphicsLayer { alpha = leftTune.alpha },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((leftGapDp * leftFit).dp),
            ) {
                // [V59a] Тактические плитки высотой 64 dp: ОПЕРАЦИИ 220 dp, ДОМ 140 dp, 🔧 64 dp.
                val opsW = (rawOpsW * leftFit).dp
                val homeW = (rawHomeW * leftFit).dp
                val chipH = rawChipH.dp
                val utilW = (rawChipH * leftFit).dp
                val chipIconDp = ((rawChipH * 0.36f).coerceIn(18f, 28f) * leftTune.iconScale).dp
                val utilIconDp = ((rawChipH * 0.42f).coerceIn(20f, 32f) * leftTune.iconScale).dp
                val chipLabelScale = labelScale * 1.06f * leftFit * leftTune.textScale
                if (onHomeClick != null) {
                    HudPressSurface(
                        onClick = onHomeClick,
                        modifier = Modifier.size(width = homeW, height = chipH),
                        contentAlignment = Alignment.Center,
                    ) {
                        // [V60b] Живой переключатель: PNG / стекло.
                        Box(
                            Modifier
                                .matchParentSize()
                                .tunerGlow(leftTune.glowAlpha, 4f, 6f)
                                .bgScaled(leftTune),
                        ) {
                            if (leftTune.useAsset) {
                                HudAssetBg(
                                    HudAssets.HomeBtnBg,
                                    Modifier.matchParentSize(),
                                    alpha = leftTune.bgAlpha,
                                    contentScale = ContentScale.FillBounds,
                                )
                            } else {
                                GlassPanelBg(
                                    TACTICAL_CHIP_SHAPE,
                                    leftTune.bgAlpha,
                                    leftTune.borderAlpha,
                                    Modifier.matchParentSize(),
                                )
                            }
                        }
                        AssetBorder(TACTICAL_CHIP_SHAPE, leftTune.borderAlpha)
                        Row(
                            Modifier
                                .graphicsLayer {
                                    translationX = leftTune.contentOffsetX.dp.toPx()
                                    translationY = leftTune.contentOffsetY.dp.toPx()
                                }
                                .padding(
                                    horizontal = (10f + leftTune.paddingH).coerceAtLeast(0f).dp,
                                    vertical = leftTune.paddingV.coerceAtLeast(0f).dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            VisorIcon(
                                imageVector = VisorIcons.Home,
                                tint = HudTokens.TextSecondary,
                                size = (chipIconDp * 0.72f).coerceAtLeast(14.dp),
                                modifier = Modifier.offset(x = leftTune.iconOffsetX.dp, y = leftTune.iconOffsetY.dp),
                            )
                            ChromeLabel(
                                "ДОМ",
                                HudType.Heading,
                                color = HudTokens.TextPrimary,
                                scale = chipLabelScale,
                                modifier = Modifier.offset(x = leftTune.textOffsetX.dp, y = leftTune.textOffsetY.dp),
                            )
                        }
                    }
                }
                if (onOpsClick != null) {
                    HudPressSurface(
                        onClick = onOpsClick,
                        modifier = Modifier
                            .size(width = opsW, height = chipH)
                            .tunerTarget(TunerTarget.OPS_CHIP),
                        contentAlignment = Alignment.Center,
                    ) {
                        // [V60b] Живой переключатель: PNG / стекло.
                        Box(
                            Modifier
                                .matchParentSize()
                                .tunerGlow(leftTune.glowAlpha, 4f, 6f)
                                .bgScaled(leftTune),
                        ) {
                            if (leftTune.useAsset) {
                                HudAssetBg(
                                    HudAssets.OpsBtnBg,
                                    Modifier.matchParentSize(),
                                    alpha = leftTune.bgAlpha,
                                    contentScale = ContentScale.FillBounds,
                                )
                            } else {
                                GlassPanelBg(
                                    TACTICAL_CHIP_SHAPE,
                                    leftTune.bgAlpha,
                                    leftTune.borderAlpha,
                                    Modifier.matchParentSize(),
                                )
                            }
                        }
                        AssetBorder(TACTICAL_CHIP_SHAPE, leftTune.borderAlpha)
                        Row(
                            Modifier
                                .graphicsLayer {
                                    translationX = leftTune.contentOffsetX.dp.toPx()
                                    translationY = leftTune.contentOffsetY.dp.toPx()
                                }
                                .padding(
                                    horizontal = (12f + leftTune.paddingH).coerceAtLeast(0f).dp,
                                    vertical = leftTune.paddingV.coerceAtLeast(0f).dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            HudGlyph(
                                HudIcons.Bolt,
                                chipIconDp,
                                HudTokens.TextSecondary,
                                Modifier.offset(x = leftTune.iconOffsetX.dp, y = leftTune.iconOffsetY.dp),
                            )
                            ChromeLabel(
                                "ОПЕРАЦИИ · $opsCount",
                                HudType.Heading,
                                color = HudTokens.TextPrimary,
                                scale = chipLabelScale,
                                modifier = Modifier.offset(x = leftTune.textOffsetX.dp, y = leftTune.textOffsetY.dp),
                            )
                        }
                        if (opsCount > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(6.dp).size(9.dp)
                                    .background(HudTokens.BadgeAmber, CircleShape),
                            )
                        }
                    }
                }
                if (baseActionLabel != null && onBaseActionClick != null) {
                    HudPressSurface(
                        onClick = onBaseActionClick,
                        modifier = Modifier.size(width = utilW, height = chipH),
                        contentAlignment = Alignment.Center,
                    ) {
                        // [V60b] Живой переключатель: PNG / стекло.
                        Box(
                            Modifier
                                .matchParentSize()
                                .tunerGlow(leftTune.glowAlpha, 4f, 6f)
                                .bgScaled(leftTune),
                        ) {
                            if (leftTune.useAsset) {
                                HudAssetBg(
                                    HudAssets.UtilSquareBg,
                                    Modifier.matchParentSize(),
                                    alpha = leftTune.bgAlpha,
                                    contentScale = ContentScale.FillBounds,
                                )
                            } else {
                                GlassPanelBg(
                                    TOP_BUTTON_CHROME_SHAPE,
                                    leftTune.bgAlpha,
                                    leftTune.borderAlpha,
                                    Modifier.matchParentSize(),
                                )
                            }
                        }
                        AssetBorder(TOP_BUTTON_CHROME_SHAPE, leftTune.borderAlpha)
                        HudGlyph(
                            HudIcons.Wrench,
                            utilIconDp,
                            HudTokens.TextSecondary,
                            Modifier
                                .offset(
                                    x = (leftTune.contentOffsetX + leftTune.iconOffsetX).dp,
                                    y = (leftTune.contentOffsetY + leftTune.iconOffsetY).dp,
                                ),
                        )
                    }
                }
            }
            // Карточка `ФЛОТ`: чертёжная сетка на фоне, крупная голограмма
            // корабля по центру-справа без обрезки, слово `ФЛОТ` внизу слева.
            if (!hideFleetCard && selected != HudTab.BASE) {
                val fleetTune = tuner.fleetCard
                val fleetScale = fleetTune.scale * global
                val fleetW = ((if (fleetTune.width > 0f) fleetTune.width else tuner.fleetCardWidthDp) * fleetScale).dp
                val fleetH = ((if (fleetTune.height > 0f) fleetTune.height else tuner.fleetCardHeightDp) * fleetScale).dp
                HudPressSurface(
                    onClick = onFleetClick ?: {},
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 4.dp)
                        .offset(
                            x = (tuner.fleetOffsetX + fleetTune.offsetX).dp,
                            y = (tuner.fleetOffsetY + fleetTune.offsetY).dp,
                        )
                        .drawBehind {
                            val glow = (fleetTune.glowAlpha / 0.5f).coerceIn(0f, 2f)
                            if (glow > 0.01f) {
                                drawRect(
                                    color = HudTokens.CyanGlow.copy(alpha = (0.18f * glow).coerceIn(0f, 0.6f)),
                                    topLeft = Offset(-4.dp.toPx(), -4.dp.toPx()),
                                    size = Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()),
                                )
                            }
                        }
                        .size(width = fleetW, height = fleetH)
                        .graphicsLayer { alpha = fleetTune.alpha }
                        .tunerTarget(TunerTarget.FLEET_CARD),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    // [V60b] Живой переключатель: PNG `hud_fleet_card_bg` / стекло.
                    Box(
                        Modifier
                            .matchParentSize()
                            .bgScaled(fleetTune)
                            .clip(FLEET_CARD_SHAPE),
                    ) {
                        if (fleetTune.useAsset) {
                            HudAssetBg(
                                HudAssets.FleetCardBg,
                                Modifier.matchParentSize(),
                                alpha = fleetTune.bgAlpha,
                                contentScale = ContentScale.FillBounds,
                            )
                        } else {
                            GlassPanelBg(
                                FLEET_CARD_SHAPE,
                                fleetTune.bgAlpha,
                                fleetTune.borderAlpha,
                                Modifier.matchParentSize(),
                            )
                        }
                    }
                    AssetBorder(FLEET_CARD_SHAPE, fleetTune.borderAlpha)
                    ChromeLabel(
                        "ФЛОТ",
                        HudType.Heading,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(
                                x = (fleetTune.contentOffsetX + fleetTune.textOffsetX).dp,
                                y = (fleetTune.contentOffsetY + fleetTune.textOffsetY).dp,
                            )
                            .padding(
                                start = (10f + fleetTune.paddingH).coerceAtLeast(0f).dp,
                                bottom = (7f + fleetTune.paddingV).coerceAtLeast(0f).dp,
                            ),
                        scale = labelScale * 1.08f * fleetTune.textScale,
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
                                scale = labelScale * fleetTune.textScale,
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
    /** [V41-polish2] Нижний правый участок скрывается при открытой панели БАЗЫ. */
    hideBottomRight: Boolean = false,
    /** [A1-visual] Пресет масштаба HUD: разрыв нижнего канта идёт по доку. */
    userScale: Float = 1f,
) {
    // [V59a] Контур визора и скошенные боковые ниши в духе Planet Base:
    // — сверху: один чистый тонкий циановый рельс из верхних углов плавно в скосы трапеции;
    // — по центру кромок (~33% высоты): скошенные боковые ниши визора со светящимся циановым баром
    //   (сердцевина 4 dp + мягкий вертикальный glow 15 dp), без сплошной 1px-проволоки по всей высоте;
    // — снизу: тонкий светящийся рельс к внешним скосам крыльев дока с мягким затуханием к краям.
    val tuner = LocalHudTuner.current
    if (!tuner.visorEnabled) return
    val visorTune = tuner.visorFrame
    val visorAlpha = tuner.visorAlpha
    val railAlpha = tuner.visorRailAlpha.coerceIn(0f, 1f)
    val visorGlobalScale = (visorTune.scale * tuner.globalHudScale).coerceIn(0.20f, 3.0f)
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .offset(x = visorTune.offsetX.dp, y = visorTune.offsetY.dp)
            .graphicsLayer {
                this.alpha = visorTune.alpha
                scaleX = visorGlobalScale
                scaleY = visorGlobalScale
            }
            .padding(tuner.visorRailMarginDp.dp)
            .tunerTarget(TunerTarget.VISOR_DECOR),
    ) {
        // Разрывы под трапецию ресурсов и нижний док считаются в экранных dp масштаба HUD.
        val hudScale = (maxHeight.value / 640f) * userScale.coerceIn(0.90f, 1.10f)
        val dockHalfWidthDp = unifiedDockHalfWidthDp(tuner) * hudScale
        val fullWidthHudDp = if (hudScale > 0f) (maxWidth.value + tuner.visorRailMarginDp * 2f) / hudScale else 1280f
        val resHalfWidthDp = computeResTrapezoidWidthDp(fullWidthHudDp, tuner) * 0.5f * hudScale
        val resOffsetXDp = tuner.resOffsetX * hudScale
        val visorFrameW = maxWidth.value
        val visorFrameH = maxHeight.value
        if (visorTune.useAsset) {
            Box(Modifier.matchParentSize()) {
                VisorAssetFrame(visorTune, wDp = visorFrameW, hDp = visorFrameH)
            }
        } else {
        Box(
            Modifier.matchParentSize().drawBehind {
                val t = tuner.visorStrokeDp.dp.toPx()
                val w = size.width
                val h = size.height
                val half = w / 2f
                val c = 18.dp.toPx()
                val e = (t / 2f).coerceAtLeast(0.5f)
                val borderFactor = (visorTune.borderAlpha / 0.35f).coerceIn(0f, 2f)
                val glowFactor = (visorTune.glowAlpha / 0.5f).coerceIn(0f, 2f)
                val lineColor = HudTokens.BorderActive.copy(
                    alpha = (VISOR_STROKE_ALPHA * 1.15f * visorAlpha / 0.65f * borderFactor).coerceIn(0f, 1f),
                )
                val glowColor = HudTokens.CyanGlow.copy(
                    alpha = (0.34f * visorAlpha / 0.65f * glowFactor).coerceIn(0f, 1f),
                )

                if (t > 0f) {
                    val stroke = Stroke(width = t)
                    val glowStroke = Stroke(width = t * 3.2f)
                    // 1. Верхний рельс: одна чистая тонкая циановая линия из верхних углов
                    // прямо в стык со скосами трапеции ресурсов (без двойных линий и ступенек).
                    val trapLeftX = (half + resOffsetXDp.dp.toPx() - resHalfWidthDp.dp.toPx()).coerceAtLeast(c)
                    val trapRightX = (half + resOffsetXDp.dp.toPx() + resHalfWidthDp.dp.toPx()).coerceAtMost(w - c)
                    val cornerTail = 28.dp.toPx()

                    val topLeftPath = Path().apply {
                        moveTo(e, c)
                        lineTo(c, e)
                        lineTo(trapLeftX, e)
                    }
                    drawPath(topLeftPath, color = glowColor, style = glowStroke)
                    drawPath(topLeftPath, color = lineColor, style = stroke)
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor, Color.Transparent),
                            startY = c,
                            endY = c + cornerTail,
                        ),
                        start = Offset(e, c),
                        end = Offset(e, c + cornerTail),
                        strokeWidth = t,
                    )

                    val topRightPath = Path().apply {
                        moveTo(trapRightX, e)
                        lineTo(w - c, e)
                        lineTo(w - e, c)
                    }
                    drawPath(topRightPath, color = glowColor, style = glowStroke)
                    drawPath(topRightPath, color = lineColor, style = stroke)
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor, Color.Transparent),
                            startY = c,
                            endY = c + cornerTail,
                        ),
                        start = Offset(w - e, c),
                        end = Offset(w - e, c + cornerTail),
                        strokeWidth = t,
                    )

                    // 2. Нижний тонкий светящийся рельс к внешним скосам крыльев дока:
                    // мягко затухает по краям без резких обрывов и без наезда на шторку БАЗЫ и кнопки.
                    val gap = dockHalfWidthDp.dp.toPx()
                    val leftDockX = (half - gap).coerceAtLeast(c)
                    val rightDockX = (half + gap).coerceAtMost(w - c)
                    val bottomOuterSpan = if (hideBottomRight) {
                        minOf(leftDockX - c, 128.dp.toPx()).coerceAtLeast(36.dp.toPx())
                    } else {
                        minOf(leftDockX - c, 172.dp.toPx()).coerceAtLeast(36.dp.toPx())
                    }
                    val leftStart = (leftDockX - bottomOuterSpan).coerceAtLeast(e)
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, glowColor, glowColor),
                            startX = leftStart,
                            endX = leftDockX,
                        ),
                        start = Offset(leftStart, h - e),
                        end = Offset(leftDockX, h - e),
                        strokeWidth = t * 3.2f,
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, lineColor.copy(alpha = lineColor.alpha * 0.65f), lineColor),
                            startX = leftStart,
                            endX = leftDockX,
                        ),
                        start = Offset(leftStart, h - e),
                        end = Offset(leftDockX, h - e),
                        strokeWidth = t,
                    )
                    val rightSpan = if (hideBottomRight) {
                        minOf((w - c) - rightDockX, 64.dp.toPx()).coerceAtLeast(24.dp.toPx())
                    } else {
                        minOf((w - c) - rightDockX, 172.dp.toPx()).coerceAtLeast(36.dp.toPx())
                    }
                    val rightEnd = (rightDockX + rightSpan).coerceAtMost(w - e)
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(glowColor, glowColor, Color.Transparent),
                            startX = rightDockX,
                            endX = rightEnd,
                        ),
                        start = Offset(rightDockX, h - e),
                        end = Offset(rightEnd, h - e),
                        strokeWidth = t * 3.2f,
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(lineColor, lineColor.copy(alpha = lineColor.alpha * 0.65f), Color.Transparent),
                            startX = rightDockX,
                            endX = rightEnd,
                        ),
                        start = Offset(rightDockX, h - e),
                        end = Offset(rightEnd, h - e),
                        strokeWidth = t,
                    )
                }

                // 3. Скошенные боковые ниши визора по центру левой и правой кромок (~33% высоты)
                // со светящимся вертикальным циановым световым баром (ядро 4 dp + мягкий glow 15 dp).
                val nicheHeight = if (visorTune.height > 0f) {
                    visorTune.height.dp.toPx()
                } else {
                    (h * 0.33f).coerceIn(96.dp.toPx(), 240.dp.toPx())
                }
                val nicheTop = (h - nicheHeight) / 2f
                val nicheBottom = nicheTop + nicheHeight
                val nicheInset = 10.dp.toPx()
                val nicheChamfer = 14.dp.toPx()
                val nicheTail = 22.dp.toPx()

                if (t > 0f) {
                    val nicheStroke = Stroke(width = t)
                    val nicheFillColor = VISOR_GLASS_BOTTOM.copy(
                        alpha = (0.34f * visorAlpha / 0.65f *
                            (visorTune.bgAlpha / 0.85f).coerceIn(0f, 2f)).coerceIn(0f, 0.75f),
                    )

                    fun drawSideNiche(isLeft: Boolean) {
                        val edgeX = if (isLeft) e else w - e
                        val innerX = if (isLeft) e + nicheInset else w - e - nicheInset
                        val fillPath = Path().apply {
                            moveTo(edgeX, nicheTop)
                            lineTo(innerX, nicheTop + nicheChamfer)
                            lineTo(innerX, nicheBottom - nicheChamfer)
                            lineTo(edgeX, nicheBottom)
                            close()
                        }
                        drawPath(fillPath, color = nicheFillColor)

                        val contourPath = Path().apply {
                            moveTo(edgeX, nicheTop)
                            lineTo(innerX, nicheTop + nicheChamfer)
                            lineTo(innerX, nicheBottom - nicheChamfer)
                            lineTo(edgeX, nicheBottom)
                        }
                        drawPath(contourPath, color = glowColor, style = Stroke(width = t * 2.8f))
                        drawPath(contourPath, color = lineColor, style = nicheStroke)

                        // Мягкие затухающие хвосты сверху и снизу ниши (без сплошной проволоки по высоте).
                        drawLine(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, lineColor),
                                startY = (nicheTop - nicheTail).coerceAtLeast(c),
                                endY = nicheTop,
                            ),
                            start = Offset(edgeX, (nicheTop - nicheTail).coerceAtLeast(c)),
                            end = Offset(edgeX, nicheTop),
                            strokeWidth = t,
                        )
                        drawLine(
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor, Color.Transparent),
                                startY = nicheBottom,
                                endY = (nicheBottom + nicheTail).coerceAtMost(h - c),
                            ),
                            start = Offset(edgeX, nicheBottom),
                            end = Offset(edgeX, (nicheBottom + nicheTail).coerceAtMost(h - c)),
                            strokeWidth = t,
                        )
                    }

                    drawSideNiche(isLeft = true)
                    drawSideNiche(isLeft = false)
                }

                if (railAlpha > 0.01f) {
                    val barTop = nicheTop + nicheChamfer * 0.72f
                    val barHeight = (nicheHeight - nicheChamfer * 1.44f).coerceAtLeast(48.dp.toPx())
                    val barFactor = if (visorTune.width > 0f) {
                        (visorTune.width / tuner.visorRailWidthDp.coerceAtLeast(1f)).coerceIn(0.2f, 6f)
                    } else 1f
                    val glowW = 15.dp.toPx() * barFactor
                    val midW = 8.dp.toPx() * barFactor
                    val coreW = 4.dp.toPx() * barFactor
                    val coreInset = 1.5.dp.toPx() * barFactor

                    fun drawLightBar(isLeft: Boolean) {
                        val glowX = if (isLeft) e else w - e - glowW
                        val midX = if (isLeft) e + 0.5.dp.toPx() else w - e - 0.5.dp.toPx() - midW
                        val coreX = if (isLeft) e + coreInset else w - e - coreInset - coreW

                        // Мягкий внешний вертикальный glow 15 dp.
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.00f to Color.Transparent,
                                    0.18f to HudTokens.CyanGlow.copy(alpha = 0.24f * railAlpha),
                                    0.50f to HudTokens.CyanGlow.copy(alpha = 0.44f * railAlpha),
                                    0.82f to HudTokens.CyanGlow.copy(alpha = 0.24f * railAlpha),
                                    1.00f to Color.Transparent,
                                ),
                                startY = barTop,
                                endY = barTop + barHeight,
                            ),
                            topLeft = Offset(glowX, barTop),
                            size = Size(glowW, barHeight),
                        )
                        // Средний циановый ореол 8 dp.
                        val midTop = barTop + barHeight * 0.04f
                        val midH = barHeight * 0.92f
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.00f to Color.Transparent,
                                    0.16f to HudTokens.BorderActive.copy(alpha = 0.42f * railAlpha),
                                    0.50f to HudTokens.BorderActive.copy(alpha = 0.64f * railAlpha),
                                    0.84f to HudTokens.BorderActive.copy(alpha = 0.42f * railAlpha),
                                    1.00f to Color.Transparent,
                                ),
                                startY = midTop,
                                endY = midTop + midH,
                            ),
                            topLeft = Offset(midX, midTop),
                            size = Size(midW, midH),
                        )
                        // Яркая сердцевина 4 dp.
                        val coreTop = barTop + barHeight * 0.07f
                        val coreH = barHeight * 0.86f
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.00f to Color.Transparent,
                                    0.14f to HudTokens.BorderActive.copy(alpha = 0.96f * railAlpha),
                                    0.50f to Color.White.copy(alpha = 0.96f * railAlpha),
                                    0.86f to HudTokens.BorderActive.copy(alpha = 0.96f * railAlpha),
                                    1.00f to Color.Transparent,
                                ),
                                startY = coreTop,
                                endY = coreTop + coreH,
                            ),
                            topLeft = Offset(coreX, coreTop),
                            size = Size(coreW, coreH),
                        )
                    }

                    drawLightBar(isLeft = true)
                    drawLightBar(isLeft = false)
                }
            },
        )
        }
    }
}

/**
 * [V62a] Контур визора ТОЛЬКО из PNG-ассетов: боковые рейлы
 * `hud_visor_rail_left/right`, верхний соединитель `hud_visor_top_connector`
 * и четыре угловые вставки `hud_visor_edge_*`.
 *
 * Здесь нет ни одного процедурного `Canvas`-контура: никаких синих линий и
 * скошенной проволоки под PNG. `bgAlpha` — прозрачность ассетов,
 * `glowAlpha` мягко усиливает их, не добавляя линий.
 */
@Composable
private fun BoxScope.VisorAssetFrame(
    tune: HudElementTune,
    wDp: Float,
    hDp: Float,
) {
    val baseAlpha = tune.bgAlpha.coerceIn(0f, 1f)
    if (baseAlpha <= 0.001f) return
    val glowA = tune.glowAlpha.coerceIn(0f, 1f)
    val alpha = (baseAlpha + glowA * 0.08f).coerceIn(0f, 1f)
    val bgScaleX = tune.bgScaleX.coerceIn(0.50f, 2.00f)
    val bgScaleY = tune.bgScaleY.coerceIn(0.50f, 2.00f)
    val railH = (hDp * 0.55f).coerceAtLeast(60f)
    val railW = railH * (108f / 711f)
    Image(
        painter = painterResource(HudAssets.VisorRailLeft),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.CenterStart)
            .size(width = railW.dp, height = railH.dp)
            .graphicsLayer { scaleX = bgScaleX; scaleY = bgScaleY },
        contentScale = ContentScale.Fit,
        alpha = alpha,
    )
    Image(
        painter = painterResource(HudAssets.VisorRailRight),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .size(width = railW.dp, height = railH.dp)
            .graphicsLayer { scaleX = bgScaleX; scaleY = bgScaleY },
        contentScale = ContentScale.Fit,
        alpha = alpha,
    )
    val connW = (wDp * 0.55f).coerceAtLeast(120f)
    val connH = connW * (49f / 1016f)
    Image(
        painter = painterResource(HudAssets.VisorTopConnector),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .size(width = connW.dp, height = connH.dp)
            .graphicsLayer { scaleX = bgScaleX; scaleY = bgScaleY },
        contentScale = ContentScale.FillBounds,
        alpha = alpha,
    )
    val edgeH = 16f
    val edgeW = edgeH * (464f / 46f)
    Image(
        painter = painterResource(HudAssets.VisorEdgeTopLeft),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.TopStart)
            .size(width = edgeW.dp, height = edgeH.dp)
            .graphicsLayer { scaleX = bgScaleX; scaleY = bgScaleY },
        contentScale = ContentScale.FillBounds,
        alpha = alpha,
    )
    Image(
        painter = painterResource(HudAssets.VisorEdgeTopRight),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .size(width = edgeW.dp, height = edgeH.dp)
            .graphicsLayer { scaleX = bgScaleX; scaleY = bgScaleY },
        contentScale = ContentScale.FillBounds,
        alpha = alpha,
    )
    val bottomH = 15f
    val bottomW = bottomH * (418f / 45f)
    Image(
        painter = painterResource(HudAssets.VisorEdgeBottomLeft),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .size(width = bottomW.dp, height = bottomH.dp)
            .graphicsLayer { scaleX = bgScaleX; scaleY = bgScaleY },
        contentScale = ContentScale.FillBounds,
        alpha = alpha,
    )
    Image(
        painter = painterResource(HudAssets.VisorEdgeBottomRight),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(width = bottomW.dp, height = bottomH.dp)
            .graphicsLayer { scaleX = bgScaleX; scaleY = bgScaleY },
        contentScale = ContentScale.FillBounds,
        alpha = alpha,
    )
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
    val tuner = LocalHudTuner.current
    val tune = tuner.planetDrawer
    HudPressSurface(
        onClick = if (enabled) onClick else null,
        modifier = modifier.height(height),
        contentAlignment = Alignment.Center,
    ) {
        // [V62c] `useAsset` переключает `hud_btn_action_*` (9-slice) / стекло Compose.
        if (tune.useAsset) {
            val asset = if (glow) HudAssets.ActionGlow else HudAssets.ActionNormal
            val insets = nineSliceInsetsFor(asset)
            NineSliceImage(
                resId = asset,
                modifier = Modifier.matchParentSize(),
                insetLeftPx = insets.leftPx,
                insetTopPx = insets.topPx,
                insetRightPx = insets.rightPx,
                insetBottomPx = insets.bottomPx,
                alpha = if (enabled) tune.bgAlpha else tune.bgAlpha * 0.45f,
            )
        } else {
            val shape = ChamferedPanelShape(
                topLeft = 8.dp,
                topRight = 4.dp,
                bottomRight = 8.dp,
                bottomLeft = 4.dp,
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                (if (glow) HudTokens.ActiveTabBgTop else HudTokens.PanelBgTop)
                                    .copy(alpha = tune.bgAlpha.coerceIn(0f, 1f)),
                                (if (glow) HudTokens.ActiveTabBgBottom else HudTokens.PanelBgBottom)
                                    .copy(alpha = tune.bgAlpha.coerceIn(0f, 1f)),
                            ),
                        ),
                    )
                    .then(
                        if (tune.borderAlpha > 0.001f) {
                            Modifier.border(
                                1.dp,
                                VISOR_STEEL_EDGE.copy(alpha = tune.borderAlpha.coerceIn(0f, 1f)),
                                shape,
                            )
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        ChromeLabel(
            label.uppercase(),
            HudType.Tab,
            color = if (enabled) HudTokens.TextPrimary else HudTokens.TextMuted,
            modifier = Modifier.padding(horizontal = (7f + tune.gap * 0.5f).coerceAtLeast(2f).dp),
            scale = tuner.panelBodyTextScale * tune.textScale,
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
    val shape = ChamferedPanelShape(
        topLeft = 10.dp,
        topRight = 0.dp,
        bottomRight = 10.dp,
        bottomLeft = 0.dp,
    )
    val bg = tuner.panelBgAlpha.coerceIn(0.72f, 0.92f) * 0.94f
    HudPressSurface(
        onClick = {
            TacticalAudioEngine.play(TacticalSound.UI_TAP)
            onClick()
        },
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        CALM_GLASS_TOP.copy(alpha = bg),
                        CALM_GLASS_BOTTOM.copy(alpha = bg),
                    ),
                ),
            )
            .border(1.dp, VISOR_STEEL_EDGE.copy(alpha = 0.42f), shape),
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
                color = VISOR_STEEL_EDGE,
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

/**
 * [V62a] Спокойный чип в стиле нового HUD для блоков `ПРОЛОГ`, `ПРОТЕКТОРАТ`
 * и `ВАРП-МАЯК`.
 *
 * Тёмно-синее матовое стекло `#081624` (`bgAlpha`, дефолт `0.84`) и
 * приглушённый стальной кант `#3D5B70` (`borderAlpha`, дефолт `0.42`) без
 * яркой неоново-синей обводки. Все поля `HudElementTune` применяются вживую,
 * `target` регистрирует блок для `🎯` и `✋`.
 */
@Composable
fun HudCalmChip(
    text: String,
    tune: HudElementTune,
    modifier: Modifier = Modifier,
    badge: Color? = null,
    indicatorColor: Color? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    target: TunerTarget? = null,
) {
    val shape = ChamferedPanelShape(
        topLeft = 10.dp,
        topRight = 0.dp,
        bottomRight = 10.dp,
        bottomLeft = 0.dp,
    )
    val bg = tune.bgAlpha.coerceIn(0f, 1f)
    val border = tune.borderAlpha.coerceIn(0f, 1f)
    var m = modifier
        .offset(x = tune.offsetX.dp, y = tune.offsetY.dp)
        .then(if (tune.width > 0f) Modifier.width(tune.width.dp) else Modifier)
        .then(
            if (tune.height > 0f) Modifier.height(tune.height.dp)
            else Modifier.heightIn(min = 34.dp),
        )
        .graphicsLayer {
            alpha = tune.alpha.coerceIn(0f, 1f)
            val s = tune.scale.coerceIn(0.40f, 2.00f)
            scaleX = s
            scaleY = s
        }
    if (target != null) m = m.tunerTarget(target)
    HudPressSurface(
        onClick = if (enabled) onClick else null,
        modifier = m,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .tunerGlow(tune.glowAlpha, 4f, 6f)
                .bgScaled(tune)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            CALM_GLASS_TOP.copy(alpha = bg),
                            CALM_GLASS_BOTTOM.copy(alpha = bg),
                        ),
                    ),
                )
                .then(
                    if (border > 0.001f) {
                        Modifier.border(1.dp, VISOR_STEEL_EDGE.copy(alpha = border), shape)
                    } else {
                        Modifier
                    },
                ),
        )
        Row(
            Modifier
                .graphicsLayer {
                    translationX = tune.contentOffsetX.dp.toPx()
                    translationY = tune.contentOffsetY.dp.toPx()
                }
                .padding(
                    horizontal = (12f + tune.paddingH).coerceAtLeast(0f).dp,
                    vertical = (6f + tune.paddingV).coerceAtLeast(0f).dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (indicatorColor != null) {
                Box(
                    Modifier
                        .size((8f * tune.iconScale.coerceIn(0.50f, 2.00f)).dp)
                        .background(indicatorColor, CircleShape),
                )
            }
            BasicText(
                text = text.uppercase(),
                style = HudType.Tab.copy(
                    fontSize = HudType.Tab.fontSize * tune.textScale.coerceIn(0.50f, 2.00f),
                    color = if (enabled) HudTokens.TextPrimary else HudTokens.TextMuted,
                ),
                maxLines = 1,
                softWrap = false,
            )
            if (badge != null) {
                Box(Modifier.size(7.dp).background(badge, CircleShape))
            }
        }
    }
}
