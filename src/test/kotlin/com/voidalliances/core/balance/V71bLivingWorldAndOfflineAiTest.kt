package com.voidalliances.core.balance

import com.voidalliances.core.alliance.AiEmpireExpansion
import com.voidalliances.core.alliance.AiWorldOps
import com.voidalliances.core.economy.CaptureDamage
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipLoad
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipCatalog
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.offline.OfflineProgress
import com.voidalliances.core.progression.CommanderProgression
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class V71bLivingWorldAndOfflineAiTest {

    private val baseNow = 1_700_000_000_000L
    private val minuteMs = 60_000L
    private val hourMs = 3_600_000L
    private val pulseMs = BalanceConfig.AiEmpireRules().pulseIntervalMs

    private val carrierMk1 = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val carrierMk2 = ShipType(ShipClass.CARRIER, ShipTier.MK2)
    private val fighterMk1 = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val fighterMk2 = ShipType(ShipClass.FIGHTER, ShipTier.MK2)
    private val interceptorMk1 = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)

    // -------------------------------------------------------------------------
    // 1. 3-слойная сложность мира (кольца галактики + прогресс игрока)
    // -------------------------------------------------------------------------

    @Test
    fun `three difficulty rings scale guards across Ring 1, Ring 2 and Ring 3 pulsars`() {
        val state = GameStateSeed.newGame(baseNow)
        val rules = state.balanceConfig.worldDifficulty

        val sol = state.system("system_sol")!!
        val altair = state.system("system_altair")!! // dist ~34.06 -> Ring 2
        val vela = state.system("system_vela_x1")!! // PULSAR + PIRATE_CITADEL -> Ring 3
        val cygni = state.system("system_cygni_psr")!! // PULSAR -> Ring 3

        assertEquals(DifficultyRing.RING_1, WorldDifficulty.ringOf(sol, rules))
        assertEquals(DifficultyRing.RING_2, WorldDifficulty.ringOf(altair, rules))
        assertEquals(DifficultyRing.RING_3, WorldDifficulty.ringOf(vela, rules))
        assertEquals(DifficultyRing.RING_3, WorldDifficulty.ringOf(cygni, rules))

        // Прогрессия игрока на MK2 / HQ 4: проверяем все 3 кольца относительно типового флота.
        val baseline = WorldDifficulty.typicalPlayerFleetPower(
            playerMaxHq = 4,
            highestFlagshipTier = ShipTier.MK2,
            completedTechs = 3
        )
        val ring1Profile = WorldDifficulty.anomalyGuardProfile(
            type = AnomalyType.DERELICT_CRUISER,
            system = sol,
            playerBaselinePower = baseline,
            seed = 101L,
            rules = rules
        )
        val ring2Profile = WorldDifficulty.anomalyGuardProfile(
            type = AnomalyType.DERELICT_CRUISER,
            system = altair,
            playerBaselinePower = baseline,
            seed = 202L,
            rules = rules
        )
        val ring3Profile = WorldDifficulty.anomalyGuardProfile(
            type = AnomalyType.PIRATE_AMBUSH,
            system = vela,
            playerBaselinePower = baseline,
            seed = 303L,
            rules = rules
        )

        val p1 = WorldDifficulty.fleetPower(ring1Profile.guardFleet)
        val p2 = WorldDifficulty.fleetPower(ring2Profile.guardFleet)
        val p3 = WorldDifficulty.fleetPower(ring3Profile.guardFleet)

        assertTrue(p1 <= baseline, "Кольцо 1 должно быть мягче типового игрока MK2: p1=$p1, baseline=$baseline")
        assertTrue(
            ring1Profile.guardFleet.keys.all { it.tier != ShipTier.MK3 },
            "Кольцо 1 имеет мягкий потолок Tier 1–2"
        )
        val ratio2 = p2 / baseline
        assertTrue(
            ratio2 in 1.10..1.42,
            "Кольцо 2 должно попадать в зону тактики +15..35% (с округлением корпусов): ratio2=$ratio2"
        )
        val ratio3 = p3 / baseline
        assertTrue(
            ratio3 in 1.55..2.30,
            "Кольцо 3 / пульсар должно попадать в цели-маяки +60..120%: ratio3=$ratio3"
        )
        assertTrue(p1 < p2 && p2 < p3, "Сложность обязана строго расти от Кольца 1 к Кольцу 3: $p1 < $p2 < $p3")
        assertEquals(3, ring3Profile.riskLevel)

        // Мирные аномалии всегда без охраны и riskLevel == 1.
        val peaceful = WorldDifficulty.anomalyGuardProfile(
            type = AnomalyType.GAS_ANOMALY,
            system = vela,
            playerBaselinePower = baseline,
            seed = 404L,
            rules = rules
        )
        assertTrue(peaceful.guardFleet.isEmpty())
        assertEquals(1, peaceful.riskLevel)

        // Элитная цитадель всегда Кольцо 3 и сильнее цитадели Кольца 1.
        val citRing1 = PirateCitadel(id = "c1", gx = 10.0, gy = 5.0, powerTier = 1, expiresAtMs = baseNow + hourMs)
        val citRing3 = PirateCitadel(id = "c3", gx = 55.0, gy = 20.0, powerTier = 3, expiresAtMs = baseNow + hourMs)
        assertEquals(DifficultyRing.RING_1, WorldDifficulty.ringOfCitadel(citRing1, rules))
        assertEquals(DifficultyRing.RING_3, WorldDifficulty.ringOfCitadel(citRing3, rules))
        assertTrue(
            WorldDifficulty.fleetPower(WorldDifficulty.citadelGuardFleet(citRing3, baseline, rules)) >
                WorldDifficulty.fleetPower(WorldDifficulty.citadelGuardFleet(citRing1, baseline, rules))
        )
    }

    // -------------------------------------------------------------------------
    // 2. Одновременная отправка флотов на одну цель
    // -------------------------------------------------------------------------

    @Test
    fun `race on normal anomaly gives win to earlier orbitEndsAt or missionId tie-break and returns loser cleanly same tick`() = runTest {
        var clock = baseNow
        val base = GameStateSeed.newGame(baseNow)
        val anomaly = SpaceAnomaly(
            id = "anom_race_normal",
            systemId = "system_sol",
            type = AnomalyType.ASTEROID_CACHE,
            expiresAt = baseNow + hourMs,
            guardFleet = emptyMap(),
            rewardResources = Resources(metal = 600.0, gas = 300.0, crystals = 150.0),
            guaranteedVoidCores = 5L
        )
        // Одинаковый orbitEndsAt -> детерминированный тай-брейкер по missionId: "m_alpha" побеждает "m_beta".
        val missionBeta = FleetMission(
            missionId = "m_beta",
            ownerId = base.player.id,
            originPlanetId = "planet_helios",
            missionType = MissionType.ATTACK,
            ships = mapOf(interceptorMk1 to 2),
            departureTime = baseNow - 60_000L,
            arrivalTime = baseNow - 20_000L,
            status = MissionStatus.ARRIVED,
            targetAnomalyId = anomaly.id,
            targetName = anomaly.type.displayName,
            orbitStartedAt = baseNow - 20_000L,
            orbitEndsAt = baseNow + 1_000L,
            targetSystemId = "system_sol"
        )
        val missionAlpha = missionBeta.copy(
            missionId = "m_alpha",
            ships = mapOf(interceptorMk1 to 1)
        )
        val seed = base.copy(
            anomalies = listOf(anomaly),
            fleets = listOf(missionBeta, missionAlpha)
        )
        val server = LocalAuthoritativeServer(clock = { clock }, seed = seed)
        clock = baseNow + 2_000L
        val after = server.getPlayerState()

        assertTrue(after.anomalies.none { it.id == anomaly.id }, "Обычная аномалия должна быть зачищена победителем")
        val alphaAfter = after.fleets.first { it.missionId == "m_alpha" }
        val betaAfter = after.fleets.first { it.missionId == "m_beta" }

        assertEquals(MissionStatus.RETURNING, alphaAfter.status)
        assertEquals(MissionStatus.RETURNING, betaAfter.status)
        assertTrue(alphaAfter.cargo.totalUnits > 0.0, "Победитель m_alpha должен забрать трофеи")
        assertEquals(0.0, betaAfter.cargo.totalUnits, "Проигравший гонку m_beta возвращается без трофеев")
        assertEquals(mapOf(interceptorMk1 to 2), betaAfter.ships, "Второй флот разворачивается без потерь")
        assertTrue(
            after.empireEvents.any { it.title.contains("ЦЕЛЬ УЖЕ ЗАЧИЩЕНА") },
            "Второй флот в тот же тик получает событие «Цель уже зачищена»"
        )
    }

    @Test
    fun `pulsar anomaly triggers orbital interception battle between hostile fleets and winner claims trimmed salvage`() = runTest {
        var clock = baseNow
        val base = GameStateSeed.newGame(baseNow)
        val velaSystem = base.system("system_vela_x1")!!
        assertEquals(StarClass.PULSAR, velaSystem.starClass)

        val pulsarAnomaly = SpaceAnomaly(
            id = "anom_pulsar_intercept",
            systemId = velaSystem.id,
            type = AnomalyType.ASTEROID_CACHE,
            expiresAt = baseNow + hourMs,
            guardFleet = emptyMap(),
            rewardResources = Resources(metal = 10_000.0, gas = 10_000.0, crystals = 5_000.0),
            guaranteedVoidCores = 12L,
            riskLevel = 3
        )
        val rivalLeader = base.alliances.first { it.id == "alliance_vespera" }.leaderId
        val rivalPlanet = base.planets.first { it.ownerId == rivalLeader }

        // Игрок уже на орбите пульсара (сильный флот), враждебный флот прибывает во время орбитальной фазы.
        val playerMission = FleetMission(
            missionId = "m_player_pulsar",
            ownerId = base.player.id,
            originPlanetId = "planet_helios",
            missionType = MissionType.ATTACK,
            ships = mapOf(carrierMk2 to 1, fighterMk2 to 4),
            departureTime = baseNow - 60_000L,
            arrivalTime = baseNow - 10_000L,
            status = MissionStatus.ARRIVED,
            targetAnomalyId = pulsarAnomaly.id,
            targetName = pulsarAnomaly.type.displayName,
            orbitStartedAt = baseNow - 10_000L,
            orbitEndsAt = baseNow + 2_000L,
            targetSystemId = velaSystem.id
        )
        val rivalMission = FleetMission(
            missionId = "m_rival_pulsar",
            ownerId = rivalLeader,
            originPlanetId = rivalPlanet.id,
            missionType = MissionType.ATTACK,
            ships = mapOf(interceptorMk1 to 2),
            departureTime = baseNow - 40_000L,
            arrivalTime = baseNow + 1_000L,
            status = MissionStatus.IN_TRANSIT,
            targetAnomalyId = pulsarAnomaly.id,
            targetName = pulsarAnomaly.type.displayName,
            targetSystemId = velaSystem.id
        )
        val seed = base.copy(
            anomalies = listOf(pulsarAnomaly),
            fleets = listOf(playerMission, rivalMission)
        )
        val server = LocalAuthoritativeServer(clock = { clock }, seed = seed)
        clock = baseNow + 3_000L
        val after = server.getPlayerState()

        assertTrue(
            after.empireEvents.any { it.title.contains("ОРБИТАЛЬНЫЙ ПЕРЕХВАТ") },
            "Прибытие враждебного флота на орбиту пульсара запускает орбитальный перехват"
        )
        assertTrue(after.battleReports.isNotEmpty(), "Бой перехвата создаёт BattleReport")
        assertTrue(after.anomalies.none { it.id == pulsarAnomaly.id }, "Победитель перехвата завершает пульсарную аномалию")

        val playerReturn = after.fleets.first { it.missionId == "m_player_pulsar" }
        assertEquals(MissionStatus.RETURNING, playerReturn.status)
        val cap = FleetLoadout.salvageCapacity(playerReturn.ships, after.techTree, after.balanceConfig)
        assertTrue(playerReturn.cargo.totalUnits > 0.0, "Победитель забирает трофеи")
        assertTrue(
            playerReturn.cargo.totalUnits <= cap + 1e-6,
            "Трофеи ограничены salvageCapacity выжившего флота: cargo=${playerReturn.cargo.totalUnits}, cap=$cap"
        )
    }

    @Test
    fun `multiple planet assaults resolve strictly by (arrivalTime, missionId) and second fights new owner`() = runTest {
        var clock = baseNow
        val base = GameStateSeed.newGame(baseNow)
        val vesp = base.alliances.first { it.id == "alliance_vespera" }
        val aegs = base.alliances.first { it.id == "alliance_aegis" }
        val targetPlanet = base.planets.first {
            it.ownerId == null && it.isColonizable && it.systemId != "system_sol"
        }.copy(
            ownerId = "npc_local_defender",
            slots = listOf(BuildingSlot(0, BuildingType.HQ, 1)),
            garrison = mapOf(TroopType.INFANTRY to 1),
            stationedFleet = emptyMap()
        )
        val origin1 = base.planets.first { it.ownerId == vesp.leaderId }
        val origin2 = base.planets.first { it.ownerId == aegs.leaderId }

        // Миссия 1 прибывает раньше и захватывает планету; миссия 2 (сильнее) прибывает позже и бьёт уже нового владельца.
        val assault1 = FleetMission(
            missionId = "m_assault_1",
            ownerId = vesp.leaderId,
            originPlanetId = origin1.id,
            targetPlanetId = targetPlanet.id,
            missionType = MissionType.ATTACK,
            ships = mapOf(carrierMk1 to 1, fighterMk1 to 2),
            troops = mapOf(TroopType.INFANTRY to 8),
            departureTime = baseNow - 60_000L,
            arrivalTime = baseNow - 20_000L,
            status = MissionStatus.ARRIVED,
            orbitStartedAt = baseNow - 20_000L,
            orbitEndsAt = baseNow + 1_000L,
            targetSystemId = targetPlanet.systemId
        )
        val assault2 = FleetMission(
            missionId = "m_assault_2",
            ownerId = aegs.leaderId,
            originPlanetId = origin2.id,
            targetPlanetId = targetPlanet.id,
            missionType = MissionType.ATTACK,
            ships = mapOf(carrierMk2 to 1, fighterMk2 to 6),
            troops = mapOf(TroopType.INFANTRY to 30, TroopType.MECH to 4),
            departureTime = baseNow - 50_000L,
            arrivalTime = baseNow - 10_000L,
            status = MissionStatus.ARRIVED,
            orbitStartedAt = baseNow - 10_000L,
            orbitEndsAt = baseNow + 1_000L,
            targetSystemId = targetPlanet.systemId
        )
        // Кладём в обратном порядке в список fleets, чтобы проверить детерминированную сортировку.
        val seed = base.copy(
            planets = base.planets.map { if (it.id == targetPlanet.id) targetPlanet else it },
            fleets = listOf(assault2, assault1)
        )
        val server = LocalAuthoritativeServer(clock = { clock }, seed = seed)
        clock = baseNow + 2_000L
        val after = server.getPlayerState()

        assertEquals(2, after.battleReports.size, "Оба штурма должны состояться последовательно")
        val firstReport = after.battleReports[0]
        val secondReport = after.battleReports[1]
        assertEquals(vesp.leaderId, firstReport.attackerPlayerId)
        assertEquals("npc_local_defender", firstReport.defenderPlayerId)
        assertTrue(firstReport.isPlanetCaptured, "Первый штурм должен захватить планету")

        assertEquals(aegs.leaderId, secondReport.attackerPlayerId)
        assertEquals(
            vesp.leaderId,
            secondReport.defenderPlayerId,
            "Второй штурм обязан сражаться уже с новым владельцем после первого захвата"
        )
        assertEquals(aegs.leaderId, after.planet(targetPlanet.id)!!.ownerId)
    }

    // -------------------------------------------------------------------------
    // 3. Честный офлайн ИИ + 5 предохранителей захвата колоний игрока
    // -------------------------------------------------------------------------

    private fun stateWithPlayerColonies(
        outerColonyCount: Int,
        maxHq: Int = 4,
        rookieShieldActive: Boolean = false,
        tension: Int = 85,
        postAssaultShieldUntilMs: Long = 0L,
        outerGarrison: Map<TroopType, Int> = mapOf(TroopType.INFANTRY to 1),
        outerFleet: Map<ShipType, Int> = emptyMap(),
        avoidCombatOnOuter: Boolean = false
    ): Triple<GameState, String, String> {
        val base = GameStateSeed.newGame(baseNow)
        val vesp = base.alliances.first { it.id == "alliance_vespera" }
        val aiBase = base.planets.first { it.ownerId != null && vesp.contains(it.ownerId) }
        val neighborSystems = (listOf(aiBase.systemId) + base.hyperNeighbors(aiBase.systemId))
            .filter { it != "system_sol" }
        val candidateOuters = base.planets.filter {
            it.isColonizable && it.systemId != "system_sol" && it.id != aiBase.id && it.ownerId != base.player.id
        }.sortedByDescending { it.systemId in neighborSystems }

        val chosenOuters = candidateOuters.take(outerColonyCount)
        val primaryOuter = chosenOuters.first()

        var conditions = base.player.flagshipConditions
        if (avoidCombatOnOuter) {
            outerFleet.keys.filter { it.hull == ShipClass.CARRIER }.forEach { carrier ->
                val key = FlagshipNames.key(primaryOuter.id, carrier)
                conditions = conditions + (
                    key to com.voidalliances.core.model.FlagshipCondition(
                        flagshipId = key,
                        tier = carrier.tier,
                        avoidCombat = true
                    )
                    )
            }
        }

        val updatedPlanets = base.planets.map { p ->
            when {
                p.id == "planet_helios" -> p.copy(
                    slots = p.slots.map { if (it.type == BuildingType.HQ) it.copy(level = maxHq) else it }
                )
                p.id == primaryOuter.id -> p.copy(
                    ownerId = base.player.id,
                    capitalFaction = null,
                    slots = listOf(
                        BuildingSlot(0, BuildingType.HQ, 2),
                        BuildingSlot(1, BuildingType.METAL_MINE, 2),
                        BuildingSlot(2, BuildingType.STORAGE, 1)
                    ),
                    garrison = outerGarrison,
                    stationedFleet = outerFleet,
                    resources = Resources(metal = 6_000.0, gas = 3_000.0, crystals = 1_000.0, serverTimestamp = baseNow)
                )
                chosenOuters.any { it.id == p.id } -> p.copy(
                    ownerId = base.player.id,
                    capitalFaction = null,
                    slots = listOf(BuildingSlot(0, BuildingType.HQ, 2), BuildingSlot(1, BuildingType.METAL_MINE, 1)),
                    garrison = mapOf(TroopType.INFANTRY to 8),
                    resources = Resources(metal = 3_000.0, gas = 1_500.0, crystals = 500.0, serverTimestamp = baseNow)
                )
                p.id == aiBase.id -> p.copy(
                    stationedFleet = mapOf(fighterMk1 to 6, interceptorMk1 to 4),
                    garrison = mapOf(TroopType.INFANTRY to 20, TroopType.MECH to 2)
                )
                else -> p
            }
        }

        val state = base.copy(
            player = base.player.copy(
                createdAt = if (rookieShieldActive) baseNow else baseNow - 72 * hourMs,
                commanderXp = CommanderProgression.thresholdForLevel(5),
                flagshipConditions = conditions,
                postAssaultShieldUntilMs = postAssaultShieldUntilMs
            ),
            planets = updatedPlanets,
            alliances = base.alliances.map {
                if (it.id == vesp.id) it.copy(aiBorderTension = tension, aiLastRaidAtMs = 0L) else it
            },
            balanceConfig = base.balanceConfig.copy(
                aiEmpire = base.balanceConfig.aiEmpire.copy(skirmishChance = 0.0)
            )
        )
        return Triple(state, primaryOuter.id, vesp.id)
    }

    @Test
    fun `honest offline AI capture assault resolves with BattleReport, OfflineSummary, respite shield and rematch window`() {
        val (beforeOffline, outerId, allianceId) = stateWithPlayerColonies(
            outerColonyCount = 2, // SOL + 2 внешних = 3 колонии
            maxHq = 4,
            outerGarrison = mapOf(TroopType.INFANTRY to 1),
            outerFleet = emptyMap()
        )
        val vesp = beforeOffline.alliances.first { it.id == allianceId }
        val originBase = beforeOffline.planets.first { it.ownerId == vesp.leaderId }
        val outer = beforeOffline.planet(outerId)!!

        // 1) Сначала проверяем планирование штурма захвата: честный марш 45–90 мин.
        val plannedTick = AiEmpireExpansion.tick(beforeOffline, baseNow + pulseMs)
        val plannedAssault = plannedTick.activeRaids.firstOrNull { it.attackerKind == RaidAttackerKind.AI_ALLIANCE }
        assertNotNull(plannedAssault, "При >= 3 колониях, HQ >= 4 и снятом RookieShield должен планироваться штурм")
        assertTrue(plannedAssault.isCaptureAssault, "При выполнении всех 5 условий планируется штурм на захват")
        val leadMs = plannedAssault.arrivesAt - (baseNow + pulseMs)
        assertTrue(
            leadMs in (45 * minuteMs)..(90 * minuteMs),
            "Честное время марша штурма должно быть в 45–90 мин при 1x, получено ${leadMs / minuteMs} мин"
        )
        assertTrue(plannedAssault.attackerShips.keys.any { it.hull == ShipClass.CARRIER })
        assertTrue(plannedAssault.attackerTroops.values.sum() > 0)

        // 2) Симулируем офлайн-догон с уже летящим штурмом: НЕ отменяется, честно захватывает,
        //    создаёт BattleReport, накладывает щит передышки 8–12 ч и оставляет окно реванша.
        val incomingCapture = ActiveRaid(
            id = "offline_capture_1",
            targetPlanetId = outer.id,
            targetSystemId = outer.systemId,
            arrivesAt = baseNow + 60 * minuteMs,
            raidPower = 200,
            attackerKind = RaidAttackerKind.AI_ALLIANCE,
            attackerAllianceId = vesp.id,
            attackerLabel = "АЛЬЯНС VESP",
            isCaptureAssault = true,
            attackerShips = mapOf(carrierMk1 to 1, fighterMk1 to 6, interceptorMk1 to 4),
            attackerTroops = mapOf(TroopType.INFANTRY to 18, TroopType.MECH to 2),
            originPlanetId = originBase.id,
            attackerLeaderId = vesp.leaderId
        )
        val withIncoming = beforeOffline.copy(activeRaids = listOf(incomingCapture))
        val afterOffline = AiEmpireExpansion.settleOffline(withIncoming, baseNow + 6 * hourMs)

        assertTrue(afterOffline.battleReports.isNotEmpty(), "Офлайн-штурм ИИ обязан создать полноценный BattleReport")
        val capturedOuter = afterOffline.planet(outer.id)!!
        assertEquals(vesp.leaderId, capturedOuter.ownerId, "Внешняя колония должна быть захвачена в офлайне")
        assertTrue(CaptureDamage.planetNeedsRepair(capturedOuter), "Окно реванша: здания остаются повреждёнными")
        assertTrue(
            (capturedOuter.garrison[TroopType.INFANTRY] ?: 0) <= 10,
            "Окно реванша: стартовый гарнизон ИИ не раздувается до капа"
        )

        val shieldDuration = afterOffline.player.postAssaultShieldUntilMs - incomingCapture.arrivesAt
        assertTrue(
            shieldDuration in (8 * hourMs)..(12 * hourMs),
            "Щит передышки обязан быть 8–12 ч: получено ${shieldDuration / hourMs} ч"
        )

        // Офлайн-сводка фиксирует ИИ-штурм и потерю колонии.
        val summary = OfflineProgress.summarize(
            before = withIncoming,
            after = afterOffline,
            elapsedMs = 6 * hourMs,
            chunks = 36
        )
        assertTrue(summary.aiRaids >= 1, "OfflineSummary должен отражать ИИ-налёты/штурмы")
        assertEquals(1, summary.coloniesLost, "OfflineSummary должен отражать потерю колонии")
        assertTrue(summary.lostColonyNames.contains(outer.name.uppercase()))
    }

    @Test
    fun `all five AI capture safeguards block capture when violated`() {
        val rules = BalanceConfig.AiEmpireRules()

        // 1) SOL неприкосновенна всегда.
        val (s3, outerId, _) = stateWithPlayerColonies(outerColonyCount = 2, maxHq = 4)
        val solPlanet = s3.planet("planet_helios")!!
        assertFalse(
            AiWorldOps.canCapturePlayerColony(
                player = s3.player,
                colony = solPlanet,
                planets = s3.planets,
                homeSystemId = "system_sol",
                shieldActive = false,
                now = baseNow,
                rules = rules
            ),
            "SOL неприкосновенна всегда"
        )

        // 2) Блок при < 3 колониях (у игрока только SOL + 1 внешняя = 2 колонии -> не добивает ниже 2!).
        val (s2, outer2Id, _) = stateWithPlayerColonies(outerColonyCount = 1, maxHq = 4)
        assertFalse(
            AiWorldOps.canCapturePlayerColony(
                player = s2.player,
                colony = s2.planet(outer2Id)!!,
                planets = s2.planets,
                homeSystemId = "system_sol",
                shieldActive = false,
                now = baseNow,
                rules = rules
            ),
            "Захват запрещён при < 3 колониях"
        )

        // 3) Блок при активном RookieShield.
        val (sRookie, outerRId, _) = stateWithPlayerColonies(outerColonyCount = 2, maxHq = 4, rookieShieldActive = true)
        assertFalse(
            AiWorldOps.canCapturePlayerColony(
                player = sRookie.player,
                colony = sRookie.planet(outerRId)!!,
                planets = sRookie.planets,
                homeSystemId = "system_sol",
                shieldActive = true,
                now = baseNow,
                rules = rules
            ),
            "Захват запрещён при RookieShield"
        )

        // 4) Блок при максимальном HQ < 4.
        val (sLowHq, outerHqId, _) = stateWithPlayerColonies(outerColonyCount = 2, maxHq = 3)
        assertFalse(
            AiWorldOps.canCapturePlayerColony(
                player = sLowHq.player,
                colony = sLowHq.planet(outerHqId)!!,
                planets = sLowHq.planets,
                homeSystemId = "system_sol",
                shieldActive = false,
                now = baseNow,
                rules = rules
            ),
            "Захват запрещён при max HQ < 4"
        )

        // 5) Блок при активном щите передышки 8–12 ч.
        val (sShielded, outerSId, _) = stateWithPlayerColonies(
            outerColonyCount = 2,
            maxHq = 4,
            postAssaultShieldUntilMs = baseNow + 8 * hourMs
        )
        assertFalse(
            AiWorldOps.canCapturePlayerColony(
                player = sShielded.player,
                colony = sShielded.planet(outerSId)!!,
                planets = sShielded.planets,
                homeSystemId = "system_sol",
                shieldActive = false,
                now = baseNow + 2 * hourMs,
                rules = rules
            ),
            "Захват запрещён во время щита передышки"
        )

        // А на исходной s3 (3 колонии, HQ 4, без щитов, не SOL) — разрешён.
        assertTrue(
            AiWorldOps.canCapturePlayerColony(
                player = s3.player,
                colony = s3.planet(outerId)!!,
                planets = s3.planets,
                homeSystemId = "system_sol",
                shieldActive = false,
                now = baseNow,
                rules = rules
            )
        )
    }

    // -------------------------------------------------------------------------
    // 4. Галка флагмана «Избегать боя»
    // -------------------------------------------------------------------------

    @Test
    fun `avoidCombat evacuates flagship and hangar intact before orbital battle and persists via server API`() = runTest {
        val (baseState, outerId, allianceId) = stateWithPlayerColonies(
            outerColonyCount = 2,
            maxHq = 4,
            outerGarrison = mapOf(TroopType.INFANTRY to 1),
            outerFleet = mapOf(carrierMk2 to 1),
            avoidCombatOnOuter = false
        )
        val hangarEscorts = mapOf(fighterMk1 to 2, interceptorMk1 to 2)
        val withHangar = baseState.copy(
            flagshipLoads = listOf(
                FlagshipLoad(
                    planetId = outerId,
                    flagship = carrierMk2,
                    escorts = hangarEscorts,
                    updatedAt = baseNow
                )
            )
        )
        var clock = baseNow
        val server = LocalAuthoritativeServer(clock = { clock }, seed = withHangar)
        val flagshipId = FlagshipNames.key(outerId, carrierMk2)
        val toggled = server.setFlagshipAvoidCombat(flagshipId, true)
        assertTrue(
            FlagshipConditions.of(toggled.player, outerId, carrierMk2).avoidCombat,
            "Команда сервера setFlagshipAvoidCombat обязана сохранять галку"
        )

        val vesp = toggled.alliances.first { it.id == allianceId }
        val originBase = toggled.planets.first { it.ownerId == vesp.leaderId }
        val outer = toggled.planet(outerId)!!
        val incomingAssault = ActiveRaid(
            id = "avoid_combat_assault",
            targetPlanetId = outer.id,
            targetSystemId = outer.systemId,
            arrivesAt = baseNow + 30 * minuteMs,
            raidPower = 240,
            attackerKind = RaidAttackerKind.AI_ALLIANCE,
            attackerAllianceId = vesp.id,
            attackerLabel = "АЛЬЯНС VESP",
            isCaptureAssault = true,
            attackerShips = mapOf(carrierMk2 to 1, fighterMk2 to 5),
            attackerTroops = mapOf(TroopType.INFANTRY to 16, TroopType.MECH to 2),
            originPlanetId = originBase.id,
            attackerLeaderId = vesp.leaderId
        )

        val afterBattle = AiEmpireExpansion.tick(
            toggled.copy(activeRaids = listOf(incomingAssault)),
            incomingAssault.arrivesAt
        )

        // Флагман и его ангар увелись ДО боя на ближайшую свою колонию с целым корпусом (0% урона)!
        val refuge = afterBattle.planets.firstOrNull {
            it.ownerId == afterBattle.player.id &&
                it.id != outerId &&
                (it.stationedFleet[carrierMk2] ?: 0) >= 1
        }
        assertNotNull(refuge, "Флагман с «Избегать боя» должен уйти на ближайшую безопасную колонию")
        val evacuatedCond = FlagshipConditions.of(afterBattle.player, refuge.id, carrierMk2)
        assertEquals(0, evacuatedCond.damagePercent, "Корпус уведённого флагмана обязан остаться целым (0% урона)")
        assertTrue(evacuatedCond.avoidCombat, "Флаг «Избегать боя» сохраняется после увода")
        val relocatedLoad = afterBattle.flagshipLoads.firstOrNull {
            it.planetId == refuge.id && it.flagship.blueprint == carrierMk2.blueprint
        }
        assertNotNull(relocatedLoad, "Приписанный ангар должен эвакуироваться вместе с флагманом")
        assertEquals(hangarEscorts, relocatedLoad.escorts)
        assertTrue(
            afterBattle.empireEvents.any { it.title.contains("УВОД ФЛАГМАНА") },
            "Журнал должен зафиксировать увод флагмана из-под удара"
        )
    }

    // -------------------------------------------------------------------------
    // 5. saveSchemaVersion == 2, QA-12 и обратная совместимость старых JSON-сейвов
    // -------------------------------------------------------------------------

    @Test
    fun `saveSchemaVersion remains 2, QA-12 holds and legacy JSON without V71b fields deserializes cleanly`() {
        assertEquals(2, GameState.CURRENT_SAVE_SCHEMA_VERSION)
        assertEquals(0.0, ShipCatalog.stats(ShipClass.CARRIER, ShipTier.MK1).cargoCapacity)
        assertEquals(0.0, ShipCatalog.stats(ShipClass.CARRIER, ShipTier.MK2).cargoCapacity)
        assertEquals(0.0, ShipCatalog.stats(ShipClass.CARRIER, ShipTier.MK3).cargoCapacity)

        val rich = GameStateSeed.newGame(baseNow).let { s ->
            val key = FlagshipNames.key("planet_helios", carrierMk1)
            s.copy(
                player = s.player.copy(
                    postAssaultShieldUntilMs = baseNow + 8 * hourMs,
                    flagshipConditions = mapOf(
                        key to com.voidalliances.core.model.FlagshipCondition(
                            flagshipId = key,
                            tier = ShipTier.MK1,
                            avoidCombat = true
                        )
                    )
                ),
                activeRaids = listOf(
                    ActiveRaid(
                        id = "rt_capture",
                        targetPlanetId = "planet_kepler",
                        targetSystemId = "system_kepler",
                        arrivesAt = baseNow + 60 * minuteMs,
                        raidPower = 140,
                        attackerKind = RaidAttackerKind.AI_ALLIANCE,
                        attackerAllianceId = "alliance_vespera",
                        attackerLabel = "АЛЬЯНС VESP",
                        isCaptureAssault = true,
                        attackerShips = mapOf(carrierMk1 to 1, fighterMk1 to 2),
                        attackerTroops = mapOf(TroopType.INFANTRY to 10),
                        originPlanetId = "planet_vega_1",
                        attackerLeaderId = "ai_nyx"
                    )
                )
            )
        }

        val encoded = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(rich)
        val roundTripped = LocalAuthoritativeServer.DEFAULT_JSON.decodeFromString<GameState>(encoded)
        assertEquals(2, roundTripped.saveSchemaVersion)
        assertTrue(FlagshipConditions.of(roundTripped.player, "planet_helios", carrierMk1).avoidCombat)
        assertEquals(baseNow + 8 * hourMs, roundTripped.player.postAssaultShieldUntilMs)
        assertTrue(roundTripped.activeRaids.first().isCaptureAssault)

        val v71bKeys = setOf(
            "avoidCombat",
            "postAssaultShieldUntilMs",
            "isCaptureAssault",
            "attackerShips",
            "attackerTroops",
            "originPlanetId",
            "attackerLeaderId",
            "worldDifficulty",
            "captureMinPlayerColonies",
            "captureMinPlayerHq",
            "captureAssaultLeadMinMs",
            "captureAssaultLeadMaxMs",
            "postAssaultShieldMinMs",
            "postAssaultShieldMaxMs",
            "maxOfflinePlannedAttacks",
            "aiRaids",
            "coloniesLost",
            "lostColonyNames",
            "raidHighlights",
            "escorts"
        )
        fun strip(el: JsonElement): JsonElement = when (el) {
            is JsonObject -> JsonObject(el.filterKeys { it !in v71bKeys }.mapValues { (_, v) -> strip(v) })
            is JsonArray -> JsonArray(el.map { strip(it) })
            else -> el
        }
        val legacyJson = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(
            strip(LocalAuthoritativeServer.DEFAULT_JSON.parseToJsonElement(encoded))
        )
        val decodedLegacy = LocalAuthoritativeServer.DEFAULT_JSON.decodeFromString<GameState>(legacyJson)
        assertEquals(2, decodedLegacy.saveSchemaVersion)
        assertFalse(FlagshipConditions.of(decodedLegacy.player, "planet_helios", carrierMk1).avoidCombat)
        assertEquals(0L, decodedLegacy.player.postAssaultShieldUntilMs)
        assertFalse(decodedLegacy.activeRaids.first().isCaptureAssault)
    }
}
