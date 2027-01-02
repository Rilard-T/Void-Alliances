package com.voidalliances.core.fleet

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.tech.TechEffect
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import kotlin.math.floor

/**
 * Правила загрузки десанта на корабли — единый источник истины для экрана
 * «Флот и десант» и для серверной проверки при вылете.
 *
 * Сервер при отправке миссии сравнивает вес десанта с суммой
 * `ShipStats.troopCapacity` выбранных кораблей; здесь те же правила вынесены
 * в чистые функции, чтобы UI показывал ровно ту вместимость, по которой
 * миссия реально будет принята или отклонена. Никакого состояния: всё
 * считается из переданного снимка `GameState`, поэтому счётчики не могут
 * разойтись с сервером.
 */
object FleetLoadout {

    /** Допуск при сравнении веса десанта с вместимостью (как на сервере). */
    const val EPSILON: Double = 1e-9

    /** Порядок разбора десанта: сначала тяжёлые юниты, затем лёгкие. */
    val LOAD_ORDER: List<TroopType> = listOf(
        TroopType.SIEGE_TANK,
        TroopType.MECH,
        TroopType.INFANTRY,
    )

    /** Вес одной единицы десанта в трюме. */
    fun troopWeight(troop: TroopType): Int = MissionRules.troopWeight(troop)

    /** Вместимость десанта для набора кораблей (только положительные количества). */
    fun troopCapacity(ships: Map<ShipType, Int>): Double =
        ships.entries.sumOf { (ship, count) -> ship.stats.troopCapacity * count.coerceAtLeast(0) }

    /**
     * [V71a] Результат погрузки физических трофеев в трофейный отсек флота.
     *
     * @property loaded фактически погружённый объём `MTL / GAS / CRY`.
     * @property truncated `true`, если часть добычи не влезла в отсек.
     * @property capacity доступная ёмкость отсека на момент погрузки.
     */
    data class SalvageTrimResult(
        val loaded: Resources,
        val truncated: Boolean,
        val capacity: Double,
    )

    /**
     * [QA-12 / V71a] Вместимость грузового трюма для обычных перевозок между колониями.
     *
     * Трюм есть ТОЛЬКО у `CARGO` (`3000 / 7500 / 15000` по тирам `MK1 / MK2 / MK3`),
     * усиленный технологией «Логистика» (`+15%` за уровень). `CARRIER` и весь
     * боевой эскорт всегда дают `0.0`.
     */
    fun cargoCapacity(
        ships: Map<ShipType, Int>,
        techTree: TechTreeState = TechTreeState(),
        config: BalanceConfig = BalanceConfig.default(),
    ): Double {
        val base = ships.entries.sumOf { (ship, count) ->
            if (count <= 0 || ship.hull != ShipClass.CARGO) 0.0
            else config.salvageHold.cargoHoldFor(ship.tier) * count
        }
        return base * TechTree.logisticsHoldMultiplier(techTree, config)
    }

    /**
     * [V71a] Трофейный отсек флота (`MTL + GAS + CRY`) по явной таблице [BalanceConfig.SalvageHoldRules]
     * с бонусом технологии «Логистика» (`+15%` за уровень).
     */
    fun salvageCapacity(
        ships: Map<ShipType, Int>,
        techTree: TechTreeState = TechTreeState(),
        config: BalanceConfig = BalanceConfig.default(),
    ): Double {
        val base = ships.entries.sumOf { (ship, count) ->
            if (count <= 0) 0.0
            else config.salvageHold.salvageHoldFor(ship.hull, ship.tier) * count
        }
        return base * TechTree.logisticsHoldMultiplier(techTree, config)
    }

    /** Алиас [salvageCapacity] для совместимости со старыми вызовами. */
    fun lootCapacity(
        ships: Map<ShipType, Int>,
        techTree: TechTreeState = TechTreeState(),
        config: BalanceConfig = BalanceConfig.default(),
    ): Double = salvageCapacity(ships, techTree, config)

    /**
     * [V71a] Пропорциональная обрезка физических трофеев `MTL + GAS + CRY` под
     * доступную вместимость трофейного отсека с детерминированным округлением.
     */
    fun trimToSalvageHold(desired: Resources, capacity: Double): SalvageTrimResult {
        val clean = desired.nonNegative()
        val cap = capacity.coerceAtLeast(0.0)
        if (clean.totalUnits <= EPSILON) {
            return SalvageTrimResult(Resources.ZERO, truncated = false, capacity = cap)
        }
        if (clean.totalUnits <= cap + EPSILON) {
            return SalvageTrimResult(clean, truncated = false, capacity = cap)
        }
        if (cap <= EPSILON) {
            return SalvageTrimResult(Resources.ZERO, truncated = true, capacity = 0.0)
        }
        val ratio = cap / clean.totalUnits
        val exactM = clean.metal * ratio
        val exactG = clean.gas * ratio
        val exactC = clean.crystals * ratio
        var m = floor(exactM)
        var g = floor(exactG)
        var c = floor(exactC)
        val capInt = floor(cap)
        var remainder = (capInt - (m + g + c)).toInt().coerceAtLeast(0)
        if (remainder > 0) {
            // Детерминированное распределение остатка по наибольшей дробной части (тай-брейк: MTL -> GAS -> CRY).
            val order = listOf(
                Triple(0, exactM - m, clean.metal - m),
                Triple(1, exactG - g, clean.gas - g),
                Triple(2, exactC - c, clean.crystals - c),
            ).sortedWith(compareByDescending<Triple<Int, Double, Double>> { it.second }.thenBy { it.first })
            for ((idx, _, headroom) in order) {
                if (remainder <= 0) break
                if (headroom >= 1.0 - EPSILON) {
                    when (idx) {
                        0 -> m += 1.0
                        1 -> g += 1.0
                        else -> c += 1.0
                    }
                    remainder--
                }
            }
        }
        return SalvageTrimResult(
            loaded = Resources(metal = m, gas = g, crystals = c).nonNegative(),
            truncated = true,
            capacity = cap
        )
    }

