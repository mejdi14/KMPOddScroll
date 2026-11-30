package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntRect
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.sqrt

private fun between(a: Offset, b: Offset, t: Float) = a + (b - a) * t
private fun dot(a: Offset, b: Offset) = a.x * b.x + a.y * b.y
private fun normal(v: Offset) = Offset(-v.y, v.x)

internal class Arm(val shoulder: Offset, val elbow: Offset, val wrist: Offset, val fingers: Offset) {
    val upper = (elbow - shoulder).getDistance()
    val forearm = (wrist - elbow).getDistance()
}

/** Solve the elbow from the hand target while preserving the painted lengths and bend direction. */
internal fun armElbow(shoulder: Offset, wrist: Offset, upper: Float, forearm: Float): Offset {
    val axis = wrist - shoulder
    val d = axis.getDistance().coerceAtLeast(.01f)
    val along = ((upper * upper - forearm * forearm + d * d) / (2f * d)).coerceIn(-upper, upper)
    val bend = sqrt((upper * upper - along * along).coerceAtLeast(0f))
    return shoulder + axis * (along / d) - normal(axis) * (bend / d)
}

/** A bone carries the limb's width through a turn, even when the arm foreshortens. */
private class Bone(private val root: Offset, end: Offset) {
    private val rest = end - root
    val length = rest.getDistance()
    private val axis = rest / length
    private var origin = root
    private var tangent = axis
    private var across = normal(axis)

    fun along(point: Offset) = dot(point - root, axis).coerceIn(0f, length)
    fun closest(point: Offset, along: Float) = (point - (root + axis * along)).getDistanceSquared()

    fun place(start: Offset, end: Offset) {
        origin = start
        tangent = (end - start) / length
        across = normal(tangent) / tangent.getDistance().coerceAtLeast(.001f)
    }

    fun map(point: Offset): Offset {
        val v = point - root
        return origin + tangent * dot(v, axis) + across * (axis.x * v.y - axis.y * v.x)
    }
}

internal class PaintedArm(
    image: ImageBitmap,
    left: Int,
    top: Int,
    rest: Arm,
    source: IntRect = IntRect(0, 0, image.width, image.height),
    spacing: Int = 5,
    private val curlOffset: Offset = Offset(.9f, 3.4f),
    pinnedShoulderLength: Float = 30f,
) {
    private val mesh = PaintedMesh(image, left, top, spacing, source)
    private val upper = Bone(rest.shoulder, rest.elbow)
    private val forearm = Bone(rest.elbow, rest.wrist)
    private val hand = Bone(rest.wrist, rest.fingers)
    private val elbowWeight = FloatArray(mesh.points.size)
    private val wristWeight = FloatArray(mesh.points.size)
    private val shoulderWeight = FloatArray(mesh.points.size)
    private val fingerCurl = FloatArray(mesh.points.size)
    private val root = rest.shoulder

    init {
        // Soft transitions around joints keep the painted texture attached as the limb bends.
        val bones = listOf(upper, forearm, hand)
        for ((i, point) in mesh.points.withIndex()) {
            var start = 0f
            var best = Float.POSITIVE_INFINITY
            var distance = 0f
            for (bone in bones) {
                val along = bone.along(point)
                val separation = bone.closest(point, along)
                if (separation < best) {
                    best = separation
                    distance = start + along
                }
                start += bone.length
            }
            elbowWeight[i] = smoothstep(upper.length - 16f, upper.length + 16f, distance)
            val wrist = upper.length + forearm.length
            wristWeight[i] = smoothstep(wrist - 10f, wrist + 10f, distance)
            shoulderWeight[i] = smoothstep(0f, pinnedShoulderLength, distance)
            fingerCurl[i] = smoothstep(hand.length * .52f, hand.length, distance - wrist)
        }
    }

    fun draw(
        scope: DrawScope, alpha: Float, shoulder: Offset, elbow: Offset, wrist: Offset, fingers: Offset,
        blend: BlendMode = BlendMode.SrcOver, curl: Float = 0f,
    ) {
        if (alpha <= 0f) return
        upper.place(shoulder, elbow)
        forearm.place(elbow, wrist)
        hand.place(wrist, fingers)
        val shift = shoulder - root
        mesh.draw(scope, alpha, blend) { i, point ->
            val upperLimb = between(upper.map(point), forearm.map(point), elbowWeight[i])
            val curled = point + curlOffset * (curl * fingerCurl[i])
            val limb = between(upperLimb, hand.map(curled), wristWeight[i])
            between(point + shift, limb, shoulderWeight[i])
        }
    }
}
