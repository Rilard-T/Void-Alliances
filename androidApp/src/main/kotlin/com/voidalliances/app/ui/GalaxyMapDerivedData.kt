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

    // [V69e] Локальные связные кластеры альянсов (по гиперлиниям <= 42f) без глобальных пузырей.
    val allianceZones = remember(state.alliances, state.planets, state.systems, hyperlanes, state.player.id, accent) {
        buildLocalAllianceZones(
            state = state,
            hyperlanes = hyperlanes,
            accent = accent,
        )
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

    // [V64e/V65a/V66b-1/V70d] Предвычисленная радиальная мини-телеметрия и подписи по системам:
    // монотонный ключ активных аномалий/налётов исключает посекундную пересборку всей карты.
    val telemetryActivityKey = run {
        var acc = 17
        for (i in state.anomalies.indices) {
            val a = state.anomalies[i]
            if (a.isActiveAt(now)) acc = acc * 31 + a.id.hashCode()
        }
        for (i in state.activeRaids.indices) {
            val r = state.activeRaids[i]
            if (r.arrivesAt > now) acc = acc * 31 + r.id.hashCode()
        }
        acc
    }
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
        telemetryActivityKey,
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

/**
 * [V69e] Разбивает владения каждого альянса на локальные связные компоненты по гиперлиниям
 * (длина ребра <= [GALAXY_ALLIANCE_CLUSTER_MAX_EDGE_DIST]) и предвычисляет геометрию каждого
 * кластера (ореол / капсула / сглаженный контур / коридоры) с запретом накрывать чужие системы и SOL.
 */
private fun buildLocalAllianceZones(
    state: GameState,
    hyperlanes: List<Pair<StarSystem, StarSystem>>,
    accent: Color,
): List<GalaxyAllianceZone> {
    if (state.alliances.isEmpty() || state.systems.isEmpty()) return emptyList()
    val byId = state.systems.associateBy { it.id }
    val indexById = HashMap<String, Int>(state.systems.size * 2)
    state.systems.forEachIndexed { idx, sys -> indexById[sys.id] = idx }

    // Локальная смежность по гиперлиниям с порогом дистанции <= 42f.
    val localNeighbors = HashMap<String, MutableList<String>>(state.systems.size * 2)
    for (i in hyperlanes.indices) {
        val (a, b) = hyperlanes[i]
        if (a.id == b.id) continue
        if (hypot(a.x - b.x, a.y - b.y) <= GALAXY_ALLIANCE_CLUSTER_MAX_EDGE_DIST) {
            localNeighbors.getOrPut(a.id) { ArrayList(4) }.add(b.id)
            localNeighbors.getOrPut(b.id) { ArrayList(4) }.add(a.id)
        }
    }

    val emptyInt = IntArray(0)
    val emptyFloat = FloatArray(0)

    return state.alliances.mapNotNull { alliance ->
        val memberIds = alliance.members
            .map { it.playerId }
            .filter { it.isNotBlank() && !AllianceRules.isPirateId(it) }
            .toSet()
        val owned = state.planets
            .filter { it.ownerId != null && it.ownerId in memberIds }
            .mapNotNull { byId[it.systemId] }
            .distinctBy { it.id }
        if (owned.isEmpty()) return@mapNotNull null

        val ownedIds = owned.map { it.id }.toSet()
        val leaderHomeId = state.homeSystemIdOf(alliance.leaderId)
        val capitalSystemIds = state.planets
            .filter {
                it.ownerId != null && it.ownerId in memberIds &&
                    (it.capitalFaction != null || it.systemId == leaderHomeId)
            }
            .map { it.systemId }
            .toSet()

        // Связные компоненты (BFS) по локальным гиперлиниям внутри владений альянса.
        val visited = HashSet<String>(owned.size * 2)
        val components = ArrayList<List<StarSystem>>(4)
        for (start in owned) {
            if (!visited.add(start.id)) continue
            val queue = ArrayDeque<StarSystem>()
            val comp = ArrayList<StarSystem>(4)
            queue.addLast(start)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                comp.add(cur)
                val nbrs = localNeighbors[cur.id] ?: continue
                for (nId in nbrs) {
                    if (nId in ownedIds && visited.add(nId)) {
                        byId[nId]?.let { queue.addLast(it) }
                    }
                }
            }
            components.add(comp)
        }

        val clusters = components.map { comp ->
            val compIds = comp.map { it.id }.toSet()
            val compIndices = comp.mapNotNull { indexById[it.id] }.toIntArray()
            val cx = comp.map { it.x }.average()
            val cy = comp.map { it.y }.average()
            val rad = comp.maxOf { hypot(it.x - cx, it.y - cy) }.coerceAtLeast(3.5)
            val hasCapital = comp.any { it.id in capitalSystemIds }

            // Внутренние неориентированные гиперлинии кластера.
            val edgeFrom = ArrayList<Int>(comp.size)
            val edgeTo = ArrayList<Int>(comp.size)
            val seenEdges = HashSet<Long>(comp.size * 2)
            for (sys in comp) {
                val uIdx = indexById[sys.id] ?: continue
                val nbrs = localNeighbors[sys.id] ?: continue
                for (nId in nbrs) {
                    if (nId !in compIds) continue
                    val vIdx = indexById[nId] ?: continue
                    val lo = minOf(uIdx, vIdx)
                    val hi = maxOf(uIdx, vIdx)
                    val key = (lo.toLong() shl 32) or (hi.toLong() and 0xFFFF_FFFFL)
                    if (seenEdges.add(key)) {
                        edgeFrom.add(lo)
                        edgeTo.add(hi)
                    }
                }
            }
            val edgeFromArr = if (edgeFrom.isEmpty()) emptyInt else edgeFrom.toIntArray()
            val edgeToArr = if (edgeTo.isEmpty()) emptyInt else edgeTo.toIntArray()

            when {
                comp.size == 1 -> GalaxyAllianceCluster(
                    kind = GalaxyAllianceClusterKind.HALO,
                    systemIndices = compIndices,
                    edgeFromIndices = emptyInt,
                    edgeToIndices = emptyInt,
                    contourGx = emptyFloat,
                    contourGy = emptyFloat,
                    gx = cx,
                    gy = cy,
                    radius = rad,
                    hasCapital = hasCapital,
                )
                comp.size == 2 -> {
                    val u = compIndices[0]
                    val v = compIndices[1]
                    GalaxyAllianceCluster(
                        kind = GalaxyAllianceClusterKind.CAPSULE,
                        systemIndices = compIndices,
                        edgeFromIndices = if (edgeFromArr.isNotEmpty()) edgeFromArr else intArrayOf(u),
                        edgeToIndices = if (edgeToArr.isNotEmpty()) edgeToArr else intArrayOf(v),
                        contourGx = emptyFloat,
                        contourGy = emptyFloat,
                        gx = cx,
                        gy = cy,
                        radius = rad,
                        hasCapital = hasCapital,
                    )
                }
                else -> {
                    val hull = computeConvexHull2D(comp)
                    val intrudesForeign = hull.size < 3 || state.systems.any { other ->
                        other.id !in compIds && isPointInOrNearConvexHull(
                            px = other.x,
                            py = other.y,
                            hull = hull,
                            pad = GALAXY_ALLIANCE_CONTOUR_PAD,
                        )
                    }
                    if (intrudesForeign) {
                        GalaxyAllianceCluster(
                            kind = GalaxyAllianceClusterKind.CORRIDORS,
                            systemIndices = compIndices,
                            edgeFromIndices = edgeFromArr,
                            edgeToIndices = edgeToArr,
                            contourGx = emptyFloat,
                            contourGy = emptyFloat,
                            gx = cx,
                            gy = cy,
                            radius = rad,
                            hasCapital = hasCapital,
                        )
                    } else {
                        val (contourX, contourY) = buildRoundedHullContour(hull, GALAXY_ALLIANCE_CONTOUR_PAD)
                        GalaxyAllianceCluster(
                            kind = GalaxyAllianceClusterKind.CONTOUR,
                            systemIndices = compIndices,
                            edgeFromIndices = emptyInt,
                            edgeToIndices = emptyInt,
                            contourGx = contourX,
                            contourGy = contourY,
                            gx = cx,
                            gy = cy,
                            radius = rad + GALAXY_ALLIANCE_CONTOUR_PAD,
                            hasCapital = hasCapital,
                        )
                    }
                }
            }
        }.sortedWith(
            compareByDescending<GalaxyAllianceCluster> { it.hasCapital }
                .thenByDescending { it.systemIndices.size }
                .thenBy { it.systemIndices.minOrNull() ?: Int.MAX_VALUE },
        )

        val primary = clusters.first()
        val isOwn = state.player.id in memberIds
        val slot = GalaxyAlliancePalette.paletteSlot(alliance)
        GalaxyAllianceZone(
            tag = alliance.tag.ifBlank { alliance.name },
            gx = primary.gx,
            gy = primary.gy,
            radius = primary.radius,
            own = isOwn,
            color = GalaxyAlliancePalette.colorForAlliance(alliance, isOwn, accent),
            paletteSlot = slot,
            systemIndices = owned.mapNotNull { indexById[it.id] }.toIntArray(),
            clusters = clusters,
        )
    }
}

