package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/** Биом планеты — влияет только на добычу и внешний вид, не на бой. */
@Serializable
enum class Biome(val displayName: String) {
    TERRAN("Терра"),
    VOLCANIC("Вулканическая"),
    ICE("Ледяная"),
    GAS_GIANT("Газовый гигант"),
    DESERT("Пустынная")
}

/**
 * Процентные бонусы планеты к добыче.
 * 0.15 означает +15% к соответствующему ресурсу (см. Economy.productionPerSecond).
 */
@Serializable
data class ResourceBonus(
    val metalPercent: Double = 0.0,
    val gasPercent: Double = 0.0,
    val crystalsPercent: Double = 0.0
)

/**
 * Тип наземных войск.
 *
 * Это десант, который перевозится флотом и участвует только в наземной фазе штурма.
 */
@Serializable
enum class TroopType(val displayName: String) {
    INFANTRY("Пехота"),
    MECH("Мех"),
    SIEGE_TANK("Осадный танк")
}

/**
 * Планета игрока или нейтральная/NPC-планета.
 *
 * @property garrison наземные войска, обороняющие планету.
 * @property stationedFleet корабли, припаркованные на орбите. Топливо не моделируется.
 * @property orbit номер орбиты внутри системы. Вместе с `StarSystem.x/y` даёт
 *   реальную дистанцию: внутри системы она считается по разнице орбит.
 * @property shipBuildQueue очередь верфи (корабли), см. [ShipBuildOrder].
 * @property troopBuildQueue очередь казармы (десант), см. [TroopBuildOrder].
 */
@Serializable
data class Planet(
    val id: String,
    val systemId: String,
    val ownerId: String?,
    val name: String,
    val biome: Biome,
    val resourceBonus: ResourceBonus = ResourceBonus(),
    val resources: Resources = Resources(),
    val slots: List<BuildingSlot> = emptyList(),
    val garrison: Map<TroopType, Int> = emptyMap(),
    val stationedFleet: Map<ShipType, Int> = emptyMap(),
    val orbit: Int = 1,
    val shipBuildQueue: List<ShipBuildOrder> = emptyList(),
    val troopBuildQueue: List<TroopBuildOrder> = emptyList(),
    val orbitalDefenseBuildQueue: List<OrbitalDefenseBuildOrder> = emptyList()
) {
    /** Уровень HQ на планете; 0, если HQ ещё не построен. */
    val hqLevel: Int
        get() = slots.filter { it.type == BuildingType.HQ }.maxOfOrNull { it.level } ?: 0

    fun slot(slotId: Int): BuildingSlot? = slots.firstOrNull { it.slotId == slotId }

    /** Суммарная вместимость трюма припаркованного флота. */
    fun stationedCargoCapacity(): Double =
        stationedFleet.entries.sumOf { (ship, count) -> ship.stats.cargoCapacity * count }

    /** Есть ли что-то в очереди верфи, казармы или орбитальной обороны. */
    val hasProductionInProgress: Boolean
        get() = shipBuildQueue.isNotEmpty() || troopBuildQueue.isNotEmpty() || orbitalDefenseBuildQueue.isNotEmpty()
}
