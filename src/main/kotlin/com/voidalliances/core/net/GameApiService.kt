package com.voidalliances.core.net

import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.FleetPreset
import com.voidalliances.core.model.DiplomaticStatus
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.tutorial.PrologueStep
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Контракт клиент-серверного API.
 *
 * Все методы suspend: в реальной реализации это HTTP/gRPC вызовы, в локальной —
 * мгновенные операции под Mutex. Клиент не меняет GameState напрямую, поэтому
 * при переходе на настоящий сервер UI-слой менять не придётся.
 *
 * Каждый вызов возвращает свежий снимок GameState (ответ сервера), а [state]
 * даёт тот же снимок как Flow для Compose.
 */
interface GameApiService {

    /** Актуальное состояние, обновляемое сервером после каждого тика/команды. */
    val state: StateFlow<GameState>

    /** Сколько времени (мс) сервер «догнал» при загрузке сохранения. */
    val offlineElapsedMs: Long
        get() = 0L

    suspend fun getPlayerState(): GameState

    /**
     * Начать стройку/апгрейд в слоте.
     * Сервер проверяет: владельца планеты, свободность слота, лимит уровня HQ,
     * стоимость и запускает таймер в UTC.
     */
    suspend fun startUpgrade(planetId: String, slotId: Int, buildingType: BuildingType): GameState

    /** Мгновенно завершить стройку за voidCores (цена зависит от остатка времени). */
    suspend fun speedUpWithCores(planetId: String, slotId: Int): GameState

    /**
     * Поставить [count] кораблей одного типа в очередь верфи.
     * Ресурсы списываются сразу, корабли появляются в `planet.stationedFleet`
     * только когда таймер заказа истечёт.
     */
    suspend fun buildShips(planetId: String, shipType: ShipType, count: Int = 1): GameState

    /** Поставить [count] единиц десанта в очередь казармы по тем же правилам. */
    suspend fun buildTroops(planetId: String, troopType: TroopType, count: Int): GameState

    /** Поставить [count] орбитальных турелей в очередь на строительство. */
    suspend fun buildOrbitalDefense(planetId: String, count: Int): GameState

    /** Мгновенно завершить заказ верфи за voidCores (цена от остатка времени). */
    suspend fun speedUpShipBuild(planetId: String, orderId: String): GameState

    /** Мгновенно завершить заказ казармы за voidCores. */
    suspend fun speedUpTroopBuild(planetId: String, orderId: String): GameState

    /** Мгновенно завершить заказ орбитальной обороны за voidCores. */
    suspend fun speedUpOrbitalDefenseBuild(planetId: String, orderId: String): GameState

    /** Отправить флот. Сервер сам считает время прибытия и списывает корабли/груз. */
    suspend fun launchFleet(request: LaunchFleetRequest): GameState

    /** Завершить/забрать прибывшую не-боевую миссию (транспорт, разведка, переброска). */
    suspend fun collectMission(missionId: String): GameState

    /**
     * Безопасно отменить активную миссию или переброску.
     *
     * Флот, десант и груз возвращаются на планету-источник, а миссия
     * удаляется из списка, чтобы не оставлять «зависших» задач.
     */
    suspend fun cancelMission(missionId: String): GameState = getPlayerState()

    /** Псевдоним отмены для совместимости с возможными клиентами/тестами. */
    suspend fun abortMission(missionId: String): GameState = cancelMission(missionId)

    /** Снести здание в слоте, вернув 50% базовой стоимости. */
    suspend fun demolishBuilding(planetId: String, slotId: Int): GameState

    /**
     * Отремонтировать повреждённое при захвате здание за склад планеты.
     * Удалённый транспорт по умолчанию ничего не меняет.
     */
    suspend fun repairBuilding(planetId: String, slotId: Int): GameState = getPlayerState()

