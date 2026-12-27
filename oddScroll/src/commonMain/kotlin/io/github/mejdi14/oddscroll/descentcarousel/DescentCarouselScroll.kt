package io.github.mejdi14.oddscroll.descentcarousel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mejdi14.oddscroll.internal.cardBitmap
import io.github.mejdi14.oddscroll.internal.lerp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** One stop, ordered from the surface down. Each fact is a label and its value. */
data class DescentCarouselItem(
    val image: ImageBitmap,
    val title: String,
    val depthMeters: Int,
    val zone: String,
    val introduction: String,
    val observation: String,
    val facts: List<Pair<String, String>>,
)

/**
 * A vertical stack of round photographs with a depth gauge and jellyfish remote.
 * Drag upwards, turn the wheel, use the arrows or select a bead to descend.
 * Tap the central photograph or the bell to read, or use Enter and Escape.
 * [reducedMotion] also lets hosts without a system motion scale disable animation.
 * Give the stage a bounded viewport. An empty list draws just the surface.
 */
@Composable
fun DescentCarouselScroll(
    items: List<DescentCarouselItem>,
    modifier: Modifier = Modifier,
    state: DescentCarouselScrollState = rememberDescentCarouselScrollState(),
    reducedMotion: Boolean = false,
) {
    val count = items.size
    SideEffect { state.resize(count) }
    if (count == 0) {
        Box(modifier.drawBehind { drawRect(waterColor(0f)) })
        return
    }

    val images = remember(items) { items.map { cardBitmap(it.image, 1f, 0.5f) } }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state, reducedMotion) {
        val scale = coroutineContext[MotionDurationScale]
        snapshotFlow { reducedMotion || scale?.scaleFactor == 0f }.collectLatest { reduced ->
            state.setReducedMotion(reduced)
            if (reduced) return@collectLatest
            var previous = 0L
            while (true) {
                if (state.flood == 1f && state.isDetailOpen) {
                    snapshotFlow { state.isDetailOpen }.first { !it }
                    previous = 0L
                }
                withFrameNanos { now ->
                    if (previous != 0L) {
                        val dt = ((now - previous) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        state.advance(dt)
                        if (state.flood < 1f) time += dt
                    }
                    previous = now
                }
            }
        }
    }

    val focus = remember { FocusRequester() }
    val current = state.currentIndex.coerceIn(items.indices)
    val item = items[current]
    val detail = state.showingDetail
    val depth = remember(state, count) {
        { (state.position / (count - 1).coerceAtLeast(1)).coerceIn(0f, 1f) }
    }
    val ink by remember(depth) {
        derivedStateOf { if (waterColor(depth()).luminance() > 0.18f) Color(0xFF071719) else Color.White }
    }
    LaunchedEffect(focus, detail) { focus.requestFocus() }

    Box(
        modifier.clipToBounds().drawBehind {
            if (state.flood < 1f) drawWater(depth(), time)
            // Carry the reading view's colour through the system bar insets.
            if (detail) drawRect(floodColor(depth()), alpha = smoothstep(0f, 1f, state.flood))
        }.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.Escape -> if (detail) state.closeDetail() else return@onPreviewKeyEvent false
                Key.Enter, Key.NumPadEnter -> if (!state.isDetailOpen) state.openDetail() else return@onPreviewKeyEvent false
                Key.DirectionDown, Key.DirectionRight -> if (!detail) state.step(1) else return@onPreviewKeyEvent false
                Key.DirectionUp, Key.DirectionLeft -> if (!detail) state.step(-1) else return@onPreviewKeyEvent false
                else -> return@onPreviewKeyEvent false
            }
            true
        }.focusRequester(focus).focusable(),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
            val fit = remember(maxWidth, maxHeight) { DescentFit(maxWidth, maxHeight) }
            val stage = if (detail) Modifier.clearAndSetSemantics {} else Modifier
                .wheelAndDrag(state, fit, focus)
                .pointerInput(state, fit) {
                    detectTapGestures { point ->
                        val delta = state.currentIndex - state.position
                        val dx = point.x - fit.cardX(delta).toPx()
                        val dy = point.y - fit.cardY(delta).toPx()
                        val r = fit.cardSize(delta).toPx() / 2f
                        if (dx * dx + dy * dy <= r * r) state.openDetail()
                    }
                }
            Box(stage.fillMaxSize().graphicsLayer { alpha = 1f - smoothstep(0f, 0.48f, state.flood) }) {
                Canvas(Modifier.fillMaxSize()) {
                    val position = state.position.coerceIn(0f, items.lastIndex.toFloat())
                    for (i in maxOf(0, current - 2)..minOf(current + 2, items.lastIndex)) {
                        if (i == current && detail) continue
                        val delta = i - position
                        val distance = abs(delta)
                        val diameter = fit.cardSize(delta).toPx()
                        val y = fit.cardY(delta).toPx()
                        if (y + diameter / 2f < 0f || y - diameter / 2f > size.height) continue
                        val x = fit.cardX(delta).toPx()
                        val opacity = 1f - 0.76f * smoothstep(0f, 1f, distance) - 0.24f * smoothstep(1f, 2f, distance)
                        drawPortrait(images[i], x, y, diameter, opacity)
                    }
                }
                BasicText(
                    item.title,
                    modifier = Modifier
                        .absoluteOffset(fit.x - fit.captionWidth / 2, fit.y + fit.diameter * 0.59f)
                        .size(fit.captionWidth, fit.step * 0.27f)
                        .graphicsLayer { alpha = 1f - smoothstep(0.08f, 0.5f, abs(current - state.position)) }
                        .clearAndSetSemantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = "${current + 1} of $count, ${item.title}, ${item.depthMeters} metres, ${item.zone}"
                            role = Role.Button
                            onClick("Explore") { state.openDetail(); true }
                        },
                    style = TextStyle(color = ink, fontSize = (fit.diameter.value * 0.115f).coerceIn(16f, 32f).sp, textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                DepthControls(items, state, fit, ink) { time }
            }
            if (detail) {
                // This layer also keeps taps from reaching the submerged controls.
                Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }) {
                    drawFlood(state.flood, depth())
                    val growth = smoothstep(0.08f, 0.94f, state.flood)
                    val delta = current - state.position
                    drawPortrait(
                        images[current],
                        lerp(fit.cardX(delta).toPx(), fit.detailX.toPx(), growth),
                        lerp(fit.cardY(delta).toPx(), fit.detailY.toPx(), growth),
                        lerp(fit.cardSize(delta).toPx(), fit.detailSize.toPx(), growth),
                        1f,
                    )
                }
                DescentNotes(item, state, fit)
            }
        }
    }
}

