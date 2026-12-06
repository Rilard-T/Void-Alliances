package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.voidalliances.app.ui.VisorColors
import com.voidalliances.app.ui.VisorText
import com.voidalliances.app.ui.VisorButton
import com.voidalliances.app.ui.VisorType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.protocol.AdminAddRareCurrencyCommand
import com.voidalliances.core.protocol.AdminAddResourcesCommand
import com.voidalliances.core.protocol.AdminAdjustTimersCommand
import com.voidalliances.core.protocol.AdminSpawnAnomalyCommand
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Отдельное модальное окно разработчика.
 *
 * Вкладки/секции:
 *  - Ресурсы и время
 *  - Раса
 *  - Спавн событий (разброс, лимит до 5)
 *  - Баланс
 *
 * Окно полностью помещается в экран без обрезки по краям.
 */
@Composable
fun DevMenuDialog(
    game: GameApiService,
    state: com.voidalliances.core.model.GameState,
    selectedPlanetId: String?,
    onDismiss: () -> Unit,
    scope: CoroutineScope,
) {
    val transport = game as? LocalServerTransport
    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("РЕСУРСЫ", "РАСА", "СОБЫТИЯ", "БАЛАНС")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(VisorColors.Void.copy(alpha = 0.96f))
                .safeDrawingPadding()
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center,
        ) {
            val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
            VisorPanel(
                accent = VisorColors.VesperaSecondary,
                containerAlpha = 0.98f,
                consumeClicks = true,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = spec.modalMaxWidth.coerceAtMost(480.dp))
                    .heightIn(max = (maxHeight * 0.90f).coerceAtLeast(240.dp)),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorText("DEV MENU", style = VisorType.title, color = VisorColors.TextPrimary)
                        VisorButton(
                            label = "[ X ]",
                            accent = VisorColors.TextDim,
                            onClick = onDismiss,
                            modifier = Modifier.width(48.dp).height(22.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))

                    // Вкладки
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        tabs.forEachIndexed { idx, title ->
                            VisorButton(
                                label = title,
                                accent = if (selectedTab == idx) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                                onClick = { selectedTab = idx },
                                modifier = Modifier.weight(1f).height(24.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))

                    when (selectedTab) {
                        0 -> DevResourcesTab(state, selectedPlanetId, transport, scope)
                        1 -> DevFactionTab(game, state, scope)
                        2 -> DevSpawnTab(state, transport, scope)
                        3 -> DevBalanceTab()
                    }
                }
            }
        }
    }
}

@Composable
private fun DevResourcesTab(
    state: com.voidalliances.core.model.GameState,
    selectedPlanetId: String?,
    transport: LocalServerTransport?,
    scope: CoroutineScope,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("РЕСУРСЫ И ВРЕМЯ", style = VisorType.micro, color = VisorColors.TextDim)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "+RES",
                accent = VisorColors.VesperaAccent,
                onClick = {
                    val pid = selectedPlanetId
                    scope.launch {
                        runCatching {
                            transport?.submitCommand(
                                AdminAddResourcesCommand(
                                    planetId = pid,
                                    metal = 1000.0,
                                    gas = 1000.0,
                                    crystals = 1000.0,
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.width(64.dp).height(22.dp),
            )
            VisorButton(
                label = "+CUR",
                accent = VisorColors.VesperaAccent,
                onClick = {
                    scope.launch {
                        runCatching {
                            transport?.submitCommand(
                                AdminAddRareCurrencyCommand(
                                    stellarCredits = 100L,
                                    voidCores = 10L,
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.width(64.dp).height(22.dp),
            )
            VisorButton(
                label = "-60S",
                accent = VisorColors.VesperaAccent,
                onClick = {
                    val pid = selectedPlanetId
                    scope.launch {
                        runCatching {
                            transport?.submitCommand(
                                AdminAdjustTimersCommand(
                                    planetId = pid,
                                    deltaMs = -60_000L,
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.width(64.dp).height(22.dp),
            )
            VisorButton(
                label = "RESET",
                accent = VisorColors.VesperaAccent,
                onClick = {
                    val pid = selectedPlanetId
                    scope.launch {
                        runCatching {
                            transport?.submitCommand(
                                AdminAdjustTimersCommand(
                                    planetId = pid,
                                    reset = true,
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.width(64.dp).height(22.dp),
            )
        }
    }
}

@Composable
private fun DevFactionTab(
    game: GameApiService,
    state: com.voidalliances.core.model.GameState,
    scope: CoroutineScope,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("РАСА", style = VisorType.micro, color = VisorColors.TextDim)
        listOf(
            Faction.AEGIS,
            Faction.KRYOS,
            Faction.VESPERA,
        ).forEach { factionOption ->
            VisorButton(
                label = factionOption.shortTag(),
                accent = factionOption.visorAccent(),
                onClick = {
                    scope.launch {
                        runCatching {
                            game.initializeProfile(
                                nickname = if (state.player.nickname.isBlank()) "Commander" else state.player.nickname,
                                faction = factionOption,
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        }
    }
}

@Composable
private fun DevSpawnTab(
    state: com.voidalliances.core.model.GameState,
    transport: LocalServerTransport?,
    scope: CoroutineScope,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("СОБЫТИЕ → СИСТЕМА (разброс, лимит 5)", style = VisorType.micro, color = VisorColors.TextDim)
        val ownPlanet = state.planets.firstOrNull { it.ownerId == state.player.id }
        val systemId = ownPlanet?.systemId
        val spawnOptions: List<Pair<String, com.voidalliances.core.model.AnomalyType?>> =
            listOf("СЛУЧАЙНОЕ" to null) +
                com.voidalliances.core.model.AnomalyType.entries.map { it.displayName to it }
        spawnOptions.forEach { (label, type) ->
            VisorButton(
                label = label,
                accent = VisorColors.VesperaAccent,
                onClick = {
                    scope.launch {
                        runCatching {
                            transport?.submitCommand(
                                AdminSpawnAnomalyCommand(
                                    systemId = systemId,
                                    anomalyType = type,
                                )
                            )
                        }.onFailure { }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(22.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        VisorText("Лимит: до 5 событий в системе", style = VisorType.micro, color = VisorColors.TextDim)
    }
}

@Composable
private fun DevBalanceTab() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("БАЛАНС", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText("Экспорт/импорт баланса через DEV-консоль сервера", style = VisorType.micro, color = VisorColors.TextDim)
    }
}
