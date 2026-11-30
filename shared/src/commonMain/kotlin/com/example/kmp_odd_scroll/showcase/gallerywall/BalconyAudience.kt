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
private const val RAIL_Y = 940f

private enum class BalconyGroup(
    centerX: Int, private val width: Int, private val height: Int, private val top: Int, val heads: List<Offset>,
) {
    Family(484, 338, 422, 600, listOf(Offset(186f, 147f), Offset(350f, 247f))),
    Rose(1755, 283, 391, 618, listOf(Offset(170f, 118f))),
    Friends(3770, 373, 497, 522, listOf(Offset(159f, 158f), Offset(297f, 169f))),
    Gentleman(1035, 241, 351, 664, listOf(Offset(206f, 92f))),
    Blue(3100, 300, 397, 606, listOf(Offset(202f, 143f))),
    Trio(2470, 436, 524, 508, listOf(Offset(123f, 165f), Offset(210f, 220f), Offset(302f, 122f))),
    Fan(1242, 233, 336, 664, listOf(Offset(211f, 111f))),
    Couple(4505, 375, 466, 567, listOf(Offset(177f, 160f), Offset(329f, 201f)));

    private val left = centerX - width / 2f - 1314f
    val visibleRows = ((RAIL_Y - top) * CELL / height).toInt()

    // The listeners lean out from the rail. Reproject their nearer heads and
    // shoulders onto the registered facade so the outer bays keep their shape
    // on a steep upward look. Petals use this same projection at the fingertips.
    fun point(x: Float, y: Float): Offset {
        val sceneX = (left + width * x / CELL) * PORTRAIT_SCALE
        val sceneY = (top + height * y / CELL) * PORTRAIT_SCALE
        val inverseDepth = 1f + .40f * (RAIL_Y * PORTRAIT_SCALE - sceneY) / COURTYARD_FOCAL
        return Offset(courtyardEye.x + (sceneX - courtyardEye.x) * inverseDepth, sceneY)
    }

    val bounds = Rect(
        minOf(left * PORTRAIT_SCALE, point(0f, 0f).x), top * PORTRAIT_SCALE,
        maxOf((left + width) * PORTRAIT_SCALE, point(CELL.toFloat(), 0f).x), RAIL_Y * PORTRAIT_SCALE,
    )
}

/** One turn of the forearm carries both its painted fingers and their handful of petals. */
internal enum class BalconyToss(
    private val elbow: Offset, private val wrist: Offset, private val fingers: Offset,
    val releaseTime: Double, private val releaseAngle: Float,
) {
    Rose(BalconyGroup.Rose.point(275f, 305f), BalconyGroup.Rose.point(351f, 247f),
        BalconyGroup.Rose.point(434f, 280f), .85, -12f),
    Blue(BalconyGroup.Blue.point(302f, 301f), BalconyGroup.Blue.point(349f, 302f),
        BalconyGroup.Blue.point(432f, 300f), 5.35, 13f);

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

/** Animate the cutouts in scene coordinates, with the stone rail occluding their lower bodies. */
private class BalconyFigures(atlas: ImageBitmap, val group: BalconyGroup) {
    private val toss = when (group) {
        BalconyGroup.Rose -> BalconyToss.Rose
        BalconyGroup.Blue -> BalconyToss.Blue
        else -> null
    }
    private val atlasX = group.ordinal % 4 * CELL
    private val atlasY = group.ordinal / 4 * CELL
    private val mesh = PaintedMesh(atlas, 0, 0, spacing = 22,
        source = IntRect(atlasX, atlasY, atlasX + CELL, atlasY + group.visibleRows))
    private val rest = mesh.points.map { group.point(it.x, it.y) }
    private val movement = Array(group.heads.size) { Offset.Zero }

    private class Weight(val head: Int, val nod: Float, val arm: Float)

    private val weights = mesh.points.mapIndexed { i, pixel ->
        val index = group.heads.indices.minBy { (group.heads[it] - pixel).getDistanceSquared() }
        val delta = pixel - group.heads[index]
        val radius = Offset(delta.x / 87f, delta.y / 120f).getDistance()
        val arm = toss?.armWeight(rest[i]) ?: 0f
        Weight(index, (1f - smoothstep(.36f, 1f, radius)) * (1f - arm), arm)
    }

    fun draw(scope: DrawScope, elapsed: Double) {
        val t = (elapsed % 3600.0).toFloat()
        val wake = smoothstep(0f, .65f, t)
        for (i in movement.indices) {
            val phase = group.ordinal * 1.7f + i * 2.3f
            movement[i] = Offset(1.15f * sin(t * 1.14f + phase), .85f * sin(t * 1.48f + phase)) * wake
        }
        val hand = toss?.handDisplacement(toss.angle(elapsed)) ?: Offset.Zero
        mesh.draw(scope) { i, _ ->
            val w = weights[i]
            rest[i] + movement[w.head] * w.nod + hand * w.arm
        }
    }
}

internal class BalconyAudience(atlas: ImageBitmap) {
    private val groups = BalconyGroup.entries.map { BalconyFigures(atlas, it) }

    fun draw(scope: DrawScope, wall: PaintedPlane, elapsed: Double) {
        scope.withTransform({ transform(wall.matrix) }) {
            for (figures in groups) {
                if (wall.visible(figures.group.bounds, size)) figures.draw(this, elapsed)
            }
        }
    }
}