/** [V69e] Выпуклая оболочка в порядке против часовой стрелки (Andrew's monotone chain, детерминированно). */
private fun computeConvexHull2D(points: List<StarSystem>): List<StarSystem> {
    if (points.size <= 2) return points
    val sorted = points.sortedWith(compareBy<StarSystem> { it.x }.thenBy { it.y }.thenBy { it.id })
    fun cross(o: StarSystem, a: StarSystem, b: StarSystem): Double =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

    val lower = ArrayList<StarSystem>(sorted.size)
    for (p in sorted) {
        while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 1e-6) {
            lower.removeAt(lower.size - 1)
        }
        lower.add(p)
    }
    val upper = ArrayList<StarSystem>(sorted.size)
    for (i in sorted.indices.reversed()) {
        val p = sorted[i]
        while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 1e-6) {
            upper.removeAt(upper.size - 1)
        }
        upper.add(p)
    }
    lower.removeAt(lower.size - 1)
    upper.removeAt(upper.size - 1)
    lower.addAll(upper)
    return lower
}

/** [V69e] Проверяет, попадает ли точка (px, py) внутрь CCW-оболочки [hull] или ближе [pad] к её границе. */
private fun isPointInOrNearConvexHull(
    px: Double,
    py: Double,
    hull: List<StarSystem>,
    pad: Double,
): Boolean {
    val n = hull.size
    if (n < 3) return false
    var inside = true
    val padSq = pad * pad
    for (i in 0 until n) {
        val a = hull[i]
        val b = hull[(i + 1) % n]
        val cross = (b.x - a.x) * (py - a.y) - (b.y - a.y) * (px - a.x)
        if (cross < -1e-6) inside = false
        if (pointToSegmentDistSq(px, py, a.x, a.y, b.x, b.y) <= padSq) return true
    }
    return inside
}

