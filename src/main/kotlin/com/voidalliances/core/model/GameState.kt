package com.voidalliances.core.model

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
import com.voidalliances.core.contracts.NpcContractBoard
import com.voidalliances.core.tech.TechTreeState
import com.voidalliances.core.offline.OfflineSummary
import com.voidalliances.core.raid.ActiveRaid
import com.voidalliances.core.tutorial.PrologueProgress
import kotlinx.serialization.Serializable

/**
 * Полный снимок состояния мира, который авторитарный сервер отдаёт клиенту.
 *
 * Клиент не мутирует GameState напрямую: он отправляет команды через GameApiService,
 * а сервер возвращает новый снимок и одновременно кладёт его в StateFlow.
 *
 * @property serverTimestamp момент UTC, на который посчитаны ресурсы и таймеры.
 *   Клиент использует его как базу для плавного локального отсчёта между запросами.
 * @property ownedCosmetics id купленных косметических предметов.
 * @property systems звёздные системы с координатами: по ним считается время полёта.
 * @property otherPlayers профили других игроков (фракция, косметика, защита новичков).
 *   Локальный игрок здесь не дублируется — он в [player].
 * @property anomalies активные PvE-точки интереса; истёкшие удаляются сервером.
 * @property battleReports история боёв. Реплей не хранится отдельно: он собирается
 *   из отчёта методом [replayFor], иначе JSON дублировал бы весь лог событий.
 */
