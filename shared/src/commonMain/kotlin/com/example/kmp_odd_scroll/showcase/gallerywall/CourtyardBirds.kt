package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.sin

private val drinkPerch = Offset(103f, 291f)
private val upperPerch = Offset(318f, 128f)
private val lowerPerch = Offset(736f, 349f)
// In the separate wall fountain artwork, on the right lip of the shell.
private val wallPerch = Offset(890f, 1261f)
private const val LEG_SECONDS = 6.1
private const val TAKEOFF = 4.85f

// Row order in musicians_songbirds.
private enum class Pose {
    Perched, Lean, Bend, Sip,
    Profile, Turning, Front, Crouched,
    Raised, HalfRaised, Extended, Downstroke,
    RoseRest, RoseLift, RoseCall, RoseLookDown,
}

internal class CourtyardBirds(private val atlas: ImageBitmap) {
    companion object {
        val bounds = Rect(35f, -160f, 800f, 370f)
    }

    private val rippleStroke = Stroke(width = 1.1f)
    private val waterLight = Color(0xFFD9D6B6)
    private val footShadow = Color(0xFF483D36)

    fun draw(scope: DrawScope, seconds: Double) = with(scope) {
        drawVisitor(seconds)
        val sip = (seconds % 8.7).toFloat()
        val pose = when {
            sip < 1.8f || sip >= 3.47f -> Pose.Perched
            sip < 1.89f || sip >= 3.36f -> Pose.Lean
            sip < 1.99f || sip >= 3.24f -> Pose.Bend
            else -> Pose.Sip
        }
        if (sip in 1.99f..3.39f) {
            val t = (sip - 1.99f) / 1.4f
            val radius = 2f + 10f * t
            val contact = drinkPerch + Offset(18f, 3f)
            drawOval(waterLight, contact - Offset(radius, radius * .22f), Size(radius * 2f, radius * .44f),
                alpha = .65f * (1f - t), style = rippleStroke)
        }
        shadow(drinkPerch, 1f)
        bird(pose, drinkPerch, 1f, 1f)
    }

    fun drawWallPerch(scope: DrawScope, seconds: Double) = with(scope) {
        // Two short calls, then a glance into the basin. All four poses share the same footing.
        val time = seconds % 7.4
        val pose = when {
            time in 1.32..1.51 || time in 1.65..1.93 -> Pose.RoseCall
            time in 1.20..2.06 -> Pose.RoseLift
            time in 4.25..5.18 -> Pose.RoseLookDown
            else -> Pose.RoseRest
        }
        shadow(wallPerch, 1f)
        bird(pose, wallPerch, 1f, 1f)
    }

    private fun DrawScope.drawVisitor(seconds: Double) {
        val cycle = (seconds + 1.9) % (2 * LEG_SECONDS)
        val uphill = cycle < LEG_SECONDS
        val time = (cycle % LEG_SECONDS).toFloat()
        val from = if (uphill) lowerPerch else upperPerch
        val to = if (uphill) upperPerch else lowerPerch
        val direction = if (uphill) -1f else 1f
        val depth = if (uphill) 1f else .86f
        if (time < TAKEOFF) {
            // Turn through a painted front view in a little hop, keeping the body full width.
            val turn = ((time - 1.42f) / .28f).coerceIn(0f, 1f)
            val lift = 8f * sin(PI * turn).toFloat()
            val pose = when {
                time < .10f || time > TAKEOFF - .11f -> Pose.Crouched
                turn in 0.35f..0.65f -> Pose.Front
                turn in 0.12f..0.88f -> Pose.Turning
                else -> Pose.Profile
            }
            shadow(from, 1f - lift / 12f)
            bird(pose, from - Offset(0f, lift), if (turn < .5f) -direction else direction, depth)
            return
        }

        val t = (time - TAKEOFF) / (LEG_SECONDS.toFloat() - TAKEOFF)
        val along = smoothstep(0f, 1f, t)
        val height = if (uphill) 155f else 136f
        val arc = 4f * t * (1f - t)
        // Pause the stroke with wings extended on the descent, then flap to brake.
        val glide = (t - .55f).coerceIn(0f, .20f)
        val beat = ((t - glide) * 8f) % 1f
        val pose = when {
            beat < .15f || beat >= .90f -> Pose.Raised
            beat < .30f || beat >= .76f -> Pose.HalfRaised
            beat < .44f || beat >= .61f -> Pose.Extended
            else -> Pose.Downstroke
        }
        val bob = 2f * sin(2 * PI * beat).toFloat() * arc
        val feet = lerp(from, to, along) - Offset(0f, height * arc + bob)
        val pitch = -22f + 40f * along - 32f * smoothstep(.82f, 1f, t)
        shadow(from, 1f - smoothstep(0f, .10f, t))
        shadow(to, smoothstep(.90f, 1f, t))
        bird(pose, feet, direction, depth + direction * .14f * along, pitch)
    }

    private fun DrawScope.shadow(feet: Offset, alpha: Float) {
        if (alpha > 0f) drawOval(footShadow, feet - Offset(10f, 1.5f), Size(20f, 3f), alpha = .28f * alpha)
    }

    // Each square contains a complete bird. Toes share a baseline and flight poses
    // share an eye position so the body stays steady throughout the wingbeat.
    private fun DrawScope.bird(pose: Pose, feet: Offset, direction: Float, depth: Float, pitch: Float = 0f) {
        val cell = atlas.width / 4
        withTransform({
            translate(feet.x, feet.y)
            scale(direction * depth, depth, Offset.Zero)
            rotate(pitch, Offset(0f, -24f))
        }) {
            drawImage(atlas, IntOffset(pose.ordinal % 4 * cell, pose.ordinal / 4 * cell), IntSize(cell, cell),
                IntOffset(-48, -72), IntSize(96, 96), filterQuality = FilterQuality.Medium)
        }
    }
}
