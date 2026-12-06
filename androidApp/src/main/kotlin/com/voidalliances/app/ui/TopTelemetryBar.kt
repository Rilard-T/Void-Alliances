package com.voidalliances.app.ui

import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.ota.OtaPhase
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale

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
    onJournalClick: () -> Unit = {},
    unreadEmpireEvents: Int = 0,
    hasRaidUnread: Boolean = false,
    speedLabel: String = "1X",
    onCycleSpeed: () -> Unit = {},
    onDevClick: () -> Unit = {},
    actionsVisible: Boolean = true,
    themeAccent: Color = player.faction.visorAccent(),
    themeSecondary: Color = player.faction.visorSecondary(),
    modifier: Modifier = Modifier,
) {
    val accent = themeAccent
    val barShape = remember { TacticalChamferShape(6.dp) }
    val barBg = LocalVisorPalette.current.panelBg
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clip(barShape)
            .background(barBg.copy(alpha = 0.90f), barShape)
            .border(1.dp, accent.copy(alpha = 0.40f), barShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        val compact = compactOverride ?: (maxWidth < 680.dp)
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val tightText = density.fontScale > 1.15f

        // Ширины и выбор подписей считаются по фактическому тексту (TextMeasurer):
        // кнопки не обрезают надпись, а длинные варианты берутся только тогда,
        // когда весь ряд гарантированно влезает в доступную ширину.
        fun textWidth(text: String, style: TextStyle): Dp =
            with(density) { measurer.measure(text.uppercase(Locale.US), style).size.width.toDp() }

        fun buttonWidth(label: String): Dp = textWidth(label, VisorType.micro) + 10.dp

        val allianceLong = buildString {
            append("АЛЬЯНС")
            if (pendingAllianceApps > 0) append(" +$pendingAllianceApps")
        }
        val allianceShort = buildString {
            append("АЛЬ")
            if (pendingAllianceApps > 0) append("+$pendingAllianceApps")
        }
        val journalLong = buildString {
            append("ЖУРНАЛ")
            if (unreadEmpireEvents > 0) append(" $unreadEmpireEvents")
        }
        val journalShort = buildString {
            append("ЖУР")
            if (unreadEmpireEvents > 0) append("$unreadEmpireEvents")
        }
        val cosmeticsLong = "КОСМЕТИКА"
        val cosmeticsShort = "КОСМ"
        val resourceText =
            "М${formatAmount(resources.metal)}·Г${formatAmount(resources.gas)}" +
                "·К${formatAmount(resources.crystals)}·VC$voidCores"
        val denseResourceStyle = VisorType.micro.copy(fontSize = 6.sp, letterSpacing = 0.1.sp)
        val avatarSize = if (compact) 20.dp else 22.dp
        val factionTextWidth = 10.dp + 3.dp + textWidth(player.faction.shortTag(), VisorType.micro) + 8.dp
        val settingsIconOnlyWidth = 24.dp
        val settingsDenseWidth = 20.dp
        val settingsWithTextWidth = 12.dp + 4.dp + textWidth("SET", VisorType.micro) + 12.dp

        fun clusterWidth(
            short: Boolean,
            dense: Boolean,
            nickCap: Dp,
            factionIconOnly: Boolean,
        ): Dp {
            val actionGap = if (dense) 2.dp else if (short) 3.dp else 4.dp
            val clusterGap = if (dense) 3.dp else if (short) 4.dp else 6.dp
            val nick = minOf(textWidth(player.nickname, VisorType.label), nickCap)
            val faction = if (factionIconOnly) 18.dp else factionTextWidth
            val resourceStyle = if (dense) denseResourceStyle else VisorType.micro
            val resourcesBlock = textWidth(resourceText, resourceStyle) + if (dense) 8.dp else 12.dp
            val actionWidths = buildList {
                if (actionsVisible) {
                    add(buttonWidth(if (short) allianceShort else allianceLong))
                    add(buttonWidth(if (short) journalShort else journalLong))
                    add(buttonWidth(speedLabel))
                    add(buttonWidth("DEV"))
                }
                if (onCosmeticsClick != null) {
                    add(buttonWidth(if (short) cosmeticsShort else cosmeticsLong))
                }
                if (settingsVisible) {
                    add(
                        when {
                            !compact -> settingsWithTextWidth
                            dense -> settingsDenseWidth
                            else -> settingsIconOnlyWidth
                        },
                    )
                }
            }
            val actionsBlock = actionWidths.fold(0.dp) { acc, item -> acc + item } +
                actionGap * (actionWidths.size - 1).coerceAtLeast(0)
            val leftBlock = avatarSize + 5.dp + nick + 5.dp + faction
            return leftBlock + resourcesBlock + actionsBlock + clusterGap * 2
        }

        val contentWidth = maxWidth - 20.dp
        val fullFits = clusterWidth(
            short = false,
            dense = false,
            nickCap = 124.dp,
            factionIconOnly = false,
        ) <= contentWidth
        val shortFits = clusterWidth(
            short = true,
            dense = false,
            nickCap = if (compact) 64.dp else 96.dp,
            factionIconOnly = false,
        ) <= contentWidth
        val shortLabels = compact || tightText || !fullFits
        // Третий уровень — только когда даже короткие подписи не влезают.
        val dense = shortLabels && !shortFits
        val nickCap = when {
            dense -> 44.dp
            shortLabels -> if (compact) 64.dp else 96.dp
            else -> 124.dp
        }
        val factionIconOnly = dense
        val rowSpacing = if (dense) 2.dp else if (shortLabels) 3.dp else 4.dp
        val clusterSpacing = if (dense) 3.dp else if (shortLabels) 4.dp else 6.dp
        val allianceLabel = if (shortLabels) allianceShort else allianceLong
        val allianceWidth = buttonWidth(allianceLabel)
        val journalLabel = if (shortLabels) journalShort else journalLong
        val journalWidth = buttonWidth(journalLabel)
        val speedWidth = buttonWidth(speedLabel)
        val devWidth = buttonWidth("DEV")
        val cosmeticsLabel = if (shortLabels) cosmeticsShort else cosmeticsLong
        val cosmeticsWidth = buttonWidth(cosmeticsLabel)
        val resourceStyle = if (dense) denseResourceStyle else VisorType.micro
        val resourcePaddingH = if (dense) 4.dp else if (shortLabels) 6.dp else 9.dp
        val currentOnProfileClick by rememberUpdatedState(onProfileClick)
        val currentOnSettingsClick by rememberUpdatedState(onSettingsClick)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(clusterSpacing),
        ) {
            // Left: avatar + nickname + faction emblem/tag
            Row(
                modifier = Modifier.pointerInput(Unit) { detectTapGestures { currentOnProfileClick() } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerAvatar(player.faction, player.nickname, size = avatarSize)
                Spacer(Modifier.width(5.dp))
                VisorText(
                    player.nickname.uppercase(Locale.US),
                    style = VisorType.label,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.widthIn(max = nickCap),
                )
                Spacer(Modifier.width(5.dp))
                FactionTag(player.faction, iconOnly = factionIconOnly)
            }

            Spacer(Modifier.weight(1f))

            // Center: склад выбранной планеты (траты — только из него).
            Row(
                modifier = Modifier
                    .background(VisorColors.Void.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                    .padding(horizontal = resourcePaddingH, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(
                    if (dense) 4.dp else if (shortLabels) 6.dp else 10.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (shortLabels) {
                    VisorText(
                        resourceText,
                        style = resourceStyle,
                        color = VisorColors.TextPrimary,
                    )
                } else {
                    ResourceReadout("MTL", resources.metal, VisorColors.Metal)
                    ResourceReadout("GAS", resources.gas, VisorColors.Gas)
                    ResourceReadout("CRY", resources.crystals, VisorColors.Crystals)
                    ResourceReadout("VC", voidCores.toDouble(), VisorColors.VoidCores)
                }
            }

            Spacer(Modifier.weight(1f))

            // Right: тактические действия (АЛЬЯНС, ЖУРНАЛ, 1X..60X, DEV, Настройки)
            Row(
                horizontalArrangement = Arrangement.spacedBy(rowSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (actionsVisible) {
                    VisorButton(
                        label = allianceLabel,
                        accent = if (pendingAllianceApps > 0) VisorColors.VoidCores else themeSecondary,
                        onClick = onAllianceClick,
                        modifier = Modifier.width(allianceWidth).height(22.dp),
                    )
                    VisorButton(
                        label = journalLabel,
                        accent = when {
                            hasRaidUnread -> VisorColors.PirateRaid
                            unreadEmpireEvents > 0 -> themeSecondary
                            else -> VisorColors.TextDim
                        },
                        onClick = onJournalClick,
                        modifier = Modifier.width(journalWidth).height(22.dp),
                    )
                    VisorButton(
                        label = speedLabel,
                        accent = themeSecondary,
                        onClick = onCycleSpeed,
                        modifier = Modifier.width(speedWidth).height(22.dp),
                    )
                    VisorButton(
                        label = "DEV",
                        accent = themeSecondary,
                        onClick = onDevClick,
                        modifier = Modifier.width(devWidth).height(22.dp),
                    )
                }
                onCosmeticsClick?.let { openCosmetics ->
                    val currentOnCosmeticsClick by rememberUpdatedState(openCosmetics)
                    VisorButton(
                        label = cosmeticsLabel,
                        accent = themeSecondary,
                        onClick = { currentOnCosmeticsClick() },
                        modifier = Modifier.width(cosmeticsWidth).height(22.dp),
                    )
                }
                if (settingsVisible) {
                    Row(
                        modifier = Modifier
                            .height(22.dp)
                            .background(VisorColors.Panel.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
                            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                            .pointerInput(Unit) { detectTapGestures { currentOnSettingsClick() } }
                            .padding(horizontal = if (dense && compact) 4.dp else 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(
                            imageVector = VisorIcons.Settings,
                            tint = accent,
                            size = 12.dp,
                        )
                        if (!compact) {
                            VisorText("SET", style = VisorType.micro, color = VisorColors.TextPrimary)
                        }
                    }
                }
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
            .border(1.dp, VisorColors.VesperaAccent.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
            .background(VisorColors.VesperaAccent.copy(alpha = 0.08f), RoundedCornerShape(2.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        VisorText("PROTECTORATE", style = VisorType.micro, color = VisorColors.VesperaAccent)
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
    var lightPreset by remember { mutableStateOf(PlanetLightSettings.preset) }
    var emissive by remember { mutableStateOf(PlanetLightSettings.emissive) }
    var markers by remember { mutableStateOf(PlanetLightSettings.showMarkers) }
    var effects by remember { mutableStateOf(PlanetLightSettings.effectsEnabled) }
    var sound by remember { mutableStateOf(PlanetLightSettings.soundEnabled) }
    var vibro by remember { mutableStateOf(PlanetLightSettings.vibrationEnabled) }
    var gfx by remember { mutableStateOf(PlanetLightSettings.graphicsQuality) }
    var sessionDetail by remember { mutableStateOf<String?>(null) }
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
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        VisorModalBackdrop(
            onDismiss = onDismiss,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
            VisorPanel(
                accent = accent,
                containerAlpha = 0.98f,
                consumeClicks = true,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = spec.modalMaxWidth.coerceAtMost(460.dp))
                    .heightIn(max = (maxHeight * 0.90f).coerceAtLeast(220.dp)),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText("НАСТРОЙКИ", style = VisorType.title, color = VisorColors.TextPrimary)
                    VisorButton(
                        label = "[ X ]",
                        accent = VisorColors.TextDim,
                        onClick = onDismiss,
                        modifier = Modifier.width(48.dp).height(22.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
            VisorText("VISOR DISPLAY", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = if (visorVisible) "HIDE VISOR" else "SHOW VISOR",
                accent = accent,
                onClick = onToggleVisor,
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            Spacer(Modifier.height(10.dp))
            VisorText("ЦВЕТОВАЯ ТЕМА ИНТЕРФЕЙСА", style = VisorType.micro, color = VisorColors.TextDim)
            VisorText(
                "АКТИВНА: " + if (themeMode == UiThemeMode.BY_SPECIES) {
                    "ПО ВИДУ (${playerFaction.shortTag()})"
                } else {
                    themeMode.label
                },
                style = VisorType.micro,
                color = accent,
            )
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                UiThemeMode.entries.forEach { mode ->
                    val selected = themeMode == mode
                    val modeAccent = mode.resolveFaction(playerFaction).visorAccent()
                    VisorButton(
                        label = if (selected) "✓ ${mode.label}" else mode.label,
                        accent = if (selected) modeAccent else VisorColors.TextDim,
                        onClick = { onSelectThemeMode(mode) },
                        modifier = Modifier.weight(1f).height(24.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            VisorText("ОСВЕЩЕНИЕ ПЛАНЕТЫ", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PlanetLightSettings.Preset.entries.forEach { p ->
                    val selected = lightPreset == p
                    VisorButton(
                        label = p.name,
                        accent = if (selected) VisorColors.VesperaAccent else accent,
                        onClick = {
                            lightPreset = p
                            PlanetLightSettings.savePreset(context, p)
                        },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            VisorText("EMISSIVE: ${String.format(java.util.Locale.US, "%.2f", emissive)}", style = VisorType.micro, color = VisorColors.TextDim)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(0f, 0.5f, 1f, 1.5f, 2f, 3f).forEach { v ->
                    val selected = kotlin.math.abs(emissive - v) < 0.01f
                    VisorButton(
                        label = String.format(java.util.Locale.US, "%.1f", v),
                        accent = if (selected) VisorColors.VesperaAccent else accent,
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
                listOf("LOW" to 0, "MED" to 1, "HIGH" to 2).forEach { (label, v) ->
                    val selected = gfx == v
                    VisorButton(
                        label = label,
                        accent = if (selected) VisorColors.VesperaAccent else accent,
                        onClick = {
                            gfx = v
                            PlanetLightSettings.saveGraphicsQuality(context, v)
                        },
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            @Composable fun toggleRow(label: String, value: Boolean, key: String, onChange: (Boolean) -> Unit) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    VisorText(label, style = VisorType.micro, color = VisorColors.TextPrimary)
                    VisorButton(
                        label = if (value) "ON" else "OFF",
                        accent = if (value) VisorColors.KryosAccent else VisorColors.ProgressAttack,
                        onClick = {
                            val nv = !value
                            onChange(nv)
                            PlanetLightSettings.saveToggle(context, key, nv)
                        },
                        modifier = Modifier.width(60.dp).height(20.dp),
                    )
                }
            }
            toggleRow("МАРКЕРЫ", markers, PlanetLightSettings.KEY_MARKERS) { markers = it }
            toggleRow("ЭФФЕКТЫ", effects, PlanetLightSettings.KEY_EFFECTS) { effects = it }
            toggleRow("ЗВУК", sound, PlanetLightSettings.KEY_SOUND) { sound = it }
            toggleRow("ВИБРООТКЛИК", vibro, PlanetLightSettings.KEY_VIBRO) { vibro = it }
            Spacer(Modifier.height(10.dp))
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
            VisorText("OTA ASSETS", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorText(
                if (ota.cacheEmpty) "КЭШ: встроенные ассеты APK"
                else "КЭШ: ревизия ${ota.version} · ${ota.storedAssets}/${ota.declaredAssets} файлов · ${formatCacheSize(ota.storedBytes)}",
                style = VisorType.micro,
                color = if (ota.cacheEmpty) VisorColors.TextDim else VisorColors.KryosAccent,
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
            VisorText("СЕССИЯ", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = "СБРОСИТЬ ТЕСТОВУЮ СЕССИЮ",
                accent = VisorColors.ProgressAttack,
                onClick = {
                    runCatching { java.io.File(context.filesDir, "void_alliances_save.json").delete() }
                    onResetSession()
                    sessionDetail = "Сессия сброшена. Выберите командира заново."
                },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            sessionDetail?.let { d ->
                Spacer(Modifier.height(2.dp))
                VisorText(d, style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
            }
                }
            }
        }
    }
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}
