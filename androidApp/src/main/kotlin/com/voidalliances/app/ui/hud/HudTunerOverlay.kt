package com.voidalliances.app.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/**
 * [V60b] Удобное live-меню полного контроля над HUD.
 *
 * - Полупрозрачная боковая панель `36%` ширины без тёмного scrim.
 * - В шапке `⇄` (перенос панели на другой край), `🎯` (выбор блока тапом),
 *   `👁` (свернуть в одну плавающую кнопку) и `✕` (закрыть редактор).
 * - 11 чипов блоков: `Общее` + 10 независимых блоков [HudBlock].
 * - Параметры каждого блока — из [HudElementTune], только реально работающие.
 * - Внизу: `Сброс блока`, `Сброс всего` (2 тапа) и `📋 Копировать` (JSON).
 */
@Composable
fun HudTunerOverlay(
    config: HudTunerConfig,
    onChange: (HudTunerConfig) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    /** Растёт при включении тюнера: панель разворачивается сама. */
    expandSignal: Int = 0,
    /** Состояние режима `🎯 ВЫБОР`; `null` — режим недоступен. */
    picker: TunerPickerState? = null,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    var minimized by remember { mutableStateOf(false) }
    LaunchedEffect(expandSignal) {
        if (expandSignal > 0) {
            expanded = true
            minimized = false
        }
    }
    if (!expanded) return

    var onRight by remember { mutableStateOf(true) }
    var selectedBlock by remember { mutableStateOf<HudBlock?>(null) }
    var resetAllArmed by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val picked = picker?.target

    // Тап по элементу (`🎯`) переключает инспектор на его блок.
    LaunchedEffect(picked) {
        val mapped = blockForTarget(picked)
        if (mapped != null) selectedBlock = mapped
    }
    LaunchedEffect(resetAllArmed) {
        if (resetAllArmed) {
            delay(3000)
            resetAllArmed = false
        }
    }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }
    // Тонкая пунктирная рамка выбранного блока, пока инспектор открыт.
    LaunchedEffect(selectedBlock, expanded, minimized) {
        picker?.highlighted = if (expanded && !minimized) targetForBlock(selectedBlock) else null
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        if (minimized) {
            // Одна маленькая плавающая кнопка: 100% чистый экран.
            TunerButton(
                text = "TUNER",
                modifier = Modifier
                    .align(if (onRight) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(10.dp),
            ) { minimized = false }
            return@BoxWithConstraints
        }

        // Полноэкранный перехват тапа в режиме выбора (под панелью).
        picker?.let { state ->
            TunerPickCatcher(picker = state, modifier = Modifier.fillMaxSize())
        }

        val panelWidth = (maxWidth * 0.36f).coerceIn(260.dp, 520.dp)
        val shape = RoundedCornerShape(8.dp)
        Column(
            modifier = Modifier
                .align(if (onRight) Alignment.TopEnd else Alignment.TopStart)
                .padding(vertical = 2.dp, horizontal = 2.dp)
                .width(panelWidth)
                .fillMaxHeight()
                .clip(shape)
                .background(HudTokens.PanelBgBottom.copy(alpha = 0.80f), shape)
                .border(1.dp, HudTokens.BorderDefault.copy(alpha = 0.50f), shape)
                .padding(PaddingValues(horizontal = 7.dp, vertical = 5.dp)),
        ) {
            // ---------- Шапка: ⇄ / 🎯 / 👁 / ✕ ----------
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TunerButton("⇄") { onRight = !onRight }
                if (picker != null) {
                    TunerButton(
                        text = "🎯",
                        active = picker.pickMode,
                    ) { picker.changePickMode(!picker.pickMode) }
                }
                BasicText(
                    text = if (picker?.pickMode == true) "Нажмите на блок" else "HUD ИНСПЕКТОР",
                    style = HudType.Micro.copy(
                        fontSize = 9.sp,
                        color = if (picker?.pickMode == true) HudTokens.BorderActive else HudTokens.TextSecondary,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                TunerButton("👁") { minimized = true }
                TunerButton("✕") { expanded = false }
            }
            Spacer(Modifier.height(4.dp))

            // ---------- Чипы блоков ----------
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TunerButton(
                    text = "Общее",
                    active = selectedBlock == null,
                ) { selectedBlock = null }
                HudBlock.entries.forEach { block ->
                    TunerButton(
                        text = block.title,
                        active = selectedBlock == block,
                    ) {
                        selectedBlock = block
                        if (picker != null) picker.clearTarget()
                    }
                }
            }
            Spacer(Modifier.height(3.dp))

            // ---------- Параметры выбранного блока ----------
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                val block = selectedBlock
                if (block == null) {
                    val currentConfig by rememberUpdatedState(config)
                    val currentChange by rememberUpdatedState(onChange)
                    val value = currentConfig.globalHudScale
                    TunerValueRow(
                        label = "Общий масштаб HUD",
                        value = formatScale(value),
                        onReset = { currentChange(currentConfig.copy(globalHudScale = 1f)) },
                        onMinus = {
                            applyScalar(currentConfig.globalHudScale - 0.02f, 0.70f, 1.40f, 0.02f) { v ->
                                currentChange(currentConfig.copy(globalHudScale = v))
                            }
                        },
                        onPlus = {
                            applyScalar(currentConfig.globalHudScale + 0.02f, 0.70f, 1.40f, 0.02f) { v ->
                                currentChange(currentConfig.copy(globalHudScale = v))
                            }
                        },
                        fraction = ((value - 0.70f) / (1.40f - 0.70f)).coerceIn(0f, 1f),
                        onFraction = { f ->
                            applyScalar(0.70f + 0.70f * f, 0.70f, 1.40f, 0.02f) { v ->
                                currentChange(currentConfig.copy(globalHudScale = v))
                            }
                        },
                    )
                    BasicText(
                        text = "Выберите блок выше или нажмите 🎯 и коснитесь элемента HUD.",
                        style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.TextSecondary),
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                    )
                } else {
                    val tune = config.element(block)
                    val visible = visibleParams(block)
                    val defaults = HudElementTune()
                    val currentConfig by rememberUpdatedState(config)
                    val currentChange by rememberUpdatedState(onChange)

                    fun update(next: HudElementTune) {
                        currentChange(currentConfig.withElement(block, next))
                    }

                    val positionParams = listOf(
                        HudParamId.OFFSET_X, HudParamId.OFFSET_Y,
                        HudParamId.WIDTH, HudParamId.HEIGHT, HudParamId.SCALE,
                    ).filter { it in visible }
                    val styleParams = listOf(
                        HudParamId.ALPHA, HudParamId.BG_ALPHA, HudParamId.BORDER_ALPHA,
                        HudParamId.GLOW_ALPHA, HudParamId.USE_ASSET,
                    ).filter { it in visible }
                    val contentParams = listOf(
                        HudParamId.ICON_SCALE, HudParamId.TEXT_SCALE, HudParamId.GAP,
                    ).filter { it in visible }

                    @Composable
                    fun renderList(params: List<HudParamId>) {
                        params.forEach { param ->
                            if (param.kind == HudParamKind.TOGGLE) {
                                val on = tune.get(param) >= 0.5f
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    BasicText(
                                        text = param.label,
                                        style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.TextSecondary),
                                        modifier = Modifier.weight(1f),
                                    )
                                    TunerButton(
                                        text = if (on) "PNG / ассет" else "Стекло",
                                        active = on,
                                    ) { update(tune.set(param, if (on) 0f else 1f)) }
                                    TunerButton("↺") {
                                        update(tune.set(param, defaults.get(param)))
                                    }
                                }
                            } else {
                                val value = tune.get(param)
                                val range = param.range
                                val currentTune by rememberUpdatedState(tune)
                                TunerValueRow(
                                    label = param.label,
                                    value = param.format(value),
                                    onReset = {
                                        update(currentTune.set(param, defaults.get(param)))
                                    },
                                    onMinus = {
                                        applyScalar(currentTune.get(param) - range.stepButton, range.min, range.max, range.step) { v ->
                                            update(currentTune.set(param, v))
                                        }
                                    },
                                    onPlus = {
                                        applyScalar(currentTune.get(param) + range.stepButton, range.min, range.max, range.step) { v ->
                                            update(currentTune.set(param, v))
                                        }
                                    },
                                    fraction = ((value - range.min) / (range.max - range.min)).coerceIn(0f, 1f),
                                    onFraction = { f ->
                                        applyScalar(range.min + (range.max - range.min) * f, range.min, range.max, range.step) { v ->
                                            update(currentTune.set(param, v))
                                        }
                                    },
                                )
                            }
                        }
                    }

                    if (positionParams.isNotEmpty()) {
                        TunerGroupHeader("Позиция и размер")
                        renderList(positionParams)
                    }
                    if (styleParams.isNotEmpty()) {
                        TunerGroupHeader("Стиль и прозрачность")
                        renderList(styleParams)
                    }
                    if (contentParams.isNotEmpty()) {
                        TunerGroupHeader("Контент")
                        renderList(contentParams)
                    }
                }
            }

            Spacer(Modifier.height(3.dp))
            // ---------- Нижняя панель инспектора ----------
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TunerButton(
                    text = "Сброс блока",
                    modifier = Modifier.weight(1f),
                    active = selectedBlock != null,
                ) {
                    selectedBlock?.let { block -> onChange(config.resetElement(block)) }
                }
                TunerButton(
                    text = if (resetAllArmed) "Точно?" else "Сброс всего",
                    modifier = Modifier.weight(1f),
                    active = resetAllArmed,
                ) {
                    if (resetAllArmed) {
                        onReset()
                        resetAllArmed = false
                    } else {
                        resetAllArmed = true
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            TunerButton(
                text = if (copied) "Скопировано!" else "📋 Копировать",
                modifier = Modifier.fillMaxWidth(),
                active = copied,
            ) {
                clipboard.setText(AnnotatedString(HudTunerConfig.toJson(config)))
                copied = true
            }
        }
    }
}

