package com.voidalliances.core.server

import com.voidalliances.core.balance.SpeedupKind
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.FlagshipOps
import com.voidalliances.core.fleet.FlagshipTemplateOps
import com.voidalliances.core.fleet.FlagshipVeterancy
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.FlagshipCondition
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipLoad
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUids
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.FleetPreset
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.LaunchFleetsRequest
import com.voidalliances.core.net.RaidAnomalyRequest

/**
 * Управление флотами, миссиями, ангарами, шаблонами и апгрейдом/ремонтом
 * флагманов (Шаг 4 рефакторинга: 1-в-1 перенос из [LocalAuthoritativeServer],
 * логика, строки ошибок/журнала и порядок мутаций не менялись).
 *
 * Мосты наружу — только через [ServerContext]: `mutate`, `advance`, `clock`,
 * `balance` и `missionId`.
 */
internal class FleetAndMissionHandler(private val ctx: ServerContext) {

    suspend fun launchFleet(request: LaunchFleetRequest): GameState =
        ctx.mutate { current, now ->
            launchFleetLocked(current, now, request)
                .recordDailyProgress(DailyTaskKind.DISPATCH_FLEET, 1, now, ctx.balance())
        }

    /**
     * Досрочно завершить процедуру на орбите.
     *
     * Плашка миссии больше не «схлопывает» флот: она лишь сокращает орбитальный
     * таймер. Исход считается тем же кодом, что и по расписанию, а выжившие
     * уходят в обратный рейс (RETURNING) и летят домой своим таймером.
     */
    suspend fun collectMission(missionId: String): GameState {
        var preMissionStatus: MissionStatus? = null
        return ctx.mutate(
            onPreAdvance = { pre -> preMissionStatus = pre.mission(missionId)?.status }
        ) { current, now ->
            val mission = current.mission(missionId)
            if (mission == null) {
                if (preMissionStatus == MissionStatus.ARRIVED) {
                    return@mutate current
                }
                throw GameException(GameErrorCode.NOT_FOUND, "Миссия $missionId не найдена")
            }
            if (mission.status == MissionStatus.RETURNING && preMissionStatus == MissionStatus.ARRIVED) {
                // Орбитальный таймер уже истёк: сбор строго бесплатный.
                return@mutate current
            }
            // [V24-19] ФОРСАЖ больше не «схлопывает» миссию и не телепортирует
            // флот домой: он сокращает только текущую фазу, а исход считает тот
            // же `advance`, что и обычный таймер. Поэтому:
            //  - TRANSIT   -> прилёт и орбитальная процедура на цели;
            //  - ARRIVED   -> результат/трофеи процедуры и честный RETURNING;
            //  - RETURNING -> завершение обратного рейса на базу.
            val phaseEndsAt: Long = when (mission.status) {
                MissionStatus.IN_TRANSIT -> mission.arrivalTime
                MissionStatus.ARRIVED -> mission.orbitEndsAt
                MissionStatus.RETURNING -> mission.arrivalTime
                else -> throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Миссия $missionId уже завершена"
                )
            }
            val remainingMs = (phaseEndsAt - now).coerceAtLeast(0L)
            val coreCost = if (remainingMs > 0L) {
                current.chargeCores(
                    completesAt = phaseEndsAt,
                    now = now,
                    kind = SpeedupKind.MISSION,
                    balanceConfig = ctx.balance()
                )
            } else {
                0L
            }
            val forced = current.copy(
                player = current.player.copy(voidCores = current.player.voidCores - coreCost),
                fleets = current.fleets.map { m ->
                    if (m.missionId != missionId) return@map m
                    when (m.status) {
                        // Полёт к цели: флот сразу прибывает и начинает процедуру.
                        MissionStatus.IN_TRANSIT -> m.copy(arrivalTime = now)
                        // Орбита задания: сжимаем процедуру до минимума, но строго
                        // больше её начала — иначе `advance` восстановит полную
                        // длительность, и флот останется на орбите.
                        MissionStatus.ARRIVED -> {
                            val started = if (m.orbitStartedAt > 0L) m.orbitStartedAt else m.arrivalTime
                            m.copy(orbitEndsAt = (started + 1L).coerceAtMost(m.orbitEndsAt))
                        }
                        // Обратный рейс: флот долетает до базы своим кодом `advance`.
                        MissionStatus.RETURNING -> m.copy(arrivalTime = now)
                        else -> m
                    }
                }
            )
            // +1 мс игрового времени: advance должен увидеть, что процедура закончилась.
            ctx.advance(forced, ctx.clock(), 1L)
        }
    }

    /**
     * Безопасно отменить активную миссию или переброску.
     *
     * Миссия удаляется из списка, а её флот, десант и груз возвращаются на
     * планету-источник. Для уже возвращающегося флота возврат завершается
     * немедленно, чтобы не оставлять «зависших» задач после перезапуска.
     */
    suspend fun cancelMission(missionId: String): GameState = ctx.mutate { current, now ->
        val mission = current.mission(missionId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Миссия $missionId не найдена")
        // Планета-источник могла быть потеряна, пока флот летел: корабли, десант и
        // груз возвращаются на ближайшую свою планету, а не пропадают.
        val origin = current.ownedBerth(mission.originPlanetId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета-источник не найдена")
        // [V71a] При отмене межзвёздного вылета до входа в варп-прыжок возвращаем 50% GAS.
        val fuelRefund = if (mission.status == MissionStatus.IN_TRANSIT && mission.fuelGasSpent > 0.0) {
            Economy.cancelFuelRefund(
                fuelGasSpent = mission.fuelGasSpent,
                departureTime = mission.departureTime,
                arrivalTime = mission.arrivalTime,
                now = now,
                balanceConfig = ctx.balance()
            )
        } else {
            0.0
        }
        val restored = origin.copy(
            stationedFleet = mergeShips(origin.stationedFleet, mission.ships),
            garrison = mergeTroops(origin.garrison, mission.troops),
            resources = origin.resources + mission.cargo + Resources(gas = fuelRefund)
        )
        val shipSummary = mission.ships.entries.joinToString(" · ") { "${it.key.hull.displayName} ${it.value}" }
        val detail = if (fuelRefund > 0.5) {
            "$shipSummary · +${fuelRefund.toLong()} GAS возврат топлива"
        } else {
            shipSummary
        }
        current.replacePlanet(restored).copy(
            fleets = current.fleets.filterNot { it.missionId == missionId },
            empireEvents = (current.empireEvents + EmpireEvent(
                id = ctx.eventId(),
                timestamp = current.serverTimestamp,
                kind = EmpireEventKind.MISSION_CANCELLED,
                title = "ФЛОТ ОТОЗВАН: ${mission.targetName ?: mission.targetId}",
                detail = detail,
                planetId = origin.id
            )).takeLast(80)
        )
    }

    suspend fun abortMission(missionId: String): GameState = cancelMission(missionId)

    /**
     * Переименование флагмана: имя живёт в профиле, поэтому не теряется при
     * перелётах и выгрузке ангара. Пустое имя отклоняется — для сброса к
     * дефолту UI присылает «ФЛАГМАН».
     */
    suspend fun renameFlagship(name: String): GameState = ctx.mutate { current, _ ->
        val clean = name.trim().replace("\n", " ").take(24)
        if (clean.length < 2) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Имя флагмана должно быть не короче 2 символов")
        }
        current.copy(player = current.player.copy(flagshipName = clean))
    }

    /**
     * Переименование конкретного флагмана по его `flagshipId`
     * (`planetId:ShipType.id`, см. [FlagshipNames.key]).
     *
     * Сервер проверяет, что планета из ключа принадлежит игроку, и хранит имя
     * только для этого носителя: остальные флагманы империи сохраняют
     * собственные имена (или общее имя профиля как дефолт).
     */
    suspend fun renameFlagship(flagshipId: String, name: String): GameState = ctx.mutate { current, _ ->
        val clean = FlagshipNames.normalize(name)
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Имя флагмана должно быть не короче 2 символов")
        val planetId = FlagshipNames.planetIdOf(flagshipId)
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Некорректный идентификатор флагмана")
        if (current.planet(planetId)?.ownerId != current.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "Планета остановки флагмана не принадлежит игроку")
        }
        current.copy(
            player = current.player.copy(
                flagshipNames = current.player.flagshipNames + (flagshipId to clean),
                flagshipName = current.player.flagshipName.ifBlank { clean },
            ),
        )
    }

    /**
     * [V71b] Включение/отключение режима «Избегать боя» для конкретного флагмана.
     */
    suspend fun setFlagshipAvoidCombat(flagshipId: String, avoidCombat: Boolean): GameState = ctx.mutate { current, _ ->
        val planetId = FlagshipNames.planetIdOf(flagshipId)
            ?: throw GameException(GameErrorCode.INVALID_REQUEST, "Некорректный идентификатор флагмана")
        val planet = current.planet(planetId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета остановки флагмана не найдена")
        if (planet.ownerId != current.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "Планета остановки флагмана не принадлежит игроку")
        }
        val carrier = planet.stationedFleet.keys.firstOrNull {
            it.hull == ShipClass.CARRIER && FlagshipNames.key(planetId, it) == flagshipId
        }
        val existing = current.player.flagshipConditions[flagshipId]
            ?: FlagshipCondition(
                flagshipId = flagshipId,
                flagshipUid = carrier?.let { FlagshipUids.uid(current.player.id, planetId, it) }.orEmpty(),
                tier = carrier?.tier ?: ShipTier.MK1
            )
        current.copy(
            player = FlagshipConditions.with(
                current.player,
                existing.copy(avoidCombat = avoidCombat)
            )
        )
    }

    /** Сохранить шаблон предзагрузки флагмана из текущего состава. */
    suspend fun saveFlagshipTemplate(
        name: String,
        troops: Map<TroopType, Int>,
        escorts: Map<ShipType, Int>,
    ): GameState = ctx.mutate { current, now ->
        FlagshipTemplateOps.save(current, name, troops, escorts, now)
    }

    /** Переименовать сохранённый шаблон предзагрузки. */
    suspend fun renameFlagshipTemplate(templateId: String, name: String): GameState =
        ctx.mutate { current, now -> FlagshipTemplateOps.rename(current, templateId, name, now) }

    /** Удалить шаблон предзагрузки. */
    suspend fun deleteFlagshipTemplate(templateId: String): GameState =
        ctx.mutate { current, _ -> FlagshipTemplateOps.delete(current, templateId) }

    /** Применить шаблон к флагману на орбите колонии за один тап. */
    suspend fun applyFlagshipTemplate(
        templateId: String,
        planetId: String,
        flagship: ShipType,
    ): GameState = ctx.mutate { current, now ->
        FlagshipTemplateOps.apply(current, templateId, planetId, flagship, now)
    }

    /**
     * Рейд на PvE-аномалию — это та же миссия ATTACK, только целью служит
     * `targetAnomalyId`. Отдельного движка/типа миссии нет: правило одно для
     * PvP-атак и PvE, поэтому награда и потери считаются одинаково.
     */
    suspend fun raidAnomaly(request: RaidAnomalyRequest): GameState =
        ctx.mutate { current, now ->
            launchFleetLocked(
                current,
                now,
                LaunchFleetRequest(
                    originPlanetId = request.originPlanetId,
                    targetPlanetId = request.anomalyId,
                    missionType = MissionType.ATTACK,
                    ships = request.ships,
                    troops = request.troops,
                    cargo = request.cargo
                )
            ).recordDailyProgress(DailyTaskKind.DISPATCH_FLEET, 1, now, ctx.balance())
        }

    /**
     * Погрузка малых боевых кораблей в ангар флагмана.
     *
     * Флагман остаётся на планете до вылета, а эскорты физически списываются
     * со `stationedFleet` — иначе их можно было бы отправить дважды.
     * Транспорт в ангар не грузится (см. [FlagshipHangar.validateLoad]).
     */
    suspend fun loadFlagship(
        planetId: String,
        flagship: ShipType,
        escorts: Map<ShipType, Int>
    ): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флагманом может быть только авианосец")
        }
        val ownFleet = normalizeFleet(planet.stationedFleet)
        if ((ownFleet[flagship.blueprint] ?: 0) <= 0) {
            throw GameException(GameErrorCode.FLEET_UNAVAILABLE, "На планете нет такого авианосца")
        }
        val cleanEscorts = normalizeFleet(escorts)
        val existing = current.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        }
        val merged = (existing?.escorts ?: emptyMap()).toMutableMap()
        cleanEscorts.forEach { (ship, count) ->
            merged[ship.blueprint] = (merged[ship.blueprint] ?: 0) + count
        }
        // Сначала тип корабля: транспорт и второй авианосец в ангар не идут.
        cleanEscorts.forEach { (ship, count) ->
            if (count <= 0) return@forEach
            if (!FlagshipHangar.isHangarCapable(ship)) {
                throw GameException(GameErrorCode.INVALID_REQUEST, "Этот корабль не грузится в ангар: ${ship.displayName}")
            }
        }
        // Затем проверяем вместимость ангара (до проверки наличия на планете),
        // чтобы переполнение давало понятное сообщение «Ангар переполнен».
        FlagshipHangar.validateLoad(flagship.tier, merged)?.let { reason ->
            throw GameException(GameErrorCode.CARGO_CAPACITY_EXCEEDED, reason)
        }
        // И только потом — что кораблей достаточно на планете.
        cleanEscorts.forEach { (ship, count) ->
            if (count <= 0) return@forEach
            val available = ownFleet[ship.blueprint] ?: 0
            if (available < count) {
                throw GameException(GameErrorCode.FLEET_UNAVAILABLE, "На планете только $available ${ship.displayName}")
            }
        }
        val updatedFleet = ownFleet.mapValues { (ship, total) -> total - (cleanEscorts[ship] ?: 0) }
            .filterValues { it > 0 }
        val load = FlagshipLoad(
            planetId = planetId,
            flagship = flagship.blueprint,
            escorts = merged.filterValues { it > 0 },
            troops = existing?.troops.orEmpty(),
            updatedAt = now
        )
        current.copy(
            planets = current.planets.map {
                if (it.id == planetId) it.copy(stationedFleet = updatedFleet) else it
            },
            flagshipLoads = current.flagshipLoads.filterNot {
                it.planetId == planetId && it.flagship.id == flagship.id
            } + load
        )
    }

    /**
     * Шаг эскорта на один или несколько кораблей в любую сторону.
     *
     * Нужен кнопкам `− / + / МАКС` в окне `ФЛОТ`: [unloadFlagship] выгружает
     * весь ангар, а здесь переносится ровно `abs(delta)` кораблей одного типа.
     * Флагман в полёте не грузит эскорт — на планете просто нет носителя.
     */
    suspend fun transferFlagshipEscort(
        planetId: String,
        flagship: ShipType,
        ship: ShipType,
        delta: Int
    ): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флагманом может быть только авианосец")
        }
        if (!FlagshipHangar.isHangarCapable(ship)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Этот корабль не грузится в ангар: ${ship.displayName}")
        }
        if (delta == 0) return@mutate current
        val ownFleet = normalizeFleet(planet.stationedFleet)
        val load = current.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        }
        val escorts = (load?.escorts ?: emptyMap()).toMutableMap()
        val onboard = escorts[ship.blueprint] ?: 0
        val updatedFleet = ownFleet.toMutableMap()
        if (delta > 0) {
            if ((ownFleet[flagship.blueprint] ?: 0) <= 0) {
                val inFlight = current.fleets.any { mission ->
                    mission.ownerId == current.player.id &&
                        mission.ships.any { (type, count) -> count > 0 && type.blueprint == flagship.blueprint }
                }
                throw GameException(
                    if (inFlight) GameErrorCode.INVALID_REQUEST else GameErrorCode.FLEET_UNAVAILABLE,
                    if (inFlight) "Флагман в полёте: погрузка доступна только на планете остановки"
                    else "На планете нет такого авианосца"
                )
            }
            val slot = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
            val free = FlagshipHangar.freeSlots(flagship.tier, escorts)
            val available = ownFleet[ship.blueprint] ?: 0
            val fits = minOf(delta, available, free / slot)
            if (fits <= 0) {
                val reason = if (free / slot <= 0) {
                    "Ангар полон: занято ${FlagshipHangar.usedSlots(escorts)} из " +
                        "${FlagshipHangar.capacitySlots(flagship.tier)} слотов"
                } else {
                    "На орбите нет свободных кораблей: ${ship.displayName}"
                }
                throw GameException(GameErrorCode.CARGO_CAPACITY_EXCEEDED, reason)
            }
            escorts[ship.blueprint] = onboard + fits
            val left = available - fits
            if (left > 0) updatedFleet[ship.blueprint] = left else updatedFleet.remove(ship.blueprint)
        } else {
            val take = minOf(-delta, onboard)
            if (take <= 0) {
                throw GameException(GameErrorCode.NOT_FOUND, "В ангаре нет кораблей: ${ship.displayName}")
            }
            val left = onboard - take
            if (left > 0) escorts[ship.blueprint] = left else escorts.remove(ship.blueprint)
            updatedFleet[ship.blueprint] = (ownFleet[ship.blueprint] ?: 0) + take
        }
        val nextLoad = if (escorts.values.any { it > 0 }) {
            FlagshipLoad(
                planetId = planetId,
                flagship = flagship.blueprint,
                escorts = escorts.filterValues { it > 0 },
                troops = load?.troops.orEmpty(),
                updatedAt = now
            )
        } else {
            null
        }
        current.copy(
            planets = current.planets.map {
                if (it.id == planetId) {
                    it.copy(stationedFleet = updatedFleet.filterValues { count -> count > 0 })
                } else {
                    it
                }
            },
            flagshipLoads = current.flagshipLoads.filterNot {
                it.planetId == planetId && it.flagship.id == flagship.id
            } + listOfNotNull(nextLoad)
        )
    }

    /** Выгрузить ангар флагмана обратно на планету. */
    suspend fun unloadFlagship(planetId: String, flagship: ShipType): GameState = ctx.mutate { current, _ ->
        current.requireOwnedPlanet(planetId)
        val load = current.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        } ?: throw GameException(GameErrorCode.NOT_FOUND, "Ангар флагмана пуст")
        current.copy(
            planets = current.planets.map {
                if (it.id == planetId) it.copy(stationedFleet = mergeShips(it.stationedFleet, load.escorts)) else it
            },
            flagshipLoads = current.flagshipLoads - load
        )
    }

    /**
     * Апгрейд существующего флагмана на следующий тир (MK2 / MK3).
     *
     * Второй флагман не создаётся: корабль на орбите планеты остановки меняет
     * тир, поэтому лимит флагманов не затрагивается. Цена — разница стоимости
     * тиров по каталогу и списывается строго со склада этой планеты. Эскорт из
     * ангара переезжает в новый (более вместимый) ангар, а не влезшие корабли
     * возвращаются на планету — ничего не теряется.
     */
    suspend fun upgradeFlagship(planetId: String, flagship: ShipType): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Апгрейдится только флагман-авианосец")
        }
        // [V62e-4c] Сломанный/ремонтируемый флагман не апгрейдится: иначе
        // эксплойт позволял мгновенно «починить» его сменой тира.
        val upgradeCondition = FlagshipConditions.of(current.player, planetId, flagship)
        if (!upgradeCondition.isCombatReady(now)) {
            throw GameException(
                GameErrorCode.FLAGSHIP_DAMAGED,
                "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА: флагман на планете ${planet.name} ремонтируется"
            )
        }
        val oldType = flagship.blueprint
        val ownFleet = normalizeFleet(planet.stationedFleet)
        if ((ownFleet[oldType] ?: 0) <= 0) {
            val inFlight = current.fleets.any { mission ->
                mission.ownerId == current.player.id &&
                    mission.ships.any { (ship, count) -> count > 0 && ship.blueprint == oldType }
            }
            throw GameException(
                if (inFlight) GameErrorCode.INVALID_REQUEST else GameErrorCode.FLEET_UNAVAILABLE,
                if (inFlight) "Флагман в полёте: апгрейд доступен только на планете остановки"
                else "На планете ${planet.name} нет флагмана ${oldType.displayName}"
            )
        }
        val nextTier = FlagshipUpgrade.nextTier(flagship.tier)
            ?: throw GameException(
                GameErrorCode.MAX_LEVEL_REACHED,
                "Флагман уже максимального тира ${flagship.tier.name}"
            )
        val newType = oldType.copy(tier = nextTier)
        val cost = FlagshipUpgrade.cost(oldType, nextTier)
        if (!planet.resources.covers(cost)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Не хватает ресурсов на складе планеты ${planet.name}: нужно ${cost.formatCompact()}, есть ${planet.resources.formatCompact()}"
            )
        }

        // Эскорт из старого ангара переносим в новый: тир растёт, поэтому
        // обычно всё помещается, но лишнее детерминированно возвращается на планету.
        val load = current.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        }
        val rules = ctx.balance().flagship
        val capacity = rules.capacitySlots(nextTier)
        fun slotsOf(ship: ShipType): Int =
            rules.classSlots(ship.hull) * (ship.tier.ordinal + 1)
        var used = 0
        val kept = linkedMapOf<ShipType, Int>()
        val overflow = linkedMapOf<ShipType, Int>()
        load?.escorts.orEmpty().forEach { (ship, count) ->
            if (count <= 0) return@forEach
            val slot = slotsOf(ship)
            val fits = if (slot <= 0) 0 else ((capacity - used) / slot).coerceIn(0, count)
            if (fits > 0) {
                kept[ship] = fits
                used += fits * slot
            }
            if (count - fits > 0) overflow[ship] = count - fits
        }

        val fleet = ownFleet.toMutableMap()
        val remaining = (fleet[oldType] ?: 0) - 1
        if (remaining > 0) fleet[oldType] = remaining else fleet.remove(oldType)
        fleet[newType] = (fleet[newType] ?: 0) + 1
        overflow.forEach { (ship, count) ->
            fleet[ship] = (fleet[ship] ?: 0) + count
        }
        // [V62e-7a] При апгрейде десант возвращается на планету (остаётся в
        // гарнизоне), а в ангаре нового тира остаётся только влезший эскорт.
        val upgradedLoad = load?.let { FlagshipLoad(planetId, newType, kept, now) }
        // Личное имя носителя переезжает на ключ нового тира: MK1 -> MK2 -> MK3
        // не должны терять пользовательское название.
        val renamedFlagships = FlagshipNames.migrated(
            names = current.player.flagshipNames,
            fromKey = FlagshipNames.key(planetId, oldType),
            toKey = FlagshipNames.key(planetId, newType),
        )
        // Состояние носителя тоже переезжает на ключ нового тира: uid, опыт
        // и ранг ветеранства не теряются при MK1 -> MK2 -> MK3.
        val oldKey = FlagshipNames.key(planetId, oldType)
        val newKey = FlagshipNames.key(planetId, newType)
        val storedCondition = current.player.flagshipConditions[oldKey]
        val migratedConditions = if (storedCondition != null) {
            current.player.flagshipConditions - oldKey +
                (newKey to storedCondition.relocatedCopy(newKey, nextTier))
        } else {
            current.player.flagshipConditions
        }
        current.copy(
            player = current.player.copy(
                flagshipNames = renamedFlagships,
                flagshipConditions = migratedConditions
            ),
            planets = current.planets.map {
                if (it.id == planetId) {
                    it.copy(
                        stationedFleet = fleet.filterValues { count -> count > 0 },
                        resources = it.resources - cost
                    )
                } else {
                    it
                }
            },
            flagshipLoads = current.flagshipLoads.filterNot {
                it.planetId == planetId && it.flagship.id == flagship.id
            } + listOfNotNull(upgradedLoad)
        )
    }

    /**
     * Ремонт повреждённого аварийным варпом флагмана со склада планеты.
     *
     * Стоимость и длительность — по тиру из `BalanceConfig.flagshipRepair`.
     * До завершения таймера носитель заблокирован для боевых вылетов.
     */
    suspend fun repairFlagship(planetId: String, flagship: ShipType): GameState = ctx.mutate { current, now ->
        FlagshipOps.startRepair(
            state = current,
            planetId = planetId,
            ship = flagship,
            now = now,
            rules = ctx.balance().flagshipRepair
        )
    }

    suspend fun speedUpFlagshipRepair(planetId: String, flagship: ShipType): GameState = ctx.mutate { current, now ->
        val planet = current.requireOwnedPlanet(planetId)
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Ускоряется только ремонт флагмана-носителя")
        }
        if ((planet.stationedFleet[flagship] ?: 0) <= 0) {
            throw GameException(GameErrorCode.FLEET_UNAVAILABLE, "На планете ${planet.name} нет флагмана ${flagship.displayName}")
        }
        val condition = FlagshipConditions.of(current.player, planetId, flagship)
        if (!condition.isUnderRepair(now)) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Ремонт флагмана на планете ${planet.name} не запущен")
        }
        val coreCost = current.chargeCores(
            completesAt = condition.repairCompletesAt,
            now = now,
            kind = SpeedupKind.FLAGSHIP_REPAIR,
            balanceConfig = ctx.balance()
        )
        val repairedPlayer = FlagshipConditions.with(current.player, condition.repairedCopy(now))
        current.copy(player = repairedPlayer.copy(voidCores = repairedPlayer.voidCores - coreCost))
    }

    /** Сохранить/обновить готовый флот (флагман + ангар). */
    suspend fun saveFleetPreset(preset: FleetPreset): GameState = ctx.mutate { current, now ->
        preset.validate()?.let { reason ->
            throw GameException(GameErrorCode.INVALID_REQUEST, reason)
        }
        if (current.planet(preset.homePlanetId)?.ownerId != current.player.id) {
            throw GameException(GameErrorCode.NOT_OWNER, "Планета пресета не ваша")
        }
        val saved = preset.copy(updatedAt = now)
        current.copy(
            fleetPresets = current.fleetPresets.filterNot { it.id == preset.id } + saved
        )
    }

    suspend fun deleteFleetPreset(presetId: String): GameState = ctx.mutate { current, _ ->
        current.copy(fleetPresets = current.fleetPresets.filterNot { it.id == presetId })
    }

    /**
     * Отправка одного или нескольких готовых флотов одним действием.
     *
     * Каждый пресет разворачивает свой ангар обратно на планету и уходит
     * обычной миссией; это позволяет отправить 2+ флота, не пересчитывая
     * каждый корабль вручную. Транспорт в пресете летит отдельной миссией
     * `TRANSPORT` со своим таймером.
     */
    suspend fun launchFleets(request: LaunchFleetsRequest): GameState = ctx.mutate { current, now ->
        if (request.presetIds.isEmpty()) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Не выбрано ни одного флота")
        }
        var state = current
        request.presetIds.forEach { presetId ->
            val preset = state.fleetPresets.firstOrNull { it.id == presetId }
                ?: throw GameException(GameErrorCode.NOT_FOUND, "Флот $presetId не найден")
            // Возвращаем ангар на планету, чтобы launchFleetLocked списал его штатно.
            val load = state.flagshipLoads.firstOrNull {
                it.planetId == preset.homePlanetId && it.flagship.id == preset.flagship.id
            }
            if (load != null) {
                state = state.copy(
                    planets = state.planets.map {
                        if (it.id == preset.homePlanetId) it.copy(
                            stationedFleet = mergeShips(it.stationedFleet, load.escorts)
                        ) else it
                    },
                    flagshipLoads = state.flagshipLoads - load
                )
            }
            state = launchFleetLocked(
                state,
                now,
                LaunchFleetRequest(
                    originPlanetId = preset.homePlanetId,
                    targetPlanetId = request.targetPlanetId,
                    missionType = request.missionType,
                    ships = preset.ships,
                    troops = preset.troops,
                    cargo = preset.cargo
                )
            ).recordDailyProgress(DailyTaskKind.DISPATCH_FLEET, 1, now, ctx.balance())
        }
        state
    }

    // ---------------------------------------------------------------------------------------------
    // Отправка флота (используется также из ServerTickResolver / CargoRouteOps.tick)
    // ---------------------------------------------------------------------------------------------

    internal fun launchFleetLocked(current: GameState, now: Long, request: LaunchFleetRequest): GameState {
        val balanceConfig = ctx.balance()
        val origin = current.requireOwnedPlanet(request.originPlanetId)
        val targetPlanet = current.planet(request.targetPlanetId)
        val targetAnomaly = if (targetPlanet == null) current.anomaly(request.targetPlanetId) else null

        when {
            targetPlanet != null -> {
                if (origin.id == targetPlanet.id) {
                    throw GameException(GameErrorCode.INVALID_REQUEST, "Флот не может лететь на свою же планету")
                }
                val isPulsarTarget = targetPlanet.isPulsarDebris ||
                    current.system(targetPlanet.systemId)?.starClass == StarClass.PULSAR
                when (request.missionType) {
                    MissionType.COLONIZE -> {
                        // [V66c] Пульсарные системы — рейдовые зоны без колонизации.
                        if (isPulsarTarget) {
                            throw GameException(
                                GameErrorCode.INVALID_REQUEST,
                                com.voidalliances.core.economy.PlanetBuildingRules.PULSAR_COLONIZE_BLOCK_REASON
                            )
                        }
                        // [V66a-1] GOFA-модель: газовый гигант не колонизируется.
                        if (!targetPlanet.isColonizable) {
                            throw GameException(
                                GameErrorCode.INVALID_REQUEST,
                                "Газовый гигант неколонизируем: это ориентир системы, " +
                                    "а не колония — рядом с ним ищут газовые аномалии"
                            )
                        }
                        if (targetPlanet.ownerId != null) {
                            throw GameException(GameErrorCode.INVALID_REQUEST, "Колонизировать можно только нейтральную планету")
                        }
                        // [V66a-2] Бесплатная колонизация, но не сверх лимита Уровня Командира.
                        val level = CommanderProgression.level(current)
                        val colonyLimit = CommanderProgression.maxColoniesForLevel(level)
                        val colonyCount = current.ownedPlanets().size
                        if (colonyCount >= colonyLimit) {
                            throw GameException(
                                GameErrorCode.INVALID_REQUEST,
                                "Достигнут лимит колоний ($colonyCount/$colonyLimit) — повысьте Уровень Командира"
                            )
                        }
                    }
                    MissionType.DEPLOY -> {
                        if (targetPlanet.ownerId != current.player.id) {
                            throw GameException(GameErrorCode.INVALID_REQUEST, "Переброска возможна только на свои планеты")
                        }
                    }
                    MissionType.ATTACK -> {
                        if (targetPlanet.ownerId == current.player.id) {
                            throw GameException(GameErrorCode.INVALID_REQUEST, "Нельзя атаковать собственную колонию")
                        }
                        // [V66c] Пульсарные обломки нельзя захватывать и колонизировать.
                        if (isPulsarTarget) {
                            throw GameException(
                                GameErrorCode.INVALID_REQUEST,
                                com.voidalliances.core.economy.PlanetBuildingRules.PULSAR_COLONIZE_BLOCK_REASON
                            )
                        }
                        // [V66a-1] GOFA-модель: газовый гигант нельзя захватить.
                        if (!targetPlanet.isCapturable) {
                            throw GameException(
                                GameErrorCode.INVALID_REQUEST,
                                "Газовый гигант нельзя захватить: это ориентир системы " +
                                    "и источник богатых газовых аномалий"
                            )
                        }
                        current.ensureAttackAllowed(targetPlanet, balanceConfig)
                    }
                    MissionType.SPY -> {
                        if (targetPlanet.ownerId == current.player.id) {
                            throw GameException(GameErrorCode.INVALID_REQUEST, "Нельзя отправлять разведку на собственную колонию")
                        }
                    }
                    else -> Unit
                }
            }

            targetAnomaly != null -> {
                if (!targetAnomaly.isActiveAt(now)) {
                    throw GameException(
                        GameErrorCode.ANOMALY_EXPIRED,
                        "Аномалия «${targetAnomaly.type.displayName}» уже исчезла"
                    )
                }
                if (request.missionType != MissionType.ATTACK) {
                    throw GameException(
                        GameErrorCode.INVALID_REQUEST,
                        "На аномалию отправляют только боевой флот (${MissionType.ATTACK.displayName})"
                    )
                }
                if (targetAnomaly.requiredShipClasses.isNotEmpty()) {
                    val present = request.ships.keys.map { it.hull }.toSet()
                    val missing = targetAnomaly.requiredShipClasses.filter { it !in present }
                    if (missing.isNotEmpty()) {
                        throw GameException(
                            GameErrorCode.INVALID_REQUEST,
                            "Для сигнала нужны корабли: ${missing.joinToString { it.displayName }}"
                        )
                    }
                }
            }

            else -> throw GameException(
                GameErrorCode.NOT_FOUND,
                "Цель ${request.targetPlanetId} не найдена"
            )
        }

        // Нулевые/отрицательные записи (промежуточное состояние сборки) игнорируем,
        // чтобы не выдавать ложное красное сообщение.
        if (request.ships.isEmpty() || request.ships.values.all { it <= 0 }) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Флот должен содержать хотя бы один корабль")
        }

        val ships = normalizeFleet(request.ships)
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
        // [V62e-7a] Переброска флагмана на свою колонию забирает ангар
        // (эскорт и погруженный десант) с собой, а не оставляет его на орбите.
        val relocationCarrier = if (
            request.missionType == MissionType.DEPLOY &&
            targetPlanet != null &&
            targetPlanet.ownerId == current.player.id &&
            MissionRules.hasFlagship(ships)
        ) {
            FlagshipOps.carrierOf(ships)
        } else {
            null
        }
        val relocationLoad = relocationCarrier?.let { carrier ->
            current.flagshipLoads.firstOrNull {
                it.planetId == origin.id && it.flagship.id == carrier.id
            }
        }
        val missionShips = if (relocationLoad != null) mergeShips(ships, relocationLoad.escorts) else ships
        val missionTroops = if (
            relocationLoad != null && request.troops.values.none { it > 0 }
        ) {
            relocationLoad.troops.filterValues { it > 0 }
        } else {
            request.troops
        }
        val nextFlagshipLoads = if (relocationLoad != null) {
            current.flagshipLoads.filterNot {
                it.planetId == origin.id && it.flagship.id == relocationCarrier?.id
            }
        } else {
            current.flagshipLoads
        }
        missionTroops.forEach { (troop, count) ->
            val available = origin.garrison[troop] ?: 0
            if (available < count) {
                throw GameException(
                    GameErrorCode.FLEET_UNAVAILABLE,
                    "На планете только $available ${troop.displayName}, запрошено $count"
                )
            }
        }

        val cargo = request.cargo
        if (!origin.resources.covers(cargo)) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "На планете недостаточно груза для погрузки"
            )
        }
        val targetSystemId = targetPlanet?.systemId ?: requireNotNull(targetAnomaly).systemId
        val isInterSystem = origin.systemId != targetSystemId
        val isPeacefulAnomaly = targetAnomaly != null && targetAnomaly.isPeaceful
        val hasTroops = request.troops.values.any { it > 0 }
        val isCombatAssault = request.missionType == MissionType.ATTACK && !isPeacefulAnomaly

        // Бой на планете или охраняемой аномалии начинается только с флагманом-авианосцем;
        // мирные/исследовательские сигналы доступны лёгким кораблям (перехватчик/транспорт)
        // без авианосца. Транспорт не входит в боевой штурм.
        if (isCombatAssault && !MissionRules.hasFlagship(missionShips)) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Для боя нужен флагман: включите в состав авианосец"
            )
        }
        if (isCombatAssault && missionShips.any { it.key.hull == ShipClass.CARGO }) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Транспорт не участвует в боевом штурме — оставьте его для грузов и снабжения"
            )
        }
        // Повреждённый аварийным варпом флагман не выходит в бой и не
        // перебрасывается на другую колонию, пока идёт ремонт.
        if (isCombatAssault || request.missionType == MissionType.DEPLOY) {
            val damagedCarrier = FlagshipOps.blockedCombatCarrier(current, origin.id, missionShips, now)
            if (damagedCarrier != null) {
                val condition = FlagshipConditions.of(current.player, origin.id, damagedCarrier)
                throw GameException(
                    GameErrorCode.FLAGSHIP_DAMAGED,
                    "НЕДОСТУПНО ВО ВРЕМЯ РЕМОНТА: флагман ${damagedCarrier.hull.displayName} повреждён (" +
                        "${condition.damagePercent}%) и не может вылетать/перебрасываться: сначала завершите ремонт"
                )
            }
        }
        // [V71a] Мирный сигнал без флагмана: разрешены перехватчики и транспорты (`CARGO`).
        // С носителем в составе можно лететь любым боевым флотом.
        if (isPeacefulAnomaly && !MissionRules.hasFlagship(missionShips)) {
            val forbidden = missionShips.keys
                .filter { !FleetLoadout.isPeacefulSignalHull(it.hull) }
                .map { it.hull }
                .distinct()
            if (forbidden.isNotEmpty()) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Без носителя на мирный сигнал летят только перехватчики и транспорты: уберите " +
                        forbidden.joinToString { it.displayName }
                )
            }
        }
        if (request.missionType == MissionType.COLONIZE) {
            if ((isInterSystem || hasTroops) && !MissionRules.hasFlagship(missionShips)) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Для межсистемной колонизации и перевозки десанта нужен авианосец"
                )
            }
            if (missionShips.none { it.key.hull == ShipClass.CARRIER || it.key.hull == ShipClass.CARGO }) {
                throw GameException(
                    GameErrorCode.INVALID_REQUEST,
                    "Для колонизации нужен авианосец или транспортный корабль"
                )
            }
        }

        val cargoCapacity = FleetLoadout.cargoCapacity(missionShips, current.techTree, balanceConfig)
        if (cargo.totalUnits > cargoCapacity + Resources.EPSILON) {
            throw GameException(
                GameErrorCode.CARGO_CAPACITY_EXCEEDED,
                "Трюм ${cargo.totalUnits} больше вместимости $cargoCapacity"
            )
        }

        val troopWeight: (TroopType) -> Int = { troop ->
            when (troop) {
                TroopType.INFANTRY -> 1
                TroopType.MECH -> 4
                TroopType.SIEGE_TANK -> 10
            }
        }
        val requestedTroopLoad = missionTroops.entries.sumOf { (troop, count) -> troopWeight(troop) * count }
        val troopCapacity = missionShips.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count }
        if (requestedTroopLoad > troopCapacity + 1e-9) {
            throw GameException(
                GameErrorCode.TROOP_CAPACITY_EXCEEDED,
                "Десант $requestedTroopLoad больше вместимости $troopCapacity"
            )
        }

        // Дистанция считается по реальным 2D-координатам (x, y) внутри системы
        // и 3-сегментному маршруту с варпом по координатам систем (gx, gy).
        val originCoords = current.planetLocalCoords(origin)
        val targetCoords = when {
            targetPlanet != null -> current.planetLocalCoords(targetPlanet)
            else -> current.anomalyLocalCoords(requireNotNull(targetAnomaly))
        }
        val dist = current.system(origin.systemId)?.let { from ->
            current.system(targetSystemId)?.let { to ->
                Economy.distanceUnits(from, originCoords, to, targetCoords)
            }
        } ?: Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
        val baseTravelSeconds = if (targetAnomaly != null || request.missionType == MissionType.SPY) {
            // Разведка и PvE-сигналы используют ускоренный маршрут из BalanceConfig.
            Economy.anomalyTravelSeconds(dist, missionShips, current.player.faction, balanceConfig, current.techTree)
        } else {
            Economy.travelSeconds(dist, missionShips, current.player.faction, balanceConfig, current.techTree)
        }
        // Ветеранский ранг флагмана ускоряет перелёт (только прикладной бонус).
        val veteranSeconds = FlagshipVeterancy.travelSecondsFor(
            state = current,
            originPlanetId = origin.id,
            ships = missionShips,
            baseSeconds = baseTravelSeconds,
            rules = balanceConfig.flagshipVeteran
        )
        // Варп-маяки в ОБЕИХ системах дают короткий коридор (−38% времени и −25% GAS).
        // Один маяк или повреждённый маяк ускорения и скидки не дают.
        val dualBeaconActive = WarpBeaconOps.isDualCorridorActive(
            state = current,
            fromSystemId = origin.systemId,
            toSystemId = targetSystemId,
            rules = balanceConfig.warpBeacons
        )
        val fuelGas = if (isInterSystem) {
            Economy.interSystemFuelCost(
                ships = missionShips,
                distanceUnits = dist,
                dualBeaconActive = dualBeaconActive,
                balanceConfig = balanceConfig
            )
        } else {
            0.0
        }
        if (fuelGas > Resources.EPSILON && origin.resources.gas - cargo.gas < fuelGas - Resources.EPSILON) {
            throw GameException(
                GameErrorCode.INSUFFICIENT_RESOURCES,
                "Недостаточно газа для межзвёздного прыжка: нужно ${fuelGas.toLong()} GAS"
            )
        }
        val beaconFactor = WarpBeaconOps.travelTimeFactor(
            state = current,
            fromSystemId = origin.systemId,
            toSystemId = targetSystemId,
            rules = balanceConfig.warpBeacons
        )
        // [V66a-1] Древнее варп-реле в узле гиперсети даёт пассивный бонус
        // владельцу/альянсу без складов и перевозок.
        val relayFactor = com.voidalliances.core.model.GalaxyGraph.warpRelayTimeFactor(
            state = current,
            fromSystemId = origin.systemId,
            toSystemId = targetSystemId,
            playerId = current.player.id
        )
        val speedFactor = minOf(beaconFactor, relayFactor)
        val travelSeconds = if (speedFactor < 1.0) {
            (veteranSeconds * speedFactor).toLong()
                .coerceAtLeast(balanceConfig.missions.minTravelSeconds.coerceAtLeast(1L))
        } else {
            veteranSeconds
        }
        val arrivalTime = now + travelSeconds * 1000L

        val remainingFleet = availableShips.mapValues { (ship, total) -> total - (ships[ship] ?: 0) }
            .filterValues { it > 0 }
        val remainingGarrison = origin.garrison.mapValues { (troop, total) ->
            total - (missionTroops[troop] ?: 0)
        }.filterValues { it > 0 }

        val targetDisplayName = targetAnomaly?.type?.displayName ?: targetPlanet?.name
        val mission = FleetMission(
            missionId = ctx.missionId(),
            ownerId = current.player.id,
            originPlanetId = origin.id,
            targetPlanetId = targetPlanet?.id,
            missionType = request.missionType,
            ships = missionShips,
            troops = missionTroops,
            cargo = cargo,
            departureTime = now,
            arrivalTime = arrivalTime,
            status = MissionStatus.IN_TRANSIT,
            targetAnomalyId = targetAnomaly?.id,
            targetName = targetDisplayName,
            targetSystemId = targetSystemId,
            fuelGasSpent = fuelGas
        )

        // [V63g] Мирные аномалии пишутся в стартовый журнал как `РАЗВЕДКА: <название>`,
        // совпадая с бейджем полёта и итоговой записью `ANOMALY_SCOUTED`.
        val launchTitle = if (isPeacefulAnomaly) {
            "РАЗВЕДКА: ${(targetDisplayName ?: targetSystemId).uppercase()}"
        } else {
            "${request.missionType.displayName.uppercase()}: ${targetDisplayName ?: targetSystemId}"
        }
        return current
            .replacePlanet(
                origin.copy(
                    resources = (origin.resources - cargo - Resources(gas = fuelGas)).nonNegative(),
                    stationedFleet = remainingFleet,
                    garrison = remainingGarrison
                )
            )
            .copy(
                fleets = current.fleets + mission,
                flagshipLoads = nextFlagshipLoads,
                // Отметка для пролога: шаг «разведка» не откатывается после возврата.
                player = current.player.copy(hasDispatchedFleet = true),
                empireEvents = (current.empireEvents + EmpireEvent(
                    id = ctx.eventId(),
                    timestamp = now,
                    kind = EmpireEventKind.FLEET_LAUNCHED,
                    title = launchTitle,
                    detail = "ИЗ ${origin.name.uppercase()} · ${missionShips.values.sum()} КОР. · ${travelSeconds}С",
                    planetId = origin.id,
                    anomalyId = targetAnomaly?.id
                )).takeLast(80)
            )
    }
}
