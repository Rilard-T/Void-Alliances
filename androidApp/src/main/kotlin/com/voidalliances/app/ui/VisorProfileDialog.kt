package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import com.voidalliances.app.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voidalliances.core.economy.CommanderProfile
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.progression.CommanderMilestone
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import java.util.Locale

private fun doctrineBonusPercent(multiplier: Double): String {
    val pct = kotlin.math.round((multiplier - 1.0) * 100.0).toInt()
    return "+$pct%"
}

/** Короткая строка доктрины происхождения вида (актуально из [FactionBonus], без привязки к союзникам). */
private fun Faction.originDoctrineLine(): String = when (this) {
    Faction.AEGIS -> {
        val shield = doctrineBonusPercent(FactionBonus.shieldMultiplier(this))
        val armour = doctrineBonusPercent(FactionBonus.armourMultiplier(this))
        val value = if (shield == armour) shield else "$shield/$armour"
        "Союз Эгиды · Происхождение: $value щит и броня"
    }
    Faction.XYLAR ->
        "Улей Ксилар · Происхождение: ${doctrineBonusPercent(FactionBonus.damageMultiplier(this))} урон оружия"
    Faction.VESPERA -> {
        val production = doctrineBonusPercent(FactionBonus.productionMultiplier(this))
        val speed = doctrineBonusPercent(FactionBonus.speedMultiplier(this))
        val value = if (production == speed) production else "$production/$speed"
        "Пакт Весперы · Происхождение: $value добыча и полёт"
    }
    Faction.PIRATES -> "Вольные корсары"
}

/** Описание разблокировок и наград вехи Уровня Командира. */
private fun commanderMilestoneSummary(milestone: CommanderMilestone): String {
    val prev = (milestone.level - 1).coerceAtLeast(1)
    val unlocks = buildList {
        val prevCol = CommanderProgression.maxColoniesForLevel(prev)
        val curCol = CommanderProgression.maxColoniesForLevel(milestone.level)
        if (curCol > prevCol) add("Колонии → $curCol")
        val prevFlag = CommanderProgression.maxFlagshipsForLevel(prev)
        val curFlag = CommanderProgression.maxFlagshipsForLevel(milestone.level)
        if (curFlag > prevFlag) add("Флагманы → $curFlag")
        val prevRoute = CommanderProgression.maxAutoRoutesForLevel(prev)
        val curRoute = CommanderProgression.maxAutoRoutesForLevel(milestone.level)
        if (curRoute > prevRoute) add("Автомаршруты → $curRoute")
        if (milestone.hasReward) {
            add(
                "+${milestone.rewardMetal.toLong()} MTL · +${milestone.rewardGas.toLong()} GAS · " +
                    "+${milestone.rewardCrystals.toLong()} CRY",
            )
        }
    }
    return if (unlocks.isEmpty()) milestone.title else unlocks.joinToString(" · ")
}

