package com.voidalliances.core.server

import com.voidalliances.core.alliance.AllianceAi
import com.voidalliances.core.contracts.Contracts
import com.voidalliances.core.economy.DailyContracts
import com.voidalliances.core.model.Alliance
import com.voidalliances.core.model.AllianceMember
import com.voidalliances.core.model.AllianceRole
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlanetSize
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.ResourceBonus
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.StarSystem
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.tutorial.PrologueProgress
import kotlin.random.Random

/**
 * Стартовое состояние локального сервера.
 *
 * В продакшене эти данные создаёт бэкенд при регистрации; здесь — детерминированный
 * сид, чтобы слой можно было запустить и протестировать без сети.
 *
 * Сид содержит три сценария, которые нужны модулю 2.5:
 *  - собственные планеты игрока (PvP-защита проверяется на соседе);
 *  - соперник с планетой под протекторатом (HQ 1 — атака запрещена);
 *  - активные PvE-аномалии с охраной, наградой и таймером исчезновения.
 */
object GameStateSeed {

    /** Длительность жизни аномалий относительно момента создания мира. */
    private const val HOUR_MS = 3_600_000L

    fun newGame(now: Long): GameState {
        val player = PlayerProfile(
            id = "player_local",
            nickname = "Commander",
            allianceTag = "VOID",
            faction = Faction.VESPERA,
            voidCores = 250L,
            stellarCredits = 1_200L
        )

        // Соперник нужен, чтобы правило протектората было видно локально:
        // у него есть планета с HQ уровня 1, которую нельзя атаковать.
        val rival = PlayerProfile(
            id = "player_rival",
            nickname = "Warden Kael",
            allianceTag = "HEX",
            faction = Faction.AEGIS,
            voidCores = 120L,
            stellarCredits = 400L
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
            // Сбалансированный старт: ~3★/3★/3★ по всем ресурсам.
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
                // Флагман: без авианосца бой не начинается, поэтому он есть с старта.
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
                ShipType(ShipClass.CARGO, ShipTier.MK1) to 1
            )
        )

        // Сосед по системе под протекторатом: HQ 1 (< 3), поэтому PvP-атака
        // на него должна выбрасывать PROTECTORATE_ACTIVE.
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

        // Домашняя система не должна быть пустой: 3–4 планеты дают игроку
        // цели для разведки/захвата и колонизации прямо рядом с базой.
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

        // Две дополнительные системы: в каждой детерминированно генерируется
        // 4–5 планет с непересекающимися орбитами и уникальными id.
        val vegaPlanets = generateSystemPlanets(
            systemId = "system_vega",
            systemName = "Vega Drift",
            planetCount = 4,
            seed = 7_301,
            now = now
        )
        val orionPlanets = generateSystemPlanets(
            systemId = "system_orion",
            systemName = "Orion Spur",
            planetCount = 5,
            seed = 9_133,
            now = now
        )

        // Нейтральная цель для проверки полётов/захвата, пока нет общей галактики.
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

        // ИИ-альянсы: лидер и участники под управлением «AllianceAi».
        val aiAlliances = listOf(
            seedAiAlliance(
                id = "alliance_vespera",
                name = "Vespera Compact",
                tag = "VESP",
                createdAt = now - 45 * MINUTE_MS,
                leaderId = "ai_nyx",
                memberIds = listOf("ai_nyx", "ai_sable", "ai_quill")
            ),
            seedAiAlliance(
                id = "alliance_aegis",
                name = "Aegis Accord",
                tag = "AEGS",
                createdAt = now - 30 * MINUTE_MS,
                leaderId = "ai_brann",
                memberIds = listOf("ai_brann", "ai_iris")
            ),
            seedAiAlliance(
                id = "alliance_xylar",
                name = "Xylar Vanguard",
                tag = "XYLR",
                createdAt = now - 20 * MINUTE_MS,
                leaderId = "ai_krios",
                memberIds = listOf("ai_krios", "ai_mimir")
            )
        )

