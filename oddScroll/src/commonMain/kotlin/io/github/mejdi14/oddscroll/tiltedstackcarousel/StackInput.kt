package io.github.mejdi14.oddscroll.tiltedstackcarousel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.math.abs

/** Hit test the same projected squares Compose drew, in front-to-back order. */
internal class StackSurface {
    var stage: LayoutCoordinates? = null
    val cards = mutableMapOf<Int, LayoutCoordinates>()
    var mouse by mutableStateOf<Offset?>(null)
    var light by mutableStateOf(Offset.Zero)
        private set

    fun hit(point: Offset, state: TiltedStackCarouselScrollState): Int? {
        val viewport = stage?.takeIf { it.isAttached } ?: return null
        var best: Int? = null
        for ((slot, card) in cards) {
            val inFront = state.frontSlot == slot
            if (!card.isAttached || (!inFront && best != null && slot < best)) continue
            val local = card.localPositionOf(viewport, point)
            val side = card.size.width.toFloat()
            if (side <= 0f || local.x !in 0f..side || local.y !in 0f..side) continue
            val radius = side * 0.038f
            val inside = Offset(
                local.x.coerceIn(radius, side - radius),
                local.y.coerceIn(radius, side - radius),
            )
            if ((local - inside).getDistance() > radius) continue
            light = local * (2f / side) - Offset(1f, 1f)
            if (inFront) return slot
            best = slot
        }
        return best
    }

    fun refreshHover(state: TiltedStackCarouselScrollState) {
        state.hovered = mouse?.let { hit(it, state) }
    }
}

internal fun Modifier.stackInput(
    surface: StackSurface,
    state: TiltedStackCarouselScrollState,
    focus: FocusRequester,
    sidePx: Float,
    count: Int,
    enabled: Boolean,
): Modifier = pointerInput(surface, sidePx, enabled) {
    if (!enabled) return@pointerInput
    val tracker = VelocityTracker()
    val pitch = sidePx * PITCH
    val slop = viewConfiguration.touchSlop
    var pointer: PointerId? = null
    var down = Offset.Zero
    var swiping = false
    var moved = false
    var lastWheel = -1000L
    var wheelDirection = 0
    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { pointer == null || it.id == pointer } ?: continue
                val at = change.position
                val mouse = change.type == PointerType.Mouse
                if (event.type == PointerEventType.Exit || !mouse) {
                    surface.mouse = null
                    state.hovered = null
                } else if (pointer == null) {
                    surface.mouse = at
                    surface.refreshHover(state)
                }

                if (event.type == PointerEventType.Scroll) {
                    if (count < 2 || pointer != null) continue
                    val delta = change.scrollDelta
                    val amount = if (abs(delta.y) >= abs(delta.x)) delta.y else delta.x
                    if (amount == 0f) continue
                    // A trackpad can send a long tail of inertial wheel events.
                    val direction = if (amount > 0f) 1 else -1
                    if (change.uptimeMillis - lastWheel > 115L || direction != wheelDirection) {
                        state.step(direction)
                        wheelDirection = direction
                    }
                    lastWheel = change.uptimeMillis
                    change.consume()
                    continue
                }

                if (pointer == null) {
                    if (!change.pressed || change.previousPressed || change.isConsumed) continue
                    focus.requestFocus()
                    pointer = change.id
                    state.pressed = true
                    down = at
                    moved = false
                    swiping = false
                    tracker.resetTracking()
                    tracker.addPosition(change.uptimeMillis, at)
                    change.consume()
                    continue
                }

                tracker.addPosition(change.uptimeMillis, at)
                val delta = at - down
                if (delta.getDistance() > slop) moved = true
                if (change.isConsumed) {
                    if (swiping) state.endDrag(0f)
                    pointer = null
                    state.pressed = false
                    continue
                }
                if (!swiping && count > 1 && abs(delta.y) > slop && abs(delta.y) > abs(delta.x)) {
                    swiping = true
                    state.startDrag()
                    state.dragBy(-delta.y / pitch)
                } else if (swiping) {
                    state.dragBy((change.previousPosition.y - at.y) / pitch)
                }
                change.consume()
                if (!change.pressed) {
                    if (swiping) {
                        state.endDrag(-tracker.calculateVelocity().y / pitch)
                    } else if (!moved) {
                        state.tap(surface.hit(at, state))
                    }
                    pointer = null
                    state.pressed = false
                    if (mouse) surface.mouse = at
                    surface.refreshHover(state)
                }
            }
        }
    } finally {
        if (swiping && pointer != null) state.endDrag(0f)
        state.pressed = false
        state.hovered = null
        surface.mouse = null
    }
}
