package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceApplication
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceMessage
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.TroopType

/**
 * Лёгкая детерминированная симуляция ИИ-участников альянсов.
 *
 * Никакого тяжёлого симулирования всей вселенной: в каждом окне времени
 * (окно = `createdAt + k * intervalMs`) ИИ-кандидат может подать заявку,
 * ИИ-лидер может принять созревшую заявку, участники пишут короткие
 * сообщения в общий чат, а ИИ-союзники один раз поддерживают игрока
 * при налёте.
 *
 * Все решения — чистая функция от `(seed, allianceId, окно)`: повторный тик
 * с тем же временем не создаёт дублей (id заявок/сообщений включают окно),
 * поэтому офлайн-догон и перезапуск сервера не зашумляют ленту.
 *
 * Инварианты:
 *  - `Math.random()` не используется, всё считается из [GameState.worldSeed];
 *  - сообщения уважают лимит длины и антиспам-кулдаун из
 *    [BalanceConfig.AllianceAiRules];
 *  - поддержка ограничена [BalanceConfig.AllianceAiRules.maxSupportPerRaid]
 *    и одним окном прав на налёт.
 */
object AllianceAi {

    /** Сид для миров без явного `worldSeed` (старые сейвы). */
    const val DEFAULT_SEED = 20251206L

    /** Кандидат-ИИ: стабильный id, ник и каноническая фракция. */
    data class Persona(val id: String, val nickname: String, val faction: Faction)

    /** Пул ИИ-кандидатов: по три на каждую каноническую фракцию. */
    val PERSONAS: List<Persona> = listOf(
        Persona("ai_nyx", "Nyx Ardent", Faction.VESPERA),
        Persona("ai_sable", "Sable Vex", Faction.VESPERA),
        Persona("ai_quill", "Quill Marr", Faction.VESPERA),
        Persona("ai_brann", "Brann Holt", Faction.AEGIS),
        Persona("ai_iris", "Iris Vale", Faction.AEGIS),
        Persona("ai_galen", "Galen Rook", Faction.AEGIS),
        Persona("ai_krios", "Krios Dain", Faction.XYLAR),
        Persona("ai_mimir", "Mimir Ash", Faction.XYLAR),
        Persona("ai_erebus", "Erebus Thorn", Faction.XYLAR)
    )

    private val CHAT_LINES: Map<Faction, List<String>> = mapOf(
        Faction.VESPERA to listOf(
            "Торговый узел приносит стабильный доход.",
            "Караваны идут по расписанию, склад полон.",
            "Биом даёт профильный ресурс — используйте это."
        ),
        Faction.AEGIS to listOf(
            "Держим орбиту: турели готовы к налёту.",
            "Щиты и броня крепче — меняемся флотом на защиту.",
            "Гарнизон пополнен, колония под контролем."
        ),
        Faction.XYLAR to listOf(
            "Флот уходит к сигналу, охрана слабая.",
            "Урон решает бой, не тяните с атакой.",
            "Аномалия рядом — забираем награду."
        ),
        Faction.PIRATES to listOf("Держите склад прикрытым.")
    )

