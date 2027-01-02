package com.voidalliances.core.fleet

import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.CargoAutoRoute
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.progression.CommanderProgression

/**
 * Авто-маршруты грузовых транспортов между своими колониями.
 *
 * Правила полностью детерминированы: id строится из планет и игрового
 * времени, корабли выбираются по `id`, ресурсы берутся сверх резерва.
 * `Math.random()` не используется.
 *
 * Всё, что мешает рейсу (нет транспорта, пустой склад, потеря колонии),
 * переводит маршрут в мягкую паузу с понятной русской причиной — исключения
 * наружу не летят.
 */
object CargoRouteOps {

    const val PAUSE_NO_SHIP: String = "Нет свободного транспорта"
    const val PAUSE_LOW_STOCK: String = "Недостаточно ресурсов на складе"
    const val PAUSE_COLONY_LOST: String = "Колония потеряна"
    const val PAUSE_MANUAL: String = "Приостановлен вручную"
    const val PAUSE_TARGET_CAPTURED: String = "Цель потеряна — маршрут приостановлен, груз возвращён"
    const val MAX_RESERVE_PERCENT: Int = 50

    /** Максимальный ШТАБ среди колоний игрока. */
    fun maxHqLevel(state: GameState): Int =
        state.planets.filter { it.ownerId == state.player.id }.maxOfOrNull { it.hqLevel } ?: 0

    /** Есть ли у игрока исследованная логистическая/торговая технология. */
    fun hasLogisticsTech(state: GameState): Boolean {
        val ids = state.balanceConfig.cargoRoutes.logisticsTechIds.toSet()
        return state.techTree.completed.any { it in ids }
    }

    /**
     * Текущий лимит авто-маршрутов профиля.
     *
     * [V66a-2] Учитывает и старые правила ШТАБА/технологии, и рост от Уровня
     * Командира: берётся лучший из двух лимитов.
     */
    fun limitFor(state: GameState): Int {
        val base = state.balanceConfig.cargoRoutes.limitFor(maxHqLevel(state), hasLogisticsTech(state))
        val byLevel = CommanderProgression.maxAutoRoutesForLevel(CommanderProgression.level(state))
        return maxOf(base, byLevel)
    }

    /**
     * [V66a-2] Резерв от вместимости склада по [CargoAutoRoute.reservePercent].
     *
     * Формула детерминирована: `ёмкость склада * reservePercent / 100`.
     * Итоговый резерв по каждому ресурсу — максимум из явного `keepReserve*` и
     * доли от ёмкости. Поэтому колония-донор никогда не осушается ниже резерва.
     */
    fun capacityReserve(route: CargoAutoRoute, storageCapacity: Double): Resources {
        val percent = route.reservePercent.coerceIn(0, MAX_RESERVE_PERCENT)
        val share = storageCapacity.coerceAtLeast(0.0) * percent / 100.0
        val explicit = route.reserveCargo
        return Resources(
            metal = maxOf(explicit.metal, share),
            gas = maxOf(explicit.gas, share),
            crystals = maxOf(explicit.crystals, share)
        )
    }

    private fun loadCargo(
        wanted: Resources,
        reserve: Resources,
        stock: Resources,
        capacity: Double
    ): Resources {
        val available = Resources(
            metal = (minOf(wanted.metal, stock.metal - reserve.metal)).coerceAtLeast(0.0),
            gas = (minOf(wanted.gas, stock.gas - reserve.gas)).coerceAtLeast(0.0),
            crystals = (minOf(wanted.crystals, stock.crystals - reserve.crystals)).coerceAtLeast(0.0)
        )
        val total = available.totalUnits
        if (total <= Resources.EPSILON || capacity <= Resources.EPSILON) return Resources.ZERO
        val factor = if (total > capacity) capacity / total else 1.0
        return Resources(
            metal = available.metal * factor,
            gas = available.gas * factor,
            crystals = available.crystals * factor
        )
    }

