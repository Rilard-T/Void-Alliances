package com.voidalliances.app.ui.hud

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object HudColors {
    val PanelTop = Color(0xEB0B1422)
    val PanelBottom = Color(0xF2060B14)
    val ModalTop = Color(0xFA0B1422)
    val ModalBottom = Color(0xFC060B14)
    val Well = Color(0xFF060B14)
    val Surface = Color(0xFF0B1422)
    val Border = Color(0xFF1C324A)
    val Accent = Color(0xFF38BDF8)
    val AccentBright = Color(0xFF5BD1FF)
    val AccentDim = Color(0xFF2B6F94)
    val TextPrimary = Color(0xFFE6F1FC)
    val TextSecondary = Color(0xFF7C95B0)
    val Warning = Color(0xFFF59E0B)
    val Alert = Color(0xFFEF4444)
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
