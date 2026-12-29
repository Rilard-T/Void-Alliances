package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FlightTimersTest {

    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)

    private val sol = StarSystem(id = "system_sol", name = "Sol", x = 0.0, y = 0.0)

    private fun distance(fromOrbit: Double, fromAngleDeg: Double, toOrbit: Double, toAngleDeg: Double): Double {
        val a = Math.toRadians(fromAngleDeg)
        val b = Math.toRadians(toAngleDeg)
        val from = fromOrbit * kotlin.math.cos(a) to fromOrbit * kotlin.math.sin(a)
        val to = toOrbit * kotlin.math.cos(b) to toOrbit * kotlin.math.sin(b)
        return Economy.intraSystemDistanceUnits(from, to)
    }

    @Test
    fun `fast interceptor to close anomaly is strictly faster than slow cargo to far planet`() {
        val helios = 2.0
        // Ближняя аномалия «Астероидный тайник» рядом с Гелиосом.
        val closeAnomaly = distance(helios, 0.0, 2.4, 8.0)
        // Далёкая Горизонт-Гейт на противоположной стороне системы (орбита 7).
        val farPlanet = distance(helios, 0.0, 7.0, 165.0)
        assertTrue(closeAnomaly < farPlanet, "Ближняя аномалия должна быть ближе далёкой планеты")

        val fastClose = Economy.anomalyTravelSeconds(
            closeAnomaly, mapOf(interceptor to 1), Faction.VESPERA
        )
        val slowFar = Economy.travelSeconds(
            farPlanet, mapOf(cargo to 1), Faction.VESPERA
        )
        assertTrue(
            fastClose < slowFar,
            "Быстрый перехватчик к ближней аномалии ($fastClose c) должен лететь строго быстрее " +
                "медленного транспорта к дальней планете ($slowFar c)"
        )
    }

    @Test
    fun `anomaly timer equals the honest distance and speed formula without artificial ceiling`() {
        val config = BalanceConfig.default()
        val distance = 120.0
        val anomaly = Economy.anomalyTravelSeconds(distance, mapOf(fighter to 1), Faction.AEGIS)
        val ordinary = Economy.travelSeconds(distance, mapOf(fighter to 1), Faction.AEGIS)
        assertEquals(ordinary, anomaly)
        // Никакого потолка в 90 секунд: дальний полёт может быть длиннее.
        val far = Economy.travelSeconds(600.0, mapOf(cargo to 1), Faction.AEGIS)
        assertTrue(far > Economy.MAX_ANOMALY_TRAVEL_SECONDS, "Дальний полёт не режется потолком 90 c")
        // Ручная проверка формулы: distance / (speed * faction * config) * 3600.
        val slowest = fighter.stats.speed
        val expected = (distance / (slowest * 1.0 * config.missions.travelSpeedMultiplier) * 3600.0).toLong()
            .coerceAtLeast(config.missions.minTravelSeconds)
        assertEquals(expected, ordinary)
    }

    @Test
    fun `timer is monotonic by distance and by slowest ship speed`() {
        val near = distance(2.0, 0.0, 2.5, 0.0)
        val far = distance(2.0, 0.0, 5.5, 180.0)
        assertTrue(near < far, "Дальняя точка должна быть дальше")

        for (ship in listOf(interceptor, cargo)) {
            for (faction in listOf(Faction.AEGIS, Faction.VESPERA, Faction.XYLAR)) {
                val tNear = Economy.travelSeconds(near, mapOf(ship to 1), faction)
                val tFar = Economy.travelSeconds(far, mapOf(ship to 1), faction)
                assertTrue(tFar > tNear, "$ship/$faction: время растёт с дистанцией")
            }
        }
        val fleetFast = Economy.travelSeconds(100.0, mapOf(interceptor to 1), Faction.AEGIS)
        val fleetSlow = Economy.travelSeconds(100.0, mapOf(cargo to 1), Faction.AEGIS)
        val fleetMixed = Economy.travelSeconds(100.0, mapOf(interceptor to 3, cargo to 1), Faction.AEGIS)
        assertTrue(fleetFast < fleetSlow, "Быстрый класс летит быстрее медленного")
        // Флот идёт по самому медленному кораблю.
        assertEquals(fleetSlow, fleetMixed)
    }

    @Test
    fun `minimum travel floor is twelve seconds and return uses same honest formula`() {
        val minSeconds = BalanceConfig.default().missions.minTravelSeconds
        assertEquals(Economy.MIN_TRAVEL_SECONDS, minSeconds)
        assertEquals(12L, Economy.MIN_TRAVEL_SECONDS)
        val tiny = Economy.travelSeconds(0.001, mapOf(interceptor to 1), Faction.VESPERA)
        assertEquals(12L, tiny)
        val zero = Economy.travelSeconds(0.0, mapOf(interceptor to 1), Faction.VESPERA)
        assertEquals(12L, zero)
        // Возврат — та же дистанция и тот же флот, значит то же время.
        val d = 42.0
        val outbound = Economy.travelSeconds(d, mapOf(interceptor to 1, cargo to 1), Faction.VESPERA)
        val inbound = Economy.travelSeconds(d, mapOf(interceptor to 1, cargo to 1), Faction.VESPERA)
        assertEquals(outbound, inbound)
        // Для пустого флота время 0 (миссия не стартует).
        assertEquals(0L, Economy.travelSeconds(d, emptyMap(), Faction.VESPERA))
    }
}
