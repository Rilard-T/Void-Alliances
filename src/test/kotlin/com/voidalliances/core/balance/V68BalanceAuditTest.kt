package com.voidalliances.core.balance

import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.contracts.NpcBroker
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FactionBonus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.progression.CommanderXpSource
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.server.PULSAR_RESPAWN_WINDOW_MS
import com.voidalliances.core.tech.TechTreeState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * [V68] Регрессионные тесты закрытия перекосов и эксплойтов баланса `core/`:
 *  - анти-рефилл и кулдаун фракционных контрактов;
 *  - анти-спам разведки и сканера аномалий;
 *  - 6-часовой респавн и награды пульсаров + паритет цитаделей;
 *  - доктрины видов 8%, биомная совместимость и симметрия 3 ИИ-альянсов;
 *  - логистика A <-> B, единый лимит флагманов и награды вех Командира.
 */
class V68BalanceAuditTest {

    private var now: Long = 1_700_000_000_000L

    @Test
    fun `completing all 3 faction contracts sets real cooldown and blocks instant refill`() {
        assertEquals(60 * 60_000L, Contracts.REFRESH_WINDOW_MS)
        var board = Contracts.initial(seed = 42L, now = now, hqLevel = 2)
        assertEquals(3, board.offers.size)

        // Принимаем и сдаём все 3 контракта подряд.
        for (broker in NpcBroker.ordered()) {
            val offer = assertNotNull(board.offerFor(broker))
            board = Contracts.accept(board, offer.id, now)
            val delivery = assertNotNull(Contracts.deliver(board, offer.id, offer.requiredAmount.toDouble(), now))
            assertTrue(delivery.completed)
            board = delivery.board
        }

        assertTrue(board.offers.isEmpty(), "После сдачи 3 контрактов доска должна быть пустой")
        assertTrue(board.issuedCounter >= 3L)

        // У каждого связного выставлен реальный кулдаун 15–60 мин.
        for (broker in NpcBroker.ordered()) {
            val standing = board.standingFor(broker)
            val remaining = standing.cooldownUntil - now
            assertTrue(
                remaining in Contracts.MIN_DELIVERY_COOLDOWN_MS..Contracts.MAX_DELIVERY_COOLDOWN_MS,
                "Кулдаун $broker вне коридора 15..60 мин: ${remaining / 60_000L} мин"
            )
        }

        // Тик через 1 минуту НЕ должен мгновенно рефиллить пустую доску.
        val afterOneMin = Contracts.advance(board, now + 60_000L, worldSeed = 42L, hqLevel = 2)
        assertTrue(afterOneMin.offers.isEmpty(), "Мгновенный авто-рефилл после сдачи должен быть закрыт")

        // После истечения максимального кулдауна (60 мин) предложения возвращаются детерминированно.
        val afterCooldown = Contracts.advance(
            afterOneMin,
            now + Contracts.MAX_DELIVERY_COOLDOWN_MS + 1_000L,
            worldSeed = 42L,
            hqLevel = 2
        )
        assertEquals(3, afterCooldown.offers.size)
    }

