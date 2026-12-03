package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val TOSS_PERIOD = 9.0
internal const val TOSS_WINDUP = 1.1

/** Landmarks in the painted cutout. The waist stays on the sill while the free arm moves. */
internal enum class BalconyToss(
    val group: BalconyGroup, val support: Offset, val neck: Offset, val shoulder: Offset,
    val elbow: Offset, val wrist: Offset, private val fingers: Offset, private val sleeveEdge: Float,
    val releaseTime: Double, private val tempo: Float,
) {
    Rose(BalconyGroup.Rose, Offset(168f, 416f), Offset(174f, 216f), Offset(242f, 249f),
        Offset(284f, 321f), Offset(355f, 193f), Offset(394f, 180f), 244f, 1.28, 1f),
    Blue(BalconyGroup.Blue, Offset(312f, 416f), Offset(300f, 247f), Offset(246f, 268f),
        Offset(158f, 345f), Offset(87f, 333f), Offset(38f, 358f), 210f, 5.78, .94f);

    val direction = if (fingers.x > wrist.x) 1f else -1f
    private val palm = fingers - wrist
    private val palmLength = palm.getDistance()
    private val palmAxis = palm / palmLength

    fun timeFromRelease(elapsed: Double): Float {
        val sinceWindup = elapsed - releaseTime + TOSS_WINDUP
        return (sinceWindup % TOSS_PERIOD - TOSS_WINDUP).toFloat()
    }

    private val restingPose by lazy { ThrowPose(this, -2f) }

    fun pose(time: Float): ThrowPose {
        val beat = time * tempo
        return if (beat > -TOSS_WINDUP && beat < 1.85f) ThrowPose(this, beat) else restingPose
    }

    /** Keep each petal on its own finger as the palm turns during the cast. */
    fun handPoint(slot: Offset, pose: ThrowPose): Offset {
        val held = fingers + slot
        val p = pose.move(held, fingerWeights)
        return group.point(p.x, p.y)
    }

    fun weights(p: Offset): ThrowWeights {
        val face = group.faces.single()
        val headRadius = Offset((p.x - face.eyes.x) / (1.6f * face.radius),
            (p.y - face.eyes.y) / (2.1f * face.radius)).getDistance()
        val head = 1f - smoothstep(.74f, 1.24f, headRadius)
        // Fade motion into the waist seam. The raised palm sits above the shoulder.
        val seam = lerp(shoulder.x - direction * 24f, sleeveEdge, smoothstep(shoulder.y, support.y, p.y))
        val free = smoothstep(0f, 55f, support.y - p.y)
        val sleeve = smoothstep(0f, 48f, direction * (p.x - seam)) * free * (1f - head)
        val armAxis = (wrist - elbow) / (wrist - elbow).getDistance()
        val fromElbow = p - elbow
        val alongArm = fromElbow.x * armAxis.x + fromElbow.y * armAxis.y
        val forearm = sleeve * smoothstep(-34f, 48f, alongArm)
        val fromWrist = p - wrist
        val alongPalm = fromWrist.x * palmAxis.x + fromWrist.y * palmAxis.y
        // Blend across the cuff, then rotate all fingers together.
        val hand = forearm * smoothstep(-13f, 22f, alongPalm)
        val body = smoothstep(0f, 105f, support.y - p.y)
        return ThrowWeights(body, head, sleeve, forearm, hand)
    }

    private val fingerWeights = weights(fingers)
}

internal class ThrowWeights(val body: Float, val head: Float, val sleeve: Float, val forearm: Float, val hand: Float)

private class JointTurn(private val pivot: Offset, angle: Float) {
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
        // Rose lifts her open palm in a short arc. Blue tips her fingers down
        // gradually, keeping her other hand against her chest.
        val rose = toss == BalconyToss.Rose
        val lean = swing(-1.08f, -.47f, .18f, -.018f, .023f, 1.68f)
        body = JointTurn(toss.support, lean)
        val lift = if (rose) swing(-.97f, -.39f, .17f, .085f, -.065f, 1.51f) else 0f
        shoulder = JointTurn(toss.shoulder, lift)
        val cast = if (rose) {
            swing(-.87f, -.33f, .13f, .12f, -.09f, 1.32f)
        } else {
            swing(-.79f, -.27f, .35f, -.085f, .055f, 1.42f)
        }
        elbow = JointTurn(toss.elbow, cast)
        val open = if (rose) {
            swing(-.52f, -.15f, .16f, .10f, -.18f, .96f)
        } else {
            swing(-.64f, -.18f, .42f, -.24f, .16f, 1.22f)
        }
        wrist = JointTurn(toss.wrist, open)
        handDegrees = (lean + lift + cast + open) * (180f / PI.toFloat())
        val follow = smoothstep(.04f, .61f, beat) * (1f - smoothstep(.91f, 1.85f, beat))
        neck = JointTurn(toss.neck, -.45f * lean + toss.direction * .052f * follow)
    }

    fun move(pixel: Offset, weights: ThrowWeights): Offset {
        var p = wrist.apply(pixel, weights.hand)
        p = elbow.apply(p, weights.forearm)
        p = shoulder.apply(p, weights.sleeve)
        p = neck.apply(p, weights.head)
        return body.apply(p, weights.body)
    }
}
