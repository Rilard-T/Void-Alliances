package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Resources
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.Technology
import java.util.Locale

@Composable
fun TechScreen(
    state: GameState,
    accent: Color,
    now: Long = state.serverTimestamp,
    onStartResearch: (techId: String) -> Unit = {},
    onCancelResearch: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tree = state.techTree
    val inProgress = TechTree.inProgress(tree)
    val completed = TechTree.completed(tree)

    BackHandler(onBack = onClose)

    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 640.dp)
                .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(240.dp)),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    VisorText("ТЕХНОЛОГИИ", style = VisorType.title, color = VisorColors.TextPrimary)
                    VisorButton(label = "[ X ]", accent = VisorColors.TextDim, onClick = onClose, modifier = Modifier.width(56.dp).height(22.dp))
                }
                if (inProgress != null) {
                    val remaining = TechTree.researchRemainingMs(tree, now)
                    VisorText("ИССЛЕДУЕТСЯ: $inProgress · ОСТАЛОСЬ ${remaining / 1000}s", style = VisorType.micro, color = accent, maxLines = 2)
                    VisorButton(label = "ОТМЕНИТЬ", accent = VisorColors.ProgressAttack, onClick = onCancelResearch, modifier = Modifier.fillMaxWidth().height(24.dp))
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TechTree.technologies, key = { it.id }) { tech ->
                        TechCard(
                            tech = tech,
                            completed = tech.id in completed,
                            inProgress = inProgress == tech.id,
                            canStart = TechTree.canResearch(tree, tech.id, state.planets.maxOfOrNull { it.techLabLevel } ?: 0, state.player.faction),
                            onStart = { onStartResearch(tech.id) },
                        )
                    }
                }
                VisorButton(label = "ЗАКРЫТЬ", accent = VisorColors.TextDim, onClick = onClose, modifier = Modifier.width(96.dp).height(22.dp))
            }
        }
    }
}

@Composable
private fun TechCard(
    tech: Technology,
    completed: Boolean,
    inProgress: Boolean,
    canStart: Boolean,
    onStart: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VisorText(tech.name, style = VisorType.label, color = VisorColors.TextPrimary, maxLines = 1, modifier = Modifier.weight(1f))
            VisorBadge(text = if (completed) "ГОТОВО" else if (inProgress) "В РАБОТЕ" else "ДОСТУПНО", color = if (completed) VisorColors.ProgressDefender else VisorColors.TextDim)
        }
        VisorText(tech.description, style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
        VisorText("СТОИМОСТЬ: ${tech.cost.metal.toInt()} M · ${tech.cost.gas.toInt()} G · ${tech.cost.crystals.toInt()} C · ЛАБ ${tech.requiredTechLabLevel}", style = VisorType.micro, color = VisorColors.TextDim, maxLines = 2)
        if (!completed && !inProgress) {
            VisorButton(label = "ИССЛЕДОВАТЬ", accent = VisorColors.AegisAccent, enabled = canStart, onClick = onStart, modifier = Modifier.fillMaxWidth().height(24.dp))
        }
    }
}

@Composable
private fun BackHandler(onBack: () -> Unit) { androidx.activity.compose.BackHandler(onBack = onBack) }

@Preview(name = "Tech 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewTech800x360() {
    val state = com.voidalliances.core.server.GameStateSeed.newGame(1_700_000_000_000L)
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        TechScreen(state = state, accent = VisorColors.AegisAccent, onClose = {})
    }
}

@Preview(name = "Tech 800x360 (1.3x font)", widthDp = 800, heightDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun PreviewTechLargeFont800x360() {
    val state = com.voidalliances.core.server.GameStateSeed.newGame(1_700_000_000_000L)
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        TechScreen(state = state, accent = VisorColors.AegisAccent, onClose = {})
    }
}
