package com.voidalliances.core.render

import kotlin.test.Test
import kotlin.test.assertEquals

class SystemTapResolverTest {

    @Test
    fun `hits standalone anomaly within comfortable mobile radius`() {
        val result = SystemTapResolver.resolveSystemTap(
            tapX = 128f,
            tapY = 100f,
            planets = listOf(SystemTapResolver.PlanetCandidate(0, 300f, 300f, 30f)),
            anomalies = listOf(SystemTapResolver.AnomalyCandidate(0, 100f, 100f)),
            planetComfortPx = 14f,
            anomalyComfortPx = 34f,
        )
        assertEquals(SystemTapResolver.Resolution.AnomalyHit(0), result)
    }

    @Test
    fun `prefers compact anomaly in outer overlap rim near planet`() {
        // Планета в (100, 100) с радиусом 30px; аномалия рядом в (136, 100).
        // Тап в (121, 100): dist(planet)=21px (> 18px core), dist(anomaly)=15px -> аномалия.
        val result = SystemTapResolver.resolveSystemTap(
            tapX = 121f,
            tapY = 100f,
            planets = listOf(SystemTapResolver.PlanetCandidate(0, 100f, 100f, 30f)),
            anomalies = listOf(SystemTapResolver.AnomalyCandidate(0, 136f, 100f)),
            planetComfortPx = 14f,
            anomalyComfortPx = 34f,
        )
        assertEquals(SystemTapResolver.Resolution.AnomalyHit(0), result)
    }

    @Test
    fun `protects deliberate tap on planet core`() {
        // Планета в (100, 100) с радиусом 30px; аномалия рядом в (132, 100).
        // Тап в (108, 100): dist(planet)=8px (<= 18px core), dist(anomaly)=24px -> планета.
        val result = SystemTapResolver.resolveSystemTap(
            tapX = 108f,
            tapY = 100f,
            planets = listOf(SystemTapResolver.PlanetCandidate(0, 100f, 100f, 30f)),
            anomalies = listOf(SystemTapResolver.AnomalyCandidate(0, 132f, 100f)),
            planetComfortPx = 14f,
            anomalyComfortPx = 34f,
        )
        assertEquals(SystemTapResolver.Resolution.PlanetHit(0), result)
    }

    @Test
    fun `anomaly right on planet rim still wins when tap is directly on anomaly`() {
        // Аномалия в (118, 100) перекрывает край планеты в (100, 100, r=30).
        // Тап в (116, 100): dist(anomaly)=2px <= dist(planet)=16px -> аномалия.
        val result = SystemTapResolver.resolveSystemTap(
            tapX = 116f,
            tapY = 100f,
            planets = listOf(SystemTapResolver.PlanetCandidate(0, 100f, 100f, 30f)),
            anomalies = listOf(SystemTapResolver.AnomalyCandidate(0, 118f, 100f)),
            planetComfortPx = 14f,
            anomalyComfortPx = 34f,
        )
        assertEquals(SystemTapResolver.Resolution.AnomalyHit(0), result)
    }

    @Test
    fun `badge overlap gives priority to closer anomaly while keeping flagship taps intact`() {
        val anomalies = listOf(SystemTapResolver.AnomalyCandidate(0, 140f, 100f))
        // Тап ближе к аномалии -> аномалия перехватывает перекрытие бейджа.
        assertEquals(
            0,
            SystemTapResolver.pickAnomalyOverBadge(
                tapX = 128f,
                tapY = 100f,
                badgeCenterX = 100f,
                badgeCenterY = 100f,
                anomalies = anomalies,
                anomalyComfortPx = 34f,
            ),
        )
        // Тап прямо по бейджу флагмана -> остаётся флагман (-1).
        assertEquals(
            -1,
            SystemTapResolver.pickAnomalyOverBadge(
                tapX = 104f,
                tapY = 100f,
                badgeCenterX = 100f,
                badgeCenterY = 100f,
                anomalies = anomalies,
                anomalyComfortPx = 34f,
            ),
        )
    }
}
