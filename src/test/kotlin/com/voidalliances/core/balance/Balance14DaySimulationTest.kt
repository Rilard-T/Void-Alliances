package com.voidalliances.core.balance

import com.voidalliances.core.combat.BattleForce
import com.voidalliances.core.combat.BattleOperationKind
import com.voidalliances.core.combat.BattleSetup
import com.voidalliances.core.combat.CombatEngine
import com.voidalliances.core.contracts.ContractResource
import com.voidalliances.core.contracts.ContractStatus
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.economy.PlanetBuildingRules
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.fleet.WarpBeaconOps
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipHangar
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.ShipyardRules
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.tech.TechTree
import com.voidalliances.core.tutorial.PrologueTracker
import kotlinx.coroutines.test.runTest
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [V71c] Детерминированный 14-дневный стенд-симулятор баланса (3 профиля: CASUAL / STANDARD / HARDCORE)
 * поверх реального [LocalAuthoritativeServer].
 *
 * - 100% детерминировано от `seed` и монотонных счётчиков ID (без `Math.random()` / `System.currentTimeMillis()`).
 * - Прогоняет реальные серверные команды стройки, исследований (`LOGISTICS_1..3` и др.), верфи,
 *   двусторонних авто-маршрутов `A <-> B`, контрактов, Пролога, мирных и боевых аномалий, цитаделей,
 *   варп-маяков, колонизации/захватов и длинных офлайн-перезапусков с честным ИИ и 5 предохранителями.
 */
class Balance14DaySimulationTest {

    companion object {
        private const val START_TS = 1_700_000_000_000L
        private const val MINUTE_MS = 60_000L
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = 24L * HOUR_MS
        private const val TOTAL_DAYS = 14
        private val CHECKPOINT_DAYS = setOf(1, 3, 7, 10, 14)
        private const val HOME_PLANET_ID = "planet_helios"
        private const val HOME_SYSTEM_ID = "system_sol"
    }

    enum class PlayerArchetype(
        val label: String,
        /** Расписание активных сессий внутри суток: (час начала, длительность в минутах). */
        val dailySessions: List<Pair<Double, Int>>,
        val activeStepMinutes: Int,
        val targetColonies: Int,
        val targetCargoShips: Int,
        val targetAutoRoutes: Int,
        val maxRingAllowed: Int,
        val maxDailyFactionContracts: Int,
        val maxDailyAnomalies: Int,
        val useCargoOnPeaceful: Boolean,
        val useCounterPick: Boolean,
        val buildWarpBeacons: Boolean,
        val attackAiEmpires: Boolean,
        val farmPulsarsAndCitadels: Boolean,
        val enableAvoidCombatOnBorder: Boolean,
        val pushMk3: Boolean,
    ) {
        CASUAL(
            label = "CASUAL",
            dailySessions = listOf(9.0 to 15, 21.0 to 15),
            activeStepMinutes = 3,
            targetColonies = 2,
            targetCargoShips = 2,
            targetAutoRoutes = 1,
            maxRingAllowed = 1,
            maxDailyFactionContracts = 2,
            maxDailyAnomalies = 2,
            useCargoOnPeaceful = false,
            useCounterPick = false,
            buildWarpBeacons = false,
            attackAiEmpires = false,
            farmPulsarsAndCitadels = false,
            enableAvoidCombatOnBorder = true,
            pushMk3 = false,
        ),
        STANDARD(
            label = "STANDARD",
            dailySessions = listOf(8.0 to 24, 12.5 to 21, 17.5 to 24, 22.0 to 21),
            activeStepMinutes = 3,
            targetColonies = 4,
            targetCargoShips = 4,
            targetAutoRoutes = 2,
            maxRingAllowed = 2,
            maxDailyFactionContracts = 5,
            maxDailyAnomalies = 6,
            useCargoOnPeaceful = true,
            useCounterPick = true,
            buildWarpBeacons = false,
            attackAiEmpires = false,
            farmPulsarsAndCitadels = false,
            enableAvoidCombatOnBorder = false,
            pushMk3 = false,
        ),
        HARDCORE(
            label = "HARDCORE",
            dailySessions = listOf(7.0 to 30, 10.0 to 30, 13.0 to 30, 16.0 to 30, 19.0 to 30, 22.0 to 30),
            activeStepMinutes = 3,
            targetColonies = 6,
            targetCargoShips = 6,
            targetAutoRoutes = 3,
            maxRingAllowed = 3,
            maxDailyFactionContracts = 9,
            maxDailyAnomalies = 14,
            useCargoOnPeaceful = true,
            useCounterPick = true,
            buildWarpBeacons = true,
            attackAiEmpires = true,
            farmPulsarsAndCitadels = true,
            enableAvoidCombatOnBorder = false,
            pushMk3 = true,
        )
    }

    enum class SalvageCategory { INTERCEPTOR, CARGO, CARRIER }

    private data class TrackedMission(
        val missionId: String,
        val category: SalvageCategory,
        val isCombat: Boolean,
        val isCitadel: Boolean,
        val ring: DifficultyRing,
        val committedShips: Map<ShipType, Int>,
        val fuelGasSpent: Double,
        val expectedRewardTotal: Double,
        val flagshipTier: ShipTier?,
    )

    private data class SalvageStats(
        var flights: Int = 0,
        var fillRatioSum: Double = 0.0,
        var overflowCount: Int = 0,
        var totalLootUnits: Double = 0.0,
    ) {
        val avgFillPct: Double get() = if (flights == 0) 0.0 else (fillRatioSum / flights) * 100.0
        val overflowPct: Double get() = if (flights == 0) 0.0 else (overflowCount.toDouble() / flights) * 100.0
    }

    private data class DaySnapshot(
        val day: Int,
        val maxHq: Int,
        val colonies: Int,
        val maxTechLab: Int,
        val highestFlagshipTier: ShipTier,
        val commanderLevel: Int,
        val cargoBuilt: Int,
        val mineIncome: Double,
        val anomalyIncome: Double,
        val contractBonusIncome: Double,
        val overflowSamplesPctAfterDay3: Double,
        val fuelGasTotal: Double,
        val gasMineHourly: Double,
        val combatWinRatePct: Double,
        val combatRoiPct: Double,
        val aiTotalBases: Int,
        val aiBasesByAlliance: Map<String, Int>,
        val aiRaids: Int,
        val captureAttempts: Int,
        val coloniesLost: Int,
    )

    private data class ProfileSimulationReport(
        val archetype: PlayerArchetype,
        val hqReachedHour: Map<Int, Double>,
        val colonyReachedHour: Map<Int, Double>,
        val techLabReachedHour: Map<Int, Double>,
        val flagshipTierReachedHour: Map<ShipTier, Double>,
        val totalCargoBuilt: Int,
        val mineIncomeTotal: Double,
        val anomalyIncomeTotal: Double,
        val contractBonusIncomeTotal: Double,
        val overflowSamplesAfterDay3: Int,
        val totalSamplesAfterDay3: Int,
        val bottleneckMtl: Int,
        val bottleneckGas: Int,
        val bottleneckCry: Int,
        val totalFuelGasSpent: Double,
        val interSystemLaunches: Int,
        val beaconDiscountedLaunches: Int,
        val fuelShareByTierPct: Map<ShipTier, Double>,
        val salvageByCategory: Map<SalvageCategory, SalvageStats>,
        val combatBattles: Int,
        val combatWins: Int,
        val combatGrossLoot: Double,
        val combatLostShipCost: Double,
        val combatRepairCost: Double,
        val combatFuelCost: Double,
        val ringWins: Map<DifficultyRing, Int>,
        val ringAttempts: Map<DifficultyRing, Int>,
        val aiBasesDay7: Map<String, Int>,
        val aiBasesDay14: Map<String, Int>,
        val pirateRaids: Int,
        val aiRaids: Int,
        val captureAttempts: Int,
        val coloniesLost: Int,
        val avoidCombatEvacuations: Int,
        val solAlwaysOwned: Boolean,
        val finalColonies: Int,
        val finalMaxHq: Int,
        val finalHighestTier: ShipTier,
        val finalTechCount: Int,
        val finalCommanderLevel: Int,
        val beaconsBuilt: Int,
        val checkpoints: List<DaySnapshot>,
    ) {
        val totalIncome: Double get() = (mineIncomeTotal + anomalyIncomeTotal + contractBonusIncomeTotal).coerceAtLeast(1.0)
        val mineSharePct: Double get() = mineIncomeTotal / totalIncome * 100.0
        val anomalySharePct: Double get() = anomalyIncomeTotal / totalIncome * 100.0
        val contractSharePct: Double get() = contractBonusIncomeTotal / totalIncome * 100.0
        val activeSharePct: Double get() = (anomalyIncomeTotal + contractBonusIncomeTotal) / totalIncome * 100.0
        val overflowAfterDay3Pct: Double
            get() = if (totalSamplesAfterDay3 == 0) 0.0 else overflowSamplesAfterDay3.toDouble() / totalSamplesAfterDay3 * 100.0
        val combatTotalCost: Double get() = combatLostShipCost + combatRepairCost + combatFuelCost
        val combatNetProfit: Double get() = combatGrossLoot - combatTotalCost
        val combatRoiPct: Double
            get() = if (combatTotalCost <= 1.0) 0.0 else (combatNetProfit / combatTotalCost) * 100.0
        val combatNetMarginPct: Double
            get() = if (combatGrossLoot <= 1.0) 0.0 else (combatNetProfit / combatGrossLoot) * 100.0
    }

    private data class RingProbeResult(
        val ring1WinRate: Double,
        val ring2NaiveWinRate: Double,
        val ring2CounterWinRate: Double,
        val ring3BareMk1WinRate: Double,
        val ring3PreparedMk2WinRate: Double,
        val ring3PreparedMk3WinRate: Double,
    )

    private data class FuelTierProbe(
        val tier: ShipTier,
        val hourlyGasIncome: Double,
        val ring2HopGas: Double,
        val ring2HopBeaconGas: Double,
        val ring3HopGas: Double,
        val ring3HopBeaconGas: Double,
    ) {
        val ring2SharePct: Double get() = ring2HopGas / hourlyGasIncome * 100.0
        val ring2BeaconSharePct: Double get() = ring2HopBeaconGas / hourlyGasIncome * 100.0
        val ring3SharePct: Double get() = ring3HopGas / hourlyGasIncome * 100.0
        val ring3BeaconSharePct: Double get() = ring3HopBeaconGas / hourlyGasIncome * 100.0
    }

