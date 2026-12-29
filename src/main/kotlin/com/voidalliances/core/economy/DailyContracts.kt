package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.DailyContractBoard
import com.voidalliances.core.model.DailyTask
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Resources
import kotlin.math.roundToInt
import kotlin.random.Random

/** Результат успешного получения награды за задачу или серию дня. */
data class DailyClaimResult(
    val board: DailyContractBoard,
    val rewardResources: Resources,
    val rewardVoidCores: Int,
    val title: String
)

/**
 * Детерминированная логика ежедневных контрактов (Daily Contracts).
 *
 * Генерация использует только [kotlin.random.Random] с явным seed, полученным
 * из `worldSeed` и `dayIndex = nowMs / dayDurationMs` — никакого `Math.random()`.
 */
object DailyContracts {

    /** Сколько часов профильной добычи империи закладывается в награду задачи. */
    private const val REWARD_INCOME_HOURS = 2.0

    /** Сколько часов профильной добычи империи закладывается в дневной бонус серии. */
    private const val SERIES_REWARD_INCOME_HOURS = 3.0

    /** Потолок масштабирования относительно базовой награды по HQ (без инфляции). */
    private const val MAX_REWARD_SCALE = 40.0

    /** Абсолютный потолок награды по одному ресурсу за одну задачу. */
    private const val MAX_REWARD_PER_RESOURCE = 250_000.0

    /** Номер текущих UTC-суток для метки времени [nowMs]. */
    fun dayIndexFor(nowMs: Long, config: BalanceConfig = BalanceConfig()): Long {
        val duration = config.dailyContracts.dayDurationMs.coerceAtLeast(1L)
        return nowMs.coerceAtLeast(0L) / duration
    }

    /**
     * Гарантирует актуальную доску для текущих UTC-суток.
     *
     * Если доска уже соответствует [dayIndexFor] и не пуста, возвращается без
     * изменений. Иначе детерминированно генерируется свежий набор задач с
     * уникальными [DailyTaskKind], отфильтрованный по текущей стадии империи.
     */
    fun ensureCurrentDay(
        state: GameState,
        nowMs: Long,
        config: BalanceConfig = state.balanceConfig
    ): DailyContractBoard {
        val rules = config.dailyContracts
        val dayIndex = dayIndexFor(nowMs, config)
        val existing = state.dailyContractBoard
        if (existing.dayIndex == dayIndex && existing.tasks.isNotEmpty()) {
            return existing
        }

        val hqLevel = Contracts.empireHqLevel(state.planets, state.player.id)
        val eligibleKinds = eligibleTaskKinds(state, hqLevel)
        val seed = mixSeed(state.worldSeed, dayIndex)
        val rng = Random(seed)

        val shuffled = eligibleKinds.shuffled(rng)
        val taskCount = rules.tasksPerDay.coerceIn(1, shuffled.size)
        val selectedKinds = shuffled.take(taskCount)

        val hqMult = Contracts.hqVolumeMultiplier(hqLevel)
        val hourlyIncome = empireHourlyIncome(state, config)
        val draftTargets = selectedKinds.associateWith { kind -> targetFor(kind, hqLevel, rng) }

        // Награду в VC получают наиболее объёмные задачи дня (по умолчанию 2 из 4).
        val vcTaskCount = rules.vcTaskCount.coerceIn(0, selectedKinds.size)
        val vcKinds = selectedKinds
            .sortedWith(compareByDescending<DailyTaskKind> { draftTargets[it] ?: 1 }.thenBy { it.ordinal })
            .take(vcTaskCount)
            .toSet()

        val tasks = selectedKinds.map { kind ->
            val target = draftTargets[kind] ?: 1
            val variance = 0.90 + rng.nextInt(0, 26) / 100.0
            val reward = Resources(
                metal = scaledReward(rules.taskBaseMetal, hqMult, variance, hourlyIncome.metal, REWARD_INCOME_HOURS),
                gas = scaledReward(rules.taskBaseGas, hqMult, variance, hourlyIncome.gas, REWARD_INCOME_HOURS),
                crystals = scaledReward(rules.taskBaseCrystals, hqMult, variance, hourlyIncome.crystals, REWARD_INCOME_HOURS)
            )
            val rewardVc = if (kind in vcKinds) rules.taskVoidCores.coerceAtLeast(0) else 0
            DailyTask(
                id = "daily_${dayIndex}_${kind.name.lowercase()}",
                kind = kind,
                title = titleFor(kind),
                description = descriptionFor(kind, target),
                target = target,
                progress = 0,
                rewardResources = reward,
                rewardVoidCores = rewardVc,
                claimed = false
            )
        }

        val seriesResources = Resources(
            metal = scaledReward(rules.seriesBonusMetal, hqMult, 1.0, hourlyIncome.metal, SERIES_REWARD_INCOME_HOURS),
            gas = scaledReward(rules.seriesBonusGas, hqMult, 1.0, hourlyIncome.gas, SERIES_REWARD_INCOME_HOURS),
            crystals = scaledReward(rules.seriesBonusCrystals, hqMult, 1.0, hourlyIncome.crystals, SERIES_REWARD_INCOME_HOURS)
        )
        val threshold = rules.seriesThreshold.coerceIn(1, tasks.size)

        return DailyContractBoard(
            dayIndex = dayIndex,
            tasks = tasks,
            seriesThreshold = threshold,
            seriesBonusResources = seriesResources,
            seriesBonusVoidCores = rules.seriesBonusVoidCores.coerceAtLeast(0),
            seriesBonusClaimed = false
        )
    }

