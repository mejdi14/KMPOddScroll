package io.github.mejdi14.oddscroll.cardwallet

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.mejdi14.oddscroll.internal.lerp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CardWalletLayout { Deck, Stack, Helix, Scatter, List }

/**
 * Five arrangements of the same small collection of landscape cards. Changing [layout]
 * moves the existing cards in place. Drag vertically, flick, or turn the wheel to browse.
 * Tapping a card brings it forward by default. In Scatter, tapping a background card
 * always picks it up first, then a second tap invokes [onItemClick].
 *
 * [card] receives fixed bounds with the given [aspect] (width over height).
 * All items stay composed so their content and identity survive layout changes.
 */
@Composable
fun <T> CardWalletScroll(
    items: List<T>,
    modifier: Modifier = Modifier,
    layout: CardWalletLayout = CardWalletLayout.Deck,
    aspect: Float = 1.75f,
    userScrollEnabled: Boolean = true,
    onItemClick: ((index: Int) -> Unit)? = null,
    state: CardWalletScrollState = rememberCardWalletScrollState(),
    card: @Composable (T) -> Unit,
) {
    require(aspect.isFinite() && aspect > 0f)
    SideEffect { state.resize(items.size) }
    LaunchedEffect(state) {
        while (true) {
            snapshotFlow { state.needsFrame }.first { it }
            var last = withFrameNanos { it }
            while (state.needsFrame) {
                withFrameNanos { now ->
                    state.advance(((now - last) / 1_000_000f).coerceIn(1f, 50f))
                    last = now
                }
            }
        }
    }

    // The front card leads. Share a small set of delayed animations across the deck,
    // keeping their order fixed even if the user scrolls during a layout change.
    val pivot = remember(layout) { state.currentIndex }
    val waves = List(6) { delay ->
        CardWalletLayout.entries.map { mode ->
            animateFloatAsState(
                if (mode == layout) 1f else 0f,
                tween(durationMillis = 420, delayMillis = delay * 42),
                label = mode.name,
            )
        }
    }
    val focus = items.indices.map {
        animateFloatAsState(if (state.currentIndex == it) 1f else 0f, spring(0.75f, 210f), label = "Pick up")
    }
    BoxWithConstraints(modifier.clipToBounds()) {
        val width = minOf(maxWidth * 0.8f, maxHeight * (aspect * 0.36f), 500.dp)
        val cardWidth = with(LocalDensity.current) { width.roundToPx().coerceAtLeast(1) }
        val cardHeight = (cardWidth / aspect).roundToInt().coerceAtLeast(1)
        val stride = cardHeight * when (layout) {
            CardWalletLayout.Stack -> 0.41f
            CardWalletLayout.List -> 1.07f
            else -> 0.58f
        }
        val drag = rememberDraggableState { delta -> state.drag(-delta / stride) }
        Layout(
            modifier = Modifier.draggable(
                state = drag,
                orientation = Orientation.Vertical,
                enabled = userScrollEnabled,
                onDragStarted = { state.startDrag() },
                onDragStopped = { state.release(-it / stride) },
            ).pointerInput(state, userScrollEnabled) {
                if (!userScrollEnabled) return@pointerInput
                awaitPointerEventScope {
                    var remainder = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.first()
                        val delta = change.scrollDelta.y
                        if (delta == 0f) continue
                        remainder += delta.coerceIn(-1f, 1f)
                        val steps = remainder.roundToInt()
                        if (steps != 0) {
                            state.step(steps)
                            remainder -= steps
                        }
                        change.consume()
                    }
                }
            },
            content = {
                items.forEachIndexed { index, item ->
                    Box(Modifier.clickable {
                        when {
                            layout == CardWalletLayout.Scatter && index != state.currentIndex -> state.scrollTo(index)
                            onItemClick != null -> onItemClick(index)
                            else -> state.animateScrollTo(index)
                        }
                    }, propagateMinConstraints = true) { card(item) }
                }
            },
        ) { measurables, bounds ->
            val size = Constraints.fixed(cardWidth, cardHeight)
            val cards = measurables.map { it.measure(size) }
            val w = bounds.maxWidth
            val h = bounds.maxHeight
            val geometry = WalletGeometry(w.toFloat(), h.toFloat(), cardWidth.toFloat(), cardHeight.toFloat())
            layout(w, h) {
                // Placement owns depth ordering and transformed hit testing. No frame
                // invalidates measurement or rebuilds the faces of the cards.
                val position = state.position
                cards.forEachIndexed { index, placeable ->
                    val pose = Pose()
                    val weights = waves[abs(index - pivot).coerceAtMost(waves.lastIndex)]
                    for (mode in CardWalletLayout.entries) {
                        val weight = weights[mode.ordinal].value
                        if (weight != 0f) {
                            val pickup = if (mode == CardWalletLayout.Scatter) focus[index].value else 0f
                            geometry.add(pose, mode, weight, index, index - position, pickup, state.motion)
                        }
                    }
                    val progress = weights[layout.ordinal].value
                    val lift = 4f * progress * (1f - progress)
                    pose.pitch -= 15f * lift
                    pose.scale += 0.05f * lift
                    if (layout == CardWalletLayout.Scatter) pose.roll += 20f * lift
                    if (pose.opacity <= 0.001f || pose.y > h + cardHeight || pose.y < -cardHeight) return@forEachIndexed
                    placeable.placeWithLayer((w - cardWidth) / 2, 0, zIndex = pose.depth) {
                        translationX = pose.x
                        translationY = pose.y - cardHeight / 2f
                        scaleX = pose.scale
                        scaleY = pose.scale
                        rotationX = pose.pitch
                        rotationY = pose.yaw
                        rotationZ = pose.roll
                        cameraDistance = cardWidth * 2.8f
                        alpha = pose.opacity.coerceIn(0f, 1f)
                    }
                }
            }
        }
    }
}

