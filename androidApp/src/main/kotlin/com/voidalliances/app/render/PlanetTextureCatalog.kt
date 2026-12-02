package com.voidalliances.app.render

import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import java.util.Locale

/**
 * Day + night map pair for a planet sphere.
 *
 * @property dayMap equirectangular 2:1 diffuse map under `assets/textures/planets/`.
 * @property emissiveMap night lights / lava fissures overlay, if the biome has one.
 * @property emissiveStrength additive glow scale used by the planet shader.
 */
data class PlanetTextures(
    val dayMap: String,
    val emissiveMap: String? = null,
    val emissiveStrength: Float = 1.6f,
)

/**
 * Maps a planet to the baked texture set shipped in `assets/textures/planets`.
 *
 * - faction capitals use `planet_<faction>_homeworld.png` + `planet_<faction>_emissive.png`;
 * - colonized solid worlds use the `_colonized` / `_colonized_emissive` pair;
 * - wild worlds use the base biome map, with natural lava/crystal glow added for
 *   volcanic and crystal worlds;
 * - gas giants have no colonized or emissive variant, so they always use the base map.
 */
object PlanetTextureCatalog {

    private const val ROOT = "textures/planets/"

    private val SOLID_BIOMES = setOf(
        Biome.TERRAN,
        Biome.VOLCANIC,
        Biome.ICE,
        Biome.DESERT,
        Biome.TOXIC,
        Biome.BARREN,
        Biome.CRYSTAL,
    )

    fun forPlanet(planet: Planet): PlanetTextures =
        forPlanet(planet.biome, planet.ownerId, planet.capitalFaction)

    fun forPlanet(biome: Biome, ownerId: String?, capitalFaction: Faction?): PlanetTextures {
        if (capitalFaction != null) {
            val faction = capitalFaction.name.lowercase(Locale.US)
            return PlanetTextures(
                dayMap = "${ROOT}planet_${faction}_homeworld.png",
                emissiveMap = "${ROOT}planet_${faction}_emissive.png",
                emissiveStrength = 2.0f,
            )
        }

        val key = biomeKey(biome)
        if (ownerId != null && biome in SOLID_BIOMES) {
            return PlanetTextures(
                dayMap = "${ROOT}planet_${key}_colonized.png",
                emissiveMap = "${ROOT}planet_${key}_colonized_emissive.png",
                emissiveStrength = 1.7f,
            )
        }

        return wild(biome)
    }

    /** Wild (ownerless) appearance of a biome, also used for the battle backdrop. */
    fun wild(biome: Biome): PlanetTextures {
        val key = biomeKey(biome)
        val naturalEmissive = when (biome) {
            Biome.VOLCANIC -> "${ROOT}planet_volcanic_emissive.png"
            Biome.CRYSTAL -> "${ROOT}planet_crystal_emissive.png"
            else -> null
        }
        return PlanetTextures(
            dayMap = "${ROOT}planet_${key}.png",
            emissiveMap = naturalEmissive,
            emissiveStrength = 1.0f,
        )
    }

    private fun biomeKey(biome: Biome): String = biome.name.lowercase(Locale.US)
}
