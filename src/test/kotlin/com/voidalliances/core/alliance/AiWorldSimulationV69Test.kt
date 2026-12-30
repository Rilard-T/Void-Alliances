package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.model.AiSkirmish
import com.voidalliances.core.model.AiSkirmishKind
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AiWorldSimulationV69Test {

    private val baseNow = 1_700_000_000_000L
    private val pulseMs = BalanceConfig.AiEmpireRules().pulseIntervalMs
    private val hourMs = 3_600_000L

    @Test
    fun `deterministic pulses produce identical states from same seed and window`() {
        val seedState = GameStateSeed.newGame(baseNow).let { s ->
            s.copy(
                player = s.player.copy(createdAt = baseNow - 48 * hourMs),
                planets = s.planets.map { p ->
                    if (p.id == "planet_helios") {
                        p.copy(slots = p.slots.map { if (it.type == BuildingType.HQ) it.copy(level = 4) else it })
                    } else p
                }
            )
        }

        var runA = seedState
        var runB = seedState
        for (i in 1..6) {
            val t = baseNow + i * pulseMs
            runA = AiEmpireExpansion.tick(runA, t)
            runB = AiEmpireExpansion.tick(runB, t)
        }

        assertEquals(runA.planets, runB.planets)
        assertEquals(runA.alliances, runB.alliances)
        assertEquals(runA.aiSkirmishes, runB.aiSkirmishes)
        assertEquals(runA.empireEvents, runB.empireEvents)
    }

    @Test
    fun `world phases and base tiers respect capital exclusivity and monotonic growth`() {
        val rules = BalanceConfig.AiEmpireRules()
        assertEquals(1, AiWorldOps.worldPhase(baseNow, baseNow + 2 * hourMs, playerMaxHq = 2, rules = rules))
        assertEquals(2, AiWorldOps.worldPhase(baseNow, baseNow + 6 * hourMs, playerMaxHq = 2, rules = rules))
        assertEquals(2, AiWorldOps.worldPhase(baseNow, baseNow + 1 * hourMs, playerMaxHq = 3, rules = rules))
        assertEquals(3, AiWorldOps.worldPhase(baseNow, baseNow + 24 * hourMs, playerMaxHq = 2, rules = rules))
        assertEquals(3, AiWorldOps.worldPhase(baseNow, baseNow + 1 * hourMs, playerMaxHq = 5, rules = rules))

        val state = GameStateSeed.newGame(baseNow)
        val capital = state.planets.first { it.capitalFaction != null && it.ownerId != state.player.id }
        val nonCapital = state.planets.first { it.capitalFaction == null && it.ownerId == capital.ownerId }

        assertEquals(AiWorldOps.BaseTier.STRONGHOLD, AiWorldOps.targetTierFor(capital, phase = 1))
        assertEquals(AiWorldOps.BaseTier.STRONGHOLD, AiWorldOps.targetTierFor(capital, phase = 2))
        assertEquals(AiWorldOps.BaseTier.CAPITAL, AiWorldOps.targetTierFor(capital, phase = 3))
        assertEquals(AiWorldOps.BaseTier.FRONTIER, AiWorldOps.targetTierFor(nonCapital, phase = 1))
        assertEquals(AiWorldOps.BaseTier.STRONGHOLD, AiWorldOps.targetTierFor(nonCapital, phase = 2))
        assertEquals(AiWorldOps.BaseTier.STRONGHOLD, AiWorldOps.targetTierFor(nonCapital, phase = 3))

        // Монотонный рост: существующий высокий HQ (4) и большой гарнизон не понижаются.
        val overBuilt = nonCapital.copy(
            slots = listOf(BuildingSlot(0, BuildingType.HQ, level = 4)),
            garrison = mapOf(TroopType.INFANTRY to 30)
        )
        val grown = AiWorldOps.applyOneGrowthStep(overBuilt, AiWorldOps.BaseTier.STRONGHOLD)
        assertEquals(4, grown.hqLevel)
        assertEquals(30, grown.garrison[TroopType.INFANTRY])
    }

    @Test
    fun `anti-snowball caps bases at 10 and lets lagging alliance catch up from 8-8-6`() {
        val base = GameStateSeed.newGame(baseNow)
        val vesp = base.alliances.first { it.id == "alliance_vespera" }
        val aegs = base.alliances.first { it.id == "alliance_aegis" }
        val xylr = base.alliances.first { it.id == "alliance_xylar" }

        val neutralSolid = base.planets.filter {
            it.ownerId == null && it.isColonizable && it.systemId != "system_sol"
        }.toMutableList()
        val planets = base.planets.associateBy { it.id }.toMutableMap()

        fun ensureCount(allianceId: String, leaderId: String, targetCount: Int) {
            val alliance = base.alliances.first { it.id == allianceId }
            var current = planets.values.count { it.ownerId != null && alliance.contains(it.ownerId) }
            while (current < targetCount && neutralSolid.isNotEmpty()) {
                val p = neutralSolid.removeAt(0)
                planets[p.id] = p.copy(
                    ownerId = leaderId,
                    slots = listOf(BuildingSlot(0, BuildingType.HQ, 1), BuildingSlot(1, BuildingType.METAL_MINE, 1))
                )
                current++
            }
        }
        ensureCount(vesp.id, vesp.leaderId, 8)
        ensureCount(aegs.id, aegs.leaderId, 8)
        ensureCount(xylr.id, xylr.leaderId, 6)

        val setup = base.copy(
            player = base.player.copy(createdAt = baseNow - 48 * hourMs),
            planets = base.planets.map { planets[it.id] ?: it }.map { p ->
                if (p.id == "planet_helios") {
                    p.copy(slots = p.slots.map { if (it.type == BuildingType.HQ) it.copy(level = 4) else it })
                } else p
            },
            balanceConfig = base.balanceConfig.copy(
                aiEmpire = base.balanceConfig.aiEmpire.copy(skirmishChance = 0.0)
            )
        )

        val vespBefore = setup.planets.count { it.ownerId != null && vesp.contains(it.ownerId) }
        val aegsBefore = setup.planets.count { it.ownerId != null && aegs.contains(it.ownerId) }
        val xylrBefore = setup.planets.count { it.ownerId != null && xylr.contains(it.ownerId) }
        assertEquals(8, vespBefore)
        assertEquals(8, aegsBefore)
        assertEquals(6, xylrBefore)

        // При 8/8/6 только Xylar удовлетворяет (bases - minBases <= 1): именно он догоняет.
        val after = AiEmpireExpansion.tick(setup, baseNow + pulseMs)
        val vespAfter = after.planets.count { it.ownerId != null && vesp.contains(it.ownerId) }
        val aegsAfter = after.planets.count { it.ownerId != null && aegs.contains(it.ownerId) }
        val xylrAfter = after.planets.count { it.ownerId != null && xylr.contains(it.ownerId) }

        assertEquals(8, vespAfter, "Лидер Vespera (8) не должен отрываться при 8/8/6")
        assertEquals(8, aegsAfter, "Лидер Aegis (8) не должен отрываться при 8/8/6")
        assertEquals(7, xylrAfter, "Отстающий Xylar (6) должен догнать до 7")

        // Ни один альянс не превышает потолок 10 баз после серии пульсов.
        var rolling = after
        for (step in 2..20) {
            rolling = AiEmpireExpansion.tick(rolling, baseNow + step * pulseMs)
        }
        listOf(vesp, aegs, xylr).forEach { alliance ->
            val count = rolling.planets.count { it.ownerId != null && alliance.contains(it.ownerId) }
            assertTrue(count <= 10, "Альянс ${alliance.id} превысил лимит 10 баз: $count")
        }
    }

    @Test
    fun `skirmish resolves relay contest, applies losses, captures with cooldown and never captures capitals`() {
        val base = GameStateSeed.newGame(baseNow)
        val attacker = base.alliances.first { it.id == "alliance_xylar" }
        val defender = base.alliances.first { it.id == "alliance_aegis" }
        val relaySystem = base.systems.first { it.checkpoint == HyperCheckpoint.WARP_RELAY }
        val relayPlanet = base.planets.first { it.systemId == relaySystem.id && it.isCapturable }
        val originPlanet = base.planets.first { it.ownerId == attacker.leaderId }
        val defenderCapital = base.planets.first { it.ownerId != null && defender.contains(it.ownerId) && it.capitalFaction != null }

        // Слабая релейная цель -> ratio >= 1.35 -> захват + CaptureDamage + 2ч кулдаун.
        val weakRelayTarget = relayPlanet.copy(
            ownerId = defender.leaderId,
            capitalFaction = null,
            slots = listOf(BuildingSlot(0, BuildingType.HQ, 1), BuildingSlot(1, BuildingType.METAL_MINE, 1)),
            garrison = mapOf(TroopType.INFANTRY to 4),
            stationedFleet = emptyMap()
        )
        val skirmish1 = AiSkirmish(
            id = "sk_relay_1",
            kind = AiSkirmishKind.RELAY_CONTEST,
            attackerAllianceId = attacker.id,
            attackerLeaderId = attacker.leaderId,
            defenderOwnerId = defender.leaderId,
            originPlanetId = originPlanet.id,
            targetPlanetId = weakRelayTarget.id,
            fromSystemId = originPlanet.systemId,
            toSystemId = weakRelayTarget.systemId,
            attackerShips = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 4),
            departedAtMs = baseNow,
            resolvesAtMs = baseNow + pulseMs
        )
        val state1 = base.copy(
            planets = base.planets.map { if (it.id == weakRelayTarget.id) weakRelayTarget else it },
            aiSkirmishes = listOf(skirmish1),
            balanceConfig = base.balanceConfig.copy(
                aiEmpire = base.balanceConfig.aiEmpire.copy(skirmishChance = 0.0)
            )
        )

        val resolved1 = AiEmpireExpansion.tick(state1, baseNow + pulseMs)
        val captured = resolved1.planet(weakRelayTarget.id)!!
        assertEquals(attacker.leaderId, captured.ownerId, "Сильный отряд должен захватить релейную базу")
        assertTrue(
            captured.stationedFleet.isEmpty() && (captured.garrison[TroopType.INFANTRY] ?: 0) <= 8,
            "Гарнизон и флот захваченной базы очищаются перед шагом роста"
        )
        assertTrue(CaptureDamage.planetNeedsRepair(captured), "Захваченная база получает CaptureDamage")
        val updatedAttacker = resolved1.alliances.first { it.id == attacker.id }
        assertEquals(baseNow + pulseMs, updatedAttacker.aiLastCaptureAtMs)
        val relayEvent = resolved1.empireEvents.lastOrNull { it.kind == EmpireEventKind.AI_SKIRMISH }
        assertNotNull(relayEvent)
        assertTrue(relayEvent.title.contains("РЕЛЕ") || relayEvent.detail.contains("РЕЛЕ"))

        // Кулдаун захвата 2 ч: через 30 минут второй захват невозможен (только потери).
        val secondTarget = base.planets.first {
            it.ownerId != null && defender.contains(it.ownerId) && it.capitalFaction == null && it.id != weakRelayTarget.id
        }.copy(
            garrison = mapOf(TroopType.INFANTRY to 4),
            stationedFleet = emptyMap()
        )
        val skirmishCooldown = skirmish1.copy(
            id = "sk_cd_2",
            targetPlanetId = secondTarget.id,
            toSystemId = secondTarget.systemId,
            resolvesAtMs = baseNow + 2 * pulseMs
        )
        val stateCooldown = resolved1.copy(
            planets = resolved1.planets.map { if (it.id == secondTarget.id) secondTarget else it },
            aiSkirmishes = listOf(skirmishCooldown)
        )
        val resolvedCooldown = AiEmpireExpansion.tick(stateCooldown, baseNow + 2 * pulseMs)
        assertEquals(
            secondTarget.ownerId,
            resolvedCooldown.planet(secondTarget.id)!!.ownerId,
            "В течение 2ч кулдауна повторный захват запрещён"
        )

        // Столица защитника неприкосновенна даже при огромном перевесе и истёкшем кулдауне.
        val weakCapital = defenderCapital.copy(
            garrison = mapOf(TroopType.INFANTRY to 2),
            stationedFleet = emptyMap()
        )
        val skirmishCapital = skirmish1.copy(
            id = "sk_cap_3",
            targetPlanetId = weakCapital.id,
            toSystemId = weakCapital.systemId,
            attackerShips = mapOf(ShipType(ShipClass.BOMBER, ShipTier.MK1) to 4),
            resolvesAtMs = baseNow + 8 * pulseMs
        )
        val stateCapital = resolvedCooldown.copy(
            planets = resolvedCooldown.planets.map { if (it.id == weakCapital.id) weakCapital else it },
            aiSkirmishes = listOf(skirmishCapital),
            lastAiEmpireTickAt = baseNow + 7 * pulseMs
        )
        val resolvedCapital = AiEmpireExpansion.tick(stateCapital, baseNow + 8 * pulseMs)
        assertEquals(
            defenderCapital.ownerId,
            resolvedCapital.planet(weakCapital.id)!!.ownerId,
            "Столица ИИ-альянса не может быть захвачена в стычке"
        )
        assertFalse(resolvedCapital.planet(weakCapital.id)!!.ownerId == attacker.leaderId)
    }

    @Test
    fun `v66 tactical recon automatically reflects grown AI base without new Planet fields`() = runTest {
        var clockMs = baseNow
        val seed = GameStateSeed.newGame(baseNow).let { s ->
            s.copy(
                aiWorldStartedAt = baseNow - 30 * hourMs,
                lastAiEmpireTickAt = baseNow - pulseMs
            )
        }
        val aiCapital = seed.planets.first { it.capitalFaction != null && it.ownerId != seed.player.id }
        val grown = AiEmpireExpansion.tick(seed, baseNow)
        val grownCapital = grown.planet(aiCapital.id)!!
        assertTrue(grownCapital.hqLevel >= 3, "В фазе 3 столица ИИ должна дорасти до HQ 3")

        val server = LocalAuthoritativeServer(clock = { clockMs }, seed = grown)
        server.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = grownCapital.id,
                missionType = MissionType.SPY,
                ships = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
            )
        )
        clockMs += 5 * 60_000L
        server.getPlayerState()
        clockMs += 60_000L
        val afterRecon = server.getPlayerState()
        val intel = afterRecon.planetIntel[grownCapital.id]
        assertNotNull(intel, "V66 PlanetIntelReport должен быть сформирован после разведки")
        assertEquals(grownCapital.hqLevel, intel.hqLevel)
        assertEquals(grownCapital.garrison, intel.garrison)
    }
}
