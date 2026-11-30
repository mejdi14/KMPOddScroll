package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.abs
import kotlin.math.sin

/** The center of the eyes, the mouth and the cheek width in a listener's atlas cell. */
internal class PaintedFace(eyeX: Int, eyeY: Int, mouthX: Int, mouthY: Int, halfWidth: Int) {
    val eyes = Offset(eyeX.toFloat(), eyeY.toFloat())
    val mouth = Offset(mouthX.toFloat(), mouthY.toFloat())
    val radius = halfWidth.toFloat()
}

private class Reaction(val time: Float, val lean: Float, val nod: Float, val smile: Float, val brow: Float)

// Lean over to listen, brighten, laugh twice, glance aside, then settle back on the rail.
private val reactions = arrayOf(
    Reaction(0f,    0f,    0f,    0f,    0f),
    Reaction(1.4f,  .66f,  .56f,  .1f,   .7f),
    Reaction(2.1f,  .82f,  .42f,  .58f,  1f),
    Reaction(3.0f,  .48f, -.9f,   1f,    .3f),
    Reaction(3.45f, .37f,  .14f,  .73f, -.2f),
    Reaction(3.95f, .25f, -.67f,  .98f,  .35f),
    Reaction(4.8f,  .1f,   .16f,  .48f,  0f),
    Reaction(6.4f, -.85f, -.25f,  .18f,  .7f),
    Reaction(7.3f, -.78f,  .67f,  .35f,  .15f),
    Reaction(8.6f, -.2f,   .18f,  .22f, -.35f),
    Reaction(10f,   0f,    0f,    0f,    0f),
)

internal class ListenerMotion(val face: PaintedFace, seed: Int) {
    private val phase = (seed * 2.71f) % 10f
    private val speed = .80f + .075f * (seed % 7)
    private val facing = if (seed % 2 == 0) 1f else -1f
    var lean = Offset.Zero
        private set
    var tilt = 0f
        private set
    var smile = 0f
        private set
    var brow = 0f
        private set

    fun update(elapsed: Double, wake: Float) {
        val t = ((elapsed * speed + phase) % reactions.last().time).toFloat()
        var i = 1
        while (reactions[i].time < t) i++
        val a = reactions[i - 1]
        val b = reactions[i]
        val u = smoothstep(a.time, b.time, t)
        val aside = lerp(a.lean, b.lean, u) * facing * wake
        val nod = lerp(a.nod, b.nod, u) * wake
        val breath = sin(elapsed * 1.64 + phase).toFloat() * wake
        lean = Offset(aside * .26f, nod * .19f + .032f * breath) * face.radius
        tilt = .085f * aside - .042f * nod * facing
        smile = lerp(a.smile, b.smile, u) * wake
        brow = lerp(a.brow, b.brow, u) * wake
    }
}

/** Precompute which painted features move each vertex. All offsets here are in atlas pixels. */
internal class FaceInfluence(private val listener: ListenerMotion, pixel: Offset, rail: Float) {
    val weight: Float
    private val tilt: Offset
    private val smile: Offset
    private val brow: Offset

    init {
        val face = listener.face
        val fromEyes = pixel - face.eyes
        val r = face.radius
        val distance = Offset(fromEyes.x / (2.1f * r), fromEyes.y / (2.7f * r)).getDistance()
        val head = 1f - smoothstep(.45f, 1f, distance)
        val shoulder = .45f * smoothstep(0f, r, fromEyes.y) * (1f - smoothstep(.8f * r, 2.5f * r, abs(fromEyes.x)))
        weight = maxOf(head, shoulder) * smoothstep(0f, 42f, rail - pixel.y)
        val neck = face.mouth + Offset(0f, r * .86f)
        tilt = Offset(neck.y - pixel.y, pixel.x - neck.x) * (weight * head)

        // Follow the painted facial axis when lifting brows and the corners of a smile.
        val chin = face.mouth - face.eyes
        val down = chin / chin.getDistance()
        val side = Offset(down.y, -down.x)
        val fromMouth = pixel - face.mouth
        val across = fromMouth.dot(side) / r
        val lipHeight = fromMouth.dot(down) / r
        val lips = 1f - smoothstep(.2f, 1f, Offset(across / .82f, lipHeight / .62f).getDistance())
        val corners = (abs(across) * 2.6f).coerceAtMost(1f)
        smile = (side * (.23f * across) + down * (.072f - .22f * corners)) * (r * lips * weight)
        val browHeight = fromEyes.dot(down) / r + .25f
        val forehead = 1f - smoothstep(.25f, 1f, Offset(fromEyes.dot(side) / r, browHeight / .4f).getDistance())
        brow = down * (-.16f * r * forehead * weight)
    }

    private fun Offset.dot(axis: Offset) = x * axis.x + y * axis.y
    fun shift() = listener.lean * weight + tilt * listener.tilt + smile * listener.smile + brow * listener.brow
}