    /**
     * Массово отремонтировать все повреждённые при захвате здания планеты
     * одним действием со склада этой планеты. Уровни и HQ сохраняются.
     */
    suspend fun repairAllBuildings(planetId: String): GameState = getPlayerState()

    /** Ручное включение/снятие щита новичка (родная система защищена всегда). */
    suspend fun setRookieShieldEnabled(enabled: Boolean): GameState = getPlayerState()

    /**
     * Рейд на PvE-аномалию.
     * Использует тот же FleetMission/CombatEngine, что и атака планеты, поэтому
     * награда, потери и реплей считаются одинаково.
     */
    suspend fun raidAnomaly(request: RaidAnomalyRequest): GameState

    /**
     * Купить (если ещё не куплено) и надеть косметику.
     * Тратит только stellarCredits и не влияет ни на один боевой/экономический стат.
     */
    suspend fun equipCosmetic(itemId: String): GameState

    /** Создать альянс и стать его лидером. */
    suspend fun createAlliance(name: String, tag: String): GameState = getPlayerState()

    /** Вступить в альянс по id. */
    suspend fun joinAlliance(allianceId: String): GameState = getPlayerState()

    /** Покинуть текущий альянс. */
    suspend fun leaveAlliance(): GameState = getPlayerState()

    /** Отправить сообщение в общий чат текущего альянса. */
    suspend fun sendAllianceMessage(text: String): GameState = getPlayerState()

    /** Задать дипломатический статус по отношению к игроку. */
    suspend fun setAllianceDiplomacy(targetPlayerId: String, status: DiplomaticStatus): GameState = getPlayerState()

    /**
     * Лидер альянса принимает заявку кандидата (ИИ или игрока).
     * Сервер проверяет права лидера, срок заявки и лимит участников.
     */
    suspend fun acceptAllianceApplication(applicationId: String): GameState = getPlayerState()

    /** Лидер альянса отклоняет заявку: она удаляется без вступления. */
    suspend fun rejectAllianceApplication(applicationId: String): GameState = getPlayerState()

    /**
     * Отметить шаг необязательного пролога (осмотр карты/склада из UI).
     * Шаги по механикам сервер отмечает сам; этот метод только для UI. 
     */
    suspend fun markPrologueStep(step: PrologueStep): GameState = getPlayerState()

    /** Отключить подсказки и трекер пролога (шаги больше не показываются). */
    suspend fun dismissPrologue(): GameState = getPlayerState()

    /**
     * Забрать награду выполненного шага 7-шагового пролога.
     * Сервер проверяет, что шаг выполнен и ещё не собран, начисляет ресурсы на
     * склад домашней колонии и VC в профиль. Удалённый транспорт — no-op.
     */
    suspend fun claimPrologueReward(stepId: String): GameState = getPlayerState()

    /**
     * Задать имя командира и расу (стартовый экран и DEV-переключение).
     * Реализация по умолчанию ничего не меняет: удалённый транспорт получает
     * профиль с бэкенда, а локальный сервер переопределяет метод.
     */
    suspend fun initializeProfile(nickname: String, faction: Faction): GameState = getPlayerState()

    /**
     * Переименовать флагман-авианосец. Имя хранится в профиле и переживает
     * перелёты; сервер обрезает пробелы и ограничивает длину.
     */
    suspend fun renameFlagship(name: String): GameState = getPlayerState()

    /**
     * Переименовать КОНКРЕТНЫЙ флагман по его `flagshipId`
     * (см. [com.voidalliances.core.model.FlagshipNames.key]): имя одного
     * носителя не меняет имена остальных флагманов империи.
     */
    suspend fun renameFlagship(flagshipId: String, name: String): GameState = getPlayerState()

    /**
     * [V71b] Включить/выключить режим «Избегать боя» для конкретного флагмана
     * по его `flagshipId`. При атаке на колонию такой флагман с ангаром
     * автоматически уводится на ближайшую безопасную колонию (или в орбитальный резерв).
     */
    suspend fun setFlagshipAvoidCombat(flagshipId: String, avoidCombat: Boolean): GameState = getPlayerState()

