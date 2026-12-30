package com.voidalliances.core.contracts

import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * NPC-связной одного из трёх генетических видов.
 *
 * Вид задаёт тематику контрактов и «профильный» ресурс, который связной
 * закупает: Aegis Union — металл для обороны и укреплений, Vespera Pact —
 * кристаллы для сканеров и разведки, Xylar Hive — газ для добычи и
 * логистики. Механика у всех одна (поставка на склад), поэтому модель
 * остаётся простой и полностью детерминированной.
 */
@Serializable
enum class NpcBroker(
    val displayName: String,
    val geneLine: String,
    val focus: String,
    val resource: ContractResource,
) {
    AEGIS_UNION(
        displayName = "AEGIS UNION",
        geneLine = "ГЕНЕТИЧЕСКАЯ ЛИНИЯ ЩИТА",
        focus = "ОБОРОНА · УКРЕПЛЕНИЯ · MTL",
        resource = ContractResource.METAL,
    ),
    VESPERA_PACT(
        displayName = "VESPERA PACT",
        geneLine = "ГЕНЕТИЧЕСКАЯ ЛИНИЯ ПЕЛЕНГА",
        focus = "РАЗВЕДКА · СКАНИРОВАНИЕ · CRY",
        resource = ContractResource.CRYSTALS,
    ),
    XYLAR_HIVE(
        displayName = "XYLAR HIVE",
        geneLine = "ГЕНЕТИЧЕСКАЯ ЛИНИЯ ДОБЫЧИ",
        focus = "ГАЗ · ЛОГИСТИКА · ПИРАТЫ",
        resource = ContractResource.GAS,
    );

    /** Порядок вкладок и начислений всегда один и тот же. */
    companion object {
        fun ordered(): List<NpcBroker> = entries.toList()
        fun fromName(raw: String?): NpcBroker? = entries.firstOrNull { it.name == raw }
    }

    /** [V24-12] Русское имя связного для карточек и журнала событий. */
    val displayNameRu: String
        get() = when (this) {
            AEGIS_UNION -> "Союз Эгиды"
            VESPERA_PACT -> "Пакт Весперы"
            XYLAR_HIVE -> "Улей Ксилар"
        }
}

/** Ресурс, который связной принимает по контракту. */
@Serializable
enum class ContractResource(val displayName: String, val shortLabel: String) {
    METAL("МЕТАЛЛ", "MTL"),
    GAS("ГАЗ", "GAS"),
    CRYSTALS("КРИСТАЛЛЫ", "CRY")
}

/** Тематический тип контракта (влияет на текст, не на формулу награды). */
@Serializable
enum class ContractKind(val displayName: String) {
    DEFENSE("ОБОРОНА"),
    RECON("РАЗВЕДКА"),
    LOGISTICS("ЛОГИСТИКА")
}

/** Контракт либо предложен, либо уже принят и ждёт поставки. */
@Serializable
enum class ContractStatus(val displayName: String) {
    OFFERED("ПРЕДЛОЖЕН"),
    ACTIVE("ПРИНЯТ")
}

/**
 * Один контракт на слоте связного.
 *
 * Прогресс — это фактически поставленный объём: `deliveredAmount` растёт
 * только тогда, когда игрок сдаёт ресурс со склада выбранной планеты.
 * Награда выдаётся ровно один раз, при достижении [requiredAmount].
 */
