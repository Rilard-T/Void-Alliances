package com.voidalliances.core.economy

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EconomyResourcesTest {

    private var now: Long = 1_700_000_000_000L

    private fun server(storageFile: File? = null) =
        LocalAuthoritativeServer(storageFile = storageFile, clock = { now })

    @Test
    fun `resources accrue over time at production rate`() {
        val rate = Resources(metal = 2.0, gas = 1.0, crystals = 0.5)
        val start = Resources(metal = 10.0, gas = 5.0, crystals = 2.0)
        val after = start.accrued(rate, 4.0, 1_000.0)
        assertEquals(18.0, after.metal)
        assertEquals(9.0, after.gas)
        assertEquals(4.0, after.crystals)
    }

    @Test
    fun `resource accrual respects storage capacity`() {
        val rate = Resources(metal = 10.0)
        val start = Resources(metal = 95.0)
        val after = start.accrued(rate, 2.0, 100.0)
        assertEquals(100.0, after.metal)
    }

    @Test
    fun `storage capacity grows with storage level and HQ`() {
        val base = Economy.storageCapacityFor(0, 0)
        val upgraded = Economy.storageCapacityFor(3, 2)
        assertTrue(upgraded > base)
        assertEquals(
            (Economy.STORAGE_BASE_CAPACITY + Economy.STORAGE_CAPACITY_PER_LEVEL * 3) *
                (1.0 + Economy.HQ_PRODUCTION_BONUS_PER_LEVEL * 2),
            upgraded
        )
    }

    @Test
    fun `production per second is non-negative for developed planet`() = runTest {
        val game = server()
        val planet = game.getPlayerState().planet("planet_helios")!!
        val rate = Economy.productionPerSecond(planet, Faction.AEGIS)
        assertTrue(rate.metal >= 0.0)
        assertTrue(rate.totalUnits >= 0.0)
    }

    @Test
    fun `planet resources accrue after time advance`() = runTest {
        val game = server()
        val before = game.getPlayerState().planet("planet_helios")!!
        now += 60_000L
        val after = game.getPlayerState().planet("planet_helios")!!
        assertTrue(after.resources.metal >= before.resources.metal)
        assertEquals(now, after.resources.serverTimestamp)
    }

    @Test
    fun `upgrade completes by timer and raises level`() = runTest {
        val game = server()
        val started = game.startUpgrade("planet_helios", slotId = 7, buildingType = BuildingType.METAL_MINE)
        val upgrading = started.planet("planet_helios")!!.slot(7)!!
        assertNotNull(upgrading.upgradeCompletesAt)
        now = upgrading.upgradeCompletesAt!!
        val completed = game.getPlayerState().planet("planet_helios")!!.slot(7)!!
        assertEquals(upgrading.level + 1, completed.level)
        assertTrue(completed.upgradeCompletesAt == null)
    }
}
