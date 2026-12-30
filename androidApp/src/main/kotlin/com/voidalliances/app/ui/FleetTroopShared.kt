package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicTextField
import com.voidalliances.app.ui.hud.HudIcons
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.TransportRunTimings
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType

/** Данные открытого диалога переименования флагмана. */
internal data class FlagshipRenameTarget(
    val flagshipId: String,
    val title: String,
    val name: String,
)

/**
 * [QA-01] Центрированный модальный диалог переименования флагмана.
 * Используется и в окне ФЛОТ, и в орбитальной карточке `ActionDrawer`.
 */
@Composable
internal fun FlagshipRenameDialog(
    title: String,
    initialName: String,
    accent: Color,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialName) { mutableStateOf(initialName) }
    BackHandler(onBack = onDismiss)
    VisorModalBackdrop(onDismiss = onDismiss, applyImePadding = true, compact = true) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.99f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_compact,
            modifier = Modifier.fillMaxWidth(visorCompactModalWidthFraction()).widthIn(max = 420.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .scrollEdgeFade()
                    .verticalScroll(rememberScrollState()),
            ) {
                VisorModalHeader(
                    title = title,
                    subtitle = "БУКВЫ, ЦИФРЫ, ПРОБЕЛ И ДЕФИС · ДО 24 СИМВОЛОВ",
                    hudIcon = HudIcons.Fleet,
                    onClose = onDismiss,
                    accent = VisorColors.AccentPrimary,
                )
                Spacer(Modifier.height(8.dp))
                val inputShape = remember { CutCornerShape(5.dp) }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it.take(24) },
                    singleLine = true,
                    cursorBrush = SolidColor(VisorColors.AccentPrimary),
                    textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(VisorColors.BgDeep, inputShape)
                        .border(1.dp, VisorColors.BorderSubtle, inputShape)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    decorationBox = { inner ->
                        if (draft.isBlank()) {
                            VisorText("ИМЯ ФЛАГМАНА", style = VisorType.micro, color = VisorColors.TextSecondary)
                        }
                        inner()
                    },
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VisorSecondaryButton(
                        label = "ОТМЕНА",
                        accent = accent,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                    )
                    VisorGlassButton(
                        label = "СОХРАНИТЬ",
                        accent = accent,
                        enabled = draft.trim().length >= 2,
                        onClick = { onSave(draft) },
                        modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// ФЛАГМАНЫ
// ---------------------------------------------------------------------------------------------

/** Один конкретный носитель на орбите своей планеты остановки. */
internal data class FlagshipEntry(
    val planetId: String,
    val planetName: String,
    val systemName: String,
    val orbit: Int,
    val ship: ShipType,
    val count: Int,
    val escort: Map<ShipType, Int>,
    val garrison: Map<TroopType, Int>,
    val planetResources: Resources,
    val plan: Map<TroopType, Int>,
    val troopCapacity: Double,
    /** Свободные боевые корабли на орбите — источник пополнения ангара. */
    val planetEscorts: Map<ShipType, Int> = emptyMap(),
) {
    val escortSlots: Int get() = FlagshipHangar.usedSlots(escort)
    val escortCapacity: Int get() = FlagshipHangar.capacitySlots(ship.tier)

    /**
     * [V33-02] Единственный источник числа загруженного десанта.
     * Свёрнутая шапка и раскрытое тело читают это значение, поэтому
     * `0 / 340` в шапке и `74 / 340` внутри больше не расходятся.
     */
    val troopUsed: Int get() = FleetLoadout.loadWeight(plan)
    val troopUsedText: String get() = FleetLoadout.formatCapacity(troopUsed.toDouble())
    val troopCapacityText: String get() = FleetLoadout.formatCapacity(troopCapacity)

    /** Свободные слоты ангара под эскорт. */
    val escortFree: Int get() = (escortCapacity - escortSlots).coerceAtLeast(0)
}

/**
 * [QA-06] Количество ресурсов в транспорте — строго целое число (`11657`,
 * `7235`), без дробных хвостов `.0` и прочих.
 */
internal fun wholeAmount(value: Double): String = kotlin.math.round(value).toLong().toString()

/** Строка прогноза плеч рейса — общая для «ФЛОТ → ТРАНСПОРТ» и `ActionDrawer`. */
internal fun transportTimingLine(timings: TransportRunTimings): String =
    "В ПУТИ: ${formatDuration(timings.outboundMs)} · " +
        "РАЗГРУЗКА: ${formatDuration(timings.orbitMs)} · " +
        "ВОЗВРАТ: ${formatDuration(timings.returnMs)}"

/** Строка полного цикла с реальной длительностью при ускорении симуляции. */
internal fun transportCycleLine(timings: TransportRunTimings, timeScale: Double): String =
    "ПОЛНЫЙ ЦИКЛ: ${formatDuration(timings.fullCycleMs)}" +
        if (timeScale > 1.05) {
            " · ПРИ ×${timeScale.toInt()}: ${formatDuration((timings.fullCycleMs / timeScale).toLong())}"
        } else {
            ""
        }

/**
 * Выбирает [count] транспортов для рейса: сначала самые вместительные тиры,
 * чтобы тот же выбор давал максимальный трюм. Не взятые транспорты остаются
 * на орбите планеты.
 */
internal fun takeTransportShips(ships: Map<ShipType, Int>, count: Int): Map<ShipType, Int> {
    if (count <= 0) return emptyMap()
    var left = count
    val picked = linkedMapOf<ShipType, Int>()
    ships.entries
        .filter { it.value > 0 }
        .sortedWith(
            compareByDescending<Map.Entry<ShipType, Int>> { it.key.stats.cargoCapacity }
                .thenBy { it.key.id }
        )
        .forEach { (ship, available) ->
            if (left <= 0) return@forEach
            val take = minOf(left, available)
            if (take > 0) {
                picked[ship] = take
                left -= take
            }
        }
    return picked
}

/** Позиция флагмана в миссии: тип миссии, цель и таймер. */
internal fun missionLine(mission: FleetMission, now: Long): String {
    val target = localizedMissionTargetName(null, mission)
        ?: mission.missionType.displayName
    val timer = when (mission.status) {
        MissionStatus.IN_TRANSIT -> "ПОЛЁТ ${formatDuration(mission.remainingSeconds(now) * 1000L)}"
        MissionStatus.ARRIVED -> "ОРБИТА ${formatDuration(mission.orbitRemainingSeconds(now) * 1000L)}"
        MissionStatus.RETURNING -> "ВОЗВРАТ ${formatDuration(mission.remainingSeconds(now) * 1000L)}"
    }
    return "$target · $timer"
}

fun shipRoleBadge(hull: ShipClass): String = when (hull) {
    ShipClass.INTERCEPTOR -> "ПЕРЕХВАТ"
    ShipClass.FIGHTER -> "ШТУРМ"
    ShipClass.BOMBER -> "БОМБАРД"
    ShipClass.CARRIER -> "НОСИТЕЛЬ"
    ShipClass.CARGO -> "ТРАНСПОРТ"
}

// ---------------------------------------------------------------------------------------------
// Превью 800×360 (обычный шрифт и системный 1.3×)
// ---------------------------------------------------------------------------------------------

/**
 * Демо-состояние для `@Preview`: два носителя с разными именами, гарнизон,
 * эскорт, транспорт и колония без флагмана.
 */
private fun previewFleetState(now: Long = 1_700_000_000_000L): GameState {
    val carrierMk1 = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    val carrierMk2 = ShipType(ShipClass.CARRIER, ShipTier.MK2)
    val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
    val player = PlayerProfile(
        id = "p1",
        nickname = "COMMANDER",
        faction = Faction.AEGIS,
        flagshipNames = mapOf(
            "pl_1:${carrierMk1.id}" to "Аврора",
            "pl_2:${carrierMk2.id}" to "Сириус",
        ),
    )
    val home = Planet(
        id = "pl_1",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        orbit = 1,
        resources = Resources(metal = 24_000.0, gas = 11_000.0, crystals = 2_400.0),
        stationedFleet = mapOf(carrierMk1 to 1, fighter to 2, cargo to 2),
        garrison = mapOf(TroopType.INFANTRY to 42, TroopType.MECH to 8),
    )
    val outpost = Planet(
        id = "pl_2",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Vesta Outpost",
        biome = Biome.ICE,
        orbit = 2,
        resources = Resources(metal = 900.0, gas = 120.0, crystals = 20.0),
        stationedFleet = mapOf(carrierMk2 to 1),
        garrison = mapOf(TroopType.INFANTRY to 6, TroopType.SIEGE_TANK to 1),
    )
    val border = Planet(
        id = "pl_3",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Krios Watch",
        biome = Biome.DESERT,
        orbit = 3,
        stationedFleet = mapOf(fighter to 3),
        garrison = mapOf(TroopType.INFANTRY to 12),
    )
    return GameState(
        player = player,
        planets = listOf(home, outpost, border),
        serverTimestamp = now,
    )
}

@Preview(name = "Fleet 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewFleet800x360() {
    val state = remember { previewFleetState() }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        FleetTroopScreen(state = state, accent = VisorColors.AccentPrimary, flagshipLimit = 3, onClose = {})
    }
}

@Preview(
    name = "Fleet 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewFleetLargeFont800x360() {
    val state = remember { previewFleetState() }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        FleetTroopScreen(state = state, accent = VisorColors.AccentPrimary, flagshipLimit = 3, onClose = {})
    }
}

@Preview(name = "Fleet Transport 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewFleetTransport800x360() {
    val state = remember { previewFleetState() }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        FleetTroopScreen(
            state = state,
            accent = VisorColors.AccentPrimary,
            flagshipLimit = 3,
            initialTransportTargetId = "pl_2",
            onClose = {},
        )
    }
}
