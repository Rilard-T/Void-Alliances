package com.voidalliances.app.render

/**
 * Single sun direction shared by every planet sphere (`StarSystemRenderer`,
 * `StarSystemRenderer`, `BattleRenderer`).
 *
 * The light is deliberately oblique: mostly sideways (+x), a little above the
 * equator (+y) and slightly toward the camera (+z). A frontal or top-down light
 * flattens the terminator, while this angle keeps the lit limb, the day/night
 * boundary and the shadowed side readable at the same time, which is what makes
 * the emissive city lights and lava fissures obvious.
 *
 * Values are close to unit length; the shader normalises the vector anyway.
 * Tweak here to re-light every planet in the game at once.
 */
object PlanetLighting {
    const val X = 0.857f
    const val Y = 0.302f
    const val Z = 0.415f
}
