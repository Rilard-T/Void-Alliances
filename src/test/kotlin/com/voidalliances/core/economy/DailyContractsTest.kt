package com.voidalliances.core.economy

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.contracts.NpcBroker
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.DailyContractBoard
import com.voidalliances.core.model.DailyTask
import com.voidalliances.core.model.DailyTaskKind
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.net.RaidAnomalyRequest
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.server.LocalGameServer
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Ежедневные контракты (Daily Contracts): детерминизм генерации, смена UTC-суток,
 * фильтрация по стадии империи, хуки прогресса в обработчиках сервера,
 * выдача наград за задачи и бонуса серии, совместимость старых JSON-сейвов.
 */
class DailyContractsTest {

    private var now: Long = 1_700_000_000_000L

    private fun server(state: GameState = GameStateSeed.newGame(now)) =
        LocalAuthoritativeServer(clock = { now }, seed = state)

    @Test
    fun `generation is deterministic across servers with same seed and day`() = runTest {
        val seedA = GameStateSeed.newGame(now).copy(worldSeed = 123_456L)
        val seedB = GameStateSeed.newGame(now).copy(worldSeed = 123_456L)

        val stateA = LocalAuthoritativeServer(clock = { now }, seed = seedA).getPlayerState()
        val stateB = LocalAuthoritativeServer(clock = { now }, seed = seedB).getPlayerState()

        val boardA = stateA.dailyContractBoard
        val boardB = stateB.dailyContractBoard

        assertEquals(boardA, boardB)
        assertEquals(4, boardA.tasks.size)
        assertEquals(4, boardA.tasks.map { it.kind }.toSet().size, "все 4 задачи должны иметь уникальный DailyTaskKind")
        assertEquals(3, boardA.seriesThreshold)
        assertEquals(3, boardA.seriesBonusVoidCores)
        assertTrue(boardA.seriesBonusResources.metal > 0.0)
        assertTrue(boardA.seriesBonusResources.gas > 0.0)
        assertTrue(boardA.seriesBonusResources.crystals > 0.0)

        val totalTaskVc = boardA.tasks.sumOf { it.rewardVoidCores }
        assertEquals(2, totalTaskVc, "2 из 4 задач дают по 1 VC")
        assertEquals(5, totalTaskVc + boardA.seriesBonusVoidCores, "итоговый суточный потолок 5 VC")

        boardA.tasks.forEach { task ->
            assertTrue(task.id.isNotBlank())
            assertTrue(task.target >= 1)
            assertEquals(0, task.progress)
            assertFalse(task.claimed)
            assertTrue(task.rewardResources.metal > 0.0)
            assertTrue(task.rewardResources.gas > 0.0)
            assertTrue(task.rewardResources.crystals > 0.0)
            assertTrue(task.title.any { it in 'А'..'я' || it == 'Ё' || it == 'ё' }, "заголовок должен быть на русском")
            assertTrue(task.description.any { it in 'А'..'я' || it == 'Ё' || it == 'ё' }, "описание должно быть на русском")
            assertFalse(task.title.contains(task.kind.name), "заголовок не должен содержать сырой enum-код")
            assertFalse(task.description.contains(task.kind.name), "описание не должно содержать сырой enum-код")
        }
    }

