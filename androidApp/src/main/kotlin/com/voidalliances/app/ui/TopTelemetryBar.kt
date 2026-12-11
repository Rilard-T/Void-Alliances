package com.voidalliances.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.ota.ApkOtaPhase
import com.voidalliances.app.ota.ApkOtaState
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaUpdater
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.ota.OtaPhase
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

private enum class TopBarTier { LONG, SHORT, DENSE }

@Composable
fun TopTelemetryBar(
    player: PlayerProfile,
    /**
     * Ресурсы выбранной планеты: общего котла нет, сервер списывает стоимость
     * построек и заказов со склада конкретной колонии.
     */
    resources: Resources,
    voidCores: Long,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    /** Отдельный экран косметики планет и звёзд (вне профиля). */
    onCosmeticsClick: (() -> Unit)? = null,
    settingsVisible: Boolean = true,
    compactOverride: Boolean? = null,
    onAllianceClick: () -> Unit = {},
    pendingAllianceApps: Int = 0,
    /** Разделы верхнего HUD: флот, контракты и технологии на векторных иконках. */
    onFleetClick: (() -> Unit)? = null,
    onContractsClick: (() -> Unit)? = null,
    onTechClick: (() -> Unit)? = null,
    availableContracts: Int = 0,
    availableTech: Int = 0,
    onJournalClick: () -> Unit = {},
    unreadEmpireEvents: Int = 0,
    hasRaidUnread: Boolean = false,
    speedLabel: String = "1X",
    onCycleSpeed: () -> Unit = {},
    onDevClick: () -> Unit = {},
    actionsVisible: Boolean = true,
    /** Вне планеты полоса показывает суммарный склад всех колоний, а не выбранной. */
    empireStock: Boolean = false,
    themeAccent: Color = player.faction.visorAccent(),
    themeSecondary: Color = player.faction.visorSecondary(),
    /** Мелкий подзаголовок профиля: `СИСТЕМА · SOL` / `ГАЛАКТИКА` / `БАЗА · HELIOS PRIME`. */
    screenLabel: String = "",
    modifier: Modifier = Modifier,
) {
    val accent = themeAccent
    val iconShape = remember { VisorCapsuleShape(4.dp) }
    // Три независимые плавающие капсулы: сплошной полосы и её подложки больше нет,
    // поэтому пространство между ними прозрачно и не перехватывает жесты камеры.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 34.dp),
    ) {
        val compact = compactOverride ?: (maxWidth < 680.dp)
        val density = LocalDensity.current
        val forceCompact = compact || density.fontScale > 1.15f
        val avatarSize = if (compact) 20.dp else 22.dp

        val currentOnProfileClick by rememberUpdatedState(onProfileClick)
        val currentOnSettingsClick by rememberUpdatedState(onSettingsClick)

        // Тир выбирается по реально измеренным кластерам: каждый тир собирается
        // из тех же composable, что и финальный бар, поэтому внутренние отступы
        // VisorButton, FactionTag, склада и настроек учитываются вёрсткой,
        // а не повторяются в ручной модели ширин.
        // [VISOR] Слева сверху — компактная скошенная капсула профиля:
        // эмблема фракции, `ИМЯ · Фракция` и мелкий подзаголовок текущего экрана.
        val leftCluster: @Composable (TopBarTier) -> Unit = { tier ->
            VisorCapsuleBox(
                onClick = { currentOnProfileClick() },
                accent = accent,
                chamfer = if (forceCompact) 6.dp else 7.dp,
                containerAlpha = VISOR_CAPSULE_ALPHA,
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.factionEmblem(player.faction),
                        tint = accent,
                        size = 12.dp,
                    )
                    PlayerAvatar(player.faction, player.nickname, size = avatarSize - 2.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        VisorText(
                            "${player.nickname.uppercase(Locale.US)} · ${player.faction.shortTag()}",
                            style = if (forceCompact) VisorType.micro else VisorType.label,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.widthIn(
                                max = when (tier) {
                                    TopBarTier.LONG -> 150.dp
                                    TopBarTier.SHORT -> if (compact) 96.dp else 122.dp
                                    TopBarTier.DENSE -> 84.dp
                                },
                            ),
                        )
                        if (screenLabel.isNotBlank()) {
                            VisorText(
                                screenLabel,
                                style = VisorType.micro.copy(letterSpacing = 0.6.sp),
                                color = VisorColors.TextSecondary,
                                modifier = Modifier.widthIn(
                                    max = when (tier) {
                                        TopBarTier.LONG -> 150.dp
                                        TopBarTier.SHORT -> if (compact) 96.dp else 122.dp
                                        TopBarTier.DENSE -> 84.dp
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
        // Единственный вход в сводку «Империя» — чип колонии в нижнем HUD.
        // Капсула склада здесь только показывает ресурсы и не кликабельна.
        // Вне планеты слева стоит `Σ` — это суммарный склад всех колоний,
        // а не склад выбранной планеты.
        // [VISOR] По центру сверху — жёстко центрированная трапециевидная капсула склада.
        val resourcesCluster: @Composable (TopBarTier) -> Unit = { tier ->
            VisorCapsule(
                accent = accent,
                containerAlpha = VISOR_CAPSULE_ALPHA,
                shape = remember { VisorTrapezoidShape(topCut = 9.dp, bottomCut = 4.dp) },
                contentPadding = PaddingValues(
                    horizontal = when (tier) {
                        TopBarTier.LONG -> 9.dp
                        TopBarTier.SHORT -> 6.dp
                        TopBarTier.DENSE -> 4.dp
                    },
                    vertical = 2.dp,
                ),
                contentAlignment = Alignment.Center,
            ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(
                    when (tier) {
                        TopBarTier.LONG -> 8.dp
                        TopBarTier.SHORT -> 5.dp
                        TopBarTier.DENSE -> 3.dp
                    },
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (empireStock) {
                    VisorText("Σ", style = VisorType.micro, color = accent)
                }
                val iconSize = if (tier == TopBarTier.LONG) 12.dp else if (tier == TopBarTier.DENSE) 10.dp else 11.dp
                HudResourceReadout(VisorIcons.ResourceMetal, resources.metal, VisorColors.Metal, iconSize)
                HudResourceReadout(VisorIcons.ResourceGas, resources.gas, VisorColors.Gas, iconSize)
                HudResourceReadout(VisorIcons.ResourceCrystal, resources.crystals, VisorColors.Crystals, iconSize)
                HudResourceReadout(VisorIcons.ResourceVoidCores, voidCores.toDouble(), VisorColors.VoidCores, iconSize)
            }
            }
        }
        // [QA-08] Разделы верхнего HUD — чистые векторные иконки с бейджами:
        // текст больше не занимает строку, поэтому бар помещается на 800×360
        // при fontScale 1.3 и не «съедает» ширину у ресурсов/ника.
        val actionsCluster: @Composable (TopBarTier) -> Unit = { tier ->
            val iconSize = when (tier) {
                TopBarTier.LONG -> 25.dp
                TopBarTier.SHORT -> 23.dp
                TopBarTier.DENSE -> 21.dp
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(
                    when (tier) {
                        TopBarTier.LONG -> 3.dp
                        TopBarTier.SHORT -> 2.dp
                        TopBarTier.DENSE -> 1.5.dp
                    },
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (actionsVisible) {
                    // [V26-05] Иконка `Флот` больше не дублируется в верхнем
                    // баре: единственный вход — виджет `ФЛОТ` справа снизу.
                    onContractsClick?.let { openContracts ->
                        VisorBadgeIconButton(
                            icon = VisorIcons.HudContracts,
                            contentDescription = "Контракты",
                            onClick = openContracts,
                            accent = VisorColors.VoidCores,
                            size = iconSize,
                            shape = iconShape,
                            containerAlpha = VISOR_CAPSULE_ALPHA,
                            badge = if (availableContracts > 0) "$availableContracts" else null,
                            badgeColor = VisorColors.VoidCores,
                        )
                    }
                    onTechClick?.let { openTech ->
                        VisorBadgeIconButton(
                            icon = VisorIcons.HudTech,
                            contentDescription = "Технологии",
                            onClick = openTech,
                            accent = themeSecondary,
                            size = iconSize,
                            shape = iconShape,
                            containerAlpha = VISOR_CAPSULE_ALPHA,
                            badge = if (availableTech > 0) "$availableTech" else null,
                            badgeColor = themeSecondary,
                        )
                    }
                    VisorBadgeIconButton(
                        icon = VisorIcons.HudJournal,
                        contentDescription = when {
                            hasRaidUnread -> "Журнал: новый налёт"
                            unreadEmpireEvents > 0 -> "Журнал: $unreadEmpireEvents новых"
                            else -> "Журнал событий"
                        },
                        onClick = onJournalClick,
                        accent = when {
                            hasRaidUnread -> VisorColors.PirateRaid
                            unreadEmpireEvents > 0 -> themeSecondary
                            else -> VisorColors.TextSecondary
                        },
                        size = iconSize,
                        shape = iconShape,
                        containerAlpha = VISOR_CAPSULE_ALPHA,
                        badge = when {
                            hasRaidUnread -> "!"
                            unreadEmpireEvents > 0 -> "$unreadEmpireEvents"
                            else -> null
                        },
                        badgeColor = if (hasRaidUnread) VisorColors.PirateRaid else themeSecondary,
                    )
                    VisorBadgeIconButton(
                        icon = VisorIcons.HudAlliance,
                        contentDescription = if (pendingAllianceApps > 0) {
                            "Альянс: $pendingAllianceApps заявок"
                        } else {
                            "Альянс"
                        },
                        onClick = onAllianceClick,
                        accent = if (pendingAllianceApps > 0) VisorColors.VoidCores else themeSecondary,
                        size = iconSize,
                        shape = iconShape,
                        containerAlpha = VISOR_CAPSULE_ALPHA,
                        badge = if (pendingAllianceApps > 0) "$pendingAllianceApps" else null,
                        badgeColor = VisorColors.VoidCores,
                    )
                    VisorBadgeIconButton(
                        icon = VisorIcons.HudSpeed,
                        contentDescription = "Скорость симуляции $speedLabel",
                        onClick = onCycleSpeed,
                        accent = themeSecondary,
                        size = iconSize,
                        shape = iconShape,
                        containerAlpha = VISOR_CAPSULE_ALPHA,
                        badge = speedLabel,
                        badgeColor = VisorColors.TextPrimary,
                    )
                    onCosmeticsClick?.let { openCosmetics ->
                        val currentOnCosmeticsClick by rememberUpdatedState(openCosmetics)
                        VisorBadgeIconButton(
                            icon = VisorIcons.HudCosmetics,
                            contentDescription = "Косметика планет",
                            onClick = { currentOnCosmeticsClick() },
                            accent = themeSecondary,
                            size = iconSize,
                            shape = iconShape,
                            containerAlpha = VISOR_CAPSULE_ALPHA,
                        )
                    }
                    // [T6] В публичном релизе кнопки DEV нет совсем.
                    if (BuildConfig.ENABLE_DEV_MENU) {
                        VisorButton(
                            label = "ОТЛ",
                            accent = VisorColors.TextDim,
                            onClick = onDevClick,
                            modifier = Modifier.widthIn(min = 28.dp).height(20.dp),
                        )
                    }
                }
                if (settingsVisible) {
                    VisorBadgeIconButton(
                        icon = VisorIcons.Settings,
                        contentDescription = "Настройки",
                        onClick = { currentOnSettingsClick() },
                        accent = accent,
                        size = iconSize,
                        shape = iconShape,
                        containerAlpha = VISOR_CAPSULE_ALPHA,
                    )
                }
            }
        }

        SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
            // Капсулы плавающие: зазор между ними — прозрачная зона для жестов.
            fun gapFor(tier: TopBarTier): Int = with(density) {
                when (tier) {
                    TopBarTier.LONG -> 10.dp
                    TopBarTier.SHORT -> 7.dp
                    TopBarTier.DENSE -> 4.dp
                }.roundToPx()
            }

            fun measureTier(tier: TopBarTier): Array<Placeable> = arrayOf(
                subcompose("left-$tier") { leftCluster(tier) }.first().measure(Constraints()),
                subcompose("middle-$tier") { resourcesCluster(tier) }.first().measure(Constraints()),
                subcompose("right-$tier") { actionsCluster(tier) }.first().measure(Constraints()),
            )

            val candidates = if (forceCompact) {
                listOf(TopBarTier.SHORT, TopBarTier.DENSE)
            } else {
                listOf(TopBarTier.LONG, TopBarTier.SHORT, TopBarTier.DENSE)
            }
            var chosen: TopBarTier? = null
            var measured: Array<Placeable>? = null
            for (tier in candidates) {
                val placeables = measureTier(tier)
                val needed = placeables.sumOf { it.width } + gapFor(tier) * 2
                if (needed <= constraints.maxWidth) {
                    chosen = tier
                    measured = placeables
                    break
                }
            }
            val tier = chosen ?: TopBarTier.DENSE
            val clusters = measured ?: measureTier(TopBarTier.DENSE)
            val gap = gapFor(tier)
            val total = clusters.sumOf { it.width } + gap * 2
            val width = if (constraints.hasBoundedWidth) constraints.maxWidth else total
            val height = maxOf(clusters[0].height, clusters[1].height, clusters[2].height)
            layout(width, height) {
                val (left, middle, right) = clusters
                // [V12-02] Склад зафиксирован строго по центру бара: его позиция
                // не зависит от ширины ника и иконок меню, поэтому при переходе
                // БАЗА/СИСТЕМА/ГАЛАКТИКА полоса не смещается.
                val centerX = (width - middle.width) / 2
                left.placeRelative(0, (height - left.height) / 2)
                middle.placeRelative(centerX, (height - middle.height) / 2)
                right.placeRelative(width - right.width, (height - right.height) / 2)
            }
        }
    }
}

@Composable
fun FactionTag(faction: Faction, iconOnly: Boolean = false) {
    Row(
        Modifier
            .border(1.dp, faction.visorAccent().copy(alpha = 0.45f), RoundedCornerShape(2.dp))
            .background(faction.visorAccent().copy(alpha = 0.08f), RoundedCornerShape(2.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorIcon(
            imageVector = VisorIcons.factionEmblem(faction),
            tint = faction.visorAccent(),
            size = 10.dp,
        )
        if (!iconOnly) {
            VisorText(faction.shortTag(), style = VisorType.micro, color = faction.visorAccent())
        }
    }
}

/**
 * [QA-08] Ресурс верхнего HUD: векторная иконка (`MTL/GAS/CRY/VC`) и целое
 * число. Текстовые префиксы больше не нужны — тип читается по иконке.
 */
@Composable
fun HudResourceReadout(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: Double,
    color: Color,
    iconSize: androidx.compose.ui.unit.Dp,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorIcon(imageVector = icon, tint = color, size = iconSize)
        VisorText(
            resourceWhole(value),
            style = VisorType.micro.copy(fontFeatureSettings = "tnum"),
            color = VisorColors.TextPrimary,
            // Минимальная ширина слота: при тике добычи иконки соседей не дрожат.
            modifier = Modifier.widthIn(min = if (iconSize >= 12.dp) 26.dp else 24.dp),
        )
    }
}

/** Целое число ресурса без дробей: тысячи и миллионы — компактно. */
private fun resourceWhole(value: Double): String {
    val whole = value.coerceAtLeast(0.0).toLong()
    return when {
        whole >= 1_000_000L -> "${whole / 1_000_000L}М"
        whole >= 10_000L -> "${whole / 1000L}К"
        else -> whole.toString()
    }
}

@Composable
fun ResourceReadout(label: String, value: Double, labelColor: Color = VisorColors.TextDim) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        VisorText(label, style = VisorType.micro, color = labelColor)
        Spacer(Modifier.width(4.dp))
        VisorText(formatAmount(value), style = VisorType.telemetry, color = VisorColors.TextPrimary)
    }
}

@Composable
fun ProtectorateBadge() {
    Box(
        Modifier
            .border(1.dp, VisorColors.AccentPrimary.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
            .background(VisorColors.AccentSoftFill, RoundedCornerShape(2.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        VisorText("ПРОТЕКТОРАТ", style = VisorType.micro, color = VisorColors.AccentPrimary)
    }
}

@Composable
fun SettingsDialog(
    visorVisible: Boolean,
    onToggleVisor: () -> Unit,
    accent: Color = VisorColors.AegisAccent,
    playerFaction: Faction = Faction.AEGIS,
    themeMode: UiThemeMode = UiThemeMode.BY_SPECIES,
    onSelectThemeMode: (UiThemeMode) -> Unit = {},
    debugPlanetName: String = "",
    debugBiomeName: String = "",
    onCyclePlanet: () -> Unit = {},
    onCycleBiome: () -> Unit = {},
    onResetDebug: () -> Unit = {},
    onResetSession: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val otaScope = rememberCoroutineScope()
    val ota by OtaAssets.state.collectAsState()
    val fullOta by OtaUpdater.state.collectAsState()
    var lightPreset by remember { mutableStateOf(PlanetLightSettings.preset) }
    var emissive by remember { mutableStateOf(PlanetLightSettings.emissive) }
    var markers by remember { mutableStateOf(PlanetLightSettings.showMarkers) }
    var effects by remember { mutableStateOf(PlanetLightSettings.effectsEnabled) }
    var sound by remember { mutableStateOf(PlanetLightSettings.soundEnabled) }
    var vibro by remember { mutableStateOf(PlanetLightSettings.vibrationEnabled) }
    var gfx by remember { mutableStateOf(PlanetLightSettings.graphicsQuality) }
    var renderProfile by remember { mutableStateOf(PlanetLightSettings.renderProfile) }
    var sessionDetail by remember { mutableStateOf<String?>(null) }
    // [V27-03] Длинные диагностические/OTA-строки скрыты за одной кнопкой:
    // пользовательские настройки остаются чистыми при прокрутке.
    var showDiagnostics by remember { mutableStateOf(false) }
    // [T4] Диагностика тестеров: лог и перенос сейва файлом.
    var diagStatus by remember { mutableStateOf<String?>(null) }
    var diagIsError by remember { mutableStateOf(false) }
    val saveFile = remember(context) {
        java.io.File(context.filesDir, "void_alliances_save.json")
    }
    fun reportDiagnostics(message: String, isError: Boolean = false) {
        diagIsError = isError
        diagStatus = message
    }
    val exportSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = saveFile.readText()
                context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                    ?: error("нет доступа к файлу")
            }.onSuccess {
                reportDiagnostics("СЕЙВ ЭКСПОРТИРОВАН")
            }.onFailure {
                reportDiagnostics("ОШИБКА ЭКСПОРТА: ${it.message ?: "файл недоступен"}", true)
            }
        }
    }
    val importSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val parsed = runCatching {
                val text = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    ?: error("нет доступа к файлу")
                // Проверка перед перезаписью: это JSON-объект состояния игры.
                val root = Json.parseToJsonElement(text).jsonObject
                require(root.containsKey("player") && root.containsKey("planets")) {
                    "в файле нет player/planets"
                }
                text
            }
            parsed.onSuccess { text ->
                runCatching { saveFile.writeText(text) }.onSuccess {
                    reportDiagnostics("СЕЙВ ИМПОРТИРОВАН · ПЕРЕЗАГРУЗКА")
                    // Новый сервер читает сейв при создании экрана.
                    (context as? android.app.Activity)?.recreate()
                }.onFailure {
                    reportDiagnostics("ОШИБКА ЗАПИСИ: ${it.message ?: "нет доступа"}", true)
                }
            }.onFailure {
                reportDiagnostics("НЕВЕРНЫЙ СЕЙВ: ${it.message ?: "JSON"}", true)
            }
        }
    }
    LaunchedEffect(Unit) {
        PlanetLightSettings.load(context)
        OtaAssets.initialize(context)
        OtaAssets.refresh()
        lightPreset = PlanetLightSettings.preset
        emissive = PlanetLightSettings.emissive
        markers = PlanetLightSettings.showMarkers
        effects = PlanetLightSettings.effectsEnabled
        sound = PlanetLightSettings.soundEnabled
        vibro = PlanetLightSettings.vibrationEnabled
        gfx = PlanetLightSettings.graphicsQuality
        renderProfile = PlanetLightSettings.renderProfile
    }
    val specFallbackWidth = 520.dp
    var showDiagnostics by remember { mutableStateOf(false) }
    val otaUpdateReady = fullOta.phase == ApkOtaPhase.AVAILABLE || fullOta.phase == ApkOtaPhase.DOWNLOADED
    val localizedDebugBiome = remember(debugBiomeName) {
        Biome.entries.firstOrNull { it.name == debugBiomeName }?.displayName ?: debugBiomeName.ifBlank { "—" }
    }
    BackHandler(onBack = onDismiss)
    VisorModalBackdrop(
        onDismiss = onDismiss,
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        VisorPanel(
            accent = VisorColors.AccentPrimary,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = spec.modalMaxWidth.coerceAtMost(specFallbackWidth))
                .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(220.dp)),
        ) {
            VisorModalHeader(
                title = "НАСТРОЙКИ",
                subtitle = "ИНТЕРФЕЙС, ГРАФИКА И ЗВУК",
                hudIcon = HudIcons.Settings,
                onClose = onDismiss,
                accent = VisorColors.AccentPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
<<<<<<< Updated upstream
            VisorText("НАСТРОЙКИ ИГРЫ", style = VisorType.label, color = accent)
            Spacer(Modifier.height(6.dp))
            VisorText("ВИЗОР", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = if (visorVisible) "СКРЫТЬ ВИЗОР" else "ПОКАЗАТЬ ВИЗОР",
                accent = accent,
                onClick = onToggleVisor,
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            Spacer(Modifier.height(10.dp))
            VisorText("ОСВЕЩЕНИЕ ПЛАНЕТЫ", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PlanetLightSettings.Preset.entries.forEach { p ->
                    val selected = lightPreset == p
                    VisorChip(
                        label = when (p) {
                            PlanetLightSettings.Preset.DAY -> "ДЕНЬ"
                            PlanetLightSettings.Preset.SIDE -> "БОК"
                            PlanetLightSettings.Preset.NIGHT -> "НОЧЬ"
                            PlanetLightSettings.Preset.AUTO -> "АВТО"
                        },
                        selected = selected,
                        accent = accent,
                        onClick = {
                            lightPreset = p
                            PlanetLightSettings.savePreset(context, p)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            VisorText("СВЕЧЕНИЕ: ${String.format(java.util.Locale.US, "%.2f", emissive)}", style = VisorType.micro, color = VisorColors.TextDim)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(0f, 0.5f, 1f, 1.5f, 2f, 3f).forEach { v ->
                    val selected = kotlin.math.abs(emissive - v) < 0.01f
                    VisorButton(
                        label = String.format(java.util.Locale.US, "%.1f", v),
                        accent = if (selected) VisorColors.AccentHighlight else VisorColors.TextSecondary,
                        onClick = {
                            emissive = v
                            PlanetLightSettings.saveEmissive(context, v)
                        },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            VisorText("ГРАФИКА / ИНТЕРФЕЙС", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("НИЗ" to 0, "СРЕД" to 1, "ВЫС" to 2).forEach { (label, v) ->
                    val selected = gfx == v
                    VisorButton(
                        label = label,
                        accent = if (selected) VisorColors.AccentHighlight else VisorColors.TextSecondary,
                        onClick = {
                            gfx = v
                            PlanetLightSettings.saveGraphicsQuality(context, v)
                        },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            // [T1] Профиль 3D-рендера: баланс плавности и нагрева устройства.
            VisorText("3D-РЕНДЕР", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    "ПЛАВНЫЙ" to PlanetLightSettings.RENDER_PROFILE_SMOOTH,
                    "ЭКОНОМ" to PlanetLightSettings.RENDER_PROFILE_ECONOMY,
                ).forEach { (label, v) ->
                    VisorChip(
                        label = label,
                        selected = renderProfile == v,
                        accent = accent,
                        onClick = {
                            renderProfile = v
                            PlanetLightSettings.saveRenderProfile(context, v)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            @Composable fun toggleRow(label: String, value: Boolean, key: String, onChange: (Boolean) -> Unit) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    VisorText(label, style = VisorType.micro, color = VisorColors.TextPrimary)
                    VisorButton(
                        label = if (value) "ВКЛ" else "ВЫКЛ",
                        accent = if (value) VisorColors.AccentPrimary else VisorColors.Danger,
                        onClick = {
                            val nv = !value
                            onChange(nv)
                            PlanetLightSettings.saveToggle(context, key, nv)
                        },
                        modifier = Modifier.width(60.dp).height(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            VisorText("ЭФФЕКТЫ И ЗВУК", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            toggleRow("МАРКЕРЫ", markers, PlanetLightSettings.KEY_MARKERS) { markers = it }
            toggleRow("ЭФФЕКТЫ", effects, PlanetLightSettings.KEY_EFFECTS) { effects = it }
            toggleRow("ЗВУК", sound, PlanetLightSettings.KEY_SOUND) { sound = it }
            toggleRow("ВИБРООТКЛИК", vibro, PlanetLightSettings.KEY_VIBRO) { vibro = it }
            // [V27-03] Граница между настройками игрока и служебным блоком.
            // [V30-02] Длинные диагностические/OTA-строки раскрываются кнопкой
            // и не создают шума при прокрутке.
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            Spacer(Modifier.height(8.dp))
            VisorText("СЛУЖЕБНОЕ", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = if (showDiagnostics) "СКРЫТЬ ДИАГНОСТИКУ" else "ДИАГНОСТИКА И ОБНОВЛЕНИЯ",
                accent = if (showDiagnostics) VisorColors.AccentHighlight else VisorColors.TextSecondary,
                onClick = { showDiagnostics = !showDiagnostics },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            if (showDiagnostics) {
            Spacer(Modifier.height(8.dp))
            VisorText("ОТЛАДКА ПЛАНЕТ", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorText("ПЛАНЕТА: $debugPlanetName", style = VisorType.micro, color = VisorColors.TextPrimary)
            VisorButton(
                label = "СЛЕДУЮЩАЯ ПЛАНЕТА",
                accent = accent,
                onClick = onCyclePlanet,
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
            Spacer(Modifier.height(4.dp))
            VisorText("БИОМ: $debugBiomeName", style = VisorType.micro, color = VisorColors.TextPrimary)
            VisorButton(
                label = "СЛЕДУЮЩИЙ БИОМ",
                accent = accent,
                onClick = onCycleBiome,
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = "СБРОС ОТЛАДКИ",
                accent = VisorColors.TextDim,
                onClick = onResetDebug,
                modifier = Modifier.fillMaxWidth().height(22.dp),
            )
            Spacer(Modifier.height(10.dp))
            VisorText("АССЕТЫ OTA", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorText(
                if (ota.cacheEmpty) "КЭШ: встроенные ассеты APK"
                else "КЭШ: ревизия ${ota.version} · ${ota.storedAssets}/${ota.declaredAssets} файлов · ${formatCacheSize(ota.storedBytes)}",
                style = VisorType.micro,
                color = if (ota.cacheEmpty) VisorColors.TextDim else VisorColors.XylarAccent,
                maxLines = 2,
            )
            VisorText(
                "МАНИФЕСТ: ${ota.manifestUrl}",
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 2,
            )
            ota.detail?.let { detail ->
                Spacer(Modifier.height(2.dp))
                VisorText(
                    detail,
                    style = VisorType.micro,
                    color = if (ota.phase == OtaPhase.FAILED) VisorColors.ProgressAttack else VisorColors.TextDim,
                    maxLines = 3,
                )
            }
            ota.progress?.let { fraction ->
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).background(VisorColors.Hairline)) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(VisorColors.AegisAccent),
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            VisorButton(
                label = if (ota.busy) "ПРОВЕРКА…" else "ПРОВЕРИТЬ ОБНОВЛЕНИЯ АССЕТОВ",
                accent = VisorColors.AegisAccent,
                enabled = !ota.busy,
                onClick = { OtaAssets.checkForUpdates(otaScope) },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = "СБРОСИТЬ КЭШ АССЕТОВ",
                accent = VisorColors.ProgressAttack,
                enabled = !ota.busy && !ota.cacheEmpty,
                onClick = { OtaAssets.resetCache(otaScope) },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            Spacer(Modifier.height(10.dp))
            // Ручная проверка полного APK: нужна, если на сплэше нажали «ПОЗЖЕ»
            // или проверка не прошла без сети.
            VisorText("ОБНОВЛЕНИЕ ИГРЫ", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            // Установленная сборка: по этой строке видно, сменился ли вообще APK.
            VisorText(
                "УСТАНОВЛЕНО: ${OtaUpdater.localBuildLabel()}",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            // Ручная проверка показывает точную причину: HTTP-код, таймаут,
            // несовпадение SHA-256 или равенство versionCode.
            VisorText(
                fullOtaStatus(fullOta),
                style = VisorType.micro,
                color = when (fullOta.phase) {
                    ApkOtaPhase.AVAILABLE, ApkOtaPhase.DOWNLOADED -> VisorColors.AccentHighlight
                    ApkOtaPhase.ERROR -> VisorColors.Warning
                    else -> VisorColors.TextSecondary
                },
                maxLines = 3,
            )
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = if (fullOta.phase == ApkOtaPhase.CHECKING) {
                    "ПРОВЕРКА…"
                } else {
                    "ПРОВЕРИТЬ ОБНОВЛЕНИЕ ИГРЫ"
                },
                accent = accent,
                enabled = fullOta.phase != ApkOtaPhase.CHECKING &&
                    fullOta.phase != ApkOtaPhase.DOWNLOADING,
                onClick = {
                    OtaUpdater.initialize(context)
                    OtaUpdater.checkForUpdates(otaScope)
                },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            when (fullOta.phase) {
                ApkOtaPhase.AVAILABLE -> {
                    Spacer(Modifier.height(4.dp))
                    VisorPrimaryButton(
                        label = "ОБНОВИТЬ",
                        accent = accent,
                        onClick = { OtaUpdater.startDownload(otaScope) },
                        modifier = Modifier.fillMaxWidth().height(26.dp),
                    )
                }
                ApkOtaPhase.DOWNLOADED -> {
                    Spacer(Modifier.height(4.dp))
                    VisorPrimaryButton(
                        label = "УСТАНОВИТЬ",
                        accent = accent,
                        onClick = { OtaUpdater.install(context) },
                        modifier = Modifier.fillMaxWidth().height(26.dp),
                    )
                }
                else -> Unit
            }
            Spacer(Modifier.height(10.dp))
            // [T4] Блок диагностики: лог в буфер и перенос сейва файлом.
            VisorText("ДИАГНОСТИКА", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VisorSecondaryButton(
                    label = "СКОПИРОВАТЬ ЛОГ",
                    accent = accent,
                    onClick = {
                        val entries = DevLog.entries.value
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText("Void Alliances log", entries.joinToString("\n")),
=======
                // --- 1. Пользовательские параметры: интерфейс и звук ---
                VisorPanelShell(accent = VisorColors.AccentPrimary) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HudGlyph(icon = HudIcons.NavSystem, size = 15.dp, tint = HudColors.Accent)
                        VisorText("ИНТЕРФЕЙС И ЗВУК", style = VisorType.label, color = VisorColors.AccentHighlight)
                    }
                    VisorStatWell(Modifier.fillMaxWidth()) {
                        VisorText(
                            "ВИЗОР HUD",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
>>>>>>> Stashed changes
                        )
                        VisorSecondaryButton(
                            label = if (visorVisible) "СКРЫТЬ ВИЗОР" else "ПОКАЗАТЬ ВИЗОР",
                            accent = VisorColors.AccentPrimary,
                            onClick = onToggleVisor,
                            modifier = Modifier.heightIn(min = 24.dp),
                        )
                    }

                    @Composable
                    fun toggleRow(label: String, value: Boolean, key: String, onChange: (Boolean) -> Unit) {
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            VisorText(
                                label,
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            VisorChip(
                                label = "ВКЛ",
                                selected = value,
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    if (!value) {
                                        onChange(true)
                                        PlanetLightSettings.saveToggle(context, key, true)
                                    }
                                },
                                modifier = Modifier.heightIn(min = 24.dp),
                            )
                            VisorChip(
                                label = "ВЫКЛ",
                                selected = !value,
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    if (value) {
                                        onChange(false)
                                        PlanetLightSettings.saveToggle(context, key, false)
                                    }
                                },
                                modifier = Modifier.heightIn(min = 24.dp),
                            )
                        }
                    }

                    toggleRow("МАРКЕРЫ НА КАРТЕ", markers, PlanetLightSettings.KEY_MARKERS) { markers = it }
                    toggleRow("ВИЗУАЛЬНЫЕ ЭФФЕКТЫ", effects, PlanetLightSettings.KEY_EFFECTS) { effects = it }
                    toggleRow("ЗВУК", sound, PlanetLightSettings.KEY_SOUND) { sound = it }
                    toggleRow("ВИБРООТКЛИК", vibro, PlanetLightSettings.KEY_VIBRO) { vibro = it }
                }

                // --- 2. Пользовательские параметры: графика и освещение ---
                VisorPanelShell(accent = VisorColors.AccentPrimary) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HudGlyph(icon = HudIcons.Bolt, size = 15.dp, tint = HudColors.Accent)
                        VisorText("ГРАФИКА И ОСВЕЩЕНИЕ", style = VisorType.label, color = VisorColors.AccentHighlight)
                    }

                    VisorText("КАЧЕСТВО ГРАФИКИ", style = VisorType.micro, color = VisorColors.TextSecondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("НИЗКОЕ" to 0, "СРЕДНЕЕ" to 1, "ВЫСОКОЕ" to 2).forEach { (label, v) ->
                            VisorChip(
                                label = label,
                                selected = gfx == v,
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    gfx = v
                                    PlanetLightSettings.saveGraphicsQuality(context, v)
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                            )
                        }
                    }

                    VisorText("ПРОФИЛЬ 3D-РЕНДЕРА", style = VisorType.micro, color = VisorColors.TextSecondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            "ПЛАВНЫЙ" to PlanetLightSettings.RENDER_PROFILE_SMOOTH,
                            "ЭКОНОМ" to PlanetLightSettings.RENDER_PROFILE_ECONOMY,
                        ).forEach { (label, v) ->
                            VisorChip(
                                label = label,
                                selected = renderProfile == v,
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    renderProfile = v
                                    PlanetLightSettings.saveRenderProfile(context, v)
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                            )
                        }
                    }

                    VisorText("ОСВЕЩЕНИЕ ПЛАНЕТЫ", style = VisorType.micro, color = VisorColors.TextSecondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        PlanetLightSettings.Preset.entries.forEach { p ->
                            VisorChip(
                                label = when (p) {
                                    PlanetLightSettings.Preset.DAY -> "ДЕНЬ"
                                    PlanetLightSettings.Preset.SIDE -> "БОК"
                                    PlanetLightSettings.Preset.NIGHT -> "НОЧЬ"
                                    PlanetLightSettings.Preset.AUTO -> "АВТО"
                                },
                                selected = lightPreset == p,
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    lightPreset = p
                                    PlanetLightSettings.savePreset(context, p)
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                            )
                        }
                    }

                    VisorText(
                        "СВЕЧЕНИЕ: ${String.format(Locale.US, "%.1f", emissive)}",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0f, 0.5f, 1f, 1.5f, 2f, 3f).forEach { v ->
                            val selected = kotlin.math.abs(emissive - v) < 0.01f
                            VisorChip(
                                label = String.format(Locale.US, "%.1f", v),
                                selected = selected,
                                accent = VisorColors.AccentPrimary,
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                onClick = {
                                    emissive = v
                                    PlanetLightSettings.saveEmissive(context, v)
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                            )
                        }
                    }
                }

                // --- 3. Скрытая по умолчанию диагностика, сейвы и OTA ---
                VisorPressableBox(
                    onClick = { showDiagnostics = !showDiagnostics },
                    accent = VisorColors.AccentPrimary,
                    fill = VisorColors.BgDeep,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HudGlyph(icon = HudIcons.Wrench, size = 15.dp, tint = HudColors.Accent)
                        VisorText(
                            "ДИАГНОСТИКА И ОБНОВЛЕНИЯ (OTA)",
                            style = VisorType.label,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (otaUpdateReady) {
                            VisorBadge(text = "ОБНОВЛЕНИЕ", color = VisorColors.Warning)
                        }
                        VisorIcon(
                            imageVector = if (showDiagnostics) VisorIcons.ChevronUp else VisorIcons.ChevronDown,
                            tint = VisorColors.AccentPrimary,
                            size = 14.dp,
                        )
                    }
                }

                if (showDiagnostics) {
                    VisorPanelShell(accent = VisorColors.AccentPrimary) {
                        VisorText("ОБНОВЛЕНИЕ ИГРЫ", style = VisorType.label, color = VisorColors.AccentHighlight)
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                VisorText(
                                    "УСТАНОВЛЕНО: ${OtaUpdater.localBuildLabel()}",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                    maxLines = 1,
                                )
                                VisorText(
                                    fullOtaStatus(fullOta),
                                    style = VisorType.micro,
                                    color = when (fullOta.phase) {
                                        ApkOtaPhase.AVAILABLE, ApkOtaPhase.DOWNLOADED -> VisorColors.AccentHighlight
                                        ApkOtaPhase.ERROR -> VisorColors.Warning
                                        else -> VisorColors.TextSecondary
                                    },
                                    maxLines = 3,
                                )
                            }
                        }
                        VisorSecondaryButton(
                            label = if (fullOta.phase == ApkOtaPhase.CHECKING) {
                                "ПРОВЕРКА…"
                            } else {
                                "ПРОВЕРИТЬ ОБНОВЛЕНИЕ ИГРЫ"
                            },
                            accent = VisorColors.AccentPrimary,
                            enabled = fullOta.phase != ApkOtaPhase.CHECKING &&
                                fullOta.phase != ApkOtaPhase.DOWNLOADING,
                            onClick = {
                                OtaUpdater.initialize(context)
                                OtaUpdater.checkForUpdates(otaScope)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                        )
                        when (fullOta.phase) {
                            ApkOtaPhase.AVAILABLE -> {
                                VisorPrimaryButton(
                                    label = "ОБНОВИТЬ",
                                    accent = VisorColors.AccentPrimary,
                                    onClick = { OtaUpdater.startDownload(otaScope) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                                )
                            }
                            ApkOtaPhase.DOWNLOADED -> {
                                VisorPrimaryButton(
                                    label = "УСТАНОВИТЬ",
                                    accent = VisorColors.AccentPrimary,
                                    onClick = { OtaUpdater.install(context) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                                )
                            }
                            else -> Unit
                        }

                        Spacer(Modifier.height(2.dp))
                        VisorText("РЕСУРСЫ OTA", style = VisorType.label, color = VisorColors.AccentHighlight)
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                VisorText(
                                    if (ota.cacheEmpty) "КЭШ: ВСТРОЕННЫЕ РЕСУРСЫ СБОРКИ"
                                    else "КЭШ: РЕВИЗИЯ ${ota.version} · ${ota.storedAssets}/${ota.declaredAssets} ФАЙЛОВ · ${formatCacheSize(ota.storedBytes)}",
                                    style = VisorType.micro,
                                    color = if (ota.cacheEmpty) VisorColors.TextSecondary else VisorColors.AccentHighlight,
                                    maxLines = 2,
                                )
                                ota.detail?.let { detail ->
                                    VisorText(
                                        detail,
                                        style = VisorType.micro,
                                        color = if (ota.phase == OtaPhase.FAILED) VisorColors.Danger else VisorColors.TextSecondary,
                                        maxLines = 3,
                                    )
                                }
                            }
                        }
                        ota.progress?.let { fraction ->
                            VisorProgressBar(
                                fraction = fraction,
                                fillColor = VisorColors.AccentHighlight,
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            VisorSecondaryButton(
                                label = if (ota.busy) "ПРОВЕРКА…" else "ПРОВЕРИТЬ РЕСУРСЫ",
                                accent = VisorColors.AccentPrimary,
                                enabled = !ota.busy,
                                onClick = { OtaAssets.checkForUpdates(otaScope) },
                                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                            )
                            VisorDangerButton(
                                label = "СБРОСИТЬ КЭШ",
                                enabled = !ota.busy && !ota.cacheEmpty,
                                onClick = { OtaAssets.resetCache(otaScope) },
                                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                            )
                        }
                    }

                    VisorPanelShell(accent = VisorColors.AccentPrimary) {
                        VisorText("ЖУРНАЛ, СОХРАНЕНИЯ И СЦЕНА", style = VisorType.label, color = VisorColors.AccentHighlight)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            VisorSecondaryButton(
                                label = "СКОПИРОВАТЬ ЛОГ",
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    val entries = DevLog.entries.value
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText("Журнал Void Alliances", entries.joinToString("\n")),
                                    )
                                    reportDiagnostics("ЛОГ СКОПИРОВАН · ${entries.size} СТРОК")
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                            )
                            VisorSecondaryButton(
                                label = "ЭКСПОРТ СЕЙВА",
                                accent = VisorColors.AccentPrimary,
                                onClick = {
                                    if (saveFile.exists()) {
                                        exportSaveLauncher.launch("void_alliances_save.json")
                                    } else {
                                        reportDiagnostics("СЕЙВ ЕЩЁ НЕ СОЗДАН", true)
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                            )
                            VisorSecondaryButton(
                                label = "ИМПОРТ СЕЙВА",
                                accent = VisorColors.AccentPrimary,
                                onClick = { importSaveLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                            )
                        }
                        diagStatus?.let { message ->
                            VisorToast(
                                message = message,
                                tone = if (diagIsError) VisorColors.Danger else VisorColors.AccentHighlight,
                                prefix = if (diagIsError) "ОШИБКА" else "ГОТОВО",
                            )
                        }

                        VisorStatWell(Modifier.fillMaxWidth()) {
                            VisorText(
                                "СЦЕНА: ${debugPlanetName.ifBlank { "—" }} · БИОМ: ${localizedDebugBiome.uppercase(Locale.US)}",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            VisorSecondaryButton(
                                label = "СЛЕД. ПЛАНЕТА",
                                accent = VisorColors.AccentPrimary,
                                onClick = onCyclePlanet,
                                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                            )
                            VisorSecondaryButton(
                                label = "СЛЕД. БИОМ",
                                accent = VisorColors.AccentPrimary,
                                onClick = onCycleBiome,
                                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                            )
                            VisorSecondaryButton(
                                label = "СБРОС СЦЕНЫ",
                                accent = VisorColors.AccentPrimary,
                                onClick = onResetDebug,
                                modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                            )
                        }

                        VisorDangerButton(
                            label = "СБРОСИТЬ ТЕСТОВУЮ СЕССИЮ",
                            onClick = {
                                runCatching { java.io.File(context.filesDir, "void_alliances_save.json").delete() }
                                onResetSession()
                                sessionDetail = "Сессия сброшена. Выберите командира заново."
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                        )
                        sessionDetail?.let { d ->
                            VisorText(d, style = VisorType.micro, color = VisorColors.TextSecondary, maxLines = 2)
                        }
                    }
                }

                // Компактная строка версии сборки без англоязычных хвостов
                val shaLabel = if (BuildConfig.GIT_SHA == "local") "ЛОКАЛЬНАЯ" else BuildConfig.GIT_SHA.take(7)
                VisorText(
                    "СБОРКА ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · $shaLabel · ВЫПУСК ${BuildConfig.BUILD_RUN}",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary.copy(alpha = 0.75f),
                    maxLines = 1,
                )
            }
            }
        }
    }
}

private fun fullOtaStatus(state: ApkOtaState): String = when (state.phase) {
    ApkOtaPhase.IDLE -> "ПРОВЕРКА ЕЩЁ НЕ ЗАПУСКАЛАСЬ"
    ApkOtaPhase.CHECKING -> "ПРОВЕРКА ОБНОВЛЕНИЙ…"
    ApkOtaPhase.AVAILABLE -> state.detail?.let { "ДОСТУПНА ВЕРСИЯ ${state.versionName} · $it" }
        ?: "ДОСТУПНА ВЕРСИЯ ${state.versionName}"
    ApkOtaPhase.DOWNLOADING -> "ЗАГРУЗКА · ${(state.progress.coerceIn(0f, 1f) * 100f).toInt()}%"
    ApkOtaPhase.DOWNLOADED -> state.detail?.let { "ОБНОВЛЕНИЕ ЗАГРУЖЕНО · $it" }
        ?: "ОБНОВЛЕНИЕ ЗАГРУЖЕНО"
    ApkOtaPhase.NONE -> state.detail?.let { "ВЕРСИЯ АКТУАЛЬНА · $it" } ?: "ВЕРСИЯ АКТУАЛЬНА"
    ApkOtaPhase.ERROR -> state.detail?.let { "ОШИБКА ПРОВЕРКИ: $it" } ?: "ОШИБКА ПРОВЕРКИ: причина неизвестна"
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}

@Preview(name = "Settings 800x360 (1.0x)", widthDp = 800, heightDp = 360, showBackground = true)
@Preview(name = "Settings 800x360 (1.3x)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewSettingsDialog800x360() {
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        SettingsDialog(
            visorVisible = true,
            onToggleVisor = {},
            debugPlanetName = "Helios Prime",
            debugBiomeName = "TERRAN",
            onDismiss = {},
        )
    }
}

@Preview(name = "Visor Top HUD 800x360 (1.0x)", widthDp = 800, heightDp = 72, showBackground = true)
@Preview(name = "Visor Top HUD 800x360 (1.3x)", widthDp = 800, heightDp = 72, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewTopTelemetryBar800x360() {
    Box(Modifier.fillMaxWidth().background(VisorColors.Void).padding(8.dp)) {
        TopTelemetryBar(
            player = PlayerProfile(
                id = "p1",
                nickname = "Commander",
                faction = Faction.AEGIS,
                voidCores = 250L,
                stellarCredits = 1200L,
            ),
            resources = Resources(metal = 12_400.0, gas = 6_200.0, crystals = 1_850.0),
            voidCores = 250L,
            screenLabel = "СИСТЕМА · SOL",
            onProfileClick = {},
            onSettingsClick = {},
            onCosmeticsClick = {},
            onFleetClick = {},
            onContractsClick = {},
            onTechClick = {},
            availableContracts = 3,
            availableTech = 2,
            unreadEmpireEvents = 4,
            pendingAllianceApps = 1,
        )
    }
}
