package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RaidResolver
import kotlin.random.Random

/**
 * Отладочные/админ-команды и живой конфиг баланса (Шаг 2 рефакторинга:
 * 1-в-1 перенос из [LocalAuthoritativeServer], логика и сообщения не менялись).
 *
 * Мосты наружу — только через [ServerContext]: `mutate` (догон времени + publish
 * + persist), чтение `balance` и точечная `updateBalance`.
 */
internal class AdminQaHandler(private val ctx: ServerContext) {

    /** Добавить базовые ресурсы с капом. planetId=null — всем планетам игрока. */
    suspend fun adminAddResources(
        planetId: String?,
        metal: Double,
        gas: Double,
        crystals: Double,
        cap: Double
    ): GameState = ctx.mutate { current, _ ->
        current.copy(
            planets = current.planets.map { planet ->
                if (planetId != null && planet.id != planetId) planet
                else planet.copy(
                    resources = Resources(
                        metal = (planet.resources.metal + metal).coerceAtMost(cap),
                        gas = (planet.resources.gas + gas).coerceAtMost(cap),
                        crystals = (planet.resources.crystals + crystals).coerceAtMost(cap),
                        serverTimestamp = planet.resources.serverTimestamp
                    )
                )
            }
        )
    }

    /** Добавить редкую валюту игроку. */
    suspend fun adminAddRareCurrency(
        stellarCredits: Long,
        voidCores: Long
    ): GameState = ctx.mutate { current, _ ->
        current.copy(
            player = current.player.copy(
                stellarCredits = (current.player.stellarCredits + stellarCredits).coerceAtLeast(0L),
                voidCores = current.player.voidCores + voidCores
            )
        )
    }

