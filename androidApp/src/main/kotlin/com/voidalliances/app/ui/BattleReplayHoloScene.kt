package com.voidalliances.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.voidalliances.core.combat.BattlePhase
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.combat.GroundProgress
import com.voidalliances.core.combat.GroundSectorId
import com.voidalliances.core.combat.GroundSectorReport
import com.voidalliances.core.combat.PhaseTransition
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.combat.WeaponStyle
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType

/** Одна боевая единица на 2D-голограмме: отряд с траекторией и временем старта. */
internal data class HoloUnit(
    val id: String,
    val side: BattleSide,
    val hull: ShipClass?,
    val flagship: Boolean,
    /** Точки траектории в мировых координатах (x — продольная ось, y — поперечная). */
    val trajectory: List<Offset>,
    val startMs: Long,
    val durationMs: Long,
    /** Нормированная позиция 0..1 для старых реплеев без манёвров. */
    val fallback: Offset,
)

/** [V63e] Одна группа кораблей/турелей с реальным количеством и шкалой HP. */
internal data class HoloFormationGroup(
    val id: String,
    val side: BattleSide,
    val hull: ShipClass?,
    val flagship: Boolean,
    val initialCount: Int,
    val survivingCount: Int,
    val visibleCount: Int,
    val baseFracX: Float,
    val baseFracY: Float,
    val weaponStyle: WeaponStyle,
    val instances: List<HoloShipInstance>,
)

/** [V63e] Отдельный силуэт корабля в строю с фазой манёвра и временем уничтожения. */
internal data class HoloShipInstance(
    val id: String,
    val groupId: String,
    val side: BattleSide,
    val hull: ShipClass?,
    val flagship: Boolean,
    val baseFracX: Float,
    val baseFracY: Float,
    val maneuverAmpX: Float,
    val maneuverAmpY: Float,
    val maneuverPhase: Float,
    val maneuverFreq: Float,
    /** Время уничтожения в визуальном таймлайне (мс), `null` — дожил до конца боя. */
    val destroyAtVisualMs: Long?,
)

/** [V63e] Детерминированный импульсный залп между двумя живыми кораблями. */
internal data class HoloVolley(
    val shooterId: String,
    val targetId: String,
    val fromSide: BattleSide,
    val style: WeaponStyle,
    val fireMs: Long,
    val flightMs: Long,
)

/** [V70d] Залп с предразрешёнными индексами кораблей для 0-аллокационной отрисовки. */
internal class HoloIndexedVolley(
    val shooterIdx: Int,
    val targetIdx: Int,
    val fromSide: BattleSide,
    val style: WeaponStyle,
    val fireMs: Long,
    val flightMs: Long,
)

/**
 * [V70d] Единый предвычисленный снапшот 2D-реплея: собирается ровно один раз в
 * `remember(replay)` и исключает пересборки/аллокации на кадрах `DrawScope`.
 */
internal class HoloReplayPrecomputed(
    val rawDurationMs: Long,
    val durationMs: Long,
    val groundStartMs: Long?,
    val visualGroundStartMs: Long?,
    val visualOrbitalDurationMs: Long,
    val units: List<HoloUnit>,
    val formation: List<HoloFormationGroup>,
    val volleys: List<HoloVolley>,
    val destroyedAt: Map<String, Long>,
    val roundStartsMs: List<Long>,
    val orderedInstances: List<HoloShipInstance>,
    val groupInstanceIndices: Array<IntArray>,
    val indexedVolleys: List<HoloIndexedVolley>,
    val groundSectorByIndex: Array<GroundSectorReport?>,
    val groundDurationMs: Long,
    val groundProgressEvents: List<GroundProgress>,
    val troopKinds: List<TroopType>,
    val destroyEventTimesMs: LongArray,
    val lastEventMs: Long,
) {
    fun toEffectiveMs(visualPlaybackMs: Long): Long = if (durationMs > rawDurationMs) {
        ((visualPlaybackMs.toDouble() / durationMs.toDouble()) * rawDurationMs.toDouble())
            .toLong()
            .coerceIn(0L, rawDurationMs)
    } else {
        visualPlaybackMs.coerceIn(0L, rawDurationMs)
    }

    /** Монотонный ключ баланса сил: меняется только при пересечении `UnitDestroyed` или в финале. */
    fun balanceStepKey(effectiveMs: Long): Int {
        if (lastEventMs == 0L || effectiveMs >= lastEventMs) return destroyEventTimesMs.size + 1
        var count = 0
        for (i in destroyEventTimesMs.indices) {
            if (destroyEventTimesMs[i] <= effectiveMs) count++ else break
        }
        return count
    }
}

