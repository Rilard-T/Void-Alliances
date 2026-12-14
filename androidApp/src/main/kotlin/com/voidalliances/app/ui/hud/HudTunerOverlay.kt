package com.voidalliances.app.ui.hud

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * [V44] Универсальный Live-тюнер HUD и 3D.
 *
 * Включается переключателем `HUD & 3D TUNER` в `DEV MENU`. Когда включён,
 * в свободном углу висит чип `TUNER` (один тап — развернуть/свернуть панель).
 * Развёрнутая панель шириной `312 dp`, полупрозрачная (`alpha = 0.84f`),
 * с кнопкой `◄ / ►` для переноса на другой край экрана.
 *
 * Каждое изменение уходит в [onChange] сразу, поэтому ползунок правит HUD и
 * 3D-сцену в реальном времени, без перезапуска экрана.
 *
 * [V44d] Список параметров — `LazyColumn` с ключом по `key` параметра, а все
 * обработчики читают самый свежий `config` через `rememberUpdatedState`.
 * Раньше жесты держали первый снимок конфига: бегунок ехал, значение не
 * менялось, и ползунки «залипали» при переключении вкладок.
 *
 * [V44e] Кнопка `🎯 ВЫБОР` включает режим инспектора: тап по элементу HUD
 * открывает панель только с его параметрами (см. [TunerTarget]).
 */
