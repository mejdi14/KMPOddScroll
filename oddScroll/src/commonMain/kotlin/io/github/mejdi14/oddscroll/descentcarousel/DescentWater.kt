package io.github.mejdi14.oddscroll.descentcarousel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlin.math.sin
import kotlin.random.Random

private val water = listOf(
    Color(0xFFE9F3F6), Color(0xFF96D3DF), Color(0xFF226388),
    Color(0xFF102C50), Color(0xFF020E20),
)

internal fun waterColor(depth: Float): Color {
    val stop = depth.coerceIn(0f, 1f) * water.lastIndex
    val index = stop.toInt().coerceAtMost(water.lastIndex - 1)
    return lerp(water[index], water[index + 1], stop - index)
}

private class Particle(random: Random) {
    val x = random.nextFloat()
    val y = random.nextFloat()
    val weight = random.nextFloat()
}

private val snow = Random(31).let { random -> List(120) { Particle(random) } }

internal fun DrawScope.drawWater(depth: Float, time: Float) {
    val base = waterColor(depth)
    drawRect(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.06f), base, lerp(base, Color.Black, 0.05f * depth))))
    val sunlight = 1f - smoothstep(0.1f, 0.74f, depth)
    if (sunlight > 0f) {
        val light = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.24f * sunlight), Color.Transparent),
            endY = size.height * 0.72f,
        )
        val beam = Path()
        repeat(9) { i ->
            val start = size.width * (0.13f + i * 0.12f)
            val width = size.width * (0.02f + snow[i].weight * 0.06f)
            val end = start - size.height * (0.23f + 0.07f * sin(time * 0.23f + i))
            beam.reset()
            beam.moveTo(start, 0f)
            beam.lineTo(start + width, 0f)
            beam.lineTo(end + width * 1.8f, size.height * 0.72f)
            beam.lineTo(end, size.height * 0.72f)
            beam.close()
            drawPath(beam, light)
        }
    }
    if (depth <= 0f) return
    for (p in snow) {
        val y = (p.y + time * (0.008f + 0.025f * p.weight) + depth * 0.7f) % 1f
        val x = p.x * size.width + 10.dp.toPx() * sin(time * 0.45f + p.y * 40f)
        drawCircle(
            Color.White.copy(alpha = depth * (0.15f + 0.5f * p.weight)),
            (0.45f + p.weight) * density, Offset(x, y * size.height),
        )
    }
}

internal fun floodColor(depth: Float) = lerp(Color(0xFF124259), Color(0xFF020C1B), depth)

internal fun DrawScope.drawFlood(progress: Float, depth: Float) {
    val fill = floodColor(depth)
    if (progress >= 0.82f) {
        drawRect(fill)
    } else {
        val y = size.height * (1.1f - 1.2f * smoothstep(0f, 0.82f, progress))
        val wave = Path()
        val amplitude = size.height * 0.028f
        for (i in 0..48) {
            val x = i / 48f
            val crest = y + amplitude * (sin(12f * x + 9f * progress) + 0.5f * sin(21f * x - 13f * progress))
            if (i == 0) wave.moveTo(0f, crest) else wave.lineTo(x * size.width, crest)
        }
        wave.lineTo(size.width, size.height)
        wave.lineTo(0f, size.height)
        wave.close()
        drawPath(wave, fill)
        drawPath(wave, Color(0xFF99E3EF), style = Stroke(1.5.dp.toPx()))
    }
    if (progress >= 1f) return
    val alpha = smoothstep(0f, 0.18f, progress) * (1f - smoothstep(0.7f, 1f, progress))
    repeat(38) { i ->
        val p = snow[i]
        val x = size.width * p.x + 14.dp.toPx() * sin(progress * 12f + i)
        val y = size.height * (1.05f + p.y * 0.7f - progress * (1.4f + p.weight))
        val r = density * (2f + 9f * p.weight)
        drawCircle(Color.White.copy(alpha = alpha * 0.38f), r, Offset(x, y), style = Stroke(density))
        drawCircle(Color.White.copy(alpha = alpha * 0.7f), r * 0.15f, Offset(x - r * 0.38f, y - r * 0.48f))
    }
}

internal fun DrawScope.drawPortrait(image: ImageBitmap, x: Float, y: Float, diameter: Float, alpha: Float) {
    if (diameter <= 0f || alpha <= 0f) return
    val factor = diameter / image.width
    withTransform({
        translate(x - diameter / 2f, y - diameter / 2f)
        scale(factor, factor, Offset.Zero)
    }) {
        drawImage(image, topLeft = Offset.Zero, alpha = alpha)
    }
}
