package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.contracts.ContractResource
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.economy.DailyContracts
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.CosmeticCatalog
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RaidResolver
import com.voidalliances.core.raid.RookieShield
import kotlin.random.Random

/** Сколько единиц указанного ресурса лежит на складе. */
internal fun Resources.amountOf(resource: ContractResource): Double = when (resource) {
    ContractResource.METAL -> metal
    ContractResource.GAS -> gas
    ContractResource.CRYSTALS -> crystals
}

/** Версия [Resources] с заменённым объёмом одного ресурса. */
internal fun Resources.withAmountOf(resource: ContractResource, value: Double): Resources = when (resource) {
    ContractResource.METAL -> copy(metal = value)
    ContractResource.GAS -> copy(gas = value)
    ContractResource.CRYSTALS -> copy(crystals = value)
}

/** Компактная запись в журнал империи о событии контракта. */
internal fun GameState.withContractEvent(
    kind: EmpireEventKind,
    now: Long,
    title: String,
    detail: String,
    planetId: String?,
    eventId: () -> String,
): GameState = copy(
    empireEvents = (empireEvents + EmpireEvent(
        id = eventId(),
        timestamp = now,
        kind = kind,
        title = title,
        detail = detail,
        planetId = planetId,
    )).takeLast(80)
)

/** Учитывает прогресс по ежедневным контрактам текущих суток. */
internal fun GameState.recordDailyProgress(
    kind: DailyTaskKind,
    delta: Int = 1,
    now: Long = serverTimestamp,
    config: BalanceConfig = balanceConfig,
): GameState {
    val ensured = DailyContracts.ensureCurrentDay(this, now, config)
    val updated = DailyContracts.recordProgress(ensured, kind, delta)
    return if (updated === dailyContractBoard) this else copy(dailyContractBoard = updated)
}

/** Фабрика события: охрана/награда/косметика по типу, кольцу сложности и прогрессу игрока. */
internal fun buildAnomaly(
    type: AnomalyType,
    systemId: String,
    now: Long,
    spot: com.voidalliances.core.economy.EventSpot,
    balanceConfig: BalanceConfig,
    idPrefix: String,
    entityId: (String) -> String,
    referenceHourly: Resources = Resources(
        metal = balanceConfig.rewardScaling.hq1FloorMetal,
        gas = balanceConfig.rewardScaling.hq1FloorGas,
        crystals = balanceConfig.rewardScaling.hq1FloorCrystals,
    ),
    system: StarSystem? = null,
    playerBaselinePower: Double = com.voidalliances.core.balance.WorldDifficulty.typicalPlayerFleetPower(1),
    seed: Long = now xor (systemId.hashCode().toLong() * 0x9E37_79B9L),
): SpaceAnomaly {
    val scaling = balanceConfig.rewardScaling
    val profile = com.voidalliances.core.balance.WorldDifficulty.anomalyGuardProfile(
        type = type,
        system = system,
        playerBaselinePower = playerBaselinePower,
        seed = seed,
        rules = balanceConfig.worldDifficulty
    )
    val ringRewardMult = when (profile.ring) {
        com.voidalliances.core.balance.DifficultyRing.RING_1 -> 0.70
        com.voidalliances.core.balance.DifficultyRing.RING_2 -> 1.20
        com.voidalliances.core.balance.DifficultyRing.RING_3 -> 1.80
    }
    // В Кольце 1 охрана мягко ограничена потолком `ring1AbsolutePowerCap` (уровень MK1),
    // поэтому награда Кольца 1 не раздувается от поздней экономики MK2/MK3.
    val combatHourly = if (profile.ring == com.voidalliances.core.balance.DifficultyRing.RING_1) {
        Resources(
            metal = minOf(referenceHourly.metal, scaling.hq1FloorMetal * 2.0),
            gas = minOf(referenceHourly.gas, scaling.hq1FloorGas * 2.0),
            crystals = minOf(referenceHourly.crystals, scaling.hq1FloorCrystals * 2.0)
        )
    } else {
        referenceHourly
    }
    val (reward, cores) = when (type) {
        AnomalyType.PIRATE_AMBUSH -> Pair(
            com.voidalliances.core.economy.Economy.scaledAnomalyReward(
                hours = scaling.combatAnomalyHours * 1.15 * ringRewardMult,
                referenceHourly = combatHourly,
                config = balanceConfig
            ),
            15L
        )
        AnomalyType.DERELICT_CRUISER -> Pair(
            com.voidalliances.core.economy.Economy.scaledAnomalyReward(
                hours = scaling.combatAnomalyHours * 0.85 * ringRewardMult,
                referenceHourly = combatHourly,
                config = balanceConfig
            ),
            10L
        )
        AnomalyType.ASTEROID_CACHE -> Pair(
            com.voidalliances.core.economy.Economy.scaledAnomalyReward(
                hours = scaling.peacefulAnomalyHours,
                referenceHourly = referenceHourly,
                config = balanceConfig
            ),
            8L
        )
        AnomalyType.GAS_ANOMALY -> Pair(
            com.voidalliances.core.economy.EventSpawnRules.gasAnomalyReward(referenceHourly, balanceConfig),
            6L
        )
    }
    return SpaceAnomaly(
        id = entityId(idPrefix),
        systemId = systemId,
        type = type,
        expiresAt = now + balanceConfig.events.ttlMs,
        guardFleet = profile.guardFleet,
        guardFaction = Faction.XYLAR,
        rewardResources = reward,
        guaranteedVoidCores = cores,
        cosmeticDropChance = if (type == AnomalyType.DERELICT_CRUISER) 0.35 else 0.0,
        cosmeticDropPool = if (type == AnomalyType.DERELICT_CRUISER) {
            listOf("skin_concordat_pearl", "trail_void_ribbon")
        } else {
            emptyList()
        },
        riskLevel = profile.riskLevel,
        orbit = spot.orbit,
        angleRad = spot.angleRad,
        orbitRadius = spot.orbitRadius,
        guardDefenseMultiplier = profile.defenseMultiplier
    )
}

