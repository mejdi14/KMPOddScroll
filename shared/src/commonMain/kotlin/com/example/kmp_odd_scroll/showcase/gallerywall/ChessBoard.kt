package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep

// Atlas crops and foot contacts emitted by scripts/vermeer/chess_layers.py.
private enum class PaintedMan(
    atlasX: Int, width: Int, height: Int, left: Int, top: Int, footX: Float, footY: Float,
) {
    IvoryRook(0, 32, 50, 997, 835, 1012.5f, 881f),
    IvoryKing(34, 43, 76, 846, 879, 869f, 949f),
    IvoryBishop(79, 36, 65, 945, 888, 964f, 947f),
    IvoryQueen(117, 43, 74, 887, 941, 906.5f, 1008.5f),
    BlackKing(162, 47, 98, 995, 949, 1017.5f, 1041f),
    BlackBishop(211, 43, 82, 1047, 960, 1069f, 1036f),
    BlackPawnE(256, 37, 57, 944, 1023, 962.5f, 1075.5f),
    BlackPawnG(295, 38, 56, 1055, 1021, 1074f, 1071.5f),
    BlackKnight(335, 51, 67, 1100, 1013, 1127f, 1072f),
    IvoryKnight(388, 37, 81, 1063, 1096, 1079f, 1172f),
    IvoryPawn(427, 33, 60, 1174, 1109, 1192f, 1163.67f);

    val crop = IntOffset(atlasX, 0)
    val size = IntSize(width, height)
    val foot = Offset(footX, footY)
    val source = IntOffset(left, top)
    val origin = Offset(left.toFloat(), top.toFloat()) - foot

    fun covers(local: Offset, alpha: ChessSilhouettes): Boolean =
        local.x >= 0f && local.y >= 0f && local.x < size.width && local.y < size.height &&
            alpha.opaque(crop.x + local.x.toInt(), local.y.toInt())
}

// The knight and pawn on the rug supply the missing ivory pieces for the puzzle.
private val puzzleSprites = mapOf(
    4 to PaintedMan.IvoryQueen, 16 to PaintedMan.BlackPawnE,
    28 to PaintedMan.IvoryPawn, 33 to PaintedMan.IvoryKnight,
    41 to PaintedMan.BlackPawnG, 49 to PaintedMan.BlackPawnE,
    52 to PaintedMan.IvoryKing, 57 to PaintedMan.BlackKing,
)

private val originalBoard = listOf(
    PaintedMan.IvoryRook, PaintedMan.IvoryBishop, PaintedMan.IvoryKing, PaintedMan.IvoryQueen,
    PaintedMan.BlackBishop, PaintedMan.BlackKing, PaintedMan.BlackPawnG, PaintedMan.BlackKnight,
    PaintedMan.BlackPawnE,
)

internal fun originalChessmanAt(point: Offset, alpha: ChessSilhouettes): Boolean =
    originalBoard.any { man -> man.covers(point - man.foot - man.origin, alpha) }

// The hand-painted rows are uneven. These crossings match the measurements used
// to restore the empty squares in chess_layers.py, in original photograph pixels.
private val farX = floatArrayOf(765.5f, 810.5f, 854f, 898.5f, 945f, 991f, 1036f, 1082f, 1130.5f)
private val nearX = floatArrayOf(725.5f, 777f, 829f, 881.5f, 935.5f, 991.5f, 1045.5f, 1099.5f, 1154f)
private val leftY = floatArrayOf(866f, 886.5f, 908f, 931f, 956.5f, 986.5f, 1020f, 1050.5f, 1084f)
private val middleY = floatArrayOf(866.5f, 886f, 907.5f, 929f, 954f, 982.5f, 1015f, 1049.5f, 1082.5f)
private val rightY = floatArrayOf(867.5f, 885f, 906.5f, 928f, 953.5f, 982f, 1014.5f, 1046f, 1078f)

private fun crossing(column: Int, row: Int): Offset {
    val x = lerp(farX[column], nearX[column], row / 8f)
    val y = if (x < 944f) lerp(leftY[row], middleY[row], ((x - 744f) / 200f).coerceIn(0f, 1f))
            else lerp(middleY[row], rightY[row], ((x - 944f) / 200f).coerceIn(0f, 1f))
    return Offset(x, y)
}

