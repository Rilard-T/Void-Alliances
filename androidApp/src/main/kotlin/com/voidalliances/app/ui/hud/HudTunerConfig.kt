package com.voidalliances.app.ui.hud

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale
import org.json.JSONObject

/**
 * [V44] Единый источник правды для Live-тюнера `HUD & 3D TUNER`.
 *
 * Все поля — обычные значения без Android: конфиг читают `HudChrome.kt`,
 * `StarSystemRenderer.kt`, `SystemCameraController.kt` и слой Галактики.
 * Ползунок меняет одно поле через `copy(...)`, поэтому Compose мгновенно
 * перерисовывает только тех потребителей, кто читает `LocalHudTuner`.
 *
 * @property visorEnabled `false` — визорные вставки, рейлы и рамка выключены.
 */
/**
 * [V60b] Единая модель параметров одного блока HUD: позиция, размер, стиль,
 * контент и живой переключатель `useAsset` (гибридный PNG / стекло Compose).
 */
@Immutable
data class HudElementTune(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val width: Float = 0f,
    val height: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val bgAlpha: Float = 0.85f,
    // [V61] При `useAsset = true` дополнительная рамка по умолчанию не нужна;
    // при `borderAlpha > 0f` рисуется тонкая честная рамка.
    val borderAlpha: Float = 0f,
    val glowAlpha: Float = 0.50f,
    val iconScale: Float = 1f,
    val textScale: Float = 1f,
    val gap: Float = 0f,
    val useAsset: Boolean = true,
    // [V61] Полный контроль над внутренностями блока: сдвиг контента, иконок
    // и текста по отдельности, независимый масштаб подложки/PNG и отступы.
    val contentOffsetX: Float = 0f,
    val contentOffsetY: Float = 0f,
    val iconOffsetX: Float = 0f,
    val iconOffsetY: Float = 0f,
    val textOffsetX: Float = 0f,
    val textOffsetY: Float = 0f,
    val bgScaleX: Float = 1f,
    val bgScaleY: Float = 1f,
    val paddingH: Float = 0f,
    val paddingV: Float = 0f,
)

/** [V62a] Тринадцать независимых блоков HUD для live-инспектора. */
enum class HudBlock(val title: String, val prefix: String) {
    RESOURCES_BAR("Ресурсы", "resourcesBar"),
    PROFILE_BLOCK("Профиль", "profileBlock"),
    TOP_RIGHT_BUTTONS("Кнопки верх", "topRightButtons"),
    DOCK_LEFT_WING("Док: Крыло 1", "dockLeftWing"),
    DOCK_RIGHT_WING("Док: Крыло 2", "dockRightWing"),
    DOCK_ORB("Док: Круг", "dockOrb"),
    BOTTOM_LEFT_CONTROLS("Низ слева", "bottomLeftControls"),
    FLEET_CARD("Флот", "fleetCard"),
    VISOR_FRAME("Визор", "visorFrame"),
    PLANET_DRAWER("Шторка", "planetDrawer"),
    PLANET_MEDALLIONS("Медальоны", "planetMedallions"),
    PROLOGUE_CHIP("Пролог", "prologueChip"),
    PROTECTORATE_CHIP("Протекторат", "protectorateChip"),
    WARP_BEACON_CHIP("Варп-маяк", "warpBeaconChip"),
}

/** [V60b] Сериализация полей [HudElementTune] в плоскую карту и JSON. */
object HudElementSpec {
    private val keys = listOf(
        "offsetX", "offsetY", "width", "height", "scale", "alpha", "bgAlpha",
        "borderAlpha", "glowAlpha", "iconScale", "textScale", "gap", "useAsset",
        "contentOffsetX", "contentOffsetY", "iconOffsetX", "iconOffsetY",
        "textOffsetX", "textOffsetY", "bgScaleX", "bgScaleY", "paddingH", "paddingV",
    )

    fun toMap(block: HudBlock, t: HudElementTune): List<Pair<String, Float>> = listOf(
        "${block.prefix}.offsetX" to t.offsetX,
        "${block.prefix}.offsetY" to t.offsetY,
        "${block.prefix}.width" to t.width,
        "${block.prefix}.height" to t.height,
        "${block.prefix}.scale" to t.scale,
        "${block.prefix}.alpha" to t.alpha,
        "${block.prefix}.bgAlpha" to t.bgAlpha,
        "${block.prefix}.borderAlpha" to t.borderAlpha,
        "${block.prefix}.glowAlpha" to t.glowAlpha,
        "${block.prefix}.iconScale" to t.iconScale,
        "${block.prefix}.textScale" to t.textScale,
        "${block.prefix}.gap" to t.gap,
        "${block.prefix}.useAsset" to if (t.useAsset) 1f else 0f,
        "${block.prefix}.contentOffsetX" to t.contentOffsetX,
        "${block.prefix}.contentOffsetY" to t.contentOffsetY,
        "${block.prefix}.iconOffsetX" to t.iconOffsetX,
        "${block.prefix}.iconOffsetY" to t.iconOffsetY,
        "${block.prefix}.textOffsetX" to t.textOffsetX,
        "${block.prefix}.textOffsetY" to t.textOffsetY,
        "${block.prefix}.bgScaleX" to t.bgScaleX,
        "${block.prefix}.bgScaleY" to t.bgScaleY,
        "${block.prefix}.paddingH" to t.paddingH,
        "${block.prefix}.paddingV" to t.paddingV,
    )

    fun apply(block: HudBlock, base: HudElementTune, get: (String) -> Float?): HudElementTune {
        fun v(k: String, fallback: Float): Float = get("${block.prefix}.$k")?.takeIf { it.isFinite() } ?: fallback
        return HudElementTune(
            offsetX = v("offsetX", base.offsetX).coerceIn(-250f, 250f),
            offsetY = v("offsetY", base.offsetY).coerceIn(-250f, 250f),
            width = v("width", base.width).coerceIn(0f, 600f),
            height = v("height", base.height).coerceIn(0f, 320f),
            scale = v("scale", base.scale).coerceIn(0.40f, 2.00f),
            alpha = v("alpha", base.alpha).coerceIn(0f, 1f),
            bgAlpha = v("bgAlpha", base.bgAlpha).coerceIn(0f, 1f),
            borderAlpha = v("borderAlpha", base.borderAlpha).coerceIn(0f, 1f),
            glowAlpha = v("glowAlpha", base.glowAlpha).coerceIn(0f, 1f),
            iconScale = v("iconScale", base.iconScale).coerceIn(0.50f, 2.00f),
            textScale = v("textScale", base.textScale).coerceIn(0.50f, 2.00f),
            gap = v("gap", base.gap).let { rawGap ->
                if (block == HudBlock.TOP_RIGHT_BUTTONS) {
                    (if (rawGap < 2f) base.gap else rawGap).coerceIn(2f, 12f)
                } else {
                    rawGap.coerceIn(-10f, 40f)
                }
            },
            useAsset = v("useAsset", if (base.useAsset) 1f else 0f) >= 0.5f,
            contentOffsetX = v("contentOffsetX", base.contentOffsetX).coerceIn(-80f, 80f),
            contentOffsetY = v("contentOffsetY", base.contentOffsetY).coerceIn(-80f, 80f),
            iconOffsetX = v("iconOffsetX", base.iconOffsetX).coerceIn(-60f, 60f),
            iconOffsetY = v("iconOffsetY", base.iconOffsetY).coerceIn(-60f, 60f),
            textOffsetX = v("textOffsetX", base.textOffsetX).coerceIn(-60f, 60f),
            textOffsetY = v("textOffsetY", base.textOffsetY).coerceIn(-60f, 60f),
            bgScaleX = v("bgScaleX", base.bgScaleX).coerceIn(0.50f, 2.00f),
            bgScaleY = v("bgScaleY", base.bgScaleY).coerceIn(0.50f, 2.00f),
            paddingH = v("paddingH", base.paddingH).coerceIn(-24f, 48f),
            paddingV = v("paddingV", base.paddingV).coerceIn(-24f, 48f),
        )
    }

