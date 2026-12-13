package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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

// Gold has a large green-minus-blue gap, unlike the teal upholstery and crimson robe.
// Use that gap to bring the gold cushions toward the lute player's cream brocade.
// The wall and moving sleeve share this filter so the cuff stays matched.
internal val galataPalette = run {
    val brocade = ColorMatrix(floatArrayOf(
        1f, -.12f, .12f, 0f, 0f,
        0f, 1.21f, -.16f, 0f, 0f,
        0f, .62f, .42f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))
    val saturation = ColorMatrix().apply { setToSaturation(1.2f) }
    saturation *= brocade
    ColorFilter.colorMatrix(saturation)
}

/** The robe is part of the Galata wall. The atlas holds the moving arm and a sheet of smoke. */
internal class CourtyardSultan(private val atlas: ImageBitmap) {
    // Both the mouthpiece and the first puff start at (715, 557) on the wall.
    private val smoke = IntRect(IntOffset(706, 312), IntSize(318, 282))
    private val smokeBounds = smoke.toRect()
    private val smokePaint = Paint()
    private val cuff = Offset(822f, 610f)
    private val ferrule = Offset(836f, 595f)
    private val sleeve = PaintedMesh(atlas, 0, 0, 16, IntRect(0, 0, 320, 320), colorFilter = galataPalette)
    private val fromCuff = sleeve.points.map { Offset(704f, 534f) + it * (180f / 320f) - cuff }
    private val weights = fromCuff.map { smoothstep(0f, 33f, it.y) }
    private val hose = Path()
    private val edge = Stroke(9f)
    private val leather = Stroke(6f)
    private val highlight = Stroke(2.5f)
    private val glint = Brush.verticalGradient(
        listOf(Color(0x99E8AB68), Color(0x6EC98553), Color(0x30D39861)), 590f, 948f,
    )

    fun draw(scope: DrawScope, seconds: Double, carpetScale: Float) = with(scope) {
        // The courtyard clock stays at zero with the mouthpiece against the lips.
        val time = (seconds % 6.6).toFloat()
        val lower = smoothstep(.45f, 1.8f, time) - smoothstep(4.65f, 6.15f, time)
        val arc = sin(PI.toFloat() * lower)
        val wrist = cuff + Offset(56f, 13f) * lower + Offset(4.5f, -4.5f) * arc
        val grip = Offset(cos(-.27f * lower), sin(-.27f * lower))
        val forearm = Offset(cos(.51f * lower), sin(.51f * lower))

        drawHose(wrist + (ferrule - cuff).rotateBy(grip), lower, carpetScale)
        // The fingers and stem stay rigid together. Only the brocade bends at the cuff.
        sleeve.draw(this) { i, _ ->
            val v = fromCuff[i]
            wrist + lerp(v.rotateBy(grip), v.rotateBy(forearm), weights[i])
        }
        exhale(time - 1.15f)
    }

    private fun Offset.rotateBy(axis: Offset) =
        Offset(x * axis.x - y * axis.y, x * axis.y + y * axis.x)

    private fun DrawScope.drawHose(start: Offset, lower: Float, carpetScale: Float) {
        // Project the slack and the coupling with the same strip as the hookah base.
        fun onCarpet(y: Float) = DIVAN_CONTACT + (y - DIVAN_CONTACT) * carpetScale
        hose.rewind()
        hose.moveTo(start.x, start.y)
        hose.cubicTo(start.x + 80f, start.y + 31f - 22f * lower,
            897f - 35f * lower, 798f, 963f, onCarpet(886f + 13f * lower))
        hose.cubicTo(1018f + 29f * lower, onCarpet(959f + 15f * lower),
            1146f, onCarpet(954f), 1248f, onCarpet(931f))
        drawPath(hose, Color(0x7E361A10), style = edge, colorFilter = galataPalette)
        drawPath(hose, Color(0xF5963518), style = leather, colorFilter = galataPalette)
        drawPath(hose, glint, style = highlight, colorFilter = galataPalette)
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
