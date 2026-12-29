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
    fun `free intercept under sixty seconds asks to finish for zero vc only for long builds`() {
        val planet = busyPlanet(remainingMs = 45_000L)
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 2,
            newType = BuildingType.GAS_EXTRACTOR,
            voidCores = 0L,
            now = now,
            config = BalanceConfig.default(),
            busyTotalDurationMs = 180_000L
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
    fun `short build under two minutes never gets free rush even with fifty seconds left`() {
        val planet = busyPlanet(remainingMs = 50_000L)
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 2,
            newType = BuildingType.GAS_EXTRACTOR,
            voidCores = 5L,
            now = now,
            config = BalanceConfig.default(),
            busyTotalDurationMs = 67_000L
        )
        assertNotNull(intercept)
        assertEquals(1L, intercept.speedupCost)
        assertTrue(intercept.canConfirm)
        assertTrue(intercept.prompt.contains("за 1 VC"))
        assertEquals("УСКОРИТЬ (1 VC) И ЗАПУСТИТЬ", intercept.confirmLabel)
        // Без явной длительности короткая шахта (53с на HQ2) тоже не бесплатна.
        val auto = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 2,
            newType = BuildingType.GAS_EXTRACTOR,
            voidCores = 5L,
            now = now,
            config = BalanceConfig.default()
        )
        assertNotNull(auto)
        assertEquals(1L, auto.speedupCost)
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

    @Test
    fun `confirm is blocked when non-hq upgrade exceeds current hq level while non-hq build is running`() {
        val heliosPrime = Planet(
            id = "planet_helios",
            systemId = "system_sol",
            ownerId = "player_local",
            name = "Helios Prime",
            biome = Biome.TERRAN,
            resources = Resources(metal = 20_000.0, gas = 20_000.0, crystals = 20_000.0),
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 2),
                BuildingSlot(
                    slotId = 2,
                    type = BuildingType.GAS_EXTRACTOR,
                    level = 1,
                    upgradeCompletesAt = now + 240_000L
                )
            )
        )
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = heliosPrime,
            newSlotId = 1,
            newType = BuildingType.METAL_MINE,
            voidCores = 100L,
            now = now,
            config = BalanceConfig.default()
        )
        assertNotNull(intercept)
        assertEquals(2, intercept.effectiveHqLevel)
        assertTrue(intercept.hasEnoughVc)
        assertTrue(intercept.hasEnoughResources)
        assertFalse(intercept.canStartNewBuild)
        assertFalse(intercept.canConfirm)
        assertTrue(intercept.blockReason.orEmpty().contains("Штаб ур. 3"))
    }

    @Test
    fun `confirm is allowed when active busy build is hq upgrading to required level`() {
        val heliosPrime = Planet(
            id = "planet_helios",
            systemId = "system_sol",
            ownerId = "player_local",
            name = "Helios Prime",
            biome = Biome.TERRAN,
            resources = Resources(metal = 20_000.0, gas = 20_000.0, crystals = 20_000.0),
            slots = listOf(
                BuildingSlot(
                    slotId = 0,
                    type = BuildingType.HQ,
                    level = 2,
                    upgradeCompletesAt = now + 240_000L
                ),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 2),
                BuildingSlot(slotId = 2, type = BuildingType.GAS_EXTRACTOR, level = 1)
            )
        )
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = heliosPrime,
            newSlotId = 1,
            newType = BuildingType.METAL_MINE,
            voidCores = 100L,
            now = now,
            config = BalanceConfig.default()
        )
        assertNotNull(intercept)
        assertEquals(3, intercept.effectiveHqLevel)
        assertTrue(intercept.canStartNewBuild)
        assertTrue(intercept.canConfirm)
        assertNull(intercept.blockReason)
    }

    @Test
    fun `confirm is blocked when target building is already at max level`() {
        val config = BalanceConfig.default()
        val maxBuildingLevel = config.levels.maxLevelFor(BuildingType.METAL_MINE)
        val planet = Planet(
            id = "planet_maxed",
            systemId = "system_sol",
            ownerId = "player_local",
            name = "Maxed Colony",
            biome = Biome.TERRAN,
            resources = Resources(metal = 5_000_000.0, gas = 5_000_000.0, crystals = 5_000_000.0),
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = maxBuildingLevel),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = maxBuildingLevel),
                BuildingSlot(
                    slotId = 2,
                    type = BuildingType.GAS_EXTRACTOR,
                    level = 1,
                    upgradeCompletesAt = now + 180_000L
                )
            )
        )
        val intercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 1,
            newType = BuildingType.METAL_MINE,
            voidCores = 500L,
            now = now,
            config = config
        )
        assertNotNull(intercept)
        assertFalse(intercept.canStartNewBuild)
        assertFalse(intercept.canConfirm)
        assertTrue(intercept.blockReason.orEmpty().contains("максимальный уровень"))
    }

    @Test
    fun `confirm is blocked for damaged slot or duplicate hq or mismatched slot type`() {
        val planet = Planet(
            id = "planet_rules",
            systemId = "system_sol",
            ownerId = "player_local",
            name = "Rules Colony",
            biome = Biome.TERRAN,
            resources = Resources(metal = 50_000.0, gas = 50_000.0, crystals = 50_000.0),
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 4),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 2, damaged = true, integrity = 45),
                BuildingSlot(
                    slotId = 2,
                    type = BuildingType.GAS_EXTRACTOR,
                    level = 1,
                    upgradeCompletesAt = now + 180_000L
                ),
                BuildingSlot(slotId = 3)
            )
        )
        val damagedIntercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 1,
            newType = BuildingType.METAL_MINE,
            voidCores = 50L,
            now = now
        )
        assertNotNull(damagedIntercept)
        assertFalse(damagedIntercept.canConfirm)
        assertTrue(damagedIntercept.blockReason.orEmpty().contains("ремонт"))

        val duplicateHqIntercept = BusyQueueInterceptRules.evaluate(
            planet = planet,
            newSlotId = 3,
            newType = BuildingType.HQ,
            voidCores = 50L,
            now = now
        )
        assertNotNull(duplicateHqIntercept)
        assertFalse(duplicateHqIntercept.canConfirm)
        assertTrue(duplicateHqIntercept.blockReason.orEmpty().contains("Штаб"))

        val repairedPlanet = planet.copy(
            slots = planet.slots.map { if (it.slotId == 1) it.copy(damaged = false, integrity = 100) else it }
        )
        val wrongTypeIntercept = BusyQueueInterceptRules.evaluate(
            planet = repairedPlanet,
            newSlotId = 1,
            newType = BuildingType.SCANNER,
            voidCores = 50L,
            now = now
        )
        assertNotNull(wrongTypeIntercept)
        assertFalse(wrongTypeIntercept.canConfirm)
        assertTrue(wrongTypeIntercept.blockReason.orEmpty().contains("занят"))
    }
}
