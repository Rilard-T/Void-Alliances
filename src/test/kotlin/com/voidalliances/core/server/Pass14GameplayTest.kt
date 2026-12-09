package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.fleet.FlagshipOps
import com.voidalliances.core.fleet.FlagshipTemplateOps
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipCondition
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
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
import com.voidalliances.core.raid.RaidResolver
import com.voidalliances.core.raid.RaidShield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Проход 14: шаблоны предзагрузки флагмана, защита домашней системы,
 * несгораемый буфер склада, щит после налёта и эвакуация носителей при
 * смене владельца колонии.
 */
class Pass14GameplayTest {

    private val now: Long = 1_700_000_000_000L
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)

    private fun planet(
        id: String,
        systemId: String,
        orbit: Int = 1,
        owner: String = "p1",
        hq: Int = 2,
        fleet: Map<ShipType, Int> = emptyMap(),
        garrison: Map<TroopType, Int> = mapOf(TroopType.INFANTRY to 20),
        resources: Resources = Resources(metal = 10_000.0, gas = 8_000.0, crystals = 1_000.0),
        storage: Int = 0,
    ) = Planet(
        id = id,
        systemId = systemId,
        ownerId = owner,
        name = id.replace('_', ' ').replaceFirstChar { it.uppercase() },
        biome = Biome.TERRAN,
        orbit = orbit,
        resources = resources,
        slots = buildList {
            if (hq > 0) add(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = hq))
            if (storage > 0) add(BuildingSlot(slotId = 1, type = BuildingType.STORAGE, level = storage))
        },
        garrison = garrison,
        stationedFleet = fleet,
    )

    private fun baseState(
        planets: List<Planet> = listOf(
            planet("pl_home", "sys_1", fleet = mapOf(carrier to 1, interceptor to 5)),
            planet("pl_near", "sys_2"),
        ),
        player: PlayerProfile = PlayerProfile(
            id = "p1",
            nickname = "Pilot",
            faction = Faction.AEGIS,
            createdAt = now,
        ),
    ) = GameState(
        player = player,
        planets = planets,
        systems = listOf(
            StarSystem("sys_1", "Home", 0.0, 0.0),
            StarSystem("sys_2", "Near", 2.0, 0.0),
        ),
        serverTimestamp = now,
    )

    // --- Шаблоны предзагрузки -------------------------------------------------------------

    @Test
    fun `template saves renames and applies in one tap`() {
        val state = baseState()
        val saved = FlagshipTemplateOps.save(
            state = state,
            name = "Штурм",
            troops = mapOf(TroopType.INFANTRY to 3),
            escorts = mapOf(interceptor to 2),
            now = now,
        )
        assertEquals(1, saved.player.flagshipTemplates.size)
        val template = saved.player.flagshipTemplates.first()
        assertEquals("Штурм", template.name)

        val renamed = FlagshipTemplateOps.rename(saved, template.id, "Натиск", now)
        assertEquals("Натиск", renamed.player.flagshipTemplates.first().name)

        val applied = FlagshipTemplateOps.apply(renamed, template.id, "pl_home", carrier, now)
        val load = applied.flagshipLoads.firstOrNull { it.planetId == "pl_home" }
        assertNotNull(load)
        assertEquals(3, load.troops[TroopType.INFANTRY])
        assertEquals(2, load.escorts[interceptor])
        // Два перехватчика ушли с орбиты в ангар, три остались на планете.
        assertEquals(3, applied.planet("pl_home")?.stationedFleet?.get(interceptor))
    }

    @Test
    fun `template limit grows with hq and caps at five`() {
        val rules = BalanceConfig.FlagshipTemplateRules()
        assertEquals(3, rules.limitFor(2))
        assertEquals(4, rules.limitFor(4))
        assertEquals(5, rules.limitFor(7))
        assertEquals(5, rules.limitFor(12))

        var state = baseState(
            planets = listOf(planet("pl_home", "sys_1", hq = 2, fleet = mapOf(carrier to 1)))
        )
        repeat(3) { index ->
            state = FlagshipTemplateOps.save(
                state,
                "Схема ${index + 1}",
                mapOf(TroopType.INFANTRY to 1),
                emptyMap(),
                now,
            )
        }
        assertEquals(3, state.player.flagshipTemplates.size)
        assertFailsWith<GameException> {
            FlagshipTemplateOps.save(state, "Схема 4", mapOf(TroopType.INFANTRY to 1), emptyMap(), now)
        }
    }

    @Test
    fun `same name updates the template instead of adding a new one`() {
        val state = baseState()
        val first = FlagshipTemplateOps.save(state, "Штурм", mapOf(TroopType.INFANTRY to 1), emptyMap(), now)
        val second = FlagshipTemplateOps.save(first, "Штурм", mapOf(TroopType.INFANTRY to 5), emptyMap(), now + 1)
        assertEquals(1, second.player.flagshipTemplates.size)
        assertEquals(5, second.player.flagshipTemplates.first().troops[TroopType.INFANTRY])
    }

    // --- Защита домашней системы и буфер склада -------------------------------------------

    @Test
    fun `home system cannot be raided or captured`() {
        val colony = baseState().planet("pl_home")!!
        val outcome = RaidResolver.resolve(
            colony = colony,
            homeSystemId = "sys_1",
            seed = 42L,
            now = now,
            rules = RaidResolver.Rules.from(BalanceConfig()),
        )
        assertNull(outcome)
    }

    @Test
    fun `home loot never takes more than the allowed share`() {
        val colony = baseState().planet("pl_home")!!
        val loot = RaidResolver.homeLootOf(colony, RaidResolver.Rules(), homeShare = 0.10)
        assertTrue(loot.metal <= colony.resources.metal * 0.10 + 1.0)
        assertTrue(loot.gas <= colony.resources.gas * 0.10 + 1.0)
    }

    @Test
    fun `stock buffer grows with storage and never empties the warehouse`() {
        val config = BalanceConfig()
        val rules = RaidResolver.Rules.from(config)
        val colony = baseState().planet("pl_home")!!
            .copy(
                slots = listOf(
                    BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 8),
                    BuildingSlot(slotId = 1, type = BuildingType.STORAGE, level = 10),
                )
            )
        val share = RaidResolver.protectedShare(colony, rules)
        assertTrue(share >= config.homeDefense.maxStockBufferShare)

        // Много налётов подряд: склад всё равно сохраняет защищённую часть.
        var stock = colony.resources
        repeat(30) {
            stock -= RaidResolver.lootOf(
                colony.copy(resources = stock),
                turretLevel = 0,
                broken = true,
                rules = rules,
            )
        }
        assertTrue(stock.metal > 0.0)
        assertTrue(stock.gas > 0.0)
        assertTrue(stock.crystals > 0.0)
    }

    @Test
    fun `raid shield activates and escalates after repeat raids`() {
        val config = BalanceConfig()
        val home = baseState().planet("pl_home")!!
        val first = RaidShield.afterRaid(home, now, config.homeDefense)
        assertEquals(now + 4L * 3_600_000L, first.raidShieldUntilMs)
        assertTrue(RaidShield.isActive(first, now))

        val second = RaidShield.afterRaid(first, now + 5L * 3_600_000L, config.homeDefense)
        assertEquals(now + 5L * 3_600_000L + 8L * 3_600_000L, second.raidShieldUntilMs)

        val third = RaidShield.afterRaid(second, now + 14L * 3_600_000L, config.homeDefense)
        assertEquals(now + 14L * 3_600_000L + 12L * 3_600_000L, third.raidShieldUntilMs)
    }

    // --- Эвакуация носителей при смене владельца ------------------------------------------

    @Test
    fun `damaged flagship under repair evacuates to another colony`() {
        val key = FlagshipNames.key("pl_home", carrier)
        val condition = FlagshipCondition(
            flagshipId = key,
            flagshipUid = "fs_test",
            tier = ShipTier.MK1,
            damagePercent = 80,
            repairStartedAt = now - 1_000L,
            repairCompletesAt = now + 60_000L,
        )
        val player = PlayerProfile(
            id = "p1",
            nickname = "Pilot",
            faction = Faction.AEGIS,
            createdAt = now,
            flagshipNames = mapOf(key to "Звезда"),
            flagshipConditions = mapOf(key to condition),
        )
        val state = baseState(player = player)

        val result = FlagshipOps.evacuateFlagshipsOnOwnershipChange(
            state = state,
            planetId = "pl_home",
            newOwnerId = "npc_pirate",
            now = now,
        )
        assertEquals(listOf("Звезда"), result.moved)
        assertTrue(!result.toReserve)
        val refuge = result.state.planet("pl_near")
        assertNotNull(refuge)
        assertEquals(1, refuge.stationedFleet[carrier])
        assertNull(result.state.planet("pl_home")?.stationedFleet?.get(carrier))

        val newKey = FlagshipNames.key("pl_near", carrier)
        val moved = result.state.player.flagshipConditions[newKey]
        assertNotNull(moved)
        assertEquals(80, moved.damagePercent)
        assertEquals(0L, moved.repairStartedAt)
        assertEquals(0L, moved.repairCompletesAt)
        assertEquals("fs_test", moved.flagshipUid)
        assertEquals("Звезда", FlagshipNames.nameOf(result.state.player, "pl_near", carrier))
    }

    @Test
    fun `flagship goes to orbital reserve when the last colony is captured`() {
        val key = FlagshipNames.key("pl_home", carrier)
        val player = PlayerProfile(
            id = "p1",
            nickname = "Pilot",
            faction = Faction.AEGIS,
            createdAt = now,
            flagshipNames = mapOf(key to "Последний"),
            flagshipConditions = mapOf(
                key to FlagshipCondition(
                    flagshipId = key,
                    flagshipUid = "fs_last",
                    tier = ShipTier.MK1,
                    damagePercent = 100,
                    veteranXp = 300,
                    veteranRank = 2,
                )
            ),
        )
        val state = baseState(
            planets = listOf(planet("pl_home", "sys_1", fleet = mapOf(carrier to 1))),
            player = player,
        )

        val result = FlagshipOps.evacuateFlagshipsOnOwnershipChange(
            state = state,
            planetId = "pl_home",
            newOwnerId = "npc_pirate",
            now = now,
        )
        assertTrue(result.toReserve)
        assertEquals(1, result.state.player.flagshipReserve.size)
        val entry = result.state.player.flagshipReserve.first()
        assertEquals("Последний", entry.name)
        assertEquals("fs_last", entry.flagshipUid)
        assertEquals(300, entry.veteranXp)
        assertEquals(2, entry.veteranRank)
        assertEquals(100, entry.damagePercent)
        // Врагу носитель не достаётся.
        assertNull(result.state.planet("pl_home")?.stationedFleet?.get(carrier))

        // Новая колония возвращает носитель из резерва.
        val restored = FlagshipOps.restoreReserve(
            result.state.copy(
                planets = result.state.planets.map {
                    if (it.id == "pl_home") it.copy(ownerId = "p1") else it
                }
            ),
            "pl_home",
        )
        assertEquals(1, restored.planet("pl_home")?.stationedFleet?.get(carrier))
        assertTrue(restored.player.flagshipReserve.isEmpty())
    }

    @Test
    fun `evacuation is a no-op for a planet the player still owns`() {
        val state = baseState()
        val result = FlagshipOps.evacuateFlagshipsOnOwnershipChange(
            state = state,
            planetId = "pl_home",
            newOwnerId = "p1",
            now = now,
        )
        assertEquals(state, result.state)
    }

    @Test
    fun `template model keeps safe defaults for old saves`() {
        val template = FlagshipLoadoutTemplate(id = "tpl", name = "Пустой")
        assertEquals(0, template.troopCount)
        assertEquals(0, template.escortCount)
        assertTrue(template.troops.isEmpty())
        assertTrue(template.escorts.isEmpty())
    }
}