// ---------- Служебные модели инспектора ----------

private enum class HudParamKind { DP_SIGNED, DP_POS, SCALE, ALPHA, GAP, TOGGLE }

private data class HudParamRange(
    val min: Float,
    val max: Float,
    val step: Float,
    val stepButton: Float,
)

private enum class HudParamId(val label: String, val kind: HudParamKind) {
    OFFSET_X("Сдвиг X", HudParamKind.DP_SIGNED),
    OFFSET_Y("Сдвиг Y", HudParamKind.DP_SIGNED),
    WIDTH("Ширина", HudParamKind.DP_POS),
    HEIGHT("Высота", HudParamKind.DP_POS),
    SCALE("Масштаб", HudParamKind.SCALE),
    ALPHA("Прозрачность", HudParamKind.ALPHA),
    BG_ALPHA("Фон", HudParamKind.ALPHA),
    BORDER_ALPHA("Обводка", HudParamKind.ALPHA),
    GLOW_ALPHA("Свечение", HudParamKind.ALPHA),
    ICON_SCALE("Иконки", HudParamKind.SCALE),
    TEXT_SCALE("Шрифт", HudParamKind.SCALE),
    GAP("Зазор", HudParamKind.GAP),
    USE_ASSET("Ассет", HudParamKind.TOGGLE),
    ;

