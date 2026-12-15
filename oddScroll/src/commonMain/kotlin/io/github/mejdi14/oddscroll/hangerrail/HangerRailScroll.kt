package io.github.mejdi14.oddscroll.hangerrail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mejdi14.oddscroll.internal.cardBitmap
import io.github.mejdi14.oddscroll.internal.clamped
import kotlin.math.abs

/** One ticket on the rail. Its [image] is kept as it is, so draw nothing more into it once it is here. */
data class HangerRailItem(
    /** Printed on both faces of the ticket, cropped to its shape. */
    val image: ImageBitmap,
    /** Shown beside a mouse that rests on the ticket; empty for nothing. */
    val title: String = "",
)

/** A finger that moves further than this, in pixels, is dragging rather than tapping. */
private const val TAP_SLOP = 8f

/** Hangers the rail coasts on for a notch of the wheel. */
private const val NOTCH = 0.55f

/** Radians of orbit for each radian's worth of pixels dragged. */
private const val ORBIT_GAIN = 1.35f

/**
 * A dry cleaner's conveyor: tickets in clear bags on wire hangers, carried
 * round an overhead loop of chrome rail, with room all round it to look.
 *
 * Pull a ticket and the rail runs with it, whichever wall of the loop it hangs
 * on; flick to send the rail coasting, or turn the wheel. The hangers have
 * weight: they trail behind the rail the faster it goes, and swing through and
 * hang still again after it stops. Drag anywhere there is no ticket to walk
 * round the rail instead, or to see it from higher up. Tap a ticket and it is
 * brought round to the front.
 *
 * The loop holds a dozen hangers; with fewer items they are hung again until
 * it is full, and with more its straights grow longer. Everything is drawn
 * through one real camera — each ticket through its own exact projection — in
 * common code, with no shader.
 *
 * @param items tickets, in order along the rail, which goes round.
 * @param modifier the scene fills whatever size this gives it.
 * @param background the room. The plastic and the chrome are shaded for a pale one.
 * @param shadowColor the shadow on the floor, at its darkest.
 * @param ticketRatio a ticket's width over its height.
 * @param zoom how near it is seen; 1 fits the front of the loop in the frame.
 * @param swing how far the hangers swing, as a share of what they would; 0
 *   hangs them rigid.
 * @param settle stop a coasting rail with a ticket dead at the front. False
 *   lets it stop where it stops.
 * @param orbitEnabled whether dragging clear of the tickets moves the eye;
 *   when false it pulls the rail.
 * @param userScrollEnabled false ignores pulls, flicks and the wheel, and a
 *   tap no longer brings a ticket round; [state] can still run the rail, and
 *   [onItemClick] is still called.
 * @param onItemClick called with the tapped ticket's index in [items] in place
 *   of bringing it round — the host can call
 *   [HangerRailScrollState.animateScrollTo] itself.
 * @param state where the rail and the eye are; see [rememberHangerRailScrollState].
 */