    /**
     * Прогоняет ИИ-решения до [now].
     *
     * @return новое состояние, если что-то изменилось; иначе тот же объект.
     */
    fun tick(state: GameState, now: Long, rules: BalanceConfig.AllianceAiRules): GameState {
        if (state.alliances.isEmpty() || now <= 0L) return state
        val seed = if (state.worldSeed != 0L) state.worldSeed else DEFAULT_SEED
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        val events = mutableListOf<EmpireEvent>()
        val activeRaidIds = state.activeRaids.map { it.id }.toSet()
        var changed = false

        var alliances = state.alliances.map { alliance ->
            var updated = alliance
            // Поддержка относится к текущим налётам: старые записи не копим.
            if (updated.supportGiven.keys.any { it !in activeRaidIds }) {
                updated = updated.copy(supportGiven = updated.supportGiven.filterKeys { it in activeRaidIds })
                changed = true
            }

            // 1. Заявки на вступление от ИИ-кандидатов.
            recentWindows(updated.createdAt, now, rules.applicationIntervalMs, rules.maxCatchUpWindows)
                .forEach { window ->
                    val windowEnd = updated.createdAt + (window + 1) * rules.applicationIntervalMs
                    if (windowEnd > now) return@forEach
                    if (now - windowEnd >= rules.applicationExpireMs) return@forEach
                    if (updated.members.size + updated.pendingApplications.size >= rules.maxMembers) return@forEach
                    val persona = PERSONAS[index(seed, SALT_APPLY, window, updated.id, PERSONAS.size)]
                    val applicationId = "ai_app_${updated.id}_$window"
                    if (updated.contains(persona.id)) return@forEach
                    if (applicationId in updated.resolvedApplicationIds) return@forEach
                    if (updated.pendingApplications.any { it.id == applicationId || it.playerId == persona.id }) return@forEach
                    if (roll(seed, SALT_APPLY_ROLL, window, updated.id) > rules.applicationChance) return@forEach
                    updated = updated.copy(
                        pendingApplications = updated.pendingApplications + AllianceApplication(
                            id = applicationId,
                            playerId = persona.id,
                            nickname = persona.nickname,
                            faction = persona.faction,
                            appliedAt = windowEnd,
                            ai = true
                        )
                    )
                    changed = true
                }

            // 2. ИИ-лидер принимает созревшие заявки; остальные ждут/истекают.
            val awaiting = mutableListOf<AllianceApplication>()
            val resolvedNow = mutableListOf<String>()
            updated.pendingApplications.forEach { application ->
                val age = now - application.appliedAt
                val leaderIsAi = updated.member(updated.leaderId)?.ai == true
                if (age >= rules.applicationExpireMs) {
                    resolvedNow += application.id
                    changed = true // истекла, просто не переносим дальше
                    return@forEach
                }
                val accept = leaderIsAi &&
                    age >= rules.applicationDecisionMs &&
                    updated.members.size < rules.maxMembers &&
                    roll(
                        seed,
                        SALT_DECIDE,
                        (application.appliedAt / rules.applicationIntervalMs).toInt(),
                        application.id
                    ) <= ACCEPT_CHANCE
                if (!accept) {
                    awaiting += application
                    return@forEach
                }
                resolvedNow += application.id
                updated = updated.copy(
                    members = updated.members + AllianceMember(
                        playerId = application.playerId,
                        nickname = application.nickname,
                        faction = application.faction,
                        role = AllianceRole.MEMBER,
                        joinedAt = now,
                        ai = true
                    )
                )
                changed = true
                events += EmpireEvent(
                    id = "evt_ai_join_${application.id}",
                    timestamp = now,
                    kind = EmpireEventKind.ALLIANCE_MEMBER_JOINED,
                    title = "АЛЬЯНС ${updated.tag}: +${application.nickname}",
                    detail = "${application.faction.displayNameRu} · ${updated.members.size}/${rules.maxMembers}"
                )
            }
            if (awaiting.size != updated.pendingApplications.size || resolvedNow.isNotEmpty()) {
                updated = updated.copy(
                    pendingApplications = awaiting,
                    resolvedApplicationIds = (updated.resolvedApplicationIds + resolvedNow).toList().takeLast(64).toSet()
                )
            }

            // 3. Общий чат: короткие детерминированные реплики с кулдауном.
            recentWindows(updated.createdAt, now, rules.chatIntervalMs, rules.maxCatchUpWindows)
                .forEach { window ->
                    val timestamp = updated.createdAt + (window + 1) * rules.chatIntervalMs
                    // Окно ещё не закрылось: реплика не должна улетать в будущее.
                    if (timestamp > now) return@forEach
                    val messageId = "ai_msg_${updated.id}_$window"
                    if (updated.messages.any { it.id == messageId }) return@forEach
                    val aiMembers = updated.aiMembers
                    if (aiMembers.isEmpty()) return@forEach
                    if (roll(seed, SALT_CHAT, window, updated.id) > rules.chatChance) return@forEach
                    if (timestamp - updated.lastMessageAt < rules.chatCooldownMs) return@forEach
                    val member = aiMembers[index(seed, SALT_CHAT_AUTHOR, window, updated.id, aiMembers.size)]
                    val lines = CHAT_LINES[member.faction] ?: CHAT_LINES.getValue(Faction.AEGIS)
                    val text = lines[index(seed, SALT_CHAT_TEXT, window, updated.id, lines.size)]
                        .take(rules.maxChatLength.coerceAtLeast(1))
                    updated = updated.copy(
                        messages = (updated.messages + AllianceMessage(
                            id = messageId,
                            senderId = member.playerId,
                            senderName = member.nickname,
                            text = text,
                            timestamp = timestamp.coerceAtMost(now)
                        )).takeLast(rules.maxMessages.coerceAtLeast(1)),
                        lastMessageAt = timestamp.coerceAtMost(now)
                    )
                    changed = true
                }

            updated
        }

        // 4. Совместная поддержка: ИИ-союзники усиливают гарнизон при налёте.
        alliances.firstOrNull { it.contains(state.player.id) }?.let { playerAlliance ->
            val aiCount = playerAlliance.aiMembers.size
            // Одна величина на всё: не больше стольких союзников поддерживают
            // налёт, и именно их число даёт десант (не сырой состав альянса).
            val allowed = minOf(aiCount, rules.maxSupportPerRaid.coerceAtLeast(0))
            if (allowed > 0) {
                var support = playerAlliance
                state.activeRaids.forEach { raid ->
                    val planet = planets[raid.targetPlanetId] ?: return@forEach
                    if (planet.ownerId != state.player.id) return@forEach
                    val given = support.supportGiven[raid.id] ?: 0
                    val supporting = allowed - given
                    if (supporting <= 0) return@forEach
                    // Антиспам: после любой поддержки выжидаем кулдаун.
                    if (support.lastSupportAt > 0L &&
                        now - support.lastSupportAt < rules.supportCooldownMs
                    ) {
                        return@forEach
                    }
                    // Прибавка десанта считается от тех же поддержавших союзников,
                    // которых записываем в `supportGiven`, а не от всего состава.
                    val reinforcing = rules.supportTroops.coerceAtLeast(0) * supporting
                    if (reinforcing <= 0) return@forEach
                    val garrison = planet.garrison[TroopType.INFANTRY] ?: 0
                    planets[planet.id] = planet.copy(
                        garrison = planet.garrison + (TroopType.INFANTRY to garrison + reinforcing)
                    )
                    support = support.copy(
                        supportGiven = support.supportGiven + (raid.id to allowed),
                        lastSupportAt = now
                    )
                    changed = true
                    events += EmpireEvent(
                        id = "evt_ai_support_${raid.id}",
                        timestamp = now,
                        kind = EmpireEventKind.ALLIANCE_SUPPORT,
                        title = "СОЮЗНИКИ ПОДДЕРЖАЛИ ${planet.name.uppercase()}",
                        detail = "+$reinforcing ДЕСАНТ · ${support.tag} · НАЛЁТ ${raid.raidPower}",
                        planetId = planet.id
                    )
                }
                if (support !== playerAlliance) {
                    alliances = alliances.map { if (it.id == support.id) support else it }
                }
            }
        }

        if (!changed) return state
        val existingEventIds = state.empireEvents.mapTo(HashSet()) { it.id }
        val uniqueNewEvents = events.filter { it.id !in existingEventIds }.distinctBy { it.id }
        return state.copy(
            alliances = alliances,
            planets = state.planets.map { planets[it.id] ?: it },
            empireEvents = (state.empireEvents + uniqueNewEvents).takeLast(MAX_EVENTS)
        )
    }

