package io.github.mejdi14.oddscroll.yeardial

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import io.github.mejdi14.oddscroll.internal.lerp
import io.github.mejdi14.oddscroll.internal.wrapDelta
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

private const val PIVOT = 854.4f
private const val SPACING = 20f
private const val BADGE_X = 303f
private const val LABEL_X = 169f
private const val RADIANS = (PI / 180).toFloat()

private fun unit(width: Float, height: Float) = minOf(width / 720f, height / 1280f)

// Apparent brightness at five-degree intervals. The inner artwork stays brighter than the rim.
private val rim = floatArrayOf(
    1f, 1f, 1f, .95f, .83f, .71f, .60f, .48f, .39f, .30f, .23f, .20f, .15f, .10f, .06f, .03f, 0f,
)
private val artwork = floatArrayOf(
    1f, .97f, .93f, .87f, .80f, .74f, .68f, .60f, .53f, .46f, .40f, .34f, .29f, .24f, .19f, .10f, 0f,
)

private fun FloatArray.opacity(degrees: Float): Float {
    val sample = abs(degrees) / 5f
    val i = sample.toInt()
    return if (i >= lastIndex) 0f else lerp(this[i], this[i + 1], sample - i)
}

/**
 * Twelve [labels] in calendar order around a pivot to the right of a fitted 720 × 1280 dial.
 * Give the dial bounded space. It draws its type and ticks in [color] over the caller's background.
 *
 * Each [badge] receives a zero-based month and a fixed 240 × 120 slot scaled with the dial.
 * All twelve remain composed. [radialOffset] shifts a label and its badge together toward the
 * pivot in design units. It is read during drawing and placement, so it can follow an animation.
 *
 * Drag down to advance or turn the wheel one notch per month. Set [userScrollEnabled] to false
 * to control the dial exclusively through [state].
 */
@Composable
fun YearDialScroll(
    labels: List<String>,
    modifier: Modifier = Modifier,
    state: YearDialScrollState = rememberYearDialScrollState(),
    color: Color = Color.White,
    userScrollEnabled: Boolean = true,
    radialOffset: (index: Int) -> Float = { 0f },
    badge: @Composable (index: Int) -> Unit,
) {
    require(labels.size == MONTHS) { "YearDialScroll needs twelve month labels" }
    LaunchedEffect(state) { state.runSnaps() }

    val measurer = rememberTextMeasurer()
    val type = remember(labels, measurer) {
        val style = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 36.sp)
        labels.map { measurer.measure(it, style, softWrap = false, density = Density(1f)) }
    }

    Layout(
        content = {
            repeat(MONTHS) { index ->
                Box(propagateMinConstraints = true) { badge(index) }
            }
        },
        modifier = modifier.clipToBounds()
            .semantics {
                stateDescription = labels[state.currentIndex]
                if (userScrollEnabled) scrollBy { _, y ->
                    state.step(y.sign.toInt())
                    y != 0f
                }
            }
            .then(if (userScrollEnabled) Modifier.dialInput(state) else Modifier)
            .drawBehind {
                val u = unit(size.width, size.height)
                if (u <= 0f) return@drawBehind
                val position = state.position
                translate(center.x - 360f * u, center.y) {
                    scale(u, u, Offset.Zero) {
                        val pivot = Offset(PIVOT, 0f)
                        for (index in labels.indices) {
                            val angle = wrapDelta(position, index.toFloat(), MONTHS) * SPACING
                            for (tick in 1..3) {
                                val degrees = angle + tick * 5f
                                val alpha = rim.opacity(degrees)
                                if (alpha == 0f) continue
                                rotate(degrees, pivot) {
                                    drawLine(
                                        color, Offset(PIVOT - 686.5f, 0f), Offset(PIVOT - 637.5f, 0f),
                                        strokeWidth = 1.3f, alpha = alpha,
                                    )
                                }
                            }
                            val alpha = rim.opacity(angle)
                            if (alpha == 0f) continue
                            val text = type[index]
                            rotate(angle, pivot) {
                                translate(LABEL_X + radialOffset(index), 6.5f) {
                                    scale(minOf(0.5f, 120f / text.size.width.coerceAtLeast(1)), 0.5f, Offset.Zero) {
                                        drawText(text, color, Offset(0f, -text.firstBaseline), alpha = alpha)
                                    }
                                }
                            }
                        }
                    }
                }
            },
    ) { children, bounds ->
        require(bounds.hasBoundedWidth && bounds.hasBoundedHeight) { "YearDialScroll needs bounded space" }
        val w = bounds.maxWidth
        val h = bounds.maxHeight
        val u = unit(w.toFloat(), h.toFloat())
        val pivotX = w / 2f + (PIVOT - 360f) * u
        val slot = Constraints.fixed((240f * u).roundToInt(), (120f * u).roundToInt())
        val badges = children.map { it.measure(slot) }
        layout(w, h) {
            val position = state.position
            badges.forEachIndexed { index, child ->
                val angle = wrapDelta(position, index.toFloat(), MONTHS) * SPACING
                val opacity = artwork.opacity(angle)
                if (opacity == 0f) return@forEachIndexed
                val radius = (PIVOT - BADGE_X - radialOffset(index)) * u
                child.placeWithLayer(0, 0) {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    rotationZ = angle
                    translationX = pivotX - radius * cos(angle * RADIANS)
                    translationY = (h - child.height) / 2f - radius * sin(angle * RADIANS)
                    alpha = opacity
                }
            }
        }
    }
}

private fun Modifier.dialInput(state: YearDialScrollState) = pointerInput(state) {
    try {
        detectVerticalDragGestures(
            onDragStart = { state.startDrag() },
            onDragEnd = state::release,
            onDragCancel = state::release,
        ) { change, delta ->
            // Arc length at the center of the leading disc.
            val stride = unit(size.width.toFloat(), size.height.toFloat()) * (PIVOT - 359.5f) * SPACING * RADIANS
            if (stride > 0f) state.dragBy(delta / stride)
            change.consume()
        }
    } finally {
        state.release()
    }
}.pointerInput(state) {
    awaitPointerEventScope {
        var remainder = 0f
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.first()
            val delta = change.scrollDelta.y
            if (change.isConsumed || delta == 0f) continue
            remainder += delta.coerceIn(-1f, 1f)
            val steps = remainder.roundToInt()
            state.step(steps)
            remainder -= steps
            change.consume()
        }
    }
}
