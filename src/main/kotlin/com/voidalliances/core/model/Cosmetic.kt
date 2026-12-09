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
    MONUMENT,
    PLANET_ATMOSPHERE,
    PLANET_NIGHT_LIGHTS,
    PLANET_ORBITAL_RING,
    STAR_SPECTRUM,
    STAR_CORONA,
    BINARY_SYSTEM,
    NEBULA_GLOW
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
    CosmeticCategory.PLANET_ATMOSPHERE -> copy(planetAtmosphereId = item.id)
    CosmeticCategory.PLANET_NIGHT_LIGHTS -> copy(planetNightLightsId = item.id)
    CosmeticCategory.PLANET_ORBITAL_RING -> copy(planetOrbitalRingId = item.id)
    CosmeticCategory.STAR_SPECTRUM -> copy(starSpectrumId = item.id)
    CosmeticCategory.STAR_CORONA -> copy(starCoronaId = item.id)
    CosmeticCategory.BINARY_SYSTEM -> copy(binarySystemId = item.id)
    CosmeticCategory.NEBULA_GLOW -> copy(nebulaGlowId = item.id)
}

/** Каталог косметики. В продакшене приходит с сервера, здесь — сид для локального. */
object CosmeticCatalog {
    val items: List<CosmeticItem> = listOf(
        CosmeticItem("skin_concordat_pearl", CosmeticCategory.SHIP_SKIN, "Жемчужина Эгиды", CosmeticRarity.RARE, 450, "skins/concordat_pearl"),
        CosmeticItem("skin_vossk_ember", CosmeticCategory.SHIP_SKIN, "Тлеющий Ксилар", CosmeticRarity.EPIC, 900, "skins/vossk_ember"),
        CosmeticItem("trail_ion_blue", CosmeticCategory.TRAIL_VFX, "Ионный след", CosmeticRarity.COMMON, 200, "vfx/trail_ion_blue"),
        CosmeticItem("trail_void_ribbon", CosmeticCategory.TRAIL_VFX, "Лента пустоты", CosmeticRarity.LEGENDARY, 1800, "vfx/trail_void_ribbon"),
        CosmeticItem("shield_hex_amber", CosmeticCategory.SHIELD_VFX, "Янтарные соты", CosmeticRarity.RARE, 500, "vfx/shield_hex_amber"),
        CosmeticItem("weapon_plasma_violet", CosmeticCategory.WEAPON_VFX, "Фиолетовая плазма", CosmeticRarity.EPIC, 650, "vfx/weapon_plasma_violet"),
        CosmeticItem("frame_nivelian_orbit", CosmeticCategory.AVATAR_FRAME, "Орбита Весперы", CosmeticRarity.EPIC, 700, "ui/frame_nivelian_orbit"),
        CosmeticItem("monument_obelisk", CosmeticCategory.MONUMENT, "Обелиск основателя", CosmeticRarity.LEGENDARY, 2200, "planets/monument_obelisk"),
        // Planet atmospheres
        CosmeticItem("atmo_aegis_cyan", CosmeticCategory.PLANET_ATMOSPHERE, "Аэросфера Эгиды", CosmeticRarity.RARE, 600, "planets/atmo_aegis_cyan"),
        CosmeticItem("atmo_vespera_violet", CosmeticCategory.PLANET_ATMOSPHERE, "Фиолетовый купол Весперы", CosmeticRarity.EPIC, 900, "planets/atmo_vespera_violet"),
        CosmeticItem("atmo_xylar_amber", CosmeticCategory.PLANET_ATMOSPHERE, "Янтарный туман Ксилара", CosmeticRarity.EPIC, 1100, "planets/atmo_xylar_amber"),
        // Planet night lights
        CosmeticItem("night_auriga_glow", CosmeticCategory.PLANET_NIGHT_LIGHTS, "Сияние Авриги", CosmeticRarity.RARE, 500, "planets/night_auriga_glow"),
        CosmeticItem("night_void_cities", CosmeticCategory.PLANET_NIGHT_LIGHTS, "Пустотные мегаполисы", CosmeticRarity.LEGENDARY, 2000, "planets/night_void_cities"),
        CosmeticItem("night_crescent_spark", CosmeticCategory.PLANET_NIGHT_LIGHTS, "Искры полумесяца", CosmeticRarity.EPIC, 800, "planets/night_crescent_spark"),
        // Planet orbital rings/lifts
        CosmeticItem("ring_stellar_halo", CosmeticCategory.PLANET_ORBITAL_RING, "Звёздный ореол", CosmeticRarity.LEGENDARY, 2500, "planets/ring_stellar_halo"),
        CosmeticItem("ring_titan_belt", CosmeticCategory.PLANET_ORBITAL_RING, "Пояс Титана", CosmeticRarity.EPIC, 1000, "planets/ring_titan_belt"),
        CosmeticItem("lift_aegis_gateway", CosmeticCategory.PLANET_ORBITAL_RING, "Врата Эгиды", CosmeticRarity.RARE, 550, "planets/lift_aegis_gateway"),
        // Star spectra
        CosmeticItem("spectrum_blue_white", CosmeticCategory.STAR_SPECTRUM, "Синеглазие", CosmeticRarity.COMMON, 300, "stars/spectrum_blue_white"),
        CosmeticItem("spectrum_red_dwarf", CosmeticCategory.STAR_SPECTRUM, "Багровый карлик", CosmeticRarity.RARE, 450, "stars/spectrum_red_dwarf"),
        CosmeticItem("spectrum_prismatic", CosmeticCategory.STAR_SPECTRUM, "Призматический спектр", CosmeticRarity.LEGENDARY, 2200, "stars/spectrum_prismatic"),
        // Star coronas
        CosmeticItem("corona_flares_golden", CosmeticCategory.STAR_CORONA, "Золотые вспышки", CosmeticRarity.EPIC, 800, "stars/corona_flares_golden"),
        CosmeticItem("corona_aurora_ring", CosmeticCategory.STAR_CORONA, "Аврора-кольцо", CosmeticRarity.RARE, 600, "stars/corona_aurora_ring"),
        CosmeticItem("corona_void_singularity", CosmeticCategory.STAR_CORONA, "Пустотный коллапс", CosmeticRarity.LEGENDARY, 2800, "stars/corona_void_singularity"),
        // Binary systems
        CosmeticItem("binary_ember_dance", CosmeticCategory.BINARY_SYSTEM, "Танец углей", CosmeticRarity.EPIC, 1200, "stars/binary_ember_dance"),
        CosmeticItem("binary_diamond_pairs", CosmeticCategory.BINARY_SYSTEM, "Алмазные близнецы", CosmeticRarity.LEGENDARY, 3000, "stars/binary_diamond_pairs"),
        CosmeticItem("binary_shadow_orbit", CosmeticCategory.BINARY_SYSTEM, "Теневая орбита", CosmeticRarity.RARE, 700, "stars/binary_shadow_orbit"),
        // Nebula glow
        CosmeticItem("nebula_crystal_veil", CosmeticCategory.NEBULA_GLOW, "Хрустальная пелена", CosmeticRarity.EPIC, 1000, "stars/nebula_crystal_veil"),
        CosmeticItem("nebula_void_bloom", CosmeticCategory.NEBULA_GLOW, "Пустотное цветение", CosmeticRarity.LEGENDARY, 3500, "stars/nebula_void_bloom"),
        CosmeticItem("nebula_ember_storm", CosmeticCategory.NEBULA_GLOW, "Угольная буря", CosmeticRarity.RARE, 750, "stars/nebula_ember_storm")
    )

    fun find(itemId: String): CosmeticItem? = items.firstOrNull { it.id == itemId }

    /** Категории, которые видно в профиле командира: планеты, звёзды и туманности. */
    val profileCategories: Set<CosmeticCategory> = setOf(
        CosmeticCategory.PLANET_ATMOSPHERE,
        CosmeticCategory.PLANET_NIGHT_LIGHTS,
        CosmeticCategory.PLANET_ORBITAL_RING,
        CosmeticCategory.STAR_SPECTRUM,
        CosmeticCategory.STAR_CORONA,
        CosmeticCategory.BINARY_SYSTEM,
        CosmeticCategory.NEBULA_GLOW
    )

    /**
     * Косметика профиля: скины планет и звёзд.
     *
     * Косметику кораблей (SHIP_SKIN, TRAIL/SHIELD/WEAPON VFX) в профиле не
     * показываем: она относится к отдельному экрану флота и путала список.
     */
    val profileItems: List<CosmeticItem> = items.filter { it.category in profileCategories }
}
