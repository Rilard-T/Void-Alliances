package com.voidalliances.core.combat

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.BattleDamageTier
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.Planet
import kotlin.random.Random

/** Итог наземной фазы: секторы, мягкий урон зданиям и обновлённая планета. */
data class GroundAssaultOutcome(
    val sectors: List<GroundSectorReport>,
    val buildingDamage: List<BuildingDamageReport>,
    val planet: Planet,
    val tier: BattleDamageTier
) {
    val capturedSectors: Int get() = sectors.count { it.status == GroundSectorStatus.CAPTURED }
    val breachedSectors: Int get() = sectors.count { it.status == GroundSectorStatus.BREACHED }
}

/**
 * Детерминированный расчёт четырёх тактических секторов `GROUND ASSAULT`.
 *
 * Секторы жёстко привязаны к реальным постройкам планеты
 * ([GroundSectorId.buildingTypes]), поэтому отчёт и реплей показывают урон
 * именно тем узлам, которые на ней есть. Урон ступенчатый, из
 * [BalanceConfig.BattleDamageRules]: 5–10% — лёгкий налёт/отбитая атака,
 * 15–20% — тяжёлый бой и прорыв части секторов, 30–40% — захват или глубокий
 * рейд. Здание никогда не сносится в ноль и не теряет уровень.
 *
 * Вся случайность берётся из отдельного `Random(seed xor MAGIC)`, чтобы не
 * сдвигать последовательность бросков боевого движка и реплей.
 */
object GroundAssault {

    private const val SEED_MIX = 0x5A17C0DEL

    fun resolve(
        planet: Planet,
        seed: Long,
        /** Был ли наземный бой (десант высадился и гарнизон сопротивлялся). */
        groundFought: Boolean,
        /** Победил ли атакующий в наземной фазе. */
        groundWonByAttacker: Boolean,
        /** Победил ли атакующий на орбите. */
        spaceWonByAttacker: Boolean,
        /** Захвачена ли планета по итогам боя. */
        captured: Boolean,
        rules: BalanceConfig.BattleDamageRules = BalanceConfig.BattleDamageRules()
    ): GroundAssaultOutcome {
        val tier = damageTier(
            captured = captured,
            groundWonByAttacker = groundWonByAttacker,
            spaceWonByAttacker = spaceWonByAttacker,
            groundFought = groundFought
        )
        val range = rules.percentRange(tier).let { if (it.first <= it.last) it else it.last..it.first }
        val rng = Random(seed xor SEED_MIX)

        // Статусы секторов: захват — все секторы падают; тяжёлый бой — прорыв
        // половины (детерминированно выбираем какие); лёгкий — один прорыв.
        val attackOrder = GroundSectorId.entries.shuffledDeterministic(rng)
        val breachedCount = when (tier) {
            BattleDamageTier.DECISIVE -> GroundSectorId.entries.size
            BattleDamageTier.HEAVY -> 2
            BattleDamageTier.LIGHT -> if (groundFought) 1 else 0
        }
        val breachedSet = if (breachedCount >= GroundSectorId.entries.size) {
            GroundSectorId.entries.toSet()
        } else {
            attackOrder.take(breachedCount).toSet()
        }

        val damagedSlots = mutableMapOf<Int, Int>()
        val buildingReports = mutableListOf<BuildingDamageReport>()
        val sectors = GroundSectorId.entries.map { sector ->
            val slots = planet.slots
                .filter { slot -> slot.type != null && slot.type in sector.buildingTypes && slot.level > 0 }
            val breached = sector in breachedSet
            val status = when {
                captured && breached -> GroundSectorStatus.CAPTURED
                captured -> GroundSectorStatus.HELD
                breached -> GroundSectorStatus.BREACHED
                else -> GroundSectorStatus.HELD
            }
            // Повреждённый сектор получает урон своей ступени; удержанный —
            // только если урон был лёгким налётом (5–10%).
            val sectorDamage = when {
                breached -> rng.nextInt(range.first, range.last + 1)
                tier == BattleDamageTier.LIGHT && groundFought -> rng.nextInt(range.first, range.last + 1)
                else -> 0
            }
            slots.forEach { slot ->
                if (sectorDamage > 0) {
                    // HQ не теряет больше 40%: даже глубокий рейд не ломает штаб.
                    val damage = sectorDamage.coerceIn(0, 40)
                    damagedSlots[slot.slotId] = damage
                    buildingReports += BuildingDamageReport(
                        slotId = slot.slotId,
                        buildingName = slot.type?.displayName ?: "",
                        damagePercent = damage,
                        integrityPercent = (100 - damage).coerceIn(1, 100),
                        sector = sector
                    )
                }
            }
            GroundSectorReport(
                sector = sector,
                status = status,
                buildings = slots.mapNotNull { it.type?.displayName },
                slotIds = slots.map { it.slotId },
                damagePercent = sectorDamage
            )
        }

        val updatedPlanet = if (damagedSlots.isEmpty()) {
            planet
        } else {
            planet.copy(
                slots = planet.slots.map { slot ->
                    val damage = damagedSlots[slot.slotId] ?: return@map slot
                    if (slot.level <= 0) {
                        slot
                    } else {
                        slot.copy(integrity = (slot.integrity - damage).coerceIn(1, 100))
                    }
                }
            )
        }

        return GroundAssaultOutcome(
            sectors = sectors,
            buildingDamage = buildingReports.sortedWith(compareBy({ it.slotId }, { it.buildingName })),
            planet = updatedPlanet,
            tier = tier
        )
    }

    /** Ступень урона строго по исходу боя. */
    fun damageTier(
        captured: Boolean,
        groundWonByAttacker: Boolean,
        spaceWonByAttacker: Boolean,
        groundFought: Boolean
    ): BattleDamageTier = when {
        captured -> BattleDamageTier.DECISIVE
        // Орбиту удержал защитник — это отбитая атака/лёгкий налёт, даже если
        // выжившие успели высадиться: глубокого урона инфраструктуре нет.
        !spaceWonByAttacker -> BattleDamageTier.LIGHT
        groundWonByAttacker -> BattleDamageTier.HEAVY
        groundFought -> BattleDamageTier.HEAVY
        else -> BattleDamageTier.LIGHT
    }

    /** Гарантированный диапазон урона ступени из конфига (для UI и тестов). */
    fun rangeOf(tier: BattleDamageTier, rules: BalanceConfig.BattleDamageRules): IntRange =
        rules.percentRange(tier)

    /** Детерминированная перестановка без `Math.random()`. */
    private fun <T> List<T>.shuffledDeterministic(rng: Random): List<T> {
        val copy = toMutableList()
        for (index in copy.lastIndex downTo 1) {
            val swap = rng.nextInt(index + 1)
            val value = copy[index]
            copy[index] = copy[swap]
            copy[swap] = value
        }
        return copy
    }

    /** Целостность слота 0..100 (для UI и отчёта). */
    fun integrityOf(slot: BuildingSlot): Int = slot.integrity.coerceIn(0, 100)
}
