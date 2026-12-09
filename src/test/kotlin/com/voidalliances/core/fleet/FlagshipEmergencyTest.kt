package com.voidalliances.core.fleet

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleCosmetics
import com.voidalliances.core.combat.BattleLosses
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipCondition
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.server.LocalAuthoritativeServer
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
 * [BTL-03] Аварийный варп флагмана при поражении и ремонт повреждённого носителя.
 *
 * Носитель не теряется навсегда: он уходит на ближайшую свою колонию, сохраняет
 * имя, тир и ветеранство, блокируется для боевых вылетов и восстанавливается
 * ремонтом со склада планеты.
 */
class FlagshipEmergencyTest {

    private val now: Long = 1_700_000_000_000L
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)

    private fun planet(
        id: String,
        systemId: String,
        orbit: Int,
        owner: String = "p1",
        fleet: Map<ShipType, Int> = emptyMap(),
        metal: Double = 50_000.0,
    ) = Planet(
        id = id,
        systemId = systemId,
        ownerId = owner,
        name = id.replace('_', ' ').replaceFirstChar { it.uppercase() },
        biome = Biome.TERRAN,
        orbit = orbit,
        resources = Resources(metal = metal, gas = metal, crystals = metal),
        slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 4)),
        garrison = mapOf(TroopType.INFANTRY to 10),
        stationedFleet = fleet,
    )

    private fun baseState(): GameState = GameState(
        player = PlayerProfile(id = "p1", nickname = "Pilot", faction = Faction.AEGIS, createdAt = now),
        planets = listOf(
            planet("pl_home", "sys_1", 1, fleet = mapOf(carrier to 1)),
            planet("pl_near", "sys_2", 1),
            planet("pl_far", "sys_3", 1),
            planet("pl_enemy", "sys_9", 1, owner = "npc_pirate"),
        ),
        systems = listOf(
            StarSystem("sys_1", "Home", 0.0, 0.0),
            StarSystem("sys_2", "Near", 2.0, 0.0),
            StarSystem("sys_3", "Far", 9.0, 0.0),
            StarSystem("sys_9", "Enemy", 1.0, 0.0),
        ),
        serverTimestamp = now,
    )

    private fun defeatReport(): BattleReport = BattleReport(
        battleId = "battle_pl_enemy_7",
        planetId = "pl_enemy",
        seed = 7L,
        attackerPlayerId = "p1",
        defenderPlayerId = "npc_pirate",
        winnerId = "npc_pirate",
        isPlanetCaptured = false,
        attackerLosses = BattleLosses(
            ships = mapOf(carrier to 1),
            troops = mapOf(TroopType.INFANTRY to 4),
        ),
        defenderLosses = BattleLosses(),
        lootedResources = Resources(),
        cosmeticLoadouts = BattleCosmetics(),
        events = emptyList(),
        spaceRounds = 4,
        groundRounds = 0,
    )

    @Test
    fun `defeated flagship emergency warps to the nearest own colony keeping name and tier`() {
        val base = baseState()
        val state = base.copy(
            planets = base.planets.map {
                // Флагман в бою, а не на орбите дома.
                if (it.id == "pl_home") it.copy(stationedFleet = emptyMap()) else it
            },
            player = base.player.copy(
                flagshipNames = mapOf(FlagshipNames.key("pl_home", carrier) to "Аврора"),
                flagshipConditions = mapOf(
                    FlagshipNames.key("pl_home", carrier) to FlagshipCondition(
                        flagshipId = FlagshipNames.key("pl_home", carrier),
                        tier = ShipTier.MK1,
                        veteranRank = 3,
                        veteranXp = 650
                    )
                )
            )
        )

        val warp = FlagshipOps.applyEmergencyWarp(
            state = state,
            report = defeatReport(),
            originPlanetId = "pl_home",
            battleSystemId = "sys_9",
            committedShips = mapOf(carrier to 1),
            rules = BalanceConfig.FlagshipRepairRules()
        )

        // Ближайшая колония к sys_9 (1,0) — sys_2 (2,0), а не далёкая sys_3.
        assertNotNull(warp.destination)
        assertEquals("pl_near", warp.destination!!.id)
        assertTrue(warp.warped)

        // Носитель не исчез: он на орбите колонии приюта.
        val refuge = warp.state.planet("pl_near")!!
        assertEquals(1, refuge.stationedFleet[carrier])
        assertEquals(0, warp.state.planet("pl_home")!!.stationedFleet[carrier] ?: 0)

        // Имя и ветеранство пережили варп, старый ключ зачищен.
        val newKey = FlagshipNames.key("pl_near", carrier)
        val oldKey = FlagshipNames.key("pl_home", carrier)
        assertEquals("Аврора", warp.state.player.flagshipNames[newKey])
        assertNull(warp.state.player.flagshipNames[oldKey])
        val condition = warp.state.player.flagshipConditions[newKey]
        assertNotNull(condition)
        assertEquals(ShipTier.MK1, condition.tier)
        assertEquals(3, condition.veteranRank)
        assertTrue(condition.damaged)
        assertTrue(!condition.isCombatReady(now))

        // В отчёте — понятная строка о судьбе флагмана, а не сырой ID.
        assertTrue(warp.report.flagshipFate.contains("Аврора"))
        assertTrue(warp.report.flagshipFate.contains("аварийный варп"))
        assertNull(warp.report.survivingAttackerShips[carrier])
    }

    @Test
    fun `damaged flagship cannot launch a combat mission until repaired`() = runTest {
        val damagedKey = FlagshipNames.key("pl_home", carrier)
        val state = baseState().copy(
            player = baseState().player.copy(
                flagshipConditions = mapOf(
                    damagedKey to FlagshipCondition(
                        flagshipId = damagedKey,
                        tier = ShipTier.MK1,
                        damagePercent = 100
                    )
                )
            )
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = state, balanceConfig = BalanceConfig.default())

        val error = try {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "pl_home",
                    targetPlanetId = "pl_enemy",
                    missionType = MissionType.ATTACK,
                    ships = mapOf(carrier to 1),
                    troops = mapOf(TroopType.INFANTRY to 5)
                )
            )
            null
        } catch (e: GameException) {
            e
        }

        assertNotNull(error)
        assertEquals(GameErrorCode.FLAGSHIP_DAMAGED, error.code)
    }

    @Test
    fun `repair charges the planet storage and restores combat readiness by timer`() = runTest {
        var clockNow = now
        val damagedKey = FlagshipNames.key("pl_home", carrier)
        val state = baseState().copy(
            player = baseState().player.copy(
                flagshipConditions = mapOf(
                    damagedKey to FlagshipCondition(
                        flagshipId = damagedKey,
                        tier = ShipTier.MK1,
                        damagePercent = 100
                    )
                )
            )
        )
        // Короткий таймер из конфига: проверяем, что длительность берётся
        // из `BalanceConfig.flagshipRepair`, а не зашита константой.
        val config = BalanceConfig.default().let { base ->
            base.copy(flagshipRepair = base.flagshipRepair.copy(mk1DurationMs = 60_000L))
        }
        val rules = config.flagshipRepair
        val game = LocalAuthoritativeServer(clock = { clockNow }, seed = state, balanceConfig = config)
        val before = game.state.value.planet("pl_home")!!.resources
        val cost = rules.cost(ShipTier.MK1)

        val afterStart = game.repairFlagship("pl_home", carrier)
        val planet = afterStart.planet("pl_home")!!
        assertNear(before.metal - planet.resources.metal, cost.metal)
        assertNear(before.gas - planet.resources.gas, cost.gas)
        assertNear(before.crystals - planet.resources.crystals, cost.crystals)

        val started = afterStart.player.flagshipConditions[damagedKey]
        assertNotNull(started)
        assertTrue(started.isUnderRepair(now))
        assertEquals(now + rules.durationMs(ShipTier.MK1), started.repairCompletesAt)

        // Ремонт нельзя запустить повторно, пока идёт таймер.
        val repeat = try {
            game.repairFlagship("pl_home", carrier)
            null
        } catch (e: GameException) {
            e
        }
        assertNotNull(repeat)
        assertEquals(GameErrorCode.FLAGSHIP_REPAIR_IN_PROGRESS, repeat.code)

        // Таймер истёк: сервер снимает повреждение, носитель снова боеготов.
        clockNow = now + rules.durationMs(ShipTier.MK1) + 1_000L
        val repaired = game.getPlayerState()
        val condition = repaired.player.flagshipConditions[damagedKey]
        assertNotNull(condition)
        assertEquals(0, condition.damagePercent)
        assertTrue(condition.isCombatReady(clockNow))
        assertTrue(FlagshipConditions.isCombatReady(repaired.player, "pl_home", carrier, clockNow))
    }

    @Test
    fun `repair without resources is rejected`() = runTest {
        val damagedKey = FlagshipNames.key("pl_home", carrier)
        val poor = baseState().let { base ->
            base.copy(
                player = base.player.copy(
                    flagshipConditions = mapOf(
                        damagedKey to FlagshipCondition(flagshipId = damagedKey, damagePercent = 100)
                    )
                ),
                planets = base.planets.map {
                    if (it.id == "pl_home") it.copy(resources = Resources(metal = 1.0, gas = 1.0, crystals = 1.0))
                    else it
                }
            )
        }
        val game = LocalAuthoritativeServer(clock = { now }, seed = poor, balanceConfig = BalanceConfig.default())
        val error = try {
            game.repairFlagship("pl_home", carrier)
            null
        } catch (e: GameException) {
            e
        }
        assertNotNull(error)
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, error.code)
    }

    @Test
    fun `legacy save without flagship conditions reads as combat ready`() {
        val restored = Json.decodeFromString<PlayerProfile>(
            """{"id":"p1","nickname":"Pilot","faction":"AEGIS"}"""
        )
        assertTrue(restored.flagshipConditions.isEmpty())
        assertTrue(FlagshipConditions.isCombatReady(restored, "pl_home", carrier, now))
    }

    private fun defenseReport(captured: Boolean): BattleReport = BattleReport(
        battleId = "battle_defense_pl_home_3",
        planetId = "pl_home",
        seed = 3L,
        attackerPlayerId = "npc_pirate",
        defenderPlayerId = "p1",
        winnerId = "npc_pirate",
        isPlanetCaptured = captured,
        attackerLosses = BattleLosses(),
        defenderLosses = BattleLosses(ships = mapOf(carrier to 1)),
        lootedResources = Resources(),
        cosmeticLoadouts = BattleCosmetics(),
        events = emptyList(),
        spaceRounds = 3,
        groundRounds = 0,
        operationKind = BattleOperationKind.COLONY_DEFENSE,
    )

    private fun defenseState(): GameState = baseState().let { base ->
        val key = FlagshipNames.key("pl_home", carrier)
        base.copy(
            player = base.player.copy(
                flagshipNames = mapOf(key to "Аврора"),
                flagshipConditions = mapOf(
                    key to FlagshipCondition(
                        flagshipId = key,
                        tier = ShipTier.MK1,
                        veteranRank = 3,
                        veteranXp = 650
                    )
                )
            )
        )
    }

    @Test
    fun `defense loss with captured colony warps flagship to another own colony`() {
        val warp = FlagshipOps.applyDefenseLoss(
            state = defenseState(),
            report = defenseReport(captured = true),
            defendedPlanetId = "pl_home",
            defendedSystemId = "sys_1",
            defenderShips = mapOf(carrier to 1),
            rules = BalanceConfig.FlagshipRepairRules()
        )

        assertTrue(warp.warped)
        assertEquals("pl_near", warp.destination!!.id)
        assertEquals(1, warp.state.planet("pl_near")!!.stationedFleet[carrier])
        assertEquals(0, warp.state.planet("pl_home")!!.stationedFleet[carrier] ?: 0)

        val oldKey = FlagshipNames.key("pl_home", carrier)
        val newKey = FlagshipNames.key("pl_near", carrier)
        assertEquals("Аврора", warp.state.player.flagshipNames[newKey])
        assertNull(warp.state.player.flagshipNames[oldKey])
        val condition = warp.state.player.flagshipConditions[newKey]
        assertNotNull(condition)
        assertEquals(ShipTier.MK1, condition.tier)
        assertEquals(3, condition.veteranRank)
        assertEquals(650, condition.veteranXp)
        assertTrue(condition.damaged)
        assertTrue(!condition.isCombatReady(now))

        assertTrue(warp.report.flagshipFate.contains("Аврора"))
        assertTrue(warp.report.flagshipFate.contains("аварийный варп"))
    }

    @Test
    fun `defense loss on a held colony keeps flagship damaged on the same planet`() {
        val warp = FlagshipOps.applyDefenseLoss(
            state = defenseState(),
            report = defenseReport(captured = false),
            defendedPlanetId = "pl_home",
            defendedSystemId = "sys_1",
            defenderShips = mapOf(carrier to 1),
            rules = BalanceConfig.FlagshipRepairRules()
        )

        assertNull(warp.destination)
        assertTrue(!warp.warped)
        assertEquals(1, warp.state.planet("pl_home")!!.stationedFleet[carrier])

        val key = FlagshipNames.key("pl_home", carrier)
        assertEquals("Аврора", warp.state.player.flagshipNames[key])
        val condition = warp.state.player.flagshipConditions[key]
        assertNotNull(condition)
        assertEquals(3, condition.veteranRank)
        assertTrue(condition.damaged)
        assertTrue(!FlagshipConditions.isCombatReady(warp.state.player, "pl_home", carrier, now))

        assertTrue(warp.report.flagshipFate.contains("Аврора"))
        assertTrue(warp.report.flagshipFate.contains("повреждён"))
        assertEquals(1, warp.report.survivingDefenderShips[carrier])
    }

    @Test
    fun `defense loss with a single colony keeps flagship damaged instead of deleting it`() {
        val only = defenseState().let { base ->
            base.copy(planets = base.planets.filter { it.id == "pl_home" })
        }
        val warp = FlagshipOps.applyDefenseLoss(
            state = only,
            report = defenseReport(captured = true),
            defendedPlanetId = "pl_home",
            defendedSystemId = "sys_1",
            defenderShips = mapOf(carrier to 1),
            rules = BalanceConfig.FlagshipRepairRules()
        )

        assertNull(warp.destination)
        assertEquals(1, warp.state.planet("pl_home")!!.stationedFleet[carrier])
        val key = FlagshipNames.key("pl_home", carrier)
        assertEquals("Аврора", warp.state.player.flagshipNames[key])
        val condition = warp.state.player.flagshipConditions[key]
        assertNotNull(condition)
        assertTrue(condition.damaged)
        assertEquals(3, condition.veteranRank)
        assertTrue(warp.report.flagshipFate.contains("повреждён"))
    }

    @Test
    fun `deploy clears old flagship name and condition keys on the origin planet`() = runTest {
        var clockNow = now
        val oldKey = FlagshipNames.key("pl_home", carrier)
        val game = LocalAuthoritativeServer(
            clock = { clockNow },
            seed = defenseState(),
            balanceConfig = BalanceConfig.default()
        )

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "pl_home",
                targetPlanetId = "pl_near",
                missionType = MissionType.DEPLOY,
                ships = mapOf(carrier to 1)
            )
        )
        val mission = launched.fleets.last()
        clockNow = mission.arrivalTime
        val orbit = game.getPlayerState().mission(mission.missionId)!!
        clockNow = orbit.orbitEndsAt
        val after = game.getPlayerState()

        val newKey = FlagshipNames.key("pl_near", carrier)
        assertEquals("Аврора", after.player.flagshipNames[newKey])
        assertNull(after.player.flagshipNames[oldKey])
        assertEquals(3, after.player.flagshipConditions[newKey]?.veteranRank)
        assertNull(after.player.flagshipConditions[oldKey])
        assertEquals(1, after.planet("pl_near")!!.stationedFleet[carrier])
    }

    private fun assertNear(actual: Double, expected: Double) {
        assertTrue(abs(actual - expected) < 0.001, "Ожидалось $expected, получено $actual")
    }

    private fun unreachable(): Nothing = fail("Недостижимая ветка")
}
