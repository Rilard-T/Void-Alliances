package com.voidalliances.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import java.util.Locale

/**
 * Collapsible Active Operations HUD showing live base constructions, shipyard/barracks queues,
 * and all fleet missions (transports, scouts, attacks, raids) with route, countdown, and [ЗАБРАТЬ] action.
 */
@Composable
fun ActiveOperationsHud(
    state: GameState,
    now: Long,
    accent: Color,
    onSpeedUpBuilding: (planetId: String, slotId: Int) -> Unit,
    onSpeedUpShipOrder: (planetId: String, orderId: String) -> Unit,
    onSpeedUpTroopOrder: (planetId: String, orderId: String) -> Unit,
    onCollectMission: (missionId: String) -> Unit,
    /**
     * Ручной отзыв флота домой (кнопка [ВЕРНУТЬ] в строке миссии).
     * Сервер снимает миссию и возвращает корабли/десант/груз на базу.
     */
    onCancelMission: (missionId: String) -> Unit = {},
    modifier: Modifier = Modifier,
    /**
     * Потолок высоты прокручиваемого списка операций. Экран задаёт его сам,
     * чтобы HUD не доходил до нижней полосы колоний и навигации.
     */
    contentMaxHeight: Dp = 195.dp,
    /**
     * Минимальный отступ от низа экрана до панели колоний/навигации.
     * Гарантирует, что прокручиваемый список не уходит под нижние UI-элементы
     * даже при самых узких sensorLandscape-разрешениях.
     */
    bottomSafeMargin: Dp = 120.dp,
) {
    var expanded by remember { mutableStateOf(true) }

    val ownPlanets = state.planets.filter { it.ownerId == state.player.id }
    val activeUpgrades = ownPlanets.flatMap { planet ->
        planet.slots.filter { it.isUpgrading }.map { slot -> planet to slot }
    }
    val shipOrders = ownPlanets.flatMap { planet ->
        planet.shipBuildQueue.map { order -> planet to order }
    }
    val troopOrders = ownPlanets.flatMap { planet ->
        planet.troopBuildQueue.map { order -> planet to order }
    }
    val missions = state.fleets
    val totalOps = activeUpgrades.size + shipOrders.size + troopOrders.size + missions.size

    Column(
        modifier
            // Не залезаем под служебные кнопки справа: на узких экранах
            // ширина панели сжимается вместе с экраном.
            .fillMaxWidth(0.62f)
            .widthIn(max = 248.dp)
            // Плотная подложка: под HUD проходит 3D-сцена с орбитами и звёздами.
            .background(VisorColors.Panel.copy(alpha = 0.95f), RoundedCornerShape(2.dp))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
            .padding(8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures { expanded = !expanded } },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(
                "ACTIVE OPS [$totalOps]",
                style = VisorType.micro,
                color = if (totalOps > 0) accent else VisorColors.TextDim,
            )
            VisorText(
                if (expanded) "▾" else "▸",
                style = VisorType.label,
                color = accent,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    // Ограничиваем высоту прокрутки, чтобы HUD не пересекался
                    // с нижними элементами (колонии, навигация) в sensorLandscape.
                    .heightIn(max = contentMaxHeight)
                    .verticalScroll(rememberScrollState(), reverseScrolling = false),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (totalOps == 0) {
                    VisorText(
                        "Нет активных строек и полётов",
                        style = VisorType.micro,
                        color = VisorColors.TextDim,
                    )
                }

                // 1. Base constructions
                activeUpgrades.forEach { (planet, slot) ->
                    val complete = slot.upgradeCompletesAt ?: now
                    val rem = (complete - now).coerceAtLeast(0L)
                    val cost = Economy.speedUpCoreCost(rem)
                    OperationRow(
                        tag = "BUILD",
                        tagColor = VisorColors.VesperaAccent,
                        title = "${slot.type?.let(::shortName) ?: "SITE"} L${slot.level + 1} · ${planet.name.uppercase(Locale.US)}",
                        status = formatDuration(rem),
                        actionLabel = "${cost}VC",
                        actionEnabled = state.player.voidCores >= cost,
                        accent = accent,
                        onAction = { onSpeedUpBuilding(planet.id, slot.slotId) },
                    )
                }

                // 2. Shipyard orders
                shipOrders.forEach { (planet, order) ->
                    val rem = (order.completesAt - now).coerceAtLeast(0L)
                    val cost = Economy.speedUpCoreCost(rem)
                    OperationRow(
                        tag = "YARD",
                        tagColor = accent,
                        title = "${order.shipType.hull.displayName} ×${order.remainingCount} · ${planet.name.uppercase(Locale.US)}",
                        status = formatDuration(rem),
                        actionLabel = "${cost}VC",
                        actionEnabled = state.player.voidCores >= cost,
                        accent = accent,
                        onAction = { onSpeedUpShipOrder(planet.id, order.orderId) },
                    )
                }

                // 3. Barracks orders
                troopOrders.forEach { (planet, order) ->
                    val rem = (order.completesAt - now).coerceAtLeast(0L)
                    val cost = Economy.speedUpCoreCost(rem)
                    OperationRow(
                        tag = "TROOP",
                        tagColor = accent,
                        title = "${order.troopType.displayName} ×${order.remainingCount} · ${planet.name.uppercase(Locale.US)}",
                        status = formatDuration(rem),
                        actionLabel = "${cost}VC",
                        actionEnabled = state.player.voidCores >= cost,
                        accent = accent,
                        onAction = { onSpeedUpTroopOrder(planet.id, order.orderId) },
                    )
                }

                // 4. Active fleets (transports, scouts, attacks, PvE raids, returning)
                missions.forEach { mission ->
                    val originName = state.planet(mission.originPlanetId)?.name?.uppercase(Locale.US) ?: mission.originPlanetId
                    val targetName = mission.targetName?.uppercase(Locale.US)
                        ?: mission.targetPlanetId?.let { state.planet(it)?.name?.uppercase(Locale.US) }
                        ?: mission.targetAnomalyId?.let { state.anomaly(it)?.type?.displayName?.uppercase(Locale.US) ?: "ANOMALY" }
                        ?: "TARGET"
                    val isArrived = mission.status == MissionStatus.ARRIVED
                    // На орбите флот отрабатывает процедуру: показываем её таймер,
                    // а не «ARRIVED», иначе казалось, что миссия уже схлопнулась.
                    val orbitRemaining = mission.orbitRemainingSeconds(now) * 1000L
                    val isReturning = mission.status == MissionStatus.RETURNING
                    val route = if (isReturning) "$targetName → $originName" else "$originName → $targetName"
                    val noGroundForce = mission.missionType == MissionType.ATTACK && !mission.hasGroundAssaultForce
                    val tag = when {
                        isArrived -> "ORBIT"
                        isReturning -> "RET"
                        mission.targetAnomalyId != null -> "RAID"
                        else -> when (mission.missionType) {
                            MissionType.ATTACK -> "ATT"
                            MissionType.TRANSPORT -> "TRAN"
                            MissionType.DEPLOY -> "DEPL"
                            MissionType.COLONIZE -> "COL"
                            MissionType.SPY -> "SPY"
                        }
                    }
                    val tagColor = when {
                        isArrived -> VisorColors.AegisAccent
                        isReturning -> accent
                        mission.targetAnomalyId != null -> VisorColors.VesperaAccent
                        else -> VisorColors.ProgressAttack
                    }
                    OperationRow(
                        tag = tag,
                        tagColor = tagColor,
                        title = if (noGroundForce) "$route (БЕЗ ДЕСАНТА)" else route,
                        status = if (isArrived) "НА ОРБИТЕ · ${formatDuration(orbitRemaining)}"
                        else formatDuration(mission.arrivalTime - now),
                        // Кнопка лишь ускоряет процедуру: флот не исчезает, а уходит домой.
                        actionLabel = if (isArrived) "ФОРСАЖ" else null,
                        actionEnabled = true,
                        // Пока флот в пути, его можно вернуть вручную, не довозя
                        // миссию до цели: корабли вернутся на базу.
                        recallLabel = if (!isArrived && !isReturning) "ВЕРНУТЬ" else null,
                        onRecall = { onCancelMission(mission.missionId) },
                        accent = VisorColors.AegisAccent,
                        onAction = { onCollectMission(mission.missionId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OperationRow(
    tag: String,
    tagColor: Color,
    title: String,
    status: String,
    actionLabel: String?,
    actionEnabled: Boolean,
    accent: Color,
    onAction: () -> Unit,
    /** Вторая кнопка (ручной отзыв флота); null — не показывать. */
    recallLabel: String? = null,
    onRecall: () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.04f), RoundedCornerShape(2.dp))
            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .background(tagColor.copy(alpha = 0.16f), RoundedCornerShape(2.dp))
                .border(1.dp, tagColor.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp),
        ) {
            VisorText(tag, style = VisorType.micro, color = tagColor)
        }
        Column(Modifier.weight(1f)) {
            VisorText(title, style = VisorType.micro, color = VisorColors.TextPrimary, maxLines = 2)
            VisorText(
                status,
                style = VisorType.micro,
                color = if (status.startsWith("НА ОРБИТЕ")) tagColor else VisorColors.TextDim,
            )
        }
        if (recallLabel != null) {
            VisorButton(
                label = recallLabel,
                accent = VisorColors.TextDim,
                onClick = onRecall,
                modifier = Modifier.width(58.dp).height(20.dp),
            )
        }
        if (actionLabel != null) {
            VisorButton(
                label = actionLabel,
                accent = accent,
                enabled = actionEnabled,
                onClick = onAction,
                modifier = Modifier.width(58.dp).height(20.dp),
            )
        }
    }
}
