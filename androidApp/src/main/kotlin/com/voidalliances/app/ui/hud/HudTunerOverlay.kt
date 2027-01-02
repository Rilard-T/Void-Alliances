package com.voidalliances.app.ui.hud

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/**
 * [V61] Удобное live-меню полного контроля над HUD.
 *
 * - Плотная тёмная боковая панель `36%` ширины (`#06101B` alpha 0.95).
 * - В шапке: `⇄` (перенос панели), `🎯` (выбор блока тапом), `✋` (прямое
 *   перетаскивание), `#` (полноэкранная сетка выравнивания), `👁` (скрыть
 *   панель) и `✕` (закрыть).
 * - Сетка `#` рисуется поверх всего HUD и под панелью, симметрично от центра
 *   экрана, без безопасных отступов и без перехвата касаний.
 * - Параметры каждого блока сгруппированы в 4 секции.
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
    /** [V62e-4a] Временное скрытие панели, пока открыта игровая модалка/шторка. */
    suppressed: Boolean = false,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    var minimized by remember { mutableStateOf(false) }
    var onRight by remember { mutableStateOf(true) }
    var selectedBlock by remember { mutableStateOf<HudBlock?>(null) }
    var showGrid by remember { mutableStateOf(false) }
    LaunchedEffect(expandSignal) {
        if (expandSignal > 0) {
            expanded = true
            minimized = false
        }
    }
    LaunchedEffect(suppressed) {
        if (suppressed) picker?.highlighted = null
    }
    // Закрытый инспектор не оставляет ни рамку выделения, ни режимы 🎯/✋.
    LaunchedEffect(expanded) {
        if (!expanded) {
            picker?.highlighted = null
            picker?.changePickMode(false)
            picker?.changeDragMode(false)
        }
    }
    if (!expanded || suppressed) return

    var resetAllArmed by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var originInRoot by remember { mutableStateOf(Offset.Zero) }
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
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
    LaunchedEffect(selectedBlock, expanded, minimized, suppressed) {
        picker?.highlighted = if (expanded && !minimized && !suppressed) targetForBlock(selectedBlock) else null
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { originInRoot = it.positionInRoot() },
    ) {
        if (minimized) {
            // [V62e-7b] Компактный чип в безопасной зоне сверху слева под профилем:
            // никогда не перекрывает ФЛОТ, ОПЕРАЦИИ, док и панель БАЗЫ.
            TunerButton(
                text = "TUNER",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    // [V62e-8] Сдвинут до 22.dp, чтобы на БАЗЕ не касаться вертикальной кромки визора.
                    .padding(start = 22.dp, top = 108.dp),
            ) { minimized = false }
            return@BoxWithConstraints
        }

        // ---------- Сетка `#`: поверх HUD, под панелью, без перехвата касаний ----------
        if (showGrid) {
            TunerGrid(modifier = Modifier.fillMaxSize())
        }

        // Полноэкранный перехват тапа/драга (под панелью).
        picker?.let { state ->
            TunerPickCatcher(picker = state, modifier = Modifier.fillMaxSize())
        }

        // ---------- Бейдж живых координат выбранного блока ----------
        val blockForBadge = selectedBlock
        if (blockForBadge != null) {
            val target = targetForBlock(blockForBadge)
            val rect = picker?.boundsOf(target)
            val tune = config.element(blockForBadge)
            val badgeX: Int
            val badgeY: Int
            if (rect != null) {
                val localX = rect.left - originInRoot.x
                val localY = rect.top - originInRoot.y
                val bw = with(density) { 96.dp.toPx() }
                val bh = with(density) { 18.dp.toPx() }
                badgeX = localX.coerceIn(0f, (with(density) { maxWidth.toPx() } - bw).coerceAtLeast(0f)).roundToInt()
                badgeY = (localY - bh - with(density) { 2.dp.toPx() })
                    .coerceAtLeast(with(density) { 2.dp.toPx() }).roundToInt()
            } else {
                badgeX = with(density) { 8.dp.toPx() }.roundToInt()
                badgeY = with(density) { 8.dp.toPx() }.roundToInt()
            }
            Box(
                Modifier
                    .offset { IntOffset(badgeX, badgeY) }
                    .background(Color(0xFF06101B).copy(alpha = 0.92f), RoundedCornerShape(3.dp))
                    .border(1.dp, Color(0xFFFFC857).copy(alpha = 0.85f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                BasicText(
                    text = "X: ${signedInt(tune.offsetX)}  Y: ${signedInt(tune.offsetY)}",
                    style = HudType.Micro.copy(fontSize = 9.sp, color = Color(0xFFFFC857)),
                    maxLines = 1,
                    softWrap = false,
                )
            }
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
                .background(Color(0xFF06101B).copy(alpha = 0.95f), shape)
                .border(1.dp, HudTokens.BorderDefault.copy(alpha = 0.65f), shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(PaddingValues(horizontal = 7.dp, vertical = 5.dp)),
        ) {
            // ---------- Шапка: ⇄ / 🎯 / ✋ / # / 👁 / ✕ ----------
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TunerButton("⇄") { onRight = !onRight }
                if (picker != null) {
                    TunerButton(
                        text = "🎯",
                        active = picker.pickMode,
                    ) { picker.changePickMode(!picker.pickMode) }
                    TunerButton(
                        text = "✋",
                        active = picker.dragMode,
                    ) { picker.changeDragMode(!picker.dragMode) }
                }
                TunerButton(
                    text = "#",
                    active = showGrid,
                ) { showGrid = !showGrid }
                BasicText(
                    text = when {
                        picker?.pickMode == true -> "ТАП ПО БЛОКУ"
                        picker?.dragMode == true -> "ТЯНИ БЛОК"
                        else -> "ИНСПЕКТОР"
                    },
                    style = HudType.Micro.copy(
                        fontSize = 9.sp,
                        color = if (picker?.pickMode == true || picker?.dragMode == true) {
                            HudTokens.BorderActive
                        } else HudTokens.TextSecondary,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f).padding(start = 3.dp),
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
                HudBlock.entries.filter { it !in DOCK_CHIP_BLOCKS }.forEach { block ->
                    TunerButton(
                        text = block.title,
                        active = selectedBlock == block,
                    ) {
                        selectedBlock = block
                        if (picker != null) picker.clearTarget()
                    }
                }
            }
            // Три части дока — отдельной нескроллируемой строкой, всегда целиком на виду.
            Spacer(Modifier.height(3.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "ДОК",
                    style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.TextSecondary),
                    maxLines = 1,
                    softWrap = false,
                )
                DOCK_CHIP_BLOCKS.forEach { block ->
                    TunerButton(
                        text = when (block) {
                            HudBlock.DOCK_LEFT_WING -> "Крыло 1"
                            HudBlock.DOCK_RIGHT_WING -> "Крыло 2"
                            else -> "Круг"
                        },
                        active = selectedBlock == block,
                    ) {
                        selectedBlock = block
                        if (picker != null) picker.clearTarget()
                    }
                }
            }
            if (showGrid) {
                Spacer(Modifier.height(3.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TunerButton(
                        text = "Привязка",
                        active = picker?.snapEnabled == true,
                    ) { picker?.snapEnabled = !(picker?.snapEnabled ?: false) }
                    BasicText(
                        text = "шаг сетки 4 dp при ✋",
                        style = HudType.Micro.copy(fontSize = 8.sp, color = HudTokens.TextSecondary),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1f).padding(start = 2.dp),
                    )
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
                        text = "Выберите блок выше или нажмите 🎯 и коснитесь элемента HUD. В режиме ✋ тяните любой блок пальцем.",
                        style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.TextSecondary),
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                    )
                } else {
                    val tune = config.element(block)
                    val visible = visibleParams(block)
                    val defaults = HudTunerConfig.defaultElement(block)
                    val currentConfig by rememberUpdatedState(config)
                    val currentChange by rememberUpdatedState(onChange)

                    fun update(next: HudElementTune) {
                        currentChange(currentConfig.withElement(block, next))
                    }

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
                                // [V62e-7b/V63e] Безопасные пределы ширины/высоты/зазора для кнопок верха.
                                val range = param.rangeFor(block)
                                val value = tune.get(param).coerceIn(range.min, range.max)
                                val currentTune by rememberUpdatedState(tune)
                                TunerValueRow(
                                    label = param.label,
                                    value = param.format(value),
                                    onReset = {
                                        update(currentTune.set(param, defaults.get(param).coerceIn(range.min, range.max)))
                                    },
                                    onMinus = {
                                        applyScalar(currentTune.get(param).coerceIn(range.min, range.max) - range.stepButton, range.min, range.max, range.step) { v ->
                                            update(currentTune.set(param, v.coerceIn(range.min, range.max)))
                                        }
                                    },
                                    onPlus = {
                                        applyScalar(currentTune.get(param).coerceIn(range.min, range.max) + range.stepButton, range.min, range.max, range.step) { v ->
                                            update(currentTune.set(param, v.coerceIn(range.min, range.max)))
                                        }
                                    },
                                    fraction = ((value - range.min) / (range.max - range.min)).coerceIn(0f, 1f),
                                    onFraction = { f ->
                                        applyScalar(range.min + (range.max - range.min) * f, range.min, range.max, range.step) { v ->
                                            update(currentTune.set(param, v.coerceIn(range.min, range.max)))
                                        }
                                    },
                                )
                            }
                        }
                    }

                    val positionParams = listOf(
                        HudParamId.OFFSET_X, HudParamId.OFFSET_Y,
                        HudParamId.WIDTH, HudParamId.HEIGHT, HudParamId.SCALE,
                    ).filter { it in visible }
                    val backgroundParams = listOf(
                        HudParamId.USE_ASSET,
                        HudParamId.BG_SCALE_X, HudParamId.BG_SCALE_Y,
                        HudParamId.BG_ALPHA, HudParamId.BORDER_ALPHA,
                        HudParamId.GLOW_ALPHA, HudParamId.ALPHA,
                    ).filter { it in visible }
                    val iconParams = listOf(
                        HudParamId.ICON_OFFSET_X, HudParamId.ICON_OFFSET_Y,
                        HudParamId.ICON_SCALE,
                    ).filter { it in visible }
                    val textParams = listOf(
                        HudParamId.TEXT_OFFSET_X, HudParamId.TEXT_OFFSET_Y,
                        HudParamId.TEXT_SCALE,
                        HudParamId.CONTENT_OFFSET_X, HudParamId.CONTENT_OFFSET_Y,
                        HudParamId.PADDING_H, HudParamId.PADDING_V,
                        HudParamId.GAP,
                    ).filter { it in visible }

                    if (positionParams.isNotEmpty()) {
                        TunerGroupHeader("1. Блок (позиция и габариты)")
                        renderList(positionParams)
                    }
                    if (backgroundParams.isNotEmpty()) {
                        TunerGroupHeader("2. Подложка / PNG")
                        renderList(backgroundParams)
                    }
                    if (iconParams.isNotEmpty()) {
                        TunerGroupHeader("3. Иконки внутри")
                        renderList(iconParams)
                    }
                    if (textParams.isNotEmpty()) {
                        TunerGroupHeader("4. Текст и отступы")
                        renderList(textParams)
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

// ---------- Полноэкранная сетка выравнивания `#` ----------

/**
 * [V61] Чёткая симметричная сетка от центра экрана: мелкая `20 dp`, крупная
 * `80 dp`, золотые центральные оси с засечками и линейка по верхнему и левому
 * краю. Рисуется в полный размер экрана без каких-либо отступов и не
 * перехватывает касания.
 */
@Composable
private fun TunerGrid(modifier: Modifier = Modifier) {
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
            color = android.graphics.Color.argb(235, 255, 200, 87)
        }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val cx = w / 2f
        val cy = h / 2f
        val minorStep = 20.dp.toPx()
        val majorEvery = 4
        val majorStep = minorStep * majorEvery
        val cyan = Color(0xFF7CEEFF)
        val minorColor = cyan.copy(alpha = 0.28f)
        val majorColor = cyan.copy(alpha = 0.58f)
        val darkUnder = Color(0xFF020A12).copy(alpha = 0.25f)
        val majorStroke = 1.2.dp.toPx()
        val gold = Color(0xFFFFC857).copy(alpha = 0.88f)
        val goldStroke = 1.5.dp.toPx()

        val maxIndex = (maxOf(cx, w - cx, cy, h - cy) / minorStep).toInt() + 1
        for (i in 1..maxIndex) {
            val d = i * minorStep
            val major = i % majorEvery == 0
            val color = if (major) majorColor else minorColor
            val stroke = if (major) majorStroke else 1f
            val xs = listOf(cx - d, cx + d)
            val ys = listOf(cy - d, cy + d)
            for (x in xs) {
                if (x >= 0f && x <= w) {
                    if (major) drawLine(darkUnder, Offset(x, 0f), Offset(x, h), stroke + 2f)
                    drawLine(color, Offset(x, 0f), Offset(x, h), stroke)
                }
            }
            for (y in ys) {
                if (y >= 0f && y <= h) {
                    if (major) drawLine(darkUnder, Offset(0f, y), Offset(w, y), stroke + 2f)
                    drawLine(color, Offset(0f, y), Offset(w, y), stroke)
                }
            }
        }

        // Готовим золотые оси и засечки.
        // Вертикальная ось X = 50%.
        drawLine(gold, Offset(cx, 0f), Offset(cx, h), goldStroke)
        // Горизонтальная ось Y = 50%.
        drawLine(gold, Offset(0f, cy), Offset(w, cy), goldStroke)
        val tickMinor = 4.dp.toPx()
        val tickMajor = 8.dp.toPx()
        for (i in 1..maxIndex) {
            val d = i * minorStep
            val len = if (i % majorEvery == 0) tickMajor else tickMinor
            for (y in listOf(cy - d, cy + d)) {
                if (y >= 0f && y <= h) {
                    drawLine(gold, Offset(cx - len, y), Offset(cx + len, y), 1.2.dp.toPx())
                }
            }
            for (x in listOf(cx - d, cx + d)) {
                if (x >= 0f && x <= w) {
                    drawLine(gold, Offset(x, cy - len), Offset(x, cy + len), 1.2.dp.toPx())
                }
            }
        }

        // Линейка по верхнему и левому краю: смещения от центра 0, 80, 160...
        val rulerBg = Color(0xFF06101B).copy(alpha = 0.62f)
        val rulerH = 13.dp.toPx()
        val labelSize = 9.sp.toPx()
        labelPaint.textSize = labelSize
        val canvas = drawContext.canvas.nativeCanvas
        val baselineTop = rulerH * 0.78f
        val maxK = ((maxOf(cx, w - cx)) / majorStep).toInt() + 1
        for (k in -maxK..maxK) {
            val x = cx + k * majorStep
            if (x < 0f || x > w) continue
            val label = (kotlin.math.abs(k) * 80).toString()
            val boxW = 24.dp.toPx()
            drawRect(rulerBg, Offset((x - boxW / 2f).coerceIn(0f, (w - boxW).coerceAtLeast(0f)), 0f), Size(boxW, rulerH))
            drawLine(gold.copy(alpha = 0.55f), Offset(x, rulerH - 3.dp.toPx()), Offset(x, rulerH), 1f)
            canvas.drawText(label, x, baselineTop, labelPaint)
        }
        val maxKy = ((maxOf(cy, h - cy)) / majorStep).toInt() + 1
        for (k in -maxKy..maxKy) {
            val y = cy + k * majorStep
            if (y < rulerH || y > h) continue
            val label = (kotlin.math.abs(k) * 80).toString()
            val boxW = 20.dp.toPx()
            val boxH = 12.dp.toPx()
            drawRect(
                rulerBg,
                Offset(0f, (y - boxH / 2f).coerceIn(rulerH, (h - boxH).coerceAtLeast(rulerH))),
                Size(boxW, boxH),
            )
            canvas.drawText(label, boxW / 2f, y + labelSize * 0.34f, labelPaint)
        }
    }
}

