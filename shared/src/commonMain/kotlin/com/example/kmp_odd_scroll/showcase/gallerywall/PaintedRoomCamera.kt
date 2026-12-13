package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.frameRate
import kotlinx.coroutines.flow.first
import kotlin.math.cos
import kotlin.math.sin

/** Drags and scrolls share the room's sensitivity and damped follow. */
internal class RoomGaze(
    val forwardPitch: Float,
    yawLimit: Float,
    val minPitch: Float,
    val maxPitch: Float,
    maxYaw: Float = yawLimit,
    private val sensitivity: Float = 1f,
) {
    var minYaw = -yawLimit
        private set
    var maxYaw = maxYaw
        private set
    var direction by mutableStateOf(Offset(0f, forwardPitch))
        private set
    private var target by mutableStateOf(direction)

    fun setYawLimits(min: Float, max: Float) {
        minYaw = min
        maxYaw = max
        // A wider viewport can put both the eye and a pending drag past the new stop.
        direction = direction.copy(x = direction.x.coerceIn(min, max))
        target = target.copy(x = target.x.coerceIn(min, max))
    }

    fun aim(yaw: Float, pitch: Float) {
        target = Offset(yaw.coerceIn(minYaw, maxYaw), pitch.coerceIn(minPitch, maxPitch))
    }

    fun drag(delta: Offset, focal: Float) {
        val turn = delta * sensitivity / focal
        aim(target.x - turn.x, target.y + turn.y)
    }

    fun hold() { target = direction }

    fun faceForward() {
        direction = Offset(0f, forwardPitch)
        target = direction
    }

    suspend fun follow() {
        while (true) {
            snapshotFlow { target }.first { it != direction }
            var last = 0L
            while (direction != target) {
                withFrameNanos { now ->
                    val dt = if (last == 0L) 16.67f else ((now - last) / 1_000_000f).coerceIn(1f, 50f)
                    val goal = target
                    val gap = goal - direction
                    direction = if (gap.getDistanceSquared() < 1e-8f) goal else direction + gap * frameRate(LOOK_EASE, dt)
                    last = now
                }
            }
        }
    }
}

private data class Ray(val x: Float, val y: Float, val z: Float) {
    operator fun times(amount: Float) = Ray(x * amount, y * amount, z * amount)
    operator fun minus(other: Ray) = Ray(x - other.x, y - other.y, z - other.z)
}

