package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.core.balance.PrologueRules
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.tutorial.PrologueStepStatus
import com.voidalliances.core.tutorial.PrologueTracker
import kotlinx.coroutines.delay

/**
 * Модальный трекер опционального 7-шагового пролога.
 *
 * Слои: `zIndex(40f)` + `VisorModalBackdrop`, закрытие по `BackHandler` и `[ X ]`.
 * Ничего не блокирует: кнопка «СКРЫТЬ ПРОЛОГ» просто прячет чип из HUD.
 */
@Composable
fun PrologueDialog(
    state: GameState,
    accent: Color,
    onClaim: (stepId: String) -> Unit,
    onDismiss: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = remember(state) { PrologueTracker.status(state) }
    var toast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2_200L)
            toast = null
        }
    }
    BackHandler(onBack = onClose)

    VisorModalBackdrop(
        onDismiss = onClose,
        modifier = modifier.zIndex(40f),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        val cardMaxWidth = if (spec.drawerTwoColumns) maxOf(spec.modalMaxWidth, 640.dp) else spec.modalMaxWidth
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .widthIn(max = cardMaxWidth)
                .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(240.dp)),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VisorModalHeader(
                    title = liaisonTitle(state.player.faction),
                    subtitle = "СВЯЗНОЙ · НЕОБЯЗАТЕЛЬНЫЙ ПРОЛОГ",
                    hudIcon = HudIcons.Tasks,
                    onClose = onClose,
                    accent = accent,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "ЗАБРАНО ${status.claimedCount} / ${status.total}",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                    )
                    VisorProgressBar(
                        fraction = status.fraction,
                        modifier = Modifier.weight(1f),
                        fillColor = VisorColors.AccentHighlight,
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .scrollEdgeFade(),
                    contentPadding = PaddingValues(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(status.steps, key = { it.step.id }) { item ->
                        PrologueStepCard(
                            item = item,
                            accent = accent,
                            onClaim = {
                                onClaim(item.step.id)
                                toast = "Награда получена · ${sentenceCase(item.step.title)}"
                            },
                        )
                    }
                }
                toast?.let { message ->
                    VisorToast(
                        message = message,
                        tone = accent,
                        prefix = "OK",
                    )
                }
                VisorSecondaryButton(
                    label = "СКРЫТЬ ПРОЛОГ",
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 32.dp),
                )
            }
        }
    }
}

@Composable
private fun PrologueStepCard(
    item: PrologueStepStatus,
    accent: Color,
    onClaim: () -> Unit,
) {
    val statusText = when {
        item.claimed -> "ЗАБРАН"
        item.done -> "ВЫПОЛНЕН"
        else -> "В ПРОЦЕССЕ"
    }
    val statusColor = when {
        item.claimed -> VisorColors.TextDim
        item.done -> VisorColors.AccentHighlight
        else -> VisorColors.TextSecondary
    }
    VisorPanelShell(
        accent = if (item.done && !item.claimed) VisorColors.AccentHighlight else VisorColors.BorderSubtle,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        sentenceCase(item.step.title),
                        style = VisorType.label,
                        color = VisorColors.TextPrimary,
                        maxLines = 2,
                        modifier = Modifier.weight(1f),
                    )
                    VisorBadge(text = statusText, color = statusColor)
                }
                VisorText(
                    sentenceCase(item.step.description),
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 3,
                )
                VisorText(
                    rewardLabel(item.step),
                    style = VisorType.micro,
                    color = VisorColors.VoidCores,
                    maxLines = 2,
                )
            }
            if (item.claimable) {
                VisorPrimaryButton(
                    label = "ЗАБРАТЬ",
                    onClick = onClaim,
                    accent = accent,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                    modifier = Modifier.heightIn(min = 32.dp),
                )
            }
        }
    }
}

/** Короткая подпись награды: `+150 MTL · +60 GAS · +3 VC`. */
private fun rewardLabel(step: PrologueRules.Step): String {
    val parts = buildList {
        if (step.rewardMetal > 0.0) add("+${step.rewardMetal.toInt()} MTL")
        if (step.rewardGas > 0.0) add("+${step.rewardGas.toInt()} GAS")
        if (step.rewardCrystals > 0.0) add("+${step.rewardCrystals.toInt()} CRY")
        if (step.rewardVoidCores > 0L) add("+${step.rewardVoidCores} VC")
    }
    return if (parts.isEmpty()) "—" else parts.joinToString(" · ")
}

/** Имя связного выбранной фракции. */
private fun liaisonTitle(faction: Faction): String = when (faction) {
    Faction.AEGIS -> "СОЮЗ ЭГИДЫ"
    Faction.VESPERA -> "ПАКТ ВЕСПЕРЫ"
    Faction.XYLAR -> "УЛЕЙ КСИЛАР"
    Faction.PIRATES -> "СВЯЗНОЙ СЕКТОРА"
}

@Preview(name = "Prologue 800x360", widthDp = 800, heightDp = 360)
@Composable
private fun PreviewPrologue800x360() {
    val state = remember { GameStateSeed.newGame(1_700_000_000_000L) }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        PrologueDialog(
            state = state,
            accent = VisorColors.AccentPrimary,
            onClaim = {},
            onDismiss = {},
            onClose = {},
        )
    }
}

@Preview(
    name = "Prologue 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
)
@Composable
private fun PreviewPrologueLargeFont800x360() {
    val state = remember { GameStateSeed.newGame(1_700_000_000_000L) }
    Box(Modifier.fillMaxSize().background(VisorColors.BgDeep)) {
        PrologueDialog(
            state = state,
            accent = VisorColors.AccentPrimary,
            onClaim = {},
            onDismiss = {},
            onClose = {},
        )
    }
}
