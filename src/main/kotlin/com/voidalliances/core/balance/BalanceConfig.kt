package com.voidalliances.core.balance

import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Структурированные параметры баланса, загружаемые сервером.
 *
 * Все поля имеют безопасные значения по умолчанию, поэтому отсутствие файла
 * конфига не ломает сервер, а старые JSON-пресеты (без новых секций) читаются
 * как есть — kotlinx.serialization подставит дефолты для отсутствующих ключей.
 *
 * Конфиг можно менять на живом сервере (`LocalAuthoritativeServer.applyBalance`),
 * сбрасывать к дефолту и экспортировать в JSON из DEV-консоли.
 */
@Serializable
data class BalanceConfig(
    val resourceCaps: ResourceCaps = ResourceCaps(),
    val capture: CaptureRules = CaptureRules(),
    val economy: EconomyRules = EconomyRules(),
    val buildings: BuildingBonuses = BuildingBonuses(),
    val levels: LevelRules = LevelRules(),
    val biomes: BiomeModifiers = BiomeModifiers(),
    val missions: MissionRulesConfig = MissionRulesConfig(),
    val flagship: FlagshipRules = FlagshipRules(),
    val events: EventRules = EventRules(),
    val production: ProductionRules = ProductionRules(),
    val raids: RaidRules = RaidRules(),
    val rookie: RookieShieldRules = RookieShieldRules(),
    val offline: OfflineRules = OfflineRules(),
    val allianceAi: AllianceAiRules = AllianceAiRules()
) {
    @Serializable
    data class ResourceCaps(
        val metal: Double = 1_000_000.0,
        val gas: Double = 1_000_000.0,
        val crystals: Double = 1_000_000.0
    )

    @Serializable
    data class CaptureRules(
        val minimumHqLevel: Int = 3,
        val requiresCombatCore: Boolean = true
    )

    @Serializable
    data class EconomyRules(
        val maxRealDeltaMs: Long = 600_000L,
        val defaultTimeScale: Double = 1.0
    )

    /**
     * Потолки уровней построек.
     *
     * Штаб и обычные здания растут раздельно: темп игры остаётся компактным и
     * не уходит в 20+ уровней. Уже сохранённые сейвы с более высоким уровнем
     * не понижаются — блокируется только следующая прокачка.
     */
    @Serializable
    data class LevelRules(
        /** Максимальный уровень штаба (`HQ`). */
        val maxHqLevel: Int = 15,
        /** Максимальный уровень обычных построек (не выше [BuildingType.MAX_BUILDING_LEVEL]). */
        val maxBuildingLevel: Int = 12
    ) {
        fun buildingCap(): Int =
            maxBuildingLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL)

        fun hqCap(): Int = maxHqLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL)

        /** Потолок уровня для конкретного типа здания. */
        fun maxLevelFor(type: BuildingType): Int =
            if (type == BuildingType.HQ) hqCap() else buildingCap()
    }

    @Serializable
    data class BuildingBonuses(
        val techLabBuildSpeedPercentPerLevel: Double = 0.1,
        val scannerRadiusPerLevel: Double = 2.0,
        val tradeHubIncomePercentPerLevel: Double = 0.15
    )

    /**
     * Множители добычи типа планеты.
     *
     * Профильный ресурс типа ([com.voidalliances.core.model.Biome.yield]) получает
     * [profileMultiplier], остальные два — [otherMultiplier]. Дефолты — осторожные
     * +10% / −10%; старые JSON-пресеты с полями metal/gas/crystals просто
     * игнорируются (Json настроен с `ignoreUnknownKeys`).
     */
    @Serializable
    data class BiomeModifiers(
        val profileMultiplier: Double = 1.10,
        val otherMultiplier: Double = 0.90
    )

    /**
     * Тайминги процедур на орбите и параметры перелётов по типу миссии.
     *
     * Динамичный темп в духе GoFA: короткая орбитальная процедура (15–30 с)
     * без зависания флота на орбите по 4–5 минут и ускоренные межсистемные
     * перелёты, настраиваемые из живого [BalanceConfig].
     */
    @Serializable
    data class MissionRulesConfig(
        val attackOrbitMs: Long = 30_000L,
        val spyOrbitMs: Long = 15_000L,
        val transportOrbitMs: Long = 20_000L,
        val deployOrbitMs: Long = 15_000L,
        val colonizeOrbitMs: Long = 30_000L,
        val anomalyOrbitMs: Long = 20_000L,
        /** Максимальное время полёта разведки: старые сейвы сжимаются до него. */
        val spyMaxTravelMs: Long = 180_000L,
        /** Глобальный множитель скорости перелёта между планетами и системами. */
        val travelSpeedMultiplier: Double = 2.5,
        /** Минимальная длительность перелёта в секундах. */
        val minTravelSeconds: Long = 25L,
        /** Потолок длительности полёта на разведку и PvE-аномалии в секундах. */
        val maxAnomalyTravelSeconds: Long = 90L
    ) {
        fun orbitMs(type: MissionType): Long = when (type) {
            MissionType.ATTACK -> attackOrbitMs
            MissionType.SPY -> spyOrbitMs
            MissionType.TRANSPORT -> transportOrbitMs
            MissionType.DEPLOY -> deployOrbitMs
            MissionType.COLONIZE -> colonizeOrbitMs
        }
    }

    /** Вместимость ангара флагмана по тирам, место каждого класса и лимит флагманов. */
    @Serializable
    data class FlagshipRules(
        val mk1Slots: Int = 8,
        val mk2Slots: Int = 12,
        val mk3Slots: Int = 18,
        val interceptorSlots: Int = 1,
        val fighterSlots: Int = 2,
        val bomberSlots: Int = 3,
        /** Базовый лимит флагманов при первой колонии. */
        val maxFlagshipsBase: Int = 1,
        /** Прирост лимита флагманов за каждую следующую колонию. */
        val extraFlagshipsPerColony: Int = 1,
        /** Жёсткий потолок флагманов на империю. */
        val maxFlagshipsAbsolute: Int = 12
    ) {
        fun capacitySlots(tier: ShipTier): Int = when (tier) {
            ShipTier.MK1 -> mk1Slots
            ShipTier.MK2 -> mk2Slots
            ShipTier.MK3 -> mk3Slots
        }.coerceAtLeast(1)

        fun classSlots(hull: ShipClass): Int = when (hull) {
            ShipClass.INTERCEPTOR -> interceptorSlots
            ShipClass.FIGHTER -> fighterSlots
            ShipClass.BOMBER -> bomberSlots
            ShipClass.CARRIER, ShipClass.CARGO -> 0
        }.coerceAtLeast(0)

        /** Допустимое число флагманов (авианосцев) для империи с [colonyCount] колониями. */
        fun maxFlagshipsForEmpire(colonyCount: Int): Int {
            if (colonyCount <= 0) return 0
            val base = maxFlagshipsBase.coerceAtLeast(1)
            val extra = extraFlagshipsPerColony.coerceAtLeast(0)
            val absMax = maxFlagshipsAbsolute.coerceAtLeast(base)
            return (base + (colonyCount - 1) * extra).coerceIn(1, absMax)
        }
    }

    /** Пассивная генерация событий и активный поиск сканером. */
    @Serializable
    data class EventRules(
        /** Как часто сервер проверяет пассивный спавн (мс). */
        val passiveCheckMs: Long = 90_000L,
        /** Вероятность спавна на одну проверку (0..1). */
        val passiveChance: Double = 0.18,
        /** Не более стольких активных событий в одной системе. */
        val maxActivePerSystem: Int = 5,
        /** Кулдаун сканера на систему (мс). */
        val scannerCooldownMs: Long = 120_000L,
        /** Время жизни события (мс). */
        val ttlMs: Long = 6L * 60L * 60L * 1000L,
        /** Минимальная дистанция между событиями (в единицах карты). */
        val minDistance: Double = 1.1
    )

    /**
     * Параметры пиратских налётов и защиты новичка.
     *
     * Все значения — константы баланса, которые сервер передаёт в
     * [com.voidalliances.core.raid.RaidResolver] и [com.voidalliances.core.raid.RookieShield].
     */
    @Serializable
    data class RaidRules(
        /** Налёты не чаще одного раза в 12 часов офлайна. */
        val intervalMs: Long = 12 * 3_600_000L,
        /** Шанс налёта на каждом интервале (0..1), детерминированно по seed. */
        val chance: Double = 0.35,
        /** Доля доступных излишков склада при непрорванной обороне. */
        val lootShare: Double = 0.15,
        /** Доля доступных излишков склада, если оборона прорвана. */
        val lootShareBroken: Double = 0.25,
        /** Несгораемый остаток каждого ресурса от текущего запаса склада. */
        val protectedStockShare: Double = 0.20,
        /** Процентная скидка на долю вывоза за каждый уровень ORBITAL_DEFENSE. */
        val turretDiscountPerLevel: Double = 0.05,
        /** Минимальная доля вывоза: успешный грабёж не уходит в 0%. */
        val minLootShare: Double = 0.03,
        /** Предупреждение до прибытия налёта (окно реакции игрока). */
        val warningLeadMs: Long = 30 * 60_000L,
        /** Потолок налётов за одну офлайн-сессию. */
        val maxPerOfflineSession: Int = 2,
        /** Окно догона налётов после отсутствия игрока. */
        val catchUpWindowMs: Long = 48 * 3_600_000L
    )

    /** Защита новичка «Б + В»: HQ <= 3 или возраст аккаунта < 24 часов. */
    @Serializable
    data class RookieShieldRules(
        val maxHqLevel: Int = 3,
        val durationMs: Long = 24 * 3_600_000L
    )

    /**
     * Лёгкая ИИ-симуляция альянсов: заявки, чат, поддержка.
     *
     * Все интервалы — окна детерминированного расписания: ИИ действует
     * не непрерывно, а в окне `createdAt + k * intervalMs`, поэтому
     * офлайн-догон не создаёт лавину сообщений.
     */
    @Serializable
    data class AllianceAiRules(
        /** Потолок участников альянса (ИИ и люди вместе). */
        val maxMembers: Int = 12,
        /** Как часто ИИ-кандидат может подать заявку (мс). */
        val applicationIntervalMs: Long = 5 * 60_000L,
        /** Шанс заявки в окне (0..1). */
        val applicationChance: Double = 0.4,
        /** Через сколько лидер решает по заявке (мс). */
        val applicationDecisionMs: Long = 3 * 60_000L,
        /** Через сколько заявка истекает без решения (мс). */
        val applicationExpireMs: Long = 90 * 60_000L,
        /** Окно коротких реплик в чате (мс). */
        val chatIntervalMs: Long = 4 * 60_000L,
        /** Шанс реплики в окне (0..1). */
        val chatChance: Double = 0.55,
        /** Антиспам-кулдаун между сообщениями (мс). */
        val chatCooldownMs: Long = 2 * 60_000L,
        /** Лимит длины одного сообщения ИИ. */
        val maxChatLength: Int = 120,
        /** Сколько сообщений хранит чат альянса. */
        val maxMessages: Int = 120,
        /** Сколько последних окон догоняем после долгого отсутствия. */
        val maxCatchUpWindows: Int = 4,
        /** Сколько десанта добавляет один ИИ-союзник в поддержке. */
        val supportTroops: Int = 10,
        /** Не более стольких ИИ-союзников поддерживают один налёт. */
        val maxSupportPerRaid: Int = 2,
        /** Кулдаун между поддержками разных налётов (мс). */
        val supportCooldownMs: Long = 30 * 60_000L
    )

    /** Офлайн-догон времени чанками. */
    @Serializable
    data class OfflineRules(
        /** Размер одного расчётного чанка (он же потолок dt за один advance). */
        val chunkMs: Long = 10 * 60_000L,
        /** Сколько времени сервер догоняет после долгого отсутствия (сейв старее — старее). */
        val maxCatchUpMs: Long = 24 * 3_600_000L
    )

    /** Множители добычи ресурсов (биомные модификаторы применяются поверх). */
    @Serializable
    data class ProductionRules(
        val metalMultiplier: Double = 1.0,
        val gasMultiplier: Double = 1.0,
        val crystalsMultiplier: Double = 1.0
    )

    /** Нормализованная копия: отрицательные/нулевые значения заменяются дефолтом. */
    fun sanitized(): BalanceConfig {
        val d = BalanceConfig()
        fun positive(value: Long, fallback: Long) = if (value > 0L) value else fallback
        fun nonNegative(value: Double) = if (value >= 0.0 && value.isFinite()) value else 1.0
        // Множители добычи держим в осторожном коридоре: опечатка в пресете
        // не должна ни обнулить добычу, ни раздуть её в разы.
        fun cautiousMultiplier(value: Double, fallback: Double) =
            if (value.isFinite() && value > 0.0) value.coerceIn(0.5, 2.0) else fallback
        val safeMinTravel = if (missions.minTravelSeconds > 0L) {
            missions.minTravelSeconds.coerceIn(5L, 600L)
        } else {
            d.missions.minTravelSeconds
        }
        val safeMaxAnomalyTravel = if (missions.maxAnomalyTravelSeconds >= safeMinTravel) {
            missions.maxAnomalyTravelSeconds.coerceIn(safeMinTravel, 1800L)
        } else {
            maxOf(safeMinTravel, d.missions.maxAnomalyTravelSeconds)
        }
        val safeTravelSpeedMult = if (missions.travelSpeedMultiplier.isFinite() && missions.travelSpeedMultiplier > 0.0) {
            missions.travelSpeedMultiplier.coerceIn(0.25, 10.0)
        } else {
            d.missions.travelSpeedMultiplier
        }
        return copy(
            missions = missions.copy(
                attackOrbitMs = positive(missions.attackOrbitMs, d.missions.attackOrbitMs),
                spyOrbitMs = positive(missions.spyOrbitMs, d.missions.spyOrbitMs),
                transportOrbitMs = positive(missions.transportOrbitMs, d.missions.transportOrbitMs),
                deployOrbitMs = positive(missions.deployOrbitMs, d.missions.deployOrbitMs),
                colonizeOrbitMs = positive(missions.colonizeOrbitMs, d.missions.colonizeOrbitMs),
                anomalyOrbitMs = positive(missions.anomalyOrbitMs, d.missions.anomalyOrbitMs),
                spyMaxTravelMs = positive(missions.spyMaxTravelMs, d.missions.spyMaxTravelMs),
                travelSpeedMultiplier = safeTravelSpeedMult,
                minTravelSeconds = safeMinTravel,
                maxAnomalyTravelSeconds = safeMaxAnomalyTravel
            ),
            levels = levels.copy(
                maxHqLevel = levels.maxHqLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL),
                maxBuildingLevel = levels.maxBuildingLevel.coerceIn(1, BuildingType.MAX_BUILDING_LEVEL)
            ),
            biomes = biomes.copy(
                profileMultiplier = cautiousMultiplier(biomes.profileMultiplier, d.biomes.profileMultiplier),
                otherMultiplier = cautiousMultiplier(biomes.otherMultiplier, d.biomes.otherMultiplier)
            ),
            flagship = flagship.copy(
                mk1Slots = flagship.mk1Slots.coerceAtLeast(1),
                mk2Slots = flagship.mk2Slots.coerceAtLeast(1),
                mk3Slots = flagship.mk3Slots.coerceAtLeast(1),
                maxFlagshipsBase = flagship.maxFlagshipsBase.coerceAtLeast(1),
                extraFlagshipsPerColony = flagship.extraFlagshipsPerColony.coerceAtLeast(0),
                maxFlagshipsAbsolute = flagship.maxFlagshipsAbsolute.coerceAtLeast(flagship.maxFlagshipsBase.coerceAtLeast(1))
            ),
            events = events.copy(
                passiveCheckMs = positive(events.passiveCheckMs, d.events.passiveCheckMs),
                passiveChance = events.passiveChance.coerceIn(0.0, 1.0),
                maxActivePerSystem = events.maxActivePerSystem.coerceIn(1, 20),
                scannerCooldownMs = positive(events.scannerCooldownMs, d.events.scannerCooldownMs),
                ttlMs = positive(events.ttlMs, d.events.ttlMs),
                minDistance = if (events.minDistance > 0.0) events.minDistance else d.events.minDistance
            ),
            production = production.copy(
                metalMultiplier = nonNegative(production.metalMultiplier),
                gasMultiplier = nonNegative(production.gasMultiplier),
                crystalsMultiplier = nonNegative(production.crystalsMultiplier)
            ),
            raids = raids.copy(
                intervalMs = positive(raids.intervalMs, d.raids.intervalMs),
                chance = raids.chance.coerceIn(0.0, 1.0),
                lootShare = raids.lootShare.coerceIn(0.0, 1.0),
                lootShareBroken = raids.lootShareBroken.coerceIn(0.0, 1.0),
                protectedStockShare = raids.protectedStockShare.coerceIn(0.0, 1.0),
                turretDiscountPerLevel = raids.turretDiscountPerLevel.coerceIn(0.0, 1.0),
                minLootShare = raids.minLootShare.coerceIn(0.0, 1.0),
                warningLeadMs = positive(raids.warningLeadMs, d.raids.warningLeadMs),
                maxPerOfflineSession = raids.maxPerOfflineSession.coerceIn(1, 20),
                catchUpWindowMs = positive(raids.catchUpWindowMs, d.raids.catchUpWindowMs)
            ),
            rookie = rookie.copy(
                maxHqLevel = rookie.maxHqLevel.coerceAtLeast(0),
                durationMs = positive(rookie.durationMs, d.rookie.durationMs)
            ),
            offline = offline.copy(
                chunkMs = positive(offline.chunkMs, d.offline.chunkMs),
                maxCatchUpMs = positive(offline.maxCatchUpMs, d.offline.maxCatchUpMs)
            ),
            allianceAi = allianceAi.copy(
                maxMembers = allianceAi.maxMembers.coerceIn(2, 64),
                applicationIntervalMs = positive(
                    allianceAi.applicationIntervalMs,
                    d.allianceAi.applicationIntervalMs
                ),
                applicationChance = allianceAi.applicationChance.coerceIn(0.0, 1.0),
                applicationDecisionMs = positive(
                    allianceAi.applicationDecisionMs,
                    d.allianceAi.applicationDecisionMs
                ),
                applicationExpireMs = positive(
                    allianceAi.applicationExpireMs,
                    d.allianceAi.applicationExpireMs
                ),
                chatIntervalMs = positive(allianceAi.chatIntervalMs, d.allianceAi.chatIntervalMs),
                chatChance = allianceAi.chatChance.coerceIn(0.0, 1.0),
                chatCooldownMs = nonNegativeMs(allianceAi.chatCooldownMs),
                maxChatLength = allianceAi.maxChatLength.coerceIn(1, 500),
                maxMessages = allianceAi.maxMessages.coerceIn(10, 500),
                maxCatchUpWindows = allianceAi.maxCatchUpWindows.coerceIn(1, 8),
                supportTroops = allianceAi.supportTroops.coerceIn(0, 500),
                maxSupportPerRaid = allianceAi.maxSupportPerRaid.coerceIn(0, 8),
                supportCooldownMs = nonNegativeMs(allianceAi.supportCooldownMs)
            )
        )
    }

    /** Кулдаун может быть нулевым: 0 — без паузы. */
    private fun nonNegativeMs(value: Long): Long = if (value >= 0L) value else 0L

    fun toJson(): String = json.encodeToString(this)

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }

        fun default(): BalanceConfig = BalanceConfig()

        /** Разбор JSON-пресета; при любой ошибке возвращает дефолт (никогда не бросает). */
        fun parseOrNull(text: String): BalanceConfig? {
            if (text.isBlank()) return null
            return runCatching { json.decodeFromString<BalanceConfig>(text).sanitized() }.getOrNull()
        }

        fun load(path: String? = null): BalanceConfig {
            val candidate = path?.let { File(it) }
            if (candidate == null || !candidate.exists() || !candidate.isFile) return default()
            return parseOrNull(candidate.readText()) ?: default()
        }
    }
}
