package io.github.mejdi14.oddscroll.darkroom

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Pixels to a print's width the paper and the pegs are painted at. */
internal const val SHEET_UNIT = 640f

/** The white left round the picture, in print widths; the foot's is what makes up the shape. */
internal const val BORDER = 0.05f

/** The pegs' picture: how far it reaches above and below the line, and where each peg grips. */
internal const val PEG_TOP = 0.15f
internal const val PEG_FOOT = -0.2f
internal const val PEG_AT = 0.36f

/** Pixels to a print's width the lamp is painted at, and its box. */
private const val LAMP_UNIT = 300f
internal const val LAMP_HALF = 0.7f
internal const val LAMP_HIGH = 1.36f

/** Draws a picture once, off screen. */
internal fun paint(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(w, h)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(w.toFloat(), h.toFloat()), draw,
    )
    return bitmap
}

internal fun scaled(source: ImageBitmap, w: Int, h: Int): ImageBitmap =
    paint(w, h) {
        val by = Size(w / source.width.toFloat(), h / source.height.toFloat())
        withTransform({ scale(by.width, by.height, Offset.Zero) }) {
            drawImage(source, filterQuality = FilterQuality.Medium)
        }
    }

/**
 * A picture at a few sizes, each half the last, [unit] pixels to a print's
 * width at the largest. A print on the far side of the wheel is drawn at a
 * third of the front one's size, and shrunk that far in one go it shimmers as
 * it moves.
 */
internal class MipImage(full: ImageBitmap, private val unit: Float) {
    private val levels = buildList {
        add(full.finished())
        repeat(3) {
            val last = last()
            if (min(last.width, last.height) < 48) return@buildList
            add(scaled(last, (last.width + 1) / 2, (last.height + 1) / 2).finished())
        }
    }

    /** The smallest that is still no smaller than it is drawn, at [scale] pixels to a width. */
    fun at(scale: Float): ImageBitmap {
        var level = 0
        var px = unit / 2f
        while (level < levels.lastIndex && px >= scale * 0.94f) {
            level++
            px /= 2f
        }
        return levels[level]
    }
}

/** What every print has the same: the paper, the wet on it, and the pegs it hangs by. */
internal class SheetArt(ratio: Float) {
    val paper = MipImage(paintPaper(ratio), SHEET_UNIT)
    val gloss = MipImage(paintGloss(ratio), SHEET_UNIT / 2f)
    val pegs = MipImage(paintPegs(), SHEET_UNIT)
}

/** Heavy paper, not quite flat: it has started to curl at the foot and belly between the pegs. */
private fun paintPaper(ratio: Float): ImageBitmap {
    val w = SHEET_UNIT
    val h = SHEET_UNIT / ratio
    return paint(w.roundToInt(), h.roundToInt()) {
        drawRect(Color(0xFFF7F4EC))
        drawRect(
            Brush.verticalGradient(
                0f to Color(0x40303030), 0.045f to Color(0x14303030), 0.16f to Color(0x00303030),
                0.72f to Color(0x00303030), 0.9f to Color(0x24303030), 0.955f to Color(0x10303030), 1f to Color(0x58303030),
            ),
        )
        drawRect(
            Brush.horizontalGradient(
                0f to Color(0x2E303030), 0.14f to Color(0x00303030), 0.5f to Color(0x12FFFFFF),
                0.8f to Color(0x00303030), 1f to Color(0x3C303030),
            ),
        )
        // The pull of each peg, fanning down from where it grips.
        for (side in -1..1 step 2) {
            val x = w * (0.5f + PEG_AT * side)
            for (k in -2..2) {
                val fold = Path().apply {
                    moveTo(x, 0f)
                    quadraticTo(x + k * w * 0.035f, h * 0.08f, x + k * w * 0.085f, h * (0.2f - 0.02f * k * k))
                    quadraticTo(x + k * w * 0.05f + w * 0.012f, h * 0.08f, x + w * 0.008f, 0f)
                    close()
                }
                drawPath(fold, Brush.verticalGradient(listOf(Color(0x24282828), Color(0x00282828)), 0f, h * 0.19f))
            }
        }
        drawRect(Color(0x30554C3C), style = Stroke(2f))
    }
}