        return GameState(
            player = player,
            planets = listOf(home, rivalColony) + solFrontier + listOf(neutralOutpost) +
                vegaPlanets + orionPlanets,
            fleets = emptyList(),
            ownedCosmetics = emptySet(),
            serverTimestamp = now,
            systems = listOf(
                StarSystem(id = "system_sol", name = "Sol", x = 0.0, y = 0.0),
                StarSystem(id = "system_kepler", name = "Kepler Reach", x = 14.0, y = 9.0),
                StarSystem(id = "system_vega", name = "Vega Drift", x = -17.0, y = 13.0),
                StarSystem(id = "system_orion", name = "Orion Spur", x = 21.0, y = -15.0)
            ),
            otherPlayers = listOf(rival),
            alliances = aiAlliances,
            worldSeed = AllianceAi.DEFAULT_SEED,
            // Первая тройка контрактов от трёх NPC-связных; дальше окно
            // обновления и кулдауны ведёт сервер детерминированно от seed.
            contracts = Contracts.initial(AllianceAi.DEFAULT_SEED, now, hqLevel = home.hqLevel),
            prologue = PrologueProgress(startedAt = now),
            // Новый мир создаётся без имени/расы: клиент показывает стартовый экран.
            profileInitialized = false,
            anomalies = listOf(
                // Стартовая PvE-аномалия в домашней системе Sol: 3–4 тактических раунда.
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
                // Сильная охрана: смешанный строй (перехватчики + истребители + бомбардировщик).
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
                // Дроны-охранники и шанс косметики: рейд выгоден на раннем этапе (3–5 раундов).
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
                // Без охраны: чистая награда за то, что игрок успел прилететь до таймера.
                SpaceAnomaly(
                    id = "anomaly_cache",
                    systemId = "system_kepler",
                    type = AnomalyType.ASTEROID_CACHE,
                    expiresAt = now + 2 * HOUR_MS,
                    rewardResources = Resources(metal = 2_500.0, gas = 1_200.0, crystals = 400.0),
                    guaranteedVoidCores = 8L
                )
            )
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

    private const val MINUTE_MS = 60_000L

    /**
     * Базовое имя планеты берётся из реального имени системы, а не из
     * случайного чужого пула: `Vega Drift` -> `Vega 1..4`, `Orion Spur` ->
     * `Orion 1..5`. Один язык и стиль внутри системы, без смешения кириллицы
     * и латиницы и без названий чужих систем.
     */
    private fun planetBaseName(systemId: String, systemName: String?): String {
        val source = systemName?.trim().orEmpty().ifEmpty {
            systemId.removePrefix("system_").replace('_', ' ').trim()
        }
        val first = source.split(Regex("\\s+")).firstOrNull { it.isNotBlank() } ?: "System"
        return first.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
    }

    /**
     * Детерминированная генерация планет новой системы.
     *
     * Орбиты — строго 1..[planetCount], поэтому они не пересекаются и
     * расстояние/время полёта считаются корректно. Идентификаторы строятся от
     * id системы (`system_vega` -> `planet_vega_3`), то есть уникальны в мире.
     * Часть планет нейтральна (их можно колонизировать), часть — NPC-гарнизоны.
     */
    internal fun generateSystemPlanets(
        systemId: String,
        planetCount: Int,
        seed: Int,
        now: Long,
        systemName: String? = null,
    ): List<Planet> {
        require(planetCount in 1..9) { "Номер орбиты должен укладываться в 1..9" }
        val rng = Random(seed)
        val short = systemId.removePrefix("system_")
        val baseName = planetBaseName(systemId, systemName)
        return (1..planetCount).map { index ->
            val biome = Biome.entries[rng.nextInt(Biome.entries.size)]
            val guarded = rng.nextFloat() < 0.5f
            Planet(
                id = "planet_${short}_$index",
                systemId = systemId,
                ownerId = if (guarded) "npc_${short}_$index" else null,
                name = "$baseName $index",
                biome = biome,
                orbit = index,
                planetSize = when {
                    index <= 3 -> PlanetSize.SMALL
                    index <= 5 -> PlanetSize.MEDIUM
                    else -> PlanetSize.LARGE
                },
                resourceBonus = ResourceBonus(
                    metalPercent = rng.nextInt(0, 16) / 100.0,
                    gasPercent = rng.nextInt(0, 16) / 100.0,
                    crystalsPercent = rng.nextInt(0, 16) / 100.0
                ),
                resources = Resources(
                    metal = 300.0 + rng.nextInt(0, 500),
                    gas = 150.0 + rng.nextInt(0, 300),
                    crystals = 40.0 + rng.nextInt(0, 160),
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
                }
            )
        }
    }
}
