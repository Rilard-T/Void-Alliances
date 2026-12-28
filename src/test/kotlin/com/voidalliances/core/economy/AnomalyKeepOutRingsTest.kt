package com.voidalliances.core.economy

import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AnomalyKeepOutRingsTest {

    private val now = 1_700_000_000_000L
    private val json = Json { ignoreUnknownKeys = true }

    private fun planet(id: String, systemId: String, orbit: Int, biome: Biome = Biome.TERRAN): Planet =
        Planet(id = id, systemId = systemId, ownerId = null, name = id, biome = biome, orbit = orbit)

    private fun anomaly(
        id: String,
        systemId: String,
        orbit: Int = 2,
        angleRad: Double = 1.0,
        orbitRadius: Double = 0.0,
    ): SpaceAnomaly = SpaceAnomaly(
        id = id,
        systemId = systemId,
        type = AnomalyType.DERELICT_CRUISER,
        expiresAt = now + 3_600_000L,
        orbit = orbit,
        angleRad = angleRad,
        orbitRadius = orbitRadius,
    )

    @Test
    fun `typical 4-planet system spawns series strictly outside star corona and all planet keep-out rings`() {
        val sysId = "sys_typical"
        val planets = listOf(
            planet("p1", sysId, orbit = 1, biome = Biome.TERRAN),
            planet("p2", sysId, orbit = 3, biome = Biome.GAS_GIANT),
            planet("p3", sysId, orbit = 5, biome = Biome.DESERT),
            planet("p4", sysId, orbit = 7, biome = Biome.ICE),
        )
        val layout = AnomalyKeepOutRings.buildLayout(planets)
        assertTrue(layout.interOrbitalBands.isNotEmpty(), "Разрежённая система должна иметь межорбитальные коридоры")

        val spawned = mutableListOf<SpaceAnomaly>()
        repeat(6) { idx ->
            val spot = EventSpawnRules.pickSpot(
                systemId = sysId,
                planets = planets,
                anomalies = spawned,
                now = now,
                seed = 10_000L + idx * 97L,
            )
            assertNotNull(spot)
            val r = spot.orbitRadius
            assertTrue(r > AnomalyKeepOutRings.STAR_KEEP_OUT_RADIUS, "Радиус $r попал в корону звезды")
            assertTrue(r <= layout.maxAllowedRadius, "Радиус $r вышел за внешний предел ${layout.maxAllowedRadius}")
            for (p in planets) {
                val pr = OrbitalMotion.radius(p.orbit).toDouble()
                val margin = AnomalyKeepOutRings.planetSafeMargin(p)
                assertTrue(
                    r < pr - margin || r > pr + margin,
                    "Радиус $r попал в запретное кольцо планеты ${p.id} [${pr - margin}, ${pr + margin}]",
                )
            }
            val created = anomaly(
                id = "anm_$idx",
                systemId = sysId,
                orbit = spot.orbit,
                angleRad = spot.angleRad,
                orbitRadius = spot.orbitRadius,
            )
            val (wx, _, wz) = OrbitalMotion.staticAnomalyPosition(idx, created)
            assertEquals(r, hypot(wx.toDouble(), wz.toDouble()), 1e-3)
            spawned += created
        }
    }

    @Test
    fun `dense system without wide inter-orbital corridors falls back deterministically to outer belt`() {
        val sysId = "sys_dense"
        val planets = (1..5).map { orbit ->
            planet("dense_$orbit", sysId, orbit = orbit, biome = if (orbit == 4) Biome.GAS_GIANT else Biome.VOLCANIC)
        }
        val layout = AnomalyKeepOutRings.buildLayout(planets)
        assertTrue(layout.interOrbitalBands.isEmpty(), "Плотная система 1..5 не должна иметь межорбитальных коридоров")

        val maxPlanetR = OrbitalMotion.radius(5).toDouble()
        val spawned = mutableListOf<SpaceAnomaly>()
        repeat(5) { idx ->
            val spot = EventSpawnRules.pickSpot(
                systemId = sysId,
                planets = planets,
                anomalies = spawned,
                now = now,
                seed = 42_000L + idx * 131L,
            )
            assertNotNull(spot)
            assertTrue(
                spot.orbitRadius > maxPlanetR + AnomalyKeepOutRings.OUTER_MARGIN,
                "Спавн ${spot.orbitRadius} должен быть строго во внешнем поясе (> ${maxPlanetR + AnomalyKeepOutRings.OUTER_MARGIN})",
            )
            assertTrue(
                spot.orbitRadius <= layout.maxAllowedRadius && spot.orbitRadius <= AnomalyKeepOutRings.MAX_SYSTEM_RADIUS,
                "Спавн ${spot.orbitRadius} вышел за границы обзора системы (${AnomalyKeepOutRings.MAX_SYSTEM_RADIUS})",
            )
            spawned += anomaly("dense_a_$idx", sysId, spot.orbit, spot.angleRad, spot.orbitRadius)
        }
    }

    @Test
    fun `angular separation stays at least 45 degrees and targets 55-60 degrees`() {
        val sysId = "sys_angles"
        val planets = listOf(
            planet("p1", sysId, orbit = 1),
            planet("p2", sysId, orbit = 3),
            planet("p3", sysId, orbit = 5),
        )
        val spawned = mutableListOf<SpaceAnomaly>()
        // Вплоть до 6 активных аномалий (выше игрового лимита MAX_ACTIVE_PER_SYSTEM = 5)
        // угловой разнос уверенно держит целевой порог 55–60° (и строго >= 45°).
        repeat(6) { idx ->
            val spot = EventSpawnRules.pickSpot(
                systemId = sysId,
                planets = planets,
                anomalies = spawned,
                now = now,
                seed = 77_777L + idx * 17L,
            )
            assertNotNull(spot)
            for (existing in spawned) {
                val sepDeg = Math.toDegrees(AnomalyKeepOutRings.angularDistanceRad(spot.angleRad, existing.angleRad))
                assertTrue(
                    sepDeg >= 55.0 - 1e-6,
                    "При <= 6 активных аномалиях угловой разнос ($sepDeg°) должен достигать целевого порога 55-60°",
                )
            }
            spawned += anomaly("ang_$idx", sysId, spot.orbit, spot.angleRad, spot.orbitRadius)
        }

        // Если в системе вручную посажены 5 аномалий с окном 96°, 6-я использует fallback >= 45°.
        val customExisting = listOf(2.0, 64.0, 126.0, 188.0, 266.0).mapIndexed { i, deg ->
            anomaly("c_$i", sysId, orbit = 2, angleRad = Math.toRadians(deg), orbitRadius = 2.15)
        }
        val fallbackSpot = EventSpawnRules.pickSpot(sysId, planets, customExisting, now, seed = 88_888L)
        assertNotNull(fallbackSpot)
        for (existing in customExisting) {
            val sepDeg = Math.toDegrees(AnomalyKeepOutRings.angularDistanceRad(fallbackSpot.angleRad, existing.angleRad))
            assertTrue(sepDeg >= 45.0 - 1e-6, "Fallback угловой разнос ($sepDeg°) опустился ниже 45°")
        }

        // При сильном перенасыщении (8+ аномалий) выбирается максимально удалённый угол в безопасной полосе.
        val saturated = (0 until 8).map { i ->
            anomaly("sat_$i", sysId, orbit = 2, angleRad = Math.toRadians(i * 45.0 + 1.0), orbitRadius = 2.15)
        }
        val satSpot = EventSpawnRules.pickSpot(sysId, planets, saturated, now, seed = 99_999L)
        assertNotNull(satSpot)
        val minSatDeg = saturated.minOf { Math.toDegrees(AnomalyKeepOutRings.angularDistanceRad(satSpot.angleRad, it.angleRad)) }
        assertTrue(minSatDeg >= 20.0, "В перенасыщённой системе ожидается угол близкий к середине дуги (~22.5°), получено $minSatDeg°")
    }

    @Test
    fun `spot selection is bit-for-bit deterministic for identical seed and state`() {
        val sysId = "sys_det"
        val planets = listOf(
            planet("p1", sysId, orbit = 1),
            planet("p2", sysId, orbit = 2),
            planet("p3", sysId, orbit = 4),
            planet("p4", sysId, orbit = 6),
        )
        val existing = listOf(
            anomaly("e1", sysId, orbit = 3, angleRad = 1.2, orbitRadius = 3.65),
        )
        val runA = EventSpawnRules.pickSpot(sysId, planets, existing, now, seed = 20260416L)
        val runB = EventSpawnRules.pickSpot(sysId, planets, existing, now, seed = 20260416L)
        assertEquals(runA, runB)
    }

    @Test
    fun `legacy save migration pushes invalid anomalies to safe zones and is strictly idempotent`() {
        val sysId = "sys_legacy"
        val planets = listOf(
            planet("p1", sysId, orbit = 1), // r = 1.40 -> [0.92, 1.88]
            planet("p2", sysId, orbit = 3), // r = 2.90 -> [2.42, 3.38]
            planet("p3", sysId, orbit = 5), // r = 4.40 -> [3.92, 4.88]
        )
        val layout = AnomalyKeepOutRings.buildLayout(planets)

        // Старый JSON без поля orbitRadius должен десериализоваться без ошибок.
        val legacyJson = """
            {"id":"legacy_json","systemId":"$sysId","type":"ASTEROID_CACHE","expiresAt":${now + 10000},"orbit":3,"angleRad":1.1}
        """.trimIndent()
        val decoded = json.decodeFromString<SpaceAnomaly>(legacyJson)
        assertEquals(0.0, decoded.orbitRadius)

        val validAlready = anomaly("valid_keep", sysId, orbit = 2, angleRad = 2.4, orbitRadius = 2.15)
        val insideStar = anomaly("in_star", sysId, orbit = 1, angleRad = 0.7, orbitRadius = 0.65)
        val onPlanetOrbit = decoded // orbit=3 -> r=2.90 (прямо на орбите p2)

        val firstPass = AnomalyKeepOutRings.sanitizeAnomalies(planets, listOf(validAlready, insideStar, onPlanetOrbit))

        // Валидная аномалия не сдвинута вообще.
        assertEquals(validAlready, firstPass[0])

        // Обе проблемные аномалии вытолкнуты в безопасные зоны.
        for (a in firstPass) {
            assertTrue(
                AnomalyKeepOutRings.isRadiusSafe(a.orbitRadius, layout),
                "После санитизации аномалия ${a.id} (r=${a.orbitRadius}) должна быть в безопасной полосе",
            )
        }

        // Повторная санитизация строго идемпотентна.
        val secondPass = AnomalyKeepOutRings.sanitizeAnomalies(planets, firstPass)
        assertEquals(firstPass, secondPass)
    }

    @Test
    fun `server bootstrap sanitizes seeded anomalies across all systems`() {
        val server = LocalAuthoritativeServer(clock = { now })
        val state = server.state.value
        val planetsBySystem = state.planets.groupBy { it.systemId }
        assertTrue(state.anomalies.isNotEmpty())
        for (anm in state.anomalies) {
            val layout = AnomalyKeepOutRings.buildLayout(planetsBySystem[anm.systemId].orEmpty())
            assertTrue(
                AnomalyKeepOutRings.isRadiusSafe(anm.orbitRadius, layout),
                "Стартовая аномалия ${anm.id} в ${anm.systemId} (r=${anm.orbitRadius}) должна быть вне запретных колец",
            )
        }
    }
}