    @Test
    fun `recon awards 2 XP and 10 SC while preserving tactical intel`() = runTest {
        assertEquals(2, CommanderXpSource.RECON.baseXp)
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val target = base.planet("planet_sol_horizon")!!
        val game = LocalAuthoritativeServer(clock = { now }, seed = base)

        val beforeXp = base.player.commanderXp
        val beforeSc = base.player.stellarCredits
        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = target.id,
                missionType = MissionType.SPY,
                ships = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
            )
        )
        val mission = launched.fleets.single()
        now = mission.arrivalTime + 1L
        val arrived = game.getPlayerState().mission(mission.missionId)!!
        now = arrived.orbitEndsAt + 1L
        val resolved = game.getPlayerState()

        assertEquals(beforeXp + 2L, resolved.player.commanderXp)
        assertEquals(beforeSc + 10L, resolved.player.stellarCredits)
        assertNotNull(resolved.planetIntel[target.id], "Тактическая телеметрия разведки должна сохраняться")
        assertNotNull(resolved.spyReports[target.id])
    }

    @Test
    fun `scanner cooldown, active cap, peaceful anomalies and citadel rewards match V68`() {
        val cfg = BalanceConfig.default()
        assertEquals(600_000L, cfg.events.scannerCooldownMs)
        assertEquals(2, cfg.events.maxActivePerSystem)
        assertEquals(2, EventSpawnRules.MAX_ACTIVE_PER_SYSTEM)
        assertEquals(Resources(metal = 0.0, gas = 540.0, crystals = 0.0), EventSpawnRules.gasAnomalyReward())

        val seeded = GameStateSeed.newGame(now)
        val cache = seeded.anomalies.first { it.type == AnomalyType.ASTEROID_CACHE }
        assertEquals(Resources(metal = 480.0, gas = 360.0, crystals = 180.0), cache.rewardResources)

        assertEquals(2_400.0, cfg.pirateCitadels.rewardMetalBase, 1e-9)
        assertEquals(1_800.0, cfg.pirateCitadels.rewardGasBase, 1e-9)
        assertEquals(900.0, cfg.pirateCitadels.rewardCrystalBase, 1e-9)
    }

    @Test
    fun `pulsar raid anomalies respawn deterministically every 6 hours with boosted rewards`() = runTest {
        val base = GameStateSeed.newGame(now)
        val initialVela = assertNotNull(base.anomalies.firstOrNull { it.systemId == "system_vela_x1" })
        val initialCygni = assertNotNull(base.anomalies.firstOrNull { it.systemId == "system_cygni_psr" })
        // [V71a] Анти-инфляционная шкала пульсаров (~2.0 ч от HQ 1 пола с бонусом кристаллов ×1.25).
        assertTrue(initialVela.rewardResources.metal > initialCygni.rewardResources.metal)
        assertTrue(initialVela.rewardResources.crystals > initialCygni.rewardResources.crystals)
        assertEquals(Resources(metal = 2_760.0, gas = 2_070.0, crystals = 1_293.0), initialVela.rewardResources)
        assertEquals(Resources(metal = 2_160.0, gas = 1_620.0, crystals = 1_012.0), initialCygni.rewardResources)

        // Очищаем оба пульсара: через 1 час (6 шагов по 10 мин) респавна ещё нет.
        val cleared = base.copy(
            anomalies = base.anomalies.filterNot {
                it.systemId == "system_vela_x1" || it.systemId == "system_cygni_psr"
            }
        )
        val gameA = LocalAuthoritativeServer(clock = { now }, seed = cleared)
        val gameB = LocalAuthoritativeServer(clock = { now }, seed = cleared)

        repeat(6) {
            now += 600_000L
            gameA.getPlayerState()
            gameB.getPlayerState()
        }
        val after1h = gameA.getPlayerState()
        assertTrue(after1h.anomalies.none { it.systemId == "system_vela_x1" })
        assertTrue(after1h.anomalies.none { it.systemId == "system_cygni_psr" })

        // Доводим время до ровно 6 часов от старта (ещё 30 шагов по 10 мин): оба пульсара возрождаются.
        repeat(30) {
            now += 600_000L
            gameA.getPlayerState()
            gameB.getPlayerState()
        }
        assertEquals(base.serverTimestamp + PULSAR_RESPAWN_WINDOW_MS, now)
        val after6hA = gameA.getPlayerState()
        val after6hB = gameB.getPlayerState()

        val velaA = assertNotNull(after6hA.anomalies.firstOrNull { it.systemId == "system_vela_x1" })
        val cygniA = assertNotNull(after6hA.anomalies.firstOrNull { it.systemId == "system_cygni_psr" })
        val velaB = assertNotNull(after6hB.anomalies.firstOrNull { it.systemId == "system_vela_x1" })
        val cygniB = assertNotNull(after6hB.anomalies.firstOrNull { it.systemId == "system_cygni_psr" })

        assertEquals(velaA, velaB, "Респавн Vela X-1 должен быть детерминированным")
        assertEquals(cygniA, cygniB, "Респавн Cygni-PSR должен быть детерминированным")
        assertTrue(velaA.rewardResources.metal >= 2_760.0 && velaA.rewardResources.metal > cygniA.rewardResources.metal)
        assertTrue(cygniA.rewardResources.metal >= 2_160.0 && cygniA.rewardResources.crystals >= 1_012.0)
        assertTrue(velaA.cosmeticDropChance >= 0.45)
        assertTrue(cygniA.cosmeticDropChance >= 0.45)
    }

    @Test
    fun `species doctrines are 8 percent, biome affinity softened and AI alliances balanced`() {
        val bonuses = listOf(
            FactionBonus.AEGIS_SHIELD_MULTIPLIER,
            FactionBonus.AEGIS_ARMOUR_MULTIPLIER,
            FactionBonus.XYLAR_DAMAGE_MULTIPLIER,
            FactionBonus.VESPERA_PRODUCTION_MULTIPLIER,
            FactionBonus.VESPERA_SPEED_MULTIPLIER
        )
        bonuses.forEach { mult ->
            assertEquals(1.08, mult, 1e-9)
            assertTrue(mult in 1.05..1.08, "Доктрина вида должна быть в коридоре 5–8%: $mult")
        }

        assertEquals(1.08, Economy.biomeAffinityMultiplier(Biome.TERRAN, Faction.AEGIS), 1e-9)
        assertEquals(1.08, Economy.biomeAffinityMultiplier(Biome.TOXIC, Faction.XYLAR), 1e-9)
        assertEquals(1.04, Economy.biomeAffinityMultiplier(Biome.GAS_GIANT, Faction.XYLAR), 1e-9)
        assertEquals(0.92, Economy.biomeAffinityMultiplier(Biome.TERRAN, Faction.XYLAR), 1e-9)
        assertEquals(0.92, Economy.biomeAffinityMultiplier(Biome.VOLCANIC, Faction.AEGIS), 1e-9)

        val seeded = GameStateSeed.newGame(now)
        val countsByAlliance = seeded.alliances.associate { alliance ->
            val memberIds = alliance.members.map { it.playerId }.toSet()
            alliance.id to seeded.planets.count { it.ownerId in memberIds }
        }
        val minBases = countsByAlliance.values.min()
        val maxBases = countsByAlliance.values.max()
        assertTrue(
            maxBases - minBases <= 2,
            "Стартовые базы ИИ-альянсов должны быть сбалансированы (разрыв <= 2): $countsByAlliance"
        )
        assertTrue(minBases >= 6, "Ни один ИИ-альянс не должен стартовать с 4 базами: $countsByAlliance")
    }

    @Test
    fun `flagship limit respects commander level ceiling without HQ or tech bypass`() {
        val rules = BalanceConfig.FlagshipLimitRules()
        for (level in 1..20) {
            val expected = CommanderProgression.maxFlagshipsForLevel(level)
            assertEquals(
                expected,
                rules.combinedLimitFor(maxHqLevel = 15, hasCommandTech = true, commanderLevel = level),
                "HQ 15 + tech не должны обходить лимит Уровня Командира $level"
            )
            assertEquals(
                expected,
                rules.combinedLimitFor(maxHqLevel = 1, hasCommandTech = false, commanderLevel = level),
                "Низкий HQ не должен расходиться с Уровнем Командира $level"
            )
        }

        val base = GameStateSeed.newGame(now)
        val highHqLowLevel = base.copy(
            player = base.player.copy(commanderXp = 0L),
            techTree = TechTreeState(completed = setOf("PLASMA_DRIVES")),
            planets = base.planets.map { p ->
                if (p.id == "planet_helios") {
                    p.copy(slots = p.slots.map { s ->
                        if (s.slotId == 0) s.copy(level = 10) else s
                    })
                } else p
            }
        )
        assertEquals(1, FleetLoadout.empireFlagshipLimit(highHqLowLevel))
    }

    @Test
    fun `cargo route interval, CARGO MK1 hold and commander milestone rewards match V68`() {
        assertEquals(60_000L, BalanceConfig.default().cargoRoutes.minIntervalMs)
        // [V71a] Явная таблица трюма CARGO: MK1 = 3000, MK2 = 7500, MK3 = 15000.
        assertEquals(3_000.0, ShipType(ShipClass.CARGO, ShipTier.MK1).stats.cargoCapacity, 1e-9)

        val expectedRewarded = listOf(4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20)
        expectedRewarded.forEach { level ->
            val milestone = assertNotNull(CommanderProgression.milestoneForLevel(level))
            assertTrue(milestone.hasReward, "Веха ур.$level должна иметь ресурсную награду")
            assertTrue(milestone.rewardMetal > 0.0 && milestone.rewardGas > 0.0 && milestone.rewardCrystals > 0.0)
        }
    }
}
