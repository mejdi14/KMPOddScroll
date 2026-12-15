package com.example.kmp_odd_scroll.showcase.hangerrail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Offset
import kotlin.math.sin

/*
 * Felt marker, as strokes of the pen rather than a typeface: capitals only,
 * the way people letter a tag. Each is drawn in a box one high from the top of
 * the letters to the line they stand on; `;` lifts the pen, and a point given
 * twice is a corner the stroke turns at instead of rounding.
 */
private class Glyph(val width: Float, val strokes: List<FloatArray>)

private fun glyph(width: Float, strokes: String) = Glyph(
    width,
    strokes.split(';').map { stroke ->
        stroke.trim().split(' ').flatMap { it.split(',') }.map { it.toFloat() }.toFloatArray()
    },
)

private val GLYPHS: Map<Char, Glyph> = mapOf(
    'A' to glyph(0.74f, "0.04,1.0 0.2,0.55 0.38,0.0 0.38,0.0 0.52,0.5 0.72,1.02;0.14,0.68 0.4,0.62 0.64,0.62"),
    'B' to glyph(0.66f, "0.1,0.02 0.11,0.5 0.07,1.0;0.04,0.06 0.4,0.0 0.54,0.18 0.4,0.4 0.14,0.48 0.14,0.48 0.5,0.54 0.62,0.74 0.42,0.95 0.05,1.0"),
    'C' to glyph(0.66f, "0.62,0.14 0.46,0.01 0.2,0.16 0.05,0.52 0.14,0.88 0.36,1.0 0.64,0.86"),
    'D' to glyph(0.7f, "0.12,0.03 0.12,0.5 0.07,0.98;0.02,0.05 0.36,0.04 0.64,0.3 0.64,0.64 0.4,0.92 0.05,1.0"),
    'E' to glyph(0.58f, "0.54,0.02 0.1,0.07 0.1,0.07 0.1,0.5 0.05,0.97 0.05,0.97 0.3,0.97 0.56,0.92;0.11,0.5 0.46,0.45"),
    'F' to glyph(0.56f, "0.56,0.02 0.1,0.07 0.1,0.07 0.1,0.5 0.05,1.02;0.11,0.51 0.45,0.46"),
    'G' to glyph(0.72f, "0.62,0.13 0.44,0.0 0.18,0.17 0.05,0.54 0.16,0.9 0.4,0.99 0.64,0.82 0.66,0.56 0.66,0.56 0.4,0.58"),
    'H' to glyph(0.7f, "0.1,0.0 0.1,0.5 0.05,1.0;0.64,-0.02 0.62,0.5 0.64,1.02;0.09,0.54 0.62,0.48"),
    'I' to glyph(0.24f, "0.13,0.0 0.13,0.5 0.1,1.0"),
    'J' to glyph(0.62f, "0.2,0.04 0.62,0.0;0.46,0.02 0.47,0.5 0.4,0.88 0.22,1.0 0.04,0.82"),
    'K' to glyph(0.68f, "0.1,0.0 0.1,0.5 0.06,1.0;0.6,0.0 0.36,0.32 0.12,0.54 0.12,0.54 0.36,0.72 0.68,1.0"),
    'L' to glyph(0.56f, "0.12,0.0 0.1,0.5 0.06,0.96 0.06,0.96 0.3,0.97 0.56,0.92"),
    'M' to glyph(0.88f, "0.05,1.0 0.11,0.5 0.17,0.02 0.17,0.02 0.3,0.4 0.43,0.72 0.43,0.72 0.56,0.4 0.7,0.0 0.7,0.0 0.76,0.5 0.84,1.02"),
    'N' to glyph(0.74f, "0.07,1.0 0.1,0.5 0.11,0.02 0.11,0.02 0.36,0.5 0.62,0.98 0.62,0.98 0.65,0.5 0.67,0.0"),
    'O' to glyph(0.74f, "0.42,0.02 0.18,0.12 0.04,0.52 0.16,0.9 0.4,0.99 0.64,0.8 0.7,0.42 0.56,0.1 0.32,0.02"),
    'P' to glyph(0.62f, "0.11,0.02 0.11,0.5 0.07,1.02;0.03,0.07 0.4,0.0 0.6,0.2 0.48,0.46 0.12,0.58"),
    'Q' to glyph(0.78f, "0.42,0.02 0.18,0.12 0.04,0.52 0.16,0.9 0.4,0.97 0.64,0.8 0.7,0.42 0.56,0.1 0.32,0.02;0.46,0.7 0.78,1.06"),
    'R' to glyph(0.68f, "0.11,0.02 0.11,0.5 0.06,1.0;0.03,0.07 0.4,0.0 0.58,0.18 0.46,0.42 0.13,0.54 0.13,0.54 0.4,0.74 0.68,1.0"),
    'S' to glyph(0.62f, "0.58,0.1 0.36,0.0 0.12,0.14 0.16,0.38 0.46,0.54 0.56,0.76 0.36,0.98 0.04,0.9"),
    'T' to glyph(0.66f, "0.02,0.06 0.34,0.04 0.66,0.0;0.35,0.05 0.34,0.5 0.31,1.02"),
    'U' to glyph(0.7f, "0.09,0.0 0.06,0.4 0.12,0.84 0.34,0.99 0.56,0.82 0.64,0.4 0.64,0.0"),
    'V' to glyph(0.68f, "0.04,0.0 0.18,0.5 0.32,1.0 0.32,1.0 0.48,0.5 0.66,-0.02"),
    'W' to glyph(0.94f, "0.04,0.0 0.13,0.5 0.24,1.0 0.24,1.0 0.36,0.66 0.47,0.32 0.47,0.32 0.58,0.66 0.68,0.98 0.68,0.98 0.8,0.5 0.92,-0.02"),
    'X' to glyph(0.7f, "0.06,0.0 0.34,0.46 0.68,1.0;0.64,-0.02 0.34,0.48 0.03,1.02"),
    'Y' to glyph(0.66f, "0.04,0.0 0.18,0.3 0.34,0.5;0.64,-0.02 0.44,0.36 0.18,1.02"),
    'Z' to glyph(0.66f, "0.06,0.06 0.34,0.04 0.62,0.0 0.62,0.0 0.34,0.48 0.04,0.97 0.04,0.97 0.34,0.97 0.66,0.92"),
    '0' to glyph(0.62f, "0.38,0.0 0.14,0.12 0.05,0.52 0.14,0.9 0.32,0.99 0.52,0.82 0.58,0.42 0.48,0.1 0.28,0.02"),
    '1' to glyph(0.34f, "0.04,0.2 0.22,0.0 0.22,0.0 0.21,0.5 0.18,1.0"),
    '2' to glyph(0.62f, "0.07,0.2 0.26,0.01 0.5,0.1 0.48,0.38 0.26,0.68 0.04,0.96 0.04,0.96 0.32,0.95 0.62,0.91"),
    '3' to glyph(0.6f, "0.08,0.1 0.32,0.0 0.52,0.16 0.42,0.38 0.2,0.46 0.2,0.46 0.48,0.54 0.55,0.78 0.34,0.98 0.04,0.9"),
    '4' to glyph(0.64f, "0.2,0.02 0.12,0.3 0.04,0.58 0.04,0.58 0.34,0.58 0.62,0.54;0.48,0.0 0.46,0.5 0.43,1.02"),
    '5' to glyph(0.6f, "0.56,0.02 0.14,0.06 0.14,0.06 0.1,0.44 0.1,0.44 0.36,0.4 0.55,0.6 0.46,0.88 0.24,0.99 0.03,0.9"),
    '6' to glyph(0.6f, "0.46,0.0 0.2,0.26 0.05,0.66 0.16,0.95 0.4,0.95 0.54,0.74 0.4,0.54 0.2,0.58 0.08,0.74"),
    '7' to glyph(0.6f, "0.04,0.06 0.3,0.05 0.58,0.01 0.58,0.01 0.38,0.46 0.2,1.02"),
    '8' to glyph(0.6f, "0.48,0.12 0.3,0.0 0.12,0.14 0.22,0.38 0.46,0.6 0.5,0.84 0.28,1.0 0.07,0.84 0.16,0.58 0.42,0.36 0.48,0.14"),
    '9' to glyph(0.6f, "0.52,0.2 0.32,0.02 0.1,0.18 0.12,0.42 0.32,0.48 0.5,0.28 0.52,0.18 0.52,0.18 0.48,0.6 0.36,1.02"),
    '%' to glyph(0.82f, "0.26,0.06 0.1,0.12 0.1,0.36 0.26,0.4 0.34,0.2 0.22,0.06;0.7,0.0 0.4,0.5 0.12,1.02;0.66,0.6 0.5,0.68 0.5,0.92 0.64,0.96 0.76,0.76 0.62,0.6"),
    '!' to glyph(0.28f, "0.2,-0.04 0.16,0.36 0.13,0.7;0.1,0.96 0.11,0.98"),
    '?' to glyph(0.56f, "0.06,0.2 0.26,0.0 0.5,0.14 0.44,0.38 0.24,0.5 0.22,0.7;0.2,0.96 0.21,0.98"),
    '/' to glyph(0.44f, "0.42,-0.04 0.22,0.5 0.02,1.06"),
    '$' to glyph(0.6f, "0.54,0.16 0.34,0.06 0.12,0.2 0.18,0.4 0.44,0.54 0.52,0.74 0.34,0.92 0.05,0.84;0.36,-0.08 0.32,0.5 0.27,1.08"),
    '-' to glyph(0.42f, "0.04,0.55 0.38,0.51"),
    ',' to glyph(0.24f, "0.14,0.9 0.12,1.04 0.03,1.16"),
    '.' to glyph(0.22f, "0.09,0.96 0.1,0.98"),
    '&' to glyph(0.74f, "0.7,1.0 0.4,0.6 0.16,0.22 0.3,0.0 0.46,0.16 0.3,0.42 0.06,0.72 0.2,0.98 0.46,0.9 0.68,0.6"),
)

