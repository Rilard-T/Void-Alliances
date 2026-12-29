package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.Planet
import kotlin.math.roundToInt

/** Звёздный рейтинг богатства планеты по трём ресурсам (`0..5`). */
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
 * [multiplier] — средний реальный биомный множитель по `MTL/GAS/CRY`
 * (биом × совместимость биома с фракцией, без общих не-биомных множителей).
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
 *  - Звёзды — чистое богатство планеты: биомная база × бонус планеты ×
 *    конфиг добычи. На газовом гиганте `MTL` и `CRY` равны `0★`, `GAS` — `5★`;
 *    на твёрдых планетах `0★` невозможен.
 *  - Статус и процент биомной эффективности считаются от одного и того же
 *    биомного множителя для фракции: `Оптимальный биом` — положительный `+X%`,
 *    `Нейтральный биом` — около `0%` (`-4%..+4%`), `Сложный биом` — строго
 *    отрицательный `-X%`. Общие фракционные/глобальные бонусы не подмешиваются,
 *    поэтому `Сложный биом · +X%` невозможен.
 */
object PlanetRatingRules {

    const val MAX_STARS = 5
    const val STAR_5_MIN_MULTIPLIER = 1.25
    const val STAR_4_MIN_MULTIPLIER = 1.10
    const val STAR_3_MIN_MULTIPLIER = 0.95
    const val STAR_2_MIN_MULTIPLIER = 0.80

    private fun safeBonus(value: Double): Double = if (value.isFinite()) value else 0.0
    private fun safeConfig(value: Double): Double = if (value.isFinite() && value > 0.0) value else 1.0

    /** Богатство планеты по ресурсам без фракционных бонусов (для звёзд). */
    fun wealthMultipliers(
        planet: Planet,
        config: BalanceConfig = BalanceConfig.default()
    ): Triple<Double, Double, Double> {
        val biome = Economy.biomeProductionMultiplier(planet.biome, config)
        val bonus = planet.resourceBonus
        fun total(base: Double, bonusPercent: Double, configMultiplier: Double): Double =
            (base * (1.0 + safeBonus(bonusPercent)) * safeConfig(configMultiplier)).coerceAtLeast(0.0)
        return Triple(
            total(biome.first, bonus.metalPercent, config.production.metalMultiplier),
            total(biome.second, bonus.gasPercent, config.production.gasMultiplier),
            total(biome.third, bonus.crystalsPercent, config.production.crystalsMultiplier)
        )
    }

    /** Реальные множители добычи планеты для `MTL`, `GAS`, `CRY` с учётом фракции. */
    fun effectiveMultipliers(
        planet: Planet,
        faction: Faction,
        config: BalanceConfig = BalanceConfig.default()
    ): Triple<Double, Double, Double> {
        val wealth = wealthMultipliers(planet, config)
        val factionMultiplier = FactionBonus.productionMultiplier(faction)
        val affinity = Economy.biomeAffinityMultiplier(planet.biome, faction)
        val total = factionMultiplier * affinity
        return Triple(
            (wealth.first * total).coerceAtLeast(0.0),
            (wealth.second * total).coerceAtLeast(0.0),
            (wealth.third * total).coerceAtLeast(0.0)
        )
    }

    /** Звёзды `0..5` по фактическому множителю ресурса; `0` — только нулевая добыча. */
    fun starsFor(multiplier: Double): Int = when {
        !multiplier.isFinite() || multiplier <= 0.0 -> 0
        multiplier >= STAR_5_MIN_MULTIPLIER -> 5
        multiplier >= STAR_4_MIN_MULTIPLIER -> 4
        multiplier >= STAR_3_MIN_MULTIPLIER -> 3
        multiplier >= STAR_2_MIN_MULTIPLIER -> 2
        else -> 1
    }.coerceIn(0, MAX_STARS)

    /** Чистый биомный множитель фракции без бонуса планеты и глобальных фракционных бафов. */
    fun biomeMultiplier(planet: Planet, faction: Faction, config: BalanceConfig = BalanceConfig.default()): Double {
        val biome = Economy.biomeProductionMultiplier(planet.biome, config)
        val affinity = Economy.biomeAffinityMultiplier(planet.biome, faction)
        return (biome.first + biome.second + biome.third) / 3.0 * affinity
    }

    /** Полная оценка планеты для фракции игрока. */
    fun evaluate(
        planet: Planet,
        faction: Faction,
        config: BalanceConfig = BalanceConfig.default()
    ): PlanetRating {
        val wealth = wealthMultipliers(planet, config)
        val stars = PlanetWealthStars(
            metal = starsFor(wealth.first),
            gas = starsFor(wealth.second),
            crystals = starsFor(wealth.third)
        )
        val biomeMultiplier = biomeMultiplier(planet, faction, config)
        val percent = ((biomeMultiplier - 1.0) * 100.0).roundToInt()
        val tier = when {
            percent >= 5 -> BiomeEfficiencyTier.OPTIMAL
            percent <= -5 -> BiomeEfficiencyTier.COMPLEX
            else -> BiomeEfficiencyTier.NEUTRAL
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
                multiplier = biomeMultiplier,
                percent = percent,
                tier = tier,
                statusLabel = label
            )
        )
    }
}