@Serializable
data class NpcContract(
    val id: String = "",
    val broker: NpcBroker = NpcBroker.AEGIS_UNION,
    val kind: ContractKind = ContractKind.DEFENSE,
    val title: String = "",
    val detail: String = "",
    val resource: ContractResource = ContractResource.METAL,
    val requiredAmount: Int = 0,
    val deliveredAmount: Int = 0,
    val reward: Resources = Resources(),
    val rewardVoidCores: Long = 0L,
    val reputationGain: Int = 0,
    val status: ContractStatus = ContractStatus.OFFERED,
    val issuedAt: Long = 0L,
    val expiresAt: Long = 0L,
) {
    val remainingAmount: Int get() = (requiredAmount - deliveredAmount).coerceAtLeast(0)
    val isComplete: Boolean get() = requiredAmount > 0 && deliveredAmount >= requiredAmount
    val progressFraction: Double
        get() = if (requiredAmount <= 0) 1.0 else (deliveredAmount.toDouble() / requiredAmount).coerceIn(0.0, 1.0)

    /** Количество награды по конкретному ресурсу. */
    fun rewardAmountFor(resource: ContractResource): Double = when (resource) {
        ContractResource.METAL -> reward.metal
        ContractResource.GAS -> reward.gas
        ContractResource.CRYSTALS -> reward.crystals
    }

    /**
     * [V65g] Экономический инвариант: поставочный контракт всегда выгоден.
     * Профильный ресурс возвращается с прибылью, а суммарная награда строго
     * выше взноса (без «отдать 1274 MTL → получить 803 MTL»).
     */
    fun isEconomicallyProfitable(): Boolean =
        requiredAmount > 0 &&
            rewardAmountFor(resource) > requiredAmount.toDouble() &&
            reward.totalUnits > requiredAmount.toDouble()
}

/** Репутация и кулдаун отказа у конкретного связного. */
@Serializable
data class BrokerStanding(
    val broker: NpcBroker = NpcBroker.AEGIS_UNION,
    val reputation: Int = 0,
    val completed: Int = 0,
    val declined: Int = 0,
    /** До этого момента связной не выдаёт новые предложения после отказа. */
    val cooldownUntil: Long = 0L,
) {
    /** Уровень доверия 0..5 — только для подписи в UI. */
    val trustTier: Int get() = (reputation / 20).coerceIn(0, 5)
}

/**
 * Полная доска контрактов, которая лежит в [com.voidalliances.core.model.GameState].
 *
 * Все поля имеют безопасные дефолты: старый сейв без контрактов читается как
 * пустая доска, а сервер достраивает её при первом тике.
 */
@Serializable
data class NpcContractBoard(
    val seed: Long = 0L,
    val offers: List<NpcContract> = emptyList(),
    val standings: List<BrokerStanding> = emptyList(),
    /** Сколько контрактов уже сгенерировано — часть детерминированного seed. */
    val issuedCounter: Long = 0L,
    val replaceCount: Int = 0,
    val speedUpCount: Int = 0,
    /** Когда окно обновления само обновит предложения. */
    val refreshAt: Long = 0L,
    val lastRefreshAt: Long = 0L,
) {
    fun offer(contractId: String): NpcContract? = offers.firstOrNull { it.id == contractId }
    fun offerFor(broker: NpcBroker): NpcContract? = offers.firstOrNull { it.broker == broker }
    fun standingFor(broker: NpcBroker): BrokerStanding =
        standings.firstOrNull { it.broker == broker } ?: BrokerStanding(broker = broker)
}

/** Итог одной сдачи ресурса: сколько списано, что начислено и завершён ли контракт. */
data class ContractDelivery(
    val board: NpcContractBoard,
    val spent: Double,
    val reward: Resources,
    val rewardVoidCores: Long,
    val reputationGain: Int,
    val completed: Boolean,
    val contract: NpcContract,
)

/**
 * Чистая детерминированная логика контрактов.
 *
 * Генерация использует только [kotlin.random.Random] с явным seed — никакого
 * `Math.random()`, поэтому одинаковый seed и одинаковый счётчик выдают
 * одинаковые предложения на всех устройствах и в тестах.
 */
object Contracts {

    /** Один слот на каждого связного. */
    const val SLOT_COUNT = 3

    /** [V68] Окно обновления предложений (60 мин). */
    const val REFRESH_WINDOW_MS: Long = 60 * 60_000L

