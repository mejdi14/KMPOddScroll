package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

internal class ChessClarity(plate: ImageBitmap, private val atlas: ImageBitmap) {
    private val field = Path().apply {
        moveTo(paintedGridCorners[0], paintedGridCorners[1])
        for (i in 2 until paintedGridCorners.size step 2) lineTo(paintedGridCorners[i], paintedGridCorners[i + 1])
        close()
    }
    // Include the two-pixel sampling radius beyond the perimeter of the board.
    private val patch = field.getBounds().inflate(3f)
    private val origin = IntOffset(patch.left.toInt(), patch.top.toInt())
    private val board = edgeContrast(plate, origin.x, origin.y,
        patch.right.toInt() + 1 - origin.x, patch.bottom.toInt() + 1 - origin.y)
    private val pieces = edgeContrast(atlas)

    fun drawBoard(scope: DrawScope, strength: Float) {
        if (strength <= 0f) return
        scope.clipPath(field) {
            drawImage(board, dstOffset = origin, alpha = strength, blendMode = BlendMode.Overlay,
                filterQuality = FilterQuality.Medium)
        }
    }

    fun piecePaint(strength: Float) = ChessPiecePaint(atlas, pieces, strength)
}

internal class ChessPiecePaint(
    private val atlas: ImageBitmap,
    private val detail: ImageBitmap? = null,
    private val strength: Float = 0f,
) {
    fun draw(scope: DrawScope, origin: IntOffset, size: IntSize, tint: ColorFilter?) = with(scope) {
        drawImage(atlas, srcOffset = origin, srcSize = size, dstSize = size,
            colorFilter = tint, filterQuality = FilterQuality.Medium)
        if (detail != null && strength > 0f) {
            drawImage(detail, srcOffset = origin, srcSize = size, dstSize = size, alpha = strength,
                blendMode = BlendMode.Overlay, filterQuality = FilterQuality.Medium)
        }
    }
}

// Cache a small unsharp mask in source pixels. In Overlay, middle grey is neutral.
// Limit the deviation to keep the painted edges soft even at the end of the zoom.
private const val MAX_CONTRAST = 17

private fun edgeContrast(
    image: ImageBitmap, left: Int = 0, top: Int = 0, width: Int = image.width, height: Int = image.height,
): ImageBitmap {
    val pixels = IntArray(width * height)
    image.readPixels(pixels, left, top, width, height)
    val luma = IntArray(pixels.size) { i ->
        val rgb = pixels[i]
        (54 * (rgb shr 16 and 255) + 183 * (rgb shr 8 and 255) + 19 * (rgb and 255)) shr 8
    }
    val near = intArrayOf(-1, 1, -width, width)
    val far = intArrayOf(-2, 2, -2 * width, 2 * width, -width - 1, -width + 1, width - 1, width + 1)
    fun average(i: Int, neighbors: IntArray): Float {
        var sum = 0
        var weight = 0
        for (offset in neighbors) {
            val j = i + offset
            // Transparent texels around a cutout carry no pigment.
            val coverage = pixels[j] ushr 24
            sum += luma[j] * coverage
            weight += coverage
        }
        return if (weight == 0) luma[i].toFloat() else sum.toFloat() / weight
    }
    val tones = Array(2 * MAX_CONTRAST + 1) { mutableListOf<Offset>() }
    for (y in 2 until height - 2) for (x in 2 until width - 2) {
        val i = y * width + x
        val alpha = pixels[i] ushr 24
        if (alpha == 0) continue
        // A lightly smoothed center keeps isolated specks softer than a continuous brush edge.
        val highPass = .65f * luma[i] + .35f * average(i, near) - average(i, far)
        val edge = (highPass * .78f).coerceIn(-MAX_CONTRAST.toFloat(), MAX_CONTRAST.toFloat())
        val tone = (edge * (alpha / 255f)).roundToInt()
        if (tone != 0) tones[MAX_CONTRAST + tone].add(Offset(x + .5f, y + .5f))
    }
    val result = ImageBitmap(width, height)
    val canvas = Canvas(result)
    val paint = Paint().apply {
        isAntiAlias = false
        strokeWidth = 1f
    }
    for ((index, points) in tones.withIndex()) {
        if (points.isEmpty()) continue
        val gray = 128 + index - MAX_CONTRAST
        paint.color = Color(gray, gray, gray)
        canvas.drawPoints(PointMode.Points, points, paint)
    }
    return result
}
