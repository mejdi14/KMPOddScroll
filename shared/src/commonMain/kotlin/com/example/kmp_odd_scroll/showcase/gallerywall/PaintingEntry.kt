package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep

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
    val studyFrame = Rect(
        photo.left - aperture.left * photo.width / aperture.width,
        photo.top - aperture.top * photo.height / aperture.height,
        photo.right + (frame.width - aperture.right) * photo.width / aperture.width,
        photo.bottom + (frame.height - aperture.bottom) * photo.height / aperture.height,
    )
    private val quad = FloatArray(8)
    private val fromFrame = Matrix()
    private val toOpening = Matrix()
    private val outerTransform = Matrix()
    private val revealPaint = Paint()

    fun drawOuter(scope: DrawScope, entry: List<Offset>, progress: Float, focus: PaintingFocus, drawOuter: DrawScope.() -> Unit) {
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

        val approach = smoothstep(0f, 1f, progress)
        for (i in entry.indices) {
            val x = if (i == 0 || i == 3) studyFrame.left else studyFrame.right
            val y = if (i < 2) studyFrame.top else studyFrame.bottom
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
    fun stepFromStudy(scope: DrawScope, progress: Float, room: DrawScope.(Rect, Float) -> Unit) {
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
            // Keep the inspected artwork visible under the room during the crossfade.
            clipRect(photo.left, photo.top, photo.right, photo.bottom, clipOp = ClipOp.Difference) {
                drawRect(Color(0xFF151310), alpha = veil(progress))
            }
            if (reveal <= 0f) return
            clipRect(center.x - halfWidth, center.y - halfHeight, center.x + halfWidth, center.y + halfHeight) {
                if (reveal == 1f) {
                    room(photo, walk)
                } else {
                    drawIntoCanvas { canvas ->
                        revealPaint.alpha = reveal
                        canvas.saveLayer(photo, revealPaint)
                        room(photo, walk)
                        canvas.restore()
                    }
                }
            }
        }
    }
}
