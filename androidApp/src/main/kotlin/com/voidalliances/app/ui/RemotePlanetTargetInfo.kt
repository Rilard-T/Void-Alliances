package com.voidalliances.app.ui

import com.voidalliances.core.economy.PlanetBuildingRules
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.PlanetIntelView
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.resolvePlanetIntelView
import com.voidalliances.core.progression.CommanderProgression
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

internal data class RemoteTargetInfo(
    val ownedPlanetIds: Set<String>,
    val liveTargetPlanet: Planet,
    val isOwnTarget: Boolean,
    val isGasGiantTarget: Boolean,
    val isPulsarDebrisTarget: Boolean,
    val isColonizeTarget: Boolean,
    val owner: PlayerProfile?,
    val intelView: PlanetIntelView?,
    val isFriendlyTarget: Boolean,
    val isHostileTarget: Boolean,
    val commanderLevel: Int,
    val colonyLimit: Int,
    val ownedColoniesCount: Int,
    val colonyLimitReached: Boolean,
    val minCaptureHq: Int,
    val underProtectorate: Boolean,
)

@Composable
internal fun rememberRemoteTargetInfo(
    state: GameState,
    targetPlanet: Planet,
    now: Long,
): RemoteTargetInfo {
    // [DR-04] Одна колонка с вкладками вместо тесной двухколоночной сетки:
    // чипы колоний, кнопки MAX и правый край больше не обрезаются.
    val ownedPlanetIds = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.map { it.id }.toSet()
    }
    val liveTargetPlanet = state.planet(targetPlanet.id) ?: targetPlanet
    val isOwnTarget = liveTargetPlanet.id in ownedPlanetIds || liveTargetPlanet.ownerId == state.player.id
    val isGasGiantTarget = liveTargetPlanet.biome == Biome.GAS_GIANT || PlanetBuildingRules.isGasGiant(liveTargetPlanet)
    val isPulsarDebrisTarget = liveTargetPlanet.isPulsarDebris ||
        state.system(liveTargetPlanet.systemId)?.starClass == StarClass.PULSAR
    val isColonizeTarget = !isOwnTarget && liveTargetPlanet.ownerId == null && !isGasGiantTarget && !isPulsarDebrisTarget
    val owner = liveTargetPlanet.ownerId?.let { state.playerById(it) }
    val planetIntelEntry = state.planetIntel[liveTargetPlanet.id]
    val intelBucket = if (isOwnTarget || planetIntelEntry == null) 0L else now / 5_000L
    val intelView: PlanetIntelView? = remember(
        liveTargetPlanet,
        planetIntelEntry,
        state.player.id,
        state.alliances,
        intelBucket,
    ) {
        resolvePlanetIntelView(state, liveTargetPlanet.id, now)
    }
    val isFriendlyTarget = isOwnTarget || (intelView?.friendly == true)
    val isHostileTarget = !isFriendlyTarget && liveTargetPlanet.ownerId != null && !isGasGiantTarget && !isPulsarDebrisTarget
    val commanderLevel = remember(state.planets, state.techTree, state.contracts.standings, state.player) {
        CommanderProgression.level(state)
    }
    val colonyLimit = CommanderProgression.maxColoniesForLevel(commanderLevel)
    val ownedColoniesCount = ownedPlanetIds.size
    val colonyLimitReached = isColonizeTarget && ownedColoniesCount >= colonyLimit
    val minCaptureHq = state.balanceConfig.capture.minimumHqLevel
    // Протекторат ограничивает игрока, а не цель: пока ШТАБ игрока ниже порога,
    // PvP-атаки недоступны. NPC-планеты и свои планеты не блокируются.
    val ownHq = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.maxOfOrNull { it.hqLevel } ?: 0
    }
    val underProtectorate = owner != null && !isOwnTarget && ownHq < minCaptureHq
    return RemoteTargetInfo(
        ownedPlanetIds = ownedPlanetIds,
        liveTargetPlanet = liveTargetPlanet,
        isOwnTarget = isOwnTarget,
        isGasGiantTarget = isGasGiantTarget,
        isPulsarDebrisTarget = isPulsarDebrisTarget,
        isColonizeTarget = isColonizeTarget,
        owner = owner,
        intelView = intelView,
        isFriendlyTarget = isFriendlyTarget,
        isHostileTarget = isHostileTarget,
        commanderLevel = commanderLevel,
        colonyLimit = colonyLimit,
        ownedColoniesCount = ownedColoniesCount,
        colonyLimitReached = colonyLimitReached,
        minCaptureHq = minCaptureHq,
        underProtectorate = underProtectorate,
    )
}