private const val SPACE = 0.42f
private const val TRACKING = 0.15f

/** How wide [text] comes out, for letters [height] high. */
internal fun markerWidth(text: String, height: Float): Float =
    text.sumOf { ((GLYPHS[it]?.width ?: SPACE) + TRACKING).toDouble() }.toFloat() * height

/**
 * Letters [text] with its left at [x] and the line it stands on at [baseline],
 * [height] high, with a pen [pen] wide. Upper case only; what there is no
 * letter for is left as a space.
 *
 * No two letters come out quite alike — each is tilted, sized and set down a
 * touch differently, the same way every time.
 */
internal fun DrawScope.marker(
    text: String,
    x: Float,
    baseline: Float,
    height: Float,
    pen: Float,
    color: Color,
    tilt: Float = 0f,
) {
    withTransform({ rotate(tilt, Offset(x, baseline)) }) {
        var at = x
        for ((i, char) in text.withIndex()) {
            val glyph = GLYPHS[char]
            if (glyph != null) {
                val n = i * 1.9f + char.code * 0.7f
                val size = height * (1f + 0.07f * sin(n * 1.3f))
                val drop = height * 0.045f * sin(n * 2.1f)
                withTransform({
                    translate(at, baseline - size + drop)
                    rotate(2.6f * sin(n * 3.1f), Offset(glyph.width * size / 2f, size / 2f))
                }) {
                    for (stroke in glyph.strokes) nib(smooth(stroke, size), pen, color)
                }
            }
            at += ((glyph?.width ?: SPACE) + TRACKING) * height
        }
    }
}

