package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/** [V66a-2] Свежесть разведданных планеты (GOFA-модель). */
@Serializable
enum class ScoutFreshness(val displayName: String) {
    /** Разведки не было — скрытая телеметрия врага недоступна. */
    NONE("Нет данных"),
    /** Менее 12 часов. */
    FRESH("Свежие"),
    /** 12..24 часа. */
    AGING("Устаревают"),
    /** Более 24 часов. */
    STALE("Устарели");

    companion object {
        const val FRESH_LIMIT_MS: Long = 12L * 3_600_000L
        const val STALE_LIMIT_MS: Long = 24L * 3_600_000L

        /** Классификация по возрасту снимка. */
        fun ofAgeMs(ageMs: Long): ScoutFreshness = when {
            ageMs < FRESH_LIMIT_MS -> FRESH
            ageMs <= STALE_LIMIT_MS -> AGING
            else -> STALE
        }
    }
}

/**
 * [V66a-2] Снимок тактической разведки планеты на момент [scoutedAtMs].
 *
 * Все поля имеют безопасные дефолты для старых сейвов.
 */
@Serializable
data class PlanetIntelReport(
    val planetId: String = "",
    val systemId: String = "",
    val scoutedAtMs: Long = 0L,
    val ownerId: String? = null,
    val hqLevel: Int = 0,
    val turretLevel: Int = 0,
    val orbitalDefenseLevel: Int = 0,
    val garrison: Map<TroopType, Int> = emptyMap(),
    val stationedFleet: Map<ShipType, Int> = emptyMap(),
    val resources: Resources = Resources(),
    val scannerLevel: Int = 0
) {
    fun ageMs(nowMs: Long): Long = (nowMs - scoutedAtMs).coerceAtLeast(0L)

    fun freshness(nowMs: Long): ScoutFreshness =
        if (scoutedAtMs <= 0L) ScoutFreshness.NONE else ScoutFreshness.ofAgeMs(ageMs(nowMs))
}

/**
 * [V66a-2] Чистый вид телеметрии планеты для UI и прогноза боя.
 *
 * Свои и союзные планеты видны полностью всегда. Вражеские и пиратские
 * планеты показывают точный флот/гарнизон/турели только при наличии отчёта
 * разведки; без отчёта [visibleFleet] / [visibleGarrison] / [visibleTurretLevel]
 * равны `null`.
 */
data class PlanetIntelView(
    val planetId: String,
    val planetName: String,
    val ownerId: String?,
    val friendly: Boolean,
    val hqLevel: Int,
    val freshness: ScoutFreshness,
    val scoutedAtMs: Long,
    val ageMs: Long,
    val ageHours: Int,
    val fullTelemetryVisible: Boolean,
    val exactDefenseVisible: Boolean,
    val telemetryStale: Boolean,
    val needsScout: Boolean,
    val visibleFleet: Map<ShipType, Int>?,
    val visibleGarrison: Map<TroopType, Int>?,
    val visibleTurretLevel: Int?,
    val report: PlanetIntelReport?,
    val badgeText: String
)

/**
 * Разрешает видимую телеметрию планеты: базовые орбитальные данные (биом,
 * владелец, уровень Штаба) открыты всегда, скрытая оборона врага — только по
 * отчёту разведки. Возвращает `null`, если планеты нет в состоянии.
 */
fun resolvePlanetIntelView(
    state: GameState,
    planetId: String,
    nowMs: Long
): PlanetIntelView? {
    val planet = state.planet(planetId) ?: return null
    val friendly = state.isFriendlyOwner(planet.ownerId)
    val report = state.planetIntel[planetId]?.takeIf { it.scoutedAtMs > 0L }
    if (friendly) {
        val turretLevel = planet.slots
            .filter { it.type == BuildingType.ORBITAL_DEFENSE }
            .maxOfOrNull { it.level } ?: 0
        return PlanetIntelView(
            planetId = planet.id,
            planetName = planet.name,
            ownerId = planet.ownerId,
            friendly = true,
            hqLevel = planet.hqLevel,
            freshness = ScoutFreshness.FRESH,
            scoutedAtMs = report?.scoutedAtMs ?: nowMs,
            ageMs = 0L,
            ageHours = 0,
            fullTelemetryVisible = true,
            exactDefenseVisible = true,
            telemetryStale = false,
            needsScout = false,
            visibleFleet = planet.stationedFleet,
            visibleGarrison = planet.garrison,
            visibleTurretLevel = turretLevel,
            report = report,
            badgeText = "Телеметрия доступна"
        )
    }
    if (report == null) {
        return PlanetIntelView(
            planetId = planet.id,
            planetName = planet.name,
            ownerId = planet.ownerId,
            friendly = false,
            hqLevel = planet.hqLevel,
            freshness = ScoutFreshness.NONE,
            scoutedAtMs = 0L,
            ageMs = 0L,
            ageHours = 0,
            fullTelemetryVisible = false,
            exactDefenseVisible = false,
            telemetryStale = false,
            needsScout = true,
            visibleFleet = null,
            visibleGarrison = null,
            visibleTurretLevel = null,
            report = null,
            badgeText = "Нужна разведка"
        )
    }
    val ageMs = report.ageMs(nowMs)
    val freshness = ScoutFreshness.ofAgeMs(ageMs)
    val ageHours = (ageMs / 3_600_000L).toInt()
    val stale = freshness == ScoutFreshness.STALE
    val badge = "Разведка: ${ageHours}ч назад" + if (stale) " (устарела)" else ""
    return PlanetIntelView(
        planetId = planet.id,
        planetName = planet.name,
        ownerId = planet.ownerId,
        friendly = false,
        hqLevel = report.hqLevel,
        freshness = freshness,
        scoutedAtMs = report.scoutedAtMs,
        ageMs = ageMs,
        ageHours = ageHours,
        fullTelemetryVisible = true,
        exactDefenseVisible = freshness != ScoutFreshness.STALE,
        telemetryStale = stale,
        needsScout = stale,
        visibleFleet = report.stationedFleet,
        visibleGarrison = report.garrison,
        visibleTurretLevel = report.turretLevel,
        report = report,
        badgeText = badge
    )
}
