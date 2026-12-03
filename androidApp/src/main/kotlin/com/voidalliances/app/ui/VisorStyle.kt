package com.voidalliances.app.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voidalliances.core.economy.ColonySummary
import com.voidalliances.core.economy.CommanderBonus
import com.voidalliances.core.economy.CommanderProfile
import com.voidalliances.core.model.CosmeticCatalog
import com.voidalliances.core.model.CosmeticItem
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.PlayerProfile
import java.util.Locale
import kotlin.math.roundToLong

object VisorColors {
    val Void = Color(0xFF05070C)
    val Panel = Color(0xFF0B101B)
    val Hairline = Color(0x33FFFFFF)
    val TextPrimary = Color(0xFFE8F1FF)
    val TextDim = Color(0xFF7C8CA6)
    val AegisAccent = Color(0xFF39E0FF)
    val KryosAccent = Color(0xFF3CFFA8)
    val VesperaAccent = Color(0xFFF5C24A)
    val ProgressAttack = Color(0xFFFF4D4F)
    val ProgressDefender = Color(0xFFB3452F)
    val ButtonDisabled = Color(0x3FFFFFFF)
}

object VisorType {
    val telemetry = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 0.4.sp, fontFeatureSettings = "tnum")
    val micro = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 8.sp, letterSpacing = 1.2.sp, fontFeatureSettings = "tnum")
    val label = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 9.sp, letterSpacing = 1.0.sp, fontFeatureSettings = "tnum")
    val title = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Medium)
    val body = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 0.3.sp)
}

fun formatAmount(value: Double): String {
    val rounded = value.roundToLong()
    return when {
        rounded >= 10_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        rounded >= 1_000_000 -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
        rounded >= 100_000 -> String.format(Locale.US, "%.0fK", value / 1000.0)
        rounded >= 10_000 -> String.format(Locale.US, "%.1fK", value / 1000.0)
        else -> rounded.toString()
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "READY"
    val totalSec = ms / 1000L
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return when {
        h > 0 -> String.format(Locale.US, "%dh %02dm", h, m)
        m > 0 -> String.format(Locale.US, "%02d:%02d", m, s)
        else -> String.format(Locale.US, "00:%02d", s)
    }
}

fun rankFor(hq: Int): String = when {
    hq <= 1 -> "Кадет"
    hq <= 3 -> "Лейтенант"
    hq <= 5 -> "Капитан"
    hq <= 8 -> "Командор"
    else -> "Адмирал"
}

fun Faction.visorAccent(): Color = when (this) {
    Faction.AEGIS -> VisorColors.AegisAccent
    Faction.KRYOS -> VisorColors.KryosAccent
    Faction.VESPERA -> VisorColors.VesperaAccent
    Faction.PIRATES -> VisorColors.KryosAccent
}

fun Faction.shortTag(): String = when (this) {
    Faction.AEGIS -> "AEGIS"
    Faction.KRYOS -> "KRYOS"
    Faction.VESPERA -> "VESPERA"
    Faction.PIRATES -> "PIRATES"
}

@Composable
fun VisorText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = VisorType.label,
    color: Color = VisorColors.TextPrimary,
    maxLines: Int = 1,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun PlayerAvatar(
    faction: Faction,
    nickname: String,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier,
) {
    val initial = if (nickname.isNotEmpty()) nickname.first().uppercase() else "?"
    Box(
        modifier = modifier
            .size(size)
            .background(VisorColors.Void, CircleShape)
            .border(1.dp, faction.visorAccent().copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        VisorText(initial, style = VisorType.micro, color = faction.visorAccent())
    }
}

@Composable
fun SettingsGlyph(onClick: () -> Unit, size: Dp = 24.dp) {
    Box(
        Modifier
            .size(size)
            .pointerInput(Unit) { detectTapGestures { onClick() } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val pad = size.toPx() * 0.24f
            drawLine(
                start = Offset(pad, pad),
                end = Offset(size.toPx() - pad, size.toPx() - pad),
                color = VisorColors.TextPrimary,
                strokeWidth = 1.2f,
            )
            drawLine(
                start = Offset(pad, size.toPx() - pad),
                end = Offset(size.toPx() - pad, pad),
                color = VisorColors.TextPrimary,
                strokeWidth = 1.2f,
            )
        }
    }
}

@Composable
fun ProfileDialog(
    player: PlayerProfile,
    profile: CommanderProfile,
    ownedCosmetics: Set<String>,
    onEquip: (String) -> Unit,
    onSelectPlanet: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val accent = player.faction.visorAccent()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .width(480.dp)
                .background(VisorColors.Panel.copy(alpha = 0.96f))
                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(2.dp))
                .padding(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PlayerAvatar(player.faction, player.nickname, size = 40.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    VisorText(player.nickname.uppercase(Locale.US), style = VisorType.title, color = VisorColors.TextPrimary)
                    VisorText(
                        "${profile.rank} // ${player.faction.shortTag()} // ${profile.colonyCount} КОЛОНИЙ",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                }
                VisorButton(label = "[ X ]", accent = VisorColors.TextDim, onClick = onDismiss, modifier = Modifier.width(42.dp).height(22.dp))
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                VisorText("VC: ${player.voidCores}", style = VisorType.micro, color = VisorColors.TextDim)
                VisorText("STL: ${player.stellarCredits}", style = VisorType.micro, color = VisorColors.TextDim)
                VisorText(
                    "КАЗНА: ${formatAmount(profile.totalResources.metal)} M · ${formatAmount(profile.totalResources.gas)} G · ${formatAmount(profile.totalResources.crystals)} C",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                )
            }
            VisorText(
                "ДОБЫЧА: ${formatAmount(profile.productionPerSecond.metal)} / ${formatAmount(profile.productionPerSecond.gas)} / ${formatAmount(profile.productionPerSecond.crystals)} в сек.",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
            Spacer(Modifier.height(8.dp))
            VisorText("БОНУСЫ КОМАНДИРА", style = VisorType.label, color = accent)
            LazyColumn(Modifier.fillMaxWidth().height(210.dp).padding(top = 6.dp)) {
                items(profile.bonuses) { bonus ->
                    BonusRow(bonus = bonus, accent = accent)
                }
            }
            Spacer(Modifier.height(6.dp))
            VisorText("МОИ ПЛАНЕТЫ", style = VisorType.label, color = accent)
            LazyColumn(Modifier.fillMaxWidth().height(150.dp).padding(top = 6.dp)) {
                items(profile.colonies) { colony ->
                    ColonyRow(colony = colony, accent = accent, onClick = { onSelectPlanet(colony.planetId) })
                }
            }
            Spacer(Modifier.height(6.dp))
            VisorText("КОСМЕТИКА", style = VisorType.label, color = VisorColors.TextPrimary)
            LazyColumn(Modifier.fillMaxWidth().height(150.dp).padding(top = 6.dp)) {
                items(CosmeticCatalog.items) { cosmetic ->
                    CosmeticRow(
                        cosmetic = cosmetic,
                        owned = ownedCosmetics.contains(cosmetic.id),
                        accent = accent,
                        onToggle = { onEquip(cosmetic.id) },
                    )
                }
            }
        }
    }
}

@Composable
fun BonusRow(bonus: CommanderBonus, accent: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            VisorText(bonus.label, style = VisorType.label, color = VisorColors.TextPrimary)
            if (bonus.detail.isNotEmpty()) {
                VisorText(bonus.detail, style = VisorType.micro, color = VisorColors.TextDim)
            }
        }
        VisorText(bonus.value, style = VisorType.telemetry, color = accent)
    }
}

