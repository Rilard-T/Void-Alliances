package com.voidalliances.app.render

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet

/**
 * Day + night + optional specular map set for a planet sphere.
 *
 * @property dayMap equirectangular 2:1 diffuse map under `ota-assets/textures/planets/`.
 * @property emissiveMap night lights / lava fissures / bioluminescence overlay, if present.
 * @property emissiveStrength additive glow scale used by the planet shader.
 * @property specularMap grayscale ocean/ice reflectivity mask, if present.
 */
data class PlanetTextures(
    val dayMap: String,
    val emissiveMap: String? = null,
    val emissiveStrength: Float = 1.6f,
    val specularMap: String? = null,
)

/**
 * Maps a planet to the baked texture set shipped in `ota-assets/textures/planets`.
 *
 * - faction capitals (`AEGIS`, `VESPERA`, `XYLAR`) use dedicated homeworld maps;
 * - neutral and colonized worlds deterministically pick a biome variant from `planet.id`
 *   using FNV-1a (100% deterministic from seed), preserving identical visuals across clients/saves;
 * - gas giants and toxic worlds fall back to their retained biome maps.
 */
object PlanetTextureCatalog {

    private const val ROOT = "textures/planets/"

    private val TERRAN_VARIANTS = listOf("planet_oceanic_01", "planet_oceanic_02")
    private val VOLCANIC_VARIANTS = listOf("planet_volcanic_01", "planet_volcanic_02", "planet_volcanic_03")
    private val ICE_VARIANTS = listOf("planet_ice_crystal_01", "planet_ice_crystal_02")
    private val CRYSTAL_VARIANTS = listOf("planet_ice_crystal_02", "planet_ice_crystal_01")
    private val DESERT_VARIANTS = listOf("planet_rocky_mineral_01", "planet_rocky_mineral_02")
    private val BARREN_VARIANTS = listOf(
        "planet_barren_lunar_01",
        "planet_barren_lunar_02",
        "planet_barren_iron_rust_01",
        "planet_barren_iron_graphite_02",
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
                Faction.AEGIS -> PlanetTextures(
                    dayMap = "${ROOT}planet_aegis_homeworld.png",
                    emissiveMap = "${ROOT}planet_aegis_emissive.png",
                    emissiveStrength = 1.9f,
                    specularMap = "${ROOT}planet_aegis_specular.png",
                )
                Faction.VESPERA -> PlanetTextures(
                    dayMap = "${ROOT}planet_vespera_homeworld.png",
                    emissiveMap = "${ROOT}planet_vespera_emissive.png",
                    emissiveStrength = 1.9f,
                    specularMap = "${ROOT}planet_vespera_specular.png",
                )
                Faction.XYLAR -> PlanetTextures(
                    dayMap = "${ROOT}planet_xylar_homeworld.png",
                    emissiveMap = "${ROOT}planet_xylar_emissive.png",
                    emissiveStrength = 2.0f,
                    specularMap = null,
                )
                Faction.PIRATES -> PlanetTextures(
                    dayMap = "${ROOT}planet_barren_iron_graphite_02.png",
                    emissiveMap = "${ROOT}planet_barren_iron_graphite_02_colonized_emissive.png",
                    emissiveStrength = 1.5f,
                    specularMap = null,
                )
            }
        }

        val colonized = ownerId != null
        return when (biome) {
            Biome.TERRAN -> {
                val stem = pickVariant(TERRAN_VARIANTS, variantSeed)
                PlanetTextures(
                    dayMap = "${ROOT}$stem.png",
                    emissiveMap = if (colonized) "${ROOT}${stem}_colonized_emissive.png" else null,
                    emissiveStrength = if (colonized) 1.55f else 1.0f,
                    specularMap = "${ROOT}${stem}_specular.png",
                )
            }
            Biome.VOLCANIC -> {
                val stem = pickVariant(VOLCANIC_VARIANTS, variantSeed)
                PlanetTextures(
                    dayMap = "${ROOT}$stem.png",
                    emissiveMap = "${ROOT}${stem}_emissive.png",
                    emissiveStrength = if (colonized) 1.65f else 1.35f,
                    specularMap = null,
                )
            }
            Biome.ICE -> {
                val stem = pickVariant(ICE_VARIANTS, variantSeed)
                PlanetTextures(
                    dayMap = "${ROOT}$stem.png",
                    emissiveMap = "${ROOT}${stem}_emissive.png",
                    emissiveStrength = if (colonized) 1.35f else 0.90f,
                    specularMap = "${ROOT}${stem}_specular.png",
                )
            }
            Biome.CRYSTAL -> {
                val stem = pickVariant(CRYSTAL_VARIANTS, variantSeed)
                PlanetTextures(
                    dayMap = "${ROOT}$stem.png",
                    emissiveMap = "${ROOT}${stem}_emissive.png",
                    emissiveStrength = if (colonized) 1.85f else 1.55f,
                    specularMap = "${ROOT}${stem}_specular.png",
                )
            }
            Biome.DESERT -> {
                val stem = pickVariant(DESERT_VARIANTS, variantSeed)
                PlanetTextures(
                    dayMap = "${ROOT}$stem.png",
                    emissiveMap = if (colonized) "${ROOT}${stem}_colonized_emissive.png" else null,
                    emissiveStrength = if (colonized) 1.55f else 1.0f,
                    specularMap = "${ROOT}${stem}_specular.png",
                )
            }
            Biome.BARREN -> {
                val stem = pickVariant(BARREN_VARIANTS, variantSeed)
                PlanetTextures(
                    dayMap = "${ROOT}$stem.png",
                    emissiveMap = if (colonized) "${ROOT}${stem}_colonized_emissive.png" else null,
                    emissiveStrength = if (colonized) 1.50f else 1.0f,
                    specularMap = null,
                )
            }
            Biome.TOXIC -> PlanetTextures(
                dayMap = "${ROOT}planet_toxic.png",
                emissiveMap = if (colonized) "${ROOT}planet_toxic_colonized_emissive.png" else null,
                emissiveStrength = if (colonized) 1.6f else 1.0f,
                specularMap = null,
            )
            Biome.GAS_GIANT -> PlanetTextures(
                dayMap = "${ROOT}planet_gas_giant.png",
                emissiveMap = null,
                emissiveStrength = 1.0f,
                specularMap = null,
            )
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