    @Test
    fun `day rotation generates fresh board with reset progress and series claim`() = runTest {
        val dayMs = BalanceConfig.DailyContractRules().dayDurationMs
        // Ставим время за минуту до смены UTC-суток, чтобы проверить живой тик через полночь
        val dayStart = (now / dayMs) * dayMs
        now = dayStart + dayMs - 60_000L

        val base = GameStateSeed.newGame(now)
        val initialBoard = DailyContracts.ensureCurrentDay(base, now)
        val completedTasks = initialBoard.tasks.map { it.copy(progress = it.target, claimed = true) }
        val completedSeed = base.copy(
            dailyContractBoard = initialBoard.copy(
                tasks = completedTasks,
                seriesBonusClaimed = true
            )
        )

        // 1. Прямая проверка ротации на +86_400_000 мс (dayIndex + 1)
        val rotatedDirect = DailyContracts.ensureCurrentDay(completedSeed, now + dayMs)
        assertEquals(initialBoard.dayIndex + 1L, rotatedDirect.dayIndex)
        assertEquals(4, rotatedDirect.tasks.size)
        assertFalse(rotatedDirect.seriesBonusClaimed)
        assertTrue(rotatedDirect.tasks.all { it.progress == 0 && !it.claimed })

        // 2. Живой сервер при переходе через границу UTC-суток
        val game = server(completedSeed)
        val before = game.getPlayerState().dailyContractBoard
        assertEquals(DailyContracts.dayIndexFor(now), before.dayIndex)
        assertTrue(before.seriesBonusClaimed)
        assertTrue(before.tasks.all { it.claimed })

        now += 120_000L
        val after = game.getPlayerState().dailyContractBoard

        assertEquals(before.dayIndex + 1L, after.dayIndex)
        assertEquals(4, after.tasks.size)
        assertFalse(after.seriesBonusClaimed)
        assertTrue(after.tasks.all { it.progress == 0 && !it.claimed })
        assertNotEquals(before.tasks.map { it.id }, after.tasks.map { it.id })
    }

