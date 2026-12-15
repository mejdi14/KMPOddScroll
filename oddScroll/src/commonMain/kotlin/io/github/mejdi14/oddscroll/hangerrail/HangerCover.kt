package io.github.mejdi14.oddscroll.hangerrail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Pixels to a ticket width the hanger and its bag are drawn at. */
internal const val COVER_UNIT = 600f

private const val FOLDS = 46
private const val FOLD_STEPS = 18

/** Draws a picture once, off screen. */
internal fun paint(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(w, h)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(w.toFloat(), h.toFloat()), draw,
    )
    return bitmap
}

/**
 * The wire hanger and the front of the clear bag over it, on nothing, for a
 * ticket of [ratio]. They lie in the ticket's own plane, so one picture of
 * them goes over every ticket through the same projection the ticket does.
 */
internal fun hangerCover(ratio: Float): ImageBitmap {
    val u = COVER_UNIT
    val foot = bagBottom(ratio)
    val w = ceil(2f * COVER_HALF * u).toInt()
    val h = ceil((COVER_TOP - foot + 0.02f) * u).toInt()
    return paint(w, h) {
        translate(COVER_HALF * u, COVER_TOP * u) {
            drawWire(u)
            drawPlastic(u, foot)
        }
    }
}

/** Bent wire: up the middle of it a shine, off the middle towards the light. */
private fun DrawScope.drawWire(u: Float) {
    val w = WIRE * u
    val middle = -RING_R * u
    // The hook, open on the left, and the shank it comes round into.
    val hook = Path().apply {
        arcTo(
            Rect(Offset(0f, -middle), RING_R * u - w / 2f),
            startAngleDegrees = 172f, sweepAngleDegrees = 278f, forceMoveTo = true,
        )
        lineTo(0f, -APEX_Y * u)
    }
    val arms = Path().apply {
        moveTo(0f, -APEX_Y * u)
        lineTo(ARM * u, -BAR_Y * u)
        lineTo(-ARM * u, -BAR_Y * u)
        close()
    }
    for (path in listOf(arms, hook)) {
        drawPath(path, WIRE_DARK, style = Stroke(w, cap = StrokeCap.Butt, join = StrokeJoin.Round))
        drawPath(path, WIRE_MID, style = Stroke(w * 0.7f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
        translate(-w * 0.1f, -w * 0.15f) {
            drawPath(path, Color(0xFFCDCFD2), style = Stroke(w * 0.4f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
            drawPath(path, WIRE_LIGHT, style = Stroke(w * 0.18f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
        }
    }
    // The twist where the arms are wound round the shank.
    for (i in 0..2) {
        val y = (-APEX_Y - 0.004f - i * 0.015f) * u
        drawLine(WIRE_DARK, Offset(-w * 0.62f, y), Offset(w * 0.62f, y - w * 0.3f), w * 0.5f, StrokeCap.Round)
        drawLine(WIRE_LIGHT, Offset(-w * 0.5f, y - 1f), Offset(w * 0.3f, y - w * 0.24f), w * 0.16f, StrokeCap.Round)
    }
}

private fun DrawScope.drawPlastic(u: Float, foot: Float) {
    val top = APEX_Y + 0.03f
    fun y(t: Float) = -(top + (foot - top) * t) * u
    // Where the bag's two sheets are sealed at the hem, they ripple.
    fun hem(x: Float) = (sin(x * 19f) * 0.006f + sin(x * 43f + 1f) * 0.004f) * u

    val bag = Path().apply {
        moveTo(-bagHalf(0f) * u, y(0f))
        for (i in 1..40) lineTo(-bagHalf(i / 40f) * u, y(i / 40f))
        val half = bagHalf(1f)
        for (i in 0..40) {
            val x = -half + 2f * half * i / 40f
            lineTo(x * u, y(1f) + hem(x))
        }
        for (i in 40 downTo 0) lineTo(bagHalf(i / 40f) * u, y(i / 40f))
        close()
    }

    val random = Random(7)
    clipPath(bag) {
        drawPath(bag, Color.White, alpha = 0.07f)
        // Folds fan out from the neck over the shoulders and hang from there,
        // some catching the light and some turned from it, and each soft at
        // its edges.
        repeat(FOLDS) { i ->
            val at = -1f + 2f * (i + random.nextFloat()) / FOLDS
            val bright = random.nextFloat() < 0.55f
            val wide = (0.012f + 0.05f * random.nextFloat().pow(2)) * u
            val from = if (random.nextFloat() < 0.6f) 0f else 0.12f + 0.4f * random.nextFloat()
            val to = (from + 0.3f + 0.75f * random.nextFloat()).coerceAtMost(1.03f)
            val bend = 0.02f * (random.nextFloat() - 0.5f)
            val turns = 2f + 3f * random.nextFloat()
            val alpha = if (bright) 0.14f + 0.22f * random.nextFloat() else 0.05f + 0.09f * random.nextFloat()
            for (soft in 1..4) {
                val fold = Path()
                val xs = FloatArray(FOLD_STEPS + 1)
                val ws = FloatArray(FOLD_STEPS + 1)
                for (k in 0..FOLD_STEPS) {
                    val p = k / FOLD_STEPS.toFloat()
                    val t = from + (to - from) * p
                    xs[k] = (at * bagHalf(t.coerceIn(0f, 1f)) + bend * sin(t * turns * PI.toFloat())) * u
                    // Narrow at the neck, where they are gathered.
                    val gather = 0.25f + 0.75f * (t / 0.2f).coerceAtMost(1f)
                    ws[k] = wide * gather * sin(PI.toFloat() * p).coerceAtLeast(0f).pow(0.55f) * soft / 4f
                }
                for (k in 0..FOLD_STEPS) {
                    val py = y(from + (to - from) * k / FOLD_STEPS)
                    if (k == 0) fold.moveTo(xs[k] - ws[k] / 2f, py) else fold.lineTo(xs[k] - ws[k] / 2f, py)
                }
                for (k in FOLD_STEPS downTo 0) {
                    fold.lineTo(xs[k] + ws[k] / 2f, y(from + (to - from) * k / FOLD_STEPS))
                }
                fold.close()
                drawPath(fold, if (bright) Color.White else Color(0xFF6E7672), alpha = alpha / 3.7f)
            }
        }
        // The sides, where the sheet turns away and is looked at through its
        // length, and the hem.
        for (k in 1..5) {
            drawPath(bag, Color(0xFF7F8784), alpha = 0.028f, style = Stroke(0.011f * u * k))
        }
        for (i in 0..26) {
            val x = -0.58f + 1.16f * (i + 0.6f * cos(i * 3.7f)) / 26f
            drawLine(
                color = if (i % 3 == 0) Color(0xFF7F8784) else Color.White,
                start = Offset(x * u, y(1f) + hem(x)),
                end = Offset((x + 0.004f) * u, y(1f) - (0.03f + 0.03f * sin(i * 5f)) * u),
                strokeWidth = 0.007f * u,
                alpha = if (i % 3 == 0) 0.14f else 0.5f,
            )
        }
    }
    drawPath(bag, Color.White, alpha = 0.55f, style = Stroke(0.004f * u, join = StrokeJoin.Round))
}
