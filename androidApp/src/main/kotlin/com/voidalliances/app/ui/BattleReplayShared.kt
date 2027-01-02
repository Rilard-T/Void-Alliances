package com.voidalliances.app.ui

import androidx.compose.ui.graphics.Color
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattlePhase
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.GroundSectorReport
import com.voidalliances.core.combat.GroundSectorStatus
import com.voidalliances.core.combat.PhaseTransition
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.combat.WeaponFire
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import java.util.Locale

/**
 * [V62e-4b] Текст судьбы флагмана без дубля «ФЛАГМАН ФЛАГМАН».
 * Имя по умолчанию — «ФЛАГМАН», а ядро уже добавляет префикс «Флагман»,
 * поэтому сводка боя схлопывает повторный префикс в один.
 */
internal fun formattedFlagshipFate(raw: String): String {
    val upper = raw.uppercase(Locale.US)
    if (!upper.startsWith("ФЛАГМАН ")) return upper
    var rest = upper.removePrefix("ФЛАГМАН ").trimStart()
    while (rest.startsWith("ФЛАГМАН ") || rest.startsWith("ФЛАГМАН(")) {
        rest = rest.removePrefix("ФЛАГМАН").trimStart()
    }
    return if (rest.isBlank()) "ФЛАГМАН" else "ФЛАГМАН $rest"
}

/** Окно, в котором держим трассеры/ракеты на тактической голограмме, мс. */
private const val RADAR_TRAIL_MS = 2_200L

/** Окно вспышек попаданий по щиту/корпусу, мс. */
private const val IMPACT_TRAIL_MS = 900L

/** Окно затухания уничтоженной единицы, мс. */
internal const val DESTROY_TRAIL_MS = 700L

/** [V62e-8] Минимальная живая длительность 2D-реплея на скорости 1x (~4.8 сек). */
internal const val MIN_VISUAL_REPLAY_MS = 4_800L

/** Глубокий тёмно-синий тактический фон голограммы. */
internal val HoloBgTop = Color(0xFF082036)
internal val HoloBgMid = Color(0xFF051524)
internal val HoloBgDeep = Color(0xFF020811)

/** Янтарно-алый цвет защищающейся стороны. */
internal val HoloDefender = Color(0xFFF59E0B)
internal val HoloDefenderAlert = Color(0xFFEF4444)

/**
 * Согласованная сводка сил и потерь.
 *
 * Считается от реальных живых единиц (корабли + десант + турели), а не от
 * условного «веса HP», поэтому шкала не показывает ложные `96% / 4%` при
 * статусе «Без потерь». Никаких сырых английских enum в UI.
 */
internal data class ForceBalance(
    val attackerStart: Int,
    val defenderStart: Int,
    val attackerLeft: Int,
    val defenderLeft: Int,
    val attackerLost: Int,
    val defenderLost: Int
) {
    val totalLeft: Int get() = attackerLeft + defenderLeft
    val attackerShare: Float
        get() = if (totalLeft <= 0) 0.5f else attackerLeft.toFloat() / totalLeft.toFloat()
    val defenderShare: Float get() = 1f - attackerShare
    val attackerHull: Float
        get() = if (attackerStart <= 0) 1f else attackerLeft.toFloat() / attackerStart.toFloat()
    val defenderHull: Float
        get() = if (defenderStart <= 0) 1f else defenderLeft.toFloat() / defenderStart.toFloat()
}

/** Состояние сектора поверхности по реальным данным `GroundAssault`. */
internal enum class SectorCondition(val label: String) {
    INTACT("УЦЕЛЕЛ"),
    DAMAGED("ПОВРЕЖДЁН"),
    DESTROYED("РАЗРУШЕН")
}

