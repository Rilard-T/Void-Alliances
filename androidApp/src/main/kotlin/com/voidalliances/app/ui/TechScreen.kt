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
import com.voidalliances.core.tech.TechResearch
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import com.voidalliances.core.tech.Technology
import java.util.Locale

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
    val activeResearch = tree.research
    val inProgressId = TechTree.inProgress(tree)
    val completed = TechTree.completed(tree)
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
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        val cardMaxWidth = if (spec.drawerTwoColumns) maxOf(spec.modalMaxWidth, 640.dp) else spec.modalMaxWidth
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .widthIn(max = cardMaxWidth)
                .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(240.dp)),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorModalHeader(
                    title = "ТЕХНОЛОГИИ",
                    subtitle = "ИЗУЧЕНО ${completed.size} / ${TechTree.technologies.size} · ЛАБ ИМПЕРИИ УР. $techLabLevel",
                    hudIcon = HudIcons.Science,
                    onClose = onClose,
                    accent = VisorColors.AccentPrimary,
                )

                // [QA-08] Подпись «СКЛАД СПИСАНИЯ» вынесена на отдельную строку:
                // в общем horizontalScroll она наезжала на первый чип колонии
                // и на длинные имена вроде HELIOS PRIME.
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorText("СКЛАД:", style = VisorType.micro, color = VisorColors.TextSecondary)
                        ownedPlanets.forEach { planet ->
                            val canAffordAny = availableTechs.any { planet.resources.covers(it.cost) }
                            VisorChip(
                                label = planet.name.uppercase(Locale.US),
                                selected = planet.id == selectedPlanet?.id,
                                accent = VisorColors.AccentPrimary,
                                leading = {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .background(
                                                if (canAffordAny) VisorColors.AccentHighlight else VisorColors.TextSecondary.copy(alpha = 0.45f),
                                                CircleShape,
                                            ),
                                    )
                                },
                                onClick = { planetId = planet.id },
                                modifier = Modifier.heightIn(min = 24.dp),
                            )
                        }
                    }
                    if (selectedPlanet != null) {
                        VisorStatWell(Modifier.fillMaxWidth()) {
                            HudGlyph(HudIcons.Box, 14.dp, HudColors.Accent)
                            Row(
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HudStatTag(HudIcons.Metal, "MTL ${formatAmount(selectedPlanet.resources.metal)}", textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Fuel, "GAS ${formatAmount(selectedPlanet.resources.gas)}", textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Crystal, "CRY ${formatAmount(selectedPlanet.resources.crystals)}", textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Core, "VC ${state.player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                            }
                        }
                    } else {
                        VisorText(
                            "НЕТ ПОДКОНТРОЛЬНЫХ КОЛОНИЙ · ИССЛЕДОВАНИЯ НЕДОСТУПНЫ",
                            style = VisorType.micro,
                            color = VisorColors.Danger,
                            maxLines = 2,
                        )
                    }
                }
                // Тонкий разделитель отделяет шапку склада от каталога.
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

                LazyColumn(
                    // [V27-11] Мягкие края прокрутки: карточки не режутся
                    // жёсткой линией панели сверху и снизу.
                    Modifier.fillMaxWidth().weight(1f).scrollEdgeFade(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (activeResearch != null) {
                        item(key = "active_research") {
                            ActiveResearchCard(
                                research = activeResearch,
                                tech = TechTree.byId(activeResearch.techId),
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

                    item(key = "divider") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(VisorColors.Hairline),
                        )
                    }

                    items(TechTree.technologies, key = { it.id }) { tech ->
                        val isCompleted = tech.id in completed
                        val isInProgress = inProgressId == tech.id
                        val techBlockReason = if (!isCompleted && !isInProgress) {
                            TechTree.researchBlockReason(tree, tech.id, techLabLevel, state.player.faction)
                        } else {
                            null
                        }
                        // [QA-08] ЗАНЯТО — только из-за чужого активного исследования:
                        // требования, лаборатория и фракция остаются «ЗАКРЫТО».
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
                        TechCard(
                            tech = tech,
                            accent = accent,
                            selectedPlanetName = selectedPlanet?.name,
                            completed = isCompleted,
                            inProgress = isInProgress,
                            techBlockReason = techBlockReason,
                            busyWithOtherResearch = busyWithOtherResearch,
                            missingResources = missingResources,
                            missingCores = missingCores,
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
    val speedupCost = speedupRules.costForMs(remaining, SpeedupKind.STANDARD)
    VisorPanelShell(accent = VisorColors.AccentHighlight) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudGlyph(icon = HudIcons.Science, size = 16.dp, tint = HudColors.Accent)
            VisorText(
                "В РАБОТЕ: ${tech?.name ?: research.techId}",
                style = VisorType.label,
                color = VisorColors.AccentHighlight,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
            VisorBadge(text = formatTechDuration(remaining), color = VisorColors.AccentHighlight)
        }
        VisorProgressBar(
            fraction = progress,
            fillColor = VisorColors.AccentHighlight,
            height = 4.dp,
        )
        val detail = buildString {
            if (tech != null) append(tech.effect.displayName)
            if (sourcePlanetName != null) {
                if (isNotEmpty()) append(" · ")
                append("ОПЛАТА: ${sourcePlanetName.uppercase(Locale.US)}")
            }
        }
        if (detail.isNotEmpty()) {
            VisorText(
                detail,
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onSpeedUp != null) {
                VisorSecondaryButton(
                    label = formatSpeedupLabel(speedupCost, compact = true),
                    accent = VisorColors.AccentPrimary,
                    enabled = voidCores >= speedupCost,
                    leading = if (speedupCost > 0L) {
                        { HudGlyph(icon = HudIcons.Core, size = 12.dp, tint = VisorColors.VoidCores) }
                    } else {
                        null
                    },
                    onClick = onSpeedUp,
                    modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                )
            }
            VisorDangerButton(
                label = "ОТМЕНИТЬ",
                onClick = onCancel,
                modifier = Modifier.weight(1f).heightIn(min = 30.dp),
            )
        }
    }
}

@Composable
private fun TechCard(
    tech: Technology,
    accent: Color,
    selectedPlanetName: String?,
    completed: Boolean,
    inProgress: Boolean,
    techBlockReason: String?,
    /** Другое исследование уже идёт, а требования этой технологии выполнены. */
    busyWithOtherResearch: Boolean = false,
    missingResources: String?,
    missingCores: Long,
    onStart: () -> Unit,
) {
    val hasPlanet = selectedPlanetName != null
    val hasResources = hasPlanet && missingResources == null && missingCores <= 0L
    val canStart = !completed && !inProgress && techBlockReason == null && hasResources

    val (badgeText, badgeColor) = when {
        completed -> "ИЗУЧЕНО" to VisorColors.AccentHighlight
        inProgress -> "В РАБОТЕ" to VisorColors.AccentPrimary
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

    VisorPanelShell(accent = cardAccent) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudGlyph(
                icon = HudIcons.Science,
                size = 15.dp,
                tint = if (completed || canStart || inProgress) HudColors.Accent else HudColors.TextSecondary,
            )
            VisorText(
                tech.name,
                style = VisorType.label,
                color = VisorColors.TextPrimary,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
            VisorBadge(text = badgeText, color = badgeColor)
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorBadge(text = tech.effect.displayName, color = VisorColors.AccentPrimary)
            VisorText(
                "ВРЕМЯ ${formatTechDuration(tech.researchTimeMs)} · ЛАБ ${tech.requiredTechLabLevel}" +
                    (tech.faction?.let { " · ${it.displayNameRu.uppercase(Locale.US)}" } ?: ""),
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
        }

        VisorText(
            sentenceCase(tech.description),
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )

        VisorStatWell(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tech.cost.metal > 0.5) HudStatTag(HudIcons.Metal, "MTL ${formatAmount(tech.cost.metal)}", textColor = HudColors.TextPrimary)
                if (tech.cost.gas > 0.5) HudStatTag(HudIcons.Fuel, "GAS ${formatAmount(tech.cost.gas)}", textColor = HudColors.TextPrimary)
                if (tech.cost.crystals > 0.5) HudStatTag(HudIcons.Crystal, "CRY ${formatAmount(tech.cost.crystals)}", textColor = HudColors.TextPrimary)
                if (tech.vcCost > 0L) HudStatTag(HudIcons.Core, "VC ${tech.vcCost}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
            }
        }
        if (tech.prerequisites.isNotEmpty()) {
            val names = tech.prerequisites.joinToString(", ") { TechTree.byId(it)?.name ?: it }
            VisorText(
                "ТРЕБУЕТ: $names",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 2,
            )
        }

        if (!completed && !inProgress) {
            val (statusText, statusColor) = when {
                selectedPlanetName == null ->
                    "НЕТ КОЛОНИИ СО СКЛАДОМ ДЛЯ ОПЛАТЫ" to VisorColors.Danger
                techBlockReason != null ->
                    techBlockReason.uppercase(Locale.US) to VisorColors.TextSecondary
                missingResources != null ->
                    "НЕ ХВАТАЕТ НА СКЛАДЕ ${selectedPlanetName.uppercase(Locale.US)}: $missingResources" to VisorColors.Danger
                missingCores > 0L ->
                    "НЕ ХВАТАЕТ $missingCores VC" to VisorColors.Danger
                else ->
                    "СПИСАНИЕ СО СКЛАДА ${selectedPlanetName.uppercase(Locale.US)}: ДОСТАТОЧНО" to VisorColors.AccentHighlight
            }
            VisorText(
                statusText,
                style = VisorType.micro,
                color = statusColor,
                maxLines = 2,
            )
            VisorPrimaryButton(
                label = when {
                    busyWithOtherResearch -> "ЗАНЯТО"
                    techBlockReason != null -> "НЕДОСТУПНО"
                    !hasResources -> "НЕ ХВАТАЕТ РЕСУРСОВ"
                    tech.vcCost > 0L -> "ИССЛЕДОВАТЬ · ${tech.vcCost} VC"
                    else -> "ИССЛЕДОВАТЬ"
                },
                accent = VisorColors.AccentPrimary,
                enabled = canStart,
                onClick = onStart,
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            )
        }
    }
}

private fun formatTechCost(cost: Resources): String {
    val parts = buildList {
        if (cost.metal > 0.5) add("${cost.metal.toInt()} MTL")
        if (cost.gas > 0.5) add("${cost.gas.toInt()} GAS")
        if (cost.crystals > 0.5) add("${cost.crystals.toInt()} CRY")
    }
    return if (parts.isEmpty()) "0" else parts.joinToString(" · ")
}

private fun formatTechStock(stock: Resources): String =
    "${stock.metal.toInt()} MTL · ${stock.gas.toInt()} GAS · ${stock.crystals.toInt()} CRY"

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
