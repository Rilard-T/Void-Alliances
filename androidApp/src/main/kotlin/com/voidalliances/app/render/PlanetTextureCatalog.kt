package com.voidalliances.app.render

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet

/**
 * Baked 2K/1K WebP map set for a planet sphere (Phase 2 pipeline).
 *
 * @property dayMap equirectangular 2048x1024 WebP diffuse map under `ota-assets/textures/planets/`.
 * @property normalMap tangent-space OpenGL (+Y up) 1024x512 WebP normal map, if present.
 * @property maskMap packed lossless 1024x512 RGB WebP mask:
 *   - `R`: water/ice/acid specular reflectivity
 *   - `G`: colonized night lights (enabled by [isColonized], tinted by [colonyLightColor])
 *   - `B`: natural emissive (volcanic lava / toxic calderas, tinted by [naturalGlowColor])
 * @property cloudMap optional seamless 2048x1024 RGBA WebP cloud layer (`clouds_earthlike.webp` / `clouds_dense.webp`).
 */
data class PlanetTextures(
    val dayMap: String,
    val normalMap: String? = null,
    val maskMap: String? = null,
    val cloudMap: String? = null,
    val isColonized: Boolean = false,
    val emissiveStrength: Float = 1.6f,
    val normalStrength: Float = 1.0f,
    val colonyLightColor: Triple<Float, Float, Float> = COLONY_GOLD,
    val naturalGlowColor: Triple<Float, Float, Float> = LAVA_ORANGE,
) {
    companion object {
        val COLONY_GOLD = Triple(1.00f, 0.84f, 0.48f)
        val COLONY_VESPERA = Triple(0.64f, 0.88f, 1.00f)
        val COLONY_XYLAR = Triple(0.76f, 1.00f, 0.36f)
        val COLONY_AMBER = Triple(1.00f, 0.74f, 0.36f)
        val LAVA_ORANGE = Triple(1.00f, 0.28f, 0.03f)
        val TOXIC_LIME = Triple(0.56f, 1.00f, 0.16f)
    }
}

/**
 * Maps a planet to the 22-world baked WebP texture set shipped in `ota-assets/textures/planets`.
 *
 * - faction capitals (`AEGIS`, `VESPERA`, `XYLAR`) use dedicated homeworld maps;
 * - neutral and colonized worlds deterministically pick a biome variant from `planet.id`
 *   using FNV-1a (100% deterministic from seed), preserving identical visuals across clients/saves;
 * - clouds are assigned per biome (`clouds_earthlike.webp` for terran/oceanic/rocky-ocean/ice,
 *   `clouds_dense.webp` for toxic/xylar).
 */
object PlanetTextureCatalog {

    private const val ROOT = "textures/planets/"
    private const val CLOUDS_EARTHLIKE = "${ROOT}clouds_earthlike.webp"
    private const val CLOUDS_DENSE = "${ROOT}clouds_dense.webp"

    private val TERRAN_VARIANTS = listOf("planet_oceanic_01", "planet_oceanic_02")
    private val VOLCANIC_VARIANTS = listOf("planet_volcanic_01", "planet_volcanic_02", "planet_volcanic_03")
    private val ICE_VARIANTS = listOf("planet_ice_crystal_01", "planet_ice_crystal_02")
    private val CRYSTAL_VARIANTS = listOf("planet_ice_crystal_02", "planet_ice_crystal_01")
    private val DESERT_VARIANTS = listOf(
        "planet_desert_canyon_01",
        "planet_rocky_mineral_01",
        "planet_rocky_mineral_02",
    )
    private val BARREN_VARIANTS = listOf(
        "planet_barren_lunar_01",
        "planet_barren_lunar_02",
        "planet_barren_iron_rust_01",
        "planet_barren_iron_graphite_02",
    )
    private val TOXIC_VARIANTS = listOf("planet_toxic_01", "planet_toxic_02")
    private val GAS_GIANT_VARIANTS = listOf(
        "planet_gas_giant_01",
        "planet_gas_giant_02",
        "planet_gas_giant_03",
    )

    private fun pack(
        stem: String,
        cloudMap: String? = null,
        isColonized: Boolean = false,
        emissiveStrength: Float = 1.6f,
        normalStrength: Float = 1.0f,
        colonyLightColor: Triple<Float, Float, Float> = PlanetTextures.COLONY_GOLD,
        naturalGlowColor: Triple<Float, Float, Float> = PlanetTextures.LAVA_ORANGE,
    ): PlanetTextures = PlanetTextures(
        dayMap = "${ROOT}${stem}_albedo.webp",
        normalMap = if (normalStrength > 0f) "${ROOT}${stem}_normal.webp" else null,
        maskMap = "${ROOT}${stem}_mask.webp",
        cloudMap = cloudMap,
        isColonized = isColonized,
        emissiveStrength = emissiveStrength,
        normalStrength = normalStrength,
        colonyLightColor = colonyLightColor,
        naturalGlowColor = naturalGlowColor,
    )

    fun forPlanet(planet: Planet): PlanetTextures =
        forPlanet(planet.biome, planet.ownerId, planet.capitalFaction, planet.id)