/** The light lying across wet paper, in runs. */
private fun paintGloss(ratio: Float): ImageBitmap {
    val w = SHEET_UNIT / 2f
    val h = w / ratio
    return paint(w.roundToInt(), h.roundToInt()) {
        val random = Random(4)
        fun band(x: Float, wide: Float, alpha: Float) {
            val path = Path().apply {
                moveTo(x, 0f)
                cubicTo(x - w * 0.10f, h * 0.35f, x - w * 0.02f, h * 0.6f, x - w * 0.26f, h)
                lineTo(x - w * 0.26f + wide * 0.8f, h)
                cubicTo(x + wide * 0.9f, h * 0.62f, x - w * 0.04f + wide, h * 0.35f, x + wide, 0f)
                close()
            }
            drawPath(
                path,
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = alpha), 0.45f to Color.White.copy(alpha = alpha * 0.35f),
                    0.8f to Color.White.copy(alpha = alpha * 0.8f), 1f to Color.White.copy(alpha = 0f),
                ),
            )
        }
        for (i in 0 until 4) band(w * (0.52f - i * 0.012f), w * (0.22f + i * 0.024f), 0.09f)
        band(w * 0.86f, w * 0.05f, 0.16f)
        // Beads left standing, towards the foot.
        repeat(34) {
            val down = 1f - random.nextFloat() * random.nextFloat() * 0.7f
            val at = Offset(w * (0.06f + 0.88f * random.nextFloat()), h * (down - 0.03f))
            val r = 0.9f + 1.7f * random.nextFloat()
            drawCircle(Color.Black.copy(alpha = 0.16f), r * 1.2f, at + Offset(0.4f, 0.7f))
            drawCircle(Color.White.copy(alpha = 0.75f), r * 0.5f, at - Offset(r * 0.3f, r * 0.35f))
        }
    }
}

/** Two sprung wooden pegs, seen square on. */
private fun paintPegs(): ImageBitmap {
    val u = SHEET_UNIT
    return paint(u.roundToInt(), ((PEG_TOP - PEG_FOOT) * u).roundToInt()) {
        for (side in -1..1 step 2) {
            translate((0.5f + PEG_AT * side) * u, PEG_TOP * u) { peg(u, side) }
        }
    }
}

