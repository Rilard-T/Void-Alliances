package com.voidalliances.app.render

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos

/**
 * Thread-safe hand-off from the GL thread to Compose.
 *
 * The renderer writes one triple per point (x px, y px, visible 0/1) and calls
 * [commit] at the end of the frame. Compose polls [snapshot] via
 * [rememberProjectionFrame], so the overlay always lags the 3D frame by at most
 * one frame instead of reading half-written data.
 */
class ScreenProjection(val count: Int) {

    private val working = FloatArray(count * 3)
    @Volatile
    private var published = FloatArray(count * 3)

    // Экранный радиус диска (px) для планет: по нему Compose ставит маркеры и
    // подписи за пределами сферы, а не поверх неё.
    private val workingRadii = FloatArray(count)
    @Volatile
    private var publishedRadii = FloatArray(count)

    fun begin() {
        for (i in 0 until count) {
            working[i * 3 + 2] = 0f
            workingRadii[i] = 0f
        }
    }

    fun publishRadius(index: Int, radiusPx: Float) {
        if (index !in 0 until count) return
        workingRadii[index] = radiusPx
    }

    fun radiusPx(index: Int): Float = publishedRadii.getOrElse(index) { 0f }

    fun publish(index: Int, x: Float, y: Float, visible: Boolean) {
        if (index !in 0 until count) return
        val base = index * 3
        working[base] = x
        working[base + 1] = y
        working[base + 2] = if (visible) 1f else 0f
    }

    fun commit() {
        published = working.copyOf()
        publishedRadii = workingRadii.copyOf()
    }

    fun reset() {
        for (i in working.indices) {
            working[i] = 0f
        }
        published = FloatArray(count * 3)
        workingRadii.fill(0f)
        publishedRadii = FloatArray(count)
    }

    fun snapshot(): FloatArray = published
}

/**
 * Republished every display frame, so nodes, callout lines and hit zones follow
 * the rotating 3D scene without a Compose animation lag.
 */
@Composable
fun rememberProjectionFrame(projection: ScreenProjection?): FloatArray {
    val frame by produceState(
        initialValue = projection?.snapshot() ?: FloatArray(0),
        key1 = projection,
    ) {
        val active = projection ?: return@produceState
        while (true) {
            value = active.snapshot()
            withFrameNanos { }
        }
    }
    return frame
}
