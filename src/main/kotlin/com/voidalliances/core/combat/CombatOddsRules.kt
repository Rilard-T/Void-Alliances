package com.voidalliances.core.combat

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ScoutFreshness
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState

/** Итоговая оценка исхода боя до вылета. */
enum class CombatOddsVerdict(val label: String) {
    OVERWHELMING("ПРЕВОСХОДСТВО"),
    ADVANTAGE("ПРЕИМУЩЕСТВО"),
    EVEN("РАВНЫЕ СИЛЫ"),
    RISKY("ВЫСОКИЙ РИСК"),
    CRITICAL("КРИТИЧЕСКИЙ РИСК")
}

/**
 * Детерминированная оценка шансов боя до вылета.
 *
 * @property attackerPower суммарная боевая мощь атакующего.
 * @property defenderPower суммарная боевая мощь защитника.
 * @property ratio отношение мощи атакующего к мощи защитника.
 * @property verdict ступень вердикта с готовой русской меткой.
 * @property advice короткий русский совет игроку.
 */
data class CombatOddsEstimate(
    val attackerPower: Double,
    val defenderPower: Double,
    val ratio: Double,
    val verdict: CombatOddsVerdict,
    val advice: String,
    /** [V66a-2] Свежесть разведданных, на которых построен прогноз. */
    val intelFreshness: ScoutFreshness = ScoutFreshness.FRESH,
    /** [V71a] Краткая тактическая подсказка по контр-составу (строго `null` без разведки). */
    val tacticalHint: String? = null
) {
    /** [V66a-2] Прогноз без разведки: нужна тактическая разведка. */
    val requiresRecon: Boolean
        get() = intelFreshness == ScoutFreshness.NONE
}

/**
 * Чистый калькулятор шансов боя до вылета.
 *
 * Использует реальные характеристики [CombatCatalog]/[ShipType.stats],
 * фракционные бонусы и технологический множитель защиты [TechTree.defenseMultiplier].
 * Без случайности и без зависимостей от UI/сервера.
 */
object CombatOddsRules {

    /** Доля живучести (HP + щит) в оценке мощи отряда. */
    private const val DURABILITY_WEIGHT = 0.5

    private const val OVERWHELMING_RATIO = 2.0
    private const val ADVANTAGE_RATIO = 1.25
    private const val EVEN_RATIO = 0.85
    private const val RISKY_RATIO = 0.55

    /** Оценка боя у аномалии по её реальному пресету охраны. */
    fun estimateAnomalyBattle(
        anomaly: SpaceAnomaly,
        attackerShips: Map<ShipType, Int>,
        attackerFaction: Faction,
        attackerTech: TechTreeState = TechTreeState(),
        defenderTech: TechTreeState = TechTreeState(),
        revealComposition: Boolean = true
    ): CombatOddsEstimate {
        if (anomaly.guardFleet.isEmpty()) {
            val hasAttackers = shipPower(attackerShips, attackerFaction, attackerTech, 1.0) > 0.0
            return CombatOddsEstimate(
                attackerPower = shipPower(attackerShips, attackerFaction, attackerTech, 1.0),
                defenderPower = 0.0,
                ratio = if (hasAttackers) 99.0 else 1.0,
                verdict = CombatOddsVerdict.OVERWHELMING,
                advice = "Охраны нет: цель можно занять без боя."
            )
        }
        return estimateSpaceBattle(
            attackerShips = attackerShips,
            defenderShips = anomaly.guardFleet,
            attackerFaction = attackerFaction,
            defenderFaction = anomaly.guardFaction,
            defenderDefenseMultiplier = anomaly.guardDefenseMultiplier,
            attackerTech = attackerTech,
            defenderTech = defenderTech,
            revealComposition = revealComposition
        )
    }

    /** Оценка космического боя: аномалия или орбита твёрдой планеты. */
    fun estimateSpaceBattle(
        attackerShips: Map<ShipType, Int>,
        defenderShips: Map<ShipType, Int>,
        attackerFaction: Faction,
        defenderFaction: Faction,
        defenderTurretLevel: Int = 0,
        defenderDefenseMultiplier: Double = 1.0,
        attackerTech: TechTreeState = TechTreeState(),
        defenderTech: TechTreeState = TechTreeState(),
        orbitalCapture: Boolean = false,
        revealComposition: Boolean = true
    ): CombatOddsEstimate {
        val attackerPower = shipPower(attackerShips, attackerFaction, attackerTech, 1.0)
        val defenderPower = shipPower(defenderShips, defenderFaction, defenderTech, defenderDefenseMultiplier) +
            turretPower(defenderTurretLevel, defenderFaction, defenderTech, defenderDefenseMultiplier)
        val ratio = ratioOf(attackerPower, defenderPower)
        val verdict = verdictFor(ratio)
        val advice = adviceFor(verdict)
        val hint = tacticalCounterHint(
            defenderShips = defenderShips,
            intelFreshness = if (revealComposition) ScoutFreshness.FRESH else ScoutFreshness.NONE,
            revealAllowed = revealComposition
        )
        return CombatOddsEstimate(
            attackerPower = attackerPower,
            defenderPower = defenderPower,
            ratio = ratio,
            verdict = verdict,
            advice = advice,
            tacticalHint = hint
        )
    }