    /** Входит ли класс корабля в боевой строй (транспорт остаётся в блоке снабжения). */
    fun isCombatShip(hull: ShipClass): Boolean = hull != ShipClass.CARGO

    /** Лёгкий корабль для мирных/исследовательских сигналов (разведчик или транспорт). */
    fun isLightAnomalyShip(hull: ShipClass): Boolean =
        hull == ShipClass.INTERCEPTOR || hull == ShipClass.CARGO

    /** Боевая формация эскадры: боевые корабли + авианосец, без транспортов снабжения. */
    fun combatShips(ships: Map<ShipType, Int>): Map<ShipType, Int> =
        ships.filter { (ship, count) -> count > 0 && isCombatShip(ship.hull) }

    /** Корабли снабжения и грузоперевозок (транспорты [ShipClass.CARGO]). */
    fun transportShips(ships: Map<ShipType, Int>): Map<ShipType, Int> =
        ships.filter { (ship, count) -> count > 0 && ship.hull == ShipClass.CARGO }

    /** Сколько десантных мест занято выбранным составом. */
    fun loadWeight(troops: Map<TroopType, Int>): Int =
        troops.entries.sumOf { (troop, count) -> troopWeight(troop) * count.coerceAtLeast(0) }

    /** Итоговый вес десанта в виде дробного числа для сравнения с вместимостью. */
    fun loadWeightExact(troops: Map<TroopType, Int>): Double = loadWeight(troops).toDouble()

    /**
     * Кандидаты во флагманы из кораблей на орбите: только авианосцы
     * (без носителя бой не начинается), сначала старшие тиры, затем по id.
     * Детерминированный порядок: одинаковый флот всегда даёт один список.
     */
    fun flagshipCandidates(ships: Map<ShipType, Int>): List<ShipType> =
        ships.entries
            .filter { (ship, count) -> count > 0 && ship.hull == ShipClass.CARRIER }
            .map { it.key }
            .sortedWith(compareByDescending<ShipType> { it.tier.ordinal }.thenBy { it.id })

    /**
     * Максимум одной строки эскорта с учётом ангара выбранного флагмана:
     * сумма выбранных малых боевых кораблей не может превысить вместимость
     * ангара (например, 12 слотов у MK2). `available` уже включает эскорт,
     * погруженный на борт; `selected` — текущий состав флота.
     */
    fun escortSelectionMax(
        ship: ShipType,
        available: Map<ShipType, Int>,
        selected: Map<ShipType, Int>,
        flagship: ShipType?,
    ): Int {
        val baseMax = (available[ship] ?: 0).coerceAtLeast(0)
        if (flagship == null) return baseMax
        val slot = FlagshipHangar.slotCost(ship)
        if (slot <= 0) return baseMax
        val otherSlots = FlagshipHangar.usedSlots(
            selected.filterKeys { key ->
                key != ship && key.hull != ShipClass.CARRIER && key.hull != ShipClass.CARGO
            },
        )
        val capacity = FlagshipHangar.capacitySlots(flagship.tier)
        val byHangar = ((capacity - otherSlots) / slot).coerceAtLeast(0)
        return minOf(baseMax, byHangar)
    }

