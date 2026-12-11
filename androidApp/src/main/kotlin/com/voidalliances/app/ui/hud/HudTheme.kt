package com.voidalliances.app.ui.hud

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object HudColors {
    val SpaceDeep = Color(0xFF040913)
    val PanelTop = Color(0xD90E2238)
    val PanelBottom = Color(0xD907121F)
    val Accent = Color(0xFF5BD1FF)
    val AccentDim = Color(0xFF2B6F94)
    val TextPrimary = Color(0xFFE6F4FF)
    val TextSecondary = Color(0xFF8FB3C9)
    val Warning = Color(0xFFFFA726)
    val Alert = Color(0xFFFF4D4D)
    val Sun = Color(0xFFFFC46B)
}

// Когда добавишь шрифт в res/font, замени на FontFamily(Font(R.font.exo2_regular), ...)
val HudFont: FontFamily = FontFamily.SansSerif

object HudText {
    val Value = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, color = HudColors.TextPrimary,
    )
    val Title = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp, letterSpacing = 0.5.sp, color = HudColors.TextPrimary,
    )
    val Label = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, letterSpacing = 1.2.sp, color = HudColors.TextSecondary,
    )
    val Caption = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 10.sp, letterSpacing = 1.sp, color = HudColors.TextSecondary,
    )
}
