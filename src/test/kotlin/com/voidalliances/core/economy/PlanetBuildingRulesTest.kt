package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlanetSize
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PlanetBuildingRulesTest {

    private var now = 1_700_000_000_000L

    private fun gasGiant(
        ownerId: String? = null,
        slots: List<BuildingSlot> = emptyList(),
        resources: Resources = Resources(
            metal = 50_000.0,
            gas = 50_000.0,
            crystals = 50_000.0,
            serverTimestamp = now
        )
    ) = Planet(
        id = "planet_giant_test",
        systemId = "system_sol",
        ownerId = ownerId,
        name = "Giant Test",
        biome = Biome.GAS_GIANT,
        orbit = 3,
        resources = resources,
        slots = slots
    )

    @Test
    fun `gas giant has zero metal and crystals, five-star gas and three orbital slots`() {
        val giant = gasGiant()
        val multiplier = Economy.biomeProductionMultiplier(Biome.GAS_GIANT, BalanceConfig.default())
        assertEquals(0.0, multiplier.first, 1e-9)
        assertEquals(0.0, multiplier.third, 1e-9)
        assertTrue(multiplier.second >= 1.25, "Газ на гиганте должен быть сильным профилем")

        val rating = PlanetRatingRules.evaluate(giant, Faction.AEGIS)
        assertEquals(0, rating.stars.metal)
        assertEquals(0, rating.stars.crystals)
        assertEquals(5, rating.stars.gas)

        assertEquals(3, PlanetBuildingRules.slotLimit(giant))
        val ready = giant.ensureBuildingSlots()
        assertEquals(listOf(10, 11, 12), ready.slots.map { it.slotId })
    }

    @Test
    fun `gas giant forbids ground buildings and allows only orbital platform modules`() = runTest {
        val base = GameStateSeed.newGame(now)
        val giant = gasGiant(ownerId = base.player.id).ensureBuildingSlots()
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + giant)
        )

        val forbidden = listOf(
            BuildingType.HQ,
            BuildingType.BARRACKS,
            BuildingType.METAL_MINE,
            BuildingType.CRYSTAL_SYNTHESIZER,
            BuildingType.SHIPYARD
        )
        forbidden.forEach { type ->
            val error = assertFailsWith<Exception> {
                game.startUpgrade(giant.id, slotId = 10, buildingType = type)
            }
            assertTrue(
                error.message.orEmpty().contains("газовом гиганте"),
                "Причина должна быть понятной: ${error.message}"
            )
        }

        val gas = game.startUpgrade(giant.id, slotId = 10, buildingType = BuildingType.GAS_EXTRACTOR)
        assertEquals(BuildingType.GAS_EXTRACTOR, gas.planet(giant.id)!!.slot(10)!!.type)
        // Достраиваем и проверяем последовательно: очередь на планету одна.
        now += 24L * 3_600_000L
        game.getPlayerState()

        // Второй газовый экстрактор на гиганте запрещён.
        val duplicateExtractor = assertFailsWith<Exception> {
            game.startUpgrade(giant.id, slotId = 11, buildingType = BuildingType.GAS_EXTRACTOR)
        }
        assertTrue(
            duplicateExtractor.message.orEmpty().contains("лимит", ignoreCase = true) ||
                duplicateExtractor.message.orEmpty().contains("экстрактор", ignoreCase = true),
            "Причина лимита: ${duplicateExtractor.message}"
        )

        // Склад и оборона на орбитальной платформе разрешены.
        val storage = game.startUpgrade(giant.id, slotId = 11, buildingType = BuildingType.STORAGE)
        assertEquals(BuildingType.STORAGE, storage.planet(giant.id)!!.slot(11)!!.type)
        now += 24L * 3_600_000L
        game.getPlayerState()
        val defense = game.startUpgrade(giant.id, slotId = 12, buildingType = BuildingType.ORBITAL_DEFENSE)
        assertEquals(BuildingType.ORBITAL_DEFENSE, defense.planet(giant.id)!!.slot(12)!!.type)
    }

    @Test
    fun `orbital platform develops without hq up to its own cap`() = runTest {
        val base = GameStateSeed.newGame(now)
        val giant = gasGiant(
            ownerId = base.player.id,
            slots = listOf(BuildingSlot(slotId = 10, type = BuildingType.GAS_EXTRACTOR, level = 1))
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + giant)
        )
        val upgraded = game.startUpgrade(giant.id, slotId = 10, buildingType = BuildingType.GAS_EXTRACTOR)
        assertNotNull(upgraded.planet(giant.id)!!.slot(10)!!.upgradeCompletesAt)
        assertEquals(0, upgraded.planet(giant.id)!!.hqLevel)
    }

    @Test
    fun `gas giant rejects colonize and captures by orbital battle without ground assault or hq`() = runTest {
        val base = GameStateSeed.newGame(now)
        val giant = gasGiant(ownerId = "npc_giant").ensureBuildingSlots()
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + giant)
        )

        val colonizeError = assertFailsWith<Exception> {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = giant.id,
                    missionType = MissionType.COLONIZE,
                    ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1)
                )
            )
        }
        assertTrue(colonizeError.message.orEmpty().contains("твёрдой поверхности"))

        val launch = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = giant.id,
                missionType = MissionType.ATTACK,
                ships = mapOf(
                    ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
                    ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2
                )
            )
        )
        val mission = launch.fleets.last()
        now = mission.arrivalTime
        val arrived = game.getPlayerState().mission(mission.missionId)!!
        assertEquals(MissionStatus.ARRIVED, arrived.status)
        now = arrived.orbitEndsAt
        val captured = game.getPlayerState().planet(giant.id)!!
        assertEquals(base.player.id, captured.ownerId)
        assertEquals(0, captured.hqLevel, "На газовом гиганте нет Штаба")
        assertTrue(captured.garrison.isEmpty(), "Наземного гарнизона на гиганте нет")
        assertEquals(listOf(10, 11, 12), captured.slots.map { it.slotId })
        val report = game.getPlayerState().battleReports.last { it.planetId == giant.id }
        assertEquals(0, report.groundRounds, "Наземная фаза для газового гиганта не проводится")
        assertTrue(report.orbitalCapture)
    }

    @Test
    fun `combat engine captures gas giant after orbital victory only`() {
        val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val defenderFighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val giant = gasGiant(
            ownerId = "npc_giant",
            slots = listOf(BuildingSlot(slotId = 10, type = BuildingType.ORBITAL_DEFENSE, level = 1))
        ).copy(
            garrison = mapOf(com.voidalliances.core.model.TroopType.INFANTRY to 50),
            stationedFleet = mapOf(defenderFighter to 1)
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = giant,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.VESPERA,
                    ships = mapOf(carrier to 1, fighter to 6)
                ),
                defenderPlayerId = "npc_giant",
                defenderFaction = Faction.AEGIS,
                seed = 11L
            )
        )
        assertTrue(resolution.report.orbitalCapture)
        assertTrue(resolution.report.isPlanetCaptured)
        assertEquals(0, resolution.report.groundRounds)
        assertTrue(resolution.planet.garrison.isEmpty())
    }

    @Test
    fun `planet sizes and gas giant define deterministic slot limits`() {
        val base = Planet(
            id = "base",
            systemId = "system_sol",
            ownerId = "player_local",
            name = "Base",
            biome = Biome.TERRAN
        )
        assertEquals(5, PlanetBuildingRules.slotLimit(base.copy(planetSize = PlanetSize.SMALL)))
        assertEquals(6, PlanetBuildingRules.slotLimit(base.copy(planetSize = PlanetSize.MEDIUM)))
        assertEquals(8, PlanetBuildingRules.slotLimit(base.copy(planetSize = PlanetSize.LARGE)))
        assertEquals(3, PlanetBuildingRules.slotLimit(base.copy(biome = Biome.GAS_GIANT)))
        assertEquals(8, PlanetBuildingRules.slotLimit(base.copy(id = "planet_helios")))
        // Полная сетка: 5/6/8 наземных слотов + орбитальный слот 10.
        assertEquals(
            listOf(0, 1, 2, 3, 4, 10),
            base.copy(planetSize = PlanetSize.SMALL).ensureBuildingSlots().slots.map { it.slotId }
        )
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5, 10),
            base.copy(planetSize = PlanetSize.MEDIUM).ensureBuildingSlots().slots.map { it.slotId }
        )
    }

    @Test
    fun `slot limit pluralization and visible slot helper hide phantom empty slots`() {
        assertEquals("1 слот", PlanetBuildingRules.slotCountLabel(1))
        assertEquals("2 слота", PlanetBuildingRules.slotCountLabel(2))
        assertEquals("3 слота", PlanetBuildingRules.slotCountLabel(3))
        assertEquals("4 слота", PlanetBuildingRules.slotCountLabel(4))
        assertEquals("5 слотов", PlanetBuildingRules.slotCountLabel(5))
        assertEquals("6 слотов", PlanetBuildingRules.slotCountLabel(6))
        assertEquals("8 слотов", PlanetBuildingRules.slotCountLabel(8))
        assertEquals("11 слотов", PlanetBuildingRules.slotCountLabel(11))
        assertEquals("21 слот", PlanetBuildingRules.slotCountLabel(21))

        val medium = Planet(
            id = "planet_medium_old",
            systemId = "system_sol",
            ownerId = "player_local",
            name = "Medium Old",
            biome = Biome.TERRAN,
            planetSize = PlanetSize.MEDIUM,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 1),
                BuildingSlot(slotId = 2),
                BuildingSlot(slotId = 3),
                BuildingSlot(slotId = 4),
                BuildingSlot(slotId = 5),
                BuildingSlot(slotId = 6), // фантомный пустой сверх лимита
                BuildingSlot(slotId = 7), // фантомный пустой сверх лимита
                BuildingSlot(slotId = 8, type = BuildingType.BARRACKS, level = 1), // старое здание
                BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID)
            )
        )
        assertEquals(6, PlanetBuildingRules.maxGroundSlots(medium))
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 8), PlanetBuildingRules.visibleGroundSlotIndices(medium))
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5, 8),
            PlanetBuildingRules.visibleGroundSlots(medium).map { it.slotId }
        )
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5, 8, BuildingSlot.ORBITAL_SLOT_ID),
            PlanetBuildingRules.visibleSlotIds(medium)
        )
        assertTrue(PlanetBuildingRules.visibleGroundSlotIndices(medium).none { it in 6..7 })
        val reason = PlanetBuildingRules.slotBlockReason(medium, 7)!!
        assertTrue(reason.contains("6 слотов"), "Правильное склонение: $reason")
        assertFalse(reason.contains("6 слота"))

        val small = medium.copy(planetSize = PlanetSize.SMALL)
        val large = medium.copy(planetSize = PlanetSize.LARGE)
        assertEquals(5, PlanetBuildingRules.maxGroundSlots(small))
        assertEquals(8, PlanetBuildingRules.maxGroundSlots(large))
        assertTrue(PlanetBuildingRules.slotBlockReason(medium, 9)!!.contains("6 слотов"))
        assertTrue(PlanetBuildingRules.slotBlockReason(small, 9)!!.contains("5 слотов"))
        assertTrue(PlanetBuildingRules.slotBlockReason(large, 9)!!.contains("8 слотов"))
        assertEquals(0, PlanetBuildingRules.maxGroundSlots(gasGiant()))
        assertTrue(PlanetBuildingRules.visibleGroundSlotIndices(gasGiant()).isEmpty())
    }

    @Test
    fun `unique buildings and mine limits are enforced on solid planets and mirrored in busy intercept`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val game = LocalAuthoritativeServer(clock = { now })

        // Склад, верфь, казарма уже есть на Helios: новый дубликат запрещён.
        listOf(BuildingType.STORAGE, BuildingType.SHIPYARD, BuildingType.BARRACKS).forEach { type ->
            val error = assertFailsWith<Exception> {
                game.startUpgrade("planet_helios", slotId = 7, buildingType = type)
            }
            assertTrue(
                error.message.orEmpty().contains("уникальн") || error.message.orEmpty().contains("уже есть"),
                "Причина: ${error.message}"
            )
        }
        // Вторая шахта металла разрешена (лимит 2).
        val secondMine = game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        assertTrue(secondMine.planet("planet_helios")!!.slot(7)!!.isUpgrading)

        // Перехват занятой очереди зеркалит запреты: дубликат склада не даёт списать VC.
        val busyPlanet = home.copy(
            slots = home.slots.map { slot ->
                if (slot.slotId == 7) slot.copy(
                    type = BuildingType.METAL_MINE,
                    level = 1,
                    upgradeCompletesAt = now + 180_000L
                ) else slot
            }
        )
        val duplicateIntercept = BusyQueueInterceptRules.evaluate(
            planet = busyPlanet,
            newSlotId = 10,
            newType = BuildingType.STORAGE,
            voidCores = 50L,
            now = now
        )
        assertNotNull(duplicateIntercept)
        assertFalse(duplicateIntercept.canConfirm)
        assertFalse(duplicateIntercept.canStartNewBuild)
        assertTrue(
            duplicateIntercept.blockReason.orEmpty().contains("уник") ||
                duplicateIntercept.blockReason.orEmpty().contains("уже есть")
        )

        // Газовый гигант: HQ запрещён и в перехвате.
        val giant = gasGiant(ownerId = "player_local").ensureBuildingSlots().copy(
            slots = listOf(
                BuildingSlot(slotId = 10, type = BuildingType.GAS_EXTRACTOR, level = 1, upgradeCompletesAt = now + 180_000L),
                BuildingSlot(slotId = 11, type = BuildingType.STORAGE, level = 1),
                BuildingSlot(slotId = 12)
            )
        )
        val giantIntercept = BusyQueueInterceptRules.evaluate(
            planet = giant,
            newSlotId = 12,
            newType = BuildingType.HQ,
            voidCores = 50L,
            now = now
        )
        assertNotNull(giantIntercept)
        assertFalse(giantIntercept.canConfirm)
        assertTrue(giantIntercept.blockReason.orEmpty().contains("газовом гиганте"))
    }

    @Test
    fun `legacy save with more built slots loads and can still upgrade existing buildings`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val legacy = home.copy(
            slots = home.slots + listOf(
                BuildingSlot(slotId = 8, type = BuildingType.METAL_MINE, level = 1),
                BuildingSlot(slotId = 9)
            )
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets.map { if (it.id == home.id) legacy else it })
        )
        val loaded = game.getPlayerState().planet(home.id)!!
        assertEquals(1, loaded.slot(8)!!.level, "Старые постройки не удаляются")
        // Новое строительство в слоте сверх лимита запрещено.
        val blocked = assertFailsWith<Exception> {
            game.startUpgrade(home.id, slotId = 9, buildingType = BuildingType.METAL_MINE)
        }
        assertTrue(blocked.message.orEmpty().contains("закрыт") || blocked.message.orEmpty().contains("лимит"))
        // Прокачка уже существующего здания работает даже сверх нового лимита.
        val upgraded = game.startUpgrade(home.id, slotId = 8, buildingType = BuildingType.METAL_MINE)
        assertTrue(upgraded.planet(home.id)!!.slot(8)!!.isUpgrading)
    }
}
