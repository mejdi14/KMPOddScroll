package io.github.mejdi14.oddscroll.darkroom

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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mejdi14.oddscroll.internal.cardBitmap
import io.github.mejdi14.oddscroll.internal.clamped
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.max

/** One print on the line. Its [image] is kept as it is, so draw nothing more into it once it is here. */
data class DarkroomItem(
    /** Printed on the sheet inside a white border, cropped to its shape. */
    val image: ImageBitmap,
    /** Shown beside a mouse that rests on the print; empty for nothing. */
    val title: String = "",
)

/** A finger that moves further than this, in pixels, is dragging rather than tapping. */
private const val TAP_SLOP = 8f

/** Prints the wheel coasts on for a notch of the mouse's. */
private const val NOTCH = 0.6f

/** Radians of orbit for each radian's worth of pixels dragged. */
private const val ORBIT_GAIN = 1.35f

/** How far down the cord has to be pulled for the light to switch, as a share of its travel. */
private const val CORD_CLICK = 0.5f

/**
 * A darkroom's drying wheel: photographs pegged round a hoop, turning over a
 * round bath under a red safelight, and developing as they come to the front.
 *
 * Every sheet starts out blank. Stop, and the ones facing you come up, the
 * darkest tones first; spin the wheel and they go by still white. Drag a print
 * and the wheel turns with it, flick it or turn the mouse's wheel to send it
 * coasting. The faster it goes the further the sheets fly out from it, and
 * they drop back and drip when it stops. Drag clear of the prints to walk
 * round the wheel or look down on it, and tap a print to bring it to the front.
 *
 * The cord switches on the white light. That shows the finished prints in
 * their colours and turns the rest black; switched off again, the wheel is
 * hung with fresh sheets.
 *
 * The wheel holds a dozen sheets; with fewer items they are hung again until
 * it is full, and with more it is a wider wheel. Everything is drawn through
 * one real camera — each print through its own exact projection — in common
 * code, with no shader.
 *
 * @param items prints, in order round the wheel.
 * @param modifier the scene fills whatever size this gives it.
 * @param printRatio a sheet's width over its height.
 * @param developSeconds how long a sheet at the front takes to come up; 0
 *   hangs them all finished.
 * @param zoom how near it is seen; 1 fits the front of the wheel in the frame.
 * @param swing how far the sheets fly out and sway, as a share of what they
 *   would; 0 hangs them rigid.
 * @param settle stop a coasting wheel with a print dead at the front. False
 *   lets it stop where it stops.
 * @param lightCord whether there is a cord to pull. Without it
 *   [DarkroomScrollState.toggleLight] still switches the light.
 * @param orbitEnabled whether dragging clear of the prints moves the eye; when
 *   false it pulls the wheel.
 * @param userScrollEnabled false ignores pulls, flicks and the mouse's wheel,
 *   and a tap no longer brings a print round; [state] can still turn the
 *   wheel, and [onItemClick] is still called.
 * @param onItemClick called with the tapped print's index in [items] in place
 *   of bringing it round — the host can call
 *   [DarkroomScrollState.animateScrollTo] itself.
 * @param state where the wheel and the eye are, and which light is on; see
 *   [rememberDarkroomScrollState].
 */
@Composable
fun DarkroomScroll(
    items: List<DarkroomItem>,
    modifier: Modifier = Modifier,
    printRatio: Float = 0.8f,
    developSeconds: Float = 2.6f,
    zoom: Float = 1f,
    swing: Float = 1f,
    settle: Boolean = true,
    lightCord: Boolean = true,
    orbitEnabled: Boolean = true,
    userScrollEnabled: Boolean = true,
    onItemClick: ((index: Int) -> Unit)? = null,
    state: DarkroomScrollState = rememberDarkroomScrollState(),
) = DarkroomWheel(
    items, modifier, printRatio, developSeconds, zoom, swing, settle, lightCord,
    orbitEnabled, userScrollEnabled, onItemClick, state, null, emptyList(),
)

/**
 * Suspends the wheel in front of a photograph of a studio. [backdrop] should be
 * lit red with the lamp at the top centre. The camera stays put, so dragging
 * anywhere turns the wheel. The cord switches to a neutral inspection light.
 * [initialDevelopment] sets each print's initial exposure (0 to 1) the first
 * time the wheel is hung. The second pull always gives a fresh roll.
 */
