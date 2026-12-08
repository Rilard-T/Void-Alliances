package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Правила флагмана-авианосца по образцу Galaxy on Fire: Alliances.
 *
 * Флагман — не просто «ещё один корабль»: это носитель с ангаром, в который
 * грузятся малые боевые корабли. Вместимость ангара зависит от тира самого
 * флагмана, а каждый загруженный корабль занимает место по своему классу и тиру.
 *
 * Таблица (в слотах ангара):
 *
 * | класс        | MK1 | MK2 | MK3 |
 * |--------------|-----|-----|-----|
 * | INTERCEPTOR  |  1  |  2  |  3  |
 * | FIGHTER      |  2  |  4  |  6  |
 * | BOMBER       |  3  |  6  |  9  |
 * | CARRIER      |  —  |  —  |  —  |  (это сам флагман)
 * | CARGO        |  —  |  —  |  —  |  (транспорт летит отдельным юнитом)
 *
 * Вместимость ангара: MK1 = 8, MK2 = 12, MK3 = 18 слотов (см. [capacitySlots]).
 * Значения можно переопределить через `BalanceConfig.flagship`.
 *
 * Транспорт (`CARGO`) в ангар не грузится: он самостоятельная единица движения
 * со своим таймером и анимацией на карте. Авианосец тоже не грузится в ангар —
 * он и есть флагман.
 */
object FlagshipHangar {

    /** Сколько слотов даёт ангар флагмана каждого тира. */
    fun capacitySlots(tier: ShipTier): Int = when (tier) {
        ShipTier.MK1 -> 8
        ShipTier.MK2 -> 12
        ShipTier.MK3 -> 18
    }

    /** Базовое место корабля класса в ангаре (до множителя тира). */
    fun classSlots(hull: ShipClass): Int = when (hull) {
        ShipClass.INTERCEPTOR -> 1
        ShipClass.FIGHTER -> 2
        ShipClass.BOMBER -> 3
        // Флагман и транспорт в ангар не помещаются — для них места нет.
        ShipClass.CARRIER -> 0
        ShipClass.CARGO -> 0
    }

    /** Множитель места по тиру: MK2 вдвое, MK3 втрое дороже MK1 того же класса. */
    fun tierFactor(tier: ShipTier): Int = when (tier) {
        ShipTier.MK1 -> 1
        ShipTier.MK2 -> 2
        ShipTier.MK3 -> 3
    }

    /** Сколько слотов ангара занимает один такой корабль. */
    fun slotCost(ship: ShipType): Int = classSlots(ship.hull) * tierFactor(ship.tier)

    /** Может ли этот корабль вообще находиться в ангаре флагмана. */
    fun isHangarCapable(ship: ShipType): Boolean = slotCost(ship) > 0

    /** Занятые слоты для набора кораблей. */
    fun usedSlots(escorts: Map<ShipType, Int>): Int =
        escorts.entries.sumOf { (ship, count) -> slotCost(ship) * count.coerceAtLeast(0) }

    fun freeSlots(tier: ShipTier, escorts: Map<ShipType, Int>): Int =
        (capacitySlots(tier) - usedSlots(escorts)).coerceAtLeast(0)

    /**
     * Проверка загрузки: null — можно грузить, иначе понятная причина отказа.
     * Транспорт и второй авианосец отклоняются отдельным сообщением.
     */
    fun validateLoad(flagshipTier: ShipTier, escorts: Map<ShipType, Int>): String? {
        escorts.forEach { (ship, count) ->
            if (count <= 0) return null
            if (ship.hull == ShipClass.CARGO) {
                return "Транспорт не грузится в ангар: он летит отдельным юнитом"
            }
            if (ship.hull == ShipClass.CARRIER) {
                return "В ангар можно грузить только малые боевые корабли"
            }
        }
        val used = usedSlots(escorts)
        val capacity = capacitySlots(flagshipTier)
        return if (used > capacity) {
            "Ангар переполнен: занято $used из $capacity слотов"
        } else {
            null
        }
    }

    /** Влезет ли ещё [count] таких кораблей к уже загруженным [escorts]. */
    fun fits(flagshipTier: ShipTier, escorts: Map<ShipType, Int>, ship: ShipType, count: Int = 1): Boolean {
        if (!isHangarCapable(ship) || count <= 0) return false
        return usedSlots(escorts) + slotCost(ship) * count <= capacitySlots(flagshipTier)
    }
}

