package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntRect
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val TOSS_PERIOD = 9.0

// Positions in the wide facade study. Each cutout is painted looking up from
// the courtyard. Its height on the wall allows for foreshortening from below.
private const val CELL = 448
private const val CELL_HEIGHT = 512
private const val LEDGE_ROW = 416f
internal const val THROW_HAND_RELIEF = .08f
private const val RAIL_Y = 940f

private enum class BalconyGroup(
    centerX: Int, private val width: Int, private val height: Int, val faces: List<PaintedFace>,
    val wave: BalconyWave? = null,
) {
    Family(484, 338, 422, listOf(PaintedFace(287, 173, 283, 201, 42), PaintedFace(333, 271, 333, 293, 32)), BalconyWave.Boy),
    Rose(1755, 283, 391, listOf(PaintedFace(278, 262, 288, 298, 46))),
    Friends(3770, 373, 497, listOf(PaintedFace(80, 192, 86, 219, 39), PaintedFace(199, 171, 205, 201, 43)), BalconyWave.Friend),
    Gentleman(1035, 255, 367, listOf(PaintedFace(309, 243, 299, 290, 49))),
    Blue(3100, 300, 397, listOf(PaintedFace(228, 216, 246, 257, 52))),
    Trio(2470, 512, 605, listOf(PaintedFace(143, 257, 135, 283, 30), PaintedFace(208, 293, 211, 315, 30),
        PaintedFace(317, 241, 331, 260, 33)), BalconyWave.Child),
    Fan(1242, 233, 336, listOf(PaintedFace(379, 214, 362, 248, 43))),
    Couple(4505, 375, 466, listOf(PaintedFace(88, 253, 102, 284, 43), PaintedFace(251, 247, 266, 273, 37)), BalconyWave.Woman);

    private val left = centerX - width / 2f - 1314f

    // The listeners lean out from the rail. Reproject their nearer heads and
    // shoulders onto the registered facade so the outer bays keep their shape
    // on a steep upward look. Petals use this same projection at the fingertips.
    fun point(x: Float, y: Float): Offset {
        val sceneX = (left + width * x / CELL) * PORTRAIT_SCALE
        val rise = height * (LEDGE_ROW - y) / CELL * PORTRAIT_SCALE
        val sceneY = RAIL_Y * PORTRAIT_SCALE - rise
        val inverseDepth = 1f + .40f * rise.coerceAtLeast(0f) / COURTYARD_FOCAL
        return Offset(courtyardEye.x + (sceneX - courtyardEye.x) * inverseDepth, sceneY)
    }

    val bounds = Rect(
        minOf(left * PORTRAIT_SCALE, point(0f, 0f).x), point(0f, 0f).y,
        maxOf((left + width) * PORTRAIT_SCALE, point(CELL.toFloat(), 0f).x), point(0f, CELL_HEIGHT.toFloat()).y,
    ).inflate(26f) // Include the sweep of a raised hand at the edge of the view.
}

/** One turn of the forearm carries both its painted fingers and their handful of petals. */
internal enum class BalconyToss(
    private val elbow: Offset, private val wrist: Offset, private val fingers: Offset,
    val releaseTime: Double, private val releaseAngle: Float,
) {
    Rose(BalconyGroup.Rose.point(288f, 401f), BalconyGroup.Rose.point(349f, 342f),
        BalconyGroup.Rose.point(433f, 393f), .85, -12f),
    Blue(BalconyGroup.Blue.point(154f, 384f), BalconyGroup.Blue.point(93f, 421f),
        BalconyGroup.Blue.point(36f, 472f), 5.35, 13f);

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

    /** Follow the bend at the wrist and fade movement into the sleeve around the elbow. */
    fun armWeight(point: Offset): Float {
        fun distanceToSegment(start: Offset, end: Offset): Float {
            val segment = end - start
            val fromStart = point - start
            val t = ((fromStart.x * segment.x + fromStart.y * segment.y) / segment.getDistanceSquared()).coerceIn(0f, 1f)
            return (fromStart - segment * t).getDistance()
        }
        val arm = fingers - elbow
        val local = point - elbow
        val along = ((local.x * arm.x + local.y * arm.y) / arm.getDistanceSquared()).coerceIn(0f, 1f)
        val distance = minOf(distanceToSegment(elbow, wrist), distanceToSegment(wrist, fingers))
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

/** The atlas registers resting elbows to the stone cap; fingers and cuffs can hang over it. */
private class BalconyFigures(atlas: ImageBitmap, val group: BalconyGroup) {
    private val toss = when (group) {
        BalconyGroup.Rose -> BalconyToss.Rose
        BalconyGroup.Blue -> BalconyToss.Blue
        else -> null
    }
    private val atlasX = group.ordinal % 4 * CELL
    private val atlasY = group.ordinal / 4 * CELL_HEIGHT
    private val mesh = PaintedMesh(atlas, 0, 0, spacing = 12,
        source = IntRect(atlasX, atlasY, atlasX + CELL, atlasY + CELL_HEIGHT))
    private val listeners = group.faces.mapIndexed { i, face -> ListenerMotion(face, group.ordinal * 3 + i) }
    private val arm = group.wave?.let { WavingArm(atlas, it) }

    private inner class Joint(pixel: Offset) {
        private val rest = group.point(pixel.x, pixel.y)
        val faces = listeners.map { FaceInfluence(it, pixel, LEDGE_ROW) }.filter { it.weight > 0f }.toTypedArray()
        private val totalWeight = faces.fold(0f) { sum, face -> sum + face.weight }
        val tossing = toss?.armWeight(rest) ?: 0f
        private val share = (1f - tossing) / totalWeight.coerceAtLeast(1f)
        val aboveRail = LEDGE_ROW - pixel.y
        val relief = lerp(-.055f * smoothstep(0f, 85f, aboveRail) +
            .10f * totalWeight.coerceAtMost(1f) + .045f * smoothstep(0f, 30f, -aboveRail), THROW_HAND_RELIEF, tossing)

        fun shift(): Offset {
            var offset = Offset.Zero
            for (face in faces) offset += face.shift()
            return offset * share
        }

        fun position(pixel: Offset): Offset {
            if (faces.isEmpty()) return rest
            val p = pixel + shift()
            return group.point(p.x, p.y)
        }
    }

    private val joints = mesh.points.map { Joint(it) }
    private val cuff = arm?.let { Joint(it.wave.cuff) }

    fun draw(scope: DrawScope, elapsed: Double, lookShift: Offset) {
        val wake = smoothstep(0f, .85f, elapsed.toFloat())
        for (listener in listeners) listener.update(elapsed, wake)
        val hand = toss?.handDisplacement(toss.angle(elapsed)) ?: Offset.Zero
        mesh.draw(scope) { i, pixel ->
            val joint = joints[i]
            joint.position(pixel) + hand * joint.tossing + lookShift * joint.relief
        }
        if (arm != null && cuff != null) {
            val shift = cuff.shift()
            val parallax = lookShift * cuff.relief
            arm.draw(scope, elapsed) { p -> group.point(p.x + shift.x, p.y + shift.y) + parallax }
        }
    }
}

internal class BalconyAudience(atlas: ImageBitmap) {
    private val groups = BalconyGroup.entries.map { BalconyFigures(atlas, it) }

    fun draw(scope: DrawScope, wall: PaintedPlane, elapsed: Double, lookShift: Offset) {
        scope.withTransform({ transform(wall.matrix) }) {
            for (figures in groups) {
                if (wall.visible(figures.group.bounds, size)) figures.draw(this, elapsed, lookShift)
            }
        }
    }
}