    /** Сколько живёт предложенный или принятый контракт. */
    const val CONTRACT_TTL_MS: Long = 60 * 60_000L

    /** Базовый кулдаун отказа; высокая репутация его сокращает. */
    const val DECLINE_COOLDOWN_MS: Long = 10 * 60_000L
    const val MIN_DECLINE_COOLDOWN_MS: Long = 3 * 60_000L

    /** [V68] Кулдаун связного после успешной сдачи контракта (15–60 мин). */
    const val MIN_DELIVERY_COOLDOWN_MS: Long = 15 * 60_000L
    const val MAX_DELIVERY_COOLDOWN_MS: Long = 60 * 60_000L

    /** Цена ускорения окна в VC (voidCores — «премиальные» ядра). */
    const val SPEED_UP_BASE_COST: Long = 12L
    const val SPEED_UP_STEP_COST: Long = 6L

    const val DEFAULT_SEED: Long = 0x5A17_C0DEL

    private const val MAX_REPUTATION = 200

    /** [V65g] Профильная награда ≈ 45 минут дохода империи (согласовано с V65e). */
    private const val PRIMARY_INCOME_HOURS = 0.75
    private const val SECONDARY_INCOME_HOURS = 0.35
    private const val TERTIARY_INCOME_HOURS = 0.20
    /** Потолок дохода-масштаба относительно гарантированной прибыльной базы. */
    private const val MAX_INCOME_REWARD_MULTIPLIER = 20.0
    private const val PROFIT_PRIMARY_SHARE = 0.25
    private const val SECONDARY_REWARD_SHARE = 0.35
    private const val TERTIARY_REWARD_SHARE = 0.20

    private val AEGIS_TITLES = listOf("ЩИТ ДЛЯ АВАНПОСТА", "УКРЕПЛЕНИЕ СЕКТОРА", "ПАРТИЯ БРОНИ")
    private val VESPERA_TITLES = listOf("ПЕЛЕНГ ТИШИНЫ", "СКАНИРОВАНИЕ РАЗЛОМА", "КРИСТАЛЛЫ ДЛЯ РЕЗОНАТОРА")
    private val XYLAR_TITLES = listOf("ГАЗОВЫЙ КОНВОЙ", "ЛОГИСТИЧЕСКОЕ ПЛЕЧО", "ПОДАВЛЕНИЕ ПИРАТОВ")

    /** Максимальный уровень ШТАБА среди колоний игрока (минимум 1 для формулы скейлинга). */
    fun empireHqLevel(planets: List<Planet>, playerId: String): Int =
        planets
            .filter { it.ownerId == playerId }
            .maxOfOrNull { it.hqLevel }
            ?.coerceAtLeast(1) ?: 1

    /** Множитель объёма контракта по максимальному уровню ШТАБА империи. */
    fun hqVolumeMultiplier(hqLevel: Int): Double = when (val hq = hqLevel.coerceAtLeast(1)) {
        1 -> 1.0
        2 -> 2.5
        3 -> 6.0
        4 -> 14.0
        5 -> 24.0
        else -> 24.0 + (hq - 5) * 12.0
    }

    /** Множитель объёма по уровню доверия связного (`0/5..5/5`): от 1.0× до 2.0×. */
    fun trustVolumeMultiplier(trustTier: Int): Double =
        1.0 + trustTier.coerceIn(0, 5) * 0.20

    /** Вес ресурса: металл самый массовый, кристаллы — самые редкие. */
    fun resourceVolumeFactor(resource: ContractResource): Double = when (resource) {
        ContractResource.METAL -> 1.0
        ContractResource.GAS -> 0.85
        ContractResource.CRYSTALS -> 0.70
    }

    /** Стабильный seed доски для мира: поле доски важнее seed мира. */
    fun boardSeed(board: NpcContractBoard, worldSeed: Long): Long =
        board.seed.takeIf { it != 0L }
            ?: worldSeed.takeIf { it != 0L }
            ?: DEFAULT_SEED

