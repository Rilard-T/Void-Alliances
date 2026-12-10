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

    /**
     * [V24-02] Номер опубликованного кадра. Compose перерисовывает HUD только
     * когда он изменился, а не на каждый display-frame: сцена в спокойном
     * режиме идёт на 30 FPS, и повторный `setState` с тем же массивом был
     * лишней работой всего дерева карты системы.
     */
    @Volatile
    var revision: Long = 0L
        private set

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
        revision++
    }

    fun reset() {
        for (i in working.indices) {
            working[i] = 0f
        }
        published = FloatArray(count * 3)
        workingRadii.fill(0f)
        publishedRadii = FloatArray(count)
        revision++
    }

    fun snapshot(): FloatArray = published
}

/**
 * Republished once per rendered 3D frame (not on every display frame), so
 * nodes, callout lines and hit zones follow the rotating 3D scene without
 * recomposing the whole map HUD twice as often as the scene changes.
 */
@Composable
fun rememberProjectionFrame(projection: ScreenProjection?): FloatArray {
    val frame by produceState(
        initialValue = projection?.snapshot() ?: FloatArray(0),
        key1 = projection,
    ) {
        val active = projection ?: return@produceState
        var seenRevision = -1L
        while (true) {
            val revision = active.revision
            if (revision != seenRevision) {
                seenRevision = revision
                value = active.snapshot()
            }
            withFrameNanos { }
        }
    }
    return frame
}
