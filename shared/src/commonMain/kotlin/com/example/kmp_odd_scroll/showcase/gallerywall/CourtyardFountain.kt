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
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

internal class CourtyardFountain(songbirds: ImageBitmap) {
    // Same eye-facing 900 × 600 study and floor contact as CourtyardFurnishing in build_room_cubes.py.
    private val distance = hypot(-.66f, .49f)
    private val focal = 900f * distance / .48f
    private val eye = Offset(449.5f, .93f * 599f + focal * (2784f - 3154f) / (1410f * distance))
    private val plane = PaintedPlane.study(eye.x, eye.y, focal, atan2(-.66f, .49f))
    private val waterBounds = Rect(196f, 9f, 698f, 355f)
    private val birds = CourtyardBirds(songbirds)
    private val glint = Color(0xFFFFEDD1)
    private val reflectedSky = Color(0xFFBBD8D6)
    private val reflectedStone = Color(0xFF837D65)
    private val rippleStroke = Stroke(width = 1.5f, cap = StrokeCap.Round)
    private val highlights = floatArrayOf(0f, .11f, .28f, .50f, .62f, .86f)

    // Outlets, bends and impacts in the original fountain paint.
    private class Stream(val lip: Offset, val bend: Offset, val end: Offset, val width: Float) {
        fun point(t: Float): Offset {
            val u = 1f - t
            return lip * (u * u) + bend * (2f * u * t) + end * (t * t)
        }
    }

    private val falls = listOf(
        Stream(Offset(280f, 120f), Offset(259f, 138f), Offset(256f, 301f), 3.6f),
        Stream(Offset(318f, 126f), Offset(297f, 129f), Offset(292f, 326f), 4.2f),
        Stream(Offset(339f, 128f), Offset(334f, 138f), Offset(329f, 287f), 1.9f),
        Stream(Offset(534f, 129f), Offset(548f, 135f), Offset(556f, 338f), 3.7f),
        Stream(Offset(604f, 118f), Offset(627f, 131f), Offset(635f, 300f), 3.6f),
    )
    private val jets = listOf(
        Stream(Offset(444f, 94f), Offset(441f, -54f), Offset(423f, 115f), 2.8f),
        Stream(Offset(446f, 92f), Offset(452f, -47f), Offset(465f, 115f), 3.1f),
    )
    // These spillways disappear against the carved stem and the back edge of the lower bowl.
    private val rearFalls = listOf(
        Stream(Offset(440f, 130f), Offset(437f, 142f), Offset(438f, 205f), 1.6f),
        Stream(Offset(576f, 127f), Offset(582f, 143f), Offset(593f, 241f), 2.4f),
    )

    fun draw(scope: DrawScope, camera: PaintedRoomCamera, seconds: Double) {
        plane.project(camera)
        val seeWater = plane.visible(waterBounds, scope.size)
        val seeBirds = plane.visible(CourtyardBirds.bounds, scope.size)
        if (!seeWater && !seeBirds) return
        scope.withTransform({ transform(plane.matrix) }) {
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
