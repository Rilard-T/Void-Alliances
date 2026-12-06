package com.voidalliances.core.offline

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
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
}
