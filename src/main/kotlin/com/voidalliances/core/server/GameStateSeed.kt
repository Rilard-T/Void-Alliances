package com.voidalliances.core.server

import com.voidalliances.core.alliance.AllianceAi
import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.economy.DailyContracts
import com.voidalliances.core.economy.EventSpawnRules
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GalaxyRules
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlanetSize
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ResourceBonus
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.tutorial.PrologueProgress
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Стартовое состояние локального сервера.
 *
 * [V66a-1] Большая Галактика на 24 системы с гиперсетью и 2–3 чокпоинтами,
 * смешанные ИИ-альянсы из 6 ботов-командующих, пиратский фронтир строго вне
 * альянсов, газовые гиганты по GOFA-модели и чистый старт по версии схемы.
 */
object GameStateSeed {

    private const val HOUR_MS = 3_600_000L
    private const val MINUTE_MS = 60_000L

    /** Смешанные ИИ-альянсы: лидер и союзник разных видов (Виды != команды). */
    private val AI_ALLIANCES: List<AllianceSeed> = listOf(
        AllianceSeed(
            id = "alliance_vespera",
            name = "Vespera Compact",
            tag = "VESP",
            leaderId = "ai_nyx",
            memberIds = listOf("ai_nyx", "ai_brann")
        ),
        AllianceSeed(
            id = "alliance_aegis",
            name = "Aegis Accord",
            tag = "AEGS",
            leaderId = "ai_iris",
            memberIds = listOf("ai_iris", "ai_krios")
        ),
        AllianceSeed(
            id = "alliance_xylar",
            name = "Xylar Vanguard",
            tag = "XYLR",
            leaderId = "ai_mimir",
            memberIds = listOf("ai_mimir", "ai_sable")
        )
    )

    private data class AllianceSeed(
        val id: String,
        val name: String,
        val tag: String,
        val leaderId: String,
        val memberIds: List<String>
    )

