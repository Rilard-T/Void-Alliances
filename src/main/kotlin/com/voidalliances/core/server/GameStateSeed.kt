package com.voidalliances.core.server

import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ResourceBonus
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType

/**
 * Стартовое состояние локального сервера.
 *
 * В продакшене эти данные создаёт бэкенд при регистрации; здесь — детерминированный
 * сид, чтобы слой можно было запустить и протестировать без сети.
 *
 * Сид содержит три сценария, которые нужны модулю 2.5:
 *  - собственные планеты игрока (PvP-защита проверяется на соседе);
 *  - соперник с планетой под протекторатом (HQ 1 — атака запрещена);
 *  - активные PvE-аномалии с охраной, наградой и таймером исчезновения.
 */
object GameStateSeed {

    /** Длительность жизни аномалий относительно момента создания мира. */
    private const val HOUR_MS = 3_600_000L

    fun newGame(now: Long): GameState {
        val player = PlayerProfile(
            id = "player_local",
            nickname = "Commander",
            allianceTag = "VOID",
            faction = Faction.VESPERA,
            voidCores = 250L,
            stellarCredits = 1_200L
        )

        // Соперник нужен, чтобы правило протектората было видно локально:
        // у него есть планета с HQ уровня 1, которую нельзя атаковать.
        val rival = PlayerProfile(
            id = "player_rival",
            nickname = "Warden Kael",
            allianceTag = "HEX",
            faction = Faction.AEGIS,
            voidCores = 120L,
            stellarCredits = 400L
        )

        val home = Planet(
            id = "planet_helios",
            systemId = "system_sol",
            ownerId = player.id,
            name = "Helios Prime",
            biome = Biome.TERRAN,
            orbit = 2,
            capitalFaction = Faction.VESPERA,
            // +10% металла, +5% газа: стартовая планета дружелюбна к экономике.
            resourceBonus = ResourceBonus(metalPercent = 0.10, gasPercent = 0.05, crystalsPercent = 0.0),
            resources = Resources(
                metal = 5_000.0,
                gas = 2_500.0,
                crystals = 600.0,
                serverTimestamp = now
            ),
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 2),
                BuildingSlot(slotId = 2, type = BuildingType.GAS_EXTRACTOR, level = 1),
                BuildingSlot(slotId = 3, type = BuildingType.CRYSTAL_SYNTHESIZER, level = 1),
                BuildingSlot(slotId = 4, type = BuildingType.STORAGE, level = 1),
                BuildingSlot(slotId = 5, type = BuildingType.SHIPYARD, level = 1),
                BuildingSlot(slotId = 6, type = BuildingType.BARRACKS, level = 1),
                BuildingSlot(slotId = 7),
                BuildingSlot(slotId = 8),
                BuildingSlot(slotId = 9),
                BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID)
            ),
            garrison = mapOf(TroopType.INFANTRY to 40, TroopType.MECH to 6),
            stationedFleet = mapOf(
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 4,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
                ShipType(ShipClass.CARGO, ShipTier.MK1) to 1
            )
        )

        // Сосед по системе под протекторатом: HQ 1 (< 3), поэтому PvP-атака
        // на него должна выбрасывать PROTECTORATE_ACTIVE.
        val rivalColony = Planet(
            id = "planet_vesta",
            systemId = "system_sol",
            ownerId = rival.id,
            name = "Vesta Outpost",
            biome = Biome.VOLCANIC,
            orbit = 5,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 1)
            ),
            garrison = mapOf(TroopType.INFANTRY to 8),
            stationedFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2),
            resources = Resources(metal = 900.0, gas = 400.0, crystals = 60.0, serverTimestamp = now)
        )

        // Нейтральная цель для проверки полётов/захвата, пока нет общей галактики.
        val neutralOutpost = Planet(
            id = "planet_kepler",
            systemId = "system_kepler",
            ownerId = "npc_kepler",
            name = "Kepler Drift",
            biome = Biome.ICE,
            orbit = 3,
            resourceBonus = ResourceBonus(metalPercent = 0.0, gasPercent = 0.15, crystalsPercent = 0.10),
            resources = Resources(metal = 400.0, gas = 300.0, crystals = 80.0, serverTimestamp = now),
            slots = emptyList()
        )

        return GameState(
            player = player,
            planets = listOf(home, rivalColony, neutralOutpost),
            fleets = emptyList(),
            ownedCosmetics = emptySet(),
            serverTimestamp = now,
            systems = listOf(
                StarSystem(id = "system_sol", name = "Sol", x = 0.0, y = 0.0),
                StarSystem(id = "system_kepler", name = "Kepler Reach", x = 14.0, y = 9.0)
            ),
            otherPlayers = listOf(rival),
            anomalies = listOf(
                // Стартовая PvE-аномалия в домашней системе Sol: можно сразу вылететь в бой.
                SpaceAnomaly(
                    id = "anomaly_sol_patrol",
                    systemId = "system_sol",
                    type = AnomalyType.DERELICT_CRUISER,
                    expiresAt = now + 8 * HOUR_MS,
                    guardFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1),
                    guardFaction = Faction.KRYOS,
                    rewardResources = Resources(metal = 650.0, gas = 300.0, crystals = 75.0),
                    guaranteedVoidCores = 5L
                ),
                // Сильная охрана: без боевого флота сюда лучше не лететь.
                SpaceAnomaly(
                    id = "anomaly_pirates",
                    systemId = "system_kepler",
                    type = AnomalyType.PIRATE_AMBUSH,
                    expiresAt = now + 6 * HOUR_MS,
                    guardFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 3),
                    guardFaction = Faction.KRYOS,
                    rewardResources = Resources(metal = 1_800.0, gas = 800.0, crystals = 180.0),
                    guaranteedVoidCores = 15L
                ),
                // Слабый дрон-охранник и шанс косметики: рейд выгоден новичку.
                SpaceAnomaly(
                    id = "anomaly_derelict",
                    systemId = "system_kepler",
                    type = AnomalyType.DERELICT_CRUISER,
                    expiresAt = now + 4 * HOUR_MS,
                    guardFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1),
                    guardFaction = Faction.AEGIS,
                    rewardResources = Resources(metal = 900.0, gas = 450.0, crystals = 120.0),
                    guaranteedVoidCores = 10L,
                    cosmeticDropChance = 0.4,
                    cosmeticDropPool = listOf("skin_concordat_pearl", "trail_void_ribbon")
                ),
                // Без охраны: чистая награда за то, что игрок успел прилететь до таймера.
                SpaceAnomaly(
                    id = "anomaly_cache",
                    systemId = "system_kepler",
                    type = AnomalyType.ASTEROID_CACHE,
                    expiresAt = now + 2 * HOUR_MS,
                    rewardResources = Resources(metal = 2_500.0, gas = 1_200.0, crystals = 400.0),
                    guaranteedVoidCores = 8L
                )
            )
        )
    }
}
