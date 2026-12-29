package com.voidalliances.core.offline

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.EmpireEvent
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineProgressTest {

    private var now: Long = 1_700_000_000_000L

    @Test
    fun `offline catch-up is split into bounded chunks`() {
        val rules = BalanceConfig.OfflineRules()
        val chunks = OfflineProgress.chunks(0L, 8 * 3_600_000L, rules.chunkMs)
        assertEquals((8 * 3_600_000L / rules.chunkMs).toInt(), chunks.size)
        assertTrue(chunks.all { it.durationMs <= rules.chunkMs }, "Чанк не длиннее потолка dt")
        assertEquals(0L, chunks.first().fromMs)
        assertEquals(8 * 3_600_000L, chunks.last().toMs)
        // Часы назад и нулевой интервал не догоняются.
        assertTrue(OfflineProgress.chunks(10L, 5L, rules.chunkMs).isEmpty())
    }

    @Test
    fun `eight hours offline completes work and reports a summary`() = runTest {
        val file = File.createTempFile("offline-catchup", ".json")
        file.delete()
        val storage = file

        val game = LocalAuthoritativeServer(clock = { now }, storageFile = storage)
        val before = game.getPlayerState()
        val metalBefore = before.planet("planet_helios")!!.resources.metal
        // Ставим в очередь дешёвую стройку: она точно успеет за 8 часов.
        val upgraded = game.startUpgrade("planet_helios", slotId = 7, buildingType = com.voidalliances.core.model.BuildingType.METAL_MINE)
        assertTrue(upgraded.planet("planet_helios")!!.slot(7)!!.isUpgrading)

        now += 8 * 3_600_000L
        val resumed = LocalAuthoritativeServer(clock = { now }, storageFile = storage)
        val state = resumed.getPlayerState()

        assertEquals(8 * 3_600_000L, resumed.offlineElapsedMs)
        val summary = assertNotNull(state.lastOfflineSummary, "Долгий офлайн даёт сводку")
        assertEquals(
            (8 * 3_600_000L / BalanceConfig.OfflineRules().chunkMs).toInt(),
            summary.chunks
        )
        assertEquals(8 * 3_600_000L, summary.caughtUpMs)
        assertEquals(1, summary.buildingsCompleted, "Стройка завершилась во время офлайна")
        assertEquals(1, state.planet("planet_helios")!!.slot(7)!!.level)
        assertTrue(state.planet("planet_helios")!!.resources.metal > metalBefore)
        // Структурированная сводка видна в существующем журнале.
        assertTrue(
            state.empireEvents.any { it.kind == com.voidalliances.core.model.EmpireEventKind.OFFLINE_SUMMARY },
            "Журнал показывает строку офлайн-сводки"
        )
        assertNull(GameStateSeed.newGame(now).lastOfflineSummary)

        storage.delete()
    }

    @Test
    fun `offline summary reports gains, work, missions and raids`() {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val grown = home.copy(
            resources = home.resources.copy(
                metal = home.resources.metal + 500.0,
                gas = home.resources.gas - 50.0,
            ),
            slots = home.slots.map { slot ->
                if (slot.slotId == 1) slot.copy(level = slot.level + 1) else slot
            },
        )
        val events = listOf(
            EmpireEvent(id = "test_transport_1", kind = EmpireEventKind.TRANSPORT_COMPLETED, title = "ТРАНСПОРТ: СЕВЕР"),
            EmpireEvent(id = "test_transport_2", kind = EmpireEventKind.TRANSPORT_COMPLETED, title = "ТРАНСПОРТ: ЮГ"),
            EmpireEvent(id = "test_raid_repelled", kind = EmpireEventKind.PIRATE_RAID, title = "НАЛЁТ ОТРАЖЁН: HELIOS"),
            EmpireEvent(id = "test_raid_breached", kind = EmpireEventKind.PIRATE_RAID, title = "НАЛЁТ ПИРАТОВ: HELIOS"),
        )
        val after = base.copy(
            planets = base.planets.map { if (it.id == home.id) grown else it },
            player = base.player.copy(voidCores = base.player.voidCores + 25L),
            empireEvents = base.empireEvents + events,
        )

        val summary = OfflineProgress.summarize(
            before = base,
            after = after,
            elapsedMs = 30 * 3_600_000L,
            chunks = 180,
            caughtUpMs = 24 * 3_600_000L,
        )

        assertEquals(home.resources.metal + 500.0 - home.resources.metal, summary.metalGained, 1e-9)
        assertEquals(50.0, summary.gasLost, 1e-9)
        assertEquals(0.0, summary.gasGained, 1e-9)
        assertEquals(25L, summary.voidCoresGained)
        assertEquals(1, summary.buildingsCompleted)
        assertTrue(summary.buildingHighlights.isNotEmpty(), "Стройка попадает в краткий список")
        assertEquals(2, summary.missionsCompleted)
        assertEquals(listOf("ТРАНСПОРТ ВЫПОЛНЕН ×2"), summary.missionHighlights)
        assertEquals(2, summary.raids)
        assertEquals(1, summary.raidsRepelled)
        assertEquals(1, summary.raidsBreached)
        assertEquals(24 * 3_600_000L, summary.caughtUpMs)
        assertEquals(30 * 3_600_000L, summary.elapsedMs)
        assertTrue(summary.hasChanges)

        // Без новых событий сводка остаётся «пустой» и не рисует ложный прогресс.
        val quiet = OfflineProgress.summarize(base, base.copy(), elapsedMs = 0L, chunks = 0)
        assertTrue(!quiet.hasChanges)
    }

    @Test
    fun `resources above storage cap are preserved and never shown as negative offline delta`() {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val cap = com.voidalliances.core.economy.Economy.storageCapacity(home)
        val overCap = home.copy(resources = home.resources.copy(crystals = cap + 25_000.0))
        // Прямой расчёт: склад выше капа сохраняет значение как есть.
        val rate = com.voidalliances.core.model.Resources(metal = 1.0, gas = 1.0, crystals = 1.0)
        val accrued = overCap.resources.accrued(rate, seconds = 216_000.0, capacityPerResource = cap)
        assertEquals(overCap.resources.crystals, accrued.crystals, 1e-9)
        assertTrue(accrued.crystals >= overCap.resources.crystals)

        // Сводка «Пока вас не было» без налётов не показывает ложный минус
        // даже если после миграции/среза значение стало ниже.
        val after = base.copy(
            planets = base.planets.map { planet ->
                if (planet.id == home.id) {
                    overCap.copy(resources = overCap.resources.copy(crystals = cap))
                } else {
                    planet
                }
            }
        )
        val beforeState = base.copy(
            planets = base.planets.map { if (it.id == home.id) overCap else it }
        )
        val summary = OfflineProgress.summarize(
            before = beforeState,
            after = after,
            elapsedMs = 216_000_000L,
            chunks = 360,
            caughtUpMs = 216_000_000L
        )
        assertEquals(0.0, summary.crystalsLost, 1e-9, "Без налётов ложного минуса быть не должно")
        assertEquals(0.0, summary.crystalsGained, 1e-9)
        assertTrue(summary.crystalsLost >= 0.0 && summary.crystalsGained >= 0.0)
        // При реальном налёте потери всё так же видны.
        val raided = after.copy(
            empireEvents = after.empireEvents + EmpireEvent(
                id = "raid_1",
                kind = EmpireEventKind.PIRATE_RAID,
                title = "НАЛЁТ ПИРАТОВ: HELIOS"
            )
        )
        val raidSummary = OfflineProgress.summarize(
            before = beforeState,
            after = raided,
            elapsedMs = 216_000_000L,
            chunks = 360,
            caughtUpMs = 216_000_000L
        )
        assertEquals(25_000.0, raidSummary.crystalsLost, 1e-9)
    }

    @Test
    fun `55h30 offline catches exactly 24h aligns clock and never dupes vc or timers`() = runTest {
        val file = File.createTempFile("offline-v65g", ".json")
        file.delete()

        val t0 = now
        val base = GameStateSeed.newGame(t0)
        val anomalyId = "anomaly_test_derelict_v65g"
        val anomaly = com.voidalliances.core.model.SpaceAnomaly(
            id = anomalyId,
            systemId = "system_kepler",
            type = com.voidalliances.core.model.AnomalyType.DERELICT_CRUISER,
            expiresAt = t0 + 6 * 3_600_000L,
            guardFleet = emptyMap(),
            rewardResources = com.voidalliances.core.model.Resources(metal = 900.0, gas = 450.0, crystals = 120.0),
            guaranteedVoidCores = 10L
        )
        val mission = com.voidalliances.core.model.FleetMission(
            missionId = "mission_test_derelict_v65g",
            ownerId = base.player.id,
            originPlanetId = "planet_helios",
            missionType = com.voidalliances.core.model.MissionType.ATTACK,
            ships = mapOf(
                com.voidalliances.core.model.ShipType(
                    com.voidalliances.core.model.ShipClass.INTERCEPTOR,
                    com.voidalliances.core.model.ShipTier.MK1
                ) to 1
            ),
            departureTime = t0,
            arrivalTime = t0 + 60_000L,
            targetAnomalyId = anomalyId,
            targetSystemId = "system_kepler",
            targetName = anomaly.type.displayName
        )
        val seeded = base.copy(
            anomalies = base.anomalies + anomaly,
            fleets = base.fleets + mission
        )
        val vcBefore = seeded.player.voidCores

        // Первый запуск создаёт сейв в t0.
        val first = LocalAuthoritativeServer(clock = { now }, storageFile = file, seed = seeded)
        first.getPlayerState()

        // Возврат через 55ч 30м: догоняется ровно 24ч, хвост не остаётся в прошлом.
        now = t0 + 55 * 3_600_000L + 30 * 60_000L
        val resumed = LocalAuthoritativeServer(clock = { now }, storageFile = file)
        val state = resumed.getPlayerState()

        val summary = assertNotNull(state.lastOfflineSummary)
        assertEquals(55 * 3_600_000L + 30 * 60_000L, summary.elapsedMs)
        assertEquals(24 * 3_600_000L, summary.caughtUpMs, "Суточный кап догона ровно 24ч")
        assertEquals((24 * 3_600_000L / BalanceConfig.OfflineRules().chunkMs).toInt(), summary.chunks)
        assertEquals(10L, summary.voidCoresGained, "+10 VC — разовая награда рейда на брошенный крейсер")
        assertEquals(vcBefore + 10L, state.player.voidCores)
        assertEquals(now, state.serverTimestamp, "Часы состояния выровнены по реальному nowMs")
        val home = state.planet("planet_helios")!!
        assertEquals(now, home.resources.serverTimestamp, "Метка склада выровнена по nowMs")

        // Повторный вход через 5 секунд не повторяет 24ч-догон и не дублирует VC.
        now += 5_000L
        val resumedAgain = LocalAuthoritativeServer(clock = { now }, storageFile = file)
        val stateAgain = resumedAgain.getPlayerState()
        assertEquals(now, stateAgain.serverTimestamp)
        assertEquals(vcBefore + 10L, stateAgain.player.voidCores, "VC не дублируется повторным входом")
        val againSummary = stateAgain.lastOfflineSummary
        assertTrue((againSummary?.caughtUpMs ?: 0L) < 60_000L, "Нет повторного 24ч-догона")
        assertEquals(0L, againSummary?.voidCoresGained ?: 0L, "Повторный вход не даёт VC")
        assertTrue(
            stateAgain.empireEvents.none { it.title.contains("ПРОПУЩЕНО 21") || it.title.contains("ПРОПУЩЕНО 24") },
            "В журнале нет повторной суточной сводки"
        )

        // Новая постройка после догона получает таймер от актуального nowMs.
        val started = resumedAgain.startUpgrade(
            "planet_helios",
            slotId = 7,
            buildingType = com.voidalliances.core.model.BuildingType.METAL_MINE
        )
        val slot = started.planet("planet_helios")!!.slot(7)!!
        val expectedDurationSec = com.voidalliances.core.economy.Economy.upgradeDurationSeconds(
            com.voidalliances.core.model.BuildingType.METAL_MINE,
            currentLevel = 0,
            hqLevel = started.planet("planet_helios")!!.hqLevel,
            techLabLevel = started.planet("planet_helios")!!.techLabLevel,
            techTree = started.techTree
        )
        assertEquals(now + expectedDurationSec * 1000L, slot.upgradeCompletesAt)
        assertTrue(slot.upgradeCompletesAt!! > now, "Таймер новой постройки привязан к реальному nowMs")

        file.delete()
    }

    @Test
    fun `old offline summary json keeps safe defaults`() {
        // Сводка из сохранения до этого прохода: новых полей в JSON нет.
        val legacy = """
            {
              "elapsedMs": 5400000,
              "chunks": 3,
              "metalGained": 120.5,
              "gasGained": 0.0,
              "crystalsGained": 4.0,
              "buildingsCompleted": 1,
              "shipsBuilt": 2,
              "troopsBuilt": 0,
              "events": 2,
              "raids": 1,
              "metalLost": 0.0,
              "gasLost": 10.0,
              "crystalsLost": 0.0
            }
        """.trimIndent()

        val summary = Json.decodeFromString<OfflineSummary>(legacy)

        assertEquals(5_400_000L, summary.elapsedMs)
        assertEquals(3, summary.chunks)
        assertEquals(120.5, summary.metalGained, 1e-9)
        assertEquals(1, summary.buildingsCompleted)
        assertEquals(1, summary.raids)
        // Новые поля читаются безопасными дефолтами и не ломают старый сейв.
        assertEquals(0L, summary.caughtUpMs)
        assertEquals(0L, summary.voidCoresGained)
        assertTrue(summary.buildingHighlights.isEmpty())
        assertEquals(0, summary.missionsCompleted)
        assertTrue(summary.missionHighlights.isEmpty())
        assertEquals(0, summary.raidsRepelled)
        assertEquals(0, summary.raidsBreached)
        assertTrue(summary.hasChanges)
    }
}