/**
 * A stroke of a chisel tip: the round of the pen dragged along its own edge,
 * so strokes one way are broader than strokes the other.
 */
internal fun DrawScope.nib(path: Path, pen: Float, color: Color) {
    val stroke = Stroke(pen * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    for (k in -1..1) {
        translate(k * pen * 0.17f, -k * pen * 0.12f) { drawPath(path, color, style = stroke) }
    }
}

/** A curve through [points], which are pairs, scaled by [size]; Catmull-Rom. */
internal fun smooth(points: FloatArray, size: Float): Path {
    val n = points.size / 2
    fun x(i: Int) = points[i.coerceIn(0, n - 1) * 2] * size
    fun y(i: Int) = points[i.coerceIn(0, n - 1) * 2 + 1] * size
    fun corner(i: Int) = i + 1 < n && i >= 0 && x(i) == x(i + 1) && y(i) == y(i + 1)
    return Path().apply {
        moveTo(x(0), y(0))
        for (i in 0 until n - 1) {
            if (corner(i)) continue
            // Nothing is read past a corner: the stroke leaves it straight.
            val before = if (corner(i - 1)) i else i - 1
            val after = if (corner(i + 1)) i + 1 else i + 2
            cubicTo(
                x(i) + (x(i + 1) - x(before)) / 6f, y(i) + (y(i + 1) - y(before)) / 6f,
                x(i + 1) - (x(after) - x(i)) / 6f, y(i + 1) - (y(after) - y(i)) / 6f,
                x(i + 1), y(i + 1),
            )
        }
    }
}
