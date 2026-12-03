package com.voidalliances.core.combat

import com.voidalliances.core.model.CosmeticLoadout
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType

/**
 * Тестовая 3D-сцена боя (Battle Sandbox) с участием кораблей всех трёх фракций
 * (AEGIS, KRYOS, VESPERA) и четырёх классов корпусов (INTERCEPTOR, FIGHTER,
 * BOMBER, CARRIER) для мгновенной проверки 3D-моделей, текстур и эффектов.
 */
object BattleSandbox {

    fun createThreeFactionReplay(): BattleReplay {
        val classes = listOf(
            ShipClass.INTERCEPTOR,
            ShipClass.FIGHTER,
            ShipClass.BOMBER,
            ShipClass.CARRIER,
        )
        val events = mutableListOf<BattleVisualEvent>()
        events += PhaseTransition(timestampMs = 0L, newPhase = BattlePhase.ORBITAL_BATTLE)

        val attackerSquads = mutableListOf<String>()
        val defenderSquads = mutableListOf<String>()

        fun addSquad(
            faction: Faction,
            shipClass: ShipClass,
            side: BattleSide,
            laneIndex: Int,
            startX: Double,
            endX: Double,
            zOffset: Double,
            yOffset: Double,
            timestampMs: Long,
        ) {
            val squadId = "sandbox_${faction.name.lowercase()}_${shipClass.name.lowercase()}"
            if (side == BattleSide.ATTACKER) attackerSquads += squadId else defenderSquads += squadId
            val c1 = TrajectoryPoint(startX * 0.65, yOffset + 8.0, zOffset * 0.85)
            val c2 = TrajectoryPoint(endX * 0.70, yOffset * 0.6, zOffset * 0.95)
            events += SquadManeuver(
                timestampMs = timestampMs,
                squadId = squadId,
                side = side,
                shipType = ShipType(shipClass, ShipTier.MK1),
                trajectoryControlPoints = listOf(
                    TrajectoryPoint(startX, yOffset, zOffset * 0.6),
                    c1,
                    c2,
                    TrajectoryPoint(endX, yOffset * 0.4, zOffset),
                ),
                durationMs = 1_400L,
                faction = faction,
            )
            val _unused = laneIndex
        }

        // AEGIS (левый фланг атакующих)
        classes.forEachIndexed { idx, hull ->
            addSquad(
                faction = Faction.AEGIS,
                shipClass = hull,
                side = BattleSide.ATTACKER,
                laneIndex = idx,
                startX = -220.0 - idx * 18.0,
                endX = -30.0 - idx * 10.0,
                zOffset = -65.0 + idx * 18.0,
                yOffset = (idx - 1.5) * 14.0,
                timestampMs = 40L + idx * 40L,
            )
        }

        // VESPERA (правый фланг атакующих)
        classes.forEachIndexed { idx, hull ->
            addSquad(
                faction = Faction.VESPERA,
                shipClass = hull,
                side = BattleSide.ATTACKER,
                laneIndex = idx,
                startX = -210.0 - idx * 16.0,
                endX = -22.0 - idx * 12.0,
                zOffset = 22.0 + idx * 18.0,
                yOffset = (1.5 - idx) * 14.0,
                timestampMs = 200L + idx * 40L,
            )
        }

        // KRYOS (линия обороны)
        classes.forEachIndexed { idx, hull ->
            addSquad(
                faction = Faction.KRYOS,
                shipClass = hull,
                side = BattleSide.DEFENDER,
                laneIndex = idx,
                startX = 210.0 + idx * 18.0,
                endX = 36.0 + idx * 12.0,
                zOffset = -48.0 + idx * 32.0,
                yOffset = ((idx % 2) * 2 - 1) * 18.0,
                timestampMs = 360L + idx * 40L,
            )
        }

        val defenderTurretSquadId = "defender_orbital_defense"
        val weaponStyles = listOf(
            WeaponStyle.LASER,
            WeaponStyle.PLASMA,
            WeaponStyle.MISSILE,
            WeaponStyle.POINT_DEFENSE,
        )
        // Серия залпов, попаданий по щитам и взрывов (включая 2 орбитальные пушки защитника)
        for (wave in 0 until 10) {
            val t = 900L + wave * 780L
            attackerSquads.forEachIndexed { i, atkId ->
                val defId = if (wave % 3 == 0 && i == 2) defenderTurretSquadId else defenderSquads[(i + wave) % defenderSquads.size]
                val style = weaponStyles[i % weaponStyles.size]
                events += WeaponFire(
                    timestampMs = t + i * 35L,
                    attackerSquadId = atkId,
                    targetSquadId = defId,
                    weaponStyle = style,
                    vfxSkinId = if (i % 2 == 0) "weapon_plasma_violet" else "trail_ion_blue",
                )
                events += ShieldImpact(
                    timestampMs = t + i * 35L + 90L,
                    targetSquadId = defId,
                    hitIntensity = 0.65 + (wave % 3) * 0.12,
                    remainingShieldRatio = (1.0 - wave * 0.10).coerceAtLeast(0.02),
                )
            }
            // Ответный огонь орбитальной обороны защитников
            val turretTarget = attackerSquads[wave % attackerSquads.size]
            events += WeaponFire(
                timestampMs = t + 180L,
                attackerSquadId = defenderTurretSquadId,
                targetSquadId = turretTarget,
                weaponStyle = WeaponStyle.ORBITAL_CANNON,
                vfxSkinId = "shield_hex_amber",
            )
            events += ShieldImpact(
                timestampMs = t + 260L,
                targetSquadId = turretTarget,
                hitIntensity = 0.72,
                remainingShieldRatio = (1.0 - wave * 0.09).coerceAtLeast(0.08),
            )
            defenderSquads.forEachIndexed { i, defId ->
                val atkId = attackerSquads[(i + wave * 2) % attackerSquads.size]
                val style = weaponStyles[(i + 1) % weaponStyles.size]
                events += WeaponFire(
                    timestampMs = t + 260L + i * 45L,
                    attackerSquadId = defId,
                    targetSquadId = atkId,
                    weaponStyle = style,
                    vfxSkinId = "shield_hex_amber",
                )
                events += ShieldImpact(
                    timestampMs = t + 260L + i * 45L + 90L,
                    targetSquadId = atkId,
                    hitIntensity = 0.55 + (wave % 2) * 0.2,
                    remainingShieldRatio = (1.0 - wave * 0.08).coerceAtLeast(0.08),
                )
            }
            when (wave) {
                2 -> events += UnitDestroyed(t + 420L, defenderSquads[0], unitsLost = 1, explosionScale = 0.75)
                3 -> events += UnitDestroyed(t + 540L, attackerSquads[0], unitsLost = 1, explosionScale = 0.75)
                4 -> events += UnitDestroyed(t + 420L, defenderSquads[2], unitsLost = 1, explosionScale = 0.85)
                6 -> {
                    events += UnitDestroyed(t + 420L, defenderSquads[1], unitsLost = 1, explosionScale = 0.80)
                    events += UnitDestroyed(t + 500L, defenderTurretSquadId, unitsLost = 1, explosionScale = 0.90)
                }
                7 -> events += UnitDestroyed(t + 540L, attackerSquads[3], unitsLost = 1, explosionScale = 0.95)
                8 -> events += UnitDestroyed(t + 420L, defenderSquads[3], unitsLost = 1, explosionScale = 1.00)
            }
        }

        val survivingAttacker = mapOf(
            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2,
            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
            ShipType(ShipClass.BOMBER, ShipTier.MK1) to 2,
            ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
        )
        val attackerLosses = BattleLosses(
            ships = mapOf(
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1,
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
            )
        )
        val survivingDefender = mapOf(
            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 1,
        )
        val defenderLosses = BattleLosses(
            ships = mapOf(
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 1,
                ShipType(ShipClass.BOMBER, ShipTier.MK1) to 1,
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
            ),
            orbitalDefenseUnits = 1,
        )

        val report = BattleReport(
            battleId = "sandbox_3factions_demo",
            planetId = "planet_helios",
            seed = 42L,
            attackerPlayerId = "player_local",
            defenderPlayerId = "player_rival",
            winnerId = "player_local",
            isPlanetCaptured = false,
            attackerLosses = attackerLosses,
            defenderLosses = defenderLosses,
            lootedResources = Resources(metal = 1_200.0, gas = 550.0, crystals = 140.0),
            rewardVoidCores = 12L,
            cosmeticLoadouts = BattleCosmetics(
                attacker = CosmeticLoadout(weaponVfxId = "weapon_plasma_violet"),
                defender = CosmeticLoadout(shieldVfxId = "shield_hex_amber"),
            ),
            events = events.sortedBy { it.timestampMs },
            spaceRounds = 8,
            groundRounds = 0,
            survivingAttackerShips = survivingAttacker,
            survivingDefenderShips = survivingDefender.filterValues { it > 0 },
            survivingDefenderTurrets = 1,
        )
        return BattleReplay(
            report = report,
            availableCameraModes = BattleCameraMode.entries,
            durationMs = 9_600L,
        )
    }

