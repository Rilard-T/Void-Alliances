package com.voidalliances.core.economy

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptureDamageTest {

    private val now = 1_700_000_000_000L

    private fun planet(
        resources: Resources = Resources(metal = 50_000.0, gas = 20_000.0, crystals = 2_000.0, serverTimestamp = now)
    ) = Planet(
        id = "planet_captured",
        systemId = "system_vega",
        ownerId = "player_local",
        name = "Captured Outpost",
        biome = Biome.VOLCANIC,
        orbit = 4,
        resources = resources,
        slots = listOf(
            BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 5),
            BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 4),
            BuildingSlot(slotId = 2, type = BuildingType.STORAGE, level = 3),
            BuildingSlot(slotId = 3)
        )
    )

    @Test
    fun `capture keeps HQ and buildings but damages them`() {
        val before = planet()
        val captured = CaptureDamage.markDamaged(before)
        // HQ и уровни построек не обнуляются.
        assertEquals(5, captured.hqLevel)
        assertEquals(4, captured.slot(1)!!.level)
        assertEquals(3, captured.slot(2)!!.level)
        assertEquals(BuildingType.METAL_MINE, captured.slot(1)!!.type)
        // Не-штабные здания повреждены, штаб — нет.
        assertTrue(captured.slot(1)!!.damaged)
        assertTrue(captured.slot(2)!!.damaged)
        assertFalse(captured.slot(0)!!.damaged)
        assertFalse(captured.slot(3)!!.damaged)
    }

    @Test
    fun `damaged buildings work at half strength`() {
        val before = planet()
        val captured = CaptureDamage.markDamaged(before)
        assertEquals(2, captured.slot(1)!!.effectiveLevel)
        val productionBefore = Economy.productionPerSecond(before, Faction.VESPERA).metal
        val productionAfter = Economy.productionPerSecond(captured, Faction.VESPERA).metal
        assertTrue(productionAfter < productionBefore, "Повреждённая шахта добывает меньше")
        assertTrue(productionAfter > 0.0, "Повреждённая шахта всё же работает")
    }

    @Test
    fun `repair costs half of the building level and clears the damage`() {
        val captured = CaptureDamage.markDamaged(planet())
        val slot = captured.slot(1)!!
        val cost = assertNotNull(CaptureDamage.repairCostOf(slot))
        val full = Economy.upgradeCost(BuildingType.METAL_MINE, 3)
        assertEquals(full.metal * 0.5, cost.metal, 1e-6)

        val repaired = CaptureDamage.repaired(captured, slotId = 1)
        assertFalse(repaired.slot(1)!!.damaged)
        assertEquals(4, repaired.slot(1)!!.level)
        assertEquals(4, repaired.slot(1)!!.effectiveLevel)
        // Чинить целое здание нечего.
        assertNull(CaptureDamage.repairCostOf(repaired.slot(1)!!))
    }

    @Test
    fun `mass repair sums the damaged buildings and clears them`() {
        val captured = CaptureDamage.markDamaged(planet())
        val cost = CaptureDamage.repairAllCost(captured)
        val mine = assertNotNull(CaptureDamage.repairCostOf(captured.slot(1)!!))
        val storage = assertNotNull(CaptureDamage.repairCostOf(captured.slot(2)!!))
        assertEquals(mine.metal + storage.metal, cost.metal, 1e-6)
        assertEquals(mine.gas + storage.gas, cost.gas, 1e-6)

        val repaired = CaptureDamage.repairedAll(captured)
        assertTrue(repaired.slots.none { it.damaged }, "Массовый ремонт снимает все повреждения")
        assertEquals(5, repaired.hqLevel, "HQ сохраняется")
        assertEquals(4, repaired.slot(1)!!.level, "Уровни зданий сохраняются")
        // Чинить целую колонию нечего: массовый ремонт ничего не стоит.
        assertEquals(0.0, CaptureDamage.repairAllCost(repaired).totalUnits, 1e-6)
    }

    @Test
    fun `planet without HQ is not damaged`() {
        val neutral = Planet(
            id = "planet_neutral",
            systemId = "system_kepler",
            ownerId = null,
            name = "Neutral",
            biome = Biome.ICE,
            orbit = 2,
            resources = Resources(serverTimestamp = now),
            slots = listOf(BuildingSlot(slotId = 0, type = null, level = 0))
        )
        val captured = CaptureDamage.markDamaged(neutral)
        assertEquals(0, captured.hqLevel)
        assertTrue(captured.slots.none { it.damaged })
    }
}
