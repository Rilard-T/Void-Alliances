package com.voidalliances.core.balance

import com.voidalliances.core.combat.CombatOddsRules
import com.voidalliances.core.combat.CombatRules
import com.voidalliances.core.combat.CombatantType
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ScoutFreshness
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tech.TechTreeState
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [V71a] Комплексные тесты первого блока системного ребаланса:
 *  - явная таблица трюма CARGO (3000/7500/15000) и трофейного отсека salvageHold;
 *  - инвариант QA-12 (`cargoCapacity(CARRIER) == 0`, эскорт == 0) и бонус Логистики +15%/ур.;
 *  - пропорциональная обрезка трофеев при переполнении отсека vs 100% вывоз через CARGO при 100% VC/XP;
 *  - топливо GAS на межзвёздные вылеты (0 внутри системы/возврата, −25% с двумя маяками, отказ при нехватке, 50% возврат до прыжка);
 *  - анти-инфляция наград, крутая кривая цен HQ 4+ / MK2–MK3 / Тех 3+, контр-матрица ×1.45 и отсутствие спойлеров;
 *  - `saveSchemaVersion == 2` и обратная совместимость старых JSON-сейвов без новых полей.
 */
class V71aEconomyAndSalvageTest {

    private var now: Long = 1_700_000_000_000L

    @Test
    fun `explicit CARGO and salvageHold tables satisfy tier numbers, QA-12 and Logistics +15 percent per level`() {
        val cfg = BalanceConfig.default()

        // 1. Явная таблица грузового трюма CARGO (MK1=3000, MK2=7500, MK3=15000)
        assertEquals(3_000.0, FleetLoadout.cargoCapacity(mapOf(ShipType(ShipClass.CARGO, ShipTier.MK1) to 1)), 1e-9)
        assertEquals(7_500.0, FleetLoadout.cargoCapacity(mapOf(ShipType(ShipClass.CARGO, ShipTier.MK2) to 1)), 1e-9)
        assertEquals(15_000.0, FleetLoadout.cargoCapacity(mapOf(ShipType(ShipClass.CARGO, ShipTier.MK3) to 1)), 1e-9)

        // 2. QA-12: CARRIER и весь боевой эскорт имеют 0 грузового трюма для обычных перевозок
        for (tier in ShipTier.entries) {
            for (hull in listOf(ShipClass.CARRIER, ShipClass.FIGHTER, ShipClass.INTERCEPTOR, ShipClass.BOMBER)) {
                val ship = ShipType(hull, tier)
                assertEquals(0.0, FleetLoadout.cargoCapacity(mapOf(ship to 3)), 1e-9, "$ship обязан иметь 0 грузового трюма")
                assertEquals(0.0, ship.stats.cargoCapacity, 1e-9, "ShipStats.cargoCapacity для $ship == 0")
            }
        }

        // 3. Явная таблица трофейного отсека salvageHold по всем корпусам и тирам
        val expectedSalvage = mapOf(
            (ShipClass.CARGO to ShipTier.MK1) to 3_000.0,
            (ShipClass.CARGO to ShipTier.MK2) to 7_500.0,
            (ShipClass.CARGO to ShipTier.MK3) to 15_000.0,
            (ShipClass.CARRIER to ShipTier.MK1) to 1_200.0,
            (ShipClass.CARRIER to ShipTier.MK2) to 3_000.0,
            (ShipClass.CARRIER to ShipTier.MK3) to 6_000.0,
            (ShipClass.FIGHTER to ShipTier.MK1) to 350.0,
            (ShipClass.FIGHTER to ShipTier.MK2) to 800.0,
            (ShipClass.FIGHTER to ShipTier.MK3) to 1_600.0,
            (ShipClass.INTERCEPTOR to ShipTier.MK1) to 250.0,
            (ShipClass.INTERCEPTOR to ShipTier.MK2) to 550.0,
            (ShipClass.INTERCEPTOR to ShipTier.MK3) to 1_100.0,
            (ShipClass.BOMBER to ShipTier.MK1) to 150.0,
            (ShipClass.BOMBER to ShipTier.MK2) to 350.0,
            (ShipClass.BOMBER to ShipTier.MK3) to 750.0,
        )
        expectedSalvage.forEach { (key, expected) ->
            val ship = ShipType(key.first, key.second)
            assertEquals(expected, FleetLoadout.salvageCapacity(mapOf(ship to 1)), 1e-9, "Неверный salvageHold для $ship")
        }

        // 4. Жёсткий инвариант: salvageCapacity(CARRIER, tier) < cargoCapacity(CARGO, tier) на всех тирах
        for (tier in ShipTier.entries) {
            val carrierSalvage = FleetLoadout.salvageCapacity(mapOf(ShipType(ShipClass.CARRIER, tier) to 1))
            val cargoHold = FleetLoadout.cargoCapacity(mapOf(ShipType(ShipClass.CARGO, tier) to 1))
            assertTrue(
                carrierSalvage < cargoHold,
                "На тире $tier трофейный отсек флагмана ($carrierSalvage) обязан быть строго меньше трюма CARGO ($cargoHold)"
            )
        }

        // 5. Технология «Логистика» даёт +15% за уровень к salvageCapacity и cargoCapacity
        assertEquals(0.15, cfg.salvageHold.logisticsBonusPerLevel, 1e-9)
        val log1 = TechTreeState(completed = setOf("LOGISTICS_1"))
        val log2 = TechTreeState(completed = setOf("LOGISTICS_1", "LOGISTICS_2"))
        val log3 = TechTreeState(completed = setOf("LOGISTICS_1", "LOGISTICS_2", "LOGISTICS_3"))
        val carrierMk1 = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1)
        val cargoMk1 = mapOf(ShipType(ShipClass.CARGO, ShipTier.MK1) to 1)

