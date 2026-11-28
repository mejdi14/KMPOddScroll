package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sign

internal class ChessRoomViews(
    val left: ImageBitmap,
    val forward: ImageBitmap,
    val right: ImageBitmap,
    val board: ImageBitmap,
    val musicians: ImageBitmap,
)

// Measured in the full forward study. The board patch uses this same registration.
private val roomGrid = floatArrayOf(681f, 773f, 924f, 773f, 944f, 906f, 656f, 906f)
private val roomBoardArea = Rect(638f, 724f, 968f, 923f)
private val roomBoardPatch = Rect(638f, 735f, 968f, 923f)
private const val SIDE_VIEW = 0.62f
// Inner edge of the gilt frame in the 1536 × 1024 fireplace study (chess_room_views.py).
private val musiciansOnRightWall = Rect(575f, 57f, 785f, 363f)

private class RoomBoardProjection {
    private val paintToRoom = Matrix().apply {
        check(quadMatrix(paintedGridCorners, 1f, 1f, this))
        invert()
        val gridToRoom = Matrix()
        check(quadMatrix(roomGrid, 1f, 1f, gridToRoom))
        this *= gridToRoom
    }
    private val roomToScreen = Matrix()
    private val screenToPaint = Matrix()
    val matrix = Matrix()

    fun update(image: ImageBitmap, bounds: Rect) {
        roomToScreen.reset()
        roomToScreen[0, 0] = bounds.width / image.width
        roomToScreen[1, 1] = bounds.height / image.height
        roomToScreen[3, 0] = bounds.left
        roomToScreen[3, 1] = bounds.top
        matrix.setFrom(paintToRoom)
        matrix *= roomToScreen
        screenToPaint.setFrom(matrix)
        screenToPaint.invert()
    }

    fun toPaint(screen: Offset): Offset = screenToPaint.map(screen)
}

private fun roomBounds(image: ImageBitmap, viewport: Size, aimX: Float, aimY: Float, overscan: Float = 1f): Rect {
    val scale = maxOf(viewport.width / image.width, viewport.height / image.height) * overscan
    val width = image.width * scale
    val height = image.height * scale
    val left = (viewport.width / 2f - aimX * width).coerceIn(minOf(0f, viewport.width - width), 0f)
    val top = (viewport.height / 2f - aimY * height).coerceIn(minOf(0f, viewport.height - height), 0f)
    return Rect(left, top, left + width, top + height)
}

private fun Rect.mapPixel(point: Offset, image: ImageBitmap): Offset =
    Offset(left + point.x * width / image.width, top + point.y * height / image.height)

private fun Rect.pictureCorners() = listOf(topLeft, topRight, bottomRight, bottomLeft)

private fun blendBounds(a: Rect, b: Rect, fraction: Float) = Rect(
    lerp(a.left, b.left, fraction), lerp(a.top, b.top, fraction),
    lerp(a.right, b.right, fraction), lerp(a.bottom, b.bottom, fraction),
)

private fun DrawScope.drawStudy(image: ImageBitmap, bounds: Rect, alpha: Float = 1f) {
    withTransform({
        translate(bounds.left, bounds.top)
        scale(bounds.width / image.width, bounds.height / image.height, Offset.Zero)
    }) {
        drawImage(image, dstSize = IntSize(image.width, image.height), alpha = alpha, filterQuality = FilterQuality.Medium)
    }
}

