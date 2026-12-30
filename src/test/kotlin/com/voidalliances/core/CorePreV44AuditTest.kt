package com.voidalliances.core

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattlePhase
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatCatalog
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.combat.CombatRules
import com.voidalliances.core.combat.PhaseTransition
import com.voidalliances.core.combat.WeaponFire
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.FlagshipLoad
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ResourceBonus
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipBuildOrder
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopBuildOrder
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.tech.TechResearch
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import com.voidalliances.core.tutorial.PrologueTracker
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Детерминированный аудит ядра (`core`) перед этапом V44:
 * - экономика и локальные склады (`MTL`, `GAS`, `CRY`, `VC`), защита от отрицательных значений и NaN;
 * - асимметричные бонусы фракций (`Эгида`, `Пакт Весперы`, `Ксилар`, `Пираты`);
 * - тактический бой, отчёты и реплеи;
 * - варп-перелёты, варп-маяки, трекер пролога и очереди улучшений/исследований.
 */
class CorePreV44AuditTest {

    private val baseNow = 1_700_000_000_000L

    // -------------------------------------------------------------------------
    // 1. Экономика, локальные склады и защита от отрицательных значений / NaN
    // -------------------------------------------------------------------------

    @Test
    fun `resources accrual ignores negative or non-finite time and preserves overflow`() {
        val rate = Resources(metal = 10.0, gas = 5.0, crystals = 2.0)
        val start = Resources(metal = 150.0, gas = 50.0, crystals = 20.0)

        // Отрицательное и NaN-время не вычитают ресурсы.
        assertEquals(start, start.accrued(rate, -30.0, 100.0))
        assertEquals(start, start.accrued(rate, Double.NaN, 100.0))

        // При положительном времени уже имеющийся избыток (150 > cap 100) сохраняется,
        // а ресурсы ниже капа дорастают ровно до капа.
        val after = start.accrued(rate, 20.0, 100.0)
        assertEquals(150.0, after.metal, 1e-6)
        assertEquals(100.0, after.gas, 1e-6)
        assertEquals(60.0, after.crystals, 1e-6)

        // Отрицательная или NaN скорость не уводит склад в минус.
        val badRate = Resources(metal = -100.0, gas = Double.NaN, crystals = Double.NEGATIVE_INFINITY)
        val safe = start.accrued(badRate, 10.0, 1_000.0)
        assertEquals(start, safe)
    }

    @Test
    fun `resources nonNegative and covers reject corrupted values`() {
        val dirty = Resources(metal = -1e-7, gas = Double.NaN, crystals = Double.NEGATIVE_INFINITY)
        assertEquals(Resources.ZERO, dirty.nonNegative())

        val stock = Resources(metal = 100.0, gas = 100.0, crystals = 100.0)
        assertFalse(stock.covers(Resources(metal = Double.NaN)))
        assertFalse(stock.covers(Resources(gas = Double.POSITIVE_INFINITY)))
        assertTrue(stock.covers(Resources(metal = 100.0 + Resources.EPSILON * 0.5)))
    }