    fun forPlanet(
        biome: Biome,
        ownerId: String?,
        capitalFaction: Faction?,
        variantSeed: String = "",
    ): PlanetTextures {
        if (capitalFaction != null) {
            return when (capitalFaction) {
                Faction.AEGIS -> pack(
                    stem = "planet_home_aegis",
                    cloudMap = CLOUDS_EARTHLIKE,
                    isColonized = true,
                    emissiveStrength = 1.85f,
                    colonyLightColor = PlanetTextures.COLONY_GOLD,
                )
                Faction.VESPERA -> pack(
                    stem = "planet_home_vespera",
                    cloudMap = CLOUDS_EARTHLIKE,
                    isColonized = true,
                    emissiveStrength = 1.85f,
                    colonyLightColor = PlanetTextures.COLONY_VESPERA,
                )
                Faction.XYLAR -> pack(
                    stem = "planet_home_xylar",
                    cloudMap = CLOUDS_DENSE,
                    isColonized = true,
                    emissiveStrength = 1.90f,
                    colonyLightColor = PlanetTextures.COLONY_XYLAR,
                    naturalGlowColor = PlanetTextures.TOXIC_LIME,
                )
                Faction.PIRATES -> pack(
                    stem = "planet_barren_iron_graphite_02",
                    isColonized = true,
                    emissiveStrength = 1.50f,
                    colonyLightColor = PlanetTextures.COLONY_AMBER,
                )
            }
        }

        val colonized = ownerId != null
        return when (biome) {
            Biome.TERRAN -> {
                val stem = pickVariant(TERRAN_VARIANTS, variantSeed)
                pack(
                    stem = stem,
                    cloudMap = CLOUDS_EARTHLIKE,
                    isColonized = colonized,
                    emissiveStrength = if (colonized) 1.60f else 1.0f,
                    colonyLightColor = PlanetTextures.COLONY_GOLD,
                )
            }
            Biome.VOLCANIC -> {
                val stem = pickVariant(VOLCANIC_VARIANTS, variantSeed)
                pack(
                    stem = stem,
                    isColonized = colonized,
                    emissiveStrength = if (colonized) 1.65f else 1.45f,
                    colonyLightColor = PlanetTextures.COLONY_AMBER,
                    naturalGlowColor = PlanetTextures.LAVA_ORANGE,
                )
            }
            Biome.ICE -> {
                val stem = pickVariant(ICE_VARIANTS, variantSeed)
                pack(
                    stem = stem,
                    cloudMap = if (stem == "planet_ice_crystal_01") CLOUDS_EARTHLIKE else null,
                    isColonized = colonized,
                    emissiveStrength = if (colonized) 1.50f else 1.0f,
                    colonyLightColor = PlanetTextures.COLONY_VESPERA,
                )
            }
            Biome.CRYSTAL -> {
                val stem = pickVariant(CRYSTAL_VARIANTS, variantSeed)
                pack(
                    stem = stem,
                    isColonized = colonized,
                    emissiveStrength = if (colonized) 1.60f else 1.0f,
                    colonyLightColor = PlanetTextures.COLONY_VESPERA,
                )
            }
            Biome.DESERT -> {
                val stem = pickVariant(DESERT_VARIANTS, variantSeed)
                val hasOceans = stem.startsWith("planet_rocky_mineral_")
                pack(
                    stem = stem,
                    cloudMap = if (hasOceans) CLOUDS_EARTHLIKE else null,
                    isColonized = colonized,
                    emissiveStrength = if (colonized) 1.55f else 1.0f,
                    colonyLightColor = PlanetTextures.COLONY_AMBER,
                )
            }
            Biome.BARREN -> {
                val stem = pickVariant(BARREN_VARIANTS, variantSeed)
                pack(
                    stem = stem,
                    isColonized = colonized,
                    emissiveStrength = if (colonized) 1.50f else 1.0f,
                    colonyLightColor = PlanetTextures.COLONY_AMBER,
                )
            }
            Biome.TOXIC -> {
                val stem = pickVariant(TOXIC_VARIANTS, variantSeed)
                pack(
                    stem = stem,
                    cloudMap = CLOUDS_DENSE,
                    isColonized = colonized,
                    emissiveStrength = if (colonized) 1.60f else 1.30f,
                    colonyLightColor = PlanetTextures.COLONY_XYLAR,
                    naturalGlowColor = PlanetTextures.TOXIC_LIME,
                )
            }
            Biome.GAS_GIANT -> {
                val stem = pickVariant(GAS_GIANT_VARIANTS, variantSeed)
                pack(
                    stem = stem,
                    isColonized = false,
                    emissiveStrength = 1.0f,
                    normalStrength = 0.0f,
                )
            }
        }
    }

    /** Wild (ownerless) appearance of a biome, also used for the battle backdrop. */
    fun wild(biome: Biome, variantSeed: String = ""): PlanetTextures =
        forPlanet(biome, ownerId = null, capitalFaction = null, variantSeed = variantSeed)

    internal fun pickVariant(variants: List<String>, seed: String): String =
        variants[variantIndex(seed, variants.size)]

    internal fun variantIndex(seed: String, count: Int): Int {
        if (count <= 1 || seed.isEmpty()) return 0
        var hash = 2166136261u
        seed.forEach { ch ->
            hash = (hash xor ch.code.toUInt()) * 16777619u
        }
        return (hash % count.toUInt()).toInt()
    }
}