@Composable
private fun CommanderMilestoneRow(
    milestone: CommanderMilestone,
    currentLevel: Int,
    currentXp: Long,
    claimed: Boolean,
    accent: Color,
) {
    val passed = milestone.level <= currentLevel
    val isNext = milestone.level == currentLevel + 1
    val remainingXp = (CommanderProgression.thresholdForLevel(milestone.level) - currentXp).coerceAtLeast(0L)
    val borderColor = when {
        isNext -> accent.copy(alpha = 0.85f)
        passed -> VisorColors.Gas.copy(alpha = 0.45f)
        else -> VisorColors.BorderSubtle
    }
    val bgColor = when {
        isNext -> VisorColors.AccentSoftFill.copy(alpha = 0.65f)
        passed -> VisorColors.BgDeep.copy(alpha = 0.72f)
        else -> VisorColors.BgDeep.copy(alpha = 0.50f)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(bgColor, RoundedCornerShape(4.dp))
            .border(1.dp, borderColor, RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorBadge(
                text = "Ур. ${milestone.level}",
                color = when {
                    isNext -> accent
                    passed -> VisorColors.Gas
                    else -> VisorColors.TextSecondary
                },
            )
            VisorText(
                milestone.title,
                style = VisorType.micro,
                color = if (passed || isNext) VisorColors.TextPrimary else VisorColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        VisorBadge(
            text = when {
                passed && milestone.hasReward && claimed -> "✓ ПОЛУЧЕНО"
                passed -> "✓ ПРОЙДЕНО"
                isNext -> "Ещё $remainingXp XP"
                else -> "${CommanderProgression.thresholdForLevel(milestone.level)} XP"
            },
            color = when {
                passed -> VisorColors.Gas
                isNext -> VisorColors.AccentHighlight
                else -> VisorColors.TextSecondary
            },
        )
        VisorText(
            if (isNext) {
                "Ещё $remainingXp XP до Ур. ${milestone.level} «${milestone.title}» · ${commanderMilestoneSummary(milestone)}"
            } else {
                commanderMilestoneSummary(milestone)
            },
            style = VisorType.micro,
            color = if (isNext) VisorColors.TextPrimary else VisorColors.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ProfileDialog(
    player: PlayerProfile,
    profile: CommanderProfile,
    onSelectPlanet: (String) -> Unit = {},
    // Тумблер щита новичка: показывается, только пока щит ещё может
    // действовать, чтобы не предлагать переключатель без эффекта.
    rookieShieldAvailable: Boolean = false,
    rookieShieldEnabled: Boolean = true,
    onToggleRookieShield: (Boolean) -> Unit = {},
    themeAccent: Color = player.faction.visorAccent(),
    activeRaids: List<ActiveRaid> = emptyList(),
    now: Long = System.currentTimeMillis(),
    flagshipCount: Int = 0,
    autoRouteCount: Int = player.cargoAutoRoutes.size,
    onDismiss: () -> Unit,
) {
    val accent = themeAccent
    val commanderLevel = CommanderProgression.levelForXp(player.commanderXp)
    val commanderTitle = CommanderProgression.titleForLevel(commanderLevel)
    val xpIntoLevel = CommanderProgression.xpIntoLevel(player.commanderXp)
    val xpForNext = CommanderProgression.xpForNextLevel(commanderLevel).coerceAtLeast(1L)
    val xpFraction = (xpIntoLevel.toFloat() / xpForNext.toFloat()).coerceIn(0f, 1f)
    val maxColonies = CommanderProgression.maxColoniesForLevel(commanderLevel)
    val maxFlagships = CommanderProgression.maxFlagshipsForLevel(commanderLevel)
    val maxAutoRoutes = CommanderProgression.maxAutoRoutesForLevel(commanderLevel)
    val milestones = remember { CommanderProgression.milestones() }
    val visibleMilestones = remember(milestones, commanderLevel) {
        val startIdx = (commanderLevel - 3).coerceAtLeast(0)
        milestones.drop(startIdx)
    }
    // Ступень разведки налётов по лучшему сканеру империи: точный отсчёт
    // до прибытия открывается со среднего сканера ([RaidIntel]).
    val raidScannerLevel = profile.colonies.maxOfOrNull { it.scannerLevel } ?: 0
    var confirmRemoveRookieShield by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(
        onBack = {
            if (confirmRemoveRookieShield) confirmRemoveRookieShield = false else onDismiss()
        },
    )
    VisorModalBackdrop(
        onDismiss = onDismiss,
    ) {
        val twoColumns = maxWidth >= 520.dp
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            fillHeight = true,
            frameRes = R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            VisorModalHeader(
                title = "${player.nickname.uppercase(Locale.US)} · Ур. $commanderLevel · $commanderTitle",
                subtitle = player.faction.originDoctrineLine(),
                accent = accent,
                onClose = onDismiss,
                leading = { PlayerAvatar(player.faction, player.nickname, size = 28.dp) },
            )
            Spacer(Modifier.height(5.dp))
            // [V66b-2] Прогресс-бар Уровня Командира и 3 компактных чипа лимитов аккаунта.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.BgDeep.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                    .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "Ур. $commanderLevel · $commanderTitle",
                        style = VisorType.micro,
                        color = VisorColors.AccentHighlight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    VisorText(
                        "$xpIntoLevel / $xpForNext XP",
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 1,
                    )
                }
                VisorProgressBar(
                    fraction = xpFraction,
                    fillColor = VisorColors.AccentHighlight,
                    height = 5.dp,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorBadge(
                        text = "Колонии ${profile.colonyCount} / $maxColonies",
                        color = if (profile.colonyCount >= maxColonies) VisorColors.Warning else VisorColors.AccentPrimary,
                    )
                    VisorBadge(
                        text = "Флагманы $flagshipCount / $maxFlagships",
                        color = if (flagshipCount >= maxFlagships) VisorColors.Warning else VisorColors.VoidCores,
                    )
                    VisorBadge(
                        text = "Автомаршруты $autoRouteCount / $maxAutoRoutes",
                        color = if (autoRouteCount >= maxAutoRoutes) VisorColors.Warning else VisorColors.Gas,
                    )
                }
                VisorText(
                    "XP за стройку, ремонт трофеев, технологии, контракты, бои и разведку.",
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))

            if (twoColumns) {
                // Двухколоночная раскладка: слева дорожка вех и имперские бонусы,
                // справа — сводка ресурсов, щит новичка и планеты империи.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(end = 4.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        VisorText("ДОРОЖКА ВЕХ КОМАНДИРА", style = VisorType.label, color = accent)
                        visibleMilestones.forEach { milestone ->
                            CommanderMilestoneRow(
                                milestone = milestone,
                                currentLevel = commanderLevel,
                                currentXp = player.commanderXp,
                                claimed = milestone.level in player.claimedCommanderMilestones,
                                accent = accent,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        VisorText("ИМПЕРСКИЕ БОНУСЫ", style = VisorType.label, color = accent)
                        profile.bonuses.forEach { bonus -> BonusRow(bonus = bonus, accent = accent) }
                        Spacer(Modifier.height(12.dp))
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(end = 6.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            HudStatTag(HudIcons.Core, "VC ${player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                            VisorText(
                                "MTL ${formatAmount(profile.totalResources.metal)} · GAS ${formatAmount(profile.totalResources.gas)} · CRY ${formatAmount(profile.totalResources.crystals)}",
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        VisorText(
                            "ДОБЫЧА/Ч: MTL ${formatEchoRatePerHour(profile.productionPerSecond.metal)}/ч · GAS ${formatEchoRatePerHour(profile.productionPerSecond.gas)}/ч · CRY ${formatEchoRatePerHour(profile.productionPerSecond.crystals)}/ч",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            maxLines = 2,
                        )
                        if (rookieShieldAvailable) {
                            VisorStatWell(Modifier.fillMaxWidth()) {
                                VisorText(
                                    "ЩИТ НОВИЧКА",
                                    style = VisorType.micro,
                                    color = VisorColors.TextSecondary,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f),
                                )
                                VisorBadge(
                                    text = if (rookieShieldEnabled) "АКТИВЕН" else "СНЯТ",
                                    color = if (rookieShieldEnabled) VisorColors.AccentPrimary else VisorColors.TextSecondary,
                                )
                                if (rookieShieldEnabled) {
                                    VisorSecondaryButton(
                                        label = "СНЯТЬ",
                                        accent = VisorColors.Warning,
                                        labelColor = VisorColors.HudAmber,
                                        borderColor = VisorColors.Warning.copy(alpha = 0.65f),
                                        onClick = { confirmRemoveRookieShield = true },
                                        modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 28.dp),
                                    )
                                } else {
                                    VisorPrimaryButton(
                                        label = "ВКЛЮЧИТЬ",
                                        accent = VisorColors.AccentPrimary,
                                        onClick = { onToggleRookieShield(true) },
                                        modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 28.dp),
                                    )
                                }
                            }
                        }
                        VisorText("ПЛАНЕТЫ ИМПЕРИИ", style = VisorType.label, color = accent)
                        profile.colonies.forEach { colony ->
                            val raid = activeRaids
                                .filter { it.targetPlanetId == colony.planetId && it.arrivesAt > now }
                                .minByOrNull { it.arrivesAt }
                            ColonyRow(
                                colony = colony,
                                accent = accent,
                                incomingRaidRemainingMs = raid
                                    ?.takeIf { RaidIntel.tierFor(raidScannerLevel).hasTimer }
                                    ?.let { it.arrivesAt - now },
                                onClick = { onSelectPlanet(colony.planetId) },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisorStatWell(Modifier.fillMaxWidth()) {
                        HudStatTag(HudIcons.Core, "VC ${player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                        VisorText(
                            "MTL ${formatAmount(profile.totalResources.metal)} · GAS ${formatAmount(profile.totalResources.gas)} · CRY ${formatAmount(profile.totalResources.crystals)}",
                            style = VisorType.micro,
                            color = VisorColors.TextPrimary,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    VisorText(
                        "ДОБЫЧА/Ч: MTL ${formatEchoRatePerHour(profile.productionPerSecond.metal)}/ч · GAS ${formatEchoRatePerHour(profile.productionPerSecond.gas)}/ч · CRY ${formatEchoRatePerHour(profile.productionPerSecond.crystals)}/ч",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 2,
                    )
                    if (rookieShieldAvailable) {
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            VisorText(
                                "ЩИТ НОВИЧКА",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 2,
                                modifier = Modifier.weight(1f),
                            )
                            VisorBadge(
                                text = if (rookieShieldEnabled) "АКТИВЕН" else "СНЯТ",
                                color = if (rookieShieldEnabled) VisorColors.AccentPrimary else VisorColors.TextSecondary,
                            )
                            if (rookieShieldEnabled) {
                                VisorSecondaryButton(
                                    label = "СНЯТЬ",
                                    accent = VisorColors.Warning,
                                    labelColor = VisorColors.HudAmber,
                                    borderColor = VisorColors.Warning.copy(alpha = 0.65f),
                                    onClick = { confirmRemoveRookieShield = true },
                                    modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 28.dp),
                                )
                            } else {
                                VisorPrimaryButton(
                                    label = "ВКЛЮЧИТЬ",
                                    accent = VisorColors.AccentPrimary,
                                    onClick = { onToggleRookieShield(true) },
                                    modifier = Modifier.widthIn(min = 84.dp).heightIn(min = 28.dp),
                                )
                            }
                        }
                    }
                    VisorText("ДОРОЖКА ВЕХ КОМАНДИРА", style = VisorType.label, color = accent)
                    visibleMilestones.forEach { milestone ->
                        CommanderMilestoneRow(
                            milestone = milestone,
                            currentLevel = commanderLevel,
                            currentXp = player.commanderXp,
                            claimed = milestone.level in player.claimedCommanderMilestones,
                            accent = accent,
                        )
                    }
                    VisorText("ИМПЕРСКИЕ БОНУСЫ", style = VisorType.label, color = accent)
                    profile.bonuses.forEach { bonus -> BonusRow(bonus = bonus, accent = accent) }
                    VisorText("ПЛАНЕТЫ ИМПЕРИИ", style = VisorType.label, color = accent)
                    profile.colonies.forEach { colony ->
                        val raid = activeRaids
                            .filter { it.targetPlanetId == colony.planetId && it.arrivesAt > now }
                            .minByOrNull { it.arrivesAt }
                        ColonyRow(
                            colony = colony,
                            accent = accent,
                            incomingRaidRemainingMs = raid
                                ?.takeIf { RaidIntel.tierFor(raidScannerLevel).hasTimer }
                                ?.let { it.arrivesAt - now },
                            onClick = { onSelectPlanet(colony.planetId) },
                        )
                    }
                }
            }
        }
        if (confirmRemoveRookieShield) {
                VisorModalBackdrop(
                    onDismiss = { confirmRemoveRookieShield = false },
                    compact = true,
                ) {
                    VisorPanel(
                        accent = VisorColors.Warning,
                        containerAlpha = 0.99f,
                        consumeClicks = true,
                        contentPadding = PaddingValues(12.dp),
                        frameRes = R.drawable.hud_modal_frame_compact,
                        modifier = Modifier
                            .fillMaxWidth(visorCompactModalWidthFraction())
                            .widthIn(max = 420.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VisorModalHeader(
                                title = "ЩИТ НОВИЧКА",
                                hudIcon = HudIcons.Emblem,
                                accent = VisorColors.Warning,
                                onClose = { confirmRemoveRookieShield = false },
                            )
                            VisorText(
                                "Снять щит новичка? Колонии станут доступны для налётов",
                                style = VisorType.body,
                                color = VisorColors.TextPrimary,
                                maxLines = 3,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VisorSecondaryButton(
                                    label = "ОТМЕНА",
                                    accent = VisorColors.AccentPrimary,
                                    onClick = { confirmRemoveRookieShield = false },
                                    modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                                )
                                VisorDangerButton(
                                    label = "СНЯТЬ ЩИТ",
                                    onClick = {
                                        confirmRemoveRookieShield = false
                                        onToggleRookieShield(false)
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
}
