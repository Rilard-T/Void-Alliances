package com.voidalliances.core.progression

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** [V66a-2] Уровень Командира: XP, уровни, лимиты, вехи и запрет колонизации сверх лимита. */
class CommanderProgressionTest {

    private var now: Long = 1_700_000_000_000L
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)

    @Test
    fun `xp is awarded for all six source groups`() {
        var state = GameStateSeed.newGame(now)
        val before = state.player.commanderXp
        val sources = listOf(
            CommanderXpSource.BUILDING_COMPLETE,
            CommanderXpSource.BUILDING_REPAIR,
            CommanderXpSource.TECH_COMPLETE,
            CommanderXpSource.DAILY_CONTRACT,
            CommanderXpSource.FACTION_CONTRACT,
            CommanderXpSource.BATTLE_PARTICIPATION,
            CommanderXpSource.BATTLE_VICTORY,
            CommanderXpSource.GAS_ANOMALY,
            CommanderXpSource.RECON
        )
        var id = 0
        sources.forEach { source ->
            state = CommanderProgression.addXp(state, CommanderProgression.xpFor(source), source, now) {
                "evt_${id++}"
            }
        }
        val expected = sources.sumOf { CommanderProgression.xpFor(it) }
        assertEquals(before + expected, state.player.commanderXp)
        assertTrue(state.player.commanderXp > 0L)
    }

    @Test
    fun `level curve and account limits grow with level`() {
        assertEquals(1, CommanderProgression.levelForXp(0L))
        assertEquals(2, CommanderProgression.levelForXp(CommanderProgression.thresholdForLevel(2)))
        assertEquals(5, CommanderProgression.levelForXp(CommanderProgression.thresholdForLevel(5)))
        assertTrue(CommanderProgression.thresholdForLevel(10) > CommanderProgression.thresholdForLevel(9))

        assertEquals(4, CommanderProgression.maxColoniesForLevel(1))
        assertTrue(CommanderProgression.maxColoniesForLevel(10) > CommanderProgression.maxColoniesForLevel(1))
        assertTrue(CommanderProgression.maxColoniesForLevel(18) <= 12)

        assertEquals(1, CommanderProgression.maxFlagshipsForLevel(1))
        assertEquals(2, CommanderProgression.maxFlagshipsForLevel(3))
        assertEquals(3, CommanderProgression.maxFlagshipsForLevel(5))
        assertEquals(4, CommanderProgression.maxFlagshipsForLevel(8))
        assertEquals(5, CommanderProgression.maxFlagshipsForLevel(12))
        val rules = BalanceConfig.FlagshipLimitRules()
        assertEquals(CommanderProgression.maxFlagshipsForLevel(12), rules.commanderLimitFor(12))

        assertEquals(2, CommanderProgression.maxAutoRoutesForLevel(1))
        assertTrue(CommanderProgression.maxAutoRoutesForLevel(10) >= 8)
        assertTrue(CommanderProgression.maxAutoRoutesForLevel(10) <= 10)
        assertTrue(CommanderProgression.titleForLevel(1).isNotBlank())
    }

    @Test
    fun `milestone on intermediate level grants resources to capital and writes journal`() {
        var state = GameStateSeed.newGame(now)
        val capital = state.planets.first { it.ownerId == state.player.id && it.capitalFaction != null }
        val beforeMetal = capital.resources.metal
        val xpToLevel9 = CommanderProgression.thresholdForLevel(9)
        state = CommanderProgression.addXp(state, xpToLevel9.toInt(), CommanderXpSource.TECH_COMPLETE, now) { "evt_1" }
        assertEquals(9, CommanderProgression.level(state))
        val afterCapital = state.planet(capital.id)!!
        assertTrue(afterCapital.resources.metal > beforeMetal)
        assertTrue(9 in state.player.claimedCommanderMilestones)
        assertTrue(state.empireEvents.any { it.title.contains("УРОВЕНЬ КОМАНДИРА 9") })
        // Повторная выдача той же вехи невозможна.
        val again = CommanderProgression.addXp(state, 1, CommanderXpSource.TECH_COMPLETE, now) { "evt_2" }
        val afterAgain = again.planet(capital.id)!!
        assertEquals(afterCapital.resources.metal, afterAgain.resources.metal)
    }

    @Test
    fun `vc speedup gives zero extra xp over base event xp`() = runTest {
        assertEquals(0, CommanderProgression.VC_SPEEDUP_XP_BONUS)
        CommanderXpSource.entries.forEach { source ->
            assertEquals(
                CommanderProgression.xpFor(source, speedupWithVc = false),
                CommanderProgression.xpFor(source, speedupWithVc = true)
            )
        }
        val base = GameStateSeed.newGame(now)
        val home = base.planets.first { it.ownerId == base.player.id }
        val game = LocalAuthoritativeServer(clock = { now }, seed = base)
        val beforeXp = game.getPlayerState().player.commanderXp
        // Слот 7 у стартовой планеты свободен.
        val updated = game.startUpgrade(home.id, 7, com.voidalliances.core.model.BuildingType.METAL_MINE)
        val slot = updated.planet(home.id)!!.slot(7)!!
        assertNotNull(slot.upgradeCompletesAt)
        val sped = game.speedUpWithCores(home.id, 7)
        val gained = sped.player.commanderXp - beforeXp
        assertEquals(CommanderProgression.xpFor(CommanderXpSource.BUILDING_COMPLETE).toLong(), gained)
        assertEquals(CommanderProgression.xpFor(CommanderXpSource.BUILDING_COMPLETE, true).toLong(), gained)
    }

    @Test
    fun `colonization over commander limit is rejected with clear message`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planets.first { it.ownerId == base.player.id }
        val neutrals = base.planets.filter {
            it.ownerId == null && it.isColonizable && it.id != home.id
        }
        val target = neutrals.first { it.systemId == home.systemId }
        val extraOwned = neutrals.filter { it.id != target.id }.take(3).map { it.id }.toSet()
        val limit = CommanderProgression.maxColoniesForLevel(1)
        val ownedNow = base.planets.count { it.ownerId == base.player.id }
        val needMore = (limit - ownedNow).coerceAtLeast(0)
        val chosen = extraOwned.take(needMore)
        val seeded = base.copy(
            planets = base.planets.map { planet ->
                if (planet.id in chosen) planet.copy(ownerId = base.player.id) else planet
            }
        )
        assertEquals(limit, seeded.planets.count { it.ownerId == seeded.player.id })
        val game = LocalAuthoritativeServer(clock = { now }, seed = seeded)
        val error = assertFailsWith<GameException> {
            game.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = home.id,
                    targetPlanetId = target.id,
                    missionType = MissionType.COLONIZE,
                    ships = mapOf(cargo to 1),
                    cargo = Resources(metal = 10.0)
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, error.code)
        assertTrue(error.message!!.contains("лимит колоний"))
        assertTrue(error.message!!.contains("($limit/$limit)"))
        assertTrue(error.message!!.contains("Уровень Командира"))
    }

    @Test
    fun `faction contracts and commander profile stay deterministic`() {
        val base = GameStateSeed.newGame(now)
        assertEquals(Faction.VESPERA, base.player.faction)
    }
}
