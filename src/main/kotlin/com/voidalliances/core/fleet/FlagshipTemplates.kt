package com.voidalliances.core.fleet

import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.FlagshipLoad
import com.voidalliances.core.model.FlagshipLoadoutTemplate
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType

/**
 * Именованные шаблоны предзагрузки флагмана.
 *
 * Шаблон хранит желаемый состав десанта и эскорта. Применение шаблона на
 * орбите колонии за один тап догружает недостающий десант со склада/казармы
 * планеты (в пределах вместимости и гарнизона) и выгружает лишний эскорт
 * обратно на планету. Лимит шаблонов берётся из
 * [com.voidalliances.core.balance.BalanceConfig.FlagshipTemplateRules].
 *
 * Всё считается детерминированно от состояния, без `Random`.
 */
object FlagshipTemplateOps {

    /** Лимит шаблонов для профиля: база 3, +1 при ШТАБ >= 4, +1 при ШТАБ >= 7, потолок 5. */
    fun limitFor(state: GameState): Int {
        val maxHq = state.planets
            .filter { it.ownerId == state.player.id }
            .maxOfOrNull { it.hqLevel } ?: 0
        return state.balanceConfig.flagshipTemplates.limitFor(maxHq)
    }

    private fun cleanName(raw: String, maxLength: Int): String {
        val clean = raw.trim().replace("\n", " ").take(maxLength.coerceAtLeast(2))
        if (clean.length < 2) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Имя шаблона должно быть не короче 2 символов")
        }
        return clean
    }

    /**
     * Сохраняет шаблон из текущего состава. Если шаблон с таким именем уже
     * есть — он обновляется, новый сверх лимита отклоняется.
     */
    fun save(
        state: GameState,
        name: String,
        troops: Map<TroopType, Int>,
        escorts: Map<ShipType, Int>,
        now: Long = 0L
    ): GameState {
        val rules = state.balanceConfig.flagshipTemplates
        val clean = cleanName(name, rules.maxNameLength)
        val templates = state.player.flagshipTemplates
        val existing = templates.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (existing == null && templates.size >= limitFor(state)) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Достигнут лимит шаблонов (${limitFor(state)}): удалите старый шаблон"
            )
        }
        val saved = FlagshipLoadoutTemplate(
            id = existing?.id ?: FlagshipLoadoutTemplate.idFor(clean, now),
            name = clean,
            troops = troops.filterValues { it > 0 },
            escorts = escorts.filterValues { it > 0 },
            updatedAt = now
        )
        val updated = if (existing == null) templates + saved else templates.map {
            if (it.id == existing.id) saved else it
        }
        return state.copy(player = state.player.copy(flagshipTemplates = updated))
    }

    /** Переименование шаблона без изменения состава. */
    fun rename(state: GameState, templateId: String, name: String, now: Long = 0L): GameState {
        val rules = state.balanceConfig.flagshipTemplates
        val clean = cleanName(name, rules.maxNameLength)
        val templates = state.player.flagshipTemplates
        if (templates.none { it.id == templateId }) {
            throw GameException(GameErrorCode.NOT_FOUND, "Шаблон не найден")
        }
        return state.copy(
            player = state.player.copy(
                flagshipTemplates = templates.map {
                    if (it.id == templateId) it.copy(name = clean, updatedAt = now) else it
                }
            )
        )
    }

    /** Удаление шаблона. */
    fun delete(state: GameState, templateId: String): GameState {
        val templates = state.player.flagshipTemplates
        if (templates.none { it.id == templateId }) {
            throw GameException(GameErrorCode.NOT_FOUND, "Шаблон не найден")
        }
        return state.copy(
            player = state.player.copy(
                flagshipTemplates = templates.filterNot { it.id == templateId }
            )
        )
    }

    /** Десант шаблона, обрезанный по гарнизону планеты и вместимости носителя. */
    fun resolveTroops(
        template: FlagshipLoadoutTemplate,
        garrison: Map<TroopType, Int>,
        capacity: Double
    ): Map<TroopType, Int> {
        var free = capacity
        val result = LinkedHashMap<TroopType, Int>()
        FleetLoadout.LOAD_ORDER.forEach { troop ->
            val wanted = (template.troops[troop] ?: 0).coerceAtLeast(0)
            if (wanted == 0) return@forEach
            val weight = FleetLoadout.troopWeight(troop).coerceAtLeast(1)
            val available = (garrison[troop] ?: 0).coerceAtLeast(0)
            val fits = (free / weight).toInt()
            val take = minOf(wanted, available, fits)
            if (take > 0) {
                result[troop] = take
                free -= (take * weight).toDouble()
            }
        }
        return result
    }

    /** Эскорт шаблона, обрезанный по свободным слотам ангара и флоту планеты. */
    fun resolveEscorts(
        template: FlagshipLoadoutTemplate,
        available: Map<ShipType, Int>,
        flagshipTier: com.voidalliances.core.model.ShipTier
    ): Map<ShipType, Int> {
        var free = com.voidalliances.core.model.FlagshipHangar.capacitySlots(flagshipTier)
        val result = LinkedHashMap<ShipType, Int>()
        template.escorts.entries
            .filter { (ship, count) -> count > 0 && ship.hull != ShipClass.CARRIER && ship.hull != ShipClass.CARGO }
            .sortedBy { it.key.id }
            .forEach { (ship, count) ->
                val cost = com.voidalliances.core.model.FlagshipHangar.slotCost(ship).coerceAtLeast(1)
                val availableCount = (available[ship] ?: 0).coerceAtLeast(0)
                val take = minOf(count, availableCount, free / cost)
                if (take > 0) {
                    result[ship] = take
                    free -= take * cost
                }
            }
        return result
    }

    /**
     * Применение шаблона к выбранному флагману на орбите колонии за один тап.
     *
     * Эскорт догружается с орбиты планеты и возвращается обратно, если его нет
     * в шаблоне. Десант пишется в [FlagshipLoad.troops] в пределах гарнизона
     * и вместимости носителя.
     */
    fun apply(
        state: GameState,
        templateId: String,
        planetId: String,
        flagship: ShipType,
        now: Long = 0L
    ): GameState {
        val template = state.player.flagshipTemplates.firstOrNull { it.id == templateId }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Шаблон не найден")
        if (flagship.hull != ShipClass.CARRIER) {
            throw GameException(GameErrorCode.INVALID_REQUEST, "Шаблон применяется только к флагману-носителю")
        }
        val planet = state.planets.firstOrNull { it.id == planetId }
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Планета $planetId не найдена")
        if (planet.ownerId != state.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "Планета ${planet.name} не принадлежит игроку")
        }
        if ((planet.stationedFleet[flagship] ?: 0) <= 0) {
            throw GameException(
                GameErrorCode.FLEET_UNAVAILABLE,
                "На орбите планеты ${planet.name} нет флагмана ${flagship.displayName}"
            )
        }

        val previous = state.flagshipLoads.firstOrNull {
            it.planetId == planetId && it.flagship.id == flagship.id
        }
        // Флот планеты без самого носителя: из него берём эскорт и туда же
        // возвращаем лишний эскорт шаблона.
        val orbit = planet.stationedFleet.toMutableMap()
        val currentEscorts = previous?.escorts.orEmpty()
        currentEscorts.forEach { (ship, count) ->
            if (count > 0) orbit[ship] = (orbit[ship] ?: 0) + count
        }
        val waves: Map<ShipType, Int> = orbit.filterKeys {
            it.hull != ShipClass.CARRIER && it.hull != ShipClass.CARGO
        }
        val escorts = resolveEscorts(template, waves, flagship.tier)
        escorts.forEach { (ship, count) ->
            val left = ((orbit[ship] ?: 0) - count).coerceAtLeast(0)
            if (left > 0) orbit[ship] = left else orbit.remove(ship)
        }
        // Остаток эскорта из прошлой загрузки остаётся на орбите (выгружен).
        val capacity = FleetLoadout.troopCapacity(mapOf(flagship to 1))
        val troops = resolveTroops(template, planet.garrison, capacity)

        val load = FlagshipLoad(
            planetId = planetId,
            flagship = flagship,
            escorts = escorts,
            updatedAt = now,
            troops = troops
        )
        val loads = state.flagshipLoads.filterNot {
            it.planetId == planetId && it.flagship.id == flagship.id
        } + load
        return state.copy(
            planets = state.planets.map {
                if (it.id == planetId) it.copy(stationedFleet = orbit) else it
            },
            flagshipLoads = loads,
            player = FlagshipConditions.with(
                state.player,
                FlagshipConditions.of(state.player, planetId, flagship)
            )
        )
    }

    /** Ключ носителя для шаблона — тот же, что у переименования. */
    fun flagshipKey(planetId: String, flagship: ShipType): String =
        FlagshipNames.key(planetId, flagship)

    /** Есть ли на планете носитель под шаблон. */
    fun canApply(planet: Planet): Boolean =
        planet.stationedFleet.any { (ship, count) -> ship.hull == ShipClass.CARRIER && count > 0 }
}