@Composable
fun DarkroomScroll(
    items: List<DarkroomItem>,
    backdrop: ImageBitmap,
    modifier: Modifier = Modifier,
    initialDevelopment: List<Float> = emptyList(),
    state: DarkroomScrollState = rememberDarkroomScrollState(),
) = DarkroomWheel(
    items, modifier, printRatio = 0.8f, developSeconds = 2.6f, zoom = 1f, swing = 0.5f,
    settle = true, lightCord = true, orbitEnabled = false, userScrollEnabled = true,
    onItemClick = null, state = state, backdrop = backdrop, initialDevelopment = initialDevelopment,
)

/**
 * An endless photographic archive with a suspended rail, wooden pegs and a pull switch.
 * The front print develops under the safelight. Daylight spoils unfinished prints.
 * Pull the cord again for fresh paper. Drag anywhere, flick, scroll, or tap a print to turn.
 * [initialDevelopment] sets each sheet's exposure on first hanging, from 0 to 1.
 */
@Composable
fun DarkroomArchive(
    items: List<DarkroomItem>,
    modifier: Modifier = Modifier,
    state: DarkroomScrollState = rememberDarkroomScrollState(),
    initialDevelopment: List<Float> = emptyList(),
) = DarkroomWheel(
    items, modifier, printRatio = 0.75f, developSeconds = 2.6f, zoom = 0.9f, swing = 0.42f,
    settle = true, lightCord = true, orbitEnabled = false, userScrollEnabled = true,
    onItemClick = null, state = state, backdrop = null, initialDevelopment = initialDevelopment, archive = true,
)

