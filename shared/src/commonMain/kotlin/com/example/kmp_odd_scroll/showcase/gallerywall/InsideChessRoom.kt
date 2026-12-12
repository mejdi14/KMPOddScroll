package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kmp_odd_scroll.LocalPalette
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

// Bearings from the musicians toward the alcove, rear fountain and garden.
private const val COURTYARD_ALCOVE_YAW = -1.69f
private const val COURTYARD_SULTAN_YAW = -1.95f
private const val COURTYARD_TAPESTRY_YAW = -1.53f
private const val COURTYARD_FOUNTAIN_YAW = -2.47f
private const val COURTYARD_WINDOW_YAW = 2.06f

private suspend fun Animatable<Float, AnimationVector1D>.travelTo(target: Float, durationMs: Int) {
    if (value != target) {
        animateTo(target, tween((durationMs * abs(target - value)).toInt(), easing = LinearEasing))
    }
}

private enum class ChessDestination { Studio, Inspection, Room }

private const val INSPECT_MS = 1050
private const val ENTER_MS = 2600
private const val EXIT_MS = 1600

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun InsideChessRoom(
    views: ChessRoomViews,
    picture: ScenePicture,
    chessEntry: PaintingEntry,
    chessFocus: Animatable<Float, AnimationVector1D>,
    travel: Animatable<Float, AnimationVector1D>,
    visit: MusiciansVisit,
    position: ChessPosition,
    onMove: (ChessPosition, ChessPosition) -> Boolean,
    returnToStudio: () -> Unit,
) {
    val room = remember(views) { ChessInterior(views) }
    val startInCourtyard = remember { visit.inside }
    val gaze = remember {
        RoomGaze(0f, 1.05f, -.55f, .60f, maxYaw = musicYaw + .16f).apply {
            if (startInCourtyard) aim(musicYaw, 0f)
        }
    }
    val boardFocus = remember { Animatable(0f) }
    val portraitFocus = remember { Animatable(if (startInCourtyard) 1f else 0f) }
    val courtyardTravel = remember { Animatable(if (startInCourtyard) 1f else 0f) }
    var destination by remember {
        mutableStateOf(if (startInCourtyard) ChessDestination.Room else ChessDestination.Inspection)
    }
    var inspectingMusic by remember { mutableStateOf(false) }
    var atBoard by remember { mutableStateOf(false) }
    var boyVisible by remember { mutableStateOf(false) }
    var boyFrame by remember(position.whiteWon) { mutableIntStateOf(-1) }
    val boardTarget = remember(room) { PaintingTarget() }
    val musicTarget = remember(room) { PaintingTarget() }
    val balconyDiscovered by remember(visit) { derivedStateOf { visit.audienceSeconds >= 0.0 } }
    var hasLooked by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val musicFocus = rememberPaintingFocus()
    val musicEntry = remember(viewport) {
        PaintingEntry.study(viewport, musiciansCanvas)
    }
    val exploring by remember(visit) {
        derivedStateOf { travel.value == 1f && destination == ChessDestination.Room && !inspectingMusic && !atBoard && !visit.inside &&
            boardFocus.value == 0f && portraitFocus.value == 0f }
    }
    val playing by remember { derivedStateOf { atBoard && boardFocus.value == 1f } }
    val inCourtyard by remember(visit) { derivedStateOf { visit.inside && courtyardTravel.value == 1f } }
    val head = when {
        exploring -> gaze
        inCourtyard -> visit.gaze
        else -> null
    }
    val men = remember(position) { position.paintOrder() }
    val studyPieces = remember(picture) { ChessPiecePaint(picture.pieces) }
    val silhouettes = remember(picture) { ChessSilhouettes(picture.pieces) }

    fun inspectMusic() {
        if (!exploring) return
        gaze.hold()
        inspectingMusic = true
    }

    fun playBoard(tap: Offset? = null) {
        if (!exploring || !boardTarget.visible) return
        if (tap != null) {
            val point = room.toPaint(tap)
            if (!point.isSpecified || !point.x.isFinite() || !point.y.isFinite()) return
            if (paintedSquare(point) == null && men.none { it.covers(point, silhouettes) }) return
        }
        gaze.hold()
        atBoard = true
    }

    BackHandler {
        when {
            visit.inside || courtyardTravel.value > 0f -> visit.leave()
            inspectingMusic || portraitFocus.value > 0f -> inspectingMusic = false
            atBoard || boardFocus.value > 0f -> atBoard = false
            destination == ChessDestination.Room -> destination = ChessDestination.Inspection
            else -> destination = ChessDestination.Studio
        }
    }
    // Checkmate happens in the board close-up. Wait until the player can see the
    // window, then hold the last pose until the puzzle resets.
    LaunchedEffect(position.whiteWon) {
        if (!position.whiteWon) return@LaunchedEffect
        snapshotFlow { boyVisible }.first { it }
        for (frame in 0 until BOY_WIN_FRAMES) {
            delay(140)
            boyFrame = frame
        }
    }
    LaunchedEffect(gaze) { gaze.follow() }
    LaunchedEffect(destination) {
        if (destination == ChessDestination.Room) {
            travel.travelTo(1f, ENTER_MS)
        } else {
            travel.travelTo(0f, EXIT_MS)
            chessFocus.travelTo(if (destination == ChessDestination.Inspection) 1f else 0f, INSPECT_MS)
            if (destination == ChessDestination.Studio) returnToStudio()
        }
    }
    LaunchedEffect(atBoard) {
        boardFocus.travelTo(if (atBoard) 1f else 0f, 1100)
    }
    LaunchedEffect(visit, visit.inside, inspectingMusic) {
        if (visit.inside) {
            snapshotFlow { visit.performance }.first { it != null }
            courtyardTravel.travelTo(1f, ENTER_MS)
        } else {
            courtyardTravel.travelTo(0f, EXIT_MS)
            portraitFocus.travelTo(if (inspectingMusic) 1f else 0f, INSPECT_MS)
        }
    }

    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { viewport = it }) {
        ChessPuzzle(picture, room.replyHand, position, onMove, playing, room::toPaint, { atBoard = false }) { drawPieces ->
            Canvas(Modifier.fillMaxSize()
                .semantics {
                    if (head != null) {
                        contentDescription = if (inCourtyard) {
                            "Inside Two Musician Girls. Look left to see the sultan reclining beside a tapestry of Galata. " +
                                "Around the corner, climbing jasmine frames a wall fountain. " +
                                "A rosefinch looks into the basin from the right rim. " +
                                "At the courtyard pool, a golden-orange finch drinks at the rim. " +
                                "A blue-and-yellow songbird flies between the opposite rim and the upper bowl. " +
                                "Look up to see the balcony."
                        } else buildString {
                            append("Inside The Chess Players. ")
                            if (position.whiteWon) {
                                append("Both girls look at you. The left girl scowls and the right girl smiles. ")
                                append("The boy outside the left window raises both hands to cheer. ")
                            }
                            append("Look around, play chess or inspect the music painting on the right wall.")
                        }
                        customActions = listOfNotNull(
                            CustomAccessibilityAction("Look forward") { head.aim(0f, head.forwardPitch); true },
                            CustomAccessibilityAction("Look left") {
                                if (inCourtyard) {
                                    val wide = viewport.width >= viewport.height
                                    head.aim(if (wide) COURTYARD_ALCOVE_YAW else COURTYARD_SULTAN_YAW, .12f)
                                } else head.aim(-head.yawLimit, head.forwardPitch)
                                true
                            },
                            if (inCourtyard) CustomAccessibilityAction("Look at the Galata tapestry") {
                                head.aim(COURTYARD_TAPESTRY_YAW, .18f)
                                true
                            } else null,
                            if (inCourtyard) CustomAccessibilityAction("Look at the wall fountain") {
                                head.aim(COURTYARD_FOUNTAIN_YAW, .14f)
                                true
                            } else null,
                            CustomAccessibilityAction("Look right") {
                                if (exploring) head.aim(musicYaw, 0f) else head.aim(COURTYARD_WINDOW_YAW, .20f)
                                true
                            },
                            CustomAccessibilityAction("Look up") { head.aim(head.direction.x, head.maxPitch); true },
                            CustomAccessibilityAction("Look down") { head.aim(head.direction.x, head.minPitch); true },
                        )
                    }
                }
                .pointerInput(exploring, position) {
                    if (exploring) detectTapGestures { point ->
                        if (room.hitsMusic(point)) inspectMusic()
                        else if (boardTarget.visible && (point - boardTarget.center).getDistance() <= 24.dp.toPx()) playBoard()
                        else playBoard(point)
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
                val depth = courtyardTravel.value
                // Replace the small studio texture with the full painting at inspection distance.
                if (chessFocus.value == 1f && paintingReveal(travel.value) < 1f) {
                    val photo = chessEntry.photo
                    withTransform({
                        translate(photo.left, photo.top)
                        scale(photo.width / PHOTO_W, photo.height / PHOTO_H, Offset.Zero)
                    }) {
                        drawChessPlate(picture, position)
                        drawPieces(studyPieces)
                    }
                }
                if (depth < 1f) chessEntry.stepFromStudy(this, travel.value) { photo, walk ->
                    val board = smoothstep(0f, 1f, boardFocus.value)
                    val portrait = smoothstep(0f, 1f, portraitFocus.value)
                    room.place(size, photo, walk, gaze.direction, board, portrait, musicEntry.photo)
                    room.draw(this, picture, position, board, portrait, boyFrame, musicFocus, drawPieces)
                    boyVisible = exploring && room.seesBoy(size)
                    boardTarget.place(room.boardCenter(size))
                    musicTarget.place(room.musicCenter(size))
                }
                musicEntry.stepFromStudy(this, depth) { photo, walk ->
                    visit.performance?.draw(this, photo, walk, visit.seconds, visit.courtyardSeconds,
                        visit.gaze.direction, visit.audienceSeconds, visit.tossSeconds)
                }
            }
        }
        val inspectingChess by remember {
            derivedStateOf { destination == ChessDestination.Inspection && chessFocus.value == 1f && travel.value == 0f }
        }
        val musicReady by remember(visit) {
            derivedStateOf { inspectingMusic && !visit.inside && portraitFocus.value == 1f && courtyardTravel.value == 0f }
        }
        if (inspectingChess) {
            PaintingStudy(chessEntry.studyFrame,
                title = "The Chess Players, 1929",
                artist = "John Lavery",
                collection = "Tate",
                dismiss = { destination = ChessDestination.Studio },
                stepIn = { destination = ChessDestination.Room })
        }
        if (musicReady) {
            PaintingStudy(musicEntry.studyFrame,
                title = "Two Musician Girls, 1880",
                artist = "Osman Hamdi Bey",
                collection = "Suna and İnan Kıraç Foundation · Pera Museum",
                dismiss = { inspectingMusic = false }, stepIn = visit::enter)
        }
        if (exploring) {
            if (!hasLooked && !musicTarget.visible) ChessCaption("Drag to look around", Modifier.align(Alignment.TopCenter).padding(16.dp))
            ChessCaption("‹  Studio", Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                destination = ChessDestination.Studio
            }
            PaintingTapHint(musicTarget, "Inspect Two Musician Girls", ::inspectMusic)
            PaintingTapHint(boardTarget, "Play chess") { playBoard() }
        }
        if (visit.inside) {
            val caption = Modifier.align(Alignment.TopCenter).padding(16.dp)
            if (visit.performance == null) ChessCaption("Loading courtyard…", caption)
            else if (inCourtyard && !balconyDiscovered) ChessCaption("Drag sideways to explore or down to look up", caption)
            ChessCaption("‹  Chess room", Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                visit.leave()
                inspectingMusic = false
            }
        }
    }
}

@Composable
private fun PaintingStudy(
    frame: Rect,
    title: String,
    artist: String,
    collection: String,
    dismiss: () -> Unit,
    stepIn: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().pointerInput(frame) {
            detectTapGestures { if (it !in frame) dismiss() }
        })
        val density = LocalDensity.current
        val gutter = with(density) { frame.left.toDp() }
        val side = Modifier.width(gutter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        StudyButton("Exit", side.align(Alignment.CenterStart), dismiss)
        StudyButton("Step in", side.align(Alignment.CenterEnd), stepIn)

        BoxWithConstraints(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val style = TextStyle(
                color = Color.Black,
                fontFamily = FontFamily.Serif,
                textAlign = TextAlign.Center,
                shadow = Shadow(Color.White, Offset.Zero, with(density) { 3.dp.toPx() }),
            )
            val credit = if (maxWidth < 500.dp) "$artist\n$collection" else "$artist  ·  $collection"
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(title, style = style.copy(fontSize = 21.sp))
                BasicText(credit, Modifier.padding(top = 3.dp), style = style.copy(fontSize = 14.sp, lineHeight = 19.sp))
            }
        }
    }
}

@Composable
private fun StudyButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(50)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Keep the artwork clear even when the side margin only fits a two-line label.
        val compact = maxWidth < 120.dp
        Box(
            Modifier.widthIn(max = 120.dp).fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                label,
                Modifier.padding(horizontal = 3.dp)
                    .background(palette.page.copy(alpha = .9f), shape)
                    .border(1.dp, palette.ink.copy(alpha = .5f), shape)
                    .padding(horizontal = if (compact) 5.dp else 26.dp, vertical = 11.dp),
                style = TextStyle(color = palette.ink, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                    fontSize = 15.sp, textAlign = TextAlign.Center),
            )
        }
    }
}
