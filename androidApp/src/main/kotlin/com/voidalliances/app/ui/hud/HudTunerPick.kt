package com.voidalliances.app.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.voidalliances.app.ui.hud.LocalHudTuner
import com.voidalliances.app.ui.hud.LocalHudTunerUpdate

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
        listOf("profileWidthDp", "profileScale", "profileTextScale", "safeLeftDp", "profileOffsetX", "profileOffsetY"),
    ),
    RESOURCES(
        "РЕСУРСЫ",
        listOf(
            "resTrapezoidMinWidthDp", "resTrapezoidHeightDp",
            "resIconSizeDp", "resSigmaSizeDp", "resValueTextScale",
            "resOffsetX", "resOffsetY",
        ),
    ),
    TOP_BUTTONS(
        "КНОПКИ ВЕРХА",
        listOf(
            "topBarHeightDp", "topButtonsSizeDp", "topButtonsGapDp",
            "hudLabelTextScale", "topMarginDp", "safeRightDp",
            "topButtonsOffsetX", "topButtonsOffsetY",
        ),
    ),
    OPS_CHIP(
        "ОПЕРАЦИИ",
        listOf("opsChipWidthDp", "opsChipHeightDp", "bottomMarginDp", "opsOffsetX", "opsOffsetY"),
    ),
    DOCK(
        "ДОК",
        listOf(
            "dockHeightDp", "dockOrbSizeDp", "dockOrbLiftDp", "dockOrbLabelGapDp",
            "dockWingWidthDp", "dockWingHeightDp", "dockWingIconSizeDp",
            "hudLabelTextScale", "bottomMarginDp", "safeLeftDp",
            "opsOffsetX", "opsOffsetY", "fleetOffsetX", "fleetOffsetY",
            "dockOffsetX", "dockOffsetY", "dockOrbOffsetX", "dockOrbOffsetY",
            "dockLeftWingOffsetX", "dockLeftWingOffsetY", "dockLeftWingScale",
            "dockRightWingOffsetX", "dockRightWingOffsetY", "dockRightWingScale",
            "dockWingGapDp", "dockOrbScale", "dockWingScale",
        ),
    ),
    FLEET_CARD(
        "КАРТОЧКА ФЛОТ",
        listOf("fleetCardWidthDp", "fleetCardHeightDp", "fleetOffsetX", "fleetOffsetY"),
    ),
    DOCK_ORB(
        "ДОК: КРУГ",
        listOf("dockOrbOffsetX", "dockOrbOffsetY", "dockOrbSizeDp", "dockOrbScale"),
    ),
    DOCK_LEFT_WING(
        "ДОК: КРЫЛО 1",
        listOf("dockLeftWingOffsetX", "dockLeftWingOffsetY", "dockLeftWingScale"),
    ),
    DOCK_RIGHT_WING(
        "ДОК: КРЫЛО 2",
        listOf("dockRightWingOffsetX", "dockRightWingOffsetY", "dockRightWingScale"),
    ),
    PROLOGUE_BADGE(
        "ПЛАШКА ПРОЛОГ",
        listOf("prologueOffsetX", "prologueOffsetY", "prologueScale"),
    ),
    WARP_BEACON_BADGE(
        "ПЛАШКА ВАРП-МАЯК",
        listOf("warpBeaconOffsetX", "warpBeaconOffsetY", "warpBeaconScale"),
    ),
    /** [V62a] Три новых блока-чипа: `ПРОЛОГ`, `ПРОТЕКТОРАТ`, `ВАРП-МАЯК`. */
    PROLOGUE_CHIP("ПРОЛОГ"),
    PROTECTORATE_CHIP("ПРОТЕКТОРАТ"),
    WARP_BEACON_CHIP("ВАРП-МАЯК"),
    MODAL_WINDOW(
        "МОДАЛЬНОЕ ОКНО",
        listOf("modalOffsetX", "modalOffsetY", "modalWidthScale", "modalHeightScale", "modalWidthFraction"),
    ),
    PLANET_DRAWER(
        "ПАНЕЛЬ БАЗЫ",
        listOf(
            "planetDrawerWidthFraction", "planetDrawerPaddingDp",
            "planetDrawerTopOffsetDp", "planetDrawerBottomOffsetDp",
            "drawerRowHeightDp", "drawerCardRadiusDp", "modalWidthFraction",
            "panelTitleTextScale", "panelBodyTextScale",
            "planetDrawerOffsetX", "planetDrawerOffsetY",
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
    MEDALLIONS(
        "МЕДАЛЬОНЫ",
        emptyList(),
    ),
    GALAXY_TABS(
        "ВКЛАДКИ ГАЛАКТИКИ",
        listOf(
            "galaxyTabsScale", "topButtonsSizeDp", "topButtonsGapDp",
            "hudLabelTextScale", "topMarginDp",
            "galaxyTabsOffsetX", "galaxyTabsOffsetY",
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

    /** `true` — включён режим `✋ ДВИГАТЬ` (перетаскивание блоков). */
    var dragMode by mutableStateOf(false)

    /** [V61] Привязка к шагу сетки `4 dp` при перетаскивании `✋`. */
    var snapEnabled by mutableStateOf(false)

    /** Выбранная цель: панель показывает только её параметры. */
    var target by mutableStateOf<TunerTarget?>(null)
        private set

    /** Растёт при каждом выборе: панель тюнера разворачивается. */
    var expandSignal by mutableIntStateOf(0)
        private set

    /** Цель для тапа по фону: зависит от текущего экрана. */
    var sceneTarget: () -> TunerTarget = { TunerTarget.SCENE_SYSTEM }

    /** [V60b] Блок, выбранный в инспекторе: подсвечивается пунктирной рамкой. */
    var highlighted by mutableStateOf<TunerTarget?>(null)

    private val bounds = HashMap<TunerTarget, Rect>()

    /** [V61] Плотность HUD-контента для каждой цели (px на 1 config-dp). */
    private val densities = HashMap<TunerTarget, Float>()

    fun changePickMode(enabled: Boolean) {
        pickMode = enabled
        if (enabled) dragMode = false
    }

    fun changeDragMode(enabled: Boolean) {
        dragMode = enabled
        if (enabled) pickMode = false
    }

    fun selectTarget(target: TunerTarget) {
        this.target = target
        expandSignal++
    }

    fun register(target: TunerTarget, rect: Rect, density: Float = 1f) {
        bounds[target] = rect
        if (density > 0f) densities[target] = density
    }

    fun clearTarget() {
        target = null
    }

    /** [V61] Границы цели в корне экрана. */
    fun boundsOf(target: TunerTarget?): Rect? = target?.let { bounds[it] }

    /** [V61] Плотность HUD-контента цели (px на 1 config-dp). */
    fun densityFor(target: TunerTarget?): Float = target?.let { densities[it] } ?: 0f

    private fun hitAt(point: Offset): TunerTarget? = bounds.entries
        .asSequence()
        .filter { it.value.contains(point) }
        .minByOrNull { it.value.width * it.value.height }
        ?.key

    /** Тап по точке корня: самая маленькая цель под пальцем, иначе фон. */
    fun pickAt(point: Offset): TunerTarget {
        val picked = hitAt(point) ?: sceneTarget()
        target = picked
        if (pickMode) pickMode = false
        expandSignal++
        return picked
    }

    /** [V61] Цель для старта перетаскивания `✋`: без отключения режима. */
    fun pickForDrag(point: Offset): TunerTarget? {
        val picked = hitAt(point) ?: return null
        target = picked
        expandSignal++
        return picked
    }
}

/** Состояние выбора для всех слоёв HUD; `null` — режима выбора нет. */
val LocalTunerPicker = compositionLocalOf<TunerPickerState?> { null }

/** Локальный флаг «Чистый экран»: скрывает подсветки и рамки тюнера. */
val LocalTunerCleanPreview = compositionLocalOf { false }

/**
 * [V44e] Помечает блок HUD как цель `🎯 ВЫБОР`.
 *
 * В режиме выбора рисует яркую рамку `1.5 dp`. Тапы в этом режиме ловит
 * полноэкранный слой тюнера и разрешает их по этим границам, поэтому клик не
 * уходит в игровую логику.
 */
/** [V61] Блок инспектора для цели перетаскивания. */
private fun TunerTarget?.blockForDrag(): HudBlock? = when (this) {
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

/**
 * [V61] Перетаскивание цели в config-dp: блоки инспектора меняют `offsetX/Y`
 * своего `HudElementTune`, остальные цели — прежние поля. При `snap = true`
 * итоговое смещение блока округляется к шагу `4 dp`.
 */
fun TunerTarget.applyTunerDrag(
    cfg: HudTunerConfig,
    dxDp: Float,
    dyDp: Float,
    snap: Boolean = false,
): HudTunerConfig {
    val block = this.blockForDrag() ?: return applyDragDelta(cfg, dxDp, dyDp)
    val tune = cfg.element(block)
    var nx = (tune.offsetX + dxDp).coerceIn(-250f, 250f)
    var ny = (tune.offsetY + dyDp).coerceIn(-250f, 250f)
    if (snap) {
        nx = Math.round(nx / 4f) * 4f
        ny = Math.round(ny / 4f) * 4f
    }
    return cfg.withElement(block, tune.copy(offsetX = nx, offsetY = ny))
}

fun TunerTarget.applyDragDelta(cfg: HudTunerConfig, dx: Float, dy: Float): HudTunerConfig = when (this) {
    TunerTarget.PROFILE -> cfg.copy(
        profileOffsetX = (cfg.profileOffsetX + dx).coerceIn(-250f, 250f),
        profileOffsetY = (cfg.profileOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.RESOURCES -> cfg.copy(
        resOffsetX = (cfg.resOffsetX + dx).coerceIn(-250f, 250f),
        resOffsetY = (cfg.resOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.TOP_BUTTONS, TunerTarget.GALAXY_TABS -> {
        if (this == TunerTarget.GALAXY_TABS) cfg.copy(
            galaxyTabsOffsetX = (cfg.galaxyTabsOffsetX + dx).coerceIn(-250f, 250f),
            galaxyTabsOffsetY = (cfg.galaxyTabsOffsetY + dy).coerceIn(-250f, 250f),
        ) else cfg.copy(
            topButtonsOffsetX = (cfg.topButtonsOffsetX + dx).coerceIn(-250f, 250f),
            topButtonsOffsetY = (cfg.topButtonsOffsetY + dy).coerceIn(-250f, 250f),
        )
    }
    TunerTarget.OPS_CHIP -> cfg.copy(
        opsOffsetX = (cfg.opsOffsetX + dx).coerceIn(-250f, 250f),
        opsOffsetY = (cfg.opsOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.DOCK -> cfg.copy(
        dockOffsetX = (cfg.dockOffsetX + dx).coerceIn(-250f, 250f),
        dockOffsetY = (cfg.dockOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.FLEET_CARD -> cfg.copy(
        fleetOffsetX = (cfg.fleetOffsetX + dx).coerceIn(-250f, 250f),
        fleetOffsetY = (cfg.fleetOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.PLANET_DRAWER -> cfg.copy(
        planetDrawerOffsetX = (cfg.planetDrawerOffsetX + dx).coerceIn(-250f, 250f),
        planetDrawerOffsetY = (cfg.planetDrawerOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.DOCK_ORB -> cfg.copy(
        dockOrbOffsetX = (cfg.dockOrbOffsetX + dx).coerceIn(-250f, 250f),
        dockOrbOffsetY = (cfg.dockOrbOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.DOCK_LEFT_WING -> cfg.copy(
        dockLeftWingOffsetX = (cfg.dockLeftWingOffsetX + dx).coerceIn(-250f, 250f),
        dockLeftWingOffsetY = (cfg.dockLeftWingOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.DOCK_RIGHT_WING -> cfg.copy(
        dockRightWingOffsetX = (cfg.dockRightWingOffsetX + dx).coerceIn(-250f, 250f),
        dockRightWingOffsetY = (cfg.dockRightWingOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.PROLOGUE_BADGE -> cfg.copy(
        prologueOffsetX = (cfg.prologueOffsetX + dx).coerceIn(-250f, 250f),
        prologueOffsetY = (cfg.prologueOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.WARP_BEACON_BADGE -> cfg.copy(
        warpBeaconOffsetX = (cfg.warpBeaconOffsetX + dx).coerceIn(-250f, 250f),
        warpBeaconOffsetY = (cfg.warpBeaconOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.MODAL_WINDOW -> cfg.copy(
        modalOffsetX = (cfg.modalOffsetX + dx).coerceIn(-250f, 250f),
        modalOffsetY = (cfg.modalOffsetY + dy).coerceIn(-250f, 250f),
    )
    TunerTarget.MEDALLIONS -> cfg.withElement(
        HudBlock.PLANET_MEDALLIONS,
        cfg.planetMedallions.copy(
            offsetX = (cfg.planetMedallions.offsetX + dx).coerceIn(-250f, 250f),
            offsetY = (cfg.planetMedallions.offsetY + dy).coerceIn(-250f, 250f),
        ),
    )
    else -> cfg
}

fun Modifier.tunerTarget(target: TunerTarget): Modifier = composed {
    val picker = LocalTunerPicker.current
    if (picker == null) {
        Modifier
    } else {
        val cleanPreview = LocalTunerCleanPreview.current
        val activePick = if (cleanPreview) false else picker.pickMode
        val activeDrag = if (cleanPreview) false else picker.dragMode
        val tuner = LocalHudTuner.current
        val updater = LocalHudTunerUpdate.current
        val density = LocalDensity.current
        val currentTuner by rememberUpdatedState(tuner)
        val currentUpdater by rememberUpdatedState(updater)
        val highlighted = !cleanPreview && picker.highlighted == target
        this
            .onGloballyPositioned { picker.register(target, it.boundsInRoot(), density.density) }
            .then(
                if (highlighted && !activePick && !activeDrag) {
                    Modifier.drawBehind {
                        drawRect(
                            color = HudTokens.BorderActive.copy(alpha = 0.55f),
                            style = Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                    floatArrayOf(8.dp.toPx(), 6.dp.toPx()),
                                ),
                            ),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (activePick || activeDrag) {
                    Modifier
                        .drawBehind {
                            drawRect(
                                color = HudTokens.BorderActive,
                                style = Stroke(width = if (activePick) 1.5.dp.toPx() else 1.dp.toPx()),
                            )
                        }
                        .background(HudTokens.BorderActive.copy(alpha = if (activePick) 0.06f else 0.03f))
                } else {
                    Modifier
                },
            )
            .then(
                if (activeDrag) {
                    Modifier.pointerInput(target, activeDrag) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val d = density.density.coerceAtLeast(0.01f)
                            val dx = dragAmount.x / d
                            val dy = dragAmount.y / d
                            currentUpdater(
                                target.applyTunerDrag(currentTuner, dx, dy, picker.snapEnabled),
                            )
                        }
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (activeDrag) {
                    Modifier.pointerInput(target, activeDrag) {
                        detectTapGestures {
                            picker.selectTarget(target)
                        }
                    }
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
    if (!picker.pickMode && !picker.dragMode) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    val tuner = LocalHudTuner.current
    val updater = LocalHudTunerUpdate.current
    val currentTuner by rememberUpdatedState(tuner)
    val currentUpdater by rememberUpdatedState(updater)
    val pickMode = picker.pickMode
    val dragMode = picker.dragMode
    var dragDensity by remember { mutableStateOf(1f) }
    // [V61] Копим смещение от конфига на старте драга: несколько pointer-событий
    // в одном кадре не теряют дельту, блок идёт 1-в-1 за пальцем.
    var dragBase by remember { mutableStateOf(HudTunerConfig.DEFAULT) }
    var dragTotalX by remember { mutableStateOf(0f) }
    var dragTotalY by remember { mutableStateOf(0f) }
    Box(
        modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            // [V62e-6a] Один жест-обработчик на оба режима: down сразу
            // потребляется, поэтому касание не пробивается в док и на карту,
            // а тап и перетаскивание больше не конкурируют за одно событие.
            .pointerInput(pickMode, dragMode, picker.snapEnabled) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    down.consume()
                    if (pickMode) {
                        var upPosition: Offset? = null
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                upPosition = change.position
                                break
                            }
                        }
                        upPosition?.let { picker.pickAt(origin + it) }
                    } else if (dragMode) {
                        try {
                            val hit = picker.pickForDrag(origin + down.position)
                            dragBase = currentTuner
                            dragTotalX = 0f
                            dragTotalY = 0f
                            // [V61] 1-в-1: экранные px делятся на плотность HUD-слоя
                            // выбранного блока (`px` на 1 config-dp), поэтому блок
                            // едет точно за пальцем при любом масштабе HUD.
                            dragDensity = picker.densityFor(hit).takeIf { it > 0f } ?: 1f
                            var dragging = false
                            var totalPx = Offset.Zero
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val delta = change.positionChange()
                                event.changes.forEach { it.consume() }
                                if (!change.pressed) break
                                totalPx += delta
                                if (!dragging && totalPx.getDistance() > touchSlop) {
                                    dragging = true
                                }
                                if (dragging && hit != null) {
                                    val d = dragDensity.coerceAtLeast(0.01f)
                                    dragTotalX = totalPx.x / d
                                    dragTotalY = totalPx.y / d
                                    currentUpdater(
                                        hit.applyTunerDrag(dragBase, dragTotalX, dragTotalY, picker.snapEnabled),
                                    )
                                }
                            }
                        } finally {
                            // Отмена жеста или перезапуск pointerInput не оставляют
                            // накопленное смещение от прошлого драга.
                            dragBase = HudTunerConfig.DEFAULT
                            dragTotalX = 0f
                            dragTotalY = 0f
                            dragDensity = 1f
                        }
                    }
                }
            },
    )
}
