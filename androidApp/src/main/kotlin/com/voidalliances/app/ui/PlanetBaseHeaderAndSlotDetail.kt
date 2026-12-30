package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.PlanetBuildingRules
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.app.ui.hud.HudPressSurface
import com.voidalliances.app.ui.hud.V41ActionButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
internal fun PlanetBaseHeader(
    planet: Planet,
    faction: Faction,
    onPrevColony: (() -> Unit)?,
    onNextColony: (() -> Unit)?,
    onOpenEmpire: (() -> Unit)?,
    onClosePanel: (() -> Unit)?,
) {
    val tuner = com.voidalliances.app.ui.hud.LocalHudTuner.current
    val drawerTune = tuner.planetDrawer
    val cyanFrame = VisorColors.TabActiveBorder
    Row(
        // [V62e-8] Достаточные боковые отступы: `<` не выходит за скос, `>` и `✕` в едином ряду.
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(
            (4f + drawerTune.gap * 0.4f).coerceAtLeast(0f).dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onPrevColony != null) {
            VisorPressableBox(
                onClick = onPrevColony,
                accent = VisorColors.ActionBorder,
                shape = CutCornerShape(4.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.width(24.dp).height(26.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VisorText(
                        "<",
                        style = VisorType.label.copy(fontSize = 11.sp, lineHeight = 12.sp, letterSpacing = 0.sp),
                        color = Color(0xFFE6F1FC),
                    )
                }
            }
        }
        // [V62e-6b] Шапка по концепту: ОДНА строка «HELIOS PRIME · ШТАБ УР. 4»,
        // кликабельная — сразу открывает окно ИМПЕРИИ поверх панели.
        // Биом, орбита и бейдж ИНФРА перенесены во вкладку ИНФО.
        val headerTitleScale = tuner.panelTitleTextScale.coerceIn(0.85f, 1.15f) *
            drawerTune.textScale.coerceIn(0.5f, 2f)
        Row(
            Modifier
                .weight(1f)
                .offset(
                    x = drawerTune.textOffsetX.dp,
                    y = drawerTune.textOffsetY.dp,
                )
                .clip(CutCornerShape(5.dp))
                .then(
                    if (onOpenEmpire != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenEmpire,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 2.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.offset(
                    x = drawerTune.iconOffsetX.dp,
                    y = drawerTune.iconOffsetY.dp,
                ),
            ) {
                VisorIcon(
                    imageVector = VisorIcons.factionEmblem(faction),
                    tint = cyanFrame,
                    size = 14.dp * drawerTune.iconScale,
                )
            }
            VisorText(
                "${planet.name.uppercase(Locale.US)} · ШТАБ УР. ${planet.hqLevel}",
                style = VisorType.label.copy(
                    fontSize = 12.5.sp * headerTitleScale,
                    lineHeight = 14.sp * headerTitleScale,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                ),
                color = Color(0xFFEAF2F8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onOpenEmpire != null) {
                VisorText(
                    "▾",
                    style = VisorType.label.copy(
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = cyanFrame,
                    maxLines = 1,
                )
            }
        }
        if (onNextColony != null) {
            VisorPressableBox(
                onClick = onNextColony,
                accent = VisorColors.ActionBorder,
                shape = CutCornerShape(4.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.width(24.dp).height(26.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VisorText(
                        ">",
                        style = VisorType.label.copy(fontSize = 11.sp, lineHeight = 12.sp, letterSpacing = 0.sp),
                        color = Color(0xFFE6F1FC),
                    )
                }
            }
        }
        if (onClosePanel != null) {
            // [V62e-7b] «✕» сразу закрывает БАЗУ и возвращает на СИСТЕМУ.
            VisorPressableBox(
                onClick = onClosePanel,
                accent = cyanFrame,
                shape = CutCornerShape(5.dp),
                fill = VisorColors.ActionFillTop.copy(alpha = 0.92f),
                border = VisorColors.ActionBorder.copy(alpha = 0.90f),
                contentPadding = PaddingValues(0.dp),
                contentAlignment = Alignment.Center,
                modifier = Modifier.width(26.dp).height(26.dp),
            ) {
                VisorText(
                    "✕",
                    style = VisorType.title.copy(fontSize = 13.sp, lineHeight = 14.sp, letterSpacing = 0.sp),
                    color = Color(0xFFEAF4FB),
                )
            }
        }
    }
}

@Composable
internal fun ColumnScope.PlanetBaseSlotDetail(
    planet: Planet,
    selectedSlot: BuildingSlot,
    accent: Color,
    v41: Boolean,
    steelEdge: Color,
    balanceConfig: BalanceConfig,
    slotDetailContent: @Composable (BuildingSlot) -> Unit,
    onSlotSelect: (Int?) -> Unit,
    onStartUpgrade: ((BuildingSlot, BuildingType) -> Unit)?,
    rookieShieldLiftsOnHqUpgrade: Boolean,
) {
    Column(
        Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (v41) {
                V41ActionButton(
                    label = "← СЛОТЫ",
                    onClick = { onSlotSelect(null) },
                    height = 26.dp,
                )
            } else {
                VisorSecondaryButton(
                    label = "← СЛОТЫ",
                    accent = accent,
                    onClick = { onSlotSelect(null) },
                    modifier = Modifier.heightIn(min = 24.dp),
                )
            }
            VisorText(
                selectedSlot.type?.let { shortName(it) } ?: "ПУСТОЙ СЛОТ",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selectedSlot.integrity < 100) {
                VisorBadge(
                    text = "${selectedSlot.integrity}%",
                    color = if (selectedSlot.integrity < BuildingSlot.DAMAGED_INTEGRITY_THRESHOLD) {
                        VisorColors.Danger
                    } else {
                        VisorColors.Warning
                    },
                )
            }
        }
        // [V60a/V63g] Информационная часть карточки прокручивается
        // отдельно от закреплённой снизу кнопки `УЛУЧШИТЬ`, с
        // мягким нижним fade-градиентом и подсказкой, пока есть прокрутка.
        val slotDetailScroll = rememberScrollState()
        LaunchedEffect(selectedSlot.slotId) {
            slotDetailScroll.scrollTo(0)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(slotDetailScroll)
                        // [V65h-2] Нижний запас: контент не уходит под плашку прокрутки.
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    slotDetailContent(selectedSlot)
                    // [V63e] Запас в прокрутке, чтобы красная кнопка
                    // `СНЕСТИ ЗДАНИЕ` полностью уходила выше закреплённой кнопки апгрейда.
                    Spacer(Modifier.height(72.dp))
                }
            }
            if (slotDetailScroll.canScrollForward) {
                // [V65h-2] Плашка живёт в отдельной нижней полосе ВНЕ скролла
                // и не перекрывает цены, описания и характеристики юнитов.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(VisorColors.PanelGlassBottom.copy(alpha = 0.94f)),
                    contentAlignment = Alignment.Center,
                ) {
                    VisorText(
                        "▾ ПРОКРУТКА",
                        style = VisorType.micro.copy(fontSize = 8.sp, lineHeight = 9.sp),
                        color = VisorColors.AccentPrimary.copy(alpha = 0.86f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
    if (onStartUpgrade != null) {
        // [V60a] Кнопка действия закреплена снизу над футером.
        Box(Modifier.fillMaxWidth().height(1.dp).background(steelEdge.copy(alpha = 0.38f)))
        SlotStickyUpgrade(
            planet = planet,
            slot = selectedSlot,
            accent = accent,
            balanceConfig = balanceConfig,
            onStartUpgrade = onStartUpgrade,
            rookieShieldLiftsOnHqUpgrade = rookieShieldLiftsOnHqUpgrade,
        )
    }
}

/**
 * [V43] Закреплённая кнопка действия слота.
 *
 * Раньше `УЛУЧШИТЬ` стояла в конце прокручиваемого содержимого и уезжала
 * за нижний край панели — под ценой оставался пустой тёмный блок.
 */
@Composable
internal fun SlotStickyUpgrade(
    planet: Planet,
    slot: BuildingSlot,
    accent: Color,
    balanceConfig: BalanceConfig,
    onStartUpgrade: (BuildingSlot, BuildingType) -> Unit,
    rookieShieldLiftsOnHqUpgrade: Boolean = false,
) {
    val type = slot.type ?: return
    if (slot.isUpgrading) return
    val levelCap = PlanetBuildingRules.levelCap(planet, type, balanceConfig)
    if (slot.level >= levelCap) {
        VisorText(
            "МАКС. УР. $levelCap · ДАЛЬШЕ НЕ ПРОКАЧИВАЕТСЯ",
            style = VisorType.micro,
            color = VisorColors.Warning,
            maxLines = 1,
        )
        return
    }
    val targetLevel = slot.level + 1
    val blockedByHq = PlanetBuildingRules.requiresHqLevel(planet, type) && targetLevel > planet.hqLevel
    val cost = Economy.upgradeCost(type, slot.level)
    val hasRes = planet.resources.metal >= cost.metal &&
        planet.resources.gas >= cost.gas &&
        planet.resources.crystals >= cost.crystals
    val enabled = !slot.damaged && !blockedByHq && hasRes
    val label = when {
        slot.damaged -> "СНАЧАЛА РЕМОНТ"
        blockedByHq -> "НУЖЕН ШТАБ УР. $targetLevel"
        else -> "УЛУЧШИТЬ · УР. $targetLevel"
    }
    // [V60a] Кнопка на готовом PNG `hud_btn_action_*`, одна строка, без обрезки.
    HudPressSurface(
        onClick = { if (enabled) onStartUpgrade(slot, type) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
        contentAlignment = Alignment.Center,
    ) {
        // [V62e-5a] Кнопка действия: тёмное стекло #102434/#132C40,
        // рамка #52C7E0 или стальная #264359 в недоступном состоянии.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        if (enabled) {
                            listOf(VisorColors.ActionFillTop, VisorColors.ActionFillBottom)
                        } else {
                            listOf(
                                VisorColors.HudGlass.copy(alpha = 0.90f),
                                VisorColors.HudCard.copy(alpha = 0.90f),
                            )
                        },
                    ),
                    CutCornerShape(5.dp),
                )
                .border(
                    1.dp,
                    if (enabled) VisorColors.ActionBorderActive.copy(alpha = 0.85f) else VisorColors.BorderSubtle,
                    CutCornerShape(5.dp),
                ),
        )
        VisorText(
            label.uppercase(Locale.US),
            style = VisorType.micro.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp,
            ),
            color = if (enabled) VisorColors.ActionText else VisorColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}
