package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.PlanetBuildingRules
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.hudBuildingIconRes
import com.voidalliances.app.ui.hud.HudPressSurface
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Слот колонии в едином списке вкладки «ПОСТРОЙКИ»: иконка, имя, уровень,
 * прогресс/таймер, выработка и компактное действие справа.
 *
 * [V49] Своя компактная строка со шкалой уровня/прогресса под названием,
 * ценой на кнопке действия и выработкой справа: в панель влезает 5–6 построек.
 */
@Composable
internal fun BaseSlotRow(
    planet: Planet,
    slot: BuildingSlot,
    now: Long,
    accent: Color,
    techTree: TechTreeState,
    balanceConfig: BalanceConfig,
    onClick: () -> Unit,
    compact: Boolean = false,
    narrowDrawer: Boolean = false,
    onSpeedUp: () -> Unit = {},
    onUpgrade: () -> Unit = {},
    rookieShieldLiftsOnHqUpgrade: Boolean = false,
) {
    val type = slot.type
    val rowShape = remember { CutCornerShape(topStart = 6.dp, topEnd = 2.dp, bottomEnd = 4.dp, bottomStart = 2.dp) }
    val buttonShape = remember { CutCornerShape(topStart = 5.dp, topEnd = 2.dp, bottomEnd = 5.dp, bottomStart = 2.dp) }
    val cyanBright = VisorColors.TabActiveBorder
    val steelBorder = VisorColors.PanelBorder.copy(alpha = 0.85f)
    val rowGlass = Brush.verticalGradient(
        listOf(
            VisorColors.ActionFillTop.copy(alpha = 0.84f),
            VisorColors.ActionFillBottom.copy(alpha = 0.84f),
        ),
    )

    // [V59b] Чистая строка пустого слота `[+] ПУСТОЙ СЛОТ` без лишней пустой шкалы.
    if (type == null) {
        val emptyLabel = "ПУСТОЙ СЛОТ"
        val emptyRowShape = CutCornerShape(5.dp)
        HudPressSurface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp)
                .clip(emptyRowShape)
                .background(rowGlass, emptyRowShape)
                .border(1.dp, steelBorder, emptyRowShape),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .width(24.dp)
                        .height(24.dp)
                        .background(VisorColors.ActionFillBottom.copy(alpha = 0.90f), CutCornerShape(4.dp))
                        .border(1.dp, steelBorder.copy(alpha = 0.75f), CutCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    VisorText(
                        "+",
                        style = VisorType.label.copy(
                            fontSize = 13.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp,
                        ),
                        color = Color(0xFFBFD8EA),
                    )
                }
                VisorText(
                    emptyLabel,
                    style = VisorType.label.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.3.sp,
                    ),
                    color = Color(0xFF96B6D1),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }

    val title = shortName(type)
    val needsRepair = CaptureDamage.needsRepair(slot)
    val upgradeProgress: Float? = if (slot.isUpgrading) {
        slot.upgradeCompletesAt?.let { complete ->
            val techLabLevel = planet.slots
                .filter { it.type == BuildingType.TECH_LAB }
                .maxOfOrNull { it.effectiveLevel } ?: 0
            val totalMs = Economy.upgradeDurationSeconds(
                type = type,
                currentLevel = slot.level,
                hqLevel = planet.hqLevel,
                techLabLevel = techLabLevel,
                techTree = techTree,
            ).coerceAtLeast(1L) * 1000L
            (1f - (complete - now).coerceAtLeast(0L).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        }
    } else {
        null
    }
    val effectLine: String? = if (slot.effectiveLevel > 0) {
        val lvl = slot.effectiveLevel
        when (type) {
            BuildingType.METAL_MINE ->
                "${formatAmount(Economy.productionPerHour(type, lvl, planet.hqLevel))} MTL/ч"
            BuildingType.GAS_EXTRACTOR ->
                "${formatAmount(Economy.productionPerHour(type, lvl, planet.hqLevel))} GAS/ч"
            BuildingType.CRYSTAL_SYNTHESIZER ->
                "${formatAmount(Economy.productionPerHour(type, lvl, planet.hqLevel))} CRY/ч"
            BuildingType.HQ -> {
                val prodPct = kotlin.math.round(Economy.HQ_PRODUCTION_BONUS_PER_LEVEL * lvl * 100.0).toInt()
                val buildPct = kotlin.math.round(Economy.HQ_BUILD_SPEED_BONUS_PER_LEVEL * lvl * 100.0).toInt()
                "+$prodPct% ДОБЫЧА · +$buildPct% СТРОЙКА"
            }
            BuildingType.STORAGE ->
                "склад ${formatAmount(Economy.storageCapacityFor(lvl, planet.hqLevel))}"
            BuildingType.ORBITAL_DEFENSE ->
                "ПВО: $lvl бат."
            else -> {
                val techLabLevel = planet.slots
                    .filter { it.type == BuildingType.TECH_LAB }
                    .maxOfOrNull { it.effectiveLevel } ?: 0
                val tradeHubLevel = planet.slots
                    .filter { it.type == BuildingType.TRADE_HUB }
                    .sumOf { it.effectiveLevel }
                BuildingEffects.describe(
                    type = type,
                    level = lvl,
                    hqLevel = planet.hqLevel,
                    techLabLevel = techLabLevel,
                    tradeHubLevel = tradeHubLevel.coerceAtLeast(lvl),
                    config = balanceConfig,
                ).current
            }
        }
    } else {
        null
    }
    val remainingMs = if (slot.isUpgrading) {
        (slot.upgradeCompletesAt ?: now).let { (it - now).coerceAtLeast(0L) }
    } else {
        null
    }
    val levelCap = PlanetBuildingRules.levelCap(planet, type, balanceConfig)
    val atMaxLevel = slot.level >= levelCap
    val upgradeCost = if (!atMaxLevel && slot.level > 0) Economy.upgradeCost(type, slot.level) else null
    val hasUpgradeRes = upgradeCost == null || planet.resources.covers(upgradeCost)
    val canUpgrade = !slot.isUpgrading &&
        !needsRepair &&
        slot.level > 0 &&
        !atMaxLevel &&
        (type != BuildingType.HQ || hasUpgradeRes)
    val speedupCost = if (slot.isUpgrading) {
        // [V65h-2] Полная базовая длительность стройки: правило `0 VC` только для `> 2 мин`.
        val speedupTotalMs = type?.let { t ->
            val labLevel = planet.slots
                .filter { it.type == BuildingType.TECH_LAB }
                .maxOfOrNull { it.effectiveLevel } ?: 0
            Economy.upgradeDurationSeconds(
                type = t,
                currentLevel = slot.level,
                hqLevel = planet.hqLevel,
                techLabLevel = labLevel,
                techTree = techTree,
            ).coerceAtLeast(1L) * 1000L
        }
        balanceConfig.speedup.costForMs(remainingMs ?: 0L, SpeedupKind.STANDARD, speedupTotalMs)
    } else {
        0L
    }
    // [V62e-7b] Полная цена апгрейда: все ненулевые ресурсы с микро-иконками.
    val upgradePriceEntries: List<Triple<ImageVector, String, Color>> = if (canUpgrade && upgradeCost != null) {
        buildList {
            if (upgradeCost.metal > 0.0) {
                add(Triple(VisorIcons.ResourceMetal, formatCompactAmount(upgradeCost.metal), VisorColors.Metal))
            }
            if (upgradeCost.gas > 0.0) {
                add(Triple(VisorIcons.ResourceGas, formatCompactAmount(upgradeCost.gas), VisorColors.Gas))
            }
            if (upgradeCost.crystals > 0.0) {
                add(Triple(VisorIcons.ResourceCrystal, formatCompactAmount(upgradeCost.crystals), VisorColors.Crystals))
            }
        }
    } else {
        emptyList()
    }
    val actionLabel = when {
        slot.isUpgrading -> if (speedupCost > 0L) {
            "УСКОРИТЬ · ${formatCompactAmount(speedupCost.toDouble())} VC"
        } else {
            "БЕСПЛАТНО"
        }
        canUpgrade -> if (type == BuildingType.HQ && rookieShieldLiftsOnHqUpgrade) {
            "УЛУЧШИТЬ · ⚠ ЩИТ"
        } else {
            "УЛУЧШИТЬ"
        }
        else -> null
    }
    val hqStatusLabel = if (type == BuildingType.HQ && actionLabel == null) {
        when {
            needsRepair -> "РЕМОНТ"
            atMaxLevel -> "МАКС."
            !hasUpgradeRes -> "НЕХВАТКА"
            else -> null
        }
    } else {
        null
    }
    val levelBarFraction: Float = when {
        upgradeProgress != null -> upgradeProgress
        else -> {
            val cap = levelCap.coerceAtLeast(1)
            (slot.effectiveLevel.toFloat() / cap.toFloat()).coerceIn(0f, 1f)
        }
    }
    val productionGainLabel: String? = if (
        slot.effectiveLevel > 0 && !slot.isUpgrading &&
        (type == BuildingType.METAL_MINE || type == BuildingType.GAS_EXTRACTOR ||
            type == BuildingType.CRYSTAL_SYNTHESIZER)
    ) {
        "+${formatCompactAmount(Economy.productionPerHour(type, slot.effectiveLevel, planet.hqLevel))}/ч"
    } else {
        null
    }
    val trailingGain = productionGainLabel ?: hqStatusLabel ?: if (actionLabel == null) {
        if (atMaxLevel) "МАКС." else effectLine
    } else {
        null
    }
    val trailingColor = when (hqStatusLabel) {
        "РЕМОНТ", "НЕХВАТКА" -> VisorColors.Warning
        "МАКС." -> VisorColors.AccentHighlight
        else -> cyanBright
    }
    val tunerRow = com.voidalliances.app.ui.hud.LocalHudTuner.current.drawerRowHeightDp
    // [V62e-6b] Строка слота по концепту: 40–44 dp, в панель БАЗЫ
    // одновременно помещается 5 слотов.
    // [V65d-1] Компактные слоты 36–38 dp: в панель влезает больше строк.
    val rowHeightDp = (if (tunerRow == com.voidalliances.app.ui.hud.HudTunerConfig.DEFAULT.drawerRowHeightDp) {
        36f
    } else {
        tunerRow.coerceIn(34f, 40f)
    }).dp

    HudPressSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = rowHeightDp)
            .clip(rowShape)
            .background(rowGlass, rowShape)
            .border(
                width = 1.dp,
                color = if (slot.isUpgrading) VisorColors.TabActiveBorder.copy(alpha = 0.75f) else steelBorder,
                shape = rowShape,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // [V62d-4] Сканер, Лаборатория и Торговый пост — собственные
            // векторные иконки; остальные типы остаются на PNG `ic_bldg_*`.
            // [V62e-6b] Иконка здания в аккуратной стеклянной рамке.
            val vectorIcon = VisorIcons.buildingVectorIconOrNull(type)
            // [V65d-1] Тонкое цветовое кодирование иконок по ролям зданий.
            val roleColor = buildingRoleColor(type)
            Box(
                Modifier
                    .width(24.dp)
                    .height(24.dp)
                    .background(VisorColors.ActionFillBottom.copy(alpha = 0.90f), CutCornerShape(4.dp))
                    .border(
                        1.dp,
                        if (needsRepair) VisorColors.Warning else roleColor.copy(alpha = 0.60f),
                        CutCornerShape(4.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (vectorIcon != null) {
                    VisorIcon(
                        imageVector = vectorIcon,
                        tint = if (needsRepair) VisorColors.Warning else roleColor,
                        size = 15.dp,
                    )
                } else {
                    Image(
                        painter = painterResource(hudBuildingIconRes(type)),
                        contentDescription = null,
                        modifier = Modifier.width(16.dp).height(16.dp),
                        contentScale = ContentScale.Fit,
                        alpha = if (needsRepair) 0.75f else 1f,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // [V62e-6b] Одна строка «НАЗВАНИЕ · УР. N»: SansSerif Medium 11.5–12 sp.
                VisorText(
                    "${title.uppercase(Locale.US)} · УР. ${slot.effectiveLevel}",
                    style = VisorType.label.copy(
                        fontSize = if (narrowDrawer) 11.sp else 12.sp,
                        lineHeight = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.3.sp,
                    ),
                    color = Color(0xFFEAF2F8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // [V62e-6b] Тонкая горизонтальная полоса прогресса уровня/стройки:
                // ледяной циан #56D4EE на тёмном треке #132A3C.
                val visibleBarFraction = when {
                    levelBarFraction <= 0f -> 0f
                    upgradeProgress != null -> levelBarFraction.coerceIn(0.04f, 1f)
                    else -> levelBarFraction.coerceIn(0.10f, 1f)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(VisorColors.ProgressTrack, RoundedCornerShape(1.5.dp)),
                ) {
                    if (visibleBarFraction > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(visibleBarFraction)
                                .height(3.dp)
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color(0xFF2E9FC0), VisorColors.IceCyan),
                                    ),
                                    shape = RoundedCornerShape(1.5.dp),
                                ),
                        )
                    }
                }
            }
            if (actionLabel != null) {
                // [V62b] Кнопка действия на `hud_btn_action_glow/normal`:
                // ускорение за VC — янтарный текст без сплошной жёлтой заливки.
                val isSpeedup = slot.isUpgrading
                val showPriceRow = !isSpeedup && canUpgrade && upgradePriceEntries.isNotEmpty()
                HudPressSurface(
                    // [V62d-4] Без средств на складе не шлём запрос: предупреждение
                    // уже показано в карточке, тост поверх планеты не нужен.
                    onClick = {
                        if (isSpeedup) onSpeedUp() else if (hasUpgradeRes) onUpgrade()
                    },
                    modifier = Modifier
                        .heightIn(min = if (showPriceRow) 30.dp else 26.dp, max = if (showPriceRow) 42.dp else 28.dp)
                        .clip(buttonShape),
                    contentAlignment = Alignment.Center,
                ) {
                    // [V62e-5a] Кнопка действия: тёмное стекло #102434/#132C40,
                    // тонкая рамка #3B7B96/#52C7E0 и светлый текст #E6F4FA.
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(VisorColors.ActionFillTop, VisorColors.ActionFillBottom),
                                ),
                                buttonShape,
                            )
                            .border(
                                1.dp,
                                if (isSpeedup) VisorColors.ActionBorderActive else VisorColors.ActionBorder,
                                buttonShape,
                            ),
                    )
                    if (showPriceRow) {
                        Column(
                            modifier = Modifier.padding(horizontal = if (narrowDrawer) 5.dp else 7.dp, vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            VisorText(
                                actionLabel,
                                style = VisorType.micro.copy(
                                    fontSize = if (narrowDrawer) 8.sp else 8.5.sp,
                                    lineHeight = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp,
                                ),
                                color = VisorColors.ActionText,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                upgradePriceEntries.forEach { (icon, amount, color) ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        HudGlyph(icon, 8.dp, color)
                                        VisorText(
                                            amount,
                                            style = VisorType.micro.copy(
                                                fontSize = if (narrowDrawer) 7.5.sp else 8.sp,
                                                lineHeight = 9.sp,
                                                fontWeight = FontWeight.Medium,
                                                letterSpacing = 0.sp,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = color,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        VisorText(
                            actionLabel,
                            style = VisorType.micro.copy(
                                fontSize = if (narrowDrawer) 8.5.sp else 9.5.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp,
                            ),
                            color = if (isSpeedup && actionLabel.contains("VC")) {
                                Color(0xFFF5C451)
                            } else {
                                VisorColors.ActionText
                            },
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = if (narrowDrawer) 6.dp else 8.dp, vertical = 4.dp),
                        )
                    }
                }
            } else if (trailingGain != null) {
                VisorText(
                    trailingGain,
                    style = VisorType.micro.copy(
                        fontSize = if (narrowDrawer) 9.sp else 9.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.15.sp,
                    ),
                    color = trailingColor,
                    maxLines = 1,
                )
            }
        }
    }
}
