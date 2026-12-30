package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlanetSize
import com.voidalliances.core.model.ResourceBonus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PlanetRatingRulesTest {

    private fun planet(
        biome: Biome = Biome.TERRAN,
        bonus: ResourceBonus = ResourceBonus(),
        id: String = "planet_rating"
    ) = Planet(
        id = id,
        systemId = "system_sol",
        ownerId = "player_local",
        name = "Rating Test",
        biome = biome,
        planetSize = PlanetSize.MEDIUM,
        resourceBonus = bonus
    )

    @Test
    fun `star thresholds hit every boundary from zero to five`() {
        assertEquals(0, PlanetRatingRules.starsFor(0.0))
        assertEquals(0, PlanetRatingRules.starsFor(-1.0))
        assertEquals(0, PlanetRatingRules.starsFor(Double.NaN))
        assertEquals(1, PlanetRatingRules.starsFor(0.0001))
        assertEquals(1, PlanetRatingRules.starsFor(0.7999))
        assertEquals(2, PlanetRatingRules.starsFor(0.80))
        assertEquals(2, PlanetRatingRules.starsFor(0.9499))
        assertEquals(3, PlanetRatingRules.starsFor(0.95))
        assertEquals(3, PlanetRatingRules.starsFor(1.0999))
        assertEquals(4, PlanetRatingRules.starsFor(1.10))
        assertEquals(4, PlanetRatingRules.starsFor(1.2499))
        assertEquals(5, PlanetRatingRules.starsFor(1.25))
        assertEquals(5, PlanetRatingRules.starsFor(2.0))
    }

    @Test
    fun `only gas giants have zero stars and gas giant gets five-star gas`() {
        val giant = PlanetRatingRules.evaluate(planet(biome = Biome.GAS_GIANT), Faction.AEGIS)
        assertEquals(0, giant.stars.metal)
        assertEquals(0, giant.stars.crystals)
        assertEquals(5, giant.stars.gas)

        // Любая твёрдая планета без штрафов имеет все три ресурса >= 1★.
        Biome.entries.filter { it != Biome.GAS_GIANT }.forEach { biome ->
            val rating = PlanetRatingRules.evaluate(planet(biome = biome), Faction.AEGIS)
            assertTrue(rating.stars.metal >= 1, "$biome MTL должен быть >= 1★")
            assertTrue(rating.stars.gas >= 1, "$biome GAS должен быть >= 1★")
            assertTrue(rating.stars.crystals >= 1, "$biome CRY должен быть >= 1★")
        }
    }

    @Test
    fun `biome profile gives a clear resource specialization`() {
        val volcanic = PlanetRatingRules.evaluate(planet(biome = Biome.VOLCANIC), Faction.VESPERA)
        assertEquals(5, volcanic.stars.metal, "Вулканический биом — сильный металл")
        assertTrue(volcanic.stars.gas <= 2 && volcanic.stars.crystals <= 2)

        val toxic = PlanetRatingRules.evaluate(planet(biome = Biome.TOXIC), Faction.VESPERA)
        assertEquals(5, toxic.stars.gas, "Токсичный биом — сильный газ")
        assertTrue(toxic.stars.metal <= 2 && toxic.stars.crystals <= 2)

        val ice = PlanetRatingRules.evaluate(planet(biome = Biome.ICE), Faction.VESPERA)
        assertEquals(5, ice.stars.crystals, "Ледяной биом — сильные кристаллы")
        assertTrue(ice.stars.metal <= 2 && ice.stars.gas <= 2)

        val terran = PlanetRatingRules.evaluate(planet(biome = Biome.TERRAN), Faction.VESPERA)
        assertEquals(3, terran.stars.metal)
        assertEquals(3, terran.stars.gas)
        assertEquals(3, terran.stars.crystals)
    }

    @Test
    fun `helios prime stays balanced three stars across resources`() {
        val helios = planet(
            biome = Biome.TERRAN,
            id = "planet_helios",
            bonus = ResourceBonus(metalPercent = 0.04, gasPercent = 0.02, crystalsPercent = 0.01)
        )
        val rating = PlanetRatingRules.evaluate(helios, Faction.VESPERA)
        assertEquals(3, rating.stars.metal)
        assertEquals(3, rating.stars.gas)
        assertEquals(3, rating.stars.crystals)
    }

    @Test
    fun `biome status always agrees with the sign of its percent`() {
        val biomes = Biome.entries
        val factions = Faction.entries
        biomes.forEach { biome ->
            factions.forEach { faction ->
                val rating = PlanetRatingRules.evaluate(planet(biome = biome), faction)
                val biomeRating = rating.biome
                when (biomeRating.tier) {
                    BiomeEfficiencyTier.OPTIMAL ->
                        assertTrue(biomeRating.percent >= 5, "$biome/$faction: Оптимальный должен быть +X%, а не ${biomeRating.percent}%")
                    BiomeEfficiencyTier.COMPLEX ->
                        assertTrue(biomeRating.percent <= -5, "$biome/$faction: Сложный биом не может быть ${biomeRating.percent}%")
                    BiomeEfficiencyTier.NEUTRAL ->
                        assertTrue(
                            biomeRating.percent in -4..4,
                            "$biome/$faction: Нейтральный должен быть около 0%, а не ${biomeRating.percent}%"
                        )
                }
                if (biomeRating.tier == BiomeEfficiencyTier.COMPLEX) {
                    assertFalse(
                        biomeRating.statusLabel.contains("+"),
                        "$biome/$faction: запрещённый ярлык ${biomeRating.statusLabel}"
                    )
                }
            }
        }
    }

    @Test
    fun `terran is optimal for its own factions and complex for xylar without contradictions`() {
        val terran = planet(biome = Biome.TERRAN)
        val aegis = PlanetRatingRules.evaluate(terran, Faction.AEGIS)
        val vespera = PlanetRatingRules.evaluate(terran, Faction.VESPERA)
        val xylar = PlanetRatingRules.evaluate(terran, Faction.XYLAR)

        assertEquals(BiomeEfficiencyTier.OPTIMAL, aegis.biome.tier)
        assertTrue(aegis.biome.statusLabel.startsWith("Оптимальный биом · +"))
        assertEquals(BiomeEfficiencyTier.OPTIMAL, vespera.biome.tier)
        // affinity не зависит от общего фракционного бонуса добычи: у обеих «родных» фракций процент одинаков.
        assertEquals(aegis.biome.percent, vespera.biome.percent)
        // [V68] После смягчения affinity до 1.08/1.04/0.92 TERRAN для XYLAR не падает в жёсткий штраф (-3%, NEUTRAL).
        assertEquals(BiomeEfficiencyTier.NEUTRAL, xylar.biome.tier)
        assertTrue(xylar.biome.percent < 0, "Чужой биом для XYLAR остаётся слабо отрицательным: ${xylar.biome}")

        val toxic = planet(biome = Biome.TOXIC)
        val toxicXylar = PlanetRatingRules.evaluate(toxic, Faction.XYLAR).biome
        val toxicAegis = PlanetRatingRules.evaluate(toxic, Faction.AEGIS).biome
        assertTrue(toxicXylar.percent > toxicAegis.percent, "Родной TOXIC должен быть выгоднее для XYLAR, чем для AEGIS")
        assertEquals(BiomeEfficiencyTier.COMPLEX, toxicAegis.tier)
        assertTrue(toxicAegis.percent < 0, "Сложный биом всегда отрицательный: $toxicAegis")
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

        val boosted = BalanceConfig(production = BalanceConfig.ProductionRules(metalMultiplier = 2.0))
        val boostedRating = PlanetRatingRules.evaluate(planet, Faction.VESPERA, boosted)
        assertEquals(PlanetRatingRules.MAX_STARS, boostedRating.stars.metal)
        assertNotEquals(first.stars.metal, boostedRating.stars.metal)
    }
}