    /** Новая доска: три предложения и нулевая репутация у всех связных. */
    fun initial(
        seed: Long,
        now: Long,
        hqLevel: Int = 1,
        hourlyIncome: Resources? = null,
    ): NpcContractBoard {
        val base = NpcContractBoard(
            seed = seed.takeIf { it != 0L } ?: DEFAULT_SEED,
            standings = NpcBroker.ordered().map { BrokerStanding(broker = it) },
            refreshAt = now + REFRESH_WINDOW_MS,
            lastRefreshAt = now,
        )
        return generateOffers(base, now, hqLevel = hqLevel, hourlyIncome = hourlyIncome)
    }

    /**
     * Приводит доску в валидное состояние для старого сейва: заполняет seed,
     * репутацию всех видов и, если контрактов нет, выдаёт первую тройку.
     */
    fun normalize(
        board: NpcContractBoard,
        worldSeed: Long,
        now: Long,
        hqLevel: Int = 1,
        hourlyIncome: Resources? = null,
    ): NpcContractBoard {
        var next = board
        val seed = boardSeed(next, worldSeed)
        if (next.seed != seed) next = next.copy(seed = seed)
        val known = next.standings.map { it.broker }.toSet()
        val missing = NpcBroker.ordered().filter { it !in known }.map { BrokerStanding(broker = it) }
        if (missing.isNotEmpty()) next = next.copy(standings = next.standings + missing)
        // [V65g] Старые сейвы с убыточными офферами выравниваются без смены id.
        val safeOffers = next.offers.map { ensureProfitableContract(it) }
        if (safeOffers != next.offers) next = next.copy(offers = safeOffers)
        if (next.offers.isEmpty() && next.issuedCounter == 0L) {
            next = next.copy(refreshAt = 0L)
                .let { generateOffers(it, now, hqLevel = hqLevel, hourlyIncome = hourlyIncome) }
        }
        if (next.refreshAt <= 0L) next = next.copy(refreshAt = now + REFRESH_WINDOW_MS, lastRefreshAt = now)
        return next
    }

    /**
     * Догоняет окно обновления и время жизни контрактов.
     *
     * Истёкшие принятые контракты удаляются без задних начислений: награду
     * нельзя получить после срока, даже если офлайн-догон большой. Истёкшие
     * предложения заменяются только если окно обновления уже наступило.
     */
    fun advance(
        board: NpcContractBoard,
        now: Long,
        worldSeed: Long,
        hqLevel: Int = 1,
        hourlyIncome: Resources? = null,
    ): NpcContractBoard {
        var next = normalize(board, worldSeed, now, hqLevel, hourlyIncome)
        val expired = next.offers.filter { it.expiresAt in 1..now }.map { it.id }.toSet()
        if (expired.isNotEmpty()) next = next.copy(offers = next.offers.filterNot { it.id in expired })
        // Кулдаун истёк — связной сразу возвращает одно предложение, не дожидаясь
        // следующего окна. Это делает отказ предсказуемым и без «пустых» слотов.
        val cooledDown = next.standings.filter { it.cooldownUntil in 1..now }.map { it.broker }.toSet()
        if (cooledDown.isNotEmpty()) {
            next = next.copy(
                standings = next.standings.map {
                    if (it.broker in cooledDown) it.copy(cooldownUntil = 0L) else it
                },
            )
            cooledDown.forEach { broker ->
                if (next.offerFor(broker) == null) {
                    val counter = next.issuedCounter + 1
                    val contract = generate(
                        next.copy(issuedCounter = counter),
                        broker,
                        now,
                        counter,
                        hqLevel,
                        hourlyIncome
                    )
                    next = next.copy(
                        offers = (next.offers + contract).sortedBy { it.broker.ordinal },
                        issuedCounter = counter,
                    )
                }
            }
        }
        // [V68] Мгновенный авто-рефилл пустой доски разрешён только для первичной
        // инициализации (issuedCounter == 0L); после сдачи контрактов доска ждёт
        // истечения кулдауна связных или планового окна обновления.
        if (now >= next.refreshAt || (next.offers.isEmpty() && next.issuedCounter == 0L)) {
            next = refreshOffers(next, now, hqLevel = hqLevel, hourlyIncome = hourlyIncome)
        }
        return next
    }

