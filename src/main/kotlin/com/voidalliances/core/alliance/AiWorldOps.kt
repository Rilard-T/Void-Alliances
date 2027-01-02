package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.contracts.NpcBroker
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FlagshipOps
import com.voidalliances.core.model.AiSkirmish
import com.voidalliances.core.model.AiSkirmishKind
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipLoad
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RaidResolver
import com.voidalliances.core.raid.RaidShield
import com.voidalliances.core.raid.RookieShield
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * [V69a] Детерминированная симуляция живых ИИ-альянсов на 24-системной карте:
 *  - 30-минутный мировой пульс (на не-пульсовых секундных тиках возвращает `state === state`);
 *  - фазы развития мира (1..3) и тиры баз (`FRONTIER`, `STRONGHOLD`, `CAPITAL`);
 *  - анти-снежный ком (`<= 10` баз, выравнивание отстающего альянса, неприкосновенность столиц);
 *  - локальные стычки (`RELAY_CONTEST`, `PIRATE_RAID`, `BORDER_RAID`) с отбытием/возвратом отряда;
 *  - честное взаимодействие с игроком (`aiBorderTension`, репутационный порог, 0 офлайн-грифинга).
 */
object AiWorldOps {

    private const val HOUR_MS: Long = 3_600_000L
    private const val DAY_MS: Long = 24L * HOUR_MS
    private const val MAX_EVENTS: Int = 80
    private const val MAX_BATTLE_REPORTS: Int = 50
    private const val MAX_TENSION: Int = 100

    private val combatEngine = CombatEngine()
    private val INTERCEPTOR_MK1 = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val FIGHTER_MK1 = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val BOMBER_MK1 = ShipType(ShipClass.BOMBER, ShipTier.MK1)
    private val CARRIER_MK1 = ShipType(ShipClass.CARRIER, ShipTier.MK1)

    /** [V71b] Детерминированное время марша штурмового флота ИИ на захват (45–90 мин при 1x). */
    fun captureAssaultLeadMs(
        seed: Long,
        rules: BalanceConfig.AiEmpireRules = BalanceConfig.AiEmpireRules()
    ): Long {
        val minMs = rules.captureAssaultLeadMinMs.coerceAtLeast(60_000L)
        val maxMs = rules.captureAssaultLeadMaxMs.coerceAtLeast(minMs)
        val span = maxMs - minMs
        return minMs + (unitDouble(seed) * span.toDouble()).toLong()
    }

    /** [V71b] Активен ли щит передышки (`8–12 ч`) после попытки захвата ИИ у игрока или на колонии. */
    fun isPostAssaultShieldActive(player: PlayerProfile, colony: Planet, now: Long): Boolean =
        player.postAssaultShieldUntilMs > now || colony.postAssaultShieldUntilMs > now

    /** [V71b] Выполняются ли все 5 предохранителей для штурма захвата внешней колонии игрока ИИ. */
    fun canCapturePlayerColony(
        player: PlayerProfile,
        colony: Planet,
        planets: Collection<Planet>,
        homeSystemId: String,
        shieldActive: Boolean,
        now: Long,
        rules: BalanceConfig.AiEmpireRules
    ): Boolean {
        if (shieldActive) return false
        if (colony.ownerId != player.id) return false
        if (colony.systemId == "system_sol" || colony.systemId == homeSystemId) return false
        if (!colony.isCapturable) return false
        if (isPostAssaultShieldActive(player, colony, now)) return false
        val playerColonies = planets.filter { it.ownerId == player.id }
        if (playerColonies.size < rules.captureMinPlayerColonies) return false
        val playerMaxHq = playerColonies.maxOfOrNull { it.hqLevel } ?: 0
        if (playerMaxHq < rules.captureMinPlayerHq) return false
        return true
    }

    /** Целевой минимум-floor тира базы ИИ (рост никогда не уменьшает существующее). */
    enum class BaseTier(
        val hq: Int,
        val orbitalDefense: Int,
        val infantry: Int,
        val mech: Int,
        val interceptors: Int,
        val fighters: Int,
        val bombers: Int,
        val metalMine: Int,
        val storage: Int
    ) {
        FRONTIER(
            hq = 1,
            orbitalDefense = 0,
            infantry = 6,
            mech = 0,
            interceptors = 1,
            fighters = 0,
            bombers = 0,
            metalMine = 1,
            storage = 0
        ),
        STRONGHOLD(
            hq = 2,
            orbitalDefense = 1,
            infantry = 14,
            mech = 1,
            interceptors = 3,
            fighters = 1,
            bombers = 0,
            metalMine = 1,
            storage = 1
        ),
        CAPITAL(
            hq = 3,
            orbitalDefense = 2,
            infantry = 20,
            mech = 2,
            interceptors = 4,
            fighters = 2,
            bombers = 1,
            metalMine = 2,
            storage = 2
        )
    }

    /** Фаза зрелости мира (1..3) от возраста мира и максимального ШТАБА игрока. */
    fun worldPhase(
        aiWorldStartedAt: Long,
        now: Long,
        playerMaxHq: Int,
        rules: BalanceConfig.AiEmpireRules
    ): Int {
        val ageHours = if (aiWorldStartedAt > 0L && now > aiWorldStartedAt) {
            ((now - aiWorldStartedAt) / HOUR_MS).toInt()
        } else {
            0
        }
        return when {
            ageHours >= rules.capitalAgeHours || playerMaxHq >= rules.capitalPlayerHq -> 3
            ageHours >= rules.strongholdAgeHours || playerMaxHq >= rules.strongholdPlayerHq -> 2
            else -> 1
        }
    }

    /** Потолочный тир базы по фазе и флагу столицы (`CAPITAL` строго только для `capitalFaction != null`). */
    fun targetTierFor(planet: Planet, phase: Int): BaseTier =
        if (planet.capitalFaction != null) {
            if (phase >= 3) BaseTier.CAPITAL else BaseTier.STRONGHOLD
        } else {
            if (phase >= 2) BaseTier.STRONGHOLD else BaseTier.FRONTIER
        }

    /** Сопоставление генетической фракции с NPC-связным контрактов. */
    fun brokerFor(faction: Faction): NpcBroker? = when (faction) {
        Faction.AEGIS -> NpcBroker.AEGIS_UNION
        Faction.VESPERA -> NpcBroker.VESPERA_PACT
        Faction.XYLAR -> NpcBroker.XYLAR_HIVE
        Faction.PIRATES -> null
    }

    /** Фракция NPC-связного. */
    fun factionFor(broker: NpcBroker): Faction = when (broker) {
        NpcBroker.AEGIS_UNION -> Faction.AEGIS
        NpcBroker.VESPERA_PACT -> Faction.VESPERA
        NpcBroker.XYLAR_HIVE -> Faction.XYLAR
    }

    /** Средняя репутация игрока у NPC-связных, чьи фракции входят в ИИ-альянс. */
    fun allianceReputation(state: GameState, alliance: Alliance): Int {
        val brokers = alliance.members.mapNotNull { brokerFor(it.faction) }.distinct()
        if (brokers.isEmpty()) return 0
        val total = brokers.sumOf { state.contracts.standingFor(it).reputation }
        return total / brokers.size
    }

    /** Порог напряжённости для планирования AI-налёта с учётом репутации. */
    fun playerRaidThreshold(reputation: Int, rules: BalanceConfig.AiEmpireRules): Int =
        rules.playerRaidMinTension +
            (if (reputation >= 60) 20 else 0) +
            (if (reputation >= 100) 20 else 0)

    /** Обновляет `aiBorderTension` для ИИ-альянса, владеющего [targetOwnerId]. */
    fun adjustTensionForOwner(
        alliances: List<Alliance>,
        playerId: String,
        targetOwnerId: String?,
        delta: Int
    ): List<Alliance> {
        if (targetOwnerId.isNullOrBlank() || delta == 0) return alliances
        var changed = false
        val updated = alliances.map { alliance ->
            if (alliance.aiMembers.isNotEmpty() && !alliance.contains(playerId) && alliance.contains(targetOwnerId)) {
                val nextTension = (alliance.aiBorderTension + delta).coerceIn(0, MAX_TENSION)
                if (nextTension != alliance.aiBorderTension) {
                    changed = true
                    alliance.copy(aiBorderTension = nextTension)
                } else {
                    alliance
                }
            } else {
                alliance
            }
        }
        return if (changed) updated else alliances
    }

    /** Обновляет `aiBorderTension` для ИИ-альянсов, включающих фракцию связного [broker]. */
    fun adjustTensionForBroker(
        alliances: List<Alliance>,
        playerId: String,
        broker: NpcBroker,
        delta: Int
    ): List<Alliance> {
        if (delta == 0) return alliances
        val faction = factionFor(broker)
        var changed = false
        val updated = alliances.map { alliance ->
            if (alliance.aiMembers.isNotEmpty() && !alliance.contains(playerId) &&
                alliance.members.any { it.faction == faction }
            ) {
                val nextTension = (alliance.aiBorderTension + delta).coerceIn(0, MAX_TENSION)
                if (nextTension != alliance.aiBorderTension) {
                    changed = true
                    alliance.copy(aiBorderTension = nextTension)
                } else {
                    alliance
                }
            } else {
                alliance
            }
        }
        return if (changed) updated else alliances
    }

