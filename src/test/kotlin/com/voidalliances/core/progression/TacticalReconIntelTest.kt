package com.voidalliances.core.progression

import com.voidalliances.core.combat.CombatOddsRules
import com.voidalliances.core.combat.CombatOddsVerdict
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.PlanetIntelReport
import com.voidalliances.core.model.ScoutFreshness
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.resolvePlanetIntelView
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [V66a-2] Тактическая разведка с меткой свежести (GOFA-модель). */
class TacticalReconIntelTest {

    private var now: Long = 1_700_000_000_000L
    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val hour = 3_600_000L

    @Test
    fun `own and allied planets show full telemetry always`() {
        val base = GameStateSeed.newGame(now)
        val home = base.planets.first { it.ownerId == base.player.id }
        val ownView = assertNotNull(resolvePlanetIntelView(base, home.id, now))
        assertTrue(ownView.friendly)
        assertTrue(ownView.fullTelemetryVisible)
        assertTrue(ownView.exactDefenseVisible)
        assertEquals(home.stationedFleet, ownView.visibleFleet)
        assertEquals(home.garrison, ownView.visibleGarrison)
        assertTrue(!ownView.needsScout)

        val allyPlanet = base.planets.first { it.ownerId == null && it.id != home.id }
        val allyId = "player_ally_1"
        val allied = base.copy(
            alliances = listOf(
                Alliance(
                    id = "alliance_test",
                    name = "Test",
                    tag = "TST",
                    leaderId = base.player.id,
                    members = listOf(
                        AllianceMember(base.player.id, "Commander", base.player.faction, AllianceRole.LEADER, now),
                        AllianceMember(allyId, "Ally", Faction.AEGIS, AllianceRole.MEMBER, now)
                    )
                )
            ),
            planets = base.planets.map {
                if (it.id == allyPlanet.id) it.copy(
                    ownerId = allyId,
                    stationedFleet = mapOf(interceptor to 3),
                    garrison = mapOf(com.voidalliances.core.model.TroopType.INFANTRY to 7)
                ) else it
            }
        )
        val allyView = assertNotNull(resolvePlanetIntelView(allied, allyPlanet.id, now))
        assertTrue(allyView.friendly)
        assertTrue(allyView.fullTelemetryVisible)
        assertEquals(mapOf(interceptor to 3), allyView.visibleFleet)
        assertEquals(7, allyView.visibleGarrison!![com.voidalliances.core.model.TroopType.INFANTRY])
        assertTrue(!allyView.needsScout)
    }

    @Test
    fun `enemy planet hides fleet garrison and turrets until scouted`() {
        val base = GameStateSeed.newGame(now)
        val enemy = base.planets.first { it.ownerId != null && it.ownerId != base.player.id }
        val view = assertNotNull(resolvePlanetIntelView(base, enemy.id, now))
        assertEquals(ScoutFreshness.NONE, view.freshness)
        assertTrue(!view.friendly)
        assertTrue(!view.fullTelemetryVisible)
        assertTrue(!view.exactDefenseVisible)
        assertNull(view.visibleFleet)
        assertNull(view.visibleGarrison)
        assertNull(view.visibleTurretLevel)
        assertTrue(view.needsScout)
        assertEquals("Нужна разведка", view.badgeText)
        // Базовые орбитальные данные открыты всегда.
        assertEquals(enemy.hqLevel, view.hqLevel)

        val odds = CombatOddsRules.estimateSpaceBattle(
            attackerShips = mapOf(interceptor to 2),
            defenderShips = mapOf(interceptor to 1),
            attackerFaction = base.player.faction,
            defenderFaction = Faction.PIRATES
        )
        val unscouted = CombatOddsRules.applyScoutIntel(odds, ScoutFreshness.NONE)
        assertTrue(unscouted.requiresRecon)
        assertTrue(unscouted.advice.contains("разведк", ignoreCase = true))
        assertEquals(odds.verdict, unscouted.verdict)
    }