    /**
     * Засчитывает прогресс по всем незавершённым и незабранным задачам типа [kind].
     */
    fun recordProgress(
        board: DailyContractBoard,
        kind: DailyTaskKind,
        delta: Int = 1
    ): DailyContractBoard {
        if (delta <= 0 || board.tasks.isEmpty()) return board
        var changed = false
        val updated = board.tasks.map { task ->
            if (task.kind == kind && !task.claimed && !task.isCompleted) {
                val nextProgress = (task.progress + delta).coerceAtMost(task.target)
                if (nextProgress != task.progress) {
                    changed = true
                    task.copy(progress = nextProgress)
                } else {
                    task
                }
            } else {
                task
            }
        }
        return if (changed) board.copy(tasks = updated) else board
    }

    /**
     * Валидирует и помечает задачу как забранную.
     * При нарушении условий бросает [GameException] с понятным русским сообщением.
     */
    fun claimTask(board: DailyContractBoard, taskId: String): DailyClaimResult {
        val task = board.task(taskId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Ежедневная задача не найдена")
        if (task.claimed) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Награда за эту задачу уже получена")
        }
        if (!task.isCompleted) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Задача ещё не выполнена (${task.progress}/${task.target})"
            )
        }
        val updatedBoard = board.copy(
            tasks = board.tasks.map { if (it.id == taskId) it.copy(claimed = true) else it }
        )
        return DailyClaimResult(
            board = updatedBoard,
            rewardResources = task.rewardResources,
            rewardVoidCores = task.rewardVoidCores,
            title = task.title
        )
    }

    /**
     * Валидирует и помечает главный дневной бонус серии как забранный.
     */
    fun claimSeriesBonus(board: DailyContractBoard): DailyClaimResult {
        if (board.seriesBonusClaimed) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Главный дневной бонус уже получен")
        }
        if (board.completedCount < board.seriesThreshold) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Для дневного бонуса выполните минимум ${board.seriesThreshold} задачи (готово ${board.completedCount})"
            )
        }
        val updatedBoard = board.copy(seriesBonusClaimed = true)
        return DailyClaimResult(
            board = updatedBoard,
            rewardResources = board.seriesBonusResources,
            rewardVoidCores = board.seriesBonusVoidCores,
            title = "Дневной бонус серии"
        )
    }

    /**
     * Суммарная часовая добыча империи игрока по трём ресурсам.
     *
     * Считается тем же [Economy.productionPerSecond], что и тик сервера, поэтому
     * масштаб наград детерминирован и совпадает с фактическим доходом колоний.
     */
    fun empireHourlyIncome(state: GameState, config: BalanceConfig = state.balanceConfig): Resources {
        var metal = 0.0
        var gas = 0.0
        var crystals = 0.0
        state.ownedPlanets().forEach { planet ->
            val rate = Economy.productionPerSecond(planet, state.player.faction, config, state.techTree)
            metal += rate.metal * 3600.0
            gas += rate.gas * 3600.0
            crystals += rate.crystals * 3600.0
        }
        return Resources(metal = metal, gas = gas, crystals = crystals)
    }

    /**
     * Детерминированно масштабирует ресурсную награду от часового дохода империи.
     *
     * Нижняя граница — прежняя награда `base * hqMult` (старт HQ 1–2 не ломается),
     * целевой ориентир — [hours] часов профильной добычи, верхняя — потолок
     * [MAX_REWARD_SCALE] от базы и [MAX_REWARD_PER_RESOURCE] на ресурс.
     */
    private fun scaledReward(
        base: Double,
        hqMult: Double,
        variance: Double,
        hourlyRate: Double,
        hours: Double
    ): Double {
        val baseline = base * hqMult
        val target = hourlyRate.coerceAtLeast(0.0) * hours
        val scaled = maxOf(baseline, minOf(target, baseline * MAX_REWARD_SCALE))
        return (scaled.coerceAtMost(MAX_REWARD_PER_RESOURCE) * variance)
            .roundToInt()
            .coerceAtLeast(1)
            .toDouble()
    }

    /** Доступный пул задач с учётом текущей стадии развития колоний игрока. */
    internal fun eligibleTaskKinds(state: GameState, hqLevel: Int): List<DailyTaskKind> {
        val owned = state.ownedPlanets()
        fun hasBuilding(type: BuildingType): Boolean =
            owned.any { planet -> planet.slots.any { it.type == type && it.level >= 1 } }

        val pool = mutableListOf(
            DailyTaskKind.UPGRADE_BUILDING,
            DailyTaskKind.DISPATCH_FLEET,
            DailyTaskKind.COMPLETE_FACTION_CONTRACT,
            DailyTaskKind.COMPLETE_OPERATION
        )
        if (hqLevel >= 2 || hasBuilding(BuildingType.SHIPYARD)) {
            pool += DailyTaskKind.BUILD_SHIPS
        }
        if (hqLevel >= 2 || hasBuilding(BuildingType.BARRACKS)) {
            pool += DailyTaskKind.TRAIN_TROOPS
        }
        if (hqLevel >= 2 || hasBuilding(BuildingType.TECH_LAB)) {
            pool += DailyTaskKind.START_RESEARCH
        }
        return pool
    }

    private fun targetFor(kind: DailyTaskKind, hqLevel: Int, rng: Random): Int = when (kind) {
        DailyTaskKind.UPGRADE_BUILDING -> if (hqLevel >= 3 && rng.nextBoolean()) 2 else 1
        DailyTaskKind.BUILD_SHIPS -> when {
            hqLevel >= 5 -> rng.nextInt(3, 6)
            hqLevel >= 3 -> rng.nextInt(2, 5)
            else -> rng.nextInt(2, 4)
        }
        DailyTaskKind.TRAIN_TROOPS -> when {
            hqLevel >= 5 -> rng.nextInt(4, 7)
            hqLevel >= 3 -> rng.nextInt(3, 6)
            else -> rng.nextInt(2, 5)
        }
        DailyTaskKind.DISPATCH_FLEET -> if (hqLevel >= 3 && rng.nextBoolean()) 2 else 1
        DailyTaskKind.COMPLETE_OPERATION -> if (hqLevel >= 4 && rng.nextBoolean()) 2 else 1
        DailyTaskKind.COMPLETE_FACTION_CONTRACT -> 1
        DailyTaskKind.START_RESEARCH -> 1
    }

    private fun titleFor(kind: DailyTaskKind): String = when (kind) {
        DailyTaskKind.UPGRADE_BUILDING -> "Развитие колонии"
        DailyTaskKind.BUILD_SHIPS -> "Пополнение флота"
        DailyTaskKind.TRAIN_TROOPS -> "Подготовка десанта"
        DailyTaskKind.DISPATCH_FLEET -> "Вылет эскадры"
        DailyTaskKind.COMPLETE_OPERATION -> "Боевая операция"
        DailyTaskKind.COMPLETE_FACTION_CONTRACT -> "Контракт связного"
        DailyTaskKind.START_RESEARCH -> "Научный прорыв"
    }

    private fun descriptionFor(kind: DailyTaskKind, target: Int): String = when (kind) {
        DailyTaskKind.UPGRADE_BUILDING ->
            if (target == 1) "Начните постройку или улучшение здания."
            else "Начните постройку или улучшение $target зданий."
        DailyTaskKind.BUILD_SHIPS ->
            "Закажите $target ${pluralize(target, "корабль", "корабля", "кораблей")} на Верфи."
        DailyTaskKind.TRAIN_TROOPS ->
            "Подготовьте $target ${pluralize(target, "отряд", "отряда", "отрядов")} десанта в Казармах."
        DailyTaskKind.DISPATCH_FLEET ->
            if (target == 1) "Отправьте флот на задание, разведку или переброску."
            else "Отправьте флот на задания $target раза."
        DailyTaskKind.COMPLETE_OPERATION ->
            if (target == 1) "Завершите операцию у аномалии или бой."
            else "Завершите $target операции у аномалий или бои."
        DailyTaskKind.COMPLETE_FACTION_CONTRACT ->
            "Выполните фракционный контракт связного."
        DailyTaskKind.START_RESEARCH ->
            "Запустите исследование технологии в Лаборатории."
    }

    private fun pluralize(n: Int, one: String, few: String, many: String): String {
        val mod100 = n % 100
        val mod10 = n % 10
        return when {
            mod100 in 11..14 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
    }

    private fun mixSeed(worldSeed: Long, dayIndex: Long): Long {
        val base = worldSeed.takeIf { it != 0L } ?: Contracts.DEFAULT_SEED
        var z = base xor (dayIndex * -7046029254386353131L) xor 0x4DA1_17C0_DE5E_ED11L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }
}
