package com.voidalliances.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.voidalliances.app.debug.DevLog
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.protocol.AdminAddRareCurrencyCommand
import com.voidalliances.core.protocol.AdminAddResourcesCommand
import com.voidalliances.core.protocol.AdminAdjustTimersCommand
import com.voidalliances.core.protocol.AdminSpawnAnomalyCommand
import com.voidalliances.core.protocol.CommandResult
import com.voidalliances.core.protocol.PlayerCommand
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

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
    state: GameState,
    selectedPlanetId: String?,
    onDismiss: () -> Unit,
    scope: CoroutineScope,
) {
    val transport = game as? LocalServerTransport
    var selectedTab by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    val tabs = listOf("РЕСУРСЫ", "РАСА", "СОБЫТИЯ", "БАЛАНС")

    val targetPlanet = selectedPlanetId
        ?.let { id -> state.planet(id) }
        ?.takeIf { it.ownerId == state.player.id }
        ?: state.planets.firstOrNull { it.ownerId == state.player.id }
    val targetPlanetId = targetPlanet?.id

    fun submitAdmin(actionLabel: String, command: PlayerCommand) {
        if (transport == null) {
            statusIsError = true
            statusMessage = "Локальный DEV-транспорт недоступен"
            DevLog.warn("DevMenu", "$actionLabel: локальный транспорт недоступен")
            return
        }
        scope.launch {
            runCatching { transport.submitCommand(command) }
                .onSuccess { result ->
                    when (result) {
                        is CommandResult.Accepted -> {
                            statusIsError = false
                            statusMessage = actionLabel
                            DevLog.info("DevMenu", actionLabel)
                        }
                        is CommandResult.Rejected -> {
                            statusIsError = true
                            statusMessage = result.message
                            DevLog.warn("DevMenu", "$actionLabel отклонён: ${result.message}")
                        }
                    }
                }
                .onFailure { err ->
                    val msg = err.message ?: "Ошибка команды"
                    statusIsError = true
                    statusMessage = msg
                    DevLog.warn("DevMenu", "$actionLabel ошибка: $msg")
                }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        VisorModalBackdrop(onDismiss = onDismiss) {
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

                // Вкладки закреплены в шапке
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
                statusMessage?.let { msg ->
                    Spacer(Modifier.height(6.dp))
                    VisorText(
                        msg,
                        style = VisorType.micro,
                        color = if (statusIsError) VisorColors.ProgressAttack else VisorColors.VesperaAccent,
                        maxLines = 2,
                    )
                }
                Spacer(Modifier.height(8.dp))

                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    when (selectedTab) {
                        0 -> DevResourcesTab(
                            state = state,
                            targetPlanet = targetPlanet,
                            onAddResources = {
                                submitAdmin(
                                    "+1000 ресурсов (${targetPlanet?.name ?: "все планеты"})",
                                    AdminAddResourcesCommand(
                                        planetId = targetPlanetId,
                                        metal = 1000.0,
                                        gas = 1000.0,
                                        crystals = 1000.0,
                                    ),
                                )
                            },
                            onAddCurrency = {
                                submitAdmin(
                                    "+100 STL / +10 VC",
                                    AdminAddRareCurrencyCommand(
                                        stellarCredits = 100L,
                                        voidCores = 10L,
                                    ),
                                )
                            },
                            onFastForward = {
                                submitAdmin(
                                    "Таймеры ускорены на 60с",
                                    AdminAdjustTimersCommand(
                                        planetId = targetPlanetId,
                                        deltaMs = -60_000L,
                                    ),
                                )
                            },
                            onResetTimers = {
                                submitAdmin(
                                    "Активные таймеры завершены",
                                    AdminAdjustTimersCommand(
                                        planetId = targetPlanetId,
                                        reset = true,
                                    ),
                                )
                            },
                        )
                        1 -> DevFactionTab(
                            state = state,
                            onSelectFaction = { factionOption ->
                                val nick = if (state.player.nickname.isBlank()) "Commander" else state.player.nickname
                                scope.launch {
                                    runCatching {
                                        game.initializeProfile(nickname = nick, faction = factionOption)
                                    }.onSuccess {
                                        statusIsError = false
                                        statusMessage = "Раса переключена: ${factionOption.shortTag()}"
                                        DevLog.info("DevMenu", "Раса переключена: ${factionOption.shortTag()}")
                                    }.onFailure { err ->
                                        val msg = err.message ?: "Не удалось сменить расу"
                                        statusIsError = true
                                        statusMessage = msg
                                        DevLog.warn("DevMenu", "Смена расы ошибка: $msg")
                                    }
                                }
                            },
                        )
                        2 -> DevSpawnTab(
                            state = state,
                            onSpawn = { systemId, type, label ->
                                submitAdmin(
                                    if (type == null) "Событие создано (случайное)" else "Событие создано: $label",
                                    AdminSpawnAnomalyCommand(
                                        systemId = systemId,
                                        anomalyType = type,
                                    ),
                                )
                            },
                        )
                        3 -> DevBalanceTab(
                            game = game,
                            scope = scope,
                            onFeedback = { msg, isError ->
                                statusIsError = isError
                                statusMessage = msg
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DevResourcesTab(
    state: GameState,
    targetPlanet: com.voidalliances.core.model.Planet?,
    onAddResources: () -> Unit,
    onAddCurrency: () -> Unit,
    onFastForward: () -> Unit,
    onResetTimers: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("РЕСУРСЫ И ВРЕМЯ", style = VisorType.micro, color = VisorColors.TextDim)
        if (targetPlanet != null) {
            VisorText(
                "${targetPlanet.name.uppercase(Locale.US)}: " +
                    "${formatAmount(targetPlanet.resources.metal)}M · " +
                    "${formatAmount(targetPlanet.resources.gas)}G · " +
                    "${formatAmount(targetPlanet.resources.crystals)}C",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 2,
            )
        }
        VisorText(
            "ВАЛЮТА: ${state.player.stellarCredits} STL · ${state.player.voidCores} VC",
            style = VisorType.micro,
            color = VisorColors.VoidCores,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "+RES",
                accent = VisorColors.VesperaAccent,
                onClick = onAddResources,
                modifier = Modifier.weight(1f).height(24.dp),
            )
            VisorButton(
                label = "+CUR",
                accent = VisorColors.VesperaAccent,
                onClick = onAddCurrency,
                modifier = Modifier.weight(1f).height(24.dp),
            )
            VisorButton(
                label = "-60S",
                accent = VisorColors.VesperaAccent,
                onClick = onFastForward,
                modifier = Modifier.weight(1f).height(24.dp),
            )
            VisorButton(
                label = "RESET",
                accent = VisorColors.VesperaAccent,
                onClick = onResetTimers,
                modifier = Modifier.weight(1f).height(24.dp),
            )
        }
    }
}

@Composable
private fun DevFactionTab(
    state: GameState,
    onSelectFaction: (Faction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("РАСА (ТЕКУЩАЯ: ${state.player.faction.shortTag()})", style = VisorType.micro, color = VisorColors.TextDim)
        listOf(
            Faction.AEGIS,
            Faction.KRYOS,
            Faction.VESPERA,
        ).forEach { factionOption ->
            val selected = factionOption == state.player.faction
            VisorButton(
                label = if (selected) "✓ ${factionOption.shortTag()}" else factionOption.shortTag(),
                accent = factionOption.visorAccent(),
                onClick = { onSelectFaction(factionOption) },
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        }
    }
}

@Composable
private fun DevSpawnTab(
    state: GameState,
    onSpawn: (String?, AnomalyType?, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val ownPlanet = state.planets.firstOrNull { it.ownerId == state.player.id }
        val systemId = ownPlanet?.systemId
        val activeInSystem = if (systemId != null) {
            state.anomalies.count { it.systemId == systemId && it.isActiveAt(state.serverTimestamp) }
        } else {
            0
        }
        VisorText(
            "СОБЫТИЕ → СИСТЕМА ($activeInSystem / 5)",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
        val spawnOptions: List<Pair<String, AnomalyType?>> =
            listOf("СЛУЧАЙНОЕ" to null) +
                AnomalyType.entries.map { it.displayName to it }
        spawnOptions.forEach { (label, type) ->
            VisorButton(
                label = label,
                accent = VisorColors.VesperaAccent,
                onClick = { onSpawn(systemId, type, label) },
                modifier = Modifier.fillMaxWidth().height(24.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        VisorText("Лимит: до 5 событий в системе", style = VisorType.micro, color = VisorColors.TextDim)
    }
}

@Composable
private fun DevBalanceTab(
    game: GameApiService,
    scope: CoroutineScope,
    onFeedback: (String, Boolean) -> Unit,
) {
    var refreshTick by remember { mutableIntStateOf(0) }
    val currentConfig = remember(refreshTick) {
        BalanceConfig.parseOrNull(game.exportBalance()) ?: BalanceConfig.default()
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("БАЛАНС СЕРВЕРА", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText(
            String.format(
                Locale.US,
                "ДОБЫЧА: M x%.1f · G x%.1f · C x%.1f",
                currentConfig.production.metalMultiplier,
                currentConfig.production.gasMultiplier,
                currentConfig.production.crystalsMultiplier,
            ),
            style = VisorType.micro,
            color = VisorColors.TextPrimary,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(1.0, 2.0, 5.0).forEach { mult ->
                val active = kotlin.math.abs(currentConfig.production.metalMultiplier - mult) < 0.05
                VisorButton(
                    label = "ДОБЫЧА x${mult.toInt()}",
                    accent = if (active) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                    onClick = {
                        val updated = currentConfig.copy(
                            production = currentConfig.production.copy(
                                metalMultiplier = mult,
                                gasMultiplier = mult,
                                crystalsMultiplier = mult,
                            ),
                        )
                        scope.launch {
                            runCatching { game.applyBalance(updated.toJson()) }
                                .onSuccess {
                                    refreshTick++
                                    val msg = "Баланс применён: добыча x${mult.toInt()}"
                                    onFeedback(msg, false)
                                    DevLog.info("DevBalance", msg)
                                }
                                .onFailure { err ->
                                    val msg = err.message ?: "Ошибка применения баланса"
                                    onFeedback(msg, true)
                                    DevLog.warn("DevBalance", msg)
                                }
                        }
                    },
                    modifier = Modifier.weight(1f).height(24.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "СБРОС БАЛАНСА",
                accent = VisorColors.ProgressAttack,
                onClick = {
                    scope.launch {
                        runCatching { game.resetBalance() }
                            .onSuccess {
                                refreshTick++
                                val msg = "Баланс сброшен к дефолту"
                                onFeedback(msg, false)
                                DevLog.info("DevBalance", msg)
                            }
                            .onFailure { err ->
                                val msg = err.message ?: "Ошибка сброса баланса"
                                onFeedback(msg, true)
                                DevLog.warn("DevBalance", msg)
                            }
                    }
                },
                modifier = Modifier.weight(1f).height(24.dp),
            )
            VisorButton(
                label = "ЭКСПОРТ В LOG",
                accent = VisorColors.VesperaSecondary,
                onClick = {
                    val exported = game.exportBalance()
                    if (exported.isBlank()) {
                        onFeedback("Экспорт недоступен", true)
                    } else {
                        DevLog.info(
                            "DevBalance",
                            "M=${currentConfig.production.metalMultiplier}, " +
                                "G=${currentConfig.production.gasMultiplier}, " +
                                "C=${currentConfig.production.crystalsMultiplier} (${exported.length} chars)",
                        )
                        onFeedback("Баланс записан в DEBUG LOG", false)
                    }
                },
                modifier = Modifier.weight(1f).height(24.dp),
            )
        }
    }
}
