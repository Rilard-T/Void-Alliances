package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AllianceAiTest {

    private val now = 1_700_000_000_000L

    private fun player() = PlayerProfile(
        id = "player_local",
        nickname = "Commander",
        faction = Faction.VESPERA
    )

    private fun aiAlliance(
        id: String = "alliance_ai_test",
        createdAt: Long = now - 90 * 60_000L,
        members: List<AllianceMember> = listOf(aiMember("ai_nyx", AllianceRole.LEADER))
    ) = Alliance(
        id = id,
        name = "Test Compact",
        tag = "TEST",
        leaderId = members.first().playerId,
        members = members,
        createdAt = createdAt
    )

    private fun aiMember(
        id: String,
        role: AllianceRole = AllianceRole.MEMBER
    ) = AllianceMember(
        playerId = id,
        nickname = id,
        faction = Faction.VESPERA,
        role = role,
        ai = true
    )

    private fun state(
        alliances: List<Alliance>,
        planets: List<Planet> = emptyList(),
        raids: List<ActiveRaid> = emptyList(),
        seed: Long = 42L
    ) = GameState(
        player = player(),
        planets = planets,
        alliances = alliances,
        activeRaids = raids,
        worldSeed = seed,
        serverTimestamp = now
    )

    private fun rules(
        applicationChance: Double = 0.0,
        chatChance: Double = 0.0,
        chatCooldownMs: Long = 0L,
        maxChatLength: Int = 120,
        maxMessages: Int = 120,
        supportTroops: Int = 10,
        maxSupportPerRaid: Int = 2,
        supportCooldownMs: Long = 0L
    ) = BalanceConfig.AllianceAiRules(
        applicationChance = applicationChance,
        chatChance = chatChance,
        chatCooldownMs = chatCooldownMs,
        maxChatLength = maxChatLength,
        maxMessages = maxMessages,
        supportTroops = supportTroops,
        maxSupportPerRaid = maxSupportPerRaid,
        supportCooldownMs = supportCooldownMs
    )

    @Test
    fun deterministicTickDoesNotDuplicateChatOrApplications() {
        val alliances = listOf(aiAlliance())
        val config = rules(applicationChance = 1.0, chatChance = 1.0, maxChatLength = 24)
        val first = AllianceAi.tick(state(alliances), now, config)
        val second = AllianceAi.tick(first, now, config)
        assertEquals(first.alliances, second.alliances)
        assertTrue(first.alliances.first().messages.isNotEmpty())
    }

    @Test
    fun chatHonorsLengthCapAndMessageLimit() {
        val config = rules(chatChance = 1.0, maxChatLength = 24, maxMessages = 3)
        val result = AllianceAi.tick(state(listOf(aiAlliance())), now, config)
        val messages = result.alliances.first().messages
        assertTrue(messages.isNotEmpty())
        assertEquals(messages.size.coerceAtMost(3), messages.size)
        messages.forEach { message ->
            assertTrue(message.text.length <= 24, "сообщение длиннее лимита: ${message.text}")
            assertTrue(message.senderName.isNotBlank())
            assertTrue(message.senderId.startsWith("ai_"))
        }
    }

    @Test
    fun chatCooldownBlocksNewMessages() {
        val alliance = aiAlliance().copy(lastMessageAt = now)
        val config = rules(chatChance = 1.0, chatCooldownMs = 2 * 60_000L)
        val result = AllianceAi.tick(state(listOf(alliance)), now, config)
        assertTrue(result.alliances.first().messages.isEmpty())
        assertEquals(now, result.alliances.first().lastMessageAt)
    }

    @Test
    fun aiLeaderEventuallyAcceptsApplications() {
        val config = rules(applicationChance = 1.0, chatChance = 0.0)
        var alliance = aiAlliance(createdAt = now - 120 * 60_000L)
        var current = state(listOf(alliance))
        // Каждое окно (5 мин) — новая заявка и возможное решение лидера.
        for (step in 1..30) {
            current = AllianceAi.tick(current, now + step * 5 * 60_000L, config)
        }
        alliance = current.alliances.first()
        assertTrue(alliance.members.size > 1, "ИИ-лидер так и не принял ни одной заявки")
        assertTrue(alliance.members.drop(1).all { it.ai })
    }

    @Test
    fun applicationsRespectMemberCap() {
        val members = (0 until 12).map { aiMember("ai_nyx", if (it == 0) AllianceRole.LEADER else AllianceRole.MEMBER) }
        val alliance = aiAlliance(members = members)
        val result = AllianceAi.tick(
            state(listOf(alliance)),
            now,
            rules(applicationChance = 1.0, chatChance = 0.0)
        )
        assertTrue(result.alliances.first().members.size <= 12)
        assertTrue(result.alliances.first().pendingApplications.isEmpty())
    }

    @Test
    fun aiAlliesSupportPlayerDuringRaidOnce() {
        val alliance = aiAlliance(
            members = listOf(
                aiMember("ai_nyx", AllianceRole.LEADER),
                aiMember("ai_sable"),
                aiMember("ai_iris")
            )
        ).copy(
            members = listOf(
                aiMember("ai_nyx", AllianceRole.LEADER),
                aiMember("ai_sable"),
                aiMember("ai_iris"),
                AllianceMember("player_local", "Commander", Faction.VESPERA)
            )
        )
        val planet = Planet(
            id = "planet_test",
            systemId = "system_sol",
            ownerId = "player_local",
            name = "Helios Prime",
            biome = Biome.TERRAN,
            garrison = mapOf(TroopType.INFANTRY to 5)
        )
        val raid = ActiveRaid(
            id = "raid_1",
            targetPlanetId = planet.id,
            targetSystemId = planet.systemId,
            arrivesAt = now + 60_000L,
            raidPower = 40
        )
        val config = rules(chatChance = 0.0, supportTroops = 10, maxSupportPerRaid = 2)
        val initial = state(listOf(alliance), planets = listOf(planet), raids = listOf(raid))

        val supported = AllianceAi.tick(initial, now, config)
        // Поддерживают не больше `maxSupportPerRaid` (2 из 3) союзников, и
        // прибавка считается ровно от них: 10 * 2, а не от всего состава.
        assertEquals(
            5 + 10 * 2,
            supported.planet(planet.id)?.garrison?.get(TroopType.INFANTRY)
        )
        assertTrue(supported.empireEvents.any { it.kind == EmpireEventKind.ALLIANCE_SUPPORT })

        // Повторный тик не должен поддержать тот же налёт ещё раз.
        val repeated = AllianceAi.tick(supported, now + 60_000L, config)
        assertEquals(
            supported.planet(planet.id)?.garrison?.get(TroopType.INFANTRY),
            repeated.planet(planet.id)?.garrison?.get(TroopType.INFANTRY)
        )
    }

    @Test
    fun supportIsNotGivenToOtherPlayersPlanets() {
        val alliance = aiAlliance().copy(
            members = listOf(aiMember("ai_nyx", AllianceRole.LEADER), aiMember("ai_sable"))
        )
        val foreign = Planet(
            id = "planet_rival",
            systemId = "system_sol",
            ownerId = "player_rival",
            name = "Vesta Outpost",
            biome = Biome.VOLCANIC,
            garrison = mapOf(TroopType.INFANTRY to 5)
        )
        val raid = ActiveRaid(
            id = "raid_2",
            targetPlanetId = foreign.id,
            targetSystemId = foreign.systemId,
            arrivesAt = now + 60_000L,
            raidPower = 40
        )
        val result = AllianceAi.tick(
            state(listOf(alliance), planets = listOf(foreign), raids = listOf(raid)),
            now,
            rules(chatChance = 0.0)
        )
        assertEquals(5, result.planet(foreign.id)?.garrison?.get(TroopType.INFANTRY))
        assertFalse(result.empireEvents.any { it.kind == EmpireEventKind.ALLIANCE_SUPPORT })
    }

    @Test
    fun recentWindowsCapsCatchUp() {
        val windows = AllianceAi.recentWindows(0L, 100 * 60_000L, 60_000L, 4)
        assertEquals(4, windows.size)
        assertEquals(97, windows.first())
        assertEquals(100, windows.last())
        assertTrue(AllianceAi.recentWindows(0L, 0L, 60_000L, 4).isEmpty())
    }

    @Test
    fun createAllianceBootstrapsAiAlliesChatApplicationAndDiplomacyAck() = runTest {
        val server = LocalAuthoritativeServer(clock = { now }, seed = GameStateSeed.newGame(now))
        val created = server.createAlliance("Starlight Vanguard", "STAR")
        val alliance = created.playerAlliance()!!
        assertEquals(3, alliance.members.size)
        assertEquals(2, alliance.aiMembers.size)
        assertEquals(2, alliance.messages.size)
        assertEquals(1, alliance.pendingApplications.size)

        val afterAllianceDiplomacy = server.setAllianceDiplomacy("alliance_aegis", DiplomaticStatus.ALLY)
        val updatedA = afterAllianceDiplomacy.playerAlliance()!!
        assertEquals(DiplomaticStatus.ALLY, updatedA.diplomacy["alliance_aegis"])
        assertTrue(updatedA.messages.size > alliance.messages.size)
        assertTrue(updatedA.messages.last().text.contains("[AEGS] Aegis Accord"))

        val afterRivalDiplomacy = server.setAllianceDiplomacy("player_rival", DiplomaticStatus.ENEMY)
        val updatedB = afterRivalDiplomacy.playerAlliance()!!
        assertEquals(DiplomaticStatus.ENEMY, updatedB.diplomacy["player_rival"])
        assertTrue(updatedB.messages.last().text.contains("Warden Kael"))
    }
}
