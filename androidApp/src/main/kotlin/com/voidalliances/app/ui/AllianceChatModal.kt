package com.voidalliances.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.core.alliance.AllianceApplications
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMessage
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/**
 * Правила компактного чата альянса (Вариант А):
 * контроль длины сообщения и клиентский антиспам-кулдаун.
 */
object AllianceChatRules {
    const val MAX_MESSAGE_LENGTH: Int = 160
    const val SEND_COOLDOWN_MS: Long = 2_000L

    fun clampInput(raw: String): String =
        raw.replace('\n', ' ').take(MAX_MESSAGE_LENGTH)

    fun remainingCooldownMs(lastSentAtMs: Long, nowMs: Long): Long {
        if (lastSentAtMs <= 0L) return 0L
        return (SEND_COOLDOWN_MS - (nowMs - lastSentAtMs)).coerceAtLeast(0L)
    }

    fun canSend(text: String, lastSentAtMs: Long, nowMs: Long): Boolean {
        val trimmed = text.trim()
        return trimmed.isNotEmpty() &&
            trimmed.length <= MAX_MESSAGE_LENGTH &&
            remainingCooldownMs(lastSentAtMs, nowMs) == 0L
    }
}

private enum class AllianceTab(val label: String) {
    CHAT("ЧАТ"),
    MEMBERS("СОСТАВ"),
    DIPLOMACY("ДИПЛОМАТИЯ"),
}

/**
 * Компактное тактическое окно альянса и чата (Вариант А) для `sensorLandscape`:
 * закреплённая шапка, вкладки, плашки сообщений, контроль длины,
 * антиспам-кулдаун и сохранённый `.imePadding()` для читаемости с клавиатурой.
 */
