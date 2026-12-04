package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep

private const val APPROACH_END = 0.43f
private const val REVEAL_END = 0.53f
private const val THROUGH_FRAME = 0.85f

/** Moves the outer room and its frame together, then reveals the room through the opening. */
internal class PaintingEntry private constructor(
    viewport: IntSize,
    private val frame: Size,
    private val aperture: Rect,
    image: Size,
) {
    companion object {
        fun chess(viewport: IntSize) = PaintingEntry(
            viewport, chessFrameSize, chessPhotoInFrame, Size(PHOTO_W, PHOTO_H),
        )

        fun study(viewport: IntSize, image: Size): PaintingEntry {
            val border = image.width * MUSIC_FRAME_BORDER
            val aperture = Rect(Offset(border, border), image)
            return PaintingEntry(viewport, aperture.inflate(border).size, aperture, image)
        }
    }

    private val width = viewport.width.toFloat()
    private val height = viewport.height.toFloat()
    // Fit the whole frame, including the moulding, at the same inspection distance.
    private val scale = minOf(
        .72f * width * aperture.width / (frame.width * image.width),
        .58f * height * aperture.height / (frame.height * image.height),
    )
    private val center = Offset(width / 2f, height / 2f)
    val photo = Rect(
        center.x - image.width * scale / 2f, center.y - image.height * scale / 2f,
        center.x + image.width * scale / 2f, center.y + image.height * scale / 2f,
    )
    private val throughScale = if (scale > 0f) maxOf(width / photo.width, height / photo.height) * 1.12f else 1f
    private val quad = FloatArray(8)
    private val fromFrame = Matrix()
    private val toOpening = Matrix()
    private val outerTransform = Matrix()
    private val revealPaint = Paint()

    fun opening(progress: Float): Rect {
        val expansion = lerp(1f, throughScale, smoothstep(REVEAL_END, THROUGH_FRAME, progress))
        val halfWidth = photo.width * expansion / 2f
        val halfHeight = photo.height * expansion / 2f
        return Rect(center.x - halfWidth, center.y - halfHeight, center.x + halfWidth, center.y + halfHeight)
    }

    fun drawOuter(scope: DrawScope, entry: List<Offset>, progress: Float, focus: PaintingFocus, drawOuter: DrawScope.() -> Unit) {
        if (progress >= THROUGH_FRAME) return
        if (progress <= 0f || scale <= 0f) {
            scope.drawOuter()
            return
        }
        for (i in entry.indices) {
            quad[2 * i] = entry[i].x * width
            quad[2 * i + 1] = entry[i].y * height
        }
        if (!quadMatrix(quad, frame.width, frame.height, fromFrame)) {
            scope.drawOuter()
            return
        }
        fromFrame.invert()

        val approach = smoothstep(0f, APPROACH_END, progress)
        val opening = opening(progress)
        val frameScaleX = opening.width / aperture.width
        val frameScaleY = opening.height / aperture.height
        val left = opening.left - aperture.left * frameScaleX
        val top = opening.top - aperture.top * frameScaleY
        for (i in entry.indices) {
            val x = if (i == 0 || i == 3) left else left + frame.width * frameScaleX
            val y = if (i < 2) top else top + frame.height * frameScaleY
            quad[2 * i] = lerp(quad[2 * i], x, approach)
            quad[2 * i + 1] = lerp(quad[2 * i + 1], y, approach)
        }
        if (!quadMatrix(quad, frame.width, frame.height, toOpening)) {
            scope.drawOuter()
            return
        }
        outerTransform.setFrom(fromFrame)
        outerTransform *= toOpening
        focus.draw(scope, approach, Rect(Offset.Zero, frame), toOpening) {
            clipRect { withTransform({ transform(outerTransform) }, drawOuter) }
        }
    }

    /** The gallery study stays still through the reveal. Its opening grows as the eye crosses the frame. */
    fun stepFromStudy(scope: DrawScope, progress: Float, image: ImageBitmap, room: DrawScope.(Rect, Float) -> Unit) {
        if (progress <= 0f || scale <= 0f) return
        if (progress >= 1f) {
            scope.room(photo, 1f)
            return
        }
        val walk = smoothstep(REVEAL_TO, 1f, progress)
        val remaining = (1f - walk / .62f).coerceAtLeast(.01f)
        val halfWidth = photo.width / (2f * remaining)
        val halfHeight = photo.height / (2f * remaining)
        val reveal = paintingReveal(progress)
        with(scope) {
            drawRect(Color(0xFF151310), alpha = veil(progress))
            clipRect(center.x - halfWidth, center.y - halfHeight, center.x + halfWidth, center.y + halfHeight) {
                room(photo, walk)
                if (reveal < 1f) paintAt(image, photo, 1f - reveal)
            }
        }
    }

    fun draw(scope: DrawScope, progress: Float, drawRoom: DrawScope.(photo: Rect, walk: Float) -> Unit) {
        if (progress <= APPROACH_END || scale <= 0f) return
        val bounds = opening(progress)
        val reveal = smoothstep(APPROACH_END, REVEAL_END, progress)
        val walk = smoothstep(REVEAL_END, 1f, progress)
        scope.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
            if (reveal == 1f) {
                drawRoom(photo, walk)
            } else {
                // Only blend while the two views are registered to the same opening.
                drawIntoCanvas { canvas ->
                    revealPaint.alpha = reveal
                    canvas.saveLayer(bounds, revealPaint)
                    drawRoom(photo, walk)
                    canvas.restore()
                }
            }
        }
    }
}
