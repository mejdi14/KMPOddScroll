package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.floor
import kotlin.math.sqrt

// The crop of each actual chessman in the transparent atlas, its place in the
// supplied 508 × 604 painting, and the point at which its base meets the board.
private class PaintedMan(
    atlasX: Int, width: Int, height: Int, left: Int, top: Int, footX: Int, footY: Int,
) {
    val crop = IntOffset(atlasX, 0)
    val size = IntSize(width, height)
    val foot = Offset(footX.toFloat(), footY.toFloat())
    val origin = Offset(left.toFloat(), top.toFloat()) - foot
}

private val paintedMen = mapOf(
    4 to PaintedMan(0, 16, 43, 327, 342, 334, 383),
    16 to PaintedMan(18, 11, 21, 319, 332, 324, 351),
    28 to PaintedMan(31, 10, 14, 283, 362, 287, 373),
    33 to PaintedMan(43, 15, 36, 283, 323, 289, 358),
    41 to PaintedMan(60, 12, 22, 274, 334, 280, 353),
    49 to PaintedMan(74, 12, 23, 264, 332, 270, 353),
    52 to PaintedMan(88, 17, 43, 239, 329, 248, 369),
    57 to PaintedMan(107, 15, 44, 251, 309, 258, 350),
)

private val gridToPaint = Matrix().apply { check(quadMatrix(paintedGridCorners, 8f, 8f, this)) }
private val paintToGrid = Matrix(gridToPaint.values.copyOf()).apply { invert() }
private fun cellCenter(square: Int) = Offset(square % 8 + 0.5f, square / 8 + 0.5f)

internal fun paintedSquare(point: Offset): Int? {
    val cell = paintToGrid.map(point)
    if (cell.x !in 0f..<8f || cell.y !in 0f..<8f) return null
    return floor(cell.y).toInt() * 8 + floor(cell.x).toInt()
}

// Homogeneous depth of the square relative to the camera that saw this board.
private fun depth(square: Int): Float {
    val p = cellCenter(square)
    return gridToPaint[0, 3] * p.x + gridToPaint[1, 3] * p.y + gridToPaint[3, 3]
}

internal class PlacedChessman(val square: Int, val piece: ChessPiece) {
    private val painted = paintedMen.getValue(piece.id)
    // The ivory queen is the painting's model for a promotion.
    private val sprite = if (piece.kind == ChessKind.QUEEN) paintedMen.getValue(4) else painted
    val squareCenter = gridToPaint.map(cellCenter(square))
    val foot = if (square == piece.id) painted.foot else squareCenter
    val scale = scaleAt(square)

    fun scaleAt(square: Int): Float =
        depth(if (piece.kind == ChessKind.QUEEN) 4 else piece.id) / depth(square)

    fun covers(point: Offset, alpha: ChessSilhouettes, base: Offset = foot): Boolean {
        val local = (point - base) / scale - sprite.origin
        if (local.x < 0f || local.y < 0f || local.x >= sprite.size.width || local.y >= sprite.size.height) return false
        return alpha.opaque(sprite.crop.x + local.x.toInt(), local.y.toInt())
    }

    fun draw(
        scope: DrawScope,
        atlas: ImageBitmap,
        base: Offset,
        scale: Float = this.scale,
        opacity: Float = 1f,
    ) = with(scope) {
        val origin = base + sprite.origin * scale
        withTransform({
            translate(origin.x, origin.y)
            scale(scale, scale, Offset.Zero)
        }) {
            drawImage(atlas, srcOffset = sprite.crop, srcSize = sprite.size, dstSize = sprite.size, alpha = opacity,
                colorFilter = if (piece.kind == ChessKind.QUEEN && piece.side == ChessSide.BLACK) darkPromotion else null,
                filterQuality = FilterQuality.Medium)
        }
    }
}

private val darkPromotion = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(0.23f, 0.24f, 0.28f, 1f) })

internal class ChessSilhouettes(atlas: ImageBitmap) {
    private val stride = atlas.width
    private val pixels = IntArray(stride * atlas.height).also { atlas.readPixels(it) }
    fun opaque(x: Int, y: Int): Boolean = (pixels[y * stride + x] ushr 24) > 32
}

internal fun ChessPosition.paintOrder(): List<PlacedChessman> =
    (0 until 64).mapNotNull { square -> get(square)?.let { PlacedChessman(square, it) } }.sortedBy { it.foot.y }

internal class PaintedSlide(
    val result: ChessPosition,
    val before: List<PlacedChessman>,
    val moving: PlacedChessman,
    val destination: PlacedChessman,
    val release: Offset?,
) {
    val progress = Animatable(0f)
    val after = result.paintOrder()
}

// The near cup masks the last squares. A chessman behind its rim stays behind it as it moves.
private val cup = Path().apply {
    moveTo(278f, 402f)
    cubicTo(279f, 392f, 306f, 390f, 320f, 392f)
    cubicTo(330f, 392f, 338f, 396f, 337f, 402f)
    lineTo(336f, 417f)
    lineTo(356f, 423f)
    lineTo(357f, 449f)
    lineTo(263f, 449f)
    lineTo(261f, 425f)
    lineTo(281f, 415f)
    close()
}