        assertEquals(1_200.0 * 1.15, FleetLoadout.salvageCapacity(carrierMk1, log1, cfg), 1e-6)
        assertEquals(1_200.0 * 1.30, FleetLoadout.salvageCapacity(carrierMk1, log2, cfg), 1e-6)
        assertEquals(1_200.0 * 1.45, FleetLoadout.salvageCapacity(carrierMk1, log3, cfg), 1e-6)
        assertEquals(3_000.0 * 1.15, FleetLoadout.cargoCapacity(cargoMk1, log1, cfg), 1e-6)
        assertEquals(3_000.0 * 1.30, FleetLoadout.cargoCapacity(cargoMk1, log2, cfg), 1e-6)
        assertEquals(3_000.0 * 1.45, FleetLoadout.cargoCapacity(cargoMk1, log3, cfg), 1e-6)
    }

    @Test
    fun `single interceptor truncates overflow salvage proportionally while CARGO hauls 100 percent and VC plus XP stay 100 percent`() = runTest {
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val richPeaceful = SpaceAnomaly(
            id = "anom_v71a_rich_cache",
            systemId = home.systemId,
            type = AnomalyType.ASTEROID_CACHE,
            expiresAt = now + 3_600_000L,
            guardFleet = emptyMap(),
            rewardResources = Resources(metal = 1_000.0, gas = 600.0, crystals = 400.0),
            guaranteedVoidCores = 9L,
            guardFaction = Faction.PIRATES
        )

        // Случай 1: одиночный перехватчик (отсек 250 ед.) -> пропорциональная обрезка 250 из 2000 (125 / 75 / 50), VC и XP = 100%
        var clockA = now
        val seedA = base.copy(
            anomalies = listOf(richPeaceful),
            planets = base.planets.map { if (it.id == home.id) it.copy(stationedFleet = mapOf(interceptor to 1)) else it }
        )
        val serverA = LocalAuthoritativeServer(clock = { clockA }, seed = seedA)
        val beforeA = serverA.getPlayerState()
        val launchedA = serverA.raidAnomaly(RaidAnomalyRequest(home.id, richPeaceful.id, mapOf(interceptor to 1)))
        val outA = launchedA.fleets.single()
        clockA = outA.arrivalTime
        val orbitEndsA = serverA.getPlayerState().mission(outA.missionId)!!.orbitEndsAt
        clockA = orbitEndsA
        val afterOrbitA = serverA.getPlayerState()
        val returningA = afterOrbitA.fleets.single()

        assertEquals(MissionStatus.RETURNING, returningA.status)
        assertEquals(250.0, returningA.cargo.totalUnits, 1e-6)
        assertEquals(125.0, returningA.cargo.metal, 1e-6)
        assertEquals(75.0, returningA.cargo.gas, 1e-6)
        assertEquals(50.0, returningA.cargo.crystals, 1e-6)
        assertEquals(beforeA.player.voidCores + 9L, afterOrbitA.player.voidCores)
        assertTrue(afterOrbitA.player.commanderXp > beforeA.player.commanderXp)
        val scoutEventA = afterOrbitA.empireEvents.last { it.kind == EmpireEventKind.ANOMALY_SCOUTED }
        assertTrue(scoutEventA.detail.contains("ОТСЕК ЗАПОЛНЕН"), scoutEventA.detail)

        // Случай 2: один транспорт CARGO MK1 (отсек 3000 ед.) -> 100% вывоз всех 2000 ед. без обрезки
        var clockB = now
        val seedB = base.copy(
            anomalies = listOf(richPeaceful),
            planets = base.planets.map { if (it.id == home.id) it.copy(stationedFleet = mapOf(cargo to 1)) else it }
        )
        val serverB = LocalAuthoritativeServer(clock = { clockB }, seed = seedB)
        val beforeB = serverB.getPlayerState()
        val launchedB = serverB.raidAnomaly(RaidAnomalyRequest(home.id, richPeaceful.id, mapOf(cargo to 1)))
        val outB = launchedB.fleets.single()
        clockB = outB.arrivalTime
        val orbitEndsB = serverB.getPlayerState().mission(outB.missionId)!!.orbitEndsAt
        clockB = orbitEndsB
        val afterOrbitB = serverB.getPlayerState()
        val returningB = afterOrbitB.fleets.single()

        assertEquals(1_000.0, returningB.cargo.metal, 1e-6)
        assertEquals(600.0, returningB.cargo.gas, 1e-6)
        assertEquals(400.0, returningB.cargo.crystals, 1e-6)
        assertEquals(beforeB.player.voidCores + 9L, afterOrbitB.player.voidCores)
        val scoutEventB = afterOrbitB.empireEvents.last { it.kind == EmpireEventKind.ANOMALY_SCOUTED }
        assertFalse(scoutEventB.detail.contains("ОТСЕК ЗАПОЛНЕН"), scoutEventB.detail)
    }

    @Test
    fun `inter-system GAS fuel rules charge inter-system launches, discount 25 percent with dual beacons, block on low GAS and refund 50 percent before warp jump`() = runTest {
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
        val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val sameSysTarget = base.planets.first { it.systemId == home.systemId && it.id != home.id }
        val otherSysTarget = base.planets.first { it.systemId != home.systemId && it.id == "planet_kepler" }

        // 1. Внутрисистемный вылет = 0 GAS
        var clock = now
        val seedRich = base.copy(
            planets = base.planets.map {
                if (it.id == home.id) {
                    it.copy(
                        resources = Resources(metal = 5_000.0, gas = 2_000.0, crystals = 1_000.0, serverTimestamp = now),
                        stationedFleet = mapOf(carrier to 1, fighter to 3, interceptor to 3)
                    )
                } else it
            }
        )
        val serverIntra = LocalAuthoritativeServer(clock = { clock }, seed = seedRich)
        val gasBeforeIntra = serverIntra.getPlayerState().planet(home.id)!!.resources.gas
        val afterIntra = serverIntra.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = sameSysTarget.id,
                missionType = MissionType.SPY,
                ships = mapOf(interceptor to 1)
            )
        )
        assertEquals(0.0, afterIntra.fleets.single().fuelGasSpent, 1e-9)
        assertEquals(gasBeforeIntra, afterIntra.planet(home.id)!!.resources.gas, 1e-6)

        // 2. Межзвёздный вылет списывает GAS; при активных двух маяках скидка 25%
        val fleet = mapOf(carrier to 1, fighter to 3)
        val dist = Economy.distanceUnits(
            from = base.system(home.systemId)!!,
            originCoords = base.planetLocalCoords(home),
            to = base.system(otherSysTarget.systemId)!!,
            targetCoords = base.planetLocalCoords(otherSysTarget)
        )
        val plainFuel = Economy.interSystemFuelCost(fleet, dist, dualBeaconActive = false, balanceConfig = base.balanceConfig)
        val beaconFuel = Economy.interSystemFuelCost(fleet, dist, dualBeaconActive = true, balanceConfig = base.balanceConfig)
        assertTrue(plainFuel >= base.balanceConfig.fuel.minInterSystemGas)
        assertTrue(beaconFuel < plainFuel)
        assertEquals(kotlin.math.ceil(plainFuel * 0.75), beaconFuel, 1.0)

        val serverPlain = LocalAuthoritativeServer(clock = { clock }, seed = seedRich)
        val gasBeforeInter = serverPlain.getPlayerState().planet(home.id)!!.resources.gas
        val launchedInter = serverPlain.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = otherSysTarget.id,
                missionType = MissionType.SPY,
                ships = fleet
            )
        )
        val interMission = launchedInter.fleets.single()
        assertEquals(plainFuel, interMission.fuelGasSpent, 1e-9)
        assertEquals(gasBeforeInter - plainFuel, launchedInter.planet(home.id)!!.resources.gas, 1e-6)

        val seedBeacons = seedRich.copy(
            warpBeacons = mapOf(
                home.systemId to WarpBeaconState(home.systemId, base.player.id, integrity = 100, active = true),
                otherSysTarget.systemId to WarpBeaconState(otherSysTarget.systemId, base.player.id, integrity = 100, active = true)
            )
        )
        assertTrue(WarpBeaconOps.isDualCorridorActive(seedBeacons, home.systemId, otherSysTarget.systemId))
        val serverBeacons = LocalAuthoritativeServer(clock = { clock }, seed = seedBeacons)
        val launchedBeacon = serverBeacons.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = otherSysTarget.id,
                missionType = MissionType.SPY,
                ships = fleet
            )
        )
        assertEquals(beaconFuel, launchedBeacon.fleets.single().fuelGasSpent, 1e-9)

        // 3. Отмена ДО варп-прыжка возвращает ровно 50% потраченного GAS
        val expectedRefund = kotlin.math.floor(plainFuel * 0.50)
        val gasAfterLaunch = launchedInter.planet(home.id)!!.resources.gas
        val cancelledBeforeJump = serverPlain.cancelMission(interMission.missionId)
        assertEquals(gasAfterLaunch + expectedRefund, cancelledBeforeJump.planet(home.id)!!.resources.gas, 1e-6)

        // Отмена ПОСЛЕ входа в варп-прыжок возвращает 0 GAS
        val serverLate = LocalAuthoritativeServer(clock = { clock }, seed = seedRich)
        val launchedLate = serverLate.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = otherSysTarget.id,
                missionType = MissionType.SPY,
                ships = fleet
            )
        )
        val lateMission = launchedLate.fleets.single()
        val duration = lateMission.arrivalTime - lateMission.departureTime
        val midJumpTime = lateMission.departureTime + (duration * (WarpJumpWindow.LEG_FRACTION + 0.15)).toLong()
        assertEquals(
            0.0,
            Economy.cancelFuelRefund(lateMission.fuelGasSpent, lateMission.departureTime, lateMission.arrivalTime, midJumpTime),
            1e-9
        )

        // 4. Нехватка GAS отклоняет межзвёздный старт с понятным русским сообщением
        val seedNoGas = seedRich.copy(
            planets = seedRich.planets.map {
                if (it.id == home.id) it.copy(resources = Resources(metal = 5_000.0, gas = 5.0, crystals = 1_000.0, serverTimestamp = now))
                else it
            }
        )
        val serverPoor = LocalAuthoritativeServer(clock = { clock }, seed = seedNoGas)
        val err = assertFailsWith<GameException> {
            serverPoor.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = home.id,
                    targetPlanetId = otherSysTarget.id,
                    missionType = MissionType.SPY,
                    ships = fleet
                )
            )
        }
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, err.code)
        assertTrue(err.message!!.contains("Недостаточно газа для межзвёздного прыжка"), err.message)
    }

    @Test
    fun `anti-inflation rewards, steep cost curve HQ 4+ and MK2-MK3, 1_45 counters and no-spoiler tactical hint`() {
        val cfg = BalanceConfig.default()

        // 1. Анти-инфляция наград [V71a/V71c]: мирная ~0.4ч, боевая ~0.80ч, пульсар/цитадель ~2.0ч
        assertEquals(0.4, cfg.rewardScaling.peacefulAnomalyHours, 1e-9)
        assertEquals(0.80, cfg.rewardScaling.combatAnomalyHours, 1e-9)
        assertEquals(2.0, cfg.rewardScaling.pulsarCitadelHours, 1e-9)
        assertEquals(540.0, EventSpawnRules.gasAnomalyReward().gas, 1e-9)

        // Вехи и пролог урезаны ~25–30%, но старт HQ 1–2 остаётся комфортным
        val prologueMetalTotal = cfg.prologue.steps.sumOf { it.rewardMetal }
        assertTrue(prologueMetalTotal in 800.0..900.0, "Суммарный MTL пролога: $prologueMetalTotal")
        val milestone10 = assertNotNull(CommanderProgression.milestoneForLevel(10))
        assertEquals(1_100.0, milestone10.rewardMetal, 1e-9)

        // 2. Крутая кривая цен: HQ 1–3 остаются на 1.55×, а уровень 4+ растёт по 1.72×
        val hqLvl1 = Economy.upgradeCost(BuildingType.HQ, 0, cfg).metal
        val hqLvl2 = Economy.upgradeCost(BuildingType.HQ, 1, cfg).metal
        val hqLvl3 = Economy.upgradeCost(BuildingType.HQ, 2, cfg).metal
        val hqLvl4 = Economy.upgradeCost(BuildingType.HQ, 3, cfg).metal
        val hqLvl5 = Economy.upgradeCost(BuildingType.HQ, 4, cfg).metal
        assertEquals(1_200.0, hqLvl1, 1e-9)
        assertEquals(kotlin.math.ceil(1_200.0 * 1.55), hqLvl2, 1e-9)
        assertEquals(kotlin.math.ceil(1_200.0 * 1.55.pow(2.0)), hqLvl3, 1e-9)
        assertTrue(hqLvl4 / hqLvl3 >= 1.70, "Переход на HQ 4 должен идти по крутой ступени (~1.72×): ${hqLvl4 / hqLvl3}")
        assertTrue(hqLvl5 / hqLvl4 >= 1.70, "Переход на HQ 5 должен идти по крутой ступени (~1.72×): ${hqLvl5 / hqLvl4}")

        // MK2–MK3 корабли и апгрейд флагмана усилены, MK1 не тронут
        assertEquals(1.0, ShipTier.MK1.costMultiplier, 1e-9)
        assertTrue(ShipTier.MK2.costMultiplier >= 3.0)
        assertTrue(ShipTier.MK3.costMultiplier >= 7.5)
        val upgradeDiff = FlagshipUpgrade.cost(ShipType(ShipClass.CARRIER, ShipTier.MK1), ShipTier.MK2)
        assertEquals(4_800.0, upgradeDiff.metal, 1e-9)

        // Технология ур. 3 дороже стартовых ур. 1–2
        assertTrue(TechTree.costOf("LOGISTICS_3").metal > TechTree.costOf("LOGISTICS_2").metal * 3.0)
        assertTrue(TechTree.costOf("RAPID_CONSTRUCTION").metal >= 900.0)

        // 3. Контр-матрица ×1.45 и невыгодный матчап ×0.75
        assertEquals(1.45, CombatRules.counterMultiplier(CombatantType.BOMBER, CombatantType.CARRIER), 1e-9)
        assertEquals(1.45, CombatRules.counterMultiplier(CombatantType.BOMBER, CombatantType.ORBITAL_DEFENSE), 1e-9)
        assertEquals(1.45, CombatRules.counterMultiplier(CombatantType.FIGHTER, CombatantType.BOMBER), 1e-9)
        assertEquals(1.45, CombatRules.counterMultiplier(CombatantType.INTERCEPTOR, CombatantType.FIGHTER), 1e-9)
        assertEquals(0.75, CombatRules.counterMultiplier(CombatantType.BOMBER, CombatantType.FIGHTER), 1e-9)
        assertEquals(0.75, CombatRules.counterMultiplier(CombatantType.INTERCEPTOR, CombatantType.CARRIER), 1e-9)

        // 4. Тактическая подсказка работает по разведке и строго БЕЗ спойлеров без разведки
        val bomberGuard = mapOf(ShipType(ShipClass.BOMBER, ShipTier.MK1) to 4)
        val withIntel = CombatOddsRules.tacticalCounterHint(bomberGuard, ScoutFreshness.FRESH, revealAllowed = true)
        assertNotNull(withIntel)
        assertTrue(withIntel.contains("бомбардировщик", ignoreCase = true), withIntel)

        val noRecon = CombatOddsRules.tacticalCounterHint(bomberGuard, ScoutFreshness.NONE, revealAllowed = true)
        assertNull(noRecon, "Без разведки тактическая подсказка не должна спойлерить состав цели")

        val hiddenAnomaly = SpaceAnomaly(
            id = "anom_hidden",
            systemId = "system_sol",
            type = AnomalyType.PIRATE_AMBUSH,
            expiresAt = now + 3_600_000L,
            guardFleet = bomberGuard,
            guardFaction = Faction.PIRATES
        )
        val hiddenOdds = CombatOddsRules.estimateAnomalyBattle(
            anomaly = hiddenAnomaly,
            attackerShips = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1),
            attackerFaction = Faction.AEGIS,
            revealComposition = false
        )
        assertNull(hiddenOdds.tacticalHint, "При скрытом составе охраны (Сканер 0) спойлеры запрещены")
    }

    @Test
    fun `saveSchemaVersion stays 2 and legacy JSON without V71a fields round-trips cleanly`() {
        val state = GameStateSeed.newGame(now)
        assertEquals(2, GameState.CURRENT_SAVE_SCHEMA_VERSION)
        assertEquals(2, state.saveSchemaVersion)

        val encoded = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(state)
        // Имитируем старый сейв без новых блоков V71a (`salvageHold`, `fuel`, `rewardScaling`, `costCurve`).
        val rootObj = LocalAuthoritativeServer.DEFAULT_JSON.parseToJsonElement(encoded).jsonObject
        val balanceObj = rootObj["balanceConfig"]!!.jsonObject
        val legacyBalance = JsonObject(
            balanceObj.filterKeys { it !in setOf("salvageHold", "fuel", "rewardScaling", "costCurve") }
        )
        val strippedLegacyJson = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(
            JsonObject(rootObj + ("balanceConfig" to legacyBalance))
        )

        val decoded = LocalAuthoritativeServer.DEFAULT_JSON.decodeFromString<GameState>(strippedLegacyJson)
        assertEquals(2, decoded.saveSchemaVersion)
        assertEquals(3_000.0, decoded.balanceConfig.salvageHold.cargoMk1, 1e-9)
        assertEquals(1_200.0, decoded.balanceConfig.salvageHold.carrierMk1, 1e-9)
        assertEquals(0.25, decoded.balanceConfig.fuel.dualBeaconDiscount, 1e-9)
        assertEquals(1.95, decoded.balanceConfig.costCurve.midLateUpgradeGrowth, 1e-9)
    }
}
