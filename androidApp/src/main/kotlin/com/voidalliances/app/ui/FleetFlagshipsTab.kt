package com.voidalliances.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.fleet.FleetTroopTotals
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import java.util.Locale

/**
 * [FL-01] Компактная сводка вместо старого сломанного блока: реальные
 * флагманы `N / ЛИМИТ` и честная подсказка. Кнопки «ДОБАВИТЬ MK1» при
 * достигнутом лимите нет — сервер всё равно отклонит постройку.
 */
@Composable
internal fun FlagshipSummaryWell(
    flagshipCount: Int,
    flagshipLimit: Int,
    totals: FleetTroopTotals,
    /** Носители, которые ещё строятся на верфях колоний. */
    queuedFlagships: Int = 0,
) {
    val limitReached = flagshipCount >= flagshipLimit
    VisorStatWell(Modifier.fillMaxWidth()) {
        HudGlyph(
            icon = HudIcons.Fleet,
            size = 18.dp,
            tint = if (limitReached) HudColors.Warning else HudColors.Accent,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            VisorText(
                "ФЛАГМАНЫ $flagshipCount / $flagshipLimit" +
                    if (queuedFlagships > 0) " · строится: $queuedFlagships" else "",
                style = VisorType.label,
                color = if (limitReached) VisorColors.Warning else VisorColors.AccentHighlight,
            )
            VisorText(
                "Корабли: ${totals.shipCount} · десант на планетах: ${totals.garrisonCount} · " +
                    "в полёте: ${totals.inTransitShipCount} кор. / ${totals.inTransitTroopCount} дес.",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
        }
    }
    VisorText(
        if (limitReached) {
            "Лимит флагманов исчерпан. Развивайте существующие носители до MK2 / MK3."
        } else {
            "Свободных слотов ${(flagshipLimit - flagshipCount).coerceAtLeast(0)}. " +
                "Новый носитель строится на верфи базы."
        },
        style = VisorType.micro,
        color = VisorColors.TextSecondary,
        maxLines = 2,
    )
}

/**
 * [V33-01] Носители в очередях верфей: строка `СТРОИТСЯ` с планетой, тиром
 * и остатком времени. Пустой список не рисует пустой блок.
 */
@Composable
internal fun FlagshipsUnderConstruction(
    state: GameState,
    now: Long,
    accent: Color,
) {
    val orders = state.planets
        .filter { it.ownerId == state.player.id }
        .flatMap { planet ->
            planet.shipBuildQueue
                .filter { it.shipType.hull == ShipClass.CARRIER && it.remainingCount > 0 }
                .map { planet to it }
        }
    if (orders.isEmpty()) return
    val total = orders.sumOf { it.second.remainingCount }
    VisorPanelShell(accent = VisorColors.AccentPrimary) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HudGlyph(icon = HudIcons.Fleet, size = 15.dp, tint = HudColors.Warning)
            VisorText(
                "ФЛАГМАНЫ В СТРОЙКЕ: $total",
                style = VisorType.label,
                color = VisorColors.AccentHighlight,
            )
        }
        orders.forEach { (planet, order) ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorBadge(text = "СТРОИТСЯ", color = VisorColors.Warning)
                VisorText(
                    "${planet.name.uppercase(Locale.US)} · ${order.shipType.tier.name} × ${order.remainingCount}",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorText(
                    "ДО ${formatDuration((order.completesAt - now).coerceAtLeast(0L))}",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                )
            }
        }
    }
}

