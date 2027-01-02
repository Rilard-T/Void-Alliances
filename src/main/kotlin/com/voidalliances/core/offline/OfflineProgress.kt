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
    /** Сколько реального времени игрок отсутствовал. */
    val elapsedMs: Long = 0L,
    /** Сколько из этого времени реально догнано (потолок `maxCatchUpMs`). */
    val caughtUpMs: Long = 0L,
    /** На сколько чанков разбит догон. */
    val chunks: Int = 0,
    val metalGained: Double = 0.0,
    val gasGained: Double = 0.0,
    val crystalsGained: Double = 0.0,
    /** Прирост voidCores за время отсутствия (только положительный). */
    val voidCoresGained: Long = 0L,
    /** Завершённые стройки/апгрейды за время отсутствия. */
    val buildingsCompleted: Int = 0,
    /** Краткие подписи завершённых строек: «МЕТАЛЛОШАХТА УР.2». */
    val buildingHighlights: List<String> = emptyList(),
    val shipsBuilt: Int = 0,
    val troopsBuilt: Int = 0,
    /** Завершённые миссии флота (транспорт, переброска, колонизация, разведка, рейды). */
    val missionsCompleted: Int = 0,
    /** Краткие подписи миссий: «ТРАНСПОРТ ВЫПОЛНЕН ×2». */
    val missionHighlights: List<String> = emptyList(),
    /** Новые записи журнала (включая налёты). */
    val events: Int = 0,
    val raids: Int = 0,
    /** Налёты, отбитые обороной колонии. */
    val raidsRepelled: Int = 0,
    /** Налёты, прорвавшие оборону и унёсшие часть склада. */
    val raidsBreached: Int = 0,
    /** Потери склада от налётов (положительные числа). */
    val metalLost: Double = 0.0,
    val gasLost: Double = 0.0,
    val crystalsLost: Double = 0.0,
    /** [V71b] Налёты и штурмы ИИ-альянсов за время отсутствия. */
    val aiRaids: Int = 0,
    /** [V71b] Число внешних колоний, потерянных в офлайне. */
    val coloniesLost: Int = 0,
    /** [V71b] Названия потерянных колоний для сводки «Пока вас не было». */
    val lostColonyNames: List<String> = emptyList(),
    /** [V71b] Краткие строки офлайн-налётов и штурмов для сводки. */
    val raidHighlights: List<String> = emptyList(),
) {
    val hasChanges: Boolean
        get() = elapsedMs > 0L && (
            metalGained > 0.0 || gasGained > 0.0 || crystalsGained > 0.0 ||
                voidCoresGained > 0L || buildingsCompleted > 0 || shipsBuilt > 0 || troopsBuilt > 0 ||
                missionsCompleted > 0 || events > 0 || raids > 0 || aiRaids > 0 || coloniesLost > 0 ||
                metalLost > 0.0 || gasLost > 0.0 || crystalsLost > 0.0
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

    /** События журнала, означающие завершение миссии флота. */
    private val MISSION_COMPLETION_KINDS = setOf(
        EmpireEventKind.TRANSPORT_COMPLETED,
        EmpireEventKind.DEPLOY_COMPLETED,
        EmpireEventKind.COLONIZATION_COMPLETED,
        EmpireEventKind.SPY_COMPLETED,
        EmpireEventKind.ANOMALY_RAIDED,
        EmpireEventKind.ANOMALY_FAILED,
    )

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
        caughtUpMs: Long = elapsedMs,
    ): OfflineSummary {
        val playerId = before.player.id
        val planetsBefore = before.planets.filter { it.ownerId == playerId }.associateBy { it.id }
        val planetsAfter = after.planets.filter { it.ownerId == playerId }.associateBy { it.id }
        val newEvents = after.empireEvents
            .drop(before.empireEvents.size.coerceAtMost(after.empireEvents.size))
        val events = newEvents.size
        val raidEvents = newEvents.filter {
            it.kind == EmpireEventKind.PIRATE_RAID || it.kind == EmpireEventKind.AI_RAID
        }
        val aiRaids = raidEvents.count { it.kind == EmpireEventKind.AI_RAID }
        val raids = raidEvents.size
        val lostColonyNames = planetsBefore.values
            .filter { it.id !in planetsAfter }
            .sortedBy { it.name }
            .map { it.name.uppercase() }
        val coloniesLost = lostColonyNames.size
        val raidHighlights = raidEvents
            .map { it.title }
            .filter { it.isNotBlank() }
            .distinct()
            .take(4)
        // Реальный расход склада за офлайн — только налёты. Срез склада о кап
        // или миграция старого сейва не должны показываться как «−X CRY».
        val hasRealLoss = raids > 0 || coloniesLost > 0
        var metal = 0.0
        var gas = 0.0
        var crystals = 0.0
        var metalLost = 0.0
        var gasLost = 0.0
        var crystalsLost = 0.0
        planetsBefore.forEach { (id, old) ->
            val now = planetsAfter[id] ?: return@forEach
            val metalDelta = now.resources.metal - old.resources.metal
            val gasDelta = now.resources.gas - old.resources.gas
            val crystalsDelta = now.resources.crystals - old.resources.crystals
            metal += metalDelta.coerceAtLeast(0.0)
            gas += gasDelta.coerceAtLeast(0.0)
            crystals += crystalsDelta.coerceAtLeast(0.0)
            if (hasRealLoss) {
                metalLost += (-metalDelta).coerceAtLeast(0.0)
                gasLost += (-gasDelta).coerceAtLeast(0.0)
                crystalsLost += (-crystalsDelta).coerceAtLeast(0.0)
            }
        }
        var buildings = 0
        val buildingHighlights = mutableListOf<String>()
        planetsBefore.values.forEach { old ->
            val now = planetsAfter[old.id] ?: return@forEach
            old.slots.forEach { slot ->
                val built = now.slot(slot.slotId) ?: return@forEach
                if (built.level > slot.level) {
                    buildings++
                    val name = built.type?.displayName ?: "СЛОТ ${slot.slotId + 1}"
                    val label = "${name.uppercase()} УР.${built.level}"
                    if (label !in buildingHighlights) buildingHighlights += label
                }
            }
        }
        // [V62e-7a] Считаем только реально завершённые заказы верфи: разница
        // `stationedFleet` включала возвращающиеся миссии и показывала общий
        // размер империи вместо числа построенных за офлайн кораблей.
        val ships = planetsBefore.values.sumOf { old ->
            val now = planetsAfter[old.id] ?: return@sumOf 0
            old.shipBuildQueue.sumOf { order ->
                val stillPending = now.shipBuildQueue.any { it.orderId == order.orderId }
                if (order.completesAt <= after.serverTimestamp && !stillPending) {
                    order.remainingCount.coerceAtLeast(0)
                } else {
                    0
                }
            }
        }
        val troops = planetsBefore.values.sumOf { old ->
            val now = planetsAfter[old.id] ?: return@sumOf 0
            now.garrison.entries.sumOf { (troop, count) ->
                (count - old.garrison.getOrDefault(troop, 0)).coerceAtLeast(0)
            }
        }
        val raidsRepelled = raidEvents.count { it.title.contains("ОТРАЖ") }
        val raidsBreached = raids - raidsRepelled
        val missionEvents = newEvents.filter { it.kind in MISSION_COMPLETION_KINDS }
        val missionHighlights = missionEvents
            .groupingBy { it.kind.displayName }
            .eachCount()
            .map { (kind, count) -> if (count > 1) "$kind ×$count" else kind }
        val voidCores = (after.player.voidCores - before.player.voidCores).coerceAtLeast(0L)
        return OfflineSummary(
            elapsedMs = elapsedMs,
            caughtUpMs = caughtUpMs.coerceIn(0L, elapsedMs.coerceAtLeast(0L)),
            chunks = chunks,
            metalGained = metal,
            gasGained = gas,
            crystalsGained = crystals,
            voidCoresGained = voidCores,
            buildingsCompleted = buildings,
            buildingHighlights = buildingHighlights,
            shipsBuilt = ships,
            troopsBuilt = troops,
            missionsCompleted = missionEvents.size,
            missionHighlights = missionHighlights,
            events = events,
            raids = raids,
            raidsRepelled = raidsRepelled,
            raidsBreached = raidsBreached,
            metalLost = metalLost,
            gasLost = gasLost,
            crystalsLost = crystalsLost,
            aiRaids = aiRaids,
            coloniesLost = coloniesLost,
            lostColonyNames = lostColonyNames,
            raidHighlights = raidHighlights,
        )
    }

    /** Суммарный склад игрока (для тестов и UI-сводки). */
    fun stock(planets: List<Planet>, playerId: String): Resources =
        planets.filter { it.ownerId == playerId }.fold(Resources()) { acc, planet ->
            acc + planet.resources.copy(serverTimestamp = 0L)
        }
}
