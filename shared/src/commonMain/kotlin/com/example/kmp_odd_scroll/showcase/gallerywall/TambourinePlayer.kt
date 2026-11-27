package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

private val drumCenter = Offset(309f, 706f)
private val lowCenter = Offset(311f, 860f)
private val lowGrip = Offset(327f, 785f)
private val highGrip = Offset(294f, 767f)
private val jingles = listOf(
    Offset(309f, 644f), Offset(258f, 680f), Offset(370f, 694f), Offset(268f, 747f), Offset(341f, 758f),
)

private fun between(a: Offset, b: Offset, t: Float) = a + (b - a) * t
private fun dot(a: Offset, b: Offset) = a.x * b.x + a.y * b.y
private fun normal(v: Offset) = Offset(-v.y, v.x)
private fun rotateVector(v: Offset, angle: Float) = v * cos(angle) + normal(v) * sin(angle)

/** The release and wind-up meet the next attack at the exact sample time in the score. */
internal class TambourineBeat {
    var touch = Offset.Zero
        private set
    var withdrawal = 0f
        private set
    var recoil = 0f
        private set
    var shake = 0f
        private set
    var jingle = 0f
        private set

    fun update(note: MusicNote, next: MusicNote, age: Float, remaining: Float) {
        val interval = age + remaining
        val t = age / interval
        val recover = smoothstep(9f, minOf(178f, interval * .55f), age)
        val windUp = smoothstep(0f, minOf(116f, interval * .43f), remaining)
        // During a roll the striking hand stays clear and the supporting wrist shakes the frame.
        val from = if (note.pitch == 2) 1f else recover
        val to = if (next.pitch == 2) 1f else windUp
        withdrawal = minOf(from, to)
        val mix = smoothstep(.18f, .83f, t)
        val force = lerp(note.strength, next.strength, mix)
        touch = between(contact(note.pitch), contact(next.pitch), mix) +
            Offset(16f + 32f * force, -9f - 17f * force) * withdrawal
        val settle = smoothstep(0f, 18f, remaining)
        recoil = note.strength * sin(age * .030f) * exp(-age / 87f) * settle
        shake = if (note.pitch == 2) sin(age * .044f) * exp(-age / 185f) * settle else 0f
        jingle = note.strength * sin(age * .081f) * exp(-age / 85f) * settle
    }

    // Fingertip contact on the skin, near its centre for a low stroke and on the upper rim for a tap.
    private fun contact(pitch: Int) = if (pitch == 1) Offset(314f, 690f) else Offset(336f, 655f)
}

private class Arm(val shoulder: Offset, val elbow: Offset, val wrist: Offset, val fingers: Offset) {
    val upper = (elbow - shoulder).getDistance()
    val forearm = (wrist - elbow).getDistance()
}

private val lowArm = Arm(Offset(482f, 699f), Offset(464f, 789f), Offset(361f, 795f), lowGrip)
private val strikingArm = Arm(Offset(479f, 701f), Offset(418f, 758f), Offset(359f, 724f), Offset(308f, 680f))
private val supportingArm = Arm(Offset(430f, 693f), Offset(381f, 777f), Offset(332f, 783f), highGrip)

/** Solve the elbow from the hand target while preserving the painted lengths and bend direction. */
private fun elbow(shoulder: Offset, wrist: Offset, upper: Float, forearm: Float): Offset {
    val axis = wrist - shoulder
    val d = axis.getDistance().coerceAtLeast(.01f)
    val along = ((upper * upper - forearm * forearm + d * d) / (2f * d)).coerceIn(-upper, upper)
    val bend = sqrt((upper * upper - along * along).coerceAtLeast(0f))
    return shoulder + axis * (along / d) - normal(axis) * (bend / d)
}

/** A bone carries the sleeve's width through a turn, even when the arm foreshortens. */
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

private class Sleeve(image: ImageBitmap, left: Int, top: Int, rest: Arm) {
    private val mesh = PaintedMesh(image, left, top, 5)
    private val upper = Bone(rest.shoulder, rest.elbow)
    private val forearm = Bone(rest.elbow, rest.wrist)
    private val hand = Bone(rest.wrist, rest.fingers)
    private val elbowWeight = FloatArray(mesh.points.size)
    private val wristWeight = FloatArray(mesh.points.size)
    private val shoulderWeight = FloatArray(mesh.points.size)
    private val fingerCurl = FloatArray(mesh.points.size)
    private val root = rest.shoulder

    init {
        // Bind by distance along the bent arm. A soft transition at the wrist keeps the
        // embroidered cuff attached as the palm turns towards and away from the skin.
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
            shoulderWeight[i] = smoothstep(0f, 30f, distance)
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
            val sleeve = between(upper.map(point), forearm.map(point), elbowWeight[i])
            val curled = point + Offset(.9f, 3.4f) * (curl * fingerCurl[i])
            val limb = between(sleeve, hand.map(curled), wristWeight[i])
            between(point + shift, limb, shoulderWeight[i])
        }
    }
}

private class DrumTransform {
    var center = drumCenter
    var turn = 0f
    var width = 1f
    var height = 1f
    private var xAxis = Offset(1f, 0f)
    private var yAxis = Offset(0f, 1f)

    fun place(rise: Float, beat: TambourineBeat, shoulderShift: Offset) {
        val arc = sin(PI.toFloat() * rise)
        val playing = smoothstep(.80f, 1f, rise)
        turn = -.17f * arc + playing * (.105f * beat.recoil + .22f * beat.shake)
        width = lerp(1.025f, 1f, rise) - .10f * arc + .10f * beat.shake * playing
        height = lerp(1.22f, 1f, rise)
        center = between(lowCenter, drumCenter, rise) + Offset(21f, -3f) * arc + shoulderShift +
            Offset(-7f * beat.recoil + 10f * beat.shake, 3f * beat.recoil - 5f * beat.shake) * playing
        xAxis = Offset(cos(turn), sin(turn)) * width
        yAxis = Offset(-sin(turn), cos(turn)) * height
    }