@Composable
fun HangerRailScroll(
    items: List<HangerRailItem>,
    modifier: Modifier = Modifier,
    background: Color = Color(0xFFFCFBF5),
    shadowColor: Color = Color(0xFFDFE0DB),
    ticketRatio: Float = 0.8f,
    zoom: Float = 1f,
    swing: Float = 1f,
    settle: Boolean = false,
    orbitEnabled: Boolean = true,
    userScrollEnabled: Boolean = true,
    onItemClick: ((index: Int) -> Unit)? = null,
    state: HangerRailScrollState = rememberHangerRailScrollState(),
) {
    require(ticketRatio > 0f) { "ticketRatio must be above 0, was $ticketRatio" }
    require(zoom > 0f) { "zoom must be above 0, was $zoom" }
    if (items.isEmpty()) {
        Box(modifier.background(background))
        return
    }

    val scene = remember { HangerRailScene() }
    // Keyed on the pictures rather than the list, so a host that builds its
    // list afresh each composition does not have them all cut again.
    val images = items.map { it.image }
    val tickets = remember(images, ticketRatio) {
        images.map { cardBitmap(it, ticketRatio, 0f) }.map { MipImage(it, it.width.toFloat()) }
    }
    val edges = remember(images) { images.map(::edgeColor) }
    val cover = remember(ticketRatio) { HangerCover(ticketRatio) }

    val scrollEnabled by rememberUpdatedState(userScrollEnabled)
    val orbits by rememberUpdatedState(orbitEnabled)
    val onClick by rememberUpdatedState(onItemClick)

    // What the mouse is resting on, and where it is.
    var hovered by remember { mutableIntStateOf(NO_HANGER) }
    var mouse by remember { mutableStateOf(Offset.Zero) }

    SideEffect {
        state.itemCount = items.size
        state.slotCount = scene.hangersFor(items.size)
        state.swing = swing
        state.settle = settle
    }

    LaunchedEffect(state) {
        var previous = 0L
        while (true) {
            withFrameNanos { now ->
                val deltaMs = if (previous == 0L) 16.67f else (now - previous) / 1_000_000f
                previous = now
                state.advance(deltaMs.clamped(1f, 50f))
            }
        }
    }

    Box(modifier.background(background).clipToBounds()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerHoverIcon(if (hovered == NO_HANGER) PointerIcon.Default else PointerIcon.Hand)
                .pointerInput(state, scene) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        hovered = NO_HANGER
                        val held = scene.hit(down.position.x, down.position.y)
                        val pulls = held != NO_HANGER || !orbits
                        // Clear of the tickets with no orbit to make, the rail
                        // goes as if it were pulled by the front of it.
                        val by = if (held != NO_HANGER) held else wrapHanger(state.currentSlot, state.slotCount)
                        val allowed = if (pulls) scrollEnabled else true
                        var last = down.position
                        var travel = 0f
                        var started = false
                        var seconds = down.uptimeMillis / 1000f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            seconds = change.uptimeMillis / 1000f
                            if (!change.pressed) break
                            val move = change.position - last
                            last = change.position
                            travel += abs(move.x) + abs(move.y)
                            if (travel <= TAP_SLOP || !allowed) continue
                            if (!started) {
                                started = true
                                if (pulls) state.onDragStart(seconds) else state.onOrbitStart(seconds)
                            }
                            if (pulls) {
                                state.onDrag(scene.dragged(by, state.position, move.x, move.y), seconds)
                            } else {
                                // The scene turns with the finger, so the eye
                                // goes round the other way.
                                val k = ORBIT_GAIN / scene.orbitPx
                                state.onOrbit(-move.x * k, move.y * k, seconds)
                            }
                            change.consume()
                        }
                        if (started) {
                            if (pulls) state.onDragEnd(seconds) else state.onOrbitEnd(seconds)
                        } else if (travel <= TAP_SLOP && held != NO_HANGER) {
                            val click = onClick
                            when {
                                click != null -> click(held % state.itemCount)
                                scrollEnabled -> state.bringRound(held)
                            }
                        }
                    }
                }
                .pointerInput(state, scene) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            when (event.type) {
                                PointerEventType.Scroll -> {
                                    if (!scrollEnabled) continue
                                    // A trackpad sends either axis; the rail takes the longer.
                                    val d = change.scrollDelta
                                    val scroll = if (abs(d.x) > abs(d.y)) d.x else d.y
                                    if (scroll == 0f) continue
                                    state.push(scroll / wheelNotch * NOTCH)
                                    hovered = NO_HANGER
                                    event.changes.forEach { it.consume() }
                                }
                                PointerEventType.Move, PointerEventType.Enter -> {
                                    if (change.type != PointerType.Mouse || change.pressed) continue
                                    mouse = change.position
                                    hovered = scene.hit(change.position.x, change.position.y)
                                }
                                PointerEventType.Exit -> hovered = NO_HANGER
                            }
                        }
                    }
                },
        ) {
            state.tick // read, so the rail repaints every frame
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            scene.fit(size.width, size.height, state, zoom, ticketRatio)
            scene.draw(this, state, tickets, edges, cover, background, shadowColor)
        }

        // A ticket on the move has left the mouse behind.
        val title = if (hovered == NO_HANGER || state.isScrollInProgress) "" else items[hovered % items.size].title
        if (title.isNotEmpty()) HoverTag(title) { mouse }
    }
}

/** The colour of a ticket's paper, for when it is seen from its edge. */
private fun edgeColor(image: ImageBitmap): Color {
    val x = (image.width / 2).coerceAtLeast(0)
    val y = (image.height / 60).coerceAtMost(image.height - 1)
    return image.toPixelMap(x, y, 1, 1)[0, 0]
}

/** What the mouse is on, said beside it. */
@Composable
private fun HoverTag(text: String, at: () -> Offset) {
    BasicText(
        text = text,
        style = TextStyle(color = Color(0xFFF4F4F0), fontSize = 11.sp, fontWeight = FontWeight.Medium),
        modifier = Modifier
            .graphicsLayer {
                translationX = at().x + 12.dp.toPx()
                translationY = at().y + 14.dp.toPx()
            }
            .background(Color(0xFF15161A), RoundedCornerShape(5.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