private fun pointToSegmentDistSq(
    px: Double,
    py: Double,
    ax: Double,
    ay: Double,
    bx: Double,
    by: Double,
): Double {
    val abx = bx - ax
    val aby = by - ay
    val lenSq = abx * abx + aby * aby
    if (lenSq <= 1e-9) {
        val dx = px - ax
        val dy = py - ay
        return dx * dx + dy * dy
    }
    val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0.0, 1.0)
    val projX = ax + t * abx
    val projY = ay + t * aby
    val dx = px - projX
    val dy = py - projY
    return dx * dx + dy * dy
}

/**
 * [V69e] Строит компактный скруглённый внешний контур вокруг CCW-оболочки [hull]
 * с равномерным отступом [pad] (3 точки на каждую вершину: prevNormal, биссектриса, nextNormal).
 */
private fun buildRoundedHullContour(
    hull: List<StarSystem>,
    pad: Double,
): Pair<FloatArray, FloatArray> {
    val n = hull.size
    val outX = FloatArray(n * 3)
    val outY = FloatArray(n * 3)
    for (i in 0 until n) {
        val prev = hull[(i - 1 + n) % n]
        val curr = hull[i]
        val next = hull[(i + 1) % n]

        // Для CCW-оболочки правая нормаль (dy, -dx) направлена строго наружу.
        val e1x = curr.x - prev.x
        val e1y = curr.y - prev.y
        val l1 = hypot(e1x, e1y).coerceAtLeast(1e-6)
        val n1x = e1y / l1
        val n1y = -e1x / l1

        val e2x = next.x - curr.x
        val e2y = next.y - curr.y
        val l2 = hypot(e2x, e2y).coerceAtLeast(1e-6)
        val n2x = e2y / l2
        val n2y = -e2x / l2

        var bx = n1x + n2x
        var by = n1y + n2y
        val bl = hypot(bx, by)
        if (bl > 1e-6) {
            bx /= bl
            by /= bl
        } else {
            bx = n1x
            by = n1y
        }

        val base = i * 3
        outX[base] = (curr.x + n1x * pad).toFloat()
        outY[base] = (curr.y + n1y * pad).toFloat()
        outX[base + 1] = (curr.x + bx * pad).toFloat()
        outY[base + 1] = (curr.y + by * pad).toFloat()
        outX[base + 2] = (curr.x + n2x * pad).toFloat()
        outY[base + 2] = (curr.y + n2y * pad).toFloat()
    }
    return outX to outY
}