    /**
     * Приводит выбранный эскорт к живому составу и вместимости ангара.
     *
     * Счётчики не превышают доступные корабли, а сумма слотов малых боевых
     * кораблей не превышает ангар флагмана. Уже погруженные на борт корабли
     * ([required]) сохраняются: переполнение выбранного состава не сбрасывает
     * их, а лишние новые корабли отбрасываются.
     */
    fun clampEscortSelection(
        selected: Map<ShipType, Int>,
        available: Map<ShipType, Int>,
        flagship: ShipType?,
        required: Map<ShipType, Int> = emptyMap(),
    ): Map<ShipType, Int> {
        if (flagship == null) {
            return selected.mapNotNull { (ship, count) ->
                val max = (available[ship] ?: 0).coerceAtLeast(0)
                val next = count.coerceAtMost(max)
                if (next > 0) ship to next else null
            }.toMap()
        }
        val capacity = FlagshipHangar.capacitySlots(flagship.tier)
        val result = linkedMapOf<ShipType, Int>()
        selected.forEach { (ship, count) ->
            if (FlagshipHangar.slotCost(ship) > 0 || count <= 0) return@forEach
            val max = (available[ship] ?: 0).coerceAtLeast(0)
            val next = count.coerceAtMost(max)
            if (next > 0) result[ship] = next
        }
        required.forEach { (ship, count) ->
            val slot = FlagshipHangar.slotCost(ship)
            if (slot <= 0 || count <= 0) return@forEach
            val max = (available[ship] ?: 0).coerceAtLeast(0)
            val keep = count.coerceAtMost(max)
            if (keep > 0) result[ship] = maxOf(result[ship] ?: 0, keep)
        }
        var used = FlagshipHangar.usedSlots(result)
        selected.forEach { (ship, count) ->
            val slot = FlagshipHangar.slotCost(ship)
            if (slot <= 0 || count <= 0) return@forEach
            val current = result[ship] ?: 0
            val max = (available[ship] ?: 0).coerceAtLeast(0)
            val wanted = count.coerceAtMost(max)
            if (wanted <= current) return@forEach
            val free = ((capacity - used) / slot).coerceAtLeast(0)
            val add = (wanted - current).coerceAtMost(free)
            if (add > 0) {
                result[ship] = current + add
                used += slot * add
            }
        }
        return result
    }

    /**
     * Действующий флагман: выбранный, пока он ещё на орбите, иначе старший
     * доступный авианосец. `null` — авианосцев не осталось, и выдумывать
     * флагман нельзя: бой без него сервер всё равно отклонит.
     */
    fun resolveFlagship(ships: Map<ShipType, Int>, selected: ShipType?): ShipType? {
        val candidates = flagshipCandidates(ships)
        if (candidates.isEmpty()) return null
        if (selected != null && selected in candidates) return selected
        return candidates.first()
    }

    /** Свободная вместимость под десант. */
    fun freeCapacity(ships: Map<ShipType, Int>, troops: Map<TroopType, Int>): Double =
        (troopCapacity(ships) - loadWeightExact(troops)).coerceAtLeast(0.0)

    /** Помещается ли десант в выбранные корабли. */
    fun fits(ships: Map<ShipType, Int>, troops: Map<TroopType, Int>): Boolean =
        loadWeightExact(troops) <= troopCapacity(ships) + EPSILON

    /**
     * Сколько единиц [troop] ещё влезает:
     * ограничение — остаток вместимости и склад планеты.
     */
    fun maxTroops(
        troop: TroopType,
        available: Int,
        otherWeight: Double,
        capacity: Double,
    ): Int {
        val weight = troopWeight(troop).coerceAtLeast(1)
        val free = (capacity - otherWeight).coerceAtLeast(0.0)
        val byWeight = (free / weight).toInt()
        return minOf(available.coerceAtLeast(0), byWeight)
    }

    /**
     * Рекомендуемая загрузка: заполняет вместимость начиная с тяжёлых юнитов.
     * Детерминирована: при одинаковом состоянии всегда даёт один и тот же состав.
     */
    fun suggestedLoad(ships: Map<ShipType, Int>, garrison: Map<TroopType, Int>): Map<TroopType, Int> {
        val capacity = troopCapacity(ships)
        var remaining = capacity
        val result = linkedMapOf<TroopType, Int>()
        LOAD_ORDER.forEach { troop ->
            val weight = troopWeight(troop)
            val available = (garrison[troop] ?: 0).coerceAtLeast(0)
            val byWeight = if (weight <= 0) 0 else (remaining / weight).toInt()
            val take = minOf(available, byWeight)
            if (take > 0) {
                result[troop] = take
                remaining -= (take * weight).toDouble()
            }
        }
        return result
    }

    /**
     * Приводит намерение игрока к реальному состоянию: убирает перебор по
     * складу планеты и по вместимости кораблей.
     *
     * Порядок фиксирован ([LOAD_ORDER]), поэтому после частичного набора
     * состава или уничтожения части десанта план не «прыгает» случайно.
     */
    fun normalize(
        ships: Map<ShipType, Int>,
        garrison: Map<TroopType, Int>,
        troops: Map<TroopType, Int>,
    ): Map<TroopType, Int> {
        val capacity = troopCapacity(ships)
        var remaining = capacity
        val result = linkedMapOf<TroopType, Int>()
        LOAD_ORDER.forEach { troop ->
            val weight = troopWeight(troop).coerceAtLeast(1)
            val available = (garrison[troop] ?: 0).coerceAtLeast(0)
            val wanted = (troops[troop] ?: 0).coerceAtLeast(0)
            val byWeight = (remaining / weight).toInt()
            val take = minOf(available, wanted, byWeight)
            if (take > 0) {
                result[troop] = take
                remaining -= (take * weight).toDouble()
            }
        }
        return result
    }

