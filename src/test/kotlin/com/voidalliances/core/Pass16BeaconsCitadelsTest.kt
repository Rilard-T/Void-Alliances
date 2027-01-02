package com.voidalliances.core

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.raid.PirateCitadelOps
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Проход 16: варп-маяки звёздных систем (сетевое ускорение межсистемных
 * перелётов) и временные пиратские цитадели в межзвёздном пространстве.
 */
class Pass16BeaconsCitadelsTest {

    private val now: Long = 1_700_000_000_000L
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)

    private fun planet(
        id: String,
        systemId: String,
        owner: String = "p1",
        hq: Int = 4,
        scanner: Int = 0,
        storage: Int = 0,
        fleet: Map<ShipType, Int> = emptyMap(),
        resources: Resources = Resources(metal = 60_000.0, gas = 40_000.0, crystals = 9_000.0),
        orbit: Int = 1,
    ) = Planet(
        id = id,
        systemId = systemId,
        ownerId = owner,
        name = id,
        biome = Biome.TERRAN,
        orbit = orbit,
        resources = resources,
        slots = buildList {
            if (hq > 0) add(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = hq))
            if (scanner > 0) add(BuildingSlot(slotId = 1, type = BuildingType.SCANNER, level = scanner))
            if (storage > 0) add(BuildingSlot(slotId = 2, type = BuildingType.STORAGE, level = storage))
        },
        stationedFleet = fleet,
    )

    private fun state(
        planets: List<Planet> = listOf(
            planet("pl_home", "sys_1", fleet = mapOf(carrier to 1, interceptor to 4)),
            planet("pl_far", "sys_2", hq = 2),
        ),
        beacons: Map<String, WarpBeaconState> = emptyMap(),
    ) = GameState(
        player = PlayerProfile(id = "p1", nickname = "Pilot", faction = Faction.AEGIS, createdAt = now),
        planets = planets,
        systems = listOf(
            StarSystem("sys_1", "Home", 0.0, 0.0),
            StarSystem("sys_2", "Far", 0.0, 900.0),
        ),
        serverTimestamp = now,
        worldSeed = 777L,
        warpBeacons = beacons,
    )

    // --- Варп-маяки -----------------------------------------------------------------------

    @Test
    fun `beacon build charges the colony storage and respects hq requirement`() {
        val rules = BalanceConfig.WarpBeaconRules()
        val lowHq = state(planets = listOf(planet("pl_home", "sys_1", hq = 2)))
        assertFailsWith<GameException> {
            WarpBeaconOps.build(lowHq, "pl_home", now, rules)
        }

        val buildable = state()
        val built = WarpBeaconOps.build(buildable, "pl_home", now, rules)
        val beacon = assertNotNull(built.warpBeacons["sys_1"])
        assertEquals("p1", beacon.ownerId)
        assertEquals(rules.maxIntegrity, beacon.integrity)
        assertTrue(beacon.active)
        val cost = WarpBeaconOps.buildCost(rules)
        assertEquals(
            buildable.planet("pl_home")!!.resources.metal - cost.metal,
            built.planet("pl_home")!!.resources.metal
        )
    }

    @Test
    fun `only one beacon per system is allowed`() {
        val rules = BalanceConfig.WarpBeaconRules()
        val built = WarpBeaconOps.build(state(), "pl_home", now, rules)
        val second = state(
            planets = built.planets + planet("pl_second", "sys_1", hq = 5),
            beacons = built.warpBeacons,
        )
        assertFailsWith<GameException> {
            WarpBeaconOps.build(second, "pl_second", now, rules)
        }
    }

    @Test
    fun `repair restores integrity and costs resources`() {
        val rules = BalanceConfig.WarpBeaconRules()
        val built = WarpBeaconOps.build(state(), "pl_home", now, rules)
        val damaged = built.copy(
            warpBeacons = built.warpBeacons + (
                "sys_1" to built.warpBeacons.getValue("sys_1").copy(integrity = 20)
                )
        )
        val repaired = WarpBeaconOps.repair(damaged, "pl_home", rules)
        assertEquals(20 + rules.repairIntegrity, repaired.warpBeacons.getValue("sys_1").integrity)
        assertTrue(
            repaired.planet("pl_home")!!.resources.metal < damaged.planet("pl_home")!!.resources.metal
        )
    }

    @Test
    fun `beacon damage drops integrity and disables the corridor`() {
        val rules = BalanceConfig.WarpBeaconRules()
        val built = state(
            beacons = mapOf("sys_1" to WarpBeaconState("sys_1", "p1", integrity = 100)),
            planets = listOf(planet("pl_home", "sys_1"))
        )
        val damaged = WarpBeaconOps.damage(built, "sys_1", rules)
        val beacon = damaged.warpBeacons.getValue("sys_1")
        assertEquals(100 - rules.raidDamage, beacon.integrity)
        assertTrue(beacon.integrity > rules.operationalIntegrityFloor)

        val broken = WarpBeaconOps.damage(damaged, "sys_1", rules)
        assertEquals(30, broken.warpBeacons.getValue("sys_1").integrity)
        assertTrue(!broken.warpBeacons.getValue("sys_1").isOperational(rules.operationalIntegrityFloor))
    }

    @Test
    fun `travel speedup needs operational beacons in both systems`() {
        val rules = BalanceConfig.WarpBeaconRules()
        val operational = WarpBeaconState("sys", "p1", integrity = 100)
        val damaged = WarpBeaconState("sys", "p1", integrity = 40)

        val none = state()
        assertEquals(1.0, WarpBeaconOps.travelTimeFactor(none, "sys_1", "sys_2", rules))

        val onlyOrigin = state(beacons = mapOf("sys_1" to operational.copy(systemId = "sys_1")))
        assertEquals(1.0, WarpBeaconOps.travelTimeFactor(onlyOrigin, "sys_1", "sys_2", rules))

        val damagedOrigin = state(
            beacons = mapOf(
                "sys_1" to damaged.copy(systemId = "sys_1"),
                "sys_2" to operational.copy(systemId = "sys_2"),
            )
        )
        assertEquals(1.0, WarpBeaconOps.travelTimeFactor(damagedOrigin, "sys_1", "sys_2", rules))

        val both = state(
            beacons = mapOf(
                "sys_1" to operational.copy(systemId = "sys_1"),
                "sys_2" to operational.copy(systemId = "sys_2"),
            )
        )
        assertEquals(rules.travelTimeFactor, WarpBeaconOps.travelTimeFactor(both, "sys_1", "sys_2", rules))
        // Внутри одной системы маяк не ускоряет перелёт.
        assertEquals(1.0, WarpBeaconOps.travelTimeFactor(both, "sys_1", "sys_1", rules))
    }

    @Test
    fun `server launch uses the beacon corridor only with two beacons`() = runTest {
        val operational = WarpBeaconState("sys", "p1", integrity = 100)
        val base = state()

        suspend fun duration(seedState: GameState): Long {
            val server = LocalAuthoritativeServer(seed = seedState, clock = { now })
            val before = server.getPlayerState()
            val after = server.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "pl_home",
                    targetPlanetId = "pl_far",
                    missionType = MissionType.DEPLOY,
                    ships = mapOf(interceptor to 2)
                )
            )
            val mission = after.fleets.lastOrNull { it.status == MissionStatus.IN_TRANSIT } ?: return -1L
            return mission.arrivalTime - mission.departureTime
        }

        val plain = duration(base)
        val withOne = duration(base.copy(warpBeacons = mapOf("sys_1" to operational.copy(systemId = "sys_1"))))
        val withBoth = duration(
            base.copy(
                warpBeacons = mapOf(
                    "sys_1" to operational.copy(systemId = "sys_1"),
                    "sys_2" to operational.copy(systemId = "sys_2"),
                )
            )
        )
        assertEquals(plain, withOne)
        assertTrue(withBoth < plain)
        // Ускорение 38% считается в целых секундах полёта, поэтому допуск ±1 с.
        assertTrue(withBoth in (plain * balanceFactor()).toLong() - 1_000L..(plain * balanceFactor()).toLong() + 1_000L)
    }

    private fun balanceFactor(): Double = BalanceConfig.WarpBeaconRules().travelTimeFactor

    // --- Пиратские цитадели ---------------------------------------------------------------

    @Test
    fun `citadel spawn is deterministic and stays inside the active limit`() {
        val rules = BalanceConfig.PirateCitadelRules()
        val base = state()
        val first = PirateCitadelOps.generate(base, now, rules)
        val second = PirateCitadelOps.generate(base, now, rules)
        assertEquals(first, second)
        assertTrue(first.isNotEmpty())
        assertTrue(first.size <= rules.maxActive)
        assertTrue(first.all { it.expiresAtMs > now })
        assertTrue(first.all { it.rewardCrystal > 0.0 })
        assertTrue(first.all { it.rewardVc in 1..rules.rewardVcCap })
        // Другой день — другой набор целей.
        assertTrue(first != PirateCitadelOps.generate(base, now + 7L * 3_600_000L, rules))
    }

    @Test
    fun `scanner reveals the nearest hidden citadel and honours the cooldown`() {
        val rules = BalanceConfig.PirateCitadelRules()
        val base = state().let { s ->
            s.copy(
                planets = listOf(planet("pl_home", "sys_1", scanner = 2)),
                pirateCitadels = PirateCitadelOps.generate(s, now, rules)
            )
        }
        assertFailsWith<GameException> {
            PirateCitadelOps.scan(base.copy(planets = listOf(planet("pl_home", "sys_1", scanner = 0))), "pl_home", now, rules)
        }

        val revealed = PirateCitadelOps.scan(base, "pl_home", now, rules)
        assertEquals(1, revealed.pirateCitadels.count { it.discoveredByPlayer })
        val target = revealed.pirateCitadels.first { it.discoveredByPlayer }
        val origin = revealed.system("sys_1")!!
        val nearest = revealed.pirateCitadels
            .sortedWith(compareBy({ PirateCitadelOps.distanceFrom(origin, it) }, { it.id }))
            .first()
        assertEquals(nearest.id, target.id)
        assertEquals(now + rules.scanCooldownMs, revealed.deepScanCooldowns["pl_home"])

        // Кулдаун: повторный скан сразу отклоняется.
        assertFailsWith<GameException> {
            PirateCitadelOps.scan(revealed, "pl_home", now + 1_000L, rules)
        }
    }

    @Test
    fun `citadel assault awards loot void Cores and flagship xp`() = runTest {
        val rules = BalanceConfig.PirateCitadelRules()
        val strongCarrier = ShipType(ShipClass.CARRIER, ShipTier.MK3)
        val strongFighter = ShipType(ShipClass.FIGHTER, ShipTier.MK3)
        var clock = now
        val base = state(
            planets = listOf(
                planet(
                    "pl_home",
                    "sys_1",
                    hq = 6,
                    // Большой склад: трофеи цитадели не должны упираться в лимит, и запас GAS на 40 MK3.
                    storage = 20,
                    fleet = mapOf(strongCarrier to 1, strongFighter to 40),
                    resources = Resources(metal = 60_000.0, gas = 100_000.0, crystals = 9_000.0)
                )
            )
        )
        val generated = PirateCitadelOps.generate(base, now, rules)
        val originSystem = base.system("sys_1")!!
        val target = generated.minBy { PirateCitadelOps.distanceFrom(originSystem, it) }
        val seedState = base.copy(
            pirateCitadels = generated.map {
                if (it.id == target.id) it.copy(discoveredByPlayer = true) else it
            }
        )
        val server = LocalAuthoritativeServer(seed = seedState, clock = { clock })
        val start = server.getPlayerState()
        val citadel = start.pirateCitadels.first { it.id == target.id }
        val voidCoresBefore = start.player.voidCores
        val metalBefore = start.planet("pl_home")!!.resources.metal

        val launched = server.attackPirateCitadel(
            originPlanetId = "pl_home",
            citadelId = citadel.id,
            ships = mapOf(strongCarrier to 1, strongFighter to 40)
        )
        assertTrue(launched.fleets.any { it.targetCitadelId == citadel.id })
        // Честный таймер от дистанции и скорости: цитадель в межзвёздье,
        // полёт туда + орбита + возврат домой (трофеи выгружаются при посадке).
        clock = now + 10L * 60_000L
        server.getPlayerState()
        clock = now + 20L * 60_000L
        server.getPlayerState()
        clock = now + 30L * 60_000L
        val mid = server.getPlayerState()
        val returning = mid.fleets.firstOrNull { it.targetCitadelId == citadel.id }
        if (returning != null) {
            clock = maxOf(clock, returning.arrivalTime + 1_000L)
        } else {
            clock = now + 45L * 60_000L
        }
        val resolved = server.getPlayerState()

        assertTrue(resolved.pirateCitadels.none { it.id == citadel.id })
        assertEquals(voidCoresBefore + citadel.rewardVc, resolved.player.voidCores)
        assertTrue(
            (resolved.planet("pl_home")?.resources?.metal ?: 0.0) >= metalBefore + citadel.rewardMetal
        )
        val condition = resolved.player.flagshipConditions.values.maxByOrNull { it.veteranXp }
        assertNotNull(condition)
        assertTrue(condition.veteranXp >= citadel.bonusFlagshipXp)
        assertTrue(resolved.battleReports.isNotEmpty())
    }
}