    @Test
    fun `spy mission saves intel report and awards commander xp`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planets.first { it.ownerId == base.player.id }
        val enemy = base.planets.first {
            it.ownerId != null && it.ownerId != base.player.id && it.ownerId != SpaceAnomaly.PIRATE_OWNER_ID
        }
        val game = LocalAuthoritativeServer(clock = { now }, seed = base)
        val started = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = home.id,
                targetPlanetId = enemy.id,
                missionType = MissionType.SPY,
                ships = mapOf(interceptor to 1)
            )
        )
        val mission = started.fleets.last()
        assertEquals(MissionType.SPY, mission.missionType)
        val xpBefore = started.player.commanderXp

        now = mission.arrivalTime + 1L
        val arrived = game.getPlayerState().mission(mission.missionId)
        assertNotNull(arrived)
        now = arrived!!.orbitEndsAt + 1L
        val finished = game.getPlayerState()

        val report = assertNotNull(finished.planetIntel[enemy.id])
        assertEquals(enemy.id, report.planetId)
        assertEquals(now, report.scoutedAtMs)
        assertEquals(enemy.stationedFleet, report.stationedFleet)
        assertEquals(enemy.garrison, report.garrison)
        assertEquals(enemy.ownerId, report.ownerId)
        assertTrue(finished.player.commanderXp >= xpBefore + CommanderProgression.xpFor(CommanderXpSource.RECON))

        val view = assertNotNull(resolvePlanetIntelView(finished, enemy.id, now))
        assertEquals(ScoutFreshness.FRESH, view.freshness)
        assertEquals(report.stationedFleet, view.visibleFleet)
        assertEquals(report.garrison, view.visibleGarrison)
        assertTrue(view.badgeText.contains("Разведка:"))
        assertTrue(!view.needsScout)
    }

    @Test
    fun `freshness transitions fresh to aging to stale by time`() {
        assertEquals(ScoutFreshness.FRESH, ScoutFreshness.ofAgeMs(0L))
        assertEquals(ScoutFreshness.FRESH, ScoutFreshness.ofAgeMs(12 * hour - 1L))
        assertEquals(ScoutFreshness.AGING, ScoutFreshness.ofAgeMs(12 * hour))
        assertEquals(ScoutFreshness.AGING, ScoutFreshness.ofAgeMs(24 * hour))
        assertEquals(ScoutFreshness.STALE, ScoutFreshness.ofAgeMs(24 * hour + 1L))

        val base = GameStateSeed.newGame(now)
        val enemy = base.planets.first { it.ownerId != null && it.ownerId != base.player.id }
        val report = PlanetIntelReport(
            planetId = enemy.id,
            systemId = enemy.systemId,
            scoutedAtMs = now,
            ownerId = enemy.ownerId,
            hqLevel = enemy.hqLevel,
            turretLevel = 2,
            garrison = mapOf(com.voidalliances.core.model.TroopType.INFANTRY to 5),
            stationedFleet = mapOf(interceptor to 1)
        )
        val state = base.copy(planetIntel = base.planetIntel + (enemy.id to report))

        val fresh = assertNotNull(resolvePlanetIntelView(state, enemy.id, now + hour))
        assertEquals(ScoutFreshness.FRESH, fresh.freshness)
        assertTrue(fresh.exactDefenseVisible)

        val aging = assertNotNull(resolvePlanetIntelView(state, enemy.id, now + 13 * hour))
        assertEquals(ScoutFreshness.AGING, aging.freshness)
        assertEquals(13, aging.ageHours)
        assertTrue(!aging.needsScout)

        val stale = assertNotNull(resolvePlanetIntelView(state, enemy.id, now + 25 * hour))
        assertEquals(ScoutFreshness.STALE, stale.freshness)
        assertTrue(stale.telemetryStale)
        assertTrue(stale.needsScout)
        assertTrue(stale.badgeText.contains("устарела"))
        val staleOdds = CombatOddsRules.applyScoutIntel(
            CombatOddsRules.estimateSpaceBattle(
                attackerShips = mapOf(interceptor to 2),
                defenderShips = mapOf(interceptor to 1),
                attackerFaction = base.player.faction,
                defenderFaction = Faction.PIRATES
            ),
            ScoutFreshness.STALE
        )
        assertTrue(staleOdds.advice.contains("устарел", ignoreCase = true))
    }
}
