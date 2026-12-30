package com.voidalliances.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import com.voidalliances.app.audio.TacticalAudioEngine
import com.voidalliances.app.audio.TacticalSound
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.ui.hud.TapThrottle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Единая скошенная сегментированная полоса вкладок/переключателя режимов.
 */
@Composable
fun VisorTabStrip(
    tabs: List<Pair<String, Color?>>,
    selectedIndex: Int,
    accent: Color,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 24.dp,
    fillWidth: Boolean = true,
    textStyle: TextStyle? = null,
    segmentPadding: Dp? = null,
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    // [V28-01] Вкладки модалок: повторный тап не срабатывает второй раз.
    val tapThrottle = remember { TapThrottle() }
    val segShape = remember { CutCornerShape(5.dp) }
    val interactions = remember(tabs.size) { List(tabs.size) { MutableInteractionSource() } }
    val haptics = LocalHapticFeedback.current
    // При системном шрифте 1.3×+ подписи вкладок уменьшаются до micro и теряют
    // разрядку: иначе «GALAXY»/«ДИПЛОМАТИЯ» уходят в многоточие.
    val fontScale = LocalDensity.current.fontScale
    val resolvedStyle = textStyle ?: if (fontScale > 1.15f) {
        VisorType.micro.copy(letterSpacing = 0.4.sp)
    } else {
        VisorType.label
    }
    val resolvedPadding = segmentPadding ?: if (fontScale > 1.15f) 7.dp else 10.dp
    Row(
        modifier = modifier
            .height(height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, (label, badgeTint) ->
            val selected = index == selectedIndex
            val itemAccent = badgeTint ?: VisorColors.AccentPrimary
            val itemMod = if (fillWidth) Modifier.weight(1f) else Modifier
            val pressed by interactions[index].collectIsPressedAsState()
            val segScale by animateFloatAsState(
                targetValue = if (pressed) 0.96f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "visorTabPressScale",
            )
            LaunchedEffect(pressed) {
                if (pressed && PlanetLightSettings.vibrationEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
            if (index > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .padding(vertical = 5.dp)
                        .background(VisorColors.HudSteel.copy(alpha = 0.22f)),
                )
            }
            Box(
                modifier = itemMod
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = segScale
                        scaleY = segScale
                    }
                    .clip(segShape)
                    .background(if (pressed) VisorColors.HudSteel.copy(alpha = 0.26f) else Color.Transparent)
                    .clickable(
                        interactionSource = interactions[index],
                        indication = LocalIndication.current,
                        onClick = {
                            // [V29-01] Окно защиты отдельное для каждой вкладки.
                            if (index != selectedIndex && tapThrottle.accept("seg$index")) {
                                TacticalAudioEngine.play(TacticalSound.UI_TAP)
                                currentOnSelect(index)
                            }
                        },
                    )
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                // [V62e-5a] Активная вкладка: градиент #163B50 и тонкая
                // ледяная кромка; неактивная — тёмный сланец и стальная рамка.
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            brush = if (selected) {
                                Brush.verticalGradient(
                                    listOf(VisorColors.AccentSoftFill, VisorColors.HudCardDeep),
                                )
                            } else {
                                Brush.verticalGradient(
                                    listOf(
                                        VisorColors.HudCard.copy(alpha = 0.88f),
                                        VisorColors.HudGlass.copy(alpha = 0.88f),
                                    ),
                                )
                            },
                            shape = segShape,
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) VisorColors.AccentHighlight.copy(alpha = 0.90f) else VisorColors.BorderSubtle,
                            shape = segShape,
                        ),
                )
                VisorText(
                    label.uppercase(Locale.US),
                    style = resolvedStyle,
                    color = when {
                        selected -> VisorColors.TextPrimary
                        pressed -> VisorColors.ActionText
                        else -> VisorColors.TextSecondary
                    },
                    modifier = Modifier.padding(horizontal = resolvedPadding.coerceAtLeast(6.dp)),
                )
            }
        }
    }
}

/**
 * [V26-08] Русские имена NPC-альянсов.
 *
 * Названия задаются в сиде `core`, поэтому перевод живёт в UI-слое и
 * применяется только при показе (список альянсов, чат, дипломатия).
 */
fun localizedAllianceName(name: String): String = when (name.trim()) {
    "Vespera Compact" -> "Весперский Пакт"
    "Aegis Accord" -> "Согласие Эгиды"
    "Xylar Vanguard" -> "Авангард Ксилара"
    "Varden Veil" -> "Покров Вардена"
    else -> name
}

/**
 * [V27-07] Русская локализация имён сидированных ИИ-участников и NPC-командиров.
 * Идентификаторы `playerId` в `core` и собственные ники игрока не затрагиваются.
 */
fun localizedCommanderName(name: String): String = when (name.trim()) {
    "Nyx Ardent" -> "Никс Ардент"
    "Sable Vex" -> "Сейбл Векс"
    "Quill Marr" -> "Квилл Марр"
    "Brann Holt" -> "Бранн Холт"
    "Iris Vale" -> "Ирис Вейл"
    "Galen Rook" -> "Гален Рук"
    "Krios Dain" -> "Криос Дейн"
    "Mimir Ash" -> "Мимир Эш"
    "Erebus Thorn" -> "Эребус Торн"
    "Warden Kael" -> "Страж Каэль"
    "Commander" -> "Командир"
    else -> name
}

/**
 * [V27-07] Переводит остаточные англоязычные названия альянсов, фракций,
 * NPC-командиров и статусов в отображаемых сообщениях и уведомлениях альянса.
 */
fun localizeAllianceText(raw: String): String {
    if (raw.isBlank()) return raw
    var out = raw
    val replacements = listOf(
        "Vespera Compact" to "Весперский Пакт",
        "Aegis Accord" to "Согласие Эгиды",
        "Xylar Vanguard" to "Авангард Ксилара",
        "Varden Veil" to "Покров Вардена",
        "Aegis Union" to "Союз Эгиды",
        "Vespera Pact" to "Пакт Весперы",
        "Xylar Hive" to "Улей Ксилар",
        "Nyx Ardent" to "Никс Ардент",
        "Sable Vex" to "Сейбл Векс",
        "Quill Marr" to "Квилл Марр",
        "Brann Holt" to "Бранн Холт",
        "Iris Vale" to "Ирис Вейл",
        "Galen Rook" to "Гален Рук",
        "Krios Dain" to "Криос Дейн",
        "Mimir Ash" to "Мимир Эш",
        "Erebus Thorn" to "Эребус Торн",
        "Warden Kael" to "Страж Каэль",
    )
    replacements.forEach { (en, ru) ->
        if (out.contains(en, ignoreCase = true)) {
            out = out.replace(en, ru, ignoreCase = true)
        }
    }
    return out
}
