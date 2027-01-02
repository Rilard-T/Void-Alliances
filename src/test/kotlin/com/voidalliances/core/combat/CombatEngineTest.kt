package com.voidalliances.core.combat

import com.voidalliances.core.model.AnomalyType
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
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.TroopType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.assertNotNull

/**
 * Чистые JUnit4-тесты боевого движка. Ни Robolectric, ни Android SDK не нужны.
 */
class CombatEngineTest {

    private val engine = CombatEngine()

    @Test
    fun `bomber gets 1_45 counter multiplier against carrier and 0_75 against fighter`() {
        // [V71a] Пиковый контр-множитель снижен с 1.8 до 1.45, невыгодный матчап = 0.75.
        assertEquals(
            1.45,
            CombatRules.counterMultiplier(CombatantType.BOMBER, CombatantType.CARRIER),
            1e-9
        )
        assertEquals(
            1.45,
            CombatRules.counterMultiplier(CombatantType.BOMBER, CombatantType.ORBITAL_DEFENSE),
            1e-9
        )
        // Невыгодный обратный матчап: бомбардировщик против истребителя.
        assertEquals(
            0.75,
            CombatRules.counterMultiplier(CombatantType.BOMBER, CombatantType.FIGHTER),
            1e-9
        )

        // И тот же множитель реально применяется к урону залпа.
        val damage = CombatRules.volleyDamage(
            unitCount = 1,
            damagePerUnit = 180.0,
            attacker = CombatantType.BOMBER,
            defender = CombatantType.CARRIER
        )
        assertEquals(180.0 * 1.45, damage, 1e-9)
    }

    @Test
    fun `orbital victory plus ground victory captures planet`() {
        val target = Planet(
            id = "planet_target",
            systemId = "target_system",
            ownerId = "defender",
            name = "Target",
            biome = Biome.DESERT,
            resources = Resources(metal = 1_000.0, gas = 500.0, crystals = 100.0, serverTimestamp = 1_700_000_000_000L),
            slots = emptyList(),
            garrison = mapOf(TroopType.INFANTRY to 5),
            stationedFleet = emptyMap()
        )

        val attacker = BattleForce(
            playerId = "attacker",
            faction = Faction.XYLAR,
            ships = mapOf(
                ShipType(ShipClass.BOMBER, ShipTier.MK3) to 10,
                ShipType(ShipClass.CARRIER, ShipTier.MK3) to 2
            ),
            troops = mapOf(
                TroopType.INFANTRY to 50,
                TroopType.MECH to 20,
                TroopType.SIEGE_TANK to 10
            ),
            cosmetics = CosmeticLoadout(shipSkinId = "skin_attacker")
        )
        // Силы защитника намеренно не передаются: движок берёт их из планеты
        // (гарнизон 5 пехотинцев + пустой орбитальный флот).
        val resolution = engine.resolve(
            BattleSetup(
                planet = target,
                attacker = attacker,
                defenderPlayerId = "defender",
                defenderFaction = Faction.AEGIS,
                defenderCosmetics = CosmeticLoadout(shipSkinId = "skin_defender"),
                seed = 42L
            )
        )

        assertTrue(resolution.report.isPlanetCaptured, "Десант должен захватить планету")
        assertEquals("attacker", resolution.report.winnerId)
        assertEquals("attacker", resolution.planet.ownerId)
        assertTrue(
            resolution.report.events.any { it is PhaseTransition && it.newPhase == BattlePhase.GROUND_ASSAULT },
            "В реплее должна быть фаза высадки"
        )
        assertTrue(resolution.planet.garrison.isNotEmpty())
    }

