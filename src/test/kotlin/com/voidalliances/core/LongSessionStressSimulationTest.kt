package com.voidalliances.core

import com.voidalliances.core.alliance.AllianceAi
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.contracts.ContractStatus
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.raid.PirateCitadelOps
import com.voidalliances.core.raid.RaidResolver
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.tech.TechTree
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Детерминированная стресс-симуляция 100 игровых циклов (экономика, очереди
 * строек/исследований, варп-перелёты, контракты NPC, ИИ-фракции и пираты).
 */
class LongSessionStressSimulationTest {

    private val startNow = 1_700_000_000_000L
    private val cycleStepMs = 10 * 60_000L // 10 минут на цикл -> 100 циклов = ~16.7 часов

    private data class SimulationDigest(
        val finalResources: Map<String, Resources>,
        val finalBuildingLevels: Map<String, Int>,
        val completedTechs: Set<String>,
        val completedContracts: Int,
        val totalMissionsLaunched: Int,
        val totalUpgradesStarted: Int,
        val totalResearchStarted: Int,
        val totalShipsOrdered: Int,
        val aiChatMessages: Int,
        val aiMembers: Int,
        val pirateEventsSeen: Int,
        val finalVoidCores: Long,
        val productionMetalPerSec: Double,
    )

    private fun buildStressSeed(faction: Faction): GameState {
        val base = GameStateSeed.newGame(startNow)
        val home = base.planet("planet_helios")!!.copy(
            resources = Resources(metal = 6_000.0, gas = 4_000.0, crystals = 1_500.0, serverTimestamp = startNow),
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, level = 2),
                BuildingSlot(1, BuildingType.METAL_MINE, level = 2),
                BuildingSlot(2, BuildingType.GAS_EXTRACTOR, level = 2),
                BuildingSlot(3, BuildingType.CRYSTAL_SYNTHESIZER, level = 1),
                BuildingSlot(4, BuildingType.SHIPYARD, level = 1),
                BuildingSlot(5, BuildingType.TECH_LAB, level = 1),
                BuildingSlot(6, BuildingType.BARRACKS, level = 1),
                BuildingSlot(7, BuildingType.SCANNER, level = 1),
                BuildingSlot(8, BuildingType.STORAGE, level = 1),
                BuildingSlot(BuildingSlot.ORBITAL_SLOT_ID, BuildingType.ORBITAL_DEFENSE, level = 1),
            ),
            stationedFleet = mapOf(
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 5,
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 4,
                ShipType(ShipClass.CARGO, ShipTier.MK1) to 3,
            ),
            garrison = mapOf(TroopType.INFANTRY to 12),
        )
        // Внешняя колония в другой системе — для межсистемного варпа и пиратских налётов.
        val outerSystem = base.systems.first { it.id != home.systemId }
        val outerColony = Planet(
            id = "planet_outer_stress",
            systemId = outerSystem.id,
            ownerId = base.player.id,
            name = "Frontier Outpost",
            biome = Biome.VOLCANIC,
            orbit = 2,
            resources = Resources(metal = 2_500.0, gas = 1_500.0, crystals = 600.0, serverTimestamp = startNow),
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, level = 1),
                BuildingSlot(1, BuildingType.METAL_MINE, level = 1),
                BuildingSlot(2, BuildingType.GAS_EXTRACTOR, level = 1),
                BuildingSlot(3, BuildingType.STORAGE, level = 1),
                BuildingSlot(BuildingSlot.ORBITAL_SLOT_ID, BuildingType.ORBITAL_DEFENSE, level = 1),
            ),
            stationedFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2),
            garrison = mapOf(TroopType.INFANTRY to 8),
        )
        // Снимаем щит новичка и делаем пиратские налёты и ИИ-альянс активными за 100 циклов.
        val stressBalance = base.balanceConfig.copy(
            raids = base.balanceConfig.raids.copy(
                intervalMs = 60 * 60_000L, // раз в час для проверки пиратов в 100-цикловом прогоне
                chance = 0.85,
                warningLeadMs = 15 * 60_000L,
            ),
            allianceAi = base.balanceConfig.allianceAi.copy(
                applicationIntervalMs = 20 * 60_000L,
                chatIntervalMs = 15 * 60_000L,
                chatCooldownMs = 10 * 60_000L,
                chatChance = 0.90,
            ),
        )
        return base.copy(
            player = base.player.copy(
                faction = faction,
                voidCores = 120L,
            ),
            planets = listOf(home, outerColony) + base.planets.filter { it.id != home.id && it.id != outerColony.id },
            balanceConfig = stressBalance,
            lastPirateRaidAt = startNow,
            serverTimestamp = startNow,
        )
    }

    private suspend fun run100Cycles(faction: Faction): SimulationDigest {
        var now = startNow
        val seed = buildStressSeed(faction)
        val server = LocalAuthoritativeServer(clock = { now }, seed = seed)
        server.setRookieShieldEnabled(false)

        // Создаём альянс игрока, чтобы ИИ-участники (Эгида/Веспера/Ксилар) общались,
        // подавали заявки и поддерживали колонии во время налётов.
        server.createAlliance("Starlight Vanguard", "SLV")

        var totalUpgrades = 0
        var totalResearch = 0
        var totalShips = 0
        var totalMissions = 0
        var pirateEventsSeen = 0
        val seenEventIds = HashSet<String>()

        val initialProduction = Economy.productionPerSecond(
            server.getPlayerState().planet("planet_helios")!!,
            faction,
            seed.balanceConfig,
        ).metal

        for (cycle in 1..100) {
            now += cycleStepMs
            var state = server.getPlayerState()

            // 1. Жёсткие инварианты на каждом цикле: никаких NaN, минусов, раздувания списков и дублей ID.
            assertTrue(state.player.voidCores >= 0L, "Цикл $cycle: отрицательные VC")
            state.planets.forEach { planet ->
                assertTrue(planet.resources.metal.isFinite() && planet.resources.metal >= 0.0, "Цикл $cycle: невалидный MTL на ${planet.id}")
                assertTrue(planet.resources.gas.isFinite() && planet.resources.gas >= 0.0, "Цикл $cycle: невалидный GAS на ${planet.id}")
                assertTrue(planet.resources.crystals.isFinite() && planet.resources.crystals >= 0.0, "Цикл $cycle: невалидный CRY на ${planet.id}")
                assertTrue(planet.stationedFleet.values.all { it >= 0 }, "Цикл $cycle: отрицательные корабли")
                assertTrue(planet.garrison.values.all { it >= 0 }, "Цикл $cycle: отрицательный гарнизон")
                // Ни один завершённый таймер не застрял в прошлом.
                planet.slots.forEach { slot ->
                    val fin = slot.upgradeCompletesAt
                    assertTrue(fin == null || fin > now, "Цикл $cycle: зависший таймер слота ${slot.slotId} на ${planet.id}")
                }
            }
            assertTrue(state.empireEvents.size <= 80, "Цикл $cycle: журнал событий переполнен (${state.empireEvents.size})")
            assertEquals(
                state.empireEvents.map { it.id }.toSet().size,
                state.empireEvents.size,
                "Цикл $cycle: дублирование ID в empireEvents",
            )
            assertTrue(state.clearedCitadelIds.size <= 64, "Цикл $cycle: clearedCitadelIds не ограничен")
            assertTrue(state.pirateCitadels.size <= state.balanceConfig.pirateCitadels.maxActive)
            // На одну колонию не ставятся два одновременных налёта.
            assertEquals(
                state.activeRaids.map { it.targetPlanetId }.toSet().size,
                state.activeRaids.size,
                "Цикл $cycle: дублирующиеся одновременные налёты на одну колонию",
            )

            state.empireEvents.forEach { evt ->
                if (seenEventIds.add(evt.id) &&
                    (evt.kind == com.voidalliances.core.model.EmpireEventKind.PIRATE_RAID ||
                        evt.kind == com.voidalliances.core.model.EmpireEventKind.PIRATE_RAID_WARNING)
                ) {
                    pirateEventsSeen++
                }
            }

            // 2. Очередь улучшений зданий на домашней планете.
            val home = state.planet("planet_helios")!!
            val busySlots = home.slots.count { it.isUpgrading }
            if (busySlots == 0) {
                val candidate = home.slots
                    .filter { it.type != null && it.type != BuildingType.ORBITAL_DEFENSE && !it.damaged }
                    .sortedBy { it.level }
                    .firstOrNull { slot ->
                        val type = slot.type!!
                        val cap = state.balanceConfig.levels.maxLevelFor(type)
                        val nextLevel = slot.level + 1
                        val hqOk = type == BuildingType.HQ || nextLevel <= home.hqLevel
                        nextLevel <= cap && hqOk && home.resources.covers(Economy.upgradeCost(type, slot.level))
                    }
                if (candidate != null) {
                    state = server.startUpgrade(home.id, candidate.slotId, candidate.type!!)
                    totalUpgrades++
                }
            }

            // 3. Очередь исследований технологий (включая фракционные).
            if (state.techTree.research == null) {
                val labLevel = TechTree.empireTechLabLevel(state.planets, state.player.id)
                val homeNow = state.planet("planet_helios")!!
                val nextTech = TechTree.technologies.firstOrNull { tech ->
                    TechTree.canResearch(state.techTree, tech.id, labLevel, state.player.faction) &&
                        homeNow.resources.covers(tech.cost) &&
                        state.player.voidCores >= tech.vcCost
                }
                if (nextTech != null) {
                    state = server.startResearch(nextTech.id, homeNow.id)
                    totalResearch++
                }
            }

            // 4. Верфь: периодически заказываем корабли.
            if (cycle % 8 == 0) {
                val homeNow = state.planet("planet_helios")!!
                val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
                if (homeNow.shipBuildQueue.isEmpty() && homeNow.resources.covers(Economy.shipCost(interceptor, 1))) {
                    state = server.buildShips(homeNow.id, interceptor, 1)
                    totalShips++
                }
            }

            // 5. Межсистемный варп-перелёт транспорта между Helios и Frontier Outpost.
            if (cycle % 10 == 2 && state.fleets.none { it.missionType == MissionType.TRANSPORT }) {
                val homeNow = state.planet("planet_helios")!!
                val outerNow = state.planet("planet_outer_stress")
                val cargoShip = ShipType(ShipClass.CARGO, ShipTier.MK1)
                if (outerNow != null && (homeNow.stationedFleet[cargoShip] ?: 0) >= 1 && homeNow.resources.metal >= 250.0) {
                    state = server.launchFleet(
                        LaunchFleetRequest(
                            originPlanetId = homeNow.id,
                            targetPlanetId = outerNow.id,
                            missionType = MissionType.TRANSPORT,
                            ships = mapOf(cargoShip to 1),
                            cargo = Resources(metal = 150.0, gas = 50.0),
                        )
                    )
                    totalMissions++
                }
            }

            // 6. Контракты NPC (Эгида, Веспера, Ксилар): принимаем и сдаём со склада.
            val homeForContract = state.planet("planet_helios")!!
            val activeOffer = state.contracts.offers.firstOrNull { it.status == ContractStatus.ACTIVE }
            if (activeOffer != null) {
                runCatching { server.deliverContract(activeOffer.id, homeForContract.id) }
                    .onSuccess { state = it }
            } else {
                val offered = state.contracts.offers.firstOrNull { it.status == ContractStatus.OFFERED }
                if (offered != null) {
                    runCatching { server.acceptContract(offered.id, homeForContract.id) }
                        .onSuccess { accepted ->
                            state = accepted
                            runCatching { server.deliverContract(offered.id, homeForContract.id) }
                                .onSuccess { state = it }
                        }
                }
            }

            // 7. Принимаем входящие заявки ИИ-союзников, если есть свободные слоты.
            val playerAlliance = state.alliances.firstOrNull { it.contains(state.player.id) }
            val app = playerAlliance?.pendingApplications?.firstOrNull()
            if (app != null && playerAlliance.members.size < state.balanceConfig.allianceAi.maxMembers) {
                runCatching { server.acceptAllianceApplication(app.id) }
            }
        }

        val finalState = server.getPlayerState()
        val finalHome = finalState.planet("planet_helios")!!
        val finalProduction = Economy.productionPerSecond(
            finalHome,
            faction,
            finalState.balanceConfig,
            finalState.techTree,
        ).metal
        assertTrue(finalProduction > initialProduction, "Добыча металла должна вырасти за 100 циклов ($initialProduction -> $finalProduction)")

        val finalAlliance = finalState.alliances.firstOrNull { it.contains(finalState.player.id) }
        return SimulationDigest(
            finalResources = finalState.ownedPlanets().associate { it.id to it.resources.copy(serverTimestamp = 0L) },
            finalBuildingLevels = finalHome.slots.filter { it.type != null }.associate { "${it.slotId}:${it.type}" to it.level },
            completedTechs = finalState.techTree.completed,
            completedContracts = finalState.contracts.standings.sumOf { it.completed },
            totalMissionsLaunched = totalMissions,
            totalUpgradesStarted = totalUpgrades,
            totalResearchStarted = totalResearch,
            totalShipsOrdered = totalShips,
            aiChatMessages = finalAlliance?.messages?.size ?: 0,
            aiMembers = finalAlliance?.aiMembers?.size ?: 0,
            pirateEventsSeen = pirateEventsSeen,
            finalVoidCores = finalState.player.voidCores,
            productionMetalPerSec = finalProduction,
        )
    }

    @Test
    fun `100-cycle stress simulation across Aegis Vespera Xylar and Pirates is stable and deterministic`() = runTest {
        val aegisRun1 = run100Cycles(Faction.AEGIS)
        val aegisRun2 = run100Cycles(Faction.AEGIS)

        // Строгий детерминизм 100-циклового прогона.
        assertEquals(aegisRun1, aegisRun2, "Повторный прогон 100 циклов обязан дать идентичный итог")

        // Реальный прогресс экономики, строек, исследований, варп-рейсов, контрактов, ИИ и пиратов.
        assertTrue(aegisRun1.totalUpgradesStarted >= 5, "Ожидались завершённые улучшения зданий: ${aegisRun1.totalUpgradesStarted}")
        assertTrue(aegisRun1.totalResearchStarted >= 3, "Ожидались исследования технологий: ${aegisRun1.totalResearchStarted}")
        assertTrue(aegisRun1.completedTechs.size >= 3, "Технологии должны завершаться без зависаний: ${aegisRun1.completedTechs}")
        assertTrue(aegisRun1.totalShipsOrdered >= 3, "Верфь должна строить корабли: ${aegisRun1.totalShipsOrdered}")
        assertTrue(aegisRun1.totalMissionsLaunched >= 2, "Варп-транспорты должны уходить и возвращаться: ${aegisRun1.totalMissionsLaunched}")
        assertTrue(aegisRun1.completedContracts >= 3, "NPC-контракты должны стабильно закрываться: ${aegisRun1.completedContracts}")
        assertTrue(aegisRun1.aiMembers >= 1 && aegisRun1.aiChatMessages >= 1, "ИИ-альянс должен проявлять активность")
        assertTrue(aegisRun1.pirateEventsSeen >= 1, "Пираты должны совершать налёты на внешнюю колонию")

        // Проверяем также Весперу и Ксилар на полной 100-цикловой дистанции.
        val vesperaRun = run100Cycles(Faction.VESPERA)
        val xylarRun = run100Cycles(Faction.XYLAR)
        assertTrue(vesperaRun.productionMetalPerSec > aegisRun1.productionMetalPerSec * 1.05, "Веспера должна сохранять преимущество по добыче на дистанции 100 циклов")
        assertTrue(xylarRun.completedTechs.isNotEmpty() && xylarRun.completedContracts >= 3)
        assertTrue(vesperaRun.finalVoidCores >= 0L && xylarRun.finalVoidCores >= 0L)
    }

    @Test
    fun `long-session guards cap cleared citadels deduplicate AI events and sanitize negative raid loot`() {
        // 1. RaidResolver не падает на отрицательных/NaN ресурсах и никогда не уходит в минус.
        val damagedColony = Planet(
            id = "p_corrupt",
            systemId = "sys_2",
            ownerId = "p1",
            name = "Corrupt",
            biome = Biome.BARREN,
            resources = Resources(metal = -10.0, gas = Double.NaN, crystals = 500.0),
            garrison = mapOf(TroopType.INFANTRY to -4),
            stationedFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to -2),
        )
        val outcome = RaidResolver.resolveArrival(damagedColony, raidPower = 80)
        assertEquals(0.0, outcome.looted.metal, 1e-9)
        assertEquals(0.0, outcome.looted.gas, 1e-9)
        assertTrue(outcome.looted.crystals > 0.0)
        assertTrue(outcome.colony.resources.metal >= 0.0)
        assertTrue(outcome.colony.resources.gas >= 0.0)
        assertTrue(outcome.colony.resources.crystals >= 0.0)
        assertTrue(outcome.defense.total >= 0)

        // 2. История зачищенных цитаделей ограничена 64 записями даже после 120 зачисток.
        var state = GameStateSeed.newGame(startNow)
        repeat(120) { i ->
            state = PirateCitadelOps.clear(state, "cit_$i")
        }
        assertTrue(state.clearedCitadelIds.size <= 64)
        assertTrue("cit_119" in state.clearedCitadelIds)

        // 3. Повторные тики AllianceAi на том же времени не дублируют события.
        val rules = BalanceConfig.AllianceAiRules(
            applicationIntervalMs = 60_000L,
            chatIntervalMs = 60_000L,
            chatCooldownMs = 30_000L,
            chatChance = 1.0,
        )
        val afterFirst = AllianceAi.tick(state, startNow + 120_000L, rules)
        val afterSecond = AllianceAi.tick(afterFirst, startNow + 120_000L, rules)
        assertEquals(afterFirst.empireEvents.size, afterSecond.empireEvents.size)
        assertEquals(afterSecond.empireEvents.map { it.id }.toSet().size, afterSecond.empireEvents.size)
    }
}