    /** Игрок принял предложение: контракт перестаёт быть предложением. */
    fun accept(board: NpcContractBoard, contractId: String, now: Long): NpcContractBoard {
        val offer = board.offer(contractId) ?: return board
        if (offer.status != ContractStatus.OFFERED) return board
        if (offer.expiresAt in 1..now) return board
        val standing = board.standingFor(offer.broker)
        if (standing.cooldownUntil > now) return board
        val active = offer.copy(
            status = ContractStatus.ACTIVE,
            issuedAt = now,
            expiresAt = now + CONTRACT_TTL_MS,
        )
        return board.copy(offers = board.offers.map { if (it.id == contractId) active else it })
    }

    /**
     * Сдача ресурса со склада планеты. Списывается максимум доступного и
     * максимум остатка. Завершение фиксируется ровно один раз.
     */
    fun deliver(
        board: NpcContractBoard,
        contractId: String,
        available: Double,
        now: Long,
    ): ContractDelivery? {
        val offer = board.offer(contractId) ?: return null
        if (offer.status != ContractStatus.ACTIVE) return null
        if (offer.expiresAt in 1..now) return null
        val remaining = offer.remainingAmount
        if (remaining <= 0) return null
        val spend = available.coerceIn(0.0, remaining.toDouble())
        if (spend.toInt() <= 0) return null
        val delivered = (offer.deliveredAmount + spend.toInt()).coerceAtMost(offer.requiredAmount)
        val updated = offer.copy(deliveredAmount = delivered)
        val completed = updated.isComplete
        val standing = board.standingFor(offer.broker)
        val nextStanding = if (completed) {
            val cooldown = deliveryCooldownMs(standing.trustTier, offer.requiredAmount)
            standing.copy(
                reputation = (standing.reputation + offer.reputationGain).coerceAtMost(MAX_REPUTATION),
                completed = standing.completed + 1,
                cooldownUntil = now + cooldown,
            )
        } else {
            standing
        }
        val offers = if (completed) {
            board.offers.filterNot { it.id == contractId }
        } else {
            board.offers.map { if (it.id == contractId) updated else it }
        }
        return ContractDelivery(
            board = board.copy(
                offers = offers,
                standings = board.standings.map { if (it.broker == offer.broker) nextStanding else it },
            ),
            spent = spend,
            reward = if (completed) offer.reward else Resources.ZERO,
            rewardVoidCores = if (completed) offer.rewardVoidCores else 0L,
            reputationGain = if (completed) offer.reputationGain else 0,
            completed = completed,
            contract = updated,
        )
    }

    /**
     * Отказ: слот освобождается, у связного запускается кулдаун.
     *
     * Уже доставленные ресурсы не возвращаются — это осознанное правило,
     * поэтому UI предупреждает перед подтверждением. Репутация слегка падает.
     */
    fun decline(board: NpcContractBoard, contractId: String, now: Long): NpcContractBoard? {
        val offer = board.offer(contractId) ?: return null
        val standing = board.standingFor(offer.broker)
        val cooldown = declineCooldownMs(standing.reputation)
        val updatedStanding = standing.copy(
            reputation = (standing.reputation - 2).coerceAtLeast(0),
            declined = standing.declined + 1,
            cooldownUntil = now + cooldown,
        )
        return board.copy(
            offers = board.offers.filterNot { it.id == contractId },
            standings = board.standings.map { if (it.broker == offer.broker) updatedStanding else it },
        )
    }

