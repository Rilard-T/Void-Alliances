package com.voidalliances.core.raid

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Planet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Ступенчатая разведка налётов: сканер 0–1 даёт только факт угрозы, 2–3 — таймер,
 * 4+ — силу и состав эскадры.
 */
class RaidIntelTest {

    private val now = 1_700_000_000_000L

    private val raid = ActiveRaid(
        id = "raid_outpost",
        targetPlanetId = "planet_outpost",
        targetSystemId = "system_vega",
        arrivesAt = now + 20 * 60_000L,
        raidPower = 240,
    )

    private fun planet(id: String, scannerLevel: Int, ownerId: String? = "player_local") = Planet(
        id = id,
        systemId = "system_sol",
        ownerId = ownerId,
        name = id,
        biome = Biome.BARREN,
        slots = if (scannerLevel > 0) {
            listOf(BuildingSlot(slotId = 1, type = BuildingType.SCANNER, level = scannerLevel))
        } else {
            emptyList()
        },
    )

    @Test
    fun `scanner thresholds map to intel tiers`() {
        assertEquals(RaidIntelTier.BASIC, RaidIntel.tierFor(0))
        assertEquals(RaidIntelTier.BASIC, RaidIntel.tierFor(1))
        assertEquals(RaidIntelTier.TIMED, RaidIntel.tierFor(2))
        assertEquals(RaidIntelTier.TIMED, RaidIntel.tierFor(3))
        assertEquals(RaidIntelTier.DETAILED, RaidIntel.tierFor(4))
        assertEquals(RaidIntelTier.DETAILED, RaidIntel.tierFor(9))
        assertEquals(RaidIntelTier.BASIC, RaidIntel.tierFor(-2), "Отрицательный уровень — нет сканера")

        assertFalse(RaidIntelTier.BASIC.hasTimer)
        assertTrue(RaidIntelTier.TIMED.hasTimer)
        assertFalse(RaidIntelTier.TIMED.knowsStrength)
        assertTrue(RaidIntelTier.DETAILED.knowsStrength)
    }

    @Test
    fun `basic intel shows only the threat fact`() {
        val report = RaidIntel.report(raid, scannerLevel = 1, now = now, planetName = "Outpost")
        assertEquals(RaidIntelTier.BASIC, report.tier)
        assertEquals("OUTPOST", report.planetName)
        assertNull(report.etaMs, "Базовый сканер не даёт точный таймер")
        assertNull(report.raidPower, "Базовый сканер не даёт численность")
        assertTrue(report.composition.isEmpty())
        assertEquals("СРОК НЕИЗВЕСТЕН", report.timingLabel)
        assertEquals("СИЛА ?", report.powerLabel)
        assertEquals("УГРОЗА", report.threatLabel)
        assertNull(report.compositionLabel)
        assertNotNull(report.upgradeHint)
        val detail = report.warnDetail()
        assertFalse(detail.contains("240"), "Сила не должна утекать на низком сканере")
        assertFalse(detail.contains("МИН"), "Точное время не должно утекать на низком сканере")
        assertTrue(detail.contains("УГРОЗА"))
    }

    @Test
    fun `medium intel adds the exact countdown only`() {
        val report = RaidIntel.report(raid, scannerLevel = 2, now = now)
        assertEquals(RaidIntelTier.TIMED, report.tier)
        assertEquals(20 * 60_000L, report.etaMs, "Средний сканер даёт точный таймер")
        assertNull(report.raidPower, "Сила остаётся неизвестной")
        assertTrue(report.composition.isEmpty())
        assertTrue(report.threatLabel.contains("20 МИН"))
        assertTrue(report.warnDetail().contains("20 МИН"))
        assertFalse(report.warnDetail().contains("240"))
        assertNotNull(report.upgradeHint)
    }

    @Test
    fun `high intel reveals strength and composition`() {
        val report = RaidIntel.report(raid, scannerLevel = 4, now = now, planetName = "Outpost")
        assertEquals(RaidIntelTier.DETAILED, report.tier)
        assertEquals(20 * 60_000L, report.etaMs)
        assertEquals(240, report.raidPower)
        assertEquals(RaidIntel.compositionOf(240), report.composition)
        val composition = assertNotNull(report.compositionLabel)
        assertTrue(composition.contains("ФРЕГАТ"))
        assertTrue(report.warnDetail().contains("240"))
        assertNull(report.upgradeHint, "Полный профиль не требует улучшений")

        // Повторный запрос того же налёта даёт тот же состав: никакого Random.
        assertEquals(report.composition, RaidIntel.report(raid, 4, now).composition)
    }

    @Test
    fun `composition covers the whole raid power`() {
        assertEquals(
            listOf(RaidCompositionEntry("ФРЕГАТ", 1), RaidCompositionEntry("РЕЙДЕР", 2)),
            RaidIntel.compositionOf(20),
        )
        assertEquals(
            listOf(
                RaidCompositionEntry("ФРЕГАТ", 2),
                RaidCompositionEntry("РЕЙДЕР", 1),
                RaidCompositionEntry("ПЕРЕХВАТЧИК", 1),
            ),
            RaidIntel.compositionOf(29),
        )
        assertEquals(listOf(RaidCompositionEntry("ПЕРЕХВАТЧИК", 2)), RaidIntel.compositionOf(2))
        assertEquals(listOf(RaidCompositionEntry("ПЕРЕХВАТЧИК", 1)), RaidIntel.compositionOf(0))

        // Каждая эскадра состоит хотя бы из одного корабля.
        (1..400).forEach { power ->
            assertTrue(RaidIntel.compositionOf(power).isNotEmpty(), "Налёт $power без кораблей")
        }
    }

    @Test
    fun `empire scanner level uses the best scanner among owned planets`() {
        val planets = listOf(
            planet("planet_a", scannerLevel = 0),
            planet("planet_b", scannerLevel = 3),
            planet("planet_c", scannerLevel = 1),
            planet("planet_enemy", scannerLevel = 7, ownerId = "player_rival"),
        )
        assertEquals(3, RaidIntel.empireScannerLevel(planets, "player_local"))
        assertEquals(0, RaidIntel.empireScannerLevel(planets, "player_unknown"))
        assertEquals(0, RaidIntel.empireScannerLevel(planets, null))
        assertEquals(RaidIntelTier.TIMED, RaidIntel.tierFor(RaidIntel.empireScannerLevel(planets, "player_local")))
    }

    @Test
    fun `eta formatting stays compact`() {
        assertEquals("30 СЕК", RaidIntel.formatEta(30_000L))
        assertEquals("1 СЕК", RaidIntel.formatEta(0L))
        assertEquals("20 МИН", RaidIntel.formatEta(20 * 60_000L))
        assertEquals("2 Ч 5 М", RaidIntel.formatEta(125 * 60_000L))
    }
}
