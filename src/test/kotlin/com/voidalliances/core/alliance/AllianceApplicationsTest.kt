package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceApplication
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import com.voidalliances.core.server.LocalGameServer
import com.voidalliances.core.transport.LocalServerTransport
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AllianceApplicationsTest {

    private val now = 1_700_000_000_000L
    private val rules = BalanceConfig.AllianceAiRules(maxMembers = 4, applicationExpireMs = 90 * 60_000L)
    private val playerId = "player_local"

    private fun player() = PlayerProfile(id = playerId, nickname = "Commander", faction = Faction.VESPERA)

    private fun leader() = AllianceMember(
        playerId = playerId,
        nickname = "Commander",
        faction = Faction.VESPERA,
        role = AllianceRole.LEADER
    )

    private fun aiMember(id: String) = AllianceMember(
        playerId = id,
        nickname = id,
        faction = Faction.AEGIS,
        role = AllianceRole.MEMBER,
        ai = true
    )

    private fun application(
        id: String = "ai_app_test_1",
        candidateId: String = "ai_krios",
        appliedAt: Long = now - 60_000L
    ) = AllianceApplication(
        id = id,
        playerId = candidateId,
        nickname = "Krios Dain",
        faction = Faction.XYLAR,
        appliedAt = appliedAt,
        ai = true
    )

    private fun playerAlliance(
        members: List<AllianceMember> = listOf(leader()),
        leaderId: String = playerId,
        applications: List<AllianceApplication> = listOf(application())
    ) = Alliance(
        id = "alliance_player",
        name = "Player Compact",
        tag = "PLR",
        leaderId = leaderId,
        members = members,
        createdAt = now - 3_600_000L,
        pendingApplications = applications
    )

    private fun state(alliance: Alliance) = GameState(
        player = player(),
        alliances = listOf(alliance),
        worldSeed = 42L,
        serverTimestamp = now
    )

    private fun refusal(result: AllianceApplicationResult): AllianceApplicationRefusal =
        assertIs<AllianceApplicationResult.Refused>(result).reason

    @Test
    fun `leader accepts AI application - member added, application removed, event logged`() {
        val result = AllianceApplications.accept(state(playerAlliance()), playerId, "ai_app_test_1", now, rules)

        val next = assertIs<AllianceApplicationResult.Done>(result).state
        val alliance = next.alliances.single()
        val joined = alliance.member("ai_krios")
        assertTrue(joined != null)
        assertTrue(joined.ai)
        assertEquals(Faction.XYLAR, joined.faction)
        assertEquals(AllianceRole.MEMBER, joined.role)
        assertEquals(now, joined.joinedAt)
        assertTrue(alliance.pendingApplications.isEmpty())
        val event = next.empireEvents.single { it.kind == EmpireEventKind.ALLIANCE_MEMBER_JOINED }
        assertTrue(event.title.contains("Krios Dain"))
        assertEquals(now, event.timestamp)
    }

    @Test
    fun `leader rejects application - removed without joining`() {
        val other = application(id = "ai_app_test_2", candidateId = "ai_iris")
        val initial = playerAlliance(applications = listOf(application(), other))

        val next = AllianceApplications.reject(state(initial), playerId, "ai_app_test_1").stateOrThrow()

        val alliance = next.alliances.single()
        assertEquals(initial.members, alliance.members)
        assertEquals(listOf(other), alliance.pendingApplications)
        assertFalse(alliance.contains("ai_krios"))
        assertTrue(next.empireEvents.none { it.kind == EmpireEventKind.ALLIANCE_MEMBER_JOINED })
    }

    @Test
    fun `accept is refused when alliance is full`() {
        val full = playerAlliance(members = listOf(leader()) + (1..3).map { aiMember("ai_m$it") })
        assertEquals(rules.maxMembers, full.members.size)

        val result = AllianceApplications.accept(state(full), playerId, "ai_app_test_1", now, rules)

        assertEquals(AllianceApplicationRefusal.ALLIANCE_FULL, refusal(result))
    }

    @Test
    fun `accept is refused for missing or expired application`() {
        val missing = AllianceApplications.accept(state(playerAlliance()), playerId, "ai_app_nope", now, rules)
        assertEquals(AllianceApplicationRefusal.NOT_FOUND, refusal(missing))

        val stale = playerAlliance(applications = listOf(application(appliedAt = now - rules.applicationExpireMs)))
        val expired = AllianceApplications.accept(state(stale), playerId, "ai_app_test_1", now, rules)
        assertEquals(AllianceApplicationRefusal.EXPIRED, refusal(expired))

        val rejectMissing = AllianceApplications.reject(state(playerAlliance()), playerId, "ai_app_nope")
        assertEquals(AllianceApplicationRefusal.NOT_FOUND, refusal(rejectMissing))
    }

    @Test
    fun `non-leader cannot accept or reject applications`() {
        val asMember = playerAlliance(
            members = listOf(aiMember("ai_nyx").copy(role = AllianceRole.LEADER), leader().copy(role = AllianceRole.MEMBER)),
            leaderId = "ai_nyx"
        )
        val accept = AllianceApplications.accept(state(asMember), playerId, "ai_app_test_1", now, rules)
        val reject = AllianceApplications.reject(state(asMember), playerId, "ai_app_test_1")
        assertEquals(AllianceApplicationRefusal.NOT_LEADER, refusal(accept))
        assertEquals(AllianceApplicationRefusal.NOT_LEADER, refusal(reject))

        val outsider = AllianceApplications.accept(state(playerAlliance()), "stranger", "ai_app_test_1", now, rules)
        assertEquals(AllianceApplicationRefusal.NO_ALLIANCE, refusal(outsider))
    }

    @Test
    fun `server wires accept and reject through transport with readable refusals`() = runTest {
        val seed = GameStateSeed.newGame(now)
        val app1 = application(id = "manual_app_1", candidateId = "ai_krios")
        val app2 = application(id = "manual_app_2", candidateId = "ai_iris")
        val mine = Alliance(
            id = "alliance_mine",
            name = "Mine",
            tag = "MINE",
            leaderId = seed.player.id,
            members = listOf(
                AllianceMember(seed.player.id, seed.player.nickname, seed.player.faction, AllianceRole.LEADER, now)
            ),
            createdAt = now,
            pendingApplications = listOf(app1, app2)
        )
        val underlying = LocalAuthoritativeServer(
            clock = { now },
            seed = seed.copy(alliances = seed.alliances + mine)
        )
        val transport = LocalServerTransport(LocalGameServer(underlying, playerId = seed.player.id))

        val accepted = transport.acceptAllianceApplication("manual_app_1")
        val afterAccept = accepted.alliances.single { it.id == "alliance_mine" }
        assertTrue(afterAccept.contains("ai_krios"))
        assertTrue(afterAccept.pendingApplications.none { it.id == "manual_app_1" })

        val rejected = transport.rejectAllianceApplication("manual_app_2")
        val afterReject = rejected.alliances.single { it.id == "alliance_mine" }
        assertFalse(afterReject.contains("ai_iris"))
        assertTrue(afterReject.pendingApplications.none { it.id == "manual_app_2" })

        val error = assertFailsWith<GameException> { transport.acceptAllianceApplication("manual_app_2") }
        assertEquals(GameErrorCode.NOT_FOUND, error.code)
    }

    @Test
    fun `rejected AI application is not regenerated on subsequent AllianceAi ticks`() = runTest {
        val t0 = 1_700_000_000_000L
        val tickRules = BalanceConfig.AllianceAiRules(
            applicationIntervalMs = 60_000L,
            applicationChance = 1.0,
            applicationExpireMs = 600_000L
        )
        val seed = GameStateSeed.newGame(t0)
        val mine = Alliance(
            id = "alliance_mine_ai",
            name = "Mine",
            tag = "MINE",
            leaderId = seed.player.id,
            members = listOf(
                AllianceMember(seed.player.id, seed.player.nickname, seed.player.faction, AllianceRole.LEADER, t0)
            ),
            createdAt = t0
        )
        val initial = seed.copy(alliances = listOf(mine), serverTimestamp = t0 + 60_000L)
        val generated = AllianceAi.tick(initial, t0 + 60_000L, tickRules)
        val app = generated.alliances.single().pendingApplications.singleOrNull()
        assertTrue(app != null)

        val rejected = AllianceApplications.reject(generated, seed.player.id, app.id).stateOrThrow()
        assertTrue(rejected.alliances.single().pendingApplications.isEmpty())
        assertTrue(app.id in rejected.alliances.single().resolvedApplicationIds)

        val afterNextTick = AllianceAi.tick(rejected, t0 + 65_000L, tickRules)
        assertTrue(afterNextTick.alliances.single().pendingApplications.none { it.id == app.id })
    }
}