/** [V70d] Однократное предвычисление всех тяжёлых структур реплея. */
internal fun buildHoloReplayPrecomputed(replay: BattleReplay): HoloReplayPrecomputed {
    val report = replay.report
    val rawDuration = replay.durationMs.coerceAtLeast(1L)
    val duration = maxOf(rawDuration, MIN_VISUAL_REPLAY_MS)
    val groundStartMs = groundAssaultStartMs(report)
    val visualGroundStartMs = groundStartMs?.let {
        ((it.toDouble() / rawDuration.toDouble()) * duration.toDouble()).toLong().coerceIn(0L, duration)
    }
    val visualOrbitalDurationMs = (visualGroundStartMs ?: duration).coerceAtLeast(MIN_VISUAL_REPLAY_MS)
    val units = buildHoloUnits(report, groundStartMs)
    val formation = buildHoloFormation(report, visualOrbitalDurationMs)
    val volleys = buildHoloVolleys(report, formation, visualOrbitalDurationMs)
    val destroyedAt = report.events.filterIsInstance<UnitDestroyed>()
        .groupBy { it.squadId }
        .mapValues { (_, events) -> events.minOf { it.timestampMs } }
    val roundStartsMs = buildRoundStartTimestampsMs(
        report = report,
        rawDurationMs = rawDuration,
        visualDurationMs = duration,
        groundStartRawMs = groundStartMs,
    )

    val allInstances = formation.flatMap { it.instances }
    // Флагманы рисуются первыми в тылу, эскорт — поверх.
    val orderedInstances = allInstances.filter { it.flagship } + allInstances.filterNot { it.flagship }
    val indexById = HashMap<String, Int>(orderedInstances.size * 2)
    orderedInstances.forEachIndexed { idx, inst -> indexById[inst.id] = idx }
    val groupInstanceIndices = Array(formation.size) { gIdx ->
        val insts = formation[gIdx].instances
        IntArray(insts.size) { i -> indexById[insts[i].id] ?: -1 }
    }
    val indexedVolleys = volleys.mapNotNull { v ->
        val sIdx = indexById[v.shooterId] ?: return@mapNotNull null
        val tIdx = indexById[v.targetId] ?: return@mapNotNull null
        HoloIndexedVolley(
            shooterIdx = sIdx,
            targetIdx = tIdx,
            fromSide = v.fromSide,
            style = v.style,
            fireMs = v.fireMs,
            flightMs = v.flightMs,
        )
    }

    val groundSectorByIndex = arrayOfNulls<GroundSectorReport>(GroundSectorId.entries.size)
    report.groundSectors.forEach { sector ->
        val ord = sector.sector.ordinal
        if (ord in groundSectorByIndex.indices) {
            groundSectorByIndex[ord] = sector
        }
    }
    val groundTransition = report.events.filterIsInstance<PhaseTransition>()
        .firstOrNull { it.newPhase == BattlePhase.GROUND_ASSAULT }
    val lastEventMs = report.events.maxOfOrNull { it.timestampMs } ?: 0L
    val groundDurationMs = when {
        groundTransition != null && groundTransition.durationMs > 0L -> groundTransition.durationMs
        groundStartMs != null && lastEventMs > groundStartMs -> (lastEventMs - groundStartMs).coerceAtLeast(1_000L)
        else -> 1_000L
    }
    val groundProgressEvents = report.events.filterIsInstance<GroundProgress>()
        .sortedBy { it.timestampMs }
    val troopKinds = (report.survivingAttackerTroops.keys + report.attackerLosses.troops.keys)
        .distinct()
        .sortedBy { it.ordinal }
    val destroyEventTimesMs = report.events.filterIsInstance<UnitDestroyed>()
        .map { it.timestampMs }
        .sorted()
        .toLongArray()

    return HoloReplayPrecomputed(
        rawDurationMs = rawDuration,
        durationMs = duration,
        groundStartMs = groundStartMs,
        visualGroundStartMs = visualGroundStartMs,
        visualOrbitalDurationMs = visualOrbitalDurationMs,
        units = units,
        formation = formation,
        volleys = volleys,
        destroyedAt = destroyedAt,
        roundStartsMs = roundStartsMs,
        orderedInstances = orderedInstances,
        groupInstanceIndices = groupInstanceIndices,
        indexedVolleys = indexedVolleys,
        groundSectorByIndex = groundSectorByIndex,
        groundDurationMs = groundDurationMs,
        groundProgressEvents = groundProgressEvents,
        troopKinds = troopKinds,
        destroyEventTimesMs = destroyEventTimesMs,
        lastEventMs = lastEventMs,
    )
}

