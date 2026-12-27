package io.github.mejdi14.oddscroll.fanbook

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.roundToInt

/** [initialIndex] is the page on the left of the first spread. */
@Composable
fun rememberFanBookScrollState(initialIndex: Int = 0): FanBookScrollState =
    remember { FanBookScrollState(initialIndex) }

/**
 * Position in a circular book. One turn advances two pictures, the front and
 * back of one leaf. A two-picture book swaps sides instead of standing still.
 */
@Stable
class FanBookScrollState internal constructor(initialIndex: Int) {
    private var count by mutableIntStateOf(0)
    private var left by mutableIntStateOf(initialIndex)
    internal val stride get() = if (count == 2) 1 else 2

    /** Left page of the last completed spread, or zero when empty. */
    val currentIndex: Int get() = if (count == 0) 0 else left.mod(count)

    /** Includes holding a page still with a finger. */
    val isScrollInProgress: Boolean get() = held || turn != null

    // Signed fraction of a turn. Both fans and both faces are drawn from this
    // one value so grabbing a moving page also freezes its followers.
    internal var travel by mutableFloatStateOf(0f)
        private set
    internal class Turn(val target: Int)
    internal var turn by mutableStateOf<Turn?>(null)
        private set
    internal var interactions by mutableIntStateOf(0)
        private set
    private var held by mutableStateOf(false)
    private var reduced = false

    internal fun configure(size: Int, reducedMotion: Boolean) {
        if (count != size) {
            count = size
            if (size > 0) left = left.mod(size)
            held = false
            finish(0)
        }
        reduced = reducedMotion
        if (reduced) turn?.let { finish(it.target) }
    }

    /** Turn the right leaf to the left. An opposite turn in flight unwinds first. */
    fun next() = request(1)

    /** Turn the left leaf to the right. */
    fun previous() = request(-1)

    /** Stop the current gesture or animation and open at [index], wrapping at either end. */
    fun scrollTo(index: Int) {
        interactions++
        held = false
        finish(0)
        left = if (count > 0) index.mod(count) else index
    }

    private fun request(direction: Int) {
        if (held || count < 2) return
        interactions++
        settle(if (travel * direction < 0f) 0 else direction)
    }

    internal fun autoTurn() {
        if (!reduced && count > 1 && !isScrollInProgress) settle(1)
    }

    internal fun hold() {
        interactions++
        held = true
        turn = null
    }

    internal fun drag(fraction: Float) {
        if (held && !reduced) travel = fraction
    }

    internal fun release(target: Int) {
        if (!held) return
        held = false
        settle(target)
    }

    private fun settle(target: Int) {
        if (reduced || travel == target.toFloat()) {
            finish(target)
        } else if (turn?.target != target) {
            turn = Turn(target)
        }
    }

    internal suspend fun play(motion: Turn) {
        val start = travel
        val duration = (920 * abs(motion.target - start)).roundToInt().coerceAtLeast(160)
        animate(
            initialValue = start,
            targetValue = motion.target.toFloat(),
            animationSpec = tween(
                durationMillis = duration,
                easing = if (start == 0f) FastOutSlowInEasing else LinearOutSlowInEasing,
            ),
        ) { value, _ ->
            if (turn === motion) travel = value
        }
        if (turn === motion) finish(motion.target)
    }

    private fun finish(direction: Int) {
        if (direction != 0 && count > 1) left = (left + stride * direction).mod(count)
        travel = 0f
        turn = null
    }
}
