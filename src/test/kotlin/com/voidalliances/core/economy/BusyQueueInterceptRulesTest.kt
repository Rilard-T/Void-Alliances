package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BusyQueueInterceptRulesTest {

    private val now = 1_700_000_000_000L

    private fun busyPlanet(
        remainingMs: Long,
        resources: Resources = Resources(metal = 10_000.0, gas = 10_000.0, crystals = 10_000.0)
    ) = Planet(
        id = "planet_busy",
        systemId = "system_sol",
        ownerId = "player_local",
        name = "Busy Outpost",
        biome = Biome.TERRAN,
        resources = resources,
        slots = listOf(
            BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2),
            BuildingSlot(
                slotId = 1,
                type = BuildingType.METAL_MINE,
                level = 1,
                upgradeCompletesAt = now + remainingMs
            ),
            BuildingSlot(slotId = 2)
        )
    )

    @Test
    fun `free intercept under sixty seconds asks to finish for zero vc`() {
        val planet = busyPlanet(remainingMs = 45_000L)
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 2,
            newType = BuildingType.GAS_EXTRACTOR,
            voidCores = 0L,
            now = now,
            config = BalanceConfig.default()
        )
        assertNotNull(intercept)
        assertEquals(1, intercept.busySlotId)
        assertEquals(0L, intercept.speedupCost)
        assertTrue(intercept.canConfirm)
        assertNull(intercept.blockReason)
        assertTrue(intercept.prompt.contains("бесплатно (0 VC)"))
        assertEquals("ЗАВЕРШИТЬ (0 VC) И ЗАПУСТИТЬ", intercept.confirmLabel)
    }

    @Test
    fun `paid intercept over sixty seconds charges speedup rules vc`() {
        val planet = busyPlanet(remainingMs = 180_000L)
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 2,
            newType = BuildingType.GAS_EXTRACTOR,
            voidCores = 5L,
            now = now,
            config = BalanceConfig.default()
        )
        assertNotNull(intercept)
        assertEquals(1L, intercept.speedupCost)
        assertTrue(intercept.canConfirm)
        assertNull(intercept.blockReason)
        assertTrue(intercept.prompt.contains("за 1 VC"))
        assertEquals("УСКОРИТЬ (1 VC) И ЗАПУСТИТЬ", intercept.confirmLabel)
    }

    @Test
    fun `confirm is blocked when player lacks vc for speedup`() {
        val planet = busyPlanet(remainingMs = 3_600_000L)
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 2,
            newType = BuildingType.GAS_EXTRACTOR,
            voidCores = 4L,
            now = now,
            config = BalanceConfig.default()
        )
        assertNotNull(intercept)
        assertEquals(5L, intercept.speedupCost)
        assertFalse(intercept.hasEnoughVc)
        assertTrue(intercept.hasEnoughResources)
        assertFalse(intercept.canConfirm)
        assertTrue(intercept.blockReason.orEmpty().contains("VC"))
    }

    @Test
    fun `confirm is blocked when new build lacks resources even with enough vc`() {
        val planet = busyPlanet(
            remainingMs = 180_000L,
            resources = Resources(metal = 0.0, gas = 0.0, crystals = 0.0)
        )
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 2,
            newType = BuildingType.GAS_EXTRACTOR,
            voidCores = 50L,
            now = now,
            config = BalanceConfig.default()
        )
        assertNotNull(intercept)
        assertEquals(1L, intercept.speedupCost)
        assertTrue(intercept.hasEnoughVc)
        assertFalse(intercept.hasEnoughResources)
        assertFalse(intercept.canConfirm)
        assertTrue(intercept.blockReason.orEmpty().contains("ресурс"))
    }

    @Test
    fun `no intercept when queue is free or same slot is upgrading`() {
        val planet = busyPlanet(remainingMs = 180_000L)
        val freePlanet = planet.copy(
            slots = planet.slots.map { if (it.slotId == 1) it.copy(upgradeCompletesAt = null) else it }
        )
        assertNull(
            BusyQueueInterceptRules.evaluate(
                planet = freePlanet,
                newSlotId = 2,
                newType = BuildingType.GAS_EXTRACTOR,
                voidCores = 5L,
                now = now
            )
        )
        assertNull(
            BusyQueueInterceptRules.evaluate(
                planet = planet,
                newSlotId = 1,
                newType = BuildingType.METAL_MINE,
                voidCores = 5L,
                now = now
            )
        )
    }
}