    /**
     * Спавнит PvE-событие в выбранной системе (по умолчанию — в системе игрока).
     *
     * Тип `null` означает «случайное» из [AnomalyType.entries]: консоль
     * разработчика передаёт либо конкретный тип, либо этот вариант.
     * Событие сразу попадает в авторитарное состояние и в снимок клиента.
     */
    suspend fun adminSpawnAnomaly(
        systemId: String? = null,
        anomalyType: AnomalyType? = null
    ): GameState = ctx.mutate { current, now ->
        val targetSystemId = systemId
            ?: current.ownedPlanets().firstOrNull()?.systemId
            ?: current.systems.firstOrNull()?.id
            ?: throw GameException(GameErrorCode.NOT_FOUND, "В мире нет ни одной звёздной системы")
        // Лимит одномоментных событий в системе: шестое не создаём.
        if (!EventSpawnRules.canSpawn(
                targetSystemId,
                current.anomalies,
                now,
                ctx.balance().events.maxActivePerSystem
            )
        ) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "В системе уже ${ctx.balance().events.maxActivePerSystem} активных событий — лимит исчерпан"
            )
        }
        val type = anomalyType ?: AnomalyType.entries[Random.nextInt(AnomalyType.entries.size)]
        // Разброс по системе: точка не должна совпадать с другими событиями,
        // планетами и звездой. Если свободных точек нет — честная ошибка.
        val spot = EventSpawnRules.pickSpot(
            systemId = targetSystemId,
            planets = current.planets,
            anomalies = current.anomalies,
            now = now,
            seed = Random.nextLong(),
            minDistance = ctx.balance().events.minDistance
        ) ?: throw GameException(
            GameErrorCode.INVALID_REQUEST,
            "В системе нет свободной точки для нового события"
        )
        val balanceConfig = ctx.balance()
        val anomaly = buildAnomaly(
            type = type,
            systemId = targetSystemId,
            now = now,
            spot = spot,
            balanceConfig = balanceConfig,
            idPrefix = "anomaly_dev",
            entityId = ctx.entityId,
            referenceHourly = com.voidalliances.core.economy.Economy.referenceHourlyIncome(current, balanceConfig),
            system = current.system(targetSystemId),
            playerBaselinePower = com.voidalliances.core.balance.WorldDifficulty.typicalPlayerFleetPower(current),
            seed = now xor targetSystemId.hashCode().toLong(),
        )
        current.copy(anomalies = current.anomalies + anomaly)
    }

    /**
     * Применить JSON-пресет баланса на живом сервере (без перезапуска матча).
     *
     * `LiveUpdate` — 1-в-1 копия исходного тела: живой `@Volatile balanceConfig`
     * фасада присваивается прямо внутри `block` (через `ctx.updateBalance`),
     * а `GameState.balanceConfig` обновляется тем же значением.
     */
    suspend fun applyBalance(json: String): GameState = ctx.mutate { current, _ ->
        val parsed = BalanceConfig.parseOrNull(json)
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Некорректный JSON баланса")
        ctx.updateBalance(parsed)
        current.copy(balanceConfig = parsed)
    }

    /** Сбросить баланс к дефолтным значениям (1-в-1 копия исходного тела). */
    suspend fun resetBalance(): GameState = ctx.mutate { current, _ ->
        val defaults = BalanceConfig.default()
        ctx.updateBalance(defaults)
        current.copy(balanceConfig = defaults)
    }

    /** Текущий баланс как JSON (для экспорта из DEV-консоли). */
    fun exportBalance(): String = ctx.balance().toJson()

    /**
     * Изменить активные таймеры.
     * deltaMs может быть отрицательным; reset=true завершает активные таймеры.
     */
    suspend fun adminAdjustTimers(
        planetId: String?,
        deltaMs: Long,
        reset: Boolean
    ): GameState = ctx.mutate { current, now ->
        val planets = current.planets.map { planet ->
            if (planetId != null && planet.id != planetId) return@map planet
            planet.copy(
                slots = planet.slots.map { slot ->
                    if (slot.upgradeCompletesAt == null) slot
                    else slot.copy(
                        upgradeCompletesAt = if (reset) now else (slot.upgradeCompletesAt + deltaMs).coerceAtLeast(now)
                    )
                },
                shipBuildQueue = planet.shipBuildQueue.map { order ->
                    order.copy(completesAt = if (reset) now else (order.completesAt + deltaMs).coerceAtLeast(now))
                },
                troopBuildQueue = planet.troopBuildQueue.map { order ->
                    order.copy(completesAt = if (reset) now else (order.completesAt + deltaMs).coerceAtLeast(now))
                },
                orbitalDefenseBuildQueue = planet.orbitalDefenseBuildQueue.map { order ->
                    order.copy(completesAt = if (reset) now else (order.completesAt + deltaMs).coerceAtLeast(now))
                }
            )
        }
        val fleets = current.fleets.map { mission ->
            mission.copy(
                arrivalTime = if (reset) now.coerceAtMost(mission.arrivalTime) else (mission.arrivalTime + deltaMs).coerceAtLeast(now),
                departureTime = if (reset) mission.departureTime.coerceAtMost(now) else (mission.departureTime + deltaMs).coerceAtLeast(0L)
            )
        }
        val anomalies = current.anomalies.map { anomaly ->
            anomaly.copy(
                expiresAt = if (reset) anomaly.expiresAt else (anomaly.expiresAt + deltaMs).coerceAtLeast(now)
            )
        }
        val activeRaids = current.activeRaids.map { raid ->
            raid.copy(
                arrivesAt = if (reset) now else (raid.arrivesAt + deltaMs).coerceAtLeast(now)
            )
        }
        current.copy(planets = planets, fleets = fleets, anomalies = anomalies, activeRaids = activeRaids)
    }

    /**
     * [V63g] QA-пресет «Мидгейм» (только DEV MENU): выставляет ШТАБ домашней планеты
     * не ниже ур. 4 (открывает чип `ВАРП-МАЯК · ПОСТРОИТЬ`) и добавляет 3 подряд
     * завершённых записи верфи `SHIP_BUILT` в журнал для проверки группировки `N ШТ.`.
     */
    suspend fun adminApplyQaMidgamePreset(
        planetId: String? = null
    ): GameState = ctx.mutate { current, now ->
        val homeSystemId = current.homeSystemIdOf(current.player.id)
        val homePlanet = planetId?.let { id ->
            current.planet(id)?.takeIf { it.ownerId == current.player.id }
        } ?: current.planets.firstOrNull {
            it.ownerId == current.player.id && (homeSystemId == null || it.systemId == homeSystemId)
        } ?: current.planets.firstOrNull { it.ownerId == current.player.id }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Домашняя планета игрока не найдена")

        val hqSlotIdx = homePlanet.slots.indexOfFirst { it.type == BuildingType.HQ }
        val updatedSlots = if (hqSlotIdx >= 0) {
            homePlanet.slots.mapIndexed { idx, slot ->
                if (idx == hqSlotIdx) {
                    slot.copy(
                        level = maxOf(slot.level, 4),
                        upgradeCompletesAt = null,
                        integrity = 100
                    )
                } else {
                    slot
                }
            }
        } else {
            homePlanet.slots.mapIndexed { idx, slot ->
                if (idx == 0) {
                    slot.copy(
                        type = BuildingType.HQ,
                        level = 4,
                        upgradeCompletesAt = null,
                        integrity = 100
                    )
                } else {
                    slot
                }
            }
        }
        val updatedHome = homePlanet.copy(slots = updatedSlots)
        val qaShipTitle = "ВЕРФЬ: ${ShipClass.INTERCEPTOR.displayName}"
        val qaShipEvents = listOf(2, 3, 1).mapIndexed { index, qty ->
            EmpireEvent(
                id = ctx.eventId(),
                timestamp = now - (2 - index) * 1_000L,
                kind = EmpireEventKind.SHIP_BUILT,
                title = qaShipTitle,
                detail = "$qty ШТ.",
                planetId = updatedHome.id
            )
        }
        current
            .replacePlanet(updatedHome)
            .copy(
                empireEvents = (current.empireEvents + qaShipEvents).takeLast(80)
            )
    }

    /**
     * Запланировать пиратский налёт на выбранную планету (только dev/admin).
     * При [arrivalDelayMs] > 0 создаёт видимый [ActiveRaid] с предупреждением и обратным
     * отсчётом до прибытия; при `0` рассчитывает прибытие мгновенно.
     */
    suspend fun adminTriggerRaid(
        planetId: String? = null,
        arrivalDelayMs: Long = 30_000L
    ): GameState = ctx.mutate { current, now ->
        val homeSystemId = current.homeSystemIdOf(current.player.id)
        val colony = if (planetId != null) {
            current.planet(planetId)?.takeIf { it.ownerId == current.player.id }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета не найдена или не принадлежит игроку")
        } else {
            current.planets
                .filter { it.ownerId == current.player.id && (homeSystemId == null || it.systemId != homeSystemId) }
                .maxByOrNull { it.resources.totalUnits }
                ?: current.planets.firstOrNull { it.ownerId == current.player.id }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Нет колонии игрока для налёта")
        }
        val rules = RaidResolver.Rules.from(ctx.balance())
        val allyBonus = rules.allyBonusPerMember * current.allyCount()
        val delayMs = arrivalDelayMs.coerceIn(0L, 24L * 3_600_000L)
        val seed = RaidResolver.seedFor(now, colony.id) xor (current.activeRaids.size.toLong() * 31L)
        val power = RaidResolver.raidPowerFor(colony, seed)
        if (delayMs == 0L) {
            val outcome = RaidResolver.resolveArrival(colony, power, rules, allyBonus)
            current.replacePlanet(outcome.colony).copy(
                empireEvents = (current.empireEvents + raidEvent(now, outcome, ctx.eventId)).takeLast(80)
            )
        } else {
            val raid = ActiveRaid(
                id = "raid_dev_${colony.id}_${now}_${current.activeRaids.size}",
                targetPlanetId = colony.id,
                targetSystemId = colony.systemId,
                arrivesAt = now + delayMs,
                raidPower = power,
                // DEV-налёт не гаснет от щита новичка: это отладочный вызов.
                shieldBypass = true
            )
            current.copy(
                activeRaids = current.activeRaids + raid,
                empireEvents = (
                    current.empireEvents +
                        warningEvent(
                            now = now,
                            raid = raid,
                            planetName = colony.name,
                            scannerLevel = RaidIntel.empireScannerLevel(current.planets, current.player.id),
                            eventId = ctx.eventId,
                        )
                    ).takeLast(80)
            )
        }
    }
}