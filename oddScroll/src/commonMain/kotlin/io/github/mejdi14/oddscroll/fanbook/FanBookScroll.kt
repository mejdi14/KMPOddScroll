package io.github.mejdi14.oddscroll.fanbook

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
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
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sign

/** A square, centre-cropped picture and its spoken label. */
class FanBookPage(val image: ImageBitmap, val contentDescription: String)

/**
 * A circular book of two-sided leaves. Each consecutive pair of [items] opens
 * together. For an odd number of pictures the last one pairs with the first.
 * A single picture is displayed flat, and an empty book shows only [background].
 *
 * Tap either fan, drag a leaf across the spine or use the left and right arrow
 * keys while focused. [autoTurn] waits longer after manual input. [reducedMotion]
 * or a zero system animation scale disables autoplay, lean and animated turns.
 */
@Composable
fun FanBookScroll(
    items: List<FanBookPage>,
    modifier: Modifier = Modifier,
    state: FanBookScrollState = rememberFanBookScrollState(),
    background: Color = Color.White,
    autoTurn: Boolean = true,
    reducedMotion: Boolean = false,
) {
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val still = reducedMotion || scale?.scaleFactor == 0f
    val count = items.size
    SideEffect { state.configure(count, still) }

    val motion = state.turn
    LaunchedEffect(state, motion) {
        if (motion != null) state.play(motion)
    }
    val busy = state.isScrollInProgress
    val input = state.interactions
    val lastAuto = remember(state) { mutableStateOf(input) }
    LaunchedEffect(state, count, still, autoTurn, busy, input) {
        if (count < 2 || !autoTurn || still || busy) return@LaunchedEffect
        delay(if (lastAuto.value == input) 3600L else 8500L)
        if (input == state.interactions) {
            lastAuto.value = input
            state.autoTurn()
        }
    }

    val book = remember { BookProjection() }
    val focus = remember { FocusRequester() }
    var pointer by remember(count, still) { mutableStateOf(Offset.Zero) }
    val lean by animateOffsetAsState(
        pointer,
        spring(stiffness = 85f, visibilityThreshold = Offset(0.002f, 0.002f)),
        label = "book lean",
    )
    val controls = if (count > 1) {
        Modifier
            .focusRequester(focus)
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionRight -> state.next()
                    Key.DirectionLeft -> state.previous()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .turnPages(state, count, focus)
            .pointerInput(count, still) {
                if (still) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: continue
                        if (change.type != PointerType.Mouse) continue
                        pointer = when (event.type) {
                            PointerEventType.Exit -> Offset.Zero
                            PointerEventType.Move, PointerEventType.Enter -> {
                                if (change.pressed) continue
                                Offset(
                                    (2f * change.position.x / size.width - 1f).coerceIn(-1f, 1f),
                                    (2f * change.position.y / size.height - 1f).coerceIn(-1f, 1f),
                                )
                            }
                            else -> continue
                        }
                    }
                }
            }
    } else Modifier

    Canvas(
        modifier.fillMaxSize().background(background)
            .semantics {
                if (count == 0) return@semantics
                val left = state.currentIndex.mod(count)
                contentDescription = if (count == 1) items.first().contentDescription else {
                    items[left].contentDescription + ", " + items[(left + 1).mod(count)].contentDescription
                }
                if (count > 1) {
                    customActions = listOf(
                        CustomAccessibilityAction("Previous spread") {
                            state.previous()
                            true
                        },
                        CustomAccessibilityAction("Next spread") {
                            state.next()
                            true
                        },
                    )
                }
            }
            .then(controls),
    ) {
        if (items.isNotEmpty() && size.minDimension > 0f) {
            book.draw(this, items, state, if (still) Offset.Zero else lean)
        }
    }
}

private fun Modifier.turnPages(state: FanBookScrollState, count: Int, focus: FocusRequester) =
    pointerInput(state, count) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val side = pageSize(size.width.toFloat(), size.height.toFloat())
            val x = down.position.x - size.width / 2f
            val y = down.position.y - size.height / 2f
            if (side <= 0f || abs(x) > 1.12f * side || abs(y) > 0.73f * side) return@awaitEachGesture
            focus.requestFocus()
            val start = state.travel
            val direction = if (start != 0f) start.sign.toInt() else if (x < 0f) -1 else 1
            var target = state.turn?.target ?: 0
            var dragging = false
            state.hold()
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break
                    val delta = change.position - down.position
                    if (!dragging && delta.getDistance() > viewConfiguration.touchSlop) {
                        if (abs(delta.y) > abs(delta.x)) break
                        dragging = true
                    }
                    val progress = (abs(start) - direction * delta.x / (1.55f * side)).coerceIn(0f, 1f)
                    if (dragging) {
                        state.drag(direction * progress)
                        change.consume()
                    }
                    if (!change.pressed) {
                        change.consume()
                        target = when {
                            dragging -> if (progress >= 0.5f) direction else 0
                            x * direction < 0f -> 0
                            else -> direction
                        }
                        break
                    }
                }
            } finally {
                state.release(target)
            }
        }
    }