/** World ray through pixel (u,v) = origin + u * across + v * down. */
internal class PaintedPlane private constructor(
    private val origin: Ray, private val across: Ray, private val down: Ray,
) {
    val matrix = Matrix()

    companion object {
        fun study(cx: Float, cy: Float, focal: Float, yaw: Float = 0f): PaintedPlane {
            val c = cos(yaw)
            val s = sin(yaw)
            val across = Ray(c / focal, 0f, -s / focal)
            val down = Ray(0f, -1f / focal, 0f)
            return PaintedPlane(Ray(s, 0f, c) - across * cx - down * cy, across, down)
        }

        fun cubeFaces(side: Int): List<PaintedPlane> {
            val faces = listOf(
                Triple(Ray(0f, 0f, 1f), Ray(1f, 0f, 0f), Ray(0f, -1f, 0f)),
                Triple(Ray(1f, 0f, 0f), Ray(0f, 0f, -1f), Ray(0f, -1f, 0f)),
                Triple(Ray(0f, 0f, -1f), Ray(-1f, 0f, 0f), Ray(0f, -1f, 0f)),
                Triple(Ray(-1f, 0f, 0f), Ray(0f, 0f, 1f), Ray(0f, -1f, 0f)),
                Triple(Ray(0f, 1f, 0f), Ray(1f, 0f, 0f), Ray(0f, 0f, 1f)),
                Triple(Ray(0f, -1f, 0f), Ray(1f, 0f, 0f), Ray(0f, 0f, -1f)),
            )
            return faces.map { (center, right, bottom) ->
                PaintedPlane(center - right - bottom, right * (2f / side), bottom * (2f / side))
            }
        }
    }

    fun project(camera: PaintedRoomCamera) {
        fun row(index: Int, ray: Ray) {
            val side = camera.cosYaw * ray.x - camera.sinYaw * ray.z
            val ahead = camera.sinYaw * ray.x + camera.cosYaw * ray.z
            val up = camera.cosPitch * ray.y - camera.sinPitch * ahead
            val depth = camera.sinPitch * ray.y + camera.cosPitch * ahead
            matrix[index, 0] = camera.center.x * depth + camera.focal * side
            matrix[index, 1] = camera.center.y * depth - camera.focal * up
            matrix[index, 3] = depth
        }
        row(0, across)
        row(1, down)
        row(3, origin)
    }

    private fun depth(x: Float, y: Float) = matrix[3, 3] + x * matrix[0, 3] + y * matrix[1, 3]

    fun inFront(point: Offset) = depth(point.x, point.y) > .001f

    fun visibleCenter(rect: Rect, viewport: Size): Boolean {
        val p = rect.center
        return depth(p.x, p.y) > .001f && matrix.map(p) in Rect(Offset.Zero, viewport)
    }

    /** Reject a whole face only when all four corners lie outside one frustum plane. */
    fun visible(rect: Rect, size: Size): Boolean {
        var outside = 31
        for (i in 0..3) {
            val x = if (i and 1 == 0) rect.left else rect.right
            val y = if (i < 2) rect.top else rect.bottom
            val w = depth(x, y)
            val sx = matrix[3, 0] + x * matrix[0, 0] + y * matrix[1, 0]
            val sy = matrix[3, 1] + x * matrix[0, 1] + y * matrix[1, 1]
            var mask = if (w <= 0f) 1 else 0
            if (sx < 0f) mask = mask or 2
            if (sx > size.width * w) mask = mask or 4
            if (sy < 0f) mask = mask or 8
            if (sy > size.height * w) mask = mask or 16
            outside = outside and mask
        }
        return outside == 0
    }
}

/** Rectilinear camera shared by the environment, its animated paint and its hit surfaces. */
internal class PaintedRoomCamera(private val atlas: ImageBitmap) {
    private val gutter = 16 // Matches build_room_cubes.py for both rooms.
    private val stride = atlas.width / 3
    private val side = stride - 2 * gutter
    private val faces = PaintedPlane.cubeFaces(side)
    // The gutter continues the same world rays onto both faces of each seam.
    // Leave its outermost texel for bilinear filtering at the edge of the atlas tile.
    private val inset = 1
    private val start = inset - gutter
    private val drawStart = IntOffset(start, start)
    private val tile = IntSize(stride - 2 * inset, stride - 2 * inset)
    private val bounds = Rect(start.toFloat(), start.toFloat(), (start + tile.width).toFloat(), (start + tile.height).toFloat())
    var focal = 1f
        private set
    var center = Offset.Zero
        private set
    var cosYaw = 1f
        private set
    var sinYaw = 0f
        private set
    var cosPitch = 1f
        private set
    var sinPitch = 0f
        private set

    fun place(center: Offset, focal: Float, yaw: Float, pitch: Float) {
        this.center = center
        this.focal = focal
        cosYaw = cos(yaw)
        sinYaw = sin(yaw)
        cosPitch = cos(pitch)
        sinPitch = sin(pitch)
    }

    fun recenter(at: Offset) { center = at }

    fun draw(scope: DrawScope) {
        for ((i, face) in faces.withIndex()) {
            face.project(this)
            if (face.visible(bounds, scope.size)) scope.withTransform({ transform(face.matrix) }) {
                drawImage(atlas, srcOffset = IntOffset(i % 3 * stride + inset, i / 3 * stride + inset),
                    srcSize = tile, dstOffset = drawStart, dstSize = tile, filterQuality = FilterQuality.Low)
            }
        }
    }
}
