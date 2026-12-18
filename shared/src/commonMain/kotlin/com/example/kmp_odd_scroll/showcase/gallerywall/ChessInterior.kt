package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp as lerpPoint
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow

internal class ChessRoomViews(
    val room: ImageBitmap,
    val musicians: ImageBitmap,
    val arm: ImageBitmap,
    val boyWin: ImageBitmap,
)

// Three stacked crops of CHESS_WINDOW in build_room_cubes.py, including the closed sash.
internal const val BOY_WIN_FRAMES = 3
private val boyOrigin = IntOffset(632, 400)

// Panorama eye (2530, 558) minus the native Lavery crop origin (1600, 724).
// This pinhole is shared with scripts/museum/build_room_cubes.py.
private const val FRONT_FOCAL = 2345f
private val photoEye = Offset(930f, -166f)
private val photoBounds = Rect(0f, 0f, PHOTO_W, PHOTO_H)
private val forwardView = Offset(960f, 300f)
private val boardArea = Rect(697f, 812f, 1179f, 1129f)

internal fun focusedBoardWidth(width: Float, height: Float): Float =
    minOf(width * .89f, height * .67f * boardArea.width / boardArea.height)

// The gilt frame's inner corners projected onto the right-facing wall study.
private const val WALL_FOCAL = 1000f
private val wallYaw = (PI / 2).toFloat()
internal const val MUSIC_FRAME_BORDER = .11f
private val musicFrame = Rect(-262.4f, -212.75f, -53.0f, 92.6f)
internal val musicYaw = atan2(WALL_FOCAL, -musicFrame.center.x)

internal fun DrawScope.paintAt(image: ImageBitmap, bounds: Rect, alpha: Float = 1f) {
    withTransform({
        translate(bounds.left, bounds.top)
        scale(bounds.width / image.width, bounds.height / image.height, Offset.Zero)
    }) {
        drawImage(image, dstSize = IntSize(image.width, image.height), alpha = alpha, filterQuality = FilterQuality.Medium)
    }
}

/** A registered texture with an opaque center and a continuously feathered perimeter. */
internal class PaintingBackdrop(
    outer: Rect,
    margin: Rect,
    center: Rect,
    textureOrigin: Offset = Offset.Zero,
) {
    private val paint = Paint().apply { filterQuality = FilterQuality.Medium }
    private var texture: ImageBitmap? = null
    private val points = listOf(outer, margin, center).flatMap {
        listOf(it.topLeft, it.topRight, it.bottomRight, it.bottomLeft)
    }
    private val mesh = Vertices(
        VertexMode.Triangles, points, points.map { it + textureOrigin },
        List(points.size) { Color.White },
        buildList {
            for (ring in 0..1) {
                for (corner in 0..3) {
                    val a = ring * 4 + corner
                    val b = ring * 4 + (corner + 1) % 4
                    addAll(listOf(a, b, b + 4, a, b + 4, a + 4))
                }
            }
            addAll(listOf(8, 9, 10, 8, 10, 11))
        },
    )

    fun draw(scope: DrawScope, image: ImageBitmap, edgeAlpha: Float) {
        if (image !== texture) {
            texture = image
            paint.shader = ImageShader(image)
        }
        val color = ((edgeAlpha * 255f).toInt() shl 24) or 0xFFFFFF
        for (i in 0..7) mesh.colors[i] = color
        scope.drawIntoCanvas { it.drawVertices(mesh, BlendMode.Modulate, paint) }
    }
}

