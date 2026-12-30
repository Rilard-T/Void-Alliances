package com.voidalliances.core.contracts

import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Resources
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Контракты NPC-связных: детерминизм, прогресс и награды, отказ с кулдауном,
 * ускорение окна за VC, истечение срока и обратная совместимость сейвов.
 */
class ContractsTest {

    private var now: Long = 1_700_000_000_000L

    private fun server(state: GameState = GameStateSeed.newGame(now)) =
        LocalAuthoritativeServer(clock = { now }, seed = state)

    private fun seedWithCores(cores: Long): GameState =
        GameStateSeed.newGame(now).let { it.copy(player = it.player.copy(voidCores = cores)) }

    @Test
    fun `generation replacement and refresh are deterministic by seed`() {
        val first = Contracts.initial(42L, now)
        val second = Contracts.initial(42L, now)
        assertEquals(first, second)
        assertEquals(NpcBroker.ordered(), first.offers.map { it.broker })
        assertTrue(first.offers.all { it.requiredAmount in 40..200 })

        val offer = first.offers.first()
        val replacedA = Contracts.replace(first, offer.id, now)!!
        val replacedB = Contracts.replace(first, offer.id, now)!!
        assertEquals(replacedA, replacedB)
        assertEquals(first.issuedCounter + 1, replacedA.issuedCounter)
        assertEquals(1, replacedA.replaceCount)

        val spedA = Contracts.speedUp(first, now)
        val spedB = Contracts.speedUp(first, now)
        assertEquals(spedA, spedB)
        assertEquals(first.speedUpCount + 1, spedA.speedUpCount)
        assertEquals(now + Contracts.REFRESH_WINDOW_MS, spedA.refreshAt)
        // Другой seed даёт другой набор предложений.
        assertTrue(Contracts.initial(43L, now).offers != first.offers)
    }

    @Test
    fun `different seeds produce different offers and ids`() {
        val a = Contracts.initial(1L, now).offers.map { it.id to it.title }
        val b = Contracts.initial(2L, now).offers.map { it.id to it.title }
        assertTrue(a != b)
    }

    @Test
    fun `partial delivery tracks progress without paying reward early`() = runTest {
        val board = Contracts.initial(7L, now)
        val offered = board.offers.first()
        val accepted = Contracts.accept(board, offered.id, now)
        assertEquals(ContractStatus.ACTIVE, accepted.offer(offered.id)?.status)

        val half = offered.requiredAmount / 2.0
        val partial = Contracts.deliver(accepted, offered.id, half, now)
        assertNotNull(partial)
        assertTrue(!partial.completed)
        assertEquals(half.toInt(), partial.board.offer(offered.id)?.deliveredAmount)
        assertEquals(Resources.ZERO, partial.reward)
        assertEquals(0L, partial.rewardVoidCores)
        // Завершающая поставка выдаёт награду ровно один раз.
        val rest = Contracts.deliver(partial.board, offered.id, 1_000.0, now)!!
        assertTrue(rest.completed)
        assertNull(rest.board.offer(offered.id))
        assertEquals(offered.reward, rest.reward)
        assertEquals(offered.rewardVoidCores, rest.rewardVoidCores)
        assertNull(Contracts.deliver(rest.board, offered.id, 1_000.0, now))
    }

