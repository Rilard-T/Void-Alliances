package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.combat.CombatantType
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.combat.WeaponFire
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class GoFaFleetAndTimersTest {

    private var now: Long = 1_700_000_000_000L

    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)

    private suspend fun assertFailsWithGameException(block: suspend () -> Unit): GameException {
        try {
            block()
        } catch (error: GameException) {
            return error
        }
        fail("Ожидалась GameException, но операция завершилась успешно")
    }

    @Test
    fun `troops require carrier and are rejected on cargo transport`() = runTest {
        val base = GameStateSeed.newGame(now)
        val second = base.planet("planet_helios")!!.copy(
            id = "planet_colony",
            name = "Colony",
            orbit = 4,
            stationedFleet = emptyMap(),
            garrison = emptyMap(),
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = base.copy(planets = base.planets + second))

        // Транспорт (CARGO) не перевозит десант.
        val err = assertFailsWithGameException {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = "planet_colony",
                    missionType = MissionType.DEPLOY,
                    ships = mapOf(cargo to 1),
                    troops = mapOf(TroopType.INFANTRY to 1),
                )
            )
        }
        assertEquals(GameErrorCode.TROOP_CAPACITY_EXCEEDED, err.code)

        // Зато переброска груза транспортом без десанта и без авианосца работает.
        val cargoRun = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_colony",
                missionType = MissionType.TRANSPORT,
                ships = mapOf(cargo to 1),
                cargo = Resources(metal = 400.0, gas = 200.0, crystals = 50.0),
            )
        )
        assertEquals(1, cargoRun.fleets.size)

        // Переброска десанта выполняется через авианосец (CARRIER).
        val troopRun = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_colony",
                missionType = MissionType.DEPLOY,
                ships = mapOf(carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 20),
            )
        )
        val mission = troopRun.fleets.last()
        now = mission.arrivalTime
        val landedState = game.getPlayerState()
        val landed = landedState.planet("planet_colony")!!
        assertEquals(20, landed.garrison[TroopType.INFANTRY])
        // [V62e-7a] Переброска прибывает сразу, без орбитальной процедуры;
        // десант остаётся погруженным в FlagshipLoad целевой колонии.
        assertTrue(landedState.mission(mission.missionId) == null)
        assertEquals(
            20,
            landedState.flagshipLoads.single { it.planetId == "planet_colony" }
                .troops[TroopType.INFANTRY]
        )
    }

    @Test
    fun `cargo is rejected from combat assault and excluded from combat engine formation`() = runTest {
        val game = LocalAuthoritativeServer(clock = { now })
        val err = assertFailsWithGameException {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = "planet_kepler",
                    missionType = MissionType.ATTACK,
                    ships = mapOf(carrier to 1, fighter to 2, cargo to 1),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, err.code)

        // Даже если транспорт передан напрямую в CombatEngine (например, стоял на орбите защитника),
        // в боевом строю он не стреляет и не получает боевых манёвров.
        val target = Planet(
            id = "planet_defended",
            systemId = "system_sol",
            ownerId = "npc_guard",
            name = "Defended",
            biome = Biome.ICE,
            stationedFleet = mapOf(fighter to 1, cargo to 2),
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = target,
                attacker = BattleForce(
                    playerId = "player_local",
                    faction = Faction.AEGIS,
                    ships = mapOf(carrier to 1, fighter to 4, cargo to 1),
                ),
                defenderPlayerId = "npc_guard",
                defenderFaction = Faction.AEGIS,
                seed = 99L,
            )
        )
        val maneuvers = resolution.report.events.filterIsInstance<SquadManeuver>()
        val shots = resolution.report.events.filterIsInstance<WeaponFire>()
        assertFalse(maneuvers.any { it.shipType?.hull == ShipClass.CARGO })
        assertFalse(shots.any { it.attackerSquadId.contains("CARGO") || it.targetSquadId.contains("CARGO") })
    }

    @Test
    fun `peaceful anomaly in another system runs with interceptor or cargo without carrier while guarded requires carrier`() = runTest {
        val base = GameStateSeed.newGame(now)
        val keplerPeaceful = SpaceAnomaly(
            id = "anom_kepler_peaceful",
            systemId = "system_kepler",
            type = AnomalyType.ASTEROID_CACHE,
            guardFleet = emptyMap(),
            rewardResources = Resources(metal = 150.0, gas = 75.0),
            guaranteedVoidCores = 4,
            orbit = 2,
            expiresAt = now + 3_600_000L,
        )
        val keplerGuarded = SpaceAnomaly(
            id = "anom_kepler_guarded",
            systemId = "system_kepler",
            type = AnomalyType.PIRATE_AMBUSH,
            guardFleet = mapOf(fighter to 2),
            rewardResources = Resources(metal = 300.0),
            guaranteedVoidCores = 8,
            orbit = 3,
            expiresAt = now + 3_600_000L,
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(anomalies = base.anomalies + keplerPeaceful + keplerGuarded)
        )
        val coresBefore = game.getPlayerState().player.voidCores

        // Охраняемая аномалия в другой системе без авианосца отклоняется.
        val guardedErr = assertFailsWithGameException {
            game.raidAnomaly(
                RaidAnomalyRequest(
                    originPlanetId = "planet_helios",
                    anomalyId = keplerGuarded.id,
                    ships = mapOf(fighter to 2),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, guardedErr.code)

        // Мирный сигнал в другой системе спокойно выполняется одним разведчиком без авианосца.
        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = "planet_helios",
                anomalyId = keplerPeaceful.id,
                ships = mapOf(interceptor to 1),
            )
        )
        val mission = launched.fleets.single()
        assertFalse(mission.ships.keys.any { it.hull == ShipClass.CARRIER })

        now = mission.arrivalTime
        val arrived = game.getPlayerState().mission(mission.missionId)!!
        assertEquals(MissionStatus.ARRIVED, arrived.status)
        assertEquals(BalanceConfig.default().missions.anomalyOrbitMs, arrived.orbitEndsAt - arrived.orbitStartedAt)

        now = arrived.orbitEndsAt
        val completed = game.getPlayerState()
        assertTrue(completed.anomalies.none { it.id == keplerPeaceful.id })
        assertTrue(completed.player.voidCores >= coresBefore + 4)

        // [DR-06] Без носителя на мирный сигнал допускаются строго перехватчики:
        // транспорту, истребителю и бомбардировщику там делать нечего.
        val peaceful2 = keplerPeaceful.copy(id = "anom_kepler_strict", orbit = 4)
        val game2 = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(anomalies = base.anomalies + peaceful2)
        )
        val cargoErr = assertFailsWithGameException {
            game2.raidAnomaly(
                RaidAnomalyRequest(
                    originPlanetId = "planet_helios",
                    anomalyId = peaceful2.id,
                    ships = mapOf(cargo to 1),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, cargoErr.code)
        val fighterErr = assertFailsWithGameException {
            game2.raidAnomaly(
                RaidAnomalyRequest(
                    originPlanetId = "planet_helios",
                    anomalyId = peaceful2.id,
                    ships = mapOf(fighter to 1),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, fighterErr.code)
        val heliosWithBomber = base.planet("planet_helios")!!
        val bomber = ShipType(ShipClass.BOMBER, ShipTier.MK1)
        val bomberPlanet = heliosWithBomber.copy(
            stationedFleet = heliosWithBomber.stationedFleet + (bomber to 1),
        )
        val gameBomber = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(
                planets = base.planets.map { if (it.id == bomberPlanet.id) bomberPlanet else it },
                anomalies = base.anomalies + peaceful2,
            ),
        )
        val bomberErr = assertFailsWithGameException {
            gameBomber.raidAnomaly(
                RaidAnomalyRequest(
                    originPlanetId = "planet_helios",
                    anomalyId = peaceful2.id,
                    ships = mapOf(bomber to 1),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, bomberErr.code)
        assertTrue(bomberErr.message!!.contains("перехватчик", ignoreCase = true))

        // С носителем в составе ограничение снимается: боевой флот летит по желанию игрока.
        val game3 = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(anomalies = base.anomalies + peaceful2)
        )
        val launchedWithCarrier = game3.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = "planet_helios",
                anomalyId = peaceful2.id,
                ships = mapOf(carrier to 1, fighter to 1),
            )
        )
        assertEquals(mapOf(carrier to 1, fighter to 1), launchedWithCarrier.fleets.single().ships)
    }

    @Test
    fun `inter-system colonization requires carrier while inter-system cargo supply does not`() = runTest {
        val base = GameStateSeed.newGame(now)
        val frontier = Planet(
            id = "planet_vega_frontier",
            systemId = "system_vega",
            ownerId = null,
            name = "Vega Frontier",
            biome = Biome.DESERT,
            orbit = 3,
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = base.copy(planets = base.planets + frontier))

        val err = assertFailsWithGameException {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = frontier.id,
                    missionType = MissionType.COLONIZE,
                    ships = mapOf(cargo to 1),
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, err.code)

        val ok = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = frontier.id,
                missionType = MissionType.COLONIZE,
                ships = mapOf(carrier to 1),
            )
        )
        assertEquals(1, ok.fleets.size)
    }

    @Test
    fun `shortened orbit and inter-system travel timers respond to balance config and time scale`() = runTest {
        val game = LocalAuthoritativeServer(clock = { now })
        val solKeplerDist = Economy.interSystemDistanceUnits(
            from = game.getPlayerState().system("system_sol")!!,
            originCoords = 1.4 to 0.0,
            to = game.getPlayerState().system("system_kepler")!!,
            targetCoords = -1.4 to 0.0,
        )
        val carrierSolToKepler = Economy.travelSeconds(solKeplerDist, mapOf(carrier to 1), Faction.AEGIS)
        val interceptorSolToKepler = Economy.anomalyTravelSeconds(solKeplerDist, mapOf(interceptor to 1), Faction.AEGIS)
        // Было: CARRIER Sol->Kepler ≈ 227 с, INTERCEPTOR = 120 с (MIN_TRAVEL_SECONDS), орбита = 300 с.
        assertTrue(carrierSolToKepler < 120L, "Ожидали ускоренный перелёт носителя Sol->Kepler, получили $carrierSolToKepler с")
        assertTrue(interceptorSolToKepler in Economy.MIN_TRAVEL_SECONDS..Economy.MAX_ANOMALY_TRAVEL_SECONDS)

        // Живой BalanceConfig меняет таймер и на лету.
        game.applyBalance("""{"missions":{"anomalyOrbitMs":5000,"travelSpeedMultiplier":5.0,"minTravelSeconds":10,"maxAnomalyTravelSeconds":40}}""")
        val launchedFast = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = "planet_helios",
                anomalyId = "anomaly_cache",
                ships = mapOf(interceptor to 1),
            )
        )
        val fastMission = launchedFast.fleets.single()
        val fastTravelSec = (fastMission.arrivalTime - fastMission.departureTime) / 1000L
        assertTrue(fastTravelSec <= 40L)

        // timeScale = 60x масштабирует реальное время для прохождения и перелёта, и орбиты.
        game.timeScale = 60.0
        now += 1_000L // +60_000 мс игрового времени
        val onOrbit = game.getPlayerState().mission(fastMission.missionId)!!
        assertEquals(MissionStatus.ARRIVED, onOrbit.status)
        assertEquals(5_000L, onOrbit.orbitEndsAt - onOrbit.orbitStartedAt)
    }

    @Test
    fun `V63l-02 pirate ambush defeat battle report uses ANOMALY_BATTLE operation kind`() = runTest {
        val base = LocalAuthoritativeServer(clock = { now }).getPlayerState()
        val strongAmbush = SpaceAnomaly(
            id = "anom_v63l_defeat",
            systemId = "system_sol",
            type = AnomalyType.PIRATE_AMBUSH,
            guardFleet = mapOf(
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 6,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 8,
                ShipType(ShipClass.BOMBER, ShipTier.MK1) to 4,
            ),
            guardFaction = Faction.XYLAR,
            guardDefenseMultiplier = 2.5,
            rewardResources = Resources(metal = 300.0),
            guaranteedVoidCores = 5,
            orbit = 3,
            expiresAt = now + 3_600_000L,
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(anomalies = base.anomalies + strongAmbush),
        )
        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = "planet_helios",
                anomalyId = strongAmbush.id,
                ships = mapOf(carrier to 1, interceptor to 1),
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime
        val arrived = game.getPlayerState().mission(mission.missionId)!!
        assertEquals(MissionStatus.ARRIVED, arrived.status)
        now = arrived.orbitEndsAt + 1_000L
        val resolved = game.getPlayerState()
        val report = resolved.battleReports.lastOrNull { it.planetId == strongAmbush.id }
            ?: fail("Ожидали BattleReport для поражения у PIRATE_AMBUSH")
        assertEquals(SpaceAnomaly.PIRATE_OWNER_ID, report.winnerId, "Слабый флот должен проиграть усиленной засаде")
        assertEquals(
            BattleOperationKind.ANOMALY_BATTLE,
            report.operationKind,
            "Бой у аномалии PIRATE_AMBUSH при поражении обязан иметь тип ANOMALY_BATTLE (БОЙ У АНОМАЛИИ)",
        )
        assertEquals("БОЙ У АНОМАЛИИ", report.operationKind.title)
    }
}
