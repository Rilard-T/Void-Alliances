package com.voidalliances.app.render

import com.voidalliances.core.model.Biome
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared 2D→3D layout so the Compose overlay and the GL projection use the
 * same slot positions. Fractions are in 0..1 of the screen rectangle.
 */
object SceneLayout {

    val slotFractions: List<Pair<Float, Float>> = listOf(
        0.24f to 0.30f, 0.50f to 0.24f, 0.76f to 0.30f,
        0.34f to 0.58f, 0.66f to 0.58f,
        0.16f to 0.45f, 0.84f to 0.45f,
        0.22f to 0.70f, 0.78f to 0.70f,
        0.50f to 0.72f,
    )

    /**
     * Well-spaced spherical (longitude°, latitude°) coordinates for 10 building
     * slots (minimum 3D angular separation ~39°), so markers never crowd or
     * overlap on the planet surface.
     */
    private val slotAnglesDeg: List<Pair<Double, Double>> = listOf(
        -46.0 to 24.0,
        0.0 to 34.0,
        46.0 to 24.0,
        -28.0 to -14.0,
        28.0 to -14.0,
        -82.0 to 6.0,
        82.0 to 6.0,
        -132.0 to 22.0,
        132.0 to 22.0,
        180.0 to -16.0,
    )

    /**
     * Convert a slot index into a unit direction on the planet sphere, so
     * rotating the sphere moves the projected slot consistently with the mesh.
     */
    fun slotDirection(index: Int): FloatArray {
        val (lonDeg, latDeg) = slotAnglesDeg.getOrElse(index) {
            val (fx, fy) = slotFractions.getOrElse(index) { 0.5f to 0.5f }
            ((fx - 0.5f) * 140.0) to ((fy - 0.5f) * 90.0)
        }
        val lon = Math.toRadians(lonDeg).toFloat()
        val lat = Math.toRadians(latDeg).toFloat()
        val cosLat = cos(lat)
        return floatArrayOf(
            cosLat * sin(lon),
            sin(lat),
            cosLat * cos(lon),
        )
    }

    /**
     * Biome → shader integer index, identical to the switch in PLANET_FRAG.
     */
    fun biomeIndex(biome: Biome): Int = when (biome) {
        Biome.TERRAN -> 0
        Biome.VOLCANIC -> 1
        Biome.ICE -> 2
        Biome.GAS_GIANT -> 3
        Biome.DESERT -> 4
        Biome.TOXIC -> 5
        Biome.BARREN -> 6
        Biome.CRYSTAL -> 7
    }
}