private class Pose {
    var x = 0f
    var y = 0f
    var scale = 0f
    var pitch = 0f
    var yaw = 0f
    var roll = 0f
    var depth = 0f
    var opacity = 0f

    fun add(weight: Float, y: Float, depth: Float, x: Float = 0f, scale: Float = 1f,
            pitch: Float = 0f, yaw: Float = 0f, roll: Float = 0f, opacity: Float = 1f) {
        this.x += weight * x
        this.y += weight * y
        this.scale += weight * scale
        this.pitch += weight * pitch
        this.yaw += weight * yaw
        this.roll += weight * roll
        this.depth += weight * depth
        this.opacity += weight * opacity
    }
}

private class WalletGeometry(val width: Float, val height: Float, val cw: Float, val ch: Float) {
    private val centre = height * 0.42f
    private val top = height * 0.08f + ch / 2
    private val gutter = -min(width * 0.018f, cw * 0.025f)

    fun add(pose: Pose, mode: CardWalletLayout, weight: Float, index: Int, d: Float, focus: Float, motion: Float) {
        val distance = abs(d)
        when (mode) {
            CardWalletLayout.Deck -> {
                val behind = d.coerceIn(0f, 4f)
                val leaving = (-d).coerceIn(0f, 1f)
                pose.add(weight, centre - ch * (behind * 0.095f + leaving * 1.25f), -d,
                    x = gutter, scale = 1f - behind * 0.035f, pitch = -28f * leaving,
                    opacity = (1f - smoothstep(0.25f, 1f, leaving)) * (1f - smoothstep(2.5f, 4.5f, d)))
            }
            CardWalletLayout.Stack, CardWalletLayout.List -> {
                val stride = (if (mode == CardWalletLayout.Stack) 0.41f else 1.07f) + abs(motion) * 0.15f
                val behind = (-d).coerceIn(0f, 2f)
                pose.add(weight, top + ch * (d.coerceAtLeast(0f) * stride - behind * 0.065f), d,
                    x = gutter, scale = 1f - behind * 0.045f, pitch = -behind * 7f - motion * 13f,
                    opacity = 1f - smoothstep(1f, 2.5f, -d))
            }
            CardWalletLayout.Helix -> {
                val turn = d.coerceIn(-3.5f, 3.5f)
                pose.add(weight, centre + ch * turn * 0.48f, -distance,
                    x = sin(turn * 0.91f) * cw * 0.26f, scale = 1f - abs(turn) * 0.13f,
                    yaw = -turn * 39f, opacity = 1f - smoothstep(1.45f, 3.35f, distance))
            }
            CardWalletLayout.Scatter -> {
                val spot = spots.getOrNull(index) ?: Spot(
                    x = (index * 0.618034f % 1f - 0.5f) * 0.7f,
                    y = 0.12f + (index * 0.414214f % 1f) * 0.68f,
                    angle = 38f * sin(index.toFloat()),
                    depth = (index % 10).toFloat(),
                )
                val spread = 1f - focus
                pose.add(weight, lerp(height * spot.y, centre, focus), spot.depth + 20f * focus,
                    x = spot.x * min(width, cw * 1.65f) * spread,
                    scale = lerp(0.56f, 1f, focus), roll = spot.angle * spread,
                    opacity = lerp(0.78f, 1f, focus))
            }
        }
    }
}

// Stable positions let the user find a card again after putting another one down.
private data class Spot(val x: Float, val y: Float, val angle: Float, val depth: Float)
private val spots = listOf(
    Spot(-0.31f, 0.76f, 21f, 9f), Spot(0.06f, 0.15f, -5f, 5f),
    Spot(-0.34f, 0.16f, -17f, 4f), Spot(-0.1f, 0.72f, -12f, 3f),
    Spot(0.32f, 0.73f, -13f, 2f), Spot(-0.29f, 0.53f, -16f, 7f),
    Spot(0.31f, 0.13f, 10f, 3f), Spot(-0.06f, 0.12f, -4f, 8f),
    Spot(0.26f, 0.34f, 2f, 6f), Spot(-0.34f, 0.34f, 17f, 3f),
    Spot(0.12f, 0.79f, -7f, 8f), Spot(0.1f, 0.36f, 14f, 7f),
    Spot(-0.05f, 0.54f, -15f, 4f), Spot(-0.12f, 0.36f, 15f, 6f),
    Spot(0.06f, 0.51f, 4f, 8f), Spot(0.27f, 0.55f, 3f, 9f),
)