    @Test
    fun `economy guards against negative counts levels and extreme negative planet modifiers`() {
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        assertEquals(Resources.ZERO, Economy.shipCost(fighter, -5))
        assertEquals(Resources.ZERO, Economy.shipCost(fighter, 0))
        assertEquals(Resources.ZERO, Economy.orbitalDefenseCost(level = -2, count = -3))
        assertEquals(0L, Economy.orbitalDefenseBuildSeconds(level = -2, count = -3))
        assertEquals(Economy.upgradeCost(BuildingType.HQ, 0), Economy.upgradeCost(BuildingType.HQ, -4))

        val duration = Economy.upgradeDurationSeconds(
            type = BuildingType.METAL_MINE,
            currentLevel = -3,
            hqLevel = -50,
            techLabLevel = -10,
        )
        assertTrue(duration >= Economy.MIN_UPGRADE_SECONDS)

        val brokenPlanet = Planet(
            id = "p_broken",
            systemId = "sys_1",
            ownerId = "p1",
            name = "Broken",
            biome = Biome.TERRAN,
            resourceBonus = ResourceBonus(metalPercent = -5.0, gasPercent = Double.NaN, crystalsPercent = -2.0),
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, level = -2),
                BuildingSlot(1, BuildingType.METAL_MINE, level = 3),
                BuildingSlot(2, BuildingType.GAS_EXTRACTOR, level = 2),
                BuildingSlot(3, BuildingType.CRYSTAL_SYNTHESIZER, level = 2),
            ),
        )
        val prod = Economy.productionPerSecond(brokenPlanet, Faction.AEGIS)
        assertEquals(0.0, prod.metal, 1e-9)
        assertEquals(0.0, prod.gas, 1e-9)
        assertEquals(0.0, prod.crystals, 1e-9)
    }

    @Test
    fun `research deduction at epsilon boundary never leaves negative planet storage`() = runTest {
        var now = baseNow
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!.copy(
            resources = Resources(
                metal = 0.0,
                gas = 120.0 - Resources.EPSILON * 0.25,
                crystals = 0.0,
                serverTimestamp = now,
            ),
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, level = 3),
                BuildingSlot(1, BuildingType.TECH_LAB, level = 2),
            ),
        )
        val seed = base.copy(
            planets = listOf(home) + base.planets.filter { it.id != home.id },
            techTree = TechTreeState(seed = base.worldSeed),
        )
        val server = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val after = server.startResearch("BASIC_SCANNERS", home.id)
        val updatedStock = after.planet(home.id)!!.resources
        assertTrue(updatedStock.metal >= 0.0)
        assertTrue(updatedStock.gas >= 0.0)
        assertTrue(updatedStock.crystals >= 0.0)
    }

    // -------------------------------------------------------------------------
    // 2. Асимметричные фракционные бонусы (Эгида, Веспера, Ксилар, Пираты)
    // -------------------------------------------------------------------------

    @Test
    fun `faction modifiers match asymmetric specs for Aegis Vespera Xylar and Pirates`() {
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK2)
        val aegis = CombatCatalog.shipStats(fighter, Faction.AEGIS)
        val vespera = CombatCatalog.shipStats(fighter, Faction.VESPERA)
        val xylar = CombatCatalog.shipStats(fighter, Faction.XYLAR)
        val pirates = CombatCatalog.shipStats(fighter, Faction.PIRATES)

        // Эгида: +15% щит и броня, базовый урон.
        assertEquals(pirates.hp * FactionBonus.AEGIS_ARMOUR_MULTIPLIER, aegis.hp, 1e-9)
        assertEquals(pirates.shield * FactionBonus.AEGIS_SHIELD_MULTIPLIER, aegis.shield, 1e-9)
        assertEquals(pirates.damage, aegis.damage, 1e-9)

        // Ксилар: +15% урон, базовые щит и броня.
        assertEquals(pirates.damage * FactionBonus.XYLAR_DAMAGE_MULTIPLIER, xylar.damage, 1e-9)
        assertEquals(pirates.hp, xylar.hp, 1e-9)
        assertEquals(pirates.shield, xylar.shield, 1e-9)

        // Веспера: базовые статы боя, но инициатива, 10% уклонение, +15% добыча и +15% скорость.
        assertEquals(pirates.hp, vespera.hp, 1e-9)
        assertEquals(pirates.damage, vespera.damage, 1e-9)
        assertTrue(CombatRules.hasInitiative(Faction.VESPERA))
        assertFalse(CombatRules.hasInitiative(Faction.AEGIS))
        assertFalse(CombatRules.hasInitiative(Faction.XYLAR))
        assertFalse(CombatRules.hasInitiative(Faction.PIRATES))
        assertEquals(CombatRules.VESPERA_EVASION_CHANCE, CombatRules.evasionChance(Faction.VESPERA), 1e-9)
        assertEquals(0.0, CombatRules.evasionChance(Faction.AEGIS), 1e-9)
        assertEquals(0.0, CombatRules.evasionChance(Faction.XYLAR), 1e-9)
        assertEquals(0.0, CombatRules.evasionChance(Faction.PIRATES), 1e-9)

        // Производство Весперы строго +15% к остальным фракциям.
        val colony = Planet(
            id = "p_eco",
            systemId = "sys_1",
            ownerId = "p1",
            name = "Eco",
            biome = Biome.TERRAN,
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, level = 2),
                BuildingSlot(1, BuildingType.METAL_MINE, level = 3),
                BuildingSlot(2, BuildingType.GAS_EXTRACTOR, level = 2),
                BuildingSlot(3, BuildingType.CRYSTAL_SYNTHESIZER, level = 1),
            ),
        )
        val prodAegis = Economy.productionPerSecond(colony, Faction.AEGIS)
        val prodVespera = Economy.productionPerSecond(colony, Faction.VESPERA)
        val prodXylar = Economy.productionPerSecond(colony, Faction.XYLAR)
        val prodPirates = Economy.productionPerSecond(colony, Faction.PIRATES)
        assertEquals(prodAegis.metal * FactionBonus.VESPERA_PRODUCTION_MULTIPLIER, prodVespera.metal, 1e-9)
        assertEquals(prodAegis.gas * FactionBonus.VESPERA_PRODUCTION_MULTIPLIER, prodVespera.gas, 1e-9)
        assertEquals(prodAegis.crystals * FactionBonus.VESPERA_PRODUCTION_MULTIPLIER, prodVespera.crystals, 1e-9)
        // [V68] Биомная совместимость: TERRAN — родной биом AEGIS/VESPERA (1.08),
        // для XYLAR и PIRATES он чужой (0.92), а фракционный бонус добычи тот же.
        assertEquals(prodAegis.metal * (0.92 / 1.08), prodXylar.metal, 1e-9)
        assertEquals(prodXylar, prodPirates)

        // Скорость полёта Весперы быстрее остальных на дальней дистанции.
        val fleet = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1)
        val tAegis = Economy.travelSeconds(40.0, fleet, Faction.AEGIS)
        val tVespera = Economy.travelSeconds(40.0, fleet, Faction.VESPERA)
        val tXylar = Economy.travelSeconds(40.0, fleet, Faction.XYLAR)
        val tPirates = Economy.travelSeconds(40.0, fleet, Faction.PIRATES)
        assertTrue(tVespera < tAegis, "Веспера должна летать быстрее Эгиды: $tVespera vs $tAegis")
        assertEquals(tAegis, tXylar)
        assertEquals(tAegis, tPirates)

        // Фракционные технологии изолированы.
        val emptyTech = TechTree.initial(1L, baseNow)
        assertTrue(TechTree.canResearch(emptyTech, "AEGIS_SHIELDS", 2, Faction.AEGIS))
        assertFalse(TechTree.canResearch(emptyTech, "AEGIS_SHIELDS", 2, Faction.VESPERA))
        assertFalse(TechTree.canResearch(emptyTech, "AEGIS_SHIELDS", 2, Faction.PIRATES))
        assertTrue(TechTree.canResearch(emptyTech, "VESPERA_SCANNERS", 2, Faction.VESPERA))
        assertFalse(TechTree.canResearch(emptyTech, "VESPERA_SCANNERS", 2, Faction.XYLAR))
        assertTrue(TechTree.canResearch(emptyTech, "XYLAR_PROPULSION", 2, Faction.XYLAR))
        assertFalse(TechTree.canResearch(emptyTech, "XYLAR_PROPULSION", 2, Faction.AEGIS))
    }

    // -------------------------------------------------------------------------
    // 3. Тактический бой, отчёты, реплеи и граничные случаи
    // -------------------------------------------------------------------------

    @Test
    fun `combat simulation and replay are deterministic with monotonic timeline`() {
        val engine = CombatEngine()
        val planet = Planet(
            id = "p_battle",
            systemId = "sys_b",
            ownerId = "def",
            name = "Aurelia",
            biome = Biome.VOLCANIC,
            resources = Resources(metal = 4_000.0, gas = 2_000.0, crystals = 800.0),
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, level = 3),
                BuildingSlot(1, BuildingType.METAL_MINE, level = 2),
                BuildingSlot(2, BuildingType.SHIPYARD, level = 2),
                BuildingSlot(BuildingSlot.ORBITAL_SLOT_ID, BuildingType.ORBITAL_DEFENSE, level = 2),
            ),
            garrison = mapOf(TroopType.INFANTRY to 10, TroopType.MECH to 2),
            stationedFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 4),
        )
        val setup = BattleSetup(
            planet = planet,
            attacker = BattleForce(
                playerId = "atk",
                faction = Faction.VESPERA,
                ships = mapOf(
                    ShipType(ShipClass.CARRIER, ShipTier.MK2) to 1,
                    ShipType(ShipClass.BOMBER, ShipTier.MK2) to 5,
                    ShipType(ShipClass.FIGHTER, ShipTier.MK2) to 6,
                ),
                troops = mapOf(TroopType.INFANTRY to 30, TroopType.SIEGE_TANK to 5),
            ),
            defenderPlayerId = "def",
            defenderFaction = Faction.AEGIS,
            seed = 9001L,
        )

        val run1 = engine.resolve(setup)
        val run2 = engine.resolve(setup)
        assertEquals(run1.report, run2.report)
        assertEquals(run1.planet, run2.planet)

        val replay = run1.report.toReplay()
        assertTrue(replay.durationMs >= 1_000L)
        val timestamps = replay.report.events.map { it.timestampMs }
        assertEquals(timestamps.sorted(), timestamps, "События реплея обязаны идти монотонно")

        // Инициатива Весперы: первый залп атакующего раньше первого ответного залпа защитника.
        val shots = replay.report.events.filterIsInstance<WeaponFire>()
        val firstAtk = shots.first { it.attackerSquadId.startsWith("attacker_") }
        val firstDef = shots.first { it.attackerSquadId.startsWith("defender_") }
        assertTrue(firstAtk.timestampMs < firstDef.timestampMs, "Веспера обязана стрелять первой")

        // Здания после боя сохраняют целостность в 1..100 и не сносятся в 0.
        assertTrue(run1.planet.slots.filter { it.level > 0 }.all { it.integrity in 1..100 })
        // Ресурсы планеты никогда не уходят в минус.
        assertTrue(run1.planet.resources.metal >= 0.0)
        assertTrue(run1.planet.resources.gas >= 0.0)
        assertTrue(run1.planet.resources.crystals >= 0.0)
    }

    @Test
    fun `combat handles zero fleet cargo-only attacker and negative planet resources safely`() {
        val engine = CombatEngine()
        val planet = Planet(
            id = "p_edge",
            systemId = "sys_e",
            ownerId = "def",
            name = "Edge World",
            biome = Biome.BARREN,
            resources = Resources(metal = -50.0, gas = 100.0, crystals = 0.0),
            garrison = mapOf(TroopType.INFANTRY to 4),
            stationedFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2),
        )

        // Нулевой флот / только CARGO: защитник удерживает орбиту без исключений и деления на ноль.
        val cargoOnly = engine.resolve(
            BattleSetup(
                planet = planet,
                attacker = BattleForce(
                    playerId = "atk",
                    faction = Faction.XYLAR,
                    ships = mapOf(
                        ShipType(ShipClass.CARGO, ShipTier.MK1) to 3,
                        ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 0,
                    ),
                ),
                defenderPlayerId = "def",
                defenderFaction = Faction.PIRATES,
                seed = 77L,
            )
        )
        assertEquals("def", cargoOnly.report.winnerId)
        assertFalse(cargoOnly.report.isPlanetCaptured)
        assertEquals(0, cargoOnly.report.spaceRounds)
        assertFalse(cargoOnly.report.events.any { it is PhaseTransition && it.newPhase == BattlePhase.GROUND_ASSAULT })

        // Победа на планете с отрицательным металлом в повреждённом сейве не даёт отрицательного лута.
        val capture = engine.resolve(
            BattleSetup(
                planet = planet.copy(stationedFleet = emptyMap(), garrison = emptyMap()),
                attacker = BattleForce(
                    playerId = "atk",
                    faction = Faction.XYLAR,
                    ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1),
                    troops = mapOf(TroopType.INFANTRY to 5),
                ),
                defenderPlayerId = "def",
                defenderFaction = Faction.PIRATES,
                seed = 78L,
            )
        )
        assertTrue(capture.report.isPlanetCaptured)
        assertEquals(0.0, capture.report.lootedResources.metal, 1e-9)
        assertEquals(30.0, capture.report.lootedResources.gas, 1e-9)
        assertTrue(capture.planet.resources.metal >= 0.0)
        assertTrue(capture.planet.resources.gas >= 0.0)
    }

    // -------------------------------------------------------------------------
    // 4. Варп-перелёты, маяки, трекер пролога и очереди улучшений/исследований
    // -------------------------------------------------------------------------

    @Test
    fun `warp travel timers window indications and dual-beacon acceleration`() {
        val zeroFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 0)
        assertEquals(0L, Economy.travelSeconds(50.0, zeroFleet, Faction.AEGIS))
        assertEquals(0L, Economy.anomalyTravelSeconds(50.0, zeroFleet, Faction.AEGIS))

        val oneShip = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
        val cfg = BalanceConfig.default()
        assertEquals(cfg.missions.minTravelSeconds, Economy.travelSeconds(-10.0, oneShip, Faction.AEGIS, cfg))
        assertEquals(cfg.missions.minTravelSeconds, Economy.travelSeconds(Double.NaN, oneShip, Faction.AEGIS, cfg))

        // Окно варпа LEG_FRACTION = 0.25f: вход/выход и тональность индикации.
        val mission = FleetMission(
            missionId = "m_warp",
            ownerId = "p1",
            originPlanetId = "pl_1",
            targetPlanetId = "pl_2",
            missionType = MissionType.DEPLOY,
            ships = oneShip,
            departureTime = 1_000_000L,
            arrivalTime = 1_100_000L, // 100s -> уход в 1_025_000, выход в 1_075_000
            status = MissionStatus.IN_TRANSIT,
        )
        assertEquals(1_025_000L, WarpJumpWindow.jumpTimeMs(mission, departing = true))
        assertEquals(1_075_000L, WarpJumpWindow.jumpTimeMs(mission, departing = false))

        val routineExit = WarpJumpWindow.indication(mission, now = 1_020_000L, departing = true, hostile = false)
        assertNotNull(routineExit)
        assertEquals(WarpJumpWindow.Tone.ROUTINE, routineExit.tone)
        assertFalse(routineExit.entering)
        assertEquals("ВАРП 5с", WarpJumpWindow.countdownLabel(routineExit.remainingMs, routineExit.entering))

        val hostileEntry = WarpJumpWindow.indication(mission, now = 1_071_500L, departing = false, hostile = true)
        assertNotNull(hostileEntry)
        assertEquals(WarpJumpWindow.Tone.ALERT, hostileEntry.tone)
        assertTrue(hostileEntry.entering)
        assertEquals("ВАРП ВХОД 4с", WarpJumpWindow.countdownLabel(hostileEntry.remainingMs, hostileEntry.entering))

        // Ускорение варп-маяком работает только при двух рабочих маяках в разных системах.
        val rules = cfg.warpBeacons
        val sysA = StarSystem(id = "sys_a", name = "A", x = 0.0, y = 0.0)
        val sysB = StarSystem(id = "sys_b", name = "B", x = 30.0, y = 0.0)
        val baseState = GameState(
            player = PlayerProfile(id = "p1", nickname = "Cmd", faction = Faction.AEGIS),
            systems = listOf(sysA, sysB),
            warpBeacons = mapOf(
                "sys_a" to WarpBeaconState("sys_a", "p1", integrity = 100, active = true),
            ),
        )
        assertEquals(1.0, WarpBeaconOps.travelTimeFactor(baseState, "sys_a", "sys_b", rules), 1e-9)

        val bothReady = baseState.copy(
            warpBeacons = baseState.warpBeacons + ("sys_b" to WarpBeaconState("sys_b", "p1", integrity = 100, active = true)),
        )
        assertEquals(rules.travelTimeFactor, WarpBeaconOps.travelTimeFactor(bothReady, "sys_a", "sys_b", rules), 1e-9)
        assertEquals(1.0, WarpBeaconOps.travelTimeFactor(bothReady, "sys_a", "sys_a", rules), 1e-9)
    }

    @Test
    fun `prologue tracker ignores foreign fleets and counts embarked flagship escorts`() {
        val player = PlayerProfile(id = "player_local", nickname = "Cmd", faction = Faction.AEGIS)
        val home = Planet(
            id = "pl_home",
            systemId = "sys_1",
            ownerId = player.id,
            name = "Helios",
            biome = Biome.TERRAN,
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, level = 1),
                BuildingSlot(1, BuildingType.BARRACKS, level = 1),
            ),
            garrison = mapOf(TroopType.INFANTRY to 1),
            stationedFleet = mapOf(
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 5,
            ),
        )
        // Чужой/пиратский флот в state.fleets не должен засчитывать шаги пролога игроку!
        val enemyFleet = FleetMission(
            missionId = "m_pirate",
            ownerId = SpaceAnomaly.PIRATE_OWNER_ID,
            originPlanetId = "pl_enemy",
            targetPlanetId = home.id,
            missionType = MissionType.ATTACK,
            ships = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 20),
            troops = mapOf(TroopType.INFANTRY to 50),
            departureTime = baseNow,
            arrivalTime = baseNow + 60_000L,
        )
        val withEnemy = GameState(
            player = player,
            planets = listOf(home),
            fleets = listOf(enemyFleet),
            serverTimestamp = baseNow,
        )
        assertFalse(PrologueTracker.stepDone(withEnemy, "expedition_sent"))
        assertFalse(PrologueTracker.stepDone(withEnemy, "first_ship"))
        assertFalse(PrologueTracker.stepDone(withEnemy, "barracks_marines"))

        // Корабли в ангаре флагмана на своей планете учитываются в численности флота игрока.
        val withHangarEscorts = withEnemy.copy(
            flagshipLoads = listOf(
                FlagshipLoad(
                    planetId = home.id,
                    flagship = ShipType(ShipClass.CARRIER, ShipTier.MK1),
                    escorts = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 3),
                )
            ),
        )
        assertTrue(PrologueTracker.stepDone(withHangarEscorts, "first_ship"))
    }

    @Test
    fun `upgrade timer at equal serverTimestamp completes without sticking and corrupted queues stay safe`() = runTest {
        var now = baseNow
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!.copy(
            resources = Resources(metal = 1_000.0, gas = 1_000.0, crystals = 1_000.0, serverTimestamp = now + 5_000L),
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, level = 2, upgradeCompletesAt = now + 5_000L),
                BuildingSlot(BuildingSlot.ORBITAL_SLOT_ID, BuildingType.ORBITAL_DEFENSE, level = 1),
            ),
            shipBuildQueue = listOf(
                ShipBuildOrder("bad_ship", ShipType(ShipClass.FIGHTER, ShipTier.MK1), remainingCount = -3, completesAt = now + 5_000L),
            ),
            troopBuildQueue = listOf(
                TroopBuildOrder("bad_troop", TroopType.INFANTRY, remainingCount = 0, completesAt = now + 5_000L),
            ),
            stationedFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 4),
            garrison = mapOf(TroopType.INFANTRY to 6),
        )
        val seed = base.copy(
            planets = listOf(home) + base.planets.filter { it.id != home.id },
            serverTimestamp = now,
        )
        val server = LocalAuthoritativeServer(clock = { now }, seed = seed)
        now += 5_000L
        val after = server.getPlayerState()
        val updated = after.planet(home.id)!!

        // Даже когда planet.resources.serverTimestamp == now, стройка обязана завершиться.
        assertEquals(3, updated.slot(0)!!.level)
        assertNull(updated.slot(0)!!.upgradeCompletesAt)
        // Отрицательный заказ из повреждённого сейва не уменьшает существующий флот и гарнизон.
        assertEquals(4, updated.stationedFleet[ShipType(ShipClass.FIGHTER, ShipTier.MK1)])
        assertEquals(6, updated.garrison[TroopType.INFANTRY])
        assertTrue(updated.shipBuildQueue.isEmpty())
        assertTrue(updated.troopBuildQueue.isEmpty())

        // Повреждённая запись исследования (неизвестный techId или completesAt <= 0) не вешает дерево технологий.
        val unknownTech = TechTree.normalize(
            TechTreeState(seed = 1L, research = TechResearch("NON_EXISTENT_TECH", startedAt = 0L, completesAt = baseNow + 99_000L)),
            worldSeed = 1L,
            now = baseNow,
        )
        assertNull(unknownTech.research)

        val zeroTimer = TechTree.normalize(
            TechTreeState(seed = 1L, research = TechResearch("BASIC_SCANNERS", startedAt = 0L, completesAt = 0L)),
            worldSeed = 1L,
            now = baseNow,
        )
        assertNull(zeroTimer.research)
        assertTrue("BASIC_SCANNERS" in zeroTimer.completed)
    }
}
