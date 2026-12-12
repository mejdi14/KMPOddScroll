package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toRect
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The robe is at wall resolution, the moving arm at twice that. The smoke sits to their right. */
internal class CourtyardSultan(private val atlas: ImageBitmap) {
    // The lips sit 4 pixels in and 111 down in every frame on the Galata wall.
    private val smoke = IntRect(IntOffset(321, 141), IntSize(144, 128))
    private val smokeBounds = smoke.toRect()
    private val smokePaint = Paint()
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

        // The robe also covers the original resting arm and restores the knee beneath it.
        drawImage(atlas, IntOffset.Zero, IntSize(320, 192), IntOffset(236, 232), IntSize(320, 192),
            filterQuality = FilterQuality.Medium)
        drawHose(wrist + (ferrule - cuff).rotateBy(grip), lower)
        // The fingers and stem stay rigid together. Only the brocade bends at the cuff.
        sleeve.draw(this) { i, _ ->
            val v = fromCuff[i]
            wrist + lerp(v.rotateBy(grip), v.rotateBy(forearm), weights[i])
        }
        exhale(time - 1.15f)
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

    private fun DrawScope.exhale(age: Float) {
        // The 12 × 8 sheet holds one breath at 24 fps. Interpolate at the display's refresh rate.
        val frame = age * 24f
        if (frame <= 0f || frame >= 95f) return
        val first = frame.toInt()
        val mix = frame - first
        // Sum the two translucent frames in isolation so the smoke doesn't pulse at the midpoint.
        drawIntoCanvas { canvas ->
            canvas.saveLayer(smokeBounds, smokePaint)
            smokeFrame(first, 1f - mix)
            smokeFrame(first + 1, mix)
            canvas.restore()
        }
    }

    private fun DrawScope.smokeFrame(index: Int, alpha: Float) {
        val source = IntOffset(320 + index % 12 * 96, index / 12 * 96)
        drawImage(atlas, source, IntSize(96, 96), smoke.topLeft, smoke.size,
            alpha = alpha, blendMode = BlendMode.Plus, filterQuality = FilterQuality.Medium)
    }
}