    private inner class ProfileSimulator(
        private val archetype: PlayerArchetype,
        private val balanceConfig: BalanceConfig,
    ) {
        private var clock: Long = START_TS
        private var missionSeq: Long = 0L
        private var orderSeq: Long = 0L

        private lateinit var server: LocalAuthoritativeServer
        private lateinit var state: GameState

        // Вехи (часы от старта)
        private val hqReachedHour = linkedMapOf<Int, Double>()
        private val colonyReachedHour = linkedMapOf<Int, Double>()
        private val techLabReachedHour = linkedMapOf<Int, Double>()
        private val flagshipTierReachedHour = linkedMapOf<ShipTier, Double>()
        private var totalCargoBuilt = 0

        // Доходы и склады
        private var mineIncomeTotal = 0.0
        private var anomalyIncomeTotal = 0.0
        private var contractBonusIncomeTotal = 0.0
        private var overflowSamplesAfterDay3 = 0
        private var totalSamplesAfterDay3 = 0

        // Узкие горлышки и топливо
        private var bottleneckMtl = 0
        private var bottleneckGas = 0
        private var bottleneckCry = 0
        private var totalFuelGasSpent = 0.0
        private var interSystemLaunches = 0
        private var beaconDiscountedLaunches = 0
        private val fuelShareSamplesByTier = mutableMapOf<ShipTier, MutableList<Double>>()

        // Трофеи и боёвка
        private val trackedMissions = linkedMapOf<String, TrackedMission>()
        private val returningLootRecorded = mutableSetOf<String>()
        private val salvageByCategory = SalvageCategory.entries.associateWith { SalvageStats() }
        private var combatBattles = 0
        private var combatWins = 0
        private var combatGrossLoot = 0.0
        private var combatLostShipCost = 0.0
        private var combatRepairCost = 0.0
        private var combatFuelCost = 0.0
        private val ringWins = DifficultyRing.entries.associateWith { 0 }.toMutableMap()
        private val ringAttempts = DifficultyRing.entries.associateWith { 0 }.toMutableMap()

        // ИИ и выживаемость
        private val seenEventIds = HashSet<String>()
        private val seenRaidIds = HashSet<String>()
        private var pirateRaids = 0
        private var aiRaids = 0
        private var captureAttempts = 0
        private var coloniesLost = 0
        private var avoidCombatEvacuations = 0
        private var solAlwaysOwned = true
        private var beaconsBuilt = 0

        private var aiBasesDay7: Map<String, Int> = emptyMap()
        private var aiBasesDay14: Map<String, Int> = emptyMap()
        private val checkpoints = mutableListOf<DaySnapshot>()

        // Дневные счётчики для реалистичного темпа профиля
        private var currentDayIndex = -1
        private var dailyFactionContractsDone = 0
        private var dailyAnomaliesLaunched = 0
        private var lastAutoRouteSetupDay = -1
        private var borderAvoidCombatSet = false

        private fun nextMissionId(): String = "sim_${archetype.name.lowercase()}_m_${++missionSeq}"
        private fun nextOrderId(): String = "sim_${archetype.name.lowercase()}_o_${++orderSeq}"

        private fun newServerFrom(seedState: GameState): LocalAuthoritativeServer =
            LocalAuthoritativeServer(
                storageFile = null,
                clock = { clock },
                seed = seedState,
                missionIdFactory = ::nextMissionId,
                orderIdFactory = ::nextOrderId,
                balanceConfig = balanceConfig
            )

        suspend fun run(): ProfileSimulationReport {
            val initialSeed = GameStateSeed.newGame(START_TS).copy(balanceConfig = balanceConfig)
            server = newServerFrom(initialSeed)
            state = server.getPlayerState()
            seenEventIds.addAll(state.empireEvents.map { it.id })
            recordMilestones(state)

            for (day in 1..TOTAL_DAYS) {
                currentDayIndex = day
                dailyFactionContractsDone = 0
                dailyAnomaliesLaunched = 0
                val dayStart = START_TS + (day - 1) * DAY_MS

                for ((startHour, durationMin) in archetype.dailySessions) {
                    val sessionStart = dayStart + (startHour * HOUR_MS).toLong()
                    val sessionEnd = sessionStart + durationMin * MINUTE_MS
                    if (sessionStart > clock) {
                        jumpOfflineTo(sessionStart)
                    }
                    runActiveSession(sessionEnd)
                }

                val dayEnd = START_TS + day * DAY_MS
                if (dayEnd > clock) {
                    jumpOfflineTo(dayEnd)
                }

                if (day == 7) aiBasesDay7 = countAiBases(state)
                if (day == 14) aiBasesDay14 = countAiBases(state)
                if (day in CHECKPOINT_DAYS) {
                    checkpoints += captureCheckpoint(day)
                }
            }

            val fuelAvgByTier = ShipTier.entries.associateWith { tier ->
                val list = fuelShareSamplesByTier[tier].orEmpty()
                if (list.isEmpty()) 0.0 else list.average()
            }

            return ProfileSimulationReport(
                archetype = archetype,
                hqReachedHour = hqReachedHour.toMap(),
                colonyReachedHour = colonyReachedHour.toMap(),
                techLabReachedHour = techLabReachedHour.toMap(),
                flagshipTierReachedHour = flagshipTierReachedHour.toMap(),
                totalCargoBuilt = totalCargoBuilt,
                mineIncomeTotal = mineIncomeTotal,
                anomalyIncomeTotal = anomalyIncomeTotal,
                contractBonusIncomeTotal = contractBonusIncomeTotal,
                overflowSamplesAfterDay3 = overflowSamplesAfterDay3,
                totalSamplesAfterDay3 = totalSamplesAfterDay3,
                bottleneckMtl = bottleneckMtl,
                bottleneckGas = bottleneckGas,
                bottleneckCry = bottleneckCry,
                totalFuelGasSpent = totalFuelGasSpent,
                interSystemLaunches = interSystemLaunches,
                beaconDiscountedLaunches = beaconDiscountedLaunches,
                fuelShareByTierPct = fuelAvgByTier,
                salvageByCategory = salvageByCategory,
                combatBattles = combatBattles,
                combatWins = combatWins,
                combatGrossLoot = combatGrossLoot,
                combatLostShipCost = combatLostShipCost,
                combatRepairCost = combatRepairCost,
                combatFuelCost = combatFuelCost,
                ringWins = ringWins.toMap(),
                ringAttempts = ringAttempts.toMap(),
                aiBasesDay7 = aiBasesDay7,
                aiBasesDay14 = aiBasesDay14,
                pirateRaids = pirateRaids,
                aiRaids = aiRaids,
                captureAttempts = captureAttempts,
                coloniesLost = coloniesLost,
                avoidCombatEvacuations = avoidCombatEvacuations,
                solAlwaysOwned = solAlwaysOwned,
                finalColonies = state.ownedPlanets().size,
                finalMaxHq = state.ownedPlanets().maxOfOrNull { it.hqLevel } ?: 0,
                finalHighestTier = highestFlagshipTier(state),
                finalTechCount = state.techTree.completed.size,
                finalCommanderLevel = CommanderProgression.level(state),
                beaconsBuilt = beaconsBuilt,
                checkpoints = checkpoints.toList(),
            )
        }

        /** Имитация реального офлайн-перерыва с перезапуском LocalAuthoritativeServer (чанки + settleOfflineAi). */
        private suspend fun jumpOfflineTo(targetMs: Long) {
            if (targetMs <= clock) return
            val before = state
            val expectedMine = estimateMineAccrual(before, targetMs - before.serverTimestamp)
            val prevColonyCount = before.ownedPlanets().size
            val prevMilestones = before.player.claimedCommanderMilestones.toSet()

            clock = targetMs
            server = newServerFrom(before)
            val after = server.getPlayerState()
            state = after

            // Оцениваем фактическую добычу шахт (с учётом офлайн-сводки и крышки складов).
            val summary = after.lastOfflineSummary
            if (summary != null && summary.elapsedMs > 0L) {
                val realizedFromSummary = summary.metalGained + summary.gasGained + summary.crystalsGained
                // Вычитаем возвращённые грузы миссий и вехи, чтобы не задвоить с активным доходом.
                val returningLoot = reconcileMissions(before, after)
                val milestoneAdded = newlyClaimedMilestoneUnits(prevMilestones, after)
                contractBonusIncomeTotal += milestoneAdded
                val pureMine = (realizedFromSummary - returningLoot - milestoneAdded).coerceAtLeast(0.0)
                mineIncomeTotal += min(pureMine, expectedMine * 1.15)
            } else {
                reconcileMissions(before, after)
                mineIncomeTotal += expectedMine
            }

            if (after.ownedPlanets().size < prevColonyCount) {
                coloniesLost += (prevColonyCount - after.ownedPlanets().size)
            }
            observeEventsAndState(after)
            sampleStorageOverflow(after)
        }

        /** Активная игровая сессия с реальными командами игрока каждые [activeStepMinutes]. */
        private suspend fun runActiveSession(sessionEndMs: Long) {
            val stepMs = archetype.activeStepMinutes * MINUTE_MS
            // Вход в сессию: сразу выполняем решения игрока.
            performSessionActions()
            while (clock < sessionEndMs) {
                val nextClock = min(clock + stepMs, sessionEndMs)
                val before = state
                val prevMilestones = before.player.claimedCommanderMilestones.toSet()
                val prevColonyCount = before.ownedPlanets().size
                clock = nextClock
                val after = server.getPlayerState()
                state = after

                val returningLoot = reconcileMissions(before, after)
                val milestoneAdded = newlyClaimedMilestoneUnits(prevMilestones, after)
                contractBonusIncomeTotal += milestoneAdded
                val mineGain = computeTickMineGain(before, after, returningLoot + milestoneAdded)
                mineIncomeTotal += mineGain
                if (after.ownedPlanets().size < prevColonyCount) {
                    coloniesLost += (prevColonyCount - after.ownedPlanets().size)
                }
                observeEventsAndState(after)
                sampleStorageOverflow(after)
                performSessionActions()
            }
        }

        private suspend fun performSessionActions() {
            claimPrologueAndDaily()
            repairDamagedInfrastructureAndFlagships()
            doFactionContracts()
            manageResearch()
            manageBuildings()
            manageFlagshipUpgradeAndAvoidCombat()
            manageShipyardAndDefense()
            manageWarpBeacons()
            manageColoniesAndLogistics()
            manageAnomaliesAndCitadels()
            if (archetype.attackAiEmpires) {
                manageAiContestation()
            }
        }

        private suspend fun claimPrologueAndDaily() {
            val tracker = PrologueTracker.status(state)
            for (stepStatus in tracker.steps) {
                if (stepStatus.claimable) {
                    val reward = stepStatus.step.reward
                    tryCommand { server.claimPrologueReward(stepStatus.step.id) }?.let {
                        contractBonusIncomeTotal += reward.totalUnits
                    }
                }
            }
            val board = state.dailyContractBoard
            for (task in board.tasks) {
                if (!task.claimed && task.progress >= task.target) {
                    val reward = task.rewardResources
                    tryCommand { server.claimDailyTask(task.id, HOME_PLANET_ID) }?.let {
                        contractBonusIncomeTotal += reward.totalUnits
                    }
                }
            }
            val updatedBoard = state.dailyContractBoard
            val doneCount = updatedBoard.tasks.count { it.progress >= it.target }
            if (!updatedBoard.seriesBonusClaimed && doneCount >= updatedBoard.seriesThreshold) {
                val bonus = updatedBoard.seriesBonusResources
                tryCommand { server.claimDailySeriesBonus(HOME_PLANET_ID) }?.let {
                    contractBonusIncomeTotal += bonus.totalUnits
                }
            }
        }

        private suspend fun repairDamagedInfrastructureAndFlagships() {
            for (planet in state.ownedPlanets()) {
                val needsBuildingRepair = planet.slots.any { it.damaged || it.integrity < 100 }
                if (needsBuildingRepair) {
                    tryCommand { server.repairAllBuildings(planet.id) }
                }
                for ((ship, count) in planet.stationedFleet) {
                    if (count <= 0 || ship.hull != ShipClass.CARRIER) continue
                    val cond = FlagshipConditions.of(state.player, planet.id, ship)
                    if (cond.damaged && !cond.isUnderRepair(clock)) {
                        val cost = balanceConfig.flagshipRepair.cost(ship.tier)
                        if (planet.resources.covers(cost)) {
                            tryCommand { server.repairFlagship(planet.id, ship) }
                        } else {
                            recordBottleneck(cost, planet.resources)
                        }
                    }
                }
            }
        }

        private suspend fun doFactionContracts() {
            if (dailyFactionContractsDone >= archetype.maxDailyFactionContracts) return
            val home = state.planet(HOME_PLANET_ID) ?: return
            // Сначала сдаём активные контракты, если есть запас.
            for (contract in state.contracts.offers.filter { it.status == ContractStatus.ACTIVE }) {
                if (dailyFactionContractsDone >= archetype.maxDailyFactionContracts) break
                val avail = when (contract.resource) {
                    ContractResource.METAL -> home.resources.metal
                    ContractResource.GAS -> home.resources.gas
                    ContractResource.CRYSTALS -> home.resources.crystals
                }
                if (avail >= contract.remainingAmount * 1.15 && contract.remainingAmount > 0) {
                    val reqBefore = contract.requiredAmount.toDouble()
                    val rewardBefore = contract.reward.totalUnits
                    val prevCompleted = state.contracts.standings.sumOf { it.completed }
                    tryCommand { server.deliverContract(contract.id, home.id) }?.let { after ->
                        val nowCompleted = after.contracts.standings.sumOf { it.completed }
                        if (nowCompleted > prevCompleted) {
                            dailyFactionContractsDone++
                            contractBonusIncomeTotal += (rewardBefore - reqBefore).coerceAtLeast(0.0)
                        }
                    }
                }
            }
            // Принимаем и сразу закрываем выгодные предложенные контракты (HARDCORE не мирится с враждебным XYLAR).
            for (offer in state.contracts.offers.filter {
                it.status == ContractStatus.OFFERED &&
                    !(archetype.attackAiEmpires && it.broker == com.voidalliances.core.contracts.NpcBroker.XYLAR_HIVE)
            }) {
                if (dailyFactionContractsDone >= archetype.maxDailyFactionContracts) break
                val freshHome = state.planet(HOME_PLANET_ID) ?: break
                val avail = when (offer.resource) {
                    ContractResource.METAL -> freshHome.resources.metal
                    ContractResource.GAS -> freshHome.resources.gas
                    ContractResource.CRYSTALS -> freshHome.resources.crystals
                }
                if (avail >= offer.requiredAmount * 1.25) {
                    val accepted = tryCommand { server.acceptContract(offer.id, freshHome.id) }
                    if (accepted != null) {
                        val req = offer.requiredAmount.toDouble()
                        val reward = offer.reward.totalUnits
                        val prevCompleted = accepted.contracts.standings.sumOf { it.completed }
                        tryCommand { server.deliverContract(offer.id, freshHome.id) }?.let { after ->
                            val nowCompleted = after.contracts.standings.sumOf { it.completed }
                            if (nowCompleted > prevCompleted) {
                                dailyFactionContractsDone++
                                contractBonusIncomeTotal += (reward - req).coerceAtLeast(0.0)
                            }
                        }
                    }
                }
            }
        }

        private suspend fun manageResearch() {
            if (state.techTree.research != null) return
            val labLevel = TechTree.empireTechLabLevel(state.planets, state.player.id)
            if (labLevel <= 0) return
            val payer = state.ownedPlanets().maxByOrNull { it.resources.totalUnits } ?: return
            val priority = listOf(
                "MTL_REFINING",
                "GAS_EXTRACTION",
                "CRYSTAL_RESONANCE",
                "LOGISTICS_1",
                "BASIC_SCANNERS",
                "LOGISTICS_2",
                "REINFORCED_HULLS",
                "PLASMA_DRIVES",
                "VESPERA_SCANNERS",
                "LOGISTICS_3",
                "RAPID_CONSTRUCTION",
            )
            for (techId in priority) {
                val block = TechTree.researchBlockReason(state.techTree, techId, labLevel, state.player.faction)
                if (block != null) continue
                val cost = TechTree.costOf(techId)
                if (payer.resources.covers(cost)) {
                    tryCommand { server.startResearch(techId, payer.id) }
                    return
                } else {
                    recordBottleneck(cost, payer.resources)
                    return
                }
            }
        }

        private suspend fun manageBuildings() {
            for (planet in state.ownedPlanets()) {
                if (planet.slots.any { it.isUpgrading }) continue
                val decision = chooseNextBuilding(planet) ?: continue
                val (slotId, type, currentLevel) = decision
                val cost = Economy.upgradeCost(type, currentLevel, balanceConfig)
                if (planet.resources.covers(cost)) {
                    tryCommand { server.startUpgrade(planet.id, slotId, type) }
                } else {
                    recordBottleneck(cost, planet.resources)
                }
            }
        }

        private fun chooseNextBuilding(planet: Planet): Triple<Int, BuildingType, Int>? {
            val isHome = planet.id == HOME_PLANET_ID
            val hqSlot = planet.slots.firstOrNull { it.type == BuildingType.HQ }
            val hqLvl = hqSlot?.level ?: 0
            val visibleGround = PlanetBuildingRules.visibleGroundSlotIndices(planet)
            val emptySlot = visibleGround.firstOrNull { id ->
                val s = planet.slot(id)
                s == null || (s.type == null && !s.isUpgrading)
            }

            // 1. Новая колония без HQ -> строим HQ 1 в слот 0.
            if (hqLvl == 0) {
                val slot0 = hqSlot?.slotId ?: 0
                return Triple(slot0, BuildingType.HQ, 0)
            }

            val metalSlot = planet.slots.firstOrNull { it.type == BuildingType.METAL_MINE }
            val gasSlot = planet.slots.firstOrNull { it.type == BuildingType.GAS_EXTRACTOR }
            val crySlot = planet.slots.firstOrNull { it.type == BuildingType.CRYSTAL_SYNTHESIZER }
            val storageSlot = planet.slots.firstOrNull { it.type == BuildingType.STORAGE }
            val shipyardSlot = planet.slots.firstOrNull { it.type == BuildingType.SHIPYARD }
            val techLabSlot = planet.slots.firstOrNull { it.type == BuildingType.TECH_LAB }
            val scannerSlot = planet.slots.firstOrNull { it.type == BuildingType.SCANNER }

            fun canUp(slot: BuildingSlot?, maxTarget: Int): Boolean {
                if (slot == null || slot.type == null || slot.isUpgrading || slot.damaged) return false
                if (slot.type != BuildingType.HQ && slot.level >= hqLvl) return false
                return slot.level < min(maxTarget, PlanetBuildingRules.levelCap(planet, slot.type, balanceConfig))
            }

            // 2. На домашней планете сразу ставим Лабораторию (слот 7) и Сканер / добычу.
            if (isHome && techLabSlot == null && emptySlot != null) {
                return Triple(emptySlot, BuildingType.TECH_LAB, 0)
            }

            // 3. На колониях ставим 3 базовые шахты; во внешнем Кольце 2/3 ставим Сканер до Склада
            //    (на малых планетах 5 слотов, чтобы разведывательный аванпост точно имел Сканер).
            if (!isHome && emptySlot != null) {
                val ring = WorldDifficulty.ringOf(state.system(planet.systemId), balanceConfig.worldDifficulty)
                if (metalSlot == null) return Triple(emptySlot, BuildingType.METAL_MINE, 0)
                if (gasSlot == null) return Triple(emptySlot, BuildingType.GAS_EXTRACTOR, 0)
                if (crySlot == null) return Triple(emptySlot, BuildingType.CRYSTAL_SYNTHESIZER, 0)
                if (scannerSlot == null && archetype != PlayerArchetype.CASUAL && ring != DifficultyRing.RING_1) {
                    return Triple(emptySlot, BuildingType.SCANNER, 0)
                }
                if (storageSlot == null) return Triple(emptySlot, BuildingType.STORAGE, 0)
                if (scannerSlot == null && archetype != PlayerArchetype.CASUAL) {
                    return Triple(emptySlot, BuildingType.SCANNER, 0)
                }
            }

            // 4. Если склад близок к переполнению (>= 75% по любому ресурсу) — расширяем Склад или HQ.
            val cap = Economy.storageCapacity(planet)
            val nearFull = planet.resources.metal >= cap * 0.75 ||
                planet.resources.gas >= cap * 0.75 ||
                planet.resources.crystals >= cap * 0.75
            if (nearFull && canUp(storageSlot, hqLvl)) {
                return Triple(storageSlot!!.slotId, BuildingType.STORAGE, storageSlot.level)
            }

            // 5. На домашней планете поддерживаем Верфь и Лабораторию для тиров MK2/MK3.
            val targetLab = when (archetype) {
                PlayerArchetype.CASUAL -> 2
                PlayerArchetype.STANDARD -> 3
                PlayerArchetype.HARDCORE -> 3
            }
            val targetShipyard = when (archetype) {
                PlayerArchetype.CASUAL -> 2
                PlayerArchetype.STANDARD -> 2
                PlayerArchetype.HARDCORE -> 3
            }
            if (isHome && canUp(techLabSlot, targetLab)) {
                return Triple(techLabSlot!!.slotId, BuildingType.TECH_LAB, techLabSlot.level)
            }
            if (isHome && canUp(shipyardSlot, targetShipyard)) {
                return Triple(shipyardSlot!!.slotId, BuildingType.SHIPYARD, shipyardSlot.level)
            }

            // 6. Прогрессия HQ без искусственного раннего стопа: игрок продолжает расти
            //    по потолкам BalanceConfig.LevelRules.
            val targetHq = when (archetype) {
                PlayerArchetype.CASUAL -> if (isHome) 8 else 6
                PlayerArchetype.STANDARD -> if (isHome) 12 else 9
                PlayerArchetype.HARDCORE -> if (isHome) 15 else 12
            }
            val mineLevels = listOfNotNull(metalSlot?.level, gasSlot?.level, crySlot?.level)
            val minMine = mineLevels.minOrNull() ?: 0
            if (hqLvl < targetHq && (minMine >= hqLvl || (isHome && hqLvl < 3 && minMine >= hqLvl - 1))) {
                return Triple(hqSlot!!.slotId, BuildingType.HQ, hqLvl)
            }

            // 7. Прокачка отстающей шахты (приоритет GAS/CRY при нехватке).
            val mines = listOfNotNull(metalSlot, gasSlot, crySlot)
                .filter { canUp(it, hqLvl) }
                .sortedWith(compareBy<BuildingSlot> { it.level }.thenBy {
                    when (it.type) {
                        BuildingType.GAS_EXTRACTOR -> 0
                        BuildingType.METAL_MINE -> 1
                        BuildingType.CRYSTAL_SYNTHESIZER -> 2
                        else -> 3
                    }
                })
            mines.firstOrNull()?.let { return Triple(it.slotId, it.type!!, it.level) }

            // 8. Докачиваем Склад, Сканер и HQ.
            if (canUp(storageSlot, hqLvl)) return Triple(storageSlot!!.slotId, BuildingType.STORAGE, storageSlot.level)
            if (canUp(scannerSlot, min(hqLvl, 4))) return Triple(scannerSlot!!.slotId, BuildingType.SCANNER, scannerSlot.level)
            if (hqLvl < targetHq) return Triple(hqSlot!!.slotId, BuildingType.HQ, hqLvl)

            // 9. Орбитальная оборона на внешнем слоте для защиты от налётов.
            val orbSlot = planet.slot(BuildingSlot.ORBITAL_SLOT_ID)
            if (orbSlot != null && orbSlot.type == null && !orbSlot.isUpgrading && hqLvl >= 2) {
                return Triple(BuildingSlot.ORBITAL_SLOT_ID, BuildingType.ORBITAL_DEFENSE, 0)
            }
            return null
        }

        private suspend fun manageFlagshipUpgradeAndAvoidCombat() {
            // [CASUAL] Включаем «Избегать боя» на флагмане (пограничная колония или столица с дня 3).
            if (archetype.enableAvoidCombatOnBorder && !borderAvoidCombatSet) {
                val carrierLoc = state.ownedPlanets()
                    .sortedByDescending { if (it.id != HOME_PLANET_ID) 1 else 0 }
                    .firstNotNullOfOrNull { planet ->
                        val c = planet.stationedFleet.entries.firstOrNull { it.key.hull == ShipClass.CARRIER && it.value > 0 }?.key
                        c?.let { planet.id to it }
                    }
                if (carrierLoc != null && (carrierLoc.first != HOME_PLANET_ID || currentDayIndex >= 3)) {
                    val key = FlagshipNames.key(carrierLoc.first, carrierLoc.second)
                    tryCommand { server.setFlagshipAvoidCombat(key, true) }?.let {
                        borderAvoidCombatSet = true
                    }
                }
            }

            // Если флагман после аварийного варпа оказался на внешней колонии без верфи и уже отремонтирован,
            // перебрасываем его обратно на столичную базу (мобильность флагмана).
            val stranded = state.ownedPlanets().firstOrNull { p ->
                p.id != HOME_PLANET_ID && p.stationedFleet.any { (s, c) ->
                    c > 0 && s.hull == ShipClass.CARRIER && !FlagshipConditions.of(state.player, p.id, s).damaged
                }
            }
            if (stranded != null && state.fleets.none { it.ownerId == state.player.id && it.missionType == MissionType.DEPLOY }) {
                val cShip = stranded.stationedFleet.entries.first { it.key.hull == ShipClass.CARRIER && it.value > 0 }.key
                val homePlanet = state.planet(HOME_PLANET_ID)
                if (homePlanet != null) {
                    val fuel = estimateFuel(stranded, homePlanet.systemId, mapOf(cShip to 1), homePlanet)
                    if (stranded.resources.gas >= fuel) {
                        tryLaunchFleet(
                            LaunchFleetRequest(
                                originPlanetId = stranded.id,
                                targetPlanetId = HOME_PLANET_ID,
                                missionType = MissionType.DEPLOY,
                                ships = mapOf(cShip to 1)
                            ),
                            fuelGas = fuel,
                            isInterSystem = stranded.systemId != homePlanet.systemId,
                            dualBeacon = WarpBeaconOps.isDualCorridorActive(state, stranded.systemId, homePlanet.systemId)
                        )
                    }
                }
            }

            // Апгрейд флагмана MK1 -> MK2 -> MK3 на планете с нужной верфью и лабораторией.
            val home = state.planet(HOME_PLANET_ID) ?: return
            val shipyardLvl = home.slots.firstOrNull { it.type == BuildingType.SHIPYARD }?.effectiveLevel ?: 0
            val labLvl = TechTree.empireTechLabLevel(state.planets, state.player.id)
            val flagship = home.stationedFleet.entries
                .firstOrNull { it.key.hull == ShipClass.CARRIER && it.value > 0 }
                ?.key ?: return
            val nextTier = FlagshipUpgrade.nextTier(flagship.tier) ?: return
            if (nextTier == ShipTier.MK3 && !archetype.pushMk3) return
            if (nextTier == ShipTier.MK2 && archetype == PlayerArchetype.CASUAL && currentDayIndex < 10) return
            if (shipyardLvl < ShipyardRules.shipyardLevelRequired(nextTier)) return
            if (labLvl < ShipyardRules.techLabLevelRequired(nextTier)) return
            if (FlagshipConditions.of(state.player, home.id, flagship).damaged) return

            val cost = FlagshipUpgrade.cost(flagship, nextTier)
            if (home.resources.covers(cost)) {
                tryCommand { server.upgradeFlagship(home.id, flagship) }
            } else {
                recordBottleneck(cost, home.resources)
            }
        }

        private suspend fun manageShipyardAndDefense() {
            val home = state.planet(HOME_PLANET_ID) ?: return
            val shipyardLvl = home.slots.firstOrNull { it.type == BuildingType.SHIPYARD }?.effectiveLevel ?: 0
            val labLvl = TechTree.empireTechLabLevel(state.planets, state.player.id)
            if (shipyardLvl <= 0 || home.shipBuildQueue.size >= 2) return

            val bestTier = when {
                archetype.pushMk3 && shipyardLvl >= 3 && labLvl >= 3 && highestFlagshipTier(state) == ShipTier.MK3 -> ShipTier.MK3
                shipyardLvl >= 2 && labLvl >= 1 && highestFlagshipTier(state).ordinal >= ShipTier.MK2.ordinal -> ShipTier.MK2
                else -> ShipTier.MK1
            }

            // 0. Если флагман погиб в пирровой победе и у империи 0 носителей — строим замену.
            if (countPlayerShips(state, ShipClass.CARRIER) == 0 && FleetLoadout.empireFlagshipLimit(state) >= 1) {
                val carrierTier = when {
                    archetype.pushMk3 && shipyardLvl >= 3 && labLvl >= 3 -> ShipTier.MK3
                    shipyardLvl >= 2 && labLvl >= 1 -> ShipTier.MK2
                    else -> ShipTier.MK1
                }
                val newCarrier = ShipType(ShipClass.CARRIER, carrierTier)
                val cost = Economy.shipCost(newCarrier, 1)
                if (home.resources.covers(cost)) {
                    tryCommand { server.buildShips(home.id, newCarrier, 1) }
                    return
                } else {
                    recordBottleneck(cost, home.resources)
                }
            }

            // 1. Строим CARGO-транспорты до целевого числа профиля.
            val totalCargoNow = countPlayerShips(state, ShipClass.CARGO)
            if (totalCargoNow < archetype.targetCargoShips) {
                val cargoTier = if (shipyardLvl >= 2 && labLvl >= 1 && currentDayIndex >= 6) ShipTier.MK2 else ShipTier.MK1
                val ship = ShipType(ShipClass.CARGO, cargoTier)
                val cost = Economy.shipCost(ship, 1)
                if (home.resources.covers(cost)) {
                    tryCommand { server.buildShips(home.id, ship, 1) }?.let { totalCargoBuilt++ }
                    return
                } else {
                    recordBottleneck(cost, home.resources)
                }
            }

            // 2. Пополняем боевой эскорт для заполнения ангара флагмана (с учётом контр-пика).
            val targetFighters = when (archetype) {
                PlayerArchetype.CASUAL -> 2
                PlayerArchetype.STANDARD -> 4
                PlayerArchetype.HARDCORE -> 6
            }
            val targetInterceptors = when (archetype) {
                PlayerArchetype.CASUAL -> 3
                PlayerArchetype.STANDARD -> 5
                PlayerArchetype.HARDCORE -> 7
            }
            val targetBombers = when (archetype) {
                PlayerArchetype.CASUAL -> 0
                PlayerArchetype.STANDARD -> 2
                PlayerArchetype.HARDCORE -> 4
            }

            val desired = listOf(
                ShipType(ShipClass.FIGHTER, bestTier) to targetFighters,
                ShipType(ShipClass.INTERCEPTOR, bestTier) to targetInterceptors,
                ShipType(ShipClass.BOMBER, bestTier) to targetBombers,
            )
            for ((ship, target) in desired) {
                if (target <= 0) continue
                val have = countPlayerShipsExact(state, ship)
                if (have < target) {
                    val cost = Economy.shipCost(ship, 1)
                    if (home.resources.covers(cost)) {
                        tryCommand { server.buildShips(home.id, ship, 1) }
                        return
                    } else {
                        recordBottleneck(cost, home.resources)
                    }
                }
            }

            // 3. Десант для захватов ИИ-колоний на HARDCORE.
            if (archetype.attackAiEmpires && home.troopBuildQueue.isEmpty()) {
                val inf = home.garrison[TroopType.INFANTRY] ?: 0
                if (inf < 30 && home.resources.metal >= 2_500.0 && home.resources.gas >= 1_000.0) {
                    tryCommand { server.buildTroops(home.id, TroopType.INFANTRY, 10) }
                }
            }
        }

        private suspend fun manageWarpBeacons() {
            if (!archetype.buildWarpBeacons) return
            val rules = balanceConfig.warpBeacons
            val cost = Resources(metal = rules.costMetal, gas = rules.costGas, crystals = rules.costCrystals)
            // Ставим маяк сначала в SOL, затем в первой внешней колонии с HQ >= 4.
            val candidates = state.ownedPlanets()
                .filter { it.hqLevel >= rules.requiredHqLevel && !WarpBeaconOps.isOperational(state, it.systemId, rules) }
                .sortedByDescending { if (it.systemId == HOME_SYSTEM_ID) 1 else 0 }
            val target = candidates.firstOrNull() ?: return
            if (target.resources.covers(cost)) {
                tryCommand { server.buildWarpBeacon(target.id) }?.let { beaconsBuilt++ }
            }
        }

        private suspend fun manageColoniesAndLogistics() {
            val owned = state.ownedPlanets()
            val home = state.planet(HOME_PLANET_ID) ?: return
            val colonyLimit = CommanderProgression.maxColoniesForLevel(CommanderProgression.level(state))

            // 1. Доставка ресурсов на новую колонию с HQ 0, чтобы она построила первый ШТАБ.
            val needsHqSeed = owned.firstOrNull { p ->
                p.id != HOME_PLANET_ID && p.hqLevel == 0 && p.resources.metal < 1_300.0 &&
                    state.fleets.none { it.ownerId == state.player.id && it.targetPlanetId == p.id && it.missionType == MissionType.TRANSPORT }
            }
            if (needsHqSeed != null) {
                val cargoShip = home.stationedFleet.entries
                    .filter { it.key.hull == ShipClass.CARGO && it.value > 0 }
                    .maxByOrNull { it.key.tier.ordinal }?.key
                val payload = Resources(metal = 1_600.0, gas = 800.0, crystals = 200.0)
                if (cargoShip != null && home.resources.covers(payload)) {
                    val fuel = estimateFuel(home, needsHqSeed.systemId, mapOf(cargoShip to 1), needsHqSeed)
                    if (home.resources.gas >= payload.gas + fuel) {
                        tryLaunchFleet(
                            LaunchFleetRequest(
                                originPlanetId = home.id,
                                targetPlanetId = needsHqSeed.id,
                                missionType = MissionType.TRANSPORT,
                                ships = mapOf(cargoShip to 1),
                                cargo = payload
                            ),
                            fuelGas = fuel,
                            isInterSystem = home.systemId != needsHqSeed.systemId,
                            dualBeacon = WarpBeaconOps.isDualCorridorActive(state, home.systemId, needsHqSeed.systemId)
                        )
                    } else {
                        recordBottleneck(Resources(gas = payload.gas + fuel), home.resources)
                    }
                }
            }

            // 2. Колонизация новых планет до targetColonies (не чаще 1 активной колонизации за раз).
            val colonizingNow = state.fleets.any { it.ownerId == state.player.id && it.missionType == MissionType.COLONIZE }
            val desiredColoniesNow = min(
                archetype.targetColonies,
                min(colonyLimit, 1 + (currentDayIndex + 1) / 2)
            )
            if (!colonizingNow && owned.size < desiredColoniesNow && home.resources.metal >= 2_200.0) {
                val target = pickColonizationTarget()
                if (target != null) {
                    val sameSystem = target.systemId == home.systemId
                    val carrier = findReadyCarrier(home)
                    val cargo = home.stationedFleet.entries.firstOrNull { it.key.hull == ShipClass.CARGO && it.value > 0 }?.key
                    val shipToSend = if (sameSystem && cargo != null) {
                        mapOf(cargo to 1)
                    } else if (carrier != null) {
                        mapOf(carrier to 1)
                    } else {
                        emptyMap()
                    }
                    if (shipToSend.isNotEmpty()) {
                        val fuel = estimateFuel(home, target.systemId, shipToSend, target)
                        if (home.resources.gas >= fuel) {
                            tryLaunchFleet(
                                LaunchFleetRequest(
                                    originPlanetId = home.id,
                                    targetPlanetId = target.id,
                                    missionType = MissionType.COLONIZE,
                                    ships = shipToSend,
                                    troops = emptyMap(),
                                    cargo = Resources()
                                ),
                                fuelGas = fuel,
                                isInterSystem = !sameSystem,
                                dualBeacon = WarpBeaconOps.isDualCorridorActive(state, home.systemId, target.systemId)
                            )
                        } else {
                            recordBottleneck(Resources(gas = fuel), home.resources)
                        }
                    }
                }
            }

            // 3. Настройка двусторонних авто-маршрутов A <-> B (колония -> столица).
            val activeRoutes = state.player.cargoAutoRoutes
            val routeLimit = CommanderProgression.maxAutoRoutesForLevel(CommanderProgression.level(state))
            if (activeRoutes.size < min(archetype.targetAutoRoutes, routeLimit) &&
                currentDayIndex != lastAutoRouteSetupDay &&
                countPlayerShips(state, ShipClass.CARGO) >= 2
            ) {
                val donor = owned.firstOrNull { p ->
                    p.id != HOME_PLANET_ID && p.hqLevel >= 2 &&
                        activeRoutes.none { it.fromPlanetId == p.id || it.toPlanetId == p.id }
                }
                if (donor != null) {
                    // Убедимся, что на доноре есть CARGO-корабль для старта авто-маршрута.
                    val donorHasCargo = donor.stationedFleet.any { it.key.hull == ShipClass.CARGO && it.value > 0 }
                    if (!donorHasCargo) {
                        val homeCargo = home.stationedFleet.entries.firstOrNull { it.key.hull == ShipClass.CARGO && it.value > 0 }?.key
                        if (homeCargo != null) {
                            val fuel = estimateFuel(home, donor.systemId, mapOf(homeCargo to 1), donor)
                            if (home.resources.gas >= fuel) {
                                tryLaunchFleet(
                                    LaunchFleetRequest(
                                        originPlanetId = home.id,
                                        targetPlanetId = donor.id,
                                        missionType = MissionType.TRANSPORT,
                                        ships = mapOf(homeCargo to 1),
                                        cargo = Resources(metal = 200.0)
                                    ),
                                    fuelGas = fuel,
                                    isInterSystem = home.systemId != donor.systemId,
                                    dualBeacon = WarpBeaconOps.isDualCorridorActive(state, home.systemId, donor.systemId)
                                )
                            }
                        }
                    } else {
                        tryCommand {
                            server.createBidirectionalCargoAutoRoute(
                                fromPlanetId = donor.id,
                                toPlanetId = HOME_PLANET_ID,
                                metalAmount = 1_200.0,
                                gasAmount = 800.0,
                                crystalsAmount = 350.0,
                                returnMetalAmount = 400.0,
                                returnGasAmount = 200.0,
                                returnCrystalAmount = 0.0,
                                reservePercent = 25
                            )
                        }?.let { lastAutoRouteSetupDay = currentDayIndex }
                    }
                }
            }
        }

        private suspend fun manageAnomaliesAndCitadels() {
            if (dailyAnomaliesLaunched >= archetype.maxDailyAnomalies) return
            val home = state.planet(HOME_PLANET_ID) ?: return

            // 2. Активный скан систем по профилю: CASUAL сканирует SOL, STANDARD/HARDCORE — также внешние системы Колец 2–3.
            val scanSystems = buildList {
                if (archetype != PlayerArchetype.CASUAL) {
                    state.ownedPlanets().map { it.systemId }.distinct().filter { it != HOME_SYSTEM_ID }.forEach { add(it) }
                    if (archetype == PlayerArchetype.STANDARD) add("system_altair")
                    if (archetype == PlayerArchetype.HARDCORE) {
                        add("system_altair")
                        add("system_kepler")
                    }
                }
                add(HOME_SYSTEM_ID)
            }.distinct()
            for (sysId in scanSystems) {
                if (state.anomalies.none { it.systemId == sysId && it.isActiveAt(clock) }) {
                    tryCommand { server.scanForEvent(sysId) }
                }
            }

            val busyTargetIds = state.fleets.mapNotNull { it.targetAnomalyId }.toSet()
            val candidates = state.anomalies
                .filter { it.isActiveAt(clock) && it.id !in busyTargetIds }
                .filter { anom ->
                    val ring = WorldDifficulty.ringOf(state.system(anom.systemId), balanceConfig.worldDifficulty)
                    ring.tier <= archetype.maxRingAllowed
                }

            // 1. Мирные аномалии: STANDARD/HARDCORE шлют CARGO (если богат и есть свободный), CASUAL — перехватчик.
            val peaceful = candidates
                .filter { it.guardFleet.isEmpty() }
                .sortedWith(
                    compareBy<SpaceAnomaly> { if (it.systemId == HOME_SYSTEM_ID) 0 else 1 }
                        .thenByDescending { it.rewardResources.totalUnits }
                )
            for (anom in peaceful.take(2)) {
                if (dailyAnomaliesLaunched >= archetype.maxDailyAnomalies) break
                val freshHome = state.planet(HOME_PLANET_ID) ?: break
                val isInter = anom.systemId != freshHome.systemId
                val preferCargo = archetype.useCargoOnPeaceful && anom.rewardResources.totalUnits >= 500.0
                val cargoShip = freshHome.stationedFleet.entries
                    .filter { it.key.hull == ShipClass.CARGO && it.value > 0 }
                    .maxByOrNull { it.key.tier.ordinal }?.key
                val intShip = freshHome.stationedFleet.entries
                    .filter { it.key.hull == ShipClass.INTERCEPTOR && it.value > 0 }
                    .minByOrNull { it.key.tier.ordinal }?.key
                val (ships, category) = when {
                    preferCargo && cargoShip != null -> mapOf(cargoShip to 1) to SalvageCategory.CARGO
                    intShip != null -> mapOf(intShip to 1) to SalvageCategory.INTERCEPTOR
                    cargoShip != null -> mapOf(cargoShip to 1) to SalvageCategory.CARGO
                    else -> continue
                }
                val fuel = if (isInter) estimateAnomalyFuel(freshHome, anom, ships) else 0.0
                if (isInter && freshHome.resources.gas < fuel + 120.0) {
                    recordBottleneck(Resources(gas = fuel + 120.0), freshHome.resources)
                    continue
                }
                val ring = WorldDifficulty.ringOf(state.system(anom.systemId), balanceConfig.worldDifficulty)
                val dualBeacon = isInter && WarpBeaconOps.isDualCorridorActive(state, freshHome.systemId, anom.systemId)
                tryRaidAnomaly(freshHome, anom, ships, category, isCombat = false, ring = ring, fuelGas = fuel, dualBeacon = dualBeacon)
            }

            // 2. Боевые аномалии (с флагманом + ангаром, контр-пик для STANDARD/HARDCORE).
            if (dailyAnomaliesLaunched < archetype.maxDailyAnomalies) {
                val freshHome = state.planet(HOME_PLANET_ID) ?: return
                val carrier = findReadyCarrier(freshHome)
                if (carrier != null) {
                    val combatAnom = candidates
                        .filter { it.guardFleet.isNotEmpty() }
                        .filter { anom ->
                            val sys = state.system(anom.systemId)
                            val ring = WorldDifficulty.ringOf(sys, balanceConfig.worldDifficulty)
                            if (ring == DifficultyRing.RING_3 && carrier.tier == ShipTier.MK1) false else true
                        }
                        .sortedWith(
                            // STANDARD с MK2 предпочитает Кольцо 2; HARDCORE — Кольца 2–3 (пульсары и фронтир).
                            compareByDescending<SpaceAnomaly> { anom ->
                                val ring = WorldDifficulty.ringOf(state.system(anom.systemId), balanceConfig.worldDifficulty)
                                when (archetype) {
                                    PlayerArchetype.CASUAL -> if (ring == DifficultyRing.RING_1) 10 else 0
                                    PlayerArchetype.STANDARD -> if (carrier.tier.ordinal >= ShipTier.MK2.ordinal && ring == DifficultyRing.RING_2) 10 else if (ring == DifficultyRing.RING_1) 5 else 0
                                    PlayerArchetype.HARDCORE -> ring.tier * 10
                                }
                            }.thenBy { WorldDifficulty.fleetPower(it.guardFleet) }
                        )
                        .firstOrNull { anom ->
                            val fleet = assembleCombatFleet(freshHome, carrier, anom.guardFleet, archetype.useCounterPick)
                            val ourPower = WorldDifficulty.fleetPower(fleet)
                            val guardPower = WorldDifficulty.fleetPower(anom.guardFleet)
                            val ring = WorldDifficulty.ringOf(state.system(anom.systemId), balanceConfig.worldDifficulty)
                            val minRatio = when {
                                ring == DifficultyRing.RING_3 -> 1.05
                                ring == DifficultyRing.RING_2 && archetype.useCounterPick -> 0.88
                                archetype.useCounterPick -> 0.85
                                else -> 1.05
                            }
                            fleet.size >= 2 && ourPower >= guardPower * minRatio
                        }
                    if (combatAnom != null) {
                        val fleet = assembleCombatFleet(freshHome, carrier, combatAnom.guardFleet, archetype.useCounterPick)
                        val isInter = combatAnom.systemId != freshHome.systemId
                        val fuel = if (isInter) estimateAnomalyFuel(freshHome, combatAnom, fleet) else 0.0
                        if (!isInter || freshHome.resources.gas >= fuel + 150.0) {
                            val ring = WorldDifficulty.ringOf(state.system(combatAnom.systemId), balanceConfig.worldDifficulty)
                            val dualBeacon = isInter && WarpBeaconOps.isDualCorridorActive(state, freshHome.systemId, combatAnom.systemId)
                            tryRaidAnomaly(freshHome, combatAnom, fleet, SalvageCategory.CARRIER, isCombat = true, ring = ring, fuelGas = fuel, dualBeacon = dualBeacon)
                        } else {
                            recordBottleneck(Resources(gas = fuel + 150.0), freshHome.resources)
                        }
                    }
                }
            }

            // 3. Пиратские цитадели на HARDCORE (глубокое сканирование + штурм на MK2/MK3).
            if (archetype.farmPulsarsAndCitadels && dailyAnomaliesLaunched < archetype.maxDailyAnomalies) {
                val scannerPlanet = state.ownedPlanets().firstOrNull { it.scannerLevel >= 1 }
                if (scannerPlanet != null && state.pirateCitadels.none { it.discoveredByPlayer && !it.cleared && it.isActiveAt(clock) }) {
                    tryCommand { server.scanDeepSpace(scannerPlanet.id) }
                }
                val freshHome = state.planet(HOME_PLANET_ID) ?: return
                val carrier = findReadyCarrier(freshHome)
                if (carrier != null && carrier.tier.ordinal >= ShipTier.MK2.ordinal) {
                    val citadel = state.pirateCitadels
                        .filter { it.discoveredByPlayer && !it.cleared && it.isActiveAt(clock) }
                        .filter { c -> state.fleets.none { it.targetCitadelId == c.id } }
                        .minByOrNull { it.powerTier }
                    if (citadel != null) {
                        val guard = WorldDifficulty.citadelGuardFleet(
                            citadel,
                            WorldDifficulty.typicalPlayerFleetPower(state),
                            balanceConfig.worldDifficulty
                        )
                        val fleet = assembleCombatFleet(freshHome, carrier, guard, useCounterPick = true)
                        if (WorldDifficulty.fleetPower(fleet) >= WorldDifficulty.fleetPower(guard) * 0.90) {
                            val homeSys = state.system(freshHome.systemId)
                            val dist = if (homeSys != null) kotlin.math.hypot(citadel.gx - homeSys.x, citadel.gy - homeSys.y) else 25.0
                            val fuel = Economy.interSystemFuelCost(fleet, dist, false, balanceConfig)
                            if (freshHome.resources.gas >= fuel + 200.0) {
                                val prevIds = state.fleets.mapTo(HashSet()) { it.missionId }
                                tryCommand { server.attackPirateCitadel(freshHome.id, citadel.id, fleet) }?.let { after ->
                                    val newM = after.fleets.firstOrNull { it.missionId !in prevIds }
                                    if (newM != null) {
                                        dailyAnomaliesLaunched++
                                        recordFuelSpend(newM.fuelGasSpent, dualBeacon = false, isInter = true)
                                        trackedMissions[newM.missionId] = TrackedMission(
                                            missionId = newM.missionId,
                                            category = SalvageCategory.CARRIER,
                                            isCombat = true,
                                            isCitadel = true,
                                            ring = WorldDifficulty.ringOfCitadel(citadel, balanceConfig.worldDifficulty),
                                            committedShips = fleet,
                                            fuelGasSpent = newM.fuelGasSpent,
                                            expectedRewardTotal = citadel.rewardMetal + citadel.rewardGas + citadel.rewardCrystal,
                                            flagshipTier = carrier.tier
                                        )
                                    }
                                }
                            } else {
                                recordBottleneck(Resources(gas = fuel + 200.0), freshHome.resources)
                            }
                        }
                    }
                }
            }
        }

        private suspend fun manageAiContestation() {
            if (currentDayIndex < 3) return
            val home = state.planet(HOME_PLANET_ID) ?: return
            // Целевой ИИ-альянс для пограничного конфликта (провоцируем напряжённость через разведку и штурмы).
            val rivalAlliance = state.alliances.firstOrNull { it.id == "alliance_xylar" }
                ?: state.alliances.firstOrNull() ?: return
            val rivalMembers = rivalAlliance.members.map { it.playerId }.toSet()

            // 1. Разведвылет по пограничной базе ИИ (поднимает tension +8 и даёт разведданные).
            if (state.fleets.none { it.ownerId == state.player.id && it.missionType == MissionType.SPY }) {
                val spyShip = home.stationedFleet.entries
                    .firstOrNull { it.key.hull == ShipClass.INTERCEPTOR && it.value > 0 }?.key
                val spyTarget = state.planets.firstOrNull { it.ownerId in rivalMembers }
                if (spyShip != null && spyTarget != null && rivalAlliance.aiBorderTension < 85) {
                    val fuel = estimateFuel(home, spyTarget.systemId, mapOf(spyShip to 1), spyTarget)
                    if (home.resources.gas >= fuel + 100.0) {
                        tryLaunchFleet(
                            LaunchFleetRequest(
                                originPlanetId = home.id,
                                targetPlanetId = spyTarget.id,
                                missionType = MissionType.SPY,
                                ships = mapOf(spyShip to 1)
                            ),
                            fuelGas = fuel,
                            isInterSystem = home.systemId != spyTarget.systemId,
                            dualBeacon = WarpBeaconOps.isDualCorridorActive(state, home.systemId, spyTarget.systemId)
                        )
                    }
                }
            }

            // 2. Штурм пограничной планеты ИИ (или нейтрального аванпоста planet_kepler) при готовности флота.
            val carrier = findReadyCarrier(home) ?: return
            if (carrier.tier == ShipTier.MK1) return
            if (state.fleets.any { it.ownerId == state.player.id && it.missionType == MissionType.ATTACK && it.targetPlanetId != null }) return

            val target = state.planets
                .filter { p ->
                    p.isCapturable && p.ownerId != state.player.id && p.ownerId != null &&
                        (p.ownerId in rivalMembers || p.id == "planet_kepler") &&
                        (p.hqLevel >= balanceConfig.capture.minimumHqLevel || p.id == "planet_kepler")
                }
                .minByOrNull { WorldDifficulty.fleetPower(it.stationedFleet) + it.garrison.values.sum() * 15.0 }
                ?: return
            val fleet = assembleCombatFleet(home, carrier, target.stationedFleet, useCounterPick = true)
            val troops = mapOf(TroopType.INFANTRY to min(home.garrison[TroopType.INFANTRY] ?: 0, 20))
                .filterValues { it > 0 }
            if (fleet.size < 2 || troops.isEmpty()) return
            if (WorldDifficulty.fleetPower(fleet) < WorldDifficulty.fleetPower(target.stationedFleet) * 1.10) return
            val fuel = estimateFuel(home, target.systemId, fleet, target)
            if (home.resources.gas < fuel + 250.0) return
            tryLaunchFleet(
                LaunchFleetRequest(
                    originPlanetId = home.id,
                    targetPlanetId = target.id,
                    missionType = MissionType.ATTACK,
                    ships = fleet,
                    troops = troops
                ),
                fuelGas = fuel,
                isInterSystem = home.systemId != target.systemId,
                dualBeacon = WarpBeaconOps.isDualCorridorActive(state, home.systemId, target.systemId)
            )
        }

        private fun assembleCombatFleet(
            planet: Planet,
            carrier: ShipType,
            enemyShips: Map<ShipType, Int>,
            useCounterPick: Boolean,
        ): Map<ShipType, Int> {
            val hangarCap = balanceConfig.flagship.capacitySlots(carrier.tier)
            var used = 0
            val chosen = linkedMapOf(carrier to 1)

            // Определяем приоритет классов под контр-матрицу V71a (×1.45):
            // Против бомберов -> FIGHTER, против истребителей -> INTERCEPTOR, против носителя/обороны -> BOMBER.
            val enemyBombers = enemyShips.entries.filter { it.key.hull == ShipClass.BOMBER }.sumOf { it.value }
            val enemyFighters = enemyShips.entries.filter { it.key.hull == ShipClass.FIGHTER }.sumOf { it.value }
            val enemyCarriers = enemyShips.entries.filter { it.key.hull == ShipClass.CARRIER }.sumOf { it.value }

            val hullOrder = if (useCounterPick) {
                when {
                    enemyCarriers > 0 -> listOf(ShipClass.BOMBER, ShipClass.FIGHTER, ShipClass.INTERCEPTOR)
                    enemyBombers >= enemyFighters && enemyBombers > 0 -> listOf(ShipClass.FIGHTER, ShipClass.INTERCEPTOR, ShipClass.BOMBER)
                    enemyFighters > 0 -> listOf(ShipClass.INTERCEPTOR, ShipClass.FIGHTER, ShipClass.BOMBER)
                    else -> listOf(ShipClass.FIGHTER, ShipClass.INTERCEPTOR, ShipClass.BOMBER)
                }
            } else {
                listOf(ShipClass.FIGHTER, ShipClass.INTERCEPTOR, ShipClass.BOMBER)
            }

            val available = planet.stationedFleet.entries
                .filter { (s, c) -> c > 0 && FlagshipHangar.isHangarCapable(s) }
                .sortedWith(
                    compareBy<Map.Entry<ShipType, Int>> { hullOrder.indexOf(it.key.hull).let { idx -> if (idx < 0) 99 else idx } }
                        .thenByDescending { it.key.tier.ordinal }
                )

            for ((ship, count) in available) {
                val slotCost = FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                var canAdd = min(count, (hangarCap - used) / slotCost)
                if (canAdd > 0) {
                    chosen[ship] = (chosen[ship] ?: 0) + canAdd
                    used += canAdd * slotCost
                }
            }
            return chosen
        }

        private fun pickColonizationTarget(): Planet? {
            val homeSys = state.system(HOME_SYSTEM_ID) ?: return null
            val ownedCount = state.ownedPlanets().size
            val unowned = state.planets.filter { p ->
                p.ownerId == null && p.isColonizable &&
                    state.system(p.systemId)?.starClass != StarClass.PULSAR
            }
            val inAllowedRings = unowned.filter { p ->
                val ring = WorldDifficulty.ringOf(state.system(p.systemId), balanceConfig.worldDifficulty)
                ring.tier <= archetype.maxRingAllowed
            }
            // STANDARD/HARDCORE начиная с 3-й колонии целенаправленно выходят в Кольцо 2 (чтобы поставить Сканер и фармить Кольцо 2).
            val preferRing2 = archetype != PlayerArchetype.CASUAL && ownedCount >= 2 &&
                state.ownedPlanets().none { WorldDifficulty.ringOf(state.system(it.systemId), balanceConfig.worldDifficulty) == DifficultyRing.RING_2 }
            val pool = if (preferRing2) {
                inAllowedRings.filter { WorldDifficulty.ringOf(state.system(it.systemId), balanceConfig.worldDifficulty) == DifficultyRing.RING_2 }
                    .ifEmpty { inAllowedRings }
            } else {
                inAllowedRings
            }
            return pool.minByOrNull { p ->
                val sys = state.system(p.systemId)
                val sameBonus = if (p.systemId == HOME_SYSTEM_ID) -100.0 else 0.0
                val dist = if (sys != null) kotlin.math.hypot(sys.x - homeSys.x, sys.y - homeSys.y) else 50.0
                sameBonus + dist
            }
        }

        private fun findReadyCarrier(planet: Planet): ShipType? =
            planet.stationedFleet.entries
                .filter { (ship, count) ->
                    count > 0 && ship.hull == ShipClass.CARRIER &&
                        !FlagshipConditions.of(state.player, planet.id, ship).damaged
                }
                .maxByOrNull { it.key.tier.ordinal }
                ?.key

        private fun estimateFuel(origin: Planet, targetSystemId: String, ships: Map<ShipType, Int>, targetPlanet: Planet): Double {
            if (origin.systemId == targetSystemId) return 0.0
            val from = state.system(origin.systemId) ?: return 0.0
            val to = state.system(targetSystemId) ?: return 0.0
            val dist = Economy.distanceUnits(from, state.planetLocalCoords(origin), to, state.planetLocalCoords(targetPlanet))
            val dual = WarpBeaconOps.isDualCorridorActive(state, origin.systemId, targetSystemId)
            return Economy.interSystemFuelCost(ships, dist, dual, balanceConfig)
        }

        private fun estimateAnomalyFuel(origin: Planet, anom: SpaceAnomaly, ships: Map<ShipType, Int>): Double {
            if (origin.systemId == anom.systemId) return 0.0
            val from = state.system(origin.systemId) ?: return 0.0
            val to = state.system(anom.systemId) ?: return 0.0
            val dist = Economy.distanceUnits(from, state.planetLocalCoords(origin), to, state.anomalyLocalCoords(anom))
            val dual = WarpBeaconOps.isDualCorridorActive(state, origin.systemId, anom.systemId)
            return Economy.interSystemFuelCost(ships, dist, dual, balanceConfig)
        }

        private suspend fun tryRaidAnomaly(
            origin: Planet,
            anom: SpaceAnomaly,
            ships: Map<ShipType, Int>,
            category: SalvageCategory,
            isCombat: Boolean,
            ring: DifficultyRing,
            fuelGas: Double,
            dualBeacon: Boolean,
        ) {
            val prevIds = state.fleets.mapTo(HashSet()) { it.missionId }
            val after = tryCommand {
                server.raidAnomaly(RaidAnomalyRequest(origin.id, anom.id, ships))
            } ?: return
            val newM = after.fleets.firstOrNull { it.missionId !in prevIds } ?: return
            dailyAnomaliesLaunched++
            val isInter = origin.systemId != anom.systemId
            recordFuelSpend(newM.fuelGasSpent.coerceAtLeast(fuelGas), dualBeacon, isInter)
            trackedMissions[newM.missionId] = TrackedMission(
                missionId = newM.missionId,
                category = category,
                isCombat = isCombat,
                isCitadel = false,
                ring = ring,
                committedShips = ships,
                fuelGasSpent = newM.fuelGasSpent,
                expectedRewardTotal = anom.rewardResources.totalUnits,
                flagshipTier = ships.keys.firstOrNull { it.hull == ShipClass.CARRIER }?.tier
            )
        }

        private suspend fun tryLaunchFleet(
            req: LaunchFleetRequest,
            fuelGas: Double,
            isInterSystem: Boolean,
            dualBeacon: Boolean,
        ) {
            val prevIds = state.fleets.mapTo(HashSet()) { it.missionId }
            val after = tryCommand { server.launchFleet(req) } ?: return
            val newM = after.fleets.firstOrNull { it.missionId !in prevIds }
            recordFuelSpend(newM?.fuelGasSpent ?: fuelGas, dualBeacon, isInterSystem)
        }

        private fun recordFuelSpend(gasSpent: Double, dualBeacon: Boolean, isInter: Boolean) {
            if (!isInter || gasSpent <= 0.0) return
            totalFuelGasSpent += gasSpent
            interSystemLaunches++
            if (dualBeacon) beaconDiscountedLaunches++
            val hourlyGas = currentEmpireHourlyGas(state).coerceAtLeast(1.0)
            val tier = highestFlagshipTier(state)
            fuelShareSamplesByTier.getOrPut(tier) { mutableListOf() } += (gasSpent / hourlyGas * 100.0)
        }

        private suspend fun tryCommand(block: suspend () -> GameState): GameState? =
            try {
                val next = block()
                state = next
                observeEventsAndState(next)
                next
            } catch (_: GameException) {
                null
            }

        /** Отслеживает завершённые/возвращающиеся аномалийные миссии для точной экономики трофеев и боёв. */
        private fun reconcileMissions(before: GameState, after: GameState): Double {
            var deliveredLootThisStep = 0.0
            val afterMap = after.fleets.associateBy { it.missionId }
            val beforeMap = before.fleets.associateBy { it.missionId }

            // 1. Фиксируем момент перехода в RETURNING (здесь известны выжившие корабли и точный cargo!).
            for ((id, tracked) in trackedMissions.entries.toList()) {
                val cur = afterMap[id]
                val prev = beforeMap[id]
                if (cur != null && cur.status == MissionStatus.RETURNING && id !in returningLootRecorded) {
                    returningLootRecorded += id
                    val loot = cur.cargo.totalUnits
                    val cap = FleetLoadout.salvageCapacity(cur.ships, after.techTree, balanceConfig).coerceAtLeast(1.0)
                    val won = !tracked.isCombat || loot > 0.0 ||
                        after.empireEvents.any { it.anomalyId == cur.targetAnomalyId && it.kind == EmpireEventKind.ANOMALY_RAIDED }
                    if (!tracked.isCombat || won) {
                        val st = salvageByCategory.getValue(tracked.category)
                        st.flights++
                        st.fillRatioSum += (loot / cap).coerceIn(0.0, 1.0)
                        st.totalLootUnits += loot
                        if (tracked.expectedRewardTotal > cap + 1.0 || loot >= cap - 1.0 && tracked.expectedRewardTotal > loot + 1.0) {
                            st.overflowCount++
                        }
                    }
                    if (tracked.isCombat) {
                        recordCombatOutcome(tracked, cur.ships, loot, won)
                    }
                } else if (cur == null && prev != null) {
                    // Миссия завершилась полностью за этот шаг (могла и успеть перейти в RETURNING и вернуться в офлайне).
                    if (id !in returningLootRecorded) {
                        returningLootRecorded += id
                        // Если миссия была уже RETURNING до шага — она просто долетела домой!
                        if (prev.status == MissionStatus.RETURNING) {
                            deliveredLootThisStep += prev.cargo.totalUnits
                            anomalyIncomeTotal += prev.cargo.totalUnits
                        } else {
                            // Бой проигран без выживших (или в длинном офлайне успел сходить и вернуться).
                            val wonEvent = after.empireEvents.any { e ->
                                e.id !in seenEventIds &&
                                    (e.kind == EmpireEventKind.ANOMALY_RAIDED || e.kind == EmpireEventKind.ANOMALY_SCOUTED) &&
                                    (e.anomalyId == prev.targetAnomalyId || tracked.isCitadel)
                            }
                            if (wonEvent) {
                                val cap = FleetLoadout.salvageCapacity(tracked.committedShips, after.techTree, balanceConfig).coerceAtLeast(1.0)
                                val approxLoot = min(tracked.expectedRewardTotal, cap)
                                val st = salvageByCategory.getValue(tracked.category)
                                st.flights++
                                st.fillRatioSum += (approxLoot / cap).coerceIn(0.0, 1.0)
                                st.totalLootUnits += approxLoot
                                if (tracked.expectedRewardTotal > cap + 1.0) st.overflowCount++
                                deliveredLootThisStep += approxLoot
                                anomalyIncomeTotal += approxLoot
                                if (tracked.isCombat) {
                                    recordCombatOutcome(tracked, tracked.committedShips, approxLoot, won = true)
                                }
                            } else if (tracked.isCombat) {
                                recordCombatOutcome(tracked, emptyMap(), 0.0, won = false)
                            }
                        }
                    } else if (prev.status == MissionStatus.RETURNING) {
                        deliveredLootThisStep += prev.cargo.totalUnits
                        anomalyIncomeTotal += prev.cargo.totalUnits
                    }
                    trackedMissions.remove(id)
                }
            }
            return deliveredLootThisStep
        }

        private fun recordCombatOutcome(
            tracked: TrackedMission,
            survivingShips: Map<ShipType, Int>,
            lootUnits: Double,
            won: Boolean,
        ) {
            combatBattles++
            ringAttempts[tracked.ring] = (ringAttempts[tracked.ring] ?: 0) + 1
            if (won) {
                combatWins++
                ringWins[tracked.ring] = (ringWins[tracked.ring] ?: 0) + 1
            }
            combatGrossLoot += lootUnits
            combatFuelCost += tracked.fuelGasSpent
            // Стоимость потерянных эскортных кораблей (флагман не уничтожается, а уходит в ремонт при поражении).
            var lostCost = 0.0
            for ((ship, committed) in tracked.committedShips) {
                if (ship.hull == ShipClass.CARRIER) continue
                val survived = survivingShips[ship] ?: 0
                val lost = (committed - survived).coerceAtLeast(0)
                if (lost > 0) {
                    lostCost += Economy.shipCost(ship, lost).totalUnits
                }
            }
            combatLostShipCost += lostCost
            if (!won && tracked.flagshipTier != null) {
                combatRepairCost += balanceConfig.flagshipRepair.cost(tracked.flagshipTier).totalUnits
            }
        }

        private fun observeEventsAndState(s: GameState) {
            if (s.planet(HOME_PLANET_ID)?.ownerId != s.player.id) {
                solAlwaysOwned = false
            }
            recordMilestones(s)

            for (raid in s.activeRaids) {
                if (raid.id !in seenRaidIds) {
                    seenRaidIds += raid.id
                    if (raid.isCaptureAssault) captureAttempts++
                }
            }
            for (ev in s.empireEvents) {
                if (ev.id in seenEventIds) continue
                seenEventIds += ev.id
                when (ev.kind) {
                    EmpireEventKind.PIRATE_RAID -> pirateRaids++
                    EmpireEventKind.AI_RAID -> {
                        aiRaids++
                        if (ev.title.contains("ЗАХВАТ", ignoreCase = true) || ev.detail.contains("ЗАХВАТ", ignoreCase = true)) {
                            captureAttempts++
                        }
                    }
                    else -> {
                        if (ev.title.contains("УВОД ФЛАГМАНА", ignoreCase = true)) {
                            avoidCombatEvacuations++
                        }
                    }
                }
            }
        }

        private fun recordMilestones(s: GameState) {
            val hours = (clock - START_TS).toDouble() / HOUR_MS.toDouble()
            val maxHq = s.ownedPlanets().maxOfOrNull { it.hqLevel } ?: 1
            for (lvl in 2..maxHq) {
                hqReachedHour.putIfAbsent(lvl, hours)
            }
            val colonies = s.ownedPlanets().size
            for (c in 2..colonies) {
                colonyReachedHour.putIfAbsent(c, hours)
            }
            val maxLab = TechTree.empireTechLabLevel(s.planets, s.player.id)
            for (l in 2..maxLab) {
                techLabReachedHour.putIfAbsent(l, hours)
            }
            val bestTier = highestFlagshipTier(s)
            for (t in ShipTier.entries) {
                if (t.ordinal <= bestTier.ordinal) {
                    flagshipTierReachedHour.putIfAbsent(t, hours)
                }
            }
        }

        private fun sampleStorageOverflow(s: GameState) {
            if (currentDayIndex <= 3) return
            // Считаем долю «плането-снимков» после дня 3, где ВСЕ 3 ресурса склада (или средний запас >= 98% крышки) хронически забиты.
            val owned = s.ownedPlanets()
            for (p in owned) {
                totalSamplesAfterDay3++
                val cap = Economy.storageCapacity(p)
                val avgFill = (p.resources.metal + p.resources.gas + p.resources.crystals) / (3.0 * cap)
                if (avgFill >= 0.95) overflowSamplesAfterDay3++
            }
        }

        private fun recordBottleneck(cost: Resources, available: Resources) {
            if (cost.metal > available.metal + Resources.EPSILON) bottleneckMtl++
            if (cost.gas > available.gas + Resources.EPSILON) bottleneckGas++
            if (cost.crystals > available.crystals + Resources.EPSILON) bottleneckCry++
        }

        private fun estimateMineAccrual(s: GameState, dtMs: Long): Double {
            if (dtMs <= 0L) return 0.0
            val sec = dtMs / 1000.0
            return s.ownedPlanets().sumOf { p ->
                val rate = Economy.productionPerSecond(p, s.player.faction, balanceConfig, s.techTree)
                val cap = Economy.storageCapacity(p)
                val accrued = p.resources.accrued(rate, sec, cap)
                ((accrued.metal - p.resources.metal).coerceAtLeast(0.0) +
                    (accrued.gas - p.resources.gas).coerceAtLeast(0.0) +
                    (accrued.crystals - p.resources.crystals).coerceAtLeast(0.0))
            }
        }

        private fun computeTickMineGain(before: GameState, after: GameState, nonMineDelivered: Double): Double {
            val stockBefore = before.ownedPlanets().sumOf { it.resources.totalUnits }
            val stockAfter = after.ownedPlanets().sumOf { it.resources.totalUnits }
            val rawDelta = (stockAfter - stockBefore - nonMineDelivered).coerceAtLeast(0.0)
            val theoretical = estimateMineAccrual(before, after.serverTimestamp - before.serverTimestamp)
            return min(rawDelta, theoretical * 1.15)
        }

        private fun newlyClaimedMilestoneUnits(prevClaimed: Set<Int>, after: GameState): Double {
            val added = after.player.claimedCommanderMilestones - prevClaimed
            return added.sumOf { lvl -> CommanderProgression.milestoneForLevel(lvl)?.reward?.totalUnits ?: 0.0 }
        }

        private fun captureCheckpoint(day: Int): DaySnapshot {
            val aiMap = countAiBases(state)
            val totalCost = combatLostShipCost + combatRepairCost + combatFuelCost
            val roi = if (totalCost <= 1.0) 0.0 else (combatGrossLoot - totalCost) / totalCost * 100.0
            val winRate = if (combatBattles == 0) 0.0 else combatWins.toDouble() / combatBattles * 100.0
            val ovf = if (totalSamplesAfterDay3 == 0) 0.0 else overflowSamplesAfterDay3.toDouble() / totalSamplesAfterDay3 * 100.0
            return DaySnapshot(
                day = day,
                maxHq = state.ownedPlanets().maxOfOrNull { it.hqLevel } ?: 1,
                colonies = state.ownedPlanets().size,
                maxTechLab = TechTree.empireTechLabLevel(state.planets, state.player.id),
                highestFlagshipTier = highestFlagshipTier(state),
                commanderLevel = CommanderProgression.level(state),
                cargoBuilt = totalCargoBuilt,
                mineIncome = mineIncomeTotal,
                anomalyIncome = anomalyIncomeTotal,
                contractBonusIncome = contractBonusIncomeTotal,
                overflowSamplesPctAfterDay3 = ovf,
                fuelGasTotal = totalFuelGasSpent,
                gasMineHourly = currentEmpireHourlyGas(state),
                combatWinRatePct = winRate,
                combatRoiPct = roi,
                aiTotalBases = aiMap.values.sum(),
                aiBasesByAlliance = aiMap,
                aiRaids = aiRaids,
                captureAttempts = captureAttempts,
                coloniesLost = coloniesLost,
            )
        }
    }

