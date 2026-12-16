package io.github.mejdi14.oddscroll.darkroom

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The wall goes round in this many flat pieces, each one of [roomPieces]' pictures. */
internal const val WALL_PIECES = 12

/** How high a piece of the wall is painted, in print widths, and its feet. */
internal const val WALL_HIGH = 6.5f
internal const val FLOOR_Y = -2.5f

private const val PX = 704

/** Pixels to a print's width: a piece is about as wide as it is high. */
private const val U = PX / WALL_HIGH

private val WALL = Color(0xFF8C9A8D)
private val WALL_LOW = Color(0xFF4F5E56)
private val WOOD = Color(0xFF8B6240)
private val WOOD_DARK = Color(0xFF4C3421)
private val WOOD_LIGHT = Color(0xFFC09266)
private val IRON = Color(0xFF2A2E31)
private val ENAMEL = Color(0xFFE9E7DC)
private val AMBER = Color(0xFF6E3A12)

/** The wall's colour, which goes on up past where it is painted. */
internal val WALL_COLOR = WALL

/**
 * The room behind the wheel, in four pieces that join up: a shelf of
 * chemistry, the enlarger, the sink, and the paper drawers. They stand well
 * out of focus, so they are painted for their shapes and then softened.
 */
internal fun roomPieces(): List<ImageBitmap> = listOf(
    piece { chemistry() },
    piece { enlarger() },
    piece { sink() },
    piece { drawers() },
)

private fun piece(draw: DrawScope.() -> Unit): ImageBitmap {
    val sharp = paint(PX, PX) {
        wall()
        draw()
    }
    // Cut down twice and drawn back up, it is as soft as a lens would have it.
    return scaled(scaled(sharp, PX / 2, PX / 2), PX * 3 / 8, PX * 3 / 8).finished()
}

/** Pixels down the picture at [y] in the world. */
private fun at(y: Float) = PX - (y - FLOOR_Y) * U

private const val BENCH = -0.35f
private const val SHELF = 1.75f

private fun DrawScope.block(color: Color, x: Float, top: Float, wide: Float, high: Float, round: Float = 0f) =
    drawRoundRect(color, Offset(x * U, at(top)), Size(wide * U, high * U), CornerRadius(round * U))

/** A block that is lit from its upper left, as everything in the room is. */
private fun DrawScope.solid(color: Color, x: Float, top: Float, wide: Float, high: Float, round: Float = 0.03f) {
    block(color, x, top, wide, high, round)
    drawRoundRect(
        Brush.horizontalGradient(
            0f to Color(0x38000000), 0.22f to Color(0x3CFFFFFF), 0.5f to Color(0x00000000), 1f to Color(0x78000000),
            startX = x * U, endX = (x + wide) * U,
        ),
        Offset(x * U, at(top)), Size(wide * U, high * U), CornerRadius(round * U),
    )
}

private fun DrawScope.wall() {
    drawRect(WALL)
    // Oil paint to shoulder height, with a line between.
    drawRect(WALL_LOW, Offset(0f, at(0.75f)), Size(PX.toFloat(), PX - at(0.75f)))
    drawRect(Color(0xFF1F2825), Offset(0f, at(0.79f)), Size(PX.toFloat(), 0.05f * U))
    drawRect(
        Brush.verticalGradient(listOf(Color(0x00000000), Color(0x8C000000)), at(0.4f), at(FLOOR_Y)),
        Offset(0f, at(0.4f)), Size(PX.toFloat(), PX - at(0.4f)),
    )
    drawRect(IRON, Offset(0f, at(FLOOR_Y + 0.22f)), Size(PX.toFloat(), 0.22f * U))
}

