package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.R
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.server.GameStateSeed
import java.util.Locale

// ==========================================================================
// [V66b-1] Панель поиска по Галактике с быстрыми фильтр-чипами:
//   ВСЕ · МОИ · АЛЬЯНСЫ · ПИРАТЫ · УЗЛЫ · ГАЗ
// Компактная вёрстка Visor HUD под `sensorLandscape 800×360` (`1.0×` и `1.3×`).
// ==========================================================================

/** Вкладка компактной панели навигации карты Галактики. */
internal enum class GalaxyNavTab { SEARCH, BOOKMARKS, COLONIES }

/** Быстрые фильтры поиска систем по Галактике. */
internal enum class GalaxySearchFilter(val label: String) {
    ALL("ВСЕ"),
    OWN("МОИ"),
    ALLIANCES("АЛЬЯНСЫ"),
    PIRATES("ПИРАТЫ"),
    CHECKPOINTS("УЗЛЫ"),
    GAS("ГАЗ"),
}

internal data class GalaxySearchSystemRow(
    val system: StarSystem,
    val isOwn: Boolean,
    val isPirate: Boolean,
    val allianceTag: String?,
    val allianceColor: Color?,
    val hasGasFeature: Boolean,
    val starVisual: GalaxyStarVisual,
    val coordLabel: String,
    val ownerLabel: String,
    val ownerColor: Color,
)

private val searchCoordRegex = Regex("^\\s*(-?\\d+(?:[.,]\\d+)?)\\s*[,;:\\s]\\s*(-?\\d+(?:[.,]\\d+)?)\\s*$")

private fun parseSearchCoords(raw: String): Pair<Double, Double>? {
    val match = searchCoordRegex.matchEntire(raw) ?: return null
    val gx = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
    val gy = match.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
    return gx to gy
}

/**
 * Фильтрует и форматирует список систем для панели `ПОИСК` на карте Галактики.
 */
internal fun filterGalaxySearchRows(
    systems: List<StarSystem>,
    planetsBySystem: Map<String, List<Planet>>,
    anomaliesBySystem: Map<String, List<SpaceAnomaly>>,
    ownSystemIds: Set<String>,
    allianceTagBySystem: Map<String, String>,
    allianceColorBySystem: Map<String, Color>,
    nowMs: Long,
    query: String,
    filter: GalaxySearchFilter,
    accent: Color,
): List<GalaxySearchSystemRow> {
    val trimmed = query.trim()
    val coords = if (trimmed.isNotEmpty()) parseSearchCoords(trimmed) else null

    val matched = systems.mapNotNull { system ->
        val sysPlanets = planetsBySystem[system.id].orEmpty()
        val sysAnomalies = anomaliesBySystem[system.id].orEmpty()
        val isOwn = system.id in ownSystemIds
        val allianceTag = allianceTagBySystem[system.id]?.takeIf { it.isNotBlank() }
        val allianceColor = allianceColorBySystem[system.id]
        val isPirate = !isOwn && allianceTag == null && isPirateControlledSystem(system, sysPlanets)
        val isCheckpoint = system.checkpoint != HyperCheckpoint.NONE
        val hasGasFeature = sysPlanets.any { it.biome == Biome.GAS_GIANT } ||
            sysAnomalies.any { it.type == AnomalyType.GAS_ANOMALY && it.isActiveAt(nowMs) }

        val passesFilter = when (filter) {
            GalaxySearchFilter.ALL -> true
            GalaxySearchFilter.OWN -> isOwn
            GalaxySearchFilter.ALLIANCES -> allianceTag != null
            GalaxySearchFilter.PIRATES -> isPirate
            GalaxySearchFilter.CHECKPOINTS -> isCheckpoint
            GalaxySearchFilter.GAS -> hasGasFeature
        }
        if (!passesFilter) return@mapNotNull null

        if (trimmed.isNotEmpty() && coords == null) {
            val matchesName = system.name.contains(trimmed, ignoreCase = true)
            val matchesGrid = system.gridCode.isNotBlank() && system.gridCode.contains(trimmed, ignoreCase = true)
            val matchesTag = allianceTag != null && allianceTag.contains(trimmed, ignoreCase = true)
            if (!matchesName && !matchesGrid && !matchesTag) return@mapNotNull null
        }

        val coordLabel = buildString {
            if (system.gridCode.isNotBlank()) {
                append(system.gridCode)
                append(" · ")
            }
            append(String.format(Locale.US, "%.0f, %.0f", system.x, system.y))
        }
        val ownerLabel = when {
            isOwn -> "МОЯ"
            allianceTag != null -> "@${allianceTag.uppercase(Locale.US)}"
            isPirate -> "ПИРАТЫ"
            else -> "НЕЙТР."
        }
        val ownerColor = when {
            isOwn -> accent
            allianceTag != null -> allianceColor ?: VisorColors.RivalAccent
            isPirate -> VisorColors.PirateRaid
            else -> VisorColors.TextSecondary
        }

        GalaxySearchSystemRow(
            system = system,
            isOwn = isOwn,
            isPirate = isPirate,
            allianceTag = allianceTag,
            allianceColor = allianceColor,
            hasGasFeature = hasGasFeature,
            starVisual = GalaxyStarVisuals.forClass(system.starClass),
            coordLabel = coordLabel,
            ownerLabel = ownerLabel,
            ownerColor = ownerColor,
        )
    }

    return when {
        coords != null -> matched.sortedBy {
            val dx = it.system.x - coords.first
            val dy = it.system.y - coords.second
            dx * dx + dy * dy
        }.take(8)
        trimmed.isEmpty() && filter == GalaxySearchFilter.ALL -> matched.take(12)
        else -> matched.take(24)
    }
}