@Composable
private fun DarkroomWheel(
    items: List<DarkroomItem>,
    modifier: Modifier,
    printRatio: Float,
    developSeconds: Float,
    zoom: Float,
    swing: Float,
    settle: Boolean,
    lightCord: Boolean,
    orbitEnabled: Boolean,
    userScrollEnabled: Boolean,
    onItemClick: ((Int) -> Unit)?,
    state: DarkroomScrollState,
    backdrop: ImageBitmap?,
    initialDevelopment: List<Float>,
    archive: Boolean = false,
) {
    require(printRatio > 0f) { "printRatio must be above 0, was $printRatio" }
    require(zoom > 0f) { "zoom must be above 0, was $zoom" }
    if (items.isEmpty()) {
        Box(modifier.background(if (archive && state.isLightOn) Color(0xFFFFF9F1) else DARK))
        return
    }

    val scene = remember(backdrop, archive) {
        DarkroomScene(backdrop?.let { Studio(it) }, if (archive) ArchiveRail(zoom) else null)
    }
    // Keyed on the pictures rather than the list, so a host that builds its
    // list afresh each composition does not have them all cut again.
    val images = items.map { it.image }
    val pictures = remember(images, printRatio, archive) {
        images.map { image ->
            val bitmap = cardBitmap(image, printRatio, 0f)
            if (archive) archivePrint(bitmap) else MipImage(bitmap, bitmap.width / (1f - 2f * BORDER))
        }
    }
    val art = remember(printRatio, archive) { if (archive) null else SheetArt(printRatio) }

    val scrollEnabled by rememberUpdatedState(userScrollEnabled)
    val orbits by rememberUpdatedState(orbitEnabled)
    val corded by rememberUpdatedState(lightCord)
    val onClick by rememberUpdatedState(onItemClick)

    // What the mouse is resting on, and where it is.
    var hovered by remember { mutableIntStateOf(NO_PRINT) }
    var overCord by remember { mutableStateOf(false) }
    var mouse by remember { mutableStateOf(Offset.Zero) }

    SideEffect {
        state.itemCount = items.size
        state.hang(scene.sheetsFor(items.size), initialDevelopment, backdrop != null || archive)
        state.swing = swing
        state.settle = settle
        state.developSeconds = developSeconds
    }

    LaunchedEffect(state) {
        var previous = 0L
        while (true) {
            if (state.atRest) {
                snapshotFlow { state.atRest }.first { !it }
                previous = 0L
            }
            withFrameNanos { now ->
                val deltaMs = if (previous == 0L) 16.67f else (now - previous) / 1_000_000f
                previous = now
                state.advance(deltaMs.clamped(1f, 50f))
            }
        }
    }

    Box(modifier.background(DARK).clipToBounds()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerHoverIcon(if (hovered == NO_PRINT && !overCord) PointerIcon.Default else PointerIcon.Hand)
                .pointerInput(state, scene) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        hovered = NO_PRINT
                        if (corded && scene.onCord(down.position.x, down.position.y, CORD_SLACK.toPx())) {
                            pullCord(down, state)
                            return@awaitEachGesture
                        }
                        val held = scene.hit(down.position.x, down.position.y)
                        val pulls = held != NO_PRINT || !orbits
                        // Clear of the prints with no orbit to make, the wheel
                        // goes as if it were pulled by the front of it.
                        val by = if (held != NO_PRINT) held else wrapPrint(state.currentSlot, state.slotCount)
                        val allowed = if (pulls) scrollEnabled else true
                        var last = down.position
                        var travel = 0f
                        var started = false
                        // Relative timestamps keep sub-frame precision even on long-running devices.
                        var seconds = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            seconds = (change.uptimeMillis - down.uptimeMillis) / 1000f
                            if (!change.pressed) break
                            val move = change.position - last
                            last = change.position
                            travel += abs(move.x) + abs(move.y)
                            if (travel <= TAP_SLOP || !allowed) continue
                            if (!started) {
                                started = true
                                if (pulls) state.onDragStart(0f) else state.onOrbitStart(0f)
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
                        } else if (travel <= TAP_SLOP && held != NO_PRINT) {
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
                                    // A trackpad sends either axis; the wheel takes the longer.
                                    val d = change.scrollDelta
                                    val scroll = if (abs(d.x) > abs(d.y)) d.x else d.y
                                    if (scroll == 0f) continue
                                    val gain = if (archive) 1f else NOTCH
                                    state.push(scroll / wheelNotch * gain)
                                    hovered = NO_PRINT
                                    event.changes.forEach { it.consume() }
                                }
                                PointerEventType.Move, PointerEventType.Enter -> {
                                    if (change.type != PointerType.Mouse || change.pressed) continue
                                    val at = change.position
                                    mouse = at
                                    overCord = corded && scene.onCord(at.x, at.y, CORD_SLACK.toPx())
                                    hovered = if (overCord) NO_PRINT else scene.hit(at.x, at.y)
                                }
                                PointerEventType.Exit -> {
                                    hovered = NO_PRINT
                                    overCord = false
                                }
                            }
                        }
                    }
                },
        ) {
            state.tick // read, so the wheel repaints every frame
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            scene.fit(size.width, size.height, state, zoom, printRatio)
            scene.draw(this, state, pictures, art, lightCord)
        }

        // A print on the move has left the mouse behind.
        val title = if (hovered == NO_PRINT || state.isScrollInProgress) "" else items[hovered % items.size].title
        if (title.isNotEmpty()) HoverTag(title) { mouse }
    }
}

/** Follows a finger that has hold of the cord. Letting go of it, pulled or only tapped, switches the light. */
private suspend fun AwaitPointerEventScope.pullCord(down: PointerInputChange, state: DarkroomScrollState) {
    val travel = CORD_TRAVEL.dp.toPx()
    var moved = 0f
    state.onCordHold()
    var pulled = 0f
    var switches = false
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) {
            switches = pulled > CORD_CLICK || moved <= TAP_SLOP
            break
        }
        val by = change.position - down.position
        moved = max(moved, abs(by.x) + abs(by.y))
        pulled = by.y / travel
        state.onCord(pulled, by.x / (travel * 5f))
        change.consume()
    }
    state.onCordRelease()
    if (switches) state.toggleLight()
}

/** How near the cord a finger has to be to have hold of it. */
private val CORD_SLACK = 24.dp

/** What is there before there are any prints: a room with the door shut. */
private val DARK = Color(0xFF170303)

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
            .background(Color(0xE6140303), RoundedCornerShape(5.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
