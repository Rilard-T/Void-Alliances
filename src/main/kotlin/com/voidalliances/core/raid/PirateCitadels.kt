package com.voidalliances.core.raid

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.PirateCitadel
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarSystem
import kotlin.math.hypot
import kotlin.math.roundToLong
import kotlin.random.Random

/**
 * Детерминированные операции с пиратскими цитаделями в межзвёздном пространстве.
 *
 * Цитадели рождаются из `seed` мира и номера временного окна, поэтому один и
 * тот же сейв всегда даёт один и тот же набор целей: здесь нет `Math.random()`.
 * Игрок видит цель только после сканирования межзвёздья Сканером.
 */
object PirateCitadelOps {

    /** Сколько временных окон назад ещё может жить цитадель. */
    private const val WINDOW_LOOKBACK = 2

    /**
     * Детерминированный набор живых цитаделей на момент [now].
     *
     * Для текущего и [WINDOW_LOOKBACK] предыдущих окон генерируется от `seed`
     * фиксированное число целей с координатами между системами. Живые цели
     * сортируются от новых к старым и обрезаются по
     * [BalanceConfig.PirateCitadelRules.maxActive].
     */
    fun generate(
        state: GameState,
        now: Long,
        rules: BalanceConfig.PirateCitadelRules
    ): List<PirateCitadel> {
        val window = rules.spawnWindowMs.coerceAtLeast(60_000L)
        val systems = state.systems
        if (systems.size < 2) return emptyList()
        val currentWindow = now / window
        val minX = systems.minOf { it.x }
        val maxX = systems.maxOf { it.x }
        val minY = systems.minOf { it.y }
        val maxY = systems.maxOf { it.y }
        val seed = state.worldSeed

        val generated = mutableListOf<Pair<Long, PirateCitadel>>()
        for (k in (currentWindow - WINDOW_LOOKBACK)..currentWindow) {
            if (k < 0L) continue
            val rng = Random(seed xor (k * 0x9E3779B97F4A7C15uL.toLong()))
            val count = (rules.minActive + rng.nextInt(rules.maxActive - rules.minActive + 1))
                .coerceIn(1, rules.maxActive.coerceAtLeast(1))
            repeat(count) { index ->
                val gx = minX + (maxX - minX) * (0.15 + 0.7 * rng.nextDouble())
                val gy = minY + (maxY - minY) * (0.15 + 0.7 * rng.nextDouble())
                // Цитадель висит между системами: слишком близкие точки к звезде
                // считаются «в системе» и сдвигаются к центру галактики-графа.
                val (px, py) = pushBetweenSystems(gx, gy, systems)
                rng.nextInt(3)
                val geoRing = com.voidalliances.core.balance.WorldDifficulty.ringOfCoordinates(
                    px,
                    py,
                    state.balanceConfig.worldDifficulty
                )
                val tier = when (geoRing) {
                    com.voidalliances.core.balance.DifficultyRing.RING_1 -> 1
                    com.voidalliances.core.balance.DifficultyRing.RING_2 -> 2
                    com.voidalliances.core.balance.DifficultyRing.RING_3 -> 3
                }
                val ttlSpan = (rules.ttlMaxMs - rules.ttlMinMs).coerceAtLeast(0L)
                val ttl = rules.ttlMinMs.coerceAtLeast(60_000L) +
                    (rng.nextDouble() * ttlSpan).roundToLong()
                val expiresAt = k * window + ttl
                if (expiresAt <= now) return@repeat
                val tierFactor = when (tier) {
                    1 -> 0.85
                    2 -> 1.05
                    else -> 1.30
                }
                val hourly = com.voidalliances.core.economy.Economy.referenceHourlyIncome(state)
                val scaled = com.voidalliances.core.economy.Economy.scaledAnomalyReward(
                    hours = state.balanceConfig.rewardScaling.pulsarCitadelHours * tierFactor,
                    referenceHourly = hourly,
                    config = state.balanceConfig,
                    crystalWeight = 1.25
                )
                generated += (k * 100L + index) to PirateCitadel(
                    id = "cit_${k}_$index",
                    name = nameFor(tier),
                    gx = px,
                    gy = py,
                    powerTier = tier,
                    discoveredByPlayer = false,
                    expiresAtMs = expiresAt,
                    cleared = false,
                    rewardMetal = maxOf(Math.floor(rules.rewardMetalBase * tierFactor), scaled.metal),
                    rewardGas = maxOf(Math.floor(rules.rewardGasBase * tierFactor), scaled.gas),
                    rewardCrystal = maxOf(Math.floor(rules.rewardCrystalBase * tierFactor), scaled.crystals),
                    rewardVc = (rules.rewardVcBase + tier).coerceAtMost(rules.rewardVcCap.coerceAtLeast(0L)),
                    bonusFlagshipXp = rules.flagshipXpBonus.coerceAtLeast(0) + tier * 10
                )
            }
        }
        // Флаги игрока (раскрыта/зачищена) переезжают с прошлого снимка по id.
        val known = state.pirateCitadels.associateBy { it.id }
        val merged = generated
            .sortedByDescending { it.first }
            .map { (_, citadel) ->
                val previous = known[citadel.id]
                if (previous == null) citadel else citadel.copy(
                    discoveredByPlayer = previous.discoveredByPlayer || citadel.discoveredByPlayer,
                    cleared = previous.cleared
                )
            }
            .filter { it.isActiveAt(now) && it.id !in state.clearedCitadelIds }
            .distinctBy { it.id }
        return merged.take(rules.maxActive.coerceAtLeast(1)).sortedBy { it.id }
    }

