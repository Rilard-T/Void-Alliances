package com.voidalliances.core.model

import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleReport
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
    val anomalies: List<SpaceAnomaly> = emptyList(),
    val battleReports: List<BattleReport> = emptyList(),
    val spyReports: Map<String, SpyReport> = emptyMap()
) {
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

    /** Система, в которой находится планета или аномалия (для расчёта дистанции). */
    fun systemIdOf(locationId: String): String? =
        planet(locationId)?.systemId ?: anomaly(locationId)?.systemId

    /** Готовый к проигрыванию реплей по id боя; `null`, если отчёта нет. */
    fun replayFor(battleId: String): BattleReplay? =
        battleReports.firstOrNull { it.battleId == battleId }?.toReplay()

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
