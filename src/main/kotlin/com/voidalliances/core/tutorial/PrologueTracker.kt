package com.voidalliances.core.tutorial

import com.voidalliances.core.balance.PrologueRules
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet

/** Статус одного шага: условие выполнено и/или награда уже забрана. */
data class PrologueStepStatus(
    val step: PrologueRules.Step,
    val done: Boolean,
    val claimed: Boolean
) {
    /** Награду можно забрать: шаг выполнен и ещё не собран. */
    val claimable: Boolean get() = done && !claimed
}

/**
 * Снимок трекера пролога для HUD и диалога.
 *
 * Считается только из [GameState], поэтому одинаковый сейв всегда даёт
 * одинаковый прогресс и награды нельзя «потерять» при перезапуске.
 */
data class PrologueTrackerStatus(
    val steps: List<PrologueStepStatus>,
    val dismissed: Boolean
) {
    val total: Int get() = steps.size
    val claimedCount: Int get() = steps.count { it.claimed }
    val doneCount: Int get() = steps.count { it.done }
    val hasClaimable: Boolean get() = steps.any { it.claimable }
    val allClaimed: Boolean get() = steps.isNotEmpty() && steps.all { it.claimed }
    val fraction: Float get() = if (total == 0) 1f else (claimedCount.toFloat() / total).coerceIn(0f, 1f)

    /** Чип пролога виден, пока награды не собраны и пролог не скрыт. */
    val visible: Boolean get() = !dismissed && !allClaimed
}

/**
 * Чистые правила 7-шагового пролога-трекера.
 *
 * Шаги вычисляются из фактического состояния мира: старые сейвы автоматически
 * получают прогресс без миграций и без новых команд. Никакого времени и
 * случайности внутри — только детерминированные проверки.
 */
object PrologueTracker {

    /**
     * Стартовое число кораблей игрока в сиде ([com.voidalliances.core.server.GameStateSeed]).
     * Шаг «первый корабль» закрывается, когда кораблей становится больше.
     */
    const val STARTING_FLEET_UNITS = 8

    private val MINE_TYPES = setOf(
        BuildingType.METAL_MINE,
        BuildingType.GAS_EXTRACTOR,
        BuildingType.CRYSTAL_SYNTHESIZER
    )

    fun status(state: GameState): PrologueTrackerStatus {
        val rules = state.balanceConfig.prologue
        val claimed = state.player.claimedPrologueSteps
        return PrologueTrackerStatus(
            steps = rules.steps.map { rule ->
                PrologueStepStatus(
                    step = rule,
                    done = stepDone(state, rule.id),
                    claimed = rule.id in claimed
                )
            },
            dismissed = state.player.prologueDismissed
        )
    }

    /** Выполнен ли шаг [stepId] в текущем состоянии. Неизвестный id — `false`. */
    fun stepDone(state: GameState, stepId: String): Boolean {
        val owned = ownedPlanets(state)
        return when (stepId) {
            "mine_upgrade" -> owned.any { planet ->
                planet.slots.any { it.type in MINE_TYPES && it.level >= 2 }
            }
            "shipyard_built" -> owned.any { planet ->
                planet.slots.any { it.type == BuildingType.SHIPYARD && it.level >= 1 }
            }
            "barracks_marines" -> owned.any { planet ->
                planet.slots.any { it.type == BuildingType.BARRACKS && it.level >= 1 }
            } && troopUnits(state) >= 5
            "first_ship" -> shipUnits(state) > STARTING_FLEET_UNITS
            "research_started" -> state.techTree.research != null || state.techTree.completed.isNotEmpty()
            // Шаг 6 не откатывается после возврата флота: хватает СВОЕГО флота в полёте
            // ИЛИ отметки сервера, что игрок уже отправлял хотя бы один вылет.
            "expedition_sent" -> state.fleets.any { it.ownerId == state.player.id } ||
                state.player.hasDispatchedFleet
            "hq_upgrade" -> owned.any { it.hqLevel >= 2 } ||
                state.contracts.standings.any { it.completed > 0 }
            else -> false
        }
    }

    private fun ownedPlanets(state: GameState): List<Planet> =
        state.planets.filter { it.ownerId == state.player.id }

    private fun troopUnits(state: GameState): Int =
        ownedPlanets(state).sumOf { planet -> planet.garrison.values.sumOf { it.coerceAtLeast(0) } } +
            state.fleets
                .filter { it.ownerId == state.player.id }
                .sumOf { mission -> mission.troops.values.sumOf { it.coerceAtLeast(0) } }

    private fun shipUnits(state: GameState): Int {
        val owned = ownedPlanets(state)
        val ownedIds = owned.mapTo(HashSet()) { it.id }
        val stationed = owned.sumOf { planet -> planet.stationedFleet.values.sumOf { it.coerceAtLeast(0) } }
        val embarked = state.flagshipLoads
            .filter { it.planetId in ownedIds }
            .sumOf { load -> load.escorts.values.sumOf { it.coerceAtLeast(0) } }
        val inFlight = state.fleets
            .filter { it.ownerId == state.player.id }
            .sumOf { mission -> mission.ships.values.sumOf { it.coerceAtLeast(0) } }
        return stationed + embarked + inFlight
    }
}
