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

    fun begin() {
        for (i in 0 until count) {
            working[i * 3 + 2] = 0f
        }
    }

    fun publish(index: Int, x: Float, y: Float, visible: Boolean) {
        if (index !in 0 until count) return
        val base = index * 3
        working[base] = x
        working[base + 1] = y
        working[base + 2] = if (visible) 1f else 0f
    }

    fun commit() {
        published = working.copyOf()
    }

    fun reset() {
        for (i in working.indices) {
            working[i] = 0f
        }
        published = FloatArray(count * 3)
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
