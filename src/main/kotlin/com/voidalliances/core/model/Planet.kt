package com.voidalliances.core.model

import com.voidalliances.core.economy.Economy

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Профильный ресурс типа планеты.
 *
 * Профильный ресурс получает +10% к добыче, остальные два — −10%
 * ([com.voidalliances.core.balance.BalanceConfig.BiomeModifiers]).
 */
@Serializable
enum class BiomeYield(val displayName: String) {
    METAL("металл"),
    GAS("газ"),
    CRYSTALS("кристаллы"),
    /** Сбалансированный профиль стартовой планеты: все три ресурса без перекоса. */
    BALANCED("сбалансированный")
}

/** Биом планеты — влияет только на добычу и внешний вид, не на бой. */
@Serializable(with = BiomeSerializer::class)
enum class Biome(val displayName: String, val yield: BiomeYield) {
    TERRAN("Терра", BiomeYield.BALANCED),
    VOLCANIC("Вулканическая", BiomeYield.METAL),
    ICE("Ледяная", BiomeYield.CRYSTALS),
    GAS_GIANT("Газовый гигант", BiomeYield.GAS),
    DESERT("Пустынная", BiomeYield.CRYSTALS),
    TOXIC("Токсичная", BiomeYield.GAS),
    BARREN("Безжизненная", BiomeYield.METAL),
    CRYSTAL("Кристаллическая", BiomeYield.CRYSTALS)
}

/** Размер планеты для детерминированного лимита наземных слотов застройки. */
@Serializable
enum class PlanetSize(val groundSlots: Int) {
    SMALL(5),
    MEDIUM(6),
    LARGE(8)
}

/**
 * Serializes the biome by name, falling back to [Biome.TERRAN] for values written
 * by a newer client (e.g. a future biome) instead of failing the whole state load.
 */
object BiomeSerializer : KSerializer<Biome> {
    override val descriptor = PrimitiveSerialDescriptor("com.voidalliances.core.model.Biome", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Biome) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): Biome {
        val raw = decoder.decodeString()
        return Biome.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: Biome.TERRAN
    }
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
    /** Размер планеты; старые сейвы читаются как средние, столица всегда крупная. */
    val planetSize: PlanetSize = PlanetSize.MEDIUM,
    val shipBuildQueue: List<ShipBuildOrder> = emptyList(),
    val troopBuildQueue: List<TroopBuildOrder> = emptyList(),
    val orbitalDefenseBuildQueue: List<OrbitalDefenseBuildOrder> = emptyList(),
    /** Фракция, столицей которой является планета; null для колоний и диких миров. */
    val capitalFaction: Faction? = null,
    /**
     * До какого момента действует защитный щит после налёта (UTC-мс).
     * `0` — щита нет; безопасный дефолт для старых сейвов.
     */
    val raidShieldUntilMs: Long = 0L,
    /** Время последнего завершённого налёта (UTC-мс); `0` — налётов не было. */
    val lastRaidAtMs: Long = 0L,
    /** Число налётов подряд в окне [`BalanceConfig.HomeDefenseRules`]. */
    val raidsInWindow: Int = 0,
    /** [V66c] Выжженный обломок в системе пульсара: неколонизируем и незахватываем. */
    val isPulsarDebris: Boolean = false,
    /** [V71b] Щит передышки колонии после попытки захвата ИИ (`8–12 ч`, дефолт `0L`). */
    val postAssaultShieldUntilMs: Long = 0L
) {
    /** [V66a-1/V66c] Газовые гиганты и пульсарные обломки не колонизируются и не застраиваются. */
    val isColonizable: Boolean
        get() = biome != Biome.GAS_GIANT && !isPulsarDebris

    /** [V66a-1/V66c] Газовые гиганты и пульсарные обломки нельзя захватить. */
    val isCapturable: Boolean
        get() = biome != Biome.GAS_GIANT && !isPulsarDebris

    /** Уровень HQ на планете; 0, если HQ ещё не построен. */
    val hqLevel: Int
        get() = slots.filter { it.type == BuildingType.HQ }.maxOfOrNull { it.level } ?: 0

    /** Уровень сканера на планете; 0, если сканер не построен или повреждён. */
    val scannerLevel: Int
        get() = slots.filter { it.type == BuildingType.SCANNER }.maxOfOrNull { it.effectiveLevel } ?: 0

    /**
     * Уровень лаборатории именно на этой планете.
     *
     * Бонусы лаборатории локальные: сервер считает ускорение верфи/стройки
     * по лаборатории той планеты, где идёт работа, а не по всей империи.
     */
    val techLabLevel: Int
        get() = slots.filter { it.type == BuildingType.TECH_LAB }.maxOfOrNull { it.effectiveLevel } ?: 0

    /** Радиус обнаружения, обеспечиваемый сканером планеты. */
    val detectionRadius: Double
        get() = Economy.scanRadiusUnits(scannerLevel)

    /** Раскрывает ли сканер состав флота/гарнизона удалённых целей. */
    val revealsFleetComposition: Boolean
        get() = Economy.revealsFleetComposition(scannerLevel)

    /** Раскрывает ли сканер детали и награды аномалий. */
    val revealsAnomalyDetails: Boolean
        get() = Economy.revealsAnomalyDetails(scannerLevel)

    fun slot(slotId: Int): BuildingSlot? = slots.firstOrNull { it.slotId == slotId }

    /** Суммарная вместимость трюма припаркованного флота. */
    fun stationedCargoCapacity(): Double =
        stationedFleet.entries.sumOf { (ship, count) -> ship.stats.cargoCapacity * count }

    /** Есть ли что-то в очереди верфи, казармы или орбитальной обороны. */
    val hasProductionInProgress: Boolean
        get() = shipBuildQueue.isNotEmpty() || troopBuildQueue.isNotEmpty() || orbitalDefenseBuildQueue.isNotEmpty()

    /**
     * Гарантирует полную сетку слотов застройки.
     *
     * Состав сетки детерминирован правилами планеты: твёрдые планеты получают
     * 5/6/8 наземных слотов по размеру плюс выделенный орбитальный слот обороны;
     * газовый гигант (GOFA) не имеет сетки застройки. Уже занятые слоты старого
     * сейва не удаляются и не меняют slotId.
     */
    fun ensureBuildingSlots(): Planet {
        val existing = slots.map { it.slotId }.toSet()
        val missing = com.voidalliances.core.economy.PlanetBuildingRules.slotIds(this)
            .filter { it !in existing }
        if (missing.isEmpty()) return this
        return copy(slots = slots + missing.map { BuildingSlot(slotId = it) })
    }

    companion object {
        /** Историческая сетка наземных слотов (для совместимости старых сейвов). */
        val BUILD_SLOT_IDS: IntRange = 0..9
    }
}
