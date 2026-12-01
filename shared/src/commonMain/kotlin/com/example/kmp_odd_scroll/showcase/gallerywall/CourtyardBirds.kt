package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val drinkPerch = Offset(134f, 329f)
private val upperPerch = Offset(318f, 115f)
private val lowerPerch = Offset(736f, 341f)
private const val LEG_SECONDS = 6.1
private const val TAKEOFF = 4.18f
private val legs = floatArrayOf(-7f, 6f)

internal class CourtyardBirds(private val atlas: ImageBitmap) {
    companion object {
        // Fountain study pixels, including the wings above the jet and the toes on the near rim.
        val bounds = Rect(43f, -250f, 825f, 356f)
    }

    private val wing = PaintedMesh(atlas, 0, 0, spacing = 32, source = IntRect(280, 236, 524, 500))
    private val neck = PaintedMesh(atlas, 0, 0, spacing = 24, source = IntRect(340, 0, 490, 200))
    private val rippleStroke = Stroke(width = 1.3f)
    private val waterLight = Color(0xFFD9D6B6)
    private val toeColor = Color(0xFF985F51)
    private val footShadow = Color(0xFF483D36)

    fun draw(scope: DrawScope, seconds: Double) = with(scope) {
        drawVisitor(seconds)
        // The feet stay planted. The bill stays in the water for several throat pulses per drink.
        val sip = (seconds % 8.7).toFloat()
        val dip = smoothstep(1.7f, 2.45f, sip) * (1f - smoothstep(3.83f, 4.56f, sip))
        val drinking = smoothstep(2.40f, 2.56f, sip) * (1f - smoothstep(3.8f, 4f, sip))
        if (drinking > 0f) {
            val t = ((sip - 2.4f) * 1.7f) % 1f
            val radius = 3f + 12f * t
            val contact = drinkPerch + Offset(63f, 2f)
            drawOval(waterLight, contact - Offset(radius, radius * .22f), Size(radius * 2f, radius * .44f),
                alpha = .65f * drinking * (1f - t), style = rippleStroke)
        }
        shadow(drinkPerch, 1f)
        withTransform({ translate(drinkPerch.x, drinkPerch.y) }) {
            drawProfile(dip = dip, nod = drinking * sin(sip * 12f) * 1.2f)
        }
    }

    private fun DrawScope.drawVisitor(seconds: Double) {
        // A leg begins at touchdown. The pigeon folds its wings, turns on the stone and pauses before leaving.
        val cycle = (seconds + 1.9) % (2 * LEG_SECONDS)
        val uphill = cycle < LEG_SECONDS
        val time = (cycle % LEG_SECONDS).toFloat()
        val from = if (uphill) lowerPerch else upperPerch
        val to = if (uphill) upperPerch else lowerPerch
        val t = ((time - TAKEOFF) / (LEG_SECONDS.toFloat() - TAKEOFF)).coerceIn(0f, 1f)
        val along = smoothstep(0f, 1f, t)
        val height = if (uphill) 230f else 203f
        val arc = 4f * t * (1f - t)
        val feet = lerp(from, to, along) - Offset(0f, height * arc)
        val reach = smoothstep(0f, .20f, t) * (1f - smoothstep(.78f, 1f, t))
        val open = 1f - smoothstep(.02f, .32f, time) + smoothstep(TAKEOFF - .20f, TAKEOFF + .12f, time)
        val crouch = 4.2f * smoothstep(0f, .08f, time) * (1f - smoothstep(.08f, .33f, time)) +
            5f * smoothstep(TAKEOFF - .43f, TAKEOFF - .15f, time) * (1f - smoothstep(TAKEOFF - .15f, TAKEOFF, time))
        val turn = smoothstep(1.05f, 1.84f, time)
        val facing = cos(PI * turn).toFloat() * if (uphill) 1f else -1f
        val front = 1f - smoothstep(.12f, .80f, abs(facing))
        val scale = if (uphill) 1f - .14f * along else .86f + .14f * along
        val verticalSpeed = (to.y - from.y) * 6f * t * (1f - t) - height * (4f - 8f * t)
        val pitch = atan2(verticalSpeed, abs(to.x - from.x) * 6f * t * (1f - t))
            .coerceIn(-.35f, .29f) * (180f / PI.toFloat()) * reach - 11f * smoothstep(.64f, .88f, t) * (1f - t)

        shadow(from, 1f - smoothstep(0f, .14f, t))
        shadow(to, smoothstep(.86f, 1f, t))
        withTransform({
            translate(feet.x, feet.y)
            scale(scale, scale, Offset.Zero)
        }) {
            if (front < 1f) withTransform({
                scale((if (facing < 0f) -1f else 1f) * (.44f + .56f * abs(facing)), 1f, Offset.Zero)
            }) {
                drawProfile(open = open, air = reach, pitch = pitch, crouch = crouch, beat = seconds * 2.0 * PI * 4.1,
                    alpha = 1f - front)
            }
            if (front > 0f) sprite(PigeonPart.Front, -26, -87, 52, 88, front)
        }
    }

