package com.voidalliances.core.combat

import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import kotlinx.serialization.Serializable

/**
 * Силы одной стороны в штурме.
 *
 * Косметика участвует только в реплее: движок копирует её в отчёт и в
 * WeaponFire.vfxSkinId, но статы и потери от неё не зависят.
 */
@Serializable
data class BattleForce(
    val playerId: String,
    val faction: Faction,
    val ships: Map<ShipType, Int> = emptyMap(),
    val troops: Map<TroopType, Int> = emptyMap(),
    val cosmetics: CosmeticLoadout = CosmeticLoadout(),
    val defenseMultiplier: Double = 1.0,
)

/**
 * Вход движка: планета (обороняющаяся сторона), силы атакующего и seed.
 *
 * Силы защитника НЕ передаются отдельно: движок берёт garrison, stationedFleet
 * и уровень ORBITAL_DEFENSE напрямую из [planet]. Так исключается ситуация,
 * когда отряд в BattleForce и планета в GameState расходятся (например после
 * чужого боя или пересчёта на сервере).
 *
 * @property defenderPlayerId владелец планеты или NPC-id для аномалии/пиратов.
 * @property defenderFaction фракция защитника: даёт бонусы щитов/урона и уклонение.
 * @property defenderCosmetics только для реплея; на статы не влияет.
 */
data class BattleSetup(
    val planet: Planet,
    val attacker: BattleForce,
    val defenderPlayerId: String,
    val defenderFaction: Faction,
    val defenderCosmetics: CosmeticLoadout = CosmeticLoadout(),
    val seed: Long,
    val defenderDefenseMultiplier: Double = 1.0,
    /** Мягкий урон зданиям планеты (значения из [com.voidalliances.core.balance.BalanceConfig]). */
    val damageRules: com.voidalliances.core.balance.BalanceConfig.BattleDamageRules =
        com.voidalliances.core.balance.BalanceConfig.BattleDamageRules(),
    /** Тип операции для чистой шапки отчёта. */
    val operationKind: BattleOperationKind = BattleOperationKind.COLONY_ASSAULT,
    /** [V71a] Технологии атакующего для расчёта трофейного отсека (`Логистика +15%/ур.`). */
    val attackerTech: com.voidalliances.core.tech.TechTreeState = com.voidalliances.core.tech.TechTreeState(),
    /** [V71a] Конфиг баланса для явной таблицы трофейного отсека. */
    val balanceConfig: com.voidalliances.core.balance.BalanceConfig = com.voidalliances.core.balance.BalanceConfig.default(),
) {
    /**
     * Силы защитника, собранные из планеты. Единственный источник истины для боя,
     * поэтому для аномалии достаточно передать синтетическую планету с охраной.
     */
    val defender: BattleForce
        get() = BattleForce(
            playerId = defenderPlayerId,
            faction = defenderFaction,
            ships = planet.stationedFleet,
            troops = planet.garrison,
            cosmetics = defenderCosmetics,
            defenseMultiplier = defenderDefenseMultiplier,
        )
}

/** Потери стороны. */
@Serializable
data class BattleLosses(
    val ships: Map<ShipType, Int> = emptyMap(),
    val troops: Map<TroopType, Int> = emptyMap(),
    val orbitalDefenseUnits: Int = 0
) {
    val totalUnits: Int
        get() = ships.values.sum() + troops.values.sum() + orbitalDefenseUnits
}

/** Тип операции для человекочитаемой шапки отчёта (никаких сырых ID). */
@Serializable
enum class BattleOperationKind(val title: String) {
    COLONY_ASSAULT("ШТУРМ КОЛОНИИ"),
    COLONY_DEFENSE("ОБОРОНА КОЛОНИИ"),
    ANOMALY_BATTLE("БОЙ У АНОМАЛИИ"),
    PIRATE_RAID("ПИРАТСКИЙ НАЛЁТ")
}

/**
 * Тактический сектор наземной фазы `GROUND ASSAULT`.
 *
 * Секторы привязаны к реальным постройкам атакуемой планеты, поэтому в
 * отчёте видно, какой узел инфраструктуры пострадал, а не абстрактный A/B/C.
 */
@Serializable
enum class GroundSectorId(val displayName: String, val buildingTypes: List<BuildingType>) {
    ORBITAL_PORT(
        "ОРБИТАЛЬНЫЙ ПОРТ",
        listOf(BuildingType.SHIPYARD, BuildingType.TRADE_HUB, BuildingType.STORAGE)
    ),
    COMMAND_CORE(
        "КОМАНДНЫЙ ЦЕНТР",
        listOf(BuildingType.HQ, BuildingType.BARRACKS, BuildingType.SCANNER)
    ),
    MINING_RIDGE(
        "ДОБЫВАЮЩИЙ КОМПЛЕКС",
        listOf(BuildingType.METAL_MINE, BuildingType.GAS_EXTRACTOR, BuildingType.CRYSTAL_SYNTHESIZER)
    ),
    SHIELD_RELAY(
        "ЩИТОВОЙ УЗЕЛ",
        listOf(BuildingType.ORBITAL_DEFENSE, BuildingType.TECH_LAB)
    )
}

/** Статус сектора после штурма. */
@Serializable
enum class GroundSectorStatus(val displayName: String) {
    HELD("УДЕРЖАН"),
    BREACHED("ПРОРВАН"),
    CAPTURED("ЗАХВАЧЕН")
}

