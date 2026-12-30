package com.voidalliances.app.ui

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.graphics.Brush
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.app.ui.hud.LocalHudTuner
import com.voidalliances.app.ui.hud.TunerTarget
import com.voidalliances.app.ui.hud.tunerTarget
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.voidalliances.app.R
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.ui.hud.TapThrottle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Плотность подложки «визорных» капсул: `#0B1422` при ~85% альфы. */
const val VISOR_CAPSULE_ALPHA = 0.85f

/**
 * Плавающая полупрозрачная капсула со скосами 45°: тонкая циановая обводка,
 * мягкая верхняя акцентная линия и угловая подсветка. Жесты не перехватывает —
 * кликабельность добавляют вызывающие стороны ([VisorCapsuleBox]).
 */
@Composable
fun VisorCapsule(
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    containerAlpha: Float = VISOR_CAPSULE_ALPHA,
    shape: Shape = VisorCapsuleShape(7.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(VisorColors.Surface.copy(alpha = containerAlpha.coerceIn(0f, 1f)), shape)
            .border(1.dp, accent.copy(alpha = 0.42f), shape)
            .drawBehind {
                val stroke = 1.3.dp.toPx()
                val y = 0.7.dp.toPx()
                drawLine(
                    accent.copy(alpha = 0.75f),
                    Offset(7.dp.toPx(), y),
                    Offset(size.width * 0.42f, y),
                    stroke,
                )
                drawLine(
                    accent.copy(alpha = 0.45f),
                    Offset(size.width * 0.58f, y),
                    Offset(size.width - 7.dp.toPx(), y),
                    stroke,
                )
            }
            .padding(contentPadding),
        contentAlignment = contentAlignment,
    ) {
        content()
    }
}

/**
 * Кликабельная «визорная» капсула: тот же отклик, что у [VisorPressableBox]
 * (сжатие `0.96f`, haptic, контрастный `Disabled`), но со скосами 45° и
 * полупрозрачной подложкой плавающего HUD.
 */
@Composable
fun VisorCapsuleBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    enabled: Boolean = true,
    chamfer: Dp = 5.dp,
    containerAlpha: Float = VISOR_CAPSULE_ALPHA,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    val shape = remember(chamfer) { VisorCapsuleShape(chamfer) }
    VisorPressSurface(
        enabled = enabled,
        shape = shape,
        fill = VisorColors.Surface.copy(alpha = containerAlpha.coerceIn(0f, 1f)),
        pressedFill = VisorColors.AccentSoftFill,
        border = accent.copy(alpha = 0.40f),
        pressedBorder = accent,
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        contentAlignment = contentAlignment,
        disabledAlpha = 0.55f,
        disabledFill = VisorColors.Surface.copy(alpha = 0.70f),
        disabledBorder = VisorColors.TextSecondary.copy(alpha = 0.35f),
        content = content,
    )
}

/** [V62c] Пиксельные инсеты 9-slice PNG (в исходных пикселях файла). */
data class NineSliceInsets(
    val leftPx: Int,
    val topPx: Int,
    val rightPx: Int,
    val bottomPx: Int,
)

/**
 * [V62c] Реальные инсеты 9-slice по PNG из `res/drawable-nodpi/`.
 * Углы хранят фаски и свечение, тянутся только центральные участки.
 */