private fun DrawScope.bench(from: Float, to: Float) {
    val wide = to - from
    block(Color(0x55000000), from + 0.05f, BENCH - 0.14f, wide - 0.1f, 0.35f)
    for (x in listOf(from + 0.12f, to - 0.3f)) solid(WOOD_DARK, x, BENCH - 0.1f, 0.18f, BENCH - 0.1f - FLOOR_Y)
    block(WOOD_DARK, from + 0.2f, BENCH - 1.35f, wide - 0.4f, 0.09f)
    solid(WOOD, from, BENCH, wide, 0.16f)
    block(WOOD_LIGHT, from, BENCH, wide, 0.05f)
}

private fun DrawScope.shelf(y: Float, from: Float, to: Float) {
    block(Color(0x50000000), from + 0.04f, y - 0.08f, to - from, 0.22f)
    solid(WOOD, from, y, to - from, 0.1f)
    block(WOOD_LIGHT, from, y, to - from, 0.03f)
    for (x in listOf(from + 0.3f, to - 0.38f)) {
        drawLine(IRON, Offset(x * U, at(y - 0.1f)), Offset(x * U, at(y - 0.5f)), 5f)
        drawLine(IRON, Offset(x * U, at(y - 0.48f)), Offset((x + 0.26f) * U, at(y - 0.1f)), 4f)
    }
}

private fun DrawScope.bottle(x: Float, foot: Float, wide: Float, high: Float, glass: Color, label: Boolean = true) {
    val neck = wide * 0.34f
    val shape = Path().apply {
        val l = x * U
        val r = (x + wide) * U
        val nl = (x + (wide - neck) / 2f) * U
        val nr = nl + neck * U
        moveTo(l, at(foot))
        lineTo(l, at(foot + high * 0.62f))
        quadraticTo(l, at(foot + high * 0.78f), nl, at(foot + high * 0.82f))
        lineTo(nl, at(foot + high * 0.94f))
        lineTo(nr, at(foot + high * 0.94f))
        lineTo(nr, at(foot + high * 0.82f))
        quadraticTo(r, at(foot + high * 0.78f), r, at(foot + high * 0.62f))
        lineTo(r, at(foot))
        close()
    }
    drawPath(shape, glass)
    drawPath(
        shape,
        Brush.horizontalGradient(
            0f to Color(0x50000000), 0.18f to Color(0x70FFFFFF), 0.3f to Color(0x10FFFFFF), 1f to Color(0x88000000),
            startX = x * U, endX = (x + wide) * U,
        ),
    )
    block(Color(0xFF1B1B1C), x + (wide - neck * 1.25f) / 2f, foot + high, neck * 1.25f, high * 0.09f, 0.02f)
    if (label) {
        block(Color(0xFFE6DDC4), x + wide * 0.08f, foot + high * 0.5f, wide * 0.84f, high * 0.28f)
        block(Color(0xFFA8322A), x + wide * 0.08f, foot + high * 0.5f, wide * 0.84f, high * 0.07f)
        for (k in 0..1) block(Color(0xFF55503F), x + wide * 0.2f, foot + high * (0.38f - k * 0.06f), wide * 0.6f, high * 0.02f)
    }
}

