package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import com.voidalliances.app.ui.hud.HudColors
import com.voidalliances.app.ui.hud.HudGlyph
import com.voidalliances.app.ui.hud.HudIcons
import com.voidalliances.app.ui.hud.HudStatTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.voidalliances.core.contracts.BrokerStanding
import com.voidalliances.core.contracts.ContractResource
import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.contracts.NpcBroker
import com.voidalliances.core.contracts.NpcContract
import com.voidalliances.core.contracts.NpcContractBoard
import com.voidalliances.core.model.Biome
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
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val board = state.contracts
    val ownedPlanets = remember(state.player.id, state.planets) {
        state.planets.filter { it.ownerId == state.player.id }
    }
    var brokerIndex by remember { mutableStateOf(0) }
    var planetId by remember(ownedPlanets.map { it.id }) {
        mutableStateOf(ownedPlanets.firstOrNull()?.id)
    }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var declineTarget by remember { mutableStateOf<NpcContract?>(null) }
    val selectedPlanet: Planet? = ownedPlanets.firstOrNull { it.id == planetId } ?: ownedPlanets.firstOrNull()
    val broker = NpcBroker.ordered()[brokerIndex.coerceIn(0, NpcBroker.ordered().lastIndex)]
    val standing = board.standingFor(broker)
    val brokerColor = brokerColor(broker)
    val offers = board.offers.filter { it.broker == broker }

    BackHandler(onBack = onClose)

    VisorModalBackdrop(onDismiss = onClose, modifier = modifier) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        val cardMaxWidth = if (spec.drawerTwoColumns) maxOf(spec.modalMaxWidth, 640.dp) else spec.modalMaxWidth
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            modifier = Modifier
                .fillMaxWidth(visorModalWidthFraction())
                .widthIn(max = cardMaxWidth)
                .heightIn(max = (maxHeight * 0.92f).coerceAtLeast(240.dp)),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                VisorModalHeader(
                    title = "КОНТРАКТЫ",
                    subtitle = "РЕПУТАЦИЯ ${standing.reputation} · ДОВЕРИЕ ${standing.trustTier}/5" +
                        standingCooldownSuffix(standing, now),
                    hudIcon = HudIcons.Tasks,
                    onClose = onClose,
                    accent = VisorColors.AccentPrimary,
                )

                // [CT-01] Сводка активного контракта всегда строится из живого
                // стейта: человекочитаемое название, без сырого `contract.id`.
                // Никакого `remember` — иначе после сдачи контракта залипало
                // прежнее значение вместе с техническим ID.
                val activeContract = board.offers.firstOrNull {
                    it.status == com.voidalliances.core.contracts.ContractStatus.ACTIVE
                }
                // [QA-08] Шапка сжата до двух строк, чтобы первая карточка
                // контракта и её кнопки ПРИНЯТЬ / ЗАМЕНИТЬ / ОТКАЗАТЬСЯ влезали
                // на 800×360 при шрифте 1.3× без прокрутки: строка вкладок
                // связных + одна строка сводки (актив, репутация, склад).
                VisorTabStrip(
                    tabs = NpcBroker.ordered().map { brokerTabLabel(it) to brokerColor(it) },
                    selectedIndex = brokerIndex,
                    accent = accent,
                    onSelect = { brokerIndex = it },
                    height = 22.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                // [V11-05] Две непересекающиеся зоны: слева прокручиваемые чипы
                // колоний-складов, справа закреплённые остатки выбранного склада.
                // Раньше остатки стояли в том же scroll-ряду и наезжали на чипы
                // при шрифте 1.3×.
                val targetContracts = expandedId
                    ?.let { id -> offers.firstOrNull { it.id == id }?.let(::listOf) }
                    ?: offers.ifEmpty { listOfNotNull(activeContract) }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VisorText(
                            if (activeContract != null) {
                                "АКТИВ: " + shortLabel(
                                    activeContract.title.ifBlank { activeContract.kind.displayName },
                                    22,
                                )
                            } else {
                                "АКТИВ: НЕТ"
                            },
                            style = VisorType.micro,
                            color = if (activeContract != null) brokerColor(activeContract.broker) else VisorColors.TextDim,
                            maxLines = 1,
                        )
                        VisorText(
                            "РЕП ${standing.reputation} · ДОВ ${standing.trustTier}/5" +
                                standingCooldownSuffix(standing, now),
                            style = VisorType.micro,
                            color = if (standing.cooldownUntil > now) {
                                VisorColors.VesperaSecondary
                            } else {
                                VisorColors.TextDim
                            },
                            maxLines = 1,
                        )
                        ownedPlanets.forEach { planet ->
                            val hasEnough = targetContracts.any { contract ->
                                contract.remainingAmount > 0 &&
                                    planet.resources.amountOf(contract.resource) >= contract.remainingAmount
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
                                                if (hasEnough) VisorColors.AccentHighlight else VisorColors.TextSecondary.copy(alpha = 0.45f),
                                                CircleShape,
                                            ),
                                    )
                                },
                                onClick = { planetId = planet.id },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                                modifier = Modifier.heightIn(min = 24.dp),
                            )
                        }
                    }
                    if (selectedPlanet != null) {
                        VisorStatWell(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            HudGlyph(HudIcons.Box, 13.dp, HudColors.Accent)
                            Row(
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HudStatTag(HudIcons.Metal, "MTL ${formatAmount(selectedPlanet.resources.metal)}", textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Fuel, "GAS ${formatAmount(selectedPlanet.resources.gas)}", textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Crystal, "CRY ${formatAmount(selectedPlanet.resources.crystals)}", textColor = HudColors.TextPrimary)
                                HudStatTag(HudIcons.Core, "VC ${state.player.voidCores}", tint = VisorColors.VoidCores, textColor = VisorColors.VoidCores)
                            }
                        }
                    }
                }
                // Вся информационная часть прокручивается вместе с карточками:
                // при шрифте 1.3× фиксированная шапка съедала высоту, и список
                // предложений схлопывался в ноль на экране 360dp по высоте.
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .scrollEdgeFade(),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item(key = "refresh") {
                        RefreshRow(
                            board = board,
                            now = now,
                            voidCores = state.player.voidCores,
                            accent = accent,
                            onSpeedUpRefresh = onSpeedUpRefresh,
                        )
                    }

                    item(key = "divider") { BoxDivider() }

                    if (offers.isEmpty()) {
                        item(key = "empty") {
                            // [QA-08] Пустой список при живом таймере сразу
                            // показывает, когда придут новые контракты, рядом
                            // с ручным обновлением за VC.
                            val refreshRemaining = Contracts.refreshRemainingMs(board, now)
                            VisorText(
                                when {
                                    refreshRemaining > 0L ->
                                        "НОВЫЕ КОНТРАКТЫ ЧЕРЕЗ ${durationLabel(refreshRemaining)} · ИЛИ ОБНОВИТЬ ОКНО ЗА ${Contracts.refreshCost(board)} VC"
                                    standing.cooldownUntil > now ->
                                        "СЛОТ СВОБОДЕН: СВЯЗНОЙ НА КУЛДАУНЕ ДО ${timeLabel(standing.cooldownUntil, now)}"
                                    else -> "НЕТ ПРЕДЛОЖЕНИЙ: ОБНОВИТЕ ОКНО ЗА VC"
                                },
                                style = VisorType.micro,
                                color = VisorColors.TextDim,
                                maxLines = 3,
                            )
                        }
                    }

                    items(offers, key = { it.id }) { contract ->
                        ContractCard(
                            contract = contract,
                            accent = brokerColor(contract.broker),
                            now = now,
                            planet = selectedPlanet,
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
                        )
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
    )
}

