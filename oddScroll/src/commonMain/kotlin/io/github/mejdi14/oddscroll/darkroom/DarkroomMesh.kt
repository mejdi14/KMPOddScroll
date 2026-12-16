package io.github.mejdi14.oddscroll.darkroom

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.lerp
import io.github.mejdi14.oddscroll.internal.clamped
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Pixels the edge of a mesh fades out over. */
internal const val FEATHER = 1.1f

/**
 * A surface of shaded triangles, drawn in one call. The colour runs smoothly
 * between points, which is what makes round metal of it.
 *
 * Nothing smooths the edges of a mesh, so whoever builds one ends each side in
 * a strip a pixel wide that fades to nothing.
 */
internal class Mesh {
    private val points = ArrayList<Offset>()
    private val colors = ArrayList<Color>()
    private val indices = ArrayList<Int>()
    private var built: Vertices? = null

    val size: Int get() = points.size

    fun clear() {
        points.clear()
        colors.clear()
        indices.clear()
        built = null
    }

    fun point(x: Float, y: Float, color: Color) {
        points.add(Offset(x, y))
        colors.add(color)
    }

    /** Joins two rows of [count] points, starting at [a] and at [b]. */
    fun join(a: Int, b: Int, count: Int) {
        for (k in 0 until count - 1) {
            indices.add(a + k); indices.add(b + k); indices.add(a + k + 1)
            indices.add(a + k + 1); indices.add(b + k); indices.add(b + k + 1)
        }
    }

    /**
     * A round rod through the first [n] of the screen points ([xs], [ys]),
     * [half] as wide as it is at each, shaded across by [tone].
     */
    fun rod(xs: FloatArray, ys: FloatArray, half: FloatArray, n: Int, tone: Tone) {
        val rows = tone.size + 2
        for (i in 0 until n) {
            // Square to the rod, and at a bend halfway between its two sides.
            val a = max(i - 1, 0)
            val b = min(i + 1, n - 1)
            val inX = xs[i] - xs[a]
            val inY = ys[i] - ys[a]
            val outX = xs[b] - xs[i]
            val outY = ys[b] - ys[i]
            val inL = max(hypot(inX, inY), 1e-3f)
            val outL = max(hypot(outX, outY), 1e-3f)
            var dx = inX / inL + outX / outL
            var dy = inY / inL + outY / outL
            val l = max(hypot(dx, dy), 1e-3f)
            dx /= l
            dy /= l
            val wide = max(half[i], 0.5f) * if (i == 0 || i == n - 1) 1f else min(2f / l, 1.5f)
            for (k in 0 until rows) {
                val band = (k - 1).coerceIn(0, tone.size - 1)
                val edge = if (k == 0) -FEATHER else if (k == rows - 1) FEATHER else 0f
                val off = tone.at[band] * wide + edge
                point(xs[i] - dy * off, ys[i] + dx * off, if (edge == 0f) tone.colors[band] else tone.clear[band])
            }
            if (i > 0) join(size - 2 * rows, size - rows, rows)
        }
    }

    fun draw(canvas: Canvas) {
        if (indices.isEmpty()) return
        val vertices = built ?: Vertices(VertexMode.Triangles, points, points, colors, indices).also { built = it }
        canvas.drawVertices(vertices, BlendMode.Dst, paint)
    }

    private companion object {
        val paint = Paint()
    }
}

/**
 * The bands of a shiny thing from one side of it to the other: where each
 * stands, from -1 to 1, and its colour. A mesh puts a row of points on every
 * one, so the bands stay crisp however few rows there are.
 */
internal class Tone(vararg of: Pair<Float, Long>) {
    val at = FloatArray(of.size) { of[it].first }
    val colors = Array(of.size) { Color(of[it].second) }
    val clear = Array(of.size) { colors[it].copy(alpha = 0f) }
    val size: Int get() = at.size

    /** Its colour at [where] across it, between the bands either side. */
    fun facing(where: Float): Color {
        var i = 1
        while (i < size - 1 && at[i] < where) i++
        return lerp(colors[i - 1], colors[i], ((where - at[i - 1]) / (at[i] - at[i - 1])).clamped(0f, 1f))
    }

    /** What it comes to from far off, where it is drawn as a plain line. */
    val plain: Color get() = colors[size / 2]
}

/** The hoop's brass, by how far its surface has turned from facing up (-1) to down (1). */
internal val BRASS = Tone(
    -1f to 0xFF8C6A35, -0.86f to 0xFFC79A4E, -0.66f to 0xFFF2D089, -0.5f to 0xFFFFF3CF,
    -0.36f to 0xFFE9BE6C, -0.12f to 0xFFB98438, 0.15f to 0xFF7E5520, 0.42f to 0xFF54360F,
    0.66f to 0xFF75501F, 0.84f to 0xFFA9783A, 1f to 0xFF5E3F17,
)

internal val STEEL = Tone(
    -1f to 0xFF43474B, -0.55f to 0xFFA4A9AD, -0.15f to 0xFFF3F5F6,
    0.1f to 0xFFD9DDDF, 0.6f to 0xFF757A7E, 1f to 0xFF33373A,
)

internal val COTTON = Tone(-1f to 0xFF8F8672, -0.3f to 0xFFF3ECD9, 0.35f to 0xFFDDD3BB, 1f to 0xFF7C735F)

/** A peg from its side. */
internal val PEG_SIDE = Tone(-1f to 0xFF8A6336, -0.35f to 0xFFDDB27A, 0.3f to 0xFFC79A60, 1f to 0xFF6E4C27)

/** The enamelled rim of the bath. */
internal val RIM = Tone(
    -1f to 0xFF1B2B45, -0.7f to 0xFF3A5479, -0.45f to 0xFFC9D6E6, -0.28f to 0xFF4A6690,
    0.1f to 0xFF1F3354, 0.6f to 0xFF121F36, 1f to 0xFF0B1424,
)
