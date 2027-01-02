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

    /**
     * Очищенное имя или null, если после обрезки оно слишком короткое.
     *
     * Разрешены буквы (кириллица и латиница), цифры, пробел и дефис — поэтому
     * `Echo-1` сохраняется как есть, а мусорные символы вычищаются.
     */
    fun normalize(raw: String): String? = raw
        .replace('\n', ' ')
        .replace(Regex("[^\\p{L}\\p{N} \\-]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(24)
        .trim()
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
 * Состояние конкретного носителя: повреждение после аварийного варпа и ремонт.
 *
 * Флагман никогда не теряется навсегда: при поражении он уходит в аварийный
 * варп на свою ближайшую колонию с [damagePercent] = 100 и не может вылетать
 * в бой, пока ремонт не завершён. Все поля имеют безопасные дефолты, поэтому
 * старые сейвы читаются как «носитель цел».
 */
@Serializable
data class FlagshipCondition(
    val flagshipId: String = "",
    /**
     * Стабильный уникальный идентификатор конкретного носителя.
     *
     * Не зависит от планеты и тира: имя, опыт и ранг привязаны к нему, поэтому
     * перебазирование, апгрейд и аварийный варп не теряют личность флагмана.
     * Пустая строка — безопасный дефолт для старых сейвов (uid выдаётся при
     * первом обращении через [FlagshipUids]).
     */
    val flagshipUid: String = "",
    val tier: ShipTier = ShipTier.MK1,
    /** Остаточный урон в процентах: 0 — исправен, 100 — тяжёлое повреждение. */
    val damagePercent: Int = 0,
    val repairStartedAt: Long = 0L,
    val repairCompletesAt: Long = 0L,
    /** Ветеранский ранг и опыт переживают варп и ремонт. */
    val veteranRank: Int = 0,
    val veteranXp: Int = 0,
    /**
     * [V71b] Режим «Избегать боя»: при атаке на колонию флагман с приписанным
     * ангаром автоматически уводится на ближайшую безопасную колонию (или в
     * безопасный орбитальный резерв) до начала орбитального боя, сохраняя корпус целым.
     */
    val avoidCombat: Boolean = false
) {
    val damaged: Boolean get() = damagePercent > 0

    val repairing: Boolean
        get() = repairStartedAt > 0L && repairCompletesAt > repairStartedAt

    /** Ремонт запущен и ещё не закончился на момент [now]. */
    fun isUnderRepair(now: Long): Boolean = repairing && now < repairCompletesAt

    /** Ремонт поставлен и уже завершился на момент [now]. */
    fun isRepaired(now: Long): Boolean = repairing && now >= repairCompletesAt

    /** Готов ли носитель к боевому вылету. */
    fun isCombatReady(now: Long): Boolean = !damaged || isRepaired(now)

    /** Прогресс ремонта 0..1 (1.0 — ремонт не требуется или уже завершён). */
    fun repairProgress(now: Long): Float {
        if (!damaged) return 1f
        if (!repairing) return 0f
        if (now >= repairCompletesAt) return 1f
        if (now <= repairStartedAt) return 0f
        val total = (repairCompletesAt - repairStartedAt).coerceAtLeast(1L)
        return ((now - repairStartedAt).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Тот же носитель на новом месте: ключ и тир меняются, uid, имя и
     * ветеранство остаются.
     */
    fun relocatedCopy(newFlagshipId: String, newTier: ShipTier): FlagshipCondition = copy(
        flagshipId = newFlagshipId,
        tier = newTier
    )

    /** Тот же носитель после ремонта: урон и таймеры сброшены, ветеранство сохранено. */
    fun repairedCopy(now: Long): FlagshipCondition = copy(
        damagePercent = 0,
        repairStartedAt = 0L,
        repairCompletesAt = 0L
    )

    /** Носитель сразу после аварийного варпа: тяжёлое повреждение, нужен ремонт. */
    fun warpedCopy(newFlagshipId: String, newTier: ShipTier): FlagshipCondition = copy(
        flagshipId = newFlagshipId,
        tier = newTier,
        damagePercent = 100,
        repairStartedAt = 0L,
        repairCompletesAt = 0L
    )

    companion object {
        /** Тяжёлое повреждение после аварийного варпа. */
        const val HEAVY_DAMAGE_PERCENT: Int = 100
    }
}

/**
 * Детерминированные уникальные идентификаторы носителей.
 *
 * Uid строится из id профиля, планеты, типа корабля и порядкового номера
 * копии, поэтому два носителя одного типа на одной планете получают разные
 * uid. Никаких случайных чисел: результат воспроизводим от сейва.
 */
object FlagshipUids {

    /** Стабильный uid конкретного носителя (slot 0 — первый на планете). */
    fun uid(profileId: String, planetId: String, ship: ShipType, slot: Int = 0): String {
        val raw = "$profileId|$planetId|${ship.id}|${slot.coerceAtLeast(0)}"
        var hash = 0xcbf29ce484222325uL
        raw.forEach { ch ->
            hash = hash xor ch.code.toULong()
            hash *= 0x100000001b3uL
        }
        return "fs_" + hash.toString(16).padStart(16, '0')
    }
}

/**
 * Доступ к состоянию носителей по ключу `flagshipId`
 * (`planetId:ShipType.id`, см. [FlagshipNames]).
 *
 * Второй и следующие носители того же типа на одной планете получают ключ
 * с суффиксом `#2`, `#3` и т. д. ([keyFor]), поэтому метаданные разных
 * кораблей не перетирают друг друга.
 */
object FlagshipConditions {

    fun key(planetId: String, ship: ShipType): String = FlagshipNames.key(planetId, ship)

    /** Ключ носителя с порядковым номером: 0 — базовый, 1+ — суффикс `#N`. */
    fun keyFor(planetId: String, ship: ShipType, slot: Int): String {
        val base = key(planetId, ship)
        return if (slot <= 0) base else "$base#${slot + 1}"
    }

    /** Состояние носителя по порядковому номеру на орбите планеты. */
    fun ofSlot(profile: PlayerProfile, planetId: String, ship: ShipType, slot: Int): FlagshipCondition {
        val key = keyFor(planetId, ship, slot)
        return profile.flagshipConditions[key] ?: FlagshipCondition(
            flagshipId = key,
            flagshipUid = FlagshipUids.uid(profile.id, planetId, ship, slot),
            tier = ship.tier
        )
    }

    /** Состояние носителя: сохранённое или «цел» для старых сейвов. */
    fun of(profile: PlayerProfile, planetId: String, ship: ShipType): FlagshipCondition {
        val key = key(planetId, ship)
        return profile.flagshipConditions[key] ?: FlagshipCondition(flagshipId = key, tier = ship.tier)
    }

    fun isCombatReady(profile: PlayerProfile, planetId: String, ship: ShipType, now: Long): Boolean =
        of(profile, planetId, ship).isCombatReady(now)

    /** Профиль с заменённым состоянием одного носителя. */
    fun with(profile: PlayerProfile, condition: FlagshipCondition): PlayerProfile =
        profile.copy(flagshipConditions = profile.flagshipConditions + (condition.flagshipId to condition))

    /**
     * Снимает отметку повреждения у носителей, чей ремонт уже завершился.
     * Детерминированно от [now]; вызывается сервером на каждом мутировании.
     */
    fun swept(profile: PlayerProfile, now: Long): PlayerProfile {
        if (profile.flagshipConditions.isEmpty()) return profile
        var changed = false
        val updated = profile.flagshipConditions.mapValues { (_, condition) ->
            if (condition.damaged && condition.isRepaired(now)) {
                changed = true
                condition.repairedCopy(now)
            } else {
                condition
            }
        }
        return if (changed) profile.copy(flagshipConditions = updated) else profile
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
    val updatedAt: Long = 0L,
    /**
     * Десант, загруженный по применённому шаблону предзагрузки.
     * Пустая карта — безопасный дефолт для старых сейвов.
     */
    val troops: Map<TroopType, Int> = emptyMap()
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
