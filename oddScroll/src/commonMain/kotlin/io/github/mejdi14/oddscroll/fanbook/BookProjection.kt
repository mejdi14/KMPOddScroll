package io.github.mejdi14.oddscroll.fanbook

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sign

// Angles in radians from the line of sight. At three page lengths from the
// hinge, an open leaf projects to 0.79 widths and stands 1.38 high at the rim.
private const val OPEN = 0.611f
private const val SPREAD = 0.175f
private const val CAMERA = 3f
private const val PAPER = 1024f
private val page = Size(PAPER, PAPER)
private val pixels = IntSize(PAPER.toInt(), PAPER.toInt())

// Leave headroom for the larger silhouette of a leaf passing edge-on.
internal fun pageSize(width: Float, height: Float): Float =
    minOf(width * 0.42f, height * 0.49f, maxOf(width * 0.35f, height * 0.40f))

internal class BookProjection {
    private val projection = Matrix()
    private val shape = Path().apply {
        addRoundRect(RoundRect(Rect(Offset.Zero, page), CornerRadius(0.085f * PAPER)))
    }
    private val rightFold = fold(0f, PAPER * 0.55f)
    private val leftFold = fold(PAPER, PAPER * 0.45f)
    private val light = Brush.linearGradient(
        listOf(
            Color.Transparent, Color.White.copy(alpha = 0.07f), Color.White,
            Color.White.copy(alpha = 0.13f), Color.Transparent,
        ),
        start = Offset(-0.38f * PAPER, 0.45f * PAPER),
        end = Offset(0.38f * PAPER, 0.55f * PAPER),
    )

    private fun fold(from: Float, to: Float) = Brush.horizontalGradient(
        listOf(Color(0x70000000), Color(0x30000000), Color(0x10000000), Color.Transparent),
        startX = from,
        endX = to,
    )

    fun draw(scope: DrawScope, items: List<FanBookPage>, state: FanBookScrollState, lean: Offset) =
        with(scope) {
            val side = pageSize(size.width, size.height)
            val index = state.currentIndex
            val stride = state.stride
            val depth = minOf(3, items.size / 2 - 1)
            val progress = abs(state.travel)
            val direction = if (state.travel < 0f) -1 else 1
            val yaw = lean.x * 0.055f
            val pitch = lean.y * 0.045f

            fun imageAt(i: Int) = items[i.mod(items.size)].image
            withTransform({ translate(center.x, center.y) }) {
                if (items.size == 1) {
                    val zoom = size.minDimension * 0.6f / PAPER
                    withTransform({
                        scale(zoom, zoom, Offset.Zero)
                        translate(-PAPER / 2, -PAPER / 2)
                    }) {
                        clipPath(shape) { picture(imageAt(0)) }
                    }
                    return@withTransform
                }

                // At either end of a turn every leaf lands in the exact slot
                // of its neighbour. Delay increases towards the back of the fan.
                fun fan(hand: Int) {
                    val giving = hand == direction
                    val top = if (hand > 0) index + 1 else index
                    // For a single spread the two stationary pictures stay
                    // fully opaque underneath the moving leaf.
                    if (depth == 0) {
                        val under = if (giving) top + hand * stride else top
                        leaf(imageAt(under), side, hand * OPEN + yaw, pitch)
                        return
                    }
                    val first = if (giving) 1 else 0
                    for (slot in (depth + first) downTo first) {
                        val delay = (slot - first) * 0.085f
                        val shift = smoothstep(delay, 0.72f + delay, progress)
                        val layer = if (giving) slot - shift else slot + shift
                        val opacity = 1f - smoothstep(depth.toFloat(), depth + 1f, layer)
                        if (opacity <= 0f) continue
                        leaf(
                            imageAt(top + hand * slot * stride), side,
                            hand * (OPEN + layer * SPREAD) + yaw, pitch,
                            layer, opacity,
                        )
                    }
                }
                fan(-1)
                fan(1)

                // The printed side changes as the plane passes the camera.
                // Keep the new picture upright even when returning mid-drag.
                val angle = direction * OPEN * (1f - 2f * progress) + yaw
                val front = if (direction > 0) index + 1 else index
                val back = index + direction * stride + if (direction < 0) 1 else 0
                val turning = imageAt(if (angle * direction >= 0f) front else back)
                leaf(turning, side, angle, pitch, sweep = direction * progress)
            }
        }

    private fun DrawScope.leaf(
        image: ImageBitmap,
        side: Float,
        angle: Float,
        pitch: Float,
        layer: Float = 0f,
        opacity: Float = 1f,
        sweep: Float = 0f,
    ) {
        val hand = angle.sign
        if (abs(angle) < 0.002f) return
        val z = cos(angle) * hand
        val tilt = sin(pitch)
        val upright = cos(pitch)

        // Project a square about its inner edge. The fourth column divides
        // both axes by 1 - depth / camera distance, including the hover tilt.
        projection.reset()
        projection[0, 0] = abs(sin(angle)) * side / PAPER
        projection[0, 1] = -z * tilt * side / PAPER
        projection[0, 3] = -z * upright / (CAMERA * PAPER)
        projection[1, 1] = upright * side / PAPER
        projection[1, 3] = -tilt / (CAMERA * PAPER)

        withTransform({
            translate(hand * 0.010f * side, 0f)
            transform(projection)
            translate(if (hand < 0) -PAPER else 0f, -PAPER / 2f)
        }) {
            clipPath(shape) {
                picture(image, opacity)
                if (layer > 0f) {
                    val shade = 1f - 1f / (1f + 0.78f * layer)
                    drawRect(Color.Black, size = page, alpha = shade * opacity)
                }
                drawRect(if (hand < 0) leftFold else rightFold, size = page, alpha = opacity)
                if (sweep != 0f) {
                    val strength = sin(abs(sweep) * PI.toFloat()).coerceAtLeast(0f)
                    drawRect(Color.Black, size = page, alpha = 0.26f * strength)
                    val x = PAPER * (0.5f + sweep.sign * (0.7f - 1.4f * abs(sweep)))
                    withTransform({ translate(x, 0f) }) {
                        drawRect(light, topLeft = Offset(-x, 0f), size = page, alpha = 0.44f * strength)
                    }
                }
            }
        }
    }

    private fun DrawScope.picture(image: ImageBitmap, opacity: Float = 1f) {
        val crop = minOf(image.width, image.height)
        drawImage(
            image = image,
            srcOffset = IntOffset((image.width - crop) / 2, (image.height - crop) / 2),
            srcSize = IntSize(crop, crop),
            dstSize = pixels,
            alpha = opacity,
            filterQuality = FilterQuality.Low,
        )
    }
}
