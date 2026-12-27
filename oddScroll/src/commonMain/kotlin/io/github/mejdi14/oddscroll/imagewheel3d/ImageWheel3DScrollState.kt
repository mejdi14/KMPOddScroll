package io.github.mejdi14.oddscroll.imagewheel3d

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/** Remembers a wheel starting with [initialIndex] facing the viewer. */
@Composable
fun rememberImageWheel3DScrollState(initialIndex: Int = 0): ImageWheel3DScrollState =
    remember { ImageWheel3DScrollState(initialIndex) }

/** Position and navigation of one [ImageWheel3DScroll]. All indices wrap around the ring. */
class ImageWheel3DScrollState internal constructor(initialIndex: Int) {
    /** Index nearest the opening, or zero when empty. */
    var currentIndex by mutableIntStateOf(0)
        private set

    /** Includes direct input, the pause between wheel events and the final snap. */
    var isScrollInProgress by mutableStateOf(false)
        private set

    internal var phase by mutableFloatStateOf(0f)
        private set
    internal var needsFrame by mutableStateOf(false)
        private set

    private var count = 0
    private var selection = initialIndex
    private var target = 0f
    private var velocity = 0f
    private var wheelPause = 0f
    private var held = false
    private var reduced = false

    internal fun bind(size: Int) {
        if (count == size) return
        count = size
        stop()
        phase = if (size == 0) 0f else selection.mod(size).toFloat()
        updateIndex()
    }

    internal fun reduceMotion(enabled: Boolean) {
        reduced = enabled
        if (enabled && needsFrame) scrollTo(target.roundToInt())
    }

    /** Immediately centers [index], interrupting any previous motion. */
    fun scrollTo(index: Int) {
        if (count == 0) return
        stop()
        phase = index.mod(count).toFloat()
        updateIndex()
    }

    /** Takes the shorter path to [index]. */
    fun animateScrollTo(index: Int) {
        if (count < 2) return
        val delta = index.mod(count) - phase
        settle(phase + delta - (delta / count).roundToInt() * count)
    }

    /** Advances [by] places. Repeated steps accumulate while the wheel turns. */
    fun step(by: Int = 1) {
        if (count < 2 || by == 0) return
        val from = if (needsFrame && wheelPause == 0f) target else phase.roundToInt().toFloat()
        settle(from + by % count)
    }

    internal fun press() {
        if (count < 2) return
        stop()
        held = true
        isScrollInProgress = true
    }

    internal fun drag(by: Float) {
        if (!held) return
        phase = (phase + by) % count
        updateIndex()
    }

    internal fun release(speed: Float) {
        if (!held) return
        // Project a short distance along the release velocity before choosing a slot.
        val launch = if (reduced) 0f else speed.coerceIn(-28f, 28f)
        settle(phase + launch * 0.18f, launch)
    }

    internal fun wheel(by: Float) {
        if (held || count < 2) return
        // Keep sub-notch movement while scrubbing. Rebase both ends together
        // on long runs so the interpolation never crosses the wrap seam.
        if (wheelPause <= 0f) target = phase
        target += by
        val turns = (target / count).toInt() * count
        target -= turns
        phase = if (reduced) target else phase - turns
        if (reduced) updateIndex()
        wheelPause = 0.14f
        isScrollInProgress = true
        needsFrame = true
    }

    private fun settle(destination: Float, speed: Float = 0f) {
        target = destination.roundToInt().toFloat()
        if (reduced || (target == phase && speed == 0f)) {
            scrollTo(target.roundToInt())
            return
        }
        held = false
        velocity = speed
        wheelPause = 0f
        isScrollInProgress = true
        needsFrame = true
    }

    internal fun advance(seconds: Float) {
        if (!needsFrame) return
        if (wheelPause > 0f) {
            phase += (target - phase) * (1f - exp(-32f * seconds))
            updateIndex()
            wheelPause -= seconds
            if (wheelPause <= 0f) settle(target)
            return
        }
        // Exact critically damped spring step, in cards and seconds.
        val omega = 14f
        val error = phase - target
        val slope = velocity + omega * error
        val decay = exp(-omega * seconds)
        phase = target + (error + slope * seconds) * decay
        velocity = (velocity - omega * slope * seconds) * decay
        if (abs(phase - target) < 0.0005f && abs(velocity) < 0.01f) {
            scrollTo(target.roundToInt())
        } else {
            updateIndex()
        }
    }

    private fun updateIndex() {
        if (count > 0) selection = phase.roundToInt().mod(count)
        currentIndex = if (count == 0) 0 else selection
    }

    private fun stop() {
        held = false
        wheelPause = 0f
        velocity = 0f
        needsFrame = false
        isScrollInProgress = false
    }
}