    /** Спавн/обновление списка цитаделей в состоянии мира. */
    fun refresh(
        state: GameState,
        now: Long,
        rules: BalanceConfig.PirateCitadelRules
    ): GameState {
        if (state.systems.size < 2) return state
        val fresh = generate(state, now, rules)
        if (fresh == state.pirateCitadels) return state
        return state.copy(pirateCitadels = fresh)
    }

    /**
     * Раскрытие ближайшей скрытой цитадели Сканером колонии [planetId].
     *
     * Требует построенный Сканер (уровень от [BalanceConfig.PirateCitadelRules.requiredScannerLevel])
     * и уважает кулдаун сканирования по планете. Ближайшая цель выбирается по
     * расстоянию от системы колонии; при равенстве — по id (детерминизм).
     */
    fun scan(
        state: GameState,
        planetId: String,
        now: Long,
        rules: BalanceConfig.PirateCitadelRules
    ): GameState {
        val planet = state.planets.firstOrNull { it.id == planetId }
        if (planet == null || planet.ownerId != state.player.id) {
            throw GameException(GameErrorCode.NOT_FOUND, "Колония не найдена или не принадлежит игроку")
        }
        if (planet.scannerLevel < rules.requiredScannerLevel) {
            throw GameException(
                GameErrorCode.INVALID_REQUEST,
                "Нужен Сканер ур. ${rules.requiredScannerLevel} (сейчас ${planet.scannerLevel})"
            )
        }
        val readyAt = state.deepScanCooldowns[planetId] ?: 0L
        if (now < readyAt) {
            val seconds = ((readyAt - now) / 1000L).coerceAtLeast(1L)
            throw GameException(GameErrorCode.INVALID_REQUEST, "Сканер перезаряжается: $seconds с")
        }
        val origin = state.system(planet.systemId)
            ?: throw GameException(GameErrorCode.NOT_FOUND, "Система колонии не найдена")
        val hidden = state.pirateCitadels
            .filter { !it.discoveredByPlayer && it.isActiveAt(now) }
            .sortedWith(compareBy({ distanceFrom(origin, it) }, { it.id }))
        if (hidden.isEmpty()) {
            throw GameException(GameErrorCode.NOT_FOUND, "В межзвёздье нет скрытых цитаделей")
        }
        val target = hidden.first()
        val revealed = state.pirateCitadels.map {
            if (it.id == target.id) it.copy(discoveredByPlayer = true) else it
        }
        return state.copy(
            pirateCitadels = revealed,
            deepScanCooldowns = state.deepScanCooldowns + (planetId to now + rules.scanCooldownMs)
        )
    }

    /** Раскрытая живая цитадель по id. */
    fun revealed(state: GameState, citadelId: String, now: Long): PirateCitadel? =
        state.pirateCitadels.firstOrNull {
            it.id == citadelId && it.discoveredByPlayer && it.isActiveAt(now)
        }

    /** Пометить цитадель зачищенной и убрать её из мира (с ограничением истории до 64 ID). */
    fun clear(state: GameState, citadelId: String): GameState = state.copy(
        pirateCitadels = state.pirateCitadels.filterNot { it.id == citadelId },
        clearedCitadelIds = (state.clearedCitadelIds + citadelId).toList().takeLast(MAX_CLEARED_HISTORY).toSet()
    )

    private const val MAX_CLEARED_HISTORY = 64

    /**
     * [V71b] Масштабируемый флот охраны цитадели по 3 кольцам сложности и прогрессу игрока.
     */
    fun guardFleet(citadel: PirateCitadel, state: GameState): Map<ShipType, Int> =
        com.voidalliances.core.balance.WorldDifficulty.citadelGuardFleet(
            citadel = citadel,
            playerBaselinePower = com.voidalliances.core.balance.WorldDifficulty.typicalPlayerFleetPower(state),
            rules = state.balanceConfig.worldDifficulty
        )

    /**
     * Детерминированный флот охраны цитадели по её силе (совместимость без [GameState]).
     */
    fun guardFleet(citadel: PirateCitadel): Map<ShipType, Int> =
        com.voidalliances.core.balance.WorldDifficulty.citadelGuardFleet(
            citadel = citadel,
            playerBaselinePower = com.voidalliances.core.balance.WorldDifficulty.typicalPlayerFleetPower(
                playerMaxHq = when (citadel.powerTier.coerceIn(1, 3)) {
                    1 -> 2
                    2 -> 4
                    else -> 6
                }
            )
        )

    /** Дистанция в единицах карты от системы до точки межзвёздья. */
    fun distanceFrom(system: StarSystem, citadel: PirateCitadel): Double =
        hypot(citadel.gx - system.x, citadel.gy - system.y)

    /** Русское имя цитадели по силе охраны. */
    private fun nameFor(tier: Int): String = when (tier.coerceIn(1, 3)) {
        1 -> "Пиратский форпост"
        2 -> "Пиратская цитадель"
        else -> "Пиратская твердыня"
    }

    /** Сдвигает точку от ближайшей системы, чтобы она лежала между звёздами. */
    private fun pushBetweenSystems(
        gx: Double,
        gy: Double,
        systems: List<StarSystem>
    ): Pair<Double, Double> {
        var px = gx
        var py = gy
        repeat(3) {
            val nearest = systems.minByOrNull { hypot(it.x - px, it.y - py) } ?: return@repeat
            val dx = px - nearest.x
            val dy = py - nearest.y
            val dist = hypot(dx, dy)
            if (dist >= 2.0) return@repeat
            val safe = if (dist < 1e-6) 1.0 else dx / dist
            val safeY = if (dist < 1e-6) 1.0 else dy / dist
            px = nearest.x + safe * 2.0
            py = nearest.y + safeY * 2.0
        }
        return px to py
    }
}
