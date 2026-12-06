package com.voidalliances.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.voidalliances.core.alliance.AllianceApplications
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMessage
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.DiplomaticStatus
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

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .zIndex(30f)
            .background(VisorColors.Void.copy(alpha = 0.96f))
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        val spec = remember(maxWidth, maxHeight) { HudLayoutSpec.from(maxWidth, maxHeight) }
        val maxPanelHeight = (maxHeight * 0.94f).coerceAtLeast(180.dp)
        VisorPanel(
            accent = VisorColors.VesperaSecondary,
            containerAlpha = 0.98f,
            consumeClicks = true,
            contentPadding = PaddingValues(10.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = spec.modalMaxWidth.coerceAtMost(560.dp))
                .heightIn(max = maxPanelHeight),
        ) {
            // Закреплённая шапка
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorIcon(
                    imageVector = VisorIcons.factionEmblem(state.player.faction),
                    tint = VisorColors.VesperaSecondary,
                    size = 15.dp,
                )
                VisorText(
                    if (alliance != null) "[${alliance.tag}] ${alliance.name.uppercase(Locale.US)}" else "АЛЬЯНС",
                    style = VisorType.title,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (alliance != null) {
                    VisorBadge(
                        text = "${alliance.members.size} УЧ.",
                        color = VisorColors.VesperaAccent,
                    )
                }
                VisorButton(
                    label = "[ X ]",
                    accent = VisorColors.TextDim,
                    onClick = onClose,
                    modifier = Modifier.width(44.dp).height(20.dp),
                )
            }

            Spacer(Modifier.height(6.dp))

            if (alliance == null) {
                NoAllianceBody(
                    state = state,
                    allianceNameInput = allianceNameInput,
                    onAllianceNameChange = onAllianceNameChange,
                    allianceTagInput = allianceTagInput,
                    onAllianceTagChange = onAllianceTagChange,
                    onJoinAlliance = onJoinAlliance,
                    onCreateAlliance = onCreateAlliance,
                    modifier = Modifier.weight(1f, fill = false),
                )
            } else {
                // Компактные вкладки (ЧАТ по умолчанию)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AllianceTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        VisorButton(
                            label = when {
                                tab == AllianceTab.CHAT -> "${tab.label} (${alliance.messages.size})"
                                // Компактный бейдж активных заявок на вкладке СОСТАВ.
                                tab == AllianceTab.MEMBERS && alliance.pendingApplications.isNotEmpty() ->
                                    "${tab.label} +${alliance.pendingApplications.size}"
                                else -> tab.label
                            },
                            accent = if (selected) VisorColors.VesperaAccent else VisorColors.TextDim,
                            onClick = { activeTab = tab },
                            modifier = Modifier.weight(1f).height(20.dp),
                        )
                    }
                }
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
                                onAccept = onAcceptApplication,
                                onReject = onRejectApplication,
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
                                        member.nickname,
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
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (state.otherPlayers.isEmpty()) {
                                VisorText("НЕТ ДРУГИХ ИГРОКОВ В СЕКТОРЕ", style = VisorType.micro, color = VisorColors.TextDim)
                            } else {
                                state.otherPlayers.take(8).forEach { other ->
                                    val status = alliance.diplomacy[other.id] ?: DiplomaticStatus.NEUTRAL
                                    val statusColor = when (status) {
                                        DiplomaticStatus.ALLY -> VisorColors.VesperaAccent
                                        DiplomaticStatus.NEUTRAL -> VisorColors.TextDim
                                        DiplomaticStatus.ENEMY -> VisorColors.ProgressAttack
                                    }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .background(VisorColors.Void.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                                            .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VisorIcon(
                                            imageVector = VisorIcons.factionEmblem(other.faction),
                                            tint = other.faction.visorAccent(),
                                            size = 12.dp,
                                        )
                                        VisorText(
                                            other.nickname,
                                            style = VisorType.micro,
                                            color = VisorColors.TextPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        VisorBadge(text = status.displayName.uppercase(Locale.US), color = statusColor)
                                        VisorButton(label = "С", accent = VisorColors.VesperaAccent, onClick = { onSetDiplomacy(other.id, DiplomaticStatus.ALLY) }, modifier = Modifier.width(24.dp).height(18.dp))
                                        VisorButton(label = "Н", accent = VisorColors.TextDim, onClick = { onSetDiplomacy(other.id, DiplomaticStatus.NEUTRAL) }, modifier = Modifier.width(24.dp).height(18.dp))
                                        VisorButton(label = "В", accent = VisorColors.ProgressAttack, onClick = { onSetDiplomacy(other.id, DiplomaticStatus.ENEMY) }, modifier = Modifier.width(24.dp).height(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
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
    onAccept: (String) -> Unit,
    onReject: (String) -> Unit,
) {
    val applications = alliance.pendingApplications
    if (applications.isEmpty()) return
    val rules = remember { BalanceConfig.AllianceAiRules() }
    val isLeader = AllianceApplications.canDecide(alliance, localPlayerId)
    val hasRoom = AllianceApplications.hasRoom(alliance, rules)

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
        val expired = AllianceApplications.isExpired(application, nowMs, rules)
        val remainingMin = ceil(AllianceApplications.remainingMs(application, nowMs, rules) / 60_000.0).toInt()
        val statusText = if (expired) "ИСТЕКАЕТ" else "ОСТАЛОСЬ ${remainingMin} МИН"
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
                    if (application.ai) "${application.nickname} · ИИ" else application.nickname,
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    maxLines = 1,
                )
                VisorText(
                    "${application.faction.displayName.uppercase(Locale.US)} · $statusText",
                    style = VisorType.micro,
                    color = if (expired) VisorColors.ProgressAttack else VisorColors.TextDim,
                    maxLines = 1,
                )
            }
            if (isLeader) {
                VisorButton(
                    label = "ПРИНЯТЬ",
                    accent = if (hasRoom && !expired) VisorColors.VesperaAccent else VisorColors.TextDim,
                    enabled = hasRoom && !expired,
                    onClick = { onAccept(application.id) },
                    modifier = Modifier.width(68.dp).height(20.dp),
                )
                VisorButton(
                    label = "ОТКЛОНИТЬ",
                    accent = VisorColors.ProgressAttack,
                    onClick = { onReject(application.id) },
                    modifier = Modifier.width(80.dp).height(20.dp),
                )
            } else {
                VisorBadge(text = "ОЖИДАЕТ", color = VisorColors.TextDim)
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
    val messages = remember(alliance.messages) { alliance.messages.takeLast(30) }
    val scrollState = rememberScrollState()
    LaunchedEffect(messages.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Прокручиваемая лента компактных плашек сообщений
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(min = 64.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (messages.isEmpty()) {
                VisorText(
                    "КАНАЛ ЧИСТ · НАПИШИТЕ СОЮЗНИКАМ ПЕРВОЕ СООБЩЕНИЕ",
                    style = VisorType.micro,
                    color = VisorColors.TextDim,
                    maxLines = 2,
                )
            } else {
                messages.forEach { message ->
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
                    .background(VisorColors.Void.copy(alpha = 0.92f), RoundedCornerShape(2.dp))
                    .border(
                        1.dp,
                        if (nearLimit) VisorColors.VesperaSecondary else VisorColors.Hairline,
                        RoundedCornerShape(2.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                BasicTextField(
                    value = messageInput,
                    onValueChange = onMessageInputChange,
                    singleLine = true,
                    cursorBrush = SolidColor(VisorColors.VesperaAccent),
                    textStyle = VisorType.body.copy(color = VisorColors.TextPrimary),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (messageInput.isEmpty()) {
                            VisorText("СООБЩЕНИЕ В КАНАЛ АЛЬЯНСА...", style = VisorType.micro, color = VisorColors.TextDim)
                        }
                        inner()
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
                onClick = onSend,
                modifier = Modifier.width(64.dp).height(24.dp),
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
    val senderName = member?.nickname ?: message.senderName.ifBlank { message.senderId }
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
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(VisorColors.Void.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                    .border(1.dp, VisorColors.Hairline, RoundedCornerShape(2.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisorText(
                    "[${candidate.tag}] ${candidate.name} · ${candidate.members.size} уч.",
                    style = VisorType.micro,
                    color = VisorColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                VisorButton(
                    label = "ВСТУПИТЬ",
                    accent = VisorColors.VesperaAccent,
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
                cursorBrush = SolidColor(VisorColors.VesperaAccent),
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
                cursorBrush = SolidColor(VisorColors.VesperaAccent),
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
                accent = VisorColors.VesperaAccent,
                enabled = allianceNameInput.trim().isNotEmpty() && allianceTagInput.trim().isNotEmpty(),
                onClick = { onCreateAlliance(allianceNameInput.trim(), allianceTagInput.trim()) },
                modifier = Modifier.width(84.dp).height(24.dp),
            )
        }
    }
}