    // -------------------------------------------------------------------------
    // Вспомогательные функции аналитики и стендовые пробы колец / топлива
    // -------------------------------------------------------------------------

    private fun countAiBases(state: GameState): Map<String, Int> =
        state.alliances.associate { alliance ->
            val members = alliance.members.map { it.playerId }.toSet()
            alliance.tag to state.planets.count { it.ownerId in members }
        }

    private fun highestFlagshipTier(state: GameState): ShipTier {
        var best = ShipTier.MK1
        state.ownedPlanets().forEach { p ->
            p.stationedFleet.forEach { (s, c) ->
                if (c > 0 && s.hull == ShipClass.CARRIER && s.tier.ordinal > best.ordinal) best = s.tier
            }
        }
        state.fleets.filter { it.ownerId == state.player.id }.forEach { m ->
            m.ships.forEach { (s, c) ->
                if (c > 0 && s.hull == ShipClass.CARRIER && s.tier.ordinal > best.ordinal) best = s.tier
            }
        }
        return best
    }

    private fun countPlayerShips(state: GameState, hull: ShipClass): Int {
        val stationed = state.ownedPlanets().sumOf { p ->
            p.stationedFleet.entries.filter { it.key.hull == hull }.sumOf { it.value } +
                p.shipBuildQueue.filter { it.shipType.hull == hull }.sumOf { it.remainingCount }
        }
        val flying = state.fleets.filter { it.ownerId == state.player.id }.sumOf { m ->
            m.ships.entries.filter { it.key.hull == hull }.sumOf { it.value }
        }
        return stationed + flying
    }