@Composable
fun HudTunerOverlay(
    config: HudTunerConfig,
    onChange: (HudTunerConfig) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    /** [V44b] Растёт при включении тюнера: панель разворачивается сама. */
    expandSignal: Int = 0,
    /** [V44e] Состояние режима `🎯 ВЫБОР`; `null` — режим недоступен. */
    picker: TunerPickerState? = null,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    LaunchedEffect(expandSignal) {
        if (expandSignal > 0) expanded = true
    }
    var onRight by remember { mutableStateOf(true) }
    var tabIndex by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val tabs = HudTunerTab.entries
    val listState = rememberLazyListState()
    val picked = picker?.target
    var showGrid by remember { mutableStateOf(false) }
    var cleanPreview by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(status) {
        if (status != null) {
            delay(2000)
            status = null
        }
    }
    // Новая вкладка или новая цель начинается с первого параметра.
    LaunchedEffect(tabIndex, picked) { listState.scrollToItem(0) }

    CompositionLocalProvider(LocalTunerCleanPreview provides cleanPreview) {
    if (cleanPreview) {
        Box(modifier.fillMaxWidth().fillMaxHeight()) {
            HudPressSurface(
                onClick = { cleanPreview = false },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .background(HudTokens.PanelBgBottom.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                    .border(1.dp, HudTokens.BorderActive.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "👁",
                    style = HudType.Micro.copy(fontSize = 11.sp, color = HudTokens.BorderActive.copy(alpha = 0.35f)),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        return@CompositionLocalProvider
    }

    Box(modifier.fillMaxWidth().fillMaxHeight()) {
        if (showGrid) {
            val density = LocalDensity.current
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val step = with(density) { 32.dp.toPx() }
                val gridColor = HudTokens.BorderDefault.copy(alpha = 0.14f)
                var x = 0f
                while (x <= w) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), 1f)
                    x += step
                }
                var y = 0f
                while (y <= h) {
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), 1f)
                    y += step
                }
                val accent = HudTokens.BorderActive.copy(alpha = 0.45f)
                drawLine(accent, Offset(w / 2f, 0f), Offset(w / 2f, h), 1.5f)
                drawLine(accent, Offset(0f, h / 2f), Offset(w, h / 2f), 1.5f)
                val left = with(density) { config.safeLeftDp.dp.toPx() }
                val right = with(density) { config.safeRightDp.dp.toPx() }
                val top = with(density) { 12.dp.toPx() }
                val bottom = with(density) { 12.dp.toPx() }
                val rectLeft = left
                val rectTop = top
                val rectWidth = (w - left - right).coerceAtLeast(0f)
                val rectHeight = (h - top - bottom).coerceAtLeast(0f)
                drawRoundRect(
                    color = HudTokens.BorderActive.copy(alpha = 0.25f),
                    topLeft = Offset(rectLeft, rectTop),
                    size = androidx.compose.ui.geometry.Size(rectWidth, rectHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(with(density) { 20.dp.toPx() }),
                    style = Stroke(
                        width = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                    ),
                )
            }
        }
        // [V44e] Полноэкранный слой выбора: лежит над HUD и под панелью, поэтому
        // в режиме выбора ни один тап не уходит в игровую логику.
        picker?.let { state ->
            TunerPickCatcher(picker = state, modifier = Modifier.fillMaxSize())
        }

        if (!expanded) {
            // Чип `TUNER` и чип `🎯`: маленькие, полупрозрачные, в свободном углу.
            Row(
                modifier = Modifier
                    .align(if (onRight) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(start = 8.dp, end = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (picker != null) {
                    HudPressSurface(
                        onClick = { picker.changePickMode(!picker.pickMode) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (picker.pickMode) {
                                    HudTokens.BorderActive.copy(alpha = 0.25f)
                                } else {
                                    HudTokens.PanelBgBottom.copy(alpha = 0.84f)
                                },
                                RoundedCornerShape(4.dp),
                            )
                            .border(
                                1.dp,
                                HudTokens.BorderActive.copy(alpha = 0.7f),
                                RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = "🎯",
                            style = HudType.Micro.copy(fontSize = 11.sp, color = HudTokens.BorderActive),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    HudPressSurface(
                        onClick = { picker.changeDragMode(!picker.dragMode) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (picker.dragMode) {
                                    HudTokens.BorderActive.copy(alpha = 0.25f)
                                } else {
                                    HudTokens.PanelBgBottom.copy(alpha = 0.84f)
                                },
                                RoundedCornerShape(4.dp),
                            )
                            .border(
                                1.dp,
                                HudTokens.BorderActive.copy(alpha = 0.7f),
                                RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = "✋",
                            style = HudType.Micro.copy(fontSize = 11.sp, color = HudTokens.BorderActive),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                HudPressSurface(
                    onClick = { showGrid = !showGrid },
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (showGrid) HudTokens.BorderActive.copy(alpha = 0.25f)
                            else HudTokens.PanelBgBottom.copy(alpha = 0.84f),
                            RoundedCornerShape(4.dp),
                        )
                        .border(1.dp, HudTokens.BorderActive.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = "#",
                        style = HudType.Micro.copy(fontSize = 11.sp, color = HudTokens.BorderActive),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                HudPressSurface(
                    onClick = { cleanPreview = true },
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(HudTokens.PanelBgBottom.copy(alpha = 0.84f), RoundedCornerShape(4.dp))
                        .border(1.dp, HudTokens.BorderActive.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = "👁",
                        style = HudType.Micro.copy(fontSize = 11.sp, color = HudTokens.BorderActive),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                HudPressSurface(
                    onClick = { expanded = true },
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            HudTokens.PanelBgBottom.copy(alpha = 0.84f),
                            RoundedCornerShape(4.dp),
                        )
                        .border(
                            1.dp,
                            HudTokens.BorderActive.copy(alpha = 0.7f),
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = "TUNER",
                        style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.BorderActive),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            return@Box
        }

        val shape = RoundedCornerShape(6.dp)
        Column(
            modifier = Modifier
                .align(if (onRight) Alignment.TopEnd else Alignment.TopStart)
                .padding(top = 56.dp)
                .padding(
                    start = if (onRight) 0.dp else 8.dp,
                    end = if (onRight) 8.dp else 0.dp,
                )
                .width(312.dp)
                .heightIn(max = 420.dp)
                .clip(shape)
                .background(HudTokens.PanelBgBottom.copy(alpha = 0.84f), shape)
                .border(1.dp, HudTokens.BorderActive.copy(alpha = 0.55f), shape)
                .padding(PaddingValues(horizontal = 8.dp, vertical = 6.dp)),
        ) {
            // Шапка: перенос панели, выбор элемента, сброс, сворачивание.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TunerButton(if (onRight) "◄" else "►") { onRight = !onRight }
                if (picker != null) {
                    TunerButton(
                        text = "🎯 ВЫБОР",
                        modifier = Modifier.weight(1f),
                        active = picker.pickMode,
                        onClick = { picker.changePickMode(!picker.pickMode) },
                    )
                    TunerButton(
                        text = "✋ ДВИГАТЬ",
                        modifier = Modifier.weight(1f),
                        active = picker.dragMode,
                        onClick = { picker.changeDragMode(!picker.dragMode) },
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                TunerButton(if (showGrid) "# СЕТКА" else "# СЕТКА", active = showGrid) { showGrid = !showGrid }
                TunerButton("👁") { cleanPreview = true }
                TunerButton("СБРОС") { onReset() }
                TunerButton("✕") { expanded = false }
            }
            Spacer(Modifier.height(3.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val clipboardManager = LocalClipboardManager.current
                TunerButton("КОПИРОВАТЬ JSON", modifier = Modifier.weight(1f)) {
                    copyToClipboard(context, HudTunerConfig.toJson(config))
                }
                TunerButton("ВСТАВИТЬ JSON", modifier = Modifier.weight(1f)) {
                    val text = clipboardManager.getText()?.text.orEmpty()
                    runCatching {
                        val imported = HudTunerConfig.fromJson(text, config)
                        onChange(imported)
                        status = "JSON применён"
                    }.onFailure {
                        status = "Ошибка JSON"
                    }
                }
                if (picked != null && picker != null) {
                    TunerButton("↺ СБРОСИТЬ БЛОК") {
                        val def = HudTunerConfig.DEFAULT
                        var cfg = config
                        picked.params().forEach { p -> cfg = p.set(cfg, p.get(def)) }
                        onChange(cfg)
                    }
                    TunerButton("ВСЕ ВКЛАДКИ") { picker.clearTarget() }
                }
            }
            Spacer(Modifier.height(4.dp))
            val title = picked?.title ?: "HUD & 3D TUNER · ${tabs[tabIndex].title}"
            BasicText(
                text = if (picker?.pickMode == true) "🎯 НАЖМИТЕ НА ЭЛЕМЕНТ" else title,
                style = HudType.Micro.copy(
                    fontSize = 9.sp,
                    color = if (picked != null) HudTokens.BorderActive else HudTokens.TextSecondary,
                ),
                maxLines = 1,
                softWrap = false,
            )
            status?.let {
                BasicText(
                    text = it,
                    style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.BorderActive),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(4.dp))
            if (picked == null) {
                // Вкладки: две строки по четыре, крупные для пальца.
                tabs.chunked(4).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        row.forEach { tab ->
                            val selected = tabs[tabIndex] == tab
                            TunerButton(
                                text = tab.title,
                                modifier = Modifier.weight(1f),
                                active = selected,
                                onClick = { tabIndex = tabs.indexOf(tab) },
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                }
            }
            // [V44d] Ключ строки — `key` параметра: при смене вкладки Compose
            // создаёт новые строки, а не переиспользует чужие замыкания.
            val params = picked?.params() ?: HudTunerSpec.paramsFor(tabs[tabIndex])
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            ) {
                items(items = params, key = { it.key }) { param ->
                    TunerSliderRow(
                        param = param,
                        config = config,
                        onChange = onChange,
                    )
                }
            }
        }
    }
    }
}

/** Компактная кнопка панели: активная — циановая, обычная — тёмное стекло. */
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
            .height(24.dp)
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
            modifier = Modifier.padding(horizontal = 3.dp),
        )
    }
}

/** Строка параметра: название, значение, слайдер и шаг `-` / `+`. */
@Composable
private fun TunerSliderRow(
    param: HudTunerParam,
    config: HudTunerConfig,
    onChange: (HudTunerConfig) -> Unit,
) {
    val value = param.get(config)
    // [V44d] Применение всегда считается от самого свежего конфига.
    val currentConfig by rememberUpdatedState(config)
    val currentChange by rememberUpdatedState(onChange)
    val apply: (Float) -> Unit = { raw ->
        val coerced = raw.coerceIn(param.min, param.max)
        val rounded = if (param.toggle) {
            if (coerced >= 0.5f) 1f else 0f
        } else {
            Math.round((coerced - param.min) / param.step) * param.step + param.min
        }.coerceIn(param.min, param.max)
        currentChange(param.set(currentConfig, rounded))
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = param.label,
                style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.TextSecondary),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = String.format(Locale.US, if (param.step < 0.1f) "%.2f" else "%.1f", value),
                style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.BorderActive),
                maxLines = 1,
                softWrap = false,
            )
            TunerButton("-") { apply(param.get(currentConfig) - param.step) }
            TunerButton("+") { apply(param.get(currentConfig) + param.step) }
        }
        if (!param.toggle) {
            TunerBar(
                fraction = ((value - param.min) / (param.max - param.min)).coerceIn(0f, 1f),
                onChangeFraction = { f -> apply(param.min + (param.max - param.min) * f) },
            )
        }
    }
}

/**
 * Тонкий слайдер без `material3`: тап и перетаскивание по всей ширине.
 *
 * [V44d] Жест читает актуальные `onChangeFraction` и ширину через
 * `rememberUpdatedState`: без этого `pointerInput(Unit)` держал первый снимок.
 */
@Composable
private fun TunerBar(fraction: Float, onChangeFraction: (Float) -> Unit) {
    var barWidth by remember { mutableStateOf(1) }
    val currentWidth by rememberUpdatedState(barWidth)
    val currentChange by rememberUpdatedState(onChangeFraction)
    val emit: (Float) -> Unit = { x ->
        currentChange((x / currentWidth.toFloat()).coerceIn(0f, 1f))
    }
    Box(
        Modifier
            .fillMaxWidth()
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
        // Указатель: две пружины по краям, поэтому позиция всегда в ширине бара.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(fraction.coerceAtLeast(0.0001f)))
            Box(
                Modifier
                    .width(8.dp)
                    .height(12.dp)
                    .background(HudTokens.BorderActive, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.weight((1f - fraction).coerceAtLeast(0.0001f)))
        }
    }
}

/** Копирование JSON в буфер обмена с подтверждением через `Toast`. */
private fun copyToClipboard(context: Context, json: String) {
    runCatching {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("HudTunerConfig", json))
    }
    Toast.makeText(context, "JSON скопирован (${json.length} симв.)", Toast.LENGTH_SHORT).show()
}
