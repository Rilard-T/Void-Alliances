package com.voidalliances.core.server

import com.voidalliances.core.alliance.AllianceAi
import com.voidalliances.core.alliance.AllianceApplications
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceMessage
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.tutorial.Prologue
import com.voidalliances.core.tutorial.PrologueStep
import com.voidalliances.core.tutorial.PrologueTracker

/**
 * Профиль игрока, альянсы и пролог (Шаг 2 рефакторинга: 1-в-1 перенос из
 * [LocalAuthoritativeServer], логика и сообщения не менялись).
 *
 * Команды идут через [ServerContext.mutate] (догон времени + publish + persist);
 * [applyPrologue] использует фасад и `advance`, поэтому остался internal-методом
 * обработчика.
 */
internal class ProfileAndAllianceHandler(private val ctx: ServerContext) {

    /**
     * Стартовый экран: имя командира и выбор расы.
     *
     * Сервер принимает только валидное имя и известную фракцию, поэтому клиент
     * не может записать пустой ник или «чужую» расу из запроса.
     */
    suspend fun initializeProfile(nickname: String, faction: Faction): GameState = ctx.mutate { current, _ ->
        val clean = nickname.trim().replace("\n", " ").take(18)
        if (clean.length < 2) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Имя командира должно быть не короче 2 символов")
        }
        // V11-10: столица игрока должна принадлежать выбранному виду. Сид
        // создаёт её под VESPERA, поэтому новый сейв с XYLAR/AEGIS получал
        // чужую фракцию, биом и текстуру домашней планеты.
        val capital = current.planets.firstOrNull {
            it.ownerId == current.player.id && it.capitalFaction != null
        }
        current.copy(
            player = current.player.copy(nickname = clean, faction = faction),
            planets = if (capital == null) {
                current.planets
            } else {
                current.planets.map {
                    if (it.id == capital.id) {
                        it.copy(capitalFaction = faction, biome = faction.startBiome)
                    } else {
                        it
                    }
                }
            },
            profileInitialized = true
        )
    }

    suspend fun createAlliance(name: String, tag: String): GameState = ctx.mutate { current, now ->
        val cleanName = name.trim().replace('\n', ' ').take(32)
        val cleanTag = tag.trim().uppercase().replace(Regex("\\s+"), "").take(8)
        if (cleanName.length < 2) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Название альянса должно быть не короче 2 символов")
        }
        if (cleanTag.length < 2) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Тег альянса должен быть не короче 2 символов")
        }
        if (current.playerAlliance() != null) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Игрок уже состоит в альянсе")
        }
        if (!com.voidalliances.core.model.AllianceRules.canJoinAlliance(current.player.id, current.player.faction)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Пираты не могут состоять в альянсе")
        }
        if (current.alliances.any { it.tag.equals(cleanTag, ignoreCase = true) }) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Тег альянса уже занят")
        }
        val rawAlliance = Alliance(
            id = ctx.entityId("alliance"),
            name = cleanName,
            tag = cleanTag,
            leaderId = current.player.id,
            members = listOf(
                AllianceMember(
                    playerId = current.player.id,
                    nickname = current.player.nickname,
                    faction = current.player.faction,
                    role = AllianceRole.LEADER,
                    joinedAt = now
                )
            ),
            createdAt = now
        )
        val alliance = AllianceAi.bootstrapPlayerAlliance(
            alliance = rawAlliance,
            playerFaction = current.player.faction,
            seed = current.worldSeed,
            now = now
        )
        current.copy(
            alliances = current.alliances + alliance,
            player = current.player.copy(allianceTag = cleanTag)
        )
    }

    suspend fun joinAlliance(allianceId: String): GameState = ctx.mutate { current, now ->
        val alliance = current.alliances.firstOrNull { it.id == allianceId }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Альянс $allianceId не найден")
        if (current.playerAlliance() != null) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Игрок уже состоит в альянсе")
        }
        if (!com.voidalliances.core.model.AllianceRules.canJoinAlliance(current.player.id, current.player.faction)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Пираты не могут состоять в альянсе")
        }
        if (alliance.contains(current.player.id)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Игрок уже в этом альянсе")
        }
        val member = AllianceMember(
            playerId = current.player.id,
            nickname = current.player.nickname,
            faction = current.player.faction,
            role = AllianceRole.MEMBER,
            joinedAt = now
        )
        val updated = alliance.copy(members = alliance.members + member)
        current.copy(
            alliances = current.alliances.map { if (it.id == allianceId) updated else it },
            player = current.player.copy(allianceTag = alliance.tag)
        )
    }

    suspend fun leaveAlliance(): GameState = ctx.mutate { current, _ ->
        val alliance = current.playerAlliance()
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Игрок не состоит в альянсе")
        val remaining = alliance.members.filterNot { it.playerId == current.player.id }
        val updatedAlliances = if (remaining.isEmpty()) {
            current.alliances.filterNot { it.id == alliance.id }
        } else {
            val newLeaderId = if (alliance.leaderId == current.player.id) remaining.first().playerId else alliance.leaderId
            current.alliances.map { existing ->
                if (existing.id != alliance.id) existing
                else existing.copy(
                    leaderId = newLeaderId,
                    members = remaining.map { member ->
                        if (member.playerId == newLeaderId && alliance.leaderId == current.player.id) {
                            member.copy(role = AllianceRole.LEADER)
                        } else member
                    }
                )
            }
        }
        current.copy(
            alliances = updatedAlliances,
            player = current.player.copy(allianceTag = null)
        )
    }

    suspend fun sendAllianceMessage(text: String): GameState = ctx.mutate { current, now ->
        val alliance = current.playerAlliance()
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Игрок не состоит в альянсе")
        val clean = text.trim().take(500)
        if (clean.isBlank()) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Сообщение не может быть пустым")
        }
        val message = AllianceMessage(
            id = ctx.entityId("msg"),
            senderId = current.player.id,
            senderName = current.player.nickname,
            text = clean,
            timestamp = now
        )
        val updated = alliance.copy(
            messages = (alliance.messages + message).takeLast(ctx.balance().allianceAi.maxMessages),
            // Антиспам-кулдаун ИИ-чата считается от живого сообщения игрока.
            lastMessageAt = now
        )
        current.copy(alliances = current.alliances.map { if (it.id == alliance.id) updated else it })
    }

    suspend fun acceptAllianceApplication(applicationId: String): GameState = ctx.mutate { current, now ->
        AllianceApplications.accept(current, current.player.id, applicationId, now, ctx.balance().allianceAi).stateOrThrow()
    }

    suspend fun rejectAllianceApplication(applicationId: String): GameState = ctx.mutate { current, _ ->
        AllianceApplications.reject(current, current.player.id, applicationId).stateOrThrow()
    }

    suspend fun markPrologueStep(step: PrologueStep): GameState = ctx.mutate { current, now ->
        applyPrologue(current, setOf(step), now)
    }

    suspend fun dismissPrologue(): GameState = ctx.mutate { current, now ->
        if (current.prologue.dismissed && current.player.prologueDismissed) {
            current
        } else {
            current.copy(
                prologue = current.prologue.copy(dismissed = true, updatedAt = now),
                player = current.player.copy(prologueDismissed = true)
            )
        }
    }

    /**
     * Награда шага 7-шагового пролога.
     *
     * Сервер сам проверяет выполнение шага по состоянию мира и запрещает
     * повторный сбор. Ресурсы идут на склад домашней (столичной) колонии, а
     * если её нет — на первую доступную; VC начисляются в профиль.
     */
    suspend fun claimPrologueReward(stepId: String): GameState = ctx.mutate { current, _ ->
        val rule = current.balanceConfig.prologue.steps.firstOrNull { it.id == stepId }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Шаг пролога не найден")
        if (stepId in current.player.claimedPrologueSteps) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Награда шага уже получена")
        }
        if (!PrologueTracker.stepDone(current, stepId)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Шаг пролога ещё не выполнен")
        }
        val target = current.planets.firstOrNull {
            it.ownerId == current.player.id && it.capitalFaction != null
        } ?: current.planets.firstOrNull { it.ownerId == current.player.id }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Нет доступной колонии для награды")
        val reward = rule.reward
        current.copy(
            planets = current.planets.map {
                if (it.id == target.id) it.copy(resources = it.resources + reward) else it
            },
            player = current.player.copy(
                voidCores = current.player.voidCores + rule.rewardVoidCores.coerceAtLeast(0L),
                claimedPrologueSteps = current.player.claimedPrologueSteps + stepId
            )
        )
    }

    suspend fun setAllianceDiplomacy(targetPlayerId: String, status: DiplomaticStatus): GameState = ctx.mutate { current, now ->
        val alliance = current.playerAlliance()
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Игрок не состоит в альянсе")
        if (!alliance.isOfficerOrLeader(current.player.id)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Недостаточно прав для изменения дипломатии")
        }
        val target = targetPlayerId.trim()
        if (target.isBlank()) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Не указан игрок")
        }
        val targetLabel = current.alliances.firstOrNull { it.id == target }?.let { "[${it.tag}] ${it.name}" }
            ?: current.otherPlayers.firstOrNull { it.id == target }?.nickname
            ?: target
        var updated = alliance.copy(diplomacy = alliance.diplomacy + (target to status))
        AllianceAi.diplomacyAckMessage(updated, targetLabel, status, current.worldSeed, now)?.let { ack ->
            updated = updated.copy(
                messages = (updated.messages + ack).takeLast(ctx.balance().allianceAi.maxMessages),
                lastMessageAt = now
            )
        }
        current.copy(alliances = current.alliances.map { if (it.id == alliance.id) updated else it })
    }

    /**
     * Отмечает шаги пролога и пишет их в журнал событий.
     *
     * Идемпотентно: уже отмеченные шаги и отключённый пролог ничего не
     * меняют, поэтому повторный вызов с тем же временем безопасен.
     */
    internal fun applyPrologue(state: GameState, steps: Set<PrologueStep>, now: Long): GameState {
        if (steps.isEmpty() || state.prologue.isComplete) return state
        var progress = state.prologue
        val events = mutableListOf<EmpireEvent>()
        steps.sortedBy { it.ordinal }.forEach { step ->
            val next = Prologue.mark(progress, step, now)
            if (next != progress) {
                progress = next
                events += EmpireEvent(
                    id = "evt_prologue_${step.name}",
                    timestamp = now,
                    kind = EmpireEventKind.PROLOGUE_STEP,
                    title = "ПРОЛОГ: ${step.displayName}",
                    detail = step.hint
                )
            }
        }
        if (events.isEmpty()) return state
        return state.copy(
            prologue = progress,
            empireEvents = (state.empireEvents + events).takeLast(80)
        )
    }
}