    /**
     * Заполняет созданный игроком альянс стартовыми ИИ-союзниками, приветствием
     * в чате и одной входящей заявкой для лидера, полностью детерминированно по [seed].
     */
    fun bootstrapPlayerAlliance(
        alliance: Alliance,
        playerFaction: Faction,
        seed: Long,
        now: Long
    ): Alliance {
        val effectiveSeed = if (seed != 0L) seed else DEFAULT_SEED
        var updated = alliance
        if (updated.aiMembers.isEmpty()) {
            val candidates = PERSONAS.filter { persona -> !updated.contains(persona.id) }
            val ordered = candidates.filter { it.faction == playerFaction } +
                candidates.filter { it.faction != playerFaction }
            if (ordered.isNotEmpty()) {
                val start = index(effectiveSeed, SALT_BOOTSTRAP, 0, updated.id, ordered.size)
                val rotated = ordered.indices.map { offset -> ordered[(start + offset) % ordered.size] }
                val starters = rotated.take(2)
                updated = updated.copy(
                    members = updated.members + starters.map { persona ->
                        AllianceMember(
                            playerId = persona.id,
                            nickname = persona.nickname,
                            faction = persona.faction,
                            role = AllianceRole.MEMBER,
                            joinedAt = now,
                            ai = true
                        )
                    }
                )
            }
        }
        if (updated.pendingApplications.isEmpty()) {
            val appCandidates = PERSONAS.filter { persona -> !updated.contains(persona.id) }
            if (appCandidates.isNotEmpty()) {
                val applicant = appCandidates[index(effectiveSeed, SALT_BOOTSTRAP, 1, updated.id, appCandidates.size)]
                updated = updated.copy(
                    pendingApplications = listOf(
                        AllianceApplication(
                            id = "ai_app_init_${updated.id}",
                            playerId = applicant.id,
                            nickname = applicant.nickname,
                            faction = applicant.faction,
                            appliedAt = now,
                            ai = true
                        )
                    )
                )
            }
        }
        if (updated.messages.isEmpty() && updated.aiMembers.isNotEmpty()) {
            val msgTimes = listOf((now - 60_000L).coerceAtLeast(0L), (now - 15_000L).coerceAtLeast(0L))
            val welcomeMessages = updated.aiMembers.take(2).mapIndexed { idx, member ->
                val lines = CHAT_LINES[member.faction] ?: CHAT_LINES.getValue(Faction.AEGIS)
                val lineIdx = index(effectiveSeed, SALT_CHAT_TEXT, idx, "${updated.id}:${member.playerId}", lines.size)
                AllianceMessage(
                    id = "ai_welcome_${updated.id}_$idx",
                    senderId = member.playerId,
                    senderName = member.nickname,
                    text = lines[lineIdx],
                    timestamp = msgTimes[idx]
                )
            }
            updated = updated.copy(
                messages = welcomeMessages,
                lastMessageAt = welcomeMessages.lastOrNull()?.timestamp ?: updated.lastMessageAt
            )
        }
        return updated
    }

