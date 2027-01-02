package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.tech.TechEffect
import com.voidalliances.core.tech.TechResearch
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import com.voidalliances.core.tech.Technology
import java.util.Locale
import kotlin.math.roundToInt

private enum class TechCategoryFilter(val label: String) {
    ALL("ВСЕ"),
    ECONOMY("ДОБЫЧА"),
    FLEET("ФЛОТ И БОЙ"),
    BASE("БАЗА И СКАНЕР"),
    ;

    fun matches(effect: TechEffect): Boolean = when (this) {
        ALL -> true
        ECONOMY -> effect == TechEffect.PRODUCTION_MTL ||
            effect == TechEffect.PRODUCTION_GAS ||
            effect == TechEffect.PRODUCTION_CRY ||
            effect == TechEffect.LOGISTICS
        FLEET -> effect == TechEffect.FLIGHT_SPEED || effect == TechEffect.DEFENSE || effect == TechEffect.LOGISTICS
        BASE -> effect == TechEffect.BUILD_SPEED || effect == TechEffect.SCANNER_RANGE || effect == TechEffect.NONE
    }
}

private fun activeTechBonusesLine(tree: TechTreeState): String {
    val parts = buildList {
        val mtl = (TechTree.metalProductionBonus(tree) * 100.0).roundToInt()
        val gas = (TechTree.gasProductionBonus(tree) * 100.0).roundToInt()
        val cry = (TechTree.crystalsProductionBonus(tree) * 100.0).roundToInt()
        val build = (TechTree.buildSpeedBonus(tree) * 100.0).roundToInt()
        val flight = (TechTree.flightSpeedBonus(tree) * 100.0).roundToInt()
        val def = (TechTree.defenseBonus(tree) * 100.0).roundToInt()
        val scan = (TechTree.scannerRangeBonus(tree) * 100.0).roundToInt()
        val logistics = (TechTree.logisticsHoldBonus(tree) * 100.0).roundToInt()
        if (mtl > 0) add("MTL +$mtl%")
        if (gas > 0) add("GAS +$gas%")
        if (cry > 0) add("CRY +$cry%")
        if (build > 0) add("стройка +$build%")
        if (flight > 0) add("флот +$flight%")
        if (def > 0) add("оборона +$def%")
        if (scan > 0) add("сканер +$scan%")
        if (logistics > 0) add("трюм/трофеи +$logistics%")
    }
    return if (parts.isEmpty()) "Активные бонусы: нет" else "Бонусы: " + parts.joinToString(" · ")
}

private fun techBonusProgressionText(effect: TechEffect, tree: TechTreeState, completed: Boolean): String {
    val step = (TechTree.BONUS_PER_TECH * 100.0).roundToInt()
    fun line(name: String, curPct: Int, extra: String = ""): String = if (completed) {
        "Активный бонус: $name +$curPct%$extra"
    } else {
        "Бонус: $name +$curPct% → +${curPct + step}%$extra"
    }
    return when (effect) {
        TechEffect.NONE -> "Базовая технология"
        TechEffect.PRODUCTION_MTL -> line("добыча MTL", (TechTree.metalProductionBonus(tree) * 100.0).roundToInt())
        TechEffect.PRODUCTION_GAS -> line("добыча GAS", (TechTree.gasProductionBonus(tree) * 100.0).roundToInt())
        TechEffect.PRODUCTION_CRY -> line("добыча CRY", (TechTree.crystalsProductionBonus(tree) * 100.0).roundToInt())
        TechEffect.BUILD_SPEED -> line("скорость стройки", (TechTree.buildSpeedBonus(tree) * 100.0).roundToInt())
        TechEffect.FLIGHT_SPEED -> line(
            "скорость флотов",
            (TechTree.flightSpeedBonus(tree) * 100.0).roundToInt(),
            if (!completed && TechTree.effectCount(tree, TechEffect.FLIGHT_SPEED) == 0) " (+1 к лимиту флагманов)" else "",
        )
        TechEffect.DEFENSE -> line("прочность и оборона", (TechTree.defenseBonus(tree) * 100.0).roundToInt())
        TechEffect.SCANNER_RANGE -> line("дальность сканера", (TechTree.scannerRangeBonus(tree) * 100.0).roundToInt())
        TechEffect.LOGISTICS -> {
            val logStep = 15
            val curPct = (TechTree.logisticsHoldBonus(tree) * 100.0).roundToInt()
            if (completed) {
                "Активный бонус: трюм и трофейный отсек +$curPct%"
            } else {
                "Бонус: трюм и трофейный отсек +$curPct% → +${curPct + logStep}%"
            }
        }
    }
}