// ---------- Служебные модели инспектора ----------

private enum class HudParamKind { DP_SIGNED, DP_80, DP_60, DP_PAD, DP_POS, SCALE, BG_SCALE, ALPHA, GAP, TOGGLE }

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
    ICON_SCALE("Размер иконки", HudParamKind.SCALE),
    TEXT_SCALE("Размер шрифта", HudParamKind.SCALE),
    GAP("Зазор", HudParamKind.GAP),
    USE_ASSET("Ассет", HudParamKind.TOGGLE),
    BG_SCALE_X("Подложка X", HudParamKind.BG_SCALE),
    BG_SCALE_Y("Подложка Y", HudParamKind.BG_SCALE),
    ICON_OFFSET_X("Иконка X", HudParamKind.DP_60),
    ICON_OFFSET_Y("Иконка Y", HudParamKind.DP_60),
    TEXT_OFFSET_X("Текст X", HudParamKind.DP_60),
    TEXT_OFFSET_Y("Текст Y", HudParamKind.DP_60),
    CONTENT_OFFSET_X("Контент X", HudParamKind.DP_80),
    CONTENT_OFFSET_Y("Контент Y", HudParamKind.DP_80),
    PADDING_H("Отступ гор.", HudParamKind.DP_PAD),
    PADDING_V("Отступ верт.", HudParamKind.DP_PAD),
    ;

    val range: HudParamRange
        get() = when (kind) {
            HudParamKind.DP_SIGNED -> HudParamRange(-250f, 250f, 1f, 1f)
            HudParamKind.DP_80 -> HudParamRange(-80f, 80f, 1f, 1f)
            HudParamKind.DP_60 -> HudParamRange(-60f, 60f, 1f, 1f)
            HudParamKind.DP_PAD -> HudParamRange(-24f, 48f, 1f, 1f)
            HudParamKind.DP_POS -> when (this) {
                WIDTH -> HudParamRange(0f, 600f, 1f, 1f)
                HEIGHT -> HudParamRange(0f, 320f, 1f, 1f)
                else -> HudParamRange(0f, 600f, 1f, 1f)
            }
            HudParamKind.SCALE -> when (this) {
                ICON_SCALE, TEXT_SCALE -> HudParamRange(0.50f, 2.00f, 0.02f, 0.02f)
                else -> HudParamRange(0.40f, 2.00f, 0.02f, 0.02f)
            }
            HudParamKind.BG_SCALE -> HudParamRange(0.50f, 2.00f, 0.02f, 0.02f)
            HudParamKind.ALPHA -> HudParamRange(0f, 1f, 0.02f, 0.02f)
            HudParamKind.GAP -> HudParamRange(-10f, 40f, 1f, 1f)
            HudParamKind.TOGGLE -> HudParamRange(0f, 1f, 1f, 1f)
        }

    fun format(value: Float): String = when (kind) {
        HudParamKind.DP_SIGNED, HudParamKind.DP_80, HudParamKind.DP_60, HudParamKind.DP_PAD -> {
            val i = value.roundToInt()
            if (i >= 0) String.format(Locale.US, "+%d dp", i) else String.format(Locale.US, "%d dp", i)
        }
        HudParamKind.DP_POS -> {
            if (value <= 0.001f) "авто" else String.format(Locale.US, "%d dp", value.roundToInt())
        }
        HudParamKind.SCALE, HudParamKind.BG_SCALE -> String.format(Locale.US, "%.2fx", value)
        HudParamKind.ALPHA -> String.format(Locale.US, "%.2f", value)
        HudParamKind.GAP -> {
            val i = value.roundToInt()
            if (i > 0) String.format(Locale.US, "+%d dp", i) else String.format(Locale.US, "%d dp", i)
        }
        HudParamKind.TOGGLE -> if (value >= 0.5f) "PNG" else "Стекло"
    }
}

