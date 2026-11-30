package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

private const val HAND_TURN = -1.86f
private const val PALM_SCALE = .85f
private const val GRIP_SHORTENING = .26f

private fun Offset.turned(c: Float, s: Float) = Offset(c * x - s * y, s * x + c * y)

// Three panels from the left player in the original painting: the exposed rug,
// her bodice, and the long sleeve with the hand that rests on the carpet.
internal class ChessReplyHand(private val atlas: ImageBitmap) {
    private val origin = IntOffset(180, 228)
    private val panel = IntSize(atlas.width / 3, atlas.height)
    private val hip = Offset(568f, 777f)
    private val neck = Offset(463f, 430f)
    private val rest = Arm(Offset(437f, 454f), Offset(387f, 662f),
        Offset(345f, 874f), Offset(214f, 906f))
    private val palm = rest.fingers - rest.wrist
    private val reachingPalm = palm.turned(cos(HAND_TURN), sin(HAND_TURN)) * PALM_SCALE
    private val sleeve = PaintedArm(atlas, 188, 410, rest,
        panelCrop(2, 188, 410, 485, 920), spacing = 7, curlOffset = palm * -GRIP_SHORTENING, pinnedShoulderLength = 46f)
    private val body = PaintedMesh(atlas, 392, 232, 12, panelCrop(1, 392, 232, 766, 798))
    private val waist = FloatArray(body.points.size) { i ->
        val p = body.points[i]
        // The folds run diagonally from the waist to her outstretched legs.
        1f - smoothstep(595f, 773f, p.y + .36f * (p.x - hip.x))
    }
    private val head = FloatArray(body.points.size) { i ->
        val p = body.points[i]
        1f - smoothstep(399f, 435f, p.y - .52f * (p.x - 450f))
    }

    private fun panelCrop(index: Int, left: Int, top: Int, right: Int, bottom: Int) =
        IntRect(index * panel.width + left - origin.x, top - origin.y,
            index * panel.width + right - origin.x, bottom - origin.y)

    // Intersect the shoulder's arc around the hip with the reach from the wrist.
    private fun leanTo(wrist: Offset): Float {
        val shoulder = rest.shoulder - hip
        val target = wrist - hip
        val radius = shoulder.getDistance()
        val distance = target.getDistance()
        val span = .96f * (rest.upper + rest.forearm)
        if ((wrist - rest.shoulder).getDistance() <= span) return 0f
        val angle = acos(((shoulder.x * target.x + shoulder.y * target.y) / (radius * distance)).coerceIn(-1f, 1f))
        val shoulderAngle = acos(((radius * radius + distance * distance - span * span) /
            (2f * radius * distance)).coerceIn(-1f, 1f))
        return (angle - shoulderAngle).coerceIn(0f, 1.24f)
    }

    fun draw(scope: DrawScope, contact: Offset, reach: Float, grip: Float) {
        if (reach <= 0f) return
        scope.drawImage(atlas, srcOffset = IntOffset.Zero, srcSize = panel,
            dstOffset = origin, dstSize = panel, alpha = smoothstep(0f, .02f, reach), filterQuality = FilterQuality.Medium)

        // Her fingers start pointing left. Turn them down toward the neck of
        // the piece, leaving room for the cuff and wrist behind the knuckles.
        val gripScale = 1f - GRIP_SHORTENING * grip
        val lean = reach * leanTo(contact - reachingPalm * gripScale)
        val c = cos(lean)
        val s = sin(lean)
        // She keeps her eyes on the board as her shoulder comes forward.
        val headTurn = -.55f * lean
        val hc = cos(headTurn)
        val hs = sin(headTurn)
        body.draw(scope) { i, point ->
            val facing = lerp(point, neck + (point - neck).turned(hc, hs), head[i])
            lerp(point, hip + (facing - hip).turned(c, s), waist[i])
        }

        val fingers = lerp(rest.fingers, contact, reach) - Offset(0f, 500f * reach * (1f - reach))
        // Solve the arm in the leaning body's frame, so the sleeve seam follows
        // the shoulder and the curled fingertip stays on the moving chessman.
        val tip = hip + (fingers - hip).turned(c, -s)
        val angle = HAND_TURN * reach - lean
        val palmAxis = palm.turned(cos(angle), sin(angle)) * (1f + (PALM_SCALE - 1f) * reach)
        val wrist = tip - palmAxis * gripScale
        val length = maxOf(1f, (wrist - rest.shoulder).getDistance() / (rest.upper + rest.forearm))
        // Solve from the wrist to keep this elbow on the lap side of the arm.
        val elbow = armElbow(wrist, rest.shoulder, rest.forearm * length, rest.upper * length)
        scope.rotate(lean * (180f / PI.toFloat()), hip) {
            sleeve.draw(this, 1f, rest.shoulder, elbow, wrist, wrist + palmAxis, curl = grip)
        }
    }
}