internal class DescentFit(val width: Dp, val height: Dp) {
    val compact = width < 600.dp
    val short = height < 480.dp
    val portrait = width < height * 0.85f
    val x = width * if (portrait) 0.5f else 0.46f
    val y = height * if (portrait) 0.395f else 0.42f
    val diameter = minOf(width * 0.55f, height * if (portrait) 0.29f else 0.34f, 420.dp)
    val step = minOf(height * if (portrait) 0.38f else 0.43f, 530.dp)
    private val drift = width * if (portrait) -0.29f else 0.06f
    val captionWidth = minOf(diameter * 1.6f, width * 0.76f)
    val sideBySide = (width >= 680.dp || short) && width >= height
    val detailSize = if (sideBySide) minOf(width * 0.42f, height * 0.77f, 620.dp)
        else minOf(width * 0.75f, height * 0.39f, 450.dp)
    val detailX = width * if (sideBySide) 0.25f else 0.5f
    val detailY = if (sideBySide) height / 2 else detailSize / 2 + 52.dp

    fun cardX(delta: Float) = x + drift * sin(delta * 1.57f)
    fun cardY(delta: Float) = y + step * delta
    fun cardSize(delta: Float) = diameter * (1f - 0.21f * abs(delta))
}

private fun Modifier.wheelAndDrag(
    state: DescentCarouselScrollState,
    fit: DescentFit,
    focus: FocusRequester,
) = pointerInput(state, focus) {
    var accumulated = 0f
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Press) focus.requestFocus()
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.firstOrNull() ?: continue
            val dy = change.scrollDelta.y
            if (dy == 0f) continue
            if (dy * accumulated < 0f) accumulated = 0f
            accumulated += dy.coerceIn(-1f, 1f)
            if (abs(accumulated) >= 1f) {
                state.step(accumulated.roundToInt().coerceIn(-1, 1))
                accumulated %= 1f
            }
            change.consume()
        }
    }
}.pointerInput(state, fit) {
    try {
        detectVerticalDragGestures(
            onDragStart = { state.beginDrag() },
            onDragEnd = state::endDrag,
            onDragCancel = state::endDrag,
        ) { change, amount ->
            change.consume()
            state.dragBy(-amount / fit.step.toPx().coerceAtLeast(1f))
        }
    } finally {
        state.endDrag()
    }
}
