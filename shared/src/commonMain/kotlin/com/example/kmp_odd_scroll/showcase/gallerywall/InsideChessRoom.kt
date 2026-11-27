package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.translate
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
import kotlin.math.abs
import kotlin.math.ln

// The room's four indexless board markers are baked at these photo coordinates.
private val boardPaint = Rect(177f, 275f, 378f, 415f)
// Painted horizon, also used by the level camera in chess_room.py.
private const val PHOTO_HORIZON = 112f
private val paintedBoardCenter = Offset(284f, 375f)

private class RoomBoardProjection {
    val matrix = Matrix()
    private val inverse = Matrix()
    private val quad = FloatArray(8)
    var valid = false
        private set

    fun update(corners: List<Offset>?) {
        valid = false
        if (corners == null) return
        for (i in corners.indices) {
            quad[2 * i] = corners[i].x
            quad[2 * i + 1] = corners[i].y
        }
        valid = quadMatrix(quad, boardPaint.width, boardPaint.height, matrix)
        if (!valid) return
        matrix.values.copyInto(inverse.values)
        inverse.invert()
    }

    fun toPaint(screen: Offset): Offset =
        if (valid) inverse.map(screen) + boardPaint.topLeft else Offset.Unspecified

    fun centerOnScreen(): Offset = matrix.map(paintedBoardCenter - boardPaint.topLeft)
}

private class RoomLook(private val scene: GalleryWallScene) {
    var yaw by mutableFloatStateOf(0f)
        private set
    var pitch by mutableFloatStateOf(0f)
        private set
    var route by mutableFloatStateOf(0f)
        private set

    fun turn(horizontal: Float, vertical: Float) {
        yaw = (yaw + horizontal).coerceIn(0f, scene.yawMax)
        pitch = (pitch + vertical).coerceIn(-scene.pitchDown, scene.pitchUp)
    }

