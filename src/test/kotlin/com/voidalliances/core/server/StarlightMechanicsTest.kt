package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.FleetPreset
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionRules
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipModelTiers
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.LaunchFleetsRequest
import com.voidalliances.core.ota.OtaCacheSnapshot
import com.voidalliances.core.ota.OtaStartup
import com.voidalliances.core.ota.OtaStartupPlan
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Тесты пакета «Starlight»: флагман по тирам, ангар, пресеты флотов,
 * спавн событий, сканер, живой баланс и старт OTA.
 */
class StarlightMechanicsTest {

    private var now: Long = 1_700_000_000_000L

    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val carrierMk2 = ShipType(ShipClass.CARRIER, ShipTier.MK2)

    private fun seed(anomalies: Boolean = false): GameState {
        val base = GameStateSeed.newGame(now)
        return if (anomalies) base else base.copy(anomalies = emptyList())
    }

    private fun server(
        state: GameState = seed(),
        config: BalanceConfig = BalanceConfig.default()
    ) = LocalAuthoritativeServer(clock = { now }, seed = state, balanceConfig = config)

    /** Прокручивает сервер до [target], чтобы сработали таймеры миссий. */
    private suspend fun advanceTo(game: LocalAuthoritativeServer, target: Long) {
        while (now < target) {
            now = minOf(target, now + 300_000L)
            game.getPlayerState()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 1. Вместимость ангара по тирам и заглушки моделей
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `flagship name is persisted, validated and defaults safely for old saves`() = runTest {
        val game = server()
        assertEquals("", game.state.value.player.flagshipName)

        val renamed = game.renameFlagship("  Аврора  ")
        assertEquals("Аврора", renamed.player.flagshipName)

        val blank = assertFailsWithGameException { game.renameFlagship("  ") }
        assertEquals(GameErrorCode.INVALID_REQUEST, blank.code)

        // Старый JSON без нового поля должен читаться с безопасным дефолтом.
        val restored = Json.decodeFromString<PlayerProfile>(
            """{"id":"p1","nickname":"Pilot","faction":"AEGIS"}""",
        )
        assertEquals("", restored.flagshipName)
    }

    @Test
    fun `flagship hangar capacity grows with tier`() {
        val mk1 = FlagshipHangar.capacitySlots(ShipTier.MK1)
        val mk2 = FlagshipHangar.capacitySlots(ShipTier.MK2)
        val mk3 = FlagshipHangar.capacitySlots(ShipTier.MK3)
        assertTrue(mk1 < mk2, "MK2 должен вмещать больше MK1: $mk1 / $mk2")
        assertTrue(mk2 < mk3, "MK3 должен вмещать больше MK2: $mk2 / $mk3")

        // Те же правила доступны из баланса.
        val rules = BalanceConfig.default().flagship
        assertEquals(mk1, rules.capacitySlots(ShipTier.MK1))
        assertEquals(mk3, rules.capacitySlots(ShipTier.MK3))
    }

    @Test
    fun `hangar slot cost depends on class and tier and blocks cargo`() {
        assertEquals(1, FlagshipHangar.slotCost(interceptor))
        assertEquals(2, FlagshipHangar.slotCost(fighter))
        assertEquals(4, FlagshipHangar.slotCost(ShipType(ShipClass.FIGHTER, ShipTier.MK2)))
        assertEquals(6, FlagshipHangar.slotCost(ShipType(ShipClass.FIGHTER, ShipTier.MK3)))
        // Транспорт и второй авианосец в ангар не грузятся.
        assertTrue(!FlagshipHangar.isHangarCapable(cargo))
        assertTrue(!FlagshipHangar.isHangarCapable(carrier))
        assertNotNull(FlagshipHangar.validateLoad(ShipTier.MK1, mapOf(cargo to 1)))
        assertNotNull(FlagshipHangar.validateLoad(ShipTier.MK1, mapOf(carrier to 1)))

        // 4 истребителя MK1 = 8 слотов — ровно вместимость MK1.
        assertNull(FlagshipHangar.validateLoad(ShipTier.MK1, mapOf(fighter to 4)))
        assertNotNull(FlagshipHangar.validateLoad(ShipTier.MK1, mapOf(fighter to 5)))
        // На MK3 те же 4 истребителя помещаются с запасом.
        assertNull(FlagshipHangar.validateLoad(ShipTier.MK3, mapOf(fighter to 4)))
    }

    @Test
    fun `mk2 and mk3 models fall back to mk1 stub`() {
        val available = setOf("fighter_mk1", "carrier_mk1")
        assertEquals("fighter_mk1", ShipModelTiers.resolveModelId(ShipClass.FIGHTER, ShipTier.MK1, available))
        assertEquals("fighter_mk1", ShipModelTiers.resolveModelId(ShipClass.FIGHTER, ShipTier.MK2, available))
        assertEquals("fighter_mk1", ShipModelTiers.resolveModelId(ShipClass.FIGHTER, ShipTier.MK3, available))
        assertEquals(listOf(ShipTier.MK3, ShipTier.MK2, ShipTier.MK1), ShipModelTiers.fallbackChain(ShipTier.MK3))
        assertTrue(ShipModelTiers.hasDedicatedModel(ShipTier.MK1))
        assertTrue(!ShipModelTiers.hasDedicatedModel(ShipTier.MK3))

        // Когда появится ассет MK2, он подхватится без правок логики.
        assertEquals(
            "fighter_mk2",
            ShipModelTiers.resolveModelId(ShipClass.FIGHTER, ShipTier.MK2, available + "fighter_mk2")
        )
    }

    // ---------------------------------------------------------------------------------------------
    // 2. Флагман в бою: крупная модель и увеличенная дистанция
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `maneuvers keep calm orbital spread without extreme rotation`() {
        val target = Planet(
            id = "planet_calm_orbit",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Calm Orbit",
            biome = Biome.DESERT,
            stationedFleet = mapOf(fighter to 2)
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = target,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.AEGIS,
                    ships = mapOf(fighter to 2, carrier to 1)
                ),
                defenderPlayerId = "player_rival",
                defenderFaction = Faction.XYLAR,
                seed = 7L
            )
        )
        val maneuvers = resolution.report.events.filterIsInstance<SquadManeuver>()
        // Разброс по Z не должен быть чрезмерным (спокойная орбита).
        maneuvers.forEach { m ->
            val zValues = m.trajectoryControlPoints.map { it.z }
            val zSpread = zValues.maxOrNull()!! - zValues.minOrNull()!!
            assertTrue(zSpread <= 200.0, "Слишком большой разброс по Z (быстрое вращение): $zSpread")
        }
    }

