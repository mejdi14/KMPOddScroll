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

private val drumCenter = Offset(309f, 706f)
private val lowCenter = Offset(311f, 860f)
private val lowGrip = Offset(327f, 785f)
private val highGrip = Offset(294f, 767f)
private val jingles = listOf(
    Offset(309f, 644f), Offset(258f, 680f), Offset(370f, 694f), Offset(268f, 747f), Offset(341f, 758f),
)

private fun between(a: Offset, b: Offset, t: Float) = a + (b - a) * t
private fun rotateVector(v: Offset, angle: Float) = v * cos(angle) + Offset(-v.y, v.x) * sin(angle)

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

private val lowArm = Arm(Offset(482f, 699f), Offset(464f, 789f), Offset(361f, 795f), lowGrip)
private val strikingArm = Arm(Offset(479f, 701f), Offset(418f, 758f), Offset(359f, 724f), Offset(308f, 680f))
private val supportingArm = Arm(Offset(430f, 693f), Offset(381f, 777f), Offset(332f, 783f), highGrip)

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
    private val lowSleeve = PaintedArm(restSleeve, 313, 676, lowArm)
    private val support = PaintedArm(farSleeve, 277, 674, supportingArm)
    private val strike = PaintedArm(nearSleeve, 304, 668, strikingArm)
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
        val farElbow = armElbow(farShoulder, farWrist, supportingArm.upper, supportingArm.forearm)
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
        val elbow = armElbow(shoulder, wrist,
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
