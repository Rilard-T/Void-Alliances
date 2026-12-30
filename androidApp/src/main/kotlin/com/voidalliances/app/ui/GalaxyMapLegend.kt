package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * [V64e] Компактная полупрозрачная легенда карты `ГАЛАКТИКИ` в стиле Visor HUD.
 *
 * Размещается под верхними вкладками `КОСМОС / АЛЬЯНСЫ / АКТИВНОСТЬ`, не мешает
 * нижнему доку и сохраняет читаемость на `800×360` при `fontScale = 1.0f / 1.3f`.
 */
@Composable
internal fun GalaxyMapLegend(
    showAlliances: Boolean,
    showActivity: Boolean,
    flightCount: Int,
    threatCount: Int,
    citadelCount: Int = 0,
    cargoRouteCount: Int = 0,
    skirmishCount: Int = 0,
    showCosmos: Boolean = false,
    hasControlledTerritories: Boolean = false,
    allianceCount: Int = 0,
) {
    val showCompactCosmosLegend = showCosmos && !showAlliances && !showActivity && hasControlledTerritories
    if (!showAlliances && !showActivity && !showCompactCosmosLegend) return

    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            // [V70a-2] Плотнее тёмная подложка + контрастная тонкая рамка Visor:
            // легенда остаётся читаемой поверх звёзд/гало карты Галактики.
            .background(VisorColors.BgDeep.copy(alpha = 0.88f), shape)
            .border(1.dp, VisorColors.BorderSubtle.copy(alpha = 0.95f), shape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            Modifier
                .width(2.dp)
                .height(if (showCompactCosmosLegend) 12.dp else 26.dp)
                .background(VisorColors.AccentPrimary.copy(alpha = 0.78f), RoundedCornerShape(1.dp)),
        )
        if (showCompactCosmosLegend) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                GalaxyLegendItem(VisorColors.AccentPrimary, "ИМПЕРИЯ")
                GalaxyLegendItem(VisorColors.VesperaAccent, "СОЮЗНИКИ")
                GalaxyLegendItem(VisorColors.RivalAccent, "ЧУЖИЕ")
            }
        } else if (showAlliances) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GalaxyLegendItem(VisorColors.AccentPrimary, "МОЯ ИМПЕРИЯ")
                    GalaxyLegendItem(VisorColors.VesperaAccent, "СОЮЗНИКИ")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GalaxyLegendItem(VisorColors.RivalAccent, "ЧУЖИЕ ЗОНЫ")
                    GalaxyLegendItem(VisorColors.PirateRaid, "КОНФЛИКТ")
                    if (allianceCount > 0) {
                        VisorText(
                            "АЛЬЯНСЫ · $allianceCount",
                            style = VisorType.micro.copy(fontSize = 9.5.sp, lineHeight = 12.sp),
                            color = VisorColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (flightCount + threatCount + citadelCount + cargoRouteCount + skirmishCount == 0) {
                    VisorText(
                        "Активных угроз и перелётов нет",
                        style = VisorType.micro.copy(fontSize = 10.sp, lineHeight = 13.sp),
                        color = VisorColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    if (flightCount > 0) GalaxyLegendItem(VisorColors.Warning, "ПЕРЕЛЁТЫ · $flightCount")
                    if (cargoRouteCount > 0) GalaxyLegendItem(VisorColors.Gas, "АВТО-СНАБЖ. · $cargoRouteCount")
                    if (skirmishCount > 0) GalaxyLegendItem(VisorColors.RivalAccent, "СТЫЧКИ · $skirmishCount")
                    if (citadelCount > 0) GalaxyLegendItem(VisorColors.PirateRaid, "ЦИТАДЕЛИ · $citadelCount")
                    if (threatCount > 0) GalaxyLegendItem(VisorColors.PirateRaid, "УГРОЗЫ · $threatCount")
                }
            }
        }
    }
}

/** Один элемент легенды: цветной индикатор и подпись. */
@Composable
private fun GalaxyLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .size(6.5.dp)
                .background(color.copy(alpha = 0.30f), CircleShape)
                .border(1.dp, color, CircleShape),
        )
        VisorText(
            label,
            style = VisorType.micro.copy(fontSize = 10.sp, lineHeight = 12.5.sp),
            color = VisorColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview(name = "Легенда Галактики 800x360", widthDp = 800, heightDp = 120, showBackground = true, backgroundColor = 0xFF060B14)
@Preview(name = "Легенда Галактики 800x360 (1.3x)", widthDp = 800, heightDp = 140, fontScale = 1.3f, showBackground = true, backgroundColor = 0xFF060B14)
@Composable
private fun PreviewGalaxyMapLegend() {
    Column(
        Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GalaxyMapLegend(
            showAlliances = false,
            showActivity = false,
            flightCount = 0,
            threatCount = 0,
            showCosmos = true,
            hasControlledTerritories = true,
        )
        GalaxyMapLegend(
            showAlliances = true,
            showActivity = false,
            flightCount = 1,
            threatCount = 2,
            allianceCount = 3,
        )
    }
}
