package com.voidalliances.core.balance

import kotlinx.serialization.Serializable
import java.io.File

/**
 * Структурированные параметры баланса, загружаемые сервером.
 * Все поля имеют безопасные значения по умолчанию, поэтому отсутствие файла
 * конфига не ломает сервер.
 */
@Serializable
data class BalanceConfig(
    val resourceCaps: ResourceCaps = ResourceCaps(),
    val capture: CaptureRules = CaptureRules(),
    val economy: EconomyRules = EconomyRules(),
    val buildings: BuildingBonuses = BuildingBonuses(),
    val biomes: BiomeModifiers = BiomeModifiers()
) {
    @Serializable
    data class ResourceCaps(
        val metal: Double = 1_000_000.0,
        val gas: Double = 1_000_000.0,
        val crystals: Double = 1_000_000.0
    )

    @Serializable
    data class CaptureRules(
        val minimumHqLevel: Int = 3,
        val requiresCombatCore: Boolean = true
    )

    @Serializable
    data class EconomyRules(
        val maxRealDeltaMs: Long = 600_000L,
        val defaultTimeScale: Double = 1.0
    )

    @Serializable
    data class BuildingBonuses(
        val techLabBuildSpeedPercentPerLevel: Double = 0.1,
        val scannerRadiusPerLevel: Double = 2.0,
        val tradeHubIncomePercentPerLevel: Double = 0.15
    )

    @Serializable
    data class BiomeModifiers(
        val metal: Double = 1.0,
        val gas: Double = 1.0,
        val crystals: Double = 1.0
    )

    companion object {
        fun default(): BalanceConfig = BalanceConfig()

        fun load(path: String? = null): BalanceConfig {
            val candidate = path?.let { File(it) }
            if (candidate == null || !candidate.exists() || !candidate.isFile) return default()
            return try {
                kotlinx.serialization.json.Json.decodeFromString(candidate.readText())
            } catch (_: Throwable) {
                default()
            }
        }
    }
}