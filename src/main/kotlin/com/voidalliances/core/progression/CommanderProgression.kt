package com.voidalliances.core.progression

import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import kotlinx.serialization.Serializable

/**
 * [V66a-2] Источники опыта Уровня Командира.
 *
 * Опыт начисляется только за естественные игровые события. Ускорение за VC
 * даёт ровно базовый опыт события и никогда не добавляет бонус (см.
 * [CommanderProgression.VC_SPEEDUP_XP_BONUS]).
 */
enum class CommanderXpSource(val baseXp: Int, val displayName: String) {
    BUILDING_COMPLETE(25, "Строительство"),
    BUILDING_REPAIR(15, "Ремонт зданий"),
    TECH_COMPLETE(50, "Исследование"),
    DAILY_CONTRACT(20, "Ежедневный контракт"),
    FACTION_CONTRACT(35, "Контракт фракции"),
    BATTLE_PARTICIPATION(15, "Участие в бою"),
    BATTLE_VICTORY(30, "Победа в бою"),
    GAS_ANOMALY(20, "Газовая аномалия"),
    RECON(2, "Разведка")
}

/**
 * Веха Уровня Командира: титул и, на промежуточных уровнях, разовый небоевой
 * пакет ресурсов на столицу (MTL/GAS/CRY, без VC и без боевых бонусов).
 */
@Serializable
data class CommanderMilestone(
    val level: Int,
    val title: String,
    val rewardMetal: Double = 0.0,
    val rewardGas: Double = 0.0,
    val rewardCrystals: Double = 0.0
) {
    val hasReward: Boolean
        get() = rewardMetal > 0.0 || rewardGas > 0.0 || rewardCrystals > 0.0

    val reward: Resources
        get() = Resources(
            metal = rewardMetal.coerceAtLeast(0.0),
            gas = rewardGas.coerceAtLeast(0.0),
            crystals = rewardCrystals.coerceAtLeast(0.0)
        )
}

/**
 * Детерминированная прогрессия Уровня Командира (1..20+).
 *
 * Формула порога: `XP(level) = 50 * level * (level - 1)`. Уровень выводится из
 * накопленного [com.voidalliances.core.model.PlayerProfile.commanderXp], поэтому
 * старые сейвы читаются как уровень 1 без миграций.
 */
object CommanderProgression {

    /** Анти-P2W: ускорение за VC не даёт дополнительного опыта. */
    const val VC_SPEEDUP_XP_BONUS: Int = 0

    const val MAX_LEVEL: Int = 20
    val FRESH_LEVEL_RANGE: IntRange = 1..MAX_LEVEL

    /** Суммарный опыт, необходимый для достижения [level]. */
    fun thresholdForLevel(level: Int): Long {
        val lv = level.coerceAtLeast(1).toLong()
        return 50L * lv * (lv - 1L)
    }

    /** Уровень по накопленному опыту (уровень 1 — ноль опыта). */
    fun levelForXp(xp: Long): Int {
        val safe = xp.coerceAtLeast(0L)
        var level = 1
        while (level < 999 && thresholdForLevel(level + 1) <= safe) level++
        return level
    }

    fun level(state: GameState): Int = levelForXp(state.player.commanderXp)

    fun xpIntoLevel(xp: Long): Long =
        xp.coerceAtLeast(0L) - thresholdForLevel(levelForXp(xp))

    fun xpForNextLevel(level: Int): Long = thresholdForLevel(level + 1) - thresholdForLevel(level)

    fun titleForLevel(level: Int): String = when {
        level >= 16 -> "Адмирал Флота"
        level >= 13 -> "Адмирал"
        level >= 11 -> "Вице-адмирал"
        level >= 10 -> "Контр-адмирал"
        level >= 7 -> "Командор"
        level >= 5 -> "Капитан"
        level >= 3 -> "Лейтенант"
        else -> "Кадет"
    }

    /** Лимит колоний: старт 4, рост до 12 на высоких уровнях. */
    fun maxColoniesForLevel(level: Int): Int = when {
        level >= 18 -> 12
        level >= 15 -> 11
        level >= 12 -> 10
        level >= 10 -> 9
        level >= 8 -> 8
        level >= 6 -> 7
        level >= 4 -> 6
        level >= 2 -> 5
        else -> 4
    }

    /** Плавный рост лимита флагманов 1..5, согласованный с FlagshipLimitRules. */
    fun maxFlagshipsForLevel(level: Int): Int = when {
        level >= 12 -> 5
        level >= 8 -> 4
        level >= 5 -> 3
        level >= 3 -> 2
        else -> 1
    }

