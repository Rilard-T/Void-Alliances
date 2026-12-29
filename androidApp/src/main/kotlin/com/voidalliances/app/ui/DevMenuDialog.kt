package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.net.GameApiService
import com.voidalliances.core.protocol.AdminAddRareCurrencyCommand
import com.voidalliances.core.protocol.AdminAddResourcesCommand
import com.voidalliances.core.protocol.AdminAdjustTimersCommand
import com.voidalliances.core.protocol.AdminApplyQaMidgamePresetCommand
import com.voidalliances.core.protocol.AdminSpawnAnomalyCommand
import com.voidalliances.core.protocol.AdminTriggerRaidCommand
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
    accent: Color = VisorColors.VesperaSecondary,
    /** [V24-20] Демо-галактика на 300 систем поверх экрана `ГАЛАКТИКА`. */
    galaxyDemoEnabled: Boolean = false,
    onToggleGalaxyDemo: (Boolean) -> Unit = {},
    /** [V43] Технический `DEBUG LOG` живёт только внутри `DEV MENU`. */
    onOpenDebugLog: (() -> Unit)? = null,
    /** [V41a] Текущий HUD: `true` — новый каркас `V41`, `false` — прежний `LEGACY`. */
    hudChromeV41: Boolean = true,
    onToggleHudChrome: (Boolean) -> Unit = {},
    /** [V44] Универсальный Live-тюнер HUD и 3D. */
    hudTunerEnabled: Boolean = false,
    onToggleHudTuner: (Boolean) -> Unit = {},
) {
    val transport = game as? LocalServerTransport
    var selectedTab by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var actionSeq by remember { mutableIntStateOf(0) }
    val tabs = listOf("РЕСУРСЫ", "РАСА", "СОБЫТИЯ", "БАЛАНС")

    BackHandler(onBack = onDismiss)

    val targetPlanet = selectedPlanetId
        ?.let { id -> state.planet(id) }
        ?.takeIf { it.ownerId == state.player.id }
        ?: state.planets.firstOrNull { it.ownerId == state.player.id }
    val targetPlanetId = targetPlanet?.id

    fun setStatus(message: String, isError: Boolean) {
        actionSeq++
        statusIsError = isError
        statusMessage = "#$actionSeq · $message"
    }

    fun submitAdmin(actionLabel: String, command: PlayerCommand) {
        if (transport == null) {
            setStatus("Локальный DEV-транспорт недоступен", true)
            DevLog.warn("DevMenu", "$actionLabel: локальный транспорт недоступен")
            return
        }
        scope.launch {
            runCatching { transport.submitCommand(command) }
                .onSuccess { result ->
                    when (result) {
                        is CommandResult.Accepted -> {
                            runCatching { game.getPlayerState() }
                            setStatus(actionLabel, false)
                            DevLog.info("DevMenu", actionLabel)
                        }
                        is CommandResult.Rejected -> {
                            setStatus(result.message, true)
                            DevLog.warn("DevMenu", "$actionLabel отклонён: ${result.message}")
                        }
                    }
                }
                .onFailure { err ->
                    val msg = err.message ?: "Ошибка команды"
                    setStatus(msg, true)
                    DevLog.warn("DevMenu", "$actionLabel ошибка: $msg")
                }
        }
    }

    VisorModalBackdrop(
        onDismiss = onDismiss,
        modifier = Modifier.zIndex(35f),
    ) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            fillHeight = true,
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            VisorModalHeader(
                title = "DEV MENU",
                subtitle = "ИНСТРУМЕНТЫ ОТЛАДКИ И БАЛАНСА",
                hudIcon = HudIcons.Wrench,
                onClose = onDismiss,
                accent = accent,
            )
            Spacer(Modifier.height(6.dp))

            // Вкладки закреплены в шапке
            VisorTabStrip(
                tabs = tabs.map { it to null },
                selectedIndex = selectedTab,
                accent = accent,
                onSelect = { selectedTab = it },
                height = 26.dp,
                modifier = Modifier.fillMaxWidth(),
            )
            // [V24-20] Демо-карта живёт только в памяти и не трогает сейв:
            // выключение мгновенно возвращает обычную галактику игрока.
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorChip(
                    label = "Демо 300 систем",
                    selected = galaxyDemoEnabled,
                    accent = VisorColors.VesperaAccent,
                    onClick = { onToggleGalaxyDemo(!galaxyDemoEnabled) },
                )
                VisorText(
                    if (galaxyDemoEnabled) "ВКЛ · ВХОД ЗАБЛОКИРОВАН" else "ВЫКЛ · РЕАЛЬНЫЙ СЕЙВ",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
            }
            // [V41a] Мгновенное переключение каркаса HUD без перезапуска игры.
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText("HUD", style = VisorType.micro, color = VisorColors.TextDim)
                VisorButton(
                    label = "V41",
                    accent = if (hudChromeV41) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                    onClick = { onToggleHudChrome(true) },
                    modifier = Modifier.weight(1f).height(26.dp),
                )
                VisorButton(
                    label = "LEGACY",
                    accent = if (!hudChromeV41) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                    onClick = { onToggleHudChrome(false) },
                    modifier = Modifier.weight(1f).height(26.dp),
                )
            }
            // [V44/V67a/V67c] Live-тюнер, QA-пауза орбит (3D), Термо/FPS монитор и `DEBUG LOG`.
            var orbitsPaused by remember { mutableStateOf(PlanetLightSettings.pauseOrbits3D) }
            var thermalMonitor by remember { mutableStateOf(PlanetLightSettings.showThermalMonitor) }
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorChip(
                    label = "Пауза орбит (3D)",
                    selected = orbitsPaused,
                    accent = VisorColors.AccentPrimary,
                    onClick = {
                        orbitsPaused = !orbitsPaused
                        PlanetLightSettings.pauseOrbits3D = orbitsPaused
                        setStatus(
                            if (orbitsPaused) "Орбиты 3D на паузе" else "Орбиты 3D возобновлены",
                            false,
                        )
                    },
                )
                VisorChip(
                    label = "Термо / FPS монитор",
                    selected = thermalMonitor,
                    accent = VisorColors.AccentHighlight,
                    onClick = {
                        thermalMonitor = !thermalMonitor
                        PlanetLightSettings.setShowThermalMonitor(thermalMonitor)
                        setStatus(
                            if (thermalMonitor) "Термо / FPS монитор включён" else "Термо / FPS монитор выключен",
                            false,
                        )
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorSecondaryButton(
                    label = if (hudTunerEnabled) "TUNER · ВКЛ" else "TUNER · ВЫКЛ",
                    accent = if (hudTunerEnabled) VisorColors.AccentHighlight else VisorColors.AccentPrimary,
                    onClick = { onToggleHudTuner(!hudTunerEnabled) },
                    modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                )
                if (onOpenDebugLog != null) {
                    VisorSecondaryButton(
                        label = "DEBUG LOG",
                        accent = VisorColors.AccentPrimary,
                        onClick = onOpenDebugLog,
                        modifier = Modifier.weight(1f).heightIn(min = 30.dp),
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
                    .scrollEdgeFade()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 14.dp),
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
                                "+10 VC",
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
                        onApplyQaMidgame = {
                            val homePlanet = state.planets.firstOrNull {
                                it.ownerId == state.player.id &&
                                    it.systemId == state.homeSystemIdOf(state.player.id)
                            } ?: targetPlanet
                            submitAdmin(
                                "QA Мидгейм: ШТАБ 4 + 3 записи верфи (${homePlanet?.name ?: "дом"})",
                                AdminApplyQaMidgamePresetCommand(
                                    planetId = homePlanet?.id,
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
                                    setStatus("Раса переключена: ${factionOption.shortTag()}", false)
                                    DevLog.info("DevMenu", "Раса переключена: ${factionOption.shortTag()}")
                                }.onFailure { err ->
                                    val msg = err.message ?: "Не удалось сменить расу"
                                    setStatus(msg, true)
                                    DevLog.warn("DevMenu", "Смена расы ошибка: $msg")
                                }
                            }
                        },
                    )
                    2 -> DevSpawnTab(
                        state = state,
                        selectedPlanetId = selectedPlanetId,
                        onSpawn = { systemId, type, label ->
                            submitAdmin(
                                if (type == null) "Событие создано (случайное)" else "Событие создано: $label",
                                AdminSpawnAnomalyCommand(
                                    systemId = systemId,
                                    anomalyType = type,
                                ),
                            )
                        },
                        onTriggerRaid = { planetId, planetName, delayMs ->
                            val delayLabel = if (delayMs == 0L) "мгновенно" else "через ${formatDuration(delayMs)}"
                            submitAdmin(
                                "Налёт на $planetName ($delayLabel)",
                                AdminTriggerRaidCommand(
                                    planetId = planetId,
                                    arrivalDelayMs = delayMs,
                                ),
                            )
                        },
                    )
                    3 -> DevBalanceTab(
                        game = game,
                        state = state,
                        scope = scope,
                        onFeedback = { msg, isError ->
                            setStatus(msg, isError)
                        },
                    )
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
    onApplyQaMidgame: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("РЕСУРСЫ И ВРЕМЯ", style = VisorType.micro, color = VisorColors.TextDim)
        if (targetPlanet != null) {
            VisorText(
                "${targetPlanet.name.uppercase(Locale.US)}: " +
                    "${formatAmount(targetPlanet.resources.metal)} MTL · " +
                    "${formatAmount(targetPlanet.resources.gas)} GAS · " +
                    "${formatAmount(targetPlanet.resources.crystals)} CRY",
                style = VisorType.micro,
                color = VisorColors.TextPrimary,
                maxLines = 2,
            )
        }
        VisorText(
            // [V33-15] Инвариант ресурсов: только MTL / GAS / CRY и VC.
            // Легаси-поле `stellarCredits` в интерфейсе не показываем.
            "ВАЛЮТА: ${state.player.voidCores} VC",
            style = VisorType.micro,
            color = VisorColors.VoidCores,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            VisorButton(
                label = "+RES",
                accent = VisorColors.VesperaAccent,
                onClick = onAddResources,
                modifier = Modifier.weight(1f).height(30.dp),
            )
            VisorButton(
                label = "+CUR",
                accent = VisorColors.VesperaAccent,
                onClick = onAddCurrency,
                modifier = Modifier.weight(1f).height(30.dp),
            )
            VisorButton(
                label = "-60S",
                accent = VisorColors.VesperaAccent,
                onClick = onFastForward,
                modifier = Modifier.weight(1f).height(30.dp),
            )
            VisorButton(
                label = "RESET",
                accent = VisorColors.VesperaAccent,
                onClick = onResetTimers,
                modifier = Modifier.weight(1f).height(30.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText("QA-ПРЕСЕТЫ (ТОЛЬКО ТЕСТОВЫЙ СЕЙВ)", style = VisorType.micro, color = VisorColors.TextDim)
        VisorButton(
            label = "QA: МИДГЕЙМ (ШТАБ 4 + ВЕРФЬ)",
            accent = VisorColors.AccentHighlight,
            onClick = onApplyQaMidgame,
            modifier = Modifier.fillMaxWidth().height(30.dp),
        )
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
            Faction.XYLAR,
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
    selectedPlanetId: String?,
    onSpawn: (String?, AnomalyType?, String) -> Unit,
    onTriggerRaid: (String, String, Long) -> Unit,
) {
    val ownedPlanets = state.ownedPlanets()
    var raidPlanetId by remember(selectedPlanetId, ownedPlanets.map { it.id }) {
        mutableStateOf(
            ownedPlanets.firstOrNull { it.id == selectedPlanetId }?.id
                ?: ownedPlanets.firstOrNull()?.id,
        )
    }
    var planetSelectorExpanded by remember { mutableStateOf(false) }
    var raidDelayMs by remember { mutableLongStateOf(30_000L) }
    val selectedRaidPlanet = ownedPlanets.firstOrNull { it.id == raidPlanetId } ?: ownedPlanets.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("ВЫЗОВ НАЛЁТА ПИРАТОВ", style = VisorType.micro, color = VisorColors.PirateRaid)
        if (selectedRaidPlanet == null) {
            VisorText("НЕТ СВОИХ ПЛАНЕТ ДЛЯ НАЛЁТА", style = VisorType.micro, color = VisorColors.TextDim)
        } else {
            val sysName = state.system(selectedRaidPlanet.systemId)?.name ?: selectedRaidPlanet.systemId
            VisorButton(
                label = "${selectedRaidPlanet.name.uppercase(Locale.US)} · ${sysName.uppercase(Locale.US)} · ШТАБ ${selectedRaidPlanet.hqLevel} " +
                    if (planetSelectorExpanded) "▴" else "▾",
                accent = VisorColors.PirateRaid,
                onClick = { planetSelectorExpanded = !planetSelectorExpanded },
                modifier = Modifier.fillMaxWidth().height(26.dp),
            )
            if (planetSelectorExpanded) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(VisorColors.Void.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
                        .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ownedPlanets.forEach { colony ->
                        val active = colony.id == selectedRaidPlanet.id
                        val colonySys = state.system(colony.systemId)?.name ?: colony.systemId
                        VisorButton(
                            label = (if (active) "✓ " else "") +
                                "${colony.name.uppercase(Locale.US)} · ${colonySys.uppercase(Locale.US)} · ШТАБ ${colony.hqLevel}",
                            accent = if (active) VisorColors.PirateRaid else VisorColors.TextDim,
                            onClick = {
                                raidPlanetId = colony.id
                                planetSelectorExpanded = false
                            },
                            modifier = Modifier.fillMaxWidth().height(22.dp),
                        )
                    }
                }
            }
            VisorText("ТАЙМЕР ДО ПРИБЫТИЯ НАЛЁТА", style = VisorType.micro, color = VisorColors.TextDim)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    "15С" to 15_000L,
                    "30С" to 30_000L,
                    "60С" to 60_000L,
                    "3М" to 180_000L,
                    "10М" to 600_000L,
                ).forEach { (label, delay) ->
                    val active = raidDelayMs == delay
                    VisorButton(
                        label = label,
                        accent = if (active) VisorColors.PirateRaid else VisorColors.AegisAccent,
                        onClick = { raidDelayMs = delay },
                        modifier = Modifier.weight(1f).height(24.dp),
                    )
                }
            }
            VisorButton(
                label = "ЗАПУСТИТЬ НАЛЁТ (${formatDuration(raidDelayMs)})",
                accent = VisorColors.PirateRaid,
                onClick = { onTriggerRaid(selectedRaidPlanet.id, selectedRaidPlanet.name, raidDelayMs) },
                modifier = Modifier.fillMaxWidth().height(28.dp),
            )
            if (state.activeRaids.isNotEmpty()) {
                val pendingText = state.activeRaids.joinToString(" · ") { raid ->
                    val name = state.planet(raid.targetPlanetId)?.name ?: raid.targetPlanetId
                    val rem = (raid.arrivesAt - state.serverTimestamp).coerceAtLeast(0L)
                    "${name.uppercase(Locale.US)} ${formatDuration(rem)}"
                }
                VisorText("АКТИВНЫЕ НАЛЁТЫ: $pendingText", style = VisorType.micro, color = VisorColors.PirateRaid, maxLines = 2)
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))

        val ownPlanet = state.planets.firstOrNull { it.ownerId == state.player.id }
        val systemId = ownPlanet?.systemId
        val maxEvents = state.balanceConfig.events.maxActivePerSystem
        val activeInSystem = if (systemId != null) {
            state.anomalies.count { it.systemId == systemId && it.isActiveAt(state.serverTimestamp) }
        } else {
            0
        }
        VisorText(
            "СОБЫТИЕ → СИСТЕМА ($activeInSystem / $maxEvents)",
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
        VisorText("Лимит: до $maxEvents событий в системе", style = VisorType.micro, color = VisorColors.TextDim)
    }
}

@Composable
private fun DevBalanceTab(
    game: GameApiService,
    state: GameState,
    scope: CoroutineScope,
    onFeedback: (String, Boolean) -> Unit,
) {
    val currentConfig = state.balanceConfig
    fun applyUpdatedConfig(updated: BalanceConfig, successMsg: String) {
        scope.launch {
            runCatching { game.applyBalance(updated.toJson()) }
                .onSuccess {
                    runCatching { game.getPlayerState() }
                    onFeedback(successMsg, false)
                    DevLog.info("DevBalance", successMsg)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Ошибка применения баланса"
                    onFeedback(msg, true)
                    DevLog.warn("DevBalance", msg)
                }
        }
    }
    // Потолки уровней меняются как пресетами, так и шагом ±1 в коридоре 1..30.
    fun applyLevelCaps(hqCap: Int = currentConfig.levels.hqCap(), buildingCap: Int = currentConfig.levels.buildingCap()) {
        val base = BalanceConfig.parseOrNull(game.exportBalance()) ?: currentConfig
        val updated = base.copy(
            levels = base.levels.copy(
                maxHqLevel = hqCap.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL),
                maxBuildingLevel = buildingCap.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL),
            ),
        )
        applyUpdatedConfig(
            updated,
            "Потолки уровней: ШТАБ ${updated.levels.hqCap()} · ЗДАНИЯ ${updated.levels.buildingCap()}",
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VisorText("БАЛАНС СЕРВЕРА", style = VisorType.micro, color = VisorColors.TextDim)
        VisorText(
            String.format(
                Locale.US,
                "ДОБЫЧА: MTL x%.1f · GAS x%.1f · CRY x%.1f",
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
                        val base = BalanceConfig.parseOrNull(game.exportBalance()) ?: currentConfig
                        val updated = base.copy(
                            production = base.production.copy(
                                metalMultiplier = mult,
                                gasMultiplier = mult,
                                crystalsMultiplier = mult,
                            ),
                        )
                        applyUpdatedConfig(updated, "Баланс применён: добыча x${mult.toInt()}")
                    },
                    modifier = Modifier.weight(1f).height(28.dp),
                )
            }
        }
        VisorText(
            "ПОТОЛКИ УРОВНЕЙ: ШТАБ ${currentConfig.levels.hqCap()} · ЗДАНИЯ ${currentConfig.levels.buildingCap()} " +
                "(МАКС ${BuildingType.MAX_BUILDING_LEVEL})",
            style = VisorType.micro,
            color = VisorColors.TextPrimary,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(10, 15, 20).forEach { hqCap ->
                val active = currentConfig.levels.hqCap() == hqCap
                VisorButton(
                    label = "ШТАБ $hqCap",
                    accent = if (active) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                    onClick = {
                        val base = BalanceConfig.parseOrNull(game.exportBalance()) ?: currentConfig
                        val updated = base.copy(
                            levels = base.levels.copy(maxHqLevel = hqCap),
                        )
                        applyUpdatedConfig(updated, "Потолок штаба: $hqCap")
                    },
                    modifier = Modifier.weight(1f).height(26.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(8, 12, 16).forEach { buildingCap ->
                val active = currentConfig.levels.buildingCap() == buildingCap
                VisorButton(
                    label = "ЗДАНИЯ $buildingCap",
                    accent = if (active) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                    onClick = {
                        val base = BalanceConfig.parseOrNull(game.exportBalance()) ?: currentConfig
                        val updated = base.copy(
                            levels = base.levels.copy(maxBuildingLevel = buildingCap),
                        )
                        applyUpdatedConfig(updated, "Потолок зданий: $buildingCap")
                    },
                    modifier = Modifier.weight(1f).height(26.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val hqCap = currentConfig.levels.hqCap()
            val buildingCap = currentConfig.levels.buildingCap()
            VisorButton(
                label = "ШТАБ -1",
                enabled = hqCap > 1,
                onClick = { applyLevelCaps(hqCap = hqCap - 1) },
                modifier = Modifier.weight(1f).height(26.dp),
            )
            VisorButton(
                label = "ШТАБ +1",
                enabled = hqCap < BuildingType.MAX_BUILDING_LEVEL,
                onClick = { applyLevelCaps(hqCap = hqCap + 1) },
                modifier = Modifier.weight(1f).height(26.dp),
            )
            VisorButton(
                label = "ЗДАНИЯ -1",
                enabled = buildingCap > 1,
                onClick = { applyLevelCaps(buildingCap = buildingCap - 1) },
                modifier = Modifier.weight(1f).height(26.dp),
            )
            VisorButton(
                label = "ЗДАНИЯ +1",
                enabled = buildingCap < BuildingType.MAX_BUILDING_LEVEL,
                onClick = { applyLevelCaps(buildingCap = buildingCap + 1) },
                modifier = Modifier.weight(1f).height(26.dp),
            )
        }
        VisorText(
            "ЛИМИТ ФЛАГМАНОВ (БАЗА): ${currentConfig.flagship.maxFlagshipsBase} (ПОТОЛОК ${currentConfig.flagship.maxFlagshipsAbsolute})",
            style = VisorType.micro,
            color = VisorColors.TextPrimary,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(1, 2, 4).forEach { baseCap ->
                val active = currentConfig.flagship.maxFlagshipsBase == baseCap
                VisorButton(
                    label = "ФЛАГМ. $baseCap",
                    accent = if (active) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                    onClick = {
                        val base = BalanceConfig.parseOrNull(game.exportBalance()) ?: currentConfig
                        val updated = base.copy(
                            flagship = base.flagship.copy(
                                maxFlagshipsBase = baseCap,
                                maxFlagshipsAbsolute = maxOf(base.flagship.maxFlagshipsAbsolute, baseCap),
                            ),
                        )
                        applyUpdatedConfig(updated, "База лимита флагманов: $baseCap")
                    },
                    modifier = Modifier.weight(1f).height(26.dp),
                )
            }
        }
        VisorText(
            "ЛИМИТ УЧАСТНИКОВ АЛЬЯНСА: ${currentConfig.allianceAi.maxMembers}",
            style = VisorType.micro,
            color = VisorColors.TextPrimary,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(4, 12, 24).forEach { maxMembers ->
                val active = currentConfig.allianceAi.maxMembers == maxMembers
                VisorButton(
                    label = "АЛЬЯНС $maxMembers",
                    accent = if (active) VisorColors.VesperaAccent else VisorColors.AegisAccent,
                    onClick = {
                        val base = BalanceConfig.parseOrNull(game.exportBalance()) ?: currentConfig
                        val updated = base.copy(
                            allianceAi = base.allianceAi.copy(maxMembers = maxMembers),
                        )
                        applyUpdatedConfig(updated, "Лимит участников альянса: $maxMembers")
                    },
                    modifier = Modifier.weight(1f).height(26.dp),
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
                                runCatching { game.getPlayerState() }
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
                modifier = Modifier.weight(1f).height(28.dp),
            )
            VisorButton(
                label = "ЭКСПОРТ В LOG",
                accent = VisorColors.VesperaSecondary,
                onClick = {
                    val exported = game.exportBalance()
                    if (exported.isBlank()) {
                        onFeedback("Экспорт недоступен", true)
                    } else {
                        val parsed = BalanceConfig.parseOrNull(exported) ?: currentConfig
                        DevLog.info(
                            "DevBalance",
                            "MTL=${parsed.production.metalMultiplier}, " +
                                "GAS=${parsed.production.gasMultiplier}, " +
                                "CRY=${parsed.production.crystalsMultiplier}, " +
                                "flagBase=${parsed.flagship.maxFlagshipsBase}, " +
                                "allianceMax=${parsed.allianceAi.maxMembers}, " +
                                "lvlHq=${parsed.levels.hqCap()}, lvlBuilding=${parsed.levels.buildingCap()} " +
                                "(${exported.length} chars)",
                        )
                        onFeedback("Баланс записан в DEBUG LOG", false)
                    }
                },
                modifier = Modifier.weight(1f).height(28.dp),
            )
        }
    }
}
