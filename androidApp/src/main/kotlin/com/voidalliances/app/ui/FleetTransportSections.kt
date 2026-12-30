package com.voidalliances.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FleetTroopSummary
import com.voidalliances.core.fleet.TransportRunTimings
import com.voidalliances.core.model.CargoAutoRoute
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.Resources
import java.util.Locale

/** Тактический ползунок загрузки ресурса: честный потолок `maxLoadable` (не выше трюма доступных транспортов и склада). */
@Composable
private fun VisorCargoSlider(
    value: Double,
    maxValue: Double,
    fillColor: Color,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeMax = maxValue.coerceAtLeast(0.0)
    val fraction = if (safeMax > Resources.EPSILON) (value / safeMax).toFloat().coerceIn(0f, 1f) else 0f
    val currentMax by rememberUpdatedState(safeMax)
    val currentOnChange by rememberUpdatedState(onValueChange)
    var trackWidthPx by remember { mutableStateOf(1f) }
    val enabled = safeMax > Resources.EPSILON

    fun emitAt(xPx: Float) {
        val max = currentMax
        if (max <= Resources.EPSILON) return
        val ratio = (xPx / trackWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val raw = max * ratio.toDouble()
        val snapped = when {
            ratio >= 0.99f -> max
            ratio <= 0.01f -> 0.0
            else -> kotlin.math.round(raw)
        }
        currentOnChange(snapped.coerceIn(0.0, max))
    }

    Canvas(
        modifier = modifier
            .height(22.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset -> emitAt(offset.x) }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset -> emitAt(offset.x) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        emitAt(change.position.x)
                    },
                )
            },
    ) {
        val trackH = 6.dp.toPx()
        val cy = size.height * 0.5f
        val top = cy - trackH * 0.5f
        val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        drawRoundRect(
            color = VisorColors.ProgressTrack,
            topLeft = Offset(0f, top),
            size = Size(size.width, trackH),
            cornerRadius = corner,
        )
        val fillW = (size.width * fraction).coerceIn(0f, size.width)
        if (fillW > 0.5f) {
            drawRoundRect(
                color = if (enabled) fillColor else VisorColors.TextSecondary.copy(alpha = 0.35f),
                topLeft = Offset(0f, top),
                size = Size(fillW, trackH),
                cornerRadius = corner,
            )
        }
        val thumbR = 5.5.dp.toPx()
        val thumbX = fillW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
        drawCircle(
            color = if (enabled) VisorColors.BgDeep else VisorColors.HudGlass,
            radius = thumbR,
            center = Offset(thumbX, cy),
        )
        drawCircle(
            color = if (enabled) fillColor else VisorColors.BorderSubtle,
            radius = thumbR - 1.2.dp.toPx(),
            center = Offset(thumbX, cy),
        )
    }
}

/** Одна строка груза: иконка ресурса, честный ползунок по трюму базы и степперы `−` / `+` / `МАКС`. */
@Composable
private fun TransportCargoRow(
    icon: Int,
    label: String,
    barColor: Color,
    amount: Double,
    stock: Double,
    maxLoadable: Double,
    step: Double,
    onAmountChange: (Double) -> Unit,
) {
    FleetStepperRow {
        HudGlyph(icon = icon, size = 14.dp, tint = barColor)
        Column(
            modifier = Modifier.widthIn(min = 104.dp, max = 140.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            VisorText(
                "$label ${wholeAmount(amount)} / ${wholeAmount(maxLoadable)}",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
            )
            VisorText(
                "Склад: ${wholeAmount(stock)}",
                style = VisorType.micro.copy(fontSize = 7.5.sp, lineHeight = 9.sp),
                color = VisorColors.TextSecondary,
                maxLines = 1,
            )
        }
        VisorCargoSlider(
            value = amount,
            maxValue = maxLoadable,
            fillColor = barColor,
            onValueChange = onAmountChange,
            modifier = Modifier.weight(1f),
        )
        VisorSecondaryButton(
            label = "−",
            enabled = amount > 0.0,
            onClick = { onAmountChange((amount - step).coerceAtLeast(0.0)) },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            modifier = Modifier.widthIn(min = 32.dp).heightIn(min = 28.dp),
        )
        VisorSecondaryButton(
            label = "+",
            enabled = amount + Resources.EPSILON < maxLoadable,
            onClick = { onAmountChange((amount + step).coerceAtMost(maxLoadable)) },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            modifier = Modifier.widthIn(min = 32.dp).heightIn(min = 28.dp),
        )
        VisorSecondaryButton(
            label = "МАКС",
            enabled = amount + Resources.EPSILON < maxLoadable,
            onClick = { onAmountChange(maxLoadable) },
            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 2.dp),
            modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 28.dp),
        )
    }
}

