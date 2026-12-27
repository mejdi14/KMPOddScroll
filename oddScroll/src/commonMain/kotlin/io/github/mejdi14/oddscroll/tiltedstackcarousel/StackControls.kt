package io.github.mejdi14.oddscroll.tiltedstackcarousel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Composable
internal fun StackFooter(
    items: List<TiltedStackCarouselItem>,
    state: TiltedStackCarouselScrollState,
    compact: Boolean,
    paper: Color,
    ink: Color,
    modifier: Modifier,
) {
    val inset = if (compact) 16.dp else 34.dp
    Row(
        modifier.fillMaxWidth().padding(horizontal = inset, vertical = if (compact) 10.dp else 24.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp).clearAndSetSemantics {
            contentDescription = "${state.currentIndex + 1} of ${items.size}"
        }) {
            Row(verticalAlignment = Alignment.Bottom) {
                RollingLine(items, state, TextStyle(
                    color = ink, fontSize = if (compact) 27.sp else 34.sp,
                    fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum",
                ), numeral = true) { index -> (index + 1).toString().padStart(2, '0') }
                BasicText(
                    "/ ${items.size.toString().padStart(2, '0')}",
                    Modifier.padding(start = 7.dp, bottom = 5.dp),
                    style = TextStyle(color = ink.copy(alpha = 0.7f), fontSize = 12.sp),
                )
            }
            RollingLine(items, state, TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)) {
                items[it].title
            }
            RollingLine(items, state, TextStyle(
                color = ink.copy(alpha = 0.72f), fontSize = 10.sp, letterSpacing = 1.sp,
            )) { items[it].family.uppercase() }
        }
        if (items.size > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (direction in -1..1 step 2) {
                    val label = if (direction < 0) "Previous picture" else "Next picture"
                    Canvas(Modifier.control(label) { state.step(direction) }) {
                        drawCircle(paper, 18.dp.toPx())
                        drawCircle(ink.copy(alpha = 0.2f), 18.dp.toPx(), style = Stroke(1.dp.toPx()))
                        val tip = center + Offset(0f, direction * 4.5.dp.toPx())
                        val stroke = 1.4.dp.toPx()
                        drawLine(ink, center * 2f - tip, tip, stroke, StrokeCap.Round)
                        for (x in -1..1 step 2) {
                            drawLine(ink, tip, tip + Offset(x * 3.5.dp.toPx(), -direction * 3.5.dp.toPx()), stroke, StrokeCap.Round)
                        }
                    }
                }
                if (!state.reduced) {
                    val playing = state.autoplay
                    val label = if (playing) "Pause slideshow" else "Play slideshow"
                    Canvas(Modifier.control(label, play = true) { state.autoplay = !playing }) {
                        val ring = 26.dp.toPx()
                        drawCircle(paper, ring)
                        drawCircle(ink, 23.dp.toPx())
                        drawCircle(ink.copy(alpha = 0.18f), ring, style = Stroke(1.dp.toPx()))
                        drawArc(
                            ink, -90f, 360f * state.progress, false,
                            topLeft = center - Offset(ring, ring), size = Size(ring * 2f, ring * 2f),
                            style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round),
                        )
                        if (playing) {
                            for (x in -1..1 step 2) {
                                val mark = center + Offset(x * 2.5.dp.toPx(), 0f)
                                val half = Offset(0f, 3.6.dp.toPx())
                                drawLine(paper, mark - half, mark + half, 2.2.dp.toPx(), StrokeCap.Round)
                            }
                        } else {
                            val unit = 1.dp.toPx()
                            drawPath(Path().apply {
                                moveTo(center.x - 3 * unit, center.y - 5 * unit)
                                lineTo(center.x + 5 * unit, center.y)
                                lineTo(center.x - 3 * unit, center.y + 5 * unit)
                                close()
                            }, paper)
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.control(label: String, play: Boolean = false, action: () -> Unit) =
    size(if (play) 56.dp else 48.dp).clip(CircleShape)
        .semantics { contentDescription = label }
        .clickable(role = Role.Button, onClick = action)

/** Adjacent lines follow the same spring as the pictures, including across index zero. */
@Composable
private fun RollingLine(
    items: List<TiltedStackCarouselItem>,
    state: TiltedStackCarouselScrollState,
    style: TextStyle,
    numeral: Boolean = false,
    label: (Int) -> String,
) {
    Box(Modifier.clipToBounds()) {
        for (offset in -1..1) {
            BasicText(
                text = label((state.anchor + offset).mod(items.size)),
                modifier = Modifier.graphicsLayer {
                    val distance = offset - state.travel
                    if (numeral) {
                        translationY = distance * size.height
                    } else {
                        translationX = distance * 28.dp.toPx()
                        alpha = (1f - abs(distance) * 1.7f).coerceIn(0f, 1f)
                    }
                },
                style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun CursorLabel(
    state: TiltedStackCarouselScrollState,
    surface: StackSurface,
    modifier: Modifier,
) {
    val slot = state.hovered ?: return
    if (state.pressed || state.isScrollInProgress) return
    val label = when {
        state.isExpanded -> "Close"
        slot == state.nearest -> "Enlarge"
        else -> "Center"
    }
    BasicText(
        label,
        modifier.graphicsLayer {
            val mouse = surface.mouse ?: Offset.Zero
            val bounds = surface.stage?.size
            val gap = 16.dp.toPx()
            translationX = (mouse.x + gap).coerceAtMost((bounds?.width ?: 0) - size.width)
            translationY = (mouse.y + gap).coerceAtMost((bounds?.height ?: 0) - size.height)
        }.background(Color(0xE6191919), CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp).clearAndSetSemantics {},
        style = TextStyle(color = Color.White, fontSize = 12.sp),
    )
}