/**
 * Апгрейд существующего флагмана на следующий тир (MK1 → MK2 → MK3).
 *
 * Второй флагман не создаётся: один и тот же корабль меняет тир, поэтому
 * лимит флагманов ([com.voidalliances.core.balance.BalanceConfig.FlagshipRules])
 * не затрагивается. Стоимость — строго разница цен тиров по каталогу
 * ([ShipCatalog.cost]): игрок доплачивает только разницу, а не полную цену.
 */
object FlagshipUpgrade {

    /** Следующий тир или null, если достигнут максимум. */
    fun nextTier(tier: ShipTier): ShipTier? = when (tier) {
        ShipTier.MK1 -> ShipTier.MK2
        ShipTier.MK2 -> ShipTier.MK3
        ShipTier.MK3 -> null
    }

    /** Тот же корабль (с сохранением скина) на следующем тире. */
    fun upgradedOrNull(ship: ShipType): ShipType? =
        nextTier(ship.tier)?.let { ship.copy(tier = it) }

    /**
     * Стоимость апгрейда: `cost(nextTier) - cost(currentTier)` по каждому
     * ресурсу строительства, минимум `0` (скидка не возвращает ресурсы).
     */
    fun cost(current: ShipType, nextTier: ShipTier): Resources {
        val from = ShipCatalog.cost(current.hull, current.tier)
        val to = ShipCatalog.cost(current.hull, nextTier)
        return Resources(
            metal = (to.metal - from.metal).coerceAtLeast(0.0),
            gas = (to.gas - from.gas).coerceAtLeast(0.0),
            crystals = (to.crystals - from.crystals).coerceAtLeast(0.0)
        )
    }
}

/**
 * Индивидуальные имена флагманов: один конкретный носитель = один `flagshipId`.
 *
 * `flagshipId` строится из планеты остановки и типа корабля
 * (`$planetId:CARRIER_MK1`): именно так уже адресуется [FlagshipLoad.id],
 * поэтому переименование в одном окне не трогает остальные флагманы империи.
 * Апгрейд тира переносит имя на новый ключ ([migrated]), так что имя
 * переживает `MK1 -> MK2 -> MK3`. Всё детерминировано, без случайных значений.
 */
object FlagshipNames {

    /** Имя по умолчанию, если игрок ещё не назвал носитель. */
    const val DEFAULT: String = "ФЛАГМАН"

    /** Идентификатор конкретного флагмана на орбите планеты остановки. */
    fun key(planetId: String, ship: ShipType): String = "$planetId:${ship.blueprint.id}"

    /** Планета остановки, зашитая в [flagshipId], или null для чужого ключа. */
    fun planetIdOf(flagshipId: String): String? =
        flagshipId.substringBefore(':', "").takeIf { it.isNotBlank() && flagshipId.contains(':') }

    /** Очищенное имя или null, если после обрезки оно слишком короткое. */
    fun normalize(raw: String): String? = raw
        .trim()
        .replace('\n', ' ')
        .replace(Regex("\\s+"), " ")
        .take(24)
        .takeIf { it.length >= 2 }

    /** Имя конкретного флагмана: личное, затем общее из профиля, затем дефолт. */
    fun nameOf(profile: PlayerProfile, planetId: String, ship: ShipType): String =
        profile.flagshipNames[key(planetId, ship)]?.takeIf { it.isNotBlank() }
            ?: profile.flagshipName.takeIf { it.isNotBlank() }
            ?: DEFAULT

    /** Тот же профиль с новым именем конкретного флагмана (null — имя невалидно). */
    fun renamed(profile: PlayerProfile, flagshipId: String, name: String): PlayerProfile? =
        normalize(name)?.let { clean ->
            profile.copy(flagshipNames = profile.flagshipNames + (flagshipId to clean))
        }

    /** Перенос имени на новый ключ (апгрейд тира не должен терять имя). */
    fun migrated(names: Map<String, String>, fromKey: String, toKey: String): Map<String, String> {
        if (fromKey == toKey) return names
        val name = names[fromKey] ?: return names
        return (names - fromKey) + (toKey to name)
    }
}

/**
 * Готовый флот для быстрой отправки: флагман + его ангар.
 *
 * Пресеты хранятся в [GameState.fleetPresets] и позволяют отправлять 2 и более
 * флотов одним действием, не пересчитывая каждый корабль вручную.
 */