    /**
     * Замена предложения: новый контракт того же связного, счётчик замен
     * растёт и входит в seed, поэтому результат воспроизводим.
     */
    fun replace(
        board: NpcContractBoard,
        contractId: String,
        now: Long,
        hqLevel: Int = 1,
        hourlyIncome: Resources? = null,
    ): NpcContractBoard? {
        val offer = board.offer(contractId) ?: return null
        if (offer.status != ContractStatus.OFFERED) return null
        val counter = board.issuedCounter + 1
        val replacement = generate(
            board.copy(issuedCounter = counter),
            offer.broker,
            now,
            counter,
            hqLevel,
            hourlyIncome
        )
        return board.copy(
            offers = board.offers.map { if (it.id == contractId) replacement else it },
            issuedCounter = counter,
            replaceCount = board.replaceCount + 1,
        )
    }

    /** Цена ускорения окна обновления в voidCores. */
    fun refreshCost(board: NpcContractBoard): Long =
        SPEED_UP_BASE_COST + SPEED_UP_STEP_COST * board.speedUpCount.coerceAtLeast(0)

    /**
     * Есть ли кого обновлять: связные на кулдауне не получают предложений,
     * а уже принятые (`ACTIVE`) контракты не заменяются при ускорении.
     */
    fun canSpeedUp(board: NpcContractBoard, now: Long): Boolean =
        NpcBroker.ordered().any { broker ->
            val standing = board.standingFor(broker)
            val existing = board.offerFor(broker)
            standing.cooldownUntil <= now && existing?.status != ContractStatus.ACTIVE
        }

    /**
     * Ускорение окна: окно сдвигается на текущий момент, предложения
     * пересобираются детерминированно, счётчик ускорений увеличивает цену.
     */
    fun speedUp(
        board: NpcContractBoard,
        now: Long,
        hqLevel: Int = 1,
        hourlyIncome: Resources? = null,
    ): NpcContractBoard =
        refreshOffers(
            board.copy(speedUpCount = board.speedUpCount + 1, seed = board.seed.takeIf { it != 0L } ?: DEFAULT_SEED),
            now,
            force = true,
            hqLevel = hqLevel,
            hourlyIncome = hourlyIncome,
        )

    /** Кулдаун отказа: репутация сокращает его до безопасного минимума. */
    fun declineCooldownMs(reputation: Int): Long {
        val reduction = reputation.coerceIn(0, MAX_REPUTATION) * 2_000L
        return (DECLINE_COOLDOWN_MS - reduction).coerceAtLeast(MIN_DECLINE_COOLDOWN_MS)
    }

    /** [V68] Кулдаун связного после успешной сдачи контракта: 15–60 мин по тиру доверия и объёму. */
    fun deliveryCooldownMs(trustTier: Int, requiredAmount: Int): Long {
        val tierMinutes = 15L + trustTier.coerceIn(0, 5) * 6L
        val volumeBonusMinutes = when {
            requiredAmount >= 2_000 -> 15L
            requiredAmount >= 800 -> 10L
            requiredAmount >= 300 -> 5L
            else -> 0L
        }
        return ((tierMinutes + volumeBonusMinutes) * 60_000L)
            .coerceIn(MIN_DELIVERY_COOLDOWN_MS, MAX_DELIVERY_COOLDOWN_MS)
    }

    /** Сколько ещё ждать обновления (0 — уже пора). */
    fun refreshRemainingMs(board: NpcContractBoard, now: Long): Long =
        (board.refreshAt - now).coerceAtLeast(0L)

    /**
     * Само обновление окна: предложения снимаются у всех, кроме связных на
     * кулдауне; принятые контракты остаются в своих слотах.
     */
    private fun refreshOffers(
        board: NpcContractBoard,
        now: Long,
        force: Boolean = true,
        hqLevel: Int = 1,
        hourlyIncome: Resources? = null,
    ): NpcContractBoard {
        val withWindow = board.copy(refreshAt = now + REFRESH_WINDOW_MS, lastRefreshAt = now)
        return generateOffers(withWindow, now, force, hqLevel, hourlyIncome)
    }