    @Test
    fun `defender flagship keeps increased distance behind the line`() {
        val target = Planet(
            id = "planet_distance_check_def",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Distance Check Def",
            biome = Biome.DESERT,
            stationedFleet = mapOf(fighter to 1, carrier to 1)
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = target,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.AEGIS,
                    ships = mapOf(fighter to 2)
                ),
                defenderPlayerId = "player_rival",
                defenderFaction = Faction.XYLAR,
                seed = 4242L
            )
        )
        val maneuvers = resolution.report.events.filterIsInstance<SquadManeuver>()
        val defenderFlagship = maneuvers.single { it.flagship && it.side == BattleSide.DEFENDER }
        val flagshipDepth = abs(defenderFlagship.trajectoryControlPoints.last().x)
        val fighterDepth = maneuvers
            .filter { it.side == BattleSide.DEFENDER && it.shipType?.hull == ShipClass.FIGHTER }
            .maxOf { abs(it.trajectoryControlPoints.last().x) }
        assertTrue(flagshipDepth >= 420.0, "Флагман защитника должен стоять в тылу: $flagshipDepth")
        assertTrue(flagshipDepth > fighterDepth + 150.0)
    }

    @Test
    fun `flagship keeps increased distance behind the line`() {
        val target = Planet(
            id = "planet_distance_check",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Distance Check",
            biome = Biome.DESERT,
            stationedFleet = mapOf(fighter to 1)
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = target,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.AEGIS,
                    ships = mapOf(fighter to 4, carrier to 1)
                ),
                defenderPlayerId = "player_rival",
                defenderFaction = Faction.XYLAR,
                seed = 4242L
            )
        )
        val maneuvers = resolution.report.events.filterIsInstance<SquadManeuver>()
        val flagship = maneuvers.single { it.flagship }
        val flagshipDepth = abs(flagship.trajectoryControlPoints.last().x)
        val fighterDepth = maneuvers
            .filter { it.side == BattleSide.ATTACKER && it.shipType?.hull == ShipClass.FIGHTER }
            .maxOf { abs(it.trajectoryControlPoints.last().x) }
        assertTrue(flagshipDepth >= 420.0, "Флагман должен стоять дальше от зоны боя: $flagshipDepth")
        assertTrue(flagshipDepth > fighterDepth + 150.0)
    }

    // ---------------------------------------------------------------------------------------------
    // 3. Ангар на сервере: погрузка/выгрузка, запрет транспорта
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `loading hangar moves escorts off the planet and unload returns them`() = runTest {
        val game = server()
        val before = game.getPlayerState().planet("planet_helios")!!
        assertEquals(2, before.stationedFleet[fighter])

        val loaded = game.loadFlagship(
            "planet_helios",
            carrier,
            mapOf(fighter to 2, interceptor to 2)
        )
        val planet = loaded.planet("planet_helios")!!
        assertNull(planet.stationedFleet[fighter], "Погруженные истребители списываются с планеты")
        assertEquals(2, planet.stationedFleet[interceptor])
        val load = loaded.flagshipLoads.single()
        assertEquals(6, load.usedSlots)
        assertEquals(8, load.capacitySlots)

        val unloaded = game.unloadFlagship("planet_helios", carrier)
        val restored = unloaded.planet("planet_helios")!!
        assertEquals(2, restored.stationedFleet[fighter])
        assertEquals(4, restored.stationedFleet[interceptor])
        assertTrue(unloaded.flagshipLoads.isEmpty())
    }

    @Test
    fun `server rejects cargo and overflow in the flagship hangar`() = runTest {
        val game = server()
        val cargoError = assertFailsWithGameException {
            game.loadFlagship("planet_helios", carrier, mapOf(cargo to 1))
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, cargoError.code)

        // 5 истребителей = 10 слотов при вместимости MK1 = 8.
        val overflow = assertFailsWithGameException {
            game.loadFlagship("planet_helios", carrier, mapOf(fighter to 5))
        }
        assertTrue(overflow.message!!.contains("Ангар"))
    }

    @Test
    fun `flagship relocation keeps escorts and troops onboard without orbit procedure`() = runTest {
        val base = seed()
        val home = base.planet("planet_helios")!!
        val second = home.copy(
            id = "planet_second",
            name = "Second Base",
            orbit = 4,
            resources = Resources(metal = 100.0),
            garrison = emptyMap(),
            stationedFleet = emptyMap()
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + second)
        )

        // Эскорт физически лежит в ангаре флагмана, а не на орбите.
        val loaded = game.loadFlagship("planet_helios", carrier, mapOf(fighter to 2))
        assertEquals(2, loaded.flagshipLoads.single().escorts.values.sum())
        assertNull(loaded.planet("planet_helios")!!.stationedFleet[fighter])
        val orbit = loaded.planet("planet_helios")!!
        val troops = minOf(orbit.garrison[TroopType.INFANTRY] ?: 0, 5)
        assertTrue(troops > 0)

        // Сервер сам забирает ангар в миссию: выгружать его перед стартом не нужно.
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_second",
                missionType = MissionType.DEPLOY,
                ships = mapOf(carrier to 1),
                troops = mapOf(TroopType.INFANTRY to troops)
            )
        )
        val mission = launched.fleets.single()
        assertEquals(MissionType.DEPLOY, mission.missionType)
        assertEquals("planet_second", mission.targetPlanetId)
        assertEquals(1, mission.ships[carrier])
        assertEquals(2, mission.ships[fighter])
        assertEquals(troops, mission.troops[TroopType.INFANTRY])

        // С орбиты и из старого ангара списано ровно переброшенное.
        val originAfter = launched.planet("planet_helios")!!
        assertNull(originAfter.stationedFleet[carrier])
        assertNull(originAfter.stationedFleet[fighter])
        assertTrue(launched.flagshipLoads.isEmpty())
        assertEquals((orbit.garrison[TroopType.INFANTRY] ?: 0) - troops, originAfter.garrison[TroopType.INFANTRY] ?: 0)

        // По прибытии — сразу орбита цели, без орбитальной процедуры и выгрузки.
        advanceTo(game, mission.arrivalTime)
        val arrived = game.getPlayerState()
        assertTrue(arrived.fleets.isEmpty())
        val target = arrived.planet("planet_second")!!
        assertEquals(1, target.stationedFleet[carrier])
        assertNull(target.stationedFleet[fighter], "Эскорт остаётся в ангаре, а не на орбите")
        assertEquals(troops, target.garrison[TroopType.INFANTRY] ?: 0)
        val targetLoad = arrived.flagshipLoads.single()
        assertEquals("planet_second", targetLoad.planetId)
        assertEquals(2, targetLoad.escorts[fighter])
        assertEquals(troops, targetLoad.troops[TroopType.INFANTRY])
    }

    // ---------------------------------------------------------------------------------------------
    // 4. Транспорт — отдельный юнит, десант высаживается только после победы в космосе
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `cancel mission returns fleet troops and cargo`() = runTest {
        val base = seed()
        val home = base.planet("planet_helios")!!
        val second = home.copy(
            id = "planet_second",
            name = "Second Base",
            orbit = 4,
            resources = Resources(metal = 100.0),
            garrison = emptyMap(),
            stationedFleet = emptyMap()
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + second)
        )
        val originBefore = game.state.value.planet("planet_helios")!!
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_second",
                missionType = MissionType.TRANSPORT,
                ships = mapOf(carrier to 1, cargo to 1),
                troops = mapOf(TroopType.INFANTRY to 5),
                cargo = Resources(metal = 100.0)
            )
        )
        val mission = launched.fleets.single()
        val cancelled = game.cancelMission(mission.missionId)
        assertTrue(cancelled.fleets.isEmpty())
        val restored = cancelled.planet("planet_helios")!!
        assertEquals(1, restored.stationedFleet[carrier])
        assertEquals(1, restored.stationedFleet[cargo])
        assertEquals(originBefore.garrison[TroopType.INFANTRY], restored.garrison[TroopType.INFANTRY])
        assertEquals(originBefore.resources.metal, restored.resources.metal)
    }

    @Test
    fun `transport flies as a separate mission with its own timer`() = runTest {
        val base = seed()
        val home = base.planet("planet_helios")!!
        val second = home.copy(
            id = "planet_second",
            name = "Second Base",
            orbit = 4,
            resources = Resources(metal = 100.0),
            garrison = emptyMap(),
            stationedFleet = emptyMap()
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + second)
        )

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_second",
                missionType = MissionType.TRANSPORT,
                ships = mapOf(cargo to 1),
                cargo = Resources(metal = 100.0)
            )
        )
        val mission = launched.fleets.single()
        assertEquals(MissionType.TRANSPORT, mission.missionType)
        assertEquals(1, mission.ships[cargo])
        // У транспорта собственный таймер и отдельная миссия, а не слот ангара.
        assertTrue(mission.arrivalTime > mission.departureTime)
        assertTrue(launched.flagshipLoads.isEmpty())
        assertTrue(!FlagshipHangar.isHangarCapable(cargo))
    }

    @Test
    fun `transport run timings cover both legs and orbital unload`() {
        val base = seed()
        val home = base.planet("planet_helios")!!
        val second = home.copy(
            id = "planet_second",
            name = "Second Base",
            orbit = 4,
            resources = Resources(metal = 100.0),
            garrison = emptyMap(),
            stationedFleet = emptyMap()
        )
        val state = base.copy(planets = base.planets + second)
        val fleet = mapOf(cargo to 1)

        val timings = FleetLoadout.transportRunTimings(
            state = state,
            originPlanetId = "planet_helios",
            targetPlanetId = "planet_second",
            ships = fleet,
        )
        assertNotNull(timings)
        // Разгрузка — та же орбитальная процедура, что у серверной TRANSPORT-миссии.
        assertEquals(state.balanceConfig.missions.transportOrbitMs, timings.orbitMs)
        assertEquals(timings.outboundMs, timings.returnMs)
        assertEquals(timings.outboundMs * 2 + timings.orbitMs, timings.fullCycleMs)
        assertTrue(timings.outboundMs > 0L)

        // Перелёт считается по тем же дистанции, составу и балансу, что на сервере.
        val from = state.system(home.systemId)!!
        val to = state.system(second.systemId)!!
        val distance = Economy.distanceUnits(
            from = from,
            originCoords = state.planetLocalCoords(home),
            to = to,
            targetCoords = state.planetLocalCoords(second),
        )
        val expected = Economy.travelSeconds(distance, fleet, state.player.faction, state.balanceConfig) * 1000L
        assertEquals(expected, timings.outboundMs)

        // Одинаковая планета или пустой состав — рейса нет, прогноза тоже.
        assertNull(FleetLoadout.transportRunTimings(state, "planet_helios", "planet_helios", fleet))
        assertNull(FleetLoadout.transportRunTimings(state, "planet_helios", "planet_second", emptyMap()))
    }

    @Test
    fun `ground assault does not start when space battle is lost`() {
        val target = Planet(
            id = "planet_strong_defense",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Strong Defense",
            biome = Biome.TERRAN,
            stationedFleet = mapOf(fighter to 40),
            garrison = mapOf(TroopType.INFANTRY to 10)
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = target,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.AEGIS,
                    ships = mapOf(fighter to 1, carrier to 1),
                    troops = mapOf(TroopType.INFANTRY to 20)
                ),
                defenderPlayerId = "player_rival",
                defenderFaction = Faction.XYLAR,
                seed = 9L
            )
        )
        assertTrue(!resolution.report.isPlanetCaptured)
        assertEquals(0, resolution.report.groundRounds, "Без победы на орбите десант не высаживается")
        // Транспорт с десантом не вылетает на высадку: наземных потерь нет,
        // десант просто не высаживался (в отчёте нет выживших в наземной фазе).
        assertTrue(resolution.report.attackerLosses.troops.isEmpty())
        assertTrue(resolution.report.survivingAttackerTroops.isEmpty())
    }

    // ---------------------------------------------------------------------------------------------
    // 5. Готовые флоты: отправка 2+ флотов одним действием
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `two ready fleets launch as two separate missions`() = runTest {
        val base = seed()
        val helios = base.planet("planet_helios")!!
        val rich = helios.copy(
            stationedFleet = mapOf(
                carrier.blueprint to 2,
                fighter.blueprint to 4,
                cargo.blueprint to 1
            )
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets.map { if (it.id == helios.id) rich else it })
        )

        val first = FleetPreset.of("Alpha", "planet_helios", carrier, mapOf(fighter to 2))
        val second = FleetPreset.of("Beta", "planet_helios", carrier, mapOf(fighter to 2), now = 1L)
        game.saveFleetPreset(first)
        val withPresets = game.saveFleetPreset(second)
        assertEquals(2, withPresets.fleetPresets.size)

        val launched = game.launchFleets(
            LaunchFleetsRequest(
                presetIds = listOf(first.id, second.id),
                targetPlanetId = "planet_kepler",
                missionType = MissionType.ATTACK
            )
        )
        assertEquals(2, launched.fleets.size)
        assertEquals(2, launched.fleets.map { it.missionId }.distinct().size)
        assertTrue(launched.fleets.all { it.missionType == MissionType.ATTACK })
        assertTrue(launched.fleets.all { it.ships[carrier] == 1 })
    }

    @Test
    fun `preset without flagship or with cargo is rejected`() = runTest {
        val game = server()
        val noFlagship = FleetPreset.of("NoFlag", "planet_helios", fighter, mapOf(fighter to 1))
        val error = assertFailsWithGameException { game.saveFleetPreset(noFlagship) }
        assertEquals(GameErrorCode.INVALID_REQUEST, error.code)

        val withCargo = FleetPreset.of("Cargo", "planet_helios", carrier, mapOf(cargo to 1))
        val cargoError = assertFailsWithGameException { game.saveFleetPreset(withCargo) }
        assertEquals(GameErrorCode.INVALID_REQUEST, cargoError.code)
    }

    // ---------------------------------------------------------------------------------------------
    // 6. События: текущая система, разброс и лимит 5
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `events spawn in the requested system and stop at five`() = runTest {
        val game = server()
        val maxEvents = BalanceConfig.default().events.maxActivePerSystem
        assertEquals(2, maxEvents)
        // Родная система видна целиком (внешние системы фильтруются радиусом
        // сканера), поэтому проверяем привязку и разброс на ней.
        repeat(maxEvents) {
            game.adminSpawnAnomaly("system_sol", AnomalyType.ASTEROID_CACHE)
        }
        val state = game.getPlayerState()
        val kepler = state.anomalies.filter { it.systemId == "system_sol" }
        assertEquals(maxEvents, kepler.size)
        assertTrue(state.anomalies.all { it.systemId == "system_sol" })

        // Точки разнесены: ни одна пара не стоит в одной позиции.
        val spots = kepler.map { it.orbit to Math.round(it.angleRad * 1000.0) }
        assertEquals(maxEvents, spots.distinct().size)

        val overflow = assertFailsWithGameException {
            game.adminSpawnAnomaly("system_sol", AnomalyType.ASTEROID_CACHE)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, overflow.code)
        assertTrue(overflow.message!!.contains("лимит"))
    }

    @Test
    fun `scanner search finds an event and respects cooldown`() = runTest {
        val base = seed()
        val home = base.planet("planet_helios")!!
        val withScanner = home.copy(
            slots = home.slots + BuildingSlot(slotId = 13, type = BuildingType.SCANNER, level = 2)
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets.map { if (it.id == home.id) withScanner else it })
        )

        val scanned = game.scanForEvent("system_sol")
        val found = scanned.anomalies.filter { it.systemId == "system_sol" }
        assertEquals(1, found.size)
        assertTrue(scanned.eventScanCooldowns.containsKey("system_sol"))

        val again = assertFailsWithGameException { game.scanForEvent("system_sol") }
        assertEquals(GameErrorCode.INVALID_REQUEST, again.code)
        assertTrue(again.message!!.contains("перезаряжается"))

        // Кулдаун истёк — сканер снова работает.
        now += BalanceConfig.default().events.scannerCooldownMs + 1_000L
        val second = game.scanForEvent("system_sol")
        assertEquals(2, second.anomalies.count { it.systemId == "system_sol" })
    }

    @Test
    fun `passive events respect cooldown and per-system cap`() = runTest {
        val aggressive = BalanceConfig(
            events = BalanceConfig.EventRules(
                passiveCheckMs = 1_000L,
                passiveChance = 1.0,
                maxActivePerSystem = 2
            )
        )
        val game = server(config = aggressive)
        repeat(6) {
            now += 2_000L
            game.getPlayerState()
        }
        val state = game.getPlayerState()
        assertTrue(state.anomalies.isNotEmpty(), "Пассивный спавн должен срабатывать при chance=1")
        val perSystem = state.anomalies.groupBy { it.systemId }.mapValues { it.value.size }
        assertTrue(
            perSystem.values.all { it <= 2 },
            "Лимит событий на систему нарушен: $perSystem"
        )
        assertTrue(state.lastPassiveEventAt > 0L)
    }

    // ---------------------------------------------------------------------------------------------
    // 7. Живой баланс и старт OTA
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `balance can be applied exported and reset on a live server`() = runTest {
        val game = server()
        val custom = """
            {"missions":{"attackOrbitMs":12345,"spyOrbitMs":1000},
             "events":{"maxActivePerSystem":3},
             "production":{"metalMultiplier":2.5}}
        """.trimIndent()
        game.applyBalance(custom)
        val exported = game.exportBalance()
        assertTrue(exported.contains("12345"), "Экспорт должен содержать применённое значение")
        assertEquals(12_345L, game.balance().missions.attackOrbitMs)
        assertEquals(3, game.balance().events.maxActivePerSystem)
        assertEquals(2.5, game.balance().production.metalMultiplier, 1e-9)

        game.resetBalance()
        assertEquals(30_000L, game.balance().missions.attackOrbitMs)
        assertEquals(2, game.balance().events.maxActivePerSystem)
    }

    @Test
    fun `balance json keeps defaults for missing sections`() {
        val parsed = BalanceConfig.parseOrNull("""{"production":{"metalMultiplier":2.0}}""")
        assertNotNull(parsed)
        assertEquals(2.0, parsed.production.metalMultiplier, 1e-9)
        assertEquals(30_000L, parsed.missions.attackOrbitMs)
        assertEquals(8, parsed.flagship.mk1Slots)
        assertNull(BalanceConfig.parseOrNull("не json"))

        // Некорректные числа не ломают сервер: sanitized() возвращает безопасные.
        val weird = BalanceConfig(events = BalanceConfig.EventRules(passiveChance = 5.0, maxActivePerSystem = -3))
            .sanitized()
        assertEquals(1.0, weird.events.passiveChance, 1e-9)
        assertEquals(1, weird.events.maxActivePerSystem)
    }

    @Test
    fun `mission procedures keep dynamic GoFA duration`() {
        val config = BalanceConfig.default()
        // Бой/колонизация — 30 с, транспорт/аномалии — 20 с, разведка/переброска — 15 с.
        assertEquals(30_000L, config.missions.attackOrbitMs)
        assertEquals(15_000L, config.missions.spyOrbitMs)
        assertEquals(20_000L, config.missions.transportOrbitMs)
        assertEquals(15_000L, config.missions.deployOrbitMs)
        assertEquals(30_000L, config.missions.colonizeOrbitMs)
        assertEquals(20_000L, config.missions.anomalyOrbitMs)
        assertEquals(30_000L, MissionRules.orbitProcedureMs(MissionType.ATTACK, config))
        assertEquals(15_000L, MissionRules.orbitProcedureMs(MissionType.SPY, config))
        // Статичные дефолты без конфига совпадают с конфигом.
        assertEquals(30_000L, MissionRules.orbitProcedureMs(MissionType.ATTACK))
        assertEquals(15_000L, MissionRules.orbitProcedureMs(MissionType.SPY))
        val anomaly = FleetMission(
            missionId = "mission_anomaly_timing",
            ownerId = "player_local",
            originPlanetId = "planet_helios",
            missionType = MissionType.ATTACK,
            targetAnomalyId = "anomaly_timing",
            departureTime = 0L,
            arrivalTime = 60_000L
        )
        assertEquals(20_000L, MissionRules.orbitProcedureMs(anomaly, config))
    }

    @Test
    fun `ota startup enters fast with valid cache and falls back offline`() {
        val current = OtaCacheSnapshot(version = 7, declaredAssets = 10, validAssets = 10, apkVersion = 12)
        val manifest = com.voidalliances.core.ota.OtaManifest(
            version = 7,
            assets = (1..10).map {
                com.voidalliances.core.ota.OtaAsset(
                    path = "textures/p$it.png",
                    url = "https://example.com/p$it.png",
                    sha256 = "0".repeat(64),
                    size = 10
                )
            }
        )
        assertEquals(OtaStartupPlan.EnterNow, OtaStartup.plan(current, manifest, networkFailed = false))
        assertTrue(!OtaStartup.requiresLoadingScreen(OtaStartup.plan(current, manifest, false)))

        // Нет сети, но кэш валиден — входим на кэше, не сбрасывая его.
        val offline = OtaStartup.plan(current, null, networkFailed = true)
        assertEquals(OtaStartupPlan.EnterWithCachedAssets(7), offline)
        assertTrue(OtaStartup.survivesApkUpdate(current, newApkVersion = 13))

        // Неполный кэш → докачиваем только недостающее.
        val partial = OtaCacheSnapshot(version = 7, declaredAssets = 10, validAssets = 6)
        val plan = OtaStartup.plan(partial, manifest, networkFailed = false)
        assertEquals(OtaStartupPlan.Download(7, 4), plan)
        assertTrue(OtaStartup.requiresLoadingScreen(plan))

        // Новый манифест → качаем весь пакет.
        val newer = manifest.copy(version = 8)
        assertEquals(OtaStartupPlan.Download(8, 10), OtaStartup.plan(current, newer, false))

        // Ни сети, ни кэша → встроенные ассеты APK.
        assertEquals(
            OtaStartupPlan.EnterWithBundledAssets,
            OtaStartup.plan(OtaCacheSnapshot(), null, networkFailed = true)
        )
    }

    // ---------------------------------------------------------------------------------------------
    // 6. Апгрейд флагмана по разнице тиров и потолки уровней зданий
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `flagship upgrade charges only the tier difference and keeps the hangar`() = runTest {
        // Даём планете запас на оба шага MK1 → MK2 → MK3.
        val base = seed()
        val rich = base.copy(
            planets = base.planets.map {
                if (it.id == "planet_helios") {
                    it.copy(resources = Resources(metal = 30_000.0, gas = 15_000.0, crystals = 5_000.0))
                } else {
                    it
                }
            }
        )
        val game = server(rich)
        val loadedPlanet = game.loadFlagship("planet_helios", carrier, mapOf(fighter to 2))
            .planet("planet_helios")!!
        val expected = FlagshipUpgrade.cost(carrier, ShipTier.MK2)
        // [V71a] Разница по каталогу: цена MK2 (×3.0) минус цена MK1 (×1.0) = ×2.0 от 2400/1100/240.
        assertEquals(4_800.0, expected.metal, 1e-6)
        assertEquals(2_200.0, expected.gas, 1e-6)
        assertEquals(480.0, expected.crystals, 1e-6)

        val after = game.upgradeFlagship("planet_helios", carrier)
        val planet = after.planet("planet_helios")!!
        assertNull(planet.stationedFleet[carrier], "Старый MK1 заменяется, а не копится")
        assertEquals(1, planet.stationedFleet[carrierMk2])
        assertEquals(loadedPlanet.resources.metal - expected.metal, planet.resources.metal, 1e-6)
        assertEquals(loadedPlanet.resources.gas - expected.gas, planet.resources.gas, 1e-6)
        assertEquals(loadedPlanet.resources.crystals - expected.crystals, planet.resources.crystals, 1e-6)

        // Эскорт переехал в ангар нового тира; второй флагман не появился.
        val load = after.flagshipLoads.single()
        assertEquals(carrierMk2, load.flagship)
        assertEquals(2, load.escorts[fighter])
        assertEquals(1, FleetLoadout.empireFlagshipCount(after))

        val mk3 = game.upgradeFlagship("planet_helios", carrierMk2).planet("planet_helios")!!
        assertEquals(1, mk3.stationedFleet[ShipType(ShipClass.CARRIER, ShipTier.MK3)])
        assertNull(mk3.stationedFleet[carrierMk2])
    }

    @Test
    fun `flagship upgrade is blocked without stock, at max tier and in flight`() = runTest {
        val base = seed()
        val home = base.planet("planet_helios")!!

        val poor = server(
            base.copy(
                planets = base.planets.map {
                    if (it.id == home.id) it.copy(resources = Resources()) else it
                }
            )
        )
        val noStock = assertFailsWithGameException { poor.upgradeFlagship(home.id, carrier) }
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, noStock.code)
        assertTrue(noStock.message!!.contains("планеты"), "Подсказка про склад планеты: ${noStock.message}")

        val topTier = ShipType(ShipClass.CARRIER, ShipTier.MK3)
        val maxed = server(
            base.copy(
                planets = base.planets.map {
                    if (it.id == home.id) it.copy(stationedFleet = mapOf(topTier to 1)) else it
                }
            )
        )
        val maxedError = assertFailsWithGameException { maxed.upgradeFlagship(home.id, topTier) }
        assertEquals(GameErrorCode.MAX_LEVEL_REACHED, maxedError.code)

        // Флагман ушёл в переброску — на орбите его нет, апгрейд недоступен.
        val second = home.copy(
            id = "planet_second",
            name = "Second Base",
            orbit = 4,
            resources = Resources(metal = 100.0),
            garrison = emptyMap(),
            stationedFleet = emptyMap()
        )
        val flying = LocalAuthoritativeServer(clock = { now }, seed = base.copy(planets = base.planets + second))
        flying.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = second.id,
                missionType = MissionType.DEPLOY,
                ships = mapOf(carrier to 1)
            )
        )
        val inFlight = assertFailsWithGameException { flying.upgradeFlagship(home.id, carrier) }
        assertEquals(GameErrorCode.INVALID_REQUEST, inFlight.code)
        assertTrue(inFlight.message!!.contains("полёте"), "Понятная причина: ${inFlight.message}")
    }

    @Test
    fun `level caps come from balance and do not downgrade legacy saves`() = runTest {
        val defaults = BalanceConfig.default().levels
        assertEquals(15, defaults.maxHqLevel)
        assertEquals(12, defaults.maxBuildingLevel)
        assertEquals(15, defaults.maxLevelFor(BuildingType.HQ))
        assertEquals(12, defaults.maxLevelFor(BuildingType.METAL_MINE))

        val base = seed()
        val home = base.planet("planet_helios")!!
        // Старый сейв: штаб 16 при новом потолке 16 и здания не выше 3.
        val legacy = home.copy(
            slots = home.slots.map {
                when (it.type) {
                    BuildingType.HQ -> it.copy(level = 16)
                    else -> it
                }
            }
        )
        val config = BalanceConfig.default().copy(
            levels = BalanceConfig.LevelRules(maxHqLevel = 16, maxBuildingLevel = 3)
        )
        val game = server(base.copy(planets = base.planets.map { if (it.id == home.id) legacy else it }), config)

        val started = game.getPlayerState().planet(home.id)!!
        val hq = started.slots.first { it.type == BuildingType.HQ }
        assertEquals(16, hq.level, "Старый уровень не понижается")
        val hqError = assertFailsWithGameException { game.startUpgrade(home.id, hq.slotId, BuildingType.HQ) }
        assertEquals(GameErrorCode.MAX_LEVEL_REACHED, hqError.code)

        val mine = started.slots.first { it.type == BuildingType.METAL_MINE }
        val upgraded = game.startUpgrade(home.id, mine.slotId, BuildingType.METAL_MINE)
        val building = upgraded.planet(home.id)!!.slots.first { it.slotId == mine.slotId }
        now += Economy.upgradeDurationSeconds(BuildingType.METAL_MINE, mine.level, 16) * 1000L + 1_000L
        game.getPlayerState()
        val finished = game.getPlayerState().planet(home.id)!!.slots.first { it.slotId == mine.slotId }
        assertEquals(3, finished.level, "Последний разрешённый уровень: $building")

        val capError = assertFailsWithGameException {
            game.startUpgrade(home.id, mine.slotId, BuildingType.METAL_MINE)
        }
        assertEquals(GameErrorCode.MAX_LEVEL_REACHED, capError.code)
        assertTrue(capError.message!!.contains("3"), "Потолок в сообщении: ${capError.message}")
    }

    @Test
    fun `orbital defense build rejects exceeding cap while keeping legacy saves intact`() = runTest {
        val base = seed()
        val home = base.planet("planet_helios")!!
        val orbitalSlot = home.slots.firstOrNull { it.type == BuildingType.ORBITAL_DEFENSE }
            ?: home.slots.first { it.type == null }
        val richHome = home.copy(
            resources = Resources(metal = 500_000.0, gas = 250_000.0, crystals = 150_000.0),
            slots = home.slots.map {
                if (it.slotId == orbitalSlot.slotId) {
                    it.copy(type = BuildingType.ORBITAL_DEFENSE, level = 17)
                } else {
                    it
                }
            }
        )
        val legacyGame = server(
            base.copy(planets = base.planets.map { if (it.id == home.id) richHome else it })
        )
        val loaded = legacyGame.getPlayerState().planet(home.id)!!
            .slots.first { it.type == BuildingType.ORBITAL_DEFENSE }
        assertEquals(17, loaded.level, "Наследованный уровень орбитальной обороны выше 12 сохраняется")

        val legacyBlocked = assertFailsWithGameException {
            legacyGame.buildOrbitalDefense(home.id, 1)
        }
        assertEquals(GameErrorCode.MAX_LEVEL_REACHED, legacyBlocked.code)

        // При уровне 10 и потолке 12 допускается +1 и ещё +1 (или очередь до 12), но +5 сверх лимита запрещён.
        val nearCapHome = richHome.copy(
            slots = home.slots.map {
                if (it.slotId == orbitalSlot.slotId) {
                    it.copy(type = BuildingType.ORBITAL_DEFENSE, level = 10)
                } else {
                    it
                }
            }
        )
        val nearCapGame = server(
            base.copy(planets = base.planets.map { if (it.id == home.id) nearCapHome else it })
        )
        val ok = nearCapGame.buildOrbitalDefense(home.id, 1)
        assertEquals(1, ok.planet(home.id)!!.orbitalDefenseBuildQueue.sumOf { it.remainingCount })

        val overflow = assertFailsWithGameException {
            nearCapGame.buildOrbitalDefense(home.id, 5)
        }
        assertEquals(GameErrorCode.MAX_LEVEL_REACHED, overflow.code)
    }

    @Test
    fun `returning combat flagship restores surviving escorts and troops into FlagshipLoad with overflow to orbit`() = runTest {
        val base = seed()
        val home = base.planet("planet_helios")!!
        // MK1 carrier has 8 hangar slots; bomber = 3 slots, fighter = 2 slots, interceptor = 1 slot.
        // Returning with 2 bombers (6 slots) + 2 fighters (4 slots) -> 2 bombers + 1 fighter fit (8 slots),
        // and 1 overflow fighter goes to stationedFleet on orbit.
        val bomber = ShipType(ShipClass.BOMBER, ShipTier.MK1)
        val returningMission = FleetMission(
            missionId = "m_return_hangar",
            ownerId = base.player.id,
            originPlanetId = home.id,
            targetPlanetId = null,
            missionType = MissionType.ATTACK,
            ships = mapOf(carrier to 1, bomber to 2, fighter to 2),
            troops = mapOf(TroopType.INFANTRY to 3),
            departureTime = base.serverTimestamp,
            arrivalTime = base.serverTimestamp + 10_000L,
            status = MissionStatus.RETURNING,
            targetAnomalyId = "anom_test",
            targetName = "Пиратский патруль",
            targetSystemId = home.systemId,
        )
        val returningState = base.copy(
            planets = base.planets.map {
                if (it.id == home.id) it.copy(stationedFleet = emptyMap(), garrison = emptyMap()) else it
            },
            fleets = listOf(returningMission),
            flagshipLoads = emptyList(),
        )
        var testNow = base.serverTimestamp
        val game = LocalAuthoritativeServer(seed = returningState, clock = { testNow })

        testNow = base.serverTimestamp + 15_000L
        val landed = game.getPlayerState()
        assertTrue(landed.fleets.isEmpty(), "Возвращающаяся миссия должна завершиться")

        val load = landed.flagshipLoads.singleOrNull { it.planetId == home.id && it.flagship.id == carrier.id }
        assertNotNull(load, "Ангар флагмана должен восстановиться в FlagshipLoad после возврата")
        assertEquals(2, load.escorts[bomber], "2 бомбардировщика (6 слотов) возвращаются в ангар")
        assertEquals(1, load.escorts[fighter], "1 истребитель (2 слота) добирает ангар до 8/8")
        assertEquals(FlagshipHangar.capacitySlots(carrier.tier), FlagshipHangar.usedSlots(load.escorts))
        assertEquals(3, load.troops[TroopType.INFANTRY], "Выживший десант сохраняется в FlagshipLoad.troops")

        val homeAfter = landed.planet(home.id)!!
        assertEquals(1, homeAfter.stationedFleet[carrier], "Сам носитель встаёт на орбиту планеты")
        assertEquals(1, homeAfter.stationedFleet[fighter], "Не влезший в ангар 1 истребитель остаётся на орбите")
        assertNull(homeAfter.stationedFleet[bomber], "Погруженные в ангар бомбардировщики не дублируются на орбите")
        assertEquals(3, homeAfter.garrison[TroopType.INFANTRY], "Десант учитывается в гарнизоне планеты")
    }

    private suspend fun assertFailsWithGameException(block: suspend () -> Unit): GameException {
        try {
            block()
        } catch (error: GameException) {
            return error
        }
        fail("Ожидалась GameException, но операция завершилась успешно")
    }
}