    /**
     * Сохранить шаблон предзагрузки флагмана (десант + эскорт) из текущего
     * состава. Лимит шаблонов проверяет локальный сервер.
     */
    suspend fun saveFlagshipTemplate(
        name: String,
        troops: Map<TroopType, Int>,
        escorts: Map<ShipType, Int>
    ): GameState = getPlayerState()

    /** Переименовать сохранённый шаблон предзагрузки. */
    suspend fun renameFlagshipTemplate(templateId: String, name: String): GameState = getPlayerState()

    /** Удалить шаблон предзагрузки. */
    suspend fun deleteFlagshipTemplate(templateId: String): GameState = getPlayerState()

    /**
     * Применить шаблон к выбранному флагману на орбите колонии за один тап:
     * догрузить недостающее и выгрузить лишнее. Удалённый транспорт ничего
     * не меняет.
     */
    suspend fun applyFlagshipTemplate(
        templateId: String,
        planetId: String,
        flagship: ShipType
    ): GameState = getPlayerState()

    /**
     * Создать авто-маршрут грузового транспорта между своими колониями.
     * Сервер проверяет владение, различие планет, лимит и ненулевой груз.
     * Удалённый транспорт по умолчанию ничего не меняет.
     */
    suspend fun createCargoAutoRoute(
        fromPlanetId: String,
        toPlanetId: String,
        metalAmount: Double,
        gasAmount: Double,
        crystalsAmount: Double,
        keepReserveMetal: Double = 0.0,
        keepReserveGas: Double = 0.0,
        keepReserveCrystals: Double = 0.0
    ): GameState = getPlayerState()

    /**
     * [V66a-2] Создать двусторонний авто-маршрут A <-> B с обратным грузом
     * и резервом склада. Базовая реализация безопасна для старых транспортов.
     */
    suspend fun createBidirectionalCargoAutoRoute(
        fromPlanetId: String,
        toPlanetId: String,
        metalAmount: Double,
        gasAmount: Double,
        crystalsAmount: Double,
        keepReserveMetal: Double = 0.0,
        keepReserveGas: Double = 0.0,
        keepReserveCrystals: Double = 0.0,
        returnMetalAmount: Double = 0.0,
        returnGasAmount: Double = 0.0,
        returnCrystalAmount: Double = 0.0,
        reservePercent: Int = 0
    ): GameState = createCargoAutoRoute(
        fromPlanetId = fromPlanetId,
        toPlanetId = toPlanetId,
        metalAmount = metalAmount,
        gasAmount = gasAmount,
        crystalsAmount = crystalsAmount,
        keepReserveMetal = keepReserveMetal,
        keepReserveGas = keepReserveGas,
        keepReserveCrystals = keepReserveCrystals
    )

    /** Включить или приостановить авто-маршрут грузового транспорта. */
    suspend fun toggleCargoAutoRoute(routeId: String, enabled: Boolean): GameState = getPlayerState()

    /** Удалить авто-маршрут грузового транспорта. */
    suspend fun deleteCargoAutoRoute(routeId: String): GameState = getPlayerState()

    /**
     * Апгрейд существующего флагмана до следующего тира (MK2/MK3).
     *
     * Второй флагман не создаётся — лимит флагманов не меняется. Цена —
     * разница стоимости тиров, списывается со склада планеты остановки
     * флагмана; загруженный эскорт остаётся в (более вместительном) ангаре.
     * Локальный сервер переопределяет метод, удалённый — безопасный no-op.
     */
    suspend fun upgradeFlagship(planetId: String, flagship: ShipType): GameState = getPlayerState()

