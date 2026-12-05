package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Косметическая экипировка игрока.
 *
 * Все поля — только визуальные ключи ассетов (текстуры/шейдеры). Сервер
 * сохраняет их и раздаёт другим клиентам, но боевые и экономические формулы
 * эти поля не читают. `null` означает «использовать дефолтный вид».
 *
 * Поля planetAtmoId, planetNightLightsId, planetOrbitalRingId применяются
 * кOwned-планетам игрока (атмосферы, ночные огни городов, орбитальные кольца/лифты).
 * Поля starSpectrumId, starCoronaId, binarySystemId, nebulaGlowId применяются
 * кOwned-звёздным системам (спектры звёзд, короны, двойные звёзды, свечение туманностей).
 */
@Serializable
data class CosmeticLoadout(
    val shipSkinId: String? = null,
    val engineTrailId: String? = null,
    val shieldVfxId: String? = null,
    val weaponVfxId: String? = null,
    val avatarFrameId: String? = null,
    val planetMonumentId: String? = null,
    val planetAtmosphereId: String? = null,
    val planetNightLightsId: String? = null,
    val planetOrbitalRingId: String? = null,
    val starSpectrumId: String? = null,
    val starCoronaId: String? = null,
    val binarySystemId: String? = null,
    val nebulaGlowId: String? = null
)

/**
 * Профиль игрока.
 *
 * @property voidCores — «пустотные ядра», зарабатываются квестами/событиями,
 *   тратятся на ускорение строек и другие игровые действия. Не покупаются
 *   за реальные деньги (это важно для отсутствия pay-to-win).
 * @property stellarCredits — премиальная валюта, зарезервированная ТОЛЬКО
 *   под косметику. Она не может ускорять стройки, увеличивать добычу или
 *   влиять на бой — это проверяется сервером на уровне API.
 */
@Serializable
data class PlayerProfile(
    val id: String,
    val nickname: String,
    val allianceTag: String? = null,
    val faction: Faction,
    val voidCores: Long = 0L,
    val stellarCredits: Long = 0L,
    val cosmetics: CosmeticLoadout = CosmeticLoadout(),
    /**
     * Родная (стартовая) система игрока.
     *
     * Планеты этой системы нельзя захватить: даже выигранный штурм оставляет
     * их за владельцем (защита от game over). `null` — у старых сейвов и NPC
     * метки нет, тогда сервер берёт систему столицы по `capitalFaction`.
     */
    val homeSystemId: String? = null
)