private fun boardPoint(x: Float, y: Float) = gridToPaint.map(Offset(x, y))

private fun DrawScope.withPaintProjection(projection: RoomBoardProjection, block: DrawScope.() -> Unit) =
    withTransform({ transform(projection.matrix) }) {
        withTransform({ translate(-boardPaint.left, -boardPaint.top) }, block)
    }

private fun squarePath(square: Int, projection: RoomBoardProjection): Path {
    val x = (square % 8).toFloat()
    val y = (square / 8).toFloat()
    val topLeft = projection.toScreen(boardPoint(x, y))
    val topRight = projection.toScreen(boardPoint(x + 1f, y))
    val bottomRight = projection.toScreen(boardPoint(x + 1f, y + 1f))
    val bottomLeft = projection.toScreen(boardPoint(x, y + 1f))
    return Path().apply {
        moveTo(topLeft.x, topLeft.y)
        lineTo(topRight.x, topRight.y)
        lineTo(bottomRight.x, bottomRight.y)
        lineTo(bottomLeft.x, bottomLeft.y)
        close()
    }
}

private fun DrawScope.drawChessPieces(atlas: ImageBitmap, men: List<PlacedChessman>) {
    for (man in men) man.draw(this, atlas, man.foot)
}

internal fun PlacedChessman.screenFoot(projection: RoomBoardProjection, detail: Float): Offset {
    if (detail >= 1f) return projection.toScreen(squareCenter)
    val original = projection.toScreen(foot)
    return original + (projection.toScreen(squareCenter) - original) * detail
}

internal fun List<PlacedChessman>.screenOrder(projection: RoomBoardProjection, detail: Float) =
    sortedBy { it.screenFoot(projection, detail).y }

private fun cellSize(projection: RoomBoardProjection, square: Int): Float {
    val center = cellCenter(square)
    val x = projection.toScreen(gridToPaint.map(center + Offset(0.5f, 0f))) -
        projection.toScreen(gridToPaint.map(center - Offset(0.5f, 0f)))
    val y = projection.toScreen(gridToPaint.map(center + Offset(0f, 0.5f))) -
        projection.toScreen(gridToPaint.map(center - Offset(0f, 0.5f)))
    return sqrt((x.getDistanceSquared() + y.getDistanceSquared()) * 0.5f)
}

// The center of each turned base is planted on the center of its square.
private val playFoot = Offset(0.5f, 0.76f)
private const val playSpriteScale = 1.26f
// A faint contact shadow under the turned base follows the window light.
private val contactShadow = Brush.radialGradient(
    listOf(Color(0x65332215), Color.Transparent), center = Offset.Zero, radius = 1f,
)

internal class PlayChessmen(private val atlas: ImageBitmap) {
    private val alpha = ChessSilhouettes(atlas)
    private val cellPixels = IntSize(atlas.width / 3, atlas.height / 2)

    private fun crop(piece: ChessPiece): IntOffset {
        val cell = when (piece.kind) {
            ChessKind.KING -> if (piece.side == ChessSide.WHITE) 0 else 4
            ChessKind.QUEEN -> 1
            ChessKind.KNIGHT -> 2
            else -> if (piece.side == ChessSide.WHITE) 3 else 5
        }
        return IntOffset(cell % 3 * cellPixels.width, cell / 3 * cellPixels.height)
    }

    fun covers(point: Offset, man: PlacedChessman, projection: RoomBoardProjection, detail: Float): Boolean {
        val side = cellSize(projection, man.square) * playSpriteScale
        if (side <= 0f) return false
        val local = (point - man.screenFoot(projection, detail)) / side + playFoot
        if (local.x !in 0f..<1f || local.y !in 0f..<1f) return false
        val origin = crop(man.piece)
        return alpha.opaque(origin.x + (local.x * cellPixels.width).toInt(), origin.y + (local.y * cellPixels.height).toInt())
    }

    fun draw(scope: DrawScope, piece: ChessPiece, base: Offset, cell: Float, opacity: Float) = with(scope) {
        val side = cell * playSpriteScale
        val origin = base - playFoot * side
        withTransform({
            translate(base.x + cell * .06f, base.y + cell * .025f)
            scale(cell * .34f, cell * .14f, Offset.Zero)
        }) {
            drawOval(contactShadow, topLeft = Offset(-1f, -1f), size = Size(2f, 2f), alpha = opacity)
        }
        withTransform({
            translate(origin.x, origin.y)
            scale(side / cellPixels.width, side / cellPixels.height, Offset.Zero)
        }) {
            drawImage(atlas, srcOffset = crop(piece), srcSize = cellPixels, dstSize = cellPixels,
                alpha = opacity, filterQuality = FilterQuality.Medium,
                colorFilter = if (piece.kind == ChessKind.QUEEN && piece.side == ChessSide.BLACK) darkPromotion else null)
        }
    }
}