/** Флагманы, которые сейчас в миссии: имя берётся по планете вылета. */
@Composable
internal fun FlagshipsInFlight(
    missions: List<FleetMission>,
    player: PlayerProfile,
    now: Long,
    accent: Color,
) {
    VisorPanelShell(accent = VisorColors.AccentPrimary) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HudGlyph(icon = HudIcons.Fleet, size = 15.dp, tint = HudColors.Accent)
            VisorText("ФЛАГМАНЫ В ПОЛЁТЕ: ${missions.size}", style = VisorType.label, color = VisorColors.AccentHighlight)
        }
        missions.take(3).forEach { mission ->
            val carrier = mission.ships.entries
                .firstOrNull { it.key.hull == ShipClass.CARRIER && it.value > 0 }
                ?.key
            val name = carrier?.let { FlagshipNames.nameOf(player, mission.originPlanetId, it) }
                ?: FlagshipNames.DEFAULT
            VisorText(
                "${name.uppercase(Locale.US)} · ${mission.missionType.displayName.uppercase(Locale.US)} · " +
                    missionLine(mission, now),
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 2,
            )
        }
    }
}

/**
 * [V65d-2] Строка пассивной роли и ауры флагмана из реальных данных модели
 * (`ShipClass.CARRIER`, бонус фракции `FactionBonus` и ранг `FlagshipVeterancy`).
 */
internal fun flagshipRoleAndAuraLine(
    faction: Faction,
    veteranXp: Int,
    rules: BalanceConfig.FlagshipVeteranRules,
): String {
    val factionTrait = when (faction) {
        Faction.AEGIS -> {
            val pct = ((FactionBonus.AEGIS_SHIELD_MULTIPLIER - 1.0) * 100.0).toInt()
            "доктрина Эгиды: броня и щит +$pct%"
        }
        Faction.XYLAR -> {
            val pct = ((FactionBonus.XYLAR_DAMAGE_MULTIPLIER - 1.0) * 100.0).toInt()
            "доктрина Ксилара: урон +$pct%"
        }
        Faction.VESPERA -> {
            val pct = ((FactionBonus.VESPERA_SPEED_MULTIPLIER - 1.0) * 100.0).toInt()
            "доктрина Весперы: скорость +$pct%"
        }
        Faction.PIRATES -> ""
    }
    val bonuses = FlagshipVeterancy.bonusesForXp(veteranXp, rules)
    val aura = if (bonuses.rank <= 0) {
        "аура ранга со ${rules.rank1Xp} оп."
    } else {
        val parts = buildList {
            if (bonuses.repairPercent > 0) add("ремонт −${bonuses.repairPercent}%")
            if (bonuses.warpPercent > 0) add("варп +${bonuses.warpPercent}%")
            if (bonuses.lootPercent > 0) add("трофеи +${bonuses.lootPercent}%")
            if (bonuses.escortSavePercent > 0) add("спасение эскорта +${bonuses.escortSavePercent}%")
        }
        "аура: " + parts.joinToString(", ")
    }
    return buildString {
        append("Носитель ангара и десанта · аварийный варп")
        if (factionTrait.isNotEmpty()) append(" · $factionTrait")
        append(" · $aura")
    }
}

