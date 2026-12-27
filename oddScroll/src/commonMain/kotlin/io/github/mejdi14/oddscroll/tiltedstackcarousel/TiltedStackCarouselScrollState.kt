package io.github.mejdi14.oddscroll.tiltedstackcarousel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/** Creates the controller for a [TiltedStackCarouselScroll]. Indices wrap in either direction. */
@Composable
fun rememberTiltedStackCarouselScrollState(
    initialIndex: Int = 0,
    autoplay: Boolean = true,
): TiltedStackCarouselScrollState = remember { TiltedStackCarouselScrollState(initialIndex, autoplay) }

/**
 * [currentIndex] follows the picture nearest the centre, even during a drag.
 * [autoplay] is the play button's setting. Pausing temporarily on hover or
 * while inspecting a picture leaves that setting and the timer intact.
 */
class TiltedStackCarouselScrollState internal constructor(initialIndex: Int, autoplay: Boolean) {
    private var count by mutableIntStateOf(0)
    private var pendingIndex = initialIndex

    // Keep the spring local to one gap. Crossing a seam never sends the
    // stack (or the counter) back through the entire collection.
    internal var anchor by mutableIntStateOf(0)
        private set
    internal var travel by mutableFloatStateOf(0f)
        private set
    private var destination by mutableIntStateOf(0)
    private var velocity = 0f
    private var dragging by mutableStateOf(false)

    internal val nearest by derivedStateOf { anchor + travel.roundToInt() }
    val currentIndex by derivedStateOf { if (count == 0) 0 else nearest.mod(count) }

    var autoplay by mutableStateOf(autoplay)
    var isExpanded by mutableStateOf(false)
        private set
    val isScrollInProgress by derivedStateOf { dragging || destination != anchor || travel != 0f }

    internal var pressed by mutableStateOf(false)
    internal var hovered by mutableStateOf<Int?>(null)
    internal var reduced by mutableStateOf(false)
        private set
    internal var deal by mutableFloatStateOf(0f)
        private set
    internal var progress by mutableFloatStateOf(0f)
        private set
    internal var expansion by mutableFloatStateOf(0f)
        private set
    // Keep the enlarged layer on the same picture while a new step closes it.
    private var inspectedSlot by mutableIntStateOf(0)
    internal val frontSlot by derivedStateOf {
        if (isExpanded || expansion > 0f) inspectedSlot else null
    }

    internal fun bind(size: Int) {
        if (count == size) return
        if (count > 0) pendingIndex = currentIndex
        count = size
        hovered = null
        pressed = false
        scrollTo(pendingIndex)
        deal = if (reduced) 1f else 0f
    }

    /** Centre [index] immediately, cancelling a drag, inspection or queued steps. */
    fun scrollTo(index: Int) {
        pendingIndex = index
        anchor = if (count == 0) 0 else index.mod(count)
        destination = anchor
        dragging = false
        velocity = 0f
        travel = 0f
        progress = 0f
        isExpanded = false
        expansion = 0f
        deal = 1f
    }

    /** Advance one picture, or move back one when [direction] is negative. */
    fun step(direction: Int = 1) {
        if (count < 2 || direction == 0) return
        val delta = direction.sign
        // A reversal abandons any accumulated key repeats immediately.
        val from = if ((destination - nearest).sign == delta) destination else nearest
        moveTo(anchor + (from + delta - anchor).coerceIn(-3, 3))
    }

    /** Straighten and enlarge the middle card, or return it to the stack. */
    fun toggleExpanded() {
        if (count == 0) return
        moveTo(nearest)
        isExpanded = !isExpanded
        if (isExpanded) inspectedSlot = nearest
        if (reduced) expansion = if (isExpanded) 1f else 0f
    }

    internal fun tap(slot: Int?) {
        when {
            isExpanded || slot == nearest -> toggleExpanded()
            slot != null -> moveTo(slot)
        }
    }

    private fun moveTo(slot: Int) {
        deal = 1f
        dragging = false
        destination = slot
        if (destination != nearest) {
            isExpanded = false
            progress = 0f
        }
        if (travel == 0f && anchor == destination) velocity = 0f
        if (reduced) settleImmediately()
    }

    internal fun startDrag() {
        deal = 1f
        isExpanded = false
        progress = 0f
        dragging = true
        if (reduced) expansion = 0f
        velocity = 0f
        // Take hold at the exact visual position, even halfway through a step.
        val shift = travel.roundToInt()
        anchor += shift
        travel -= shift
        destination = anchor
    }

    internal fun dragBy(distance: Float) {
        if (dragging) travel = (travel + distance).coerceIn(-1f, 1f)
    }

    internal fun endDrag(speed: Float) {
        if (!dragging) return
        velocity = speed.coerceIn(-4f, 4f)
        val step = when {
            abs(speed) > 0.9f -> speed.sign.toInt()
            abs(travel) > 0.19f -> travel.sign.toInt()
            else -> 0
        }
        moveTo(anchor + step)
    }

    internal fun setReducedMotion(value: Boolean) {
        reduced = value
        if (value) {
            autoplay = false
            deal = 1f
            if (!dragging) settleImmediately()
        }
    }

    private fun settleImmediately() {
        anchor = destination
        travel = 0f
        velocity = 0f
        expansion = if (isExpanded) 1f else 0f
    }

    private val timing get() = autoplay && !reduced && count > 1 && !pressed &&
        hovered == null && !isExpanded && expansion == 0f && !isScrollInProgress

    internal val needsFrame get() = deal < 1f || (!dragging && isScrollInProgress) ||
        expansion != (if (isExpanded) 1f else 0f) || timing

    internal fun advance(ms: Float, autoplayMillis: Int) {
        if (deal < 1f) {
            deal = min(1f, deal + ms / 910f)
            return
        }
        if (!dragging && isScrollInProgress) {
            val step = (destination - anchor).sign
            // Substep for a consistent, slightly underdamped landing on slow displays.
            var remaining = ms / 1000f
            while (remaining > 0f) {
                val dt = min(remaining, 0.005f)
                velocity += ((step - travel) * 295f - 24f * velocity) * dt
                travel += velocity * dt
                remaining -= dt
            }
            if (abs(step - travel) < 0.001f && abs(velocity) < 0.025f) {
                anchor += step
                travel = 0f
                velocity = 0f
            }
        }
        val enlarge = isExpanded && !isScrollInProgress
        expansion = (expansion + (if (enlarge) ms else -ms) / 320f).coerceIn(0f, 1f)
        if (timing) {
            progress += ms / autoplayMillis.coerceAtLeast(1)
            if (progress >= 1f) step()
        }
    }
}