    private fun countPlayerShipsExact(state: GameState, ship: ShipType): Int {
        val stationed = state.ownedPlanets().sumOf { p ->
            (p.stationedFleet[ship] ?: 0) +
                p.shipBuildQueue.filter { it.shipType == ship }.sumOf { it.remainingCount }
        }
        val flying = state.fleets.filter { it.ownerId == state.player.id }.sumOf { m ->
            m.ships[ship] ?: 0
        }
        return stationed + flying
    }

    private fun currentEmpireHourlyGas(state: GameState): Double =
        state.ownedPlanets().sumOf { p ->
            Economy.productionPerSecond(p, state.player.faction, state.balanceConfig, state.techTree).gas * Economy.SECONDS_PER_HOUR
        }

    /** Контрольная проба 3 колец сложности на реальном [CombatEngine] + [WorldDifficulty]. */
    private fun runDifficultyRingProbe(cfg: BalanceConfig): RingProbeResult {
        val base = GameStateSeed.newGame(START_TS).copy(balanceConfig = cfg)
        val engine = CombatEngine()
        val sol = base.system("system_sol")!!
        val altair = base.system("system_altair")!! // Ring 2
        val vela = base.system("system_vela_x1")!! // Ring 3 Pulsar

        fun winRate(
            system: com.voidalliances.core.model.StarSystem,
            type: AnomalyType,
            baselineHq: Int,
            baselineTier: ShipTier,
            attackerFleet: Map<ShipType, Int>,
            trials: Int = 12,
        ): Double {
            val baseline = WorldDifficulty.typicalPlayerFleetPower(baselineHq, baselineTier, completedTechs = baselineHq)
            var wins = 0
            for (i in 0 until trials) {
                val seed = 90_000L + i * 7_919L
                val profile = WorldDifficulty.anomalyGuardProfile(type, system, baseline, seed, cfg.worldDifficulty)
                val zone = Planet(
                    id = "probe_${system.id}_$i",
                    systemId = system.id,
                    ownerId = "pirate_guard",
                    name = "Probe",
                    biome = Biome.BARREN,
                    stationedFleet = profile.guardFleet
                )
                val res = engine.resolve(
                    BattleSetup(
                        planet = zone,
                        attacker = BattleForce(
                            playerId = base.player.id,
                            faction = Faction.VESPERA,
                            ships = attackerFleet,
                            troops = emptyMap()
                        ),
                        defenderPlayerId = "pirate_guard",
                        defenderFaction = Faction.PIRATES,
                        seed = seed,
                        defenderDefenseMultiplier = profile.defenseMultiplier,
                        operationKind = BattleOperationKind.ANOMALY_BATTLE,
                        balanceConfig = cfg
                    )
                )
                if (res.report.winnerId == base.player.id) wins++
            }
            return wins.toDouble() / trials * 100.0
        }

        // Кольцо 1: ранний игрок с MK1 флагманом + 3 истребителя + 2 перехватчика (полный ангар 8 слотов).
        val earlyMk1 = mapOf(
            ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 3,
            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2
        )
        val r1 = winRate(sol, AnomalyType.DERELICT_CRUISER, 2, ShipTier.MK1, earlyMk1)

        // Кольцо 2: неполный/неподготовленный MK1 (4 слота) vs полный контр-пик MK2 (12 слотов).
        val naiveRing2 = mapOf(
            ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2
        )
        val preparedRing2 = mapOf(
            ShipType(ShipClass.CARRIER, ShipTier.MK2) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK2) to 2,
            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK2) to 2
        )
        val r2Naive = winRate(altair, AnomalyType.DERELICT_CRUISER, 3, ShipTier.MK1, naiveRing2)
        val r2Counter = winRate(altair, AnomalyType.DERELICT_CRUISER, 3, ShipTier.MK1, preparedRing2)

        // Кольцо 3 / Пульсар: голый MK1 (обязан проигрывать) vs подготовленный MK2 vs элитный MK3.
        val bareMk1 = mapOf(
            ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2
        )
        val preparedMk2 = mapOf(
            ShipType(ShipClass.CARRIER, ShipTier.MK2) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK2) to 2,
            ShipType(ShipClass.BOMBER, ShipTier.MK2) to 1
        )
        val preparedMk3 = mapOf(
            ShipType(ShipClass.CARRIER, ShipTier.MK3) to 1,
            ShipType(ShipClass.FIGHTER, ShipTier.MK3) to 2,
            ShipType(ShipClass.BOMBER, ShipTier.MK3) to 1
        )
        val r3Bare = winRate(vela, AnomalyType.PIRATE_AMBUSH, 2, ShipTier.MK1, bareMk1)
        val r3Mk2 = winRate(vela, AnomalyType.PIRATE_AMBUSH, 4, ShipTier.MK2, preparedMk2)
        val r3Mk3 = winRate(vela, AnomalyType.PIRATE_AMBUSH, 6, ShipTier.MK3, preparedMk3)

        return RingProbeResult(r1, r2Naive, r2Counter, r3Bare, r3Mk2, r3Mk3)
    }

    /** Контрольная проба доли часовой добычи GAS на межзвёздные прыжки на тирах MK1 / MK2 / MK3. */
    private fun runFuelTierProbes(cfg: BalanceConfig): List<FuelTierProbe> {
        val base = GameStateSeed.newGame(START_TS).copy(balanceConfig = cfg)
        val sol = base.system("system_sol")!!
        val altair = base.system("system_altair")!! // Ring 2 (~34 units)
        val vela = base.system("system_vela_x1")!! // Ring 3 (~42+ units)
        val d2 = Economy.distanceUnits(sol, 0, altair, 0)
        val d3 = Economy.distanceUnits(sol, 0, vela, 0)

        // Типичные часовые выработки GAS империи на этапах MK1 / MK2 / MK3:
        // MK1: 2 колонии × газовый экстрактор ур.2 (~3800 GAS/ч)
        // MK2: 3–4 колонии × газовый экстрактор ур.4 (~12500 GAS/ч)
        // MK3: 5 колоний × газовый экстрактор ур.5–6 (~24000 GAS/ч)
        val specs = listOf(
            Triple(
                ShipTier.MK1,
                3_800.0,
                mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1, ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 3, ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2)
            ),
            Triple(
                ShipTier.MK2,
                12_500.0,
                mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK2) to 1, ShipType(ShipClass.FIGHTER, ShipTier.MK2) to 2, ShipType(ShipClass.INTERCEPTOR, ShipTier.MK2) to 2)
            ),
            Triple(
                ShipTier.MK3,
                24_000.0,
                mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK3) to 1, ShipType(ShipClass.FIGHTER, ShipTier.MK3) to 2, ShipType(ShipClass.BOMBER, ShipTier.MK3) to 1)
            )
        )
        return specs.map { (tier, hourlyGas, fleet) ->
            FuelTierProbe(
                tier = tier,
                hourlyGasIncome = hourlyGas,
                ring2HopGas = Economy.interSystemFuelCost(fleet, d2, dualBeaconActive = false, balanceConfig = cfg),
                ring2HopBeaconGas = Economy.interSystemFuelCost(fleet, d2, dualBeaconActive = true, balanceConfig = cfg),
                ring3HopGas = Economy.interSystemFuelCost(fleet, d3, dualBeaconActive = false, balanceConfig = cfg),
                ring3HopBeaconGas = Economy.interSystemFuelCost(fleet, d3, dualBeaconActive = true, balanceConfig = cfg),
            )
        }
    }

    private fun fmtHour(h: Double?): String {
        if (h == null) return "—"
        val d = (h / 24.0).toInt() + 1
        val remH = (h % 24.0).roundToInt()
        return "D${d}h${remH}"
    }

    private fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)

    private fun printFullReport(
        reports: List<ProfileSimulationReport>,
        ringProbe: RingProbeResult,
        fuelProbes: List<FuelTierProbe>,
        elapsedMs: Long,
    ) {
        val sb = StringBuilder()
        sb.appendLine("==========================================================================================")
        sb.appendLine(" [V71c] 14-DAY 3-PROFILE BALANCE SIMULATION REPORT (elapsed=${elapsedMs} ms)")
        sb.appendLine("==========================================================================================")

        for (r in reports) {
            sb.appendLine()
            sb.appendLine("--- PROFILE: ${r.archetype.label} ---")
            sb.appendLine(
                "Milestones: HQ2=${fmtHour(r.hqReachedHour[2])} HQ3=${fmtHour(r.hqReachedHour[3])} " +
                    "HQ4=${fmtHour(r.hqReachedHour[4])} HQ5=${fmtHour(r.hqReachedHour[5])} HQ6=${fmtHour(r.hqReachedHour[6])} | " +
                    "Col2=${fmtHour(r.colonyReachedHour[2])} Col3=${fmtHour(r.colonyReachedHour[3])} Col4=${fmtHour(r.colonyReachedHour[4])} | " +
                    "Lab2=${fmtHour(r.techLabReachedHour[2])} Lab3=${fmtHour(r.techLabReachedHour[3])} | " +
                    "MK2=${fmtHour(r.flagshipTierReachedHour[ShipTier.MK2])} MK3=${fmtHour(r.flagshipTierReachedHour[ShipTier.MK3])} | " +
                    "CARGO built=${r.totalCargoBuilt} | CmdLvl=${r.finalCommanderLevel} | Techs=${r.finalTechCount} | Beacons=${r.beaconsBuilt}"
            )
            sb.appendLine(
                "Income Share: Mines=${f1(r.mineSharePct)}% (${r.mineIncomeTotal.toLong()}) | " +
                    "Anomalies/Citadels=${f1(r.anomalySharePct)}% (${r.anomalyIncomeTotal.toLong()}) | " +
                    "Contracts/Prologue/Milestones=${f1(r.contractSharePct)}% (${r.contractBonusIncomeTotal.toLong()}) | " +
                    "Active=${f1(r.activeSharePct)}% | Storage>=98% after D3=${f1(r.overflowAfterDay3Pct)}%"
            )
            sb.appendLine(
                "Bottlenecks: MTL=${r.bottleneckMtl} GAS=${r.bottleneckGas} CRY=${r.bottleneckCry} | " +
                    "Fuel GAS=${r.totalFuelGasSpent.toLong()} (${r.interSystemLaunches} hops, beaconDisc=${r.beaconDiscountedLaunches}) | " +
                    "AvgHop/HourlyGAS: MK1=${f1(r.fuelShareByTierPct[ShipTier.MK1] ?: 0.0)}% " +
                    "MK2=${f1(r.fuelShareByTierPct[ShipTier.MK2] ?: 0.0)}% " +
                    "MK3=${f1(r.fuelShareByTierPct[ShipTier.MK3] ?: 0.0)}%"
            )
            val sInt = r.salvageByCategory.getValue(SalvageCategory.INTERCEPTOR)
            val sCargo = r.salvageByCategory.getValue(SalvageCategory.CARGO)
            val sCar = r.salvageByCategory.getValue(SalvageCategory.CARRIER)
            sb.appendLine(
                "SalvageHold: INT(n=${sInt.flights}, fill=${f1(sInt.avgFillPct)}%, full=${f1(sInt.overflowPct)}%) | " +
                    "CARGO(n=${sCargo.flights}, fill=${f1(sCargo.avgFillPct)}%, full=${f1(sCargo.overflowPct)}%) | " +
                    "CARRIER(n=${sCar.flights}, fill=${f1(sCar.avgFillPct)}%, full=${f1(sCar.overflowPct)}%)"
            )
            sb.appendLine(
                "Combat Econ: battles=${r.combatBattles} wins=${r.combatWins} " +
                    "grossLoot=${r.combatGrossLoot.toLong()} cost=${r.combatTotalCost.toLong()} " +
                    "(ships=${r.combatLostShipCost.toLong()}, repair=${r.combatRepairCost.toLong()}, gas=${r.combatFuelCost.toLong()}) " +
                    "net=${r.combatNetProfit.toLong()} ROI=${f1(r.combatRoiPct)}% margin=${f1(r.combatNetMarginPct)}% | " +
                    "Rings(W/A): R1=${r.ringWins[DifficultyRing.RING_1]}/${r.ringAttempts[DifficultyRing.RING_1]} " +
                    "R2=${r.ringWins[DifficultyRing.RING_2]}/${r.ringAttempts[DifficultyRing.RING_2]} " +
                    "R3=${r.ringWins[DifficultyRing.RING_3]}/${r.ringAttempts[DifficultyRing.RING_3]}"
            )
            sb.appendLine(
                "AI & Survival: AI_D7=${r.aiBasesDay7} (tot=${r.aiBasesDay7.values.sum()}) | " +
                    "AI_D14=${r.aiBasesDay14} (tot=${r.aiBasesDay14.values.sum()}) | " +
                    "pirateRaids=${r.pirateRaids} aiRaids=${r.aiRaids} captures=${r.captureAttempts} " +
                    "colLost=${r.coloniesLost} avoidEvac=${r.avoidCombatEvacuations} SOL_safe=${r.solAlwaysOwned} finalCol=${r.finalColonies}"
            )
            sb.appendLine("Day | HQ | Col | Lab | Tier | Cmd | CARGO | Mines% | Active% | Ovf>D3% | FuelGAS | CbtROI% | AIBases | AIRaid/Cap/Lost")
            for (c in r.checkpoints) {
                val tot = (c.mineIncome + c.anomalyIncome + c.contractBonusIncome).coerceAtLeast(1.0)
                val mPct = c.mineIncome / tot * 100.0
                val aPct = (c.anomalyIncome + c.contractBonusIncome) / tot * 100.0
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "D%-2d | %-2d | %-3d | %-3d | %-4s | %-3d | %-5d | %5.1f%% | %6.1f%% | %6.1f%% | %7.0f | %6.1f%% | %-7d | %d/%d/%d",
                        c.day, c.maxHq, c.colonies, c.maxTechLab, c.highestFlagshipTier.name,
                        c.commanderLevel, c.cargoBuilt, mPct, aPct, c.overflowSamplesPctAfterDay3,
                        c.fuelGasTotal, c.combatRoiPct, c.aiTotalBases, c.aiRaids, c.captureAttempts, c.coloniesLost
                    )
                )
            }
        }

        sb.appendLine()
        sb.appendLine("--- 3-RING DIFFICULTY PROBE (CombatEngine x WorldDifficulty) ---")
        sb.appendLine(
            "Ring1(early MK1)=${f1(ringProbe.ring1WinRate)}% | " +
                "Ring2(naive MK1)=${f1(ringProbe.ring2NaiveWinRate)}% vs Ring2(prepared MK2)=${f1(ringProbe.ring2CounterWinRate)}% | " +
                "Ring3/Pulsar(bare MK1)=${f1(ringProbe.ring3BareMk1WinRate)}% | " +
                "Ring3(prepared MK2)=${f1(ringProbe.ring3PreparedMk2WinRate)}% | Ring3(prepared MK3)=${f1(ringProbe.ring3PreparedMk3WinRate)}%"
        )
        sb.appendLine("--- INTER-SYSTEM FUEL GAS PROBE (% of hourly GAS income per 1-way hop) ---")
        for (p in fuelProbes) {
            sb.appendLine(
                "${p.tier}: hourlyGAS=${p.hourlyGasIncome.toLong()} | " +
                    "R1->R2=${p.ring2HopGas.toLong()} (${f1(p.ring2SharePct)}%, beacon=${p.ring2HopBeaconGas.toLong()}/${f1(p.ring2BeaconSharePct)}%) | " +
                    "R1->R3=${p.ring3HopGas.toLong()} (${f1(p.ring3SharePct)}%, beacon=${p.ring3HopBeaconGas.toLong()}/${f1(p.ring3BeaconSharePct)}%)"
            )
        }
        sb.appendLine("==========================================================================================")
        println(sb.toString())
    }

    @Test
    fun `14-day 3-profile deterministic simulation validates V71 economy, logistics, salvage, fuel, rings and AI`() = runTest {
        val cfg = BalanceConfig.default()
        // Жёсткие инварианты core перед прогоном
        assertEquals(2, GameState.CURRENT_SAVE_SCHEMA_VERSION)
        for (tier in ShipTier.entries) {
            val carrierSalvage = FleetLoadout.salvageCapacity(mapOf(ShipType(ShipClass.CARRIER, tier) to 1), config = cfg)
            val cargoHold = FleetLoadout.cargoCapacity(mapOf(ShipType(ShipClass.CARGO, tier) to 1), config = cfg)
            assertTrue(carrierSalvage < cargoHold, "salvageCapacity(CARRIER,$tier) < cargoCapacity(CARGO,$tier)")
            assertEquals(0.0, FleetLoadout.cargoCapacity(mapOf(ShipType(ShipClass.CARRIER, tier) to 1), config = cfg), 1e-9)
        }

        val t0 = System.nanoTime()
        val casual = ProfileSimulator(PlayerArchetype.CASUAL, cfg).run()
        val standard = ProfileSimulator(PlayerArchetype.STANDARD, cfg).run()
        val hardcore = ProfileSimulator(PlayerArchetype.HARDCORE, cfg).run()
        val ringProbe = runDifficultyRingProbe(cfg)
        val fuelProbes = runFuelTierProbes(cfg)
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L

        printFullReport(listOf(casual, standard, hardcore), ringProbe, fuelProbes, elapsedMs)

        // 1. Скорость работы стенда (все 3 профиля x 14 дней <= 10 с)
        assertTrue(elapsedMs <= 10_000L, "Симуляция 3 профилей x 14 дней должна быть быстрой (<= 10 с): ${elapsedMs} мс")

        // 2. Темп вех по профилям
        assertTrue(casual.finalMaxHq >= 4, "CASUAL должен достичь >= HQ 4: ${casual.finalMaxHq}")
        assertTrue(standard.finalMaxHq >= 5, "STANDARD должен достичь >= HQ 5: ${standard.finalMaxHq}")
        assertTrue(standard.finalColonies >= 3, "STANDARD должен развить >= 3 колоний: ${standard.finalColonies}")
        assertTrue(standard.flagshipTierReachedHour[ShipTier.MK2] != null, "STANDARD обязан выйти в флагман MK2")
        assertTrue(standard.techLabReachedHour[3] != null, "STANDARD обязан построить Лабораторию 3")
        assertTrue(standard.totalCargoBuilt >= 2, "STANDARD обязан построить >= 2 CARGO: ${standard.totalCargoBuilt}")
        assertTrue(hardcore.finalMaxHq >= 6, "HARDCORE должен достичь >= HQ 6: ${hardcore.finalMaxHq}")
        assertTrue(hardcore.flagshipTierReachedHour[ShipTier.MK3] != null, "HARDCORE обязан выйти в MK3")
        assertTrue(hardcore.beaconsBuilt >= 1, "HARDCORE обязан построить >= 1 варп-маяк: ${hardcore.beaconsBuilt}")
        assertTrue(hardcore.totalCargoBuilt >= standard.totalCargoBuilt, "HARDCORE строит не меньше CARGO, чем STANDARD")

        // 3. Здоровая структура доходов и отсутствие хронического 100% переполнения складов после дня 3
        assertTrue(
            standard.mineSharePct in 45.0..72.0 && standard.activeSharePct in 28.0..55.0,
            "Доли дохода STANDARD вне здорового коридора: mines=${standard.mineSharePct}%, active=${standard.activeSharePct}%"
        )
        assertTrue(
            hardcore.mineSharePct in 40.0..68.0 && hardcore.activeSharePct in 32.0..60.0,
            "Доли дохода HARDCORE вне здорового коридора: mines=${hardcore.mineSharePct}%, active=${hardcore.activeSharePct}%"
        )
        assertTrue(
            standard.overflowAfterDay3Pct < 75.0,
            "Склады STANDARD не должны быть хронически переполнены на 100% после дня 3: ${standard.overflowAfterDay3Pct}%"
        )
        assertTrue(
            hardcore.overflowAfterDay3Pct < 75.0,
            "Склады HARDCORE не должны быть хронически переполнены на 100% после дня 3: ${hardcore.overflowAfterDay3Pct}%"
        )

        // 4. Топливо GAS ощутимо, но не парализует межзвёздные вылеты на MK1/MK2/MK3
        for (probe in fuelProbes) {
            assertTrue(
                probe.ring2SharePct in 3.5..25.0,
                "Расход GAS на прыжок R1->R2 для ${probe.tier} вне здорового коридора 3.5..25%: ${probe.ring2SharePct}%"
            )
            assertTrue(
                probe.ring2BeaconSharePct < probe.ring2SharePct,
                "Два варп-маяка обязаны снижать расход GAS для ${probe.tier}"
            )
        }
        assertTrue(standard.totalFuelGasSpent > 0.0 && hardcore.totalFuelGasSpent > standard.totalFuelGasSpent)

        // 5. Экономика боёв и трофейного отсека salvageHold
        val casualInt = casual.salvageByCategory.getValue(SalvageCategory.INTERCEPTOR)
        val stdCargo = standard.salvageByCategory.getValue(SalvageCategory.CARGO)
        assertTrue(casualInt.flights > 0 && casualInt.overflowPct >= 50.0, "Одиночный перехватчик должен упираться в отсек")
        assertTrue(stdCargo.flights > 0, "STANDARD обязан использовать CARGO для богатых мирных аномалий")
        assertTrue(
            casual.combatRoiPct in 15.0..180.0,
            "Боевая экономика CASUAL должна быть прибыльной без халявы: ROI=${casual.combatRoiPct}%"
        )
        assertTrue(
            hardcore.combatBattles >= 10 && hardcore.combatRoiPct > 0.0,
            "Подготовленный HARDCORE не должен уходить в минус по боям: battles=${hardcore.combatBattles}, ROI=${hardcore.combatRoiPct}%"
        )

        // 6. 3 кольца сложности и давление ИИ (SOL неприкосновенна, CASUAL выживает)
        assertTrue(ringProbe.ring1WinRate >= 80.0, "Кольцо 1 должно быть проходимо на раннем MK1: ${ringProbe.ring1WinRate}%")
        assertTrue(
            ringProbe.ring2CounterWinRate > ringProbe.ring2NaiveWinRate,
            "Кольцо 2 должно награждать подготовку и контр-пик: naive=${ringProbe.ring2NaiveWinRate}%, prep=${ringProbe.ring2CounterWinRate}%"
        )
        assertTrue(ringProbe.ring3BareMk1WinRate <= 25.0, "Кольцо 3 / пульсар недоступны на голом MK1: ${ringProbe.ring3BareMk1WinRate}%")
        assertTrue(ringProbe.ring3PreparedMk3WinRate > ringProbe.ring3BareMk1WinRate, "Подготовленный MK3 должен открывать Кольцо 3")

        assertTrue(casual.solAlwaysOwned, "SOL неприкосновенна для CASUAL")
        assertTrue(standard.solAlwaysOwned, "SOL неприкосновенна для STANDARD")
        assertTrue(hardcore.solAlwaysOwned, "SOL неприкосновенна для HARDCORE")
        assertTrue(casual.finalColonies >= 2, "CASUAL обязан выжить с >= 2 колониями: ${casual.finalColonies}")
        assertTrue(casual.coloniesLost == 0, "Мирный CASUAL не должен терять колонии в офлайне: ${casual.coloniesLost}")
        assertTrue(hardcore.aiRaids >= 1, "Агрессивный HARDCORE обязан получать реальное сопротивление ИИ: aiRaids=${hardcore.aiRaids}")
        assertTrue(hardcore.finalColonies >= 2, "Предохранители ИИ не дают добить HARDCORE ниже 2 колоний: ${hardcore.finalColonies}")
        assertTrue(hardcore.aiBasesDay14.values.sum() > 0 && hardcore.aiBasesDay7.values.sum() > 0)
    }

    @Test
    fun `14-day simulation is 100 percent deterministic across repeated runs`() = runTest {
        val cfg = BalanceConfig.default()
        val runA = ProfileSimulator(PlayerArchetype.STANDARD, cfg).run()
        val runB = ProfileSimulator(PlayerArchetype.STANDARD, cfg).run()
        assertEquals(runA.finalMaxHq, runB.finalMaxHq)
        assertEquals(runA.finalColonies, runB.finalColonies)
        assertEquals(runA.mineIncomeTotal, runB.mineIncomeTotal, 1e-6)
        assertEquals(runA.anomalyIncomeTotal, runB.anomalyIncomeTotal, 1e-6)
        assertEquals(runA.totalFuelGasSpent, runB.totalFuelGasSpent, 1e-6)
        assertEquals(runA.combatGrossLoot, runB.combatGrossLoot, 1e-6)
        assertEquals(runA.aiBasesDay14, runB.aiBasesDay14)
    }
}