/** [V68] Период детерминированного респавна рейдовых аномалий в системах пульсаров (6 часов). */
internal const val PULSAR_RESPAWN_WINDOW_MS: Long = 6L * 3_600_000L

/** Время жизни рейдовой аномалии пульсара (12 часов). */
internal const val PULSAR_ANOMALY_TTL_MS: Long = 12L * 3_600_000L

/**
 * [V68/V71a] Единая детерминированная фабрика рейдовых аномалий пульсаров:
 * награда масштабируется от часовой выработки империи (~2.0 ч с безопасным полом HQ 1).
 */
internal fun buildPulsarRaidAnomaly(
    system: StarSystem,
    planets: List<Planet>,
    existingAnomalies: List<SpaceAnomaly>,
    now: Long,
    seed: Long,
    id: String,
    balanceConfig: BalanceConfig = BalanceConfig.default(),
    referenceHourly: Resources = Resources(
        metal = balanceConfig.rewardScaling.hq1FloorMetal,
        gas = balanceConfig.rewardScaling.hq1FloorGas,
        crystals = balanceConfig.rewardScaling.hq1FloorCrystals,
    ),
    playerBaselinePower: Double = com.voidalliances.core.balance.WorldDifficulty.typicalPlayerFleetPower(1),
): SpaceAnomaly {
    val spot = com.voidalliances.core.economy.EventSpawnRules.pickSpot(
        systemId = system.id,
        planets = planets,
        anomalies = existingAnomalies,
        now = now,
        seed = seed
    )
    val isCitadel = system.checkpoint == com.voidalliances.core.model.HyperCheckpoint.PIRATE_CITADEL
    val type = if (isCitadel) AnomalyType.PIRATE_AMBUSH else AnomalyType.DERELICT_CRUISER
    val pulsarHours = balanceConfig.rewardScaling.pulsarCitadelHours * if (isCitadel) 1.15 else 0.90
    val reward = com.voidalliances.core.economy.Economy.scaledAnomalyReward(
        hours = pulsarHours,
        referenceHourly = referenceHourly,
        config = balanceConfig,
        crystalWeight = 1.25
    )
    val profile = com.voidalliances.core.balance.WorldDifficulty.anomalyGuardProfile(
        type = type,
        system = system,
        playerBaselinePower = playerBaselinePower,
        seed = seed,
        rules = balanceConfig.worldDifficulty
    )
    return SpaceAnomaly(
        id = id,
        systemId = system.id,
        type = type,
        expiresAt = now + PULSAR_ANOMALY_TTL_MS,
        guardFleet = profile.guardFleet,
        guardFaction = Faction.XYLAR,
        rewardResources = reward,
        guaranteedVoidCores = if (isCitadel) 22L else 16L,
        cosmeticDropChance = 0.45,
        cosmeticDropPool = listOf("skin_concordat_pearl", "trail_void_ribbon"),
        riskLevel = 3,
        orbit = spot?.orbit ?: 3,
        angleRad = spot?.angleRad ?: 0.9,
        orbitRadius = spot?.orbitRadius ?: 0.0,
        guardDefenseMultiplier = profile.defenseMultiplier
    )
}

