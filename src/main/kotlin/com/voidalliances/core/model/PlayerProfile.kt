package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/**
 * Косметическая экипировка игрока.
 *
 * Все поля — только визуальные ключи ассетов (текстуры/шейдеры). Сервер
 * сохраняет их и раздаёт другим клиентам, но боевые и экономические формулы
 * эти поля не читают. `null` означает «использовать дефолтный вид».
 */
@Serializable
data class CosmeticLoadout(
    val shipSkinId: String? = null,
    val engineTrailId: String? = null,
    val shieldVfxId: String? = null,
    val weaponVfxId: String? = null,
    val avatarFrameId: String? = null,
    val planetMonumentId: String? = null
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
    val cosmetics: CosmeticLoadout = CosmeticLoadout()
)