/**
 * Панель «ТЕХНОЛОГИИ»: исследование технологий с оплатой со склада выбранной
 * колонии игрока.
 *
 * Все информационные блоки (выбор склада, активное исследование и каталог)
 * прокручиваются внутри одного `LazyColumn`, чтобы на компактном ландшафтном
 * экране `800×360` при `fontScale = 1.3f` список не схлопывался.
 */
@Composable
fun TechScreen(
    state: GameState,
    accent: Color,
    now: Long = state.serverTimestamp,
    initialPlanetId: String? = null,
    onStartResearch: (techId: String, planetId: String) -> Unit = { _, _ -> },
    onCancelResearch: () -> Unit = {},
    onSpeedUpResearch: (() -> Unit)? = null,
    onOpenBaseForLab: ((planetId: String) -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tree = state.techTree
    val ownedPlanets = remember(state.player.id, state.planets) {
        state.planets.filter { it.ownerId == state.player.id }
    }
    var planetId by remember(ownedPlanets.map { it.id }, initialPlanetId) {
        val preferred = ownedPlanets.firstOrNull { it.id == initialPlanetId }?.id
        mutableStateOf(preferred ?: ownedPlanets.firstOrNull()?.id)
    }
    val selectedPlanet = ownedPlanets.firstOrNull { it.id == planetId } ?: ownedPlanets.firstOrNull()
    val techLabLevel = remember(state.player.id, state.planets) {
        TechTree.empireTechLabLevel(state.planets, state.player.id)
    }
    val labTargetPlanetId = remember(ownedPlanets, selectedPlanet?.id, techLabLevel) {
        val hasFreeGroundSlot: (Planet) -> Boolean = { p ->
            p.slots.any { it.type == null && !it.isOrbitalSlot }
        }
        if (techLabLevel <= 0) {
            selectedPlanet?.takeIf(hasFreeGroundSlot)?.id
                ?: ownedPlanets.firstOrNull(hasFreeGroundSlot)?.id
                ?: selectedPlanet?.id
                ?: ownedPlanets.firstOrNull()?.id
        } else {
            val bestLab = ownedPlanets
                .filter { it.techLabLevel > 0 }
                .sortedWith(
                    compareByDescending<Planet> { it.techLabLevel }
                        .thenByDescending { it.id == selectedPlanet?.id },
                )
                .firstOrNull()
            bestLab?.id
                ?: ownedPlanets.firstOrNull(hasFreeGroundSlot)?.id
                ?: selectedPlanet?.id
                ?: ownedPlanets.firstOrNull()?.id
        }
    }
    val activeResearch = tree.research
    val inProgressId = TechTree.inProgress(tree)
    val completed = TechTree.completed(tree)
    var categoryFilter by remember { mutableStateOf(TechCategoryFilter.ALL) }
    val filteredTechnologies = remember(categoryFilter) {
        TechTree.technologies.filter { categoryFilter.matches(it.effect) }
    }
    val activeBonusesSummary = remember(tree) { activeTechBonusesLine(tree) }
    val availableTechs = remember(tree, techLabLevel, state.player.faction) {
        val idleTree = tree.copy(research = null)
        TechTree.technologies.filter { tech ->
            tech.id !in completed &&
                inProgressId != tech.id &&
                TechTree.researchBlockReason(idleTree, tech.id, techLabLevel, state.player.faction) == null
        }
    }

    BackHandler(onBack = onClose)

    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            fillHeight = true,
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // [V65d-2] Сжатая 2-строчная верхняя зона: шапка со сводкой активных бонусов и ресурсами склада +
                // единая компактная полоса категорий и переключения колонии-склада.
                VisorModalHeader(
                    title = "ТЕХНОЛОГИИ",
                    subtitle = "Изучено ${completed.size}/${TechTree.technologies.size} · Лаборатория ур. $techLabLevel · $activeBonusesSummary",
                    hudIcon = HudIcons.Science,
                    onClose = onClose,
                    accent = VisorColors.AccentPrimary,
                    trailingExtra = if (selectedPlanet != null) {
                        {
                            VisorStatWell(
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                HudStatTag(HudIcons.Metal, formatAmount(selectedPlanet.resources.metal), textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Fuel, formatAmount(selectedPlanet.resources.gas), textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Crystal, formatAmount(selectedPlanet.resources.crystals), textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Core, "${state.player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                            }
                        }
                    } else {
                        null
                    },
                )

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TechCategoryFilter.entries.forEach { cat ->
                            VisorChip(
                                label = cat.label,
                                selected = categoryFilter == cat,
                                accent = VisorColors.AccentPrimary,
                                onClick = { categoryFilter = cat },
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                                modifier = Modifier.heightIn(min = 22.dp),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(16.dp)
                            .background(VisorColors.BorderSubtle),
                    )
                    if (ownedPlanets.isNotEmpty()) {
                        VisorText("Склад:", style = VisorType.micro, color = VisorColors.TextSecondary)
                        Row(
                            Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ownedPlanets.forEach { planet ->
                                val canAffordAny = availableTechs.any { planet.resources.covers(it.cost) }
                                VisorChip(
                                    label = planet.name.uppercase(Locale.US),
                                    selected = planet.id == selectedPlanet?.id,
                                    accent = VisorColors.AccentPrimary,
                                    leading = {
                                        Box(
                                            Modifier
                                                .size(5.dp)
                                                .background(
                                                    if (canAffordAny) VisorColors.AccentHighlight else VisorColors.TextSecondary.copy(alpha = 0.45f),
                                                    CircleShape,
                                                ),
                                        )
                                    },
                                    onClick = { planetId = planet.id },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                            }
                        }
                    } else {
                        VisorText(
                            "Нет подконтрольных колоний — исследования недоступны",
                            style = VisorType.micro,
                            color = VisorColors.Danger,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f).scrollEdgeFade(),
                    contentPadding = PaddingValues(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (activeResearch != null) {
                        item(key = "active_research") {
                            ActiveResearchCard(
                                research = activeResearch,
                                tech = TechTree.byId(activeResearch.techId),
                                tree = tree,
                                sourcePlanetName = activeResearch.sourcePlanetId?.let { id ->
                                    state.planet(id)?.name
                                },
                                now = now,
                                voidCores = state.player.voidCores,
                                speedupRules = state.balanceConfig.speedup,
                                accent = accent,
                                onSpeedUp = onSpeedUpResearch,
                                onCancel = onCancelResearch,
                            )
                        }
                    }

                    items(filteredTechnologies, key = { it.id }) { tech ->
                        val isCompleted = tech.id in completed
                        val isInProgress = inProgressId == tech.id
                        val techBlockReason = if (!isCompleted && !isInProgress) {
                            TechTree.researchBlockReason(tree, tech.id, techLabLevel, state.player.faction)
                        } else {
                            null
                        }
                        val requirementsBlocked = if (!isCompleted && !isInProgress) {
                            TechTree.researchBlockReason(
                                tree.copy(research = null),
                                tech.id,
                                techLabLevel,
                                state.player.faction,
                            )
                        } else {
                            null
                        }
                        val busyWithOtherResearch = activeResearch != null &&
                            inProgressId != tech.id &&
                            requirementsBlocked == null
                        val missingResources = if (!isCompleted && !isInProgress && selectedPlanet != null) {
                            TechTree.missingResourcesLabel(tech.cost, selectedPlanet.resources)
                        } else {
                            null
                        }
                        val missingCores = if (!isCompleted && !isInProgress && tech.vcCost > 0L && state.player.voidCores < tech.vcCost) {
                            tech.vcCost - state.player.voidCores
                        } else {
                            0L
                        }
                        val needsTechLab = !isCompleted && !isInProgress && techLabLevel < tech.requiredTechLabLevel
                        TechCard(
                            tech = tech,
                            tree = tree,
                            playerFaction = state.player.faction,
                            techLabLevel = techLabLevel,
                            accent = accent,
                            selectedPlanetName = selectedPlanet?.name,
                            completed = isCompleted,
                            inProgress = isInProgress,
                            techBlockReason = techBlockReason,
                            busyWithOtherResearch = busyWithOtherResearch,
                            missingResources = missingResources,
                            missingCores = missingCores,
                            needsTechLab = needsTechLab,
                            hasZeroTechLab = techLabLevel <= 0,
                            onGoToBaseForLab = if (needsTechLab && onOpenBaseForLab != null && labTargetPlanetId != null) {
                                { onOpenBaseForLab(labTargetPlanetId) }
                            } else {
                                null
                            },
                            onStart = {
                                val targetPlanet = selectedPlanet ?: return@TechCard
                                onStartResearch(tech.id, targetPlanet.id)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveResearchCard(
    research: TechResearch,
    tech: Technology?,
    tree: TechTreeState,
    sourcePlanetName: String?,
    now: Long,
    voidCores: Long,
    speedupRules: com.voidalliances.core.balance.BalanceConfig.SpeedupRules,
    accent: Color,
    onSpeedUp: (() -> Unit)?,
    onCancel: () -> Unit,
) {
    val remaining = TechTree.researchRemainingMs(TechTreeState(research = research), now)
    val totalDuration = (research.completesAt - research.startedAt).coerceAtLeast(1L)
    val progress = (1.0 - remaining.toDouble() / totalDuration.toDouble()).toFloat().coerceIn(0f, 1f)
    // [V65h-2] Полная длительность исследования для правила `> 2 мин`.
    val speedupCost = speedupRules.costForMs(remaining, SpeedupKind.STANDARD, totalDuration)
    val etaClock = formatCompletionClock(remaining, now)
    VisorPanelShell(
        accent = VisorColors.AccentHighlight,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudGlyph(icon = HudIcons.Science, size = 15.dp, tint = HudColors.Accent)
            VisorText(
                "Исследуется: ${tech?.name ?: TechTree.byId(research.techId)?.name ?: "Технология"}",
                style = VisorType.label,
                color = VisorColors.AccentHighlight,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (etaClock.isNotEmpty()) {
                VisorText(
                    etaClock,
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 1,
                )
            }
            VisorBadge(text = formatTechDuration(remaining), color = VisorColors.AccentHighlight)
        }
        VisorProgressBar(
            fraction = progress,
            fillColor = VisorColors.AccentHighlight,
            height = 4.dp,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val detail = buildString {
                if (tech != null) append(techBonusProgressionText(tech.effect, tree, completed = false))
                if (sourcePlanetName != null) {
                    if (isNotEmpty()) append(" · ")
                    append("оплата: $sourcePlanetName")
                }
            }
            VisorText(
                detail,
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (onSpeedUp != null) {
                VisorSecondaryButton(
                    label = formatSpeedupLabel(speedupCost, compact = true),
                    accent = VisorColors.AccentPrimary,
                    enabled = voidCores >= speedupCost,
                    leading = if (speedupCost > 0L) {
                        { HudGlyph(icon = HudIcons.Core, size = 11.dp, tint = VisorColors.VoidCores) }
                    } else {
                        null
                    },
                    onClick = onSpeedUp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    modifier = Modifier.heightIn(min = 25.dp),
                )
            }
            VisorDangerButton(
                label = "ОТМЕНИТЬ",
                onClick = onCancel,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                modifier = Modifier.heightIn(min = 25.dp),
            )
        }
    }
}

@Composable
private fun TechCard(
    tech: Technology,
    tree: TechTreeState,
    playerFaction: Faction,
    techLabLevel: Int,
    accent: Color,
    selectedPlanetName: String?,
    completed: Boolean,
    inProgress: Boolean,
    techBlockReason: String?,
    /** Другое исследование уже идёт, а требования этой технологии выполнены. */
    busyWithOtherResearch: Boolean = false,
    missingResources: String?,
    missingCores: Long,
    needsTechLab: Boolean = false,
    hasZeroTechLab: Boolean = false,
    onGoToBaseForLab: (() -> Unit)? = null,
    onStart: () -> Unit,
) {
    val hasPlanet = selectedPlanetName != null
    val hasResources = hasPlanet && missingResources == null && missingCores <= 0L
    val canStart = !completed && !inProgress && techBlockReason == null && hasResources
    val completedSet = tree.completed
    val missingPrereqs = tech.prerequisites.filter { it !in completedSet }
    val factionMismatch = tech.faction != null && tech.faction != playerFaction

    val (badgeText, badgeColor) = when {
        completed -> "ИЗУЧЕНО" to VisorColors.Gas
        inProgress -> "В РАБОТЕ" to VisorColors.AccentHighlight
        busyWithOtherResearch -> "ЗАНЯТО" to VisorColors.Warning
        techBlockReason != null -> "ЗАКРЫТО" to VisorColors.TextSecondary
        !hasResources -> "НЕХВАТКА" to VisorColors.Danger
        else -> "ДОСТУПНО" to VisorColors.AccentPrimary
    }

    val cardAccent = when {
        completed || inProgress -> VisorColors.AccentHighlight
        canStart -> VisorColors.AccentPrimary
        else -> VisorColors.BorderSubtle
    }

    VisorPanelShell(
        accent = cardAccent,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudGlyph(
                icon = HudIcons.Science,
                size = 13.dp,
                tint = if (completed || canStart || inProgress) HudColors.Accent else HudColors.TextSecondary,
            )
            VisorText(
                tech.name,
                style = VisorType.label,
                color = VisorColors.TextPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            VisorBadge(
                text = "ВРЕМЯ ${formatTechDuration(tech.researchTimeMs)}",
                color = VisorColors.AccentPrimary,
            )
            VisorBadge(text = badgeText, color = badgeColor)
        }

        // Обычный регистр: описание + текущий и следующий бонус.
        VisorText(
            "${sentenceCase(tech.description)} ${techBonusProgressionText(tech.effect, tree, completed)}.",
            style = VisorType.micro,
            color = if (completed) VisorColors.Gas else VisorColors.TextPrimary.copy(alpha = 0.90f),
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )

        // Явные зависимости: уровень лаборатории, предшествующие технологии и фракция.
        val dependencyLine = buildList {
            if (tech.requiredTechLabLevel > 0) {
                if (techLabLevel < tech.requiredTechLabLevel) {
                    add("Требуется лаборатория ур. ${tech.requiredTechLabLevel} (сейчас ур. $techLabLevel)")
                } else {
                    add("Лаборатория ур. ${tech.requiredTechLabLevel} ✓")
                }
            }
            if (tech.prerequisites.isNotEmpty()) {
                val names = tech.prerequisites.joinToString(", ") { id ->
                    val title = TechTree.byId(id)?.name ?: id
                    if (id in completedSet) "«$title» ✓" else "«$title»"
                }
                add("Зависимости: $names")
            }
            if (tech.faction != null) {
                add(
                    if (factionMismatch) "Только для фракции «${tech.faction.displayNameRu}»"
                    else "Фракция: ${tech.faction.displayNameRu} ✓",
                )
            }
        }.joinToString(" · ")

        if (dependencyLine.isNotEmpty()) {
            val hasUnmetDependency = !completed && (needsTechLab || missingPrereqs.isNotEmpty() || factionMismatch)
            VisorText(
                dependencyLine,
                style = VisorType.micro,
                color = if (hasUnmetDependency) VisorColors.Warning else VisorColors.TextSecondary,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorStatWell(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (tech.cost.metal > 0.5) HudStatTag(HudIcons.Metal, "MTL ${formatAmount(tech.cost.metal)}", textColor = HudColors.TextPrimary)
                    if (tech.cost.gas > 0.5) HudStatTag(HudIcons.Fuel, "GAS ${formatAmount(tech.cost.gas)}", textColor = HudColors.TextPrimary)
                    if (tech.cost.crystals > 0.5) HudStatTag(HudIcons.Crystal, "CRY ${formatAmount(tech.cost.crystals)}", textColor = HudColors.TextPrimary)
                    if (tech.vcCost > 0L) HudStatTag(HudIcons.Core, "VC ${tech.vcCost}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                    if (!completed && !inProgress && missingResources != null) {
                        VisorText(
                            "Не хватает: $missingResources",
                            style = VisorType.micro,
                            color = VisorColors.Danger,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (!completed && !inProgress) {
                if (needsTechLab && onGoToBaseForLab != null) {
                    VisorSecondaryButton(
                        label = if (hasZeroTechLab) "ПОСТРОИТЬ ЛАБ." else "К БАЗЕ",
                        accent = VisorColors.AccentPrimary,
                        leading = { HudGlyph(HudIcons.Wrench, 11.dp, HudColors.Accent) },
                        onClick = onGoToBaseForLab,
                        modifier = Modifier.heightIn(min = 26.dp),
                    )
                } else {
                    VisorGlassButton(
                        label = when {
                            busyWithOtherResearch -> "ЗАНЯТО"
                            techBlockReason != null -> "ЗАКРЫТО"
                            !hasResources -> "НЕХВАТКА"
                            tech.vcCost > 0L -> "ИЗУЧИТЬ · ${tech.vcCost} VC"
                            else -> "ИССЛЕДОВАТЬ"
                        },
                        accent = VisorColors.AccentPrimary,
                        enabled = canStart,
                        onClick = onStart,
                        modifier = Modifier.heightIn(min = 26.dp),
                    )
                }
            }
        }
    }
}

private fun formatTechDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) + 999L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

@Composable
private fun BackHandler(onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onBack)
}

/** Демо-состояние для `@Preview` панели технологий с двумя колониями и разными складами. */
private fun previewTechState(
    now: Long = 1_700_000_000_000L,
    completed: Set<String> = emptySet(),
    research: TechResearch? = null,
): GameState {
    val player = PlayerProfile(
        id = "p1",
        nickname = "COMMANDER",
        faction = Faction.AEGIS,
        voidCores = 48,
    )
    val home = Planet(
        id = "pl_1",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        resources = Resources(metal = 1_500.0, gas = 800.0, crystals = 450.0),
        slots = listOf(BuildingSlot(slotId = 1, type = BuildingType.TECH_LAB, level = 2)),
        orbit = 1,
    )
    val outpost = Planet(
        id = "pl_2",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Vesta Outpost",
        biome = Biome.ICE,
        resources = Resources(metal = 40.0, gas = 20.0, crystals = 10.0),
        orbit = 2,
    )
    return GameState(
        player = player,
        planets = listOf(home, outpost),
        serverTimestamp = now,
        techTree = TechTreeState(seed = 42L, completed = completed, research = research),
    )
}

@Preview(name = "Tech 800x360 Available", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewTech800x360() {
    val state = remember { previewTechState() }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        TechScreen(state = state, accent = VisorColors.AegisAccent, onClose = {})
    }
}

@Preview(
    name = "Tech 800x360 Available (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewTechLargeFont800x360() {
    val state = remember { previewTechState() }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        TechScreen(state = state, accent = VisorColors.AegisAccent, onClose = {})
    }
}

@Preview(
    name = "Tech 800x360 In Progress (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewTechInProgress800x360() {
    val now = 1_700_000_000_000L
    val state = remember {
        previewTechState(
            now = now,
            completed = setOf("BASIC_SCANNERS"),
            research = TechResearch(
                techId = "PLASMA_DRIVES",
                startedAt = now - 20_000L,
                completesAt = now + 40_000L,
                sourcePlanetId = "pl_1",
            ),
        )
    }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        TechScreen(state = state, accent = VisorColors.AegisAccent, now = now, onClose = {})
    }
}

@Preview(
    name = "Tech 800x360 Completed (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewTechCompleted800x360() {
    val state = remember {
        previewTechState(
            completed = setOf("BASIC_SCANNERS", "MTL_REFINING", "AEGIS_SHIELDS"),
        )
    }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        TechScreen(state = state, accent = VisorColors.AegisAccent, onClose = {})
    }
}

@Preview(
    name = "Tech 800x360 Insufficient Stock (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewTechInsufficientStock800x360() {
    val state = remember { previewTechState() }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        TechScreen(
            state = state,
            accent = VisorColors.AegisAccent,
            initialPlanetId = "pl_2",
            onClose = {},
        )
    }
}
