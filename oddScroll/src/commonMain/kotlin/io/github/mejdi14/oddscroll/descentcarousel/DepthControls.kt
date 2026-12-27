package io.github.mejdi14.oddscroll.descentcarousel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun BoxScope.DepthControls(
    items: List<DescentCarouselItem>,
    state: DescentCarouselScrollState,
    fit: DescentFit,
    ink: Color,
    time: () -> Float,
) {
    val index = state.currentIndex.coerceIn(items.indices)
    val item = items[index]
    val small = fit.compact || fit.short
    val inset = (fit.width * 0.04f).coerceIn(14.dp, 44.dp)
    val top = if (fit.width < 840.dp) 56.dp else (fit.height * 0.037f).coerceIn(14.dp, 36.dp)
    val label = TextStyle(color = ink, fontWeight = FontWeight.Bold, fontSize = if (small) 12.sp else 18.sp)
    Column(Modifier.absoluteOffset(inset, top).width(fit.width * 0.39f)) {
        BasicText("DESCENT", style = label.copy(letterSpacing = if (small) 2.sp else 4.sp))
        BasicText(
            "${item.depthMeters} m",
            style = TextStyle(color = ink, fontSize = if (small) 28.sp else 54.sp, fontWeight = FontWeight.Light),
            maxLines = 1,
        )
        BasicText(item.zone, style = TextStyle(color = ink, fontSize = if (small) 14.sp else 21.sp), maxLines = 1)
    }
    BasicText(
        "${(index + 1).toString().padStart(2, '0')} / ${items.size.toString().padStart(2, '0')}",
        modifier = Modifier.align(Alignment.TopEnd).padding(top = inset, end = inset),
        style = label.copy(letterSpacing = 1.sp),
    )
    if (items.size > 1) {
        val start = maxOf(top + if (small) 80.dp else 142.dp, fit.height * 0.3f)
        val height = minOf(fit.height * 0.43f, fit.height - start - 20.dp, 380.dp).coerceAtLeast(48.dp)
        DepthGauge(
            state, items.lastIndex, ink,
            Modifier.absoluteOffset(inset - 10.dp, start).size(48.dp, height),
        )
    }

    // Keep each tentacle tappable. Longer lists use a sliding window round the current level.
    val maxWidth = if (fit.short) fit.width * 0.37f else (fit.width - 24.dp).coerceAtLeast(0.dp)
    val count = minOf(items.size, (maxWidth / 42.dp).toInt().coerceIn(1, 7))
    val first = (index - count / 2).coerceIn(0, items.size - count)
    val width = minOf(maxWidth, maxOf(136.dp, 44.dp * count))
    val height = minOf(if (fit.compact) 168.dp else 228.dp, fit.height * 0.3f).coerceAtLeast(108.dp)
    val bell = height * 0.4f
    Box(
        Modifier.align(Alignment.BottomEnd)
            .padding(end = if (small) 10.dp else inset * 0.7f, bottom = if (small) 6.dp else 14.dp)
            .size(width, height),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = bell.toPx()
            val deep = ink == Color.White
            val line = if (deep) Color(0xFFA8E1EF) else Color(0xFF80A7B4)
            val path = Path()
            val phase = time() * 1.3f
            repeat(count) { i ->
                val level = i + first
                val weight = 1f - smoothstep(0f, 1f, abs(level - state.position))
                val x = w * (i + 0.5f) / count
                val sway = sin(phase + i) * 4.dp.toPx()
                val y = size.height - 20.dp.toPx() - (size.height - h) * 0.26f * weight
                path.reset()
                path.moveTo(x, h * 0.92f)
                path.cubicTo(x + sway, h, x - sway, y - 10.dp.toPx(), x, y)
                drawPath(path, line, style = Stroke((2f + weight) * density))
                val center = Offset(x, y)
                val r = (12f + 6f * weight) * density
                if (weight > 0f) {
                    val halo = Brush.radialGradient(
                        listOf(line.copy(alpha = 0.6f * weight), line.copy(alpha = 0f)), center, r * 2.2f,
                    )
                    drawCircle(halo, r * 2.2f, center)
                }
                drawCircle(Color.White, r + (2f + 2f * weight) * density, center)
                drawCircle(lerp(Color(0xFFA2CAD4), Color(0xFF3283A1), level.toFloat() / items.lastIndex.coerceAtLeast(1)), r, center)
            }
            path.reset()
            path.moveTo(0f, h)
            path.cubicTo(0f, -h / 3f, w, -h / 3f, w, h)
            val scallops = count.coerceAtLeast(4)
            val span = w / scallops
            repeat(scallops) { i ->
                val x = w - i * span
                path.cubicTo(x - span * 0.3f, h * 0.92f, x - span * 0.7f, h * 0.92f, x - span, h)
            }
            path.close()
            drawPath(path, if (deep) Color(0xFF286984) else Color(0xFF40768A))
            path.reset()
            path.moveTo(w * 0.16f, h * 0.45f)
            path.cubicTo(w * 0.23f, h * 0.2f, w * 0.33f, h * 0.11f, w * 0.49f, h * 0.1f)
            drawPath(path, Color.White.copy(alpha = 0.36f), style = Stroke(h * 0.065f, cap = StrokeCap.Round))
        }
        Box(
            Modifier.size(width, bell).remoteButton("Explore ${item.title}") {
                state.openDetail()
            },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "EXPLORE",
                modifier = Modifier.absoluteOffset(y = bell * 0.07f),
                style = label.copy(color = Color.White, letterSpacing = 1.sp),
                maxLines = 1,
            )
        }
        Row(Modifier.align(Alignment.BottomCenter).height(height - bell).width(width)) {
            repeat(count) { i ->
                val level = first + i
                Box(
                    Modifier.weight(1f).fillMaxSize().semantics { selected = index == level }
                        .remoteButton("${items[level].title}, ${items[level].depthMeters} metres") {
                            state.animateScrollTo(level)
                        },
                )
            }
        }
    }
}