fun nineSliceInsetsFor(@DrawableRes resId: Int): NineSliceInsets = when (resId) {
    // hud_btn_action_glow.png (263×132, bbox 6..257 × 6..127): мягкое свечение
    // и скруглённая фаска выходят за 40 px от каждого края.
    R.drawable.hud_btn_action_glow -> NineSliceInsets(40, 40, 40, 40)
    // hud_btn_action_normal.png (233×101) и muted (232×101): фаска ~12 px.
    R.drawable.hud_btn_action_normal,
    R.drawable.hud_btn_action_muted -> NineSliceInsets(16, 16, 16, 16)
    // Вкладки: hud_tab_active (222×94), hud_tab_inactive (191×64).
    R.drawable.hud_tab_active -> NineSliceInsets(14, 14, 14, 14)
    R.drawable.hud_tab_inactive -> NineSliceInsets(12, 12, 12, 12)
    // Будущий PNG-пак окон (hud_panel_frame_bg 397×417).
    R.drawable.hud_panel_frame_bg -> NineSliceInsets(40, 40, 40, 40)
    // [V63c] Чистый стеклянный пак V63 (androidApp/NINE_SLICE_INSETS.txt).
    // [V62d] Инсеты уменьшены: углы не съедают рабочую площадь компактных окон.
    R.drawable.hud_modal_frame_large -> NineSliceInsets(24, 24, 24, 24)
    R.drawable.hud_modal_frame_compact -> NineSliceInsets(20, 20, 20, 20)
    R.drawable.hud_modal_card_bg -> NineSliceInsets(14, 14, 14, 14)
    R.drawable.hud_modal_btn_primary -> NineSliceInsets(18, 18, 18, 18)
    R.drawable.hud_modal_btn_secondary -> NineSliceInsets(16, 16, 16, 16)
    else -> NineSliceInsets(16, 16, 16, 16)
}

/**
 * [V62c] Переиспользуемый 9-slice рендерер PNG на `Canvas`.
 *
 * `ImageBitmap` декодируется один раз на `resId` и кэшируется в `remember`.
 * Четыре угла рисуются 1-в-1 без растяжения пропорций, центральные сегменты
 * тянутся под размер контейнера. Если контейнер меньше суммы инсетов, углы
 * пропорционально сжимаются, чтобы не накладываться и не обрезаться.
 */
@Composable
fun NineSliceImage(
    @DrawableRes resId: Int,
    modifier: Modifier = Modifier,
    insetLeftPx: Int = 16,
    insetTopPx: Int = 16,
    insetRightPx: Int = 16,
    insetBottomPx: Int = 16,
    alpha: Float = 1f,
) {
    val context = LocalContext.current
    val bitmap = remember(resId) {
        runCatching {
            BitmapFactory.decodeResource(context.resources, resId)?.asImageBitmap()
        }.getOrNull()
    }
    val a = alpha.coerceIn(0f, 1f)
    if (bitmap == null || a <= 0.001f) return
    Canvas(modifier) {
        val sw = bitmap.width
        val sh = bitmap.height
        if (sw <= 0 || sh <= 0) return@Canvas
        val il = insetLeftPx.coerceIn(0, sw / 2)
        val ir = insetRightPx.coerceIn(0, sw - il)
        val it = insetTopPx.coerceIn(0, sh / 2)
        val ib = insetBottomPx.coerceIn(0, sh - it)
        val dw = size.width.roundToInt()
        val dh = size.height.roundToInt()
        if (dw <= 0 || dh <= 0) return@Canvas
        val cornerSumX = (il + ir).coerceAtLeast(1)
        val cornerSumY = (it + ib).coerceAtLeast(1)
        val scale = minOf(1f, dw.toFloat() / cornerSumX, dh.toFloat() / cornerSumY)
        val dL = (il * scale).roundToInt().coerceIn(0, dw / 2)
        val dR = (ir * scale).roundToInt().coerceIn(0, dw - dL)
        val dT = (it * scale).roundToInt().coerceIn(0, dh / 2)
        val dB = (ib * scale).roundToInt().coerceIn(0, dh - dT)
        val srcX = intArrayOf(0, il, sw - ir, sw)
        val srcY = intArrayOf(0, it, sh - ib, sh)
        val dstX = intArrayOf(0, dL, dw - dR, dw)
        val dstY = intArrayOf(0, dT, dh - dB, dh)
        for (row in 0..2) {
            val sY = srcY[row]
            val sH = srcY[row + 1] - sY
            val dY = dstY[row]
            val dH = dstY[row + 1] - dY
            if (sH <= 0 || dH <= 0) continue
            for (col in 0..2) {
                val sX = srcX[col]
                val sW = srcX[col + 1] - sX
                val dX = dstX[col]
                val dW = dstX[col + 1] - dX
                if (sW <= 0 || dW <= 0) continue
                drawImage(
                    image = bitmap,
                    srcOffset = IntOffset(sX, sY),
                    srcSize = IntSize(sW, sH),
                    dstOffset = IntOffset(dX, dY),
                    dstSize = IntSize(dW, dH),
                    alpha = a,
                )
            }
        }
    }
}

