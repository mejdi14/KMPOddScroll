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
    centerX: Int, private val width: Int, private val height: Int, val heads: List<Offset>,
) {
    Family(484, 338, 422, listOf(Offset(267f, 133f), Offset(358f, 266f))),
    Rose(1755, 283, 391, listOf(Offset(267f, 273f))),
    Friends(3770, 373, 497, listOf(Offset(104f, 169f), Offset(230f, 155f))),
    Gentleman(1035, 255, 367, listOf(Offset(281f, 248f))),
    Blue(3100, 300, 397, listOf(Offset(246f, 223f))),
    Trio(2470, 512, 605, listOf(Offset(153f, 283f), Offset(204f, 369f), Offset(291f, 278f))),
    Fan(1242, 233, 336, listOf(Offset(354f, 228f))),
    Couple(4505, 375, 466, listOf(Offset(177f, 272f), Offset(329f, 259f)));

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
    ).inflate(4f) // Allow for the head turn and the tossing hand at the edge of the view.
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
    private val mesh = PaintedMesh(atlas, 0, 0, spacing = 22,
        source = IntRect(atlasX, atlasY, atlasX + CELL, atlasY + CELL_HEIGHT))
    private val rest = mesh.points.map { group.point(it.x, it.y) }
    private val movement = Array(group.heads.size) { Offset.Zero }

    private class Weight(val head: Int, val nod: Float, val arm: Float, val relief: Float)

    private val weights = mesh.points.mapIndexed { i, pixel ->
        val index = group.heads.indices.minBy { (group.heads[it] - pixel).getDistanceSquared() }
        val delta = pixel - group.heads[index]
        val radius = Offset(delta.x / 87f, delta.y / 120f).getDistance()
        val arm = toss?.armWeight(rest[i]) ?: 0f
        val aboveRail = LEDGE_ROW - pixel.y
        val face = 1f - smoothstep(.30f, 1f, radius)
        val nod = face * smoothstep(0f, 45f, aboveRail) * (1f - arm)
        // Signed inverse depth relative to the rail. Bodies stand back in the bay;
        // faces project forward from shoulders, and the lower fingers curl over the cap.
        val relief = -.055f * smoothstep(0f, 85f, aboveRail) +
            .10f * nod + .045f * smoothstep(0f, 30f, -aboveRail)
        Weight(index, nod, arm, lerp(relief, THROW_HAND_RELIEF, arm))
    }

    fun draw(scope: DrawScope, elapsed: Double, lookShift: Offset) {
        val t = (elapsed % 3600.0).toFloat()
        val wake = smoothstep(0f, .65f, t)
        for (i in movement.indices) {
            val phase = group.ordinal * 1.7f + i * 2.3f
            movement[i] = Offset(1.15f * sin(t * 1.14f + phase), .85f * sin(t * 1.48f + phase)) * wake
        }
        val hand = toss?.handDisplacement(toss.angle(elapsed)) ?: Offset.Zero
        mesh.draw(scope) { i, _ ->
            val w = weights[i]
            rest[i] + movement[w.head] * w.nod + hand * w.arm + lookShift * w.relief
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
