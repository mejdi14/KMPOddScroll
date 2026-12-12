package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The painted layers are packed at twice the resolution of the Galata wall. */
internal class CourtyardSultan(private val atlas: ImageBitmap) {
    private val lips = Offset(325.5f, 252.5f)
    private val cuff = Offset(372f, 274f)
    private val ferrule = Offset(379.5f, 269.5f)
    private val sleeve = PaintedMesh(atlas, 0, 0, 8, IntRect(0, 192, 160, 352))
    private val fromCuff = sleeve.points.map { Offset(320f, 240f) + it * .5f - cuff }
    private val weights = fromCuff.map { smoothstep(0f, 15f, it.y) }
    private val hose = Path()
    private val edge = Stroke(4f)
    private val leather = Stroke(2.7f)
    private val highlight = Stroke(1.2f)
    private val glint = Brush.verticalGradient(
        listOf(Color(0x99E8AB68), Color(0x6EC98553), Color(0x30D39861)), 266f, 424f,
    )

    fun draw(scope: DrawScope, seconds: Double) = with(scope) {
        // The courtyard clock stays at zero with the mouthpiece against the lips.
        val time = (seconds % 6.6).toFloat()
        val lower = smoothstep(.45f, 1.8f, time) - smoothstep(4.65f, 6.15f, time)
        val arc = sin(PI.toFloat() * lower)
        val wrist = cuff + Offset(25.5f, 6f) * lower + Offset(2f, -2f) * arc
        val grip = Offset(cos(-.27f * lower), sin(-.27f * lower))
        val forearm = Offset(cos(.51f * lower), sin(.51f * lower))

        // Restore the knee and the wall behind the original resting arm.
        drawImage(atlas, IntOffset.Zero, IntSize(320, 192), IntOffset(330, 240), IntSize(160, 96),
            filterQuality = FilterQuality.Medium)
        drawHose(wrist + (ferrule - cuff).rotateBy(grip), lower)
        // The fingers and stem stay rigid together. Only the brocade bends at the cuff.
        sleeve.draw(this) { i, _ ->
            val v = fromCuff[i]
            wrist + lerp(v.rotateBy(grip), v.rotateBy(forearm), weights[i])
        }
        exhale(time - 1.15f, 1f, 4f)
        exhale(time - 1.48f, .72f, -9f)
    }

    private fun Offset.rotateBy(axis: Offset) =
        Offset(x * axis.x - y * axis.y, x * axis.y + y * axis.x)

    private fun DrawScope.drawHose(start: Offset, lower: Float) {
        // Let the slack fall toward the rug while the painted brass coupling stays put.
        hose.rewind()
        hose.moveTo(start.x, start.y)
        hose.cubicTo(start.x + 36f, start.y + 14f - 10f * lower,
            407f - 16f * lower, 359f, 437f, 399f + 6f * lower)
        hose.cubicTo(462f + 13f * lower, 432f + 7f * lower, 522f, 430f, 569f, 419.5f)
        drawPath(hose, Color(0x7E361A10), style = edge)
        drawPath(hose, Color(0xF57C3922), style = leather)
        drawPath(hose, glint, style = highlight)
    }

    private fun DrawScope.exhale(age: Float, strength: Float, tilt: Float) {
        if (age <= 0f || age >= 3.6f) return
        val t = age / 3.6f
        val opacity = smoothstep(0f, .12f, t) * (1f - smoothstep(.24f, 1f, t))
        // The thin tail stays at his lips during the breath, then lifts away with the plume.
        val lift = smoothstep(.25f, 1f, t)
        val tail = lips + Offset(68f * strength, -82f) * lift
        val spread = (1f - (1f - t) * (1f - t) * (1f - t)) * strength
        withTransform({
            translate(tail.x, tail.y)
            rotate(tilt + 7f * sin(5f * t), Offset.Zero)
            scale((8f + 88f * spread) / 144f, (4f + 104f * t + 14f * spread) / 134f, Offset.Zero)
        }) {
            drawImage(atlas, IntOffset(160, 192), IntSize(160, 160), IntOffset(-6, -143), IntSize(160, 160),
                alpha = .54f * opacity * strength, filterQuality = FilterQuality.Medium)
        }
    }
}
