package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voidalliances.app.ui.hud.HudPressSurface
import com.voidalliances.core.combat.BattleReport

/**
 * [V63e/V63g] Единая заметная стеклянная плашка «БОЙ ЗАВЕРШЁН · ОТКРЫТЬ ОТЧЁТ →»
 * по центру сверху (под полосой ресурсов) на гарантированные 10 сек видимого показа.
 */
@Composable
internal fun BattleBannerOverlay(
    report: BattleReport,
    localPlayerId: String,
    onOpenReport: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val won = report.winnerId == localPlayerId
    val bannerAccent = if (won) VisorColors.AccentHighlight else VisorColors.Danger
    val bannerShape = RoundedCornerShape(10.dp)
    Box(modifier) {
        Row(
            Modifier
                .clip(bannerShape)
                .background(Color(0xFF091829).copy(alpha = 0.94f), bannerShape)
                .border(1.4.dp, bannerAccent.copy(alpha = 0.92f), bannerShape)
                .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HudPressSurface(
                onClick = onOpenReport,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .padding(vertical = 2.dp, horizontal = 2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    VisorIcon(
                        imageVector = VisorIcons.Crosshair,
                        tint = bannerAccent,
                        size = 15.dp,
                    )
                    VisorText(
                        text = when {
                            report.isBloodlessCapture() -> "СЕКТОР ЗАНЯТ · ОТКРЫТЬ ОТЧЁТ →"
                            else -> "БОЙ ЗАВЕРШЁН · ОТКРЫТЬ ОТЧЁТ →"
                        },
                        style = VisorType.label.copy(
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = VisorColors.TextPrimary,
                        maxLines = 1,
                    )
                }
            }
            HudPressSurface(
                onClick = onDismiss,
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(VisorColors.Void.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .border(0.8.dp, VisorColors.BorderSubtle, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                VisorText(
                    "×",
                    style = VisorType.label.copy(fontSize = 12.sp, lineHeight = 12.sp),
                    color = VisorColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