    /**
     * Детерминированный отклик ИИ-союзника в чате при изменении дипломатии альянса.
     */
    fun diplomacyAckMessage(
        alliance: Alliance,
        targetLabel: String,
        status: DiplomaticStatus,
        seed: Long,
        now: Long
    ): AllianceMessage? {
        val aiMembers = alliance.aiMembers
        if (aiMembers.isEmpty()) return null
        val effectiveSeed = if (seed != 0L) seed else DEFAULT_SEED
        val member = aiMembers[index(
            effectiveSeed,
            SALT_DIPLOMACY,
            (now / 1_000L).toInt(),
            "${alliance.id}:$targetLabel:${status.name}",
            aiMembers.size
        )]
        val text = when (status) {
            DiplomaticStatus.ALLY -> "Принято: курс на $targetLabel — СОЮЗНИК. Координируем оборону."
            DiplomaticStatus.NEUTRAL -> "Принято: статус с $targetLabel — НЕЙТРАЛ. Держим дистанцию."
            DiplomaticStatus.ENEMY -> "Принято: $targetLabel отмечен как ВРАГ. Готовим флот."
        }
        val msgHash = positive(mix(effectiveSeed, SALT_DIPLOMACY, now, hash(targetLabel)))
        return AllianceMessage(
            id = "ai_dip_${alliance.id}_$msgHash",
            senderId = member.playerId,
            senderName = member.nickname,
            text = text,
            timestamp = now
        )
    }

    /** Окна решений вокруг [now]: ограниченный догон после долгого отсутствия. */
    internal fun recentWindows(
        createdAt: Long,
        now: Long,
        intervalMs: Long,
        maxCatchUpWindows: Int
    ): List<Int> {
        if (now <= createdAt || intervalMs <= 0L) return emptyList()
        val latest = ((now - createdAt) / intervalMs).toInt()
        val depth = maxCatchUpWindows.coerceIn(1, MAX_CATCH_UP)
        val first = (latest - depth + 1).coerceAtLeast(0)
        return (first..latest).toList()
    }

    private const val MAX_EVENTS = 80
    private const val MAX_CATCH_UP = 8
    private const val ACCEPT_CHANCE = 0.7

    private const val SALT_APPLY = 11L
    private const val SALT_APPLY_ROLL = 12L
    private const val SALT_DECIDE = 13L
    private const val SALT_CHAT = 21L
    private const val SALT_CHAT_AUTHOR = 22L
    private const val SALT_CHAT_TEXT = 23L
    private const val SALT_BOOTSTRAP = 31L
    private const val SALT_DIPLOMACY = 32L

    /** Детерминированный FNV-1a хеш: стабилен между JVM и Android. */
    internal fun hash(value: String): Long {
        var h = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
        value.forEach { char -> h = (h xor char.code.toLong()) * 0x100000001b3L }
        return h
    }

    internal fun mix(vararg values: Long): Long {
        var h = -0x340d631b7bdddcdbL
        values.forEach { value -> h = (h xor value) * 0x100000001b3L }
        return h
    }

    internal fun positive(value: Long): Long = value and Long.MAX_VALUE

    /** Детерминированный индекс из сида, соли, окна и id сущности. */
    internal fun index(seed: Long, salt: Long, window: Int, id: String, size: Int): Int {
        if (size <= 0) return 0
        return (positive(mix(seed, salt, window.toLong(), hash(id))) % size.toLong()).toInt()
    }

    /** Детерминированный бросок `[0..1]` из сида, соли, окна и id сущности. */
    internal fun roll(seed: Long, salt: Long, window: Int, id: String): Double =
        (positive(mix(seed, salt, window.toLong(), hash(id))) % 10_000L) / 10_000.0
}