/**
 * Предупреждение о видимом налёте: окно на реакцию игрока.
 *
 * Детализация записи в журнале ступенчатая и идёт из [RaidIntel]: на низком
 * сканере фиксируется только факт угрозы, со среднего добавляется таймер,
 * с высокого — сила и состав эскадры.
 */
internal fun warningEvent(
    now: Long,
    raid: ActiveRaid,
    planetName: String? = null,
    scannerLevel: Int = 0,
    eventId: () -> String,
): EmpireEvent {
    val displayName = (planetName ?: raid.targetPlanetId).uppercase()
    val intel = RaidIntel.report(raid, scannerLevel, now, planetName)
    return EmpireEvent(
        id = eventId(),
        timestamp = now,
        kind = EmpireEventKind.PIRATE_RAID_WARNING,
        title = "НАЛЁТ: $displayName",
        detail = intel.warnDetail(),
        planetId = raid.targetPlanetId
    )
}

/** Событие журнала для налёта (ручного и автоматического). */
internal fun raidEvent(timestamp: Long, outcome: RaidResolver.Outcome, eventId: () -> String): EmpireEvent {
    val name = outcome.colony.name.uppercase()
    val detail = if (outcome.repelled) {
        "ЗАЩИТА ${outcome.defense.total} · ПИРАТЫ ${outcome.raidPower} · ПОБЕДА"
    } else {
        "ЗАЩИТА ${outcome.defense.total} · ПИРАТЫ ${outcome.raidPower} · " +
            "−${outcome.looted.metal.toInt()} MTL · −${outcome.looted.gas.toInt()} GAS · " +
            "−${outcome.looted.crystals.toInt()} CRY"
    }
    return EmpireEvent(
        id = eventId(),
        timestamp = timestamp,
        kind = EmpireEventKind.PIRATE_RAID,
        title = if (outcome.repelled) "НАЛЁТ ОТРАЖЁН: $name" else "НАЛЁТ ПИРАТОВ: $name",
        detail = detail,
        planetId = outcome.planetId
    )
}

/** Число союзников (без самого игрока) для союзного бонуса обороны. */
internal fun GameState.allyCount(): Int =
    ((playerAlliance()?.members?.size ?: 1) - 1).coerceAtLeast(0)

internal fun GameState.requireOwnedPlanet(planetId: String): Planet {
    val planet = planet(planetId)
        ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета $planetId не найдена")
    if (planet.ownerId != player.id) {
        throw GameException(GameErrorCode.NOT_OWNER, "Планета $planetId принадлежит другому игроку")
    }
    return planet
}

/**
 * Гарантирует HQ 1 уровня на планете, перешедшей игроку.
 *
 * Нельзя жёстко брать slotId = 0: у нейтральных/NPC-планет этот слот может быть
 * занят шахтой или другим зданием. Дубликат slotId ломает выбор слота и экран зданий.
 */