private fun formatScale(value: Float): String = String.format(Locale.US, "%.2fx", value)
private fun signedInt(value: Float): String {
    val i = value.roundToInt()
    return if (i >= 0) "+$i" else "$i"
}

/** Блоки дока: выводятся отдельной строкой чипов с короткими названиями. */
private val DOCK_CHIP_BLOCKS = listOf(HudBlock.DOCK_LEFT_WING, HudBlock.DOCK_RIGHT_WING, HudBlock.DOCK_ORB)

/** Параметры, которые реально работают в выбранном блоке. */
private fun HudParamId.rangeFor(block: HudBlock): HudParamRange {
    // [V62e-7b] Одна ячейка верхних кнопок: 32..56 dp вместо 0..600 dp.
    if (block == HudBlock.TOP_RIGHT_BUTTONS && (this == HudParamId.WIDTH || this == HudParamId.HEIGHT)) {
        return HudParamRange(32f, 56f, 1f, 1f)
    }
    // [V62e-8] Безопасный зазор верхних кнопок: без наезда и выезда за край экрана.
    if (block == HudBlock.TOP_RIGHT_BUTTONS && this == HudParamId.GAP) {
        return HudParamRange(2f, 12f, 1f, 1f)
    }
    // Отступ боковых крыльев визора от края экрана: только внутрь 0..48 dp.
    if (block == HudBlock.VISOR_FRAME && this == HudParamId.PADDING_H) {
        return HudParamRange(0f, 48f, 1f, 1f)
    }
    // [V71a] Безопасный диапазон «Иконка Y» для крыльев дока: -16..+16 dp, чтобы иконка не уходила за clip.
    if ((block == HudBlock.DOCK_LEFT_WING || block == HudBlock.DOCK_RIGHT_WING) &&
        this == HudParamId.ICON_OFFSET_Y
    ) {
        return HudParamRange(-16f, 16f, 1f, 1f)
    }
    return range
}