/** Two shelves of bottles over the trays. */
private fun DrawScope.chemistry() {
    shelf(SHELF, 0.5f, 6f)
    val row = listOf(
        Triple(0.34f, 0.95f, AMBER), Triple(0.34f, 0.95f, AMBER), Triple(0.46f, 0.72f, Color(0xFFB9C7C2)),
        Triple(0.3f, 1.05f, Color(0xFF27423A)), Triple(0.5f, 1.15f, AMBER), Triple(0.3f, 0.7f, Color(0xFF7D8F96)),
        Triple(0.36f, 0.9f, Color(0xFF27423A)), Triple(0.36f, 0.9f, AMBER), Triple(0.5f, 0.62f, Color(0xFFD8D4C4)),
    )
    var x = 0.72f
    for ((wide, high, glass) in row) {
        bottle(x, SHELF, wide, high, glass)
        x += wide + 0.17f
    }
    // Jars on the one above.
    shelf(3.25f, 1.4f, 5.2f)
    for (i in 0..5) {
        val at = 1.62f + i * 0.58f
        solid(listOf(Color(0xFFB7A37A), Color(0xFF5B6E78), ENAMEL)[i % 3], at, 3.25f + 0.5f + 0.08f * (i % 2), 0.42f, 0.5f + 0.08f * (i % 2), 0.05f)
        block(IRON, at + 0.02f, 3.25f + 0.58f + 0.08f * (i % 2), 0.38f, 0.1f, 0.03f)
    }
    bench(0f, 6.5f)
    for ((i, tint) in listOf(Color(0xFFB5453A), Color(0xFFE5E1D3), Color(0xFF4C6E88)).withIndex()) {
        val left = 0.4f + i * 2f
        solid(tint, left, BENCH + 0.24f, 1.7f, 0.24f, 0.05f)
        block(Color(0xFF20282A), left + 0.08f, BENCH + 0.24f, 1.54f, 0.06f, 0.02f)
        // Tongs left across each.
        rotate(-24f, Offset((left + 1.2f) * U, at(BENCH + 0.3f))) {
            block(WOOD_LIGHT, left + 0.7f, BENCH + 0.35f, 1.0f, 0.05f, 0.02f)
        }
    }
    // Graduates.
    for ((i, high) in listOf(0.75f, 0.52f).withIndex()) {
        val left = 0.06f + i * 0.0f + (if (i == 0) 2.12f else 4.12f)
        solid(Color(0xFFA9BDB9), left, BENCH + high, 0.24f, high, 0.02f)
        for (k in 1..4) block(Color(0xFF3B4A48), left + 0.04f, BENCH + high * k / 5f, 0.09f, 0.012f)
    }
}

/** The enlarger on its column, a timer, and a lamp-black focusing cloth. */
private fun DrawScope.enlarger() {
    bench(0f, 6.5f)
    // Baseboard and easel.
    solid(WOOD_LIGHT, 1.55f, BENCH + 0.12f, 2.7f, 0.12f)
    solid(Color(0xFF3C4145), 2.0f, BENCH + 0.2f, 1.7f, 0.09f)
    block(ENAMEL, 2.15f, BENCH + 0.215f, 1.4f, 0.03f)
    // The column leans in over it.
    rotate(5f, Offset(1.9f * U, at(BENCH))) {
        solid(Color(0xFFB9BEC1), 1.82f, BENCH + 3.6f, 0.2f, 3.5f)
        for (k in 0..15) block(Color(0xFF6A7074), 1.82f, BENCH + 0.4f + k * 0.2f, 0.08f, 0.02f)
    }
    // Head: lamp house, bellows, lens.
    solid(IRON, 1.75f, 2.0f, 0.85f, 0.42f, 0.06f)
    solid(Color(0xFF343A3E), 2.35f, 2.95f, 1.0f, 1.05f, 0.3f)
    solid(Color(0xFF454C51), 2.28f, 2.02f, 1.14f, 0.16f, 0.04f)
    block(Color(0xFF8E979C), 2.55f, 2.72f, 0.08f, 0.5f, 0.03f)
    for (k in 0..4) solid(Color(0xFF181A1C), 2.42f + k * 0.055f, 1.85f - k * 0.1f, 0.86f - k * 0.11f, 0.11f, 0.02f)
    solid(Color(0xFFC3A063), 2.69f, 1.34f, 0.32f, 0.14f)
    solid(IRON, 2.74f, 1.2f, 0.22f, 0.1f)
    drawLine(IRON, Offset(2.9f * U, at(2.95f)), Offset(3.5f * U, at(4f)), 5f)
    // The timer on the wall.
    val c = Offset(5.0f * U, at(1.95f))
    drawCircle(Color(0x50000000), 0.6f * U, c + Offset(6f, 9f))
    drawCircle(IRON, 0.58f * U, c)
    drawCircle(ENAMEL, 0.49f * U, c)
    for (k in 0 until 12) {
        val a = k * PI.toFloat() / 6f
        val out = Offset(sin(a), -cos(a))
        drawLine(IRON, c + out * (0.37f * U), c + out * (0.45f * U), if (k % 3 == 0) 6f else 3f)
    }
    drawLine(Color(0xFFB3261E), c, c + Offset(0.16f, -0.32f) * U, 5f, StrokeCap.Round)
    drawLine(IRON, c, c + Offset(-0.24f, -0.08f) * U, 6f, StrokeCap.Round)
    drawCircle(IRON, 0.05f * U, c)
    // Boxes of paper stacked by it.
    solid(Color(0xFFD9A21F), 4.55f, BENCH + 0.2f, 1.3f, 0.2f, 0.02f)
    solid(Color(0xFF9E2B25), 4.62f, BENCH + 0.38f, 1.15f, 0.18f, 0.02f)
    solid(Color(0xFF2F4F6B), 4.5f, BENCH + 0.55f, 1.2f, 0.17f, 0.02f)
    // Filters on nails.
    for (k in 0..2) {
        val x = 0.35f + k * 0.42f
        solid(listOf(Color(0xFFC84B7C), Color(0xFFD7B23A), Color(0xFF6F4D96))[k], x, 2.2f, 0.32f, 0.36f, 0.02f)
        drawCircle(IRON, 4f, Offset((x + 0.16f) * U, at(2.25f)))
    }
}