    /** Слоты двусторонних автомаршрутов A <-> B: 2 на старте до 10. */
    fun maxAutoRoutesForLevel(level: Int): Int = when {
        level >= 10 -> 10
        level >= 8 -> 9
        level >= 7 -> 8
        level >= 6 -> 7
        level >= 5 -> 6
        level >= 4 -> 5
        level >= 3 -> 4
        level >= 2 -> 3
        else -> 2
    }

    private val intermediateRewardLevels: Set<Int> = setOf(9, 11, 13, 14, 16, 17, 19, 20)
    /** [V68] Уровни вех с аккуратными ресурсными пакетами (чтобы каждая веха давала ощутимую награду). */
    private val milestoneRewardLevels: Set<Int> = setOf(4, 5, 6, 7, 8, 10, 12, 15, 18)

    /** Чистая дорожка вех для экрана Профиля (V66b). */
    fun milestones(): List<CommanderMilestone> =
        (2..MAX_LEVEL).mapNotNull { level -> milestoneForLevel(level) }

    fun milestoneForLevel(level: Int): CommanderMilestone? {
        if (level < 2 || level > MAX_LEVEL) return null
        val scale = level.toDouble()
        return when (level) {
            in intermediateRewardLevels -> CommanderMilestone(
                level = level,
                title = titleForLevel(level),
                rewardMetal = 250.0 * scale,
                rewardGas = 150.0 * scale,
                rewardCrystals = 80.0 * scale
            )
            in milestoneRewardLevels -> CommanderMilestone(
                level = level,
                title = titleForLevel(level),
                rewardMetal = 150.0 * scale,
                rewardGas = 90.0 * scale,
                rewardCrystals = 50.0 * scale
            )
            else -> CommanderMilestone(
                level = level,
                title = titleForLevel(level)
            )
        }
    }

    /** Базовый опыт события; ускорение за VC не меняет его величину. */
    fun xpFor(source: CommanderXpSource, speedupWithVc: Boolean): Int =
        source.baseXp + if (speedupWithVc) VC_SPEEDUP_XP_BONUS else 0

    fun xpFor(source: CommanderXpSource): Int = source.baseXp

    /**
     * Начисляет опыт, повышает уровень, выдаёт разовые вехи (ресурсы на столицу)
     * и пишет записи в Журнал. Полностью детерминирован.
     */
    fun addXp(
        state: GameState,
        amount: Int,
        source: CommanderXpSource,
        now: Long,
        eventId: () -> String
    ): GameState {
        if (amount <= 0) return state
        val beforeXp = state.player.commanderXp.coerceAtLeast(0L)
        val afterXp = beforeXp + amount
        val oldLevel = levelForXp(beforeXp)
        val newLevel = levelForXp(afterXp)
        var player = state.player.copy(commanderXp = afterXp)
        var planets = state.planets
        if (newLevel <= oldLevel) {
            return state.copy(player = player)
        }
        val claimed = player.claimedCommanderMilestones.toMutableSet()
        val events = mutableListOf<EmpireEvent>()
        for (level in (oldLevel + 1)..newLevel) {
            val milestone = milestoneForLevel(level) ?: CommanderMilestone(level, titleForLevel(level))
            val capital = capitalPlanet(planets, player.id)
            var rewardGranted = false
            if (milestone.hasReward && level !in claimed && capital != null) {
                val reward = milestone.reward
                planets = planets.map { planet ->
                    if (planet.id == capital.id) {
                        planet.copy(resources = planet.resources + reward)
                    } else {
                        planet
                    }
                }
                claimed += level
                rewardGranted = true
            }
            val rewardText = if (rewardGranted) {
                " · НАГРАДА ВЕХИ: +${milestone.rewardMetal.toLong()} MTL · +${milestone.rewardGas.toLong()} GAS · +${milestone.rewardCrystals.toLong()} CRY"
            } else {
                ""
            }
            events += EmpireEvent(
                id = eventId(),
                timestamp = now,
                kind = EmpireEventKind.PROLOGUE_STEP,
                title = "УРОВЕНЬ КОМАНДИРА $level · ${titleForLevel(level).uppercase()}",
                detail = "ОПЫТ $afterXp · ${source.displayName}$rewardText",
                planetId = capital?.id
            )
        }
        player = player.copy(claimedCommanderMilestones = claimed.toSet())
        return state.copy(
            player = player,
            planets = planets,
            empireEvents = (state.empireEvents + events).takeLast(80)
        )
    }

    private fun capitalPlanet(planets: List<Planet>, ownerId: String): Planet? =
        planets.firstOrNull { it.ownerId == ownerId && it.capitalFaction != null }
            ?: planets.filter { it.ownerId == ownerId }.maxByOrNull { it.hqLevel }
            ?: planets.firstOrNull { it.ownerId == ownerId }
}
