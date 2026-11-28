package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp as lerpPoint
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.pow

internal class ChessRoomViews(val room: ImageBitmap, val board: ImageBitmap, val musicians: ImageBitmap)

// Calibration of the two studies in the room cube. The board and framed canvas stay on these rays.
private const val FRONT_FOCAL = 820f
private val frontEye = Offset(784f, 380f)
private val rightEye = Offset(690f, 462f)
private const val RIGHT_FOCAL = 630f
internal val fireplaceYaw = (62.0 * PI / 180.0).toFloat()
private val musicFrame = Rect(575f, 57f, 785f, 363f)
private val boardArea = Rect(638f, 724f, 968f, 923f)
private val boardPatch = Rect(638f, 735f, 968f, 923f)
private val roomGrid = floatArrayOf(681f, 773f, 924f, 773f, 944f, 906f, 656f, 906f)

internal fun DrawScope.paintAt(image: ImageBitmap, bounds: Rect, alpha: Float = 1f) {
    withTransform({
        translate(bounds.left, bounds.top)
        scale(bounds.width / image.width, bounds.height / image.height, Offset.Zero)
    }) {
        drawImage(image, dstSize = IntSize(image.width, image.height), alpha = alpha, filterQuality = FilterQuality.Medium)
    }
}

internal inline fun DrawScope.withOpacity(alpha: Float, paint: Paint, draw: DrawScope.() -> Unit) {
    if (alpha >= 1f) draw() else if (alpha > 0f) drawIntoCanvas { canvas ->
        paint.alpha = alpha
        canvas.saveLayer(Rect(Offset.Zero, size), paint)
        draw()
        canvas.restore()
    }
}

internal class ChessInterior(private val views: ChessRoomViews) {
    private val camera = PaintedRoomCamera(views.room)
    private val forward = PaintedPlane.study(frontEye.x, frontEye.y, FRONT_FOCAL)
    private val fireplace = PaintedPlane.study(rightEye.x, rightEye.y, RIGHT_FOCAL, fireplaceYaw)
    private val fade = Paint()
    private val paintToFront = Matrix().apply {
        check(quadMatrix(paintedGridCorners, 1f, 1f, this))
        invert()
        val board = Matrix()
        check(quadMatrix(roomGrid, 1f, 1f, board))
        this *= board
    }
    private val screenToPaint = Matrix()
    private val screenToWall = Matrix()
    fun toPaint(point: Offset) = screenToPaint.map(point)
    fun hitsMusic(point: Offset): Boolean {
        val pixel = screenToWall.map(point)
        return pixel in musicFrame && fireplace.inFront(pixel)
    }
    fun seesBoard(size: Size) = forward.visibleCenter(boardArea, size)
    fun seesMusic(size: Size) = fireplace.visibleCenter(musicFrame, size)
    val focal get() = camera.focal

    fun place(size: Size, photo: Rect, walk: Float, gaze: Offset, board: Float, inspect: Float, study: Rect) {
        val entryScale = photo.width / (PHOTO_W * .67f)
        val entryCenter = photo.center + (frontEye - Offset(813f, 588f)) * entryScale
        // Keep the floor board and the higher mantel painting within a horizontal sweep.
        val roomFocal = maxOf(.23f * size.width, minOf(.79f * size.height, 1.55f * size.width))
        val center = lerpPoint(entryCenter, size.center, walk)
        val focal = lerp(FRONT_FOCAL * entryScale, roomFocal, walk)
        val yaw = gaze.x * walk
        val pitch = gaze.y * walk
        camera.place(center, focal, yaw, pitch)

        // Keep the selected spot under the eye throughout the approach, including
        // when the visitor picked it near a screen edge or resized the pane.
        val approach = maxOf(board, inspect)
        if (approach > 0f) {
            val portrait = inspect > 0f
            val plane = if (portrait) fireplace else forward
            val target = if (portrait) musicFrame.center else boardArea.center
            val destination = if (portrait) study.center else size.center + Offset(0f, .04f * size.height)
            val closeFocal = if (portrait) RIGHT_FOCAL * study.width / musicFrame.width
                else FRONT_FOCAL * minOf(size.width * .89f / boardArea.width, size.height * .67f / boardArea.height)
            plane.project(camera)
            val from = plane.matrix.map(target)
            camera.place(Offset.Zero, focal * (closeFocal / focal).pow(approach),
                lerp(yaw, if (portrait) fireplaceYaw else 0f, approach), pitch * (1f - approach))
            plane.project(camera)
            camera.recenter(lerpPoint(from, destination, approach) - plane.matrix.map(target))
        }
        forward.project(camera)
        fireplace.project(camera)
        screenToPaint.setFrom(paintToFront)
        screenToPaint *= forward.matrix
        screenToPaint.invert()
        screenToWall.setFrom(fireplace.matrix)
        screenToWall.invert()
    }

    fun draw(
        scope: DrawScope, picture: ScenePicture, position: ChessPosition, focus: Float,
        drawPieces: DrawScope.(ChessPiecePaint) -> Unit,
    ) = with(scope) {
        camera.draw(this)
        if (fireplace.visible(musicFrame, size)) withTransform({ transform(fireplace.matrix) }) {
            paintAt(views.musicians, musicFrame)
        }
        val alpha = if (position.isInitialArrangement) smoothstep(0f, .35f, focus) else 1f
        if (alpha > 0f && forward.visible(boardArea, size)) withOpacity(alpha, fade) {
            withTransform({ transform(forward.matrix) }) {
                paintAt(views.board, boardPatch)
                withTransform({ transform(paintToFront) }) {
                    picture.clarity.drawBoard(this, focus)
                    drawPieces(picture.clarity.piecePaint(focus))
                }
            }
        }
    }
}