/** Панель целиком на типичном ландшафтном экране 800×360. */
@Preview(name = "Contracts 800x360", widthDp = 800, heightDp = 360, showBackground = true)
@Composable
private fun PreviewContracts800x360() {
    val state = remember { previewContractsState() }
    Box(Modifier.fillMaxSize().background(VisorColors.Void)) {
        ContractsScreen(state = state, accent = VisorColors.AegisAccent, onClose = {})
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
        ContractsScreen(state = state, accent = VisorColors.AegisAccent, onClose = {})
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

/** Компактная строка окна обновления и цены ускорения. */
@Composable
private fun RefreshRow(
    board: NpcContractBoard,
    now: Long,
    voidCores: Long,
    accent: Color,
    onSpeedUpRefresh: () -> Unit,
) {
    val remaining = Contracts.refreshRemainingMs(board, now)
    val cost = Contracts.refreshCost(board)
    val anyBrokerFree = Contracts.canSpeedUp(board, now)
    val windowOpen = remaining <= 0L
    VisorStatWell(Modifier.fillMaxWidth()) {
        HudGlyph(
            icon = HudIcons.Bolt,
            size = 14.dp,
            tint = if (windowOpen) HudColors.Accent else HudColors.TextSecondary,
        )
        VisorText(
            when {
                windowOpen -> "ОКНО ОБНОВЛЕНИЯ ОТКРЫТО"
                !anyBrokerFree ->
                    "ОБНОВЛЕНИЕ ЧЕРЕЗ ${durationLabel(remaining)} · СВЯЗНЫЕ НА КУЛДАУНЕ"
                else -> "ОБНОВЛЕНИЕ ЧЕРЕЗ ${durationLabel(remaining)}"
            },
            style = VisorType.micro,
            color = if (windowOpen) VisorColors.AccentHighlight else VisorColors.TextSecondary,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        if (!windowOpen && anyBrokerFree) {
            VisorSecondaryButton(
                label = "УСКОР. · $cost VC",
                accent = VisorColors.AccentPrimary,
                enabled = voidCores >= cost,
                leading = { HudGlyph(HudIcons.Core, 12.dp, VisorColors.VoidCores) },
                onClick = onSpeedUpRefresh,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                modifier = Modifier.heightIn(min = 28.dp),
            )
        }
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
    VisorModalBackdrop(onDismiss = onCancel) {
        VisorPanel(
            accent = VisorColors.Danger,
            containerAlpha = 0.99f,
            consumeClicks = true,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 420.dp),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VisorModalHeader(
                    title = "ОТКАЗ ОТ КОНТРАКТА",
                    subtitle = contract.title,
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
) {
    val expired = contract.expiresAt in 1..now
    val available = planet?.resources?.amountOf(contract.resource) ?: 0.0
    val resourceIcon = when (contract.resource) {
        ContractResource.METAL -> HudIcons.Metal
        ContractResource.GAS -> HudIcons.Fuel
        ContractResource.CRYSTALS -> HudIcons.Crystal
    }
    VisorPanelShell(
        accent = if (expanded) VisorColors.AccentHighlight else VisorColors.AccentPrimary,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
    ) {
        VisorPressableBox(
            onClick = onToggle,
            accent = VisorColors.AccentPrimary,
            fill = VisorColors.BgDeep,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudGlyph(icon = HudIcons.Tasks, size = 13.dp, tint = HudColors.Accent)
                VisorBadge(text = contract.kind.displayName, color = VisorColors.AccentPrimary)
                VisorText(
                    contract.title,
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
                "ПОСТАВЛЕНО ${contract.deliveredAmount} / ${contract.requiredAmount} " +
                    "${contract.resource.shortLabel} · ${if (expired) "СРОК ИСТЁК" else "ДО ${timeLabel(contract.expiresAt, now)}"}",
                style = VisorType.micro,
                color = if (expired) VisorColors.Danger else VisorColors.TextSecondary,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
        }

        if (expanded) {
            VisorText(
                sentenceCase(contract.detail),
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
                "НА СКЛАДЕ КОЛОНИИ: ${formatAmount(available)} ${contract.resource.shortLabel}",
                style = VisorType.micro,
                color = if (available >= 1.0) VisorColors.TextSecondary else VisorColors.Danger,
                maxLines = 2,
            )

            if (contract.status == com.voidalliances.core.contracts.ContractStatus.OFFERED) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // [V43] Тёмное стекло Visor вместо сплошной яркой заливки.
                    VisorGlassButton(
                        label = "ПРИНЯТЬ",
                        accent = VisorColors.AccentPrimary,
                        enabled = !expired && planet != null,
                        onClick = onAccept,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                    )
                    VisorSecondaryButton(
                        label = "ЗАМЕНИТЬ",
                        accent = VisorColors.AccentPrimary,
                        enabled = !expired,
                        onClick = onReplace,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                    )
                    VisorDangerButton(
                        label = "ОТКАЗАТЬСЯ",
                        onClick = onDeclineRequest,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                    )
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisorGlassButton(
                        label = "СДАТЬ",
                        accent = VisorColors.AccentPrimary,
                        enabled = available >= 1.0 && !expired,
                        onClick = onDeliver,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                    )
                    VisorDangerButton(
                        label = "ОТКАЗАТЬСЯ",
                        onClick = onDeclineRequest,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 30.dp),
                    )
                }
            }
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