private fun Modifier.remoteButton(label: String, action: () -> Unit) =
    semantics {
        role = Role.Button
        contentDescription = label
        onClick { action(); true }
    }.pointerInput(label, action) { detectTapGestures { action() } }

@Composable
private fun DepthGauge(state: DescentCarouselScrollState, last: Int, ink: Color, modifier: Modifier) {
    fun index(y: Float, height: Int): Int = (((y / height.coerceAtLeast(1)) - 0.05f) / 0.9f * last)
        .roundToInt().coerceIn(0, last)
    Canvas(
        modifier.semantics {
            contentDescription = "Depth"
            progressBarRangeInfo = ProgressBarRangeInfo(state.currentIndex.toFloat(), 0f..last.toFloat(), last - 1)
            setProgress { state.animateScrollTo(it.roundToInt()); true }
        }.pointerInput(state, last) {
            detectTapGestures { state.animateScrollTo(index(it.y, size.height)) }
        }.pointerInput(state, last) {
            detectVerticalDragGestures { change, _ ->
                change.consume()
                state.animateScrollTo(index(change.position.y, size.height))
            }
        },
    ) {
        val x = 10.dp.toPx()
        val h = size.height * 0.9f
        val top = size.height * 0.05f
        val divisions = last.coerceAtMost(12) * 5
        for (i in 0..divisions) {
            val y = top + h * i / divisions
            val major = i % 5 == 0
            val length = if (major) 22.dp.toPx() else 9.dp.toPx()
            drawLine(ink.copy(alpha = if (major) 0.72f else 0.32f), Offset(x, y), Offset(x + length, y), density)
        }
        val marker = Offset(x, top + h * state.position.coerceIn(0f, last.toFloat()) / last)
        drawCircle(ink, 4.dp.toPx(), marker)
        drawLine(ink, marker, marker + Offset(29.dp.toPx(), 0f), 2.dp.toPx())
    }
}
