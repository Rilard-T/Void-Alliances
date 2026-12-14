package com.voidalliances.app.ui.hud

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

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
@Immutable
data class HudTunerConfig(
    // ---------- 1. ВЕРХ: верхний бар и отступы ----------
    val safeLeftDp: Float = 14f,
    val safeRightDp: Float = 14f,
    val topMarginDp: Float = 8f,
    val topBarHeightDp: Float = 52f,
    val profileWidthDp: Float = 200f,
    val profileScale: Float = 1f,
    val resTrapezoidMinWidthDp: Float = 330f,
    val resTrapezoidHeightDp: Float = 52f,
    val resIconSizeDp: Float = 18f,
    val resSigmaSizeDp: Float = 24f,
    val topButtonsSizeDp: Float = 46f,
    val topButtonsGapDp: Float = 3f,

    // ---------- 2. ДОК: нижний док и нижние модули ----------
    val bottomMarginDp: Float = 8f,
    val dockHeightDp: Float = 64f,
    val dockOrbSizeDp: Float = 58f,
    val dockOrbLiftDp: Float = 12f,
    val dockOrbLabelGapDp: Float = 4f,
    val dockWingWidthDp: Float = 84f,
    val dockWingHeightDp: Float = 46f,
    val dockWingIconSizeDp: Float = 22f,
    val opsChipWidthDp: Float = 150f,
    val opsChipHeightDp: Float = 38f,
    val fleetCardWidthDp: Float = 96f,
    val fleetCardHeightDp: Float = 56f,

    // ---------- 3. ДЕКОР: визор, рамки, рейлы, свечение ----------
    val visorEnabled: Boolean = true,
    val visorAlpha: Float = 0.65f,
    val visorBorderWidthDp: Float = 1f,
    val visorRailWidthDp: Float = 8f,
    val visorRailAlpha: Float = 0.70f,
    val visorRailMarginDp: Float = 4f,
    val trapezoidGlowAlpha: Float = 0.30f,
    val panelBorderAlpha: Float = 1f,
    val panelBgAlpha: Float = 1f,

    // ---------- 4. МЕНЮ: панель БАЗЫ, шторки, модалки ----------
    val planetDrawerWidthFraction: Float = 0.42f,
    val planetDrawerPaddingDp: Float = 14f,
    val planetDrawerTopOffsetDp: Float = 8f,
    val planetDrawerBottomOffsetDp: Float = 8f,
    val drawerRowHeightDp: Float = 40f,
    val drawerCardRadiusDp: Float = 6f,
    val modalWidthFraction: Float = 0.92f,

    // ---------- 5. ТЕКСТ: все текстовые модули HUD и меню ----------
    val hudLabelTextScale: Float = 1f,
    val resValueTextScale: Float = 1f,
    val profileTextScale: Float = 1f,
    val panelTitleTextScale: Float = 1f,
    val panelBodyTextScale: Float = 1f,
    val mapLabelTextScale: Float = 1f,

    // ---------- 6. 3D БАЗА: камера и планета ----------
    val baseCameraDistanceR: Float = 3.3f,
    val basePlanetOffsetX: Float = 0f,
    val basePlanetScale: Float = 1f,
    val baseLightAzimuthDeg: Float = -40f,
    val baseLightElevationDeg: Float = 25f,
    val baseAmbient: Float = 0.14f,
    val basePinScale: Float = 1f,

    // ---------- 7. 3D СИСТЕМА: карта системы по GoF:A ----------
    val systemOrbitScale: Float = 1f,
    val systemOrbitStepCompression: Float = 0.75f,
    val systemPlanetScale: Float = 2.3f,
    val systemStarScale: Float = 1f,
    val systemCameraPitchDeg: Float = 43f,
    val systemCameraDistance: Float = 1.35f,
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
) {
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
    fun toValueMap(): Map<String, Float> =
        HudTunerSpec.catalog.associate { it.key to it.get(this) }

    companion object {
        val DEFAULT = HudTunerConfig()

        /** Собрать конфиг из плоской карты: неизвестные ключи игнорируются. */
        fun fromValueMap(map: Map<String, Float>): HudTunerConfig {
            var cfg = DEFAULT
            HudTunerSpec.catalog.forEach { param ->
                val raw = map[param.key] ?: return@forEach
                if (!raw.isFinite()) return@forEach
                cfg = param.set(cfg, raw)
            }
            return cfg
        }

        /** JSON всего конфига: плоский объект с группами-комментариями. */
        fun toJson(config: HudTunerConfig): String {
            val sb = StringBuilder("{\n")
            var lastTab: HudTunerTab? = null
            HudTunerSpec.catalog.forEachIndexed { index, param ->
                if (param.tab != lastTab) {
                    lastTab = param.tab
                    sb.append("  // ").append(param.tab.title).append('\n')
                }
                sb.append("  \"").append(param.key).append("\": ")
                    .append(String.format(Locale.US, "%.4f", param.get(config)))
                if (index != HudTunerSpec.catalog.lastIndex) sb.append(',')
                sb.append('\n')
            }
            sb.append("}\n")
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
 * Описание одного параметра: имя, группа, диапазон, шаг и доступ к полю.
 * Один список питает и UI, и JSON, и `SharedPreferences`.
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

    val catalog: List<HudTunerParam> = listOf(
        // ---------- ВЕРХ ----------
        p("safeLeftDp", "safeLeftDp", HudTunerTab.TOP, 0f, 48f, 1f,
            { it.safeLeftDp }, { c, v -> c.copy(safeLeftDp = v) }),
        p("safeRightDp", "safeRightDp", HudTunerTab.TOP, 0f, 48f, 1f,
            { it.safeRightDp }, { c, v -> c.copy(safeRightDp = v) }),
        p("topMarginDp", "topMarginDp", HudTunerTab.TOP, 0f, 40f, 1f,
            { it.topMarginDp }, { c, v -> c.copy(topMarginDp = v) }),
        p("topBarHeightDp", "topBarHeightDp", HudTunerTab.TOP, 32f, 88f, 1f,
            { it.topBarHeightDp }, { c, v -> c.copy(topBarHeightDp = v) }),
        p("profileWidthDp", "profileWidthDp", HudTunerTab.TOP, 120f, 320f, 2f,
            { it.profileWidthDp }, { c, v -> c.copy(profileWidthDp = v) }),
        p("profileScale", "profileScale", HudTunerTab.TOP, 0.6f, 1.6f, 0.02f,
            { it.profileScale }, { c, v -> c.copy(profileScale = v) }),
        p("resTrapezoidMinWidthDp", "resMinWidthDp", HudTunerTab.TOP, 200f, 560f, 5f,
            { it.resTrapezoidMinWidthDp }, { c, v -> c.copy(resTrapezoidMinWidthDp = v) }),
        p("resTrapezoidHeightDp", "resHeightDp", HudTunerTab.TOP, 32f, 88f, 1f,
            { it.resTrapezoidHeightDp }, { c, v -> c.copy(resTrapezoidHeightDp = v) }),
        p("resIconSizeDp", "resIconSizeDp", HudTunerTab.TOP, 10f, 36f, 1f,
            { it.resIconSizeDp }, { c, v -> c.copy(resIconSizeDp = v) }),
        p("resSigmaSizeDp", "resSigmaSizeDp", HudTunerTab.TOP, 12f, 40f, 1f,
            { it.resSigmaSizeDp }, { c, v -> c.copy(resSigmaSizeDp = v) }),
        p("topButtonsSizeDp", "topButtonsSizeDp", HudTunerTab.TOP, 28f, 72f, 1f,
            { it.topButtonsSizeDp }, { c, v -> c.copy(topButtonsSizeDp = v) }),
        p("topButtonsGapDp", "topButtonsGapDp", HudTunerTab.TOP, 0f, 16f, 1f,
            { it.topButtonsGapDp }, { c, v -> c.copy(topButtonsGapDp = v) }),

        // ---------- ДОК ----------
        p("bottomMarginDp", "bottomMarginDp", HudTunerTab.DOCK, 0f, 40f, 1f,
            { it.bottomMarginDp }, { c, v -> c.copy(bottomMarginDp = v) }),
        p("dockHeightDp", "dockHeightDp", HudTunerTab.DOCK, 44f, 104f, 1f,
            { it.dockHeightDp }, { c, v -> c.copy(dockHeightDp = v) }),
        p("dockOrbSizeDp", "dockOrbSizeDp", HudTunerTab.DOCK, 36f, 96f, 1f,
            { it.dockOrbSizeDp }, { c, v -> c.copy(dockOrbSizeDp = v) }),
        p("dockOrbLiftDp", "dockOrbLiftDp", HudTunerTab.DOCK, -24f, 30f, 1f,
            { it.dockOrbLiftDp }, { c, v -> c.copy(dockOrbLiftDp = v) }),
        p("dockOrbLabelGapDp", "orbLabelGapDp", HudTunerTab.DOCK, 0f, 16f, 1f,
            { it.dockOrbLabelGapDp }, { c, v -> c.copy(dockOrbLabelGapDp = v) }),
        p("dockWingWidthDp", "dockWingWidthDp", HudTunerTab.DOCK, 56f, 160f, 2f,
            { it.dockWingWidthDp }, { c, v -> c.copy(dockWingWidthDp = v) }),
        p("dockWingHeightDp", "dockWingHeightDp", HudTunerTab.DOCK, 30f, 80f, 1f,
            { it.dockWingHeightDp }, { c, v -> c.copy(dockWingHeightDp = v) }),
        p("dockWingIconSizeDp", "dockWingIconSizeDp", HudTunerTab.DOCK, 12f, 40f, 1f,
            { it.dockWingIconSizeDp }, { c, v -> c.copy(dockWingIconSizeDp = v) }),
        p("opsChipWidthDp", "opsChipWidthDp", HudTunerTab.DOCK, 90f, 320f, 4f,
            { it.opsChipWidthDp }, { c, v -> c.copy(opsChipWidthDp = v) }),
        p("opsChipHeightDp", "opsChipHeightDp", HudTunerTab.DOCK, 24f, 60f, 1f,
            { it.opsChipHeightDp }, { c, v -> c.copy(opsChipHeightDp = v) }),
        p("fleetCardWidthDp", "fleetCardWidthDp", HudTunerTab.DOCK, 64f, 180f, 2f,
            { it.fleetCardWidthDp }, { c, v -> c.copy(fleetCardWidthDp = v) }),
        p("fleetCardHeightDp", "fleetCardHeightDp", HudTunerTab.DOCK, 36f, 100f, 1f,
            { it.fleetCardHeightDp }, { c, v -> c.copy(fleetCardHeightDp = v) }),

        // ---------- ДЕКОР ----------
        p("visorEnabled", "visorEnabled", HudTunerTab.DECOR, 0f, 1f, 1f,
            { if (it.visorEnabled) 1f else 0f },
            { c, v -> c.copy(visorEnabled = v >= 0.5f) }, toggle = true),
        p("visorAlpha", "visorAlpha", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.visorAlpha }, { c, v -> c.copy(visorAlpha = v) }),
        p("visorBorderWidthDp", "visorBorderWidthDp", HudTunerTab.DECOR, 0f, 4f, 0.5f,
            { it.visorBorderWidthDp }, { c, v -> c.copy(visorBorderWidthDp = v) }),
        p("visorRailWidthDp", "visorRailWidthDp", HudTunerTab.DECOR, 0f, 24f, 1f,
            { it.visorRailWidthDp }, { c, v -> c.copy(visorRailWidthDp = v) }),
        p("visorRailAlpha", "visorRailAlpha", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.visorRailAlpha }, { c, v -> c.copy(visorRailAlpha = v) }),
        p("visorRailMarginDp", "visorRailMarginDp", HudTunerTab.DECOR, 0f, 24f, 1f,
            { it.visorRailMarginDp }, { c, v -> c.copy(visorRailMarginDp = v) }),
        p("trapezoidGlowAlpha", "trapezoidGlowAlpha", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.trapezoidGlowAlpha }, { c, v -> c.copy(trapezoidGlowAlpha = v) }),
        p("panelBorderAlpha", "panelBorderAlpha", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.panelBorderAlpha }, { c, v -> c.copy(panelBorderAlpha = v) }),
        p("panelBgAlpha", "panelBgAlpha", HudTunerTab.DECOR, 0f, 1f, 0.02f,
            { it.panelBgAlpha }, { c, v -> c.copy(panelBgAlpha = v) }),

        // ---------- МЕНЮ ----------
        p("planetDrawerWidthFraction", "planetDrawerWidthFraction", HudTunerTab.MENU, 0.32f, 0.52f, 0.01f,
            { it.planetDrawerWidthFraction }, { c, v -> c.copy(planetDrawerWidthFraction = v) }),
        p("planetDrawerPaddingDp", "planetDrawerPaddingDp", HudTunerTab.MENU, 4f, 32f, 1f,
            { it.planetDrawerPaddingDp }, { c, v -> c.copy(planetDrawerPaddingDp = v) }),
        p("planetDrawerTopOffsetDp", "planetDrawerTopOffsetDp", HudTunerTab.MENU, 0f, 80f, 1f,
            { it.planetDrawerTopOffsetDp }, { c, v -> c.copy(planetDrawerTopOffsetDp = v) }),
        p("planetDrawerBottomOffsetDp", "planetDrawerBottomOffsetDp", HudTunerTab.MENU, 0f, 80f, 1f,
            { it.planetDrawerBottomOffsetDp }, { c, v -> c.copy(planetDrawerBottomOffsetDp = v) }),
        p("drawerRowHeightDp", "drawerRowHeightDp", HudTunerTab.MENU, 24f, 72f, 1f,
            { it.drawerRowHeightDp }, { c, v -> c.copy(drawerRowHeightDp = v) }),
        p("drawerCardRadiusDp", "drawerCardRadiusDp", HudTunerTab.MENU, 0f, 20f, 1f,
            { it.drawerCardRadiusDp }, { c, v -> c.copy(drawerCardRadiusDp = v) }),
        p("modalWidthFraction", "modalWidthFraction", HudTunerTab.MENU, 0.6f, 1f, 0.01f,
            { it.modalWidthFraction }, { c, v -> c.copy(modalWidthFraction = v) }),

        // ---------- ТЕКСТ ----------
        p("hudLabelTextScale", "hudLabelTextScale", HudTunerTab.TEXT, 0.6f, 2f, 0.05f,
            { it.hudLabelTextScale }, { c, v -> c.copy(hudLabelTextScale = v) }),
        p("resValueTextScale", "resValueTextScale", HudTunerTab.TEXT, 0.6f, 2f, 0.05f,
            { it.resValueTextScale }, { c, v -> c.copy(resValueTextScale = v) }),
        p("profileTextScale", "profileTextScale", HudTunerTab.TEXT, 0.6f, 2f, 0.05f,
            { it.profileTextScale }, { c, v -> c.copy(profileTextScale = v) }),
        p("panelTitleTextScale", "panelTitleTextScale", HudTunerTab.TEXT, 0.6f, 2f, 0.05f,
            { it.panelTitleTextScale }, { c, v -> c.copy(panelTitleTextScale = v) }),
        p("panelBodyTextScale", "panelBodyTextScale", HudTunerTab.TEXT, 0.6f, 2f, 0.05f,
            { it.panelBodyTextScale }, { c, v -> c.copy(panelBodyTextScale = v) }),
        p("mapLabelTextScale", "mapLabelTextScale", HudTunerTab.TEXT, 0.6f, 2f, 0.05f,
            { it.mapLabelTextScale }, { c, v -> c.copy(mapLabelTextScale = v) }),

        // ---------- 3D БАЗА ----------
        p("baseCameraDistanceR", "baseCameraDistanceR", HudTunerTab.BASE3D, 2.2f, 5f, 0.05f,
            { it.baseCameraDistanceR }, { c, v -> c.copy(baseCameraDistanceR = v) }),
        p("basePlanetOffsetX", "basePlanetOffsetX", HudTunerTab.BASE3D, -0.6f, 0.6f, 0.02f,
            { it.basePlanetOffsetX }, { c, v -> c.copy(basePlanetOffsetX = v) }),
        p("basePlanetScale", "basePlanetScale", HudTunerTab.BASE3D, 0.5f, 2f, 0.02f,
            { it.basePlanetScale }, { c, v -> c.copy(basePlanetScale = v) }),
        p("baseLightAzimuthDeg", "baseLightAzimuthDeg", HudTunerTab.BASE3D, -180f, 180f, 2f,
            { it.baseLightAzimuthDeg }, { c, v -> c.copy(baseLightAzimuthDeg = v) }),
        p("baseLightElevationDeg", "baseLightElevationDeg", HudTunerTab.BASE3D, -80f, 80f, 2f,
            { it.baseLightElevationDeg }, { c, v -> c.copy(baseLightElevationDeg = v) }),
        p("baseAmbient", "baseAmbient", HudTunerTab.BASE3D, 0.02f, 0.5f, 0.01f,
            { it.baseAmbient }, { c, v -> c.copy(baseAmbient = v) }),
        p("basePinScale", "basePinScale", HudTunerTab.BASE3D, 0.4f, 2.5f, 0.05f,
            { it.basePinScale }, { c, v -> c.copy(basePinScale = v) }),

        // ---------- 3D СИСТЕМА ----------
        p("systemOrbitScale", "systemOrbitScale", HudTunerTab.SYSTEM3D, 0.5f, 1.6f, 0.02f,
            { it.systemOrbitScale }, { c, v -> c.copy(systemOrbitScale = v) }),
        p("systemOrbitStepCompression", "orbitStepCompression", HudTunerTab.SYSTEM3D, 0.5f, 1.2f, 0.01f,
            { it.systemOrbitStepCompression }, { c, v -> c.copy(systemOrbitStepCompression = v) }),
        p("systemPlanetScale", "systemPlanetScale", HudTunerTab.SYSTEM3D, 1f, 4f, 0.05f,
            { it.systemPlanetScale }, { c, v -> c.copy(systemPlanetScale = v) }),
        p("systemStarScale", "systemStarScale", HudTunerTab.SYSTEM3D, 0.5f, 2f, 0.02f,
            { it.systemStarScale }, { c, v -> c.copy(systemStarScale = v) }),
        p("systemCameraPitchDeg", "systemCameraPitchDeg", HudTunerTab.SYSTEM3D, 30f, 70f, 1f,
            { it.systemCameraPitchDeg }, { c, v -> c.copy(systemCameraPitchDeg = v) }),
        p("systemCameraDistance", "systemCameraDistance", HudTunerTab.SYSTEM3D, 0.7f, 2.2f, 0.02f,
            { it.systemCameraDistance }, { c, v -> c.copy(systemCameraDistance = v) }),
        p("systemCameraMinZoom", "systemCameraMinZoom", HudTunerTab.SYSTEM3D, 0.6f, 6f, 0.05f,
            { it.systemCameraMinZoom }, { c, v -> c.copy(systemCameraMinZoom = v) }),
        p("systemCameraMaxZoom", "systemCameraMaxZoom", HudTunerTab.SYSTEM3D, 6f, 40f, 0.5f,
            { it.systemCameraMaxZoom }, { c, v -> c.copy(systemCameraMaxZoom = v) }),
        p("systemOrbitSpeedMultiplier", "orbitSpeedMultiplier", HudTunerTab.SYSTEM3D, 0f, 4f, 0.05f,
            { it.systemOrbitSpeedMultiplier }, { c, v -> c.copy(systemOrbitSpeedMultiplier = v) }),

        // ---------- ГАЛАКТИКА ----------
        p("galaxyTabsTopOffsetDp", "galaxyTabsTopOffsetDp", HudTunerTab.GALAXY, -40f, 120f, 2f,
            { it.galaxyTabsTopOffsetDp }, { c, v -> c.copy(galaxyTabsTopOffsetDp = v) }),
        p("galaxyTabsScale", "galaxyTabsScale", HudTunerTab.GALAXY, 0.6f, 1.6f, 0.05f,
            { it.galaxyTabsScale }, { c, v -> c.copy(galaxyTabsScale = v) }),
        p("galaxyNodeScale", "galaxyNodeScale", HudTunerTab.GALAXY, 0.5f, 2.5f, 0.05f,
            { it.galaxyNodeScale }, { c, v -> c.copy(galaxyNodeScale = v) }),
        p("galaxyLabelScale", "galaxyLabelScale", HudTunerTab.GALAXY, 0.6f, 2f, 0.05f,
            { it.galaxyLabelScale }, { c, v -> c.copy(galaxyLabelScale = v) }),
        p("galaxyBorderAlpha", "galaxyBorderAlpha", HudTunerTab.GALAXY, 0f, 1f, 0.02f,
            { it.galaxyBorderAlpha }, { c, v -> c.copy(galaxyBorderAlpha = v) }),
        p("galaxyLineAlpha", "galaxyLineAlpha", HudTunerTab.GALAXY, 0f, 1f, 0.02f,
            { it.galaxyLineAlpha }, { c, v -> c.copy(galaxyLineAlpha = v) }),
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

    fun load(context: Context): HudTunerConfig {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CONFIG, null) ?: return HudTunerConfig.DEFAULT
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
