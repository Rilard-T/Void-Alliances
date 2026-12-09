package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Варп-маяк звёздной системы.
 *
 * Маяк — стационарная постройка уровня системы (не мгновенные врата): он не
 * переносит флот, а прокладывает более короткий варп-коридор. Ускорение
 * межсистемного перелёта работает строго тогда, когда рабочие маяки есть в
 * ОБЕИХ системах — отправления и назначения.
 *
 * Все поля имеют безопасные дефолты, поэтому старые сейвы читаются без ошибок:
 * карта маяков просто пуста.
 *
 * @property systemId система, в которой стоит маяк.
 * @property ownerId владелец маяка (игрок, оплативший постройку).
 * @property integrity целостность в процентах, 100 — маяк цел.
 * @property active маяк включён (не выведен из строя и не отключён игроком).
 * @property builtAtMs игровое время постройки (UTC-мс).
 */
@Serializable
data class WarpBeaconState(
    val systemId: String = "",
    val ownerId: String = "",
    val integrity: Int = 100,
    val active: Boolean = true,
    val builtAtMs: Long = 0L
) {
    /**
     * Маяк реально ускоряет перелёт: он включён и целостность выше порога.
     * Порог задаётся [com.voidalliances.core.balance.BalanceConfig.WarpBeaconRules].
     */
    fun isOperational(integrityFloor: Int = 50): Boolean =
        active && integrity > integrityFloor

    /** Маяк повреждён: включён, но целостность упала до порога или ниже. */
    fun isDamaged(integrityFloor: Int = 50): Boolean =
        active && integrity <= integrityFloor

    companion object {
        /** Порог целостности по умолчанию: выше — маяк работает. */
        const val DEFAULT_INTEGRITY_FLOOR: Int = 50
    }
}