private fun DrawScope.drawFaded(alpha: Float, paint: Paint, draw: DrawScope.() -> Unit) {
    if (alpha >= 1f) {
        draw()
    } else if (alpha > 0f) {
        drawIntoCanvas { canvas ->
            paint.alpha = alpha
            canvas.saveLayer(size.toRect(), paint)
            draw()
            canvas.restore()
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun InsideChessRoom(
    views: ChessRoomViews,
    picture: ScenePicture,
    travel: Animatable<Float, AnimationVector1D>,
    position: ChessPosition,
    onMove: (ChessPosition, ChessPosition) -> Boolean,
    returnToStudio: () -> Unit,
) {
    val projection = remember { RoomBoardProjection() }
    var portraitBounds by remember { mutableStateOf<Rect?>(null) }
    val fadePaint = remember { Paint() }
    val men = remember(position) { position.paintOrder() }
    val silhouettes = remember(picture) { ChessSilhouettes(picture.pieces) }
    val focus = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    var approaching by remember { mutableStateOf(false) }
    val visit = rememberMusiciansVisit()
    val exploring by remember(visit) {
        derivedStateOf { travel.value == 1f && !leaving && !approaching && focus.value == 0f && !visit.active }
    }
    val canLookUp = visit.canLook
    val lookingUp by remember(visit) { derivedStateOf { visit.balconyTarget >= .5f } }
    val playing by remember {
        derivedStateOf { !leaving && approaching && focus.value == 1f }
    }

    BackHandler {
        when {
            visit.active -> visit.leave()
            approaching || focus.value > 0f -> approaching = false
            else -> leaving = true
        }
    }
    LaunchedEffect(leaving) {
        val destination = if (leaving) 0f else 1f
        val duration = if (leaving) (1300 * travel.value).toInt() else 1700
        travel.animateTo(destination, tween(duration, easing = LinearEasing))
        if (leaving) returnToStudio()
    }
    LaunchedEffect(approaching) {
        val destination = if (approaching) 1f else 0f
        val duration = (1100 * abs(destination - focus.value)).toInt()
        focus.animateTo(destination, tween(duration, easing = LinearEasing))
    }

    var look by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val heading = animateFloatAsState(look, if (dragging) snap() else tween(220))
    var hasLooked by remember { mutableStateOf(false) }

    // A released drag or trackpad scroll should settle on one painting.
    LaunchedEffect(look, dragging) {
        if (!dragging && abs(look) > 0f && abs(look) < SIDE_VIEW) {
            delay(140)
            look = if (abs(look) < SIDE_VIEW / 2f) 0f else look.sign * SIDE_VIEW
        }
    }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val entry = remember(viewport) { PaintingEntry.chess(viewport) }
    val musicEntry = remember(viewport) {
        PaintingEntry(viewport, musiciansCanvas, Rect(Offset.Zero, musiciansCanvas), musiciansCanvas)
    }
    var boardVisible by remember { mutableStateOf(false) }
    val portraitVisible by remember { derivedStateOf { portraitBounds != null } }

    fun turn(delta: Float) {
        look = (look + delta).coerceIn(-1f, 1f)
        hasLooked = true
    }

    fun enterMusicians(tap: Offset? = null): Boolean {
        val frame = portraitBounds ?: return false
        if (!exploring || (tap != null && !frame.contains(tap))) return false
        return visit.enter(frame.pictureCorners(), viewport)
    }

    fun openBoard(tap: Offset? = null): Boolean {
        if (!exploring || !boardVisible) return false
        if (tap != null) {
            val point = projection.toPaint(tap)
            if (!point.isSpecified) return false
            if (paintedSquare(point) == null) {
                val hitPiece = if (position.isInitialArrangement) originalChessmanAt(point, silhouettes)
                               else men.any { it.covers(point, silhouettes) }
                if (!hitPiece) return false
            }
        }
        approaching = true
        return true
    }

    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { viewport = it }) {
        ChessPuzzle(picture, position, onMove, playing, projection::toPaint, { approaching = false }) { drawPieces ->
            Canvas(Modifier.fillMaxSize()
                .semantics {
                    if (exploring) {
                        contentDescription = "Inside the chess painting. Drag horizontally to look around the room."
                        customActions = listOf(
                            CustomAccessibilityAction("Look left") { turn(-1f - look); true },
                            CustomAccessibilityAction("Look forward") { turn(-look); true },
                            CustomAccessibilityAction("Look right") { turn(SIDE_VIEW - look); true },
                        )
                    } else if (visit.active) {
                        contentDescription = "Inside Two Musician Girls. Look up to see the balcony audience cheer and toss pink petals over the duet."
                        if (canLookUp) customActions = listOf(
                            CustomAccessibilityAction("Look up at the balcony") { visit.lookAtBalcony(1f); true },
                            CustomAccessibilityAction("Look down at the musicians") { visit.lookAtBalcony(0f); true },
                        )
                    }
                }
                .pointerInput(canLookUp) {
                    if (canLookUp) detectVerticalDragGestures { change, dy ->
                        change.consume()
                        visit.lookAtBalcony(visit.balconyTarget + dy * 2f / size.height)
                    }
                }
                .pointerInput(exploring, position) {
                    if (exploring) detectTapGestures { if (!enterMusicians(it)) openBoard(it) }
                }
                .pointerInput(exploring) {
                    if (exploring) try {
                        detectHorizontalDragGestures(
                            onDragStart = { dragging = true },
                            onHorizontalDrag = { _, dx -> turn(-dx * 1.6f / size.width) },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        )
                    } finally {
                        dragging = false
                    }
                }
                .pointerInput(exploring, canLookUp) {
                    if (!exploring && !canLookUp) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val change = event.changes.firstOrNull() ?: continue
                            if (canLookUp) {
                                if (change.scrollDelta.y == 0f) continue
                                visit.lookAtBalcony(visit.balconyTarget - change.scrollDelta.y * .075f)
                            } else {
                                if (change.scrollDelta.x == 0f) continue
                                turn(change.scrollDelta.x * .035f)
                            }
                            change.consume()
                        }
                    }
                }) {
                if (viewport == IntSize.Zero) return@Canvas
                visit.draw(this, musicEntry, viewport, { portraitBounds?.pictureCorners() }) {
                    entry.draw(this, travel.value) { _, walk ->
                        val step = smoothstep(0f, 1f, focus.value) * walk
                        val direction = heading.value * walk * (1f - step)
                        val angle = abs(direction)
                        val lookingRight = direction > 0f
                        val side = if (lookingRight) views.right else views.left
                        val sideAlpha = smoothstep(0.12f, SIDE_VIEW, angle)
                        val roomAlpha = smoothstep(0.06f, 0.75f, walk)
                        // Lower the crop on wide screens so the foreground board remains reachable.
                        val forwardY = lerp(0.61f, 0.82f, smoothstep(1.65f, 3.2f, size.width / size.height))
                        val bareForward = roomBounds(views.forward, size, 0.5f + 0.26f * direction, forwardY)
                        val zoom = minOf(
                            size.width * 0.89f / roomBoardArea.width,
                            size.height * 0.67f / roomBoardArea.height,
                        )
                        val aim = size.center + Offset(0f, size.height * 0.04f)
                        val closeUpSize = Offset(views.forward.width * zoom, views.forward.height * zoom)
                        val unconstrained = aim - roomBoardArea.center * zoom
                        // Preserve the room at the edges when the available photograph can still fill the pane.
                        val zoomTopLeft = Offset(
                            if (closeUpSize.x >= size.width) unconstrained.x.coerceIn(size.width - closeUpSize.x, 0f) else unconstrained.x,
                            if (closeUpSize.y >= size.height) unconstrained.y.coerceIn(size.height - closeUpSize.y, 0f) else unconstrained.y,
                        )
                        val closeUp = Rect(zoomTopLeft, zoomTopLeft + closeUpSize)
                        val forward = blendBounds(bareForward, closeUp, step)
                        val sideTravel = smoothstep(0.55f, 1f, angle)
                        val relativeAspect = (size.width / size.height) / (side.width.toFloat() / side.height)
                        val wide = smoothstep(0.80f, 1.05f, relativeAspect)
                        val portraitX = musiciansOnRightWall.center.x / views.right.width
                        val sideAim = if (lookingRight) lerp(portraitX - 0.04f, portraitX + 0.025f, sideTravel)
                                      else lerp(0.80f, 0.47f, sideTravel)
                        val sideX = lerp(sideAim, 0.5f + direction * 0.052f, wide)
                        val sideY = if (lookingRight) musiciansOnRightWall.center.y / side.height else 0.5f
                        val sideBounds = roomBounds(side, size, sideX, sideY, lerp(1f, 1.12f, wide))
                        val frame = Rect(
                            sideBounds.mapPixel(musiciansOnRightWall.topLeft, side),
                            sideBounds.mapPixel(musiciansOnRightWall.bottomRight, side),
                        )

                        if (roomAlpha < 1f) {
                            val opening = entry.opening(travel.value)
                            withTransform({
                                translate(opening.left, opening.top)
                                scale(opening.width / PHOTO_W, opening.height / PHOTO_H, Offset.Zero)
                            }) {
                                drawChessPhoto(picture, position)
                            }
                        }
                        drawFaded(roomAlpha, fadePaint) {
                            if (sideAlpha < 1f) {
                                // The base still covers the pane if a very wide viewport needs to zoom out.
                                if (step > 0f && (forward.left > 0f || forward.right < size.width ||
                                        forward.top > 0f || forward.bottom < size.height)
                                ) drawStudy(views.forward, bareForward)
                                drawStudy(views.forward, forward)
                                projection.update(views.forward, forward)

                                val boardAlpha = if (position.isInitialArrangement) smoothstep(0f, 0.35f, step) else 1f
                                if (boardAlpha > 0f) {
                                    val start = forward.mapPixel(roomBoardPatch.topLeft, views.forward)
                                    val end = forward.mapPixel(roomBoardPatch.bottomRight, views.forward)
                                    drawStudy(views.board, Rect(start, end), boardAlpha)
                                    drawFaded(boardAlpha, fadePaint) {
                                        withTransform({ transform(projection.matrix) }) {
                                            picture.clarity.drawBoard(this, step)
                                            drawPieces(picture.clarity.piecePaint(step))
                                        }
                                    }
                                }
                            }
                            if (sideAlpha > 0f) {
                                drawStudy(side, sideBounds, sideAlpha)
                                // Use the full reproduction as the camera approaches the framed canvas.
                                if (lookingRight && visit.active) drawStudy(views.musicians, frame, sideAlpha)
                            }
                        }

                        val boardCenter = forward.mapPixel(roomBoardArea.center, views.forward)
                        boardVisible = sideAlpha < 0.5f && size.toRect().contains(boardCenter)
                        portraitBounds = frame.takeIf {
                            lookingRight && sideAlpha >= 0.5f && size.toRect().contains(it.center)
                        }
                    }
                }
            }
        }
        if (exploring) {
            val showMusicians = portraitVisible && !boardVisible
            val caption = Modifier.align(Alignment.TopCenter).padding(16.dp)
            if (showMusicians) ChessCaption("Two Musician Girls · Osman Hamdi Bey", caption)
            else if (!hasLooked) ChessCaption("Drag to look left or right", caption)
            ChessCaption("‹  Studio", Modifier.align(Alignment.BottomStart).padding(16.dp)) { leaving = true }
            val action = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            if (showMusicians) {
                if (visit.performance != null) ChessCaption("Step inside  →", action) { enterMusicians() }
                else ChessCaption("Loading musicians…", action)
            } else if (boardVisible) {
                ChessCaption("Play chess", action) { openBoard() }
            }
        } else if (visit.entering) {
            ChessCaption("‹  Chess room", Modifier.align(Alignment.BottomStart).padding(16.dp), visit::leave)
            if (canLookUp) {
                ChessCaption(if (lookingUp) "Look down  ↓" else "Look up  ↑", Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                    visit.lookAtBalcony(if (lookingUp) 0f else 1f)
                }
            }
        }
    }
}
