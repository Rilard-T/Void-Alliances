package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.voidalliances.app.R
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.economy.PlanetBuildingRules
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.Planet

/**
 * [V9-19] 2D-реестр слотов колонии: у пустых слотов скрывается подпись `УР. 0`.
 */
@Composable
internal fun ColonySlotsRegistryModal(
    planet: Planet,
    accent: Color,
    now: Long,
    onClose: () -> Unit,
    onPickSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_compact,
            modifier = Modifier
                .fillMaxWidth(visorCompactModalWidthFraction())
                .widthIn(max = 460.dp)
                .fillMaxHeight(0.78f),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VisorModalHeader(
                    title = "СЛОТЫ КОЛОНИИ",
                    subtitle = planet.name.uppercase(java.util.Locale.US),
                    hudIcon = HudIcons.NavBase,
                    accent = accent,
                    onClose = onClose,
                )
                // [V65h-2] Только видимые слоты планеты: пустые фантомные слоты
                // сверх лимита (`5 / 6 / 8`) не рендерятся, старые постройки сохранены.
                val visibleSlots = remember(planet.id, planet.slots) {
                    val IDs = PlanetBuildingRules.visibleSlotIds(planet).toSet()
                    planet.slots
                        .filter { it.slotId in IDs }
                        .sortedWith(compareBy({ it.type == null && !it.isUpgrading }, { it.slotId }))
                }
                val damagedCount = visibleSlots.count { it.integrity < 100 || it.damaged }
                VisorText(
                    buildString {
                        append("${PlanetBuildingRules.slotCountLabel(visibleSlots.size).uppercase(java.util.Locale.US)}")
                        if (damagedCount > 0) append(" · ПОВРЕЖДЕНО $damagedCount")
                    },
                    style = VisorType.micro,
                    color = if (damagedCount > 0) VisorColors.Warning else VisorColors.TextDim,
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .scrollEdgeFade(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(visibleSlots, key = { it.slotId }) { slot ->
                        ColonySlotRegistryItem(
                            slot = slot,
                            accent = accent,
                            now = now,
                            onClick = { onPickSlot(slot.slotId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColonySlotRegistryItem(
    slot: BuildingSlot,
    accent: Color,
    now: Long,
    onClick: () -> Unit,
) {
    val completesAt = slot.upgradeCompletesAt
    val isEmptySlot = slot.type == null
    VisorPressableBox(
        onClick = onClick,
        accent = accent,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(
                imageVector = slot.type?.let { VisorIcons.buildingIcon(it) } ?: VisorIcons.HudBaseSlots,
                tint = if (isEmptySlot) VisorColors.TextDim else accent,
                size = 15.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                VisorText(
                    slot.type?.displayName ?: "Пустой слот",
                    style = VisorType.micro,
                    color = if (isEmptySlot) VisorColors.TextSecondary else VisorColors.TextPrimary,
                    maxLines = 1,
                )
                if (!isEmptySlot || slot.damaged || completesAt != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isEmptySlot) {
                            VisorText("УР. ${slot.level}", style = VisorType.micro, color = VisorColors.TextDim)
                        }
                        if (slot.damaged) {
                            VisorText("ВПОЛСИЛЫ", style = VisorType.micro, color = VisorColors.ProgressAttack)
                        }
                        if (completesAt != null) {
                            VisorText(
                                "↻ ${formatDuration(completesAt - now)}",
                                style = VisorType.micro,
                                color = VisorColors.VesperaAccent,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            if (slot.integrity < 100) {
                VisorBadge(
                    text = "${slot.integrity}%",
                    color = if (slot.integrity < BuildingSlot.DAMAGED_INTEGRITY_THRESHOLD) {
                        VisorColors.Danger
                    } else {
                        VisorColors.Warning
                    },
                )
            }
        }
    }
}