@Composable
fun AllianceCompactModal(
    state: GameState,
    accent: Color,
    allianceNameInput: String,
    onAllianceNameChange: (String) -> Unit,
    allianceTagInput: String,
    onAllianceTagChange: (String) -> Unit,
    messageInput: String,
    onMessageInputChange: (String) -> Unit,
    onJoinAlliance: (String) -> Unit,
    onCreateAlliance: (String, String) -> Unit,
    onSendMessage: (String) -> Unit,
    onSetDiplomacy: (String, DiplomaticStatus) -> Unit,
    onLeaveAlliance: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onAcceptApplication: (String) -> Unit = {},
    onRejectApplication: (String) -> Unit = {},
) {
    val alliance = state.playerAlliance()
    var activeTab by remember(alliance?.id) { mutableStateOf(AllianceTab.CHAT) }
    var lastSentAtMs by remember { mutableLongStateOf(0L) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    BackHandler(onBack = onClose)

    val cooldownRemainingMs = AllianceChatRules.remainingCooldownMs(lastSentAtMs, nowMs)
    LaunchedEffect(lastSentAtMs) {
        if (lastSentAtMs > 0L) {
            while (true) {
                val current = System.currentTimeMillis()
                nowMs = current
                if (AllianceChatRules.remainingCooldownMs(lastSentAtMs, current) <= 0L) break
                delay(200L)
            }
        }
    }

    VisorModalBackdrop(
        onDismiss = onClose,
        applyImePadding = true,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = modifier.zIndex(30f),
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        val maxPanelHeight = minOf(maxHeight, (maxHeight * 0.96f).coerceAtLeast(120.dp))
        VisorPanel(
            accent = accent,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = spec.modalMaxWidth.coerceAtMost(560.dp))
                .heightIn(max = maxPanelHeight),
        ) {
            // Закреплённая шапка
            VisorModalHeader(
                title = if (alliance != null) {
                    "[${alliance.tag}] ${localizedAllianceName(alliance.name).uppercase(Locale.US)}"
                } else {
                    "АЛЬЯНС"
                },
                onClose = onClose,
                accent = accent,
                leading = {
                    VisorIcon(
                        imageVector = VisorIcons.factionEmblem(state.player.faction),
                        tint = accent,
                        size = 15.dp,
                    )
                },
                trailingExtra = if (alliance != null) {
                    {
                        VisorBadge(
                            text = "${alliance.members.size}/${state.balanceConfig.allianceAi.maxMembers} УЧ.",
                            color = accent,
                        )
                    }
                } else {
                    null
                },
            )

            Spacer(Modifier.height(6.dp))

            if (alliance == null) {
                NoAllianceBody(
                    state = state,
                    accent = accent,
                    allianceNameInput = allianceNameInput,
                    onAllianceNameChange = onAllianceNameChange,
                    allianceTagInput = allianceTagInput,
                    onAllianceTagChange = onAllianceTagChange,
                    onJoinAlliance = onJoinAlliance,
                    onCreateAlliance = onCreateAlliance,
                    modifier = Modifier.weight(1f, fill = false),
                )
            } else {
                // Единая тактическая полоса вкладок (ЧАТ | СОСТАВ | ДИПЛОМАТИЯ)
                val visibleChatCount = remember(alliance.messages) {
                    alliance.messages.count { !isSyntheticChatMessage(it) }
                }
                val tabEntries = AllianceTab.entries
                VisorTabStrip(
                    tabs = tabEntries.map { tab ->
                        when {
                            tab == AllianceTab.CHAT -> "${tab.label} ($visibleChatCount)" to null
                            tab == AllianceTab.MEMBERS && alliance.pendingApplications.isNotEmpty() ->
                                "${tab.label} +${alliance.pendingApplications.size}" to VisorColors.VoidCores
                            else -> tab.label to null
                        }
                    },
                    selectedIndex = tabEntries.indexOf(activeTab).coerceAtLeast(0),
                    accent = accent,
                    onSelect = { idx -> activeTab = tabEntries[idx] },
                    height = 22.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
                Spacer(Modifier.height(6.dp))

                when (activeTab) {
                    AllianceTab.CHAT -> {
                        CompactAllianceChatTab(
                            alliance = alliance,
                            localPlayerId = state.player.id,
                            accent = accent,
                            messageInput = messageInput,
                            onMessageInputChange = { raw ->
                                onMessageInputChange(AllianceChatRules.clampInput(raw))
                            },
                            cooldownRemainingMs = cooldownRemainingMs,
                            canSend = AllianceChatRules.canSend(messageInput, lastSentAtMs, nowMs),
                            onSend = {
                                val trimmed = messageInput.trim()
                                val current = System.currentTimeMillis()
                                if (AllianceChatRules.canSend(trimmed, lastSentAtMs, current)) {
                                    lastSentAtMs = current
                                    nowMs = current
                                    onSendMessage(trimmed)
                                    onMessageInputChange("")
                                }
                            },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    AllianceTab.MEMBERS -> {
                        val memberRules = state.balanceConfig.allianceAi
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            PendingApplicationsSection(
                                alliance = alliance,
                                localPlayerId = state.player.id,
                                nowMs = state.serverTimestamp,
                                rules = memberRules,
                                onAccept = onAcceptApplication,
                                onReject = onRejectApplication,
                            )
                            VisorText(
                                "УЧАСТНИКИ · ${alliance.members.size}/${memberRules.maxMembers}",
                                style = VisorType.micro,
                                color = VisorColors.TextDim,
                            )
                            alliance.members.take(16).forEach { member ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(VisorColors.Void.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                                        .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    VisorIcon(
                                        imageVector = VisorIcons.factionEmblem(member.faction),
                                        tint = member.faction.visorAccent(),
                                        size = 13.dp,
                                    )
                                    VisorText(
                                        if (member.ai) "${localizedCommanderName(member.nickname)} · ИИ" else member.nickname,
                                        style = VisorType.micro,
                                        color = VisorColors.TextPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    VisorBadge(
                                        text = member.role.displayName.uppercase(Locale.US),
                                        color = if (member.role == AllianceRole.LEADER) VisorColors.VoidCores else VisorColors.TextDim,
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            VisorButton(
                                label = "ПОКИНУТЬ АЛЬЯНС",
                                accent = VisorColors.ProgressAttack,
                                onClick = onLeaveAlliance,
                                modifier = Modifier.width(136.dp).height(22.dp),
                            )
                        }
                    }
                    AllianceTab.DIPLOMACY -> {
                        AllianceDiplomacyTab(
                            state = state,
                            alliance = alliance,
                            localPlayerId = state.player.id,
                            onSetDiplomacy = onSetDiplomacy,
                            onSendChatRequest = { requestText ->
                                onSendMessage(requestText)
                                activeTab = AllianceTab.CHAT
                            },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllianceDiplomacyTab(
    state: GameState,
    alliance: Alliance,
    localPlayerId: String,
    onSetDiplomacy: (String, DiplomaticStatus) -> Unit,
    onSendChatRequest: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val otherAlliances = remember(state.alliances, alliance.id) {
        state.alliances.filter { it.id != alliance.id }
    }
    val canManage = alliance.isOfficerOrLeader(localPlayerId)
    val targetIds = otherAlliances.map { it.id } + state.otherPlayers.map { it.id }
    val allyCount = targetIds.count { (alliance.diplomacy[it] ?: DiplomaticStatus.NEUTRAL) == DiplomaticStatus.ALLY }
    val enemyCount = targetIds.count { (alliance.diplomacy[it] ?: DiplomaticStatus.NEUTRAL) == DiplomaticStatus.ENEMY }
    val neutralCount = targetIds.size - allyCount - enemyCount

    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorBadge(text = "СОЮЗ $allyCount", color = VisorColors.VesperaAccent)
            VisorBadge(text = "НЕЙТР $neutralCount", color = VisorColors.TextDim)
            VisorBadge(text = "ВРАГ $enemyCount", color = VisorColors.ProgressAttack)
            Spacer(Modifier.weight(1f))
            VisorBadge(
                text = if (canManage) "ПРАВА ЛИДЕРА/ОФИЦЕРА" else "ТОЛЬКО ЗАПРОСЫ В ЧАТ",
                color = if (canManage) VisorColors.VoidCores else VisorColors.TextDim,
            )
        }

        if (otherAlliances.isEmpty() && state.otherPlayers.isEmpty()) {
            VisorText(
                "НЕТ ДРУГИХ АЛЬЯНСОВ И КОМАНДИРОВ В СЕКТОРЕ",
                style = VisorType.micro,
                color = VisorColors.TextDim,
            )
        }

        if (otherAlliances.isNotEmpty()) {
            VisorText("АЛЬЯНСЫ СЕКТОРА", style = VisorType.micro, color = VisorColors.TextDim)
            otherAlliances.take(8).forEach { other ->
                val leadFaction = other.members.firstOrNull()?.faction ?: Faction.AEGIS
                DiplomacyTargetRow(
                    faction = leadFaction,
                    title = "[${other.tag}] ${localizedAllianceName(other.name)}",
                    subtitle = "${other.members.size} уч.",
                    status = alliance.diplomacy[other.id] ?: DiplomaticStatus.NEUTRAL,
                    canManage = canManage,
                    onSetStatus = { nextStatus -> onSetDiplomacy(other.id, nextStatus) },
                    onRequestAlly = {
                        onSendChatRequest(
                            "Запрос дипломатии: предложить СОЮЗ альянсу " +
                                "[${other.tag}] ${localizedAllianceName(other.name)}.",
                        )
                    },
                    onRequestEnemy = {
                        onSendChatRequest(
                            "Тревога: отметить альянс " +
                                "[${other.tag}] ${localizedAllianceName(other.name)} как ВРАГ.",
                        )
                    },
                )
            }
        }

        if (state.otherPlayers.isNotEmpty()) {
            VisorText("КОМАНДИРЫ СЕКТОРА", style = VisorType.micro, color = VisorColors.TextDim)
            state.otherPlayers.take(8).forEach { other ->
                val tagSuffix = other.allianceTag?.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""
                DiplomacyTargetRow(
                    faction = other.faction,
                    title = "${localizedCommanderName(other.nickname)}$tagSuffix",
                    subtitle = other.faction.shortTag(),
                    status = alliance.diplomacy[other.id] ?: DiplomaticStatus.NEUTRAL,
                    canManage = canManage,
                    onSetStatus = { nextStatus -> onSetDiplomacy(other.id, nextStatus) },
                    onRequestAlly = {
                        onSendChatRequest(
                            "Запрос дипломатии: пакт СОЮЗА с ${localizedCommanderName(other.nickname)}$tagSuffix.",
                        )
                    },
                    onRequestEnemy = {
                        onSendChatRequest(
                            "Тревога: считать ${localizedCommanderName(other.nickname)}$tagSuffix ВРАГОМ.",
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun DiplomacyTargetRow(
    faction: Faction,
    title: String,
    subtitle: String,
    status: DiplomaticStatus,
    canManage: Boolean,
    onSetStatus: (DiplomaticStatus) -> Unit,
    onRequestAlly: () -> Unit,
    onRequestEnemy: () -> Unit,
) {
    val statusColor = when (status) {
        DiplomaticStatus.ALLY -> VisorColors.VesperaAccent
        DiplomaticStatus.NEUTRAL -> VisorColors.TextDim
        DiplomaticStatus.ENEMY -> VisorColors.ProgressAttack
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(VisorColors.Void.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .border(1.dp, statusColor.copy(alpha = 0.30f), RoundedCornerShape(2.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(2.dp)
                .heightIn(min = 32.dp)
                .background(statusColor),
        )
        Row(
            Modifier
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VisorIcon(
                imageVector = VisorIcons.factionEmblem(faction),
                tint = faction.visorAccent(),
                size = 12.dp,
            )
            Column(Modifier.weight(1f)) {
                VisorText(title, style = VisorType.micro, color = VisorColors.TextPrimary, maxLines = 1)
                VisorText(subtitle, style = VisorType.micro, color = VisorColors.TextDim, maxLines = 1)
            }
            VisorBadge(text = status.displayName.uppercase(Locale.US), color = statusColor)
            if (canManage) {
                VisorButton(
                    label = "СОЮЗ",
                    accent = if (status == DiplomaticStatus.ALLY) VisorColors.VesperaAccent else VisorColors.TextDim,
                    onClick = { onSetStatus(DiplomaticStatus.ALLY) },
                    modifier = Modifier.width(46.dp).height(20.dp),
                )
                VisorButton(
                    label = "НЕЙТР",
                    accent = if (status == DiplomaticStatus.NEUTRAL) VisorColors.AegisAccent else VisorColors.TextDim,
                    onClick = { onSetStatus(DiplomaticStatus.NEUTRAL) },
                    modifier = Modifier.width(48.dp).height(20.dp),
                )
                VisorButton(
                    label = "ВРАГ",
                    accent = if (status == DiplomaticStatus.ENEMY) VisorColors.ProgressAttack else VisorColors.TextDim,
                    onClick = { onSetStatus(DiplomaticStatus.ENEMY) },
                    modifier = Modifier.width(42.dp).height(20.dp),
                )
            } else {
                VisorButton(
                    label = "ЗАПРОС СОЮЗА",
                    accent = VisorColors.VesperaAccent,
                    onClick = onRequestAlly,
                    modifier = Modifier.width(92.dp).height(20.dp),
                )
                VisorButton(
                    label = "ТРЕВОГА",
                    accent = VisorColors.ProgressAttack,
                    onClick = onRequestEnemy,
                    modifier = Modifier.width(62.dp).height(20.dp),
                )
            }
        }
    }
}

/**
 * Ожидающие заявки в альянс игрока (вкладка СОСТАВ).
 *
 * Лидер видит компактные кнопки ПРИНЯТЬ/ОТКЛОНИТЬ (ПРИНЯТЬ блокируется при
 * заполненном составе), рядовой участник — только список. Сервер всё равно
 * перепроверяет права, срок и лимит, клиентские правила — лишь подсказка.
 */
@Composable
private fun PendingApplicationsSection(
    alliance: Alliance,
    localPlayerId: String,
    nowMs: Long,
    rules: BalanceConfig.AllianceAiRules = BalanceConfig.AllianceAiRules(),
    onAccept: (String) -> Unit,
    onReject: (String) -> Unit,
) {
    val applications = alliance.pendingApplications
    if (applications.isEmpty()) return
    val isLeader = AllianceApplications.canDecide(alliance, localPlayerId)
    val hasRoom = AllianceApplications.hasRoom(alliance, rules)
    var inFlightIds by remember(alliance.id) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(applications) {
        val activeIds = applications.map { it.id }.toSet()
        if (inFlightIds.any { it !in activeIds }) {
            inFlightIds = inFlightIds.intersect(activeIds)
        }
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisorText(
            "ЗАЯВКИ НА ВСТУПЛЕНИЕ",
            style = VisorType.micro,
            color = VisorColors.TextDim,
            modifier = Modifier.weight(1f),
        )
        VisorBadge(text = "${applications.size}", color = VisorColors.VoidCores)
    }
    if (isLeader && !hasRoom) {
        VisorText(
            "СОСТАВ ЗАПОЛНЕН ${alliance.members.size}/${rules.maxMembers} · ПРИЁМ НЕДОСТУПЕН",
            style = VisorType.micro,
            color = VisorColors.ProgressAttack,
            maxLines = 2,
        )
    } else if (!isLeader) {
        VisorText(
            "РЕШЕНИЕ ПРИНИМАЕТ ЛИДЕР АЛЬЯНСА",
            style = VisorType.micro,
            color = VisorColors.TextDim,
        )
    }
    applications.take(12).forEach { application ->
        key(application.id) {
            val expired = AllianceApplications.isExpired(application, nowMs, rules)
            val remainingMin = ceil(AllianceApplications.remainingMs(application, nowMs, rules) / 60_000.0).toInt()
            val statusText = if (expired) "ИСТЕКАЕТ" else "ОСТАЛОСЬ ${remainingMin} МИН"
            val pendingDecision = application.id in inFlightIds
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.Void.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                    .border(1.dp, application.faction.visorAccent().copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.factionEmblem(application.faction),
                    tint = application.faction.visorAccent(),
                    size = 13.dp,
                )
                Column(Modifier.weight(1f)) {
                    VisorText(
                        if (application.ai) "${localizedCommanderName(application.nickname)} · ИИ" else application.nickname,
                        style = VisorType.micro,
                        color = VisorColors.TextPrimary,
                        maxLines = 1,
                    )
                    VisorText(
                        "${application.faction.displayNameRu.uppercase(Locale.US)} · $statusText",
                        style = VisorType.micro,
                        color = if (expired) VisorColors.ProgressAttack else VisorColors.TextDim,
                        maxLines = 1,
                    )
                }
                if (isLeader) {
                    VisorButton(
                        label = "ПРИНЯТЬ",
                        accent = if (hasRoom && !expired && !pendingDecision) VisorColors.VesperaAccent else VisorColors.TextDim,
                        enabled = hasRoom && !expired && !pendingDecision,
                        onClick = {
                            inFlightIds = inFlightIds + application.id
                            onAccept(application.id)
                        },
                        modifier = Modifier.width(68.dp).height(22.dp),
                    )
                    VisorButton(
                        label = "ОТКЛОНИТЬ",
                        accent = if (!pendingDecision) VisorColors.ProgressAttack else VisorColors.TextDim,
                        enabled = !pendingDecision,
                        onClick = {
                            inFlightIds = inFlightIds + application.id
                            onReject(application.id)
                        },
                        modifier = Modifier.width(80.dp).height(22.dp),
                    )
                } else {
                    VisorBadge(text = "ОЖИДАЕТ", color = VisorColors.TextDim)
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
}

@Composable
private fun CompactAllianceChatTab(
    alliance: Alliance,
    localPlayerId: String,
    accent: Color,
    messageInput: String,
    onMessageInputChange: (String) -> Unit,
    cooldownRemainingMs: Long,
    canSend: Boolean,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val messages = remember(alliance.messages) {
        alliance.messages.filterNot(::isSyntheticChatMessage).takeLast(30)
    }
    val listState = rememberLazyListState()
    var forceScrollOnSend by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val inputInteraction = remember { MutableInteractionSource() }
    val lastMessageId = messages.lastOrNull()?.id

    LaunchedEffect(Unit) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }
    LaunchedEffect(lastMessageId) {
        if (messages.isNotEmpty()) {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val nearBottom = !listState.canScrollForward || lastVisible >= (messages.lastIndex - 1).coerceAtLeast(0)
            if (forceScrollOnSend || nearBottom) {
                forceScrollOnSend = false
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Прокручиваемая лента компактных плашек сообщений
        if (messages.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(vertical = 8.dp),
            ) {
                VisorText(
                    "Сообщений пока нет",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    ChatMessagePlaque(
                        message = message,
                        alliance = alliance,
                        isOwn = message.senderId == localPlayerId,
                        ownAccent = accent,
                    )
                }
            }
        }

        // Закреплённая строка ввода (остаётся видимой над клавиатурой в sensorLandscape)
        val trimmedLen = messageInput.trim().length
        val nearLimit = trimmedLen >= AllianceChatRules.MAX_MESSAGE_LENGTH - 20
        val cooldownSec = ceil(cooldownRemainingMs / 1000.0).toInt()
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 28.dp)
                    .background(VisorColors.Void.copy(alpha = 0.92f), RoundedCornerShape(2.dp))
                    .border(
                        1.dp,
                        if (nearLimit) VisorColors.VesperaSecondary else VisorColors.Hairline,
                        RoundedCornerShape(2.dp),
                    )
                    .clickable(
                        interactionSource = inputInteraction,
                        indication = null,
                    ) { focusRequester.requestFocus() },
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = messageInput,
                    onValueChange = onMessageInputChange,
                    singleLine = true,
                    cursorBrush = SolidColor(VisorColors.VesperaAccent),
                    textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (canSend) {
                                forceScrollOnSend = true
                                onSend()
                            }
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    decorationBox = { inner ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (messageInput.isEmpty()) {
                                VisorText("СООБЩЕНИЕ В КАНАЛ АЛЬЯНСА...", style = VisorType.micro, color = VisorColors.TextDim)
                            }
                            inner()
                        }
                    },
                )
            }
            VisorText(
                "$trimmedLen/${AllianceChatRules.MAX_MESSAGE_LENGTH}",
                style = VisorType.micro,
                color = if (nearLimit) VisorColors.VesperaSecondary else VisorColors.TextDim,
            )
            VisorButton(
                label = if (cooldownRemainingMs > 0L) "${cooldownSec}с" else "ОТПР",
                accent = if (cooldownRemainingMs > 0L) VisorColors.TextDim else VisorColors.VesperaAccent,
                enabled = canSend,
                onClick = {
                    forceScrollOnSend = true
                    onSend()
                },
                modifier = Modifier.width(64.dp).height(26.dp),
            )
        }
    }
}

@Composable
private fun ChatMessagePlaque(
    message: AllianceMessage,
    alliance: Alliance,
    isOwn: Boolean,
    ownAccent: Color,
) {
    val member = alliance.member(message.senderId)
    // Ник участника, а для ИИ-сообщений бывшего участника — сохранённый ник.
    val senderName = localizedCommanderName(
        member?.nickname ?: message.senderName.ifBlank { message.senderId },
    )
    val plaqueAccent = when {
        isOwn -> ownAccent
        member != null -> member.faction.visorAccent()
        else -> VisorColors.VesperaAccent
    }
    val timeText = remember(message.timestamp) {
        if (message.timestamp > 0L) {
            SimpleDateFormat("HH:mm", Locale.US).format(Date(message.timestamp))
        } else {
            "--:--"
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (isOwn) plaqueAccent.copy(alpha = 0.08f) else VisorColors.Void.copy(alpha = 0.72f),
                RoundedCornerShape(2.dp),
            )
            .border(1.dp, plaqueAccent.copy(alpha = if (isOwn) 0.42f else 0.24f), RoundedCornerShape(2.dp)),
    ) {
        Box(
            Modifier
                .width(2.dp)
                .heightIn(min = 32.dp)
                .background(plaqueAccent),
        )
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 7.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                member?.let {
                    VisorIcon(
                        imageVector = VisorIcons.factionEmblem(it.faction),
                        tint = plaqueAccent,
                        size = 10.dp,
                    )
                }
                VisorText(
                    if (isOwn) "$senderName (ВЫ)" else senderName,
                    style = VisorType.micro,
                    color = plaqueAccent,
                    modifier = Modifier.weight(1f),
                )
                if (member?.ai == true) {
                    VisorBadge(text = "ИИ", color = VisorColors.TextDim)
                }
                if (member != null && member.role != AllianceRole.MEMBER) {
                    VisorBadge(
                        text = member.role.displayName.uppercase(Locale.US),
                        color = VisorColors.VoidCores,
                    )
                }
                VisorText(timeText, style = VisorType.micro, color = VisorColors.TextDim)
            }
            VisorText(
                message.text,
                style = VisorType.body,
                color = VisorColors.TextPrimary,
                maxLines = 4,
            )
        }
    }
}

@Composable
private fun NoAllianceBody(
    state: GameState,
    accent: Color,
    allianceNameInput: String,
    onAllianceNameChange: (String) -> Unit,
    allianceTagInput: String,
    onAllianceTagChange: (String) -> Unit,
    onJoinAlliance: (String) -> Unit,
    onCreateAlliance: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        VisorText("ВЫ НЕ СОСТОИТЕ В АЛЬЯНСЕ", style = VisorType.micro, color = VisorColors.TextDim)
        state.alliances.take(8).forEach { candidate ->
            val leadFaction = candidate.members.firstOrNull()?.faction ?: Faction.AEGIS
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.Void.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.factionEmblem(leadFaction),
                    tint = leadFaction.visorAccent(),
                    size = 13.dp,
                )
                VisorText(
                    "[${candidate.tag}] ${localizedAllianceName(candidate.name)} · ${candidate.members.size} уч.",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorButton(
                    label = "ВСТУПИТЬ",
                    accent = accent,
                    onClick = { onJoinAlliance(candidate.id) },
                    modifier = Modifier.width(84.dp).height(20.dp),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(VisorColors.Hairline))
        VisorText("СОЗДАТЬ НОВЫЙ АЛЬЯНС", style = VisorType.micro, color = VisorColors.TextDim)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicTextField(
                value = allianceNameInput,
                onValueChange = { onAllianceNameChange(it.take(32)) },
                singleLine = true,
                cursorBrush = SolidColor(accent),
                textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                modifier = Modifier
                    .weight(1f)
                    .background(VisorColors.Void, RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                decorationBox = { inner ->
                    if (allianceNameInput.isBlank()) VisorText("НАЗВАНИЕ", style = VisorType.micro, color = VisorColors.TextDim)
                    inner()
                },
            )
            BasicTextField(
                value = allianceTagInput,
                onValueChange = { onAllianceTagChange(it.take(6).uppercase(Locale.US)) },
                singleLine = true,
                cursorBrush = SolidColor(accent),
                textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                modifier = Modifier
                    .width(84.dp)
                    .background(VisorColors.Void, RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                decorationBox = { inner ->
                    if (allianceTagInput.isBlank()) VisorText("ТЕГ", style = VisorType.micro, color = VisorColors.TextDim)
                    inner()
                },
            )
            VisorButton(
                label = "СОЗДАТЬ",
                accent = accent,
                enabled = allianceNameInput.trim().isNotEmpty() && allianceTagInput.trim().isNotEmpty(),
                onClick = { onCreateAlliance(allianceNameInput.trim(), allianceTagInput.trim()) },
                modifier = Modifier.width(84.dp).height(24.dp),
            )
        }
    }
}

/**
 * [V30-01] Русские имена ИИ-командиров и NPC-игроков.
 * Сид `core` хранит английские ники; UI показывает русскую форму.
 */
private fun localizedCommanderName(nickname: String): String = when (nickname.trim()) {
    "Iris Vale" -> "Ирис Вейл"
    "Galen Rook" -> "Гален Рук"
    "Krios Dain" -> "Криос Дейн"
    "Mimir Ash" -> "Мимир Эш"
    "Erebus Thorn" -> "Эребус Торн"
    "Warden Kael" -> "Страж Каэль"
    else -> nickname
}

/**
 * [V9-11] Скрывает захардкоженные синтетические ИИ-реплики в чате альянса,
 * оставляя реальные сообщения игрока и системные отклики дипломатии.
 */
private fun isSyntheticChatMessage(message: AllianceMessage): Boolean =
    message.senderId.startsWith("ai_") ||
        message.id.startsWith("ai_welcome_") ||
        message.id.startsWith("ai_msg_")
