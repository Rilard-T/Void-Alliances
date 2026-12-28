package com.voidalliances.core.server

import com.voidalliances.core.alliance.AllianceAi
import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.AnomalyKeepOutRings
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

internal fun loadOrSeed(
    storageFile: File?,
    json: Json,
    seed: GameState,
    balanceConfig: BalanceConfig,
): GameState {
    val file = storageFile
    var loadedFromDisk = false
    val loaded = if (file != null && file.exists()) {
        runCatching {
            json.decodeFromString<GameState>(file.readText()).also { loadedFromDisk = true }
        }.getOrElse { seed } // повреждённый сейв не должен блокировать запуск локальной песочницы
    } else {
        seed
    }
    // [V51] Чистим старые нулевые офлайн-записи «ПРОПУЩЕНО 0 МИН» из ленты
    // журнала, чтобы они не оставались в сохранениях после обновления.
    val cleanedEvents = if (loadedFromDisk) {
        loaded.empireEvents.filterNot { event ->
            event.kind == EmpireEventKind.OFFLINE_SUMMARY &&
                event.title.contains("ПРОПУЩЕНО 0 МИН")
        }
    } else {
        loaded.empireEvents
    }
    var migratedAlliances = loaded.alliances
    if (loadedFromDisk) {
        migratedAlliances = migratedAlliances.map { alliance ->
            if (alliance.leaderId == loaded.player.id &&
                alliance.members.size == 1 &&
                alliance.aiMembers.isEmpty() &&
                alliance.pendingApplications.isEmpty() &&
                alliance.messages.isEmpty()
            ) {
                AllianceAi.bootstrapPlayerAlliance(
                    alliance = alliance,
                    playerFaction = loaded.player.faction,
                    seed = loaded.worldSeed,
                    now = loaded.serverTimestamp
                )
            } else {
                alliance
            }
        }
        if (migratedAlliances.none { it.aiMembers.isNotEmpty() }) {
            val existingIds = migratedAlliances.map { it.id }.toSet()
            val missingAiAlliances = seed.alliances.filter { it.id !in existingIds }
            if (missingAiAlliances.isNotEmpty()) {
                migratedAlliances = migratedAlliances + missingAiAlliances
            }
        }
    }
    // Гарантируем наличие выделенного орбитального слота обороны на базах игрока даже в старых сейвах.
    val updatedPlanets = loaded.planets.map { planet ->
        if (planet.ownerId == loaded.player.id) {
            // Собственные планеты всегда должны иметь полную сетку застройки:
            // без этого на захваченной или старой колонии нельзя ничего построить.
            planet.ensureBuildingSlots()
        } else {
            planet
        }
    }
    // Миграция старых сейвов: раньше разведка летала обычным маршрутом
    // (часы), поэтому после обновления в полёте оставались миссии на 2+ часа.
    // Сжимаем такие миссии до ускоренного маршрута разведки.
    val updatedFleets = loaded.fleets.map { mission ->
        val longSpy = mission.missionType == MissionType.SPY &&
            mission.status == MissionStatus.IN_TRANSIT &&
            mission.arrivalTime - mission.departureTime > balanceConfig.missions.spyMaxTravelMs
        if (longSpy) {
            mission.copy(arrivalTime = mission.departureTime + balanceConfig.missions.spyMaxTravelMs)
        } else {
            mission
        }
    }
    // [V64c-01] Санитизация позиций аномалий: мягко выталкиваем аномалии из старых сейвов
    // и стартового сида, попавшие в корону звезды или запретные орбиты планет; валидные не двигаем.
    val sanitizedAnomalies = AnomalyKeepOutRings.sanitizeAnomalies(updatedPlanets, loaded.anomalies)
    return loaded.copy(
        planets = updatedPlanets,
        fleets = updatedFleets,
        alliances = migratedAlliances,
        empireEvents = cleanedEvents,
        anomalies = sanitizedAnomalies,
    )
}
internal fun persist(storageFile: File?, json: Json, state: GameState) {
    val file = storageFile ?: return
    val parent = file.absoluteFile.parentFile
    parent?.mkdirs()
    val tmp = File(parent, file.name + ".tmp")
    val payload = json.encodeToString(state)
    tmp.writeText(payload)
    if (!tmp.renameTo(file)) {
        file.writeText(payload)
        tmp.delete()
    }
}

internal fun clientState(
    state: GameState,
    balanceConfig: BalanceConfig,
    timeScale: Double,
): GameState {
    val ownedPlanets = state.planets.filter { it.ownerId == state.player.id }
    val ownedSystems = ownedPlanets.map { it.systemId }.toSet()
    val detectableIds = state.anomalies.mapNotNull { anomaly ->
        // Своя система видна целиком (радиус сканера — для чужих систем),
        // иначе только что заспавненное событие за пределами 5 ед. пропадало
        // с карты и выглядело как «событие не создалось».
        if (anomaly.systemId in ownedSystems || ownedPlanets.any { planet ->
                val from = state.system(planet.systemId)
                val to = state.system(anomaly.systemId)
                if (from == null || to == null) return@any false
                val distance = Economy.distanceUnits(from, planet.orbit, to, 0)
                distance <= Economy.scanRadiusUnits(planet.scannerLevel, balanceConfig, state.techTree)
            }) {
            anomaly.id
        } else {
            null
        }
    }.toSet()
    return state.copy(
        anomalies = state.anomalies.filter { it.id in detectableIds },
        timeScale = timeScale,
        balanceConfig = balanceConfig
    )
}
