package com.voidalliances.core.raid

import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import kotlinx.serialization.Serializable

/** Источник активного налёта на внешнюю колонию игрока. */
@Serializable
enum class RaidAttackerKind {
    PIRATE,
    AI_ALLIANCE
}

/**
 * Активный (видимый) PvE-налёт пиратов или приграничный налёт / штурм ИИ-альянса.
 *
 * Сервер создаёт запись заранее, за [warningLeadMs] (или 45–90 мин для штурма захвата)
 * до прибытия, и пишет предупреждение в журнал; у игрока есть окно на реакцию —
 * переброска флота, подкрепление гарнизона, увод флагмана или подготовка обороны,
 * потому что защита считается по состоянию колонии в момент `arrivesAt`.
 */
@Serializable
data class ActiveRaid(
    val id: String,
    val targetPlanetId: String,
    val targetSystemId: String,
    /** UTC-мс, когда атакующие прибудут и налёт/штурм случится. */
    val arrivesAt: Long = 0L,
    /** Сила эскадры (уже масштабирована от развития колонии). */
    val raidPower: Int = 0,
    /**
     * Налёт вызван вручную из DEV-меню и не гаснет от щита новичка.
     */
    val shieldBypass: Boolean = false,
    /** [V69a] Кто атакует: пираты по умолчанию (совместимость старых сейвов) или ИИ-альянс. */
    val attackerKind: RaidAttackerKind = RaidAttackerKind.PIRATE,
    /** [V69a] Идентификатор атакующего ИИ-альянса (пустой для пиратов). */
    val attackerAllianceId: String = "",
    /** [V69a] Подпись атакующего для журнала и сводки разведки (пустая -> «ПИРАТЫ»). */
    val attackerLabel: String = "",
    /** [V71b] Штурм на захват внешней колонии ИИ-альянсом (с носителем и десантом). */
    val isCaptureAssault: Boolean = false,
    /** [V71b] Состав штурмового флота ИИ (для честного CombatEngine и BattleReport). */
    val attackerShips: Map<ShipType, Int> = emptyMap(),
    /** [V71b] Состав десанта ИИ на захвате колонии. */
    val attackerTroops: Map<TroopType, Int> = emptyMap(),
    /** [V71b] Планета отправления штурмового флота ИИ (для возврата выживших). */
    val originPlanetId: String = "",
    /** [V71b] Лидер атакующего ИИ-альянса. */
    val attackerLeaderId: String = "",
)