    @Test
    fun `stage filtering excludes START_RESEARCH on HQ 1 save without tech lab`() {
        val base = GameStateSeed.newGame(now)
        val home = base.ownedPlanets().first()
        val hq1Home = home.copy(
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 1),
                BuildingSlot(slotId = 2, type = BuildingType.GAS_EXTRACTOR, level = 1),
                BuildingSlot(slotId = 3, type = BuildingType.CRYSTAL_SYNTHESIZER, level = 1),
                BuildingSlot(slotId = 4)
            )
        )
        val hq1State = base.copy(
            planets = base.planets.map { if (it.id == home.id) hq1Home else it },
            dailyContractBoard = DailyContractBoard()
        )

        val dayMs = BalanceConfig.DailyContractRules().dayDurationMs
        for (dayOffset in 0L until 30L) {
            val board = DailyContracts.ensureCurrentDay(hq1State, now + dayOffset * dayMs)
            val kinds = board.tasks.map { it.kind }.toSet()
            assertEquals(4, board.tasks.size)
            assertFalse(DailyTaskKind.START_RESEARCH in kinds, "без Лаборатории и на HQ 1 задача START_RESEARCH недостижима")
            assertFalse(DailyTaskKind.BUILD_SHIPS in kinds, "без Верфи и на HQ 1 задача BUILD_SHIPS недостижима")
            assertFalse(DailyTaskKind.TRAIN_TROOPS in kinds, "без Казарм и на HQ 1 задача TRAIN_TROOPS недостижима")
        }

        // Как только появляется Лаборатория уровня 1, START_RESEARCH попадает в пул.
        val withLabHome = hq1Home.copy(
            slots = hq1Home.slots.map {
                if (it.slotId == 4) it.copy(type = BuildingType.TECH_LAB, level = 1) else it
            }
        )
        val withLabState = hq1State.copy(
            planets = hq1State.planets.map { if (it.id == home.id) withLabHome else it }
        )
        val eligibleWithLab = DailyContracts.eligibleTaskKinds(withLabState, hqLevel = 1)
        assertTrue(DailyTaskKind.START_RESEARCH in eligibleWithLab)
    }

    @Test
    fun `server action hooks increment progress for building, shipyard, troops, fleet, contract and research`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.ownedPlanets().first()
        val stockedHome = home.copy(
            resources = Resources(metal = 50_000.0, gas = 50_000.0, crystals = 50_000.0, serverTimestamp = now),
            slots = home.slots.map { slot ->
                if (slot.slotId == 7) slot.copy(type = BuildingType.TECH_LAB, level = 1) else slot
            }
        )
        val dayIndex = DailyContracts.dayIndexFor(now)
        val allKindsBoard = DailyContractBoard(
            dayIndex = dayIndex,
            tasks = DailyTaskKind.entries.map { kind ->
                DailyTask(
                    id = "test_${kind.name.lowercase()}",
                    kind = kind,
                    title = kind.name,
                    description = "Тест",
                    target = 3,
                    progress = 0,
                    rewardResources = Resources(metal = 100.0, gas = 50.0, crystals = 25.0),
                    rewardVoidCores = 1
                )
            },
            seriesThreshold = 3,
            seriesBonusResources = Resources(metal = 300.0, gas = 200.0, crystals = 100.0),
            seriesBonusVoidCores = 3
        )
        val seed = base.copy(
            planets = base.planets.map { if (it.id == home.id) stockedHome else it },
            dailyContractBoard = allKindsBoard
        )
        val game = server(seed)

        // 1. UPGRADE_BUILDING
        val afterUpgrade = game.startUpgrade(home.id, slotId = 7, buildingType = BuildingType.TECH_LAB)
        assertEquals(1, afterUpgrade.dailyContractBoard.task("test_upgrade_building")?.progress)

        // 2. BUILD_SHIPS (+2)
        val afterShips = game.buildShips(home.id, ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1), count = 2)
        assertEquals(2, afterShips.dailyContractBoard.task("test_build_ships")?.progress)

        // 3. TRAIN_TROOPS (+2)
        val afterTroops = game.buildTroops(home.id, TroopType.INFANTRY, count = 2)
        assertEquals(2, afterTroops.dailyContractBoard.task("test_train_troops")?.progress)

        // 4. DISPATCH_FLEET (+1)
        val targetPlanet = afterTroops.planets.first { it.id == "planet_sol_horizon" }
        val afterFleet = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = targetPlanet.id,
                missionType = MissionType.SPY,
                ships = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
            )
        )
        assertEquals(1, afterFleet.dailyContractBoard.task("test_dispatch_fleet")?.progress)

        // 5. COMPLETE_FACTION_CONTRACT (+1)
        val offer = afterFleet.contracts.offers.first { it.broker == NpcBroker.AEGIS_UNION }
        game.acceptContract(offer.id, home.id)
        val afterContract = game.deliverContract(offer.id, home.id)
        assertEquals(1, afterContract.dailyContractBoard.task("test_complete_faction_contract")?.progress)

        // 6. START_RESEARCH (+1)
        val afterResearch = game.startResearch("MTL_REFINING", home.id)
        assertEquals(1, afterResearch.dailyContractBoard.task("test_start_research")?.progress)
    }

    @Test
    fun `completing peaceful anomaly operation increments COMPLETE_OPERATION`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.ownedPlanets().first()
        val dayIndex = DailyContracts.dayIndexFor(now)
        val board = DailyContractBoard(
            dayIndex = dayIndex,
            tasks = listOf(
                DailyTask(
                    id = "op_task",
                    kind = DailyTaskKind.COMPLETE_OPERATION,
                    title = "Боевая операция",
                    description = "Завершите операцию у аномалии или бой.",
                    target = 1,
                    progress = 0,
                    rewardResources = Resources(metal = 100.0, gas = 60.0, crystals = 30.0),
                    rewardVoidCores = 1
                )
            ),
            seriesThreshold = 1
        )
        val game = server(base.copy(dailyContractBoard = board))
        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = home.id,
                anomalyId = "anomaly_cache",
                ships = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
            )
        )
        val mission = launched.fleets.first()
        // Перематываем время на прилёт и завершение орбитальной процедуры
        now = mission.arrivalTime + 1_000L
        game.getPlayerState()
        now += BalanceConfig.MissionRulesConfig().anomalyOrbitMs + 5_000L
        val resolved = game.getPlayerState()

        assertEquals(1, resolved.dailyContractBoard.task("op_task")?.progress)
        assertTrue(resolved.dailyContractBoard.task("op_task")?.isCompleted == true)
    }

    @Test
    fun `claimDailyTask credits selected colony and voidCores and blocks invalid claims`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.ownedPlanets().first()
        val dayIndex = DailyContracts.dayIndexFor(now)
        val rewardRes = Resources(metal = 120.0, gas = 80.0, crystals = 40.0)
        val board = DailyContractBoard(
            dayIndex = dayIndex,
            tasks = listOf(
                DailyTask(
                    id = "done_task",
                    kind = DailyTaskKind.UPGRADE_BUILDING,
                    title = "Развитие колонии",
                    description = "Начните постройку или улучшение здания.",
                    target = 1,
                    progress = 1,
                    rewardResources = rewardRes,
                    rewardVoidCores = 1,
                    claimed = false
                ),
                DailyTask(
                    id = "pending_task",
                    kind = DailyTaskKind.DISPATCH_FLEET,
                    title = "Вылет эскадры",
                    description = "Отправьте флот на задание.",
                    target = 2,
                    progress = 1,
                    rewardResources = rewardRes,
                    rewardVoidCores = 0,
                    claimed = false
                )
            ),
            seriesThreshold = 2
        )
        val game = server(base.copy(dailyContractBoard = board))
        val before = game.getPlayerState()
        val homeBefore = before.planet(home.id)!!
        val vcBefore = before.player.voidCores

        // Незавершённая задача -> GameException
        val incompleteErr = assertFailsWith<GameException> {
            game.claimDailyTask("pending_task", home.id)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, incompleteErr.code)

        // Несуществующая задача -> NOT_FOUND
        val notFoundErr = assertFailsWith<GameException> {
            game.claimDailyTask("missing_task", home.id)
        }
        assertEquals(GameErrorCode.NOT_FOUND, notFoundErr.code)

        // Успешная сдача
        val after = game.claimDailyTask("done_task", home.id)
        val homeAfter = after.planet(home.id)!!
        assertEquals(homeBefore.resources.metal + rewardRes.metal, homeAfter.resources.metal, 0.01)
        assertEquals(homeBefore.resources.gas + rewardRes.gas, homeAfter.resources.gas, 0.01)
        assertEquals(homeBefore.resources.crystals + rewardRes.crystals, homeAfter.resources.crystals, 0.01)
        assertEquals(vcBefore + 1L, after.player.voidCores)
        assertTrue(after.dailyContractBoard.task("done_task")?.claimed == true)
        assertTrue(
            after.empireEvents.any {
                it.kind == EmpireEventKind.CONTRACT_COMPLETED && it.title.contains("ЕЖЕДНЕВНЫЙ КОНТРАКТ")
            }
        )

        // Повторная сдача -> GameException
        val duplicateErr = assertFailsWith<GameException> {
            game.claimDailyTask("done_task", home.id)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, duplicateErr.code)
    }

    @Test
    fun `claimDailySeriesBonus requires 3 completed tasks and pays once`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.ownedPlanets().first()
        val dayIndex = DailyContracts.dayIndexFor(now)
        val bonusRes = Resources(metal = 350.0, gas = 240.0, crystals = 125.0)
        fun mkTask(id: String, kind: DailyTaskKind, done: Boolean) = DailyTask(
            id = id,
            kind = kind,
            title = id,
            description = id,
            target = 1,
            progress = if (done) 1 else 0
        )

        // Только 2 из 4 выполнено — бонус заблокирован
        val boardTwoDone = DailyContractBoard(
            dayIndex = dayIndex,
            tasks = listOf(
                mkTask("t1", DailyTaskKind.UPGRADE_BUILDING, true),
                mkTask("t2", DailyTaskKind.DISPATCH_FLEET, true),
                mkTask("t3", DailyTaskKind.COMPLETE_OPERATION, false),
                mkTask("t4", DailyTaskKind.COMPLETE_FACTION_CONTRACT, false)
            ),
            seriesThreshold = 3,
            seriesBonusResources = bonusRes,
            seriesBonusVoidCores = 3
        )
        val gameBlocked = server(base.copy(dailyContractBoard = boardTwoDone))
        assertFalse(gameBlocked.getPlayerState().dailyContractBoard.canClaimSeriesBonus)
        assertFailsWith<GameException> { gameBlocked.claimDailySeriesBonus(home.id) }

        // 3 из 4 выполнено — бонус открывается (анти-гринд буфер)
        val boardThreeDone = boardTwoDone.copy(
            tasks = boardTwoDone.tasks.map { if (it.id == "t3") it.copy(progress = 1) else it }
        )
        val gameReady = server(base.copy(dailyContractBoard = boardThreeDone))
        val before = gameReady.getPlayerState()
        assertTrue(before.dailyContractBoard.canClaimSeriesBonus)
        val homeBefore = before.planet(home.id)!!
        val vcBefore = before.player.voidCores

        // Пустой targetPlanetId использует fallback на первую колонию игрока
        val after = gameReady.claimDailySeriesBonus("")
        val homeAfter = after.planet(home.id)!!
        assertEquals(homeBefore.resources.metal + bonusRes.metal, homeAfter.resources.metal, 0.01)
        assertEquals(homeBefore.resources.gas + bonusRes.gas, homeAfter.resources.gas, 0.01)
        assertEquals(homeBefore.resources.crystals + bonusRes.crystals, homeAfter.resources.crystals, 0.01)
        assertEquals(vcBefore + 3L, after.player.voidCores)
        assertTrue(after.dailyContractBoard.seriesBonusClaimed)
        assertFalse(after.dailyContractBoard.canClaimSeriesBonus)
        assertTrue(
            after.empireEvents.any {
                it.kind == EmpireEventKind.CONTRACT_COMPLETED && it.title == "ДНЕВНОЙ БОНУС СЕРИИ"
            }
        )

        // Повторно забрать нельзя
        assertFailsWith<GameException> { gameReady.claimDailySeriesBonus(home.id) }
    }

    @Test
    fun `legacy GameState JSON without dailyContractBoard deserializes and initializes on server`() = runTest {
        val json = LocalAuthoritativeServer.DEFAULT_JSON
        val raw = json.encodeToString(GameStateSeed.newGame(now))
        val stripped = JsonObject(json.parseToJsonElement(raw).jsonObject.filterKeys { it != "dailyContractBoard" })
        val legacyState = json.decodeFromString(GameState.serializer(), stripped.toString())

        assertEquals(-1L, legacyState.dailyContractBoard.dayIndex)
        assertTrue(legacyState.dailyContractBoard.tasks.isEmpty())

        // Загрузка в сервер и запрос состояния инициализируют доску текущих суток
        val game = server(legacyState)
        val live = game.getPlayerState()
        assertEquals(DailyContracts.dayIndexFor(now), live.dailyContractBoard.dayIndex)
        assertEquals(4, live.dailyContractBoard.tasks.size)
        assertNotNull(live.dailyContractBoard.tasks.firstOrNull())
    }

    @Test
    fun `resource rewards scale with hq progress and high income but stay deterministic and bounded`() {
        val base = GameStateSeed.newGame(now)
        val home = base.ownedPlanets().first()

        fun scaledState(hq: Int, mineLevel: Int, colonies: Int): GameState {
            val slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = hq),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = mineLevel),
                BuildingSlot(slotId = 2, type = BuildingType.GAS_EXTRACTOR, level = mineLevel),
                BuildingSlot(slotId = 3, type = BuildingType.CRYSTAL_SYNTHESIZER, level = mineLevel),
                BuildingSlot(slotId = 4, type = BuildingType.SHIPYARD, level = 1),
                BuildingSlot(slotId = 5, type = BuildingType.BARRACKS, level = 1),
                BuildingSlot(slotId = 6, type = BuildingType.TECH_LAB, level = 1)
            )
            val planets = (0 until colonies).map { index ->
                home.copy(
                    id = "planet_scale_$index",
                    slots = slots,
                    resources = Resources(serverTimestamp = now)
                )
            }
            return base.copy(
                planets = planets,
                fleets = emptyList(),
                dailyContractBoard = DailyContractBoard()
            )
        }

        val startState = scaledState(hq = 1, mineLevel = 1, colonies = 1)
        val midState = scaledState(hq = 4, mineLevel = 6, colonies = 2)
        val highState = scaledState(hq = 6, mineLevel = 10, colonies = 3)

        val startBoard = DailyContracts.ensureCurrentDay(startState, now)
        val midBoard = DailyContracts.ensureCurrentDay(midState, now)
        val highBoard = DailyContracts.ensureCurrentDay(highState, now)

        // Полная детерминированность при одинаковом состоянии и сутках.
        assertEquals(highBoard, DailyContracts.ensureCurrentDay(highState, now))
        assertEquals(midBoard, DailyContracts.ensureCurrentDay(midState, now))

        fun totalMetal(board: DailyContractBoard) = board.tasks.sumOf { it.rewardResources.metal }
        fun totalGas(board: DailyContractBoard) = board.tasks.sumOf { it.rewardResources.gas }
        fun totalCry(board: DailyContractBoard) = board.tasks.sumOf { it.rewardResources.crystals }

        assertTrue(
            totalMetal(midBoard) > totalMetal(startBoard) * 2,
            "HQ 4 с доходом должен давать заметно больше металла, чем старт: ${totalMetal(midBoard)} vs ${totalMetal(startBoard)}"
        )
        assertTrue(
            totalMetal(highBoard) > totalMetal(startBoard) * 3,
            "HQ 6 с высоким доходом должен давать заметно больше металла, чем старт: ${totalMetal(highBoard)} vs ${totalMetal(startBoard)}"
        )
        assertTrue(totalGas(highBoard) > totalGas(startBoard))
        assertTrue(totalCry(highBoard) > totalCry(startBoard))

        // Награды остаются только в MTL/GAS/CRY (задачи) и VC (сдержанный суточный потолок).
        listOf(startBoard, midBoard, highBoard).forEach { board ->
            assertTrue(board.seriesBonusResources.metal > 0.0)
            assertTrue(board.seriesBonusResources.gas > 0.0)
            assertTrue(board.seriesBonusResources.crystals > 0.0)
            assertEquals(3, board.seriesBonusVoidCores)
            assertEquals(2, board.tasks.sumOf { it.rewardVoidCores })
            board.tasks.forEach { task ->
                assertTrue(task.rewardResources.metal > 0.0)
                assertTrue(task.rewardResources.gas > 0.0)
                assertTrue(task.rewardResources.crystals > 0.0)
                assertTrue(task.rewardResources.metal <= 250_000.0)
                assertTrue(task.rewardResources.gas <= 250_000.0)
                assertTrue(task.rewardResources.crystals <= 250_000.0)
                assertTrue(task.rewardVoidCores in 0..1)
            }
        }
    }

    @Test
    fun `LocalServerTransport forwards claimDailyTask and claimDailySeriesBonus`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.ownedPlanets().first()
        val dayIndex = DailyContracts.dayIndexFor(now)
        val board = DailyContractBoard(
            dayIndex = dayIndex,
            tasks = listOf(
                DailyTask(
                    id = "t1",
                    kind = DailyTaskKind.UPGRADE_BUILDING,
                    title = "Развитие колонии",
                    description = "Начните постройку или улучшение здания.",
                    target = 1,
                    progress = 1,
                    rewardResources = Resources(metal = 50.0, gas = 30.0, crystals = 20.0),
                    rewardVoidCores = 1
                )
            ),
            seriesThreshold = 1,
            seriesBonusResources = Resources(metal = 150.0, gas = 100.0, crystals = 50.0),
            seriesBonusVoidCores = 3
        )
        val authServer = server(base.copy(dailyContractBoard = board))
        val transport = LocalServerTransport(LocalGameServer(authServer))
        val vcBefore = transport.getPlayerState().player.voidCores

        val afterTask = transport.claimDailyTask("t1", home.id)
        assertTrue(afterTask.dailyContractBoard.task("t1")?.claimed == true)
        assertEquals(vcBefore + 1L, afterTask.player.voidCores)

        val afterBonus = transport.claimDailySeriesBonus(home.id)
        assertTrue(afterBonus.dailyContractBoard.seriesBonusClaimed)
        assertEquals(vcBefore + 4L, afterBonus.player.voidCores)
    }
}