internal fun Planet.withPlayerHq(): Planet {
    // Сначала доводим сетку слотов до стандартной: у нейтральных и NPC-планет
    // её может не быть вовсе, и после захвата строить было негде.
    val base = ensureBuildingSlots()
    if (base.slots.any { it.type == BuildingType.HQ }) return base
    // Сначала занимаем уже существующий пустой слот (id не дублируются),
    // и только если сетка полностью занята — добавляем новый.
    val empty = base.slots.firstOrNull { it.type == null && !it.isOrbitalSlot }
    if (empty != null) {
        return base.copy(
            slots = base.slots.map {
                if (it.slotId == empty.slotId) it.copy(type = BuildingType.HQ, level = 1) else it
            }
        )
    }
    var slotId = 0
    while (base.slots.any { it.slotId == slotId } || base.slots.any { it.isOrbitalSlot }) slotId++
    return base.copy(slots = base.slots + BuildingSlot(slotId = slotId, type = BuildingType.HQ, level = 1))
}

/**
 * Передаёт планету новому владельцу: HQ и постройки сохраняются, но
 * не-штабные здания переходят в повреждённое состояние.
 *
 * Бесплатного HQ нет: если у планеты почему-то нет штаба, он создаётся
 * как при захвате (старая совместимость сейвов).
 */
internal fun Planet.withNewOwner(): Planet {
    val base = CaptureDamage.markDamaged(this).ensureBuildingSlots()
    // Газовый гигант захватывается как орбитальная платформа: ШТАБ не создаётся.
    if (base.biome == com.voidalliances.core.model.Biome.GAS_GIANT) return base
    return if (base.hqLevel > 0) base else base.withPlayerHq()
}

/**
 * Протекторат новичков: пока штаб игрока ниже [balanceConfig.capture.minimumHqLevel],
 * PvP-атаки недоступны (сам игрок тоже под защитой). Как только главный штаб
 * дорастает до порога, захват чужих планет открывается — именно этого ждёт
 * игрок, поднявший HQ. PvE (NPC и аномалии) под правило не попадает, иначе
 * новичок не смог бы фармить аномалии.
 */
internal fun GameState.ensureAttackAllowed(target: Planet, balanceConfig: BalanceConfig) {
    val ownerId = target.ownerId ?: return
    if (ownerId == player.id) {
        throw GameException(GameErrorCode.INVALID_REQUEST, "Нельзя атаковать собственную колонию")
    }
    // Если владельца нет среди известных игроков, это NPC — протекторат не действует.
    playerById(ownerId) ?: return
    val ownHq = planets.filter { it.ownerId == player.id }.maxOfOrNull { it.hqLevel } ?: 0
    if (ownHq >= balanceConfig.capture.minimumHqLevel) return
    throw GameException(
        GameErrorCode.PROTECTORATE_ACTIVE,
        "Захват чужих планет открывается с HQ ${balanceConfig.capture.minimumHqLevel}: ваш HQ $ownHq"
    )
}

/** Фракция владельца для боевых бонусов защитника; NPC считаются AEGIS. */
internal fun GameState.factionOf(ownerId: String?): Faction =
    playerById(ownerId)?.faction ?: Faction.AEGIS

/**
 * Дистанция и время полёта между планетой-источником и точкой назначения.
 * Если системы нет в сейве (старое сохранение), используется заглушка.
 */
