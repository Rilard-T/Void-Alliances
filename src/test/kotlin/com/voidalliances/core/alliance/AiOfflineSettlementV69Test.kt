package com.voidalliances.core.alliance

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.AiSkirmish
import com.voidalliances.core.model.AiSkirmishKind
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.raid.RaidAttackerKind
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AiOfflineSettlementV69Test {

    private val baseNow = 1_700_000_000_000L
    private val hourMs = 3_600_000L
    private val pulseMs = BalanceConfig.AiEmpireRules().pulseIntervalMs

    @Test
    fun `offline 24h runs at most 2 growth rounds, 1 AI-vs-AI capture, protects SOL and resolves due outer AI raids honestly`() {
        val base = GameStateSeed.newGame(baseNow)
        val attacker = base.alliances.first { it.id == "alliance_vespera" }
        val defender = base.alliances.first { it.id == "alliance_aegis" }
        val defTargets = base.planets
            .filter { it.ownerId != null && defender.contains(it.ownerId) && it.capitalFaction == null }
            .take(2)
        val origin = base.planets.first { it.ownerId == attacker.leaderId }

        val weakTargetsById = defTargets.associate { target ->
            target.id to target.copy(
                garrison = mapOf(TroopType.INFANTRY to 2),
                stationedFleet = emptyMap()
            )
        }
        val twoSkirmishes = defTargets.mapIndexed { idx, target ->
            AiSkirmish(
                id = "off_sk_$idx",
                kind = AiSkirmishKind.BORDER_RAID,
                attackerAllianceId = attacker.id,
                attackerLeaderId = attacker.leaderId,
                defenderOwnerId = target.ownerId!!,
                originPlanetId = origin.id,
                targetPlanetId = target.id,
                fromSystemId = origin.systemId,
                toSystemId = target.systemId,
                attackerShips = mapOf(ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 4),
                departedAtMs = baseNow,
                resolvesAtMs = baseNow + pulseMs
            )
        }
        // Налёт на SOL всегда игнорируется (SOL неприкосновенна), а налёт на внешнюю колонию
        // честно долетает в офлайне и создаёт BattleReport (V71b).
        val solRaid = ActiveRaid(
            id = "pending_sol_raid",
            targetPlanetId = "planet_helios",
            targetSystemId = "system_sol",
            arrivesAt = baseNow + pulseMs,
            raidPower = 150,
            attackerKind = RaidAttackerKind.AI_ALLIANCE,
            attackerAllianceId = attacker.id,
            attackerLabel = "АЛЬЯНС VESP"
        )
        val outerColony = base.planets.first { it.systemId != "system_sol" && it.isColonizable && it.ownerId == null }
            .copy(
                ownerId = base.player.id,
                slots = listOf(BuildingSlot(0, BuildingType.HQ, 2)),
                garrison = mapOf(TroopType.INFANTRY to 2),
                resources = com.voidalliances.core.model.Resources(
                    metal = 5_000.0,
                    gas = 3_000.0,
                    crystals = 1_000.0,
                    serverTimestamp = baseNow
                )
            )
        val outerRaid = ActiveRaid(
            id = "pending_outer_ai_raid",
            targetPlanetId = outerColony.id,
            targetSystemId = outerColony.systemId,
            arrivesAt = baseNow + pulseMs,
            raidPower = 180,
            attackerKind = RaidAttackerKind.AI_ALLIANCE,
            attackerAllianceId = attacker.id,
            attackerLabel = "АЛЬЯНС VESP"
        )
        val beforeOffline = base.copy(
            player = base.player.copy(createdAt = baseNow - 48 * hourMs),
            planets = base.planets.map { p ->
                when (p.id) {
                    "planet_helios" -> p.copy(slots = p.slots.map { if (it.type == BuildingType.HQ) it.copy(level = 4) else it })
                    outerColony.id -> outerColony
                    else -> weakTargetsById[p.id] ?: p
                }
            },
            alliances = base.alliances.map {
                if (it.id == attacker.id) it.copy(aiBorderTension = 95) else it
            },
            aiSkirmishes = twoSkirmishes,
            activeRaids = listOf(solRaid, outerRaid)
        )

        val after24h = AiEmpireExpansion.settleOffline(beforeOffline, baseNow + 24 * hourMs)

        // SOL неприкосновенна: ресурсы на planet_helios не пострадали.
        assertEquals(
            beforeOffline.planet("planet_helios")!!.resources,
            after24h.planet("planet_helios")!!.resources,
            "SOL неприкосновенна даже в офлайне"
        )
        // Внешний AI-налёт НЕ отменён, а честно долетел и оставил BattleReport.
        assertTrue(after24h.activeRaids.none { it.id == outerRaid.id })
        assertTrue(after24h.battleReports.isNotEmpty(), "Честный офлайн-налёт ИИ обязан создать BattleReport")
        assertTrue(
            after24h.planet(outerColony.id)!!.resources.metal < outerColony.resources.metal,
            "Прорванный офлайн AI-налёт должен списать часть склада внешней колонии"
        )

        // Максимум 1 захват из 2 стычек за всю офлайн-сессию.
        val capturedCount = defTargets.count { after24h.planet(it.id)!!.ownerId == attacker.leaderId }
        assertTrue(capturedCount <= 1, "За офлайн-сессию разрешён максимум 1 захват, получено: $capturedCount")

        // Рост ограничен maxOfflinePulses (<= 2 раунда * growthStepsMax = <= 4 шага на альянс).
        val xylr = beforeOffline.alliances.first { it.id == "alliance_xylar" }
        val xylrHqDelta = after24h.planets
            .filter { it.ownerId != null && xylr.contains(it.ownerId) }
            .sumOf { it.hqLevel } -
            beforeOffline.planets
                .filter { it.ownerId != null && xylr.contains(it.ownerId) }
                .sumOf { it.hqLevel }
        assertTrue(xylrHqDelta <= 4, "Офлайн-рост должен быть ограничен 2 раундами: delta=$xylrHqDelta")
    }

    @Test
    fun `non-pulse second ticks return exact same GameState reference without copying`() {
        val state = GameStateSeed.newGame(baseNow)
        for (sec in 1..999) {
            val next = AiEmpireExpansion.tick(state, baseNow + sec * 1_000L)
            assertSame(state, next, "На секундном тике $sec AiEmpireExpansion.tick обязан возвращать тот же объект ===")
        }
    }

    @Test
    fun `empty pulse does not trigger immediate disk persist within throttle window`() = runTest {
        val tmp = File.createTempFile("v69a_persist_", ".json")
        tmp.deleteOnExit()
        var clockMs = baseNow
        // Удаляем ИИ-альянсы или замораживаем их изменения, чтобы пульс менял только lastAiEmpireTickAt.
        val seed = GameStateSeed.newGame(baseNow).let { s ->
            val maxedPlanets = s.planets.map { p ->
                if (p.ownerId != null && p.ownerId != s.player.id && p.isColonizable) {
                    p.copy(
                        slots = listOf(
                            BuildingSlot(0, BuildingType.HQ, 3),
                            BuildingSlot(1, BuildingType.METAL_MINE, 2),
                            BuildingSlot(2, BuildingType.STORAGE, 2),
                            BuildingSlot(BuildingSlot.ORBITAL_SLOT_ID, BuildingType.ORBITAL_DEFENSE, 2)
                        ),
                        garrison = mapOf(TroopType.INFANTRY to 20, TroopType.MECH to 2),
                        stationedFleet = mapOf(
                            ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 4,
                            ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
                            ShipType(ShipClass.BOMBER, ShipTier.MK1) to 1
                        )
                    )
                } else p
            }
            s.copy(
                planets = maxedPlanets,
                lastAiEmpireTickAt = baseNow - pulseMs + 2_000L,
                lastPassiveEventAt = baseNow,
                balanceConfig = s.balanceConfig.copy(
                    events = s.balanceConfig.events.copy(passiveChance = 0.0),
                    allianceAi = s.balanceConfig.allianceAi.copy(applicationChance = 0.0, chatChance = 0.0),
                    aiEmpire = s.balanceConfig.aiEmpire.copy(skirmishChance = 0.0)
                )
            )
        }
        val server = LocalAuthoritativeServer(
            storageFile = tmp,
            clock = { clockMs },
            seed = seed,
            balanceConfig = seed.balanceConfig
        )
        // Первый 1-секундный тик стабилизирует первичные пиратские цитадели (вне пульса ИИ).
        clockMs += 1_000L
        server.getPlayerState()
        server.flushPersist()
        val initialText = tmp.readText()
        val initialTimestamp = server.getPlayerState().lastAiEmpireTickAt

        // Сдвигаем на 2 секунды (< 15с троттлинга persist): пульс срабатывает, но планеты/события не меняются.
        clockMs += 2_000L
        val afterEmptyPulse = server.getPlayerState()
        assertTrue(afterEmptyPulse.lastAiEmpireTickAt > initialTimestamp, "Пульс должен обновить lastAiEmpireTickAt")
        assertEquals(initialText, tmp.readText(), "Пустой пульс (только lastAiEmpireTickAt) не должен вызывать немедленный persist")
    }

    @Test
    fun `save schemaVersion stays 2 and legacy saves deserialize cleanly without backfill`() {
        assertEquals(2, GameState.CURRENT_SAVE_SCHEMA_VERSION)
        val fresh = GameStateSeed.newGame(baseNow).copy(
            aiSkirmishes = listOf(
                AiSkirmish(
                    id = "sk_rt",
                    kind = AiSkirmishKind.RELAY_CONTEST,
                    attackerAllianceId = "alliance_vespera",
                    attackerLeaderId = "ai_nyx",
                    defenderOwnerId = "ai_iris",
                    originPlanetId = "p1",
                    targetPlanetId = "p2",
                    fromSystemId = "s1",
                    toSystemId = "s2",
                    attackerShips = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2),
                    departedAtMs = baseNow,
                    resolvesAtMs = baseNow + pulseMs
                )
            ),
            activeRaids = listOf(
                ActiveRaid(
                    id = "raid_rt",
                    targetPlanetId = "p_out",
                    targetSystemId = "s_out",
                    arrivesAt = baseNow + pulseMs,
                    raidPower = 90,
                    attackerKind = RaidAttackerKind.AI_ALLIANCE,
                    attackerAllianceId = "alliance_vespera",
                    attackerLabel = "АЛЬЯНС VESP"
                )
            ),
            lastAiPlayerRaidAt = baseNow
        )

        val encoded = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(fresh)
        val decoded = LocalAuthoritativeServer.DEFAULT_JSON.decodeFromString<GameState>(encoded)
        assertEquals(fresh.aiWorldStartedAt, decoded.aiWorldStartedAt)
        assertEquals(fresh.aiSkirmishes, decoded.aiSkirmishes)
        assertEquals(fresh.activeRaids, decoded.activeRaids)
        assertEquals(fresh.lastAiPlayerRaidAt, decoded.lastAiPlayerRaidAt)
        assertEquals(2, decoded.saveSchemaVersion)

        // Старый сейв без новых полей: десериализуется с дефолтами и инициализируется без backfill.
        val stripKeys = setOf(
            "aiWorldStartedAt",
            "aiSkirmishes",
            "lastAiPlayerRaidAt",
            "aiBorderTension",
            "aiLastRaidAtMs",
            "aiLastCaptureAtMs",
            "attackerKind",
            "attackerAllianceId",
            "attackerLabel"
        )
        fun strip(el: JsonElement): JsonElement = when (el) {
            is JsonObject -> JsonObject(el.filterKeys { it !in stripKeys }.mapValues { (_, v) -> strip(v) })
            is JsonArray -> JsonArray(el.map { strip(it) })
            else -> el
        }
        val legacyJson = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(
            strip(LocalAuthoritativeServer.DEFAULT_JSON.parseToJsonElement(encoded))
        )
        val legacy = LocalAuthoritativeServer.DEFAULT_JSON.decodeFromString<GameState>(legacyJson)
        assertEquals(0L, legacy.aiWorldStartedAt)
        val initialized = AiEmpireExpansion.tick(legacy, baseNow + 10 * hourMs)
        assertEquals(baseNow + 10 * hourMs, initialized.aiWorldStartedAt)
        assertEquals(baseNow + 10 * hourMs, initialized.lastAiEmpireTickAt)
        assertEquals(legacy.planets, initialized.planets, "Инициализация старого сейва не должна делать backfill")
    }
}
