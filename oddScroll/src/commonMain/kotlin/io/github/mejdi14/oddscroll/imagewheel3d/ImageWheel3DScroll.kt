package io.github.mejdi14.oddscroll.imagewheel3d

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.pageLeft
import androidx.compose.ui.semantics.pageRight
import androidx.compose.ui.semantics.scrollToIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.flow.first
import kotlin.math.abs

/** A square center crop of [image]. [label] describes it to assistive technology. */
data class ImageWheel3DItem(val image: ImageBitmap, val label: String = "")

/**
 * An elevated ring of radial image cards. The cards part at the front and turn
 * face-on as they approach the opening. The wheel fills its available bounds.
 *
 * Drag horizontally, scrub with a mouse wheel or trackpad, or tap any visible
 * card to bring it to the front. Arrow keys move one place while focused.
 * [reducedMotion] skips throws and animated snapping, as does a zero system
 * animation duration scale. [state] can also drive the wheel programmatically.
 */
@Composable
fun ImageWheel3DScroll(
    items: List<ImageWheel3DItem>,
    modifier: Modifier = Modifier,
    state: ImageWheel3DScrollState = rememberImageWheel3DScrollState(),
    background: Color = Color.White,
    reducedMotion: Boolean = false,
) {
    val count = items.size
    val scene = remember(count) { WheelScene(count) }
    val focus = remember { FocusRequester() }
    SideEffect { state.bind(count) }

    LaunchedEffect(state, reducedMotion) {
        val duration = coroutineContext[MotionDurationScale]
        snapshotFlow { reducedMotion || duration?.scaleFactor == 0f }.collect {
            state.reduceMotion(it)
        }
    }
    LaunchedEffect(state) {
        while (true) {
            snapshotFlow { state.needsFrame }.first { it }
            var previous = withFrameNanos { it }
            while (state.needsFrame) {
                withFrameNanos { now ->
                    state.advance(((now - previous) / 1_000_000_000f).coerceIn(0f, 0.05f))
                    previous = now
                }
            }
        }
    }

    Canvas(
        modifier.fillMaxSize().clipToBounds()
            .semantics {
                items.getOrNull(state.currentIndex)?.let { item ->
                    if (item.label.isNotBlank()) contentDescription = item.label
                    stateDescription = "${state.currentIndex + 1} / $count"
                }
                if (count > 1) {
                    pageLeft {
                        state.step(-1)
                        true
                    }
                    pageRight {
                        state.step(1)
                        true
                    }
                    scrollToIndex { index ->
                        if (index !in items.indices) return@scrollToIndex false
                        state.animateScrollTo(index)
                        true
                    }
                }
            }
            .focusRequester(focus)
            .onKeyEvent { event ->
                if (count < 2 || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionLeft, Key.DirectionUp -> state.step(-1)
                    Key.DirectionRight, Key.DirectionDown -> state.step(1)
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable(enabled = count > 1)
            .then(if (count > 1) Modifier.wheelInput(state, scene, focus) else Modifier),
    ) {
        drawRect(background)
        scene.draw(this, items, state.phase)
    }
}

private fun Modifier.wheelInput(
    state: ImageWheel3DScrollState,
    scene: WheelScene,
    focus: FocusRequester,
): Modifier = pointerInput(state, scene, focus) {
    awaitEachGesture {
        val down = awaitFirstDown()
        focus.requestFocus()
        state.press()
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var last = down.position
        var dragging = false
        val slop = viewConfiguration.touchSlop
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.isConsumed) break
                val point = change.position
                tracker.addPosition(change.uptimeMillis, point)
                val pitch = (wheelWidth(size.width.toFloat(), size.height.toFloat()) * 0.13f)
                    .coerceAtLeast(1f)
                val travel = point - down.position
                if (!dragging && travel.getDistance() > slop) {
                    dragging = true
                    last = down.position + travel * (slop / travel.getDistance())
                }
                if (dragging) {
                    state.drag((last.x - point.x) / pitch)
                    last = point
                    change.consume()
                }
                if (!change.pressed) {
                    if (dragging) {
                        state.release(-tracker.calculateVelocity().x / pitch)
                    } else {
                        scene.pick(point)?.let {
                            change.consume()
                            state.animateScrollTo(it)
                        }
                    }
                    break
                }
            }
        } finally {
            // Cancellation or a tap on the stage still settles an interrupted throw.
            state.release(0f)
        }
    }
}.pointerInput(state, scene) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.firstOrNull() ?: continue
            val delta = change.scrollDelta
            if (change.isConsumed || delta == Offset.Zero) continue
            val by = if (abs(delta.x) > abs(delta.y)) delta.x else delta.y
            state.wheel(by.coerceIn(-3f, 3f))
            change.consume()
        }
    }
}