@Serializable
data class GameState(
    val player: PlayerProfile,
    val planets: List<Planet> = emptyList(),
    val fleets: List<FleetMission> = emptyList(),
    val ownedCosmetics: Set<String> = emptySet(),
    val serverTimestamp: Long = 0L,
    val systems: List<StarSystem> = emptyList(),
    val otherPlayers: List<PlayerProfile> = emptyList(),
    val alliances: List<Alliance> = emptyList(),
    val anomalies: List<SpaceAnomaly> = emptyList(),
    val battleReports: List<BattleReport> = emptyList(),
    val spyReports: Map<String, SpyReport> = emptyMap(),
    /** Журнал недавних событий империи (стройки, разведка, бои, возвраты). */
    val empireEvents: List<EmpireEvent> = emptyList(),
    /**
     * Множитель игрового времени, действующий на сервере (1x, 5x, 20x, 60x).
     *
     * Клиент интерполирует игровые часы между снимками: `serverTimestamp`
     * относится к моменту снимка, а дальше время идёт со скоростью [timeScale].
     * Без этого поля UI считал бы время по 1x и вся анимация дёргалась бы.
     */
    val timeScale: Double = 1.0,
    /**
     * Прошёл ли игрок стартовый экран (имя командира + раса).
     * Старые сейвы и тестовые сиды по умолчанию считаются инициализированными,
     * а новый мир создаётся с `false`, чтобы клиент показал стартовое окно.
     */
    val profileInitialized: Boolean = true,
    /** Готовые флоты (флагман + ангар) для отправки одним действием. */
    val fleetPresets: List<FleetPreset> = emptyList(),
    /** Загруженные ангары флагманов по планетам. */
    val flagshipLoads: List<FlagshipLoad> = emptyList(),
    /** Кулдаун активного поиска событий сканером: systemId -> момент готовности. */
    val eventScanCooldowns: Map<String, Long> = emptyMap(),
    /** Когда сервер последний раз проверял пассивный спавн событий. */
    val lastPassiveEventAt: Long = 0L,
    /** Когда сервер последний раз проверял пиратский налёт на колонии. */
    val lastPirateRaidAt: Long = 0L,
    /**
     * Сколько налётов уже случилось в текущей офлайн-сессии (догоне времени).
     * Счётчик ограничивает волны налётов ([com.voidalliances.core.raid.RaidResolver.Rules.maxPerOfflineSession])
     * и сбрасывается, когда игрок снова действует в мире.
     */
    val pirateRaidCount: Int = 0,
    /**
     * Видимые налёты: пираты уже обнаружены, но прибудут в [ActiveRaid.arrivesAt].
     * Пока налёт в списке, у игрока есть окно на реакцию (переброска флота,
     * подкрепление гарнизона, оборона); защита считается по прибытии.
     */
    val activeRaids: List<ActiveRaid> = emptyList(),
    /** Сводка последнего офлайн-догона для журнала/HUD (`null` — догона не было). */
    val lastOfflineSummary: OfflineSummary? = null,
    /**
     * Сид мира для детерминированной ИИ-симуляции [com.voidalliances.core.alliance.AllianceAi].
     * `0` у старых сейвов — симуляция берёт [com.voidalliances.core.alliance.AllianceAi.DEFAULT_SEED].
     */
    val worldSeed: Long = 0L,
    /**
     * Необязательный пролог-обучение в начальной системе.
     * Шаги можно выполнять в любом порядке и отключить подсказки.
     */
    val prologue: PrologueProgress = PrologueProgress(),
    /**
     * Варп-маяки звёздных систем по id системы. Пустая карта — безопасный
     * дефолт для старых сейвов: ускорения нет.
     */
    val warpBeacons: Map<String, WarpBeaconState> = emptyMap(),
    /**
     * Временные пиратские цитадели в межзвёздном пространстве. Пустой список —
     * безопасный дефолт для старых сейвов.
     */
    val pirateCitadels: List<PirateCitadel> = emptyList(),
    /** Кулдаун глубокого сканирования межзвёздья: planetId -> момент готовности. */
    val deepScanCooldowns: Map<String, Long> = emptyMap(),
    /**
     * Зачищенные пиратские цитадели: такие id больше не спавнятся из seed.
     * Пустое множество — безопасный дефолт для старых сейвов.
     */
    val clearedCitadelIds: Set<String> = emptySet(),
    /**
     * Актуальная конфигурация баланса сервера (для синхронизации клиентских
     * подсказок, лимитов флагманов, альянсов, добычи и таймингов после правок в DEV).
     */
    val balanceConfig: BalanceConfig = BalanceConfig(),
    /**
     * Контракты NPC-связных трёх генетических видов (Aegis Union, Vespera Pact,
     * Xylar Hive): предложения, репутация, окно обновления и кулдауны.
     * Пустая доска у старых сейвов — сервер достраивает её первым тиком.
     */
    val contracts: NpcContractBoard = NpcContractBoard(),
    /**
     * Ежедневные контракты (Daily Contracts): суточная доска из 4 коротких
     * задач и главный дневной бонус серии за выполнение порога.
     * Пустая доска у старых сейвов — сервер достраивает её при загрузке/тике.
     */
    val dailyContractBoard: DailyContractBoard = DailyContractBoard(),
    /** [V66a-1] Ребра гиперсети между системами; пустой список у старых сейвов. */
    val hyperlanes: List<Hyperlane> = emptyList(),
    /**
     * [V66a-1] Версия схемы сохранения. Старые 4-системные сейвы без поля
     * читаются как 1 и при загрузке чисто сбрасываются в новую 24-системную
     * Галактику (см. [CURRENT_SAVE_SCHEMA_VERSION]).
     */
    val saveSchemaVersion: Int = LEGACY_SAVE_SCHEMA_VERSION,
    /** Момент последнего детерминированного ИИ-тика расширения. */
    val lastAiEmpireTickAt: Long = 0L,
    /** [V69a] Момент старта живой симуляции ИИ-альянсов; `0L` у старых сейвов. */
    val aiWorldStartedAt: Long = 0L,
    /** [V69a] Активные стычки ИИ-альянсов между собой и с пиратами. */
    val aiSkirmishes: List<AiSkirmish> = emptyList(),
    /** [V69a] Момент последнего запланированного налёта ИИ-альянса на игрока. */
    val lastAiPlayerRaidAt: Long = 0L,
    /** [V68] Момент последнего 6-часового респавна рейдовых аномалий пульсаров; `0L` у старых сейвов. */
    val lastPulsarRespawnAt: Long = 0L,
    /** [V66a-2] Тактические разведданные планет по id; пустая карта у старых сейвов. */
    val planetIntel: Map<String, PlanetIntelReport> = emptyMap(),
    /**
     * Дерево технологий: завершённые исследования, текущее исследование и seed.
     * Пустое состояние у старых сейвов — сервер достраивает его первым тиком.
     */
    val techTree: TechTreeState = TechTreeState()
) {
    /** Алиас дерева технологий для совместимости. */
    val technologies: TechTreeState get() = techTree
    /** Алиас дерева технологий для совместимости. */
    val technologyTree: TechTreeState get() = techTree
    /** Алиас дерева технологий для совместимости. */
    val research: TechTreeState get() = techTree

    fun planet(planetId: String): Planet? = planets.firstOrNull { it.id == planetId }

    fun mission(missionId: String): FleetMission? = fleets.firstOrNull { it.missionId == missionId }

    fun system(systemId: String): StarSystem? = systems.firstOrNull { it.id == systemId }

    fun anomaly(anomalyId: String): SpaceAnomaly? = anomalies.firstOrNull { it.id == anomalyId }

    /** Профиль любого игрока мира: локального или известного соперника. */
    fun playerById(playerId: String?): PlayerProfile? {
        if (playerId == null) return null
        if (playerId == player.id) return player
        return otherPlayers.firstOrNull { it.id == playerId }
    }

    /**
     * Родная (стартовая) система игрока — система его планеты-столицы.
     *
     * Отдельного сериализуемого поля в профиле нет: столицу уже помечает
     * [Planet.capitalFaction]. `null` значит: столицы в снимке нет (NPC или
     * старый сейв), и правило защиты родной системы не применяется.
     */
    fun homeSystemIdOf(playerId: String?): String? {
        if (playerId == null) return null
        return planets.firstOrNull { it.ownerId == playerId && it.capitalFaction != null }?.systemId
    }

    /** Система, в которой находится планета или аномалия (для расчёта дистанции). */
    fun systemIdOf(locationId: String): String? =
        planet(locationId)?.systemId ?: anomaly(locationId)?.systemId

    /** Готовый к проигрыванию реплей по id боя; `null`, если отчёта нет. */
    fun replayFor(battleId: String): BattleReplay? =
        battleReports.firstOrNull { it.battleId == battleId }?.toReplay()

    /** Система-источник и система-цель миссии (аномалии тоже дают систему). */
    fun missionSystems(mission: FleetMission): Pair<String?, String?> {
        val origin = planet(mission.originPlanetId)?.systemId
        val target = mission.targetPlanetId?.let { planet(it)?.systemId }
            ?: mission.targetAnomalyId?.let { anomaly(it)?.systemId }
            ?: mission.targetSystemId
        return origin to target
    }

    /** Детерминированные локальные координаты `(x, y)` планеты в её системе. */
    fun planetLocalCoords(planet: Planet): Pair<Double, Double> {
        val sysPlanets = planets.filter { it.systemId == planet.systemId }
        val index = sysPlanets.indexOfFirst { it.id == planet.id }.coerceAtLeast(0)
        return OrbitalMotion.planetLocalCoords(index, planet.id, planet.orbit)
    }

    /** Детерминированные локальные координаты `(x, y)` аномалии в её системе. */
    fun anomalyLocalCoords(anomaly: SpaceAnomaly): Pair<Double, Double> {
        val sysAnomalies = anomalies.filter { it.systemId == anomaly.systemId }
        val index = sysAnomalies.indexOfFirst { it.id == anomaly.id }.coerceAtLeast(0)
        return OrbitalMotion.anomalyLocalCoords(index, anomaly)
    }

    /**
     * Миссии, которые должны быть видны на карте системы [systemId]:
     * локальные, а также межсистемные — на вылете из неё и на подлёте к ней.
     */
    fun missionsInSystem(systemId: String?): List<FleetMission> {
        if (systemId == null) return emptyList()
        return fleets.filter { mission ->
            val (origin, target) = missionSystems(mission)
            origin == systemId || target == systemId
        }
    }

    /** Миссия летит между двумя разными системами. */
    fun isCrossSystem(mission: FleetMission): Boolean {
        val (origin, target) = missionSystems(mission)
        return origin != null && target != null && origin != target
    }

    /** Все подконтрольные планеты игрока (колонии империи). */
    fun ownedPlanets(): List<Planet> = planets.filter { it.ownerId == player.id }

    /** Альянс, в котором состоит локальный игрок. */
    fun playerAlliance(): Alliance? = alliances.firstOrNull { it.contains(player.id) }

    /** Дипломатический статус по отношению к игроку; по умолчанию нейтрал. */
    fun diplomaticStatus(playerId: String): DiplomaticStatus =
        playerAlliance()?.diplomacy[playerId] ?: DiplomaticStatus.NEUTRAL

    /**
     * Свой или союзный флот: индикация штатная, без тревоги.
     *
     * Союзник узнаётся и по списку участников альянса: у члена альянса может
     * не быть профиля в [otherPlayers] и записи в `diplomacy`.
     */
    fun isFriendlyOwner(playerId: String?): Boolean {
        if (playerId == null) return false
        if (playerId == player.id) return true
        val alliance = playerAlliance() ?: return false
        return alliance.contains(playerId) || alliance.diplomacy[playerId] == DiplomaticStatus.ALLY
    }

    /**
     * Враждебный или пиратский флот — единственный повод для тревожной
     * варп-индикации. Свой, союзный и нейтральный флоты тревогу не поднимают.
     */
    fun isHostileOwner(playerId: String?): Boolean {
        if (playerId == null || isFriendlyOwner(playerId)) return false
        return diplomaticStatus(playerId) == DiplomaticStatus.ENEMY ||
            playerId == SpaceAnomaly.PIRATE_OWNER_ID ||
            playerById(playerId)?.faction == Faction.PIRATES
    }

    /**
     * Суммарные ресурсы всех колоний — только для сводки и профиля.
     *
     * Траты идут со склада конкретной планеты: стройка, верфь, казарма и
     * оборона оплачиваются локально, поэтому перевезти ресурсы на другую
     * колонию можно только явной логистикой (флот с грузом), а не общим котлом.
     */
    fun empireResources(): Resources =
        ownedPlanets().fold(Resources()) { total, planet -> total + planet.resources }

    /** Суммарная добыча всех колоний в секунду (с учётом изученных технологий по каждому ресурсу). */
    fun empireProductionPerSecond(config: BalanceConfig = balanceConfig): Resources =
        ownedPlanets().fold(Resources()) { total, planet ->
            total + com.voidalliances.core.economy.Economy.productionPerSecond(planet, player.faction, config, techTree)
        }

    /** Все корабли игрока: на планетах + в полёте. */
    companion object {
        /** Версия старой 4-системной схемы (значение по умолчанию для старых JSON). */
        const val LEGACY_SAVE_SCHEMA_VERSION: Int = 1

        /** [V66a-1] Текущая версия схемы сохранения (24-системная Галактика). */
        const val CURRENT_SAVE_SCHEMA_VERSION: Int = 2
    }

    /** Есть ли гиперлиния между системами [a] и [b]. */
    fun hasHyperlane(a: String, b: String): Boolean =
        hyperlanes.any { (it.fromSystemId == a && it.toSystemId == b) || (it.fromSystemId == b && it.toSystemId == a) }

    /** Соседи системы по гиперсети. */
    fun hyperNeighbors(systemId: String): List<String> =
        hyperlanes.mapNotNull { lane ->
            when {
                lane.fromSystemId == systemId -> lane.toSystemId
                lane.toSystemId == systemId -> lane.fromSystemId
                else -> null
            }
        }.distinct()

    /** Все корабли игрока: на планетах + в полёте. */
    fun totalShips(): Map<ShipType, Int> {
        val result = mutableMapOf<ShipType, Int>()
        planets.forEach { planet ->
            planet.stationedFleet.forEach { (ship, count) -> result.merge(ship.blueprint, count, Int::plus) }
        }
        fleets.forEach { mission ->
            mission.ships.forEach { (ship, count) -> result.merge(ship.blueprint, count, Int::plus) }
        }
        return result
    }
}