    private fun incomeAmount(income: Resources?, resource: ContractResource): Double =
        when (resource) {
            ContractResource.METAL -> income?.metal ?: 0.0
            ContractResource.GAS -> income?.gas ?: 0.0
            ContractResource.CRYSTALS -> income?.crystals ?: 0.0
        }

    private fun scaledContractReward(minimum: Double, incomeRate: Double, hours: Double): Double {
        val safeMinimum = minimum.coerceAtLeast(1.0)
        val target = incomeRate.coerceAtLeast(0.0) * hours
        val capped = target.coerceAtMost(safeMinimum * MAX_INCOME_REWARD_MULTIPLIER)
        return maxOf(safeMinimum, capped).roundToInt().coerceAtLeast(1).toDouble()
    }

    private fun rewardFor(
        resource: ContractResource,
        primary: Double,
        secondary: Double,
        tertiary: Double,
    ): Resources = when (resource) {
        ContractResource.METAL -> Resources(metal = primary, gas = secondary, crystals = tertiary)
        ContractResource.GAS -> Resources(metal = secondary, gas = primary, crystals = tertiary)
        ContractResource.CRYSTALS -> Resources(metal = secondary, gas = tertiary, crystals = primary)
    }

    /** Поднимает старый убыточный контракт до гарантированно прибыльной награды. */
    private fun ensureProfitableContract(contract: NpcContract): NpcContract {
        if (contract.requiredAmount <= 0 || contract.isEconomicallyProfitable()) return contract
        val required = contract.requiredAmount.toDouble()
        val fee = rewardFor(
            resource = contract.resource,
            primary = required * (1.0 + PROFIT_PRIMARY_SHARE),
            secondary = required * SECONDARY_REWARD_SHARE,
            tertiary = required * TERTIARY_REWARD_SHARE
        )
        return contract.copy(reward = fee)
    }

    private fun generateOffers(
        board: NpcContractBoard,
        now: Long,
        force: Boolean = false,
        hqLevel: Int = 1,
        hourlyIncome: Resources? = null,
    ): NpcContractBoard {
        var next = board
        NpcBroker.ordered().forEach { broker ->
            val standing = next.standingFor(broker)
            val existing = next.offerFor(broker)
            val canOffer = standing.cooldownUntil <= now
            when {
                existing != null && existing.status == ContractStatus.ACTIVE -> Unit
                !canOffer -> {
                    if (existing != null && existing.status == ContractStatus.OFFERED) {
                        next = next.copy(offers = next.offers.filterNot { it.broker == broker })
                    }
                }
                existing != null && existing.status == ContractStatus.OFFERED &&
                    existing.expiresAt > now && !force -> Unit
                else -> {
                    val counter = next.issuedCounter + 1
                    val contract = generate(
                        next.copy(issuedCounter = counter),
                        broker,
                        now,
                        counter,
                        hqLevel,
                        hourlyIncome
                    )
                    next = next.copy(
                        offers = next.offers.filterNot { it.broker == broker } + contract,
                        issuedCounter = counter,
                    )
                }
            }
        }
        // Стабильный порядок слотов: Aegis, Vespera, Xylar.
        return next.copy(offers = next.offers.sortedBy { it.broker.ordinal })
    }