    /**
     * План для отправки миссии с планеты: намерение игрока из раздела
     * «Флот и десант», подрезанное по живому состоянию — не больше
     * гарнизона планеты и не больше вместимости кораблей на орбите.
     *
     * Вызывается при открытии окна отправки и при каждой правке счётчиков:
     * даже устаревший план (десант погиб, авианосец ушёл в другой полёт) не
     * даст отправить больше, чем принял бы сервер. Пустой результат —
     * отправлять нечего, и миссия не наберёт десант «из воздуха».
     */
    fun planForMission(
        ships: Map<ShipType, Int>,
        garrison: Map<TroopType, Int>,
        planned: Map<TroopType, Int>,
    ): Map<TroopType, Int> = normalize(ships, garrison, planned)

    /**
     * Понятные причины, по которым такой флот с таким десантом не уйдёт.
     * Пустой список — состав валиден.
     */
    fun problems(
        ships: Map<ShipType, Int>,
        garrison: Map<TroopType, Int>,
        troops: Map<TroopType, Int>,
    ): List<String> {
        val issues = mutableListOf<String>()
        val activeShips = ships.filterValues { it > 0 }
        if (activeShips.isEmpty()) {
            issues += "На орбите нет кораблей — грузить десант некуда"
        }
        troops.forEach { (troop, count) ->
            if (count <= 0) return@forEach
            val available = garrison[troop] ?: 0
            if (count > available) {
                issues += "На планете только $available × ${troop.displayName}, выбрано $count"
            }
        }
        if (activeShips.isNotEmpty() && !fits(activeShips, troops)) {
            issues += "Десант ${loadWeight(troops)} больше вместимости ${formatCapacity(troopCapacity(activeShips))}"
        }
        if (loadWeight(troops) > 0 && activeShips.isNotEmpty() && !MissionRules.hasFlagship(activeShips)) {
            issues += "Для перевозки десанта нужен флагман-авианосец в составе флота"
        }
        return issues
    }

    /** Компактная запись вместимости без хвостовых нулей: «300», «12.5». */
    fun formatCapacity(value: Double): String {
        val rounded = kotlin.math.round(value)
        return if (kotlin.math.abs(value - rounded) < 1e-6) rounded.toLong().toString()
        else String.format(java.util.Locale.US, "%.1f", value)
    }

    /**
     * Выбирает живую планету-источник по [selectedOriginId] из свежего списка
     * [originOptions], чтобы 500мс-обновление состояния не сбрасывало выбор
     * обратно на стартовую планету. При необходимости исключает [excludePlanetId]
     * (например, саму целевую планету при переброске между своими колониями).
     */
    fun resolveOrigin(
        originOptions: List<Planet>,
        selectedOriginId: String?,
        fallbackOrigin: Planet,
        excludePlanetId: String? = null,
    ): Planet {
        val candidates = if (excludePlanetId != null) {
            originOptions.filter { it.id != excludePlanetId }.ifEmpty { originOptions }
        } else {
            originOptions
        }
        return candidates.firstOrNull { it.id == selectedOriginId }
            ?: candidates.firstOrNull { it.id == fallbackOrigin.id }
            ?: candidates.firstOrNull()
            ?: fallbackOrigin
    }

    /**
     * Источник вылета по умолчанию: ближайшая колония с готовым флотом
     * (боевым или транспортным для транспортной вкладки). Если готового
     * флота нет ни на одной колонии — остаётся обычный [resolveOrigin].
     */
    fun resolveReadyOrigin(
        state: GameState,
        originOptions: List<Planet>,
        fallbackOrigin: Planet,
        targetSystemId: String? = null,
        excludePlanetId: String? = null,
        preferTransports: Boolean = false,
        now: Long = state.serverTimestamp,
    ): Planet {
        val candidates = if (excludePlanetId != null) {
            originOptions.filter { it.id != excludePlanetId }.ifEmpty { originOptions }
        } else {
            originOptions
        }
        val ready = candidates.filter { planet ->
            val ships = if (preferTransports) {
                transportShips(planet.stationedFleet)
            } else {
                combatShips(planet.stationedFleet)
            }
            ships.any { (ship, count) ->
                count > 0 && (
                    preferTransports ||
                        ship.hull != ShipClass.CARRIER ||
                        // Повреждённый флагман на ремонте не считается боеготовым кораблём.
                        (0 until count).any { slot ->
                            FlagshipConditions.ofSlot(state.player, planet.id, ship, slot).isCombatReady(now)
                        }
                    )
            }
        }
        // [V62e-6a] Для боевых миссий с флагманом приоритет — у колонии, где
        // реально стоит боеготовый носитель, даже если на другой колонии есть
        // свободные малые корабли.
        val flagshipReady = if (preferTransports) {
            emptyList()
        } else {
            candidates.filter { planet ->
                flagshipCandidates(planet.stationedFleet).any { ship ->
                    val count = planet.stationedFleet[ship] ?: 0
                    (0 until count).any { slot ->
                        FlagshipConditions.ofSlot(state.player, planet.id, ship, slot).isCombatReady(now)
                    }
                }
            }
        }
        val readyWithFlagship = if (flagshipReady.isNotEmpty()) flagshipReady else ready
        if (readyWithFlagship.isEmpty()) {
            return resolveOrigin(originOptions, fallbackOrigin.id, fallbackOrigin, excludePlanetId)
        }
        val target = targetSystemId?.let { state.system(it) }
        return readyWithFlagship.minWithOrNull(
            compareBy<Planet>(
                { planet ->
                    val sys = state.system(planet.systemId)
                    if (sys != null && target != null) {
                        kotlin.math.hypot(sys.x - target.x, sys.y - target.y)
                    } else {
                        Double.MAX_VALUE
                    }
                },
                { it.id },
            )
        ) ?: fallbackOrigin
    }