/**
 * Единый контейнер VisorPanel (Visor HUD v2.2): скошенные со всех углов грани,
 * тёмный градиент `#0B1422` → `#060B14`, тонкая обводка `#1C324A` и
 * мягкая циановая световая линия по верхней кромке.
 * Честно применяет `panelBgAlpha` и `panelBorderAlpha` из `HudTunerConfig`.
 */
@Composable
fun VisorPanel(
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    containerAlpha: Float = 0.97f,
    chamfer: Dp = 8.dp,
    showGrid: Boolean = false,
    consumeClicks: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(8.dp),
    /** [V63c] Растягивать внутреннюю колонку по высоте (для полноэкранных меню и шторок). */
    fillHeight: Boolean = false,
    /** [V62c] Опциональная PNG-рамка окна (9-slice). `null` — чистое стекло. */
    @DrawableRes frameRes: Int? = null,
    frameInsets: NineSliceInsets = nineSliceInsetsFor(frameRes ?: 0),
    content: @Composable ColumnScope.() -> Unit,
) {
    val tuner = LocalHudTuner.current
    val shape = remember(chamfer) { CutCornerShape(chamfer) }
    val clickBlocker = if (consumeClicks) {
        // Регистрируем pointerInput-барьер на панели без вызова change.consume():
        // в Compose hit-test останавливается на этом sibling-узле и не проваливается
        // в подложку модалки или 3D-сцену, а дочерние verticalScroll/LazyColumn/VisorButton
        // получают события на Main/Final без принудительной отмены.
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Final)
                }
            }
        }
    } else {
        Modifier
    }
    // [V62c] Единый контейнер гибридного HUD: матовое тёмное стекло `#07131E`
    // alpha 0.94, спокойная стальная кромка `#3D5B70` alpha 0.42 и мягкий
    // верхний белый блик. Растянутый `hud_panel_frame_bg` с `FillBounds` убран;
    // под будущий PNG-пак окон оставлен опциональный 9-slice `frameRes`.
    val baseAlpha = (containerAlpha / 0.98f).coerceIn(0f, 1f)
    val glassAlpha = (0.86f * baseAlpha * tuner.panelBgAlpha).coerceIn(0f, 1f)
    val borderAlpha = tuner.panelBorderAlpha.coerceIn(0f, 1f)

    // [V62e-6b] Глубокое холодное синее стекло по концептам: градиент
    // #0C1E30 -> #071320 (alpha ~0.86), стальная рамка 1 dp #2F5B78 и
    // светлый блик по верхней кромке.
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        VisorColors.PanelGlassTop.copy(alpha = glassAlpha),
                        VisorColors.PanelGlassBottom.copy(alpha = glassAlpha),
                    ),
                ),
                shape,
            )
            .then(
                if (borderAlpha > 0.001f) {
                    Modifier.border(1.dp, VisorColors.PanelBorder.copy(alpha = 0.92f * borderAlpha), shape)
                } else {
                    Modifier
                },
            )
            .then(clickBlocker)
            .drawBehind {
                if (borderAlpha <= 0.01f) return@drawBehind
                val c = chamfer.toPx().coerceAtMost(minOf(size.width, size.height) * 0.25f)
                val y = 1.dp.toPx()
                drawLine(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            VisorColors.AccentHighlight.copy(alpha = 0.30f * borderAlpha),
                            Color.Transparent,
                        ),
                    ),
                    Offset(c + 6.dp.toPx(), y),
                    Offset((size.width - c - 6.dp.toPx()).coerceAtLeast(c + 7.dp.toPx()), y),
                    strokeWidth = 1.dp.toPx(),
                )
            },
    ) {
        Column(
            modifier = (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).padding(contentPadding),
            content = content,
        )
    }
}

