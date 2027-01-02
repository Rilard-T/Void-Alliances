package com.voidalliances.core.server

import com.voidalliances.core.alliance.AiEmpireExpansion
import com.voidalliances.core.alliance.AiWorldOps
import com.voidalliances.core.alliance.AllianceAi
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.economy.DailyContracts
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.OrbitalDefenseBuildOrder
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipBuildOrder
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopBuildOrder
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.offline.OfflineProgress
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.progression.CommanderXpSource
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.PirateCitadelOps
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import com.voidalliances.core.tutorial.Prologue
import com.voidalliances.core.tutorial.PrologueStep
import kotlin.random.Random

/**
 * Детерминированный движок тика симуляции (`advance`, `advancePlanet`,
 * `completeProduction`, пассивные события, сборка `OfflineSummary`).
 *
 * Шаг 4 рефакторинга: 1-в-1 перенос из [LocalAuthoritativeServer]. Все шаги
 * выполняются в исходной последовательности, порядок мутации коллекций и
 * генерации детерминированного RNG от `seed` полностью сохранены.
 */
internal class ServerTickResolver(
    private val balance: () -> BalanceConfig,
    combatEngine: CombatEngine,
    private val eventId: () -> String,
    private val entityId: (String) -> String,
    private val launchFleet: (GameState, Long, LaunchFleetRequest) -> GameState,
    private val maybePirateRaid: (
        state: GameState,
        planets: MutableMap<String, Planet>,
        now: Long,
        events: MutableList<EmpireEvent>,
        damagedSystems: MutableSet<String>,
    ) -> Triple<Long, Int, List<ActiveRaid>>,
    private val applyPrologue: (GameState, Set<PrologueStep>, Long) -> GameState,
) {
    private val missionResolver = MissionResolutionResolver(combatEngine, eventId)

    /**
     * «Догоняет» состояние до [now]:
     *  1. Для каждой планеты кусочно начисляет добычу, разбивая интервал в моменты
     *     завершения строек (иначе улучшенная шахта давала бы новый доход за всё
     *     прошедшее время, включая период до своего завершения).
     *  2. Завершает стройки и заказы производства (корабли/десант).
     *  3. Удаляет истёкшие PvE-аномалии.
     *  4. Обрабатывает флоты: бой по прибытии, возврат выживших домой.
     *  5. Формирует журнал событий, пассивные события, налёты, авто-маршруты,
     *     цитадели, ИИ-альянсы и шаги пролога.
     */
    fun advance(state: GameState, now: Long, scale: Double, aiEmpirePaused: Boolean = false): GameState {
        val balanceConfig = balance()

        // 1. Экономика и очереди производства.
        val planets = state.planets.associateBy { it.id }.toMutableMap()
        state.planets.forEach { planet ->
            val planetTechTree = if (planet.ownerId == state.player.id) state.techTree else TechTreeState()
            planets[planet.id] = advancePlanet(
                planet = planet,
                faction = state.player.faction,
                from = state.serverTimestamp,
                now = now,
                balanceConfig = balanceConfig,
                techTree = planetTechTree,
                worldSeed = state.worldSeed,
            )
        }

        // 2. Аномалии живут ограниченное время.
        val anomalies = state.anomalies.associateBy { it.id }.toMutableMap()
        anomalies.entries.removeAll { !it.value.isActiveAt(now) }

        val reports = state.battleReports.toMutableList()
        var player = state.player
        // Пассивный доход stellarCredits от торговых узлов.
        val elapsedSeconds = ((now - state.serverTimestamp) / 1000L).coerceAtLeast(0L)
        val tradeHubLevels = state.planets
            .filter { it.ownerId == state.player.id }
            .sumOf { planet -> planet.slots.filter { it.type == BuildingType.TRADE_HUB }.sumOf { it.level } }
        if (elapsedSeconds > 0L && tradeHubLevels > 0) {
            player = player.copy(stellarCredits = player.stellarCredits + elapsedSeconds * tradeHubLevels.toLong())
        }
        val ownedCosmetics = state.ownedCosmetics.toMutableSet()
        val scratch = MissionTickScratch(
            state = state,
            now = now,
            balanceConfig = balanceConfig,
            planets = planets,
            anomalies = anomalies,
            player = player,
            reports = reports,
            ownedCosmetics = ownedCosmetics,
            resolvedFleets = mutableListOf(),
            flagshipLoads = state.flagshipLoads.toMutableList(),
            spyReportsToAdd = mutableMapOf(),
            planetIntelToAdd = mutableMapOf(),
            empireEventsToAdd = mutableListOf(),
            clearedCitadels = mutableSetOf(),
        )
        missionResolver.resolveMissions(scratch)
        player = scratch.player

        // Журнал событий: завершение строек/найма по таймерам.
        val completedBuildings = appendCompletionEvents(state, planets, now, scratch.empireEventsToAdd)

        // Пассивная генерация: редкий спавн без сканера, с кулдауном,
        // вероятностью и лимитом активных событий на систему.
        val lastPassiveEventAt = maybeSpawnPassiveEvent(state, anomalies, planets, now, balanceConfig)

        // [V68] Периодический 6-часовой детерминированный респавн рейдовых аномалий в пульсарах.
        val lastPulsarRespawnAt = maybeRespawnPulsarAnomalies(state, anomalies, planets, now)

        // Системы, где налёт прорвал оборону: маяк там получает повреждение.
        val beaconDamagedSystems = mutableSetOf<String>()
        val (lastPirateRaidAt, pirateRaidCount, activeRaids) =
            maybePirateRaid(state, planets, now, scratch.empireEventsToAdd, beaconDamagedSystems)
        var warpBeacons = state.warpBeacons
        beaconDamagedSystems.forEach { systemId ->
            warpBeacons = WarpBeaconOps.damage(
                state.copy(warpBeacons = warpBeacons),
                systemId,
                balanceConfig.warpBeacons
            ).warpBeacons
        }

        val existingEventIds = state.empireEvents.mapTo(HashSet()) { it.id }
        val uniqueNewEvents = scratch.empireEventsToAdd
            .filter { it.id !in existingEventIds }
            .distinctBy { it.id }
        val boundedClearedCitadels = (state.clearedCitadelIds + scratch.clearedCitadels)
            .toList()
            .takeLast(64)
            .toSet()
        val activeScanCooldowns = state.deepScanCooldowns.filterValues { it > now }

        val updatedPlanetsList = planets.values.toList()
        val tickState = state.copy(planets = updatedPlanetsList, player = player)
        val contractHourlyIncome = DailyContracts.empireHourlyIncome(tickState, balanceConfig)
        val ensuredDailyBoard = DailyContracts.ensureCurrentDay(
            tickState,
            now,
            balanceConfig
        )
        val updatedDailyBoard = if (scratch.completedOperations > 0) {
            DailyContracts.recordProgress(
                ensuredDailyBoard,
                DailyTaskKind.COMPLETE_OPERATION,
                scratch.completedOperations
            )
        } else {
            ensuredDailyBoard
        }

        val advancedTechTree = TechTree.advance(state.techTree, now, state.worldSeed)
        var updatedAlliances = state.alliances
        if (scratch.tensionDeltas.isNotEmpty()) {
            scratch.tensionDeltas.entries
                .sortedBy { it.key }
                .forEach { (ownerId, delta) ->
                    updatedAlliances = AiWorldOps.adjustTensionForOwner(
                        alliances = updatedAlliances,
                        playerId = player.id,
                        targetOwnerId = ownerId,
                        delta = delta
                    )
                }
        }
        val advanced = state.copy(
            player = player,
            planets = updatedPlanetsList,
            alliances = updatedAlliances,
            flagshipLoads = scratch.flagshipLoads.toList(),
            fleets = scratch.resolvedFleets,
            anomalies = anomalies.values.toList(),
            ownedCosmetics = ownedCosmetics,
            battleReports = reports.takeLast(LocalAuthoritativeServer.MAX_BATTLE_REPORTS),
            spyReports = state.spyReports + scratch.spyReportsToAdd,
            planetIntel = state.planetIntel + scratch.planetIntelToAdd,
            empireEvents = (state.empireEvents + uniqueNewEvents).takeLast(80),
            serverTimestamp = now,
            timeScale = scale,
            // Сводка живёт до нового офлайн-догона (её читает журнал/HUD).
            lastOfflineSummary = state.lastOfflineSummary,
            lastPassiveEventAt = lastPassiveEventAt,
            lastPulsarRespawnAt = lastPulsarRespawnAt,
            lastPirateRaidAt = lastPirateRaidAt,
            pirateRaidCount = pirateRaidCount,
            activeRaids = activeRaids,
            // Контракты NPC-связных: истечение сроков, кулдауны и окно
            // обновления догоняются здесь же — без задних начислений.
            contracts = Contracts.advance(
                state.contracts,
                now,
                state.worldSeed,
                Contracts.empireHqLevel(updatedPlanetsList, player.id),
                hourlyIncome = contractHourlyIncome,
            ),
            dailyContractBoard = updatedDailyBoard,
            // Дерево технологий: завершение текущего исследования при догоне.
            techTree = advancedTechTree,
            // Зачищенные цитадели уходят из мира и больше не спавнятся (история ограничена 64 ID).
            pirateCitadels = state.pirateCitadels.filterNot { it.id in scratch.clearedCitadels },
            clearedCitadelIds = boundedClearedCitadels,
            deepScanCooldowns = activeScanCooldowns,
            warpBeacons = warpBeacons
        )
        // [V66a-2] Опыт Командира за естественные завершения строек и исследований.
        var progressed = advanced
        if (completedBuildings > 0) {
            progressed = CommanderProgression.addXp(
                progressed,
                CommanderProgression.xpFor(CommanderXpSource.BUILDING_COMPLETE) * completedBuildings,
                CommanderXpSource.BUILDING_COMPLETE,
                now,
                eventId
            )
        }
        val newTechs = advancedTechTree.completed - state.techTree.completed
        newTechs.sorted().forEach { _ ->
            progressed = CommanderProgression.addXp(
                progressed,
                CommanderProgression.xpFor(CommanderXpSource.TECH_COMPLETE),
                CommanderXpSource.TECH_COMPLETE,
                now,
                eventId
            )
        }
        // Авто-маршруты грузовых транспортов: детерминированный тик после
        // обработки миссий, чтобы челнок сначала вернулся домой, а уже потом
        // запускался следующий рейс.
        val withCargoRoutes = CargoRouteOps.tick(progressed, now) { snapshot, request ->
            launchFleet(snapshot, now, request)
        }
        // Детерминированный спавн/истечение временных пиратских цитаделей
        // в межзвёздном пространстве (seed + номер временного окна).
        val withCitadels = PirateCitadelOps.refresh(withCargoRoutes, now, balanceConfig.pirateCitadels)
        // Лёгкие ИИ-альянсы: заявки, общий чат и поддержка союзников —
        // только по детерминированному расписанию, без тяжёлой симуляции.
        val withAlliances = AllianceAi.tick(withCitadels, now, balanceConfig.allianceAi)
        // [V66a-1 / V69a] Живые ИИ-альянсы: 30-мин пульс (в офлайн-чанках на паузе,
        // затем единый расчёт в settleOfflineAi без офлайн-грифинга).
        val withAiEmpires = if (aiEmpirePaused) {
            withAlliances
        } else {
            AiEmpireExpansion.tick(
                state = withAlliances,
                now = now,
                config = balanceConfig,
                eventId = eventId
            )
        }
        // Пролог-обучение: шаги закрываются по фактическим изменениям
        // состояния (стройка, верфь, миссия, сигнал, альянс), в любом порядке.
        return applyPrologue(
            withAiEmpires,
            Prologue.detect(state, advanced) + Prologue.detect(withCitadels, withAiEmpires),
            now
        )
    }

    /** [V69a] Единый офлайн-расчёт ИИ-альянсов после `alignClockAfterOffline`. */
    fun settleOfflineAi(state: GameState, now: Long): GameState =
        AiEmpireExpansion.settleOffline(state, now, balance(), eventId)

    /**
     * [V65g] Выравнивает часы состояния по реальному `nowMs` после офлайн-догона.
     *
     * Необработанный хвост реального времени (сверх суточного капа) не должен
     * оставаться в прошлом: иначе сессия жила бы на устаревшем `lastTickMs`, а
     * повторный запуск снова запускал 24-часовой догон и повторял награды.
     * Добыча за хвост не начисляется; просроченные таймеры строек и очередей
     * фиксируются по актуальному `nowMs`, а метки ресурсов/журнала — по нему же.
     */
    fun alignClockAfterOffline(state: GameState, nowMs: Long): GameState {
        val target = maxOf(nowMs, state.serverTimestamp)
        val planets = state.planets.map { planet ->
            val clockAligned = planet.copy(
                resources = planet.resources.copy(
                    serverTimestamp = maxOf(planet.resources.serverTimestamp, target)
                )
            )
            val produced = completeProduction(clockAligned, target)
            produced.copy(
                slots = produced.slots.map { slot ->
                    val completesAt = slot.upgradeCompletesAt
                    if (completesAt != null && completesAt <= target) {
                        slot.copy(level = slot.level + 1, upgradeCompletesAt = null)
                    } else {
                        slot
                    }
                }
            )
        }
        val aligned = state.copy(serverTimestamp = target, planets = planets)
        return aligned.copy(
            techTree = TechTree.advance(aligned.techTree, target, aligned.worldSeed)
        )
    }

    /**
     * Формирует итоговую офлайн-сводку [OfflineProgress] и при наличии реального
     * периода отсутствия (>= 1 мин) и счётчиков добавляет строку в журнал империи.
     */
    fun applyOfflineSummary(
        initial: GameState,
        fresh: GameState,
        start: Long,
        offlineElapsed: Long,
        chunksCount: Int,
        caughtUpMs: Long,
    ): GameState {
        val summary = OfflineProgress.summarize(
            before = initial,
            after = fresh,
            elapsedMs = offlineElapsed,
            chunks = chunksCount,
            caughtUpMs = caughtUpMs,
        )
        val hasSummaryCounters = summary.buildingsCompleted > 0 ||
            summary.shipsBuilt > 0 ||
            summary.troopsBuilt > 0 ||
            summary.missionsCompleted > 0 ||
            summary.raids > 0 ||
            summary.coloniesLost > 0
        // [V51] Запись «ОФЛАЙН: ПРОПУЩЕНО 0 МИН» в журнал не попадает:
        // нужен реальный офлайн-период (минимум 1 минута), иначе при
        // открытии приложения пишется мусорная нулевая строка.
        val hasRealOfflinePeriod = summary.elapsedMs >= 60_000L
        return if (summary.hasChanges) {
            fresh.copy(
                lastOfflineSummary = summary,
                // Минимальная индикация в существующем журнале: одна строка
                // со структурированной сводкой офлайн-догона (только если есть
                // ненулевые счётчики построек, кораблей, десанта, миссий или налётов).
                empireEvents = if (hasSummaryCounters && hasRealOfflinePeriod) {
                    (fresh.empireEvents + EmpireEvent(
                        id = eventId(),
                        timestamp = start,
                        kind = EmpireEventKind.OFFLINE_SUMMARY,
                        title = "ОФЛАЙН: ПРОПУЩЕНО ${summary.elapsedMs / 60_000L} МИН",
                        detail = buildList {
                            if (summary.buildingsCompleted > 0) add("ПОСТРОЙКИ ${summary.buildingsCompleted}")
                            if (summary.shipsBuilt > 0) add("КОРАБЛИ ${summary.shipsBuilt}")
                            if (summary.troopsBuilt > 0) add("ДЕСАНТ ${summary.troopsBuilt}")
                            if (summary.missionsCompleted > 0) add("МИССИИ ${summary.missionsCompleted}")
                            if (summary.raids > 0) add("НАЛЁТЫ ${summary.raids} (ОТБИТО ${summary.raidsRepelled})")
                            if (summary.coloniesLost > 0) add("ПОТЕРЯНО КОЛОНИЙ ${summary.coloniesLost}")
                        }.joinToString(" · "),
                    )).takeLast(80)
                } else {
                    fresh.empireEvents
                },
            )
        } else {
            fresh.copy(lastOfflineSummary = null)
        }
    }

    private fun appendCompletionEvents(
        state: GameState,
        planets: Map<String, Planet>,
        now: Long,
        empireEventsToAdd: MutableList<EmpireEvent>,
    ): Int {
        var buildingsCompleted = 0
        state.planets.forEach { oldPlanet ->
            val newPlanet = planets[oldPlanet.id] ?: return@forEach
            oldPlanet.slots.forEach { oldSlot ->
                val newSlot = newPlanet.slots.firstOrNull { it.slotId == oldSlot.slotId } ?: return@forEach
                if (oldSlot.upgradeCompletesAt != null && oldSlot.upgradeCompletesAt <= now &&
                    newSlot.upgradeCompletesAt == null && newSlot.level > oldSlot.level && oldSlot.type != null
                ) {
                    buildingsCompleted++
                    empireEventsToAdd += EmpireEvent(
                        id = eventId(),
                        timestamp = now,
                        kind = EmpireEventKind.BUILDING_COMPLETED,
                        title = "СТРОЙКА: ${oldSlot.type?.displayName ?: "—"}",
                        detail = "УР.${newSlot.level}",
                        planetId = oldPlanet.id
                    )
                }
            }
            oldPlanet.shipBuildQueue.forEach { oldOrder ->
                if (oldOrder.completesAt <= now && newPlanet.shipBuildQueue.none { it.orderId == oldOrder.orderId }) {
                    empireEventsToAdd += EmpireEvent(
                        id = eventId(),
                        timestamp = now,
                        kind = EmpireEventKind.SHIP_BUILT,
                        title = "ВЕРФЬ: ${oldOrder.shipType.hull.displayName}",
                        detail = "${oldOrder.remainingCount} ШТ.",
                        planetId = oldPlanet.id
                    )
                }
            }
            oldPlanet.troopBuildQueue.forEach { oldOrder ->
                if (oldOrder.completesAt <= now && newPlanet.troopBuildQueue.none { it.orderId == oldOrder.orderId }) {
                    empireEventsToAdd += EmpireEvent(
                        id = eventId(),
                        timestamp = now,
                        kind = EmpireEventKind.TROOP_BUILT,
                        title = "КАЗАРМА: ${oldOrder.troopType.displayName}",
                        detail = "${oldOrder.remainingCount} ШТ.",
                        planetId = oldPlanet.id
                    )
                }
            }
        }
        return buildingsCompleted
    }

    /**
     * «Золотая середина» пассивного спавна: проверка раз в `passiveCheckMs`,
     * шанс `passiveChance`, не более `maxActivePerSystem` событий на систему.
     *
     * @return новая метка последней проверки (её пишем в состояние).
     */
    private fun maybeSpawnPassiveEvent(
        state: GameState,
        anomalies: MutableMap<String, SpaceAnomaly>,
        planets: MutableMap<String, Planet>,
        now: Long,
        balanceConfig: BalanceConfig,
    ): Long {
        val rules = balanceConfig.events
        val last = state.lastPassiveEventAt
        if (now - last < rules.passiveCheckMs) return last
        val systems = state.ownedPlanets().map { it.systemId }.distinct()
        if (systems.isEmpty()) return now
        val rng = Random(now / rules.passiveCheckMs * 131L + systems.size)
        if (rng.nextDouble() > rules.passiveChance) return now
        val systemId = systems[rng.nextInt(systems.size)]
        if (!EventSpawnRules.canSpawn(systemId, anomalies.values.toList(), now, rules.maxActivePerSystem)) {
            return now
        }
        val spot = EventSpawnRules.pickSpot(
            systemId = systemId,
            planets = planets.values.toList(),
            anomalies = anomalies.values.toList(),
            now = now,
            seed = rng.nextLong(),
            minDistance = rules.minDistance
        ) ?: return now
        // [V66a-1] Вариант A: класс звезды и газовые гиганты системы влияют
        // только на таблицу/редкость аномалий.
        val starSystem = state.system(systemId)
        val gasGiants = planets.values.count { it.systemId == systemId && it.biome == com.voidalliances.core.model.Biome.GAS_GIANT }
        val type = EventSpawnRules.rollAnomalyType(
            starClass = starSystem?.starClass ?: com.voidalliances.core.model.StarClass.G,
            gasGiantsInSystem = gasGiants,
            roll = rng.nextInt(10_000)
        )
        val anomaly = buildAnomaly(
            type = type,
            systemId = systemId,
            now = now,
            spot = spot,
            balanceConfig = balanceConfig,
            idPrefix = "anomaly_passive",
            entityId = entityId,
            referenceHourly = Economy.referenceHourlyIncome(state, balanceConfig),
            system = starSystem,
            playerBaselinePower = com.voidalliances.core.balance.WorldDifficulty.typicalPlayerFleetPower(state),
            seed = rng.nextLong(),
        )
        anomalies[anomaly.id] = anomaly
        return now
    }

    /**
     * [V68] Детерминированный 6-часовой респавн боевых/кристаллических аномалий
     * в рейдовых зонах пульсаров (`StarClass.PULSAR`: `Vela X-1`, `Cygni-PSR`).
     */
    private fun maybeRespawnPulsarAnomalies(
        state: GameState,
        anomalies: MutableMap<String, SpaceAnomaly>,
        planets: MutableMap<String, Planet>,
        now: Long,
    ): Long {
        val last = state.lastPulsarRespawnAt
        if (last > 0L && now - last < PULSAR_RESPAWN_WINDOW_MS) return last
        val pulsarSystems = state.systems
            .filter { it.starClass == com.voidalliances.core.model.StarClass.PULSAR }
            .sortedBy { it.id }
        if (pulsarSystems.isEmpty()) return now
        val windowIndex = (now / PULSAR_RESPAWN_WINDOW_MS).coerceAtLeast(0L)
        val planetList = planets.values.toList()
        pulsarSystems.forEach { system ->
            val hasActive = anomalies.values.any { it.systemId == system.id && it.isActiveAt(now) }
            if (!hasActive) {
                val seed = state.worldSeed xor
                    (system.id.hashCode().toLong() * 0x9E37_79B9L) xor
                    (windowIndex * 0x85EB_CA6BL)
                val id = "anomaly_pulsar_${system.id.removePrefix("system_")}_$windowIndex"
                val spawned = buildPulsarRaidAnomaly(
                    system = system,
                    planets = planetList,
                    existingAnomalies = anomalies.values.toList(),
                    now = now,
                    seed = seed,
                    id = id,
                    balanceConfig = state.balanceConfig,
                    referenceHourly = Economy.referenceHourlyIncome(state, state.balanceConfig),
                    playerBaselinePower = com.voidalliances.core.balance.WorldDifficulty.typicalPlayerFleetPower(state),
                )
                anomalies[spawned.id] = spawned
            }
        }
        return now
    }

    /**
     * Кусочное начисление добычи и завершение строек на одной планете.
     *
     * Очереди производства не влияют на добычу, поэтому их можно применить
     * до начисления: заказ завершается ровно в свой `completesAt`, а не в
     * «конец интервала». Несколько заказов обрабатываются по времени завершения,
     * чтобы порядок пополнения флота был детерминирован.
     */
    internal fun advancePlanet(
        planet: Planet,
        faction: Faction,
        from: Long,
        now: Long,
        balanceConfig: BalanceConfig,
        techTree: TechTreeState = TechTreeState(),
        worldSeed: Long = 0L,
    ): Planet {
        var current = completeProduction(planet, now)
        // Стройки, чей таймер уже истёк к моменту now, не должны зависать,
        // даже если serverTimestamp планеты равен now (нулевая дельта добычи).
        val completedThreshold = now
        var cursor = current.resources.serverTimestamp.takeIf { it > 0L }?.coerceAtLeast(from) ?: from
        if (now <= cursor) {
            return current.copy(
                slots = current.slots.map { slot ->
                    val completesAt = slot.upgradeCompletesAt
                    if (completesAt != null && completesAt <= completedThreshold) {
                        slot.copy(level = slot.level + 1, upgradeCompletesAt = null)
                    } else {
                        slot
                    }
                }
            )
        }

        // Стройки, которые уже завершились к моменту cursor, применяем сразу:
        // их время истекло до начала начисления.
        current = current.copy(
            slots = current.slots.map { slot ->
                val completesAt = slot.upgradeCompletesAt
                if (completesAt != null && completesAt <= cursor) {
                    slot.copy(level = slot.level + 1, upgradeCompletesAt = null)
                } else {
                    slot
                }
            }
        )

        while (true) {
            val nextSlotCompletion = current.slots
                .mapNotNull { it.upgradeCompletesAt }
                .filter { it > cursor && it <= now }
                .minOrNull()
            val nextTechCompletion = techTree.research?.completesAt
                ?.takeIf { it > cursor && it <= now }
            val nextCompletion = listOfNotNull(nextSlotCompletion, nextTechCompletion).minOrNull()
            val until = nextCompletion ?: now
            val seconds = (until - cursor) / 1000.0

            if (seconds > 0.0) {
                // Офлайн-догон обязан считать добычу по тому же балансу и технологиям,
                // что и тик: иначе догон чанками расходится.
                val activeTechTree = TechTree.advance(techTree, cursor, worldSeed)
                val rate = Economy.productionPerSecond(current, faction, balanceConfig, activeTechTree)
                val capacity = Economy.storageCapacity(current)
                current = current.copy(
                    resources = current.resources
                        .accrued(rate, seconds, capacity)
                        .copy(serverTimestamp = until)
                )
            }

            if (nextCompletion == null) break

            // Стройка завершается ровно в until: уровень растёт, и следующий
            // отрезок интервала считается уже с новой добычей/вместимостью.
            current = current.copy(
                slots = current.slots.map { slot ->
                    val completesAt = slot.upgradeCompletesAt
                    if (completesAt != null && completesAt <= until) {
                        slot.copy(level = slot.level + 1, upgradeCompletesAt = null)
                    } else {
                        slot
                    }
                }
            )
            cursor = until
        }

        return current.copy(resources = current.resources.copy(serverTimestamp = now))
    }

    /**
     * Завершает заказы верфи и казармы, чей таймер уже истёк.
     * Корабли/десант появляются разом и не могут быть потеряны: они либо в очереди,
     * либо уже на планете.
     */
    internal fun completeProduction(planet: Planet, now: Long): Planet {
        if (!planet.hasProductionInProgress) return planet

        var fleet = planet.stationedFleet
        val pendingShipOrders = mutableListOf<ShipBuildOrder>()
        planet.shipBuildQueue.sortedBy { it.completesAt }.forEach { order ->
            if (order.completesAt <= now) {
                val count = order.remainingCount.coerceAtLeast(0)
                if (count > 0) {
                    fleet = mergeShips(fleet, mapOf(order.shipType to count))
                }
            } else {
                pendingShipOrders += order
            }
        }

        var garrison = planet.garrison
        val pendingTroopOrders = mutableListOf<TroopBuildOrder>()
        planet.troopBuildQueue.sortedBy { it.completesAt }.forEach { order ->
            if (order.completesAt <= now) {
                val count = order.remainingCount.coerceAtLeast(0)
                if (count > 0) {
                    garrison = mergeTroops(garrison, mapOf(order.troopType to count))
                }
            } else {
                pendingTroopOrders += order
            }
        }

        var slots = planet.slots
        val pendingOrbitalOrders = mutableListOf<OrbitalDefenseBuildOrder>()
        planet.orbitalDefenseBuildQueue.sortedBy { it.completesAt }.forEach { order ->
            if (order.completesAt <= now) {
                val count = order.remainingCount.coerceAtLeast(0)
                if (count > 0) {
                    slots = slots.map { slot ->
                        if (slot.type == BuildingType.ORBITAL_DEFENSE) {
                            slot.copy(level = slot.level + count)
                        } else slot
                    }
                }
            } else {
                pendingOrbitalOrders += order
            }
        }

        return planet.copy(
            stationedFleet = fleet,
            garrison = garrison,
            slots = slots,
            shipBuildQueue = pendingShipOrders,
            troopBuildQueue = pendingTroopOrders,
            orbitalDefenseBuildQueue = pendingOrbitalOrders
        )
    }
}
