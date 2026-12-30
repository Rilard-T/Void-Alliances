package com.voidalliances.app.ui

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.app.ui.hud.HudPressSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * [V59b] Скошенные табы `СЛОТЫ | ФЛОТ | ИНФО` по концепту Planet Base:
 * активная вкладка с ярким циановым свечением снизу и чёткой рамкой.
 */
@Composable
internal fun BasePlanetChamferTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    textScale: Float,
    modifier: Modifier = Modifier,
) {
    val tabShape = remember {
        CutCornerShape(topStart = 7.dp, topEnd = 2.dp, bottomEnd = 5.dp, bottomStart = 2.dp)
    }
    // [V62b] Единые табы гибридного HUD на PNG `hud_tab_active/inactive`.
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            HudPressSurface(
                onClick = { if (!active) onSelect(index) },
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(tabShape),
                contentAlignment = Alignment.Center,
            ) {
                // [V62e-6b] Активная вкладка: циановый градиент #17435E -> #0E2B3E
                // и ледяная кромка #56D4EE; неактивная — тёмный сланец и сталь.
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            brush = if (active) {
                                Brush.verticalGradient(
                                    listOf(VisorColors.TabActiveTop, VisorColors.TabActiveBottom),
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        VisorColors.ActionFillTop.copy(alpha = 0.88f),
                                        VisorColors.ActionFillBottom.copy(alpha = 0.88f),
                                    ),
                                )
                            },
                            shape = tabShape,
                        )
                        .border(
                            1.dp,
                            if (active) VisorColors.TabActiveBorder else VisorColors.PanelBorder.copy(alpha = 0.85f),
                            tabShape,
                        ),
                ) {
                    if (active) {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(VisorColors.TabActiveBorder.copy(alpha = 0.92f)),
                        )
                    }
                }
                VisorText(
                    label.uppercase(Locale.US),
                    style = VisorType.micro.copy(
                        fontSize = (9.5.sp * textScale),
                        lineHeight = (11.sp * textScale),
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = 0.45.sp,
                    ),
                    color = if (active) VisorColors.TextPrimary else VisorColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** [17a] `@Preview` Split-экрана БАЗЫ: слева 3D-сфера, справа закреплённая панель. */
private fun previewBaseSplitPlanet(now: Long = 1_700_000_000_000L): Planet = Planet(
    id = "pl_base",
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
        ShipType(ShipClass.CARGO, ShipTier.MK1) to 2,
    ),
    garrison = mapOf(TroopType.INFANTRY to 12),
    orbit = 2,
)

@Preview(
    name = "Base Split 800x360 (1.0x font)",
    widthDp = 800,
    heightDp = 360,
    showBackground = true,
)
@Preview(
    name = "Base Split 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewBaseSplit800x360() {
    val now = 1_700_000_000_000L
    val planet = remember { previewBaseSplitPlanet(now) }
    Row(Modifier.fillMaxSize().background(VisorColors.Void)) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.44f)
                .background(VisorColors.BgDeep)
                .border(1.dp, VisorColors.Hairline),
            contentAlignment = Alignment.Center,
        ) {
            VisorText("3D-СФЕРА ПЛАНЕТЫ", style = VisorType.micro, color = VisorColors.TextDim)
        }
        PlanetBaseSplitPanel(
            planet = planet,
            faction = Faction.AEGIS,
            accent = VisorColors.AccentPrimary,
            now = now,
            selectedTab = BasePlanetTab.FLEET,
            onTabSelect = {},
            selectedSlotId = null,
            onSlotSelect = {},
            // Те же отступы, что в приложении: верхний HUD и нижний док.
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.56f)
                .padding(top = 44.dp, bottom = 76.dp, end = 8.dp),
            fleetContent = {
                VisorText("ОРБИТАЛЬНЫЙ ПАТРУЛЬ · 4 КОР.", style = VisorType.micro, color = VisorColors.TextPrimary)
                VisorText("ГРУЗОВЫЕ ТРАНСПОРТЫ: 2", style = VisorType.micro, color = VisorColors.VesperaSecondary)
                VisorPrimaryButton(
                    label = "ПЕРЕБРОСКА ФЛОТА",
                    onClick = {},
                    accent = VisorColors.AccentPrimary,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
                VisorPrimaryButton(
                    label = "ТРАНСПОРТ",
                    onClick = {},
                    accent = VisorColors.Gas,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp),
                )
            },
        )
    }
}
