package io.github.mejdi14.oddscroll.floatingedgearc

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.mejdi14.oddscroll.internal.wrapDelta
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

private const val FLING_REACH_FACTOR = 0.22f
private const val MAX_FLING_REACH = 5f
private const val MAX_SPRING_VELOCITY = 16f
private const val RUBBER_BAND_RESISTANCE = 0.25f
private const val MAX_OVERSCROLL = 0.45f
private const val POSITION_REBASE_THRESHOLD = 100_000f

private data class SnapRequest(
    val id: Long,
    val target: Float,
    val initialVelocity: Float = 0f,
)

/**
 * Remembers a [FloatingEdgeArcScrollState] starting at [initialIndex].
 *
 * When [infinite] is true and there is more than one item, indices wrap continuously in both
 * directions. When false, travel clamps to the list bounds.
 */
@Composable
fun rememberFloatingEdgeArcScrollState(
    initialIndex: Int = 0,
    infinite: Boolean = true,
): FloatingEdgeArcScrollState = remember { FloatingEdgeArcScrollState(initialIndex, infinite) }

/**
 * Continuous scroll state for [FloatingEdgeArcScroll], measured in item steps along the arc.
 *
 * Positive travel advances forward through the list, bringing lower orbs up to the center.
 */
class FloatingEdgeArcScrollState internal constructor(
    initialIndex: Int,
    infinite: Boolean,
) {
    internal var position by mutableFloatStateOf(initialIndex.toFloat())
        private set

    private var itemCount by mutableIntStateOf(0)
    private var infiniteMode by mutableStateOf(infinite)
    private var reducedMotion = false
    private var configured = false

    private var dragging by mutableStateOf(false)
    private var snapRequest by mutableStateOf<SnapRequest?>(null)
    private var nextSnapId = 0L

    private val effectiveInfinite: Boolean
        get() = infiniteMode && itemCount > 1

    /** Nearest whole slot index along the continuous scroll axis. */
    internal val nearestSlot: Int by derivedStateOf { position.roundToInt() }

    /** Index of the item currently centered on the arc, or 0 when the list is empty. */
    val currentIndex: Int by derivedStateOf {
        val count = itemCount
        when {
            count <= 0 -> 0
            infiniteMode -> position.roundToInt().mod(count)
            else -> position.roundToInt().coerceIn(0, count - 1)
        }
    }

    /** True while the user is dragging the arc or a snap animation is settling. */
    val isScrollInProgress: Boolean
        get() = dragging || snapRequest != null

    /** Jumps directly to [index] without animation. */
    fun scrollTo(index: Int) {
        snapRequest = null
        dragging = false
        val count = itemCount
        position = when {
            count <= 0 -> if (configured) 0f else index.toFloat()
            effectiveInfinite -> index.mod(count).toFloat()
            else -> index.coerceIn(0, count - 1).toFloat()
        }
    }

    /**
     * Smoothly settles onto [index]. Travels along the shortest wrap-around route when infinite,
     * or directly to the clamped index when finite.
     */
    fun animateScrollTo(index: Int) {
        if (dragging) return
        val count = itemCount
        if (count <= 0) return
        val target = if (effectiveInfinite) {
            val wrapped = index.mod(count).toFloat()
            (position + wrapDelta(position, wrapped, count)).roundToInt().toFloat()
        } else {
            index.coerceIn(0, count - 1).toFloat()
        }
        settleTo(target, initialVelocity = 0f)
    }

    /** Advances by [by] whole steps from the active snap target or current resting position. */
    fun step(by: Int) {
        if (dragging || by == 0) return
        val count = itemCount
        if (count <= 0) return
        val base = (snapRequest?.target ?: position).roundToInt()
        val next = if (effectiveInfinite) {
            base + by
        } else {
            (base + by).coerceIn(0, count - 1)
        }
        settleTo(next.toFloat(), initialVelocity = 0f)
    }

    internal fun animateScrollToSlot(slot: Int) {
        if (dragging) return
        val count = itemCount
        if (count <= 0) return
        val target = if (effectiveInfinite) {
            slot.toFloat()
        } else {
            slot.coerceIn(0, count - 1).toFloat()
        }
        settleTo(target, initialVelocity = 0f)
    }

    internal fun updateConfig(count: Int, infinite: Boolean, reducedMotion: Boolean) {
        val safeCount = count.coerceAtLeast(0)
        val wasConfigured = configured
        val wasInfinite = effectiveInfinite
        itemCount = safeCount
        infiniteMode = infinite
        this.reducedMotion = reducedMotion
        configured = true

        if (safeCount == 0) {
            snapRequest = null
            dragging = false
            position = 0f
            return
        }

        val maxPos = (safeCount - 1).toFloat()
        if (!wasConfigured) {
            position = if (effectiveInfinite) {
                position.roundToInt().mod(safeCount).toFloat()
            } else {
                position.coerceIn(0f, maxPos)
            }
        } else if (wasInfinite && !effectiveInfinite) {
            position = position.mod(safeCount.toFloat()).coerceIn(0f, maxPos)
            snapRequest = snapRequest?.let { req ->
                req.copy(target = req.target.roundToInt().mod(safeCount).toFloat())
            }
        } else if (!effectiveInfinite) {
            if (!dragging) {
                position = position.coerceIn(0f, maxPos)
            }
            snapRequest = snapRequest?.let { req ->
                req.copy(target = req.target.coerceIn(0f, maxPos))
            }
        }

        if (reducedMotion) {
            snapRequest?.let { req ->
                snapRequest = null
                position = req.target
            }
        }
    }

    internal fun startDrag() {
        dragging = true
        snapRequest = null
    }

    internal fun dragBy(deltaSteps: Float) {
        if (!deltaSteps.isFinite() || itemCount <= 0) return
        if (effectiveInfinite) {
            position += deltaSteps
            return
        }
        val maxPos = (itemCount - 1).toFloat()
        if (reducedMotion) {
            position = (position + deltaSteps).coerceIn(0f, maxPos)
            return
        }
        val next = position + deltaSteps
        position = when {
            next < 0f && deltaSteps < 0f -> {
                (position + deltaSteps * RUBBER_BAND_RESISTANCE).coerceAtLeast(-MAX_OVERSCROLL)
            }
            next > maxPos && deltaSteps > 0f -> {
                (position + deltaSteps * RUBBER_BAND_RESISTANCE).coerceAtMost(maxPos + MAX_OVERSCROLL)
            }
            else -> next.coerceIn(-MAX_OVERSCROLL, maxPos + MAX_OVERSCROLL)
        }
    }

    internal fun endDrag(stepVelocity: Float) {
        if (!dragging) return
        dragging = false
        val count = itemCount
        if (count <= 0) return

        val velocity = if (stepVelocity.isFinite()) stepVelocity else 0f
        val reach = (velocity * FLING_REACH_FACTOR).coerceIn(-MAX_FLING_REACH, MAX_FLING_REACH)
        val rawTarget = (position + reach).roundToInt()
        val targetSlot = if (effectiveInfinite) rawTarget else rawTarget.coerceIn(0, count - 1)
        val target = targetSlot.toFloat()

        val remaining = target - position
        val initialVelocity = when {
            !effectiveInfinite && remaining * velocity < 0f -> 0f
            !effectiveInfinite && (targetSlot == 0 || targetSlot == count - 1) && abs(remaining) < 0.5f -> {
                velocity.coerceIn(-4f, 4f)
            }
            else -> velocity.coerceIn(-MAX_SPRING_VELOCITY, MAX_SPRING_VELOCITY)
        }
        settleTo(target, initialVelocity = initialVelocity)
    }

    internal fun cancelDrag() {
        if (!dragging) return
        dragging = false
        val count = itemCount
        if (count <= 0) return
        val rawTarget = position.roundToInt()
        val targetSlot = if (effectiveInfinite) rawTarget else rawTarget.coerceIn(0, count - 1)
        settleTo(targetSlot.toFloat(), initialVelocity = 0f)
    }

    private fun settleTo(target: Float, initialVelocity: Float) {
        if (reducedMotion || (abs(target - position) < 0.001f && abs(initialVelocity) < 0.05f)) {
            snapRequest = null
            position = target
            return
        }
        snapRequest = SnapRequest(
            id = ++nextSnapId,
            target = target,
            initialVelocity = initialVelocity,
        )
    }

    internal suspend fun runSnaps() {
        snapshotFlow { snapRequest }.collectLatest { request ->
            if (request == null) return@collectLatest
            animate(
                initialValue = position,
                targetValue = request.target,
                initialVelocity = request.initialVelocity,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = 160f,
                    visibilityThreshold = 0.001f,
                ),
            ) { value, _ ->
                if (snapRequest == request) position = value
            }
            if (snapRequest == request) {
                var settled = request.target
                if (effectiveInfinite && itemCount > 0 && abs(settled) > POSITION_REBASE_THRESHOLD) {
                    settled = settled.roundToInt().mod(itemCount).toFloat()
                }
                position = settled
                snapRequest = null
            }
        }
    }
}
