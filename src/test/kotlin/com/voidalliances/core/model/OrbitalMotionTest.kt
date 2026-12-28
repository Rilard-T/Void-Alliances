package com.voidalliances.core.model

import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.serialization.encodeToString
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OrbitalMotionTest {

    @Test
    fun `staticAnomalyPosition honors EventSpawnRules angle and stays stationary`() {
        val anomaly = SpaceAnomaly(
            id = "anm_pirate_1",
            systemId = "system_kepler",
            type = AnomalyType.PIRATE_AMBUSH,
            expiresAt = 2_000_000L,
            orbit = 3,
            angleRad = 1.25,
        )

        val p1 = OrbitalMotion.staticAnomalyPosition(index = 0, anomaly = anomaly)
        val p2 = OrbitalMotion.staticAnomalyPosition(index = 0, anomaly = anomaly)
        assertEquals(p1, p2)
        assertEquals(1.25, OrbitalMotion.staticAnomalyAngleRad(0, anomaly.id, anomaly.angleRad))
        assertEquals(OrbitalMotion.radius(3), OrbitalMotion.staticAnomalyRadius(0, anomaly.orbit, anomaly.angleRad))
        assertEquals(0.35f, p1.second)
    }

    @Test
    fun `staticAnomalyPosition separates seeded anomalies with default zero angle`() {
        val a1 = SpaceAnomaly(id = "seed_1", systemId = "system_kepler", type = AnomalyType.PIRATE_AMBUSH, expiresAt = 2_000_000L)
        val a2 = SpaceAnomaly(id = "seed_2", systemId = "system_kepler", type = AnomalyType.DERELICT_CRUISER, expiresAt = 2_000_000L)

        val p1 = OrbitalMotion.staticAnomalyPosition(index = 0, anomaly = a1)
        val p2 = OrbitalMotion.staticAnomalyPosition(index = 1, anomaly = a2)

        assertNotEquals(p1, p2)
        assertEquals(p1, OrbitalMotion.staticAnomalyPosition(index = 0, anomaly = a1))
    }

    @Test
    fun `staticClearedAnomalyPosition is deterministic and independent of time`() {
        val first = OrbitalMotion.staticClearedAnomalyPosition("anm_42")
        val second = OrbitalMotion.staticClearedAnomalyPosition("anm_42")
        assertEquals(first, second)
        assertEquals(0.35f, first.second)
    }

    @Test
    fun `warpExitAngleRad uses galaxy vector and deterministic seed fallback on zero vector`() {
        val angleEast = OrbitalMotion.warpExitAngleRad(10.0, 5.0, 20.0, 5.0, seed = 1L)
        assertEquals(0.0, angleEast, 1e-9)

        val angleNorth = OrbitalMotion.warpExitAngleRad(10.0, 5.0, 10.0, 15.0, seed = 1L)
        assertEquals(kotlin.math.PI / 2.0, angleNorth, 1e-9)

        val zeroA1 = OrbitalMotion.warpExitAngleRad(5.0, 5.0, 5.0, 5.0, seed = 12345L)
        val zeroA2 = OrbitalMotion.warpExitAngleRad(5.0, 5.0, 5.0, 5.0, seed = 12345L)
        val zeroB = OrbitalMotion.warpExitAngleRad(5.0, 5.0, 5.0, 5.0, seed = 99999L)
        assertEquals(zeroA1, zeroA2, 1e-12)
        assertNotEquals(zeroA1, zeroB)
        assertEquals(true, zeroA1 >= 0.0 && zeroA1 < 2.0 * kotlin.math.PI)
        assertEquals(true, zeroB >= 0.0 && zeroB < 2.0 * kotlin.math.PI)
    }

    @Test
    fun `patrolPose is deterministic, inherits planet offset, orbits outside planet, and moves smoothly with unit tangent`() {
        val now = 1_700_000_000_000L
        val poseA1 = OrbitalMotion.patrolPose(2.5f, -0.1f, 1.2f, "station_p1", now)
        val poseA2 = OrbitalMotion.patrolPose(2.5f, -0.1f, 1.2f, "station_p1", now)
        assertEquals(poseA1, poseA2)

        val distFromCenter = kotlin.math.hypot((poseA1.x - 2.5f).toDouble(), (poseA1.z - 1.2f).toDouble())
        assertEquals(OrbitalMotion.DEFAULT_PATROL_ORBIT_RADIUS.toDouble(), distFromCenter, 1e-4)

        val fwdLen = kotlin.math.sqrt(
            (poseA1.forwardX * poseA1.forwardX +
                poseA1.forwardY * poseA1.forwardY +
                poseA1.forwardZ * poseA1.forwardZ).toDouble()
        )
        assertEquals(1.0, fwdLen, 1e-4)

        // Inheriting planet offset shifts the orbit identically without altering forward direction.
        val shifted = OrbitalMotion.patrolPose(4.5f, 0.9f, -1.8f, "station_p1", now)
        assertEquals(poseA1.x + 2.0f, shifted.x, 1e-4f)
        assertEquals(poseA1.y + 1.0f, shifted.y, 1e-4f)
        assertEquals(poseA1.z - 3.0f, shifted.z, 1e-4f)
        assertEquals(poseA1.forwardX, shifted.forwardX, 1e-4f)

        // Smooth orbital progression over time.
        val later = OrbitalMotion.patrolPose(2.5f, -0.1f, 1.2f, "station_p1", now + 2_000L)
        assertNotEquals(poseA1.x, later.x)
        assertNotEquals(poseA1.z, later.z)
    }

    @Test
    fun `patrolPose advances at the configured slow angular speed`() {
        // 1.7e12 мс — это 80 000 с внутри суточного цикла, далеко от wrap.
        val now = 1_700_000_000_000L
        val dtMs = 5_000L
        val centerX = 2.5f
        val centerZ = 1.2f
        val first = OrbitalMotion.patrolPose(centerX, -0.1f, centerZ, "station_p1", now)
        val next = OrbitalMotion.patrolPose(centerX, -0.1f, centerZ, "station_p1", now + dtMs)
        val a0 = kotlin.math.atan2((first.z - centerZ).toDouble(), (first.x - centerX).toDouble())
        val a1 = kotlin.math.atan2((next.z - centerZ).toDouble(), (next.x - centerX).toDouble())
        var delta = a1 - a0
        if (delta > Math.PI) delta -= 2.0 * Math.PI
        if (delta < -Math.PI) delta += 2.0 * Math.PI
        val expected = OrbitalMotion.PATROL_ANGULAR_SPEED * (dtMs / 1000.0)
        assertEquals(expected, delta, 1e-4)
        // Припаркованный флот не должен обгонять планету на её орбите.
        assertEquals(true, OrbitalMotion.PATROL_ANGULAR_SPEED <= OrbitalMotion.ANGULAR_SPEED)
    }

    @Test
    fun `vega drift planets are spread across distinct orbital sectors without collinear parade`() {
        val now = 1_700_000_000_000L
        val state = GameStateSeed.newGame(now)
        val vegaPlanets = state.planets.filter { it.systemId == "system_vega" }
        assertEquals(4, vegaPlanets.size)

        val anglesA = vegaPlanets.map { OrbitalMotion.systemPlanetPhaseRad(it, vegaPlanets) }
        val anglesB = vegaPlanets.map { OrbitalMotion.systemPlanetPhaseRad(it, vegaPlanets) }
        assertEquals(anglesA, anglesB)

        val quadrants = anglesA.map { (Math.toDegrees(it) / 90.0).toInt() % 4 }.toSet()
        assertEquals(4, quadrants.size, "Все 4 планеты VEGA DRIFT должны занимать 4 разных квадранта: $anglesA")

        for (i in anglesA.indices) {
            for (j in i + 1 until anglesA.size) {
                val sepDeg = Math.toDegrees(OrbitalMotion.angularDistanceRad(anglesA[i], anglesA[j]))
                assertTrue(sepDeg >= 60.0, "Угловой разнос между ${vegaPlanets[i].id} и ${vegaPlanets[j].id} слишком мал: $sepDeg°")
            }
        }

        // Проверяем, что внутренние орбиты (rank 0 и rank 1) не выстраиваются в коллинеарную линию 180°.
        val sorted = vegaPlanets.sortedWith(compareBy<Planet> { it.orbit }.thenBy { it.id })
        val innerSepDeg = Math.toDegrees(
            OrbitalMotion.angularDistanceRad(
                OrbitalMotion.systemPlanetPhaseRad(sorted[0], vegaPlanets),
                OrbitalMotion.systemPlanetPhaseRad(sorted[1], vegaPlanets),
            )
        )
        assertTrue(
            abs(innerSepDeg - 180.0) >= 15.0,
            "Внутренние планеты VEGA DRIFT не должны образовывать линию 180° через звезду (получено $innerSepDeg°)",
        )
    }

    @Test
    fun `sol preserves 180-degree separation between vesta outpost and umbra reach`() {
        val now = 1_700_000_000_000L
        val state = GameStateSeed.newGame(now)
        val solPlanets = state.planets.filter { it.systemId == "system_sol" }
        val vesta = solPlanets.first { it.id == "planet_vesta" }
        val umbra = solPlanets.first { it.id == "planet_sol_umbra" }

        val sepDeg = Math.toDegrees(
            OrbitalMotion.angularDistanceRad(
                OrbitalMotion.systemPlanetPhaseRad(vesta, solPlanets),
                OrbitalMotion.systemPlanetPhaseRad(umbra, solPlanets),
            )
        )
        assertTrue(sepDeg >= 165.0, "Орбиты VESTA OUTPOST и UMBRA REACH должны оставаться разведены ~180° (получено $sepDeg°)")
    }

    @Test
    fun `seed has no legacy Krios planet names and legacy JSON save migrates Krios 1 to Xylar 1`() {
        val now = 1_700_000_000_000L
        val seeded = GameStateSeed.newGame(now)
        assertTrue(
            seeded.planets.none {
                it.name.contains("krios", ignoreCase = true) || it.name.contains("kryos", ignoreCase = true)
            },
            "Актуальный сид не должен содержать рудиментарных имён планет Krios/Kryos",
        )

        val json = LocalAuthoritativeServer.DEFAULT_JSON
        val legacyPlanets = seeded.planets.mapIndexed { idx, planet ->
            when (idx) {
                0 -> planet.copy(name = "Krios 1")
                1 -> planet.copy(name = "KRIOS 1")
                else -> planet
            }
        }
        val legacyState = seeded.copy(planets = legacyPlanets)
        val tmpFile = File.createTempFile("void_alliances_legacy_krios_", ".json")
        try {
            tmpFile.writeText(json.encodeToString(legacyState))
            val firstServer = LocalAuthoritativeServer(storageFile = tmpFile, clock = { now })
            val firstState = firstServer.state.value
            assertEquals("Xylar 1", firstState.planets[0].name)
            assertEquals("XYLAR 1", firstState.planets[1].name)
            assertFalse(firstState.planets.any { it.name.contains("krios", ignoreCase = true) })

            val secondServer = LocalAuthoritativeServer(storageFile = tmpFile, clock = { now })
            assertEquals(firstState.planets.map { it.name }, secondServer.state.value.planets.map { it.name })
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun `anomaly angle generator never returns exact zero reserved for legacy seeds`() {
        val now = 1_700_000_000_000L
        val seeded = GameStateSeed.newGame(now)
        val planets = seeded.planets.filter { it.systemId == "system_sol" }
        for (seed in 0L until 50L) {
            val spot = EventSpawnRules.pickSpot(
                systemId = "system_sol",
                planets = planets,
                anomalies = emptyList(),
                now = now,
                seed = seed,
            )
            assertNotNull(spot)
            assertNotEquals(0.0, spot.angleRad, "Угол аномалии не должен быть ровно 0.0 (зарезервировано под legacy-сиды)")
            assertEquals(spot.angleRad, OrbitalMotion.staticAnomalyAngleRad(0, "a", spot.angleRad))
        }
    }
}