    val allKeys: List<String>
        get() = HudBlock.entries.flatMap { b -> keys.map { "${b.prefix}.$it" } }
}

@Immutable
data class HudTunerConfig(
    // ---------- 1. ВЕРХ: верхний бар и отступы ----------
    // [A1-visual] Внутренние отступы HUD от рамки визора: на `95%` и `105%`
    // угловые кнопки и профиль не касаются декоративных скосов.
    val safeLeftDp: Float = 24f,
    val safeRightDp: Float = 24f,
    // [V59a] Реальные пропорции концепта Planet Base в сетке referenceHeight = 640f.
    val topMarginDp: Float = 10f,
    val topBarHeightDp: Float = 66f,
    val profileWidthDp: Float = 264f,
    val profileScale: Float = 1f,
    // [V62e-1] Фиксированная ширина полосы ресурсов в dp (без привязки к ширине экрана).
    val resTrapezoidMinWidthDp: Float = 570f,
    val resTrapezoidHeightDp: Float = 64f,
    val resIconSizeDp: Float = 26f,
    val resSigmaSizeDp: Float = 34f,
    val topButtonsSizeDp: Float = 48f,
    val topButtonsGapDp: Float = 7f,
    val profileOffsetX: Float = 0f,
    val profileOffsetY: Float = 0f,
    val resOffsetX: Float = 0f,
    val resOffsetY: Float = 0f,
    val topButtonsOffsetX: Float = 0f,
    val topButtonsOffsetY: Float = 0f,

    // ---------- 2. ДОК: нижний док и нижние модули ----------
    val bottomMarginDp: Float = 12f,
    // [V59a] Центральный док: шар 116 dp (~18.1% высоты), крылья 140×76 dp, тактические кнопки 64 dp.
    val dockHeightDp: Float = 116f,
    val dockOrbSizeDp: Float = 116f,
    val dockOrbLiftDp: Float = 10f,
    val dockOrbLabelGapDp: Float = 4f,
    val dockWingWidthDp: Float = 140f,
    val dockWingHeightDp: Float = 76f,
    val dockWingIconSizeDp: Float = 34f,
    // [V59a] Нижний левый блок: ОПЕРАЦИИ 220×64 dp, ДОМ 140×64 dp, 🔧 64×64 dp; ФЛОТ 192×112 dp.
    val opsChipWidthDp: Float = 220f,
    val opsChipHeightDp: Float = 64f,
    val fleetCardWidthDp: Float = 192f,
    val fleetCardHeightDp: Float = 112f,
    val opsOffsetX: Float = 0f,
    val opsOffsetY: Float = 0f,
    val fleetOffsetX: Float = 0f,
    val fleetOffsetY: Float = 0f,
    val dockOffsetX: Float = 0f,
    val dockOffsetY: Float = 0f,
    val dockOrbOffsetX: Float = 0f,
    val dockOrbOffsetY: Float = 0f,
    val dockLeftWingOffsetX: Float = 0f,
    val dockLeftWingOffsetY: Float = 0f,
    val dockLeftWingScale: Float = 1f,
    val dockRightWingOffsetX: Float = 0f,
    val dockRightWingOffsetY: Float = 0f,
    val dockRightWingScale: Float = 1f,
    // [A1-visual] Зазор между крылом и внешним кольцом шара.
    val dockWingGapDp: Float = 5f,
    val dockOrbScale: Float = 1f,
    val dockWingScale: Float = 1f,

    // ---------- 3. ДЕКОР: визор, рамки, рейлы, свечение ----------
    val visorEnabled: Boolean = true,
    val visorAlpha: Float = 0.65f,
    // [A1-visual] Внешняя линия визора `3 dp` от краёв экрана.
    val visorBorderWidthDp: Float = 1.2f,
    // [V54] Один тонкий контур визора (`1.2 dp`, альфа ~0.45), без bloom.
    val visorStrokeDp: Float = 1.2f,
    val visorRailWidthDp: Float = 7f,
    val visorRailAlpha: Float = 0.82f,
    val visorRailMarginDp: Float = 2f,
    val trapezoidGlowAlpha: Float = 0.58f,
    val panelBorderAlpha: Float = 1f,
    // [V59a] Плотное тёмно-синее стекло (`#071422`, alpha ~0.88).
    val panelBgAlpha: Float = 0.88f,
    val hudButtonBorderAlpha: Float = 0f,

    // ---------- 4. МЕНЮ: панель БАЗЫ, шторки, модалки ----------
    val planetDrawerWidthFraction: Float = 0.45f,
    val planetDrawerPaddingDp: Float = 14f,
    val planetDrawerTopOffsetDp: Float = 8f,
    val planetDrawerBottomOffsetDp: Float = 8f,
    val drawerRowHeightDp: Float = 40f,
    val drawerCardRadiusDp: Float = 6f,
    val modalWidthFraction: Float = 0.92f,
    val planetDrawerOffsetX: Float = 0f,
    val planetDrawerOffsetY: Float = 0f,
    val prologueOffsetX: Float = 0f,
    val prologueOffsetY: Float = 0f,
    val prologueScale: Float = 1f,
    val warpBeaconOffsetX: Float = 0f,
    val warpBeaconOffsetY: Float = 0f,
    val warpBeaconScale: Float = 1f,
    val modalOffsetX: Float = 0f,
    val modalOffsetY: Float = 0f,
    val modalWidthScale: Float = 1f,
    val modalHeightScale: Float = 1f,

    // ---------- 5. ТЕКСТ: все текстовые модули HUD и меню ----------
    val hudLabelTextScale: Float = 1.15f,
    // [V59a] Крупные чёткие белые цифры в трапеции ресурсов и крупный заголовок профиля.
    val resValueTextScale: Float = 1.35f,
    val profileTextScale: Float = 1.22f,
    val panelTitleTextScale: Float = 1f,
    val panelBodyTextScale: Float = 1f,
    val mapLabelTextScale: Float = 1f,

    // ---------- 6. 3D БАЗА: камера и планета ----------
    val baseCameraDistanceR: Float = 3.3f,
    val basePlanetOffsetX: Float = 0f,
    val basePlanetScale: Float = 1f,
    val baseLightAzimuthDeg: Float = 38f,
    val baseLightElevationDeg: Float = 28f,
    val baseAmbient: Float = 0.11f,
    val basePinScale: Float = 1f,

    // ---------- 7. 3D СИСТЕМА: карта системы по GoF:A ----------
    // [A4] Сбалансированные дефолты `СИСТЕМЫ` под концепт: широкие пологие
    // эллипсы ~72% ширины экрана, без наезда `HELIOS PRIME` на Солнце.
    val systemOrbitScale: Float = 1.48f,
    val systemOrbitStepCompression: Float = 0.78f,
    val systemPlanetScale: Float = 1.12f,
    val systemStarScale: Float = 0.58f,
    val systemCameraPitchDeg: Float = 24f,
    val systemCameraDistance: Float = 1.18f,
    val systemCameraMinZoom: Float = 1.36f,
    val systemCameraMaxZoom: Float = 18f,
    val systemOrbitSpeedMultiplier: Float = 1f,

    // ---------- 8. ГАЛАКТИКА: экран галактики ----------
    val galaxyTabsTopOffsetDp: Float = 0f,
    val galaxyTabsScale: Float = 1f,
    val galaxyNodeScale: Float = 1f,
    val galaxyLabelScale: Float = 1f,
    val galaxyBorderAlpha: Float = 1f,
    val galaxyLineAlpha: Float = 1f,
    val galaxyTabsOffsetX: Float = 0f,
    val galaxyTabsOffsetY: Float = 0f,

    // ---------- 9. [V60b] LIVE-ИНСПЕКТОР БЛОКОВ HUD ----------
    // [V62a] Актуальные настройки пользователя зашиты в дефолты (DEFAULTS_VERSION = 11).
    val globalHudScale: Float = 1f,
    val resourcesBar: HudElementTune = HudElementTune(
        offsetX = 0f, offsetY = -5f, width = 0f, height = 0f, scale = 1f,
        alpha = 1f, bgAlpha = 0.96f, borderAlpha = 0f, glowAlpha = 0f,
        iconScale = 1.40f, textScale = 0.88f,
        contentOffsetX = -15f, contentOffsetY = -8f,
        bgScaleX = 1.20f, bgScaleY = 1f, useAsset = true,
    ),
    val profileBlock: HudElementTune = HudElementTune(
        offsetX = -30f, offsetY = 5f, scale = 0.90f, alpha = 1f,
        bgAlpha = 1f, borderAlpha = 0f, glowAlpha = 0f,
        iconScale = 1.50f, textScale = 1f, useAsset = true,
    ),
    val topRightButtons: HudElementTune = HudElementTune(
        offsetX = 12f, offsetY = 3f, scale = 1f, alpha = 1f,
        bgAlpha = 0.92f, borderAlpha = 0.86f, glowAlpha = 0.16f,
        iconScale = 1f, textScale = 1f, gap = 7f, useAsset = true,
    ),
    val dockOrb: HudElementTune = HudElementTune(
        offsetX = 0f, offsetY = 45f, width = 0f, height = 0f, scale = 1f,
        alpha = 1f, bgAlpha = 0.50f, borderAlpha = 1f, glowAlpha = 0.12f,
        iconScale = 1.30f, textScale = 0.90f,
        iconOffsetY = -3f, textOffsetY = 8f,
        bgScaleX = 0.98f, bgScaleY = 0.96f, useAsset = true,
    ),
    val dockLeftWing: HudElementTune = HudElementTune(
        offsetX = 22f, offsetY = 15f, width = 0f, height = 87f, scale = 1f,
        alpha = 1f, bgAlpha = 1f, borderAlpha = 0f, glowAlpha = 0f,
        iconScale = 1f, textScale = 1f,
        iconOffsetX = 0f, iconOffsetY = 0f, textOffsetX = 0f, textOffsetY = 0f, useAsset = true,
    ),
    val dockRightWing: HudElementTune = HudElementTune(
        offsetX = -22f, offsetY = 15f, width = 0f, height = 87f, scale = 1f,
        alpha = 1f, bgAlpha = 1f, borderAlpha = 0f, glowAlpha = 0f,
        iconScale = 1f, textScale = 1f,
        iconOffsetX = 0f, iconOffsetY = 0f, textOffsetX = 0f, textOffsetY = 0f, useAsset = true,
    ),
    val bottomLeftControls: HudElementTune = HudElementTune(
        offsetX = -3.5f, offsetY = -23.8f, scale = 1f, alpha = 1f,
        bgAlpha = 1f, borderAlpha = 0f, glowAlpha = 0f,
        iconScale = 1.50f, textScale = 1f, useAsset = true,
    ),
    val fleetCard: HudElementTune = HudElementTune(
        offsetX = 1.8f, offsetY = -19.2f, scale = 0.64f, alpha = 1f,
        bgAlpha = 0.85f, borderAlpha = 0f, glowAlpha = 0f,
        iconScale = 1f, textScale = 1f, useAsset = true,
    ),
    // [V62a] Визор рисуется только PNG-ассетами: лишняя рамка снята (`borderAlpha = 0f`).
    val visorFrame: HudElementTune = HudElementTune(
        scale = 1.02f, alpha = 0.90f, bgAlpha = 0.90f,
        borderAlpha = 0f, glowAlpha = 0.34f, useAsset = true,
    ),
    val planetDrawer: HudElementTune = HudElementTune(
        bgAlpha = 0.85f, borderAlpha = 0f, glowAlpha = 0f, useAsset = true,
    ),
    val planetMedallions: HudElementTune = HudElementTune(
        bgAlpha = 0.85f, borderAlpha = 0f, glowAlpha = 0.50f, useAsset = true,
    ),
    // [V62a] Три спокойных чипа-блока: тёмное матовое стекло + стальной кант.
    val prologueChip: HudElementTune = HudElementTune(
        bgAlpha = 0.84f, borderAlpha = 0.42f, glowAlpha = 0f, useAsset = true,
    ),
    val protectorateChip: HudElementTune = HudElementTune(
        bgAlpha = 0.84f, borderAlpha = 0.42f, glowAlpha = 0f, useAsset = true,
    ),
    val warpBeaconChip: HudElementTune = HudElementTune(
        bgAlpha = 0.84f, borderAlpha = 0.42f, glowAlpha = 0f, useAsset = true,
    ),
) {
    /** [V60b] Настройки блока по его идентификатору. */
    fun element(block: HudBlock): HudElementTune = when (block) {
        HudBlock.RESOURCES_BAR -> resourcesBar
        HudBlock.PROFILE_BLOCK -> profileBlock
        HudBlock.TOP_RIGHT_BUTTONS -> topRightButtons
        HudBlock.DOCK_LEFT_WING -> dockLeftWing
        HudBlock.DOCK_RIGHT_WING -> dockRightWing
        HudBlock.DOCK_ORB -> dockOrb
        HudBlock.BOTTOM_LEFT_CONTROLS -> bottomLeftControls
        HudBlock.FLEET_CARD -> fleetCard
        HudBlock.VISOR_FRAME -> visorFrame
        HudBlock.PLANET_DRAWER -> planetDrawer
        HudBlock.PLANET_MEDALLIONS -> planetMedallions
        HudBlock.PROLOGUE_CHIP -> prologueChip
        HudBlock.PROTECTORATE_CHIP -> protectorateChip
        HudBlock.WARP_BEACON_CHIP -> warpBeaconChip
    }

    /** [V60b] Заменить настройки одного блока, не трогая остальные. */
    fun withElement(block: HudBlock, tune: HudElementTune): HudTunerConfig = when (block) {
        HudBlock.RESOURCES_BAR -> copy(resourcesBar = tune)
        HudBlock.PROFILE_BLOCK -> copy(profileBlock = tune)
        HudBlock.TOP_RIGHT_BUTTONS -> copy(topRightButtons = tune)
        HudBlock.DOCK_LEFT_WING -> copy(dockLeftWing = tune)
        HudBlock.DOCK_RIGHT_WING -> copy(dockRightWing = tune)
        HudBlock.DOCK_ORB -> copy(dockOrb = tune)
        HudBlock.BOTTOM_LEFT_CONTROLS -> copy(bottomLeftControls = tune)
        HudBlock.FLEET_CARD -> copy(fleetCard = tune)
        HudBlock.VISOR_FRAME -> copy(visorFrame = tune)
        HudBlock.PLANET_DRAWER -> copy(planetDrawer = tune)
        HudBlock.PLANET_MEDALLIONS -> copy(planetMedallions = tune)
        HudBlock.PROLOGUE_CHIP -> copy(prologueChip = tune)
        HudBlock.PROTECTORATE_CHIP -> copy(protectorateChip = tune)
        HudBlock.WARP_BEACON_CHIP -> copy(warpBeaconChip = tune)
    }

    /** [V60b] Сброс настроек одного блока к дефолту. */
    fun resetElement(block: HudBlock): HudTunerConfig = withElement(block, defaultElement(block))

    /** Псевдоним `resTrapezoidHeightDp` для совместимости с HUD-кодом. */
    val resHeightDp: Float get() = resTrapezoidHeightDp

    /** Свет БАЗЫ: единичный вектор в базисе камеры (right, up, forward). */
    fun heroLightBasis(): Triple<Float, Float, Float> {
        val az = Math.toRadians(baseLightAzimuthDeg.toDouble())
        val el = Math.toRadians(baseLightElevationDeg.toDouble())
        val cosEl = kotlin.math.cos(el).toFloat()
        return Triple(
            (cosEl * kotlin.math.sin(az)).toFloat(),
            kotlin.math.sin(el).toFloat(),
            (cosEl * kotlin.math.cos(az)).toFloat(),
        )
    }

    /** Плоская карта значений для сохранения и JSON. */
    fun toValueMap(): Map<String, Float> {
        val map = LinkedHashMap<String, Float>()
        HudTunerSpec.catalog.forEach { map[it.key] = it.get(this) }
        map["globalHudScale"] = globalHudScale
        HudBlock.entries.forEach { block ->
            HudElementSpec.toMap(block, element(block)).forEach { (key, value) -> map[key] = value }
        }
        return map
    }

    companion object {
        val DEFAULT = HudTunerConfig()

        /** [V62a] Дефолтные настройки конкретного блока — актуальные значения пользователя. */
        fun defaultElement(block: HudBlock): HudElementTune = DEFAULT.element(block)

        /** Собрать конфиг из плоской карты: неизвестные ключи игнорируются. */
        fun fromValueMap(map: Map<String, Float>): HudTunerConfig {
            var cfg = DEFAULT
            HudTunerSpec.catalog.forEach { param ->
                val raw = map[param.key] ?: return@forEach
                if (!raw.isFinite()) return@forEach
                cfg = param.set(cfg, raw)
            }
            map["globalHudScale"]?.let { raw ->
                if (raw.isFinite()) cfg = cfg.copy(globalHudScale = raw.coerceIn(0.70f, 1.40f))
            }
            HudBlock.entries.forEach { block ->
                cfg = cfg.withElement(block, HudElementSpec.apply(block, cfg.element(block)) { map[it] })
            }
            return cfg
        }

        /** Прочитать конфиг из JSON: частичный JSON допустим, неизвестные ключи игнорируются. */
        fun fromJson(json: String, base: HudTunerConfig = DEFAULT): HudTunerConfig {
            val cleaned = json.lines()
                .map { line -> line.substringBefore("//") }
                .joinToString("\n")
            val obj = JSONObject(cleaned)
            var cfg = base
            HudTunerSpec.catalog.forEach { param ->
                if (obj.has(param.key)) {
                    val raw = when (val v = obj.opt(param.key)) {
                        is Number -> v.toFloat()
                        is Boolean -> if (v) 1f else 0f
                        else -> param.get(cfg)
                    }
                    if (raw.isFinite()) cfg = param.set(cfg, raw)
                }
            }
            fun lookup(key: String): Float? {
                if (!obj.has(key)) return null
                return when (val v = obj.opt(key)) {
                    is Number -> v.toFloat()
                    is Boolean -> if (v) 1f else 0f
                    else -> null
                }
            }
            lookup("globalHudScale")?.takeIf { it.isFinite() }?.let {
                cfg = cfg.copy(globalHudScale = it.coerceIn(0.70f, 1.40f))
            }
            HudBlock.entries.forEach { block ->
                cfg = cfg.withElement(block, HudElementSpec.apply(block, cfg.element(block), ::lookup))
            }
            return cfg
        }

        /** JSON всего конфига: плоский объект с группами-комментариями. */
        fun toJson(config: HudTunerConfig): String {
            val sb = StringBuilder("{\n")
            val entries = StringBuilder()
            var first = true
            fun addLine(text: String) {
                if (!first) entries.append(",\n")
                first = false
                entries.append(text)
            }
            var lastTab: HudTunerTab? = null
            HudTunerSpec.catalog.forEach { param ->
                if (param.tab != lastTab) {
                    if (lastTab != null) sb.append("\n")
                    lastTab = param.tab
                    sb.append("  // ").append(param.tab.title).append('\n')
                }
                addLine(
                    "  \"" + param.key + "\": " +
                        String.format(Locale.US, "%.4f", param.get(config)),
                )
                sb.append(entries).also { entries.clear() }
            }
            sb.append(entries).also { entries.clear() }
            if (lastTab != null) sb.append("\n")
            sb.append("  // ОБЩЕЕ\n")
            addLine("  \"globalHudScale\": " + String.format(Locale.US, "%.4f", config.globalHudScale))
            sb.append(entries).also { entries.clear() }
            HudBlock.entries.forEach { block ->
                sb.append(",\n  // ").append(block.title.uppercase()).append('\n')
                HudElementSpec.toMap(block, config.element(block)).forEachIndexed { i, (key, value) ->
                    if (i > 0) sb.append(",\n")
                    if (i == 0) sb.append("  ")
                    else sb.append("  ")
                    sb.append("\"").append(key).append("\": ")
                        .append(String.format(Locale.US, "%.4f", value))
                }
            }
            sb.append("\n}\n")
            return sb.toString()
        }
    }
}