    /**
     * Стартовый черновик миссии после открытия или смены планеты-источника:
     * полностью сбрасывает хвосты от прежней планеты, подбирает флагман-авианосец
     * выбранной планеты и нормализует сохранённый план десанта по её гарнизону.
     */
    fun draftForOrigin(
        origin: Planet,
        savedTroopPlan: Map<TroopType, Int> = emptyMap(),
        savedFlagship: ShipType? = null,
        includeFlagship: Boolean = true,
    ): MissionOriginDraft {
        val availableShips = origin.stationedFleet.filterValues { it > 0 }
        val flagship = resolveFlagship(availableShips, savedFlagship)
        val plan = planForMission(
            ships = availableShips,
            garrison = origin.garrison,
            planned = savedTroopPlan,
        )
        val combatAvailable = combatShips(availableShips)
        val initialShips = when {
            plan.isNotEmpty() -> combatAvailable
            includeFlagship && flagship != null -> mapOf(flagship to 1)
            else -> emptyMap()
        }
        return MissionOriginDraft(
            originId = origin.id,
            availableShips = availableShips,
            flagship = flagship,
            selectedShips = initialShips,
            selectedTroops = plan,
            cargo = Resources.ZERO,
        )
    }

    /**
     * Подбирает один корабль для мирного/исследовательского сигнала без флагмана.
     *
     * Правило `[DR-06]`: без носителя (`CARRIER`) на мирный сигнал допускаются
     * строго перехватчики (`INTERCEPTOR`) — ни `BOMBER`, ни `FIGHTER`, ни `CARGO`.
     * Если сигнал сам требует конкретные корпуса через [requiredClasses], они
     * соблюдаются как есть (это контракт аномалии, а не поблажка флоту).
     */
    fun preferredPeacefulAnomalyShip(
        availableShips: Map<ShipType, Int>,
        requiredClasses: Collection<ShipClass> = emptyList(),
    ): ShipType? {
        val candidates = availableShips.entries
            .filter { it.value > 0 }
            .map { it.key }
        if (candidates.isEmpty()) return null
        val order = compareBy<ShipType>({ -it.tier.ordinal }, { it.id })

        if (requiredClasses.isNotEmpty()) {
            val matchingNonCarrier = candidates
                .filter { it.hull in requiredClasses && it.hull != ShipClass.CARRIER }
                .sortedWith(order)
            if (matchingNonCarrier.isNotEmpty()) return matchingNonCarrier.first()
            if (ShipClass.CARRIER in requiredClasses) {
                return candidates.filter { it.hull == ShipClass.CARRIER }.minWithOrNull(order)
            }
            return null
        }

        val interceptor = candidates.filter { it.hull == ShipClass.INTERCEPTOR }.minWithOrNull(order)
        if (interceptor != null) return interceptor
        return candidates.filter { it.hull == ShipClass.CARGO }.minWithOrNull(order)
    }

    /**
     * Допустим ли корпус в безфлагманском отряде на мирный сигнал.
     * [V71a] Разрешены быстрые перехватчики и транспорты (`CARGO`) для вывоза полного объёма добычи.
     */
    fun isPeacefulSignalHull(hull: ShipClass): Boolean =
        hull == ShipClass.INTERCEPTOR || hull == ShipClass.CARGO

    /**
     * Автоматически выбирает ближайшую собственную планету (включая другие системы)
     * со свободным разведчиком (`INTERCEPTOR`) или транспортом (`CARGO`) для
     * мирного/исследовательского сигнала — без требования авианосца.
     */
    fun resolvePeacefulAnomalyOrigin(
        state: GameState,
        originOptions: List<Planet>,
        fallbackOrigin: Planet,
        anomaly: SpaceAnomaly,
    ): Planet {
        if (originOptions.isEmpty()) return fallbackOrigin
        val toSys = state.system(anomaly.systemId)
        val anomalyCoords = state.anomalyLocalCoords(anomaly)

        fun distanceToAnomaly(planet: Planet): Double {
            val fromSys = state.system(planet.systemId)
            return if (fromSys != null && toSys != null) {
                Economy.distanceUnits(
                    from = fromSys,
                    originCoords = state.planetLocalCoords(planet),
                    to = toSys,
                    targetCoords = anomalyCoords,
                )
            } else {
                Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
            }
        }

        val order = compareBy<Planet>(
            { distanceToAnomaly(it) },
            { it.systemId != anomaly.systemId },
            { it.id },
        )

        val lightOrigin = originOptions.filter { planet ->
            val preferred = preferredPeacefulAnomalyShip(planet.stationedFleet, anomaly.requiredShipClasses)
            preferred != null && isLightAnomalyShip(preferred.hull)
        }.minWithOrNull(order)
        if (lightOrigin != null) return lightOrigin

        val anyValidOrigin = originOptions.filter { planet ->
            preferredPeacefulAnomalyShip(planet.stationedFleet, anomaly.requiredShipClasses) != null
        }.minWithOrNull(order)
        return anyValidOrigin ?: resolveOrigin(originOptions, fallbackOrigin.id, fallbackOrigin)
    }

