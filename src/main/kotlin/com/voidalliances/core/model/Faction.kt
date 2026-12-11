package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Фракция игрока.
 *
 * Бонусы фракций — это врождённые модификаторы, а не покупные улучшения:
 * они одинаковы для всех игроков одной фракции и никогда не продаются за валюту.
 */
@Serializable
enum class Faction(val displayName: String, val startBiome: Biome) {
    /** Щиты и броня (корпус) крепче. */
    AEGIS("Aegis Union", Biome.TERRAN),

    /** Выше урон оружия. */
    XYLAR("Xylar Hive", Biome.TOXIC),

    /** Быстрее добыча ресурсов и полёты флотов. */
    VESPERA("Vespera Pact", Biome.TERRAN),

    /** Пираты / NPC-мародёры: враждебная сущность для PvE-сигналов. */
    PIRATES("Pirates", Biome.BARREN);

    /**
     * Русское имя фракции для UI и журнала событий.
     *
     * [displayName] остаётся канонической английской формой для сида и логов,
     * а в интерфейсе не должно быть сырых `Aegis Union` / `Xylar Hive`.
     */
    val displayNameRu: String
        get() = when (this) {
            AEGIS -> "Союз Эгиды"
            XYLAR -> "Улей Ксилар"
            VESPERA -> "Пакт Весперы"
            PIRATES -> "Пираты"
        }
}

/**
 * Числовые бонусы фракций.
 *
 * Формулы применения:
 *  - щит    = baseShield * shieldMultiplier(faction)
 *  - броня  = baseHp     * armourMultiplier(faction)
 *  - урон   = baseDamage * damageMultiplier(faction)
 *  - добыча = baseProduction * productionMultiplier(faction)
 *  - полёт  = baseSpeed  * speedMultiplier(faction)  (скорость выше => время полёта меньше)
 *
 * Все множители — константы баланса. Сервер использует только их,
 * поэтому клиент не может подделать бонус фракции.
 */
object FactionBonus {
    const val AEGIS_SHIELD_MULTIPLIER = 1.15
    const val AEGIS_ARMOUR_MULTIPLIER = 1.15
    const val XYLAR_DAMAGE_MULTIPLIER = 1.15
    const val VESPERA_PRODUCTION_MULTIPLIER = 1.15
    const val VESPERA_SPEED_MULTIPLIER = 1.15

    fun shieldMultiplier(faction: Faction): Double =
        if (faction == Faction.AEGIS) AEGIS_SHIELD_MULTIPLIER else 1.0

    fun armourMultiplier(faction: Faction): Double =
        if (faction == Faction.AEGIS) AEGIS_ARMOUR_MULTIPLIER else 1.0

    fun damageMultiplier(faction: Faction): Double =
        if (faction == Faction.XYLAR) XYLAR_DAMAGE_MULTIPLIER else 1.0

    fun productionMultiplier(faction: Faction): Double =
        if (faction == Faction.VESPERA) VESPERA_PRODUCTION_MULTIPLIER else 1.0

    fun speedMultiplier(faction: Faction): Double =
        if (faction == Faction.VESPERA) VESPERA_SPEED_MULTIPLIER else 1.0
}