/** [BTL-03] Состояние повреждённого флагмана: ремонт и блокировка вылетов. */
@Composable
internal fun FlagshipRepairBlock(
    condition: com.voidalliances.core.model.FlagshipCondition,
    now: Long,
    planetResources: Resources,
    repairCost: Resources,
    onRepair: () -> Unit,
) {
    val underRepair = condition.isUnderRepair(now)
    VisorBadge(
        text = if (underRepair) "РЕМОНТ В ПРОЦЕССЕ" else "ТРЕБУЕТСЯ РЕМОНТ",
        color = VisorColors.Warning,
    )
    VisorProgressBar(
        fraction = condition.repairProgress(now),
        fillColor = VisorColors.Warning,
        height = 4.dp,
    )
    if (underRepair) {
        val repairRemaining = (condition.repairCompletesAt - now).coerceAtLeast(0L)
        val etaClock = formatCompletionClock(repairRemaining, now)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(
                "ГОТОВ ЧЕРЕЗ ${formatDuration(repairRemaining)}",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
            )
            if (etaClock.isNotEmpty()) {
                VisorText(
                    "· $etaClock",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    } else {
        val affordableRepair = planetResources.covers(repairCost)
        VisorStatWell(Modifier.fillMaxWidth()) {
            HudGlyph(HudIcons.Wrench, 14.dp, HudColors.Warning)
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudStatTag(HudIcons.Metal, "MTL ${formatAmount(repairCost.metal)}", textColor = HudColors.TextPrimary)
                HudStatTag(HudIcons.Fuel, "GAS ${formatAmount(repairCost.gas)}", textColor = HudColors.TextPrimary)
                HudStatTag(HudIcons.Crystal, "CRY ${formatAmount(repairCost.crystals)}", textColor = HudColors.TextPrimary)
            }
        }
        VisorGlassButton(
            label = "РЕМОНТИРОВАТЬ",
            onClick = onRepair,
            enabled = affordableRepair,
            accent = VisorColors.AccentPrimary,
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
        )
    }
}

/** [FL-02] Апгрейд тира: цена — разница тиров, склад планеты остановки. */
@Composable
internal fun FlagshipUpgradeBlock(
    atMaxTier: Boolean,
    nextTier: ShipTier?,
    upgradeCost: Resources?,
    affordable: Boolean,
    flagshipRepairLock: Boolean,
    entry: FlagshipEntry,
    donorColony: Planet?,
    onDeliverFromDonor: ((Planet) -> Unit)?,
    onUpgrade: () -> Unit,
) {
    if (atMaxTier) {
        VisorText(
            "МАКС. ТИР (MK3) · ДАЛЬШЕ УЛУЧШАТЬ НЕКУДА",
            style = VisorType.micro,
            color = VisorColors.AccentHighlight,
        )
    } else if (nextTier != null && upgradeCost != null) {
        VisorStatWell(Modifier.fillMaxWidth()) {
            VisorText("ДО ${nextTier.name}:", style = VisorType.micro, color = VisorColors.TextSecondary)
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (upgradeCost.metal > 0.0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceMetal, VisorColors.Metal, size = 12.dp)
                        VisorText(formatAmount(upgradeCost.metal), style = VisorType.micro, color = VisorColors.TextPrimary)
                    }
                }
                if (upgradeCost.gas > 0.0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceGas, VisorColors.Gas, size = 12.dp)
                        VisorText(formatAmount(upgradeCost.gas), style = VisorType.micro, color = VisorColors.TextPrimary)
                    }
                }
                if (upgradeCost.crystals > 0.0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorIcon(VisorIcons.ResourceCrystal, VisorColors.Crystals, size = 12.dp)
                        VisorText(formatAmount(upgradeCost.crystals), style = VisorType.micro, color = VisorColors.TextPrimary)
                    }
                }
            }
        }
        VisorSecondaryButton(
            label = if (flagshipRepairLock) {
                "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА"
            } else {
                "УЛУЧШИТЬ ДО ${nextTier.name}"
            },
            accent = VisorColors.AccentPrimary,
            enabled = affordable && !flagshipRepairLock,
            onClick = onUpgrade,
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
        )
        if (flagshipRepairLock) {
            VisorText(
                "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА",
                style = VisorType.micro,
                color = VisorColors.Warning,
                maxLines = 2,
            )
        }
        if (!affordable) {
            VisorText(
                "НЕ ХВАТАЕТ РЕСУРСОВ НА СКЛАДЕ ${entry.planetName.uppercase(Locale.US)}",
                style = VisorType.micro,
                color = VisorColors.Warning,
                maxLines = 2,
            )
            if (donorColony != null && onDeliverFromDonor != null) {
                VisorSecondaryButton(
                    label = "ДОСТАВИТЬ С ${shortLabel(donorColony.name.uppercase(Locale.US), 16)}",
                    accent = VisorColors.AccentPrimary,
                    leading = { HudGlyph(HudIcons.Box, 12.dp, HudColors.Accent) },
                    onClick = { onDeliverFromDonor(donorColony) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            }
        }
    }
}