    /**
     * Черновик вылета на мирный/исследовательский сигнал: подставляет один
     * перехватчик (`INTERCEPTOR`) без требования носителя-флагмана.
     */
    fun draftForPeacefulAnomaly(
        origin: Planet,
        requiredClasses: Collection<ShipClass> = emptyList(),
    ): MissionOriginDraft {
        val availableShips = origin.stationedFleet.filterValues { it > 0 }
        val preferred = preferredPeacefulAnomalyShip(availableShips, requiredClasses)
        return MissionOriginDraft(
            originId = origin.id,
            availableShips = availableShips,
            flagship = null,
            selectedShips = if (preferred != null) mapOf(preferred to 1) else emptyMap(),
            selectedTroops = emptyMap(),
            cargo = Resources.ZERO,
        )
    }

    /**
     * Подрезает выбранный груз по локальному складу планеты-источника и
     * суммарной вместимости трюма выбранных кораблей.
     */
    fun clampCargo(
        requested: Resources,
        available: Resources,
        capacity: Double,
    ): Resources {
        val maxCap = capacity.coerceAtLeast(0.0)
        val metal = requested.metal.coerceIn(0.0, available.metal.coerceAtLeast(0.0)).coerceAtMost(maxCap)
        val remAfterMetal = (maxCap - metal).coerceAtLeast(0.0)
        val gas = requested.gas.coerceIn(0.0, available.gas.coerceAtLeast(0.0)).coerceAtMost(remAfterMetal)
        val remAfterGas = (remAfterMetal - gas).coerceAtLeast(0.0)
        val crystals = requested.crystals.coerceIn(0.0, available.crystals.coerceAtLeast(0.0)).coerceAtMost(remAfterGas)
        return Resources(metal = metal, gas = gas, crystals = crystals)
    }

    /**
     * Оценка длительности транспортного рейса: перелёт до цели, разгрузка на
     * орбите и возврат тем же маршрутом и составом. Считается теми же
     * правилами, что и сервер при вылете ([Economy.travelSeconds] и
     * [MissionRules.orbitProcedureMs]), поэтому прогноз совпадает с таймерами
     * реальной миссии. `null` — рейс невозможен (нет кораблей, цели нет или
     * она совпадает с источником).
     */
    fun transportRunTimings(
        state: GameState,
        originPlanetId: String,
        targetPlanetId: String,
        ships: Map<ShipType, Int>,
    ): TransportRunTimings? {
        if (originPlanetId == targetPlanetId) return null
        if (ships.values.none { it > 0 }) return null
        val origin = state.planet(originPlanetId) ?: return null
        val target = state.planet(targetPlanetId) ?: return null
        val from = state.system(origin.systemId)
        val to = state.system(target.systemId)
        val distance = if (from != null && to != null) {
            Economy.distanceUnits(
                from = from,
                originCoords = state.planetLocalCoords(origin),
                to = to,
                targetCoords = state.planetLocalCoords(target),
            )
        } else {
            Economy.UNKNOWN_SYSTEM_DISTANCE_UNITS
        }
        val oneWayMs = Economy.travelSeconds(
            distanceUnits = distance,
            ships = ships,
            faction = state.player.faction,
            config = state.balanceConfig,
            techTree = state.techTree,
        ) * 1000L
        val orbitMs = MissionRules.orbitProcedureMs(MissionType.TRANSPORT, state.balanceConfig)
        // Обратный рейс идёт по тому же маршруту тем же составом — столько же.
        return TransportRunTimings(outboundMs = oneWayMs, orbitMs = orbitMs, returnMs = oneWayMs)
    }

    /**
     * Единый расчёт лимита флагманов: активные + строящиеся + в полёте.
     *
     * Нужен всем окнам (`Верфь`, `ФЛОТ`, шапка корневого экрана), чтобы
     * число в заголовке, блокировка кнопки и текст причины совпадали.
     */
    data class FlagshipBreakdown(
        /** Носители на орбитах своих колоний. */
        val onOrbit: Int = 0,
        /** Заказанные на верфях носители, которые ещё строятся. */
        val queued: Int = 0,
        /** Носители в активных миссиях. */
        val inFlight: Int = 0,
    ) {
        val total: Int get() = onOrbit + queued + inFlight
    }

