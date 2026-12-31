package io.github.mejdi14.oddscroll.yeardial

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.mejdi14.oddscroll.internal.wrapDelta
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

internal const val MONTHS = 12

/** Remembers a dial with January at index zero. Indices wrap in either direction. */
@Composable
fun rememberYearDialScrollState(initialIndex: Int = 0): YearDialScrollState =
    remember { YearDialScrollState(initialIndex) }

/** A continuous position in months. Positive travel brings the next month down from above. */
class YearDialScrollState internal constructor(initialIndex: Int) {
    internal var position by mutableFloatStateOf(initialIndex.mod(MONTHS).toFloat())
        private set
    private var target by mutableStateOf<Float?>(null)
    private var dragging by mutableStateOf(false)

    /** Index of the month nearest the horizontal center line. */
    val currentIndex by derivedStateOf { position.roundToInt().mod(MONTHS) }

    /** True during direct manipulation and animated snaps. External playback can yield to these. */
    val isScrollInProgress: Boolean get() = dragging || target != null

    /** Centers [index] immediately. */
    fun scrollTo(index: Int) {
        target = null
        position = index.mod(MONTHS).toFloat()
    }

    /** Supplies a fractional month for a custom playback clock while the dial is idle. */
    fun seek(monthPosition: Float) {
        require(monthPosition.isFinite())
        if (!isScrollInProgress) position = monthPosition.mod(MONTHS.toFloat())
    }

    /** Snaps to [index] by the shortest route, including across New Year. */
    fun animateScrollTo(index: Int) {
        if (!dragging) target = position + wrapDelta(position, index.mod(MONTHS).toFloat(), MONTHS)
    }

    /** Advances by whole months, accumulating consecutive wheel steps before the spring settles. */
    fun step(by: Int) {
        if (!dragging && by != 0) target = (target ?: position).roundToInt() + by.toFloat()
    }

    internal fun startDrag() {
        dragging = true
        target = null
    }

    internal fun dragBy(months: Float) {
        position += months
    }

    internal fun release() {
        if (!dragging) return
        dragging = false
        target = position.roundToInt().toFloat()
    }

    internal suspend fun runSnaps() {
        snapshotFlow { target }.collectLatest { end ->
            if (end == null) return@collectLatest
            animate(
                initialValue = position,
                targetValue = end,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = 350f, visibilityThreshold = 0.001f),
            ) { value, _ ->
                if (target == end) position = value
            }
            if (target == end) scrollTo(end.roundToInt())
        }
    }
}
