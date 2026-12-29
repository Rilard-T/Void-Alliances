package com.voidalliances.app.render

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos

/**
 * [V63d] Единый атомарный снапшот экранных проекций на один кадр.
 *
 * Читается напрямую внутри `graphicsLayer {}` / `Canvas {}`, поэтому движение
 * камеры или вращение планеты на `БАЗЕ` не вызывает рекомпозиции дерева Compose.
 */
class ProjectionSnapshot(
    val coords: FloatArray,
    val radii: FloatArray,
    val revision: Long,
) {
    fun hasIndex(index: Int): Boolean = index >= 0 && index * 3 + 2 < coords.size

    fun x(index: Int): Float = if (hasIndex(index)) coords[index * 3] else 0f

    fun y(index: Int): Float = if (hasIndex(index)) coords[index * 3 + 1] else 0f

    fun isVisible(index: Int): Boolean = hasIndex(index) && coords[index * 3 + 2] > 0.5f

    fun radiusPx(index: Int): Float = radii.getOrElse(index) { 0f }

    companion object {
        val EMPTY = ProjectionSnapshot(FloatArray(0), FloatArray(0), 0L)
    }
}

/**
 * Thread-safe hand-off from the GL thread (or synchronous UI drag projection) to Compose.
 *
 * The renderer writes one triple per point (x px, y px, visible 0/1) and calls
 * [commit] at the end of the frame. All writes are guarded so GL rendering and
 * synchronous UI drag reprojection never tear coordinates.
 */
class ScreenProjection(val count: Int) {

    private val lock = Any()
    private val working = FloatArray(count * 3)
    private val workingRadii = FloatArray(count)

    @Volatile
    private var snapshotState: ProjectionSnapshot = ProjectionSnapshot(
        coords = FloatArray(count * 3),
        radii = FloatArray(count),
        revision = 0L,
    )

    /** Номер последнего опубликованного кадра. */
    val revision: Long
        get() = snapshotState.revision

    /** Текущий атомарный снапшот кадра. */
    val currentSnapshot: ProjectionSnapshot
        get() = snapshotState

    fun begin() {
        synchronized(lock) {
            for (i in 0 until count) {
                working[i * 3 + 2] = 0f
                workingRadii[i] = 0f
            }
        }
    }

    fun publishRadius(index: Int, radiusPx: Float) {
        if (index !in 0 until count) return
        synchronized(lock) {
            workingRadii[index] = radiusPx
        }
    }

    fun radiusPx(index: Int): Float = snapshotState.radiusPx(index)

    fun publish(index: Int, x: Float, y: Float, visible: Boolean) {
        if (index !in 0 until count) return
        val base = index * 3
        synchronized(lock) {
            working[base] = x
            working[base + 1] = y
            working[base + 2] = if (visible) 1f else 0f
        }
    }

    fun commit() {
        synchronized(lock) {
            val nextRev = snapshotState.revision + 1L
            snapshotState = ProjectionSnapshot(
                coords = working.copyOf(),
                radii = workingRadii.copyOf(),
                revision = nextRev,
            )
        }
    }

    /**
     * [V63d] Атомарная публикация готового кадра координат за одну блокировку
     * (используется для синхронной перепроекции пинов БАЗЫ на UI-потоке во время
     * свайпа, чтобы исключить 1–2 кадра отставания между GL и Compose).
     */
    fun commitCoordsAtomic(coords: FloatArray) {
        val size = count * 3
        val copy = FloatArray(size)
        val n = minOf(size, coords.size)
        System.arraycopy(coords, 0, copy, 0, n)
        synchronized(lock) {
            val nextRev = snapshotState.revision + 1L
            snapshotState = ProjectionSnapshot(
                coords = copy,
                radii = snapshotState.radii,
                revision = nextRev,
            )
        }
    }

    fun reset() {
        synchronized(lock) {
            working.fill(0f)
            workingRadii.fill(0f)
            val nextRev = snapshotState.revision + 1L
            snapshotState = ProjectionSnapshot(
                coords = FloatArray(count * 3),
                radii = FloatArray(count),
                revision = nextRev,
            )
        }
    }

    fun snapshot(): FloatArray = snapshotState.coords
}

/**
 * [V63d] Возвращает [State] с последним атомарным снапшотом проекции.
 *
 * Если читать `state.value` строго внутри `Modifier.graphicsLayer {}` или `Canvas {}`,
 * Compose обновляет экранные позиции пинов напрямую в фазе отрисовки без
 * рекомпозиции и layout-прохода.
 */
@Composable
fun rememberProjectionSnapshotState(
    projection: ScreenProjection?,
    active: Boolean = true,
): State<ProjectionSnapshot> {
    val state = remember(projection) {
        mutableStateOf(projection?.currentSnapshot ?: ProjectionSnapshot.EMPTY)
    }
    LaunchedEffect(projection, active) {
        if (!active) return@LaunchedEffect
        val proj = projection ?: return@LaunchedEffect
        var seenRevision = state.value.revision
        while (true) {
            val snap = proj.currentSnapshot
            if (snap.revision != seenRevision) {
                seenRevision = snap.revision
                state.value = snap
            }
            withFrameNanos { }
        }
    }
    return state
}

/**
 * Republished once per rendered 3D frame (not on every display frame), so
 * nodes, callout lines and hit zones follow the rotating 3D scene without
 * recomposing the whole map HUD twice as often as the scene changes.
 */
@Composable
fun rememberProjectionFrame(
    projection: ScreenProjection?,
    active: Boolean = true,
): FloatArray {
    val frame by produceState(
        initialValue = projection?.snapshot() ?: FloatArray(0),
        key1 = projection,
        key2 = active,
    ) {
        if (!active) return@produceState
        val proj = projection ?: return@produceState
        var seenRevision = -1L
        while (true) {
            val snap = proj.currentSnapshot
            if (snap.revision != seenRevision) {
                seenRevision = snap.revision
                value = snap.coords
            }
            withFrameNanos { }
        }
    }
    return frame
}
