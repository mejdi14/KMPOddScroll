package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

internal class CourtyardFountain(private val pool: ImageBitmap, songbirds: ImageBitmap) {
    // The painting, water and perches share a 900 × 600 coordinate system.
    // The near edge of the new step meets the floor at row 580.
    private val poolSize = IntSize(900, 600)
    private val poolBounds = Rect(0f, 0f, 900f, 600f)
    private val distance = hypot(-.66f, .49f)
    private val focal = 900f * distance / .48f
    private val eye = Offset(449.5f, 580f + focal * (2784f - 3154f) / (1410f * distance))
    private val plane = PaintedPlane.study(eye.x, eye.y, focal, atan2(-.66f, .49f))
    private val waterBounds = Rect(196f, 9f, 698f, 360f)
    private val birds = CourtyardBirds(songbirds)
    private val glint = Color(0xFFFFEDD1)
    private val reflectedSky = Color(0xFFBBD8D6)
    private val reflectedStone = Color(0xFF837D65)
    private val rippleStroke = Stroke(width = 1.5f, cap = StrokeCap.Round)
    private val highlights = floatArrayOf(0f, .11f, .28f, .50f, .62f, .86f)

    // Outlets, bends and impacts in the pool painting.
    private class Stream(val lip: Offset, val bend: Offset, val end: Offset, val width: Float) {
        fun point(t: Float): Offset {
            val u = 1f - t
            return lip * (u * u) + bend * (2f * u * t) + end * (t * t)
        }
    }

    private val falls = listOf(
        Stream(Offset(272f, 122f), Offset(250f, 141f), Offset(250f, 307f), 3.6f),
        Stream(Offset(314f, 130f), Offset(288f, 146f), Offset(288f, 336f), 4.2f),
        Stream(Offset(335f, 135f), Offset(325f, 144f), Offset(326f, 290f), 1.9f),
        Stream(Offset(533f, 134f), Offset(554f, 147f), Offset(558f, 345f), 3.7f),
        Stream(Offset(576f, 130f), Offset(596f, 146f), Offset(598f, 291f), 2.6f),
        Stream(Offset(609f, 121f), Offset(636f, 138f), Offset(642f, 307f), 3.6f),
    )
    private val jets = listOf(
        Stream(Offset(444f, 94f), Offset(441f, -79f), Offset(423f, 119f), 2.8f),
        Stream(Offset(446f, 92f), Offset(452f, -71f), Offset(475f, 118f), 3.1f),
        Stream(Offset(444f, 94f), Offset(425f, -24f), Offset(412f, 119f), 2.1f),
    )
    private val rearFalls = listOf(
        Stream(Offset(440f, 137f), Offset(439f, 153f), Offset(439f, 226f), 1.6f),
        Stream(Offset(536f, 180f), Offset(538f, 215f), Offset(539f, 258f), 1.5f),
    )

    fun draw(scope: DrawScope, camera: PaintedRoomCamera, seconds: Double) {
        plane.project(camera)
        val seeWater = plane.visible(waterBounds, scope.size)
        val seeBirds = plane.visible(CourtyardBirds.bounds, scope.size)
        val seePool = plane.visible(poolBounds, scope.size)
        if (!seePool && !seeBirds) return
        scope.withTransform({ transform(plane.matrix) }) {
            if (seePool) drawImage(pool, dstSize = poolSize)
            if (seeWater) {
                for ((index, stream) in falls.withIndex()) {
                    val time = seconds * (1.10 + .047 * index) + .37 * index
                    drawRipples(stream.end, time, stream.width)
                    drawCurrent(stream, time)
                }
                for ((index, stream) in rearFalls.withIndex()) drawCurrent(stream, seconds * 1.35 + .3 * index)
                for ((index, jet) in jets.withIndex()) drawCurrent(jet, seconds * 1.62 + .4 * index)
            }
            if (seeBirds) birds.draw(this, seconds)
        }
    }

    // Coordinates in the packed wall layer, from the brass outlet to the
    // splash. Draw inside its existing projection so the water tracks the tap.
    private val wallStream = Stream(Offset(725f, 1039f), Offset(718f, 1117f), Offset(716f, 1241f), 9f)

    fun drawWallFountainDetails(scope: DrawScope, seconds: Double) = with(scope) {
        drawCurrent(wallStream, seconds * 1.65)
        drawRipples(wallStream.end, seconds * 1.2, wallStream.width)
        birds.drawWallPerch(this, seconds)
    }

    private fun DrawScope.drawCurrent(stream: Stream, time: Double) {
        for (i in highlights.indices) {
            val t = ((time + highlights[i]) % 1.0).toFloat()
            val alpha = smoothstep(0f, .09f, t) * (1f - smoothstep(.92f, 1f, t))
            val start = stream.point(t)
            val end = stream.point((t + .025f + .019f * (i % 3)).coerceAtMost(1f))
            drawLine(reflectedSky, start, end, strokeWidth = stream.width, cap = StrokeCap.Round, alpha = .65f * alpha)
            drawLine(glint, start, (start + end) * .5f, strokeWidth = stream.width * .48f, cap = StrokeCap.Round, alpha = .94f * alpha)
        }
    }

    private fun DrawScope.drawRipples(impact: Offset, time: Double, width: Float) {
        for (i in 0..1) {
            val t = ((time * .67 + i * .5) % 1.0).toFloat()
            val radius = (6f + 9f * width) * t + 2f
            val topLeft = impact - Offset(radius, radius * .22f)
            val size = Size(radius * 2f, radius * .44f)
            val alpha = smoothstep(0f, .18f, t) * (1f - t)
            drawArc(reflectedStone, 18f, 126f, false, topLeft, size, alpha = alpha * .8f, style = rippleStroke)
            drawArc(glint, 162f, 158f, false, topLeft, size, alpha = alpha, style = rippleStroke)
        }
        for (i in 0..2) {
            val t = ((time * 2.4 + i / 3.0) % 1.0).toFloat()
            val spray = impact + Offset((i - 1) * width * 1.8f * t, -width * 2.3f * sin(t * PI.toFloat()))
            drawCircle(glint, width * .42f, spray, alpha = .75f * (1f - t))
        }
    }
}
