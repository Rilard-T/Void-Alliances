package com.voidalliances.core.raid

import kotlinx.serialization.Serializable

/**
 * Активный (видимый) PvE-налёт пиратов.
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
    /** UTC-мс, когда пираты прибудут и налёт случится. */
    val arrivesAt: Long = 0L,
    /** Сила пиратской эскадры (уже масштабирована от развития колонии). */
    val raidPower: Int = 0,
)