internal fun DrawScope.drawPlayableBoard(
    picture: ScenePicture,
    projection: RoomBoardProjection,
    detail: Float,
    playMen: PlayChessmen?,
    men: List<PlacedChessman>,
    selected: Int?,
    destinations: Set<Int>,
    dragFoot: Offset?,
    slide: PaintedSlide?,
    hintSquare: Int?,
) {
    if (detail <= 0f) {
        withPaintProjection(projection) { drawChessPieces(picture.pieces, men) }
        return
    }

    picture.playField?.let { image ->
        withPaintProjection(projection) {
            withTransform({
                transform(gridToPaint)
                scale(8f / image.width, 8f / image.height, Offset.Zero)
            }) {
                drawImage(image, alpha = detail, filterQuality = FilterQuality.Medium)
            }
        }
    }
    if (selected != null) {
        drawPath(squarePath(selected, projection), Color(0xFFC5E5CB), style = Stroke(1.8.dp.toPx()))
        for (square in destinations) {
            val center = projection.toScreen(gridToPaint.map(cellCenter(square)))
            drawCircle(Color(0xE8EFE6C0), cellSize(projection, square) * 0.08f, center)
            drawPath(squarePath(square, projection), Color(0xA5EFE6C0), style = Stroke(1.dp.toPx()))
        }
    }

    fun drawMan(
        man: PlacedChessman,
        foot: Offset,
        cell: Float,
        paintedScale: Float,
        opacity: Float = 1f,
    ) {
        val oldOpacity = if (playMen == null) opacity else opacity * (1f - detail)
        if (oldOpacity > 0f) {
            val paintFoot = projection.toPaint(foot)
            withPaintProjection(projection) {
                withTransform({ scale(1f, if (playMen != null) 1f - .60f * detail else 1f, paintFoot) }) {
                    man.draw(this, picture.pieces, paintFoot, paintedScale, oldOpacity)
                }
            }
        }
        playMen?.draw(this, man.piece, foot, cell, opacity * detail)
    }

    if (slide != null && slide.progress.value < 1f) {
        val progress = slide.progress.value.coerceIn(0f, 1f)
        val moving = slide.moving
        val start = slide.release?.let(projection::toScreen) ?: moving.screenFoot(projection, detail)
        val destination = slide.destination.screenFoot(projection, detail)
        val foot = start + (destination - start) * progress
        val cell = lerp(cellSize(projection, moving.square), cellSize(projection, slide.destination.square), progress)
        val paintedScale = lerp(moving.scale, moving.scaleAt(slide.destination.square), progress)
        var drewMoving = false
        val before = slide.before.screenOrder(projection, detail)
        for (man in before) {
            if (man.square == moving.square) continue
            val manFoot = man.screenFoot(projection, detail)
            if (!drewMoving && manFoot.y > foot.y) {
                drawMan(moving, foot, cell, paintedScale)
                drewMoving = true
            }
            val captured = slide.after.none { it.piece.id == man.piece.id }
            drawMan(man, manFoot, cellSize(projection, man.square), man.scale,
                if (captured) 1f - progress else 1f)
        }
        if (!drewMoving) drawMan(moving, foot, cell, paintedScale)
    } else {
        val ordered = men.screenOrder(projection, detail)
        for (man in ordered) {
            if (man.square == selected && dragFoot != null) continue
            drawMan(man, man.screenFoot(projection, detail), cellSize(projection, man.square), man.scale)
        }
        if (dragFoot != null) men.firstOrNull { it.square == selected }?.let { man ->
            drawMan(man, dragFoot, cellSize(projection, man.square), man.scale)
        }
    }

    if (hintSquare != null) {
        val outline = squarePath(hintSquare, projection)
        drawPath(outline, Color(0x65F5B846))
        drawPath(outline, Color(0xFF4A2D0B), style = Stroke(3.dp.toPx()))
        drawPath(outline, Color(0xFFFFD768), style = Stroke(1.5.dp.toPx()))
    }
}

// The sides of the original photograph inside its black-and-gold studio frame.
internal val chessPhotoInFrame = Rect(25f, 27f, 486f, 566f)
internal const val PHOTO_W = 508f
internal const val PHOTO_H = 604f

internal fun DrawScope.drawChessFrame(picture: ScenePicture, frame: Matrix, position: ChessPosition) {
    withTransform({ transform(frame) }) {
        drawImage(picture.atlas, srcOffset = picture.origin, srcSize = picture.size,
            dstSize = IntSize(512, 595), filterQuality = FilterQuality.Medium)
        withTransform({
            translate(chessPhotoInFrame.left, chessPhotoInFrame.top)
            scale(chessPhotoInFrame.width / PHOTO_W, chessPhotoInFrame.height / PHOTO_H, Offset.Zero)
        }) {
            drawImage(picture.plate, filterQuality = FilterQuality.Medium)
            clipPath(cup, ClipOp.Difference) { drawChessPieces(picture.pieces, position.paintOrder()) }
        }
    }
}