internal fun GameState.travelSecondsBetween(
        balanceConfig: BalanceConfig,
    originPlanetId: String,
    targetSystemId: String?,
    targetOrbit: Int,
    ships: Map<ShipType, Int>,
    accelerated: Boolean = false
): Long {
    val origin = planet(originPlanetId) ?: return 0L
    val fromSystem: StarSystem? = system(origin.systemId)
    val toSystem: StarSystem? = targetSystemId?.let { system(it) }
    val distance = if (fromSystem != null && toSystem != null) {
        val originCoords = planetLocalCoords(origin)
        val targetCoords = OrbitalMotion.radius(targetOrbit).toDouble() to 0.0
        Economy.distanceUnits(fromSystem, originCoords, toSystem, targetCoords)
    } else {
        Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
    }
    val seconds = if (accelerated) {
        Economy.anomalyTravelSeconds(distance, ships, player.faction, balanceConfig, techTree)
    } else {
        Economy.travelSeconds(distance, ships, player.faction, balanceConfig, techTree)
    }
    // Возврат тоже идёт коротким коридором, если маяки есть в обеих системах.
    val beaconFactor = WarpBeaconOps.travelTimeFactor(
        state = this,
        fromSystemId = fromSystem?.id,
        toSystemId = toSystem?.id,
        rules = balanceConfig.warpBeacons
    )
    val relayFactor = com.voidalliances.core.model.GalaxyGraph.warpRelayTimeFactor(
        state = this,
        fromSystemId = fromSystem?.id,
        toSystemId = toSystem?.id,
        playerId = player.id
    )
    val factor = minOf(beaconFactor, relayFactor)
    return if (factor < 1.0) {
        (seconds * factor).toLong().coerceAtLeast(balanceConfig.missions.minTravelSeconds.coerceAtLeast(1L))
    } else {
        seconds
    }
}

/**
 * Детерминированный seed боя: одинаковые миссия и время прибытия дают
 * одинаковый реплей, поэтому клиент может воспроизвести бой локально.
 */
internal fun battleSeed(mission: FleetMission): Long =
    mission.arrivalTime xor (mission.missionId.hashCode().toLong() * 0x9E3779B9L)

/**
 * Бросок на косметику. Использует отдельный Random, чтобы не сдвигать
 * последовательность боевого движка: реплей боя должен совпадать.
 */
internal fun rollCosmeticDrop(anomaly: SpaceAnomaly, seed: Long): String? {
    if (anomaly.cosmeticDropChance <= 0.0 || anomaly.cosmeticDropPool.isEmpty()) return null
    val rng = Random(seed xor anomaly.id.hashCode().toLong())
    if (rng.nextDouble() >= anomaly.cosmeticDropChance) return null
    val itemId = anomaly.cosmeticDropPool[rng.nextInt(anomaly.cosmeticDropPool.size)]
    // Защита от опечатки в сиде: неизвестный id не должен ломать инвентарь.
    return CosmeticCatalog.find(itemId)?.id
}

/**
 * Списывает voidCores за мгновенное завершение таймера, возвращая цену.
 * Единая точка, чтобы все ускорения стоили одинаково и не уходили в минус.
 */
internal fun GameState.chargeCores(
    balanceConfig: BalanceConfig,
    completesAt: Long,
    now: Long,
    kind: SpeedupKind = SpeedupKind.STANDARD,
    totalDurationMs: Long? = null,
): Long {
    val remainingMs = (completesAt - now).coerceAtLeast(0L)
    val coreCost = balanceConfig.speedup.costForMs(remainingMs, kind, totalDurationMs)
    if (coreCost > 0L && player.voidCores < coreCost) {
        throw GameException(
            GameErrorCode.INSUFFICIENT_CORES,
            "Недостаточно VC: требуется $coreCost"
        )
    }
    return coreCost
}

/** Старт нового заказа: сейчас или сразу после последнего в очереди. */
internal fun queueStart(now: Long, completesAtValues: List<Long>): Long =
    maxOf(now, completesAtValues.maxOrNull() ?: now)

/**
 * Списывает стоимость со склада самой планеты.
 *
 * Общего котла нет: каждая колония живёт на своём складе, поэтому стройка,
 * верфь, казарма и оборона оплачиваются только тем, что уже лежит на этой
 * планете. Перевозка ресурсов на другую колонию — отдельная логистика:
 * миссия TRANSPORT/DEPLOY с грузом и проверкой трюма кораблей
 * (см. `launchFleet`), плюс админ-начисление в DEV-меню.
 */
