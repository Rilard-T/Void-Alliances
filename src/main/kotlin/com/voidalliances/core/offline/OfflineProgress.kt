package com.voidalliances.core.offline

import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import kotlinx.serialization.Serializable

/**
 * Структурированная сводка офлайн-догона для журнала/HUD.
 *
 * Все поля имеют безопасные дефолты для обратной совместимости сохранений.
 */
@Serializable
data class OfflineSummary(
    /** Сколько игрового времени сервер догнал. */
    val elapsedMs: Long = 0L,
    /** На сколько чанков разбит догон. */
    val chunks: Int = 0,
    val metalGained: Double = 0.0,
    val gasGained: Double = 0.0,
    val crystalsGained: Double = 0.0,
    /** Завершённые стройки/апгрейды за время отсутствия. */
    val buildingsCompleted: Int = 0,
    val shipsBuilt: Int = 0,
    val troopsBuilt: Int = 0,
    /** Новые записи журнала (включая налёты). */
    val events: Int = 0,
    val raids: Int = 0,
    /** Потери склада от налётов (положительные числа). */
    val metalLost: Double = 0.0,
    val gasLost: Double = 0.0,
    val crystalsLost: Double = 0.0,
) {
    val hasChanges: Boolean
        get() = elapsedMs > 0L && (
            metalGained > 0.0 || gasGained > 0.0 || crystalsGained > 0.0 ||
                buildingsCompleted > 0 || shipsBuilt > 0 || troopsBuilt > 0 ||
                events > 0 || raids > 0 || metalLost > 0.0 || gasLost > 0.0 || crystalsLost > 0.0
            )
}

/**
 * Чистый офлайн-догон времени чанками.
 *
 * Сервер не проматывает 8 часов одним `dt`: `advance` ограничивает реальную
 * дельту потолком [com.voidalliances.core.balance.BalanceConfig.OfflineRules.chunkMs],
 * поэтому догон режется на чанки и применяется последовательно. Детерминизм
 * сохраняется: чанк — чистая функция времени, без `Math.random()`.
 */
object OfflineProgress {

    /** Один расчётный чанк догона. */
    data class Chunk(val fromMs: Long, val toMs: Long) {
        val durationMs: Long
            get() = toMs - fromMs
    }

    /**
     * Режет интервал `[fromMs, toMs]` на чанки не длиннее [chunkMs].
     *
     * Возвращает пустой список, если догонять нечего (часы назад, нулевой
     * интервал или некорректный размер чанка); сервер не откатывает время.
     */
    fun chunks(fromMs: Long, toMs: Long, chunkMs: Long): List<Chunk> {
        if (chunkMs <= 0L || toMs <= fromMs) return emptyList()
        val result = ArrayList<Chunk>()
        var cursor = fromMs
        while (cursor < toMs) {
            val next = minOf(cursor + chunkMs, toMs)
            result += Chunk(fromMs = cursor, toMs = next)
            cursor = next
        }
        return result
    }

    /**
     * Сводка изменений между состоянием до и после догона.
     *
     * Считается только по планетам игрока: добыча/стройки/потери склада.
     */
    fun summarize(
        before: GameState,
        after: GameState,
        elapsedMs: Long,
        chunks: Int,
    ): OfflineSummary {
        val playerId = before.player.id
        val planetsBefore = before.planets.filter { it.ownerId == playerId }.associateBy { it.id }
        val planetsAfter = after.planets.filter { it.ownerId == playerId }.associateBy { it.id }
        var metal = 0.0
        var gas = 0.0
        var crystals = 0.0
        var metalLost = 0.0
        var gasLost = 0.0
        var crystalsLost = 0.0
        planetsBefore.forEach { (id, old) ->
            val now = planetsAfter[id] ?: return@forEach
            metal += (now.resources.metal - old.resources.metal).coerceAtLeast(0.0)
            gas += (now.resources.gas - old.resources.gas).coerceAtLeast(0.0)
            crystals += (now.resources.crystals - old.resources.crystals).coerceAtLeast(0.0)
            metalLost += (old.resources.metal - now.resources.metal).coerceAtLeast(0.0)
            gasLost += (old.resources.gas - now.resources.gas).coerceAtLeast(0.0)
            crystalsLost += (old.resources.crystals - now.resources.crystals).coerceAtLeast(0.0)
        }
        val buildings = planetsBefore.values.sumOf { old ->
            val now = planetsAfter[old.id] ?: return@sumOf 0
            old.slots.count { slot ->
                ((now.slot(slot.slotId)?.level ?: 0) > slot.level)
            }
        }
        val ships = planetsBefore.values.sumOf { old ->
            val now = planetsAfter[old.id] ?: return@sumOf 0
            now.stationedFleet.entries.sumOf { (ship, count) ->
                (count - old.stationedFleet.getOrDefault(ship, 0)).coerceAtLeast(0)
            }
        }
        val troops = planetsBefore.values.sumOf { old ->
            val now = planetsAfter[old.id] ?: return@sumOf 0
            now.garrison.entries.sumOf { (troop, count) ->
                (count - old.garrison.getOrDefault(troop, 0)).coerceAtLeast(0)
            }
        }
        val events = (after.empireEvents.size - before.empireEvents.size).coerceAtLeast(0)
        val raids = after.empireEvents
            .drop(before.empireEvents.size.coerceAtMost(after.empireEvents.size))
            .count { it.kind == EmpireEventKind.PIRATE_RAID }
        return OfflineSummary(
            elapsedMs = elapsedMs,
            chunks = chunks,
            metalGained = metal,
            gasGained = gas,
            crystalsGained = crystals,
            buildingsCompleted = buildings,
            shipsBuilt = ships,
            troopsBuilt = troops,
            events = events,
            raids = raids,
            metalLost = metalLost,
            gasLost = gasLost,
            crystalsLost = crystalsLost,
        )
    }

    /** Суммарный склад игрока (для тестов и UI-сводки). */
    fun stock(planets: List<Planet>, playerId: String): Resources =
        planets.filter { it.ownerId == playerId }.fold(Resources()) { acc, planet ->
            acc + planet.resources.copy(serverTimestamp = 0L)
        }
}
