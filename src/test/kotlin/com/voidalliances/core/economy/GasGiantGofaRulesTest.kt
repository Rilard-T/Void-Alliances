package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.combat.CombatOddsRules
import com.voidalliances.core.combat.CombatOddsVerdict
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GasGiantGofaRulesTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `all seeded gas giants are non-colonizable non-capturable and have no buildings`() {
        val state = GameStateSeed.newGame(now)
        val giants = state.planets.filter { it.biome == Biome.GAS_GIANT }
        assertTrue(giants.isNotEmpty(), "В Галактике должны быть газовые гиганты")
        giants.forEach { giant ->
            assertFalse(giant.isColonizable, "${giant.id} не должен колонизироваться")
            assertFalse(giant.isCapturable, "${giant.id} не должен захватываться")
            assertEquals(null, giant.ownerId, "${giant.id} не должен иметь владельца")
            assertTrue(giant.slots.isEmpty(), "${giant.id} не должен иметь сетку застройки")
            assertTrue(PlanetBuildingRules.slotIds(giant).isEmpty())
            assertTrue(PlanetBuildingRules.allowedBuildTypes(giant).isEmpty())
        }
    }

    @Test
    fun `gas giant cannot be colonized captured or built upon`() = runTest {
        val base = GameStateSeed.newGame(now)
        val giant = Planet(
            id = "planet_gofa_giant",
            systemId = "system_sol",
            ownerId = base.player.id,
            name = "GOFA Giant",
            biome = Biome.GAS_GIANT,
            orbit = 8,
            resources = Resources(metal = 9_000.0, gas = 9_000.0, crystals = 9_000.0, serverTimestamp = now)
        )
        val neutralGiant = giant.copy(
            id = "planet_gofa_neutral_giant",
            ownerId = "npc_giant",
            orbit = 9
        )
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + giant + neutralGiant)
        )
        val buildError = assertFailsWith<Exception> {
            game.startUpgrade(giant.id, slotId = 0, buildingType = BuildingType.GAS_EXTRACTOR)
        }
        assertTrue(buildError.message.orEmpty().contains("газовом гиганте"))

        val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val colonize = assertFailsWith<Exception> {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = giant.id,
                    missionType = MissionType.COLONIZE,
                    ships = mapOf(carrier to 1)
                )
            )
        }
        assertTrue(colonize.message.orEmpty().contains("неколонизируем"))
        val attack = assertFailsWith<Exception> {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = "planet_helios",
                    targetPlanetId = neutralGiant.id,
                    missionType = MissionType.ATTACK,
                    ships = mapOf(carrier to 1, fighter to 2),
                    troops = mapOf(TroopType.INFANTRY to 20)
                )
            )
        }
        assertTrue(attack.message.orEmpty().contains("нельзя захватить"))

        val odds = CombatOddsRules.estimatePlanetAssault(
            planet = giant,
            attackerShips = mapOf(carrier to 1, fighter to 10),
            attackerTroops = mapOf(TroopType.INFANTRY to 30),
            attackerFaction = Faction.VESPERA,
            defenderFaction = Faction.AEGIS
        )
        assertEquals(CombatOddsVerdict.CRITICAL, odds.verdict)
        assertTrue(odds.advice.contains("нельзя захватить"))
        assertFalse(odds.advice.contains("GOFA"))

        val resolution = CombatEngine().resolve(
            BattleSetup(
                planet = giant.copy(ownerId = "npc_x", stationedFleet = mapOf(fighter to 1)),
                attacker = BattleForce(
                    playerId = base.player.id,
                    faction = Faction.VESPERA,
                    ships = mapOf(carrier to 1, fighter to 6),
                    troops = mapOf(TroopType.INFANTRY to 20)
                ),
                defenderPlayerId = "npc_x",
                defenderFaction = Faction.AEGIS,
                seed = 5L
            )
        )
        assertFalse(resolution.report.isPlanetCaptured)
        assertFalse(resolution.report.orbitalCapture)
    }

    @Test
    fun `gas giants deterministically increase rich gas anomaly spawn chance`() {
        StarClass.entries.forEach { starClass ->
            val without = EventSpawnRules.gasAnomalyChance(starClass, 0)
            val withGiant = EventSpawnRules.gasAnomalyChance(starClass, 2)
            assertTrue(
                withGiant > without,
                "Класс $starClass: шанс газовой аномалии $withGiant должен быть выше $without"
            )
        }
        // Детерминизм таблицы выбора типа аномалии.
        repeat(50) { roll ->
            val typeA = EventSpawnRules.rollAnomalyType(StarClass.PULSAR, 2, roll)
            val typeB = EventSpawnRules.rollAnomalyType(StarClass.PULSAR, 2, roll)
            assertEquals(typeA, typeB)
        }
        val gasWithGiants = (0 until 1000).count {
            EventSpawnRules.rollAnomalyType(StarClass.G, 2, it) == AnomalyType.GAS_ANOMALY
        }
        val gasWithout = (0 until 1000).count {
            EventSpawnRules.rollAnomalyType(StarClass.G, 0, it) == AnomalyType.GAS_ANOMALY
        }
        assertTrue(gasWithGiants > gasWithout, "Газовые гиганты должны повышать частоту GAS_ANOMALY")

        // В стартовом сиде рядом с гигантами есть богатые газовые аномалии.
        val state = GameStateSeed.newGame(now)
        val gasAnomalies = state.anomalies.filter { it.type == AnomalyType.GAS_ANOMALY }
        assertTrue(gasAnomalies.isNotEmpty(), "Должны быть засеяны газовые аномалии у гигантов")
        gasAnomalies.forEach { anomaly ->
            assertTrue(
                state.planets.any { it.systemId == anomaly.systemId && it.biome == Biome.GAS_GIANT },
                "Газовая аномалия ${anomaly.id} должна быть в системе с газовым гигантом"
            )
            assertEquals(0.0, anomaly.rewardResources.metal, 1e-9)
            assertEquals(0.0, anomaly.rewardResources.crystals, 1e-9)
            assertTrue(anomaly.rewardResources.gas > 0.0, "Газовая аномалия даёт разовый пакет GAS")
            assertTrue(anomaly.isPeaceful, "Газовая экспедиция — мирный сигнал без боя")
        }
        // [V71a] Никаких складов/перевозок: награда — прямой пакет GAS (~0.4 ч от HQ 1 пола).
        assertEquals(
            EventSpawnRules.gasAnomalyReward(),
            Resources(metal = 0.0, gas = 540.0, crystals = 0.0),
            "Пакет GAS должен быть фиксированным и детерминированным"
        )
    }
}
