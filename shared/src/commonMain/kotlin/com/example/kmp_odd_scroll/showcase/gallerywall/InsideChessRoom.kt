package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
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
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.abs

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun InsideChessRoom(
    views: ChessRoomViews,
    picture: ScenePicture,
    travel: Animatable<Float, AnimationVector1D>,
    position: ChessPosition,
    onMove: (ChessPosition, ChessPosition) -> Boolean,
    background: Color,
    contentColor: Color,
    returnToStudio: () -> Unit,
) {
    val revealPaint = remember { Paint() }
    val room = remember(views) { ChessInterior(views) }
    val gaze = remember { RoomGaze(-.055f, 1.29f, -.61f, .78f) }
    val boardFocus = remember { Animatable(0f) }
    val portraitFocus = remember { Animatable(0f) }
    val inspection = remember { NestedPaintingInspectionState() }
    val visit = rememberMusiciansVisit(inspection)
    var leaving by remember { mutableStateOf(false) }
    var atBoard by remember { mutableStateOf(false) }
    var atPortrait by remember { mutableStateOf(false) }
    var boardVisible by remember { mutableStateOf(false) }
    var portraitVisible by remember { mutableStateOf(false) }
    val balconyDiscovered by remember(visit) { derivedStateOf { visit.audienceSeconds >= 0.0 } }
    var hasLooked by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val chessEntry = remember(viewport) { PaintingEntry.chess(viewport) }
    val musicEntry = remember(viewport) {
        PaintingEntry.study(viewport, musiciansCanvas)
    }
    val music = remember(views) { GalleryWallItem(views.musicians, "Two Musician Girls", "Osman Hamdi Bey") }
    val exploring by remember {
        derivedStateOf { travel.value == 1f && !leaving && !atBoard && !atPortrait &&
            boardFocus.value == 0f && portraitFocus.value == 0f && !inspection.active }
    }
    val playing by remember { derivedStateOf { atBoard && boardFocus.value == 1f } }
    val inCourtyard by remember { derivedStateOf { inspection.inside && inspection.stepIn == 1f } }
    val head = when {
        exploring -> gaze
        inCourtyard -> visit.gaze
        else -> null
    }
    val men = remember(position) { position.paintOrder() }
    val silhouettes = remember(picture) { ChessSilhouettes(picture.pieces) }

    fun inspectPortrait() {
        if (!exploring) return
        gaze.hold()
        atPortrait = true
    }

    fun playBoard(tap: Offset? = null) {
        if (!exploring || !boardVisible) return
        if (tap != null) {
            val point = room.toPaint(tap)
            if (!point.isSpecified || !point.x.isFinite() || !point.y.isFinite()) return
            if (paintedSquare(point) == null) {
                val onPiece = if (position.isInitialArrangement) originalChessmanAt(point, silhouettes)
                    else men.any { it.covers(point, silhouettes) }
                if (!onPiece) return
            }
        }
        gaze.hold()
        atBoard = true
    }

    BackHandler(enabled = !inspection.active) {
        when {
            atPortrait || portraitFocus.value > 0f -> atPortrait = false
            atBoard || boardFocus.value > 0f -> atBoard = false
            else -> leaving = true
        }
    }
    LaunchedEffect(gaze) { gaze.follow() }
    LaunchedEffect(leaving) {
        val destination = if (leaving) 0f else 1f
        travel.animateTo(destination, tween(if (leaving) (1300 * travel.value).toInt() else 1700, easing = LinearEasing))
        if (leaving) returnToStudio()
    }
    LaunchedEffect(atBoard) {
        val goal = if (atBoard) 1f else 0f
        boardFocus.animateTo(goal, tween((1100 * abs(goal - boardFocus.value)).toInt(), easing = LinearEasing))
    }
    LaunchedEffect(atPortrait) {
        val goal = if (atPortrait) 1f else 0f
        portraitFocus.animateTo(goal, tween((1050 * abs(goal - portraitFocus.value)).toInt(), easing = LinearEasing))
        if (atPortrait) inspection.open()
    }

    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { viewport = it }) {
        ChessPuzzle(picture, position, onMove, playing, room::toPaint, { atBoard = false }) { drawPieces ->
            Canvas(Modifier.fillMaxSize()
                .semantics {
                    if (head != null) {
                        contentDescription = if (inCourtyard)
                            "Inside Two Musician Girls. Look up at the waving women and falling petals."
                        else "Inside The Chess Players. Look around, play chess or inspect the painting by the fireplace."
                        customActions = listOf(
                            CustomAccessibilityAction("Look forward") { head.aim(0f, head.forwardPitch); true },
                            CustomAccessibilityAction("Look left") { head.aim(-head.yawLimit, head.forwardPitch); true },
                            CustomAccessibilityAction("Look right") {
                                if (exploring) head.aim(fireplaceYaw, .35f) else head.aim(head.yawLimit, head.direction.y)
                                true
                            },
                            CustomAccessibilityAction("Look up") { head.aim(head.direction.x, head.maxPitch); true },
                            CustomAccessibilityAction("Look down") { head.aim(head.direction.x, head.minPitch); true },
                        )
                    }
                }
                .pointerInput(exploring, position) {
                    if (exploring) detectTapGestures { point ->
                        if (room.hitsMusic(point)) inspectPortrait() else playBoard(point)
                    }
                }
                .pointerInput(head) {
                    if (head != null) detectDragGestures { change, delta ->
                        change.consume()
                        val focal = if (head === gaze) room.focal else visit.performance?.focal ?: 1f
                        head.drag(delta, focal)
                        hasLooked = true
                    }
                }
                .pointerInput(head) {
                    if (head == null) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val change = event.changes.firstOrNull() ?: continue
                            head.drag(-change.scrollDelta * .065f, 1f)
                            hasLooked = true
                            change.consume()
                        }
                    }
                }) {
                if (viewport == IntSize.Zero) return@Canvas
                val depth = inspection.stepIn
                if (depth < 1f) chessEntry.draw(this, travel.value) { photo, walk ->
                    val board = smoothstep(0f, 1f, boardFocus.value)
                    room.place(size, photo, walk, gaze.direction, board, smoothstep(0f, 1f, portraitFocus.value), musicEntry.photo)
                    room.draw(this, picture, position, board, drawPieces)
                    boardVisible = room.seesBoard(size)
                    portraitVisible = room.seesMusic(size)
                    val reveal = smoothstep(0f, .28f, walk)
                    if (reveal < 1f) {
                        val opening = chessEntry.opening(travel.value)
                        withOpacity(1f - reveal, revealPaint) {
                            withTransform({
                                translate(opening.left, opening.top)
                                scale(opening.width / PHOTO_W, opening.height / PHOTO_H, Offset.Zero)
                            }) { drawChessPhoto(picture, position) }
                        }
                    }
                }
                musicEntry.stepFromStudy(this, depth, views.musicians) { photo, walk ->
                    visit.performance?.draw(this, photo, walk, visit.seconds, visit.entrySeconds,
                        visit.gaze.direction, visit.audienceSeconds)
                }
            }
        }
        if (exploring) {
            val caption = Modifier.align(Alignment.TopCenter).padding(16.dp)
            if (portraitVisible) ChessCaption("Two Musician Girls · Osman Hamdi Bey", caption)
            else if (!hasLooked) ChessCaption("Drag to look around", caption)
            ChessCaption("‹  Studio", Modifier.align(Alignment.BottomStart).padding(16.dp)) { leaving = true }
            val action = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            if (portraitVisible) ChessCaption("Inspect", action, ::inspectPortrait)
            else if (boardVisible) ChessCaption("Play chess", action) { playBoard() }
        }
        NestedPaintingInspection(music, inspection, musicEntry::photo, background, contentColor,
            canEnter = visit.performance != null, onStep = visit::startDuet) { atPortrait = false }
        if (inCourtyard) {
            if (!balconyDiscovered) ChessCaption("Drag down to look up", Modifier.align(Alignment.TopCenter).padding(16.dp))
            ChessCaption("‹  Painting", Modifier.align(Alignment.BottomStart).padding(16.dp), inspection::stepOut)
        }
    }
}