/** A stone sink with its taps, film drying over it. */
private fun DrawScope.sink() {
    // Film, hung up by one end and weighted at the other.
    drawLine(IRON, Offset(0.3f * U, at(3.5f)), Offset(6.2f * U, at(3.42f)), 4f)
    for ((i, x) in listOf(0.75f, 1.3f, 1.72f, 4.6f, 5.1f, 5.7f).withIndex()) {
        val long = 2.0f + 0.35f * ((i * 7) % 4)
        solid(Color(0xFF3A2A20), x, 3.48f, 0.2f, long, 0f)
        for (k in 0 until (long / 0.19f).toInt()) {
            block(Color(0xFF8F7A62), x + 0.045f, 3.4f - k * 0.19f, 0.11f, 0.13f)
        }
        solid(Color(0xFFB9BEC1), x - 0.02f, 3.58f, 0.24f, 0.13f)
        solid(Color(0xFFB9BEC1), x - 0.02f, 3.48f - long, 0.24f, 0.13f)
    }
    // Splashback, pipes and taps.
    for (row in 0..3) for (col in 0..10) {
        block(if ((row + col) % 5 == 0) Color(0xFFD7D8CC) else ENAMEL, 2.25f + col * 0.2f, 1.1f - row * 0.2f, 0.185f, 0.185f)
    }
    for (x in listOf(2.85f, 3.75f)) {
        drawLine(Color(0xFF9DA4A8), Offset(x * U, at(1.5f)), Offset(x * U, at(0.5f)), 9f)
        drawLine(Color(0xFFD9B36A), Offset(x * U, at(0.52f)), Offset(x * U, at(0.3f)), 13f, StrokeCap.Round)
        drawLine(Color(0xFFE8CB8A), Offset((x - 0.12f) * U, at(0.6f)), Offset((x + 0.12f) * U, at(0.6f)), 9f, StrokeCap.Round)
    }
    solid(ENAMEL, 0.7f, BENCH + 0.12f, 5.1f, 0.95f, 0.08f)
    block(Color(0xFF6C7370), 0.85f, BENCH + 0.12f, 4.8f, 0.09f, 0.03f)
    for (x in listOf(1.0f, 5.1f)) solid(Color(0xFF777F7C), x, BENCH - 0.83f, 0.4f, BENCH - 0.83f - FLOOR_Y)
    drawLine(Color(0xFF6A7276), Offset(3.2f * U, at(BENCH - 0.83f)), Offset(3.2f * U, at(FLOOR_Y)), 14f)
    // Jugs stood upside down to drain.
    solid(Color(0xFFD06A3A), 4.35f, BENCH + 0.62f, 0.55f, 0.5f, 0.06f)
    solid(Color(0xFFBCD0CC), 1.1f, BENCH + 0.52f, 0.42f, 0.4f, 0.05f)
    // A towel on its hook.
    solid(Color(0xFFC9C2AE), 0.08f, 0.95f, 0.5f, 1.5f, 0.06f)
    for (k in 0..2) block(Color(0xFF9E3B33), 0.08f, -0.2f - k * 0.09f, 0.5f, 0.035f)
}

