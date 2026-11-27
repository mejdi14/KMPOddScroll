package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.ln

private const val BOARD_TEXTURE = 4

private fun paintedBoardTexture(mask: ImageBitmap, picture: ScenePicture, men: List<PlacedChessman>): ImageBitmap {
    val bitmap = ImageBitmap(mask.width, mask.height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bitmap),
        Size(mask.width.toFloat(), mask.height.toFloat())) {
        drawRoomBoard(mask, picture, men)
    }
    return bitmap
}

private class RoomLook(private val scene: GalleryWallScene) {
    var yaw by mutableFloatStateOf(0f)
    var pitch by mutableFloatStateOf(0f)
    var route by mutableFloatStateOf(0.55f)

    fun turn(horizontal: Float, vertical: Float) {
        val pi = PI.toFloat()
        yaw = (yaw + horizontal + pi).mod(2f * pi) - pi
        pitch = (pitch + vertical).coerceIn(-scene.pitchDown, scene.pitchUp)
    }

    fun walk(delta: Float) {
        route = (route + delta).coerceIn(0f, 1f)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun InsideChessRoom(
    scene: GalleryWallScene,
    picture: ScenePicture,
    entry: List<Offset>,
    position: ChessPosition,
    onMove: (ChessPosition, ChessPosition) -> Boolean,
    returnToStudio: () -> Unit,
) {
    val render = remember(scene) { EnterPainting().apply { prepare(scene) } }
    val men = remember(position) { position.paintOrder() }
    val board = remember(scene, picture, men) {
        paintedBoardTexture(scene.textures[BOARD_TEXTURE], picture, men)
    }

    val travel = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    var boardEntry by remember { mutableStateOf<Rect?>(null) }
    val exploring by remember { derivedStateOf { travel.value == 1f && !leaving && boardEntry == null } }
    BackHandler(enabled = boardEntry == null) { leaving = true }
    LaunchedEffect(leaving) {
        if (leaving) {
            travel.animateTo(0f, tween((1300 * travel.value).toInt(), easing = LinearEasing))
            returnToStudio()
        } else travel.animateTo(1f, tween(1700, easing = LinearEasing))
    }

    val look = remember(scene) { RoomLook(scene) }
    val route = animateFloatAsState(look.route, tween(280))
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val frame = remember(viewport) { ChessCloseUp(viewport) }
    var boardVisible by remember { mutableStateOf(false) }
    var hasLooked by remember { mutableStateOf(false) }

    fun openBoard(tap: Offset? = null) {
        if (!exploring || viewport == IntSize.Zero) return
        val corners = render.boardCorners() ?: return
        if (tap != null && corners.indices.any { i ->
            val a = corners[i]
            val b = corners[(i + 1) % corners.size]
            (b.x - a.x) * (tap.y - a.y) - (b.y - a.y) * (tap.x - a.x) < 0f
        }) return
        boardEntry = Rect(corners.minOf { it.x } / viewport.width, corners.minOf { it.y } / viewport.height,
            corners.maxOf { it.x } / viewport.width, corners.maxOf { it.y } / viewport.height)
    }

    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { viewport = it }) {
        Canvas(Modifier.fillMaxSize()) {
            if (travel.value >= 1f || viewport == IntSize.Zero) return@Canvas
            drawRect(Color(0xFF241B16), alpha = smoothstep(0f, 0.48f, travel.value))
            frame.placeFrame(entry, travel.value * 0.65f)
            drawChessFrame(picture, frame.matrix, men)
        }
        Canvas(Modifier.fillMaxSize()
            .graphicsLayer { alpha = smoothstep(0.45f, 0.87f, travel.value) }
            .semantics {
                if (exploring) {
                    contentDescription = "Inside the chess painting. Drag to look around."
                    customActions = listOf(
                        CustomAccessibilityAction("Look left") { look.turn(-0.65f, 0f); true },
                        CustomAccessibilityAction("Look right") { look.turn(0.65f, 0f); true },
                        CustomAccessibilityAction("Look up") { look.turn(0f, 0.35f); true },
                        CustomAccessibilityAction("Look down") { look.turn(0f, -0.35f); true },
                        CustomAccessibilityAction("Walk forward") { look.walk(0.25f); true },
                        CustomAccessibilityAction("Step back") { look.walk(-0.25f); true },
                    )
                }
            }
            .pointerInput(exploring) {
                if (exploring) detectTapGestures { openBoard(it) }
            }
            .pointerInput(exploring) {
                if (exploring) detectTransformGestures { _, pan, zoom, _ ->
                    hasLooked = true
                    look.turn(-pan.x / render.focal, pan.y / render.focal)
                    if (zoom != 1f) look.walk(ln(zoom) * 2f)
                }
            }
            .pointerInput(exploring) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        if (exploring) event.changes.firstOrNull()?.scrollDelta?.let {
                            look.walk(-(it.x + it.y) * 0.04f)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            }) {
            val progress = travel.value
            if (progress <= 0.45f || size.isEmpty()) return@Canvas
            // Crop the sides gently in portrait; a very wide pane opens the peripheral view.
            val width = size.width.coerceIn(size.height * 0.95f, size.height * 1.85f)
            val left = (size.width - width) / 2f
            val step = smoothstep(0.45f, 1f, progress)
            render.updateBoardTexture(BOARD_TEXTURE, board)
            render.draw(this, scene, null, left, 0f, left + width, size.height,
                1f, route.value * step, look.yaw * step, look.pitch * step, 0f, null)
            val corners = render.boardCorners()
            boardVisible = corners != null && size.toRect().contains((corners[0] + corners[2]) / 2f)
        }
        if (exploring) {
            if (!hasLooked) ChessCaption("Drag to look around", Modifier.align(Alignment.TopCenter).padding(16.dp))
            ChessCaption("‹  Studio", Modifier.align(Alignment.BottomStart).padding(16.dp)) { leaving = true }
            if (boardVisible) ChessCaption("Play chess", Modifier.align(Alignment.BottomEnd).padding(16.dp)) { openBoard() }
        }
        boardEntry?.let { bounds -> ChessPuzzle(picture, entry, position, onMove, bounds) { boardEntry = null } }
    }
}
