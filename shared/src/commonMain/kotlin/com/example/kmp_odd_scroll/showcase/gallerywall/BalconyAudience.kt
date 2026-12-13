package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntRect
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep

// Positions in the wide facade study. Each cutout is painted looking up from
// the courtyard. Its height on the wall allows for foreshortening from below.
private const val CELL = 448
private const val CELL_HEIGHT = 512
private const val LEDGE_ROW = 416f
internal const val THROW_HAND_RELIEF = .08f
// Project the cap and the midpoint of the seven bays onto the same
// study plane as the hands and petals. The cap is 287 px above the fascia.
private const val RAIL_Y = 2784f - (2784f - 500f + 1227f - 940f) / BALCONY_Z
private const val BAY_CENTER = (135f + 4875f) / 2f
private const val RAIL_CENTER = 1132f + (BAY_CENTER - 2446f) / BALCONY_Z

internal enum class BalconyGroup(
    val slot: Int, centerX: Int, studyWidth: Int, studyHeight: Int, val faces: List<PaintedFace>,
    val wave: BalconyWave? = null,
) {
    Family(0, 484, 338, 422, listOf(PaintedFace(287, 173, 283, 201, 42), PaintedFace(333, 271, 333, 293, 32)), BalconyWave.Boy),
    Rose(1, 1755, 283, 391, listOf(PaintedFace(206, 146, 201, 174, 43))),
    Friends(2, 3770, 373, 497, listOf(PaintedFace(80, 192, 86, 219, 39), PaintedFace(199, 171, 205, 201, 43)), BalconyWave.Friend),
    Gentleman(3, 1035, 255, 367, listOf(PaintedFace(309, 243, 299, 290, 49))),
    Blue(4, 3100, 333, 436, listOf(PaintedFace(264, 187, 279, 211, 40))),
    Fan(6, 1242, 233, 336, listOf(PaintedFace(379, 214, 362, 248, 43))),
    Couple(7, 4505, 375, 466, listOf(PaintedFace(88, 253, 102, 284, 43), PaintedFace(251, 247, 266, 273, 37)), BalconyWave.Woman);

    private val width = studyWidth * BALCONY_WIDTH_SCALE
    private val height = studyHeight * 1.5f / BALCONY_Z
    private val left = RAIL_CENTER + (centerX - BAY_CENTER) * BALCONY_WIDTH_SCALE - width / 2f

    // The listeners lean out from the rail. Reproject their nearer heads and
    // shoulders onto the registered facade so the outer bays keep their shape
    // on a steep upward look. Petals use this same projection at the fingertips.
    fun point(x: Float, y: Float): Offset {
        val sceneX = (left + width * x / CELL) * PORTRAIT_SCALE
        val rise = height * (LEDGE_ROW - y) / CELL * PORTRAIT_SCALE
        val sceneY = RAIL_Y * PORTRAIT_SCALE - rise
        val inverseDepth = 1f + .36f * rise.coerceAtLeast(0f) / COURTYARD_FOCAL
        return Offset(courtyardEye.x + (sceneX - courtyardEye.x) * inverseDepth, sceneY)
    }

    val bounds = Rect(
        minOf(left * PORTRAIT_SCALE, point(0f, 0f).x), point(0f, 0f).y,
        maxOf((left + width) * PORTRAIT_SCALE, point(CELL.toFloat(), 0f).x), point(0f, CELL_HEIGHT.toFloat()).y,
    ).inflate(38f) // Include the extended hand beyond the edge of the atlas cell.
}

/** The atlas registers resting elbows to the stone cap; fingers and cuffs can hang over it. */
private class BalconyFigures(atlas: ImageBitmap, val group: BalconyGroup) {
    private val toss = BalconyToss.entries.firstOrNull { it.group == group }
    private val atlasX = group.slot % 4 * CELL
    private val atlasY = group.slot / 4 * CELL_HEIGHT
    private val mesh = PaintedMesh(atlas, 0, 0, spacing = 12,
        source = IntRect(atlasX, atlasY, atlasX + CELL, atlasY + CELL_HEIGHT))
    private val listeners = group.faces.mapIndexed { i, face -> ListenerMotion(face, group.slot * 3 + i) }
    private val reach = if (group == BalconyGroup.Rose) BasketReach(atlas) else null
    private val basket = if (group == BalconyGroup.Blue) {
        PaintedMesh(atlas, 12, 343, spacing = 12, source = IntRect(1347, 1027, 1451, 1100))
    } else null
    private val arm = group.wave?.let { WavingArm(atlas, it) }

    private inner class Joint(pixel: Offset) {
        private val rest = group.point(pixel.x, pixel.y)
        val faces = listeners.map { FaceInfluence(it, pixel, LEDGE_ROW) }.filter { it.weight > 0f }.toTypedArray()
        private val totalWeight = faces.fold(0f) { sum, face -> sum + face.weight }
        private val throwWeights = toss?.weights(pixel)
        private val tossing = throwWeights?.hand ?: 0f
        private val share = (1f - tossing) / totalWeight.coerceAtLeast(1f)
        val aboveRail = LEDGE_ROW - pixel.y
        val relief = lerp(-.055f * smoothstep(0f, 85f, aboveRail) +
            .10f * totalWeight.coerceAtMost(1f) + .045f * smoothstep(0f, 30f, -aboveRail), THROW_HAND_RELIEF, tossing)

        fun shift(): Offset {
            var offset = Offset.Zero
            for (face in faces) offset += face.shift()
            return offset * share
        }

        fun position(pixel: Offset, pose: ThrowPose?): Offset {
            if (pose == null && faces.isEmpty()) return rest
            val p = pixel + shift()
            val moved = if (pose != null && throwWeights != null) pose.move(p, throwWeights) else p
            return group.point(moved.x, moved.y)
        }
    }

    private val joints = mesh.points.map { Joint(it) }
    private val cuff = arm?.let { Joint(it.wave.cuff) }

    fun draw(scope: DrawScope, elapsed: Double, tossSeconds: Double, lookShift: Offset) {
        val wake = smoothstep(0f, .85f, elapsed.toFloat())
        val pose = toss?.pose(toss.timeFromRelease(tossSeconds))
        val idle = wake * (1f - .85f * (pose?.attention ?: 0f))
        for (listener in listeners) listener.update(elapsed, idle)
        val handShift = lookShift * THROW_HAND_RELIEF
        basket?.draw(scope) { _, p -> group.point(p.x, p.y) + handShift }
        mesh.draw(scope) { i, pixel ->
            val joint = joints[i]
            joint.position(pixel, pose) + lookShift * joint.relief
        }
        if (pose != null) reach?.draw(scope, pose, handShift)
        if (arm != null && cuff != null) {
            val shift = cuff.shift()
            val parallax = lookShift * cuff.relief
            arm.draw(scope, elapsed) { p -> group.point(p.x + shift.x, p.y + shift.y) + parallax }
        }
    }
}

internal class BalconyAudience(atlas: ImageBitmap) {
    private val groups = BalconyGroup.entries.map { BalconyFigures(atlas, it) }

    fun draw(scope: DrawScope, wall: PaintedPlane, elapsed: Double, tossSeconds: Double, lookShift: Offset) {
        scope.withTransform({ transform(wall.matrix) }) {
            for (figures in groups) {
                if (wall.visible(figures.group.bounds, size)) figures.draw(this, elapsed, tossSeconds, lookShift)
            }
        }
    }
}
