package com.voidalliances.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WarpJumpWindowTest {

    private val departure = 1_000_000L
    private val arrival = departure + 100_000L // 100 с перелёта

    private fun mission(
        departureMs: Long = departure,
        arrivalMs: Long = arrival,
    ) = FleetMission(
        missionId = "m_warp",
        ownerId = "p1",
        originPlanetId = "planet_helios",
        targetPlanetId = "planet_kepler",
        missionType = MissionType.ATTACK,
        departureTime = departureMs,
        arrivalTime = arrivalMs,
    )

    @Test
    fun `warning window is 5 to 10 seconds before the warp jump`() {
        // Отправление: внутрисистемный участок — первые 25 с, прыжок на 25-й секунде.
        val jumpAt = WarpJumpWindow.jumpTimeMs(mission(), departing = true)
        assertEquals(departure + 25_000L, jumpAt)

        assertEquals(8_000L, WarpJumpWindow.warningRemainingMs(mission(), now = departure + 17_000L, departing = true))
        assertNull(WarpJumpWindow.warningRemainingMs(mission(), now = departure + 16_000L, departing = true))
        assertEquals(5_000L, WarpJumpWindow.warningRemainingMs(mission(), now = departure + 20_000L, departing = true))

        // Окно открывается за 8 с и держится до прыжка: за 11 с — ещё тихо,
        // за 4 с — предупреждение продолжается, в момент прыжка снимается.
        assertNull(WarpJumpWindow.warningRemainingMs(mission(), now = departure + 14_000L, departing = true))
        assertEquals(4_000L, WarpJumpWindow.warningRemainingMs(mission(), now = departure + 21_000L, departing = true))
        assertNull(WarpJumpWindow.warningRemainingMs(mission(), now = departure + 25_000L, departing = true))
        assertTrue(WarpJumpWindow.isWarningActive(mission(), now = departure + 18_000L, departing = true))
        assertFalse(WarpJumpWindow.isWarningActive(mission(), now = departure + 30_000L, departing = true))
    }

    @Test
    fun `warp entry warning fires before the exit marker on the system boundary`() {
        // Возврат домой: выход из варпа — на 75 % пути, за 8 с до появления у границы.
        assertEquals(departure + 75_000L, WarpJumpWindow.jumpTimeMs(mission(), departing = false))
        assertEquals(
            7_000L,
            WarpJumpWindow.warningRemainingMs(mission(), now = departure + 68_000L, departing = false),
        )
        assertNull(WarpJumpWindow.warningRemainingMs(mission(), now = departure + 60_000L, departing = false))
    }

    @Test
    fun `warning lead stays inside the requested 5 to 10 second band`() {
        assertTrue(WarpJumpWindow.LEAD_MS in WarpJumpWindow.MIN_LEAD_MS..WarpJumpWindow.MAX_LEAD_MS)
        assertTrue(WarpJumpWindow.LEAD_MS >= 5_000L && WarpJumpWindow.LEAD_MS <= 10_000L)
    }

    @Test
    fun `leg fraction is the single shared constant for logic renderer and map`() {
        // Логика, StarSystemRenderer и MapLayers используют только эту константу,
        // поэтому маркер границы системы и маршрут флота не расходятся.
        assertEquals(0.25f, WarpJumpWindow.LEG_FRACTION)
        assertTrue(WarpJumpWindow.LEG_FRACTION > 0f && WarpJumpWindow.LEG_FRACTION < 0.5f)

        val mission = mission()
        val duration = mission.arrivalTime - mission.departureTime
        val legMs = (duration.toDouble() * WarpJumpWindow.LEG_FRACTION).toLong()
        assertEquals(departure + legMs, WarpJumpWindow.jumpTimeMs(mission, departing = true))
        assertEquals(departure + duration - legMs, WarpJumpWindow.jumpTimeMs(mission, departing = false))
    }

    @Test
    fun `warp indication counts down on exit and entry with distinct labels`() {
        val exit = WarpJumpWindow.indication(
            mission = mission(),
            now = departure + 20_000L,
            departing = true,
            hostile = false,
        )
        assertTrue(exit != null)
        assertEquals(5_000L, exit!!.remainingMs)
        assertFalse(exit.entering)
        assertEquals(WarpJumpWindow.Tone.ROUTINE, exit.tone)
        assertEquals("ВАРП 5с", WarpJumpWindow.countdownLabel(exit.remainingMs, exit.entering))

        val entry = WarpJumpWindow.indication(
            mission = mission(),
            now = departure + 70_000L,
            departing = false,
            hostile = false,
        )
        assertTrue(entry != null)
        assertEquals(5_000L, entry!!.remainingMs)
        assertTrue(entry.entering)
        assertEquals("ВАРП ВХОД 5с", WarpJumpWindow.countdownLabel(entry.remainingMs, entry.entering))

        // Обратный отсчёт округляется вверх, чтобы 0с не показывалось раньше прыжка.
        assertEquals("ВАРП 8с", WarpJumpWindow.countdownLabel(7_001L, entering = false))
        assertEquals("ВАРП ВХОД 8с", WarpJumpWindow.countdownLabel(7_001L, entering = true))

        // Далёкий от границы флот индикации не получает ни на входе, ни на выходе.
        assertNull(WarpJumpWindow.indication(mission(), departure + 10_000L, departing = false, hostile = false))
    }

    @Test
    fun `hostile fleets are the only ones raising the alarm tone`() {
        val friendly = WarpJumpWindow.indication(mission(), departure + 20_000L, departing = true, hostile = false)
        val hostile = WarpJumpWindow.indication(mission(), departure + 20_000L, departing = true, hostile = true)
        assertEquals(WarpJumpWindow.Tone.ROUTINE, friendly?.tone)
        assertEquals(WarpJumpWindow.Tone.ALERT, hostile?.tone)
        assertEquals(friendly?.remainingMs, hostile?.remainingMs)
    }

    @Test
    fun `returning missions flip the warp direction of the same travel points`() {
        // Вылет: исходная система — уход, целевая — вход.
        assertTrue(WarpJumpWindow.departing(returning = false, leaving = true))
        assertFalse(WarpJumpWindow.departing(returning = false, leaving = false))
        // Обратный рейс идёт по тем же origin/target, поэтому направления инвертируются.
        assertFalse(WarpJumpWindow.departing(returning = true, leaving = true))
        assertTrue(WarpJumpWindow.departing(returning = true, leaving = false))

        // Возвращение домой: вход из варпа — на 75 % таймера обратного рейса,
        // даже если origin/target миссии остались прежними.
        val home = 2_000_000L
        val returning = mission(departureMs = home, arrivalMs = home + 40_000L)
            .copy(status = MissionStatus.RETURNING)
        val entry = WarpJumpWindow.indication(
            mission = returning,
            now = home + 25_000L,
            departing = WarpJumpWindow.departing(returning = true, leaving = true),
            hostile = false,
        )
        assertEquals(5_000L, entry?.remainingMs)
        assertTrue(entry?.entering == true)
        assertEquals(
            "ВАРП ВХОД 5с",
            WarpJumpWindow.countdownLabel(entry!!.remainingMs, entry.entering),
        )
    }

    @Test
    fun `own allied neutral and pirate owners are classified for warp indication`() {
        val commander = PlayerProfile(id = "p1", nickname = "Commander", faction = Faction.AEGIS)
        val enemy = PlayerProfile(id = "p_enemy", nickname = "Enemy", faction = Faction.VESPERA)
        val pirate = PlayerProfile(id = "p_pirate", nickname = "Pirate", faction = Faction.PIRATES)
        val alliance = Alliance(
            id = "a_test",
            name = "Test Wing",
            leaderId = "p1",
            members = listOf(
                AllianceMember(
                    playerId = "p1",
                    nickname = "Commander",
                    faction = Faction.AEGIS,
                    role = AllianceRole.LEADER,
                ),
                AllianceMember(playerId = "p_ally", nickname = "Ally", faction = Faction.XYLAR),
            ),
            // У союзника нет ни профиля, ни записи в diplomacy: только членство.
            diplomacy = mapOf("p_enemy" to DiplomaticStatus.ENEMY),
        )
        // Союзник — только в списке участников альянса, без профиля в otherPlayers.
        val state = GameState(
            player = commander,
            otherPlayers = listOf(enemy, pirate),
            alliances = listOf(alliance),
        )
        assertNull(state.playerById("p_ally"))

        // Тревога — только враждебный и пиратский флот.
        assertFalse(state.isHostileOwner("p1"))
        assertFalse(state.isHostileOwner("p_ally"))
        assertFalse(state.isHostileOwner("p_unknown"))
        assertTrue(state.isHostileOwner("p_enemy"))
        assertTrue(state.isHostileOwner("p_pirate"))
        // Владелец-заглушка пиратской охраны профиля не имеет, но всё равно враг.
        assertTrue(state.isHostileOwner(SpaceAnomaly.PIRATE_OWNER_ID))

        // Штатная индикация — свой и союзный флот.
        assertTrue(state.isFriendlyOwner("p1"))
        assertTrue(state.isFriendlyOwner("p_ally"))
        assertFalse(state.isFriendlyOwner("p_enemy"))
        assertFalse(state.isFriendlyOwner(null))
        assertFalse(state.isHostileOwner(null))
    }

    @Test
    fun `degenerate timers and invalid leg fraction never produce a warning`() {
        assertNull(WarpJumpWindow.jumpTimeMs(mission(departureMs = 50L, arrivalMs = 50L), departing = true))
        assertNull(WarpJumpWindow.jumpTimeMs(mission(), departing = true, legFraction = 0f))
        assertNull(WarpJumpWindow.jumpTimeMs(mission(), departing = false, legFraction = 1f))
    }
}