internal fun DrawScope.peg(u: Float, side: Int) {
    val wide = 0.037f * u
    val top = -0.14f * u
    val foot = 0.155f * u
    // What it throws on the paper.
    drawRoundRect(
        Color(0x38201408), Offset(-wide + 0.010f * u, 0.02f * u), Size(wide * 2f, foot - 0.012f * u), CornerRadius(0.012f * u),
    )
    val body = Path().apply {
        moveTo(-wide * 0.8f, top)
        lineTo(wide * 0.8f, top)
        quadraticTo(wide, top, wide, top + 0.02f * u)
        lineTo(wide, foot - 0.03f * u)
        quadraticTo(wide, foot, wide * 0.55f, foot)
        lineTo(-wide * 0.55f, foot)
        quadraticTo(-wide, foot, -wide, foot - 0.03f * u)
        lineTo(-wide, top + 0.02f * u)
        quadraticTo(-wide, top, -wide * 0.8f, top)
        close()
    }
    drawPath(
        body,
        Brush.horizontalGradient(
            0f to Color(0xFF9C7040), 0.16f to Color(0xFFD9AC72), 0.4f to Color(0xFFF0CD98),
            0.72f to Color(0xFFD3A368), 1f to Color(0xFF80592F), startX = -wide, endX = wide,
        ),
    )
    clipPath(body) {
        val random = Random(side + 7)
        repeat(7) {
            val x = (random.nextFloat() * 2f - 1f) * wide
            drawLine(
                Color(0xFF7A5128), Offset(x, top), Offset(x + (random.nextFloat() - 0.5f) * wide * 0.5f, foot),
                0.6f + random.nextFloat() * 1.2f, alpha = 0.32f,
            )
        }
        // The finger end is cut back, and the jaw end bevelled.
        drawRect(
            Brush.verticalGradient(listOf(Color(0x705A3A18), Color(0x005A3A18)), top, top + 0.07f * u),
            Offset(-wide, top), Size(wide * 2f, 0.07f * u),
        )
        drawLine(Color(0x80FFF2D8), Offset(-wide, foot - 0.032f * u), Offset(wide, foot - 0.032f * u), 1.6f)
        drawRect(Color(0x30402408), Offset(-wide, foot - 0.03f * u), Size(wide * 2f, 0.03f * u))
    }
    // The spring: three turns of wire round the waist, one leg up the face.
    val y = 0.012f * u
    for (k in -1..1) {
        val at = y + k * 0.0125f * u
        drawLine(Color(0xFF34383B), Offset(-wide * 1.16f, at + 1.5f), Offset(wide * 1.16f, at + 1.5f), 0.0115f * u, StrokeCap.Round)
        drawLine(Color(0xFFB9BFC3), Offset(-wide * 1.12f, at), Offset(wide * 1.12f, at), 0.0072f * u, StrokeCap.Round)
        drawLine(Color(0xFFFFFFFF), Offset(-wide * 0.6f, at - 1f), Offset(wide * 0.2f, at - 1f), 1.5f, StrokeCap.Round)
    }
    drawLine(Color(0xFF3B4043), Offset(wide * 0.45f, y), Offset(wide * 0.45f, y - 0.055f * u), 0.009f * u, StrokeCap.Round)
    drawLine(Color(0xFFD0D5D8), Offset(wide * 0.40f, y), Offset(wide * 0.40f, y - 0.055f * u), 0.0045f * u, StrokeCap.Round)
}

// --- the lamp --------------------------------------------------------------------

/** Where the parts of the lamp stand, in print widths up from its box's foot. */
private const val HUB_TOP = 0.30f
private const val GLASS_FOOT = 0.40f
private const val GLASS_TOP = 1.02f
private const val GLASS_HALF = 0.335f

/** Half the glass's width [t] of the way up it: a beehive. */
private fun hive(t: Float): Float {
    val k = if (t < 0.25f) 1f - 0.10f * (1f - t / 0.25f) * (1f - t / 0.25f) else {
        val s = (t - 0.25f) / 0.75f
        kotlin.math.sqrt((1f - s * s * 0.86f).coerceAtLeast(0f))
    }
    return GLASS_HALF * k
}

private const val RIBS = 7

/** The outline of the glass, every rib standing out from it. */
private fun glass(u: Float, cx: Float, foot: Float): Path = Path().apply {
    val steps = RIBS * 8
    for (pass in 0..1) for (i in 0..steps) {
        val t = (if (pass == 0) i else steps - i) / steps.toFloat()
        val rib = 0.016f * kotlin.math.abs(sin(t * RIBS * PI.toFloat()))
        val half = (hive(t) + rib) * u * if (pass == 0) -1f else 1f
        val y = foot - (GLASS_FOOT + (GLASS_TOP - GLASS_FOOT) * t) * u
        if (pass == 0 && i == 0) moveTo(cx + half, y) else lineTo(cx + half, y)
    }
    close()
}

/**
 * The wheel's hub with the lamp standing on it, as it looks in plain light:
 * brass, and dark red glass. It is the same from every side, so one picture
 * that faces the eye does for it.
 */
