package com.voidalliances.app.ui

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.BuildingEffects
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.economy.DropStepper
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.TroopCatalog
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.tech.TechTreeState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun ActionDrawer(
    visible: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = {},
    /** When false the content owns its scrolling and can pin a footer to the drawer bottom. */
    scrollable: Boolean = true,
    widthFraction: Float = 0.43f,
    minWidth: Dp = 260.dp,
    maxWidth: Dp = 350.dp,
    headerTitle: String? = null,
    headerBadge: String? = null,
    headerBadgeColor: Color = VisorColors.ProgressAttack,
    headerIcon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(animationSpec = tween(220), initialOffsetX = { it }) + fadeIn(tween(180)),
        exit = slideOutHorizontally(animationSpec = tween(180), targetOffsetX = { it }) + fadeOut(tween(140)),
        modifier = modifier,
    ) {
        // Контент рендерится только в открытом состоянии: при закрытии не
        // остаётся пустой чёрной рамки, которая мелькала на анимации.
        if (!visible) return@AnimatedVisibility
        VisorPanel(
            accent = accent,
            containerAlpha = 0.97f,
            chamfer = 10.dp,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .widthIn(min = minWidth, max = maxWidth)
                .fillMaxHeight(),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (headerTitle != null) Arrangement.spacedBy(6.dp) else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (headerTitle != null) {
                        if (headerIcon != null) {
                            VisorIcon(
                                imageVector = headerIcon,
                                tint = accent,
                                size = 14.dp,
                            )
                        }
                        VisorText(
                            headerTitle,
                            style = VisorType.label,
                            color = VisorColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (headerBadge != null) {
                            VisorBadge(text = headerBadge, color = headerBadgeColor)
                        }
                    }
                    VisorButton(
                        label = "[ X ]",
                        accent = VisorColors.TextDim,
                        onClick = onClose,
                        modifier = Modifier.width(48.dp).height(22.dp),
                    )
                }
                if (headerTitle != null) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                }
                // Bounded region: a scrollable body, or content that pins its own action bar.
                val contentModifier = Modifier.fillMaxWidth().weight(1f)
                if (scrollable) {
                    // [V33-13] Нижний отступ внутри прокрутки: последняя строка
                    // (`Стоимость: ... MTL · ... GAS · ... CRY` у `ГЛУБОКОГО
                    // СКАНЕРА`) не режется нижним краем панели пополам.
                    Column(
                        contentModifier
                            // [V34-05] Фейд стоит до `verticalScroll`, иначе
                            // градиенты кромки прокручиваются вместе с контентом.
                            .scrollEdgeFade()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        content()
                    }
                } else {
                    Column(contentModifier) {
                        content()
                    }
                }
            }
        }
    }
}

/**
 * Демо-планета для `@Preview` ключевых состояний дровера: пустой слот,
 * Верфь с идущей стройкой и карточка «БАЗА → ИНФО».
 */
private fun previewDrawerPlanet(now: Long = 1_700_000_000_000L): Planet = Planet(
    id = "pl_1",
    systemId = "sys_1",
    ownerId = "p1",
    name = "Helios Prime",
    biome = Biome.TERRAN,
    resources = Resources(metal = 4_200.0, gas = 2_100.0, crystals = 640.0),
    slots = listOf(
        BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2),
        BuildingSlot(slotId = 1, type = BuildingType.SHIPYARD, level = 1, upgradeCompletesAt = now + 120_000L),
        BuildingSlot(slotId = 2),
        BuildingSlot(slotId = 3, type = BuildingType.METAL_MINE, level = 3, integrity = 72),
    ),
    stationedFleet = mapOf(
        ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 3,
        ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
    ),
    garrison = mapOf(TroopType.INFANTRY to 12),
    orbit = 2,
)

/** [DR-01] Пустой слот: чипы построек, предпросмотр и кнопка подтверждения. */
@Preview(
    name = "Drawer Empty Slot 800x360 (1.0x font)",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Preview(
    name = "Drawer Empty Slot 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewDrawerEmptySlot800x360() {
    val now = 1_700_000_000_000L
    val planet = remember { previewDrawerPlanet(now) }
    Box(Modifier.fillMaxSize().background(VisorColors.Void).padding(8.dp)) {
        Column(Modifier.align(Alignment.CenterEnd).width(340.dp)) {
            SlotActionContent(
                planet = planet,
                slot = planet.slots.first { it.type == null },
                now = now,
                voidCores = 40,
                accent = VisorColors.AccentPrimary,
                onStartUpgrade = {},
                onSpeedUp = {},
            )
        }
    }
}

/** [DR-02] Верфь с идущей стройкой: шкала прогресса и кнопка ускорения. */
@Preview(
    name = "Drawer Shipyard 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewDrawerShipyard800x360() {
    val now = 1_700_000_000_000L
    val planet = remember { previewDrawerPlanet(now) }
    Box(Modifier.fillMaxSize().background(VisorColors.Void).padding(8.dp)) {
        Column(Modifier.align(Alignment.CenterEnd).width(340.dp)) {
            SlotActionContent(
                planet = planet,
                slot = planet.slots.first { it.type == BuildingType.SHIPYARD },
                now = now,
                voidCores = 40,
                accent = VisorColors.AccentPrimary,
                onStartUpgrade = {},
                onSpeedUp = {},
            )
        }
    }
}

/** [UX-05] Карточка «БАЗА → ИНФО»: 800×360 при 1.0× и 1.3× шрифте. */
@Preview(
    name = "Drawer Planet Info 800x360 (1.0x font)",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Preview(
    name = "Drawer Planet Info 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewDrawerPlanetInfo800x360() {
    val now = 1_700_000_000_000L
    val planet = remember { previewDrawerPlanet(now) }
    Box(Modifier.fillMaxSize().background(VisorColors.Void).padding(8.dp)) {
        ActionDrawer(
            visible = true,
            accent = VisorColors.AccentPrimary,
            scrollable = false,
            headerTitle = planet.name.uppercase(Locale.US),
            headerBadge = "ПОВР. 1",
            headerBadgeColor = VisorColors.Warning,
            headerIcon = VisorIcons.factionEmblem(Faction.AEGIS),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            PlanetActionContent(
                planet = planet,
                faction = Faction.AEGIS,
                now = now,
                lastBattleId = null,
                accent = VisorColors.AccentPrimary,
                onOpenReplay = {},
                onRepairSlot = {},
                onRepairAll = {},
            )
        }
    }
}
