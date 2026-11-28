package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val TOSS_PERIOD = 9.0

/** The painted hand and the petals use the same release pose, in courtyard pixels. */
internal enum class BalconyToss(
    val elbow: Offset, private val fingers: Offset, val releaseTime: Double, private val releaseAngle: Float,
) {
    Rose(Offset(401f, 220f), Offset(441f, 217f), .85, -14f),
    Blue(Offset(837f, 222f), Offset(800f, 226f), 5.35, 21f);

    val releasePoint = handAt(releaseAngle)

    fun handAt(degrees: Float): Offset {
        val angle = (degrees * PI / 180.0).toFloat()
        val hand = fingers - elbow
        return elbow + Offset(
            hand.x * cos(angle) - hand.y * sin(angle),
            hand.x * sin(angle) + hand.y * cos(angle),
        )
    }

    fun angle(elapsed: Double): Float {
        val sinceWindup = elapsed - releaseTime + .8
        if (sinceWindup < 0.0) return 0f
        val t = (sinceWindup % TOSS_PERIOD).toFloat()
        val lift = if (releaseAngle < 0f) -57f else 54f
        val swing = lerp(lift * smoothstep(0f, .54f, t), releaseAngle, smoothstep(.54f, .8f, t))
        return swing * (1f - smoothstep(1.15f, 1.95f, t))
    }
}

private val patchSize = IntSize(100, 90)

private class Spectator(
    private val atlas: ImageBitmap, column: Int, private val origin: IntOffset,
    private val elbow: Offset, rail: Float, private val phase: Float, private val toss: BalconyToss? = null,
) {
    private val body = PaintedMesh(atlas, origin.x, origin.y, 5, IntRect(column * 100, 0, (column + 1) * 100, 90))
    private val armSource = IntOffset(column * 100, 90)
    // Pin the patch edges and handrail so the shoulders and head can move against the alcove.
    private val weights = body.points.map { p ->
        val x = p.x - origin.x
        val y = p.y - origin.y
        smoothstep(0f, 15f, minOf(x, 100f - x)) * smoothstep(0f, 12f, y) *
            (1f - smoothstep(rail - 32f, rail - 8f, p.y))
    }

    fun draw(scope: DrawScope, elapsed: Double) {
        val t = (elapsed % 3600.0).toFloat()
        val wake = smoothstep(0f, .65f, elapsed.toFloat())
        // Cheering comes in short phrases. The ivory and gold sleeves answer one another.
        val phrase = (t + phase) % 6f
        val cheer = smoothstep(0f, .55f, phrase) * (1f - smoothstep(2.2f, 3f, phrase))
        val wave = (.5f + .5f * sin(phrase * 10f))
        val angle = toss?.angle(elapsed) ?: (cheer * (35f + 24f * wave) * wake)
        val sway = (2.6f * sin(t * 1.9f + phase) + 1.4f * cheer) * wake
        val nod = (-2.2f * cheer * wave - 1.5f * sin(t * 2.6f + phase)) * wake
        body.draw(scope) { i, point -> point + Offset(sway, nod) * weights[i] }
        scope.withTransform({ rotate(angle, elbow) }) {
            drawImage(atlas, srcOffset = armSource, srcSize = patchSize, dstOffset = origin,
                dstSize = patchSize, filterQuality = FilterQuality.Medium)
        }
    }
}

internal class BalconyAudience(atlas: ImageBitmap) {
    private val spectators = listOf(
        Spectator(atlas, 0, IntOffset(373, 153), BalconyToss.Rose.elbow, 225f, 0f, BalconyToss.Rose),
        Spectator(atlas, 1, IntOffset(586, 157), Offset(658f, 221f), 226f, .3f),
        Spectator(atlas, 2, IntOffset(760, 157), BalconyToss.Blue.elbow, 226f, 2f, BalconyToss.Blue),
        Spectator(atlas, 3, IntOffset(952, 161), Offset(1022f, 224f), 228f, 3.4f),
    )

    fun draw(scope: DrawScope, elapsed: Double) {
        spectators.forEach { it.draw(scope, elapsed) }
    }
}
