package io.github.mejdi14.oddscroll.darkroom

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Design coordinates of the two lighting studies. The track is seen from below.
internal const val STAGE_W = 1328f
internal const val STAGE_H = 1184f
internal const val TRACK_X = 657f
internal const val TRACK_Y = 310f
internal const val TRACK_R = 570f
internal const val TRACK_RISE = 102f
// Extra length above the rail so the supports reach the ceiling in the wider framing.
internal const val POST_EXTENSION = 72

/** Blank, developed and fogged sheets share one outline, including the wooden pegs. */
internal fun archivePrint(photo: ImageBitmap? = null, fogged: Boolean = false): MipImage {
    val paper = paint(360, 552) {
        val stock = if (fogged) Color(0xFF1E1916) else Color(0xFFFFF8E9)
        drawRect(stock, Offset(0f, 72f), Size(360f, 480f))
        if (photo != null) {
            drawImage(photo, dstOffset = IntOffset(14, 86),
                dstSize = IntSize(332, 452), filterQuality = FilterQuality.Low)
        } else if (!fogged) {
            // Fine registration marks on the fresh paper fade with the exposure.
            for (x in 22..338 step 316) for (y in 96..528 step 432) {
                val corner = Offset(x.toFloat(), y.toFloat())
                val ink = Color(0x90470400)
                drawLine(ink, corner, corner + Offset(if (x < 180) 20f else -20f, 0f), 1.8f)
                drawLine(ink, corner, corner + Offset(0f, if (y < 312) 20f else -20f), 1.8f)
            }
        }
        drawRect(
            Brush.linearGradient(listOf(Color(0x160F0800), Color(0x09FFEDCE), Color(0x180D0500)),
                Offset(0f, 72f), Offset(360f, 552f)),
            Offset(0f, 72f), Size(360f, 480f),
        )
        drawRect(Color(0x38503B27), Offset(0f, 72f), Size(360f, 480f), style = Stroke(1.5f))
        for (side in -1..1 step 2) {
            withTransform({
                translate(180f + side * 150f, 54f)
                rotate(side * 5.5f, Offset.Zero)
            }) { peg(308f, side) }
        }
    }
    return MipImage(paper, 360f)
}

/** A seamless studio and the soft shadow of the fixed track. Only the paper shadows move. */
internal fun archiveBackdrop(day: Boolean, zoom: Float): ImageBitmap = paint(664, 592) {
    drawRect(Brush.radialGradient(
        if (day) listOf(Color(0xFFFFFDF7), Color(0xFFFFF9F1), Color(0xFFFAEDE1))
        else listOf(Color(0xFF61141C), Color(0xFF36171B), Color(0xFF100F12)),
        Offset(332f, 322f), 410f,
    ))
    val floor = if (day) Color(0xFFFAEFE3) else Color(0xFF241E20)
    drawRect(Brush.verticalGradient(listOf(floor.copy(alpha = 0f), floor), 404f, 590f))
    withTransform({
        translate(332f, 296f + (519f - 296f) * zoom)
        scale(311f * zoom, 43f * zoom, Offset.Zero)
    }) {
        val tint = if (day) Color(0xFF694A33) else Color.Black
        drawCircle(Brush.radialGradient(
            0.62f to tint.copy(alpha = 0f), 0.83f to tint.copy(alpha = 0.045f),
            0.91f to tint.copy(alpha = if (day) 0.17f else 0.29f), 1f to tint.copy(alpha = 0f),
            center = Offset.Zero, radius = 1f,
        ), 1f, Offset.Zero)
    }
}.finished()

// The lower lip runs along the same ellipse as the ties. Its front wall is taller than the back.
private fun railEdge(angle: Float, level: Float): Offset {
    val near = (1f + cos(angle)) * 0.5f
    val radius = TRACK_R + level * 14f
    return Offset(TRACK_X + radius * sin(angle),
        TRACK_Y - TRACK_RISE * cos(angle) - level * (17f + 32f * near))
}

private fun DrawScope.band(front: Boolean, bottom: Float, top: Float, metal: Brush) {
    val start = if (front) -0.5f else 0.5f
    val path = Path()
    for (i in 0..144) {
        val point = railEdge((start + i / 144f) * PI.toFloat(), bottom)
        if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    for (i in 144 downTo 0) {
        val point = railEdge((start + i / 144f) * PI.toFloat(), top)
        path.lineTo(point.x, point.y)
    }
    path.close()
    drawPath(path, metal)
}

/** Paint each finish only once. The overhead posts and brushed highlights stay fixed as the rail turns. */
internal fun archiveTrack(day: Boolean): ImageBitmap = paint(1328, 426 + POST_EXTENSION) {
    translate(top = POST_EXTENSION.toFloat()) { drawTrack(day) }
}.finished()

private fun DrawScope.drawTrack(day: Boolean) {
    val post = listOf(Color(0xFF262124), Color(0xFFCFC5BB), Color.White, Color(0xFF665A53), Color(0xFF241D20))
    for (x in floatArrayOf(212f, 668f, 1115f)) {
        val y = if (x == 668f) 161f else 218f
        drawRect(Brush.horizontalGradient(post, x - 5f, x + 5f),
            Offset(x - 5f, -POST_EXTENSION.toFloat()), Size(10f, y + POST_EXTENSION))
        drawRect(Brush.horizontalGradient(post, x - 8f, x + 8f), Offset(x - 8f, y - 10f), Size(16f, 14f))
    }
    val dark = if (day) Color(0xFF675E56) else Color(0xFF0D0A0C)
    val mid = if (day) Color(0xFFBCB4AD) else Color(0xFF413A3E)
    val highlight = if (day) Color(0xFFFFFBF7) else Color(0xFFBBB3B1)
    val steel = Brush.horizontalGradient(
        0f to dark, 0.038f to mid, 0.09f to dark, 0.16f to highlight,
        0.205f to mid, 0.29f to dark, 0.4f to mid, 0.47f to highlight,
        0.51f to mid, 0.62f to dark, 0.74f to mid, 0.84f to highlight,
        0.88f to mid, 0.955f to dark, 0.98f to mid, 1f to dark,
        startX = 71f, endX = 1243f,
    )
    val lip = Brush.horizontalGradient(listOf(dark, mid, dark, mid, dark))
    val edge = Brush.horizontalGradient(listOf(mid, highlight, mid, highlight, mid))
    for (front in listOf(false, true)) {
        band(front, 0f, 1f, steel)
        band(front, 0.958f, 1f, edge)
        band(front, 0f, if (front) 0.26f else 0.12f, lip)
        // Hairline reflections along the grain of the rolled steel.
        for (i in 12..38 step 2) {
            val y = i / 40f
            band(front, y, y + 0.014f, Brush.horizontalGradient(
                listOf(Color(0x06000000), Color(0x19FFFFFF), Color(0x0C000000), Color(0x13FFFFFF))))
        }
    }
    val origin = Offset(TRACK_X - TRACK_R, TRACK_Y - TRACK_RISE)
    val extent = Size(2f * TRACK_R, 2f * TRACK_RISE)
    if (!day) {
        drawOval(Color(0x19FF100C), origin, extent, style = Stroke(11f))
        drawOval(Color(0x48FF0707), origin, extent, style = Stroke(5f))
    }
    drawOval(if (day) Color(0xFF625147) else Color(0xFFFF1722), origin, extent, style = Stroke(2.4f))
}
