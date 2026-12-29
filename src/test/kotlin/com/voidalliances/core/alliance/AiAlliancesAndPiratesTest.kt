package com.voidalliances.core.alliance

import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AiAlliancesAndPiratesTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `4 to 6 named bots form 2 to 3 mixed multi-species alliances`() {
        val state = GameStateSeed.newGame(now)
        val aiAlliances = state.alliances.filter { it.aiMembers.isNotEmpty() }
        assertTrue(aiAlliances.size in 2..3, "ИИ-альянсов должно быть 2–3: ${aiAlliances.size}")
        val bots = aiAlliances.flatMap { it.aiMembers }.map { it.playerId }.distinct()
        assertTrue(bots.size in 4..6, "Ботов-командующих должно быть 4–6: $bots")
        aiAlliances.forEach { alliance ->
            val factions = alliance.aiMembers.map { it.faction }.toSet()
            println("AI_ALLIANCE ${alliance.id} ${alliance.tag} ${alliance.aiMembers.map { "${it.nickname}:${it.faction}" }}")
            assertTrue(factions.size >= 2, "Альянс ${alliance.id} должен быть межрасовым: $factions")
            assertFalse(factions.contains(Faction.PIRATES))
            assertTrue(alliance.aiMembers.all { it.ai })
            assertTrue(alliance.aiMembers.all { it.nickname.isNotBlank() })
        }
        bots.forEach { botId ->
            val profile = state.otherPlayers.firstOrNull { it.id == botId }
            assertTrue(profile != null && profile.isAi, "У бота $botId должен быть ИИ-профиль")
        }
        // Боты контролируют кластеры систем.
        val aiSystemIds = state.planets
            .filter { it.ownerId in bots }
            .map { it.systemId }
            .toSet()
        assertTrue(aiSystemIds.size >= aiAlliances.size, "Боты должны держать кластеры систем: $aiSystemIds")
    }

    @Test
    fun `pirates are strictly outside alliances and cannot join`() = runTest {
        val state = GameStateSeed.newGame(now)
        state.alliances.forEach { alliance ->
            assertTrue(
                alliance.members.none { it.faction == Faction.PIRATES || it.playerId == SpaceAnomaly.PIRATE_OWNER_ID },
                "Пират не может состоять в альянсе ${alliance.id}"
            )
            assertTrue(
                alliance.pendingApplications.none { it.faction == Faction.PIRATES },
                "Пират не может подавать заявку в альянс ${alliance.id}"
            )
        }
        // Модельный инвариант: конструктор Alliance отвергает пирата.
        assertFailsWith<IllegalArgumentException> {
            Alliance(
                id = "alliance_bad",
                name = "Bad",
                tag = "BAD",
                leaderId = SpaceAnomaly.PIRATE_OWNER_ID,
                members = listOf(
                    AllianceMember(
                        playerId = SpaceAnomaly.PIRATE_OWNER_ID,
                        nickname = "Pirate",
                        faction = Faction.PIRATES,
                        role = AllianceRole.LEADER,
                        ai = true
                    )
                )
            )
        }
        val piratePlayer = state.copy(player = state.player.copy(faction = Faction.PIRATES))
        val server = LocalAuthoritativeServer(clock = { now }, seed = piratePlayer)
        val error = assertFailsWith<com.voidalliances.core.model.GameException> {
            server.joinAlliance("alliance_aegis")
        }
        assertTrue(error.message.orEmpty().contains("Пираты"), "Причина: ${error.message}")
        // Пиратский фронтир существует и принадлежит пиратам.
        val piratePlanets = state.planets.filter {
            it.ownerId == SpaceAnomaly.PIRATE_OWNER_ID && it.systemId in
                com.voidalliances.core.server.GalaxyGenerator.PIRATE_FRONTIER_SYSTEM_IDS
        }
        assertTrue(piratePlanets.isNotEmpty(), "На фронтире должны быть пиратские заставы")
    }

    @Test
    fun `ai tick respects RookieShield and inviolability of player home system`() {
        val base = GameStateSeed.newGame(now)
        val bots = base.alliances.flatMap { it.aiMembers }.map { it.playerId }.toSet()
        val aiOwnedBefore = base.planets.count { it.ownerId in bots }
        val solOwnersBefore = base.planets.filter { it.systemId == "system_sol" }.map { it.id to it.ownerId }
        val candidateNeutral = base.planets.any { it.ownerId == null && it.isColonizable }

        // RookieShield активен (HQ2 <= 3, профиль создан сейчас): экспансии нет.
        val shieldTick = AiEmpireExpansion.tick(
            base,
            now + AiEmpireExpansion.TICK_INTERVAL_MS,
            base.balanceConfig,
            AiEmpireExpansion.TICK_INTERVAL_MS
        )
        assertEquals(aiOwnedBefore, shieldTick.planets.count { it.ownerId in bots }, "При RookieShield боты не расширяются")
        assertEquals(solOwnersBefore, shieldTick.planets.filter { it.systemId == "system_sol" }.map { it.id to it.ownerId })

        // Убираем щит (вручную/порог HQ) — детерминированная экспансия идёт.
        val unshielded = base.copy(player = base.player.copy(rookieShieldDisabledManually = true))
        val expanded = AiEmpireExpansion.tick(
            unshielded,
            now + AiEmpireExpansion.TICK_INTERVAL_MS,
            unshielded.balanceConfig,
            AiEmpireExpansion.TICK_INTERVAL_MS
        )
        val aiOwnedAfter = expanded.planets.count { it.ownerId in bots }
        println("AI_EXPANSION before=$aiOwnedBefore after=$aiOwnedAfter candidate=$candidateNeutral")
        assertTrue(aiOwnedAfter > aiOwnedBefore, "После снятия щита бот должен занять свободную планету")
        assertTrue(expanded.planets.none { it.ownerId in bots && it.biome == Biome.GAS_GIANT })
        assertEquals(solOwnersBefore, expanded.planets.filter { it.systemId == "system_sol" }.map { it.id to it.ownerId })
        assertTrue(
            expanded.planets.filter { it.systemId == "system_sol" }.none { it.ownerId in bots },
            "Домашняя система игрока неприкосновенна для ИИ"
        )

        // Повторный тик детерминирован.
        val again = AiEmpireExpansion.tick(
            unshielded,
            now + AiEmpireExpansion.TICK_INTERVAL_MS,
            unshielded.balanceConfig,
            AiEmpireExpansion.TICK_INTERVAL_MS
        )
        assertEquals(expanded.planets, again.planets)
    }
}
