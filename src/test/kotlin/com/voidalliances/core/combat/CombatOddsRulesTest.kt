package com.voidalliances.core.combat

import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CombatOddsRulesTest {

    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val bomber = ShipType(ShipClass.BOMBER, ShipTier.MK1)

    private fun planet(
        biome: Biome = Biome.TERRAN,
        fleet: Map<ShipType, Int> = emptyMap(),
        garrison: Map<TroopType, Int> = emptyMap(),
        turretLevel: Int = 0
    ): Planet = Planet(
        id = "planet_test",
        systemId = "system_test",
        ownerId = "npc",
        name = "Тестовая",
        biome = biome,
        slots = if (turretLevel > 0) {
            listOf(BuildingSlot(slotId = 10, type = BuildingType.ORBITAL_DEFENSE, level = turretLevel))
        } else {
            emptyList()
        },
        garrison = garrison,
        stationedFleet = fleet
    )

    @Test
    fun `space odds verdict is monotonic from CRITICAL to OVERWHELMING`() {
        val defender = mapOf(fighter to 3, interceptor to 2)
        val counts = listOf(1, 2, 4, 8, 20, 50, 120)
        val verdicts = counts.map { count ->
            CombatOddsRules.estimateSpaceBattle(
                attackerShips = mapOf(fighter to count, interceptor to count),
                defenderShips = defender,
                attackerFaction = Faction.AEGIS,
                defenderFaction = Faction.PIRATES
            ).verdict
        }
        val ordinals = verdicts.map { it.ordinal }
        assertEquals(ordinals.sortedDescending(), ordinals, "Вердикт не должен ухудшаться при росте флота: $verdicts")
        assertEquals(CombatOddsVerdict.CRITICAL, verdicts.first())
        assertEquals(CombatOddsVerdict.OVERWHELMING, verdicts.last())
        assertEquals("КРИТИЧЕСКИЙ РИСК", CombatOddsVerdict.CRITICAL.label)
        assertEquals("ПРЕВОСХОДСТВО", CombatOddsVerdict.OVERWHELMING.label)
        assertEquals("ПРЕИМУЩЕСТВО", CombatOddsVerdict.ADVANTAGE.label)
        assertEquals("РАВНЫЕ СИЛЫ", CombatOddsVerdict.EVEN.label)
        assertEquals("ВЫСОКИЙ РИСК", CombatOddsVerdict.RISKY.label)
    }

    @Test
    fun `orbital defense and garrison increase defender power`() {
        val bare = planet()
        val fortified = planet(
            fleet = mapOf(fighter to 2),
            garrison = mapOf(TroopType.INFANTRY to 6),
            turretLevel = 3
        )
        val attackerShips = mapOf(bomber to 4, fighter to 6)
        val attackerTroops = mapOf(TroopType.INFANTRY to 8)
        val estimateBare = CombatOddsRules.estimatePlanetAssault(
            planet = bare,
            attackerShips = attackerShips,
            attackerTroops = attackerTroops,
            attackerFaction = Faction.AEGIS,
            defenderFaction = Faction.XYLAR
        )
        val estimateFortified = CombatOddsRules.estimatePlanetAssault(
            planet = fortified,
            attackerShips = attackerShips,
            attackerTroops = attackerTroops,
            attackerFaction = Faction.AEGIS,
            defenderFaction = Faction.XYLAR
        )
        assertTrue(
            estimateFortified.defenderPower > estimateBare.defenderPower,
            "Турели, флот и гарнизон должны повышать мощь защитника"
        )
        assertTrue(estimateFortified.ratio < estimateBare.ratio)

        // Без десанта твёрдую планету не захватить: совет прямо говорит об этом.
        val noTroops = CombatOddsRules.estimatePlanetAssault(
            planet = fortified,
            attackerShips = attackerShips,
            attackerTroops = emptyMap(),
            attackerFaction = Faction.AEGIS,
            defenderFaction = Faction.XYLAR
        )
        assertEquals(CombatOddsVerdict.CRITICAL, noTroops.verdict)
        assertTrue(noTroops.advice.contains("десант"), "Совет должен указывать на нехватку десанта: ${noTroops.advice}")
    }

    @Test
    fun `gas giant capture needs no troops`() {
        val solid = planet(
            biome = Biome.TERRAN,
            fleet = emptyMap(),
            garrison = mapOf(TroopType.MECH to 2)
        )
        val gasGiant = planet(
            biome = Biome.GAS_GIANT,
            fleet = emptyMap(),
            garrison = mapOf(TroopType.MECH to 2)
        )
        val attackerShips = mapOf(fighter to 6, interceptor to 4)

        val gasEstimate = CombatOddsRules.estimatePlanetAssault(
            planet = gasGiant,
            attackerShips = attackerShips,
            attackerTroops = emptyMap(),
            attackerFaction = Faction.AEGIS,
            defenderFaction = Faction.XYLAR
        )
        assertEquals(CombatOddsVerdict.OVERWHELMING, gasEstimate.verdict)
        assertTrue(
            gasEstimate.advice.contains("десант не требуется"),
            "Для газового гиганта десант не требуется: ${gasEstimate.advice}"
        )
        assertEquals(0.0, gasEstimate.defenderPower, "Гарнизон газового гиганта не участвует в захвате орбиты")

        val solidEstimate = CombatOddsRules.estimatePlanetAssault(
            planet = solid,
            attackerShips = attackerShips,
            attackerTroops = emptyMap(),
            attackerFaction = Faction.AEGIS,
            defenderFaction = Faction.XYLAR
        )
        assertEquals(CombatOddsVerdict.CRITICAL, solidEstimate.verdict)
        assertTrue(solidEstimate.advice.contains("десант"))
    }

    @Test
    fun `anomaly estimate uses real guard fleet and has no spoiler ambush label`() {
        val anomaly = SpaceAnomaly(
            id = "anom_open",
            systemId = "system_sol",
            type = AnomalyType.PIRATE_AMBUSH,
            expiresAt = 2_000_000L,
            guardFleet = SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_GUARD,
            guardFaction = Faction.PIRATES,
            guardDefenseMultiplier = SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_DEFENSE_MULT
        )
        assertTrue(anomaly.guardFleet.isNotEmpty(), "Открытая боевая точка показывает охрану заранее")
        val estimate = CombatOddsRules.estimateAnomalyBattle(
            anomaly = anomaly,
            attackerShips = mapOf(fighter to 5, interceptor to 3),
            attackerFaction = Faction.AEGIS
        )
        assertTrue(estimate.attackerPower > 0.0)
        assertTrue(estimate.defenderPower > 0.0)
        assertTrue(estimate.verdict != CombatOddsVerdict.CRITICAL)
        assertTrue(estimate.advice.isNotBlank())

        // Открытая пиратская точка с видимым флотом не должна называться «засадой».
        AnomalyType.entries.forEach { type ->
            assertFalse(
                type.displayName.uppercase().contains("ЗАСАДА"),
                "Название открытой точки не должно быть спойлерным: ${type.name} -> ${type.displayName}"
            )
        }
        assertTrue(
            AnomalyType.PIRATE_AMBUSH.displayName == "Пиратский патруль" ||
                AnomalyType.PIRATE_AMBUSH.displayName == "Пиратская застава"
        )
        assertFalse(anomaly.asBattlePlanet().name.uppercase().contains("ЗАСАДА"))
    }
}
