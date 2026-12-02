package com.voidalliances.app.ui

import com.voidalliances.app.ota.OtaAssets
import com.voidalliances.app.ota.OtaPhase
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
    resources: Resources,
    voidCores: Long,
    highestHq: Int,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
            .padding(horizontal = 16.dp),
    ) {
        // Left: avatar + faction tag
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .pointerInput(Unit) { detectTapGestures { onProfileClick() } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerAvatar(player.faction, player.nickname, size = 22.dp)
            Spacer(Modifier.width(7.dp))
            VisorText(player.nickname.uppercase(Locale.US), style = VisorType.label, color = VisorColors.TextPrimary)
            Spacer(Modifier.width(6.dp))
            FactionTag(player.faction)
        }

        // Center: compact resource string
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ResourceReadout("MTL", resources.metal)
            ResourceReadout("GAS", resources.gas)
            ResourceReadout("CRY", resources.crystals)
            ResourceReadout("VC", voidCores.toDouble())
        }

        // Right: protectorate badge + settings
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (highestHq < 3) {
                ProtectorateBadge()
                Spacer(Modifier.width(8.dp))
            }
            SettingsGlyph(onClick = onSettingsClick, size = 22.dp)
        }
    }
}

@Composable
fun FactionTag(faction: Faction) {
    Box(
        Modifier
            .border(1.dp, faction.visorAccent().copy(alpha = 0.45f), RoundedCornerShape(2.dp))
            .background(faction.visorAccent().copy(alpha = 0.08f), RoundedCornerShape(2.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        VisorText(faction.shortTag(), style = VisorType.micro, color = faction.visorAccent())
    }
}

@Composable
fun ResourceReadout(label: String, value: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        VisorText(label, style = VisorType.micro, color = VisorColors.TextDim)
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
    onLaunchTestBattle: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val otaScope = rememberCoroutineScope()
    val ota by OtaAssets.state.collectAsState()
    LaunchedEffect(Unit) {
        OtaAssets.initialize(context)
        OtaAssets.refresh()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .width(320.dp)
                .heightIn(max = 320.dp)
                .background(VisorColors.Panel.copy(alpha = 0.95f))
                .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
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
                    modifier = Modifier.width(42.dp).height(22.dp),
                )
            }
                VisorButton(
                    label = "[ X ]",
                    accent = VisorColors.TextDim,
                    onClick = onDismiss,
                    modifier = Modifier.width(56.dp).height(22.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            VisorText("VISOR DISPLAY", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = if (visorVisible) "HIDE VISOR" else "SHOW VISOR",
                accent = VisorColors.AegisAccent,
                onClick = onToggleVisor,
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            Spacer(Modifier.height(10.dp))
            VisorText("BATTLE SANDBOX", style = VisorType.micro, color = VisorColors.TextDim)
            Spacer(Modifier.height(4.dp))
            VisorButton(
                label = "ТЕСТ 3D-БОЯ (3 ФРАКЦИИ)",
                accent = VisorColors.VesperaAccent,
                onClick = {
                    onDismiss()
                    onLaunchTestBattle()
                },
                modifier = Modifier.fillMaxWidth().height(28.dp),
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
            ota.detail?.let { detail ->
                Spacer(Modifier.height(2.dp))
                VisorText(
                    detail,
                    style = VisorType.micro,
                    color = if (ota.phase == OtaPhase.FAILED) VisorColors.ProgressAttack else VisorColors.TextDim,
                    maxLines = 2,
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
            Spacer(Modifier.height(6.dp))
            VisorText("TELEMETRY 1 Hz", style = VisorType.micro, color = VisorColors.TextDim)
        }
    }
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0))
    bytes >= 1024 -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}