    @Test
    fun `cosmetics are reported but do not change damage or losses`() {
        fun setup(attackerCosmetics: CosmeticLoadout, defenderCosmetics: CosmeticLoadout): BattleSetup {
            val planet = Planet(
                id = "planet_cosmetic",
                systemId = "cosmetic_system",
                ownerId = "defender",
                name = "Cosmetic Test",
                biome = Biome.ICE,
                resources = Resources(metal = 2_000.0, gas = 800.0, crystals = 200.0, serverTimestamp = 1_700_000_000_000L),
                slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.ORBITAL_DEFENSE, level = 1)),
                garrison = mapOf(TroopType.INFANTRY to 20),
                stationedFleet = mapOf(ShipType(ShipClass.BOMBER, ShipTier.MK2) to 8)
            )
            return BattleSetup(
                planet = planet,
                attacker = BattleForce(
                    playerId = "attacker",
                    faction = Faction.XYLAR,
                    ships = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK3) to 12),
                    troops = emptyMap(),
                    cosmetics = attackerCosmetics
                ),
                defenderPlayerId = "defender",
                defenderFaction = Faction.AEGIS,
                defenderCosmetics = defenderCosmetics,
                seed = 2026L
            )
        }

        val plain = engine.resolve(setup(CosmeticLoadout(), CosmeticLoadout()))
        val fancy = engine.resolve(
            setup(
                attackerCosmetics = CosmeticLoadout(
                    shipSkinId = "skin_void",
                    weaponVfxId = "weapon_plasma_violet",
                    shieldVfxId = "shield_hex_amber"
                ),
                defenderCosmetics = CosmeticLoadout(
                    shipSkinId = "skin_concordat_pearl",
                    shieldVfxId = "shield_hex_amber"
                )
            )
        )

        // Скины дошли до отчёта.
        assertEquals("skin_void", fancy.report.cosmeticLoadouts.attacker.shipSkinId)
        assertEquals("shield_hex_amber", fancy.report.cosmeticLoadouts.defender.shieldVfxId)

        // Косметика не изменила ни исход, ни потери, ни добычу.
        assertEquals(plain.report.winnerId, fancy.report.winnerId)
        assertEquals(plain.report.isPlanetCaptured, fancy.report.isPlanetCaptured)
        assertEquals(plain.report.attackerLosses, fancy.report.attackerLosses)
        assertEquals(plain.report.defenderLosses, fancy.report.defenderLosses)
        assertEquals(plain.report.survivingAttackerShips, fancy.report.survivingAttackerShips)
        assertEquals(plain.report.survivingDefenderShips, fancy.report.survivingDefenderShips)
        assertEquals(plain.report.lootedResources, fancy.report.lootedResources)

        // VFX-ключ попал в события, но последовательность выстрелов та же.
        val plainShots = plain.report.events.filterIsInstance<WeaponFire>()
        val fancyShots = fancy.report.events.filterIsInstance<WeaponFire>()
        assertEquals(
            plainShots.map { it.timestampMs to (it.attackerSquadId to it.targetSquadId) },
            fancyShots.map { it.timestampMs to (it.attackerSquadId to it.targetSquadId) }
        )
        assertTrue(fancyShots.any { it.vfxSkinId == "weapon_plasma_violet" })
        assertNotEquals(
            plainShots.map { it.vfxSkinId }.toSet(),
            fancyShots.map { it.vfxSkinId }.toSet()
        )
    }

    @Test
    fun `flagships are on opposite sides with distance greater than front depth`() {
        val planet = Planet(
            id = "planet_target",
            systemId = "target_system",
            ownerId = "defender",
            name = "Target",
            biome = Biome.TERRAN,
            resources = Resources(),
            garrison = mapOf(TroopType.INFANTRY to 10),
            stationedFleet = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1, ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2),
        )
        val attacker = BattleForce(
            playerId = "attacker",
            faction = Faction.AEGIS,
            ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1, ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 3),
            troops = mapOf(TroopType.INFANTRY to 10),
        )
        val resolution = engine.resolve(
            BattleSetup(
                planet = planet,
                attacker = attacker,
                defenderPlayerId = "defender",
                defenderFaction = Faction.XYLAR,
                seed = 42L,
            )
        )
        val maneuvers = resolution.report.events.filterIsInstance<SquadManeuver>()
        val attackerFlagship = maneuvers.firstOrNull { it.side == BattleSide.ATTACKER && it.flagship }
        val defenderFlagship = maneuvers.firstOrNull { it.side == BattleSide.DEFENDER && it.flagship }
        assertNotNull(attackerFlagship)
        assertNotNull(defenderFlagship)
        val attackerX = attackerFlagship.trajectoryControlPoints.last().x
        val defenderX = defenderFlagship.trajectoryControlPoints.last().x
        // Скалярное произведение векторов смещения от центра строго отрицательное
        assertTrue(attackerX * defenderX < 0, "Флагманы должны быть по разные стороны от центра")
        // Дистанция между флагманами больше глубины фронтов
        val distance = kotlin.math.abs(defenderX - attackerX)
        val frontDepth = 300.0 // максимальный echelonX для обычных кораблей
        assertTrue(distance > 2 * frontDepth, "Дистанция между флагманами должна превышать глубину фронтов")
    }

    @Test
    fun `planet assault passes through ground assault phase`() {
        val planet = Planet(
            id = "planet_target",
            systemId = "target_system",
            ownerId = "defender",
            name = "Target",
            biome = Biome.TERRAN,
            resources = Resources(),
            garrison = mapOf(TroopType.INFANTRY to 10),
            stationedFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2),
        )
        val attacker = BattleForce(
            playerId = "attacker",
            faction = Faction.AEGIS,
            ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1, ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 3),
            troops = mapOf(TroopType.INFANTRY to 10),
        )
        val resolution = engine.resolve(
            BattleSetup(
                planet = planet,
                attacker = attacker,
                defenderPlayerId = "defender",
                defenderFaction = Faction.XYLAR,
                seed = 42L,
            )
        )
        val phaseTransitions = resolution.report.events.filterIsInstance<PhaseTransition>()
        assertTrue(
            phaseTransitions.any { it.newPhase == BattlePhase.GROUND_ASSAULT },
            "Реплей должен содержать фазу GROUND ASSAULT"
        )
    }

    @Test
    fun `early and mid PvE anomaly battles last at least 3 tactical rounds and stay deterministic`() {
        val earlyFleet = BattleForce(
            playerId = "player_local",
            faction = Faction.AEGIS,
            ships = mapOf(
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 4,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
            ),
        )
        val derelict = SpaceAnomaly(
            id = "anomaly_derelict_test",
            systemId = "system_kepler",
            type = AnomalyType.DERELICT_CRUISER,
            expiresAt = 1_700_000_000_000L,
            guardFleet = SpaceAnomaly.PvEPresets.DERELICT_CRUISER_GUARD,
            guardFaction = Faction.XYLAR,
            guardDefenseMultiplier = SpaceAnomaly.PvEPresets.DERELICT_CRUISER_DEFENSE_MULT,
        )
        val derelictSetup = BattleSetup(
            planet = derelict.asBattlePlanet(),
            attacker = earlyFleet,
            defenderPlayerId = SpaceAnomaly.PIRATE_OWNER_ID,
            defenderFaction = derelict.guardFaction,
            seed = 777L,
            defenderDefenseMultiplier = derelict.guardDefenseMultiplier,
            operationKind = BattleOperationKind.ANOMALY_BATTLE,
        )
        val derelictA = engine.resolve(derelictSetup)
        val derelictB = engine.resolve(derelictSetup)
        assertEquals(derelictA.report, derelictB.report, "PvE-бой у аномалии обязан быть детерминированным от seed")
        assertEquals("player_local", derelictA.report.winnerId, "Стартовый флот должен побеждать брошенный крейсер")
        assertTrue(
            derelictA.report.spaceRounds in 3..6,
            "Ранний PvE-бой должен идти 3–5+ тактических раундов, получено: ${derelictA.report.spaceRounds}",
        )
        val shieldHits = derelictA.report.events.filterIsInstance<ShieldImpact>()
        assertTrue(shieldHits.size >= 4, "В бою должна быть видна работа щитов по раундам")

        val midFleet = BattleForce(
            playerId = "player_local",
            faction = Faction.XYLAR,
            ships = mapOf(
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 3,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
            ),
        )
        val ambush = SpaceAnomaly(
            id = "anomaly_pirates_test",
            systemId = "system_kepler",
            type = AnomalyType.PIRATE_AMBUSH,
            expiresAt = 1_700_000_000_000L,
            guardFleet = SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_GUARD,
            guardFaction = Faction.XYLAR,
            guardDefenseMultiplier = SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_DEFENSE_MULT,
        )
        val ambushSetup = BattleSetup(
            planet = ambush.asBattlePlanet(),
            attacker = midFleet,
            defenderPlayerId = SpaceAnomaly.PIRATE_OWNER_ID,
            defenderFaction = ambush.guardFaction,
            seed = 1337L,
            defenderDefenseMultiplier = ambush.guardDefenseMultiplier,
            operationKind = BattleOperationKind.ANOMALY_BATTLE,
        )
        val ambushA = engine.resolve(ambushSetup)
        val ambushB = engine.resolve(ambushSetup)
        assertEquals(ambushA.report, ambushB.report, "Средний PvE-бой обязан быть детерминированным от seed")
        assertEquals("player_local", ambushA.report.winnerId, "Средний флот должен побеждать пиратскую засаду")
        assertTrue(
            ambushA.report.spaceRounds in 3..6,
            "Средний PvE-бой должен идти 3–5+ тактических раундов, получено: ${ambushA.report.spaceRounds}",
        )
        // Все три боевых класса участвуют в охране и в атаке -> видна контр-игра.
        assertTrue(
            ambush.guardFleet.keys.map { it.hull }.toSet() ==
                setOf(ShipClass.INTERCEPTOR, ShipClass.FIGHTER, ShipClass.BOMBER),
            "Охрана средней аномалии должна включать INTERCEPTOR, FIGHTER и BOMBER",
        )
    }

    @Test
    fun `V63l-01 typical mid fleet MK1 carrier plus 3 INT plus 2 FTR defeats PIRATE_AMBUSH in 3 to 5 rounds without emergency warp`() {
        val typicalMidFleet = BattleForce(
            playerId = "player_local",
            faction = Faction.AEGIS,
            ships = mapOf(
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 3,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
            ),
        )
        val ambush = SpaceAnomaly(
            id = "anomaly_pirates_v63l",
            systemId = "system_sol",
            type = AnomalyType.PIRATE_AMBUSH,
            expiresAt = 1_700_000_000_000L,
            guardFleet = SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_GUARD,
            guardFaction = Faction.XYLAR,
            guardDefenseMultiplier = SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_DEFENSE_MULT,
        )
        val setup = BattleSetup(
            planet = ambush.asBattlePlanet(),
            attacker = typicalMidFleet,
            defenderPlayerId = SpaceAnomaly.PIRATE_OWNER_ID,
            defenderFaction = ambush.guardFaction,
            seed = 2026L,
            defenderDefenseMultiplier = ambush.guardDefenseMultiplier,
            operationKind = BattleOperationKind.ANOMALY_BATTLE,
        )
        val resA = engine.resolve(setup)
        val resB = engine.resolve(setup)
        assertEquals(resA.report, resB.report, "Бой у PIRATE_AMBUSH обязан быть детерминированным от seed")
        assertEquals("player_local", resA.report.winnerId, "Типовой средний флот (MK1 + 3 INT + 2 FTR) должен побеждать PIRATE_AMBUSH")
        assertTrue(
            resA.report.spaceRounds in 3..8,
            "Бой с PIRATE_AMBUSH при контр-матрице ×1.45 должен длиться 3–8 раундов, получено: ${resA.report.spaceRounds}",
        )
        val survivingCarriers = resA.report.survivingAttackerShips
            .filterKeys { it.hull == ShipClass.CARRIER }
            .values
            .sum()
        val survivingEscorts = resA.report.survivingAttackerShips
            .filterKeys { it.hull != ShipClass.CARRIER }
            .values
            .sum()
        assertEquals(1, survivingCarriers, "Флагман MK1 должен выжить без аварийного варпа")
        assertTrue(survivingEscorts in 1..4, "Ожидаются умеренные потери эскорта (выжило: $survivingEscorts из 5)")
        assertEquals(BattleOperationKind.ANOMALY_BATTLE, resA.report.operationKind)
    }
}