internal fun paintLamp(): ImageBitmap {
    val u = LAMP_UNIT
    val w = LAMP_HALF * 2f * u
    val h = LAMP_HIGH * u
    val cx = w / 2f
    return paint(w.roundToInt(), h.roundToInt()) {
        fun turned(from: Float, to: Float, low: Float, high: Float, tone: Tone) {
            // A turned piece, [from] its foot [to] its top, as wide as [low] and [high].
            val path = Path().apply {
                moveTo(cx - low * u, h - from * u)
                quadraticTo(cx, h - from * u + low * u * 0.13f, cx + low * u, h - from * u)
                lineTo(cx + high * u, h - to * u)
                quadraticTo(cx, h - to * u - high * u * 0.08f, cx - high * u, h - to * u)
                close()
            }
            val half = kotlin.math.max(low, high) * u
            val stops = Array(tone.size) { (tone.at[it] + 1f) / 2f to tone.colors[it] }
            drawPath(path, Brush.horizontalGradient(*stops, startX = cx - half, endX = cx + half))
            drawPath(path, Color(0x66201004), style = Stroke(1.4f))
        }
        turned(0.02f, 0.07f, 0.16f, 0.27f, BRASS_ROUND)
        turned(0.07f, 0.24f, 0.30f, 0.30f, BRASS_ROUND)
        // A bolt where each spoke is let in, going round out of sight.
        for (i in -4..4) {
            val a = i * 0.36f
            val x = cx + 0.30f * u * sin(a)
            val r = 0.019f * u
            val y = h - 0.155f * u + 0.02f * u * cos(a)
            drawOval(Color(0xFF3E2A0E), Offset(x - r * cos(a), y - r), Size(2f * r * cos(a), 2f * r))
            drawOval(Color(0xFFFFE7B0), Offset(x - r * 0.6f * cos(a), y - r * 0.8f), Size(r * cos(a), r * 0.8f))
        }
        turned(0.24f, HUB_TOP, 0.31f, 0.24f, BRASS_ROUND)
        turned(HUB_TOP, 0.36f, 0.12f, 0.12f, BRASS_ROUND)
        turned(0.35f, 0.42f, 0.30f, 0.345f, BRASS_ROUND)

        val glass = glass(u, cx, h)
        drawPath(
            glass,
            Brush.horizontalGradient(
                0f to Color(0xFF2C0406), 0.2f to Color(0xFF7A0E12), 0.42f to Color(0xFFA91A1C),
                0.7f to Color(0xFF6C0B10), 1f to Color(0xFF230204),
                startX = cx - GLASS_HALF * u, endX = cx + GLASS_HALF * u,
            ),
        )
        clipPath(glass) {
            for (i in 0..RIBS) {
                val y = h - (GLASS_FOOT + (GLASS_TOP - GLASS_FOOT) * i / RIBS) * u
                val half = hive(i / RIBS.toFloat()) * u
                val dip = half * 0.10f
                val groove = Path().apply {
                    moveTo(cx - half * 1.1f, y)
                    quadraticTo(cx, y + dip * 2f, cx + half * 1.1f, y)
                }
                drawPath(groove, Color(0x8A180103), style = Stroke(4f))
                translate(0f, 5f) { drawPath(groove, Color(0x38FF9A8C), style = Stroke(2.4f)) }
            }
            // A window in the glass.
            val sheen = Path().apply {
                moveTo(cx - 0.19f * u, h - 0.52f * u)
                quadraticTo(cx - 0.235f * u, h - 0.72f * u, cx - 0.13f * u, h - 0.9f * u)
                lineTo(cx - 0.075f * u, h - 0.9f * u)
                quadraticTo(cx - 0.165f * u, h - 0.72f * u, cx - 0.13f * u, h - 0.52f * u)
                close()
            }
            drawPath(sheen, Color(0x6EFFD9D2))
        }
        turned(GLASS_TOP - 0.02f, GLASS_TOP + 0.05f, 0.15f, 0.11f, BRASS_ROUND)
        turned(GLASS_TOP + 0.05f, GLASS_TOP + 0.13f, 0.065f, 0.05f, BRASS_ROUND)
    }
}

