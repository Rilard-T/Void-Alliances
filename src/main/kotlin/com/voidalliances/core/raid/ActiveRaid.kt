package com.voidalliances.core.raid

import kotlinx.serialization.Serializable

/** Источник активного налёта на внешнюю колонию игрока. */
@Serializable
enum class RaidAttackerKind {
    PIRATE,
    AI_ALLIANCE
}

/**
 * Активный (видимый) PvE-налёт пиратов или приграничный налёт ИИ-альянса.
 *
 * Сервер создаёт запись заранее, за [warningLeadMs] до прибытия, и пишет
 * предупреждение в журнал; у игрока есть окно на реакцию — переброска флота,
 * подкрепление гарнизона или подготовка обороны, потому что защита считается
 * по состоянию колонии в момент `arrivesAt`, а не в момент обнаружения.
 */
@Serializable
data class ActiveRaid(
    val id: String,
    val targetPlanetId: String,
    val targetSystemId: String,
    /** UTC-мс, когда атакующие прибудут и налёт случится. */
    val arrivesAt: Long = 0L,
    /** Сила эскадры (уже масштабирована от развития колонии). */
    val raidPower: Int = 0,
    /**
     * Налёт вызван вручную из DEV-меню и не гаснет от щита новичка.
     *
     * Автоматические налёты ([RaidResolver.plan]) всегда идут со значением
     * `false`: щит новичка их не планирует и снимает. Отладочный вызов должен
     * работать независимо от щита, иначе проверить предупреждение и прибытие
     * на новом мире нельзя.
     */
    val shieldBypass: Boolean = false,
    /** [V69a] Кто атакует: пираты по умолчанию (совместимость старых сейвов) или ИИ-альянс. */
    val attackerKind: RaidAttackerKind = RaidAttackerKind.PIRATE,
    /** [V69a] Идентификатор атакующего ИИ-альянса (пустой для пиратов). */
    val attackerAllianceId: String = "",
    /** [V69a] Подпись атакующего для журнала и сводки разведки (пустая -> «ПИРАТЫ»). */
    val attackerLabel: String = "",
)
