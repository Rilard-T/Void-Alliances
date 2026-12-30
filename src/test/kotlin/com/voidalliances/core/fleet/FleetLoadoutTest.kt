package com.voidalliances.core.fleet

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FleetLoadoutTest {

    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val carrierMk2 = ShipType(ShipClass.CARRIER, ShipTier.MK2)
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)

    @Test
    fun `troop capacity sums carrier slots only while cargo carries resources`() {
        // По правилам GoFA десант перевозит только авианосец (CARRIER MK1 = 100 мест),
        // транспорт (CARGO) отвечает только за грузы (troopCapacity = 0, cargoCapacity = 1000).
        val ships = mapOf(carrier to 1, cargo to 1, fighter to 3)
        assertEquals(100.0, FleetLoadout.troopCapacity(ships))
        assertEquals(0.0, FleetLoadout.troopCapacity(mapOf(cargo to 2)))
        assertEquals(1000.0, FleetLoadout.cargoCapacity(mapOf(cargo to 1)))
        assertEquals(0.0, FleetLoadout.cargoCapacity(mapOf(cargo to 0, carrier to 0)))
    }

    @Test
    fun `QA-12 flagship has no resource hold while cargo keeps hauling resources`() {
        // Носитель — ангар эскорта и десантный отсек, но не ресурсный трюм.
        assertEquals(0.0, FleetLoadout.cargoCapacity(mapOf(carrier to 1)))
        assertEquals(0.0, FleetLoadout.cargoCapacity(mapOf(carrierMk2 to 2)))
        // Ресурсная логистика остаётся за транспортом.
        assertEquals(2000.0, FleetLoadout.cargoCapacity(mapOf(cargo to 2)))
        assertEquals(1000.0, FleetLoadout.cargoCapacity(mapOf(carrier to 1, cargo to 1)))
    }

    @Test
    fun `QA-12 battle trophies still return home on the carrier salvage hold`() {
        // Трофейный отсек есть даже у чисто флагманского флота — иначе победа
        // над планетой приносила бы пустой отчёт.
        assertEquals(300.0, FleetLoadout.lootCapacity(mapOf(carrier to 1)))
        // MK2: трофейный отсек 300 × 1.9 = 570.
        assertEquals(570.0, FleetLoadout.lootCapacity(mapOf(carrierMk2 to 1)))
        // Транспорт сохраняет свой трюм и в трофейной вместимости.
        assertEquals(1300.0, FleetLoadout.lootCapacity(mapOf(carrier to 1, cargo to 1)))
        assertEquals(0.0, FleetLoadout.lootCapacity(emptyMap()))
    }

    @Test
    fun `negative counts do not create capacity`() {
        assertEquals(0.0, FleetLoadout.troopCapacity(mapOf(carrier to -2)))
    }

    @Test
    fun `load weight uses mission weights`() {
        val troops = mapOf(
            TroopType.INFANTRY to 10, // 10
            TroopType.MECH to 2,      // 8
            TroopType.SIEGE_TANK to 1, // 10
        )
        assertEquals(28, FleetLoadout.loadWeight(troops))
    }

    @Test
    fun `suggested load fills capacity with heavy units first`() {
        val garrison = mapOf(
            TroopType.INFANTRY to 500,
            TroopType.MECH to 50,
            TroopType.SIEGE_TANK to 10,
        )
        val load = FleetLoadout.suggestedLoad(mapOf(carrier to 1), garrison)
        assertEquals(10, load[TroopType.SIEGE_TANK])
        assertEquals(0, load[TroopType.MECH] ?: 0)
        assertEquals(100, FleetLoadout.loadWeight(load))
    }

    @Test
    fun `suggested load never exceeds the garrison`() {
        val garrison = mapOf(TroopType.INFANTRY to 3)
        val load = FleetLoadout.suggestedLoad(mapOf(carrier to 1), garrison)
        assertEquals(mapOf(TroopType.INFANTRY to 3), load)
    }

    @Test
    fun `normalize drops overflow beyond capacity and keeps troops off cargo ships`() {
        val garrison = mapOf(TroopType.SIEGE_TANK to 20, TroopType.INFANTRY to 50)
        val requested = mapOf(TroopType.SIEGE_TANK to 20, TroopType.INFANTRY to 50)
        val normalizedCarrier = FleetLoadout.normalize(mapOf(carrier to 1), garrison, requested)
        // У CARRIER MK1 100 мест: 10 осадных танков по 10 = ровно 100, пехота не влезает.
        assertEquals(mapOf(TroopType.SIEGE_TANK to 10), normalizedCarrier)
        assertTrue(FleetLoadout.fits(mapOf(carrier to 1), normalizedCarrier))

        // На транспорт (CARGO) десант не грузится.
        val normalizedCargo = FleetLoadout.normalize(mapOf(cargo to 1), garrison, requested)
        assertTrue(normalizedCargo.isEmpty())
    }

    @Test
    fun `normalize drops troops that are no longer in the garrison`() {
        val normalized = FleetLoadout.normalize(
            ships = mapOf(carrier to 1),
            garrison = mapOf(TroopType.INFANTRY to 4),
            troops = mapOf(TroopType.INFANTRY to 40, TroopType.MECH to 5),
        )
        assertEquals(mapOf(TroopType.INFANTRY to 4), normalized)
    }

    @Test
    fun `normalize is idempotent`() {
        val ships = mapOf(carrier to 1)
        val garrison = mapOf(TroopType.MECH to 30, TroopType.INFANTRY to 20)
        val once = FleetLoadout.normalize(ships, garrison, mapOf(TroopType.MECH to 30, TroopType.INFANTRY to 20))
        val twice = FleetLoadout.normalize(ships, garrison, once)
        assertEquals(once, twice)
    }

    @Test
    fun `maxTroops respects weight and availability`() {
        // 20 свободных мест, мех весит 4: влезет 5, но на складе только 3.
        assertEquals(3, FleetLoadout.maxTroops(TroopType.MECH, available = 3, otherWeight = 80.0, capacity = 100.0))
        assertEquals(5, FleetLoadout.maxTroops(TroopType.MECH, available = 30, otherWeight = 80.0, capacity = 100.0))
        assertEquals(0, FleetLoadout.maxTroops(TroopType.INFANTRY, available = 10, otherWeight = 100.0, capacity = 100.0))
    }

    @Test
    fun `problems report missing ships and missing flagship`() {
        val noShips = FleetLoadout.problems(emptyMap(), mapOf(TroopType.INFANTRY to 5), mapOf(TroopType.INFANTRY to 5))
        assertTrue(noShips.any { it.contains("нет кораблей") })

        // Транспорт есть, но авианосца нет — штурм не начнётся.
        val noFlagship = FleetLoadout.problems(
            ships = mapOf(cargo to 1),
            garrison = mapOf(TroopType.INFANTRY to 5),
            troops = mapOf(TroopType.INFANTRY to 5),
        )
        assertTrue(noFlagship.any { it.contains("флагман") })
    }

    @Test
    fun `problems are empty for a valid loadout`() {
        val problems = FleetLoadout.problems(
            ships = mapOf(carrier to 1),
            garrison = mapOf(TroopType.INFANTRY to 10),
            troops = mapOf(TroopType.INFANTRY to 10),
        )
        assertTrue(problems.isEmpty())
    }

    @Test
    fun `problems report capacity overflow and short garrison`() {
        val problems = FleetLoadout.problems(
            ships = mapOf(cargo to 1),
            garrison = mapOf(TroopType.INFANTRY to 2),
            troops = mapOf(TroopType.SIEGE_TANK to 10, TroopType.INFANTRY to 5),
        )
        assertTrue(problems.any { it.contains("больше вместимости") })
        assertTrue(problems.any { it.contains("осад") || it.contains("Осадный") || it.contains("выбрано") })
    }

    @Test
    fun `overview groups ships and troops by owned planet`() {
        val player = PlayerProfile(id = "p1", nickname = "Cmdr", faction = Faction.AEGIS)
        val home = Planet(
            id = "home",
            systemId = "sol",
            ownerId = "p1",
            name = "Home",
            biome = com.voidalliances.core.model.Biome.TERRAN,
            garrison = mapOf(TroopType.INFANTRY to 12),
            stationedFleet = mapOf(carrier to 1),
        )
        val colony = Planet(
            id = "col",
            systemId = "sol",
            ownerId = "p1",
            name = "Colony",
            biome = com.voidalliances.core.model.Biome.ICE,
            garrison = mapOf(TroopType.MECH to 4),
            stationedFleet = mapOf(cargo to 2),
        )
        val npc = Planet(
            id = "npc",
            systemId = "sol",
            ownerId = "npc",
            name = "Neutral",
            biome = com.voidalliances.core.model.Biome.DESERT,
            garrison = mapOf(TroopType.SIEGE_TANK to 7),
        )
        val mission = FleetMission(
            missionId = "m1",
            ownerId = "p1",
            originPlanetId = "home",
            targetPlanetId = "npc",
            missionType = MissionType.ATTACK,
            ships = mapOf(fighter to 2),
            troops = mapOf(TroopType.INFANTRY to 5),
            departureTime = 0L,
            arrivalTime = 10_000L,
        )
        val state = GameState(
            player = player,
            planets = listOf(home, colony, npc),
            fleets = listOf(mission),
            systems = listOf(StarSystem(id = "sol", name = "Sol", x = 0.0, y = 0.0)),
        )

        val summaries = FleetTroopOverview.summarize(state)
        assertEquals(listOf("home", "col"), summaries.map { it.planetId })

        val homeSummary = assertNotNull(FleetTroopOverview.summaryFor(state, "home"))
        assertEquals(1, homeSummary.shipCount)
        assertEquals(12, homeSummary.garrisonCount)
        assertEquals(2, homeSummary.inTransitShipCount)
        assertEquals(5, homeSummary.inTransitTroopCount)
        assertEquals("Sol", homeSummary.systemName)

        val totals = FleetTroopOverview.totals(state)
        assertEquals(3, totals.shipCount)          // carrier + 2 cargo
        assertEquals(16, totals.garrisonCount)     // 12 infantry + 4 mech
        assertEquals(2, totals.inTransitShipCount)
        assertEquals(5, totals.inTransitTroopCount)
        // Десант NPC-планеты в империю не попадает.
        assertFalse(totals.garrison.containsKey(TroopType.SIEGE_TANK))
    }

    @Test
    fun `overview excludes missions launched by other players`() {
        val player = PlayerProfile(id = "p1", nickname = "Cmdr", faction = Faction.XYLAR)
        val planet = Planet(
            id = "home",
            systemId = "sol",
            ownerId = "p1",
            name = "Home",
            biome = com.voidalliances.core.model.Biome.TERRAN,
        )
        val foreignMission = FleetMission(
            missionId = "m9",
            ownerId = "p2",
            originPlanetId = "home",
            targetPlanetId = "elsewhere",
            missionType = MissionType.ATTACK,
            troops = mapOf(TroopType.MECH to 9),
            departureTime = 0L,
            arrivalTime = 1_000L,
        )
        val state = GameState(
            player = player,
            planets = listOf(planet),
            fleets = listOf(foreignMission),
        )
        assertFalse(FleetTroopOverview.totals(state).inTransitTroops.containsKey(TroopType.MECH))
    }

    @Test
    fun `mission plan applies the saved loadout within live garrison`() {
        // План из «Флот и десант»: 10 осадных танков. В казарме осталось 4,
        // поэтому на авианосец (100 мест) уйдут только 4 танка.
        val applied = FleetLoadout.planForMission(
            ships = mapOf(carrier to 1),
            garrison = mapOf(TroopType.SIEGE_TANK to 4, TroopType.MECH to 10),
            planned = mapOf(TroopType.SIEGE_TANK to 10, TroopType.MECH to 10),
        )
        assertEquals(mapOf(TroopType.SIEGE_TANK to 4, TroopType.MECH to 10), applied)
        assertTrue(FleetLoadout.fits(mapOf(carrier to 1), applied))
    }

    @Test
    fun `mission plan is clipped by the ships left on orbit`() {
        // План набирался под два авианосца (200 мест: 10 танков = 100 + 10 мехов = 40 → 140).
        val saved = mapOf(TroopType.SIEGE_TANK to 10, TroopType.MECH to 10)
        val garrison = mapOf(TroopType.SIEGE_TANK to 10, TroopType.MECH to 10)
        val before = FleetLoadout.planForMission(
            ships = mapOf(carrier to 2, cargo to 1),
            garrison = garrison,
            planned = saved,
        )
        assertEquals(saved, before)

        // Остался один авианосец (100 мест): влезает 10 танков, мехи отсекаются.
        val oneCarrier = FleetLoadout.planForMission(
            ships = mapOf(carrier to 1, cargo to 1),
            garrison = garrison,
            planned = saved,
        )
        assertEquals(mapOf(TroopType.SIEGE_TANK to 10), oneCarrier)
        assertTrue(FleetLoadout.fits(mapOf(carrier to 1, cargo to 1), oneCarrier))

        // Авианосец погиб — на одном транспорте десантных мест нет.
        val cargoOnly = FleetLoadout.planForMission(
            ships = mapOf(cargo to 1),
            garrison = garrison,
            planned = saved,
        )
        assertTrue(cargoOnly.isEmpty())
    }

    @Test
    fun `mission plan without ships or garrison launches no troops`() {
        assertTrue(
            FleetLoadout.planForMission(
                ships = emptyMap(),
                garrison = mapOf(TroopType.INFANTRY to 50),
                planned = mapOf(TroopType.INFANTRY to 10),
            ).isEmpty(),
        )
        assertTrue(
            FleetLoadout.planForMission(
                ships = mapOf(carrier to 1),
                garrison = emptyMap(),
                planned = mapOf(TroopType.INFANTRY to 10),
            ).isEmpty(),
        )
    }

    @Test
    fun `mission plan matches the load suggested on the fleet screen`() {
        val ships = mapOf(carrier to 1, cargo to 1)
        val garrison = mapOf(
            TroopType.SIEGE_TANK to 10,
            TroopType.MECH to 50,
            TroopType.INFANTRY to 500,
        )
        val suggested = FleetLoadout.suggestedLoad(ships, garrison)
        assertEquals(suggested, FleetLoadout.planForMission(ships, garrison, suggested))
    }

    @Test
    fun `mission plan is idempotent`() {
        val ships = mapOf(carrier to 1)
        val garrison = mapOf(TroopType.INFANTRY to 40)
        val once = FleetLoadout.planForMission(ships, garrison, mapOf(TroopType.INFANTRY to 40))
        assertEquals(once, FleetLoadout.planForMission(ships, garrison, once))
    }

    @Test
    fun `flagship candidates are carriers from the highest tier`() {
        // Флагманами бывают только авианосцы: истребители и транспорты нет.
        val ships = mapOf(cargo to 2, fighter to 3, carrier to 1, carrierMk2 to 1)
        assertEquals(listOf(carrierMk2, carrier), FleetLoadout.flagshipCandidates(ships))
        // Нулевой счётчик — корабля нет, в кандидаты он не попадает.
        assertTrue(FleetLoadout.flagshipCandidates(mapOf(carrier to 0, cargo to 1)).isEmpty())
        assertTrue(FleetLoadout.flagshipCandidates(emptyMap()).isEmpty())
    }

    @Test
    fun `chosen flagship is normalized when the fleet changes`() {
        val both = mapOf(carrier to 1, carrierMk2 to 1)
        // Выбранный флагман учитывается, пока он на орбите.
        assertEquals(carrier, FleetLoadout.resolveFlagship(both, carrier))
        // Планета без выбора: берётся старший доступный авианосец.
        assertEquals(carrierMk2, FleetLoadout.resolveFlagship(both, null))
        // Выбранный MK2 погиб — план переезжает на живой MK1, а не на призрак.
        assertEquals(carrier, FleetLoadout.resolveFlagship(mapOf(carrier to 1), carrierMk2))
        // Авианосцев не осталось — флагмана нет, и план его не выдумывает.
        assertNull(FleetLoadout.resolveFlagship(mapOf(cargo to 1, fighter to 2), carrier))
    }

    @Test
    fun `resolveOrigin keeps chosen second planet across state refreshes and excludes self target`() {
        val helios = Planet(
            id = "planet_helios",
            systemId = "sys_1",
            name = "Helios Prime",
            orbit = 1,
            biome = Biome.TERRAN,
            ownerId = "p1",
            resources = Resources(metal = 1000.0),
            stationedFleet = mapOf(fighter to 2),
        )
        val horizonTick1 = Planet(
            id = "planet_horizon",
            systemId = "sys_1",
            name = "Horizon Gate",
            orbit = 2,
            biome = Biome.TERRAN,
            ownerId = "p1",
            resources = Resources(metal = 500.0),
            stationedFleet = mapOf(carrier to 1, fighter to 18),
        )
        val horizonTick2 = horizonTick1.copy(resources = Resources(metal = 540.0))

        // После 500мс-тика список originOptions содержит новый экземпляр Planet,
        // но выбор по selectedOriginId остаётся на второй планете с её свежими ресурсами.
        val resolved = FleetLoadout.resolveOrigin(
            originOptions = listOf(helios, horizonTick2),
            selectedOriginId = horizonTick1.id,
            fallbackOrigin = helios,
        )
        assertEquals("planet_horizon", resolved.id)
        assertEquals(540.0, resolved.resources.metal)
        assertEquals(19, resolved.stationedFleet.values.sum())

        // При переброске на свою планету сама цель исключается из источников.
        val deployOrigin = FleetLoadout.resolveOrigin(
            originOptions = listOf(helios, horizonTick2),
            selectedOriginId = helios.id,
            fallbackOrigin = helios,
            excludePlanetId = helios.id,
        )
        assertEquals("planet_horizon", deployOrigin.id)
    }

    @Test
    fun `draftForOrigin resets leftovers from previous planet and auto-selects origin flagship`() {
        val horizon = Planet(
            id = "planet_horizon",
            systemId = "sys_1",
            name = "Horizon Gate",
            orbit = 2,
            biome = Biome.TERRAN,
            ownerId = "p1",
            resources = Resources(metal = 800.0, gas = 400.0, crystals = 150.0),
            stationedFleet = mapOf(carrier to 1, fighter to 18),
            garrison = mapOf(TroopType.INFANTRY to 30),
        )

        val draft = FleetLoadout.draftForOrigin(
            origin = horizon,
            savedTroopPlan = emptyMap(),
            savedFlagship = null,
            includeFlagship = true,
        )
        assertEquals("planet_horizon", draft.originId)
        assertEquals(carrier, draft.flagship)
        assertEquals(mapOf(carrier to 1), draft.selectedShips)
        assertTrue(draft.selectedTroops.isEmpty())
        assertEquals(Resources.ZERO, draft.cargo)

        // Если выбран сохранённый план десанта, подставляются корабли и нормализованный десант именно этой планеты.
        val withPlan = FleetLoadout.draftForOrigin(
            origin = horizon,
            savedTroopPlan = mapOf(TroopType.INFANTRY to 50),
            savedFlagship = carrier,
            includeFlagship = true,
        )
        assertEquals(horizon.stationedFleet, withPlan.selectedShips)
        assertEquals(mapOf(TroopType.INFANTRY to 30), withPlan.selectedTroops)
    }

    @Test
    fun `clampCargo clips cargo to local planet stock and ship capacity`() {
        val clamped = FleetLoadout.clampCargo(
            requested = Resources(metal = 500.0, gas = 400.0, crystals = 200.0),
            available = Resources(metal = 300.0, gas = 400.0, crystals = 200.0),
            capacity = 550.0,
        )
        assertEquals(300.0, clamped.metal)
        assertEquals(250.0, clamped.gas)
        assertEquals(0.0, clamped.crystals)
    }

    @Test
    fun `empireFlagshipCount sums carriers on orbits in queues and in active missions`() {
        val rules = BalanceConfig.FlagshipRules(maxFlagshipsBase = 1, extraFlagshipsPerColony = 1, maxFlagshipsAbsolute = 12)
        val p1 = Planet(
            id = "p1",
            systemId = "s1",
            ownerId = "player",
            name = "Helios",
            biome = Biome.TERRAN,
            stationedFleet = mapOf(carrier to 1, fighter to 3),
        )
        val p2 = Planet(
            id = "p2",
            systemId = "s1",
            ownerId = "player",
            name = "Horizon",
            biome = Biome.DESERT,
            shipBuildQueue = listOf(
                com.voidalliances.core.model.ShipBuildOrder(
                    orderId = "ord_1",
                    shipType = carrierMk2,
                    remainingCount = 1,
                    completesAt = 10_000L,
                )
            ),
        )
        val state = GameState(
            player = PlayerProfile(id = "player", nickname = "Cmd", faction = Faction.AEGIS),
            planets = listOf(p1, p2),
            fleets = listOf(
                FleetMission(
                    missionId = "m1",
                    ownerId = "player",
                    originPlanetId = "p1",
                    targetPlanetId = "p2",
                    missionType = MissionType.DEPLOY,
                    ships = mapOf(carrier to 1),
                    departureTime = 0L,
                    arrivalTime = 5000L,
                )
            ),
        )
        assertEquals(3, FleetLoadout.empireFlagshipCount(state))
        assertEquals(2, FleetLoadout.flagshipLimit(state, rules))
        assertEquals(0, FleetLoadout.remainingFlagshipSlots(state, rules))
    }

    @Test
    fun `peaceful anomaly auto-selects nearest light ship planet including neighboring system without carrier`() {
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val sol = StarSystem(id = "system_sol", name = "Sol", x = 0.0, y = 0.0)
        val kepler = StarSystem(id = "system_kepler", name = "Kepler", x = 14.0, y = 9.0)
        val vega = StarSystem(id = "system_vega", name = "Vega", x = -17.0, y = 13.0)

        // В целевой системе Kepler у игрока нет свободных кораблей (только колония без флота),
        // в дальней Vega — только перехватчик, а в ближайшей Sol — транспорт, в соседней альфа-планете — перехватчик.
        val emptyInKepler = Planet(
            id = "planet_kepler_empty",
            systemId = "system_kepler",
            ownerId = "p1",
            name = "Kepler Empty",
            orbit = 1,
            biome = Biome.ICE,
            stationedFleet = mapOf(carrier to 1), // Только авианосец — не должен подставляться на мирный сигнал!
        )
        val nearestSolWithInterceptor = Planet(
            id = "planet_helios",
            systemId = "system_sol",
            ownerId = "p1",
            name = "Helios Prime",
            orbit = 2,
            biome = Biome.TERRAN,
            stationedFleet = mapOf(carrier to 1, interceptor to 3, cargo to 1),
        )
        val farVegaWithCargo = Planet(
            id = "planet_vega_outpost",
            systemId = "system_vega",
            ownerId = "p1",
            name = "Vega Outpost",
            orbit = 2,
            biome = Biome.DESERT,
            stationedFleet = mapOf(cargo to 2),
        )
        val anomaly = SpaceAnomaly(
            id = "anom_kepler_peaceful",
            systemId = "system_kepler",
            type = AnomalyType.ASTEROID_CACHE,
            guardFleet = emptyMap(),
            orbit = 2,
            expiresAt = 100_000L,
        )
        val state = GameState(
            player = PlayerProfile(id = "p1", nickname = "Cmdr", faction = Faction.AEGIS),
            systems = listOf(sol, kepler, vega),
            planets = listOf(emptyInKepler, nearestSolWithInterceptor, farVegaWithCargo),
            anomalies = listOf(anomaly),
        )

        val pickedOrigin = FleetLoadout.resolvePeacefulAnomalyOrigin(
            state = state,
            originOptions = listOf(emptyInKepler, farVegaWithCargo, nearestSolWithInterceptor),
            fallbackOrigin = emptyInKepler,
            anomaly = anomaly,
        )
        assertEquals("planet_helios", pickedOrigin.id)

        val draft = FleetLoadout.draftForPeacefulAnomaly(pickedOrigin, anomaly.requiredShipClasses)
        assertNull(draft.flagship)
        assertEquals(mapOf(interceptor to 1), draft.selectedShips)

        // [DR-06] Без носителя на мирный сигнал допускаются строго перехватчики:
        // колония с одним транспортом больше не подходит как источник сбора.
        val pickedCargoOrigin = FleetLoadout.resolvePeacefulAnomalyOrigin(
            state = state,
            originOptions = listOf(emptyInKepler, farVegaWithCargo),
            fallbackOrigin = emptyInKepler,
            anomaly = anomaly,
        )
        assertEquals("planet_kepler_empty", pickedCargoOrigin.id)
        val cargoDraft = FleetLoadout.draftForPeacefulAnomaly(pickedCargoOrigin)
        assertEquals(emptyMap<ShipType, Int>(), cargoDraft.selectedShips)
    }

    @Test
    fun `combatShips excludes cargo transports from assault formation`() {
        val mixed = mapOf(carrier to 1, fighter to 4, cargo to 2)
        val combat = FleetLoadout.combatShips(mixed)
        val transport = FleetLoadout.transportShips(mixed)

        assertEquals(mapOf(carrier to 1, fighter to 4), combat)
        assertEquals(mapOf(cargo to 2), transport)
    }
}
