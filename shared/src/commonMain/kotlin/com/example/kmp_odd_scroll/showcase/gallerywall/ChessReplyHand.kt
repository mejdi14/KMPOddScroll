package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.kmp_odd_scroll.showcase.internal.smoothstep

// Landmarks in the 768 × 512 close-up sprite. The thumb and index pads straddle
// the piece's neck at pinch. The sleeve runs back along the diagonal to the edge.
internal class ChessReplyHand(image: ImageBitmap, private val frameOrigin: () -> Offset) {
    private val mesh = PaintedMesh(image, 0, 0, spacing = 9)
    private val pinch = Offset(645f, 483f)
    private val direction = Offset(.82f, .57f)
    private val sleeve = FloatArray(mesh.points.size) { i ->
        val p = mesh.points[i]
        ((510f - p.x * direction.x - p.y * direction.y) / 415f).coerceIn(0f, 1f)
    }
    private val spread = FloatArray(mesh.points.size) { i ->
        val p = mesh.points[i]
        val side = 2f * smoothstep(635f, 653f, p.x) - 1f
        side * 10f * smoothstep(413f, 484f, p.y)
    }

    fun draw(scope: DrawScope, contact: Offset, pieceScale: Float, reach: Float, grip: Float) {
        if (reach <= 0f) return
        val scale = .44f * pieceScale
        val fromCorner = contact - frameOrigin()
        val toEdge = minOf(fromCorner.x / direction.x, fromCorner.y / direction.y).coerceAtLeast(0f)
        val retreat = 1f - reach
        val hand = contact - direction * ((toEdge + 48f) * retreat) -
            Offset(0f, 80f * reach * retreat)

        // Keep the cut end of the sleeve beyond the crop, even at the far corner.
        // The cuff and hand keep their painted proportions at every distance.
        val extraSleeve = (toEdge + 12f - 570f * scale).coerceAtLeast(0f)
        mesh.draw(scope) { i, point ->
            val open = Offset(spread[i] * (1f - grip), 0f)
            hand + (point - pinch + open) * scale - direction * (extraSleeve * sleeve[i])
        }
    }
}
