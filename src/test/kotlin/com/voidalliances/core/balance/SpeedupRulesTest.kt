package com.voidalliances.core.balance

import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpeedupRulesTest {

    private var now: Long = 1_700_000_000_000L

    @Test
    fun `standard speedup thresholds and cap match specification`() {
        val rules = BalanceConfig.SpeedupRules()
        // <= 60 сек -> 0 VC
        assertEquals(0L, rules.costForSeconds(0L))
        assertEquals(0L, rules.costForSeconds(30L))
        assertEquals(0L, rules.costForSeconds(60L))
        assertEquals(0L, rules.costForMs(60_000L))
        // [V11-06] Цена идёт от целых секунд, как таймер в HUD: 60.001..60.999 с
        // показываются как «01:00» и тоже бесплатны.
        assertEquals(0L, rules.costForMs(60_001L))
        assertEquals(0L, rules.costForMs(60_999L))
        // 61..300 сек -> 1 VC
        assertEquals(1L, rules.costForSeconds(61L))
        assertEquals(1L, rules.costForMs(61_000L))
        assertEquals(1L, rules.costForSeconds(180L))
        assertEquals(1L, rules.costForSeconds(300L))
        // 301..900 сек -> 2 VC
        assertEquals(2L, rules.costForSeconds(301L))
        assertEquals(2L, rules.costForSeconds(600L))
        assertEquals(2L, rules.costForSeconds(900L))
        // свыше 15 мин: ceil(remainingSec / 900.0)
        assertEquals(5L, rules.costForSeconds(3_600L))
        assertEquals(9L, rules.costForSeconds(7_200L))
        // потолок 25 VC
        assertEquals(25L, rules.costForSeconds(36_000L))

        // [V65g] 0 VC только для строек длиннее 2 минут.
        assertEquals(1L, rules.costForMs(50_000L, totalDurationMs = 67_000L), "67с-стройка не бесплатна")
        assertEquals(0L, rules.costForMs(50_000L, totalDurationMs = 180_000L), "180с-стройка бесплатна <= 60с")
        assertEquals(0L, rules.costForMs(50_000L, totalDurationMs = 120_000L + 1L))
        assertEquals(1L, rules.costForMs(50_000L, totalDurationMs = 120_000L), "ровно 2 мин — не бесплатно")
    }

    @Test
    fun `flagship repair applies 1_5x multiplier and 35 VC cap while mission enforces min 2 VC`() {
        val rules = BalanceConfig.SpeedupRules()
        // Капитальный ремонт флагмана: <= 60 с бесплатно, дальше *1.5 вверх, потолок 35 VC.
        assertEquals(0L, rules.costForSeconds(60L, SpeedupKind.FLAGSHIP_REPAIR))
        assertEquals(2L, rules.costForSeconds(180L, SpeedupKind.FLAGSHIP_REPAIR))
        assertEquals(3L, rules.costForSeconds(720L, SpeedupKind.FLAGSHIP_REPAIR))
        assertEquals(8L, rules.costForSeconds(3_600L, SpeedupKind.FLAGSHIP_REPAIR))
        assertEquals(35L, rules.costForSeconds(36_000L, SpeedupKind.FLAGSHIP_REPAIR))

        // ФОРСАЖ миссии: <= 60 с бесплатно, при > 60 с минимум 2 VC, потолок 25 VC.
        assertEquals(0L, rules.costForSeconds(60L, SpeedupKind.MISSION))
        assertEquals(2L, rules.costForSeconds(61L, SpeedupKind.MISSION))
        assertEquals(2L, rules.costForSeconds(180L, SpeedupKind.MISSION))
        assertEquals(5L, rules.costForSeconds(3_600L, SpeedupKind.MISSION))
        assertEquals(25L, rules.costForSeconds(36_000L, SpeedupKind.MISSION))
    }

    @Test
    fun `legacy balance JSON without speedup section deserializes cleanly`() {
        val parsed = BalanceConfig.parseOrNull("""{"resourceCaps":{"metal":500000.0}}""")
        assertNotNull(parsed)
        assertEquals(60L, parsed.speedup.freeThresholdSeconds)
        assertEquals(25L, parsed.speedup.maxStandardCost)
        assertEquals(35L, parsed.speedup.maxFlagshipRepairCost)
    }

    @Test
    fun `early collectMission spends VC, rejects insufficient VC, and stays free after expiry`() = runTest {
        val base = GameStateSeed.newGame(now)
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val arrivedMission = FleetMission(
            missionId = "m_early_paid",
            ownerId = base.player.id,
            originPlanetId = "planet_helios",
            targetPlanetId = "planet_kepler",
            missionType = MissionType.SPY,
            ships = mapOf(interceptor to 1),
            departureTime = now - 60_000L,
            arrivalTime = now - 10_000L,
            status = MissionStatus.ARRIVED,
            orbitStartedAt = now - 10_000L,
            orbitEndsAt = now + 180_000L // 3 мин -> 2 VC для MISSION
        )

        // 1. Успешный платный ФОРСАЖ: списывает 2 VC и переводит флот в RETURNING.
        val paidServer = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(
                player = base.player.copy(voidCores = 10L),
                fleets = listOf(arrivedMission)
            )
        )
        val afterPaid = paidServer.collectMission(arrivedMission.missionId)
        assertEquals(8L, afterPaid.player.voidCores)
        assertEquals(MissionStatus.RETURNING, afterPaid.mission(arrivedMission.missionId)?.status)

        // 2. При нехватке VC досрочный ФОРСАЖ отклоняется с понятным сообщением.
        val poorServer = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(
                player = base.player.copy(voidCores = 1L),
                fleets = listOf(arrivedMission)
            )
        )
        val err = assertFailsWith<GameException> {
            poorServer.collectMission(arrivedMission.missionId)
        }
        assertEquals(GameErrorCode.INSUFFICIENT_CORES, err.code)
        assertTrue(err.message?.contains("Недостаточно VC: требуется 2") == true)

        // 3. После истечения таймера сбор остаётся строго бесплатным даже при 0 VC.
        val zeroVcServer = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(
                player = base.player.copy(voidCores = 0L),
                fleets = listOf(arrivedMission)
            )
        )
        now = arrivedMission.orbitEndsAt + 1_000L
        val afterExpiry = zeroVcServer.collectMission(arrivedMission.missionId)
        assertEquals(0L, afterExpiry.player.voidCores)
        assertEquals(MissionStatus.RETURNING, afterExpiry.mission(arrivedMission.missionId)?.status)
    }

    @Test
    fun `server speedUpResearch, speedUpOrbitalDefenseBuild and integrity repair follow rules`() = runTest {
        val base = GameStateSeed.newGame(now)
        val helios = base.planet("planet_helios")!!
        val damagedSlots = helios.slots.map { slot ->
            if (slot.slotId == 0) slot.copy(integrity = 72, damaged = false) else slot
        }
        val emptySlotId = damagedSlots.firstOrNull { it.type == null && !it.isOrbitalSlot }?.slotId
        val hasTechLab = damagedSlots.any { it.type == BuildingType.TECH_LAB }
        val hasOrbital = damagedSlots.any { it.type == BuildingType.ORBITAL_DEFENSE }
        val boostedSlots = damagedSlots.map { slot ->
            when {
                slot.type == BuildingType.TECH_LAB -> slot.copy(level = 3)
                !hasTechLab && slot.slotId == emptySlotId -> slot.copy(type = BuildingType.TECH_LAB, level = 3)
                slot.type == BuildingType.ORBITAL_DEFENSE || (!hasOrbital && slot.isOrbitalSlot) ->
                    slot.copy(type = BuildingType.ORBITAL_DEFENSE, level = 1)
                else -> slot
            }
        }
        val boostedHelios = helios.copy(
            resources = Resources(metal = 100_000.0, gas = 100_000.0, crystals = 50_000.0, serverTimestamp = now),
            slots = boostedSlots
        )
        val server = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(
                player = base.player.copy(voidCores = 20L),
                planets = base.planets.map { if (it.id == "planet_helios") boostedHelios else it },
                techTree = base.techTree.copy(completed = setOf("MTL_REFINING"))
            )
        )

        // Ускорение исследования: RAPID_CONSTRUCTION длится 90с -> 1 VC.
        val startedTech = server.startResearch("RAPID_CONSTRUCTION", "planet_helios")
        assertNotNull(startedTech.techTree.research)
        val spedTech = server.speedUpResearch()
        assertNull(spedTech.techTree.research)
        assertTrue("RAPID_CONSTRUCTION" in spedTech.techTree.completed)
        assertEquals(19L, spedTech.player.voidCores)

        // Ускорение очереди ПВО списывает VC.
        val defQueued = server.buildOrbitalDefense("planet_helios", count = 5)
            .planet("planet_helios")!!.orbitalDefenseBuildQueue.single()
        val expectedDefCost = BalanceConfig.SpeedupRules().costForMs(defQueued.completesAt - now)
        assertTrue(expectedDefCost > 0L)
        val spedDef = server.speedUpOrbitalDefenseBuild("planet_helios", defQueued.orderId)
        assertEquals(19L - expectedDefCost, spedDef.player.voidCores)

        // Точечный ремонт здания с мягким уроном (integrity = 72, damaged = false).
        val repaired = server.repairBuilding("planet_helios", slotId = 0)
        assertEquals(100, repaired.planet("planet_helios")!!.slot(0)!!.integrity)
        assertEquals(BuildingSlot(0, BuildingType.HQ, level = helios.slot(0)!!.level).level, repaired.planet("planet_helios")!!.slot(0)!!.level)
    }
}