    private fun generate(
        board: NpcContractBoard,
        broker: NpcBroker,
        now: Long,
        counter: Long,
        hqLevel: Int = 1,
        hourlyIncome: Resources? = null,
    ): NpcContract {
        val standing = board.standingFor(broker)
        val hq = hqLevel.coerceAtLeast(1)
        val trust = standing.trustTier
        val seed = boardSeed(board, 0L) xor
            ((broker.ordinal + 1).toLong() * 0x9E37_79B9L) xor
            (counter * 0x85EB_CA6BL)
        val rng = Random(seed)
        val baseAmount = 60 + rng.nextInt(0, 41)
        val scaledRequired = baseAmount *
            hqVolumeMultiplier(hq) *
            trustVolumeMultiplier(trust) *
            resourceVolumeFactor(broker.resource)
        val required = scaledRequired.roundToInt().coerceAtLeast(40)
        val kind = when (broker) {
            NpcBroker.AEGIS_UNION -> ContractKind.DEFENSE
            NpcBroker.VESPERA_PACT -> ContractKind.RECON
            NpcBroker.XYLAR_HIVE -> ContractKind.LOGISTICS
        }
        val titles = when (broker) {
            NpcBroker.AEGIS_UNION -> AEGIS_TITLES
            NpcBroker.VESPERA_PACT -> VESPERA_TITLES
            NpcBroker.XYLAR_HIVE -> XYLAR_TITLES
        }
        val title = titles[rng.nextInt(titles.size)]
        // [V65g] Профильная награда всегда выше взноса (×1.25..1.56+ с доверием),
        // а при известном доходе империи масштабируется согласованно с V65e.
        val rewardRatio = (1.0 + PROFIT_PRIMARY_SHARE + rng.nextInt(0, 26) / 100.0 + trust * 0.04)
            .coerceAtMost(1.62)
        val primaryMin = required * rewardRatio
        val secondaryResource = when (broker.resource) {
            ContractResource.METAL -> ContractResource.GAS
            ContractResource.GAS -> ContractResource.METAL
            ContractResource.CRYSTALS -> ContractResource.METAL
        }
        val tertiaryResource = when (broker.resource) {
            ContractResource.METAL -> ContractResource.CRYSTALS
            ContractResource.GAS -> ContractResource.CRYSTALS
            ContractResource.CRYSTALS -> ContractResource.GAS
        }
        val rewardAmount = scaledContractReward(
            minimum = primaryMin,
            incomeRate = incomeAmount(hourlyIncome, broker.resource),
            hours = PRIMARY_INCOME_HOURS
        )
        val secondary = scaledContractReward(
            minimum = required * SECONDARY_REWARD_SHARE,
            incomeRate = incomeAmount(hourlyIncome, secondaryResource),
            hours = SECONDARY_INCOME_HOURS
        )
        val tertiary = scaledContractReward(
            minimum = required * TERTIARY_REWARD_SHARE,
            incomeRate = incomeAmount(hourlyIncome, tertiaryResource),
            hours = TERTIARY_INCOME_HOURS
        )
        val reward = rewardFor(broker.resource, rewardAmount, secondary, tertiary)
        // Награда в VC скейлится плавно с HQ и доверием, но не выше цены ускорения (12 VC).
        val hqVcBase = when (hq) {
            1 -> 2L
            2 -> 3L
            3 -> 4L
            4 -> 5L
            else -> (5L + (hq - 4).coerceAtMost(3))
        }
        val trustVcBonus = ((trust + 1) / 2).toLong()
        val rewardVc = (hqVcBase + trustVcBonus + rng.nextInt(0, 2)).coerceIn(2L, 12L)
        return NpcContract(
            id = "contract_${broker.name.lowercase()}_$counter",
            broker = broker,
            kind = kind,
            title = title,
            detail = "Связной · ${broker.displayNameRu} · ДОСТАВИТЬ $required " +
                "${broker.resource.shortLabel} НА СКЛАД СВЯЗНОГО",
            resource = broker.resource,
            requiredAmount = required,
            reward = reward,
            rewardVoidCores = rewardVc,
            reputationGain = 5 + rng.nextInt(0, 4),
            status = ContractStatus.OFFERED,
            issuedAt = now,
            expiresAt = now + CONTRACT_TTL_MS,
        )
    }
}
