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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow

internal class ChessRoomViews(val room: ImageBitmap, val musicians: ImageBitmap, arm: ImageBitmap) {
    val replyHand = ChessReplyHand(arm)
}

// Panorama eye (2530, 558) minus the native Lavery crop origin (1600, 724).
// This pinhole is shared with scripts/museum/build_room_cubes.py.
private const val FRONT_FOCAL = 2345f
private val photoEye = Offset(930f, -166f)
private val photoBounds = Rect(0f, 0f, PHOTO_W, PHOTO_H)
private val forwardView = Offset(960f, 300f)
private val boardArea = Rect(697f, 812f, 1179f, 1129f)

// The gilt frame's inner corners projected onto the right-facing wall study.
private const val WALL_FOCAL = 1000f
private val wallYaw = (PI / 2).toFloat()
private val musicFrame = Rect(-1312.4f, -212.75f, -1103.0f, 92.6f)
internal val musicYaw = atan2(WALL_FOCAL, -musicFrame.center.x)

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
    private val forward = PaintedPlane.study(photoEye.x, photoEye.y, FRONT_FOCAL)
    private val rightWall = PaintedPlane.study(0f, 0f, WALL_FOCAL, wallYaw)
    private val fade = Paint()
    private val screenToPaint = Matrix()
    private val screenToWall = Matrix()
    fun toPaint(point: Offset) = screenToPaint.map(point)
    fun hitsMusic(point: Offset): Boolean {
        val pixel = screenToWall.map(point)
        return pixel in musicFrame && rightWall.inFront(pixel)
    }
    fun seesBoard(size: Size) = forward.visibleCenter(boardArea, size)
    fun seesMusic(size: Size): Boolean {
        if (!rightWall.visibleCenter(musicFrame, size)) return false
        // On a wide pane the portrait can peek in while the player still faces the board.
        val x = rightWall.matrix.map(musicFrame.center).x
        return abs(x - size.width / 2f) <= size.width * .32f
    }
    val focal get() = camera.focal

    fun place(size: Size, photo: Rect, walk: Float, gaze: Offset, board: Float, inspect: Float, study: Rect) {
        val entryScale = photo.width / PHOTO_W
        val entryCenter = photo.topLeft + photoEye * entryScale
        val roomFocal = maxOf(.48f * size.width, minOf(1.13f * size.height, 1.52f * size.width))
        // Frame the players straight ahead, then lift the sightline to the wall
        // as the visitor turns so a horizontal drag reveals the whole portrait.
        val facePlayers = 1f - smoothstep(.08f, musicYaw, abs(gaze.x))
        val roomCenter = size.center + (photoEye - forwardView) * (roomFocal / FRONT_FOCAL * facePlayers)
        val center = lerpPoint(entryCenter, roomCenter, walk)
        val focal = lerp(FRONT_FOCAL * entryScale, roomFocal, walk)
        val yaw = gaze.x * walk
        val pitch = gaze.y * walk
        camera.place(center, focal, yaw, pitch)

        // Keep the selected spot under the eye throughout the approach, including
        // when the visitor picked it near a screen edge or resized the pane.
        val approach = maxOf(board, inspect)
        if (approach > 0f) {
            val portrait = inspect > 0f
            val plane = if (portrait) rightWall else forward
            val target = if (portrait) musicFrame.center else boardArea.center
            val destination = if (portrait) study.center else size.center + Offset(0f, .04f * size.height)
            val closeFocal = if (portrait) WALL_FOCAL * study.width / musicFrame.width
                else FRONT_FOCAL * minOf(size.width * .89f / boardArea.width, size.height * .67f / boardArea.height)
            plane.project(camera)
            val from = plane.matrix.map(target)
            camera.place(Offset.Zero, focal * (closeFocal / focal).pow(approach),
                lerp(yaw, if (portrait) wallYaw else 0f, approach), pitch * (1f - approach))
            plane.project(camera)
            camera.recenter(lerpPoint(from, destination, approach) - plane.matrix.map(target))
        }
        forward.project(camera)
        rightWall.project(camera)
        screenToPaint.setFrom(forward.matrix)
        screenToPaint.invert()
        screenToWall.setFrom(rightWall.matrix)
        screenToWall.invert()
    }

    fun draw(
        scope: DrawScope, picture: ScenePicture, position: ChessPosition, focus: Float, inspect: Float,
        drawPieces: DrawScope.(ChessPiecePaint) -> Unit,
    ) = with(scope) {
        camera.draw(this)
        if (inspect > 0f && rightWall.visible(musicFrame, size)) withTransform({ transform(rightWall.matrix) }) {
            paintAt(views.musicians, musicFrame, inspect)
        }
        if (forward.visible(photoBounds, size)) {
            val puzzle = if (position.isInitialArrangement) smoothstep(0f, .35f, focus) else 1f
            withTransform({ transform(forward.matrix) }) {
                drawImage(picture.plate, filterQuality = FilterQuality.Medium)
                if (puzzle < 1f) drawOriginalChessmen(picture, 1f - puzzle)
            }
            if (puzzle > 0f && forward.visible(boardArea, size)) withOpacity(puzzle, fade) {
                withTransform({ transform(forward.matrix) }) {
                    picture.clarity.drawBoard(this, focus)
                    drawPieces(picture.clarity.piecePaint(focus))
                }
            }
        }
    }
}