internal fun GameState.payPlanetCost(planetId: String, cost: Resources): GameState {
    if (cost.totalUnits <= Resources.EPSILON) return this
    val planet = planet(planetId)
        ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета $planetId не найдена")
    if (!planet.resources.covers(cost)) {
        throw GameException(
            GameErrorCode.INSUFFICIENT_RESOURCES,
            "Нужно ${cost.formatCompact()}, на планете ${planet.name} ${planet.resources.formatCompact()}"
        )
    }
    return replacePlanet(planet.copy(resources = planet.resources - cost))
}

/**
 * Планета, куда реально может сесть флот игрока.
 *
 * Приоритет: планета-источник (если она всё ещё своя), затем своя планета в
 * той же системе (по орбите), затем любая своя планета (по id). Выбор
 * детерминированный, чтобы один и тот же сейв давал одинаковый исход.
 */
internal fun GameState.ownedBerth(originPlanetId: String): Planet? {
    val origin = planet(originPlanetId)
    if (origin != null && origin.ownerId == player.id) return origin
    val sameSystem = planets
        .filter { it.ownerId == player.id && origin != null && it.systemId == origin.systemId }
        .sortedWith(compareBy({ it.orbit }, { it.id }))
    return sameSystem.firstOrNull()
        ?: planets.filter { it.ownerId == player.id }.minByOrNull { it.id }
}

/** [V65g] Часовая добыча империи для масштабирования фракционных контрактов. */
internal fun GameState.contractHourlyIncome(config: BalanceConfig = balanceConfig): Resources =
    DailyContracts.empireHourlyIncome(this, config)

/**
 * [V65g] Чистый текст записи Журнала о выполненном транспортном рейсе:
 * чёткий состав доставленного груза `MTL / GAS / CRY` и награда звёздами.
 */
internal fun transportCompletedDetail(cargo: Resources, tradeHubLevel: Int = 0): String {
    val cargoParts = buildList {
        if (cargo.metal > 0.5) add("${cargo.metal.toLong()} MTL")
        if (cargo.gas > 0.5) add("${cargo.gas.toLong()} GAS")
        if (cargo.crystals > 0.5) add("${cargo.crystals.toLong()} CRY")
    }
    val cargoText = if (cargoParts.isEmpty()) "ГРУЗ ПУСТОЙ" else cargoParts.joinToString(" · ")
    return "ДОСТАВЛЕНО: $cargoText · +${80L + 40L * tradeHubLevel} SC"
}

internal fun GameState.replacePlanet(planet: Planet): GameState =
    copy(planets = planets.map { if (it.id == planet.id) planet else it })

/** Схлопывает стопки одинаковых кораблей, игнорируя косметический скин. */
internal fun normalizeFleet(fleet: Map<ShipType, Int>): Map<ShipType, Int> =
    mergeShips(emptyMap(), fleet)

internal fun mergeShips(base: Map<ShipType, Int>, extra: Map<ShipType, Int>): Map<ShipType, Int> {
    val result = base.toMutableMap()
    extra.forEach { (ship, count) ->
        if (count > 0) result.merge(ship.blueprint, count, Int::plus)
    }
    return result
}

internal fun mergeTroops(base: Map<TroopType, Int>, extra: Map<TroopType, Int>): Map<TroopType, Int> {
    val result = base.toMutableMap()
    extra.forEach { (troop, count) ->
        if (count > 0) result.merge(troop, count, Int::plus)
    }
    return result
}

internal fun rookieShieldActive(state: GameState, now: Long, balanceConfig: BalanceConfig): Boolean {
    val maxHq = state.planets
        .filter { it.ownerId == state.player.id }
        .maxOfOrNull { it.hqLevel } ?: 0
    return RookieShield.isActive(
        playerCreatedAt = state.player.createdAt,
        now = now,
        hqLevel = maxHq,
        disabledManually = state.player.rookieShieldDisabledManually,
        rules = balanceConfig.rookie
    )
}
