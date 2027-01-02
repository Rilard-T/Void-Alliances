package com.voidalliances.core.fleet

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.WarpBeaconState

/**
 * Детерминированные операции с варп-маяками звёздных систем.
 *
 * Маяк строит игрок со склада выбранной колонии в системе: нужен ШТАБ нужного
 * уровня и ресурсы [BalanceConfig.WarpBeaconRules]. Лимит — один маяк на
 * систему. Рабочие маяки в ОБЕИХ системах (отправления и назначения) дают
 * ускорение межсистемного перелёта на [BalanceConfig.WarpBeaconRules.travelTimeFactor].
 *
 * Здесь нет `Math.random()`: результат зависит только от состояния мира.
 */
object WarpBeaconOps {

    /** Стоимость постройки маяка со склада колонии. */
    fun buildCost(rules: BalanceConfig.WarpBeaconRules): Resources = Resources(
        metal = rules.costMetal.coerceAtLeast(0.0),
        gas = rules.costGas.coerceAtLeast(0.0),
        crystals = rules.costCrystals.coerceAtLeast(0.0)
    )

    /** Стоимость одного ремонта маяка (доля от базовой цены). */
    fun repairCost(rules: BalanceConfig.WarpBeaconRules): Resources {
        val share = rules.repairCostShare.coerceIn(0.0, 1.0)
        return Resources(
            metal = Math.floor(rules.costMetal.coerceAtLeast(0.0) * share),
            gas = Math.floor(rules.costGas.coerceAtLeast(0.0) * share),
            crystals = Math.floor(rules.costCrystals.coerceAtLeast(0.0) * share)
        )
    }

    /** Маяк этой системы, если он есть. */
    fun beaconOf(state: GameState, systemId: String?): WarpBeaconState? =
        systemId?.let { state.warpBeacons[it] }

    /** Рабочий (включённый и неповреждённый) маяк в системе. */
    fun isOperational(
        state: GameState,
        systemId: String?,
        rules: BalanceConfig.WarpBeaconRules
    ): Boolean = beaconOf(state, systemId)?.isOperational(rules.operationalIntegrityFloor) == true

    /** Рабочий коридор двух варп-маяков между двумя разными системами. */
    fun isDualCorridorActive(
        state: GameState,
        fromSystemId: String?,
        toSystemId: String?,
        rules: BalanceConfig.WarpBeaconRules = state.balanceConfig.warpBeacons
    ): Boolean {
        if (fromSystemId == null || toSystemId == null) return false
        if (fromSystemId == toSystemId) return false
        return isOperational(state, fromSystemId, rules) && isOperational(state, toSystemId, rules)
    }

    /**
     * Коэффициент времени межсистемного перелёта.
     *
     * Возвращает [BalanceConfig.WarpBeaconRules.travelTimeFactor] только тогда,
     * когда рабочие маяки есть в обеих системах и системы различаются. Во всех
     * остальных случаях — `1.0` (маяк не мгновенные врата).
     */
    fun travelTimeFactor(
        state: GameState,
        fromSystemId: String?,
        toSystemId: String?,
        rules: BalanceConfig.WarpBeaconRules
    ): Double {
        if (!isDualCorridorActive(state, fromSystemId, toSystemId, rules)) return 1.0
        return rules.travelTimeFactor.takeIf { it.isFinite() && it > 0.0 && it < 1.0 } ?: 1.0
    }

    /** Есть ли в системе маяк, построенный игроком [ownerId]. */
    fun ownedBeaconOf(state: GameState, systemId: String, ownerId: String): WarpBeaconState? =
        state.warpBeacons[systemId]?.takeIf { it.ownerId == ownerId }