    /**
     * Один онлайн-тик живой симуляции ИИ-альянсов.
     *
     * На не-пульсовых секундных тиках делает одну проверку интервала и
     * возвращает тот же объект [state] (`===`) без копирования и аллокаций.
     */
    fun tick(
        state: GameState,
        now: Long,
        config: BalanceConfig = state.balanceConfig,
        intervalMs: Long = config.aiEmpire.pulseIntervalMs,
        eventId: () -> String = deterministicEventIdFactory(state, now)
    ): GameState {
        if (now <= 0L || state.alliances.isEmpty()) return state
        val rules = config.aiEmpire
        val pulseIntervalMs = intervalMs.coerceAtLeast(1L)

        // Старый сейв без aiWorldStartedAt: мягкая инициализация без пульса и backfill.
        if (state.aiWorldStartedAt == 0L) {
            return state.copy(
                aiWorldStartedAt = now,
                lastAiEmpireTickAt = now
            )
        }

        val lastTick = if (state.lastAiEmpireTickAt > 0L) state.lastAiEmpireTickAt else state.aiWorldStartedAt
        if (now - lastTick < pulseIntervalMs) {
            // Быстрый путь (999/1000 секундных тиков): если нет созревших AI-налётов, возвращаем `===`.
            if (state.activeRaids.isEmpty()) return state
            val hasDueAiRaid = state.activeRaids.any {
                it.attackerKind == RaidAttackerKind.AI_ALLIANCE && it.arrivesAt <= now
            }
            if (!hasDueAiRaid) return state
            return resolveDueAiRaidsOnly(state, now, config, eventId)
        }

        val aiAlliances = state.alliances
            .filter { it.aiMembers.isNotEmpty() && !it.contains(state.player.id) }
            .sortedBy { it.id }
        if (aiAlliances.isEmpty()) return state

        val window = now / pulseIntervalMs
        val seed = if (state.worldSeed != 0L) state.worldSeed else AllianceAi.DEFAULT_SEED
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        val alliancesById = state.alliances.associateBy { it.id }.toMutableMap()
        val eventsToAdd = mutableListOf<EmpireEvent>()
        val homeSystemId = state.homeSystemIdOf(state.player.id) ?: "system_sol"
        val playerMaxHq = planets.values
            .filter { it.ownerId == state.player.id }
            .maxOfOrNull { it.hqLevel } ?: 0
        val shieldActive = RookieShield.isActive(
            playerCreatedAt = state.player.createdAt,
            now = now,
            hqLevel = playerMaxHq,
            disabledManually = state.player.rookieShieldDisabledManually,
            rules = config.rookie
        )

        // (1) Разрешить созревшие стычки aiSkirmishes с resolvesAtMs <= now.
        val remainingSkirmishes = mutableListOf<AiSkirmish>()
        val dueSkirmishes = state.aiSkirmishes
            .filter { it.resolvesAtMs <= now }
            .sortedWith(compareBy({ it.resolvesAtMs }, { it.id }))
        state.aiSkirmishes.filterTo(remainingSkirmishes) { it.resolvesAtMs > now }
        dueSkirmishes.forEach { skirmish ->
            resolveSkirmish(
                skirmish = skirmish,
                state = state,
                planets = planets,
                alliancesById = alliancesById,
                now = now,
                rules = rules,
                allowCapture = true,
                eventsToAdd = eventsToAdd,
                eventId = eventId
            )
        }

        // (2) Разрешить/отменить ActiveRaid с attackerKind == AI_ALLIANCE + затухание напряжённости.
        var playerState = state.player
        val flagshipLoads = state.flagshipLoads.toMutableList()
        val battleReportsToAdd = mutableListOf<BattleReport>()
        val newlyCapturedPlanetIds = mutableSetOf<String>()
        val raidOutcome = resolveAiPlayerRaids(
            state = state,
            player = playerState,
            planets = planets,
            flagshipLoads = flagshipLoads,
            alliancesById = alliancesById,
            now = now,
            config = config,
            homeSystemId = homeSystemId,
            shieldActive = shieldActive,
            battleReportsToAdd = battleReportsToAdd,
            newlyCapturedPlanetIds = newlyCapturedPlanetIds,
            eventsToAdd = eventsToAdd,
            eventId = eventId
        )
        playerState = raidOutcome.player
        val activeRaids = raidOutcome.remainingRaids.toMutableList()
        applyTensionDecay(alliancesById, state.player.id, lastTick, now, rules)

        // (3) Шаги роста баз всех 3 ИИ-альянсов (свежезахваченные колонии пропускаются ради окна реванша).
        val phase = worldPhase(state.aiWorldStartedAt, now, playerMaxHq, rules)
        aiAlliances.forEach { seedAlliance ->
            val currentAlliance = alliancesById[seedAlliance.id] ?: seedAlliance
            growAllianceBases(currentAlliance, planets, phase, rules, excludedPlanetIds = newlyCapturedPlanetIds)
        }

        // (4) 1 экспансия по детерминированной ротации (если !RookieShield и выполнены лимиты).
        if (!shieldActive) {
            tryExpandRotation(
                aiAlliances = aiAlliances.map { alliancesById[it.id] ?: it },
                planets = planets,
                state = state,
                homeSystemId = homeSystemId,
                rules = rules,
                seed = seed,
                window = window
            )
        }

        // (5) С вероятностью skirmishChance (0.50) запустить <= 1 новую AiSkirmish при active < 2.
        if (remainingSkirmishes.size < rules.maxActiveSkirmishes &&
            unitDouble(mix(seed, window, 5L)) < rules.skirmishChance
        ) {
            launchOneSkirmish(
                aiAlliances = aiAlliances.map { alliancesById[it.id] ?: it },
                planets = planets,
                state = state,
                activeSkirmishes = remainingSkirmishes,
                homeSystemId = homeSystemId,
                now = now,
                pulseIntervalMs = pulseIntervalMs,
                seed = seed,
                window = window
            )?.let { remainingSkirmishes += it }
        }

        // (6) Попытаться запланировать <= 1 AI-налёт/штурм на игрока по правилам честности.
        var lastAiPlayerRaidAt = state.lastAiPlayerRaidAt
        val plannedRaid = tryPlanAiPlayerRaid(
            state = state.copy(player = playerState),
            aiAlliances = aiAlliances.map { alliancesById[it.id] ?: it },
            planets = planets,
            activeRaids = activeRaids,
            now = now,
            config = config,
            homeSystemId = homeSystemId,
            shieldActive = shieldActive,
            seed = seed,
            window = window
        )
        if (plannedRaid != null) {
            activeRaids += plannedRaid.raid
            alliancesById[plannedRaid.alliance.id] = plannedRaid.alliance.copy(aiLastRaidAtMs = now)
            lastAiPlayerRaidAt = now
            val scannerLevel = RaidIntel.empireScannerLevel(planets.values.toList(), state.player.id)
            val intel = RaidIntel.report(plannedRaid.raid, scannerLevel, now, plannedRaid.colonyName)
            eventsToAdd += EmpireEvent(
                id = eventId(),
                timestamp = now,
                kind = EmpireEventKind.AI_RAID_WARNING,
                title = if (plannedRaid.raid.isCaptureAssault) {
                    "ШТУРМ АЛЬЯНСА: ${plannedRaid.colonyName.uppercase()}"
                } else {
                    "НАЛЁТ АЛЬЯНСА: ${plannedRaid.colonyName.uppercase()}"
                },
                detail = intel.warnDetail(),
                planetId = plannedRaid.raid.targetPlanetId
            )
        }

        // (7) Обновить lastAiEmpireTickAt = now.
        return state.copy(
            player = playerState,
            planets = state.planets.map { planets[it.id] ?: it },
            alliances = state.alliances.map { alliancesById[it.id] ?: it },
            flagshipLoads = flagshipLoads,
            aiSkirmishes = remainingSkirmishes,
            activeRaids = activeRaids,
            lastAiPlayerRaidAt = lastAiPlayerRaidAt,
            lastAiEmpireTickAt = now,
            battleReports = if (battleReportsToAdd.isEmpty()) {
                state.battleReports
            } else {
                (state.battleReports + battleReportsToAdd).takeLast(MAX_BATTLE_REPORTS)
            },
            empireEvents = if (eventsToAdd.isEmpty()) {
                state.empireEvents
            } else {
                (state.empireEvents + eventsToAdd).takeLast(MAX_EVENTS)
            }
        )
    }