    fun walk(delta: Float) {
        route = (route + delta).coerceIn(0f, 0.45f)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun InsideChessRoom(
    scene: GalleryWallScene,
    picture: ScenePicture,
    travel: Animatable<Float, AnimationVector1D>,
    position: ChessPosition,
    onMove: (ChessPosition, ChessPosition) -> Boolean,
    returnToStudio: () -> Unit,
) {
    val render = remember(scene) { EnterPainting().apply { prepare(scene) } }
    val projection = remember(scene) { RoomBoardProjection() }
    val men = remember(position) { position.paintOrder() }
    val silhouettes = remember(picture) { ChessSilhouettes(picture.pieces) }
    val focus = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    var approaching by remember { mutableStateOf(false) }
    val visit = rememberMusiciansVisit()
    val exploring by remember(visit) {
        derivedStateOf { travel.value == 1f && !leaving && !approaching && focus.value == 0f && !visit.active }
    }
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

    val look = remember(scene) { RoomLook(scene) }
    val route = animateFloatAsState(look.route, tween(280))
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val entry = remember(viewport) { PaintingEntry.chess(viewport) }
    val musicEntry = remember(viewport) {
        PaintingEntry(viewport, musiciansCanvas, Rect(Offset.Zero, musiciansCanvas), musiciansCanvas)
    }
    var boardVisible by remember { mutableStateOf(false) }
    var hasLooked by remember { mutableStateOf(false) }

    fun enterMusicians(tap: Offset? = null): Boolean {
        if (!exploring) return false
        val frame = if (tap == null) render.musiciansFrame else render.hitMusiciansFrame(tap)
        return visit.enter(frame, viewport)
    }

    fun openBoard(tap: Offset? = null): Boolean {
        if (!exploring || !boardVisible) return false
        if (tap != null) {
            val point = projection.toPaint(tap)
            if (!point.isSpecified ||
                (paintedSquare(point) == null && men.none { it.covers(point, silhouettes) })
            ) return false
        }
        approaching = true
        return true
    }

    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { viewport = it }) {
        ChessPuzzle(picture, position, onMove, playing, projection::toPaint, { approaching = false }) { drawPieces ->
            Canvas(Modifier.fillMaxSize()
                .semantics {
                    if (exploring) {
                        contentDescription = "Inside the chess painting, beside the window. Drag to turn toward the right wall."
                        customActions = listOf(
                            CustomAccessibilityAction("Look left") { look.turn(-0.35f, 0f); true },
                            CustomAccessibilityAction("Look right") { look.turn(0.35f, 0f); true },
                            CustomAccessibilityAction("Look up") { look.turn(0f, 0.20f); true },
                            CustomAccessibilityAction("Look down") { look.turn(0f, -0.20f); true },
                            CustomAccessibilityAction("Walk forward") { look.walk(0.15f); true },
                            CustomAccessibilityAction("Step back") { look.walk(-0.15f); true },
                        )
                    } else if (visit.active) {
                        contentDescription = "Inside Two Musician Girls. A tanbur player picks the melody while her companion plays the tambourine."
                    }
                }
                .pointerInput(exploring, position) {
                    if (exploring) detectTapGestures { if (!enterMusicians(it)) openBoard(it) }
                }
                .pointerInput(exploring) {
                    if (exploring) detectTransformGestures { _, pan, zoom, _ ->
                        hasLooked = true
                        look.turn(-pan.x / render.focal, pan.y / render.focal)
                        if (zoom != 1f) look.walk(ln(zoom) * 2f)
                    }
                }
                .pointerInput(exploring) {
                    if (!exploring) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            event.changes.firstOrNull()?.scrollDelta?.let {
                                look.walk(-(it.x + it.y) * 0.04f)
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }) {
                if (viewport == IntSize.Zero) return@Canvas
                visit.draw(this, musicEntry, viewport, render) {
                    entry.draw(this, travel.value) { photo, walk ->
                        val step = smoothstep(0f, 1f, focus.value) * walk
                        val roomRoute = lerp(route.value * walk, 1f, step)
                        val yaw = look.yaw * walk * (1f - step)
                        val playPitch = -scene.pitchDown * 0.35f
                        // Lift the gaze off the chessboard as the stove wall comes into view.
                        val facingWall = smoothstep(.85f, 1.18f, yaw)
                        val wide = smoothstep(.8f, 2f, size.width / size.height)
                        val wallPitch = scene.pitchUp * lerp(.2f, 1f, wide) * facingWall
                        val pitch = lerp((look.pitch + wallPitch).coerceAtMost(scene.pitchUp) * walk, playPitch, step)
                        // Keep unusually wide or tall panes within the painted front wall when centered.
                        val fittedWidth = maxOf(photo.width, size.width * PHOTO_W / 1460f, size.height * PHOTO_W / 1250f)
                        val baseWidth = lerp(photo.width, fittedWidth, walk)
                        val horizon = photo.center.y + (PHOTO_HORIZON - PHOTO_H / 2f) * baseWidth / PHOTO_W
                        val halfBase = Offset(baseWidth / 2f, photo.height / 2f)
                        val principal = Offset(photo.center.x, horizon)
                        val base = Rect(principal - halfBase, principal + halfBase)
                        // Fit at the end of the walk so the lens can ease to a stable target.
                        val corners = if (step > 0f) render.projectBoard(scene, base, 1f, 0f, playPitch) else null
                        val lens = if (corners == null) base else {
                            val region = Rect(
                                corners.minOf { it.x }, corners.minOf { it.y },
                                corners.maxOf { it.x }, corners.maxOf { it.y },
                            )
                            val portrait = size.width < size.height
                            val boardWidth = size.width * if (portrait) 0.92f else 0.78f
                            val boardHeight = minOf(size.height * 0.78f, maxOf(size.height * 0.55f, size.height - 132.dp.toPx()))
                            val zoom = minOf(boardWidth / region.width, boardHeight / region.height, if (portrait) 2.25f else 2f)
                            val scale = lerp(1f, zoom, step)
                            val aim = size.center + Offset(0f, if (portrait) 0f else size.height * 0.10f)
                            val center = base.center + (aim - region.center) * step
                            // Changing the lens rectangle applies the same magnification and shift to every layer.
                            val lensCenter = center + (base.center - region.center) * (scale - 1f)
                            val half = Offset(base.width, base.height) * (scale / 2f)
                            Rect(lensCenter - half, lensCenter + half)
                        }
                        render.draw(this, scene, null, lens.left, lens.top, lens.right, lens.bottom,
                            1f, roomRoute, yaw, pitch, 0f, null)
                        projection.update(render.boardCorners())
                        boardVisible = projection.valid && size.toRect().contains(projection.centerOnScreen())
                        if (projection.valid) {
                            withTransform({ transform(projection.matrix) }) {
                                translate(-boardPaint.left, -boardPaint.top) {
                                    picture.clarity.drawBoard(this, step)
                                    drawPieces(picture.clarity.piecePaint(step))
                                }
                            }
                        }
                    }
                }
            }
        }
        if (exploring) {
            val caption = Modifier.align(Alignment.TopCenter).padding(16.dp)
            if (render.musiciansFrameVisible) ChessCaption("Two Musician Girls · Osman Hamdi Bey", caption)
            else if (!hasLooked) ChessCaption("Drag left to look right", caption)
            ChessCaption("‹  Studio", Modifier.align(Alignment.BottomStart).padding(16.dp)) { leaving = true }
            val action = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            if (render.musiciansFrameVisible) {
                if (visit.performance != null) ChessCaption("Step inside  →", action) { enterMusicians() }
                else ChessCaption("Loading musicians…", action)
            } else if (boardVisible) {
                ChessCaption("Play chess", action) { openBoard() }
            }
        } else if (visit.entering) {
            ChessCaption("‹  Chess room", Modifier.align(Alignment.BottomStart).padding(16.dp), visit::leave)
        }
    }
}