    /** Разбор числа флагманов по источникам: орбиты, очереди верфей, миссии. */
    fun empireFlagshipBreakdown(state: GameState): FlagshipBreakdown {
        val ownPlanets = state.ownedPlanets()
        val onOrbit = ownPlanets.sumOf { planet ->
            planet.stationedFleet.entries.sumOf { (ship, count) ->
                if (ship.hull == ShipClass.CARRIER && count > 0) count else 0
            }
        }
        val queued = ownPlanets.sumOf { planet ->
            planet.shipBuildQueue.sumOf { order ->
                if (order.shipType.hull == ShipClass.CARRIER && order.remainingCount > 0) {
                    order.remainingCount
                } else {
                    0
                }
            }
        }
        val inFlight = state.fleets.sumOf { mission ->
            if (mission.ownerId != state.player.id) 0
            else mission.ships.entries.sumOf { (ship, count) ->
                if (ship.hull == ShipClass.CARRIER && count > 0) count else 0
            }
        }
        return FlagshipBreakdown(onOrbit = onOrbit, queued = queued, inFlight = inFlight)
    }

    /**
     * Суммарное количество флагманов (авианосцев) игрока: на орбитах своих
     * колоний, в активных миссиях и в очередях верфей.
     */
    fun empireFlagshipCount(state: GameState): Int {
        val ownPlanets = state.ownedPlanets()
        val onOrbits = ownPlanets.sumOf { planet ->
            planet.stationedFleet.entries.sumOf { (ship, count) ->
                if (ship.hull == ShipClass.CARRIER && count > 0) count else 0
            }
        }
        val inQueues = ownPlanets.sumOf { planet ->
            planet.shipBuildQueue.sumOf { order ->
                if (order.shipType.hull == ShipClass.CARRIER && order.remainingCount > 0) order.remainingCount else 0
            }
        }
        val inFleets = state.fleets.sumOf { mission ->
            if (mission.ownerId != state.player.id) 0
            else mission.ships.entries.sumOf { (ship, count) ->
                if (ship.hull == ShipClass.CARRIER && count > 0) count else 0
            }
        }
        return onOrbits + inQueues + inFleets
    }

    /** Лимит флагманов для текущего числа колоний игрока (старое правило). */
    fun flagshipLimit(state: GameState, rules: BalanceConfig.FlagshipRules = state.balanceConfig.flagship): Int =
        rules.maxFlagshipsForEmpire(state.ownedPlanets().size)

    /** Максимальный уровень ШТАБА среди колоний игрока (0 — колоний нет). */
    fun highestHqLevel(state: GameState): Int =
        state.ownedPlanets().maxOfOrNull { it.hqLevel } ?: 0

    /**
     * Глобальный лимит носителей на профиль: ШТАБ колоний плюс технология флота.
     *
     * Технологией командования считается любая исследованная технология с
     * эффектом `FLIGHT_SPEED` (ускорение флотов). Она даёт +1 носитель.
     */
    fun empireFlagshipLimit(
        state: GameState,
        rules: BalanceConfig.FlagshipLimitRules = state.balanceConfig.flagshipLimit
    ): Int {
        val commandTech = TechTree.effectCount(state.techTree, TechEffect.FLIGHT_SPEED) > 0
        val level = com.voidalliances.core.progression.CommanderProgression.level(state)
        return rules.combinedLimitFor(highestHqLevel(state), commandTech, level)
    }

    /** Сколько ещё флагманов можно построить до достижения лимита. */
    fun remainingFlagshipSlots(state: GameState, rules: BalanceConfig.FlagshipRules = state.balanceConfig.flagship): Int =
        (flagshipLimit(state, rules) - empireFlagshipCount(state)).coerceAtLeast(0)
}

/**
 * Тайминги транспортного рейса в игровых миллисекундах: туда, разгрузка и
 * обратно. Реальный темп зависит от `timeScale` и применяется в UI.
 */
data class TransportRunTimings(
    val outboundMs: Long,
    val orbitMs: Long,
    val returnMs: Long,
) {
    val fullCycleMs: Long get() = outboundMs + orbitMs + returnMs
}

/**
 * Чистый снимок черновика миссии для конкретной планеты-источника.
 */
data class MissionOriginDraft(
    val originId: String,
    val availableShips: Map<ShipType, Int>,
    val flagship: ShipType?,
    val selectedShips: Map<ShipType, Int>,
    val selectedTroops: Map<TroopType, Int>,
    val cargo: Resources,
)

/**
 * Сводка по одной планете: что стоит на орбите, что лежит в казарме и что уже
 * ушло в миссии с этой планеты.
 *
 * Все числа берутся из одного снимка [GameState]; сводка не кэшируется и не
 * хранит собственных счётчиков, поэтому не расходится с сервером.
 */
