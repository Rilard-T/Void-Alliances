package com.voidalliances.core.economy

import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoordinateDistanceTest {

    @Test
    fun `systemBoundaryCoords always lie on SYSTEM_EXIT_RADIUS_UNITS`() {
        val sol = StarSystem("sol", "Sol", 0.0, 0.0)
        val kepler = StarSystem("kepler", "Kepler", 14.0, 9.0)

        val exit = OrbitalMotion.systemBoundaryCoords(sol, kepler)
        val entry = OrbitalMotion.systemBoundaryCoords(kepler, sol)

        assertEquals(OrbitalMotion.SYSTEM_EXIT_RADIUS_UNITS, hypot(exit.first, exit.second), 1e-6)
        assertEquals(OrbitalMotion.SYSTEM_EXIT_RADIUS_UNITS, hypot(entry.first, entry.second), 1e-6)
        // Противоположные направления.
        assertEquals(-exit.first, entry.first, 1e-6)
        assertEquals(-exit.second, entry.second, 1e-6)
    }

    @Test
    fun `interSystemDistanceUnits accounts for exit leg warp and entry leg`() {
        val sol = StarSystem("sol", "Sol", 0.0, 0.0)
        val kepler = StarSystem("kepler", "Kepler", 14.0, 9.0)
        val origin = 1.4 to 0.0
        val target = -2.0 to 1.5

        val full = Economy.interSystemDistanceUnits(sol, origin, kepler, target)
        val warpOnly = hypot(kepler.x - sol.x, kepler.y - sol.y)
        assertTrue(full > warpOnly)

        val ships = mapOf(ShipType(ShipClass.CARGO, ShipTier.MK1) to 1)
        val tFull = Economy.travelSeconds(full, ships, Faction.AEGIS)
        val tIntra = Economy.travelSeconds(Economy.intraSystemDistanceUnits(origin, target), ships, Faction.AEGIS)
        assertTrue(tFull > tIntra)
    }

    @Test
    fun `missionSystems keeps targetSystemId after cleared anomaly is removed`() {
        val sol = StarSystem("sol", "Sol", 0.0, 0.0)
        val kepler = StarSystem("kepler", "Kepler", 14.0, 9.0)
        val state = GameState(
            player = PlayerProfile(id = "p1", nickname = "Cmd", faction = Faction.AEGIS),
            systems = listOf(sol, kepler),
            planets = listOf(
                com.voidalliances.core.model.Planet(
                    id = "pl1",
                    systemId = "sol",
                    ownerId = "p1",
                    name = "Helios",
                    biome = com.voidalliances.core.model.Biome.TERRAN,
                )
            ),
            anomalies = emptyList(),
            fleets = listOf(
                FleetMission(
                    missionId = "m_cleared",
                    ownerId = "p1",
                    originPlanetId = "pl1",
                    targetAnomalyId = "anm_gone",
                    targetSystemId = "kepler",
                    missionType = MissionType.ATTACK,
                    ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1),
                    departureTime = 0L,
                    arrivalTime = 1000L,
                )
            ),
        )
        assertEquals("sol" to "kepler", state.missionSystems(state.fleets.first()))
        assertTrue(state.isCrossSystem(state.fleets.first()))
    }
}
