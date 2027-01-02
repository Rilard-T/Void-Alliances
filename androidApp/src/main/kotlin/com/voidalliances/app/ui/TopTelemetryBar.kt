package com.voidalliances.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import com.voidalliances.app.BuildConfig
import com.voidalliances.app.R
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.notifications.AttackNotificationScheduler
import com.voidalliances.app.ota.ApkOtaPhase
import com.voidalliances.app.ota.ApkOtaState
import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaUpdater
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.ota.OtaPhase
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudScalePrefs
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CutCornerShape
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
            formatAmount(value),
            style = VisorType.micro.copy(fontFeatureSettings = "tnum"),
            color = VisorColors.TextPrimary,
            // Минимальная ширина слота: при тике добычи иконки соседей не дрожат.
            modifier = Modifier.widthIn(min = if (iconSize >= 12.dp) 26.dp else 24.dp),
        )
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
    /** [V27-05] Масштаб HUD: `90 / 100 / 110%`, по умолчанию `100%`. */
    hudScale: Int = HudScalePrefs.DEFAULT,
    onSelectHudScale: (Int) -> Unit = {},
    debugPlanetName: String = "",
    debugBiomeName: String = "",
    onCyclePlanet: () -> Unit = {},
    onCycleBiome: () -> Unit = {},
    onResetDebug: () -> Unit = {},
    onResetSession: () -> Unit = {},
    /** [V41-polish2] Вход в `КОСМЕТИКУ` из `НАСТРОЕК` (кнопки нет в верхнем баре). */
    onOpenCosmetics: (() -> Unit)? = null,
    /** [V41-polish2] Вход в `АЛЬЯНС` из `НАСТРОЕК` (флажок скрыт на СИСТЕМЕ/БАЗЕ). */
    onOpenAlliance: (() -> Unit)? = null,
    /** [V43] Вход в `DEV MENU` прямо из `НАСТРОЕК` (тумблер `HUD: V41 / LEGACY`). */
    onOpenDevMenu: (() -> Unit)? = null,
    /** [V43] Текущая скорость времени для переключателя в системном блоке. */
    speedLabel: String? = null,
    onCycleSpeed: (() -> Unit)? = null,
    onRequestExit: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val otaScope = rememberCoroutineScope()
    val ota by OtaAssets.state.collectAsState()
    val fullOta by OtaUpdater.state.collectAsState()
    // [V65d-2] Единственный живой контрол яркости рендера V65b (`StarSystemRenderer` -> `uEmissiveStrength`).
    var emissive by remember { mutableStateOf(PlanetLightSettings.emissive) }
    var markers by remember { mutableStateOf(PlanetLightSettings.showMarkers) }
    var effects by remember { mutableStateOf(PlanetLightSettings.effectsEnabled) }
    var sound by remember { mutableStateOf(PlanetLightSettings.soundEnabled) }
    var vibro by remember { mutableStateOf(PlanetLightSettings.vibrationEnabled) }
    var attackNotifications by remember { mutableStateOf(PlanetLightSettings.attackNotificationsEnabled) }
    var gfx by remember { mutableStateOf(PlanetLightSettings.graphicsQuality) }
    var renderProfile by remember { mutableStateOf(PlanetLightSettings.renderProfile) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var confirmAccountExit by remember { mutableStateOf(false) }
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
                reportDiagnostics("Сохранение экспортировано")
            }.onFailure {
                reportDiagnostics("Ошибка экспорта: ${it.message ?: "файл недоступен"}", true)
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
                val root = Json.parseToJsonElement(text).jsonObject
                require(root.containsKey("player") && root.containsKey("planets")) {
                    "в файле нет профиля и планет"
                }
                text
            }
            parsed.onSuccess { text ->
                runCatching { saveFile.writeText(text) }.onSuccess {
                    reportDiagnostics("Сохранение импортировано, перезагрузка…")
                    (context as? android.app.Activity)?.recreate()
                }.onFailure {
                    reportDiagnostics("Ошибка записи: ${it.message ?: "нет доступа"}", true)
                }
            }.onFailure {
                reportDiagnostics("Неверный файл сохранения: ${it.message ?: "формат"}", true)
            }
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        attackNotifications = granted
        PlanetLightSettings.saveToggle(context, PlanetLightSettings.KEY_ATTACK_NOTIFICATIONS, granted)
        if (!granted) {
            AttackNotificationScheduler.cancelAll(context)
            reportDiagnostics("Разрешение на уведомления не выдано в системе", true)
        }
    }
    LaunchedEffect(Unit) {
        PlanetLightSettings.load(context)
        OtaAssets.initialize(context)
        OtaAssets.refresh()
        emissive = PlanetLightSettings.emissive
        markers = PlanetLightSettings.showMarkers
        effects = PlanetLightSettings.effectsEnabled
        sound = PlanetLightSettings.soundEnabled
        vibro = PlanetLightSettings.vibrationEnabled
        attackNotifications = PlanetLightSettings.attackNotificationsEnabled &&
            AttackNotificationScheduler.hasNotificationPermission(context)
        gfx = PlanetLightSettings.graphicsQuality
        renderProfile = PlanetLightSettings.renderProfile
    }
    val otaUpdateReady = fullOta.phase == ApkOtaPhase.AVAILABLE || fullOta.phase == ApkOtaPhase.DOWNLOADED
    BackHandler(
        onBack = {
            if (confirmAccountExit) confirmAccountExit = false else onDismiss()
        },
    )

    @Composable
    fun compactToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
        VisorStatWell(
            modifier = Modifier.fillMaxWidth().heightIn(min = 22.dp),
            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 1.dp),
        ) {
            VisorText(
                label,
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            VisorTacticalToggle(
                checked = checked,
                onCheckedChange = onToggle,
                accent = VisorColors.AccentPrimary,
            )
        }
    }

    @Composable
    fun graphicsSection() {
        VisorPanelShell(
            accent = VisorColors.AccentPrimary,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                HudGlyph(icon = HudIcons.Bolt, size = 13.dp, tint = HudColors.Accent)
                VisorText("ГРАФИКА", style = VisorType.label, color = VisorColors.AccentHighlight)
            }

            VisorText("Качество графики", style = VisorType.micro, color = VisorColors.TextSecondary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("НИЗКОЕ" to 0, "СРЕДНЕЕ" to 1, "ВЫСОКОЕ" to 2).forEach { (label, v) ->
                    VisorChip(
                        label = label,
                        selected = gfx == v,
                        accent = VisorColors.AccentPrimary,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        onClick = {
                            gfx = v
                            PlanetLightSettings.saveGraphicsQuality(context, v)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                }
            }

            VisorText("Профиль 3D-рендера", style = VisorType.micro, color = VisorColors.TextSecondary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    "ПЛАВНЫЙ" to PlanetLightSettings.RENDER_PROFILE_SMOOTH,
                    "ЭКОНОМ" to PlanetLightSettings.RENDER_PROFILE_ECONOMY,
                ).forEach { (label, v) ->
                    VisorChip(
                        label = label,
                        selected = renderProfile == v,
                        accent = VisorColors.AccentPrimary,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        onClick = {
                            renderProfile = v
                            PlanetLightSettings.saveRenderProfile(context, v)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                }
            }

            val brightnessPresets = remember {
                listOf(
                    "0%" to 0f,
                    "50%" to 0.5f,
                    "100%" to 1.0f,
                    "150%" to 1.5f,
                    "200%" to 2.0f,
                )
            }
            val activeBrightness = brightnessPresets.minByOrNull { kotlin.math.abs(it.second - emissive) }?.second ?: 1.0f
            VisorText(
                "Яркость подсветки планет · ${(emissive * 100f).toInt()}%",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                brightnessPresets.forEach { (label, v) ->
                    VisorChip(
                        label = label,
                        selected = kotlin.math.abs(activeBrightness - v) < 0.05f,
                        accent = VisorColors.AccentPrimary,
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 2.dp),
                        onClick = {
                            emissive = v
                            PlanetLightSettings.saveEmissive(context, v)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                }
            }

            compactToggleRow("Визуальные эффекты", effects) { next ->
                effects = next
                PlanetLightSettings.saveToggle(context, PlanetLightSettings.KEY_EFFECTS, next)
            }
            compactToggleRow("Маркеры на карте", markers) { next ->
                markers = next
                PlanetLightSettings.saveToggle(context, PlanetLightSettings.KEY_MARKERS, next)
            }
        }
    }

    @Composable
    fun audioHudSection() {
        VisorPanelShell(
            accent = VisorColors.AccentPrimary,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                HudGlyph(icon = HudIcons.NavSystem, size = 13.dp, tint = HudColors.Accent)
                VisorText("ЗВУК И HUD", style = VisorType.label, color = VisorColors.AccentHighlight)
            }

            VisorStatWell(
                modifier = Modifier.fillMaxWidth().heightIn(min = 22.dp),
                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 1.dp),
            ) {
                VisorText(
                    "Масштаб HUD",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 68.dp, max = 96.dp),
                )
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HudScalePrefs.PRESETS.forEach { preset ->
                        VisorChip(
                            label = "$preset%",
                            selected = hudScale == preset,
                            accent = VisorColors.AccentPrimary,
                            onClick = { onSelectHudScale(preset) },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 22.dp),
                        )
                    }
                }
            }

            compactToggleRow("Тактические звуки", sound) { next ->
                sound = next
                PlanetLightSettings.saveToggle(context, PlanetLightSettings.KEY_SOUND, next)
                if (next) TacticalAudioEngine.play(TacticalSound.UI_TAP)
            }
            compactToggleRow("Виброотклик", vibro) { next ->
                vibro = next
                PlanetLightSettings.saveToggle(context, PlanetLightSettings.KEY_VIBRO, next)
            }
            compactToggleRow("Уведомления об атаках", attackNotifications) { next ->
                if (!next) {
                    attackNotifications = false
                    PlanetLightSettings.saveToggle(context, PlanetLightSettings.KEY_ATTACK_NOTIFICATIONS, false)
                    AttackNotificationScheduler.cancelAll(context)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !AttackNotificationScheduler.hasNotificationPermission(context)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    attackNotifications = true
                    PlanetLightSettings.saveToggle(context, PlanetLightSettings.KEY_ATTACK_NOTIFICATIONS, true)
                }
            }
            compactToggleRow("Контур визора", visorVisible) {
                onToggleVisor()
            }

            if (onOpenCosmetics != null || onOpenAlliance != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    onOpenCosmetics?.let { open ->
                        VisorSecondaryButton(
                            label = "КОСМЕТИКА",
                            accent = VisorColors.AccentPrimary,
                            leading = { HudGlyph(HudIcons.Crystal, 11.dp, HudColors.Accent) },
                            onClick = open,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 22.dp),
                        )
                    }
                    onOpenAlliance?.let { open ->
                        VisorSecondaryButton(
                            label = "АЛЬЯНС",
                            accent = VisorColors.AccentPrimary,
                            leading = { HudGlyph(HudIcons.Emblem, 11.dp, HudColors.Accent) },
                            onClick = open,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 22.dp),
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun profileSystemSection() {
        VisorPanelShell(
            accent = VisorColors.AccentPrimary,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // [V65d-2] Блок профиля и выхода перенесён наверх правой колонки (вне правого нижнего угла)
            // и защищён явным подтверждением от случайного тапа.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HudGlyph(icon = HudIcons.Emblem, size = 13.dp, tint = HudColors.Accent)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    VisorText("ПРОФИЛЬ И СИСТЕМА", style = VisorType.label, color = VisorColors.AccentHighlight)
                    VisorText(
                        "${playerFaction.displayNameRu} · сборка ${BuildConfig.VERSION_NAME}",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 1,
                    )
                }
                VisorSecondaryButton(
                    label = "ПРОФИЛЬ / ВЫХОД",
                    accent = VisorColors.Warning,
                    labelColor = VisorColors.HudAmber,
                    borderColor = VisorColors.Warning.copy(alpha = 0.55f),
                    onClick = { confirmAccountExit = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    modifier = Modifier.heightIn(min = 22.dp),
                )
            }

            VisorPressableBox(
                onClick = { showDiagnostics = !showDiagnostics },
                accent = VisorColors.AccentPrimary,
                fill = VisorColors.BgDeep.copy(alpha = 0.86f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HudGlyph(icon = HudIcons.Wrench, size = 13.dp, tint = HudColors.Accent)
                    VisorText(
                        "Обновления и сохранения",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (otaUpdateReady) {
                        VisorBadge(text = "ДОСТУПНО", color = VisorColors.Warning)
                    }
                    VisorIcon(
                        imageVector = if (showDiagnostics) VisorIcons.ChevronUp else VisorIcons.ChevronDown,
                        tint = VisorColors.AccentPrimary,
                        size = 13.dp,
                    )
                }
            }

            if (showDiagnostics) {
                VisorStatWell(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        VisorText(
                            "Установлено: ${OtaUpdater.localBuildLabel()}",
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
                            maxLines = 2,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    VisorSecondaryButton(
                        label = if (fullOta.phase == ApkOtaPhase.CHECKING) "ПРОВЕРКА…" else "ПРОВЕРИТЬ APK",
                        accent = VisorColors.AccentPrimary,
                        enabled = fullOta.phase != ApkOtaPhase.CHECKING && fullOta.phase != ApkOtaPhase.DOWNLOADING,
                        onClick = {
                            OtaUpdater.initialize(context)
                            OtaUpdater.checkForUpdates(otaScope)
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 25.dp),
                    )
                    VisorSecondaryButton(
                        label = if (ota.busy) "РЕСУРСЫ…" else "ОБНОВИТЬ ПАК",
                        accent = VisorColors.AccentPrimary,
                        enabled = !ota.busy,
                        onClick = { OtaAssets.checkForUpdates(otaScope) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 25.dp),
                    )
                }
                when (fullOta.phase) {
                    ApkOtaPhase.AVAILABLE -> VisorPrimaryButton(
                        label = "СКАЧАТЬ ОБНОВЛЕНИЕ",
                        accent = VisorColors.AccentPrimary,
                        onClick = { OtaUpdater.startDownload(otaScope) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                    )
                    ApkOtaPhase.DOWNLOADED -> VisorPrimaryButton(
                        label = "УСТАНОВИТЬ ОБНОВЛЕНИЕ",
                        accent = VisorColors.AccentPrimary,
                        onClick = { OtaUpdater.install(context) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                    )
                    else -> Unit
                }
                ota.progress?.let { fraction ->
                    VisorProgressBar(fraction = fraction, fillColor = VisorColors.AccentHighlight)
                }
                VisorText(
                    if (ota.cacheEmpty) {
                        "Пакет ресурсов: встроенные файлы сборки"
                    } else {
                        "Кэш ресурсов: ревизия ${ota.version} · ${ota.storedAssets}/${ota.declaredAssets} файлов (${formatCacheSize(ota.storedBytes)})"
                    },
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    VisorSecondaryButton(
                        label = "ЛОГ",
                        accent = VisorColors.AccentPrimary,
                        onClick = {
                            val entries = DevLog.entries.value
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText("Журнал Void Alliances", entries.joinToString("\n")),
                            )
                            reportDiagnostics("Скопировано строк журнала: ${entries.size}")
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 25.dp),
                    )
                    VisorSecondaryButton(
                        label = "ЭКСПОРТ",
                        accent = VisorColors.AccentPrimary,
                        onClick = {
                            if (saveFile.exists()) {
                                exportSaveLauncher.launch("void_alliances_save.json")
                            } else {
                                reportDiagnostics("Файл сохранения ещё не создан", true)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 25.dp),
                    )
                    VisorSecondaryButton(
                        label = "ИМПОРТ",
                        accent = VisorColors.AccentPrimary,
                        onClick = { importSaveLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 25.dp),
                    )
                    if (!ota.cacheEmpty) {
                        VisorSecondaryButton(
                            label = "КЭШ ✕",
                            accent = VisorColors.Warning,
                            enabled = !ota.busy,
                            onClick = { OtaAssets.resetCache(otaScope) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.heightIn(min = 25.dp),
                        )
                    }
                }
                diagStatus?.let { message ->
                    VisorToast(
                        message = message,
                        tone = if (diagIsError) VisorColors.Danger else VisorColors.AccentHighlight,
                        prefix = if (diagIsError) "ОШИБКА" else "ГОТОВО",
                    )
                }
            }

            // [V65d-2] Неприметная служебная строка внизу секции системы без навязчивого RESET.
            if (onCycleSpeed != null || onOpenDevMenu != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 3.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (onCycleSpeed != null) {
                        VisorText(
                            "Темп симуляции:",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                        )
                        VisorChip(
                            label = speedLabel ?: "1x",
                            selected = (speedLabel ?: "1x") != "1x",
                            accent = VisorColors.AccentPrimary,
                            onClick = onCycleSpeed,
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 22.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (onOpenDevMenu != null) {
                        VisorSecondaryButton(
                            label = "DEV MENU",
                            accent = VisorColors.BorderSubtle,
                            labelColor = VisorColors.TextSecondary,
                            borderColor = VisorColors.BorderSubtle.copy(alpha = 0.75f),
                            onClick = onOpenDevMenu,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 22.dp),
                        )
                    }
                }
            }
        }
    }

    VisorModalBackdrop(onDismiss = onDismiss) {
        val twoColumns = maxWidth >= 520.dp
        VisorPanel(
            accent = VisorColors.AccentPrimary,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VisorModalHeader(
                    title = "НАСТРОЙКИ",
                    subtitle = "Графика, звук, интерфейс и параметры профиля",
                    hudIcon = HudIcons.Settings,
                    onClose = onDismiss,
                    accent = VisorColors.AccentPrimary,
                )
                if (twoColumns) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .scrollEdgeFade()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            graphicsSection()
                        }
                        // [V65h-2] Правая колонка компактнее: при HUD 90–100% обе секции
                        // помещаются без лишнего внутреннего скролла, шапка «ЗВУК И HUD»
                        // остаётся у верхней границы, а `DEV MENU` не прилипает к углу.
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 1.dp, bottom = 12.dp, end = 3.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            audioHudSection()
                            profileSystemSection()
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .scrollEdgeFade()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        graphicsSection()
                        audioHudSection()
                        profileSystemSection()
                    }
                }
            }
        }

        if (confirmAccountExit) {
            VisorModalBackdrop(
                onDismiss = { confirmAccountExit = false },
                compact = true,
            ) {
                VisorPanel(
                    accent = VisorColors.Warning,
                    containerAlpha = 0.99f,
                    consumeClicks = true,
                    contentPadding = PaddingValues(12.dp),
                    frameRes = R.drawable.hud_modal_frame_compact,
                    modifier = Modifier
                        .fillMaxWidth(visorCompactModalWidthFraction())
                        .widthIn(max = 430.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VisorModalHeader(
                            title = "ПРОФИЛЬ И ВЫХОД",
                            subtitle = "Подтвердите действие с текущей сессией",
                            hudIcon = HudIcons.Emblem,
                            accent = VisorColors.Warning,
                            onClose = { confirmAccountExit = false },
                        )
                        VisorText(
                            "Прогресс колоний и флотов сохраняется автоматически. Смена профиля сбросит текущую сессию и откроет выбор нового командира.",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 4,
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            VisorPrimaryButton(
                                label = "ОТМЕНА",
                                accent = VisorColors.AccentPrimary,
                                onClick = { confirmAccountExit = false },
                                modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                            )
                            if (onRequestExit != null) {
                                VisorSecondaryButton(
                                    label = "ЗАКРЫТЬ ИГРУ",
                                    accent = VisorColors.AccentPrimary,
                                    onClick = {
                                        confirmAccountExit = false
                                        onRequestExit()
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                                )
                            }
                            VisorDangerButton(
                                label = "ВЫЙТИ ИЗ ПРОФИЛЯ",
                                onClick = {
                                    confirmAccountExit = false
                                    runCatching { saveFile.delete() }
                                    onResetSession()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * [V52] Тактический тумблер Visor HUD v2.2: скошенный тёмный трек с
 * циановой обводкой и угловатым ползунком вместо Material-свитча.
 */
@Composable
internal fun VisorTacticalToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color = VisorColors.AccentPrimary,
    modifier: Modifier = Modifier,
) {
    val shape = remember { CutCornerShape(4.dp) }
    val border = if (checked) VisorColors.AccentHighlight else VisorColors.BorderSubtle
    val fill = if (checked) VisorColors.AccentSoftFill else VisorColors.BgDeep.copy(alpha = 0.90f)
    Box(
        modifier = modifier
            .height(20.dp)
            .width(42.dp)
            .clip(shape)
            .background(fill, shape)
            .border(1.dp, border, shape)
            .pointerInput(checked) {
                detectTapGestures { onCheckedChange(!checked) }
            }
            .padding(horizontal = 3.dp, vertical = 3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .height(14.dp)
                .width(18.dp)
                .background(
                    if (checked) VisorColors.AccentHighlight else VisorColors.TextSecondary.copy(alpha = 0.60f),
                    CutCornerShape(2.dp),
                ),
        )
    }
}

private fun fullOtaStatus(state: ApkOtaState): String = when (state.phase) {
    ApkOtaPhase.IDLE -> "Проверка обновлений ещё не запускалась"
    ApkOtaPhase.CHECKING -> "Проверка обновлений…"
    ApkOtaPhase.AVAILABLE -> state.detail?.let { "Доступна версия ${state.versionName} · $it" }
        ?: "Доступна версия ${state.versionName}"
    ApkOtaPhase.DOWNLOADING -> "Загрузка · ${(state.progress.coerceIn(0f, 1f) * 100f).toInt()}%"
    ApkOtaPhase.DOWNLOADED -> state.detail?.let { "Обновление загружено · $it" }
        ?: "Обновление загружено"
    ApkOtaPhase.NONE -> state.detail?.let { "Версия актуальна · $it" } ?: "Версия актуальна"
    ApkOtaPhase.ERROR -> state.detail?.let { "Ошибка проверки: $it" } ?: "Ошибка проверки: причина неизвестна"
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