/** The same glass lit from inside, to be added to the picture once the room has its light. */
internal fun paintLampLit(): ImageBitmap {
    val u = LAMP_UNIT
    val w = LAMP_HALF * 2f * u
    val h = LAMP_HIGH * u
    val cx = w / 2f
    return paint(w.roundToInt(), h.roundToInt()) {
        val glass = glass(u, cx, h)
        val middle = Offset(cx, h - 0.66f * u)
        clipPath(glass) {
            drawRect(
                Brush.radialGradient(
                    0f to Color(0xFFFFE2B8), 0.2f to Color(0xFFFF9A62), 0.45f to Color(0xFFFF4A2A),
                    0.8f to Color(0xFFC81812), 1f to Color(0xFF7C0808), center = middle, radius = 0.42f * u,
                ),
            )
            for (i in 0..RIBS) {
                val y = h - (GLASS_FOOT + (GLASS_TOP - GLASS_FOOT) * i / RIBS) * u
                val half = hive(i / RIBS.toFloat()) * u
                val groove = Path().apply {
                    moveTo(cx - half * 1.1f, y)
                    quadraticTo(cx, y + half * 0.2f, cx + half * 1.1f, y)
                }
                drawPath(groove, Color(0x8C5A0404), style = Stroke(5f))
                translate(0f, 5f) { drawPath(groove, Color(0x66FFC09A), style = Stroke(2.2f)) }
            }
        }
    }
}

private val BRASS_ROUND = Tone(
    -1f to 0xFF4A3010, -0.82f to 0xFF8F6528, -0.5f to 0xFFE9C274, -0.34f to 0xFFFFF1C8,
    -0.16f to 0xFFDDB05E, 0.2f to 0xFFA67630, 0.6f to 0xFF6A4718, 0.85f to 0xFF8D6730, 1f to 0xFF3F280C,
)

// --- the cord --------------------------------------------------------------------

internal const val KNOB_W = 72
internal const val KNOB_H = 132

/** The knob on the end of the cord: turned, and painted to be found in the dark. */
internal fun paintKnob(): ImageBitmap = paint(KNOB_W, KNOB_H) {
    val cx = KNOB_W / 2f
    val body = Path().apply {
        moveTo(cx - 7f, 8f)
        lineTo(cx + 7f, 8f)
        cubicTo(cx + 8f, 34f, cx + 30f, 52f, cx + 30f, 86f)
        cubicTo(cx + 30f, 112f, cx + 16f, 124f, cx, 124f)
        cubicTo(cx - 16f, 124f, cx - 30f, 112f, cx - 30f, 86f)
        cubicTo(cx - 30f, 52f, cx - 8f, 34f, cx - 7f, 8f)
        close()
    }
    drawPath(
        body,
        Brush.horizontalGradient(
            0f to Color(0xFF8E8A66), 0.28f to Color(0xFFF4F0CF), 0.45f to Color(0xFFFFFDEB),
            0.75f to Color(0xFFCFC99D), 1f to Color(0xFF6F6B4C), startX = cx - 30f, endX = cx + 30f,
        ),
    )
    clipPath(body) {
        drawRect(Brush.verticalGradient(listOf(Color(0x00302C18), Color(0x66302C18)), 80f, 126f))
        for (y in listOf(78f, 84f)) {
            val ring = Path().apply { moveTo(cx - 32f, y); quadraticTo(cx, y + 9f, cx + 32f, y) }
            drawPath(ring, Color(0x705A5430), style = Stroke(2f))
        }
    }
    drawRoundRect(Color(0xFF8D6A2E), Offset(cx - 9f, 2f), Size(18f, 12f), CornerRadius(4f))
    drawRoundRect(Color(0xFFF3D68F), Offset(cx - 6f, 4f), Size(5f, 8f), CornerRadius(2f))
}