/** [V64a-05] Границы раундов (мс) на визуальном таймлайне реплея для пошаговой навигации. */
internal fun buildRoundStartTimestampsMs(
    report: BattleReport,
    rawDurationMs: Long,
    visualDurationMs: Long,
    groundStartRawMs: Long?,
): List<Long> {
    val spaceRounds = report.spaceRounds.coerceAtLeast(0)
    val groundRounds = report.groundRounds.coerceAtLeast(0)
    val totalRounds = (spaceRounds + groundRounds).coerceAtLeast(1)
    if (spaceRounds == 0 && groundRounds == 0) return listOf(0L)

    val scale = visualDurationMs.toDouble() / rawDurationMs.coerceAtLeast(1L).toDouble()
    fun toVisual(rawMs: Long): Long =
        (rawMs.toDouble() * scale).toLong().coerceIn(0L, visualDurationMs)

    val starts = mutableListOf<Long>()
    val orbitalLimitRaw = groundStartRawMs ?: Long.MAX_VALUE
    val firstSpaceFireRaw = report.events
        .filterIsInstance<WeaponFire>()
        .firstOrNull { it.timestampMs < orbitalLimitRaw }
        ?.timestampMs
    if (spaceRounds > 0) {
        starts += 0L
        val baseSpaceRaw = firstSpaceFireRaw ?: 0L
        for (r in 1 until spaceRounds) {
            val rawMs = if (firstSpaceFireRaw != null) {
                baseSpaceRaw + r * com.voidalliances.core.combat.CombatRules.ROUND_DURATION_MS
            } else {
                ((groundStartRawMs ?: rawDurationMs) * r) / spaceRounds
            }
            starts += toVisual(rawMs)
        }
    }
    if (groundRounds > 0) {
        val gStartRaw = groundStartRawMs ?: (rawDurationMs / 2L)
        for (g in 0 until groundRounds) {
            val rawMs = gStartRaw + if (g == 0) 0L else 200L + g * com.voidalliances.core.combat.CombatRules.ROUND_DURATION_MS
            val vMs = if (starts.isEmpty() && g == 0) 0L else toVisual(rawMs)
            starts += vMs
        }
    }
    val normalized = starts.take(totalRounds).toMutableList()
    while (normalized.size < totalRounds) {
        val idx = normalized.size
        normalized += ((visualDurationMs * idx) / totalRounds).coerceIn(0L, visualDurationMs)
    }
    for (i in 1 until normalized.size) {
        if (normalized[i] <= normalized[i - 1]) {
            normalized[i] = (normalized[i - 1] + 1L).coerceAtMost(visualDurationMs)
        }
    }
    return normalized
}

/** Момент перехода к наземному штурму из событий или отчёта; `null` — наземной фазы не было. */
internal fun groundAssaultStartMs(report: BattleReport): Long? {
    // Чисто космический бой (пиратский рейд/цитадель, разбитый атакующий, 0 наземных
    // раундов и планета не захвачена): реплей заканчивается сразу после космической фазы.
    if (!report.hasPlanetGroundPhase()) return null
    val transition = report.events.filterIsInstance<PhaseTransition>()
        .firstOrNull { it.newPhase == BattlePhase.GROUND_ASSAULT }
    if (transition != null) return transition.timestampMs
    if (report.groundSectors.isEmpty() && report.groundRounds <= 0) return null
    val last = report.events.maxOfOrNull { it.timestampMs } ?: return null
    return if (last > 0L) last / 2L else null
}

internal fun sectorCondition(sector: GroundSectorReport): SectorCondition = when {
    sector.status == GroundSectorStatus.CAPTURED || sector.damagePercent >= 30 -> SectorCondition.DESTROYED
    sector.status == GroundSectorStatus.BREACHED || sector.damagePercent > 0 -> SectorCondition.DAMAGED
    else -> SectorCondition.INTACT
}

internal fun sectorConditionColor(condition: SectorCondition): Color = when (condition) {
    SectorCondition.INTACT -> VisorColors.Gas
    SectorCondition.DAMAGED -> VisorColors.Warning
    SectorCondition.DESTROYED -> VisorColors.Danger
}

internal fun BattleReport.isCitadelRaid(): Boolean =
    operationKind == BattleOperationKind.PIRATE_RAID

/** Наземная фаза была: у пиратского рейда в космосе планетных секторов нет. */
internal fun BattleReport.hasPlanetGroundPhase(): Boolean =
    !orbitalCapture && !isCitadelRaid() && (groundRounds > 0 || isPlanetCaptured)

/** [V62e-7a] Чисто космическая аномалия: наземной фазы у неё нет. */
internal fun BattleReport.isSpaceAnomalyBattle(): Boolean =
    operationKind == BattleOperationKind.ANOMALY_BATTLE && !hasPlanetGroundPhase()

fun BattleReport.isBloodlessCapture(): Boolean =
    spaceRounds == 0 &&
        groundRounds == 0 &&
        defenderLosses.totalUnits == 0 &&
        attackerLosses.totalUnits == 0 &&
        survivingDefenderShips.isEmpty() &&
        survivingDefenderTroops.isEmpty()

// ---------------------------------------------------------------------------------------------
// Данные и форматирование
// ---------------------------------------------------------------------------------------------

/** Подзаголовок шапки отчёта: цель операции (без дубля заголовка) и итог боя. */
internal fun reportHeaderSubtitle(report: BattleReport, outcome: String): String {
    val target = report.targetName.trim()
    return if (target.isBlank() || target.equals(report.operationKind.title, ignoreCase = true)) {
        outcome
    } else {
        "${target.uppercase(Locale.US)} · $outcome"
    }
}