    /**
     * Оценка штурма твёрдой планеты: орбитальные силы и оборона против флота,
     * турелей и гарнизона, затем 4-секторный наземный штурм.
     *
     * [V66a-1] Газовый гигант (GOFA) не захватывается: единый монолитный цикл
     * действует только для твёрдых планет.
     */
    fun estimatePlanetAssault(
        planet: Planet,
        attackerShips: Map<ShipType, Int>,
        attackerTroops: Map<TroopType, Int> = emptyMap(),
        attackerFaction: Faction,
        defenderFaction: Faction,
        attackerTech: TechTreeState = TechTreeState(),
        defenderTech: TechTreeState = TechTreeState(),
        defenderDefenseMultiplier: Double = 1.0,
        scoutFreshness: ScoutFreshness = ScoutFreshness.FRESH
    ): CombatOddsEstimate {
        if (!planet.isCapturable) {
            return CombatOddsEstimate(
                attackerPower = shipPower(attackerShips, attackerFaction, attackerTech, 1.0),
                defenderPower = 0.0,
                ratio = 0.0,
                verdict = CombatOddsVerdict.CRITICAL,
                advice = if (planet.isPulsarDebris) {
                    com.voidalliances.core.economy.PlanetBuildingRules.PULSAR_COLONIZE_BLOCK_REASON
                } else {
                    "Газовый гигант нельзя захватить: это ориентир системы и источник газовых аномалий."
                }
            )
        }
        val attackerOrbital = shipPower(attackerShips, attackerFaction, attackerTech, 1.0)
        val defenderOrbital = shipPower(
            planet.stationedFleet,
            defenderFaction,
            defenderTech,
            defenderDefenseMultiplier
        ) + turretPower(turretLevel(planet), defenderFaction, defenderTech, defenderDefenseMultiplier)
        val attackerGround = troopPower(attackerTroops, attackerFaction, attackerTech, 1.0)
        val defenderGround = troopPower(planet.garrison, defenderFaction, defenderTech, defenderDefenseMultiplier)
        val hasTroops = attackerTroops.values.any { it > 0 }

        val attackerPower = attackerOrbital + if (hasTroops) attackerGround else 0.0
        val defenderPower = defenderOrbital + defenderGround
        val ratio = ratioOf(attackerPower, defenderPower)
        val verdict = if (!hasTroops) CombatOddsVerdict.CRITICAL else verdictFor(ratio)
        val advice = when {
            !hasTroops ->
                "Для захвата твёрдой планеты нужен десант: без него планету не занять."
            attackerGround < defenderGround && attackerOrbital >= defenderOrbital ->
                "Не хватает десанта против гарнизона защитника."
            else -> adviceFor(verdict)
        }
        val hint = tacticalCounterHint(
            defenderShips = planet.stationedFleet,
            intelFreshness = scoutFreshness,
            revealAllowed = scoutFreshness != ScoutFreshness.NONE
        )
        val estimate = CombatOddsEstimate(
            attackerPower = attackerPower,
            defenderPower = defenderPower,
            ratio = ratio,
            verdict = verdict,
            advice = advice,
            tacticalHint = hint
        )
        return applyScoutIntel(estimate, scoutFreshness)
    }

    /**
     * [V71a] Короткая тактическая подсказка по контр-матрице (`×1.45`) для
     * разведанной цели с явным перекосом состава. Строго без спойлеров:
     * при `NONE` или скрытой охране всегда возвращает `null`.
     */
    fun tacticalCounterHint(
        defenderShips: Map<ShipType, Int>,
        intelFreshness: ScoutFreshness,
        revealAllowed: Boolean = true
    ): String? {
        if (!revealAllowed || intelFreshness == ScoutFreshness.NONE) return null
        val countsByHull = linkedMapOf<ShipClass, Int>()
        defenderShips.forEach { (ship, count) ->
            if (count > 0 && ship.hull != ShipClass.CARGO) {
                countsByHull[ship.hull] = (countsByHull[ship.hull] ?: 0) + count
            }
        }
        val total = countsByHull.values.sum()
        if (total <= 0) return null
        val bombers = countsByHull[ShipClass.BOMBER] ?: 0
        val fighters = countsByHull[ShipClass.FIGHTER] ?: 0
        val interceptors = countsByHull[ShipClass.INTERCEPTOR] ?: 0
        val carriers = countsByHull[ShipClass.CARRIER] ?: 0
        val bomberShare = bombers.toDouble() / total
        val fighterShare = fighters.toDouble() / total
        val interceptorShare = interceptors.toDouble() / total
        val carrierShare = carriers.toDouble() / total
        return when {
            bombers >= 1 && bomberShare >= 0.35 ->
                "У цели бомбардировщики — прикройте флагман истребителями (×1.45)"
            fighters >= 2 && fighterShare >= 0.45 ->
                "У цели много истребителей — перехватчики получат контр-бонус ×1.45"
            interceptors >= 2 && interceptorShare >= 0.45 ->
                "У цели перехватчики — держите строй вокруг носителя-флагмана (×1.45)"
            carriers >= 1 && carrierShare >= 0.35 ->
                "У цели тяжёлый носитель — добавьте бомбардировщики для прорыва (×1.45)"
            else -> null
        }
    }