    @Test
    fun `accept deliver pays planet store grants rewards and raises reputation`() = runTest {
        val game = server()
        val before = game.getPlayerState()
        val planetBefore = before.planets.first { it.ownerId == before.player.id }
        val board = before.contracts
        val offer = board.offers.first { it.broker == NpcBroker.AEGIS_UNION }
        val coresBefore = game.getPlayerState().player.voidCores

        game.acceptContract(offer.id, planetBefore.id)
        val state = game.deliverContract(offer.id, planetBefore.id)
        val planetAfter = state.planet(planetBefore.id)!!
        val standing = state.contracts.standingFor(NpcBroker.AEGIS_UNION)

        assertNull(state.contracts.offer(offer.id), "сданный контракт уходит из слота")
        assertEquals(1, standing.completed)
        assertTrue(standing.reputation >= offer.reputationGain)
        assertEquals(coresBefore + offer.rewardVoidCores, state.player.voidCores)
        // Ресурс контракта списан со склада планеты, награда — туда же.
        assertEquals(
            planetBefore.resources.metal - offer.requiredAmount + offer.reward.metal,
            planetAfter.resources.metal,
            0.001,
            "взнос контракта списан со склада колонии, награда зачислена туда же",
        )
        assertTrue(planetAfter.resources.gas > planetBefore.resources.gas)
        assertTrue(state.empireEvents.any { it.kind == com.voidalliances.core.model.EmpireEventKind.CONTRACT_COMPLETED })
    }