/** The plan chest the paper is kept in, contact sheets pinned over it, and the door. */
private fun DrawScope.drawers() {
    solid(WOOD, 0.25f, -0.1f, 3.5f, -0.1f - FLOOR_Y, 0.04f)
    block(WOOD_LIGHT, 0.18f, -0.04f, 3.64f, 0.1f, 0.02f)
    for (k in 0..6) {
        val top = -0.24f - k * 0.31f
        solid(Color(0xFF9A6F49), 0.38f, top, 3.24f, 0.27f, 0.02f)
        for (x in listOf(0.95f, 2.75f)) solid(Color(0xFFD9B36A), x, top - 0.08f, 0.3f, 0.09f, 0.04f)
        block(ENAMEL, 1.82f, top - 0.07f, 0.36f, 0.12f)
    }
    // A print drier and a stack of trays on top.
    solid(Color(0xFFB9BEC1), 0.5f, 0.42f, 1.3f, 0.4f, 0.16f)
    for (k in 0..3) solid(listOf(ENAMEL, Color(0xFF4C6E88), Color(0xFFB5453A))[k % 3], 2.1f + k * 0.04f, 0.14f + k * 0.12f, 1.4f, 0.12f, 0.03f)
    // Contact sheets and test strips.
    val random = Random(12)
    for (i in 0..5) {
        val x = 0.35f + (i % 3) * 1.15f
        val y = 3.2f - (i / 3) * 1.25f + random.nextFloat() * 0.12f
        rotate(random.nextFloat() * 7f - 3.5f, Offset((x + 0.45f) * U, at(y))) {
            block(Color(0x50000000), x + 0.04f, y - 0.05f, 0.88f, 1.06f)
            block(ENAMEL, x, y, 0.88f, 1.06f)
            for (r in 0..4) for (c in 0..3) {
                val tone = 0.12f + 0.6f * random.nextFloat()
                block(Color(tone, tone * 0.97f, tone * 0.92f), x + 0.06f + c * 0.2f, y - 0.06f - r * 0.195f, 0.17f, 0.16f)
            }
            drawCircle(Color(0xFFB3261E), 5f, Offset((x + 0.44f) * U, at(y - 0.02f)))
        }
    }
    // The door, and the curtain that keeps the passage's light out.
    solid(WOOD_DARK, 4.12f, 2.95f, 2.2f, 2.95f - FLOOR_Y, 0.02f)
    solid(Color(0xFF3A4A44), 4.27f, 2.8f, 1.9f, 2.8f - FLOOR_Y, 0.02f)
    for (k in 0..6) {
        val x = 4.27f + k * 0.271f
        solid(Color(0xFF241F26), x, 2.75f, 0.28f, 2.75f - FLOOR_Y - 0.1f + 0.04f * (k % 2), 0.06f)
    }
    drawLine(Color(0xFFD9B36A), Offset(4.15f * U, at(2.78f)), Offset(6.3f * U, at(2.78f)), 7f, StrokeCap.Round)
    drawRoundRect(
        IRON, Offset(4.6f * U, at(3.5f)), Size(1.2f * U, 0.36f * U), CornerRadius(5f), Stroke(4f),
    )
    block(Color(0xFFC0392B), 4.66f, 3.46f, 1.08f, 0.28f, 0.03f)
}