/**
 * [V63e] Строит эшелоны обоих флотов с реальным отображением числа единиц:
 * до 5 отдельных силуэтов на класс (3 вражеских истребителя = 3 отдельных истребителя!).
 * Потери распределяются детерминированно по орбитальной фазе.
 */
internal fun buildHoloFormation(
    report: BattleReport,
    visualOrbitalDurationMs: Long,
): List<HoloFormationGroup> {
    val result = mutableListOf<HoloFormationGroup>()
    val baseSeed = report.battleId.hashCode() and 0x7fffffff

    fun addSide(
        side: BattleSide,
        surviving: Map<ShipType, Int>,
        lost: Map<ShipType, Int>,
        extraTurretsTotal: Int,
        extraTurretsSurviving: Int,
    ) {
        val merged = mergedShips(surviving, lost)
        val entries = merged.entries.sortedWith(
            compareByDescending<Map.Entry<ShipType, Int>> { it.key.hull == ShipClass.CARRIER }
                .thenBy { it.key.hull.ordinal }
                .thenBy { it.key.tier.ordinal },
        )
        val hasCarrier = entries.any { it.key.hull == ShipClass.CARRIER }
        val escorts = entries.filterNot { it.key.hull == ShipClass.CARRIER }
        val escortCount = escorts.size + if (extraTurretsTotal > 0) 1 else 0

        entries.forEachIndexed { entryIdx, (ship, initial) ->
            val isFlagship = ship.hull == ShipClass.CARRIER
            val surv = surviving[ship] ?: 0
            val visible = initial.coerceIn(1, 5)
            val lostVisible = (visible - if (surv == 0) 0 else kotlin.math.ceil(surv.toDouble() * visible / initial.toDouble()).toInt())
                .coerceIn(0, visible)
            val escortIdx = if (isFlagship) 0 else entryIdx - (if (hasCarrier) 1 else 0)
            val groupCenterY = if (isFlagship) {
                0.50f
            } else {
                val span = 0.56f
                val step = if (escortCount <= 1) 0f else span / (escortCount - 1)
                if (escortCount <= 1) 0.50f else (0.22f + escortIdx * step)
            }
            val groupCenterX = when {
                side == BattleSide.ATTACKER && isFlagship -> 0.14f
                side == BattleSide.ATTACKER -> 0.30f + (escortIdx % 2) * 0.06f
                isFlagship -> 0.86f
                else -> 0.70f - (escortIdx % 2) * 0.06f
            }
            val weaponStyle = when (ship.hull) {
                ShipClass.CARRIER -> WeaponStyle.PLASMA
                ShipClass.BOMBER -> WeaponStyle.MISSILE
                else -> WeaponStyle.LASER
            }
            val groupId = "${side.name}_${ship.id}"
            val instances = List(visible) { i ->
                val instSeed = (baseSeed + groupId.hashCode() * 17 + i * 53) and 0x7fffffff
                val wedgeOffset = if (visible <= 1) 0f else (i - (visible - 1) * 0.5f)
                val ySpacing = if (visible <= 1) 0f else (0.14f / (visible - 1).coerceAtLeast(1)).coerceAtLeast(0.065f)
                val xStagger = if (isFlagship) 0f else kotlin.math.abs(wedgeOffset) * 0.032f * (if (side == BattleSide.ATTACKER) -1f else 1f)
                val destroyAt = if (i < lostVisible) {
                    val slot = (i + 1).toFloat() / (lostVisible + 1).toFloat()
                    val u = (0.24f + slot * 0.62f + ((instSeed % 11) - 5) * 0.012f).coerceIn(0.22f, 0.88f)
                    (visualOrbitalDurationMs * u).toLong()
                } else {
                    null
                }
                HoloShipInstance(
                    id = "${groupId}_$i",
                    groupId = groupId,
                    side = side,
                    hull = ship.hull,
                    flagship = isFlagship,
                    baseFracX = (groupCenterX + xStagger).coerceIn(0.10f, 0.90f),
                    baseFracY = (groupCenterY + wedgeOffset * ySpacing).coerceIn(0.16f, 0.84f),
                    maneuverAmpX = if (isFlagship) 6f else 12f + (instSeed % 9),
                    maneuverAmpY = if (isFlagship) 7f else 10f + (instSeed % 8),
                    maneuverPhase = (instSeed % 628) / 100f,
                    maneuverFreq = if (isFlagship) 0.9f else 1.55f + ((instSeed % 9) * 0.12f),
                    destroyAtVisualMs = destroyAt,
                )
            }
            result += HoloFormationGroup(
                id = groupId,
                side = side,
                hull = ship.hull,
                flagship = isFlagship,
                initialCount = initial,
                survivingCount = surv,
                visibleCount = visible,
                baseFracX = groupCenterX,
                baseFracY = groupCenterY,
                weaponStyle = weaponStyle,
                instances = instances,
            )
        }
        if (extraTurretsTotal > 0) {
            val visible = extraTurretsTotal.coerceIn(1, 4)
            val lostVisible = (visible - if (extraTurretsSurviving == 0) 0 else kotlin.math.ceil(extraTurretsSurviving.toDouble() * visible / extraTurretsTotal.toDouble()).toInt())
                .coerceIn(0, visible)
            val groupId = "${side.name}_turrets"
            val instances = List(visible) { i ->
                val destroyAt = if (i < lostVisible) {
                    val u = (0.30f + (i + 1).toFloat() / (lostVisible + 1) * 0.56f).coerceIn(0.26f, 0.88f)
                    (visualOrbitalDurationMs * u).toLong()
                } else {
                    null
                }
                HoloShipInstance(
                    id = "${groupId}_$i",
                    groupId = groupId,
                    side = side,
                    hull = null,
                    flagship = false,
                    baseFracX = 0.78f,
                    baseFracY = (0.28f + i * 0.14f).coerceIn(0.18f, 0.82f),
                    maneuverAmpX = 0f,
                    maneuverAmpY = 0f,
                    maneuverPhase = 0f,
                    maneuverFreq = 0f,
                    destroyAtVisualMs = destroyAt,
                )
            }
            result += HoloFormationGroup(
                id = groupId,
                side = side,
                hull = null,
                flagship = false,
                initialCount = extraTurretsTotal,
                survivingCount = extraTurretsSurviving,
                visibleCount = visible,
                baseFracX = 0.78f,
                baseFracY = 0.50f,
                weaponStyle = WeaponStyle.LASER,
                instances = instances,
            )
        }
    }

    addSide(
        side = BattleSide.ATTACKER,
        surviving = report.survivingAttackerShips,
        lost = report.attackerLosses.ships,
        extraTurretsTotal = 0,
        extraTurretsSurviving = 0,
    )
    addSide(
        side = BattleSide.DEFENDER,
        surviving = report.survivingDefenderShips,
        lost = report.defenderLosses.ships,
        extraTurretsTotal = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits,
        extraTurretsSurviving = report.survivingDefenderTurrets,
    )
    return result
}

