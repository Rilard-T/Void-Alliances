package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.contracts.BrokerStanding
import com.voidalliances.core.contracts.NpcBroker
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.model.WarpBeaconState
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.raid.RaidIntel
import com.voidalliances.core.raid.RaidIntelTier
import com.voidalliances.core.raid.RaidShield
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AiPlayerFairnessV69Test {

    private val baseNow = 1_700_000_000_000L
    private val hourMs = 3_600_000L
    private val pulseMs = BalanceConfig.AiEmpireRules().pulseIntervalMs

    private fun maturePlayerStateWithOuterColony(
        tension: Int = 70,
        commanderLevel: Int = 4,
        rookieShieldActive: Boolean = false,
        disabledManually: Boolean = false,
        reputation: Int = 0
    ): Pair<com.voidalliances.core.model.GameState, String> {
        val base = GameStateSeed.newGame(baseNow)
        val alliance = base.alliances.first { it.id == "alliance_vespera" }
        val aiBase = base.planets.first { it.ownerId != null && alliance.contains(it.ownerId) }
        val neighborSystem = base.hyperNeighbors(aiBase.systemId)
            .firstOrNull { it != "system_sol" && base.planets.any { p -> p.systemId == it && p.isColonizable } }
            ?: aiBase.systemId
        val outerPlanet = base.planets.first {
            it.systemId == neighborSystem && it.isColonizable && it.id != aiBase.id
        }
        val upgradedOuter = outerPlanet.copy(
            ownerId = base.player.id,
            slots = listOf(
                BuildingSlot(0, BuildingType.HQ, 2),
                BuildingSlot(1, BuildingType.METAL_MINE, 2),
                BuildingSlot(BuildingSlot.ORBITAL_SLOT_ID, BuildingType.ORBITAL_DEFENSE, 1)
            ),
            garrison = mapOf(TroopType.INFANTRY to 10),
            resources = Resources(metal = 4_000.0, gas = 2_000.0, crystals = 800.0, serverTimestamp = baseNow)
        )
        val playerCreatedAt = if (rookieShieldActive) baseNow else baseNow - 48 * hourMs
        val homeHq = if (rookieShieldActive) 2 else 4
        val xp = CommanderProgression.thresholdForLevel(commanderLevel)
        val standings = NpcBroker.ordered().map { BrokerStanding(broker = it, reputation = reputation) }
        val state = base.copy(
            player = base.player.copy(
                createdAt = playerCreatedAt,
                rookieShieldDisabledManually = disabledManually,
                commanderXp = xp
            ),
            planets = base.planets.map { p ->
                when (p.id) {
                    "planet_helios" -> p.copy(slots = p.slots.map { if (it.type == BuildingType.HQ) it.copy(level = homeHq) else it })
                    upgradedOuter.id -> upgradedOuter
                    aiBase.id -> p.copy(
                        stationedFleet = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 4)
                    )
                    else -> p
                }
            },
            alliances = base.alliances.map {
                if (it.id == alliance.id) it.copy(aiBorderTension = tension, aiLastRaidAtMs = 0L) else it
            },
            contracts = base.contracts.copy(standings = standings),
            warpBeacons = mapOf(
                upgradedOuter.systemId to WarpBeaconState(
                    systemId = upgradedOuter.systemId,
                    ownerId = base.player.id,
                    integrity = 100
                )
            ),
            balanceConfig = base.balanceConfig.copy(
                aiEmpire = base.balanceConfig.aiEmpire.copy(skirmishChance = 0.0)
            )
        )
        return state to upgradedOuter.id
    }

    @Test
    fun `rookie shield, low commander level and home system block AI raids while manual shield lift enables them`() {
        val (shielded, _) = maturePlayerStateWithOuterColony(rookieShieldActive = true)
        assertTrue(
            AiEmpireExpansion.tick(shielded, baseNow + pulseMs).activeRaids.none { it.attackerKind == RaidAttackerKind.AI_ALLIANCE },
            "При RookieShield AI-налёты не планируются"
        )

        // [V71b] Ручное снятие RookieShield снимает защиту новичка — налёты становятся возможны.
        val (manualLifted, _) = maturePlayerStateWithOuterColony(disabledManually = true)
        assertTrue(
            AiEmpireExpansion.tick(manualLifted, baseNow + pulseMs).activeRaids.any { it.attackerKind == RaidAttackerKind.AI_ALLIANCE },
            "При снятом вручную RookieShield AI-налёт разрешён по общим правилам"
        )

        val (lowCommander, _) = maturePlayerStateWithOuterColony(commanderLevel = 2)
        assertTrue(
            AiEmpireExpansion.tick(lowCommander, baseNow + pulseMs).activeRaids.none { it.attackerKind == RaidAttackerKind.AI_ALLIANCE },
            "При уровне Командира < 3 AI-налёты не планируются"
        )

        // Только родная система (без внешних колоний): родная система неприкосновенна.
        val (withOuter, outerId) = maturePlayerStateWithOuterColony()
        val onlyHome = withOuter.copy(
            planets = withOuter.planets.map { if (it.id == outerId) it.copy(ownerId = null) else it }
        )
        assertTrue(
            AiEmpireExpansion.tick(onlyHome, baseNow + pulseMs).activeRaids.none { it.attackerKind == RaidAttackerKind.AI_ALLIANCE },
            "Родная система неприкосновенна для AI-налётов"
        )
    }

    @Test
    fun `reputation raises raid threshold and tension updates on spy, contracts and peace`() = runTest {
        val rules = BalanceConfig.AiEmpireRules()
        assertEquals(50, AiWorldOps.playerRaidThreshold(0, rules))
        assertEquals(70, AiWorldOps.playerRaidThreshold(60, rules))
        assertEquals(90, AiWorldOps.playerRaidThreshold(100, rules))

        // При репутации 100 порог = 90, напряжённость 75 недостаточно -> налёта нет.
        val (highRep, _) = maturePlayerStateWithOuterColony(tension = 75, reputation = 100)
        assertTrue(
            AiEmpireExpansion.tick(highRep, baseNow + pulseMs).activeRaids.none { it.attackerKind == RaidAttackerKind.AI_ALLIANCE },
            "Высокая репутация (100) должна поднимать порог налёта до 90"
        )

        // Затухание напряжённости -2 / 24 ч в покое.
        val decayed = AiEmpireExpansion.tick(highRep, baseNow + 24 * hourMs)
        val vespTensionAfterDay = decayed.alliances.first { it.id == "alliance_vespera" }.aiBorderTension
        assertEquals(73, vespTensionAfterDay, "Покой 24ч должен снижать aiBorderTension на 2")

        // Хуки сервера: разведка (+8), отказ контракта (+2), сдача контракта (-5).
        var clockMs = baseNow
        val seed = GameStateSeed.newGame(baseNow)
        val vespAlliance = seed.alliances.first { it.id == "alliance_vespera" }
        val vespPlanet = seed.planets.first { it.ownerId == vespAlliance.leaderId }
        val server = LocalAuthoritativeServer(clock = { clockMs }, seed = seed)
        server.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = vespPlanet.id,
                missionType = MissionType.SPY,
                ships = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
            )
        )
        clockMs += 5 * 60_000L
        server.getPlayerState()
        clockMs += 60_000L
        val afterSpy = server.getPlayerState()
        assertEquals(
            rules.tensionSpyDelta,
            afterSpy.alliances.first { it.id == vespAlliance.id }.aiBorderTension,
            "Завершённая разведка должна увеличивать aiBorderTension на +8"
        )

        val vesperaOffer = afterSpy.contracts.offerFor(NpcBroker.VESPERA_PACT)!!
        val afterDecline = server.declineContract(vesperaOffer.id)
        assertEquals(
            rules.tensionSpyDelta + rules.tensionDeclineDelta,
            afterDecline.alliances.first { it.id == vespAlliance.id }.aiBorderTension,
            "Отказ контракта связного Vespera должен увеличивать aiBorderTension на +2"
        )

        // Сдача контракта Aegis (входит в Vespera Compact через ai_brann или в Aegis Accord) снижает на -5.
        val aegisOffer = afterDecline.contracts.offerFor(NpcBroker.AEGIS_UNION)!!
        val aegisTargetAlliance = afterDecline.alliances.first { al ->
            al.aiMembers.any { it.faction == com.voidalliances.core.model.Faction.AEGIS }
        }
        val beforeCompleteTension = afterDecline.alliances.first { it.id == aegisTargetAlliance.id }.aiBorderTension
        server.adminAddResources("planet_helios", 50_000.0, 50_000.0, 50_000.0, 100_000.0)
        server.acceptContract(aegisOffer.id, "planet_helios")
        val afterDeliver = server.deliverContract(aegisOffer.id, "planet_helios")
        assertEquals(
            (beforeCompleteTension - rules.tensionContractDelta).coerceAtLeast(0),
            afterDeliver.alliances.first { it.id == aegisTargetAlliance.id }.aiBorderTension
        )
    }

    @Test
    fun `planned AI raid respects RaidIntel tiers and arrival only loots warehouse without capture or beacon damage`() {
        val (ready, outerId) = maturePlayerStateWithOuterColony(tension = 70, reputation = 0)
        val warned = AiEmpireExpansion.tick(ready, baseNow + pulseMs)
        val aiRaid = warned.activeRaids.firstOrNull { it.attackerKind == RaidAttackerKind.AI_ALLIANCE }
        assertTrue(aiRaid != null, "При tension >= threshold на внешней колонии должен планироваться AI-налёт")
        assertEquals(outerId, aiRaid.targetPlanetId)
        assertTrue(warned.empireEvents.any { it.kind == EmpireEventKind.AI_RAID_WARNING })

        // RaidIntel BASIC/TIMED/DETAILED с attackerLabel для AI_ALLIANCE и прежними текстами для PIRATE.
        val basicReport = RaidIntel.report(aiRaid, scannerLevel = 1, now = baseNow + pulseMs, planetName = "Outpost")
        assertEquals(RaidIntelTier.BASIC, basicReport.tier)
        assertEquals(RaidAttackerKind.AI_ALLIANCE, basicReport.attackerKind)
        assertFalse(basicReport.warnDetail().contains(aiRaid.raidPower.toString()))

        val timedReport = RaidIntel.report(aiRaid, scannerLevel = 2, now = baseNow + pulseMs, planetName = "Outpost")
        assertEquals(RaidIntelTier.TIMED, timedReport.tier)
        assertTrue(timedReport.warnDetail().contains(aiRaid.attackerLabel))
        assertFalse(timedReport.warnDetail().contains(aiRaid.raidPower.toString()))

        val detailedReport = RaidIntel.report(aiRaid, scannerLevel = 4, now = baseNow + pulseMs, planetName = "Outpost")
        assertEquals(RaidIntelTier.DETAILED, detailedReport.tier)
        assertTrue(detailedReport.warnDetail().contains("${aiRaid.attackerLabel} ${aiRaid.raidPower}"))

        val pirateRaid = ActiveRaid(
            id = "p1",
            targetPlanetId = outerId,
            targetSystemId = aiRaid.targetSystemId,
            arrivesAt = baseNow + 2 * pulseMs,
            raidPower = 120
        )
        val pirateTimed = RaidIntel.report(pirateRaid, scannerLevel = 2, now = baseNow + pulseMs)
        assertTrue(pirateTimed.warnDetail().startsWith("ПИРАТЫ · "))

        // Прибытие AI-налёта: только склад, без захвата/сноса/урона маяку, включается RaidShield.
        val colonyBefore = warned.planet(outerId)!!
        val arrived = AiEmpireExpansion.tick(warned, aiRaid.arrivesAt)
        val colonyAfter = arrived.planet(outerId)!!
        assertTrue(arrived.activeRaids.none { it.id == aiRaid.id })
        assertEquals(ready.player.id, colonyAfter.ownerId, "AI-налёт не захватывает колонию")
        assertEquals(colonyBefore.slots, colonyAfter.slots, "AI-налёт не сносит и не повреждает постройки")
        assertEquals(colonyBefore.garrison, colonyAfter.garrison, "AI-налёт не трогает гарнизон")
        assertEquals(
            100,
            arrived.warpBeacons[colonyAfter.systemId]?.integrity,
            "AI-налёт не повреждает варп-маяк"
        )
        assertTrue(RaidShield.isActive(colonyAfter, aiRaid.arrivesAt), "После AI-налёта включается RaidShield")
        assertTrue(arrived.empireEvents.any { it.kind == EmpireEventKind.AI_RAID })
    }
}
