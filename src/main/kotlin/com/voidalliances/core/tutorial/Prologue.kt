package com.voidalliances.core.tutorial

import com.voidalliances.core.model.GameState
import kotlinx.serialization.Serializable

/**
 * Шаг необязательного пролога-обучения в начальной системе.
 *
 * Пролог нелинейный и не блокирует игру: шаги можно выполнять в любом
 * порядке, пропускать или отключать подсказки целиком. Ни одна механика не
 * заперта за «обязательным линейным прологом» — подсказка лишь описывает
 * механику и отмечает прогресс.
 */
@Serializable
enum class PrologueStep(val displayName: String, val hint: String, val detail: String) {
    SYSTEM_MAP(
        displayName = "КАРТА СИСТЕМЫ",
        hint = "ОСМОТРИ СИСТЕМУ",
        detail = "Проведи пальцем по карте, тапни планету или сигнал — время полёта считается по координатам."
    ),
    PLANET_STOCK(
        displayName = "СКЛАД ПЛАНЕТЫ",
        hint = "ОТКРОЙ СВОЙ СКЛАД",
        detail = "Склад локальный: стройка, верфь, казарма и оборона платят с него, а не из общего котла."
    ),
    BUILDING(
        displayName = "СТРОЙКА",
        hint = "УЛУЧШИ ЗДАНИЕ",
        detail = "Выбери пустой слот или шахту и оплати стройку со склада этой планеты."
    ),
    SHIPYARD(
        displayName = "ВЕРФЬ",
        hint = "ПОСТРОЙ КОРАБЛЬ",
        detail = "Верфь ставит корабли в очередь; они появятся на планете по таймеру."
    ),
    TROOPS(
        displayName = "КАЗАРМА",
        hint = "НАЙМИ ДЕСАНТ",
        detail = "Казарма пополняет гарнизон планеты — гарнизон защищает колонию при налёте."
    ),
    MISSION(
        displayName = "МИССИЯ",
        hint = "ОТПРАВЬ ФЛОТ",
        detail = "Выбери цель, флагман и десант; флот летит по карте и возвращается домой."
    ),
    SIGNAL(
        displayName = "СИГНАЛ",
        hint = "НАЙДИ СИГНАЛ",
        detail = "Сканер ищет сигналы, рейд на аномалию даёт ресурсы и VC (премиум-валюту)."
    ),
    DEFENSE(
        displayName = "ОБОРОНА",
        hint = "ПОСТРОЙ ОБОРОНУ",
        detail = "Орбитальные турели снижают потери от налётов и вывоз трофеев."
    ),
    ALLIANCE(
        displayName = "АЛЬЯНС",
        hint = "ВСТУПИ В АЛЬЯНС",
        detail = "Альянс даёт общий чат, поддержку союзников и бонус к обороне."
    );

    companion object {
        /** Естественный порядок подсказок, но не жёсткая цепочка. */
        val ordered: List<PrologueStep> get() = entries
    }
}

/**
 * Прогресс пролога в [GameState].
 *
 * Поля имеют безопасные дефолты, поэтому старые сейвы читаются как «пролог
 * ещё не начинался», а [completed] можно заполнять в любом порядке.
 */
@Serializable
data class PrologueProgress(
    val completed: Set<PrologueStep> = emptySet(),
    /** Игрок отключил подсказки: шаги больше не показываются и не пишутся. */
    val dismissed: Boolean = false,
    val startedAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val isComplete: Boolean get() = completed.size >= PrologueStep.entries.size

    /** Следующая подсказка; `null` — пролог пройден или отключён. */
    val nextHint: PrologueStep?
        get() = if (dismissed || isComplete) null
        else PrologueStep.entries.firstOrNull { it !in completed }
}

/**
 * Чистые правила пролога: отметка шагов и определение прогресса по
 * фактическим изменениям состояния (действия игрока), без UI и без таймеров.
 */
object Prologue {

    /** Отмечает шаг; повторный вызов идемпотентен, порядок не важен. */
    fun mark(progress: PrologueProgress, step: PrologueStep, now: Long): PrologueProgress {
        if (progress.dismissed || step in progress.completed) return progress
        return progress.copy(
            completed = progress.completed + step,
            startedAt = if (progress.startedAt == 0L) now else progress.startedAt,
            updatedAt = now
        )
    }

    /**
     * Шаги, которые закрылись между [before] и [after].
     *
     * Сравнение по фактам, а не по командам: подходит и локальному серверу,
     * и настоящему бэкенду. Если пролог отключён, ничего не отмечаем.
     */
    fun detect(before: GameState, after: GameState): Set<PrologueStep> {
        if (after.prologue.dismissed || before === after) return emptySet()
        val steps = mutableSetOf<PrologueStep>()

        val ownedBefore = before.planets
            .filter { it.ownerId == before.player.id }
            .associateBy { it.id }
        after.planets.filter { it.ownerId == after.player.id }.forEach { planet ->
            val old = ownedBefore[planet.id] ?: return@forEach
            if (planet.slots.any { slot ->
                    slot.type != null && old.slots.firstOrNull { it.slotId == slot.slotId }
                        ?.let { previous ->
                            // Начало стройки (тип только что выбран/поставлена
                            // очередь) и её завершение (уровень вырос) — оба шага.
                            slot.level > previous.level ||
                                previous.type == null ||
                                (slot.upgradeCompletesAt != null && previous.upgradeCompletesAt == null)
                        } == true
                }
            ) {
                steps += PrologueStep.BUILDING
            }
            if (planet.shipBuildQueue.size > old.shipBuildQueue.size) steps += PrologueStep.SHIPYARD
            if (planet.troopBuildQueue.size > old.troopBuildQueue.size) steps += PrologueStep.TROOPS
            if (planet.orbitalDefenseBuildQueue.size > old.orbitalDefenseBuildQueue.size) {
                steps += PrologueStep.DEFENSE
            }
            // Обновление уровня обороны (завершённая стройка) тоже закрывает шаг.
            val orbitalBefore = old.slots.firstOrNull { it.isOrbitalSlot }?.level ?: 0
            val orbitalAfter = planet.slots.firstOrNull { it.isOrbitalSlot }?.level ?: 0
            if (orbitalAfter > orbitalBefore) steps += PrologueStep.DEFENSE
        }

        if (after.fleets.size > before.fleets.size) steps += PrologueStep.MISSION
        if (after.anomalies.size > before.anomalies.size) steps += PrologueStep.SIGNAL
        if (before.playerAlliance() == null && after.playerAlliance() != null) {
            steps += PrologueStep.ALLIANCE
        }
        return steps
    }
}