/** Вкладки панели тюнера. */
enum class HudTunerTab(val title: String) {
    TOP("ВЕРХ"),
    DOCK("ДОК"),
    DECOR("ДЕКОР"),
    MENU("МЕНЮ"),
    TEXT("ТЕКСТ"),
    BASE3D("3D БАЗА"),
    SYSTEM3D("3D СИСТЕМА"),
    GALAXY("ГАЛАКТИКА"),
}

/**
 * Описание одного параметра: понятное имя, группа, диапазон, шаг и доступ к полю.
 * Один список питает и UI, и JSON, и `SharedPreferences`.
 *
 * @property label русская подпись для панели тюнера (сырое имя не выводится).
 */
data class HudTunerParam(
    val key: String,
    val label: String,
    val tab: HudTunerTab,
    val min: Float,
    val max: Float,
    val step: Float,
    val get: (HudTunerConfig) -> Float,
    val set: (HudTunerConfig, Float) -> HudTunerConfig,
    /** `true` — значение 0/1 без ползунка (например `visorEnabled`). */
    val toggle: Boolean = false,
)

/** Каталог всех параметров тюнера. */
object HudTunerSpec {
    private fun p(
        key: String,
        label: String,
        tab: HudTunerTab,
        min: Float,
        max: Float,
        step: Float,
        get: (HudTunerConfig) -> Float,
        set: (HudTunerConfig, Float) -> HudTunerConfig,
        toggle: Boolean = false,
    ) = HudTunerParam(key, label, tab, min, max, step, get, set, toggle)

