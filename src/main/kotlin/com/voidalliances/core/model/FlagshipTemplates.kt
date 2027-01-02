package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Именованный шаблон предзагрузки флагмана.
 *
 * Шаблон хранит желаемый состав десанта ([troops]) и эскорта ([escorts]).
 * Применение шаблона на орбите колонии за один тап догружает недостающий
 * десант со склада/казармы планеты и выгружает лишнее обратно. Число
 * шаблонов на профиль ограничивает
 * [com.voidalliances.core.balance.BalanceConfig.FlagshipTemplateRules].
 *
 * Все поля имеют безопасные дефолты, поэтому старые сейвы читаются без
 * ошибок: список шаблонов просто пуст.
 *
 * @property id стабильный идентификатор шаблона внутри профиля.
 * @property name имя, которое игрок может переименовать.
 */
@Serializable
data class FlagshipLoadoutTemplate(
    val id: String,
    val name: String,
    val troops: Map<TroopType, Int> = emptyMap(),
    val escorts: Map<ShipType, Int> = emptyMap(),
    val updatedAt: Long = 0L
) {
    /** Суммарное число единиц десанта в шаблоне. */
    val troopCount: Int
        get() = troops.values.sumOf { it.coerceAtLeast(0) }

    /** Суммарное число кораблей эскорта в шаблоне. */
    val escortCount: Int
        get() = escorts.values.sumOf { it.coerceAtLeast(0) }

    companion object {
        /** Потолок длины имени шаблона по умолчанию. */
        const val MAX_NAME_LENGTH: Int = 24

        /** Стабильный id шаблона: без случайных значений, чтобы сейв был воспроизводим. */
        fun idFor(name: String, now: Long): String =
            "tpl_" + name.lowercase()
                .map { if (it.isLetterOrDigit()) it else '_' }
                .joinToString("")
                .take(16) + "_$now"
    }
}

/**
 * Флагман в орбитальном резерве профиля.
 *
 * Носитель попадает сюда, когда у игрока не осталось колоний: он не
 * удаляется и не достаётся врагу, а ждёт новой колонии. Все поля имеют
 * безопасные дефолты для старых сейвов.
 */
@Serializable
data class FlagshipReserveEntry(
    val flagshipUid: String = "",
    val name: String = "",
    val ship: ShipType = ShipType(ShipClass.CARRIER, ShipTier.MK1),
    val veteranXp: Int = 0,
    val veteranRank: Int = 0,
    val damagePercent: Int = 100,
    val addedAt: Long = 0L,
    /** [V71b] Сохранение режима «Избегать боя» в орбитальном резерве. */
    val avoidCombat: Boolean = false,
    /** [V71b] Эскорт ангара, уведённый в безопасный резерв вместе с флагманом. */
    val escorts: Map<ShipType, Int> = emptyMap()
)