    val range: HudParamRange
        get() = when (kind) {
            HudParamKind.DP_SIGNED -> HudParamRange(-250f, 250f, 1f, 1f)
            HudParamKind.DP_POS -> when (this) {
                WIDTH -> HudParamRange(0f, 600f, 1f, 1f)
                HEIGHT -> HudParamRange(0f, 320f, 1f, 1f)
                else -> HudParamRange(0f, 600f, 1f, 1f)
            }
            HudParamKind.SCALE -> when (this) {
                ICON_SCALE, TEXT_SCALE -> HudParamRange(0.50f, 2.00f, 0.02f, 0.02f)
                else -> HudParamRange(0.40f, 2.00f, 0.02f, 0.02f)
            }
            HudParamKind.ALPHA -> HudParamRange(0f, 1f, 0.02f, 0.02f)
            HudParamKind.GAP -> HudParamRange(-10f, 40f, 1f, 1f)
            HudParamKind.TOGGLE -> HudParamRange(0f, 1f, 1f, 1f)
        }

    fun format(value: Float): String = when (kind) {
        HudParamKind.DP_SIGNED -> {
            val i = value.roundToInt()
            if (i >= 0) String.format(Locale.US, "+%d dp", i) else String.format(Locale.US, "%d dp", i)
        }
        HudParamKind.DP_POS -> {
            if (value <= 0.001f) "авто" else String.format(Locale.US, "%d dp", value.roundToInt())
        }
        HudParamKind.SCALE -> String.format(Locale.US, "%.2fx", value)
        HudParamKind.ALPHA -> String.format(Locale.US, "%.2f", value)
        HudParamKind.GAP -> {
            val i = value.roundToInt()
            if (i > 0) String.format(Locale.US, "+%d dp", i) else String.format(Locale.US, "%d dp", i)
        }
        HudParamKind.TOGGLE -> if (value >= 0.5f) "PNG" else "Стекло"
    }
}