/** [V63e] Генерирует детерминированный поток летящих трассеров строго между живыми кораблями. */
internal fun buildHoloVolleys(
    report: BattleReport,
    formation: List<HoloFormationGroup>,
    visualOrbitalDurationMs: Long,
): List<HoloVolley> {
    val attackers = formation.filter { it.side == BattleSide.ATTACKER }.flatMap { group ->
        group.instances.map { it to group.weaponStyle }
    }
    val defenders = formation.filter { it.side == BattleSide.DEFENDER }.flatMap { group ->
        group.instances.map { it to group.weaponStyle }
    }
    if (attackers.isEmpty() || defenders.isEmpty()) return emptyList()
    val seed = report.battleId.hashCode() and 0x7fffffff
    val volleys = mutableListOf<HoloVolley>()
    val startMs = (visualOrbitalDurationMs * 0.12f).toLong()
    val endMs = (visualOrbitalDurationMs * 0.88f).toLong()
    val stepMs = 175L
    var tick = 0
    var fireMs = startMs
    while (fireMs <= endMs) {
        val fromAttacker = tick % 2 == 0
        val shooters = (if (fromAttacker) attackers else defenders).filter { (inst, _) ->
            inst.destroyAtVisualMs == null || fireMs < inst.destroyAtVisualMs
        }
        val targets = (if (fromAttacker) defenders else attackers).filter { (inst, _) ->
            inst.destroyAtVisualMs == null || fireMs < inst.destroyAtVisualMs
        }
        if (shooters.isNotEmpty() && targets.isNotEmpty()) {
            val sIdx = (seed + tick * 7) % shooters.size
            val tIdx = (seed + tick * 13 + 3) % targets.size
            val (shooter, style) = shooters[sIdx]
            val (target, _) = targets[tIdx]
            val flightMs = when (style) {
                WeaponStyle.MISSILE -> 430L
                WeaponStyle.PLASMA -> 370L
                else -> 320L
            }
            volleys += HoloVolley(
                shooterId = shooter.id,
                targetId = target.id,
                fromSide = if (fromAttacker) BattleSide.ATTACKER else BattleSide.DEFENDER,
                style = style,
                fireMs = fireMs,
                flightMs = flightMs,
            )
        }
        tick++
        fireMs += stepMs + ((seed + tick * 29) % 70).toLong()
    }
    return volleys
}

