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

private val LEGACY_KRIOS_PREFIX = Regex("^(?:krios|kryos)\\b", RegexOption.IGNORE_CASE)

/**
 * [V63c-02] Мягкая идемпотентная миграция устаревшего имени планет `Krios`/`Kryos`
 * (рудимент до рефакторинга Kryos → Xylar Hive) с сохранением регистра и суффикса.
 */
internal fun sanitizeLegacyPlanetName(name: String): String {
    val match = LEGACY_KRIOS_PREFIX.find(name) ?: return name
    val token = match.value
    val replacement = when {
        token.all { !it.isLetter() || it.isUpperCase() } -> "XYLAR"
        token.first().isUpperCase() -> "Xylar"
        else -> "xylar"
    }
    return replacement + name.substring(match.range.last + 1)
}

internal fun loadOrSeed(
    storageFile: File?,
    json: Json,
    seed: GameState,
    balanceConfig: BalanceConfig,
): GameState {
    val file = storageFile
    var loadedFromDisk = false
    val rawLoaded = if (file != null && file.exists()) {
        runCatching {
            json.decodeFromString<GameState>(file.readText())
        }.getOrNull()
    } else {
        null
    }
    // [V66a-1] Чистый старт: старая схема (4-системный сейв, включая старые
    // базы на газовых гигантах V65c) не мигрирует, а сбрасывается в новую
    // 24-системную Галактику из seed без миграционных костылей.
    val schemaIsCurrent = rawLoaded != null &&
        rawLoaded.saveSchemaVersion >= GameState.CURRENT_SAVE_SCHEMA_VERSION
    val loaded = if (rawLoaded != null && schemaIsCurrent) {
        loadedFromDisk = true
        rawLoaded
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
    // [V63c-02] Попутно мягко мигрируем устаревшие имена планет `Krios 1` / `Kryos 1` → `Xylar 1`.
    val updatedPlanets = loaded.planets.map { planet ->
        val migratedName = sanitizeLegacyPlanetName(planet.name)
        val renamed = if (migratedName != planet.name) planet.copy(name = migratedName) else planet
        if (renamed.ownerId == loaded.player.id) {
            // Собственные планеты всегда должны иметь полную сетку застройки:
            // без этого на захваченной или старой колонии нельзя ничего построить.
            renamed.ensureBuildingSlots()
        } else {
            renamed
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
        // [V67b] Рейдовые зоны пульсаров (`Vela X-1`, `Cygni-PSR`) неколонизируемы
        // и открыты на галактическом обзоре — их аномалии всегда видимы игроку.
        val isPulsarRaidZone = state.system(anomaly.systemId)?.starClass == com.voidalliances.core.model.StarClass.PULSAR
        if (anomaly.systemId in ownedSystems || isPulsarRaidZone || ownedPlanets.any { planet ->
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