    /**
     * Тестовый бой «Космос + Десант» с орбитальной обороной, флотами и наземными
     * армиями обеих сторон. Использует CombatEngine для реалистичного результата.
     */
    fun createPlanetAssaultReplay(): BattleReplay {
        val engine = CombatEngine()
        val planet = Planet(
            id = "planet_assault_test",
            systemId = "system_sol",
            ownerId = "defender",
            name = "Assault Test",
            biome = Biome.DESERT,
            resources = Resources(metal = 1_000.0, gas = 500.0, crystals = 100.0),
            slots = listOf(BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID, type = BuildingType.ORBITAL_DEFENSE, level = 2)),
            garrison = mapOf(TroopType.INFANTRY to 20, TroopType.MECH to 5),
            stationedFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2)
        )
        val attacker = BattleForce(
            playerId = "player_local",
            faction = Faction.VESPERA,
            ships = mapOf(
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 4,
                ShipType(ShipClass.BOMBER, ShipTier.MK1) to 2,
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1
            ),
            troops = mapOf(
                TroopType.INFANTRY to 30,
                TroopType.MECH to 10,
                TroopType.SIEGE_TANK to 5
            )
        )
        val resolution = engine.resolve(
            BattleSetup(
                planet = planet,
                attacker = attacker,
                defenderPlayerId = "defender",
                defenderFaction = Faction.AEGIS,
                seed = 42L
            )
        )
        return resolution.report.toReplay()
    }
}
