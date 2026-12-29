package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import com.voidalliances.core.contracts.BrokerStanding
import com.voidalliances.core.contracts.ContractKind
import com.voidalliances.core.contracts.ContractResource
import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.contracts.NpcBroker
import com.voidalliances.core.contracts.NpcContract
import com.voidalliances.core.contracts.NpcContractBoard
import com.voidalliances.core.economy.DailyContracts
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.DailyContractBoard
import com.voidalliances.core.model.DailyTask
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import java.util.Locale

/**
 * Панель «КОНТРАКТЫ»: три NPC-связных (Aegis Union, Vespera Pact,
 * Xylar Hive), их репутация, слоты предложений и поставки со склада
 * выбранной колонии.
 *
 * Экран компактный: вкладки видов, одна строка окна обновления, узкие
 * раскрывающиеся карточки. Все действия уходят на сервер, который сам
 * проверяет сроки, кулдауны, цену ускорения и наличие ресурса.
 */
@Composable
fun ContractsScreen(
    state: GameState,
    accent: Color,
    now: Long = state.serverTimestamp,
    onAccept: (contractId: String, planetId: String) -> Unit = { _, _ -> },
    onDeliver: (contractId: String, planetId: String) -> Unit = { _, _ -> },
    onDecline: (contractId: String) -> Unit = {},
    onReplace: (contractId: String) -> Unit = {},
    onSpeedUpRefresh: () -> Unit = {},
    onClaimDailyTask: (taskId: String, planetId: String) -> Unit = { _, _ -> },
    onClaimDailySeriesBonus: (planetId: String) -> Unit = {},
    initialTab: Int? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val board = state.contracts
    val dailyBoard = state.dailyContractBoard
    val readyDailyCount = dailyBoard.tasks.count { it.isCompleted && !it.claimed } +
        if (dailyBoard.canClaimSeriesBonus) 1 else 0
    val dayDurationMs = state.balanceConfig.dailyContracts.dayDurationMs.coerceAtLeast(1L)
    val ownedPlanets = remember(state.player.id, state.planets) {
        state.planets.filter { it.ownerId == state.player.id }
    }
    var sectionTab by remember(initialTab) {
        mutableStateOf((initialTab ?: 0).coerceIn(0, 1))
    }
    var brokerIndex by remember { mutableStateOf(0) }
    var planetId by remember(ownedPlanets.map { it.id }) {
        mutableStateOf(ownedPlanets.firstOrNull()?.id)
    }
    var declineTarget by remember { mutableStateOf<NpcContract?>(null) }
    // [V62e-5a] Короткая подпись причины при тапе по недоступной кнопке.
    var actionNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(actionNotice) {
        if (actionNotice != null) {
            delay(2_400L)
            actionNotice = null
        }
    }
    val selectedPlanet: Planet? = ownedPlanets.firstOrNull { it.id == planetId } ?: ownedPlanets.firstOrNull()
    val broker = NpcBroker.ordered()[brokerIndex.coerceIn(0, NpcBroker.ordered().lastIndex)]
    val standing = board.standingFor(broker)
    val brokerColor = brokerColor(broker)
    val offers = board.offers.filter { it.broker == broker }
    var expandedId by remember(broker) {
        mutableStateOf(
            offers.firstOrNull { it.status == com.voidalliances.core.contracts.ContractStatus.ACTIVE }?.id
                ?: offers.firstOrNull()?.id,
        )
    }

    BackHandler(onBack = onClose)

    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            fillHeight = true,
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_large,
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .fillMaxHeight(visorModalHeightFraction()),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // [CT-01] Сводка активного контракта всегда строится из живого
                // стейта: человекочитаемое название, без сырого `contract.id`.
                val activeContract = board.offers.firstOrNull {
                    it.status == com.voidalliances.core.contracts.ContractStatus.ACTIVE
                }
                val activeSummary = if (activeContract != null) {
                    "АКТИВ: " + shortLabel(
                        contractDisplayTitle(activeContract).ifBlank { activeContract.kind.displayName },
                        18,
                    )
                } else {
                    "АКТИВ: НЕТ"
                }
                val headerSubtitle = if (sectionTab == 0) {
                    val threshold = (dailyBoard.seriesThreshold.takeIf { it > 0 } ?: state.balanceConfig.dailyContracts.seriesThreshold).coerceAtLeast(1)
                    val bonusVc = if (dailyBoard.tasks.isNotEmpty()) {
                        dailyBoard.seriesBonusVoidCores
                    } else {
                        state.balanceConfig.dailyContracts.seriesBonusVoidCores
                    }
                    "Серия ${dailyBoard.completedCount}/$threshold (приз +$bonusVc VC) · обновление через " +
                        dailyResetCountdownLabel(now, state.balanceConfig, dayDurationMs)
                } else {
                    "Репутация ${standing.reputation} · доверие ${standing.trustTier}/5" +
                        standingCooldownSuffix(standing, now) + " · $activeSummary"
                }
                VisorModalHeader(
                    title = "КОНТРАКТЫ",
                    subtitle = headerSubtitle,
                    hudIcon = HudIcons.Tasks,
                    onClose = onClose,
                    accent = VisorColors.AccentPrimary,
                )

                // Верхний переключатель вкладок: ЕЖЕДНЕВНЫЕ | ФРАКЦИОННЫЕ.
                val dailyTabLabel = if (readyDailyCount > 0) "ЕЖЕДНЕВНЫЕ · $readyDailyCount" else "ЕЖЕДНЕВНЫЕ"
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorTab(
                        label = dailyTabLabel,
                        selected = sectionTab == 0,
                        onClick = { sectionTab = 0 },
                        accent = VisorColors.AccentPrimary,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                    VisorTab(
                        label = "ФРАКЦИОННЫЕ",
                        selected = sectionTab == 1,
                        onClick = { sectionTab = 1 },
                        accent = VisorColors.AccentPrimary,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 24.dp),
                    )
                }

                val targetContracts = expandedId
                    ?.let { id -> offers.firstOrNull { it.id == id }?.let(::listOf) }
                    ?: offers.ifEmpty { listOfNotNull(activeContract) }

                // Закреплённая строка выбора колонии-склада для обеих вкладок.
                if (ownedPlanets.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorText("СКЛАД:", style = VisorType.micro, color = VisorColors.TextSecondary)
                        Row(
                            Modifier
                                .weight(1f)
                                .clipToBounds()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ownedPlanets.forEach { planet ->
                                val dotActive = if (sectionTab == 0) {
                                    planet.id == selectedPlanet?.id
                                } else {
                                    targetContracts.any { contract ->
                                        contract.remainingAmount > 0 &&
                                            planet.resources.amountOf(contract.resource) >= contract.remainingAmount
                                    }
                                }
                                VisorChip(
                                    label = planet.name.uppercase(Locale.US),
                                    selected = planet.id == selectedPlanet?.id,
                                    accent = VisorColors.AccentPrimary,
                                    leading = {
                                        Box(
                                            Modifier
                                                .size(6.dp)
                                                .background(
                                                    if (dotActive) VisorColors.AccentHighlight else VisorColors.TextSecondary.copy(alpha = 0.45f),
                                                    CircleShape,
                                                ),
                                        )
                                    },
                                    onClick = { planetId = planet.id },
                                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                                    modifier = Modifier.heightIn(min = 24.dp),
                                )
                            }
                        }
                    }
                }

                if (sectionTab == 0) {
                    val sortedDailyTasks = remember(dailyBoard.tasks) {
                        dailyBoard.tasks.sortedBy { task ->
                            when {
                                task.isCompleted && !task.claimed -> 0
                                !task.isCompleted -> 1
                                else -> 2
                            }
                        }
                    }
                    val targetPlanetId = selectedPlanet?.id.orEmpty()
                    LazyColumn(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .scrollEdgeFade(),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        item(key = "daily_series") {
                            DailySeriesCard(
                                board = dailyBoard,
                                dailyRules = state.balanceConfig.dailyContracts,
                                countdownLabel = dailyResetCountdownLabel(now, state.balanceConfig, dayDurationMs),
                                onClaimBonus = { onClaimDailySeriesBonus(targetPlanetId) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (sortedDailyTasks.isEmpty()) {
                            item(key = "daily_empty") {
                                VisorText(
                                    "Ежедневные задачи обновляются…",
                                    style = VisorType.micro,
                                    color = VisorColors.TextDim,
                                    maxLines = 2,
                                )
                            }
                        }
                        items(sortedDailyTasks, key = { it.id }) { task ->
                            DailyTaskCard(
                                task = task,
                                onClaim = { onClaimDailyTask(task.id, targetPlanetId) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    // Вкладки фракций.
                    VisorTabStrip(
                        tabs = NpcBroker.ordered().map { brokerTabLabel(it) to brokerColor(it) },
                        selectedIndex = brokerIndex,
                        accent = accent,
                        onSelect = { brokerIndex = it },
                        height = 22.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Строка 2: ресурсы выбранной колонии + таймер и ускорение обновления окна.
                    val refreshRemaining = Contracts.refreshRemainingMs(board, now)
                    val refreshCost = Contracts.refreshCost(board)
                    val anyBrokerFree = Contracts.canSpeedUp(board, now)
                    val windowOpen = refreshRemaining <= 0L
                    VisorStatWell(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        if (selectedPlanet != null) {
                            HudGlyph(HudIcons.Box, 12.dp, HudColors.Accent)
                            Row(
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HudStatTag(HudIcons.Metal, formatAmount(selectedPlanet.resources.metal), textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Fuel, formatAmount(selectedPlanet.resources.gas), textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Crystal, formatAmount(selectedPlanet.resources.crystals), textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Core, "${state.player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                            }
                        } else {
                            Box(Modifier.weight(1f))
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HudGlyph(
                                icon = HudIcons.Bolt,
                                size = 12.dp,
                                tint = if (windowOpen) HudColors.Accent else HudColors.TextSecondary,
                            )
                            VisorText(
                                when {
                                    windowOpen -> "ОБН. ОТКРЫТО"
                                    !anyBrokerFree -> "ОБН. ${durationLabel(refreshRemaining)} · КД"
                                    else -> "ОБН. ${durationLabel(refreshRemaining)}"
                                },
                                style = VisorType.micro,
                                color = if (windowOpen) VisorColors.AccentHighlight else VisorColors.TextSecondary,
                                maxLines = 1,
                            )
                            if (!windowOpen && anyBrokerFree) {
                                VisorSecondaryButton(
                                    label = "$refreshCost VC",
                                    accent = VisorColors.AccentPrimary,
                                    enabled = state.player.voidCores >= refreshCost,
                                    leading = { HudGlyph(HudIcons.Core, 11.dp, VisorColors.VoidCores) },
                                    onClick = onSpeedUpRefresh,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 22.dp),
                                )
                            }
                        }
                    }

                    LazyColumn(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .scrollEdgeFade(),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (offers.isEmpty()) {
                            item(key = "empty") {
                                VisorText(
                                    when {
                                        refreshRemaining > 0L ->
                                            "Новые контракты появятся через ${durationLabel(refreshRemaining)} — или обновите окно за $refreshCost VC"
                                        standing.cooldownUntil > now ->
                                            "Слот свободен: связной на паузе ещё ${timeLabel(standing.cooldownUntil, now)}"
                                        else -> "Нет активных предложений — обновите окно связного за VC"
                                    },
                                    style = VisorType.micro,
                                    color = VisorColors.TextDim,
                                    maxLines = 3,
                                )
                            }
                        }

                        items(offers, key = { it.id }) { contract ->
                            // [V62e-5a] Снят узкий кап 560 dp: карточки равномерно
                            // заполняют 100% ширины модалки; ограничена только
                            // ширина блока кнопок действий справа.
                            ContractCard(
                                contract = contract,
                                accent = brokerColor(contract.broker),
                                now = now,
                                planet = selectedPlanet,
                                standing = board.standingFor(contract.broker),
                                expanded = expandedId == contract.id,
                                onToggle = {
                                    expandedId = if (expandedId == contract.id) null else contract.id
                                },
                                onAccept = {
                                    val planet = selectedPlanet
                                    if (planet != null) onAccept(contract.id, planet.id)
                                },
                                onDeliver = {
                                    val planet = selectedPlanet
                                    if (planet != null) onDeliver(contract.id, planet.id)
                                },
                                onReplace = { onReplace(contract.id) },
                                onDeclineRequest = { declineTarget = contract },
                                onBlockedAction = { reason -> actionNotice = reason },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        // Отказ подтверждается поверх панели: встроенный в раскрытую карточку
        // блок уходил за нижний край списка, а строка «доставленные ресурсы не
        // вернутся» обрезалась многоточием при шрифте 1.3×.
        declineTarget?.let { target ->
            DeclineConfirmCard(
                contract = target,
                cooldownLabel = standingCooldownLabel(board.standingFor(target.broker), now),
                onConfirm = {
                    declineTarget = null
                    onDecline(target.id)
                },
                onCancel = { declineTarget = null },
            )
        }
        actionNotice?.let { notice ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp)
                    .zIndex(6f),
            ) {
                VisorToast(message = notice, tone = VisorColors.Warning, prefix = "НЕДОСТУПНО")
            }
        }
    }
}

/**
 * Демо-состояние для `@Preview`: две колонии с разными складами, 48 VC и
 * доска, сгенерированная тем же детерминированным [Contracts.initial], что
 * и на сервере, поэтому в превью видны настоящие предложения связных.
 */
private fun previewContractsState(now: Long = 1_700_000_000_000L): GameState {
    val player = PlayerProfile(
        id = "p1",
        nickname = "COMMANDER",
        faction = Faction.AEGIS,
        voidCores = 48,
    )
    val home = Planet(
        id = "pl_1",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        resources = Resources(metal = 12_400.0, gas = 6_200.0, crystals = 1_850.0),
        orbit = 1,
    )
    val outpost = Planet(
        id = "pl_2",
        systemId = "sys_1",
        ownerId = "p1",
        name = "Vesta Outpost",
        biome = Biome.ICE,
        resources = Resources(metal = 900.0, gas = 120.0, crystals = 40.0),
        orbit = 2,
    )
    return GameState(
        player = player,
        planets = listOf(home, outpost),
        serverTimestamp = now,
        contracts = Contracts.initial(seed = 42L, now = now),
        dailyContractBoard = previewDailyBoard(now),
    )
}

private fun previewDailyBoard(now: Long): DailyContractBoard {
    val dayIndex = DailyContracts.dayIndexFor(now)
    return DailyContractBoard(
        dayIndex = dayIndex,
        tasks = listOf(
            DailyTask(
                id = "daily_${dayIndex}_upgrade_building",
                kind = DailyTaskKind.UPGRADE_BUILDING,
                title = "Развитие колонии",
                description = "Начните постройку или улучшение здания.",
                target = 1,
                progress = 1,
                rewardResources = Resources(metal = 1_400.0, gas = 750.0, crystals = 0.0),
                rewardVoidCores = 1,
                claimed = false,
            ),
            DailyTask(
                id = "daily_${dayIndex}_build_ships",
                kind = DailyTaskKind.BUILD_SHIPS,
                title = "Пополнение флота",
                description = "Закажите 3 корабля на Верфи.",
                target = 3,
                progress = 1,
                rewardResources = Resources(metal = 1_800.0, gas = 900.0, crystals = 320.0),
                rewardVoidCores = 1,
                claimed = false,
            ),
            DailyTask(
                id = "daily_${dayIndex}_dispatch_fleet",
                kind = DailyTaskKind.DISPATCH_FLEET,
                title = "Вылет эскадры",
                description = "Отправьте флот на задания 2 раза.",
                target = 2,
                progress = 0,
                rewardResources = Resources(metal = 1_100.0, gas = 600.0, crystals = 240.0),
                rewardVoidCores = 0,
                claimed = false,
            ),
            DailyTask(
                id = "daily_${dayIndex}_complete_operation",
                kind = DailyTaskKind.COMPLETE_OPERATION,
                title = "Боевая операция",
                description = "Завершите операцию у аномалии или бой.",
                target = 1,
                progress = 1,
                rewardResources = Resources(metal = 1_600.0, gas = 820.0, crystals = 280.0),
                rewardVoidCores = 0,
                claimed = true,
            ),
        ),
        seriesThreshold = 3,
        seriesBonusResources = Resources(metal = 4_200.0, gas = 2_100.0, crystals = 850.0),
        seriesBonusVoidCores = 3,
        seriesBonusClaimed = false,
    )
}

/** Панель ежедневных контрактов на экране 800×360 (1.0× шрифт). */
@Preview(name = "Daily Contracts 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewDailyContracts800x360() {
    val state = remember { previewContractsState() }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        ContractsScreen(state = state, accent = VisorColors.AegisAccent, initialTab = 0, onClose = {})
    }
}

/** Панель ежедневных контрактов на экране 800×360 при шрифте 1.3×. */
@Preview(
    name = "Daily Contracts 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewDailyContractsLargeFont800x360() {
    val state = remember { previewContractsState() }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        ContractsScreen(state = state, accent = VisorColors.AegisAccent, initialTab = 0, onClose = {})
    }
}

/** Панель фракционных контрактов на типичном ландшафтном экране 800×360. */
@Preview(name = "Contracts 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewContracts800x360() {
    val state = remember { previewContractsState() }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        ContractsScreen(state = state, accent = VisorColors.AegisAccent, initialTab = 1, onClose = {})
    }
}

/** Тот же экран при системном шрифте 1.3×: проверка переносов и высоты строк. */
@Preview(
    name = "Contracts 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewContractsLargeFont800x360() {
    val state = remember { previewContractsState() }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        ContractsScreen(state = state, accent = VisorColors.AegisAccent, initialTab = 1, onClose = {})
    }
}

/** Раскрытая карточка контракта с условиями, наградой и действиями. */
@Preview(
    name = "Contract Card Expanded 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewContractCardExpanded800x360() {
    val state = remember { previewContractsState() }
    val offer = state.contracts.offers.first()
    Box(Modifier.fillMaxSize().background(VisorColors.Void).padding(12.dp)) {
        ContractCard(
            contract = offer.copy(deliveredAmount = offer.requiredAmount / 3),
            accent = brokerColor(offer.broker),
            now = state.serverTimestamp,
            planet = state.planets.first(),
            expanded = true,
            onToggle = {},
            onAccept = {},
            onDeliver = {},
            onReplace = {},
            onDeclineRequest = {},
        )
    }
}

/** Предупреждение об отказе поверх панели: текст не должен обрезаться. */
@Preview(
    name = "Contract Decline Warning 800x360 (1.3x font)",
    widthDp = 800,
    heightDp = 360,
    fontScale = 1.3f,
    showBackground = true,
)
@Composable
private fun PreviewContractDecline800x360() {
    val state = remember { previewContractsState() }
    val offer = state.contracts.offers.first()
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        DeclineConfirmCard(
            contract = offer.copy(deliveredAmount = offer.requiredAmount / 2),
            cooldownLabel = "КУЛДАУН 10 МИН",
            onConfirm = {},
            onCancel = {},
        )
    }
}

/**
 * Подтверждение отказа поверх панели: предупреждение всегда целиком на экране,
 * независимо от прокрутки списка и масштаба шрифта.
 */
@Composable
private fun DeclineConfirmCard(
    contract: NpcContract,
    cooldownLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    VisorModalBackdrop(onDismiss = onCancel, compact = true, modifier = Modifier.zIndex(5f)) {
        VisorPanel(
            accent = VisorColors.Danger,
            containerAlpha = 0.99f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            frameRes = com.voidalliances.app.R.drawable.hud_modal_frame_compact,
            modifier = Modifier
                .fillMaxWidth(visorCompactModalWidthFraction())
                .widthIn(max = 420.dp),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VisorModalHeader(
                    title = "ОТКАЗ ОТ КОНТРАКТА",
                    subtitle = contractDisplayTitle(contract),
                    hudIcon = HudIcons.Tasks,
                    accent = VisorColors.Danger,
                    onClose = onCancel,
                )
                VisorText(
                    buildString {
                        append("После отказа: ")
                        append(cooldownLabel.lowercase())
                        append(". Доставленные ресурсы не вернутся")
                        if (contract.deliveredAmount > 0) {
                            append(": ${contract.deliveredAmount} ")
                            append(contract.resource.shortLabel)
                            append(" останутся у связного")
                        }
                        append(".")
                    },
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 4,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisorSecondaryButton(
                        label = "ОТМЕНА",
                        accent = VisorColors.AccentPrimary,
                        onClick = onCancel,
                        modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                    )
                    VisorDangerButton(
                        label = "ПОДТВЕРДИТЬ",
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f).heightIn(min = 28.dp),
                    )
                }
            }
        }
    }
}

/**
 * Узкая карточка контракта: в свёрнутом виде — брокер, тип, прогресс и срок,
 * в раскрытом — условия, награда и действия. Отказ требует подтверждения:
 * доставленные ресурсы не возвращаются, у связного запускается кулдаун.
 */
@Composable
private fun ContractCard(
    contract: NpcContract,
    accent: Color,
    now: Long,
    planet: Planet?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAccept: () -> Unit,
    onDeliver: () -> Unit,
    onReplace: () -> Unit,
    onDeclineRequest: () -> Unit,
    modifier: Modifier = Modifier,
    standing: BrokerStanding? = null,
    onBlockedAction: (String) -> Unit = {},
) {
    val expired = contract.expiresAt in 1..now
    val available = planet?.resources?.amountOf(contract.resource) ?: 0.0
    // [V62e-5a] Причины недоступности действий: ни одна кнопка не «молчит».
    val brokerStanding = standing ?: BrokerStanding(broker = contract.broker)
    val cooldownRemaining = (brokerStanding.cooldownUntil - now).coerceAtLeast(0L)
    val acceptReason: String? = when {
        expired -> "СРОК КОНТРАКТА ИСТЁК"
        planet == null -> "НЕТ КОЛОНИИ-СКЛАДА"
        cooldownRemaining > 0L -> "СВЯЗНОЙ НА КУЛДАУНЕ: ЧЕРЕЗ ${durationLabel(cooldownRemaining)}"
        else -> null
    }
    val replaceReason: String? = when {
        expired -> "СРОК КОНТРАКТА ИСТЁК"
        cooldownRemaining > 0L -> "ЗАМЕНА НЕДОСТУПНА: ЧЕРЕЗ ${durationLabel(cooldownRemaining)}"
        else -> null
    }
    val declineReason: String? = if (cooldownRemaining > 0L) {
        "ОТКАЗ ДОСТУПЕН ЧЕРЕЗ ${durationLabel(cooldownRemaining)}"
    } else {
        null
    }
    val deliverReason: String? = when {
        expired -> "СРОК КОНТРАКТА ИСТЁК"
        available < 1.0 -> "УСЛОВИЕ НЕ ВЫПОЛНЕНО: ${contract.deliveredAmount}/${contract.requiredAmount} ${contract.resource.shortLabel}"
        else -> null
    }
    val resourceIcon = when (contract.resource) {
        ContractResource.METAL -> HudIcons.Metal
        ContractResource.GAS -> HudIcons.Fuel
        ContractResource.CRYSTALS -> HudIcons.Crystal
    }
    VisorPanelShell(
        modifier = modifier,
        accent = if (expanded) VisorColors.AccentHighlight else VisorColors.AccentPrimary,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
    ) {
        VisorPressableBox(
            onClick = onToggle,
            accent = VisorColors.AccentPrimary,
            fill = VisorColors.HudGlass.copy(alpha = 0.88f),
            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContractKindBadge(contract.kind)
                VisorText(
                    contractDisplayTitle(contract),
                    style = VisorType.label,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                VisorBadge(
                    text = if (contract.status == com.voidalliances.core.contracts.ContractStatus.ACTIVE) {
                        "ПРИНЯТ"
                    } else {
                        "ПРЕДЛОЖЕН"
                    },
                    color = if (contract.status == com.voidalliances.core.contracts.ContractStatus.ACTIVE) {
                        VisorColors.AccentHighlight
                    } else {
                        VisorColors.AccentPrimary
                    },
                )
                VisorIconButton(
                    icon = if (expanded) VisorIcons.ChevronUp else VisorIcons.ChevronDown,
                    contentDescription = if (expanded) "СВЕРНУТЬ" else "РАСКРЫТЬ",
                    onClick = onToggle,
                    size = 20.dp,
                )
            }
        }

        VisorProgressBar(
            fraction = contract.progressFraction.toFloat(),
            fillColor = VisorColors.AccentHighlight,
            height = 3.dp,
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudGlyph(icon = resourceIcon, size = 13.dp, tint = HudColors.Accent)
            VisorText(
                "${brokerTabLabel(contract.broker)} · ПОСТАВЛЕНО ${contract.deliveredAmount} / ${contract.requiredAmount} " +
                    "${contract.resource.shortLabel} · ${if (expired) "СРОК ИСТЁК" else "ДО ${timeLabel(contract.expiresAt, now)}"}",
                style = VisorType.micro,
                color = if (expired) VisorColors.Danger else VisorColors.TextSecondary,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
        }

        if (expanded) {
            VisorText(
                sentenceCase(contractDisplayDetail(contract)),
                style = VisorType.micro,
                color = VisorColors.TextSecondary,
                maxLines = 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            VisorStatWell(Modifier.fillMaxWidth()) {
                VisorText("НАГРАДА:", style = VisorType.micro, color = VisorColors.TextSecondary)
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (contract.reward.metal > 0.5) HudStatTag(HudIcons.Metal, "MTL ${formatAmount(contract.reward.metal)}", textColor = HudColors.TextPrimary)
                    if (contract.reward.gas > 0.5) HudStatTag(HudIcons.Fuel, "GAS ${formatAmount(contract.reward.gas)}", textColor = HudColors.TextPrimary)
                    if (contract.reward.crystals > 0.5) HudStatTag(HudIcons.Crystal, "CRY ${formatAmount(contract.reward.crystals)}", textColor = HudColors.TextPrimary)
                    if (contract.rewardVoidCores > 0L) HudStatTag(HudIcons.Core, "VC ${contract.rewardVoidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                }
                VisorBadge(text = "+${contract.reputationGain} РЕП.", color = VisorColors.AccentHighlight)
            }
            VisorText(
                "На складе колонии: ${formatAmount(available)} ${contract.resource.shortLabel}",
                style = VisorType.micro,
                color = if (available >= 1.0) VisorColors.TextSecondary else VisorColors.Danger,
                maxLines = 2,
            )

            if (contract.status == com.voidalliances.core.contracts.ContractStatus.OFFERED) {
                // [V62e-5a] Блок кнопок действий ограничен по ширине и прижат
                // вправо, а сама карточка занимает 100% ширины модалки.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Row(
                        Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ContractActionButton(
                            label = "ПРИНЯТЬ",
                            reason = acceptReason,
                            onClick = onAccept,
                            onBlocked = onBlockedAction,
                            modifier = Modifier.weight(1f),
                        )
                        ContractActionButton(
                            label = "ЗАМЕНИТЬ",
                            reason = replaceReason,
                            onClick = onReplace,
                            onBlocked = onBlockedAction,
                            modifier = Modifier.weight(1f),
                        )
                        ContractActionButton(
                            label = "ОТКАЗАТЬСЯ",
                            reason = declineReason,
                            onClick = onDeclineRequest,
                            onBlocked = onBlockedAction,
                            danger = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                val firstReason = acceptReason ?: replaceReason ?: declineReason
                if (firstReason != null) {
                    VisorText(
                        firstReason,
                        style = VisorType.micro,
                        color = VisorColors.Warning,
                        maxLines = 2,
                    )
                }
            } else {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Row(
                        Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ContractActionButton(
                            label = "СДАТЬ",
                            reason = deliverReason,
                            onClick = onDeliver,
                            onBlocked = onBlockedAction,
                            modifier = Modifier.weight(1f),
                        )
                        ContractActionButton(
                            label = "ОТКАЗАТЬСЯ",
                            reason = declineReason,
                            onClick = onDeclineRequest,
                            onBlocked = onBlockedAction,
                            danger = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                val firstReason = deliverReason ?: declineReason
                if (firstReason != null) {
                    VisorText(
                        firstReason,
                        style = VisorType.micro,
                        color = VisorColors.Warning,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

/**
 * [V62e-5a] Кнопка действия контракта с явным disabled-стилем и коротким
 * тостом причины при тапе по недоступному действию.
 */
@Composable
private fun ContractActionButton(
    label: String,
    reason: String?,
    onClick: () -> Unit,
    onBlocked: (String) -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    accent: Color = VisorColors.AccentPrimary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
) {
    Box(modifier) {
        if (danger) {
            VisorDangerButton(
                label = label,
                enabled = reason == null,
                onClick = onClick,
                contentPadding = contentPadding,
                modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
            )
        } else {
            VisorGlassButton(
                label = label,
                accent = accent,
                enabled = reason == null,
                onClick = onClick,
                contentPadding = contentPadding,
                modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp),
            )
        }
        if (reason != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(CutCornerShape(5.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onBlocked(reason) },
            )
        }
    }
}

@Composable
private fun BoxDivider() {
    androidx.compose.foundation.layout.Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(VisorColors.Hairline),
    )
}

/**
 * [V62e-4b] Текстовые исправления на стороне показа: старые сохранения
 * могли помнить «ПЕЛЕНГ ТИВИНЫ» и «Пакт Эгиды» в уже выданных контрактах.
 */
private fun contractDisplayTitle(contract: NpcContract): String =
    contract.title.replace("ТИВИНЫ", "ТИШИНЫ")

private fun contractDisplayDetail(contract: NpcContract): String =
    contract.detail
        .replace("Пакт Эгиды", "Союз Эгиды")
        .replace("ПАКТ ЭГИДЫ", "СОЮЗ ЭГИДЫ")
        .replace("ТИВИНЫ", "ТИШИНЫ")

/** Крупная контрастная плашка категории контракта с читаемым глифом. */
@Composable
private fun ContractKindBadge(kind: ContractKind) {
    val badgeColor = when (kind) {
        ContractKind.DEFENSE -> Color(0xFF67D8EE)
        ContractKind.RECON -> Color(0xFF7FF0C4)
        ContractKind.LOGISTICS -> Color(0xFFFFD166)
    }
    val glyph = when (kind) {
        ContractKind.DEFENSE -> VisorIcons.ShieldDefense
        ContractKind.RECON -> VisorIcons.Radar
        ContractKind.LOGISTICS -> VisorIcons.CargoContainer
    }
    val shape = remember { CutCornerShape(3.dp) }
    Row(
        modifier = Modifier
            .clip(shape)
            .background(badgeColor.copy(alpha = 0.20f), shape)
            .border(1.dp, badgeColor.copy(alpha = 0.80f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HudGlyph(imageVector = glyph, size = 15.dp, tint = badgeColor)
        VisorText(kind.displayName, style = VisorType.micro, color = badgeColor)
    }
}

/** Единая тактическая палитра Starlight HUD и сохранение иконки вида NPC-связного. */
private fun brokerColor(broker: NpcBroker): Color = VisorColors.AccentPrimary

private fun brokerTabLabel(broker: NpcBroker): String = when (broker) {
    NpcBroker.AEGIS_UNION -> "Союз Эгиды"
    NpcBroker.VESPERA_PACT -> "Пакт Весперы"
    NpcBroker.XYLAR_HIVE -> "Улей Ксилар"
}

private fun brokerFaction(broker: NpcBroker): Faction = when (broker) {
    NpcBroker.AEGIS_UNION -> Faction.AEGIS
    NpcBroker.VESPERA_PACT -> Faction.VESPERA
    NpcBroker.XYLAR_HIVE -> Faction.XYLAR
}

private fun BrokerStanding.cooldownActive(now: Long): Boolean = cooldownUntil > now

private fun standingCooldownSuffix(standing: BrokerStanding, now: Long): String =
    if (standing.cooldownActive(now)) " · КУЛДАУН ${durationLabel(standing.cooldownUntil - now)}" else ""

private fun standingCooldownLabel(standing: BrokerStanding, now: Long): String =
    if (standing.cooldownActive(now)) {
        "КУЛДАУН ${durationLabel(standing.cooldownUntil - now)}"
    } else {
        "КУЛДАУН ${Contracts.declineCooldownMs(standing.reputation) / 60_000L} МИН"
    }

private fun Resources.amountOf(resource: ContractResource): Double = when (resource) {
    ContractResource.METAL -> metal
    ContractResource.GAS -> gas
    ContractResource.CRYSTALS -> crystals
}

/** Награда компактно: только ненулевые ресурсы. */
private fun formatResources(resources: Resources): String {
    val parts = buildList {
        // [V41a] Компактный вид (`133.9K MTL`): длинная строка не рвёт вёрстку.
        if (resources.metal > 0.5) add("${formatAmount(resources.metal)} MTL")
        if (resources.gas > 0.5) add("${formatAmount(resources.gas)} GAS")
        if (resources.crystals > 0.5) add("${formatAmount(resources.crystals)} CRY")
    }
    return if (parts.isEmpty()) "—" else parts.joinToString(" · ")
}

private fun timeLabel(target: Long, now: Long): String =
    if (target <= now) "СЕЙЧАС" else durationLabel(target - now)

/** Компактный таймер: mm:ss до часа, иначе ч:мм. */
private fun durationLabel(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d", hours, minutes)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/** Обратный отсчёт до сброса UTC-суток ежедневных контрактов (`Xч Yм`). */
private fun dailyResetCountdownLabel(
    nowMs: Long,
    config: com.voidalliances.core.balance.BalanceConfig,
    dayDurationMs: Long,
): String {
    val dayIndex = DailyContracts.dayIndexFor(nowMs, config)
    val nextResetMs = (dayIndex + 1L) * dayDurationMs
    val remainingMs = (nextResetMs - nowMs).coerceAtLeast(0L)
    val totalMinutes = remainingMs / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return "${hours}ч ${minutes}м"
}

/** Верхний компактный блок «СЕРИЯ K / 3» на вкладке ежедневных контрактов с явным призом серии из `DailyContractRules`. */
@Composable
private fun DailySeriesCard(
    board: DailyContractBoard,
    dailyRules: com.voidalliances.core.balance.BalanceConfig.DailyContractRules,
    countdownLabel: String,
    onClaimBonus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val threshold = (board.seriesThreshold.takeIf { it > 0 } ?: dailyRules.seriesThreshold).coerceAtLeast(1)
    val fraction = (board.completedCount.toFloat() / threshold).coerceIn(0f, 1f)
    val remaining = (threshold - board.completedCount).coerceAtLeast(0)
    val bonusVoidCores = if (board.tasks.isNotEmpty()) {
        board.seriesBonusVoidCores
    } else {
        dailyRules.seriesBonusVoidCores
    }
    val bonusResources = if (board.tasks.isNotEmpty()) {
        board.seriesBonusResources
    } else {
        Resources(
            metal = dailyRules.seriesBonusMetal,
            gas = dailyRules.seriesBonusGas,
            crystals = dailyRules.seriesBonusCrystals,
        )
    }
    VisorPanelShell(
        modifier = modifier,
        accent = when {
            board.canClaimSeriesBonus -> VisorColors.AccentHighlight
            board.seriesBonusClaimed -> VisorColors.BorderSubtle
            else -> VisorColors.AccentPrimary
        },
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "СЕРИЯ ${board.completedCount} / $threshold",
                        style = VisorType.label,
                        color = if (board.completedCount >= threshold) VisorColors.Gas else VisorColors.TextPrimary,
                        maxLines = 1,
                    )
                    if (bonusVoidCores > 0) {
                        VisorBadge(
                            text = "ПРИЗ $threshold/$threshold: +$bonusVoidCores VC",
                            color = if (board.seriesBonusClaimed) VisorColors.Gas else VisorColors.VoidCores,
                        )
                    }
                    VisorText(
                        "Обновление через $countdownLabel",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                VisorProgressBar(
                    fraction = fraction,
                    fillColor = if (board.seriesBonusClaimed) VisorColors.Gas else VisorColors.AccentHighlight,
                    height = 4.dp,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        "Приз за закрытие $threshold / $threshold:",
                        style = VisorType.micro,
                        color = VisorColors.TextSecondary,
                        maxLines = 1,
                    )
                    DailyRewardRow(
                        resources = bonusResources,
                        voidCores = bonusVoidCores,
                        plusPrefix = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            when {
                board.seriesBonusClaimed -> VisorBadge(
                    text = "ПОЛУЧЕНО",
                    color = VisorColors.Gas,
                )
                board.canClaimSeriesBonus -> VisorPrimaryButton(
                    label = if (bonusVoidCores > 0) "ЗАБРАТЬ +$bonusVoidCores VC" else "ЗАБРАТЬ БОНУС",
                    onClick = onClaimBonus,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                    modifier = Modifier.heightIn(min = 28.dp),
                )
                else -> VisorSecondaryButton(
                    label = "ЕЩЁ $remaining ДО ПРИЗА",
                    enabled = false,
                    onClick = {},
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                    modifier = Modifier.heightIn(min = 28.dp),
                )
            }
        }
    }
}

/** Стеклянная карточка одной ежедневной задачи. */
@Composable
private fun DailyTaskCard(
    task: DailyTask,
    onClaim: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = (task.progress.toFloat() / task.target.coerceAtLeast(1)).coerceIn(0f, 1f)
    VisorPanelShell(
        modifier = modifier,
        accent = when {
            task.isCompleted && !task.claimed -> VisorColors.AccentHighlight
            task.claimed -> VisorColors.BorderSubtle
            else -> VisorColors.AccentPrimary
        },
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisorText(
                        task.title,
                        style = VisorType.label,
                        color = if (task.claimed) VisorColors.TextSecondary else VisorColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    VisorText(
                        "${task.progress} / ${task.target}",
                        style = VisorType.micro,
                        color = when {
                            task.claimed -> VisorColors.Gas
                            task.isCompleted -> VisorColors.AccentHighlight
                            else -> VisorColors.TextSecondary
                        },
                        maxLines = 1,
                    )
                }
                VisorText(
                    task.description,
                    style = VisorType.micro,
                    color = VisorColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                VisorProgressBar(
                    fraction = fraction,
                    fillColor = if (task.claimed) VisorColors.Gas else VisorColors.AccentHighlight,
                    height = 3.dp,
                )
                DailyRewardRow(
                    resources = task.rewardResources,
                    voidCores = task.rewardVoidCores,
                )
            }
            when {
                task.claimed -> VisorBadge(
                    text = "ПОЛУЧЕНО",
                    color = VisorColors.Gas,
                )
                task.isCompleted -> VisorPrimaryButton(
                    label = "ЗАБРАТЬ",
                    onClick = onClaim,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                    modifier = Modifier.heightIn(min = 28.dp),
                )
                else -> VisorBadge(
                    text = "В ПРОЦЕССЕ",
                    color = VisorColors.TextSecondary,
                )
            }
        }
    }
}

/** Компактный ряд векторных иконок награды (`MTL / GAS / CRY` без нулей + `VC`). */
@Composable
private fun DailyRewardRow(
    resources: Resources,
    voidCores: Int,
    modifier: Modifier = Modifier,
    plusPrefix: Boolean = false,
) {
    val prefix = if (plusPrefix) "+" else ""
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (resources.metal > 0.5) {
            HudStatTag(HudIcons.Metal, "$prefix${formatAmount(resources.metal)}", textColor = HudColors.TextPrimary, iconSize = 12.dp)
        }
        if (resources.gas > 0.5) {
            HudStatTag(HudIcons.Fuel, "$prefix${formatAmount(resources.gas)}", textColor = HudColors.TextPrimary, iconSize = 12.dp)
        }
        if (resources.crystals > 0.5) {
            HudStatTag(HudIcons.Crystal, "$prefix${formatAmount(resources.crystals)}", textColor = HudColors.TextPrimary, iconSize = 12.dp)
        }
        if (voidCores > 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudGlyph(
                    imageVector = VisorIcons.ResourceVoidCores,
                    size = 12.dp,
                    tint = VisorColors.VoidCores,
                )
                VisorText(
                    "+$voidCores VC",
                    style = VisorType.micro,
                    color = VisorColors.VoidCores,
                    maxLines = 1,
                )
            }
        }
    }
}