@Serializable
data class FleetPreset(
    val id: String,
    val name: String,
    val homePlanetId: String,
    val flagship: ShipType = ShipType(ShipClass.CARRIER, ShipTier.MK1),
    /** Малые боевые корабли в ангаре флагмана. */
    val escorts: Map<ShipType, Int> = emptyMap(),
    /** Десант, который идёт с флотом (высадка только после победы на орбите). */
    val troops: Map<TroopType, Int> = emptyMap(),
    val cargo: Resources = Resources(),
    val updatedAt: Long = 0L
) {
    /** Полный состав флота: флагман всегда один плюс его ангар. */
    val ships: Map<ShipType, Int>
        get() {
            val result = linkedMapOf<ShipType, Int>()
            if (flagship.hull == ShipClass.CARRIER) result[flagship.blueprint] = 1
            escorts.forEach { (ship, count) ->
                if (count > 0) result[ship.blueprint] = (result[ship.blueprint] ?: 0) + count
            }
            return result
        }

    /** Ошибка состава пресета или null, если флот валиден. */
    fun validate(): String? {
        if (flagship.hull != ShipClass.CARRIER) return "В пресете должен быть флагман-авианосец"
        return FlagshipHangar.validateLoad(flagship.tier, escorts)
    }

    companion object {
        fun of(
            name: String,
            homePlanetId: String,
            flagship: ShipType,
            escorts: Map<ShipType, Int> = emptyMap(),
            troops: Map<TroopType, Int> = emptyMap(),
            now: Long = 0L
        ): FleetPreset = FleetPreset(
            id = "fleet_${name.lowercase().replace(' ', '_')}_${now}",
            name = name,
            homePlanetId = homePlanetId,
            flagship = flagship,
            escorts = escorts,
            troops = troops,
            updatedAt = now
        )
    }
}

/**
 * Состояние загруженного ангара на конкретной планете.
 *
 * Загруженные корабли физически списаны со `stationedFleet` планеты и лежат
 * здесь, пока их не выгрузят или не отправят в бой пресетом.
 */
@Serializable
data class FlagshipLoad(
    val planetId: String,
    val flagship: ShipType = ShipType(ShipClass.CARRIER, ShipTier.MK1),
    val escorts: Map<ShipType, Int> = emptyMap(),
    val updatedAt: Long = 0L
) {
    val id: String get() = "$planetId:${flagship.id}"
    val usedSlots: Int get() = FlagshipHangar.usedSlots(escorts)
    val capacitySlots: Int get() = FlagshipHangar.capacitySlots(flagship.tier)
}

/**
 * Единое место выбора визуальной модели корабля по тиру.
 *
 * Сейчас в APK есть только модели MK1, поэтому MK2/MK3 используют их как
 * заглушку. Когда появятся отдельные ассеты, достаточно добавить ключи в
 * [dedicatedModels] — логика рендера и логика игры менять не нужно.
 */
object ShipModelTiers {

    /** Тиры, для которых уже нарисована отдельная модель. */
    val dedicatedModels: Set<ShipTier> = setOf(ShipTier.MK1)

    /** Ключ модели конкретного тира, например `fighter_mk2`. */
    fun modelId(hull: ShipClass, tier: ShipTier): String =
        "${hull.name.lowercase()}_${tier.name.lowercase()}"

    /**
     * Цепочка фолбэков: MK3 → MK2 → MK1, MK2 → MK1, MK1 → MK1.
     * Рендер берёт первый существующий в ассетах ключ.
     */
    fun fallbackChain(tier: ShipTier): List<ShipTier> = when (tier) {
        ShipTier.MK1 -> listOf(ShipTier.MK1)
        ShipTier.MK2 -> listOf(ShipTier.MK2, ShipTier.MK1)
        ShipTier.MK3 -> listOf(ShipTier.MK3, ShipTier.MK2, ShipTier.MK1)
    }

    fun hasDedicatedModel(tier: ShipTier): Boolean = tier in dedicatedModels

    /** Итоговый ключ модели с учётом доступных ассетов (по умолчанию — MK1). */
    fun resolveModelId(hull: ShipClass, tier: ShipTier, available: Set<String>): String {
        fallbackChain(tier).forEach { candidate ->
            val id = modelId(hull, candidate)
            if (id in available) return id
        }
        return modelId(hull, ShipTier.MK1)
    }
}