private fun formatScale(value: Float): String = String.format(Locale.US, "%.2fx", value)

/** Параметры, которые реально работают в выбранном блоке. */
private fun visibleParams(block: HudBlock): Set<HudParamId> = when (block) {
    HudBlock.RESOURCES_BAR,
    HudBlock.PROFILE_BLOCK,
    HudBlock.TOP_RIGHT_BUTTONS,
    HudBlock.DOCK_WINGS,
    -> HudParamId.entries.toSet()
    HudBlock.DOCK_ORB -> setOf(
        HudParamId.OFFSET_X, HudParamId.OFFSET_Y, HudParamId.WIDTH, HudParamId.SCALE,
        HudParamId.ALPHA, HudParamId.BG_ALPHA, HudParamId.BORDER_ALPHA, HudParamId.GLOW_ALPHA,
        HudParamId.ICON_SCALE, HudParamId.TEXT_SCALE, HudParamId.GAP,
    )
    HudBlock.BOTTOM_LEFT_CONTROLS -> setOf(
        HudParamId.OFFSET_X, HudParamId.OFFSET_Y, HudParamId.WIDTH, HudParamId.HEIGHT,
        HudParamId.SCALE, HudParamId.ALPHA, HudParamId.BG_ALPHA, HudParamId.BORDER_ALPHA,
        HudParamId.ICON_SCALE, HudParamId.TEXT_SCALE, HudParamId.GAP, HudParamId.USE_ASSET,
    )
    HudBlock.FLEET_CARD -> setOf(
        HudParamId.OFFSET_X, HudParamId.OFFSET_Y, HudParamId.WIDTH, HudParamId.HEIGHT,
        HudParamId.SCALE, HudParamId.ALPHA, HudParamId.BG_ALPHA, HudParamId.BORDER_ALPHA,
        HudParamId.GLOW_ALPHA, HudParamId.TEXT_SCALE, HudParamId.USE_ASSET,
    )
    HudBlock.VISOR_FRAME -> setOf(
        HudParamId.OFFSET_X, HudParamId.OFFSET_Y, HudParamId.WIDTH, HudParamId.HEIGHT,
        HudParamId.SCALE, HudParamId.ALPHA, HudParamId.BG_ALPHA, HudParamId.BORDER_ALPHA,
        HudParamId.GLOW_ALPHA, HudParamId.USE_ASSET,
    )
    HudBlock.PLANET_DRAWER -> HudParamId.entries.toSet()
    HudBlock.PLANET_MEDALLIONS -> setOf(
        HudParamId.OFFSET_X, HudParamId.OFFSET_Y, HudParamId.WIDTH, HudParamId.HEIGHT,
        HudParamId.SCALE, HudParamId.ALPHA, HudParamId.BG_ALPHA, HudParamId.BORDER_ALPHA,
        HudParamId.GLOW_ALPHA, HudParamId.ICON_SCALE, HudParamId.TEXT_SCALE,
        HudParamId.USE_ASSET,
    )
}

