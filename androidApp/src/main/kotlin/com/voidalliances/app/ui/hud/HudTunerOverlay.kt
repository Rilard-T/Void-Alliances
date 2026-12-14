package com.voidalliances.app.ui.hud

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    LaunchedEffect(expandSignal) {
        if (expandSignal > 0) expanded = true
    }
    var onRight by remember { mutableStateOf(true) }
    var tabIndex by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val tabs = HudTunerTab.entries

    Box(modifier.fillMaxWidth().fillMaxHeight()) {
        if (!expanded) {
            // Чип `TUNER`: маленький, полупрозрачный, в свободном углу.
            // [V44b] Чип висит в правом нижнем углу (при переносе панели — в левом),
            // выше нижнего дока, чтобы его было видно поверх любого экрана.
            val chipModifier = Modifier
                .align(if (onRight) Alignment.BottomEnd else Alignment.BottomStart)
                .padding(start = 8.dp, end = 8.dp, bottom = 96.dp)
            HudPressSurface(
                onClick = { expanded = true },
                modifier = chipModifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(HudTokens.PanelBgBottom.copy(alpha = 0.84f), RoundedCornerShape(4.dp))
                    .border(1.dp, HudTokens.BorderActive.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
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
            // Шапка: перенос панели, копирование JSON, сброс, сворачивание.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TunerButton(if (onRight) "◄" else "►") { onRight = !onRight }
                TunerButton("КОПИРОВАТЬ JSON", modifier = Modifier.weight(1f)) {
                    copyToClipboard(context, HudTunerConfig.toJson(config))
                }
                TunerButton("СБРОС") { onReset() }
                TunerButton("✕") { expanded = false }
            }
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = "HUD & 3D TUNER · ${tabs[tabIndex].title}",
                style = HudType.Micro.copy(fontSize = 9.sp, color = HudTokens.TextSecondary),
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(4.dp))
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
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                HudTunerSpec.paramsFor(tabs[tabIndex]).forEach { param ->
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
    val apply: (Float) -> Unit = { raw ->
        val coerced = raw.coerceIn(param.min, param.max)
        val rounded = if (param.toggle) {
            if (coerced >= 0.5f) 1f else 0f
        } else {
            Math.round((coerced - param.min) / param.step) * param.step + param.min
        }.coerceIn(param.min, param.max)
        onChange(param.set(config, rounded))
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
            TunerButton("-") { apply(value - param.step) }
            TunerButton("+") { apply(value + param.step) }
        }
        if (!param.toggle) {
            TunerBar(
                fraction = ((value - param.min) / (param.max - param.min)).coerceIn(0f, 1f),
                onChangeFraction = { f -> apply(param.min + (param.max - param.min) * f) },
            )
        }
    }
}

/** Тонкий слайдер без `material3`: тап и перетаскивание по всей ширине. */
@Composable
private fun TunerBar(fraction: Float, onChangeFraction: (Float) -> Unit) {
    var barWidth by remember { mutableStateOf(1) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(18.dp)
            .onSizeChanged { barWidth = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onChangeFraction((offset.x / barWidth).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    onChangeFraction((change.position.x / barWidth).coerceIn(0f, 1f))
                }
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
