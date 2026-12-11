package com.voidalliances.app.ui.hud

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object HudColors {
    val PanelTop = Color(0xCC0C1D31)
    val PanelBottom = Color(0xCC060F1B)
    val Accent = Color(0xFF5BD1FF)
    val AccentDim = Color(0xFF2B6F94)
    val TextPrimary = Color(0xFFE6F4FF)
    val TextSecondary = Color(0xFF8FB3C9)
    val Warning = Color(0xFFFFA726)
    val Alert = Color(0xFFFF4D4D)
}

// Когда добавишь шрифт (Exo 2 / Play) в res/font, замени на FontFamily(Font(R.font....))
val HudFont: FontFamily = FontFamily.SansSerif

object HudText {
    val Title = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, color = HudColors.TextPrimary,
    )
    val Value = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, color = HudColors.TextPrimary,
    )
    val Label = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 15.sp, letterSpacing = 1.2.sp, color = HudColors.TextPrimary,
    )
    val Caption = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, letterSpacing = 1.2.sp, color = HudColors.TextSecondary,
    )
    val Tiny = TextStyle(
        fontFamily = HudFont, fontWeight = FontWeight.Medium,
        fontSize = 10.sp, letterSpacing = 1.sp, color = HudColors.TextSecondary,
    )
}