    // [V44d] Широкие диапазоны: отступы `0..120`, бары `28..140`,
    // ширины `60..520`, размеры `12..120`, масштабы `0.4..2.5`.
    val catalog: List<HudTunerParam> = listOf(
        // ---------- ВЕРХ ----------
        p("safeLeftDp", "Отступ слева", HudTunerTab.TOP, 0f, 120f, 1f,
            { it.safeLeftDp }, { c, v -> c.copy(safeLeftDp = v) }),
        p("safeRightDp", "Отступ справа", HudTunerTab.TOP, 0f, 120f, 1f,
            { it.safeRightDp }, { c, v -> c.copy(safeRightDp = v) }),
        p("topMarginDp", "Отступ сверху", HudTunerTab.TOP, 0f, 120f, 1f,
            { it.topMarginDp }, { c, v -> c.copy(topMarginDp = v) }),
        p("topBarHeightDp", "Высота верхнего бара", HudTunerTab.TOP, 28f, 140f, 1f,
            { it.topBarHeightDp }, { c, v -> c.copy(topBarHeightDp = v) }),
        p("profileWidthDp", "Ширина профиля", HudTunerTab.TOP, 60f, 520f, 2f,
            { it.profileWidthDp }, { c, v -> c.copy(profileWidthDp = v) }),
        p("profileScale", "Масштаб профиля", HudTunerTab.TOP, 0.4f, 2.5f, 0.05f,
            { it.profileScale }, { c, v -> c.copy(profileScale = v) }),
        p("resTrapezoidMinWidthDp", "Ширина трапеции ресурсов", HudTunerTab.TOP, 240f, 680f, 5f,
            { it.resTrapezoidMinWidthDp }, { c, v -> c.copy(resTrapezoidMinWidthDp = v) }),
        p("resTrapezoidHeightDp", "Высота трапеции ресурсов", HudTunerTab.TOP, 28f, 140f, 1f,
            { it.resTrapezoidHeightDp }, { c, v -> c.copy(resTrapezoidHeightDp = v) }),
        p("resIconSizeDp", "Размер иконок ресурсов", HudTunerTab.TOP, 12f, 120f, 1f,
            { it.resIconSizeDp }, { c, v -> c.copy(resIconSizeDp = v) }),
        p("resSigmaSizeDp", "Размер значка Σ", HudTunerTab.TOP, 12f, 120f, 1f,
            { it.resSigmaSizeDp }, { c, v -> c.copy(resSigmaSizeDp = v) }),
        p("topButtonsSizeDp", "Размер правых кнопок", HudTunerTab.TOP, 12f, 120f, 1f,
            { it.topButtonsSizeDp }, { c, v -> c.copy(topButtonsSizeDp = v) }),
        p("topButtonsGapDp", "Зазор правых кнопок", HudTunerTab.TOP, 2f, 12f, 1f,
            { it.topButtonsGapDp }, { c, v -> c.copy(topButtonsGapDp = v) }),
        p("profileOffsetX", "Сдвиг X профиля", HudTunerTab.TOP, -250f, 250f, 1f,
            { it.profileOffsetX }, { c, v -> c.copy(profileOffsetX = v) }),
        p("profileOffsetY", "Сдвиг Y профиля", HudTunerTab.TOP, -250f, 250f, 1f,
            { it.profileOffsetY }, { c, v -> c.copy(profileOffsetY = v) }),
        p("resOffsetX", "Сдвиг X ресурсов", HudTunerTab.TOP, -250f, 250f, 1f,
            { it.resOffsetX }, { c, v -> c.copy(resOffsetX = v) }),
        p("resOffsetY", "Сдвиг Y ресурсов", HudTunerTab.TOP, -250f, 250f, 1f,
            { it.resOffsetY }, { c, v -> c.copy(resOffsetY = v) }),
        p("topButtonsOffsetX", "Сдвиг X кнопок верха", HudTunerTab.TOP, -250f, 250f, 1f,
            { it.topButtonsOffsetX }, { c, v -> c.copy(topButtonsOffsetX = v) }),
        p("topButtonsOffsetY", "Сдвиг Y кнопок верха", HudTunerTab.TOP, -250f, 250f, 1f,
            { it.topButtonsOffsetY }, { c, v -> c.copy(topButtonsOffsetY = v) }),

        // ---------- ДОК ----------
        p("bottomMarginDp", "Отступ дока снизу", HudTunerTab.DOCK, 0f, 120f, 1f,
            { it.bottomMarginDp }, { c, v -> c.copy(bottomMarginDp = v) }),
        p("dockHeightDp", "Высота дока", HudTunerTab.DOCK, 28f, 140f, 1f,
            { it.dockHeightDp }, { c, v -> c.copy(dockHeightDp = v) }),
        p("dockOrbSizeDp", "Размер центрального шара", HudTunerTab.DOCK, 12f, 150f, 1f,
            { it.dockOrbSizeDp }, { c, v -> c.copy(dockOrbSizeDp = v) }),
        p("dockOrbLiftDp", "Подъём шара", HudTunerTab.DOCK, -60f, 60f, 1f,
            { it.dockOrbLiftDp }, { c, v -> c.copy(dockOrbLiftDp = v) }),
        p("dockOrbLabelGapDp", "Отступ подписи шара", HudTunerTab.DOCK, 0f, 60f, 1f,
            { it.dockOrbLabelGapDp }, { c, v -> c.copy(dockOrbLabelGapDp = v) }),
        p("dockWingWidthDp", "Ширина боковых крыльев", HudTunerTab.DOCK, 60f, 520f, 2f,
            { it.dockWingWidthDp }, { c, v -> c.copy(dockWingWidthDp = v) }),
        p("dockWingHeightDp", "Высота боковых крыльев", HudTunerTab.DOCK, 24f, 140f, 1f,
            { it.dockWingHeightDp }, { c, v -> c.copy(dockWingHeightDp = v) }),
        p("dockWingIconSizeDp", "Иконки в крыльях", HudTunerTab.DOCK, 12f, 120f, 1f,
            { it.dockWingIconSizeDp }, { c, v -> c.copy(dockWingIconSizeDp = v) }),
        p("opsChipWidthDp", "Ширина ОПЕРАЦИИ", HudTunerTab.DOCK, 60f, 520f, 4f,
            { it.opsChipWidthDp }, { c, v -> c.copy(opsChipWidthDp = v) }),
        p("opsChipHeightDp", "Высота ОПЕРАЦИИ", HudTunerTab.DOCK, 24f, 140f, 1f,
            { it.opsChipHeightDp }, { c, v -> c.copy(opsChipHeightDp = v) }),
        p("fleetCardWidthDp", "Ширина карточки ФЛОТ", HudTunerTab.DOCK, 60f, 520f, 2f,
            { it.fleetCardWidthDp }, { c, v -> c.copy(fleetCardWidthDp = v) }),
        p("fleetCardHeightDp", "Высота карточки ФЛОТ", HudTunerTab.DOCK, 24f, 140f, 1f,
            { it.fleetCardHeightDp }, { c, v -> c.copy(fleetCardHeightDp = v) }),
        p("opsOffsetX", "Сдвиг X операций", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.opsOffsetX }, { c, v -> c.copy(opsOffsetX = v) }),
        p("opsOffsetY", "Сдвиг Y операций", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.opsOffsetY }, { c, v -> c.copy(opsOffsetY = v) }),
        p("fleetOffsetX", "Сдвиг X карточки ФЛОТ", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.fleetOffsetX }, { c, v -> c.copy(fleetOffsetX = v) }),
        p("fleetOffsetY", "Сдвиг Y карточки ФЛОТ", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.fleetOffsetY }, { c, v -> c.copy(fleetOffsetY = v) }),
        p("dockOffsetX", "Сдвиг X дока", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.dockOffsetX }, { c, v -> c.copy(dockOffsetX = v) }),
        p("dockOffsetY", "Сдвиг Y дока", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.dockOffsetY }, { c, v -> c.copy(dockOffsetY = v) }),
        p("dockOrbOffsetX", "Сдвиг X шара дока", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.dockOrbOffsetX }, { c, v -> c.copy(dockOrbOffsetX = v) }),
        p("dockOrbOffsetY", "Сдвиг Y шара дока", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.dockOrbOffsetY }, { c, v -> c.copy(dockOrbOffsetY = v) }),
        p("dockLeftWingOffsetX", "Сдвиг X левого крыла", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.dockLeftWingOffsetX }, { c, v -> c.copy(dockLeftWingOffsetX = v) }),
        p("dockLeftWingOffsetY", "Сдвиг Y левого крыла", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.dockLeftWingOffsetY }, { c, v -> c.copy(dockLeftWingOffsetY = v) }),
        p("dockRightWingOffsetX", "Сдвиг X правого крыла", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.dockRightWingOffsetX }, { c, v -> c.copy(dockRightWingOffsetX = v) }),
        p("dockRightWingOffsetY", "Сдвиг Y правого крыла", HudTunerTab.DOCK, -250f, 250f, 1f,
            { it.dockRightWingOffsetY }, { c, v -> c.copy(dockRightWingOffsetY = v) }),
        p("dockLeftWingScale", "Масштаб левого крыла", HudTunerTab.DOCK, 0.40f, 2.50f, 0.05f,
            { it.dockLeftWingScale }, { c, v -> c.copy(dockLeftWingScale = v) }),
        p("dockRightWingScale", "Масштаб правого крыла", HudTunerTab.DOCK, 0.40f, 2.50f, 0.05f,
            { it.dockRightWingScale }, { c, v -> c.copy(dockRightWingScale = v) }),
        p("dockWingGapDp", "Зазор крыльев", HudTunerTab.DOCK, -40f, 80f, 1f,
            { it.dockWingGapDp }, { c, v -> c.copy(dockWingGapDp = v) }),
        p("dockOrbScale", "Масштаб шара", HudTunerTab.DOCK, 0.5f, 2.0f, 0.05f,
            { it.dockOrbScale }, { c, v -> c.copy(dockOrbScale = v) }),
        p("dockWingScale", "Масштаб крыльев", HudTunerTab.DOCK, 0.5f, 2.0f, 0.05f,
            { it.dockWingScale }, { c, v -> c.copy(dockWingScale = v) }),

        // ---------- ДЕКОР ----------
        p("visorEnabled", "Рамка визора", HudTunerTab.DECOR, 0f, 1f, 1f,
            { if (it.visorEnabled) 1f else 0f },
            { c, v -> c.copy(visorEnabled = v >= 0.5f) }, toggle = true),
        p("visorAlpha", "Прозрачность визора", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.visorAlpha }, { c, v -> c.copy(visorAlpha = v) }),
        p("visorStrokeDp", "Толщина контура визора", HudTunerTab.DECOR, 0f, 6f, 0.1f,
            { it.visorStrokeDp }, { c, v -> c.copy(visorStrokeDp = v) }),
        p("visorRailWidthDp", "Ширина боковых рейлов", HudTunerTab.DECOR, 0f, 40f, 1f,
            { it.visorRailWidthDp }, { c, v -> c.copy(visorRailWidthDp = v) }),
        p("visorRailAlpha", "Прозрачность рейлов", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.visorRailAlpha }, { c, v -> c.copy(visorRailAlpha = v) }),
        p("visorRailMarginDp", "Отступ рейлов", HudTunerTab.DECOR, 0f, 60f, 1f,
            { it.visorRailMarginDp }, { c, v -> c.copy(visorRailMarginDp = v) }),
        p("trapezoidGlowAlpha", "Свечение трапеций", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.trapezoidGlowAlpha }, { c, v -> c.copy(trapezoidGlowAlpha = v) }),
        p("panelBorderAlpha", "Яркость рамок панелей", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.panelBorderAlpha }, { c, v -> c.copy(panelBorderAlpha = v) }),
        p("panelBgAlpha", "Плотность фона панелей", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.panelBgAlpha }, { c, v -> c.copy(panelBgAlpha = v) }),
        p("hudButtonBorderAlpha", "Рамки кнопок внутри HUD", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.hudButtonBorderAlpha }, { c, v -> c.copy(hudButtonBorderAlpha = v) }),

        // ---------- МЕНЮ ----------
        p("planetDrawerWidthFraction", "Ширина панели БАЗЫ", HudTunerTab.MENU, 0.30f, 0.56f, 0.01f,
            { it.planetDrawerWidthFraction }, { c, v -> c.copy(planetDrawerWidthFraction = v) }),
        p("planetDrawerPaddingDp", "Отступ внутри панели", HudTunerTab.MENU, 0f, 60f, 1f,
            { it.planetDrawerPaddingDp }, { c, v -> c.copy(planetDrawerPaddingDp = v) }),
        p("planetDrawerTopOffsetDp", "Отступ панели сверху", HudTunerTab.MENU, 0f, 200f, 1f,
            { it.planetDrawerTopOffsetDp }, { c, v -> c.copy(planetDrawerTopOffsetDp = v) }),
        p("planetDrawerBottomOffsetDp", "Отступ панели снизу", HudTunerTab.MENU, 0f, 200f, 1f,
            { it.planetDrawerBottomOffsetDp }, { c, v -> c.copy(planetDrawerBottomOffsetDp = v) }),
        p("drawerRowHeightDp", "Высота строки панели", HudTunerTab.MENU, 20f, 140f, 1f,
            { it.drawerRowHeightDp }, { c, v -> c.copy(drawerRowHeightDp = v) }),
        p("drawerCardRadiusDp", "Радиус карточек", HudTunerTab.MENU, 0f, 48f, 1f,
            { it.drawerCardRadiusDp }, { c, v -> c.copy(drawerCardRadiusDp = v) }),
        p("modalWidthFraction", "Ширина модальных окон", HudTunerTab.MENU, 0.40f, 1f, 0.01f,
            { it.modalWidthFraction }, { c, v -> c.copy(modalWidthFraction = v) }),
        p("planetDrawerOffsetX", "Сдвиг X панели БАЗЫ", HudTunerTab.MENU, -250f, 250f, 1f,
            { it.planetDrawerOffsetX }, { c, v -> c.copy(planetDrawerOffsetX = v) }),
        p("planetDrawerOffsetY", "Сдвиг Y панели БАЗЫ", HudTunerTab.MENU, -250f, 250f, 1f,
            { it.planetDrawerOffsetY }, { c, v -> c.copy(planetDrawerOffsetY = v) }),
        p("prologueOffsetX", "Сдвиг X ПРОЛОГ", HudTunerTab.MENU, -250f, 250f, 1f,
            { it.prologueOffsetX }, { c, v -> c.copy(prologueOffsetX = v) }),
        p("prologueOffsetY", "Сдвиг Y ПРОЛОГ", HudTunerTab.MENU, -250f, 250f, 1f,
            { it.prologueOffsetY }, { c, v -> c.copy(prologueOffsetY = v) }),
        p("prologueScale", "Масштаб ПРОЛОГ", HudTunerTab.MENU, 0.5f, 2.0f, 0.05f,
            { it.prologueScale }, { c, v -> c.copy(prologueScale = v) }),
        p("warpBeaconOffsetX", "Сдвиг X ВАРП-МАЯК", HudTunerTab.MENU, -250f, 250f, 1f,
            { it.warpBeaconOffsetX }, { c, v -> c.copy(warpBeaconOffsetX = v) }),
        p("warpBeaconOffsetY", "Сдвиг Y ВАРП-МАЯК", HudTunerTab.MENU, -250f, 250f, 1f,
            { it.warpBeaconOffsetY }, { c, v -> c.copy(warpBeaconOffsetY = v) }),
        p("warpBeaconScale", "Масштаб ВАРП-МАЯК", HudTunerTab.MENU, 0.5f, 2.0f, 0.05f,
            { it.warpBeaconScale }, { c, v -> c.copy(warpBeaconScale = v) }),
        p("modalOffsetX", "Сдвиг X модальных окон", HudTunerTab.MENU, -250f, 250f, 1f,
            { it.modalOffsetX }, { c, v -> c.copy(modalOffsetX = v) }),
        p("modalOffsetY", "Сдвиг Y модальных окон", HudTunerTab.MENU, -250f, 250f, 1f,
            { it.modalOffsetY }, { c, v -> c.copy(modalOffsetY = v) }),
        p("modalWidthScale", "Масштаб ширины модальных окон", HudTunerTab.MENU, 0.5f, 2.0f, 0.05f,
            { it.modalWidthScale }, { c, v -> c.copy(modalWidthScale = v) }),
        p("modalHeightScale", "Масштаб высоты модальных окон", HudTunerTab.MENU, 0.5f, 2.0f, 0.05f,
            { it.modalHeightScale }, { c, v -> c.copy(modalHeightScale = v) }),

        // ---------- ТЕКСТ ----------
        p("hudLabelTextScale", "Масштаб подписей HUD", HudTunerTab.TEXT, 0.4f, 2.5f, 0.05f,
            { it.hudLabelTextScale }, { c, v -> c.copy(hudLabelTextScale = v) }),
        p("resValueTextScale", "Масштаб чисел ресурсов", HudTunerTab.TEXT, 0.4f, 2.5f, 0.05f,
            { it.resValueTextScale }, { c, v -> c.copy(resValueTextScale = v) }),
        p("profileTextScale", "Масштаб текста профиля", HudTunerTab.TEXT, 0.4f, 2.5f, 0.05f,
            { it.profileTextScale }, { c, v -> c.copy(profileTextScale = v) }),
        p("panelTitleTextScale", "Масштаб заголовков", HudTunerTab.TEXT, 0.4f, 2.5f, 0.05f,
            { it.panelTitleTextScale }, { c, v -> c.copy(panelTitleTextScale = v) }),
        p("panelBodyTextScale", "Масштаб основного текста", HudTunerTab.TEXT, 0.4f, 2.5f, 0.05f,
            { it.panelBodyTextScale }, { c, v -> c.copy(panelBodyTextScale = v) }),
        p("mapLabelTextScale", "Масштаб подписей карты", HudTunerTab.TEXT, 0.4f, 2.5f, 0.05f,
            { it.mapLabelTextScale }, { c, v -> c.copy(mapLabelTextScale = v) }),

        // ---------- 3D БАЗА ----------
        p("baseCameraDistanceR", "Дистанция камеры", HudTunerTab.BASE3D, 1.4f, 6.0f, 0.05f,
            { it.baseCameraDistanceR }, { c, v -> c.copy(baseCameraDistanceR = v) }),
        p("basePlanetOffsetX", "Смещение планеты", HudTunerTab.BASE3D, -1.5f, 1.5f, 0.02f,
            { it.basePlanetOffsetX }, { c, v -> c.copy(basePlanetOffsetX = v) }),
        p("basePlanetScale", "Масштаб планеты", HudTunerTab.BASE3D, 0.4f, 2.5f, 0.02f,
            { it.basePlanetScale }, { c, v -> c.copy(basePlanetScale = v) }),
        p("baseLightAzimuthDeg", "Азимут света", HudTunerTab.BASE3D, -180f, 180f, 2f,
            { it.baseLightAzimuthDeg }, { c, v -> c.copy(baseLightAzimuthDeg = v) }),
        p("baseLightElevationDeg", "Высота света", HudTunerTab.BASE3D, -85f, 85f, 2f,
            { it.baseLightElevationDeg }, { c, v -> c.copy(baseLightElevationDeg = v) }),
        p("baseAmbient", "Общая подсветка", HudTunerTab.BASE3D, 0.02f, 0.8f, 0.01f,
            { it.baseAmbient }, { c, v -> c.copy(baseAmbient = v) }),
        p("basePinScale", "Размер пинов построек", HudTunerTab.BASE3D, 0.4f, 2.5f, 0.05f,
            { it.basePinScale }, { c, v -> c.copy(basePinScale = v) }),

        // ---------- 3D СИСТЕМА ----------
        p("systemOrbitScale", "Масштаб орбит", HudTunerTab.SYSTEM3D, 0.3f, 3f, 0.02f,
            { it.systemOrbitScale }, { c, v -> c.copy(systemOrbitScale = v) }),
        p("systemOrbitStepCompression", "Сжатие шага орбит", HudTunerTab.SYSTEM3D, 0.3f, 1.5f, 0.01f,
            { it.systemOrbitStepCompression }, { c, v -> c.copy(systemOrbitStepCompression = v) }),
        p("systemPlanetScale", "Масштаб планет", HudTunerTab.SYSTEM3D, 0.4f, 2.5f, 0.05f,
            { it.systemPlanetScale }, { c, v -> c.copy(systemPlanetScale = v) }),
        p("systemStarScale", "Масштаб звезды", HudTunerTab.SYSTEM3D, 0.4f, 2.5f, 0.02f,
            { it.systemStarScale }, { c, v -> c.copy(systemStarScale = v) }),
        p("systemCameraPitchDeg", "Наклон камеры", HudTunerTab.SYSTEM3D, 10f, 89f, 1f,
            { it.systemCameraPitchDeg }, { c, v -> c.copy(systemCameraPitchDeg = v) }),
        p("systemCameraDistance", "Дистанция обзора", HudTunerTab.SYSTEM3D, 0.4f, 4f, 0.02f,
            { it.systemCameraDistance }, { c, v -> c.copy(systemCameraDistance = v) }),
        p("systemCameraMinZoom", "Ближний зум", HudTunerTab.SYSTEM3D, 0.4f, 10f, 0.05f,
            { it.systemCameraMinZoom }, { c, v -> c.copy(systemCameraMinZoom = v) }),
        p("systemCameraMaxZoom", "Дальний зум", HudTunerTab.SYSTEM3D, 4f, 60f, 0.5f,
            { it.systemCameraMaxZoom }, { c, v -> c.copy(systemCameraMaxZoom = v) }),
        p("systemOrbitSpeedMultiplier", "Скорость орбит", HudTunerTab.SYSTEM3D, 0f, 6f, 0.05f,
            { it.systemOrbitSpeedMultiplier }, { c, v -> c.copy(systemOrbitSpeedMultiplier = v) }),

        // ---------- ГАЛАКТИКА ----------
        p("galaxyTabsTopOffsetDp", "Отступ вкладок сверху", HudTunerTab.GALAXY, -120f, 240f, 2f,
            { it.galaxyTabsTopOffsetDp }, { c, v -> c.copy(galaxyTabsTopOffsetDp = v) }),
        p("galaxyTabsScale", "Масштаб вкладок", HudTunerTab.GALAXY, 0.4f, 2.5f, 0.05f,
            { it.galaxyTabsScale }, { c, v -> c.copy(galaxyTabsScale = v) }),
        p("galaxyNodeScale", "Размер звёздных узлов", HudTunerTab.GALAXY, 0.4f, 2.5f, 0.05f,
            { it.galaxyNodeScale }, { c, v -> c.copy(galaxyNodeScale = v) }),
        p("galaxyLabelScale", "Масштаб подписей сектора", HudTunerTab.GALAXY, 0.4f, 2.5f, 0.05f,
            { it.galaxyLabelScale }, { c, v -> c.copy(galaxyLabelScale = v) }),
        p("galaxyBorderAlpha", "Яркость границ", HudTunerTab.GALAXY, 0f, 1f, 0.02f,
            { it.galaxyBorderAlpha }, { c, v -> c.copy(galaxyBorderAlpha = v) }),
        p("galaxyLineAlpha", "Яркость линий маршрутов", HudTunerTab.GALAXY, 0f, 1f, 0.02f,
            { it.galaxyLineAlpha }, { c, v -> c.copy(galaxyLineAlpha = v) }),
        p("galaxyTabsOffsetX", "Сдвиг X вкладок галактики", HudTunerTab.GALAXY, -250f, 250f, 1f,
            { it.galaxyTabsOffsetX }, { c, v -> c.copy(galaxyTabsOffsetX = v) }),
        p("galaxyTabsOffsetY", "Сдвиг Y вкладок галактики", HudTunerTab.GALAXY, -250f, 250f, 1f,
            { it.galaxyTabsOffsetY }, { c, v -> c.copy(galaxyTabsOffsetY = v) }),
    )

    fun paramsFor(tab: HudTunerTab): List<HudTunerParam> = catalog.filter { it.tab == tab }
}