private fun visibleParams(block: HudBlock): Set<HudParamId> {
    val hidden = when (block) {
        // [V62e-8] У верхних кнопок нет PNG-подложки и неработающих текстовых/контентных сдвигов.
        HudBlock.TOP_RIGHT_BUTTONS -> setOf(
            HudParamId.USE_ASSET,
            HudParamId.BG_SCALE_X,
            HudParamId.BG_SCALE_Y,
            HudParamId.TEXT_OFFSET_X,
            HudParamId.TEXT_OFFSET_Y,
            HudParamId.TEXT_SCALE,
            HudParamId.CONTENT_OFFSET_X,
            HudParamId.CONTENT_OFFSET_Y,
        )
        // [V62e-7b] Боковые крылья визора: высота, отступ от края, свечение.
        HudBlock.VISOR_FRAME -> setOf(
            HudParamId.WIDTH,
            HudParamId.PADDING_V,
            HudParamId.GAP,
            HudParamId.TEXT_SCALE,
            HudParamId.ICON_SCALE,
            HudParamId.ICON_OFFSET_X,
            HudParamId.ICON_OFFSET_Y,
            HudParamId.TEXT_OFFSET_X,
            HudParamId.TEXT_OFFSET_Y,
            HudParamId.CONTENT_OFFSET_X,
            HudParamId.CONTENT_OFFSET_Y,
        )
        // [V62e-4a] У крыльев дока убраны мёртвые «Подложка X/Y», «Обводка»,
        // «Свечение» и неиспользуемая высота; у круга — неиспользуемые поля.
        HudBlock.DOCK_LEFT_WING, HudBlock.DOCK_RIGHT_WING -> setOf(
            HudParamId.HEIGHT,
            HudParamId.BORDER_ALPHA,
            HudParamId.GLOW_ALPHA,
            HudParamId.BG_SCALE_X,
            HudParamId.BG_SCALE_Y,
        )
        HudBlock.DOCK_ORB -> setOf(
            HudParamId.HEIGHT,
            HudParamId.BORDER_ALPHA,
            HudParamId.BG_SCALE_X,
            HudParamId.BG_SCALE_Y,
            HudParamId.PADDING_H,
            HudParamId.PADDING_V,
        )
        else -> emptySet()
    }
    return HudParamId.entries.toSet() - hidden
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
    HudParamId.BG_SCALE_X -> bgScaleX
    HudParamId.BG_SCALE_Y -> bgScaleY
    HudParamId.ICON_OFFSET_X -> iconOffsetX
    HudParamId.ICON_OFFSET_Y -> iconOffsetY
    HudParamId.TEXT_OFFSET_X -> textOffsetX
    HudParamId.TEXT_OFFSET_Y -> textOffsetY
    HudParamId.CONTENT_OFFSET_X -> contentOffsetX
    HudParamId.CONTENT_OFFSET_Y -> contentOffsetY
    HudParamId.PADDING_H -> paddingH
    HudParamId.PADDING_V -> paddingV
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
    HudParamId.BG_SCALE_X -> copy(bgScaleX = value.coerceIn(0.50f, 2.00f))
    HudParamId.BG_SCALE_Y -> copy(bgScaleY = value.coerceIn(0.50f, 2.00f))
    HudParamId.ICON_OFFSET_X -> copy(iconOffsetX = value.coerceIn(-60f, 60f))
    HudParamId.ICON_OFFSET_Y -> copy(iconOffsetY = value.coerceIn(-60f, 60f))
    HudParamId.TEXT_OFFSET_X -> copy(textOffsetX = value.coerceIn(-60f, 60f))
    HudParamId.TEXT_OFFSET_Y -> copy(textOffsetY = value.coerceIn(-60f, 60f))
    HudParamId.CONTENT_OFFSET_X -> copy(contentOffsetX = value.coerceIn(-80f, 80f))
    HudParamId.CONTENT_OFFSET_Y -> copy(contentOffsetY = value.coerceIn(-80f, 80f))
    HudParamId.PADDING_H -> copy(paddingH = value.coerceIn(-24f, 48f))
    HudParamId.PADDING_V -> copy(paddingV = value.coerceIn(-24f, 48f))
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
    TunerTarget.DOCK_LEFT_WING -> HudBlock.DOCK_LEFT_WING
    TunerTarget.DOCK_RIGHT_WING -> HudBlock.DOCK_RIGHT_WING
    TunerTarget.OPS_CHIP -> HudBlock.BOTTOM_LEFT_CONTROLS
    TunerTarget.FLEET_CARD -> HudBlock.FLEET_CARD
    TunerTarget.VISOR_DECOR -> HudBlock.VISOR_FRAME
    TunerTarget.PLANET_DRAWER -> HudBlock.PLANET_DRAWER
    TunerTarget.MEDALLIONS -> HudBlock.PLANET_MEDALLIONS
    TunerTarget.PROLOGUE_CHIP -> HudBlock.PROLOGUE_CHIP
    TunerTarget.PROTECTORATE_CHIP -> HudBlock.PROTECTORATE_CHIP
    TunerTarget.WARP_BEACON_CHIP -> HudBlock.WARP_BEACON_CHIP
    else -> null
}