private fun HudElementTune.get(param: HudParamId): Float = when (param) {
    HudParamId.OFFSET_X -> offsetX
    HudParamId.OFFSET_Y -> offsetY
    HudParamId.WIDTH -> width
    HudParamId.HEIGHT -> height
    HudParamId.SCALE -> scale
    HudParamId.ALPHA -> alpha
    HudParamId.BG_ALPHA -> bgAlpha
    HudParamId.BORDER_ALPHA -> borderAlpha
    HudParamId.GLOW_ALPHA -> glowAlpha
    HudParamId.ICON_SCALE -> iconScale
    HudParamId.TEXT_SCALE -> textScale
    HudParamId.GAP -> gap
    HudParamId.USE_ASSET -> if (useAsset) 1f else 0f
}

private fun HudElementTune.set(param: HudParamId, value: Float): HudElementTune = when (param) {
    HudParamId.OFFSET_X -> copy(offsetX = value.coerceIn(-250f, 250f))
    HudParamId.OFFSET_Y -> copy(offsetY = value.coerceIn(-250f, 250f))
    HudParamId.WIDTH -> copy(width = value.coerceIn(0f, 600f))
    HudParamId.HEIGHT -> copy(height = value.coerceIn(0f, 320f))
    HudParamId.SCALE -> copy(scale = value.coerceIn(0.40f, 2.00f))
    HudParamId.ALPHA -> copy(alpha = value.coerceIn(0f, 1f))
    HudParamId.BG_ALPHA -> copy(bgAlpha = value.coerceIn(0f, 1f))
    HudParamId.BORDER_ALPHA -> copy(borderAlpha = value.coerceIn(0f, 1f))
    HudParamId.GLOW_ALPHA -> copy(glowAlpha = value.coerceIn(0f, 1f))
    HudParamId.ICON_SCALE -> copy(iconScale = value.coerceIn(0.50f, 2.00f))
    HudParamId.TEXT_SCALE -> copy(textScale = value.coerceIn(0.50f, 2.00f))
    HudParamId.GAP -> copy(gap = value.coerceIn(-10f, 40f))
    HudParamId.USE_ASSET -> copy(useAsset = value >= 0.5f)
}

private fun applyScalar(raw: Float, min: Float, max: Float, step: Float, emit: (Float) -> Unit) {
    val coerced = raw.coerceIn(min, max)
    val rounded = Math.round((coerced - min) / step) * step + min
    emit(rounded.coerceIn(min, max))
}

private fun blockForTarget(target: TunerTarget?): HudBlock? = when (target) {
    TunerTarget.RESOURCES -> HudBlock.RESOURCES_BAR
    TunerTarget.PROFILE -> HudBlock.PROFILE_BLOCK
    TunerTarget.TOP_BUTTONS -> HudBlock.TOP_RIGHT_BUTTONS
    TunerTarget.DOCK_ORB -> HudBlock.DOCK_ORB
    TunerTarget.DOCK, TunerTarget.DOCK_LEFT_WING, TunerTarget.DOCK_RIGHT_WING -> HudBlock.DOCK_WINGS
    TunerTarget.OPS_CHIP -> HudBlock.BOTTOM_LEFT_CONTROLS
    TunerTarget.FLEET_CARD -> HudBlock.FLEET_CARD
    TunerTarget.VISOR_DECOR -> HudBlock.VISOR_FRAME
    TunerTarget.PLANET_DRAWER -> HudBlock.PLANET_DRAWER
    TunerTarget.MEDALLIONS -> HudBlock.PLANET_MEDALLIONS
    else -> null
}

