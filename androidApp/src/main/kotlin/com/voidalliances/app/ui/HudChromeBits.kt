package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.voidalliances.app.ui.hud.HudAssets
import com.voidalliances.app.ui.hud.HudChromeAction
import com.voidalliances.app.ui.hud.HudChromeResource
import com.voidalliances.app.ui.hud.SciFiTopBar

/**
 * [V41a] Единый верхний бар V41 для трёх режимов (`СИСТЕМА`, `БАЗА`, `ГАЛАКТИКА`).
 *
 * Раньше полный вызов `SciFiTopBar` дублировался в каждой V41-ветке, и общие
 * размеры приходилось править трижды. Теперь ветки передают только данные.
 */
@Composable
internal fun V41HudTopBar(
    contextLabel: String,
    playerTitle: String,
    resources: List<HudChromeResource>,
    actions: List<HudChromeAction>,
    profileAlert: Boolean,
    onProfileClick: () -> Unit,
    onSigmaClick: (() -> Unit)? = null,
    showSigma: Boolean = (onSigmaClick != null),
    productionTooltipText: String? = null,
    onPrevContext: (() -> Unit)? = null,
    onNextContext: (() -> Unit)? = null,
) {
    // [V43] Строго по концептам: на `СИСТЕМЕ` и `БАЗЕ` — 4 кнопки
    // (Контракты, Технологии, Журнал событий, Настройки), на `ГАЛАКТИКЕ` — 6
    // (плюс Поиск и Закладки). Скорости `1x` в баре больше нет.
    val galaxyScreen = contextLabel.startsWith("ГАЛАКТИКА")
    val visibleActions = if (galaxyScreen) {
        actions.take(6)
    } else {
        actions.filterNot { it.icon == HudAssets.TopSearch || it.icon == HudAssets.TopBookmark }
            .take(4)
    }
    SciFiTopBar(
        contextLabel = contextLabel,
        playerTitle = playerTitle,
        resources = resources,
        actions = visibleActions,
        profileAlert = profileAlert,
        onProfileClick = onProfileClick,
        onSigmaClick = onSigmaClick,
        showSigma = showSigma,
        productionTooltipText = productionTooltipText,
        onPrevContext = onPrevContext,
        onNextContext = onNextContext,
        maxActions = if (galaxyScreen) 6 else 4,
    )
}

/**
 * [A1-fix] Бейдж `ПРОТЕКТОРАТ` в правом верхнем углу `СИСТЕМЫ`.
 *
 * На фоне космоса тонкий контур и текст терялись. Здесь добавлены плотная
 * тёмная подложка и более яркая внешняя обводка: бейдж читается на звёздах.
 */
@Composable
internal fun SystemProtectorateBadge() {
    Box(
        Modifier
            .background(Color(0xE6080D16), RoundedCornerShape(3.dp))
            .border(
                1.4.dp,
                VisorColors.AccentPrimary.copy(alpha = 0.92f),
                RoundedCornerShape(3.dp),
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        ProtectorateBadge()
    }
}