    private fun DrawScope.drawProfile(
        dip: Float = 0f, nod: Float = 0f, open: Float = 0f, air: Float = 0f,
        pitch: Float = 0f, crouch: Float = 0f, beat: Double = 0.0, alpha: Float = 1f,
    ) {
        // Feet are registered to the ledge. The hips settle on landing and the legs trail in flight.
        for (x in legs) {
            val ankle = Offset(x - air * 13f, -1.5f - air * 11f)
            drawLine(toeColor, Offset(x + 2.5f, -17f + crouch), ankle, 2.5f, StrokeCap.Round, alpha = alpha)
            drawLine(toeColor, ankle, ankle + Offset(8f - 7f * air, 1f + air * 2f), 1.9f, StrokeCap.Round, alpha = alpha)
            drawLine(toeColor, ankle, ankle + Offset(-4.5f, 1.6f), 1.5f, StrokeCap.Round, alpha = alpha)
        }
        withTransform({
            translate(0f, crouch)
            rotate(pitch + 18f * dip, Offset(0f, -18f))
        }) {
            if (open > 0f) drawWing(open, beat, far = true, alpha = alpha)
            withTransform({
                translate(19f + 6f * dip + 9f * air, -41f + 8f * dip + nod + 4f * air)
                rotate(92f * dip + 63f * air, Offset.Zero)
            }) {
                // Bend below the skull so the bill meets the water and the flying bird looks ahead.
                val angle = (-35f * dip - 42f * air) * (PI.toFloat() / 180f)
                val c = cos(angle)
                val s = sin(angle)
                neck.draw(this, alpha) { _, pixel ->
                    val p = Offset(-18f + pixel.x * (38f / 150f), -48f + pixel.y * (52f / 200f))
                    val joint = Offset(2f, -31f)
                    val d = p - joint
                    lerp(p, joint + Offset(c * d.x - s * d.y, s * d.x + c * d.y), 1f - smoothstep(-32f, -14f, p.y))
                }
            }
            sprite(PigeonPart.Body, -72, -61, 108, 54, alpha)
            if (open < 1f) withTransform({ rotate(18f, Offset(13f, -49f)) }) {
                sprite(PigeonPart.Folded, -51, -59, 76, 53, alpha * (1f - open))
            }
            if (open > 0f) drawWing(open, beat, far = false, alpha = alpha)
        }
    }

    private fun DrawScope.drawWing(open: Float, beat: Double, far: Boolean, alpha: Float) {
        val stroke = sin(beat).toFloat()
        val tipStroke = sin(beat - .74).toFloat()
        val recovery = (.5f + .5f * cos(beat).toFloat())
        val sweep = (if (far) -.06f else .43f) + .30f * recovery
        val elevation = if (far) .20f else -.12f
        // Span follows the feather shafts from shoulder to tip. The outer primaries lag the wrist on recovery.
        wing.draw(this, alpha * open) { _, pixel ->
            val x = (pixel.x - 219f) * .41f
            val y = (pixel.y - 218f) * .41f
            val span = -.61f * x - .79f * y
            val chord = .79f * x - .61f * y
            val outer = (span - 39f).coerceAtLeast(0f)
            val folded = Offset(-.66f * span + .52f * chord, .20f * span + .28f * chord)
            val spread = Offset(chord - span * sweep,
                -span * elevation - .81f * ((span - outer) * stroke + outer * tipStroke) + .15f * chord)
            Offset(12f, -47f) + lerp(folded, spread, open)
        }
    }

    private fun DrawScope.shadow(feet: Offset, alpha: Float) {
        if (alpha > 0f) drawOval(footShadow, feet - Offset(18f, 2.6f), Size(35f, 5f), alpha = .28f * alpha)
    }

    private fun DrawScope.sprite(part: PigeonPart, x: Int, y: Int, w: Int, h: Int, alpha: Float) {
        drawImage(atlas, part.offset, part.size, IntOffset(x, y), IntSize(w, h),
            alpha = alpha, filterQuality = FilterQuality.Medium)
    }
}

// Rigid pieces of the painted atlas. The neck and spread wing use meshes.
private enum class PigeonPart(x: Int, y: Int, w: Int, h: Int) {
    Body(0, 0, 334, 172), Front(500, 0, 142, 232), Folded(0, 236, 252, 188);
    val offset = IntOffset(x, y)
    val size = IntSize(w, h)
}