/**
 * [V44] Сохранение тюнера в `SharedPreferences`.
 *
 * Хранится одна строка `ключ=значение;…`: `@Serializable`-сейвы игры и
 * `HudWidgets.kt` (LEGACY) не меняются.
 */
object HudTunerPrefs {
    private const val PREFS = "void_alliances_hud"
    private const val KEY_CONFIG = "hud_tuner_config"
    private const val KEY_ENABLED = "hud_tuner_enabled"
    private const val KEY_DEFAULTS_VERSION = "hud_tuner_defaults_version"

    /**
     * [V70b] Версия дефолтов тюнера. Сбрасывает легаси-перекос крыльев дока
     * (`iconOffsetX/Y`, `textOffsetY`, `iconScale`), чтобы слайдеры Инспектора
     * и выравнивание крыльев работали с чистого дефолта без ручной чистки.
     */
    const val DEFAULTS_VERSION = 16

    fun load(context: Context): HudTunerConfig {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedVersion = prefs.getInt(KEY_DEFAULTS_VERSION, 0)
        if (storedVersion < DEFAULTS_VERSION) {
            // Старый конфиг несовместим с новыми дефолтами: чистим один раз.
            prefs.edit()
                .putInt(KEY_DEFAULTS_VERSION, DEFAULTS_VERSION)
                .remove(KEY_CONFIG)
                .apply()
            return HudTunerConfig.DEFAULT
        }
        val raw = prefs.getString(KEY_CONFIG, null) ?: return HudTunerConfig.DEFAULT
        val map = raw.split(';').mapNotNull { entry ->
            val parts = entry.split('=')
            if (parts.size != 2) return@mapNotNull null
            val value = parts[1].toFloatOrNull() ?: return@mapNotNull null
            parts[0] to value
        }.toMap()
        return HudTunerConfig.fromValueMap(map)
    }

    fun save(context: Context, config: HudTunerConfig) {
        val raw = config.toValueMap().entries.joinToString(";") { (key, value) ->
            String.format(Locale.US, "%s=%.4f", key, value)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONFIG, raw)
            .putInt(KEY_DEFAULTS_VERSION, DEFAULTS_VERSION)
            .apply()
    }

    fun loadEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun saveEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}

/** Конфиг тюнера для всех слоёв HUD, меню и 3D. */
val LocalHudTuner = staticCompositionLocalOf { HudTunerConfig() }

/** Колбэк обновления конфига тюнера из любого слоя HUD (drag-режим). */
val LocalHudTunerUpdate = staticCompositionLocalOf<(HudTunerConfig) -> Unit> { {} }