/**
 * [V62b] Единая оболочка модального окна нового гибридного HUD.
 * Тонкая обёртка над [VisorPanel]: PNG `hud_modal_frame_large/compact` 9-slice.
 */
@Composable
fun VisorModalSurface(
    modifier: Modifier = Modifier,
    accent: Color = VisorColors.AccentPrimary,
    containerAlpha: Float = 0.98f,
    chamfer: Dp = 8.dp,
    compact: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(8.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    VisorPanel(
        modifier = modifier,
        accent = accent,
        containerAlpha = containerAlpha,
        chamfer = chamfer,
        consumeClicks = true,
        contentPadding = contentPadding,
        frameRes = if (compact) R.drawable.hud_modal_frame_compact else R.drawable.hud_modal_frame_large,
        content = content,
    )
}

@Composable
fun VisorModalBackdrop(
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    backdropAlpha: Float = 0.78f,
    applyImePadding: Boolean = false,
    compact: Boolean = false,
    contentPadding: PaddingValues? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val tuner = LocalHudTuner.current
    val nested = LocalInsideModalBackdrop.current
    // [V28-01] Один тап по подложке — одно закрытие, без двойного срабатывания.
    val dismissThrottle = remember { TapThrottle() }
    // [V34-02] Закрытие включается через ~280 мс после появления модалки:
    // второй тап быстрого дабл-тапа по кнопке открытия не закрывает её сразу.
    var dismissArmed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(280)
        dismissArmed = true
    }
    if (!nested) {
        DisposableEffect(Unit) {
            TacticalAudioEngine.play(TacticalSound.MODAL_OPEN)
            onDispose {
                TacticalAudioEngine.play(TacticalSound.MODAL_CLOSE)
            }
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(VisorColors.Scrim.copy(alpha = backdropAlpha)),
    ) {
        val screenMaxHeight = maxHeight
        // Sibling-подложка позади VisorPanel: ловит тапы только снаружи панели
        // и не мешает прокрутке/кликам внутри самой панели.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onDismiss != null) {
                    if (onDismiss != null) {
                        detectTapGestures {
                            if (dismissArmed && dismissThrottle.accept()) currentOnDismiss?.invoke()
                        }
                    } else {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Final)
                            }
                        }
                    }
                },
        )
        // Трансформация из тюнера применяется к контейнеру содержимого модалки,
        // а не к полноэкранному scrim-фону, чтобы при масштабе/сдвиге не
        // открывались светлые щели по краям экрана.
        val modalTransform = if (!nested) {
            Modifier
                .offset(x = tuner.modalOffsetX.dp, y = tuner.modalOffsetY.dp)
                .graphicsLayer(
                    scaleX = tuner.modalWidthScale,
                    scaleY = tuner.modalHeightScale,
                )
                .tunerTarget(TunerTarget.MODAL_WINDOW)
        } else {
            Modifier
        }
        CompositionLocalProvider(
            LocalInsideModalBackdrop provides true,
            LocalVisorModalCompact provides compact,
            LocalVisorModalBodyScale provides tuner.panelBodyTextScale.coerceIn(0.4f, 2.5f),
        ) {
            val resolvedPadding = contentPadding ?: if (compact) {
                PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            } else {
                PaddingValues(horizontal = 2.dp, vertical = 2.dp)
            }
            val containerMod = if (compact) {
                val heightCap = (screenMaxHeight * 0.90f).coerceAtLeast(220.dp)
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .then(if (applyImePadding) Modifier.imePadding() else Modifier)
                    .safeDrawingPadding()
                    .padding(resolvedPadding)
                    .heightIn(max = heightCap)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .then(modalTransform)
            } else {
                Modifier
                    .align(Alignment.Center)
                    .fillMaxSize()
                    .then(if (applyImePadding) Modifier.imePadding() else Modifier)
                    .safeDrawingPadding()
                    .padding(resolvedPadding)
                    .then(modalTransform)
            }
            BoxWithConstraints(
                modifier = containerMod,
                contentAlignment = contentAlignment,
                content = content,
            )
        }
    }
}