/** [V65h-2] Карточка активного рейса транспорта, когда все транспорты в пути. */
@Composable
internal fun TransportInTransitCard(
    mission: FleetMission,
    state: GameState,
    now: Long,
    accent: Color,
) {
    val originName = state.planet(mission.originPlanetId)?.name?.uppercase(Locale.US) ?: "—"
    val targetName = localizedMissionTargetName(state, mission)?.uppercase(Locale.US)
        ?: mission.targetPlanetId?.let { id -> state.planet(id)?.name?.uppercase(Locale.US) } ?: "—"
    val returning = mission.status == MissionStatus.RETURNING
    val from = if (returning) targetName else originName
    val to = if (returning) originName else targetName
    val phase = when (mission.status) {
        MissionStatus.IN_TRANSIT -> "В ПУТИ"
        MissionStatus.ARRIVED -> "РАЗГРУЗКА"
        MissionStatus.RETURNING -> "ВОЗВРАТ"
    }
    val timerMs = when (mission.status) {
        MissionStatus.ARRIVED -> mission.orbitRemainingSeconds(now) * 1000L
        else -> mission.remainingSeconds(now) * 1000L
    }
    val shipCount = FleetLoadout.transportShips(mission.ships).values.sum()
    VisorPanelShell(
        accent = accent,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudGlyph(HudIcons.Box, 14.dp, HudColors.Accent)
            VisorText(
                "$from → $to",
                style = VisorType.label,
                color = VisorColors.TextPrimary,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
            VisorBadge(text = phase, color = accent)
        }
        VisorText(
            "ГРУЗ: ${cargoLine(mission.cargo)} · ТРАНСПОРТОВ: $shipCount",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 2,
        )
        VisorText(
            "ТАЙМЕР: ${formatDuration(timerMs)}",
            style = VisorType.micro,
            color = VisorColors.TextPrimary,
            maxLines = 1,
        )
    }
}

/** Секция прямого груза `ТУДА (A → B)`: три ресурсные строки с ползунками. */
@Composable
internal fun TransportOutboundCargoBlock(
    cargo: Resources,
    resources: Resources,
    totalHold: Double,
    onUpdateCargo: (Resources) -> Unit,
) {
    val maxMetal = minOf(resources.metal, (totalHold - cargo.gas - cargo.crystals).coerceAtLeast(0.0))
    val maxGas = minOf(resources.gas, (totalHold - cargo.metal - cargo.crystals).coerceAtLeast(0.0))
    val maxCrystals = minOf(resources.crystals, (totalHold - cargo.metal - cargo.gas).coerceAtLeast(0.0))

    VisorText(
        "ТУДА (A → B)",
        style = VisorType.micro,
        color = VisorColors.AccentHighlight,
        maxLines = 1,
    )
    TransportCargoRow(
        icon = HudIcons.Metal,
        label = "MTL",
        barColor = VisorColors.Metal,
        amount = cargo.metal,
        stock = resources.metal,
        maxLoadable = maxMetal,
        step = 100.0,
        onAmountChange = { onUpdateCargo(Resources(metal = it, gas = cargo.gas, crystals = cargo.crystals)) },
    )
    TransportCargoRow(
        icon = HudIcons.Fuel,
        label = "GAS",
        barColor = VisorColors.Gas,
        amount = cargo.gas,
        stock = resources.gas,
        maxLoadable = maxGas,
        step = 100.0,
        onAmountChange = { onUpdateCargo(Resources(metal = cargo.metal, gas = it, crystals = cargo.crystals)) },
    )
    TransportCargoRow(
        icon = HudIcons.Crystal,
        label = "CRY",
        barColor = VisorColors.Crystals,
        amount = cargo.crystals,
        stock = resources.crystals,
        maxLoadable = maxCrystals,
        step = 50.0,
        onAmountChange = { onUpdateCargo(Resources(metal = cargo.metal, gas = cargo.gas, crystals = it)) },
    )
}

