package io.github.mejdi14.oddscroll.hangerrail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlin.math.roundToInt
import kotlin.math.sin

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
 * The bands of a shiny thing, from one side of it to the other: where each
 * stands, and its colour. A mesh puts a row of points on every one, so the
 * bands stay crisp however few rows there are.
 */
internal class Shine(vararg of: Pair<Float, Long>) {
    val at = FloatArray(of.size) { of[it].first }
    private val colors = IntArray(of.size) { of[it].second.toInt() }
    private val shades = Array(of.size) { row -> Array(SHADES) { mix(colors[row], DARK, it / (SHADES - 1f)) } }
    private val edges = Array(of.size) { row -> Array(SHADES) { shades[row][it].copy(alpha = 0f) } }
    val size: Int get() = at.size

    /** Band [row] with [dim] of the way gone to the dark, from 0 to 1. */
    fun color(row: Int, dim: Float): Color = shades[row][step(dim)]

    /** The same with nothing of it there, for the strip an edge fades over. */
    fun edge(row: Int, dim: Float): Color = edges[row][step(dim)]

    private fun step(dim: Float) = (dim * (SHADES - 1)).roundToInt().coerceIn(0, SHADES - 1)

    private companion object {
        const val SHADES = 48
        const val DARK = 0xFF2E2F31.toInt()

        fun mix(a: Int, b: Int, t: Float): Color {
            fun channel(shift: Int) = ((a shr shift and 255) * (1f - t) + (b shr shift and 255) * t).roundToInt()
            return Color(channel(16), channel(8), channel(0))
        }
    }
}

/*
 * What polished tube reflects, by how far its surface has turned from facing
 * up (0) to facing down (1), read down the tubes of the reference: ceiling,
 * lights, a dark line between them, the dark of the room, then the pale floor.
 */
internal val CHROME = Shine(
    0f to 0xFF7A7A79, 0.05f to 0xFFC4C5C5, 0.10f to 0xFFF4F4F3, 0.165f to 0xFFE2E3E4,
    0.215f to 0xFF85888A, 0.245f to 0xFF6C6F71, 0.275f to 0xFFFDFDFC, 0.35f to 0xFFFFFFFF,
    0.385f to 0xFF9A9B9D, 0.43f to 0xFF3A3A3C, 0.50f to 0xFF2E2E30, 0.57f to 0xFF626466,
    0.65f to 0xFF999B9E, 0.80f to 0xFFA9ABAD, 0.91f to 0xFF8D8F92, 1f to 0xFF55575A,
)
internal val BLACK = Shine(
    0f to 0xFF4A4C51, 0.1f to 0xFF2E3136, 0.24f to 0xFF1A1E23, 0.4f to 0xFF0D1217,
    0.7f to 0xFF090D12, 0.88f to 0xFF12171C, 1f to 0xFF23282E,
)

/*
 * A pole's, by which way round it the surface faces. It stands on end, so it
 * has the room in it from one side to the other.
 */
internal val POLE = Shine(
    0f to 0xFF6E6E6E, 0.07f to 0xFFB4B5B5, 0.16f to 0xFF9C9D9D, 0.30f to 0xFF7B7C7D,
    0.40f to 0xFF525354, 0.52f to 0xFF66676A, 0.64f to 0xFF8E8F91, 0.72f to 0xFFB9BABB,
    0.775f to 0xFFFAFBFA, 0.85f to 0xFFECEDEC, 0.90f to 0xFF9E9F9F, 1f to 0xFF6F7070,
)

/**
 * How far the bands have shifted round the tube where it faces [round], in
 * radians about the room. The room is not the same all round, so they swell
 * and sink along the bends as they turn through it.
 */
internal fun chromeSway(round: Float): Float = 0.045f * sin(2f * round + 0.5f) + 0.018f * sin(5f * round)

/** How dim it is there: darker on the side of the room the light does not come from. */
internal fun chromeDim(round: Float): Float =
    0.4f * smoothstep(0.45f, 1f, -sin(round - 0.12f)) + 0.05f * (1f + sin(7f * round)) / 2f
