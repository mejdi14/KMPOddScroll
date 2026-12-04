package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.abs
import kotlin.math.hypot

internal const val CHECKMATE_MS = 2100

private val gold = Color(0xFFFFCD52)
private val highlight = Color(0xFFFFEDAB)
private val shadow = Brush.radialGradient(
    listOf(Color(0x990F0802), Color.Transparent), center = Offset.Zero, radius = 1f,
)

internal class GoldenCheckmate private constructor(
    private val men: List<PlacedChessman>,
    private val king: PlacedChessman,
    private val attackers: List<PlacedChessman>,
    private val direction: Float,
) {
    companion object {
        fun from(position: ChessPosition, men: List<PlacedChessman>): GoldenCheckmate? {
            if (position.status != ChessStatus.CHECKMATE) return null
            val king = men.single { it.piece.side == position.turn && it.piece.kind == ChessKind.KING }
            // A discovered check can come from a piece that didn't move.
            val attackers = men.filter { position.attacksKing(it.square, king.square) }
            // Fall toward the clearer side of the rank, away from nearby pieces.
            fun clearance(sign: Float) = men.minOf { man ->
                val delta = man.foot - king.foot
                if (delta.x * sign > 0f && abs(delta.y) < 32f) abs(delta.x) else Float.POSITIVE_INFINITY
            }
            val direction = if (clearance(-1f) > clearance(1f)) -1f else 1f
            return GoldenCheckmate(men, king, attackers, direction)
        }
    }

    private val pivot = king.foot + Offset(direction * 12f * king.scale, 0f)
    private val impact = paintToGrid.map(king.foot)
    private val reach = hypot(maxOf(impact.x, 8f - impact.x), maxOf(impact.y, 8f - impact.y))

    fun draw(scope: DrawScope, atlas: ChessPiecePaint, progress: Float) = with(scope) {
        val ms = progress * CHECKMATE_MS
        val trace = smoothstep(0f, 480f, ms)
        val fade = 1f - smoothstep(530f, 970f, ms)
        if (fade > 0f) for (attacker in attackers) {
            val start = attacker.foot - Offset(0f, 18f * attacker.scale)
            val end = king.foot - Offset(0f, 18f * king.scale)
            val tip = start + (end - start) * trace
            drawLine(gold, start, tip, 8f, StrokeCap.Round, alpha = .22f * fade)
            drawLine(highlight, start, tip, 2.2f, StrokeCap.Round, alpha = fade)
            drawCircle(gold, 6f, tip, alpha = .38f * fade)
            drawCircle(Color.White, 2.6f, tip, alpha = fade)
        }

        // Accelerate into contact, then let the crown bounce once and settle.
        val fall = ((ms - 480f) / 510f).coerceIn(0f, 1f)
        val bounce = ((ms - 990f) / 180f).coerceIn(0f, 1f)
        val angle = 90f * fall * fall - 6f * 4f * bounce * (1f - bounce)
        val wave = ((ms - 990f) / 1110f).coerceIn(0f, 1f)
        // A circle in board coordinates follows the same perspective as the squares.
        if (wave > 0f && wave < 1f) withTransform({
            transform(gridToPaint)
            clipRect(0f, 0f, 8f, 8f)
        }) {
            val radius = reach * wave * (2f - wave)
            val alpha = 1f - wave
            drawCircle(gold, radius, impact, .17f * alpha, Stroke(.32f))
            drawCircle(highlight, radius, impact, .85f * alpha, Stroke(.065f))
        }

        for (man in men) {
            if (man !== king) {
                man.draw(this, atlas, man.foot)
                continue
            }
            if (fall > 0f) withTransform({
                translate(pivot.x + direction * 34f * king.scale * fall, pivot.y)
                scale((15f + 38f * fall) * king.scale, 12f * king.scale, Offset.Zero)
            }) { drawCircle(shadow, 1f, Offset.Zero, alpha = fall) }
            withTransform({ rotate(direction * angle, pivot) }) {
                king.draw(this, atlas, king.foot)
            }
        }
    }
}