/**
 * Отряды для голограммы: манёвры из событий боя, а для старых реплеев без
 * событий — статичная раскладка по составу сторон.
 */
internal fun buildHoloUnits(report: BattleReport, groundStartMs: Long?): List<HoloUnit> {
    val orbitalLimit = groundStartMs ?: Long.MAX_VALUE
    val maneuvers = report.events.filterIsInstance<SquadManeuver>()
        .filter { event ->
            event.timestampMs < orbitalLimit &&
                (event.shipType != null ||
                    (event.side == BattleSide.DEFENDER && event.troopType == null))
        }
    val fromManeuvers = maneuvers.map { event ->
        HoloUnit(
            id = event.squadId,
            side = event.side,
            hull = event.shipType?.hull,
            flagship = event.flagship,
            trajectory = event.trajectoryControlPoints.map { point ->
                Offset(point.x.toFloat(), point.z.toFloat())
            },
            startMs = event.timestampMs,
            durationMs = event.durationMs,
            fallback = Offset(if (event.side == BattleSide.ATTACKER) 0.25f else 0.70f, 0.5f),
        )
    }
    if (fromManeuvers.isNotEmpty()) return fromManeuvers

    // Fallback: по одному силуэту на класс корабля.
    val result = mutableListOf<HoloUnit>()
    val attackers = mergedShips(report.survivingAttackerShips, report.attackerLosses.ships)
    attackers.entries.sortedBy { it.key.id }.forEachIndexed { index, (ship, _) ->
        val flagship = ship.hull == ShipClass.CARRIER
        result += HoloUnit(
            id = "fallback_attacker_${ship.id}",
            side = BattleSide.ATTACKER,
            hull = ship.hull,
            flagship = flagship,
            trajectory = emptyList(),
            startMs = 0L,
            durationMs = 0L,
            fallback = Offset(
                if (flagship) 0.12f else 0.26f + (index % 3) * 0.04f,
                0.24f + (index % 5) * 0.13f,
            ),
        )
    }
    val defenders = mergedShips(report.survivingDefenderShips, report.defenderLosses.ships)
    defenders.entries.sortedBy { it.key.id }.forEachIndexed { index, (ship, _) ->
        val flagship = ship.hull == ShipClass.CARRIER
        result += HoloUnit(
            id = "fallback_defender_${ship.id}",
            side = BattleSide.DEFENDER,
            hull = ship.hull,
            flagship = flagship,
            trajectory = emptyList(),
            startMs = 0L,
            durationMs = 0L,
            fallback = Offset(
                if (flagship) 0.88f else 0.72f - (index % 3) * 0.04f,
                0.24f + (index % 5) * 0.13f,
            ),
        )
    }
    val turrets = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits
    if (turrets > 0) {
        result += HoloUnit(
            id = "fallback_defender_orbital_defense",
            side = BattleSide.DEFENDER,
            hull = null,
            flagship = false,
            trajectory = emptyList(),
            startMs = 0L,
            durationMs = 0L,
            fallback = Offset(0.77f, 0.56f),
        )
    }
    return result
}