// Corners of the board in the original photograph, in visual order.
internal val paintedGridCorners = floatArrayOf(770f, 866f, 1131f, 866f, 1154f, 1078f, 725f, 1084f)
private val paintToGrid = Matrix().apply {
    check(quadMatrix(paintedGridCorners, 8f, 8f, this))
    invert()
}

// The homogeneous divisor of the inverse projection is proportional to apparent piece size.
private fun perspectiveScale(p: Offset): Float =
    paintToGrid[0, 3] * p.x + paintToGrid[1, 3] * p.y + paintToGrid[3, 3]

private class BoardSquare(square: Int) {
    // White sits on the left. The dark square at the back left is a1.
    private val column = 7 - square / 8
    private val row = square % 8
    private val corners = listOf(crossing(column, row), crossing(column + 1, row),
        crossing(column + 1, row + 1), crossing(column, row + 1))
    val center = (corners[0] + corners[1] + corners[2] + corners[3]) / 4f
    val outline = Path().apply {
        moveTo(corners[0].x, corners[0].y)
        for (i in 1..3) lineTo(corners[i].x, corners[i].y)
        close()
    }
    fun contains(point: Offset): Boolean = corners.indices.all { i ->
        val from = corners[i]
        val edge = corners[(i + 1) % 4] - from
        edge.x * (point.y - from.y) >= edge.y * (point.x - from.x)
    }
}

private val boardSquares = List(64, ::BoardSquare)

internal fun paintedSquare(point: Offset): Int? =
    boardSquares.indexOfFirst { it.contains(point) }.takeIf { it >= 0 }

internal class PlacedChessman(val square: Int, val piece: ChessPiece) {
    private val sprite = if (piece.kind == ChessKind.QUEEN) PaintedMan.IvoryQueen else puzzleSprites.getValue(piece.id)
    private val paintedScale = perspectiveScale(sprite.foot)
    val foot = boardSquares[square].center
    val scale = scaleAt(square)

    fun scaleAt(square: Int): Float = perspectiveScale(boardSquares[square].center) / paintedScale

    fun gripAt(base: Offset, scale: Float) = base + Offset(0f, sprite.origin.y * .79f * scale)

    fun covers(point: Offset, alpha: ChessSilhouettes): Boolean =
        sprite.covers((point - foot) / scale - sprite.origin, alpha)

