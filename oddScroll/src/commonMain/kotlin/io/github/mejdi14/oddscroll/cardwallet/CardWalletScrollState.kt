package io.github.mejdi14.oddscroll.cardwallet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.mejdi14.oddscroll.internal.frameRate
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun rememberCardWalletScrollState(initialIndex: Int = 0): CardWalletScrollState =
    remember { CardWalletScrollState(initialIndex) }

/** A finite deck. All five layouts share one position, measured in cards. */
class CardWalletScrollState internal constructor(initialIndex: Int) {
    internal var position by mutableFloatStateOf(initialIndex.coerceAtLeast(0).toFloat())
        private set
    private var lastIndex = Int.MAX_VALUE
    private var target = position
    private var dragging by mutableStateOf(false)
    private var settling by mutableStateOf(false)
    private var previous = position

    /** Signed scroll speed, smoothed and capped for the list's tilt and spacing. */
    internal var motion by mutableFloatStateOf(0f)
        private set
    internal val needsFrame get() = isScrollInProgress || motion != 0f

    val currentIndex by derivedStateOf { position.roundToInt() }
    val isScrollInProgress: Boolean get() = dragging || settling

    internal fun resize(count: Int) {
        lastIndex = (count - 1).coerceAtLeast(0)
        if (position > lastIndex || target > lastIndex) scrollTo(currentIndex)
    }

    fun scrollTo(index: Int) {
        target = index.coerceIn(0, lastIndex).toFloat()
        position = target
        previous = position
        motion = 0f
        settling = false
    }

    fun animateScrollTo(index: Int) {
        target = index.coerceIn(0, lastIndex).toFloat()
        settling = position != target
    }

    fun step(by: Int) = animateScrollTo((if (settling) target.roundToInt() else currentIndex) + by)

    internal fun startDrag() {
        dragging = true
        settling = false
    }

    internal fun drag(by: Float) {
        position = (position + by).coerceIn(0f, lastIndex.toFloat())
    }

    internal fun release(velocity: Float) {
        dragging = false
        animateScrollTo((position + velocity * 0.18f).roundToInt())
    }

    internal fun advance(elapsedMs: Float) {
        if (settling) {
            position += (target - position) * frameRate(0.13f, elapsedMs)
            if (abs(target - position) < 0.001f) {
                position = target
                settling = false
            }
        }
        val speed = ((position - previous) * 80f / elapsedMs).coerceIn(-1f, 1f)
        previous = position
        motion += (speed - motion) * frameRate(0.21f, elapsedMs)
        if (speed == 0f && abs(motion) < 0.001f) motion = 0f
    }
}
