package com.voidalliances.core.fleet

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleCosmetics
import com.voidalliances.core.combat.BattleLosses
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipCondition
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUids
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.tech.TechTreeState
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Проход 13: глобальный лимит носителей, уникальный `flagshipUid` и
 * утилитарное ветеранство флагмана (4 ранга, только прикладные бонусы).
 */
class FlagshipProgressionTest {

    private val now: Long = 1_700_000_000_000L
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val rules = BalanceConfig.FlagshipVeteranRules()

    private fun planet(
        id: String,
        systemId: String,
        orbit: Int,
        hq: Int = 1,
        owner: String = "p1",
        fleet: Map<ShipType, Int> = emptyMap(),
        shipyard: Int = 0,
    ) = Planet(
        id = id,
        systemId = systemId,
        ownerId = owner,
        name = id.replace('_', ' ').replaceFirstChar { it.uppercase() },
        biome = Biome.TERRAN,
        orbit = orbit,
        resources = Resources(metal = 500_000.0, gas = 500_000.0, crystals = 500_000.0),
        slots = buildList {
            add(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = hq))
            if (shipyard > 0) {
                add(BuildingSlot(slotId = 1, type = BuildingType.SHIPYARD, level = shipyard))
                add(BuildingSlot(slotId = 2, type = BuildingType.TECH_LAB, level = shipyard))
            }
        },
        stationedFleet = fleet,
    )

    private fun state(
        hq: Int = 1,
        tech: TechTreeState = TechTreeState(),
        planets: List<Planet>? = null,
    ): GameState = GameState(
        player = PlayerProfile(id = "p1", nickname = "Pilot", faction = Faction.AEGIS, createdAt = now),
        planets = planets ?: listOf(
            planet("pl_home", "sys_1", 1, hq = hq, fleet = mapOf(carrier to 1)),
            planet("pl_near", "sys_2", 1, hq = hq),
        ),
        systems = listOf(StarSystem("sys_1", "Home", 0.0, 0.0), StarSystem("sys_2", "Near", 2.0, 0.0)),
        techTree = tech,
        serverTimestamp = now,
    )

    // ---------------------------------------------------------------------
    // Ветеранство: ранги и бонусы
    // ---------------------------------------------------------------------

    @Test
    fun `four veteran ranks follow xp thresholds`() {
        assertEquals(0, FlagshipVeterancy.rankFor(0, rules))
        assertEquals(0, FlagshipVeterancy.rankFor(99, rules))
        assertEquals(1, FlagshipVeterancy.rankFor(100, rules))
        assertEquals(1, FlagshipVeterancy.rankFor(299, rules))
        assertEquals(2, FlagshipVeterancy.rankFor(300, rules))
        assertEquals(2, FlagshipVeterancy.rankFor(649, rules))
        assertEquals(3, FlagshipVeterancy.rankFor(650, rules))
        assertEquals(3, FlagshipVeterancy.rankFor(99_999, rules))
        assertEquals("Новобранец", FlagshipVeterancy.titleForRank(0))
        assertEquals("Опытный", FlagshipVeterancy.titleForRank(1))
        assertEquals("Ветеран", FlagshipVeterancy.titleForRank(2))
        assertEquals("Ас", FlagshipVeterancy.titleForRank(3))
    }

    @Test
    fun `rank bonuses are utility only with no hp or damage buffs`() {
        val rank1 = FlagshipVeterancy.bonusesOfRank(1, rules)
        assertEquals(0.15, rank1.lootBonus)
        assertTrue(rank1.repairFactor < 1.0)
        assertTrue(rank1.warpBonus > 0.0)
        assertEquals(0.0, rank1.escortSave)

        val rank2 = FlagshipVeterancy.bonusesOfRank(2, rules)
        assertEquals(0.30, rank2.lootBonus)
        assertEquals(0.15, rank2.escortSave)

        val rank3 = FlagshipVeterancy.bonusesOfRank(3, rules)
        assertEquals(0.45, rank3.lootBonus)
        assertEquals(0.25, rank3.escortSave)
        assertEquals(0.30, 1.0 - rank3.repairFactor, 1e-9)
        assertEquals(0.25, rank3.warpBonus, 1e-9)
        assertNull(FlagshipVeterancy.nextRankXp(650, rules))
        assertEquals(100, FlagshipVeterancy.nextRankXp(0, rules))
    }

    @Test
    fun `veteran travel and loot apply only the utility bonuses`() {
        assertEquals(100L, FlagshipVeterancy.travelSeconds(110L, 0.10))
        assertEquals(110L, FlagshipVeterancy.travelSeconds(110L, 0.0))
        val loot = FlagshipVeterancy.lootResources(Resources(metal = 100.0, gas = 50.0, crystals = 10.0), 1.3)
        assertEquals(130.0, loot.metal)
        assertEquals(65.0, loot.gas)
        assertEquals(13.0, loot.crystals)
    }

    // ---------------------------------------------------------------------
    // Глобальный лимит носителей
    // ---------------------------------------------------------------------

    @Test
    fun `empire flagship limit follows the highest HQ level`() {
        val rules = BalanceConfig.FlagshipLimitRules()
        assertEquals(1, rules.limitFor(1, hasCommandTech = false))
        assertEquals(1, rules.limitFor(2, hasCommandTech = false))
        assertEquals(2, rules.limitFor(3, hasCommandTech = false))
        assertEquals(2, rules.limitFor(4, hasCommandTech = false))
        assertEquals(3, rules.limitFor(5, hasCommandTech = false))
        assertEquals(3, rules.limitFor(6, hasCommandTech = false))
        assertEquals(4, rules.limitFor(7, hasCommandTech = false))
        assertEquals(4, rules.limitFor(12, hasCommandTech = false))
        // [V68] Единый лимит империи уважает потолок Уровня Командира (на ур.1 всегда 1).
        assertEquals(1, FleetLoadout.empireFlagshipLimit(state(hq = 1)))
        assertEquals(1, FleetLoadout.empireFlagshipLimit(state(hq = 12)))
    }

    @Test
    fun `fleet command technology adds one flagship up to the absolute cap`() {
        val rules = BalanceConfig.FlagshipLimitRules()
        assertEquals(2, rules.limitFor(1, hasCommandTech = true))
        assertEquals(5, rules.limitFor(7, hasCommandTech = true))
        assertEquals(5, rules.limitFor(9, hasCommandTech = true))
        // [V68] Технология не обходит потолок Уровня Командира.
        val tech = TechTreeState(completed = setOf("PLASMA_DRIVES"))
        assertEquals(1, FleetLoadout.empireFlagshipLimit(state(hq = 7, tech = tech)))
    }

    @Test
    fun `shipyard blocks a carrier order above the global limit`() = runTest {
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = state(hq = 1, planets = listOf(planet("pl_home", "sys_1", 1, hq = 1, fleet = mapOf(carrier to 1), shipyard = 3))),
            balanceConfig = BalanceConfig.default()
        )
        val error = try {
            game.buildShips("pl_home", carrier, 1)
            null
        } catch (e: GameException) {
            e
        }
        assertNotNull(error)
        assertTrue(error.message!!.contains("лимит флагманов империи (1/1)"))
    }

    @Test
    fun `shipyard counts carriers in queues missions and orbits`() {
        val queued = Planet(
            id = "pl_queue",
            systemId = "sys_1",
            ownerId = "p1",
            name = "Queue",
            biome = Biome.TERRAN,
            orbit = 2,
            resources = Resources(metal = 500_000.0, gas = 500_000.0, crystals = 500_000.0),
            slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 5)),
            stationedFleet = mapOf(carrier to 1),
            shipBuildQueue = listOf(
                com.voidalliances.core.model.ShipBuildOrder(
                    orderId = "o1",
                    shipType = carrier.blueprint,
                    remainingCount = 2,
                    completesAt = now + 10_000L
                )
            )
        )
        val base = state(hq = 5, planets = listOf(queued)).let { s ->
            s.copy(
                player = s.player.copy(
                    commanderXp = com.voidalliances.core.progression.CommanderProgression.thresholdForLevel(5)
                )
            )
        }
        assertEquals(3, FleetLoadout.empireFlagshipCount(base))
        assertEquals(3, FleetLoadout.empireFlagshipLimit(base))
    }

    // ---------------------------------------------------------------------
    // uid и метаданные
    // ---------------------------------------------------------------------

    @Test
    fun `flagship uid is deterministic and collision free per planet slot`() {
        val first = FlagshipUids.uid("p1", "pl_home", carrier, 0)
        val second = FlagshipUids.uid("p1", "pl_home", carrier, 1)
        assertEquals(first, FlagshipUids.uid("p1", "pl_home", carrier, 0))
        assertNotEquals(first, second)
        assertEquals("pl_home:${carrier.id}", FlagshipConditions.keyFor("pl_home", carrier, 0))
        assertEquals("pl_home:${carrier.id}#2", FlagshipConditions.keyFor("pl_home", carrier, 1))
    }

    @Test
    fun `emergency warp keeps uid name tier and adds retreat xp`() {
        val key = FlagshipNames.key("pl_home", carrier)
        val base = state().copy(
            planets = state().planets.map { it.copy(stationedFleet = emptyMap()) },
            player = state().player.copy(
                flagshipNames = mapOf(key to "Аврора"),
                flagshipConditions = mapOf(
                    key to FlagshipCondition(
                        flagshipId = key,
                        flagshipUid = "fs_test",
                        tier = ShipTier.MK1,
                        veteranXp = 650,
                        veteranRank = 3
                    )
                )
            )
        )
        val report = BattleReport(
            battleId = "b1",
            planetId = "pl_home",
            seed = 1L,
            attackerPlayerId = "p1",
            defenderPlayerId = "npc_pirate",
            winnerId = "npc_pirate",
            isPlanetCaptured = false,
            attackerLosses = BattleLosses(ships = mapOf(carrier to 1)),
            defenderLosses = BattleLosses(),
            lootedResources = Resources(),
            cosmeticLoadouts = BattleCosmetics(),
            events = emptyList(),
            spaceRounds = 2,
            groundRounds = 0
        )
        val warp = FlagshipOps.applyEmergencyWarp(
            state = base,
            report = report,
            originPlanetId = "pl_home",
            battleSystemId = "sys_1",
            committedShips = mapOf(carrier to 1),
            rules = BalanceConfig.FlagshipRepairRules(),
            veteran = rules
        )
        val newKey = FlagshipNames.key("pl_near", carrier)
        val condition = warp.state.player.flagshipConditions[newKey]
        assertNotNull(condition)
        assertEquals("fs_test", condition.flagshipUid)
        assertEquals(650 + rules.xpEmergencyWarp, condition.veteranXp)
        assertEquals(3, condition.veteranRank)
        assertEquals("Аврора", warp.state.player.flagshipNames[newKey])
        assertEquals(ShipTier.MK1, condition.tier)
    }

    @Test
    fun `retreat escort save restores a share of lost escorts at high rank`() {
        val key = FlagshipNames.key("pl_home", carrier)
        val base = state().copy(
            planets = state().planets.map { it.copy(stationedFleet = emptyMap()) },
            player = state().player.copy(
                flagshipConditions = mapOf(
                    key to FlagshipCondition(
                        flagshipId = key,
                        flagshipUid = "fs_test",
                        tier = ShipTier.MK1,
                        veteranXp = 650,
                        veteranRank = 3
                    )
                )
            )
        )
        val report = BattleReport(
            battleId = "b2",
            planetId = "pl_home",
            seed = 2L,
            attackerPlayerId = "p1",
            defenderPlayerId = "npc_pirate",
            winnerId = "npc_pirate",
            isPlanetCaptured = false,
            attackerLosses = BattleLosses(ships = mapOf(carrier to 1, fighter to 4)),
            defenderLosses = BattleLosses(),
            lootedResources = Resources(),
            cosmeticLoadouts = BattleCosmetics(),
            events = emptyList(),
            spaceRounds = 2,
            groundRounds = 0
        )
        val warp = FlagshipOps.applyEmergencyWarp(
            state = base,
            report = report,
            originPlanetId = "pl_home",
            battleSystemId = "sys_1",
            committedShips = mapOf(carrier to 1, fighter to 4),
            rules = BalanceConfig.FlagshipRepairRules(),
            veteran = rules
        )
        // 4 истребителя потеряны, ранг «Ас» сохраняет 25% -> 1 корабль.
        assertEquals(1, warp.report.survivingAttackerShips[fighter])
    }

    @Test
    fun `veteran repair shortens the timer without changing the cost`() {
        val key = FlagshipNames.key("pl_home", carrier)
        val base = state().copy(
            player = state().player.copy(
                flagshipConditions = mapOf(
                    key to FlagshipCondition(
                        flagshipId = key,
                        flagshipUid = "fs_test",
                        tier = ShipTier.MK1,
                        damagePercent = 100,
                        veteranXp = 650,
                        veteranRank = 3
                    )
                )
            )
        )
        val repairRules = BalanceConfig.FlagshipRepairRules()
        val repaired = FlagshipOps.startRepair(base, "pl_home", carrier, now, repairRules)
        val condition = repaired.player.flagshipConditions[key]
        assertNotNull(condition)
        val baseDuration = repairRules.durationMs(ShipTier.MK1)
        val applied = condition.repairCompletesAt - condition.repairStartedAt
        assertEquals((baseDuration * 0.70).toLong(), applied)
        assertEquals(
            repairRules.cost(ShipTier.MK1).metal,
            base.planet("pl_home")!!.resources.metal - repaired.planet("pl_home")!!.resources.metal
        )
    }

    @Test
    fun `award adds xp to the carrier and ignores fleets without a carrier`() {
        val without = FlagshipVeterancy.award(state(), "pl_home", mapOf(fighter to 3), 35, rules)
        assertEquals(0, without.player.flagshipConditions.size)

        val awarded = FlagshipVeterancy.award(state(), "pl_home", mapOf(carrier to 1), 35, rules)
        val condition = FlagshipConditions.of(awarded.player, "pl_home", carrier)
        assertEquals(35, condition.veteranXp)
        assertEquals(0, condition.veteranRank)
        assertTrue(condition.flagshipUid.isNotBlank())

        val twice = FlagshipVeterancy.award(awarded, "pl_home", mapOf(carrier to 1), 300, rules)
        assertEquals(335, FlagshipConditions.of(twice.player, "pl_home", carrier).veteranXp)
        assertEquals(2, FlagshipConditions.of(twice.player, "pl_home", carrier).veteranRank)
    }

    @Test
    fun `deploy to a planet that already has the same carrier keeps both metadata keys`() = runTest {
        var clockNow = now
        val key = FlagshipNames.key("pl_home", carrier)
        val base = state(
            planets = listOf(
                planet("pl_home", "sys_1", 1, hq = 3, fleet = mapOf(carrier to 1)),
                planet("pl_near", "sys_2", 1, hq = 3, fleet = mapOf(carrier to 1)),
            )
        ).copy(
            player = state().player.copy(
                flagshipNames = mapOf(key to "Аврора"),
                flagshipConditions = mapOf(
                    key to FlagshipCondition(
                        flagshipId = key,
                        flagshipUid = "fs_test",
                        tier = ShipTier.MK1,
                        veteranXp = 300,
                        veteranRank = 2
                    )
                )
            )
        )
        val game = LocalAuthoritativeServer(clock = { clockNow }, seed = base, balanceConfig = BalanceConfig.default())
        val launched = game.launchFleet(
            com.voidalliances.core.net.LaunchFleetRequest(
                originPlanetId = "pl_home",
                targetPlanetId = "pl_near",
                missionType = com.voidalliances.core.model.MissionType.DEPLOY,
                ships = mapOf(carrier to 1)
            )
        )
        val mission = launched.fleets.last()
        // [V62e-7a] Переброска флагмана прибывает сразу, без орбитальной процедуры.
        clockNow = mission.arrivalTime
        val after = game.getPlayerState()
        val movedKey = FlagshipConditions.keyFor("pl_near", carrier, 1)
        val moved = after.player.flagshipConditions[movedKey]
        assertNotNull(moved)
        assertEquals("fs_test", moved.flagshipUid)
        assertEquals(300, moved.veteranXp)
        assertEquals("Аврора", after.player.flagshipNames[movedKey])
        assertNull(after.player.flagshipConditions[key])
        assertEquals(2, after.planet("pl_near")!!.stationedFleet[carrier])
    }
}
