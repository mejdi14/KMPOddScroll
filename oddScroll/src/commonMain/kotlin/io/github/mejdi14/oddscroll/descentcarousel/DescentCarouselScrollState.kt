package io.github.mejdi14.oddscroll.descentcarousel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

@Composable
fun rememberDescentCarouselScrollState(initialIndex: Int = 0): DescentCarouselScrollState =
    remember { DescentCarouselScrollState(initialIndex) }

/** A bounded column of levels. Opening a level holds the column until the water recedes. */
@Stable
class DescentCarouselScrollState internal constructor(initialIndex: Int) {
    private var last = -1
    private var target = initialIndex.coerceAtLeast(0)
    private var dragging = false
    private var dragStart = 0f
    private var reduced = false

    internal var position by mutableFloatStateOf(target.toFloat())
        private set
    internal var flood by mutableFloatStateOf(0f)
        private set

    /** Nearest visible level, zero-based. Zero for an empty list. */
    val currentIndex by derivedStateOf { position.roundToInt() }

    /** True from the request to open until the request to close. */
    var isDetailOpen by mutableStateOf(false)
        private set

    internal val showingDetail by derivedStateOf { isDetailOpen || flood > 0f }

    internal fun resize(count: Int) {
        if (count > 0 && last == count - 1) return
        last = count - 1
        dragging = false
        if (last < 0 || position.roundToInt() > last) {
            isDetailOpen = false
            flood = 0f
        }
        if (last < 0) {
            position = 0f
        } else {
            scrollToBounded(target.coerceIn(0, last))
        }
    }

    /** Move by [delta] levels relative to the current destination. */
    fun step(delta: Int) {
        if (last < 0) return
        animateScrollTo(target + delta.coerceIn(-target, last - target))
    }

    /** Jump immediately. Navigation is ignored while the detail is visible. */
    fun scrollTo(index: Int) {
        if (last < 0 || showingDetail) return
        scrollToBounded(index.coerceIn(0, last))
    }

    private fun scrollToBounded(index: Int) {
        dragging = false
        target = index
        position = index.toFloat()
    }

    /** Settle at [index], clamped to the available levels. */
    fun animateScrollTo(index: Int) {
        if (last < 0 || showingDetail) return
        dragging = false
        target = index.coerceIn(0, last)
        if (reduced) position = target.toFloat()
    }

    /** Open the level currently in front, even during a multi-level move. */
    fun openDetail() {
        if (last < 0) return
        dragging = false
        target = currentIndex.coerceIn(0, last)
        isDetailOpen = true
        if (reduced) flood = 1f
    }

    fun closeDetail() {
        isDetailOpen = false
        if (reduced) flood = 0f
    }

    internal fun beginDrag() {
        if (last < 1 || showingDetail) return
        dragging = true
        dragStart = position
        target = currentIndex
    }

    internal fun dragBy(levels: Float) {
        if (!dragging) return
        position = (position + levels).coerceIn(0f, last.toFloat())
        target = currentIndex
    }

    internal fun endDrag() {
        if (!dragging) return
        dragging = false
        // A short, deliberate swipe from a resting card should advance one stop.
        val start = dragStart.roundToInt()
        val distance = position - dragStart
        if (target == start && abs(distance) >= 0.22f && abs(dragStart - start) < 0.05f) {
            target = (start + if (distance > 0) 1 else -1).coerceIn(0, last)
        }
        if (reduced) position = target.toFloat()
    }

    internal fun setReducedMotion(value: Boolean) {
        reduced = value
        if (value) {
            if (!dragging && last >= 0) position = target.toFloat()
            flood = if (isDetailOpen) 1f else 0f
        }
    }

    internal fun advance(seconds: Float) {
        if (!dragging && position != target.toFloat()) {
            val remaining = target - position
            position = if (abs(remaining) < 0.001f) target.toFloat()
            else position + remaining * (1f - exp(-10f * seconds))
        }
        val direction = if (isDetailOpen) 1f else -1f
        flood = (flood + direction * seconds / 0.84f).coerceIn(0f, 1f)
    }
}
