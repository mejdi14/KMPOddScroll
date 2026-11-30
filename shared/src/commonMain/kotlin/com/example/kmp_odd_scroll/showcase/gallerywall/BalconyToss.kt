package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val TOSS_PERIOD = 9.0
internal const val TOSS_WINDUP = 1.1

/** Landmarks in the painted cutout. The planted arm supports the throw across the rail. */
internal enum class BalconyToss(
    val group: BalconyGroup, val support: Offset, val neck: Offset, val shoulder: Offset,
    val elbow: Offset, val wrist: Offset, private val fingers: Offset, private val sleeveEdge: Float,
    val releaseTime: Double, private val tempo: Float,
) {
    Rose(BalconyGroup.Rose, Offset(123f, 415f), Offset(237f, 311f), Offset(271f, 302f),
        Offset(278f, 416f), Offset(350f, 344f), Offset(406f, 385f), 242f, 1.28, 1f),
    Blue(BalconyGroup.Blue, Offset(342f, 411f), Offset(254f, 275f), Offset(169f, 269f),
        Offset(148f, 369f), Offset(104f, 402f), Offset(36f, 449f), 204f, 5.78, 1.12f);

    val direction = if (fingers.x > wrist.x) 1f else -1f
    private val palm = fingers - wrist
    private val palmLength = palm.getDistance()
    private val palmAxis = palm / palmLength

    fun timeFromRelease(elapsed: Double): Float {
        val sinceWindup = elapsed - releaseTime + TOSS_WINDUP
        return (sinceWindup % TOSS_PERIOD - TOSS_WINDUP).toFloat()
    }

    fun pose(time: Float): ThrowPose? {
        val beat = time * tempo
        return if (beat > -TOSS_WINDUP && beat < 1.85f) ThrowPose(this, beat) else null
    }

    /** Keep each petal on its own finger as the palm turns during the cast. */
    fun handPoint(slot: Offset, pose: ThrowPose?): Offset {
        val held = fingers + slot
        val p = pose?.move(held, fingerWeights) ?: held
        return group.point(p.x, p.y)
    }

    fun weights(p: Offset): ThrowWeights {
        val face = group.faces.single()
        val headRadius = Offset((p.x - face.eyes.x) / (1.6f * face.radius),
            (p.y - face.eyes.y) / (2.1f * face.radius)).getDistance()
        val head = 1f - smoothstep(.64f, 1.25f, headRadius)
        val belowShoulder = smoothstep(shoulder.y - 34f, shoulder.y + 46f, p.y)
        val seam = lerp(shoulder.x - direction * 49f, sleeveEdge, smoothstep(shoulder.y, 418f, p.y))
        val sleeve = smoothstep(-8f, 50f, direction * (p.x - seam)) * belowShoulder * (1f - head)
        val forearm = sleeve * smoothstep(-31f, 32f, direction * (p.x - elbow.x) + .15f * (p.y - elbow.y))
        val fromWrist = p - wrist
        val alongPalm = fromWrist.x * palmAxis.x + fromWrist.y * palmAxis.y
        val fromPalm = (fromWrist - palmAxis * alongPalm.coerceIn(0f, palmLength)).getDistance()
        val hand = forearm * smoothstep(-15f, 21f, alongPalm) * (1f - smoothstep(28f, 52f, fromPalm))
        val body = maxOf(sleeve, smoothstep(0f, 117f, 416f - p.y))
        return ThrowWeights(body, head, sleeve, forearm, hand)
    }

    private val fingerWeights = weights(fingers)
}

internal class ThrowWeights(val body: Float, val head: Float, val sleeve: Float, val forearm: Float, val hand: Float)

private class JointTurn(private val pivot: Offset, val angle: Float) {
    private val sine = sin(angle)
    private val cosineDelta = cos(angle) - 1f

    fun apply(p: Offset, weight: Float): Offset {
        if (weight == 0f) return p
        val d = p - pivot
        return p + Offset(cosineDelta * d.x - sine * d.y, sine * d.x + cosineDelta * d.y) * weight
    }
}

/** The chest leads the cast. The elbow opens next, then the wrist uncurls through release. */
internal class ThrowPose(toss: BalconyToss, beat: Float) {
    val attention = smoothstep(-1.1f, -.52f, beat) * (1f - smoothstep(.78f, 1.85f, beat))
    val handDegrees: Float
    private val reach: Float
    private val body: JointTurn
    private val shoulder: JointTurn
    private val elbow: JointTurn
    private val wrist: JointTurn
    private val neck: JointTurn

    init {
        fun swing(start: Float, loaded: Float, through: Float, back: Float, forward: Float, settle: Float): Float {
            val gather = back * smoothstep(start, loaded, beat)
            val drive = smoothstep(loaded, through, beat)
            return toss.direction * lerp(gather, forward, drive) * (1f - smoothstep(through + .08f, settle, beat))
        }
        val lean = swing(-1.1f, -.48f, .10f, -.12f, .14f, 1.52f)
        body = JointTurn(toss.support, lean)
        shoulder = JointTurn(toss.shoulder, swing(-.94f, -.37f, .14f, .17f, -.24f, 1.26f))
        elbow = JointTurn(toss.elbow, swing(-.78f, -.24f, .18f, .15f, -.19f, 1.06f))
        wrist = JointTurn(toss.wrist, swing(-.52f, -.15f, .19f, .22f, -.25f, .83f))
        handDegrees = (lean + shoulder.angle + elbow.angle + wrist.angle) * (180f / PI.toFloat())
        // Rose reaches across the rail. Blue's arm already hangs on the far side of it.
        val reachLength = if (toss == BalconyToss.Rose) 28f else 14f
        reach = toss.direction * reachLength * smoothstep(-.14f, .21f, beat) * (1f - smoothstep(.32f, 1.35f, beat))
        // Keep sight of the handful while gathering, then dip the chin to follow the falling petals.
        val follow = smoothstep(-.06f, .46f, beat) * (1f - smoothstep(.84f, 1.85f, beat))
        neck = JointTurn(toss.neck, -.55f * lean + toss.direction * .14f * follow)
    }

    fun move(pixel: Offset, weights: ThrowWeights): Offset {
        var p = wrist.apply(pixel, weights.hand)
        p = elbow.apply(p, weights.forearm)
        p = shoulder.apply(p, weights.sleeve)
        p = neck.apply(p, weights.head)
        p = body.apply(p, weights.body)
        return p + Offset(reach * (.42f * weights.body + .58f * weights.sleeve), 0f)
    }
}