/** Корректная русская плюрализация числа раундов: 1 РАУНД, 2–4 РАУНДА, 5+ РАУНДОВ. */
internal fun formatRoundsLabel(rounds: Int): String {
    val n = kotlin.math.abs(rounds)
    val mod100 = n % 100
    val mod10 = n % 10
    val word = when {
        mod100 in 11..14 -> "РАУНДОВ"
        mod10 == 1 -> "РАУНД"
        mod10 in 2..4 -> "РАУНДА"
        else -> "РАУНДОВ"
    }
    return "$rounds $word"
}

/** Часы реплея `м:сс` без сырых значений таймлайна. */
internal fun replayClock(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

internal fun outcomeLabel(report: BattleReport, localPlayerId: String): String {
    val playerId = localPlayerId.ifBlank { report.attackerPlayerId }
    return when {
        report.winnerId.isBlank() -> "НИЧЬЯ"
        report.isPlanetCaptured && report.winnerId == playerId -> "ПОБЕДА"
        report.homeSystemProtected && report.winnerId == playerId -> "ПОБЕДА"
        report.isPlanetCaptured -> "ПОРАЖЕНИЕ"
        report.winnerId == playerId -> if (report.spaceRounds == 0 && report.groundRounds == 0) "ОТСТУПЛЕНИЕ" else "ПОБЕДА"
        else -> "ПОРАЖЕНИЕ"
    }
}

/** Сводка сил и потерь на момент [playbackMs] от реальных единиц. */
internal fun forceBalanceAt(report: BattleReport, playbackMs: Long): ForceBalance {
    val attackerStart = report.survivingAttackerShips.values.sum() +
        report.attackerLosses.ships.values.sum() +
        report.survivingAttackerTroops.values.sum() +
        report.attackerLosses.troops.values.sum()
    val defenderStart = report.survivingDefenderShips.values.sum() +
        report.defenderLosses.ships.values.sum() +
        report.survivingDefenderTroops.values.sum() +
        report.defenderLosses.troops.values.sum() +
        report.survivingDefenderTurrets +
        report.defenderLosses.orbitalDefenseUnits

    var lostAttacker = 0
    var lostDefender = 0
    report.events.forEach { event ->
        if (event is UnitDestroyed && event.timestampMs <= playbackMs) {
            if (event.squadId.startsWith("attacker") || event.squadId.contains("attacker")) {
                lostAttacker += event.unitsLost
            } else {
                lostDefender += event.unitsLost
            }
        }
    }
    val finalAttackerLeft = report.survivingAttackerShips.values.sum() +
        report.survivingAttackerTroops.values.sum()
    val finalDefenderLeft = report.survivingDefenderShips.values.sum() +
        report.survivingDefenderTroops.values.sum() +
        report.survivingDefenderTurrets
    val lastEventMs = report.events.maxOfOrNull { it.timestampMs } ?: 0L
    val atEnd = lastEventMs == 0L || playbackMs >= lastEventMs
    if (atEnd) {
        return ForceBalance(
            attackerStart = attackerStart,
            defenderStart = defenderStart,
            attackerLeft = finalAttackerLeft.coerceAtLeast(0),
            defenderLeft = finalDefenderLeft.coerceAtLeast(0),
            attackerLost = (attackerStart - finalAttackerLeft).coerceAtLeast(0),
            defenderLost = (defenderStart - finalDefenderLeft).coerceAtLeast(0),
        )
    }
    return ForceBalance(
        attackerStart = attackerStart,
        defenderStart = defenderStart,
        attackerLeft = (attackerStart - lostAttacker).coerceAtLeast(0),
        defenderLeft = (defenderStart - lostDefender).coerceAtLeast(0),
        attackerLost = lostAttacker,
        defenderLost = lostDefender,
    )
}

internal fun mergedShips(surviving: Map<ShipType, Int>, lost: Map<ShipType, Int>): Map<ShipType, Int> {
    val result = linkedMapOf<ShipType, Int>()
    surviving.forEach { (ship, count) -> if (count > 0) result[ship.blueprint] = (result[ship.blueprint] ?: 0) + count }
    lost.forEach { (ship, count) -> if (count > 0) result[ship.blueprint] = (result[ship.blueprint] ?: 0) + count }
    return result
}

/** Единая русская терминология классов: Носитель / Флагман, без сырых enum. */
internal fun shipClassName(ship: ShipType): String = when (ship.hull) {
    ShipClass.CARRIER -> "Носитель"
    ShipClass.INTERCEPTOR -> "Перехватчик"
    ShipClass.FIGHTER -> "Истребитель"
    ShipClass.BOMBER -> "Бомбардировщик"
    ShipClass.CARGO -> "Транспорт"
}
