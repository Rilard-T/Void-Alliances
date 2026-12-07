package com.voidalliances.core.tech

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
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
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.raid.RaidResolver
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.transport.LocalServerTransport
import com.voidalliances.core.server.LocalGameServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TechTreeTest {

    private var now = 1_700_000_000_000L

    private fun twoColonySeed(
        colonyAResources: Resources = Resources(metal = 1_000.0, gas = 1_000.0, crystals = 1_000.0, serverTimestamp = now),
        colonyBResources: Resources = Resources(metal = 20.0, gas = 20.0, crystals = 0.0, serverTimestamp = now),
        techLabLevelA: Int = 3,
        completed: Set<String> = emptySet(),
    ): GameState {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!.copy(
            resources = colonyAResources,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 5),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 3),
                BuildingSlot(slotId = 2, type = BuildingType.GAS_EXTRACTOR, level = 3),
                BuildingSlot(slotId = 3, type = BuildingType.CRYSTAL_SYNTHESIZER, level = 3),
                BuildingSlot(slotId = 4, type = BuildingType.TECH_LAB, level = techLabLevelA),
                BuildingSlot(slotId = 5, type = BuildingType.SCANNER, level = 1),
                BuildingSlot(slotId = 6, type = null, level = 0),
                BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID, type = BuildingType.ORBITAL_DEFENSE, level = 1),
            ),
            stationedFleet = mapOf(
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 4,
                ShipType(ShipClass.CARGO, ShipTier.MK1) to 2,
            ),
        )
        val colonyB = Planet(
            id = "planet_poor_colony",
            systemId = home.systemId,
            ownerId = base.player.id,
            name = "Outpost Beta",
            biome = Biome.ICE,
            orbit = 4,
            resources = colonyBResources,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2),
                BuildingSlot(slotId = 1, type = null, level = 0),
            ),
            garrison = mapOf(TroopType.INFANTRY to 5),
            stationedFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2),
        )
        return base.copy(
            planets = listOf(home, colonyB) + base.planets.filter { it.ownerId != base.player.id },
            techTree = TechTreeState(seed = base.worldSeed, completed = completed),
        )
    }

    @Test
    fun requirementsAndCost() {
        val state = TechTree.initial(42L, now)
        // Базовый уровень лаборатории 0: ничего недоступно.
        assertFalse(TechTree.canResearch(state, "BASIC_SCANNERS", 0))
        // Уровень 1 открывает базовую технологию.
        assertTrue(TechTree.canResearch(state, "BASIC_SCANNERS", 1))
        assertEquals(Resources(gas = 120.0), TechTree.costOf("BASIC_SCANNERS"))
        // Несуществующая технология недоступна.
        assertFalse(TechTree.canResearch(state, "NOPE", 5))
        assertNull(TechTree.byId("NOPE"))
    }

    @Test
    fun prerequisitesBlockResearch() {
        val state = TechTree.initial(42L, now)
        // PLASMA_DRIVES требует BASIC_SCANNERS.
        assertFalse(TechTree.canResearch(state, "PLASMA_DRIVES", 2))
        val afterBasic = TechTree.start(state, "BASIC_SCANNERS", now, 1)
        val completed = TechTree.advance(afterBasic, now + 30_000L, 42L)
        assertTrue(TechTree.isCompleted(completed, "BASIC_SCANNERS"))
        assertTrue(TechTree.canResearch(completed, "PLASMA_DRIVES", 2))
    }

    @Test
    fun researchCompletesAndAppliesEffects() {
        val state = TechTree.initial(42L, now)
        val started = TechTree.start(state, "MTL_REFINING", now, 1)
        assertNotNull(started.research)
        assertEquals("MTL_REFINING", TechTree.inProgress(started))
        // До срока не завершено.
        val mid = TechTree.advance(started, now + 10_000L, 42L)
        assertEquals("MTL_REFINING", TechTree.inProgress(mid))
        // После срока завершено и эффект применён.
        val done = TechTree.advance(started, now + 30_000L, 42L)
        assertNull(done.research)
        assertTrue(TechTree.isCompleted(done, "MTL_REFINING"))
        assertTrue(TechEffect.PRODUCTION_MTL in TechTree.effects(done))
        assertTrue(TechTree.productionMultiplier(done) > 1.0)
    }

    @Test
    fun factionLockedTech() {
        val state = TechTree.initial(42L, now)
        assertFalse(TechTree.canResearch(state, "AEGIS_SHIELDS", 2, Faction.KRYOS))
        assertTrue(TechTree.canResearch(state, "AEGIS_SHIELDS", 2, Faction.AEGIS))
    }

    @Test
    fun cancelResearch() {
        val state = TechTree.initial(42L, now)
        val started = TechTree.start(state, "BASIC_SCANNERS", now, 1)
        val cancelled = TechTree.cancelResearch(started)
        assertNull(cancelled.research)
        assertFalse(TechTree.isCompleted(cancelled, "BASIC_SCANNERS"))
    }

    @Test
    fun oldSaveDecodesWithEmptyTechTree() {
        val json = LocalAuthoritativeServer.DEFAULT_JSON
        val legacy = """{"player":{"id":"p_old","nickname":"Old","faction":"AEGIS"}}"""
        val state = json.decodeFromString(GameState.serializer(), legacy)
        assertEquals(TechTreeState(), state.techTree)
        val normalized = TechTree.normalize(state.techTree, 99L, now)
        assertEquals(99L, normalized.seed)
    }

    @Test
    fun legacyTechResearchWithoutSourcePlanetIdDecodesSafely() {
        val json = LocalAuthoritativeServer.DEFAULT_JSON
        val legacy = """
            {
              "player":{"id":"p_old","nickname":"Old","faction":"AEGIS"},
              "techTree":{
                "seed":77,
                "completed":["MTL_REFINING"],
                "research":{"techId":"BASIC_SCANNERS","startedAt":1000,"completesAt":31000}
              }
            }
        """.trimIndent()
        val state = json.decodeFromString(GameState.serializer(), legacy)
        assertEquals(setOf("MTL_REFINING"), state.techTree.completed)
        assertEquals("BASIC_SCANNERS", state.techTree.research?.techId)
        assertNull(state.techTree.research?.sourcePlanetId)
        val done = TechTree.advance(state.techTree, 31_000L, 77L)
        assertTrue(TechTree.isCompleted(done, "BASIC_SCANNERS"))
        assertNull(done.research)
    }

    @Test
    fun deterministicInitial() {
        assertEquals(TechTree.initial(7L, now), TechTree.initial(7L, now))
    }

    @Test
    fun startResearchDeductsStrictlyFromSelectedPlanetAndBlocksWhenPoor() = runTest {
        val seed = twoColonySeed()
        val server = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val transport = LocalServerTransport(LocalGameServer(server))

        // На бедной колонии только 20 GAS (требуется 120 GAS), хотя на богатой 1000 GAS.
        val error = assertFailsWith<GameException> {
            transport.startResearch("BASIC_SCANNERS", "planet_poor_colony")
        }
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, error.code)
        assertNull(server.state.value.techTree.research)
        assertEquals(1_000.0, server.state.value.planet("planet_helios")!!.resources.gas, 1e-6)
        assertEquals(20.0, server.state.value.planet("planet_poor_colony")!!.resources.gas, 1e-6)

        // Чужая планета отклоняется с NOT_OWNER.
        val foreignId = server.state.value.planets.first { it.ownerId != seed.player.id }.id
        val ownerErr = assertFailsWith<GameException> {
            transport.startResearch("BASIC_SCANNERS", foreignId)
        }
        assertEquals(GameErrorCode.NOT_OWNER, ownerErr.code)

        // Запуск со склада богатой выбранной планеты списывает ровно с неё и сохраняет sourcePlanetId.
        val started = transport.startResearch("BASIC_SCANNERS", "planet_helios")
        assertEquals("BASIC_SCANNERS", started.techTree.research?.techId)
        assertEquals("planet_helios", started.techTree.research?.sourcePlanetId)
        assertEquals(880.0, started.planet("planet_helios")!!.resources.gas, 1e-6)
        assertEquals(20.0, started.planet("planet_poor_colony")!!.resources.gas, 1e-6)
    }

    @Test
    fun productionTechEffectsBoostOnlyMatchingResource() = runTest {
        val seed = twoColonySeed()
        val planet = seed.planet("planet_helios")!!
        val baseRate = Economy.productionPerSecond(planet, seed.player.faction, seed.balanceConfig, TechTreeState())

        val mtlTree = TechTreeState(seed = 1L, completed = setOf("MTL_REFINING"))
        val mtlRate = Economy.productionPerSecond(planet, seed.player.faction, seed.balanceConfig, mtlTree)
        assertEquals(baseRate.metal * 1.1, mtlRate.metal, 1e-9)
        assertEquals(baseRate.gas, mtlRate.gas, 1e-9)
        assertEquals(baseRate.crystals, mtlRate.crystals, 1e-9)

        val gasTree = TechTreeState(seed = 1L, completed = setOf("GAS_EXTRACTION"))
        val gasRate = Economy.productionPerSecond(planet, seed.player.faction, seed.balanceConfig, gasTree)
        assertEquals(baseRate.metal, gasRate.metal, 1e-9)
        assertEquals(baseRate.gas * 1.1, gasRate.gas, 1e-9)
        assertEquals(baseRate.crystals, gasRate.crystals, 1e-9)

        val cryTree = TechTreeState(seed = 1L, completed = setOf("CRYSTAL_RESONANCE"))
        val cryRate = Economy.productionPerSecond(planet, seed.player.faction, seed.balanceConfig, cryTree)
        assertEquals(baseRate.metal, cryRate.metal, 1e-9)
        assertEquals(baseRate.gas, cryRate.gas, 1e-9)
        assertEquals(baseRate.crystals * 1.1, cryRate.crystals, 1e-9)

        // GameState.empireProductionPerSecond и реальный advance на сервере используют те же множители.
        val stateWithMtl = seed.copy(techTree = mtlTree)
        val empireRate = stateWithMtl.empireProductionPerSecond()
        assertEquals(baseRate.metal * 1.1, empireRate.metal, 1e-9)
        assertEquals(baseRate.gas, empireRate.gas, 1e-9)

        var serverNow = now
        val baseServer = LocalAuthoritativeServer(clock = { serverNow }, seed = seed)
        val mtlServer = LocalAuthoritativeServer(clock = { serverNow }, seed = stateWithMtl)
        serverNow += 60_000L
        val afterBase = baseServer.getPlayerState().planet("planet_helios")!!.resources
        val afterMtl = mtlServer.getPlayerState().planet("planet_helios")!!.resources
        assertTrue(afterMtl.metal - 1_000.0 > (afterBase.metal - 1_000.0) * 1.09)
        assertEquals(afterBase.gas, afterMtl.gas, 1e-6)
        assertEquals(afterBase.crystals, afterMtl.crystals, 1e-6)
    }

    @Test
    fun buildSpeedTechEffectShortensConstructionAndDefenseQueue() = runTest {
        val baseDuration = Economy.upgradeDurationSeconds(BuildingType.METAL_MINE, 3, 5, 3, TechTreeState())
        val rapidTree = TechTreeState(seed = 1L, completed = setOf("RAPID_CONSTRUCTION"))
        val rapidDuration = Economy.upgradeDurationSeconds(BuildingType.METAL_MINE, 3, 5, 3, rapidTree)
        assertTrue(rapidDuration < baseDuration)

        val baseDefense = Economy.orbitalDefenseBuildSeconds(2, 5, TechTreeState())
        val rapidDefense = Economy.orbitalDefenseBuildSeconds(2, 5, rapidTree)
        assertTrue(rapidDefense < baseDefense)

        val baseServer = LocalAuthoritativeServer(clock = { now }, seed = twoColonySeed())
        val rapidServer = LocalAuthoritativeServer(
            clock = { now },
            seed = twoColonySeed(completed = setOf("RAPID_CONSTRUCTION")),
        )
        val baseEnd = baseServer.startUpgrade("planet_helios", 6, BuildingType.STORAGE)
            .planet("planet_helios")!!.slot(6)!!.upgradeCompletesAt!!
        val rapidEnd = rapidServer.startUpgrade("planet_helios", 6, BuildingType.STORAGE)
            .planet("planet_helios")!!.slot(6)!!.upgradeCompletesAt!!
        assertTrue(rapidEnd < baseEnd)
    }

    @Test
    fun flightSpeedTechEffectShortensTravelAndStacksWithFactionTech() = runTest {
        val ships = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2)
        val plasmaTree = TechTreeState(seed = 1L, completed = setOf("PLASMA_DRIVES"))
        val kryosDoubleTree = TechTreeState(seed = 1L, completed = setOf("PLASMA_DRIVES", "KRYOS_PROPULSION"))

        val baseSec = Economy.travelSeconds(120.0, ships, Faction.KRYOS, BalanceConfig.default(), TechTreeState())
        val plasmaSec = Economy.travelSeconds(120.0, ships, Faction.KRYOS, BalanceConfig.default(), plasmaTree)
        val stackedSec = Economy.travelSeconds(120.0, ships, Faction.KRYOS, BalanceConfig.default(), kryosDoubleTree)
        assertTrue(plasmaSec < baseSec)
        assertTrue(stackedSec < plasmaSec)

        // FleetLoadout.transportRunTimings и реальный launchFleet на сервере учитывают FLIGHT_SPEED.
        val seed = twoColonySeed()
        val target = seed.planets.first { it.ownerId != seed.player.id }
        val baseTimings = FleetLoadout.transportRunTimings(seed, "planet_helios", target.id, ships)!!
        val fastSeed = seed.copy(techTree = plasmaTree)
        val fastTimings = FleetLoadout.transportRunTimings(fastSeed, "planet_helios", target.id, ships)!!
        assertTrue(fastTimings.outboundMs < baseTimings.outboundMs)

        val baseServer = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val fastServer = LocalAuthoritativeServer(clock = { now }, seed = fastSeed)
        val req = LaunchFleetRequest(
            originPlanetId = "planet_helios",
            targetPlanetId = target.id,
            missionType = MissionType.SPY,
            ships = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 1),
        )
        // Используем TRANSPORT на далёкую планету, чтобы не упираться в потолок maxAnomalyTravelSeconds.
        val deployReq = LaunchFleetRequest(
            originPlanetId = "planet_helios",
            targetPlanetId = "planet_poor_colony",
            missionType = MissionType.TRANSPORT,
            ships = ships,
        )
        val farSystem = StarSystem(id = "sys_far", name = "Far", x = 200.0, y = 200.0)
        val farPlanet = Planet(
            id = "planet_far",
            systemId = "sys_far",
            ownerId = seed.player.id,
            name = "Far Colony",
            biome = Biome.BARREN,
            orbit = 2,
        )
        val farBase = seed.copy(systems = seed.systems + farSystem, planets = seed.planets + farPlanet)
        val farFast = farBase.copy(techTree = plasmaTree)
        val arrivalBase = LocalAuthoritativeServer(clock = { now }, seed = farBase)
            .launchFleet(deployReq.copy(targetPlanetId = "planet_far")).fleets.first().arrivalTime
        val arrivalFast = LocalAuthoritativeServer(clock = { now }, seed = farFast)
            .launchFleet(deployReq.copy(targetPlanetId = "planet_far")).fleets.first().arrivalTime
        assertTrue(arrivalFast < arrivalBase)
        assertTrue(baseServer.launchFleet(req).fleets.isNotEmpty())
        assertTrue(fastServer.launchFleet(req).fleets.isNotEmpty())
    }

    @Test
    fun defenseTechEffectReinforcesCombatAndRaidDefenseDeterministically() {
        val seed = twoColonySeed()
        val colony = seed.planet("planet_poor_colony")!!
        val baseDef = RaidResolver.defenseOf(colony, allyBonus = 0, techTree = TechTreeState())
        val reinforcedTree = TechTreeState(seed = 1L, completed = setOf("REINFORCED_HULLS"))
        val stackedTree = TechTreeState(seed = 1L, completed = setOf("REINFORCED_HULLS", "AEGIS_SHIELDS"))
        val reinforcedDef = RaidResolver.defenseOf(colony, allyBonus = 0, techTree = reinforcedTree)
        val stackedDef = RaidResolver.defenseOf(colony, allyBonus = 0, techTree = stackedTree)
        assertTrue(reinforcedDef.total > baseDef.total)
        assertTrue(stackedDef.total > reinforcedDef.total)

        // В CombatEngine DEFENSE увеличивает прочность и снижает потери при том же seed.
        val engine = CombatEngine()
        val defenderPlanet = Planet(
            id = "planet_target",
            systemId = "sys_1",
            ownerId = "enemy",
            name = "Bastion",
            biome = Biome.VOLCANIC,
            slots = listOf(BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID, type = BuildingType.ORBITAL_DEFENSE, level = 2)),
            stationedFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 8),
        )
        val attackerShips = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 10)
        val resBase = engine.resolve(
            BattleSetup(
                planet = defenderPlanet,
                attacker = BattleForce(
                    playerId = "p1",
                    faction = Faction.AEGIS,
                    ships = attackerShips,
                    defenseMultiplier = 1.0,
                ),
                defenderPlayerId = "enemy",
                defenderFaction = Faction.KRYOS,
                seed = 12345L,
            )
        )
        val resBuffed = engine.resolve(
            BattleSetup(
                planet = defenderPlanet,
                attacker = BattleForce(
                    playerId = "p1",
                    faction = Faction.AEGIS,
                    ships = attackerShips,
                    defenseMultiplier = TechTree.defenseMultiplier(stackedTree),
                ),
                defenderPlayerId = "enemy",
                defenderFaction = Faction.KRYOS,
                seed = 12345L,
            )
        )
        val baseSurvivors = resBase.report.survivingAttackerShips.values.sum()
        val buffedSurvivors = resBuffed.report.survivingAttackerShips.values.sum()
        assertTrue(buffedSurvivors >= baseSurvivors)
        assertTrue(
            resBuffed.report.defenderLosses.totalUnits >= resBase.report.defenderLosses.totalUnits
        )
    }

    @Test
    fun scannerRangeTechEffectExtendsScanRadiusAndRevealsDistantAnomalies() = runTest {
        val baseRadius = Economy.scanRadiusUnits(1, BalanceConfig.default(), TechTreeState())
        val basicTree = TechTreeState(seed = 1L, completed = setOf("BASIC_SCANNERS"))
        val stackedTree = TechTreeState(seed = 1L, completed = setOf("BASIC_SCANNERS", "VESPERA_SCANNERS"))
        val basicRadius = Economy.scanRadiusUnits(1, BalanceConfig.default(), basicTree)
        val stackedRadius = Economy.scanRadiusUnits(1, BalanceConfig.default(), stackedTree)
        assertEquals(baseRadius * 1.1, basicRadius, 1e-9)
        assertEquals(baseRadius * 1.2, stackedRadius, 1e-9)

        // Аномалия в соседней системе на расстоянии строго между baseRadius и basicRadius:
        // без технологии скрыта, с BASIC_SCANNERS — видна клиенту.
        val seed = twoColonySeed()
        val homeSystem = seed.system("system_sol")!!
        val borderSystem = StarSystem(
            id = "sys_border",
            name = "Border",
            x = homeSystem.x + baseRadius + 0.5,
            y = homeSystem.y,
        )
        val distantAnomaly = SpaceAnomaly(
            id = "anom_border",
            systemId = borderSystem.id,
            type = AnomalyType.ASTEROID_CACHE,
            expiresAt = now + 3_600_000L,
        )
        val baseState = seed.copy(
            systems = seed.systems + borderSystem,
            anomalies = listOf(distantAnomaly),
        )
        val baseServer = LocalAuthoritativeServer(clock = { now }, seed = baseState)
        assertFalse(baseServer.state.value.anomalies.any { it.id == distantAnomaly.id })

        val techServer = LocalAuthoritativeServer(
            clock = { now },
            seed = baseState.copy(techTree = basicTree),
        )
        assertTrue(techServer.state.value.anomalies.any { it.id == distantAnomaly.id })

        // NONE-ветка не даёт никаких бонусов.
        assertEquals(1.0, TechTree.productionMultiplier(TechTreeState()), 1e-9)
        assertEquals(0.0, TechTree.buildSpeedBonus(TechTreeState()), 1e-9)
        assertEquals(0.0, TechTree.flightSpeedBonus(TechTreeState()), 1e-9)
        assertEquals(0.0, TechTree.defenseBonus(TechTreeState()), 1e-9)
        assertEquals(0.0, TechTree.scannerRangeBonus(TechTreeState()), 1e-9)
    }
}