private fun targetForBlock(block: HudBlock?): TunerTarget? = when (block) {
    HudBlock.RESOURCES_BAR -> TunerTarget.RESOURCES
    HudBlock.PROFILE_BLOCK -> TunerTarget.PROFILE
    HudBlock.TOP_RIGHT_BUTTONS -> TunerTarget.TOP_BUTTONS
    HudBlock.DOCK_ORB -> TunerTarget.DOCK_ORB
    HudBlock.DOCK_WINGS -> TunerTarget.DOCK_LEFT_WING
    HudBlock.BOTTOM_LEFT_CONTROLS -> TunerTarget.OPS_CHIP
    HudBlock.FLEET_CARD -> TunerTarget.FLEET_CARD
    HudBlock.VISOR_FRAME -> TunerTarget.VISOR_DECOR
    HudBlock.PLANET_DRAWER -> TunerTarget.PLANET_DRAWER
    HudBlock.PLANET_MEDALLIONS -> TunerTarget.MEDALLIONS
    null -> null
}

// ---------- Компактные UI-элементы инспектора ----------

@Composable
private fun TunerGroupHeader(title: String) {
    BasicText(
        text = title.uppercase(),
        style = HudType.Micro.copy(fontSize = 8.sp, color = HudTokens.BorderActive.copy(alpha = 0.85f)),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.padding(top = 5.dp, bottom = 2.dp, start = 2.dp),
    )
}

/** Строка параметра: название, значение, `↺`, `−`, слайдер, `+`. */
@Composable
private fun TunerValueRow(
    label: String,
    value: String,
    onReset: () -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    fraction: Float,
    onFraction: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = label,
                style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.TextSecondary),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = value,
                style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.BorderActive),
                maxLines = 1,
                softWrap = false,
            )
            TunerButton("↺") { onReset() }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TunerButton("−") { onMinus() }
            TunerBar(
                fraction = fraction,
                onChangeFraction = onFraction,
                modifier = Modifier.weight(1f),
            )
            TunerButton("+") { onPlus() }
        }
    }
}

/** Компактная кнопка: активная — циановая, обычная — тёмное стекло. */
@Composable
private fun TunerButton(
    text: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    HudPressSurface(
        onClick = onClick,
        modifier = modifier
            .height(22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(
                if (active) HudTokens.ActiveTabBgTop else HudTokens.SlotBg,
                RoundedCornerShape(3.dp),
            )
            .border(
                1.dp,
                if (active) HudTokens.BorderActive else HudTokens.BorderDefault,
                RoundedCornerShape(3.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = HudType.Micro.copy(
                fontSize = 9.sp,
                color = if (active) HudTokens.BorderActive else HudTokens.TextPrimary,
            ),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 5.dp),
        )
    }
}

/**
 * Тонкий слайдер без `material3`: тап и перетаскивание по всей ширине.
 * Жест читает актуальные `onChangeFraction` через `rememberUpdatedState`.
 */
@Composable
private fun TunerBar(
    fraction: Float,
    onChangeFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var barWidth by remember { mutableStateOf(1) }
    val currentWidth by rememberUpdatedState(barWidth)
    val currentChange by rememberUpdatedState(onChangeFraction)
    val emit: (Float) -> Unit = { x ->
        currentChange((x / currentWidth.toFloat()).coerceIn(0f, 1f))
    }
    Box(
        modifier
            .height(18.dp)
            .onSizeChanged { barWidth = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset -> emit(offset.x) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> emit(offset.x) },
                    onHorizontalDrag = { change, _ -> emit(change.position.x) },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(HudTokens.SlotBg),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(HudTokens.BorderDefault, HudTokens.BorderActive),
                    ),
                ),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(fraction.coerceAtLeast(0.0001f)))
            Box(
                Modifier
                    .size(width = 8.dp, height = 12.dp)
                    .background(HudTokens.BorderActive, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.weight((1f - fraction).coerceAtLeast(0.0001f)))
        }
    }
}
