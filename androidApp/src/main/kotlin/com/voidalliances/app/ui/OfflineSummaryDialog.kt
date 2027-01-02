package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.R
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.offline.OfflineSummary
import java.util.Locale

private data class OfflineResourceChipData(
    val code: String,
    @DrawableRes val icon: Int,
    val tint: Color,
    val amountText: String,
    val valueColor: Color = VisorColors.TextPrimary,
)

/**
 * [V63h] Окно офлайн-сводки «ПОКА ВАС НЕ БЫЛО» в едином стеклянном стиле
 * Starlight V63 HUD:
 * - сбалансированная ширина `340..400 dp` без сжатия в узкую колонку;
 * - единая шапка `VisorModalHeader` с разделителем и выровненной кнопкой `✕`;
 * - статус-бейдж капа догона (`Догнано: ...`);
 * - карточка `ДОБЫЧА` с чипами `MTL / GAS / CRY / VC` и табличными цифрами (`tnum`);
 * - прокручиваемое тело (`verticalScroll`) и закреплённая снизу кнопка `OK`.
 */
@Composable
fun OfflineSummaryDialog(
    summary: OfflineSummary?,
    elapsedMs: Long,
    accent: Color,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    VisorModalBackdrop(
        onDismiss = onDismiss,
        compact = true,
        backdropAlpha = 0.45f,
    ) {
        val panelMaxHeight = (maxHeight * 0.84f).coerceAtLeast(210.dp)
        val hasLosses = summary != null && (
            summary.metalLost > 0.0 || summary.gasLost > 0.0 || summary.crystalsLost > 0.0
            )
        val hasProduction = summary != null && (
            summary.buildingsCompleted > 0 || summary.shipsBuilt > 0 ||
                summary.troopsBuilt > 0 || summary.buildingHighlights.isNotEmpty()
            )
        val hasMissions = summary != null && summary.missionsCompleted > 0
        val hasRaids = summary != null && (summary.raids > 0 || summary.aiRaids > 0)
        val hasLostColonies = summary != null && summary.coloniesLost > 0
        val hasExtraSections = hasProduction || hasMissions || hasRaids || hasLostColonies || hasLosses

        // [V65d-1] Компактная модалка ~52–56% ширины ландшафта (800×360 -> ~432 dp).
        val targetWidth = (maxWidth * 0.54f)
            .coerceIn(280.dp, 440.dp)
            .coerceAtMost((maxWidth - 24.dp).coerceAtLeast(280.dp))

        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            frameRes = R.drawable.hud_modal_frame_compact,
            modifier = Modifier
                .width(targetWidth)
                .wrapContentHeight()
                .heightIn(max = panelMaxHeight),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VisorModalHeader(
                    title = "ПОКА ВАС НЕ БЫЛО",
                    subtitle = "ПРОШЛО: ${formatDuration(elapsedMs)}",
                    hudIcon = HudIcons.Codex,
                    accent = accent,
                    onClose = onDismiss,
                )

                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (summary != null && summary.caughtUpMs in 1L until elapsedMs) {
                        OfflineCatchUpBadge(
                            caughtUpMs = summary.caughtUpMs,
                            elapsedMs = elapsedMs,
                        )
                    }

                    if (summary == null || !summary.hasChanges) {
                        VisorPanelShell(
                            accent = VisorColors.PanelBorder,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            VisorText(
                                "Крупных событий не произошло",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 2,
                            )
                        }
                    } else {
                        val gainChips = buildList {
                            if (summary.metalGained > 0.0) {
                                add(
                                    OfflineResourceChipData(
                                        code = "MTL",
                                        icon = HudIcons.Metal,
                                        tint = VisorColors.Metal,
                                        amountText = "+${formatOfflineGain(summary.metalGained)}",
                                    ),
                                )
                            }
                            if (summary.gasGained > 0.0) {
                                add(
                                    OfflineResourceChipData(
                                        code = "GAS",
                                        icon = HudIcons.Fuel,
                                        tint = VisorColors.Gas,
                                        amountText = "+${formatOfflineGain(summary.gasGained)}",
                                    ),
                                )
                            }
                            if (summary.crystalsGained > 0.0) {
                                add(
                                    OfflineResourceChipData(
                                        code = "CRY",
                                        icon = HudIcons.Crystal,
                                        tint = VisorColors.Crystals,
                                        amountText = "+${formatOfflineGain(summary.crystalsGained)}",
                                    ),
                                )
                            }
                            if (summary.voidCoresGained > 0L) {
                                add(
                                    OfflineResourceChipData(
                                        code = "VC",
                                        icon = HudIcons.Core,
                                        tint = VisorColors.VoidCores,
                                        amountText = "+${summary.voidCoresGained}",
                                        valueColor = VisorColors.VoidCores,
                                    ),
                                )
                            }
                        }

                        if (gainChips.isNotEmpty()) {
                            VisorPanelShell(
                                accent = accent,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HudGlyph(HudIcons.Box, 12.dp, accent)
                                    VisorText(
                                        "ДОБЫЧА",
                                        style = VisorType.label,
                                        color = accent,
                                        maxLines = 1,
                                    )
                                }
                                OfflineResourceChipGrid(chips = gainChips)
                            }
                        }

                        if (hasProduction) {
                            VisorPanelShell(
                                accent = VisorColors.VesperaAccent,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HudGlyph(HudIcons.Wrench, 12.dp, VisorColors.VesperaAccent)
                                    VisorText(
                                        "СТРОЙКА И ПРОИЗВОДСТВО",
                                        style = VisorType.label,
                                        color = VisorColors.VesperaAccent,
                                        maxLines = 1,
                                    )
                                }
                                val counters = buildList {
                                    if (summary.buildingsCompleted > 0) add("СТРОЙКИ: ${summary.buildingsCompleted}")
                                    if (summary.shipsBuilt > 0) add("КОРАБЛИ: ${summary.shipsBuilt}")
                                    if (summary.troopsBuilt > 0) add("ДЕСАНТ: ${summary.troopsBuilt}")
                                }
                                if (counters.isNotEmpty()) {
                                    VisorText(
                                        counters.joinToString(" · "),
                                        style = VisorType.micro.copy(fontFeatureSettings = "tnum"),
                                        color = VisorColors.TextPrimary,
                                        maxLines = 2,
                                    )
                                }
                                summary.buildingHighlights.forEach { line ->
                                    VisorText(
                                        "· $line",
                                        style = VisorType.micro,
                                        color = VisorColors.TextSecondary,
                                        maxLines = 3,
                                    )
                                }
                            }
                        }

                        if (hasMissions) {
                            VisorPanelShell(
                                accent = accent,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HudGlyph(HudIcons.Fleet, 12.dp, accent)
                                    VisorText(
                                        "МИССИИ ФЛОТА · ${summary.missionsCompleted}",
                                        style = VisorType.label.copy(fontFeatureSettings = "tnum"),
                                        color = accent,
                                        maxLines = 1,
                                    )
                                }
                                summary.missionHighlights.forEach { line ->
                                    VisorText(
                                        "· $line",
                                        style = VisorType.micro,
                                        color = VisorColors.TextSecondary,
                                        maxLines = 4,
                                    )
                                }
                            }
                        }

                        if (hasLostColonies) {
                            VisorPanelShell(
                                accent = VisorColors.Danger,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HudGlyph(HudIcons.Target, 12.dp, VisorColors.Danger)
                                    VisorText(
                                        "ПОТЕРЯНЫ КОЛОНИИ · ${summary.coloniesLost}",
                                        style = VisorType.label.copy(fontFeatureSettings = "tnum"),
                                        color = VisorColors.Danger,
                                        maxLines = 1,
                                    )
                                }
                                if (summary.lostColonyNames.isNotEmpty()) {
                                    VisorText(
                                        summary.lostColonyNames.joinToString(" · "),
                                        style = VisorType.micro,
                                        color = VisorColors.TextPrimary,
                                        maxLines = 3,
                                    )
                                }
                                VisorText(
                                    "Постройки повреждены, действует щит передышки — можно собрать флот и отбить форпост.",
                                    style = VisorType.micro,
                                    color = VisorColors.TextSecondary,
                                    maxLines = 3,
                                )
                            }
                        }

                        if (hasRaids) {
                            VisorPanelShell(
                                accent = VisorColors.PirateRaid,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    VisorIcon(
                                        imageVector = VisorIcons.FactionPirates,
                                        tint = VisorColors.PirateRaid,
                                        size = 12.dp,
                                    )
                                    VisorText(
                                        if (summary.aiRaids > 0) {
                                            "НАЛЁТЫ И ШТУРМЫ · ${summary.raids}"
                                        } else {
                                            "НАЛЁТЫ · ${summary.raids}"
                                        },
                                        style = VisorType.label.copy(fontFeatureSettings = "tnum"),
                                        color = VisorColors.PirateRaid,
                                        maxLines = 1,
                                    )
                                }
                                VisorText(
                                    "ОТБИТО ${summary.raidsRepelled} · ПРОРВАНО ${summary.raidsBreached}",
                                    style = VisorType.micro.copy(fontFeatureSettings = "tnum"),
                                    color = VisorColors.TextPrimary,
                                    maxLines = 2,
                                )
                                summary.raidHighlights.forEach { line ->
                                    VisorText(
                                        "· $line",
                                        style = VisorType.micro,
                                        color = VisorColors.TextSecondary,
                                        maxLines = 2,
                                    )
                                }
                            }
                        }

                        if (hasLosses) {
                            val lossChips = buildList {
                                if (summary.metalLost > 0.0) {
                                    add(
                                        OfflineResourceChipData(
                                            code = "MTL",
                                            icon = HudIcons.Metal,
                                            tint = VisorColors.Metal,
                                            amountText = "−${formatOfflineGain(summary.metalLost)}",
                                            valueColor = VisorColors.Danger,
                                        ),
                                    )
                                }
                                if (summary.gasLost > 0.0) {
                                    add(
                                        OfflineResourceChipData(
                                            code = "GAS",
                                            icon = HudIcons.Fuel,
                                            tint = VisorColors.Gas,
                                            amountText = "−${formatOfflineGain(summary.gasLost)}",
                                            valueColor = VisorColors.Danger,
                                        ),
                                    )
                                }
                                if (summary.crystalsLost > 0.0) {
                                    add(
                                        OfflineResourceChipData(
                                            code = "CRY",
                                            icon = HudIcons.Crystal,
                                            tint = VisorColors.Crystals,
                                            amountText = "−${formatOfflineGain(summary.crystalsLost)}",
                                            valueColor = VisorColors.Danger,
                                        ),
                                    )
                                }
                            }
                            VisorPanelShell(
                                accent = VisorColors.Danger,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    HudGlyph(HudIcons.Target, 12.dp, VisorColors.Danger)
                                    VisorText(
                                        "ПОТЕРИ СКЛАДА",
                                        style = VisorType.label,
                                        color = VisorColors.Danger,
                                        maxLines = 1,
                                    )
                                }
                                OfflineResourceChipGrid(chips = lossChips)
                            }
                        }
                    }
                }

                // Закреплённая кнопка `OK` всегда видна внизу окна (AGENTS.md #14).
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    VisorPrimaryButton(
                        label = "OK",
                        accent = VisorColors.AccentPrimary,
                        onClick = onDismiss,
                        modifier = Modifier
                            .widthIn(min = 132.dp)
                            .heightIn(min = 36.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineCatchUpBadge(
    caughtUpMs: Long,
    elapsedMs: Long,
) {
    val shape = remember { RoundedCornerShape(4.dp) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(VisorColors.Warning.copy(alpha = 0.13f), shape)
            .border(0.9.dp, VisorColors.Warning.copy(alpha = 0.45f), shape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .background(VisorColors.Warning, CircleShape),
        )
        VisorText(
            "Догнано: ${formatDuration(caughtUpMs)} из ${formatDuration(elapsedMs)}",
            style = VisorType.micro.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Medium,
            ),
            color = VisorColors.Warning,
            maxLines = 2,
        )
    }
}

@Composable
private fun OfflineResourceChipGrid(
    chips: List<OfflineResourceChipData>,
) {
    val rows = if (chips.size > 3) chips.chunked(2) else listOf(chips)
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        rows.forEach { rowChips ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                rowChips.forEach { chip ->
                    OfflineResourceChip(
                        data = chip,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineResourceChip(
    data: OfflineResourceChipData,
    modifier: Modifier = Modifier,
) {
    val shape = remember { RoundedCornerShape(4.dp) }
    Row(
        modifier = modifier
            .clip(shape)
            .background(VisorColors.BgDeep.copy(alpha = 0.72f), shape)
            .border(0.8.dp, data.tint.copy(alpha = 0.36f), shape)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HudGlyph(data.icon, 13.dp, data.tint)
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            VisorText(
                data.code,
                style = VisorType.micro.copy(
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    letterSpacing = 0.5.sp,
                ),
                color = VisorColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
            VisorText(
                data.amountText,
                style = VisorType.telemetry.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = data.valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** [V62e-8/V63h] Единый компактный K-формат цифр добычи (`+12.2K`, `+7.7K`). */
internal fun formatOfflineGain(amount: Double): String = when {
    amount >= 1_000_000.0 -> String.format(Locale.US, "%.1fM", amount / 1_000_000.0)
    amount >= 1_000.0 -> String.format(Locale.US, "%.1fK", amount / 1_000.0)
    else -> amount.toLong().toString()
}

private fun previewOfflineSummaryGainsOnly(): OfflineSummary = OfflineSummary(
    elapsedMs = 9 * 60 * 60 * 1000L,
    caughtUpMs = 6 * 60 * 60 * 1000L,
    metalGained = 12_240.0,
    gasGained = 7_710.0,
    crystalsGained = 1_850.0,
)

private fun previewOfflineSummaryFull(): OfflineSummary = OfflineSummary(
    elapsedMs = 10 * 60 * 60 * 1000L,
    caughtUpMs = 6 * 60 * 60 * 1000L,
    metalGained = 18_400.0,
    gasGained = 9_600.0,
    crystalsGained = 2_450.0,
    voidCoresGained = 15L,
    buildingsCompleted = 2,
    shipsBuilt = 4,
    troopsBuilt = 12,
    buildingHighlights = listOf("МЕТАЛЛОШАХТА УР.4", "ВЕРФЬ УР.2"),
    missionsCompleted = 2,
    missionHighlights = listOf("ТРАНСПОРТ ВЫПОЛНЕН ×1", "РАЗВЕДКА ЗАВЕРШЕНА ×1"),
    raids = 1,
    raidsRepelled = 1,
    raidsBreached = 0,
)

@Preview(
    name = "OfflineSummary Gains 800x360 (1.0x)",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Composable
private fun PreviewOfflineSummaryGains10() {
    OfflineSummaryDialog(
        summary = previewOfflineSummaryGainsOnly(),
        elapsedMs = 9 * 60 * 60 * 1000L,
        accent = VisorColors.AccentPrimary,
        onDismiss = {},
    )
}

@Preview(
    name = "OfflineSummary Gains 800x360 (1.3x)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewOfflineSummaryGains13() {
    OfflineSummaryDialog(
        summary = previewOfflineSummaryGainsOnly(),
        elapsedMs = 9 * 60 * 60 * 1000L,
        accent = VisorColors.AccentPrimary,
        onDismiss = {},
    )
}

@Preview(
    name = "OfflineSummary Full 800x360 (1.0x)",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Composable
private fun PreviewOfflineSummaryFull10() {
    OfflineSummaryDialog(
        summary = previewOfflineSummaryFull(),
        elapsedMs = 10 * 60 * 60 * 1000L,
        accent = VisorColors.AccentPrimary,
        onDismiss = {},
    )
}

@Preview(
    name = "OfflineSummary Full 800x360 (1.3x)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewOfflineSummaryFull13() {
    OfflineSummaryDialog(
        summary = previewOfflineSummaryFull(),
        elapsedMs = 10 * 60 * 60 * 1000L,
        accent = VisorColors.AccentPrimary,
        onDismiss = {},
    )
}