    /**
     * [V69a / V71b] Честный офлайн-расчёт ИИ-мира после `alignClockAfterOffline`:
     *  - уже запущенные и летящие атаки/налёты ИИ НЕ отменяются — честно долетают по
     *    своему `arrivesAt`, создают полноценный `BattleReport` и попадают в офлайн-сводку;
     *  - за длительный офлайн ИИ может запланировать и выполнить не более `1` новой атаки
     *    по жёстким предохранителям анти-вайпа (без спама атаками за ночь);
     *  - выполняет не более `maxOfflinePulses` (2) раундов роста;
     *  - допускает не более `1` AI-vs-AI захвата за всю офлайн-сессию.
     */
    fun settleOffline(
        state: GameState,
        now: Long,
        config: BalanceConfig = state.balanceConfig,
        eventId: () -> String = deterministicEventIdFactory(state, now)
    ): GameState {
        if (now <= 0L || state.alliances.isEmpty()) return state
        val rules = config.aiEmpire
        val pulseIntervalMs = rules.pulseIntervalMs.coerceAtLeast(1L)

        if (state.aiWorldStartedAt == 0L) {
            return state.copy(
                aiWorldStartedAt = now,
                lastAiEmpireTickAt = now
            )
        }

        val lastTick = if (state.lastAiEmpireTickAt > 0L) state.lastAiEmpireTickAt else state.aiWorldStartedAt
        val elapsedPulses = ((now - lastTick).coerceAtLeast(0L) / pulseIntervalMs)
            .toInt()
            .coerceIn(0, rules.maxOfflinePulses)
        val hasDueAiRaids = state.activeRaids.any {
            it.attackerKind == RaidAttackerKind.AI_ALLIANCE && it.arrivesAt <= now
        }
        val hasDueSkirmishes = state.aiSkirmishes.any { it.resolvesAtMs <= now }

        if (elapsedPulses == 0 && !hasDueAiRaids && !hasDueSkirmishes) {
            return state
        }

        val aiAlliances = state.alliances
            .filter { it.aiMembers.isNotEmpty() && !it.contains(state.player.id) }
            .sortedBy { it.id }
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        val alliancesById = state.alliances.associateBy { it.id }.toMutableMap()
        val flagshipLoads = state.flagshipLoads.toMutableList()
        val battleReportsToAdd = mutableListOf<BattleReport>()
        val eventsToAdd = mutableListOf<EmpireEvent>()
        val newlyCapturedPlanetIds = mutableSetOf<String>()
        val homeSystemId = state.homeSystemIdOf(state.player.id) ?: "system_sol"
        var playerState = state.player
        val playerMaxHq = planets.values
            .filter { it.ownerId == state.player.id }
            .maxOfOrNull { it.hqLevel } ?: 0
        val shieldActive = RookieShield.isActive(
            playerCreatedAt = playerState.createdAt,
            now = now,
            hqLevel = playerMaxHq,
            disabledManually = playerState.rookieShieldDisabledManually,
            rules = config.rookie
        )

        // (1) Честное разрешение уже запущенных атак/налётов ИИ (без отмены combat-logging!).
        val dueOutcome = resolveAiPlayerRaids(
            state = state,
            player = playerState,
            planets = planets,
            flagshipLoads = flagshipLoads,
            alliancesById = alliancesById,
            now = now,
            config = config,
            homeSystemId = homeSystemId,
            shieldActive = shieldActive,
            battleReportsToAdd = battleReportsToAdd,
            newlyCapturedPlanetIds = newlyCapturedPlanetIds,
            eventsToAdd = eventsToAdd,
            eventId = eventId
        )
        playerState = dueOutcome.player
        val activeRaids = dueOutcome.remainingRaids.toMutableList()
        var lastAiPlayerRaidAt = state.lastAiPlayerRaidAt

        // (2) За длительный офлайн ИИ может запланировать не более 1 новой атаки (анти-спам).
        if (elapsedPulses >= 1 &&
            dueOutcome.resolvedCount == 0 &&
            rules.maxOfflinePlannedAttacks > 0 &&
            aiAlliances.isNotEmpty()
        ) {
            val firstPulseAt = (lastTick + pulseIntervalMs).coerceAtMost(now)
            val seed = if (state.worldSeed != 0L) state.worldSeed else AllianceAi.DEFAULT_SEED
            val firstWindow = firstPulseAt / pulseIntervalMs
            val planned = tryPlanAiPlayerRaid(
                state = state.copy(player = playerState),
                aiAlliances = aiAlliances.map { alliancesById[it.id] ?: it },
                planets = planets,
                activeRaids = activeRaids,
                now = firstPulseAt,
                config = config,
                homeSystemId = homeSystemId,
                shieldActive = shieldActive,
                seed = seed,
                window = firstWindow
            )
            if (planned != null) {
                alliancesById[planned.alliance.id] = planned.alliance.copy(aiLastRaidAtMs = firstPulseAt)
                lastAiPlayerRaidAt = firstPulseAt
                if (planned.raid.arrivesAt <= now) {
                    val offlineRunState = state.copy(
                        player = playerState,
                        planets = state.planets.map { planets[it.id] ?: it },
                        flagshipLoads = flagshipLoads.toList(),
                        activeRaids = listOf(planned.raid)
                    )
                    val offlineArrival = resolveAiPlayerRaids(
                        state = offlineRunState,
                        player = playerState,
                        planets = planets,
                        flagshipLoads = flagshipLoads,
                        alliancesById = alliancesById,
                        now = now,
                        config = config,
                        homeSystemId = homeSystemId,
                        shieldActive = shieldActive,
                        battleReportsToAdd = battleReportsToAdd,
                        newlyCapturedPlanetIds = newlyCapturedPlanetIds,
                        eventsToAdd = eventsToAdd,
                        eventId = eventId
                    )
                    playerState = offlineArrival.player
                } else {
                    activeRaids += planned.raid
                    val scannerLevel = RaidIntel.empireScannerLevel(planets.values.toList(), state.player.id)
                    val intel = RaidIntel.report(planned.raid, scannerLevel, now, planned.colonyName)
                    eventsToAdd += EmpireEvent(
                        id = eventId(),
                        timestamp = firstPulseAt,
                        kind = EmpireEventKind.AI_RAID_WARNING,
                        title = if (planned.raid.isCaptureAssault) {
                            "ШТУРМ АЛЬЯНСА: ${planned.colonyName.uppercase()}"
                        } else {
                            "НАЛЁТ АЛЬЯНСА: ${planned.colonyName.uppercase()}"
                        },
                        detail = intel.warnDetail(),
                        planetId = planned.raid.targetPlanetId
                    )
                }
            }
        }

        // (3) Разрешаем созревшие AI-vs-AI стычки с лимитом не более 1 захвата за офлайн.
        var offlineCaptures = 0
        val remainingSkirmishes = mutableListOf<AiSkirmish>()
        state.aiSkirmishes.filterTo(remainingSkirmishes) { it.resolvesAtMs > now }
        state.aiSkirmishes
            .filter { it.resolvesAtMs <= now }
            .sortedWith(compareBy({ it.resolvesAtMs }, { it.id }))
            .forEach { skirmish ->
                val captured = resolveSkirmish(
                    skirmish = skirmish,
                    state = state,
                    planets = planets,
                    alliancesById = alliancesById,
                    now = now,
                    rules = rules,
                    allowCapture = offlineCaptures < 1,
                    eventsToAdd = eventsToAdd,
                    eventId = eventId
                )
                if (captured) offlineCaptures++
            }

        applyTensionDecay(alliancesById, state.player.id, lastTick, now, rules)

        val currentPlayerMaxHq = planets.values
            .filter { it.ownerId == state.player.id }
            .maxOfOrNull { it.hqLevel } ?: 0
        val phase = worldPhase(state.aiWorldStartedAt, now, currentPlayerMaxHq, rules)
        repeat(elapsedPulses) {
            aiAlliances.forEach { seedAlliance ->
                val currentAlliance = alliancesById[seedAlliance.id] ?: seedAlliance
                growAllianceBases(currentAlliance, planets, phase, rules, excludedPlanetIds = newlyCapturedPlanetIds)
            }
        }

        return state.copy(
            player = playerState,
            planets = state.planets.map { planets[it.id] ?: it },
            alliances = state.alliances.map { alliancesById[it.id] ?: it },
            flagshipLoads = flagshipLoads,
            aiSkirmishes = remainingSkirmishes,
            activeRaids = activeRaids,
            lastAiPlayerRaidAt = lastAiPlayerRaidAt,
            lastAiEmpireTickAt = now,
            battleReports = if (battleReportsToAdd.isEmpty()) {
                state.battleReports
            } else {
                (state.battleReports + battleReportsToAdd).takeLast(MAX_BATTLE_REPORTS)
            },
            empireEvents = if (eventsToAdd.isEmpty()) {
                state.empireEvents
            } else {
                (state.empireEvents + eventsToAdd).takeLast(MAX_EVENTS)
            }
        )
    }

    // -------------------------------------------------------------------------
    // Рост баз (тиры и минимум-floor)
    // -------------------------------------------------------------------------

