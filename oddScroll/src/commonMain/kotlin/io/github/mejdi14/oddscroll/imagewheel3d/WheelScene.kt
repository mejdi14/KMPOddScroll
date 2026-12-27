package io.github.mejdi14.oddscroll.imagewheel3d

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import io.github.mejdi14.oddscroll.internal.PI_F
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

private const val SIDE = 180
private const val RADIUS = 390f
private const val TILT = 20f * PI_F / 180f
private const val OPENING = 0.44f
private const val CAMERA = 2100f
private const val CORNER = 10f

private class Slot(val index: Int) {
    var distance = 0f
    val projection = Matrix()
    var visible = false
}

/** Camera and hit geometry are local to the canvas. No frame state goes through composition. */
internal class WheelScene(count: Int) {
    private val slots = MutableList(count) { Slot(it) }
    private val farToNear = compareByDescending<Slot> { abs(it.distance) }
    private val face = RoundRect(Rect(0f, 0f, SIDE.toFloat(), SIDE.toFloat()), CornerRadius(CORNER))
    private val outline = Path().apply { addRoundRect(face) }
    private val shadow = makeShadow()
    private val shades = Array(33) {
        ColorFilter.tint(Color.Black.copy(alpha = 0.16f * it / 32), BlendMode.SrcAtop)
    }

    fun pick(point: Offset): Int? {
        val inverse = Matrix()
        for (i in slots.indices.reversed()) {
            val slot = slots[i]
            if (!slot.visible) continue
            inverse.setFrom(slot.projection)
            inverse.invert()
            if (inverse.map(point) in face) return slot.index
        }
        return null
    }

    fun draw(scope: DrawScope, items: List<ImageWheel3DItem>, phase: Float) = with(scope) {
        val count = slots.size
        if (count == 0 || size.minDimension <= 0f) return@with
        val scale = wheelWidth(size.width, size.height) / 984f
        val origin = center - Offset(0f, if (count == 1) 0f else 20f * scale)
        for (slot in slots) {
            val delta = slot.index - phase
            slot.distance = delta - (delta / count).roundToInt() * count
        }
        slots.sortWith(farToNear)
        for (slot in slots) {
            val distance = abs(slot.distance)
            // Compress the rest of the circumference evenly and ease each leaf
            // across the opening. The last half turn meets exactly at the back.
            val remaining = (1f - distance / minOf(2.1f, count * 0.5f)).coerceAtLeast(0f)
            val gap = OPENING * (1f - remaining * remaining * remaining)
            val angle = sign(slot.distance) * (distance * (2f * PI_F - 2f * OPENING) / count + gap)
            val t = (1f - distance).coerceIn(0f, 1f)
            val open = t * t * (3f - 2f * t)
            val depth = cos(angle)
            // With two cards the opposite one would always be edge-on.
            val yaw = if (count == 2) 0f else (sign(angle) * PI_F / 2f - angle) * (1f - open)
            val image = items[slot.index].image
            slot.visible = abs(cos(yaw)) > 0.0001f && image.width > 0 && image.height > 0
            if (!slot.visible) continue

            val radius = if (count == 1) 0f else RADIUS
            slot.projection.project(
                center = origin,
                scale = scale * (if (count == 1) 2.2f else 1f),
                x = radius * sin(angle),
                y = if (count == 1) 0f else radius * depth * sin(TILT) - 13f * open,
                z = radius * depth * cos(TILT) + 100f * open,
                yaw = yaw,
                pitch = TILT * (1f - open),
                grow = 1f + 0.25f * open,
            )
            val crop = minOf(image.width, image.height)
            val shade = ((1f - depth) * 16f).roundToInt().coerceIn(shades.indices)
            withTransform({ transform(slot.projection) }) {
                drawImage(
                    image = shadow,
                    topLeft = Offset(-38f, -30f + 15f * open),
                    alpha = 0.48f + 0.52f * open,
                )
                clipPath(outline) {
                    drawImage(
                        image = image,
                        srcOffset = IntOffset((image.width - crop) / 2, (image.height - crop) / 2),
                        srcSize = IntSize(crop, crop),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(SIDE, SIDE),
                        filterQuality = FilterQuality.Medium,
                        colorFilter = if (shade == 0) null else shades[shade],
                    )
                }
            }
        }
    }
}

/** Preserve the ring's proportions while giving a portrait pane smaller side margins. */
internal fun wheelWidth(width: Float, height: Float): Float =
    minOf(width * 0.94f, maxOf(width * 0.64f, height * 0.86f), height * 1.48f)

// A local pixel (u, v) lies at origin + u * right + v * down. Bake the
// perspective divide into the fourth column so the entire image draws once.
private fun Matrix.project(
    center: Offset, scale: Float, x: Float, y: Float, z: Float,
    yaw: Float, pitch: Float, grow: Float,
) {
    val rx = cos(yaw) * grow
    val ry = sin(yaw) * sin(pitch) * grow
    val rz = sin(yaw) * cos(pitch) * grow
    val dy = cos(pitch) * grow
    val dz = -sin(pitch) * grow
    val ox = x - SIDE * 0.5f * rx
    val oy = y - SIDE * 0.5f * (ry + dy)
    val oz = z - SIDE * 0.5f * (rz + dz)
    val w = 1f - oz / CAMERA
    this[0, 0] = scale * rx - center.x * rz / CAMERA
    this[0, 1] = scale * ry - center.y * rz / CAMERA
    this[0, 3] = -rz / CAMERA
    this[1, 0] = -center.x * dz / CAMERA
    this[1, 1] = scale * dy - center.y * dz / CAMERA
    this[1, 3] = -dz / CAMERA
    this[3, 0] = scale * ox + center.x * w
    this[3, 1] = scale * oy + center.y * w
    this[3, 3] = w
}

// One soft contact shadow reused by every card, including the raised center.
private fun makeShadow(): ImageBitmap {
    val bitmap = ImageBitmap(256, 256)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(256f, 256f)) {
        repeat(30) { i ->
            val spread = i * 1.4f - 8f
            val side = SIDE + spread * 2f
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.012f * (1f - i / 30f)),
                topLeft = Offset(38f - spread, 38f - spread),
                size = Size(side, side),
                cornerRadius = CornerRadius(CORNER + spread),
            )
        }
    }
    return bitmap
}
