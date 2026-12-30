package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Запись в журнале событий империи.
 *
 * Сервер добавляет записи при завершении строек/найма, разведке и рейдах на
 * аномалии, боях и захвате планет, возврате флотов на базу. Клиент показывает
 * их в компактном журнале и помечает непрочитанными по локальному счётчику
 * просмотренных id, поэтому поле [read] не является источником истины.
 */
@Serializable
enum class EmpireEventKind(val displayName: String) {
    BUILDING_COMPLETED("СТРОЙКА ЗАВЕРШЕНА"),
    SHIP_BUILT("КОРАБЛИ ПОСТРОЕНЫ"),
    TROOP_BUILT("ДЕСАНТ НАЙМЕН"),
    ANOMALY_SCOUTED("РАЗВЕДКА АНОМАЛИИ"),
    ANOMALY_RAIDED("РЕЙД НА АНОМАЛИЮ"),
    ANOMALY_FAILED("РЕЙД ПРОВАЛЕН"),
    SPY_COMPLETED("РАЗВЕДКА ЗАВЕРШЕНА"),
    TRANSPORT_COMPLETED("ТРАНСПОРТ ВЫПОЛНЕН"),
    COLONIZATION_COMPLETED("КОЛОНИЗАЦИЯ"),
    BATTLE_WON("БОЙ ВЫИГРАН"),
    PLANET_CAPTURED("ПЛАНЕТА ЗАХВАЧЕНА"),
    BATTLE_LOST("ПОРАЖЕНИЕ"),
    FLEET_RETURNED("ФЛОТ ВЕРНУЛСЯ"),
    PIRATE_RAID("НАЛЁТ ПИРАТОВ"),
    PIRATE_RAID_WARNING("НАЛЁТ ОБНАРУЖЕН"),
    OFFLINE_SUMMARY("ОФЛАЙН-СВОДКА"),
    COLONY_REPAIRED("КОЛОНИЯ ОТРЕМОНТИРОВАНА"),
    FLEET_LAUNCHED("ФЛОТ ОТПРАВЛЕН"),
    MISSION_CANCELLED("МИССИЯ ОТМЕНЕНА"),
    DEPLOY_COMPLETED("ПЕРЕБРОСКА ВЫПОЛНЕНА"),
    ORBITAL_DEFENSE_BUILT("ОБОРОНА ПОСТРОЕНА"),
    /** ИИ-кандидат вступил в альянс по детерминированному расписанию. */
    ALLIANCE_MEMBER_JOINED("НОВЫЙ УЧАСТНИК АЛЬЯНСА"),
    /** ИИ-союзники усилили гарнизон при налёте. */
    ALLIANCE_SUPPORT("ПОДДЕРЖКА АЛЬЯНСА"),
    /** Шаг необязательного пролога-обучения выполнен. */
    PROLOGUE_STEP("ШАГ ПРОЛОГА"),
    /** Контракт NPC-связного сдан: награда и репутация начислены. */
    CONTRACT_COMPLETED("КОНТРАКТ СДАН"),
    /** Контракт NPC-связного отклонён: слот свободен, запущен кулдаун. */
    CONTRACT_DECLINED("КОНТРАКТ ОТКЛОНЁН"),
    /** [V69a] Приграничная стычка между ИИ-альянсами (в том числе за варп-реле). */
    AI_SKIRMISH("СТЫЧКА У ГРАНИЦЫ"),
    /** [V69a] Столкновение ИИ-альянса с пиратскими силами. */
    AI_PIRATE_CLASH("БОЙ С ПИРАТАМИ"),
    /** [V69a] Обнаружен приближающийся налёт ИИ-альянса на внешнюю колонию. */
    AI_RAID_WARNING("НАЛЁТ АЛЬЯНСА: УГРОЗА"),
    /** [V69a] Завершившийся налёт ИИ-альянса на внешнюю колонию. */
    AI_RAID("НАЛЁТ АЛЬЯНСА")
}

@Serializable
data class EmpireEvent(
    val id: String,
    val timestamp: Long = 0L,
    val kind: EmpireEventKind = EmpireEventKind.BUILDING_COMPLETED,
    val title: String = "",
    val detail: String = "",
    val planetId: String? = null,
    val battleId: String? = null,
    val anomalyId: String? = null
)