@Composable
internal fun RemoteGasGiantTargetContent(
    state: GameState,
    liveTargetPlanet: Planet,
    now: Long,
    onSwitchTarget: ((Planet) -> Unit)?,
    onFocusAnomaly: ((SpaceAnomaly) -> Unit)?,
) {
    val systemPlanets = remember(state.planets, liveTargetPlanet.systemId) {
        state.planets.filter { it.systemId == liveTargetPlanet.systemId }.sortedBy { it.orbit }
    }
    val targetIndex = systemPlanets.indexOfFirst { it.id == liveTargetPlanet.id }
    val prevTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
        systemPlanets[(targetIndex - 1 + systemPlanets.size) % systemPlanets.size]
    } else null
    val nextTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
        systemPlanets[(targetIndex + 1) % systemPlanets.size]
    } else null
    val activeGasAnomaly = remember(state.anomalies, liveTargetPlanet.systemId, now) {
        state.anomalies.firstOrNull {
            it.systemId == liveTargetPlanet.systemId &&
                it.type == AnomalyType.GAS_ANOMALY &&
                it.isActiveAt(now)
        }
    }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onSwitchTarget != null && prevTarget != null) {
                VisorPressableBox(
                    onClick = { onSwitchTarget(prevTarget) },
                    accent = VisorColors.ActionBorder,
                    shape = CutCornerShape(4.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(22.dp).height(26.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        VisorText("<", style = VisorType.label, color = VisorColors.TextPrimary)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VisorText(
                    "Газовый гигант · Колонизация невозможна",
                    style = VisorType.label,
                    color = VisorColors.Gas,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                VisorText(
                    "ОРБИТА ${liveTargetPlanet.orbit}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 1,
                )
            }
            if (onSwitchTarget != null && nextTarget != null) {
                VisorPressableBox(
                    onClick = { onSwitchTarget(nextTarget) },
                    accent = VisorColors.ActionBorder,
                    shape = CutCornerShape(4.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(22.dp).height(26.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        VisorText(">", style = VisorType.label, color = VisorColors.TextPrimary)
                    }
                }
            }
        }
        VisorPanelShell(
            accent = VisorColors.Gas,
            containerAlpha = 0.86f,
            contentPadding = PaddingValues(9.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            VisorText(
                "Орбитальный ориентир · Повышенная активность газовых аномалий",
                style = VisorType.body,
                color = VisorColors.TextPrimary,
                maxLines = 3,
            )
            Spacer(Modifier.height(4.dp))
            VisorText(
                if (activeGasAnomaly != null) {
                    "В системе обнаружена активная газовая аномалия — отправьте флот на сбор GAS."
                } else {
                    "Новые аномалии периодически появляются в секторе."
                },
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 3,
            )
        }
        Spacer(Modifier.weight(1f))
        if (activeGasAnomaly != null && onFocusAnomaly != null) {
            VisorPrimaryButton(
                label = "К ГАЗОВОЙ АНОМАЛИИ",
                accent = VisorColors.Gas,
                onClick = { onFocusAnomaly(activeGasAnomaly) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            )
        }
    }
}

@Composable
internal fun RemotePulsarTargetContent(
    state: GameState,
    liveTargetPlanet: Planet,
    now: Long,
    onSwitchTarget: ((Planet) -> Unit)?,
    onFocusAnomaly: ((SpaceAnomaly) -> Unit)?,
) {
    val systemPlanets = remember(state.planets, liveTargetPlanet.systemId) {
        state.planets.filter { it.systemId == liveTargetPlanet.systemId }.sortedBy { it.orbit }
    }
    val targetIndex = systemPlanets.indexOfFirst { it.id == liveTargetPlanet.id }
    val prevTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
        systemPlanets[(targetIndex - 1 + systemPlanets.size) % systemPlanets.size]
    } else null
    val nextTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
        systemPlanets[(targetIndex + 1) % systemPlanets.size]
    } else null
    val activePulsarAnomaly = remember(state.anomalies, liveTargetPlanet.systemId, now) {
        state.anomalies.firstOrNull {
            it.systemId == liveTargetPlanet.systemId && it.isActiveAt(now)
        }
    }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onSwitchTarget != null && prevTarget != null) {
                VisorPressableBox(
                    onClick = { onSwitchTarget(prevTarget) },
                    accent = VisorColors.ActionBorder,
                    shape = CutCornerShape(4.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(22.dp).height(26.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        VisorText("<", style = VisorType.label, color = VisorColors.TextPrimary)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VisorText(
                    "Пульсарный обломок · Колонизация невозможна",
                    style = VisorType.label,
                    color = VisorColors.AccentHighlight,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                VisorText(
                    "ОРБИТА ${liveTargetPlanet.orbit} · ${liveTargetPlanet.biome.displayName.uppercase(Locale.US)}",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 1,
                )
            }
            if (onSwitchTarget != null && nextTarget != null) {
                VisorPressableBox(
                    onClick = { onSwitchTarget(nextTarget) },
                    accent = VisorColors.ActionBorder,
                    shape = CutCornerShape(4.dp),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(22.dp).height(26.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        VisorText(">", style = VisorType.label, color = VisorColors.TextPrimary)
                    }
                }
            }
        }
        VisorPanelShell(
            accent = VisorColors.AccentHighlight,
            containerAlpha = 0.86f,
            contentPadding = PaddingValues(9.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            VisorText(
                "Смертельный радиационный фон пульсара · Рейдовая зона с повышенной активностью аномалий",
                style = VisorType.body,
                color = VisorColors.TextPrimary,
                maxLines = 3,
            )
            Spacer(Modifier.height(4.dp))
            VisorText(
                if (activePulsarAnomaly != null) {
                    "В секторе активна аномалия «${activePulsarAnomaly.type.displayName}» — можно сразу отправить рейд."
                } else {
                    "Новые аномалии периодически появляются в секторе."
                },
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 3,
            )
        }
        Spacer(Modifier.weight(1f))
        if (activePulsarAnomaly != null && onFocusAnomaly != null) {
            VisorPrimaryButton(
                label = "К АНОМАЛИИ СЕКТОРА",
                accent = VisorColors.AccentHighlight,
                onClick = { onFocusAnomaly(activePulsarAnomaly) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            )
        }
    }
}

@Composable
internal fun RemoteTargetHeader(
    state: GameState,
    liveTargetPlanet: Planet,
    isOwnTarget: Boolean,
    isGasGiantTarget: Boolean,
    owner: PlayerProfile?,
    underProtectorate: Boolean,
    systemPlanets: List<Planet>,
    onSwitchTarget: ((Planet) -> Unit)?,
) {
    // [V65d-1] Компактная шапка цели: стрелки < / > текущей системы и 2 строки метаданных.
    val targetIndex = systemPlanets.indexOfFirst { it.id == liveTargetPlanet.id }
    val prevTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
        systemPlanets[(targetIndex - 1 + systemPlanets.size) % systemPlanets.size]
    } else null
    val nextTarget = if (systemPlanets.size > 1 && targetIndex >= 0) {
        systemPlanets[(targetIndex + 1) % systemPlanets.size]
    } else null
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onSwitchTarget != null && prevTarget != null) {
            VisorPressableBox(
                onClick = { onSwitchTarget(prevTarget) },
                accent = VisorColors.ActionBorder,
                shape = CutCornerShape(4.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.width(22.dp).height(26.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VisorText("<", style = VisorType.label, color = VisorColors.TextPrimary)
                }
            }
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            VisorText(
                "${liveTargetPlanet.biome.displayName.uppercase(Locale.US)} · ОРБИТА ${liveTargetPlanet.orbit} · " +
                    (if (isGasGiantTarget) "ОРБИТАЛЬНАЯ ПЛАТФОРМА"
                    else "ШТАБ УР. ${liveTargetPlanet.hqLevel}"),
                style = VisorType.micro,
                color = VisorColors.TextDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.factionEmblem(owner?.faction ?: state.player.faction),
                    tint = if (owner == null) VisorColors.TextDim else VisorColors.RivalAccent,
                    size = 12.dp,
                )
                VisorText(
                    "Владелец: ${if (isOwnTarget) state.player.nickname else localizedCommanderName(owner?.nickname ?: "нейтрал")}",
                    style = VisorType.micro,
                    color = if (owner == null || isOwnTarget) VisorColors.TextSecondary else VisorColors.RivalAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (underProtectorate) {
                    VisorBadge(text = "ЩИТ НОВИЧКА", color = VisorColors.VesperaSecondary)
                }
            }
        }
        if (onSwitchTarget != null && nextTarget != null) {
            VisorPressableBox(
                onClick = { onSwitchTarget(nextTarget) },
                accent = VisorColors.ActionBorder,
                shape = CutCornerShape(4.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.width(22.dp).height(26.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VisorText(">", style = VisorType.label, color = VisorColors.TextPrimary)
                }
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.65f), RoundedCornerShape(drawerCardRadius()))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(drawerCardRadius()))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        PlanetRatingBlock(
            planet = liveTargetPlanet,
            faction = state.player.faction,
            config = state.balanceConfig,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