    private fun growAllianceBases(
        alliance: Alliance,
        planets: MutableMap<String, Planet>,
        phase: Int,
        rules: BalanceConfig.AiEmpireRules,
        excludedPlanetIds: Set<String> = emptySet()
    ) {
        val owned = planets.values
            .filter {
                it.ownerId != null && alliance.contains(it.ownerId) &&
                    it.isColonizable && it.id !in excludedPlanetIds
            }
        if (owned.isEmpty()) return
        val mines = owned.sumOf { planet ->
            planet.slots.count { slot ->
                slot.level > 0 && (
                    slot.type == BuildingType.METAL_MINE ||
                        slot.type == BuildingType.GAS_EXTRACTOR ||
                        slot.type == BuildingType.CRYSTAL_SYNTHESIZER
                    )
            }
        }
        val steps = (1 + if (mines >= 4) 1 else 0).coerceAtMost(rules.growthStepsMax)
        repeat(steps) {
            val candidates = planets.values
                .filter {
                    it.ownerId != null && alliance.contains(it.ownerId) &&
                        it.isColonizable && it.id !in excludedPlanetIds
                }
                .map { planet ->
                    val tier = targetTierFor(planet, phase)
                    planet to baseDeficit(planet, tier)
                }
                .filter { (_, deficit) -> deficit > 0 }
                .sortedWith(
                    compareByDescending<Pair<Planet, Int>> { it.second }
                        .thenBy { it.first.systemId }
                        .thenBy { it.first.id }
                )
            val (target, _) = candidates.firstOrNull() ?: return@repeat
            val tier = targetTierFor(target, phase)
            planets[target.id] = applyOneGrowthStep(target, tier)
        }
    }

    internal fun baseDeficit(planet: Planet, tier: BaseTier): Int {
        val hqDef = (tier.hq - planet.hqLevel).coerceAtLeast(0)
        val orbDef = (tier.orbitalDefense - buildingLevel(planet, BuildingType.ORBITAL_DEFENSE)).coerceAtLeast(0)
        val infCur = planet.garrison[TroopType.INFANTRY] ?: 0
        val infDef = ceil((tier.infantry - infCur).coerceAtLeast(0) / 4.0).toInt()
        val mechDef = (tier.mech - (planet.garrison[TroopType.MECH] ?: 0)).coerceAtLeast(0)
        val intDef = (tier.interceptors - shipCount(planet, INTERCEPTOR_MK1)).coerceAtLeast(0)
        val ftrDef = (tier.fighters - shipCount(planet, FIGHTER_MK1)).coerceAtLeast(0)
        val bmbDef = (tier.bombers - shipCount(planet, BOMBER_MK1)).coerceAtLeast(0)
        val mineDef = (tier.metalMine - buildingLevel(planet, BuildingType.METAL_MINE)).coerceAtLeast(0)
        val storageDef = (tier.storage - buildingLevel(planet, BuildingType.STORAGE)).coerceAtLeast(0)
        return hqDef + orbDef + infDef + mechDef + intDef + ftrDef + bmbDef + mineDef + storageDef
    }

    internal fun applyOneGrowthStep(planet: Planet, tier: BaseTier): Planet {
        val withOrbitalSlot = ensureOrbitalSlot(planet)
        if (withOrbitalSlot.hqLevel < tier.hq) {
            return upgradeOrPlaceBuilding(withOrbitalSlot, BuildingType.HQ, orbital = false)
        }
        if (buildingLevel(withOrbitalSlot, BuildingType.ORBITAL_DEFENSE) < tier.orbitalDefense) {
            return upgradeOrPlaceBuilding(withOrbitalSlot, BuildingType.ORBITAL_DEFENSE, orbital = true)
        }
        val curInf = withOrbitalSlot.garrison[TroopType.INFANTRY] ?: 0
        if (curInf < tier.infantry) {
            val nextInf = (curInf + 4).coerceAtMost(tier.infantry)
            return withOrbitalSlot.copy(garrison = withOrbitalSlot.garrison + (TroopType.INFANTRY to nextInf))
        }
        val curMech = withOrbitalSlot.garrison[TroopType.MECH] ?: 0
        if (curMech < tier.mech) {
            return withOrbitalSlot.copy(garrison = withOrbitalSlot.garrison + (TroopType.MECH to (curMech + 1)))
        }
        if (shipCount(withOrbitalSlot, INTERCEPTOR_MK1) < tier.interceptors) {
            return addShip(withOrbitalSlot, INTERCEPTOR_MK1, 1)
        }
        if (shipCount(withOrbitalSlot, FIGHTER_MK1) < tier.fighters) {
            return addShip(withOrbitalSlot, FIGHTER_MK1, 1)
        }
        if (shipCount(withOrbitalSlot, BOMBER_MK1) < tier.bombers) {
            return addShip(withOrbitalSlot, BOMBER_MK1, 1)
        }
        if (buildingLevel(withOrbitalSlot, BuildingType.METAL_MINE) < tier.metalMine) {
            return upgradeOrPlaceBuilding(withOrbitalSlot, BuildingType.METAL_MINE, orbital = false)
        }
        if (buildingLevel(withOrbitalSlot, BuildingType.STORAGE) < tier.storage) {
            return upgradeOrPlaceBuilding(withOrbitalSlot, BuildingType.STORAGE, orbital = false)
        }
        return withOrbitalSlot
    }