    fun newGame(now: Long): GameState {
        val player = PlayerProfile(
            id = "player_local",
            nickname = "Commander",
            allianceTag = "VOID",
            faction = Faction.VESPERA,
            voidCores = 250L,
            stellarCredits = 1_200L,
            createdAt = now
        )

        // Соперник нужен, чтобы правило протектората было видно локально:
        // у него есть планета с HQ уровня 1, которую нельзя атаковать.
        val rival = PlayerProfile(
            id = "player_rival",
            nickname = "Warden Kael",
            allianceTag = "HEX",
            faction = Faction.AEGIS,
            voidCores = 120L,
            stellarCredits = 400L,
            createdAt = now
        )

        val home = Planet(
            id = "planet_helios",
            systemId = "system_sol",
            ownerId = player.id,
            name = "Helios Prime",
            biome = Biome.TERRAN,
            orbit = 2,
            planetSize = PlanetSize.LARGE,
            capitalFaction = Faction.VESPERA,
            resourceBonus = ResourceBonus(metalPercent = 0.04, gasPercent = 0.02, crystalsPercent = 0.01),
            resources = Resources(
                metal = 5_000.0,
                gas = 2_500.0,
                crystals = 600.0,
                serverTimestamp = now
            ),
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 2),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 2),
                BuildingSlot(slotId = 2, type = BuildingType.GAS_EXTRACTOR, level = 1),
                BuildingSlot(slotId = 3, type = BuildingType.CRYSTAL_SYNTHESIZER, level = 1),
                BuildingSlot(slotId = 4, type = BuildingType.STORAGE, level = 1),
                BuildingSlot(slotId = 5, type = BuildingType.SHIPYARD, level = 1),
                BuildingSlot(slotId = 6, type = BuildingType.BARRACKS, level = 1),
                BuildingSlot(slotId = 7),
                BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID)
            ),
            garrison = mapOf(TroopType.INFANTRY to 40, TroopType.MECH to 6),
            stationedFleet = mapOf(
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 4,
                ShipType(ShipClass.FIGHTER, ShipTier.MK1) to 2,
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
                ShipType(ShipClass.CARGO, ShipTier.MK1) to 1
            )
        )

        // Сосед по системе под протекторатом: HQ 1 (< 3), PvP-атака запрещена.
        val rivalColony = Planet(
            id = "planet_vesta",
            systemId = "system_sol",
            ownerId = rival.id,
            name = "Vesta Outpost",
            biome = Biome.VOLCANIC,
            orbit = 5,
            planetSize = PlanetSize.SMALL,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 1)
            ),
            garrison = mapOf(TroopType.INFANTRY to 8),
            stationedFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2),
            resources = Resources(metal = 900.0, gas = 400.0, crystals = 60.0, serverTimestamp = now)
        )

        val solFrontier = listOf(
            Planet(
                id = "planet_sol_horizon",
                systemId = "system_sol",
                ownerId = null,
                name = "Horizon Gate",
                biome = Biome.DESERT,
                orbit = 3,
                planetSize = PlanetSize.MEDIUM,
                resourceBonus = ResourceBonus(metalPercent = 0.05, gasPercent = 0.0, crystalsPercent = 0.10),
                resources = Resources(metal = 520.0, gas = 240.0, crystals = 90.0, serverTimestamp = now)
            ),
            Planet(
                id = "planet_sol_umbra",
                systemId = "system_sol",
                ownerId = "npc_sol_umbra",
                name = "Umbra Reach",
                biome = Biome.BARREN,
                orbit = 7,
                planetSize = PlanetSize.LARGE,
                resources = Resources(metal = 700.0, gas = 320.0, crystals = 140.0, serverTimestamp = now),
                garrison = mapOf(TroopType.INFANTRY to 6),
                stationedFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
            )
        )

        val galaxy = GalaxyGenerator.generate(AllianceAi.DEFAULT_SEED)
        val systemsById = galaxy.systems.associateBy { it.id }

        // Нейтральная цель для проверки полётов/захвата.
        val neutralOutpost = Planet(
            id = "planet_kepler",
            systemId = "system_kepler",
            ownerId = "npc_kepler",
            name = "Kepler Drift",
            biome = Biome.ICE,
            orbit = 3,
            planetSize = PlanetSize.MEDIUM,
            resourceBonus = ResourceBonus(metalPercent = 0.0, gasPercent = 0.15, crystalsPercent = 0.10),
            resources = Resources(metal = 400.0, gas = 300.0, crystals = 80.0, serverTimestamp = now),
            slots = emptyList()
        )

        val keplerPlanets = listOf(neutralOutpost) + generateSystemPlanets(
            systemId = "system_kepler",
            systemName = "Kepler Reach",
            starClass = systemsById.getValue("system_kepler").starClass,
            planetCount = 4,
            orbits = listOf(1, 2, 4, 5),
            seed = 5_117,
            now = now,
            valueTier = 1.0
        )

        val vegaPlanets = generateSystemPlanets(
            systemId = "system_vega",
            systemName = "Vega Drift",
            starClass = systemsById.getValue("system_vega").starClass,
            planetCount = 4,
            seed = 7_301,
            now = now,
            valueTier = 1.0,
            ensureGasGiant = true
        )
        val orionPlanets = generateSystemPlanets(
            systemId = "system_orion",
            systemName = "Orion Spur",
            starClass = systemsById.getValue("system_orion").starClass,
            planetCount = 5,
            seed = 9_133,
            now = now,
            valueTier = 1.0,
            ensureGasGiant = true
        )

        // Фронтир: 20 детерминированных систем (обычные по 3–5 планет, пульсары — 2–3 выжженных обломка).
        val coreSystemIds = setOf("system_sol", "system_kepler", "system_vega", "system_orion")
        val frontierSystems = galaxy.systems.filter { it.id !in coreSystemIds }
        val frontierPlanets = frontierSystems.flatMapIndexed { index, system ->
            val distance = hypot(system.x, system.y)
            val tier = when {
                distance <= 32.0 -> 1.15
                distance <= 48.0 -> 1.35
                else -> 1.6
            }
            val isPulsar = system.starClass == StarClass.PULSAR
            val count = if (isPulsar) 2 + (index % 2) else 3 + ((index * 7 + 3) % 3)
            val orbits = if (isPulsar) {
                if (count == 2) listOf(3, 6) else listOf(2, 4, 6)
            } else {
                null
            }
            generateSystemPlanets(
                systemId = system.id,
                systemName = system.name,
                starClass = system.starClass,
                planetCount = count,
                seed = 11_000 + index * 97,
                now = now,
                valueTier = tier,
                ensureGasGiant = !isPulsar && (index % 2 == 0 || GalaxyGenerator.isPirateFrontier(system.id)),
                orbits = orbits
            )
        }

        val allGeneratedPlanets = keplerPlanets + vegaPlanets + orionPlanets + frontierPlanets

        // Смешанные ИИ-альянсы и 6 именованных ботов-командующих.
        val alliances = AI_ALLIANCES.mapIndexed { index, seedAlliance ->
            seedAiAlliance(
                id = seedAlliance.id,
                name = seedAlliance.name,
                tag = seedAlliance.tag,
                createdAt = now - (45 - index * 10) * MINUTE_MS,
                leaderId = seedAlliance.leaderId,
                memberIds = seedAlliance.memberIds
            )
        }
        val aiBotIds = AI_ALLIANCES.flatMap { it.memberIds }.distinct()
        val aiProfiles = aiBotIds.mapNotNull { botId ->
            val persona = AllianceAi.PERSONAS.firstOrNull { it.id == botId } ?: return@mapNotNull null
            PlayerProfile(
                id = persona.id,
                nickname = persona.nickname,
                faction = persona.faction,
                createdAt = now - 2 * HOUR_MS,
                isAi = true
            )
        }

        // Кластеры систем под контролем смешанных ИИ-альянсов.
        val clusterPlanets = assignAiClusters(allGeneratedPlanets, now)
        // Пиратский фронтир: заставы и патрули вне альянсов.
        val planetList = (listOf(home, rivalColony) + solFrontier + clusterPlanets)
            .map { planet ->
                if (planet.systemId in GalaxyGenerator.PIRATE_FRONTIER_SYSTEM_IDS && planet.isColonizable) {
                    applyPirateFrontier(planet, now)
                } else {
                    planet
                }
            }

        // Газовые аномалии рядом с газовыми гигантами (GOFA-модель).
        val gasAnomalies = buildGasAnomalies(systemsById, planetList, now)
        // [V66c] Рейдовые боевые и кристаллические аномалии в системах пульсаров.
        val pulsarAnomalies = buildPulsarRaidAnomalies(galaxy.systems, planetList, now)

        val baseAnomalies = listOf(
            SpaceAnomaly(
                id = "anomaly_sol_patrol",
                systemId = "system_sol",
                type = AnomalyType.DERELICT_CRUISER,
                expiresAt = now + 8 * HOUR_MS,
                guardFleet = SpaceAnomaly.PvEPresets.DERELICT_SOL_GUARD,
                guardFaction = Faction.XYLAR,
                rewardResources = Resources(metal = 650.0, gas = 300.0, crystals = 75.0),
                guaranteedVoidCores = 5L,
                guardDefenseMultiplier = SpaceAnomaly.PvEPresets.DERELICT_SOL_DEFENSE_MULT
            ),
            SpaceAnomaly(
                id = "anomaly_pirates",
                systemId = "system_kepler",
                type = AnomalyType.PIRATE_AMBUSH,
                expiresAt = now + 6 * HOUR_MS,
                guardFleet = SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_GUARD,
                guardFaction = Faction.XYLAR,
                rewardResources = Resources(metal = 1_800.0, gas = 800.0, crystals = 180.0),
                guaranteedVoidCores = 15L,
                guardDefenseMultiplier = SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_DEFENSE_MULT
            ),
            SpaceAnomaly(
                id = "anomaly_derelict",
                systemId = "system_kepler",
                type = AnomalyType.DERELICT_CRUISER,
                expiresAt = now + 4 * HOUR_MS,
                guardFleet = SpaceAnomaly.PvEPresets.DERELICT_CRUISER_GUARD,
                guardFaction = Faction.AEGIS,
                rewardResources = Resources(metal = 900.0, gas = 450.0, crystals = 120.0),
                guaranteedVoidCores = 10L,
                cosmeticDropChance = 0.4,
                cosmeticDropPool = listOf("skin_concordat_pearl", "trail_void_ribbon"),
                guardDefenseMultiplier = SpaceAnomaly.PvEPresets.DERELICT_CRUISER_DEFENSE_MULT
            ),
            SpaceAnomaly(
                id = "anomaly_cache",
                systemId = "system_kepler",
                type = AnomalyType.ASTEROID_CACHE,
                expiresAt = now + 2 * HOUR_MS,
                rewardResources = Resources(metal = 2_500.0, gas = 1_200.0, crystals = 400.0),
                guaranteedVoidCores = 8L
            )
        )

        return GameState(
            player = player,
            planets = planetList,
            fleets = emptyList(),
            ownedCosmetics = emptySet(),
            serverTimestamp = now,
            systems = galaxy.systems,
            hyperlanes = galaxy.hyperlanes,
            otherPlayers = listOf(rival) + aiProfiles,
            alliances = alliances,
            worldSeed = AllianceAi.DEFAULT_SEED,
            contracts = Contracts.initial(AllianceAi.DEFAULT_SEED, now, hqLevel = home.hqLevel),
            prologue = PrologueProgress(startedAt = now),
            profileInitialized = false,
            anomalies = baseAnomalies + gasAnomalies + pulsarAnomalies,
            saveSchemaVersion = GameState.CURRENT_SAVE_SCHEMA_VERSION,
            lastAiEmpireTickAt = now
        ).let { seeded ->
            seeded.copy(
                dailyContractBoard = DailyContracts.ensureCurrentDay(seeded, now),
                contracts = Contracts.initial(
                    seed = AllianceAi.DEFAULT_SEED,
                    now = now,
                    hqLevel = home.hqLevel,
                    hourlyIncome = DailyContracts.empireHourlyIncome(seeded, seeded.balanceConfig)
                )
            )
        }
    }

    /** Назначает планеты кластеров смешанным ИИ-альянсам (1 база на систему). */
    private fun assignAiClusters(planets: List<Planet>, now: Long): List<Planet> {
        val clusters = GalaxyGenerator.aiClusterSystems()
        val ownerBySystem = mutableMapOf<String, String>()
        val capitalByAlliance = mutableMapOf<String, Boolean>()
        clusters.forEach { (allianceId, systemIds) ->
            val alliance = AI_ALLIANCES.firstOrNull { it.id == allianceId }
            if (alliance != null) {
                systemIds.forEachIndexed { index, systemId ->
                    ownerBySystem[systemId] = alliance.memberIds[index % alliance.memberIds.size]
                }
            }
        }
        // Оставляем по одной свободной твёрдой планете в каждом кластере —
        // их ИИ-альянсы осторожно занимают в своём тике экспансии.
        val neutralTargets = ownerBySystem.keys.flatMap { systemId ->
            planets
                .filter { it.systemId == systemId && it.isColonizable && it.id != "planet_kepler" }
                .sortedWith(compareBy({ it.orbit }, { it.id }))
                .drop(1)
                .take(1)
                .map { it.id }
        }.toSet()
        return planets.map { planet ->
            if (planet.id in neutralTargets) {
                return@map planet.copy(
                    ownerId = null,
                    slots = emptyList(),
                    garrison = emptyMap(),
                    stationedFleet = emptyMap()
                )
            }
            val ownerId = ownerBySystem[planet.systemId] ?: return@map planet
            if (!planet.isColonizable || planet.ownerId == "player_local") return@map planet
            // Планета planet_kepler остаётся нейтральной NPC-целью для квестов/атак.
            if (planet.id == "planet_kepler") return@map planet
            val alliance = AI_ALLIANCES.firstOrNull { ownerId in it.memberIds }
            val faction = AllianceAi.PERSONAS.firstOrNull { it.id == ownerId }?.faction ?: Faction.AEGIS
            val isCapital = alliance != null && !capitalByAlliance.getOrDefault(alliance.id, false) &&
                ownerId == alliance.leaderId
            if (isCapital) capitalByAlliance[alliance.id] = true
            val hqLevel = if (isCapital) 2 else 1
            planet.copy(
                ownerId = ownerId,
                capitalFaction = if (isCapital) faction else null,
                slots = listOf(
                    BuildingSlot(slotId = 0, type = BuildingType.HQ, level = hqLevel),
                    BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 1),
                    BuildingSlot(slotId = 2, type = BuildingType.STORAGE, level = 1),
                    BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID)
                ),
                garrison = mapOf(TroopType.INFANTRY to if (isCapital) 14 else 8),
                stationedFleet = mapOf(
                    ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to if (isCapital) 3 else 1
                ),
                resources = Resources(
                    metal = 1_200.0 + hqLevel * 300.0,
                    gas = 700.0,
                    crystals = 220.0,
                    serverTimestamp = now
                )
            )
        }
    }

    private fun applyPirateFrontier(planet: Planet, now: Long): Planet {
        if (!planet.isColonizable) return planet.copy(ownerId = null)
        return planet.copy(
            ownerId = SpaceAnomaly.PIRATE_OWNER_ID,
            capitalFaction = null,
            slots = listOf(
                BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 1)
            ),
            garrison = mapOf(TroopType.INFANTRY to 12),
            stationedFleet = mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 2),
            resources = Resources(metal = 1_500.0, gas = 900.0, crystals = 260.0, serverTimestamp = now)
        )
    }

    /** Детерминированные богатые газовые аномалии рядом с газовыми гигантами. */
    private fun buildGasAnomalies(
        systemsById: Map<String, StarSystem>,
        planets: List<Planet>,
        now: Long
    ): List<SpaceAnomaly> {
        val gasGiantSystems = planets
            .filter { it.biome == Biome.GAS_GIANT }
            .map { it.systemId }
            .distinct()
            .sorted()
            .filter { it != "system_sol" && it != "system_kepler" }
            .take(4)
        return gasGiantSystems.mapIndexed { index, systemId ->
            val system = systemsById[systemId]
            val spot = EventSpawnRules.pickSpot(
                systemId = systemId,
                planets = planets,
                anomalies = emptyList(),
                now = now,
                seed = 77_000L + index * 131L
            )
            val starClass = system?.starClass ?: StarClass.G
            SpaceAnomaly(
                id = "anomaly_gas_${systemId.removePrefix("system_")}",
                systemId = systemId,
                type = AnomalyType.GAS_ANOMALY,
                expiresAt = now + 12 * HOUR_MS,
                rewardResources = EventSpawnRules.gasAnomalyReward(),
                guaranteedVoidCores = 6L,
                riskLevel = 1,
                orbit = spot?.orbit ?: 2,
                angleRad = spot?.angleRad ?: 1.2,
                orbitRadius = spot?.orbitRadius ?: 0.0
            )
        }.also {
            // starClass в аномалии не хранится: таблица Варианта A применяется
            // при спавне, а этот список детерминирован фактом наличия гиганта.
            check(it.size <= gasGiantSystems.size)
        }
    }

    /** [V66c] Детерминированные ценные боевые/кристаллические аномалии в рейдовых зонах пульсаров. */
    private fun buildPulsarRaidAnomalies(
        systems: List<StarSystem>,
        planets: List<Planet>,
        now: Long
    ): List<SpaceAnomaly> {
        val pulsarSystems = systems.filter { it.starClass == StarClass.PULSAR }.sortedBy { it.id }
        return pulsarSystems.mapIndexed { index, system ->
            val spot = EventSpawnRules.pickSpot(
                systemId = system.id,
                planets = planets,
                anomalies = emptyList(),
                now = now,
                seed = 88_000L + index * 173L
            )
            val isCitadel = system.checkpoint == HyperCheckpoint.PIRATE_CITADEL
            val type = if (isCitadel) AnomalyType.PIRATE_AMBUSH else AnomalyType.DERELICT_CRUISER
            SpaceAnomaly(
                id = "anomaly_pulsar_${system.id.removePrefix("system_")}",
                systemId = system.id,
                type = type,
                expiresAt = now + 12 * HOUR_MS,
                guardFleet = if (isCitadel) {
                    SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_GUARD
                } else {
                    SpaceAnomaly.PvEPresets.DERELICT_CRUISER_GUARD
                },
                guardFaction = Faction.XYLAR,
                rewardResources = Resources(
                    metal = if (isCitadel) 2_600.0 else 1_900.0,
                    gas = if (isCitadel) 1_100.0 else 850.0,
                    crystals = if (isCitadel) 650.0 else 520.0
                ),
                guaranteedVoidCores = if (isCitadel) 22L else 16L,
                cosmeticDropChance = 0.45,
                cosmeticDropPool = listOf("skin_concordat_pearl", "trail_void_ribbon"),
                riskLevel = if (isCitadel) 3 else 2,
                orbit = spot?.orbit ?: 3,
                angleRad = spot?.angleRad ?: 0.9,
                orbitRadius = spot?.orbitRadius ?: 0.0,
                guardDefenseMultiplier = if (isCitadel) {
                    SpaceAnomaly.PvEPresets.PIRATE_AMBUSH_DEFENSE_MULT
                } else {
                    SpaceAnomaly.PvEPresets.DERELICT_CRUISER_DEFENSE_MULT
                }
            )
        }
    }

    /** Детерминированный ИИ-альянс: лидер и участники из пула [AllianceAi.PERSONAS]. */
    private fun seedAiAlliance(
        id: String,
        name: String,
        tag: String,
        createdAt: Long,
        leaderId: String,
        memberIds: List<String>
    ): Alliance {
        val members = memberIds.mapNotNull { memberId ->
            val persona = AllianceAi.PERSONAS.firstOrNull { it.id == memberId } ?: return@mapNotNull null
            AllianceMember(
                playerId = persona.id,
                nickname = persona.nickname,
                faction = persona.faction,
                role = if (memberId == leaderId) AllianceRole.LEADER else AllianceRole.MEMBER,
                joinedAt = createdAt,
                ai = true
            )
        }
        return Alliance(
            id = id,
            name = name,
            tag = tag,
            leaderId = leaderId,
            members = members,
            createdAt = createdAt
        )
    }

    private fun planetBaseName(systemId: String, systemName: String?): String {
        val source = systemName?.trim().orEmpty().ifEmpty {
            systemId.removePrefix("system_").replace('_', ' ').trim()
        }
        val first = source.split(Regex("\\s+")).firstOrNull { it.isNotBlank() } ?: "System"
        return first.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
    }

    /**
     * Детерминированная генерация планет системы.
     *
     * [V66a-1]: биомы выбираются по таблице [StarClass] (Вариант A — только
     * распределение биомов, без боевых/экономических штрафов); ценность растёт
     * с [valueTier] к фронтиру; газовые гиганты (GOFA) всегда нейтральны и не
     * имеют гарнизона/флота/владельца.
     */
    internal fun generateSystemPlanets(
        systemId: String,
        planetCount: Int,
        seed: Int,
        now: Long,
        systemName: String? = null,
        starClass: StarClass = StarClass.G,
        valueTier: Double = 1.0,
        ensureGasGiant: Boolean = false,
        orbits: List<Int>? = null
    ): List<Planet> {
        val orbitList = orbits ?: (1..planetCount).toList()
        require(orbitList.isNotEmpty() && orbitList.size <= 9) { "Список орбит должен быть 1..9" }
        val rng = Random(seed)
        val short = systemId.removePrefix("system_")
        val baseName = planetBaseName(systemId, systemName)
        val isPulsarSystem = starClass == StarClass.PULSAR
        val gasIndex = if (ensureGasGiant && !isPulsarSystem) orbitList.indices.firstOrNull { it == orbitList.size / 2 } else null
        val totalBiomeWeight = GalaxyRules.biomeTotalWeight(starClass)
        return orbitList.mapIndexed { index, orbit ->
            val rolledBiome = GalaxyRules.pickBiome(starClass, rng.nextInt(totalBiomeWeight))
            val biome = if (index == gasIndex) Biome.GAS_GIANT else rolledBiome
            val isGasGiant = biome == Biome.GAS_GIANT
            val uninhabitable = isGasGiant || isPulsarSystem
            val guarded = !uninhabitable && rng.nextFloat() < 0.5f
            val bonusScale = 0.8 + 0.35 * valueTier
            Planet(
                id = "planet_${short}_$orbit",
                systemId = systemId,
                ownerId = if (uninhabitable) null else if (guarded) "npc_${short}_$orbit" else null,
                name = "$baseName $orbit",
                biome = biome,
                orbit = orbit,
                planetSize = when {
                    isPulsarSystem -> PlanetSize.SMALL
                    index <= 1 -> PlanetSize.SMALL
                    index <= 3 -> PlanetSize.MEDIUM
                    else -> PlanetSize.LARGE
                },
                resourceBonus = if (uninhabitable) ResourceBonus() else ResourceBonus(
                    metalPercent = (rng.nextInt(0, 16) / 100.0) * bonusScale,
                    gasPercent = (rng.nextInt(0, 16) / 100.0) * bonusScale,
                    crystalsPercent = (rng.nextInt(0, 16) / 100.0) * bonusScale
                ),
                resources = if (uninhabitable) {
                    Resources(serverTimestamp = now)
                } else Resources(
                    metal = (300.0 + rng.nextInt(0, 500)) * valueTier,
                    gas = (150.0 + rng.nextInt(0, 300)) * valueTier,
                    crystals = (40.0 + rng.nextInt(0, 160)) * valueTier,
                    serverTimestamp = now
                ),
                slots = if (guarded) {
                    listOf(
                        BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1),
                        BuildingSlot(slotId = 1, type = BuildingType.METAL_MINE, level = 1)
                    )
                } else {
                    emptyList()
                },
                garrison = if (guarded) mapOf(TroopType.INFANTRY to 4 + rng.nextInt(0, 7)) else emptyMap(),
                stationedFleet = if (guarded) {
                    mapOf(ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 1)
                } else {
                    emptyMap()
                },
                isPulsarDebris = isPulsarSystem
            )
        }
    }
}
