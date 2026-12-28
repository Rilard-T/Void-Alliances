package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * [A1-fix] Компактная полупрозрачная легенда вкладок карты `ГАЛАКТИКИ`.
 *
 * Стоит внизу слева над `КОЛОНИИ` / `ИМПЕРИЯ`. На вкладке `АЛЬЯНСЫ` объясняет
 * цвета зон влияния, на вкладке `АКТИВНОСТЬ` даёт короткую сводку перелётов и
 * угроз; при нуле — строку «Активных угроз и перелётов нет».
 */
@Composable
internal fun GalaxyMapLegend(
    showAlliances: Boolean,
    showActivity: Boolean,
    flightCount: Int,
    threatCount: Int,
    citadelCount: Int = 0,
    cargoRouteCount: Int = 0,
) {
    if (!showAlliances && !showActivity) return
    Column(
        Modifier
            .background(Color(0xD907131E), RoundedCornerShape(6.dp))
            .border(
                1.dp,
                VisorColors.HudSteel.copy(alpha = 0.50f),
                RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (showAlliances) {
            // [V47] Легенда альянсов — только на вкладке `АЛЬЯНСЫ`.
            GalaxyLegendRow(VisorColors.AccentPrimary, "МОЙ АЛЬЯНС")
            GalaxyLegendRow(VisorColors.VesperaAccent, "СОЮЗНИКИ")
            GalaxyLegendRow(VisorColors.PirateRaid, "КОНФЛИКТ")
        } else {
            if (flightCount + threatCount + citadelCount + cargoRouteCount == 0) {
                VisorText(
                    "Активных угроз и перелётов нет",
                    style = VisorType.micro.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                    color = VisorColors.HudTextSoft,
                    maxLines = 1,
                )
            } else {
                if (flightCount > 0) GalaxyLegendRow(VisorColors.Warning, "ПЕРЕЛЁТЫ · $flightCount")
                if (cargoRouteCount > 0) GalaxyLegendRow(VisorColors.Gas, "АВТО-СНАБЖ. · $cargoRouteCount")
                if (citadelCount > 0) GalaxyLegendRow(VisorColors.PirateRaid, "ЦИТАДЕЛИ · $citadelCount")
                if (threatCount > 0) GalaxyLegendRow(VisorColors.PirateRaid, "УГРОЗЫ · $threatCount")
            }
        }
    }
}

/** Одна строка легенды: цветной маркер и подпись. */
@Composable
private fun GalaxyLegendRow(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        VisorText(
            label,
            style = VisorType.micro.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
            color = Color(0xFFE6F1FC),
            maxLines = 1,
        )
    }
}
