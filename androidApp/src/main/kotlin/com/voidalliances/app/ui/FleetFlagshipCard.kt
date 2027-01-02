package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import java.util.Locale

/**
 * Карточка конкретного флагмана: имя, позиция, эскорт, обмен десантом,
 * апгрейд тира, переименование и переброска на свою планету.
 */
@Composable
internal fun FlagshipEntryCard(
    entry: FlagshipEntry,
    name: String,
    accent: Color,
    targets: List<Planet>,
    /** Карточка раскрыта в аккордеоне (одна за раз). */
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    /** Открыть модальный диалог переименования. */
    onRequestRename: () -> Unit,
    onUpgrade: () -> Unit,
    onRelocate: (String) -> Unit,
    onPlanChange: (Map<TroopType, Int>) -> Unit,
    now: Long = 0L,
    playerFaction: Faction = Faction.AEGIS,
    veteranRules: BalanceConfig.FlagshipVeteranRules = BalanceConfig.FlagshipVeteranRules(),
    condition: com.voidalliances.core.model.FlagshipCondition =
        com.voidalliances.core.model.FlagshipCondition(),
    repairCost: Resources = Resources(),
    onRepair: () -> Unit = {},
    templates: List<FlagshipLoadoutTemplate> = emptyList(),
    onApplyTemplate: (FlagshipLoadoutTemplate) -> Unit = {},
    onSaveTemplate: (String) -> Unit = {},
    /** Перенос эскорта на один корабль: `delta > 0` — погрузить, `< 0` — выгрузить. */
    onTransferEscort: (ShipType, Int) -> Unit = { _, _ -> },
    /** Погрузить весь свободный эскорт, который влезает в ангар. */
    onLoadEscortAuto: () -> Unit = {},
    /** Выгрузить весь ангар на планету. */
    onUnloadEscortAll: () -> Unit = {},
    /** Колония-донор с транспортами и ресурсами на апгрейд при нехватке на месте. */
    donorColony: Planet? = null,
    onDeliverFromDonor: ((Planet) -> Unit)? = null,
    /** [V62e-4c] Другие колонии со свободными боевыми кораблями (имя → число). */
    otherColonyEscorts: List<Pair<String, Int>> = emptyList(),
    /** [V63k] Другие колонии со свободным десантом (планета → число войск). */
    otherColonyTroops: List<Pair<Planet, Int>> = emptyList(),
    /** [V71b] Переключатель «Избегать боя» (увод флагмана с ангаром при атаке колонии). */
    onToggleAvoidCombat: (Boolean) -> Unit = {},
) {
    var moving by remember(entry.planetId, entry.ship.id) { mutableStateOf(false) }
    var targetId by remember(entry.planetId, entry.ship.id) { mutableStateOf<String?>(null) }

    val nextTier = FlagshipUpgrade.nextTier(entry.ship.tier)
    val upgradeCost = nextTier?.let { FlagshipUpgrade.cost(entry.ship, it) }
    val affordable = upgradeCost != null && entry.planetResources.covers(upgradeCost)
    val atMaxTier = entry.ship.tier == ShipTier.MK3
    val flagshipRepairLock = condition.damaged && !condition.isCombatReady(now)

    val shipStats = remember(entry.ship, playerFaction) { entry.ship.statsFor(playerFaction) }
    val hullPct = (100 - condition.damagePercent).coerceIn(0, 100)
    val currentHp = shipStats.hp * (hullPct / 100.0)
    val rank = FlagshipVeterancy.rankFor(condition.veteranXp, veteranRules)
    val rankTitle = FlagshipVeterancy.titleForRank(rank)
    val nextRankXp = FlagshipVeterancy.nextRankXp(condition.veteranXp, veteranRules)
    val safeXp = condition.veteranXp.coerceAtLeast(0)

    VisorPanelShell(
        accent = VisorColors.AccentPrimary,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorPressableBox(
                onClick = onToggleExpanded,
                accent = VisorColors.AccentPrimary,
                fill = VisorColors.HudGlass.copy(alpha = 0.88f),
                border = VisorColors.HudSteel.copy(alpha = 0.40f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // [V65d-2] Компактный силуэт/эмблема флагмана с тиром корпуса.
                    val emblemShape = remember { CutCornerShape(6.dp) }
                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .clip(emblemShape)
                            .background(VisorColors.BgDeep.copy(alpha = 0.92f), emblemShape)
                            .border(
                                1.dp,
                                if (condition.damaged) VisorColors.Warning.copy(alpha = 0.70f)
                                else VisorColors.AccentPrimary.copy(alpha = 0.55f),
                                emblemShape,
                            )
                            .padding(vertical = 5.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        VisorIcon(
                            imageVector = VisorIcons.shipSilhouette(ShipClass.CARRIER),
                            tint = if (condition.damaged) VisorColors.Warning else VisorColors.AccentHighlight,
                            size = 24.dp,
                        )
                        VisorText(
                            entry.ship.tier.name,
                            style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                            color = VisorColors.AccentHighlight,
                        )
                    }

                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VisorText(
                                name.uppercase(Locale.US),
                                style = VisorType.label,
                                color = VisorColors.TextPrimary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            VisorBadge(
                                text = "РАНГ ${rank + 1} · ${rankTitle.uppercase(Locale.US)}",
                                color = VisorColors.VoidCores,
                            )
                            if (condition.damaged) {
                                VisorBadge(text = "РЕМОНТ", color = VisorColors.Warning)
                            }
                            if (condition.avoidCombat) {
                                VisorBadge(text = "УВОД", color = VisorColors.AccentHighlight)
                            }
                            VisorText(
                                "${entry.planetName} · орбита ${entry.orbit}" +
                                    if (entry.count > 1) " · ×${entry.count}" else "",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 1,
                            )
                        }

                        // Пассивная роль и аура из реальных данных модели.
                        VisorText(
                            flagshipRoleAndAuraLine(playerFaction, safeXp, veteranRules),
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 2,
                        )

                        // [V65d-2] Понятные русские подписи и иконки у всех четырёх счётчиков флагмана.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.ShieldDefense,
                                    tint = if (condition.damaged) VisorColors.Warning else VisorColors.AccentHighlight,
                                    size = 12.dp,
                                )
                                VisorText(
                                    "Корпус ${formatWhole(currentHp)}/${formatWhole(shipStats.hp)} · Щит ${formatWhole(shipStats.shield)}",
                                    style = VisorType.micro,
                                    color = if (condition.damaged) VisorColors.Warning else VisorColors.TextPrimary,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.EscortShip,
                                    tint = VisorColors.AccentPrimary,
                                    size = 12.dp,
                                )
                                VisorText(
                                    "Ангар ${entry.escortSlots}/${entry.escortCapacity} сл.",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorIcon(
                                    imageVector = VisorIcons.Helmet,
                                    tint = VisorColors.Gas,
                                    size = 12.dp,
                                )
                                VisorText(
                                    "Десант ${entry.troopUsedText}/${entry.troopCapacityText}",
                                    style = VisorType.micro,
                                    color = VisorColors.TextPrimary,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HudGlyph(
                                    icon = HudIcons.Bolt,
                                    tint = VisorColors.VoidCores,
                                    size = 11.dp,
                                )
                                VisorText(
                                    if (nextRankXp != null) "Опыт $safeXp/$nextRankXp" else "Опыт $safeXp (макс.)",
                                    style = VisorType.micro,
                                    color = VisorColors.VoidCores,
                                )
                            }
                        }

                        if (nextRankXp != null) {
                            VisorProgressBar(
                                fraction = FlagshipVeterancy.progress(safeXp, veteranRules),
                                fillColor = VisorColors.VoidCores,
                                height = 3.dp,
                            )
                        }
                    }
                }
            }
            VisorIconButton(
                icon = VisorIcons.Edit,
                contentDescription = "ПЕРЕИМЕНОВАТЬ ФЛАГМАН",
                onClick = onRequestRename,
                accent = VisorColors.AccentPrimary,
                size = 32.dp,
            )
            VisorIconButton(
                icon = if (expanded) VisorIcons.ChevronUp else VisorIcons.ChevronDown,
                contentDescription = if (expanded) "СВЕРНУТЬ КАРТОЧКУ" else "РАСКРЫТЬ КАРТОЧКУ",
                onClick = onToggleExpanded,
                accent = VisorColors.AccentPrimary,
                size = 32.dp,
            )
        }
        if (targets.isNotEmpty() && !condition.damaged && !expanded) {
            VisorSecondaryButton(
                label = "ПЕРЕБРОСИТЬ НА КОЛОНИЮ",
                accent = VisorColors.AccentPrimary,
                onClick = {
                    onToggleExpanded()
                    moving = true
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
            )
        }

        if (!expanded) return@VisorPanelShell

        // [V71b] Компактный переключатель «Избегать боя / Увод флота» с подсказкой.
        VisorStatWell(
            modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                VisorText(
                    "Избегать боя",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                )
                VisorText(
                    "При атаке колонии уводит флагман с ангаром на ближайшую базу",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                )
            }
            VisorTacticalToggle(
                checked = condition.avoidCombat,
                onCheckedChange = onToggleAvoidCombat,
                accent = VisorColors.AccentPrimary,
            )
        }

        // [V62e-6a] Переброска закреплена сразу под шапкой: погрузка десанта
        // добавляет строки ниже и больше не вытесняет кнопку за край карточки.
        if (!moving) {
            VisorSecondaryButton(
                label = when {
                    flagshipRepairLock -> "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА"
                    targets.isEmpty() -> "ПЕРЕБРОСИТЬ НЕКУДА"
                    else -> "ПЕРЕБРОСИТЬ НА КОЛОНИЮ"
                },
                accent = accent,
                enabled = targets.isNotEmpty() && !flagshipRepairLock,
                onClick = { moving = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
            )
        }

        // [FL-04] Переброска на свою планету: выбор цели чипами и одна кнопка.
        if (moving) {
            VisorText(
                "Выберите свою колонию назначения — десант и эскорт летят вместе с носителем",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
            if (targets.isEmpty()) {
                VisorText("НЕТ ДРУГИХ КОЛОНИЙ", style = VisorType.micro, color = VisorColors.TextSecondary)
            } else {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    targets.forEach { target ->
                        VisorChip(
                            label = shortLabel(target.name.uppercase(Locale.US), 20),
                            selected = targetId == target.id,
                            accent = accent,
                            onClick = { targetId = target.id },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorGlassButton(
                    label = "ПЕРЕБРОСИТЬ НА КОЛОНИЮ",
                    accent = accent,
                    enabled = targetId != null && !flagshipRepairLock,
                    onClick = {
                        targetId?.let { id ->
                            onRelocate(id)
                            moving = false
                            targetId = null
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 26.dp),
                )
                VisorSecondaryButton(
                    label = "ОТМЕНА",
                    accent = accent,
                    onClick = {
                        moving = false
                        targetId = null
                    },
                    modifier = Modifier.heightIn(min = 26.dp),
                )
            }
        }

        // [BTL-03] Состояние повреждённого флагмана: ремонт и блокировка вылетов.
        if (condition.damaged) {
            FlagshipRepairBlock(
                condition = condition,
                now = now,
                planetResources = entry.planetResources,
                repairCost = repairCost,
                onRepair = onRepair,
            )
        }
        // [V65h-2] Дублирующий блок «ЭСКОРТ 0 / 12» убран: счётчик ангара живёт
        // в шапке («Ангар X / Y») и в одной компактной строке секции ниже.
        EscortHangarSection(
            entry = entry,
            accent = accent,
            onTransfer = onTransferEscort,
            onLoadAuto = onLoadEscortAuto,
            onUnloadAll = onUnloadEscortAll,
            otherColonyEscorts = otherColonyEscorts,
        )

        // [QA-06] Пустой обмен десантом не разворачиваем в блок — только
        // честная подсказка, где десант берётся.
        if (entry.garrison.values.sum() == 0 && entry.plan.values.sum() == 0) {
            VisorText(
                "Десант обучается в казарме колонии",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
            )
        } else {
            TroopExchangeSection(
                garrison = entry.garrison,
                plan = entry.plan,
                ships = mapOf(entry.ship to entry.count),
                capacity = entry.troopCapacity,
                accent = accent,
                onPlanChange = onPlanChange,
            )
        }

        // Шаблоны предзагрузки: тап применяет состав в один тап, кнопка
        // сохраняет текущий десант и эскорт под новым именем.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            templates.forEach { template ->
                VisorChip(
                    label = template.name,
                    selected = false,
                    onClick = { onApplyTemplate(template) },
                    accent = VisorColors.AccentPrimary,
                )
            }
            // [V33-03] Стандартная вторичная кнопка HUD v2.1: рамка, фон и
            // тактильный отклик нажатия, а не плоский текст.
            VisorSecondaryButton(
                label = "СОХР. ШАБЛОН",
                accent = VisorColors.AccentPrimary,
                onClick = { onSaveTemplate("ШАБЛОН ${templates.size + 1}") },
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 26.dp),
            )
        }

        // [V63k] Если на планете носителя не хватает десанта под шаблон или вылет,
        // показываем тыловые колонии со свободными войсками и быстрый вылет DEPLOY.
        val localGarrisonTotal = entry.garrison.values.sum()
        val templateMissingTroops = templates.any { tpl ->
            tpl.troops.any { (troop, needed) -> needed > (entry.garrison[troop] ?: 0) }
        }
        val showEmpireTroopSummary = otherColonyTroops.isNotEmpty() &&
            (localGarrisonTotal == 0 || templateMissingTroops || localGarrisonTotal < entry.troopCapacity.toInt())
        if (showEmpireTroopSummary) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.BgDeep.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                    .border(1.dp, VisorColors.Gas.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorIcon(VisorIcons.Helmet, tint = VisorColors.Gas, size = 12.dp)
                    VisorText(
                        "СВОБОДНЫЙ ДЕСАНТ В ИМПЕРИИ: " + otherColonyTroops.joinToString(" · ") { (colony, count) ->
                            "${colony.name.uppercase(Locale.US)} ($count)"
                        },
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    otherColonyTroops.forEach { (colony, count) ->
                        VisorSecondaryButton(
                            label = "ПЕРЕБАЗИРОВАТЬ → ${shortLabel(colony.name.uppercase(Locale.US), 14)} ($count)",
                            accent = VisorColors.Gas,
                            enabled = !flagshipRepairLock,
                            onClick = { onRelocate(colony.id) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 26.dp),
                        )
                    }
                }
            }
        }

        // [FL-02] Апгрейд тира: цена — разница тиров, склад планеты остановки.
        FlagshipUpgradeBlock(
            atMaxTier = atMaxTier,
            nextTier = nextTier,
            upgradeCost = upgradeCost,
            affordable = affordable,
            flagshipRepairLock = flagshipRepairLock,
            entry = entry,
            donorColony = donorColony,
            onDeliverFromDonor = onDeliverFromDonor,
            onUpgrade = onUpgrade,
        )

        // [QA-01] Переименование вынесено в центрированный модальный диалог
        // (карандаш в шапке); встроенного поля и дубля ОТМЕНА больше нет.
    }
}