    /**
     * [V66a-2] Учитывает свежесть разведки в готовом прогнозе боя.
     *
     * При [ScoutFreshness.NONE] прогноз явно требует разведку и очищает
     * тактическую подсказку, исключая спойлеры о скрытом составе.
     */
    fun applyScoutIntel(
        estimate: CombatOddsEstimate,
        freshness: ScoutFreshness
    ): CombatOddsEstimate = when (freshness) {
        ScoutFreshness.NONE -> estimate.copy(
            intelFreshness = ScoutFreshness.NONE,
            advice = "Нужна разведка: точный состав обороны неизвестен. Отправьте разведку на планету.",
            tacticalHint = null
        )
        ScoutFreshness.STALE -> estimate.copy(
            intelFreshness = ScoutFreshness.STALE,
            advice = estimate.advice + " Данные разведки устарели: обновите разведку."
        )
        ScoutFreshness.AGING -> estimate.copy(
            intelFreshness = ScoutFreshness.AGING,
            advice = estimate.advice + " Данные разведки устаревают: обновите разведку."
        )
        ScoutFreshness.FRESH -> estimate.copy(intelFreshness = ScoutFreshness.FRESH)
    }

    private fun ratioOf(attackerPower: Double, defenderPower: Double): Double {
        if (defenderPower <= 1e-9) return if (attackerPower > 1e-9) 99.0 else 1.0
        return (attackerPower / defenderPower).coerceAtLeast(0.0)
    }

    private fun verdictFor(ratio: Double): CombatOddsVerdict = when {
        ratio >= OVERWHELMING_RATIO -> CombatOddsVerdict.OVERWHELMING
        ratio >= ADVANTAGE_RATIO -> CombatOddsVerdict.ADVANTAGE
        ratio >= EVEN_RATIO -> CombatOddsVerdict.EVEN
        ratio >= RISKY_RATIO -> CombatOddsVerdict.RISKY
        else -> CombatOddsVerdict.CRITICAL
    }

    private fun adviceFor(verdict: CombatOddsVerdict): String = when (verdict) {
        CombatOddsVerdict.OVERWHELMING -> "Победа ожидаема с минимальными потерями."
        CombatOddsVerdict.ADVANTAGE -> "Преимущество на вашей стороне, но потери возможны."
        CombatOddsVerdict.EVEN -> "Равные силы: исход решит деталь боя, возможны тяжёлые потери."
        CombatOddsVerdict.RISKY -> "Высокий риск: флот может не одолеть защиту."
        CombatOddsVerdict.CRITICAL -> "Критический риск: не хватает сил, возможна потеря флота."
    }

    private fun shipPower(
        ships: Map<ShipType, Int>,
        faction: Faction,
        tech: TechTreeState,
        defenseMultiplier: Double
    ): Double {
        val techDefense = TechTree.defenseMultiplier(tech)
        val defMult = defenseMultiplier.coerceAtLeast(0.1)
        return ships.entries.sumOf { (ship, count) ->
            if (ship.hull == ShipClass.CARGO || count <= 0) return@sumOf 0.0
            val stats = CombatCatalog.shipStats(ship, faction)
            val durability = (stats.hp + stats.shield) * techDefense * defMult
            count * (stats.damage + durability * DURABILITY_WEIGHT)
        }
    }

    private fun troopPower(
        troops: Map<TroopType, Int>,
        faction: Faction,
        tech: TechTreeState,
        defenseMultiplier: Double
    ): Double {
        val techDefense = TechTree.defenseMultiplier(tech)
        val defMult = defenseMultiplier.coerceAtLeast(0.1)
        return troops.entries.sumOf { (troop, count) ->
            if (count <= 0) return@sumOf 0.0
            val stats = CombatCatalog.troopStats(troop, faction)
            val durability = (stats.hp + stats.shield) * techDefense * defMult
            count * (stats.damage + durability * DURABILITY_WEIGHT)
        }
    }

    private fun turretPower(
        level: Int,
        faction: Faction,
        tech: TechTreeState,
        defenseMultiplier: Double
    ): Double {
        if (level <= 0) return 0.0
        val stats = CombatCatalog.orbitalDefenseStats(faction)
        val defMult = defenseMultiplier.coerceAtLeast(0.1)
        val durability = (stats.hp + stats.shield) * TechTree.defenseMultiplier(tech) * defMult
        return level * (stats.damage + durability * DURABILITY_WEIGHT)
    }

    private fun turretLevel(planet: Planet): Int =
        planet.slots
            .filter { it.type == BuildingType.ORBITAL_DEFENSE }
            .maxOfOrNull { it.level } ?: 0
}
