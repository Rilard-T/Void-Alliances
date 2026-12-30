package com.voidalliances.app.ui

import com.voidalliances.core.model.AiSkirmishKind
import com.voidalliances.core.model.AllianceRules
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.hypot
import androidx.compose.ui.unit.Density
import com.voidalliances.app.ui.hud.HudTunerConfig

internal class GalaxyMapDerivedData(
    val bounds: DoubleArray,
    val systemsById: Map<String, StarSystem>,
    val planetsBySystem: Map<String, List<Planet>>,
    val anomaliesBySystem: Map<String, List<SpaceAnomaly>>,
    val ownSystemIds: Set<String>,
    val starVisuals: Map<String, GalaxyStarVisual>,
    val allianceTagBySystem: Map<String, String>,
    val allianceColorBySystem: Map<String, Color>,
    val allianceZones: List<GalaxyAllianceZone>,
    val homeSystemId: String?,
    val homeTargets: List<String>,
    val allianceCoveredSystemIds: Set<String>,
    val systemColors: Map<String, Color>,
    val systemTelemetryById: Map<String, GalaxySystemTelemetry>,
    val atmosphereCache: GalaxyAtmosphereCache,
    val systemIndexById: Map<String, Int>,
    val hyperlanesIndexed: List<Pair<Int, Int>>,
    val labelOrderIndices: IntArray,
    val aiSkirmishDashStroke: Stroke,
    val aiSkirmishRoutes: List<GalaxyAiSkirmishRoute>,
)

