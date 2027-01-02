package com.voidalliances.core.tutorial

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrologueTrackerTest {

    private val now = 1_700_000_000_000L

    private fun player() = PlayerProfile(
        id = "player_local",
        nickname = "Commander",
        faction = Faction.VESPERA,
        voidCores = 250L
    )

    private fun planet(
        slots: List<BuildingSlot> = listOf(
            BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1)
        ),
        garrison: Map<TroopType, Int> = emptyMap(),
        stationedFleet: Map<ShipType, Int> = emptyMap(),
        resources: Resources = Resources(metal = 100.0, gas = 50.0, crystals = 10.0),
        capital: Faction? = Faction.VESPERA
    ) = Planet(
        id = "planet_helios",
        systemId = "system_sol",
        ownerId = "player_local",
        name = "Helios Prime",
        biome = Biome.TERRAN,
        capitalFaction = capital,
        resources = resources,
        slots = slots,
        garrison = garrison,
        stationedFleet = stationedFleet
    )

    private fun state(
        planets: List<Planet> = listOf(planet()),
        fleets: List<FleetMission> = emptyList()
    ) = GameState(
        player = player(),
        planets = planets,
        fleets = fleets,
        serverTimestamp = now
    )

    @Test
    fun progressIsDerivedFromState() {
        val started = state(
            planets = listOf(
                planet(
                    slots = listOf(
                        BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                        BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 2),
                        BuildingSlot(slotId = 2, type = BuildingType.SHIPYARD, level = 1),
                        BuildingSlot(slotId = 3, type = BuildingType.BARRACKS, level = 1)
                    ),
                    garrison = mapOf(TroopType.INFANTRY to 5)
                )
            )
        )

        assertTrue(PrologueTracker.stepDone(started, "mine_upgrade"))
        assertTrue(PrologueTracker.stepDone(started, "shipyard_built"))
        assertTrue(PrologueTracker.stepDone(started, "barracks_marines"))
        assertFalse(PrologueTracker.stepDone(started, "first_ship"))
        assertFalse(PrologueTracker.stepDone(started, "research_started"))
        assertFalse(PrologueTracker.stepDone(started, "expedition_sent"))
        assertFalse(PrologueTracker.stepDone(started, "hq_upgrade"))

        val status = PrologueTracker.status(started)
        assertEquals(7, status.total)
        assertEquals(3, status.doneCount)
        assertEquals(0, status.claimedCount)
        assertTrue(status.hasClaimable)
        assertFalse(status.allClaimed)
        assertTrue(status.visible)
    }

    @Test
    fun expeditionAndShipStepsClose() {
        val mission = FleetMission(
            missionId = "mission_1",
            ownerId = "player_local",
            originPlanetId = "planet_helios",
            missionType = MissionType.SPY,
            ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1),
            departureTime = now,
            arrivalTime = now + 10_000L
        )
        val played = state(
            planets = listOf(
                planet(stationedFleet = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 9))
            ),
            fleets = listOf(mission)
        )
        assertTrue(PrologueTracker.stepDone(played, "expedition_sent"))
        assertTrue(PrologueTracker.stepDone(played, "first_ship"))

        val upgraded = state(
            planets = listOf(
                planet(
                    slots = listOf(
                        BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2)
                    )
                )
            )
        )
        assertTrue(PrologueTracker.stepDone(upgraded, "hq_upgrade"))
    }

    @Test
    fun expeditionStepStaysDoneAfterFleetReturns() {
        // Флот уже вернулся на базу: в полёте никого нет.
        val returned = state(
            planets = listOf(
                planet(stationedFleet = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1))
            ),
            fleets = emptyList()
        )
        assertFalse(PrologueTracker.stepDone(returned, "expedition_sent"))

        // Сервер отметил прошлый вылет: шаг 6 остаётся выполненным.
        val afterFlight = returned.copy(
            player = returned.player.copy(hasDispatchedFleet = true)
        )
        assertTrue(PrologueTracker.stepDone(afterFlight, "expedition_sent"))
    }

    @Test
    fun claimingRewardAddsResourcesAndCredits() = runTest {
        val seed = state(
            planets = listOf(
                planet(
                    slots = listOf(
                        BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2),
                        BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 2)
                    )
                )
            )
        )
        val server = LocalAuthoritativeServer(clock = { now }, seed = seed)

        val afterMine = server.claimPrologueReward("mine_upgrade")
        assertTrue("mine_upgrade" in afterMine.player.claimedPrologueSteps)
        val stock = afterMine.planet("planet_helios")!!.resources
        // [V71a] Анти-инфляция пролога (~27%): стартовые 100/50/10 + награда 110/45/30.
        assertTrue(stock.metal >= 210.0)
        assertTrue(stock.gas >= 95.0)
        assertTrue(stock.crystals >= 40.0)

        val afterHq = server.claimPrologueReward("hq_upgrade")
        assertEquals(253L, afterHq.player.voidCores)
        assertTrue(afterHq.planet("planet_helios")!!.resources.metal >= 390.0)
    }

    @Test
    fun repeatedClaimIsRejected() = runTest {
        val server = LocalAuthoritativeServer(
            clock = { now },
            seed = state(
                planets = listOf(
                    planet(
                        slots = listOf(
                            BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                            BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 2)
                        )
                    )
                )
            )
        )
        server.claimPrologueReward("mine_upgrade")
        assertFailsWith<GameException> { server.claimPrologueReward("mine_upgrade") }
    }

    @Test
    fun uncompletedStepClaimIsRejected() = runTest {
        val server = LocalAuthoritativeServer(clock = { now }, seed = state())
        assertFailsWith<GameException> { server.claimPrologueReward("expedition_sent") }
        assertFailsWith<GameException> { server.claimPrologueReward("unknown_step") }
    }

    @Test
    fun dismissHidesTracker() = runTest {
        val server = LocalAuthoritativeServer(clock = { now }, seed = state())
        assertTrue(PrologueTracker.status(server.state.value).visible)

        val dismissed = server.dismissPrologue()
        assertTrue(dismissed.player.prologueDismissed)
        assertTrue(dismissed.prologue.dismissed)
        assertFalse(PrologueTracker.status(dismissed).visible)

        val again = server.dismissPrologue()
        assertEquals(dismissed.player, again.player)
    }

    @Test
    fun oldSaveDeserializesWithSafeDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val profile = json.decodeFromString<PlayerProfile>(
            """{"id":"player_local","nickname":"Commander","faction":"AEGIS"}"""
        )
        assertTrue(profile.claimedPrologueSteps.isEmpty())
        assertFalse(profile.prologueDismissed)
        assertFalse(profile.hasDispatchedFleet)
    }

    @Test
    fun defaultRulesHaveSevenUniqueSteps() {
        val steps = com.voidalliances.core.balance.PrologueRules.defaultSteps()
        assertEquals(7, steps.size)
        assertEquals(7, steps.map { it.id }.toSet().size)
        assertEquals("hq_upgrade", steps.last().id)
        assertTrue(steps.last().rewardVoidCores > 0L)
        assertTrue(steps.all { it.title.isNotBlank() && it.description.isNotBlank() })
    }
}