    /** Сколько ресурсов склад может отдать сверх резерва маршрута. */
    fun availableCargo(
        route: CargoAutoRoute,
        stock: Resources,
        storageCapacity: Double = 0.0
    ): Resources {
        val wanted = route.requestedCargo
        val reserve = capacityReserve(route, storageCapacity)
        return Resources(
            metal = (minOf(wanted.metal, stock.metal - reserve.metal)).coerceAtLeast(0.0),
            gas = (minOf(wanted.gas, stock.gas - reserve.gas)).coerceAtLeast(0.0),
            crystals = (minOf(wanted.crystals, stock.crystals - reserve.crystals)).coerceAtLeast(0.0)
        )
    }

    /**
     * Реальный груз рейса: запрос, обрезанный складом сверх резерва и трюмом.
     * Если груз не влезает целиком, все ресурсы уменьшаются пропорционально —
     * так ни один ресурс не вытесняет остальные при постоянном порядке.
     */
    fun loadFor(
        route: CargoAutoRoute,
        stock: Resources,
        capacity: Double,
        storageCapacity: Double = 0.0
    ): Resources {
        val reserve = capacityReserve(route, storageCapacity)
        return loadCargoFor(route.requestedCargo, reserve, stock, capacity)
    }

    /** [V66a-2] Загрузка обратного груза B -> A с тем же резервом. */
    fun loadReturnFor(
        route: CargoAutoRoute,
        stock: Resources,
        capacity: Double,
        storageCapacity: Double = 0.0
    ): Resources {
        val reserve = capacityReserve(route, storageCapacity)
        return loadCargoFor(route.returnRequestedCargo, reserve, stock, capacity)
    }

    private fun loadCargoFor(
        wanted: Resources,
        reserve: Resources,
        stock: Resources,
        capacity: Double
    ): Resources = loadCargo(wanted, reserve, stock, capacity)

