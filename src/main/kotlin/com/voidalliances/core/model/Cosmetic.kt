package com.voidalliances.core.model

import kotlinx.serialization.Serializable

/** Категория косметики. */
@Serializable
enum class CosmeticCategory {
    SHIP_SKIN,
    TRAIL_VFX,
    SHIELD_VFX,
    WEAPON_VFX,
    AVATAR_FRAME,
    MONUMENT
}

/** Редкость определяет внешний эффект и цену, но не боевую силу. */
@Serializable
enum class CosmeticRarity {
    COMMON,
    RARE,
    EPIC,
    LEGENDARY
}

/**
 * Косметический предмет.
 *
 * @property priceStellarCredits цена только в stellarCredits. voidCores здесь
 *   принципиально не принимаются: премиальная валюта не должна влиять на прогресс.
 * @property assetKey ключ текстуры/шейдера/модели в клиенте. Сервер его не
 *   интерпретирует, поэтому подмена ключа не даёт игроку никаких бонусов.
 */
@Serializable
data class CosmeticItem(
    val id: String,
    val category: CosmeticCategory,
    val name: String,
    val rarity: CosmeticRarity,
    val priceStellarCredits: Long,
    val assetKey: String
)

/** Надевает предмет в соответствующее поле лоудаута. Не трогает характеристики. */
fun CosmeticLoadout.equippedWith(item: CosmeticItem): CosmeticLoadout = when (item.category) {
    CosmeticCategory.SHIP_SKIN -> copy(shipSkinId = item.id)
    CosmeticCategory.TRAIL_VFX -> copy(engineTrailId = item.id)
    CosmeticCategory.SHIELD_VFX -> copy(shieldVfxId = item.id)
    CosmeticCategory.WEAPON_VFX -> copy(weaponVfxId = item.id)
    CosmeticCategory.AVATAR_FRAME -> copy(avatarFrameId = item.id)
    CosmeticCategory.MONUMENT -> copy(planetMonumentId = item.id)
}

/** Каталог косметики. В продакшене приходит с сервера, здесь — сид для локального. */
object CosmeticCatalog {
    val items: List<CosmeticItem> = listOf(
        CosmeticItem("skin_concordat_pearl", CosmeticCategory.SHIP_SKIN, "Жемчужина Эгиды", CosmeticRarity.RARE, 450, "skins/concordat_pearl"),
        CosmeticItem("skin_vossk_ember", CosmeticCategory.SHIP_SKIN, "Тлеющий Криос", CosmeticRarity.EPIC, 900, "skins/vossk_ember"),
        CosmeticItem("trail_ion_blue", CosmeticCategory.TRAIL_VFX, "Ионный след", CosmeticRarity.COMMON, 200, "vfx/trail_ion_blue"),
        CosmeticItem("trail_void_ribbon", CosmeticCategory.TRAIL_VFX, "Лента пустоты", CosmeticRarity.LEGENDARY, 1800, "vfx/trail_void_ribbon"),
        CosmeticItem("shield_hex_amber", CosmeticCategory.SHIELD_VFX, "Янтарные соты", CosmeticRarity.RARE, 500, "vfx/shield_hex_amber"),
        CosmeticItem("weapon_plasma_violet", CosmeticCategory.WEAPON_VFX, "Фиолетовая плазма", CosmeticRarity.EPIC, 650, "vfx/weapon_plasma_violet"),
        CosmeticItem("frame_nivelian_orbit", CosmeticCategory.AVATAR_FRAME, "Орбита Весперы", CosmeticRarity.EPIC, 700, "ui/frame_nivelian_orbit"),
        CosmeticItem("monument_obelisk", CosmeticCategory.MONUMENT, "Обелиск основателя", CosmeticRarity.LEGENDARY, 2200, "planets/monument_obelisk")
    )

    fun find(itemId: String): CosmeticItem? = items.firstOrNull { it.id == itemId }
}
