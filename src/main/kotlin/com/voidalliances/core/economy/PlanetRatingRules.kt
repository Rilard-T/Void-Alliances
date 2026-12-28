package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.Planet
import kotlin.math.roundToInt

/** Звёздный рейтинг богатства планеты по трём ресурсам (`1..5`). */
data class PlanetWealthStars(
    val metal: Int,
    val gas: Int,
    val crystals: Int
) {
    fun forResourceIndex(index: Int): Int = when (index) {
        0 -> metal
        1 -> gas
        else -> crystals
    }
}

/** Класс биомной совместимости планеты с фракцией игрока. */
enum class BiomeEfficiencyTier {
    OPTIMAL,
    NEUTRAL,
    COMPLEX
}

/**
 * Биомная эффективность планеты для фракции игрока.
 *
 * [multiplier] — средний реальный множитель добычи по `MTL/GAS/CRY`
 * (биом × бонус планеты × фракция × конфиг добычи).
 */
data class BiomeEfficiency(
    val multiplier: Double,
    val percent: Int,
    val tier: BiomeEfficiencyTier,
    val statusLabel: String
)

/** Итоговая оценка планеты: звёзды богатства и биомная эффективность. */
data class PlanetRating(
    val stars: PlanetWealthStars,
    val biome: BiomeEfficiency
)

/**
 * Детерминированная 5-звёздочная оценка богатства планеты и биомной
 * эффективности фракции.
 *
 * Все числа считаются строго из реальных коэффициентов `core/`:
 * [Economy.biomeProductionMultiplier], [Planet.resourceBonus],
 * [FactionBonus.productionMultiplier] и [BalanceConfig.ProductionRules].
 * Никаких случайных добавок и выдуманных процентов.
 */
object PlanetRatingRules {

    const val MAX_STARS = 5
    const val STAR_5_MIN_MULTIPLIER = 1.25
    const val STAR_4_MIN_MULTIPLIER = 1.10
    const val STAR_3_MIN_MULTIPLIER = 0.95
    const val STAR_2_MIN_MULTIPLIER = 0.80

    /** Реальные множители добычи планеты для `MTL`, `GAS`, `CRY` с учётом фракции. */
    fun effectiveMultipliers(
        planet: Planet,
        faction: Faction,
        config: BalanceConfig = BalanceConfig.default()
    ): Triple<Double, Double, Double> {
        val biome = Economy.biomeProductionMultiplier(planet.biome, config)
        val factionMultiplier = FactionBonus.productionMultiplier(faction)
        val bonus = planet.resourceBonus
        fun safeBonus(value: Double): Double = if (value.isFinite()) value else 0.0
        fun safeConfig(value: Double): Double = if (value.isFinite() && value > 0.0) value else 1.0
        fun total(base: Double, bonusPercent: Double, configMultiplier: Double): Double =
            (base * (1.0 + safeBonus(bonusPercent)) * factionMultiplier * safeConfig(configMultiplier))
                .coerceAtLeast(0.0)
        return Triple(
            total(biome.first, bonus.metalPercent, config.production.metalMultiplier),
            total(biome.second, bonus.gasPercent, config.production.gasMultiplier),
            total(biome.third, bonus.crystalsPercent, config.production.crystalsMultiplier)
        )
    }

    /** Звёзды `1..5` по фактическому множителю ресурса. */
    fun starsFor(multiplier: Double): Int = when {
        !multiplier.isFinite() -> 1
        multiplier >= STAR_5_MIN_MULTIPLIER -> 5
        multiplier >= STAR_4_MIN_MULTIPLIER -> 4
        multiplier >= STAR_3_MIN_MULTIPLIER -> 3
        multiplier >= STAR_2_MIN_MULTIPLIER -> 2
        else -> 1
    }.coerceIn(1, MAX_STARS)

    /** Полная оценка планеты для фракции игрока. */
    fun evaluate(
        planet: Planet,
        faction: Faction,
        config: BalanceConfig = BalanceConfig.default()
    ): PlanetRating {
        val multipliers = effectiveMultipliers(planet, faction, config)
        val stars = PlanetWealthStars(
            metal = starsFor(multipliers.first),
            gas = starsFor(multipliers.second),
            crystals = starsFor(multipliers.third)
        )
        val average = (multipliers.first + multipliers.second + multipliers.third) / 3.0
        val percent = ((average - 1.0) * 100.0).roundToInt()
        val tier = when {
            planet.biome == faction.startBiome -> BiomeEfficiencyTier.OPTIMAL
            planet.biome.yield == faction.startBiome.yield -> BiomeEfficiencyTier.NEUTRAL
            else -> BiomeEfficiencyTier.COMPLEX
        }
        val signedPercent = if (percent > 0) "+$percent%" else "$percent%"
        val label = when (tier) {
            BiomeEfficiencyTier.OPTIMAL -> "Оптимальный биом · $signedPercent"
            BiomeEfficiencyTier.NEUTRAL -> "Нейтральный биом · $signedPercent"
            BiomeEfficiencyTier.COMPLEX -> "Сложный биом · $signedPercent"
        }
        return PlanetRating(
            stars = stars,
            biome = BiomeEfficiency(
                multiplier = average,
                percent = percent,
                tier = tier,
                statusLabel = label
            )
        )
    }
}
