package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val TOSS_PERIOD = 9.0
internal const val TOSS_WINDUP = 2.5
internal const val PETAL_PICKUP = -1.48f

internal enum class BalconyToss(
    val group: BalconyGroup, val direction: Float, val releaseTime: Double,
) {
    Rose(BalconyGroup.Rose, 1f, 2.68),
    Blue(BalconyGroup.Blue, -1f, 7.18);

    fun timeFromRelease(elapsed: Double): Float {
        val sinceWindup = elapsed - releaseTime + TOSS_WINDUP
        return (sinceWindup % TOSS_PERIOD - TOSS_WINDUP).toFloat()
    }

    private val restingPose by lazy { ThrowPose(this, -3f) }

    fun pose(time: Float): ThrowPose =
        if (time > -TOSS_WINDUP && time < 1.85f) ThrowPose(this, time) else restingPose

    private val pickupPose by lazy { pose(PETAL_PICKUP) }

    // The handful waits among the painted flowers until the fingers touch it.
    fun petalPose(time: Float): ThrowPose = if (time < PETAL_PICKUP) pickupPose else pose(time)

    fun handPoint(slot: Offset, pose: ThrowPose): Offset {
        val p = pose.hand + pose.turnSlot(slot)
        return group.point(p.x, p.y)
    }

    fun weights(p: Offset): ThrowWeights {
        val face = group.faces.single()
        val radius = Offset((p.x - face.eyes.x) / (1.6f * face.radius),
            (p.y - face.eyes.y) / (2.1f * face.radius)).getDistance()
        val head = 1f - smoothstep(.74f, 1.24f, radius)
        return if (this == Rose) {
            // The separate forearm turns over the bodice. Carry the cuff with it.
            val cuff = smoothstep(190f, 296f, p.x) * (1f - smoothstep(300f, 416f, p.y))
            ThrowWeights(head, cuff, 0f)
        } else {
            // Keep the fingers rigid, blending the rotation only inside the cuff.
            ThrowWeights(head, 1f - smoothstep(113f, 164f, p.x), 1f - smoothstep(75f, 101f, p.x),
                1f - smoothstep(88f, 248f, p.x))
        }
    }
}

internal class ThrowWeights(val head: Float, val arm: Float, val hand: Float, val reach: Float = 0f)

private class Turn(private val pivot: Offset, angle: Float) {
    private val sine = sin(angle)
    private val cosine = cos(angle)

    fun rotate(d: Offset) = Offset(cosine * d.x - sine * d.y, sine * d.x + cosine * d.y)

    fun apply(p: Offset, weight: Float = 1f): Offset {
        if (weight == 0f) return p
        val d = p - pivot
        return p + (rotate(d) - d) * weight
    }
}

/** Reach, pause in the flowers, lift, then release. Both renderers use the same hand position. */
internal class ThrowPose(toss: BalconyToss, time: Float) {
    private val rose = toss == BalconyToss.Rose
    val attention = smoothstep(-2.5f, -1.95f, time) * (1f - smoothstep(.78f, 1.85f, time))
    val reach = smoothstep(-2.5f, -1.56f, time) * (1f - smoothstep(-1.40f, -.31f, time))
    private val follow = smoothstep(.04f, .61f, time) * (1f - smoothstep(.91f, 1.85f, time))
    private val neck = Turn(if (rose) Offset(174f, 216f) else Offset(300f, 247f),
        (if (rose) .09f else -.08f) * reach + toss.direction * .052f * follow)

    private val cuffShift = Offset(-28f, 27f) * reach
    val cuff = Offset(319f, 260f) + cuffShift
    val hand: Offset
    val handDegrees: Float
    private val extension: Offset
    private val arm: Turn
    private val wrist: Turn
    private val slots: Turn

    init {
        val load = smoothstep(-.71f, -.29f, time)
        val settle = 1f - smoothstep(.48f, 1.48f, time)
        val cast = smoothstep(-.29f, if (rose) .16f else .42f, time)
        val swing = lerp(-load, 1f, cast) * settle
        val armAngle = if (rose) -.17f * swing else .47f - .57f * reach - .10f * swing
        val wristAngle = if (rose) -.13f * swing else -.16f * swing
        // Extend past the basket before sprinkling, then draw the sleeve back.
        extension = Offset(-66f, -6f) * (smoothstep(-1.22f, -.12f, time) *
            (1f - smoothstep(.58f, 1.72f, time)))
        arm = Turn(if (rose) cuff else Offset(135f, 337f), armAngle)
        wrist = Turn(if (rose) Offset(355f, 193f) else Offset(87f, 333f), wristAngle)
        hand = if (rose) {
            val raised = arm.apply(wrist.apply(Offset(394f, 180f)))
            // Arc across the chest, clearing the basket rim on the way out.
            raised + (Offset(105f, 333f) - raised) * reach - Offset(0f, 165f * reach * (1f - reach))
        } else {
            arm.apply(wrist.apply(Offset(35f, 364f))) + extension
        }
        val angle = (armAngle + wristAngle) * (1f - reach)
        handDegrees = angle * (180f / PI.toFloat())
        slots = Turn(Offset.Zero, angle)
    }

    fun turnSlot(slot: Offset): Offset = slots.rotate(slot)

    fun move(pixel: Offset, weights: ThrowWeights): Offset {
        val p = neck.apply(pixel, weights.head)
        return if (rose) p + cuffShift * weights.arm
        else arm.apply(wrist.apply(p, weights.hand), weights.arm) + extension * weights.reach
    }
}
