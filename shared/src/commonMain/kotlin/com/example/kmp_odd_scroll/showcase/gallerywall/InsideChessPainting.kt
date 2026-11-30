package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Table = Color(0xFF241B16)
private val caption = TextStyle(color = Color(0xFFF3E6CC), fontFamily = FontFamily.Serif, fontSize = 15.sp)

@Composable
internal fun ChessEntryPrompt(visible: Boolean, modifier: Modifier, enter: () -> Unit) {
    ChessCaption(if (visible) "Enter the chess painting  →" else "Look between the windows for the chess painting",
        modifier.padding(horizontal = 12.dp), if (visible) enter else null)
}

@Composable
internal fun ChessCaption(text: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    BasicText(text, modifier.background(Table.copy(alpha = 0.82f), RoundedCornerShape(24.dp))
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = 10.dp), style = caption.copy(fontStyle = FontStyle.Italic))
}

private fun squareName(square: Int) = "${'a' + square % 8}${8 - square / 8}"

@Composable
internal fun ChessPuzzle(
    picture: ScenePicture,
    replyHand: ChessReplyHand,
    position: ChessPosition,
    onMove: (ChessPosition, ChessPosition) -> Boolean,
    playing: Boolean,
    toPaint: (Offset) -> Offset,
    onExit: () -> Unit,
    content: @Composable (drawPieces: DrawScope.(ChessPiecePaint) -> Unit) -> Unit,
) {
    val men = remember(position) { position.paintOrder() }
    val silhouettes = remember(picture) { ChessSilhouettes(picture.pieces) }
    var selected by remember(position) { mutableStateOf<Int?>(null) }
    var dragFoot by remember(position) { mutableStateOf<Offset?>(null) }
    val targets = remember(position, selected) { selected?.let(position::legalDestinations).orEmpty() }
    val move by rememberUpdatedState(onMove)
    val mapToPaint by rememberUpdatedState(toPaint)

    var slide by remember { mutableStateOf<PaintedSlide?>(null) }
    val ended = position.status == ChessStatus.CHECKMATE || position.status == ChessStatus.STALEMATE
    val whiteCanMove = playing && !ended && position.turn == ChessSide.WHITE && slide == null
    val hint = remember(position) { position.winningHint() }
    var showHint by remember(position) { mutableStateOf(false) }

    fun playMove(from: Int, to: Int, releasedAt: Offset? = null): Boolean {
        if (!playing || slide != null) return false
        val next = position.move(from, to) ?: return false
        val moving = men.first { it.square == from }
        if (!move(position, next)) return false
        slide = PaintedSlide(next, men, moving, PlacedChessman(to, checkNotNull(next[to])),
            releasedAt ?: moving.foot, replyHand.takeIf { moving.piece.side == ChessSide.BLACK })
        return true
    }

    fun activate(square: Int?) {
        if (!whiteCanMove) return
        val from = selected
        if (from != null && square != null && playMove(from, square)) return
        selected = square?.takeIf { it != from && position[it]?.side == ChessSide.WHITE }
    }

    // Commit on release so leaving during a slide preserves the move. A pending
    // Black turn resumes when play is active again.
    LaunchedEffect(playing, position) {
        if (!playing) {
            slide = null
            selected = null
            dragFoot = null
            showHint = false
            return@LaunchedEffect
        }
        slide?.let { motion ->
            if (motion.result === position) {
                val timing = if (motion.hand == null) tween<Float>(480) else tween(1550, easing = LinearEasing)
                motion.progress.animateTo(1f, timing)
            }
            if (slide === motion) slide = null
        }
        if (position.turn == ChessSide.BLACK && !ended) {
            delay(450)
            position.blackReply()?.let { reply -> playMove(reply.from, reply.to) }
        }
    }

    val side = if (position.turn == ChessSide.WHITE) "White" else "Black"
    val status = when (position.status) {
        ChessStatus.PLAYING -> "$side to move"
        ChessStatus.CHECK -> "$side to move · Check"
        ChessStatus.CHECKMATE -> if (position.turn == ChessSide.WHITE) "Checkmate · Black wins" else "Checkmate · White wins"
        ChessStatus.STALEMATE -> "Stalemate · Draw"
    }
    val hintText = hint?.let {
        val name = position[it.from]?.kind?.name?.lowercase()?.replaceFirstChar { c -> c.uppercase() }
        "$name ${squareName(it.from)} → ${squareName(it.to)}"
    }
    val atStart = position.turn == ChessSide.WHITE && position.isInitialArrangement

    Box(Modifier.fillMaxSize()) {
        content { paint ->
            drawChessPieces(
                paint, men, if (whiteCanMove) selected else null,
                if (whiteCanMove) targets else emptySet(), dragFoot,
                slide = slide?.takeIf { playing && it.result === position },
                hintSquare = if (whiteCanMove && showHint && selected == hint?.from) hint?.to else null,
            )
        }
        if (playing) {
            Box(Modifier.fillMaxSize()
                .semantics {
                    contentDescription = "Painted chessboard. $status."
                    if (whiteCanMove) {
                        customActions = men.filter { it.piece.side == ChessSide.WHITE }.map { man ->
                            CustomAccessibilityAction("Select ${man.piece.kind.name.lowercase()} on ${squareName(man.square)}") {
                                selected = man.square
                                true
                            }
                        } + targets.map { to ->
                            CustomAccessibilityAction("Move to ${squareName(to)}") { activate(to); true }
                        }
                    }
                }
                .pointerInput(whiteCanMove, position) {
                    if (!whiteCanMove) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val start = mapToPaint(down.position)
                        if (!start.isSpecified || !start.x.isFinite() || !start.y.isFinite()) return@awaitEachGesture
                        // Pick the topmost silhouette first. Its crown can be several ranks above its foot.
                        val hit = men.asReversed().firstOrNull { it.covers(start, silhouettes) }
                        val square = hit?.square ?: paintedSquare(start)
                        val held = men.firstOrNull { it.square == square && it.piece.side == ChessSide.WHITE }
                        var dragged = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (pointer.isConsumed || event.changes.count { it.pressed } > 1) break
                                val point = mapToPaint(pointer.position)
                                if (!point.isSpecified || !point.x.isFinite() || !point.y.isFinite()) break
                                if ((pointer.position - down.position).getDistance() > viewConfiguration.touchSlop) dragged = true
                                val foot = held?.let { it.foot + (point - start) }
                                if (!pointer.pressed) {
                                    if (!dragged) {
                                        val floor = paintedSquare(start)
                                        // A tall friendly piece can hide a legal square behind its crown.
                                        val from = selected
                                        val legal = from?.let(position::legalDestinations).orEmpty()
                                        activate(when {
                                            hit?.square in legal -> hit?.square
                                            floor in legal -> floor
                                            else -> square
                                        })
                                    } else if (held != null && foot != null) {
                                        val landing = held.foot + (point - start)
                                        val target = paintedSquare(landing)
                                        if (target == null || !playMove(held.square, target, foot)) {
                                            paintedSquare(point)?.let { playMove(held.square, it, foot) }
                                        }
                                    }
                                    pointer.consume()
                                    break
                                }
                                if (dragged && held != null) {
                                    selected = held.square
                                    dragFoot = foot
                                }
                                pointer.consume()
                            }
                        } finally {
                            dragFoot = null
                        }
                    }
                })
            val captionText = when {
                slide?.moving?.piece?.side == ChessSide.BLACK -> "Black moves"
                position.turn == ChessSide.BLACK && !ended -> "Black to move"
                whiteCanMove && showHint && hintText != null -> hintText
                whiteCanMove && hint != null -> if (atStart) "White to mate in three · Hint" else "$status · Hint"
                else -> status
            }
            ChessCaption(captionText, Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
                if (whiteCanMove && hint != null) ({
                    selected = hint.from
                    showHint = true
                }) else null)
            ChessCaption("‹  Chess room", Modifier.align(Alignment.BottomStart).padding(16.dp), onExit)
            if (!atStart) {
                ChessCaption("Reset puzzle", Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                    slide = null
                    move(position, ChessPosition.initial())
                }
            }
        }
    }
}