    fun map(point: Offset): Offset {
        val d = point - drumCenter
        return center + xAxis * d.x + yAxis * d.y
    }
}

private fun fromLow(point: Offset): Offset {
    val d = point - lowCenter
    return drumCenter + Offset(d.x / 1.025f, d.y / 1.22f)
}

internal class TambourinePlayer(
    restDrum: ImageBitmap, restSleeve: ImageBitmap, farSleeve: ImageBitmap,
    raisedDrum: ImageBitmap, nearSleeve: ImageBitmap,
) {
    private val low = PaintedMesh(restDrum, 235, 769, 7)
    private val lowPoints = low.points.map(::fromLow)
    private val high = PaintedMesh(raisedDrum, 240, 626, 6)
    private val bells = high.points.map { p -> jingles.maxOf { 1f - smoothstep(2f, 12f, (p - it).getDistance()) } }
    private val lowSleeve = Sleeve(restSleeve, 313, 676, lowArm)
    private val support = Sleeve(farSleeve, 277, 674, supportingArm)
    private val strike = Sleeve(nearSleeve, 304, 668, strikingArm)
    private val drum = DrumTransform()
    private val skin = Path().apply { addOval(Rect(-57f, -60f, 59f, 61f)) }
    private val shadow = Brush.radialGradient(listOf(Color(0xAA443223), Color.Transparent), Offset.Zero, 30f)
    private val layerBounds = Rect(200f, 565f, 555f, 965f)
    private val layerPaint = Paint()

    // Sum the premultiplied poses on a transparent layer so the opaque drumhead
    // still covers the brocade throughout the handoff.
    private inline fun crossfade(
        scope: DrawScope, mix: Float, lowPose: (Float) -> Unit, highPose: (Float, BlendMode) -> Unit,
    ) {
        when {
            mix <= 0f -> lowPose(1f)
            mix >= 1f -> highPose(1f, BlendMode.SrcOver)
            else -> scope.drawIntoCanvas {
                it.saveLayer(layerBounds, layerPaint)
                lowPose(1f - mix)
                highPose(mix, BlendMode.Plus)
                it.restore()
            }
        }
    }

    fun draw(scope: DrawScope, rise: Float, beat: TambourineBeat, nearShift: Offset, farShift: Offset) {
        drum.place(rise, beat, farShift)
        // First lift by the upper rim. The second hand comes underneath to take the
        // weight, freeing the first hand to open and play the opposite face.
        val takeWeight = smoothstep(.14f, .76f, rise)
        val release = smoothstep(.67f, .98f, rise)
        val farShoulder = supportingArm.shoulder + farShift
        val farTarget = between(Offset(365f, 787f) + farShift, drum.map(highGrip), takeWeight)
        val farWrist = farTarget - rotateVector(highGrip - supportingArm.wrist, drum.turn)
        val farElbow = elbow(farShoulder, farWrist, supportingArm.upper, supportingArm.forearm)
        support.draw(scope, smoothstep(.05f, .42f, rise), farShoulder, farElbow, farWrist, farTarget)

        // Both views of the drum share a centre, edge and tilt during the grip change.
        val changeFace = smoothstep(.64f, .88f, rise)
        crossfade(scope, changeFace, { opacity ->
            low.draw(scope, opacity) { i, _ -> drum.map(lowPoints[i]) }
        }) { opacity, blend ->
            high.draw(scope, opacity, blend) { i, p ->
                drum.map(Offset(p.x, p.y + 2.2f * bells[i] * beat.jingle * release))
            }
        }

        val shoulder = between(lowArm.shoulder, strikingArm.shoulder, release) + nearShift
        val fingertip = between(drum.map(fromLow(lowGrip)), drum.map(beat.touch), release)
        val oldHand = rotateVector(lowGrip - lowArm.wrist, drum.turn - .30f * rise)
        val newHand = rotateVector(strikingArm.fingers - strikingArm.wrist, .42f * beat.withdrawal + drum.turn)
        val wrist = fingertip - between(oldHand, newHand, release)
        val elbow = elbow(shoulder, wrist,
            lerp(lowArm.upper, strikingArm.upper, release), lerp(lowArm.forearm, strikingArm.forearm, release))

        if (release > 0f) drawHandShadow(scope, beat, release)
        crossfade(scope, release, { opacity ->
            lowSleeve.draw(scope, opacity, shoulder, elbow, wrist, fingertip)
        }) { opacity, blend ->
            strike.draw(scope, opacity, shoulder, elbow, wrist, fingertip, blend, beat.withdrawal)
        }
    }

    private fun drawHandShadow(scope: DrawScope, beat: TambourineBeat, release: Float) {
        val air = beat.withdrawal
        val palm = beat.touch - drumCenter + Offset(22f + 4f * air, 19f + 5f * air)
        scope.withTransform({
            translate(drum.center.x, drum.center.y)
            rotate(drum.turn * (180f / PI.toFloat()), Offset.Zero)
            scale(drum.width, drum.height, Offset.Zero)
        }) {
            clipPath(skin) {
                withTransform({
                    translate(palm.x, palm.y)
                    rotate(40f, Offset.Zero)
                    scale(1f + .16f * air, .39f + .12f * air, Offset.Zero)
                }) { drawCircle(shadow, 30f, Offset.Zero, alpha = (.38f - .21f * air) * release) }
            }
        }
    }
}