@Composable
internal fun rememberGalaxyMapDerivedData(
    state: GameState,
    accent: Color,
    selectedSystemId: String?,
    bookmarks: List<String>,
    now: Long,
    density: Density,
    tuner: HudTunerConfig,
): GalaxyMapDerivedData {
    val bounds = remember(state.systems) {
        val valid = state.systems.filter { it.x.isFinite() && it.y.isFinite() }
        if (valid.isEmpty()) {
            doubleArrayOf(-30.0, 30.0, -30.0, 30.0)
        } else {
            val rawMinX = valid.minOf { it.x }
            val rawMaxX = valid.maxOf { it.x }
            val rawMinY = valid.minOf { it.y }
            val rawMaxY = valid.maxOf { it.y }
            val cx = (rawMinX + rawMaxX) * 0.5
            val cy = (rawMinY + rawMaxY) * 0.5
            val halfSpanX = ((rawMaxX - rawMinX) * 0.5).coerceAtLeast(10.0)
            val halfSpanY = ((rawMaxY - rawMinY) * 0.5).coerceAtLeast(10.0)
            if (!cx.isFinite() || !cy.isFinite() || !halfSpanX.isFinite() || !halfSpanY.isFinite()) {
                doubleArrayOf(-30.0, 30.0, -30.0, 30.0)
            } else {
                doubleArrayOf(cx - halfSpanX, cx + halfSpanX, cy - halfSpanY, cy + halfSpanY)
            }
        }
    }

    // Индексы по системам: один проход вместо фильтров на каждую звезду.
    val systemsById = remember(state.systems) { state.systems.associateBy { it.id } }
    val planetsBySystem = remember(state.planets) { state.planets.groupBy { it.systemId } }
    val anomaliesBySystem = remember(state.anomalies) { state.anomalies.groupBy { it.systemId } }
    val raidsBySystem = remember(state.activeRaids) { state.activeRaids.groupBy { it.targetSystemId } }
    val ownSystemIds = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.map { it.systemId }.toSet()
    }
    val starVisuals = remember(state.systems) {
        state.systems.associate { it.id to GalaxyStarVisuals.forClass(it.starClass) }
    }
    val allianceTagBySystem = remember(state.alliances, state.planets) {
        val memberTag = HashMap<String, String>()
        state.alliances.forEach { alliance ->
            val tag = alliance.tag.ifBlank { alliance.name }
            alliance.members.forEach { member ->
                if (member.playerId.isNotBlank() && !AllianceRules.isPirateId(member.playerId)) {
                    memberTag[member.playerId] = tag
                }
            }
        }
        val result = HashMap<String, String>()
        state.planets.forEach { planet ->
            val owner = planet.ownerId ?: return@forEach
            val tag = memberTag[owner] ?: return@forEach
            if (result[planet.systemId] == null) result[planet.systemId] = tag
        }
        result
    }
    val allianceSlotBySystem = remember(state.alliances, state.planets, state.player.id) {
        val memberSlot = HashMap<String, Int>()
        state.alliances.forEach { alliance ->
            val isPlayerAlliance = alliance.members.any { it.playerId == state.player.id }
            if (isPlayerAlliance) return@forEach
            val slot = GalaxyAlliancePalette.paletteSlot(alliance)
            alliance.members.forEach { member ->
                if (member.playerId.isNotBlank() && !AllianceRules.isPirateId(member.playerId)) {
                    memberSlot[member.playerId] = slot
                }
            }
        }
        val result = HashMap<String, Int>()
        state.planets.forEach { planet ->
            val owner = planet.ownerId ?: return@forEach
            val slot = memberSlot[owner] ?: return@forEach
            if (result[planet.systemId] == null) result[planet.systemId] = slot
        }
        result
    }
    val allianceColorBySystem = remember(allianceSlotBySystem, state.alliances, state.planets, state.player.id, accent) {
        val result = HashMap<String, Color>()
        allianceSlotBySystem.forEach { (sysId, slot) ->
            result[sysId] = GalaxyAlliancePalette.colorForSlot(slot)
        }
        val playerAllianceIds = state.alliances
            .firstOrNull { a -> a.members.any { it.playerId == state.player.id } }
            ?.members?.map { it.playerId }?.toSet().orEmpty()
        state.planets.forEach { planet ->
            val owner = planet.ownerId ?: return@forEach
            if (owner in playerAllianceIds && planet.systemId !in result) {
                result[planet.systemId] = if (owner == state.player.id) accent else VisorColors.VesperaAccent
            }
        }
        result
    }
    val allianceZones = remember(state.alliances, state.planets, state.systems, state.player.id, accent) {
        val byId = state.systems.associateBy { it.id }
        val indexById = state.systems.withIndex().associate { it.value.id to it.index }
        state.alliances.mapNotNull { alliance ->
            val memberIds = alliance.members
                .map { it.playerId }
                .filter { it.isNotBlank() && !AllianceRules.isPirateId(it) }
                .toSet()
            val owned = state.planets
                .filter { it.ownerId != null && it.ownerId in memberIds }
                .mapNotNull { byId[it.systemId] }
                .distinctBy { it.id }
            if (owned.isEmpty()) return@mapNotNull null
            val gx = owned.map { it.x }.average()
            val gy = owned.map { it.y }.average()
            val radius = owned.maxOf { hypot(it.x - gx, it.y - gy) }.coerceAtLeast(5.0)
            val isOwn = state.player.id in memberIds
            val slot = GalaxyAlliancePalette.paletteSlot(alliance)
            GalaxyAllianceZone(
                tag = alliance.tag.ifBlank { alliance.name },
                gx = gx,
                gy = gy,
                radius = radius * 1.38,
                own = isOwn,
                color = GalaxyAlliancePalette.colorForAlliance(alliance, isOwn, accent),
                paletteSlot = slot,
                systemIndices = owned.mapNotNull { indexById[it.id] }.toIntArray(),
            )
        }
    }

    val homeSystemId = remember(state.planets, state.systems) {
        state.homeSystemIdOf(state.player.id)
            ?: state.planets.firstOrNull { it.ownerId == state.player.id }?.systemId
            ?: state.systems.firstOrNull()?.id
    }
    val homeTargets = remember(homeSystemId, ownSystemIds) {
        (listOfNotNull(homeSystemId) + ownSystemIds).distinct()
    }

    // Порядок подписей: важные системы (выбранная, SOL, чокпоинты, свои, закладки) ставятся первыми.
    val labelOrder = remember(state.systems, ownSystemIds, homeSystemId, selectedSystemId, bookmarks) {
        state.systems.sortedWith(
            compareBy<StarSystem> {
                when {
                    it.id == selectedSystemId -> 0
                    it.id == homeSystemId -> 1
                    it.checkpoint != HyperCheckpoint.NONE -> 2
                    it.id in ownSystemIds -> 3
                    it.id in bookmarks -> 4
                    else -> 5
                }
            }.thenBy { it.id },
        )
    }

    // Гиперсеть: используем канонические `state.hyperlanes` из ядра (`V66a-1`),
    // а при их отсутствии (демо 300 систем / старый сейв) строим детерминированный граф.
    val hyperlanes = remember(state.systems, state.hyperlanes, systemsById) {
        if (state.hyperlanes.isNotEmpty()) {
            state.hyperlanes.mapNotNull { lane ->
                val a = systemsById[lane.fromSystemId] ?: return@mapNotNull null
                val b = systemsById[lane.toSystemId] ?: return@mapNotNull null
                a to b
            }
        } else {
            val sys = state.systems
            if (sys.size < 2) {
                emptyList<Pair<StarSystem, StarSystem>>()
            } else {
                val edges = LinkedHashSet<Pair<Int, Int>>()
                val visited = BooleanArray(sys.size)
                visited[0] = true
                repeat(sys.size - 1) {
                    var bestU = -1
                    var bestV = -1
                    var bestD = Double.MAX_VALUE
                    for (u in sys.indices) {
                        if (!visited[u]) continue
                        for (v in sys.indices) {
                            if (visited[v]) continue
                            val dx = sys[u].x - sys[v].x
                            val dy = sys[u].y - sys[v].y
                            val d = dx * dx + dy * dy
                            if (d < bestD || (d == bestD && (bestV < 0 || sys[v].id < sys[bestV].id))) {
                                bestD = d
                                bestU = u
                                bestV = v
                            }
                        }
                    }
                    if (bestU >= 0 && bestV >= 0) {
                        visited[bestV] = true
                        edges += if (bestU < bestV) bestU to bestV else bestV to bestU
                    }
                }
                val extraNeighbors = if (sys.size > GalaxyZoomLodResolver.DENSE_SYSTEM_THRESHOLD) 1 else 2
                for (u in sys.indices) {
                    val nearest = sys.indices
                        .filter { it != u }
                        .sortedWith(
                            compareBy<Int> {
                                val dx = sys[u].x - sys[it].x
                                val dy = sys[u].y - sys[it].y
                                dx * dx + dy * dy
                            }.thenBy { sys[it].id },
                        )
                        .take(extraNeighbors)
                    nearest.forEach { v ->
                        edges += if (u < v) u to v else v to u
                    }
                }
                edges.map { (u, v) -> sys[u] to sys[v] }
            }
        }
    }

    val alliedMemberIds = remember(state.alliances, state.player.id) {
        state.alliances
            .firstOrNull { alliance -> alliance.members.any { it.playerId == state.player.id } }
            ?.members
            ?.map { it.playerId }
            ?.filter { it != state.player.id }
            ?.toSet()
            .orEmpty()
    }
    val allianceCoveredSystemIds = remember(state.alliances, state.planets) {
        val memberIds = state.alliances.flatMap { it.members }.map { it.playerId }.toSet()
        state.planets
            .filter { it.ownerId != null && it.ownerId in memberIds }
            .map { it.systemId }
            .toSet()
    }
    val systemColors = remember(state.systems, planetsBySystem, state.player, alliedMemberIds, allianceColorBySystem, accent) {
        state.systems.associate { s ->
            val sysPlanets = planetsBySystem[s.id].orEmpty()
            val color = when {
                sysPlanets.any { it.ownerId == state.player.id } -> accent
                sysPlanets.any { it.ownerId != null && it.ownerId in alliedMemberIds } -> VisorColors.VesperaAccent
                allianceColorBySystem[s.id] != null -> allianceColorBySystem.getValue(s.id)
                isPirateControlledSystem(s, sysPlanets) -> VisorColors.PirateRaid
                sysPlanets.any { isRealFactionPlanet(it) } -> VisorColors.RivalAccent
                else -> VisorColors.TextDim
            }
            s.id to color
        }
    }

    // [V64e/V65a/V66b-1] Предвычисленная радиальная мини-телеметрия и подписи по системам (0 аллокаций в кадре).
    val systemTelemetryById = remember(
        state.systems,
        planetsBySystem,
        anomaliesBySystem,
        raidsBySystem,
        allianceTagBySystem,
        allianceSlotBySystem,
        alliedMemberIds,
        starVisuals,
        state.flagshipLoads,
        state.player.id,
        now,
    ) {
        state.systems.associate { s ->
            val sysPlanets = planetsBySystem[s.id].orEmpty()
            var ownCount = 0
            var rivalCount = 0
            var stationedCombat = 0
            var hasCarrier = false
            var isAlly = false
            sysPlanets.forEach { planet ->
                when {
                    planet.ownerId == state.player.id -> {
                        ownCount++
                        planet.stationedFleet.forEach { (ship, count) ->
                            if (count > 0 && ship.hull != ShipClass.CARGO) {
                                stationedCombat += count
                                if (ship.hull == ShipClass.CARRIER) hasCarrier = true
                            }
                        }
                    }
                    else -> {
                        if (planet.ownerId != null && planet.ownerId in alliedMemberIds) {
                            isAlly = true
                        }
                        if (isRealFactionPlanet(planet) && !AllianceRules.isPirateId(planet.ownerId)) {
                            rivalCount++
                        }
                    }
                }
            }
            val activeAnomalies = anomaliesBySystem[s.id].orEmpty().count { it.isActiveAt(now) }
            val incomingRaid = raidsBySystem[s.id].orEmpty().any { it.arrivesAt > now }
            val isPirate = ownCount == 0 && !isAlly && rivalCount == 0 && isPirateControlledSystem(s, sysPlanets)
            val aiSlot = allianceSlotBySystem[s.id] ?: -1
            val upperName = s.name.uppercase(Locale.US)
            val tag = allianceTagBySystem[s.id]?.takeIf { it.isNotBlank() }?.let { "@${it.uppercase(Locale.US)}" }
            val cpShort = when (s.checkpoint) {
                HyperCheckpoint.WARP_RELAY -> "РЕЛЕ"
                HyperCheckpoint.PIRATE_CITADEL -> "ЦИТАДЕЛЬ"
                HyperCheckpoint.NONE -> null
            }
            val starShort = (starVisuals[s.id] ?: GalaxyStarVisuals.forClass(s.starClass)).shortBadge
            val subMid = buildString {
                if (tag != null) append(tag)
                if (cpShort != null) {
                    if (isNotEmpty()) append(" · ")
                    append(cpShort)
                } else if (isPirate && isEmpty()) {
                    append("ПИРАТЫ")
                }
            }.trimEnd(' ', '·')
            val subNear = buildString {
                if (s.gridCode.isNotBlank()) {
                    append(s.gridCode)
                    append(" · ")
                }
                append(starShort)
                append(" · ")
                append(sysPlanets.size)
                append(" пл")
                if (cpShort != null) {
                    append(" · ")
                    append(cpShort)
                } else if (tag != null) {
                    append(" · ")
                    append(tag)
                } else if (isPirate) {
                    append(" · ПИРАТЫ")
                }
                if (activeAnomalies > 0) {
                    append(" · ")
                    append(activeAnomalies)
                    append(" анм")
                }
            }.trimEnd(' ', '·')
            s.id to GalaxySystemTelemetry(
                totalPlanets = sysPlanets.size,
                ownPlanets = ownCount,
                rivalPlanets = rivalCount,
                stationedCombatShips = stationedCombat,
                hasCarrier = hasCarrier,
                activeAnomalies = activeAnomalies,
                hasIncomingRaid = incomingRaid,
                hasRealFaction = (ownCount > 0 || rivalCount > 0) && !isPirate,
                isAlly = ownCount == 0 && isAlly,
                isPirate = isPirate,
                aiAllianceSlot = aiSlot,
                checkpoint = s.checkpoint,
                isOuterStar = upperName in GALAXY_OUTER_STARS,
                upperName = upperName,
                subLabelMid = subMid,
                subLabelNear = subNear,
            )
        }
    }

    // [V65a] Предвычисленный кэш атмосферы, органических мембран и буферов экранных проекций (0 аллокаций в кадре).
    val atmosphereCache = rememberGalaxyAtmosphereCache(
        accent = accent,
        labelScale = tuner.galaxyLabelScale,
    )
    val systemIndexById = remember(state.systems) {
        val map = HashMap<String, Int>(state.systems.size * 2)
        state.systems.forEachIndexed { idx, sys -> map[sys.id] = idx }
        map
    }
    val hyperlanesIndexed = remember(hyperlanes, systemIndexById) {
        hyperlanes.mapNotNull { (fromSys, toSys) ->
            val u = systemIndexById[fromSys.id] ?: return@mapNotNull null
            val v = systemIndexById[toSys.id] ?: return@mapNotNull null
            u to v
        }
    }
    val labelOrderIndices = remember(labelOrder, systemIndexById) {
        IntArray(labelOrder.size) { idx -> systemIndexById[labelOrder[idx].id] ?: -1 }
    }

    // [V69b] Активные стычки ИИ-альянсов и переиспользуемый пунктир (0 аллокаций в Canvas).
    val aiSkirmishDashStroke = remember(density) {
        Stroke(
            width = with(density) { 1.35.dp.toPx() },
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(
                    with(density) { 5.dp.toPx() },
                    with(density) { 4.dp.toPx() },
                ),
                0f,
            ),
        )
    }
    val aiSkirmishRoutes = remember(state.aiSkirmishes, state.alliances, systemIndexById) {
        if (state.aiSkirmishes.isEmpty()) {
            emptyList()
        } else {
            val alliancesById = state.alliances.associateBy { it.id }
            state.aiSkirmishes.mapNotNull { skirmish ->
                val fromIdx = systemIndexById[skirmish.fromSystemId] ?: return@mapNotNull null
                val toIdx = systemIndexById[skirmish.toSystemId] ?: return@mapNotNull null
                if (fromIdx == toIdx) return@mapNotNull null
                val alliance = alliancesById[skirmish.attackerAllianceId]
                val leaderFaction = alliance?.member(skirmish.attackerLeaderId)?.faction
                    ?: alliance?.member(alliance.leaderId)?.faction
                val color = when {
                    skirmish.kind == AiSkirmishKind.PIRATE_RAID -> VisorColors.PirateRaid
                    leaderFaction == Faction.AEGIS -> GalaxyAlliancePalette.AEGIS_ACCORD
                    leaderFaction == Faction.VESPERA -> GalaxyAlliancePalette.VESPERA_COMPACT
                    leaderFaction == Faction.XYLAR -> GalaxyAlliancePalette.XYLAR_VANGUARD
                    alliance != null -> GalaxyAlliancePalette.colorForSlot(GalaxyAlliancePalette.paletteSlot(alliance))
                    else -> GalaxyAlliancePalette.FALLBACK_RIVAL
                }
                val tag = when (skirmish.kind) {
                    AiSkirmishKind.RELAY_CONTEST -> "РЕЛЕ"
                    AiSkirmishKind.PIRATE_RAID -> "РЕЙД"
                    AiSkirmishKind.BORDER_RAID -> "СТЫЧКА"
                }
                GalaxyAiSkirmishRoute(
                    fromIdx = fromIdx,
                    toIdx = toIdx,
                    color = color,
                    departedAtMs = skirmish.departedAtMs,
                    resolvesAtMs = skirmish.resolvesAtMs,
                    tag = tag,
                )
            }
        }
    }
    return GalaxyMapDerivedData(
        bounds = bounds,
        systemsById = systemsById,
        planetsBySystem = planetsBySystem,
        anomaliesBySystem = anomaliesBySystem,
        ownSystemIds = ownSystemIds,
        starVisuals = starVisuals,
        allianceTagBySystem = allianceTagBySystem,
        allianceColorBySystem = allianceColorBySystem,
        allianceZones = allianceZones,
        homeSystemId = homeSystemId,
        homeTargets = homeTargets,
        allianceCoveredSystemIds = allianceCoveredSystemIds,
        systemColors = systemColors,
        systemTelemetryById = systemTelemetryById,
        atmosphereCache = atmosphereCache,
        systemIndexById = systemIndexById,
        hyperlanesIndexed = hyperlanesIndexed,
        labelOrderIndices = labelOrderIndices,
        aiSkirmishDashStroke = aiSkirmishDashStroke,
        aiSkirmishRoutes = aiSkirmishRoutes,
    )
}