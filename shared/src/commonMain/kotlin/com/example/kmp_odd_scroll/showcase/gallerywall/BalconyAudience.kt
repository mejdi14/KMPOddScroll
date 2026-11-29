package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal const val TOSS_PERIOD = 9.0

/** One turn of the forearm carries both its painted fingers and their handful of petals. */
internal enum class BalconyToss(
    val elbow: Offset, private val fingers: Offset, val releaseTime: Double, private val releaseAngle: Float,
) {
    Rose(Offset(143f, 305f), Offset(134f, 281f), .85, -12f),
    Blue(Offset(447f, 304f), Offset(448f, 274f), 5.35, 13f);

    val releasePoint = handAt(releaseAngle)

    fun handAt(degrees: Float): Offset {
        val angle = (degrees * PI / 180.0).toFloat()
        val hand = fingers - elbow
        return elbow + Offset(
            hand.x * cos(angle) - hand.y * sin(angle),
            hand.x * sin(angle) + hand.y * cos(angle),
        )
    }

    fun handDisplacement(degrees: Float) = handAt(degrees) - fingers

    /** Anchor the elbow and fade the wrist movement into the adjacent sleeve and plaster. */
    fun armWeight(point: Offset): Float {
        val arm = fingers - elbow
        val local = point - elbow
        val along = ((local.x * arm.x + local.y * arm.y) / arm.getDistanceSquared()).coerceIn(0f, 1f)
        val distance = (local - arm * along).getDistance()
        return along * (1f - smoothstep(3.5f, 10f, distance))
    }

    fun angle(elapsed: Double): Float {
        val sinceWindup = elapsed - releaseTime + .8
        if (sinceWindup < 0.0) return 0f
        val t = (sinceWindup % TOSS_PERIOD).toFloat()
        val swing = lerp(-releaseAngle * smoothstep(0f, .54f, t), releaseAngle, smoothstep(.54f, .8f, t))
        return swing * (1f - smoothstep(1.15f, 1.95f, t))
    }
}

private class Listener(
    val head: Offset, private val radius: Offset, private val phase: Float, val toss: BalconyToss? = null,
) {
    var headDelta = Offset.Zero
    var handDelta = Offset.Zero

    fun headWeight(point: Offset): Float {
        val local = point - head
        val distance = Offset(local.x / radius.x, local.y / radius.y).getDistance()
        return 1f - smoothstep(.30f, 1f, distance)
    }

    fun update(elapsed: Double) {
        val t = (elapsed % 3600.0).toFloat()
        val wake = smoothstep(0f, .65f, t)
        headDelta = Offset(1.3f * sin(t * 1.25f + phase), .85f * sin(t * 1.7f + phase)) * wake
        handDelta = toss?.let { it.handDisplacement(it.angle(elapsed)) } ?: Offset.Zero
    }
}

internal class BalconyAudience(atlas: ImageBitmap) {
    companion object {
        // scripts/musicians/balcony.py extracts this strip at native resolution.
        val bounds = Rect(100f, 238f, 650f, 322f)
        private const val PIXELS_PER_UNIT = 3f
    }

    private class Weight(val listener: Listener, val head: Float, val arm: Float)

    private val mesh = PaintedMesh(atlas, (bounds.left * PIXELS_PER_UNIT).toInt(),
        (bounds.top * PIXELS_PER_UNIT).toInt(), spacing = 12)
    private val listeners = listOf(
        Listener(Offset(131f, 267f), Offset(20f, 28f), 0f, BalconyToss.Rose),
        Listener(Offset(184f, 297f), Offset(16f, 17f), 3f),
        Listener(Offset(224f, 267f), Offset(26f, 34f), 1.1f),
        Listener(Offset(382f, 284f), Offset(24f, 25f), 4.2f),
        Listener(Offset(421f, 269f), Offset(23f, 33f), 2.4f, BalconyToss.Blue),
        Listener(Offset(610f, 273f), Offset(30f, 35f), 5.5f),
    )
    private val weights = mesh.points.map { pixel ->
        val point = pixel / PIXELS_PER_UNIT
        val listener = listeners.minBy { abs(point.x - it.head.x) }
        val arm = listener.toss?.armWeight(point) ?: 0f
        Weight(listener, listener.headWeight(point) * (1f - arm), arm)
    }

    fun draw(scope: DrawScope, elapsed: Double) {
        listeners.forEach { it.update(elapsed) }
        scope.withTransform({ scale(1f / PIXELS_PER_UNIT, 1f / PIXELS_PER_UNIT, Offset.Zero) }) {
            mesh.draw(this) { i, pixel ->
                val weight = weights[i]
                val delta = weight.listener.headDelta * weight.head + weight.listener.handDelta * weight.arm
                pixel + delta * PIXELS_PER_UNIT
            }
        }
    }
}
