package com.voidalliances.core.server

import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.FlagshipOps
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.PirateCitadelOps
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RaidResolver
import com.voidalliances.core.raid.RaidShield
import kotlin.random.Random

/**
 * Налёты пиратов, щит новичка, глубокое сканирование и штурм пиратских
 * цитаделей (Шаг 4 рефакторинга: 1-в-1 перенос из [LocalAuthoritativeServer],
 * логика, детерминизм и сообщения не менялись).
 *
 * Мосты наружу — только через [ServerContext]: `mutate`, `balance`, `missionId`.
 * Не имеет зависимостей на [FleetAndMissionHandler].
 */
internal class CombatAndRaidHandler(private val ctx: ServerContext) {

    /**
     * Ручной налёт из DEV-меню: тот же [RaidResolver], что и автоматический.
     *
     * Бьёт только по внешним колониям (родная система неприкосновенна),
     * списывает часть локального склада и никогда не делит гарнизон.
     */
    suspend fun pirateRaid(planetId: String?): GameState = ctx.mutate { current, now ->
        val balanceConfig = ctx.balance()
        val rules = RaidResolver.Rules.from(balanceConfig)
        if (rookieShieldActive(current, now, balanceConfig)) {
            throw GameException(
                GameErrorCode.ROOKIE_SHIELD_ACTIVE,
                "Щит новичка активен: налёты недоступны (снимите щит в профиле)"
            )
        }
        val homeSystemId = current.homeSystemIdOf(current.player.id)
        val requested = planetId?.let { current.planet(it) }
        if (requested != null && requested.ownerId == current.player.id &&
            homeSystemId != null && requested.systemId == homeSystemId
        ) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Родная система неприкосновенна: налёту доступны только внешние колонии"
            )
        }
        val colony = requested?.takeIf { it.ownerId == current.player.id }
            ?: current.planets
                .filter { it.ownerId == current.player.id && (homeSystemId == null || it.systemId != homeSystemId) }
                .maxByOrNull { it.resources.totalUnits }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Нет внешней колонии для налёта")
        if (RaidShield.isActive(colony, now)) {
            val minutes = ((colony.raidShieldUntilMs - now) / 60_000L).coerceAtLeast(1L)
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Щит после налёта активен ещё $minutes мин: повторный налёт невозможен"
            )
        }
        val allyBonus = rules.allyBonusPerMember * current.allyCount()
        val outcome = RaidResolver.resolve(
            colony = colony,
            homeSystemId = homeSystemId,
            seed = RaidResolver.seedFor(now, colony.id),
            now = now,
            rules = rules,
            allyBonus = allyBonus,
            techTree = current.techTree
        ) ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Родная система неприкосновенна")
        // Щит после налёта: 4 ч, повторный — 8 ч, дальше — 12 ч.
        val raided = current.replacePlanet(
            RaidShield.afterRaid(outcome.colony, now, balanceConfig.homeDefense)
        )
        // Прорыв обороны повреждает варп-маяк системы (если он есть).
        val damaged = if (outcome.repelled) raided else WarpBeaconOps.damage(
            raided, colony.systemId, balanceConfig.warpBeacons
        )
        damaged.copy(
            empireEvents = current.empireEvents + raidEvent(now, outcome, ctx.eventId)
        )
    }

    /**
     * Ручное включение/снятие щита новичка (тумблер в профиле).
     *
     * Родная система защищена бессрочно и без щита — это правило не трогает.
     */
    suspend fun setRookieShieldEnabled(enabled: Boolean): GameState = ctx.mutate { current, _ ->
        current.copy(
            player = current.player.copy(rookieShieldDisabledManually = !enabled)
        )
    }

    /**
     * Глубокое сканирование межзвёздья Сканером колонии.
     * Раскрывает ближайшую скрытую пиратскую цитадель; кулдаун по планете.
     */
    suspend fun scanDeepSpace(planetId: String): GameState = ctx.mutate { current, now ->
        val citadelRules = ctx.balance().pirateCitadels
        val state = if (current.pirateCitadels.isEmpty()) {
            PirateCitadelOps.refresh(current, now, citadelRules)
        } else {
            current
        }
        PirateCitadelOps.scan(state, planetId, now, citadelRules)
    }

    /** Отправить боевой флот с флагманом на штурм раскрытой цитадели. */
    suspend fun attackPirateCitadel(
        originPlanetId: String,
        citadelId: String,
        ships: Map<ShipType, Int>,
        troops: Map<TroopType, Int>
    ): GameState = ctx.mutate { current, now ->
        launchCitadelAssaultLocked(current, now, originPlanetId, citadelId, ships, troops)
            .recordDailyProgress(DailyTaskKind.DISPATCH_FLEET, 1, now, ctx.balance())
    }

    /**
     * Штурм пиратской цитадели: та же миссия ATTACK, что и рейд на аномалию,
     * но целью служит `targetCitadelId` в межзвёздном пространстве.
     */
    private fun launchCitadelAssaultLocked(
        current: GameState,
        now: Long,
        originPlanetId: String,
        citadelId: String,
        requestShips: Map<ShipType, Int>,
        requestTroops: Map<TroopType, Int>
    ): GameState {
        val balanceConfig = ctx.balance()
        val origin = current.requireOwnedPlanet(originPlanetId)
        val citadel = PirateCitadelOps.revealed(current, citadelId, now)
            ?: throw GameException(
                GameErrorCode.NOT_FOUND,
                "Цитадель не раскрыта или уже исчезла"
            )
        if (requestShips.isEmpty() || requestShips.values.all { it <= 0 }) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флот должен содержать хотя бы один корабль")
        }
        val ships = normalizeFleet(requestShips)
        val availableShips = normalizeFleet(origin.stationedFleet)
        ships.forEach { (ship, count) ->
            val available = availableShips[ship] ?: 0
            if (available < count) {
                throw GameException(
                    GameErrorCode.FLEET_UNAVAILABLE,
                    "На планете только $available ${ship.displayName}, запрошено $count"
                )
            }
        }
        if (!MissionRules.hasFlagship(ships)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Для штурма цитадели нужен флагман-авианосец")
        }
        if (ships.any { it.key.hull == ShipClass.CARGO }) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Транспорт не участвует в штурме цитадели")
        }
        run {
            val damagedCarrier = FlagshipOps.blockedCombatCarrier(current, origin.id, ships, now) ?: return@run
            val condition = FlagshipConditions.of(current.player, origin.id, damagedCarrier)
            throw GameException(
                GameErrorCode.FLAGSHIP_DAMAGED,
                "Флагман повреждён (${condition.damagePercent}%) и не может вылетать"
            )
        }
        val troops = requestTroops.filterValues { it > 0 }
        troops.forEach { (troop, count) ->
            val available = origin.garrison[troop] ?: 0
            if (available < count) {
                throw GameException(
                    GameErrorCode.FLEET_UNAVAILABLE,
                    "В гарнизоне только $available ${troop.displayName}, запрошено $count"
                )
            }
        }
        val originSystem = current.system(origin.systemId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Система колонии не найдена")
        val distance = PirateCitadelOps.distanceFrom(originSystem, citadel)
        val fuelGas = Economy.interSystemFuelCost(
            ships = ships,
            distanceUnits = distance,
            dualBeaconActive = false,
            balanceConfig = balanceConfig
        )
        if (fuelGas > Resources.EPSILON && origin.resources.gas < fuelGas - Resources.EPSILON) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Недостаточно газа для межзвёздного прыжка: нужно ${fuelGas.toLong()} GAS"
            )
        }
        val baseSeconds = Economy.anomalyTravelSeconds(
            distance, ships, current.player.faction, balanceConfig, current.techTree
        )
        val travelSeconds = FlagshipVeterancy.travelSecondsFor(
            state = current,
            originPlanetId = origin.id,
            ships = ships,
            baseSeconds = baseSeconds,
            rules = balanceConfig.flagshipVeteran
        )
        val remainingFleet = availableShips.mapValues { (ship, total) -> total - (ships[ship] ?: 0) }
            .filterValues { it > 0 }
        val remainingGarrison = origin.garrison.mapValues { (troop, total) ->
            total - (troops[troop] ?: 0)
        }.filterValues { it > 0 }
        val mission = FleetMission(
            missionId = ctx.missionId(),
            ownerId = current.player.id,
            originPlanetId = origin.id,
            missionType = MissionType.ATTACK,
            ships = ships,
            troops = troops,
            cargo = Resources(),
            departureTime = now,
            arrivalTime = now + travelSeconds * 1000L,
            status = MissionStatus.IN_TRANSIT,
            targetName = citadel.name,
            targetCitadelId = citadel.id,
            fuelGasSpent = fuelGas
        )
        return current
            .replacePlanet(
                origin.copy(
                    resources = (origin.resources - Resources(gas = fuelGas)).nonNegative(),
                    stationedFleet = remainingFleet,
                    garrison = remainingGarrison
                )
            )
            .copy(
                fleets = current.fleets + mission,
                // Отметка для пролога: шаг «разведка» не откатывается после возврата.
                player = current.player.copy(hasDispatchedFleet = true),
                empireEvents = (current.empireEvents + EmpireEvent(
                    id = ctx.eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.FLEET_LAUNCHED,
                    title = "ШТУРМ ЦИТАДЕЛИ: ${citadel.name.uppercase()}",
                    detail = "ИЗ ${origin.name.uppercase()} · ${ships.values.sum()} КОР. · ${travelSeconds}С",
                    planetId = origin.id
                )).takeLast(80)
            )
    }

    /**
     * Пассивные налёты на внешние колонии за прошедшее игровое время.
     *
     * Интервалы и цели считает [RaidResolver]; сервер только ведёт счётчики:
     * не больше [RaidResolver.Rules.maxPerOfflineSession] налётов за офлайн-сессию,
     * а родная система отсекается самим резолвером.
     */
    internal fun maybePirateRaid(
        state: GameState,
        planets: MutableMap<String, Planet>,
        now: Long,
        events: MutableList<EmpireEvent>,
        damagedSystems: MutableSet<String> = mutableSetOf()
    ): Triple<Long, Int, List<ActiveRaid>> {
        val balanceConfig = ctx.balance()
        val rules = RaidResolver.Rules.from(balanceConfig)
        // Щит новичка: пока он действует, автоматические налёты не планируются и
        // не запускаются. Уже обнаруженный налёт снимается вместе со щитом, а
        // якорь расписания (`lastPirateRaidAt`) двигается вместе с временем —
        // поэтому после истечения/снятия щита нет ни «залипания» расписания,
        // ни пачки налётов задним числом за время защиты.
        val scannerLevel = RaidIntel.empireScannerLevel(state.planets, state.player.id)
        val allyBonus = rules.allyBonusPerMember * state.allyCount()
        if (rookieShieldActive(state, now, balanceConfig)) {
            // Обнаруженные налёты щит снимает, новые не планируются. Исключение —
            // налёт из DEV-меню ([ActiveRaid.shieldBypass]): отладочный вызов
            // должен доходить до прибытия даже на защищённом новом мире.
            val kept = mutableListOf<ActiveRaid>()
            state.activeRaids.forEach { raid ->
                // [V69a] Налёты ИИ-альянсов обрабатываются строго в AiWorldOps.
                if (raid.attackerKind == RaidAttackerKind.AI_ALLIANCE) {
                    kept += raid
                    return@forEach
                }
                if (!raid.shieldBypass) return@forEach
                val colony = planets[raid.targetPlanetId]
                when {
                    raid.arrivesAt > now -> kept += raid
                    colony != null && colony.ownerId == state.player.id -> {
                        val outcome = RaidResolver.resolveArrival(colony, raid.raidPower, rules, allyBonus, state.techTree)
                        planets[colony.id] = outcome.colony
                        events += raidEvent(raid.arrivesAt, outcome, ctx.eventId)
                    }
                }
            }
            return Triple(now, 0, kept)
        }
        val pending = mutableListOf<ActiveRaid>()

        // 1. Видимые налёты, чей срок прибытия наступил: защита считается
        //    по текущему состоянию колонии, поэтому игрок успевает среагировать.
        state.activeRaids.forEach { raid ->
            // [V69a] Налёты ИИ-альянсов пропускаются здесь и разрешаются в AiWorldOps.
            if (raid.attackerKind == RaidAttackerKind.AI_ALLIANCE) {
                pending += raid
                return@forEach
            }
            val colony = planets[raid.targetPlanetId]
            when {
                // Щит после налёта блокирует повторные налёты до его конца.
                raid.arrivesAt > now -> pending += raid
                colony != null && RaidShield.isActive(colony, now) -> Unit
                colony != null && colony.ownerId == state.player.id -> {
                    val outcome = RaidResolver.resolveArrival(colony, raid.raidPower, rules, allyBonus, state.techTree)
                    planets[colony.id] = RaidShield.afterRaid(
                        outcome.colony,
                        raid.arrivesAt,
                        balanceConfig.homeDefense
                    )
                    if (!outcome.repelled) damagedSystems += colony.systemId
                    events += raidEvent(raid.arrivesAt, outcome, ctx.eventId)
                }
            }
        }

        // 2. Новые налёты — не чаще раза в 12 часов и не больше лимита.
        var raids = state.pirateRaidCount.coerceAtLeast(0)
        // Якорь расписания — последний проверенный интервал. У нового мира (0)
        // это текущее время: первый налёт не приходит «задним числом» за прошлые
        // сутки. У старых сейвов окно догона ограничено catchUpWindowMs.
        var last = when {
            state.lastPirateRaidAt > 0L -> maxOf(state.lastPirateRaidAt, now - rules.catchUpWindowMs)
            else -> now
        }
        if (raids < rules.maxPerOfflineSession) {
            val homeSystemId = state.homeSystemIdOf(state.player.id)
            val pendingTargets = pending.mapTo(HashSet()) { it.targetPlanetId }
            val colonies = RaidResolver.eligibleAutoRaidTargets(
                planets.values
                    .filter { it.ownerId == state.player.id && (homeSystemId == null || it.systemId != homeSystemId) }
                    .filter { !RaidShield.isActive(it, now) && it.id !in pendingTargets }
            ).sortedBy { it.id }
            var interval = RaidResolver.nextInterval(last, now, rules)
            while (interval != null && raids < rules.maxPerOfflineSession) {
                val eligible = colonies.filter { it.id !in pendingTargets }
                val roll = Random(interval / rules.intervalMs * 97L + eligible.size)
                if (eligible.isNotEmpty() && roll.nextDouble() <= rules.chance) {
                    val colony = RaidResolver.pickTarget(eligible, roll.nextLong())
                    if (colony != null) {
                        val planned = RaidResolver.plan(
                            colony = colony,
                            now = interval,
                            seed = RaidResolver.seedFor(interval, colony.id),
                            rules = rules
                        )
                        if (planned.arrivesAt <= now) {
                            val outcome = RaidResolver.resolveArrival(
                                colony = planets[colony.id] ?: colony,
                                raidPower = planned.raidPower,
                                rules = rules,
                                allyBonus = allyBonus,
                                techTree = state.techTree
                            )
                            val shielded = RaidShield.afterRaid(
                                outcome.colony,
                                planned.arrivesAt,
                                balanceConfig.homeDefense
                            )
                            planets[colony.id] = shielded
                            if (!outcome.repelled) damagedSystems += colony.systemId
                            events += raidEvent(planned.arrivesAt, outcome, ctx.eventId)
                        } else {
                            pending += planned
                            pendingTargets += colony.id
                            events += warningEvent(now, planned, colony.name, scannerLevel, ctx.eventId)
                        }
                        raids++
                    }
                }
                last = interval
                interval = RaidResolver.nextInterval(last, now, rules)
            }
        }
        // Возвращаем именно якорь последнего проверенного интервала: если писать
        // `now` каждый тик, следующее окно сдвигалось бы вместе с часами и
        // расписание налётов «залипало» навсегда.
        return Triple(last, raids, pending)
    }
}