    /**
     * Создание маршрута: обе колонии свои и различаются, лимит соблюдён,
     * груз ненулевой. id детерминирован от планет и игрового времени.
     */
    fun create(
        state: GameState,
        fromPlanetId: String,
        toPlanetId: String,
        metalAmount: Double,
        gasAmount: Double,
        crystalsAmount: Double,
        keepReserveMetal: Double = 0.0,
        keepReserveGas: Double = 0.0,
        keepReserveCrystals: Double = 0.0,
        returnMetalAmount: Double = 0.0,
        returnGasAmount: Double = 0.0,
        returnCrystalAmount: Double = 0.0,
        reservePercent: Int = 0,
        now: Long = state.serverTimestamp
    ): GameState {
        if (reservePercent !in 0..MAX_RESERVE_PERCENT) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Резерв маршрута должен быть от 0 до $MAX_RESERVE_PERCENT% от вместимости склада"
            )
        }
        val from = state.planets.firstOrNull { it.id == fromPlanetId }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета отправления не найдена")
        val to = state.planets.firstOrNull { it.id == toPlanetId }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета назначения не найдена")
        if (from.ownerId != state.player.id || to.ownerId != state.player.id) {
            throw GameException(GameErrorCode.NOT_OWNER, "Авто-маршрут строится только между своими колониями")
        }
        if (from.id == to.id) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Планета отправления и назначения должны различаться")
        }
        val routes = state.player.cargoAutoRoutes
        val limit = limitFor(state)
        if (routes.size >= limit) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Достигнут лимит авто-маршрутов ($limit): удалите старый маршрут"
            )
        }
        val route = CargoAutoRoute(
            id = idFor(from, to, now, routes.size),
            fromPlanetId = from.id,
            toPlanetId = to.id,
            metalAmount = metalAmount.coerceAtLeast(0.0),
            gasAmount = gasAmount.coerceAtLeast(0.0),
            crystalAmount = crystalsAmount.coerceAtLeast(0.0),
            keepReserveMetal = keepReserveMetal.coerceAtLeast(0.0),
            keepReserveGas = keepReserveGas.coerceAtLeast(0.0),
            keepReserveCrystal = keepReserveCrystals.coerceAtLeast(0.0),
            enabled = true,
            pausedReason = null,
            lastRunAtMs = 0L,
            activeMissionId = null,
            returnMetalAmount = returnMetalAmount.coerceAtLeast(0.0),
            returnGasAmount = returnGasAmount.coerceAtLeast(0.0),
            returnCrystalAmount = returnCrystalAmount.coerceAtLeast(0.0),
            reservePercent = reservePercent.coerceIn(0, MAX_RESERVE_PERCENT)
        )
        if (!route.hasCargoRequest) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Задайте ненулевой груз для авто-маршрута")
        }
        return state.copy(player = state.player.copy(cargoAutoRoutes = routes + route))
    }

    /** Включение/пауза маршрута. Включение снимает мягкую паузу. */
    fun toggle(state: GameState, routeId: String, enabled: Boolean): GameState {
        val routes = state.player.cargoAutoRoutes
        if (routes.none { it.id == routeId }) {
            throw GameException(GameErrorCode.NOT_FOUND, "Авто-маршрут не найден")
        }
        return state.copy(
            player = state.player.copy(
                cargoAutoRoutes = routes.map { route ->
                    if (route.id != routeId) route
                    else route.copy(
                        enabled = enabled,
                        pausedReason = if (enabled) null else PAUSE_MANUAL
                    )
                }
            )
        )
    }

    /** Удаление маршрута; уже запущенная миссия продолжает лететь своим ходом. */
    fun delete(state: GameState, routeId: String): GameState {
        val routes = state.player.cargoAutoRoutes
        if (routes.none { it.id == routeId }) {
            throw GameException(GameErrorCode.NOT_FOUND, "Авто-маршрут не найден")
        }
        return state.copy(
            player = state.player.copy(cargoAutoRoutes = routes.filterNot { it.id == routeId })
        )
    }

    /** Детерминированный id маршрута без случайных значений. */
    fun idFor(from: Planet, to: Planet, now: Long, existingCount: Int): String =
        "cargo_${from.id}_${to.id}_${now.toString(36)}_${existingCount.coerceAtLeast(0)}"

    /**
     * Наименьший детерминированный набор транспортов под груз [units].
     *
     * Корабли перебираются по `id`, пока суммарный трюм не покроет груз.
     * Если груз больше всего доступного трюма, берутся все транспорты.
     */
    fun pickShips(ships: Map<ShipType, Int>, units: Double): Map<ShipType, Int> {
        val available = ships.filter { (ship, count) ->
            count > 0 && ship.hull == ShipClass.CARGO
        }
        if (available.isEmpty() || units <= Resources.EPSILON) return emptyMap()
        val picked = linkedMapOf<ShipType, Int>()
        var capacity = 0.0
        available.entries
            .sortedBy { it.key.id }
            .forEach { (ship, count) ->
                if (capacity >= units) return@forEach
                var taken = 0
                while (taken < count && capacity < units) {
                    taken++
                    capacity += ship.stats.cargoCapacity
                }
                if (taken > 0) picked[ship] = taken
            }
        return picked
    }

    /** Причина мягкой паузы по текущему состоянию склада и флота. */
    fun pauseReasonFor(state: GameState, route: CargoAutoRoute): String? {
        val from = state.planet(route.fromPlanetId)
        val to = state.planet(route.toPlanetId)
        if (from == null || to == null ||
            from.ownerId != state.player.id || to.ownerId != state.player.id
        ) {
            return PAUSE_COLONY_LOST
        }
        val cargoShips = FleetLoadout.transportShips(from.stationedFleet)
        if (cargoShips.isEmpty()) return PAUSE_NO_SHIP
        val capacity = FleetLoadout.cargoCapacity(cargoShips)
        if (loadFor(route, from.resources, capacity).totalUnits <= Resources.EPSILON) {
            return PAUSE_LOW_STOCK
        }
        return null
    }

    /**
     * Детерминированный тик авто-маршрутов.
     *
     * @param launch запуск транспортной миссии (на сервере — тот же код, что
     *   и для ручного рейса, поэтому все проверки и таймеры совпадают).
     */
    fun tick(
        state: GameState,
        now: Long,
        launch: (GameState, LaunchFleetRequest) -> GameState
    ): GameState {
        var current = state
        val ids = current.player.cargoAutoRoutes.map { it.id }
        for (routeId in ids) {
            val route = current.player.cargoAutoRoutes.firstOrNull { it.id == routeId } ?: continue
            val mission = route.activeMissionId?.let { mid ->
                current.fleets.firstOrNull { it.missionId == mid }
            }
            if (mission != null) {
                // Рейс ещё не завершён: второй миссии по этому маршруту не будет.
                continue
            }
            var fresh = route
            if (fresh.activeMissionId != null) {
                // Челнок вернулся домой: маршрут свободен для следующего рейса.
                fresh = fresh.copy(activeMissionId = null)
                current = replaceRoute(current, fresh)
            }
            if (!fresh.enabled) continue
            val rules = current.balanceConfig.cargoRoutes
            if (fresh.lastRunAtMs > 0L && now < fresh.lastRunAtMs + rules.minIntervalMs) continue

            val from = current.planet(fresh.fromPlanetId)
            val to = current.planet(fresh.toPlanetId)
            if (from == null || to == null ||
                from.ownerId != current.player.id || to.ownerId != current.player.id
            ) {
                current = replaceRoute(current, fresh.copy(pausedReason = PAUSE_COLONY_LOST))
                continue
            }
            val cargoShips = FleetLoadout.transportShips(from.stationedFleet)
            if (cargoShips.isEmpty()) {
                current = replaceRoute(current, fresh.copy(pausedReason = PAUSE_NO_SHIP))
                continue
            }
            val capacity = FleetLoadout.cargoCapacity(cargoShips, current.techTree, current.balanceConfig)
            val load = loadFor(fresh, from.resources, capacity, Economy.storageCapacity(from))
            if (load.totalUnits <= Resources.EPSILON) {
                current = replaceRoute(current, fresh.copy(pausedReason = PAUSE_LOW_STOCK))
                continue
            }
            val ships = pickShips(cargoShips, load.totalUnits)
            if (ships.isEmpty()) {
                current = replaceRoute(current, fresh.copy(pausedReason = PAUSE_NO_SHIP))
                continue
            }
            val request = LaunchFleetRequest(
                originPlanetId = from.id,
                targetPlanetId = to.id,
                missionType = MissionType.TRANSPORT,
                ships = ships,
                cargo = load
            )
            val launched = try {
                launch(current, request)
            } catch (error: GameException) {
                current = replaceRoute(
                    current,
                    fresh.copy(pausedReason = error.message ?: PAUSE_LOW_STOCK)
                )
                continue
            }
            val missionId = launched.fleets.lastOrNull()?.missionId ?: continue
            current = replaceRoute(
                launched,
                fresh.copy(
                    activeMissionId = missionId,
                    pausedReason = null,
                    lastRunAtMs = now
                )
            )
        }
        return current
    }

    /** [V66a-2] Мягкая пауза маршрута (без выброса исключения). */
    fun pauseRoute(player: PlayerProfile, routeId: String, reason: String): PlayerProfile =
        player.copy(
            cargoAutoRoutes = player.cargoAutoRoutes.map { route ->
                if (route.id == routeId) route.copy(enabled = false, pausedReason = reason) else route
            }
        )

    private fun replaceRoute(state: GameState, route: CargoAutoRoute): GameState =
        state.copy(
            player = state.player.copy(
                cargoAutoRoutes = state.player.cargoAutoRoutes.map {
                    if (it.id == route.id) route else it
                }
            )
        )
}
