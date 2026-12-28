package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ResourceBonus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PlanetRatingRulesTest {

    private fun planet(
        biome: Biome = Biome.TERRAN,
        bonus: ResourceBonus = ResourceBonus()
    ) = Planet(
        id = "planet_rating",
        systemId = "system_sol",
        ownerId = "player_local",
        name = "Rating Test",
        biome = biome,
        resourceBonus = bonus
    )

    @Test
    fun `star thresholds hit every boundary from one to five`() {
        assertEquals(1, PlanetRatingRules.starsFor(0.0))
        assertEquals(1, PlanetRatingRules.starsFor(0.7999))
        assertEquals(2, PlanetRatingRules.starsFor(0.80))
        assertEquals(2, PlanetRatingRules.starsFor(0.9499))
        assertEquals(3, PlanetRatingRules.starsFor(0.95))
        assertEquals(3, PlanetRatingRules.starsFor(1.0999))
        assertEquals(4, PlanetRatingRules.starsFor(1.10))
        assertEquals(4, PlanetRatingRules.starsFor(1.2499))
        assertEquals(5, PlanetRatingRules.starsFor(1.25))
        assertEquals(5, PlanetRatingRules.starsFor(2.0))
        assertEquals(1, PlanetRatingRules.starsFor(Double.NaN))
    }

    @Test
    fun `gas profile planet covers all five star levels via planet bonus`() {
        // TERRAN профилируется на GAS: базовый множитель 1.10 у AEGIS.
        val bonuses = listOf(-0.50, -0.20, -0.10, 0.0, 0.20)
        val expectedStars = listOf(1, 2, 3, 4, 5)
        bonuses.zip(expectedStars).forEach { (gasBonus, expected) ->
            val rating = PlanetRatingRules.evaluate(
                planet(biome = Biome.TERRAN, bonus = ResourceBonus(gasPercent = gasBonus)),
                Faction.AEGIS
            )
            assertEquals(expected, rating.stars.gas, "gasBonus=$gasBonus")
        }
    }

    @Test
    fun `biome efficiency depends on real biome and faction coefficients`() {
        val terran = planet(biome = Biome.TERRAN)
        val aegis = PlanetRatingRules.evaluate(terran, Faction.AEGIS)
        val vespera = PlanetRatingRules.evaluate(terran, Faction.VESPERA)
        val xylar = PlanetRatingRules.evaluate(terran, Faction.XYLAR)

        assertEquals(BiomeEfficiencyTier.OPTIMAL, aegis.biome.tier)
        assertTrue(aegis.biome.statusLabel.startsWith("Оптимальный биом · "))
        assertEquals(BiomeEfficiencyTier.OPTIMAL, vespera.biome.tier)
        // VESPERA получает реальный +15% к добыче, значит процент выше.
        assertTrue(vespera.biome.percent > aegis.biome.percent)
        assertEquals(BiomeEfficiencyTier.COMPLEX, xylar.biome.tier)
        assertTrue(xylar.biome.statusLabel.startsWith("Сложный биом · "))
        // AEGIS и VESPERA без бонуса фракции дают одинаковые множители.
        assertEquals(aegis.biome.percent, PlanetRatingRules.evaluate(terran, Faction.XYLAR).biome.percent)

        val ice = PlanetRatingRules.evaluate(planet(biome = Biome.ICE), Faction.AEGIS)
        assertEquals(BiomeEfficiencyTier.NEUTRAL, ice.biome.tier)
        assertTrue(ice.biome.statusLabel.startsWith("Нейтральный биом · "))

        val toxic = planet(biome = Biome.TOXIC)
        assertEquals(BiomeEfficiencyTier.OPTIMAL, PlanetRatingRules.evaluate(toxic, Faction.XYLAR).biome.tier)
        assertEquals(BiomeEfficiencyTier.COMPLEX, PlanetRatingRules.evaluate(toxic, Faction.AEGIS).biome.tier)
    }

    @Test
    fun `evaluation is deterministic and reflects config multipliers`() {
        val planet = planet(
            biome = Biome.DESERT,
            bonus = ResourceBonus(metalPercent = 0.05, gasPercent = 0.0, crystalsPercent = 0.10)
        )
        val first = PlanetRatingRules.evaluate(planet, Faction.VESPERA)
        val second = PlanetRatingRules.evaluate(planet, Faction.VESPERA)
        assertEquals(first, second)
        assertEquals(first.stars, second.stars)

        val boosted = BalanceConfig(production = BalanceConfig.ProductionRules(metalMultiplier = 1.5))
        val boostedRating = PlanetRatingRules.evaluate(planet, Faction.VESPERA, boosted)
        assertEquals(PlanetRatingRules.MAX_STARS, boostedRating.stars.metal)
        assertNotEquals(first.stars.metal, boostedRating.stars.metal)
    }
}