    /**
     * Построить варп-маяк в системе колонии [planetId].
     *
     * Проверки: колония своя, свободная система (нет маяка), ШТАБ планеты не ниже
     * [BalanceConfig.WarpBeaconRules.requiredHqLevel], на складе хватает ресурсов.
     */
    fun build(
        state: GameState,
        planetId: String,
        now: Long,
        rules: BalanceConfig.WarpBeaconRules
    ): GameState {
        val planet = state.planets.firstOrNull { it.id == planetId }
        if (planet == null || planet.ownerId != state.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "Колония не найдена или не принадлежит игроку")
        }
        val existing = state.warpBeacons[planet.systemId]
        if (existing != null && existing.ownerId == state.player.id) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "В этой системе уже есть ваш варп-маяк")
        }
        if (existing != null) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "В системе уже стоит маяк другой державы")
        }
        if (planet.hqLevel < rules.requiredHqLevel) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Для варп-маяка нужен ШТАБ ур. ${rules.requiredHqLevel} (сейчас ${planet.hqLevel})"
            )
        }
        val cost = buildCost(rules)
        if (!planet.resources.covers(cost)) {
            throw GameException(GameErrorCode.INSUFFICIENT_RESOURCES, "Не хватает ресурсов на складе колонии")
        }
        val beacon = WarpBeaconState(
            systemId = planet.systemId,
            ownerId = state.player.id,
            integrity = rules.maxIntegrity.coerceAtLeast(1),
            active = true,
            builtAtMs = now
        )
        return state
            .replaceWarpPlanet(planet.copy(resources = (planet.resources - cost).nonNegative()))
            .copy(warpBeacons = state.warpBeacons + (planet.systemId to beacon))
    }

    /**
     * Отремонтировать повреждённый маяк системы колонии [planetId] со склада
     * этой колонии. Ремонт восстанавливает [BalanceConfig.WarpBeaconRules.repairIntegrity].
     */
    fun repair(
        state: GameState,
        planetId: String,
        rules: BalanceConfig.WarpBeaconRules
    ): GameState {
        val planet = state.planets.firstOrNull { it.id == planetId }
        if (planet == null || planet.ownerId != state.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "Колония не найдена или не принадлежит игроку")
        }
        val beacon = state.warpBeacons[planet.systemId]
        if (beacon == null || beacon.ownerId != state.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "В этой системе нет вашего варп-маяка")
        }
        val max = rules.maxIntegrity.coerceAtLeast(1)
        if (beacon.integrity >= max) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Маяк уже цел (100%)")
        }
        val cost = repairCost(rules)
        if (!planet.resources.covers(cost)) {
            throw GameException(GameErrorCode.INSUFFICIENT_RESOURCES, "Не хватает ресурсов на ремонт маяка")
        }
        val repaired = beacon.copy(
            integrity = (beacon.integrity + rules.repairIntegrity.coerceAtLeast(1)).coerceAtMost(max),
            active = true
        )
        return state
            .replaceWarpPlanet(planet.copy(resources = (planet.resources - cost).nonNegative()))
            .copy(warpBeacons = state.warpBeacons + (planet.systemId to repaired))
    }

    /**
     * Повреждение маяка при прорыве обороны системы.
     *
     * Урон детерминирован и не обнуляет маяк: целостность падает на
     * [BalanceConfig.WarpBeaconRules.raidDamage]. Починка — отдельное действие.
     */
    fun damage(
        state: GameState,
        systemId: String?,
        rules: BalanceConfig.WarpBeaconRules
    ): GameState {
        if (systemId == null) return state
        val beacon = state.warpBeacons[systemId] ?: return state
        val minIntegrity = 1
        val next = (beacon.integrity - rules.raidDamage.coerceAtLeast(1))
            .coerceAtLeast(minIntegrity)
            .coerceAtMost(rules.maxIntegrity.coerceAtLeast(1))
        if (next == beacon.integrity) return state
        return state.copy(warpBeacons = state.warpBeacons + (systemId to beacon.copy(integrity = next)))
    }

    /** Текст статуса маяка для HUD: «НЕ ПОСТРОЕН», «АКТИВЕН −38%», «ПОВРЕЖДЁН 30%». */
    fun statusLabel(
        beacon: WarpBeaconState?,
        rules: BalanceConfig.WarpBeaconRules
    ): String {
        if (beacon == null) return "НЕ ПОСТРОЕН"
        if (!beacon.active) return "ОТКЛЮЧЁН"
        if (beacon.isOperational(rules.operationalIntegrityFloor)) {
            val percent = Math.round((1.0 - rules.travelTimeFactor) * 100.0).toInt()
            return "АКТИВЕН −$percent%"
        }
        return "ПОВРЕЖДЁН ${beacon.integrity}%"
    }

    /** Локальная замена планеты без обращения к GameState.replacePlanet. */
    private fun GameState.replaceWarpPlanet(planet: Planet): GameState =
        copy(planets = planets.map { if (it.id == planet.id) planet else it })
}