/** Итог по одному тактическому сектору планеты. */
@Serializable
data class GroundSectorReport(
    val sector: GroundSectorId = GroundSectorId.ORBITAL_PORT,
    val status: GroundSectorStatus = GroundSectorStatus.HELD,
    /** Человекочитаемые названия реальных зданий внутри сектора. */
    val buildings: List<String> = emptyList(),
    val slotIds: List<Int> = emptyList(),
    val damagePercent: Int = 0
)

/** Мягкий урон конкретному зданию планеты (целостность, не снос). */
@Serializable
data class BuildingDamageReport(
    val slotId: Int = -1,
    val buildingName: String = "",
    val damagePercent: Int = 0,
    val integrityPercent: Int = 100,
    val sector: GroundSectorId = GroundSectorId.ORBITAL_PORT
)

/** Косметика обеих сторон, нужная 3D-сцене для отрисовки скинов. */
@Serializable
data class BattleCosmetics(
    val attacker: CosmeticLoadout = CosmeticLoadout(),
    val defender: CosmeticLoadout = CosmeticLoadout()
)

/**
 * Авторитетный итог боя.
 *
 * @property winnerId победитель с точки зрения удержания планеты: при успешном
 *   штурме это атакующий, иначе защитник. Если атакующий уничтожил флот,
 *   но не привёз десант, он считается победителем космической фазы.
 * @property isPlanetCaptured единственный флаг, разрешающий серверу сменить ownerId.
 * @property lootedResources вывезенные ресурсы (только при захвате).
 * @property events отсортированный по времени лог для 3D-реплея.
 */
@Serializable
data class BattleReport(
    val battleId: String,
    val planetId: String,
    val seed: Long,
    val attackerPlayerId: String,
    val defenderPlayerId: String,
    val winnerId: String,
    val isPlanetCaptured: Boolean,
    val attackerLosses: BattleLosses,
    val defenderLosses: BattleLosses,
    val lootedResources: Resources,
    val cosmeticLoadouts: BattleCosmetics,
    val events: List<BattleVisualEvent>,
    val spaceRounds: Int,
    val groundRounds: Int,
    val survivingAttackerShips: Map<ShipType, Int> = emptyMap(),
    val survivingAttackerTroops: Map<TroopType, Int> = emptyMap(),
    val survivingDefenderShips: Map<ShipType, Int> = emptyMap(),
    val survivingDefenderTroops: Map<TroopType, Int> = emptyMap(),
    val rewardVoidCores: Long = 0L,
    val survivingDefenderTurrets: Int = 0,
    /**
     * Флагман атакующего (авианосец), с мостика которого идёт наблюдение.
     * Даже если такой отряд не попал в лог манёвров (старый реплей), рендер
     * обязан создать его как реальный юнит на карте.
     */
    val flagshipShipType: ShipType? = null,
    /**
     * Штурм выигран, но планета родной (стартовой) системы владельца:
     * владелец не меняется, трофеи не начисляются (защита от game over).
     * `false` в старых реплеях — планета либо захвачена, либо отбита.
     */
    val homeSystemProtected: Boolean = false,
    /** Человекочитаемое имя цели: планета, колония или тип аномалии. */
    val targetName: String = "",
    /** Тип операции для чистой русской шапки отчёта и реплея. */
    val operationKind: BattleOperationKind = BattleOperationKind.COLONY_ASSAULT,
    /** 4 тактических сектора наземной фазы (пусто у старых реплеев). */
    val groundSectors: List<GroundSectorReport> = emptyList(),
    /** Захват орбитальной платформы газового гиганта без наземной фазы. */
    val orbitalCapture: Boolean = false,
    /** Мягкий урон зданиям планеты по итогам штурма. */
    val buildingDamage: List<BuildingDamageReport> = emptyList(),
    /** Строка о судьбе флагмана: аварийный варп, ремонт или целостность. */
    val flagshipFate: String = "",
    /** [V71a] `true`, если часть физических трофеев не влезла в трофейный отсек. */
    val salvageTruncated: Boolean = false
) {
    /** Упаковка в объект, который клиент кладёт в проигрыватель 3D-сцены. */
    fun toReplay(): BattleReplay {
        val lastTimestamp = events.maxOfOrNull { it.timestampMs } ?: 0L
        val withDurations = events.filterIsInstance<SquadManeuver>().maxOfOrNull { it.timestampMs + it.durationMs } ?: 0L
        // Наземная фаза удлиняет таймлайн только если была реально: бой или захват планеты.
        // Орбитальный захват газового гиганта идёт без наземной фазы.
        val hasGroundPhase = !orbitalCapture && (groundRounds > 0 || isPlanetCaptured)
        val phaseDuration = events.filterIsInstance<PhaseTransition>()
            .filter { hasGroundPhase || it.newPhase != BattlePhase.GROUND_ASSAULT }
            .maxOfOrNull { it.timestampMs + it.durationMs } ?: 0L
        val maxEnd = maxOf(lastTimestamp, withDurations, phaseDuration)
        return BattleReplay(
            report = this,
            availableCameraModes = BattleCameraMode.entries,
            durationMs = maxEnd + 1_000L
        )
    }
}

/**
 * Готовый к проигрыванию реплей.
 * @property availableCameraModes переключение «рубка / третье лицо».
 * @property durationMs полная длительность таймлайна.
 */
@Serializable
data class BattleReplay(
    val report: BattleReport,
    val availableCameraModes: List<BattleCameraMode>,
    val durationMs: Long
)

/**
 * Результат для серверного слоя: отчёт + обновлённая планета.
 * Именно [planet] с новым ownerId/гарнизоном/флотом сохраняется в GameState.
 */
data class BattleResolution(
    val report: BattleReport,
    val planet: Planet
)