@Composable
fun ColonyRow(colony: ColonySummary, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .pointerInput(colony.planetId) { detectTapGestures { onClick() } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            VisorText(colony.name.uppercase(Locale.US), style = VisorType.label, color = VisorColors.TextPrimary)
            VisorText(
                "${colony.systemName} · ${colony.biomeName} · HQ ${colony.hqLevel}" +
                    if (colony.isUpgrading) " · В РАБОТЕ" else "",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
        VisorText(
            "${formatAmount(colony.resources.metal)}M · ФЛОТ ${colony.fleetCount}",
            style = VisorType.micro,
            color = accent,
        )
    }
}

@Composable
fun CosmeticRow(
    cosmetic: CosmeticItem,
    owned: Boolean,
    accent: Color,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            VisorText(cosmetic.name, style = VisorType.label, color = VisorColors.TextPrimary)
            VisorText(
                "${cosmetic.rarity.name} · ${cosmetic.category.name}",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }
        VisorButton(
            label = if (owned) "EQUIPPED" else "${cosmetic.priceStellarCredits} STL",
            accent = accent,
            enabled = !owned,
            onClick = onToggle,
            modifier = Modifier.width(110.dp).height(22.dp),
        )
    }
}

@Composable
fun VisorButton(
    label: String,
    accent: Color = VisorColors.AegisAccent,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(
                if (enabled) VisorColors.Void.copy(alpha = 0.08f) else VisorColors.ButtonDisabled,
                RoundedCornerShape(2.dp),
            )
            .border(
                1.dp,
                if (enabled) accent.copy(alpha = 0.4f) else VisorColors.Hairline,
                RoundedCornerShape(2.dp),
            )
            .pointerInput(enabled) {
                if (enabled) detectTapGestures { onClick() }
            },
        contentAlignment = Alignment.Center,
    ) {
        VisorText(
            label.uppercase(Locale.US),
            style = VisorType.micro,
            color = if (enabled) VisorColors.TextPrimary else VisorColors.TextDim,
        )
    }
}