    fun draw(scope: DrawScope, atlas: ChessPiecePaint, base: Offset, scale: Float = this.scale) = with(scope) {
        val origin = base + sprite.origin * scale
        withTransform({
            translate(origin.x, origin.y)
            scale(scale, scale, Offset.Zero)
        }) {
            val tint = if (piece.kind == ChessKind.QUEEN && piece.side == ChessSide.BLACK) darkPromotion else null
            atlas.draw(this, sprite.crop, sprite.size, tint)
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
    val start: Offset,
    val hand: ChessReplyHand?,
) {
    val progress = Animatable(0f)
    val after = result.paintOrder()
    val destinationScale = moving.scaleAt(destination.square)
}

internal fun DrawScope.drawChessPieces(
    atlas: ChessPiecePaint,
    men: List<PlacedChessman>,
    selected: Int? = null,
    destinations: Set<Int> = emptySet(),
    dragFoot: Offset? = null,
    slide: PaintedSlide? = null,
    hintSquare: Int? = null,
) {
    if (selected != null) {
        drawPath(boardSquares[selected].outline, Color(0xFFC5E5CB), style = Stroke(2f))
        for (square in destinations) {
            val center = boardSquares[square].center
            drawOval(Color(0xD7E8E6B2), center - Offset(4.5f, 2.5f), Size(9f, 5f))
            drawPath(boardSquares[square].outline, Color(0xA5EFE6C0), style = Stroke(1.2f))
        }
    }
    if (slide != null) {
        drawPaintedSlide(atlas, slide)
    } else {
        for (man in men) {
            if (man.square != selected || dragFoot == null) man.draw(this, atlas, man.foot)
        }
        if (dragFoot != null) men.firstOrNull { it.square == selected }?.draw(this, atlas, dragFoot)
    }
    if (hintSquare != null) {
        val outline = boardSquares[hintSquare].outline
        drawPath(outline, Color(0x65F5B846))
        drawPath(outline, Color(0xFF4A2D0B), style = Stroke(4f))
        drawPath(outline, Color(0xFFFFD768), style = Stroke(2f))
    }
}

private val liftedShadow = Brush.radialGradient(
    listOf(Color(0x79402B1E), Color.Transparent), center = Offset.Zero, radius = 20f,
)

private fun DrawScope.drawPaintedSlide(atlas: ChessPiecePaint, slide: PaintedSlide) {
    val t = slide.progress.value
    val hand = slide.hand
    val travel = if (hand == null) t else smoothstep(.40f, .71f, t)
    val ground = slide.start + (slide.destination.foot - slide.start) * travel
    val scale = lerp(slide.moving.scale, slide.destinationScale, travel)
    val lift = if (hand == null) 0f else smoothstep(.36f, .49f, t) * (1f - smoothstep(.63f, .75f, t))
    val foot = ground - Offset(0f, 24f * scale * lift)
    if (lift > 0f) withTransform({
        translate(ground.x + 3f * lift, ground.y)
        scale(scale, scale * .38f, Offset.Zero)
    }) { drawCircle(liftedShadow, 20f, Offset.Zero, alpha = lift) }

    if (travel == 1f && lift == 0f) {
        for (man in slide.after) man.draw(this, atlas, man.foot)
    } else {
        drawMovingChessman(atlas, slide, ground, foot, scale)
    }
    if (hand != null) {
        val reach = smoothstep(0f, .34f, t) * (1f - smoothstep(.80f, 1f, t))
        val grip = smoothstep(.30f, .36f, t) * (1f - smoothstep(.75f, .80f, t))
        hand.draw(this, slide.moving.gripAt(foot, scale), reach, grip)
    }
}

private fun DrawScope.drawMovingChessman(
    atlas: ChessPiecePaint, slide: PaintedSlide, ground: Offset, foot: Offset, scale: Float,
) {
    var drewMoving = false
    for (man in slide.before) {
        if (man.square == slide.moving.square) continue
        if (!drewMoving && man.foot.y > ground.y) {
            slide.moving.draw(this, atlas, foot, scale)
            drewMoving = true
        }
        man.draw(this, atlas, man.foot)
    }
    if (!drewMoving) slide.moving.draw(this, atlas, foot, scale)
}

// Coordinates in the landscape frame packed into the studio wall atlas.
internal val chessFrameSize = Size(512f, 340f)
internal val chessPhotoInFrame = Rect(14f, 15f, 498f, 325f)
internal const val PHOTO_W = 1920f
internal const val PHOTO_H = 1228f

internal fun DrawScope.drawChessFrame(picture: ScenePicture, position: ChessPosition) {
    drawImage(picture.atlas, srcOffset = picture.origin, srcSize = picture.size,
        dstSize = picture.size, filterQuality = FilterQuality.Medium)
    withTransform({
        translate(chessPhotoInFrame.left, chessPhotoInFrame.top)
        scale(chessPhotoInFrame.width / PHOTO_W, chessPhotoInFrame.height / PHOTO_H, Offset.Zero)
    }) {
        drawChessPhoto(picture, position)
    }
}

internal fun DrawScope.drawChessPhoto(picture: ScenePicture, position: ChessPosition) {
    drawImage(picture.plate, filterQuality = FilterQuality.Medium)
    if (position.isInitialArrangement) {
        drawOriginalChessmen(picture, 1f)
    } else {
        drawChessPieces(ChessPiecePaint(picture.pieces), position.paintOrder())
    }
}

internal fun DrawScope.drawOriginalChessmen(picture: ScenePicture, alpha: Float) {
    for (man in originalBoard) {
        drawImage(picture.pieces, srcOffset = man.crop, srcSize = man.size,
            dstOffset = man.source, dstSize = man.size, alpha = alpha, filterQuality = FilterQuality.Medium)
    }
}
