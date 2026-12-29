package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BiomeYieldTest {

    private val start = 1_700_000_000_000L
    private var now = start

    private fun outpost(biome: Biome, damaged: Boolean = false) = Planet(
        id = "planet_yield",
        systemId = "system_vega",
        ownerId = "player_local",
        name = "Yield Outpost",
        biome = biome,
        orbit = 3,
        resources = Resources(serverTimestamp = now),
        slots = listOf(
            BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 4),
            BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 4, damaged = damaged),
            BuildingSlot(slotId = 2, type = BuildingType.GAS_EXTRACTOR, level = 3, damaged = damaged),
            BuildingSlot(slotId = 3, type = BuildingType.CRYSTAL_SYNTHESIZER, level = 2, damaged = damaged)
        )
    )

    @Test
    fun `biome profile gives clear specialization`() {
        val cfg = BalanceConfig.default()
        val volcanic = Economy.productionPerSecond(outpost(Biome.VOLCANIC), Faction.AEGIS)
        val terran = Economy.productionPerSecond(outpost(Biome.TERRAN), Faction.AEGIS)
        // VOLCANIC — профиль MTL (1.35), TERRAN — BALANCED (1.05); affinity различается: 0.85 против 1.15.
        val ratio = (cfg.biomes.profileMultiplier * 0.85) / (cfg.biomes.balancedMultiplier * 1.15)
        assertEquals(ratio, volcanic.metal / terran.metal, 1e-9)
        // GAS у вулканической — непрофильный (0.70), у TERRAN — сбалансированный (1.05).
        val gasRatio = (cfg.biomes.otherMultiplier * 0.85) / (cfg.biomes.balancedMultiplier * 1.15)
        assertEquals(gasRatio, volcanic.gas / terran.gas, 1e-9)

        // VOLCANIC и ICE для AEGIS оба «чужие» (affinity 0.85): чистый перекос профилей 1.35 / 0.70.
        val ice = Economy.productionPerSecond(outpost(Biome.ICE), Faction.AEGIS)
        assertEquals(
            cfg.biomes.profileMultiplier / cfg.biomes.otherMultiplier,
            volcanic.metal / ice.metal,
            1e-9
        )
        assertEquals(
            cfg.biomes.otherMultiplier / cfg.biomes.profileMultiplier,
            volcanic.crystals / ice.crystals,
            1e-9
        )
    }

    @Test
    fun `gas giant produces no metal and crystals but strong gas`() {
        val giant = Economy.productionPerSecond(outpost(Biome.GAS_GIANT), Faction.AEGIS)
        assertEquals(0.0, giant.metal, 1e-12)
        assertEquals(0.0, giant.crystals, 1e-12)
        assertTrue(giant.gas > 0.0, "Газовый гигант добывает газ")
        val ice = Economy.productionPerSecond(outpost(Biome.ICE), Faction.AEGIS)
        assertEquals(
            BalanceConfig.default().biomes.profileMultiplier / BalanceConfig.default().biomes.otherMultiplier,
            giant.gas / ice.gas,
            1e-9
        )
    }

    @Test
    fun `custom balance changes the profile multipliers`() {
        val defaultRate = Economy.productionPerSecond(outpost(Biome.CRYSTAL), Faction.AEGIS)
        val custom = BalanceConfig(
            biomes = BalanceConfig.BiomeModifiers(
                profileMultiplier = 1.5,
                otherMultiplier = 0.5
            )
        )
        val customRate = Economy.productionPerSecond(outpost(Biome.CRYSTAL), Faction.AEGIS, custom)
        assertEquals(1.5 / 1.35, customRate.crystals / defaultRate.crystals, 1e-9)
        assertEquals(0.5 / 0.70, customRate.metal / defaultRate.metal, 1e-9)
    }

    @Test
    fun `damaged buildings keep the multiplier ratio at half strength`() {
        val healthy = Economy.productionPerSecond(outpost(Biome.ICE), Faction.AEGIS)
        val damaged = Economy.productionPerSecond(outpost(Biome.ICE, damaged = true), Faction.AEGIS)
        val damagedVolcanic =
            Economy.productionPerSecond(outpost(Biome.VOLCANIC, damaged = true), Faction.AEGIS)
        // Уровень 4 вполсилы — это ровно 2, то есть половина добычи.
        assertEquals(healthy.metal / 2.0, damaged.metal, 1e-9)
        // Тип планеты действует и на повреждённые здания.
        assertEquals(1.35 / 0.70, damagedVolcanic.metal / damaged.metal, 1e-9)
    }

    /**
     * Догоняет [chunks] шагов по [stepMs], как сервер режет офлайн-догон.
     * Налёты выключены: они грабят склад и искажают чистую ставку добычи.
     */
    private suspend fun metalAfter(
        biome: Biome,
        chunks: Int,
        stepMs: Long = 600_000L
    ): Double {
        val config = BalanceConfig(raids = BalanceConfig.RaidRules(chance = 0.0))
        now = start
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val fixture = outpost(biome).copy(id = home.id)
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = listOf(fixture)),
            balanceConfig = config
        )
        repeat(chunks) {
            now += stepMs
            game.getPlayerState()
        }
        return game.getPlayerState().planet(fixture.id)!!.resources.metal
    }

    @Test
    fun `offline catch-up uses the planet type multipliers`() = runTest {
        val volcanic = metalAfter(Biome.VOLCANIC, chunks = 3)
        val ice = metalAfter(Biome.ICE, chunks = 3)
        assertTrue(volcanic > ice, "Вулканическая планета добывает металл быстрее ледяной")
        assertEquals(1.35 / 0.70, volcanic / ice, 1e-9)
    }

    @Test
    fun `offline catch-up chunks agree with the steady rate`() = runTest {
        val rate = Economy.productionPerSecond(outpost(Biome.VOLCANIC), Faction.VESPERA).metal
        val chunked = metalAfter(Biome.VOLCANIC, chunks = 3)
        // 30 минут догона = 3 чанка по 10 минут; добыча равна ставке × время.
        assertEquals(rate * 1_800.0, chunked, 1e-6)
        // Тот же догон мелкими чанками даёт тот же результат (детерминизм).
        val fine = metalAfter(Biome.VOLCANIC, chunks = 6, stepMs = 300_000L)
        assertEquals(rate * 1_800.0, fine, 1e-6)
    }
}