/** Векторные силуэты классов на голограмме: носитель-флагман, эскорт, ПВО (0 аллокаций в DrawScope). */
internal fun DrawScope.drawHoloShipGlyph(
    hull: ShipClass?,
    center: Offset,
    facing: Float,
    color: Color,
    alpha: Float,
    flagship: Boolean,
    reusablePath: Path,
    styles: HoloCanvasStyles,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.01f) return
    val c = color.copy(alpha = a)
    val x = center.x
    val y = center.y
    val scale = if (flagship) 1.35f else 1f
    val strokeStyle = if (flagship) styles.stroke16 else styles.stroke12
    when (hull) {
        ShipClass.CARRIER -> {
            val length = 15.dp.toPx() * scale
            val half = 5.5.dp.toPx() * scale
            // Флагман: дополнительный пунктирный контур тыла.
            if (flagship) {
                drawCircle(
                    color = c.copy(alpha = a * 0.35f),
                    radius = length * 0.95f,
                    center = center,
                    style = styles.carrierRingDashStroke,
                )
            }
            reusablePath.reset()
            reusablePath.moveTo(x - length * facing, y - half)
            reusablePath.lineTo(x + length * 0.55f * facing, y - half * 0.6f)
            reusablePath.lineTo(x + length * facing, y)
            reusablePath.lineTo(x + length * 0.55f * facing, y + half * 0.6f)
            reusablePath.lineTo(x - length * facing, y + half)
            reusablePath.close()
            drawPath(reusablePath, c.copy(alpha = a * 0.20f))
            drawPath(reusablePath, c, style = strokeStyle)
            drawLine(
                c.copy(alpha = a * 0.65f),
                Offset(x - length * 0.7f * facing, y - half * 0.35f),
                Offset(x + length * 0.7f * facing, y - half * 0.35f),
                0.9.dp.toPx(),
            )
            drawLine(
                c.copy(alpha = a * 0.65f),
                Offset(x - length * 0.7f * facing, y + half * 0.35f),
                Offset(x + length * 0.7f * facing, y + half * 0.35f),
                0.9.dp.toPx(),
            )
            drawCircle(c, 1.6.dp.toPx(), Offset(x - length * 0.15f * facing, y))
        }
        ShipClass.FIGHTER -> {
            val length = 11.dp.toPx() * scale
            val half = 5.dp.toPx() * scale
            reusablePath.reset()
            reusablePath.moveTo(x + length * facing, y)
            reusablePath.lineTo(x - length * 0.8f * facing, y - half)
            reusablePath.lineTo(x - length * 0.35f * facing, y)
            reusablePath.lineTo(x - length * 0.8f * facing, y + half)
            reusablePath.close()
            drawPath(reusablePath, c.copy(alpha = a * 0.18f))
            drawPath(reusablePath, c, style = strokeStyle)
        }
        ShipClass.INTERCEPTOR -> {
            val length = 12.dp.toPx() * scale
            val half = 3.6.dp.toPx() * scale
            reusablePath.reset()
            reusablePath.moveTo(x + length * facing, y)
            reusablePath.lineTo(x - length * 0.7f * facing, y - half)
            reusablePath.lineTo(x - length * facing, y)
            reusablePath.lineTo(x - length * 0.7f * facing, y + half)
            reusablePath.close()
            drawPath(reusablePath, c.copy(alpha = a * 0.18f))
            drawPath(reusablePath, c, style = strokeStyle)
            drawLine(
                c.copy(alpha = a * 0.7f),
                Offset(x - length * 0.6f * facing, y),
                Offset(x + length * 0.6f * facing, y),
                0.9.dp.toPx(),
            )
        }
        ShipClass.BOMBER -> {
            val length = 9.dp.toPx() * scale
            val half = 4.6.dp.toPx() * scale
            reusablePath.reset()
            reusablePath.moveTo(x + length * facing, y - half * 0.5f)
            reusablePath.lineTo(x + length * 0.4f * facing, y - half)
            reusablePath.lineTo(x - length * facing, y - half)
            reusablePath.lineTo(x - length * facing, y + half)
            reusablePath.lineTo(x + length * 0.4f * facing, y + half)
            reusablePath.lineTo(x + length * facing, y + half * 0.5f)
            reusablePath.close()
            drawPath(reusablePath, c.copy(alpha = a * 0.18f))
            drawPath(reusablePath, c, style = strokeStyle)
            drawCircle(c.copy(alpha = a * 0.8f), 1.5.dp.toPx(), Offset(x - length * 0.75f * facing, y - half * 0.45f))
            drawCircle(c.copy(alpha = a * 0.8f), 1.5.dp.toPx(), Offset(x - length * 0.75f * facing, y + half * 0.45f))
        }
        ShipClass.CARGO -> {
            val length = 8.dp.toPx() * scale
            val half = 3.6.dp.toPx() * scale
            drawRect(
                color = c.copy(alpha = a * 0.18f),
                topLeft = Offset(x - length, y - half),
                size = Size(length * 2f, half * 2f),
            )
            drawRect(
                color = c,
                topLeft = Offset(x - length, y - half),
                size = Size(length * 2f, half * 2f),
                style = strokeStyle,
            )
        }
        null -> {
            // Орбитальная оборона: основание, стволы и сектор захвата.
            drawCircle(c.copy(alpha = a * 0.14f), 5.4.dp.toPx(), center)
            drawCircle(c, 4.6.dp.toPx(), center, style = strokeStyle)
            drawCircle(c.copy(alpha = a * 0.55f), 1.6.dp.toPx(), center)
            drawLine(
                c,
                Offset(x - 1.8.dp.toPx() * facing, y),
                Offset(x + 7.dp.toPx() * facing, y - 2.6.dp.toPx()),
                1.2.dp.toPx(),
            )
            drawLine(
                c,
                Offset(x - 1.8.dp.toPx() * facing, y),
                Offset(x + 7.dp.toPx() * facing, y + 2.6.dp.toPx()),
                1.2.dp.toPx(),
            )
            drawArc(
                color = c.copy(alpha = a * 0.45f),
                startAngle = if (facing > 0f) 120f else 300f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(x - 8.dp.toPx(), y - 8.dp.toPx()),
                size = Size(16.dp.toPx(), 16.dp.toPx()),
                style = styles.stroke09,
            )
        }
    }
}
