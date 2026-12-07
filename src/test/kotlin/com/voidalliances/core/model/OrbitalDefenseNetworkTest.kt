package com.voidalliances.core.model

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class OrbitalDefenseNetworkTest {

    @Test
    fun `platform count grows with level and stops at the readability cap`() {
        assertEquals(0, OrbitalDefenseNetwork.platformCount(0))
        assertEquals(0, OrbitalDefenseNetwork.platformCount(-3))
        assertEquals(3, OrbitalDefenseNetwork.platformCount(1))
        assertEquals(4, OrbitalDefenseNetwork.platformCount(2))
        assertEquals(12, OrbitalDefenseNetwork.platformCount(10))
        assertEquals(OrbitalDefenseNetwork.MAX_PLATFORMS, OrbitalDefenseNetwork.platformCount(25))
    }

    @Test
    fun `platform layout is deterministic, evenly spaced and stays on the orbital contour`() {
        val first = OrbitalDefenseNetwork.platforms(level = 4, radius = 1.78f)
        val second = OrbitalDefenseNetwork.platforms(level = 4, radius = 1.78f)

        assertEquals(first, second, "Сеть должна считаться детерминированно")
        assertEquals(OrbitalDefenseNetwork.platformCount(4), first.size)
        assertTrue(first.map { it.angleRad }.toSet().size == first.size, "Углы платформ не совпадают")
        first.forEach { platform ->
            assertEquals(1.78, hypot(platform.x.toDouble(), platform.z.toDouble()), 1e-4)
            assertTrue(platform.y in -0.06f..0.06f, "Платформы не уходят далеко от контура")
        }
    }

    @Test
    fun `higher levels rotate and pack the network without resizing platforms`() {
        val low = OrbitalDefenseNetwork.platforms(level = 1)
        val high = OrbitalDefenseNetwork.platforms(level = 8)

        assertTrue(high.size > low.size, "Рост уровня добавляет платформы")
        assertNotEquals(low.first().angleRad, high.first().angleRad, "Построение меняется по уровню")
        // Без уровня сети платформ нет — на орбите остаётся только заглушка слота.
        assertTrue(OrbitalDefenseNetwork.platforms(level = 0).isEmpty())
    }
}
