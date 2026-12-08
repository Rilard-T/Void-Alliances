package com.voidalliances.app.render

import com.voidalliances.core.combat.WeaponStyle
import com.voidalliances.core.model.Biome
import kotlin.math.abs

/** RGBA colour in linear-ish 0..1 space, independent of Compose. */
data class Rgba(
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float = 1f,
) {
    fun toFloatArray(): FloatArray = floatArrayOf(r, g, b)
}

/**
 * Look-adjustment layer. All colour and VFX decisions live here, separate from
 * geometry and camera code, so a future material system (texture atlases,
 * GLB-authored PBR materials, palette overrides) only replaces this class.
 */
interface MaterialProvider {
    fun planet(biome: Biome): PlanetMaterial
    fun star(): StarMaterial
    fun ship(factionAccent: Rgba, isFlagship: Boolean = false): ShipMaterial
    fun weapon(style: WeaponStyle, vfxSkinId: String?): BeamMaterial
    fun shield(vfxSkinId: String?, intensity: Float): ShieldMaterial
    fun explosion(style: WeaponStyle?): ExplosionMaterial
}

data class PlanetMaterial(
    val biome: Biome,
    val seed: Float,
    val atmosphere: Rgba,
    val lightDirection: Rgba,
)

data class StarMaterial(
    val corona: Rgba,
    val glowSize: Float = 3.4f,
)

data class ShipMaterial(
    val hull: Rgba,
    val accent: Rgba,
    val glow: Float = 0.06f,
)

data class BeamMaterial(
    val color: Rgba,
    val intensity: Float,
)

data class ShieldMaterial(
    val color: Rgba,
    val intensity: Float,
)

data class ExplosionMaterial(
    val color: Rgba,
    val falloff: Float,
)

class DefaultMaterialProvider : MaterialProvider {

    override fun planet(biome: Biome): PlanetMaterial = when (biome) {
        Biome.TERRAN -> PlanetMaterial(biome, 0.0f, Rgba(0.28f, 0.66f, 1.0f), Rgba(1.0f, 0.96f, 0.88f))
        Biome.VOLCANIC -> PlanetMaterial(biome, 1.7f, Rgba(1.0f, 0.26f, 0.06f), Rgba(1.0f, 0.82f, 0.62f))
        Biome.ICE -> PlanetMaterial(biome, 3.1f, Rgba(0.55f, 0.84f, 1.0f), Rgba(0.92f, 0.98f, 1.0f))
        Biome.GAS_GIANT -> PlanetMaterial(biome, 5.4f, Rgba(0.95f, 0.70f, 0.38f), Rgba(1.0f, 0.92f, 0.78f))
        Biome.DESERT -> PlanetMaterial(biome, 7.9f, Rgba(0.95f, 0.62f, 0.32f), Rgba(1.0f, 0.90f, 0.74f))
        Biome.TOXIC -> PlanetMaterial(biome, 2.3f, Rgba(0.62f, 0.95f, 0.36f), Rgba(0.86f, 1.0f, 0.72f))
        Biome.BARREN -> PlanetMaterial(biome, 4.6f, Rgba(0.68f, 0.66f, 0.62f), Rgba(0.92f, 0.90f, 0.86f))
        Biome.CRYSTAL -> PlanetMaterial(biome, 6.8f, Rgba(0.55f, 0.72f, 1.0f), Rgba(0.82f, 0.92f, 1.0f))
    }

    override fun star(): StarMaterial = StarMaterial(Rgba(1.0f, 0.62f, 0.22f), glowSize = 1.75f)

    override fun ship(factionAccent: Rgba, isFlagship: Boolean): ShipMaterial = ShipMaterial(
        hull = if (isFlagship) Rgba(0.14f, 0.17f, 0.22f) else Rgba(0.19f, 0.22f, 0.27f),
        accent = factionAccent,
        glow = if (isFlagship) 0.13f else 0.06f,
    )

    override fun weapon(style: WeaponStyle, vfxSkinId: String?): BeamMaterial {
        // Cosmetic keys are stable ids from CosmeticCatalog. Unknown keys fall
        // back to the weapon style, so a future skin never breaks the replay.
        val cosmetic = when {
            vfxSkinId == null -> null
            vfxSkinId.contains("violet", ignoreCase = true) -> Rgba(0.74f, 0.38f, 1.0f)
            vfxSkinId.contains("amber", ignoreCase = true) -> Rgba(1.0f, 0.68f, 0.22f)
            vfxSkinId.contains("blue", ignoreCase = true) -> Rgba(0.30f, 0.72f, 1.0f)
            vfxSkinId.contains("green", ignoreCase = true) -> Rgba(0.35f, 1.0f, 0.55f)
            vfxSkinId.contains("void", ignoreCase = true) -> Rgba(0.55f, 0.30f, 1.0f)
            else -> null
        }
        val color = cosmetic ?: when (style) {
            WeaponStyle.LASER -> Rgba(0.30f, 0.86f, 1.0f)
            WeaponStyle.PLASMA -> Rgba(1.0f, 0.35f, 0.85f)
            WeaponStyle.MISSILE -> Rgba(1.0f, 0.55f, 0.18f)
            WeaponStyle.POINT_DEFENSE -> Rgba(0.55f, 1.0f, 0.72f)
            WeaponStyle.ORBITAL_CANNON -> Rgba(1.0f, 0.22f, 0.16f)
            WeaponStyle.GROUND_CANNON -> Rgba(1.0f, 0.76f, 0.24f)
        }
        val intensity = when (style) {
            WeaponStyle.LASER -> 0.9f
            WeaponStyle.PLASMA -> 1.05f
            WeaponStyle.MISSILE -> 0.8f
            WeaponStyle.POINT_DEFENSE -> 0.65f
            WeaponStyle.ORBITAL_CANNON -> 1.4f
            WeaponStyle.GROUND_CANNON -> 1.0f
        }
        return BeamMaterial(color, intensity)
    }

    override fun shield(vfxSkinId: String?, intensity: Float): ShieldMaterial {
        val color = when {
            vfxSkinId == null -> Rgba(0.45f, 0.82f, 1.0f)
            vfxSkinId.contains("amber", ignoreCase = true) -> Rgba(1.0f, 0.72f, 0.28f)
            vfxSkinId.contains("violet", ignoreCase = true) -> Rgba(0.72f, 0.42f, 1.0f)
            else -> Rgba(0.45f, 0.82f, 1.0f)
        }
        return ShieldMaterial(color, 0.55f + intensity * 0.9f)
    }

    override fun explosion(style: WeaponStyle?): ExplosionMaterial = ExplosionMaterial(
        color = when (style) {
            WeaponStyle.PLASMA -> Rgba(1.0f, 0.45f, 0.85f)
            WeaponStyle.ORBITAL_CANNON -> Rgba(1.0f, 0.32f, 0.16f)
            else -> Rgba(1.0f, 0.62f, 0.24f)
        },
        falloff = 2.4f,
    )
}

/** Small deterministic hash used to vary procedural seeds without allocation. */
internal fun stableHash(value: String): Float {
    var hash = 2166136261u
    value.forEach { char ->
        hash = (hash xor char.code.toUInt()) * 16777619u
    }
    return abs(hash.toInt()).toFloat() / Int.MAX_VALUE.toFloat()
}