private fun targetForBlock(block: HudBlock?): TunerTarget? = when (block) {
    HudBlock.RESOURCES_BAR -> TunerTarget.RESOURCES
    HudBlock.PROFILE_BLOCK -> TunerTarget.PROFILE
    HudBlock.TOP_RIGHT_BUTTONS -> TunerTarget.TOP_BUTTONS
    HudBlock.DOCK_ORB -> TunerTarget.DOCK_ORB
    HudBlock.DOCK_LEFT_WING -> TunerTarget.DOCK_LEFT_WING
    HudBlock.DOCK_RIGHT_WING -> TunerTarget.DOCK_RIGHT_WING
    HudBlock.BOTTOM_LEFT_CONTROLS -> TunerTarget.OPS_CHIP
    HudBlock.FLEET_CARD -> TunerTarget.FLEET_CARD
    HudBlock.VISOR_FRAME -> TunerTarget.VISOR_DECOR
    HudBlock.PLANET_DRAWER -> TunerTarget.PLANET_DRAWER
    HudBlock.PLANET_MEDALLIONS -> TunerTarget.MEDALLIONS
    HudBlock.PROLOGUE_CHIP -> TunerTarget.PROLOGUE_CHIP
    HudBlock.PROTECTORATE_CHIP -> TunerTarget.PROTECTORATE_CHIP
    HudBlock.WARP_BEACON_CHIP -> TunerTarget.WARP_BEACON_CHIP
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
            modifier = Modifier.padding(horizontal = 4.dp),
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