internal class ChessInterior(private val views: ChessRoomViews) {
    private val camera = PaintedRoomCamera(views.room)
    private val forward = PaintedPlane.study(photoEye.x, photoEye.y, FRONT_FOCAL)
    private val rightWall = PaintedPlane.study(0f, 0f, WALL_FOCAL, wallYaw)
    private val window = PaintedPlane.study(900f, 620f, 1450f, (-40 * PI / 180).toFloat())
    private val boySize = IntSize(views.boyWin.width, views.boyWin.height / BOY_WIN_FRAMES)
    private val boyBounds = Rect(boyOrigin.x.toFloat(), boyOrigin.y.toFloat(),
        (boyOrigin.x + boySize.width).toFloat(), (boyOrigin.y + boySize.height).toFloat())
    private val screenToPaint = Matrix()
    private val screenToWall = Matrix()
    // Let the repaired join show through, with room to feather into the native plate.
    private val backdrop = PaintingBackdrop(photoBounds, photoBounds.deflate(32f), photoBounds.deflate(96f))
    private var plateEdgeAlpha = 1f
    fun toPaint(point: Offset) = screenToPaint.map(point)
    val replyHand = ChessReplyHand(views.arm) { toPaint(Offset.Zero) }
    private val musicOuterFrame = musicFrame.inflate(musicFrame.width * MUSIC_FRAME_BORDER)
    fun hitsMusic(point: Offset): Boolean {
        val pixel = screenToWall.map(point)
        return pixel in musicFrame && rightWall.inFront(pixel)
    }
    fun seesBoy(size: Size) = window.visibleCenter(boyBounds, size)
    fun boardCenter(size: Size): Offset? =
        if (forward.visibleCenter(boardArea, size)) forward.matrix.map(boardArea.center) else null
    fun musicCenter(size: Size): Offset? {
        if (!rightWall.visibleCenter(musicFrame, size)) return null
        // On a wide pane the portrait can peek in while the player still faces the board.
        return rightWall.matrix.map(musicFrame.center).takeIf {
            abs(it.x - size.width / 2f) <= size.width * .32f
        }
    }
    val focal get() = camera.focal

    fun place(size: Size, photo: Rect, walk: Float, gaze: Offset, board: Float, inspect: Float, study: Rect) {
        plateEdgeAlpha = 1f - smoothstep(0f, .55f, walk)
        val entryScale = photo.width / PHOTO_W
        val entryCenter = photo.topLeft + photoEye * entryScale
        val roomFocal = maxOf(.48f * size.width, minOf(1.13f * size.height, 1.52f * size.width))
        // Frame the players straight ahead, then lift the sightline to the wall
        // as the visitor turns so a horizontal drag reveals the whole portrait.
        val facePlayers = 1f - smoothstep(.08f, .79f, abs(gaze.x))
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
                else FRONT_FOCAL * focusedBoardWidth(size.width, size.height) / boardArea.width
            plane.project(camera)
            val from = plane.matrix.map(target)
            camera.place(Offset.Zero, focal * (closeFocal / focal).pow(approach),
                lerp(yaw, if (portrait) wallYaw else 0f, approach), pitch * (1f - approach))
            plane.project(camera)
            camera.recenter(lerpPoint(from, destination, approach) - plane.matrix.map(target))
        }
        forward.project(camera)
        rightWall.project(camera)
        window.project(camera)
        screenToPaint.setFrom(forward.matrix)
        screenToPaint.invert()
        screenToWall.setFrom(rightWall.matrix)
        screenToWall.invert()
    }

    fun draw(
        scope: DrawScope, picture: ScenePicture, position: ChessPosition, focus: Float, inspect: Float,
        boyFrame: Int, musicFocus: PaintingFocus, drawPieces: DrawScope.(ChessPiecePaint) -> Unit,
    ) = musicFocus.draw(scope, inspect, musicOuterFrame, rightWall.matrix) {
        camera.draw(this)
        if (boyFrame >= 0 && window.visible(boyBounds, size)) withTransform({ transform(window.matrix) }) {
            drawImage(views.boyWin, srcOffset = IntOffset(0, boyFrame * boySize.height),
                srcSize = boySize, dstOffset = boyOrigin, dstSize = boySize, filterQuality = FilterQuality.Medium)
        }
        if (inspect > 0f && rightWall.visible(musicFrame, size)) withTransform({ transform(rightWall.matrix) }) {
            paintAt(views.musicians, musicFrame, inspect)
        }
        if (forward.visible(photoBounds, size)) withTransform({ transform(forward.matrix) }) {
            if (plateEdgeAlpha == 1f) {
                // A wide pane can show the plate's near side while its far side swings behind the eye.
                val onScreen = camera.onScreenDepth(size)
                val plate = picture.plate
                forward.frontStrips(IntRect(0, 0, plate.width, plate.height), onScreen * .5f, onScreen) { piece ->
                    drawImage(plate, srcOffset = piece.topLeft, srcSize = piece.size, dstOffset = piece.topLeft,
                        dstSize = piece.size, filterQuality = FilterQuality.Medium)
                }
                drawChessWinFaces(picture, position)
            } else {
                backdrop.draw(this, picture.plate, plateEdgeAlpha)
                drawChessWinFaces(picture, position)
            }
            picture.clarity.drawBoard(this, focus)
            drawPieces(picture.clarity.piecePaint(focus))
        }
    }
}
