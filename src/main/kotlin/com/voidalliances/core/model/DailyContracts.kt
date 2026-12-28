package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Тип ежедневной задачи (Daily Contracts).
 *
 * Все задачи завязаны на обычные действия игрока без гринда: стройка,
 * верфь, казармы, вылеты флота, операции у аномалий/в бою, фракционные
 * контракты и исследования.
 */
@Serializable
enum class DailyTaskKind {
    UPGRADE_BUILDING,
    BUILD_SHIPS,
    TRAIN_TROOPS,
    DISPATCH_FLEET,
    COMPLETE_OPERATION,
    COMPLETE_FACTION_CONTRACT,
    START_RESEARCH
}

/**
 * Одна ежедневная задача на суточной доске.
 *
 * Все поля имеют безопасные значения по умолчанию для обратной совместимости
 * JSON-сохранений.
 */
@Serializable
data class DailyTask(
    val id: String = "",
    val kind: DailyTaskKind = DailyTaskKind.UPGRADE_BUILDING,
    val title: String = "",
    val description: String = "",
    val target: Int = 1,
    val progress: Int = 0,
    val rewardResources: Resources = Resources(),
    val rewardVoidCores: Int = 0,
    val claimed: Boolean = false
) {
    val isCompleted: Boolean get() = progress >= target
}

/**
 * Суточная доска ежедневных контрактов в [GameState].
 *
 * Обновляется детерминированно при смене `dayIndex = nowMs / dayDurationMs`.
 * Старые сохранения без поля `dailyContractBoard` загружаются с пустым
 * дефолтом (`dayIndex = -1L`), после чего сервер строит доску текущих суток.
 */
@Serializable
data class DailyContractBoard(
    val dayIndex: Long = -1L,
    val tasks: List<DailyTask> = emptyList(),
    val seriesThreshold: Int = 3,
    val seriesBonusResources: Resources = Resources(),
    val seriesBonusVoidCores: Int = 3,
    val seriesBonusClaimed: Boolean = false
) {
    val completedCount: Int get() = tasks.count { it.isCompleted }
    val claimedCount: Int get() = tasks.count { it.claimed }
    val canClaimSeriesBonus: Boolean
        get() = !seriesBonusClaimed && seriesThreshold > 0 && completedCount >= seriesThreshold

    fun task(taskId: String): DailyTask? = tasks.firstOrNull { it.id == taskId }
}
