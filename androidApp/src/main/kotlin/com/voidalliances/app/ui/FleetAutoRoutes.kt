package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.model.CargoAutoRoute
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.Resources
import java.util.Locale

/**
 * Компактный аккордеон авто-маршрутов: счётчик, список рейсов и управление.
 * Форма создания живёт в карточке колонии, поэтому списки планет и объёмы
 * груза здесь не дублируются.
 */
@Composable
internal fun CargoAutoRoutesBlock(
    routes: List<CargoAutoRoute>,
    limit: Int,
    state: GameState,
    accent: Color,
    onToggle: (routeId: String, enabled: Boolean) -> Unit,
    onDelete: (routeId: String) -> Unit,
) {
    var expanded by remember { mutableStateOf(routes.any { it.paused }) }
    val active = routes.count { route ->
        route.activeMissionId?.let { id -> state.fleets.any { it.missionId == id } } == true
    }
    val pausedCount = routes.count { it.paused }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        VisorPressableBox(
            onClick = { expanded = !expanded },
            accent = if (pausedCount > 0) VisorColors.Warning else accent,
            fill = VisorColors.HudGlass.copy(alpha = 0.86f),
            border = if (pausedCount > 0) VisorColors.Warning.copy(alpha = 0.55f) else VisorColors.HudSteel.copy(alpha = 0.36f),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudGlyph(icon = HudIcons.Box, size = 13.dp, tint = HudColors.Accent)
                VisorText(
                    "Автомаршруты: ${routes.size} / $limit" +
                        if (active > 0) " · В пути $active" else "",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (pausedCount > 0) {
                    VisorBadge(text = "ПАУЗА $pausedCount", color = VisorColors.Warning)
                }
                VisorIcon(
                    imageVector = if (expanded) VisorIcons.ChevronUp else VisorIcons.ChevronDown,
                    tint = VisorColors.TextSecondary,
                    size = 14.dp,
                )
            }
        }
        if (expanded) {
            VisorPanelShell(
                accent = VisorColors.BorderSubtle,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                if (routes.isEmpty()) {
                    VisorText(
                        "Автомаршрутов пока нет — выберите колонию назначения и груз ниже, затем нажмите «СОЗДАТЬ АВТОМАРШРУТ»",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 2,
                    )
                } else {
                    routes.forEach { route ->
                        val fromName = state.planet(route.fromPlanetId)?.name ?: "КОЛОНИЯ ПОТЕРЯНА"
                        val toName = state.planet(route.toPlanetId)?.name ?: "КОЛОНИЯ ПОТЕРЯНА"
                        val inFlight = route.activeMissionId?.let { id ->
                            state.fleets.any { it.missionId == id }
                        } == true
                        val bidirectional = route.returnCargo.totalUnits > Resources.EPSILON
                        val directionArrow = if (bidirectional) "↔" else "→"
                        val targetCaptured = route.pausedReason == CargoRouteOps.PAUSE_TARGET_CAPTURED
                        val statusBadge = when {
                            route.paused -> "ПАУЗА"
                            inFlight -> "В ПУТИ"
                            else -> "АКТИВЕН"
                        }
                        val statusColor = when {
                            route.paused && targetCaptured -> VisorColors.Danger
                            route.paused -> VisorColors.Warning
                            inFlight -> accent
                            else -> VisorColors.Gas
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    VisorColors.BgDeep.copy(alpha = 0.65f),
                                    RoundedCornerShape(4.dp),
                                )
                                .border(
                                    1.dp,
                                    if (route.paused) statusColor.copy(alpha = 0.55f) else VisorColors.BorderSubtle,
                                    RoundedCornerShape(4.dp),
                                )
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VisorText(
                                    "${fromName.uppercase(Locale.US)} $directionArrow ${toName.uppercase(Locale.US)}",
                                    style = VisorType.label,
                                    color = VisorColors.TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (route.reservePercent > 0) {
                                    VisorBadge(
                                        text = "Резерв ${route.reservePercent}%",
                                        color = VisorColors.AccentHighlight,
                                    )
                                }
                            }
                            VisorText(
                                "Туда: ${cargoResourcesLine(route.requestedCargo)}",
                                style = VisorType.micro,
                                color = VisorColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (bidirectional) {
                                VisorText(
                                    "Обратно: ${cargoResourcesLine(route.returnCargo)}",
                                    style = VisorType.micro,
                                    color = VisorColors.AccentHighlight,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            VisorBadge(
                                text = statusBadge,
                                color = statusColor,
                            )
                            if (route.paused && !route.pausedReason.isNullOrBlank()) {
                                VisorText(
                                    route.pausedReason,
                                    style = VisorType.micro,
                                    color = statusColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                VisorSecondaryButton(
                                    label = if (route.paused) "ВОЗОБНОВИТЬ" else "ПАУЗА",
                                    onClick = { onToggle(route.id, route.paused) },
                                    accent = accent,
                                    modifier = Modifier.heightIn(min = 24.dp),
                                )
                                VisorDangerButton(
                                    label = "УДАЛИТЬ",
                                    onClick = { onDelete(route.id) },
                                    modifier = Modifier.heightIn(min = 24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Состав груза авто-маршрута: только ненулевые ресурсы MTL / GAS / CRY. */
private fun cargoResourcesLine(resources: Resources): String {
    val parts = buildList {
        if (resources.metal > 0.0) add("MTL ${wholeAmount(resources.metal)}")
        if (resources.gas > 0.0) add("GAS ${wholeAmount(resources.gas)}")
        if (resources.crystals > 0.0) add("CRY ${wholeAmount(resources.crystals)}")
    }
    return if (parts.isEmpty()) "ГРУЗ ПУСТОЙ" else parts.joinToString(" · ")
}

/** [FL-07] Активные рейсы: откуда → куда, груз или пустой перегон, таймер. */
@Composable
internal fun ActiveTransportRuns(
    missions: List<FleetMission>,
    state: GameState,
    now: Long,
    accent: Color,
) {
    VisorStatWell(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
    ) {
        if (missions.isEmpty()) {
            VisorText(
                "РЕЙСЫ В ПУТИ: 0 · транспорт вне боевого строя",
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VisorText(
                    "РЕЙСЫ В ПУТИ: ${missions.size}",
                    style = VisorType.label,
                    color = accent,
                )
                missions.take(4).forEach { mission ->
                    VisorText(
                        transportRunLine(mission, state, now),
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

/** Строка рейса в пути: откуда → куда, груз или пустой перегон, таймер. */
private fun transportRunLine(mission: FleetMission, state: GameState, now: Long): String {
    val origin = state.planet(mission.originPlanetId)?.name ?: mission.originPlanetId
    val target = localizedMissionTargetName(state, mission)
        ?: mission.targetPlanetId?.let { state.planet(it)?.name ?: it }
        ?: "—"
    val timer = when (mission.status) {
        MissionStatus.IN_TRANSIT -> "ПОЛЁТ ${formatDuration(mission.remainingSeconds(now) * 1000L)}"
        MissionStatus.ARRIVED -> "НА ОРБИТЕ ${formatDuration(mission.orbitRemainingSeconds(now) * 1000L)}"
        MissionStatus.RETURNING -> "ВОЗВРАТ ${formatDuration(mission.remainingSeconds(now) * 1000L)}"
    }
    val cargo = cargoLine(mission.cargo)
    val returning = mission.status == MissionStatus.RETURNING
    val from = if (returning) target else origin
    val to = if (returning) origin else target
    return "${from.uppercase(Locale.US)} → ${to.uppercase(Locale.US)} · $cargo · $timer"
}

/** Груз рейса в терминологии `MTL / GAS / CRY`; пустой трюм — «ТРЮМ ПУСТ». */
internal fun cargoLine(cargo: Resources): String {
    val parts = buildList {
        if (cargo.metal > Resources.EPSILON) add("MTL ${wholeAmount(cargo.metal)}")
        if (cargo.gas > Resources.EPSILON) add("GAS ${wholeAmount(cargo.gas)}")
        if (cargo.crystals > Resources.EPSILON) add("CRY ${wholeAmount(cargo.crystals)}")
    }
    return if (parts.isEmpty()) "ТРЮМ ПУСТ" else parts.joinToString(" · ")
}