/**
 * Компактная панель навигации Галактики (`Колонии / Поиск / Закладки`) с
 * фильтр-чипами `ВСЕ · МОИ · АЛЬЯНСЫ · ПИРАТЫ · УЗЛЫ · ГАЗ`.
 */
@Composable
internal fun GalaxyNavSearchPanel(
    navTab: GalaxyNavTab,
    onNavTabChange: (GalaxyNavTab) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    activeFilter: GalaxySearchFilter,
    onFilterChange: (GalaxySearchFilter) -> Unit,
    searchRows: List<GalaxySearchSystemRow>,
    bookmarkRows: List<GalaxySearchSystemRow>,
    filteredColonies: List<Pair<Planet, StarSystem>>,
    hasAnyColonies: Boolean,
    bookmarks: List<String>,
    onToggleBookmark: (String) -> Unit,
    onSelectSystem: (StarSystem) -> Unit,
    onClose: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    VisorPanel(
        modifier = modifier.width(304.dp),
        accent = accent,
        consumeClicks = true,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        frameRes = R.drawable.hud_modal_frame_compact,
    ) {
        VisorModalHeader(
            title = when (navTab) {
                GalaxyNavTab.COLONIES -> "КОЛОНИИ"
                GalaxyNavTab.SEARCH -> "ПОИСК"
                GalaxyNavTab.BOOKMARKS -> "ЗАКЛАДКИ"
            },
            hudIcon = when (navTab) {
                GalaxyNavTab.COLONIES -> HudIcons.NavBase
                GalaxyNavTab.SEARCH -> HudIcons.Search
                GalaxyNavTab.BOOKMARKS -> HudIcons.Bookmark
            },
            accent = accent,
            onClose = onClose,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorTab(
                label = "Колонии",
                selected = navTab == GalaxyNavTab.COLONIES,
                onClick = {
                    onNavTabChange(GalaxyNavTab.COLONIES)
                    onQueryChange("")
                },
                accent = accent,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 3.dp),
                modifier = Modifier.weight(1f),
            )
            VisorTab(
                label = "Поиск",
                selected = navTab == GalaxyNavTab.SEARCH,
                onClick = {
                    onNavTabChange(GalaxyNavTab.SEARCH)
                    onQueryChange("")
                },
                accent = accent,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 3.dp),
                modifier = Modifier.weight(1f),
            )
            VisorTab(
                label = "Закладки",
                selected = navTab == GalaxyNavTab.BOOKMARKS,
                onClick = {
                    onNavTabChange(GalaxyNavTab.BOOKMARKS)
                    onQueryChange("")
                },
                accent = accent,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 3.dp),
                modifier = Modifier.weight(1f),
            )
        }

        if (navTab != GalaxyNavTab.BOOKMARKS) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp)
                    .background(VisorColors.BgDeep, RoundedCornerShape(3.dp))
                    .border(1.dp, VisorColors.BorderSubtle, RoundedCornerShape(3.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                if (query.isEmpty()) {
                    VisorText(
                        if (navTab == GalaxyNavTab.COLONIES) {
                            "ФИЛЬТР ПО СИСТЕМЕ ИЛИ КОЛОНИИ"
                        } else {
                            "ИМЯ, СЕТКА A1 ИЛИ КООРД."
                        },
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = VisorType.telemetry.copy(color = VisorColors.TextPrimary),
                    cursorBrush = SolidColor(VisorColors.AccentHighlight),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // [V66b-1] Быстрая полоса фильтр-чипов для вкладки `ПОИСК`.
        if (navTab == GalaxyNavTab.SEARCH) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GalaxySearchFilter.entries.forEach { chip ->
                    val chipAccent = when (chip) {
                        GalaxySearchFilter.PIRATES -> VisorColors.PirateRaid
                        GalaxySearchFilter.CHECKPOINTS -> VisorColors.AccentHighlight
                        GalaxySearchFilter.GAS -> VisorColors.Gas
                        GalaxySearchFilter.ALLIANCES -> GalaxyAlliancePalette.VESPERA_COMPACT
                        else -> accent
                    }
                    VisorChip(
                        label = chip.label,
                        selected = activeFilter == chip,
                        onClick = { onFilterChange(chip) },
                        accent = chipAccent,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        if (navTab == GalaxyNavTab.COLONIES) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .heightIn(max = 168.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                if (filteredColonies.isEmpty()) {
                    item {
                        VisorText(
                            if (!hasAnyColonies) "СВОИХ КОЛОНИЙ НЕТ" else "НИЧЕГО НЕ НАЙДЕНО",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                        )
                    }
                }
                items(filteredColonies, key = { it.first.id }) { (planet, system) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(planet.id, system.id) {
                                detectTapGestures { onSelectSystem(system) }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        VisorIcon(
                            imageVector = VisorIcons.NavBase,
                            tint = accent,
                            size = 12.dp,
                        )
                        Column(Modifier.weight(1f)) {
                            VisorText(
                                planet.name.uppercase(Locale.US),
                                style = VisorType.micro,
                                color = VisorColors.TextPrimary,
                                maxLines = 1,
                            )
                            VisorText(
                                "${system.name.uppercase(Locale.US)} · ШТАБ ${planet.hqLevel}",
                                style = VisorType.micro.copy(fontSize = 7.5.sp),
                                color = VisorColors.TextSecondary,
                                maxLines = 1,
                            )
                        }
                        VisorIcon(
                            imageVector = VisorIcons.NavGalaxy,
                            tint = VisorColors.TextDim,
                            size = 10.dp,
                        )
                    }
                }
            }
        } else {
            val rows = if (navTab == GalaxyNavTab.SEARCH) searchRows else bookmarkRows
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .heightIn(max = 168.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (rows.isEmpty()) {
                    item {
                        VisorText(
                            if (navTab != GalaxyNavTab.SEARCH) "ЗАКЛАДОК НЕТ" else "НИЧЕГО НЕ НАЙДЕНО",
                            style = VisorType.micro,
                            color = VisorColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                        )
                    }
                }
                items(rows, key = { it.system.id }) { row ->
                    val bookmarked = row.system.id in bookmarks
                    val cpTag = when (row.system.checkpoint) {
                        HyperCheckpoint.WARP_RELAY -> " · РЕЛЕ"
                        HyperCheckpoint.PIRATE_CITADEL -> " · ЦИТАДЕЛЬ"
                        HyperCheckpoint.NONE -> ""
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VisorColors.BgDeep.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                            .border(0.5.dp, VisorColors.BorderSubtle.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .pointerInput(row.system.id) {
                                    detectTapGestures { onSelectSystem(row.system) }
                                }
                                .padding(end = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                VisorText(
                                    row.system.name.uppercase(Locale.US),
                                    style = VisorType.micro,
                                    color = if (row.isOwn) accent else VisorColors.TextPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                VisorText(
                                    row.starVisual.shortBadge,
                                    style = VisorType.micro.copy(fontSize = 7.5.sp),
                                    color = row.starVisual.haloColor,
                                    maxLines = 1,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                VisorText(
                                    row.coordLabel,
                                    style = VisorType.micro.copy(fontSize = 7.5.sp),
                                    color = VisorColors.TextSecondary,
                                    maxLines = 1,
                                )
                                VisorText(
                                    "· ${row.ownerLabel}$cpTag",
                                    style = VisorType.micro.copy(fontSize = 7.5.sp),
                                    color = row.ownerColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        VisorIconButton(
                            icon = VisorIcons.Star,
                            contentDescription = if (bookmarked) "Убрать из закладок" else "В закладки",
                            onClick = { onToggleBookmark(row.system.id) },
                            accent = if (bookmarked) VisorColors.Warning else VisorColors.TextSecondary,
                            size = 22.dp,
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Поиск Галактики 800x360", widthDp = 340, heightDp = 280, showBackground = true, backgroundColor = 0xFF060B14)
@Preview(name = "Поиск Галактики 800x360 (1.3x)", widthDp = 340, heightDp = 300, fontScale = 1.3f, showBackground = true, backgroundColor = 0xFF060B14)
@Composable
private fun PreviewGalaxyNavSearchPanel() {
    val now = 1_700_000_000_000L
    val state = remember { GameStateSeed.newGame(now) }
    val planetsBySystem = remember(state.planets) { state.planets.groupBy { it.systemId } }
    val anomaliesBySystem = remember(state.anomalies) { state.anomalies.groupBy { it.systemId } }
    val ownSystemIds = remember(state.planets, state.player.id) {
        state.planets.filter { it.ownerId == state.player.id }.map { it.systemId }.toSet()
    }
    val rows = remember(state) {
        filterGalaxySearchRows(
            systems = state.systems,
            planetsBySystem = planetsBySystem,
            anomaliesBySystem = anomaliesBySystem,
            ownSystemIds = ownSystemIds,
            allianceTagBySystem = mapOf("system_kepler" to "AEGS", "system_vega" to "VESP"),
            allianceColorBySystem = mapOf(
                "system_kepler" to GalaxyAlliancePalette.AEGIS_ACCORD,
                "system_vega" to GalaxyAlliancePalette.VESPERA_COMPACT,
            ),
            nowMs = now,
            query = "",
            filter = GalaxySearchFilter.ALL,
            accent = VisorColors.AccentPrimary,
        )
    }
    Box(Modifier.padding(8.dp)) {
        GalaxyNavSearchPanel(
            navTab = GalaxyNavTab.SEARCH,
            onNavTabChange = {},
            query = "",
            onQueryChange = {},
            activeFilter = GalaxySearchFilter.ALL,
            onFilterChange = {},
            searchRows = rows,
            bookmarkRows = emptyList(),
            filteredColonies = emptyList(),
            hasAnyColonies = true,
            bookmarks = listOf("system_sol"),
            onToggleBookmark = {},
            onSelectSystem = {},
            onClose = {},
            accent = VisorColors.AccentPrimary,
        )
    }
}
