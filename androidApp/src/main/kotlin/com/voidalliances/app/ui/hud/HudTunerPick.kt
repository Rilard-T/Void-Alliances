package com.voidalliances.app.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

/**
 * [V44e] Цель интерактивного выбора `🎯 ВЫБОР`.
 *
 * Каждый элемент HUD помечен своей целью через `Modifier.tunerTarget(...)`.
 * Тап по элементу в режиме выбора открывает тюнер только с параметрами этой
 * цели; тап по пустому фону открывает параметры текущей сцены.
 *
 * @property title подпись цели в шапке отфильтрованной панели.
 * @property keys ключи параметров, если `tab == null`.
 * @property tab вся вкладка тюнера (для сцен).
 */
enum class TunerTarget(
    val title: String,
    private val keys: List<String> = emptyList(),
    val tab: HudTunerTab? = null,
) {
    PROFILE(
        "ПРОФИЛЬ",
        listOf("profileWidthDp", "profileScale", "profileTextScale", "safeLeftDp"),
    ),
    RESOURCES(
        "РЕСУРСЫ",
        listOf(
            "resTrapezoidMinWidthDp", "resTrapezoidHeightDp",
            "resIconSizeDp", "resSigmaSizeDp", "resValueTextScale",
        ),
    ),
    TOP_BUTTONS(
        "КНОПКИ ВЕРХА",
        listOf(
            "topBarHeightDp", "topButtonsSizeDp", "topButtonsGapDp",
            "hudLabelTextScale", "topMarginDp", "safeRightDp",
        ),
    ),
    OPS_CHIP(
        "ОПЕРАЦИИ",
        listOf("opsChipWidthDp", "opsChipHeightDp", "bottomMarginDp"),
    ),
    DOCK(
        "ДОК",
        listOf(
            "dockHeightDp", "dockOrbSizeDp", "dockOrbLiftDp", "dockOrbLabelGapDp",
            "dockWingWidthDp", "dockWingHeightDp", "dockWingIconSizeDp",
            "hudLabelTextScale", "bottomMarginDp", "safeLeftDp",
        ),
    ),
    FLEET_CARD(
        "КАРТОЧКА ФЛОТ",
        listOf("fleetCardWidthDp", "fleetCardHeightDp"),
    ),
    PLANET_DRAWER(
        "ПАНЕЛЬ БАЗЫ",
        listOf(
            "planetDrawerWidthFraction", "planetDrawerPaddingDp",
            "planetDrawerTopOffsetDp", "planetDrawerBottomOffsetDp",
            "drawerRowHeightDp", "drawerCardRadiusDp", "modalWidthFraction",
            "panelTitleTextScale", "panelBodyTextScale",
        ),
    ),
    VISOR_DECOR(
        "ВИЗОР И ПАНЕЛИ",
        listOf(
            "visorEnabled", "visorAlpha", "visorBorderWidthDp", "visorRailWidthDp",
            "visorRailAlpha", "visorRailMarginDp", "trapezoidGlowAlpha",
            "panelBorderAlpha", "panelBgAlpha",
        ),
    ),
    GALAXY_TABS(
        "ВКЛАДКИ ГАЛАКТИКИ",
        listOf(
            "galaxyTabsScale", "topButtonsSizeDp", "topButtonsGapDp",
            "hudLabelTextScale", "topMarginDp",
        ),
    ),

    /** Тап по фону на `БАЗЕ`. */
    SCENE_BASE("СЦЕНА БАЗЫ", tab = HudTunerTab.BASE3D),

    /** Тап по фону в `СИСТЕМЕ`. */
    SCENE_SYSTEM("СЦЕНА СИСТЕМЫ", tab = HudTunerTab.SYSTEM3D),

    /** Тап по фону в `ГАЛАКТИКЕ`. */
    SCENE_GALAXY("СЦЕНА ГАЛАКТИКИ", tab = HudTunerTab.GALAXY),
    ;

    /** Параметры этой цели в порядке каталога. */
    fun params(): List<HudTunerParam> {
        tab?.let { return HudTunerSpec.paramsFor(it) }
        return HudTunerSpec.catalog.filter { it.key in keys }
    }
}

/**
 * [V44e] Состояние режима выбора.
 *
 * Хранит включённость, выбранную цель и границы помеченных блоков в корне
 * экрана. Тап в режиме выбора разрешается по геометрии: берётся самый
 * маленький блок под точкой, иначе — фон (`sceneTarget`).
 */
@Stable
class TunerPickerState {
    /** `true` — включён режим `🎯 ВЫБОР`. */
    var pickMode by mutableStateOf(false)

    /** Выбранная цель: панель показывает только её параметры. */
    var target by mutableStateOf<TunerTarget?>(null)
        private set

    /** Растёт при каждом выборе: панель тюнера разворачивается. */
    var expandSignal by mutableIntStateOf(0)
        private set

    /** Цель для тапа по фону: зависит от текущего экрана. */
    var sceneTarget: () -> TunerTarget = { TunerTarget.SCENE_SYSTEM }

    private val bounds = HashMap<TunerTarget, Rect>()

    fun changePickMode(enabled: Boolean) {
        pickMode = enabled
        if (!enabled) bounds.clear()
    }

    fun register(target: TunerTarget, rect: Rect) {
        bounds[target] = rect
    }

    fun clearTarget() {
        target = null
    }

    /** Тап по точке корня: самая маленькая цель под пальцем, иначе фон. */
    fun pickAt(point: Offset): TunerTarget {
        val hit = bounds.entries
            .asSequence()
            .filter { it.value.contains(point) }
            .minByOrNull { it.value.width * it.value.height }
            ?.key
        val picked = hit ?: sceneTarget()
        target = picked
        pickMode = false
        expandSignal++
        return picked
    }
}

/** Состояние выбора для всех слоёв HUD; `null` — режима выбора нет. */
val LocalTunerPicker = compositionLocalOf<TunerPickerState?> { null }

/**
 * [V44e] Помечает блок HUD как цель `🎯 ВЫБОР`.
 *
 * В режиме выбора рисует яркую рамку `1.5 dp`. Тапы в этом режиме ловит
 * полноэкранный слой тюнера и разрешает их по этим границам, поэтому клик не
 * уходит в игровую логику.
 */
fun Modifier.tunerTarget(target: TunerTarget): Modifier = composed {
    val picker = LocalTunerPicker.current
    if (picker == null) {
        Modifier
    } else {
        val active = picker.pickMode
        this
            .onGloballyPositioned { picker.register(target, it.boundsInRoot()) }
            .then(
                if (active) {
                    Modifier
                        .drawBehind {
                            drawRect(
                                color = HudTokens.BorderActive,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                        .background(HudTokens.BorderActive.copy(alpha = 0.06f))
                } else {
                    Modifier
                },
            )
    }
}

/**
 * [V44e] Полноэкранный слой выбора. Он лежит над HUD и под панелью тюнера:
 * каждый тап уходит в [TunerPickerState.pickAt], поэтому игра его не получает.
 */
@Composable
fun TunerPickCatcher(picker: TunerPickerState, modifier: Modifier = Modifier) {
    if (!picker.pickMode) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(picker) {
                detectTapGestures { offset -> picker.pickAt(origin + offset) }
            },
    )
}