/** [V66b-2] Обратный груз (B → A) и резерв склада (0..50%) для двустороннего автомаршрута. */
@Composable
internal fun TransportReturnAndReserveBlock(
    returnCargoEnabled: Boolean,
    onToggleReturnCargo: () -> Unit,
    clampedReturnCargo: Resources,
    returnCapacity: Double,
    targetResources: Resources,
    onReturnMetalChange: (Double) -> Unit,
    onReturnGasChange: (Double) -> Unit,
    onReturnCrystalChange: (Double) -> Unit,
    reservePercent: Int,
    onReserveChange: (Int) -> Unit,
) {
    // [V66b-2] Опциональный обратный груз (B -> A) для двустороннего автомаршрута A <-> B.
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorChip(
            label = if (returnCargoEnabled) {
                "Обратный груз (B → A): ВКЛ"
            } else {
                "Обратный груз (B → A): ПОРОЖНЯКОМ"
            },
            selected = returnCargoEnabled,
            accent = VisorColors.AccentHighlight,
            onClick = onToggleReturnCargo,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
            modifier = Modifier.heightIn(min = 24.dp),
        )
    }
    if (returnCargoEnabled) {
        val maxRetMetal = (returnCapacity - clampedReturnCargo.gas - clampedReturnCargo.crystals).coerceAtLeast(0.0)
        val maxRetGas = (returnCapacity - clampedReturnCargo.metal - clampedReturnCargo.crystals).coerceAtLeast(0.0)
        val maxRetCrystals = (returnCapacity - clampedReturnCargo.metal - clampedReturnCargo.gas).coerceAtLeast(0.0)
        Column(
            Modifier
                .fillMaxWidth()
                .background(VisorColors.BgDeep.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                .border(1.dp, VisorColors.AccentHighlight.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VisorText(
                "ОБРАТНЫЙ ГРУЗ (B → A) · ТРЮМ ${wholeAmount(clampedReturnCargo.totalUnits)} / ${wholeAmount(returnCapacity)}",
                style = VisorType.micro,
                color = VisorColors.AccentHighlight,
                maxLines = 1,
            )
            TransportCargoRow(
                icon = HudIcons.Metal,
                label = "MTL",
                barColor = VisorColors.Metal,
                amount = clampedReturnCargo.metal,
                stock = targetResources.metal,
                maxLoadable = maxRetMetal,
                step = 100.0,
                onAmountChange = { onReturnMetalChange(it.coerceIn(0.0, maxRetMetal)) },
            )
            TransportCargoRow(
                icon = HudIcons.Fuel,
                label = "GAS",
                barColor = VisorColors.Gas,
                amount = clampedReturnCargo.gas,
                stock = targetResources.gas,
                maxLoadable = maxRetGas,
                step = 100.0,
                onAmountChange = { onReturnGasChange(it.coerceIn(0.0, maxRetGas)) },
            )
            TransportCargoRow(
                icon = HudIcons.Crystal,
                label = "CRY",
                barColor = VisorColors.Crystals,
                amount = clampedReturnCargo.crystals,
                stock = targetResources.crystals,
                maxLoadable = maxRetCrystals,
                step = 50.0,
                onAmountChange = { onReturnCrystalChange(it.coerceIn(0.0, maxRetCrystals)) },
            )
        }
    }

    // [V66b-2] Неприкосновенный резерв склада для автомаршрута (0..50%).
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorText(
                "Оставлять резерв на складе:",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 1,
            )
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(0, 10, 20, 30, 50).forEach { pct ->
                    VisorChip(
                        label = "$pct%",
                        selected = reservePercent == pct,
                        accent = VisorColors.AccentPrimary,
                        onClick = { onReserveChange(pct) },
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 24.dp),
                    )
                }
            }
        }
        VisorText(
            "Не опускать склад ниже резерва",
            style = VisorType.micro,
            color = VisorColors.TextSecondary,
            maxLines = 1,
        )
    }
}

/** [V65d-2] Закреплённая (sticky) нижняя панель с расчётным временем полёта и кнопками запуска. */
@Composable
internal fun TransportStickyFooter(
    transportSummaries: List<FleetTroopSummary>,
    selectedTarget: String?,
    sendCount: Int,
    timings: TransportRunTimings?,
    emptyRun: Boolean,
    canLaunch: Boolean,
    cargo: Resources,
    selectedCapacity: Double,
    totalTransports: Int,
    accent: Color,
    routeLimitReached: Boolean,
    cargoRoutes: List<CargoAutoRoute>,
    effectiveRouteLimit: Int,
    canCreateRoute: Boolean,
    onCreateRoute: () -> Unit,
    onSend: () -> Unit,
) {
    // [V65d-2] Закреплённая (sticky) нижняя панель с расчётным временем полёта и кнопками запуска.
    VisorStatWell(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            VisorText(
                when {
                    transportSummaries.isEmpty() -> "Транспорты недоступны"
                    selectedTarget == null -> "Выберите планету назначения"
                    sendCount <= 0 -> "Наберите груз ползунком или добавьте транспорт (+)"
                    timings != null && emptyRun ->
                        "Перегон без груза · в пути ${formatDuration(timings.outboundMs)} (останется на орбите)"
                    timings != null ->
                        "В пути ${formatDuration(timings.outboundMs)} · разгрузка ${formatDuration(timings.orbitMs)} · возврат ${formatDuration(timings.returnMs)}"
                    else -> "Расчёт маршрута…"
                },
                style = VisorType.micro,
                color = if (canLaunch) VisorColors.TextPrimary else VisorColors.Warning,
                maxLines = 1,
            )
            VisorText(
                if (transportSummaries.isEmpty()) {
                    "Транспорт не входит в боевой строй и перевозит MTL, GAS и CRY между колониями"
                } else {
                    "Груз: ${wholeAmount(cargo.totalUnits)} / ${wholeAmount(selectedCapacity)} · транспортов: $sendCount из $totalTransports"
                },
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 1,
            )
        }
        VisorSecondaryButton(
            label = if (routeLimitReached) "ЛИМИТ ${cargoRoutes.size}/$effectiveRouteLimit" else "СОЗДАТЬ АВТОМАРШРУТ",
            accent = accent,
            enabled = canCreateRoute,
    onClick = onCreateRoute,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.heightIn(min = 30.dp),
        )
        VisorPrimaryButton(
            label = "ОТПРАВИТЬ ФЛОТ",
            accent = accent,
            enabled = canLaunch,
    onClick = onSend,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.heightIn(min = 30.dp),
        )
    }
}