    @Test
    fun `delivery needs an accepted contract and a stocked planet`() = runTest {
        val game = server()
        val state = game.getPlayerState()
        val offer = state.contracts.offers.first()
        val planetId = state.planets.first { it.ownerId == state.player.id }.id

        assertFailsWith<GameException> { game.deliverContract(offer.id, planetId) }
        game.acceptContract(offer.id, planetId)

        val empty = GameStateSeed.newGame(now).let { seeded ->
            seeded.copy(
                planets = seeded.planets.map { planet ->
                    if (planet.ownerId == seeded.player.id) {
                        planet.copy(resources = Resources(serverTimestamp = now))
                    } else {
                        planet
                    }
                },
            )
        }
        val poor = server(empty)
        val poorState = poor.getPlayerState()
        val poorOffer = poorState.contracts.offers.first { it.broker == offer.broker }
        val poorPlanet = poorState.planets.first { it.ownerId == poorState.player.id }
        poor.acceptContract(poorOffer.id, poorPlanet.id)
        val error = assertFailsWith<GameException> { poor.deliverContract(poorOffer.id, poorPlanet.id) }
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, error.code)
    }

    @Test
    fun `decline frees the slot starts the cooldown and blocks a new accept`() = runTest {
        val game = server()
        val before = game.getPlayerState()
        val offer = before.contracts.offers.first()
        val planetId = before.planets.first { it.ownerId == before.player.id }.id
        val state = game.declineContract(offer.id)

        assertNull(state.contracts.offer(offer.id))
        val standing = state.contracts.standingFor(offer.broker)
        assertEquals(1, standing.declined)
        assertTrue(standing.cooldownUntil > state.serverTimestamp)
        assertTrue(state.contracts.offers.none { it.broker == offer.broker })

        // До истечения кулдауна новый контракт этого связного не принимается.
        assertFailsWith<GameException> { game.acceptContract(offer.id, planetId) }

        // Кулдаун не сдвигает чужие слоты.
        assertTrue(state.contracts.offers.size >= 2)

        // После кулдауна связной снова выдаёт предложение — без ожидания окна.
        now = standing.cooldownUntil + 1
        val recovered = Contracts.advance(state.contracts, now, state.worldSeed)
        assertNotNull(recovered.offerFor(offer.broker))
        assertEquals(0L, recovered.standingFor(offer.broker).cooldownUntil)
    }

    @Test
    fun `speed up refresh charges VC and moves the refresh window`() = runTest {
        val game = server()
        val before = game.getPlayerState()
        val cost = Contracts.refreshCost(before.contracts)
        val idsBefore = before.contracts.offers.map { it.id }.toSet()

        val after = game.speedUpContractRefresh()
        assertEquals(before.player.voidCores - cost, after.player.voidCores)
        assertEquals(before.contracts.speedUpCount + 1, after.contracts.speedUpCount)
        assertEquals(after.serverTimestamp + Contracts.REFRESH_WINDOW_MS, after.contracts.refreshAt)
        // Окно сдвинулось: предложения пересобраны детерминированно.
        assertTrue(after.contracts.offers.map { it.id }.toSet() != idsBefore)
        assertTrue(after.contracts.offers.isNotEmpty())
    }

    @Test
    fun `speed up refresh fails without enough VC`() = runTest {
        val game = server(seedWithCores(0L))
        val error = assertFailsWith<GameException> { game.speedUpContractRefresh() }
        assertEquals(GameErrorCode.INSUFFICIENT_CORES, error.code)
    }

    @Test
    fun `expired contracts disappear without late rewards`() = runTest {
        val board = Contracts.initial(11L, now)
        val acceptedId = board.offers.first().id
        val accepted = Contracts.accept(board, acceptedId, now)
        assertTrue(accepted.offer(acceptedId)?.status == ContractStatus.ACTIVE)

        now += Contracts.CONTRACT_TTL_MS + 1
        val advanced = Contracts.advance(accepted, now, accepted.seed)
        assertTrue(advanced.offers.none { it.id == acceptedId })
        // Сдача после срока не начисляет награду.
        assertNull(Contracts.deliver(advanced, acceptedId, 10_000.0, now))

        // Повторный догон безопасен: просроченный контракт не возвращается.
        val again = Contracts.advance(advanced, now + Contracts.REFRESH_WINDOW_MS, accepted.seed)
        assertTrue(again.offers.none { it.id == acceptedId })
        assertEquals(ContractStatus.OFFERED, again.offers.first().status)
    }

    @Test
    fun `old save without contracts decodes with an empty board`() {
        val json = LocalAuthoritativeServer.DEFAULT_JSON
        val legacy = """{"player":{"id":"p_old","nickname":"Old","faction":"AEGIS"}}"""
        val state = json.decodeFromString(GameState.serializer(), legacy)
        assertEquals(NpcContractBoard(), state.contracts)

        val normalized = Contracts.normalize(state.contracts, 99L, now)
        assertEquals(99L, normalized.seed)
        assertEquals(NpcBroker.ordered(), normalized.offers.map { it.broker })
        assertEquals(NpcBroker.ordered(), normalized.standings.map { it.broker })
        assertTrue(normalized.refreshAt > now)
    }

    @Test
    fun `speed up on empty contract board never drains VC and stays deterministic`() = runTest {
        val base = seedWithCores(100L)
        val emptyBoard = base.contracts.copy(
            offers = emptyList(),
            issuedCounter = 0L,
            refreshAt = now + Contracts.REFRESH_WINDOW_MS,
        )
        val gameA = server(base.copy(contracts = emptyBoard))
        val gameB = server(base.copy(contracts = emptyBoard))

        val afterA = gameA.speedUpContractRefresh()
        val afterB = gameB.speedUpContractRefresh()

        assertEquals(100L, afterA.player.voidCores, "пустая доска обновляется бесплатно без списания VC")
        assertEquals(0, afterA.contracts.speedUpCount, "счётчик платных ускорений не растёт")
        assertEquals(NpcBroker.ordered(), afterA.contracts.offers.map { it.broker })
        assertEquals(afterA.contracts, afterB.contracts, "восстановление пустой доски детерминировано от seed")

        // Если все связные на кулдауне и доска пуста — VC тоже не списываются.
        val allCooldown = emptyBoard.copy(
            standings = NpcBroker.ordered().map {
                BrokerStanding(broker = it, cooldownUntil = now + Contracts.DECLINE_COOLDOWN_MS)
            },
        )
        val cooledGame = server(base.copy(contracts = allCooldown))
        val err = assertFailsWith<GameException> { cooledGame.speedUpContractRefresh() }
        assertEquals(GameErrorCode.INVALID_REQUEST, err.code)
        assertEquals(100L, cooledGame.getPlayerState().player.voidCores)
    }

    @Test
    fun `speed up when all free brokers have active contracts or window already open never drains VC`() = runTest {
        val base = seedWithCores(100L)
        val game = server(base)
        val planetId = base.planets.first { it.ownerId == base.player.id }.id

        // Принимаем все 3 контракта: ни один слот не обновится, ускорение запрещено.
        base.contracts.offers.forEach { offer ->
            game.acceptContract(offer.id, planetId)
        }
        val allActive = game.getPlayerState()
        assertTrue(!Contracts.canSpeedUp(allActive.contracts, now))
        val err = assertFailsWith<GameException> { game.speedUpContractRefresh() }
        assertEquals(GameErrorCode.INVALID_REQUEST, err.code)
        assertEquals(100L, game.getPlayerState().player.voidCores)

        // Если окно обновления уже истекло, вызов speedUpContractRefresh обновляет бесплатно.
        val openWindowGame = server(
            base.copy(contracts = base.contracts.copy(refreshAt = now - 1_000L)),
        )
        val refreshed = openWindowGame.speedUpContractRefresh()
        assertEquals(100L, refreshed.player.voidCores, "истёкшее окно не должно списывать VC")
        assertEquals(0, refreshed.contracts.speedUpCount)
        assertTrue(refreshed.contracts.offers.isNotEmpty())
    }

    @Test
    fun `faction contracts are always profitable and scale with empire hourly income`() {
        val hugeIncome = Resources(metal = 25_000.0, gas = 14_000.0, crystals = 9_000.0)
        for (hq in 1..8) {
            for (seed in listOf(1L, 7L, 77L)) {
                val board = Contracts.initial(seed, now, hqLevel = hq, hourlyIncome = hugeIncome)
                board.offers.forEach { offer ->
                    assertTrue(
                        offer.isEconomicallyProfitable(),
                        "HQ$hq seed$seed ${offer.broker}: ${offer.requiredAmount} -> ${offer.reward}"
                    )
                    assertTrue(offer.rewardAmountFor(offer.resource) > offer.requiredAmount.toDouble())
                    assertTrue(offer.reward.totalUnits > offer.requiredAmount.toDouble())
                }
            }
        }

        // Доход империи масштабирует награду, но не объём взноса; детерминизм сохранён.
        val richA = Contracts.initial(77L, now, hqLevel = 4, hourlyIncome = hugeIncome)
        val richB = Contracts.initial(77L, now, hqLevel = 4, hourlyIncome = hugeIncome)
        val baseline = Contracts.initial(77L, now, hqLevel = 4)
        assertEquals(richA, richB)
        richA.offers.zip(baseline.offers).forEach { (rich, base) ->
            assertEquals(base.requiredAmount, rich.requiredAmount)
            assertTrue(rich.reward.totalUnits > base.reward.totalUnits, "Доход масштабирует награду")
        }

        // Старый убыточный оффер выравнивается normalize без смены id.
        val badOffer = baseline.offerFor(NpcBroker.AEGIS_UNION)!!.copy(
            requiredAmount = 1_274,
            reward = Resources(metal = 803.0, gas = 267.0, crystals = 134.0)
        )
        val legacyBoard = baseline.copy(offers = listOf(badOffer))
        val fixed = Contracts.normalize(legacyBoard, 77L, now, hqLevel = 4).offer(badOffer.id)!!
        assertEquals(badOffer.id, fixed.id)
        assertTrue(fixed.isEconomicallyProfitable(), "Старый минусовой обмен исправлен: ${fixed.reward}")
        assertTrue(fixed.reward.metal > 1_274.0, "Награда MTL строго выше взноса")
    }

    @Test
    fun `contract volumes and rewards scale with empire HQ level and broker trust tier`() {
        val hq1 = Contracts.initial(seed = 77L, now = now, hqLevel = 1)
        val hq4 = Contracts.initial(seed = 77L, now = now, hqLevel = 4)
        val hq6 = Contracts.initial(seed = 77L, now = now, hqLevel = 6)

        // Полный детерминизм на одном и том же seed + HQ.
        assertEquals(hq4, Contracts.initial(seed = 77L, now = now, hqLevel = 4))

        val aegis1 = hq1.offerFor(NpcBroker.AEGIS_UNION)!!
        val aegis4 = hq4.offerFor(NpcBroker.AEGIS_UNION)!!
        val aegis6 = hq6.offerFor(NpcBroker.AEGIS_UNION)!!

        // На HQ 4 объёмы и ресурсные награды заметно выше HQ 1 (сотни/тысячи вместо ~42 MTL).
        assertTrue(aegis1.requiredAmount in 40..120, "HQ1 объём должен быть стартовым: ${aegis1.requiredAmount}")
        assertTrue(aegis4.requiredAmount >= 500, "HQ4 объём должен соответствовать экономике: ${aegis4.requiredAmount}")
        assertTrue(aegis6.requiredAmount > aegis4.requiredAmount, "HQ6 > HQ4: ${aegis6.requiredAmount} vs ${aegis4.requiredAmount}")
        assertTrue(aegis4.reward.totalUnits > aegis1.reward.totalUnits * 5.0, "ресурсная награда масштабируется с HQ")

        // Награда в VC сбалансирована: без копеечного фарма на HQ1 и без инфляции выше цены ускорения.
        assertTrue(hq1.offers.all { it.rewardVoidCores in 2L..4L }, "HQ1 VC: ${hq1.offers.map { it.rewardVoidCores }}")
        assertTrue(hq4.offers.all { it.rewardVoidCores in 5L..9L }, "HQ4 VC: ${hq4.offers.map { it.rewardVoidCores }}")
        assertTrue(hq6.offers.all { it.rewardVoidCores in 6L..12L }, "HQ6 VC: ${hq6.offers.map { it.rewardVoidCores }}")

        // Уровень доверия связного (0/5 vs 5/5) дополнительно растит объём и награду.
        val lowTrustBoard = NpcContractBoard(
            seed = 77L,
            standings = NpcBroker.ordered().map { BrokerStanding(broker = it, reputation = 0) },
        )
        val highTrustBoard = NpcContractBoard(
            seed = 77L,
            standings = NpcBroker.ordered().map { BrokerStanding(broker = it, reputation = 100) }, // trustTier == 5
        )
        val lowOffer = Contracts.normalize(lowTrustBoard, 77L, now, hqLevel = 4).offerFor(NpcBroker.AEGIS_UNION)!!
        val highOffer = Contracts.normalize(highTrustBoard, 77L, now, hqLevel = 4).offerFor(NpcBroker.AEGIS_UNION)!!
        assertTrue(highOffer.requiredAmount > lowOffer.requiredAmount, "доверие 5/5 растит объём контракта")
        assertTrue(highOffer.reward.totalUnits > lowOffer.reward.totalUnits, "доверие 5/5 растит ресурсную награду")
        assertTrue(highOffer.rewardVoidCores >= lowOffer.rewardVoidCores, "доверие 5/5 не снижает VC")
        assertTrue(highOffer.rewardVoidCores <= Contracts.SPEED_UP_BASE_COST, "VC не превышает цену ускорения окна")
    }

    @Test
    fun `server contract refresh scales new offers with empire HQ level`() = runTest {
        val base = seedWithCores(100L)
        val hq4State = base.copy(
            planets = base.planets.map { planet ->
                if (planet.ownerId != base.player.id) {
                    planet
                } else {
                    planet.copy(
                        slots = planet.slots.map { slot ->
                            if (slot.type == com.voidalliances.core.model.BuildingType.HQ) {
                                slot.copy(level = 4)
                            } else {
                                slot
                            }
                        }
                    )
                }
            },
            contracts = base.contracts.copy(refreshAt = now - 1_000L),
        )
        val game = server(hq4State)
        now += 1_000L
        val refreshed = game.getPlayerState()
        val aegis = refreshed.contracts.offerFor(NpcBroker.AEGIS_UNION)!!
        assertTrue(
            aegis.requiredAmount >= 500,
            "После обновления доски при HQ 4 заказ Aegis должен масштабироваться: ${aegis.requiredAmount}",
        )
    }
}
