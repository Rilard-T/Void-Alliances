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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
    settingsVisible: Boolean = true,
    compactOverride: Boolean? = null,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .background(Brush.horizontalGradient(listOf(VisorColors.Void.copy(alpha = 0.84f), VisorColors.Panel.copy(alpha = 0.68f))))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        // На узких экранах три блока не помещаются рядом: сжимаем подписи и
        // складываем казну в одну строку, чтобы элементы не наезжали друг на
        // друга и SETTINGS не оказывался под цифрами ресурсов.
        val compact = compactOverride ?: (maxWidth < 560.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: avatar + nickname (+ faction tag на широких экранах)
            Row(
                modifier = Modifier.pointerInput(Unit) { detectTapGestures { onProfileClick() } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerAvatar(player.faction, player.nickname, size = if (compact) 20.dp else 22.dp)
                Spacer(Modifier.width(if (compact) 5.dp else 7.dp))
                VisorText(
                    player.nickname.uppercase(Locale.US),
                    style = VisorType.label,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.widthIn(max = if (compact) 76.dp else 150.dp),
                )
                if (!compact) {
                    Spacer(Modifier.width(6.dp))
                    FactionTag(player.faction)
                }
            }

            Spacer(Modifier.weight(1f))

            // Center: склад выбранной планеты (траты — только из него).
            if (compact) {
                VisorText(
                    "М${formatAmount(resources.metal)}·Г${formatAmount(resources.gas)}" +
                        "·К${formatAmount(resources.crystals)}·VC$voidCores",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // «ПЛ» = выбранная планета: траты идут с её склада.
                    VisorText("ПЛ", style = VisorType.micro, color = VisorColors.TextDim)
                    ResourceReadout("MTL", resources.metal, VisorColors.Metal)
                    ResourceReadout("GAS", resources.gas, VisorColors.Gas)
                    ResourceReadout("CRY", resources.crystals, VisorColors.Crystals)
                    ResourceReadout("VC", voidCores.toDouble(), VisorColors.VoidCores)
                }
            }

            Spacer(Modifier.weight(1f))

            // Right: настройки. Бейдж PROTECTORATE живёт в правом столбце
            // служебных кнопок, чтобы на телефонах он не пропадал.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (settingsVisible) {
                    VisorButton(
                        label = if (compact) "SET" else "SETTINGS",
                        accent = VisorColors.AegisAccent,
                        onClick = onSettingsClick,
                        modifier = Modifier.width(if (compact) 48.dp else 72.dp).height(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun FactionTag(faction: Faction) {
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
        VisorText(faction.shortTag(), style = VisorType.micro, color = faction.visorAccent())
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
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(VisorColors.Void.copy(alpha = 0.96f))
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center,
        ) {
            val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
            VisorPanel(
                accent = VisorColors.AegisAccent,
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
                accent = VisorColors.AegisAccent,
                onClick = onToggleVisor,
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            Spacer(Modifier.height(10.dp))
            VisorText("ОСВЕЩЕНИЕ ПЛАНЕТЫ", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PlanetLightSettings.Preset.entries.forEach { p ->
                    val selected = lightPreset == p
                    VisorButton(
                        label = p.name,
                        accent = if (selected) VisorColors.VesperaAccent else VisorColors.AegisAccent,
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
                        accent = if (selected) VisorColors.VesperaAccent else VisorColors.AegisAccent,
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
                        accent = if (selected) VisorColors.VesperaAccent else VisorColors.AegisAccent,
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
                accent = VisorColors.AegisAccent,
                onClick = onCyclePlanet,
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
            Spacer(Modifier.height(4.dp))
            VisorText("БИОМ: $debugBiomeName", style = VisorType.micro, color = VisorColors.TextPrimary)
            VisorButton(
                label = "СЛЕДУЮЩИЙ БИОМ",
                accent = VisorColors.AegisAccent,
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