    /**
     * Запустить ремонт повреждённого аварийным варпом флагмана.
     *
     * Стоимость `MTL / GAS / CRY` по тиру и длительность ремонта берутся из
     * [com.voidalliances.core.balance.BalanceConfig.FlagshipRepairRules] и
     * списываются со склада планеты, где стоит носитель. До завершения
     * таймера флагман заблокирован для боевых вылетов.
     */
    suspend fun repairFlagship(planetId: String, flagship: ShipType): GameState = getPlayerState()

    /** Принять предложенный контракт NPC-связного; доска проверяет срок и кулдаун. */
    suspend fun acceptContract(contractId: String, planetId: String): GameState = getPlayerState()

    /** Сдать ресурс со склада планеты в счёт контракта (частичная поставка разрешена). */
    suspend fun deliverContract(contractId: String, planetId: String): GameState = getPlayerState()

    /**
     * Отказаться от контракта: слот освобождается, у связного запускается
     * кулдаун. Уже доставленные ресурсы не возвращаются.
     */
    suspend fun declineContract(contractId: String): GameState = getPlayerState()

    /** Заменить предложение того же связного новым (детерминированно от seed). */
    suspend fun replaceContract(contractId: String): GameState = getPlayerState()

    /** Ускорить окно обновления контрактов за voidCores (VC). */
    suspend fun speedUpContractRefresh(): GameState = getPlayerState()

    /** Забрать награду за выполненную ежедневную задачу на склад выбранной колонии. */
    suspend fun claimDailyTask(taskId: String, targetPlanetId: String = ""): GameState = getPlayerState()

    /** Забрать главный дневной бонус серии (за выполнение порога ежедневных задач). */
    suspend fun claimDailySeriesBonus(targetPlanetId: String = ""): GameState = getPlayerState()

    /** Начать исследование технологии со склада выбранной планеты игрока. */
    suspend fun startResearch(techId: String, planetId: String? = null): GameState = getPlayerState()

    /** Отменить текущее исследование технологии. */
    suspend fun cancelResearch(): GameState = getPlayerState()

    /** Ускорить текущее исследование технологии за VC (по SpeedupRules). */
    suspend fun speedUpResearch(): GameState = getPlayerState()

    /** Ускорить капитальный ремонт повреждённого флагмана за VC (по SpeedupRules). */
    suspend fun speedUpFlagshipRepair(planetId: String, flagship: ShipType): GameState = getPlayerState()

    /** Базовый расчёт обороны колонии от пиратского налёта. */
    suspend fun pirateRaid(planetId: String? = null): GameState = getPlayerState()
    suspend fun triggerPirateRaid(planetId: String? = null): GameState = pirateRaid(planetId)
    suspend fun defendColony(planetId: String? = null): GameState = pirateRaid(planetId)

    /**
     * Полностью сбросить текущую тестовую сессию к чистому старту:
     * состояние игры и сохранение возвращаются к исходному seed, открывается
     * выбор командира (НОВЫЙ КОМАНДИР). Локальный сервер переопределяет метод;
     * удалённый транспорт по умолчанию ничего не меняет.
     */
    suspend fun resetSession(): GameState = getPlayerState()

    /** Алиасы для совместимости с возможными именами в UI/тестах. */
    suspend fun resetTestSession(): GameState = resetSession()
    suspend fun clearSession(): GameState = resetSession()
    suspend fun resetProfile(): GameState = resetSession()

    /**
     * Погрузить малые боевые корабли в ангар флагмана.
     * Транспорт и второй авианосец в ангар не принимаются.
     */
    suspend fun loadFlagship(planetId: String, flagship: ShipType, escorts: Map<ShipType, Int>): GameState =
        getPlayerState()

    /** Выгрузить ангар флагмана обратно на планету. */
    suspend fun unloadFlagship(planetId: String, flagship: ShipType): GameState = getPlayerState()