data class FleetTroopSummary(
    val planetId: String,
    val planetName: String,
    val systemId: String,
    val systemName: String,
    val hqLevel: Int,
    val ships: Map<ShipType, Int> = emptyMap(),
    val garrison: Map<TroopType, Int> = emptyMap(),
    val inTransitShips: Map<ShipType, Int> = emptyMap(),
    val inTransitTroops: Map<TroopType, Int> = emptyMap(),
) {
    val troopCapacity: Double get() = FleetLoadout.troopCapacity(ships)
    val cargoCapacity: Double get() = FleetLoadout.cargoCapacity(ships)
    val shipCount: Int get() = ships.values.sum()
    val garrisonCount: Int get() = garrison.values.sum()
    val inTransitShipCount: Int get() = inTransitShips.values.sum()
    val inTransitTroopCount: Int get() = inTransitTroops.values.sum()
    val hasFleet: Boolean get() = ships.values.any { it > 0 }

    /** Рекомендуемая загрузка десанта под текущий флот планеты. */
    fun suggestedLoad(): Map<TroopType, Int> = FleetLoadout.suggestedLoad(ships, garrison)
}

/** Итоги по всей империи: корабли, десант на планетах и десант в полёте. */
data class FleetTroopTotals(
    val ships: Map<ShipType, Int> = emptyMap(),
    val garrison: Map<TroopType, Int> = emptyMap(),
    val inTransitShips: Map<ShipType, Int> = emptyMap(),
    val inTransitTroops: Map<TroopType, Int> = emptyMap(),
) {
    val shipCount: Int get() = ships.values.sum()
    val garrisonCount: Int get() = garrison.values.sum()
    val inTransitShipCount: Int get() = inTransitShips.values.sum()
    val inTransitTroopCount: Int get() = inTransitTroops.values.sum()
}

/**
 * Сборка сводок «Флот и десант» из авторитетного снимка состояния.
 *
 * Планеты идут в порядке `GameState.planets`, миссии прикладываются к своей
 * планете-источнику: так игрок видит, что именно ушло с орбиты, а что ещё
 * стоит на месте.
 */
object FleetTroopOverview {

    fun summarize(state: GameState): List<FleetTroopSummary> {
        val owned = state.planets.filter { it.ownerId == state.player.id }
        val missionsByOrigin: Map<String, List<FleetMission>> =
            state.fleets.groupBy { it.originPlanetId }
        return owned.map { planet ->
            val missions = missionsByOrigin[planet.id].orEmpty()
            FleetTroopSummary(
                planetId = planet.id,
                planetName = planet.name,
                systemId = planet.systemId,
                systemName = state.system(planet.systemId)?.name ?: planet.systemId,
                hqLevel = planet.hqLevel,
                ships = normalizeShipCounts(planet.stationedFleet),
                garrison = normalizeTroopCounts(planet.garrison),
                inTransitShips = mergeShipCounts(missions.map { it.ships }),
                inTransitTroops = mergeTroopCounts(missions.map { it.troops }),
            )
        }
    }

    fun totals(state: GameState): FleetTroopTotals {
        val owned = state.planets.filter { it.ownerId == state.player.id }
        val ownedIds = owned.map { it.id }.toSet()
        val ownMissions = state.fleets.filter { it.ownerId == state.player.id && it.originPlanetId in ownedIds }
        return FleetTroopTotals(
            // [V62e-7a] Общий счётчик империи включает эскорт в ангарах:
            // погруженные корабли не исчезают из флота.
            ships = mergeShipCounts(
                owned.map { it.stationedFleet } +
                    state.flagshipLoads
                        .filter { it.planetId in ownedIds }
                        .map { it.escorts }
            ),
            garrison = mergeTroopCounts(owned.map { it.garrison }),
            inTransitShips = mergeShipCounts(ownMissions.map { it.ships }),
            inTransitTroops = mergeTroopCounts(ownMissions.map { it.troops }),
        )
    }

    /** Сводка по конкретной планете; `null`, если она не принадлежит игроку. */
    fun summaryFor(state: GameState, planetId: String): FleetTroopSummary? =
        summarize(state).firstOrNull { it.planetId == planetId }

    private fun normalizeTroopCounts(map: Map<TroopType, Int>): Map<TroopType, Int> =
        map.filterValues { it > 0 }

    private fun normalizeShipCounts(map: Map<ShipType, Int>): Map<ShipType, Int> =
        map.filterValues { it > 0 }

    private fun mergeTroopCounts(maps: List<Map<TroopType, Int>>): Map<TroopType, Int> {
        val result = linkedMapOf<TroopType, Int>()
        maps.forEach { map ->
            map.forEach { (troop, count) ->
                if (count > 0) result[troop] = (result[troop] ?: 0) + count
            }
        }
        return result
    }

    private fun mergeShipCounts(maps: List<Map<ShipType, Int>>): Map<ShipType, Int> {
        val result = linkedMapOf<ShipType, Int>()
        maps.forEach { map ->
            map.forEach { (ship, count) ->
                if (count > 0) {
                    val key = ship.blueprint
                    result[key] = (result[key] ?: 0) + count
                }
            }
        }
        return result
    }
}

/** Удобный переход: сводка по планете прямо из состояния. */
fun GameState.fleetTroopSummary(planet: Planet): FleetTroopSummary? =
    FleetTroopOverview.summaryFor(this, planet.id)
