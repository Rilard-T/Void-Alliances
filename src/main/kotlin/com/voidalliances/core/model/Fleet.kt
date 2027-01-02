package com.voidalliances.core.model

import com.voidalliances.core.balance.BalanceConfig
import kotlinx.serialization.Serializable

/** Назначение флота. */
@Serializable
enum class MissionType(val displayName: String) {
    ATTACK("Атака"),
    TRANSPORT("Транспорт"),
    DEPLOY("Переброска"),
    COLONIZE("Колонизация"),
    SPY("Разведка")
}

/** Жизненный цикл миссии. */
@Serializable
enum class MissionStatus {
    IN_TRANSIT,
    ARRIVED,
    RETURNING
}

/**
 * Правила жизненного цикла миссий, общие для сервера, UI и тестов.
 *
 * Флот не «схлопывается» в момент прибытия: он сначала отрабатывает
 * процедуру на орбите ([orbitProcedureMs]), затем исход применяется
 * автоматически, а выжившие возвращаются по своему таймеру.
 */
object MissionRules {

    /**
     * Длительность процедуры на орбите по типу миссии. Значения совпадают с
     * дефолтами [BalanceConfig]: атака/колонизация — 30 с, транспорт/аномалии — 20 с,
     * разведка и переброска — 15 с.
     */
    fun orbitProcedureMs(type: MissionType): Long = BalanceConfig.default().missions.orbitMs(type)

    /**
     * Длительность процедуры для конкретной миссии (на аномалиях — [BalanceConfig.MissionRulesConfig.anomalyOrbitMs]).
     */
    fun orbitProcedureMs(mission: FleetMission): Long =
        orbitProcedureMs(mission, BalanceConfig.default())

    /**
     * Версия с настраиваемым балансом: DEV-консоль может менять тайминги
     * миссий и SPY без перезапуска матча.
     */
    fun orbitProcedureMs(type: MissionType, config: BalanceConfig): Long =
        config.missions.orbitMs(type)

    fun orbitProcedureMs(mission: FleetMission, config: BalanceConfig): Long =
        if (mission.targetAnomalyId != null) config.missions.anomalyOrbitMs
        else config.missions.orbitMs(mission.missionType)

    /**
     * Флагман обязателен для боя: без авианосца флот не начинает штурм.
     * Авианосец — единственный корпус, который ведёт бой из тыла и держит мостик.
     */
    const val FLAGSHIP_HULL_NAME = "CARRIER"

    /** Может ли этот набор кораблей начать бой (нужен хотя бы один авианосец). */
    fun hasFlagship(ships: Map<ShipType, Int>): Boolean =
        ships.any { (ship, count) -> count > 0 && ship.hull == ShipClass.CARRIER }

    /** Вес одной единицы десанта в трюме (совпадает с проверкой сервера). */
    fun troopWeight(troop: TroopType): Int = when (troop) {
        TroopType.INFANTRY -> 1
        TroopType.MECH -> 4
        TroopType.SIEGE_TANK -> 10
    }

    /** Сколько единиц десанта [troop] влезает в остаток вместимости [capacity]. */
    fun troopsThatFit(troop: TroopType, capacity: Int): Int =
        if (capacity <= 0) 0 else capacity / troopWeight(troop).coerceAtLeast(1)
}

/**
 * Куда летит флот: на планету или на PvE-аномалию.
 * В миссии заполнено ровно одно из полей — `targetPlanetId` или `targetAnomalyId`.
 */
@Serializable
enum class MissionTargetKind {
    PLANET,
    ANOMALY
}

/**
 * Флот в пути или прибывший в точку назначения.
 *
 * Тайминги хранятся в UTC-мс. Клиент отображает прогресс по формуле
 * `(now - departureTime) / (arrivalTime - departureTime)`, но не может
 * изменить статус: его выставляет только сервер.
 *
 * @property cargo ресурсы на борту; при старте списываются с планеты-источника,
 *   а при возвращении домой начисляются обратно.
 * @property status при достижении arrivalTime сервер переводит IN_TRANSIT -> ARRIVED,
 *   для боевых миссий бой считается сразу, а выжившие уходят в RETURNING.
 * @property targetPlanetId планета-цель; `null` для рейда на аномалию.
 * @property targetAnomalyId PvE-аномалия; `null` для полёта на планету.
 */
@Serializable
data class FleetMission(
    val missionId: String,
    val ownerId: String,
    val originPlanetId: String,
    val targetPlanetId: String? = null,
    val missionType: MissionType,
    val ships: Map<ShipType, Int> = emptyMap(),
    val troops: Map<TroopType, Int> = emptyMap(),
    val cargo: Resources = Resources(),
    val departureTime: Long,
    val arrivalTime: Long,
    val status: MissionStatus = MissionStatus.IN_TRANSIT,
    val targetAnomalyId: String? = null,
    /** Читаемое имя цели (планета или аномалия) для HUD/журнала, чтобы не терять название после удаления аномалии. */
    val targetName: String? = null,
    /**
     * Начало процедуры на орбите цели (равно моменту прибытия).
     * Пока [orbitEndsAt] не наступил, флот висит на орбите и ничего не
     * разрешает: 3D-карта успевает отрисовать заход на орбиту и работу.
     */
    val orbitStartedAt: Long = 0L,
    /** Конец процедуры на орбите; после него исход считается автоматически. */
    val orbitEndsAt: Long = 0L,
    /**
     * ID целевой системы миссии (сохраняется на момент старта, чтобы обратный
     * межсистемный маршрут после зачистки аномалии входил через границу системы).
     */
    val targetSystemId: String? = null,
    /**
     * Пиратская цитадель в межзвёздном пространстве (штурм). Заполнено ровно
     * одно из полей цели: планета, аномалия или цитадель. `null` — безопасный
     * дефолт для старых сейвов и обычных миссий.
     */
    val targetCitadelId: String? = null,
    /**
     * [V71a] Объём `GAS`, списанный на межзвёздный вылет (для 50% возврата при
     * отмене миссии в первой фазе до варп-прыжка). `0.0` — дефолт для старых сейвов.
     */
    val fuelGasSpent: Double = 0.0
) {
    /** Оставшееся время полёта в секундах (0, если уже прибыл). */
    fun remainingSeconds(now: Long): Long =
        ((arrivalTime - now) / 1000L).coerceAtLeast(0L)

    /** Оставшееся время процедуры на орбите (0, если процедура завершена). */
    fun orbitRemainingSeconds(now: Long): Long =
        if (status != MissionStatus.ARRIVED) 0L
        else ((orbitEndsAt - now) / 1000L).coerceAtLeast(0L)

    /** Есть ли в составе флота десант для фазы GROUND ASSAULT (захват планеты). */
    val hasGroundAssaultForce: Boolean
        get() = troops.values.sum() > 0

    /** Доля процедуры на орбите 0..1 (для анимации вращения вокруг планеты). */
    fun orbitProgress(now: Long): Double {
        if (orbitEndsAt <= orbitStartedAt) return 1.0
        return ((now - orbitStartedAt).toDouble() / (orbitEndsAt - orbitStartedAt).toDouble()).coerceIn(0.0, 1.0)
    }

    val targetKind: MissionTargetKind
        get() = if (targetAnomalyId != null || targetCitadelId != null) MissionTargetKind.ANOMALY
            else MissionTargetKind.PLANET

    /** id цели без привязки к её типу — для логов и UI. */
    val targetId: String
        get() = targetAnomalyId ?: targetCitadelId ?: targetPlanetId.orEmpty()
}