    private fun ensureOrbitalSlot(planet: Planet): Planet {
        if (planet.slots.any { it.slotId == BuildingSlot.ORBITAL_SLOT_ID }) return planet
        return planet.copy(slots = planet.slots + BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID))
    }

    private fun buildingLevel(planet: Planet, type: BuildingType): Int =
        planet.slots.filter { it.type == type }.maxOfOrNull { it.level } ?: 0

    private fun upgradeOrPlaceBuilding(planet: Planet, type: BuildingType, orbital: Boolean): Planet {
        val slots = planet.slots.toMutableList()
        val existingIdx = slots.indexOfFirst { it.type == type }
        if (existingIdx >= 0) {
            val s = slots[existingIdx]
            slots[existingIdx] = s.copy(level = s.level + 1, damaged = false, integrity = 100)
            return planet.copy(slots = slots)
        }
        if (orbital) {
            val orbIdx = slots.indexOfFirst { it.slotId == BuildingSlot.ORBITAL_SLOT_ID }
            if (orbIdx >= 0) {
                slots[orbIdx] = slots[orbIdx].copy(type = type, level = 1, damaged = false, integrity = 100)
            } else {
                slots += BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID, type = type, level = 1)
            }
            return planet.copy(slots = slots)
        }
        val emptyIdx = slots.indexOfFirst { it.type == null && !it.isOrbitalSlot }
        if (emptyIdx >= 0) {
            slots[emptyIdx] = slots[emptyIdx].copy(type = type, level = 1, damaged = false, integrity = 100)
        } else {
            val usedIds = slots.map { it.slotId }.toSet()
            var nextId = 0
            while (nextId in usedIds || nextId == BuildingSlot.ORBITAL_SLOT_ID) nextId++
            slots += BuildingSlot(slotId = nextId, type = type, level = 1)
        }
        return planet.copy(slots = slots)
    }

    private fun shipCount(planet: Planet, blueprint: ShipType): Int =
        planet.stationedFleet.entries
            .filter { it.key.blueprint == blueprint }
            .sumOf { it.value.coerceAtLeast(0) }

    private fun addShip(planet: Planet, ship: ShipType, delta: Int): Planet {
        val current = planet.stationedFleet[ship] ?: 0
        return planet.copy(stationedFleet = planet.stationedFleet + (ship to (current + delta)))
    }

    // -------------------------------------------------------------------------
    // Экспансия и анти-снежный ком
    // -------------------------------------------------------------------------

    private fun tryExpandRotation(
        aiAlliances: List<Alliance>,
        planets: MutableMap<String, Planet>,
        state: GameState,
        homeSystemId: String,
        rules: BalanceConfig.AiEmpireRules,
        seed: Long,
        window: Long
    ): Boolean {
        if (aiAlliances.isEmpty()) return false
        val baseCounts = aiAlliances.associate { it.id to countAllianceBases(it, planets.values) }
        val minBases = baseCounts.values.minOrNull() ?: 0
        val eligible = aiAlliances.filter { alliance ->
            val count = baseCounts[alliance.id] ?: 0
            count < rules.maxBasesPerAlliance && (count - minBases) <= rules.expansionLeadMargin
        }
        if (eligible.isEmpty()) return false

        val startIdx = pickIndex(mix(seed, window, 2L), eligible.size)
        val playerSystemIds = planets.values
            .filter { it.ownerId == state.player.id }
            .mapTo(HashSet()) { it.systemId }

        for (offset in eligible.indices) {
            val alliance = eligible[(startIdx + offset) % eligible.size]
            if (expandAlliance(alliance, planets, state, homeSystemId, playerSystemIds, seed, window)) {
                return true
            }
        }
        return false
    }

    private fun expandAlliance(
        alliance: Alliance,
        planets: MutableMap<String, Planet>,
        state: GameState,
        homeSystemId: String,
        playerSystemIds: Set<String>,
        seed: Long,
        window: Long
    ): Boolean {
        val ownedSystemIds = planets.values
            .filter { it.ownerId != null && alliance.contains(it.ownerId) }
            .map { it.systemId }
            .toSet()
        if (ownedSystemIds.isEmpty()) return false

        val candidateSystems = (ownedSystemIds + ownedSystemIds.flatMap { state.hyperNeighbors(it) })
            .distinct()
            .filter { sysId ->
                sysId != "system_sol" &&
                    sysId != homeSystemId &&
                    sysId !in playerSystemIds &&
                    state.system(sysId)?.starClass != StarClass.PULSAR
            }
            .sorted()

        val allCandidates = candidateSystems.flatMap { sysId ->
            planets.values
                .filter { planet ->
                    planet.systemId == sysId &&
                        planet.ownerId == null &&
                        planet.isColonizable &&
                        planet.biome != Biome.GAS_GIANT
                }
                .sortedBy { it.id }
        }
        if (allCandidates.isEmpty()) return false

        // Приоритет варп-реле (WARP_RELAY).
        val relayCandidates = allCandidates.filter {
            state.system(it.systemId)?.checkpoint == HyperCheckpoint.WARP_RELAY
        }
        val pool = if (relayCandidates.isNotEmpty()) relayCandidates else allCandidates
        val target = pool[pickIndex(mix(seed, window, 4L), pool.size)]
        if (target.systemId == homeSystemId || target.systemId == "system_sol") return false

        val leaderId = alliance.leaderId.ifBlank { alliance.aiMembers.first().playerId }
        val hasCapital = planets.values.any { it.ownerId != null && alliance.contains(it.ownerId) && it.capitalFaction != null }
        val faction = alliance.member(leaderId)?.faction ?: Faction.AEGIS
        planets[target.id] = target.copy(
            ownerId = leaderId,
            capitalFaction = if (!hasCapital) faction else target.capitalFaction,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = BaseTier.FRONTIER.hq),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = BaseTier.FRONTIER.metalMine),
                BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID)
            ),
            garrison = mapOf(TroopType.INFANTRY to BaseTier.FRONTIER.infantry),
            stationedFleet = mapOf(INTERCEPTOR_MK1 to BaseTier.FRONTIER.interceptors)
        )
        return true
    }

    // -------------------------------------------------------------------------
    // Локальные стычки (AiSkirmish)
    // -------------------------------------------------------------------------

    private data class SkirmishCandidate(
        val kind: AiSkirmishKind,
        val alliance: Alliance,
        val origin: Planet,
        val target: Planet
    )

    private fun launchOneSkirmish(
        aiAlliances: List<Alliance>,
        planets: MutableMap<String, Planet>,
        state: GameState,
        activeSkirmishes: List<AiSkirmish>,
        homeSystemId: String,
        now: Long,
        pulseIntervalMs: Long,
        seed: Long,
        window: Long
    ): AiSkirmish? {
        val busyTargets = activeSkirmishes.mapTo(HashSet()) { it.targetPlanetId }
        val relayList = mutableListOf<SkirmishCandidate>()
        val pirateList = mutableListOf<SkirmishCandidate>()
        val borderList = mutableListOf<SkirmishCandidate>()

        aiAlliances.forEach { alliance ->
            val origins = planets.values
                .filter { it.ownerId != null && alliance.contains(it.ownerId) && combatShipCount(it) >= 2 }
                .sortedBy { it.id }
            origins.forEach { origin ->
                val reachSystems = (listOf(origin.systemId) + state.hyperNeighbors(origin.systemId)).toSet()
                planets.values
                    .asSequence()
                    .filter { target ->
                        target.systemId in reachSystems &&
                            target.id !in busyTargets &&
                            target.ownerId != null &&
                            target.ownerId != state.player.id &&
                            !alliance.contains(target.ownerId) &&
                            target.isCapturable &&
                            target.biome != Biome.GAS_GIANT &&
                            target.systemId != "system_sol" &&
                            target.systemId != homeSystemId &&
                            state.system(target.systemId)?.starClass != StarClass.PULSAR
                    }
                    .sortedBy { it.id }
                    .forEach { target ->
                        val owner = target.ownerId ?: return@forEach
                        val isRelay = state.system(target.systemId)?.checkpoint == HyperCheckpoint.WARP_RELAY
                        val isPirate = owner == SpaceAnomaly.PIRATE_OWNER_ID
                        val isOtherAi = aiAlliances.any { it.id != alliance.id && it.contains(owner) }
                        if (isRelay && (isPirate || isOtherAi)) {
                            relayList += SkirmishCandidate(AiSkirmishKind.RELAY_CONTEST, alliance, origin, target)
                        } else if (isPirate) {
                            pirateList += SkirmishCandidate(AiSkirmishKind.PIRATE_RAID, alliance, origin, target)
                        } else if (isOtherAi) {
                            borderList += SkirmishCandidate(AiSkirmishKind.BORDER_RAID, alliance, origin, target)
                        }
                    }
            }
        }

        val weightedPools = buildList {
            if (relayList.isNotEmpty()) add(4 to relayList)
            if (pirateList.isNotEmpty()) add(2 to pirateList)
            if (borderList.isNotEmpty()) add(1 to borderList)
        }
        if (weightedPools.isEmpty()) return null

        val totalWeight = weightedPools.sumOf { it.first }
        var roll = pickIndex(mix(seed, window, 6L), totalWeight)
        var chosenPool = weightedPools.last().second
        for ((weight, pool) in weightedPools) {
            if (roll < weight) {
                chosenPool = pool
                break
            }
            roll -= weight
        }

        val chosen = chosenPool[pickIndex(mix(seed, window, 7L), chosenPool.size)]
        val origin = planets[chosen.origin.id] ?: return null
        val (detachment, remainingFleet) = splitDetachment(origin.stationedFleet)
        if (detachment.isEmpty()) return null

        planets[origin.id] = origin.copy(stationedFleet = remainingFleet)
        val leaderId = chosen.alliance.leaderId.ifBlank { chosen.alliance.aiMembers.first().playerId }
        return AiSkirmish(
            id = "skirmish_${window}_${chosen.alliance.id}_${chosen.target.id}",
            kind = chosen.kind,
            attackerAllianceId = chosen.alliance.id,
            attackerLeaderId = leaderId,
            defenderOwnerId = chosen.target.ownerId ?: SpaceAnomaly.PIRATE_OWNER_ID,
            originPlanetId = origin.id,
            targetPlanetId = chosen.target.id,
            fromSystemId = origin.systemId,
            toSystemId = chosen.target.systemId,
            attackerShips = detachment,
            departedAtMs = now,
            resolvesAtMs = now + pulseIntervalMs
        )
    }

    /** Разрешает одну стычку и возвращает `true`, если произошёл захват планеты. */
    private fun resolveSkirmish(
        skirmish: AiSkirmish,
        state: GameState,
        planets: MutableMap<String, Planet>,
        alliancesById: MutableMap<String, Alliance>,
        now: Long,
        rules: BalanceConfig.AiEmpireRules,
        allowCapture: Boolean,
        eventsToAdd: MutableList<EmpireEvent>,
        eventId: () -> String
    ): Boolean {
        val attackerAlliance = alliancesById[skirmish.attackerAllianceId]
        val target = planets[skirmish.targetPlanetId]
        // Если цель исчезла, перешла игроку или стала союзной — просто возвращаем отряд.
        if (target == null || target.ownerId == state.player.id ||
            (attackerAlliance != null && target.ownerId != null && attackerAlliance.contains(target.ownerId))
        ) {
            returnShipsToAlliance(skirmish.attackerShips, skirmish.originPlanetId, attackerAlliance, planets)
            return false
        }

        val attackerFaction = attackerAlliance?.member(skirmish.attackerLeaderId)?.faction
            ?: state.playerById(skirmish.attackerLeaderId)?.faction
            ?: Faction.AEGIS
        val attackerPower = detachmentPower(skirmish.attackerShips, attackerFaction)
        val defenderPower = RaidResolver.defenseOf(target, 0, TechTreeState()).total
        val ratio = attackerPower.toDouble() / maxOf(1, defenderPower).toDouble()
        val attackerWon = ratio >= rules.winRatio

        val survivingAttacker = applyShipLoss(skirmish.attackerShips, if (attackerWon) 0.25 else 0.60)
        val survivingDefenderFleet = applyShipLoss(target.stationedFleet, if (attackerWon) 0.50 else 0.20)
        val survivingDefenderGarrison = applyTroopLoss(target.garrison, if (attackerWon) 0.30 else 0.10)

        returnShipsToAlliance(survivingAttacker, skirmish.originPlanetId, attackerAlliance, planets)

        var captured = false
        if (attackerWon && allowCapture && attackerAlliance != null &&
            ratio >= rules.captureRatio &&
            target.capitalFaction == null &&
            target.isCapturable
        ) {
            val aiAlliances = alliancesById.values.filter { it.aiMembers.isNotEmpty() && !it.contains(state.player.id) }
            val attackerBases = countAllianceBases(attackerAlliance, planets.values)
            val minAiBases = aiAlliances.minOfOrNull { countAllianceBases(it, planets.values) } ?: 0
            val defenderBases = countDefenderBases(target.ownerId, alliancesById.values, planets.values)
            val cooldownReady = attackerAlliance.aiLastCaptureAtMs == 0L ||
                (now - attackerAlliance.aiLastCaptureAtMs) >= rules.captureCooldownMs

            if (defenderBases >= 2 &&
                attackerBases < rules.maxBasesPerAlliance &&
                (attackerBases - minAiBases) <= rules.expansionLeadMargin &&
                cooldownReady
            ) {
                val damaged = CaptureDamage.markDamaged(target)
                planets[target.id] = damaged.copy(
                    ownerId = skirmish.attackerLeaderId,
                    garrison = emptyMap(),
                    stationedFleet = emptyMap()
                )
                alliancesById[attackerAlliance.id] = attackerAlliance.copy(aiLastCaptureAtMs = now)
                captured = true
            }
        }

        if (!captured) {
            planets[target.id] = target.copy(
                stationedFleet = survivingDefenderFleet,
                garrison = survivingDefenderGarrison
            )
        }

        val isRelay = state.system(target.systemId)?.checkpoint == HyperCheckpoint.WARP_RELAY
        val isPirate = skirmish.kind == AiSkirmishKind.PIRATE_RAID ||
            skirmish.defenderOwnerId == SpaceAnomaly.PIRATE_OWNER_ID
        val attackerLabel = attackerAlliance?.tag?.ifBlank { attackerAlliance.name }?.uppercase() ?: "ИИ"
        val relaySuffix = if (isRelay) " · РЕЛЕ" else ""
        val outcomeText = when {
            captured -> "ЗАХВАТ ПЛАНЕТЫ"
            attackerWon -> "ПОБЕДА АТАКИ"
            else -> "ОБОРОНА УСТОЯЛА"
        }
        eventsToAdd += EmpireEvent(
            id = eventId(),
            timestamp = now,
            kind = if (isPirate) EmpireEventKind.AI_PIRATE_CLASH else EmpireEventKind.AI_SKIRMISH,
            title = "$attackerLabel: ${target.name.uppercase()}$relaySuffix",
            detail = "$outcomeText$relaySuffix",
            planetId = target.id
        )
        return captured
    }

    // -------------------------------------------------------------------------
    // Честное взаимодействие с игроком (AI-налёты и затухание напряжённости)
    // -------------------------------------------------------------------------

    private data class PlannedAiRaid(
        val alliance: Alliance,
        val raid: ActiveRaid,
        val colonyName: String
    )

    private data class AiRaidResolutionOutcome(
        val player: PlayerProfile,
        val remainingRaids: List<ActiveRaid>,
        val resolvedCount: Int
    )

    private fun tryPlanAiPlayerRaid(
        state: GameState,
        aiAlliances: List<Alliance>,
        planets: MutableMap<String, Planet>,
        activeRaids: List<ActiveRaid>,
        now: Long,
        config: BalanceConfig,
        homeSystemId: String,
        shieldActive: Boolean,
        seed: Long,
        window: Long
    ): PlannedAiRaid? {
        val rules = config.aiEmpire
        if (shieldActive) return null
        if (CommanderProgression.level(state) < rules.playerRaidMinCommanderLevel) return null
        val activeAiRaids = activeRaids.count { it.attackerKind == RaidAttackerKind.AI_ALLIANCE }
        if (activeAiRaids >= rules.maxActivePlayerRaids) return null

        val pendingTargets = activeRaids.mapTo(HashSet()) { it.targetPlanetId }
        val outerColonies = planets.values
            .filter { colony ->
                colony.ownerId == state.player.id &&
                    colony.systemId != homeSystemId &&
                    colony.systemId != "system_sol" &&
                    colony.hqLevel >= 1 &&
                    !RaidShield.isActive(colony, now) &&
                    colony.id !in pendingTargets
            }
            .sortedBy { it.id }
        if (outerColonies.isEmpty()) return null

        val allyBonus = RaidResolver.Rules.from(config).allyBonusPerMember *
            (((state.playerAlliance()?.members?.size ?: 1) - 1).coerceAtLeast(0))

        val candidates = mutableListOf<Triple<Alliance, Planet, Planet>>()
        aiAlliances.forEach { alliance ->
            val rep = allianceReputation(state, alliance)
            val threshold = playerRaidThreshold(rep, rules)
            if (alliance.aiBorderTension < threshold) return@forEach
            val cooldownReady = alliance.aiLastRaidAtMs == 0L ||
                (now - alliance.aiLastRaidAtMs) >= rules.playerRaidCooldownMs
            if (!cooldownReady) return@forEach

            val allianceBases = planets.values
                .filter { it.ownerId != null && alliance.contains(it.ownerId) }
                .sortedBy { it.id }
            if (allianceBases.isEmpty()) return@forEach

            outerColonies.forEach { colony ->
                val reachSystems = (listOf(colony.systemId) + state.hyperNeighbors(colony.systemId)).toSet()
                val launchBase = allianceBases.firstOrNull { it.systemId in reachSystems }
                if (launchBase != null) {
                    candidates += Triple(alliance, launchBase, colony)
                }
            }
        }
        if (candidates.isEmpty()) return null

        val (alliance, originBase, colony) = candidates[pickIndex(mix(seed, window, 8L), candidates.size)]
        val leaderId = alliance.leaderId.ifBlank { alliance.aiMembers.first().playerId }
        val faction = alliance.member(leaderId)?.faction ?: Faction.AEGIS
        val (detachment, _) = splitDetachment(originBase.stationedFleet)
        val baseShips = if (detachment.isNotEmpty()) detachment else mapOf(INTERCEPTOR_MK1 to 2)
        val rawDetachmentPower = detachmentPower(baseShips, faction)
        val defenderPower = RaidResolver.defenseOf(colony, allyBonus, state.techTree).total
        val maxFairPower = ceil(maxOf(1, defenderPower).toDouble() * rules.playerRaidPowerMultiplier).toInt()
        val raidPower = minOf(rawDetachmentPower, maxFairPower).coerceAtLeast(1)
        val tag = alliance.tag.ifBlank { alliance.name }.uppercase()

        val captureEligible = canCapturePlayerColony(
            player = state.player,
            colony = colony,
            planets = planets.values,
            homeSystemId = homeSystemId,
            shieldActive = shieldActive,
            now = now,
            rules = rules
        )
        val leadMs = if (captureEligible) {
            captureAssaultLeadMs(mix(seed, window, 9L), rules)
        } else {
            config.raids.warningLeadMs
        }
        val assaultShips = if (captureEligible) {
            buildMap {
                put(CARRIER_MK1, 1)
                baseShips.forEach { (s, c) -> put(s, (get(s) ?: 0) + c) }
                if (values.sum() < 4) put(FIGHTER_MK1, (get(FIGHTER_MK1) ?: 0) + 2)
            }
        } else {
            baseShips
        }
        val assaultTroops = if (captureEligible) {
            val baseInf = (originBase.garrison[TroopType.INFANTRY] ?: 12).coerceIn(8, 22)
            val baseMech = (originBase.garrison[TroopType.MECH] ?: 1).coerceIn(0, 3)
            buildMap {
                put(TroopType.INFANTRY, baseInf)
                if (baseMech > 0) put(TroopType.MECH, baseMech)
            }
        } else {
            emptyMap()
        }

        val raid = ActiveRaid(
            id = if (captureEligible) {
                "ai_assault_${alliance.id}_${colony.id}_$now"
            } else {
                "ai_raid_${alliance.id}_${colony.id}_$now"
            },
            targetPlanetId = colony.id,
            targetSystemId = colony.systemId,
            arrivesAt = now + leadMs,
            raidPower = raidPower,
            shieldBypass = false,
            attackerKind = RaidAttackerKind.AI_ALLIANCE,
            attackerAllianceId = alliance.id,
            attackerLabel = "АЛЬЯНС $tag",
            isCaptureAssault = captureEligible,
            attackerShips = assaultShips,
            attackerTroops = assaultTroops,
            originPlanetId = originBase.id,
            attackerLeaderId = leaderId
        )
        return PlannedAiRaid(alliance = alliance, raid = raid, colonyName = colony.name)
    }

    private fun resolveDueAiRaidsOnly(
        state: GameState,
        now: Long,
        config: BalanceConfig,
        eventId: () -> String
    ): GameState {
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        val alliancesById = state.alliances.associateBy { it.id }.toMutableMap()
        val flagshipLoads = state.flagshipLoads.toMutableList()
        val battleReportsToAdd = mutableListOf<BattleReport>()
        val newlyCapturedPlanetIds = mutableSetOf<String>()
        val eventsToAdd = mutableListOf<EmpireEvent>()
        val homeSystemId = state.homeSystemIdOf(state.player.id) ?: "system_sol"
        val playerMaxHq = planets.values
            .filter { it.ownerId == state.player.id }
            .maxOfOrNull { it.hqLevel } ?: 0
        val shieldActive = RookieShield.isActive(
            playerCreatedAt = state.player.createdAt,
            now = now,
            hqLevel = playerMaxHq,
            disabledManually = state.player.rookieShieldDisabledManually,
            rules = config.rookie
        )
        val outcome = resolveAiPlayerRaids(
            state = state,
            player = state.player,
            planets = planets,
            flagshipLoads = flagshipLoads,
            alliancesById = alliancesById,
            now = now,
            config = config,
            homeSystemId = homeSystemId,
            shieldActive = shieldActive,
            battleReportsToAdd = battleReportsToAdd,
            newlyCapturedPlanetIds = newlyCapturedPlanetIds,
            eventsToAdd = eventsToAdd,
            eventId = eventId
        )
        return state.copy(
            player = outcome.player,
            planets = state.planets.map { planets[it.id] ?: it },
            flagshipLoads = flagshipLoads,
            activeRaids = outcome.remainingRaids,
            battleReports = if (battleReportsToAdd.isEmpty()) {
                state.battleReports
            } else {
                (state.battleReports + battleReportsToAdd).takeLast(MAX_BATTLE_REPORTS)
            },
            empireEvents = if (eventsToAdd.isEmpty()) {
                state.empireEvents
            } else {
                (state.empireEvents + eventsToAdd).takeLast(MAX_EVENTS)
            }
        )
    }

    private fun resolveAiPlayerRaids(
        state: GameState,
        player: PlayerProfile,
        planets: MutableMap<String, Planet>,
        flagshipLoads: MutableList<FlagshipLoad>,
        alliancesById: MutableMap<String, Alliance>,
        now: Long,
        config: BalanceConfig,
        homeSystemId: String,
        shieldActive: Boolean,
        battleReportsToAdd: MutableList<BattleReport>,
        newlyCapturedPlanetIds: MutableSet<String>,
        eventsToAdd: MutableList<EmpireEvent>,
        eventId: () -> String
    ): AiRaidResolutionOutcome {
        val rules = config.aiEmpire
        val raidRules = RaidResolver.Rules.from(config)
        val allyBonus = raidRules.allyBonusPerMember *
            (((state.playerAlliance()?.members?.size ?: 1) - 1).coerceAtLeast(0))
        val kept = mutableListOf<ActiveRaid>()
        var currentPlayer = player
        var resolvedCount = 0

        state.activeRaids.forEach { raid ->
            if (raid.attackerKind != RaidAttackerKind.AI_ALLIANCE) {
                kept += raid
                return@forEach
            }
            if (shieldActive) {
                return@forEach
            }
            if (raid.arrivesAt > now) {
                kept += raid
                return@forEach
            }
            var colony = planets[raid.targetPlanetId]
            if (colony == null ||
                colony.ownerId != currentPlayer.id ||
                colony.systemId == homeSystemId ||
                colony.systemId == "system_sol"
            ) {
                return@forEach
            }

            // [V71b] «Избегать боя»: до начала боя уводим флагманы защитника с включённой
            // галкой вместе с ангаром на ближайшую безопасную колонию (или в орбитальный резерв).
            val preEvac = FlagshipOps.evacuateAvoidCombatFlagships(
                state = state.copy(
                    player = currentPlayer,
                    planets = state.planets.map { planets[it.id] ?: it },
                    flagshipLoads = flagshipLoads.toList()
                ),
                planetId = colony.id,
                now = raid.arrivesAt
            )
            if (preEvac.moved.isNotEmpty()) {
                currentPlayer = preEvac.state.player
                preEvac.state.planets.forEach { planets[it.id] = it }
                flagshipLoads.clear()
                flagshipLoads.addAll(preEvac.state.flagshipLoads)
                colony = planets[colony.id] ?: colony
                val destText = if (preEvac.toReserve) "В ОРБИТАЛЬНЫЙ РЕЗЕРВ" else "НА БЛИЖАЙШУЮ КОЛОНИЮ"
                eventsToAdd += EmpireEvent(
                    id = eventId(),
                    timestamp = raid.arrivesAt,
                    kind = EmpireEventKind.FLEET_RETURNED,
                    title = "УВОД ФЛАГМАНА: ${preEvac.moved.joinToString(", ").uppercase()}",
                    detail = "ИЗБЕГАТЬ БОЯ · УВЕДЁН $destText · КОРПУС ЦЕЛ",
                    planetId = colony.id
                )
            }

            val attackerAlliance = alliancesById[raid.attackerAllianceId]
            val attackerLeaderId = raid.attackerLeaderId.ifBlank {
                attackerAlliance?.leaderId?.ifBlank { attackerAlliance.aiMembers.firstOrNull()?.playerId.orEmpty() }
                    ?: "ai_alliance_${raid.attackerAllianceId}"
            }
            val attackerFaction = attackerAlliance?.member(attackerLeaderId)?.faction
                ?: state.playerById(attackerLeaderId)?.faction
                ?: Faction.AEGIS
            val label = raid.attackerLabel.ifBlank { "АЛЬЯНС" }
            val name = colony.name.uppercase()
            val battleSeed = raid.arrivesAt xor (raid.id.hashCode().toLong() * 0x9E37_79B9L)

            val executeCapture = raid.isCaptureAssault && canCapturePlayerColony(
                player = currentPlayer,
                colony = colony,
                planets = planets.values,
                homeSystemId = homeSystemId,
                shieldActive = shieldActive,
                now = raid.arrivesAt,
                rules = rules
            )

            if (executeCapture) {
                val assaultShips = if (raid.attackerShips.isNotEmpty()) {
                    raid.attackerShips
                } else {
                    mapOf(CARRIER_MK1 to 1, FIGHTER_MK1 to 3, INTERCEPTOR_MK1 to 2)
                }
                val assaultTroops = if (raid.attackerTroops.isNotEmpty()) {
                    raid.attackerTroops
                } else {
                    mapOf(TroopType.INFANTRY to 14, TroopType.MECH to 1)
                }
                val resolution = combatEngine.resolve(
                    BattleSetup(
                        planet = colony,
                        attacker = BattleForce(
                            playerId = attackerLeaderId,
                            faction = attackerFaction,
                            ships = assaultShips,
                            troops = assaultTroops,
                            cosmetics = CosmeticLoadout(),
                            defenseMultiplier = 1.0
                        ),
                        defenderPlayerId = currentPlayer.id,
                        defenderFaction = currentPlayer.faction,
                        defenderCosmetics = currentPlayer.cosmetics,
                        seed = battleSeed,
                        defenderDefenseMultiplier = TechTree.defenseMultiplier(state.techTree),
                        damageRules = config.battleDamage,
                        operationKind = BattleOperationKind.COLONY_ASSAULT,
                        attackerTech = TechTreeState(),
                        balanceConfig = config
                    )
                )
                val report = resolution.report
                battleReportsToAdd += report
                resolvedCount++

                // Предохранитель 4: щит передышки 8–12 ч после любой попытки захвата.
                val shieldDuration = if (report.isPlanetCaptured) {
                    rules.postAssaultShieldMaxMs
                } else {
                    rules.postAssaultShieldMinMs
                }
                val shieldUntil = raid.arrivesAt + shieldDuration
                currentPlayer = currentPlayer.copy(
                    postAssaultShieldUntilMs = maxOf(currentPlayer.postAssaultShieldUntilMs, shieldUntil)
                )

                if (report.isPlanetCaptured) {
                    // Эвакуируем оставшиеся (не-avoid) флагманы игрока перед сменой владельца.
                    val evacuated = FlagshipOps.evacuateFlagshipsOnOwnershipChange(
                        state = state.copy(
                            player = currentPlayer,
                            planets = state.planets.map { planets[it.id] ?: it }
                        ),
                        planetId = colony.id,
                        newOwnerId = attackerLeaderId,
                        now = raid.arrivesAt,
                        rules = config.flagshipRepair
                    )
                    currentPlayer = evacuated.state.player
                    evacuated.state.planets.forEach { planets[it.id] = it }

                    // Предохранитель 5 (окно реванша): здания остаются повреждёнными по CaptureDamage,
                    // а стартовый гарнизон/флот ИИ не раздувается до капа.
                    val damagedCaptured = CaptureDamage.markDamaged(resolution.planet)
                    val modestGarrison = buildMap {
                        val inf = (report.survivingAttackerTroops[TroopType.INFANTRY] ?: 0).coerceAtMost(10)
                        val mech = (report.survivingAttackerTroops[TroopType.MECH] ?: 0).coerceAtMost(1)
                        if (inf > 0) put(TroopType.INFANTRY, inf)
                        if (mech > 0) put(TroopType.MECH, mech)
                    }
                    val modestFleet = report.survivingAttackerShips
                        .filterKeys { it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO }
                        .entries
                        .sortedBy { it.key.id }
                        .take(2)
                        .associate { (ship, cnt) -> ship to cnt.coerceAtMost(2) }
                        .filterValues { it > 0 }
                    planets[colony.id] = damagedCaptured.copy(
                        ownerId = attackerLeaderId,
                        garrison = modestGarrison,
                        stationedFleet = modestFleet,
                        postAssaultShieldUntilMs = shieldUntil
                    )
                    newlyCapturedPlanetIds += colony.id
                    eventsToAdd += EmpireEvent(
                        id = eventId(),
                        timestamp = raid.arrivesAt,
                        kind = EmpireEventKind.AI_RAID,
                        title = "КОЛОНИЯ ЗАХВАЧЕНА АЛЬЯНСОМ: $name",
                        detail = "$label ЗАХВАТИЛ КОЛОНИЮ · ОКНО РЕВАНША · РАУНДЫ ${report.spaceRounds + report.groundRounds}",
                        planetId = colony.id,
                        battleId = report.battleId
                    )
                } else {
                    val defended = RaidShield.afterRaid(
                        resolution.planet.copy(postAssaultShieldUntilMs = shieldUntil),
                        raid.arrivesAt,
                        config.homeDefense
                    )
                    planets[colony.id] = defended
                    returnShipsToAlliance(
                        report.survivingAttackerShips.filterKeys { it.hull != ShipClass.CARRIER },
                        raid.originPlanetId,
                        attackerAlliance,
                        planets
                    )
                    eventsToAdd += EmpireEvent(
                        id = eventId(),
                        timestamp = raid.arrivesAt,
                        kind = EmpireEventKind.AI_RAID,
                        title = "ШТУРМ АЛЬЯНСА ОТРАЖЁН: $name",
                        detail = "$label ОТБИТ · ЩИТ ПЕРЕДЫШКИ · РАУНДЫ ${report.spaceRounds + report.groundRounds}",
                        planetId = colony.id,
                        battleId = report.battleId
                    )
                }
                return@forEach
            }

            // Обычный приграничный налёт ИИ-альянса (только склад, без захвата/сноса/урона маяку),
            // но с честным BattleReport и учётом офлайн-прибытия.
            if (RaidShield.isActive(colony, raid.arrivesAt)) {
                return@forEach
            }
            val outcome = RaidResolver.resolveArrival(
                colony = colony,
                raidPower = raid.raidPower,
                rules = raidRules,
                allyBonus = allyBonus,
                techTree = state.techTree
            )
            val raidShips = if (raid.attackerShips.isNotEmpty()) {
                raid.attackerShips
            } else {
                mapOf(INTERCEPTOR_MK1 to (raid.raidPower / 60).coerceIn(2, 6))
            }
            val battleResolution = combatEngine.resolve(
                BattleSetup(
                    planet = colony,
                    attacker = BattleForce(
                        playerId = attackerLeaderId,
                        faction = attackerFaction,
                        ships = raidShips,
                        troops = emptyMap(),
                        cosmetics = CosmeticLoadout(),
                        defenseMultiplier = 1.0
                    ),
                    defenderPlayerId = currentPlayer.id,
                    defenderFaction = currentPlayer.faction,
                    defenderCosmetics = currentPlayer.cosmetics,
                    seed = battleSeed,
                    defenderDefenseMultiplier = TechTree.defenseMultiplier(state.techTree),
                    damageRules = config.battleDamage,
                    operationKind = BattleOperationKind.PIRATE_RAID,
                    attackerTech = TechTreeState(),
                    balanceConfig = config
                )
            )
            val raidReport = battleResolution.report.copy(
                winnerId = if (outcome.repelled) currentPlayer.id else attackerLeaderId,
                isPlanetCaptured = false,
                lootedResources = outcome.looted
            )
            battleReportsToAdd += raidReport
            resolvedCount++
            planets[colony.id] = RaidShield.afterRaid(
                outcome.colony,
                raid.arrivesAt,
                config.homeDefense
            )
            val detail = if (outcome.repelled) {
                "ЗАЩИТА ${outcome.defense.total} · $label ${outcome.raidPower} · ПОБЕДА"
            } else {
                "ЗАЩИТА ${outcome.defense.total} · $label ${outcome.raidPower} · " +
                    "−${outcome.looted.metal.toInt()} MTL · −${outcome.looted.gas.toInt()} GAS · " +
                    "−${outcome.looted.crystals.toInt()} CRY"
            }
            eventsToAdd += EmpireEvent(
                id = eventId(),
                timestamp = raid.arrivesAt,
                kind = EmpireEventKind.AI_RAID,
                title = if (outcome.repelled) "НАЛЁТ АЛЬЯНСА ОТРАЖЁН: $name" else "НАЛЁТ АЛЬЯНСА: $name",
                detail = detail,
                planetId = outcome.planetId,
                battleId = raidReport.battleId
            )
        }
        return AiRaidResolutionOutcome(
            player = currentPlayer,
            remainingRaids = kept,
            resolvedCount = resolvedCount
        )
    }

    private fun applyTensionDecay(
        alliancesById: MutableMap<String, Alliance>,
        playerId: String,
        lastTick: Long,
        now: Long,
        rules: BalanceConfig.AiEmpireRules
    ) {
        if (rules.tensionDecayPerDay <= 0 || now <= lastTick) return
        val stepMs = (DAY_MS / rules.tensionDecayPerDay.toLong()).coerceAtLeast(1L)
        val decayPoints = ((now / stepMs) - (lastTick / stepMs)).toInt().coerceAtLeast(0)
        if (decayPoints <= 0) return
        alliancesById.entries.forEach { (id, alliance) ->
            if (alliance.aiMembers.isNotEmpty() && !alliance.contains(playerId) && alliance.aiBorderTension > 0) {
                alliancesById[id] = alliance.copy(
                    aiBorderTension = (alliance.aiBorderTension - decayPoints).coerceAtLeast(0)
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Вспомогательные детерминированные утилиты
    // -------------------------------------------------------------------------

    private fun countAllianceBases(alliance: Alliance, planets: Collection<Planet>): Int =
        planets.count { it.ownerId != null && alliance.contains(it.ownerId) }

    private fun countDefenderBases(
        defenderOwnerId: String?,
        alliances: Collection<Alliance>,
        planets: Collection<Planet>
    ): Int {
        if (defenderOwnerId == null) return 0
        val defAlliance = alliances.firstOrNull { it.contains(defenderOwnerId) }
        return if (defAlliance != null) {
            countAllianceBases(defAlliance, planets)
        } else {
            planets.count { it.ownerId == defenderOwnerId }
        }
    }

    private fun isSkirmishCombatShip(ship: ShipType): Boolean =
        ship.hull != ShipClass.CARRIER && ship.hull != ShipClass.CARGO

    private fun combatShipCount(planet: Planet): Int =
        planet.stationedFleet.entries
            .filter { isSkirmishCombatShip(it.key) }
            .sumOf { it.value.coerceAtLeast(0) }

    private fun splitDetachment(fleet: Map<ShipType, Int>): Pair<Map<ShipType, Int>, Map<ShipType, Int>> {
        val totalCombat = fleet.entries
            .filter { isSkirmishCombatShip(it.key) }
            .sumOf { it.value.coerceAtLeast(0) }
        if (totalCombat < 2) return emptyMap<ShipType, Int>() to fleet
        var toSend = (totalCombat / 2).coerceIn(1, 4).coerceAtMost(totalCombat - 1)
        val detachment = mutableMapOf<ShipType, Int>()
        val remaining = fleet.toMutableMap()
        val sortedCombat = fleet.entries
            .filter { isSkirmishCombatShip(it.key) && it.value > 0 }
            .sortedBy { it.key.id }
        for ((ship, count) in sortedCombat) {
            if (toSend <= 0) break
            val take = minOf(count, toSend)
            if (take > 0) {
                detachment[ship.blueprint] = (detachment[ship.blueprint] ?: 0) + take
                val left = count - take
                if (left > 0) remaining[ship] = left else remaining.remove(ship)
                toSend -= take
            }
        }
        return detachment to remaining.filterValues { it > 0 }
    }

    private fun detachmentPower(ships: Map<ShipType, Int>, faction: Faction): Int =
        ships.entries.sumOf { (ship, count) ->
            floor(ship.statsFor(faction).damage * count.coerceAtLeast(0)).toInt()
        }

    private fun applyShipLoss(ships: Map<ShipType, Int>, lossFraction: Double): Map<ShipType, Int> =
        ships.mapValues { (_, count) ->
            val safe = count.coerceAtLeast(0)
            (safe - (safe * lossFraction).roundToInt()).coerceAtLeast(0)
        }.filterValues { it > 0 }

    private fun applyTroopLoss(troops: Map<TroopType, Int>, lossFraction: Double): Map<TroopType, Int> =
        troops.mapValues { (_, count) ->
            val safe = count.coerceAtLeast(0)
            (safe - (safe * lossFraction).roundToInt()).coerceAtLeast(0)
        }.filterValues { it > 0 }

    private fun returnShipsToAlliance(
        ships: Map<ShipType, Int>,
        originPlanetId: String,
        alliance: Alliance?,
        planets: MutableMap<String, Planet>
    ) {
        if (ships.isEmpty() || alliance == null) return
        val origin = planets[originPlanetId]?.takeIf { it.ownerId != null && alliance.contains(it.ownerId) }
        val berth = origin ?: planets.values
            .filter { it.ownerId != null && alliance.contains(it.ownerId) }
            .minByOrNull { it.id }
            ?: return
        val merged = berth.stationedFleet.toMutableMap()
        ships.forEach { (ship, count) ->
            if (count > 0) merged[ship.blueprint] = (merged[ship.blueprint] ?: 0) + count
        }
        planets[berth.id] = berth.copy(stationedFleet = merged)
    }

    private fun deterministicEventIdFactory(state: GameState, now: Long): () -> String {
        var seq = 0
        val seed = if (state.worldSeed != 0L) state.worldSeed else AllianceAi.DEFAULT_SEED
        return {
            seq++
            "evt_ai_${now}_${Math.floorMod(mix(seed, now, seq.toLong()), 1_000_000L)}_$seq"
        }
    }

    private fun mix(seed: Long, window: Long, salt: Long): Long {
        var z = seed xor (window * 0x9E3779B97F4A7C15uL.toLong()) xor (salt * 0xBF58476D1CE4E5B9uL.toLong())
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBuL.toLong()
        return z xor (z ushr 31)
    }

    private fun unitDouble(hash: Long): Double =
        (hash ushr 11).toDouble() / (1L shl 53).toDouble()

    private fun pickIndex(hash: Long, size: Int): Int =
        Math.floorMod(hash, size.toLong()).toInt()
}