    /**
     * Перенести один или несколько кораблей эскорта между орбитой планеты и ангаром.
     *
     * `delta > 0` — погрузить столько кораблей, `delta < 0` — выгрузить.
     * Нужен кнопкам `− / + / МАКС` в окне `ФЛОТ`: полная выгрузка
     * ([unloadFlagship]) не подходит для шага на один корабль.
     * Удалённый транспорт по умолчанию ничего не меняет.
     */
    suspend fun transferFlagshipEscort(
        planetId: String,
        flagship: ShipType,
        ship: ShipType,
        delta: Int,
    ): GameState = getPlayerState()

    /** Сохранить готовый флот (флагман + ангар) для отправки одним действием. */
    suspend fun saveFleetPreset(preset: FleetPreset): GameState = getPlayerState()


    suspend fun deleteFleetPreset(presetId: String): GameState = getPlayerState()

    /** Отправить один или сразу несколько готовых флотов. */
    suspend fun launchFleets(request: LaunchFleetsRequest): GameState = getPlayerState()

    /** Активный поиск событий сканером в системе (кулдаун и лимит проверяет сервер). */
    suspend fun scanForEvent(systemId: String): GameState = getPlayerState()

    /**
     * Построить варп-маяк в системе колонии со склада этой колонии.
     * Лимит — один маяк на систему; нужен ШТАБ нужного уровня. Удалённый
     * транспорт по умолчанию ничего не меняет.
     */
    suspend fun buildWarpBeacon(planetId: String): GameState = getPlayerState()

    /** Отремонтировать повреждённый варп-маяк системы со склада колонии. */
    suspend fun repairWarpBeacon(planetId: String): GameState = getPlayerState()

    /**
     * Глубокое сканирование межзвёздья Сканером колонии: раскрывает ближайшую
     * скрытую пиратскую цитадель. Требует Сканер и уважает кулдаун.
     */
    suspend fun scanDeepSpace(planetId: String): GameState = getPlayerState()

    /** Отправить боевой флот с флагманом на штурм раскрытой пиратской цитадели. */
    suspend fun attackPirateCitadel(
        originPlanetId: String,
        citadelId: String,
        ships: Map<ShipType, Int>,
        troops: Map<TroopType, Int> = emptyMap()
    ): GameState = getPlayerState()

    /** Применить JSON-пресет баланса на живом сервере. */
    suspend fun applyBalance(json: String): GameState = getPlayerState()

    /** Сбросить баланс к дефолту. */
    suspend fun resetBalance(): GameState = getPlayerState()

    /** Экспорт текущего баланса в JSON (пустая строка у удалённого сервера). */
    fun exportBalance(): String = ""
}

/**
 * Запрос на отправку флота.
 * ownerId намеренно отсутствует: сервер берёт его из аутентифицированной сессии,
 * иначе клиент мог бы отправить чужие корабли.
 */
@Serializable
data class LaunchFleetRequest(
    val originPlanetId: String,
    val targetPlanetId: String,
    val missionType: MissionType,
    val ships: Map<ShipType, Int> = emptyMap(),
    val troops: Map<TroopType, Int> = emptyMap(),
    val cargo: Resources = Resources()
)

/**
 * Запрос рейда на аномалию.
 * missionId/ownerId не принимаются от клиента: их назначает сервер.
 */
@Serializable
data class RaidAnomalyRequest(
    val originPlanetId: String,
    val anomalyId: String,
    val ships: Map<ShipType, Int> = emptyMap(),
    val troops: Map<TroopType, Int> = emptyMap(),
    val cargo: Resources = Resources()
)

/**
 * Отправка сразу нескольких готовых флотов на одну цель.
 * Пресеты разворачивают свои ангары и уходят отдельными миссиями.
 */
@Serializable
data class LaunchFleetsRequest(
    val presetIds: List<String>,
    val targetPlanetId: String,
    val missionType: MissionType
)

/** Удобный тип ответа для будущего REST/gRPC слоя (сейчас сервер возвращает GameState). */
@Serializable
data class FleetLaunchReceipt(
    val mission: FleetMission,
    val state: GameState
)
