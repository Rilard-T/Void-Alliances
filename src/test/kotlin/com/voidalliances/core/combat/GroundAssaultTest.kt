package com.voidalliances.core.combat

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.balance.BattleDamageTier
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [BTL-02] 4-секторный `GROUND ASSAULT` и мягкий урон зданиям.
 *
 * Проверяем: детерминизм от seed, привязку секторов к реальным постройкам,
 * ступенчатые 5–10% / 15–20% / 30–40% из `BalanceConfig` без сноса в ноль и
 * согласованность сводки потерь (при нулевых потерях не рисуются ложные).
 */
class GroundAssaultTest {

    private val rules = BalanceConfig.BattleDamageRules()

    private fun planet() = Planet(
        id = "pl_target",
        systemId = "sys_1",
        ownerId = "defender",
        name = "Target",
        biome = Biome.DESERT,
        resources = Resources(metal = 1_000.0, gas = 500.0, crystals = 100.0),
        slots = listOf(
            BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 4),
            BuildingSlot(slotId = 1, type = BuildingType.SHIPYARD, level = 3),
            BuildingSlot(slotId = 2, type = BuildingType.METAL_MINE, level = 5),
            BuildingSlot(slotId = 3, type = BuildingType.ORBITAL_DEFENSE, level = 2),
        ),
        garrison = mapOf(TroopType.INFANTRY to 10),
        stationedFleet = emptyMap(),
    )

    private fun resolve(seed: Long, captured: Boolean, groundWon: Boolean, spaceWon: Boolean) =
        GroundAssault.resolve(
            planet = planet(),
            seed = seed,
            groundFought = true,
            groundWonByAttacker = groundWon,
            spaceWonByAttacker = spaceWon,
            captured = captured,
            rules = rules
        )

    @Test
    fun `four sectors are bound to real planet buildings`() {
        val outcome = resolve(seed = 11L, captured = true, groundWon = true, spaceWon = true)
        assertEquals(4, outcome.sectors.size)
        val port = outcome.sectors.first { it.sector == GroundSectorId.ORBITAL_PORT }
        assertTrue(port.buildings.contains(BuildingType.SHIPYARD.displayName))
        assertTrue(port.slotIds.contains(1))
        val command = outcome.sectors.first { it.sector == GroundSectorId.COMMAND_CORE }
        assertTrue(command.buildings.contains(BuildingType.HQ.displayName))
        val mining = outcome.sectors.first { it.sector == GroundSectorId.MINING_RIDGE }
        assertTrue(mining.buildings.contains(BuildingType.METAL_MINE.displayName))
        val shield = outcome.sectors.first { it.sector == GroundSectorId.SHIELD_RELAY }
        assertTrue(shield.buildings.contains(BuildingType.ORBITAL_DEFENSE.displayName))
    }

    @Test
    fun `ground assault is deterministic from seed`() {
        val first = resolve(seed = 424_242L, captured = true, groundWon = true, spaceWon = true)
        val second = resolve(seed = 424_242L, captured = true, groundWon = true, spaceWon = true)
        assertEquals(first.sectors, second.sectors)
        assertEquals(first.buildingDamage, second.buildingDamage)
        assertEquals(first.planet.slots, second.planet.slots)

        val other = resolve(seed = 999_999L, captured = false, groundWon = false, spaceWon = false)
        assertEquals(BattleDamageTier.LIGHT, other.tier)
    }

    @Test
    fun `soft damage stays inside the configured tiers and never zeroes buildings`() {
        val captured = resolve(seed = 7L, captured = true, groundWon = true, spaceWon = true)
        assertEquals(BattleDamageTier.DECISIVE, captured.tier)
        assertTrue(captured.buildingDamage.isNotEmpty())
        captured.buildingDamage.forEach { damage ->
            assertTrue(
                damage.damagePercent in rules.percentRange(BattleDamageTier.DECISIVE),
                "Урон ${damage.damagePercent}% вне 30–40%"
            )
            assertTrue(damage.integrityPercent in 60..70)
            assertTrue(damage.integrityPercent > 0)
        }

        val light = GroundAssault.resolve(
            planet = planet(),
            seed = 3L,
            groundFought = false,
            groundWonByAttacker = false,
            spaceWonByAttacker = true,
            captured = false,
            rules = rules
        )
        assertEquals(BattleDamageTier.LIGHT, light.tier)
        light.buildingDamage.forEach { damage ->
            assertTrue(damage.damagePercent in rules.percentRange(BattleDamageTier.LIGHT))
        }

        val heavy = GroundAssault.resolve(
            planet = planet(),
            seed = 3L,
            groundFought = true,
            groundWonByAttacker = true,
            spaceWonByAttacker = true,
            captured = false,
            rules = rules
        )
        assertEquals(BattleDamageTier.HEAVY, heavy.tier)
        heavy.buildingDamage.forEach { damage ->
            assertTrue(damage.damagePercent in rules.percentRange(BattleDamageTier.HEAVY))
        }

        // Ни одно здание не снесено в ноль и не потеряло уровень.
        val slotsAfter = captured.planet.slots
        assertEquals(planet().slots.map { it.level }, slotsAfter.map { it.level })
        assertTrue(slotsAfter.all { it.integrity >= 1 })
    }

    @Test
    fun `captured planet marks every sector captured and repairable integrity`() {
        val outcome = resolve(seed = 77L, captured = true, groundWon = true, spaceWon = true)
        assertTrue(outcome.sectors.all { it.status == GroundSectorStatus.CAPTURED })
        assertEquals(4, outcome.capturedSectors)
        assertTrue(outcome.planet.slots.filter { it.level > 0 }.all { it.integrity in 60..70 })
    }

    @Test
    fun `battle report with zero losses reports no false casualties`() {
        val target = planet()
        val empty = target.copy(garrison = emptyMap(), slots = emptyList())
        val attackerShips = mapOf(
            ShipType(ShipClass.CARRIER, ShipTier.MK2) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK2) to 6,
        )
        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = empty,
                attacker = BattleForce(
                    playerId = "attacker",
                    faction = Faction.AEGIS,
                    ships = attackerShips,
                    troops = emptyMap(),
                    cosmetics = CosmeticLoadout(),
                ),
                defenderPlayerId = "defender",
                defenderFaction = Faction.XYLAR,
                seed = 1234L,
                damageRules = rules,
            )
        )
        val report = resolution.report
        assertEquals(0, report.attackerLosses.totalUnits)
        assertEquals(0, report.defenderLosses.totalUnits)
        assertEquals(attackerShips.values.sum(), report.survivingAttackerShips.values.sum())
        assertTrue(report.targetName.isNotBlank())
        assertEquals(BattleOperationKind.COLONY_ASSAULT, report.operationKind)
    }

    @Test
    fun `legacy battle report json without new fields deserializes with safe defaults`() {
        val json = """
            {"battleId":"b1","planetId":"pl","seed":1,"attackerPlayerId":"p1",
             "defenderPlayerId":"p2","winnerId":"p1","isPlanetCaptured":false,
             "attackerLosses":{},"defenderLosses":{},"lootedResources":{},
             "cosmeticLoadouts":{},"events":[],"spaceRounds":2,"groundRounds":0}
        """.trimIndent()
        val report = Json.decodeFromString<BattleReport>(json)
        assertTrue(report.groundSectors.isEmpty())
        assertTrue(report.buildingDamage.isEmpty())
        assertEquals("", report.flagshipFate)
        assertEquals("", report.targetName)
        assertEquals(BattleOperationKind.COLONY_ASSAULT, report.operationKind)
        assertEquals(100, BuildingSlot(slotId = 0).integrity)
    }
}
