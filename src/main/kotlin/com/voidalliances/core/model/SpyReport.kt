package com.voidalliances.core.model

import com.voidalliances.core.economy.Economy
import kotlinx.serialization.Serializable

/**
 * Отчёт разведки по планете.
 *
 * Все поля имеют значения по умолчанию для обратной совместимости со старыми
 * сохранениями/снимками.
 */
@Serializable
data class SpyReport(
    val planetId: String,
    val systemId: String = "",
    val observedAt: Long = 0L,
    val ownerId: String? = null,
    val hqLevel: Int = 0,
    val garrison: Map<TroopType, Int> = emptyMap(),
    val stationedFleet: Map<ShipType, Int> = emptyMap(),
    val orbitalDefenseLevel: Int = 0,
    val resources: Resources = Resources(),
    val scannerLevel: Int = 0
) {
    /** Возраст разведданных в миллисекундах. */
    fun ageMs(now: Long): Long = (now - observedAt).coerceAtLeast(0L)

    /** Радиус обнаружения, обеспечиваемый уровнем сканера, сохранённым в отчёте. */
    val detectionRadius: Double
        get() = Economy.scanRadiusUnits(scannerLevel)

    /** Раскрывает ли отчёт состав флота/гарнизона цели. */
    val revealsFleetComposition: Boolean
        get() = Economy.revealsFleetComposition(scannerLevel)

    /** Раскрывает ли отчёт детали и награду цели. */
    val revealsDetails: Boolean
        get() = Economy.revealsAnomalyDetails(scannerLevel)
}